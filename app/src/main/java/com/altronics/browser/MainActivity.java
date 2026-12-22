package com.altronics.browser;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.speech.RecognizerIntent;
import android.speech.tts.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    static final int BG=0xff101a21,CARD=0xff20323e,INK=0xffeff7f9,DIM=0xffb2c4ce,MINT=0xff65efd0;
    Button browserTest,cancelAuth,consent;
    boolean authRunning;
    ChatSession session; SharedPreferences prefs; ExecutorService worker=Executors.newSingleThreadExecutor();
    TextToSpeech tts; boolean ttsReady,busy,connected,bn,visible,recognizing; int selected;
    TextView state,profile,reply,voiceInfo;EditText input;
    Button sign,models,probe,talk,send,language,again,another;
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
        label("Altronics Voice · 0.3.2",27,INK).setTypeface(Typeface.DEFAULT_BOLD);
        state=label("Sign in to check your workspace. You can sample voices before signing in.",15,MINT);
        sign=btn(row(),"Continue with ChatGPT",this::signAction);primary(sign);
        session.progress=message->runOnUiThread(()->{if(!isDestroyed())status(message);});
        browserTest=btn(row(),"Test browser return",()->authWork("Opening browser…",()->{
            session.testReturn(url->runOnUiThread(()->{if(!isDestroyed())openAuth(url);}));
            return "B2 · Browser return passed. Continue with ChatGPT to check your account.";
        },this::status));
        cancelAuth=btn(row(),"Cancel browser wait",()->{session.cancel();status("Cancelling browser wait…");});
        consent=btn(row(),"Retry plan permission",()->login(false,true));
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
        LinearLayout samples=row();btn(samples,"Sample voice",this::sample);btn(samples,"Stop speech",()->{if(tts!=null)tts.stop();});
        talk=btn(row(),"Talk",this::listen);primary(talk);
        input=new EditText(this);input.setHint("Or type a question");input.setHintTextColor(DIM);input.setTextColor(INK);input.setBackground(bg(CARD));input.setPadding(dp(13),dp(12),dp(13),dp(12));input.setMaxLines(4);panel.addView(input);
        LinearLayout actions=row();send=btn(actions,"Send",()->ask(input.getText().toString(),false));again=btn(actions,"Replay",()->speak(last));btn(actions,"Clear",()->{if(!busy)reset();});
        reply=label("Your question and the completed GPT reply will appear here.",17,INK);reply.setTextIsSelectable(true);
        label("Talk uses Android speech recognition. The speech service may process audio online. Your transcript and up to six recent exchanges go to OpenAI. Test account uses one short request. Plan limits or available credits apply. Changing persona clears context.",14,DIM);
        update();tts=new TextToSpeech(this,result->runOnUiThread(()->{ttsReady=result==TextToSpeech.SUCCESS;voiceInfo.setText(ttsReady?"Tap a persona to preview its voice.":"No Android speech engine available.");}));
    }
    void reset(){session.clear();last="";reply.setText("");input.setText("");again.setEnabled(false);if(tts!=null)tts.stop();}
    void update(){
        prefs.edit().putBoolean("bn",bn).putInt("persona",selected).apply();
        profile.setText(person().name+"   /   "+person().role);profile.setTextColor(person().color);
        for(int i=0;i<6;i++){buttons[i].setBackground(bg(i==selected?person().color:CARD));buttons[i].setTextColor(i==selected?BG:BrowserCore.PERSONAS[i].color);}
        language.setText(bn?"বাংলা  ·  Switch":"English  ·  Switch");language.setEnabled(!busy);
        browserTest.setVisibility(connected?View.GONE:View.VISIBLE);browserTest.setEnabled(!busy);
        cancelAuth.setVisibility(authRunning&&busy?View.VISIBLE:View.GONE);
        consent.setVisibility(!connected&&prefs.contains("client")?View.VISIBLE:View.GONE);consent.setEnabled(!busy);
        sign.setText(connected?"Sign out":"Continue with ChatGPT");sign.setEnabled(!busy);another.setVisibility(!connected&&prefs.contains("client")?View.VISIBLE:View.GONE);another.setEnabled(!busy);
        models.setVisibility(connected?View.VISIBLE:View.GONE);models.setEnabled(!busy);
        if(connected&&!busy)models.setText("Using ChatGPT plan · "+session.modelName());
        probe.setVisibility(connected?View.VISIBLE:View.GONE);probe.setEnabled(!busy);
        for(Button b:new Button[]{talk,send}){b.setEnabled(connected&&!busy);b.setAlpha(b.isEnabled()?1f:.45f);}
        again.setEnabled(!last.isEmpty());talk.setText(busy?"Please wait…":"Talk to "+person().name);
    }
    void open(String u){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(u)).addCategory(Intent.CATEGORY_BROWSABLE));}catch(Exception e){session.cancel();status("No browser available.");}}
    void openAuth(String u){
        try{Intent browser=new Intent(Intent.ACTION_VIEW,Uri.parse(u)).addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(Intent.createChooser(browser,"Choose browser for ChatGPT"));
        }catch(Exception e){session.cancel();status("No browser available.");}
    }
    void stopAuth(){if(authRunning){authRunning=false;stopService(new Intent(this,AuthKeepAlive.class));}}
    void authWork(String label,Task task,java.util.function.Consumer<String> done){
        if(busy)return;
        try{startForegroundService(new Intent(this,AuthKeepAlive.class));authRunning=true;}
        catch(Exception e){status("Cannot keep browser sign-in active. Retry while Altronics is visible.");return;}
        work(label,task,done);
    }
    interface Task{String run()throws Exception;}
    void work(String label,Task task,java.util.function.Consumer<String> done){
        if(busy)return;busy=true;update();status(label);
        worker.execute(()->{
            try{session.phase="";String out=task.run();runOnUiThread(()->{if(isDestroyed())return;busy=false;stopAuth();done.accept(out);update();});}
            catch(Exception e){String msg=session.phase+(e instanceof ChatSession.Failure?e.getMessage():"Connection or verification failed ("+e.getClass().getSimpleName()+"). Retry or sign in again.");
                runOnUiThread(()->{if(!isDestroyed()){busy=false;stopAuth();status(msg);update();}});}
        });
    }
    void signAction(){
        if(!connected){login(false);return;}
        connected=false;reset();work("Signing out…",()->{try{session.logout();return "Signed out.";}catch(Exception e){return "Signed out locally. Check revocation in ChatGPT settings."; }},this::status);
    }
    void login(boolean fresh){login(fresh,false);}
    void login(boolean fresh,boolean reconsent){
        authWork("Finish sign-in in your browser, then return here. Timeout in eight minutes.",()->{
            session.login(fresh,reconsent,url->runOnUiThread(()->{if(!isDestroyed())openAuth(url);}));return "Plan permission granted. Tap Test account to verify a real reply.";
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
        final String instructions=prompt;last="";reply.setText(q);if(tts!=null)tts.stop();
        work(test?"Testing a real GPT request…":"Waiting for GPT…",()->session.ask(instructions,q,test),answer->{
            last=answer;reply.setText(q+"\n\n"+person().name+" · GPT\n"+answer);if(!test)input.setText("");
            status(test?"Verified · GPT returned a completed reply.":"GPT replied · "+session.modelName());
            if(visible)speak(answer);
        });
    }
    void listen(){
        if(!connected||busy||recognizing)return;if(tts!=null)tts.stop();
        Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,bn?"bn-BD":"en-US").putExtra(RecognizerIntent.EXTRA_PROMPT,"Talk to "+person().name).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
        try{recognizing=true;startActivityForResult(i,23);}catch(Exception e){recognizing=false;status("Speech recognition unavailable. Use the keyboard microphone or type.");}
    }
    protected void onActivityResult(int code,int result,Intent data){super.onActivityResult(code,result,data);recognizing=false;
        if(code==23&&result==RESULT_OK&&data!=null){ArrayList<String> a=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);if(a!=null&&!a.isEmpty()){input.setText(a.get(0));ask(a.get(0),false);}}}
    String voiceKey(){return "voice"+selected+bn;}
    List<Voice> voices(){ArrayList<Voice> v=new ArrayList<>();if(!ttsReady)return v;Set<Voice> choices=tts.getVoices();if(choices!=null)for(Voice x:choices)if(x.getLocale().getLanguage().equals(bn?"bn":"en")&&!x.isNetworkConnectionRequired()&&!x.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))v.add(x);v.sort(Comparator.comparing(Voice::getName));return v;}
    void chooseVoice(){List<Voice> v=voices();String[] names=new String[v.size()+1];names[0]="Automatic";for(int i=0;i<v.size();i++)names[i+1]=v.get(i).getName();
        new AlertDialog.Builder(this).setTitle("Local voice for "+person().name).setItems(names,(d,i)->{prefs.edit().putString(voiceKey(),i==0?"":names[i]).apply();sample();}).show();}
    void sample(){speak(bn?person().bangla:person().greeting);}
    void speak(String text){
        if(text.isEmpty()||!ttsReady){voiceInfo.setText("Speech unavailable. Check Android text-to-speech settings.");return;}
        tts.stop();List<Voice> v=voices();
        if(v.isEmpty()){voiceInfo.setText("Install an offline "+(bn?"Bangla":"English")+" voice in Android speech settings.");return;}
        Voice pick=v.get(selected%v.size());for(Voice x:v)if(x.getName().equals(prefs.getString(voiceKey(),"")))pick=x;
        if(tts.setVoice(pick)!=TextToSpeech.SUCCESS){voiceInfo.setText("Voice unavailable. Choose another.");return;}
        tts.setPitch(person().pitch);tts.setSpeechRate(person().speed);
        voiceInfo.setText(pick.getName()+" · "+v.size()+" local voices · pitch "+person().pitch+" · rate "+person().speed);
        for(int i=0;i<text.length();){int end=Math.min(text.length(),i+3000);if(end<text.length()&&Character.isHighSurrogate(text.charAt(end-1)))end--;
            if(tts.speak(text.substring(i,end),TextToSpeech.QUEUE_ADD,null,UUID.randomUUID().toString())==TextToSpeech.ERROR){voiceInfo.setText("Playback failed. Check your installed speech voices.");break;}i=end;}
    }
    protected void onResume(){super.onResume();visible=true;}
    protected void onPause(){visible=false;if(tts!=null)tts.stop();super.onPause();}
    protected void onDestroy(){session.cancel();stopAuth();worker.shutdownNow();if(tts!=null)tts.shutdown();super.onDestroy();}
}
