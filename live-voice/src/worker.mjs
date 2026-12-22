import { DurableObject } from "cloudflare:workers";
import { Agent, routeAgentRequest } from "agents";
import { withVoice, WorkersAIFluxSTT } from "agents/voice";
import { withPlaybackCutoff } from "./speech-onset.mjs";
import { MODEL, SAMPLE_HZ, CALL_MS, MAX_TURNS, nextBudget, createRouter, isVoiceControl, newAudioBudget, takeAudio } from "./policy.mjs";

export class LiveBudget extends DurableObject {
  async reserve(){
    return this.ctx.storage.transaction(async tx=>{
      const day=new Date().toISOString().slice(0,10),current=await tx.get("budget");
      const next=nextBudget(current,day);
      if(!next)return false;
      await tx.put("budget",next);
      return true;
    });
  }
}
const Base = withVoice(Agent,{audioFormat:"pcm16",sampleRate:SAMPLE_HZ,historyLimit:4,diagnostics:{enabled:false}});
export class LiveCall extends Base {
  constructor(ctx,env){
    super(ctx,env);
    // withVoice installs the dispatcher in its constructor. Limit native PCM before STT gets it.
    const dispatch=this.onMessage.bind(this);
    this.onMessage=(connection,message)=>{
      if(typeof message==="string"){
        if(!isVoiceControl(message)){this.rejectInput(connection);return;}
        return dispatch(connection,message);
      }
      if(this.active!==connection.id||Date.now()>=this.expires){
        this.rejectInput(connection);return;
      }
      const count=message instanceof ArrayBuffer?message.byteLength:0;
      const next=takeAudio(this.audioBudget,count,Date.now());
      if(!next){this.rejectInput(connection);return;}
      this.audioBudget=next;
      return dispatch(connection,message);
    };
  }
  audioBudget=null;
  rejectInput(connection){
    if(this.active===connection.id){
      this.forceEndCall(connection);
      this.onCallEnd(connection);
    }
    connection.close(1008,"Invalid or excessive audio input");
  }
  started=false;
  active=null;
  expires=0;
  timer=null;
  turns=0;
  messages=[];
  transcriber=new WorkersAIFluxSTT(this.env.AI,{sampleRate:SAMPLE_HZ});
  createTranscriber(connection){
    return this.withPlaybackCutoff(this.transcriber,connection);
  }
  withPlaybackCutoff(provider,connection){
    return withPlaybackCutoff(provider,()=>{
      if(this.active===connection.id)
        connection.send('{"type":"playback_interrupt"}');
    });
  }
  tts={synthesize:async(text,signal)=>{
    if(signal?.aborted||!this.active||Date.now()>=this.expires)return null;
    const output=await this.env.AI.run("@cf/deepgram/aura-2-en",{text:text.slice(0,600),speaker:"luna",encoding:"linear16",container:"none",sample_rate:SAMPLE_HZ});
    if(!(output instanceof ReadableStream))throw Error("Unexpected speech response");
    const buffer=await new Response(output).arrayBuffer();
    if(signal?.aborted||!this.active)return null;
    const head=new Uint8Array(buffer,0,Math.min(buffer.byteLength,4));
    const tag=String.fromCharCode(...head);
    if(!buffer.byteLength||buffer.byteLength%2||buffer.byteLength>SAMPLE_HZ*2*24||tag.startsWith("RIFF")||tag.startsWith("ID3"))
      throw Error("Unexpected PCM output");
    return buffer;
  }};
  beforeCallStart(connection){
    if(this.started)return false;
    this.started=true;
    this.active=connection.id;
    this.expires=Date.now()+CALL_MS;
    this.audioBudget=newAudioBudget(Date.now());
    this.timer=setTimeout(()=>this.stop(connection),CALL_MS);
    return true;
  }
  stop(connection){
    if(this.active!==connection.id)return;
    this.forceEndCall(connection);
    this.onCallEnd(connection);
    connection.close(1000,"Pilot call ended");
  }
  onCallEnd(connection){
    if(this.active!==connection.id)return;
    this.active=null;
    clearTimeout(this.timer);
    this.timer=null;
    this.messages=[];
    this.audioBudget=null;
  }
  // Override SDK persistence: retain only completed turns in memory for this call.
  saveMessage(role,text){
    if(this.active&&Date.now()<this.expires&&["user","assistant"].includes(role)&&typeof text==="string"){
      this.messages.push({role,content:text.slice(0,600)});
      if(this.messages.length>4)this.messages.shift();
    }
  }
  getConversationHistory(){return this.messages.slice();}
  async onTurn(transcript,context){
    const {connection,signal}=context;
    if(this.active!==connection.id||Date.now()>=this.expires||signal?.aborted)return "";
    if(++this.turns>MAX_TURNS){this.stop(connection);return "";}
    if(typeof transcript!=="string"||!transcript.trim())return "";
    const messages=[
      {role:"system",content:"You are Altronics Voice. Reply in English, one or two short spoken sentences. Never claim to operate a physical robot."},
      ...context.messages.slice(-4),
      {role:"user",content:transcript.slice(0,600)}
    ];
    const r=await this.env.AI.run(MODEL,{messages,max_completion_tokens:160,chat_template_kwargs:{enable_thinking:false}});
    // The SDK's AbortSignal stops old playback; do not emit a canceled generation.
    if(signal?.aborted||this.active!==connection.id||Date.now()>=this.expires)return "";
    const text=r?.choices?.[0]?.message?.content??r?.response;
    return typeof text==="string"?text.trim().slice(0,600):"";
  }
}
export default {
  fetch:createRouter({
    async checkSession(credential,env){
      const r=await env.PILOT_AUTH.fetch("https://altronics-internal.invalid/me",{
        headers:{authorization:credential},redirect:"manual"
      });
      if(!r.ok)return false;
      const state=await r.json();
      return Number.isFinite(state.limit)&&state.payments===false;
    },
    reserve:env=>env.LiveBudget.getByName("pilot").reserve(),
    connect:routeAgentRequest
  })
};
