/* 朝夕 · 像素小镇与室内（跨端版 v2.1）
   600×360 小镇：北排 木工坊/陶窑/织造坊/巧工阁/星象台/图书馆，南排 咖啡馆/食堂/宿舍（家），
   中央广场/喷泉/公告栏/长椅/市集棚，西侧池塘，东南花圃与菜畦；
   8 位生成式居民按真实时钟的日程走动、互相搭话（睡着的人回屋，不再堵在宿舍门口）；
   真实昼夜（按月份估算日出日落）+ 真实天气（雨 / 雪 与天气卡同步）；支持点地面走路、WASD、横屏摇杆。 */
(function(root){
'use strict';
const SCENES={
  town:{zh:'朝夕镇',en:'Zhaoxi Town'}, workshop:{zh:'木工坊',en:'Carpentry'}, kiln:{zh:'陶窑',en:'Pottery Kiln'},
  weaving:{zh:'织造坊',en:'Weaving Mill'}, shop:{zh:'巧工阁',en:'Gadget Shop'}, star:{zh:'星象台',en:'Observatory'},
  home:{zh:'宿舍 · 家',en:'Dorm · Home'},
  cafe_in:{zh:'咖啡馆 · 店内',en:'Café · Inside'},
  canteen_in:{zh:'食堂 · 店内',en:'Canteen · Inside'}
};
const CRAFTS=[
  ['pen_holder','松木笔筒','Pine pen pot','边角料钉成的小筒，插满刚好','A little pot nailed from offcuts',15,1,'笔','#B9803F'],
  ['stool','矮木凳','Low wooden stool','作坊里第一件自己做的家具','The first piece you build here',20,1,'凳','#A66A2E'],
  ['book_rack','竹板书架','Bamboo bookshelf','两层，放得下三本教材','Two shelves for three textbooks',25,1,'架','#8FA65A'],
  ['tool_wall','工具墙','Tool wall','凿子、锯子、卷尺各归其位','Chisels, saw and tape each in place',30,1,'凿','#7A6A55'],
  ['clay_cup','粗陶杯','Rustic clay cup','第一次拉坯，口有点歪','First throw, slightly crooked',40,2,'杯','#C4693E'],
  ['tea_pot','小陶壶','Small teapot','窑火里滚过一遍的温润','Warmed once in the kiln fire',48,2,'壶','#A45A3A'],
  ['glaze_vase','窑变花瓶','Kiln-glaze vase','开窑那刻才知道颜色','Color only revealed when the kiln opens',56,2,'瓶','#6C63FF'],
  ['tile','手绘花砖','Hand-painted tile','给窗台添一块图案','A patterned tile for the windowsill',65,2,'砖','#2F8F83'],
  ['loom','小织机','Mini loom','经纬之间，一下午就过去了','An afternoon passes between warp and weft',80,3,'织','#D65DB1'],
  ['bookmark','流苏书签','Tassel bookmark','夹在概率论第 74 页','Clipped in page 74 of Probability',92,3,'签','#E0556F'],
  ['lamp','纸罩台灯','Paper-shade lamp','灯一亮，桌角就暖了','Light it and the desk corner warms up',105,3,'灯','#E8A31C'],
  ['curtain','粗布门帘','Linen door curtain','挡住走廊的灯，也挡住嘈杂','Keeps out hallway light and noise',120,3,'帘','#3B7A57'],
  ['ink_bottle','铜墨水瓶','Brass ink bottle','写字的人总缺一个趁手的小瓶','Writers always need a fitting little bottle',140,4,'墨','#2C3E50'],
  ['gear_clock','齿轮小钟','Gear clock','每小时响一下，不吵','Chimes once an hour, quietly',165,4,'钟','#5B6B73'],
  ['music_box','八音盒','Music box','上满弦，放一段旧曲子','Wind it up for an old tune',190,4,'音','#7C5CBF'],
  ['sand_glass','星砂沙漏','Starlit hourglass','沙粒里掺了一点夜光粉','Sand mixed with a little glow powder',240,5,'砂','#3FB8C4'],
  ['star_atlas','旋转星图','Spinning star atlas','把课表外的夜晚还给自己','Give back the nights beyond the timetable',300,5,'星','#4C6FFF'],
  ['lamp_long','长明灯','Ever-burning lamp','给每个还要熬夜的期末周','For every finals week still burning midnight oil',380,5,'明','#FFB020']
].map(a=>({id:a[0],zh:a[1],en:a[2],descZh:a[3],descEn:a[4],cost:a[5],tier:a[6],glyph:a[7],hex:a[8]}));
const TIERS=[['木工坊','Carpentry'],['陶窑','Kiln'],['织造坊','Weaving'],['巧工阁','Gadgets'],['星象台','Observatory']];
const TIER_MIN=[0,4,8,12,16];
const rand=a=>a[Math.floor(Math.random()*a.length)];
const W=600,H=360;
const rgba=(hex,a)=>{const n=parseInt(hex.slice(1),16);return `rgba(${(n>>16)&255},${(n>>8)&255},${n&255},${a})`;};
const POND={x:92,y:236,rx:54,ry:32};
const pondHit=(x,y)=>{const dx=(x-POND.x)/POND.rx,dy=(y-POND.y)/POND.ry;return dx*dx+dy*dy<1;};

// 小镇皮肤：只改配色，不改布局与坐标，保证各端同一套碰撞与互动点
const SKINS={
  meadow:{zh:'青草镇',en:'Meadow',grass:'#86C365',grass2:'#8FCC6E',road:'#E6D3A3',roadEdge:'#D3BE8A',plaza:'#DCCFA8',tile1:'#E6D9B8',tile2:'#D9CBA4',rim:'#C9B685',water:'#58B7DA',water2:'#9FD08E',leaf:'#3F8F4A',leaf2:'#57A85E',leaf3:'#6BBB6E',trunk:'#7A5230',petal:'#FF8A6E',petal2:'#FFE27A'},
  sakura:{zh:'樱色镇',en:'Sakura',grass:'#BFDCA6',grass2:'#CBE6B6',road:'#F0DFC4',roadEdge:'#DCC7A6',plaza:'#E8D5C8',tile1:'#F2E2D8',tile2:'#E6D2C6',rim:'#D2B8AA',water:'#6FC0DE',water2:'#A9D6AE',leaf:'#E88AAE',leaf2:'#F4A8C4',leaf3:'#FFC3D6',trunk:'#8A5F4A',petal:'#F27CA0',petal2:'#FFD8E4'},
  dusk:{zh:'暮色镇',en:'Dusk',grass:'#6E9E72',grass2:'#78A97D',road:'#CBB48C',roadEdge:'#B29A74',plaza:'#C0A98A',tile1:'#CDB996',tile2:'#BFA982',rim:'#A98F6C',water:'#4E8FAE',water2:'#7FAF86',leaf:'#2F6B45',leaf2:'#3D7C52',leaf3:'#4E8F5E',trunk:'#5B3E2C',petal:'#E2705A',petal2:'#E8B44A'},
  snow:{zh:'雪国镇',en:'Snow',grass:'#DCE7EC',grass2:'#E6EFF3',road:'#D8D2C6',roadEdge:'#BEB6A8',plaza:'#D2CEC4',tile1:'#DDD9D0',tile2:'#CFCAC0',rim:'#B9B3A6',water:'#8FC4DC',water2:'#CBDDE4',leaf:'#5E7F72',leaf2:'#729284',leaf3:'#DCE9EE',trunk:'#6B5342',petal:'#E8988A',petal2:'#F2E0B8'}
};
const SKIN_IDS=['meadow']; // v2.3：小镇配色固定青草镇，不再换肤
const TOWN_SPOTS=[
  {id:'door_workshop',x:56,y:128,r:24,zh:'进入木工坊',en:'Enter Carpentry'},
  {id:'door_kiln',x:136,y:128,r:24,zh:'进入陶窑',en:'Enter Kiln'},
  {id:'door_weaving',x:216,y:128,r:24,zh:'进入织造坊',en:'Enter Weaving'},
  {id:'door_shop',x:296,y:128,r:24,zh:'进入巧工阁',en:'Enter Gadget Shop'},
  {id:'door_star',x:376,y:128,r:24,zh:'进入星象台',en:'Enter Observatory'},
  {id:'library',x:488,y:128,r:30,zh:'看看图书馆',en:'Peek into the Library'},
  {id:'cafe',x:96,y:290,r:26,zh:'走进咖啡馆',en:'Enter the Café'},
  {id:'cafe_buy',x:122,y:290,r:16,zh:'买外带咖啡 · 6 工分',en:'Buy coffee · 6 coins'},
  {id:'cat',x:128,y:296,r:20,zh:'摸摸小猫',en:'Pet the cat'},
  {id:'canteen',x:244,y:290,r:26,zh:'走进食堂',en:'Enter the Canteen'},
  {id:'door_dorm',x:540,y:290,r:28,zh:'回宿舍（家）',en:'Go home (Dorm)'},
  {id:'notice',x:224,y:178,r:22,zh:'看看公告栏',en:'Read the notice board'},
  {id:'bench',x:438,y:216,r:24,zh:'在长椅上坐坐',en:'Sit on the bench'},
  {id:'pond',x:112,y:234,r:36,zh:'在池塘钓鱼',en:'Fish at the pond'},
  {id:'garden',x:478,y:332,r:26,zh:'在花圃采小野花',en:'Pick wildflowers'},
  {id:'veggie',x:531,y:332,r:26,zh:'在菜畦摘点时蔬',en:'Pick fresh vegetables'},
  {id:'fountain',x:322,y:205,r:22,zh:'在喷泉边许愿',en:'Make a wish at the fountain'},
  {id:'ring_toss',x:352,y:196,r:20,zh:'广场套圈小游戏 · 赢工分',en:'Ring-toss mini-game · win coins'}
];
const LAMPS=[[172,164],[430,164],[28,264],[178,264],[330,264],[482,266],[566,290],[398,262]];
// v2.6：地上可捡的东西（树下香菇 / 花坛边野花），捡完 8 分钟后再长出来
const PICK_SPOTS=[[178,176,'mushroom'],[446,184,'mushroom'],[574,184,'mushroom'],[404,258,'flower']];
// 月份 → 日出/日落（小时，粗略）：6 月 5:00 / 19:15，12 月 7:00 / 17:10
function sunTimes(date){
  const d=new Date(date||Date.now()); const y=d.getFullYear(); const doy=Math.floor((Date.UTC(y,d.getMonth(),d.getDate())-Date.UTC(y,0,1))/86400000);
  const k=Math.cos((doy-172)/365*Math.PI*2); // 夏至 +1，冬至 -1
  return {rise:6.0-1.0*k, set:18.2+1.05*k};
}
function lightAt(minute,date){
  const st=sunTimes(date); const rise=st.rise*60, set=st.set*60; const m=Math.max(0,Math.min(1440,minute));
  const lerp=(a,b,f)=>a+(b-a)*f;
  const DAY=[0,0,0,0], NIGHT=[12,20,52,0.56], GOLD=[255,150,90,0.15], DUSK=[36,40,88,0.3];
  let r,g,b,a;
  if(m<rise-70||m>set+80){ [r,g,b,a]=NIGHT; }
  else if(m<rise){ const f=(m-(rise-70))/70; [r,g,b,a]=[lerp(NIGHT[0],GOLD[0],f),lerp(NIGHT[1],GOLD[1],f),lerp(NIGHT[2],GOLD[2],f),lerp(NIGHT[3],GOLD[3],f)]; }
  else if(m<rise+50){ const f=(m-rise)/50; [r,g,b,a]=[lerp(GOLD[0],0,f),lerp(GOLD[1],0,f),lerp(GOLD[2],0,f),lerp(GOLD[3],0,f)]; }
  else if(m<set-60){ [r,g,b,a]=DAY; }
  else if(m<set+15){ const f=(m-(set-60))/75; [r,g,b,a]=[lerp(0,GOLD[0],f),lerp(0,GOLD[1],f),lerp(0,GOLD[2],f),lerp(0,GOLD[3],f)]; }
  else if(m<set+80){ const f=(m-(set+15))/65; [r,g,b,a]=[lerp(GOLD[0],DUSK[0],f),lerp(GOLD[1],DUSK[1],f),lerp(GOLD[2],DUSK[2],f),lerp(GOLD[3],DUSK[3],f)]; }
  else { const f=Math.min(1,(m-(set+80))/40); [r,g,b,a]=[lerp(DUSK[0],NIGHT[0],f),lerp(DUSK[1],NIGHT[1],f),lerp(DUSK[2],NIGHT[2],f),lerp(DUSK[3],NIGHT[3],f)]; }
  if(m<0) [r,g,b,a]=NIGHT;
  return [r,g,b,a];
}
function nightness(minute,date){ return Math.max(0,Math.min(1,lightAt(minute,date)[3]/0.56)); }
function townCamera(px,py,vw,vh){
  const cx=vw>=W?(W-vw)/2:Math.max(0,Math.min(W-vw,px-vw/2));
  const cy=vh>=H?(H-vh)/2:Math.max(0,Math.min(H-vh,py-vh/2));
  return [cx,cy];
}

class Town{
  constructor(t){
    this.t=t;
    this.scene='town'; this.px=300; this.py=186; this.facing=1;
    this.joyX=0; this.joyY=0; this.autoTarget=null; this.autoHotspot=null;
    this.canvas=null; this.ctx=null; this.raf=0; this.last=0; this.tick=0; this.wall=Date.now();
    this.keys={}; this.toastMsg=''; this.toastSeq=0; this.toastAt=0;
    this.opts=null; this.paused=false; this.dpr=1; this.hoverNear=null;
    this.weather='clear'; // clear | rain | snow
    this.peers=[];        // 一起专注同房间的其他玩家（网页 / App）
    this.pickedUntil={};  // 可捡点 i → 再次出现的时间戳
    this.skin='meadow';   // meadow | sakura | dusk | snow
    let ls=null; try{ ls=root.localStorage; }catch(e){ ls=null; }
    const AG=root.ZhaoxiTownAgents;
    this.agents=AG?new AG({ store: ls?{ load:()=>ls.getItem('zhaoxi_town_agents_v2'), save:d=>ls.setItem('zhaoxi_town_agents_v2',d) }:null, clock:()=>Date.now() }):null;
  }
  setWeather(w){ this.weather=(w==='rain'||w==='snow')?w:'clear'; }
  setPeers(list){ this.peers=Array.isArray(list)?list:[]; }
  setSkin(id){ this.skin='meadow'; }
  attach(canvas,opts){
    if(this.raf) cancelAnimationFrame(this.raf);
    this.canvas=canvas; this.ctx=canvas.getContext('2d'); this.opts=opts;
    const resize=()=>{const r=canvas.getBoundingClientRect(); const dpr=Math.min(2,window.devicePixelRatio||1); this.dpr=dpr; canvas.width=Math.max(1,Math.round(r.width*dpr)); canvas.height=Math.max(1,Math.round(r.height*dpr));};
    resize(); this._resize=resize;
    if(window.ResizeObserver && !this._ro){this._ro=new ResizeObserver(()=>resize());}
    if(this._ro) this._ro.observe(canvas);
    this.last=performance.now();
    const loop=now=>{
      const dt=Math.min(0.05,Math.max(0,(now-this.last)/1000)); this.last=now; this.tick=now;
      this.update(dt); this.draw(); this.raf=requestAnimationFrame(loop);
    };
    this.raf=requestAnimationFrame(loop);
  }
  detach(){ if(this.raf) cancelAnimationFrame(this.raf); this.raf=0; if(this._ro&&this.canvas) this._ro.unobserve(this.canvas); this.canvas=null; }
  get st(){ return this.opts?this.opts.getState():{running:false,paused:false,progress:0,enforced:false,owned:new Set()}; }
  tier(){ const n=this.st.owned?this.st.owned.size:0; let k=1; for(let i=0;i<TIER_MIN.length;i++) if(n>=TIER_MIN[i]) k=i+1; return k; }
  say(msg){ this.toastMsg=msg; this.toastSeq++; this.toastAt=performance.now(); if(this.opts&&this.opts.onToast) this.opts.onToast(msg,this.toastSeq); }
  spawn(scene){ return {town:[300,186],workshop:[180,196],kiln:[180,196],weaving:[180,196],shop:[180,196],star:[180,196],home:[180,196],cafe_in:[180,196],canteen_in:[180,196]}[scene]||[180,196]; }
  enter(scene){ this.scene=scene; this.joyX=0; this.joyY=0; this.autoTarget=null; this.autoHotspot=null; const p=this.spawn(scene); this.px=p[0]; this.py=p[1]; this.facing=1; if(this.opts&&this.opts.onScene) this.opts.onScene(scene); }
  walkTo(x,y,hid){ this.autoTarget={x,y}; this.autoHotspot=hid||null; }
  hotspots(){
    const s=this.scene, tier=this.tier(), running=this.st.running;
    if(s==='town'){
      const list=TOWN_SPOTS.slice();
      list.push({id:'market_veg',x:366,y:242,r:26,zh:'菜摊 · 买点时令菜',en:'Veg stall · buy produce'});
      list.push({id:'market_store',x:392,y:244,r:26,zh:'粮肉铺 · 买米面蛋肉',en:'Grain & meat stall'});
      for(const pk of this.pickables()) list.push({id:'pick:'+pk.i,x:pk.x,y:pk.y,r:18,zh:'捡起：'+pk.item.zh,en:'Pick up: '+pk.item.en});
      if(this.agents) for(const p of this.agents.people){
        if(p.locId==='dorm'||p.followUntil>Date.now()) continue; // 睡着/在屋里的人不堵门口
        list.push({id:'agent:'+p.def.id,x:p.x,y:p.y,r:20,zh:'和'+p.def.zh+'聊天',en:'Talk to '+p.def.en});
      }
      // 同房间的其他玩家（网页端加入者 / 手机房主）出现在广场上
      (this.peers||[]).forEach((p,i)=>{ const pos=peerPos(i,p); list.push({id:'peer:'+i,x:pos[0],y:pos[1],r:20,zh:'和 '+p.name+' 打招呼',en:'Wave to '+p.name}); });
      return list;
    }
    if(s==='workshop') return [
      {id:'workbench',x:180,y:124,r:44,zh:running?'看看刨床':'开工 · 开始专注',en:running?'Watch the bench':'Start focus'},
      {id:'toolwall',x:86,y:88,r:30,zh:'看看工具墙',en:'Inspect tool wall'},
      {id:'lumber',x:262,y:94,r:30,zh:'拿一块边角木料',en:'Take a wood offcut'},
      {id:'back',x:180,y:226,r:34,zh:'回到小镇',en:'Back to town'}
    ];
    if(s==='home') return [
      {id:'bed',x:82,y:98,r:32,zh:'在床上躺一会儿',en:'Rest on the bed'},
      {id:'kitchen',x:222,y:104,r:36,zh:'灶台 · 做点吃的',en:'Stove · cook something'},
      {id:'dining',x:182,y:160,r:26,zh:'吃一碗自己做的菜',en:'Eat a home-made dish'},
      {id:'phone',x:308,y:112,r:30,zh:'给爸妈打电话',en:'Call parents'},
      {id:'window',x:150,y:70,r:22,zh:'看看窗外',en:'Look out of the window'},
      {id:'back',x:180,y:224,r:30,zh:'出门回小镇',en:'Step out to town'}
    ];
    if(s==='cafe_in') return [
      {id:'cafe_bar',x:112,y:104,r:38,zh:running?'看看咖啡师冲咖啡':'点一杯外带咖啡 · 6 工分',en:running?'Watch the barista':'Order a takeaway coffee · 6 coins'},
      {id:'cafe_table',x:252,y:150,r:32,zh:'在窗边坐一会儿',en:'Sit by the window'},
      {id:'back',x:180,y:226,r:34,zh:'出门回小镇',en:'Step out to town'}
    ];
    if(s==='canteen_in') return [
      {id:'canteen_window',x:112,y:104,r:38,zh:'去窗口打份饭',en:'Order at the counter'},
      {id:'canteen_table',x:252,y:150,r:32,zh:'找张桌子坐下',en:'Sit at a table'},
      {id:'canteen_work',x:296,y:106,r:26,zh:'后厨帮工 · 洗盘子赚工分',en:'Kitchen shift · wash dishes for coins'},
      {id:'back',x:180,y:226,r:34,zh:'出门回小镇',en:'Step out to town'}
    ];
    if(s==='kiln') return [{id:'kiln',x:112,y:116,r:40,zh:'看看窑火',en:'Watch the kiln'},{id:'pottery',x:258,y:112,r:34,zh:'清点陶器',en:'Count the pottery'},{id:'clay_pile',x:80,y:170,r:28,zh:'取一团陶土',en:'Take a lump of clay'},{id:'back',x:180,y:226,r:34,zh:'回到小镇',en:'Back to town'}];
    if(s==='weaving') return [{id:'loom',x:118,y:116,r:40,zh:'看织机',en:'Watch the loom'},{id:'dye',x:260,y:114,r:34,zh:'调一调染料',en:'Mix the dyes'},{id:'yarn_basket',x:88,y:182,r:26,zh:'拿一团线',en:'Take a ball of yarn'},{id:'back',x:180,y:226,r:34,zh:'回到小镇',en:'Back to town'}];
    if(s==='shop') return [{id:'shopkeeper',x:112,y:116,r:40,zh:'和老板聊聊',en:'Talk to the shopkeeper'},{id:'shelf',x:260,y:114,r:34,zh:'看看器物',en:'Browse the shelves'},{id:'drawer',x:268,y:96,r:24,zh:'拉开抽屉拿个小齿轮',en:'Open the drawer for a gear'},{id:'back',x:180,y:226,r:34,zh:'回到小镇',en:'Back to town'}];
    return [{id:'telescope',x:116,y:116,r:40,zh:'看星星',en:'Look through the telescope'},{id:'chart',x:260,y:114,r:34,zh:'翻星图',en:'Read the star chart'},{id:'back',x:180,y:226,r:34,zh:'回到小镇',en:'Back to town'}];
  }
  pickables(now){
    now=now||Date.now(); const out=[]; const A=root.ZhaoxiTownAgentsData;
    PICK_SPOTS.forEach((p,i)=>{ if((this.pickedUntil[i]||0)>now) return; out.push({i,x:p[0],y:p[1],item:(A&&A.itemOf)?A.itemOf(p[2]):{id:p[2],zh:p[2],en:p[2]}}); });
    return out;
  }
  near(){
    // 固定互动点（门、公告栏、设施）永远优先：路人走过门口时不会挡住「进宿舍 / 进展坊」
    let best=null,bd=1e9,bestA=null,bda=1e9;
    for(const h of this.hotspots()){ const dx=h.x-this.px, dy=h.y-this.py; const d=dx*dx+dy*dy; const lim=h.r+12; if(d>lim*lim) continue;
      if(h.id.indexOf('agent:')===0){ if(d<bda){bda=d;bestA=h;} } else if(d<bd){bd=d;best=h;} }
    return best||bestA;
  }
  walkable(x,y){
    const s=this.scene;
    if(s==='town'){
      if(x<8||x>W-8||y<124||y>H-6) return false;
      if(pondHit(x,y)) return false;
      if(x>=54&&x<=138&&y>=294) return false;   // 咖啡馆
      if(x>=199&&x<=289&&y>=294) return false;  // 食堂
      if(x>=490&&x<=590&&y>=286) return false;  // 宿舍（家）
      if(x>=452&&x<=504&&y>=320) return false;  // 花圃
      return true;
    }
    if(x<26||x>334||y<74||y>226) return false;
    if(s==='workshop') return !(x>=120&&x<=240&&y>=86&&y<=136);
    if(s==='home') return !(x>=46&&x<=118&&y>=74&&y<=120) && !(x>=168&&x<=276&&y>=80&&y<=116) && !(x>=286&&x<=332&&y>=86&&y<=132) && !(x>=154&&x<=212&&y>=148&&y<=172);
    if(s==='cafe_in') return !(x>=62&&x<=164&&y>=86&&y<=140) && !(x>=214&&x<=298&&y>=124&&y<=164);
    if(s==='canteen_in') return !(x>=62&&x<=164&&y>=86&&y<=140) && !(x>=214&&x<=298&&y>=124&&y<=164);
    if(s==='kiln') return !(x>=60&&x<=166&&y>=84&&y<=150) && !(x>=212&&x<=304&&y>=88&&y<=132);
    if(s==='weaving') return !(x>=66&&x<=172&&y>=84&&y<=150) && !(x>=214&&x<=306&&y>=90&&y<=134);
    if(s==='shop') return !(x>=62&&x<=166&&y>=86&&y<=150) && !(x>=214&&x<=306&&y>=90&&y<=134);
    if(s==='star') return !(x>=68&&x<=170&&y>=84&&y<=150) && !(x>=214&&x<=306&&y>=92&&y<=134);
    return true;
  }
  update(dt){
    const speed=88; let vx=0,vy=0;
    const k=this.keys;
    if(k.left||k.KeyA) vx-=1; if(k.right||k.KeyD) vx+=1; if(k.up||k.KeyW) vy-=1; if(k.down||k.KeyS) vy+=1;
    if(vx||vy){ const l=Math.hypot(vx,vy); vx=vx/l*speed; vy=vy/l*speed; this.breakAuto(); }
    if(!vx&&!vy && (this.joyX||this.joyY)){ const l=Math.hypot(this.joyX,this.joyY); const m=Math.min(1,l); vx=this.joyX/l*speed*m; vy=this.joyY/l*speed*m; if(this.autoTarget) this.breakAuto(); }
    if(!vx&&!vy && this.autoTarget){
      const dx=this.autoTarget.x-this.px, dy=this.autoTarget.y-this.py, d=Math.hypot(dx,dy);
      if(d<2.4){ const hid=this.autoHotspot; this.autoTarget=null; this.autoHotspot=null; if(hid){ const h=this.hotspots().find(x=>x.id===hid); if(h) this.interact(h); } }
      else { vx=dx/d*speed; vy=dy/d*speed; }
    }
    this.moving=!!(vx||vy);
    if(vx) this.facing=vx>0?1:-1;
    const nx=this.px+vx*dt, ny=this.py+vy*dt;
    if(this.walkable(nx,this.py)) this.px=nx;
    if(this.walkable(this.px,ny)) this.py=ny;
    this.wall=Date.now();
    if(this.agents) this.agents.tick(this.wall,this.px,this.py,this.scene!=='town',!!this.st.running);
  }
  breakAuto(){ this.autoTarget=null; this.autoHotspot=null; this.joyX=0; this.joyY=0; }
  approach(h){
    const m={pond:[164,244],garden:[478,314],veggie:[531,314],fountain:[322,186],cafe_buy:[122,284],bench:[438,206],notice:[224,192],library:[488,138],cafe:[96,284],canteen:[244,284],door_dorm:[540,284],cat:[126,284],market_veg:[366,250],market_store:[392,252],
      workbench:[180,146],kiln:[112,164],loom:[118,164],shopkeeper:[112,164],telescope:[116,164],pottery:[258,148],dye:[260,148],shelf:[260,148],chart:[260,148],toolwall:[104,108],lumber:[262,114],clay_pile:[92,166],yarn_basket:[96,174],drawer:[268,118],back:[180,220],
      bed:[110,136],kitchen:[220,142],dining:[214,176],phone:[298,148],window:[150,102]};
    if(m[h.id]) return {x:m[h.id][0],y:m[h.id][1]};
    if(h.id.indexOf('door_')===0) return {x:h.x,y:142};
    if(h.id.indexOf('agent:')===0) return {x:Math.max(14,Math.min(W-14,h.x)),y:Math.max(126,Math.min(284,h.y+14))};
    return {x:h.x,y:h.y+18};
  }
  nearestWalkable(x,y){
    if(this.walkable(x,y)) return {x,y};
    for(let r=6;r<=60;r+=6) for(let a=0;a<Math.PI*2;a+=Math.PI/8){ const nx=x+Math.cos(a)*r, ny=y+Math.sin(a)*r; if(this.walkable(nx,ny)) return {x:nx,y:ny}; }
    return null;
  }
  // 点地面 = 纯走路（不再自动触发任何互动；互动只能在横屏里按「互动」键）
  tap(wx,wy){
    if(this.scene==='town'){ const p=this.nearestWalkable(Math.max(12,Math.min(W-12,wx)),Math.max(128,Math.min(H-8,wy))); if(p) this.walkTo(p.x,p.y,null); }
    else { const p=this.nearestWalkable(Math.max(30,Math.min(330,wx)),Math.max(78,Math.min(224,wy))); if(p) this.walkTo(p.x,p.y,null); }
  }
  act(){
    const h=this.near();
    if(h) this.interact(h);
    else this.say(this.scene==='town'?this.t('走近一点：居民、门、公告栏都能互动','Step closer — residents, doors and the notice board all respond'):this.t('再走近一点，靠近目标再互动','Step a little closer to interact'));
  }
  there(loc){ return this.agents?this.agents.people.filter(p=>p.locId===loc&&loc!=='dorm'):[]; }
  listAt(loc){ return this.there(loc).map(p=>this.t(p.def.zh+'正在'+p.actZh,p.def.en+' is '+p.actEn)).join(this.t('；','; ')); }
  interact(h){
    const s=this.scene, tier=this.tier(), ow=this.st.owned||new Set();
    const openScene=(need,key)=>{ if(tier>=need){ this.enter(key); return true; } return false; };
    if(h.id.indexOf('agent:')===0){ if(this.opts&&this.opts.onChat) this.opts.onChat(h.id.slice(6)); return; }
    if(h.id.indexOf('peer:')===0){ const i=parseInt(h.id.slice(5),10)||0; const p=(this.peers||[])[i]; if(p&&this.opts&&this.opts.onPeer) this.opts.onPeer(p.name||'同学'); return; }
    if(h.id.indexOf('pick:')===0){
      const i=parseInt(h.id.slice(5),10)||0; const sp=PICK_SPOTS[i]; if(!sp) return;
      const A=root.ZhaoxiTownAgentsData; const item=(A&&A.itemOf)?A.itemOf(sp[2]):{zh:sp[2],en:sp[2]};
      this.pickedUntil[i]=Date.now()+8*60*1000;
      if(this.opts&&this.opts.onPick) this.opts.onPick(sp[2]);
      this.say(this.t(`你捡起了${item.zh}，放进背包。（过一会儿这里还会再长出来）`,`You pick up the ${item.en} and tuck it into your bag. (It grows back later.)`));
      return;
    }
    switch(h.id){
      case 'back': this.enter('town'); return;
      case 'door_workshop': this.enter('workshop'); return;
      case 'door_dorm': this.enter('home'); return;
      case 'door_cafe': this.enter('cafe_in'); return;
      case 'door_canteen': this.enter('canteen_in'); return;
      case 'door_kiln': if(!openScene(2,'kiln')) this.say(this.t('陶窑要小镇升到 2 档才开门：先攒工分换器物','Kiln opens at town level 2 — earn coins and trade for items first')); return;
      case 'door_weaving': if(!openScene(3,'weaving')) this.say(this.t('织造坊要小镇 3 档：继续专注攒工分吧','Weaving Mill opens at town level 3 — keep focusing for coins')); return;
      case 'door_shop': if(!openScene(4,'shop')) this.say(this.t('巧工阁要小镇 4 档才开门，先把前面三坊摆满','Gadget Shop opens at town level 4 — fill the first three workshops first')); return;
      case 'door_star': if(!openScene(5,'star')) this.say(this.t('星象台要小镇 5 档，把 16 件器物都摆上就能进去','Observatory opens at town level 5 — own 16 items to enter')); return;
      case 'workbench':
        if(this.st.running) this.say(this.t('刨床自己在干活，不用盯着；去镇上逛逛，和居民聊聊天，计时不会停','The bench works on its own — wander into town and chat with residents, the timer keeps running'));
        else if(this.opts&&this.opts.onRequestStart) this.opts.onRequestStart();
        return;
      case 'toolwall': this.say(this.t('凿子、手锯、卷尺各归其位 —— 先选时长，再走到刨床开工','Chisels, saw and tape each in place — pick a length, then start at the bench')); return;
      case 'bed': if(this.opts&&this.opts.onRest) this.opts.onRest(); else this.say(this.t('床铺晒过太阳，躺上去暖烘烘的。','The bed is warm from the sun.')); return;
      case 'kitchen': if(this.opts&&this.opts.onCook) this.opts.onCook(); return;
      case 'dining': if(this.opts&&this.opts.onEat) this.opts.onEat(); return;
      case 'phone': if(this.opts&&this.opts.onCallParents) this.opts.onCallParents(); return;
      case 'window': { const w=this.weather; this.say(w==='rain'?this.t('窗外在下雨，雨点顺着玻璃往下淌。','Rain runs down the window pane.'):w==='snow'?this.t('窗外飘着雪，路灯下亮晶晶的。','Snow drifts past, glittering under the street lamp.'):this.t('窗外是朝夕镇：广场上的喷泉、来往的居民，还有远处亮着灯的作坊。','Outside is Zhaoxi Town: the plaza fountain, neighbours passing, the workshops glowing in the distance.')); return; }
      case 'cat': if(this.opts&&this.opts.onCat){ this.opts.onCat(); return; } this.say(rand([this.t('小猫蹭了蹭你的手，呼噜呼噜','The cat headbutts your hand and purrs'),this.t('小猫翻了个身，露出肚皮','The cat rolls over, showing its belly'),this.t('小猫盯着池塘里的锦鲤，尾巴一甩一甩','The cat eyes the koi, tail flicking')])); return;
      case 'pond': if(this.opts&&this.opts.onFish) this.opts.onFish(); return;
      case 'garden': { const r=this.agents?this.agents.collectFlower(Date.now()):null; if(r) this.say(this.t(r.zh,r.en)); return; }
      case 'veggie': { const r=this.agents?this.agents.collectVeggie(Date.now()):null; if(r) this.say(this.t(r.zh,r.en)); return; }
      case 'fountain': { if(this.opts&&this.opts.onWish){ this.opts.onWish(); return; } this.say(this.t('喷泉哗啦啦地响，水雾里有一小圈彩虹。','The fountain splashes, a small rainbow in the mist.')); return; }
      case 'ring_toss': if(this.opts&&this.opts.onRing){ this.opts.onRing(); return; } this.say(this.t('广场一角摆着套圈摊：三圈机会，套中就有工分。','A ring-toss stall sits on the plaza — three rings, coins for each hit.')); return;
      case 'cafe_buy': if(this.opts&&this.opts.onBuyCoffee) this.opts.onBuyCoffee(); return;
      case 'bench': {
        if(this.opts&&this.opts.onPlace){ this.opts.onPlace('bench'); return; }
        const there=this.there('plaza');
        if(!there.length) this.say(this.t('长椅空着。你坐下来歇了一会儿，风从广场那头吹过来。','The bench is free. You sit for a moment as the breeze crosses the plaza.'));
        else this.say(this.t('你坐在长椅上，听广场上的居民聊天：','You sit on the bench and listen to the plaza: ')+this.listAt('plaza'));
        return;
      }
      case 'notice': {
        if(this.opts&&this.opts.onNotice){ this.opts.onNotice(); return; }
        if(!this.agents){ this.say(this.t('公告栏上是空的。','The notice board is empty.')); return; }
        const out=this.agents.people.filter(p=>p.locId!=='dorm');
        this.say(this.t('公告栏 · 今日小镇：','Notice board · Today in town: ')+(out.length?out.map(p=>this.t(spotZh(p.locId)+' · '+p.def.zh+p.actZh,spotEn(p.locId)+' — '+p.def.en+' is '+p.actEn)).join(this.t('；','; ')):this.t('大家都回屋休息了。','Everyone is resting indoors.')));
        return;
      }
      case 'library': {
        if(this.opts&&this.opts.onPlace){ this.opts.onPlace('library'); return; }
        const there=this.there('library');
        const who=!there.length?this.t('图书馆里静悄悄的，小禾大概暂时出去了。','The Library is quiet — He seems to be out for now.'):this.t('图书馆里很安静：','In the Library — ')+this.listAt('library');
        const r=this.agents?this.agents.readBook(Date.now()):null;
        this.say(who+(r?' '+this.t(r.zh,r.en):''));
        return;
      }
      case 'cafe': this.enter('cafe_in'); return;
      case 'canteen': this.enter('canteen_in'); return;
      case 'cafe_bar':
        if(this.opts&&this.opts.onCafe){ this.opts.onCafe(); return; }
        if(this.st.running) this.say(this.t('咖啡师双手压粉、打奶泡，动作很稳；你看着杯里拉出一朵叶子。','The barista tamps and steams — a leaf appears in the crema.'));
        else if(this.opts&&this.opts.onBuyCoffee) this.opts.onBuyCoffee();
        return;
      case 'cafe_table':
        if(this.opts&&this.opts.onTable){ this.opts.onTable('cafe'); return; }
        this.say(this.t('你在窗边坐下，外面广场的喷泉声隔着玻璃传进来，杯壁上的水珠慢慢滑下去。','You sit by the window; the plaza fountain murmurs through the glass as droplets slide down your cup.'));
        return;
      case 'canteen_window':
        if(this.opts&&this.opts.onCanteen){ this.opts.onCanteen(); return; }
        this.say(this.t('窗口阿姨问：今天有番茄炒蛋、红烧鸡腿和紫菜蛋花汤，要哪几样？','The cook asks: tomato eggs, braised chicken or seaweed soup today?'));
        return;
      case 'canteen_work': if(this.opts&&this.opts.onWork){ this.opts.onWork(); return; } this.say(this.t('后厨堆着一池待洗的盘子，阿姨说洗完给工分。','A sink of plates waits in the kitchen — the cook pays for clean ones.')); return;
      case 'canteen_table':
        if(this.opts&&this.opts.onTable){ this.opts.onTable('canteen'); return; }
        this.say(this.t('你端着餐盘找了一张靠窗的桌子，热气把窗外的一小片玻璃熏得白白的。','You carry your tray to a window table; the steam fogs a patch of glass.'));
        return;
      case 'market_veg': if(this.opts&&this.opts.onMarket){ this.opts.onMarket('veg'); return; } this.say(this.t('菜摊上有番茄、青菜、土豆、胡萝卜、香菇和豆腐。','The stall sells tomatoes, greens, potatoes, carrots, shiitake and tofu.')); return;
      case 'market_store': if(this.opts&&this.opts.onMarket){ this.opts.onMarket('store'); return; } this.say(this.t('粮肉铺有鸡蛋、米、面条、鸡腿、五花肉和紫菜。','The shop sells eggs, rice, noodles, chicken legs, pork belly and seaweed.')); return;
      case 'lumber': if(this.opts&&this.opts.onTake){ this.opts.onTake('wood_scrap'); return; } this.say(this.t('木料堆里能捡到几块边角料。','Offcuts are piled beside the timber.')); return;
      case 'clay_pile': if(this.opts&&this.opts.onTake){ this.opts.onTake('clay_lump'); return; } this.say(this.t('水桶里浸着湿润的陶土。','Wet clay soaks in the bucket.')); return;
      case 'yarn_basket': if(this.opts&&this.opts.onTake){ this.opts.onTake('yarn'); return; } this.say(this.t('竹篮里码着一团团染好的线。','Baskets of dyed yarn are stacked by the loom.')); return;
      case 'drawer': if(this.opts&&this.opts.onTake){ this.opts.onTake('gear'); return; } this.say(this.t('抽屉里散着大大小小的齿轮。','The drawer is full of gears in every size.')); return;
      case 'kiln': this.say(this.t('窑火正旺，陶土在慢慢变硬','The kiln glows as clay hardens')); return;
      case 'pottery': this.say(this.t('粗陶杯、小陶壶都摆在架上，窑变釉色每一只都不同','Cups and teapots line the shelf, each glaze a different shade')); return;
      case 'loom': this.say(this.t('梭子来回穿，经纬线慢慢织成一块布','The shuttle flies back and forth as threads become cloth')); return;
      case 'dye': this.say(this.t('靛蓝、茜红、姜黄三缸染料，颜色随水位变化','Indigo, madder and turmeric vats shift color with the water level')); return;
      case 'shopkeeper': this.say(this.t('老板：器物越摆越多，小镇的灯就会一直亮下去','Shopkeeper: the more you display, the longer the town stays lit')); return;
      case 'shelf': this.say(this.t('架上闪着小齿轮、墨水瓶和八音盒的光','Gears, ink bottles and music boxes glint on the shelves')); return;
      case 'telescope': this.say(rand([this.t('今晚能看到猎户座，三颗腰带星排成一线','Orion is visible tonight — three belt stars in a line'),this.t('望远镜里，月亮边缘的山脊清清楚楚','Through the lens, lunar ridges are crisp along the edge'),this.t('一颗流星划过，别忘了许个愿','A meteor streaks past — make a wish')])); return;
      case 'chart': this.say(this.t('星图上标着春分前后的黄道，今晚适合认一认冬季大三角','The chart marks the ecliptic — a good night to find the Winter Triangle')); return;
    }
  }
  // ---------- draw ----------
  draw(){
    const cv=this.canvas, ctx=this.ctx; if(!cv||!ctx) return;
    const Wc=cv.width, Hc=cv.height, dpr=this.dpr;
    const s=Math.min(Wc/360,Hc/240); const viewW=Wc/s, viewH=Hc/s;
    const time=this.tick/1000;
    const wall=this.wall||Date.now();
    const minute=this.agents?this.agents.minuteOfDay(wall):720;
    const isTown=this.scene==='town';
    const weather=this.weather;
    const sk=SKINS[this.skin]||SKINS.meadow;
    let camX=0,camY=0,ox=0,oy=0;
    if(isTown){ const c=townCamera(this.px,this.py,viewW,viewH); camX=c[0]; camY=c[1]; }
    else { ox=(Wc-360*s)/2; oy=(Hc-240*s)/2; }
    const sx=x=>ox+(x-camX)*s, sy=y=>oy+(y-camY)*s;
    const R=(x,y,w,h,c)=>{ctx.fillStyle=c;ctx.fillRect(sx(x),sy(y),w*s,h*s);};
    const C=(cx,cy,r,c)=>{ctx.fillStyle=c;ctx.beginPath();ctx.arc(sx(cx),sy(cy),r*s,0,Math.PI*2);ctx.fill();};
    const O=(cx,cy,rx,ry,c)=>{ctx.fillStyle=c;ctx.beginPath();ctx.ellipse(sx(cx),sy(cy),rx*s,ry*s,0,0,Math.PI*2);ctx.fill();};
    const FONT='"Microsoft YaHei","PingFang SC",sans-serif';
    const T=(text,x,y,size,color,bold,center=true)=>{ctx.fillStyle=color;ctx.font=`${bold?'700':'500'} ${size*s}px ${FONT}`;ctx.textAlign=center?'center':'left';ctx.textBaseline='alphabetic';ctx.fillText(text,sx(x),sy(y));};
    const pill=(text,cx,baseY,fsize,bg,fg,bold)=>{
      ctx.font=`${bold?'700':'600'} ${fsize*s}px ${FONT}`; const tw=ctx.measureText(text).width; const pad=4.2*s; const h=(fsize+5.4)*s;
      const maxLeft=Math.max(3,Wc-tw-pad*2-3); const left=Math.max(3,Math.min(maxLeft,sx(cx)-tw/2-pad)); const top=Math.max(3,sy(baseY)-h);
      ctx.fillStyle=bg; if(ctx.roundRect){ctx.beginPath();ctx.roundRect(left,top,tw+pad*2,h,h/2);ctx.fill();} else ctx.fillRect(left,top,tw+pad*2,h);
      ctx.fillStyle=fg; ctx.textAlign='left'; ctx.textBaseline='alphabetic'; ctx.fillText(text,left+pad,top+h-3.6*s);
    };
    ctx.setTransform(1,0,0,1,0,0);
    ctx.fillStyle='#14231D'; ctx.fillRect(0,0,Wc,Hc);
    this.camInfo={s,ox,oy,camX,camY,W:Wc,H:Hc};
    const st=this.st, tier=this.tier(), ow=st.owned||new Set();
    ctx.save(); ctx.beginPath(); ctx.rect(0,0,Wc,Hc); ctx.clip();
    const lt=lightAt(minute,wall); const dark=lt[3]>0.2; const night=nightness(minute,wall);
    if(isTown){
      // 草地底色 + 纹理
      R(0,0,W,H,sk.grass);
      for(let gx=0;gx<30;gx++) for(let gy=0;gy<18;gy++) if((gx+gy)%2===0) R(gx*20,gy*20,20,20,sk.grass2);
      // 草叶与野花点缀
      const tufts=[[24,170],[150,158],[58,204],[252,164],[352,158],[430,180],[392,258],[470,296],[140,300],[22,300],[318,330],[560,330],[586,180],[556,116],[184,316],[420,336]];
      tufts.forEach((f,i)=>{ R(f[0],f[1],2.2,2.4,i%3===0?'#FFE27A':i%3===1?'#6FB356':'#FF9A8A'); if(i%2===0) R(f[0]+3,f[1]+1,1.4,1.6,'#6FB356'); });
      // 北侧主街
      R(0,132,W,22,sk.road); R(0,132,W,2.4,sk.roadEdge); R(0,151.6,W,2.4,sk.roadEdge);
      for(let k=0;k<30;k++) R(8+k*20,142,8,1.4,'rgba(180,160,115,.5)');
      [56,136,216,296,376,488].forEach(dx=>R(dx-10,128,20,6,sk.road));
      // 中央广场（棋盘石砖）
      R(190,170,220,76,sk.plaza);
      for(let i=0;i<7;i++) for(let j=0;j<3;j++) R(194+i*30.8,173+j*24,27,20.6,(i+j)%2?sk.tile1:sk.tile2);
      R(190,170,220,3,sk.rim); R(190,243,220,3,sk.rim);
      // 广场喷泉
      O(300,208,26,15,'#CDBE9A'); O(300,208,22,12,'#9FD3E6'); O(300,206,13,6,'rgba(255,255,255,.45)');
      C(300,200,4,'#E8E2D2'); const jt=(time*1.6)%1; for(let k=0;k<6;k++){ const a=k*Math.PI/3+time*0.5; C(300+Math.cos(a)*(4+jt*9),204+Math.sin(a)*(2+jt*4)-jt*5,1.2,`rgba(220,246,255,${0.8*(1-jt)})`); }
      // 南侧散步道
      R(16,268,568,14,sk.road); R(16,268,568,2,sk.roadEdge); R(16,280,568,2,sk.roadEdge);
      R(292,246,16,22,sk.road);
      // 池塘（水面 + 波纹 + 荷叶 + 鱼）
      O(POND.x,POND.y,POND.rx+5,POND.ry+5,sk.water2); O(POND.x,POND.y,POND.rx,POND.ry,sk.water); O(POND.x,POND.y-3,POND.rx-11,POND.ry-9,'rgba(111,198,228,.65)');
      const rp=(time*0.9)%1; ctx.strokeStyle=`rgba(185,233,247,${0.7*(1-rp)})`; ctx.lineWidth=1.2*s; ctx.beginPath(); ctx.arc(sx(POND.x),sy(POND.y),(7+rp*30)*s,0,Math.PI*2); ctx.stroke();
      R(52,228,12,3.6,'#3F9E62'); R(56,224,3.4,2.2,'#5CBD7C'); R(110,246,10,3.2,'#3F9E62');
      const fishX=64+Math.sin(time*0.7)*22, fishY=240+Math.cos(time*0.5)*9;
      O(fishX,fishY,5,2.2,'#FF9A4A'); O(fishX+2.4,fishY,1.6,1.6,'#FFE08A'); R(fishX-7,fishY-1.8,3.4,3.4,'#FF8A3A');
      O(128,244,4.4,2,'#F2EFE0'); O(130.4,244,1.4,1.4,'#2B2118');
      // 池塘木栈桥
      R(140,252,22,6,'#A97B4A'); R(142,254,18,1.2,'#8A6238'); R(145,258,2,4,'#6B4A2E'); R(157,258,2,4,'#6B4A2E');
      // 树（多棵，含树影）
      const tree=(bx,by,sc=1)=>{ O(bx+2,by+1,10*sc,3*sc,'rgba(32,48,32,.22)'); R(bx-2*sc,by-10*sc,4*sc,10*sc,sk.trunk); C(bx,by-16*sc,9.4*sc,sk.leaf); C(bx-6.4*sc,by-12*sc,6.4*sc,sk.leaf); C(bx+6.4*sc,by-12*sc,6.4*sc,sk.leaf); C(bx-2*sc,by-20*sc,6.2*sc,sk.leaf2); C(bx+2.4*sc,by-16*sc,3*sc,sk.leaf3); };
      tree(22,176,.95); tree(164,172,.9); tree(436,176,.85); tree(582,168,.95); tree(14,324,.85); tree(588,326,.9); tree(150,322,.75); tree(354,334,.8);
      // 可捡的东西（树下的香菇 / 花坛边的小野花）：光点提示它在那儿等着被捡
      for(const pk of this.pickables(this.wall||Date.now())){ const mb=Math.sin(time*2.2+pk.i)*0.6; R(pk.x-1.2,pk.y-4+mb,2.4,4,'#F2EFE0'); C(pk.x,pk.y-5+mb,3.2,pk.item.id==='flower'?'#FF8A6E':'#C4693E'); C(pk.x-1,pk.y-6+mb,0.8,'rgba(255,255,255,.75)'); const gl=.5+.5*Math.sin(time*3+pk.i); ctx.fillStyle=`rgba(255,240,170,${.25*gl})`; ctx.beginPath(); ctx.arc(sx(pk.x),sy(pk.y-4),6*s,0,Math.PI*2); ctx.fill(); }
      // 花坛
      [[118,164,'#FF8A6E'],[352,166,'#FFE27A'],[520,168,'#FF8A6E'],[404,252,'#FFE27A'],[186,258,'#FFE27A']].forEach(([fx,fy,col])=>{
        R(fx-9,fy,18,5,'#6B4A2E'); R(fx-7,fy-2,14,2.6,'#3F8F4A');
        C(fx-4,fy-3,1.8,col); C(fx,fy-4,1.8,col); C(fx+4,fy-3,1.8,col);
        C(fx-4,fy-3,0.7,'#FFF4C9'); C(fx,fy-4,0.7,'#FFF4C9'); C(fx+4,fy-3,0.7,'#FFF4C9');
      });
      // 公告栏
      R(214,166,3,26,'#7A5230'); R(233,166,3,26,'#7A5230'); R(210,158,30,22,'#9C6B3C'); R(212.4,160.4,25.2,17.2,'#F2E3C4');
      R(214.4,162.4,8,6,'#FFE27A'); R(224.4,163.6,10,7,'#BFE3F2'); R(216,170.4,9,5,'#FFC9C0'); R(207,154,36,4.6,'#5B3A22');
      T(this.t('公告栏','Notice'),225,200,5.8,'rgba(20,35,29,.75)',true);
      // 市集棚（广场东南角，装饰）
      const stall=(cx,cy,c1,c2)=>{ R(cx-16,cy-14,32,3,'#8A5A34'); for(let k=0;k<4;k++) R(cx-16+k*8,cy-17,8,4,k%2?c1:c2); R(cx-15,cy-14,2.4,16,'#6B4A2E'); R(cx+12.6,cy-14,2.4,16,'#6B4A2E'); R(cx-14,cy-1,28,5,'#C9A77A'); R(cx-11,cy-5,6,4,'#FFD86B'); R(cx-2,cy-5,6,4,'#8FD6C0'); R(cx+7,cy-4,4,3,'#F2B8E8'); };
      stall(366,238,'#FF8A62','#F7EDD6'); stall(392,240,'#2F8F83','#F7EDD6');
      // 公告栏左的长椅
      const bench=(cx,cy)=>{ R(cx-20,cy,40,4,'#9C6B3C'); R(cx-17,cy+4,3,6,'#6B4A2E'); R(cx+14,cy+4,3,6,'#6B4A2E'); R(cx-20,cy-6,40,3,'#B9803F'); };
      bench(438,216);
      // 北排建筑
      const house=(cx,baseY,w,h,roof,wall,zh,en,lit,accent,doorLit,glow)=>{
        const x=cx-w/2,y=baseY-h;
        O(cx,baseY,w*0.55,4,'rgba(32,48,32,.2)');
        R(x,y+h*0.40,w,h*0.60,wall); R(x,y+h*0.40,w,2,'#8A6A45');
        R(x-4,y+h*0.24,w+8,h*0.18,roof); R(x+2,y+h*0.10,w-4,h*0.17,roof); R(x+8,y-2,w-16,h*0.14,roof);
        R(x+8,y-2,w-16,1.8,'rgba(255,255,255,.22)');
        const label=this.t(zh,en); const signW=w>=80?60:42;
        R(cx-signW/2,y+h*0.38,signW,11,'rgba(20,35,29,.9)');
        const fs=(label.length>5&&/[A-Za-z]/.test(label))?5.5:7.4;
        T(label,cx,y+h*0.38+8.2,fs,lit?'#DDF26B':'#9AA69F',true);
        const win=(lit||glow)?'#FFE08A':'#7E8B84';
        R(x+w*0.12,y+h*0.56,w*0.18,h*0.17,win); R(x+w*0.70,y+h*0.56,w*0.18,h*0.17,win);
        R(x+w*0.21,y+h*0.56,1.3,h*0.17,'#6B4A2E'); R(x+w*0.70,y+h*0.56,1.3,h*0.17,'#6B4A2E');
        R(cx-w*0.10,baseY-h*0.28,w*0.20,h*0.28,(doorLit||glow)?'#5B3A22':'#6E6558');
        C(cx+w*0.06,baseY-h*0.13,1.4,'#FFD86B');
        if(lit||glow){ctx.fillStyle=rgba(accent,.14);ctx.beginPath();ctx.arc(sx(cx),sy(baseY-2),18*s,0,Math.PI*2);ctx.fill();}
      };
      house(56,132,46,46,'#8A5A34','#EAD9B8','木工坊','Carpentry',true,'#FFC27A',true,dark);
      house(136,132,44,44,'#C4693E','#F0DDC2','陶窑','Kiln',tier>=2,'#FF9A4A',tier>=2,dark);
      house(216,132,44,44,'#8A5AA8','#F2E4D2','织造坊','Weaving',tier>=3,'#F2B8E8',tier>=3,dark);
      house(296,132,44,44,'#2F7E78','#E6EFE9','巧工阁','Gadgets',tier>=4,'#8FE6D8',tier>=4,dark);
      house(376,132,44,46,'#3D5DBF','#E7E4D6','星象台','Star Deck',tier>=5,'#9DB4FF',tier>=5,dark);
      house(488,132,96,68,'#7A4B8F','#F1E7D8','图书馆','Library',true,'#FFE3A8',true,dark);
      R(470,132,36,3,'#E6D9B8'); R(474,135,28,2.4,'#D3C4A4');
      C(488,106,5.4,'#14231D'); C(488,106,4.2,'#FFF2C9'); R(487.5,102.4,1,3.8,'#3D3D3D'); R(488,106,3,1,'#3D3D3D');
      if(tier>=2){ R(172,88,5,12,'#8A5A3C'); for(let k=0;k<3;k++){ const p=((time*0.55+k*0.33)%1); C(174.5+Math.sin(p*6)*3,84-p*18,2.6-p*1.4,`rgba(228,228,220,${0.5*(1-p)})`); } }
      if(tier>=5){ const g=0.5+0.5*Math.sin(time*2.2); C(376,74,9,`rgba(157,180,255,${0.25+0.3*g})`); R(374,70,4,4,'#F2EDA6'); }
      if(st.running){ const sp=(time*1.7)%1; C(56+Math.sin(sp*9)*5,126-sp*12,1.6,`rgba(255,216,107,${1-sp})`); C(56-Math.cos(sp*7)*4,124-sp*9,1.2,`rgba(255,154,74,${1-sp})`); }
      // 南排：咖啡馆 / 食堂 / 宿舍（家）
      const frontHouse=(cx,topY,w,h,wall,strip,awn1,awn2,zh,en,accent,glow)=>{
        const x=cx-w/2;
        O(cx,topY+h-3,w*0.55,4,'rgba(32,48,32,.33)');
        R(x,topY,w,h,wall); R(x,topY+h-6,w,6,'rgba(0,0,0,.13)');
        const n=10, sw=w/n;
        for(let k=0;k<n;k++){ R(x+k*sw,topY,sw,9,k%2===0?awn1:awn2); R(x+k*sw+1.4,topY+9,sw-2.8,2.4,k%2===0?awn1:awn2); }
        R(x,topY-1,w,2.2,strip);
        const label=this.t(zh,en); const signW=w>=80?56:50;
        R(cx-signW/2,topY-14,signW,12,'rgba(20,35,29,.92)'); T(label,cx,topY-5,7,'#F2F7E3',true);
        R(cx-10,topY+11,20,22,'#3A2A1C'); R(cx-7.4,topY+13.4,14.8,15,glow?'rgba(255,226,166,.95)':'rgba(255,226,166,.5)'); C(cx+4.6,topY+23,1.2,'#FFD86B');
        const win=glow?'#FFE08A':'#B9D4DA';
        R(x+8,topY+15,16,14,win); R(x+w-24,topY+15,16,14,win); R(x+15.4,topY+15,1.2,14,'#6B4A2E'); R(x+w-16.6,topY+15,1.2,14,'#6B4A2E');
        R(x+8,topY+36,20,11,'#2A1A12'); R(x+10,topY+38.4,16,1.4,'#FFE27A'); R(x+10,topY+41.4,12,1.4,'rgba(255,226,122,.7)');
        if(glow){ctx.fillStyle=rgba(accent,.2);ctx.beginPath();ctx.arc(sx(cx),sy(topY+10),14*s,0,Math.PI*2);ctx.fill();}
      };
      frontHouse(96,294,80,54,'#F3E3C8','#8A5A34','#C4693E','#F7EDD6','咖啡馆','Café','#FFC27A',dark);
      frontHouse(244,294,86,54,'#EDE6D6','#2F7E78','#2F8F83','#F7EDD6','食堂','Canteen','#FFD98A',dark);
      frontHouse(540,290,96,60,'#E4E9F2','#5B6B73','#7C5CBF','#F7EDD6','宿舍 · 家','Dorm · Home','#BFC8FF',dark);
      // 宿舍门口地垫 + 信箱 + 盆栽
      R(526,285,28,5,'#C4693E'); R(528,286.4,24,2.2,'#E8C89A');
      R(592,278,7,10,'#2F7E78'); R(593,279,5,2,'#1E1A17'); R(594.6,284,1.2,3,'#1E1A17');
      C(500,290,4,'#3F8F4A'); R(497,286,6,5,'#E27A52');
      // 窗台上的 z z（屋里有居民在睡觉）
      if(this.agents){
        const sleeping=this.agents.people.filter(p=>p.locId==='dorm');
        if(sleeping.length){ const zt=Math.sin(time*1.5)*1.2; T('z z',562,305+zt,7.4,'rgba(221,232,255,.9)',true); }
      }
      // 路灯
      LAMPS.forEach(([lx,ly])=>{ R(lx-1.2,ly,2.4,16,'#33403B'); R(lx-3.2,ly-2,6.4,2.4,'#33403B'); C(lx,ly+1.6,4.4,dark?'#FFE9A8':'#E8E2D2'); });
      // 花圃 + 菜畦（东南角）
      R(448,320,44,24,'#B58B5A'); R(450,322,40,20,'#6B4A2E');
      for(let r=0;r<3;r++){ R(452,325+r*6,36,3,'#8A6238'); for(let k=0;k<8;k++){ const fx=454+k*4.4, fy=324+r*6+(r%2?1:0); R(fx,fy,1,4,'#4E8F4E'); C(fx+.5,fy-1,1.5,k%3===0?'#FF8A6E':k%3===1?'#FFE27A':'#F2B8E8'); } }
      R(508,322,46,22,'#A97B4A'); R(510,324,42,18,'#7A5A3A'); for(let k=0;k<5;k++){ R(514+k*7.6,326,5,2.4,'#57A85E'); R(514+k*7.6,331,5,2.4,'#6BBB6E'); C(516.5+k*7.6,327.6,1.6,k%2?'#FF8A6E':'#FFD86B'); }
      T(this.t('花圃','Flower bed'),470,354,5.6,'rgba(247,244,236,.9)',true); T(this.t('菜畦','Veg patch'),531,354,5.6,'rgba(247,244,236,.9)',true);
      // 小猫
      const catX=128+Math.sin(time*.8)*9, catY=298+Math.abs(Math.sin(time*1.3))*1.6;
      O(catX,catY+1,6,1.6,'rgba(32,48,32,.2)'); R(catX-4.5,catY-5.5,9,5.5,'#F2E3C4'); R(catX+3,catY-8.5,5.5,5,'#F2E3C4'); R(catX+3.2,catY-10,1.8,2,'#E8C89A'); R(catX+6.2,catY-10,1.8,2,'#E8C89A'); R(catX+5.8,catY-6.6,.9,.9,'#2B2118'); R(catX-5.5,catY-4.5+Math.sin(time*3)*1.2,4,1.2,'#E8C89A');
      // 蝴蝶
      for(let k=0;k<5;k++){ const bx=130+k*84+Math.sin(time*1.4+k)*16, by=164+Math.cos(time*1.9+k*2)*9; O(bx,by,2.4,1.8,k%2?'#F2B8E8':'#FFF2B8'); }
      // 广场上的器物小摊
      CRAFTS.filter(c=>ow.has(c.id)).slice(0,8).forEach((c,i)=>{ const px2=252+(i%4)*30, py2=236+Math.floor(i/4)*10; R(px2,py2-5,14,2.2,'#9C6B3C'); R(px2+1.5,py2-3,2,3,'#6B4A2E'); R(px2+10.5,py2-3,2,3,'#6B4A2E'); R(px2+3.5,py2-10.4,7,5.6,c.hex); });
      // 昼夜光照（真实时间）
      if(lt[3]>0.005){ ctx.fillStyle=`rgba(${Math.round(lt[0])},${Math.round(lt[1])},${Math.round(lt[2])},${lt[3]})`; ctx.fillRect(sx(0),sy(0),W*s,H*s); }
      if(dark){ LAMPS.forEach(([lx,ly])=>{ C(lx,ly+1.6,17,'rgba(255,217,138,.24)'); C(lx,ly+1.6,7,'rgba(255,240,192,.58)'); }); }
      // 真实天气：雨 / 雪
      if(weather==='rain'){
        ctx.fillStyle='rgba(36,54,74,.2)'; ctx.fillRect(sx(0),sy(0),W*s,H*s);
        ctx.strokeStyle='rgba(190,225,250,.65)'; ctx.lineWidth=1.1*s;
        for(let k=0;k<70;k++){ const rx=((k*97.3+time*260*(0.8+(k%5)*0.07))%(W+40))-20; const ry=((k*53.7+time*420)%(H+30))-10; ctx.beginPath(); ctx.moveTo(sx(rx),sy(ry)); ctx.lineTo(sx(rx-3),sy(ry+8)); ctx.stroke(); }
        // 地面涟漪
        for(let k=0;k<7;k++){ const rp2=(time*1.2+k*0.37)%1; const rx=40+k*82+Math.sin(k*3)*18, ry=150+((k*47)%180); ctx.strokeStyle=`rgba(210,235,250,${0.5*(1-rp2)})`; ctx.lineWidth=1*s; ctx.beginPath(); ctx.arc(sx(rx),sy(ry),(2+rp2*7)*s,0,Math.PI*2); ctx.stroke(); }
      } else if(weather==='snow'){
        ctx.fillStyle='rgba(228,238,248,.18)'; ctx.fillRect(sx(0),sy(0),W*s,H*s);
        for(let k=0;k<80;k++){ const fx=((k*71.9+Math.sin(time*0.8+k)*14+time*22)%(W+20))-10; const fy=((k*47.3+time*(30+(k%4)*8))%(H+20))-10; C(fx,fy,1.4+(k%3)*0.7,`rgba(255,255,255,${0.65+(k%3)*0.12})`); }
        // 屋顶与地面的积雪（薄层）
        ctx.fillStyle='rgba(255,255,255,.55)'; ctx.fillRect(sx(0),sy(132),W*s,2.4*s); ctx.fillRect(sx(16),sy(268),568*s,2*s);
      }
      // 屋顶/地面落雪时：雪由粒子承担；这里画近处互动高亮
      const nh=this.near(); this.nearHotspot=nh;
      if(nh&&nh.id.indexOf('agent:')!==0){ const pulse=.5+.5*Math.sin(time*4); ctx.strokeStyle=`rgba(255,242,122,${.3+.25*pulse})`; ctx.lineWidth=1.6*s; ctx.beginPath(); ctx.arc(sx(nh.x),sy(nh.y-10),(12+pulse*4)*s,0,Math.PI*2); ctx.stroke(); }
      // 居民（回屋睡着的不画）
      if(this.agents){
        const sorted=this.agents.people.filter(p=>p.locId!=='dorm').slice().sort((a,b)=>a.y-b.y);
        for(const p of sorted){
          const d=p.def; const bob=p.walking?Math.abs(Math.sin(time*10+p.index))*1.3:0; const by=p.y-bob;
          O(p.x,p.y+2,9,3,'rgba(32,48,32,.27)');
          const sc=1.24, B=(dx,dy,bw,bh,c)=>{ctx.fillStyle=c;ctx.fillRect(sx(p.x+dx*sc),sy(by+dy*sc),bw*sc*s,bh*sc*s);};
          const sw=p.walking?Math.sin(time*10+p.index)*1.8:0;
          B(-3.4+sw*.3,-4,2.8,4.4,d.pants); B(.6-sw*.3,-4,2.8,4.4,d.pants);
          B(-4.6,-13.2,9.2,9.4,d.shirt); B(-2.2,-12.4,4.4,6.4,rgba(d.shirt,.5));
          B(-6.6,-12.2+sw*.5,2.2,5.2,d.skin); B(4.4,-12.2-sw*.5,2.2,5.2,d.skin);
          B(-4.2,-20.4,8.6,7.8,d.skin); B(-5.0,-22.0,10.0,3.4,d.hair); if(p.facing<0) B(3.2,-20.4,2,4.4,d.hair);
          if(d.hat){ B(-6.4,-23.6,12.8,2.2,'#5D4037'); B(-3.8,-25.6,7.6,2.2,'#6D4C41'); }
          B(p.facing>0?1.4:-2.6,-17.6,1.3,1.7,'#1E1A17');
          const asleep=p.actZh.indexOf('睡')>=0; const nearMe=((p.x-this.px)*(p.x-this.px)+(p.y-this.py)*(p.y-this.py))<75*75;
          const lv=(root.ZhaoxiTownAgentsData&&root.ZhaoxiTownAgentsData.affinityLevel)?root.ZhaoxiTownAgentsData.affinityLevel(p.affinity||0):0;
          const nm=this.t(d.zh,d.en)+(lv>=2?(' '+('♥'.repeat(lv-1))):'')+(p.romance?' ♥': '');
          if(!asleep||nearMe) pill(nm,p.x,by-27,6.4,'rgba(11,31,32,.8)',p.romance?'#FFC2D4':'#FFF4C9',true);
          else T('z z',p.x,by-24,6.2,'rgba(221,232,255,.85)',true);
          const bub=this.agents.activeBubble(p,wall);
          if(bub) pill(this.t(bub.zh,bub.en),p.x,by-38,6.8,'rgba(247,244,236,.95)','#1B2A24');
          if(nh&&nh.id==='agent:'+d.id){ const pulse=.5+.5*Math.sin(time*4); ctx.strokeStyle=`rgba(255,242,122,${.35+.25*pulse})`; ctx.lineWidth=1.6*s; ctx.beginPath(); ctx.ellipse(sx(p.x),sy(p.y),11*s,4*s,0,0,Math.PI*2); ctx.stroke(); }
        }
      }
      // 同房间的其他玩家（人是真人，不是 NPC）：广场上站着，专注中会顶一个沙漏气泡
      (this.peers||[]).forEach((p,i)=>{
        const pp=peerPos(i,p), px2=pp[0], py2=pp[1], bob2=Math.sin(time*3+i*1.7)*0.9, by2=py2-bob2;
        O(px2,py2+2,9,3,'rgba(32,48,32,.27)');
        const sc2=1.24, B2=(dx,dy,bw,bh,c)=>{ctx.fillStyle=c;ctx.fillRect(sx(px2+dx*sc2),sy(by2+dy*sc2),bw*sc2*s,bh*sc2*s);};
        const col=p.source==='app'?'#4A6FA5':'#2F8F83';
        B2(-3.4,-4,2.8,4.4,'#2C3E55'); B2(.6,-4,2.8,4.4,'#2C3E55');
        B2(-4.6,-13.2,9.2,9.4,col); B2(-2.2,-12.4,4.4,6.4,rgba(col,.55));
        B2(-6.6,-12.2,2.2,5.2,'#F0C39B'); B2(4.4,-12.2,2.2,5.2,'#F0C39B');
        B2(-4.2,-20.4,8.6,7.8,'#F5CDA6'); B2(-5.0,-22.0,10.0,3.4,p.source==='app'?'#1E1A17':'#3A2A1C');
        pill((p.name||'同学').slice(0,8)+(p.source==='app'?' 📱':' 🌐'),px2,by2-27,6.6,'rgba(20,45,60,.86)','#DDEEFF',true);
        if(p.focusing) pill('⏳ '+(p.task?String(p.task).slice(0,10):t('专注中','focus')),px2,by2-40,6.2,'rgba(221,242,107,.95)','#14231D',true);
        if(nh&&nh.id==='peer:'+i){ const pulse=.5+.5*Math.sin(time*4); ctx.strokeStyle=`rgba(255,242,122,${.35+.25*pulse})`; ctx.lineWidth=1.6*s; ctx.beginPath(); ctx.ellipse(sx(px2),sy(py2),11*s,4*s,0,0,Math.PI*2); ctx.stroke(); }
      });
    } else {
      // ============ 室内场景（360×240）
      const cfg={workshop:['#5C4632','#C9A77A','#8A5A34'],kiln:['#6B3E2E','#B98B6B','#C4693E'],weaving:['#4A3F63','#C7B8D6','#8A5AA8'],shop:['#244A47','#A8C9C2','#2F7E78'],star:['#1E2A4A','#2E3B63','#3D5DBF'],home:['#4A3A34','#E2C9A8','#B9803F'],cafe_in:['#3B2F28','#D8C3A5','#8A5A34'],canteen_in:['#28352F','#C9D6C6','#7A8F7E']}[this.scene];
      R(0,0,360,240,cfg[0]); R(18,54,324,176,cfg[1]);
      ctx.globalAlpha=.13; for(let i=0;i<=10;i++) R(18+i*29.5,54,1.2,176,'#000'); for(let j=0;j<=5;j++) R(18,54+j*29.5,324,1.2,'#000'); ctx.globalAlpha=1;
      R(18,52,324,4,'rgba(20,35,29,.5)');
      R(156,218,48,14,'#3A2A1C'); R(158,220,44,10,'#E6D3A3'); T(this.t('出口 · 回到小镇','Exit · to town'),180,212,7,'rgba(255,255,255,.8)',true);
      T(this.t(SCENES[this.scene].zh,SCENES[this.scene].en),180,34,15,'#F7F4EC',true);
      T('· '+this.t('点地面走动，靠近后按「互动」','Tap ground to walk, then press Act nearby')+' ·',180,47,6.6,'rgba(255,255,255,.55)');
      if(this.scene==='workshop'){
        R(40,62,92,34,'#B9803F'); R(42,64,88,30,'#E0C08A'); for(let k=0;k<5;k++){R(52+k*16,69,4,15,'#7A7F86');R(49+k*16,66,10,4,'#6B4A2E');} T(this.t('工具墙','Tool wall'),86,107,6.6,'rgba(242,227,196,.9)',false);
        O(180,142,58,8,'rgba(32,48,32,.33)'); R(122,96,116,14,'#8A5A34'); R(122,110,116,34,'#A66A2E'); R(132,116,38,20,'#6B4A2E'); R(184,116,40,8,'#6B4A2E'); R(126,144,8,12,'#5B3A22'); R(226,144,8,12,'#5B3A22'); R(196,102,28,5,'#E8C89A'); R(200,106,24,4,'#D4B07E');
        if(st.running&&!st.paused){ const ph=(time*2.2)%1; for(let k=0;k<5;k++){ const a=k*1.3+time*4; C(178+Math.cos(a)*(8+ph*16),102+Math.sin(a)*(5+ph*12),1.4-ph*.6,k%2?'#FFD86B':'#FF9A4A'); } R(142,86,76,6,'rgba(20,35,29,.67)'); R(142,86,76*Math.max(0,Math.min(1,st.progress||0)),6,st.enforced?'#FF6B4A':'#DDF26B'); T(this.t('开工中','Working')+` ${Math.round((st.progress||0)*100)}%`,180,82,6.4,'#fff',true); }
        else if(!st.running){ R(146,84,68,10,'rgba(20,35,29,.8)'); T(this.t('走到这里按「互动」开工','Come here and press Act'),180,91,6.4,'#DDF26B',true); }
        else { R(146,84,68,10,'rgba(20,35,29,.8)'); T(this.t('已暂停','Paused'),180,91,6.4,'#FFD86B',true); }
        T(this.t('刨床','Workbench'),180,162,7.4,'#3B2A18',true);
        R(262,76,54,10,'#9C6B3C'); R(266,86,48,10,'#B9803F'); R(270,96,42,10,'#A66A2E'); T(this.t('木料','Lumber'),289,114,6.6,'rgba(255,255,255,.75)',false);
      } else if(this.scene==='home'){
        // 窗（能看到外面的天色/天气）
        R(128,60,46,20,'#5B3A22'); R(131,62,40,16, night>0.5?'#1B2A5A': weather==='rain'?'#7E9DB8':'#9ED3F0'); R(143,62,1.6,16,'#5B3A22'); R(157,62,1.6,16,'#5B3A22');
        if(weather==='rain'){ for(let k=0;k<7;k++){ const ry=63+((time*40+k*13)%14); R(133+k*5.4,ry,0.9,3.4,'rgba(220,240,255,.85)'); } }
        if(weather==='snow'){ for(let k=0;k<7;k++){ const sy2=63+((time*16+k*31)%14); C(133+k*5.4,sy2,0.9,'rgba(255,255,255,.9)'); } }
        if(night>0.5){ C(160,66,2.2,'#FFF2C9'); }
        // 床
        O(82,122,40,6,'rgba(32,48,32,.3)'); R(48,78,70,10,'#7A5230'); R(48,88,70,34,'#C7D8F0'); R(48,88,70,9,'#EDF2FB'); R(56,90,22,12,'#FFFFFF'); R(48,100,70,22,'#8FA8D8'); R(48,100,70,3,'#B9CBEA'); R(110,70,6,52,'#7A5230');
        T(this.t('床','Bed'),82,132,6.4,'rgba(255,255,255,.75)',false);
        // 厨房台面：灶 + 锅 + 调料 + 挂勺
        R(168,92,108,10,'#D9CDBB'); R(170,102,104,20,'#B9803F'); R(186,96,26,8,'#3A3A3E'); R(190,84,18,12,'#8E9AA3'); R(193,80,12,5,'#6E7A83'); C(199,78,2.6,'rgba(255,255,255,.5)');
        const steam=(time*0.9)%1; if(this.scene==='home'){ C(199+Math.sin(time*2)*3,76-steam*14,2.4-steam*1.4,`rgba(255,255,255,${0.55*(1-steam)})`); C(203-Math.sin(time*2.6)*2,74-steam*12,2-steam*1.2,`rgba(255,255,255,${0.42*(1-steam)})`); }
        R(222,86,7,14,'#E8E2D2'); R(232,88,6,12,'#B84A3A'); R(242,90,6,10,'#3F8F4A'); R(252,86,8,14,'#E0B04A'); R(244,72,22,3,'#8A5A34'); R(247,72,2,8,'#B0B7BE'); R(254,72,2,9,'#B0B7BE'); R(260,72,2,7,'#B0B7BE');
        T(this.t('灶台 · 做菜','Stove · cook'),222,132,6.6,'rgba(255,255,255,.85)',true);
        // 餐桌 + 凳子
        O(183,176,32,5,'rgba(32,48,32,.28)'); R(158,152,50,6,'#B9803F'); R(162,158,4,14,'#8A5A34'); R(200,158,4,14,'#8A5A34'); C(176,150,5,'#F2EFE0'); R(183,148,12,5,'#E8A31C'); R(216,164,12,5,'#9C6B3C'); R(217,169,2.6,9,'#6B4A2E'); R(225,169,2.6,9,'#6B4A2E'); R(132,164,12,5,'#9C6B3C'); R(133,169,2.6,9,'#6B4A2E'); R(141,169,2.6,9,'#6B4A2E');
        T(this.t('饭桌','Table'),183,192,6.4,'rgba(255,255,255,.75)',true);
        // 书桌 + 台灯 + 相框（爸妈）+ 手机
        R(286,104,46,26,'#9C6B3C'); R(288,106,42,22,'#B9803F'); R(290,118,2.6,14,'#6B4A2E'); R(326,118,2.6,14,'#6B4A2E'); R(292,90,14,12,'#5B3A22'); R(294,92,10,8,'#F5E6C8'); C(297,95,1.4,'#C4693E'); C(301,95,1.4,'#C4693E'); R(297,97,4,1.4,'#C4693E');
        R(318,86,3,18,'#5B6B73'); R(313,80,13,8,'#E8A31C'); R(320,98,10,5,'#2C3E50'); T(this.t('书桌','Desk'),308,142,6.4,'rgba(255,255,255,.75)',true);
        // 书架
        R(36,88,8,36,'#8A5A34'); for(let k=0;k<5;k++) R(38,88+k*7.2,5,5.4,['#C4693E','#2F8F7A','#6C63FF','#E89A1C','#D65DB1'][k]);
        T(this.t('书架','Shelf'),40,132,5.6,'rgba(255,255,255,.65)',true);
      } else if(this.scene==='cafe_in'){
        // 吧台 + 咖啡机 + 杯架 + 吊灯
        O(112,140,46,8,'rgba(20,35,29,.3)'); R(64,104,96,12,'#9C6B3C'); R(64,116,96,24,'#6B4A2E'); R(78,88,26,16,'#3A3A3E'); R(82,84,16,6,'#8E9AA3'); R(116,90,12,10,'#B9803F'); C(102,78,2.2,'rgba(255,255,255,.4)');
        for(let k=0;k<4;k++){ R(66+k*23,118,12,10,'#4A4F55'); C(72+k*23,124,3,'#F2EFE0'); }
        T(this.t('吧台','Counter'),108,148,6.6,'rgba(255,255,255,.82)',true);
        // 窗边圆桌 + 椅
        O(252,150,30,7,'rgba(20,35,29,.28)'); R(246,130,12,20,'#C98F5A'); C(252,126,10,'#FFF3E0'); R(276,138,4,22,'#8A5A34'); R(224,138,4,22,'#8A5A34');
        T(this.t('窗边桌','Window table'),252,166,6.4,'rgba(255,255,255,.75)',true);
        // 窗
        R(214,60,92,44,'#5B3A22'); R(218,64,84,36, night>0.5?'#1B2A5A': weather==='rain'?'#7E9DB8':'#9ED3F0'); R(258,64,2,36,'#5B3A22');
        for(let k=0;k<3;k++){ R(226+k*24,72,6,22,'rgba(255,255,255,.35)'); }
        T(this.t('窗','Window'),260,112,6,'rgba(255,255,255,.7)',false);
        // 吊灯
        [86,180,278].forEach((lx,k)=>{ R(lx-1,58,2,16,'#2B2118'); C(lx,76,6,'#FFD98A'); C(lx,76,3,'#FFF3D0'); });
      } else if(this.scene==='canteen_in'){
        // 打饭窗口
        R(62,92,104,12,'#D9CDBB'); R(62,104,104,26,'#9AA88F'); R(62,84,104,10,'#E8A31C'); T(this.t('打饭窗口','Serving counter'),114,140,6.4,'rgba(255,255,255,.85)',true);
        for(let k=0;k<4;k++){ R(70+k*24,86,18,8,'#C8CDD2'); C(79+k*24,90,3.4,['#E2705A','#7CC36B','#E8B44A','#C58B5A'][k]); }
        // 餐桌
        [[244,132],[286,132]].forEach(([tx,ty])=>{ O(tx,ty+18,22,6,'rgba(20,35,29,.28)'); R(tx-20,ty,40,7,'#C98F5A'); R(tx-16,ty+7,4,14,'#8A5A34'); R(tx+12,ty+7,4,14,'#8A5A34'); C(tx-4,ty-1,5,'#F2EFE0'); R(tx+2,ty-2,9,3,'#E8A31C'); });
        T(this.t('餐桌','Tables'),266,186,6.4,'rgba(255,255,255,.75)',true);
        // 菜单牌
        R(196,58,86,26,'#2B3A33'); R(200,62,78,18,'#3E5148'); for(let k=0;k<3;k++) R(206,66+k*5,66,2,'rgba(255,255,255,.5)');
        T(this.t('今日菜单','Today\'s menu'),239,96,5.8,'rgba(255,255,255,.75)',false);
      } else if(this.scene==='kiln'){
        O(112,150,48,9,'rgba(32,48,32,.33)'); R(68,92,88,60,'#B5643C'); R(76,84,72,12,'#8A4A2E'); R(92,112,40,28,'#2A1A12'); R(98,118,28,18,'#FF9A4A'); const fl=.5+.5*Math.sin(time*5); O(112,128,9+fl*2,6+fl*2,'#FFD86B'); T(this.t('窑炉','Kiln'),112,162,7.4,'rgba(255,255,255,.9)',true);
        R(214,72,92,8,'#9C6B3C'); R(214,104,92,8,'#9C6B3C'); R(214,62,4,58,'#7A5230'); R(302,62,4,58,'#7A5230'); ['#C4693E','#A45A3A','#6C63FF','#2F8F83'].forEach((c,k)=>{const px2=228+k*21; O(px2,101,6,3,c); R(px2-5,88,10,13,c); R(px2-3,85,6,3,c);}); T(this.t('陶器架','Pottery shelf'),260,124,6.6,'rgba(255,255,255,.75)',false);
        C(180,180,13,'#8A6A55'); C(180,180,8,'#C7A27E'); C(180,180,4,'#A87A55'); T(this.t('拉坯机',"Potter's wheel"),180,202,6.6,'rgba(255,255,255,.7)',false);
      } else if(this.scene==='weaving'){
        O(118,150,46,8,'rgba(32,48,32,.33)'); R(76,86,6,62,'#7A5230'); R(156,86,6,62,'#7A5230'); R(76,84,86,6,'#9C6B3C'); for(let k=0;k<10;k++) R(86+k*7,92,1.6,46,k%2?'rgba(214,93,177,.75)':'#E8DCC4'); for(let k=0;k<6;k++) R(82,100+k*8,74,1.5,'rgba(255,255,255,.4)'); R(100,100+(time*16)%36,34,3,'#9C6B3C'); T(this.t('织机','Loom'),118,162,7.4,'rgba(255,255,255,.9)',true);
        ['#2F6FED','#D65DB1','#E89A1C'].forEach((c,k)=>{const cx=232+k*26; O(cx,124,12,5,'rgba(32,48,32,.33)'); R(cx-11,98,22,24,'#5B4A3A'); O(cx,98,11,4.5,c);}); T(this.t('染料缸','Dye vats'),258,134,6.6,'rgba(255,255,255,.75)',false);
        R(72,176,34,10,'#D65DB1'); R(72,186,34,10,'#7C5CBF'); R(72,196,34,10,'#3FB8C4');
      } else if(this.scene==='shop'){
        O(112,154,46,8,'rgba(32,48,32,.33)'); R(64,104,96,40,'#6B4A2E'); R(64,100,96,8,'#9C6B3C'); R(76,112,26,18,'#2A1A12'); R(108,112,46,14,'#2A1A12'); R(121,85,8,8,'#2F8F83'); R(122,76,6.5,6.5,'#F5CDA6'); R(121,74.5,8.5,2.6,'#2A1F1A'); T(this.t('柜台 · 老板','Counter · shopkeeper'),112,162,7,'rgba(255,255,255,.88)',false);
        R(214,72,92,8,'#9C6B3C'); R(214,104,92,8,'#9C6B3C'); R(214,62,4,58,'#7A5230'); R(302,62,4,58,'#7A5230'); CRAFTS.filter(c=>ow.has(c.id)).slice(0,4).forEach((c,k)=>{const ix=226+k*22; R(ix,88,14,14,c.hex); R(ix+3,85,8,3,c.hex);}); T(this.t('已摆出的器物','Items on display'),260,124,6.6,'rgba(255,255,255,.75)',false);
      } else {
        O(116,158,44,8,'rgba(32,48,32,.33)'); R(108,130,8,26,'#5B6B73'); R(86,146,52,4,'#5B6B73'); R(128,96,12,46,'#2C3E50'); R(124,88,20,14,'#3D5DBF'); R(140,92,8,8,'#9DB4FF'); T(this.t('望远镜','Telescope'),116,164,7.4,'rgba(255,255,255,.9)',true);
        R(214,86,92,44,'#5B4A3A'); R(218,90,84,36,'#0E1A36'); for(let k=0;k<9;k++){const sxx=226+(k*37%72), syy=96+(k*17%26); C(sxx,syy,1.2+(k%2)*.6,`rgba(255,242,184,${.55+.45*Math.sin(time*2+k)})`);} T(this.t('星图桌','Star chart table'),260,140,6.6,'rgba(255,255,255,.75)',false);
      }
      // 室内也跟随真实夜晚：越晚越暗，台灯/月光提亮局部
      if(night>0.05){
        const na=night*0.5;
        ctx.fillStyle=`rgba(14,20,52,${na})`; ctx.fillRect(sx(0),sy(0),360*s,240*s);
        const lg=ctx.createRadialGradient(sx(180),sy(130),4*s,sx(180),sy(130),130*s); lg.addColorStop(0,`rgba(255,224,150,${0.22*night})`); lg.addColorStop(1,'rgba(255,224,150,0)'); ctx.fillStyle=lg; ctx.fillRect(sx(0),sy(0),360*s,240*s);
      }
    }
    // player
    const cx=this.px, cy=this.py, bob=this.moving?Math.abs(Math.sin(time*11))*1.4:0, by=cy-bob;
    O(cx,cy+2,9,3,'rgba(32,48,32,.27)');
    const sc=1.32, B=(x,y,w,h,c)=>{ctx.fillStyle=c;ctx.fillRect(sx(cx+x*sc),sy(by+y*sc),w*sc*s,h*sc*s);};
    const sw=this.moving?Math.sin(time*11)*1.8:0;
    B(-3.4+sw*.3,-4,2.8,4.4,'#2C3E55'); B(.6-sw*.3,-4,2.8,4.4,'#3A5273');
    B(-4.6,-13.2,9.2,9.4,st.enforced?'#FF6B4A':'#2F8F83'); B(-2.2,-12.4,4.4,6.4,'#E9DFC4');
    B(-6.6,-12.2+sw*.5,2.2,5.2,'#F0C39B'); B(4.4,-12.2-sw*.5,2.2,5.2,'#F0C39B');
    B(-4.2,-20.4,8.6,7.8,'#F5CDA6'); B(-5.2,-22.4,10.4,3.6,'#2A1F1A'); B(3.2,-20.4,2,4.4,'#2A1F1A');
    B(this.facing>0?1.5:-2.6,-17.8,1.3,1.8,'#1E1A17');
    if(st.running){ const bw=24*sc*s, bx=sx(cx)-bw/2, by2=sy(by-28); ctx.fillStyle='rgba(20,35,29,.8)'; ctx.fillRect(bx,by2,bw,3.2*s); ctx.fillStyle=st.enforced?'#FF6B4A':'#DDF26B'; ctx.fillRect(bx,by2,bw*Math.max(0,Math.min(1,st.progress||0)),3.2*s); T(this.t(st.paused?'已暂停':'专注中',st.paused?'Paused':'Focus'),cx,by-31,6.4,st.paused?'#FFD86B':'#FFF27A',true); }
    ctx.restore();
    // vignette
    if(isTown){ const g=ctx.createLinearGradient(0,sy(0),0,sy(H)); g.addColorStop(0,'rgba(16,32,32,.09)'); g.addColorStop(.5,'rgba(0,0,0,0)'); g.addColorStop(1,'rgba(255,216,107,.05)'); ctx.fillStyle=g; ctx.fillRect(sx(0),sy(0),W*s,H*s); }
    else { const g=ctx.createLinearGradient(0,oy,0,oy+240*s); g.addColorStop(0,'rgba(16,32,32,.13)'); g.addColorStop(.5,'rgba(0,0,0,0)'); g.addColorStop(1,'rgba(255,216,107,.05)'); ctx.fillStyle=g; ctx.fillRect(ox,oy,360*s,240*s); }
  }
  // 点击坐标（世界坐标）→ 只走路
  tapAt(clientX,clientY){
    const cv=this.canvas; if(!cv) return; const r=cv.getBoundingClientRect(); const dpr=this.dpr;
    const px=(clientX-r.left)*dpr, py=(clientY-r.top)*dpr;
    const s=Math.min(cv.width/360,cv.height/240); const viewW=cv.width/s, viewH=cv.height/s;
    let wx,wy;
    if(this.scene==='town'){ const c=townCamera(this.px,this.py,viewW,viewH); wx=px/s+c[0]; wy=py/s+c[1]; }
    else { const ox=(cv.width-360*s)/2, oy=(cv.height-240*s)/2; wx=(px-ox)/s; wy=(py-oy)/s; }
    this.tap(wx,wy);
  }
}
Town.SCENES=SCENES; Town.CRAFTS=CRAFTS; Town.TIERS=TIERS; Town.TIER_MIN=TIER_MIN; Town.SPOTS=root.ZhaoxiTownAgentsData?root.ZhaoxiTownAgentsData.SPOTS:[];
Town.sunTimes=sunTimes; Town.lightAt=lightAt; Town.nightness=nightness; Town.W=W; Town.H=H;
Town.SKINS=SKINS; Town.SKIN_IDS=SKIN_IDS;
function peerPos(i,p){ if(p&&Number.isFinite(+p.x)&&Number.isFinite(+p.y)){ const x=Math.max(30,Math.min(570,+p.x)), y=Math.max(130,Math.min(340,+p.y)); return [x,y]; } const col=i%3, row=Math.floor(i/3); return [286+col*24+(row? -8:0), 186+row*16]; }
const TOWN_SPOT_MAP=(root.ZhaoxiTownAgentsData&&root.ZhaoxiTownAgentsData.SPOTS)||[];
function spotZh(id){ const s=TOWN_SPOT_MAP.find(x=>x.id===id); return s?s.zh:id; }
function spotEn(id){ const s=TOWN_SPOT_MAP.find(x=>x.id===id); return s?s.en:id; }
root.ZhaoxiTownData={SCENES,CRAFTS,TIERS,TIER_MIN,TOWN_SPOTS,SKINS,SKIN_IDS};
root.ZhaoxiTown=Town;
})(typeof window!=='undefined'?window:globalThis);
