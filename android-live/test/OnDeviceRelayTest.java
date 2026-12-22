package com.altronics.liverelay;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class OnDeviceRelayTest {
    static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    static byte[] pcm(int sample){
        byte[] frame=new byte[640];
        for(int i=0;i<640;i+=2){frame[i]=(byte)sample;frame[i+1]=(byte)(sample>>>8);}
        return frame;
    }
    static void send(OnDeviceRelay r,int sample,int n){for(int i=0;i<n;i++)r.capture(pcm(sample));}
    public static void main(String[] args){
        List<String> events=new ArrayList<>();
        RelayState state=new RelayState(events::add);
        OnDeviceRelay local=new OnDeviceRelay(state);
        send(local,3200,10);
        check(!state.ready()&&state.pending()==0,"no audio capture before start");
        local.connect();
        check(state.ready()&&events.contains("Ready"),"handshake");
        send(local,300,30);check(state.pending()==0,"quiet room not considered speech");
        send(local,2400,3);send(local,0,13);check(state.pending()==0,"hangover rejects too-short pauses");
        send(local,0,1);check(state.pending()==96000,"first 3-second tone received");
        byte[] first=state.pull(640);
        int old=state.generation();
        send(local,-2400,3);
        check(state.pending()==0&&state.generation()==old+1&&state.interruptions()==1,"speech cuts first tone");
        send(local,0,14);
        check(state.pending()==96000&&!Arrays.equals(first,state.pull(640)),"a different second tone arrives on same call");
        local.hangup();
        send(local,2400,5);send(local,0,30);
        check(!state.ready()&&state.pending()==0,"end clears playback and drops more capture");
        local.connect();check(!state.ready(),"ended instance cannot restart");
        RelayState budget=new RelayState(s->{});
        OnDeviceRelay limited=new OnDeviceRelay(budget);limited.connect();
        for(int i=0;i<6;i++){send(limited,2400,3);send(limited,0,14);}
        check(budget.closed()&&budget.pending()==0,"five-reply limit");
        System.out.println("On-device fixture passed: readiness, quiet threshold, barge-in, next tone, End, and call limit.");
    }
}
