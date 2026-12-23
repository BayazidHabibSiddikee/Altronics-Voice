package com.altronics.browser;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Display-only, local IPv4, per-connection challenge and authenticated ACK. No model or audio calls. */
final class C3LanClient implements Closeable {
    static final int PORT=8765;
    final byte[] key;
    private final InetAddress addr;
    private final int port;
    private Socket active;
    private boolean closed;
    static byte[] parseKey(String hex) {
        if(!hex.matches("[0-9a-f]{32}"))throw new IllegalArgumentException("Use the 32 lowercase hex characters printed by the board.");
        byte[] out=new byte[16];
        for(int i=0;i<16;i++)out[i]=(byte)Integer.parseInt(hex.substring(i*2,i*2+2),16);
        return out;
    }
    static InetAddress privateAddress(String value) throws IOException {
        if(!value.matches("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}"))throw new IllegalArgumentException("Enter the C3's private IPv4 address.");
        String[] parts=value.split("\\.");byte[] b=new byte[4];int[] n=new int[4];
        for(int i=0;i<4;i++){n[i]=Integer.parseInt(parts[i]);if(n[i]>255||!parts[i].equals(Integer.toString(n[i])))throw new IllegalArgumentException("Invalid IPv4 address.");b[i]=(byte)n[i];}
        if(!(n[0]==10||(n[0]==172&&n[1]>=16&&n[1]<=31)||(n[0]==192&&n[1]==168)))throw new IllegalArgumentException("Only private IPv4 addresses are supported.");
        return InetAddress.getByAddress(b);
    }
    C3LanClient(String ip,String keyHex) throws IOException {this(privateAddress(ip),PORT,parseKey(keyHex));}
    // Package-private fixture path; production UI always calls privateAddress above.
    C3LanClient(InetAddress addr,int port,byte[] key){this.addr=addr;this.port=port;this.key=key.clone();Arrays.fill(key,(byte)0);}
    static String sign(byte[] key,String text) throws Exception{
        Mac mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key,"HmacSHA256"));
        byte[] digest=mac.doFinal(text.getBytes(StandardCharsets.US_ASCII));
        char[] out=new char[digest.length*2];String table="0123456789abcdef";
        for(int i=0;i<digest.length;i++){out[2*i]=table.charAt((digest[i]>>4)&15);out[2*i+1]=table.charAt(digest[i]&15);}
        Arrays.fill(digest,(byte)0);return new String(out);
    }
    private static String readLine(Socket s) throws IOException {
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        long end=System.nanoTime()+2_000_000_000L;
        InputStream in=s.getInputStream();
        while(b.size()<120){
            long remain=end-System.nanoTime();
            if(remain<=0)throw new SocketTimeoutException("Timed out");
            s.setSoTimeout((int)Math.max(1,remain/1_000_000L));
            int c=in.read();
            if(c=='\n')return b.toString("US-ASCII");
            if(c<32||c>126)throw new IOException("Invalid protocol");
            b.write(c);
        }
        throw new IOException("Oversize response");
    }
    private static void sendLine(Socket s,String line) throws IOException{
        s.getOutputStream().write((line+"\n").getBytes(StandardCharsets.US_ASCII));
        s.getOutputStream().flush();
    }
    boolean exchange(String pose) throws Exception{
        if(!pose.matches("neutral|happy|sad|thinking"))throw new IllegalArgumentException("Unknown pose");
        final Socket socket=new Socket(Proxy.NO_PROXY); final byte[] local;
        synchronized(this){if(closed||active!=null){socket.close();throw new IOException("Connection unavailable");}active=socket;local=key.clone();}
        try(Socket s=socket){
            s.connect(new InetSocketAddress(addr,port),2000);
            String challenge=readLine(s);
            if(!challenge.matches("C3/1 [0-9a-f]{32}"))throw new IOException("Wrong robot protocol");
            String nonce=challenge.substring(5);
            sendLine(s,"C3/1 FACE "+pose+" "+sign(local,"c3-face-v1|"+nonce+"|"+pose));
            String ack=readLine(s);
            String[] split=ack.split(" ",-1);
            if(split.length!=5||!"C3/1".equals(split[0])||!"OK".equals(split[1])||!pose.equals(split[2])||
               !split[3].matches("panel-ready|panel-missing")||!split[4].matches("[0-9a-f]{64}"))throw new IOException("Invalid acknowledgement");
            String expected=sign(local,"c3-ack-v1|"+nonce+"|"+pose+"|"+split[3]);
            if(!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),split[4].getBytes(StandardCharsets.US_ASCII)))throw new IOException("Unauthenticated acknowledgement");
            return "panel-ready".equals(split[3]);
        } finally {Arrays.fill(local,(byte)0);synchronized(this){if(active==socket)active=null;}}
    }
    @Override public synchronized void close(){closed=true;Arrays.fill(key,(byte)0);if(active!=null)try{active.close();}catch(IOException ignored){}}
}
