package com.altronics.liverelay;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MainActivity extends Activity {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private boolean visible,permissionArmed;
    private Call current;
    private TextView status;
    private Button start,stop;
    private final Runnable timeout=()->end("Local call timed out");
    private final class Call {
        final AtomicBoolean audioStarted=new AtomicBoolean();
        final RelayState state=new RelayState(message->ui.post(()->event(this,message)));
        final RelaySocket socket=new RelaySocket(state,message->ui.post(()->event(this,message)));
        boolean ending;
    }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScrollView scroll=new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(getResources().getDisplayMetrics().density*20);
        content.setPadding(pad,pad,pad,pad);
        scroll.addView(content);
        setContentView(scroll);
        TextView title=new TextView(this);title.setTextSize(24);title.setText("Altronics Local Voice Relay");content.addView(title);
        TextView descr=new TextView(this);descr.setTextSize(16);
        descr.setText("Test build. Connect by USB to the local fixture. Speak briefly, go quiet to hear a tone, then speak over it. Use wired headphones to avoid loudspeaker echo. No AI model, sign-in, or cloud connection.");
        content.addView(descr);
        status=new TextView(this);status.setText("Ready to test");status.setTextSize(18);content.addView(status);
        start=new Button(this);start.setText("Start local call");start.setOnClickListener(v->begin());content.addView(start);
        stop=new Button(this);stop.setText("End call");stop.setOnClickListener(v->end("Call ended"));stop.setEnabled(false);content.addView(stop);
    }
    private void begin(){
        if(!visible||current!=null)return;
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            permissionArmed=true;
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},11);
            return;
        }
        Call call=new Call();current=call;updateButtons();
        status.setText("Connecting to the USB relay…");
        ui.postDelayed(timeout,65000);
        try{call.socket.connect();}catch(RuntimeException e){end("Could not open local relay");}
        ui.postDelayed(()->{if(current==call&&!call.audioStarted.get())end("Local relay did not become ready");},6500);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        boolean armed=permissionArmed;permissionArmed=false;
        if(request!=11)return;
        if(armed&&visible&&grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)begin();
        else if(status!=null)status.setText("Tap Start to begin after granting microphone access.");
    }
    private void event(Call call,String message){
        if(current!=call||call.ending)return;
        if(call.state.closed()){end(message);return;}
        if(!visible){end("Screen closed");return;}
        if("Ready".equals(message)&&call.audioStarted.compareAndSet(false,true)){
            try{
                new Thread(new PhoneAudio(call.state,call.socket,done->ui.post(()->{
                    if(current!=call)return;
                    if(!call.ending){call.ending=true;call.socket.hangup();status.setText(done);}
                    finish(call);
                })),"altronics-audio").start();
            }catch(RuntimeException failed){call.audioStarted.set(false);end("Could not start audio");}
        }
        if("Playback interrupted".equals(message) && call.state.interruptions()>0) status.setText(message+" · "+call.state.interruptions());
        else if(!"listening".equals(message)||call.state.interruptions()==0)status.setText(message);
    }
    private void end(String message){
        Call call=current;
        if(call==null||call.ending)return;
        call.ending=true;
        ui.removeCallbacks(timeout);
        call.socket.hangup();status.setText(message);
        if(!call.audioStarted.get())finish(call);
        else updateButtons();
    }
    private void finish(Call call){
        if(current!=call)return;
        current=null;ui.removeCallbacks(timeout);updateButtons();
    }
    private void updateButtons(){
        start.setEnabled(current==null);
        stop.setEnabled(current!=null&&!current.ending);
    }
    @Override protected void onResume(){super.onResume();visible=true;}
    @Override protected void onPause(){visible=false;permissionArmed=false;end("Call ended when leaving the screen");super.onPause();}
    @Override protected void onDestroy(){end("Call ended");super.onDestroy();}
}
