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
  { id: 'ocr_10', title: 'OCR AI 复核包 · 10次', priceCents: 390, parseCredits: 0, ocrCredits: 10, hint: '准考证 / 会议截图拍糊时 AI 校对' },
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

/** 纯函数：从模型输出提取准考证复核 JSON，强制 ticketNo 为空（不存准考证号）。 */
export function parseExamVerifyJson(content) {
  const text = String(content || '').replace(/```(?:json)?/gi, '');
  const start = text.indexOf('{'), end = text.lastIndexOf('}');
  if (start < 0 || end <= start) return null;
  let o = null;
  try { o = JSON.parse(text.slice(start, end + 1)); } catch { return null; }
  if (!o || typeof o !== 'object') return null;
  const subject = String(o.subject || '').trim().slice(0, 40);
  let date = String(o.date || '').trim();
  const dm = /(\d{4})\D{1,2}(\d{1,2})\D{1,2}(\d{1,2})/.exec(date);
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
  // 至少要有科目或日期时间，否则视为无效复核结果
  if (!obj.subject && !obj.date && !obj.startTime) return null;
  return obj;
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
  const clean = String(rawText || '').slice(0, 2800);
  if (scene === 'exam') {
    return {
      system: '你是准考证/考试安排 OCR 校对员。下面是手机离线 OCR 识别出的带噪文字（可能有形近字错字如 0/O、1/l、O/口、日期数字粘连、时间 1O:3O 等）。请结合上下文常识修正 OCR 错字，提取一场主要考试的信息。规则：1) 只输出一个 JSON 对象 {"subject":"科目","date":"YYYY-MM-DD","startTime":"HH:mm","endTime":"HH:mm","place":"考场教室","seatNo":"座位号","ticketNo":""}；2) ticketNo 必须永远是空字符串；3) 绝不输出姓名、学号、考生号、身份证号等隐私字段；4) 无法确定的字段留空字符串，绝不编造日期时间或科目。',
      user: `离线 OCR 原文（含噪声）：\n${clean}`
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

    if ((route === '/api/ai/parse' || route === '/api/ai/ocr-verify') && req.method === 'POST') {
      const user = await verifyBearerUser(req);
      if (!user) {
        sendJson(res, 401, { ok: false, code: 'login_required', message: '使用云端 AI 需要先登录朝夕账号（用于按人统计每日/每月免费次数）；不登录仍可免费无限次使用本地拆解和离线 OCR。' });
        return true;
      }
      if (!allowRate(user.uid)) {
        sendJson(res, 429, { ok: false, code: 'rate_limited', message: '点击太频繁啦，请 1 分钟后再试' }); return true;
      }
      let body = {}; try { body = JSON.parse(await readBody(req, 256 * 1024) || '{}'); } catch {}
      const isParse = route === '/api/ai/parse';
      const kind = isParse ? 'parse' : 'ocr';

      let textInput = '';
      let confidence = 1;
      if (isParse) {
        textInput = String(body.text || '').trim();
        if (textInput.length < 2 || textInput.length > 4000) {
          sendJson(res, 400, { ok: false, code: 'bad_input', message: '请输入 2～4000 字之间的文本再让 AI 拆解' }); return true;
        }
      } else {
        textInput = String(body.rawText || '').trim();
        confidence = Number(body.confidence);
        const scene = String(body.scene || 'exam');
        if (textInput.length < 2 || textInput.length > 3200) {
          sendJson(res, 400, { ok: false, code: 'bad_input', message: 'OCR 文本为空或过长，无法复核' }); return true;
        }
        // 服务端强校验：置信度足够高时不准消耗 OCR AI 次数
        if (!Number.isFinite(confidence) || confidence >= OCR_CONFIDENCE_LIMIT) {
          sendJson(res, 200, { ok: false, code: 'confidence_ok', message: `当前识别置信度 ${Math.round((Number.isFinite(confidence) ? confidence : 1) * 100)}% 已足够高，无需消耗 AI 复核次数` });
          return true;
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
          content = (process.env.AI_LOCAL_MOCK === '1') ? localMockChat('ocr', body) : await callAgnesChat(pr.system, pr.user, 900);
          if (scene === 'exam') {
            const obj = parseExamVerifyJson(content);
            if (!obj) throw new UpstreamError(502, 'AI 未能从照片中确认有效考试信息，本次次数已退回');
            sendJson(res, 200, { ok: true, scene, text: JSON.stringify(obj), exam: obj, provider: 'agnes', quota: c.body });
            return true;
          }
          const cleaned = content.replace(/```[a-z]*\n?/gi, '').trim().slice(0, 2000);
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
