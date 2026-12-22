package com.altronics.browser;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.RecognitionListener;
import android.Manifest;
import android.content.pm.PackageManager;
import android.speech.tts.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    static final int BG=0xff101a21,CARD=0xff20323e,INK=0xffeff7f9,DIM=0xffb2c4ce,MINT=0xff65efd0;
    ChatSession session; SharedPreferences prefs; ExecutorService worker=Executors.newSingleThreadExecutor();
    TextToSpeech tts; boolean ttsReady,busy,connected,bn,visible,recognizing; int selected;
    TextView state,profile,reply,voiceInfo;EditText input;
    Button sign,models,probe,talk,send,language,again,another,conversation;
    boolean continuous=false, permissionPending=false;
    SpeechRecognizer loopRecognizer;
    final Handler loopHandler=new Handler(Looper.getMainLooper());
    int loopGeneration=0, idleRetries=0;
    String finalVoiceId;
    final Set<String> pendingVoiceIds=new HashSet<>();
    boolean startAfterPermission;
    Button[] buttons=new Button[6];
    LinearLayout panel;String last="";
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable bg(int color){GradientDrawable d=new GradientDrawable();d.setCornerRadius(dp(15));d.setColor(color);return d;}
    TextView label(String txt,int size,int color){
        TextView t=new TextView(this);t.setText(txt);t.setTextColor(color);t.setTextSize(size);t.setPadding(dp(6),dp(7),dp(6),dp(7));panel.addView(t);return t;
    }
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);panel.addView(l);return l;}
    Button btn(LinearLayout line,String s,Runnable action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextColor(INK);b.setTextSize(15);b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(dp(48));b.setPadding(dp(5),dp(9),dp(5),dp(9));b.setBackground(bg(CARD));
        b.setOnClickListener(v->action.run());LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(4),dp(4),dp(4),dp(4));line.addView(b,p);return b;
    }
    void primary(Button b){b.setBackground(bg(MINT));b.setTextColor(BG);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);}
    void status(String s){state.setText(s);}
    BrowserCore.Persona person(){return BrowserCore.PERSONAS[selected];}
    public void onCreate(Bundle saved){
        super.onCreate(saved);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        prefs=getSharedPreferences("local",MODE_PRIVATE);session=new ChatSession(prefs);bn=prefs.getBoolean("bn",false);selected=prefs.getInt("persona",2);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(BG);scroll.setFillViewport(true);scroll.setFitsSystemWindows(true);
        panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(14),dp(14),dp(14),dp(30));scroll.addView(panel);setContentView(scroll);
        label("Altronics Voice",27,INK).setTypeface(Typeface.DEFAULT_BOLD);
        state=label("Sign in to check your workspace. You can sample voices before signing in.",15,MINT);
        sign=btn(row(),"Continue with ChatGPT",this::signAction);primary(sign);
        LinearLayout accounts=row();another=btn(accounts,"Other workspace",()->login(true));btn(accounts,"Manage usage",()->open("https://chatgpt.com/settings/usage"));
        models=btn(row(),"Model",this::pickModel);
        probe=btn(row(),"Test account",()->ask("Say exactly: Altronics is connected.",true));
        profile=label("",18,INK);profile.setTypeface(Typeface.DEFAULT_BOLD);
        for(int i=0;i<6;i+=2){
            LinearLayout r=row();for(int j=i;j<i+2;j++){final int k=j;BrowserCore.Persona p=BrowserCore.PERSONAS[k];
            buttons[k]=btn(r,p.name+"  ·  "+p.age,()->{if(busy||recognizing)return;selected=k;reset();update();sample();});}
        }
        LinearLayout sounds=row();language=btn(sounds,"English",()->{bn=!bn;reset();update();sample();});btn(sounds,"Device voice",this::chooseVoice);
        voiceInfo=label("Preparing device speech…",13,DIM);
        LinearLayout samples=row();btn(samples,"Sample voice",this::sample);btn(samples,"Stop speech",()->{stopContinuous();if(tts!=null)tts.stop();});
        talk=btn(row(),"Talk",this::listen);primary(talk);
        conversation=btn(row(),"Start hands-free conversation",this::toggleContinuous);
        input=new EditText(this);input.setHint("Or type a question");input.setHintTextColor(DIM);input.setTextColor(INK);input.setBackground(bg(CARD));input.setPadding(dp(13),dp(12),dp(13),dp(12));input.setMaxLines(4);panel.addView(input);
        LinearLayout actions=row();send=btn(actions,"Send",()->ask(input.getText().toString(),false));again=btn(actions,"Replay",()->{stopContinuous();speak(last);});btn(actions,"Clear",()->{if(!busy)reset();});
        reply=label("Your question and the completed GPT reply will appear here.",17,INK);reply.setTextIsSelectable(true);
        label("Talk and hands-free mode use Android speech recognition. Hands-free alternates listening and speaking; it is not full-duplex and stops when you leave this screen. The speech service may process audio online. Your transcript and up to six recent exchanges go to OpenAI. Test account uses one short request. Plan limits or available credits apply. Changing persona clears context.",14,DIM);
        update();tts=new TextToSpeech(this,result->runOnUiThread(()->{ttsReady=result==TextToSpeech.SUCCESS;voiceInfo.setText(ttsReady?"Tap a persona to preview its voice.":"No Android speech engine available.");update();}));
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            @Override public void onStart(String id){}
            @Override public void onDone(String id){runOnUiThread(()->voiceCompleted(id,false));}
            @Override public void onError(String id){runOnUiThread(()->voiceCompleted(id,true));}
            @Override public void onError(String id,int code){runOnUiThread(()->voiceCompleted(id,true));}
        });
    }
    void reset(){stopContinuous();session.clear();last="";reply.setText("");input.setText("");again.setEnabled(false);if(tts!=null)tts.stop();}
    void update(){
        prefs.edit().putBoolean("bn",bn).putInt("persona",selected).apply();
        profile.setText(person().name+"   /   "+person().role);profile.setTextColor(person().color);
        for(int i=0;i<6;i++){buttons[i].setBackground(bg(i==selected?person().color:CARD));buttons[i].setTextColor(i==selected?BG:BrowserCore.PERSONAS[i].color);}
        language.setText(bn?"বাংলা  ·  Switch":"English  ·  Switch");language.setEnabled(!busy);
        sign.setText(connected?"Sign out":"Continue with ChatGPT");sign.setEnabled(!busy&&!continuous);another.setVisibility(!connected&&prefs.contains("client")?View.VISIBLE:View.GONE);another.setEnabled(!busy&&!continuous);
        models.setVisibility(connected?View.VISIBLE:View.GONE);models.setEnabled(!busy&&!continuous);
        if(connected&&!busy)models.setText("Using ChatGPT plan · "+session.modelName());
        probe.setVisibility(connected?View.VISIBLE:View.GONE);probe.setEnabled(!busy&&!continuous);
        conversation.setEnabled(continuous||(!busy&&connected&&ttsReady&&!recognizing));
        conversation.setText(continuous?"Stop hands-free conversation":"Start hands-free conversation");
        for(Button b:new Button[]{talk,send}){b.setEnabled(connected&&!busy&&!continuous);b.setAlpha(b.isEnabled()?1f:.45f);}
        again.setEnabled(!last.isEmpty());talk.setText(busy?"Please wait…":"Talk to "+person().name);
    }
    void open(String u){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(u)).addCategory(Intent.CATEGORY_BROWSABLE));}catch(Exception e){session.cancel();status("No browser available.");}}
    interface Task{String run()throws Exception;}
    void work(String label,Task task,java.util.function.Consumer<String> done){
        if(busy)return;busy=true;update();status(label);
        worker.execute(()->{
            try{String out=task.run();runOnUiThread(()->{if(isDestroyed())return;busy=false;done.accept(out);update();});}
            catch(Exception e){String msg=e instanceof ChatSession.Failure?e.getMessage():"Connection or verification failed ("+e.getClass().getSimpleName()+"). Retry or sign in again.";
                runOnUiThread(()->{if(!isDestroyed()){busy=false;stopContinuous();status(msg);update();}});}
        });
    }
    void signAction(){
        if(!connected){login(false);return;}
        connected=false;reset();work("Signing out…",()->{try{session.logout();return "Signed out.";}catch(Exception e){return "Signed out locally. Check revocation in ChatGPT settings."; }},this::status);
    }
    void login(boolean fresh){
        work("Finish sign-in in your browser, then return here. Timeout in four minutes.",()->{
            session.login(fresh,url->runOnUiThread(()->{if(!isDestroyed())open(url);}));return "Plan permission granted. Tap Test account to verify a real reply.";
        },s->{connected=true;reset();status(s);if(!prefs.getBoolean("welcome",false)&&visible){
            prefs.edit().putBoolean("welcome",true).apply();
            new AlertDialog.Builder(this).setTitle("Using your ChatGPT plan").setMessage("Requests use your ChatGPT allowance or available credits. Manage usage in ChatGPT settings.").setPositiveButton("Continue",null).show();}});
    }
    void pickModel(){String[] keys=session.models.keySet().toArray(new String[0]);new AlertDialog.Builder(this).setTitle("ChatGPT model").setItems(session.models.values().toArray(new String[0]),(d,i)->{session.choose(keys[i]);reset();update();status("Model changed. Test this model to verify access.");}).show();}
    void ask(String q,boolean test){
        if(!connected||busy||q.trim().isEmpty())return;
        if(q.length()>4000){status("Please shorten the question.");return;}
        String prompt="You are "+person().name+", a fictional Altronics voice companion. "+person().style+" Answer directly in "+(bn?"Bangla":"English")+" using short spoken sentences without markdown. Never claim to control hardware.";
        if(test)prompt="Repeat the requested phrase exactly.";
        final String instructions=prompt;final boolean loopTurn=continuous;final int turnGeneration=loopGeneration;last="";reply.setText(q);if(tts!=null)tts.stop();
        work(test?"Testing a real GPT request…":"Waiting for GPT…",()->session.ask(instructions,q,test),answer->{
            last=answer;reply.setText(q+"\n\n"+person().name+" · GPT\n"+answer);if(!test)input.setText("");
            status(test?"Verified · GPT returned a completed reply.":"GPT replied · "+session.modelName());
            if(visible&&(!loopTurn||(continuous&&loopGeneration==turnGeneration)))speak(answer);
        });
    }

    void toggleContinuous(){
        if(continuous){stopContinuous();status("Hands-free conversation stopped.");return;}
        if(!visible||!connected||busy||recognizing||!ttsReady)return;
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            permissionPending=true;
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},24);return;
        }
        startContinuous();
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results){
        super.onRequestPermissionsResult(requestCode,permissions,results);
        if(requestCode!=24)return;
        boolean pending=permissionPending;permissionPending=false;
        if(results.length==0||results[0]!=PackageManager.PERMISSION_GRANTED){status("Microphone permission denied. Use Talk or type instead.");return;}
        if(pending&&connected&&!busy&&!recognizing){if(visible)startContinuous();else startAfterPermission=true;}
    }
    void startContinuous(){
        if(!visible||!connected||busy||continuous)return;
        if(!SpeechRecognizer.isRecognitionAvailable(this)){status("Speech recognition unavailable. Try Talk or type.");return;}
        if(voices().isEmpty()){status("Install an offline voice for the selected language first.");return;}
        if(tts!=null)tts.stop();
        continuous=true;idleRetries=0;loopGeneration++;update();listenAgain();
    }
    void stopContinuous(){
        if(!continuous&&loopRecognizer==null)return;
        continuous=false;loopGeneration++;finalVoiceId=null;pendingVoiceIds.clear();
        loopHandler.removeCallbacksAndMessages(null);
        disposeRecognizer();
        if(tts!=null)tts.stop();
        update();
    }
    void disposeRecognizer(){
        SpeechRecognizer old=loopRecognizer;loopRecognizer=null;
        if(old!=null){try{old.cancel();}catch(RuntimeException ignored){}try{old.destroy();}catch(RuntimeException ignored){}}
    }
    void scheduleListen(long delay){
        final int generation=loopGeneration;
        loopHandler.postDelayed(()->{if(continuous&&generation==loopGeneration)listenAgain();},delay);
    }
    void voiceCompleted(String id,boolean failed){
        if(!continuous||!pendingVoiceIds.remove(id))return;
        if(failed){stopContinuous();status("Speech playback failed. Hands-free stopped.");return;}
        if(Objects.equals(id,finalVoiceId)){finalVoiceId=null;scheduleListen(250);}
    }
    void listenAgain(){
        if(!continuous||!visible||!connected||busy||loopRecognizer!=null)return;
        final SpeechRecognizer r;
        try{r=SpeechRecognizer.createSpeechRecognizer(this);}
        catch(RuntimeException e){stopContinuous();status("Cannot start speech recognizer.");return;}
        loopRecognizer=r;
        r.setRecognitionListener(new RecognitionListener(){
            public void onReadyForSpeech(Bundle b){if(loopRecognizer==r)status("Listening · speak naturally");}
            public void onBeginningOfSpeech(){}
            public void onRmsChanged(float rms){}
            public void onBufferReceived(byte[] bytes){}
            public void onEndOfSpeech(){if(loopRecognizer==r)status("Recognizing speech…");}
            public void onError(int error){
                if(loopRecognizer!=r)return;
                disposeRecognizer();
                if(continuous&&(error==SpeechRecognizer.ERROR_NO_MATCH||error==SpeechRecognizer.ERROR_SPEECH_TIMEOUT)&&++idleRetries<3){
                    status("No speech detected · listening again");
                    scheduleListen(500);
                }else{stopContinuous();status("Hands-free stopped (recognition "+error+"). Tap Start to retry.");}
            }
            public void onResults(Bundle results){
                if(loopRecognizer!=r)return;
                disposeRecognizer();
                ArrayList<String> words=results==null?null:results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                String q=words==null||words.isEmpty()||words.get(0)==null?"":words.get(0).trim();
                if(q.isEmpty()){if(++idleRetries<3)scheduleListen(500);else{stopContinuous();status("No speech detected. Tap Start to retry.");}return;}
                if(q.length()>4000){stopContinuous();status("Recognition too long. Try a shorter question.");return;}
                idleRetries=0;input.setText(q);ask(q,false);
            }
            public void onPartialResults(Bundle b){}
            public void onEvent(int eventType,Bundle params){}
        });
        Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE,bn?"bn-BD":"en-US")
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
        status("Starting microphone…");
        try{r.startListening(i);}catch(RuntimeException e){stopContinuous();status("Microphone unavailable. Check permissions.");}
    }
    void listen(){
        if(!connected||busy||recognizing||continuous)return;if(tts!=null)tts.stop();
        Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,bn?"bn-BD":"en-US").putExtra(RecognizerIntent.EXTRA_PROMPT,"Talk to "+person().name).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
        try{recognizing=true;startActivityForResult(i,23);}catch(Exception e){recognizing=false;status("Speech recognition unavailable. Use the keyboard microphone or type.");}
    }
    protected void onActivityResult(int code,int result,Intent data){super.onActivityResult(code,result,data);recognizing=false;
        if(code==23&&result==RESULT_OK&&data!=null){ArrayList<String> a=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);if(a!=null&&!a.isEmpty()){input.setText(a.get(0));ask(a.get(0),false);}}}
    String voiceKey(){return "voice"+selected+bn;}
    List<Voice> voices(){ArrayList<Voice> v=new ArrayList<>();if(!ttsReady)return v;Set<Voice> choices=tts.getVoices();if(choices!=null)for(Voice x:choices)if(x.getLocale().getLanguage().equals(bn?"bn":"en")&&!x.isNetworkConnectionRequired()&&!x.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))v.add(x);v.sort(Comparator.comparing(Voice::getName));return v;}
    void chooseVoice(){stopContinuous();List<Voice> v=voices();String[] names=new String[v.size()+1];names[0]="Automatic";for(int i=0;i<v.size();i++)names[i+1]=v.get(i).getName();
        new AlertDialog.Builder(this).setTitle("Local voice for "+person().name).setItems(names,(d,i)->{prefs.edit().putString(voiceKey(),i==0?"":names[i]).apply();sample();}).show();}
    void sample(){stopContinuous();speak(bn?person().bangla:person().greeting);}
    void speak(String text){
        if(text.isEmpty()||!ttsReady){stopContinuous();voiceInfo.setText("Speech unavailable. Check Android text-to-speech settings.");return;}
        finalVoiceId=null;pendingVoiceIds.clear();tts.stop();List<Voice> v=voices();
        if(v.isEmpty()){stopContinuous();voiceInfo.setText("Install an offline "+(bn?"Bangla":"English")+" voice in Android speech settings.");return;}
        Voice pick=v.get(selected%v.size());for(Voice x:v)if(x.getName().equals(prefs.getString(voiceKey(),"")))pick=x;
        if(tts.setVoice(pick)!=TextToSpeech.SUCCESS){stopContinuous();voiceInfo.setText("Voice unavailable. Choose another.");return;}
        tts.setPitch(person().pitch);tts.setSpeechRate(person().speed);
        voiceInfo.setText(pick.getName()+" · "+v.size()+" local voices · pitch "+person().pitch+" · rate "+person().speed);
        if(continuous)status("Speaking · listening resumes after reply");
        for(int i=0;i<text.length();){int end=Math.min(text.length(),i+3000);if(end<text.length()&&Character.isHighSurrogate(text.charAt(end-1)))end--;
            String id=UUID.randomUUID().toString();if(continuous){pendingVoiceIds.add(id);if(end==text.length())finalVoiceId=id;}
            if(tts.speak(text.substring(i,end),TextToSpeech.QUEUE_ADD,null,id)==TextToSpeech.ERROR){stopContinuous();voiceInfo.setText("Playback failed. Check your installed speech voices.");break;}i=end;}
    }
    protected void onResume(){super.onResume();visible=true;if(startAfterPermission){startAfterPermission=false;startContinuous();}}
    protected void onPause(){visible=false;stopContinuous();if(tts!=null)tts.stop();super.onPause();}
    protected void onDestroy(){stopContinuous();session.cancel();worker.shutdownNow();if(tts!=null)tts.shutdown();super.onDestroy();}
}
