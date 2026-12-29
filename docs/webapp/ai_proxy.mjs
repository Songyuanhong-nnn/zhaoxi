/**
 * 朝夕 Zhaoxi · 云端 AI 代理（服务端持有 Agnes API Key，Key 绝不进入 App / APK / GitHub）
 *
 * 安全与配额链路：
 *  1. App 只携带用户自己的朝夕登录 JWT（Authorization: Bearer ...），本模块向云端 /user/me 核验真实 user_id，绝不信任客户端传来的 userId。
 *  2. 调 Postgres SECURITY DEFINER 函数 ai_consume_quota 原子扣减：
 *     - 智能拆解（parse）：每用户每天免费 2 次（北京时间），用完后扣「加油余额」（购买或邀请码兑换获得）。
 *     - OCR 低置信 AI 复核（ocr）：每用户每月免费 4 次（北京时间），且服务端强制校验 confidence < 0.85（高置信不准扣费），用完后扣加油余额。
 *     - 客户端无法直接调用扣费/退款函数（函数内部校验只有服务端知道的 p_key），防止客户端刷 refund 自刷无限次数。
 *  3. 只有上游 Agnes 成功返回有效结果才计为消耗；网络失败、限流、返回非法格式都会自动调用 ai_refund_quota 把本次次数退还给用户。
 */

import fs from 'node:fs';
import { createHash } from 'node:crypto';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));

export const FREE_PARSE_DAILY = 2;
export const FREE_OCR_MONTHLY = 4;
export const OCR_CONFIDENCE_LIMIT = 0.85;

const CLOUD_BASE = (process.env.ZX_CLOUD_BASE || 'https://zhaoxi-rank.app.workbuddy.host').replace(/\/+$/, '');
const CLOUD_ACCESS_KEY = process.env.ZX_CLOUD_ACCESS_KEY || 'wbpk_g9yriTgGrA7Jtb3x2ceIq6_ohio1IeMhkQ46C8obOrVqrSxm8BTEoGX';

let envCache = { at: 0, data: {} };

/** 读取 .env（每 30 秒检查一次 mtime，改 Key 后无需重建镜像，重启即生效或 30 秒内热加载）。 */
export function loadEnv(force = false) {
  const now = Date.now();
  if (!force && now - envCache.at < 30_000) return envCache.data;
  const out = {};
  try {
    const fp = path.join(__dirname, '.env');
    if (fs.existsSync(fp)) {
      for (const line of fs.readFileSync(fp, 'utf8').split(/\r?\n/)) {
        const s = line.trim();
        if (!s || s.startsWith('#')) continue;
        const i = s.indexOf('=');
        if (i <= 0) continue;
        const k = s.slice(0, i).trim();
        let v = s.slice(i + 1).trim();
        if ((v.startsWith('"') && v.endsWith('"')) || (v.startsWith("'") && v.endsWith("'"))) v = v.slice(1, -1);
        out[k] = v;
      }
    }
  } catch { /* ignore malformed env */ }
  envCache = { at: now, data: out };
  return out;
}

function cfgVal(env, key, fallback = '') {
  return (process.env[key] || env[key] || fallback || '').trim();
}

export function aiServerConfig() {
  const env = loadEnv();
  const key = cfgVal(env, 'AGNES_API_KEY', '');
  return {
    agnesKey: key.replace(/^Bearer\s+/i, '').trim(),
    baseUrl: cfgVal(env, 'AGNES_BASE_URL', 'https://api.agnes-ai.cn/v1').replace(/\/+$/, '').replace(/\/chat\/completions$/, ''),
    model: cfgVal(env, 'AGNES_MODEL', 'agnes-3.0-flash') || 'agnes-3.0-flash',
    altModel: cfgVal(env, 'AGNES_ALT_MODEL', 'agnes-2.5-flash') || 'agnes-2.5-flash',
    serverSecret: cfgVal(env, 'AI_SERVER_SECRET', ''),
    adminToken: cfgVal(env, 'AI_ADMIN_TOKEN', '')
  };
}

/** 公开的套餐定义（价格与次数只能服务端定，防客户端改包篡改价格/次数）。 */
export const PUBLIC_PACKAGES = [
  { id: 'parse_30', title: '智能拆解加油包 · 30次', priceCents: 490, parseCredits: 30, ocrCredits: 0, hint: '临时赶 DDL / 论文季加量' },
  { id: 'parse_100', title: '智能拆解畅享包 · 100次', priceCents: 1290, parseCredits: 100, ocrCredits: 0, hint: '平均每天 3 次以上，重度拆解用户' },
  { id: 'ocr_10', title: 'OCR AI 复核包 · 10次', priceCents: 390, parseCredits: 0, ocrCredits: 10, hint: '准考证复核 / 课表 AI 整理共用' },
  { id: 'combo_65', title: '学习组合包 · 50拆解+15复核', priceCents: 990, parseCredits: 50, ocrCredits: 15, hint: '拆解与拍照复核都够用，性价比最高' }
];

export class UpstreamError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}

function todayShanghai() {
  const parts = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date());
  return parts; // YYYY-MM-DD
}

function isValidIsoDate(s) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(String(s || ''))) return false;
  const d = new Date(s + 'T00:00:00Z');
  return !Number.isNaN(d.getTime()) && d.toISOString().slice(0, 10) === s;
}

function normHm(s) {
  const raw = String(s || '').trim();
  const m = /(\d{1,2})\s*(?:[:：时点]|\s)\s*(\d{1,2})?/.exec(raw);
  if (!m) return '';
  let h = Number(m[1]);
  const mi = m[2] !== undefined ? Number(m[2]) : 0;
  if (h < 0 || h > 23 || mi < 0 || mi > 59) return '';
  if (/(下午|晚上|今晚|午后|pm)/i.test(raw) && h < 12) h += 12;
  else if (/中午/.test(raw) && h < 11) h += 12;
  else if (/凌晨/.test(raw) && h === 12) h = 0;
  return String(h).padStart(2, '0') + ':' + String(mi).padStart(2, '0');
}

