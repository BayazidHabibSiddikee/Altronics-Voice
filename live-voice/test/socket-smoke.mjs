import assert from "node:assert/strict";
import {readFileSync} from "node:fs";
import {Miniflare,convertV4MiniflareOptions} from "miniflare";
const scriptPath=process.argv[2];
if(!scriptPath)throw Error("Pass the fixture bundle path");
const options=convertV4MiniflareOptions({host:"127.0.0.1",workers:[{
  name:"fixture",
  modules:[{type:"ESModule",path:"fixture-worker.js",contents:readFileSync(scriptPath,"utf8")}],
  compatibilityDate:"2026-12-22",compatibilityFlags:["nodejs_compat"],
  durableObjects:{LiveCall:{className:"LiveCall",useSQLite:true}}
}],telemetry:{enabled:false}});
const mf=new Miniflare(options);
let sock;
const frames=[];
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
async function until(fn){
 for(let i=0;i<120;i++){const v=frames.find(fn);if(v!==undefined)return v;await sleep(35);}
 throw Error("Expected frame missing: "+JSON.stringify(frames).slice(-760));
}
try{
 const url="https://fixture.invalid/v1/live?provider=cloudflare&lang=en";
 const rejected=await mf.dispatchFetch(url,{headers:{upgrade:"websocket"}});
 assert.equal(rejected.status,401);
 const response=await mf.dispatchFetch(url,{headers:{upgrade:"websocket",authorization:"Bearer "+"a".repeat(64)}});
 if(response.status!==101)throw Error("Fixture open failed: "+response.status+" "+await response.text());
 sock=response.webSocket;
 sock.addEventListener("message",e=>frames.push(typeof e.data==="string"?JSON.parse(e.data):new Uint8Array(e.data)[0]));
 sock.accept();
 sock.send(JSON.stringify({type:"start_call"}));
 await until(v=>v?.type==="status"&&v.status==="listening");
 const config=await until(v=>v?.type==="audio_config");
 assert.equal(config.format,"pcm16");assert.equal(config.sampleRate,16000);
 sock.send(Uint8Array.of(1,0).buffer);
 await until(v=>v?.type==="status"&&v.status==="thinking");
 sock.send(Uint8Array.of(2,0).buffer);
 await until(v=>v?.type==="playback_interrupt");
 sock.send(Uint8Array.of(3,0).buffer);
 await until(v=>v===22);
 await sleep(800);
 assert.ok(!frames.includes(11),"canceled first audio reached playback");
 sock.send(JSON.stringify({type:"end_call"}));
 await until(v=>v?.type==="status"&&v.status==="idle");
 sock.close();
 const r2=await mf.dispatchFetch(url,{headers:{upgrade:"websocket",authorization:"Bearer "+"a".repeat(64)}});
 assert.equal(r2.status,101);
 sock=r2.webSocket;
 const shut=new Promise((resolve,reject)=>{
   const timer=setTimeout(()=>reject(Error("Expected oversized frame close")),4000);
   sock.addEventListener("close",e=>{clearTimeout(timer);resolve(e.code);},{once:true});
 });
 sock.addEventListener("message",e=>{
   if(typeof e.data==="string"&&JSON.parse(e.data)?.status==="listening")
     sock.send(new Uint8Array(6402).buffer);
 });
 sock.accept();
 sock.send(JSON.stringify({type:"start_call"}));
 assert.equal(await shut,1008);
 console.log("Local SDK socket passed: barge-in canceled old audio; later PCM produced a second reply; oversized capture was stopped.");
} finally {sock?.close();await mf.dispose();}
