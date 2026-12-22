package com.altronics.browser;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.net.*;
import java.io.*;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
final class CloudSession {
    static final String BASE="https://altronics-voice-v04-test.2208053-mte-ruet.workers.dev";
    private final SharedPreferences prefs;
    private String credential;
    private volatile boolean cancelled;
    CloudSession(SharedPreferences p){prefs=p;}
    boolean hasSaved(){return prefs.contains("cloudEncrypted");}
    private String device(){String d=prefs.getString("cloudDevice",null);if(d==null){d=UUID.randomUUID().toString();prefs.edit().putString("cloudDevice",d).commit();}return d;}
    private javax.crypto.SecretKey key()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias("altronics-cloud-session")){
            KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder("altronics-cloud-session",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());gen.generateKey();
        }return (javax.crypto.SecretKey)ks.getKey("altronics-cloud-session",null);
    }
    void install(JSONObject r)throws Exception{
        String value=r.getString("token");if(!value.matches("[a-f0-9]{64}"))throw new IOException("Invalid session");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());byte[] enc=c.doFinal(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if(!prefs.edit().putString("cloudEncrypted",Base64.getEncoder().encodeToString(enc)).putString("cloudIV",Base64.getEncoder().encodeToString(c.getIV())).commit())throw new IOException("Cannot save session");
        credential=value;
    }
    void restore()throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.getDecoder().decode(prefs.getString("cloudIV",""))));
        credential=new String(c.doFinal(Base64.getDecoder().decode(prefs.getString("cloudEncrypted",""))),java.nio.charset.StandardCharsets.UTF_8);me();
    }
    void forget(){credential=null;prefs.edit().remove("cloudEncrypted").remove("cloudIV").apply();}
    JSONObject request(String path,JSONObject data)throws Exception{
        HttpsURLConnection h=(HttpsURLConnection)new URL(BASE+path).openConnection();h.setInstanceFollowRedirects(false);h.setConnectTimeout(15000);h.setReadTimeout(90000);
        try{if(credential!=null)h.setRequestProperty("Authorization","Bearer "+credential);if(data!=null){h.setRequestMethod("POST");h.setDoOutput(true);h.setRequestProperty("Content-Type","application/json");try(OutputStream o=h.getOutputStream()){o.write(data.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}}
            int status=h.getResponseCode();InputStream s=status>=200&&status<300?h.getInputStream():h.getErrorStream();ByteArrayOutputStream buf=new ByteArrayOutputStream();
            if(s!=null)try(InputStream in=s){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(buf.size()+n>65536)throw new IOException();buf.write(b,0,n);}}
            JSONObject r=new JSONObject(buf.toString("UTF-8"));
            if(status<200||status>=300){if(status==401&&credential!=null)forget();throw new ChatSession.Failure("HTTP "+status+" · "+r.optString("error","Cloud request failed"));}
            return r;
        }finally{h.disconnect();}
    }
    void activate(String code)throws Exception{install(request("/auth/activate",new JSONObject().put("code",code.trim()).put("device",device())));}
    interface Browser{void open(String url);}
    void google(Browser browser)throws Exception{
        cancelled=false;String proof=UUID.randomUUID().toString().replace("-","")+UUID.randomUUID().toString().replace("-","");
        JSONObject start=request("/auth/start",new JSONObject().put("device",device()).put("proof",proof));String url=start.getString("url");
        if(!BrowserCore.isGoogleAuth(url))throw new IOException("Invalid sign-in URL");
        browser.open(url);long stop=System.nanoTime()+600000000000L;
        while(!cancelled&&System.nanoTime()<stop){Thread.sleep(3000);JSONObject r=request("/auth/poll",new JSONObject().put("id",start.getString("id")).put("proof",proof));if(r.has("token")){install(r);return;}}
        throw new ChatSession.Failure("Google sign-in cancelled or expired.");
    }
    void cancel(){cancelled=true;}
    String me()throws Exception{JSONObject j=request("/me",null);return "Today: "+j.getInt("used")+" / "+j.getInt("limit")+" replies";}
    boolean active(){return credential!=null;}
    void logout()throws Exception{try{request("/auth/logout",new JSONObject());}finally{forget();}}
    String ask(int persona,boolean bangla,String text)throws Exception{return request("/chat",new JSONObject().put("persona",persona).put("language",bangla?"bn":"en").put("text",text)).getString("answer");}
}
