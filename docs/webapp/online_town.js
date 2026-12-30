/* 朝夕 Zhaoxi · 同服像素小镇网页客户端（服主网页 / PC server.mjs / 云端房间共用）
   世界尺寸与坐标来自 town_map.js（与 Android TownMapSpec 同源 1280×820）。
   三种接入方式：
   - lan_page: 当前网页就是由服主提供（/api/avatar 同源）
   - lan_remote: 填局域网服主地址（http://IP:8765）
   - cloud: 通过官方 WorkBuddy Cloud SDK cloud.database.rpc('beat_town_player')，跨网络同房 */
(function (root) {
'use strict';

function getMap() {
  if (root.ZHAOXI_TOWN_MAP) return root.ZHAOXI_TOWN_MAP;
  if (typeof require !== 'undefined') { try { return require('./town_map.js'); } catch (e) {} }
  return { width: 1280, height: 820, hotspots: [], buildings: [], obstacles: [], waters: [], plots: [], trees: [], lamps: [], localNpcs: [], quickJumps: [] };
}

/* ---------------- 纯逻辑核心（可在 Node 单测） ---------------- */
const FarmCrops = [
  { id: 'greens', zh: '小青菜', item: 'greens', glyph: '🥬', price: 5 },
  { id: 'carrot', zh: '胡萝卜', item: 'carrot', glyph: '🥕', price: 6 },
  { id: 'tomato', zh: '番茄', item: 'tomato', glyph: '🍅', price: 6 },
  { id: 'potato', zh: '土豆', item: 'potato', glyph: '🥔', price: 7 },
  { id: 'pumpkin', zh: '南瓜', item: 'pumpkin', glyph: '🎃', price: 9 },
  { id: 'strawberry', zh: '草莓', item: 'strawberry', glyph: '🍓', price: 10 },
];
function cropOf(id) { return FarmCrops.find(c => c.id === id) || FarmCrops[0]; }
function settleFarm(p, now) {
  now = now || Date.now();
  if (!p || !p.c) return { c: '', g: 0, u: now, w: false, lw: 0 };
  const u0 = (typeof p.u === 'number' && Number.isFinite(p.u)) ? p.u : now;
  const dt = Math.max(0, (now - u0) / 1000);
  const g = Math.min(4, (p.g || 0) + dt * (p.w ? 1 / 38 : 1 / 70));
  return { c: p.c, g: g, u: now, w: !!p.w, lw: p.lw || 0 };
}
function farmStage(p, now) {
  if (!p || !p.c) return -1;
  return Math.max(0, Math.min(4, Math.floor(settleFarm(p, now).g)));
}
function waterFarm(p, now) {
  now = now || Date.now();
  if (!p || !p.c) return { p: p, ok: false };
  if (p.lw && now - p.lw < 8000) return { p: settleFarm(p, now), ok: false };
  const s = settleFarm(p, now);
  return { p: { c: s.c, g: Math.min(4, s.g + 0.98), u: now, w: true, lw: now }, ok: true };
}
function approachPointMap(map, h) {
  let x = h.x, y = h.y + 18;
  const id = h.id;
  if (id === 'arcade') { x = 318; y = 236; }
  else if (id.indexOf('plot_') === 0) { y = h.y + 19; }
  else if (id === 'pier') { x = 906; y = 350; }
  else if (id === 'boat') { x = 904; y = 408; }
  else if (id === 'birthday_cake') { x = 180; y = 218; }
  else if (id === 'party_ball') { x = 312; y = 224; }
  else if (id.indexOf('bdayNpc:') === 0 || id.indexOf('local:') === 0 || id.indexOf('agent:') === 0) { y = h.y + 15; }
  else if (id === 'pond') { x = 136; y = 206; }
  else if (id === 'cat') { x = 132; y = 242; }
  else if (id === 'garden') { x = 452; y = 238; }
  else if (id === 'cafe_buy') { x = 118; y = 238; }
  else if (id === 'market_veg') { x = 158; y = 274; }
  else if (id === 'market_store') { x = 444; y = 228; }
  else if (id === 'bench') { x = 364; y = 212; }
  else if (id === 'notice') { x = 134; y = 192; }
  else if (id === 'library') { x = 400; y = 120; }
  else if (id === 'cafe') { x = 84; y = 239; }
  else if (id === 'canteen') { x = 238; y = 239; }
  else if (id === 'dorm') { x = 396; y = 239; }
  else if (id === 'veggie') { x = 452; y = 290; }
  else if (id === 'fountain') { x = 256; y = 204; }
  else if (id === 'pick_mush') { x = 182; y = 166; }
  else if (id === 'pick_flower') { x = 300; y = 176; }
  else if (id.indexOf('door_') === 0 || id.endsWith('_door')) { y = 120; }
  return { x: clamp(x, 12, map.width - 12), y: clamp(y, 44, map.height - 8) };
}

function waterWalkable(map, x, y) {
  if (x < 10 || x > map.width - 10 || y < 42 || y > map.height - 8) return false;
  if (x >= 895 && x <= 934 && y >= 338 && y <= 366) return true;
  for (const w of map.waters || []) {
    const dx = (x - w.x) / (w.rx + 3), dy = (y - w.y) / (w.ry + 3);
    if (dx * dx + dy * dy < 1) return false;
  }
  const fdx = (x - 256) / 15, fdy = (y - 187) / 8;
  if (fdx * fdx + fdy * fdy < 1) return false;
  const legacyBlocks = [[45, 123, 242, 299], [196, 280, 242, 299], [357, 435, 242, 299], [290, 346, 242, 297]];
  for (const b of legacyBlocks) if (x >= b[0] && x <= b[1] && y >= b[2] && y <= b[3]) return false;
  for (const o of map.obstacles || []) if (x >= o.x && x <= o.x + o.w && y >= o.y && y <= o.y + o.h) return false;
  return true;
}
function easterDate(y) {
  const a = y % 19, b = Math.floor(y / 100), c = y % 100, d = Math.floor(b / 4), e = b % 4, f = Math.floor((b + 8) / 25),
    g = Math.floor((b - f + 1) / 3), h = (19 * a + b - d - g + 15) % 30, i = Math.floor(c / 4), k = c % 4,
    l = (32 + 2 * e + 2 * i - h - k) % 7, m = Math.floor((a + 11 * h + 22 * l) / 451),
    month = Math.floor((h + l - 7 * m + 114) / 31), day = ((h + l - 7 * m + 114) % 31) + 1;
  return { m: month, d: day };
}
function isoOf(y, m, d) { return y + '-' + String(m).padStart(2, '0') + '-' + String(d).padStart(2, '0'); }
const ZX_LUNAR_INFO = [0x07954,0x06aa0,0x0ad50,0x05b52,0x04b60,0x0a6e6,0x0a4e0,0x0d260,0x0ea65,0x0d530,0x05aa0,0x076a3,0x096d0,0x04afb,0x04ad0,0x0a4d0,0x1d0b6,0x0d250,0x0d520,0x0dd45,0x0b5a0,0x056d0,0x055b2,0x049b0,0x0a577,0x0a4b0,0x0aa50,0x1b255,0x06d20,0x0ada0,0x14b63,0x09370,0x049f8,0x04970,0x064b0,0x168a6,0x0ea50,0x06b20,0x1a6c4,0x0aae0,0x092e0];
const ZX_QM_DAY = [4,4,5,5,4,4,5,5,4,4,5,5,4,4,5,5,4,4,5,5,4,4,4,5,4,4,4,5,4,4,4,5,4,4,4,5,4,4,4,5,4];
const ZX_WS_DAY = [21,21,22,22,21,21,22,22,21,21,22,22,21,21,22,22,21,21,22,22,21,21,22,22,21,21,22,22,21,21,22,22,21,21,22,22,21,21,21,22,21];
const ZX_LUNAR_BASE = new Date(2020, 0, 25); // 农历2020正月初一
function zxLunarMonth(y) { return (y >= 2020 && y <= 2060) ? ZX_LUNAR_INFO[y - 2020] & 0xf : 0; }
function zxLeapDays(y) { const lm = zxLunarMonth(y); return lm ? ((ZX_LUNAR_INFO[y - 2020] & 0x10000) ? 30 : 29) : 0; }
function zxDim(y, m) { return (y >= 2020 && y <= 2060 && m >= 1 && m <= 12 && (ZX_LUNAR_INFO[y - 2020] & (0x10000 >> m))) ? 30 : 29; }
function zxDaysInYear(y) { let s = 348; for (let k = 0x8000; k > 0x8; k >>= 1) if (ZX_LUNAR_INFO[y - 2020] & k) s++; return s + zxLeapDays(y); }
function lunarToSolarJS(ly, m, d, isLeap) {
  isLeap = !!isLeap;
  if (ly < 2020 || ly > 2060 || m < 1 || m > 12) return null;
  const lmp = zxLunarMonth(ly);
  if (isLeap && lmp !== m) return null;
  const normD = zxDim(ly, m), maxD = isLeap ? zxLeapDays(ly) : normD;
  if (d < 1 || d > maxD) return null;
  let off = 0;
  for (let y = 2020; y < ly; y++) off += zxDaysInYear(y);
  for (let mm = 1; mm < m; mm++) { off += zxDim(ly, mm); if (lmp === mm) off += zxLeapDays(ly); }
  if (isLeap) off += normD;
  return new Date(2020, 0, 25 + off + d - 1);
}
function zxNthWeekday(y, m, jsDow, nth) {
  const first = new Date(y, m - 1, 1);
  const off = (jsDow - first.getDay() + 7) % 7;
  return new Date(y, m - 1, 1 + off + (nth - 1) * 7);
}
function zxIso(d) { return isoOf(d.getFullYear(), d.getMonth() + 1, d.getDate()); }
function zxRangesForYear(year) {
  const out = [];
  const push = (theme, id, zh, st, en, dateText, act) => out.push({ theme, id, zh, start: st, end: en, sIso: zxIso(st), eIso: zxIso(en), dateText, act });
  const lunarInYear = (ly, m, d, fn) => { const dt = lunarToSolarJS(ly, m, d); if (dt && dt.getFullYear() === year) fn(dt); };
  for (const ly of [year - 1, year]) {
    const cny = lunarToSolarJS(ly, 1, 1);
    if (cny) {
      const st = new Date(cny.getFullYear(), cny.getMonth(), cny.getDate() - 1), en = new Date(cny.getFullYear(), cny.getMonth(), cny.getDate() + 6);
      if (st.getFullYear() === year || en.getFullYear() === year) push('LUNAR_NEW_YEAR', 'lunar', '春节', st, en,
        `${st.getMonth() + 1}月${st.getDate()}日除夕–${en.getMonth() + 1}月${en.getDate()}日初六（初一${cny.getMonth() + 1}月${cny.getDate()}日）`, '红灯笼、春联、烟花与福字，居民互祝新春大吉。');
    }
    lunarInYear(ly, 1, 15, d => push('LANTERN', 'lantern', '元宵节', d, d, `农历正月十五（${d.getMonth() + 1}月${d.getDate()}日）`, '荷花灯与五彩花灯，共祝团团圆圆。'));
    lunarInYear(ly, 2, 2, d => push('DRAGON_HEAD', 'dragon_head', '龙抬头', d, d, `农历二月初二（${d.getMonth() + 1}月${d.getDate()}日）`, '金龙风筝起舞，二月二抬头见喜。'));
    lunarInYear(ly, 5, 5, d => push('DRAGON_BOAT', 'dragon_boat', '端午节', d, d, `农历五月初五（${d.getMonth() + 1}月${d.getDate()}日）`, '镜湖龙舟竞渡，粽子与艾草飘香。'));
    lunarInYear(ly, 7, 7, d => push('QIXI', 'qixi', '七夕节', d, d, `农历七月初七（${d.getMonth() + 1}月${d.getDate()}日）`, '鹊桥相会、天灯升空。'));
    lunarInYear(ly, 8, 15, d => push('MID_AUTUMN', 'mid_autumn', '中秋节', d, d, `农历八月十五（${d.getMonth() + 1}月${d.getDate()}日）`, '圆月高悬、月饼飘香、玉兔作伴。'));
    lunarInYear(ly, 9, 9, d => push('DOUBLE_NINTH', 'double_ninth', '重阳节', d, d, `农历九月初九（${d.getMonth() + 1}月${d.getDate()}日）`, '菊花盛开、秋叶飘落，登高赏秋。'));
    lunarInYear(ly, 12, 8, d => push('LABA', 'laba', '腊八节', d, d, `农历腊月初八（${d.getMonth() + 1}月${d.getDate()}日）`, '热腾腾的腊八粥，暖暖过冬。'));
  }
  const qm = ZX_QM_DAY[year - 2020] || 5, ws = ZX_WS_DAY[year - 2020] || 22;
  push('QINGMING', 'qingming', '清明节', new Date(year, 3, qm), new Date(year, 3, qm), `${year}年4月${qm}日（清明节气）`, '柳枝新绿、春雨青团、珍惜春光。');
  push('WINTER_SOLSTICE', 'winter_solstice', '冬至', new Date(year, 11, ws), new Date(year, 11, ws), `${year}年12月${ws}日（冬至节气）`, '饺子与汤圆上桌，温暖过冬。');
  push('NEW_YEAR', 'newyear', '元旦新年', new Date(year, 11, 31), new Date(year + 1, 0, 2), `${year}年12月31日–${year + 1}年1月2日（元旦1月1日）`, '跨年烟花与灯笼。');
  push('LABOR_DAY', 'labor_day', '劳动节', new Date(year, 4, 1), new Date(year, 4, 1), '5月1日（国际劳动节）', '红旗与花环致敬劳动者。');
  push('CHILDRENS_DAY', 'childrens_day', '儿童节', new Date(year, 5, 1), new Date(year, 5, 1), '6月1日（儿童节）', '风车与糖果，童心常在。');
  push('NATIONAL_DAY', 'national', '国庆假期', new Date(year, 9, 1), new Date(year, 9, 7), `${year}年10月1日–10月7日`, '五星红旗与红花飘扬，欢度国庆。');
  push('VALENTINE', 'valentine', '情人节', new Date(year, 1, 14), new Date(year, 1, 14), '2月14日', '玫瑰拱门与爱心花瓣。');
  push('APRIL_FOOLS', 'april_fools', '愚人节', new Date(year, 3, 1), new Date(year, 3, 1), '4月1日', '善意小玩笑与彩花球。');
  const ea = easterDate(year), ed = new Date(year, ea.m - 1, ea.d), ed2 = new Date(year, ea.m - 1, ea.d + 1);
  push('EASTER', 'easter', '复活节', ed, ed2, `${ea.m}月${ea.d}日（复活节主日）`, '彩蛋与小兔巡游。');
  const md = zxNthWeekday(year, 5, 0, 2); push('MOTHERS_DAY', 'mothers_day', '母亲节', md, md, `5月第2个星期日（${md.getMonth() + 1}月${md.getDate()}日）`, '粉色康乃馨与爱心花墙。');
  const fd = zxNthWeekday(year, 6, 0, 3); push('FATHERS_DAY', 'fathers_day', '父亲节', fd, fd, `6月第3个星期日（${fd.getMonth() + 1}月${fd.getDate()}日）`, '蓝金丝带与荣誉星章。');
  push('HALLOWEEN', 'halloween', '万圣夜', new Date(year, 9, 31), new Date(year, 9, 31), '10月31日', '南瓜灯与小幽灵。');
  const tg = zxNthWeekday(year, 11, 4, 4); push('THANKSGIVING', 'thanksgiving', '感恩节', tg, tg, `11月第4个星期四（${tg.getMonth() + 1}月${tg.getDate()}日）`, '火鸡、南瓜与金红枫叶。');
  push('CHRISTMAS', 'christmas', '圣诞节', new Date(year, 11, 24), new Date(year, 11, 26), '12月24日–12月26日（圣诞日12月25日）', '圣诞树、花环、落雪与圣诞帽。');
  return out;
}
function festivalFor(date) {
  const iso = zxIso(date), y = date.getFullYear();
  const all = zxRangesForYear(y);
  const r = all.find(x => iso >= x.sIso && iso <= x.eIso);
  if (!r) return null;
  return { id: r.id, theme: r.theme, zh: r.zh, dateText: r.dateText, act: r.act };
}
function upcomingFestivals(now) {
  now = now || new Date();
  const today0 = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  const todayIso = zxIso(today0), out = [];
  const all = [];
  for (let y = now.getFullYear() - 1; y <= now.getFullYear() + 3; y++) all.push.apply(all, zxRangesForYear(y));
  const seen = new Set();
  for (const r of all) {
    if (r.eIso < todayIso) continue;
    const key = r.theme + '|' + r.sIso; if (seen.has(key)) continue; seen.add(key);
    const ongoing = r.sIso <= todayIso && todayIso <= r.eIso;
    const st0 = new Date(r.start.getFullYear(), r.start.getMonth(), r.start.getDate());
    out.push({ zh: r.zh, dateText: r.dateText, days: ongoing ? 0 : Math.round((st0 - today0) / 86400000), ongoing, desc: r.act });
  }
  out.sort((a, b) => ((b.ongoing ? 1 : 0) - (a.ongoing ? 1 : 0)) || (a.days - b.days));
  return out.slice(0, 10);
}
const Core = { FarmCrops, cropOf, settleFarm, farmStage, waterFarm, approachPoint: approachPointMap, waterWalkable, easterDate, festivalFor, upcomingFestivals };

const RESIDENTS = [
  { name: '阿墨', color: '#B9803F', x: 46, y: 122, rx: 22, ry: 5, lines: ['榫头顺着木纹走才结实', '今天第一单木凳快做好了'] },
  { name: '小陶', color: '#C4693E', x: 116, y: 124, rx: 20, ry: 5, lines: ['拉坯的时候心要慢下来', '陶窑新出窑了一批小杯子'] },
  { name: '阿织', color: '#D65DB1', x: 180, y: 122, rx: 20, ry: 5, lines: ['新染的茜红颜色真好看', '织机换线要先松经线'] },
  { name: '老匠', color: '#2F7E78', x: 246, y: 122, rx: 20, ry: 5, lines: ['修钟表先听声音再拆盖', '旧齿轮擦擦油还能再用十年'] },
  { name: '星野', color: '#3D5DBF', x: 314, y: 124, rx: 20, ry: 5, lines: ['今晚猎户座会很清楚', '星砂攒满一瓶做沙漏最好看'] },
  { name: '小禾', color: '#6B8E4E', x: 402, y: 126, rx: 20, ry: 4, lines: ['图书馆靠窗的位置最安静', '刚到了一本植物图鉴'] },
  { name: '阿满', color: '#C94F3D', x: 238, y: 234, rx: 22, ry: 3, lines: ['鲫鱼汤用小火煨才奶白', '菜摊早上新到的番茄很甜'] },
  { name: '唐唐', color: '#E0A33B', x: 84, y: 234, rx: 20, ry: 3, lines: ['手冲水温九十度出头正好', '窗边阳光好，适合看书'] },
];

function esc(s) { return String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c])); }
function clamp(v, a, b) { return Math.max(a, Math.min(b, v)); }

