package com.altronics.browser;
final class HandsFreeTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        HandsFree h=new HandsFree();
        check(!h.active()&&!h.heard()&&!h.replying());
        check(h.start()&&!h.start());
        check(h.heard()&&!h.heard()&&h.replying());
        check(h.interrupt()&&h.stage()==HandsFree.Stage.LISTENING&&!h.spoken());
        for(int i=2;i<=10;i++){
            check(h.heard()&&h.replying());
            check(h.spoken()==(i<10));
        }
        check(!h.active()&&h.start());
        check(h.heard());h.stop();check(!h.replying()&&!h.active());
        System.out.println("Passed hands-free transition checks");
    }
}
