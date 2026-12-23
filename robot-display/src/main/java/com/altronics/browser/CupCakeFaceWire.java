package com.altronics.browser;

import org.json.JSONException;
import org.json.JSONObject;

/** CupCake 42d131e: type=face, payload is a JSON string, not a nested object. */
final class CupCakeFaceWire {
    static final int DURATION_MS=2000;
    static String expression(VoiceFaceState.Pose pose){
        if(pose==null)return "neutral";
        return switch(pose){case HAPPY->"happy";case SAD->"sad";case THINK->"thinking";default->"neutral";};
    }
    static String pack(VoiceFaceState.Pose pose,long timestamp) throws JSONException{
        String payload=new JSONObject().put("expression",expression(pose)).put("duration",DURATION_MS).toString();
        return new JSONObject().put("type","face").put("payload",payload).put("timestamp",timestamp).toString();
    }
    static VoiceFaceState.Pose unpack(String text) throws JSONException{
        if(text==null||text.length()>1024)throw new JSONException("Envelope exceeds fixture limit");
        JSONObject envelope=new JSONObject(text);
        if(!"face".equals(envelope.optString("type")))throw new JSONException("Only face frames accepted");
        Object body=envelope.opt("payload");
        if(!(body instanceof String))throw new JSONException("CupCake expects a string payload");
        JSONObject p=new JSONObject((String)body);
        if(p.length()!=2||!(p.opt("duration") instanceof Integer)||p.getInt("duration")!=DURATION_MS)
            throw new JSONException("Only bounded face payloads accepted");
        return switch(p.getString("expression")){
            case "happy"->VoiceFaceState.Pose.HAPPY;
            case "sad"->VoiceFaceState.Pose.SAD;
            case "thinking"->VoiceFaceState.Pose.THINK;
            case "neutral"->VoiceFaceState.Pose.IDLE;
            default->throw new JSONException("Unknown face expression");
        };
    }
}
