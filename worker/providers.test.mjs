import test from "node:test";
import assert from "node:assert/strict";
import {DatabaseSync} from "node:sqlite";
import worker from "./worker.mjs";
import {available,context,generate,ids,CLOUDFLARE_MODEL,FREE_GEMINI_MODEL} from "./providers.mjs";
const token="a".repeat(64);
const calls=[];
let active=0, maxActive=0;
const fixture={OPENAI_API_KEY:"fixture-openai",OPENAI_MODEL:"gpt-fixture",GEMINI_API_KEY:"fixture-gemini",GEMINI_MODEL:"gemini-fixture",ANTHROPIC_API_KEY:"fixture-claude",ANTHROPIC_MODEL:"claude-fixture",AI:{run:async ()=>({response:"cloud answer",usage:{neurons:2}})}};
const mock=async (url,options)=>{
  calls.push({url,options});
  active++;maxActive=Math.max(maxActive,active);
  await new Promise(resolve=>setTimeout(resolve,3));
  active--;
  if(url.includes("openai"))return Response.json({choices:[{message:{content:"openai answer"}}]});
  if(url.includes("googleapis"))return Response.json({candidates:[{content:{parts:[{thought:true,text:"hidden"},{text:"gemini answer"}]}}]});
  return Response.json({content:[{type:"text",text:"claude answer"}]});
};
test("allowlisted orders and configuration",()=>{
  assert.deepEqual(ids(),["cloudflare"]);
  assert.deepEqual(ids(["claude","openai"]),["claude","openai"]);
  for(const x of [[],["gemini","gemini"],["constructor"],"openai",[null]])assert.throws(()=>ids(x));
  assert.deepEqual(available({}),{cloudflare:null,openai:null,gemini:null,claude:null});
  assert.equal(available(fixture).cloudflare,CLOUDFLARE_MODEL);
});
test("history is bounded and isolated by provider",async()=>{
  const input={gemini:[{user:"my number is twelve",assistant:"noted"}]};
  const rows=context(input,["gemini"]);
  assert.deepEqual(rows.gemini,[{role:"user",content:"my number is twelve"},{role:"assistant",content:"noted"}]);
  assert.throws(()=>context(input,["openai"]));
  assert.throws(()=>context({gemini:[{user:"x".repeat(161),assistant:"y"}]},["gemini"]));
  let wire;
  await generate("gemini",fixture,fixture.GEMINI_MODEL,"persona","what number",async(u,o)=>{
    wire=JSON.parse(o.body);
    return Response.json({candidates:[{content:{parts:[{text:"twelve"}]}}]});
  },rows.gemini);
  assert.deepEqual(wire.contents.map(x=>x.role),["user","model","user"]);
  assert.equal(wire.contents[0].parts[0].text,"my number is twelve");
});
test("native requests use official endpoints and parse results",async()=>{
  for(const id of ["cloudflare","openai","gemini","claude"]){
    const result=await generate(id,fixture,available(fixture)[id],"persona","question",mock);
    assert.equal(result.answer,(id==="cloudflare"?"cloud":id)+" answer");
  }
  assert.equal(calls[0].options.headers.Authorization,"Bearer fixture-openai");
  assert.equal(calls[1].options.headers["x-goog-api-key"],"fixture-gemini");
  assert.equal(calls[2].options.headers["x-api-key"],"fixture-claude");
  assert.ok(calls.every(c=>c.options.redirect==="error"));
  await assert.rejects(generate("openai",fixture,"gpt-fixture","p","q",async()=>new Response("private failure",{status:403})),/^Error: Provider unavailable$/);
});
async function dbEnv(){
  const db=new DatabaseSync(":memory:");
  db.exec("CREATE TABLE customers(id TEXT PRIMARY KEY,plan TEXT DEFAULT 'free',disabled INTEGER DEFAULT 0); CREATE TABLE sessions(hash TEXT,customer TEXT,device TEXT,expires INTEGER); CREATE TABLE settings(id INTEGER PRIMARY KEY,paused INTEGER,daily_cap INTEGER); CREATE TABLE usage(id TEXT PRIMARY KEY,day TEXT,customer TEXT,outcome TEXT,neurons INTEGER); INSERT INTO customers(id) VALUES('x'); INSERT INTO settings VALUES(1,0,50)");
  const digest=await crypto.subtle.digest("SHA-256",new TextEncoder().encode(token));
  db.prepare("INSERT INTO sessions VALUES(?,'x','test',?)").run(Buffer.from(digest).toString("hex"),Math.floor(Date.now()/1000)+999);
  const env={...fixture,DB:{prepare(sql){return {bind(...p){return {first:async()=>db.prepare(sql).get(...p),all:async()=>({results:db.prepare(sql).all(...p)}),run:async()=>db.prepare(sql).run(...p)}}}}}};
  return {db,env};
}
const request=(path,body,authorized=true)=>new Request("https://pilot.invalid"+path,{method:body?"POST":"GET",headers:authorized?{Authorization:"Bearer "+token}:{},body:body?JSON.stringify(body):undefined});
const prompt=providers=>({persona:2,language:"en",text:"hi",providers});
test("real Worker dispatch: auth, backward compatibility, parallel comparison and atomic caps",async()=>{
  const {db,env}=await dbEnv();
  const original=globalThis.fetch;globalThis.fetch=mock;maxActive=0;
  try{
    assert.equal((await worker.fetch(request("/providers",null,false),env)).status,401);
    const caps=await (await worker.fetch(request("/providers"),env)).json();
    assert.equal(caps.providers.claude,"claude-fixture");assert.ok(!JSON.stringify(caps).includes("fixture-claude"));
    const one=await worker.fetch(request("/chat",prompt(undefined)),env);
    assert.equal(one.status,200);assert.equal((await one.json()).answer,"cloud answer");
    const all=await worker.fetch(request("/chat",prompt(["gemini","cloudflare","claude","openai"])),env);
    assert.equal(all.status,200);
    const body=await all.json();
    assert.deepEqual(body.results.map(r=>r.provider),["gemini","cloudflare","claude","openai"]);
    assert.equal(body.answer,"gemini answer");assert.ok(maxActive>=3);
    assert.equal(db.prepare("SELECT count(*) n FROM usage").get().n,5);
    db.exec("UPDATE settings SET daily_cap=6");
    assert.equal((await worker.fetch(request("/chat",prompt(["cloudflare","gemini"])),env)).status,429);
    assert.equal(db.prepare("SELECT count(*) n FROM usage").get().n,5);
    assert.equal((await worker.fetch(request("/chat",prompt(["cloudflare","gemini"])),{...env,GEMINI_API_KEY:""})).status,409);
    assert.equal((await worker.fetch(request("/chat",prompt(["cloudflare","cloudflare"])),env)).status,400);
    db.exec("UPDATE settings SET daily_cap=50");
    globalThis.fetch=async()=>new Response("internal upstream details",{status:500});
    const partial=await (await worker.fetch(request("/chat",prompt(["gemini","cloudflare"])),env)).json();
    assert.equal(partial.answer,"cloud answer");
    assert.deepEqual(partial.results[0],{provider:"gemini",error:"Provider temporarily unavailable"});
    assert.equal(db.prepare("SELECT count(*) n FROM usage WHERE outcome='failed'").get().n,1);
  }finally{globalThis.fetch=original;db.close();}
});
test("Google login validates state and binds the callback to the original app proof",async()=>{
  const {db,env}=await dbEnv();const old=globalThis.fetch;
  db.exec("ALTER TABLE customers ADD COLUMN email TEXT; CREATE TABLE oauth_flows(id TEXT PRIMARY KEY,proof TEXT,device TEXT,state TEXT,verifier TEXT,expires INTEGER,used INTEGER DEFAULT 0,customer TEXT); CREATE TABLE devices(id TEXT PRIMARY KEY,customer TEXT)");
  env.DB.batch=async rows=>{for(const row of rows)await row.run();};
  Object.assign(env,{GOOGLE_CLIENT_ID:"fake.apps.googleusercontent.com",GOOGLE_CLIENT_SECRET:"fixture-secret",PUBLIC_ORIGIN:"https://pilot.invalid",GOOGLE_ALLOWED_EMAILS:"tester@example.invalid"});
  let tokenCalls=0,verifiedEmail="not-invited@example.invalid";
  globalThis.fetch=async(u,o)=>{
    if(u==="https://oauth2.googleapis.com/token"){
      tokenCalls++;
      assert.equal(o.body.get("grant_type"),"authorization_code");
      assert.equal(o.body.get("redirect_uri"),"https://pilot.invalid/auth/callback");
      assert.match(o.body.get("code_verifier"),/^[a-f0-9]{64}$/);
      return Response.json({access_token:"fixture-token"});
    }
    assert.equal(u,"https://openidconnect.googleapis.com/v1/userinfo");
    return Response.json({sub:"test-subject",email:verifiedEmail,email_verified:true});
  };
  const device=crypto.randomUUID(),proof="b".repeat(64);
  try{
    assert.equal((await worker.fetch(request("/auth/start",{device,proof},false),{...env,GOOGLE_CLIENT_SECRET:""})).status,503);
    const start=await (await worker.fetch(request("/auth/start",{device,proof},false),env)).json();
    const url=new URL(start.url);assert.equal(url.hostname,"accounts.google.com");
    assert.equal(url.searchParams.get("code_challenge_method"),"S256");
    assert.notEqual(url.searchParams.get("code_challenge"),proof);
    const state=url.searchParams.get("state");
    assert.equal((await worker.fetch(request("/auth/callback?state="+"d".repeat(64)+"&code=x",null,false),env)).status,401);
    assert.equal(tokenCalls,0);
    const pending=await (await worker.fetch(request("/auth/poll",{id:start.id,proof},false),env)).json();
    assert.equal(pending.pending,true);
    assert.equal((await worker.fetch(request("/auth/callback?state="+state+"&code=x",null,false),env)).status,403);
    verifiedEmail="tester@example.invalid";
    const next=await (await worker.fetch(request("/auth/start",{device,proof},false),env)).json();
    const nextState=new URL(next.url).searchParams.get("state");
    assert.equal((await worker.fetch(request("/auth/callback?state="+nextState+"&code=x",null,false),env)).status,200);
    assert.equal((await worker.fetch(request("/auth/poll",{id:next.id,proof:"f".repeat(64)},false),env)).status,401);
    const good=await (await worker.fetch(request("/auth/poll",{id:next.id,proof},false),env)).json();
    assert.match(good.token,/^[a-f0-9]{64}$/);
    assert.equal((await worker.fetch(request("/auth/poll",{id:next.id,proof},false),env)).status,401);
    assert.equal((await worker.fetch(request("/auth/callback?state="+state+"&code=x",null,false),env)).status,401);
    assert.equal(tokenCalls,2);
  }finally{globalThis.fetch=old;db.close();}
});

