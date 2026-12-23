package com.altronics.browser;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import org.json.*;
import android.speech.*;
import android.Manifest;
import android.content.pm.PackageManager;
import android.net.Uri;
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
    Button sign,models,probe,talk,send,language,again,refresh,google,call,interrupt;
    final Handler handler=new Handler(Looper.getMainLooper());
    final HandsFree hands=new HandsFree();
    final VoiceFaceState faceState=new VoiceFaceState();
    RobotFace robotFace;
    TextView reactionLabel;
    Runnable faceExpiry;
    int faceSampleIndex;
    final Map<String,JSONArray> history=new HashMap<>();
    CloudSession.GoogleFlow googleFlow;
    SpeechRecognizer recognizer;
    boolean googlePolling;
    long googleExpires;
    String callUtterance;
    final Runnable callDeadline=()->endCall("Hands-free session ended after five minutes.");
    final Runnable googlePoll=()->pollGoogle();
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
        robotFace=new RobotFace(this);
        robotFace.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        panel.addView(robotFace,new LinearLayout.LayoutParams(-1,dp(148)));
        reactionLabel=label("Robot face: Idle",14,DIM);
        btn(row(),"Try face (offline)",this::sampleFace);
        if(!VoiceBuild.ONLINE && ("com.altronics.voiceunifiedpreview".equals(getPackageName())||"com.altronics.voiceboardpreview".equals(getPackageName())||("com.altronics.c3lanpreview".equals(getPackageName())||"com.altronics.freevoicepreview".equals(getPackageName())))){
            Button relay=btn(row(),"Try continuous voice (local)",()->{
                if(tts!=null)tts.stop();
                Intent callPreview=new Intent();
                callPreview.setClassName(getPackageName(),"com.altronics.liverelay.MainActivity");
                startActivity(callPreview);
            });
            primary(relay);
        }
        if(!VoiceBuild.ONLINE && ("com.altronics.voiceboardpreview".equals(getPackageName())||("com.altronics.c3lanpreview".equals(getPackageName())||"com.altronics.freevoicepreview".equals(getPackageName())))){
            btn(row(),"Try robot display (mock)",()->{
                if(tts!=null)tts.stop();
                Intent boardPreview=new Intent();
                boardPreview.setClassName(getPackageName(),"com.altronics.browser.RobotBridgeActivity");
                startActivity(boardPreview);
            });
        }
        if(!VoiceBuild.ONLINE && ("com.altronics.c3lanpreview".equals(getPackageName())||"com.altronics.freevoicepreview".equals(getPackageName()))){
            btn(row(),"Connect C3 robot (Wi-Fi)",()->{
                if(tts!=null)tts.stop();
                Intent lanPreview=new Intent();
                lanPreview.setClassName(getPackageName(),"com.altronics.browser.C3LanActivity");
                startActivity(lanPreview);
            });
        }
        if(!VoiceBuild.ONLINE && "com.altronics.freevoicepreview".equals(getPackageName())){
            Button free=btn(row(),"Free AI conversation",()->{
                if(tts!=null)tts.stop();
                Intent freePreview=new Intent();
                freePreview.setClassName(getPackageName(),"com.altronics.browser.FreeVoiceActivity");
                startActivity(freePreview);
            });
            primary(free);
        }
        state=label(VoiceBuild.ONLINE
            ?"Private pilot. Activate with a tester code or listen to the local samples."
            :"Offline preview. Face and sample voices need no connection.",15,MINT);
        sign=btn(row(),"Activate tester",this::signAction);primary(sign);
        LinearLayout accounts=row();refresh=btn(accounts,"Refresh providers",this::refresh);
        models=btn(accounts,"Providers",this::pickModel);
        google=btn(row(),"Sign in with Google",this::startGoogle);
        if(VoiceBuild.ONLINE)label("Google signs you into Altronics. It does not connect a Gemini or ChatGPT subscription.",13,DIM);
        probe=btn(row(),"Test selected providers",()->ask("Say exactly: Altronics is connected.",true));
        profile=label("",18,INK);profile.setTypeface(Typeface.DEFAULT_BOLD);
        for(int i=0;i<6;i+=2){
            LinearLayout r=row();for(int j=i;j<i+2;j++){final int k=j;BrowserCore.Persona p=BrowserCore.PERSONAS[k];
            buttons[k]=btn(r,p.name+"  ·  "+p.age,()->{if(busy||recognizing)return;selected=k;reset();update();sample();});}
        }
        LinearLayout sounds=row();language=btn(sounds,"English",()->{bn=!bn;reset();update();sample();});btn(sounds,"Device voice",this::chooseVoice);
        voiceInfo=label("Preparing device speech…",13,DIM);
        LinearLayout samples=row();btn(samples,"Sample voice",this::sample);btn(samples,"Stop speech",()->{if(tts!=null)tts.stop();});
        LinearLayout callRow=row();call=btn(callRow,"Start hands-free",this::toggleCall);primary(call);
        interrupt=btn(callRow,"Interrupt",this::interruptCall);
        talk=btn(row(),"Talk once",this::listen);
        input=new EditText(this);input.setHint("Or type a question");input.setHintTextColor(DIM);input.setTextColor(INK);input.setBackground(bg(CARD));input.setPadding(dp(13),dp(12),dp(13),dp(12));input.setMaxLines(4);panel.addView(input);
        LinearLayout actions=row();send=btn(actions,"Send",()->ask(input.getText().toString(),false));again=btn(actions,"Replay",()->speak(last));btn(actions,"Clear",()->{if(!busy)reset();});
        reply=label("Your question and provider replies will appear here.",17,INK);reply.setTextIsSelectable(true);
        if(!VoiceBuild.ONLINE){
            for(View child:new View[]{(View)sign.getParent(),accounts,(View)google.getParent(),
                (View)probe.getParent(),callRow,(View)talk.getParent(),input,actions,reply})
                child.setVisibility(View.GONE);
            label("Tap Try face to cycle through four expressions. Sample voices use Android’s installed offline voices.",14,DIM);
        }
        if(VoiceBuild.ONLINE)label("Talk uses Android speech recognition and may send audio to its speech service. The pilot sends each question to Cloudflare and the providers you select. Multi-provider mode charges one pilot request per provider and speaks the first selected reply that succeeds. Hands-free is turn-based and stops when the app leaves the screen. Use Interrupt to speak over a reply.",14,DIM);
        update();tts=new TextToSpeech(this,result->runOnUiThread(()->{ttsReady=result==TextToSpeech.SUCCESS;voiceInfo.setText(ttsReady?"Tap a persona to preview its voice.":"No Android speech engine available.");
            if(ttsReady)tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                public void onStart(String id){}
                public void onDone(String id){runOnUiThread(()->afterSpeech(id,false));}
                public void onError(String id){runOnUiThread(()->afterSpeech(id,true));}
            });
        }));
        if(VoiceBuild.ONLINE&&session.signedIn())refresh();
    }
    void reset(){resetFace();if(hands.active())endCall("Hands-free ended.");history.clear();last="";reply.setText("");input.setText("");again.setEnabled(false);if(tts!=null)tts.stop();}
    void update(){
        prefs.edit().putBoolean("bn",bn).putInt("persona",selected).apply();
        profile.setText(person().name+"   /   "+person().role);profile.setTextColor(person().color);
        for(int i=0;i<6;i++){buttons[i].setBackground(bg(i==selected?person().color:CARD));buttons[i].setTextColor(i==selected?BG:BrowserCore.PERSONAS[i].color);}
        language.setText(bn?"বাংলা  ·  Switch":"English  ·  Switch");language.setEnabled(!busy);
        connected=VoiceBuild.ONLINE&&session.signedIn();
        sign.setText(connected?"Sign out":"Activate tester");sign.setEnabled(!busy);
        refresh.setEnabled(connected&&!busy);models.setEnabled(connected&&!busy&&available.length()>0);
        models.setText(providers.isEmpty()?"Providers":providerNames());
        probe.setEnabled(connected&&!busy&&!providers.isEmpty()&&!hands.active());
        google.setVisibility(connected?View.GONE:View.VISIBLE);google.setEnabled(!busy&&!googlePolling);
        google.setText(googleFlow==null?"Sign in with Google":"Cancel Google sign-in");
        call.setText(hands.active()?"End hands-free":"Start hands-free");
        call.setEnabled(hands.active()||(connected&&!busy&&!providers.isEmpty()&&!recognizing));
        interrupt.setEnabled(hands.stage()==HandsFree.Stage.SPEAKING);
        models.setEnabled(connected&&!busy&&!hands.active()&&available.length()>0);
        for(Button b:new Button[]{talk,send}){b.setEnabled(connected&&!busy&&!hands.active()&&!providers.isEmpty());b.setAlpha(b.isEnabled()?1f:.45f);}
        if(!VoiceBuild.ONLINE){
            sign.setEnabled(false);google.setVisibility(View.GONE);call.setEnabled(false);
            refresh.setEnabled(false);models.setEnabled(false);probe.setEnabled(false);
        }
        again.setEnabled(!last.isEmpty());talk.setText(busy?"Please wait…":"Talk to "+person().name);
    }
    interface Task{String run()throws Exception;}
    void work(String label,Task task,java.util.function.Consumer<String> done){
        if(!VoiceBuild.ONLINE||busy)return;busy=true;update();status(label);
        worker.execute(()->{
            try{String out=task.run();runOnUiThread(()->{if(isDestroyed())return;busy=false;done.accept(out);update();});}
            catch(Exception e){String msg=e instanceof ChatSession.Failure?e.getMessage():"Connection failed. Check your internet and try again.";
                runOnUiThread(()->{if(!isDestroyed()){busy=false;resetFace();if(hands.active())endCall(msg);else status(msg);update();}});}
        });
    }
    void signAction(){
        if(!VoiceBuild.ONLINE)return;
        if(connected){
            if(hands.active())endCall("Signing out…");
            work("Signing out…",()->{try{session.logout();return "Signed out.";}catch(Exception e){return "Signed out on this phone.";}},result->{available=new JSONObject();providers.clear();reset();status(result);});
            return;
        }
        if(googleFlow!=null){googleFlow=null;handler.removeCallbacks(googlePoll);update();}
        EditText code=new EditText(this);code.setSingleLine(true);code.setHint("Private tester code");code.setInputType(129);
        new AlertDialog.Builder(this).setTitle("Activate private pilot").setView(code)
            .setNegativeButton("Cancel",null).setPositiveButton("Activate",(d,w)->{
                String value=code.getText().toString();
                work("Activating…",()->session.activate(value).toString(),this::providerList);
            }).show();
    }
    void startGoogle(){
        if(!VoiceBuild.ONLINE)return;
        if(googleFlow!=null){googleFlow=null;handler.removeCallbacks(googlePoll);update();status("Google sign-in cancelled.");return;}
        if(busy||connected)return;
        busy=true;status("Opening Google sign-in…");update();
        worker.execute(()->{
            try{
                if(!session.googleReady())throw new ChatSession.Failure("Google sign-in needs server-side setup. Tester codes still work.");
                CloudSession.GoogleFlow flow=session.startGoogle();
                runOnUiThread(()->{
                    if(isDestroyed())return;
                    busy=false;googleFlow=flow;googleExpires=SystemClock.elapsedRealtime()+540000;update();
                    try{
                        startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(flow.url())).addCategory(Intent.CATEGORY_BROWSABLE));
                        status("Finish in your browser, then return to Altronics.");
                        handler.postDelayed(googlePoll,2200);
                    }catch(Exception noBrowser){googleFlow=null;status("No browser available.");update();}
                });
            }catch(Exception e){runOnUiThread(()->{if(isDestroyed())return;busy=false;status(e instanceof ChatSession.Failure?e.getMessage():"Google sign-in did not start. Try again.");update();});}
        });
    }
    void pollGoogle(){
        final CloudSession.GoogleFlow flow=googleFlow;
        if(flow==null||!visible||isDestroyed()||googlePolling)return;
        if(SystemClock.elapsedRealtime()>=googleExpires){googleFlow=null;status("Google sign-in expired.");update();return;}
        googlePolling=true;update();
        worker.execute(()->{
            try{
                boolean done=session.finishGoogle(flow);
                runOnUiThread(()->{
                    if(isDestroyed())return;googlePolling=false;
                    if(flow!=googleFlow){update();return;}
                    if(done){googleFlow=null;status("Signed in with Google.");refresh();}
                    else if(visible)handler.postDelayed(googlePoll,2600);
                    update();
                });
            }catch(Exception e){runOnUiThread(()->{if(isDestroyed())return;googlePolling=false;if(flow==googleFlow){googleFlow=null;status(e instanceof ChatSession.Failure?e.getMessage():"Could not complete Google sign-in. Try again.");}update();});}
        });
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
        if(hands.active()&&hands.stage()!=HandsFree.Stage.WAITING)return;
        final int persona=selected;final boolean bangla=bn;final boolean inCall=hands.active();final List<String> sendTo=new ArrayList<>(providers);final Map<String,JSONArray> context=test?Collections.emptyMap():new HashMap<>(history);
        last="";reply.setText(q);if(tts!=null)tts.stop();
        clearFaceExpiry();
        final long faceTicket=test ? 0 : faceState.beginReply();
        if(test)resetFace();else drawFace();
        work("Waiting for "+providerNames()+"…",()->session.chat(q,persona,bangla,sendTo,context).toString(),raw->{
            try{
                JSONObject envelope=new JSONObject(raw);JSONArray results=envelope.getJSONArray("results");
                StringBuilder text=new StringBuilder(q);
                for(int i=0;i<results.length();i++){
                    JSONObject result=results.getJSONObject(i);
                    if(!test&&(!inCall||hands.active())&&result.has("answer"))rememberTurn(result.optString("provider"),q,result.getString("answer"));
                    text.append("\n\n").append(CloudSession.label(result.optString("provider"))).append("\n")
                        .append(result.has("answer")?result.getString("answer"):result.optString("error","No reply"));
                }
                last=envelope.getString("answer");reply.setText(text.toString());if(!test)input.setText("");
                status(test?"At least one selected provider replied.":"Reply ready.");
                if(visible&&!test&&(!inCall||hands.active())){
                    JSONObject hint=envelope.optJSONObject("reaction");
                    VoiceFaceState.Pose pose=hint==null?VoiceFaceState.Pose.IDLE:
                        VoiceFaceState.decode(hint.opt("v"),hint.opt("gesture"),hint.opt("preview_only"));
                    if(faceState.accept(faceTicket,pose)){drawFace();expireFace(faceTicket);}
                }
                if(visible){if(hands.replying())speak(last,true);else if(!hands.active()&&!test&&!inCall)speak(last);}
            }catch(JSONException bad){resetFace();if(hands.active())endCall("Unreadable reply. Hands-free ended.");else status("The pilot returned an unreadable reply.");}
        });
    }
    String clip(String s){int n=s.offsetByCodePoints(0,Math.min(160,s.codePointCount(0,s.length())));return s.substring(0,n);}
    void rememberTurn(String id,String q,String a)throws JSONException{
        if(!Arrays.asList(CloudSession.PROVIDERS).contains(id))return;
        JSONArray old=history.get(id), next=new JSONArray();
        if(old!=null&&old.length()>0)next.put(old.getJSONObject(old.length()-1));
        next.put(new JSONObject().put("user",clip(q)).put("assistant",clip(a)));
        history.put(id,next);
    }
    void toggleCall(){
        if(hands.active()){endCall("Hands-free ended.");return;}
        if(!visible||!connected||busy||providers.isEmpty())return;
        if(!SpeechRecognizer.isRecognitionAvailable(this)){status("Android speech recognition unavailable. Use Talk once or type.");return;}
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},44);return;
        }
        startCall();
    }
    @Override public void onRequestPermissionsResult(int req,String[] perms,int[] grants){
        super.onRequestPermissionsResult(req,perms,grants);
        if(req==44){if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED&&visible)startCall();
            else status("Microphone denied. You can still type.");}
    }
    void startCall(){
        if(!visible||busy||!connected||providers.isEmpty()||!hands.start())return;
        history.clear();if(tts!=null)tts.stop();
        handler.postDelayed(callDeadline,300000);listenInCall();update();
    }
    void endCall(String message){
        resetFace();hands.stop();handler.removeCallbacks(callDeadline);callUtterance=null;releaseRecognizer();
        if(tts!=null)tts.stop();status(message);update();
    }
    void releaseRecognizer(){
        SpeechRecognizer old=recognizer;recognizer=null;
        if(old!=null){old.cancel();old.destroy();}
    }
    void interruptCall(){
        if(!hands.interrupt())return;
        resetFace();callUtterance=null;if(tts!=null)tts.stop();listenInCall();update();
    }
    void listenInCall(){
        if(!visible||hands.stage()!=HandsFree.Stage.LISTENING)return;
        releaseRecognizer();
        try{
            final SpeechRecognizer listener=SpeechRecognizer.createSpeechRecognizer(this);recognizer=listener;
            listener.setRecognitionListener(new RecognitionListener(){
                public void onReadyForSpeech(Bundle b){}
                public void onBeginningOfSpeech(){}
                public void onRmsChanged(float value){}
                public void onBufferReceived(byte[] b){}
                public void onEndOfSpeech(){}
                public void onEvent(int type,Bundle b){}
                public void onPartialResults(Bundle b){}
                public void onError(int error){if(recognizer!=listener)return;endCall(error==SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS?"Microphone permission is required.":"No speech result. Restart hands-free or type.");}
                public void onResults(Bundle b){
                    if(recognizer!=listener||!visible||hands.stage()!=HandsFree.Stage.LISTENING)return;
                    ArrayList<String> all=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if(all==null||all.isEmpty()||all.get(0).trim().isEmpty()){endCall("No speech detected. Start again or type.");return;}
                    releaseRecognizer();if(!hands.heard())return;
                    input.setText(all.get(0));ask(all.get(0),false);
                }
            });
            Intent req=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE,bn?"bn-BD":"en-US").putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
            listener.startListening(req);status("Listening…");update();
        }catch(Exception e){endCall("Android speech recognition unavailable. Use Talk once or type.");}
    }
    void afterSpeech(String id,boolean error){
        if(!id.equals(callUtterance)||!hands.active())return;
        callUtterance=null;
        if(error){endCall("Playback failed. Check your local voice settings.");return;}
        if(!hands.spoken()){endCall("Hands-free ended after ten turns.");return;}
        if(visible)listenInCall();else endCall("Hands-free ended.");
    }
    void listen(){
        if(!connected||busy||recognizing)return;if(tts!=null)tts.stop();
        Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,bn?"bn-BD":"en-US").putExtra(RecognizerIntent.EXTRA_PROMPT,"Talk to "+person().name).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
        try{recognizing=true;startActivityForResult(i,23);}catch(Exception e){recognizing=false;status("Speech recognition unavailable. Use the keyboard microphone or type.");}
    }
    protected void onActivityResult(int code,int result,Intent data){super.onActivityResult(code,result,data);recognizing=false;
        if(code==23&&result==RESULT_OK&&data!=null){ArrayList<String> a=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);if(a!=null&&!a.isEmpty()){input.setText(a.get(0));ask(a.get(0),false);}}}
    String voiceKey(){return "voice"+selected+bn;}
    List<Voice> voices(){ArrayList<Voice> v=new ArrayList<>();if(!ttsReady)return v;Set<Voice> choices=tts.getVoices();if(choices!=null)for(Voice x:choices)if(x.getLocale().getLanguage().equals(bn?"bn":"en")&&!x.isNetworkConnectionRequired()&&(x.getFeatures()==null||!x.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)))v.add(x);v.sort(Comparator.comparing(Voice::getName));return v;}
    void chooseVoice(){List<Voice> v=voices();String[] names=new String[v.size()+1];names[0]="Automatic";for(int i=0;i<v.size();i++)names[i+1]=v.get(i).getName();
        new AlertDialog.Builder(this).setTitle("Local voice for "+person().name).setItems(names,(d,i)->{prefs.edit().putString(voiceKey(),i==0?"":names[i]).apply();sample();}).show();}
    void sample(){speak(bn?person().bangla:person().greeting);}
    void speak(String text){if(!hands.active())speak(text,false);}
    void speak(String text, boolean auto){
        if(text.isEmpty()||!ttsReady){voiceInfo.setText("Speech unavailable. Check Android text-to-speech settings.");if(auto)endCall("No speech engine available.");return;}
        tts.stop();List<Voice> v=voices();
        if(v.isEmpty()){voiceInfo.setText("Install an offline "+(bn?"Bangla":"English")+" voice in Android speech settings.");if(auto)endCall("No local voice installed for the selected language.");return;}
        Voice pick=v.get(selected%v.size());for(Voice x:v)if(x.getName().equals(prefs.getString(voiceKey(),"")))pick=x;
        if(tts.setVoice(pick)!=TextToSpeech.SUCCESS){voiceInfo.setText("Voice unavailable. Choose another.");if(auto)endCall("Voice unavailable.");return;}
        tts.setPitch(person().pitch);tts.setSpeechRate(person().speed);
        voiceInfo.setText(pick.getName()+" · "+v.size()+" local voices · pitch "+person().pitch+" · rate "+person().speed);
        for(int i=0;i<text.length();){int end=Math.min(text.length(),i+3000);if(end<text.length()&&Character.isHighSurrogate(text.charAt(end-1)))end--;
            String id=UUID.randomUUID().toString();if(auto&&end==text.length())callUtterance=id;
            if(tts.speak(text.substring(i,end),TextToSpeech.QUEUE_ADD,null,id)==TextToSpeech.ERROR){voiceInfo.setText("Playback failed. Check your installed speech voices.");if(auto)endCall("Playback failed.");break;}i=end;}
    }
    void drawFace(){
        if(robotFace==null)return;
        VoiceFaceState.Pose pose=faceState.pose();
        robotFace.setGesture(pose);
        String name=switch(pose){case HAPPY->"Happy";case SAD->"Sad";case THINK->"Thinking";default->"Idle";};
        reactionLabel.setText("Robot face: "+name);
    }
    void clearFaceExpiry(){if(faceExpiry!=null){handler.removeCallbacks(faceExpiry);faceExpiry=null;}}
    void expireFace(long ticket){
        clearFaceExpiry();
        faceExpiry=()->{faceExpiry=null;if(faceState.expire(ticket)) drawFace();};
        handler.postDelayed(faceExpiry,3000);
    }
    void resetFace(){
        clearFaceExpiry();
        faceState.reset();
        if(robotFace!=null)robotFace.reset();
        drawFace();
    }
    void sampleFace(){
        if(!visible||busy||hands.active())return;
        String[] samples={"happy","sad","think","idle"};
        String demo=samples[Math.floorMod(faceSampleIndex++,samples.length)];
        long ticket=faceState.sample(VoiceFaceState.decode(1,demo,true));
        drawFace();
        expireFace(ticket);
    }
    protected void onResume(){super.onResume();visible=true;if(robotFace!=null)robotFace.setForeground(true);if(googleFlow!=null){handler.removeCallbacks(googlePoll);handler.post(googlePoll);}}
    protected void onPause(){visible=false;resetFace();if(robotFace!=null)robotFace.setForeground(false);handler.removeCallbacks(googlePoll);if(hands.active())endCall("Hands-free ended when the app left the screen.");else if(tts!=null)tts.stop();super.onPause();}
    protected void onDestroy(){handler.removeCallbacksAndMessages(null);releaseRecognizer();worker.shutdownNow();if(tts!=null)tts.shutdown();super.onDestroy();}
}