function mount(rootEl, opts) {
  opts = opts || {};
  const map = getMap();
  const mode = opts.mode || 'lan_page';
  const room = (opts.room || 'LOBBY').toUpperCase().replace(/[^A-Z0-9_-]/g, '').slice(0, 24) || 'LOBBY';
  const base = (opts.base || (mode === 'lan_page' ? location.origin : '')).replace(/\/+$/, '');
  const ls = (typeof localStorage !== 'undefined') ? localStorage : null;
  function lsGet(k, def) { try { const v = ls && ls.getItem(k); return v ? JSON.parse(v) : def; } catch (e) { return def; } }
  function lsSet(k, v) { try { if (ls) ls.setItem(k, JSON.stringify(v)); } catch (e) {} }

  let myId = opts.deviceKey || (lsGet('zx_online_device_key', '') || '');
  if (!myId) { myId = 'dev' + Math.random().toString(36).slice(2, 12) + Date.now().toString(36).slice(-6); lsSet('zx_online_device_key', myId); }
  const savedProf = lsGet('zx_online_prof_' + (opts.profileKey || 'default'), {});
  const me = {
    id: myId, name: (opts.name || savedProf.name || '小镇旅人').slice(0, 16),
    color: savedProf.color || opts.color || '#2F8F83',
    x: map.spawn ? map.spawn.x : 236, y: map.spawn ? map.spawn.y : 182, dir: 1, moving: false,
    action: '', actionUntil: 0, focusing: false, focusEnd: 0, focusTotal: 25 * 60,
  };

  // 本地农场、钱包、背包（网页独立运行时也能完整种田、买卖）
  let farm = lsGet('zx_online_farm_v1', { seeds: 8, plots: map.plots.map(p => ({ c: '', g: 0, u: Date.now(), w: false, lw: 0 })) });
  if (!farm || !Array.isArray(farm.plots) || farm.plots.length !== map.plots.length) farm = { seeds: 8, plots: map.plots.map(() => ({ c: '', g: 0, u: Date.now(), w: false, lw: 0 })) };
  let wallet = lsGet('zx_online_wallet_v1', { coins: 30, bag: {} });
  function coins() { return opts.getCoins ? opts.getCoins() : wallet.coins; }
  function addCoins(n) { if (opts.addCoins) opts.addCoins(n); else { wallet.coins = Math.max(0, (wallet.coins || 0) + n); lsSet('zx_online_wallet_v1', wallet); } refreshHud(); }
  function bagCount(id) { return opts.bagCount ? opts.bagCount(id) : (wallet.bag[id] || 0); }
  function addBag(id, n) { if (opts.addBag) opts.addBag(id, n); else { wallet.bag[id] = Math.max(0, (wallet.bag[id] || 0) + n); lsSet('zx_online_wallet_v1', wallet); } }
  function saveFarm() { lsSet('zx_online_farm_v1', farm); }

  // 生日：服主（安卓）传上来的近 3 天生日 + 本地手动添加；支持预览任意近期生日派对
  let birthdays = (opts.birthdays || []).slice();
  let customBdays = lsGet('zx_online_bdays_v1', []);
  let previewBirthday = null; // {name,date}
  const dailyClaim = lsGet('zx_online_daily_v1', {});

  rootEl.innerHTML = `
    <style>
      .zxo-wrap{position:relative;width:100%;height:100%;background:#14231D;overflow:hidden;color:#14231D;font-family:"Times New Roman","Microsoft YaHei",sans-serif;user-select:none;-webkit-user-select:none;touch-action:none}
      .zxo-cv{position:absolute;inset:0;width:100%;height:100%;display:block}
      .zxo-top{position:absolute;left:10px;right:10px;top:10px;display:flex;align-items:center;gap:7px;pointer-events:auto;z-index:4}
      .zxo-pill{background:rgba(14,31,32,.88);color:#fff;border-radius:999px;padding:7px 11px;font-size:12px;display:flex;align-items:center;gap:6px;backdrop-filter:blur(6px);white-space:nowrap}
      .zxo-btn{border:0;border-radius:999px;padding:8px 12px;font-size:12px;font-weight:700;background:#DDF26B;color:#14231D;cursor:pointer;box-shadow:0 3px 10px rgba(0,0,0,.18);white-space:nowrap}
      .zxo-btn.dark{background:#14231D;color:#DDF26B}.zxo-btn.pale{background:rgba(247,244,236,.94);color:#14231D}.zxo-btn.ghost{background:#EFEAD9;color:#14231D}.zxo-btn.danger{background:#FFE1DA;color:#C63B22}
      .zxo-qj{position:absolute;left:10px;right:10px;top:48px;display:flex;gap:6px;overflow-x:auto;z-index:4;scrollbar-width:none}
      .zxo-qj button{border:1px solid rgba(255,255,255,.22);background:rgba(14,31,32,.76);color:#F7F4EC;border-radius:999px;padding:5px 9px;font-size:10.5px;font-weight:700;white-space:nowrap;cursor:pointer}
      .zxo-status{position:absolute;left:12px;top:82px;background:rgba(255,253,247,.92);color:#14231D;border-radius:14px;padding:7px 10px;font-size:11px;max-width:290px;line-height:1.45;z-index:4;box-shadow:0 4px 16px rgba(0,0,0,.12)}
      .zxo-map{position:absolute;right:12px;top:84px;width:142px;height:92px;border-radius:12px;border:2px solid rgba(255,255,255,.7);background:rgba(20,35,29,.85);z-index:4;box-shadow:0 4px 14px rgba(0,0,0,.22);cursor:pointer}
      .zxo-joy{position:absolute;left:22px;bottom:26px;width:116px;height:116px;border-radius:50%;background:rgba(11,31,32,.5);border:2px solid rgba(255,255,255,.45);z-index:5;touch-action:none}
      .zxo-knob{position:absolute;left:34px;top:34px;width:46px;height:46px;border-radius:50%;background:#DDF26B;box-shadow:0 4px 12px rgba(0,0,0,.35);pointer-events:none}
      .zxo-right{position:absolute;right:20px;bottom:24px;display:flex;flex-direction:column;align-items:flex-end;gap:8px;z-index:5}
      .zxo-near{font-size:11px;background:rgba(11,31,32,.86);color:#DDF26B;border-radius:999px;padding:6px 10px;font-weight:700;max-width:230px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
      .zxo-act{width:76px;height:76px;border-radius:50%;border:3px solid #fff;font-size:16px;font-weight:800;background:#DDF26B;color:#14231D;cursor:pointer;box-shadow:0 5px 16px rgba(0,0,0,.3)}
      .zxo-emotes{display:flex;gap:5px}.zxo-emotes button{width:32px;height:32px;border-radius:50%;border:0;background:rgba(255,253,247,.94);font-size:15px;cursor:pointer}
      .zxo-toast{position:absolute;left:50%;bottom:158px;transform:translateX(-50%);background:rgba(20,35,29,.93);color:#fff;border-radius:16px;padding:10px 14px;font-size:12px;line-height:1.5;max-width:86%;text-align:center;z-index:9;display:none;pointer-events:none}
      .zxo-shade{position:absolute;inset:0;background:rgba(11,25,23,.68);display:flex;align-items:center;justify-content:center;padding:16px;z-index:20;touch-action:auto}
      .zxo-card{width:100%;max-width:520px;max-height:88%;overflow:auto;background:#F7F4EC;color:#14231D;border-radius:26px;padding:20px;box-shadow:0 18px 50px rgba(0,0,0,.32);touch-action:pan-y}
      .zxo-card h2{margin:0 0 4px;font-size:22px}.zxo-card p{font-size:12px;line-height:1.6;color:#53625B;margin:6px 0}
      .zxo-input{border:1px solid #D8D0BE;background:#fff;border-radius:13px;padding:10px 12px;font-size:14px;color:#14231D;width:100%;margin:4px 0}
      .zxo-row{display:flex;gap:7px;flex-wrap:wrap;align-items:center;margin-top:10px}
      .zxo-plot-grid{display:grid;grid-template-columns:repeat(4,1fr);gap:6px;margin:10px 0}
      .zxo-plot-btn{border:1px solid #DDD5C4;border-radius:13px;background:#fff;padding:7px 4px;font-size:11px;font-weight:700;color:#14231D;cursor:pointer}
      .zxo-plot-btn.on{background:#DDF26B;border-color:#14231D}
      .zxo-swatches{display:flex;gap:8px;margin-top:8px}.zxo-swatches span{width:28px;height:28px;border-radius:50%;cursor:pointer;border:3px solid transparent}
    </style>
    <div class="zxo-wrap" id="zxoWrap">
      <canvas class="zxo-cv" id="zxoCv"></canvas>
      <div class="zxo-top">
        <div class="zxo-pill"><span style="width:7px;height:7px;border-radius:50%;background:#DDF26B;display:inline-block"></span><span id="zxoNet">连接中…</span></div>
        <div class="zxo-pill" id="zxoWallet" style="margin-left:auto"></div>
        <button class="zxo-btn dark" id="zxoBoard">公告</button>
        <button class="zxo-btn pale" id="zxoFarmBtn">农场</button>
        <button class="zxo-btn pale" id="zxoZoom">视野</button>
        ${mode !== 'cloud' ? '<button class="zxo-btn dark" id="zxoFollowBtn">跟随服主·朝夕镇</button>' : ''}
        ${opts.onClose ? '<button class="zxo-btn ghost" id="zxoClose">退出</button>' : ''}
      </div>
      <div class="zxo-qj" id="zxoQj"></div>
      <div class="zxo-status" id="zxoStatus">方向键 / WASD / 左下摇杆移动 · 点地面走路 · 点建筑走过去互动</div>
      <canvas class="zxo-map" id="zxoMini" width="284" height="184"></canvas>
      <div class="zxo-joy" id="zxoJoy"><div class="zxo-knob" id="zxoKnob"></div></div>
      <div class="zxo-right">
        <div class="zxo-emotes">
          <button data-em="👋">👋</button><button data-em="❤️">❤️</button><button data-em="🎉">🎉</button><button data-em="🎂">🎂</button><button id="zxoFocusMini" title="一起专注">⏱</button>
        </div>
        <div class="zxo-near" id="zxoNear">走近建筑、居民或菜畦互动</div>
        <button class="zxo-act" id="zxoAct">互动</button>
      </div>
      <div class="zxo-toast" id="zxoToast"></div>
      <div id="zxoModalRoot"></div>
    </div>`;

  const $ = id => rootEl.querySelector('#' + id);
  const wrap = $('zxoWrap'), cv = $('zxoCv'), ctx = cv.getContext('2d'), mini = $('zxoMini'), mctx = mini.getContext('2d');
  const modalRoot = $('zxoModalRoot');
  let dpr = Math.min(2, (typeof window !== 'undefined' && window.devicePixelRatio) || 1);
  function resize() {
    const r = wrap.getBoundingClientRect();
    cv.width = Math.max(320, Math.floor(r.width * dpr)); cv.height = Math.max(240, Math.floor(r.height * dpr));
  }
  resize();
  const onWinResize = () => resize();
  if (typeof window !== 'undefined') window.addEventListener('resize', onWinResize);

  const peers = new Map(); // id -> {target..., x,y,dir,moving...}
  let connected = false, netErr = '', lastNetAt = 0, closed = false, entered = false;
  let camX = 0, camY = 0, camInit = false, viewW = 390, zoomIdx = 1;
  // 服主场景投射：默认跟随服主所在场景（室外 1280×820 或室内 360×240）、皮肤与农田
  let curScene = 'TOWN', followHost = true, hostProj = null, hostSkin = 'meadow', lastSceneToast = '';
  const INDOOR_STYLE = {
    WORKSHOP: { wall: '#5C4632', floor: '#C9A77A', accent: '#8A5A34', zh: '木工坊', item: '刨床与工具墙' },
    KILN: { wall: '#6B3E2E', floor: '#B98B6B', accent: '#C4693E', zh: '陶窑', item: '窑炉与陶器架' },
    WEAVING: { wall: '#4A3F63', floor: '#C7B8D6', accent: '#8A5AA8', zh: '织造坊', item: '织机与染缸' },
    SHOP: { wall: '#244A47', floor: '#A8C9C2', accent: '#2F7E78', zh: '巧工阁', item: '柜台与零件柜' },
    STAR: { wall: '#1E2A4A', floor: '#2E3B63', accent: '#3D5DBF', zh: '星象台', item: '望远镜与星图' },
    CAFE_IN: { wall: '#4A3528', floor: '#D8B98F', accent: '#B9803F', zh: '咖啡馆 · 店内', item: '吧台与咖啡桌' },
    CANTEEN_IN: { wall: '#3F4A3A', floor: '#D9C9AE', accent: '#B03A2E', zh: '食堂 · 店内', item: '打饭窗口与餐桌' }
  };
  function isIndoorScene(s) { return !!s && s !== 'TOWN'; }
  function indoorBoundsOk(x, y) { return x >= 20 && x <= 340 && y >= 56 && y <= 226; }
  function switchSceneLocal(target) {
    curScene = target || 'TOWN';
    walkTarget = null; pendingHotspot = null; camInit = false;
    if (isIndoorScene(curScene)) {
      me.x = clamp(me.x, 36, 324); me.y = clamp(me.y, 64, 220);
      if (me.x > 300 || me.y > 224) { me.x = 180; me.y = 196; }
    } else if (me.x < 14 || me.x > 1260 || me.y < 44 || me.y > 808) { me.x = 236; me.y = 182; }
    const fb = $('zxoFollowBtn'); if (fb) fb.textContent = followHost ? '跟随服主·' + (INDOOR_STYLE[curScene] ? INDOOR_STYLE[curScene].zh : '朝夕镇') : '自由逛小镇';
    refreshHud();
  }
  const zooms = [310, 390, 500];
  let walkTarget = null, pendingHotspot = null, nearSpot = null, joyX = 0, joyY = 0;
  const keys = {};
  let farmDirty = false;
  const particles = [];

  function todayIso() { const d = new Date(); return isoOf(d.getFullYear(), d.getMonth() + 1, d.getDate()); }
  function activeBirthdays() {
    const t = todayIso();
    const all = birthdays.concat(customBdays).filter((b, i, a) => b && b.name && a.findIndex(x => x.name === b.name && x.date === b.date) === i);
    const todayB = all.filter(b => b.date === t);
    return previewBirthday ? [previewBirthday].concat(todayB.filter(b => b.name !== previewBirthday.name)) : todayB;
  }

  let toastTimer = null;
  function say(msg) {
    const el = $('zxoToast'); if (!el) return;
    el.textContent = msg; el.style.display = 'block';
    clearTimeout(toastTimer); toastTimer = setTimeout(() => { el.style.display = 'none'; }, 3800);
  }
  function refreshHud() {
    if (!$('zxoWallet')) return;
    const _wEl = $('zxoWallet'), _wTxt = `💰 ${coins()} · 🌱 ${farm.seeds} 种`; if (_wEl && _wEl.textContent !== _wTxt) _wEl.textContent = _wTxt;
    const inScene = [...peers.values()].filter(p => (p.scene || 'TOWN') === curScene).length;
    let hostBit = '';
    if (mode !== 'cloud' && hostProj && hostProj.focus && hostProj.focus.running) {
      const rem = Math.max(0, (hostProj.focus.remainSec || 0) - Math.max(0, Math.floor((Date.now() - (hostProj._recvAt || Date.now())) / 1000)));
      const mm = String(Math.floor(rem / 60)).padStart(2, '0'), ss = String(rem % 60).padStart(2, '0');
      hostBit = ` · 服主专注 ${mm}:${ss}`;
    }
    const _nEl = $('zxoNet'), _nTxt = (connected ? `${mode === 'cloud' ? '云服' : '服主'} · 同场景 ${inScene + 1} 人${hostBit}` : (netErr ? '未连上' : '连接中…')); if (_nEl && _nEl.textContent !== _nTxt) _nEl.textContent = _nTxt;
    const st = $('zxoStatus');
    if (st && isIndoorScene(curScene) && entered) {
      st.textContent = `已同步服主所在室内「${(INDOOR_STYLE[curScene] && INDOOR_STYLE[curScene].zh) || curScene}」 · 摇杆/方向键/点地面移动，和服主及其他同学在这里互相可见`;
    } else if (st && mode !== 'cloud' && hostSkin === 'snow' && entered && curScene === 'TOWN') {
      st.textContent = '服主当前是雪景小镇 · 方向键 / WASD / 左下摇杆移动 · 点地面走路';
    }
  }

  // 顶部快速跳转
  const qjEl = $('zxoQj');
  qjEl.innerHTML = map.quickJumps.map(q => `<button data-jump="${q.id}">${esc(q.zh)}</button>`).join('') +
    `<button data-jump="__party" id="zxoPartyJump" style="display:none;background:#D9774B;color:#fff">🎂 生日派对</button>`;
  qjEl.addEventListener('click', e => {
    if (isIndoorScene(curScene)) { say('你在室内，点顶部「跟随服主」可切换是否跟随服主场景'); return; }
    const b = e.target.closest('[data-jump]'); if (!b) return;
    const id = b.getAttribute('data-jump');
    if (id === '__party') {
      const p = activeBirthdays()[0];
      if (p) { spawnConfetti(me.x, me.y - 20, 50); me.action = '生日快乐!'; me.actionUntil = Date.now() + 5000; walkTo(180, 214); say(`🎂 正在为 ${p.name} 庆祝生日！靠近戴生日帽的 NPC 互动送祝福`); }
      return;
    }
    const q = map.quickJumps.find(x => x.id === id); if (!q) return;
    me.x = q.x; me.y = q.y; walkTarget = null; pendingHotspot = null;
    for (let i = 0; i < 22; i++) particles.push({ x: me.x, y: me.y - 12, vx: (Math.random() - .5) * 60, vy: -Math.random() * 50, life: .8, c: '#DDF26B' });
    forceBeat();
  });
  $('zxoPartyJump').style.display = activeBirthdays().length ? '' : 'none';

  function walkTo(x, y, hotspot) {
    if (isIndoorScene(curScene)) {
      walkTarget = { x: clamp(x, 22, 338), y: clamp(y, 58, 226) };
      pendingHotspot = null;
      return;
    }
    walkTarget = { x: clamp(x, 12, map.width - 12), y: clamp(y, 44, map.height - 10) };
    pendingHotspot = hotspot || null;
  }

  // 键盘与摇杆
  function onKeyDown(e) {
    if (!entered || modalRoot.innerHTML || ['INPUT', 'TEXTAREA'].includes((e.target && e.target.tagName) || '')) return;
    keys[e.key.toLowerCase()] = true;
    if (['arrowup', 'arrowdown', 'arrowleft', 'arrowright', ' '].includes(e.key.toLowerCase())) e.preventDefault();
    if (e.key.toLowerCase() === 'e' || e.key === ' ') doInteract();
  }
  function onKeyUp(e) { keys[e.key.toLowerCase()] = false; }
  if (typeof window !== 'undefined') { window.addEventListener('keydown', onKeyDown); window.addEventListener('keyup', onKeyUp); }

  const joyEl = $('zxoJoy'), knob = $('zxoKnob');
  let joyPointer = null;
  function setJoyFromEvent(e) {
    const r = joyEl.getBoundingClientRect(), cx = r.left + r.width / 2, cy = r.top + r.height / 2, rr = r.width / 2;
    let dx = (e.clientX - cx) / rr, dy = (e.clientY - cy) / rr;
    const len = Math.hypot(dx, dy); if (len > 1) { dx /= len; dy /= len; }
    joyX = dx; joyY = dy;
    knob.style.left = (34 + dx * 34) + 'px'; knob.style.top = (34 + dy * 34) + 'px';
  }
  joyEl.addEventListener('pointerdown', e => { joyPointer = e.pointerId; joyEl.setPointerCapture(e.pointerId); setJoyFromEvent(e); });
  joyEl.addEventListener('pointermove', e => { if (joyPointer === e.pointerId) setJoyFromEvent(e); });
  const endJoy = e => { if (joyPointer !== e.pointerId) return; joyPointer = null; joyX = 0; joyY = 0; knob.style.left = '34px'; knob.style.top = '34px'; };
  joyEl.addEventListener('pointerup', endJoy); joyEl.addEventListener('pointercancel', endJoy);

  function toWorld(clientX, clientY) {
    const r = cv.getBoundingClientRect();
    const scale = Math.min((r.width * dpr) / viewW, (r.height * dpr) / (viewW * 0.66));
    const viewH = (r.height * dpr) / scale;
    return { x: (clientX - r.left) * dpr / scale + camX, y: (clientY - r.top) * dpr / scale + camY };
  }
  cv.addEventListener('pointerdown', e => {
    if (!entered || modalRoot.innerHTML) return;
    const w = toWorld(e.clientX, e.clientY);
    if (isIndoorScene(curScene)) { if (indoorBoundsOk(w.x, w.y)) walkTo(w.x, w.y, null); return; }
    // 点小地图或点附近热点：自动走过去并触发互动（网页端不需要只走不互动的限制）
    const spots = allSpots();
    let best = null, bd = Infinity;
    spots.forEach(s => { const d = Math.hypot(s.x - w.x, s.y - w.y); if (d < Math.max(22, s.r) && d < bd) { best = s; bd = d; } });
    if (best) walkTo(best.apx != null ? best.apx : best.x, best.apy != null ? best.apy : best.y + 16, best);
    else if (waterWalkable(map, w.x, w.y)) walkTo(w.x, w.y, null);
  });

  mini.addEventListener('click', e => {
    if (isIndoorScene(curScene)) return;
    const r = mini.getBoundingClientRect();
    const x = (e.clientX - r.left) / r.width * map.width, y = (e.clientY - r.top) / r.height * map.height;
    me.x = clamp(x, 14, map.width - 14); me.y = clamp(y, 48, map.height - 12); walkTarget = null; forceBeat();
  });

  function allSpots() {
    if (isIndoorScene(curScene)) return [];
    const out = map.hotspots.map(h => ({ id: h.id, x: h.x, y: h.y, r: h.r, zh: h.zh, apx: approachOf(h).x, apy: approachOf(h).y }));
    // 动态 NPC 热点（位置跟随游荡动画，走近按互动就能对话）
    npcEntities().forEach(n => out.push({ id: 'dyn:' + n.key, x: n.x, y: n.y, r: 20, zh: '和' + n.name + '聊天' }));
    activeBirthdays().forEach((b, i) => {
      const pos = birthdayNpcPos(i);
      out.push({ id: 'bday:' + i, x: pos.x, y: pos.y, r: 22, zh: `祝 ${b.name} 生日快乐` });
    });
    return out;
  }
  function approachOf(h) { return approachPointMap(map, h); }

  function npcEntities() {
    const t = performanceNow() / 1000, out = [];
    RESIDENTS.forEach((r, i) => {
      // 快慢交替：走一段停一小会儿再走，像真的在溜达
      const cycle = (t * 0.22 + i * 0.31) % 1;
      const pause = cycle < 0.22;
      const u = pause ? 0.22 : (cycle - 0.22) / 0.78 * 2 * Math.PI;
      const x = r.x + Math.sin(u) * r.rx, y = r.y + Math.cos(u * 2) * r.ry;
      out.push({ key: 'res' + i, name: r.name, color: r.color, x, y, moving: !pause, dir: Math.cos(u) >= 0 ? 1 : -1, line: r.lines[Math.floor(t / 11 + i) % r.lines.length] });
    });
    (map.localNpcs || []).forEach((n, i) => {
      const x = n.x + Math.sin(t * 0.35 + i * 1.7) * n.rx, y = n.y + Math.sin(t * 0.7 + i) * n.ry;
      out.push({ key: 'local:' + n.id, name: n.name, color: n.color, x, y, moving: true, dir: Math.cos(t * 0.35 + i * 1.7) >= 0 ? 1 : -1, line: n.greet, role: n.role, npc: n });
    });
    return out;
  }
  function birthdayNpcPos(i) {
    const a = performanceNow() / 1000 * 0.75 + i * 2.1;
    return { x: 180 + Math.cos(a) * 34, y: 206 + Math.sin(a) * 14 };
  }

  function nearestSpot() {
    let best = null, bd = Infinity;
    for (const s of allSpots()) {
      const d = Math.hypot(s.x - me.x, s.y - me.y);
      if (d < s.r + 14 && d < bd) { best = s; bd = d; }
    }
    return best;
  }

  // ---------------- 互动面板 ----------------
  function showModal(html, bindFn) {
    modalRoot.innerHTML = `<div class="zxo-shade" id="zxoShade"><div class="zxo-card">${html}</div></div>`;
    const shade = $('zxoShade');
    shade.addEventListener('click', e => { if (e.target === shade) closeModal(); });
    if (bindFn) bindFn(shade);
  }
  function closeModal() { modalRoot.innerHTML = ''; }

  function openBoard() {
    const fest = upcomingFestivals();
    const todayF = festivalFor(new Date());
    const bAll = birthdays.concat(customBdays).filter((b, i, a) => b && a.findIndex(x => x.name === b.name && x.date === b.date) === i).sort((a, b) => a.date.localeCompare(b.date));
    showModal(`
      <h2>朝夕镇 · 公告栏</h2>
      <p>节日只在准确日期出现装饰；这里把具体日期、倒计时与玩法写清楚。</p>
      <div style="background:#fff;border-radius:16px;padding:12px;margin-top:10px">
        <b>🎉 节日时间表</b>
        ${todayF ? `<p style="color:#0E8A73"><b>今天正在进行：${esc(todayF.zh)}（${esc(todayF.dateText)}）</b><br>${esc(todayF.act)}</p>` : '<p style="font-size:11.5px">今天是非节日常规日：小镇今天不挂节日字牌，装饰回归日常。</p>'}
        ${fest.map(f => `<div style="display:flex;justify-content:space-between;padding:6px 0;border-top:1px dashed #E4DECF;font-size:12px"><span><b>${esc(f.zh)}</b> · ${esc(f.dateText)}</span><b style="color:#0E8A73">${f.ongoing ? '进行中' : (f.days === 0 ? '就是今天' : f.days + ' 天后')}</b></div>`).join('')}
      </div>
      <div style="background:#FFF7E4;border-radius:16px;padding:12px;margin-top:10px">
        <b>🎂 生日会与专属生日帽 NPC</b>
        <p>${bAll.length ? bAll.map(b => `${esc(b.date.slice(5))} · <b>${esc(b.name)}</b>`).join('　') : '暂未读到生日。网页端可在下面手动添加，安卓服主的手机日历生日会自动同步到这里的浏览器玩家。'}</p>
        <div class="zxo-row">
          <input class="zxo-input" style="width:130px" id="zxoBName" placeholder="寿星名字，如 妈妈" maxlength="10">
          <input class="zxo-input" style="width:140px" type="date" id="zxoBDate" value="${todayIso()}">
          <button class="zxo-btn dark" id="zxoBAdd">添加生日</button>
        </div>
        ${bAll.length ? `<div class="zxo-row">${bAll.slice(0, 6).map(b => `<button class="zxo-btn ghost" data-prevb="${esc(b.name)}" data-bdate="${esc(b.date)}">🎈 预览 ${esc(b.name)} 的生日会</button>`).join('')}</div>` : ''}
      </div>
      <div style="background:#fff;border-radius:16px;padding:12px;margin-top:10px;font-size:12px;line-height:1.65">
        <b>🗺 镇里有什么可玩的？</b>
        <p>东侧 12 块精细农田（种菜、浇水加速、施肥、收获进背包、谷仓卖菜）、套圈摊、镜湖栈桥钓鱼与游船、果园摘苹果、蜂箱取蜜、鸡舍捡蛋、面包房烘焙、书店猜书、夜市长街、火车站旅行明信片、星愿小庙掷圣杯；13 位居民持续散步聊天，实时玩家挥手互动。</p>
      </div>
      <div class="zxo-row" style="justify-content:flex-end"><button class="zxo-btn dark" id="zxoMok">合上公告栏</button></div>
    `, shade => {
      $('zxoMok').onclick = closeModal;
      $('zxoBAdd').onclick = () => {
        const name = $('zxoBName').value.trim().slice(0, 10), date = $('zxoBDate').value;
        if (!name || !date) { say('请填名字和日期'); return; }
        customBdays.push({ name, date }); lsSet('zx_online_bdays_v1', customBdays); openBoard();
        if (date === todayIso()) { previewBirthday = { name, date }; $('zxoPartyJump').style.display = ''; spawnConfetti(180, 190, 60); say(`🎉 已为 ${name} 在广场放好蛋糕、气球和专属生日帽 NPC`); }
      };
      shade.querySelectorAll('[data-prevb]').forEach(b => b.onclick = () => {
        previewBirthday = { name: b.getAttribute('data-prevb'), date: b.getAttribute('data-bdate') };
        closeModal(); $('zxoPartyJump').style.display = ''; me.x = 196; me.y = 214; spawnConfetti(180, 190, 80); forceBeat();
        say(`🎈 生日派对预览已开启：广场上戴生日帽、写着「${previewBirthday.name}」的专属 NPC 正在走动（再点顶部 🎂 按钮随时回来看）`);
      });
    });
  }

  function openFarm(focusIdx) {
    const now = Date.now();
    farm.plots = farm.plots.map(p => settleFarm(p, now)); saveFarm();
    const sel = focusIdx == null ? 0 : focusIdx;
    const p = farm.plots[sel], st = farmStage(p, now), crop = p.c ? cropOf(p.c) : null;
    const glyph = crop ? crop.glyph : '🟫';
    const stateDesc = st < 0 ? '空地：点下面一种种子播下去（消耗 1 粒种子，收菜返还 2 粒）。' :
      st === 0 ? `${crop.zh} · 种子刚埋进土里。浇一次水马上发芽！` :
      st < 4 ? `${crop.glyph} ${crop.zh} · 第 ${st} 阶段（成长度 ${Math.round(p.g * 25)}%）· 浇水可立即加速` :
      `${crop.glyph} ${crop.zh} 熟透啦！点「收获」装进背包。`;
    showModal(`
      <h2>🌾 东侧精细农场 · 第 ${sel + 1} 号菜畦</h2>
      <p>12 块独立地块，每块都有土垄、湿度、围栏、水渠与五个生长阶段。小地图 / 顶部「东侧大农场」可直达。</p>
      <div class="zxo-row" style="font-size:12px"><b>🌱 种子 ${farm.seeds} 粒</b><span>·</span><b>💰 ${coins()} 工分</b></div>
      <div class="zxo-plot-grid">${farm.plots.map((pl, i) => {
        const s2 = farmStage(pl, now); return `<button class="zxo-plot-btn ${i === sel ? 'on' : ''}" data-plot="${i}">${s2 < 0 ? '🟫' : cropOf(pl.c).glyph}<br>#${i + 1} ${s2 < 0 ? '空地' : (s2 === 4 ? '可收!' : '阶段' + s2)}</button>`;
      }).join('')}</div>
      <div style="background:#fff;border-radius:18px;padding:14px;text-align:center">
        <div id="zxoFarmGlyph" style="font-size:54px;line-height:1.2">${glyph}</div>
        <p style="color:#14231D;font-weight:700">${esc(stateDesc)}</p>
        <div style="height:7px;background:#EFEAD9;border-radius:99px;overflow:hidden"><i style="display:block;height:100%;background:#0E8A73;width:${st < 0 ? 0 : Math.round(p.g / 4 * 100)}%"></i></div>
      </div>
      ${st < 0 ? `<div class="zxo-plot-grid" style="grid-template-columns:repeat(3,1fr)">${FarmCrops.map(c => `<button class="zxo-plot-btn" data-plant="${c.id}">${c.glyph} ${c.zh}</button>`).join('')}</div>` : ''}
      <div class="zxo-row">
        ${st >= 0 && st < 4 ? `<button class="zxo-btn dark" id="zxoWater">💧 浇水（立即加速）</button><button class="zxo-btn pale" id="zxoFert">✨ 施肥 2 工分</button>` : ''}
        ${st === 4 ? `<button class="zxo-btn" id="zxoHarvest" style="font-size:14px;padding:11px 20px">🧺 收获 ${crop.zh}</button>` : ''}
        ${st >= 0 ? `<button class="zxo-btn ghost" id="zxoClear">铲除</button>` : ''}
      </div>
      <div class="zxo-row" style="justify-content:flex-end"><button class="zxo-btn pale" id="zxoSellBag">去谷仓卖农产品</button><button class="zxo-btn dark" id="zxoFarmClose">回小镇继续逛</button></div>
    `, () => {
      modalRoot.querySelectorAll('[data-plot]').forEach(b => b.onclick = () => openFarm(parseInt(b.getAttribute('data-plot'), 10)));
      modalRoot.querySelectorAll('[data-plant]').forEach(b => b.onclick = () => {
        const cid = b.getAttribute('data-plant');
        if (farm.seeds <= 0) { say('种子用完啦：去谷仓买种子（3 工分 3 粒），或收菜自动留种'); return; }
        farm.seeds--; farm.plots[sel] = { c: cid, g: 0.08, u: Date.now(), w: false, lw: 0 }; saveFarm(); farmDirty = true;
        say(`🌱 第 ${sel + 1} 号地种下了${cropOf(cid).zh}，点「浇水」看它破土发芽！`); openFarm(sel); forceBeat();
      });
      const wb = $('zxoWater'); if (wb) wb.onclick = () => {
        const r = waterFarm(farm.plots[sel], Date.now()); farm.plots[sel] = r.p; saveFarm(); farmDirty = true;
        if (!r.ok) say('刚浇过水，土还是湿的，等 8 秒后再浇下一瓢'); else say('💧 水珠落进土里，作物肉眼可见地长高了一截！');
        openFarm(sel);
      };
      const fb = $('zxoFert'); if (fb) fb.onclick = () => {
        if (coins() < 2) { say('工分不够 2 分'); return; }
        addCoins(-2); const s = settleFarm(farm.plots[sel], Date.now()); s.g = Math.min(4, s.g + 1.85); s.u = Date.now(); farm.plots[sel] = s; saveFarm(); farmDirty = true;
        say('✨ 有机肥撒下去了，作物蹭蹭往上长！'); openFarm(sel);
      };
      const hb = $('zxoHarvest'); if (hb) hb.onclick = () => {
        const amount = 3 + ((sel * 7 + Date.now() / 60000 | 0) % 2);
        addBag(crop.item, amount); farm.seeds += 2; farm.plots[sel] = { c: '', g: 0, u: Date.now(), w: false, lw: 0 }; saveFarm(); farmDirty = true;
        addCoins(3); spawnConfetti(me.x, me.y - 20, 45);
        say(`${crop.glyph} 收获 ${crop.zh} ×${amount} 已放进背包（并留种 +2，成熟奖励 +3 工分）！去灶台或谷仓都能用`); openFarm(sel);
      };
      const cb = $('zxoClear'); if (cb) cb.onclick = () => { farm.plots[sel] = { c: '', g: 0, u: Date.now(), w: false, lw: 0 }; saveFarm(); openFarm(sel); };
      $('zxoSellBag').onclick = () => openBarn();
      $('zxoFarmClose').onclick = closeModal;
    });
  }

  function openBarn() {
    const sellables = FarmCrops.map(c => ({ id: c.item, zh: c.zh, glyph: c.glyph, price: c.price, n: bagCount(c.item) }));
    showModal(`<h2>🌽 谷仓 · 农产品收购站</h2><p>卖你种出来、摘到的东西换工分（种子也可在这里补给：3 工分买 3 粒）。</p>
      ${sellables.map(s => `<div style="display:flex;align-items:center;background:#fff;border-radius:13px;padding:9px 11px;margin-top:6px;font-size:12px"><span style="font-size:18px;margin-right:8px">${s.glyph}</span><b style="flex:1">${s.zh} ×${s.n}</b><button class="zxo-btn dark" data-sell="${s.id}" data-price="${s.price}" ${s.n ? '' : 'disabled'}>卖 1 得 ${s.price} 分</button></div>`).join('')}
      <div class="zxo-row"><button class="zxo-btn pale" id="zxoBuySeed">🌱 买种子：3 工分 / 3 粒</button><button class="zxo-btn dark" style="margin-left:auto" id="zxoBarnClose">关闭</button></div>`,
      () => {
        $('zxoBarnClose').onclick = closeModal;
        $('zxoBuySeed').onclick = () => { if (coins() < 3) { say('工分不够'); return; } addCoins(-3); farm.seeds += 3; saveFarm(); openBarn(); };
        modalRoot.querySelectorAll('[data-sell]').forEach(b => b.onclick = () => {
          const id = b.getAttribute('data-sell'), price = parseInt(b.getAttribute('data-price'), 10);
          if (bagCount(id) <= 0) return;
          addBag(id, -1); addCoins(price); openBarn(); say(`卖出 1 份，工分 +${price}`);
        });
      });
  }

  let ringGame = null;
  function openRingToss() {
    ringGame = { left: 3, score: 0, pos: 0, targetX: 50, phase: 0, result: '' };
    showModal(`<h2>⭕ 广场套圈摊 · 三圈赢工分</h2><p>圆环会左右摆动，瞄准木桩时按「扔出去」。套中近桩 +4 分，远桩 +8 分！</p>
      <div style="position:relative;height:150px;background:linear-gradient(#BFE6EE,#D9E8C6);border-radius:18px;overflow:hidden">
        <div style="position:absolute;left:27%;bottom:18px;width:12px;height:48px;background:#B9803F;border-radius:6px"></div>
        <div style="position:absolute;left:67%;bottom:18px;width:12px;height:64px;background:#B9803F;border-radius:6px"></div>
        <div id="zxoRingCursor" style="position:absolute;top:26px;width:30px;height:12px;border:3px solid #E8563F;border-radius:50%;transform:translateX(-50%);left:50%"></div>
        <div id="zxoRingResult" style="position:absolute;top:8px;left:10px;font-size:12px;font-weight:700"></div>
      </div>
      <p id="zxoRingStat">剩余 3 圈</p>
      <div class="zxo-row"><button class="zxo-btn dark" id="zxoThrow" style="font-size:14px;padding:10px 20px">扔圈！</button><button class="zxo-btn pale" id="zxoRingDone" style="margin-left:auto">收摊离开</button></div>`,
      () => {
        $('zxoRingDone').onclick = () => { ringGame = null; closeModal(); };
        $('zxoThrow').onclick = () => {
          if (!ringGame || ringGame.left <= 0) return;
          ringGame.left--;
          const peg1 = Math.abs(ringGame.pos - 27) < 7, peg2 = Math.abs(ringGame.pos - 67) < 6;
          if (peg1 || peg2) { const win = peg2 ? 8 : 4; ringGame.score += win; addCoins(win); ringGame.result = peg2 ? '🎯 套中远桩！+8 工分' : '🎯 套中近桩！+4 工分'; }
          else ringGame.result = '差一点点，圈滚到旁边去了';
          const cur = $('zxoRingCursor'); if (cur) cur.style.top = peg1 || peg2 ? '96px' : '116px';
          const rr = $('zxoRingResult'); if (rr) rr.textContent = ringGame.result;
          const st = $('zxoRingStat'); if (st) st.textContent = ringGame.left > 0 ? `还剩 ${ringGame.left} 圈 · 再点「扔圈」（会先把环复位）` : `三圈结束，本局赢 ${ringGame.score} 工分！`;
          const tb = $('zxoThrow'); if (tb && ringGame.left === 0) tb.textContent = '再玩 3 圈（新开局）';
          if (ringGame.left === 0) { tb.onclick = openRingToss; }
        };
      });
    if (!window.__zxRingAnim) {
      window.__zxRingAnim = true;
      const loop = () => {
        if (closed) { window.__zxRingAnim = false; return; }
        if (ringGame && modalRoot.innerHTML) {
          ringGame.phase += 0.035;
          const t = 50 + Math.sin(ringGame.phase) * 34;
          ringGame.pos = t;
          const c = $('zxoRingCursor'); if (c) { c.style.left = t + '%'; if (c.style.top !== '26px' && Math.abs(Math.sin(ringGame.phase)) > 0.05) c.style.top = '26px'; }
        }
        requestAnimationFrame(loop);
      };
      requestAnimationFrame(loop);
    }
  }

  function openFishing() {
    let st = 0, pos = 50, timer = null;
    showModal(`<h2>🎣 湖边钓鱼</h2><p>等浮漂变红「❗ 有鱼咬钩！」时立刻点提竿。钓到的鱼进背包。</p>
      <div id="zxoFishBox" style="height:110px;border-radius:20px;background:#58B7DA;display:flex;align-items:center;justify-content:center;font-size:46px;color:#fff;flex-direction:column"><span id="zxoFishIcon">🌊</span><small id="zxoFishTip" style="font-size:11px;margin-top:6px">水面很平静…</small></div>
      <div class="zxo-row"><button class="zxo-btn dark" id="zxoCast">抛竿</button><button class="zxo-btn" id="zxoReel">提竿！</button><button class="zxo-btn pale" style="margin-left:auto" id="zxoFishClose">收竿</button></div>`,
      () => {
        const clear = () => { if (timer) clearTimeout(timer); timer = null; };
        $('zxoFishClose').onclick = () => { clear(); closeModal(); };
        $('zxoCast').onclick = () => {
          clear(); st = 1; $('zxoFishIcon').textContent = '🎣'; $('zxoFishTip').textContent = '浮漂立住了，耐心等鱼…';
          timer = setTimeout(() => { st = 2; $('zxoFishIcon').textContent = '❗'; $('zxoFishTip').textContent = '咬钩了！现在快提竿！'; timer = setTimeout(() => { if (st === 2) { st = 4; $('zxoFishTip').textContent = '慢了一拍，鱼跑了…点抛竿再来'; } }, 1600); }, 1500 + Math.random() * 1800);
        };
        $('zxoReel').onclick = () => {
          if (st !== 2) { if (st === 1) { clear(); st = 4; $('zxoFishTip').textContent = '提得太早啦，鱼还没咬住钩'; } return; }
          clear(); st = 3; addBag('fish_carp', 1); spawnConfetti(me.x, me.y - 16, 20);
          $('zxoFishIcon').textContent = '🐟'; $('zxoFishTip').textContent = '钓到一条鲫鱼，已放进背包！还可以继续抛竿。';
        };
      });
  }

  // v2.20 互动持久冷却与圣杯/实景动画状态
  let lastAnyInteractMs = 0, lastInteractId = '', lastSameSpotMs = 0;
  const cooldownSayAt = {};
  const SPOT_CD_MS = {
    cat: 20000, fountain: 300000, party_ball: 180000, bench: 120000, windmill: 120000,
    garden: 600000, veggie: 600000, market_veg: 600000, market_store: 600000, night_market: 600000,
    bakery_door: 600000, bookstore_door: 900000, seed_shop: 600000, farm_shed: 900000,
    chest: 86400000, boat: 600000, arena: 480000, orchard_pick: 240000, beehive: 480000, chicken_coop: 300000
  };
  function loadSpotCdMap() { try { return JSON.parse(lsGet('zx_spot_cd_v1', '{}')) || {}; } catch (e) { return {}; } }
  function saveSpotCdMap(m) { lsSet('zx_spot_cd_v1', JSON.stringify(m)); }
  function lsGet(k, d) { try { return localStorage.getItem(k) || d; } catch (e) { return d; } }

  function openJiaoCup() {
    const cvId = 'zxJiaoCv' + Date.now();
    let busy = false, res = null, raf = 0, t0 = 0;
    const jKey = 'zx_jiao_state_v1';
    function jState() { try { return JSON.parse(lsGet(jKey, '{}')) || {}; } catch (e) { return {}; } }
    function saveJ(s) { lsSet(jKey, JSON.stringify(s)); }
    showModal(`<h2>🏮 星愿小庙 · 抛掷圣杯</h2><p style="font-size:12px;color:#52615B;margin:4px 0 8px">心里默念一件事：一正一反是「圣杯」，两平面是「笑杯」，两凸面是「阴杯」。</p>
      <canvas id="${cvId}" width="560" height="300" style="width:100%;height:auto;border-radius:16px;display:block"></canvas>
      <div id="zxJiaoMsg" style="margin:10px 0;font-size:13px;font-weight:700;color:#0E7C66;line-height:1.55">今天已求 ${(jState().count || 0)} 次 · 每日圣杯福缘工分上限 +9</div>
      <div class="zxo-row"><button class="zxo-btn dark" id="zxJiaoBtn" style="flex:1;background:#B91C1C;color:#fff">掷圣杯</button><button class="zxo-btn pale" id="zxJiaoClose">离开</button></div>`,
      () => {
        const c = $(cvId); if (!c) return;
        const ctx2 = c.getContext('2d');
        function drawCup(x, y, r, flatUp, rot) {
          ctx2.save(); ctx2.translate(x, y); ctx2.rotate(rot || 0);
          ctx2.fillStyle = 'rgba(0,0,0,.28)'; ctx2.beginPath(); ctx2.ellipse(0, r * 0.58, r * 0.9, r * 0.22, 0, 0, Math.PI * 2); ctx2.fill();
          if (flatUp) {
            ctx2.fillStyle = '#B5653A'; ctx2.beginPath(); ctx2.ellipse(0, 0, r, r * 0.52, 0, 0, Math.PI * 2); ctx2.fill();
            ctx2.fillStyle = '#D68A56'; ctx2.beginPath(); ctx2.ellipse(0, 0, r * 0.78, r * 0.36, 0, 0, Math.PI * 2); ctx2.fill();
          } else {
            ctx2.fillStyle = '#A85630'; ctx2.beginPath(); ctx2.moveTo(-r, r * 0.35); ctx2.quadraticCurveTo(0, -r * 0.95, r, r * 0.35); ctx2.quadraticCurveTo(0, r * 0.05, -r, r * 0.35); ctx2.fill();
          }
          ctx2.restore();
        }
        function render(animP) {
          const w = c.width, h = c.height;
          const g = ctx2.createLinearGradient(0, 0, 0, h); g.addColorStop(0, '#7B1E26'); g.addColorStop(1, '#5E141C');
          ctx2.fillStyle = g; ctx2.fillRect(0, 0, w, h);
          ctx2.strokeStyle = 'rgba(255,216,107,.6)'; ctx2.lineWidth = 3; ctx2.strokeRect(14, 14, w - 28, h - 28);
          // 香炉与青烟
          ctx2.fillStyle = '#8D7B5A'; ctx2.beginPath(); ctx2.ellipse(80, 240, 26, 14, 0, 0, Math.PI * 2); ctx2.fill();
          const nowS = Date.now() / 1000;
          for (let k = 0; k < 5; k++) { const ph = (nowS * 0.35 + k / 5) % 1; ctx2.fillStyle = 'rgba(255,255,255,' + (0.2 * (1 - ph)) + ')'; ctx2.beginPath(); ctx2.arc(80 + Math.sin(ph * 6 + k) * 8, 218 - ph * 90, 6 + ph * 12, 0, Math.PI * 2); ctx2.fill(); }
          const faces = res ? [res.a, res.b] : [true, true];
          for (let i = 0; i < 2; i++) {
            const bx = w * 0.52 + (i === 0 ? -52 : 52), by = h * 0.62;
            if (animP < 1) {
              const arc = Math.sin(animP * Math.PI) * 110, rot = (1 - animP) * 8 * (i ? -1 : 1);
              drawCup(bx + Math.sin(animP * 12 + i) * 16, by - arc, 34, animP < 0.5 ? (i === 0) : (res ? faces[i] : true), rot);
            } else {
              drawCup(bx, by, 34, faces[i], 0);
            }
          }
        }
        render(1);
        const btn = $('zxJiaoBtn'), msg = $('zxJiaoMsg');
        if (btn) btn.onclick = () => {
          if (busy) return;
          const st = jState(); const now = Date.now();
          const left = 15000 - (now - (st.last || 0));
          if (left > 0) { if (msg) msg.textContent = `圣杯刚落定，再等 ${Math.ceil(left / 1000)} 秒再掷下一回`; return; }
          st.last = now;
          const a = Math.random() < 0.5, b = Math.random() < 0.5;
          const type = a !== b ? 'sheng' : (a ? 'xiao' : 'yin');
          const bonus = (type === 'sheng' && (st.bonusDate !== todayIso() || (st.bonus || 0) < 9)) ? 3 : 0;
          if (bonus > 0) { st.bonusDate = todayIso(); st.bonus = (st.bonusDate === todayIso() ? (st.bonus || 0) : 0) + bonus; }
          st.count = (st.countDate === todayIso() ? (st.count || 0) : 0) + 1; st.countDate = todayIso();
          saveJ(st);
          res = { a, b, type }; busy = true; t0 = performance.now();
          const tick = (ts) => {
            const p = Math.min(1, (ts - t0) / 1000);
            render(p);
            if (p < 1) raf = requestAnimationFrame(tick);
            else {
              busy = false;
              const info = type === 'sheng' ? ['圣杯 · 一阴一阳 诸事顺遂', '方向对路，先把第一步落地去推进！'] : (type === 'xiao' ? ['笑杯 · 双阳面 一笑而过', '信息还不够，把问题拆小一点再试。'] : ['阴杯 · 双阴面 稍安勿躁', '时机未到，先缓一缓再出发。']);
              if (msg) msg.textContent = info[0] + ' — ' + info[1] + (bonus > 0 ? `（福缘 +${bonus} 工分）` : '');
              if (bonus > 0) { addCoins(bonus); playWebSfxSafe(); }
            }
          };
          raf = requestAnimationFrame(tick);
        };
        const cls = $('zxJiaoClose'); if (cls) cls.onclick = () => { cancelAnimationFrame(raf); closeModal(); };
      });
  }
  function playWebSfxSafe() { try { playSfx && playSfx('coin'); } catch (e) {} }

  // 网页实景沉浸动画播放器（车厢 / 舷窗 / 公路 / 影院），Canvas rAF 满帧播放，结束只回调一次
  function playImmersiveScene(kind, title) {
    if (window.__zxJourneyActive) return;
    window.__zxJourneyActive = true;
    const cid = 'zxJourneyCv' + Date.now();
    let raf = 0, done = false;
    const dur = kind === 'plane' ? 16000 : 14000;
    showModal(`<h2>${kind === 'train' ? '🚄 高铁车厢 · 窗外飞驰' : kind === 'plane' ? '✈️ 飞机舷窗 · 云海机翼' : kind === 'bus' ? '🚌 旅行大巴 · 公路远山' : '🎬 影院观众席 · 巨幕放映'}</h2>
      <canvas id="${cid}" width="720" height="400" style="width:100%;height:auto;border-radius:16px;background:#10231F;display:block"></canvas>
      <div style="font-size:12px;color:#5B6E65;margin:8px 0">${esc(title || '今日行程实景')} · 动画播放中，看完自动回到小镇</div>
      <div class="zxo-row" style="justify-content:flex-end"><button class="zxo-btn dark" id="zxJourneySkip">直接完成，返回小镇</button></div>`,
      () => {
        const c = $(cid); if (!c) { window.__zxJourneyActive = false; return; }
        const x2 = c.getContext('2d');
        const t0 = performance.now();
        function finish(msg) {
          if (done) return; done = true;
          window.__zxJourneyActive = false;
          cancelAnimationFrame(raf);
          closeModal();
          if (msg) say(msg);
        }
        const sk = $('zxJourneySkip'); if (sk) sk.onclick = () => finish('已结束本次实景体验，回到小镇～');
        function frame(nowMs) {
          if (done) return;
          const p = Math.min(1, (nowMs - t0) / dur);
          const t = p * dur / 1000, w = c.width, h = c.height;
          x2.clearRect(0, 0, w, h);
          if (kind === 'train') {
            const g = x2.createLinearGradient(0, 0, 0, h); g.addColorStop(0, '#EEF2F5'); g.addColorStop(1, '#BAC8D4');
            x2.fillStyle = g; x2.fillRect(0, 0, w, h);
            x2.fillStyle = '#6E8191'; x2.fillRect(w * 0.28, h * 0.18, w * 0.64 + 14, h * 0.5 + 14);
            x2.save(); x2.beginPath(); x2.rect(w * 0.28, h * 0.18, w * 0.64, h * 0.5); x2.clip();
            x2.fillStyle = '#8ED0F7'; x2.fillRect(w * 0.28, h * 0.18, w * 0.64, h * 0.5);
            x2.fillStyle = '#7BAE9C'; for (let i = 0; i < 8; i++) { const mx = w * 0.28 + ((i * 180 - p * 2400) % 1100 + 1100) % 1100; x2.beginPath(); x2.moveTo(mx, h * 0.55); x2.lineTo(mx + 70, h * 0.30); x2.lineTo(mx + 140, h * 0.55); x2.fill(); }
            x2.fillStyle = '#8CCB6E'; x2.fillRect(w * 0.28, h * 0.55, w * 0.64, h * 0.13);
            for (let i = 0; i < 12; i++) { const tx = w * 0.92 - ((p * 18000 + i * 130) % 1200); x2.fillStyle = i % 3 === 0 ? '#6E7B83' : '#4D9A58'; if (i % 3 === 0) x2.fillRect(tx, h * 0.25, 4, h * 0.33); else { x2.beginPath(); x2.arc(tx, h * 0.53, 18, 0, Math.PI * 2); x2.fill(); } }
            x2.restore();
            x2.fillStyle = '#C9D5DF'; x2.fillRect(0, h * 0.68, w, h * 0.32);
            x2.fillStyle = '#3E6B89'; x2.fillRect(w * 0.08, h * 0.48, w * 0.2, h * 0.4); x2.fillRect(w * 0.76, h * 0.48, w * 0.2, h * 0.4);
            x2.fillStyle = '#4E8B7E'; x2.beginPath(); x2.arc(w * 0.43, h * 0.84, 44, 0, Math.PI * 2); x2.fill();
            x2.fillStyle = '#F5CDA6'; x2.beginPath(); x2.arc(w * 0.43, h * 0.62, 22, 0, Math.PI * 2); x2.fill();
            x2.fillStyle = '#3A2A22'; x2.beginPath(); x2.arc(w * 0.43, h * 0.60, 22, Math.PI, 0); x2.fill();
          } else if (kind === 'plane') {
            x2.fillStyle = '#E8E2D6'; x2.fillRect(0, 0, w, h);
            const ox = w * 0.6, oy = h * 0.44, rx = w * 0.22, ry = h * 0.34;
            x2.fillStyle = '#B4AEA2'; x2.beginPath(); x2.ellipse(ox, oy, rx + 16, ry + 16, 0, 0, Math.PI * 2); x2.fill();
            x2.save(); x2.beginPath(); x2.ellipse(ox, oy, rx, ry, 0, 0, Math.PI * 2); x2.clip();
            const g = x2.createLinearGradient(0, oy - ry, 0, oy + ry); g.addColorStop(0, '#2B5BA8'); g.addColorStop(0.6, '#6FA8E8'); g.addColorStop(1, '#F6C99E');
            x2.fillStyle = g; x2.fillRect(ox - rx, oy - ry, rx * 2, ry * 2);
            x2.fillStyle = '#D9DFE8'; x2.beginPath(); x2.moveTo(ox - rx, oy + ry * 0.6); x2.lineTo(ox + rx * 0.35, oy + ry * 0.15); x2.lineTo(ox + rx * 0.45, oy + ry * 0.5); x2.closePath(); x2.fill();
            for (let i = 0; i < 16; i++) { const cx = ox + rx - ((p * 900 + i * 90) % 1000); const cy = oy + ry * (0.3 + (i % 4) * 0.18); x2.fillStyle = 'rgba(255,255,255,.82)'; x2.beginPath(); x2.arc(cx, cy, 22 + (i % 3) * 8, 0, Math.PI * 2); x2.fill(); }
            x2.restore();
            x2.fillStyle = '#2E3E6E'; x2.fillRect(w * 0.08, h * 0.42, w * 0.28, h * 0.5);
            x2.fillStyle = '#2C2220'; x2.beginPath(); x2.arc(w * 0.22, h * 0.52, 26, 0, Math.PI * 2); x2.fill();
          } else if (kind === 'bus') {
            x2.fillStyle = '#9AD2F5'; x2.fillRect(0, 0, w, h * 0.45);
            x2.fillStyle = '#86BD76'; x2.fillRect(0, h * 0.45, w, h * 0.55);
            x2.fillStyle = '#4B525A'; x2.beginPath(); x2.moveTo(w * 0.47, h * 0.45); x2.lineTo(w * 0.53, h * 0.45); x2.lineTo(w * 0.92, h); x2.lineTo(w * 0.08, h); x2.fill();
            x2.fillStyle = '#FFE47A'; for (let i = 0; i < 9; i++) { const u = (p * 24 + i / 9) % 1; const y = h * 0.45 + u * u * h * 0.55; x2.fillRect(w * 0.5 - (2 + u * 6), y, 4 + u * 12, 3 + u * 14); }
            x2.fillStyle = '#263238'; x2.fillRect(0, 0, w, 20); x2.fillRect(0, h * 0.88, w, h * 0.12);
          } else {
            x2.fillStyle = '#140D22'; x2.fillRect(0, 0, w, h);
            const g = x2.createLinearGradient(w * 0.5, 0, w * 0.5, h * 0.65); g.addColorStop(0, 'rgba(255,244,214,.28)'); g.addColorStop(1, 'rgba(255,244,214,.04)');
            x2.fillStyle = g; x2.beginPath(); x2.moveTo(w * 0.48, 0); x2.lineTo(w * 0.52, 0); x2.lineTo(w * 0.88, h * 0.64); x2.lineTo(w * 0.12, h * 0.64); x2.closePath(); x2.fill();
            x2.fillStyle = '#FFF6E5'; x2.fillRect(w * 0.12, h * 0.1, w * 0.76, h * 0.52);
            if (p < 0.5) { x2.fillStyle = '#2E7D9B'; x2.fillRect(w * 0.12, h * 0.4, w * 0.76, h * 0.22); x2.fillStyle = '#FFB27A'; x2.fillRect(w * 0.12, h * 0.1, w * 0.76, h * 0.3); x2.fillStyle = '#FFF3C4'; x2.beginPath(); x2.arc(w * 0.5, h * 0.38, 32, 0, Math.PI * 2); x2.fill(); }
            else { x2.fillStyle = '#182448'; x2.fillRect(w * 0.12, h * 0.1, w * 0.76, h * 0.52); x2.fillStyle = '#253354'; for (let b = 0; b < 9; b++) x2.fillRect(w * (0.12 + b * 0.084), h * (0.42 - (b % 3) * 0.06), w * 0.08, h * 0.2); }
            for (let r = 0; r < 3; r++) for (let c = 0; c < 6; c++) { x2.fillStyle = '#7A1E32'; x2.fillRect(w * (0.04 + c * 0.165), h * (0.72 + r * 0.09), w * 0.14, h * 0.1); }
          }
          // 进度条
          x2.fillStyle = 'rgba(0,0,0,.45)'; x2.fillRect(0, h - 8, w, 8);
          x2.fillStyle = '#DDF26B'; x2.fillRect(0, h - 8, w * p, 8);
          if (p < 1 && !done) raf = requestAnimationFrame(frame);
          else if (!done) finish('🎉 实景旅程体验完成，已回到小镇！');
        }
        raf = requestAnimationFrame(frame);
      });
  }
  window.ZhaoxiJourney = { open: playImmersiveScene, openJiao: openJiaoCup };

  function interactSpot(s) {
    const id = s.id;
// 幂等与冷却门控（v2.20）：全局 650ms 节流 + 同点 1.2s 节流 + 各热区持久业务冷却（localStorage 记忆）
    const nowG = Date.now();
    if (nowG - lastAnyInteractMs < 650) return;
    if (id === lastInteractId && nowG - lastSameSpotMs < 1200) return;
    const cdMs = SPOT_CD_MS[id] || 0;
    if (cdMs > 0) {
      const cdMap = loadSpotCdMap();
      const left = (cdMap[id] || 0) + cdMs - nowG;
      if (left > 0) {
        if (nowG - (cooldownSayAt[id] || 0) > 15000) {
          cooldownSayAt[id] = nowG;
          say(`刚去过啦，还要等约 ${Math.ceil(left / 60000)} 分钟再来～`);
        }
        return;
      }
      cdMap[id] = nowG;
      saveSpotCdMap(cdMap);
    }
    lastAnyInteractMs = nowG; lastInteractId = id; lastSameSpotMs = nowG;    if (id === 'shrine') return openJiaoCup();
    if (id === 'notice') return openBoard();
    if (id.indexOf('plot_') === 0) return openFarm(parseInt(id.slice(5), 10) || 0);
    if (id === 'local:tian' || id === 'farm_board') return openFarm(0);
    if (id === 'barn') return openBarn();
    if (id === 'ring_toss') return openRingToss();
    if (id === 'pond' || id === 'pier') return openFishing();
    if (id.indexOf('bday:') === 0) {
      const b = activeBirthdays()[parseInt(id.slice(5), 10) || 0]; if (!b) return;
      const key = 'bday_' + todayIso() + '_' + b.name;
      if (!dailyClaim[key]) { dailyClaim[key] = true; lsSet('zx_online_daily_v1', dailyClaim); addCoins(5); }
      me.action = '祝' + b.name + '生日快乐!'; me.actionUntil = Date.now() + 6000;
      spawnConfetti(birthdayNpcPos(0).x, 190, 80); forceBeat();
      say(`🎂 你大声祝 ${b.name} 生日快乐！彩色纸屑飞满了广场（生日祝福 +5 工分，每日每人一次）`);
      return;
    }
    if (id.indexOf('dyn:') === 0 || id.indexOf('local:') === 0) {
      const key = id.replace('dyn:', '').replace('local:', '');
      const n = npcEntities().find(e => e.key === key || e.key === 'local:' + key);
      if (!n) return;
      me.action = '👋'; me.actionUntil = Date.now() + 3500;
      if (n.npc) return openNpcShop(n.npc);
      say(`${n.name}：「${n.line}」`);
      return;
    }
    const simple = {
      door_workshop: ['🪵 木工坊', '刨床正在嗡嗡运转。专注开始后来这里开工，就能一边计时一边攒工分。', () => { if (!me.focusing) startFocus25(); closeModal(); }],
      door_kiln: ['🏺 陶窑', '窑火映得脸暖暖的，架上摆满了大家用专注换的粗陶杯和花瓶。'],
      door_weaving: ['🧵 织造坊', '梭子来回穿梭，咔哒咔哒地织出新布。'],
      door_shop: ['⚙️ 巧工阁', '老匠正在修一只八音盒：「器物用旧了，擦擦油还能陪你很久。」'],
      door_star: ['🔭 星象台', '今晚能看到猎户座的三颗腰带星，流星划过时许个愿吧。'],
      library: ['📚 图书馆', '小禾在整理书架。你翻了一页植物图鉴，认识了 3 种叶子。（阅读灵感 +3 工分）', () => addCoins(3)],
      cafe: ['☕ 咖啡馆', '点了一杯热美式，苦味干净，脑子一下子清醒了。', () => addCoins(-1)],
      canteen: ['🍚 食堂', '今日窗口有番茄炒蛋盖饭、阳春面和紫菜蛋花汤，热腾腾冒香气。'],
      dorm: ['🏠 宿舍', '书桌台灯暖暖的，床铺叠得整整齐齐，适合午休。'],
      bench: ['🪑 长椅', '你坐下来歇了 1 分钟，风从广场吹过，远处传来居民聊天的笑声。'],
      music_bench: ['🎵 听风长椅', '有人在长椅旁放了一小段轻音乐，闭眼听着很放松。'],
      cafe_buy: ['☕ 外带咖啡', '买了杯外带咖啡，咖啡香装进背包。', () => { addBag('coffee_cup', 1); }],
      cat: ['🐱 广场小猫', '小猫蹭了蹭你的裤脚，呼噜呼噜翻了个身，露出软软的肚皮。'],
      fountain: ['⛲ 许愿喷泉', '你往喷泉池里投下一枚心愿，三层水弧在阳光里闪了一下，溅起一道小彩虹。', () => spawnConfetti(256, 176, 25)],
      arcade: ['🎮 游戏厅', '霓虹灯闪个不停：里面有 2048、舒尔特变种和色词干扰。', () => { if (opts.onOpenArcade) { closeModal(); opts.onOpenArcade(); } }],
      garden: ['🌼 花圃', '采到了几朵带着露水的小野花，放进背包可以送给喜欢的居民。', () => addBag('flower', 2)],
      veggie: ['🥬 老菜畦', '摘了一把新鲜时蔬。想看更细致的 12 块大地，点顶部「东侧大农场」。', () => addBag('greens', 1)],
      market_veg: ['🍅 菜摊', '番茄、青菜、胡萝卜摆得整整齐齐，阿满帮你挑了最新鲜的一把。', () => addBag('tomato', 1)],
      market_store: ['🥚 粮肉铺', '鸡蛋、米面、鸡腿都是家常价，买一袋鸡蛋放进背包。', () => addBag('egg', 2)],
      night_market: ['🏮 东门夜市', '烤红薯、糖炒栗子和关东煮的热气把整条街熏得暖洋洋。买了一串糖葫芦！', () => addCoins(-2)],
      bakery_door: ['🍞 麦香面包房', '刚出炉的蜂蜜小面包装进了纸袋，还带着炉温。', () => { addBag('bread', 1); say('🍞 买到蜂蜜小面包 +1（可在背包吃掉或送麦麦）'); }],
      bookstore_door: ['📖 旧时光书店', '买到一本二手诗集，扉页还有前任主人的铅笔批注。（专注灵感 +2 工分）', () => addCoins(2)],
      seed_shop: ['🌷 小鹿种子花房', '小鹿送了你一包花种和 2 粒农场种子，种在园里一定好看。', () => { farm.seeds += 2; saveFarm(); refreshHud(); }],
      chest: ['🎁 林间旧宝箱', '箱盖吱呀一声打开，里面躺着星砂、小齿轮和几块木料！', () => { addBag('star_sand', 1); addBag('gear', 1); addCoins(5); }],
      boat: ['🚣 镜湖小船', '你划着小船绕湖半圈，水波一圈圈荡开，湖面倒映着晚霞。', () => { spawnConfetti(980, 355, 24); say('🚣 小船在镜湖上轻轻摇荡，把烦恼留在了岸边。'); }],
      arena: ['🏃 东操场', '绕着红色跑道跑了三圈，耳机里放着喜欢的歌，出了一身畅快的汗。', () => { spawnConfetti(me.x, me.y - 20, 30); addCoins(3); }],
      windmill: ['🌬 风车丘', '大风车吱呀吱呀转个不停，站在小坡上看得到整座朝夕镇。'],
      orchard_pick: ['🍎 苹果园', '踮起脚摘了枝头最红的两个苹果，擦一擦就能吃。', () => { addBag('apple', 2); say('🍎 摘了 2 个脆苹果放进背包！'); }],
      beehive: ['🐝 蜂箱', '小蜜蜂绕着蜂箱嗡嗡飞，你小心打开副盖，割下一小块金黄的百花蜜。', () => { addBag('honey', 1); say('🍯 收获百花蜂蜜 +1'); }],
      chicken_coop: ['🐔 鸡舍', '母鸡刚在草窝里下了温热的鸡蛋，捡起两枚放进小篮子。', () => { addBag('egg', 2); say('🥚 捡到新鲜鸡蛋 +2'); }],
      farm_shed: ['🧰 农具小屋', '锄头、洒水壶、竹篮挂在木墙上。管理员帮你补满了基础种子袋。', () => { farm.seeds = Math.max(farm.seeds, 5); saveFarm(); refreshHud(); }],
      station: ['🚉 朝夕火车站', '阿站递给你一张旅行明信片：远方有海、有梧桐大道、有热气腾腾的火锅。', () => { openStation(); }],
      shrine: ['🏮 星愿小庙', '庙前铜炉青烟袅袅升起。社婆婆递来一支上上签：「专注做好眼前这一件，好事自然发生。」', () => { addCoins(5); spawnConfetti(1175, 112, 40); }],
    };
    if (id.indexOf('local:') === 0) {
      const npc = map.localNpcs.find(n => 'local:' + n.id === id); if (npc) return openNpcShop(npc);
    }
    const item = simple[id];
    if (item) {
      if (id === 'arcade' && !opts.onOpenArcade) { say('🎮 游戏厅：在朝夕主 App / 正式网页版的「专注」页可直接打开 2048 等游戏'); return; }
      showModal(`<h2>${item[0]}</h2><p style="font-size:13px;line-height:1.75;color:#14231D">${esc(item[1])}</p>${item[2] && opts.onOpenTrip && id === 'station' ? '<button class="zxo-btn dark" id="zxoTripBtn">🧭 排一段真实出行（通勤+碎片）</button>' : ''}<div class="zxo-row" style="justify-content:flex-end"><button class="zxo-btn dark" id="zxoSok">真好，继续逛</button></div>`,
        () => { $('zxoSok').onclick = closeModal; const t = $('zxoTripBtn'); if (t) t.onclick = () => { closeModal(); opts.onOpenTrip(); }; });
      if (item[2]) item[2]();
    }
  }

  function openNpcShop(npc) {
    if (npc.role === 'farm') return openFarm(0);
    if (npc.role === 'station') return openStation();
    if (npc.role === 'shrine') {
      const signs = ['上上签 · 今天适合攻克最难的那道题', '中吉签 · 慢慢来，反复打磨就发光', '小吉签 · 宜出门晒晒太阳，灵感在路上', '大吉签 · 坚持的事情会在月底给你回音'];
      const s = signs[Math.floor(Date.now() / 60000) % signs.length];
      return showModal(`<h2>🏮 社婆婆 · 今日小签</h2><p style="font-size:15px;font-weight:700;color:#14231D;background:#FFF3D6;padding:16px;border-radius:16px">${esc(s)}</p><p>「${esc(npc.greet)}」</p><div class="zxo-row" style="justify-content:flex-end"><button class="zxo-btn dark" id="zxoPoOk">借您吉言</button></div>`, () => { $('zxoPoOk').onclick = () => { const pk = 'po_bless_' + todayIso(); if (!dailyClaim[pk]) { dailyClaim[pk] = true; lsSet('zx_online_daily_v1', dailyClaim); addCoins(3); } closeModal(); }; });
    }
    if (npc.role === 'bakery') {
      return showModal(`<h2>🍞 麦麦的面包房</h2><p>「${esc(npc.greet)}」</p><div class="zxo-row"><button class="zxo-btn dark" id="zxoBuyBread">🍞 买蜂蜜小面包（5 工分）</button><button class="zxo-btn pale" id="zxoGiftMai">送麦麦一朵小花</button><button class="zxo-btn ghost" id="zxoMaiClose">先不买了</button></div>`,
        () => {
          $('zxoBuyBread').onclick = () => { if (coins() < 5) { say('工分不够 5 分'); return; } addCoins(-5); addBag('bread', 1); say('🍞 热乎乎的蜂蜜小面包装进了纸袋（背包 +1）'); closeModal(); };
          $('zxoGiftMai').onclick = () => { addBag('flower', -1); me.action = '❤️'; me.actionUntil = Date.now() + 4000; spawnConfetti(me.x, me.y - 20, 20); say('麦麦笑着把小花别在围裙上：「真好看，谢谢你！」'); closeModal(); };
          $('zxoMaiClose').onclick = closeModal;
        });
    }
    return showModal(`<h2>🌷 小鹿的花房</h2><p>「${esc(npc.greet)}」</p><div class="zxo-row"><button class="zxo-btn dark" id="zxoLuSeed">领 2 粒农场种子</button><button class="zxo-btn pale" id="zxoLuClose">谢谢小鹿</button></div>`, () => { $('zxoLuSeed').onclick = () => { farm.seeds += 2; saveFarm(); refreshHud(); say('🌱 拿到小鹿送的 2 粒种子'); closeModal(); }; $('zxoLuClose').onclick = closeModal; });
  }

  function openStation() {
    const places = [
      ['青岛 · 海风与栈桥', '🌊', '海浪拍着礁石，风里都是咸味。'], ['南京 · 梧桐大道', '🍂', '阳光透过梧桐叶，在地上碎成一地金币。'],
      ['苏州 · 平江路水巷', '🛶', '摇橹船慢慢划过石桥，茶馆飘出评弹声。'], ['成都 · 巷子里的火锅', '🌶️', '红汤翻滚，毛肚七上八下刚刚好。'],
      ['北京 · 初雪的红墙', '❄️', '雪落在琉璃瓦上，安静得能听见脚步声。'],
    ];
    const cards = lsGet('zx_online_postcards_v1', []);
    showModal(`<h2>🚉 朝夕火车站 · 旅行明信片</h2><p>买张 8 工分的车票，坐上像素慢车去看一处风景；已收集 ${cards.length}/5 张明信片。</p>
      <div class="zxo-plot-grid" style="grid-template-columns:repeat(2,1fr)">${places.map((p, i) => `<button class="zxo-plot-btn" data-dest="${i}" style="padding:12px;text-align:left">${p[1]} <b>${p[0]}</b><br><small style="font-weight:400;color:#53625B">${cards.includes(p[0]) ? '已集齐 ✓' : '车票 8 工分'}</small></button>`).join('')}</div>
      ${opts.onOpenTrip ? '<button class="zxo-btn dark" id="zxoRealTrip">🧭 顺便排一段真实出行（高德通勤 + 路上碎片）</button>' : ''}
      <div class="zxo-row" style="justify-content:flex-end"><button class="zxo-btn pale" id="zxoStClose">回到站台</button></div>`, () => {
      $('zxoStClose').onclick = closeModal;
      const rt = $('zxoRealTrip'); if (rt) rt.onclick = () => { closeModal(); opts.onOpenTrip(); };
      modalRoot.querySelectorAll('[data-dest]').forEach(b => b.onclick = () => {
        const p = places[parseInt(b.getAttribute('data-dest'), 10)];
        if (coins() < 8) { say('车票需要 8 工分，先专注一会或卖菜攒工分吧'); return; }
        addCoins(-8); if (!cards.includes(p[0])) { cards.push(p[0]); lsSet('zx_online_postcards_v1', cards); }
        addCoins(10); spawnConfetti(me.x, me.y - 20, 60);
        showModal(`<div style="text-align:center;font-size:54px">${p[1]}</div><h2 style="text-align:center">${p[0]}</h2><p style="text-align:center;font-size:13px;color:#14231D">${p[2]}</p><p style="text-align:center;color:#0E8A73;font-weight:700">旅行纪念 +10 灵感工分 · 明信片已夹进你的收藏册</p><div class="zxo-row" style="justify-content:center"><button class="zxo-btn dark" id="zxoBackSt">乘车回镇</button></div>`, () => { $('zxoBackSt').onclick = () => openStation(); });
      });
    });
  }

  const _origOpenStationImpl = openStation;
  openStation = function () {
    _origOpenStationImpl();
    try {
      const modalBox = document.querySelector('.zxo-modal, .modal-card, [class*="modal"]') || modalRoot;
      const row = document.createElement('div');
      row.style.cssText = 'margin-top:10px;padding:10px;border-radius:14px;background:#F2F7F4;border:1px solid #D5E6DC';
      row.innerHTML = `<div style="font-size:12px;font-weight:700;color:#166A58;margin-bottom:6px">🚄 行程实景体验（点一下直接进车厢 / 舷窗 / 影院）</div><div class="zxo-row" style="flex-wrap:wrap;gap:6px">
        <button class="zxo-btn dark" data-zj="train" style="flex:1;font-size:12px">🚄 高铁车厢</button>
        <button class="zxo-btn dark" data-zj="plane" style="flex:1;font-size:12px">✈️ 飞机舷窗</button>
        <button class="zxo-btn dark" data-zj="bus" style="flex:1;font-size:12px">🚌 旅行大巴</button>
        <button class="zxo-btn dark" data-zj="cinema" style="flex:1;font-size:12px">🎬 影院看片</button></div>`;
      if (modalBox) {
        modalBox.appendChild(row);
        row.querySelectorAll('[data-zj]').forEach(b => b.onclick = () => { const k = b.getAttribute('data-zj'); closeModal(); setTimeout(() => playImmersiveScene(k, '车站实景直达'), 80); });
      }
    } catch (e) {}
  };

  function doInteract() { const s = nearestSpot(); if (s) interactSpot(s); else say('再走近一点：靠近居民、门、菜畦或招牌后按「互动」'); }
  $('zxoAct').onclick = doInteract;
  $('zxoBoard').onclick = openBoard;
  $('zxoFarmBtn').onclick = () => openFarm(0);
  $('zxoZoom').onclick = () => { zoomIdx = (zoomIdx + 1) % zooms.length; viewW = zooms[zoomIdx]; say('视野范围：' + (zoomIdx === 0 ? '近景沉浸' : zoomIdx === 1 ? '标准' : '广角看大地图')); };
  const fbBtn = $('zxoFollowBtn');
  if (fbBtn) fbBtn.onclick = () => {
    followHost = !followHost;
    if (followHost && hostProj) applyHostProjection(hostProj);
    else { fbBtn.textContent = '自由逛小镇'; if (isIndoorScene(curScene)) switchSceneLocal('TOWN'); say(followHost ? '已恢复跟随服主场景' : '已切为自由逛（不自动切场景，仍可互相看到同场景的人）'); }
  };
  if ($('zxoClose')) $('zxoClose').onclick = () => destroy();
  modalRoot.addEventListener('click', e => { const b = e.target.closest('[data-em]'); if (b) sendEmote(b.getAttribute('data-em')); });
  wrap.querySelectorAll('[data-em]').forEach(b => b.onclick = () => sendEmote(b.getAttribute('data-em')));
  $('zxoFocusMini').onclick = () => { if (me.focusing) { me.focusing = false; say('已结束这次小镇共同专注'); } else startFocus25(); forceBeat(); };

  function sendEmote(em) { me.action = em; me.actionUntil = Date.now() + 4500; forceBeat(); }
  function startFocus25() {
    me.focusing = true; me.focusEnd = Date.now() + 25 * 60 * 1000; me.focusTotal = 25 * 60;
    me.action = '开始专注啦'; me.actionUntil = Date.now() + 3500;
    say('⏱ 已开始 25 分钟共同专注，头顶会显示进度；仍可自由逛小镇');
  }

  // ---------------- 网络心跳（最小数据） ----------------
  let netBusy = false, lastBeatAt = 0, lastFocusSync = 0;
  function cloudClient() {
    if (opts.cloudClient) return opts.cloudClient();
    return null;
  }
  async function beat(force) {
    if (!entered || closed || netBusy) return;
    const now = Date.now();
    if (!force && now - lastBeatAt < (mode === 'cloud' ? 2300 : (me.moving ? 750 : 2100))) return;
    lastBeatAt = now; netBusy = true;
    if (me.actionUntil && now > me.actionUntil) me.action = '';
    try {
      if (mode === 'cloud') {
        const cloud = cloudClient();
        if (!cloud || !cloud.database) { netErr = 'no_sdk'; refreshHud(); netBusy = false; return; }
        const payload = {
          p_room: room, p_device: me.id, p_name: me.name, p_x: Math.round(me.x * 10) / 10, p_y: Math.round(me.y * 10) / 10,
          p_dir: me.dir, p_moving: me.moving, p_action: me.action || '', p_color: me.color, p_focusing: me.focusing,
        };
        const res = await cloud.database.rpc('beat_town_player', payload);
        if (res && res.error) throw res.error;
        let rows = res && res.data;
        if (typeof rows === 'string') { try { rows = JSON.parse(rows); } catch (e) { rows = []; } }
        if (!Array.isArray(rows)) rows = [];
        applyRemotePlayers(rows.filter(p => p && !p.me).map(p => ({ ...p, focusing: !!p.focusing, source: 'cloud' })));
        connected = true; netErr = ''; lastNetAt = Date.now();
      } else {
        const q = new URLSearchParams({
          id: me.id, name: me.name, x: String(Math.round(me.x)), y: String(Math.round(me.y)), dir: String(me.dir),
          moving: me.moving ? '1' : '0', action: me.action || '', color: me.color, focus: me.focusing ? '1' : '0', source: 'web', scene: curScene,
        });
        const ctrl = typeof AbortController !== 'undefined' ? new AbortController() : null;
        const to = ctrl ? setTimeout(() => ctrl.abort(), 5000) : null;
        const r = await fetch(base + '/api/avatar?' + q.toString(), { cache: 'no-store', signal: ctrl ? ctrl.signal : undefined });
        if (to) clearTimeout(to);
        if (!r.ok) throw new Error('HTTP ' + r.status);
        const j = await r.json();
        const list = (j.players || []).filter(p => p && p.id !== me.id);
        applyRemotePlayers(list);
        if (j.hostScene && typeof j.hostScene === 'object' && Object.keys(j.hostScene).length) applyHostProjection(j.hostScene);
        if (Array.isArray(j.birthdays) && j.birthdays.length) {
          // 服主近 3 天日历生日同步进网页生日列表，供今天派对/公告预览
          birthdays = j.birthdays.slice(0, 30);
          $('zxoPartyJump').style.display = activeBirthdays().length ? '' : 'none';
        }
        connected = true; netErr = ''; lastNetAt = Date.now();
      }
    } catch (e) {
      connected = false; netErr = (e && e.message ? String(e.message) : 'network').slice(0, 40);
    }
    netBusy = false; refreshHud();
  }
  function forceBeat() { const n = Date.now(); if (n - lastBeatAt < 200) return; lastBeatAt = 0; beat(true); }

  function applyRemotePlayers(list) {
    const seen = new Set();
    list.forEach(p => {
      const id = String(p.id || p.name); if (!id || id === me.id) return;
      seen.add(id);
      let cur = peers.get(id);
      const px = +p.x || 236, py = +p.y || 182;
      const prevScene = cur ? (cur.scene || 'TOWN') : '';
      if (!cur) cur = peers.set(id, { id, x: px, y: py, tx: px, ty: py }).get(id);
      // 跨场景切换时瞬移不滑过整张地图
      if (prevScene && prevScene !== (p.scene || 'TOWN')) { cur.x = px; cur.y = py; }
      cur.tx = px; cur.ty = py; cur.name = p.name || '朋友'; cur.dir = p.dir || 1;
      cur.scene = p.scene || 'TOWN';
      cur.movingRep = !!p.moving; cur.action = p.action || ''; cur.color = p.color || '#5B7F8A'; cur.focusing = !!(p.focusing || p.focus === 1); cur.source = p.source || 'web';
    });
    for (const k of peers.keys()) if (!seen.has(k)) peers.delete(k);
  }

  function applyHostProjection(hs) {
    hostProj = hs;
    hostProj._recvAt = Date.now(); // 用本地接收时刻计算倒计时递减基准，避免手机与电脑时钟偏差
    const sk = hs.skin || (hs.world && hs.world.town && hs.world.town.skin);
    if (sk && ['meadow', 'sakura', 'dusk', 'snow'].includes(sk)) hostSkin = sk;
    // 农田作物同步服主（只改内存展示，不写网页本地存储）
    if (Array.isArray(hs.farm) && hs.farm.length === farm.plots.length) {
      farm.plots = hs.farm.map(fp => ({ c: fp.c || '', g: Number(fp.g || 0), u: Date.now(), w: !!fp.w, lw: fp.lw || 0 }));
    }
    const target = hs.scene || 'TOWN';
    if (followHost && target !== curScene) {
      switchSceneLocal(target);
      const tag = 'scene:' + target;
      if (lastSceneToast !== tag) { lastSceneToast = tag; say('🏠 已跟随服主进入「' + (hs.sceneZh || target) + '」场景'); }
    }
    refreshHud();
  }

  // ---------------- 绘制 ----------------
  function performanceNow() { return (typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now(); }

  function drawAvatar(px, py, color, facing, moving, t, opts2) {
    opts2 = opts2 || {};
    const bob = moving ? Math.abs(Math.sin(t * 10 + (opts2.phase || 0))) * 1.6 : Math.sin(t * 2 + (opts2.phase || 0)) * 0.35;
    const by = py - bob, s2 = 1.3;
    const B = (dx, dy, w, h, c) => { ctx.fillStyle = c; ctx.fillRect(px + dx * s2 - (0), by + dy * s2, w * s2, h * s2); };
    ctx.fillStyle = 'rgba(32,48,32,.28)'; ctx.beginPath(); ctx.ellipse(px, py + 2, 9, 3, 0, 0, Math.PI * 2); ctx.fill();
    const swing = moving ? Math.sin(t * 10 + (opts2.phase || 0)) * 1.9 : 0;
    B(-3.4 + swing * 0.3, -4, 2.8, 4.4, '#2C3E55'); B(0.6 - swing * 0.3, -4, 2.8, 4.4, '#3A5273');
    B(-4.6, -13.2, 9.2, 9.4, color); B(-2.2, -12.4, 4.4, 6.4, 'rgba(255,255,255,.28)');
    B(-6.6, -12.2 + swing * 0.5, 2.2, 5.2, '#F0C39B'); B(4.4, -12.2 - swing * 0.5, 2.2, 5.2, '#F0C39B');
    B(-4.2, -20.4, 8.6, 7.8, '#F5CDA6'); B(-5.2, -22.4, 10.4, 3.6, opts2.hair || '#2A1F1A'); B(3.2, -20.4, 2, 4.4, opts2.hair || '#2A1F1A');
    B(facing > 0 ? 1.5 : -2.6, -17.8, 1.3, 1.8, '#1E1A17');
    if (opts2.hat) {
      // 生日帽：彩色尖帽 + 白色绒球 + 金色飘带
      ctx.fillStyle = opts2.hat; ctx.beginPath(); ctx.moveTo(px - 6, by - 28); ctx.lineTo(px + 6, by - 28); ctx.lineTo(px, by - 41); ctx.closePath(); ctx.fill();
      ctx.fillStyle = '#FFF3B0'; ctx.beginPath(); ctx.arc(px, by - 41.5, 2.2, 0, Math.PI * 2); ctx.fill();
      ctx.fillStyle = '#FF6B6B'; ctx.fillRect(px - 3.5, by - 33, 7, 2);
    }
    if (opts2.crown) {
      ctx.fillStyle = '#FFD86B'; ctx.fillRect(px - 5, by - 29, 10, 4); ctx.fillRect(px - 5, by - 32, 2.5, 4); ctx.fillRect(px - 1.2, by - 33, 2.5, 5); ctx.fillRect(px + 2.5, by - 32, 2.5, 4);
    }
  }

  function drawLabel(text, x, y, bg, fg, size) {
    size = size || 7;
    ctx.font = `700 ${size}px "Microsoft YaHei", sans-serif`;
    const w = ctx.measureText(text).width + 10, h = size + 7;
    const lx = clamp(x - w / 2, camX + 4, camX + curViewW() - w - 4), ly = Math.max(camY + 4, y - h);
    ctx.fillStyle = bg || 'rgba(11,31,32,.82)';
    ctx.beginPath(); ctx.roundRect ? ctx.roundRect(lx, ly, w, h, h / 2) : ctx.rect(lx, ly, w, h); ctx.fill();
    ctx.fillStyle = fg || '#FFF4C9'; ctx.textAlign = 'center'; ctx.textBaseline = 'middle'; ctx.fillText(text, lx + w / 2, ly + h / 2 + 0.5);
  }

  function curViewW() { return viewW; }

  function render(now) {
    if (closed) return;
    const dt = Math.min(0.05, Math.max(0.001, (now - (render.last || now - 16)) / 1000)); render.last = now;
    const t = now / 1000;

    // 玩家移动（键盘优先，其次摇杆，再其次自动寻路）
    let vx = 0, vy = 0;
    const kx = (keys['arrowright'] || keys['d'] ? 1 : 0) - (keys['arrowleft'] || keys['a'] ? 1 : 0);
    const ky = (keys['arrowdown'] || keys['s'] ? 1 : 0) - (keys['arrowup'] || keys['w'] ? 1 : 0);
    if (kx || ky || joyX || joyY) { vx = kx + joyX; vy = ky + joyY; walkTarget = null; pendingHotspot = null; }
    else if (walkTarget) {
      const dx = walkTarget.x - me.x, dy = walkTarget.y - me.y, d = Math.hypot(dx, dy);
      if (d < 2.5) { walkTarget = null; if (pendingHotspot) { const hs = pendingHotspot; pendingHotspot = null; setTimeout(() => interactSpot(hs), 20); } }
      else { vx = dx / d; vy = dy / d; }
    }
    const len = Math.hypot(vx, vy);
    const canStand = (x, y) => isIndoorScene(curScene) ? indoorBoundsOk(x, y) : waterWalkable(map, x, y);
    if (len > 0.05) {
      vx /= Math.max(1, len); vy /= Math.max(1, len);
      const speed = 105;
      const nx = me.x + vx * speed * dt, ny = me.y + vy * speed * dt;
      if (canStand(nx, me.y)) me.x = nx; else walkTarget = null;
      if (canStand(me.x, ny)) me.y = ny; else walkTarget = null;
      me.moving = true; if (Math.abs(vx) > 0.05) me.dir = vx > 0 ? 1 : -1;
    } else me.moving = false;

    if (me.focusing && now >= me.focusEnd) {
      me.focusing = false; me.action = '🎉 专注完成!'; me.actionUntil = now + 5000;
      addCoins(20); spawnConfetti(me.x, me.y - 20, 60);
      say('🎉 25 分钟共同专注完成！+20 工分，给自己一个拥抱吧'); forceBeat();
      if (opts.onFocusComplete) try { opts.onFocusComplete(25); } catch (e) {}
    }

    // 对端玩家平滑插值：对端 1.4~2.3 秒心跳一次，画面 60fps 滑动
    peers.forEach(p => {
      const dx = p.tx - p.x, dy = p.ty - p.y, d = Math.hypot(dx, dy);
      const f = Math.min(1, dt * 7.5);
      p.x += dx * f; p.y += dy * f;
      p.renderMoving = d > 1.2 || p.movingRep;
      if (Math.abs(dx) > 0.5) p.dir = dx > 0 ? 1 : -1;
    });

    // 镜头跟随（室外地图或 360×240 室内场景）
    const cw = isIndoorScene(curScene) ? 360 : map.width, ch = isIndoorScene(curScene) ? 240 : map.height;
    const r = cv.getBoundingClientRect();
    const scale = Math.min((r.width * dpr) / viewW, (r.height * dpr) / (viewW * 0.66));
    const viewH = (r.height * dpr) / scale, vw = viewW;
    const tcx = vw >= cw ? (cw - vw) / 2 : clamp(me.x - vw / 2, 0, cw - vw);
    const tcy = viewH >= ch ? (ch - viewH) / 2 : clamp(me.y - viewH / 2, 0, ch - viewH);
    if (!camInit) { camX = tcx; camY = tcy; camInit = true; } else { camX += (tcx - camX) * Math.min(1, dt * 8); camY += (tcy - camY) * Math.min(1, dt * 8); }

    ctx.setTransform(1, 0, 0, 1, 0, 0); ctx.fillStyle = '#14231D'; ctx.fillRect(0, 0, cv.width, cv.height);
    ctx.save(); ctx.scale(scale, scale); ctx.translate(-camX, -camY);
    drawWorld(t);
    ctx.restore();
    drawMinimap();
    nearSpot = isIndoorScene(curScene) ? null : nearestSpot();
    if ($('zxoNear')) $('zxoNear').textContent = nearSpot ? ('按互动：' + nearSpot.zh) : (isIndoorScene(curScene) ? `室内场景：${(INDOOR_STYLE[curScene] && INDOOR_STYLE[curScene].zh) || curScene}` : (me.focusing ? `专注中 · 剩 ${Math.max(1, Math.ceil((me.focusEnd - now) / 60000))} 分钟` : '点建筑/菜畦自动走过去互动 · E 键互动'));
    requestAnimationFrame(render);
  }

  function drawIndoorRoom(t, R, C, O, T) {
    const cfg = INDOOR_STYLE[curScene] || INDOOR_STYLE.WORKSHOP;
    R(-400, -400, 1200, 1100, '#14231D');
    R(0, 0, 360, 240, cfg.wall);
    R(18, 54, 324, 176, cfg.floor);
    for (let i = 0; i <= 10; i++) R(18 + i * 29.5, 54, 1.2, 176, 'rgba(0,0,0,.13)');
    for (let j = 0; j <= 5; j++) R(18, 54 + j * 29.5, 324, 1.2, 'rgba(0,0,0,.13)');
    R(18, 52, 324, 4, 'rgba(20,35,29,.5)');
    R(156, 218, 48, 14, '#3A2A1C'); R(158, 220, 44, 10, '#E6D3A3');
    T('室内活动区', 180, 213, 7, '#FFF6D6');
    T(cfg.zh, 180, 34, 15, '#F7F4EC');
    T('已同步服主所在室内场景 · 与服主在这里互相可见', 180, 47, 6.8, '#E8F2EC');
    // 房间陈设（与 Android drawIndoorTownScene 布局呼应）
    R(32, 68, 86, 30, cfg.accent); R(36, 71, 78, 7, 'rgba(255,255,255,.22)');
    T(cfg.item.split('与')[0], 75, 91, 7, '#FFF6D6');
    R(242, 68, 86, 30, cfg.accent); R(246, 71, 78, 7, 'rgba(255,255,255,.22)');
    T(cfg.item.split('与')[1] || cfg.item, 285, 91, 7, '#FFF6D6');
    R(32, 160, 54, 28, cfg.accent); R(274, 160, 54, 28, cfg.accent);
  }

  function drawPeersMeAndFx(t, R) {
    // 远端真人玩家（只画同一场景里的真人，室内室外坐标系不混用）
    peers.forEach(p => {
      if ((p.scene || 'TOWN') !== curScene) return;
      drawAvatar(p.x, p.y, p.color, p.dir, p.renderMoving, t, { phase: p.id.length });
      const isHost = !!(hostProj && hostProj.hostId && p.id === hostProj.hostId);
      const tag = isHost ? ' · 服主' : '';
      drawLabel(`${p.name}${tag}${p.focusing ? ' · 专注中' : ''}`, p.x, p.y - 29, isHost ? 'rgba(46,33,90,.92)' : 'rgba(27,42,74,.88)', isHost ? '#FFE98A' : '#E9F4FF', 6.6);
      if (p.action) drawLabel(p.action, p.x, p.y - 41, 'rgba(255,253,247,.96)', '#14231D', 7.5);
      if (p.focusing) R(p.x - 11, p.y + 4, 22, 2.5, '#DDF26B');
    });

    // 主角自己
    drawAvatar(me.x, me.y, me.color, me.dir, me.moving, t, { phase: 0 });
    if (me.focusing) {
      const remain = Math.max(0, (me.focusEnd - Date.now()) / (me.focusTotal * 1000));
      R(me.x - 14, me.y + 4, 28, 3.5, 'rgba(20,35,29,.8)'); R(me.x - 14, me.y + 4, 28 * remain, 3.5, '#DDF26B');
    }
    drawLabel(me.name + (me.focusing ? ' · 专注中' : ''), me.x, me.y - 43, 'rgba(20,35,29,.92)', '#DDF26B', 7);
    if (me.action) drawLabel(me.action, me.x, me.y - 55, 'rgba(255,253,247,.97)', '#14231D', 8);

    if (nearSpot) { ctx.strokeStyle = 'rgba(255,242,122,.9)'; ctx.lineWidth = 2; ctx.beginPath(); ctx.ellipse(nearSpot.x, nearSpot.y - 2, 14, 6, 0, 0, Math.PI * 2); ctx.stroke(); }
    if (walkTarget) { ctx.strokeStyle = 'rgba(221,242,107,.85)'; ctx.beginPath(); ctx.arc(walkTarget.x, walkTarget.y, 5 + Math.sin(t * 8) * 2, 0, Math.PI * 2); ctx.stroke(); }

    // 粒子
    for (let i = particles.length - 1; i >= 0; i--) {
      const p = particles[i]; p.x += p.vx / 60; p.y += p.vy / 60; p.vy += 28 / 60; p.life -= 1 / 60;
      if (p.life <= 0) { particles.splice(i, 1); continue; }
      R(p.x, p.y, 3, 3, p.c);
    }
  }

  function drawWorld(t) {
    const R = (x, y, w, h, c) => { ctx.fillStyle = c; ctx.fillRect(x, y, w, h); };
    const C = (cx, cy, r, c) => { ctx.fillStyle = c; ctx.beginPath(); ctx.arc(cx, cy, r, 0, Math.PI * 2); ctx.fill(); };
    const O = (cx, cy, rx, ry, c) => { ctx.fillStyle = c; ctx.beginPath(); ctx.ellipse(cx, cy, rx, ry, 0, 0, Math.PI * 2); ctx.fill(); };
    const T = (txt, x, y, sz, c) => { ctx.fillStyle = c || '#14231D'; ctx.font = `700 ${sz || 8}px "Microsoft YaHei", sans-serif`; ctx.textAlign = 'center'; ctx.textBaseline = 'alphabetic'; ctx.fillText(txt, x, y); };

    if (isIndoorScene(curScene)) {
      drawIndoorRoom(t, R, C, O, T);
      drawPeersMeAndFx(t, R);
      return;
    }

    const g1 = hostSkin === 'snow' ? '#E6EEF2' : hostSkin === 'dusk' ? '#6F9164' : hostSkin === 'sakura' ? '#92C87B' : '#86C365';
    const g2 = hostSkin === 'snow' ? '#EEF5F8' : hostSkin === 'dusk' ? '#7A9D6E' : hostSkin === 'sakura' ? '#9BD285' : '#8FCC6E';
    R(0, 0, map.width, map.height, g1);
    for (let gx = 0; gx < 64; gx++) for (let gy = 0; gy < 41; gy++) if ((gx + gy) % 2 === 0) R(gx * 20, gy * 20, 20, 20, g2);

    // 路网（老城主街 + 北门大道 + 东门大街 + 农场环路 + 南区路）
    const roads = (map.roads && map.roads.length ? map.roads.map(r => [r.x, r.y, r.w, r.h]) : [[0, 112, map.width, 22], [24, 224, 432, 14]]);
    roads.forEach(rd => { R(rd[0], rd[1], rd[2], rd[3], '#E6D3A3'); if (rd[3] > 4) R(rd[0], rd[1], rd[2], 2, '#D3BE8A'); });
    // 广场
    R(150, 150, 180, 74, '#DCCFA8');
    for (let i = 0; i < 6; i++) for (let j = 0; j < 3; j++) R(152 + i * 29.7, 152 + j * 24, 26, 20.6, (i + j) % 2 ? '#D9CBA4' : '#E6D9B8');
    R(490, 144, 300, 62, '#E1D5B3');

    // 水面（西池 + 镜湖）与栈桥
    (map.waters || []).forEach((w, idx) => {
      O(w.x, w.y, w.rx + 4, w.ry + 4, '#9FD08E'); O(w.x, w.y, w.rx, w.ry, '#58B7DA'); O(w.x - 4, w.y - 4, w.rx * .78, w.ry * .65, 'rgba(130,214,240,.55)');
      for (let k = 0; k < 3; k++) { const rr = ((t * 0.35 + k * 0.33) % 1); ctx.strokeStyle = `rgba(220,248,255,${0.7 * (1 - rr)})`; ctx.lineWidth = 1.2; ctx.beginPath(); ctx.ellipse(w.x + k * 8 - 8, w.y, w.rx * rr * 0.6, w.ry * rr * 0.5, 0, 0, Math.PI * 2); ctx.stroke(); }
      if (idx === 1) {
        // 木栈桥延伸到湖心
        R(896, 342, 74, 18, '#9C6B3C'); for (let p = 0; p < 10; p++) R(900 + p * 7, 342, 2, 18, '#7A5230');
        O(990, 372 + Math.sin(t * 2) * 1.5, 10, 4, '#FF9A4A');
      }
    });

    function tree(x, y, sc, kind) {
      R(x - 2 * sc, y, 4 * sc, 11 * sc, '#7A5230');
      const c1 = kind === 1 ? '#E88AAE' : '#3F8F4A', c2 = kind === 1 ? '#F4A8C4' : '#57A85E', c3 = kind === 1 ? '#FFC3D6' : '#6BBB6E';
      C(x, y - 4 * sc, 9 * sc, c1); C(x - 6 * sc, y - 1 * sc, 6 * sc, c1); C(x + 6 * sc, y - 1 * sc, 6 * sc, c1); C(x - 2 * sc, y - 8 * sc, 6 * sc, c2); C(x + 2 * sc, y - 5 * sc, 4 * sc, c3);
      if (kind === 2) { [[-4, -3], [4, -2], [0, 2], [3, -7]].forEach(o => C(x + o[0] * sc, y + o[1] * sc, 1.8, '#E8483F')); }
    }
    (map.trees || []).forEach(tr => tree(tr[0], tr[1], tr[2], tr[3]));

    function house(cx, baseY, w, h, roof, wall, label, open) {
      const x = cx - w / 2, y = baseY - h;
      O(cx, baseY, w * .54, 4, 'rgba(32,48,32,.22)');
      R(x, y + h * .38, w, h * .62, wall);
      R(x - 4, y + h * .22, w + 8, h * .18, roof); R(x + 3, y + h * .08, w - 6, h * .16, roof);
      R(cx - 24, y + h * .36, 48, 11, 'rgba(20,35,29,.92)'); T(label, cx, y + h * .36 + 8, label.length > 5 ? 5.5 : 7, open === false ? '#8E9B93' : '#DDF26B');
      R(x + 6, baseY - h * .3, w * .18, h * .18, '#FFE08A'); R(x + w - 6 - w * .18, baseY - h * .3, w * .18, h * .18, '#FFE08A');
      R(cx - 5, baseY - h * .28, 10, h * .28, '#5B3A22');
    }
    house(46, 112, 46, 46, '#8A5A34', '#EAD9B8', '木工坊', true);
    house(112, 112, 42, 42, '#C4693E', '#F0DDC2', '陶窑', true);
    house(178, 112, 44, 44, '#8A5AA8', '#F2E4D2', '织造坊', true);
    house(244, 112, 44, 44, '#2F7E78', '#E6EFE9', '巧工阁', true);
    house(310, 112, 44, 46, '#3D5DBF', '#E7E4D6', '星象台', true);
    house(400, 112, 88, 68, '#7A4B8F', '#F1E7D8', '图书馆', true);
    // 南排门面
    function shopFront(cx, topY, w, h, awn, wall, label) {
      const x = cx - w / 2; R(x, topY, w, h, wall);
      for (let k = 0; k < 8; k++) R(x + k * w / 8, topY, w / 8, 9, k % 2 ? '#F7EDD6' : awn);
      R(cx - 26, topY - 13, 52, 12, '#14231D'); T(label, cx, topY - 4, 6.8, '#F2F7E3');
      R(cx - 8, topY + 12, 16, 21, '#3A2A1C'); R(cx - 5, topY + 14, 10, 15, '#FFE2A6');
    }
    shopFront(84, 244, 78, 54, '#C4693E', '#F3E3C8', '咖啡馆');
    shopFront(238, 244, 84, 54, '#2F8F83', '#EDE6D6', '食堂');
    shopFront(396, 244, 78, 54, '#7C5CBF', '#E4E9F2', '宿舍');
    shopFront(318, 250, 54, 46, '#7A4BD0', '#2B2550', '游戏厅');

    // 新增地图建筑
    (map.buildings || []).forEach(b => {
      if (b.en === 'Station') {
        house(b.x, b.baseY, b.w, b.h, b.roof, b.wall, b.zh, true);
        R(b.x - 90, b.baseY - 2, 180, 3, '#6C6C6C'); R(b.x - 90, b.baseY + 3, 180, 3, '#6C6C6C');
        // 一辆像素小火车停靠或缓慢进站
        const trainX = b.x - 45 + Math.sin(t * 0.12) * 12;
        R(trainX, b.baseY - 18, 86, 14, '#2F8F83'); R(trainX + 3, b.baseY - 22, 30, 5, '#22685D');
        for (let w = 0; w < 4; w++) R(trainX + 7 + w * 19, b.baseY - 15, 11, 6, '#CFEFF7');
        C(trainX + 16, b.baseY - 3, 4, '#2B2B2B'); C(trainX + 68, b.baseY - 3, 4, '#2B2B2B');
      } else if (b.en === 'Barn') {
        const x = b.x - b.w / 2, y = b.baseY - b.h;
        R(x, y + 12, b.w, b.h - 12, b.wall); ctx.fillStyle = b.roof; ctx.beginPath(); ctx.moveTo(x - 4, y + 14); ctx.lineTo(b.x, y - 6); ctx.lineTo(x + b.w + 4, y + 14); ctx.closePath(); ctx.fill();
        R(b.x - 12, b.baseY - 24, 24, 24, '#5B2A22'); R(b.x - 8, b.baseY - 20, 16, 16, '#8A3B2E');
        T('谷仓', b.x, b.baseY + 12, 7, '#FFF3D6');
      } else house(b.x, b.baseY, b.w, b.h, b.roof, b.wall, b.zh, true);
    });
    // 中式飞檐彩绘牌坊「星愿坊」（朱红柱带青石柱础、蓝绿彩绘额枋、双层起翘黛瓦与金色吻兽）与铜香炉
    (() => {
      const colR = '#C0392B', colD = '#922B21', roof = '#364B54', roofHi = '#4E6B76', gold = '#F1C40F';
      [1146, 1160, 1184, 1198].forEach(px => { R(px - 1, 109.5, 6, 2.5, '#AAA498'); R(px, 82, 4, 28, colR); R(px + 2.6, 82, 1.4, 28, colD); });
      R(1142, 81, 62, 5, '#2E8B7A'); R(1142, 81, 62, 1.1, gold); R(1142, 85, 62, 1.1, gold);
      for (let k = 0; k < 8; k++) R(1145 + k * 7.6, 82.5, 3, 2, k % 2 === 0 ? '#1F6E5F' : gold);
      R(1144, 90, 58, 3, '#287565');
      R(1152, 86, 6, 4, colD); R(1186, 86, 6, 4, colD);
      R(1161, 85.5, 26, 7, '#2C1E16'); R(1161, 85.5, 26, 0.9, gold); R(1161, 91.6, 26, 0.9, gold);
      T('星愿坊', 1174, 91.2, 4.6, '#FFD86B');
      ctx.fillStyle = roof;
      ctx.beginPath(); ctx.moveTo(1144, 78); ctx.lineTo(1156, 68); ctx.lineTo(1192, 68); ctx.lineTo(1204, 78); ctx.lineTo(1194, 78); ctx.lineTo(1192, 74); ctx.lineTo(1156, 74); ctx.lineTo(1154, 78); ctx.closePath(); ctx.fill();
      ctx.fillStyle = roofHi; ctx.fillRect(1156, 69, 36, 4);
      R(1152, 66, 44, 2.6, roof); R(1150, 64, 4, 4, gold); R(1194, 64, 4, 4, gold);
      ctx.fillStyle = roof;
      ctx.beginPath(); ctx.moveTo(1136, 84); ctx.lineTo(1152, 76); ctx.lineTo(1196, 76); ctx.lineTo(1212, 84); ctx.lineTo(1198, 82); ctx.lineTo(1150, 82); ctx.closePath(); ctx.fill();
      C(1136, 83.5, 1.4, gold); C(1212, 83.5, 1.4, gold);
      // 铜香炉与青烟
      O(1174, 118, 7, 2, 'rgba(0,0,0,.2)'); R(1169, 111, 10, 6, '#8D7B5A'); R(1168, 110, 12, 2, '#B8A27A');
      for (let k = 0; k < 3; k++) { const ph = (t * 0.4 + k / 3) % 1; C(1174 + Math.sin(ph * 5 + k) * 2.2, 105 - ph * 14, 1.2 + ph * 2.2, 'rgba(255,255,255,' + (0.32 * (1 - ph)) + ')'); }
      T('星愿小庙 · 圣杯', 1174, 124.5, 5.2, '#FFF4C9');
    })();

    // 喷泉（三层对称水弧）
    O(256, 188, 15, 6, '#9A9484'); O(256, 187, 13, 4.6, '#BFE3F2'); R(253.5, 178, 5, 7, '#B8B2A0');
    for (let k = 0; k < 6; k++) { const ph = (t * .75 + k / 6) % 1, side = k % 2 ? 1 : -1; C(256 + side * (3 + ph * 9), 176 - 12 * Math.sin(ph * 3.14) + ph * ph * 7, 1.4, 'rgba(210,242,252,.9)'); }

    // 公告栏
    R(124, 160, 3, 26, '#7A5230'); R(143, 160, 3, 26, '#7A5230'); R(120, 152, 30, 22, '#9C6B3C'); R(122, 154, 26, 18, '#F2E3C4'); R(125, 156, 8, 6, '#FFE27A'); R(135, 157, 10, 7, '#BFE3F2');
    T('公告栏', 135, 193, 5.8, '#FFF');

    // 路灯 + 光晕（夜间也有一点暖光）
    (map.lamps || []).forEach(l => { R(l[0] - 1, l[1], 2, 15, '#33403B'); C(l[0], l[1], 3.5, '#FFE9A8'); });

    // 小鸡、蜂箱、蜜蜂、菜园细节、草垛、围栏、稻草人
    // 鸡舍围栏（留门口，内部可走进去玩）
    ctx.strokeStyle = '#A97B4A'; ctx.lineWidth = 2;
    ctx.strokeRect(680, 542, 120, 108);
    for (let i = 0; i < 4; i++) {
      const hx = 698 + i * 23 + Math.sin(t * .8 + i * 2) * 8, hy = 600 + Math.cos(t * 1.3 + i) * 14;
      O(hx, hy, 4.5, 3.4, '#FFF3DA'); C(hx + 3.5, hy - 2, 2.5, '#FFF3DA'); C(hx + 3.5, hy - 4.5, 1.2, '#E8563F'); R(hx - 4, hy - 1, 2, 1.4, '#E8563F');
    }
    // 蜂箱
    for (let b = 0; b < 3; b++) { const bx = 598 + b * 12, by = 636 + (b % 2) * 5; R(bx - 4, by - 8, 8, 9, '#E8B74E'); R(bx - 5, by - 10, 10, 3, '#9C6B3C'); C(bx + Math.sin(t * 5 + b) * 9, by - 12 + Math.cos(t * 6 + b) * 5, 1.2, '#2B2118'); }
    // 稻草人
    R(834, 526, 3, 24, '#7A5230'); R(824, 533, 23, 3, '#7A5230'); R(828, 529, 14, 11, '#4E8FBF'); C(835.5, 524, 4.5, '#E8C89A');
    R(829, 516, 13, 3, '#D8B356'); R(832, 512, 7, 5, '#D8B356');

    // 12 块精细农田：木边框、土垄、湿度、五阶段作物摇曳与成熟金光
    map.plots.forEach(pl => {
      const fp = settleFarm(farm.plots[pl.i] || { c: '' }, Date.now());
      const st = farmStage(farm.plots[pl.i] || {}, Date.now());
      const x = pl.x, y = pl.y;
      R(x - 36, y - 15, 72, 30, '#8A6A42'); R(x - 33, y - 12, 66, 24, fp.w ? '#5A3B24' : '#754D2E');
      for (let r = 0; r < 3; r++) R(x - 30, y - 7 + r * 7, 60, 1.6, fp.w ? '#402917' : '#5E3C23');
      if (st >= 0) {
        const crop = cropOf(fp.c), sway = Math.sin(t * 2.2 + pl.i) * 1.4;
        for (let k = 0; k < 5; k++) {
          const cx = x - 24 + k * 12, cy = y + (k % 2 ? 4 : -4);
          if (st === 0) { R(cx - 1, cy - 1, 2.2, 2.2, '#E6D6A8'); }
          else if (st === 1) { R(cx, cy - 4, 1.4, 4, '#4E9B54'); O(cx - 2, cy - 4, 2.5, 1.5, '#7BD66F'); O(cx + 2, cy - 5, 2.5, 1.5, '#7BD66F'); }
          else {
            const h = st === 2 ? 7 : st === 3 ? 10 : 12;
            R(cx - 0.8, cy - h, 1.6, h, '#3F8F4A');
            O(cx - 3 + sway * .3, cy - h * .55, 3.5, 2, '#57B85E'); O(cx + 3 + sway * .3, cy - h * .7, 3.5, 2, '#6EC66E');
            if (st === 3) C(cx + sway * .5, cy - h, 2.4, '#FFF1A8');
            if (st === 4) {
              const g = crop.id === 'carrot' || crop.id === 'potato' ? crop.glyph : null;
              if (g) { T(crop.glyph, cx, cy - h + 4, 9, '#fff'); } else { C(cx + sway * .4, cy - h + 2, 3.6, crop.id === 'strawberry' ? '#E84855' : crop.id === 'tomato' ? '#E8563F' : '#F2A33A'); C(cx - 1, cy - h + 1, 1, 'rgba(255,255,255,.55)'); }
            }
          }
        }
        if (st === 4) { const tw = (Math.sin(t * 5 + pl.i) + 1) / 2; C(x + 26, y - 12, 2 + tw * 2, `rgba(255,236,110,${0.4 + tw * .5})`); drawLabel('可收', x, y - 18, 'rgba(46,125,50,.9)', '#fff', 6.5); }
      }
      T(String(pl.i + 1), x - 31, y - 17, 6, '#FFF8E7');
    });
    // 农场水渠与围栏
    ctx.fillStyle = 'rgba(88,183,218,.65)'; ctx.fillRect(830, 597, 340, 2.5); ctx.fillRect(830, 653, 340, 2.5);
    for (let fx = 832; fx <= 1170; fx += 18) { R(fx, 544, 2, 7, '#B98A55'); if (fx < 800 || fx > 826) R(fx, 536, 2, 6, '#B98A55'); }
    T('朝夕大农场 · 12 号生态菜畦', 1000, 500, 9, '#FFFDF2');

    // 套圈摊道具
    R(546, 188, 38, 6, '#B9803F'); C(558, 188, 2.5, '#E8563F'); C(571, 188, 2.5, '#2F8F83'); O(553, 196, 5, 2, 'rgba(232,86,63,.5)');

    // 节日装饰（只在精确节期出现；中国节日优先，22 个节日主题）
    const fest = festivalFor(new Date());
    if (fest) {
      if (fest.id === 'christmas') {
        for (let k = 0; k < 4; k++) R(336 + k * 3, 148 - k * 11, 40 - k * 6, 13, k % 2 ? '#258457' : '#1E7A4D');
        R(352, 148, 7, 10, '#6D4C41'); C(355, 96, 4, '#FFD86B');
        [[344, 140], [364, 132], [349, 121], [360, 111]].forEach(p => C(p[0], p[1], 2, '#FF6B6B'));
        for (let k = 0; k < 36; k++) { const sx = (k * 71 + t * 9) % map.width, sy = (k * 43 + t * 17) % map.height; C(sx, sy, 1.6, 'rgba(255,255,255,.85)'); }
      } else if (fest.id === 'lunar' || fest.id === 'newyear' || fest.id === 'lantern' || fest.id === 'mid_autumn') {
        [[150, 145], [330, 145], [480, 132], [790, 132], [980, 132]].forEach(p => { C(p[0], p[1], 5, '#D63A2F'); R(p[0] - 3, p[1] - 6, 6, 2, '#FFD86B'); });
        for (let f = 0; f < 3; f++) { const ph = (t * .35 + f * .3) % 1; if (ph < .75) for (let k = 0; k < 10; k++) { const a = k * .63, rr = ph * 38; C(150 + f * 380 + Math.cos(a) * rr, 42 + Math.sin(a) * rr, 1.8, k % 2 ? '#FFD86B' : '#FF6B6B'); } }
        if (fest.id === 'mid_autumn') { C(256, 52, 34, 'rgba(255,216,107,.2)'); C(256, 52, 23, '#FFE082'); C(216, 194, 6, '#F7F4EC'); C(221, 189, 4, '#F7F4EC'); }
        if (fest.id === 'lantern') { [[56,188],[88,196],[72,203]].forEach(p => { O(p[0], p[1], 6, 3, '#FFB3C7'); C(p[0], p[1] - 1, 2.4, '#FFE27A'); }); }
      } else if (fest.id === 'easter') {
        for (let k = 0; k < 8; k++) O(170 + k * 42, 214 + (k % 2) * 8, 4, 5.5, ['#F2B8E8', '#FFE27A', '#9FE2BF', '#B8C8FF'][k % 4]);
      } else if (fest.id === 'halloween') {
        for (let k = 0; k < 6; k++) O(170 + k * 35, 226, 6, 5, '#FF8A24');
      } else if (fest.id === 'national') {
        [[150,145],[330,145],[480,132],[790,132]].forEach(p => { R(p[0] - 9, p[1], 9, 7, '#E02828'); C(p[0] - 7, p[1] + 2, 1.2, '#FFE27A'); });
      } else {
        // 其余节日：统一在广场东侧 (412,196) 净地摆放主题色花环/气球装饰与高对比横幅
        const palMap = {
          dragon_head: ['#FFC93C', '#E8483F'], qingming: ['#7BD66F', '#4FA86B'], dragon_boat: ['#E8483F', '#3F9B54'],
          qixi: ['#D65DB1', '#C49BFF'], double_ninth: ['#FFC93C', '#B57BE8'], laba: ['#D63A2F', '#FF9F43'],
          winter_solstice: ['#FFFFFF', '#67A8FF'], labor_day: ['#D63A2F', '#FFC93C'], childrens_day: ['#FF5D73', '#4CC9F0'],
          april_fools: ['#9B5DE5', '#FFC93C'], mothers_day: ['#FF7FA8', '#FFB3C7'], fathers_day: ['#2B5EA7', '#FFC93C'],
          thanksgiving: ['#E87A24', '#FFC93C'], valentine: ['#FF6B8B', '#FFB3C7']
        };
        const cols = palMap[fest.id] || ['#FF6B8B', '#FFD86B'];
        for (let k = 0; k < 8; k++) {
          const a = k * Math.PI / 4, rx = 412 + Math.cos(a) * 20, ry = 186 + Math.sin(a) * 14;
          C(rx, ry, 5, cols[k % 2]);
        }
        for (let k = 0; k < 18; k++) {
          const px2 = (k * 73 + t * 14) % map.width, py2 = (k * 41 + t * 20) % 360;
          C(px2, py2, 1.8, cols[k % 2]);
        }
      }
      drawLabel(`${fest.zh} · 节日快乐`, 256, 136, 'rgba(182,42,66,.95)', '#FFF7C8', 8);
    }

    // 生日派对：蛋糕、气球拱门、纸屑、戴生日帽且名字写在头上的专属 NPC
    const bdays = activeBirthdays();
    $('zxoPartyJump').style.display = bdays.length ? '' : 'none';
    if (bdays.length) {
      const bx = 180, by = 198;
      // 气球拱门
      for (let a = 0; a <= 8; a++) {
        const ang = Math.PI + (a / 8) * Math.PI, ax = bx + Math.cos(ang) * 42, ay = by - 10 + Math.sin(ang) * 38 + Math.sin(t * 1.8 + a) * 1.5;
        C(ax, ay, 4.8, ['#FF6B6B', '#FFD86B', '#67E8F9', '#F2B8E8', '#9FE2BF'][a % 5]); C(ax - 1.4, ay - 1.4, 1.3, 'rgba(255,255,255,.65)');
      }
      O(bx, by + 4, 24, 5, 'rgba(32,48,32,.25)');
      R(bx - 20, by - 11, 40, 13, '#FFF1D6'); R(bx - 16, by - 20, 32, 10, '#FFB8CA');
      for (let c = 0; c < 5; c++) C(bx - 12 + c * 6, by - 11, 2, '#FF5A5A');
      for (let c = 0; c < 3; c++) { R(bx - 9 + c * 8, by - 30, 2, 10, ['#67E8F9', '#FFD86B', '#F2B8E8'][c]); C(bx - 8 + c * 8, by - 32 + Math.sin(t * 8 + c) * 1, 2.2, '#FFB300'); }
      bdays.slice(0, 3).forEach((b, i) => {
        const pos = birthdayNpcPos(i);
        drawAvatar(pos.x, pos.y, '#FF7A8A', Math.cos(t * .75 + i) > 0 ? 1 : -1, true, t, { hat: ['#FF6B6B', '#4FC3F7', '#9575CD'][i], phase: i + 2 });
        drawLabel(`🎂 ${b.name}`, pos.x, pos.y - 43, 'rgba(180,42,66,.92)', '#FFF7C8', 7);
      });
      drawLabel(`🎉 ${bdays.map(b => b.name).join('、')} 生日快乐！`, bx, by - 40, 'rgba(20,35,29,.92)', '#FFE27A', 8.5);
      if (Math.random() < 0.25) particles.push({ x: bx + (Math.random() - .5) * 90, y: by - 80, vx: (Math.random() - .5) * 20, vy: 20 + Math.random() * 20, life: 2.5, c: ['#FF6B6B', '#FFD86B', '#67E8F9', '#DDF26B'][Math.floor(Math.random() * 4)] });
    }

    // NPC（全部走动、摆腿、带名牌与对话气泡）
    const ents = npcEntities();
    ents.forEach((n, idx) => {
      drawAvatar(n.x, n.y, n.color, n.dir, n.moving, t, { phase: idx, hair: idx % 3 === 0 ? '#2A1F1A' : '#4A3427' });
      drawLabel(n.name + (n.role ? '' : ''), n.x, n.y - 29, 'rgba(11,31,32,.8)', '#FFF4C9', 6.4);
      if (Math.sin(t * 0.35 + idx * 1.9) > 0.93) drawLabel(n.line.slice(0, 14), n.x, n.y - 41, 'rgba(247,244,236,.96)', '#1B2A24', 6);
    });

    // 皮肤光照与落雪/花瓣氛围（同步服主小镇皮肤）
    if (hostSkin === 'snow') {
      ctx.fillStyle = 'rgba(230,244,255,.35)'; ctx.fillRect(0, 0, map.width, map.height);
      ctx.fillStyle = 'rgba(255,255,255,.85)';
      for (let i = 0; i < 70; i++) { const sx = (i * 97 + t * 12) % map.width, sy = (i * 53 + t * 26) % map.height; ctx.fillRect(sx, sy, 2.4, 2.4); }
    } else if (hostSkin === 'dusk') {
      ctx.fillStyle = 'rgba(255,140,66,.14)'; ctx.fillRect(0, 0, map.width, map.height);
    } else if (hostSkin === 'sakura') {
      ctx.fillStyle = 'rgba(255,182,206,.75)';
      for (let i = 0; i < 36; i++) { const sx = (i * 131 + t * 14) % map.width, sy = (i * 71 + t * 19) % map.height; ctx.fillRect(sx, sy, 3, 2); }
    }

    drawPeersMeAndFx(t, R);
  }

  function spawnConfetti(x, y, n) {
    for (let i = 0; i < n; i++) particles.push({ x, y, vx: (Math.random() - .5) * 130, vy: -Math.random() * 100 - 20, life: 1.8 + Math.random(), c: ['#FF6B6B', '#FFD86B', '#67E8F9', '#F2B8E8', '#DDF26B'][i % 5] });
  }

  function drawMinimap() {
    if (isIndoorScene(curScene)) {
      const w = mini.width, h = mini.height, sx = w / 360, sy = h / 240;
      mctx.fillStyle = '#14231D'; mctx.fillRect(0, 0, w, h);
      mctx.fillStyle = '#C9A77A'; mctx.fillRect(18 * sx, 54 * sy, 324 * sx, 176 * sy);
      peers.forEach(p => { if ((p.scene || 'TOWN') !== curScene) return; mctx.fillStyle = '#67E8F9'; mctx.beginPath(); mctx.arc(p.x * sx, p.y * sy, 4, 0, Math.PI * 2); mctx.fill(); });
      mctx.fillStyle = '#DDF26B'; mctx.beginPath(); mctx.arc(me.x * sx, me.y * sy, 5, 0, Math.PI * 2); mctx.fill();
      return;
    }
    const w = mini.width, h = mini.height, sx = w / map.width, sy = h / map.height;
    mctx.fillStyle = hostSkin === 'snow' ? '#DCEAF2' : '#2B5237'; mctx.fillRect(0, 0, w, h);
    mctx.fillStyle = '#D8C897'; mctx.fillRect(0, 112 * sy, w, 20 * sy); mctx.fillRect(0, 38 * sy, w, 13 * sy); mctx.fillRect(486 * sy, 0, 8 * sx, h);
    mctx.fillStyle = '#58B7DA'; map.waters.forEach(wt => { mctx.beginPath(); mctx.ellipse(wt.x * sx, wt.y * sy, wt.rx * sx, wt.ry * sy, 0, 0, Math.PI * 2); mctx.fill(); });
    mctx.fillStyle = '#C6A46B'; mctx.fillRect(832 * sx, 548 * sy, 334 * sx, 170 * sy);
    peers.forEach(p => { if ((p.scene || 'TOWN') !== curScene) return; mctx.fillStyle = '#67E8F9'; mctx.beginPath(); mctx.arc(p.x * sx, p.y * sy, 3.2, 0, Math.PI * 2); mctx.fill(); });
    if (activeBirthdays().length) { mctx.fillStyle = '#FF6B6B'; mctx.beginPath(); mctx.arc(180 * sx, 198 * sy, 5, 0, Math.PI * 2); mctx.fill(); }
    mctx.fillStyle = '#DDF26B'; mctx.beginPath(); mctx.arc(me.x * sx, me.y * sy, 4.5, 0, Math.PI * 2); mctx.fill();
    // 镜头框
    const r = cv.getBoundingClientRect(), scale = Math.min((r.width * dpr) / viewW, (r.height * dpr) / (viewW * .66)), vh = (r.height * dpr) / scale;
    mctx.strokeStyle = 'rgba(255,255,255,.8)'; mctx.lineWidth = 1.5; mctx.strokeRect(camX * sx, camY * sy, viewW * sx, vh * sy);
  }

  function destroy() {
    if (closed) return;
    closed = true;
    if (typeof window !== 'undefined') { window.removeEventListener('resize', onWinResize); window.removeEventListener('keydown', onKeyDown); window.removeEventListener('keyup', onKeyUp); }
    try { lsSet('zx_online_prof_' + (opts.profileKey || 'default'), { name: me.name, color: me.color }); } catch (e) {}
    if (rootEl) rootEl.innerHTML = '';
    if (opts.onClose) try { opts.onClose(); } catch (e) {}
  }

  // 欢迎页：填昵称、选衣服颜色；云端房间若未登录给出登录入口
  function showWelcome(extraNotice) {
    const colors = ['#2F8F83', '#E8563F', '#3D5DBF', '#E0A33B', '#8A4FD6', '#D65DB1'];
    showModal(`
      <h2>🌍 一起专注 · 同服像素小镇</h2>
      <p>${mode === 'cloud' ? `你将进入云端世界「<b>${esc(room)}</b>」（App 与网页共用一个世界）。只同步昵称、坐标与动作，不同步你的任务内容。` : `服主世界已就绪（${esc(base || location.host)}）。你会有自己的专属小人，在地图里能和服主及其他玩家互相看见、走动与互动。`}</p>
      ${extraNotice ? `<p style="background:#FFF0E8;color:#A53322;padding:10px;border-radius:12px">${esc(extraNotice)}</p>` : ''}
      <div style="margin-top:12px;font-size:12px;font-weight:700">你的昵称（头顶名牌）</div>
      <input class="zxo-input" id="zxoMyName" maxlength="16" value="${esc(me.name)}" placeholder="输入你的名字">
      <div style="margin-top:8px;font-size:12px;font-weight:700">上衣颜色</div>
      <div class="zxo-swatches">${colors.map(c => `<span data-color="${c}" style="background:${c};${c === me.color ? 'border-color:#14231D' : ''}"></span>`).join('')}</div>
      <div style="background:#fff;border-radius:16px;padding:11px;margin-top:14px;font-size:11.5px;line-height:1.65">
        <b>操作说明</b><br>· 电脑：WASD / 方向键走动，E 或空格互动，点地面自动寻路，点小地图快速传送。<br>· 手机 / 平板：左下摇杆、点地面、点右侧「互动」。<br>· 点顶部区域名（如「东侧大农场」「镜湖栈桥」）直接飞到好玩的地方。
      </div>
      <div class="zxo-row">
        <button class="zxo-btn dark" id="zxoEnter" style="flex:1;padding:12px">进入小镇世界 →</button>
        ${mode === 'cloud' ? '<button class="zxo-btn pale" id="zxoGoLogin">登录朝夕账号</button>' : ''}
      </div>`, () => {
      modalRoot.querySelectorAll('[data-color]').forEach(el => el.onclick = () => { me.color = el.getAttribute('data-color'); showWelcome(extraNotice); });
      $('zxoEnter').onclick = async () => {
        me.name = $('zxoMyName').value.trim().slice(0, 16) || '小镇旅人';
        lsSet('zx_online_prof_' + (opts.profileKey || 'default'), { name: me.name, color: me.color });
        if (mode === 'cloud') {
          const cloud = cloudClient();
          const sess = cloud && cloud.auth ? await cloud.auth.getSession().catch(() => null) : null;
          const hasSess = sess && (sess.data || sess.session || sess.user) && !(sess.data && sess.data.session === null);
          if (!hasSess) { showWelcome('云端同服需要登录朝夕账号（数据库按登录身份隔离玩家行）。你可以点右侧「登录朝夕账号」完成邮箱登录后再回来，或切到「局域网服主」无需登录直接进服主世界。'); return; }
        }
        closeModal(); entered = true; camInit = false; forceBeat(); beat(true);
        say(`🎉 欢迎 ${me.name}！方向键/摇杆或点地面移动，点「互动」探索小镇`);
      };
      const lg = $('zxoGoLogin'); if (lg) lg.onclick = () => { if (opts.onLogin) opts.onLogin(); else if (window.ZhaoxiRank && window.ZhaoxiRank.openAccount) window.ZhaoxiRank.openAccount(); };
    });
  }

  refreshHud();
  requestAnimationFrame(render);
  showWelcome();
  const beatTimer = setInterval(() => { if (!closed) beat(false); }, 500);
  const hudTimer = setInterval(() => { if (!closed) refreshHud(); }, 1000);
  const origDestroyHud = destroy;
  destroy = function () { clearInterval(hudTimer); origDestroyHud(); };
  // 专注计时时如果人在专注状态，支持整房间共享倒计时同步
  const timerSync = setInterval(() => { if (entered && !closed && nowSafe() - lastFocusSync > 5000) { lastFocusSync = nowSafe(); } }, 1000);
  function nowSafe() { return Date.now(); }
  const origDestroy = destroy;
  destroy = function () { clearInterval(beatTimer); clearInterval(timerSync); origDestroy(); };

  return { destroy, openFarm, openBoard, state: me, peers };
}

const api = { mount, core: Core };
root.ZhaoxiOnlineTown = api;
if (typeof module !== 'undefined' && module.exports) module.exports = api;
if (typeof window !== 'undefined' && window.ZX_ONLINE_CONFIG) {
  const boot = () => { const el = document.getElementById('zxTownRoot'); if (el) window.__zxTownClient = window.ZhaoxiOnlineTown.mount(el, window.ZX_ONLINE_CONFIG); };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot); else setTimeout(boot, 0);
}
})(typeof window !== 'undefined' ? window : globalThis);
