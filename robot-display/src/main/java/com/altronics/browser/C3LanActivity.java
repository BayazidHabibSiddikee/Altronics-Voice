package com.altronics.browser;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;

public final class C3LanActivity extends Activity {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final List<Button> buttons=new ArrayList<>();
    private EditText ip,key;
    private TextView status;
    private RobotFace face;
    private C3LanClient client;
    private Thread worker;
    private boolean visible;
    private int generation;
    private TextView label(LinearLayout panel,String s,int size,int color){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,8,0,8);panel.addView(v);return v;
    }
    private EditText field(LinearLayout panel,String hint,int input){
        EditText v=new EditText(this);v.setSingleLine(true);v.setHint(hint);v.setInputType(input);v.setTextColor(MainActivity.INK);v.setHintTextColor(MainActivity.DIM);v.setSaveEnabled(false);panel.addView(v);return v;
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);scroll.setFitsSystemWindows(true);scroll.setBackgroundColor(MainActivity.BG);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);int dp=Math.round(getResources().getDisplayMetrics().density*18);panel.setPadding(dp,dp,dp,dp);scroll.addView(panel);setContentView(scroll);
        label(panel,"Connect C3 robot",26,MainActivity.INK);
        label(panel,"PRIVATE LAN • DISPLAY ONLY",15,MainActivity.MINT);
        label(panel,"Connect phone and C3 to the same trusted Wi-Fi. Enter the IPv4 and five-minute pairing key shown by the board's serial console. No motor or voice data is sent.",15,MainActivity.DIM);
        ip=field(panel,"Robot IPv4 (e.g. 192.168.1.20)",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        key=field(panel,"32-character pairing key",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        face=new RobotFace(this);panel.addView(face,new LinearLayout.LayoutParams(-1,dp*9));
        status=label(panel,"Not connected",17,MainActivity.MINT);
        for(String pose:new String[]{"neutral","happy","sad","thinking"}){
            Button b=new Button(this);b.setAllCaps(false);b.setText("Send "+pose);b.setOnClickListener(v->sendPose(pose));buttons.add(b);panel.addView(b);
        }
        Button end=new Button(this);end.setAllCaps(false);end.setText("End pairing / clear key");end.setOnClickListener(v->reset());panel.addView(end);
        label(panel,"A verified acknowledgement means the C3 accepted the expression; it does not prove that the OLED physically rendered. On the board, type wifi-off to shut down its listener.",14,MainActivity.DIM);
    }
    private void enabled(boolean b){for(Button v:buttons)v.setEnabled(b);}
    private void sendPose(String pose){
        if(!visible||worker!=null)return;
        final C3LanClient session;
        try{session=new C3LanClient(ip.getText().toString().trim(),key.getText().toString().trim());}
        catch(Exception invalid){status.setText("Check private IPv4 and the board's 32-character key.");return;}
        client=session;int ticket=++generation;enabled(false);status.setText("Authenticating robot…");
        worker=new Thread(()->{
            Boolean ready=null;
            try{ready=session.exchange(pose);}catch(Exception ignored){}finally{session.close();}
            Boolean observed=ready;
            ui.post(()->{
                if(!visible||ticket!=generation)return;
                worker=null;client=null;enabled(true);
                if(observed==null){status.setText("No verified reply. Check Wi-Fi, board status and key expiry.");return;}
                VoiceFaceState.Pose p=switch(pose){case "happy"->VoiceFaceState.Pose.HAPPY;case "sad"->VoiceFaceState.Pose.SAD;case "thinking"->VoiceFaceState.Pose.THINK;default->VoiceFaceState.Pose.IDLE;};
                status.setText(observed?"C3 accepted "+pose+"; OLED bus initialized (check screen).":"C3 accepted "+pose+"; OLED not initialized.");
                face.setGesture(p);
                ui.postDelayed(()->{if(visible&&ticket==generation)face.reset();},2000);
            });
        },"c3-lan-face");worker.start();
    }
    private void reset(){generation++;if(client!=null)client.close();client=null;if(worker!=null)worker.interrupt();worker=null;if(key!=null)key.setText("");if(face!=null)face.reset();if(status!=null)status.setText("Pairing cleared");enabled(true);}
    @Override protected void onResume(){super.onResume();visible=true;face.setForeground(true);}
    @Override protected void onPause(){visible=false;reset();face.setForeground(false);super.onPause();}
    @Override protected void onDestroy(){reset();ui.removeCallbacksAndMessages(null);super.onDestroy();}
}
