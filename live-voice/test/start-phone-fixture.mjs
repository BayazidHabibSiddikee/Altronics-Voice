import {readFileSync} from "node:fs";
import {Miniflare,convertV4MiniflareOptions} from "miniflare";
const path=process.argv[2];
if(!path)throw Error("Pass the local-only fixture bundle");
const options=convertV4MiniflareOptions({host:"127.0.0.1",port:8787,workers:[{
  name:"fixture",
  modules:[{type:"ESModule",path:"phone-fixture-worker.js",contents:readFileSync(path,"utf8")}],
  compatibilityDate:"2026-12-22",compatibilityFlags:["nodejs_compat"],
  durableObjects:{LiveCall:{className:"LiveCall",useSQLite:true}}
}],telemetry:{enabled:false}});
const instance=new Miniflare(options);
const stop=async()=>{await instance.dispose();process.exit(0);};
process.on("SIGINT",stop);process.on("SIGTERM",stop);
await instance.ready;
console.log("USB-only fixture ready at 127.0.0.1:8787. No cloud, model, or external audio connection.");
