/* 朝夕 Zhaoxi · 跨端版 v2.1.1（Web / PWA）
   - 同一份代码运行在 iPhone / Android 浏览器、Windows / macOS / Linux 桌面浏览器；
   - 语言：中文 / English 全界面切换；
   - 核心功能：智能拆解、日历与记账、习惯、像素小镇（8 位生成式居民：日程 / 记忆流 / 检索 / 反思 / 对话）、
     英语背诵、局域网「一起专注」（与 Android 版 / Node 主机跨端互通）、应用内检查更新。 */
(function(){
'use strict';
const P=window.ZhaoxiParser, TD=window.ZhaoxiTownData, Town=window.ZhaoxiTown, TD_AG=window.ZhaoxiTownAgentsData;
const $=s=>document.querySelector(s);
const esc=s=>String(s==null?'':s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const pad=n=>String(n).padStart(2,'0');
const iso=d=>`${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())}`;
const parseIso=s=>{const [y,m,d]=String(s).split('-').map(Number);return new Date(y,m-1,d);};
const addDays=(d,n)=>{const x=new Date(d.getFullYear(),d.getMonth(),d.getDate());x.setDate(x.getDate()+n);return x;};
const todayIso=()=>iso(new Date());
const clamp=(v,a,b)=>Math.max(a,Math.min(b,v));
const rnd=a=>a[Math.floor(Math.random()*a.length)];
const KEY='zhaoxi_web_v1';
const APP_VERSION='2.26.1';
// 朝夕 MCP 服务（小爱同学等 AI Agent 用；App/网页版通过同一份状态做双向同步）
const MCP_URL='https://zhaoxi-mcp.app.workbuddy.host/mcp';

const DEFAULT=()=>({
  v:1, lang:'zh', name:'',
  profile:{stage:'',age:'',gender:'',major:'',interests:[]},
  tasks:[], checkins:[], habits:[], ledger:[],
  focus:{coins:0,earned:0,owned:[],quests:[],dayMinutes:{},sessions:0,minutes:0,exp:0,badDays:0},
  active:null, onboardDone:false, seenTutorial:false, words:{known:[],wrong:[],history:[]},
  city:{name:'北京',en:'Beijing',country:'中国',countryCode:'CN',admin1:'北京',timezone:'Asia/Shanghai',lat:39.9,lon:116.4}, notif:false, seenDue:{}, theme:'system',
  health:{steps:0,sleepH:0,hr:0,weight:0,watch:'',water:0,waterDate:'',remindWater:false,waterEvery:60,lastWaterAt:0,lastSync:''},
  deviceId:'', courses:[],
  pet:{form:'bun',name:'小朝',exp:0,lastFeed:'',meals:0,lastPetDate:''},
  petLocked:false, petChosen:false,
  life:{bond:0,dates:0,calls:0,cooks:0}, diary:[],
  townSkin:'meadow',
  hideIosInstall:false,
  gateSkipped:false, deleted:{},
  sync:{url:MCP_URL,token:'',auto:false,lastAt:0},
  sfx:true,
  reading:{date:'',news:0,words:0,reviews:0},
  introDone:false, mcpInterested:false,
  ai:{base:'https://api.openai.com/v1',key:'',model:'gpt-4o-mini'}
});
let S=DEFAULT();
let _prevCoins=0; // 累计工分记账：每次 save() 把工分净增量累加到 S.focus.earned
let UI={chat:null,updating:false,townOpen:false,fish:null,tab:'today',calSub:'calendar',mePage:'main',month:new Date(),selDate:todayIso(),daySel:todayIso(),captureText:'',captureResults:null,manualOpen:false,manualTab:0,roomOpen:false,room:null,roomMode:'',roomAddr:'',mascotOpen:false,tutStep:0,wordMode:'cards',wordUnit:1,wordDeck:[],wordIdx:0,wordReveal:false,dictInput:'',weather:null,weatherLoading:false,lastDue:0,toolsOpen:false,waterCoolUntil:0,waterTimer:null,work:null,ring:null,diaryPreview:false,introStep:0,tourStep:0,news:null};
let gateStage=0; // 0 onboarding,1 profile,2 app
let town=null; let landTown=null;
let focusTick=null, roomTimer=null, weatherTimer=null, townHudTimer=null;
let dirtyIds=new Set(), dirtyDel=new Set(), _lastSig='', _autoPullTimer=null;

function load(){try{const raw=localStorage.getItem(KEY); if(raw){const o=JSON.parse(raw); S=Object.assign(DEFAULT(),o); S.focus=Object.assign(DEFAULT().focus,o.focus||{}); S.profile=Object.assign(DEFAULT().profile,o.profile||{}); S.words=Object.assign(DEFAULT().words,o.words||{}); S.city=Object.assign(DEFAULT().city,o.city||{}); S.pet=Object.assign(DEFAULT().pet,o.pet||{}); S.life=Object.assign(DEFAULT().life,o.life||{}); S.courses=Array.isArray(o.courses)?o.courses:[]; S.city=Object.assign(DEFAULT().city,o.city||{}); S.health=Object.assign(DEFAULT().health,o.health||{});}}catch(e){}
  if(typeof S.petChosen!=='boolean') S.petChosen=false; // 只有用户亲自选过一次才算认定
  S.petLocked=!!S.petChosen;
  S.townSkin='meadow'; // v2.3：小镇配色固定为青草镇，不再换肤
  if(!Array.isArray(S.profile.interests)) S.profile.interests=[];
  S.health=Object.assign(DEFAULT().health,S.health||{});
  if(S.health.waterDate!==todayIso()){ S.health.water=0; S.health.waterDate=todayIso(); }
  if(!S.deviceId){ S.deviceId='zx-'+Date.now().toString(36)+'-'+Math.random().toString(36).slice(2,8); try{localStorage.setItem(KEY,JSON.stringify(S));}catch(e){} }
  if(typeof S.focus.earned!=='number'||S.focus.earned<S.focus.coins) S.focus.earned=S.focus.coins||0;
  _prevCoins=S.focus.coins||0;
}
function shortDeviceId(){ return String(S.deviceId||'').toUpperCase(); }
/* ---------- v2.1.1：设备识别（iOS / Android / Windows / macOS / Linux / PC 客户端） ---------- */
function detectDevice(){
  const ua=navigator.userAgent||''; let q={}; try{ q=new URLSearchParams(location.search); }catch(e){}
  const pcClient=q.get('client')==='pc';
  const iPadOS=/Macintosh/.test(ua)&&(navigator.maxTouchPoints||0)>1;
  const ios=/iPhone|iPad|iPod/.test(ua)||iPadOS;
  const android=/Android/i.test(ua);
  const win=/Windows/i.test(ua); const mac=/Macintosh|Mac OS X/i.test(ua)&&!iPadOS; const linux=/Linux/i.test(ua)&&!android;
  const os=pcClient?'pc':ios?'ios':android?'android':win?'windows':mac?'macos':linux?'linux':'other';
  const standalone=(window.navigator.standalone===true)||!!(window.matchMedia&&window.matchMedia('(display-mode: standalone)').matches);
  const isSafari=ios&&/Safari/i.test(ua)&&!/CriOS|FxiOS|EdgiOS|OPiOS|MicroMessenger|QQ\//i.test(ua);
  const wechat=/MicroMessenger/i.test(ua);
  const model=ios?(/iPad/.test(ua)||iPadOS?'iPad':'iPhone'):android?'Android':win?'Windows':mac?'Mac':linux?'Linux':'Device';
  const label=pcClient?'Windows 桌面版':ios?(model+(standalone?' · 已安装到主屏幕':' · '+(wechat?'微信内置浏览器':isSafari?'Safari':'浏览器'))):android?('Android · '+(standalone?'已安装 PWA':'浏览器')):(win?'Windows · 浏览器':mac?'macOS · 浏览器':linux?'Linux · 浏览器':'其他设备');
  return {os,ios,android,win,mac,linux,pcClient,standalone,isSafari,wechat,label};
}
let DEV=null;
function initDevice(){ DEV=detectDevice(); S.device={os:DEV.os,label:DEV.label,standalone:DEV.standalone,lastSeen:Date.now(),ua:String(navigator.userAgent||'').slice(0,140)}; save(); return DEV; }
function initDeviceIfNeeded(){ if(!DEV) DEV=initDevice(); return DEV; }
function iosInstallBanner(){
  if(!DEV||!DEV.ios||DEV.standalone||S.hideIosInstall||gateStage<2) return '';
  const inWeChat=DEV.wechat;
  return `<div class="ios-banner"><div class="ib-ico">📲</div><div class="ib-txt"><b>${t('把朝夕装到 iPhone 主屏幕，像 App 一样全屏用','Add Zhaoxi to your iPhone Home Screen — full-screen like an app')}</b><small>${inWeChat?t('微信里不能直接安装：点右上角「…」→ 在 Safari 中打开，再点分享 → 添加到主屏幕','WeChat cannot install: tap “…” → Open in Safari, then Share → Add to Home Screen'):t('Safari 底部「分享」→「添加到主屏幕」；之后图标直达、离线可用、打开即自动检查更新','Safari Share → Add to Home Screen; then launch from the icon, offline-ready, auto-updates on open')}</small></div><button class="btn sm" data-act="installPwa">${t('怎么装','How')}</button><button class="ib-x" data-act="dismissIosInstall" aria-label="dismiss">✕</button></div>`;
}
function iosInstallModal(){
  const inWeChat=DEV&&DEV.wechat;
  openModal(`<h3>${t('安装到 iPhone / iPad 主屏幕','Install on iPhone / iPad')}</h3><div class="msub">${t('不需要 Apple 证书、不需要 App Store：Safari 自带「添加到主屏幕」，装完就是桌面图标 + 全屏 + 离线 + 自动更新，数据留在本机。','No Apple certificate or App Store needed — Safari’s “Add to Home Screen” gives a home-screen icon, full screen, offline use and auto-updates; data stays on this device.')}</div>
    ${inWeChat?`<div class="ios-step warn"><b>${t('你现在在微信里','You are inside WeChat')}</b><span>${t('点右上角「…」→「在 Safari 中打开」，再按下面步骤安装。','Tap “…” at top-right → “Open in Safari”, then follow the steps below.')}</span></div>`:''}
    <div class="ios-step"><i>1</i><div><b>${t('用 Safari 打开本页','Open this page in Safari')}</b><span>${t('iPhone / iPad 只支持 Safari 添加到主屏幕（Chrome / 微信内置浏览器不行）。','Only Safari can add to the Home Screen on iOS.')}</span></div></div>
    <div class="ios-step"><i>2</i><div><b>${t('点底部中间的「分享」按钮 ⬆️','Tap the Share button ⬆️')}</b><span>${t('就是一个方框加向上箭头的图标；iPad 在右上角。','A square with an upward arrow; on iPad it sits top-right.')}</span></div></div>
    <div class="ios-step"><i>3</i><div><b>${t('下滑，点「添加到主屏幕」→「添加」','Scroll down, tap “Add to Home Screen” → “Add”')}</b><span>${t('桌面会出现「朝夕」图标，从图标打开是独立全屏窗口，不再有浏览器地址栏。','A “朝夕” icon appears; opening it runs full-screen with no browser bar.')}</span></div></div>
    <div class="ios-step ok"><i>✓</i><div><b>${t('完成：设备已识别为 '+((DEV&&DEV.label)||'iPhone'),'Done: detected as '+((DEV&&DEV.label)||'iPhone'))}</b><span>${t('之后每次打开都会自动检查新版本，有新版本时顶部会出现「立即更新」。','Every launch checks for a new version; an “Update now” bar appears when one is out.')}</span></div></div>
    <div class="info-line">${t('本机标识：','Device ID: ')}<b class="num">${esc(shortDeviceId())}</b> · ${t('数据存在此设备浏览器，换机用「导出备份 / 导入」。','Data is stored on this device; use Export / Import to move.')}</div>
    <div class="foot"><button class="btn soft" data-act="closeModal">${t('知道了','Got it')}</button><button class="btn" data-act="dismissIosInstall">${t('不再提示','Don’t show again')}</button></div>`);
}
/* ---------- v2.1.1：同步更新（version.json 轮询 + Service Worker 热更新） ---------- */
let updateInfo=null;
async function pollVersion(silent){
  try{
    const r=await fetch('version.json?t='+Date.now(),{cache:'no-store'}); if(!r.ok) return;
    const j=await r.json();
    if(j&&j.version&&cmpVer(j.version,APP_VERSION)>0){
      updateInfo=j; showUpdateBar(j.version, j.notes||'');
      if(!silent) toast(t('发现新版本 v'+j.version,'New version v'+j.version));
    } else if(DEV&&DEV.pcClient){ pollPcRelease(); }
  }catch(e){}
}
async function pollPcRelease(){
  try{
    const r=await fetch(RELEASES_LATEST,{headers:{'Accept':'application/vnd.github+json'},cache:'no-store'}); if(!r.ok) return;
    const rel=await r.json(); const ver=String(rel.tag_name||'').replace(/^v/i,'');
    if(cmpVer(ver,APP_VERSION)>0){ const exe=(rel.assets||[]).find(a=>/\.exe$/i.test(a.name)); if(exe) showUpdateBar(ver,'',exe.browser_download_url); }
  }catch(e){}
}
function showUpdateBar(ver,notes,url){
  if(document.getElementById('updateBar')) return;
  const link=url||''; const el=document.createElement('div'); el.id='updateBar'; el.className='update-bar';
  el.innerHTML=`<span class="ub-txt">🎉 ${t('发现新版本 v'+ver,'New version v'+ver)}</span>${link?`<a class="ub-btn" href="${esc(link)}" target="_blank" rel="noopener">${t('下载新版 PC 安装包','Download new PC build')}</a><button class="ub-x" data-act="dismissUpdate" aria-label="dismiss">✕</button>`:`<button class="ub-btn" data-act="applyUpdate">${t('立即更新','Update now')}</button><button class="ub-x" data-act="dismissUpdate" aria-label="dismiss">✕</button>`}`;
  document.body.appendChild(el);
}
async function applyUpdate(){
  try{ const reg=await navigator.serviceWorker.getRegistration(); if(reg) await reg.update(); }catch(e){}
  try{ const ks=await caches.keys(); await Promise.all(ks.map(k=>caches.delete(k))); }catch(e){}
  try{ if(navigator.serviceWorker&&navigator.serviceWorker.controller) navigator.serviceWorker.controller.postMessage({type:'SKIP_WAITING'}); }catch(e){}
  const u=new URL(location.href); u.searchParams.set('v',String(Date.now())); location.replace(u.toString());
}
function save(){
  const _c=S.focus.coins||0;
  if(typeof S.focus.earned!=='number') S.focus.earned=_prevCoins;
  if(_c>_prevCoins) S.focus.earned+=_c-_prevCoins; // 累计获得工分（花掉不扣，供排行榜用）
  _prevCoins=_c;
  try{localStorage.setItem(KEY,JSON.stringify(S));}catch(e){}
  if(typeof schedulePushSync==='function') schedulePushSync();
  if(window.ZhaoxiRank){ try{ window.ZhaoxiRank.onSave(S); }catch(e){} }
}

/* ============================== 跨端世界状态（小镇皮肤 / 小朝 / 互动记录） ==============================
   与 Android WorldSync 同一合并规则：town 后写覆盖、pet 数值取 max、record 逐键取 max，可幂等重复合并。
   本地落 localStorage(zhaoxi_world_v1)；联机时 POST 给房主 /api/world，由房主合并后回传。 */
let WORLD=null, worldTimer=null;
function worldStore(){
  if(WORLD) return WORLD;
  const W=window["Zhaoxi"+"World"]; if(!W) return null;
  let ls=null; try{ ls=window.localStorage; }catch(e){}
  WORLD=new W.Store({storage:ls, deviceId:S.deviceId||'web'});
  return WORLD;
}
function applyWorldToState(){
  const st=worldStore(); if(!st) return;
  const w=st.snapshot();
  S.townSkin='meadow';
  S.pet=S.pet||{};
  S.pet.form=w.pet.form||S.pet.form||'bun';
  S.pet.name=w.pet.name||S.pet.name||'小朝';
  S.pet.exp=Math.max(S.pet.exp||0,w.pet.exp||0);
  S.pet.meals=Math.max(S.pet.meals||0,w.pet.meals||0);
  if(w.pet.lastFeed) S.pet.lastFeed=w.pet.lastFeed;
  if(w.pet.lastPetDate) S.pet.lastPetDate=w.pet.lastPetDate;
  save();
  if(town) town.setSkin('meadow');
}
function worldTown(patch){
  const st=worldStore(); if(!st) return;
  st.setTown(Object.assign({},patch||{},{skin:'meadow'}));
  S.townSkin='meadow'; save();
  if(town) town.setSkin('meadow');
  pushWorld();
}
function worldPet(patch){
  const st=worldStore(); if(!st) return;
  st.setPet(patch||{});
  const w=st.snapshot();
  S.pet.form=w.pet.form; S.pet.name=w.pet.name; S.pet.exp=w.pet.exp;
  S.pet.meals=w.pet.meals; S.pet.lastFeed=w.pet.lastFeed; S.pet.lastPetDate=w.pet.lastPetDate;
  save();
  pushWorld();
}
function worldNote(kind,payload){
  const st=worldStore(); if(!st) return;
  st.note(kind,payload||{});
  pushWorld();
}
function applyRemoteWorld(snapshot){
  const st=worldStore(); if(!st||!snapshot) return;
  const ch=st.applyRemote(snapshot);
  if(ch&&ch.any){ applyWorldToState(); render(); renderMascot(); }
}
function pushWorld(){
  if(!UI.roomMode) return;
  const st=worldStore(); if(!st) return;
  const base=roomBase(); if(!base) return;
  try{
    fetch(base+'/api/world',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(st.snapshot()),cache:'no-store'})
      .then(r=>r.ok?r.json():null).then(j=>{ if(j&&j.world) applyRemoteWorld(j.world); })
      .catch(()=>{});
  }catch(e){}
}
function pullWorld(){
  if(!UI.roomMode) return;
  const st=worldStore(); if(!st) return;
  const base=roomBase(); if(!base) return;
  try{
    fetch(base+'/api/world',{cache:'no-store'}).then(r=>r.ok?r.json():null)
      .then(j=>{ if(j&&j.world) applyRemoteWorld(j.world); }).catch(()=>{});
  }catch(e){}
}
// 把异步派生的副作用（宠物成长、小镇天气等）放在数据层旁边，避免漏调
function t(zh,en){return S.lang==='en'?en:zh;}
function applyTheme(){
  const mode=S.theme||'system';
  let dark=mode==='dark';
  if(mode==='system'){ try{ dark=window.matchMedia('(prefers-color-scheme: dark)').matches; }catch(e){ dark=false; } }
  document.documentElement.dataset.theme=dark?'dark':'light';
  const mt=document.querySelector('meta[name="theme-color"]'); if(mt) mt.setAttribute('content', dark?'#0F1613':'#F7F4EC');
}
try{ window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change',()=>{ if((S.theme||'system')==='system') applyTheme(); }); }catch(e){}
const WEEK_ZH=['日','一','二','三','四','五','六'], WEEK_EN=['Sun','Mon','Tue','Wed','Thu','Fri','Sat'];
function weekShort(d){return S.lang==='en'?WEEK_EN[d.getDay()]:'周'+WEEK_ZH[d.getDay()];}
function dateLong(s){const d=parseIso(s); if(S.lang==='en'){const M=['Jan','Feb','Mar','Apr','May','Jun','Jul','Aug','Sep','Oct','Nov','Dec'];return `${M[d.getMonth()]} ${d.getDate()}, ${d.getFullYear()} · ${weekShort(d)}`;} return `${d.getFullYear()}年${d.getMonth()+1}月${d.getDate()}日 · ${weekShort(d)}`;}
function dateShort(s){const d=parseIso(s); return S.lang==='en'?`${d.getMonth()+1}/${d.getDate()}`:`${d.getMonth()+1}月${d.getDate()}日`;}
const TYPE_META={
  homework:{zh:'作业',en:'Homework',icon:'📘',color:'#6C63FF',soft:'#EFEDFF'},
  exam:{zh:'考试',en:'Exam',icon:'📝',color:'#D97706',soft:'#FFF1D6'},
  meeting:{zh:'会议',en:'Meeting',icon:'🗣️',color:'#FF6B4A',soft:'#FFE7DF'},
  trip:{zh:'旅游',en:'Trip',icon:'🧳',color:'#0E8F7A',soft:'#DFF3EF'},
  meal:{zh:'聚餐',en:'Meal',icon:'🍜',color:'#C2552B',soft:'#FFEADF'},
  movie:{zh:'电影',en:'Movie',icon:'🎬',color:'#8A4FBF',soft:'#F1E7FB'},
  fitness:{zh:'健身',en:'Fitness',icon:'🏃',color:'#1E8A4C',soft:'#E1F6E8'},
  shopping:{zh:'购物',en:'Shopping',icon:'🛍️',color:'#C97A12',soft:'#FFF2D9'},
  medical:{zh:'看病',en:'Medical',icon:'🏥',color:'#C63A5A',soft:'#FFE6EC'},
  anniversary:{zh:'纪念日',en:'Anniversary',icon:'🎂',color:'#C04A9E',soft:'#FBE4F4'},
  move:{zh:'搬家维修',en:'Moving & repair',icon:'🧰',color:'#5C6B7A',soft:'#E8EDF2'},
  cook:{zh:'做饭烘焙',en:'Cooking',icon:'🍳',color:'#B8731E',soft:'#FDF0DC'},
  pet:{zh:'宠物',en:'Pet',icon:'🐾',color:'#3B7A57',soft:'#E2F3E9'},
  date:{zh:'约会社交',en:'Social',icon:'💞',color:'#D24B72',soft:'#FFE4EC'},
  commute:{zh:'通勤接送',en:'Commute',icon:'🚌',color:'#3468B8',soft:'#E4EEFC'},
  task:{zh:'任务',en:'Task',icon:'✅',color:'#0E9B82',soft:'#E3F4EF'}
};
const TYPE_ORDER=['exam','homework','meeting','trip','meal','movie','fitness','shopping','medical','anniversary','move','cook','pet','date','commute','task'];
const typeLabel=ty=>t(TYPE_META[ty].zh,TYPE_META[ty].en);
const STAGES=[['大一','Year 1'],['大二','Year 2'],['大三','Year 3'],['大四','Year 4'],['研究生','Postgraduate'],['其他','Other']];
function stageLabel(z){const s=STAGES.find(x=>x[0]===z); return s?t(s[0],s[1]):z;}
function noteEndOf(note){const m=/时段\s*(\d{1,2}:\d{2})\s*[–—\-~～]\s*(\d{1,2}:\d{2})/.exec(String(note||''));return m?m[2]:null;}
function isProcessItem(x){
  if(!x)return false;
  if(x.itemKind==='process')return true;
  if(x.itemKind==='task')return false;
  if(x.isDeadline||!x.time)return false;
  return x.type==='meeting'||x.type==='exam'||!!x.endTime||!!noteEndOf(x.note);
}
function procEndMs(x){
  if(!x.time)return null;
  const ds=x.date||todayIso(), base=new Date(`${ds}T${x.time}:00`).getTime();
  if(isNaN(base))return null;
  const e=String(x.endTime||noteEndOf(x.note)||'').trim();
  if(e){ const p=e.split(':').map(Number); let en=new Date(`${ds}T${pad(p[0]||0)}:${pad(p[1]||0)}:00`).getTime(); if(en<=base)en+=86400000; return en; }
  return isProcessItem(x)?base+(x.type==='exam'||x.type==='movie'||x.type==='trip'?120:60)*60000:null;
}
function procEndLabel(x){
  const en=procEndMs(x); if(!en)return '';
  const d=new Date(en), b=new Date(`${x.date}T${x.time}:00`);
  return (d.toDateString()!==b.toDateString()?'次日 ':'')+`${pad(d.getHours())}:${pad(d.getMinutes())}`;
}
function autoFinishProcesses(){
  const now=Date.now(); let n=0;
  (S.tasks||[]).forEach(x=>{ if(!x.done && isProcessItem(x)){ const en=procEndMs(x); if(en&&now>=en){ x.done=true; x.updatedAt=now; dirtyIds.add(x.id); n++; } } });
  if(n>0){ save(); render(); toast(t(`${n} 个进程已到点自动结束`,`${n} process item(s) ended automatically`)); }
}
function timeLabel(task){
  if(task.needsTime) return t('待补时间','Time TBD');
  if(!task.time) return t('全天','All day');
  if(task.isDeadline) return S.lang==='en'?`${task.time} due`:`${task.time} 截止`;
  if(task.endTime||isProcessItem(task)){ const en=procEndLabel(task); if(en)return `${task.time}–${en}`; }
  return task.time;
}
function fmtMoney(v){return '¥'+Number(v||0).toFixed(2);}
let _ac=null, _master=null;
function sfxOn(){ return S.sfx!==false; }
// v2.7.2：首次触摸/按键时创建并解锁 AudioContext（手机浏览器要求用户手势后才能出声），并挂一个总音量
function unlockAudio(){
  try{
    const AC=window.AudioContext||window.webkitAudioContext; if(!AC) return;
    if(!_ac){ _ac=new AC(); _master=_ac.createGain(); _master.gain.value=1; _master.connect(_ac.destination); }
    if(_ac.state==='suspended') _ac.resume();
  }catch(e){}
}
try{ ['pointerdown','touchstart','keydown'].forEach(ev=>window.addEventListener(ev, unlockAudio, {passive:true})); }catch(e){}
function playSfx(kind){
  if(!sfxOn()) return;
  try{
    unlockAudio(); if(!_ac) return;
    const seq={click:[[520,.06]],ok:[[660,.08],[880,.11]],coin:[[880,.07],[1180,.12]],eat:[[330,.08],[300,.08],[360,.10]],water:[[420,.09],[540,.10]],fish:[[440,.07],[660,.08],[880,.13]],fail:[[260,.12],[200,.15]],work:[[360,.06],[420,.06],[500,.08]],tap:[[600,.05]]}[kind]||[[600,.07]];
    const go=()=>{
      let t0=_ac.currentTime+0.005;
      for(const [f,d] of seq){
        const o=_ac.createOscillator(), o2=_ac.createOscillator(), g=_ac.createGain(), g2=_ac.createGain();
        o.type='sine'; o.frequency.value=f;
        o2.type='triangle'; o2.frequency.value=f*2; g2.gain.value=0.22;
        g.gain.setValueAtTime(0.0001,t0); g.gain.exponentialRampToValueAtTime(0.26,t0+0.012); g.gain.exponentialRampToValueAtTime(0.0001,t0+d);
        o.connect(g); o2.connect(g2); g2.connect(g); g.connect(_master||_ac.destination);
        o.start(t0); o2.start(t0); o.stop(t0+d+0.04); o2.stop(t0+d+0.04); t0+=d*0.86;
      }
    };
    if(_ac.state==='suspended'){ _ac.resume().then(go).catch(()=>{}); } else go();
  }catch(e){}
}
function toast(msg){const el=$('#toast'); if(!el)return; el.textContent=msg; el.classList.add('show'); clearTimeout(el._tm); el._tm=setTimeout(()=>el.classList.remove('show'),2600);}
let toastQueue=[];

/* ============================== 数据操作 ============================== */
function todayMinutes(){return S.focus.dayMinutes[todayIso()]||0;}
function level(){return Math.floor((S.focus.exp||0)/100)+1;}
function streak(){let n=0,d=new Date(); if(iso(d)===todayIso() && !S.checkins.includes(todayIso())){} while(S.checkins.includes(iso(d))){n++;d=addDays(d,-1);} return n;}
function addTask(task){task.updatedAt=task.updatedAt||Date.now(); S.tasks.push(task); dirtyIds.add(task.id); save(); scheduleReminder(task);}
function toggleTask(id){const x=S.tasks.find(t=>t.id===id); if(!x)return; if(isProcessItem(x)){ toast(t('这是进程，到点会自动结束，无需手动勾选','Processes end automatically — no manual check needed')); return; } x.done=!x.done; x.updatedAt=Date.now(); dirtyIds.add(id); save(); render(); playSfx(x.done?'ok':'click');}
function updateTask(id,fields){const x=S.tasks.find(t=>t.id===id); if(!x)return; Object.assign(x,fields); x.updatedAt=Date.now(); dirtyIds.add(id); save(); render();}
function deleteTask(id){S.tasks=S.tasks.filter(t=>t.id!==id); S.deleted=S.deleted||{}; S.deleted[id]=Date.now(); dirtyIds.delete(id); dirtyDel.add(id); save(); render();}
function checkIn(){const td=todayIso(); if(S.checkins.includes(td)){toast(t('今天已经签过到啦','Already checked in today'));return;} S.checkins.push(td); petGain(15,'checkin'); save(); render(); playSfx('ok'); toast(t(`签到成功 · 已连续 ${streak()} 天 · 小朝 +15 成长`,`Checked in · ${streak()}-day streak · Xiaochao +15 growth`));}
function rewardCoins(min,enforced){if(min<=0)return 0; let base=min; if(min>=25)base+=10; if(min>=50)base+=10; return enforced?Math.round(base*1.2):base;}
function abandonPenalty(enforced){return enforced?15:8;}
function startFocus(duration,enforced,task){
  S.active={task:task||'',duration,enforced,startAt:Date.now(),pausedAt:null,pausedMs:0};
  save(); ensureTown(); if(town&&town.agents) town.agents.observeStartFocus(Date.now()); startFocusTicker(); render();
}
function remainSec(){
  const a=S.active; if(!a)return 0;
  const end=a.startAt+a.duration*60000+(a.pausedMs||0)+(a.pausedAt?Date.now()-a.pausedAt:0);
  return Math.max(0,Math.ceil((end-Date.now())/1000));
}
function totalSec(){return S.active?S.active.duration*60:0;}
function focusRunning(){return !!S.active;}
function focusPaused(){return !!(S.active&&S.active.pausedAt);}
function focusProgress(){const tot=totalSec(); return tot?clamp(1-remainSec()/tot,0,1):0;}
function startFocusTicker(){ if(focusTick)clearInterval(focusTick); focusTick=setInterval(()=>{ if(S.active){ if(remainSec()<=0){finishFocus(false);} else { updateFocusDom(); } } },500); }
function finishFocus(abandoned){
  const a=S.active; if(!a)return; const elapsed=Math.floor((a.duration*60-remainSec())/60);
  let delta=0; const td=todayIso();
  if(abandoned){
    const pen=Math.min(S.focus.coins,abandonPenalty(a.enforced)); delta=-pen; S.focus.coins=Math.max(0,S.focus.coins-pen); S.focus.abandoned=(S.focus.abandoned||0)+1;
    toast(t(`已放弃本次专注 · 扣除 ${pen} 工分（记一次中断）`,`Gave up · -${pen} coins (interruption logged)`));
  }else{
    delta=rewardCoins(a.duration,a.enforced); const hungry=fullnessNow()<25; if(hungry) delta=Math.round(delta*0.8); S.focus.coins+=delta; S.focus.minutes=(S.focus.minutes||0)+a.duration; S.focus.sessions=(S.focus.sessions||0)+1; S.focus.exp=(S.focus.exp||0)+a.duration*2+(a.duration>=25?10:0);
    if(town&&town.agents) town.agents.observeFocus(a.duration,Date.now());
    S.focus.dayMinutes[td]=(S.focus.dayMinutes[td]||0)+a.duration; petGain(a.duration,'focus');
    toast(t(`专注完成 ${a.duration} 分钟 · 获得 ${delta} 工分${hungry?'（肚子空了，先去吃点东西：工分 ×0.8）':''}`,`Focused ${a.duration} min · +${delta} coins${hungry?' (empty stomach — eat something: ×0.8)':''}`));
  }
  S.active=null; save(); if(focusTick){clearInterval(focusTick);focusTick=null;} closeLandscape(); render();
}
function pauseFocus(){ if(!S.active||S.active.pausedAt)return; S.active.pausedAt=Date.now(); save(); render(); }
function resumeFocus(){ if(!S.active||!S.active.pausedAt)return; S.active.pausedMs=(S.active.pausedMs||0)+(Date.now()-S.active.pausedAt); S.active.pausedAt=null; save(); render(); }
function updateFocusDom(){
  const a=S.active; if(!a)return; const sec=remainSec();
  document.querySelectorAll('[data-focus-clock]').forEach(el=>{el.textContent=`${pad(Math.floor(sec/60))}:${pad(sec%60)}`;});
  document.querySelectorAll('[data-focus-bar]').forEach(el=>{el.style.width=Math.round(focusProgress()*100)+'%';});
}

/* ============================== 通用渲染部件 ============================== */
function typeColor(ty){return (TYPE_META[ty]||TYPE_META.task).color;}
function sortTasks(list){return list.slice().sort((a,b)=> (a.done?1:0)-(b.done?1:0) || (a.isDeadline?0:1)-(b.isDeadline?0:1) || (a.date||'').localeCompare(b.date||'') || ((a.time||'99:99').localeCompare(b.time||'99:99')) || (a.createdAt||0)-(b.createdAt||0));}
function taskCard(task){
  const m=TYPE_META[task.type]||TYPE_META.task;
  return `<div class="task ${task.done?'done':''}" data-act="openTask" data-arg="${esc(task.id)}">
    <div class="t-ico" style="background:${m.soft};color:${m.color}">${m.icon}</div>
    <div class="t-main"><div class="t-title">${esc(task.title)}</div>
      <div class="t-meta ${task.needsTime||task.isDeadline?'t-urgent':''} tm-${esc(task.type)}">
        <span>${task.time?'🕒':'📅'}</span><span>${esc(timeLabel(task))}</span>
        <span class="sub">· ${esc(task.objectName||typeLabel(task.type))}</span>
      </div>${task.note?`<div class="info-line" style="margin-top:4px">${esc(noteText(task.note))}</div>`:''}
    </div>
    ${isProcessItem(task)?`<span style="font-size:10px;color:var(--teal);padding:5px 4px;white-space:nowrap">${task.done?'已结束':'自动结束'}</span>`:`<button class="check ${task.done?'on':''}" data-act="toggleTask" data-arg="${esc(task.id)}" aria-label="done">✓</button>`}
  </div>`;
}
function noteText(note){
  if(S.lang!=='en')return note;
  const map={'未说明具体时间，请补充':'Time not specified — please add it','未发现时间词，已默认排到今天，可点击调整':'No date found — scheduled today by default, tap to adjust','承接上一项的时间表达':'Inherits date from the previous item'};
  let s=String(note);
  for(const k in map) s=s.split(k).join(map[k]);
  s=s.replace(new RegExp('时段 ([0-9]{2}:[0-9]{2})–([0-9]{2}:[0-9]{2})','g'),'Time $1–$2');
  return s;
}
function renderSide(){
  let h=`<div class="brand"><div class="logo">朝</div><div><b>${t('朝夕','Zhaoxi')}</b><small>ZHAOXI · DAILY RITUAL</small></div></div>`;
  // v2.5.3：首次进入（欢迎 / 建档）时不再显示侧栏导航 —— 之前点了 5 个入口都停在同一个引导页
  if(gateStage<2){
    h+=`<div class="info-line" style="padding:14px 10px 0;line-height:1.7">${t('完成上手设置后，这里会出现「今天 / 日历 / 拆解 / 专注 / 我的」。','After setup, Today / Calendar / Capture / Focus / Me appear here.')}</div>`;
    $('#side').innerHTML=h; return;
  }
  const nav=[['today','☀️','今天','Today'],['calendar','🗓️','日历','Calendar'],['compact:capture','➕','拆解','Capture'],['focus','🎯','专注','Focus'],['me','👤','我的','Me']];
  nav.forEach(n=>{
    if(n[0].startsWith('compact:')){ h+=`<button class="nav-item" style="background:linear-gradient(135deg,#FF8A62,#FF6B4A);color:#fff;justify-content:center" data-act="openCapture">${n[1]} ${t(n[2],n[3])}</button>`; return; }
    h+=`<button class="nav-item ${UI.tab===n[0]?'on':''}" data-act="tab" data-arg="${n[0]}"><span class="ico">${n[1]}</span>${t(n[2],n[3])}</button>`;
  });
  h+=`<div class="spacer"></div><div class="k" style="font-size:9px;letter-spacing:.14em;color:#8A948F;padding:0 10px 4px">LANGUAGE</div><div class="lang-mini"><button class="${S.lang==='zh'?'on':''}" data-act="lang" data-arg="zh">中文</button><button class="${S.lang==='en'?'on':''}" data-act="lang" data-arg="en">English</button></div><div class="info-line" style="padding:8px 10px 0">v${APP_VERSION} · Web / PWA</div>`;
  $('#side').innerHTML=h;
}
function renderBottom(){
  const items=[['today','☀️','今天','Today'],['calendar','🗓️','日历','Calendar'],null,['focus','🎯','专注','Focus'],['me','👤','我的','Me']];
  let h='<div class="dock">';
  items.forEach(it=>{
    if(!it){ h+=`<div class="gap"></div>`; return; }
    h+=`<button class="d-item ${UI.tab===it[0]?'on':''}" data-act="tab" data-arg="${it[0]}"><span class="di">${it[1]}</span><span>${t(it[2],it[3])}</span></button>`;
  });
  h+=`<button class="capture" data-act="openCapture"><span class="plus">+</span><span>${t('拆解','Capture')}</span></button></div>`;
  $('#bottom').innerHTML=h;
}

/* ============================== 首页 Today ============================== */
function greeting(){
  const h=new Date().getHours();
  if(S.lang==='en') return h<5?'Late night':h<11?'Good morning':h<13?'Noon already':h<18?'Good afternoon':'Good evening';
  return h<5?'夜深了':h<11?'早上好':h<13?'中午好':h<18?'下午好':'晚上好';
}
function todayTasks(){return sortTasks(S.tasks.filter(t=>t.date===todayIso()));}
function renderToday(){
  initDeviceIfNeeded();
  const td=todayIso(), d=new Date();
  const dayIso=(UI.daySel&&/^\d{4}-\d{2}-\d{2}$/.test(UI.daySel))?UI.daySel:td;
  const isToday=dayIso===td;
  const dayDate=new Date(+dayIso.slice(0,4),+dayIso.slice(5,7)-1,+dayIso.slice(8,10));
  const dayLabel=`${dayDate.getMonth()+1}月${dayDate.getDate()}日 · ${weekShort(dayDate)}`;
  const list=sortTasks(S.tasks.filter(x=>x.date===dayIso)), done=list.filter(x=>x.done).length, total=list.length;
  const todayList=S.tasks.filter(x=>x.date===td), tDone=todayList.filter(x=>x.done).length, tTotal=todayList.length;
  const pct=tTotal?Math.round(tDone/tTotal*100):0;
  const checked=S.checkins.includes(td), st=streak();
  const pendingAll=S.tasks.filter(x=>!x.done).length;
  const taskHtml = total===0
    ? `<div class="empty"><b>${isToday?t('今天还没有安排','Nothing planned today'):esc(dayLabel)+t(' 还没有安排',' has nothing planned')}</b>${t('点下方橙色「拆解」，一句话自动分成作业、考试、会议与任务。','Tap the orange Capture button — one sentence becomes homework, exams, meetings and tasks.')}<div style="margin-top:12px"><button class="btn" data-act="openCapture">${t('去拆解一件事','Capture something')}</button></div></div>`
    : TYPE_ORDER.map(ty=>{const g=list.filter(x=>x.type===ty); if(!g.length)return ''; const m=TYPE_META[ty]; return `<div class="sec-head"><span class="ico" style="background:${m.soft};color:${m.color}">${m.icon}</span>${typeLabel(ty)} <small>${g.length} ${t('项','item(s)')}</small><span class="bar" style="flex:1;height:1px;background:var(--line)"></span></div>`+g.map(taskCard).join('');}).join('');
  return `${iosInstallBanner()}
  <div class="page-head"><div><h1>${t('今天','Today')}</h1><p>${t('一句话安放今天 · 跨端同步你的节奏',`Put today into one sentence · your rhythm on every device`)}</p></div>
    <div class="right"><button class="icon-btn" data-act="openSettings" aria-label="settings">⚙️</button></div></div>
  <section class="card hero">
    <div class="k">● TODAY · ${t('今日目标','TODAY GOAL')}</div>
    <div class="date">${pad(d.getMonth()+1)} / ${pad(d.getDate())}<small>${d.getFullYear()} · ${weekShort(d).toUpperCase()}</small></div>
    <h2>${greeting()}，${esc(S.name||(S.lang==='en'?'friend':'同学'))}</h2>
    <p class="sub">${t('把今天过得具体一点。','Make today a little more concrete.')}</p>
    <div class="stats">
      <div><div class="big">${tDone}/${tTotal}</div><div class="stat-l">${t('已完成','Done')}</div></div>
      <div><div class="ring">${pct}%</div><div class="stat-l" style="text-align:center">${t('完成率','Completion')}</div></div>
    </div>
    <div class="strip"><span class="dot">🔥</span><span>${st>0?t(`连续签到 ${st} 天`,`${st}-day check-in streak`):t('今天还没签到','Not checked in yet')}</span>
      <button class="${checked?'done':''}" data-act="checkin">${checked?'✓ '+t('已签到','Checked in'):t('立即签到','Check in')}</button>${(!S.checkins.includes(iso(addDays(new Date(),-1))))?`<button data-act="makeupCheckin" title="${t('补签昨天：今日专注≥10 分钟且消耗 8 工分','Make up yesterday: 10 min focus today + 8 coins')}">${t('补签昨天 -8','Make up -8')}</button>`:''}</div>
  </section>
  <div class="sec-title">${t('天气与穿搭','Weather & outfit')} <small>${t('体感、带伞与坐垫返潮','Feels-like, umbrella & cushion damp')}</small></div>
  <section class="card weather" id="weatherBox">${weatherInner()}</section>
  ${weekCardHtml()}
  <div class="sec-title day-head"><span>${isToday?t('今日安排','Today'):esc(dayLabel)+' '+t('安排','Plan')}</span> <small>${total?t(`共 ${total} 项 · 已完成 ${done} 项`,`${total} items · ${done} done`):t('还没有事项','No items yet')}</small><span class="bar"></span>
    ${isToday?'':`<button class="btn sm soft" data-act="dayToday" type="button">${t('回今天','Today')}</button>`}
    <button class="btn sm soft" data-act="smartPlanToday" type="button">✨ ${t('智能排期','Auto plan')}</button>
    <button class="btn sm soft" data-act="openCapture" type="button">＋ ${t('拆解','Capture')}</button></div>
  <div class="day-anim" data-day="${dayIso}">${taskHtml}</div>
  ${healthCardHtml()}
  `;
}


/* ---------- 一周概览（可滑动切周；过去的日期浅灰但保持可读） ---------- */
function cityLabel(c){
  c=c||S.city||{};
  const foreign=c.countryCode&&c.countryCode!=='CN';
  if(S.lang==='en'){ const nm=c.en||c.name||''; return foreign&&(c.countryEn||c.country)?`${nm} · ${c.countryEn||c.country}`:nm; }
  const nm=c.name||'';
  if(foreign&&c.country) return `${nm} · ${c.country}`;
  if(c.admin1&&c.countryCode==='CN') return `${nm} · ${c.admin1}`;
  return nm;
}
function weekStartOf(offset){
  const d=new Date(); const mon=(d.getDay()+6)%7; return new Date(d.getFullYear(),d.getMonth(),d.getDate()-mon+(offset||0)*7);
}
function weekCardHtml(){
  const off=UI.weekOffset||0; const ws=weekStartOf(off); const td=todayIso();
  const dayIso=(UI.daySel&&UI.daySel.length===10)?UI.daySel:td;
  const byDate={}; S.tasks.forEach(x=>{(byDate[x.date]=byDate[x.date]||[]).push(x);});
  const md=d=>`${d.getMonth()+1}/${d.getDate()}`;
  let cells='';
  for(let i=0;i<7;i++){
    const d=addDays(ws,i), ds=iso(d); const list=byDate[ds]||[]; const done=list.filter(x=>x.done).length;
    const past=ds<td, isToday=ds===td, isSel=ds===dayIso;
    const typ=[...new Set(list.map(x=>x.type))].slice(0,3);
    const dots=typ.map(ty=>`<i style="background:${(TYPE_META[ty]||TYPE_META.task).color}"></i>`).join('');
    const cls='week-day'+(past?' past':'')+(isToday?' today':'')+(isSel?' sel':'')+(list.length?' has':'');
    cells+=`<button class="${cls}" data-act="pickDay" data-arg="${ds}" type="button" aria-pressed="${isSel}"><span class="wd-name">${isToday?t('今天','Today'):weekShort(d)}</span><span class="wd-num">${d.getDate()}</span><span class="wd-dots">${dots||'<i class="ghost"></i>'}</span><span class="wd-cnt">${list.length?`${done}/${list.length}`:'·'}</span></button>`;
  }
  const end=addDays(ws,6);
  const label=off===0?t('本周','This week'):off<0?t(`前 ${-off} 周`,'-'+(-off)+' wk'):t(`后 ${off} 周`,'+'+off+' wk');
  const wd=UI._weekDir||0; UI._weekDir=0;
  const anim=wd?(' wk-in-'+(wd>0?'l':'r')):'';
  return `<div class="sec-title">${t('一周概览','Week overview')} <small>${t('左右滑动切周 · 点一天看当天安排','Swipe to change week · tap a day')}</small><span class="bar"></span><button class="btn sm soft" data-act="weekPrev" type="button" aria-label="previous week">‹</button><button class="btn sm soft" data-act="weekNext" type="button" aria-label="next week">›</button></div>
  <section class="card week-card" id="weekCard"><div class="week-head"><b>${label}</b><span>${md(ws)} – ${md(end)}</span>${off!==0?`<button class="chip" data-act="weekToday" type="button">${t('回到本周','This week')}</button>`:''}</div><div class="week-strip${anim}" id="weekStrip">${cells}</div></section>`;
}
function bindWeekSwipe(){
  const el=$('#weekStrip'); if(!el||el._sw) return; el._sw=true;
  let x0=0,y0=0,dx=0,lock=null,pid=null;
  const reset=()=>{ x0=0;y0=0;dx=0;lock=null;pid=null; el.classList.remove('drag'); };
  const snap=()=>{ el.classList.remove('drag'); el.classList.add('snap'); el.style.transform='translate3d(0,0,0)'; clearTimeout(el._snapTm); el._snapTm=setTimeout(()=>{ el.classList.remove('snap'); el.style.transform=''; },260); };
  el.addEventListener('pointerdown', e=>{
    if(e.pointerType==='mouse'&&e.button!==0) return;
    if(el._animLock) return;
    x0=e.clientX; y0=e.clientY; dx=0; lock=null; pid=e.pointerId;
    try{ el.setPointerCapture(pid); }catch(_){}
  });
  el.addEventListener('pointermove', e=>{
    if(pid===null||e.pointerId!==pid) return;
    const mx=e.clientX-x0, my=e.clientY-y0;
    if(lock===null){ if(Math.abs(mx)>8||Math.abs(my)>8) lock=Math.abs(mx)>Math.abs(my)*1.15?'x':'y'; }
    if(lock!=='x') return;
    if(e.cancelable) e.preventDefault();
    dx=Math.max(-96,Math.min(96,mx));
    el.classList.remove('snap'); el.classList.add('drag');
    el.style.transform=`translate3d(${dx}px,0,0)`;
  }, {passive:false});
  const finish=e=>{
    if(pid===null||(e&&e.pointerId!==undefined&&e.pointerId!==pid)) return;
    try{ el.releasePointerCapture(pid); }catch(_){}
    const moved=dx, dirLock=lock; reset();
    if(dirLock==='x' && Math.abs(moved)>42){
      el._animLock=true; setTimeout(()=>{ el._animLock=false; },340);
      el.style.transform='';
      if(moved<0) weekNext(); else weekPrev();
    } else snap();
  };
  el.addEventListener('pointerup', finish);
  el.addEventListener('pointercancel', ()=>{ reset(); snap(); });
  el.addEventListener('lostpointercapture', ()=>{ if(pid!==null){ reset(); snap(); } });
}
function weekPrev(){ UI._weekDir=-1; UI.weekOffset=Math.max(-8,(UI.weekOffset||0)-1); render(); }
function weekNext(){ UI._weekDir=1; UI.weekOffset=Math.min(8,(UI.weekOffset||0)+1); render(); }
function weekToday(){ UI.weekOffset=0; UI._weekDir=0; render(); }
function pickDay(ds){
  if(!/^\d{4}-\d{2}-\d{2}$/.test(ds||'')) return;
  UI.daySel=ds;
  const d=new Date(+ds.slice(0,4),+ds.slice(5,7)-1,+ds.slice(8,10));
  const mon=weekStartOf(0);
  UI.weekOffset=Math.max(-8,Math.min(8,Math.floor((d.getTime()-mon.getTime())/(7*86400000))));
  UI._weekDir=0; render();
}

/* ---------- 健康与饮水（手表 / 手环体征 + 喝水提醒） ---------- */
function healthTips(){
  const h=S.health||{}; const tips=[]; const hr=new Date().getHours();
  if(h.sleepH&&h.sleepH<6) tips.push(t('昨晚睡不到 6 小时：今天把最费脑的任务放上午，晚上提前收工。','Under 6 h of sleep: put the hardest task in the morning and stop early tonight.'));
  if(h.steps&&h.steps>=6000) tips.push(t('今天已经走了 '+h.steps+' 步，活动量不错。',''+h.steps+' steps today — good job moving.'));
  else if(hr>=15) tips.push(t('下午了还没怎么动：起来散步 10 分钟能提神。','Afternoon and not much movement — a 10-minute walk wakes you up.'));
  if(h.hr&&h.hr>=100) tips.push(t('静息心率偏高（'+h.hr+'）：今天别排太满，留出缓冲。','Elevated resting heart rate ('+h.hr+'): keep today lighter.'));
  if((h.water||0)<1500&&hr>=14) tips.push(t('今天喝水还不到 1.5 L，点右侧「喝一杯」记一下。','Under 1.5 L of water today — tap Drink to log a cup.'));
  if(!tips.length) tips.push(t('体征平稳：按现在的节奏专注就行。','Vitals steady — keep your current rhythm.'));
  return tips;
}
function healthCardHtml(){
  const h=S.health||{}; const w=h.water||0; const pct=Math.min(100,Math.round(w/2000*100)); const tip=healthTips()[0];
  return `<div class="sec-title">${t('健康与饮水','Health & water')} <small>${t('手表/手环体征 + 喝水记录','Watch vitals + hydration')}</small><span class="bar"></span><button class="btn sm soft" data-act="openHealth" type="button">${t('设备与提醒','Devices')}</button></div>
  <section class="card health-card"><div class="hc-top"><div><b id="waterNum">💧 ${w} / 2000 ml</b><div class="hc-bar"><i id="waterBar" style="width:${pct}%"></i></div></div><div class="water-btn-wrap"><button class="btn sm" id="waterBtn" data-act="drinkWater" type="button">${waterBtnLabel()}</button></div></div>
    <div class="hc-vitals">${h.watch?`<span class="chip">⌚ ${esc(h.watch)}</span>`:''}${h.steps?`<span class="chip">🚶 ${h.steps} ${t('步','steps')}</span>`:''}${h.sleepH?`<span class="chip">🛌 ${h.sleepH} h</span>`:''}${h.hr?`<span class="chip">❤️ ${h.hr} bpm</span>`:''}${!h.watch&&!h.steps&&!h.sleepH&&!h.hr?`<span class="info-line" style="margin:0">${t('还没有接入体征：点右侧「设备与提醒」检测手表/手环或手动记录。','No vitals yet — tap Devices to detect a watch or log manually.')}</span>`:''}</div>
    <div class="hc-tip">💡 ${esc(tip)}</div></section>`;
}
function waterBtnLabel(){
  const left=Math.ceil(((UI.waterCoolUntil||0)-Date.now())/1000);
  return left>0?t('已记录 · '+left+'s','Logged · '+left+'s'):t('喝一杯 +250','Drink +250');
}
function startWaterCool(){
  const tick=()=>{
    const btn=document.getElementById('waterBtn'); if(!btn) return;
    const left=Math.ceil(((UI.waterCoolUntil||0)-Date.now())/1000);
    btn.textContent=waterBtnLabel();
    btn.classList.toggle('cool',left>0);
    btn.disabled=left>0;
    if(left<=0 && UI.waterTimer){ clearInterval(UI.waterTimer); UI.waterTimer=null; }
  };
  if(UI.waterTimer) clearInterval(UI.waterTimer);
  UI.waterTimer=setInterval(tick,500); tick();
}
function drinkWater(){
  const now=Date.now();
  const left=Math.ceil(((UI.waterCoolUntil||0)-now)/1000);
  if(left>0){ toast(t('刚记过一杯，'+left+' 秒后再点','Just logged — '+left+'s to go')); return; }
  if(S.health.waterDate!==todayIso()){ S.health.water=0; S.health.waterDate=todayIso(); }
  S.health.water=(S.health.water||0)+250; S.health.lastWaterAt=now; save(); playSfx('water');
  UI.waterCoolUntil=now+4000;
  const num=document.getElementById('waterNum'), bar=document.getElementById('waterBar');
  if(num) num.textContent='💧 '+S.health.water+' / 2000 ml';
  if(bar) bar.style.width=Math.min(100,Math.round(S.health.water/2000*100))+'%';
  const wrap=document.querySelector('.water-btn-wrap');
  if(wrap){
    const sp=document.createElement('span'); sp.className='water-plus'; sp.textContent='+250 ml';
    wrap.appendChild(sp); setTimeout(()=>sp.remove(),1000);
  }
  startWaterCool();
  toast(t('已记录 250 ml · 今天共 '+S.health.water+' ml','+250 ml logged · '+S.health.water+' ml today'));
}
function openHealth(){
  const h=S.health; const bt=('bluetooth' in navigator);
  openModal(`<h3>${t('健康设备与喝水提醒','Health devices & water reminder')}</h3><div class="msub">${t('检测随身手表/手环，读取体征用于每日规划；不读取时不保存任何健康数据。','Detect a watch or band and use vitals for daily planning; nothing is stored unless you log it.')}</div>
    <div class="card" style="padding:11px;background:var(--paper)"><b style="font-size:12px">${t('手表 / 手环','Watch / band')}</b><div class="info-line">${bt?t('当前浏览器支持 Web Bluetooth，可以尝试扫描附近心率设备。','This browser supports Web Bluetooth — you can try scanning for heart-rate devices.'):t('当前浏览器不支持 Web Bluetooth（Safari / 微信内不支持）：请在下方选择设备型号并手动记录体征，或改用 Android 版读取手环。','This browser has no Web Bluetooth (Safari / WeChat): pick your device below and log vitals manually, or use the Android build.')}</div>
      <div class="chips" style="margin-top:6px">${['Apple Watch','华为手环/手表','小米手环/手表','佳明 Garmin','三星 Galaxy Watch','其它'].map(x=>`<button class="chip ${h.watch===x?'on':''}" data-act="setWatch" data-arg="${x}" type="button">${x}</button>`).join('')}</div>
      ${bt?`<button class="btn sm soft" style="margin-top:8px" data-act="scanWatch" type="button">${t('扫描附近手表/手环（Web Bluetooth）','Scan nearby watch/band (Web Bluetooth)')}</button>`:''}</div>
    <div class="card" style="padding:11px;background:var(--paper);margin-top:8px"><b style="font-size:12px">${t('今日体征（可手动填写）','Today vitals (manual)')}</b>
      <div class="vital-grid"><label>${t('步数','Steps')}<input class="field" id="hlSteps" inputmode="numeric" value="${h.steps||''}" placeholder="6000"></label><label>${t('睡眠(小时)','Sleep (h)')}<input class="field" id="hlSleep" inputmode="decimal" value="${h.sleepH||''}" placeholder="7.5"></label><label>${t('心率','Heart rate')}<input class="field" id="hlHr" inputmode="numeric" value="${h.hr||''}" placeholder="68"></label><label>${t('体重(kg)','Weight (kg)')}<input class="field" id="hlWeight" inputmode="decimal" value="${h.weight||''}" placeholder="60"></label></div>
      <button class="btn sm" style="margin-top:8px" data-act="saveHealth" type="button">${t('保存体征','Save vitals')}</button></div>
    <div class="card" style="padding:11px;background:var(--paper);margin-top:8px"><b style="font-size:12px">${t('喝水提醒','Water reminder')}</b><div class="info-line">${t('开启后每 '+h.waterEvery+' 分钟提醒喝一杯水（页面在前台时弹系统通知或页内提示）。','Reminds you every '+h.waterEvery+' min to drink a cup (notification or prompt while open).')}</div>
      <div class="chips" style="margin-top:6px"><button class="chip ${h.remindWater?'on':''}" data-act="toggleWater" type="button">${h.remindWater?t('已开启','On'):t('未开启','Off')}</button>${[30,60,90].map(m=>`<button class="chip ${h.waterEvery===m?'on':''}" data-act="waterEvery" data-arg="${m}" type="button">${m} ${t('分钟','min')}</button>`).join('')}</div></div>
    <div class="foot"><button class="btn soft" data-act="closeModal" type="button">${t('关闭','Close')}</button></div>`);
}
function setWatch(x){ S.health.watch=x; save(); openHealth(); toast(t('已选择设备：'+x,'Device set: '+x)); }
async function scanWatch(){
  if(!('bluetooth' in navigator)){ toast(t('当前浏览器不支持 Web Bluetooth','Web Bluetooth unsupported')); return; }
  try{
    const dev=await navigator.bluetooth.requestDevice({acceptAllDevices:true,optionalServices:['heart_rate','battery_service']});
    S.health.watch=(dev.name||'BLE 设备').slice(0,24); S.health.lastSync=todayIso(); save(); openHealth();
    toast(t('已连接 '+(dev.name||'设备')+'（写入设备名，体征可手动补录）','Connected '+(dev.name||'device')));
  }catch(e){ toast(t('未连接（可能被取消或不在附近）','Not connected (cancelled or out of range)')); }
}
function saveHealth(){
  const num=id=>{const v=parseFloat(($(id)?.value||'').replace(/[^0-9.]/g,'')); return isNaN(v)?0:v;};
  S.health.steps=Math.round(num('#hlSteps')); S.health.sleepH=num('#hlSleep'); S.health.hr=Math.round(num('#hlHr')); S.health.weight=num('#hlWeight'); S.health.lastSync=todayIso();
  save(); closeModal(); render(); toast(t('体征已保存，今日安排会参考它','Vitals saved — today plan uses them'));
}
function toggleWater(){
  S.health.remindWater=!S.health.remindWater; save(); openHealth();
  if(S.health.remindWater){ if(typeof Notification!=='undefined'&&Notification.permission==='default'){ try{Notification.requestPermission();}catch(e){} } toast(t('已开启：每 '+S.health.waterEvery+' 分钟提醒喝水','Water reminder on')); }
}
function waterEvery(a){ S.health.waterEvery=parseInt(a,10)||60; save(); openHealth(); }
function waterTick(){
  const h=S.health; if(!h||!h.remindWater) return; const now=Date.now(); const gap=(h.waterEvery||60)*60000;
  if(!h.lastWaterAt){ h.lastWaterAt=now; save(); return; }
  if(now-h.lastWaterAt<gap) return;
  h.lastWaterAt=now; save();
  const msg=t('该喝水啦 💧 起来喝一杯，顺便活动一下','Time for water 💧 — take a cup and stretch');
  toast(msg);
  try{ if(typeof Notification!=='undefined'&&Notification.permission==='granted'){ new Notification(t('朝夕 · 喝水提醒','Zhaoxi · water reminder'),{body:msg}); } }catch(e){}
}

/* ---------- 设置：更新日志与功能说明 / AI 智能体联动自检 ---------- */
const WHATSNEW=[
  ['v2.14.6','2026-12-28','最终修复已登录云端 AI 仍提示需登录：改用自定义 x-zx-user-token 头透传登录态绕过网关改写，已在真实账号实测拆解/OCR/配额扣减全部正常。'],
  ['v2.14.5','2026-12-28','修复已登录仍提示需先登录云端 AI（代理鉴权改走数据库核验通道）、小镇 NPC 卡脚原地踏步（A* 平滑寻路）、今日安排标记完成加二次确认。'],
  ['v2.14.4','2026-12-28','专注页顶部层级修正：标题固定在页面最上方并完整避开刘海与状态栏，小镇探索/经典专注切换条与英语阅读卡依次下移到标题下方；同步 v2.14.3 小镇 22 节日、看漂提竿品质钓鱼与防穿模。'],
  ['v2.14.3','2026-12-28','小镇扩充至 22 个中外节日（14 个中国节日最优先，内置精确农历与节气换算 2020–2060），每个节日专属装饰与居民祝福；钓鱼重做纯看漂提竿（品质越高提竿区间越窄，17 种渔获可卖/吃/送朋友）；共享世界道路全网整改不穿建筑、碰撞对齐；小镇布局与网页节日同步。'],
  ['v2.14.0','2026-12-28','今日页天气与目标主卡合一、只放最近进程与最近安排两卡；日历紧贴「日历｜记账」；云端 AI 拆解每日免费 2 次与低置信 OCR 复核每月 4 次（Key 只在服务端），邀请码与加油包；冲突确认、提前提醒、AI 助手桥接、任务拍照进回忆录、经典/小镇双专注、矩阵化简器外链下载。'],
  ['v2.13.0','2026-12-28','网页用户可进入服主共享小镇（云端房间/局域网服主/PC 开服），独立 NPC 操控与网页种菜/套圈/钓鱼；1280×820 大地图、12 块精细农场、精确节日与生日帽寿星 NPC；新用户纯净 0 示例，历史任务归过去。'],
  ['v2.12.0','2026-12-28','小镇扩建与节日/生日装饰、手机日历同步、小组任务与好友码、会议 OCR、行程秘书、DDL 小组件、请假调休平移、账单 CSV 导入、专注白噪音、智能拆解休息句修复。'],
  ['v2.11.0','2026-12-28','账号安全升级：注册二次确认、显示密码、找回密码；最小化云同步；今晚吃什么（随机 + 云端评分 + 高德可选）；CET4/CET6 本地词库；每日英语新闻官网同步 + 在线翻译；屏幕使用提醒设置。'],
  ['v2.10.0','2026-12-28','新增回忆录（标签+照片+导出）与升级版日记本；一周复盘可导出周报；专注游戏厅（2048 / 舒尔特方格 / 色词干扰）；专注小镇新增游戏厅与装饰；远控光标闲置自动隐藏。'],
  ['v2.9.1','2026-12-28','智能拆解优化：口语时间归属（干扰时间不再抢日期）、标题清洗（去「的时候/开一下/帮我改一下」）、无时刻按全天并提示补充、「这周末」= 周日、置信度三档配色与低分核对提示；准考证 OCR 补全科目/教室/座号并自动去敏学号姓名；深色模式拆解页对比度修复。'],
  ['v2.9.0','2026-12-28','安卓端：暗色模式全站对比度修复；首次进入登录朝夕账号 + 云排行榜（工分榜 / 使用时长榜）；引导精简；今日页新增「重要日程」优先卡（最近一个、进行中进度、日历星标标记）；每日英语新闻移到今日并高亮 3–6 个重点生词；课表与考试入口移到日历；天气城市去重 + 自动定位 + 三卡等高。网页版本号同步。'],
  ['v2.8.1','2026-12-28','安卓端界面精简：零散入口合并为「我的 → 小工具」宫格（远控互传 / 课表考试 / 习惯日历 / 日记本 / 桌面组件 / 英语背诵 / 英语新闻 / 矩阵化简器 / 悬浮译），专注页与设置页去重，今日页今日安排提前、天气与健康移到事项之后。网页版本号同步。'],
  ['v2.8.0','2026-12-28','安卓端双端文件互传：两台设备同一配对码、同一 Wi-Fi / 热点或蓝牙，互传照片、视频、文档（独立文件通道 47812 / 蓝牙 ZhaoxiFile，2 GB 上限、定长二进制、SHA-256 校验），来源仿打印店：手机相册、手机文档、微信文件 / 相册、QQ 文件 / 相册，以及微信 / QQ / WPS「分享 → 朝夕」缓存队列。同时加固华为平板作控制端时被控手机没反应：控制指令优先队列、move 单槽合并节流、心跳超时提示、横屏统一缩放、外接鼠标滚轮。网页版本号同步。'],
  ['v2.7.9','2026-12-27','安卓端配置向导：自动识别手机系统（HyperOS / HarmonyOS / ColorOS / OriginOS / MagicOS / One UI / 原生），权限与 AI 接口、MCP 配置做成清单；点一步自动跳到对应设置页并浮出可拖动的引导卡，写清该点哪里，开启后自动识别并返回。网页版本号同步。'],
  ['v2.7.8','2026-12-27','安卓端触控板对齐联想笔记本：长按 = 按住不放，按住后继续移动即拖动（图标 / 滑块 / 文字被按住拖走，抬手才松开）；单指点击单击、双击双击；双指轻点右键、双指上下左右滑对应方向滑动、双指捏合放大缩小；三指上滑多任务后台、三指下滑返回桌面。网页版本号同步。'],
  ['v2.7.7','2026-12-27','安卓端手机远控修复与多指触控板：修好控制端连接成功却操作不了被控端的问题（改为后台写线程发送 + 逐条回执，对方锁屏 / 无障碍被关 / 手势被取消会直接提示）；连接期间被控端保持亮屏、息屏自动唤醒；触控板新增双指轻点右键、双指滑动滚动、双指捏合缩放、三指轻点 / 上滑多任务 / 下滑桌面 / 左滑返回 / 右滑通知栏。网页版本号同步。'],
  ['v2.7.6','2026-12-27','安卓端：课表与考试接入日历与今天（月历 / 周条圆点、当天议程卡片按时间排序），新增「我的 → 手机远控」——同一 Wi-Fi / 热点 / 蓝牙下两台手机互控：翻页笔（上一页 / 下一页）、触控板移动光标与点击、返回 / 桌面。网页版日历本来就已显示当天课表；这版的网页端更新为版本号同步。'],
  ['v2.7.5','2026-12-28','安卓拍照识别升级为整页版面分析：先放大与自动转正（倾斜校正），整页横拍/倒拍自动翻正；一页多张准考证按空白切分分别识别；科目/时间/地点/座位表头按列还原多场考试；支持竖表/转置课表。网页端口语化拆解与 2.7.4 相同。'],
  ['v2.7.4','2026-12-27','口语化一句话拆解更聪明了：能听懂「今天晚上5点~6点有一场这个物理考试，帮我记一下」不再把「帮我记一下」当成任务；「明天，后天是放假的」不生成待办；「10月1日到10月4日每天上午4点有一场比赛」自动展开成 4 天；「11月底的一个星期之内。我要出去旅游」识别成 7 天行程并带到备注；「…看电影大概。8点~9点」跨句补上时间并沿用晚上时段。'],
  ['v2.7.3','2026-12-26','新增「账号与排行榜」：在「我的」页用邮箱 + 密码注册 / 登录（注册和忘记密码都会往邮箱发验证码）；累计获得的工分和使用朝夕的时长会自动同步到云端，可在「工分榜」「使用时长榜」看排名（只显示昵称，不显示邮箱）；工分按累计获得计算，花掉不影响排名。'],
  ['v2.7.2','2026-12-25','每日英语新闻改为内置短文（不再依赖外链）：滑到文末并点生词看翻译，自动打卡 +5 工分，不需要点按钮；复习单词完成一轮自动 +2（每日 3 次）。深色模式全部卡片改跟随主题，修掉完成事项/新闻卡的硬编码浅色；全站文字对比度复检；提示音加大音量并可在设置试听；功能导览改为小朝带路的圈选式引导，逐步指到真实控件。'],
  ['v2.7.1','2026-12-25','首次使用新增「功能导览」：用普通学生能看懂的话讲清朝夕能做什么、各个功能藏在哪，并专门解释「手机 AI 助手 + MCP」是什么、怎么 3 步开启；看完可以直接选择「去设置开启」并自动定位到 MCP 那一栏，也可以选「以后再说」，设置里随时能再看。'],
  ['v2.7.0','2026-12-25','小镇可玩性大升级：食堂吃饭「咬—嚼—咽—消化」动画、食堂后厨帮工洗盘子赚工分、广场套圈小游戏；钓鱼改为区间随时间收窄的连点稳线。日记本改成翻开的书页外观（可预览成纸上日记、打印/导出 HTML）。任务详情去掉原始表达、可拍照/上传作业附件并交给 AI 助手解答或做计划；专注时长可从今日任务一键推算。学习工具移到「我的」、每日英语新闻放进「专注」，读新闻/复习单词可领工分；设置新增音效开关；MCP 改为自动增量同步；天气加入纽约/伦敦等常用国外城市；周概览跟手滑动重做。'],
  ['v2.6.0','2026-12-25','小镇生活 2.0：所有摆件都能互动——树下捡香菇/花坛摘野花、木工坊边角料/陶窑陶土/织造坊线团/巧工阁齿轮；集市菜摊粮肉铺买食材；9 道菜谱（番茄炒蛋、红烧鸡腿饭、红烧肉盖饭、阳春面、蛋炒饭、紫菜蛋花汤、香菇豆腐汤、清炒时蔬、鲫鱼汤）自己下锅；食堂 6 道菜、咖啡馆 5 种饮品点单；背包里吃东西（饱腹度、会掉、低于 25% 专注工分 ×0.8）；新增「日记本」：每天一页 + 心情 + 自动统计。'],
  ['v2.5.4','2026-12-25','今天页做减法：删掉单独的「近一星期安排」，点周概览任意一天就在下方看当天安排；周概览改为跟手拖动 + 切周滑入动画，卡顿感去掉；新增「智能排期」入口。设置去掉「AI 智能体联动 · 连接自检」；手机日历改为订阅地址自动同步（.ics 下载只作备用）。'],
  ['v2.5.3','2026-12-24','网页版对齐手机端：欢迎/建档阶段不再显示点了没反应的侧栏导航，建档可一键跳过直接进入；默认城市改为北京。新增「AI 智能体 · MCP 日程同步」：小爱等 AI Agent 通过 MCP 服务读写日程，网页版一键拉取/推送/自动同步，双向一致。'],
  ['v2.5.2','2026-12-24','小朝引导改为真动效（聚光孔平滑移动 + 呼吸光环 + 手指点按指示）；喝水加 4 秒冷却与 +250 上浮反馈，进度条平滑增长；学习工具改为可折叠；解析器按「时间节点 + 事件」重构：同一时间段可挂多个任务、口水词/量词进词库、「要开实验室组会→实验室组会」。'],
  ['v2.5.1','2026-12-24','安卓端同步 v2.4/v2.5 全部能力：国外城市天气、周概览滑动与近一周安排、健康饮水、小镇室内咖啡馆/食堂、同场玩家、小朝图像化互动与一次性补选形象、高亮引导、词库拆句修复、导出 .ics 到手机日历、AI 联动自检；版本号改为小步递增。'],
  ['v2.4.0','2026-12-24','天气支持国外城市（自动时区 + 结果列表选择）；今天页周概览可左右滑切周、过去日期浅灰可读；新增「近一星期安排」；健康与饮水（手表/手环体征 + 喝水提醒）；设置内新增更新日志与功能说明、AI 智能体联动自检；小镇新增菜畦采摘与喷泉许愿。'],
  ['v2.3.0','2026-12-24','小镇配色固定青草镇；小朝形象注册时选一次即锁定；新用户必填昵称/兴趣多选/隐私同意；智能拆解扩展 12 类事件；公告栏与场所面板可交互；专注页只保留一个横屏入口。'],
  ['v2.2.0','2026-12-24','跨端世界状态同步：小镇/小朝/互动记录在各端一致；小朝 5 形态养成；/api/world 房间通道。'],
  ['v2.1.1','2026-12-24','设备识别 + iPhone 主屏幕安装引导 + 自动检查更新。'],
  ['v2.1.0','2026-12-24','小镇 600×360 + 真实昼夜与天气同步；回家做菜、谈恋爱、给爸妈打电话；双钓鱼玩法；课表避让排期；清空动画。']
];
const FEATURES=[
  ['智能拆解',[['一句话拆成多项','按逗号/然后/分号等切分，逐项判断日期、时间、类型与标题；闲聊句自动丢弃。'],['12+ 类事件','作业 / 考试 / 会议 / 任务，以及旅游、聚餐、电影、健身、购物、看病、纪念日、搬家维修、做饭烘焙、宠物、约会社交、通勤接送。'],['时间语义','凌晨 0–4 点说「明天」按今天算；只有时段（如「晚上」）会标为模糊时间并提示补具体几点。'],['标题清洗','去口水词、量词、标点；「给妈妈过生日→妈妈生日」「在家烘焙蛋糕→烘焙蛋糕」；作业标题最多 18 字。']]],
  ['像素小镇',[['点地面只走路','小窗里点击地面仅行走、点居民直接聊天；所有互动在「横屏游玩」里（摇杆 + 互动键）。'],['可交互设施','公告栏弹出木板公告栏面板（居民动态可点进聊天 / 新鲜事 / 今日委托）；咖啡馆、食堂、图书馆、长椅、花圃、菜畦、喷泉、池塘都可互动。'],['居民','8 位居民按真实时间日程生活，有记忆、反思、好感、送礼、同行、恋爱；在宿舍时不再出现在街上。'],['皮肤规则','小镇配色固定为青草镇；小朝形象只在注册时选一次。']]],
  ['专注与一起专注',[['开始专注','选时长 → 确认 → 3 秒预备 → 倒计时；离开页面会记录中断。'],['一起专注','同一 WiFi 下开房/加入，共享世界状态（小镇 / 小朝 / 互动记录）。']]],
  ['小朝',[['形象与成长','5 种形象注册时选定；签到 +15、专注每分钟 +1、喂食 +20、每日首次抚摸 +8，5 个成长阶段。'],['喂养','5 工分/次、每日 3 次；可改名（≤8 字）。']]],
  ['天气与城市',[['支持国外城市','搜索框可输入 Paris / Tokyo / New York 等，结果列表显示所属国家；天气按城市当地时区取数。'],['体感三栏','穿搭 / 带伞 / 坐垫返潮。']]],
  ['健康与饮水',[['体征来源','Android 检测蓝牙手环/手表；网页版支持 Web Bluetooth 扫描心率设备，或手动填写步数/睡眠/心率/体重。'],['喝水提醒','开启后按设定间隔（30/60/90 分钟）弹通知或页内提示，并记录每日饮水。'],['规划参考','睡眠不足、步数偏少、静息心率偏高会改变今日建议。']]],
  ['AI 智能体 · MCP 联动',[['入口','手机 AI Agent（小爱同学等）在「MCP 服务」里添加朝夕的地址；不用特地提朝夕，说「记到日历 / 安排一下」就会写入。'],['二次处理','parse_schedule 先拆出草案 → AI 润色 → add_events 写回；不需要润色就直接 add_schedule 一步写入。'],['同步','网页版 / 安卓设置里可拉取 / 推送 / 自动同步；手机系统日历用订阅地址自动更新（不用导出文件）。']]],
  ['数据与同步',[['本地优先','数据存本机 localStorage / SharedPreferences，换机用导出 / 导入 JSON。'],['跨端同步','一起专注房间共享世界状态；设备标识用于区分设备。']]]
];
function openWhatsNew(){
  openModal(`<h3>${t('更新日志与功能说明','What’s new & feature guide')}</h3><div class="msub">${t('当前 v'+APP_VERSION+' · 每个版本的更新点与各功能怎么用都在这里。','Current v'+APP_VERSION+' — release notes and how each feature works.')}</div>
    <div class="wn-sec">${t('功能说明','Feature guide')}</div>
    ${FEATURES.map(f=>`<details class="wn-feat"><summary>${esc(f[0])}</summary>${f[1].map(x=>`<div class="wn-row"><b>${esc(x[0])}</b><p>${esc(x[1])}</p></div>`).join('')}</details>`).join('')}
    <div class="wn-sec">${t('更新日志','Release notes')}</div>
    ${WHATSNEW.map(v=>`<div class="wn-ver"><b>${esc(v[0])} <small>${esc(v[1])}</small></b><p>${esc(v[2])}</p></div>`).join('')}
    <div class="foot"><button class="btn soft" data-act="closeModal" type="button">${t('关闭','Close')}</button></div>`);
}
function wishFountain(){
  const ag=ensureAgents(); if(!ag) return;
  const r=ag.wish(Date.now());
  if(r.ok){ petGain(6,'wish'); save(); }
  toast(t(r.zh,r.en)); render();
}

/* ---------- 天气 ---------- */
function weatherInner(){
  const w=UI.weather;
  if(!w||!w.data||!w.data.cushion) return `<div class="top"><div class="city">${esc(cityLabel(S.city))}</div><button class="pill" style="background:var(--deep);color:var(--ink2)" data-act="chooseCity" type="button">${UI.weatherLoading?t('正在获取…','Loading…'):t('还没加载 · 换城市','Not loaded · change city')}</button><div style="margin-left:auto"><button class="btn sm soft" data-act="loadWeather">${t('获取天气','Load weather')}</button></div></div>`;
  const d=w.data; const lv=d.cushion.level;
  const cCol=lv==='DRY'?'var(--teal)':(lv==='SLIGHT'?'var(--amber)':'var(--coral)');
  const uOk=d.adv.umbrellaNeeded!==undefined?d.adv.umbrellaNeeded:/带伞|umbrella/i.test(d.adv.umbrellaShort||'')&&!/不用|not/i.test(d.adv.umbrellaShort||'');
  return `<div class="top"><div class="temp" style="color:var(--teal-text)">${d.now.temp}°</div>
      <div><b style="font-size:13px">${weatherText(d.now.code)}</b><div class="city">${esc(cityLabel(S.city))} · ${d.today.min}° / ${d.today.max}° · ${t('体感','feels')} ${d.now.feels}°</div></div>
      <div class="pill" style="background:var(--coral-soft);color:var(--coral);cursor:pointer" data-act="chooseCity">${t('换城市','Change city')}</div></div>
    <div class="wx-verdicts">
      <div class="wx-v"><small>${t('穿搭','Outfit')}</small><b>${esc(d.adv.headline)}</b></div>
      <div class="wx-v"><small>${t('带伞','Umbrella')}</small><b style="color:${uOk?'var(--coral)':'var(--teal)'}">${esc(d.adv.umbrellaShort)}</b></div>
      <div class="wx-v"><small>${t('坐垫','Cushion')}</small><b style="color:${cCol}">${esc(d.cushion.title)}</b></div>
    </div>`;
}
function weatherKind(code){ if((code>=71&&code<=77)||code===85||code===86) return 'snow'; if((code>=51&&code<=67)||(code>=80&&code<=82)||code>=95) return 'rain'; return 'clear'; }
function syncTownWeather(){ if(town){ const c=UI.weather&&UI.weather.data?UI.weather.data.now.code:null; town.setWeather(c==null?'clear':weatherKind(c)); town.setSkin(S.townSkin||'meadow'); } }
function weatherText(code){
  const m=[[0,['晴','Clear']],[1,['晴间少云','Mostly clear']],[2,['多云','Partly cloudy']],[3,['阴','Overcast']],[48,['雾','Fog']],[57,['毛毛雨','Drizzle']],[67,['雨','Rain']],[77,['雪','Snow']],[82,['阵雨','Showers']],[86,['阵雪','Snow showers']],[99,['雷雨','Thunderstorm']]];
  for(const [max,v] of m){ if(code<=max) return t(v[0],v[1]); } return t('未知','Unknown');
}
async function fetchWeather(){
  UI.weatherLoading=true; renderWeatherBox();
  try{
    const {lat,lon}=S.city;
    const u=`https://api.open-meteo.com/v1/forecast?latitude=${lat}&longitude=${lon}&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m&hourly=temperature_2m,precipitation_probability,relative_humidity_2m,precipitation&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,uv_index_max&timezone=auto&forecast_days=3`;
    const r=await fetch(u); if(!r.ok) throw new Error('HTTP '+r.status); const j=await r.json();
    const cur=j.current, nowM=new Date();
    const now={temp:Math.round(cur.temperature_2m),feels:Math.round(cur.apparent_temperature),humidity:cur.relative_humidity_2m,wind:Math.round(cur.wind_speed_10m),code:cur.weather_code};
    const today={min:Math.round(j.daily.temperature_2m_min[0]),max:Math.round(j.daily.temperature_2m_max[0]),code:j.daily.weather_code[0],rainProb:j.daily.precipitation_probability_max[0]||0,uv:Math.round(j.daily.uv_index_max[0]||0)};
    const tomorrow=j.daily.time.length>1?{min:Math.round(j.daily.temperature_2m_min[1]),max:Math.round(j.daily.temperature_2m_max[1])}:null;
    // 逐小时：从当前小时起每 2 小时取一点，固定 8 个
    // 城市可能在国外：时间一律用 Open-Meteo 返回的城市当地时间（timezone=auto），不用设备时区
    const times=j.hourly.time; const tNow=String(cur.time||'').slice(0,13)+':00';
    let si=times.findIndex(x=>x>=tNow); if(si<0)si=0; const hours=[];
    for(let i=si;i<times.length&&hours.length<8;i+=2) hours.push({t:times[i].slice(11,16),v:Math.round(j.hourly.temperature_2m[i])});
    // 当天最大湿度与累计降水
    let maxHum=now.humidity, precip=0;
    for(let i=0;i<times.length;i++){ if(!times[i].startsWith(j.daily.time[0]))continue; maxHum=Math.max(maxHum,j.hourly.relative_humidity_2m[i]||0); precip+=Math.max(0,j.hourly.precipitation[i]||0); }
    if(precip===0 && ((now.code>=51&&now.code<=67)||now.code>=80)) precip=0.3;
    const rainy=now.code>=51&&now.code<=82||now.code>=95, rainyNow=now.code>=51&&now.code<=67||now.code>=80;
    let rainWindow=null; for(let i=si;i<Math.min(times.length,si+24);i++){ if((j.hourly.precipitation_probability[i]||0)>=55){ rainWindow=times[i].slice(11,13)+':00'; break; } }
    const dew=dewPointOf(now.temp,now.humidity);
    const spread=Math.max(0,now.temp-dew);
    // 穿搭
    let headline;
    if(now.feels>=30) headline=t('短袖短裤，尽量待在阴凉处','T-shirt and shorts — stay in the shade');
    else if(now.feels>=26) headline=t('短袖 + 薄长裤，透气为主','T-shirt and light trousers — keep it airy');
    else if(now.feels>=22) headline=t('长袖 T 恤或薄衬衫','Long-sleeve tee or light shirt');
    else if(now.feels>=18) headline=t('薄外套 + 长袖，早晚加一件','Light jacket over long sleeves');
    else if(now.feels>=14) headline=t('夹克或针织衫，里面配长袖','Jacket or knit over a long-sleeve top');
    else if(now.feels>=10) headline=t('厚外套 + 毛衣，注意脖子保暖','Warm coat and sweater — keep your neck warm');
    else if(now.feels>=5) headline=t('棉服或大衣，加围巾','Padded coat or overcoat, add a scarf');
    else if(now.feels>=0) headline=t('羽绒服 + 保暖内衣','Down jacket and thermal base layer');
    else headline=t('厚羽绒 + 帽子手套，减少户外停留','Heavy down, hat and gloves — limit time outside');
    let umbrellaShort, umbrella;
    if(rainyNow){ umbrellaShort=t('带伞','Umbrella'); umbrella=t('正在下雨，出门带伞','Raining now — take an umbrella'); }
    else if(rainWindow){ umbrellaShort=t('带伞','Umbrella'); umbrella=t(`${rainWindow} 前后有雨，带伞`,`Rain around ${rainWindow} — take an umbrella`); }
    else if(today.rainProb>=45){ umbrellaShort=t('带伞','Umbrella'); umbrella=t(`降水概率 ${today.rainProb}%，建议带伞`,`${today.rainProb}% chance of rain — umbrella advised`); }
    else if(today.rainProb>=25){ umbrellaShort=t('可不带','Optional'); umbrella=t(`降水概率 ${today.rainProb}%，可以不带`,`${today.rainProb}% chance — umbrella optional`); }
    else { umbrellaShort=t('不用伞','No umbrella'); umbrella=t('今天基本不会下雨','Little chance of rain today'); }
    const tips=[]; const diff=today.max-today.min;
    if(diff>=8) tips.push(t(`昼夜温差 ${diff}°，早晚各加一件，别只穿一层`,`Day-night swing ${diff}° — add a layer morning and night`));
    else if(diff>=5) tips.push(t(`温差 ${diff}°，备一件薄外套`,`Swing of ${diff}° — bring a light jacket`));
    if(now.wind>=20) tips.push(t(`风速 ${now.wind} km/h，体感会比温度更冷`,`Wind ${now.wind} km/h — feels colder`));
    if(now.humidity>=80) tips.push(t(`湿度 ${now.humidity}%，衣服选速干材质更舒服`,`Humidity ${now.humidity}% — quick-dry fabric feels better`));
    if(today.uv>=6) tips.push(t(`紫外线指数 ${today.uv}，中午尽量避开直晒`,`UV index ${today.uv} — avoid direct sun at noon`));
    if(tomorrow){ const dl=tomorrow.max-today.max; if(dl<=-4) tips.push(t(`明天最高 ${tomorrow.max}°，比今天低 ${-dl}°，提前把厚衣服拿出来`,`Tomorrow high ${tomorrow.max}° — ${-dl}° lower, get warm clothes out`)); else if(dl>=4) tips.push(t(`明天最高 ${tomorrow.max}°，比今天高 ${dl}°，可以换薄一点`,`Tomorrow high ${tomorrow.max}° — ${dl}° higher, lighter clothes`)); }
    if(!tips.length) tips.push(t('温度和湿度都比较平稳，按平时穿就好','Temperature and humidity are steady — dress as usual'));
    // 坐垫返潮
    let score=0; score+=maxHum>=88?35:maxHum>=80?26:maxHum>=72?16:maxHum>=65?8:0; score+=spread<=2?30:spread<=4?20:spread<=6?10:0; score+=today.rainProb>=70?25:today.rainProb>=45?15:today.rainProb>=25?6:0; score+=precip>=5?20:precip>=0.5?12:precip>0?5:0; if(rainyNow)score+=10; if(now.code===45||now.code===48)score+=10; score=clamp(score,0,100);
    const level=score>=55?'DAMP':score>=30?'SLIGHT':'DRY';
    const cushion={level,hum:maxHum,dew,spread,title:level==='DAMP'?t('坐垫会返潮','Likely damp'):level==='SLIGHT'?t('坐垫有点潮','A bit damp'):t('坐垫干爽','Dry'),advice:level==='DAMP'?t('起来后翻面晾一会，别贴墙放；有除湿机就开 1 小时','Flip it to air after getting up; run a dehumidifier for an hour if you have one'):level==='SLIGHT'?t('不用特意处理，离开自习室时把坐垫立起来','No special care needed — stand the cushion up when you leave'):t('放心用，不用管它','Relax — nothing to do')};
    const data={now,today,tomorrow,hours,hoursMin:Math.min(...hours.map(h=>h.v)),hoursMax:Math.max(...hours.map(h=>h.v)),adv:{headline,umbrellaShort,umbrella,tips},cushion};
    UI.weather={ts:Date.now(),data}; UI.weatherLoading=false; save(); syncTownWeather();
    renderWeatherBox();
  }catch(e){ UI.weatherLoading=false; if(UI.weather){UI.weather=null;} renderWeatherBox(); toast(t('天气获取失败，点「获取天气」重试','Weather failed — tap Load weather to retry')); }
}
function dewPointOf(tempC,rh){const a=17.62,b=243.12; const g=Math.log(clamp(rh,1,100)/100)+(a*tempC)/(b+tempC); return Math.round((b*g)/(a-g));}
function renderWeatherBox(){const el=$('#weatherBox'); if(el) el.innerHTML=weatherInner();}
function loadWeatherIfNeeded(){ const w=UI.weather; if(w&&Date.now()-w.ts<30*60*1000){renderWeatherBox();return;} if(!UI.weatherLoading) fetchWeather(); }
const CITY_PRESETS=[
  {name:'纽约',en:'New York',country:'美国',countryEn:'United States',countryCode:'US',admin1:'纽约州',timezone:'America/New_York',lat:40.7128,lon:-74.0060},
  {name:'伦敦',en:'London',country:'英国',countryEn:'United Kingdom',countryCode:'GB',admin1:'英格兰',timezone:'Europe/London',lat:51.5074,lon:-0.1278},
  {name:'东京',en:'Tokyo',country:'日本',countryEn:'Japan',countryCode:'JP',admin1:'东京都',timezone:'Asia/Tokyo',lat:35.6762,lon:139.6503},
  {name:'巴黎',en:'Paris',country:'法国',countryEn:'France',countryCode:'FR',admin1:'法兰西岛',timezone:'Europe/Paris',lat:48.8566,lon:2.3522},
  {name:'新加坡',en:'Singapore',country:'新加坡',countryEn:'Singapore',countryCode:'SG',admin1:'',timezone:'Asia/Singapore',lat:1.3521,lon:103.8198},
  {name:'悉尼',en:'Sydney',country:'澳大利亚',countryEn:'Australia',countryCode:'AU',admin1:'新南威尔士',timezone:'Australia/Sydney',lat:-33.8688,lon:151.2093},
  {name:'洛杉矶',en:'Los Angeles',country:'美国',countryEn:'United States',countryCode:'US',admin1:'加利福尼亚',timezone:'America/Los_Angeles',lat:34.0522,lon:-118.2437},
  {name:'柏林',en:'Berlin',country:'德国',countryEn:'Germany',countryCode:'DE',admin1:'柏林',timezone:'Europe/Berlin',lat:52.52,lon:13.4050},
  {name:'莫斯科',en:'Moscow',country:'俄罗斯',countryEn:'Russia',countryCode:'RU',admin1:'莫斯科',timezone:'Europe/Moscow',lat:55.7558,lon:37.6173},
  {name:'首尔',en:'Seoul',country:'韩国',countryEn:'South Korea',countryCode:'KR',admin1:'首尔',timezone:'Asia/Seoul',lat:37.5665,lon:126.9780},
  {name:'多伦多',en:'Toronto',country:'加拿大',countryEn:'Canada',countryCode:'CA',admin1:'安大略',timezone:'America/Toronto',lat:43.6532,lon:-79.3832},
  {name:'迪拜',en:'Dubai',country:'阿联酋',countryEn:'UAE',countryCode:'AE',admin1:'迪拜',timezone:'Asia/Dubai',lat:25.2048,lon:55.2708},
  {name:'北京',en:'Beijing',country:'中国',countryEn:'China',countryCode:'CN',admin1:'北京',timezone:'Asia/Shanghai',lat:39.9042,lon:116.4074},
  {name:'上海',en:'Shanghai',country:'中国',countryEn:'China',countryCode:'CN',admin1:'上海',timezone:'Asia/Shanghai',lat:31.2304,lon:121.4737},
  {name:'广州',en:'Guangzhou',country:'中国',countryEn:'China',countryCode:'CN',admin1:'广东',timezone:'Asia/Shanghai',lat:23.1291,lon:113.2644},
  {name:'南京',en:'Nanjing',country:'中国',countryEn:'China',countryCode:'CN',admin1:'江苏',timezone:'Asia/Shanghai',lat:32.0603,lon:118.7969},
  {name:'杭州',en:'Hangzhou',country:'中国',countryEn:'China',countryCode:'CN',admin1:'浙江',timezone:'Asia/Shanghai',lat:30.2741,lon:120.1551},
  {name:'成都',en:'Chengdu',country:'中国',countryEn:'China',countryCode:'CN',admin1:'四川',timezone:'Asia/Shanghai',lat:30.5728,lon:104.0668},
  {name:'武汉',en:'Wuhan',country:'中国',countryEn:'China',countryCode:'CN',admin1:'湖北',timezone:'Asia/Shanghai',lat:30.5928,lon:114.3055},
  {name:'西安',en:'Xi\'an',country:'中国',countryEn:'China',countryCode:'CN',admin1:'陕西',timezone:'Asia/Shanghai',lat:34.3416,lon:108.9398}
];
function pickCityPreset(i){
  const c=CITY_PRESETS[parseInt(i,10)]; if(!c) return;
  S.city=Object.assign({},c); save(); UI.weather=null; closeModal(); fetchWeather();
  toast(t('已切换到 '+c.name+' · '+c.country,'Switched to '+c.en+' · '+(c.countryEn||c.country)));
}
async function chooseCity(){
  UI.cityResults=null;
  openModal(`<h3>${t('选择城市（支持国内外）','Choose city (worldwide)')}</h3><div class="msub">${t('输入中文、拼音或英文城市名（如 北京 / Paris / Tokyo / New York），用 Open-Meteo 地理编码定位；国外城市按当地时区取天气。','Type a Chinese, pinyin or English city name (Huai\'an / Paris / Tokyo / New York); foreign cities use their own local time zone.')}</div>
    <div class="search-row"><input id="cityInput" placeholder="${t('例如 北京、南京、New York、London','e.g. Beijing, Nanjing, New York, London')}" value="${esc(S.city.name)}"><button class="btn sm" data-act="searchCity" type="button">${t('搜索','Search')}</button></div>
    <div class="chips" style="margin-top:8px">${CITY_PRESETS.map((c,i)=>`<button class="chip" data-act="pickCityPreset" data-arg="${i}" type="button">${esc(S.lang==='en'?c.en:c.name)}${c.countryCode!=='CN'?' · '+esc(S.lang==='en'?c.countryEn:c.country):''}</button>`).join('')}</div>
    <div id="cityResults"></div>
    <div class="info-line">${t('当前：','Now: ')}<b>${esc(cityLabel(S.city))}</b> · ${Number(S.city.lat).toFixed(2)}, ${Number(S.city.lon).toFixed(2)}${S.city.timezone?' · '+esc(S.city.timezone):''}</div>
    <div class="foot"><button class="btn soft" data-act="closeModal" type="button">${t('取消','Cancel')}</button></div>`);
}
async function searchCity(){
  const q=($('#cityInput')?.value||'').trim(); if(!q) return;
  const box=$('#cityResults'); if(box) box.innerHTML=`<div class="info-line">${t('正在搜索…','Searching…')}</div>`;
  try{
    const r=await fetch(`https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(q)}&count=6&language=${S.lang==='en'?'en':'zh'}&format=json`);
    const j=await r.json(); const arr=(j.results||[]);
    UI.cityResults=arr;
    if(!arr.length){ if(box) box.innerHTML=`<div class="empty">${t('没有找到这个城市，换个写法（中文 / 英文 / 拼音）试试','City not found — try another spelling (Chinese / English / pinyin)')}</div>`; return; }
    if(box) box.innerHTML=arr.map((c,i)=>`<button class="city-row" data-act="pickCity" data-arg="${i}" type="button"><span class="cr-flag">${(c.country_code&&c.country_code!=='CN')?'🌍':'🏙'}</span><span class="cr-main"><b>${esc(c.name)}</b><small>${esc([c.admin1,c.country].filter(Boolean).join(' · '))}</small></span><span class="cr-coord">${Number(c.latitude).toFixed(1)}, ${Number(c.longitude).toFixed(1)}</span></button>`).join('');
  }catch(e){ if(box) box.innerHTML=`<div class="empty">${t('搜索失败，检查网络后重试','Search failed — check your network')}</div>`; }
}
function pickCity(i){
  const arr=UI.cityResults||[]; const c=arr[parseInt(i,10)]; if(!c) return;
  S.city={name:c.name, en:c.name, country:c.country||'', countryCode:c.country_code||c.country||'', admin1:c.admin1||'', timezone:c.timezone||'', lat:c.latitude, lon:c.longitude};
  save(); UI.weather=null; closeModal(); fetchWeather();
  toast(t('已切换到 '+c.name+(c.country?' · '+c.country:''),'Switched to '+c.name+(c.country?' · '+c.country:'')));
}

/* ============================== 智能拆解 Capture ============================== */
function renderCapture(){
  const res=UI.captureResults;
  const ex=t('今天晚上我需要在12点之前把物理作业完成，然后明天，后天没什么事，然后大后天的话需要开一个物理组会，然后这周天的下午7点~9点有一场考试',
    'Tonight I must finish physics homework before 12, tomorrow and the day after are free, I need a physics group meeting in three days, and there is an exam this Sunday 7–9 pm');
  let html=`<div class="page-head"><div><h1>${t('智能拆解','Smart Capture')}</h1><p>${t('一句话 → 作业 / 考试 / 会议 / 任务；时间、对象和 section 自动就位。','One sentence → homework / exams / meetings / tasks; time, object and section fall into place.')}</p></div><div class="right"><button class="icon-btn light" data-act="tab" data-arg="today">✕</button></div></div>
  <section class="card">
    <div class="info-line" style="margin-bottom:9px;padding:9px 10px;border-radius:10px;background:rgba(14,155,130,.1)">${t('任务：做完手动勾选确认（如交作业）；进程：从几点到几点的一段时间（如组会、考试时段），到点自动结束、不做勾选。准考证照片/PDF 请在 Android App「课表考试」扫描，会标清「从几点到几点」。','Tasks are checked off when done; processes have a time span and end automatically. Ticket OCR is in the Android app.')}</div>
    <textarea class="field" id="captureInput" placeholder="${t('比如：今天晚上我需要在12点之前把物理作业完成，然后大后天需要开一个物理组会，这周天下午7点~9点有一场考试…','e.g. Tonight I must finish physics homework before 12, a physics group meeting in three days, an exam Sunday 7–9 pm…')}">${esc(UI.captureText)}</textarea>
    <div class="info-line">${t('全程本地解析，不上传原文；点「填入示例」可直接试上面这件事。','Parsed locally — nothing uploaded. Tap Fill example to try the sentence above.')}</div>
    <div style="display:flex;gap:8px;margin-top:10px;flex-wrap:wrap">
      <button class="btn soft sm" data-act="fillExample">${t('填入示例','Fill example')}</button>
      <button class="btn soft sm" data-act="clearCapture">${t('清空','Clear')}</button>
      <button class="btn lime sm" style="margin-left:auto" data-act="parseCapture">✨ ${t('开始拆解','Break it down')}</button>
    </div>
  </section>`;
  if(res){
    html+=`<div class="sec-title">${t('拆解结果','Results')} <small>${t(`共 ${res.length} 项 · 可删掉不要的再确认`,`${res.length} items · remove any you don't need`)}</small><span class="bar"></span></div>`;
    if(!res.length) html+=`<div class="empty"><b>${t('没有识别到待办','No to-dos found')}</b>${t('换一句更具体的话试试，比如「明天下午3点开组会」。','Try a more concrete sentence, e.g. "group meeting tomorrow at 3 pm".')}</div>`;
    res.forEach((x,i)=>{
      const m=TYPE_META[x.type]||TYPE_META.task;
      html+=`<div class="card" style="padding:13px">
        <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap"><span class="chip on" style="background:${m.soft};color:${m.color}">${m.icon} ${typeLabel(x.type)}</span><button class="chip" data-act="toggleCaptureKind" data-arg="${i}" title="点击切换任务/进程">${isProcessItem(x)?'⏱ 进程 · 到点自动结束':'✅ 任务 · 做完勾选'}</button>
          <b style="font-size:15px;flex:1;min-width:120px">${esc(x.title)}</b><button class="btn ghost sm" data-act="dropResult" data-arg="${i}">✕</button></div>
        <div class="t-meta" style="margin-top:7px;color:${x.needsTime?'var(--coral)':'var(--ink2)'}">📅 ${esc(dateLong(x.date))} ${x.time?'· 🕒 '+esc(timeLabel(x)):''} ${x.needsTime?'· '+t('待补时间','Time TBD'):''}</div>
        ${isProcessItem(x)&&x.time?`<div class="info-line" style="color:var(--teal)">${t(`从 ${x.time} 到 ${procEndLabel(x)||'默认时长后'} · 到点自动结束，无需勾选`, `From ${x.time} to ${procEndLabel(x)} · ends automatically`)}</div>`:''}
        <div class="info-line">${x.rawSegment?'「'+esc(x.rawSegment)+'」':''} ${x.type==='exam'&&x.note?'· '+esc(noteText(x.note)):''}</div>
        ${x.note?`<div class="info-line" style="color:${x.needsTime?'var(--coral)':'var(--amber)'}">⚠ ${esc(noteText(x.note))}${x.needsTime?' · '+t('添加后可在日历里点开事项补充时间','Open it in Calendar to add the time'):''}</div>`:''}
      </div>`;
    });
    if(res.length) html+=`<div style="display:flex;gap:8px;margin:4px 0 12px"><button class="btn soft" style="flex:1" data-act="parseCapture">${t('重新拆解','Parse again')}</button><button class="btn lime" style="flex:2" data-act="commitCapture">${t(`确认添加 ${res.length} 项到日程`,`Add ${res.length} item(s) to schedule`)}</button></div>`;
  }
  html+=`<div class="card flat"><b style="font-size:13px">${t('拆解规则（与 Android v1.2 相同）','How it parses (same as Android v1.2)')}</b><div class="info-line">${t('· 「晚上12点之前」→ 今天 23:59 截止；标题只留「物理作业」\n· 「明天，后天没什么事」→ 直接跳过，不会生成无事事项\n· 「大后天开一个物理组会」→ 会议 section，标题「物理组会」；没写时间就留空并提示补充\n· 「这周天下午7点~9点有一场考试」→ 考试 section，19:00–21:00\n· 作业 / 考试 / 会议 / 任务 分别进入各自 section','· "Before midnight tonight" → due today 23:59; title becomes just "physics homework"\n· "tomorrow and the day after are free" → skipped, never becomes a task\n· "physics group meeting in three days" → Meetings section, titled "physics group meeting"; no invented time, prompts you to add it\n· "exam this Sunday 7–9 pm" → Exams section, 19:00–21:00\n· Homework / Exams / Meetings / Tasks each land in their own section')}</div></div>`;
  return html;
}
function doParse(){
  const text=($('#captureInput')?.value||'').trim(); UI.captureText=text;
  if(!text){toast(t('先写一句话','Write a sentence first'));return;}
  const res=P.parse(text);
  UI.captureResults=res;
  render();
  if(res.length) toast(t(`拆出 ${res.length} 项，看下面的 section`,`Parsed ${res.length} item(s) — check the sections`));
  else toast(t('这句话里没有发现待办','No to-do found in that sentence'));
}
function commitCapture(){
  const res=UI.captureResults||[]; if(!res.length)return;
  res.forEach(x=>{addTask(x);});
  UI.captureResults=null; UI.captureText='';
  const today=res.some(x=>x.date===todayIso());
  if(today){ UI.tab='today'; } else { UI.tab='calendar'; UI.selDate=res[0].date; UI.month=parseIso(res[0].date); UI.calSub='calendar'; }
  render(); toast(t(`已添加 ${res.length} 项到日程`,`Added ${res.length} item(s) to schedule`));
  res.forEach(x=>scheduleReminder(x));
}
function fillExample(){
  UI.captureText=S.lang==='en'
    ? '今天晚上我需要在12点之前把物理作业完成，然后明天，后天没什么事，然后大后天的话需要开一个物理组会，然后这周天的下午7点~9点有一场考试'
    : '今天晚上我需要在12点之前把物理作业完成，然后明天，后天没什么事，然后大后天的话需要开一个物理组会，然后这周天的下午7点~9点有一场考试';
  const ta=$('#captureInput'); if(ta) ta.value=UI.captureText;
}

/* ============================== 日历 + 记账 ============================== */
function monthKeyOf(d){return `${d.getFullYear()}-${pad(d.getMonth()+1)}`;}
function renderCalendar(){
  const today=new Date(), td=todayIso();
  const head=`<div class="page-head"><div><h1>${t('日历','Calendar')}</h1><p>${t('月历、议程与记账本 · 各自一个分区','Month view, agenda and ledger · each in its own tab')}</p></div>
    <div class="right">${UI.calSub==='calendar'&&UI.selDate!==td?`<button class="btn sm soft" data-act="goToday">${t('回到今天','Today')}</button>`:''}
    <button class="icon-btn" data-act="openHabits" title="${t('习惯日历','Habit calendar')}" aria-label="${t('习惯日历','Habit calendar')}">🗓</button></div></div>
    <div class="seg"><button class="${UI.calSub==='calendar'?'on':''}" data-act="calSub" data-arg="calendar"><span>🗓️<br><b>${t('日历','Calendar')}</b><small>${t('议程与月历','Agenda & month')}</small></span></button>
    <button class="${UI.calSub==='ledger'?'on':''}" data-act="calSub" data-arg="ledger"><span>💰<br><b>${t('记账','Ledger')}</b><small>${t('只记流水','Expense log')}</small></span></button></div>`;
  return head + (UI.calSub==='ledger'?renderLedger():renderAgenda());
}
function renderAgenda(){
  const today=new Date(), td=todayIso(), month=UI.month, sel=UI.selDate;
  const y=month.getFullYear(), m=month.getMonth();
  const first=new Date(y,m,1); const offset=(first.getDay()+6)%7; const start=addDays(first,-offset);
  const byDate={}; S.tasks.forEach(x=>{(byDate[x.date]=byDate[x.date]||[]).push(x);});
  const courseDays=new Set((S.courses||[]).map(c=>c.day));
  let cells='';
  for(let i=0;i<42;i++){ const d=addDays(start,i), ds=iso(d), inM=d.getMonth()===m; const list=byDate[ds]||[]; const typ=[...new Set(list.map(x=>x.type))].slice(0,3); const dots=typ.map(ty=>`<i style="background:${TYPE_META[ty].color}"></i>`).join('')+ (typ.length<3?'<i class="ghost"></i>'.repeat(3-typ.length):'')+(courseDays.has((d.getDay()+6)%7)?'<i class="c-dot" title="'+esc(t('有课','class'))+'"></i>':'');
    cells+=`<button class="day ${inM?'':'out'} ${ds===td?'today':''} ${ds===sel?'sel':''}" data-act="selDay" data-arg="${ds}"><span>${d.getDate()}</span><span class="dots">${dots}</span></button>`;
  }
  const weeks=(S.lang==='en'?['Mon','Tue','Wed','Thu','Fri','Sat','Sun']:['一','二','三','四','五','六','日']).map((w,i)=>`<div class="${i>=5?'we':''}">${w}</div>`).join('');
  const selList=sortTasks(byDate[sel]||[]);
  const overdue=S.tasks.filter(x=>!x.done && (x.date<td || (x.date===td && x.time && x.time<`${pad(today.getHours())}:${pad(today.getMinutes())}`))).length;
  const dayCourses=coursesOn(sel);
  const courseHtml=dayCourses.length?`<div class="course-list"><div class="info-line" style="margin:0 0 4px">${t('当天课表 · 排期会避开这些时间','Classes today · Auto plan avoids these')}</div>${dayCourses.map(c=>`<div class="course-row"><span class="course-time">${c.start}–${c.end}</span><span class="course-name">${esc(c.name)}</span></div>`).join('')}</div>`:'';
  let agenda=courseHtml;
  if(!selList.length) agenda=courseHtml+`<div class="empty"><b>${t('这一天没有安排','Nothing planned this day')}</b>${t('把一句话交给拆解台，时间、对象和类型会自动就位。','Send one sentence to Capture and time, object and type fall into place.')}<div style="margin-top:12px"><button class="btn" data-act="openCapture">${t('去拆解一件事','Capture something')}</button></div></div>`;
  else TYPE_ORDER.forEach(ty=>{const g=selList.filter(x=>x.type===ty); if(!g.length)return; const mm=TYPE_META[ty]; const done=g.filter(x=>x.done).length; agenda+=`<div class="sec-head"><span class="ico" style="background:${mm.soft};color:${mm.color}">${mm.icon}</span>${typeLabel(ty)} <small>${g.length} ${t('项','·')} ${done} ${t('已完成','done')}</small><span class="bar" style="flex:1;height:1px;background:var(--line)"></span></div>`+g.map(taskCard).join('');});
  return `<section class="card">
    <div class="cal-head"><div class="mon">${m+1}</div><div class="yr">${S.lang==='en'?'/ ':'/ '} ${y}</div><div class="nav"><button class="round" data-act="moveMonth" data-arg="-1">‹</button><button class="round" data-act="moveMonth" data-arg="1">›</button></div></div>
    <div style="display:grid;grid-template-columns:repeat(7,1fr);text-align:center">${weeks}</div>
    <div class="grid">${cells}</div></section>
  <div class="sec-title" style="margin-top:14px">${sel===td?t('今天','Today')+' · ':''}${dateLong(sel)}<small>${selList.length?t(`共 ${selList.length} 件 · 已完成 ${selList.filter(x=>x.done).length} 件`,`${selList.length} items · ${selList.filter(x=>x.done).length} done`):t('这一天还没有安排','Nothing yet')}</small><span class="bar"></span>
    <button class="btn sm soft" data-act="openCourses">📚 ${t('课表','Classes')}</button><button class="btn sm" data-act="smartPlan">✨ ${t('智能排期','Auto plan')}${overdue?` <span style="background:var(--coral);border-radius:99px;padding:1px 6px;font-size:10px">${overdue}</span>`:''}</button></div>
  ${agenda}`;
}
/* ---------- 课表（手动粘贴 / 模板） ---------- */
const WD_MAP={'一':0,'二':1,'三':2,'四':3,'五':4,'六':5,'日':6,'天':6};
const toMin=hm=>{ const p=String(hm||'').split(':'); return (parseInt(p[0],10)||0)*60+(parseInt(p[1],10)||0); };
const fmtMin=m=>pad(Math.floor(m/60))+':'+pad(m%60);
function parseCourses(text){
  const out=[]; const lines=String(text||'').split(/\r?\n/);
  lines.forEach((ln,idx)=>{
    const s0=ln.trim().replace(/[，,]/g,' ').replace(/\s+/g,' '); if(!s0) return;
    const m=/^(?:周|星期|礼拜)([一二三四五六日天])\s*(?:第?\s*(\d{1,2})(?::|：)?(\d{2})?\s*[-~—至到]\s*第?\s*(\d{1,2})(?::|：)?(\d{2})?|(\d{1,2})[:：](\d{2})\s*[-~—至到]\s*(\d{1,2})[:：](\d{2}))\s+(.+)$/.exec(s0);
    if(!m) return;
    const day=WD_MAP[m[1]]; let sh,sm,eh,em,name;
    if(m[6]!==undefined){ sh=+m[6]; sm=+m[7]; eh=+m[8]; em=+m[9]; name=m[10]; }
    else { sh=+m[2]; sm=m[3]!==undefined?+m[3]:0; eh=+m[4]; em=m[5]!==undefined?+m[5]:0; name=m[10]; }
    if(sh>eh||sh>23||eh>23||sm>59||em>59) return;
    out.push({id:'c'+idx+'-'+out.length,day,start:`${pad(sh)}:${pad(sm)}`,end:`${pad(eh)}:${pad(em)}`,name:name.trim().slice(0,20)});
  });
  return out;
}
function coursesText(){ return (S.courses||[]).map(c=>`周${'一二三四五六日'[c.day]} ${c.start}-${c.end} ${c.name}`).join('\n'); }
function coursesOn(dateIso){ const wd=(parseIso(dateIso).getDay()+6)%7; return (S.courses||[]).filter(c=>c.day===wd).slice().sort((a,b)=>a.start.localeCompare(b.start)); }
function openCourses(){
  const ex=t('周一 8:00-9:40 高等数学\n周一 10:00-11:40 大学英语\n周三 8:00-9:40 有机化学\n周三 14:00-15:40 生物化学实验\n周五 10:00-11:40 物理化学','Mon 8:00-9:40 Calculus\nMon 10:00-11:40 College English\nWed 8:00-9:40 Organic Chemistry\nWed 14:00-15:40 Biochem Lab\nFri 10:00-11:40 Physical Chemistry');
  openModal(`<h3>${t('课表 · 贴进日历','Timetable · add to calendar')}</h3><div class="msub">${t('每行一门课：星期 + 开始-结束 + 课程名（24 小时制）。保存后会显示在日历和当天议程里；「智能排期」给作业/复习找时间时会自动避开这些课。','One course per line: weekday + start-end + name (24-hour clock). Saved classes show in Calendar and the day agenda; Auto plan schedules homework around them.')}</div>
    <textarea class="field" id="courseInput" style="min-height:150px;line-height:1.85;font-size:12.5px" placeholder="${esc(ex)}">${esc(coursesText())}</textarea>
    <div class="chips" style="margin-top:8px"><button class="chip" data-act="courseExample">${t('填入示例','Fill example')}</button><button class="chip" data-act="courseClear">${t('清空课表','Clear timetable')}</button></div>
    <div class="info-line">${t('当前已存 ','Saved now ')}${(S.courses||[]).length} ${t('门课 · 只存在本机浏览器','courses · stored in this browser only')}</div>
    <div class="foot"><button class="btn soft" data-act="closeModal">${t('取消','Cancel')}</button><button class="btn" data-act="saveCourses">${t('保存课表','Save timetable')}</button></div>`);
  UI._courseExample=ex;
}
function saveCourses(){ const txt=($('#courseInput')?.value||''); const list=parseCourses(txt); S.courses=list; save(); closeModal(); render(); toast(list.length?t(`已保存 ${list.length} 门课 · 日历上会显示，排期自动避开`,`${list.length} classes saved — shown in Calendar, avoided by Auto plan`):t('没有识别到课程行，格式如：周一 8:00-9:40 高等数学','No course lines recognised — e.g. "Mon 8:00-9:40 Calculus"')); }
function nextFreeSlot(startMin,dur,busy){
  const iv=busy.slice().sort((a,b)=>a[0]-b[0]); let t=Math.max(startMin,8*60);
  const limit=22*60;
  for(let guard=0;guard<40;guard++){
    if(t+dur>limit) return null;
    // 午饭 12:00-13:30 不排
    if(t<13*60+30 && t+dur>12*60){ t=13*60+30; continue; }
    const hit=iv.find(b=>t<b[1]+5 && t+dur+5>b[0]);
    if(!hit) return t;
    t=hit[1]+5;
  }
  return null;
}
function smartPlan(dayArg){
  const td=todayIso(), day=dayArg||UI.selDate||td; let moved=0, planned=0, shifted=0, blocked=0;
  S.tasks.forEach(x=>{ if(!x.done && x.date<td){ x.date=day; moved++; } });
  const dayCourses=coursesOn(day);
  const busy=dayCourses.map(c=>[toMin(c.start),toMin(c.end)]);
  const timed=sortTasks(S.tasks.filter(x=>x.date===day && x.time && !x.isDeadline && x.type!=='task'));
  // 1) 与课程冲突的定时事项 → 挪到下一个空档
  timed.forEach(x=>{
    const st=toMin(x.time), en=st+60;
    const clash=dayCourses.some(c=>st<toMin(c.end) && en>toMin(c.start));
    if(clash){
      const others=busy.filter(b=>!(b[0]===st&&b[1]===en));
      const slot=nextFreeSlot(en,60,others);
      if(slot!=null){ x.time=fmtMin(slot); x.note=(x.note?x.note+'；':'')+`已避开课表挪到 ${fmtMin(slot)}`; busy.push([slot,slot+60]); shifted++; }
      else blocked++;
    } else busy.push([st,en]);
  });
  // 2) 没写时间的作业/考试/会议/任务 → 找空档（避开课表和已有事项）
  const untimed=sortTasks(S.tasks.filter(x=>x.date===day && !x.time && !x.done));
  let cursor=8*60;
  untimed.forEach(x=>{
    const dur=x.type==='exam'?90:(x.type==='meeting'?60:60);
    const slot=nextFreeSlot(cursor,dur,busy);
    if(slot!=null){
      x.time=fmtMin(slot); x.note=(x.note?x.note+'；':'')+'已避开课表并自动排入空档';
      busy.push([slot,slot+dur]); planned++; cursor=slot+dur+10;
    }
  });
  save();
  const parts=[]; if(moved)parts.push(t(`挪了 ${moved} 项过期事项到 ${dateShort(day)}`,`moved ${moved} overdue to ${dateShort(day)}`)); if(planned)parts.push(t(`给 ${planned} 项安排了不冲突的时间`,`scheduled ${planned} in free slots`)); if(shifted)parts.push(t(`把 ${shifted} 项撞课的挪开`,`shifted ${shifted} away from classes`)); if(blocked)parts.push(t(`${blocked} 项没找到空档`,`${blocked} could not fit`));
  toast(parts.length?t('智能排期：','Auto plan: ')+parts.join('，'):t('没有需要调整的事项','Nothing to adjust'));
  render();
}
function ledgerState(){ if(!UI.ledger) UI.ledger={amount:'',cat:'餐饮',note:'',date:todayIso(),showMonth:false}; return UI.ledger; }
const LEDGER_CATS=[['餐饮','Food','#FF6B4A'],['交通','Transit','#2F6FED'],['学习','Study','#6C63FF'],['日用','Daily','#0E9B82'],['娱乐','Fun','#D65DB1'],['其他','Other','#8A948F']];
function catMeta(name){return LEDGER_CATS.find(c=>c[0]===name)||LEDGER_CATS[5];}
function renderLedger(){
  const L=ledgerState(); const td=todayIso(), yd=iso(addDays(new Date(),-1));
  const all=S.ledger; const mkey=(L.date||td).slice(0,7);
  const dayList=all.filter(x=>x.date===L.date).sort((a,b)=>b.createdAt-a.createdAt);
  const monthList=all.filter(x=>x.date.startsWith(mkey)).sort((a,b)=>b.createdAt-a.createdAt);
  const dayTotal=dayList.reduce((s,x)=>s+x.amount,0), monthTotal=monthList.reduce((s,x)=>s+x.amount,0);
  const amount=parseFloat(L.amount); const ready=amount>0;
  const money=n=>'¥'+n.toFixed(2);
  let rows=dayList.map(e=>{const cm=catMeta(e.category); return `<div class="led-row"><div class="lico" style="background:${cm[2]}22;color:${cm[2]}">${t(cm[0],cm[1]).slice(0,1)}</div><div class="lmain">${t(cm[0],cm[1])}${e.note?' · '+esc(e.note):''}<small>${e.date}</small></div><div class="amt">${money(e.amount)}</div><button class="del" data-act="delLedger" data-arg="${esc(e.id)}">✕</button></div>`;}).join('');
  let monthRows='';
  if(L.showMonth){
    const byCat={}; monthList.forEach(x=>byCat[x.category]=(byCat[x.category]||0)+x.amount);
    monthRows=`<div style="display:flex;gap:6px;flex-wrap:wrap;margin:8px 0">${LEDGER_CATS.filter(c=>byCat[c[0]]>0).map(c=>`<div style="flex:1;min-width:56px;text-align:center;border-radius:12px;padding:6px 4px;background:${c[2]}18"><small style="font-size:8.5px;font-weight:800;color:${c[2]}">${t(c[0],c[1])}</small><div class="num" style="font-size:10.5px;font-weight:800">${money(byCat[c[0]])}</div></div>`).join('')}</div>`+monthList.map(e=>{const cm=catMeta(e.category); return `<div class="led-row"><div class="lico" style="background:${cm[2]}22;color:${cm[2]}">${t(cm[0],cm[1]).slice(0,1)}</div><div class="lmain">${t(cm[0],cm[1])}${e.note?' · '+esc(e.note):''}<small>${e.date}</small></div><div class="amt">${money(e.amount)}</div><button class="del" data-act="delLedger" data-arg="${esc(e.id)}">✕</button></div>`;}).join('');
  }
  return `<div class="ledger-sum"><div class="row"><div><small>${t(`${mkey.replace('-',' 年 ')} 月支出`,`Spent in ${mkey}`)}</small><div class="big">${money(monthTotal)}</div></div><div style="text-align:right"><small>${t('当天支出','Spent this day')}</small><div class="num" style="font-size:18px;font-weight:800">${money(dayTotal)}</div></div></div><div style="font-size:9.5px;color:rgba(255,255,255,.5);margin-top:8px">${t('只记流水，不接支付、不绑卡；数据只存本机。','Expense log only · offline, no payments or bank cards.')}</div></div>
  <section class="card">
    <b style="font-size:15px">${t('记一笔','Add an expense')}</b>
    <div class="chips" style="margin-top:10px"><button class="chip ${L.date===td?'on':''}" data-act="ledgerDate" data-arg="${td}">${t('今天','Today')}</button><button class="chip ${L.date===yd?'on':''}" data-act="ledgerDate" data-arg="${yd}">${t('昨天','Yesterday')}</button><span class="info-line" style="margin:0 0 0 4px">${dateLong(L.date)}</span></div>
    <div class="label">${t('金额（可点选，也可输入）','Amount (tap or type)')}</div>
    <div class="quick-grid">${[5,10,15,20,30,50].map(v=>`<button class="quick ${String(amount)===String(v)?'on':''}" data-act="quickAmount" data-arg="${v}">¥${v}</button>`).join('')}</div>
    <input class="field" id="ledgerAmount" inputmode="decimal" placeholder="${t('自定义金额 ¥','Custom amount ¥')}" value="${esc(L.amount)}" style="margin-top:8px;font-family:var(--display);font-weight:800;font-size:16px">
    <div class="label">${t('分类（点选）','Category (tap)')}</div>
    <div class="cat-grid">${LEDGER_CATS.map(c=>`<button class="cat ${L.cat===c[0]?'on':''}" style="${L.cat===c[0]?`background:${c[2]};color:#fff`:''}" data-act="ledgerCat" data-arg="${c[0]}">${t(c[0],c[1])}</button>`).join('')}</div>
    <input class="field" id="ledgerNote" maxlength="20" placeholder="${t('备注（可空）如 食堂午饭','Note (optional), e.g. canteen lunch')}" value="${esc(L.note)}" style="margin-top:8px">
    <button class="btn block ${ready?'':'soft'}" id="ledgerAddBtn" style="margin-top:10px" ${ready?'':'disabled'} data-act="addLedger">${ready?t(`记一笔 · ${t(catMeta(L.cat)[0],catMeta(L.cat)[1])} ${money(amount)}`,`Add · ${t(catMeta(L.cat)[0],catMeta(L.cat)[1])} ${money(amount)}`):t('先点选或输入金额','Pick or enter an amount')}</button>
  </section>
  <div class="sec-title">${t(`${L.date} 的流水`,`Entries on ${L.date}`)} <small>${t(`当天 ${dayList.length} 笔 · 合计 ${money(dayTotal)}`,`${dayList.length} entries · total ${money(dayTotal)}`)}</small></div>
  ${rows||`<div class="empty">${t('这一天还没有流水','No expenses on this day yet')}</div>`}
  <section class="card" style="margin-top:12px"><div style="display:flex;align-items:center;cursor:pointer" data-act="toggleMonthLedger"><div style="flex:1"><b style="font-size:13px">${t('本月全部流水','All entries this month')}</b><div class="info-line" style="margin:0">${t(`${monthList.length} 笔 · 合计 ${money(monthTotal)}`,`${monthList.length} entries · total ${money(monthTotal)}`)}</div></div><b style="color:var(--teal-text);font-size:11px">${L.showMonth?t('收起','Fold'):t('展开','Open')}</b></div>${monthRows}</section>`;
}
function syncLedgerInputs(){const L=ledgerState(); const a=$('#ledgerAmount'),n=$('#ledgerNote'); if(a)L.amount=a.value; if(n)L.note=n.value;}

/* ---------- 事项详情 / 编辑（v2.7：去掉原始表达；可上传作业附件并交给 AI 解答 / 做计划） ---------- */
function openTask(id){
  const x=S.tasks.find(t=>t.id===id); if(!x)return;
  const types=TYPE_ORDER.map(ty=>`<option value="${ty}" ${x.type===ty?'selected':''}>${TYPE_META[ty].icon} ${typeLabel(ty)}</option>`).join('');
  const atts=x.attachments||[];
  const attHtml=atts.length?atts.map(a=>`<div class="att-card">${/^image\//.test(a.mime||'')?`<img src="${a.data}" alt="${esc(a.name)}">`:`<div class="att-ico">${/pdf/i.test(a.mime||a.name)?'📕':/doc|word/i.test(a.mime||a.name)?'📘':'📄'}</div>`}<small>${esc(a.name)}</small><button class="att-x" data-act="removeTaskAtt" data-arg="${esc(x.id)}|${esc(a.id)}" type="button" aria-label="remove">✕</button></div>`).join(''):'';
  const attBlock=`<label class="label">${t('作业附件（拍照 / 上传，只存在本机）','Attachments (photo / upload, stored on this device)')}</label>
    <div class="att-grid" id="taskAttGrid">${attHtml}<button class="att-add" data-act="pickTaskFiles" data-arg="${esc(x.id)}" type="button"><span><b>＋</b>${t('拍照/上传','Add file')}</span></button></div>
    <input type="file" id="taskFiles" accept="image/*,.pdf,.txt" multiple style="display:none">
    ${atts.length?`<div class="info-line" style="margin-top:2px">${t(`已附 ${atts.length} 个文件 · 点右上角 ✕ 可移除`,`${atts.length} attached · tap ✕ to remove`)}</div>`:''}`;
  openModal(`<h3>${t('事项详情','Task details')}</h3><div class="msub">${t('点开即可修改；保存后同步到日历、首页和专注目标。','Edit and save — updates calendar, Today and focus targets.')}</div>
    <label class="label">${t('标题','Title')}</label><input class="field" id="taskTitle" value="${esc(x.title)}" maxlength="40">
    <label class="label">${t('类型（决定显示的 section）','Type (decides the section)')}</label><select class="field" id="taskType">${types}</select>
    <div style="display:flex;gap:8px;margin-top:10px"><div style="flex:1"><label class="label" style="margin-top:0">${t('事项性质（任务手动勾选 / 进程自动结束）','Item kind')}</label><select class="field" id="taskKind"><option value="task" ${!isProcessItem(x)?'selected':''}>任务 · 做完手动确认</option><option value="process" ${isProcessItem(x)?'selected':''}>进程 · 到点自动结束</option></select></div><div style="flex:1"><label class="label" style="margin-top:0">${t('结束时间（进程用）','End time')}</label><input class="field" type="time" id="taskEndTime" value="${x.endTime||noteEndOf(x.note)||''}"></div></div>
    <div style="display:flex;gap:8px;margin-top:10px"><div style="flex:1"><label class="label" style="margin-top:0">${t('日期','Date')}</label><input class="field" type="date" id="taskDate" value="${x.date}"></div><div style="flex:1"><label class="label" style="margin-top:0">${isProcessItem(x)?t('开始时间','Start time'):t('时间（可空）','Time (optional)')}</label><input class="field" type="time" id="taskTime" value="${x.time||''}"></div></div>
    <label style="display:flex;align-items:center;gap:7px;font-size:12px;margin-top:10px"><input type="checkbox" id="taskDeadline" ${x.isDeadline?'checked':''}> ${t('这是截止时间（显示「截止」）','This is a deadline (shows "due")')}</label>
    <label class="label">${t('备注','Note')}</label><input class="field" id="taskNote" value="${esc(x.note||'')}" maxlength="60">
    ${attBlock}
    <button class="btn soft block" style="height:42px;margin-top:10px" data-act="askAiTask" data-arg="${esc(x.id)}" type="button">🤖 ${t('让 AI 助手解答 / 做计划','Ask AI to solve / plan')}</button>
    <div id="aiBox"></div>
    <div class="foot" style="justify-content:space-between"><button class="btn ghost" style="color:var(--coral)" data-act="deleteTask" data-arg="${esc(x.id)}">${t('删除','Delete')}</button><div style="display:flex;gap:8px"><button class="btn soft" data-act="closeModal">${t('取消','Cancel')}</button><button class="btn" data-act="saveTask" data-arg="${esc(x.id)}">${t('保存修改','Save')}</button></div></div>`);
  const fi=$('#taskFiles');
  if(fi) fi.onchange=()=>handleTaskFiles(x.id, fi.files);
}
function saveTask(id){
  const title=($('#taskTitle')?.value||'').trim(); if(!title){toast(t('标题不能为空','Title cannot be empty'));return;}
  const date=$('#taskDate')?.value||todayIso(); const time=$('#taskTime')?.value||null; const type=$('#taskType')?.value||'task'; const kind=$('#taskKind')?.value||'task'; let isDeadline=kind==='process'?false:!!$('#taskDeadline')?.checked; const note=($('#taskNote')?.value||'').trim();
  const endTime=kind==='process'?($('#taskEndTime')?.value||null):null;
  updateTask(id,{title,date,time,type,isDeadline,note,itemKind:kind,endTime,needsTime:!time&&!isDeadline&&(type==='meeting'||type==='exam')});
  closeModal(); toast(t('已保存','Saved'));
}
function readFileAsDataURL(file){ return new Promise((res,rej)=>{ const fr=new FileReader(); fr.onload=()=>res(String(fr.result||'')); fr.onerror=()=>rej(new Error('read failed')); fr.readAsDataURL(file); }); }
function compressImage(dataUrl,maxW=960,q=.72){
  return new Promise(res=>{ const img=new Image(); img.onload=()=>{ const sc=Math.min(1,maxW/(img.width||maxW)); const c=document.createElement('canvas'); c.width=Math.max(1,Math.round(img.width*sc)); c.height=Math.max(1,Math.round(img.height*sc)); const g=c.getContext('2d'); g.drawImage(img,0,0,c.width,c.height); try{ res(c.toDataURL('image/jpeg',q)); }catch(e){ res(dataUrl); } }; img.onerror=()=>res(dataUrl); img.src=dataUrl; });
}
async function handleTaskFiles(taskId, files){
  const x=S.tasks.find(t=>t.id===taskId); if(!x||!files||!files.length) return;
  x.attachments=x.attachments||[];
  const remain=3-x.attachments.length;
  if(remain<=0){ toast(t('最多附 3 个文件，先删掉一个再传','Up to 3 files — remove one first')); return; }
  let added=0, skipped=0;
  for(const f of Array.from(files).slice(0,remain)){
    if(f.size>8*1024*1024){ skipped++; continue; }
    try{
      let data=await readFileAsDataURL(f); let mime=f.type||'application/octet-stream'; let name=f.name||'file';
      if(/^image\//.test(mime)){ data=await compressImage(data); mime='image/jpeg'; }
      else { if(f.size>400*1024){ skipped++; continue; } }
      x.attachments.push({id:'att-'+Date.now().toString(36)+'-'+Math.random().toString(36).slice(2,6),name,mime,data,size:f.size,addedAt:Date.now()});
      added++;
    }catch(e){ skipped++; }
  }
  save();
  if(added) toast(t(`已添加 ${added} 个附件${skipped?'（'+skipped+' 个过大被跳过）':''}`,'Added '+added+' file(s)'+(skipped?' — '+skipped+' too large skipped':'')));
  else toast(t('附件没有添加成功（文件过大或读取失败）','Could not add attachment (too large or unreadable)'));
  if($('.modal-mask')) openTask(taskId);
}
function removeTaskAtt(taskId, attId){
  const x=S.tasks.find(t=>t.id===taskId); if(!x) return;
  x.attachments=(x.attachments||[]).filter(a=>a.id!==attId); save(); openTask(taskId); toast(t('已移除附件','Attachment removed'));
}
function aiCfg(){ S.ai=S.ai||{}; return Object.assign({base:'https://api.openai.com/v1',key:'',model:'gpt-4o-mini'},S.ai); }
function editAiCfg(){
  const c=aiCfg();
  const base=prompt(t('AI 接口地址（OpenAI 兼容，如 https://api.openai.com/v1）','AI API base URL (OpenAI-compatible)'), c.base||''); if(base===null) return;
  const key=prompt(t('API Key（只存在本机，留空则只生成提示词）','API key (stored on this device; blank = prompt only)'), c.key||''); if(key===null) return;
  const model=prompt(t('模型名（如 gpt-4o-mini / deepseek-chat）','Model name'), c.model||'gpt-4o-mini'); if(model===null) return;
  S.ai={base:(base||'https://api.openai.com/v1').trim().replace(/\/+$/,''),key:(key||'').trim(),model:(model||'gpt-4o-mini').trim()}; save(); render(); toast(t('AI 助手配置已保存','AI settings saved'));
}
function taskPromptText(x){
  const atts=x.attachments||[];
  const names=atts.map((a,i)=>`${i+1}. ${a.name}${/^image\//.test(a.mime)?'（图片）':''}`).join('、');
  const typeZh=(TYPE_META[x.type]||TYPE_META.task).zh;
  return t(`请帮我处理这件事：${x.title}\n类型：${typeZh}\n日期：${x.date}${x.time?' '+x.time:''}${x.isDeadline?'（截止）':''}${x.note?'\n备注：'+x.note:''}${names?'\n附件：'+names:''}\n\n要求：\n1. 先用 2-3 句说清楚题目/任务在问什么；\n2. 给出可直接照着做的步骤或解题过程（公式写清楚）；\n3. 再给一个 25 分钟内能开始的小计划（第一步做什么、预计多久）。`,
    `Please help me with this task: ${x.title}\nType: ${(TYPE_META[x.type]||TYPE_META.task).en}\nDate: ${x.date}${x.time?' '+x.time:''}${x.isDeadline?' (deadline)':''}${x.note?'\nNote: '+x.note:''}${names?'\nAttachments: '+names:''}\n\nPlease: 1) restate the problem in 2-3 sentences; 2) give a step-by-step solution/approach; 3) give a 25-minute starter plan.`);
}
async function askAiTask(taskId){
  const x=S.tasks.find(t=>t.id===taskId); if(!x) return;
  const box=$('#aiBox'); if(!box) return;
  const promptText=taskPromptText(x);
  const c=aiCfg();
  if(!c.key){
    S.ai=S.ai||{};
    box.innerHTML=`<div class="info-line" style="margin-top:8px">${t('还没有配置 AI 助手 API：已生成提示词，可复制后粘到任意 AI 助手；配置后可在这里直接得到答案。','No AI API configured yet — here is the prompt to paste anywhere; add an API in Settings to get answers right here.')}</div>
      <div class="ai-answer" id="aiAnswer">${esc(promptText)}</div>
      <div style="display:flex;gap:8px;margin-top:8px;flex-wrap:wrap"><button class="btn sm soft" data-act="copyAiPrompt" data-arg="${esc(taskId)}" type="button">${t('复制提示词','Copy prompt')}</button><button class="btn sm soft" data-act="editAiCfg" type="button">${t('配置 AI API','Set AI API')}</button></div>`;
    return;
  }
  box.innerHTML=`<div class="info-line" style="margin-top:8px"><span class="ai-loading"></span>${t('AI 助手正在看题并整理思路…','AI is reading and thinking…')}</div>`;
  try{
    const content=[{type:'text',text:promptText}];
    (x.attachments||[]).forEach(a=>{ if(/^image\//.test(a.mime||'')) content.push({type:'image_url',image_url:{url:a.data}}); });
    const r=await fetch(c.base.replace(/\/+$/,'')+'/chat/completions',{method:'POST',headers:{'Content-Type':'application/json','Authorization':'Bearer '+c.key},body:JSON.stringify({model:c.model||'gpt-4o-mini',temperature:0.4,messages:[{role:'system',content:t('你是耐心的学习助教：先讲清题意，再分步解答，最后给出能立刻开始的小计划。','You are a patient study tutor: clarify the question, solve step by step, then give a starter plan.')},{role:'user',content}]})});
    if(!r.ok){ const errTxt=await r.text().catch(()=>''); throw new Error('HTTP '+r.status+(errTxt?' '+errTxt.slice(0,160):'')); }
    const j=await r.json(); const ans=(((j.choices||[])[0]||{}).message||{}).content||'';
    if(!$('#aiBox')) return;
    box.innerHTML=`<div class="ai-answer">${esc(String(ans||t('AI 没有返回内容','AI returned nothing')))}</div><div style="display:flex;gap:8px;margin-top:8px;flex-wrap:wrap"><button class="btn sm soft" data-act="copyAiPrompt" data-arg="${esc(taskId)}" type="button">${t('复制提示词','Copy prompt')}</button><button class="btn sm lime" data-act="askAiTask" data-arg="${esc(taskId)}" type="button">${t('再问一次','Ask again')}</button></div>`;
  }catch(e){
    if(!$('#aiBox')) return;
    box.innerHTML=`<div class="info-line" style="margin-top:8px;color:var(--coral)">${t('AI 请求失败：','AI request failed: ')}${esc(e.message)}</div><div style="display:flex;gap:8px;margin-top:8px;flex-wrap:wrap"><button class="btn sm soft" data-act="copyAiPrompt" data-arg="${esc(taskId)}" type="button">${t('复制提示词，手动粘贴','Copy prompt manually')}</button><button class="btn sm soft" data-act="editAiCfg" type="button">${t('检查 API 配置','Check API settings')}</button></div>`;
  }
}

/* ============================== 专注 · 像素小镇 ============================== */
const QUESTS=[['q1',25,15,'专注满 25 分钟','Focus for 25 minutes'],['q2',50,25,'专注满 50 分钟','Focus for 50 minutes'],['q3',75,35,'专注满 75 分钟','Focus for 75 minutes']];
function tierOf(){const n=(S.focus.owned||[]).length; let k=1; for(let i=0;i<TD.TIER_MIN.length;i++) if(n>=TD.TIER_MIN[i]) k=i+1; return k;}
function todayFocusEstimate(){
  const td=todayIso(); const list=S.tasks.filter(x=>x.date===td&&!x.done);
  let mins=0;
  list.forEach(x=>{ if(x.time&&x.timeEnd){ const a=x.time.split(':').map(Number), b=x.timeEnd.split(':').map(Number); const d=(b[0]*60+b[1])-(a[0]*60+a[1]); if(d>=10&&d<=300) mins+=d; else mins+=25; } else mins+=25; });
  const raw=list.length?mins:(S.focus.goal||25);
  const min=Math.max(5,Math.min(180,Math.round(raw/5)*5));
  return {n:list.length,min};
}
function focusOpts(){
  return {
    getState:()=>({running:focusRunning(),paused:focusPaused(),progress:focusProgress(),enforced:!!(S.active?S.active.enforced:S.focus.enforced),owned:new Set(S.focus.owned||[])}),
    onRequestStart:()=>requestStart(),
    onChat:(id)=>openChat(id),
    onFish:()=>openFish(),
    onBuyCoffee:()=>buyCoffee(),
    onRest:()=>restOnBed(),
    onMarket:(k)=>openMarket(k),
    onCafe:()=>openCafe(),
    onCanteen:()=>openCanteen(),
    onTable:(w)=>openEat(w),
    onWork:()=>openWork(),
    onRing:()=>openRing(),
    onPick:(id)=>pickGround(id),
    onTake:(id)=>takeCraftMat(id),
    onCat:()=>feedCat(),
    onBag:()=>openBag(),
    onCook:()=>openCook(),
    onEat:()=>openEat(),
    onCallParents:()=>callParents(),
    onNotice:()=>openNotice(),
    onPeer:(name)=>{ toast(t(`你朝 ${name} 挥了挥手，TA 在小镇里看见你了`, `You wave at ${name} — they can see you in town`)); },
    onPlace:(id)=>openPlace(id),
    onWish:()=>wishFountain(),
    onToast:(msg)=>{const el=$('#townToast'); if(el){el.textContent=msg;el.style.display='block';clearTimeout(el._t);el._t=setTimeout(()=>el.style.display='none',3200);}},
    onScene:()=>{updateTownHud();}
  };
}
function ensureTown(){ if(!town){ town=new Town((zh,en)=>S.lang==='en'?en:zh); } if(town.agents) town.agents.setPlayerName(S.name||'小朝'); syncTownWeather(); return town; }
function townPeriod(m){
  if(m<300) return t('深夜','late night');
  if(m<540) return t('清晨','early morning');
  if(m<720) return t('上午','morning');
  if(m<840) return t('中午','noon');
  if(m<1020) return t('下午','afternoon');
  if(m<1140) return t('傍晚','dusk');
  if(m<1380) return t('夜晚','night');
  return t('深夜','late night');
}
function townHudText(){
  const sc=TD.SCENES[town.scene];
  let s=`<b>${t('小镇','Town')} Lv.${tierOf()}</b> · ${esc(t(sc.zh,sc.en))}`;
  if(town.scene==='town'){ const d=new Date(); s+=` · ${pad(d.getHours())}:${pad(d.getMinutes())} ${townPeriod(d.getHours()*60+d.getMinutes())}`; const wk=town.weather==='rain'?' · 🌧 '+t('雨','Rain'):town.weather==='snow'?' · ❄ '+t('雪','Snow'):''; s+=wk; }
  const f=Math.round(fullnessNow()); s+=` · ${fullEmoji(f)} ${t('饱腹','full')} ${f}% · 🎒 ${bagCount()}`;
  return s;
}
function mountTown(){
  if(!town) return;
  if(UI.landscape) return;
  const cv=$('#townCanvas'); if(!cv) return;
  if(town.agents) town.agents.setPlayerName(S.name||'小朝');
  town.attach(cv,focusOpts());
  cv.onpointerdown=(e)=>{ if(town&&!UI.landscape&&(e.button===undefined||e.button===0)) town.tapAt(e.clientX,e.clientY); };
  if(townHudTimer)clearInterval(townHudTimer); townHudTimer=setInterval(updateTownHud,250);
  updateTownHud();
}
function updateTownHud(){
  if(!town)return; const near=town.near();
  const p=$('#townPrompt'), hud=$('#townHudScene');
  if(hud) hud.innerHTML=townHudText();
  if(p) p.textContent=(UI.landscape&&near)?(S.lang==='en'?near.en:near.zh):(UI.landscape?'':t('点地面走路 · 互动请点「横屏游玩」','Tap the ground to walk · use Landscape to interact'));
  if(UI.landscape){
    const lp=$('#landPrompt'), lb=$('#landAct');
    if(lp) lp.textContent=near?t(near.zh,near.en):t('走近居民或门口可互动','Walk near a resident or a door');
    if(lb) lb.style.background=near?'var(--lime)':'#6E7F79';
  }
}

/* ============================== v2.13 同服共享小镇（App / 网页共用一个世界） ============================== */
let onlineTownCtl=null, onlineTownOverlay=null;
const ZX_CLOUD_WEB_URL='https://zhaoxi-rank.app.workbuddy.host/?sharecode=2D3TVCPQPK';
function closeOnlineTownWorld(fromCtl){
  const ctl=onlineTownCtl; onlineTownCtl=null;
  if(!fromCtl&&ctl&&typeof ctl.destroy==='function'){ try{ ctl.destroy(); }catch(e){} }
  if(onlineTownOverlay){ onlineTownOverlay.remove(); onlineTownOverlay=null; }
}
function mountOnlineTown(mode,cfg){
  cfg=cfg||{};
  if(onlineTownCtl){ try{onlineTownCtl.destroy();}catch(e){} onlineTownCtl=null; }
  onlineTownOverlay.innerHTML='';
  onlineTownCtl=window.ZhaoxiOnlineTown.mount(onlineTownOverlay,Object.assign({
    mode:mode,
    cloudClient:()=>window.ZhaoxiRank&&window.ZhaoxiRank.cloudClient?window.ZhaoxiRank.cloudClient():null,
    name:S.name||'小镇旅人',
    getCoins:()=>S.focus.coins||0,
    addCoins:(n)=>{ S.focus.coins=Math.max(0,(S.focus.coins||0)+n); save(); },
    bagCount:(id)=>town&&town.agents?town.agents.bagCount(id):(walletBagCountFallback(id)),
    addBag:(id,n)=>{ ensureTown(); if(town&&town.agents) town.agents.addItem(id,n); save(); },
    onLogin:()=>{ closeOnlineTownWorld(false); if(window.ZhaoxiRank&&window.ZhaoxiRank.openAccount) window.ZhaoxiRank.openAccount(); toast(t('登录完成后，再点一次「一起专注 · 同服小镇」进入云端世界','After signing in, tap the shared town button again')); },
    onOpenArcade:()=>{ closeOnlineTownWorld(false); UI.tab='focus'; render(); setTimeout(()=>{ if(ACTIONS.openArcade) ACTIONS.openArcade(); else if(ACTIONS.openGames) ACTIONS.openGames(); },120); },
  },cfg,{onClose:()=>closeOnlineTownWorld(true)}));
}
function walletBagCountFallback(id){ try{ const w=JSON.parse(localStorage.getItem('zx_online_wallet_v1')||'{}'); return (w.bag&&w.bag[id])||0; }catch(e){ return 0; } }
function openOnlineTownWorld(initialMode){
  if(!window.ZhaoxiOnlineTown){ toast('共享小镇组件未加载，请刷新页面'); return; }
  closeOnlineTownWorld(false);
  const ov=document.createElement('div'); ov.id='zxSharedTownOverlay';
  ov.style.cssText='position:fixed;inset:0;z-index:99999;background:#14231D;font-family:"Times New Roman","Microsoft YaHei",sans-serif';
  document.body.appendChild(ov); onlineTownOverlay=ov;
  function chooser(msg){
    ov.innerHTML=`<div style="min-height:100%;height:100%;overflow:auto;background:#F7F4EC;color:#14231D;padding:24px 16px;box-sizing:border-box">
      <div style="max-width:560px;margin:0 auto">
        <div style="display:flex;align-items:center;gap:10px"><div style="font-size:34px">🌍</div><div><h2 style="margin:0;font-size:24px">一起专注 · 同服像素小镇</h2><div style="font-size:12px;color:#5B6B63;margin-top:4px">App 与网页共用一个 1280×820 大世界；每人操控自己的小人</div></div><button class="btn sm soft" style="margin-left:auto" id="zxoChooserClose">关闭</button></div>
        ${msg?`<div style="background:#FFF0E8;color:#A53322;padding:10px 12px;border-radius:14px;font-size:12px;margin-top:12px">${esc(msg)}</div>`:''}
        <section class="card" style="margin-top:16px;background:#fff;border-radius:22px;padding:16px">
          <h3 style="margin:0;font-size:16px">☁ 方式一：云端跨网络房间（App + 云服务版网页同服）</h3>
          <p style="font-size:12px;line-height:1.6;color:#5B6B63">默认公共房间 <b>LOBBY</b>，所有人直接进就是同一个世界；也可填好友房间暗号开小服。只同步昵称、位置、动作和专注状态，<b>不同步任何任务标题或备注</b>。需要登录朝夕账号（防伪造他人小人）。</p>
          <div style="display:flex;gap:8px;align-items:center"><input class="field" id="zxoCloudRoom" value="LOBBY" maxlength="20" style="flex:1" placeholder="房间码，默认 LOBBY"><button class="btn" id="zxoCloudGo">进入云端世界</button></div>
          ${location.hostname!=='zhaoxi-rank.app.workbuddy.host'?`<div style="margin-top:10px;padding:10px;background:#FFF7E4;border-radius:12px;font-size:11.5px;line-height:1.6">当前是 GitHub Pages / 其他域名页面，云服务按安全策略只接受官方云服务地址登录。<br><a class="btn sm lime" style="display:inline-block;margin-top:8px;text-decoration:none" href="${ZX_CLOUD_WEB_URL}" target="_blank" rel="noopener">↗ 打开云服务版网页（官方登录域名）玩云端同服</a><span style="display:inline-block;margin-left:8px;color:#6B7B73">或用下方局域网方式直接进服主</span></div>`:''}
        </section>
        <section class="card" style="margin-top:12px;background:#fff;border-radius:22px;padding:16px">
          <h3 style="margin:0;font-size:16px">📡 方式二：局域网服主世界（同一 WiFi，无需登录）</h3>
          <p style="font-size:12px;line-height:1.6;color:#5B6B63">安卓 App「一起专注 → 开服」、或电脑运行 <code>server.mjs</code> 都会开服。填服主给的地址即可；同一 WiFi 的浏览器也可以直接在新标签页打开服主网址。</p>
          <div style="display:flex;gap:8px;align-items:center"><input class="field" id="zxoLanAddr" value="${esc(UI.roomAddr||'192.168.1.5:8765')}" style="flex:1" placeholder="如 192.168.1.5:8765"><button class="btn" id="zxoLanGo">连进服主世界</button></div>
          ${location.protocol==='http:'?`<button class="btn sm soft" id="zxoLanSelf" style="margin-top:10px;display:none">当前服务器支持服主世界（${esc(location.host)}）· 直接进入</button>`:''}
          <p style="font-size:10.5px;color:#6B7B73">提示：从 HTTPS（https:// 开头的 GitHub Pages）直接 fetch 局域网 http://IP 可能被浏览器混合内容策略拦截。最稳的方式是点下方按钮直接打开服主页面（整页跳转不受此限制），或在云端方式一游玩。</p>
          <button class="btn sm lime" id="zxoOpenLanPage">↗ 在新标签页直接打开服主网页世界</button>
        </section>
      </div></div>`;
    $('#zxoChooserClose').onclick=()=>closeOnlineTownWorld(false);
    $('#zxoCloudGo').onclick=()=>{
      if(location.hostname!=='zhaoxi-rank.app.workbuddy.host'){ window.open(ZX_CLOUD_WEB_URL,'_blank','noopener'); return; }
      const room=($('#zxoCloudRoom').value||'LOBBY').trim();
      mountOnlineTown('cloud',{room:room});
    };
    $('#zxoLanGo').onclick=()=>{
      let a=($('#zxoLanAddr').value||'').trim(); if(!a){ toast('先填服主地址'); return; }
      if(!/^https?:/.test(a)) a='http://'+a;
      UI.roomAddr=a; mountOnlineTown('lan_remote',{base:a.replace(/\/+$/,'')});
    };
    $('#zxoOpenLanPage').onclick=()=>{
      let a=($('#zxoLanAddr').value||'').trim(); if(!a){ toast('先填服主地址'); return; }
      if(!/^https?:/.test(a)) a='http://'+a;
      window.open(a,'_blank','noopener');
    };
    const selfBtn=$('#zxoLanSelf'); if(selfBtn){ selfBtn.onclick=()=>mountOnlineTown('lan_page',{base:location.origin}); fetch(location.origin+'/api/ping',{cache:'no-store'}).then(r=>r.json()).then(j=>{ if(j&&j.avatar===true) selfBtn.style.display=''; }).catch(()=>{}); }
  }
  if(initialMode==='cloud'){ mountOnlineTown('cloud',{room:(optsRoomArg()||'LOBBY')}); }
  else if(initialMode==='lan_page'){ mountOnlineTown('lan_page',{base:location.origin}); }
  else chooser('');
  function optsRoomArg(){ try{ return new URLSearchParams(location.search).get('room'); }catch(e){ return ''; } }
}

function renderFocus(){
  ensureTown();
  const a=S.active, running=!!a, paused=focusPaused();
  const dur=UI.duration||25, enforced=!!(a?a.enforced:S.focus.enforced);
  const preview=rewardCoins(dur,enforced); const owned=new Set(S.focus.owned||[]);
  const todayMin=todayMinutes(); const td=todayIso(); const claimable=QUESTS.filter(q=>todayMin>=q[1]&&!(S.focus.quests||[]).includes(td+'|'+q[0])).length;
  let html=`<div class="page-head"><div><h1>${t('专注 · 像素小镇','Focus · Pixel Town')}</h1><p>${t('走进作坊开工，专注换工分；镇上 8 位居民各有日程，会记住你说过的话；电脑与手机还能在同一 WiFi 一起专注。','Walk into the workshop to focus for coins; 8 residents live by their own schedules and remember what you say — and phone and desktop can focus together on the same Wi-Fi.')}</p></div>
    <div class="right" style="text-align:right"><small style="font-size:9.5px;color:var(--ink3)">${t('工分','Coins')}</small><div class="num" style="font-size:24px;font-weight:800;color:var(--teal-text)">${S.focus.coins||0}</div></div></div>
  <section class="card" style="padding:8px">
    <div class="town-wrap"><canvas id="townCanvas"></canvas>
      <div class="town-hud"><span class="pill-dark" id="townHudScene"></span></div>
      <div class="town-prompt" id="townPrompt"></div>
      <div class="town-tip">${t('点地面只走路；进店、聊天、开工都在「横屏游玩」里按互动','Tap ground to walk only — enter, chat and start via Act in Landscape')}</div>
      <div class="town-toast" id="townToast" style="display:none"></div></div>
    <div style="display:flex;align-items:center;gap:8px;padding:8px 4px 2px"><span class="info-line" style="margin:0;flex:1">${t(`已摆上 ${owned.size} 件 · 小镇 8 位居民 · 小窗里点地面只走路，互动统一在横屏里（摇杆 + 互动键）`,`${owned.size} items on display · 8 residents · tapping the ground only walks; all interaction happens in Landscape (joystick + Act)`)}</span><button class="btn sm soft" data-act="openBag" type="button">🎒 ${t('背包','Bag')}</button><button class="btn sm" data-act="openLandscape">⤢ ${t('横屏游玩 · 互动','Landscape · Interact')}</button></div>
  </section>
  <section class="card" style="background:linear-gradient(135deg,#14231D,#21463F);color:#fff;padding:13px 15px">
    <div style="display:flex;align-items:center;gap:10px;flex-wrap:wrap">
      <div style="font-size:24px">🌍</div>
      <div style="flex:1;min-width:180px"><b style="font-size:14px;color:#DDF26B">${t('一起专注 · 同服共享小镇','Shared Online Town')}</b><div style="font-size:11px;color:rgba(255,255,255,.78);margin-top:3px">${t('App 与网页在同一个大地图，每人操控自己的小人走动、表情、种田互动；1280×820 更大场景','App & web share one live world — control your own NPC, farm, wave and focus together')}</div></div>
      <button class="btn lime sm" data-act="openOnlineTown" type="button">${t('进入共享世界 →','Enter world →')}</button>
    </div>
  </section>`;
  if(!running){
    const scene=town?town.scene:'town'; const inside=scene==='workshop';
    const taskName=(UI.focusTask||'').trim();
    html+=`<section class="card">
      <div style="display:flex;align-items:center;gap:6px;flex-wrap:wrap"><b style="font-size:12px;color:var(--ink2);margin-right:2px">${t('专注时长','Focus length')}</b>
        ${[25,45,60,120].map(m=>`<button class="chip ${dur===m?'on':''}" data-act="setDuration" data-arg="${m}">${m}</button>`).join('')}
        <button class="chip ${![25,45,60,120].includes(dur)?'on':''}" data-act="customDuration">${![25,45,60,120].includes(dur)?t(dur+' 分',dur+'m'):t('自定义','Custom')}</button></div>
      ${(()=>{ const est=todayFocusEstimate(); return `<div style="display:flex;align-items:center;gap:6px;flex-wrap:wrap;margin-top:8px"><span class="info-line" style="margin:0">${t(`今日还有 ${est.n} 件未完成，按任务估算约 ${est.min} 分钟`,`${est.n} undone today — estimated ${est.min} min`)}</span><button class="chip" data-act="focusFromTasks" type="button">${t('按今日任务取目标','Use task-based goal')}</button></div>`; })()}
      <div class="search-row" style="margin-top:12px;cursor:pointer" data-act="pickFocusTask"><span>🚩</span><span style="flex:1;font-size:12.5px;${taskName?'color:var(--ink)':'color:var(--ink3)'}">${taskName?esc(taskName):t('抽一件要完成的作业/任务，或自选','Pick a homework/task to finish, or choose')}</span><span>›</span></div>
      <div class="mode-grid" style="margin-top:12px">
        <button class="mode ${!enforced?'on':''}" data-act="setMode" data-arg="0"><b>${t('普通模式','Normal')}</b><small>${t('到点结算，随时可离开','Settles at the end; leave anytime')}</small></button>
        <button class="mode ${enforced?'on':''}" data-act="setMode" data-arg="1"><b>${t('强制模式','Enforced')}</b><small>${t('离开会提醒/记录 · 工分 ×1.2','Leaving is logged & reminded · coins ×1.2')}</small></button>
      </div>
      <div class="info-line">${t('网页版受浏览器沙箱限制，不能像 Android 那样全屏拦截别的 App；离开标签页会记录中断，回到页面时会提醒并保持倒计时。','Browsers cannot block other OS apps like Android; leaving the tab is logged as an interruption, you are reminded on return, and the timer keeps running.')}</div>
      <div style="display:flex;align-items:center;margin-top:12px"><span style="font-size:11px;color:var(--ink2);flex:1">${t('本次完成可得','Earn on completion')}</span><b class="num" style="font-size:15px;color:var(--teal-text)">${preview} ${t('工分','coins')}</b></div>
      <button class="btn block" style="margin-top:10px;background:linear-gradient(160deg,#22332D,#14231D);color:#fff;height:54px" data-act="focusCta">▶ ${t(`开始专注 · ${dur} 分钟`,`Start focus · ${dur} min`)}</button>
      <div class="info-line">${t('选好时长点「开始专注」→ 确认 → 3 秒预备 → 倒计时；不再自动跑图。想去作坊里亲手开工，可在「横屏游玩」里走到刨床前按「互动」。','Pick a length, tap Start focus → confirm → 3-second countdown. No auto-walking; to start at the bench yourself, use Landscape and press Act there.')}</div>
    </section>`;
  } else {
    const task=a.task||t('自由专注','Free focus'); const elapsed=Math.max(0,a.duration*60-remainSec());
    html+=`<section class="card">
      <div style="display:flex;align-items:center;gap:8px"><b style="color:${a.enforced?'var(--coral)':'var(--teal)'};font-size:12px">${a.enforced?t('强制专注中','Enforced focus'):t('专注中','Focusing')}</b><span class="info-line" style="margin:0;flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">${esc(task)}</span><span class="chip ${paused?'on':''}" style="padding:5px 9px;font-size:10px">${paused?t('已暂停','Paused'):t('计时中','Running')}</span></div>
      <div class="timer-big num" data-focus-clock="1">${pad(Math.floor(remainSec()/60))}:${pad(remainSec()%60)}</div>
      <div class="progress"><i data-focus-bar="1" style="width:${Math.round(focusProgress()*100)}%"></i></div>
      <div class="info-line">${t(`已专注 ${Math.floor(elapsed/60)} 分钟 / ${a.duration} 分钟 · 完成可得 ${rewardCoins(a.duration,a.enforced)} 工分`,`Focused ${Math.floor(elapsed/60)} / ${a.duration} min · earn ${rewardCoins(a.duration,a.enforced)} coins on completion`)}</div>
      <div class="info-line">${t('计时期间小家伙可以在小镇和室内自由逛、和居民聊天、摸猫、看窑火；回刨床按「互动」可查看进度。','During focus the little one can wander the town, chat with residents, pet the cat or watch the kiln; press Act at the bench to check progress.')}</div>
      <div style="display:flex;gap:8px;margin-top:12px"><button class="btn soft" style="flex:1;height:48px" data-act="${paused?'resumeFocus':'pauseFocus'}">${paused?t('继续专注','Resume'):t('暂停一下','Pause')}</button><button class="btn" style="width:120px;height:48px;background:var(--coral-soft);color:var(--coral)" data-act="askAbandon">${t('放弃本次','Give up')}</button></div>
    </section>`;
  }
  // v2.7.2 每日英语新闻（内置短文：读完并点词查翻译自动打卡）+ 复习自动打卡
  const rd=readingToday(); const newsDone=rd.news>0, revDone=rd.reviews||0;
  const art=newsTodayArticle();
  html+=`<section class="card news-card" id="newsCard">
    <div class="nc-head"><span class="nc-ico">📰</span><div class="nc-title"><b>${t('每日英语新闻','Daily English News')}</b><small>${t(`今日短文 · ${art.level} · 约 ${art.minutes} 分钟`, `Today · ${art.level} · ${art.minutes} min`)}</small></div><span class="nc-pill ${newsDone?'ok':''}" id="newsCardPill">${newsDone?t('已打卡 +5 ✓','Checked in +5 ✓'):t('自动打卡 +5','Auto +5')}</span></div>
    <div class="nc-art"><b>${esc(art.title)}</b><span>${esc(art.titleZh)}</span></div>
    <div class="info-line">${t('点开读完整篇：滑到文末，再点一下生词看中文翻译，系统自动打卡 +5 工分——不需要点任何按钮。','Open and read: scroll to the end and tap any word for its meaning — +5 coins are credited automatically, no button needed.')}</div>
    <div class="nc-actions"><button class="btn sm lime" data-act="openNews" type="button">${newsDone?t('再看看这篇','Read again'):t('开始阅读','Read now')}</button><button class="btn sm soft" data-act="openWords" type="button">${t('复习单词','Review words')}</button></div>
    <div class="nc-rev">${t(`复习自动打卡：完成一轮背词自动 +2 工分（今日 ${Math.min(revDone,3)}/3）`, `Review auto check-in: +2 coins per finished round (today ${Math.min(revDone,3)}/3)`)}</div>
  </section>`;
  // 小镇生活：今日委托 · 背包 · 好感
  const lifeOpen=!!UI.townOpen;
  const qs=town&&town.agents?town.agents.quests(Date.now()):[];
  const bag=town&&town.agents?town.agents.bagList():[];
  const qDone=qs.filter(q=>q.claimed).length;
  html+=`<section class="section-collapse"><div class="head" data-act="toggleTownLife"><div><b>${t('小镇生活','Town life')}</b><small>${t(`今日委托 ${qDone}/${qs.length} · 背包 ${bag.reduce((s,x)=>s+x.count,0)} 件 · 8 位居民好感`,`Orders ${qDone}/${qs.length} · Bag ${bag.reduce((s,x)=>s+x.count,0)} items · 8 residents' affinity`)}</small></div><span class="arrow">${lifeOpen?'⌃':'⌄'}</span></div>
    ${lifeOpen?`<div class="body">${townLifeHtml(qs,bag)}</div>`:''}</section>`;
  // 作坊手册
  const tab=UI.manualTab||0;
  html+=`<section class="section-collapse"><div class="head" data-act="toggleManual"><div><b>${t('作坊手册','Workshop handbook')}</b><small>${t(`器物 ${owned.size}/${TD.CRAFTS.length} · 订单 ${claimable} 份可领 · 规矩分页看`,`Crafts ${owned.size}/${TD.CRAFTS.length} · ${claimable} orders ready · rules inside`)}</small></div><span class="arrow">${UI.manualOpen?'⌃':'⌄'}</span></div>
    ${UI.manualOpen?`<div class="body"><div class="tabs-mini">${[[0,t('作坊器物','Crafts'),`${owned.size}/${TD.CRAFTS.length}`],[1,t('今日订单','Orders'),t(claimable+' 可领',claimable+' ready')],[2,t('作坊规矩','Rules'),t('4 条','4 rules')]].map(x=>`<button class="${tab===x[0]?'on':''}" data-act="manualTab" data-arg="${x[0]}">${x[1]}<br><small style="font-weight:500;opacity:.7">${x[2]}</small></button>`).join('')}</div>${renderManual(tab)}</div>`:''}</section>
  <section class="section-collapse"><div class="head" data-act="toggleRoom"><div><b>${t('一起专注','Study together')}</b><small>${t('同一 WiFi / 热点 · Android 与电脑、手机互通','Same Wi-Fi / hotspot · Android, desktop and phone in one room')}</small></div><span class="arrow">${UI.roomOpen?'⌃':'⌄'}</span></div>${UI.roomOpen?`<div class="body" id="roomBox">${roomInner()}</div><button class="btn lime block" style="margin-top:8px" data-act="openOnlineTown" type="button">🌍 在同服小镇里操控小人（共用服主世界）</button>`:''}</section>`;
  return html;
}
function townLifeHtml(qs,bag){
  let h=`<div class="chat-sec" style="margin-top:0">${t('今日委托 · 每天 3 条',"Today's orders · 3 a day")}</div>`;
  h+=qs.map(q=>`<div class="q-row"><div style="flex:1;min-width:0"><b>${esc(t(q.zh,q.en))}</b><div class="q-bar"><i style="width:${Math.round(Math.min(1,q.progress/q.target)*100)}%;background:${q.ready||q.claimed?'var(--teal)':'var(--coral)'}"></i></div><small>${q.progress}/${q.target} · ${t('奖励 '+q.reward+' 工分','Reward '+q.reward+' coins')}</small></div>${q.claimed?`<span class="chip" style="font-size:10px">${t('已领','Claimed')}</span>`:q.ready?`<button class="btn sm" data-act="claimTownQuest" data-arg="${q.id}">${t('领奖','Claim')}</button>`:`<span class="info-line" style="margin:0">${t('进行中','In progress')}</span>`}</div>`).join('');
  h+=`<div class="chat-sec">${t('背包','Bag')} · ${t('可送居民、可卖工分；鲫鱼能回家下锅，做好的菜可以吃（小朝成长）或送人','Gift to residents, sell for coins; carp can be cooked at home, dishes can be eaten (pet growth) or gifted')}</div>`;
  if(!bag.length) h+=`<div class="info-line">${t('背包空空的：去花圃采花、到池塘钓鱼、在图书馆读书，或在咖啡馆买杯外带咖啡。',"Bag's empty — pick flowers, fish at the pond, read at the Library, or grab a takeaway coffee.")}</div>`;
  else h+=bag.map(x=>{ const id=x.item.id; const price=TD_AG.priceOf(id); const dish=!!((TD_AG.FOOD&&TD_AG.FOOD[id])||(TD_AG.DRINK&&TD_AG.DRINK[id])); return `<div class="bag-row"><span class="bag-name">${x.item.glyph} ${esc(t(x.item.zh,x.item.en))} ×${x.count}</span><span class="bag-acts">${id==='fish_carp'?`<button class="btn sm soft" data-act="cookDish" data-arg="fish_soup">🍲 ${t('煮汤','Cook')}</button>`:''}${dish?`<button class="btn sm soft" data-act="eatItem" data-arg="${id}">🍽 ${t('吃掉','Eat')}</button>`:''}${price>0?`<button class="btn sm soft" data-act="sellItem" data-arg="${id}">💰 ${t('卖','Sell')} ${price}</button>`:''}</span></div>`; }).join('');
  h+=`<div class="chat-sec">${t('家与牵挂','Home & ties')}</div>
    <div class="life-grid">
      <div class="life-cell"><small>${t('亲情值','Family bond')}</small><b>${S.life.bond||0}</b></div>
      <div class="life-cell"><small>${t('做过的菜','Dishes cooked')}</small><b>${S.life.cooks||0}</b></div>
      <div class="life-cell"><small>${t('约过的会','Dates')}</small><b>${S.life.dates||0}</b></div>
      <div class="life-cell"><small>${t('小朝','Xiaochao')}</small><b>Lv.${petStage().k+1}</b></div>
    </div>
    <div class="info-line">${t('走进「宿舍 · 家」：在灶台做菜、给爸妈打电话、在饭桌吃一碗热汤；和居民好感 ≥60 可以在聊天里表白，在一起后每天可约会。','Step into Dorm · Home: cook at the stove, call your parents, eat at the table; at affinity ≥60 you can confess in chat, then go on a daily date.')}</div>`;
  h+=`<div class="chat-sec">${t('居民好感','Residents')}</div><div class="aff-grid">`;
  if(town&&town.agents&&TD_AG) for(const p of town.agents.people){ const lv=TD_AG.affinityLevel(p.affinity||0); const nm=TD_AG.affinityLevelName(p.affinity||0); h+=`<div class="aff-card ${lv>=2?'hot':''}"><span class="dot" style="background:${p.def.shirt}"></span><div><b>${esc(t(p.def.zh,p.def.en))}${p.romance?' 💗':''}</b><small>${esc(t(nm[0],nm[1]))} ${p.affinity||0}</small></div></div>`; }
  h+='</div>';
  return h;
}
/* ---------- 回家：做菜 / 吃饭 / 给爸妈打电话 / 卖东西 ---------- */
function ensureAgents(){ ensureTown(); return town&&town.agents?town.agents:null; }
function sellItem(id){ const ag=ensureAgents(); if(!ag) return; const r=ag.sell(id,Date.now()); if(r.ok){ S.focus.coins=(S.focus.coins||0)+r.coins; save(); } toast(t(r.zh,r.en)); render(); }
function cookDish(recId){ const ag=ensureAgents(); if(!ag) return; const r=ag.cook(recId,Date.now()); if(r.ok){ S.life.cooks=(S.life.cooks||0)+1; save(); } toast(t(r.zh,r.en)); const m=$('.modal-mask'); if(m){ closeModal(); openCook(); } else render(); updateTownHud(); }
function callParents(){ const ag=ensureAgents(); if(!ag) return; const r=ag.callParents(Date.now()); if(r.ok){ S.life.calls=(S.life.calls||0)+1; S.life.bond=(S.life.bond||0)+1; save(); } toast(t(r.zh,r.en)); render(); }
function buyCoffee(){ if(!town) return; if((S.focus.coins||0)<6){ toast(t('工分不够，一杯外带 6 工分','Not enough coins — 6 per cup')); return; } S.focus.coins-=6; save(); if(town.agents) town.agents.addItem('coffee_cup',1); toast(t('买了一杯外带咖啡，揣进背包了。（外带咖啡 +1）','Bought a takeaway coffee — in your bag. (+1)')); updateTownHud(); render(); }
/* ---------- 公告栏 / 场所面板（可交互，带反馈） ---------- */
function spotName(id,en){ const sp=(TD_AG&&TD_AG.SPOTS||[]).find(x=>x.id===id); return sp?(en?sp.en:sp.zh):id; }
function townWeatherLine(){
  const w=UI.weather&&UI.weather.data&&UI.weather.data.now;
  if(!w) return t('天气未知，出门前看一眼窗外','Weather unknown — glance outside');
  const txt=S.lang==='en'?(w.textEn||w.text||''):(w.text||'');
  return (txt||'—')+(w.temp!=null?' · '+w.temp+'°C':'');
}
function openNotice(){
  ensureTown(); const ag=town&&town.agents;
  if(!ag){ toast(t('公告栏上是空的','The notice board is empty')); return; }
  const now=Date.now(); const out=ag.people.filter(p=>p.locId!=='dorm');
  const qs=ag.quests(now); const qDone=qs.filter(q=>q.claimed).length;
  const d=new Date(); const period=townPeriod(d.getHours()*60+d.getMinutes());
  const news=[];
  // 居民最近的一条记忆/反思 → 镇上的新鲜事
  ag.people.forEach(p=>{ const m=(p.memories||[]).slice(-1)[0]; if(m&&m.zh&&m.kind!=='greet') news.push({who:p.def.zh,whoEn:p.def.en,id:p.def.id,text:S.lang==='en'?(m.en||m.zh):m.zh,ts:m.ts||0}); });
  news.sort((a,b)=>b.ts-a.ts);
  const staticNews=[
    [t('广场的喷泉今天第一次喷出了彩虹水雾，傍晚去看最好。','The plaza fountain threw its first rainbow mist today — best at dusk.'),'#0E9B82'],
    [t('图书馆新到一批星图册，窗边的位置适合看一整个下午。','The Library added a batch of star atlases — the window seat is best all afternoon.'),'#6C63FF'],
    [t('食堂今天的例汤是番茄蛋花汤，配米饭的人排了两队。','Today’s canteen soup is tomato and egg — two queues at the rice counter.'),'#C2552B'],
    [t('织造坊换了新花样，靛蓝和茜红染缸都开了。','The Weaving Mill restocked patterns; indigo and madder vats are open.'),'#8A4FBF'],
    [t('池塘里的锦鲤浮上水面晒太阳，带上鱼竿的人收获都不错。','Koi rose to sun themselves in the pond — anglers did well today.'),'#3468B8'],
    [t('公告栏提醒：夜里风大，回宿舍记得关窗、早点睡。','Notice: windy tonight — close the windows and sleep early.'),'#5C6B7A']
  ];
  const pick=staticNews[d.getDate()%staticNews.length];
  let rows=out.map(p=>`<button class="board-row" data-act="noticeJump" data-arg="${p.def.id}" type="button"><span class="br-dot" style="background:${p.def.shirt}"></span><span class="br-main"><b>${esc(t(p.def.zh,p.def.en))}</b><small>${esc(t(spotName(p.locId)+' · '+p.actZh,spotName(p.locId,true)+' · '+p.actEn))}</small></span><span class="br-go">›</span></button>`).join('');
  if(!rows) rows=`<div class="board-empty">${t('大家都回屋休息了，公告栏前静悄悄的。','Everyone is indoors — the board is quiet.')}</div>`;
  const newsRows=news.slice(0,3).map((n,i)=>`<button class="board-news" data-act="noticeJump" data-arg="${n.id}" type="button"><span class="bn-pin"></span><b>${esc(t(n.who,n.whoEn))}：</b>${esc(n.text)}</button>`).join('');
  const qRows=qs.map(q=>`<div class="board-q"><span class="bq-t">${esc(t(q.zh,q.en))}</span><i style="--p:${Math.round(Math.min(1,q.progress/q.target)*100)}%"></i>${q.claimed?`<span class="bq-done">${t('已领','Claimed')}</span>`:q.ready?`<button class="btn sm" data-act="claimTownQuest" data-arg="${q.id}" type="button">${t('领奖','Claim')}</button>`:`<span class="bq-n">${q.progress}/${q.target}</span>`}</div>`).join('');
  openModal(`<div class="notice-sheet">
    <div class="board-head"><span class="bh-nail"></span><b>${t('朝夕镇 · 公告栏','Zhaoxi Town · Notice board')}</b><small>${t(`${period} · ${townWeatherLine()}`,'')}</small></div>
    <div class="board-body">
      <div class="board-card board-headline"><span class="bc-tag">${t('今日头条','Today')}</span><b>${esc(t('公告栏 · 今日小镇','Notice board · Today in town'))}</b><p>${esc(pick[0])}</p></div>
      <div class="board-card"><b class="bc-title">${t('镇上的人','People out & about')}</b>${rows}</div>
      <div class="board-card board-news-wrap"><b class="bc-title">${t('镇上的新鲜事（点一条去看看）','Fresh news — tap to visit')}</b>${newsRows||`<div class="board-empty">${t('暂时没有新的消息。','No fresh news yet.')}</div>`}</div>
      <div class="board-card"><b class="bc-title">${t(`今日委托 ${qDone}/${qs.length}`,'')}</b>${qRows}</div>
    </div>
    <div class="foot"><button class="btn soft" data-act="closeModal" type="button">${t('合上公告栏','Close the board')}</button></div>
  </div>`,{wide:true});
}
function noticeJump(id){
  ensureTown(); const ag=town&&town.agents; if(!ag) return; const p=ag.person?ag.person(id):ag.people.find(x=>x.def.id===id);
  if(!p) return;
  if(p.locId==='dorm'){ toast(t(`${p.def.zh}正在屋里休息，别去敲门啦。`,`${p.def.en} is resting indoors — don't knock.`)); return; }
  closeModal();
  setTimeout(()=>{ openChat(id); },80);
}
function openPlace(id){
  ensureTown(); const ag=town&&town.agents; if(!ag) return;
  const cfg={
    cafe:{zh:'咖啡馆',en:'Café',loc:'cafe',sub:t('飘着咖啡香，窗边能看见广场的喷泉。','Smells of coffee; the window overlooks the plaza fountain.'),acts:[['coffee','☕ '+t('看菜单点一杯（美式 / 拿铁 / 摩卡 / 热可可）','Open the menu (americano / latte / mocha / cocoa)')]]},
    canteen:{zh:'食堂',en:'Canteen',loc:'canteen',sub:t('窗口冒着热气，阿姨手不抖。','Steam rises from the counter.'),acts:[['meal','🍚 '+t('看今日菜单打饭（番茄炒蛋盖饭 / 红烧鸡腿饭 / 阳春面…）','Open today’s menu (tomato-egg rice / braised chicken rice / noodle soup…)')]]},
    library:{zh:'图书馆',en:'Library',loc:'library',sub:t('很安静，靠窗的位置晒得到太阳。','Quiet, with a sunny window seat.'),acts:[['book','📖 '+t('在窗边翻一本书（每日 2 次，得读书笔记）','Pick a book by the window (twice a day, earns notes)')]]},
    bench:{zh:'广场长椅',en:'Plaza bench',loc:'plaza',sub:t('坐下来，风从广场那头吹过来。','Sit down; the breeze crosses the plaza.'),acts:[['listen','👂 '+t('听听大家聊些什么','Listen to the plaza')]]}
  }[id];
  if(!cfg) return;
  const there=ag.people.filter(p=>p.locId===cfg.loc&&p.locId!=='dorm');
  const rows=there.length?there.map(p=>`<div class="place-row"><span class="pr-dot" style="background:${p.def.shirt}"></span><b>${esc(t(p.def.zh,p.def.en))}</b><small>${esc(t(p.actZh,p.actEn))}</small><button class="btn sm soft" data-act="placeChat" data-arg="${p.def.id}" type="button">${t('打招呼','Say hi')}</button></div>`).join(''):`<div class="board-empty">${t('这会儿这里没什么人。','Nobody here right now.')}</div>`;
  openModal(`<div class="place-panel place-${id}">
    <div class="chat-head"><div style="flex:1"><b>${t(cfg.zh,cfg.en)}</b><small>${esc(cfg.sub)}</small></div><button class="btn soft sm" data-act="closeModal" aria-label="close" type="button">✕</button></div>
    <div class="place-body"><div class="bc-title">${t('这里的人','Here now')}</div>${rows}</div>
    <div class="place-acts">${cfg.acts.map(a=>`<button class="btn block" data-act="placeAct" data-arg="${a[0]}" type="button" style="height:48px;margin-top:8px">${a[1]}</button>`).join('')}</div>
  </div>`);
}
function placeAct(a){
  ensureTown(); const ag=town&&town.agents;
  if(a==='coffee'){ closeModal(); openCafe(); return; }
  if(a==='meal'){ closeModal(); openCanteen(); return; }
  if(a==='book'){ openBookPick(); return; }
  if(a==='listen'){ const there=ag?ag.people.filter(p=>p.locId==='plaza'&&p.locId!=='dorm'):[]; toast(there.length?t('你听广场上的人聊着：','You listen to the plaza: ')+there.map(p=>t(p.def.zh+'：'+p.actZh,p.def.en+': '+p.actEn)).join(t('；','; ')):t('长椅空着。你坐下来歇了一会儿，风从广场那头吹过来。','The bench is free. You sit for a moment as the breeze crosses the plaza.')); return; }
}
function placeChat(id){ closeModal(); setTimeout(()=>{ openChat(id); },80); }

/* ---------- v2.14.2 钓鱼小游戏：纯看漂提竿（品质越高区间越窄，可卖/吃/送） ---------- */
let fishTimer=null, fishTick2=null, fishState=null;
const FISH_QS={
  common:{zh:'普通',en:'Common',w:36,ms:2400,cycle:1900,bg:'#2C4A57',fg:'#FFFFFF',col:'#8FD3E8',wgt:52},
  fine:{zh:'优良',en:'Fine',w:27,ms:2000,cycle:1600,bg:'#1F5C36',fg:'#FFFFFF',col:'#5CE08A',wgt:29},
  rare:{zh:'稀有',en:'Rare',w:19,ms:1600,cycle:1350,bg:'#4A2B7A',fg:'#FFFFFF',col:'#C49BFF',wgt:14},
  legendary:{zh:'传说',en:'Legendary',w:12,ms:1250,cycle:1100,bg:'#7A4500',fg:'#FFF3C4',col:'#FFC93C',wgt:5}
};
const FISH_POOL=[
  {id:'fish_carp',q:'common'},{id:'fish_bleak',q:'common'},{id:'fish_bream',q:'common'},{id:'fish_tilapia',q:'common'},{id:'fish_bitterling',q:'common'},
  {id:'fish_grass',q:'fine'},{id:'fish_bass',q:'fine'},{id:'fish_mandarin',q:'fine'},{id:'fish_trout',q:'fine'},{id:'fish_blackcarp',q:'fine'},
  {id:'fish_koi',q:'rare'},{id:'fish_redcarp',q:'rare'},{id:'fish_salmon',q:'rare'},{id:'fish_pompano',q:'rare'},
  {id:'fish_star_koi',q:'legendary'},{id:'fish_moon_sturgeon',q:'legendary'},{id:'fish_golden_arowana',q:'legendary'}
];
function fishRollQuality(){
  const r=Math.random()*100; return r<52?'common':r<81?'fine':r<95?'rare':'legendary';
}
function fishZoneFor(qKey,center){
  const q=FISH_QS[qKey]; const hw=q.w/2; const c=clamp(center||50,hw+2,98-hw);
  return [c-hw,c+hw];
}
function fishMarkerAt(elapsed,qKey){
  const cyc=FISH_QS[qKey].cycle; const ph=(Math.max(0,elapsed)%cyc)/cyc;
  return ph<0.5?ph*200:(1-ph)*200;
}
function fishZoneOf(f){ return fishZoneFor(f.qKey,f.center); }

function fishHtml(){
  const f=fishState||{phase:0,line:null,itemId:null};
  const q=FISH_QS[f.qKey]||FISH_QS.common;
  const item=f.itemId?TD_AG.itemOf(f.itemId):null;
  const zone=fishZoneOf(f);
  const emoji=f.phase===0?'🎣':f.phase===1||f.phase===6?'…':f.phase===2?'❗':f.phase===3?(item?item.glyph:'🐟'):'💦';
  const cap=f.phase===0?t('浮漂轻轻晃动是在试探，真正猛地下沉（❗）才是咬钩！','Small twitches are nibbles — reel when the float plunges (❗)!')
    :f.phase===1?(q.w<=19?t('漂尾泛出异彩……沉住气，等它咬实！','Colored glint on the float — wait for the real bite!'):t('浮漂立在水面上，耐心等一等，轻点试探先别动竿','Float is upright — ignore light twitches and wait'))
    :f.phase===6?t('只是轻点试探！别被骗着提竿，继续盯紧水面……','Just a nibble test — hold steady, keep watching!')
    :f.phase===2?t(`有东西咬钩了！品质 ${q.zh} 区间宽 ${q.w}%——指针进亮区立刻提竿！`,`Biting! ${q.en} zone is ${q.w}% wide — reel when the marker hits the bright band!`)
    :f.phase===3?t('收获啦！可以马上卖工分、吃掉加饱腹，或送给居民朋友。','Caught! Sell for coins, eat for fullness, or gift a friend.')
    :t('鱼跑掉了，再甩一竿盯着漂尾看吧。','It got away — cast again and watch the float.');
  let footer='';
  if(f.phase===0){
    footer=`<button class="btn block" style="background:var(--ink-solid);color:var(--lime);height:50px;font-size:15px" data-act="fishCast">🎣 ${t('甩竿开钓','Cast line')}</button>`;
  }else if(f.phase===1||f.phase===6||f.phase===2){
    footer=`${f.phase===2?`<div class="fish-zonebar" id="fishZoneBar"><div class="fish-safe" id="fishSafe" style="left:${zone[0]}%;width:${(zone[1]-zone[0])}%;background:${q.col}"></div><div class="fish-mark" id="fishMark"></div></div>`:''}
      <button class="btn block" style="margin-top:${f.phase===2?'10':'0'}px;height:${f.phase===2?'54':'44'}px;font-size:${f.phase===2?'16':'13'}px;background:${f.phase===2?'var(--lime)':'var(--paper2)'};color:${f.phase===2?'#14231D':'var(--ink2)'}" data-act="fishReel">${f.phase===2?'⚡ '+t('提竿！（看准亮区）','⚡ Reel in!'):t('提竿（未咬钩，慎点）','Reel (not biting yet)')}</button>`;
  }else{
    const price=item?TD_AG.priceOf(item.id):0;
    const canEat=item&&((TD_AG.FOOD&&TD_AG.FOOD[item.id])||(TD_AG.DRINK&&TD_AG.DRINK[item.id]));
    const bagHas=f.itemId&&town&&town.agents.bagCount(f.itemId)>0;
    footer=`${f.consumed?`<div class="info-line" style="color:var(--teal);font-weight:700">✅ ${esc(f.consumed)}</div>`:(bagHas&&item?`<div style="display:flex;gap:6px;flex-wrap:wrap;margin-bottom:8px">
        <button class="btn soft" style="flex:1" data-act="fishSell">💰 ${t('卖 +','Sell +')}${price}</button>
        ${canEat?`<button class="btn soft" style="flex:1" data-act="fishEat">🍽 ${t('吃掉','Eat')}</button>`:''}
        <button class="btn soft" style="flex:1" data-act="fishGiftToggle">${f.giftOpen?'▴':'🎁 '+t('送朋友')}</button>
      </div>`:'') }
      ${f.giftOpen&&!f.consumed&&bagHas?`<div style="display:flex;gap:5px;flex-wrap:wrap;margin-bottom:10px">${town.agents.people.map(p=>`<button class="chip" data-act="fishGiftTo" data-arg="${p.def.id}">${esc(p.def.zh)}</button>`).join('')}</div>`:''}
      <div style="display:flex;gap:8px"><button class="btn" style="flex:1.3;background:var(--ink-solid);color:var(--lime)" data-act="fishAgain">${t('再钓一竿','Cast again')}</button><button class="btn soft" style="flex:1" data-act="fishDone">${t('收竿','Done')}</button></div>`;
  }
  const qbar=Object.keys(FISH_QS).map(k=>{const qq=FISH_QS[k];return `<span style="flex:1;background:${qq.bg};color:${qq.fg};border-radius:8px;padding:4px 2px;text-align:center;font-size:10px;font-weight:700">${t(qq.zh,qq.en)} ${qq.w}%</span>`;}).join('');
  return `<div class="chat-head"><div style="flex:1"><b>${t('池塘边 · 看漂提竿','Watch-bite Fishing')}</b><small>${t('没有连点稳线：看漂抓时机，品质越高区间越窄','Pure float watching — no tap-steady; rarer fish have narrower zones')}</small></div><button class="btn soft sm" data-act="fishDone" aria-label="close">✕</button></div>
    <div class="fish-pond" style="border-radius:20px;background:linear-gradient(180deg,#0F3D57,#1D6D8E);height:108px;position:relative;display:grid;place-items:center;margin-bottom:10px;overflow:hidden"><div style="font-size:38px">${emoji}</div><div style="position:absolute;bottom:0;left:0;right:0;background:rgba(11,31,32,.9);color:#FFF6D6;font-size:11px;font-weight:700;padding:6px 8px;text-align:center">${esc(cap)}</div></div>
    <div style="display:flex;gap:4px;margin-bottom:10px">${qbar}</div>
    ${f.line?`<div style="font-size:12px;line-height:1.6;margin-bottom:10px;color:var(--ink)">${esc(t(f.line.zh,f.line.en))}</div>`:''}
    ${f.phase===3&&item?`<div style="margin-bottom:10px;font-weight:700;color:var(--ink)">${item.glyph} ${esc(t(item.zh,item.en))} · <span style="background:${q.bg};color:${q.fg};border-radius:8px;padding:2px 7px;font-size:11px">${t(q.zh,q.en)}</span></div>`:''}
    ${footer}`;
}
function refreshFish(){ openModal(fishHtml()); }
function stopFishTimers(){ clearTimeout(fishTimer); fishTimer=null; if(fishTick2){clearInterval(fishTick2);fishTick2=null;} }
function startFishCast(){
  if(!fishState||!town) return; stopFishTimers();
  const qk=fishRollQuality(), q=FISH_QS[qk];
  fishState={phase:1,qKey:qk,center:50,line:null,itemId:null,bites:q.w<=19?1:(Math.random()<0.35?1:0),biteStart:0,giftOpen:false,consumed:null};
  refreshFish();
  const waitNext=(ms)=>{
    clearTimeout(fishTimer);
    fishTimer=setTimeout(()=>{
      if(!fishState) return;
      if(fishState.bites>0){ fishState.bites--; fishState.phase=6; refreshFish(); fishTimer=setTimeout(()=>{ if(fishState&&fishState.phase===6){ fishState.phase=1; refreshFish(); waitNext(900+Math.random()*1100); } },620); }
      else {
        const hw=q.w/2, minC=hw+6, maxC=94-hw;
        fishState.center=minC+(maxC-minC)*Math.random();
        fishState.phase=2; fishState.biteStart=Date.now(); refreshFish();
        fishTick2=setInterval(()=>{
          if(!fishState||fishState.phase!==2){ clearInterval(fishTick2); fishTick2=null; return; }
          const m=$('#fishMark'); if(m) m.style.left=fishMarkerAt(Date.now()-fishState.biteStart,fishState.qKey)+'%';
        },28);
        fishTimer=setTimeout(()=>{ if(fishState&&fishState.phase===2){ stopFishTimers(); fishState.phase=4; fishState.line={zh:'浮漂浮回原位，这条鱼偷吃完饵溜走了。',en:'The float rose back — the fish took the bait and slipped away.'}; playSfx('fail'); refreshFish(); } },q.ms);
      }
    },ms);
  };
  waitNext(1400+Math.random()*1700);
}
function reelFishOnce(){
  if(!fishState||!town) return;
  if(fishState.phase===1||fishState.phase===6){
    stopFishTimers(); fishState.phase=4;
    fishState.line={zh:'提竿太早啦，鱼还没咬实就被惊跑了！看到 ❗ 再提。',en:'Too early — the fish was startled before biting. Reel on ❗!'};
    playSfx('fail'); refreshFish(); return;
  }
  if(fishState.phase!==2) return;
  const qk=fishState.qKey, q=FISH_QS[qk];
  const m=fishMarkerAt(Date.now()-fishState.biteStart,qk), z=fishZoneOf(fishState);
  stopFishTimers();
  if(m<z[0]||m>z[1]){
    fishState.phase=4; fishState.line={zh:'指针没落在亮区里，鱼吐钩跑了。再试一次！',en:'Marker outside the bright zone — it got away.'};
    playSfx('fail'); refreshFish(); return;
  }
  const pool=FISH_POOL.filter(x=>x.q===qk); const sp=pool[Math.floor(Math.random()*pool.length)];
  town.agents.addItem(sp.id,1); town.agents.bump(Date.now(),'fish_good'); town.agents.bump(Date.now(),'fish_any');
  const perfect=Math.abs(m-(z[0]+z[1])/2)<=(z[1]-z[0])*0.19;
  if(perfect){ S.focus.coins=(S.focus.coins||0)+Math.max(1,Math.round(TD_AG.priceOf(sp.id)*0.3)); save(); }
  fishState.itemId=sp.id; fishState.phase=3; fishState.consumed=null;
  fishState.line={zh:(perfect?'完美提竿正中甜心区！额外奖励工分。':'提竿命中！')+'钓到了 '+TD_AG.itemOf(sp.id).zh+'，已放进鱼篓。',en:'Landed a '+TD_AG.itemOf(sp.id).en+'! Kept in your creel.'};
  worldNote('fish',{id:sp.id}); playSfx('fish'); refreshFish(); render();
}
function openFish(){ ensureTown(); stopFishTimers(); fishState={phase:0,qKey:'common',center:50,line:null,itemId:null}; refreshFish(); }
function closeFish(){ stopFishTimers(); fishState=null; closeModal(); }

function renderManual(tab){
  const owned=new Set(S.focus.owned||[]), coins=S.focus.coins||0;
  if(tab===0){
    let out='';
    TD.TIERS.forEach((tr,ti)=>{
      const list=TD.CRAFTS.filter(c=>c.tier===ti+1); const unlocked=list.some(c=>owned.has(c.id));
      out+=`<div style="display:flex;align-items:center;margin:10px 0 2px"><b style="font-size:12px;color:${unlocked?'var(--teal)':'var(--ink2)'}">${ti+1} · ${t(tr[0],tr[1])}</b><span class="info-line" style="margin:0 0 0 auto">${unlocked?t('已开工','Unlocked'):t('攒工分可开','Save coins to unlock')}</span></div>`;
      list.forEach(c=>{const has=owned.has(c.id), ok=coins>=c.cost; out+=`<div class="craft"><div class="ci" style="background:${has?c.hex:c.hex+'28'};color:${has?'#fff':c.hex}">${c.glyph}</div><div class="cm"><b>${esc(t(c.zh,c.en))}</b><small>${esc(t(c.descZh,c.descEn))}</small></div>${has?`<span class="own">✓ ${t('已摆上','On display')}</span>`:`<button class="buy" ${ok?'':'disabled'} data-act="buyCraft" data-arg="${c.id}">${c.cost} ${t('工分','coins')}</button>`}</div>`;});
    });
    return out;
  }
  if(tab===1){
    const td=todayIso(), todayMin=todayMinutes();
    return QUESTS.map((q,i)=>{const done=todayMin>=q[1], claimed=(S.focus.quests||[]).includes(td+'|'+q[0]); return `<div style="display:flex;align-items:center;gap:10px;padding:8px 0"><div style="flex:1"><b style="font-size:12px">${t(q[3],q[4])}</b><div class="progress" style="height:5px;margin:5px 0 0"><i style="width:${Math.min(100,Math.round(todayMin/q[1]*100))}%;background:${done?'var(--teal)':'var(--coral)'}"></i></div></div>${claimed?`<span class="info-line" style="margin:0">${t('已领','Claimed')}</span>`:`<button class="chip ${done?'on':''}" ${done?'':'disabled'} data-act="claimQuest" data-arg="${i}">+${q[2]} ${t('工分','coins')}</button>`}</div>`;}).join('');
  }
  return [t('专注 1 分钟 = 1 工分；单次满 25 分钟再 +10，满 50 分钟再 +10','1 focus minute = 1 coin; +10 at 25 min and another +10 at 50 min'),t('强制模式工分 ×1.2；放弃或中断不发工分，并按规则扣工分','Enforced mode coins ×1.2; giving up or interruption earns nothing and deducts coins'),t('工分只用于兑换作坊器物，不能充值、不可转赠、不联网交易','Coins only trade for workshop crafts — no top-up, transfer or online trading'),t('经验每 100 点升一级；每 4 件器物小镇升一档，新作坊和室内才会开门','Every 100 exp levels up once; every 4 crafts raises town tier and opens new rooms')].map(x=>`<div class="info-line" style="color:var(--ink2);margin-top:8px">• ${x}</div>`).join('');
}
function setDuration(m){UI.duration=m; render();}
function customDuration(){
  openModal(`<h3>${t('自定义专注时长','Custom focus length')}</h3><div class="msub">${t('可填 5–180 分钟（最长 3 小时）。满 25 分钟 +10，满 50 分钟再 +10 工分。','5–180 minutes (max 3 h). +10 coins at 25 min and another +10 at 50 min.')}</div>
    <input class="field num" id="customDur" inputmode="numeric" style="font-size:18px;font-weight:800" placeholder="${t('例如 90 或 120','e.g. 90 or 120')}" value="${UI.duration||25}">
    <div class="chips" style="margin-top:8px">${[30,90,120,150].map(v=>`<button class="chip" data-act="setCustomInput" data-arg="${v}">${v}</button>`).join('')}</div>
    <div class="foot"><button class="btn soft" data-act="closeModal">${t('取消','Cancel')}</button><button class="btn" data-act="saveCustomDuration">${t('确定','OK')}</button></div>`);
}
function saveCustomDuration(){const v=parseInt(($('#customDur')?.value||'').trim(),10); if(!(v>=5&&v<=180)){toast(t('请输入 5–180 之间的分钟数','Enter a number from 5 to 180'));return;} UI.duration=v; closeModal(); render(); toast(t(`专注时长设为 ${v} 分钟`,`Focus length set to ${v} min`));}
function pickFocusTask(){
  const cands=sortTasks(S.tasks.filter(x=>!x.done && x.type!=='meeting' && x.type!=='exam' && !(x.time && !x.isDeadline)));
  openModal(`<h3>${t('今天专注做什么','What to focus on')}</h3><div class="msub">${t('只抽要完成的作业 / 任务；会议、考试和固定时刻日程不会进入抽签池。','Only homework/tasks to finish; meetings, exams and fixed-time events are excluded.')}</div>
    <button class="btn soft block" data-act="randomFocusTask">🎲 ${t('随机抽一项要完成的作业/任务','Pick one at random')}</button>
    <button class="btn soft block" style="margin-top:7px" data-act="clearFocusTask">${t('自由专注（不挂任务）','Free focus (no task)')}</button>
    <div style="margin-top:10px">${cands.slice(0,10).map((x,i)=>`<button class="btn soft block" style="margin-top:6px;justify-content:flex-start;font-weight:700;font-size:12.5px" data-act="chooseFocusTask" data-arg="${i}">${esc(x.title)}</button>`).join('')}</div>
    <div class="foot"><button class="btn ghost" data-act="closeModal">${t('关闭','Close')}</button></div>`);
  UI._pickList=cands.slice(0,10).map(x=>x.title);
}
function chooseFocusTask(i){ const arr=UI._pickList||[]; if(arr[i]){UI.focusTask=arr[i];} closeModal(); render(); }
function randomFocusTask(){ const arr=UI._pickList||S.tasks.filter(x=>!x.done&&x.type!=='meeting'&&x.type!=='exam'&&!(x.time&&!x.isDeadline)).map(x=>x.title); if(!arr.length){toast(t('待办里没有要完成的作业/任务，已选自由专注','No homework/task in to-do — free focus'));return;} UI.focusTask=rnd(arr); closeModal(); render(); toast(t('抽到：'+UI.focusTask,'Picked: '+UI.focusTask)); }
function clearFocusTask(){UI.focusTask='';closeModal();render();}
function setMode(on){S.focus.enforced=!!on;save();render();if(on)toast(t('强制模式已选：离开标签页会记录中断；工分 ×1.2','Enforced selected: leaving the tab is logged; coins ×1.2'));}
function focusCta(){ if(focusRunning())return; requestStart(); }
function requestStart(){ if(focusRunning())return; const enforced=!!S.focus.enforced; const dur=UI.duration||25; const task=(UI.focusTask||'').trim()||t('自由专注','Free focus'); const preview=rewardCoins(dur,enforced);
  openModal(`<h3>${t('准备开工','Ready to start')}</h3><div class="msub">${t('先看一眼，再让小家伙开工；倒计时期间可以随时暂停或放弃。','Take a look first — you can pause or give up during the countdown.')}</div>
    <div class="kv"><span>${t('要做的事','Task')}</span><b>${esc(task)}</b></div><div class="kv"><span>${t('专注时长','Length')}</span><b>${t(dur+' 分钟',dur+' min')}</b></div>
    <div class="kv"><span>${t('模式','Mode')}</span><b>${enforced?t('强制模式 · 离开会提醒记录','Enforced · leaving logged & reminded'):t('普通模式 · 到点结算','Normal · settles at end')}</b></div>
    <div class="kv"><span>${t('完成可得','Reward')}</span><b class="num" style="color:var(--teal-text)">${preview} ${t('工分','coins')}</b></div>
    <div class="foot"><button class="btn soft" data-act="closeModal">${t('再想想','Not yet')}</button><button class="btn lime" data-act="beginCountdown">${t('让小家伙开工',"Let's start")}</button></div>`,{noClose:false});
}
function beginCountdown(){
  closeModal(); let n=3; const dur=UI.duration||25, enforced=!!S.focus.enforced, task=(UI.focusTask||'').trim();
  const el=document.createElement('div'); el.className='countdown-mask'; el.innerHTML=`<div><div class="count-down" id="countNum">3</div><b style="font-size:13px">${t('预备 · 让小家伙开工','Ready · starting focus')}</b><div class="info-line" style="color:rgba(255,255,255,.65);margin-top:4px">${t(`${dur} 分钟 · ${enforced?'强制模式':'普通模式'}`,`${dur} min · ${enforced?'Enforced':'Normal'}`)}</div></div>`; document.body.appendChild(el);
  const tm=setInterval(()=>{ n--; const num=$('#countNum'); if(!num){} if(n>0){ if(num) num.textContent=String(n);} else { clearInterval(tm); el.remove(); startFocus(dur,enforced,task); toast(t('专注开始 · 小家伙在刨床前开工了，计时不会停','Focus started — the little one is at the bench; the timer keeps running')); } },1000);
}
function askAbandon(){ openModal(`<h3>${t('要放弃这次专注吗？','Give up this focus session?')}</h3><div class="msub">${t('已专注的时间不结算工分，本次记为一次中断并按规则扣工分。已经走了一段，再坚持一会？','Focused time earns no coins, this counts as an interruption and deducts coins by rule. You have come this far — hold on a little longer?')}</div><div class="foot"><button class="btn soft" data-act="closeModal">${t('继续专注','Keep focusing')}</button><button class="btn coral" data-act="confirmAbandon">${t('仍然放弃','Give up anyway')}</button></div>`); }

/* ============================== 横屏全屏游玩 ============================== */
let landTimer=null;
function openLandscape(){
  if(UI.landscape)return; ensureTown(); UI.landscape=true; if(townHudTimer){clearInterval(townHudTimer);townHudTimer=null;} town.detach(); town.joyX=0; town.joyY=0;
  const root=$('#landRoot');
  root.innerHTML=`<div class="landscape" id="landOverlay">
    <canvas id="landCanvas"></canvas>
    <div class="land-top"><div class="pill-dark" id="landHud"></div><button class="pill-dark" data-act="openBag" style="margin-left:6px;pointer-events:auto">🎒 <span id="landBagN">${bagCount()}</span></button><span style="flex:1"></span><button class="land-close" data-act="closeLandscape" aria-label="exit">✕</button></div>
    <div class="land-hud" id="landClockWrap"></div>
    <div class="joy" id="joy"><div class="knob" id="joyKnob"></div></div>
    <div class="land-act"><div class="prompt" id="landPrompt"></div><button class="big-act" id="landAct" data-act="townAct">${t('互动','Act')}</button></div>
  </div>`;
  const cv=$('#landCanvas'); town.attach(cv,focusOpts());
  // 摇杆
  const joy=$('#joy'), knob=$('#joyKnob');
  const setJoy=(e)=>{ const r=joy.getBoundingClientRect(); const cx=r.left+r.width/2, cy=r.top+r.height/2; let dx=(e.clientX-cx)/(r.width/2), dy=(e.clientY-cy)/(r.height/2); const l=Math.hypot(dx,dy); if(l>1){dx/=l;dy/=l;} town.breakAuto(); town.joyX=dx; town.joyY=dy; knob.style.transform=`translate(calc(-50% + ${dx*36}px), calc(-50% + ${dy*36}px))`; };
  let jid=null;
  joy.addEventListener('pointerdown',e=>{ jid=e.pointerId; joy.setPointerCapture(e.pointerId); setJoy(e); e.preventDefault(); });
  joy.addEventListener('pointermove',e=>{ if(jid===e.pointerId) setJoy(e); });
  const endJoy=()=>{ jid=null; town.joyX=0; town.joyY=0; knob.style.transform='translate(-50%, -50%)'; };
  joy.addEventListener('pointerup',endJoy); joy.addEventListener('pointercancel',endJoy);
  // 进入全屏与横屏（移动端支持时）
  try{ const el=document.documentElement; if(el.requestFullscreen) el.requestFullscreen().catch(()=>{}); if(screen.orientation&&screen.orientation.lock) screen.orientation.lock('landscape').catch(()=>{}); }catch(e){}
  if(landTimer)clearInterval(landTimer); landTimer=setInterval(updateLandHud,250); updateLandHud();
}
function updateLandHud(){
  if(!UI.landscape||!town)return; const near=town.near();
  const hud=$('#landHud'); if(hud) hud.innerHTML=townHudText();
  const lp=$('#landPrompt'), lb=$('#landAct'); if(lp) lp.textContent=near?t(near.zh,near.en):t('走近居民或门口可互动','Walk near a resident or a door'); if(lb) lb.style.background=near?'var(--lime)':'#6E7F79';
  const lbn=$('#landBagN'); if(lbn) lbn.textContent=String(bagCount());
  const cw=$('#landClockWrap'); if(cw){ if(focusRunning()){ const sec=remainSec(); cw.innerHTML=`<div class="pill-dark"><span style="display:inline-block;width:7px;height:7px;border-radius:50%;background:${focusPaused()?'#E89A1C':'var(--lime)'};margin-right:6px"></span><b>${focusPaused()?t('已暂停','Paused'):t('专注中','Focusing')}</b> · ${pad(Math.floor(sec/60))}:${pad(sec%60)} · ${t('已完成 '+Math.round(focusProgress()*100)+'%',Math.round(focusProgress()*100)+'% done')}</div>`; } else cw.innerHTML=''; }
}
function closeLandscape(){
  if(!UI.landscape)return; UI.landscape=false; town.joyX=0; town.joyY=0; town.breakAuto(); if(town){town.detach();}
  $('#landRoot').innerHTML=''; if(landTimer){clearInterval(landTimer);landTimer=null;}
  try{ if(screen.orientation&&screen.orientation.unlock) screen.orientation.unlock(); if(document.fullscreenElement&&document.exitFullscreen) document.exitFullscreen().catch(()=>{}); }catch(e){}
  render();
}

/* ============================== 局域网一起专注 ============================== */
function roomBase(){
  if(UI.roomMode==='host') return location.origin;
  let a=(UI.roomAddr||'').trim(); if(!a) return ''; if(!/^https?:/.test(a)) a='http://'+a; return a.replace(/\/+$/,'');
}
function roomInner(){
  const r=UI.room;
  let h=`<div class="info-line">${t('同一 WiFi / 热点下：手机 App 开房后，电脑和 iPhone 在浏览器打开房间地址即可加入；也可以运行电脑端 server.mjs 开房，Android 与网页都能进。只同步昵称、等级、是否专注与任务标题。','On the same Wi-Fi/hotspot: host from the Android app and desktop/iPhone browsers just open the room address; or run desktop server.mjs to host, and both Android and web can join. Only nickname, level, focusing state and task title are shared.')}</div>`;
  if(UI.roomMode==='host'){
    const url=`http://${location.hostname||'localhost'}${location.port?':'+location.port:''}`;
    h+=`<div class="search-row" style="margin-top:9px"><div style="flex:1;min-width:0"><div class="info-line" style="margin:0">${t('房间地址（发给同学 App / 浏览器打开）','Room address (send to friends for app or browser)')}</div><b class="num" style="font-size:13px;word-break:break-all">${esc(url)}</b></div><button class="btn sm" style="background:var(--coral-soft);color:var(--coral)" data-act="stopHost">${t('关房','Close')}</button></div>`;
  } else if(UI.roomMode==='join'){
    h+=`<div class="search-row" style="margin-top:9px"><span>🔗</span><input id="roomAddrInput" placeholder="${t('填房主地址，如 192.168.1.5:8765','Host address, e.g. 192.168.1.5:8765')}" value="${esc(UI.roomAddr||'')}"><button class="btn sm" data-act="joinRoom">${t('重新连接','Reconnect')}</button><button class="btn sm soft" data-act="leaveRoom">${t('退出','Leave')}</button></div>`;
  } else {
    h+=`<div class="search-row" style="margin-top:9px"><span>🔗</span><input id="roomAddrInput" placeholder="${t('填房主地址，如 192.168.1.5:8765','Host address, e.g. 192.168.1.5:8765')}"><button class="btn sm" data-act="joinRoom">${t('加入','Join')}</button><button class="btn sm soft" data-act="startHost">${t('本机开房','Host here')}</button></div>
      <div class="info-line">${t('电脑端（Windows / macOS / Linux）运行 server.mjs 后可从本机开房；从 GitHub Pages 打开时受 HTTPS 混合内容限制，加入局域网 http 房间需用电脑端 serve 的地址打开本页。','Hosting needs desktop server.mjs (Windows/macOS/Linux). Opened from GitHub Pages (HTTPS), joining an http LAN room may be blocked by mixed-content rules — open this page from the desktop server address instead.')}</div>`;
  }
  if(r){
    const hostLine=r.name?`${r.name} · ${r.focusing?t('专注中','Focusing'):t('在线','Online')}${r.focusing?` · ${t('剩','')} ${Math.floor((r.remainSec||0)/60)}:${pad((r.remainSec||0)%60)}`:''}${r.enforced?t(' · 强制模式',' · Enforced'):''}`:t('等待房主开始专注…','Waiting for the host to focus…');
    h+=`<div class="kv" style="margin-top:8px;border-bottom:0;padding-bottom:2px"><span style="color:var(--teal-text);font-weight:800;font-size:11px">${esc(hostLine)}</span><small style="color:var(--ink3)">${UI.roomMode==='host'?t('我的房间','My room'):t('已加入','Joined')}</small></div>`;
    const list=(r.participants||[]).map(p=>`<div class="room-peer"><div class="av">${esc(String(p.name||'?').slice(0,1))}</div><div style="flex:1;min-width:0"><b>${esc(p.name)}${p.source==='web'?t(' · 网页',' · web'):''}</b><small>${t(`Lv.${p.level||1} · 累计 ${p.minutes||0} 分钟`,`Lv.${p.level||1} · ${p.minutes||0} min`)}${p.focusing&&p.task?' · '+esc(p.task):''}</small></div><span class="tag ${p.focusing?'on':''}">${p.focusing?t('专注中','Focusing'):t('在线','Online')}</span></div>`).join('');
    h+=`<div class="room-list" id="roomList">${list||''}</div>`;
  }
  return h;
}
async function apiFetch(base,path,timeout=3500){
  const ctrl=new AbortController(); const tm=setTimeout(()=>ctrl.abort(),timeout);
  try{ const r=await fetch(base+path,{signal:ctrl.signal,cache:'no-store'}); if(!r.ok) throw new Error('HTTP '+r.status); return await r.json(); } finally{ clearTimeout(tm); }
}
function stopRoomTimers(){ if(roomTimer){clearInterval(roomTimer);roomTimer=null;} }
function startHostRoom(){
  if(!/^https?:$/.test(location.protocol)&&location.protocol!=='file:'){}
  // 先探测同源 Node 主机
  apiFetch(location.origin,'/api/ping',1800).then(()=>{
    UI.roomMode='host'; UI.roomAddr=''; stopRoomTimers();
    const push=async()=>{
      if(UI.roomMode!=='host')return;
      const a=S.active; const q=new URLSearchParams({name:S.name||t('同学','Classmate'),level:String(level()),minutes:String(S.focus.minutes||0),focusing:a&&!focusPaused()?'1':'0',paused:focusPaused()?'1':'0',remainSec:String(a?remainSec():0),totalSec:String(a?totalSec():0),enforced:a&&a.enforced?'1':'0',taskTitle:a?(a.task||''):'',hx:String(town?Math.round(town.px):300),hy:String(town?Math.round(town.py):186)});
      try{ UI.room=await apiFetch(location.origin,'/api/host?'+q.toString()); patchRoomBox(); }catch(e){}
    };
    push(); roomTimer=setInterval(push,2000); if(UI.tab==='focus'){ render(); }
    toast(t('已在本机开房 · 把地址发给同一 WiFi 的同学','Room hosted — send the address to friends on the same Wi-Fi'));
  }).catch(()=>{
    toast(t('当前页面不是电脑端 server.mjs 提供的，无法开房；可填别人地址加入，或运行 server.mjs 后再开房','This page is not served by desktop server.mjs, so it cannot host; join an address or run server.mjs to host'));
  });
}
async function joinRoom(){
  const inp=$('#roomAddrInput'); const addr=((inp&&inp.value)||UI.roomAddr||'').trim(); if(!addr){toast(t('先填房主给的地址，如 192.168.1.5:8765','Enter the host address, e.g. 192.168.1.5:8765'));return;}
  UI.roomAddr=addr; const base=roomBase(); stopRoomTimers(); UI.roomMode='join';
  const beat=async()=>{
    if(UI.roomMode!=='join')return; const a=S.active; const q=new URLSearchParams({name:S.name||t('同学','Classmate'),focus:(a&&!focusPaused())?'1':'0',task:a?(a.task||''):'',level:String(level()),minutes:String(S.focus.minutes||0),source:'web',gx:String(town?Math.round(town.px):300),gy:String(town?Math.round(town.py):186)});
    try{ UI.room=await apiFetch(base,'/api/heartbeat?'+q.toString()); patchRoomBox(); }catch(e){ toast(t('连接失败：确认同一 WiFi 且房主还开着房间','Connection failed — check same Wi-Fi and that the host room is still open')); stopRoomTimers(); UI.roomMode=''; }
  };
  try{ UI.room=await apiFetch(base,'/api/heartbeat?'+new URLSearchParams({name:S.name||t('同学','Classmate'),focus:'0',task:'',level:String(level()),minutes:String(S.focus.minutes||0),source:'web',gx:String(town?Math.round(town.px):300),gy:String(town?Math.round(town.py):186)})); UI.roomMode='join'; patchRoomBox(); roomTimer=setInterval(beat,2500); toast(t('已加入房间','Joined the room')); }catch(e){ UI.roomMode=''; toast(t('连接失败：地址不对或不在同一 WiFi','Connection failed — wrong address or not on the same Wi-Fi')); }
  if(UI.tab==='focus') render();
}
function leaveRoom(){ stopRoomTimers(); UI.roomMode=''; UI.room=null; UI.roomAddr=''; render(); toast(t('已退出房间','Left the room')); }
function syncRoomPeers(){ try{ if(town&&town.setPeers){ const ps=(UI.room&&UI.room.participants)||[]; town.setPeers(UI.roomMode?ps.filter(p=>p&&p.name&&p.name!==(S.name||'')).slice(0,6):[]); } }catch(e){} }
function patchRoomBox(){ const box=$('#roomBox'); if(box) box.innerHTML=roomInner(); syncRoomPeers(); }

/* ============================== 小朝电子宠物（v2.1 可养成） ============================== */
const PET_FORMS=[['bun','团子','Bun'],['cat','小猫','Cat'],['chick','小鸡','Chick'],['puppy','小狗','Puppy'],['fox','小狐','Fox']];
const PET_STAGES=[[0,'蛋壳期','Hatchling','🥚'],[60,'幼崽','Baby','🐣'],[180,'小少年','Kid','🌱'],[420,'大孩子','Big kid','🌳'],[900,'守护者','Guardian','🛡']];
function petStage(){ const e=S.pet.exp||0; let k=0; for(let i=0;i<PET_STAGES.length;i++) if(e>=PET_STAGES[i][0]) k=i; const cur=PET_STAGES[k], nx=PET_STAGES[k+1]; return {k,cur,next:nx,exp:e,pct:nx?Math.max(0,Math.min(100,Math.round((e-cur[0])/(nx[0]-cur[0])*100))):100}; }
function petGain(n){ n=n|0; if(n<=0) return; const st=worldStore(); if(st){ st.addExp(n); const w=st.snapshot(); S.pet.exp=w.pet.exp; } else { S.pet.exp=(S.pet.exp||0)+n; } save(); pushWorld(); }
function petFormName(f){ const x=PET_FORMS.find(v=>v[0]===f); return x?t(x[1],x[2]):String(f||''); }
function petFormIndex(){ const i=PET_FORMS.findIndex(v=>v[0]===S.pet.form); return i<0?0:i; }
function mascotTips(){
  const td=todayIso(), pending=S.tasks.filter(x=>x.date===td&&!x.done).length, checked=S.checkins.includes(td), st=streak(), fm=todayMinutes(), h=new Date().getHours();
  return [
    pending>0?t(`今天还有 ${pending} 件待完成，先挑最小的一件开头？`,`${pending} things left today — start with the smallest one?`):(S.tasks.some(x=>x.date===td)?t('今天的安排都完成了，去小镇逛一圈奖励自己。','Today\'s list is clear — take a stroll in town as a reward.'):t('今天还没安排，点下方橙色「拆解」把脑子里的句子倒出来。','Nothing planned yet — tap the orange Capture button and dump a sentence.')),
    fm>0?t(`今天已专注 ${fm} 分钟，再满 ${(25-fm%25)%25} 分钟就多一份订单奖励。`,`${fm} min focused today — ${(25-fm%25)%25} more min for another order reward.`):t('点「开始专注」就能开工，不用先跑图；想亲手去作坊，就点「横屏游玩」。','Tap Start focus to begin — no walking needed; use Landscape to walk to the bench yourself.'),
    checked?t(`已连续签到 ${st} 天，保持住。`,`Checked in ${st} day(s) — keep it going.`):t('今天还没签到，花三秒点亮连续天数，小朝还能 +15 成长。','Not checked in yet — three seconds keeps your streak alive and gives Xiaochao +15 growth.'),
    h<11?t('上午头脑最清醒，把最难的作业放前面。','Mornings are clearest — put the hardest homework first.'):h<18?t('下午容易困，专注 25 分钟后站起来走两步。','Afternoons drag — stand up and stretch after 25 minutes.'):t('晚上别贪多：今晚只盯一件做完，就比昨天强。','Don\'t overbook tonight — finishing one thing beats yesterday.'),
    t('点地面只走路；进店、聊天、开工都点「横屏游玩」，用摇杆走近后按「互动」。','Tapping the ground only walks; use Landscape for doors, chats and the bench — approach and press Act.'),
    t('回「宿舍 · 家」：在灶台把鲫鱼煮成汤，给爸妈打电话；和居民好感 ≥60 可以表白，之后每天约会。','Go home: cook carp into soup and call your parents; at affinity ≥60 you can confess, then date daily.'),
    t('把课表贴进日历（日历 → 课表），「智能排期」会避开上课时间安插作业和复习。','Paste your timetable into Calendar and Auto plan will schedule homework around your classes.')
  ];
}
const TUT_OLD=null; const TUT=[
  ['嗨，我是小朝，现在可以喂食、抚摸、换形象，还会一点点长大。点我打开养成面板。','Hi, I\'m Xiaochao. You can feed me, pet me, change my look — and I grow. Tap me to open the panel.'],
  ['底部橙色「拆解」：一句话拆成作业、考试、组会，标题会自动去掉口水词和符号，凌晨说的「明天」也算今天。','The orange Capture button splits one sentence into homework, exams and meetings; titles drop filler and symbols, and "tomorrow" said after midnight means today.'],
  ['「专注」直接开始；想在小镇里逛、聊天、进店，就点「横屏游玩」，靠近后按「互动」。点地面只是走路。','Focus starts directly; for the town, chats and doors tap Landscape and press Act when close. Tapping the ground only walks.'],
  ['「日历」里可以导入课表，智能排期自动避开上课；回宿舍（家）能做菜、给爸妈打电话、谈恋爱。去试试吧！','In Calendar you can paste your timetable so Auto plan avoids classes; at home you can cook, call your parents and date. Go explore!']
];
function petSvg(form,mood){
  form=form||S.pet.form; const st=petStage().k; const sc=(st>=4?1.1:st>=3?1.04:st>=2?0.98:st>=1?0.93:0.86);
  const cls='pet-svg'+(mood?' '+mood:'');
  const open=`<svg class="${cls}" style="--ps:${sc}" viewBox="0 0 64 64" aria-hidden="true"><ellipse class="pet-shadow" cx="32" cy="57" rx="15" ry="3" fill="rgba(20,35,29,.18)"/><g class="pet-body">`;
  const close='</g></svg>';
  const eyes=(y,cx1,cx2)=>`<g class="eye"><circle cx="${cx1}" cy="${y}" r="4.4" fill="#fff"/><circle cx="${cx1}" cy="${y}" r="2.2" fill="#1E1A17"/><circle cx="${cx1+0.8}" cy="${y-0.8}" r="0.8" fill="#fff"/></g><g class="eye"><circle cx="${cx2}" cy="${y}" r="4.4" fill="#fff"/><circle cx="${cx2}" cy="${y}" r="2.2" fill="#1E1A17"/><circle cx="${cx2+0.8}" cy="${y-0.8}" r="0.8" fill="#fff"/></g>`;
  if(form==='cat'){
    return open+`<path d="M49 49q9-2 7-11" fill="none" stroke="#E8A24A" stroke-width="4" stroke-linecap="round"/><path d="M18 28l-3-13 12 7z" fill="#E8A24A"/><path d="M46 28l3-13-12 7z" fill="#E8A24A"/><path d="M20 27l-1.6-8 7 4z" fill="#FFC9B8"/><path d="M44 27l1.6-8-7 4z" fill="#FFC9B8"/><ellipse cx="32" cy="38" rx="19" ry="16" fill="#F2A65A"/><ellipse cx="32" cy="44" rx="12" ry="9" fill="#FFF1E0"/>${eyes(35,24,40)}<path d="M29 41l3 2.4 3-2.4" fill="none" stroke="#7A4B2A" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/><ellipse cx="20" cy="41" rx="3" ry="1.8" fill="#FF8A7A" opacity=".5"/><ellipse cx="44" cy="41" rx="3" ry="1.8" fill="#FF8A7A" opacity=".5"/><path d="M18 40h-6M18 43h-5M46 40h6M46 43h5" stroke="#7A4B2A" stroke-width="1.1" stroke-linecap="round" opacity=".55"/><ellipse cx="25" cy="52" rx="4.4" ry="2.6" fill="#E8A24A"/><ellipse cx="39" cy="52" rx="4.4" ry="2.6" fill="#E8A24A"/>`+close;
  }
  if(form==='chick'){
    return open+`<path d="M32 15q-1-6 4-7" fill="none" stroke="#E8A31C" stroke-width="3" stroke-linecap="round"/><ellipse cx="36" cy="9" rx="4" ry="3" fill="#FFD34D"/><ellipse cx="32" cy="37" rx="18" ry="17" fill="#FFD84D"/><ellipse cx="32" cy="43" rx="11" ry="8" fill="#FFF2B8"/>${eyes(34,24,40)}<path d="M28 40l4 3.6 4-3.6-4-1.6z" fill="#FF8A3D"/><ellipse cx="20" cy="40" rx="3" ry="1.8" fill="#FF8A7A" opacity=".55"/><ellipse cx="44" cy="40" rx="3" ry="1.8" fill="#FF8A7A" opacity=".55"/><path d="M22 50v5M27 51v4M37 51v4M42 50v5" stroke="#FF8A3D" stroke-width="2.2" stroke-linecap="round"/><path d="M14 39q-7 1-8 6" fill="none" stroke="#F2C230" stroke-width="4" stroke-linecap="round"/>`+close;
  }
  if(form==='puppy'){
    return open+`<path d="M49 47q8 0 7-8" fill="none" stroke="#9A6A42" stroke-width="4.6" stroke-linecap="round"/><ellipse cx="15" cy="33" rx="5.4" ry="10" fill="#8A5A34" transform="rotate(14 15 33)"/><ellipse cx="49" cy="33" rx="5.4" ry="10" fill="#8A5A34" transform="rotate(-14 49 33)"/><ellipse cx="32" cy="37" rx="18" ry="16" fill="#C98F5A"/><ellipse cx="32" cy="43" rx="11" ry="9" fill="#F6E3C8"/>${eyes(34,24,40)}<ellipse cx="32" cy="41" rx="3.6" ry="2.8" fill="#3A2A22"/><path d="M32 44v2.4M32 46.4q-3 3-5.6 1M32 46.4q3 3 5.6 1" fill="none" stroke="#3A2A22" stroke-width="1.5" stroke-linecap="round"/><path d="M29 50q3 5 6 0" fill="#FF8A8A"/><ellipse cx="20" cy="41" rx="3" ry="1.8" fill="#FF8A7A" opacity=".5"/><ellipse cx="44" cy="41" rx="3" ry="1.8" fill="#FF8A7A" opacity=".5"/>`+close;
  }
  if(form==='fox'){
    return open+`<path d="M50 48q9-1 8-12" fill="none" stroke="#D97B3A" stroke-width="5" stroke-linecap="round"/><ellipse cx="55" cy="38" rx="5" ry="4.4" fill="#FFF4E6"/><path d="M18 30l-3-16 13 8z" fill="#E07A3C"/><path d="M46 30l3-16-13 8z" fill="#E07A3C"/><ellipse cx="32" cy="38" rx="18" ry="16" fill="#F0873F"/><ellipse cx="32" cy="44" rx="10" ry="8.6" fill="#FFF4E6"/>${eyes(35,24,40)}<ellipse cx="32" cy="42" rx="2.8" ry="2.2" fill="#2B2118"/><ellipse cx="20" cy="41" rx="3" ry="1.8" fill="#FF8A7A" opacity=".5"/><ellipse cx="44" cy="41" rx="3" ry="1.8" fill="#FF8A7A" opacity=".5"/>`+close;
  }
  // bun（默认团子）
  return open+`<path d="M32 21v-8" stroke="#0E9B82" stroke-width="3" stroke-linecap="round"/><ellipse cx="27" cy="11" rx="6" ry="3.2" fill="#3F9E6B"/><ellipse cx="37" cy="10" rx="6" ry="3.2" fill="#57B87E"/><rect x="15" y="20" width="34" height="31" rx="14" fill="#2F8F83"/><rect x="22" y="34" width="20" height="12" rx="6" fill="#EAF4E4"/>${eyes(29,25,39)}<path d="M29 36q3 3 6 0" fill="none" stroke="#14231D" stroke-width="1.6" stroke-linecap="round"/><ellipse cx="20" cy="35" rx="3.5" ry="2" fill="#FF6B4A" opacity=".38"/><ellipse cx="44" cy="35" rx="3.5" ry="2" fill="#FF6B4A" opacity=".38"/><ellipse cx="20" cy="51" rx="5" ry="2.6" fill="#17443A"/><ellipse cx="44" cy="51" rx="5" ry="2.6" fill="#17443A"/>`+close;
}
function petIcon(k){
  if(k==='bowl') return `<svg viewBox="0 0 32 32" width="26" height="26"><ellipse cx="16" cy="26" rx="11" ry="2.4" fill="rgba(20,35,29,.18)"/><path d="M4 14h24c0 7-5.4 12-12 12S4 21 4 14z" fill="#E8A31C"/><rect x="3" y="11" width="26" height="4" rx="2" fill="#FFD06A"/><circle cx="11" cy="12" r="2.4" fill="#FF6B4A"/><circle cx="17" cy="11" r="2.2" fill="#3F8F4A"/><path d="M14 4c0 2-2 2.4-2 4.4M19 3.4c0 2-2 2.4-2 4.4" fill="none" stroke="rgba(255,255,255,.85)" stroke-width="1.6" stroke-linecap="round"/></svg>`;
  if(k==='hand') return `<svg viewBox="0 0 32 32" width="26" height="26"><path d="M11 26V14.5a2 2 0 0 1 4 0V12a2 2 0 0 1 4 0v2.5a2 2 0 0 1 4 0V21a6 6 0 0 1-6 6h-2a5 5 0 0 1-4-1z" fill="#F5C99B"/><path d="M8 21c-2-1-3-3-2.4-4.6.6-1.4 2.4-1 3 .6V21z" fill="#F5C99B"/><path d="M13 13v7M17 12.6v7" stroke="rgba(120,80,40,.35)" stroke-width="1.2"/></svg>`;
  return `<svg viewBox="0 0 32 32" width="26" height="26"><path d="M6 25l1.4-6.4L22 4l6 6L13.4 24.6 6 25z" fill="#FFD06A"/><path d="M22 4l6 6 2-2a2.6 2.6 0 0 0 0-3.6l-.4-.4a2.6 2.6 0 0 0-3.6 0L22 4z" fill="#FF8A6E"/><path d="M7.4 18.6l6 6" stroke="rgba(120,80,40,.35)" stroke-width="1.2"/><path d="M6 25l3-.6-2.4-2.4L6 25z" fill="#2B2118"/></svg>`;
}
/* ---------- 小朝高亮式新手引导（coach-mark） ---------- */
const COACH=[
  {sel:['#side [data-act="openCapture"]','.bottom [data-act="openCapture"]'], zh:'底部橙色「拆解」：把一句话拆成作业、考试、会议、任务，标题自动去掉口水词和符号。', en:'The orange Capture button splits a sentence into tasks and strips filler words and symbols.'},
  {sel:['#side [data-arg="calendar"]','.d-item[data-arg="calendar"]'], zh:'「日历」：今日安排、一周概览（左右滑切周、点一天看当天）、课表和智能排期都在里面。', en:'Calendar: today, week overview (swipe weeks, tap a day), timetable and Auto plan.'},
  {sel:['#side [data-arg="focus"]','.d-item[data-arg="focus"]'], zh:'「专注」：选时长直接开始；想在小镇里逛、聊天、进店，就点「横屏游玩」。', en:'Focus starts right away; for the town, chats and shops use Landscape.'},
  {sel:['#mascotRoot .pet'], zh:'我是小朝：点我打开养成面板，可以喂食、摸摸、改名，我会慢慢长大。', en:'I’m Xiaochao — tap me to feed, pet, rename and watch me grow.'}
];
function coachStep(){ return Math.max(0,Math.min(COACH.length-1, UI.coachStep||0)); }
function coachTarget(step){ const sels=COACH[step].sel; let first=null;
  for(const sl of sels){ const el=document.querySelector(sl); if(!el) continue; const r=el.getBoundingClientRect(); if(r.width>2&&r.height>2) return el; if(!first) first=el; }
  return first; }
function renderCoach(){
  let el=document.getElementById('coachRoot');
  if(S.seenTutorial || !S.introDone || gateStage<2 || UI.tab!=='today' || $('.modal-mask') || UI.landscape){ if(el) el.remove(); return; }
  const tgt=coachTarget(coachStep());
  if(!tgt){ if(el) el.remove(); return; }
  const r=tgt.getBoundingClientRect(); if(!r.width){ if(el) el.remove(); return; }
  if(!el){ el=document.createElement('div'); el.id='coachRoot'; document.body.appendChild(el); }
  const step=coachStep(); const c=COACH[step]; const pad=6;
  const below=r.top>window.innerHeight*0.42;
  const ringR=Math.max(r.width,r.height)/2+16;
  el.innerHTML=`<div class="coach-ring" style="left:${r.left+r.width/2-ringR}px;top:${r.top+r.height/2-ringR}px;width:${ringR*2}px;height:${ringR*2}px"></div><div class="coach-hole" style="left:${r.left-pad}px;top:${r.top-pad}px;width:${r.width+pad*2}px;height:${r.height+pad*2}px"></div>
    <div class="coach-tip" style="left:${Math.max(12,Math.min(window.innerWidth-300,r.left+r.width/2-150))}px;${below?'bottom:'+(window.innerHeight-r.top+16)+'px':'top:'+(r.bottom+16)+'px'}">
      <div class="ct-h"><b>${t('小朝 · 新手引导','Xiaochao · guide')} ${step+1}/${COACH.length}</b><button class="x" data-act="coachSkip" aria-label="skip">✕</button></div>
      <div class="ct-t">${esc(t(c.zh,c.en))}</div>
      <div class="ct-f"><span class="step-dots">${COACH.map((_,i)=>`<i class="${i===step?'on':''}"></i>`).join('')}</span><button class="btn sm" data-act="coachNext">${step>=COACH.length-1?t('知道啦','Got it'):t('下一步','Next')}</button></div>
    </div>`;
  try{ tgt.scrollIntoView({block:'nearest'}); }catch(e){}
}
function coachNext(){ UI.coachStep=(UI.coachStep||0)+1; if((UI.coachStep||0)>=COACH.length){ S.seenTutorial=true; save(); UI.coachStep=0; } render(); }
function coachSkip(){ S.seenTutorial=true; save(); UI.coachStep=0; render(); }

/* ---------- v2.7.2 首次使用 · 小朝带路的功能导览（圈出真实控件，逐步指给你看） ---------- */
const TOUR=[
  {tab:'today', sel:['#side [data-act="openCapture"]','#bottom .capture'],
   title:['点这里说一句话','Say it here'],
   body:['橙色「＋」就是「拆解」：把口语原样打进去，例如「明天上午 8 点英语考试，记得带耳机」，朝夕会自动拆成两条并把日期、时间排好，口水词会被去掉。','The orange + is Capture: type a sentence like “English exam at 8 tomorrow, bring earphones” — it splits into two scheduled items and drops filler words.']},
  {tab:'today', sel:['#weekCard'], pad:8,
   title:['周概览：左右滑着看','Week strip'],
   body:['左右滑动换周、点某一天，下面就直接看那天的安排；过去的日期用浅灰显示，深色模式也不刺眼。','Swipe to change weeks; tap a day to see its plan below. Past days stay in soft grey, readable in dark mode too.']},
  {tab:'today', sel:['#view .health-card'], pad:8,
   title:['健康与饮水','Health & water'],
   body:['每喝一杯点「+250」：有 4 秒冷却和上浮动画，连着猛点也不会一次记成一两升；设置里还能开喝水提醒、填手表/手环体征。','Tap +250 per glass: a 4-second cooldown and floating feedback stop accidental double logs; water reminders and watch vitals live in Settings.']},
  {tab:'focus', sel:['#newsCard'], pad:8,
   title:['专注页 · 每日英语新闻','Focus · Daily English'],
   body:['点「开始阅读」读今天这篇内置短文：滑到文末、再点一下生词看中文翻译，就会自动打卡 +5 工分——不用点任何按钮。复习单词做完一轮也自动 +2。','Tap Read now: scroll to the end and tap a word for its meaning — +5 coins are credited automatically. Finishing a review round auto-adds +2.']},
  {tab:'focus', sel:['.town-wrap'], pad:8,
   title:['像素小镇','Pixel town'],
   body:['专注页下半部分就是小镇：点「横屏游玩」进去，木工坊开工、食堂吃饭/后厨帮工、咖啡馆点单、广场套圈、钓鱼、喂猫，都能真的动手。','The lower half is the town: tap Landscape to work at the bench, eat or wash dishes in the canteen, order coffee, toss rings, fish, feed the cat.']},
  {tab:'me', sel:['#view [data-act="openSettings"]'], ask:true,
   title:['设置里的手机 AI 助手','Your phone AI assistant'],
   body:['「我的 → 设置」里能调音效、深浅色、备份与导入；最重要的是「AI 智能体 · MCP 日程同步」——手机里的 AI 助手（小爱同学 / 小布 / Bixby 等）连上后，对它说一句话就能记进朝夕。现在开启吗？','Settings holds sound, theme, backup and more; key is AI agent · MCP sync — once your phone assistant (Xiao Ai etc.) is linked, one sentence logs a schedule. Turn it on now?']}
];
UI.tourStep=UI.tourStep||0;
function closeIntro(){ ['introRoot','tourRoot'].forEach(id=>{ const el=document.getElementById(id); if(el) el.remove(); }); }
function tourStep(){ return Math.max(0,Math.min(TOUR.length-1, UI.tourStep||0)); }
function tourTarget(st){
  for(const sel of st.sel){ let els=[]; try{ els=Array.from(document.querySelectorAll(sel)); }catch(e){} for(const x of els){ const r=x.getBoundingClientRect(); if(r.width>2 && r.height>2) return x; } }
  return null;
}
function renderTour(){
  let el=document.getElementById('tourRoot');
  if(S.introDone || gateStage<2 || $('.modal-mask') || UI.landscape){ if(el) el.remove(); return; }
  const step=tourStep(), st=TOUR[step];
  if(UI.tab!==st.tab){ UI.tab=st.tab; if(st.tab==='me') UI.mePage=(st.ask?'main':UI.mePage); }
  const tgt=tourTarget(st);
  if(!tgt){ if(el) el.remove(); if(!UI._tourRetry){ UI._tourRetry=setTimeout(()=>{ UI._tourRetry=null; try{ renderTour(); }catch(e){} }, 160); } return; }
  if(!el){ el=document.createElement('div'); el.id='tourRoot'; document.body.appendChild(el); }
  const changed=el.dataset.step!==String(step);
  if(changed){
    el.dataset.step=String(step);
    try{ tgt.scrollIntoView({block:'center', inline:'nearest'}); }catch(e){}
  }
  const r=tgt.getBoundingClientRect(); if(!r.width) return;
  const vw=window.innerWidth, vh=window.innerHeight;
  const pad=st.pad!==undefined?st.pad:6;
  const box={l:Math.max(2,r.left-pad), t:Math.max(2,r.top-pad), w:r.width+pad*2, h:r.height+pad*2};
  box.w=Math.min(box.w, vw-box.l-2); box.h=Math.min(box.h, vh-box.t-2);
  const bw=Math.min(350, vw-20);
  const dots=TOUR.map((_,i)=>`<i class="${i===step?'on':''}"></i>`).join('');
  const ask=st.ask?`<div class="tour-ask"><button class="btn sm lime" data-act="introGoMcp" type="button">✅ ${t('好，去设置开启','Open settings')}</button><button class="btn sm soft" data-act="introLater" type="button">${t('以后再说','Later')}</button></div>`:'';
  const nav=st.ask?'':`<div class="tour-nav">${step>0?`<button class="btn sm soft" data-act="tourPrev" type="button">${t('上一步','Back')}</button>`:''}<button class="btn sm lime" data-act="tourNext" type="button">${step===TOUR.length-2?t('下一步 · 设置','Next — Settings'):t('下一步','Next')}</button></div>`;
  el.innerHTML=`<div class="tour-scrim"></div>
    <div class="tour-hole" style="left:${box.l}px;top:${box.t}px;width:${box.w}px;height:${box.h}px;border-radius:${Math.min(24,box.h/2)}px"></div>
    <div class="tour-card">
      <div class="tour-tail"></div>
      <div class="tour-head"><span class="tour-av">${petSvg(S.pet.form)}</span><div class="tour-tt"><b>${esc(t(st.title[0],st.title[1]))}</b><small>${t('小朝带你逛','Xiaochao shows you around')} · ${step+1}/${TOUR.length}</small></div><button class="tour-x" data-act="introLater" aria-label="skip" type="button">✕</button></div>
      <p class="tour-body">${esc(t(st.body[0],st.body[1]))}</p>
      ${ask}
      <div class="tour-foot"><span class="step-dots">${dots}</span>${nav}</div>
    </div>`;
  const card=el.querySelector('.tour-card'); const ch=card.offsetHeight, cw=card.offsetWidth;
  const below=(box.t+box.h+14+ch <= vh-10);
  const top=below ? (box.t+box.h+14) : Math.max(10, box.t-ch-14);
  const left=Math.max(10, Math.min(vw-cw-10, box.l+box.w/2-cw/2));
  card.style.left=left+'px'; card.style.top=top+'px'; card.style.width=bw+'px';
  const tail=el.querySelector('.tour-tail');
  if(tail){ tail.style.left=Math.max(26, Math.min(cw-26, box.l+box.w/2-left-8))+'px'; tail.className='tour-tail '+(top>box.t?'up':'down'); }
  // 点击遮罩不关闭；仅引导卡内按钮可点
}
function tourPlay(){ try{ playSfx('click'); }catch(e){} }
function tourGoto(i){
  const N=TOUR.length; UI.tourStep=Math.max(0,Math.min(N-1,i));
  const st=TOUR[UI.tourStep];
  if(UI.tab!==st.tab){ UI.tab=st.tab; if(st.tab==='me') UI.mePage='main'; window.scrollTo({top:0}); }
  const el=document.getElementById('tourRoot'); if(el) el.dataset.step='';
  render(); tourPlay();
}
function tourFinish(){
  S.introDone=true; S.seenTutorial=true; UI.tourStep=0; save(); closeIntro();
  UI.tab='today'; UI.mePage='main'; render();
}
/* ---------- 日历导出 ICS（手机系统日历可直接导入） ---------- */
function icsEsc(x){ return String(x||'').replace(/[\\;,]/g,m=>'\\'+m).replace(/\n/g,'\\n'); }
function exportICS(){
  const pad2=n=>String(n).padStart(2,'0');
  const lines=['BEGIN:VCALENDAR','VERSION:2.0','PRODID:-//Zhaoxi//Zhaoxi 2.4//CN','CALSCALE:GREGORIAN'];
  S.tasks.forEach(x=>{
    const [y,m,d]=x.date.split('-').map(Number); const [hh,mm]=(x.time||'09:00').split(':').map(Number);
    const st=new Date(y,m-1,d,hh,mm,0); const en=new Date(st.getTime()+60*60000);
    const f=dt=>`${dt.getFullYear()}${pad2(dt.getMonth()+1)}${pad2(dt.getDate())}T${pad2(dt.getHours())}${pad2(dt.getMinutes())}00`;
    lines.push('BEGIN:VEVENT',`UID:${x.id}@zhaoxi`,`DTSTAMP:${f(new Date())}`,`DTSTART:${f(st)}`,`DTEND:${f(en)}`,`SUMMARY:${icsEsc(x.title)}`,'END:VEVENT');
  });
  lines.push('END:VCALENDAR');
  const blob=new Blob([lines.join('\r\n')],{type:'text/calendar;charset=utf-8'});
  const a=document.createElement('a'); a.href=URL.createObjectURL(blob); a.download='朝夕日程.ics'; document.body.appendChild(a); a.click(); a.remove();
  toast(t('已导出 .ics：用手机日历打开即可添加','Exported .ics — open with your phone calendar'));
}
function renderMascot(){
  const root=$('#mascotRoot');
  if(gateStage<2 || UI.tab!=='today' || $('.modal-mask')){ root.innerHTML=''; return; }
  const tips=mascotTips(); const ti=(UI.mascotTip||0)%tips.length;
  const stg=petStage(); const nextTxt=stg.next?t(`再 ${stg.next[0]-stg.exp} 成长升到「${stg.next[1]}」`,`${stg.next[0]-stg.exp} more growth to “${stg.next[2]}”`):t('已经长到最终阶段啦','Fully grown');
  let bub='';
  if(UI.mascotOpen){
    bub=`<div class="bubble pet-panel">
      <div class="bh"><span style="display:grid;place-items:center;width:23px;height:23px;border-radius:8px;background:var(--teal-soft)">🐾</span><span style="flex:1">${t('小朝 · 养成',"Xiaochao · pet")} · ${esc(petFormName(S.pet.form))}</span><span class="x" data-act="mascotClose">✕</span></div>
      <div class="pet-status"><span class="pet-emoji">${stg.cur[3]}</span><div style="flex:1;min-width:0"><b>${esc(S.pet.name)}</b> <small>Lv.${stg.k+1} · ${t(stg.cur[1],stg.cur[2])}</small><div class="pet-exp"><i style="width:${stg.pct}%"></i></div><small>${stg.exp} ${t('成长值','growth')} · ${nextTxt}</small></div></div>
      <div class="pet-acts-icon">
        <button class="pet-act" data-act="mascotFeed" type="button"><span class="pa-img">${petIcon('bowl')}</span><small>${t('喂食 -5','Feed -5')}</small></button>
        <button class="pet-act" data-act="mascotPet" type="button"><span class="pa-img">${petIcon('hand')}</span><small>${t('摸摸','Pet')}</small></button>
        <button class="pet-act" data-act="mascotRename" type="button"><span class="pa-img">${petIcon('pen')}</span><small>${t('改名','Rename')}</small></button>
      </div>
      ${S.petChosen?'' : `<div class="pet-once"><b>${t('给小朝选一个形象（只选一次）','Pick Xiaochao’s form (once only)')}</b><div class="pet-once-row">${PET_FORMS.map(f=>`<button class="pet-pick ${S.pet.form===f[0]?'on':''}" data-act="mascotPickOnce" data-arg="${f[0]}" type="button" aria-label="${esc(t(f[1],f[2]))}"><span class="pp-svg">${petSvg(f[0])}</span><small>${esc(t(f[1],f[2]))}</small></button>`).join('')}</div></div>`}
      <div class="pet-tip">💡 ${esc(t(tips[ti],tips[ti]))}</div>
      <div class="acts"><button class="chip" data-act="mascotGo" data-arg="capture">${t('去拆解','Capture')}</button><button class="chip" data-act="mascotGo" data-arg="focus">${t('去专注','Focus')}</button><button class="chip" data-act="mascotGo" data-arg="calendar">${t('看日历','Calendar')}</button><button class="chip" data-act="mascotTip">${t('换条建议','Next tip')}</button></div>
    </div>`;
  }
  root.innerHTML=`<div class="mascot">${bub}<button class="pet ${UI.petMood||''}" data-act="mascotToggle" aria-label="Xiaochao">${petSvg(S.pet.form,UI.petMood)}${!UI.mascotOpen?'<span class="dot"></span>':''}</button></div>`;
}

/* ============================== v2.6 小镇生活 2.0 ============================== */
function fullnessNow(){
  const L=S.life||(S.life={}); const now=Date.now();
  if(L.fullnessAt==null){ L.fullness=100; L.fullnessAt=now; return 100; }
  const hrs=(now-L.fullnessAt)/3600000;
  return Math.max(0,Math.min(100,(L.fullness==null?100:L.fullness)-hrs*5)); // 每小时掉 5%
}
function setFullness(v){ const L=S.life||(S.life={}); L.fullness=Math.max(0,Math.min(100,v)); L.fullnessAt=Date.now(); }
function addFullness(n){ setFullness(fullnessNow()+n); }
function fullEmoji(f){ return f<25?'🟥':f<50?'🟧':f<80?'🟨':'🟩'; }
function bagCount(){ const ag=ensureAgents(); if(!ag) return 0; return (ag.bagList()||[]).reduce((s,x)=>s+x.count,0); }
function spendCoins(n){ if((S.focus.coins||0)<n){ toast(t(`工分不够（需要 ${n}，现有 ${S.focus.coins||0}）——先去专注赚一点`,`Not enough coins (need ${n}, have ${S.focus.coins||0}) — earn some by focusing`)); return false; } S.focus.coins-=n; save(); return true; }
function eatItem(id, silent){
  const ag=ensureAgents(); if(!ag) return false;
  const r=ag.eatItem(id,Date.now());
  if(!r.ok){ toast(t(r.zh,r.en)); return false; }
  addFullness(r.full); S.life.meals=(S.life.meals||0)+1; S.focus.exp=(S.focus.exp||0)+(r.exp||0);
  const pg=Math.round((r.exp||8)*0.8); petGain(pg,'dish'); save();
  if(!silent) toast(`${r.item.glyph} ${t(r.lineZh,r.lineEn)} ${t(`（饱腹 +${r.full} · 小朝 +${pg}）`,`(fullness +${r.full} · Xiaochao +${pg})`)}`);
  return true;
}
function playEatFx(id, done){
  const it=TD_AG&&TD_AG.itemOf?TD_AG.itemOf(id):{glyph:'🍽',zh:'食物',en:'Food'};
  const F=(TD_AG&&TD_AG.FOOD)||{}, D=(TD_AG&&TD_AG.DRINK)||{}; const info=F[id]||D[id]||{}; const liquid=!F[id]&&!!D[id];
  const el=document.createElement('div'); el.className='eat-fx'; el.id='eatFx';
  el.innerHTML=`<div class="eat-card ${liquid?'eat-liquid':''}"><div class="eat-stage"><span class="eat-bubble">💨</span><span class="eat-bubble b2">✨</span><span class="eat-stick">🥢</span><span class="eat-bowl">${it.glyph||'🍽'}</span><span class="eat-mouth"></span></div><b>${esc(t(it.zh,it.en))}</b><span class="eat-sub" id="eatSub">${t('咬一口…嚼一嚼…','Bite… chew…')}</span><span class="eat-gain" id="eatGain">${t('饱腹 +'+(info.full||0)+' · 小朝成长','full +'+(info.full||0)+' · Xiaochao grows')}</span><div class="eat-digest"><i></i></div><small style="font-size:10px;color:var(--ink3)">${t('正在消化…','Digesting…')}</small></div>`;
  document.body.appendChild(el); playSfx('eat');
  const sub=()=>{ const e=document.getElementById('eatSub'); if(e) e.textContent=t('咽下去了，暖暖的。','Swallowed — warm and cozy.'); };
  setTimeout(sub, 900);
  setTimeout(()=>{ const e=document.getElementById('eatFx'); if(e) e.remove(); done&&done(); }, liquid?1250:1600);
}
function eatWithFx(id, after){
  const ag=ensureAgents(); if(!ag) return;
  if(ag.bagCount(id)<=0){ toast(t('背包里已经没有这一份了','None left in your bag')); return; }
  playEatFx(id, ()=>{ eatItem(id); after&&after(); });
}
function serveFx(id, after){
  const it=TD_AG&&TD_AG.itemOf?TD_AG.itemOf(id):{glyph:'🍽',zh:'餐点',en:'Meal'};
  const el=document.createElement('div'); el.className='serve-fx';
  el.innerHTML=`<div class="serve-card"><div class="serve-steam"><i></i><i></i><i></i></div><div class="serve-bowl">${it.glyph||'🍽'}</div><b>${esc(t(it.zh,it.en))}</b><small>${t('正在打饭…','Serving…')}</small></div>`;
  document.body.appendChild(el); playSfx('click');
  setTimeout(()=>{ el.remove(); after&&after(); }, 820);
}
function openWork(){
  ensureTown(); const td=todayIso(); S.life=S.life||{};
  if(S.life.workDate!==td){ S.life.workDate=td; S.life.workDone=0; }
  const done=S.life.workDone||0, max=5;
  if(done>=max){ openModal(`<h3>🧽 ${t('食堂后厨 · 帮工','Canteen kitchen · shift')}</h3><div class="msub">${t('今天已经帮了 5 次厨，阿姨让你歇会儿，明天再来。','You have done 5 shifts today — take a rest, come back tomorrow.')}</div><div class="empty"><b>${t('今日帮工完成','All shifts done')}</b>${t(`今天靠洗盘子赚了 ${done*10} 工分`,'Earned '+(done*10)+' coins washing dishes today')}</div><div class="foot"><button class="btn soft" data-act="closeModal">${t('好','OK')}</button></div>`); return; }
  if(!UI.work) UI.work={clean:0};
  const clean=UI.work.clean||0; const plates=5;
  openModal(`<h3>🧽 ${t('食堂后厨 · 帮工洗盘子','Canteen kitchen · wash dishes')}</h3><div class="msub">${t('把 5 个盘子刷干净就能领 10 工分，每天最多帮厨 5 次。点一个盘子刷一下。','Scrub 5 plates for 10 coins — up to 5 shifts a day. Tap a plate to scrub it.')}</div>
    <div class="work-progress"><i style="width:${Math.round(clean/plates*100)}%"></i></div>
    <div style="display:flex;justify-content:space-between;font-size:10.5px;color:var(--ink3);margin-bottom:6px"><span>${t('已刷干净','Cleaned')} ${clean}/${plates}</span><span>${t('今日已帮工','Shifts today')} ${done}/${max}</span></div>
    <div class="work-row">${Array.from({length:plates}).map((_,i)=>`<button class="work-plate ${i<clean?'clean':''}" data-act="workScrub" data-arg="${i}" type="button" ${i<clean?'disabled':''} aria-label="plate">🍽</button>`).join('')}</div>
    <div class="info-line">${t('洗完这 5 个，工分 +10；盘子越洗越亮，食堂的饭也更香。','Finish all 5 for +10 coins.')}</div>
    <div class="foot"><button class="btn soft" data-act="closeModal">${t('不干了','Stop')}</button>${clean>0?`<button class="btn lime" data-act="workReset" type="button">${t('重新开始这一轮','Restart round')}</button>`:''}</div>`);
}
function workScrub(i){
  if(!UI.work) UI.work={clean:0};
  if(parseInt(i,10)!==UI.work.clean) return;
  UI.work.clean++;
  playSfx('work');
  if(UI.work.clean>=5){
    const td=todayIso(); S.life=S.life||{}; if(S.life.workDate!==td){ S.life.workDate=td; S.life.workDone=0; }
    S.life.workDone=(S.life.workDone||0)+1; S.focus.coins=(S.focus.coins||0)+10; S.life.workShifts=(S.life.workShifts||0)+1; save();
    UI.work.clean=5; render();
    setTimeout(()=>{ playSfx('coin'); toast(t('盘子全部刷干净啦，阿姨给了 10 工分！','All plates clean — the cook hands you 10 coins!')); UI.work={clean:0}; openWork(); updateTownHud(); }, 380);
  } else { render(); openWork(); updateTownHud(); }
}
let ringRaf=0, ringActive=null;
function stopRingTimer(){ if(ringRaf){ cancelAnimationFrame(ringRaf); ringRaf=0; } ringActive=null; }
function ringDailyCoins(){ const d=todayIso(); if(!S.focus.ringDaily || S.focus.ringDaily.d!==d) S.focus.ringDaily={d, coins:0}; return S.focus.ringDaily.coins||0; }
function openRing(){
  ensureTown(); stopRingTimer();
  const PR=[['🔮','星砂水晶球',0.22,0,10,0.035],['🎁','小八音盒',0.51,0,12,0.035],['🐟','锦鲤玩偶',0.80,0,10,0.035],['🪴','小盆栽',0.36,1,5,0.045],['🎡','七彩风车',0.65,1,6,0.045],['🐱','小猫陶杯',0.89,1,5,0.045]];
  ringActive={PR, left:5, aim:0.5, flying:false, t0:0, landX:0.5, won:new Set(), lastRing:null, msg:t('左右拖动或点击画面瞄准奖品，套中什么抱走什么！','Drag or tap to aim — what you ring is yours!')};
  openModal(`<h3>⭕ ${t('广场套圈摊 · 手准就能中','Ring Toss · Skill Aim')}</h3>
    <div class="msub" id="ringSub"></div>
    <canvas id="ringCanvas" width="640" height="400" style="width:100%;height:auto;border-radius:16px;display:block;touch-action:none;cursor:crosshair"></canvas>
    <input type="range" min="8" max="92" value="50" id="ringSlider" style="width:100%;margin:8px 0">
    <div id="ringMsg" style="font-size:12.5px;font-weight:700;color:var(--teal);line-height:1.5;margin-bottom:8px"></div>
    <button class="btn block" style="height:50px;background:var(--lime);color:#14231D" data-act="ringThrow" type="button" id="ringBtn">${t('扔圈！','Throw!')}</button>
    <div class="foot"><button class="btn soft" data-act="closeModal" type="button">${t('收摊','Done')}</button></div>`);
  const cv=$('#ringCanvas');
  const setAim=e=>{ if(!ringActive||ringActive.flying) return; const r=cv.getBoundingClientRect(); ringActive.aim=Math.max(0.08,Math.min(0.92,(e.clientX-r.left)/r.width)); };
  cv.addEventListener('pointerdown',e=>{ setAim(e); cv.setPointerCapture(e.pointerId); });
  cv.addEventListener('pointermove',e=>{ if(e.buttons) setAim(e); });
  const sl=$('#ringSlider'); if(sl) sl.oninput=()=>{ if(ringActive&&!ringActive.flying){ ringActive.aim=Number(sl.value)/100; } };
  let r0=performance.now();
  function frame(now){
    const st=ringActive; if(!st) return;
    drawRingFrame(cv, st, now);
    const sub=$('#ringSub'), msg=$('#ringMsg'), btn=$('#ringBtn');
    if(sub) sub.textContent=t(`剩余 ${st.left} 圈 · 本局抱走 ${st.won.size} 件 · 今日套圈工分 ${ringDailyCoins()}/24`,`${st.left} rings left · ${st.won.size} prizes · daily coins ${ringDailyCoins()}/24`);
    if(msg) msg.textContent=st.msg;
    if(btn){ btn.textContent=st.flying?t('圈飞行中…','Flying…'):(st.left<=0?t('再来一轮（5 圈）','New round (5 rings)'):t(`扔圈！（剩 ${st.left}）`,`Throw (${st.left})`)); btn.dataset.act=(st.left<=0&&!st.flying)?'openRing':'ringThrow'; }
    ringRaf=requestAnimationFrame(frame);
  }
  ringRaf=requestAnimationFrame(frame);
}
function drawRingFrame(cv, st, now){
  const x=cv.getContext('2d'), w=cv.width, h=cv.height;
  const sky=x.createLinearGradient(0,0,0,h); sky.addColorStop(0,'#BFE8F5'); sky.addColorStop(1,'#EEF7E8');
  x.fillStyle=sky; x.fillRect(0,0,w,h);
  x.fillStyle='#A9D18E'; x.fillRect(0,h*0.44,w,h*0.56);
  // striped awning
  const stripes=12, aw=w*0.88, ax0=w*0.06, awW=aw/stripes;
  for(let k=0;k<stripes;k++){ x.fillStyle=k%2?'#FFF6E8':'#E34D4D'; x.fillRect(ax0+k*awW,h*0.03,awW+1,h*0.13); }
  x.fillStyle='#8A5A34'; x.fillRect(w*0.06-4,h*0.06,7,h*0.82); x.fillRect(w*0.94-4,h*0.06,7,h*0.82);
  x.fillRect(w*0.08,h*0.52,w*0.84,6); x.fillRect(w*0.08,h*0.74,w*0.84,6);
  // prizes (emoji + label)
  x.textAlign='center'; x.font='42px sans-serif';
  st.PR.forEach((p,idx)=>{ const px=p[2]*w, py=(p[3]===0?0.51:0.73)*h; if(st.won.has(idx)){ x.globalAlpha=0.22; x.font='24px sans-serif'; x.fillStyle='#6B4A2E'; x.fillText('已抱走',px,py-12); x.font='42px sans-serif'; } x.globalAlpha=st.won.has(idx)?0.25:1; x.fillText(p[0],px,py); x.globalAlpha=1; });
  const startX=w*0.5, startY=h*0.94;
  if(!st.flying){
    // dotted trajectory preview
    x.fillStyle='rgba(232,86,63,.55)';
    for(let s=0;s<=10;s+=2){ const tt=s/10; const px=startX+(st.aim*w-startX)*tt; const py=startY+(h*0.80-startY)*tt - 4*tt*(1-tt)*h*0.24; x.beginPath(); x.arc(px,py,3,0,Math.PI*2); x.fill(); }
    x.strokeStyle='#E8563F'; x.lineWidth=5; x.beginPath(); x.ellipse(st.aim*w,h*0.80,24,9,0,0,Math.PI*2); x.stroke();
    x.lineWidth=7; x.beginPath(); x.ellipse(startX,startY,28,10,0,0,Math.PI*2); x.stroke();
  } else {
    const p=Math.min(1,(now-st.t0)/760); const px=startX+(st.landX*w-startX)*p; const py=startY+(h*0.80-startY)*p - 4*p*(1-p)*h*0.24;
    x.strokeStyle='#E8563F'; x.lineWidth=7; x.beginPath(); x.ellipse(px,py,26,11,0,0,Math.PI*2); x.stroke();
  }
  if(!st.flying && st.lastRing){
    x.strokeStyle=st.lastRing.hit?'#FF5722':'#E8563F'; x.lineWidth=7; x.beginPath(); x.ellipse(st.lastRing.x*w, st.lastRing.hit?(st.lastRing.y*0.82):h*0.84, 25, 9, 0, 0, Math.PI*2); x.stroke();
  }
}
function ringThrow(){
  const st=ringActive; if(!st||st.flying) return;
  if(st.left<=0) return;
  st.flying=true; st.t0=performance.now(); st.landX=st.aim; const landX=st.landX;
  setTimeout(()=>{
    if(ringActive!==st) return;
    st.flying=false; st.left--;
    let bestIdx=-1, bestD=99;
    st.PR.forEach((p,idx)=>{ if(st.won.has(idx)) return; const d=Math.abs(landX-p[2]); if(d<=p[5]&&d<bestD){ bestD=d; bestIdx=idx; } });
    if(bestIdx>=0){
      const p=st.PR[bestIdx]; st.won.add(bestIdx);
      const daily=ringDailyCoins(); const give=Math.max(0,Math.min(p[4],24-daily));
      if(give>0){ S.focus.coins=(S.focus.coins||0)+give; S.focus.ringDaily.coins=daily+give; save(); }
      st.lastRing={x:p[2],y:(p[3]===0?0.51:0.73)*400,hit:true};
      st.msg='🎯 套中「'+p[1]+'」抱走啦！'+(give>0?` 工分 +${give}`:'（今日套圈工分已满 24，纪念照拿）'); playSfx('coin');
    } else { st.lastRing={x:landX,y:0,hit:false}; st.msg=t('圈落在空地上了，看落点圈微调一下～','Missed the grass mark — adjust aim slightly!'); playSfx('fail'); }
  },760);
}
function readingToday(){ S.reading=S.reading||{date:'',news:0,words:0,reviews:0}; if(S.reading.date!==todayIso()){ S.reading={date:todayIso(),news:0,words:0,reviews:0}; } return S.reading; }
function awardWordCoin(){ const r=readingToday(); if((r.words||0)>=20) return; r.words=(r.words||0)+1; S.focus.coins=(S.focus.coins||0)+1; }
/* ---------- v2.7.2 内置英语短文：读完 + 查词 → 自动打卡（无需按钮） ---------- */
let _newsDict=null;
function newsArticles(){ try{ return (window.NEWS_SEED&&window.NEWS_SEED.articles)||[]; }catch(e){ return []; } }
function newsTodayIndex(){ const arts=newsArticles(); if(!arts.length) return 0; const d=new Date(); const start=new Date(d.getFullYear(),0,0); const day=Math.floor((d-start)/86400000); return ((day%arts.length)+arts.length)%arts.length; }
function newsTodayArticle(){ const arts=newsArticles(); const a=arts[newsTodayIndex()]; return a||{id:'x',level:'CET-4',minutes:3,title:'Daily English',titleZh:'每日英语',paras:[['Loading…','加载中…']],vocab:[]}; }
function normWord(w){ return String(w||'').toLowerCase().replace(/[^a-z]/g,''); }
function newsDictMap(){ if(_newsDict) return _newsDict; _newsDict=new Map(); try{ (VOCAB||[]).forEach(v=>{ if(v&&v.w) _newsDict.set(String(v.w).toLowerCase(), v); }); }catch(e){} return _newsDict; }
function lookupNewsWord(raw, art){
  const key=normWord(raw); if(!key) return null;
  if(art&&art.vocab){ for(const v of art.vocab){ if(normWord(v[0])===key) return {w:v[0], ipa:v[1]||'', pos:v[2]||'', cn:v[3]||''}; } }
  const map=newsDictMap(); if(!map.size) return {w:raw, ipa:'', pos:'', cn:'', miss:true};
  const tries=[key];
  if(key.endsWith("'s")) tries.push(key.slice(0,-2));
  if(key.endsWith('ies')) tries.push(key.slice(0,-3)+'y');
  if(key.endsWith('es')) tries.push(key.slice(0,-2));
  if(key.endsWith('s')) tries.push(key.slice(0,-1));
  if(key.endsWith('ed')){ tries.push(key.slice(0,-2)); tries.push(key.slice(0,-1)); }
  if(key.endsWith('ing')){ tries.push(key.slice(0,-3)); tries.push(key.slice(0,-3)+'e'); }
  if(key.endsWith('ly')) tries.push(key.slice(0,-2));
  if(key.endsWith('er')) tries.push(key.slice(0,-2));
  if(key.endsWith('est')) tries.push(key.slice(0,-3));
  for(const t of tries){ if(t&&map.has(t)){ const v=map.get(t); return {w:v.w, ipa:v.ipa||'', pos:v.pos||'', cn:v.cn||'', base:t!==key?t:''}; } }
  return {w:raw, ipa:'', pos:'', cn:'', miss:true};
}
function newsWordSpans(en){
  return esc(en).replace(/[A-Za-z]+(?:['\u2019\-][A-Za-z]+)*/g, m=>`<span class="nw" data-act="newsWord" data-arg="${m}">${m}</span>`);
}
function stopNews(){ const n=UI.news; if(n&&n.dwellTimer){ clearTimeout(n.dwellTimer); n.dwellTimer=null; } UI.news=null; }
function currentNewsArticle(){ const n=UI.news; if(!n) return null; return newsArticles().find(a=>a.id===n.id)||null; }
function newsModalHtml(art, idx, total){
  const rd=readingToday(); const done=(rd.news||0)>0;
  return `<div class="news-page">
    <div class="news-top"><button class="icon-btn light" data-act="closeNews" aria-label="close" type="button">‹</button>
      <div class="news-heading"><b>${t('每日英语新闻','Daily English News')}</b><small>${esc(art.level||'CET-4')} · ${t(`约 ${art.minutes||3} 分钟`, `${art.minutes||3} min`)}</small></div>
      <span class="news-pill ${done?'ok':''}" id="newsPill">${done?t('今日已打卡 ✓','Checked in ✓'):t('读完+查词自动打卡','Auto check-in')}</span>
    </div>
    <div class="news-scroll" id="newsScroll">
      <div class="news-article-head"><span class="chip on">${esc(art.level||'CET-4')}</span><h2>${esc(art.title)}</h2><p>${esc(art.titleZh||'')}</p></div>
      ${(art.paras||[]).map(pr=>`<div class="news-para"><p class="np-en">${newsWordSpans(pr[0])}</p><p class="np-zh">${esc(pr[1]||'')}</p></div>`).join('')}
      ${(art.vocab&&art.vocab.length)?`<div class="news-vocab"><b>${t('本文生词（点一下看释义）','Key words — tap for meaning')}</b><div class="chips">${art.vocab.map(v=>`<button class="chip" data-act="newsWord" data-arg="${esc(v[0])}" type="button">${esc(v[0])}</button>`).join('')}</div></div>`:''}
      <div class="news-end">${t('—— 已经读到最后啦 ——','— End of article —')}</div>
      <div class="news-src">${esc(window.NEWS_SEED&&window.NEWS_SEED.source||'')}</div>
    </div>
    <div class="news-dic" id="newsDic"></div>
    <div class="news-status" id="newsStatus"></div>
    <div class="news-foot"><button class="btn sm soft" data-act="newsSwap" data-arg="-1" type="button">‹ ${t('上一篇','Prev')}</button><small>${t('读到文末 + 查过生词，自动 +5 工分','Reach the end + look up a word → +5 coins auto')}</small><button class="btn sm soft" data-act="newsSwap" data-arg="1" type="button">${t('下一篇','Next')} ›</button></div>
  </div>`;
}
function refreshNewsStatus(){
  const n=UI.news; if(!n) return;
  const rd=readingToday(); const done=(rd.news||0)>0; const looked=Object.keys(n.looked||{}).length;
  const box=$('#newsStatus');
  if(box){
    box.innerHTML = done
      ? `<span class="ns-ok">✅ ${t('今日已自动打卡 +5 工分','Checked in automatically · +5 coins')}</span><span class="ns-note">${t('每天一篇，明天再来','One a day — come back tomorrow')}</span>`
      : `<span class="ns-chip ${n.scrolledEnd?'on':''}">${n.scrolledEnd?'✓':'○'} ${t('滑到文末','Reached the end')}</span><span class="ns-chip ${looked?'on':''}">${looked?'✓':'○'} ${t('点词查翻译','Looked up a word')}${looked?' · '+looked:''}</span><span class="ns-note">${t('两项完成后自动 +5 工分','Both done → +5 coins automatically')}</span>`;
  }
  const pill=$('#newsPill'); if(pill){ pill.textContent=done?t('今日已打卡 ✓','Checked in ✓'):t('读完+查词自动打卡','Auto check-in'); pill.classList.toggle('ok',done); }
}
function checkNewsComplete(){
  const n=UI.news; if(!n) return false;
  const rd=readingToday(); if((rd.news||0)>0){ refreshNewsStatus(); return true; }
  const looked=Object.keys(n.looked||{}).length;
  const elapsed=Date.now()-(n.startAt||Date.now());
  if(n.scrolledEnd && looked>0 && elapsed<8000){
    if(!n.dwellTimer){ n.dwellTimer=setTimeout(()=>{ n.dwellTimer=null; if(UI.news) checkNewsComplete(); }, 8000-elapsed+80); }
    refreshNewsStatus(); return false;
  }
  if(!(n.scrolledEnd && looked>0)){ refreshNewsStatus(); return false; }
  rd.news=1; S.focus.coins=(S.focus.coins||0)+5; save(); refreshNewsStatus();
  const box=$('#newsStatus'); if(box){ box.classList.add('celebrate'); setTimeout(()=>{ box.classList.remove('celebrate'); }, 1300); }
  playSfx('coin');
  toast(t('读完并查了生词 · 自动打卡 +5 工分','Finished & looked up a word — auto +5 coins'));
  return true;
}
function onNewsScroll(){
  const sc=$('#newsScroll'), n=UI.news; if(!sc||!n) return;
  if(sc.scrollTop + sc.clientHeight >= sc.scrollHeight - 24 && !n.scrolledEnd){ n.scrolledEnd=true; refreshNewsStatus(); checkNewsComplete(); }
}
function openNews(id){
  const arts=newsArticles(); if(!arts.length){ toast(t('短文数据加载失败：请刷新或更新到最新版','Article data missing — refresh or update')); return; }
  let idx = id ? arts.findIndex(a=>a.id===id) : newsTodayIndex(); if(idx<0) idx=0;
  const art=arts[idx];
  stopNews();
  UI.news={ id:art.id, idx, looked:{}, startAt:Date.now(), scrolledEnd:false, dwellTimer:null };
  openModal(newsModalHtml(art, idx, arts.length), {wide:true, cls:'news-modal'});
  refreshNewsStatus();
  setTimeout(()=>{
    const sc=$('#newsScroll'); if(sc){ sc.addEventListener('scroll', onNewsScroll, {passive:true}); onNewsScroll(); }
    loadVocab(()=>{});
    checkNewsComplete();
  }, 40);
  playSfx('click');
}
function newsWordTap(raw, art, el){
  const n=UI.news; if(!n) return;
  const info=lookupNewsWord(raw, art||currentNewsArticle());
  document.querySelectorAll('.nw.sel').forEach(x=>x.classList.remove('sel'));
  if(el && el.classList && el.classList.add) el.classList.add('sel');
  const box=$('#newsDic');
  if(info && !info.miss){
    n.looked= n.looked||{}; n.looked[normWord(raw)]=1;
    if(box){
      box.innerHTML=`<div class="nd-w"><b>${esc(info.w)}</b><span>${esc(info.ipa||'')} ${esc(info.pos||'')}</span><button class="nd-x" data-act="newsDicClose" aria-label="close" type="button">✕</button></div><div class="nd-cn">${esc(info.cn)}</div>${info.base?`<small>${t('原形：','Base form: ')}${esc(info.base)}</small>`:''}`;
      box.classList.add('show');
    }
    try{ playSfx('click'); }catch(e){}
  } else if(box){
    box.innerHTML=`<div class="nd-w"><b>${esc(raw)}</b><span>${t('词库暂未收录','not in dictionary')}</span><button class="nd-x" data-act="newsDicClose" aria-label="close" type="button">✕</button></div><div class="nd-cn">${t('换一个词试试；本文末尾「生词」里的词都有释义。','Try another word — key words at the end all have meanings.')}</div>`;
    box.classList.add('show');
  }
  refreshNewsStatus(); checkNewsComplete();
}
/* ---------- 复习自动打卡：完成一轮背词自动 +2（每日 3 次） ---------- */
function autoReviewCheckin(){
  const r=readingToday(); if((r.reviews||0)>=3){ toast(t('今日复习自动打卡已满 3 次','Today’s review auto check-ins reached 3')); return false; }
  r.reviews=(r.reviews||0)+1; S.focus.coins=(S.focus.coins||0)+2; save(); playSfx('ok');
  toast(t(`完成一轮复习 · 自动打卡 +2 工分（今日 ${r.reviews}/3）`, `Finished a review round — auto +2 coins (today ${r.reviews}/3)`));
  return true;
}

function foodPicker(where){
  const ag=ensureAgents(); if(!ag) return '';
  const F=(TD_AG&&TD_AG.FOOD)||{}, D=(TD_AG&&TD_AG.DRINK)||{};
  const ids=Object.keys(F).concat(Object.keys(D));
  const have=ids.map(id=>({id,c:ag.bagCount(id)})).filter(x=>x.c>0);
  const f=Math.round(fullnessNow());
  const head=`<div class="full-bar"><i style="width:${f}%"></i></div><div class="info-line" style="margin:0 0 8px">${fullEmoji(f)} ${t('饱腹','Fullness')} ${f}%${where?' · '+esc(where):''}</div>`;
  if(!have.length) return head+`<div class="empty"><b>${t('背包里没有做好的饭菜或饮品','No dishes or drinks in your bag')}</b>${t('去食堂打饭、咖啡馆点一杯，或回家用灶台做一道菜。','Order at the canteen or café, or cook at home.')}</div>`;
  return head + have.map(x=>{ const it=TD_AG.itemOf(x.id); const m=(F[x.id]||D[x.id]||{}); return `<div class="bag-row"><span class="bag-name">${it.glyph} <b>${esc(t(it.zh,it.en))}</b> ×${x.c}<small style="display:block;color:var(--ink3);font-size:10px">${esc(t(m.lineZh||'',m.lineEn||''))} · ${t('饱腹 +','full +')}${m.full||0}</small></span><button class="btn sm lime" data-act="eatItem" data-arg="${x.id}" type="button">🍽 ${t('吃掉','Eat')}</button></div>`; }).join('');
}
function openEat(where){
  ensureTown();
  openModal(`<h3>🍽 ${t('吃点东西','Eat something')}</h3><div class="msub">${t('从背包里选一样吃：饱腹度回升，小朝也跟着长大。饱腹低于 25% 时专注工分会打八折。','Pick something from your bag: fullness rises and Xiaochao grows. Below 25% fullness, focus coins drop by 20%.')}</div>
    ${foodPicker(where==='cafe'?t('咖啡馆 · 窗边','Café · window'):where==='canteen'?t('食堂 · 餐桌','Canteen · table'):t('家里的饭桌','Home table'))}
    <div class="foot"><button class="btn soft" data-act="closeModal">${t('还不饿','Not yet')}</button></div>`);
}
function openBag(){
  ensureTown(); const ag=ensureAgents(); const list=ag?ag.bagList():[];
  const f=Math.round(fullnessNow());
  const F=(TD_AG&&TD_AG.FOOD)||{}, D=(TD_AG&&TD_AG.DRINK)||{};
  const isDish=id=>!!(F[id]||D[id]);
  const row=x=>{ const it=x.item; const price=TD_AG.priceOf(it.id); return `<div class="bag-row"><span class="bag-name">${it.glyph} <b>${esc(t(it.zh,it.en))}</b> ×${x.count}${price?`<small style="color:var(--ink3)"> · ${t('回收价','sell')} ${price} ${t('工分','coins')}</small>`:''}</span><span style="display:flex;gap:6px">${isDish(it.id)?`<button class="btn sm lime" data-act="eatItem" data-arg="${it.id}" type="button">🍽 ${t('吃','Eat')}</button>`:''}${price?`<button class="btn sm soft" data-act="sellBagItem" data-arg="${it.id}" type="button">💰 ${t('卖','Sell')}</button>`:''}</span></div>`; };
  const dishes=list.filter(x=>isDish(x.item.id)).map(row).join('');
  const rest=list.filter(x=>!isDish(x.item.id)).map(row).join('');
  openModal(`<h3>🎒 ${t('背包','Bag')}</h3><div class="msub">${t('捡到的、买到的、做好的都在这里。能吃的直接吃，能卖的换工分。','Everything you picked, bought or cooked. Eat what you can, sell the rest.')}</div>
    <div class="full-bar"><i style="width:${f}%"></i></div><div class="info-line" style="margin:0 0 8px">${fullEmoji(f)} ${t('饱腹','Fullness')} ${f}% · 💰 ${S.focus.coins||0} ${t('工分','coins')}</div>
    ${dishes?`<div class="bag-sec">${t('吃的与喝的','Food & drink')}</div>${dishes}`:''}
    ${rest?`<div class="bag-sec">${t('食材与材料','Ingredients & materials')}</div>${rest}`:''}
    ${list.length?'':`<div class="empty"><b>${t('背包空空的','Your bag is empty')}</b>${t('去树下捡香菇、菜畦摘菜、池塘钓鱼，或去摊位买食材。','Pick mushrooms under the trees, vegetables from the patch, fish in the pond, or buy ingredients at the stalls.')}</div>`}
    <div class="foot"><button class="btn soft" data-act="closeModal">${t('合上背包','Close bag')}</button></div>`);
}
function openCook(){
  ensureTown(); const recs=TD_AG.RECIPES; const bag=town.agents.bagList();
  openModal(`<h3>🍳 ${t('灶台 · 做点吃的','Stove · cook something')}</h3><div class="msub">${t('用背包里的食材做菜：做好的进背包，可以吃（饱腹 + 成长）、卖工分或送人。食材可在菜摊 / 粮肉铺买，或去菜畦、树下、池塘找。','Cook with ingredients in your bag: finished dishes go into your bag — eat, sell or gift. Buy ingredients at the stalls, or gather them at the patch, under trees and by the pond.')}</div>
    ${recs.map(r=>{ const ok=r.need.every(([id,n])=>town.agents.bagCount(id)>=n); const needTxt=r.need.map(([id,n])=>{const it=TD_AG.itemOf(id); const have=town.agents.bagCount(id); return `${it.glyph}${esc(t(it.zh,it.en))} ${have}/${n}`;}).join(' + '); return `<div class="bag-row"><span class="bag-name">${r.glyph} <b>${esc(t(r.zh,r.en))}</b><small style="display:block;color:var(--ink3);font-size:10px">${esc(t(r.zhDesc,r.enDesc))}<br>${t('需要','Needs')}：${needTxt}</small></span><button class="btn sm ${ok?'lime':'soft'}" ${ok?'':'disabled'} data-act="cookDish" data-arg="${r.id}">${t('下锅','Cook')}</button></div>`; }).join('')}
    <div class="info-line">${t('背包现有：','In your bag: ')}${bag.length?bag.map(x=>TD_AG.itemOf(x.item.id).glyph+x.item.zh+'×'+x.count).join('、'):t('空','empty')}</div>
    <div class="foot"><button class="btn soft" data-act="closeModal">${t('关上灶火','Close')}</button><button class="btn soft" data-act="openBag" type="button">🎒 ${t('看背包','Bag')}</button></div>`);
}
function openMarket(kind){
  ensureTown(); const cfg=TD_AG.MARKET[kind]; if(!cfg) return;
  openModal(`<h3>${kind==='veg'?'🥬':'🍚'} ${t(cfg.zh,cfg.en)}</h3><div class="msub">${t('用专注换来的工分买食材，买完直接进背包。','Buy ingredients with coins from focusing — they go straight into your bag.')}</div>
    <div class="info-line" style="margin:0 0 8px">💰 ${S.focus.coins||0} ${t('工分','coins')} · ${t('背包','bag')} ${bagCount()} ${t('件','items')}</div>
    ${cfg.items.map(([id,price])=>{ const it=TD_AG.itemOf(id); const have=town.agents.bagCount(id); const afford=(S.focus.coins||0)>=price; return `<div class="bag-row"><span class="bag-name">${it.glyph} <b>${esc(t(it.zh,it.en))}</b> <small style="color:var(--ink3)">${t('已有','have')} ×${have}</small></span><button class="btn sm ${afford?'lime':'soft'}" data-act="buyIng" data-arg="${kind}:${id}:${price}" type="button">${price} ${t('工分','coins')}</button></div>`; }).join('')}
    <div class="foot"><button class="btn soft" data-act="closeModal">${t('逛完了','Done')}</button></div>`);
}
function openCafe(){
  ensureTown();
  openModal(`<h3>☕ ${t('咖啡馆 · 点单','Café · order')}</h3><div class="msub">${t('糖糖问你要喝点什么：点完拿在手里，到窗边座位坐下慢慢喝完。','Tang asks what you fancy: grab a cup, then sit by the window to drink it slowly.')}</div>
    <div class="info-line" style="margin:0 0 8px">💰 ${S.focus.coins||0} ${t('工分','coins')} · ${fullEmoji(Math.round(fullnessNow()))} ${t('饱腹','fullness')} ${Math.round(fullnessNow())}%</div>
    ${TD_AG.CAFE_MENU.map(m=>{ const it=TD_AG.itemOf(m.id); const have=town.agents.bagCount(m.id); const afford=(S.focus.coins||0)>=m.price; return `<div class="bag-row"><span class="bag-name">${it.glyph} <b>${esc(t(m.zh,m.en))}</b>${have?` <small style="color:var(--ink3)">${t('已有','have')} ×${have}</small>`:''}</span><button class="btn sm ${afford?'lime':'soft'}" data-act="buyCafe" data-arg="${m.id}:${m.price}" type="button">${m.price} ${t('工分','coins')}</button></div>`; }).join('')}
    <div class="foot"><button class="btn soft" data-act="closeModal">${t('先不喝','Not now')}</button><button class="btn soft" data-act="openEat" data-arg="cafe" type="button">🍽 ${t('喝手里的','Drink what I have')}</button></div>`);
}
function openCanteen(){
  ensureTown();
  openModal(`<h3>🍚 ${t('食堂 · 今日菜单','Canteen · today’s menu')}</h3><div class="msub">${t('阿姨手不抖：点一份打进餐盘（进背包），找张桌子坐下就能吃。','The cook is generous: order a dish (it goes in your bag), then sit at a table to eat.')}</div>
    <div class="info-line" style="margin:0 0 8px">💰 ${S.focus.coins||0} ${t('工分','coins')} · ${fullEmoji(Math.round(fullnessNow()))} ${t('饱腹','fullness')} ${Math.round(fullnessNow())}%</div>
    ${TD_AG.CANTEEN_MENU.map(m=>{ const it=TD_AG.itemOf(m.id); const have=town.agents.bagCount(m.id); const afford=(S.focus.coins||0)>=m.price; return `<div class="bag-row"><span class="bag-name">${it.glyph} <b>${esc(t(m.zh,m.en))}</b>${have?` <small style="color:var(--ink3)">${t('已有','have')} ×${have}</small>`:''}</span><button class="btn sm ${afford?'lime':'soft'}" data-act="buyMeal2" data-arg="${m.id}:${m.price}" type="button">${m.price} ${t('工分','coins')}</button></div>`; }).join('')}
    <div class="foot"><button class="btn soft" data-act="closeModal">${t('不吃了','Done')}</button><button class="btn soft" data-act="openEat" data-arg="canteen" type="button">🍽 ${t('去桌上吃','Eat at a table')}</button></div>`);
}
function pickGround(itemId){
  const ag=ensureAgents(); if(!ag) return;
  ag.addItem(itemId,1); save();
  const it=TD_AG.itemOf(itemId);
  toast(t(`把${it.zh}放进了背包（背包现有 ${bagCount()} 件）`,`Picked up ${it.en} — ${bagCount()} item(s) in your bag`));
  updateTownHud();
}
function takeCraftMat(itemId){
  const ag=ensureAgents(); if(!ag) return;
  ag.addItem(itemId,1); save();
  const it=TD_AG.itemOf(itemId);
  const lines={wood_scrap:['你从木料堆里挑了一块边角料，闻着有松木味。','You pick a pine-smelling offcut from the lumber pile.'],
    clay_lump:['你从水桶里抠了一团湿润的陶土，凉丝丝的。','You scoop a cool, damp lump of clay from the bucket.'],
    yarn:['你从竹篮里拿了一团染好的线，颜色很正。','You take a richly dyed ball of yarn from the basket.'],
    gear:['你拉开抽屉，挑了一个打磨得很亮的小齿轮。','You open the drawer and pick a brightly polished little gear.']};
  const l=lines[itemId]||['你拿了点东西。','You take something.'];
  toast(t(`${l[0]}（${it.zh} +1）`,`${l[1]} (${it.en} +1)`));
  updateTownHud();
}
function feedCat(){
  const ag=ensureAgents(); if(!ag) return;
  const which=ag.bagCount('fish_carp')>0?'fish_carp':(ag.bagCount('fish_koi')>0?'fish_koi':null);
  if(!which){ toast(t('小猫蹭了蹭你的手，呼噜呼噜——要是有条鱼就更好了（池塘能钓到）。','The cat headbutts your hand and purrs — a fish would make its day. (Catch one at the pond)')); return; }
  const it=TD_AG.itemOf(which);
  openModal(`<h3>🐱 ${t('喂小猫','Feed the cat')}</h3><div class="msub">${t('小猫盯着你背包里的鱼，尾巴翘得老高。','The cat is staring at the fish in your bag, tail high.')}</div>
    <div class="bag-row"><span class="bag-name">${it.glyph} <b>${t('喂一条'+it.zh,'Feed a '+it.en)}</b></span><button class="btn sm lime" data-act="doFeedCat" data-arg="${which}" type="button">${t('喂它','Feed')}</button></div>
    <div class="foot"><button class="btn soft" data-act="closeModal">${t('算了','Never mind')}</button></div>`);
}
function doFeedCat(itemId){
  const ag=ensureAgents(); if(!ag){ closeModal(); return; }
  if(ag.bagCount(itemId)<=0){ closeModal(); return; }
  ag.addItem(itemId,-1); save(); petGain(12,'dish'); addFullness(0);
  closeModal(); updateTownHud(); render();
  toast(t('小猫叼过鱼，三两口就吃完了，蹭着你的裤脚不肯走。（小朝 +12 成长）','The cat takes the fish and finishes it in three bites, then rubs against your ankle. (Xiaochao +12 growth)'));
}
function openBookPick(){
  const books=['《概率论》','《陶艺入门》','《星图册》','《小王子》'];
  openModal(`<h3>📖 ${t('图书馆 · 窗边书架','Library · window shelf')}</h3><div class="msub">${t('挑一本在窗边翻一会儿（每日 2 次会记下读书笔记）。','Pick a book and read by the window (twice a day it earns a reading note).')}</div>
    ${books.map((b,i)=>`<div class="bag-row"><span class="bag-name">${b} <small style="color:var(--ink3)">${t('靠窗第三个书架','3rd shelf by the window')}</small></span><button class="btn sm lime" data-act="readBook" data-arg="${i}" type="button">${t('翻一翻','Read')}</button></div>`).join('')}
    <div class="foot"><button class="btn soft" data-act="closeModal">${t('不看了','Done')}</button></div>`);
}
function readShelfBook(idx){
  const ag=ensureAgents(); if(!ag) return;
  const books=[['《概率论》','第 74 页写着大数定律的证明，你在页边划了一条线。','Page 74 proves the law of large numbers; you underline it.'],['《陶艺入门》','拉坯那一章说：手要稳、心要慢，坯子才不歪。','The wheel chapter says: steady hands, slow mind, true pot.'],['《星图册》','冬季大三角标得清清楚楚，猎户座三颗腰带星连成一线。','The Winter Triangle is marked clear; Orion’s belt in a line.'],['《小王子》','“真正重要的东西，用眼睛是看不见的。”','"What is essential is invisible to the eye."']][idx]||['《随笔》','翻了几页，记下一句：慢就是快。','A few pages in: slow is smooth.'];
  const r=ag.readBook(Date.now());
  toast(t(`你翻开${books[0]}：${books[1]}${r?'（读书笔记 +1）':''}`,`You open ${books[0]}: ${books[2]}${r?' (Reading note +1)':''}`));
  closeModal(); render();
}
function restOnBed(){
  const now=Date.now(); const last=S.life.lastRestAt||0;
  if(now-last>2*3600*1000){ S.life.lastRestAt=now; S.focus.exp=(S.focus.exp||0)+6; save(); toast(t('你在床上眯了一会儿，被窗外的风声叫醒，精神多了。（经验 +6）','You doze on the bed for a bit, woken by the wind — refreshed. (+6 XP)')); }
  else toast(t('刚躺过，被子还有点温。真困的话不如晚上早点睡。','Just rested — the blanket is still warm. Save the sleep for tonight.'));
  render();
}

/* ============================== v2.6 日记本 ============================== */
const MOODS=[['😊','开心','Happy'],['🙂','平静','Calm'],['😐','一般','Meh'],['😔','低落','Down'],['😤','焦虑','Anxious'],['😴','疲惫','Tired'],['🤩','兴奋','Excited']];
function diaryEntry(date){ return (S.diary||[]).find(e=>e.date===date)||null; }
function diarySummary(){
  const today=todayIso(); const e=diaryEntry(today); const n=(S.diary||[]).length;
  if(e){ const mm=MOODS.find(m=>m[0]===e.mood); return t(`今天已写${mm?' · 心情 '+mm[0]+' '+mm[1]:''} · 共 ${n} 篇`,`Written today${mm?' · '+mm[1]:''} · ${n} in total`); }
  return n?t(`今天还没写 · 已写 ${n} 篇`,`Not written today · ${n} entries in total`):t('还没有写过，从今天这一页开始','Nothing yet — start with today’s page');
}
function diaryStatsLine(date){
  const list=S.tasks.filter(tk=>tk.date===date); const done=list.filter(tk=>tk.done).length;
  const mins=(S.focus.dayMinutes||{})[date]||0; const ck=S.checkins.includes(date);
  return t(`完成 ${done}/${list.length} 项 · 专注 ${mins} 分钟 · ${ck?'已签到':'未签到'}`,`${done}/${list.length} done · ${mins} min focus · ${ck?'checked in':'not checked in'}`);
}
function loadDiaryDraft(){ const e=diaryEntry(UI.diaryDate||todayIso()); UI.diaryText=e?e.text:''; UI.diaryMood=e?(e.mood||''):''; }
function openDiary(){ UI.diaryDate=todayIso(); loadDiaryDraft(); UI.mePage='diary'; render(); window.scrollTo({top:0}); }
function syncDiaryDraft(){ const ta=$('#diaryText'); if(ta) UI.diaryText=ta.value; }
function diarySave(){
  syncDiaryDraft(); const date=UI.diaryDate||todayIso(); const txt=(UI.diaryText||'').trim();
  if(!txt && !UI.diaryMood){ toast(t('写点什么，或选一个心情吧','Write something or pick a mood')); return; }
  S.diary=S.diary||[]; const e={date,text:txt,mood:UI.diaryMood||'',updatedAt:Date.now()};
  const i=S.diary.findIndex(x=>x.date===date); if(i>=0) S.diary[i]=e; else S.diary.unshift(e);
  S.diary.sort((a,b)=>b.date.localeCompare(a.date)); save(); render(); toast(t('日记已保存','Diary saved'));
}
function diaryDelete(){
  const date=UI.diaryDate||todayIso(); S.diary=(S.diary||[]).filter(e=>e.date!==date); UI.diaryText=''; UI.diaryMood=''; save(); render(); toast(t('已删除这篇日记','Entry deleted'));
}
function diaryMove(step){
  const base=UI.diaryDate||todayIso(); const d=new Date(base+'T00:00:00'); d.setDate(d.getDate()+step);
  const nd=iso(d); if(nd>todayIso()) return; UI.diaryDate=nd; loadDiaryDraft(); render();
}
function diaryMoodPick(m){ UI.diaryMood=UI.diaryMood===m?'':m; render(); }
function diaryOpenDate(ds){ UI.diaryDate=ds; loadDiaryDraft(); render(); window.scrollTo({top:0}); }
function diaryBookPage(x){
  const mm=MOODS.find(m=>m[0]===x.mood);
  return `<div class="diary-preview-sheet"><span class="dp-ribbon"></span><div class="dp-head"><b>${x.date.replace(/-/g,' / ')}</b><span class="dp-mood">${mm?mm[0]+' '+t(mm[1],mm[2]):t('未选心情','No mood')}</span></div><div class="dp-body">${esc(x.text||t('（这一天没有写正文）','(No text this day)'))}</div><div class="dp-foot">朝夕日记本 · ZHAOXI DIARY · ${esc(diaryStatsLine(x.date))}</div><span class="dp-stamp">朝夕</span></div>`;
}
function diaryPreview(){
  syncDiaryDraft(); const date=UI.diaryDate||todayIso(); const e=diaryEntry(date)||{date,text:(UI.diaryText||'').trim(),mood:UI.diaryMood||''};
  UI.diaryPreview=true;
  openModal(`<div class="no-print" style="display:flex;align-items:center;justify-content:space-between;gap:8px;margin-bottom:10px"><b>${t('日记预览 · 纸上效果','Diary preview · paper look')}</b><button class="btn soft sm" data-act="closeModal" type="button">✕</button></div>
    ${diaryBookPage(e)}
    <div class="foot no-print" style="justify-content:center;gap:8px"><button class="btn soft" data-act="diaryPrint" type="button">🖨 ${t('打印 / 另存 PDF','Print / Save PDF')}</button><button class="btn lime" data-act="diaryExportHtml" type="button">⬇ ${t('导出日记纸 HTML','Export HTML')}</button></div>`);
}
function diaryPrint(){ setTimeout(()=>{ try{ window.print(); }catch(e){} },80); }
function diaryExportHtml(){
  syncDiaryDraft(); const date=UI.diaryDate||todayIso(); const e=diaryEntry(date)||{date,text:(UI.diaryText||'').trim(),mood:UI.diaryMood||''};
  const mm=MOODS.find(m=>m[0]===e.mood);
  const body=String(e.text||'（这一天没有写正文）').split('\n').map(x=>x||'&nbsp;').join('<br>');
  const html=`<!DOCTYPE html><html lang="zh-CN"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>朝夕日记 · ${date}</title><style>
  *{box-sizing:border-box}body{margin:0;min-height:100vh;display:grid;place-items:center;background:#EFEADF;padding:24px;font-family:"Kaiti SC","STKaiti","KaiTi","Songti SC","Times New Roman",serif;color:#2B2A24}
  .paper{width:min(680px,100%);background:linear-gradient(180deg,#FFFDF4,#FBF6E6);border:1px solid #E6DCC4;border-radius:10px;padding:46px 46px 38px;position:relative;box-shadow:0 18px 44px rgba(60,45,20,.18);background-image:repeating-linear-gradient(180deg,transparent 0,transparent 31px,rgba(160,140,95,.16) 31px,rgba(160,140,95,.16) 32px)}
  .ribbon{position:absolute;right:42px;top:-2px;width:16px;height:44px;background:linear-gradient(180deg,#E0556F,#C9455E);clip-path:polygon(0 0,100% 0,100% 100%,50% 78%,0 100%)}
  .head{display:flex;align-items:baseline;justify-content:space-between;border-bottom:1px solid #D9CDB2;padding-bottom:10px;margin-bottom:14px}.head b{font-size:24px;letter-spacing:.04em}.mood{font-size:14px;color:#7A6A52}
  .body{font-size:17px;line-height:32px;white-space:pre-wrap;min-height:220px}
  .foot{margin-top:24px;padding-top:10px;border-top:1px dashed #D9CDB2;font-size:12px;color:#9A8C6E;display:flex;justify-content:space-between;gap:12px;flex-wrap:wrap}
  .stamp{width:52px;height:52px;border:2px solid rgba(214,110,110,.55);border-radius:50%;display:grid;place-items:center;color:rgba(214,110,110,.75);font-size:13px;font-weight:700;transform:rotate(-12deg);font-family:"Huawen","Microsoft YaHei",sans-serif}
  @media print{body{background:#fff;padding:0}.paper{box-shadow:none;border:0;border-radius:0;width:100%}}
  </style></head><body><div class="paper"><span class="ribbon"></span><div class="head"><b>${date.replace(/-/g,' / ')} · ${['周日','周一','周二','周三','周四','周五','周六'][new Date(date+'T00:00:00').getDay()]}</b><span class="mood">${mm?mm[0]+' '+mm[1]:'未选心情'}</span></div><div class="body">${body}</div><div class="foot"><span>朝夕日记本 · ZHAOXI DIARY</span><span>${diaryStatsLine(date)}</span><span class="stamp">朝夕</span></div></div></body></html>`;
  const blob=new Blob([html],{type:'text/html;charset=utf-8'}); const url=URL.createObjectURL(blob); const a=document.createElement('a'); a.href=url; a.download=`朝夕日记-${date}.html`; document.body.appendChild(a); a.click(); a.remove(); setTimeout(()=>URL.revokeObjectURL(url),3000);
  toast(t('已导出日记纸 HTML，双击即可打开/打印','Diary paper exported — open or print anytime'));
}
function renderDiary(){
  const date=UI.diaryDate||todayIso(); const isToday=date===todayIso();
  const d=new Date(date+'T00:00:00'); const e=diaryEntry(date);
  const list=(S.diary||[]).slice().sort((a,b)=>b.date.localeCompare(a.date));
  return `<div class="page-head"><div class="right" style="margin:0 12px 0 0"><button class="btn soft sm" data-act="diaryBack" type="button">‹ ${t('返回','Back')}</button></div><div><h1>${t('日记本','Diary')}</h1><p>${t('每天一页 · 像翻书一样记下今天，也可以预览成纸上日记','One page a day — write it like a book, preview it on paper')}</p></div></div>
  <div class="diary-book">
    <div class="diary-page left">
      <span class="diary-ribbon"></span>
      <div class="diary-head"><span class="diary-tag">ZHAOXI DIARY</span><span class="diary-tag">${d.getFullYear()}</span></div>
      <div class="diary-nav"><button class="icon-btn" data-act="diaryMove" data-arg="-1" aria-label="prev" type="button">‹</button><b>${d.getMonth()+1}月${d.getDate()}日 · ${weekShort(d)}${isToday?' · '+t('今天','Today'):''}</b><button class="icon-btn" data-act="diaryMove" data-arg="1" ${isToday?'disabled':''} aria-label="next" type="button">›</button></div>
      ${isToday?'':`<button class="chip" data-act="diaryToday" type="button" style="margin-bottom:6px">${t('回今天','Today')}</button>`}
      <div class="diary-stats">📊 ${esc(diaryStatsLine(date))}</div>
      <div class="diary-moods">${MOODS.map(m=>`<button class="mood-chip ${UI.diaryMood===m[0]?'on':''}" data-act="diaryMood" data-arg="${m[0]}" type="button">${m[0]} ${t(m[1],m[2])}</button>`).join('')}</div>
      <div class="info-line" style="color:#8A7F63;font-size:10px;line-height:1.6">${t('左边是日期的页眉，右边是正文页；写满一页，也是一天。','Date page on the left, writing page on the right.')}</div>
    </div>
    <div class="diary-spine"></div>
    <div class="diary-page right">
      <div class="diary-head"><b>${t('今天想记下什么？','What is worth writing today?')}</b><span class="diary-tag">${isToday?t('今天','TODAY'):'DIARY'}</span></div>
      <textarea id="diaryText" class="diary-text" placeholder="${t('今天发生了什么？记一句也算。','What happened today? One line is enough.')}">${esc(UI.diaryText||'')}</textarea>
      <div class="diary-foot"><small class="info-line" style="margin:0">${(UI.diaryText||'').trim().length} ${t('字','chars')}${e?` · ${t('上次保存 '+new Date(e.updatedAt).toLocaleTimeString().slice(0,5),'saved '+new Date(e.updatedAt).toLocaleTimeString().slice(0,5))}`:''}</small><div class="chips">${e?`<button class="chip" data-act="diaryDelete" type="button">${t('删除','Delete')}</button>`:''}<button class="btn sm lime" data-act="diarySave" type="button">${t('保存日记','Save')}</button></div></div>
      <div class="diary-actions"><button class="btn soft" data-act="diaryPreview" type="button">👁 ${t('预览日记纸','Preview')}</button><button class="btn soft" data-act="diaryPrint" type="button">🖨 ${t('打印','Print')}</button><button class="btn soft" data-act="diaryExportHtml" type="button">⬇ ${t('导出 HTML','Export')}</button></div>
    </div>
  </div>
  <div class="sec-title" style="margin-top:18px">${t('写过的日记','Past entries')} <small>${list.length?t(`共 ${list.length} 篇`,`${list.length} in total`):''}</small><span class="bar"></span></div>
  ${list.length?`<div class="diary-list">${list.map(x=>{ const mm=MOODS.find(m=>m[0]===x.mood); return `<button class="diary-row" data-act="diaryOpenDate" data-arg="${x.date}" type="button"><b>${x.date}${x.date===todayIso()?' · '+t('今天','Today'):''}</b>${mm?` <span class="chip">${mm[0]} ${t(mm[1],mm[2])}</span>`:''}<p>${esc((x.text||'').slice(0,90))}${(x.text||'').length>90?'…':''}</p></button>`; }).join('')}</div>`:`<div class="empty"><b>${t('还没有写过日记','No entries yet')}</b>${t('从今天这一页开始吧。','Start with today’s page.')}</div>`}
  `;
}

/* ============================== 我的 + 设置 ============================== */
function renderMe(){
  if(UI.mePage==='settings') return renderSettings();
  if(UI.mePage==='diary') return renderDiary();
  const p=S.profile; const total=S.tasks.length, done=S.tasks.filter(x=>x.done).length; const habitTotal=S.habits.length;
  return `<div class="page-head"><div><h1>${t('我的','Me')}</h1><p>${t('徽章、权限与数据，都在这里','Badges, permissions and data — all here')}</p></div></div>
  <section class="card">
    <div style="display:flex;align-items:center;gap:12px"><div style="width:46px;height:46px;border-radius:50%;background:var(--teal-soft);color:var(--teal-text);display:grid;place-items:center;font-weight:800;font-size:18px">${esc((S.name||'B').slice(0,1).toUpperCase())}</div>
      <div style="flex:1"><b style="font-size:17px">${esc(S.name||t('未设置昵称','No name yet'))}</b><div class="info-line" style="margin:0">${p.stage?esc(stageLabel(p.stage))+(p.major?' · '+esc(p.major):''):t('还没有填写档案','Profile not filled')}</div></div>
      <button class="btn sm soft" data-act="editName">${t('修改昵称','Change name')}</button></div>
    <div style="display:grid;grid-template-columns:repeat(4,1fr);gap:6px;margin-top:14px;text-align:center">
      <div><div class="num" style="font-size:22px;font-weight:800">${streak()}</div><small style="font-size:9.5px;color:var(--ink3)">${t('连续签到','Streak')}</small></div>
      <div><div class="num" style="font-size:22px;font-weight:800">${done}/${total}</div><small style="font-size:9.5px;color:var(--ink3)">${t('完成事项','Completed')}</small></div>
      <div><div class="num" style="font-size:22px;font-weight:800">${habitTotal}</div><small style="font-size:9.5px;color:var(--ink3)">${t('习惯项目','Habits')}</small></div>
      <div><div class="num" style="font-size:22px;font-weight:800">${S.focus.coins||0}</div><small style="font-size:9.5px;color:var(--ink3)">${t('工分','Coins')}</small></div>
    </div>
  </section>
  <div class="sec-title">${t('学习','Study')}</div>
  <button class="card" style="display:flex;align-items:center;gap:11px;width:100%;text-align:left" data-act="openDiary"><div class="t-ico" style="width:40px;height:40px;border-radius:13px;background:#FFF1D6;display:grid;place-items:center">📔</div><div style="flex:1"><b>${t('日记本','Diary')}</b><div class="info-line" style="margin:0">${esc(diarySummary())}</div></div><span>›</span></button>
  <button class="card" style="display:flex;align-items:center;gap:11px;width:100%;text-align:left" data-act="openHabits"><div class="t-ico" style="width:40px;height:40px;border-radius:13px;background:var(--lime-soft,#F4FAD2);display:grid;place-items:center">🗓</div><div style="flex:1"><b>${t('习惯日历','Habit calendar')}</b><div class="info-line" style="margin:0">${t('管理习惯标签：学习、锻炼、戒瘾，或新建你自己的项目','Manage habit tags: study, workout, quit a habit — or create your own')}</div></div><span>›</span></button>
  <div class="sec-title">${t('学习工具','Study tools')} <small>${t('常用小工具集中在这里，点开即用','All in one place — tap to open')}</small><span class="bar"></span></div>
  <div class="tool-grid">
    <button class="tool" data-act="openWords" type="button"><span class="ticon" style="background:#FFE7DF;color:#E0556F">英</span><b>${t('英语背诵','Word Studio')}</b><span>${t('默写 · 闪卡 · 答对攒工分','Spell · Cards · earn coins')}</span></button>
    <a class="tool" href="assets/matrix.html" target="_blank" rel="noopener"><span class="ticon" style="background:#EFEDFF;color:#6C63FF">矩</span><b>${t('矩阵化简器','Matrix Tool')}</b><span>${t('离线行变换','Offline RREF')}</span></a>
    ${ZX_CARD_FLOAT_HTML}
  </div>
  <div class="sec-title">${t('账号与排行榜','Account & leaderboards')}<small>${t('工分榜 · 使用时长榜','Coins · usage time')}</small><span class="bar"></span></div>
  ${window.ZhaoxiRank?window.ZhaoxiRank.cardHtml():''}
  <div class="sec-title">${t('设置','Settings')}</div>
  <button class="card" style="display:flex;align-items:center;gap:11px;width:100%;text-align:left" data-act="openSettings"><div class="t-ico" style="width:40px;height:40px;border-radius:13px;background:var(--deep);display:grid;place-items:center">⚙️</div><div style="flex:1"><b>${t('设置','Settings')}</b><div class="info-line" style="margin:0">${t('偏好与账号 · 数据与更新 · 开源与支持','Preferences & account · Data & updates · Open source')}</div></div><span>›</span></button>
  <div class="empty" style="margin-top:12px"><b>${t('朝夕 · ZHAOXI',"Zhaoxi · ZHAOXI")}</b>${t('把每一天，过成自己的作品。','Make every day your own work.')}<div class="info-line">v${APP_VERSION} · Android / iOS / Windows / macOS / Linux · 中文 / English</div></div>`;
}
function renderSettings(){
  const notifOK=(typeof Notification!=='undefined'&&Notification.permission==='granted');
  const stages=STAGES.map(s=>`<option value="${s[0]}" ${S.profile.stage===s[0]?'selected':''}>${t(s[0],s[1])}</option>`).join('');
  return `<div class="page-head"><div class="right" style="margin:0 12px 0 0"><button class="btn soft sm" data-act="meMain">‹ ${t('返回','Back')}</button></div><div><h1>${t('设置','Settings')}</h1><p>${t('偏好与账号 · 数据与更新 · 开源与支持','Preferences & account · Data & updates · Open source')}</p></div></div>
  <div class="sec-title">${t('偏好与账号','Preferences & account')}</div>
  <section class="card">
    <div class="kv"><div><b>${t('外观','Appearance')}</b><small>${t('浅色 / 深色 / 跟随系统，切换立即生效','Light / Dark / Follow system — applies instantly')}</small></div><div class="chips">${[['system',t('跟随系统','System')],['light',t('浅色','Light')],['dark',t('深色','Dark')]].map(x=>`<button class="chip ${(S.theme||'system')===x[0]?'on':''}" data-act="setTheme" data-arg="${x[0]}">${x[1]}</button>`).join('')}</div></div>
    <div class="kv"><div><b>${t('音效','Sound effects')}</b><small>${t('签到、完成、喝水、吃饭、钓鱼、工分到账的轻提示音；关闭后完全静音','Light tones for check-in, done, water, eating, fishing and coins; off = silent')}</small></div><div class="chips"><button class="chip ${S.sfx!==false?'on':''}" data-act="toggleSfx" type="button">${S.sfx!==false?t('已开启','On'):t('已关闭','Off')}</button><button class="chip" data-act="testSfx" type="button">🔔 ${t('试听','Test')}</button></div></div>
    <div class="kv"><div><b>${t('语言 / Language','Language / 语言')}</b><small>${t('界面语言：中文（可切 English）','Interface language: English (switch to 中文 anytime)')}</small></div><div class="chips"><button class="chip ${S.lang==='zh'?'on':''}" data-act="lang" data-arg="zh">中文</button><button class="chip ${S.lang==='en'?'on':''}" data-act="lang" data-arg="en">English</button></div></div>
    <div class="kv"><div><b>${t('昵称','Nickname')}</b><small>${esc(S.name||t('未设置','Not set'))}</small></div><button class="btn sm soft" data-act="editName">${t('修改','Edit')}</button></div>
    <div class="kv"><div><b>${t('我的档案','My profile')}</b><small>${S.profile.stage?esc(stageLabel(S.profile.stage))+(S.profile.major?' · '+esc(S.profile.major):''):t('未填写','Not filled')}</small></div><button class="btn sm soft" data-act="openProfileEdit">${t('编辑','Edit')}</button></div>
    <div class="kv"><div><b>${t('通知提醒','Notifications')}</b><small>${notifOK?t('已开启：接近截止/到点会弹系统通知','On: system notifications near deadlines') : (notifOK===false&&typeof Notification!=='undefined'&&Notification.permission==='denied'?t('已被浏览器拒绝，请在站点设置里允许','Blocked by browser — allow in site settings'):t('未开启，页面内仍会弹截止提醒','Off; in-page deadline popups still work'))}</small></div><button class="btn sm soft" data-act="askNotif">${notifOK?t('已开启','On'):t('去开启','Enable')}</button></div>
    <div class="kv"><div><b>${t('习惯日历','Habit calendar')}</b><small>${t('管理习惯标签：学习、锻炼、戒瘾，或新建你自己的项目','Manage habit tags: study, workout, quit — or create your own')}</small></div><button class="btn sm soft" data-act="openHabits">${t('管理','Manage')}</button></div>
  </section>
  <div class="sec-title">${t('数据与更新','Data & updates')}</div>
  <section class="card">
    <div class="kv"><div><b>${t('导出备份','Export backup')}</b><small>${t('下载 JSON；手机、电脑、Linux 之间可直接导入恢复','Download JSON; import on phone, desktop or Linux')}</small></div><button class="btn sm soft" data-act="exportData">${t('导出','Export')}</button></div>
    <div class="kv"><div><b>${t('从备份导入','Import backup')}</b><small>${t('按 id 合并：同一条覆盖，新的追加','Merge by id: overwrite matching, append new')}</small></div><button class="btn sm soft" data-act="importData">${t('导入','Import')}</button></div>
    <div class="kv"><div><b>${t('清空全部数据','Clear all data')}</b><small>${t('事项、打卡、记账、习惯、工分与设置全部回到初始','Tasks, check-ins, ledger, habits, coins and settings reset')}</small></div><button class="btn sm" style="background:var(--coral-soft);color:var(--coral-text)" data-act="clearData">${t('清空','Clear')}</button></div>
    <div class="kv"><div><b>${t('同步到手机日历','Sync to phone calendar')}</b><small>${t('订阅朝夕日历地址，手机系统日历自动跟着更新（不用导出 .ics 文件）；也可以复制地址到日历应用里「通过网址添加」','Subscribe to the Zhaoxi calendar feed so the phone calendar stays in sync (no .ics file); or copy the URL into your calendar app by URL')}</small></div><div class="chips"><button class="chip" data-act="subCalendar" type="button">${t('订阅','Subscribe')}</button><button class="chip" data-act="copyFeed" type="button">${t('复制地址','Copy URL')}</button><button class="chip" data-act="exportICS" type="button">.ics</button></div></div>
    <div class="kv"><div><b>${t('健康与设备','Health & devices')}</b><small>${t('检测手表/手环、记录步数/睡眠/心率、喝水提醒','Watch/band detection, steps/sleep/HR, water reminder')}</small></div><button class="btn sm soft" data-act="openHealth">${t('设置','Open')}</button></div>
    <div class="kv"><div><b>${t('更新日志与功能说明','What’s new & feature guide')}</b><small>${t('所有版本的更新点 + 每个功能怎么用（拆解 / 小镇 / 专注 / 小朝 / 天气 / 健康 / AI 联动）','All release notes + how each feature works')}</small></div><button class="btn sm soft" data-act="openWhatsNew">${t('查看','Open')}</button></div>
    <div class="kv"><div><b>${t('AI 助手 API','AI assistant API')}</b><small>${(S.ai&&S.ai.key)?t(`已配置 · ${esc(S.ai.model||'')} · 任务详情里可看题解答/做计划`,'$'+esc(S.ai.model||'')+' configured · solve/plan inside task details'):t('未配置（任务详情仍可生成提示词复制；配置 OpenAI 兼容接口后可直接解答）','Not set — task details still generate a prompt; add an OpenAI-compatible API to get answers in place')}</small></div><button class="btn sm soft" data-act="editAiCfg" type="button">${t('配置','Set')}</button></div>
    <div class="kv"><div><b>${t('检查更新','Check for updates')}</b><small>${UI.updating?t('正在联网检查 GitHub Releases…','Checking GitHub Releases…'):t(`当前 v${APP_VERSION} · 联网检查 GitHub Releases 最新版`,'Current v'+APP_VERSION+' · checks the latest GitHub release when online')}</small></div><button class="btn sm soft" data-act="checkUpdate">${UI.updating?t('检查中…','Checking…'):t('检查','Check')}</button></div>
    <div class="kv"><div><b>${t('本机与设备识别','Device')}</b><small>${t('已识别：','Detected: ')}<b>${esc((DEV&&DEV.label)||'…')}</b> · ${t('标识','ID')} <b class="num">${esc(shortDeviceId())}</b><br>${t('数据存于本机 localStorage，重开自动恢复；每次打开自动检查新版，顶部「立即更新」一键切换。','Data lives in localStorage and restores on reopen; every launch checks for updates — “Update now” switches instantly.')}</small></div>${(DEV&&DEV.ios&&!DEV.standalone)?`<button class="btn sm" data-act="installPwa">${t('安装到主屏幕','Install')}</button>`:''}</div>
    <div class="kv"><div><b>${t('版本','Version')}</b><small>${t(`当前 v${APP_VERSION} · 网页 / PWA 跨端版，与 Android 端同功能`,'Web / PWA cross-platform · same features as the Android app')}</small></div><span class="chip">v${APP_VERSION}</span></div>
  </section>
  <div class="sec-title">${t('AI 智能体 · MCP 日程同步','AI agent · MCP sync')}</div>
  <section class="card mcp-card" id="mcpCard">
    <div class="mcp-explain"><b>${t('手机 AI 助手也能帮你记事','Your phone’s AI assistant can log for you')}</b><p>${t('小爱同学 / 小布 / Bixby 这些手机自带的 AI 助手，可以通过下面这个地址读写日程：对它说「把明天上午 8 点英语考试记一下」，这里就多一条；这里新加的事项也会同步过去。不会填就看 30 秒说明，照着复制粘贴即可。','Built-in assistants like Xiao Ai can read and write schedules through the address below: say “log my English exam at 8 am tomorrow” and it appears here — and new items here sync back. Tap the 30-second guide to copy and paste step by step.')}</p><button class="btn soft sm" data-act="introReplay" type="button">${t('看 30 秒说明','30-second guide')}</button></div>
    <div class="kv"><div><b>${t('MCP 服务地址','MCP endpoint')}</b><small>${t('手机 AI Agent（小爱同学等）添加 MCP 服务时，名称填「朝夕日程」，URL 填这个地址','In your phone AI agent’s MCP settings: name 朝夕日程, URL below')}</small></div><button class="btn sm soft" data-act="copyMcpUrl">${t('复制','Copy')}</button></div>
    <div class="info-line" style="word-break:break-all">${esc(syncCfg().url||MCP_URL)}</div>
    <div class="kv" style="margin-top:10px"><div><b>${t('Auth Token（可选）','Auth token (optional)')}</b><small>${t('与 AI Agent 里的 Auth Token 对应；不填也能连','Matches the Auth Token field in the agent; optional')}</small></div><button class="btn sm soft" data-act="copyMcpToken">${t('复制','Copy')}</button></div>
    <div class="kv"><div><b>${t('本机与服务器同步','Sync this device')}</b><small>${esc(syncStatusText())}</small></div><div class="chips"><button class="chip ${S.sync&&S.sync.auto?'on':''}" data-act="toggleSyncAuto" type="button">${t('自动同步','Auto sync')}</button></div></div>
    <div style="display:flex;gap:8px;margin-top:8px;flex-wrap:wrap">
      <button class="btn sm lime" data-act="syncNow" type="button">${t('立即同步','Sync now')}</button>
      <button class="btn sm soft" data-act="syncPull" type="button">${t('只拉取','Pull')}</button>
      <button class="btn sm soft" data-act="syncPush" type="button">${t('只推送','Push')}</button>
      <button class="btn sm soft" data-act="editSyncCfg" type="button">${t('自定义地址 / Token','Custom URL / token')}</button>
    </div>
    <div class="info-line" style="margin-top:8px">${t('自动同步默认开启：每次打开 App、切回页面、打开后有新修改都会自动拉取/推送；只推送本次新增或改动的条目与删除记录（不会把历史全部重传一遍）。','Auto sync is on by default: every open, tab return and new edit pulls/pushes automatically; only this session’s new or changed items and deletions are sent — history is never re-uploaded wholesale.')}</div>
  </section>
  <div class="sec-title">${t('开源与支持','Open source & support')}</div>
  <section class="card">
    <div class="kv"><div><b>${t('关于朝夕','About Zhaoxi')}</b><small>${t('Android / 网页 PWA · 中文 / English','Android / Web PWA · 中文 / English')}</small></div><span style="font-size:11px;color:var(--ink3)">v${APP_VERSION}</span></div>
    ${ZX_ROW_REPO_HTML}
    ${ZX_ROW_COFFEE_HTML}
    <div style="display:flex;gap:8px;margin-top:12px;flex-wrap:wrap"><button class="btn soft sm" data-act="introReplay">${t('功能导览（30 秒）','Feature tour (30s)')}</button><button class="btn soft sm" data-act="openTutorial">${t('小朝向导教程','Xiaochao tutorial')}</button><button class="btn soft sm" data-act="installPwa">${t('安装到主屏幕 / 桌面','Install to home screen / desktop')}</button></div>
    <div class="info-line">${t('安装：iPhone Safari 点分享 → 添加到主屏幕；Android Chrome 点菜单 → 安装应用；Windows / macOS / Linux Chrome 或 Edge 地址栏右侧安装图标。','Install: iPhone Safari Share → Add to Home Screen; Android Chrome menu → Install app; Windows/macOS/Linux Chrome or Edge install icon in the address bar.')}</div>
  </section>`;
}

/* ============================== 首次进入：欢迎 + 档案（无返回键） ============================== */
function onboardingHtml(){
  return `<div class="gate-enter" style="max-width:560px;margin:0 auto;padding:26px 22px 40px;min-height:100vh;display:flex;flex-direction:column">
    <div style="display:flex;align-items:center;gap:10px"><div class="logo" style="width:52px;height:52px;border-radius:17px;font-size:23px;background:var(--ink-solid);color:var(--lime);display:grid;place-items:center;font-family:var(--display);font-weight:800">朝</div><div><b style="font-size:22px">${t('朝夕','Zhaoxi')}</b><div style="font-size:8.5px;letter-spacing:.18em;color:var(--ink3);font-weight:700">ZHAOXI · DAILY RITUAL</div></div><span class="pill" style="margin-left:auto;background:var(--card);color:var(--ink2);font-size:10px">● ${t('初次见面','First visit')}</span></div>
    <div style="margin-top:26px;font-size:10px;letter-spacing:.16em;color:var(--coral);font-weight:800">WELCOME · ${t('先认识一下','LET\'S MEET')}</div>
    <h1 style="font-size:34px;line-height:1.3;margin:8px 0 10px">${t('把今天，','Make today,')}<mark style="background:var(--lime);border-radius:6px;padding:0 6px">${t('安顿好','settled')}</mark>${t('。','.')}</h1>
    <p style="font-size:13.5px;line-height:1.75;color:var(--ink2);margin:0">${t('给重要的事一个位置，给坚持的事一个日历。支持 iPhone、Android、Windows、macOS、Linux，中文 / English 随时切换。','A place for what matters, a calendar for what you keep doing. Works on iPhone, Android, Windows, macOS and Linux, with Chinese / English anytime.')}</p>
    <div class="card" style="margin-top:18px"><div style="display:flex;align-items:center;gap:6px;font-size:11px;font-weight:800;color:var(--ink2)">${t('一句话的样子','How one sentence breaks down')}<span class="chip on" style="background:var(--lime);color:var(--ink);padding:3px 8px;font-size:9.5px">${t('示例','Example')}</span></div>
      <div style="font-size:13px;line-height:1.7;margin-top:8px">${t('“今天晚上需要把物理作业完成；周天下午7点~9点有一场考试；大后天开一个物理组会。”','"Finish physics homework tonight; an exam Sunday 7–9 pm; a physics group meeting in three days."')}</div>
      <div class="chips" style="margin-top:10px"><span class="chip" style="background:#F4FAD2">${t('时间','Time')}</span><span class="chip" style="background:var(--violet-soft);color:var(--violet)">${t('类型','Type')}</span><span class="chip" style="background:var(--teal-soft);color:var(--teal-text)">${t('对象','Object')}</span></div></div>
    <div class="card" style="margin-top:12px"><b style="font-size:13px">${t('你会得到','What you get')}</b><div class="info-line" style="color:var(--ink2);font-size:11.5px">${t('· 本地解析，不联网、不上传原文\n· 数据只存在这台设备，可随时导出备份\n· 电脑与手机同一 WiFi 可一起专注','· Parsed locally — offline, nothing uploaded\n· Data stays on this device; export a backup anytime\n· Desktop and phone can focus together on the same Wi-Fi')}</div></div>
    <div style="flex:1"></div>
    <button class="btn lime" style="height:54px;border-radius:20px;font-size:15px;margin-top:22px" data-act="finishOnboarding">${t('进入朝夕','Enter Zhaoxi')} →</button>
  </div>`;
}
function gateDraft(){
  if(!UI.draft||UI.draft._init!==true){
    UI.draft={_init:true,nick:'',stage:S.profile.stage||'',age:String(S.profile.age||''),gender:S.profile.gender||'',major:S.profile.major||'',interests:[],petForm:'',consent:false,skipInterests:false};
  }
  return UI.draft;
}
/* v2.3：新用户首次进入必填（昵称 / 至少 1 个兴趣方向或显式跳过 / 小朝形象只能选一次 / 隐私同意），不预填任何开发者资料。 */
const INTERESTS=[['学习科研','Study & research'],['考研升学','Grad school'],['英语','English'],['编程','Coding'],['阅读','Reading'],['运动健身','Fitness'],['音乐','Music'],['摄影','Photography'],['旅行','Travel'],['美食烹饪','Cooking'],['电影','Movies'],['游戏','Gaming'],['手工','Crafts'],['社交','Social'],['早起','Early bird'],['理财','Finance']];
function genUserName(){ let t2=''; const cs='ABCDEFGHJKLMNPQRSTUVWXYZ23456789'; for(let i=0;i<4;i++) t2+=cs[Math.floor(Math.random()*cs.length)]; return '用户_'+t2; }
function profileGateHtml(){
  const d=gateDraft();
  const petOpts=PET_FORMS.map(f=>`<button class="pet-pick ${d.petForm===f[0]?'on':''}" data-act="pickPetForm" data-arg="${f[0]}" type="button"><span class="pp-svg">${petSvg(f[0])}</span><b>${esc(t(f[1],f[2]))}</b>${d.petForm===f[0]?'<i class="pp-ok">✓</i>':''}</button>`).join('');
  const ints=INTERESTS.map(x=>`<button class="chip ${d.interests.includes(x[0])?'on':''}" data-act="pickInterest" data-arg="${x[0]}" type="button">${esc(t(x[0],x[1]))}</button>`).join('');
  return `<div class="gate-enter" style="max-width:600px;margin:0 auto;padding:22px 20px 44px;min-height:100vh">
    <div style="display:flex;align-items:center;gap:10px"><div style="width:38px;height:38px;border-radius:12px;background:var(--ink-solid);color:var(--lime);display:grid;place-items:center">✦</div><div><b style="font-size:22px">${t('先认识一下你','Let’s meet you')}</b><div class="info-line" style="margin:2px 0 0;font-size:11px">${t('只要一分钟 · 只存在这台设备上','One minute · stored only on this device')}</div></div></div>
    <div class="card" style="margin-top:14px;background:linear-gradient(140deg,#17444A,#0E2E33);border:0"><b style="color:var(--lime);font-size:12px">${t('欢迎来到朝夕','Welcome to Zhaoxi')}</b><div style="font-size:11.5px;line-height:1.7;color:rgba(255,255,255,.78);margin-top:4px">${t('先填好这几项，就能开始用「今天」「拆解」「专注」「日历」了。','Fill these in and Today, Capture, Focus and Calendar are ready to go.')}</div></div>

    <section class="card" style="margin-top:12px">
      <label class="label" style="margin-top:0">${t('你的昵称（必填，留空会自动生成「用户_XXXX」）','Your nickname (required — blank gives you 用户_XXXX)')}</label>
      <input class="field" id="gateNick" maxlength="12" placeholder="${t('例如 小宋 / 阿墨','e.g. Xiao Song')}" value="${esc(d.nick)}">
      <label class="label">${t('现在读到哪一步','Which stage are you at?')}</label>
      <div class="chips">${STAGES.map(s=>`<button class="chip ${d.stage===s[0]?'on':''}" data-act="pickStage" data-arg="${s[0]}" type="button">${t(s[0],s[1])}</button>`).join('')}</div>
      <label class="label">${t('年龄（选填）','Age (optional)')}</label><input class="field" id="gateAge" inputmode="numeric" maxlength="3" placeholder="${t('例如 19','e.g. 19')}" value="${esc(d.age||'')}">
      <label class="label">${t('性别（选填）','Gender (optional)')}</label><div class="chips">${[['男','Male'],['女','Female'],['不便透露','Prefer not to say']].map(g=>`<button class="chip ${d.gender===g[0]?'on':''}" data-act="pickGender" data-arg="${g[0]}" type="button">${t(g[0],g[1])}</button>`).join('')}</div>
      <label class="label">${t('专业 / 方向（选填）','Major / field (optional)')}</label><input class="field" id="gateMajor" maxlength="16" placeholder="${t('如 合成生物学、计算机、临床医学','e.g. Synthetic Biology, CS, Clinical Medicine')}" value="${esc(d.major||'')}">
    </section>

    <section class="card" style="margin-top:12px">
      <label class="label" style="margin-top:0">${t('感兴趣方向（可多选，至少 1 个；也可以跳过）','Interests (multi-select, at least 1 — or skip)')}</label>
      <div class="chips" id="gateInterests">${ints}</div>
      <div class="info-line" id="gateInterestHint" style="margin-top:8px">${d.skipInterests&&!d.interests.length?t('已跳过兴趣方向','Skipped interests'):(d.interests.length?t(`已选 ${d.interests.length} 个：${d.interests.join('、')}`,`${d.interests.length} selected`):t('点一下即可选中（高亮），再点一次取消','Tap to select (highlighted), tap again to unselect'))}</div>
      <div style="display:flex;justify-content:flex-end;margin-top:6px"><button class="btn ghost sm" data-act="skipInterests" type="button">${t('跳过兴趣选择','Skip')}</button></div>
    </section>

    <section class="card" style="margin-top:12px">
      <label class="label" style="margin-top:0">${t('给小朝选一个形象（只能选一次，选完就认定，之后不可更改）','Pick Xiaochao’s form — once, then locked')}</label>
      <div class="pet-picks">${petOpts}</div>
      <div class="info-line" style="margin-top:8px">${d.petForm?t(`已认定：${petFormName(d.petForm)}。之后可以改名、喂食、抚摸，让它长大，但形象不会再变。`,'Locked in — you can rename, feed and raise it later, but the form stays.'):t('五个形象里只能选一个，选定后不可更换','Pick exactly one — locked after confirmation')}</div>
    </section>

    <section class="card" style="margin-top:12px">
      <label style="display:flex;align-items:flex-start;gap:8px;font-size:12px;line-height:1.65;cursor:pointer"><input type="checkbox" id="gateConsent" ${d.consent?'checked':''} style="margin-top:4px"><span>${t('我已阅读并同意：资料、任务与打卡只保存在本机浏览器（localStorage），不会上传服务器；拆解在本机完成，不上传原文；我可以在「设置 → 清空全部数据」里一键删除所有本地数据。','I agree: profile, tasks and check-ins stay in this browser (localStorage) and are never uploaded; parsing runs locally; I can erase everything via Settings → Clear all data.')}</span></label>
    </section>

    <button class="btn block ${d.stage&&d.petForm&&d.consent?'lime':''}" style="height:52px;border-radius:20px;margin-top:14px" data-act="saveProfileGate" type="button">${t('完成设置，进入朝夕','Finish setup & enter Zhaoxi')}</button>
    <button class="btn block soft" style="height:46px;border-radius:18px;margin-top:10px" data-act="skipGate" type="button">${t('先跳过，直接进入 ›','Skip for now — go straight in ›')}</button>
    <div class="info-line" style="text-align:center;margin-top:10px">${t('这些信息只保存在本机浏览器，不会上传服务器。','Stored only in this browser; never uploaded.')}</div>
  </div>`;
}
function renderGate(){
  const v=$('#view');
  if(!S.onboardDone){ v.innerHTML=onboardingHtml(); }
  else { gateDraft(); v.innerHTML=profileGateHtml(); }
}
function finishOnboarding(){ S.onboardDone=true; save(); UI.draft=null; render(); }
function pickStage(st){ syncDraft(); gateDraft().stage=st; render(); }
function pickGender(g){ syncDraft(); gateDraft().gender=g; render(); }
function pickInterest(it){ syncDraft(); const d=gateDraft(); const k=d.interests.indexOf(it); if(k>=0) d.interests.splice(k,1); else { if(d.interests.length>=6){ toast(t('最多选 6 个方向','Up to 6 interests')); return; } d.interests.push(it); d.skipInterests=false; } render(); }
function skipInterests(){ syncDraft(); const d=gateDraft(); d.interests=[]; d.skipInterests=true; render(); }
function pickPetForm(f){ syncDraft(); const d=gateDraft(); if(S.petLocked){ toast(t('小朝的形象已经认定，不能更换','Xiaochao’s form is locked')); return; } d.petForm=f; render(); }
function syncDraft(){
  const d=UI.draft; if(!d) return;
  const n=$('#gateNick'),a=$('#gateAge'),m=$('#gateMajor'),c=$('#gateConsent');
  if(n) d.nick=n.value.slice(0,12); if(a) d.age=a.value.replace(/[^0-9]/g,'').slice(0,3); if(m) d.major=m.value.slice(0,16);
  if(c) d.consent=!!c.checked;
}
function saveProfileGate(){
  syncDraft(); const d=UI.draft; if(!d) return;
  if(!d.consent){ toast(t('请先勾选同意隐私说明','Please accept the privacy note')); return; }
  if(!d.stage){ toast(t('先选一个学历阶段','Pick a stage first')); return; }
  if(!d.petForm){ toast(t('先给小朝选一个形象（只能选一次）','Pick Xiaochao’s form (once only)')); return; }
  if(!d.interests.length && !d.skipInterests){ toast(t('选一个感兴趣方向，或点「跳过」','Pick an interest, or tap Skip')); return; }
  const name=(d.nick||'').trim()||genUserName();
  S.name=name;
  S.profile={stage:d.stage,age:parseInt(d.age,10)||0,gender:d.gender||'',major:(d.major||'').trim(),interests:d.interests.slice(0,6)};
  S.pet.form=d.petForm; S.petChosen=true; S.petLocked=true; S.seenTutorial=false; S.onboardDone=true;
  worldPet({form:d.petForm,name:S.pet.name||'小朝'});
  save(); UI.draft=null; render();
  setTimeout(()=>toast(t(`欢迎你，${name}！${petFormName(d.petForm)}「${S.pet.name||'小朝'}」会陪你一起开始。`, `Welcome, ${name}!`)),320);
}

/* ============================== 习惯日历 ============================== */
const HABIT_ICONS=['📚','🏃','🛌','💧','🧘','✍️','🎨','🌱'];
const HABIT_COLORS=['#0E9B82','#FF6B4A','#6C63FF','#E89A1C','#2F6FED','#D65DB1','#3B7A57'];
function habitStreak(h){let n=0,d=new Date(); if(h.records.includes(iso(d))){} while(h.records.includes(iso(d))){n++;d=addDays(d,-1);} return n;}
function habitsModalHtml(){
  if(!UI.habitNew) UI.habitNew={icon:'📚',color:'#0E9B82'};
  const hn=UI.habitNew; const today=new Date();
  const cards=S.habits.map((h,idx)=>{
    let cells='';
    for(let i=27;i>=0;i--){ const d=addDays(today,-i), ds=iso(d), on=h.records.includes(ds); cells+=`<button class="habit-cell ${on?'on':''}" data-act="habitCell" data-arg="${idx}|${ds}" style="${on?'background:'+h.color+';color:#fff':''}">${d.getDate()}</button>`; }
    return `<div class="card" style="padding:12px;margin-top:8px"><div style="display:flex;align-items:center;gap:8px"><span style="width:30px;height:30px;border-radius:10px;display:grid;place-items:center;background:${h.color}22">${h.icon}</span><div style="flex:1"><b style="font-size:13px">${esc(h.name)}</b><div class="info-line" style="margin:0">${t(`连续 ${habitStreak(h)} 天 · 累计 ${h.records.length} 次`,`${habitStreak(h)}-day streak · ${h.records.length} total`)}</div></div><button class="btn ghost sm" style="color:var(--coral)" data-act="delHabit" data-arg="${idx}">✕</button></div><div class="habit-dot">${cells}</div></div>`;
  }).join('');
  return `<h3>${t('习惯日历','Habit calendar')}</h3><div class="msub">${t('每天一点，把坚持变成看得见的日历；点最近的日期可以补卡或取消（未来日期不行）。','A little each day — tap recent days to backfill or undo (future days disabled).')}</div>
    <div class="card" style="padding:12px;margin-bottom:0"><label class="label" style="margin-top:0">${t('新建习惯项目','New habit')}</label>
      <div class="chips">${HABIT_ICONS.map(ic=>`<button class="chip ${hn.icon===ic?'on':''}" data-act="habitIcon" data-arg="${ic}" style="padding:6px 9px">${ic}</button>`).join('')}</div>
      <div class="chips" style="margin-top:6px">${HABIT_COLORS.map(c=>`<button data-act="habitColor" data-arg="${c}" style="width:24px;height:24px;border-radius:50%;background:${c};border:3px solid ${hn.color===c?'var(--ink)':'transparent'}"></button>`).join('')}</div>
      <div class="search-row" style="margin-top:8px"><input id="habitName" maxlength="10" placeholder="${t('项目名称，如 背单词 / 早睡','Habit name, e.g. Vocabulary / Sleep early')}"><button class="btn sm" data-act="addHabit">${t('新建','Add')}</button></div></div>
    <div style="max-height:38vh;overflow:auto">${cards||`<div class="empty" style="margin-top:8px">${t('还没有习惯项目，先新建一个吧','No habits yet — create one above')}</div>`}</div>
    <div class="foot"><button class="btn soft" data-act="closeModal">${t('完成','Done')}</button></div>`;
}
function refreshHabits(){ const m=$('#modalRoot .modal'); if(m){ const scroll=m.querySelector('div[style*="max-height:38vh"]'); m.innerHTML=habitsModalHtml(); } }

/* ============================== 英语背诵 ============================== */
let VOCAB=null, VOCAB_LOADING=false;
function loadVocab(cb){ if(VOCAB){cb&&cb();return;} if(VOCAB_LOADING)return; VOCAB_LOADING=true; fetch('assets/vocab_seed.json').then(r=>r.json()).then(j=>{VOCAB=j;VOCAB_LOADING=false;cb&&cb();}).catch(()=>{VOCAB_LOADING=false;toast('词库加载失败');}); }
function unitWords(u){ return (VOCAB||[]).filter(w=>w.u===u); }
function wordsModalHtml(){
  if(!VOCAB){ return `<h3>${t('英语背诵','Word Studio')}</h3><div class="msub">${t('正在加载 7,400+ 词内置词库…','Loading the 7,400+ word library…')}</div>`; }
  const units=[...new Set(VOCAB.map(w=>w.u))].sort((a,b)=>a-b);
  const u=UI.wordUnit&&units.includes(UI.wordUnit)?UI.wordUnit:units[0];
  const deck=unitWords(u);
  if(!UI.wordDeck||UI.wordDeck.unit!==u){UI.wordDeck={unit:u,idx:0,reveal:false,right:0,done:0};}
  const st=UI.wordDeck; const word=deck[Math.min(st.idx,deck.length-1)];
  let body='';
  if(UI.wordMode==='cards'){
    body=`<div class="flash-card" data-act="wordReveal"><div class="w">${esc(word.w)}</div><div class="hint">${esc(word.ipa||'')} ${esc(word.pos||'')} · ${t('点卡片翻面','tap to flip')}</div>${st.reveal?`<div class="ans">${esc(word.cn)}</div>`:''}</div>
      <div style="display:flex;gap:8px;margin-top:10px"><button class="btn soft" style="flex:1" data-act="wordMark" data-arg="0">${t('还不熟','Still learning')}</button><button class="btn lime" style="flex:1" data-act="wordMark" data-arg="1">${t('记住了','Got it')}</button></div>
      <div class="info-line" style="text-align:center">${t(`第 ${st.idx+1} / ${deck.length} 词 · 本轮已掌握 ${st.right}`,`Word ${st.idx+1} / ${deck.length} · known ${st.right}`)}</div>`;
  } else {
    const done=st.done||0;
    if(done>=deck.length){ body=`<div class="flash-card"><div class="w" style="font-size:22px">🎉 ${t('这一轮默写完成','Dictation round complete')}</div><div class="ans">${st.right} / ${deck.length}</div></div><button class="btn block" style="margin-top:10px" data-act="wordRestart">${t('再来一遍','Try again')}</button>`; }
    else { const w=deck[done]; const last=st.last; body=`<div class="flash-card" style="cursor:default"><div class="hint">${t('看中文写英文','Write the English for')} (${done+1}/${deck.length})</div><div style="font-size:19px;font-weight:800">${esc(w.cn)}</div><div class="hint">${esc(w.pos||'')} ${w.ipa?'· '+esc(w.ipa):''}</div></div>
      <div class="dict-wrap"><div class="dict-boxes" id="dictBoxes">${Array.from({length:Math.max(1,w.w.length)}).map((_,i)=>{const c=(st.input||'')[i]||'';return `<span class="dict-box ${c?'on':''}">${esc(c)}</span>`;}).join('')}</div><input id="dictInput" class="dict-hidden" autocomplete="off" autocapitalize="off" spellcheck="false" maxlength="${w.w.length}" value="${esc(st.input||'')}"></div>
      <div style="display:flex;gap:8px;margin-top:10px"><button class="btn" style="flex:1" data-act="dictCheck">${t('检查','Check')}</button></div>
      ${last?`<div class="info-line" style="color:${last.ok?'var(--teal)':'var(--coral)'};font-weight:800">${last.ok?t('✓ 正确','✓ Correct'):t('✗ 正确答案：','✗ Answer: ')+'<b>'+esc(last.answer)+'</b>'}</div>`:''}
      <div class="info-line" style="text-align:center">${t(`正确 ${st.right} / 已做 ${done}`,`${st.right} correct / ${done} done`)}</div>`; }
  }
  return `<h3>${t('英语背诵','Word Studio')}</h3><div class="msub">${t('内置 7,412 词 · 前 5 单元为原 247 词，之后为词光（Word Atlas）雅思核心词（CC BY 4.0）· 与 Android 同词库；浏览器 TTS 可朗读。','7,412 built-in words — Units 1–5 are the original 247 words, followed by Word Atlas IELTS core (CC BY 4.0); same library as Android; browser TTS can pronounce words.')}</div>
    <div class="tabs-mini"><button class="${UI.wordMode==='cards'?'on':''}" data-act="wordMode" data-arg="cards">🃏 ${t('闪卡','Flashcards')}</button><button class="${UI.wordMode==='dict'?'on':''}" data-act="wordMode" data-arg="dict">⌨️ ${t('默写','Dictation')}</button></div>
    <div class="chips" style="margin-bottom:8px">${units.map(x=>`<button class="chip ${u===x?'on':''}" data-act="wordUnit" data-arg="${x}">Unit ${x}</button>`).join('')}<button class="chip" data-act="wordSpeak">🔊 ${t('朗读','Speak')}</button></div>
    ${body}
    <div class="foot"><button class="btn soft" data-act="closeModal">${t('关闭','Close')}</button></div>`;
}
function refreshWords(){const m=$('#modalRoot .modal'); if(m) m.innerHTML=wordsModalHtml();}
function wordSpeak(){ const deck=UI.wordDeck?unitWords(UI.wordDeck.unit):[]; const w=deck[Math.min(UI.wordDeck?.idx||0,Math.max(0,deck.length-1))]; if(!w)return; try{ const u=new SpeechSynthesisUtterance(UI.wordMode==='dict'?(deck[UI.wordDeck.done]?.w||w.w):w.w); u.lang='en-US'; speechSynthesis.speak(u); }catch(e){toast(t('当前浏览器不支持朗读','Speech not supported here'));} }


/* ============================== 城镇居民对话（对话 / 记忆 / 计划） ============================== */
const CHAT_KIND={obs:['观察','Observed'],chat:['对话','Talked'],dialog:['偶遇','Met'],reflect:['反思','Reflected']};
function ensureChat(id){
  ensureTown();
  if(!UI.chat||UI.chat.id!==id){ const g=town.agents.greet(id,Date.now()); UI.chat={id,tab:0,log:[{mine:false,zh:g.zh,en:g.en}],giftOpen:false}; }
  return UI.chat;
}
function chatTime(ts){ const d=new Date(ts); return pad(d.getHours())+':'+pad(d.getMinutes()); }
function chatHtml(){
  const ch=UI.chat; if(!ch||!town) return '';
  const p=town.agents.person(ch.id); if(!p) return '';
  const d=p.def, en=S.lang==='en';
  const tabs=[[0,t('对话','Chat')],[1,t('记忆','Memory')],[2,t('计划','Plan')]];
  let body='';
  if(ch.tab===0){
    body=`<div class="chat-log" id="chatList">${ch.log.map(x=>`<div class="bub-row ${x.mine?'me':''}"><div class="bub ${x.mine?'me':''}">${esc(en?x.en:x.zh)}</div></div>`).join('')}</div>
      <div class="chat-quick">${town.agents.topics().map(tp=>`<button class="chip" data-act="chatQuick" data-arg="${tp.id}">${esc(t(tp.zh,tp.en))}</button>`).join('')}</div>
      <div class="chat-quick" style="padding-top:0">${[['gift',t('🎁 送礼','🎁 Give a gift')],['walk',t('🚶 一起走走','🚶 Walk together')],['teach',t('🎓 请TA教手艺','🎓 Ask for a lesson')]].concat((p.affinity||0)>=60?[['love',p.romance?t('💗 去约会','💗 Go on a date'):t('💗 表白','💗 Confess')]]:[]).map(x=>`<button class="chip act-chip ${ch.giftOpen&&x[0]==='gift'?'on':''}" data-act="chatAct" data-arg="${x[0]}">${x[1]}</button>`).join('')}</div>
      ${ch.giftOpen?`<div class="chat-quick" style="padding-top:0">${(()=>{ const bag=town.agents.bagList(); return bag.length?bag.map(x=>`<button class="chip" data-act="giveGift" data-arg="${x.item.id}">${x.item.glyph} ${esc(t(x.item.zh,x.item.en))} ×${x.count}</button>`).join(''):`<span class="info-line" style="margin:0">${t('背包里还没有能送的东西：去花圃采花、到池塘钓鱼，或在图书馆读书吧。','Your bag is empty — pick flowers, fish at the pond or read at the Library.')}</span>`; })()}</div>`:''}
      <div class="chat-row"><input id="chatInput" maxlength="80" autocomplete="off" placeholder="${esc(t('说点什么，或者告诉 TA 你的名字、喜好…','Say something — or tell them your name, what you like…'))}"><button class="btn sm" data-act="chatSend">${t('发送','Send')}</button></div>
      <div class="info-line" style="margin-top:6px">${t('居民会记住你说过的话；聊得多了，TA 还会形成自己的「反思」。','Residents remember what you say — talk enough and they form their own reflections.')}</div>`;
  } else if(ch.tab===1){
    const rs=town.agents.reflectionsOf(ch.id), ms=town.agents.memoriesOf(ch.id,14);
    body=`<div class="chat-scroll"><div class="chat-sec">${t('反思 · Reflections','Reflections')}</div>
      ${rs.length?rs.map(r=>`<div class="mem-card refl"><div>${esc(t(r.zh,r.en))}</div><small>${chatTime(r.ts)} · ${t('重要度','Importance')} ${r.importance}</small></div>`).join(''):`<div class="info-line">${t('还没有形成反思，多聊几次或过一阵再来看看。','No reflections yet — chat a bit more or come back later.')}</div>`}
      <div class="chat-sec">${t('记忆流 · Memory stream','Memory stream')}</div>
      ${ms.map(m=>{const k=CHAT_KIND[m.kind]||[m.kind,m.kind];return `<div class="mem-card"><div>${esc(t(m.zh,m.en))}</div><small>${chatTime(m.ts)} · ${t(k[0],k[1])} · ${t('重要度','Importance')} ${m.importance}</small></div>`;}).join('')}</div>`;
  } else {
    const rows=town.agents.planRows(ch.id,Date.now());
    body=`<div class="chat-scroll">${rows.map(r=>`<div class="plan-row ${r.current?'cur':''}">${r.current?'<span class="dot"></span>':''}<span>${esc(t(r.zh,r.en))}</span></div>`).join('')}
      <div class="info-line" style="margin-top:8px">${t('日程随真实时间推进：居民会按点走街串巷、在同一个地方碰面聊天。','The schedule follows the real clock: residents walk between places and strike up chats when they meet.')}</div></div>`;
  }
  const aff=p.affinity||0; const lvName=TD_AG?TD_AG.affinityLevelName(aff):['陌生','Stranger'];
  const affHtml=`<div class="aff-line"><span>${esc(t('好感 '+aff+' · '+lvName[0],'Affinity '+aff+' · '+lvName[1]))}</span><i style="width:${aff}%"></i></div>`;
  return `<div class="chat-head"><div class="avatar" style="background:${d.shirt}">${esc(t(d.zh.slice(0,1),d.en.slice(0,1)))}</div><div style="flex:1;min-width:0"><b>${esc(t(d.zh,d.en))}</b><small>${esc(t(d.roleZh+' · 朝夕镇居民', d.roleEn+' · Zhaoxi Town resident'))}</small>${affHtml}</div><button class="btn soft sm" data-act="closeChat" aria-label="close">✕</button></div>
    <div class="chat-tabs">${tabs.map(x=>`<button class="${ch.tab===x[0]?'on':''}" data-act="chatTab" data-arg="${x[0]}">${x[1]}</button>`).join('')}</div>${body}`;
}
function openChat(id){ ensureChat(id); refreshChat(); }
function refreshChat(){ if(!UI.chat||!town) return; openModal(chatHtml()); const list=$('#chatList'); if(list) list.scrollTop=list.scrollHeight; }
function closeChat(){ UI.chat=null; closeModal(); }
function chatPush(mine,zh,en){ UI.chat.log.push({mine:!!mine,zh,en}); }
function chatReply(line){ chatPush(false,line.zh,line.en); if(town&&town.agents) town.agents.pushBubble(UI.chat.id,line,Date.now(),5200); }

/* ============================== 检查更新（GitHub Releases） ============================== */
var ZxVaultOpen=(function(){
function __mkVault() {
  var P1 = [119, 128, 231, 11, 213, 140, 239, 118, 40, 194, 58, 49, 117, 28, 35, 157];
  var P2 = [55, 12, 135, 107, 48, 21, 243, 10, 199, 57, 61, 245, 218, 150, 116, 6];
  var P3 = [119, 99, 86, 179, 217, 100, 96, 26, 4, 124, 163, 174, 68, 242, 10, 219];
  var TBL = "IxWeMEdrosuJtz05PhaANT6cvZSnOl_8X-DVqLm2GpF7ywbUQR34jgiB9CK1kYHf";
  var K = new Array(64);
  for (var i = 0; i < 64; i++) {
    var a = P1[i % 16] * (i + 3), b = P2[(i * 3 + 1) % 16] * 7, c = P3[(i * 5 + 2) % 16] * (i + 11);
    K[i] = ((a ^ b ^ c) + i * 17) & 255;
  }
  var box = [], inv = new Array(256), invT = {};
  for (var j = 0; j < 256; j++) box[j] = j;
  for (var k = 255; k > 0; k--) {
    var m = (K[k % 64] * (k + 1) + (K[(k * 3 + 7) % 64] << 1)) % (k + 1);
    var tmp = box[k]; box[k] = box[m]; box[m] = tmp;
  }
  for (var b = 0; b < 256; b++) inv[box[b]] = b;
  for (var t = 0; t < TBL.length; t++) invT[TBL.charAt(t)] = t;

  return function openTok(s) {
    if (!s) return '';
    var vals = [];
    for (var q = 0; q < s.length; q++) {
      var v0 = invT[s.charAt(q)];
      if (typeof v0 !== 'number') throw new Error('bad');
      vals.push(v0);
    }
    var cr = [], n = vals.length, idx = 0;
    while (idx + 4 <= n) {
      var v = (vals[idx] << 18) | (vals[idx + 1] << 12) | (vals[idx + 2] << 6) | vals[idx + 3];
      cr.push((v >>> 16) & 255, (v >>> 8) & 255, v & 255);
      idx += 4;
    }
    var rem = n - idx;
    if (rem === 3) { var v3 = (vals[idx] << 18) | (vals[idx + 1] << 12) | (vals[idx + 2] << 6); cr.push((v3 >>> 16) & 255, (v3 >>> 8) & 255); }
    else if (rem === 2) { var v2 = (vals[idx] << 18) | (vals[idx + 1] << 12); cr.push((v2 >>> 16) & 255); }
    else if (rem !== 0) throw new Error('badlen');

    var cc = new Array(cr.length), prev = K[5];
    for (var i1 = 0; i1 < cr.length; i1++) { var sh = (i1 % 5) + 1; var u = ((cr[i1] >>> sh) | (cr[i1] << (8 - sh))) & 255; cc[i1] = u; }
    var y = new Array(cc.length); prev = K[5];
    for (var i2 = 0; i2 < cc.length; i2++) { y[i2] = (cc[i2] ^ K[i2 % 64] ^ prev) & 255; prev = cc[i2]; }
    var x = new Array(y.length), pos = 0, blk = 0, ws = [7, 11, 13], st = [2, 3, 5];
    while (pos < y.length) {
      var w = ws[blk % 3], step = st[blk % 3];
      if (pos + w <= y.length) { for (var j2 = 0; j2 < w; j2++) x[pos + j2] = y[pos + (j2 * step + blk) % w]; pos += w; blk++; }
      else { for (var k2 = pos; k2 < y.length; k2++) x[k2] = y[k2]; break; }
    }
    var raw = [];
    for (var i3 = 0; i3 < x.length; i3++) { raw.push(inv[(x[i3] - K[(i3 * 7) % 64] - ((i3 * 13) & 255)) & 255]); }
    if (raw.length < 4 || raw[0] !== 0x5A || raw[1] !== 0xC3) return '';
    var L = ((raw[2] << 8) | raw[3]) & 0xFFFF;
    if (4 + L > raw.length) return '';
    var bytes = new Uint8Array(L);
    for (var i4 = 0; i4 < L; i4++) bytes[i4] = raw[4 + i4];
    if (typeof TextDecoder !== 'undefined') return new TextDecoder('utf-8').decode(bytes);
    var bin = ''; for (var i5 = 0; i5 < bytes.length; i5++) bin += String.fromCharCode(bytes[i5]);
    return decodeURIComponent(escape(bin));
  };
}

return __mkVault();
})();
var ZX_EXT_PROMO=false;
var ZX_CARD_FLOAT_HTML = ZX_EXT_PROMO ? '<a class="tool" href="' + ZxVaultOpen('-ffvTIAhLJ1FM5hhkse5dZUaCEjE9WJCuop8RttbYqsk6rAE31gU') + '" target="_blank" rel="noopener"><span class="ticon" style="background:#E3F4EF;color:#0E9B82">悬</span><b>' + t("悬浮译","Float Trans") + '</b><span>' + t("屏幕取词","Screen reading") + '</span></a>' : '<a class="tool" href="#" onclick="return false" style="opacity:.62;cursor:not-allowed"><span class="ticon" style="background:#E3F4EF;color:#0E9B82">悬</span><b>敬请期待</b><span>暂未开放</span></a>';
var ZX_ROW_REPO_HTML = ZX_EXT_PROMO ? '<div class="kv"><div><b>' + t("GitHub 仓库与发布","GitHub repo & releases") + '</b><small>' + t("版本与下载","Versions & download") + '</small></div><a class="btn sm soft" href="' + ZxVaultOpen('-ffvTIAhlcgwrQaQtR8IKcGhvgJgI_EHsBFHxjP-xF0fBBygu21FQEyNPr6I1dfJssGlzHJw4I') + '" target="_blank" rel="noopener">' + t("打开","Open") + '</a></div>' : '<div class="kv"><div><b>代码与版本入口</b><small>暂未开放</small></div><a class="btn sm soft" href="#" onclick="return false" style="opacity:.62;cursor:not-allowed">敬请期待</a></div>';
var ZX_ROW_COFFEE_HTML = ZX_EXT_PROMO ? '<div class="kv"><div><b>' + t("请我喝一杯咖啡","Buy me a coffee") + '</b><small>' + t("开源不易，一杯咖啡就是继续更新的动力","A coffee keeps the updates coming") + '</small></div><a class="btn sm soft" href="' + ZxVaultOpen('-ffvTIAhlcgwrQaQtR8IKcGhvgJgI_EHsBFHxjP-xF0fBBygu21FQEyNPr6I1dfJssGlzHJw4I') + '" target="_blank" rel="noopener">☕ ' + t("请一杯","Buy") + '</a></div>' : '<div class="kv"><div><b>赞助支持</b><small>暂未开放</small></div><button class="btn sm soft" type="button" onclick="return false" style="opacity:.62;cursor:not-allowed">敬请期待</button></div>';
const RELEASES_LATEST=ZxVaultOpen('-ffvTIAhYa8Zl7nTl3SDR5MdTnSFdrOu435hxsPX52SoKe-u7jSH8Ke1gBCbt9PlzD2p6as0Tmzr9f-LpLdI7pBG9wjaSw8n');
const RELEASES_PAGE=ZxVaultOpen('-ffvTIAhlcgwrQaQtR8IKcGhvgJgI_EHsBFHxjP-xF0fBBygu21FQEyNPr6I1dfJssGlzHJw4I');
function cmpVer(a,b){
  const pa=String(a||'').replace(/^v/i,'').split(/[-+ ]/)[0].split('.').map(x=>parseInt(x,10)||0);
  const pb=String(b||'').replace(/^v/i,'').split(/[-+ ]/)[0].split('.').map(x=>parseInt(x,10)||0);
  const n=Math.max(pa.length,pb.length);
  for(let i=0;i<n;i++){ const x=pa[i]||0,y=pb[i]||0; if(x!==y) return x>y?1:-1; }
  return 0;
}
function checkUpdate(){
  if(UI.updating){ toast(t('正在检查更新…','Checking for updates…')); return; }
  UI.updating=true; render();
  const finish=(html)=>{ UI.updating=false; render(); openModal(html); };
  const fail=(msg)=>finish(`<h3>${t('检查更新','Check for updates')}</h3><div class="msub">${esc(msg)}</div><div class="foot"><button class="btn soft" data-act="closeModal">${t('知道了','Got it')}</button></div>`);
  if(navigator.onLine===false) return fail(t('当前没有网络连接，请联网后再试。','You appear to be offline — please try again when connected.'));
  fetch(RELEASES_LATEST,{headers:{'Accept':'application/vnd.github+json'}}).then(r=>{
    if(!r.ok) throw new Error(r.status===403||r.status===429?t('GitHub 请求过于频繁，请稍后再试','GitHub is rate-limiting requests — try again later'):r.status===404?t('还没有已发布的版本','No releases published yet'):t('GitHub 返回 HTTP ','GitHub returned HTTP ')+r.status);
    return r.json();
  }).then(rel=>{
    if(!rel||!rel.tag_name||rel.draft||rel.prerelease) return fail(t('还没有已发布的正式版本。','No published release found yet.'));
    const ver=String(rel.tag_name).replace(/^v/i,'');
    const assets=(rel.assets||[]).map(a=>({name:a.name,url:a.browser_download_url}));
    const apks=assets.filter(a=>/\.apk$/i.test(a.name)), isX86Apk=a=>/x86_64|x86-64|amd64/i.test(a.name), apk=apks.find(a=>!isX86Apk(a))||apks[0], x86Apk=apks.find(a=>isX86Apk(a)&&a!==apk), zip=assets.find(a=>/\.zip$/i.test(a.name));
    if(cmpVer(ver,APP_VERSION)<=0){ if(updateInfo&&cmpVer(updateInfo.version,APP_VERSION)>0){ applyUpdate(); }
      return finish(`<h3>${t('检查更新','Check for updates')}</h3><div class="msub">${t(`已是最新版本 v${APP_VERSION}`,'You are on the latest version v'+APP_VERSION)}</div><div class="kv" style="background:var(--paper);border-radius:14px;padding:10px 12px"><div><b>${t('当前版本','Current version')}</b><small>v${APP_VERSION} · ${t('网页 / PWA 跨端版','Web / PWA')}</small></div><span class="chip on">${esc(rel.tag_name)}</span></div><div class="foot"><button class="btn soft" data-act="closeModal">${t('好的','Done')}</button><a class="btn sm soft" href="${esc(RELEASES_PAGE)}" target="_blank" rel="noopener">${t('查看发布记录','Release notes')}</a></div>`);
    }
    const notes=String(rel.body||'').trim();
    return finish(`<h3>${t('发现新版本','Update available')} ${esc(rel.tag_name)}</h3><div class="msub">${t(`当前 v${APP_VERSION} → 最新 v${ver}`,'Current v'+APP_VERSION+' → latest v'+ver)}</div>
      ${notes?`<div class="update-notes">${esc(notes.slice(0,1200))}</div>`:''}
      <div class="foot" style="justify-content:flex-start">
        ${apk?`<a class="btn sm ${(DEV&&(DEV.android||DEV.ios))?'':'soft'}" href="${esc(apk.url)}" target="_blank" rel="noopener">⬇ ${t('下载 Android APK','Download Android APK')}</a>`:''}
        ${x86Apk?`<a class="btn sm soft" href="${esc(x86Apk.url)}" target="_blank" rel="noopener">⬇ ${t('下载 Android x86_64 模拟器包','Download Android x86_64 APK')}</a>`:''}
        ${(()=>{const exe=assets.find(a=>/\.exe$/i.test(a.name)); return exe?`<a class="btn sm ${(DEV&&(DEV.win||DEV.pcClient))?'':'soft'}" href="${esc(exe.url)}" target="_blank" rel="noopener">⬇ ${t('下载 Windows 桌面版 exe','Download Windows desktop exe')}</a>`:'';})()}
        ${(DEV&&DEV.ios)?`<a class="btn sm" href="install.html" target="_blank" rel="noopener">📲 ${t('iPhone 安装到主屏幕','Install on iPhone')}</a>`:''}
        ${zip?`<a class="btn sm soft" href="${esc(zip.url)}" target="_blank" rel="noopener">⬇ ${t('下载跨端网页版 ZIP','Download web ZIP')}</a>`:''}
        <a class="btn sm soft" href="${esc(rel.html_url||RELEASES_PAGE)}" target="_blank" rel="noopener">${t('打开发布页','Open release')}</a>
        <button class="btn sm soft" data-act="closeModal">${t('稍后再说','Later')}</button>
      </div>
      <div class="info-line">${t('网页版无需安装：关闭页面后重新打开即可加载新版本；若已「安装到主屏幕 / 桌面」，刷新或重开一次即可更新。','Web needs no install: close and reopen the page to load the new version; if installed to home screen/desktop, refresh or reopen once.')}</div>`);
  }).catch(err=>{ fail(t('检查更新失败：','Update check failed: ')+(err&&err.message?err.message:t('请稍后再试','please try again later'))); });
}

/* ============================== 模态框 / 通用 ============================== */
function openModal(html,opts){ const root=$('#modalRoot'); root.innerHTML=`<div class="modal-mask" data-act="maskClose"><div class="modal ${opts&&opts.wide?'wide':''} ${opts&&opts.cls?opts.cls:''}">${html}</div></div>`; $('#mascotRoot').innerHTML=''; document.body.style.overflow='hidden'; }
function closeModal(){ $('#modalRoot').innerHTML=''; document.body.style.overflow=''; try{ stopNews();  if(typeof stopRingTimer==='function') stopRingTimer(); }catch(e){} UI.chat=null; stopFishTimers(); fishState=null; stopRingTimer(); UI.ring=null; renderMascot(); }
function confirmModal(title,desc,okLabel,cb){ UI._confirmCb=cb; openModal(`<h3>${esc(title)}</h3><div class="msub">${esc(desc)}</div><div class="foot"><button class="btn soft" data-act="closeModal">${t('取消','Cancel')}</button><button class="btn coral" data-act="confirmOk">${esc(okLabel)}</button></div>`); }
function askAbandonConfirm(){closeModal(); UI._confirmCb=()=>finishFocus(true); openModal(`<h3>${t('要放弃这次专注吗？','Give up this focus session?')}</h3><div class="msub">${t('已专注的时间不结算工分，本次记为一次中断并按规则扣工分。','Focused time earns no coins; this counts as an interruption and deducts coins.')}</div><div class="foot"><button class="btn soft" data-act="closeModal">${t('继续专注','Keep focusing')}</button><button class="btn coral" data-act="confirmOk">${t('仍然放弃','Give up anyway')}</button></div>`); }

/* ---------- 清空全部数据：扫除动画 ---------- */
function playClearAnim(done){
  const old=$('#clearAnim'); if(old) old.remove();
  const el=document.createElement('div'); el.id='clearAnim'; el.className='clear-mask';
  el.innerHTML=`<div class="clear-box"><div class="clear-ring"></div><div class="clear-emoji">🧹</div><div class="clear-title">${t('正在清空…','Clearing…')}</div><div class="clear-sub">${t('事项、打卡、记账、习惯与设置都会被扫干净','Tasks, check-ins, ledger, habits and settings are being swept away')}</div><div class="clear-dust"><i></i><i></i><i></i><i></i><i></i><i></i><i></i><i></i><i></i><i></i></div></div>`;
  document.body.appendChild(el);
  setTimeout(()=>{ el.classList.add('out'); },1150);
  setTimeout(()=>{ el.remove(); if(done) done(); },1650);
}

/* ============================== 到期提醒 ============================== */
function checkDue(){
  if(gateStage<2)return; const now=new Date(), td=todayIso();
  const due=S.tasks.filter(x=>{
    if(x.done||x.date!==td)return false;
    let at; if(x.time) at=new Date(`${td}T${x.time}:00`); else if(x.isDeadline) at=new Date(`${td}T23:59:00`); else return false;
    const mins=(at-now)/60000; const win=(x.isDeadline||x.type==='exam')?60:30;
    return mins>=-win && mins<=win && !S.seenDue[td+'|'+x.id];
  }).sort((a,b)=>(a.time||'23:59').localeCompare(b.time||'23:59'));
  if(!due.length)return;
  due.forEach(x=>S.seenDue[td+'|'+x.id]=true); save();
  if(window.Notification&&Notification.permission==='granted'){ due.forEach(x=>{try{new Notification(t('快截止了','Deadline approaching'),{body:`${x.title} · ${timeLabel(x)}`,tag:x.id});}catch(e){}}); }
  if($('.modal-mask')||UI.landscape)return;
  const nowMs=now.getTime();
  openModal(`<h3>${t('快截止了','Deadline approaching')}</h3><div class="msub">${t('提前提醒你，别让重要的事卡在最后一分钟','An early heads-up so nothing slips at the last minute')}</div>
    ${due.slice(0,4).map(x=>{ let at; if(x.time) at=new Date(`${td}T${x.time}:00`); else if(x.isDeadline) at=new Date(`${td}T23:59:00`); else at=new Date(`${td}T09:00:00`); const m=Math.round((at-now)/60000); const remain=m<0?t(`已超时 ${-m} 分钟`,`${-m} min overdue`):(m===0?t('现在就截止','Due now'):(m<60?t(`还剩 ${m} 分钟`,`${m} min left`):t(`还剩 ${Math.floor(m/60)} 小时 ${m%60} 分钟`,`${Math.floor(m/60)} h ${m%60} min left`))); return `<div class="kv" style="background:var(--paper);border-radius:14px;padding:9px 11px;margin-bottom:7px;border:0"><div><b style="font-size:12.5px">${esc(x.title)}</b><small>${esc(x.date+' '+timeLabel(x))}</small></div><b style="font-size:10.5px;color:${m<=10?'var(--coral)':'var(--teal)'}">${remain}</b></div>`; }).join('')}
    <div class="foot"><button class="btn soft" data-act="closeModal">${t('知道了','Got it')}</button><button class="btn" data-act="dueGo">${t('去处理','Open Calendar')}</button></div>`);
}
function scheduleReminder(task){
  if(!window.Notification||Notification.permission!=='granted'||!task.time||isProcessItem(task))return;
  const at=new Date(`${task.date}T${task.time}:00`).getTime()-60*1000; const ms=at-Date.now();
  if(ms>0&&ms<6*3600000){ setTimeout(()=>{ if(task.done)return; try{new Notification(t('任务提醒','Task reminder'),{body:`${task.title} · ${timeLabel(task)}`,tag:task.id});}catch(e){}} ,ms); }
}

/* ============================== 事件表 ============================== */
const ACTIONS={
  tab(a){ UI.tab=a; UI.mePage='main'; closeModal(); if(a==='focus'){ if(!UI.duration)UI.duration=25; } if(a==='today'){ /* mascot */ } render(); window.scrollTo({top:0}); },
  openCapture(){ UI.captureResults=null; UI.tab='capture'; render(); window.scrollTo({top:0}); },
  closeCapture(){ UI.tab='today'; render(); },
  setTheme(a){ S.theme=(a==='light'||a==='dark')?a:'system'; save(); applyTheme(); render(); toast(t('外观已切换','Appearance updated')); },
  lang(a){ S.lang=a==='en'?'en':'zh'; save(); closeModal(); UI.weather=null; UI.weatherLoading=false; render(); if(gateStage===2 && UI.tab==='today'){ fetchWeather(); toast(S.lang==='en'?'Language: English':'界面语言：中文'); } },
  openSettings(){ UI.tab='me'; UI.mePage='settings'; render(); window.scrollTo({top:0}); },
  meMain(){ UI.mePage='main'; render(); },
  skipGate(){ S.onboardDone=true; S.gateSkipped=true; save(); UI.draft=null; render(); toast(t('已跳过建档，随时可在「我的 → 设置 → 我的档案」补上','Skipped — fill it in anytime via Me → Settings → Profile')); },
  tourNext(){ const i=tourStep()+1; if(i>=TOUR.length){ tourFinish(); toast(t('导览结束，开始用吧','Tour done — start using it')); return; } tourGoto(i); },
  tourPrev(){ tourGoto(tourStep()-1); },
  introLater(){ const replay = S.introDone; tourFinish(); toast(replay ? t('随时可在「我的 → 设置 → 功能导览」重看','Replay anytime in Me → Settings') : t('导览先跳过 · 随时在「我的 → 设置 → 功能导览」重看','Skipped — replay anytime in Me → Settings’ feature tour')); },
  introGoMcp(){
    S.introDone=true; S.seenTutorial=true; UI.tourStep=0; save(); closeIntro();
    UI.tab='me'; UI.mePage='settings'; render(); window.scrollTo({top:0});
    copyText(syncCfg().url||MCP_URL);
    setTimeout(()=>{
      const card=document.getElementById('mcpCard');
      if(card){ try{ card.scrollIntoView({block:'center',behavior:'smooth'}); }catch(e){} card.classList.add('mcp-hl'); setTimeout(()=>card.classList.remove('mcp-hl'), 4200); }
      toast(t('地址已复制 · 照卡片里 1-2-3 步填进手机 AI 助手即可','URL copied — follow steps 1-2-3 in the card'));
    }, 220);
  },
  introReplay(){ S.introDone=false; delete S.mcpInterested; UI.tourStep=0; save(); closeModal(); UI.tab='today'; UI.mePage='main'; render(); },
  syncNow(){ pullSync(true).then(()=>pushSync(false)); },
  syncPull(){ pullSync(false); },
  syncPush(){ pushSync(false); },
  toggleSyncAuto(){
    S.sync=S.sync||{}; S.sync.auto=!S.sync.auto; save(); render();
    if(S.sync.auto){ pullSync(true).then(()=>pushSync(true)).then(ok=>toast(ok?t('自动同步已开启，并完成了一次同步','Auto sync on — synced once'):t('自动同步已开启，但同步失败，检查网络或地址','Auto sync on, sync failed — check URL / network'))); }
    else toast(t('自动同步已关闭','Auto sync off'));
  },
  toggleSfx(){ S.sfx=S.sfx===false; save(); render(); playSfx('ok'); toast(S.sfx?t('音效已开启','Sounds on'):t('音效已关闭','Sounds off')); },
  focusFromTasks(){ const est=todayFocusEstimate(); UI.duration=est.min; render(); toast(t(`已按今日 ${est.n} 件任务取目标：${est.min} 分钟`,`Task-based goal: ${est.min} min`)); },
  editAiCfg(){ editAiCfg(); },
  pickTaskFiles(){ const f=$('#taskFiles'); if(f) f.click(); },
  removeTaskAtt(a){ const [tid,aid]=String(a||'').split('|'); removeTaskAtt(tid,aid); },
  askAiTask(a){ askAiTask(a); },
  copyAiPrompt(a){ const x=S.tasks.find(t=>t.id===a); if(x){ copyText(taskPromptText(x)); toast(t('提示词已复制','Prompt copied')); } },
  pickCityPreset(a){ pickCityPreset(a); },
  openWork(){ openWork(); },
  workScrub(a){ workScrub(a); },
  workReset(){ UI.work={clean:0}; openWork(); },
  openRing(){ openRing(); },
  ringThrow(){ ringThrow(); },
  openNews(){ openNews(); },
  closeNews(){ closeModal(); render(); },
  newsSwap(a){ const n=UI.news; if(!n) return; const arts=newsArticles(); const next=((n.idx + (parseInt(a,10)||0))%arts.length + arts.length)%arts.length; openNews(arts[next].id); },
  newsWord(a, el){ newsWordTap(a, currentNewsArticle(), el); },
  newsDicClose(){ const b=$('#newsDic'); if(b) b.classList.remove('show'); },
  testSfx(){ if(S.sfx===false){ S.sfx=true; save(); render(); } unlockAudio(); playSfx('ok'); setTimeout(()=>playSfx('coin'), 280); toast(t('试听：签到「叮咚」+ 完成提示音 · 没听到请调大手机媒体音量（并关掉静音/勿扰）','Test tones played — raise media volume if silent (and turn off silent / DND)')); },
  diaryPreview(){ diaryPreview(); },
  diaryPrint(){ diaryPrint(); },
  diaryExportHtml(){ diaryExportHtml(); },
  copyMcpUrl(){ copyText(syncCfg().url||MCP_URL); },
  copyMcpToken(){ const tk=syncCfg().token||''; if(!tk){ toast(t('未设置 Token（服务端为可选鉴权，不填也能连）','No token set — optional on this server')); return; } copyText(tk); },
  editSyncCfg(){
    const c=syncCfg();
    const u=prompt(t('MCP 服务地址（留空恢复默认）','MCP server URL (blank = default)'), c.url||MCP_URL); if(u===null) return;
    const tk=prompt(t('Auth Token（可选，留空 = 不填）','Auth token (optional, blank = none)'), c.token||''); if(tk===null) return;
    S.sync=S.sync||{}; S.sync.url=(u||'').trim()||MCP_URL; S.sync.token=(tk||'').trim(); save(); render(); toast(t('已保存同步地址','Sync settings saved'));
  },
  checkin(){ checkIn(); },
  makeupCheckin(){ const y=iso(addDays(new Date(),-1)); if(S.checkins.includes(y)){toast(t('昨天已经签过了','Yesterday is already checked in'));return;} if(todayMinutes()<10){toast(t('今天先专注满 10 分钟才能补签昨天','Focus 10 minutes today before making up yesterday'));return;} if((S.focus.coins||0)<8){toast(t('工分不够，补签需要 8 工分','Not enough coins — a make-up costs 8'));return;} S.focus.coins-=8; S.checkins.push(y); S.checkins.sort(); save(); render(); toast(t('已补签昨天 · 扣除 8 工分','Yesterday made up · -8 coins')); },
  maskClose(a,arg,el,e){ if(e&&e.target.classList&&e.target.classList.contains('modal-mask')) closeModal(); },
  rank(a){ if(window.ZhaoxiRank) window.ZhaoxiRank.act(a); },
  closeModal(){ closeModal(); },
  confirmOk(){ const cb=UI._confirmCb; UI._confirmCb=null; closeModal(); if(cb)cb(); },
  // capture
  parseCapture(){ doParse(); },
  fillExample(){ fillExample(); },
  clearCapture(){ UI.captureText=''; UI.captureResults=null; render(); },
  dropResult(a){ UI.captureResults.splice(parseInt(a,10),1); render(); },
  commitCapture(){ commitCapture(); },
  // calendar
  calSub(a){ UI.calSub=a; save(); render(); },
  moveMonth(a){ const m=UI.month; UI.month=new Date(m.getFullYear(),m.getMonth()+parseInt(a,10),1); render(); },
  goToday(){ UI.month=new Date(); UI.selDate=todayIso(); render(); },
  selDay(a){ UI.selDate=a; const d=parseIso(a); UI.month=new Date(d.getFullYear(),d.getMonth(),1); render(); },
  smartPlan(){ smartPlan(); },
  openTask(a){ openTask(a); },
  toggleTask(a){ toggleTask(a); },
  toggleCaptureKind(a){ const i=parseInt(a,10), arr=UI.captureResults||[]; if(arr[i]){ const toP=!isProcessItem(arr[i]); arr[i].itemKind=toP?'process':'task'; if(toP)arr[i].isDeadline=false; render(); } },
  saveTask(a){ saveTask(a); },
  deleteTask(a){ deleteTask(a); closeModal(); toast(t('已删除','Deleted')); },
  // ledger
  ledgerDate(a){ syncLedgerInputs(); ledgerState().date=a; render(); },
  quickAmount(a){ syncLedgerInputs(); ledgerState().amount=String(a); render(); },
  ledgerCat(a){ syncLedgerInputs(); ledgerState().cat=a; render(); },
  addLedger(){ syncLedgerInputs(); const L=ledgerState(); const v=parseFloat(L.amount); if(!(v>0))return; S.ledger.push({id:P.newId('lg'),date:L.date,amount:Math.round(v*100)/100,category:L.cat,note:(L.note||'').trim().slice(0,20),createdAt:Date.now()}); L.amount=''; L.note=''; save(); render(); toast(t('已记一笔','Expense added')); },
  delLedger(a){ S.ledger=S.ledger.filter(x=>x.id!==a); save(); render(); },
  toggleMonthLedger(){ syncLedgerInputs(); const L=ledgerState(); L.showMonth=!L.showMonth; render(); },
  // focus
  townAct(){ if(!UI.landscape) return; if(town) town.act(); updateTownHud(); },
  chatTab(a){ if(!UI.chat)return; UI.chat.tab=parseInt(a,10); refreshChat(); },
  chatQuick(a){ if(!UI.chat||!town)return; const tp=town.agents.topics().find(x=>x.id===a); if(!tp)return; chatPush(true,tp.zh,tp.en); chatReply(town.agents.ask(UI.chat.id,a,Date.now())); refreshChat(); },
  chatSend(){ if(!UI.chat||!town)return; const inp=$('#chatInput'); const text=(inp?inp.value:'').trim(); if(!text)return; chatPush(true,text,text); chatReply(town.agents.say(UI.chat.id,text,Date.now())); refreshChat(); },
  closeChat(){ closeChat(); },
  chatAct(a){ if(!UI.chat||!town)return; if(a==='gift'){ UI.chat.giftOpen=!UI.chat.giftOpen; refreshChat(); return; } UI.chat.giftOpen=false; let line; if(a==='walk') line=town.agents.invite(UI.chat.id,Date.now()); else if(a==='teach') line=town.agents.teach(UI.chat.id,Date.now()); else { const p=town.agents.person(UI.chat.id); line=p&&p.romance?town.agents.dateNight(UI.chat.id,Date.now()):town.agents.confess(UI.chat.id,Date.now()); if(p&&p.romance&&/约会|晚霞|date|sunset/i.test(line.zh+line.en)){ S.life.dates=(S.life.dates||0)+1; save(); } if(p) worldNote('affinity',{id:UI.chat.id,value:p.affinity||0}); } chatReply(line); refreshChat(); },
  giveGift(a){ if(!UI.chat||!town)return; const id=UI.chat.id; const line=town.agents.give(id,a,Date.now()); UI.chat.giftOpen=false; chatReply(line); refreshChat(); const p=town.agents.person(id); worldNote('gift',{id}); worldNote('affinity',{id,value:p?p.affinity:0}); },
  toggleTownLife(){ UI.townOpen=!UI.townOpen; render(); },
  setTownSkin(a){ toast(t('小镇配色固定为青草镇，不再更换','The town palette is fixed')); },
  noticeJump(a){ noticeJump(a); },
  placeAct(a){ placeAct(a); },
  placeChat(a){ placeChat(a); },
  claimTownQuest(a){ if(!town||!town.agents)return; const r=town.agents.claimQuest(a,Date.now()); if(r>0){ S.focus.coins=(S.focus.coins||0)+r; save(); toast(t(`委托完成 · 工分 +${r}`,`Order complete · +${r} coins`)); render(); } },
  openFish(){ openFish(); },
  fishCast(){ startFishCast(); },
  fishReel(){ reelFishOnce(); },
  fishAgain(){ startFishCast(); },
  fishEat(){ if(!fishState||!fishState.itemId||!town)return; const id=fishState.itemId; const r=town.agents.eatItem(id,Date.now()); if(r.ok){ S.life.fullness=Math.min(100,(S.life.fullness==null?100:S.life.fullness)+r.full); save(); playSfx('ok'); fishState.consumed=t('吃掉了'+r.item.zh+'，饱腹 +'+r.full,'Ate '+r.item.en+' — fullness +'+r.full); fishState.giftOpen=false; refreshFish(); render(); } },
  fishGiftToggle(){ if(!fishState)return; fishState.giftOpen=!fishState.giftOpen; refreshFish(); },
  fishGiftTo(a){ if(!fishState||!fishState.itemId||!town)return; const id=fishState.itemId; const line=town.agents.give(a,id,Date.now()); const p=town.agents.person(a); fishState.consumed=t('送给了'+p.def.zh+'：'+line.zh,'Gave to '+p.def.en+': '+line.en); fishState.giftOpen=false; if(p) worldNote('gift',{id:a}); playSfx('ok'); refreshFish(); render(); },
  fishSell(){ if(!fishState||!fishState.itemId||!town)return; const r=town.agents.sell(fishState.itemId,Date.now()); if(r.ok){ S.focus.coins=(S.focus.coins||0)+r.coins; save(); fishState.consumed=r.zh; fishState.giftOpen=false; refreshFish(); render(); toast(t('工分 +'+r.coins,'+'+r.coins+' coins')); } },
  fishCook(){ if(!fishState||fishState.itemId!=='fish_carp'||!town)return; const r=town.agents.cook('fish_soup',Date.now()); if(r.ok){ S.life.cooks=(S.life.cooks||0)+1; save(); fishState.line={zh:r.zh,en:r.en}; fishState.itemId=null; refreshFish(); render(); } },
  sellItem(a){ sellItem(a); },
  cookDish(a){ cookDish(a); },
  openCook(){ openCook(); },
  callParents(){ callParents(); },
  fishDone(){ closeFish(); },
  checkUpdate(){ checkUpdate(); },
  openOnlineTown(arg){ openOnlineTownWorld(arg||''); },
  closeOnlineTown(){ closeOnlineTownWorld(false); },
  openLandscape(){ openLandscape(); },
  closeLandscape(){ closeLandscape(); },
  setDuration(a){ UI.duration=parseInt(a,10); render(); },
  customDuration(){ customDuration(); },
  setCustomInput(a){ const i=$('#customDur'); if(i)i.value=a; },
  saveCustomDuration(){ saveCustomDuration(); },
  pickFocusTask(){ pickFocusTask(); },
  chooseFocusTask(a){ chooseFocusTask(parseInt(a,10)); },
  randomFocusTask(){ randomFocusTask(); },
  clearFocusTask(){ clearFocusTask(); },
  setMode(a){ setMode(a==='1'); },
  focusCta(){ focusCta(); },
  beginCountdown(){ beginCountdown(); },
  askAbandon(){ askAbandonConfirm(); },
  confirmAbandon(){ closeModal(); finishFocus(true); },
  pauseFocus(){ pauseFocus(); },
  resumeFocus(){ resumeFocus(); },
  toggleManual(){ UI.manualOpen=!UI.manualOpen; render(); },
  manualTab(a){ UI.manualTab=parseInt(a,10); render(); },
  buyCraft(a){ const c=TD.CRAFTS.find(x=>x.id===a); if(!c)return; if((S.focus.owned||[]).includes(a))return; if((S.focus.coins||0)<c.cost){toast(t('工分不够，再专注一会吧','Not enough coins — focus a little more'));return;} S.focus.coins-=c.cost; S.focus.owned.push(a); save(); if(town&&town.agents)town.agents.observeCraft(c.zh,c.en,Date.now()); if(town)town.say(t(`「${c.zh}」已摆进小镇广场`,`${c.en} is now on display in town`)); render(); toast(t(`已把「${c.zh}」摆进小镇`,`${c.en} displayed in town`)); },
  claimQuest(a){ const q=QUESTS[parseInt(a,10)]; if(!q)return; const td=todayIso(); if(todayMinutes()<q[1]||(S.focus.quests||[]).includes(td+'|'+q[0]))return; S.focus.coins=(S.focus.coins||0)+q[2]; S.focus.quests.push(td+'|'+q[0]); save(); render(); toast(t(`订单奖励 +${q[2]} 工分`,`Order reward +${q[2]} coins`)); },
  toggleRoom(){ UI.roomOpen=!UI.roomOpen; if(!UI.roomOpen){stopRoomTimers();} render(); },
  startHost(){ startHostRoom(); },
  stopHost(){ leaveRoom(); },
  joinRoom(){ joinRoom(); },
  leaveRoom(){ leaveRoom(); },
  // mascot
  mascotNext(){ if(!S.seenTutorial){ coachNext(); } },
  skipTutorial(){ S.seenTutorial=true; save(); UI.tutStep=0; render(); },
  mascotToggle(){ UI.mascotOpen=!UI.mascotOpen; renderMascot(); },
  mascotClose(){ UI.mascotOpen=false; renderMascot(); },
  mascotTip(){ UI.mascotTip=((UI.mascotTip||0)+1)%7; renderMascot(); },
  mascotFeed(){ const td=todayIso(); if(S.pet.lastFeed!==td){ S.pet.lastFeed=td; S.pet.meals=0; worldPet({lastFeed:td,meals:0}); } if((S.pet.meals||0)>=3){ toast(t('小朝今天已经吃了三顿啦，明天再喂吧','Xiaochao has had three meals today — come back tomorrow')); return; } if((S.focus.coins||0)<5){ toast(t('工分不够，喂食需要 5 工分','Not enough coins — feeding costs 5')); return; } S.focus.coins-=5; S.pet.meals=(S.pet.meals||0)+1; worldPet({meals:S.pet.meals,fedTotal:(S.pet.fedTotal||0)+1}); petGain(20); UI.petMood='eat'; render(); toast(t('小朝吃得津津有味 · 成长 +20','Xiaochao munches happily · growth +20')); clearTimeout(UI._petT); UI._petT=setTimeout(()=>{UI.petMood=''; renderMascot();},1500); },
  mascotPet(){ const td=todayIso(); UI.petMood='pet'; if(S.pet.lastPetDate!==td){ S.pet.lastPetDate=td; worldPet({lastPetDate:td}); petGain(8); toast(t('小朝眯起眼睛蹭了蹭你 · 成长 +8','Xiaochao leans in and purrs · growth +8')); } else toast(t('小朝舒服地打了个滚','Xiaochao rolls over happily')); renderMascot(); clearTimeout(UI._petT); UI._petT=setTimeout(()=>{UI.petMood=''; renderMascot();},1300); },
  mascotForm(){ toast(t('小朝的形象在注册时已选定，不能更换','Xiaochao’s form was chosen at sign-up and is locked')); },
  mascotPickForm(a){ toast(t('小朝的形象在注册时已选定，不能更换','Xiaochao’s form was chosen at sign-up and is locked')); },
  mascotRename(){ openModal(`<h3>${t('给小朝改名','Rename Xiaochao')}</h3><div class="msub">${t('最多 8 个字；改名会同步到所有设备。','Up to 8 characters; the name syncs to every device.')}</div><input class="field" id="petNameInput" maxlength="8" value="${esc(S.pet.name||'小朝')}"><div class="foot"><button class="btn soft" data-act="closeModal">${t('取消','Cancel')}</button><button class="btn" data-act="mascotSaveName">${t('保存','Save')}</button></div>`); },
  mascotSaveName(){ const v=($('#petNameInput')?.value||'').trim().slice(0,8); if(!v){ toast(t('名字不能为空','Name cannot be empty')); return; } worldPet({name:v}); S.pet.name=v; save(); closeModal(); renderMascot(); toast(t('小朝现在叫「'+v+'」','Xiaochao is now “'+v+'”')); },
  mascotGo(a){ UI.mascotOpen=false; if(a==='capture'){ UI.tab='capture'; UI.captureResults=null; render(); } else if(a==='focus'){ UI.tab='focus'; render(); } else { UI.tab='calendar'; render(); } window.scrollTo({top:0}); },
  // me / settings
  editName(){ openModal(`<h3>${t('修改昵称','Change name')}</h3><div class="msub">${t('最多 8 个字；显示在签到、房间和小镇里。','Up to 12 characters; shown on check-in, rooms and town.')}</div><input class="field" id="nameInput" maxlength="12" value="${esc(S.name)}"><div class="foot"><button class="btn soft" data-act="closeModal">${t('取消','Cancel')}</button><button class="btn" data-act="saveName">${t('保存','Save')}</button></div>`); },
  saveName(){ const v=($('#nameInput')?.value||'').trim(); if(!v){toast(t('名字不能为空','Name cannot be empty'));return;} S.name=v; save(); if(town&&town.agents)town.agents.setPlayerName(v); closeModal(); render(); toast(t('昵称已更新','Name updated')); },
  openProfileEdit(){ const p=S.profile; UI.draft={stage:p.stage||'',age:String(p.age||''),gender:p.gender||'',major:p.major||''}; openModal(`<h3>${t('我的档案','My profile')}</h3><div class="msub">${t('修改后首页工具会按档案重新排序。','Home tools re-sort by your profile.')}</div><div id="profileEditBox">${profileEditFields()}</div><div class="foot"><button class="btn soft" data-act="closeModal">${t('取消','Cancel')}</button><button class="btn" data-act="saveProfileEdit">${t('保存档案','Save profile')}</button></div>`); },
  pickEditStage(a){ syncEditDraft(); UI.draft.stage=a; refreshProfileEdit(); },
  pickEditGender(a){ syncEditDraft(); UI.draft.gender=a; refreshProfileEdit(); },
  saveProfileEdit(){ syncEditDraft(); const d=UI.draft; if(!d.stage){toast(t('先选一个学历阶段','Pick a stage first'));return;} S.profile={stage:d.stage,age:parseInt(d.age,10)||0,gender:d.gender||'',major:(d.major||'').trim(),interests:(S.profile.interests||[])}; save(); closeModal(); render(); toast(t('档案已保存','Profile saved')); },
  askNotif(){ askNotif(); },
  openHabits(){ UI.habitNew={icon:'📚',color:'#0E9B82'}; openModal(habitsModalHtml(),{wide:true}); },
  habitIcon(a){ UI.habitNew.icon=a; refreshHabits(); },
  habitColor(a){ UI.habitNew.color=a; refreshHabits(); },
  addHabit(){ const name=($('#habitName')?.value||'').trim(); if(!name){toast(t('先写习惯名称','Enter a habit name'));return;} S.habits.push({id:P.newId('h'),name:name.slice(0,10),icon:UI.habitNew.icon||'📚',color:UI.habitNew.color||'#0E9B82',records:[],createdAt:Date.now()}); save(); refreshHabits(); toast(t('已新建习惯','Habit created')); },
  delHabit(a){ S.habits.splice(parseInt(a,10),1); save(); refreshHabits(); },
  habitCell(a){ const [idx,ds]=a.split('|'); const h=S.habits[parseInt(idx,10)]; if(!h)return; if(parseIso(ds)>new Date(new Date().setHours(0,0,0,0))){toast(t('未来的日期还不能打卡','Future dates cannot be checked in'));return;} h.records=h.records.includes(ds)?h.records.filter(x=>x!==ds):h.records.concat(ds); save(); refreshHabits(); },
  openWords(){ UI.wordMode=UI.wordMode||'cards'; openModal(wordsModalHtml(),{wide:true}); loadVocab(()=>refreshWords()); },
  wordMode(a){ UI.wordMode=a; refreshWords(); },
  wordUnit(a){ UI.wordUnit=parseInt(a,10); UI.wordDeck=null; refreshWords(); },
  wordReveal(){ UI.wordDeck.reveal=!UI.wordDeck.reveal; refreshWords(); },
  wordMark(a){ const ok=a==='1'; const deck=unitWords(UI.wordDeck.unit); const w=deck[UI.wordDeck.idx]; const k=w.w.toLowerCase(); if(ok){S.words.known=Array.from(new Set(S.words.known.concat(k))); S.words.wrong=S.words.wrong.filter(x=>x!==k); UI.wordDeck.right++; awardWordCoin();} else {S.words.wrong=Array.from(new Set(S.words.wrong.concat(k))); S.words.known=S.words.known.filter(x=>x!==k);} S.words.history.unshift(`${todayIso()}|Unit ${UI.wordDeck.unit}|cards|${UI.wordDeck.idx+1}/${deck.length}`); S.words.history=S.words.history.slice(0,30); save(); UI.wordDeck.idx++; UI.wordDeck.reveal=false; if(UI.wordDeck.idx>=deck.length){ UI.wordDeck.idx=0; UI.wordDeck.right=0; autoReviewCheckin(); } refreshWords(); },
  wordRestart(){ UI.wordDeck={unit:UI.wordDeck.unit,idx:0,reveal:false,right:0,done:0,last:null}; refreshWords(); },
  dictCheck(){ const deck=unitWords(UI.wordDeck.unit); const w=deck[UI.wordDeck.done]; const inp=$('#dictInput'); const val=(((inp&&inp.value)||UI.wordDeck.input||'')).trim().toLowerCase(); if(!val)return; const ok=val===w.w.toLowerCase(); UI.wordDeck.last={ok,answer:w.w}; if(ok){UI.wordDeck.right++; awardWordCoin(); S.words.known=Array.from(new Set(S.words.known.concat(w.w.toLowerCase())));} else {S.words.wrong=Array.from(new Set(S.words.wrong.concat(w.w.toLowerCase())));} S.words.history.unshift(`${todayIso()}|Unit ${UI.wordDeck.unit}|dict|${UI.wordDeck.right}/${UI.wordDeck.done+1}`); S.words.history=S.words.history.slice(0,30); save(); UI.wordDeck.done++; UI.wordDeck.input=''; if(UI.wordDeck.done>=deck.length){ toast(t(`默写完成 · ${UI.wordDeck.right}/${deck.length}`,'Dictation complete · '+UI.wordDeck.right+'/'+deck.length)); autoReviewCheckin(); } refreshWords(); },
  wordSpeak(){ wordSpeak(); },
  exportData(){ const blob=new Blob([JSON.stringify(S,null,2)],{type:'application/json'}); const a=document.createElement('a'); a.href=URL.createObjectURL(blob); a.download=`zhaoxi-backup-${todayIso()}.json`; document.body.appendChild(a); a.click(); a.remove(); setTimeout(()=>URL.revokeObjectURL(a.href),2000); toast(t('已导出备份 JSON','Backup exported')); },
  importData(){ const inp=document.createElement('input'); inp.type='file'; inp.accept='.json,application/json'; inp.style.display='none'; document.body.appendChild(inp); inp.onchange=()=>{ const f=inp.files&&inp.files[0]; if(!f){inp.remove();return;} const rd=new FileReader(); rd.onload=()=>{ try{ const o=JSON.parse(String(rd.result)); importBackup(o); }catch(e){ toast(t('备份文件无法解析','Could not parse the backup')); } inp.remove(); }; rd.readAsText(f); }; inp.click(); },
  clearData(){ confirmModal(t('清空全部数据？','Clear all data?'),t('事项、打卡、记账、习惯、工分与设置全部回到初始，不可恢复。建议先导出备份。','Tasks, check-ins, ledger, habits, coins and settings reset — irreversible. Export a backup first.'),t('确认清空','Clear everything'),()=>{ const lang=S.lang, dev=S.deviceId; closeModal(); playClearAnim(()=>{ Object.assign(S, DEFAULT(), {lang:lang, deviceId:dev}); save(); UI.tab='today'; UI.mePage='main'; render(); toast(t('已清空全部数据','All data cleared')); }); }); },
  openCourses(){ openCourses(); },
  chooseCity(){ chooseCity(); },
  searchCity(){ searchCity(); },
  pickCity(a){ pickCity(a); },
  weekPrev(){ weekPrev(); },
  weekNext(){ weekNext(); },
  weekToday(){ weekToday(); },
  pickDay(a){ pickDay(a); },
  dayToday(){ UI.daySel=todayIso(); UI.weekOffset=0; render(); },
  smartPlanToday(){ smartPlan(UI.daySel||todayIso()); },
  subCalendar(){ subCalendar(); },
  copyFeed(){ copyText(calendarFeedUrl()); },
  openHealth(){ openHealth(); },
  drinkWater(){ drinkWater(); },
  setWatch(a){ setWatch(a); },
  scanWatch(){ scanWatch(); },
  saveHealth(){ saveHealth(); },
  toggleWater(){ toggleWater(); },
  waterEvery(a){ waterEvery(a); },
  openWhatsNew(){ openWhatsNew(); },
  toggleTools(){ UI.toolsOpen=!UI.toolsOpen; render(); },
  saveCourses(){ saveCourses(); },
  courseExample(){ const ta=$('#courseInput'); if(ta){ ta.value=UI._courseExample||''; } },
  courseClear(){ const ta=$('#courseInput'); if(ta) ta.value=''; },
  coachNext(){ coachNext(); },
  coachSkip(){ coachSkip(); },
  mascotPickOnce(a){ mascotPickOnce(a); },
  exportICS(){ exportICS(); },
  // v2.6 小镇生活
  openBag(){ openBag(); },
  openEat(a){ UI._eatWhere=a||''; openEat(a); },
  openCook(){ openCook(); },
  openMarket(a){ openMarket(a); },
  openCafe(){ openCafe(); },
  openCanteen(){ openCanteen(); },
  eatItem(a){ eatWithFx(a, ()=>{ if($('.modal-mask')){ const wh=UI._eatWhere||''; closeModal(); openEat(wh); } else render(); updateTownHud(); }); },
  buyIng(a){ const [kind,id,price]=String(a).split(':'); if(!spendCoins(parseInt(price,10)||0)) return; ensureAgents().addItem(id,1); save(); openMarket(kind); updateTownHud(); },
  buyCafe(a){ const [id,price]=String(a).split(':'); if(!spendCoins(parseInt(price,10)||0)) return; serveFx(id, ()=>{ ensureAgents().addItem(id,1); save(); openCafe(); updateTownHud(); }); },
  buyMeal2(a){ const [id,price]=String(a).split(':'); if(!spendCoins(parseInt(price,10)||0)) return; serveFx(id, ()=>{ ensureAgents().addItem(id,1); save(); openCanteen(); updateTownHud(); }); },
  sellBagItem(a){ const ag=ensureAgents(); if(!ag) return; const r=ag.sell(a,Date.now()); if(r.ok){ S.focus.coins=(S.focus.coins||0)+r.coins; save(); } toast(t(r.zh,r.en)); openBag(); updateTownHud(); },
  readBook(a){ readShelfBook(parseInt(a,10)||0); },
  doFeedCat(a){ doFeedCat(a); },
  // v2.6 日记
  openDiary(){ openDiary(); },
  diaryBack(){ UI.mePage='main'; render(); },
  diaryMove(a){ diaryMove(parseInt(a,10)||0); },
  diaryToday(){ UI.diaryDate=todayIso(); loadDiaryDraft(); render(); },
  diaryMood(a){ diaryMoodPick(a); },
  diarySave(){ diarySave(); },
  diaryDelete(){ diaryDelete(); },
  diaryOpenDate(a){ diaryOpenDate(a); },
  openTutorial(){ UI.tutStep=0; openModal(`<h3>${t('小朝向导教程','Xiaochao tutorial')}</h3><div class="msub">${t('页面右下角的电子宠物小朝，会在第一次进入今日页时自动走一遍；也可以随时点它看建议。','Xiaochao, your corner pet, walks you through this on first entering Today; tap it anytime for tips.')}</div>${TUT.map((s,i)=>`<div class="kv" style="align-items:flex-start"><span class="chip on" style="background:var(--lime);color:var(--ink);padding:3px 8px">${i+1}</span><span style="flex:1;font-size:12px;line-height:1.65">${esc(t(s[0],s[1]))}</span></div>`).join('')}<div class="foot"><button class="btn soft" data-act="replayTutorial">${t('重新看一次引导','Replay the guide')}</button><button class="btn" data-act="closeModal">${t('知道了','Got it')}</button></div>`); },
  replayTutorial(){ S.seenTutorial=false; S.onboardDone=true; UI.coachStep=0; save(); UI.tab='today'; closeModal(); render(); },
  installPwa(){ initDeviceIfNeeded(); if(DEV&&DEV.ios){ iosInstallModal(); return; } if(window._installPrompt){ window._installPrompt.prompt(); window._installPrompt.userChoice.finally(()=>{window._installPrompt=null;}); return; } if(DEV&&DEV.android){ toast(t('Android：浏览器菜单 →「安装应用 / 添加到主屏幕」；或直接下载 APK','Android: browser menu → Install app / Add to Home screen; or download the APK')); return; } toast(t('Chrome / Edge：点地址栏右侧的安装图标，或菜单 →「安装朝夕」','Chrome / Edge: click the install icon in the address bar, or menu → Install Zhaoxi')); },
  dismissIosInstall(){ S.hideIosInstall=true; save(); closeModal(); render(); },
  applyUpdate(){ applyUpdate(); },
  dismissUpdate(){ const el=document.getElementById('updateBar'); if(el) el.remove(); },
  finishOnboarding(){ finishOnboarding(); },
  pickInterest(a){ pickInterest(a); },
  skipInterests(){ skipInterests(); },
  pickPetForm(a){ pickPetForm(a); },
  pickStage(a){ syncDraft(); UI.draft.stage=a; render(); },
  pickGender(a){ syncDraft(); UI.draft.gender=a; render(); },
  saveProfileGate(){ saveProfileGate(); },
  dueGo(){ closeModal(); UI.tab='calendar'; UI.calSub='calendar'; UI.selDate=todayIso(); UI.month=new Date(); render(); window.scrollTo({top:0}); }
};
function profileEditFields(){
  const d=UI.draft;
  return `<label class="label" style="margin-top:0">${t('现在读到哪一步','Which stage are you at?')}</label><div class="chips">${STAGES.map(s=>`<button class="chip ${d.stage===s[0]?'on':''}" data-act="pickEditStage" data-arg="${s[0]}">${t(s[0],s[1])}</button>`).join('')}</div>
  <label class="label">${t('年龄','Age')}</label><input class="field" id="editAge" inputmode="numeric" value="${esc(d.age)}">
  <label class="label">${t('性别','Gender')}</label><div class="chips">${[['男','Male'],['女','Female'],['不便透露','Prefer not to say']].map(g=>`<button class="chip ${d.gender===g[0]?'on':''}" data-act="pickEditGender" data-arg="${g[0]}">${t(g[0],g[1])}</button>`).join('')}</div>
  <label class="label">${t('专业 / 方向','Major / field')}</label><input class="field" id="editMajor" maxlength="16" value="${esc(d.major)}">`;
}
function syncEditDraft(){ if(!UI.draft)return; const a=$('#editAge'),m=$('#editMajor'); if(a)UI.draft.age=a.value.replace(/[^0-9]/g,'').slice(0,3); if(m)UI.draft.major=m.value.slice(0,16); }
function refreshProfileEdit(){ const b=$('#profileEditBox'); if(b) b.innerHTML=profileEditFields(); }

/* ============================== v2.7.0 · MCP 双向增量同步（自动拉取 / 只推送本次改动） ============================== */
let _syncTimer=null, _syncing=false, _syncSig='';
function syncCfg(){
  S.sync=S.sync||{};
  if(S.sync.auto===undefined) S.sync.auto=false;
  return {url:String(S.sync.url||MCP_URL||'').trim(), token:String(S.sync.token||'').trim(), auto:!!S.sync.auto};
}
function syncBase(raw){
  try{
    const u=new URL(raw);
    let path=u.pathname.replace(/\/+$/,'');
    if(/\/mcp$/i.test(path)) path=path.replace(/\/mcp$/i,'/api/state');
    else if(!/\/api\/state$/i.test(path)) path=path+'/api/state';
    return u.origin+path+(u.search||'');
  }catch(e){ return ''; }
}
function syncStatusText(){
  const c=syncCfg();
  if(!c.url) return t('未设置地址','No URL');
  const pend=dirtyIds.size+dirtyDel.size;
  const last=(c.auto?t('自动同步已开启','Auto sync on'):t('自动同步已关闭','Auto sync off'))+(pend?t(` · 待同步 ${pend} 项改动`,` · ${pend} pending`):t(' · 已是最新',' · up to date'));
  const at=S.sync&&S.sync.lastAt?t(' · 上次同步 '+(new Date(S.sync.lastAt).toLocaleTimeString()).slice(0,5),' · last '+ (new Date(S.sync.lastAt).toLocaleTimeString()).slice(0,5)):'';
  return last+at;
}
function syncSig(){ try{ return JSON.stringify([(S.tasks||[]).map(x=>[x.id,x.title,x.date,x.time,x.done,x.note,x.type,x.updatedAt]),Object.keys(S.deleted||{})]); }catch(e){ return ''; } }
function schedulePushSync(){
  if(_syncing) return;
  let c; try{ c=syncCfg(); }catch(e){ return; }
  if(!c.url) return;
  if(!dirtyIds.size&&!dirtyDel.size) return;
  clearTimeout(_syncTimer);
  _syncTimer=setTimeout(()=>{ pushSync(true).catch(()=>{}); }, 900);
}
async function syncFetch(method, body){
  const c=syncCfg(); const base=syncBase(c.url);
  if(!base) throw new Error(t('同步地址无效','Invalid sync URL'));
  const headers={'Accept':'application/json'};
  if(c.token) headers['X-Auth-Token']=c.token;
  if(body) headers['Content-Type']='application/json';
  const r=await fetch(base,{method,headers,body:body?JSON.stringify(body):undefined});
  if(!r.ok) throw new Error('HTTP '+r.status);
  return r.json();
}
function calendarFeedUrl(){
  try{
    const u=new URL(syncCfg().url||MCP_URL);
    let path=u.pathname.replace(/\/+$/,'');
    if(/\/mcp$/i.test(path)) path=path.replace(/\/mcp$/i,'/api/calendar.ics');
    else if(/\/api\/state$/i.test(path)) path=path.replace(/\/api\/state$/i,'/api/calendar.ics');
    else if(!/\.ics$/i.test(path)) path=path+'/api/calendar.ics';
    return u.origin+path+(u.search||'');
  }catch(e){ return ''; }
}
function subCalendar(){
  const u=calendarFeedUrl();
  if(!u){ toast(t('同步地址无效','Invalid URL')); return; }
  toast(t('正在打开日历订阅… iPhone 会弹「订阅日历」；安卓 / 电脑请用「复制地址」到日历应用里通过网址添加','Opening calendar subscription… on iPhone tap Subscribe; on Android / desktop copy the URL and add the calendar by URL'));
  try{ location.href=u.replace(/^https?:\/\//i,'webcal://'); }catch(e){}
}
function mergeRemote(remote){
  const del=(remote&&remote.deleted)||{};
  S.deleted=Object.assign({},S.deleted||{});
  // 1) 服务器上的删除（墓碑）→ 删掉本机对应事项（仅当本机没有更新的本地改动）
  S.tasks=(S.tasks||[]).filter(t=>{ const d=del[t.id]; if(d && Number(d) > Number(t.updatedAt||0) && !dirtyIds.has(t.id)) return false; return true; });
  // 2) 合并事项：同 id 取 updatedAt 更新的一方；本机没有的直接加
  const map=new Map(S.tasks.map(t=>[t.id,t]));
  (remote&&remote.tasks||[]).forEach(rt=>{
    if(!rt||!rt.id) return;
    const d=del[rt.id]; if(d && Number(d) > Number(rt.updatedAt||0)) return;
    const cur=map.get(rt.id);
    if(!cur){ map.set(rt.id, rt); return; }
    if(Number(rt.updatedAt||0) > Number(cur.updatedAt||0)) map.set(rt.id, Object.assign({},cur,rt));
  });
  Object.keys(del).forEach(id=>{ if(!S.deleted[id]) S.deleted[id]=Number(del[id])||Date.now(); });
  S.tasks=Array.from(map.values());
}
async function pullSync(silent){
  const c=syncCfg();
  if(!c.url){ if(!silent) toast(t('先在设置里填写同步地址','Set the sync URL first')); return false; }
  if(_syncing) return false;
  try{
    _syncing=true;
    const remote=await syncFetch('GET');
    mergeRemote(remote);
    S.sync.lastAt=Date.now();
    _syncing=false; save(); render();
    if(!silent) toast(t('已自动拉取最新日程','Pulled latest schedule'));
    return true;
  }catch(e){ _syncing=false; if(!silent) toast(t('拉取失败：','Pull failed: ')+e.message); return false; }
}
async function pushSync(silent){
  const c=syncCfg();
  if(!c.url){ if(!silent) toast(t('先在设置里填写同步地址','Set the sync URL first')); return false; }
  if(_syncing) return false;
  const changed=(S.tasks||[]).filter(t=>dirtyIds.has(t.id));
  const del={}; dirtyDel.forEach(id=>{ del[id]=(S.deleted&&S.deleted[id])||Date.now(); });
  if(!changed.length && !Object.keys(del).length){
    if(!silent) toast(t('没有新的改动需要推送（只同步本次的新对话 / 新修改）','Nothing new to push — only this session’s changes are synced'));
    return true;
  }
  try{
    _syncing=true;
    const remote=await syncFetch('PUT',{tasks:changed, deleted:del});
    dirtyIds.clear(); dirtyDel.clear();
    mergeRemote(remote);
    S.sync.lastAt=Date.now();
    _syncing=false; save(); render();
    if(!silent) toast(t(`已推送本次 ${changed.length} 项改动和 ${Object.keys(del).length} 项删除`,'Pushed '+changed.length+' change(s), '+Object.keys(del).length+' deletion(s)'));
    return true;
  }catch(e){ _syncing=false; if(!silent) toast(t('同步失败：','Sync failed: ')+e.message); return false; }
}
async function autoSyncNow(){
  const c=syncCfg(); if(!c.auto||!c.url||_syncing||document.hidden) return;
  try{ await pullSync(true); }catch(e){}
  if(dirtyIds.size||dirtyDel.size) schedulePushSync();
}
function copyText(txt){
  txt=String(txt||'');
  const done=()=>toast(t('已复制','Copied'));
  function fallback(){
    try{ const ta=document.createElement('textarea'); ta.value=txt; ta.style.position='fixed'; ta.style.opacity='0'; document.body.appendChild(ta); ta.select(); document.execCommand('copy'); ta.remove(); done(); }
    catch(e){ toast(t('复制失败，请手动长按选择','Copy failed — select manually')); }
  }
  if(navigator.clipboard&&navigator.clipboard.writeText){ navigator.clipboard.writeText(txt).then(done).catch(fallback); }
  else fallback();
}

/* ============================== 总渲染 ============================== */
function render(){
  const stage=!S.onboardDone?0:((!S.profile.stage&&!S.gateSkipped)?1:2); gateStage=stage;
  renderSide();
  if(stage<2){ $('#bottom').innerHTML=''; $('#mascotRoot').innerHTML=''; closeIntro(); renderGate(); return; }
  let html='';
  switch(UI.tab){
    case 'capture': html=renderCapture(); break;
    case 'calendar': html=renderCalendar(); break;
    case 'focus': html=renderFocus(); break;
    case 'me': html=renderMe(); break;
    default: html=renderToday();
  }
  const view=$('#view'); const sameTab=view.dataset.tab===UI.tab;
  view.innerHTML=`<div class="${sameTab?'view-enter':'fade-in view-enter'}">${html}</div>`;
  view.dataset.tab=UI.tab;
  renderBottom(); renderMascot();
  try{ renderTour(); }catch(e){}
  try{ renderCoach(); }catch(e){}
  try{ syncRoomPeers(); }catch(e){}
  if(UI.tab==='today'){ loadWeatherIfNeeded(); bindWeekSwipe(); }
  if(UI.tab==='focus'){ mountTown(); }
  else if(town&&town.raf&&!UI.landscape){ /* 离开专注页时保留小游戏挂在已移除 canvas 上，重进会重新 attach */ town.detach(); if(townHudTimer){clearInterval(townHudTimer);townHudTimer=null;} }
}
function afterModalOpen(){}

/* ============================== 事件监听 / 启动 ============================== */
document.addEventListener('click',e=>{
  const el=e.target.closest('[data-act]');
  if(!el)return;
  const act=el.dataset.act,arg=el.dataset.arg;
  if(ACTIONS[act]){ e.preventDefault(); try{ ACTIONS[act](arg,el,e); }catch(err){ console.error(err); toast('Error: '+err.message); } }
});
document.addEventListener('input',e=>{
  const id=e.target.id;
  if(id==='captureInput') UI.captureText=e.target.value;
  if(id==='diaryText'){ UI.diaryText=e.target.value; const c=document.querySelector('#diaryText'); const cnt=document.querySelector('.diary-foot small'); if(cnt) cnt.textContent=`${(e.target.value||'').trim().length} ${t('字','chars')}`; }
  if(id==='ledgerAmount'){ const L=ledgerState(); L.amount=e.target.value.replace(/[^0-9.]/g,'').slice(0,8); const btn=$('#ledgerAddBtn'); if(btn){ const v=parseFloat(L.amount); const ok=v>0; btn.disabled=!ok; btn.className='btn block '+(ok?'':'soft'); btn.style.marginTop='10px'; btn.textContent=ok?t(`记一笔 · ${t(catMeta(L.cat)[0],catMeta(L.cat)[1])} ¥${v.toFixed(2)}`,`Add · ${t(catMeta(L.cat)[0],catMeta(L.cat)[1])} ¥${v.toFixed(2)}`):t('先点选或输入金额','Pick or enter an amount'); } }
  if(id==='ledgerNote') ledgerState().note=e.target.value.slice(0,20);
  if(id==='customDur'){ }
  if(id==='dictInput'&&UI.wordDeck){
    const deck=unitWords(UI.wordDeck.unit); const w=deck&&deck[UI.wordDeck.done]; const max=w?w.w.length:40;
    let v=String(e.target.value||'').slice(0,max); if(e.target.value!==v) e.target.value=v;
    UI.wordDeck.input=v;
    const boxes=document.querySelectorAll('#dictBoxes .dict-box');
    boxes.forEach((b,i)=>{ const c=v[i]||''; b.textContent=c; b.classList.toggle('on',!!c); });
  }
});
document.addEventListener('keydown',e=>{
  if(e.key==='Enter'&&e.target&&e.target.id==='chatInput'){ e.preventDefault(); ACTIONS.chatSend(); return; }
  if(e.key==='Enter'&&e.target&&e.target.id==='dictInput'){ e.preventDefault(); ACTIONS.dictCheck(); return; }
  if(e.key==='Escape'){ if(onlineTownOverlay){closeOnlineTownWorld(false);return;} if(UI.landscape){closeLandscape();return;} if($('.modal-mask')){closeModal();return;} return; }
  const tag=(e.target.tagName||'').toLowerCase(); if(tag==='input'||tag==='textarea'||tag==='select')return;
  if(gateStage===2&&UI.tab==='focus'&&town&&!$('.modal-mask')){
    const codes=['ArrowLeft','ArrowRight','ArrowUp','ArrowDown','KeyA','KeyD','KeyW','KeyS'];
    if(codes.includes(e.code)){ town.keys[e.code]=true; e.preventDefault(); }
    if((e.code==='KeyE'||e.code==='Space')&&!e.repeat){ e.preventDefault(); if(UI.landscape){ town.act(); updateTownHud(); } else toast(t('互动请点「横屏游玩 · 互动」','Use Landscape · Interact to interact')); }
  }
});
document.addEventListener('keyup',e=>{ if(town&&town.keys&&town.keys[e.code]){ town.keys[e.code]=false; } });
window.addEventListener('blur',()=>{ if(town&&town.keys) town.keys={}; });
document.addEventListener('visibilitychange',()=>{
  if(document.hidden && S.active && S.active.enforced){ S.focus.leftTab=(S.focus.leftTab||0)+1; save(); document.title='⏳ '+t('强制专注中','Enforced focus'); }
  if(!document.hidden){ document.title='朝夕 Zhaoxi · 学习与专注'; if(S.active&&S.active.enforced){ toast(t('你离开过页面，已记录一次中断；计时没有停，回到刨床前继续吧','You left the page — interruption logged; the timer kept running. Back to it!')); } try{ autoSyncNow(); }catch(e){} }
});
window.addEventListener('beforeunload',()=>{ save(); });
window.addEventListener('beforeinstallprompt',e=>{ e.preventDefault(); window._installPrompt=e; });

function askNotif(){
  if(!('Notification' in window)){toast(t('此浏览器不支持系统通知，页面内弹窗仍可用','This browser has no system notifications; in-page popups still work'));return;}
  Notification.requestPermission().then(p=>{ toast(p==='granted'?t('通知已开启','Notifications enabled'):t('没有获得通知权限，页面内弹窗仍可用','Permission not granted — in-page popups still work')); render(); });
}
function importBackup(o){
  if(!o||typeof o!=='object'){toast(t('备份文件格式不对','Invalid backup file'));return;}
  const tm=new Map(S.tasks.map(x=>[x.id,x])); let added=0,updated=0;
  (o.tasks||[]).forEach(x=>{ if(!x||!x.id)return; if(tm.has(x.id))updated++; else added++; tm.set(x.id,x); });
  S.tasks=[...tm.values()];
  const hm=new Map(S.habits.map(x=>[x.id,x])); (o.habits||[]).forEach(x=>{if(x&&x.id)hm.set(x.id,x);}); S.habits=[...hm.values()];
  S.checkins=Array.from(new Set(S.checkins.concat(o.checkins||[])));
  const lm=new Map(S.ledger.map(x=>[x.id,x])); (o.ledger||[]).forEach(x=>{if(x&&x.id)lm.set(x.id,x);}); S.ledger=[...lm.values()];
  if(o.profile&&o.profile.stage) S.profile=o.profile;
  if(o.name) S.name=o.name;
  if(o.focus){ S.focus.coins=Math.max(S.focus.coins||0,o.focus.coins||0); S.focus.owned=Array.from(new Set((S.focus.owned||[]).concat(o.focus.owned||[]))); S.focus.minutes=Math.max(S.focus.minutes||0,o.focus.minutes||0); S.focus.exp=Math.max(S.focus.exp||0,o.focus.exp||0); S.focus.quests=Array.from(new Set((S.focus.quests||[]).concat(o.focus.quests||[]))); Object.keys(o.focus.dayMinutes||{}).forEach(k=>{S.focus.dayMinutes[k]=Math.max(S.focus.dayMinutes[k]||0,o.focus.dayMinutes[k]||0);}); }
  if(o.words){ S.words.known=Array.from(new Set(S.words.known.concat(o.words.known||[]))); S.words.wrong=Array.from(new Set(S.words.wrong.concat(o.words.wrong||[]))); }
  save(); closeModal(); render(); toast(t(`已导入：新增 ${added} 项，覆盖 ${updated} 项`,`Imported: ${added} new, ${updated} updated`));
}
function init(){
  load(); applyTheme(); initDevice();
  if(window.ZhaoxiRank) window.ZhaoxiRank.init(window.App);
  applyWorldToState();
  if(worldTimer){clearInterval(worldTimer);worldTimer=null;}
  worldTimer=setInterval(()=>{ if(UI.roomMode) pullWorld(); },3000);
  if(!S.onboardDone) gateStage=0; else gateStage=(S.profile.stage||S.gateSkipped)?2:1;
  // 恢复未结束的专注：仍有效则继续 ticker，过期则结算
  if(S.active){ if(remainSec()<=0){ finishFocus(false); } else { startFocusTicker(); } }
  render();
  try{ const qp=new URLSearchParams(location.search); if(qp.get('onlineTown')) setTimeout(()=>openOnlineTownWorld(qp.get('onlineTown')==='lan'?'lan_page':(qp.get('onlineTown')==='cloud'?'cloud':'')),350); }catch(e){}
  setInterval(checkDue,20000); setTimeout(checkDue,1800);
  setInterval(autoFinishProcesses,15000); setTimeout(autoFinishProcesses,2200);
  if('serviceWorker' in navigator){ try{ navigator.serviceWorker.register('sw.js',{updateViaCache:'none'}).then(r=>{ r.update&&r.update().catch(()=>{}); setInterval(()=>r.update&&r.update().catch(()=>{}),30*60*1000); }).catch(()=>{}); }catch(e){} }
  // v2.1.1：打开即检查新版（网页/PWA 走 version.json；PC 客户端另查 GitHub Release 的 exe）
  setInterval(waterTick, 60000);
  // v2.7：打开即自动拉取一次，之后每 45 秒检查；切回页面 / 恢复联网也自动同步
  setTimeout(()=>{ autoSyncNow(); }, 1600);
  setInterval(()=>{ autoSyncNow(); }, 45000);
  window.addEventListener('online', ()=>{ autoSyncNow(); });
  try{
    let ext=''; const qs=new URLSearchParams(location.search||''); ext=qs.get('capture')||qs.get('text')||'';
    if(!ext&&location.hash&&/^#capture=/.test(location.hash)) ext=decodeURIComponent(location.hash.slice(9));
    if(ext&&S.onboardDone){
      setTimeout(()=>{ UI.tab='capture'; UI.captureText=ext; UI.captureResults=null; render(); toast(t('已收到外部文本，点「开始拆解」确认','External text received — tap Break it down')); }, 600);
    }
  }catch(e){}
  setTimeout(()=>pollVersion(true),1500); setInterval(()=>pollVersion(true), 30*60*1000);
  document.addEventListener('visibilitychange',()=>{ if(!document.hidden){ pollVersion(true); try{ const pr=navigator.serviceWorker&&navigator.serviceWorker.getRegistration&&navigator.serviceWorker.getRegistration(); if(pr&&pr.then) pr.then(x=>x&&x.update&&x.update().catch(()=>{})).catch(()=>{}); }catch(e){} } });
}
window.App={ACTIONS,render,save,get S(){return S;},get UI(){return UI;},get town(){return town;},closeModal,syncTownWeather,petStage,playClearAnim,renderCoach,COACH,coachStep,get world(){return WORLD;},worldStore,applyRemoteWorld,pullWorld,pushWorld,worldNote};
if(document.readyState==='loading') document.addEventListener('DOMContentLoaded',init); else init();
})();
