import { routeAgentRequest } from "agents";
import { LiveCall as CoreCall } from "../src/worker.mjs";
import { createRouter } from "../src/policy.mjs";

// Local-only deterministic energy detector, not transcription or production VAD.
// Loud audio starts the turn; roughly 280 ms of quiet ends it.
export class LiveCall extends CoreCall {
  createTranscriber(connection) {
    return this.withPlaybackCutoff({
      createSession(hooks) {
        let loud=0, quiet=0, active=false;
        return {
          feed(chunk) {
            let pcm=new DataView(chunk), sum=0;
            if(pcm.byteLength!==640)return;
            for(let i=0;i<640;i+=2){const s=pcm.getInt16(i,true);sum+=s*s;}
            if(sum/320 > 1000*1000){
              loud++;quiet=0;
              if(loud>=3&&!active){active=true;hooks.onSpeechStart?.();}
            }else{
              loud=0;
              if(active&&++quiet>=14){active=false;quiet=0;hooks.onUtterance?.("fixture");}
            }
          },
          close(){}
        };
      }
    },connection);
  }
  sequence=0;
  async onTurn(){return ++this.sequence%2===1?"low tone":"high tone";}
  tts={
    synthesize: async text=>{
      const seconds=3, rate=16000, data=new ArrayBuffer(seconds*rate*2), view=new DataView(data);
      const hz=text.includes("high")?660:392;
      for(let i=0;i<seconds*rate;i++){
        const fade=Math.min(1,i/180,(seconds*rate-i)/180);
        view.setInt16(i*2,Math.round(fade*3300*Math.sin(2*Math.PI*i*hz/rate)),true);
      }
      return data;
    }
  };
}
export default {
  fetch(req,env){
    return createRouter({
      checkSession:async s=>s==="Bearer "+"a".repeat(64),
      reserve:async()=>true,
      connect:routeAgentRequest
    })(req,{...env,VOICE_ENABLED:"yes",AI:{}});
  }
};
