package com.altronics.simulator;

public final class FaceMotionTest {
    public static void main(String[] args){
        check(FaceMotion.blend(0,true)==0 && FaceMotion.blend(220,true)==1,"transition endpoints");
        check(FaceMotion.blend(110,true)==.5f && FaceMotion.blend(0,false)==1,"transition and reduced motion");
        check(FaceMotion.blink(4290,true)<.12f && FaceMotion.blink(4380,true)==1,"blink closes and opens");
        check(FaceMotion.blink(4290,false)==1,"no blink with reduced motion");
        check(FaceMotion.gazeX(PreviewState.Gesture.THINK,400,true)>.6f &&
            FaceMotion.gazeY(PreviewState.Gesture.THINK)<0,"thinking looks upward");
        check(FaceMotion.gazeY(PreviewState.Gesture.SAD)>0,"sad looks downward");
        check(FaceMotion.bounce(PreviewState.Gesture.HAPPY,240,true)<-.9f &&
            FaceMotion.bounce(PreviewState.Gesture.HAPPY,500,true)==0 &&
            FaceMotion.bounce(PreviewState.Gesture.HAPPY,240,false)==0,"bounded happy bounce");
        System.out.println("FaceMotionTest passed");
    }
    private static void check(boolean yes,String what){if(!yes)throw new AssertionError(what);}
}
