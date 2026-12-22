export const CLOUDFLARE_MODEL="@cf/google/gemma-4-26b-a4b-it";
export const IDS=Object.freeze(["cloudflare","openai","gemini","claude"]);
const pair=(key,model)=>typeof key==="string"&&!!key.trim()&&typeof model==="string"&&/^[A-Za-z0-9_.:/-]{1,120}$/.test(model);
export function available(env){
  return {
    cloudflare:typeof env.AI?.run==="function"?CLOUDFLARE_MODEL:null,
    openai:pair(env.OPENAI_API_KEY,env.OPENAI_MODEL)?env.OPENAI_MODEL:null,
    gemini:pair(env.GEMINI_API_KEY,env.GEMINI_MODEL)?env.GEMINI_MODEL:null,
    claude:pair(env.ANTHROPIC_API_KEY,env.ANTHROPIC_MODEL)?env.ANTHROPIC_MODEL:null
  };
}
export function ids(input){
  if(input===undefined)return ["cloudflare"];
  if(!Array.isArray(input)||input.length<1||input.length>IDS.length||
     new Set(input).size!==input.length||!input.every(x=>IDS.includes(x)))
    throw new Error("Choose one to four different providers.");
  return input.slice();
}
export async function generate(provider,env,model,system,text,fetcher=fetch){
  const messages=[{role:"system",content:system},{role:"user",content:text}];
  if(provider==="cloudflare"){
    const r=await env.AI.run(model,{messages,max_completion_tokens:512,chat_template_kwargs:{enable_thinking:false}});
    return clean(r?.choices?.[0]?.message?.content??r?.response,r?.usage?.neurons);
  }
  const adapters={
    openai:()=>["https://api.openai.com/v1/chat/completions",{Authorization:"Bearer "+env.OPENAI_API_KEY},{model,messages,max_completion_tokens:512},v=>v.choices?.[0]?.message?.content],
    gemini:()=>["https://generativelanguage.googleapis.com/v1beta/models/"+encodeURIComponent(model.replace(/^models\//,""))+":generateContent",{"x-goog-api-key":env.GEMINI_API_KEY},{systemInstruction:{parts:[{text:system}]},contents:[{role:"user",parts:[{text}]}],generationConfig:{maxOutputTokens:512}},v=>v.candidates?.[0]?.content?.parts?.filter(p=>!p.thought).map(p=>p.text??"").join("")],
    claude:()=>["https://api.anthropic.com/v1/messages",{"x-api-key":env.ANTHROPIC_API_KEY,"anthropic-version":"2023-06-01"},{model,system,messages:[messages[1]],max_tokens:512},v=>v.content?.filter(p=>p.type==="text").map(p=>p.text).join("")]
  };
  if(!Object.hasOwn(adapters,provider))throw new Error("Unsupported provider");
  const [url,auth,body,extract]=adapters[provider]();
  const res=await fetcher(url,{method:"POST",redirect:"error",headers:{"Content-Type":"application/json",...auth},body:JSON.stringify(body),signal:AbortSignal.timeout(22000)});
  if(!res.ok)throw new Error("Provider unavailable");
  return clean(extract(await res.json()));
}
function clean(value,neurons){
  if(typeof value!=="string"||!value.trim())throw new Error("Empty response");
  return {answer:value.trim().slice(0,4000),neurons:Number.isFinite(neurons)?neurons:null};
}
