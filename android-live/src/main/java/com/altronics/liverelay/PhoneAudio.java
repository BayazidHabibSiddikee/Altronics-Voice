package com.altronics.liverelay;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.os.Process;
import android.os.SystemClock;
import java.util.function.Consumer;

/** One owner thread for the mic, speaker and AEC. Nothing persists or auto-restarts. */
final class PhoneAudio implements Runnable {
    static final int HZ=16000, SAMPLES=320;
    private final RelayState state;
    private final CallTransport socket;
    private final Consumer<String> done;
    PhoneAudio(RelayState state,CallTransport socket,Consumer<String> done){
        this.state=state;this.socket=socket;this.done=done;
    }
    @Override public void run(){
        AudioRecord record=null;
        AudioTrack track=null;
        AcousticEchoCanceler echo=null;
        String result="Microphone and playback stopped";
        try{
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
            if(!state.ready())return;
            int recMin=AudioRecord.getMinBufferSize(HZ,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            int playMin=AudioTrack.getMinBufferSize(HZ,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if(recMin<=0||playMin<=0)throw new IllegalStateException();
            record=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,HZ,AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,Math.max(recMin,1920));
            track=new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(HZ).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(Math.max(playMin,1280)).setTransferMode(AudioTrack.MODE_STREAM).build();
            if(record.getState()!=AudioRecord.STATE_INITIALIZED||track.getState()!=AudioTrack.STATE_INITIALIZED)
                throw new IllegalStateException();
            if(AcousticEchoCanceler.isAvailable()){
                try{echo=AcousticEchoCanceler.create(record.getAudioSessionId());if(echo!=null)echo.setEnabled(true);}
                catch(RuntimeException ignored){/* Headphones are recommended for the fixture. */}
            }
            synchronized(state){
                if(!state.ready())return;
                record.startRecording();
                if(record.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException();
            }
            short[] in=new short[SAMPLES];
            int readOffset=0, seen=state.generation(), written=0;
            byte[] current=null;
            boolean playing=false;
            long nextCapture=0;
            while(!state.closed()){
                synchronized(state){
                    if(state.closed())break;
                    if(seen!=state.generation()){
                        if(playing){track.pause();track.flush();playing=false;}
                        current=null;written=0;
                        seen=state.generation();
                    }
                    if(current==null){current=state.pull(640);written=0;}
                    if(current!=null){
                        if(!playing){track.play();playing=true;}
                        int n=track.write(current,written,current.length-written,AudioTrack.WRITE_NON_BLOCKING);
                        if(n<0)throw new IllegalStateException();
                        written+=n;
                        if(written==current.length)current=null;
                    }
                }
                int count=record.read(in,readOffset,SAMPLES-readOffset,AudioRecord.READ_NON_BLOCKING);
                if(count<0)throw new IllegalStateException();
                readOffset+=count;
                if(readOffset==SAMPLES){
                    long now=SystemClock.uptimeMillis();
                    if(now>=nextCapture){
                        nextCapture=now+18;
                        byte[] pcm=new byte[SAMPLES*2];
                        for(int i=0;i<SAMPLES;i++){pcm[i*2]=(byte)in[i];pcm[i*2+1]=(byte)(in[i]>>>8);}
                        socket.capture(pcm);
                    }
                    readOffset=0;
                }
                SystemClock.sleep(5);
            }
        }catch(RuntimeException unavailable){
            if(!state.closed())result="Audio unavailable or device permission changed";
        }finally{
            state.close();
            if(record!=null){try{record.stop();}catch(RuntimeException ignored){}}
            if(track!=null){try{track.pause();track.flush();}catch(RuntimeException ignored){}track.release();}
            if(echo!=null)echo.release();
            if(record!=null)record.release();
            done.accept(result);
        }
    }
}
