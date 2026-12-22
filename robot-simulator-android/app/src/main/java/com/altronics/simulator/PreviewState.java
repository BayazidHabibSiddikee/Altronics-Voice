package com.altronics.simulator;

final class PreviewState {
    enum Gesture { IDLE, HAPPY, SAD, THINK }
    private Gesture gesture=Gesture.IDLE;
    private long generation;
    static Gesture decode(int version, String name, boolean previewOnly){
        if(version!=1||!previewOnly||name==null)return Gesture.IDLE;
        return switch(name){
            case "happy" -> Gesture.HAPPY;
            case "sad" -> Gesture.SAD;
            case "think" -> Gesture.THINK;
            default -> Gesture.IDLE;
        };
    }
    long show(int version,String name,boolean previewOnly){
        gesture=decode(version,name,previewOnly);
        return ++generation;
    }
    void stop(){gesture=Gesture.IDLE;generation++;}
    boolean finish(long token){
        if(token!=generation)return false;
        stop();return true;
    }
    Gesture active(){return gesture;}
}
