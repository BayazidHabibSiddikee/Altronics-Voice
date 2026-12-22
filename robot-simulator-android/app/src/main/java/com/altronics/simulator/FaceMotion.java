package com.altronics.simulator;

/** Pure timing and gaze math, shared by the four local sprite poses. */
final class FaceMotion {
    private static final long TRANSITION = 220;
    private static float ease(float t) {
        t = Math.min(1f, Math.max(0f,t));
        return t*t*(3f-2f*t);
    }
    static float blend(long elapsed,boolean animate) {
        return animate ? ease(elapsed/(float)TRANSITION) : 1f;
    }
    static float blink(long elapsed,boolean animate) {
        if(!animate) return 1f;
        long cycle=Math.max(0,elapsed)%4700;
        if(cycle<4200 || cycle>=4380) return 1f;
        return 1f-.91f*(float)Math.sin(Math.PI*(cycle-4200)/180);
    }
    static float gazeX(PreviewState.Gesture g,long elapsed,boolean animate) {
        if(!animate) return g==PreviewState.Gesture.THINK ? .55f : 0f;
        return switch(g) {
            case THINK -> .53f+.27f*ease(elapsed/430f);
            case IDLE -> .29f*(float)Math.sin(elapsed*.00095);
            default -> 0f;
        };
    }
    static float gazeY(PreviewState.Gesture g) {
        return switch(g) { case THINK -> -.6f; case SAD -> .50f; default -> 0f; };
    }
    static float bounce(PreviewState.Gesture g,long elapsed,boolean animate) {
        if(!animate || g!=PreviewState.Gesture.HAPPY || elapsed<0 || elapsed>=480) return 0f;
        return -(float)Math.sin(Math.PI*elapsed/480);
    }
    private FaceMotion(){}
}
