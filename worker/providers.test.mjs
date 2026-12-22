import test from "node:test";
import assert from "node:assert/strict";
import {DatabaseSync} from "node:sqlite";
import worker from "./worker.mjs";
import {available,generate,ids,CLOUDFLARE_MODEL} from "./providers.mjs";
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
