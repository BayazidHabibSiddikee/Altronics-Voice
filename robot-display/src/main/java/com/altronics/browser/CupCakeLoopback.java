package com.altronics.browser;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.java_websocket.WebSocket;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.drafts.Draft;
import org.java_websocket.drafts.Draft_6455;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.handshake.ServerHandshake;
import org.java_websocket.protocols.Protocol;
import org.java_websocket.server.WebSocketServer;
import org.json.JSONObject;

/** Socket-level display fixture. It cannot address a physical board or accept arbitrary commands. */
final class CupCakeLoopback {
    private static final String DEVICE="mock-display";
    private static Draft_6455 draft(){
        return new Draft_6455(Collections.emptyList(),Collections.singletonList(new Protocol("")),4096);
    }
    static String token(){
        byte[] bytes=new byte[16];new SecureRandom().nextBytes(bytes);
        final char[] alphabet="0123456789abcdef".toCharArray();
        StringBuilder s=new StringBuilder(32);
        for(byte b:bytes){s.append(alphabet[(b>>>4)&15]);s.append(alphabet[b&15]);}
        return s.toString();
    }
    static String path(String token){return "/esp?device="+DEVICE+"&token="+token;}
    static final class Server extends WebSocketServer {
        private final String expected;
        private final CountDownLatch ready=new CountDownLatch(1), paired=new CountDownLatch(1);
        private final AtomicReference<WebSocket> peer=new AtomicReference<>();
        Server(String token)throws Exception{
            super(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),0),1,Collections.<Draft>singletonList(draft()));
            expected=path(token);
            setReuseAddr(false);
            setConnectionLostTimeout(5);
        }
        boolean awaitReady()throws InterruptedException{return ready.await(3,TimeUnit.SECONDS)&&getPort()>0;}
        boolean awaitPaired()throws InterruptedException{return paired.await(3,TimeUnit.SECONDS)&&peer.get()!=null;}
        @Override public void onStart(){ready.countDown();}
        @Override public void onOpen(WebSocket socket,ClientHandshake handshake){
            InetAddress address=socket.getRemoteSocketAddress().getAddress();
            if(address==null||!address.isLoopbackAddress()||!expected.equals(handshake.getResourceDescriptor())||
                !peer.compareAndSet(null,socket)){
                socket.close(1008,"Fixture permission required");return;
            }
        }
        @Override public void onMessage(WebSocket socket,String message){
            if(peer.get()!=socket)return;
            try{
                JSONObject j=new JSONObject(message);
                if(!"status".equals(j.optString("type"))||!(j.opt("payload") instanceof String)||message.length()>1024){
                    socket.close(1008,"Status only");return;
                }
                JSONObject p=new JSONObject(j.getString("payload"));
                if(!"connected".equals(p.optString("state")))throw new IllegalArgumentException();
                paired.countDown();
            }catch(Exception invalid){socket.close(1008,"Invalid fixture status");}
        }
        @Override public void onMessage(WebSocket socket,ByteBuffer data){socket.close(1008,"Binary input disabled");}
        @Override public void onClose(WebSocket socket,int code,String reason,boolean remote){peer.compareAndSet(socket,null);}
        @Override public void onError(WebSocket socket,Exception error){if(socket==null)ready.countDown();else socket.close(1011,"Fixture error");}
        void sendFace(VoiceFaceState.Pose face)throws Exception{
            WebSocket socket=peer.get();
            if(paired.getCount()!=0||socket==null||!socket.isOpen())throw new IllegalStateException("No paired display");
            socket.send(CupCakeFaceWire.pack(face,System.currentTimeMillis()));
        }
    }
    static final class MockBoard extends WebSocketClient {
        private final CountDownLatch received=new CountDownLatch(1);
        private final AtomicReference<VoiceFaceState.Pose> pose=new AtomicReference<>();
        MockBoard(int port,String token){
            super(URI.create("ws://127.0.0.1:"+port+path(token)),draft(),Collections.emptyMap(),2000);
            setConnectionLostTimeout(5);
        }
        @Override public void onOpen(ServerHandshake handshake){
            // Match the firmware's status envelope without any real SSID/IP/telemetry.
            send("{\"type\":\"status\",\"payload\":\"{\\\"state\\\":\\\"connected\\\"}\",\"timestamp\":0}");
        }
        @Override public void onMessage(String text){
            try{pose.set(CupCakeFaceWire.unpack(text));}
            catch(Exception bad){close(1008,"Unexpected frame");}
            finally{received.countDown();}
        }
        @Override public void onMessage(ByteBuffer data){close(1008,"Board mock supports display only");}
        @Override public void onClose(int code,String reason,boolean remote){received.countDown();}
        @Override public void onError(Exception error){received.countDown();}
        VoiceFaceState.Pose awaitFace()throws InterruptedException{
            return received.await(3,TimeUnit.SECONDS)?pose.get():null;
        }
    }
    static VoiceFaceState.Pose exchange(VoiceFaceState.Pose target)throws Exception{
        String token=token();
        Server server=new Server(token);
        MockBoard board=null;
        try{
            server.start();
            if(!server.awaitReady())throw new IllegalStateException("Fixture failed to start");
            board=new MockBoard(server.getPort(),token);
            board.connect();
            if(!server.awaitPaired())throw new IllegalStateException("Mock board did not pair");
            server.sendFace(target);
            VoiceFaceState.Pose received=board.awaitFace();
            if(received!=target)throw new IllegalStateException("Display mismatch");
            return received;
        }finally{
            if(board!=null)board.close();
            // Thread interruption must not skip closure of the fixture sockets.
            boolean interrupted=Thread.interrupted();
            try{server.stop(500);}finally{if(interrupted)Thread.currentThread().interrupt();}
        }
    }
    private CupCakeLoopback(){}
}