test("strict Gemini mode rejects unconfirmed projects and any non-free configuration",async()=>{
 const env={...fixture,ALTRONICS_PROVIDER_POLICY:"gemini-free",GEMINI_MODEL:FREE_GEMINI_MODEL};
 assert.deepEqual(available(env),{cloudflare:null,openai:null,gemini:null,claude:null});
 const verified={...env,GEMINI_FREE_PROJECT_CONFIRMED:"yes"};
 assert.deepEqual(available(verified),{cloudflare:null,openai:null,gemini:FREE_GEMINI_MODEL,claude:null});
 assert.equal(available({...verified,GEMINI_MODEL:"gemini-3.1-pro-preview"}).gemini,null);
 assert.ok(Object.values(available({...verified,ALTRONICS_PROVIDER_POLICY:"invalid"})).every(x=>x===null));
 const never=()=>{throw new Error("Unexpected outgoing call")};
 await assert.rejects(generate("openai",verified,"gpt-fixture","p","q",never),/disabled/);
 await assert.rejects(generate("gemini",verified,"gemini-3.1-pro-preview","p","q",never),/disabled/);
});
test("Gemini-only worker picks Gemini in-app, rejects fallbacks and does not retry on quota",async()=>{
 const {db,env}=await dbEnv();
 Object.assign(env,{ALTRONICS_PROVIDER_POLICY:"gemini-free",GEMINI_MODEL:FREE_GEMINI_MODEL,GEMINI_FREE_PROJECT_CONFIRMED:"yes"});
 const old=globalThis.fetch,seen=[];
 globalThis.fetch=async(u,o)=>{seen.push([u,o]);return mock(u,o)};
 try{
   const menu=await(await worker.fetch(request("/providers"),env)).json();
   assert.deepEqual(menu.providers,{cloudflare:null,openai:null,gemini:FREE_GEMINI_MODEL,claude:null});
   const success=await worker.fetch(request("/chat",prompt(undefined)),env);
   assert.equal(success.status,200);
   assert.equal((await success.json()).results[0].provider,"gemini");
   assert.match(seen[0][0],/generativelanguage\.googleapis\.com.*gemini-3\.5-flash-lite:generateContent$/);
   assert.equal((await worker.fetch(request("/chat",prompt(["gemini","openai"])),env)).status,409);
   assert.equal(seen.length,1);
   globalThis.fetch=async(u,o)=>{seen.push([u,o]);return new Response(null,{status:429});};
   assert.equal((await worker.fetch(request("/chat",prompt(["gemini"])),env)).status,429);
   assert.equal(seen.length,2);
 }finally{globalThis.fetch=old;db.close();}
});
