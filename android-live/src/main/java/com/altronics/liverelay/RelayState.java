package com.altronics.liverelay;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.function.Consumer;
import org.json.JSONObject;

/** Protocol and playback barrier. This is the exact state object used by Android and JVM tests. */
final class RelayState {
    private static final int MAX_PENDING=960_000;
    private final Consumer<String> notify;
    private final Deque<byte[]> queue=new ArrayDeque<>();
    private boolean configured,listening,started,inbound,closed;
    private int bytes, offset, generation, interruptions;
    RelayState(Consumer<String> notify){this.notify=notify;}
    synchronized boolean ready(){return configured&&started&&!closed;}
    synchronized boolean closed(){return closed;}
    synchronized int generation(){return generation;}
    synchronized int interruptions(){return interruptions;}
    synchronized int pending(){return bytes;}
    synchronized void close(){if(!closed){closed=true;clear();}}
    private void clear(){inbound=false;queue.clear();bytes=offset=0;generation++;}
    synchronized void control(String message){
        if(closed||message.length()>64000)return;
        final JSONObject j;
        try{j=new JSONObject(message);}catch(org.json.JSONException bad){return;}
        switch(j.optString("type")){
            case "audio_config":
                if(!"pcm16".equals(j.optString("format")) || j.optInt("sampleRate")!=16000 ||
                    configured) {close();notify.accept("Incompatible relay audio");return;}
                configured=true;
                break;
            case "status":
                String status=j.optString("status");
                if("listening".equals(status)){listening=true;inbound=false;}
                else if("thinking".equals(status))inbound=false;
                else if("speaking".equals(status))inbound=ready();
                else if("idle".equals(status)&&started){close();notify.accept("Relay ended");return;}
                if("listening".equals(status)||"thinking".equals(status)||"speaking".equals(status))notify.accept(status);
                break;
            case "playback_interrupt":
                if(ready()){
                    // Ignore the SDK's duplicate marker when no intervening turn changed the queue.
                    if(inbound||bytes>0||!interruptMarker){interruptions++;clear();notify.accept("Playback interrupted");}
                    interruptMarker=true;
                }
                break;
            case "error":
                close();
                notify.accept("Relay error");
                return;
            default:return;
        }
        if(!started&&configured&&listening){started=true;notify.accept("Ready");}
        if(inbound)interruptMarker=false;
    }
    private boolean interruptMarker=true;
    synchronized void audio(byte[] pcm){
        if(ready()&&inbound&&pcm.length>0&&pcm.length%2==0){
            if(pcm.length>MAX_PENDING-bytes){close();notify.accept("Playback buffer exceeded");return;}
            queue.addLast(pcm);bytes+=pcm.length;
        }
    }
    synchronized byte[] pull(int max){
        if(closed||queue.isEmpty()||max<2)return null;
        byte[] data=queue.peekFirst();
        int count=Math.min(max&~1,data.length-offset);
        byte[] result=Arrays.copyOfRange(data,offset,offset+count);
        offset+=count;bytes-=count;
        if(offset==data.length){queue.removeFirst();offset=0;}
        return result;
    }
}
