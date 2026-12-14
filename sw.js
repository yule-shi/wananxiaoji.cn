const base=self.registration.scope;
const prefix='wanan-static:'+base;
const version=prefix+'1.8.3-2';
const assets=['./','./app.js?v=183','./app.css?v=183','./app.webmanifest','./icon.png','./campus.html'].map(x=>new URL(x,base).href);
self.addEventListener('install',event=>event.waitUntil((async()=>{
 const cache=await caches.open(version);
 await Promise.all(assets.map(async url=>{
  const r=await fetch(url,{cache:'reload',credentials:'omit'});
  if(!r.ok||!r.url.startsWith(base))throw Error('asset unavailable');
  // Cloudflare redirects campus.html to /campus. A redirected response
  // cannot satisfy a navigation request with redirect mode "manual".
  if(r.redirected){
   const headers=new Headers(r.headers);
   for(const k of ['content-encoding','content-length','transfer-encoding'])headers.delete(k);
   await cache.put(url,new Response(r.body,{status:r.status,statusText:r.statusText,headers}));
  }else await cache.put(url,r);
 }));
 await self.skipWaiting();
})()));
self.addEventListener('activate',event=>event.waitUntil((async()=>{
 for(const name of await caches.keys())if(name.startsWith(prefix)&&name!==version)await caches.delete(name);
 await self.clients.claim();
})()));
self.addEventListener('fetch',event=>{
 const req=event.request;
 if(req.method!=='GET'||!req.url.startsWith(base))return;
 const path=req.url.slice(base.length);
 let canonical=req.url;
 if(path==='index.html')canonical=base;
 if(path==='campus')canonical=base+'campus.html';
 if(path==='?v=183')canonical=base;
 if(!assets.includes(canonical))return;
 event.respondWith((async()=>{
  const hit=await (await caches.open(version)).match(canonical);
  return hit||fetch(req);
 })());
});
