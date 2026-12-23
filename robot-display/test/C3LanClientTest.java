package com.altronics.browser;
import java.io.*;
import java.net.*;
import java.util.concurrent.TimeUnit;
final class C3LanClientTest{
    static byte[] key(){return C3LanClient.parseKey("000102030405060708090a0b0c0d0e0f");}
    static void require(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        for(String s:new String[]{"8.8.8.8","127.0.0.1","192.168.01.1","localhost","169.254.1.1","172.32.0.1","10.0.0.999"}){
            try{C3LanClient.privateAddress(s);throw new AssertionError(s);}catch(IllegalArgumentException expected){}
        }
        require(C3LanClient.privateAddress("192.168.1.1").getHostAddress().equals("192.168.1.1"));
        Process server=new ProcessBuilder(args[0]).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        try{
            BufferedReader input=new BufferedReader(new InputStreamReader(server.getInputStream()));
            int p=Integer.parseInt(input.readLine());InetAddress loop=InetAddress.getByAddress(new byte[]{127,0,0,1});
            try(C3LanClient client=new C3LanClient(loop,p,key())){
                for(String pose:new String[]{"neutral","happy","sad","thinking"})require(client.exchange(pose));
                try(C3LanClient wrong=new C3LanClient(loop,p,new byte[16])){try{wrong.exchange("happy");throw new AssertionError("wrong key");}catch(IOException expected){}}
                try{client.exchange("happy");throw new AssertionError("forged ACK");}catch(IOException expected){}
                require(!client.exchange("happy"));
            }
            require(server.waitFor(3,TimeUnit.SECONDS)&&server.exitValue()==0);
            System.out.println("PASS: actual Java -> C++ TCP; four faces, bad key, forged ACK, absent OLED, private IPv4; C++ replay and malformed request rejected");
        }finally{server.destroyForcibly();}
    }
}
