package com.altronics.simulator;
public final class PreviewStateTest {
    static void eq(Object a,Object b){if(!a.equals(b))throw new AssertionError(a+" != "+b);}
    public static void main(String[] args){
        PreviewState s=new PreviewState();
        eq(s.active(),PreviewState.Gesture.IDLE);
        for(String bad:new String[]{"stop","wave","tilt","servo","happy ",null})eq(PreviewState.decode(1,bad,true),PreviewState.Gesture.IDLE);
        eq(PreviewState.decode(2,"happy",true),PreviewState.Gesture.IDLE);
        eq(PreviewState.decode(1,"happy",false),PreviewState.Gesture.IDLE);
        long first=s.show(1,"happy",true), second=s.show(1,"sad",true);
        eq(s.finish(first),false);eq(s.active(),PreviewState.Gesture.SAD);
        eq(s.finish(second),true);eq(s.active(),PreviewState.Gesture.IDLE);
        long third=s.show(1,"think",true);eq(s.active(),PreviewState.Gesture.THINK);
        s.stop();eq(s.finish(third),false);eq(s.active(),PreviewState.Gesture.IDLE);
        System.out.println("Preview state, validation, stale timers, and stop passed");
    }
}
