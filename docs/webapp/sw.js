const CACHE='zhaoxi-web-v2.27.0';
const ASSETS=['./','./index.html','./install.html','./style.css','./desktop.css','./web_games.js','./web_cloud_extras.js','./assets/icon-180.png','./lexicon.js','./parser.js','./news_seed.js','./town_agents.js','./town.js','./world.js','./town_map.js','./online_town.js','./assets/cloud-sdk.global.js','./rank.js','./app.js','./manifest.webmanifest','./version.json','./assets/vocab_seed.json','./assets/matrix.html','./assets/icon.svg','./assets/icon-192.png','./assets/icon-512.png'];
self.addEventListener('install',e=>{self.skipWaiting();e.waitUntil(caches.open(CACHE).then(c=>c.addAll(ASSETS)).catch(()=>{}))});
self.addEventListener('activate',e=>{e.waitUntil(caches.keys().then(ks=>Promise.all(ks.filter(k=>k!==CACHE).map(k=>caches.delete(k)))).then(()=>self.clients.claim()))});
self.addEventListener('message',e=>{if(e.data&&e.data.type==='SKIP_WAITING'){self.skipWaiting();}});
// 网络优先：在线时永远拿到最新版本（同步更新），断网时回退到缓存
self.addEventListener('fetch',e=>{const u=new URL(e.request.url);if(e.request.method!=='GET'||u.origin!==location.origin)return;
  if(u.pathname.endsWith('/sw.js')||u.pathname.endsWith('version.json'))return;
  e.respondWith(fetch(e.request).then(res=>{const cp=res.clone();caches.open(CACHE).then(c=>c.put(e.request,cp)).catch(()=>{});return res}).catch(()=>caches.match(e.request).then(r=>r||caches.match('./index.html'))))});
