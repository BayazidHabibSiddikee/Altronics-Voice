package com.altronics.browser;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import org.json.*;
import android.speech.RecognizerIntent;
import android.speech.tts.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    static final int BG=0xff101a21,CARD=0xff20323e,INK=0xffeff7f9,DIM=0xffb2c4ce,MINT=0xff65efd0;
    CloudSession session; JSONObject available = new JSONObject(); final List<String> providers = new ArrayList<>(); SharedPreferences prefs; ExecutorService worker=Executors.newSingleThreadExecutor();
    TextToSpeech tts; boolean ttsReady,busy,connected,bn,visible,recognizing; int selected;
    TextView state,profile,reply,voiceInfo;EditText input;
    Button sign,models,probe,talk,send,language,again,refresh;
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
        prefs=getSharedPreferences("local",MODE_PRIVATE);session=new CloudSession(prefs);bn=prefs.getBoolean("bn",false);selected=prefs.getInt("persona",2);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(BG);scroll.setFillViewport(true);scroll.setFitsSystemWindows(true);
        panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(14),dp(14),dp(14),dp(30));scroll.addView(panel);setContentView(scroll);
        label("Altronics Voice",27,INK).setTypeface(Typeface.DEFAULT_BOLD);
        state=label("Private pilot. Activate with a tester code or listen to the local samples.",15,MINT);
        sign=btn(row(),"Activate tester",this::signAction);primary(sign);
        LinearLayout accounts=row();refresh=btn(accounts,"Refresh providers",this::refresh);
        models=btn(accounts,"Providers",this::pickModel);
        probe=btn(row(),"Test selected providers",()->ask("Say exactly: Altronics is connected.",true));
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
        reply=label("Your question and provider replies will appear here.",17,INK);reply.setTextIsSelectable(true);
        label("Talk uses Android speech recognition and may send audio to its speech service. The pilot sends each question to Cloudflare and the providers you select. Multi-provider mode charges one pilot request per provider and speaks the first selected reply that succeeds. This pilot is turn-based.",14,DIM);
        update();tts=new TextToSpeech(this,result->runOnUiThread(()->{ttsReady=result==TextToSpeech.SUCCESS;voiceInfo.setText(ttsReady?"Tap a persona to preview its voice.":"No Android speech engine available.");}));
        if(session.signedIn())refresh();
    }
    void reset(){last="";reply.setText("");input.setText("");again.setEnabled(false);if(tts!=null)tts.stop();}
    void update(){
        prefs.edit().putBoolean("bn",bn).putInt("persona",selected).apply();
        profile.setText(person().name+"   /   "+person().role);profile.setTextColor(person().color);
        for(int i=0;i<6;i++){buttons[i].setBackground(bg(i==selected?person().color:CARD));buttons[i].setTextColor(i==selected?BG:BrowserCore.PERSONAS[i].color);}
        language.setText(bn?"বাংলা  ·  Switch":"English  ·  Switch");language.setEnabled(!busy);
        connected=session.signedIn();
        sign.setText(connected?"Sign out":"Activate tester");sign.setEnabled(!busy);
        refresh.setEnabled(connected&&!busy);models.setEnabled(connected&&!busy&&available.length()>0);
        models.setText(providers.isEmpty()?"Providers":providerNames());
        probe.setEnabled(connected&&!busy&&!providers.isEmpty());
        for(Button b:new Button[]{talk,send}){b.setEnabled(connected&&!busy&&!providers.isEmpty());b.setAlpha(b.isEnabled()?1f:.45f);}
        again.setEnabled(!last.isEmpty());talk.setText(busy?"Please wait…":"Talk to "+person().name);
    }
    interface Task{String run()throws Exception;}
    void work(String label,Task task,java.util.function.Consumer<String> done){
        if(busy)return;busy=true;update();status(label);
        worker.execute(()->{
            try{String out=task.run();runOnUiThread(()->{if(isDestroyed())return;busy=false;done.accept(out);update();});}
            catch(Exception e){String msg=e instanceof ChatSession.Failure?e.getMessage():"Connection failed. Check your internet and try again.";
                runOnUiThread(()->{if(!isDestroyed()){busy=false;status(msg);update();}});}
        });
    }
    void signAction(){
        if(connected){
            work("Signing out…",()->{try{session.logout();return "Signed out.";}catch(Exception e){return "Signed out on this phone.";}},result->{available=new JSONObject();providers.clear();reset();status(result);});
            return;
        }
        EditText code=new EditText(this);code.setSingleLine(true);code.setHint("Private tester code");code.setInputType(129);
        new AlertDialog.Builder(this).setTitle("Activate private pilot").setView(code)
            .setNegativeButton("Cancel",null).setPositiveButton("Activate",(d,w)->{
                String value=code.getText().toString();
                work("Activating…",()->session.activate(value).toString(),this::providerList);
            }).show();
    }
    void refresh(){work("Checking enabled providers…",()->session.providers().toString(),this::providerList);}
    void providerList(String serialized){
        try{available=new JSONObject(serialized);}catch(JSONException e){status("Could not read provider settings.");return;}
        providers.removeIf(id->available.optString(id,"").isEmpty()||available.isNull(id));
        if(providers.isEmpty())for(String id:CloudSession.PROVIDERS)if(!available.isNull(id)&&!available.optString(id,"").isEmpty()){providers.add(id);break;}
        status(providers.isEmpty()?"No providers enabled on this pilot.":"Ready · "+providerNames());
    }
    String providerNames(){List<String> out=new ArrayList<>();for(String id:providers)out.add(CloudSession.label(id));return String.join(" + ",out);}
    void pickModel(){
        List<String> ids=new ArrayList<>();for(String id:CloudSession.PROVIDERS)if(!available.isNull(id)&&!available.optString(id,"").isEmpty())ids.add(id);
        if(ids.isEmpty())return;
        String[] labels=new String[ids.size()];boolean[] checks=new boolean[ids.size()];
        List<String> selectedProviders=new ArrayList<>(providers);
        for(int i=0;i<ids.size();i++){labels[i]=CloudSession.label(ids.get(i));checks[i]=providers.contains(ids.get(i));}
        new AlertDialog.Builder(this).setTitle("Choose one or more providers").setMultiChoiceItems(labels,checks,(dlg,i,v)->{
            if(v&&!selectedProviders.contains(ids.get(i)))selectedProviders.add(ids.get(i));
            if(!v)selectedProviders.remove(ids.get(i));
        }).setNegativeButton("Cancel",null).setPositiveButton("Use selected",(dlg,w)->{
            if(selectedProviders.isEmpty()){status("Select at least one provider.");return;}
            providers.clear();providers.addAll(selectedProviders);update();status("Ready · "+providerNames());
        }).show();
    }
    void ask(String q,boolean test){
        if(!connected||busy||providers.isEmpty()||q.trim().isEmpty())return;
        final int persona=selected;final boolean bangla=bn;final List<String> sendTo=new ArrayList<>(providers);
        last="";reply.setText(q);if(tts!=null)tts.stop();
        work("Waiting for "+providerNames()+"…",()->session.chat(q,persona,bangla,sendTo).toString(),raw->{
            try{
                JSONObject envelope=new JSONObject(raw);JSONArray results=envelope.getJSONArray("results");
                StringBuilder text=new StringBuilder(q);
                for(int i=0;i<results.length();i++){
                    JSONObject result=results.getJSONObject(i);
                    text.append("\n\n").append(CloudSession.label(result.optString("provider"))).append("\n")
                        .append(result.has("answer")?result.getString("answer"):result.optString("error","No reply"));
                }
                last=envelope.getString("answer");reply.setText(text.toString());if(!test)input.setText("");
                status(test?"At least one selected provider replied.":"Reply ready.");if(visible)speak(last);
            }catch(JSONException bad){status("The pilot returned an unreadable reply.");}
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
    protected void onDestroy(){worker.shutdownNow();if(tts!=null)tts.shutdown();super.onDestroy();}
}
