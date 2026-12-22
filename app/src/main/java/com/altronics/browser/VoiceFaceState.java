package com.altronics.browser;

/** Visual state only. Never starts a request, changes audio, or talks to hardware. */
final class VoiceFaceState {
    enum Pose { IDLE, HAPPY, SAD, THINK }
    private long generation;
    private Pose pose=Pose.IDLE;
    private boolean waiting;
    Pose pose(){return pose;}
    long beginReply(){waiting=true;pose=Pose.THINK;return ++generation;}
    boolean accept(long ticket,Pose next){
        if(ticket!=generation || !waiting) return false;
        waiting=false;
        pose=next;
        return true;
    }
    long sample(Pose next){waiting=false;pose=next;return ++generation;}
    boolean expire(long ticket){
        if(ticket!=generation||waiting)return false;
        reset();
        return true;
    }
    void reset(){++generation;waiting=false;pose=Pose.IDLE;}
    static Pose decode(Object version,Object expression,Object previewOnly) {
        if(!(version instanceof Integer)||((Integer)version)!=1||!Boolean.TRUE.equals(previewOnly)
            ||!(expression instanceof String))return Pose.IDLE;
        return switch((String)expression) {
            case "happy" -> Pose.HAPPY;
            case "sad" -> Pose.SAD;
            case "think" -> Pose.THINK;
            default -> Pose.IDLE;
        };
    }
}
