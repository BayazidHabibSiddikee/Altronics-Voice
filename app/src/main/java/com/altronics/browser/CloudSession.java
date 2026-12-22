package com.altronics.browser;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.*;

final class CloudSession {
    static final String ORIGIN="https://altronics-voice-v04-test.2208053-mte-ruet.workers.dev";
    static final String[] PROVIDERS={"cloudflare","openai","gemini","claude"};
    static final String[] LABELS={"Cloudflare","GPT","Gemini","Claude"};
    static final String KEY="altronics_pilot_session_v1";
    final SharedPreferences prefs;
    private volatile String token;
    record GoogleFlow(String id,String proof,String url){}
    CloudSession(SharedPreferences prefs) {
        this.prefs=prefs;
        try {
            String stored=prefs.getString(KEY,"");
            if(!stored.isEmpty()){
                byte[] blob=Base64.decode(stored,Base64.NO_WRAP);
                if(blob.length<29)throw new IOException("Invalid saved session");
                Cipher c=cipher();
                c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,blob,0,12));
                String value=new String(c.doFinal(blob,12,blob.length-12),StandardCharsets.UTF_8);
                if(value.matches("[0-9a-f]{64}"))token=value;
                else throw new IOException("Invalid saved session");
            }
        }catch(Exception ex){forget();}
    }
    static String label(String id){
        for(int i=0;i<PROVIDERS.length;i++)if(PROVIDERS[i].equals(id))return LABELS[i];
        return "Unknown provider";
    }
    private static Cipher cipher()throws Exception{return Cipher.getInstance("AES/GCM/NoPadding");}
    private static SecretKey key()throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.getKey(KEY,null) instanceof SecretKey k)return k;
        KeyGenerator k=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        k.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return k.generateKey();
    }
    private void remember(String value) {
        token=value;
        try {
            Cipher c=cipher();c.init(Cipher.ENCRYPT_MODE,key());
            byte[] iv=c.getIV(), ct=c.doFinal(value.getBytes(StandardCharsets.UTF_8));
            if(iv.length!=12)throw new IOException("Unexpected encryption IV");
            byte[] blob=new byte[iv.length+ct.length];
            System.arraycopy(iv,0,blob,0,iv.length);System.arraycopy(ct,0,blob,iv.length,ct.length);
            prefs.edit().putString(KEY,Base64.encodeToString(blob,Base64.NO_WRAP)).apply();
        }catch(Exception unavailable){prefs.edit().remove(KEY).apply();} // memory-only fallback
    }
    boolean signedIn(){return token!=null;}
    void forget(){token=null;prefs.edit().remove(KEY).apply();}
    JSONObject activate(String code)throws Exception {
        String cleaned=code.trim();
        if(!cleaned.matches("[a-f0-9]{64}"))throw new ChatSession.Failure("Enter a valid 64-character tester code.");
        String value=request("/auth/activate",new JSONObject().put("code",cleaned).put("device",device()),false).optString("token");
        if(!value.matches("[0-9a-f]{64}"))throw new ChatSession.Failure("The server did not return a usable session.");
        remember(value);return providers();
    }
    private String device(){
        String device=prefs.getString("pilotDevice","");
        if(device.isEmpty()){device=UUID.randomUUID().toString();prefs.edit().putString("pilotDevice",device).apply();}
        return device;
    }
    boolean googleReady()throws Exception{return request("/health",null,false).optBoolean("google");}
    GoogleFlow startGoogle()throws Exception{
        byte[] bytes=new byte[32];new java.security.SecureRandom().nextBytes(bytes);
        StringBuilder proof=new StringBuilder();
        for(byte b:bytes)proof.append(String.format(Locale.ROOT,"%02x",b&255));
        JSONObject r=request("/auth/start",new JSONObject().put("device",device()).put("proof",proof.toString()),false);
        String id=r.getString("id"),url=r.getString("url");
        URI u=new URI(url);
        if(!id.matches("[0-9a-f]{64}")||!"https".equals(u.getScheme())||
           !"accounts.google.com".equals(u.getHost())||u.getPort()!=-1||u.getUserInfo()!=null||
           !"/o/oauth2/v2/auth".equals(u.getPath()))
            throw new ChatSession.Failure("Unexpected Google sign-in address.");
        return new GoogleFlow(id,proof.toString(),url);
    }
    boolean finishGoogle(GoogleFlow flow)throws Exception{
        JSONObject r=request("/auth/poll",new JSONObject().put("id",flow.id()).put("proof",flow.proof()),false);
        if(r.optBoolean("pending"))return false;
        String value=r.optString("token");
        if(!value.matches("[0-9a-f]{64}"))throw new ChatSession.Failure("Google sign-in did not return a session.");
        remember(value);return true;
    }
    JSONObject providers()throws Exception{return request("/providers",null,true).getJSONObject("providers");}
    JSONObject chat(String text,int persona,boolean bn,List<String> providers,Map<String,JSONArray> history)throws Exception{
        if(text.getBytes(StandardCharsets.UTF_8).length>2048)throw new ChatSession.Failure("Please shorten the question.");
        JSONObject context=new JSONObject();
        for(String id:providers)if(history.containsKey(id))context.put(id,history.get(id));
        JSONObject payload=new JSONObject().put("text",text).put("persona",persona)
            .put("language",bn?"bn":"en").put("providers",new JSONArray(providers)).put("history",context);
        while(payload.toString().getBytes(StandardCharsets.UTF_8).length>7900&&context.length()>0)
            context.remove(context.keys().next());
        return request("/chat",payload,true);
    }
    void logout()throws Exception{
        try{if(signedIn())request("/auth/logout",new JSONObject(),true);}finally{forget();prefs.edit().remove("pilotDevice").apply();}
    }
    private JSONObject request(String path,JSONObject body,boolean authenticated)throws Exception {
        if(authenticated&&token==null)throw new ChatSession.Failure("Activate your tester session first.");
        HttpURLConnection c=(HttpURLConnection)new URL(ORIGIN+path).openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(9000);c.setReadTimeout(35000);
            c.setRequestProperty("Accept","application/json");
            if(authenticated)c.setRequestProperty("Authorization","Bearer "+token);
            if(body!=null){
                c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
                byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(bytes.length);
                try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            }
            int status=c.getResponseCode();
            if(status==401&&authenticated){forget();throw new ChatSession.Failure("Tester session expired. Activate a new code.");}
            if(status>=300&&status<400)throw new ChatSession.Failure("Unexpected redirect from the pilot server.");
            String raw;
            try(InputStream in=status>=400?c.getErrorStream():c.getInputStream()){
                if(in==null)throw new IOException("No reply");
                ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;
                while((n=in.read(buffer))!=-1){if(out.size()+n>90000)throw new IOException("Reply too large");out.write(buffer,0,n);}
                raw=new String(out.toByteArray(),StandardCharsets.UTF_8);
            }
            JSONObject j=new JSONObject(raw);
            if(status>=400){
                String message=switch(status){
                    case 401 -> path.equals("/auth/poll")?"Google sign-in expired. Please start again.":"That tester code is invalid, expired, or already used.";
                    case 503 -> "Google sign-in is not configured on this pilot.";
                    case 409 -> "Provider setup or device registration changed. Refresh or contact Altronics.";
                    case 429 -> "Daily limit reached or AI is paused.";
                    default -> "Pilot server could not complete the request. No automatic retry.";
                };
                throw new ChatSession.Failure(message);
            }
            return j;
        }finally{c.disconnect();}
    }
}
