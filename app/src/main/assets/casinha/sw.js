// 한 번 받은 화면은 기기에 두고 다시 쓴다. 새 판이 올라오면 이 파일이 바뀌고, 다음에 열 때 새 판이 나온다
// 올리는 몇 초 동안은 옛 파일과 새 파일이 섞여 온다. 짝이 안 맞으면 담지 않고 다음에 다시 받는다
const C='app-6538d6340b',L=['/','/app.5b7e6b5d0e.js','/app.d4abc553c9.css','/icon-192.png','/manifest.webmanifest','/hop.js'],F=["https://cdn.jsdelivr.net/npm/galmuri@2.40.3/dist/Galmuri11.woff2", "https://cdn.jsdelivr.net/npm/galmuri@2.40.3/dist/Galmuri9.woff2", "https://cdn.jsdelivr.net/npm/galmuri@2.40.3/dist/Galmuri14.woff2"];
addEventListener('install',e=>e.waitUntil(Promise.all([caches.open(C).then(async c=>{await c.addAll(L.map(u=>new Request(u,{cache:'no-cache'})));const t=await(await c.match('/')).text();if(![1,2].every(i=>t.includes(L[i])))throw 0}),caches.open('font-1').then(c=>Promise.all(F.map(async u=>{if(!await c.match(u))await c.add(u)}))).catch(()=>{})]).then(()=>skipWaiting())));
addEventListener('activate',e=>e.waitUntil(caches.keys().then(k=>Promise.all(k.filter(n=>n.startsWith('app-')&&n!==C).map(n=>caches.delete(n)))).then(()=>clients.claim())));
addEventListener('fetch',e=>{const r=e.request,u=new URL(r.url);if(r.method!=='GET'||/^\/(g\/|privacy)/.test(u.pathname))return;
 if(u.origin===location.origin){e.respondWith(caches.match(r.mode==='navigate'?'/':r).then(h=>h||fetch(r)))}
 else if(u.host==='cdn.jsdelivr.net')e.respondWith(caches.open('font-1').then(async c=>{const h=await c.match(r);if(h)return h;const q=await fetch(r);if(q.ok)c.put(r,q.clone());return q}))});
// Read the scoped cookie locally. No navigation to the cookie path, even offline.
addEventListener('message',event=>{
 const port=event.ports[0],tag=event.data?.move;
 if(!port||!event.source?.url||new URL(event.source.url).origin!==location.origin||!/^[\w-]{22}$/.test(tag||''))return;
 event.waitUntil((async()=>{
  try{
   const url=new URL('/sw.js/_local-only/'+tag+'/',location.origin);
   const c=await self.cookieStore.get({name:'moveSecret',url:url.href});
   port.postMessage(c?.value||'');
  }catch{port.postMessage('')}
 })());
});
