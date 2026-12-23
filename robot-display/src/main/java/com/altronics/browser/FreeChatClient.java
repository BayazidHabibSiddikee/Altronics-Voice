package com.altronics.browser;

import java.io.*;
import java.math.BigDecimal;
import java.net.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** User-supplied free-tier key only, fixed HTTPS origin and zero-priced text routing. */
final class FreeChatClient implements Closeable {
    static final String MODEL="openrouter/free";
    static final String BASE="https://openrouter.ai/api/v1";
    static final int MAX_PROMPT=1500, MAX_HISTORY=8, MAX_REPLY=3000;
    interface Transport extends Closeable {JSONObject request(String path, JSONObject body)throws Exception;}
    static final class Failure extends IOException {final int code; Failure(int c,String reason){super(reason);code=c;}}
    private final Transport transport;
    private final JSONArray history=new JSONArray();
    private volatile boolean closed;
    private boolean blocked;
    FreeChatClient(String key){this(new HttpsTransport(key));}
    FreeChatClient(Transport transport){this.transport=transport;}
    static String validateKey(String key){
        if(!key.matches("sk-or-v1-[A-Za-z0-9_-]{20,150}"))throw new IllegalArgumentException("Enter an OpenRouter API key.");
        return key;
    }
    static JSONObject message(String role,String content)throws JSONException{return new JSONObject().put("role",role).put("content",content);}
    static JSONObject requestBody(JSONArray messages)throws JSONException{
        JSONObject prices=new JSONObject().put("prompt",0).put("completion",0).put("request",0).put("image",0);
        JSONObject provider=new JSONObject().put("max_price",prices).put("data_collection","deny");
        return new JSONObject().put("model",MODEL).put("messages",messages).put("max_tokens",256).put("stream",false).put("provider",provider);
    }
    static int quota(JSONObject response)throws Exception{
        JSONObject data=response.getJSONObject("data");
        if(!Boolean.TRUE.equals(data.opt("is_free_tier")))throw new Failure(402,"Only an unbilled/free-tier account is accepted.");
        Object remaining=data.getJSONObject("free_model_daily_requests").opt("remaining");
        if(!(remaining instanceof Number))throw new Failure(402,"Could not verify free-model quota.");
        int count=((Number)remaining).intValue();
        if(count<=0)throw new Failure(429,"Free quota is exhausted. No paid fallback.");
        return count;
    }
    static boolean zeroCost(JSONObject response){
        try{
            Object cost=response.getJSONObject("usage").get("cost");
            if(!(cost instanceof Number)&&!(cost instanceof String))return false;
            return new BigDecimal(cost.toString()).compareTo(BigDecimal.ZERO)==0;
        }catch(Exception invalid){return false;}
    }
    static String replyText(JSONObject response)throws Exception{
        if(!zeroCost(response))throw new Failure(402,"Unexpected or missing zero-cost metadata. Requests stopped.");
        JSONObject choice=response.getJSONArray("choices").getJSONObject(0);
        if(!"stop".equals(choice.optString("finish_reason"))&&!"length".equals(choice.optString("finish_reason")))throw new Failure(502,"No usable text reply.");
        Object raw=choice.getJSONObject("message").opt("content");
        if(!(raw instanceof String)||((String)raw).trim().isEmpty()||((String)raw).length()>MAX_REPLY)throw new Failure(502,"No usable text reply.");
        return ((String)raw).trim();
    }
    int verify()throws Exception{if(closed||blocked)throw new Failure(400,"Session closed.");return quota(transport.request("/key",null));}
    String chat(String prompt)throws Exception{
        if(closed||blocked)throw new Failure(400,"Session closed.");
        prompt=prompt.trim();if(prompt.isEmpty()||prompt.length()>MAX_PROMPT)throw new Failure(400,"Enter a short message (max 1500 characters).");
        verify(); // refuse to submit text unless current free-tier metadata is available
        JSONArray messages=new JSONArray().put(message("system","You are Altronics, a friendly robot assistant. Reply naturally and briefly. You cannot control motors or hardware."));
        for(int i=0;i<history.length();i++)messages.put(history.getJSONObject(i));
        messages.put(message("user",prompt));
        JSONObject result=transport.request("/chat/completions",requestBody(messages));
        if(!zeroCost(result)){blocked=true;throw new Failure(402,"Unexpected or missing zero-cost metadata. Requests stopped.");}
        String answer=replyText(result);
        if(closed)throw new Failure(400,"Session closed.");
        history.put(message("user",prompt));history.put(message("assistant",answer));
        while(history.length()>MAX_HISTORY){history.remove(0);history.remove(0);}
        return answer;
    }
    @Override public void close(){closed=true;try{transport.close();}catch(IOException ignored){}}
    private static final class HttpsTransport implements Transport {
        private String key;
        private HttpsURLConnection active;
        private boolean closed;
        HttpsTransport(String key){this.key=validateKey(key);}
        @Override public JSONObject request(String path,JSONObject body)throws Exception{
            if(!path.equals("/key")&&!path.equals("/chat/completions"))throw new IOException("Unexpected endpoint");
            HttpsURLConnection c=(HttpsURLConnection)new URL(BASE+path).openConnection(Proxy.NO_PROXY);
            synchronized(this){if(closed||active!=null){c.disconnect();throw new IOException("Closed");}active=c;c.setRequestProperty("Authorization","Bearer "+key);}
            try{
                c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(30000);
                c.setRequestProperty("Accept","application/json");c.setRequestProperty("Cache-Control","no-store");
                c.setUseCaches(false);
                if(body!=null){
                    c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
                    byte[] bits=body.toString().getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(bits.length);
                    try(OutputStream out=c.getOutputStream()){out.write(bits);}
                }else c.setRequestMethod("GET");
                int status=c.getResponseCode();
                if(status!=200)throw new Failure(status,status==429?"Free limit reached. No retry or paid fallback.":status==401?"Invalid API key.":status==402?"Free access unavailable. Do not add credits.":"Free provider unavailable ("+status+").");
                try(InputStream in=c.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                    byte[] buf=new byte[4096];int n;
                    while((n=in.read(buf))!=-1){if(bytes.size()+n>131072)throw new IOException("Oversize response");bytes.write(buf,0,n);}
                    return new JSONObject(bytes.toString("UTF-8"));
                }
            } finally {c.disconnect();synchronized(this){if(active==c)active=null;}}
        }
        @Override public synchronized void close(){closed=true;key=null;if(active!=null)active.disconnect();}
    }
}
