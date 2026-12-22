package com.altronics.liverelay;

import java.net.URI;
import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.function.Consumer;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.drafts.Draft_6455;
import org.java_websocket.handshake.ServerHandshake;

/** Debug fixture only; this app cannot connect to production or a remote address. */
final class RelaySocket extends WebSocketClient implements CallTransport {
    static final URI FIXTURE=URI.create("ws://127.0.0.1:8787/v1/live?provider=cloudflare&lang=en");
    private static final String AUTH="Bearer "+"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private final RelayState state;
    private final Consumer<String> notify;
    RelaySocket(RelayState state,Consumer<String> notify){
        super(FIXTURE,new Draft_6455(Collections.emptyList(),Collections.singletonList(new org.java_websocket.protocols.Protocol("")),1_000_000),
            Collections.singletonMap("Authorization",AUTH),4000);
        this.state=state;this.notify=notify;
    }
    @Override public void onOpen(ServerHandshake ignored){
        if(state.closed()){close();return;}
        send("{\"type\":\"start_call\"}");
    }
    @Override public void onMessage(String data){state.control(data);}
    @Override public void onMessage(ByteBuffer data){
        if(data.remaining()>768000){state.close();close();return;}
        byte[] pcm=new byte[data.remaining()];data.get(pcm);state.audio(pcm);
    }
    @Override public void onClose(int code,String reason,boolean remote){state.close();notify.accept("Disconnected");}
    @Override public void onError(Exception error){state.close();notify.accept("Cannot reach local relay");}
    @Override public void capture(byte[] pcm){
        // Drop under congestion rather than sending a burst of backed-up microphone frames.
        if(state.ready()&&isOpen()&&!hasBufferedData())send(pcm);
    }
    @Override public void hangup(){
        state.close();
        if(isOpen()){
            try{send("{\"type\":\"end_call\"}");}catch(RuntimeException ignored){}
        }
        close();
    }
}
