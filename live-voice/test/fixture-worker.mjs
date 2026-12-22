import {routeAgentRequest} from "agents";
import {LiveCall as CoreCall} from "../src/worker.mjs";
import {createRouter} from "../src/policy.mjs";

// Local-only: binary marker frames drive the actual SDK's transcription and cancellation events.
export class LiveCall extends CoreCall {
  createTranscriber(){
    return {createSession:hooks=>({
      feed(chunk){
        const marker=new Uint8Array(chunk)[0];
        if(marker===1)hooks.onUtterance?.("first");
        if(marker===2)hooks.onSpeechStart?.();
        if(marker===3)hooks.onUtterance?.("second");
      },
      close(){}
    })};
  }
  tts={synthesize:async text=>Uint8Array.of(text.includes("second")?22:11,0).buffer};
  async onTurn(text,context){
    if(text==="first"){
      await new Promise(resolve=>setTimeout(resolve,700));
      return context.signal.aborted?"":"first reply";
    }
    return "second reply";
  }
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
