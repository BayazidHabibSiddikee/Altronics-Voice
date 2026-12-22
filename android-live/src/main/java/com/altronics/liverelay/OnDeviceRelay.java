package com.altronics.liverelay;

/** Phone-only fixture: synthetic tones; not speech recognition, remote transport, or AI. */
final class OnDeviceRelay implements CallTransport {
    private static final int SAMPLES=320, HZ=16000;
    private static final byte[] LOW=tone(392), HIGH=tone(660);
    private final RelayState state;
    private boolean active;
    private int loud, quiet, turns;
    OnDeviceRelay(RelayState state){this.state=state;}
    @Override public void connect(){
        state.control("{\"type\":\"audio_config\",\"format\":\"pcm16\",\"sampleRate\":16000}");
        status("listening");
    }
    @Override public void hangup(){state.close();}
    @Override public void capture(byte[] pcm){
        // capture has one owner thread; hangup can run concurrently and closes the shared state.
        if(!state.ready()||pcm.length!=SAMPLES*2)return;
        long sum=0;
        for(int i=0;i<pcm.length;i+=2){
            int sample=(short)((pcm[i]&255)|(pcm[i+1]<<8));
            sum+=(long)sample*sample;
        }
        if(sum/SAMPLES>1000L*1000){
            quiet=0;
            if(++loud>=3&&!active){
                active=true;
                state.control("{\"type\":\"playback_interrupt\"}");
                status("listening");
            }
        }else{
            loud=0;
            if(active&&++quiet>=14){
                active=false;quiet=0;
                if(++turns>5){status("idle");return;}
                status("speaking");
                state.audio(turns%2==1?LOW:HIGH);
                status("listening");
            }
        }
    }
    private void status(String value){state.control("{\"type\":\"status\",\"status\":\""+value+"\"}");}
    private static byte[] tone(int hz){
        byte[] out=new byte[HZ*3*2];
        for(int i=0;i<out.length/2;i++){
            double fade=Math.min(1.0,Math.min(i/180.0,(out.length/2-i)/180.0));
            int s=(int)Math.round(fade*3300*Math.sin(2*Math.PI*i*hz/HZ));
            out[i*2]=(byte)s;out[i*2+1]=(byte)(s>>>8);
        }
        return out;
    }
}
