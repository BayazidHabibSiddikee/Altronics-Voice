package com.altronics.browser;

import android.net.Uri;
import android.content.SharedPreferences;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.security.*;
import java.security.spec.RSAPublicKeySpec;
import java.math.BigInteger;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class ChatSession {
    static final String AUTH="https://auth.openai.com", API="https://api.openai.com/v1";
    static final String SCOPE="chatgpt.tokens.use.direct";
    private static final SecureRandom random=new SecureRandom();
    private static final Base64.Decoder decode=Base64.getUrlDecoder();
    private final SharedPreferences prefs;
    private volatile ServerSocket listener;
    private String access,refresh,client,subject,model;
    private long expiry;
    private final ArrayList<JSONObject> turns=new ArrayList<>();
    final LinkedHashMap<String,String> models=new LinkedHashMap<>();
    ChatSession(SharedPreferences prefs){this.prefs=prefs;}
    static class Failure extends IOException { Failure(String s){super(s);} }
    static void require(boolean ok,String reason)throws Failure{if(!ok)throw new Failure(reason);}
    static String b64(byte[] bytes){return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);}
    static String secret(){byte[] b=new byte[32];random.nextBytes(b);return b64(b);}
    static String form(String... pairs)throws Exception{
        StringJoiner f=new StringJoiner("&");
        for(int i=0;i<pairs.length;i+=2)f.add(pairs[i]+"="+URLEncoder.encode(pairs[i+1],"UTF-8"));
        return f.toString();
    }
    static HttpsURLConnection connect(String url,String token,String body,boolean json)throws Exception{
        HttpsURLConnection h=(HttpsURLConnection)new URL(url).openConnection();
        h.setInstanceFollowRedirects(false);h.setUseCaches(false);h.setConnectTimeout(15000);h.setReadTimeout(65000);
        if(token!=null)h.setRequestProperty("Authorization","Bearer "+token);
        if(body!=null){
            h.setRequestMethod("POST");h.setDoOutput(true);
            h.setRequestProperty("Content-Type",json?"application/json":"application/x-www-form-urlencoded");
            if(json)h.setRequestProperty("Accept","text/event-stream");
            try(OutputStream o=h.getOutputStream()){o.write(body.getBytes(StandardCharsets.UTF_8));}
        }
        int code=h.getResponseCode();
        if(code<200||code>=300){
            String requestId=h.getHeaderField("x-request-id");
            String errorCode="";
            try(InputStream error=h.getErrorStream()){
                if(error!=null){
                    ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buf=new byte[1024];int n;
                    while(bytes.size()<8192&&(n=error.read(buf))!=-1)bytes.write(buf,0,n);
                    JSONObject bodyError=new JSONObject(bytes.toString("UTF-8"));
                    JSONObject nested=bodyError.optJSONObject("error");
                    String raw=nested!=null?nested.optString("code"):bodyError.optString("error");
                    if(raw.matches("[a-z][a-z0-9_]{0,79}"))errorCode=raw;
                }
            }catch(Exception ignored){}finally{h.disconnect();}
            String stage=url.endsWith("/models")?"Model list":url.endsWith("/responses")?"ChatGPT reply":"Authorization";
            String why=code==429?"Usage or rate limit reached. Check ChatGPT settings.":code==403?"Permission denied. Check workspace and plan permissions.":code==401?"Sign in again.":code==400?"Request rejected. Retry sign-in or another model.":"Try again later.";
            throw new Failure(stage+" (HTTP "+code+"). "+why+(errorCode.isEmpty()?"":" Code: "+errorCode)+(requestId!=null&&requestId.matches("[A-Za-z0-9_-]{1,100}")?" Request ID: "+requestId:""));
        }
        return h;
    }
    static JSONObject fetch(String url,String token,String body)throws Exception{
        HttpsURLConnection h=connect(url,token,body,false);
        try(BufferedReader r=new BufferedReader(new InputStreamReader(h.getInputStream(),StandardCharsets.UTF_8))){
            StringBuilder b=new StringBuilder();String l;
            while((l=r.readLine())!=null){b.append(l);require(b.length()<2000000,"Unexpected server response.");}
            return new JSONObject(b.toString());
        }finally{h.disconnect();}
    }
    static JSONObject part(String x)throws Exception{return new JSONObject(new String(decode.decode(x),StandardCharsets.UTF_8));}
    static String verify(String jwt,String client,String nonce,JSONArray keys)throws Exception{
        String[] p=jwt.split("\\.",-1);String bad="Could not verify OpenAI identity.";
        require(p.length==3,bad);JSONObject header=part(p[0]);require("RS256".equals(header.getString("alg")),bad);
        boolean valid=false;
        for(int i=0;i<keys.length();i++){
            JSONObject k=keys.getJSONObject(i);
            if(!header.getString("kid").equals(k.optString("kid"))||!"RSA".equals(k.optString("kty")))continue;
            Signature s=Signature.getInstance("SHA256withRSA");
            s.initVerify(KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(
                new BigInteger(1,decode.decode(k.getString("n"))),new BigInteger(1,decode.decode(k.getString("e"))))));
            s.update((p[0]+"."+p[1]).getBytes(StandardCharsets.US_ASCII));
            valid=s.verify(decode.decode(p[2]));break;
        }
        require(valid,bad);JSONObject claims=part(p[1]);JSONArray aud=claims.optJSONArray("aud");
        boolean match=client.equals(claims.optString("aud"));
        if(aud!=null)for(int i=0;i<aud.length();i++)if(client.equals(aud.optString(i)))match=true;
        long now=System.currentTimeMillis()/1000;
        require(match&&client.equals(claims.optString("azp",client))&&(aud==null||aud.length()<2||claims.has("azp"))
          &&AUTH.equals(claims.optString("iss"))&&nonce.equals(claims.optString("nonce"))
          &&claims.optLong("exp")>now&&claims.optLong("nbf")<=now+30&&claims.optLong("iat")<=now+60&&!claims.optString("sub").isEmpty(),bad);
        return claims.getString("sub");
    }
    interface Open {void show(String url);}
    void cancel(){try{ServerSocket s=listener;if(s!=null)s.close();}catch(IOException ignored){}}
    static String line(InputStream in)throws Exception{
        StringBuilder b=new StringBuilder();while(b.length()<16384){int x=in.read();if(x<0||x==10)return b.toString().trim();b.append((char)x);}
        throw new IOException();
    }
    String phase="";
    java.util.function.Consumer<String> progress=x->{};
    void stage(String code,String message){phase=code+" · ";progress.accept(phase+message);}
    void testReturn(Open open)throws Exception{
        stage("B1","Waiting for browser return for up to 45 seconds.");
        String state=secret();
        try(ServerSocket ss=new ServerSocket(0,8,InetAddress.getByName("127.0.0.1"))){
            listener=ss;
            open.show("http://127.0.0.1:"+ss.getLocalPort()+"/auth/callback?state="+state);
            receive(ss,state,true);
        }finally{listener=null;}
    }
    static String receive(ServerSocket ss,String state,boolean test)throws Exception{
        long end=System.nanoTime()+(test?45L:480L)*1000000000L;
        while(System.nanoTime()<end){
            ss.setSoTimeout(1500);
            try(Socket s=ss.accept()){
                s.setSoTimeout(1200);InputStream in=new BufferedInputStream(s.getInputStream());
                String[] request=line(in).split(" ");String host="";
                for(int i=0;i<100;i++){String l=line(in);if(l.isEmpty())break;if(l.regionMatches(true,0,"Host:",0,5))host=l.substring(5).trim();}
                if(request.length!=3||!"GET".equals(request[0])||!request[1].startsWith("/auth/callback?")||!host.equals("127.0.0.1:"+ss.getLocalPort()))continue;
                String u="http://"+host+request[1];
                int matches=0;
                for(String part:request[1].substring(request[1].indexOf('?')+1).split("&")){
                    String[] kv=part.split("=",2);
                    if("state".equals(URLDecoder.decode(kv[0],"UTF-8"))){
                        if(kv.length!=2||!state.equals(kv[1])){matches=-1;break;}
                        matches++;
                    }
                }
                if(matches!=1||request[1].contains("#"))continue;
                String note=test?"Browser return works. Switch back to Altronics Voice.":"Return to Altronics Voice to check your account result. You may close this tab.";
                try{s.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/plain; charset=utf-8\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nContent-Length: "+note.getBytes(StandardCharsets.UTF_8).length+"\r\nConnection: close\r\n\r\n"+note).getBytes(StandardCharsets.UTF_8));}catch(IOException ignored){}
                return u;
            }catch(IOException|IllegalArgumentException e){
                if(ss.isClosed())throw new Failure("Browser return cancelled.");
                // Ignore a disconnected speculative socket or malformed request.
            }
        }
        throw new Failure(test?"Browser test timed out. Retry with Altronics and Chrome in split screen.":"No browser return received. Run Test browser return.");
    }
    static String authorizeUrl(String saved,String host,String redirect,String state,String nonce,String challenge,boolean reconsent)throws Exception{
        return AUTH+"/api/accounts/authorize?"+form("client_id",saved==null?"dynamic_agent_client":saved,"ext_agent_host_id",host,
             "response_type","code","redirect_uri",redirect,"scope","openid profile email offline_access resource.invoke "+SCOPE,
             "resource",API,"state",state,"nonce",nonce,"code_challenge_method","S256","code_challenge",challenge)
             +(saved==null?"&agent_name_hint=Altronics%20Voice":"")+(saved!=null&&reconsent?"&prompt=consent":"");
    }
    void login(boolean fresh,boolean reconsent,Open open)throws Exception{
        stage("A0","Starting sign-in…");
        String host=prefs.getString("host",null);
        if(host==null){host="urn:uuid:"+UUID.randomUUID();require(prefs.edit().putString("host",host).commit(),"Cannot save installation ID.");}
        String saved=fresh?null:prefs.getString("client",null);
        String nonce=secret(),state=secret(),verifier=secret(),challenge=b64(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        Uri callback;String redirect;
        try(ServerSocket ss=new ServerSocket(0,4,InetAddress.getByName("127.0.0.1"))){
            listener=ss;redirect="http://127.0.0.1:"+ss.getLocalPort()+"/auth/callback";
            stage("A1","Waiting for browser consent and return. Timeout in eight minutes.");
            open.show(authorizeUrl(saved,host,redirect,state,nonce,challenge,reconsent));
            callback=Uri.parse(receive(ss,state,false));
            stage("A2","Checking browser return…");
            require(callback.getQueryParameters("state").size()==1&&state.equals(callback.getQueryParameter("state")),"Invalid browser return.");
        }finally{listener=null;}
        require(callback.getQueryParameters("error").isEmpty(),"Authorization declined or unavailable. Check the selected workspace and ChatGPT plan permissions.");
        require(callback.getQueryParameters("code").size()==1&&callback.getQueryParameters("client_id").size()<=1,"Incomplete or malformed browser return.");
        String issued=callback.getQueryParameter("client_id"),code=callback.getQueryParameter("code");
        if(issued==null)issued=saved;
        require(issued!=null&&!issued.isEmpty()&&!"dynamic_agent_client".equals(issued)&&(saved==null||saved.equals(issued))&&code!=null&&!code.isEmpty(),"Incomplete sign-in. Try again.");
        stage("A3","Exchanging sign-in code…");
        JSONObject tokens=fetch(AUTH+"/api/accounts/oauth/token",null,form("grant_type","authorization_code","client_id",issued,"code",code,"code_verifier",verifier,"redirect_uri",redirect,"resource",API));
        stage("A4","Checking identity…");
        String sub=verify(tokens.getString("id_token"),issued,nonce,fetch(AUTH+"/.well-known/jwks.json",null,null).getJSONArray("keys"));
        require(saved==null||sub.equals(prefs.getString("sub","")),"Different account. Use another workspace.");
        client=issued;subject=sub;prefs.edit().putString("client",client).putString("sub",sub).apply();
        stage("A5","Checking plan permission…");
        install(tokens,false);
        stage("A6","Loading available models…");
        JSONArray list=fetch(API+"/models",access,null).getJSONArray("models");
        models.clear();for(int i=0;i<list.length();i++){JSONObject m=list.getJSONObject(i);if("list".equals(m.optString("visibility")))models.put(m.getString("slug"),m.optString("display_name",m.getString("slug")));}
        require(!models.isEmpty(),"Signed in, but no eligible model was listed for this workspace.");
        model=models.keySet().iterator().next();clear();
    }
    private void install(JSONObject t,boolean rotating)throws Exception{
        require(Arrays.asList(t.optString("scope",rotating?SCOPE:"").split(" ")).contains(SCOPE),"Signed in, but ChatGPT plan usage was not granted. Check workspace eligibility and consent.");
        require("bearer".equalsIgnoreCase(t.optString("token_type","Bearer")),"Unsupported sign-in response.");
        access=t.getString("access_token");refresh=t.optString("refresh_token",rotating?refresh:null);
        expiry=System.currentTimeMillis()+1000L*t.optLong("expires_in",3600);
    }
    void logout()throws Exception{
        String r=refresh,c=client;refresh=null;access=null;model=null;models.clear();clear();
        if(r!=null&&!r.isEmpty())connect(AUTH+"/api/accounts/oauth/revoke",null,form("token",r,"token_type_hint","refresh_token","client_id",c),false).disconnect();
    }
    void clear(){turns.clear();}
    String modelName(){return models.get(model);}
    void choose(String slug){if(models.containsKey(slug)){model=slug;clear();}}
    String ask(String prompt,String question,boolean probe)throws Exception{
        if(System.currentTimeMillis()+45000>=expiry){
            require(refresh!=null,"Session expired. Sign in again.");
            install(fetch(AUTH+"/api/accounts/oauth/token",null,form("grant_type","refresh_token","client_id",client,"refresh_token",refresh,"resource",API)),true);
        }
        JSONArray messages=new JSONArray();if(!probe)for(JSONObject t:turns)messages.put(t);
        JSONObject q=new JSONObject().put("role","user").put("content",question);messages.put(q);
        JSONObject body=new JSONObject().put("model",model).put("stream",true).put("store",false).put("input",messages).put("instructions",prompt);
        HttpsURLConnection h=connect(API+"/responses",access,body.toString(),true);
        try(BufferedReader r=new BufferedReader(new InputStreamReader(h.getInputStream(),StandardCharsets.UTF_8))){
            String answer=stream(r);
            if(!probe){turns.add(q);turns.add(new JSONObject().put("role","assistant").put("content",answer));while(turns.size()>12)turns.remove(0);}
            return answer;
        }finally{h.disconnect();}
    }
    static String stream(BufferedReader r)throws Exception{
        StringBuilder text=new StringBuilder();String line;
        while((line=r.readLine())!=null){
            if(!line.startsWith("data:"))continue;
            String value=line.substring(5).trim();if(value.equals("[DONE]"))break;
            JSONObject e=new JSONObject(value);String type=e.optString("type");
            if(type.equals("response.output_text.delta")||type.equals("response.refusal.delta"))text.append(e.getString("delta"));
            if(type.equals("response.completed")){require(!text.toString().trim().isEmpty(),"No spoken text returned.");return text.toString().trim();}
            if(type.equals("response.failed")||type.equals("response.incomplete")||type.equals("error"))throw new Failure("ChatGPT could not complete the reply. Check plan usage or choose another model.");
            require(text.length()<100000,"Reply too long. Ask a shorter question.");
        }
        throw new Failure("Reply interrupted. No completed response received.");
    }
}
