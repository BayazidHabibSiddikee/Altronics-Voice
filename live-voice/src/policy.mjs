export const CALL_MS = 60_000;
export const MAX_TURNS = 5;
export const DAILY_CALLS = 3;
export const SAMPLE_HZ = 16_000;
export const MODEL = "@cf/google/gemma-4-26b-a4b-it";
const noStore = {"cache-control":"no-store", "x-content-type-options":"nosniff"};
const answer = (status,error) => Response.json({error},{status,headers:noStore});
export function nextBudget(record, day) {
  const used=record?.day===day?record.count:0;
  return Number.isInteger(used)&&used>=0&&used<DAILY_CALLS?{day,count:used+1}:null;
}
export function createRouter({checkSession,reserve,connect}) {
  return async (req, env) => {
    const url=new URL(req.url);
    const enabled=env.VOICE_ENABLED==="yes"&&!!env.AI;
    if (url.pathname==="/health"&&req.method==="GET")
      return Response.json({service:"Altronics Live Voice",enabled,provider:"cloudflare",languages:["en"],maxSeconds:CALL_MS/1000,maxTurns:MAX_TURNS},{headers:noStore});
    if(url.pathname!=="/v1/live"||req.method!=="GET")return answer(404,"Not found");
    if(!enabled)return answer(503,"Live pilot is disabled");
    if(req.headers.get("upgrade")?.toLowerCase()!=="websocket")return answer(426,"WebSocket required");
    if(url.searchParams.get("provider")!=="cloudflare"||url.searchParams.get("lang")!=="en"||url.searchParams.size!==2)
      return answer(400,"This pilot accepts one Cloudflare provider and English only");
    const credential=req.headers.get("authorization");
    if(!/^Bearer [a-f0-9]{64}$/.test(credential??""))return answer(401,"Active tester session required");
    try{
      const active=await checkSession(credential,env);
      if(!active)return answer(401,"Active tester session required");
      if(!await reserve(env))return answer(429,"Live pilot daily limit reached");
      // A fresh room per authorized connection. No app credential or public URL query reaches the room.
      const dest=new URL("/agents/live-call/"+crypto.randomUUID(),url.origin);
      const headers=new Headers(req.headers);
      headers.delete("authorization");
      headers.delete("cookie");
      return await connect(new Request(dest,{method:"GET",headers}),env)??answer(503,"Voice room unavailable");
    }catch{return answer(503,"Voice pilot unavailable");}
  };
}

export const MAX_PCM_FRAME=6_400;
export const PCM_BYTES_PER_SECOND=SAMPLE_HZ*2;
export const MAX_CALL_PCM=PCM_BYTES_PER_SECOND*CALL_MS/1000;
const PCM_BURST=PCM_BYTES_PER_SECOND;
const FRAMES_PER_SECOND=80;
const CONTROL_MESSAGES=new Set(["start_call","end_call","interrupt","start_of_speech","end_of_speech"]);
export function isVoiceControl(message){
  if(typeof message!=="string"||message.length>1024)return false;
  try{return CONTROL_MESSAGES.has(JSON.parse(message)?.type);}
  catch{return false;}
}
export function newAudioBudget(now) {
  return {at:now,bytes:PCM_BURST,frames:FRAMES_PER_SECOND,total:0};
}
export function takeAudio(record,count,now){
  if(!record||!Number.isInteger(count)||count<2||count%2||count>MAX_PCM_FRAME||record.total+count>MAX_CALL_PCM)
    return null;
  const elapsed=Math.max(0,now-record.at)/1000;
  const bytes=Math.min(PCM_BURST,record.bytes+elapsed*PCM_BYTES_PER_SECOND);
  const frames=Math.min(FRAMES_PER_SECOND,record.frames+elapsed*FRAMES_PER_SECOND);
  if(bytes<count||frames<1)return null;
  return {at:Math.max(now,record.at),bytes:bytes-count,frames:frames-1,total:record.total+count};
}
