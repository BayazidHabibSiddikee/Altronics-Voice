package com.altronics.browser;
import java.io.*;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
class VoiceTest {
 static int count;
 static void check(boolean x){if(!x)throw new AssertionError();count++;}
 interface Task { void go()throws Exception; }
 static void reject(Task x)throws Exception{try{x.go();throw new AssertionError();}catch(ChatSession.Failure e){count++;}}
 static String b(String s){return ChatSession.b64(s.getBytes(StandardCharsets.UTF_8));}
 static String stream(String s)throws Exception{return ChatSession.stream(new BufferedReader(new StringReader(s)));}
 public static void main(String[] args)throws Exception{
   String d="data: {\"type\":\"response.output_text.delta\",\"delta\":\"Hello\"}\n\n";
   check(stream(d+d+"data: {\"type\":\"response.completed\"}\n").equals("HelloHello"));
   reject(()->stream(d));reject(()->stream(d+"data: [DONE]\n"));
   for(String t:new String[]{"error","response.failed","response.incomplete"})reject(()->stream(d+"data: {\"type\":\""+t+"\"}\n"));
   KeyPairGenerator g=KeyPairGenerator.getInstance("RSA");g.initialize(2048);KeyPair pair=g.generateKeyPair();
   RSAPublicKey key=(RSAPublicKey)pair.getPublic();
   JSONArray keys=new JSONArray().put(new JSONObject().put("kid","fixture").put("kty","RSA").put("n",ChatSession.b64(key.getModulus().toByteArray())).put("e",ChatSession.b64(key.getPublicExponent().toByteArray())));
   JSONObject claims=new JSONObject().put("iss",ChatSession.AUTH).put("nonce","n").put("aud","local").put("sub","sample").put("exp",System.currentTimeMillis()/1000+90);
   String data=b("{\"alg\":\"RS256\",\"kid\":\"fixture\"}")+"."+b(claims.toString());
   Signature signer=Signature.getInstance("SHA256withRSA");signer.initSign(pair.getPrivate());signer.update(data.getBytes(StandardCharsets.US_ASCII));
   String jwt=data+"."+ChatSession.b64(signer.sign());
   check(ChatSession.verify(jwt,"local","n",keys).equals("sample"));
   reject(()->ChatSession.verify(jwt,"other","n",keys));reject(()->ChatSession.verify(jwt,"local","other",keys));
   reject(()->ChatSession.verify(jwt,"local","n",new JSONArray()));
   check(ChatSession.secret().length()==43);
   check(ChatSession.form("scope","openid profile").equals("scope=openid+profile"));
   System.out.println(count+" session fixture checks passed");
 }
}
