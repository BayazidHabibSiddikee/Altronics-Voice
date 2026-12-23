package com.altronics.browser;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Comparator;
import java.util.Set;

/** Phone-only mock of the CupCake display receiver. No motor, BLE, or audio-to-board messages. */
public final class RobotBridgeActivity extends Activity {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private boolean visible,ttsReady;
    private int generation;
    private Thread current;
    private RobotFace face;
    private TextView result,reply;
    private Button test;
    private TextToSpeech tts;
    private static final String SAMPLE="Hello! The mock robot received the face event.";
    private TextView label(LinearLayout panel,String text,int size,int color){
        TextView t=new TextView(this);t.setText(text);t.setTextColor(color);t.setTextSize(size);
        t.setPadding(0,8,0,8);panel.addView(t);return t;
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        ScrollView scroll=new ScrollView(this);scroll.setFitsSystemWindows(true);scroll.setBackgroundColor(MainActivity.BG);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        int dp=Math.round(getResources().getDisplayMetrics().density*18);panel.setPadding(dp,dp,dp,dp);
        scroll.addView(panel);setContentView(scroll);
        label(panel,"Robot display connection",26,MainActivity.INK);
        label(panel,"LOCAL MOCK • NO PHYSICAL ESP32",15,MainActivity.MINT);
        label(panel,"Run a CupCake-format display event through an actual phone-local socket. The reply can speak on this phone using an installed offline voice.",15,MainActivity.DIM);
        face=new RobotFace(this);panel.addView(face,new LinearLayout.LayoutParams(-1,dp*10));
        face.setContentDescription("Mock robot neutral");
        result=label(panel,"Not tested yet",18,MainActivity.MINT);reply=label(panel,"",17,MainActivity.INK);
        test=new Button(this);test.setAllCaps(false);test.setText("Test mock robot");test.setOnClickListener(v->startTest());panel.addView(test);
        Button stop=new Button(this);stop.setAllCaps(false);stop.setText("Stop and reset");stop.setOnClickListener(v->reset());panel.addView(stop);
        label(panel,"No hardware pairing, motor commands or model calls. The pinned CupCake firmware ignores audio frames; speech is on the handset only.",14,MainActivity.DIM);
        tts=new TextToSpeech(this,code->ui.post(()->{if(!isDestroyed())ttsReady=code==TextToSpeech.SUCCESS;}));
    }
    private void startTest(){
        if(!visible||current!=null)return;
        if(tts!=null)tts.stop();face.reset();reply.setText("");test.setEnabled(false);
        int ticket=++generation;result.setText("Testing loopback display…");
        current=new Thread(()->{
            VoiceFaceState.Pose received=null;
            try{received=CupCakeLoopback.exchange(VoiceFaceState.Pose.HAPPY);}catch(Exception ignored){}
            final VoiceFaceState.Pose observed=received;
            ui.post(()->{
                if(ticket!=generation||!visible)return;
                current=null;test.setEnabled(true);
                if(observed!=VoiceFaceState.Pose.HAPPY){result.setText("Local display test did not complete.");return;}
                result.setText("Mock received: happy · 2000 ms");
                reply.setText(SAMPLE);face.setGesture(observed);face.setContentDescription("Mock robot happy");
                speak();
                ui.postDelayed(()->{
                    if(visible&&ticket==generation){face.setGesture(VoiceFaceState.Pose.IDLE);face.setContentDescription("Mock robot neutral");}
                },2000);
            });
        },"robot-display-preview");
        current.start();
    }
    private void speak(){
        if(!visible||!ttsReady||tts==null)return;
        try{
            Set<Voice> voices=tts.getVoices();
            if(voices==null)return;
            Voice voice=voices.stream().filter(v->"en".equals(v.getLocale().getLanguage())&&!v.isNetworkConnectionRequired()
                &&(v.getFeatures()==null||!v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)))
                .min(Comparator.comparing(Voice::getName)).orElse(null);
            if(voice!=null&&tts.setVoice(voice)==TextToSpeech.SUCCESS)
                tts.speak(SAMPLE,TextToSpeech.QUEUE_FLUSH,null,"robot-canned-reply");
        }catch(RuntimeException unavailable){/* Text and display test remain useful. */}
    }
    private void reset(){
        generation++;
        if(current!=null){current.interrupt();current=null;}
        if(tts!=null)tts.stop();
        if(face!=null){face.reset();face.setContentDescription("Mock robot neutral");}
        if(result!=null){result.setText("Stopped");reply.setText("");test.setEnabled(true);}
    }
    @Override protected void onResume(){super.onResume();visible=true;face.setForeground(true);}
    @Override protected void onPause(){visible=false;reset();face.setForeground(false);super.onPause();}
    @Override protected void onDestroy(){reset();ui.removeCallbacksAndMessages(null);if(tts!=null)tts.shutdown();super.onDestroy();}
}
