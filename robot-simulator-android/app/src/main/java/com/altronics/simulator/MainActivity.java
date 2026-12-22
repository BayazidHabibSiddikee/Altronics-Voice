package com.altronics.simulator;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsets.Type;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.content.Context;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class MainActivity extends Activity {
    private static final int BG=0xff101a21, CARD=0xff20323e, TEXT=0xffeff7f9, DIM=0xffb2c4ce, MINT=0xff65efd0;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final PreviewState state=new PreviewState();
    private final String[] gestures={"happy","sad","think","idle"};
    private final String[] english={"Well done! You solved it.","I’m sorry to hear that. Let’s take it one step at a time.","Let’s think it through together.","The measurement is twelve centimeters."};
    private final String[] bangla={"অভিনন্দন! তুমি সমস্যাটি সমাধান করেছ।","শুনে দুঃখ পেলাম। আমরা ধীরে ধীরে এগোতে পারি।","চলুন ভাবি, প্রথম ধাপটা কী হতে পারে।","মাপটি বারো সেন্টিমিটার।"};
    private boolean bn, ttsReady, active;
    private TextToSpeech tts;
    private LinearLayout content;
    private TextView badge, reply, voiceNote;
    private Button language;
    private RobotFace face;
    private Runnable reset;

    private int dp(int value){return Math.round(getResources().getDisplayMetrics().density*value);}
    private GradientDrawable rounded(int color){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(16));return d;
    }
    private TextView label(String value,int size,int color){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setPadding(dp(3),dp(7),dp(3),dp(5));
        content.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;
    }
    private Button button(String title,boolean primary,Runnable action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setTextSize(16);b.setMinHeight(dp(52));
        b.setTextColor(primary?BG:TEXT);b.setBackground(rounded(primary?MINT:CARD));b.setPadding(dp(14),dp(7),dp(14),dp(7));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);content.addView(b,p);
        b.setOnClickListener(v->action.run());return b;
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20),dp(16),dp(20),dp(28));
        if(android.os.Build.VERSION.SDK_INT>=30)scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(Type.systemBars()|Type.displayCutout());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
        });else scroll.setFitsSystemWindows(true);
        scroll.addView(content);setContentView(scroll);
        label("Altronics Simulator",28,TEXT).setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        label("OFFLINE PREVIEW  •  SCRIPTED REPLIES",13,MINT);
        label("Try the robot face and your phone’s voice. This app does not connect to an AI service or an ESP32.",15,DIM);
        face=new RobotFace(this);face.setContentDescription("Robot face: idle");content.addView(face,new LinearLayout.LayoutParams(-1,dp(175)));
        badge=label("Reaction: Idle",17,MINT);
        reply=label("Choose a sample reply below.",19,TEXT);
        reply.setTextIsSelectable(true);
        voiceNote=label("Checking offline voices…",14,DIM);
        language=button("Voice language: English",false,()->{
            stop(true);bn=!bn;language.setText(bn?"Voice language: বাংলা":"Voice language: English");
            voiceNote.setText(bn?"বাংলা offline voice, if installed.":"English offline voice, if installed.");
        });
        button("Play happy reply",true,()->showSample(0));
        button("Play sympathetic reply",false,()->showSample(1));
        button("Play thinking reply",false,()->showSample(2));
        button("Play neutral reply",false,()->showSample(3));
        button("Stop sound and reset face",false,()->stop(true));
        tts=new TextToSpeech(this,code->runOnUiThread(()->{
            if(isDestroyed())return;
            ttsReady=code==TextToSpeech.SUCCESS;
            voiceNote.setText(ttsReady?"Audio uses installed offline voices.":"No voice engine. The face and text still work.");
        }));
    }
    private void render(){
        String name=state.active().name().toLowerCase(Locale.ROOT);
        badge.setText("Reaction: "+Character.toUpperCase(name.charAt(0))+name.substring(1));
        face.setContentDescription("Robot face: "+name);face.invalidate();
    }
    private void showSample(int index){
        if(!active)return;
        if(reset!=null)handler.removeCallbacks(reset);
        if(tts!=null)tts.stop();
        long generation=state.show(1,gestures[index],true);
        String text=(bn?bangla:english)[index];reply.setText(text);render();
        speak(text);
        reset=()->{if(state.finish(generation))render();};
        handler.postDelayed(reset,2200);
    }
    private void speak(String text){
        if(!ttsReady||tts==null){voiceNote.setText("Voice engine unavailable. You can still see the sample.");return;}
        try{
            Set<Voice> available=tts.getVoices();List<Voice> local=new ArrayList<>();
            if(available!=null)for(Voice voice:available){
                Set<String> features=voice.getFeatures();
                if(voice.getLocale().getLanguage().equals(bn?"bn":"en")&&!voice.isNetworkConnectionRequired()
                   &&(features==null||!features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)))local.add(voice);
            }
            local.sort(Comparator.comparing(Voice::getName));
            if(local.size()==0||tts.setVoice(local.get(0))!=TextToSpeech.SUCCESS){
                voiceNote.setText("No installed offline "+(bn?"Bangla":"English")+" voice. The face and text still work.");return;
            }
            tts.setSpeechRate(.92f);
            int code=tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"altronics-simulator-sample");
            voiceNote.setText(code==TextToSpeech.SUCCESS?"Playing a scripted sample with an offline voice.":"Android couldn’t play the sample.");
        }catch(RuntimeException unavailable){voiceNote.setText("Offline playback unavailable on this device.");}
    }
    private void stop(boolean user){
        if(reset!=null){handler.removeCallbacks(reset);reset=null;}state.stop();
        if(tts!=null)tts.stop();if(face!=null)render();
        if(user)voiceNote.setText("Stopped. No live audio or hardware connection.");
    }
    @Override protected void onResume(){super.onResume();active=true;}
    @Override protected void onPause(){active=false;stop(false);super.onPause();}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);if(tts!=null){tts.stop();tts.shutdown();}super.onDestroy();}

    final class RobotFace extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF panel=new RectF(), mouth=new RectF();
        RobotFace(Context c){super(c);}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float w=getWidth(),h=getHeight(),cx=w*.5f;
            paint.setStyle(Paint.Style.FILL);paint.setColor(CARD);
            panel.set(w*.15f,h*.13f,w*.85f,h*.88f);canvas.drawRoundRect(panel,dp(31),dp(31),paint);
            int accent=switch(state.active()){
                case HAPPY -> MINT;
                case SAD -> 0xff80baff;
                case THINK -> 0xffffc080;
                default -> 0xffbacbd3;
            };
            paint.setColor(accent);
            canvas.drawRoundRect(cx-dp(4),h*.06f,cx+dp(4),h*.2f,dp(4),dp(4),paint);
            canvas.drawCircle(cx,h*.07f,dp(7),paint);
            canvas.drawCircle(w*.39f,h*.42f,dp(8),paint);
            canvas.drawCircle(w*.61f,state.active()==PreviewState.Gesture.THINK?h*.39f:h*.42f,dp(8),paint);
            paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(dp(4));paint.setStyle(Paint.Style.STROKE);
            if(state.active()==PreviewState.Gesture.HAPPY){
                mouth.set(w*.43f,h*.49f,w*.57f,h*.72f);canvas.drawArc(mouth,15,150,false,paint);
            }else if(state.active()==PreviewState.Gesture.SAD){
                mouth.set(w*.43f,h*.62f,w*.57f,h*.77f);canvas.drawArc(mouth,195,150,false,paint);
            }else if(state.active()==PreviewState.Gesture.THINK){
                paint.setStyle(Paint.Style.FILL);for(int i=-1;i<=1;i++)canvas.drawCircle(cx+i*dp(11),h*.68f,dp(3),paint);
            }else canvas.drawLine(w*.45f,h*.67f,w*.55f,h*.67f,paint);
        }
    }
}