function cleanTitle(t) {
  return String(t || '').trim().replace(/^["'「『\s]+|["'」』\s。，,]+$/g, '').replace(/\s+/g, ' ').slice(0, 24);
}

/** 纯函数：从模型返回内容解析 AI 拆解数组并清洗字段（绝不让非法日期/时间混入 App）。 */
export function parseAiParseItems(content, fallbackToday = todayShanghai()) {
  const text = String(content || '').replace(/```(?:json)?/gi, '');
  const start = text.indexOf('['), end = text.lastIndexOf(']');
  if (start < 0 || end <= start) return [];
  let arr = null;
  try { arr = JSON.parse(text.slice(start, end + 1)); } catch { return []; }
  if (!Array.isArray(arr)) return [];
  const types = ['作业', '考试', '会议', '任务'];
  const out = [];
  for (const o of arr.slice(0, 20)) {
    if (!o || typeof o !== 'object') continue;
    const title = cleanTitle(o.title || o.t);
    if (!title) continue;
    let date = String(o.date || o.d || '').trim();
    if (!isValidIsoDate(date)) date = isValidIsoDate(fallbackToday) ? fallbackToday : todayShanghai();
    const time = normHm(o.time || o.tm || '');
    let type = String(o.type || o.ty || '任务').trim();
    if (!types.includes(type)) {
      if (/会|meeting/i.test(type)) type = '会议';
      else if (/考|exam/i.test(type)) type = '考试';
      else if (/作业|作业|作业|homework|assignment|实验报告/i.test(type)) type = '作业';
      else type = '任务';
    }
    out.push({ title, date, time, type, place: String(o.place || o.p || '').trim().slice(0, 40) });
  }
  return out;
}

function normExamOne(o) {
  if (!o || typeof o !== 'object') return null;
  const subject = String(o.subject || '').trim().slice(0, 40);
  let date = String(o.date || '').trim();
  const dm = /(\d{4})\D{0,2}(\d{1,2})\D{0,2}(\d{1,2})/.exec(date);
  if (dm) date = `${dm[1]}-${String(Number(dm[2])).padStart(2, '0')}-${String(Number(dm[3])).padStart(2, '0')}`;
  if (!isValidIsoDate(date)) date = '';
  const obj = {
    subject,
    date,
    startTime: normHm(o.startTime),
    endTime: normHm(o.endTime),
    place: String(o.place || '').trim().slice(0, 50),
    seatNo: String(o.seatNo || '').replace(/[^\dA-Za-z]/g, '').slice(0, 10),
    ticketNo: ''
  };
  if (!obj.subject && !obj.date && !obj.startTime) return null;
  return obj;
}

/** 纯函数：从模型输出提取准考证复核 JSON，强制 ticketNo 为空（不存准考证号）。 */
export function parseExamVerifyJson(content) {
  return parseExamVerifyList(content)[0] || null;
}

/** 支持单场准考证（对象）与考试安排表（多行数组）两种返回；返回数组。 */
export function parseExamVerifyList(content) {
  const text = String(content || '').replace(/```(?:json)?/gi, '');
  const out = [];
  const aStart = text.indexOf('['), aEnd = text.lastIndexOf(']');
  const oStart = text.indexOf('{'), oEnd = text.lastIndexOf('}');
  if (aStart >= 0 && aEnd > aStart && (oStart < 0 || aStart < oStart)) {
    try {
      const arr = JSON.parse(text.slice(aStart, aEnd + 1));
      if (Array.isArray(arr)) {
        for (const item of arr.slice(0, 40)) {
          const one = normExamOne(item);
          if (one && !out.some(x => x.subject === one.subject && x.date === one.date && x.startTime === one.startTime)) out.push(one);
        }
      }
    } catch { /* fall through */ }
  }
  if (!out.length && oStart >= 0 && oEnd > oStart) {
    try {
      const root = JSON.parse(text.slice(oStart, oEnd + 1));
      if (root && Array.isArray(root.exams)) {
        for (const item of root.exams.slice(0, 40)) {
          const one = normExamOne(item);
          if (one && !out.some(x => x.subject === one.subject && x.date === one.date && x.startTime === one.startTime)) out.push(one);
        }
      } else {
        const one = normExamOne(root);
        if (one) out.push(one);
      }
    } catch { /* ignore */ }
  }
  return out;
}

const WD_CN = { '一': 1, '二': 2, '三': 3, '四': 4, '五': 5, '六': 6, '日': 7, '天': 7 };

function normWeekday(v) {
  if (typeof v === 'number' && v >= 1 && v <= 7) return v;
  const s = String(v || '').trim();
  const n = Number(s);
  if (n >= 1 && n <= 7) return n;
  const m = /(?:星期|周|礼拜)\s*([一二三四五六日天1-7])/.exec(s);
  if (m) return WD_CN[m[1]] || Number(m[1]) || 0;
  return 0;
}

/** 周次清洗成纯数字/区间逗号串（Course.inWeek 可直接识别），支持单双周展开。 */
function normWeeksSpec(raw) {
  const s = String(raw || '').replace(/[（(\[【]/g, '(').trim();
  if (!s) return '';
  const parity = /单/.test(s) && !/单双|单周?\s*和?\s*双/.test(s) ? 1 : (/双/.test(s) && !/单双/.test(s) ? 2 : 0);
  const nums = new Set();
  const rangeRe = /(\d{1,2})\s*(?:-|~|—|–|至|到)\s*(\d{1,2})/g;
  let m;
  while ((m = rangeRe.exec(s)) !== null) {
    const a = Number(m[1]), b = Number(m[2]);
    if (a >= 1 && b <= 30 && b >= a) for (let i = a; i <= b; i++) nums.add(i);
  }
  if (!nums.size) {
    const s2 = s.replace(/周次|教学周|第|周/g, ' ');
    for (const part of s2.split(/[,，、\s]+/)) {
      const n = Number(part);
      if (n >= 1 && n <= 30) nums.add(n);
    }
  }
  const arr = [...nums].filter(n => (parity === 1 ? n % 2 === 1 : parity === 2 ? n % 2 === 0 : true)).sort((a, b) => a - b);
  // 连续整数区间压缩回 a-b（避免 weeks 显示成 1,2,3,...,16 超长串）；单双周奇偶序列保持逗号串
  if (parity !== 0) return arr.join(',');
  const parts = [];
  let i = 0;
  while (i < arr.length) {
    let j = i;
    while (j + 1 < arr.length && arr[j + 1] === arr[j] + 1) j++;
    if (j - i >= 2) parts.push(arr[i] + '-' + arr[j]);
    else for (let k = i; k <= j; k++) parts.push(String(arr[k]));
    i = j + 1;
  }
  return parts.join(',');
}

/** 纯函数：把模型输出的课表 JSON 数组清洗为 App 可直接入库的课程数组。 */
export function parseCourseVerifyJson(content) {
  const text = String(content || '').replace(/```(?:json)?/gi, '');
  const aStart = text.indexOf('['), aEnd = text.lastIndexOf(']');
  let arr = null;
  if (aStart >= 0 && aEnd > aStart) {
    try { const p = JSON.parse(text.slice(aStart, aEnd + 1)); if (Array.isArray(p)) arr = p; } catch { /* fallback below */ }
  }
  if (!arr) {
    const oStart = text.indexOf('{'), oEnd = text.lastIndexOf('}');
    if (oStart >= 0 && oEnd > oStart) {
      try { const o = JSON.parse(text.slice(oStart, oEnd + 1)); if (o && Array.isArray(o.courses)) arr = o.courses; } catch { /* ignore */ }
    }
  }
  if (!arr) return [];
  const out = [];
  for (const o of arr.slice(0, 160)) {
    if (!o || typeof o !== 'object') continue;
    let name = String(o.name || o.title || '').trim().replace(/^[「"']+|["'」]+$/g, '');
    if (name.length < 2 || /^(课程名|课程名称|课程|科目)$/.test(name)) continue;
    name = name.slice(0, 20);
    const wd = normWeekday(o.weekday);
    if (wd < 1 || wd > 7) continue;
    let sp = Number(o.startPeriod), ep = Number(o.endPeriod);
    const periodSrc = String(o.period || o.periods || o.jieci || (typeof o.startPeriod === 'string' ? o.startPeriod : '') || (typeof o.endPeriod === 'string' ? o.endPeriod : ''));
    const pm = /(\d{1,2})\s*(?:-|~|—|–|至|到|，|,|、)?\s*(\d{1,2})?/.exec(periodSrc);
    if (!Number.isFinite(sp) || sp < 1) {
      if (!pm) continue;
      sp = Number(pm[1]); ep = pm[2] ? Number(pm[2]) : sp;
    } else if ((!Number.isFinite(ep) || ep < sp) && typeof o.endPeriod === 'string') {
      const em = /(\d{1,2})/.exec(o.endPeriod);
      if (em) ep = Number(em[1]);
    }
    if (!Number.isFinite(sp) || sp < 1) continue;
    sp = Math.round(sp);
    ep = Number.isFinite(ep) && ep >= sp ? Math.round(ep) : sp;
    if (sp > 14 || ep > 14) continue;
    const item = {
      name,
      weekday: wd,
      startPeriod: sp,
      endPeriod: ep,
      weeks: normWeeksSpec(o.weeks || ''),
      place: String(o.place || '').trim().replace(/\s+/g, '').slice(0, 20),
      teacher: String(o.teacher || '').trim().slice(0, 12)
    };
    if (!out.some(x => x.name === item.name && x.weekday === item.weekday && x.startPeriod === item.startPeriod && x.endPeriod === item.endPeriod && x.weeks === item.weeks)) out.push(item);
  }
  return out;
}

export function buildCourseParsePrompts(rawText) {
  const clean = String(rawText || '').slice(0, 6500);
  return {
    system: '你是大学教务系统课表解析专家。用户给你课表 OCR 文字、PDF 提取文字或口语化课程描述（可能很拗口、换行错乱、带图标符号、校区前缀、单双周或周次区间）。请还原成结构化课程列表，只输出 JSON 数组，不要任何解释或代码块。每个元素格式：{"name":"课程名","weekday":1,"startPeriod":1,"endPeriod":2,"weeks":"1-16","place":"上课教室","teacher":"教师"}。硬性规则：1) weekday 为 1~7（周一=1，星期日/周天=7）；2) startPeriod/endPeriod 为第几节（"1-2节"或"第1-2节"或"(1-2节)"都是 startPeriod=1,endPeriod=2；没写结束节就用起止节相同值）；3) weeks 写 "1-16" 或 "1,3,5" 形式不带"周"字；若是单周或周次后带"(单)"，展开为奇数周逗号串如"1,3,5,7,9,11,13,15"；若是双周或"(双)"展开为偶数周逗号串；没写周次留空字符串；4) 课程名拼接被换行拆断的名字（如"微生物酶"+"工程"→"微生物酶工程"），去掉★●◎○等装饰符号、教学班代码（如生工2506）、学分/考查等无关字样；5) place 提取教室（如"崇文2-308"或"弘文1-319"），有校区前缀可保留校区也可去掉"校区"两字后的多余空格，去掉多余空格让"崇文3 - 305"变成"崇文3-305"；6) 同一时间段同一教室的多门不同课、或同一格子里并列的两门课要分别输出；7) 绝不编造原文没有的日期时间、教室或周次，确实没有就留空字符串。',
    user: `课表原始文字（已去敏）：\n${clean}`
  };
}

export function buildClueParsePrompts(title, body, today) {
  return {
    system: '你是朝夕 App 的邮件行程线索智能拆解助手。请把一封邮件的标题与正文拆解为结构化日程安排。规则：1) 若邮件标题包含具体事项（非空泛词），以标题事项为核心拟定 title（2-14 字简短中文名词短语），邮件正文用于补全日期、时间、地点；2) 若标题空泛无意义（如「出来玩」「在吗」「通知」「hi」），忽略原标题，从邮件正文中的具体安排拟出明确标题（如「海底捞聚餐」「看电影」）；3) date 输出 YYYY-MM-DD（以给定今天为基准推算「明天/周六/下周三」等相对日期），原文完全没提日期时留空字符串，绝不编造日期；4) time 输出 24 小时制 HH:mm（如晚上七点=19:00），没有明确时刻留空字符串；5) type 只能从这些中文标签中选最贴切的一个：「任务」「会议」「作业」「考试」「聚餐」「旅游」「电影」「约会社交」「看病」「健身」「购物」；6) place 填地点，没有留空。同一封邮件若有多个不同时间点的独立安排最多拆 5 条，同一件事不要重复拆。只输出 JSON 数组，不要任何解释或代码块标记：[{"title":"聚餐","date":"YYYY-MM-DD","time":"19:00","type":"聚餐","place":"海底捞"}]。',
    user: `今天是 ${today}。\n邮件标题：${String(title || '').slice(0, 200)}\n邮件正文：\n${String(body || '').slice(0, 5600)}`
  };
}

export function parseClueParseItems(content, fallbackToday = todayShanghai()) {
  const text = String(content || '').replace(/```(?:json)?/gi, '');
  const start = text.indexOf('['), end = text.lastIndexOf(']');
  if (start < 0 || end <= start) return [];
  let arr = null;
  try { arr = JSON.parse(text.slice(start, end + 1)); } catch { return []; }
  if (!Array.isArray(arr)) return [];
  const allowedTypes = ['作业', '考试', '会议', '任务', '聚餐', '旅游', '旅行', '电影', '约会社交', '约会', '看病', '医疗', '健身', '购物'];
  const out = [];
  for (const o of arr.slice(0, 8)) {
    if (!o || typeof o !== 'object') continue;
    const title = cleanTitle(o.title || o.t);
    if (!title) continue;
    let date = String(o.date || o.d || '').trim();
    if (!isValidIsoDate(date)) date = '';
    const time = normHm(o.time || o.tm || '');
    let type = String(o.type || o.ty || '任务').trim();
    if (!allowedTypes.includes(type)) type = '任务';
    if (type === '旅行') type = '旅游';
    out.push({ title, date, time, type, place: String(o.place || o.p || '').trim().slice(0, 40) });
  }
  return out;
}

export function buildParsePrompts(text, today, localDraft = []) {
  const draftBrief = (Array.isArray(localDraft) ? localDraft : []).slice(0, 20).map(x => ({
    title: String(x.title || '').slice(0, 40), date: String(x.date || ''), time: String(x.time || ''), type: String(x.type || x.typeLabel || ''), place: String(x.place || '')
  }));
  return {
    system: '你是朝夕 App 的中文日程拆解助手。请把用户口语/通知文本拆成结构化日程，并参考本地草稿修正。要求：1) title 尽量用简短中文名词短语（一般 2-10 字，如「论文投稿」「实验室组会」「高数作业」），去掉「我要/把/上去/一下」等口语壳，但保留科目、对象等必要限定；2) date 用 YYYY-MM-DD（今天是基准推算「明天/后天/下周一」），原文没提日期就留空字符串，绝不编造日期；3) time 用 24 小时制 HH:mm（如下午三点=15:00），没具体时间留空字符串；4) type 只能是「作业」「考试」「会议」「任务」之一（聚餐/电影/旅行等归「任务」）；5) place 填地点，没有留空。只输出 JSON 数组，不要任何解释或代码块标记，格式 [{"title":"论文投稿","date":"YYYY-MM-DD","time":"","type":"任务","place":""}]。',
    user: `今天是 ${today}。\n本地草稿参考（可修正其中的错误）：${JSON.stringify(draftBrief)}\n用户原文：\n${String(text || '').slice(0, 3500)}`
  };
}

export function buildOcrPrompts(scene, rawText) {
  const clean = String(rawText || '').slice(0, scene === 'course' ? 6500 : 6000);
  if (scene === 'exam') {
    return {
      system: '你是准考证/考试安排 OCR 校对员。下面是手机离线 OCR 或 PDF 提取出的带噪文字（可能有形近字错字如 0/O、1/l、O/口、数字间多余空格如"2 0 2 6 - 1 2 - 2 1"、时间 1O:3O、教室名"崇文3 - 305"带空格等）。请结合上下文常识修正 OCR 错字与多余空格。规则：1) 如果只有一场考试，只输出一个 JSON 对象 {"subject":"科目","date":"YYYY-MM-DD","startTime":"HH:mm","endTime":"HH:mm","place":"考场教室","seatNo":"座位号","ticketNo":""}；如果原文包含多场考试（如考试安排表每行一场），输出 JSON 数组，每场一个上述对象，不要遗漏任何一行，序号列不是科目；2) ticketNo 必须永远是空字符串；3) 绝不输出姓名、学号、考生号、身份证号等隐私字段；4) 时间统一 24 小时制 HH:mm（如 10:20-12:20 拆成 startTime=10:20,endTime=12:20），教室去掉数字与连字符间多余空格，科目里的括号序号（如 生物化学（1））保留，无法确定的字段留空字符串，绝不编造。',
      user: `离线 OCR / PDF 原文（含噪声）：\n${clean}`
    };
  }
  if (scene === 'meeting') {
    return {
      system: '你是线上会议通知 OCR 校对员。请修正给定 OCR 文本中的形近字错误（如 O/0、l/1、：/、会议号中多余空格或横线），提取会议主题、日期时间、会议号和链接。只按下面纯文本格式输出（某行原文确实没有就不写该行，绝不编造会议号或时间）：\n会议主题：xxx\n时间：YYYY-MM-DD HH:mm\n会议号：纯数字\n链接：https://...\n平台：腾讯会议/钉钉/飞书等',
      user: `离线 OCR 原文：\n${clean}`
    };
  }
  return {
    system: '你是大学课表 OCR 校对员。请修正 OCR 文本中的错字，按行提取课程安排。每行严格输出：星期X 第a-b节 课程名称 上课地点（如：周一 第1-2节 高等数学 教一205）。某字段确实没有就省略对应部分，绝不编造。只输出课程行，不要解释。',
    user: `离线 OCR 原文：\n${clean}`
  };
}

async function postAgnesOnce(cfg, model, systemPrompt, userPrompt, maxTokens) {
  const ac = new AbortController();
  const timer = setTimeout(() => ac.abort(), 24_000);
  try {
    const r = await fetch(cfg.baseUrl + '/chat/completions', {
      method: 'POST',
      headers: { 'Authorization': 'Bearer ' + cfg.agnesKey, 'Content-Type': 'application/json; charset=utf-8', 'Accept': 'application/json' },
      body: JSON.stringify({
        model, temperature: 0.15, max_tokens: maxTokens || 1200, stream: false,
        messages: [{ role: 'system', content: systemPrompt }, { role: 'user', content: userPrompt }]
      }),
      signal: ac.signal
    });
    const txt = await r.text();
    if (!r.ok) {
      const msg = r.status === 401 || r.status === 403 ? '服务端 Agnes Key 无效或已过期，请联系管理员核对'
        : r.status === 429 ? 'Agnes 免费模型当前拥挤限流（429），请稍后再试'
        : r.status === 402 ? 'Agnes 免费额度暂不可用（402），请稍后再试'
        : `Agnes 服务暂不可用（HTTP ${r.status}）`;
      throw new UpstreamError(r.status, msg);
    }
    const j = JSON.parse(txt);
    const content = j?.choices?.[0]?.message?.content || '';
    return String(content);
  } catch (e) {
    if (e instanceof UpstreamError) throw e;
    if (e && e.name === 'AbortError') throw new UpstreamError(504, 'AI 响应超时（24 秒），请稍后再试');
    throw new UpstreamError(0, '连不上 Agnes AI 服务器（网络波动），请稍后再试');
  } finally {
    clearTimeout(timer);
  }
}

export async function callAgnesChat(systemPrompt, userPrompt, maxTokens = 1200) {
  const cfg = aiServerConfig();
  if (!cfg.agnesKey) {
    throw new UpstreamError(503, '服务端还未配置 Agnes API Key（把 Key 发给作者写入服务端 .env 即可立即开通，用户端无需填 Key）');
  }
  try {
    return await postAgnesOnce(cfg, cfg.model, systemPrompt, userPrompt, maxTokens);
  } catch (e) {
    if (e instanceof UpstreamError && (e.status === 400 || e.status === 404) && cfg.altModel && cfg.altModel !== cfg.model) {
      return postAgnesOnce(cfg, cfg.altModel, systemPrompt, userPrompt, maxTokens);
    }
    throw e;
  }
}

/** 本地开发联调用模拟输出（仅在 .env 显式设 AI_LOCAL_MOCK=1 时启用，线上 .env 不配置此项）。 */
function localMockChat(mode, body) {
  if (mode === 'parse') {
    const today = body.today || todayShanghai();
    const t = String(body.text || '').slice(0, 18);
    return JSON.stringify([{ title: t.replace(/^(明天|今天|后天)/, '') || 'AI测试事项', date: today, time: '15:00', type: '任务', place: '' }]);
  }
  if (body.scene === 'exam') {
    return JSON.stringify({ subject: '线性代数（AI复核）', date: body.rawText.match(/\d{4}-\d{1,2}-\d{1,2}/)?.[0] || '', startTime: '14:00', endTime: '16:00', place: '教一302', seatNo: '18', ticketNo: '' });
  }
  return '会议主题：AI复核组会\n时间：' + todayShanghai() + ' 15:00\n会议号：123456789';
}

function sendJson(res, status, obj) {
  const buf = Buffer.from(JSON.stringify(obj), 'utf8');
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': buf.length,
    'Cache-Control': 'no-store',
    'Access-Control-Allow-Origin': '*',
    'Access-Control-Allow-Headers': 'Content-Type, Authorization, x-wb-webapp-access-key, x-zx-admin-token, x-zx-user-token',
    'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
    'Access-Control-Allow-Private-Network': 'true'
  });
  res.end(buf);
}

async function rpcCloud(name, payload, userToken = null) {
  const ac = new AbortController();
  const timer = setTimeout(() => ac.abort(), 12_000);
  try {
    const headers = { 'Content-Type': 'application/json; charset=utf-8', 'Accept': 'application/json', 'x-wb-webapp-access-key': CLOUD_ACCESS_KEY, 'Prefer': 'return=representation' };
    if (userToken) headers['Authorization'] = 'Bearer ' + userToken;
    const r = await fetch(`${CLOUD_BASE}/.cloud/database/rest/rpc/${name}`, { method: 'POST', headers, body: JSON.stringify(payload), signal: ac.signal });
    const txt = await r.text();
    let j = null; try { j = JSON.parse(txt); } catch {}
    return { code: r.status, body: j ?? txt };
  } finally { clearTimeout(timer); }
}

async function verifyTokenDetail(token) {
  const r = await rpcCloud('ai_quota_status', {}, token);
  const b = (r.body && typeof r.body === 'object') ? r.body : null;
  const ok = r.code === 200 && b && b.ok === true;
  let uid = '';
  const parts = token.split('.');
  if (parts.length === 3) {
    try { uid = String(JSON.parse(Buffer.from(parts[1], 'base64url').toString('utf8')).sub || ''); } catch {}
  }
  if (ok) {
    if (!uid) uid = createHash('sha256').update(token).digest('hex').slice(0, 24);
    return { ok: true, user: { token, uid, quotaBody: b }, diag: { rpcStatus: r.code } };
  }
  const errCode = b ? String(b.code || b.error || b.reason || '').slice(0, 40) : '';
  return { ok: false, diag: { rpcStatus: r.code, rpcCode: errCode } };
}

function extractToken(req) {
  const custom = String(req.headers['x-zx-user-token'] || '').trim();
  if (custom) return { token: custom, source: 'custom' };
  const h = String(req.headers['authorization'] || '');
  const m = /^Bearer\s+(.+)$/i.exec(h);
  if (m) return { token: m[1].trim(), source: 'auth' };
  return { token: '', source: 'none' };
}

async function verifyBearerUser(req) {
  const { token } = extractToken(req);
  if (token.length < 20 || token.length > 4096) return null;
  try {
    const d = await verifyTokenDetail(token);
    return d.ok ? d.user : null;
  } catch { return null; }
}

// 简易内存限流：同一用户每分钟最多 15 次 AI 上游尝试，防脚本瞬间打爆上游并发（不影响正常点击）
const recentHits = new Map();
function allowRate(uid) {
  const now = Date.now();
  const arr = (recentHits.get(uid) || []).filter(t => now - t < 60_000);
  if (arr.length >= 15) return false;
  arr.push(now); recentHits.set(uid, arr);
  return true;
}

function quotaErrorMessage(code) {
  if (code === 'quota_exhausted') return '';
  if (code === 'login_required') return '请先登录朝夕账号再使用云端 AI 次数';
  return '暂时无法核验次数额度，请稍后再试';
}

export async function handleAiApi(req, res, route, readBody) {
  try {
    if (route.startsWith('/api/weather/')) return await handleWeatherApi(req, res, route, readBody);
    const cfg = aiServerConfig();

    if (route === '/api/ai/admin' && req.method === 'POST') {
      if (!cfg.adminToken || String(req.headers['x-zx-admin-token'] || '') !== cfg.adminToken) {
        sendJson(res, 403, { ok: false, message: '管理令牌不正确' }); return true;
      }
      let body = {}; try { body = JSON.parse(await readBody(req, 32 * 1024) || '{}'); } catch {}
      const action = String(body.action || '');
      const r = await rpcCloud('ai_admin_ops', { p_action: action, p_payload: body, p_key: cfg.serverSecret }, null);
      sendJson(res, 200, typeof r.body === 'object' && r.body !== null ? r.body : { ok: false, message: '后台服务返回异常' });
      return true;
    }

    if (route === '/api/ai/health' && req.method === 'GET') {
      sendJson(res, 200, {
        ok: true, service: 'zhaoxi-ai-proxy', providerReady: !!cfg.agnesKey,
        model: cfg.model, serverSecretLoaded: cfg.serverSecret.length >= 32,
        rules: { parseDailyFree: FREE_PARSE_DAILY, ocrMonthlyFree: FREE_OCR_MONTHLY, ocrConfidenceBelow: OCR_CONFIDENCE_LIMIT }
      });
      return true;
    }

    if (route === '/api/ai/quota' && req.method === 'GET') {
      const user = await verifyBearerUser(req);
      if (!user) {
        sendJson(res, 401, { ok: false, code: 'login_required', message: '登录朝夕账号后可查看与使用云端 AI 次数；本地拆解与离线 OCR 永久免费不限次。' });
        return true;
      }
      const r = user.quotaBody ? { code: 200, body: user.quotaBody } : await rpcCloud('ai_quota_status', {}, user.token);
      if (r.code !== 200 || !r.body || typeof r.body !== 'object') {
        sendJson(res, 502, { ok: false, code: 'quota_rpc_error', message: '额度服务暂时不可用，请稍后再试' }); return true;
      }
      sendJson(res, 200, {
        ok: true,
        quota: r.body,
        providerReady: !!cfg.agnesKey,
        model: cfg.model,
        packages: PUBLIC_PACKAGES,
        rules: { parseDailyFree: FREE_PARSE_DAILY, ocrMonthlyFree: FREE_OCR_MONTHLY, ocrConfidenceBelow: OCR_CONFIDENCE_LIMIT }
      });
      return true;
    }

    if ((route === '/api/ai/parse' || route === '/api/ai/clue-parse' || route === '/api/ai/ocr-verify' || route === '/api/ai/course-parse') && req.method === 'POST') {
      const user = await verifyBearerUser(req);
      if (!user) {
        sendJson(res, 401, { ok: false, code: 'login_required', message: '使用云端 AI 需要先登录朝夕账号（用于按人统计每日/每月免费次数）；不登录仍可免费无限次使用本地拆解和离线 OCR。' });
        return true;
      }
      if (!allowRate(user.uid)) {
        sendJson(res, 429, { ok: false, code: 'rate_limited', message: '点击太频繁啦，请 1 分钟后再试' }); return true;
      }
      let body = {}; try { body = JSON.parse(await readBody(req, 256 * 1024) || '{}'); } catch {}
      const isCourseParse = route === '/api/ai/course-parse';
      const isClueParse = route === '/api/ai/clue-parse';
      const isParse = route === '/api/ai/parse' || isCourseParse;
      const kind = isClueParse ? 'parse' : (isParse ? (isCourseParse ? 'ocr' : 'parse') : 'ocr');

      let textInput = '';
      let confidence = 1;
      if (isCourseParse) {
        textInput = String(body.rawText || '').trim();
        if (textInput.length < 2 || textInput.length > 7000) {
          sendJson(res, 400, { ok: false, code: 'bad_input', message: '课表文字需在 2～7000 字之间（长课表可分两段调用）' }); return true;
        }
        // 课表 AI 整理与准考证 AI 复核共用同一个「每月 4 次免费 OCR + OCR 加油包」额度桶；
        // 该入口由用户主动点击触发，不强制 confidence < 0.85（拗口文本、文件文本本身没有置信度概念）。
      } else if (!isParse) {
        textInput = String(body.rawText || '').trim();
        confidence = Number(body.confidence);
        const scene = String(body.scene || 'exam');
        const forceExplicit = body.force === true && (scene === 'exam' || scene === 'course');
        if (textInput.length < 2 || textInput.length > 7000) {
          sendJson(res, 400, { ok: false, code: 'bad_input', message: 'OCR 文本为空或过长，无法复核' }); return true;
        }
        // 服务端强校验：置信度足够高时不准消耗 OCR AI 次数（用户主动点「AI 整理/识别」并 force=true 时除外，仍扣同一个免费 4 次池）
        if (!forceExplicit && (!Number.isFinite(confidence) || confidence >= OCR_CONFIDENCE_LIMIT)) {
          sendJson(res, 200, { ok: false, code: 'confidence_ok', message: `当前识别置信度 ${Math.round((Number.isFinite(confidence) ? confidence : 1) * 100)}% 已足够高，无需消耗 AI 复核次数` });
          return true;
        }
      } else if (isClueParse) {
        const ct = String(body.title || '').trim(), cb = String(body.body || body.text || '').trim();
        textInput = (ct + '\n' + cb).trim();
        if (textInput.length < 2 || cb.length > 6200) {
          sendJson(res, 400, { ok: false, code: 'bad_input', message: '邮件标题与正文为空或正文超过长度上限（6200 字）' }); return true;
        }
      } else {
        textInput = String(body.text || '').trim();
        if (textInput.length < 2 || textInput.length > 4000) {
          sendJson(res, 400, { ok: false, code: 'bad_input', message: '请输入 2～4000 字之间的文本再让 AI 拆解' }); return true;
        }
      }

      // 原子扣减（扣免费额度优先，再扣加油余额）
      const c = await rpcCloud('ai_consume_quota', { p_kind: kind, p_key: cfg.serverSecret }, user.token);
      if (c.code !== 200 || !c.body || typeof c.body !== 'object') {
        sendJson(res, 502, { ok: false, code: 'quota_rpc_error', message: '额度服务开小差了，本次未扣次数，请稍后再试' }); return true;
      }
      if (!c.body.allowed) {
        sendJson(res, 200, {
          ok: false, code: c.body.reason || 'quota_exhausted', quota: c.body,
          message: c.body.reason === 'quota_exhausted' ? '' : quotaErrorMessage(c.body.reason)
        });
        return true;
      }

      const consumeSource = String(c.body.source || 'free');
      const refund = async () => {
        try {
          const rf = await rpcCloud('ai_refund_quota', { p_kind: kind, p_source: consumeSource, p_key: cfg.serverSecret }, user.token);
          return rf.code === 200 && rf.body && typeof rf.body === 'object' ? rf.body : c.body;
        } catch { return c.body; }
      };

      try {
        let content = '';
        if (isClueParse) {
          const today = /^\d{4}-\d{2}-\d{2}$/.test(String(body.today || '')) ? String(body.today) : todayShanghai();
          const pr = buildClueParsePrompts(String(body.title || '').trim(), String(body.body || body.text || '').trim(), today);
          content = (process.env.AI_LOCAL_MOCK === '1') ? '[]' : await callAgnesChat(pr.system, pr.user, 1600);
          const items = parseClueParseItems(content, today);
          if (!items.length) throw new UpstreamError(502, 'AI 未能从邮件中拆出明确事项，本次次数已退回（可改用本地免费拆解）');
          sendJson(res, 200, { ok: true, items, provider: 'agnes', model: cfg.model, quota: c.body });
          return true;
        }
        if (isCourseParse) {
          const pr = buildCourseParsePrompts(textInput);
          content = (process.env.AI_LOCAL_MOCK === '1') ? '[]' : await callAgnesChat(pr.system, pr.user, 3200);
          const courses = parseCourseVerifyJson(content);
          if (!courses.length) throw new UpstreamError(502, 'AI 没能整理出明确课程，本次次数已退回');
          sendJson(res, 200, { ok: true, scene: 'course_struct', text: JSON.stringify(courses), courses, provider: 'agnes', model: cfg.model, quota: c.body });
          return true;
        }
        if (isParse) {
          const today = /^\d{4}-\d{2}-\d{2}$/.test(String(body.today || '')) ? String(body.today) : todayShanghai();
          const pr = buildParsePrompts(textInput, today, body.localDraft);
          content = (process.env.AI_LOCAL_MOCK === '1') ? localMockChat('parse', body) : await callAgnesChat(pr.system, pr.user, 1200);
          const items = parseAiParseItems(content, today);
          if (!items.length) throw new UpstreamError(502, 'AI 返回格式无法解析，已退回次数并保留本地拆解结果');
          sendJson(res, 200, { ok: true, items, provider: 'agnes', model: cfg.model, quota: c.body });
          return true;
        } else {
          const scene = ['exam', 'meeting', 'course'].includes(String(body.scene)) ? String(body.scene) : 'exam';
          const pr = buildOcrPrompts(scene, textInput);
          const maxTok = scene === 'exam' ? 2200 : 1400;
          content = (process.env.AI_LOCAL_MOCK === '1') ? localMockChat('ocr', body) : await callAgnesChat(pr.system, pr.user, maxTok);
          if (scene === 'exam') {
            const list = parseExamVerifyList(content);
            if (!list.length) throw new UpstreamError(502, 'AI 未能确认有效考试信息，本次次数已退回');
            const textOut = list.length === 1 ? JSON.stringify(list[0]) : JSON.stringify(list);
            sendJson(res, 200, { ok: true, scene, text: textOut, exam: list[0], exams: list, provider: 'agnes', quota: c.body });
            return true;
          }
          const cleaned = content.replace(/```[a-z]*\n?/gi, '').trim().slice(0, 6000);
          if (cleaned.length < 2) throw new UpstreamError(502, 'AI 返回为空，本次次数已退回');
          sendJson(res, 200, { ok: true, scene, text: cleaned, provider: 'agnes', quota: c.body });
          return true;
        }
      } catch (e) {
        const refundedQuota = await refund();
        sendJson(res, 200, {
          ok: false, code: 'upstream_error', refunded: true, quota: refundedQuota,
          message: (e && e.message ? e.message : 'AI 服务暂时不可用') + (kind === 'parse' ? '（本地免费拆解不受影响）' : '（可稍后再试或手动修改）')
        });
        return true;
      }
    }

    return false;
  } catch (e) {
    sendJson(res, 500, { ok: false, code: 'server_error', message: '服务暂时异常，请稍后再试（如已扣次数请重查额度，异常请求均已自动退回）' });
    return true;
  }
}

/* =========================================================================
 * 高德开放平台 Web 服务云端代理（Key 只存在服务端 .env / 环境变量 AMAP_API_KEY，绝不下发给 App）
 * 提供：行政区划树（省/市/区县/街道）、全国城市/区县/镇街/POI 搜索（支持拼音）、逆地理编码、
 *       客户端公网 IP 定位（读取反代 X-Forwarded-For 传给高德）、高德实时天气与 4 天预报。
 * 坐标系说明：高德坐标为 GCJ-02（国测局火星坐标），国内使用天然匹配；Open-Meteo 用经纬度插值，
 *             百米级 GCJ 偏移对城市/区县天气与湿度露点影响可忽略，天气现象与气温以高德官方实况校准。
 * ========================================================================= */

function amapApiKey() {
  const env = loadEnv();
  return cfgVal(env, 'AMAP_API_KEY', '') || cfgVal(env, 'AMAP_WEB_KEY', '');
}

export function shortProvinceName(raw) {
  const s = String(raw || '').trim();
  if (!s) return '';
  return s.replace(/维吾尔自治区$/, '').replace(/壮族自治区$/, '').replace(/回族自治区$/, '').replace(/特别行政区$/, '').replace(/自治区$/, '').replace(/省$/, '').replace(/市$/, '').trim();
}

export function shortCityName(raw) {
  const s = String(raw || '').trim();
  if (!s) return '';
  return s.replace(/市$/, '').trim();
}

function asStr(v) {
  if (typeof v === 'string') return v.trim();
  if (Array.isArray(v)) return v.length ? String(v[0] || '').trim() : '';
  return '';
}

function parseCenterPoint(c) {
  const s = asStr(c);
  if (!s) return null;
  const parts = s.split(',');
  if (parts.length !== 2) return null;
  const lon = Number(parts[0]), lat = Number(parts[1]);
  if (!Number.isFinite(lon) || !Number.isFinite(lat)) return null;
  return { lat: Math.round(lat * 100000) / 100000, lon: Math.round(lon * 100000) / 100000 };
}

/** 解析高德 inputtips 的 district 串（如「江苏省淮安市清江浦区」或「北京市海淀区」）→ 省市区三级。 */
export function parseAmapDistrictPath(s) {
  const raw = String(s || '').trim();
  if (!raw) return { admin1: '', name: '', district: '' };
  const muni = /^(北京市|上海市|天津市|重庆市)(.+)?$/.exec(raw);
  if (muni) {
    const rest = muni[2] || '';
    return { admin1: muni[1].replace(/市$/, ''), name: muni[1].replace(/市$/, ''), district: rest };
  }
  const m = /^(.+?(?:省|壮族自治区|回族自治区|维吾尔自治区|自治区))(.+?(?:市|自治州|地区|盟))?(.+)$/.exec(raw);
  if (m) {
    const cityFull = m[2] || '';
    const cityShort = shortCityName(cityFull.replace(/自治州$|地区$|盟$/, ''));
    return { admin1: shortProvinceName(m[1]), name: cityShort || shortProvinceName(m[1]), district: m[3] || '' };
  }
  return { admin1: '', name: '', district: raw };
}

const PROV_BY_CODE2 = {
  '11': '北京', '12': '天津', '13': '河北', '14': '山西', '15': '内蒙古', '21': '辽宁', '22': '吉林', '23': '黑龙江',
  '31': '上海', '32': '江苏', '33': '浙江', '34': '安徽', '35': '福建', '36': '江西', '37': '山东', '41': '河南',
  '42': '湖北', '43': '湖南', '44': '广东', '45': '广西', '46': '海南', '50': '重庆', '51': '四川', '52': '贵州',
  '53': '云南', '54': '西藏', '61': '陕西', '62': '甘肃', '63': '青海', '64': '宁夏', '65': '新疆', '71': '台湾',
  '81': '中国香港', '82': '中国澳门'
};
const MUNI_CODES = new Set(['11', '12', '31', '50']);

/** 纯函数：把高德 district + inputtips 响应合并成 App CityInfo 兼容结构。 */
export function buildAmapCityResults(districtJson, tipsJson, keywords) {
  const kw = String(keywords || '').trim().toLowerCase();
  const out = [];
  const seen = new Set();
  const tips = tipsJson && Array.isArray(tipsJson.tips) ? tipsJson.tips : [];

  // 先扫描 inputtips 的完整 district 串（如 江苏省南京市玄武区），建立 adcode / 城市 adcode → 省市区名称映射，
  // 解决高德 district 接口直接返回区节点（顶层不是省/市父节点）时父级名称缺失的问题。
  const pathByAdcode = new Map();
  const cityPathByCode4 = new Map();
  for (const t of tips) {
    if (!t || typeof t !== 'object') continue;
    const ad = asStr(t.adcode).slice(0, 6);
    const p = parseAmapDistrictPath(asStr(t.district));
    if (ad.length === 6 && (p.admin1 || p.name || p.district)) {
      pathByAdcode.set(ad, p);
      if (p.name && !cityPathByCode4.has(ad.slice(0, 4))) cityPathByCode4.set(ad.slice(0, 4), p);
    }
  }

  const pushItem = (item) => {
    if (!item.name || Number.isNaN(item.lat) || Number.isNaN(item.lon)) return;
    const key = `${item.adcode || ''}|${item.subName || item.district || item.name}|${item.lat}|${item.lon}`;
    if (seen.has(key)) return;
    seen.add(key);
    out.push(item);
  };

  function walkDistricts(list, chain) {
    if (!Array.isArray(list)) return;
    for (const d of list) {
      if (!d || typeof d !== 'object') continue;
      const level = String(d.level || '');
      const nm = String(d.name || '').trim();
      if (!nm) continue;
      const adcode = String(d.adcode || '').trim();
      const center = parseCenterPoint(d.center);
      let provFull = chain.province || (level === 'province' ? nm : '');
      let cityFull = chain.city || (level === 'city' ? nm : '');
      // 补充缺失的父级信息：优先 inputtips 同 adcode 完整路径，其次同市 adcode 路径，最后 adcode 省代码兜底
      if (level === 'district' || level === 'street') {
        const known = pathByAdcode.get(adcode) || pathByAdcode.get(adcode.slice(0, 4) + '00') || cityPathByCode4.get(adcode.slice(0, 4));
        if (!provFull && known?.admin1) provFull = known.admin1;
        if (!cityFull && known?.name) cityFull = known.name;
        if (!provFull && PROV_BY_CODE2[adcode.slice(0, 2)]) provFull = PROV_BY_CODE2[adcode.slice(0, 2)];
        if (!cityFull && MUNI_CODES.has(adcode.slice(0, 2))) cityFull = PROV_BY_CODE2[adcode.slice(0, 2)];
      }
      if (level === 'province') {
        if (center) pushItem({
          name: shortProvinceName(nm), country: '中国', admin1: shortProvinceName(nm), district: '', subName: '',
          adcode, timezone: 'Asia/Shanghai', lat: center.lat, lon: center.lon, level: 'province', fullName: nm
        });
      } else if (level === 'city') {
        if (center) pushItem({
          name: shortCityName(nm.replace(/自治州$|地区$|盟$/, '')), country: '中国', admin1: shortProvinceName(provFull), district: '', subName: '',
          adcode, timezone: 'Asia/Shanghai', lat: center.lat, lon: center.lon, level: 'city', fullName: nm
        });
      } else if (level === 'district' || level === 'street') {
        if (center) {
          const cityShort = shortCityName(cityFull.replace(/自治州$|地区$|盟$/, '')) || shortProvinceName(provFull);
          pushItem({
            name: cityShort, country: '中国', admin1: shortProvinceName(provFull),
            district: level === 'district' ? nm : (chain.district || ''), subName: level === 'street' ? nm : '',
            adcode: level === 'district' ? adcode : (String(d.adcode || '').slice(0, 6) || adcode),
            township: level === 'street' ? nm : '',
            timezone: 'Asia/Shanghai', lat: center.lat, lon: center.lon, level, fullName: nm
          });
        }
      }
      walkDistricts(d.districts, {
        province: provFull || (level === 'country' ? '' : provFull),
        city: level === 'city' ? nm : cityFull,
        district: level === 'district' ? nm : (chain.district || '')
      });
    }
  }
  if (districtJson && districtJson.status === '1') walkDistricts(districtJson.districts, { province: '', city: '', district: '' });

  for (const t of tips.slice(0, 30)) {
    if (!t || typeof t !== 'object') continue;
    const nm = asStr(t.name);
    const center = parseCenterPoint(t.location);
    if (!nm || !center) continue;
    const adcode = asStr(t.adcode).slice(0, 6);
    const path = parseAmapDistrictPath(asStr(t.district));
    const isDistrictTip = /^(190|19)/.test(String(t.typecode || '')) && nm.length <= 8 && (nm.endsWith('区') || nm.endsWith('县') || nm.endsWith('市') || nm.endsWith('镇') || nm.endsWith('街道'));
    if (isDistrictTip) {
      pushItem({
        name: path.name || shortCityName(nm.replace(/区$|县$|市$/, '')), country: '中国', admin1: path.admin1,
        district: nm.endsWith('区') || nm.endsWith('县') ? nm : path.district, subName: nm.endsWith('区') || nm.endsWith('县') ? '' : nm,
        adcode, township: nm.endsWith('镇') || nm.endsWith('街道') ? nm : '', timezone: 'Asia/Shanghai',
        lat: center.lat, lon: center.lon, level: 'district', fullName: asStr(t.district) || nm
      });
    } else {
      pushItem({
        name: path.name || nm.slice(0, 8), country: '中国', admin1: path.admin1, district: path.district, subName: nm.slice(0, 16),
        adcode, township: '', timezone: 'Asia/Shanghai', lat: center.lat, lon: center.lon, level: 'poi', fullName: `${asStr(t.district)}${nm}`.slice(0, 40)
      });
    }
  }

  // 排序：完全匹配名称/简称优先，行政区优先于普通 POI，再按关键词包含度
  const scoreOf = (c) => {
    let s = 0;
    if (c.fullName.toLowerCase() === kw || c.name.toLowerCase() === kw || (c.subName && c.subName.toLowerCase() === kw) || c.district.toLowerCase() === kw) s += 100;
    else if (c.name.toLowerCase().includes(kw) || c.district.toLowerCase().includes(kw) || c.fullName.toLowerCase().includes(kw)) s += 40;
    if (c.subName.toLowerCase().startsWith(kw) && kw) s += 15;
    if (c.level === 'city' || c.level === 'district') s += 25;
    else if (c.level === 'province') s += 20;
    if (c.subName) s -= 5;
    return s;
  };
  return out.sort((a, b) => scoreOf(b) - scoreOf(a)).slice(0, 20);
}

function simplifyDistrictNode(d) {
  return {
    name: String(d.name || ''), adcode: String(d.adcode || ''), level: String(d.level || ''),
    center: asStr(d.center),
    districts: Array.isArray(d.districts) ? d.districts.slice(0, 200).map(simplifyDistrictNode) : []
  };
}

const weatherCache = new Map();
function wCacheGet(k) {
  const hit = weatherCache.get(k);
  if (!hit || hit.exp < Date.now()) { if (hit) weatherCache.delete(k); return null; }
  return hit.val;
}
function wCacheSet(k, val, ttlMs) {
  if (weatherCache.size > 800) {
    const now = Date.now();
    for (const [key, v] of weatherCache) if (v.exp < now) weatherCache.delete(key);
    while (weatherCache.size > 800) weatherCache.delete(weatherCache.keys().next().value);
  }
  weatherCache.set(k, { val, exp: Date.now() + ttlMs });
}

// 高德个人开发者 Web 服务默认 QPS 限制为 3：所有上游请求走串行队列并强制最小间隔 350ms（约 2.8 QPS），杜绝 10021 QPS 超限。
let amapQueue = Promise.resolve();
let lastAmapAt = 0;

async function amapFetchRaw(apiPath, params, retryLeft = 1) {
  const key = amapApiKey();
  if (!key) throw new UpstreamError(503, '服务端尚未配置高德 API Key（AMAP_API_KEY）');
  const u = new URL('https://restapi.amap.com' + apiPath);
  for (const [k, v] of Object.entries(params)) if (v !== undefined && v !== null && String(v) !== '') u.searchParams.set(k, String(v));
  u.searchParams.set('key', key);
  u.searchParams.set('output', 'json');
  const ac = new AbortController();
  const timer = setTimeout(() => ac.abort(), 4500);
  try {
    const r = await fetch(u.toString(), { signal: ac.signal, headers: { 'Accept': 'application/json' } });
    if (!r.ok) throw new UpstreamError(r.status, '高德服务暂时不可用（HTTP ' + r.status + '）');
    const j = await r.json();
    // 遇到 QPS 限流自动退避 900ms 后重试一次
    if (j && j.status === '0' && String(j.infocode || '') === '10021' && retryLeft > 0) {
      await new Promise(res => setTimeout(res, 900));
      return amapFetchRaw(apiPath, params, retryLeft - 1);
    }
    return j;
  } catch (e) {
    if (e instanceof UpstreamError) throw e;
    throw new UpstreamError(504, '高德接口响应超时或网络波动');
  } finally {
    clearTimeout(timer);
  }
}

function amapFetch(apiPath, params) {
  const run = async () => {
    const wait = Math.max(0, 350 - (Date.now() - lastAmapAt));
    if (wait > 0) await new Promise(res => setTimeout(res, wait));
    lastAmapAt = Date.now();
    return amapFetchRaw(apiPath, params);
  };
  const p = amapQueue.then(run, run);
  amapQueue = p.catch(() => null);
  return p;
}

const wIpHits = new Map();
function wRateAllow(ip) {
  const now = Date.now();
  const arr = (wIpHits.get(ip) || []).filter(t => now - t < 60_000);
  if (arr.length >= 30) return false;
  arr.push(now);
  if (wIpHits.size > 2000) wIpHits.clear();
  wIpHits.set(ip, arr);
  return true;
}

function queryParam(req, name) {
  try { return new URL(req.url, 'http://x').searchParams.get(name) || ''; } catch { return ''; }
}

export async function handleWeatherApi(req, res) {
  try {
    const route = new URL(req.url, 'http://x').pathname;
    if (req.method === 'OPTIONS') { sendJson(res, 200, { ok: true }); return true; }
    if (req.method !== 'GET') { sendJson(res, 405, { ok: false, message: '仅支持 GET' }); return true; }
    const share = queryParam(req, 'sharecode');
    const accessKey = String(req.headers['x-wb-webapp-access-key'] || '').trim();
    if (share !== '2D3TVCPQPK' && !accessKey) {
      sendJson(res, 403, { ok: false, code: 'forbidden', message: '请求校验未通过' }); return true;
    }
    const ip = String(req.headers['x-forwarded-for'] || '').split(',')[0].trim() || req.socket?.remoteAddress || 'unknown';
    if (!wRateAllow(ip)) {
      sendJson(res, 429, { ok: false, code: 'rate_limited', message: '天气查询太频繁，请稍候几秒再试' }); return true;
    }

    if (route === '/api/weather/city-search') {
      const kw = queryParam(req, 'keywords').trim().slice(0, 40);
      const city = queryParam(req, 'city').trim().slice(0, 20);
      if (kw.length < 1) { sendJson(res, 400, { ok: false, message: '请输入城市、区县或乡镇名称' }); return true; }
      const ck = `cs|${kw}|${city}`;
      const cached = wCacheGet(ck);
      if (cached) { sendJson(res, 200, cached); return true; }
      const dj = await amapFetch('/v3/config/district', { keywords: kw, subdistrict: 2, extensions: 'base' }).catch(() => null);
      const tj = await amapFetch('/v3/assistant/inputtips', { keywords: kw, city: city || '', citylimit: 'false' }).catch(() => null);
      let djUse = dj;
      const hasAdminDistrict = dj && dj.status === '1' && Array.isArray(dj.districts) && dj.districts.length > 0;
      // 拼音输入（如 huaian）时 district 接口不识别拼音：取 inputtips 第一条行政区中文市/区名再查一次 district，补出纯城市项排第一
      if (!hasAdminDistrict && tj && Array.isArray(tj.tips) && tj.tips.length) {
        const p = parseAmapDistrictPath(asStr(tj.tips[0].district));
        const cityKw = p.name || p.admin1 || asStr(tj.tips[0].name);
        if (cityKw) {
          const dj2 = await amapFetch('/v3/config/district', { keywords: cityKw, subdistrict: 0, extensions: 'base' }).catch(() => null);
          if (dj2 && dj2.status === '1' && Array.isArray(dj2.districts) && dj2.districts.length) djUse = dj2;
        }
      }
      const isAsciiKw = /^[A-Za-z' ]+$/.test(kw);
      const cities = buildAmapCityResults(djUse, tj, kw);
      if (isAsciiKw) cities.sort((x, y) => ((y.level === 'city' || y.level === 'district') ? 1 : 0) - ((x.level === 'city' || x.level === 'district') ? 1 : 0));
      const payload = { ok: true, cities, source: 'amap' };
      if (cities.length) wCacheSet(ck, payload, 60 * 60_000);
      sendJson(res, 200, payload);
      return true;
    }

    if (route === '/api/weather/district') {
      const kw = (queryParam(req, 'keywords') || '中国').trim().slice(0, 30);
      const sub = Math.min(2, Math.max(0, parseInt(queryParam(req, 'subdistrict') || '1', 10) || 1));
      const ck = `dist|${kw}|${sub}`;
      const cached = wCacheGet(ck);
      if (cached) { sendJson(res, 200, cached); return true; }
      const dj = await amapFetch('/v3/config/district', { keywords: kw, subdistrict: sub, extensions: 'base' });
      const list = dj && dj.status === '1' && Array.isArray(dj.districts) ? dj.districts.map(simplifyDistrictNode) : [];
      const payload = { ok: true, districts: list };
      wCacheSet(ck, payload, 6 * 3600_000);
      sendJson(res, 200, payload);
      return true;
    }

    if (route === '/api/weather/regeo') {
      const loc = queryParam(req, 'location');
      const parts = loc.split(',').map(Number);
      if (parts.length !== 2 || !Number.isFinite(parts[0]) || !Number.isFinite(parts[1])) {
        sendJson(res, 400, { ok: false, message: 'location 参数格式应为 lon,lat' }); return true;
      }
      const lon = parts[0], lat = parts[1];
      const j = await amapFetch('/v3/geocode/regeo', { location: `${lon},${lat}`, extensions: 'base' });
      const ac = j && j.status === '1' && j.regeocode ? (j.regeocode.addressComponent || {}) : null;
      if (!ac) { sendJson(res, 200, { ok: false, message: '逆地理编码未返回结果' }); return true; }
      const prov = asStr(ac.province);
      let cityRaw = asStr(ac.city);
      if (!cityRaw || Array.isArray(ac.city)) cityRaw = prov;
      const dist = asStr(ac.district);
      const twp = asStr(ac.township);
      const city = {
        name: shortCityName(cityRaw.replace(/地区$/, '')) || shortProvinceName(prov), country: '中国', admin1: shortProvinceName(prov),
        district: dist, subName: '', adcode: asStr(ac.adcode), township: twp, timezone: 'Asia/Shanghai',
        lat: Math.round(lat * 100000) / 100000, lon: Math.round(lon * 100000) / 100000
      };
      sendJson(res, 200, { ok: true, city });
      return true;
    }

    if (route === '/api/weather/ip') {
      // 把真实客户端公网 IP（反代 XFF 首段）传给高德；内网/回环地址不传，避免把服务端沙箱内网 IP 当用户地址
      let pubIp = ip;
      if (/^(127\.|10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.|::1$|unknown)/.test(pubIp)) pubIp = '';
      const j = await amapFetch('/v3/ip', { ip: pubIp });
      if (!j || j.status !== '1') { sendJson(res, 200, { ok: false, message: 'IP 定位暂时不可用' }); return true; }
      const prov = asStr(j.province);
      const cityRaw = asStr(j.city) || prov;
      const adcode = asStr(j.adcode);
      let center = null;
      if (adcode) {
        const ck = 'adcode_center|' + adcode;
        center = wCacheGet(ck);
        if (!center) {
          const dj = await amapFetch('/v3/config/district', { keywords: adcode, subdistrict: 0 }).catch(() => null);
          center = dj && Array.isArray(dj.districts) && dj.districts[0] ? parseCenterPoint(dj.districts[0].center) : null;
          if (center) wCacheSet(ck, center, 24 * 3600_000);
        }
      }
      if (!center) {
        const r = String(j.rectangle || '').split(';');
        if (r.length === 2) {
          const p1 = r[0].split(',').map(Number), p2 = r[1].split(',').map(Number);
          if (p1.length === 2 && p2.length === 2 && p1.every(Number.isFinite) && p2.every(Number.isFinite)) center = { lat: (p1[1] + p2[1]) / 2, lon: (p1[0] + p2[0]) / 2 };
        }
      }
      if (!center) { sendJson(res, 200, { ok: false, message: 'IP 定位缺少坐标' }); return true; }
      const city = {
        name: shortCityName(cityRaw), country: '中国', admin1: shortProvinceName(prov), district: '', subName: '',
        adcode, timezone: 'Asia/Shanghai', lat: center.lat, lon: center.lon
      };
      sendJson(res, 200, { ok: true, city });
      return true;
    }

    if (route === '/api/weather/amap') {
      let adcode = queryParam(req, 'adcode').trim();
      const cityName = queryParam(req, 'city').trim();
      if (!/^\d{6}$/.test(adcode) && cityName) {
        const ck = 'adcode_of|' + cityName;
        adcode = wCacheGet(ck) || '';
        if (!adcode) {
          const dj = await amapFetch('/v3/config/district', { keywords: cityName, subdistrict: 0 }).catch(() => null);
          if (dj && Array.isArray(dj.districts) && dj.districts[0]) adcode = String(dj.districts[0].adcode || '');
          if (adcode) wCacheSet(ck, adcode, 24 * 3600_000);
        }
      }
      if (!/^\d{6}$/.test(adcode)) { sendJson(res, 200, { ok: false, message: '缺少有效行政区划编码 adcode' }); return true; }
      const ck = 'weather|' + adcode;
      const cached = wCacheGet(ck);
      if (cached) { sendJson(res, 200, cached); return true; }
      const [baseJ, allJ] = await Promise.all([
        amapFetch('/v3/weather/weatherInfo', { city: adcode, extensions: 'base' }).catch(() => null),
        amapFetch('/v3/weather/weatherInfo', { city: adcode, extensions: 'all' }).catch(() => null)
      ]);
      let live = null, casts = [], reporttime = '';
      if (baseJ && baseJ.status === '1' && Array.isArray(baseJ.lives) && baseJ.lives[0]) {
        const l = baseJ.lives[0];
        reporttime = asStr(l.reporttime);
        live = {
          weather: asStr(l.weather), temperature: Number(asStr(l.temperature) || 0), humidity: Number(asStr(l.humidity) || 0),
          winddirection: asStr(l.winddirection), windpower: asStr(l.windpower), reporttime
        };
      }
      if (allJ && allJ.status === '1' && Array.isArray(allJ.forecasts) && allJ.forecasts[0]) {
        const f = allJ.forecasts[0];
        reporttime = reporttime || asStr(f.reporttime);
        if (Array.isArray(f.casts)) {
          casts = f.casts.slice(0, 4).map(c => ({
            date: asStr(c.date), week: asStr(c.week),
            dayweather: asStr(c.dayweather), nightweather: asStr(c.nightweather),
            daytemp: Number(asStr(c.daytemp) || 0), nighttemp: Number(asStr(c.nighttemp) || 0),
            daywind: asStr(c.daywind), nightwind: asStr(c.nightwind), daypower: asStr(c.daypower), nightpower: asStr(c.nightpower)
          }));
        }
      }
      if (!live && !casts.length) { sendJson(res, 200, { ok: false, message: '高德天气暂无返回' }); return true; }
      const payload = { ok: true, adcode, live, casts, reporttime };
      wCacheSet(ck, payload, 10 * 60_000);
      sendJson(res, 200, payload);
      return true;
    }

    sendJson(res, 404, { ok: false, message: '未知天气接口' });
    return true;
  } catch (e) {
    // 注意：任何错误信息绝不回显包含 key 的上游 URL
    sendJson(res, 200, { ok: false, code: 'upstream_error', message: (e && e.message ? e.message : '天气服务暂时不可用') });
    return true;
  }
}
