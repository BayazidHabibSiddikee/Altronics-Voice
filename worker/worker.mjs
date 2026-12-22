import {CLOUDFLARE_MODEL as MODEL,FREE_GEMINI_MODE,FreeQuotaReached,available,context,generate,ids} from "./providers.mjs";
const styles=["Playful curious explorer; simple language","Energetic creative partner","Practical technically curious partner","Warm patient mentor","Measured reflective guide","Gentle storyteller"];
const names=["Pip","Nova","Kai","Maya","Rohan","Sage"];
const now=()=>Math.floor(Date.now()/1000);
const day=()=>new Date().toISOString().slice(0,10);
const token=()=>Array.from(crypto.getRandomValues(new Uint8Array(32)),x=>x.toString(16).padStart(2,"0")).join("");
const hash=async s=>Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256",new TextEncoder().encode(s))),x=>x.toString(16).padStart(2,"0")).join("");
const challenge=async s=>btoa(String.fromCharCode(...new Uint8Array(await crypto.subtle.digest("SHA-256",new TextEncoder().encode(s))))).replace(/\+/g,"-").replace(/\//g,"_").replace(/=+$/,"");
const headers={"Cache-Control":"no-store","X-Content-Type-Options":"nosniff","Referrer-Policy":"no-referrer"};
const json=(obj,status=200)=>Response.json(obj,{status,headers});
const err=(message,status=400)=>json({error:message},status);
const html=(s)=>new Response(s,{headers:{...headers,"Content-Type":"text/html; charset=utf-8","Content-Security-Policy":"default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; form-action 'none'; frame-ancestors 'none'; base-uri 'none'"}});
const isDevice=d=>typeof d==="string"&&/^[a-f0-9-]{36}$/.test(d);
const isToken=x=>typeof x==="string"&&/^[a-f0-9]{64}$/.test(x);
async function body(req){let reader=req.body?.getReader();if(!reader)throw Error("body");let a=[],n=0;while(true){let {done,value}=await reader.read();if(done)break;n+=value.length;if(n>8192){await reader.cancel();throw Error("body");}a.push(value);}let all=new Uint8Array(n),pos=0;for(let v of a){all.set(v,pos);pos+=v.length;}return JSON.parse(new TextDecoder().decode(all));}
const stmt=(env,q,...p)=>env.DB.prepare(q).bind(...p);
const first=(env,q,...p)=>stmt(env,q,...p).first();
const run=(env,q,...p)=>stmt(env,q,...p).run();
const pilotEmails=e=>new Set(String(e.GOOGLE_ALLOWED_EMAILS??"").split(",").map(x=>x.trim().toLowerCase()).filter(x=>/^[^\s@]+@[^\s@]+$/.test(x)));
const googleReady=e=>!!(e.GOOGLE_CLIENT_ID&&e.GOOGLE_CLIENT_SECRET&&e.PUBLIC_ORIGIN&&pilotEmails(e).size);
async function issue(env,user,device){let key=token();await env.DB.batch([stmt(env,"INSERT OR IGNORE INTO devices(id,customer) VALUES(?,?)",device,user),stmt(env,"INSERT INTO sessions(hash,customer,device,expires) SELECT ?,?,?,? WHERE EXISTS (SELECT 1 FROM devices WHERE id=? AND customer=?)",await hash(key),user,device,now()+86400*7,device,user)]);let s=await first(env,"SELECT hash FROM sessions WHERE hash=?",await hash(key));return s?json({token:key,expires_in:604800}):err("Device already registered to another customer",409);}
async function auth(req,env){let k=req.headers.get("Authorization")?.replace(/^Bearer /,"");if(!isToken(k))return null;return first(env,"SELECT s.customer,s.device,c.plan FROM sessions s JOIN customers c ON c.id=s.customer WHERE s.hash=? AND s.expires>? AND c.disabled=0",await hash(k),now());}
const ADMIN_HTML=`<!doctype html><html lang="en"><meta name="viewport" content="width=device-width, initial-scale=1"><title>Altronics administration</title><style>body{font:16px system-ui;background:#101a21;color:#eff7f9;max-width:760px;margin:36px auto;padding:20px}h1{font-size:30px}section{background:#20323e;padding:20px;margin:16px 0;border-radius:12px}input,button{padding:12px;margin:5px;border-radius:8px;border:0;font:inherit}input{max-width:90%}button{background:#65efd0;color:#101a21;cursor:pointer}pre{white-space:pre-wrap;overflow-wrap:anywhere}small{color:#b2c4ce}</style><h1>Altronics Cloud</h1><small>Private pilot · Payments disabled</small><section><label>Administrator credential <input id="key" type="password" autocomplete="off"></label><button id="load">Load dashboard</button><pre id="stats"></pre></section><section><label>Global daily request cap <input id="cap" type="number" min="0" max="50" value="50"></label><button id="save">Apply limit</button><button id="pause">Pause AI</button><button id="resume">Resume AI</button></section><section><button id="invite">Create one-time tester code</button><pre id="code"></pre><small>Codes expire after 24 hours. Share privately.</small></section><script>const el=id=>document.getElementById(id);async function call(path,body){let r=await fetch('/admin/'+path,{method:body?'POST':'GET',headers:{Authorization:'Bearer '+el('key').value,'Content-Type':'application/json'},body:body?JSON.stringify(body):undefined});let j=await r.json();if(!r.ok)throw Error(j.error||'Request failed');return j}async function act(fn){try{await fn()}catch(e){el('stats').textContent=e.message}}async function refresh(){let j=await call('stats');el('stats').textContent=JSON.stringify(j,null,2);el('cap').value=j.settings.daily_cap}el('load').onclick=()=>act(refresh);el('save').onclick=()=>act(async()=>{await call('settings',{daily_cap:Number(el('cap').value)});await refresh()});el('pause').onclick=()=>act(async()=>{await call('settings',{paused:1});await refresh()});el('resume').onclick=()=>act(async()=>{await call('settings',{paused:0});await refresh()});el('invite').onclick=()=>act(async()=>{el('code').textContent=(await call('invite',{})).code});</script></html>`;
export default {async fetch(req,e){try{
 const u=new URL(req.url), p=u.pathname,m=req.method;
 const mode=e.ALTRONICS_PROVIDER_POLICY??"standard";
 const models=available(e);
 const defaultProvider=mode===FREE_GEMINI_MODE?"gemini":"cloudflare";
 const defaultModel=models[defaultProvider];
 if(m==="GET"&&p==="/health")return json({service:"Altronics Voice",version:"0.4.2",model:defaultModel,provider_policy:mode,google:googleReady(e),payments:false});
 if(m==="GET"&&p==="/admin")return html(ADMIN_HTML);
 if(p.startsWith("/admin/")){
  let k=req.headers.get("Authorization")?.replace(/^Bearer /,"");if(!isToken(k)||await hash(k)!==e.ADMIN_HASH)return err("Unauthorized",401);
  if(m==="GET"&&p==="/admin/stats")return json({customers:(await first(e,"SELECT count(*) n FROM customers")).n,devices:(await first(e,"SELECT count(*) n FROM devices")).n,today:await first(e,"SELECT count(*) requests,coalesce(sum(neurons),0) reported_neurons FROM usage WHERE day=?",day()),settings:await first(e,"SELECT paused,daily_cap FROM settings WHERE id=1"),google:googleReady(e),payments:false});
  if(m==="POST"&&p==="/admin/settings"){let b=await body(req);if(b.daily_cap!==undefined&&(!Number.isInteger(b.daily_cap)||b.daily_cap<0||b.daily_cap>50))return err("Limit must be 0–50");if(b.paused!==undefined&&![0,1].includes(b.paused))return err("Invalid pause setting");await run(e,"UPDATE settings SET daily_cap=coalesce(?,daily_cap),paused=coalesce(?,paused) WHERE id=1",b.daily_cap??null,b.paused??null);return json({ok:true});}
  if(m==="POST"&&p==="/admin/invite"){let k=token();await run(e,"INSERT INTO invites(hash,expires) VALUES(?,?)",await hash(k),now()+86400);return json({code:k});}
  return err("Not found",404);
 }
 if(m==="POST"&&p==="/auth/activate"){let b=await body(req);if(!isToken(b.code)||!isDevice(b.device))return err("Invalid activation code or device");let used=await first(e,"UPDATE invites SET used=1 WHERE hash=? AND used=0 AND expires>? RETURNING hash",await hash(b.code),now());if(!used)return err("Code expired or already used",401);let id="pilot:"+crypto.randomUUID();await run(e,"INSERT INTO customers(id) VALUES(?)",id);return issue(e,id,b.device);}
 if(m==="POST"&&p==="/auth/start"){if(!googleReady(e))return err("Google sign-in is awaiting configuration. Use a tester activation code.",503);let b=await body(req);if(!isDevice(b.device)||!isToken(b.proof))return err("Invalid device");let id=token(),state=token(),verifier=token();await run(e,"DELETE FROM oauth_flows WHERE expires<?",now());await run(e,"INSERT INTO oauth_flows(id,proof,device,state,verifier,expires) VALUES(?,?,?,?,?,?)",id,await hash(b.proof),b.device,state,verifier,now()+600);let q=new URLSearchParams({client_id:e.GOOGLE_CLIENT_ID,redirect_uri:e.PUBLIC_ORIGIN+"/auth/callback",response_type:"code",scope:"openid email profile",state,code_challenge:await challenge(verifier),code_challenge_method:"S256",prompt:"select_account"});return json({id,url:"https://accounts.google.com/o/oauth2/v2/auth?"+q});}
 if(m==="GET"&&p==="/auth/callback"){if(!googleReady(e))return err("Unavailable",503);let state=u.searchParams.get("state"),code=u.searchParams.get("code");if(!isToken(state)||!code||code.length>4096)return err("Invalid authorization");let f=await first(e,"UPDATE oauth_flows SET state=NULL WHERE state=? AND expires>? AND used=0 RETURNING id,verifier",state,now());if(!f)return err("Expired authorization",401);let t=await fetch("https://oauth2.googleapis.com/token",{method:"POST",headers:{"Content-Type":"application/x-www-form-urlencoded"},body:new URLSearchParams({code,client_id:e.GOOGLE_CLIENT_ID,client_secret:e.GOOGLE_CLIENT_SECRET,redirect_uri:e.PUBLIC_ORIGIN+"/auth/callback",grant_type:"authorization_code",code_verifier:f.verifier})});if(!t.ok)return err("Google authorization failed",401);let tj=await t.json();if(!tj.access_token)return err("Google authorization failed",401);let r=await fetch("https://openidconnect.googleapis.com/v1/userinfo",{headers:{Authorization:"Bearer "+tj.access_token}});if(!r.ok)return err("Google identity failed",401);let g=await r.json();if(typeof g.sub!=="string"||g.email_verified!==true||typeof g.email!=="string")return err("Verified Google identity required",401);if(!pilotEmails(e).has(g.email.trim().toLowerCase()))return err("This Google account is not on the pilot allowlist",403);let id="google:"+g.sub;await e.DB.batch([stmt(e,"INSERT INTO customers(id,email) VALUES(?,?) ON CONFLICT(id) DO UPDATE SET email=excluded.email",id,g.email),stmt(e,"UPDATE oauth_flows SET customer=?,verifier=NULL WHERE id=?",id,f.id)]);return html("<h1>Google sign-in complete</h1><p>Return to Altronics Voice.</p>");}
 if(m==="POST"&&p==="/auth/poll"){let b=await body(req);if(!isToken(b.id)||!isToken(b.proof))return err("Invalid flow");let proof=await hash(b.proof);let f=await first(e,"SELECT customer FROM oauth_flows WHERE id=? AND proof=? AND expires>? AND used=0",b.id,proof,now());if(!f)return err("Sign-in expired",401);if(!f.customer)return json({pending:true});let done=await first(e,"UPDATE oauth_flows SET used=1 WHERE id=? AND proof=? AND used=0 AND expires>? AND customer IS NOT NULL RETURNING customer,device",b.id,proof,now());if(!done)return err("Sign-in expired",401);return issue(e,done.customer,done.device);}
 let s=await auth(req,e);if(!s)return err("Sign in first",401);
 if(m==="POST"&&p==="/auth/logout"){await run(e,"DELETE FROM sessions WHERE hash=?",await hash(req.headers.get("Authorization").slice(7)));return json({ok:true});}
 if(m==="GET"&&p==="/providers")return json({providers:available(e)});
 if(m==="GET"&&p==="/me"){let n=await first(e,"SELECT count(*) n FROM usage WHERE customer=? AND day=?",s.customer,day());return json({plan:"free",used:n.n,limit:10,model:defaultModel,payments:false});}
 if(m==="POST"&&p==="/chat"){
  let b;try{b=await body(req);}catch{return err("Invalid request body");}
  if(!b||!Number.isInteger(b.persona)||b.persona<0||b.persona>5||!["en","bn"].includes(b.language)||typeof b.text!=="string"||!b.text.trim()||new TextEncoder().encode(b.text).length>2048)return err("Question too long or invalid persona");
  let selected,history;
  try{selected=ids(b.providers===undefined?[defaultProvider]:b.providers);}catch{return err("Choose one to four different providers");}
  try{history=context(b.history,selected);}catch{return err("Invalid conversation context");}
  if(selected.some(p=>!models[p]))return err("A selected provider is not configured. Refresh the provider list.",409);
  const requestIds=selected.map(()=>crypto.randomUUID()),d=day();
  // SQLite serializes this statement: reserve one unit per provider or reserve nothing.
  const reserved=await stmt(e,"INSERT INTO usage(id,day,customer) SELECT value,?,? FROM json_each(?) WHERE EXISTS(SELECT 1 FROM customers WHERE id=? AND disabled=0) AND (SELECT paused FROM settings WHERE id=1)=0 AND (SELECT count(*) FROM usage WHERE day=?)+?<=(SELECT daily_cap FROM settings WHERE id=1) AND (SELECT count(*) FROM usage WHERE day=? AND customer=?)+?<=10 RETURNING id",d,s.customer,JSON.stringify(requestIds),s.customer,d,selected.length,d,s.customer,selected.length).all();
  if(reserved.results?.length!==selected.length)return err("Daily limit reached or AI paused. Try tomorrow or contact Altronics.",429);
  const system="You are "+names[b.persona]+", a fictional AI companion. "+styles[b.persona]+". Reply in "+(b.language==="bn"?"Bangla":"English")+" in one or two short spoken sentences. Be safe; never claim real robot actions.";
  const results=await Promise.all(selected.map(async (provider,i)=>{
   let result;
   try{result=await generate(provider,e,models[provider],system,b.text,fetch,history[provider]??[]);}
   catch(error) {
    await run(e,"UPDATE usage SET outcome='failed' WHERE id=?",requestIds[i]);
    if(error instanceof FreeQuotaReached)return {provider,error:"Free Gemini quota reached. No fallback was used.",quota:true};
    return {provider,error:"Provider temporarily unavailable"};
   }
   await run(e,"UPDATE usage SET outcome='ok',neurons=? WHERE id=?",result.neurons,requestIds[i]);
   return {provider,answer:result.answer,model:models[provider]};
  }));
  const firstAnswer=results.find(row=>row.answer);
  if(!firstAnswer&&mode===FREE_GEMINI_MODE&&results.some(r=>r.quota))
    return json({error:"Free Gemini quota reached. No fallback was used.",results},429);
  if(!firstAnswer)return json({error:"AI temporarily unavailable. No automatic retry.",results},502);
  return json({answer:firstAnswer.answer,model:firstAnswer.model,results});
 }
 return err("Not found",404);
 }catch{return err("Request could not be processed",500);}}};
