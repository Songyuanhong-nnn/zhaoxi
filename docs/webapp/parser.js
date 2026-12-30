/* 朝夕 · 轻量中文任务拆解（跨端版，规则与 Android v1.2 对齐）
   拆解顺序：分句/并句 → 日期 → 类型 → 时间/截止 → 标题清洗 → 分 section。
   纯本地规则，不联网。 */
(function(root){
'use strict';
let LEX=null;
try{
  if(typeof module!=='undefined'&&module.exports&&typeof require==='function'){ LEX=require('./lexicon.js'); }
}catch(e){}
if(!LEX && typeof window!=='undefined') LEX=window.ZhaoxiLexicon||null;
/** 词库命中：学科 / 地点 / 文档 / 活动 / 动词；没有词库时退化为空数组。 */
function lexHits(text,cat){
  if(!LEX) return [];
  const all=LEX.find(String(text||''));
  return cat?all.filter(x=>x.cat===cat):all;
}
const pad=n=>String(n).padStart(2,'0');
const iso=d=>`${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())}`;
function parseIso(s){const [y,m,d]=s.split('-').map(Number);return new Date(y,m-1,d);}
function addDays(d,n){const x=new Date(d.getFullYear(),d.getMonth(),d.getDate());x.setDate(x.getDate()+n);return x;}
function weekdayMon0(d){return (d.getDay()+6)%7;} // 周一=0..周日=6
function startOfWeek(d){return addDays(d,-weekdayMon0(d));}
function sameDay(a,b){return iso(a)===iso(b);}

const CN_NUM='零〇一二两三四五六七八九十百';
const CN_DIGIT={'零':0,'〇':0,'一':1,'二':2,'两':2,'三':3,'四':4,'五':5,'六':6,'七':7,'八':8,'九':9};
function cnToInt(s){
  if(/^\d+$/.test(s)) return parseInt(s,10);
  if(s==='十') return 10;
  let total=0,cur=0;
  for(const ch of s){
    if(ch in CN_DIGIT) cur=CN_DIGIT[ch];
    else if(ch==='十'){ if(cur===0) cur=1; total+=cur*10; cur=0; }
    else if(ch==='百'){ if(cur===0) cur=1; total+=cur*100; cur=0; }
    else return NaN;
  }
  return total+cur;
}
function normalizeNumbers(text){
  let s=text.replace(/半小时/g,'30分钟').replace(/一个半小时/g,'90分钟').replace(/半个小时/g,'30分钟');
  s=s.replace(new RegExp(`[${CN_NUM}]+(?=点|时|分钟|小时|月|日|号|周|星期|节课)`,'g'),m=>{const n=cnToInt(m);return Number.isFinite(n)?String(n):m;});
  return s;
}

// ---------------- 日期 ----------------
const DATE_RELS=[['大大后天',4],['大后天',3],['后天',2],['明天',1],['明日',1],['今天',0],['今日',0],['今晚',0],['昨天',-1]];
const CN_WEEK={'一':1,'二':2,'三':3,'四':4,'五':5,'六':6,'日':7,'天':7};
function dateCandidates(text,today,relShift){
  relShift=relShift||0;
  const out=[];
  const add=(date,phrase,index)=>{ if(date) out.push({date,phrase,index}); };
  const tryRe=(re,fn)=>{ let m; while((m=re.exec(text))!==null){ fn(m); if(m.index===re.lastIndex) re.lastIndex++; } };
  // 相对天
  for(const [w,off] of DATE_RELS){
    let idx=text.indexOf(w);
    while(idx>=0){ add(addDays(today,off>0?off+relShift:off),w,idx); idx=text.indexOf(w,idx+w.length); }
  }
  // 周几 / 这周天 / 下周三
  tryRe(/(下下|下|这|本)?(?:个)?(?:周|星期|礼拜)([一二三四五六日天])/g, m=>{
    const prefix=m[1]||''; const wd=CN_WEEK[m[2]]; // 1..7
    let monday=startOfWeek(today);
    if(prefix==='下') monday=addDays(monday,7);
    else if(prefix==='下下') monday=addDays(monday,14);
    let target=addDays(monday,wd-1);
    if(!prefix && target<today) target=addDays(target,7);
    add(target,m[0],m.index);
  });
  tryRe(/(这|本|下)?周末/g, m=>{
    let monday=startOfWeek(today);
    if(m[1]==='下') monday=addDays(monday,7);
    add(addDays(monday,5),m[0],m.index);
  });
  // 单独的「下周 / 这周 / 本周」（不带周几）：下周取周一，这周/本周取今天
  tryRe(/(下下|下|这|本)(?:个)?(?:周|星期|礼拜)/g, m=>{
    const prefix=m[1];
    if(prefix==='这'||prefix==='本'){ add(today,m[0],m.index); return; }
    let monday=startOfWeek(today); monday=addDays(monday, prefix==='下下'?14:7);
    add(monday,m[0],m.index);
  });
  // 完整日期 2026年12月25日
  tryRe(/(\d{4})年(\d{1,2})月(\d{1,2})[日号]/g, m=>add(new Date(+m[1],+m[2]-1,+m[3]),m[0],m.index));
  // 月日
  tryRe(/(\d{1,2})月(\d{1,2})[日号]/g, m=>{
    let y=today.getFullYear(); let d=new Date(y,+m[1]-1,+m[2]);
    if(d<today){ d=new Date(y+1,+m[1]-1,+m[2]); }
    add(d,m[0],m.index);
  });
  // 12月25号 / 25号（不带月）
  tryRe(/(?:^|[^\d])(\d{1,2})[日号]/g, m=>{
    const day=+m[1]; if(day<1||day>31) return;
    let d=new Date(today.getFullYear(),today.getMonth(),day);
    if(d<today) d=new Date(today.getFullYear(),today.getMonth()+1,day);
    add(d,m[0].replace(/^[^\d]/,''),m.index+(/^\d/.test(m[0])?0:1));
  });
  // 指定月份：11月底 / 10月初 / 11月下旬（过去则顺延到明年）
  tryRe(/(\d{1,2})月(初|底|末|上旬|中旬|下旬)/g, m=>{
    const mo=+m[1]; if(mo<1||mo>12) return;
    const kind=m[2];
    const day = (kind==='初'||kind==='上旬')?1 : kind==='中旬'?15 : 0;
    const mk=(y)=> day===0 ? new Date(y,mo,0) : new Date(y,mo-1,day);
    let d=mk(today.getFullYear());
    if(d<today) d=mk(today.getFullYear()+1);
    add(d,m[0],m.index);
  });
  // 月底 / 月初 / 下个月X号
  tryRe(/(下个?月)?(初|底)/g, m=>{
    const base=m[1]?new Date(today.getFullYear(),today.getMonth()+1,1):new Date(today.getFullYear(),today.getMonth(),1);
    const d=m[2]==='初'?base:new Date(base.getFullYear(),base.getMonth()+1,0);
    add(d,m[0],m.index);
  });
  return out;
}
function parseDate(text,today,relShift){
  const list=dateCandidates(text,today,relShift);
  if(!list.length) return null;
  list.sort((a,b)=> a.index-b.index || b.phrase.length-a.phrase.length);
  return list[0];
}
function isPureDate(frag,today){
  let rest=frag.trim();
  const dm=parseDate(rest,today,0);
  if(!dm) return false;
  rest=rest.replace(dm.phrase,'').replace(/的话/g,'').replace(/[，,、\s。！!？?；;：:呀啊呢吧嘛哦哈]+/g,'');
  return rest.length===0;
}

// ---------------- 类型 ----------------
const EXAM_KW=['考试','测验','小测','期中','期末考','期末','期末测','月考','模考','补考','缓考','重考','体测','四六级','四级','六级','专四','专八','专业四级','专业八级','考研','初试','复试','雅思','托福','GRE','教资','教师资格证','计算机二级','普通话测试','普通话','竞赛','初赛','复赛','决赛','笔试','机考','口试','随堂考'];
const MEETING_KW=['会议','开会','组会','例会','班会','报告会','评审会','研讨会','讨论班','答辩会','答辩','面试','讲座','分享会','团会','党支部会','党委会','员工大会','早会','碰头会','茶话会','动员会','座谈会','培训会','闭门会'];
const HOMEWORK_KW=['作业','习题','练习','试卷','论文','报告','综述','笔记','复习','预习','背单词','单词','刷题','阅读','读书','实验报告','实验课','实验预习','课程','网课','慕课','课件','PPT','毕设','开题','文献','编程','代码','算法题','听力','作文','翻译','背诵','默写','错题','课本','教材','章节','自习','学习','课程论文','读书笔记'];
const TASK_KW=['购买','买','取快递','快递','缴费','交费','报名','预约','挂号','打卡','整理','打扫','清洗','充','续费','办证','证明','盖章','签字','打印','复印','拍照','体检','疫苗','核酸','献血','接人','送人','退货','换货','修理','安装','备份','提交材料','材料','联系','告知','提醒','确认','核对','统计','汇总','填表','填写','申请','登记','注册','选课','退课','交表','报名表','组队','搬','寄','还书','借书','领','拿','取'];
// v2.3：生活类事件类型（旅游 / 聚餐 / 看电影 / 健身 / 购物 / 看病 / 纪念日 / 搬家维修 / 做饭烘焙 / 宠物 / 约会社交 / 通勤接送）
const TRIP_KW=['旅游','旅行','出游','自驾','爬山','徒步','露营','野餐','景区','航班','机票','高铁','动车','火车票','酒店','民宿','景点','行程','出门玩','出去玩'];
const MEAL_KW=['聚餐','吃饭','饭局','早茶','喝茶','下午茶','夜宵','约饭','火锅','烧烤','宴会','酒席','生日餐','团建餐','撸串'];
const MOVIE_KW=['电影','看电影','影院','首映','话剧','演出','演唱会','音乐会','看展','展览','追剧','livehouse'];
const FITNESS_KW=['健身','跑步','晨跑','夜跑','游泳','瑜伽','篮球','足球','羽毛球','乒乓球','网球','骑行','锻炼','撸铁','健身房','运动'];
const SHOPPING_KW=['购物','逛街','买衣服','逛超市','超市','商场','网购','下单','囤货','采购','买礼物','血拼','买菜'];
const MEDICAL_KW=['看病','就医','复诊','拿药','开药','看医生','牙医','洗牙','拔牙','取报告','复查','挂号','医院','门诊','体检','打针','输液','配眼镜'];
const ANNIV_KW=['纪念日','生日','周年','纪念','婚礼','订婚','满月','节日','跨年','情人节','圣诞节','新年'];
const MOVE_KW=['搬家','维修','修水管','修电脑','换灯泡','组装','装修','大扫除','退房','入住','安装家具','修理','疏通','换锁'];
const COOK_KW=['做饭','烘焙','烤蛋糕','做菜','包饺子','煮饭','下厨','做甜品','炖汤','做蛋糕','烤面包','炒菜'];
const PET_KW=['宠物','遛狗','喂猫','铲屎','兽医','洗澡美容','打疫苗'];
const DATE_KW=['约会','见面','相亲','表白','聚会','KTV','桌游','剧本杀','酒吧','泡吧','串门','拜访'];
const COMMUTE_KW=['接送','通勤','赶车','赶飞机','赶高铁','接机','送机','接站','送站','坐车去','打车去','开车去','坐地铁'];
const EVENT_TYPES=[
  ['trip',TRIP_KW,2.6],['meal',MEAL_KW,2.6],['movie',MOVIE_KW,2.6],['fitness',FITNESS_KW,2.4],
  ['shopping',SHOPPING_KW,2.4],['medical',MEDICAL_KW,2.6],['anniversary',ANNIV_KW,2.6],
  ['move',MOVE_KW,2.6],['cook',COOK_KW,2.6],['pet',PET_KW,2.6],['date',DATE_KW,2.6],['commute',COMMUTE_KW,2.6]
];
function dedupeHits(text,kws){ const hits=[]; for(const k of kws){ if(text.includes(k) && !hits.some(h=>h.includes(k)||k.includes(h))) hits.push(k); } return hits; }
function classify(text){
  const ex=dedupeHits(text,EXAM_KW), mt=dedupeHits(text,MEETING_KW), hw=dedupeHits(text,HOMEWORK_KW), tk=dedupeHits(text,TASK_KW);
  if(/[\d点分周星期上下晚晨早]\s*考(?!虑|察|古|证|研)/.test(text) && !ex.length) ex.push('考');
  const lxSubj=lexHits(text,'subject').map(x=>x.w), lxDoc=lexHits(text,'doc').map(x=>x.w), lxPlace=lexHits(text,'place').map(x=>x.w);
  const hwAll=[...new Set(hw.concat(lxSubj,lxDoc))];
  const tkAll=[...new Set(tk.concat(lxPlace))];
  const scores=[];
  if(ex.length) scores.push(['exam',ex,3.5]);
  if(mt.length) scores.push(['meeting',mt,3.2]);
  if(hwAll.length) scores.push(['homework',hwAll,3.0]);
  for(const et of EVENT_TYPES){ const h=dedupeHits(text,et[1]); if(h.length) scores.push([et[0],h,et[2]]); }
  if(tkAll.length) scores.push(['task',tkAll,1.5]);
  scores.sort((a,b)=> (b[1].length*b[2])-(a[1].length*a[2]));
  const best=scores[0];
  if(best&&best[1].length) return { type: best[0], hits: best[1] };
  return { type: 'task', hits: [] };
}
const FILLER_RE=/^(?:(?:今天|昨天|明天|最近|现在|我|真的|实在|有点|好|很|太|比较|特别|快|还挺|挺)*)(?:累|困|忙|烦|开心|难过|无聊|饿|渴|舒服|辛苦|不错|还行|一般|算了|不用了|没事|好的|谢谢|晚安|早安|嗯|哦|行|可以)(?:了|啊|呀|吧|呢|啦|的)*$/;
function looksLikeTask(text){
  if(FILLER_RE.test(text.trim())) return false;
  // 词库：出现学科 / 地点 / 文档 / 活动，即使没有「作业/考试」这类类型词，也算一件事
  const lx=lexHits(text);
  if(lx.some(x=>x.cat==='subject'||x.cat==='place'||x.cat==='doc'||x.cat==='activity')) return true;
  const all=[...EXAM_KW,...MEETING_KW,...HOMEWORK_KW,...TASK_KW,...TRIP_KW,...MEAL_KW,...MOVIE_KW,...FITNESS_KW,...SHOPPING_KW,...MEDICAL_KW,...ANNIV_KW,...MOVE_KW,...COOK_KW,...PET_KW,...DATE_KW,...COMMUTE_KW];
  if(all.some(k=>text.includes(k))) return true;
  if(/(要|需要|得|必须|记得|别忘|提醒我|帮我|请在|打算|计划|准备)/.test(text)) return true;
  if(/(考(?!虑|察|古|证)|开会|面试|答辩|测验|小测|比赛|大赛|演出|提交|上交|写完|做完|复习|报名|去看|去吃|去玩|约)/.test(text)) return true;
  if(/^(去|来|给|帮|把|将)/.test(text)) return true;
  if(/(买|取|送|带|寄|取回|准备)(?=[\u4e00-\u9fa5]{2,})/.test(text)) return true;
  return false;
}

// ---------------- 时间 ----------------
const PERIOD={ '凌晨':'early','早上':'am','上午':'am','中午':'noon','下午':'pm','傍晚':'pm','晚上':'night','今晚':'night','夜里':'night','晚间':'night' };
function adjustHour(h,p){
  if(p==='early') return h<=5?h:h;
  if(p==='pm'||p==='night'){ if(h===12) return 12; return h<12?h+12:h; }
  if(p==='noon'){ if(h<6) return h+12; return h; }
  return h;
}
const DURATION_RE=/(?:为时|持续|历时|时长|用时|大概|大约)?\s*(\d+(?:\.\d+)?)\s*(?:个)?(?:小时|钟头|h)(?:\s*(\d+)\s*(?:分钟|分|min)?)?|(?:为时|持续|历时|时长|用时|大概|大约)?\s*(\d+)\s*(?:分钟|min)(?:左右|上下)?/;
// 多日 / 多周时长：持续7天 / 一个星期之内 / 两周左右（不匹配「周五」这类星期）
const MULTI_DAY_RE=/(?:持续|为时|历时|时长|用时|一共|共|大约|大概|差不多)?\s*(\d+(?:\.\d+)?|[一二两三四五六七八九十]+)\s*天(?:之内|以内|内|左右|的时间)?/g;
const MULTI_WEEK_RE=/(?:持续|为时|历时|时长|用时|一共|共|大约|大概|差不多)?\s*(\d+(?:\.\d+)?|[一二两三四五六七八九十]+)\s*个?\s*(?:星期|礼拜|周)(?!\s*[一二三四五六日天])(?:之内|以内|内|左右|期间)?/g;
function parseDuration(text){
  // 1) 周 / 天（持续 7 天、一个星期之内、两周）
  let best=null;
  let mm; MULTI_WEEK_RE.lastIndex=0;
  while((mm=MULTI_WEEK_RE.exec(text))!==null){
    const n=cnToInt(mm[1]); if(!(n>0)) continue;
    if(!best || mm.index<best.index || (mm.index===best.index && mm[0].length>best.phrase.length)) best={minutes:Math.round(n*7*1440), phrase:mm[0], index:mm.index};
  }
  // 「一个星期」里的「一」前面没有「持续」，上面的正则也能命中；但「每周/上周」无数字，不会误伤
  MULTI_DAY_RE.lastIndex=0;
  while((mm=MULTI_DAY_RE.exec(text))!==null){
    // 避免把「每天」「今天」「明天」里的「天」当成天数：必须前面有数字/中文数字，正则已保证
    const n=cnToInt(mm[1]); if(!(n>0)) continue;
    if(!best || mm.index<best.index || (mm.index===best.index && mm[0].length>best.phrase.length)) best={minutes:Math.round(n*1440), phrase:mm[0], index:mm.index};
  }
  if(best) return {minutes:best.minutes, phrase:best.phrase};

  const m=DURATION_RE.exec(text);
  const dy=/(?:旅游|旅行|出游|出差|玩|住|待|持续|为时|历时)\s*([0-9一二两三四五六七八九十]+)\s*天(?:的)?|([0-9一二两三四五六七八九十]+)\s*天(?:的)?\s*$/.exec(text);
  if(dy){
    const n=cnToInt(dy[1]||dy[2]||'0')*1440;
    if(n>0 && (!m || (dy.index||0)>(m.index||0))) return {minutes:n, phrase:dy[0]};
  }
  if(!m) return null;
  if(m[1]!==undefined){ let mins=Math.round(parseFloat(m[1])*60); if(m[2]!==undefined) mins+=parseInt(m[2],10); return {minutes:mins, phrase:m[0]}; }
  if(m[3]!==undefined) return {minutes:parseInt(m[3],10), phrase:m[0]};
  return null;
}
function parseTimeRange(text){
  const re=/(凌晨|早上|上午|中午|下午|傍晚|晚上|今晚|夜里)?\s*的?\s*(\d{1,2})\s*(?:点|时)(?:\s*(\d{1,2})\s*分?|\s*半)?\s*(?:~|～|-|—|–|到|至)\s*(凌晨|早上|上午|中午|下午|傍晚|晚上|今晚|夜里)?\s*的?\s*(\d{1,2})\s*(?:点|时)(?:\s*(\d{1,2})\s*分?|\s*半)?/;
  const m=re.exec(text); if(!m) return null;
  let p1=PERIOD[m[1]||'']||null, p2=PERIOD[m[4]||'']||p1;
  // 整句里只有前面提过时段（如「明天晚上…，8点~9点」）：沿用最近的时段词
  if(!p1 && !m[4]){
    const before=text.slice(0,m.index);
    const ctx=/(凌晨|早上|上午|中午|下午|傍晚|晚上|今晚|夜里|晚间)(?!.*(?:凌晨|早上|上午|中午|下午|傍晚|晚上|今晚|夜里|晚间))/.exec(before);
    if(ctx){ p1=PERIOD[ctx[1]]; p2=p1; }
  }
  let sh=adjustHour(+m[2],p1); let sm=m[3]!==undefined?+m[3]:(/半/.test(m[0].slice(0,m[0].indexOf('~')))?30:0);
  let eh=adjustHour(+m[5],p2); let em=m[6]!==undefined?+m[6]:(/半/.test(m[0].slice(m[0].indexOf('~')))?30:0);
  if(eh<sh || (eh===sh && em<=sm)) eh+=12;
  if(sh>23) sh-=12; if(eh>23) eh=0;
  if(sh<0||sh>23||eh<0||eh>23||sm>59||em>59) return null;
  return { start:`${pad(sh)}:${pad(sm)}`, end:`${pad(eh)}:${pad(em)}`, phrase:m[0] };
}
function parseClock(text,deadline){
  const re=/(凌晨|早上|上午|中午|下午|傍晚|晚上|今晚|夜里)?\s*的?\s*(\d{1,2})\s*(?:点|时)(?:\s*(\d{1,2})\s*分?|\s*半|\s*一刻)?/;
  const m=re.exec(text); if(!m) return null;
  const p=PERIOD[m[1]||'']||null; let h=+m[2]; const rawH=h;
  let min=m[3]!==undefined?+m[3]:(/\s半/.test(m[0])?30:(/\s一刻/.test(m[0])?15:0));
  if(rawH<0||rawH>24||min<0||min>59) return null;
  const nightHint=/今晚|晚上|夜里|晚间/.test(text);
  if(rawH===24) h=0;
  else if(rawH===12 && deadline && nightHint) return { time:'23:59', phrase:m[0], clock:true, specialMidnight:true };
  else { h=adjustHour(rawH,p); if(h>23) h-=12; }
  return { time:`${pad(h)}:${pad(min)}`, phrase:m[0], clock:true };
}
const TIME_NEEDED=['meeting','exam','meal','movie','date','trip','medical','fitness','commute'];
function parseTime(text,type,deadline){
  const range=parseTimeRange(text);
  if(range) return { time: range.start, phrase: range.phrase, clock: true, rangeEnd: range.end };
  const clk=parseClock(text,deadline);
  if(clk) return clk;
  if(deadline) return { time:'23:59', phrase:null, clock:false };
  // 只有「上午/晚上/下午」这类时段词、没有具体钟点：标记为模糊时间，由 note 提示补全
  const pp=/(凌晨|早上|上午|中午|下午|傍晚|晚上|今晚|夜里|晚间)/.exec(text);
  if(pp) return { time:null, phrase:pp[0], clock:false, period:pp[0] };
  return { time:null, phrase:null, clock:false };
}

// ---------------- 标题清洗 ----------------
// v2.1：标题必须是干净的短名词短语：去口水词、去量词、去动词前缀、去所有标点符号；
// 作业/报告类标题再裁掉「老师今天布置的」「全部」这类修饰，超长时保留核心名词短语。
const LEAD_RE=new RegExp('^(?:请|麻烦你?|帮我|帮忙|我想要?|我需要去?|我要去?|需要|想要|要|得去?|必须|记得|别忘了?|不要忘了|提醒我|然后|接着|另外|还有|以及|顺便|先去|去|来|在家|在|于|到|截止到?|截至|关于|前|以内|内|后|把时间定在|时间定在|定在|安排在|的话|的|话|晚上|早上|上午|下午|中午|凌晨|今晚|明天|后天|大后天|今天|我|我们|你|开(?:一个|一场|一次|个|场)(?=[\\u4e00-\\u9fa5])|举行|举办|参加|参与|完成|做完|写完|弄完|考(?![研公雅思托福])(?=[\u4e00-\u9fa5]{2,})|交(?:一下|掉)?(?=[\\u4e00-\\u9fa5]{3,})|上交|提交|写|做|背|看|读|复习|预习|准备|这个|那个|这些|那些|一下|呃|嗯|额|就是|那么|一(?:个|场|份|次|节|项|件|门|堂|篇|张|本|套|道|期)|[个场份次节项件门堂篇张本套道](?=[\\u4e00-\\u9fa5A-Za-z]))+');
const BA_RE=/^\s*[把将]\s*(.+?)\s*(?:完成|做完|写完|做好|搞定|提交|上交|交掉|复习完|改完|背完|写|做|背)(?:一下|好|掉|了吧?)?\s*$/;
const TRAIL_RE=/(?:要写|要交|要背|要做|要完成|要复习|没写|没做|完成|做完|写完|做好|弄完|搞定|交掉|提交|上交|发掉|背完|看完|复习完|改完|处理完|准备好|全部|统统|大概|大约|差不多|左右|前后|上下)(?:一下|好|掉|了吧?)?\s*$/;
const TITLE_KW=['实验报告','课程论文','课后习题','读书笔记','文献综述','作业','习题','练习','报告','论文','综述','笔记','试卷','组会','会议','考试','测验','小测','答辩','课设','大作业','慕课','网课','实验','课程'];
const TITLE_HEAD=/^(?:(?:老师|导师|教授|班主任|辅导员)(?:今天|昨天|刚刚?|上午|下午|晚上)?(?:布置|留|发|安排|要求)的?|(?:今天|昨天|明天|今晚|这周|本周|这学期|本学期|最近)(?:的|要|需要)?|所有|全部|一(?:个|篇|份|张|本|套|道|章|节)|关于|有关|最新|新的|这次的|这次)+/;
function finalizeTitle(s,type){
  s=String(s||'');
  // 标点/符号处理：作业/考试/会议标题去掉所有符号；普通任务（如「买牛奶、鸡蛋、面包」）保留顿号分隔
  if(type==='task'){
    s=s.replace(/[，,、；;]+/g,'、').replace(/[。.!！？?：:…·"'“”‘’（）()【】\[\]《》<>\-—~～\/+|]+/g,' ').replace(/、+/g,'、').replace(/^、|、$/g,'');
  } else {
    s=s.replace(/[^\u4e00-\u9fa5A-Za-z0-9]+/g,' ');
  }
  s=s.trim();
  // 中文之间不留空格（英文单词之间保留一个空格）
  for(let i=0;i<4;i++) s=s.replace(/([\u4e00-\u9fa5])\s+([\u4e00-\u9fa5])/g,'$1$2');
  s=s.replace(/\s+/g,' ');
  s=s.replace(/有有/g,'有').replace(/的的/g,'的');
  // 词性清洗：口水词 / 量词 / 提醒引导词（带一下耳机→带耳机，一场物理考试→物理考试）
  s=s.replace(FILLER_IN_TITLE,' ').replace(/^开(?=[\u4e00-\u9fa5]{1,}(?:组会|会议|讲座|班会|例会|课|会)|(?:组会|会议|班会|例会))/,'');
  for(let i=0;i<4;i++) s=s.replace(/([\u4e00-\u9fa5])\s+([\u4e00-\u9fa5])/g,'$1$2');
  s=s.replace(/\s+/g,' ').trim();
  for(let i=0;i<6;i++){ const n=s.replace(TITLE_HEAD,''); if(n===s||!n) break; s=n; }
  s=s.replace(/^有(?![机关效趣用名利些点])(?=[\u4e00-\u9fa5]{2,})/,'');
  const MAX=18;
  if(s.length>MAX && type!=='task'){
    let cut=-1;
    for(const kw of TITLE_KW){ const at=s.lastIndexOf(kw); if(at>=0){ const e=at+kw.length; if(cut<0||e>cut) cut=e; } }
    if(cut>0){ s=s.slice(Math.max(0,cut-MAX),cut); s=s.replace(TITLE_HEAD,''); }
    else s=s.slice(0,MAX);
  }
  s=s.replace(/^(?:下周|这周|本周|上周|下个月|这个月|这周末|周末|下周[一二三四五六日天]|周[一二三四五六日天末]|星期[一二三四五六日天])\s*/,'');
  s=s.replace(/^的+/,'').replace(/[的和与及]+$/,'').trim();
  s=s.replace(/(?:那里|那儿|这边|那边)$/,'');
  return s;
}
function cleanTitle(segment,datePhrase,timePhrase,type){
  let s=' '+segment+' ';
  if(datePhrase) s=s.replace(datePhrase,' ');
  if(timePhrase && timePhrase!==datePhrase) s=s.replace(timePhrase,' ');
  s=s.replace(DURATION_RE,' ');
  { const dd=parseDuration(s); if(dd) s=s.replace(dd.phrase,' '); }
  s=s.replace(/[0-9一二两三四五六七八九十]+\s*天(?:的)?(?=$|[，,。；;的\s])/g,' ');
  s=s.replace(/在?\s*(?:之前|以前|截止到?|截至|最晚|最迟|以内)/g,' ');
  s=s.replace(/(?:在|到)?\s*前(?=\s*(?:把|将|交|提交|上交|完成|发|发给|交给|告知|通知|上传|做完|写完|搞定|结束|到))/g,' ');
  s=s.replace(/([点号日天周月底末晚午晨早])\s*前/g,'$1 ');
  s=s.replace(/[，,\s]*(?:是|从|在)?\s*(?:就)?(?:开始|开考|开讲|开课|举行|进行)(?:考试|上课|开会)?[，,。.;；\s]*$/,' ');
  s=s.replace(/[，,\s]*是[，,。.;；\s]*$/,' ');
  s=s.replace(BA_RE,'$1 ');
  for(let i=0;i<20;i++){
    s=s.replace(/^[\s，,、：:]+/,'');
    s=s.replace(/^有有/g,'有').replace(/^有(?![机关效趣用名利些点])(?=[\u4e00-\u9fa5]{2,})/,'');
    const n=s.replace(LEAD_RE,'');
    if(n===s) break; s=n;
  }
  s=s.replace(BA_RE,'$1 ');
  for(let i=0;i<4;i++){ const n=s.replace(TRAIL_RE,' '); if(n===s) break; s=n; }
  s=s.replace(/^[\s，,、：:]+|[\s，,、：:]+$/g,'');
  // 去口语词 / 量词 / 逗号，「实验室的会议」→「实验室会议」
  s=s.replace(/([\u4e00-\u9fa5A-Za-z0-9])的(?=(?:最新|期末|期中|课后|课堂|会议|考试|作业|任务|组会|测验|课程|答辩|汇报|实验|讲座|论文|报告|综述|习题|练习|笔记))/g,'$1');
  s=s.replace(/[，,]/g,'、');
  s=s.replace(/(?:呃|嗯|额|那个|这个|然后|就是|那么|一下)/g,' ');
  s=s.replace(/([把将])\s+/g,'$1');
  s=s.replace(/^给([\u4e00-\u9fa5]{1,6}?)过(生日|纪念日|周年|节日)/,'$1$2');
  s=s.replace(/\s+/g,' ').trim();
  s=s.replace(/^[，,、：:。；;\-—\s]+|[，,、：:。；;\-—\s]+$/g,'');
  if(type) s=finalizeTitle(s,type);
  if(s) return s;
  let base=' '+segment+' ';
  if(datePhrase) base=base.replace(datePhrase,' ');
  if(timePhrase) base=base.replace(timePhrase,' ');
  base=base.replace(DURATION_RE,' ');
  base=base.replace(/^[\s，,、：:/u3002/uff1b;]+|[//s/uff0c,/u3001/uff1a:/u3002/uff1b;]+$/g,'').trim();
  base=base.replace(/^(?:在|于|去|到)\s*/,'');
  const fb=finalizeTitle(base,type);
  if(fb) return fb;
  return finalizeTitle(segment,type)||segment.trim();
}

// ---------------- 分句 ----------------
const CONJ=['然后','接着','随后','另外'];
// v2.6 词性库（与 lexicon.js FILLER/MEASURE 同源）：口水词 / 量词 / 提醒引导词
const FILLER_IN_TITLE=/的话|然后|接着|随后|另外|还有|以及|同时|所以|不过|但是|可是|并且|而且|就是|那个|这个|一下(?![午晚])|有一?场|有一?个|有一?次|一场|一个|一次|一项|一件|一门|一堂|每天|每日|天天|大概|大约|差不多|记得|提醒我|别忘了?|不要忘了|要记得|顺便|对了/g;
const REMIND_RE=/^(?:记得|请记得|要记得|别忘|别忘了|不要忘了|提醒我|提醒一下|顺便|对了|然后再?|还要)/;
function splitClauses(sentence){
  const out=[]; let buf=''; let depth=0;
  const flush=()=>{ const p=buf.trim().replace(/^[，,、：:]+|[，,、：:]+$/g,''); if(p) out.push(p); buf=''; };
  let i=0;
  while(i<sentence.length){
    const c=sentence[i];
    if('（(《【[「『“"'.includes(c)){depth++;buf+=c;i++;continue;}
    if('）)》】]」』”"'.includes(c)){if(depth>0)depth--;buf+=c;i++;continue;}
    if(depth>0){buf+=c;i++;continue;}
    const conj=CONJ.find(k=>sentence.startsWith(k,i));
    if(conj && buf.trim()){ flush(); i+=conj.length; continue; }
    if('，,、：:'.includes(c)){
      const isClock=(c===':'||c==='：') && /[0-9]$/.test(buf) && /^[0-9]/.test(sentence.slice(i+1));
      if(isClock) buf+=':'; else flush();
      i++; continue;
    }
    buf+=c; i++;
  }
  flush(); return out;
}
function splitSentences(text){ return text.split(/[。；;！!？?\n]+/).map(s=>s.trim()).filter(Boolean); }

const STATE_RE=/^(?:是|有|要|会|安排)?(放假|休息|没课|没有课|不上课|不用上课|不补课|不上班|休假|开学|调休|公休|没什么事|没啥事|没事|没什么安排|没有安排|没安排|空闲|空着|自由安排)(?:的|了|啦|呀|吧|呢|啊|哦|哈)*$/;
function isIdle(f,today){
  let rest=f.trim().replace(/[。！!，,；;]+$/,'');
  const dm=parseDate(rest,today);
  if(dm) rest=rest.replace(dm.phrase,'').replace(/^[，,、\s：:]+/,'');
  rest=rest.replace(/^[是有的]+(?=[放休没不空自开调公])/,'').trim();
  return STATE_RE.test(rest)||STATE_RE.test('是'+rest);
}
function mergeFragments(fragments,today){
  const merged=[]; let pending='', pendingPure=false;
  for(const raw of fragments){
    let f=raw.trim().replace(/^[，,、；;\s]+/,'');
    for(let g=0;g<3;g++){ const c=CONJ.find(k=>f.startsWith(k)); if(!c) break; f=f.slice(c.length).replace(/^[，,、；;\s]+/,''); }
    if(!f) continue;
    if(FILLER_RE.test(f) && !classify(f).hits.length) continue;
    if(isIdle(f,today)){ if(pendingPure){pending='';pendingPure=false;} continue; }
    if(isPureDate(f,today)){
      if(!pending||pendingPure) pending=f; else pending=pending+'，'+f;
      pendingPure=true; continue;
    }
    if(pending){
      const ownDate=!!parseDate(f,today);
      const combined=(ownDate&&pendingPure)?f:pending+'，'+f;
      pending=''; pendingPure=false;
      if(looksLikeTask(combined)) merged.push(combined); else pending=combined;
      continue;
    }
    if(looksLikeTask(f)) merged.push(f);
    else if(merged.length) merged[merged.length-1]+='，'+f;
    else pending=f;
  }
  if(pending){
    if(merged.length) merged[merged.length-1]+='，'+pending; else merged.push(pending);
  }
  return merged;
}

let idSeq=0;
function newId(prefix){ idSeq++; return `${prefix||'t'}-${Date.now().toString(36)}-${idSeq}-${Math.random().toString(36).slice(2,6)}`; }

function normHm(s){const m=/^(\d{1,2}):(\d{2})/.exec(String(s||'').trim());if(!m)return null;const h=+m[1],mm=+m[2];if(h<0||h>23||mm<0||mm>59)return null;return `${pad(h)}:${pad(mm)}`;}
const FORCED_KIND_TYPES=['meeting','exam','trip','commute'];
const HARD_ITINERARY_RE=/出差|差旅|旅行|旅游|出游|航班|机票|车票|高铁|动车|登机|中转|换乘|候车|候机|组会|开会|例会|上课|讲座|培训|演出|看电影|影院|排练|门诊|答辩|面试|上班|下班|早班|中班|晚班|夜班|排班|乘车|车程/;
function isForcedProcessKind(type,text){
  return FORCED_KIND_TYPES.includes(type)||HARD_ITINERARY_RE.test(text||'');
}
function classifyItemKind(type,startTime,endTime,hasRangeOrDuration,isDeadline,text){
  const st=normHm(startTime);
  if(isDeadline)return 'task';
  if(isForcedProcessKind(type,text))return 'process';
  if(!st)return 'task';
  if(normHm(endTime)||hasRangeOrDuration)return 'process';
  if(/会议|组会|开会|上课|课程|考试|讲座|培训|演出|看电影|电影|值班|排练|门诊|答辩|面试|通勤|出差|旅行|旅游/.test(text||''))return 'process';
  return 'task';
}
function buildTask(segment,date,datePhrase,inherited,today,rawFull){
  const seg=segment.trim(); if(!seg) return null;
  const cls=classify(seg);
  const type=cls.type;
  const deadline=/之前|以前|截止|截至|最晚|最迟|以内|前(?=\s*(?:把|将|交|提交|上交|完成|发|发给|交给|告知|通知|上传|做完|写完|搞定|结束|到))|([点号日天周月底末晚午晨早])\s*前/.test(seg);
  const tm=parseTime(seg,type,deadline);
  const range=parseTimeRange(seg);
  const dur=parseDuration(seg);
  let endTime=range?(tm.rangeEnd||range.end):null;
  if(!endTime && dur && tm.time && dur.minutes<1440){
    const [hh,mm]=tm.time.split(':').map(Number); let t=hh*60+mm+dur.minutes; t=((t%1440)+1440)%1440;
    endTime=`${pad(Math.floor(t/60))}:${pad(t%60)}`;
  }
  let dayDur=0;
  if(dur && dur.minutes>=1440){ dayDur=Math.round(dur.minutes/1440); }
  const title=cleanTitle(seg,datePhrase,tm.phrase,type);
  let note='';
  if(!datePhrase && !inherited) note='未发现时间词，已默认排到今天，可点击调整';
  else if(inherited) note='承接上一项的时间表达';
  if(endTime && tm.time) note+=(note?'；':'')+`时段 ${tm.time}–${endTime}`;
  if(dayDur>0) note+=(note?'；':'')+`共 ${dayDur} 天（至 ${iso(addDays(date,dayDur-1))}）`;
  const needTime = TIME_NEEDED.indexOf(type)>=0 && dayDur===0;
  if(tm.time==null && !deadline && dayDur===0 && tm.period) note+=(note?'；':'')+`时间较模糊（${tm.period}），请补充具体几点`;
  else if(tm.time==null && !deadline && needTime) note+=(note?'；':'')+'未说明具体时间，请补充';
  let objectName=null;
  const om=/(?:给|向|和|跟|与|告知|通知|发给|交给|联系)([\u4e00-\u9fa5A-Za-z0-9]{1,8}?)(?:$|[，,。；;])/.exec(seg);
  if(om && !['谁','我','你','他','她','它'].includes(om[1])) objectName=om[1];
  return {
    id:newId('t'), title, type, date:iso(date), time:tm.time,
    isDeadline:deadline && tm.time!=null,
    endTime:endTime||null, itemKind:classifyItemKind(type,tm.time,endTime,!!(range||(dur&&dayDur===0)),deadline&&tm.time!=null,seg),
    objectName, raw:rawFull, rawSegment:seg, note,
    confidence: Math.round((tm.clock?98:94)*0.6+95*0.4),
    done:false, createdAt:Date.now()+idSeq, remindMinutes: type==='meeting'?30:(type==='homework'||type==='exam'?60:30),
    source:'capture', needsTime: tm.time==null && !deadline && needTime
  };
}
// ---------------- 口语化预处理（v2.7.4） ----------------
// 1) 去掉「帮我记一下」「记下来」这类纯指令；2) 日期区间 + 每天 → 每天一条；
// 3) 「11月底的一个星期之内」→ 日期 + 持续7天；4) 跨句补时间（「…看电影大概。8点~9点」）
const CMD_ONLY_RE=/(?:请|麻烦)?(?:你)?(?:帮我|帮忙)?(?:记一下|记一记|记下来|记住|记着|记录一下|备忘一下|备忘|存一下|提醒我一下|提醒一下)(?=[，,。；;！!？?\s]|$)/g;
const DISC_LEAD_RE=/^(?:并且|而且|并|同时|所以|不过|但是|可是|对了|然后呢?|接着|随后|另外|那么|嗯|呃|啊|那个|就是|唉|哦)[，,、\s]*/;
function stripDiscourse(x){ let p; do{ p=x; x=x.replace(DISC_LEAD_RE,'').replace(/^[，,、；;：:\s]+/,''); }while(x!==p&&x); return x; }
function dateRangeMatch(text,today){
  const re=/(?:在|从)?\s*(?:(\d{4})年)?\s*(\d{1,2})月(\d{1,2})[日号]?\s*(?:到|至|~|～|-|—|–)\s*(?:(\d{4})年)?\s*(?:(\d{1,2})月)?\s*(\d{1,2})[日号]/;
  const m=re.exec(text); if(!m) return null;
  let sm=+m[2], sd=+m[3]; if(sm<1||sm>12||sd<1||sd>31) return null;
  let sy=m[1]?+m[1]:today.getFullYear();
  let start=new Date(sy,sm-1,sd);
  if(!m[1] && start<today) start=new Date(sy+1,sm-1,sd);
  let em, ed=+m[6]; let ey=m[4]?+m[4]:start.getFullYear();
  if(m[5]) em=+m[5]; else em=start.getMonth()+1;
  if(!m[5] && ed<sd) em+=1; // 10月30日到4日 → 11月4日
  let end=new Date(ey,em-1,ed);
  if(!m[4] && end<start) end=new Date(ey+1,em-1,ed);
  const days=Math.round((end-start)/86400000)+1;
  if(!(days>=1)) return null;
  return {start,end,days,phrase:m[0]};
}
function ymdCn(d){ return `${d.getFullYear()}年${d.getMonth()+1}月${d.getDate()}日`; }
function expandDateRangesInSentence(sen,today){
  const dr=dateRangeMatch(sen,today); if(!dr) return [sen];
  if(dr.days>62){ // 太长的区间不逐日展开，交给普通日期解析
    return [sen.replace(dr.phrase, ymdCn(dr.start))];
  }
  const recurring=/每天|每日|天天/.test(sen);
  let rest=sen.replace(dr.phrase,' ').replace(/每天|每日|天天/g,' ').replace(/\s+/g,' ').replace(/^[，,、；;：:\s]+/,'').replace(/[，,、；;：:\s]+$/,'');
  if(recurring){
    const out=[]; for(let i=0;i<dr.days;i++){ out.push(`${ymdCn(addDays(dr.start,i))}，${rest}`); } return out;
  }
  return [`${ymdCn(dr.start)}，${rest}，持续${dr.days}天`];
}
// 判断一句话是不是「只有时间/日期/时长，没事件」：用于跨句携带时间与补具体钟点
function isTimeOnlyExpression(s,today,relShift){
  let r=(s||'').trim(); r=stripDiscourse(r);
  let touched=false;
  for(let i=0;i<6;i++){ const dm=parseDate(r,today,relShift||0); if(!dm) break; r=r.replace(dm.phrase,' '); touched=true; }
  for(let i=0;i<4;i++){ const d=parseDuration(r); if(!d) break; r=r.replace(d.phrase,' '); touched=true; }
  for(let i=0;i<5;i++){
    const rg=parseTimeRange(r);
    if(rg){ r=r.replace(rg.phrase,' '); touched=true; continue; }
    const tm=parseTime(r,'task',false);
    if(tm && (tm.phrase||tm.period)){ r=r.replace(tm.phrase||tm.period,' '); touched=true; continue; }
    break;
  }
  if(!touched) return false;
  r=r.replace(/[，,、。；;：:！!？?\s]+/g,'')
     .replace(/(?:大概|大约|差不多|左右|前后|上下|应该|可能|好像|是|的|了|在|到|从|并且|而且|同时|所以|不过|但是|每次|每天|每日|天天|之内|以内|内|期间|左右|吧|呢|啊|呀|共|一共|左右|一个|个)/g,'');
  return r.length===0;
}
function preprocessColloquial(normalized,today,relShift){
  let s=normalized.replace(CMD_ONLY_RE,' ').replace(/([，,。；;！!？?])[，,、\s]+(?=[，,。；;！!？?])/g,'$1');
  // 「<日期>的一个星期之内」→ 「<日期>，持续7天」
  s=s.replace(/(?:的)?(?:一|1)?个?(?:星期|礼拜|周)(?:之内|以内|内|期间)/g,(m,off,whole)=>{
    const before=whole.slice(0,off);
    if(/[下这这本上个每]$/.test(before)) return m;
    const dm=parseDate(before,today,relShift||0);
    if(!dm) return m;
    const tail=before.slice(dm.index+dm.phrase.length).replace(/[的\s，,]/g,'');
    if(tail.length>2) return m;
    return '持续7天';
  });
  let sents=splitSentences(s).map(x=>stripDiscourse(x.trim())).filter(Boolean);
  let expanded=[];
  for(const sen of sents) for(const e of expandDateRangesInSentence(sen,today)) expanded.push(e);
  const out=[]; let prefix='';
  for(const sen of expanded){
    const clean=sen.trim(); if(!clean) continue;
    if(isTimeOnlyExpression(clean,today,relShift)){
      const tailTime=parseTime(clean,'task',false);
      const prev=out[out.length-1];
      if(prev && tailTime && tailTime.time!=null && looksLikeTask(prev) && parseTime(prev,'task',false).time==null && !parseTimeRange(prev)){
        out[out.length-1]=prev+'，'+clean; continue;
      }
      prefix = prefix ? prefix+'，'+clean : clean; continue;
    }
    out.push((prefix?prefix+'，':'')+clean); prefix='';
  }
  return out.join('。');
}

function parse(input, baseDate){
  const original=(input||'').trim(); if(!original) return [];
  // baseDate 可以是 Date 或 'YYYY-MM-DD' / 'YYYY-MM-DDTHH:mm'：凌晨 0–4 点说「明天」其实指今天
  let today, baseHour=null;
  if(baseDate instanceof Date){ today=new Date(baseDate.getTime()); baseHour=today.getHours(); }
  else if(typeof baseDate==='string'){
    if(baseDate.indexOf('T')>0){ const parts=baseDate.split('T'); today=parseIso(parts[0]); baseHour=parseInt(parts[1].slice(0,2),10)||0; }
    else today=parseIso(baseDate);
  } else today=new Date();
  today.setHours(0,0,0,0);
  const relShift=(baseHour!==null&&baseHour<4)?-1:0;
  let cleaned=original.replace(/^(?:嗯|呃|啊|那个|就是|然后呢|另外呢)[，,\s]*/g,'').replace(/([，,。；;])(?:然后呢|接着呢|另外呢|就是)[，,\s]*/g,'$1').replace(/的话(?=[，,。；;！!？?\s]|$)/g,'');
  const normalized=normalizeNumbers(cleaned);
  const preprocess=preprocessColloquial(normalized,today,relShift);
  if(!preprocess.trim()) return [];
  const sentences=splitSentences(preprocess);
  const segments=[];
  sentences.forEach((sentence,si)=>{
    mergeFragments(splitClauses(sentence),today).forEach(seg=>segments.push({seg,si}));
  });
  const out=[]; let inheritedDate=null,curSentence=-1,anchorTime=null;
  for(const {seg,si} of segments){
    if(si!==curSentence){curSentence=si;inheritedDate=null;anchorTime=null;}
    const dm=parseDate(seg,today,relShift);
    if(dm){ inheritedDate=dm.date; anchorTime=null; }
    const inherited=!dm&&!!inheritedDate;
    const base=dm?dm.date:(inheritedDate||today);
    const t=buildTask(seg,base,dm?dm.phrase:null,inherited,today,original);
    if(t){
      // v2.6：同一时间节点可挂多个任务 —— 承接上文日期且自带钟点的，沿用该节点的钟点（如「记得…带耳机」跟考试同一时段）
      if(t.time==null && !dm && inherited && anchorTime && REMIND_RE.test(seg.trim())) t.time=anchorTime;
      if(t.time) anchorTime=t.time;
      out.push(t);
    }
  }
  return out;
}
root.ZhaoxiParser={parse,parseDate,parseTime,parseTimeRange,classify,cleanTitle,finalizeTitle,lexHits,iso,addDays,parseIso,normalizeNumbers,newId};
if(typeof module!=='undefined'&&module.exports) module.exports=root.ZhaoxiParser;
})(typeof window!=='undefined'?window:globalThis);
