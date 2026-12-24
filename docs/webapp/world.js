/* 朝夕 · 跨端世界状态（小镇皮肤 / 小朝 / 互动记录）
   目标：同一账号（同一 deviceId）在网页、PWA、PC、Android 上看到同一座小镇与同一只小朝。
   规则（JS 与 Kotlin 实现完全一致，可幂等合并，任意顺序合并结果相同）：
   - 三段独立版本：town（小镇皮肤/场景）/ pet（小朝）/ record（互动记录）；
   - town：整段后写覆盖（rev 大者胜，其次 ts，最后按 by 字典序，保证两端收敛）；
   - pet：数值取 max（exp / meals / fedTotal，喂养不会被另一端回退），文本字段取后写者；
   - record：affinity / gifts / flowers / fish 逐键取 max，互动流水按键合并、按时间倒序保留 40 条。
   纯本地存储；只有加入「一起专注」房间时才把快照 POST 给房主合并。 */
(function(root){
'use strict';
const KEY='zhaoxi_world_v1';
const V=1;
const SECTIONS=['town','pet','record'];
const PET_STAGE_MIN=[0,60,180,420,900];
const TOWN_SKINS=[
  ['meadow','青草镇','Meadow'],
  ['sakura','樱色镇','Sakura'],
  ['dusk','暮色镇','Dusk'],
  ['snow','雪国镇','Snow']
];
const PET_FORMS=[
  ['bun','团子','Bun'],
  ['cat','小猫','Cat'],
  ['chick','小鸡','Chick'],
  ['puppy','小狗','Puppy'],
  ['fox','小狐','Fox']
];
function stageOf(exp){
  const e=Math.max(0,parseInt(exp,10)||0); let k=0;
  for(let i=0;i<PET_STAGE_MIN.length;i++) if(e>=PET_STAGE_MIN[i]) k=i;
  return k;
}
function blank(){
  return {
    v:V,
    rev:{town:0,pet:0,record:0},
    ts:{town:0,pet:0,record:0},
    by:{town:'',pet:'',record:''},
    town:{skin:'meadow',scene:'town',visits:0},
    pet:{form:'bun',name:'小朝',exp:0,meals:0,fedTotal:0,lastFeed:'',lastPetDate:'',stage:0},
    record:{affinity:{},gifts:{},flowers:{},fish:{},visits:0,interactions:[]}
  };
}
const intOf=v=>{const n=parseInt(v,10);return Number.isFinite(n)?n:0;};
function score(w,sec){
  const r=intOf(w&&w.rev&&w.rev[sec]), t=intOf(w&&w.ts&&w.ts[sec]);
  return r*1e15+t;
}
function newerSide(a,b,sec){
  const sa=score(a,sec), sb=score(b,sec);
  if(sa!==sb) return sa>sb?a:b;
  const ba=String((a&&a.by&&a.by[sec])||''), bb=String((b&&b.by&&b.by[sec])||'');
  if(ba!==bb) return ba>bb?a:b;
  return a;
}
function maxMap(a,b){
  const out={};
  const keys=Object.keys(a||{}).concat(Object.keys(b||{}));
  for(const k of keys){ const v=Math.max(intOf((a||{})[k]),intOf((b||{})[k])); if(v>0) out[k]=v; }
  return out;
}
function mergeInteractions(a,b){
  const seen=new Set(); const out=[];
  for(const it of [].concat(a||[],b||[])){
    if(!it||!it.k) continue;
    const id=it.k+'|'+(it.p||'')+'|'+intOf(it.at);
    if(seen.has(id)) continue;
    seen.add(id);
    out.push({k:String(it.k),p:String(it.p||''),at:intOf(it.at),by:String(it.by||'')});
  }
  out.sort((x,y)=>y.at-x.at);
  return out.slice(0,40);
}
function normalize(w){
  const out=blank();
  if(!w||typeof w!=='object') return out;
  out.rev={town:intOf(w.rev&&w.rev.town),pet:intOf(w.rev&&w.rev.pet),record:intOf(w.rev&&w.rev.record)};
  out.ts={town:intOf(w.ts&&w.ts.town),pet:intOf(w.ts&&w.ts.pet),record:intOf(w.ts&&w.ts.record)};
  out.by={town:String((w.by&&w.by.town)||''),pet:String((w.by&&w.by.pet)||''),record:String((w.by&&w.by.record)||'')};
  const t=w.town||{};
  out.town={skin:String(t.skin||'meadow'),scene:String(t.scene||'town'),visits:intOf(t.visits)};
  const p=w.pet||{};
  out.pet={form:String(p.form||'bun'),name:String(p.name||'小朝').slice(0,12),exp:Math.max(0,intOf(p.exp)),
    meals:Math.max(0,intOf(p.meals)),fedTotal:Math.max(0,intOf(p.fedTotal)),
    lastFeed:String(p.lastFeed||''),lastPetDate:String(p.lastPetDate||''),stage:0};
  out.pet.stage=stageOf(out.pet.exp);
  const r=w.record||{};
  out.record={
    affinity:maxMap(r.affinity,{}),
    gifts:maxMap(r.gifts,{}),
    flowers:maxMap(r.flowers,{}),
    fish:maxMap(r.fish,{}),
    visits:Math.max(0,intOf(r.visits)),
    interactions:mergeInteractions(r.interactions,[])
  };
  return out;
}
function merge(a,b){
  const A=normalize(a), B=normalize(b);
  const out=normalize(A);
  const tw=newerSide(A,B,'town');
  out.town={skin:tw.town.skin,scene:tw.town.scene,visits:Math.max(A.town.visits,B.town.visits)};
  out.rev.town=Math.max(A.rev.town,B.rev.town); out.ts.town=Math.max(A.ts.town,B.ts.town);
  out.by.town=tw.by.town;
  const pw=newerSide(A,B,'pet');
  out.pet={
    form:pw.pet.form, name:pw.pet.name,
    exp:Math.max(A.pet.exp,B.pet.exp),
    meals:Math.max(A.pet.meals,B.pet.meals),
    fedTotal:Math.max(A.pet.fedTotal,B.pet.fedTotal),
    lastFeed:pw.pet.lastFeed, lastPetDate:pw.pet.lastPetDate, stage:0
  };
  out.pet.stage=stageOf(out.pet.exp);
  out.rev.pet=Math.max(A.rev.pet,B.rev.pet); out.ts.pet=Math.max(A.ts.pet,B.ts.pet);
  out.by.pet=pw.by.pet;
  out.record={
    affinity:maxMap(A.record.affinity,B.record.affinity),
    gifts:maxMap(A.record.gifts,B.record.gifts),
    flowers:maxMap(A.record.flowers,B.record.flowers),
    fish:maxMap(A.record.fish,B.record.fish),
    visits:Math.max(A.record.visits,B.record.visits),
    interactions:mergeInteractions(A.record.interactions,B.record.interactions)
  };
  out.rev.record=Math.max(A.rev.record,B.rev.record); out.ts.record=Math.max(A.ts.record,B.ts.record);
  out.by.record=newerSide(A,B,'record').by.record;
  return out;
}
function changedSections(before,after){
  return {
    town:JSON.stringify(before.town)!==JSON.stringify(after.town)||before.rev.town!==after.rev.town,
    pet:JSON.stringify(before.pet)!==JSON.stringify(after.pet)||before.rev.pet!==after.rev.pet,
    record:JSON.stringify(before.record)!==JSON.stringify(after.record)||before.rev.record!==after.rev.record
  };
}

class Store{
  constructor(opts){
    opts=opts||{};
    this.key=opts.key||KEY;
    this.deviceId=opts.deviceId||'';
    this.storage=opts.storage||null;
    this.w=blank();
    this.load();
  }
  load(){
    try{ const raw=this.storage?this.storage.getItem(this.key):null; if(raw){ this.w=merge(JSON.parse(raw),blank()); } }catch(e){ this.w=blank(); }
    return this.w;
  }
  save(){ try{ if(this.storage) this.storage.setItem(this.key,JSON.stringify(this.w)); }catch(e){} }
  snapshot(){ return this.w; }
  bump(sec){
    this.w.rev[sec]=intOf(this.w.rev[sec])+1;
    this.w.ts[sec]=Date.now();
    this.w.by[sec]=this.deviceId||'local';
  }
  setTown(patch){
    this.w.town=Object.assign({},this.w.town,patch||{});
    this.w.town.visits=Math.max(0,intOf(this.w.town.visits));
    this.bump('town'); this.save(); return this.w.town;
  }
  setPet(patch){
    this.w.pet=Object.assign({},this.w.pet,patch||{});
    this.w.pet.exp=Math.max(0,intOf(this.w.pet.exp));
    this.w.pet.stage=stageOf(this.w.pet.exp);
    this.bump('pet'); this.save(); return this.w.pet;
  }
  addExp(n){
    const add=intOf(n); if(add<=0) return this.w.pet;
    return this.setPet({exp:Math.max(0,intOf(this.w.pet.exp))+add});
  }
  note(kind,payload){
    const rec=this.w.record; const p=payload||{};
    if(kind==='affinity'&&p.id) rec.affinity[p.id]=Math.max(intOf(rec.affinity[p.id]),intOf(p.value));
    else if(kind==='gift'&&p.id) rec.gifts[p.id]=intOf(rec.gifts[p.id])+1;
    else if(kind==='flower') rec.flowers.today=intOf(rec.flowers.today)+1;
    else if(kind==='fish'&&p.id) rec.fish[p.id]=intOf(rec.fish[p.id])+1;
    else if(kind==='visit') rec.visits=intOf(rec.visits)+1;
    rec.interactions=mergeInteractions(rec.interactions,[{k:kind,p:p.id||'',at:Date.now(),by:this.deviceId||'local'}]);
    this.bump('record'); this.save(); return rec;
  }
  /** 应用远端快照；返回哪几段真的变了，便于界面局部刷新。 */
  applyRemote(remote){
    const before=normalize(this.w);
    const merged=merge(this.w,remote);
    const changed=changedSections(before,merged);
    if(changed.town||changed.pet||changed.record){ this.w=merged; this.save(); }
    changed.any=changed.town||changed.pet||changed.record;
    return changed;
  }
  reset(keepDevice){
    const id=keepDevice?this.deviceId:'';
    this.w=blank(); this.deviceId=id; this.save(); return this.w;
  }
}
root.ZhaoxiWorld={V,KEY,SECTIONS,TOWN_SKINS,PET_FORMS,PET_STAGE_MIN,stageOf,blank,merge,normalize,Store};
if(typeof module!=='undefined'&&module.exports) module.exports=root.ZhaoxiWorld;
})(typeof window!=='undefined'?window:globalThis);
