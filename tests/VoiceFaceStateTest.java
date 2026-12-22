package com.altronics.browser;

import static com.altronics.browser.VoiceFaceState.Pose.*;

public class VoiceFaceStateTest {
    static void check(boolean yes,String why){if(!yes)throw new AssertionError(why);}
    public static void main(String[] args){
        check(VoiceFaceState.decode(1,"happy",true)==HAPPY,"happy");
        check(VoiceFaceState.decode(1,"sad",true)==SAD,"sad");
        check(VoiceFaceState.decode(1,"think",true)==THINK,"think");
        for(Object[] bad:new Object[][] {
            {null,"happy",true},{2,"happy",true},{1.0,"happy",true},{"1","happy",true},
            {1,"happy","true"},{1,"happy",false},{1,"motor",true},{1,null,true},{1,"HAPPY",true}})
            check(VoiceFaceState.decode(bad[0],bad[1],bad[2])==IDLE,"bad hint limited to idle");
        VoiceFaceState state=new VoiceFaceState();
        long old=state.beginReply();check(state.pose()==THINK,"reply pending");
        state.reset();check(!state.accept(old,HAPPY)&&state.pose()==IDLE,"end/background rejects late reply");
        long one=state.sample(HAPPY),two=state.sample(SAD);
        check(!state.expire(one)&&state.pose()==SAD,"old expiry cannot reset new face");
        check(state.expire(two)&&state.pose()==IDLE,"current expiry returns to idle");
        long newReply=state.beginReply();
        check(!state.expire(newReply),"cannot expire pending reply");
        check(state.accept(newReply,HAPPY)&&!state.accept(newReply,SAD)&&state.pose()==HAPPY,"one display reaction per reply");
        check(state.pose()==HAPPY&&state.expire(newReply)&&state.pose()==IDLE,"clear reply reaction");
        System.out.println("VoiceFaceStateTest passed: hints, stale requests, background reset and timer isolation");
    }
}
