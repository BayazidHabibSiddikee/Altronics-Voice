import test from "node:test";
import assert from "node:assert/strict";
import {createRouter,nextBudget,DAILY_CALLS,newAudioBudget,takeAudio,isVoiceControl,MAX_PCM_FRAME,MAX_CALL_PCM} from "../src/policy.mjs";
const token="a".repeat(64),env={VOICE_ENABLED:"yes",AI:{}};
const request=(path="/v1/live?provider=cloudflare&lang=en",bearer=token,extra={})=>
 new Request("https://fixture.invalid"+path,{headers:{upgrade:"websocket",authorization:"Bearer "+bearer,cookie:"fixture-cookie",...extra}});
function fixture(use=true,limit=true){
 let seen=[];
 let route=createRouter({checkSession:async a=>{seen.push(["auth",a]);return use},reserve:async ()=>{seen.push(["quota"]);return limit},
  connect:async req=>{seen.push(["room",req]);return new Response("test-upgrade")}});
 return {seen,route};
}
test("disabled sandbox and invalid shape don't call auth or AI",async()=>{
 const {seen,route}=fixture();
 assert.equal((await route(request(),{})).status,503);
 assert.equal((await route(request("/agents/live-call/unrelated"),env)).status,404);
 assert.equal((await route(request("/v1/live?provider=gemini&lang=en"),env)).status,400);
 assert.equal((await route(request("/v1/live?provider=cloudflare&lang=bn"),env)).status,400);
 assert.equal((await route(request(undefined,"bad"),env)).status,401);
 assert.deepEqual(seen,[]);
});
test("expired session and exhausted budget are denied before opening room",async()=>{
 let s=fixture(false);
 assert.equal((await s.route(request(),env)).status,401);
 assert.deepEqual(s.seen.map(x=>x[0]),["auth"]);
 s=fixture(true,false);
 assert.equal((await s.route(request(),env)).status,429);
 assert.deepEqual(s.seen.map(x=>x[0]),["auth","quota"]);
});
test("authorized rooms are unique and do not receive app credentials",async()=>{
 const {seen,route}=fixture();
 assert.equal((await route(request(),env)).status,200);
 assert.equal((await route(request(),env)).status,200);
 const [r1,r2]=seen.filter(x=>x[0]==="room").map(x=>x[1]);
 assert.match(new URL(r1.url).pathname,/^\/agents\/live-call\/[a-f0-9-]{36}$/);
 assert.notEqual(r1.url,r2.url);
 assert.equal(r1.headers.get("authorization"),null);
 assert.equal(r1.headers.get("cookie"),null);
 assert.equal(new URL(r1.url).search,"");
});
test("global UTC cap resets only upon a new day",()=>{
 let state;
 for(let i=1;i<=DAILY_CALLS;i++){state=nextBudget(state,"2026-12-22");assert.equal(state.count,i)}
 assert.equal(nextBudget(state,"2026-12-22"),null);
 assert.equal(nextBudget(state,"2026-12-23").count,1);
});

test("accepts ordinary audio frames, caps bursts and closes a fixed byte budget",()=>{
 const initial=newAudioBudget(1000);
 assert.ok(takeAudio(initial,640,1020));
 for(const n of [0,1,3,MAX_PCM_FRAME+2])assert.equal(takeAudio(initial,n,1020),null);
 assert.equal(takeAudio({...initial,total:MAX_CALL_PCM},640,2000),null);
 let s=initial;
 for(let i=0;i<5;i++)s=takeAudio(s,MAX_PCM_FRAME,1000);
 assert.equal(takeAudio(s,640,1000),null);
 assert.ok(takeAudio(s,640,1020));
 s=initial;
 for(let i=0;i<80;i++)s=takeAudio(s,2,1000);
 assert.equal(takeAudio(s,2,1000),null);
});
test("only known low-volume voice controls are forwarded",()=>{
 assert.ok(isVoiceControl('{"type":"start_call"}'));
 assert.ok(isVoiceControl('{"type":"interrupt"}'));
 assert.ok(!isVoiceControl('{"type":"text_message","text":"hello"}'));
 assert.ok(!isVoiceControl('{'));
 assert.ok(!isVoiceControl('{"type":"end_call"}'+" ".repeat(1100)));
});
