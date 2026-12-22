package com.altronics.browser;
import java.io.*;
import java.net.*;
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
  String redirect="http://127.0.0.1:1455/auth/callback",hostId="urn:uuid:fixture";
  String url=ChatSession.authorizeUrl(null,hostId,redirect,"state","nonce","challenge",false);
  Map<String,String> params=new HashMap<>();
  for(String arg:new URI(url).getRawQuery().split("&")){
   String[] kv=arg.split("=",2);params.put(kv[0],URLDecoder.decode(kv[1],"UTF-8"));
  }
  check(url.startsWith("https://auth.openai.com/api/accounts/authorize?"));
  check(params.get("client_id").equals("dynamic_agent_client")&&params.get("agent_name_hint").equals("Altronics Voice"));
  check(params.get("redirect_uri").equals(redirect)&&params.get("ext_agent_host_id").equals(hostId));
  check(params.get("scope").equals("openid profile email offline_access resource.invoke chatgpt.tokens.use.direct"));
  check(params.get("resource").equals("https://api.openai.com/v1")&&params.get("response_type").equals("code"));
  check(params.get("state").equals("state")&&params.get("nonce").equals("nonce")&&params.get("code_challenge_method").equals("S256"));
  String returning=ChatSession.authorizeUrl("oaiapp_fixture",hostId,redirect,"s","n","c",false);
  check(returning.contains("client_id=oaiapp_fixture")&&!returning.contains("agent_name_hint")&&!returning.contains("prompt="));
  check(ChatSession.authorizeUrl("oaiapp_fixture",hostId,redirect,"s","n","c",true).endsWith("&prompt=consent"));
  try(ServerSocket ss=new ServerSocket(0,8,InetAddress.getByName("127.0.0.1"))){
   String callback="http://127.0.0.1:"+ss.getLocalPort()+"/auth/callback?state=httpfixture";
   java.util.concurrent.ExecutorService executor=java.util.concurrent.Executors.newSingleThreadExecutor();
   try{
    java.util.concurrent.Future<String> result=executor.submit(()->ChatSession.receive(ss,"httpfixture",true));
    HttpURLConnection h=(HttpURLConnection)new URL(callback).openConnection(Proxy.NO_PROXY);
    h.setConnectTimeout(3000);h.setReadTimeout(3000);
    try{
     check(h.getResponseCode()==200);
     check("no-store".equals(h.getHeaderField("Cache-Control")));
     byte[] body=h.getInputStream().readAllBytes();
     check(new String(body,StandardCharsets.UTF_8).contains("Browser return works")&&h.getContentLength()==body.length);
     check(result.get(3,java.util.concurrent.TimeUnit.SECONDS).equals(callback));
    }finally{h.disconnect();}
   }finally{executor.shutdownNow();}
  }
  if(args.length>0){
   try(ServerSocket ss=new ServerSocket(0,8,InetAddress.getByName("127.0.0.1"))){
    String callback="http://127.0.0.1:"+ss.getLocalPort()+"/auth/callback?state=browserfixture";
    Process browser=new ProcessBuilder(args[0],"--headless","--no-sandbox","--disable-dev-shm-usage","--disable-background-networking","--disable-component-update","--no-first-run","--dump-dom",callback).redirectError(ProcessBuilder.Redirect.DISCARD).start();
    try{
     check(ChatSession.receive(ss,"browserfixture",true).equals(callback));
     check(browser.waitFor(20,java.util.concurrent.TimeUnit.SECONDS));
     check(new String(browser.getInputStream().readAllBytes(),StandardCharsets.UTF_8).contains("Browser return works"));
    }finally{browser.destroyForcibly();}
   }
  }
  try(ServerSocket ss=new ServerSocket(0,8,InetAddress.getByName("127.0.0.1"))){
   String host="127.0.0.1:"+ss.getLocalPort();
   try(Socket dropped=new Socket("127.0.0.1",ss.getLocalPort())){dropped.setSoLinger(true,0);}
   for(String query:new String[]{"state=bad","state=ok&state=ok","%ZZ=1&state=ok","state=ok&probe=1"}){
    try(Socket sender=new Socket("127.0.0.1",ss.getLocalPort())){
     sender.getOutputStream().write(("GET /auth/callback?"+query+" HTTP/1.1\r\nHost: "+host+"\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
    }
   }
   check(ChatSession.receive(ss,"ok",true).equals("http://"+host+"/auth/callback?state=ok&probe=1"));
  }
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
