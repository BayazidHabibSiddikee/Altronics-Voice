package com.altronics.browser;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.*;
import android.speech.*;
import android.speech.tts.*;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.*;
import java.util.*;

/** Real text replies when the user supplies a verified free key; turn-based local speech only. */
public final class FreeVoiceActivity extends Activity {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private EditText key,prompt,robotIp,robotKey;
    private TextView status,conversation,robotStatus;
    private CheckBox robotEnabled;
    private Button connect,send,voice;
    private RobotFace face;
    private FreeChatClient client;
    private C3LanClient robot;
    private Thread worker;
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private boolean visible,ttsReady,voiceOn,speaking;
    private int generation;
    private final int MIC_PERMISSION=54;
    private TextView label(LinearLayout p,String s,int size,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,8,0,8);p.addView(v);return v;}
    private EditText field(LinearLayout p,String hint,int input){EditText v=new EditText(this);v.setHint(hint);v.setInputType(input);v.setSingleLine(true);v.setTextColor(MainActivity.INK);v.setHintTextColor(MainActivity.DIM);v.setSaveEnabled(false);p.addView(v);return v;}
    private Button button(LinearLayout p,String s,Runnable action){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setOnClickListener(v->action.run());p.addView(b);return b;}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(MainActivity.BG);scroll.setFitsSystemWindows(true);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);int dp=Math.round(getResources().getDisplayMetrics().density*18);panel.setPadding(dp,dp,dp,dp);scroll.addView(panel);setContentView(scroll);
        label(panel,"Altronics Free AI",26,MainActivity.INK);
        label(panel,"FREE ONLY • OpenRouter • PHONE VOICE",15,MainActivity.MINT);
        label(panel,"Create an OpenRouter key on a free account without adding credits. Enter it here, not in chat. Your message text will go to the free provider; speech stays on this phone. No paid fallback.",15,MainActivity.DIM);
        button(panel,"Enable phone microphone (optional)",this::enableMic);
        key=field(panel,"Free API key (sk-or-v1-…)",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        connect=button(panel,"Verify free access",this::connect);
        status=label(panel,"Not connected",17,MainActivity.MINT);
        face=new RobotFace(this);panel.addView(face,new LinearLayout.LayoutParams(-1,dp*8));
        conversation=label(panel,"",16,MainActivity.INK);
        prompt=field(panel,"Type a message",InputType.TYPE_CLASS_TEXT);
        send=button(panel,"Send text",()->send(prompt.getText().toString()));
        voice=button(panel,"Start hands-free turns",this::startVoice);
        button(panel,"Interrupt / stop voice",this::interrupt);
        robotEnabled=new CheckBox(this);robotEnabled.setText("Send happy face to paired C3 after each reply (no text or motion)");robotEnabled.setTextColor(MainActivity.INK);panel.addView(robotEnabled);
        robotIp=field(panel,"Optional robot private IPv4",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        robotKey=field(panel,"Optional 32-character robot key",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        robotStatus=label(panel,"Robot disabled by default",14,MainActivity.DIM);
        button(panel,"End session / clear keys",this::reset);
        label(panel,"Hands-free mode uses on-device Android speech recognition and an installed offline voice. On unsupported phones, type messages. It listens after speech finishes, not during playback; interrupt by tapping Stop.",14,MainActivity.DIM);
        controls();
        tts=new TextToSpeech(this,code->ui.post(()->{
            if(isDestroyed()||code!=TextToSpeech.SUCCESS)return;
            try{
                Set<Voice> voices=tts.getVoices();
                Voice v=voices==null?null:voices.stream().filter(x->"en".equals(x.getLocale().getLanguage())&&!x.isNetworkConnectionRequired()&&(x.getFeatures()==null||!x.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))).min(Comparator.comparing(Voice::getName)).orElse(null);
                ttsReady=v!=null&&tts.setVoice(v)==TextToSpeech.SUCCESS;
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                    @Override public void onStart(String id){}
                    @Override public void onDone(String id){ui.post(()->finishSpeech(id));}
                    @Override public void onError(String id){ui.post(()->finishSpeech(id));}
                });
            }catch(RuntimeException ignored){ttsReady=false;}
        }));
    }
    private void controls(){boolean ready=visible&&client!=null&&worker==null&&!speaking&&!voiceOn;connect.setEnabled(visible&&client==null&&worker==null);send.setEnabled(ready);voice.setEnabled(ready);}
    private boolean current(int ticket){return visible&&ticket==generation;}
    private void connect(){
        if(!visible||worker!=null||client!=null)return;
        final FreeChatClient c;
        try{c=new FreeChatClient(key.getText().toString().trim());}catch(Exception e){status.setText("Enter a valid free API key.");return;}
        client=c;key.setText("");int ticket=++generation;status.setText("Checking free account and quota…");
        worker=new Thread(()->{
            int remaining=-1;String error="Could not verify free access.";
            try{remaining=c.verify();}catch(FreeChatClient.Failure e){error=e.getMessage();}catch(Exception ignored){}
            int result=remaining;String failure=error;
            ui.post(()->{if(!current(ticket))return;worker=null;if(result<0){c.close();client=null;status.setText(failure);}else status.setText("Free tier verified • "+result+" requests left");controls();});
        },"free-access");controls();worker.start();
    }
    private void send(String text){
        if(!visible||client==null||worker!=null||speaking)return;
        text=text.trim();if(text.isEmpty()||text.length()>FreeChatClient.MAX_PROMPT){status.setText("Enter a message of up to 1500 characters.");voiceOn=false;controls();return;}
        destroyRecognizer();prompt.setText("");
        final String question=text;final FreeChatClient c=client;final int ticket=++generation;
        C3LanClient r=null;
        if(robotEnabled.isChecked())try{r=new C3LanClient(robotIp.getText().toString().trim(),robotKey.getText().toString().trim());}catch(Exception bad){robotStatus.setText("Robot pairing details invalid; AI reply still works.");}
        robot=r;final C3LanClient target=r;
        face.setGesture(VoiceFaceState.Pose.THINK);status.setText("Waiting for a free model…");
        worker=new Thread(()->{
            String answer=null,error="Free provider unavailable. No paid retry.";Boolean panel=null;
            try{answer=c.chat(question);if(target!=null)try{panel=target.exchange("happy");}catch(Exception ignored){}}catch(FreeChatClient.Failure e){error=e.getMessage();}catch(Exception ignored){}
            finally{if(target!=null)target.close();}
            String a=answer,failure=error;Boolean observed=panel;
            ui.post(()->{
                if(!current(ticket))return;
                worker=null;robot=null;face.reset();
                if(a==null){status.setText(failure);voiceOn=false;if(failure.contains("metadata")||failure.contains("key")){c.close();client=null;}controls();return;}
                String last=conversation.getText().toString()+"\nYou: "+question+"\nAI: "+a+"\n";
                conversation.setText(last.length()>12000?last.substring(last.length()-12000):last);
                face.setGesture(VoiceFaceState.Pose.HAPPY);status.setText("Free reply • $0 reported");
                if(target!=null)robotStatus.setText(observed==null?"Robot did not acknowledge":observed?"Robot accepted expression (check OLED)":"Robot accepted; OLED not initialized");
                if(ttsReady){speaking=tts.speak(a,TextToSpeech.QUEUE_FLUSH,null,"reply-"+ticket)==TextToSpeech.SUCCESS;}
                if(!speaking){if(voiceOn){voiceOn=false;status.setText("Free reply arrived; offline speech unavailable.");}ui.postDelayed(()->{if(current(ticket))face.reset();},2000);}
                controls();
            });
        },"free-chat");controls();worker.start();
    }
    private void finishSpeech(String id){
        if(!visible||!id.equals("reply-"+generation))return;
        speaking=false;face.reset();
        if(voiceOn){int ticket=generation;ui.postDelayed(()->{if(current(ticket)&&voiceOn)listen();},250);}
        controls();
    }
    private void enableMic(){
        if(Build.VERSION.SDK_INT<31||!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)){status.setText("On-device recognition is unavailable; use text.");return;}
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED){status.setText("Microphone permission is available.");return;}
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC_PERMISSION);
    }
    private void startVoice(){
        if(!visible||client==null||worker!=null||speaking)return;
        if(Build.VERSION.SDK_INT<31||!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)||!ttsReady){status.setText("On-device recognition or offline English TTS unavailable. Use text.");return;}
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC_PERMISSION);return;}
        voiceOn=true;listen();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request==MIC_PERMISSION&&grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED&&visible){
            if(client!=null)status.setText("Microphone permission granted. Tap Start when ready.");
            else status.setText("Microphone permission granted. Verify free key next.");
        }
    }
    private void listen(){
        if(!visible||!voiceOn||client==null||worker!=null||speaking)return;
        destroyRecognizer();final int ticket=generation;
        try{
            recognizer=SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener(){
                @Override public void onReadyForSpeech(Bundle b){if(current(ticket))status.setText("Listening locally…");}
                @Override public void onBeginningOfSpeech(){}
                @Override public void onRmsChanged(float f){}
                @Override public void onBufferReceived(byte[] b){}
                @Override public void onEndOfSpeech(){}
                @Override public void onError(int error){if(current(ticket)&&voiceOn){voiceOn=false;destroyRecognizer();status.setText("Speech stopped; tap Start or type.");controls();}}
                @Override public void onResults(Bundle b){if(!current(ticket)||!voiceOn)return;ArrayList<String> results=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);destroyRecognizer();if(results==null||results.isEmpty()){voiceOn=false;controls();return;}send(results.get(0));}
                @Override public void onPartialResults(Bundle b){}
                @Override public void onEvent(int e,Bundle b){}
            });
            Intent in=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,"en-US").putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
            recognizer.startListening(in);controls();
        }catch(RuntimeException unavailable){voiceOn=false;destroyRecognizer();status.setText("On-device microphone service unavailable; type instead.");controls();}
    }
    private void destroyRecognizer(){SpeechRecognizer old=recognizer;recognizer=null;if(old!=null){try{old.cancel();old.destroy();}catch(RuntimeException ignored){}}}
    private void interrupt(){
        voiceOn=false;generation++;destroyRecognizer();if(tts!=null)tts.stop();speaking=false;
        if(robot!=null){robot.close();robot=null;}
        if(worker!=null){if(client!=null)client.close();client=null;worker.interrupt();worker=null;}
        if(face!=null)face.reset();status.setText(client==null?"Stopped; verify key to reconnect.":"Stopped; type or start again.");controls();
    }
    private void reset(){interrupt();if(client!=null)client.close();client=null;key.setText("");robotKey.setText("");robotEnabled.setChecked(false);conversation.setText("");prompt.setText("");status.setText("Session cleared");controls();}
    @Override protected void onResume(){super.onResume();visible=true;face.setForeground(true);controls();}
    @Override protected void onPause(){visible=false;reset();face.setForeground(false);super.onPause();}
    @Override protected void onDestroy(){reset();ui.removeCallbacksAndMessages(null);if(tts!=null)tts.shutdown();super.onDestroy();}
}
