package com.altronics.browser;

import java.util.concurrent.TimeUnit;
import org.json.JSONException;
import org.json.JSONObject;
import static com.altronics.browser.VoiceFaceState.Pose.*;

public final class CupCakeLoopbackTest {
    static void check(boolean value,String name){if(!value)throw new AssertionError(name);}
    static void reject(String frame)throws Exception{
        try{CupCakeFaceWire.unpack(frame);throw new AssertionError("Unsupported frame accepted");}catch(JSONException expected){}
    }
    public static void main(String[] args)throws Exception{
        JSONObject env=new JSONObject(CupCakeFaceWire.pack(THINK,42));
        check("face".equals(env.getString("type"))&&env.opt("payload") instanceof String,"exact upstream envelope");
        JSONObject payload=new JSONObject(env.getString("payload"));
        check(payload.getString("expression").equals("thinking")&&payload.getInt("duration")==2000,"firmware vocabulary and duration");
        reject("{\"type\":\"motor\",\"payload\":\"{}\"}");
        reject("{\"type\":\"face\",\"payload\":{\"expression\":\"happy\",\"duration\":2000}}");
        reject(new JSONObject().put("type","face").put("payload","{\"expression\":\"unknown\",\"duration\":2000}").toString());
        reject(new JSONObject().put("type","face").put("payload","{\"expression\":\"happy\",\"duration\":200000}").toString());
        for(VoiceFaceState.Pose p:values())check(CupCakeLoopback.exchange(p)==p,"socket exchange "+p);
        String expected=CupCakeLoopback.token();
        CupCakeLoopback.Server server=new CupCakeLoopback.Server(expected);
        CupCakeLoopback.MockBoard denied=null,allowed=null;
        try{
            server.start();check(server.awaitReady(),"server start");
            denied=new CupCakeLoopback.MockBoard(server.getPort(),CupCakeLoopback.token());
            denied.connect();
            check(denied.awaitFace()==null,"wrong token receives no face");
            allowed=new CupCakeLoopback.MockBoard(server.getPort(),expected);
            allowed.connect();check(server.awaitPaired(),"valid mock still pairs");
            server.sendFace(HAPPY);check(allowed.awaitFace()==HAPPY,"valid mock receives exactly the display hint");
        }finally{if(denied!=null)denied.close();if(allowed!=null)allowed.close();server.stop(500);}
        System.out.println("CupCake bridge tests passed: actual local WS for all 4 faces, wrong token blocked, bounded display-only envelopes.");
    }
}
