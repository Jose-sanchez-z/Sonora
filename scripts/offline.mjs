import { readdir, writeFile, readFile } from "node:fs/promises";
import { createHash } from "node:crypto";
const files = (await readdir("dist", { recursive: true, withFileTypes: true }))
  .filter((f) => f.isFile() && f.name !== "sw.js")
  .map((f) => f.parentPath.replace(/^dist/, "") + "/" + f.name);
const hash = createHash("sha256");
for (const file of files) hash.update(await readFile("dist" + file));
const key = "sonora-" + hash.digest("hex").slice(0, 16);
await writeFile(
  "dist/sw.js",
  `
const key=${JSON.stringify(key)}
self.addEventListener('install',event=>event.waitUntil(caches.open(key).then(cache=>cache.addAll(${JSON.stringify(files)})).then(()=>self.skipWaiting())))
self.addEventListener('activate',event=>event.waitUntil(caches.keys().then(keys=>Promise.all(keys.filter(k=>k.startsWith('sonora-')&&k!==key).map(k=>caches.delete(k)))).then(()=>self.clients.claim())))
self.addEventListener('fetch',event=>{
 const url=new URL(event.request.url)
 if(event.request.method==='GET' && url.origin===self.location.origin)
   event.respondWith(caches.open(key).then(async cache=>(await cache.match(event.request.mode==='navigate'?'/index.html':event.request,{ignoreVary:true}))||fetch(event.request)))
})
`,
);
