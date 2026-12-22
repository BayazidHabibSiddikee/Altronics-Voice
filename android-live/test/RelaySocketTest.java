package com.altronics.liverelay;

import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

public final class RelaySocketTest {
    private static void check(boolean expected,String message){if(!expected)throw new AssertionError(message);}
    private static void until(BooleanSupplier condition,String message)throws InterruptedException{
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        while(!condition.getAsBoolean()&&System.nanoTime()<deadline)Thread.sleep(10);
        check(condition.getAsBoolean(),message);
    }
    private static void frames(RelaySocket socket,int value,int count)throws InterruptedException{
        byte[] pcm=new byte[640];
        for(int i=0;i<pcm.length;i+=2){pcm[i]=(byte)value;pcm[i+1]=(byte)(value>>8);}
        for(int i=0;i<count;i++){socket.capture(pcm);Thread.sleep(20);}
    }
    public static void main(String[] args)throws Exception{
        RelayState unit=new RelayState(s->{});
        unit.control("{\"type\":\"status\",\"status\":\"listening\"}");
        check(!unit.ready(),"listening alone must not start the mic");
        unit.control("{\"type\":\"audio_config\",\"format\":\"mp3\",\"sampleRate\":16000}");
        check(unit.closed(),"wrong format must close");
        RelayState late=new RelayState(s->{});
        late.control("{\"type\":\"audio_config\",\"format\":\"pcm16\",\"sampleRate\":16000}");
        late.close();
        late.control("{\"type\":\"status\",\"status\":\"listening\"}");
        check(!late.ready(),"late readiness after End must not start the mic");
        RelayState state=new RelayState(s->{});
        RelaySocket socket=new RelaySocket(state,s->{});
        try{
            socket.connect();
            until(state::ready,"Android protocol handshake did not open");
            frames(socket,2200,7);
            frames(socket,0,20);
            until(()->state.pending()>=95000,"first tone did not arrive");
            byte[] first=state.pull(640);
            check(first!=null,"first tone must be readable");
            final int epoch=state.generation();
            frames(socket,2200,7); // no quiet yet, so this can only be the interrupt
            until(()->state.generation()>epoch,"speech onset did not invalidate first playback");
            check(state.pending()==0,"interrupted tone must be removed from the playback queue");
            state.audio(new byte[]{11,0});
            check(state.pending()==0,"audio before the next speaking event must be discarded");
            frames(socket,0,20);
            until(()->state.pending()>=95000,"second tone did not arrive after interruption");
            byte[] second=state.pull(640);
            check(second!=null&&!java.util.Arrays.equals(first,second),"later reply must have different PCM");
            socket.hangup();
            until(state::closed,"end did not close the session");
            check(!state.ready()&&state.pending()==0&&state.pull(640)==null,"closed state must not produce audio");
        }finally{socket.close();}
        System.out.println("Android protocol + actual local Worker socket passed: first PCM arrived, speech onset flushed it, second PCM played through the queue, and End blocked further audio.");
    }
}
