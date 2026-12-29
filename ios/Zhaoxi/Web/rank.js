/* 朝夕 Zhaoxi · 账号与排行榜（网页 / PWA） v2.7.3 · WorkBuddy 云服务版
   后端：WorkBuddy Cloud Service（Auth 邮箱+密码 / 邮箱验证码找回；Database 表 rank_scores；托管在 zhaoxi-rank.app.workbuddy.host）
   功能：
     - 注册：邮箱验证码 + 密码（新用户）；登录：邮箱 + 密码；忘记密码：邮箱验证码 + 新密码
     - 自动同步：累计获得工分（只增不减）、使用软件时长（页面在前台的秒数）、专注分钟 → rank_scores（每人一行，RLS 只许改自己）
     - 两个排行榜：工分榜、使用时长榜（所有人可看；登录后显示我的名次）
   账号会话由官方 SDK 管理；本文件只保存「使用时长」和「昵称」两个本地偏好，不改动主数据 S 的结构。 */
(function () {
  'use strict';

  // 来自 workbuddy_cloud_service activate 返回的 publicConfig（不是猜的地址）
  const PUBLIC_CONFIG = {
    endpoint: 'https://zhaoxi-rank.app.workbuddy.host',
    oauthRelayBaseUrl: 'https://www.workbuddy.cn/v2/as/genie-baas/oauth',
    publishableKey: 'wbpk_g9yriTgGrA7Jtb3x2ceIq6_ohio1IeMhkQ46C8obOrVqrSxm8BTEoGX',
  };
  const CLOUD_HOST = 'zhaoxi-rank.app.workbuddy.host';
  const TABLE = 'rank_scores';
  const LS_USAGE = 'zhaoxi_rank_usage_v1';
  const LS_NAME = 'zhaoxi_rank_name_v1';
  const TICK_MS = 5000;
  const SYNC_MS = 60000;

  let App = null;
  let cloud = null;
  let session = null;     // SDK 会话 { user:{id,name,...}, ... }
  let meUser = null;      // /user/me 结果（含 email）
  let myRow = null;       // 云端的自己那一行 {name, points, usage_sec, focus_min}
  let myName = '';        // 自己设置的昵称
  let usage = { sec: 0 };
  let lastTickAt = Date.now();
  let lastSyncedUser = '';
  let tickTimer = null, syncTimer = null, debounceTimer = null, cdTimer = null;
  let syncBusy = false;

  const ui = {
    view: '',            // 'account' | 'rank'
    tab: 'login',        // 'login' | 'register' | 'forgot' | 'me'
    board: 'points',     // 'points' | 'usage'
    error: '', hint: '',
    rows: null, me: null, total: 0, loadingBoard: false,
    busy: false, draftEmail: '', draftCode: '', draftName: '', draftPass: '',
    cooldownUntil: 0, cooldownKey: '',
    pending: null,       // 注册验证码 { email, verificationId, isExistingUser }
    reset: null,         // 找回密码 { email, updateUser }
  };

  /* ---------------- 小工具 ---------------- */
  function T(zh, en) {
    try { return App && App.S && App.S.lang === 'en' ? en : zh; } catch (e) { return zh; }
  }
  function isEn() { try { return !!(App && App.S && App.S.lang === 'en'); } catch (e) { return false; } }
  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  }
  function $(sel) { return document.querySelector(sel); }
  function readVal(id) { const el = document.getElementById(id); return el ? String(el.value || '') : ''; }
  function toast(msg) {
    const el = document.querySelector('#toast');
    if (!el) { return; }
    el.textContent = msg; el.classList.add('show');
    clearTimeout(el._tm); el._tm = setTimeout(() => el.classList.remove('show'), 2600);
  }
  function lsGet(key, def) {
    try { const v = JSON.parse(localStorage.getItem(key)); return (v && typeof v === 'object') ? Object.assign({}, def, v) : def; } catch (e) { return def; }
  }
  function lsSet(key, v) { try { localStorage.setItem(key, JSON.stringify(v)); } catch (e) {} }

  const ZH_ERR = {
    unauthenticated: '登录已过期，请重新登录',
    'invalid_grant': '邮箱或密码不对',
    'invalid-request': '填写的内容不完整或不正确',
    'rate_limited': '操作太频繁了，过一会儿再试',
    'network': '连不上云服务，检查一下网络再试',
    'backend-unavailable': '云服务暂时不可用，稍后再试',
  };
  const EN_ERR = {
    unauthenticated: 'Session expired — please log in again',
    'invalid_grant': 'Wrong email or password',
    'invalid-request': 'Some fields are missing or invalid',
    'rate_limited': 'Too many attempts — try again in a moment',
    'network': 'Cannot reach the cloud service — check your network',
    'backend-unavailable': 'The cloud service is temporarily unavailable',
  };
  function errText(e) {
    const kind = e && e.kind, code = e && e.code, msg = e && e.message ? String(e.message) : '';
    if (kind && (ZH_ERR[kind] || EN_ERR[kind])) { return isEn() ? (EN_ERR[kind] || msg) : (ZH_ERR[kind] || msg); }
    if (/per minute|rate limit|too many requests|frequency/i.test(msg)) { return T('发送太频繁了：这个邮箱 1 分钟只能收 1 封验证码，请稍后再试', 'Sent too often — each email can receive one code per minute; try again shortly'); }
    if (code === '42501') { return T('没有权限（可能登录已过期，请退出后重新登录）', 'Permission denied — try logging out and back in'); }
    if (code === '42P01') { return T('云端数据表还没准备好（rank_scores 不存在）', 'Cloud table is not ready (rank_scores missing)'); }
    if (code === '23505') { return T('这条记录已经存在', 'That record already exists'); }
    if (msg) { return msg; }
    return T('云服务开小差了，请稍后再试', 'The cloud service hiccuped — please try again');
  }
  function errKind(e) { return e && e.kind ? e.kind : ''; }
  function authLost(e) { return errKind(e) === 'unauthenticated' || errKind(e) === 'invalid_grant'; }

  function fmtUsage(sec) {
    sec = Math.max(0, Math.round(Number(sec) || 0));
    const h = Math.floor(sec / 3600), m = Math.floor((sec % 3600) / 60);
    if (isEn()) {
      if (h > 0) { return h + ' h ' + m + ' min'; }
      if (m > 0) { return m + ' min'; }
      return sec + ' s';
    }
    if (h > 0) { return h + ' 小时 ' + m + ' 分'; }
    if (m > 0) { return m + ' 分钟'; }
    return sec + ' 秒';
  }
  function fmtPoints(v) {
    const n = Math.max(0, Math.round(Number(v) || 0));
    return isEn() ? n.toLocaleString('en-US') + ' coins' : n + ' 工分';
  }
  function userEmail() {
    return (meUser && meUser.email) || (session && session.user && (session.user.email || (session.user.raw && session.user.raw.email))) || '';
  }
  function displayName() {
    if (myName) { return myName; }
    if (myRow && myRow.name) { return myRow.name; }
    if (meUser && meUser.name) { return String(meUser.name).slice(0, 16); }
    if (session && session.user && session.user.name) { return String(session.user.name).slice(0, 16); }
    const em = userEmail();
    return em ? em.split('@')[0].slice(0, 16) : T('同学', 'Student');
  }
  function localStats() {
    let earned = 0, focusMin = 0;
    try { earned = Math.max(0, Math.round(Number(App.S.focus.earned) || 0)); focusMin = Math.max(0, Math.round(Number(App.S.focus.minutes) || 0)); } catch (e) {}
    return { points: earned, usageSec: Math.max(0, Math.round(Number(usage.sec) || 0)), focusMin: focusMin };
  }

  /* ---------------- 使用时长 ---------------- */
  function tick() {
    const now = Date.now();
    const dt = Math.floor((now - lastTickAt) / 1000);
    if (document.visibilityState === 'visible' && dt > 0 && dt <= 15) {
      usage.sec = (usage.sec || 0) + dt;
      lsSet(LS_USAGE, usage);
    }
    lastTickAt = now;
  }

  /* ---------------- 云服务 ---------------- */
  function onCloudOrigin() { try { return location.hostname === CLOUD_HOST || window.__ZX_NATIVE_IOS__ === true; } catch (e) { return false; } }
  function ensureCloud() {
    if (cloud) { return cloud; }
    if (!window.WorkBuddyCloud || typeof window.WorkBuddyCloud.createWorkBuddyCloud !== 'function') { return null; }
    try {
      cloud = window.WorkBuddyCloud.createWorkBuddyCloud({
        endpoint: PUBLIC_CONFIG.endpoint,
        oauthRelayBaseUrl: PUBLIC_CONFIG.oauthRelayBaseUrl,
        publishableKey: PUBLIC_CONFIG.publishableKey,
      });
    } catch (e) { cloud = null; }
    return cloud;
  }

  function applySession(sess) {
    const next = (sess && sess.user) ? sess : null;
    const prevId = session && session.user ? session.user.id : '';
    session = next;
    if (!session) {
      myRow = null; meUser = null; lastSyncedUser = '';
      updateCard();
      return;
    }
    const id = session.user.id || '';
    if (id && id !== prevId) { myRow = null; meUser = null; }
    loadMeUser();
    if (id && id !== lastSyncedUser) {
      lastSyncedUser = id;
      setTimeout(() => syncNow(true), 600);
    }
    updateCard();
  }
  function loadMeUser() {
    if (!cloud || !session) { return; }
    Promise.resolve(cloud.auth.getUser()).then(r => {
      if (r && r.data && r.data.id) {
        meUser = r.data;
        if (ui.view === 'account' && ui.tab === 'me') { renderModalIfOpen(); }
        updateCard();
      }
    }).catch(() => {});
  }

  /* ---------------- 同步到 rank_scores ---------------- */
  function scheduleSync(ms) {
    if (!session) { return; }
    clearTimeout(debounceTimer);
    debounceTimer = setTimeout(() => { syncNow(true); }, ms == null ? 3000 : ms);
  }
  async function syncNow(quiet) {
    if (!cloud || !session || syncBusy) { return false; }
    const uid = session.user.id;
    if (!uid) { return false; }
    syncBusy = true;
    tick();
    try {
      const local = localStats();
      let row = null;
      const got = await cloud.database.from(TABLE).select('name, points, usage_sec, focus_min').eq('owner_id', uid).maybeSingle();
      if (got.error) { throw got.error; }
      row = got.data || null;

      const merged = {
        name: myName || (row && row.name) || displayName(),
        points: Math.max(local.points, Number(row && row.points) || 0),
        usage_sec: Math.max(local.usageSec, Number(row && row.usage_sec) || 0),
        focus_min: Math.max(local.focusMin, Number(row && row.focus_min) || 0),
        updated_at: new Date().toISOString(),
      };
      if (!row) {
        const ins = await cloud.database.from(TABLE).insert(merged).select();
        if (ins.error) {
          if (ins.error.code === '23505') {
            // 另一处已经建过这一行：改为更新
            const upd = await cloud.database.from(TABLE).update(merged).eq('owner_id', uid).select();
            if (upd.error) { throw upd.error; }
            if (!upd.data || !upd.data.length) { throw new Error(T('同步未生效：记录不属于当前账号', 'Sync was not applied: row is not yours')); }
          } else { throw ins.error; }
        }
      } else {
        const upd = await cloud.database.from(TABLE).update(merged).eq('owner_id', uid).select();
        if (upd.error) { throw upd.error; }
        if (!upd.data || !upd.data.length) { throw new Error(T('同步未生效：记录不属于当前账号', 'Sync was not applied: row is not yours')); }
      }
      const prevPts = myRow ? myRow.points : -1;
      myRow = merged;
      if (prevPts !== merged.points) { updateCard(); }
      if (ui.view === 'account' && ui.tab === 'me' && (document.activeElement || {}).tagName !== 'INPUT') { renderModalIfOpen(); }
      return true;
    } catch (e) {
      if (authLost(e)) {
        applySession(null);
        toast(T('登录已过期，请重新登录', 'Session expired — please log in again'));
      } else if (!quiet) {
        toast(errText(e));
      }
      return false;
    } finally { syncBusy = false; }
  }

  /* ---------------- 我的页卡片 ---------------- */
  function updateCard() {
    try { if (App && App.S && App.UI && App.UI.tab === 'me' && App.UI.mePage === 'main' && App.render) { App.render(); } } catch (e) {}
  }
  function cardHtml() {
    if (!onCloudOrigin()) {
      return `<section class="card rk-card">
        <div class="rk-card-top"><div class="rk-ico" aria-hidden="true">🏆</div>
          <div class="rk-card-txt"><b>${T('排行与账号', 'Rank & account')}</b>
            <div class="info-line">${T('账号与排行榜由云服务提供，只在本应用的云服务地址可用：', 'Accounts and leaderboards are served from the cloud release address only: ')}<a class="rk-link" href="https://zhaoxi-rank.app.workbuddy.host/" target="_blank" rel="noopener">zhaoxi-rank.app.workbuddy.host</a></div>
          </div>
        </div>
      </section>`;
    }
    const on = !!session;
    return `<section class="card rk-card">
      <div class="rk-card-top">
        <div class="rk-ico" aria-hidden="true">🏆</div>
        <div class="rk-card-txt">
          <b>${on ? esc(displayName()) : T('排行与账号', 'Rank & account')}</b>
          <div class="info-line">${on
            ? esc(userEmail()) + ' · ' + T('已接入云服务', 'Connected to the cloud')
            : T('用邮箱 + 密码注册 / 登录后，工分和使用时长自动上两个榜', 'Sign up with email + password — coins and usage time join two leaderboards')}</div>
        </div>
        ${on ? `<span class="chip rk-chip">${fmtPoints(myRow ? myRow.points : 0)}</span>` : ''}
      </div>
      <div class="rk-actions">
        <button class="btn sm" type="button" data-act="rank" data-arg="openRank">🏆 ${T('看榜单', 'Leaderboards')}</button>
        ${on
          ? `<button class="btn sm soft" type="button" data-act="rank" data-arg="openAccount">${T('我的账号', 'My account')}</button><button class="btn sm soft" type="button" data-act="rank" data-arg="syncNow">${T('立即同步', 'Sync now')}</button>`
          : `<button class="btn sm soft" type="button" data-act="rank" data-arg="openAccount">${T('登录 / 注册', 'Log in / Sign up')}</button>`}
      </div>
    </section>`;
  }

  /* ---------------- 弹层 ---------------- */
  function isRankModalOpen() { const root = document.querySelector('#modalRoot'); return !!(root && root.querySelector('.rk-modal')); }
  function renderModalIfOpen() { if (isRankModalOpen()) { renderOverlay(); } }
  function closeOverlay() {
    clearInterval(cdTimer);
    ui.view = ''; ui.error = ''; ui.hint = '';
    try {
      if (App && App.closeModal) { App.closeModal(); }
      else { const r = document.querySelector('#modalRoot'); if (r) { r.innerHTML = ''; } document.body.style.overflow = ''; }
    } catch (e) {}
    updateCard();
  }
  function openOverlay() {
    const root = document.querySelector('#modalRoot');
    if (!root) { return; }
    if (!onCloudOrigin()) {
      root.innerHTML = `<div class="modal-mask" data-act="maskClose"><div class="modal rk-modal"><div class="rk-head"><h3>${T('朝夕账号', 'Zhaoxi account')}</h3><button class="rk-x" type="button" data-act="rank" data-arg="close" aria-label="close">✕</button></div><div class="rk-err" role="alert">${T('这个地址不是云服务绑定的发布地址，登录会失败。请用 ', 'This address is not the cloud release origin, so login will fail. Open ')}<a class="rk-link" href="https://zhaoxi-rank.app.workbuddy.host/" target="_blank" rel="noopener">zhaoxi-rank.app.workbuddy.host</a>${T(' 打开。', ' instead.')}</div></div></div>`;
      document.body.style.overflow = 'hidden';
      return;
    }
    if (!ensureCloud()) {
      root.innerHTML = `<div class="modal-mask" data-act="maskClose"><div class="modal rk-modal"><div class="rk-head"><h3>${T('朝夕账号', 'Zhaoxi account')}</h3><button class="rk-x" type="button" data-act="rank" data-arg="close" aria-label="close">✕</button></div><div class="rk-err" role="alert">${T('云服务脚本没加载成功（assets/cloud-sdk.global.js），请检查网络后刷新页面再试。', 'The cloud SDK script did not load (assets/cloud-sdk.global.js). Check your network and reload.')}</div></div></div>`;
      document.body.style.overflow = 'hidden';
      return;
    }
    root.innerHTML = `<div class="modal-mask" data-act="maskClose"><div class="modal rk-modal">${bodyHtml()}</div></div>`;
    document.body.style.overflow = 'hidden';
    const m = document.querySelector('#mascotRoot'); if (m) { m.innerHTML = ''; }
    hookCooldown();
  }
  function renderOverlay() { if (ui.view) { openOverlay(); } }

  function captureDraft() {
    if (document.getElementById('rkEmail')) { ui.draftEmail = readVal('rkEmail'); }
    if (document.getElementById('rkCode')) { ui.draftCode = readVal('rkCode'); }
    if (document.getElementById('rkName')) { ui.draftName = readVal('rkName'); }
    if (document.getElementById('rkPass')) { ui.draftPass = readVal('rkPass'); }
  }
  function clearDraft() { ui.draftEmail = ''; ui.draftCode = ''; ui.draftName = ''; ui.draftPass = ''; ui.error = ''; ui.hint = ''; }

  function errHtml() { return ui.error ? `<div class="rk-err" role="alert">${esc(ui.error)}</div>` : ''; }
  function hintHtml() { return ui.hint ? `<div class="rk-hint" role="status">${ui.hint}</div>` : ''; }

  function cooldownLeft() {
    const purpose = (ui.tab === 'forgot') ? 'reset' : 'register';
    const key = purpose + '|' + String(ui.draftEmail || '').trim().toLowerCase();
    if (ui.cooldownKey !== key) { return 0; }
    return Math.max(0, Math.ceil((ui.cooldownUntil - Date.now()) / 1000));
  }
  function sendBtnLabel() {
    const left = cooldownLeft();
    return left > 0 ? T(`${left} 秒后可重发`, `Resend in ${left}s`) : T('发送验证码', 'Send code');
  }
  function hookCooldown() {
    clearInterval(cdTimer);
    const btn = document.getElementById('rkSendBtn');
    if (!btn) { return; }
    const left0 = cooldownLeft();
    if (left0 > 0) { btn.disabled = true; btn.textContent = sendBtnLabel(); }
    cdTimer = setInterval(() => {
      const b = document.getElementById('rkSendBtn');
      if (!b) { clearInterval(cdTimer); return; }
      const left = cooldownLeft();
      if (left > 0) { b.disabled = true; b.textContent = T(`${left} 秒后可重发`, `Resend in ${left}s`); }
      else { b.disabled = false; b.textContent = T('发送验证码', 'Send code'); clearInterval(cdTimer); }
    }, 1000);
  }

  function tabsHtml(list) {
    return `<div class="rk-tabs">${list.map(t => `<button class="rk-tab ${ui.tab === t[0] ? 'on' : ''}" type="button" data-act="rank" data-arg="${t[1]}">${t[2]}</button>`).join('')}</div>`;
  }
  function defaultLocalName() {
    try { return String(App.S.name || '').trim().slice(0, 16); } catch (e) { return ''; }
  }

  function accountBodyHtml() {
    if (session) { return meHtml(); }
    const tab = (ui.tab === 'register' || ui.tab === 'forgot') ? ui.tab : 'login';
    const tabs = tabsHtml([['login', 'tab:login', T('登录', 'Log in')], ['register', 'tab:register', T('注册', 'Sign up')], ['forgot', 'tab:forgot', T('忘记密码', 'Forgot password')]]);
    const emailVal = esc(ui.draftEmail || '');
    let form = '';
    if (tab === 'login') {
      form = `
        <label class="rk-label" for="rkEmail">${T('邮箱', 'Email')}</label>
        <input class="field rk-input" id="rkEmail" type="email" inputmode="email" autocomplete="email" placeholder="you@example.com" value="${emailVal}">
        <label class="rk-label" for="rkPass">${T('密码', 'Password')}</label>
        <input class="field rk-input" id="rkPass" type="password" autocomplete="current-password" placeholder="${T('注册时设的密码', 'Password you signed up with')}" value="${esc(ui.draftPass || '')}">
        <button class="btn block rk-submit" type="button" data-act="rank" data-arg="login" ${ui.busy ? 'disabled' : ''}>${ui.busy ? T('登录中…', 'Logging in…') : T('登录', 'Log in')}</button>
        <div class="rk-alt">${T('还没有账号？', 'No account yet?')}<button type="button" class="rk-link" data-act="rank" data-arg="tab:register">${T('用邮箱注册', 'Sign up with email')}</button></div>`;
    } else if (tab === 'register') {
      form = `
        <label class="rk-label" for="rkEmail">${T('邮箱', 'Email')}</label>
        <input class="field rk-input" id="rkEmail" type="email" inputmode="email" autocomplete="email" placeholder="you@example.com" value="${emailVal}">
        <label class="rk-label" for="rkCode">${T('邮箱验证码', 'Email code')}</label>
        <div class="rk-code-row">
          <input class="field rk-input" id="rkCode" inputmode="numeric" maxlength="6" autocomplete="one-time-code" placeholder="${T('6 位数字', '6 digits')}" value="${esc(ui.draftCode || '')}">
          <button class="btn sm soft rk-send" type="button" id="rkSendBtn" data-act="rank" data-arg="sendCode">${T('发送验证码', 'Send code')}</button>
        </div>
        <label class="rk-label" for="rkPass">${T('设置密码', 'Set a password')}</label>
        <input class="field rk-input" id="rkPass" type="password" autocomplete="new-password" placeholder="${T('8–72 位，含字母和数字', '8–72 chars, letters + digits')}" value="${esc(ui.draftPass || '')}">
        <label class="rk-label" for="rkName">${T('昵称（榜单上显示，可留空）', 'Nickname (shown on the board, optional)')}</label>
        <input class="field rk-input" id="rkName" maxlength="16" placeholder="${T('最多 16 个字', 'Up to 16 characters')}" value="${esc(ui.draftName || defaultLocalName())}">
        <button class="btn block rk-submit" type="button" data-act="rank" data-arg="register" ${ui.busy ? 'disabled' : ''}>${ui.busy ? T('注册中…', 'Signing up…') : T('注册并登录', 'Sign up & log in')}</button>`;
    } else {
      form = `
        <label class="rk-label" for="rkEmail">${T('注册时用的邮箱', 'Email you signed up with')}</label>
        <input class="field rk-input" id="rkEmail" type="email" inputmode="email" autocomplete="email" placeholder="you@example.com" value="${emailVal}">
        <label class="rk-label" for="rkCode">${T('邮箱验证码', 'Email code')}</label>
        <div class="rk-code-row">
          <input class="field rk-input" id="rkCode" inputmode="numeric" maxlength="6" autocomplete="one-time-code" placeholder="${T('6 位数字', '6 digits')}" value="${esc(ui.draftCode || '')}">
          <button class="btn sm soft rk-send" type="button" id="rkSendBtn" data-act="rank" data-arg="sendReset">${T('发送验证码', 'Send code')}</button>
        </div>
        <label class="rk-label" for="rkPass">${T('新密码', 'New password')}</label>
        <input class="field rk-input" id="rkPass" type="password" autocomplete="new-password" placeholder="${T('8–72 位，含字母和数字', '8–72 chars, letters + digits')}" value="${esc(ui.draftPass || '')}">
        <button class="btn block rk-submit" type="button" data-act="rank" data-arg="reset" ${ui.busy ? 'disabled' : ''}>${ui.busy ? T('提交中…', 'Submitting…') : T('重置密码并登录', 'Reset password & log in')}</button>`;
    }
    return `
      <div class="rk-head"><h3>${T('朝夕账号', 'Zhaoxi account')}</h3><button class="rk-x" type="button" data-act="rank" data-arg="close" aria-label="close">✕</button></div>
      <div class="msub">${T('邮箱 + 密码登录；注册和找回密码会往邮箱发验证码。排行榜只显示昵称，不显示邮箱。', 'Log in with email + password; sign-up and password reset send a code to your email. Leaderboards show nicknames only, never emails.')}</div>
      ${tabs}
      ${errHtml()}${hintHtml()}
      <div class="rk-form">${form}</div>`;
  }

  function meHtml() {
    const email = userEmail();
    const r = myRow || {};
    return `
      <div class="rk-head"><h3>${T('我的账号', 'My account')}</h3><button class="rk-x" type="button" data-act="rank" data-arg="close" aria-label="close">✕</button></div>
      <div class="rk-acct">
        <div class="rk-avatar">${esc(String(displayName() || 'Z').slice(0, 1).toUpperCase())}</div>
        <div class="rk-acct-txt"><b>${esc(displayName())}</b><small>${esc(email)}</small></div>
      </div>
      ${errHtml()}${hintHtml()}
      <div class="rk-stats">
        <div><b>${esc(String(r.points || 0))}</b><small>${T('累计工分', 'Total coins')}</small></div>
        <div><b>${esc(fmtUsage(r.usage_sec || 0))}</b><small>${T('使用时长', 'Usage time')}</small></div>
        <div><b>${esc(String(r.focus_min || 0))}</b><small>${T('专注分钟', 'Focus min')}</small></div>
      </div>
      <label class="rk-label" for="rkName">${T('昵称（榜单显示）', 'Nickname (on the board)')}</label>
      <div class="rk-code-row">
        <input class="field rk-input" id="rkName" maxlength="16" value="${esc(displayName())}">
        <button class="btn sm soft rk-send" type="button" data-act="rank" data-arg="saveName">${T('保存', 'Save')}</button>
      </div>
      <div class="rk-foot-row">
        <button class="btn sm" type="button" data-act="rank" data-arg="openRank">🏆 ${T('看榜单', 'Leaderboards')}</button>
        <button class="btn sm soft" type="button" data-act="rank" data-arg="syncNow">${T('立即同步', 'Sync now')}</button>
        <button class="btn sm soft rk-danger" type="button" data-act="rank" data-arg="logout">${T('退出登录', 'Log out')}</button>
      </div>
      <div class="info-line rk-note">${T('工分按「累计获得」计算，花掉的工分不影响排名；使用时长按页面在前台的时间累计，约 1 分钟同步一次；云端只保留最大成绩，不会越同步越少。', 'Coins are ranked by total earned — spending never lowers your rank. Usage time counts while the page is in the foreground and syncs about once a minute; the cloud keeps the higher value only.')}</div>`;
  }

  function rankBodyHtml() {
    const b = ui.board;
    let list;
    if (ui.loadingBoard && !ui.rows) {
      list = `<div class="rk-empty">${T('正在加载榜单…', 'Loading the leaderboard…')}</div>`;
    } else if (!ui.rows || !ui.rows.length) {
      list = `<div class="rk-empty">${T('还没有人上榜，来当第一名吧。', 'Nobody is on the board yet — be the first.')}</div>`;
    } else {
      list = ui.rows.map(r => {
        const medal = r.rank === 1 ? '🥇' : r.rank === 2 ? '🥈' : r.rank === 3 ? '🥉' : String(r.rank);
        const val = b === 'points' ? fmtPoints(r.value) : fmtUsage(r.value);
        return `<div class="rk-row ${r.isMe ? 'me' : ''}"><span class="rk-medal">${medal}</span><span class="rk-nm">${esc(r.name)}${r.isMe ? ` <em>${T('我', 'me')}</em>` : ''}</span><span class="rk-val num">${esc(val)}</span></div>`;
      }).join('');
    }
    const meLine = (session && ui.me)
      ? (ui.me.rank
        ? `<b>${T('我的名次：', 'My rank: ')}${T('第 ' + ui.me.rank + ' 名', '#' + ui.me.rank)}</b> · ${b === 'points' ? fmtPoints(ui.me.value) : fmtUsage(ui.me.value)}`
        : T('你还没有上榜 —— 完成专注赚工分，或继续使用朝夕来计时。', 'You are not on the board yet — focus to earn coins or keep using Zhaoxi to log time.'))
      : T('登录后自动同步我的成绩，并显示我的名次。', 'Log in to sync your score and see your own rank.');
    return `
      <div class="rk-head"><h3>${T('排行榜', 'Leaderboards')}</h3><button class="rk-x" type="button" data-act="rank" data-arg="close" aria-label="close">✕</button></div>
      <div class="msub">${T('工分榜按累计获得的工分排名；使用时长榜按打开朝夕且页面在前台的累计时间排名。', 'Coins board ranks total earned coins; usage board ranks cumulative foreground time in Zhaoxi.')}</div>
      <div class="rk-tabs rk-board-tabs">
        <button class="rk-tab ${b === 'points' ? 'on' : ''}" type="button" data-act="rank" data-arg="board:points">🏆 ${T('工分榜', 'Coins')}</button>
        <button class="rk-tab ${b === 'usage' ? 'on' : ''}" type="button" data-act="rank" data-arg="board:usage">⏱ ${T('使用时长榜', 'Usage time')}</button>
        <button class="rk-refresh" type="button" data-act="rank" data-arg="refreshRank" aria-label="refresh" title="${T('刷新', 'Refresh')}">⟳</button>
      </div>
      <div class="rk-meta">${T('共 ' + (ui.total || 0) + ' 人上榜' + (ui.rows && ui.rows.length < ui.total ? ' · 展示前 ' + ui.rows.length + ' 名' : ''), (ui.total || 0) + ' on the board' + (ui.rows && ui.rows.length < ui.total ? ' · top ' + ui.rows.length + ' shown' : ''))}</div>
      ${errHtml()}
      <div class="rk-board" ${ui.loadingBoard ? 'aria-busy="true"' : ''}>${list}</div>
      <div class="rk-me-line">${meLine}</div>
      ${session ? '' : `<button class="btn block rk-submit" type="button" data-act="rank" data-arg="openAccount">${T('登录 / 注册后参与排行', 'Log in or sign up to join')}</button>`}
      ${session ? '' : `<div class="info-line rk-note">${T('注册只要一个邮箱和验证码，忘记密码可用邮箱找回。', 'Sign-up needs only an email and a code; password resets go through email too.')}</div>`}`;
  }

  function bodyHtml() { return ui.view === 'rank' ? rankBodyHtml() : accountBodyHtml(); }

  /* ---------------- 榜单 ---------------- */
  async function loadBoard() {
    if (!ensureCloud()) { ui.error = T('云服务脚本没加载成功', 'The cloud SDK did not load'); renderModalIfOpen(); return; }
    ui.loadingBoard = true; ui.error = ''; ui.rows = null; ui.me = null; ui.total = 0;
    renderModalIfOpen();
    const b = ui.board;
    const col = b === 'points' ? 'points' : 'usage_sec';
    try {
      // 匿名访客只允许读展示列（数据库对 anon 只授了这几列的 SELECT，不含 owner_id）
      const cols = session ? 'owner_id, name, points, usage_sec' : 'name, points, usage_sec';
      const res = await cloud.database.from(TABLE)
        .select(cols, { count: 'exact' })
        .gt(col, 0)
        .order(col, { ascending: false })
        .order('updated_at', { ascending: true })
        .limit(50);
      if (res.error) { throw res.error; }
      const rows = (res.data || []).map((r, i) => ({
        rank: i + 1,
        name: r.name || T('同学', 'Student'),
        value: b === 'points' ? r.points : (Number(r.usage_sec) || 0),
        isMe: !!(session && r.owner_id === session.user.id),
      }));
      ui.rows = rows;
      ui.total = typeof res.count === 'number' ? res.count : rows.length;
      if (session) {
        const myVal = b === 'points' ? (myRow ? myRow.points : 0) : (myRow ? myRow.usage_sec : 0);
        if (myVal > 0) {
          const c = await cloud.database.from(TABLE).select('owner_id', { count: 'exact', head: true }).gt(col, myVal);
          if (!c.error) { ui.me = { rank: (Number(c.count) || 0) + 1, value: myVal }; }
          else { ui.me = { rank: 0, value: myVal }; }
        } else { ui.me = { rank: 0, value: 0 }; }
      } else { ui.me = null; }
    } catch (e) {
      ui.error = errText(e);
      if (!ui.rows) { ui.rows = []; ui.total = 0; ui.me = null; }
    } finally {
      ui.loadingBoard = false;
      if (ui.view === 'rank') { renderModalIfOpen(); }
    }
  }

  /* ---------------- 打开 / 切换 ---------------- */
  function doOpenAccount() {
    ui.error = ''; ui.hint = '';
    ui.view = 'account';
    if (session) { ui.tab = 'me'; loadMeUser(); }
    renderOverlay();
    if (session) { syncNow(true); }
  }
  function doOpenRank() {
    ui.error = ''; ui.hint = '';
    ui.view = 'rank';
    renderOverlay();
    loadBoard();
  }
  function doTab(tab) {
    captureDraft(); ui.error = ''; ui.hint = '';
    ui.tab = tab;
    renderOverlay();
  }

  function localCheckEmail(email) { return /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(email) ? '' : T('请填写正确的邮箱地址', 'Enter a valid email address'); }
  function localCheckPass(pw) {
    if (pw.length < 8 || pw.length > 72) { return T('密码需要 8–72 位', 'Password needs 8–72 characters'); }
    if (!/[A-Za-z]/.test(pw) || !/\d/.test(pw)) { return T('密码要同时包含字母和数字', 'Use both letters and digits'); }
    return '';
  }
  function startCooldown(purpose, email) {
    ui.cooldownKey = purpose + '|' + String(email).trim().toLowerCase();
    ui.cooldownUntil = Date.now() + 60000;
  }

  async function doSendCode() {
    const email = readVal('rkEmail').trim();
    ui.draftEmail = email;
    const bad = localCheckEmail(email);
    if (bad) { ui.error = bad; renderOverlay(); return; }
    if (ui.busy) { return; }
    if (!ensureCloud()) { ui.error = T('云服务脚本没加载成功', 'The cloud SDK did not load'); renderOverlay(); return; }
    ui.busy = true; ui.error = ''; ui.hint = T('正在发送验证码…', 'Sending the code…');
    renderOverlay();
    try {
      const sent = await cloud.auth.sendOtp({ email: email });
      if (sent.error) { throw sent.error; }
      const d = sent.data || {};
      ui.pending = { email: email, verificationId: d.verificationId, isExistingUser: !!d.isExistingUser };
      startCooldown('register', email);
      ui.hint = T(`验证码已发到 ${email}，5 分钟内有效；没收到就看下垃圾邮件箱。`, `Code sent to ${email}, valid for 5 minutes — check spam if you do not see it.`);
    } catch (e) {
      ui.pending = null; ui.error = errText(e); ui.hint = '';
    } finally { ui.busy = false; renderOverlay(); }
  }

  async function doSendReset() {
    const email = readVal('rkEmail').trim();
    ui.draftEmail = email;
    const bad = localCheckEmail(email);
    if (bad) { ui.error = bad; renderOverlay(); return; }
    if (ui.busy) { return; }
    if (!ensureCloud()) { ui.error = T('云服务脚本没加载成功', 'The cloud SDK did not load'); renderOverlay(); return; }
    ui.busy = true; ui.error = ''; ui.hint = T('正在发送…', 'Sending…');
    renderOverlay();
    try {
      const started = await cloud.auth.resetPasswordForEmail(email);
      if (started.error) { throw started.error; }
      ui.reset = { email: email, updateUser: started.data.updateUser };
      startCooldown('reset', email);
      ui.hint = T(`重置验证码已发到 ${email}（5 分钟内有效），输入验证码和新密码即可重置。`, `Reset code sent to ${email} (valid for 5 minutes). Enter it with a new password to reset.`);
    } catch (e) {
      ui.reset = null; ui.error = errText(e); ui.hint = '';
    } finally { ui.busy = false; renderOverlay(); }
  }

  async function finishAuth(sess, okMsg) {
    ui.error = ''; ui.hint = ''; ui.busy = false;
    ui.pending = null; ui.reset = null;
    if (sess) { applySession(sess); } else {
      const r = await cloud.auth.getSession();
      applySession(r && r.data ? r.data : null);
    }
    clearDraft();
    closeOverlay();
    toast(okMsg);
    await syncNow(true);
  }

  async function doLogin() {
    const email = readVal('rkEmail').trim(), pw = readVal('rkPass');
    ui.draftEmail = email; ui.draftPass = pw;
    if (!email || !pw) { ui.error = T('请填写邮箱和密码', 'Enter your email and password'); renderOverlay(); return; }
    if (ui.busy) { return; }
    if (!ensureCloud()) { ui.error = T('云服务脚本没加载成功', 'The cloud SDK did not load'); renderOverlay(); return; }
    ui.busy = true; ui.error = ''; ui.hint = '';
    renderOverlay();
    try {
      const r = await cloud.auth.signInWithPassword({ email: email, password: pw });
      if (r.error) { throw r.error; }
      await finishAuth(r.data, T('已登录', 'Logged in'));
    } catch (e) { ui.busy = false; ui.error = errText(e); renderOverlay(); }
  }

  async function doRegister() {
    const email = readVal('rkEmail').trim(), code = readVal('rkCode').trim(), pw = readVal('rkPass'), name = readVal('rkName').trim();
    ui.draftEmail = email; ui.draftCode = code; ui.draftPass = pw; ui.draftName = name;
    const badEmail = localCheckEmail(email);
    if (badEmail) { ui.error = badEmail; renderOverlay(); return; }
    const pending = ui.pending;
    if (!pending || pending.email !== email) { ui.error = T('请先点「发送验证码」获取邮箱验证码', 'Tap “Send code” first to get the email code'); renderOverlay(); return; }
    if (!/^\d{6}$/.test(code)) { ui.error = T('请填入邮箱收到的 6 位数字验证码', 'Enter the 6-digit code from your email'); renderOverlay(); return; }
    if (!pending.isExistingUser) {
      const badPw = localCheckPass(pw);
      if (badPw) { ui.error = badPw; renderOverlay(); return; }
    }
    if (ui.busy) { return; }
    if (!ensureCloud()) { ui.error = T('云服务脚本没加载成功', 'The cloud SDK did not load'); renderOverlay(); return; }
    ui.busy = true; ui.error = ''; ui.hint = '';
    renderOverlay();
    try {
      const completed = await cloud.auth.verifyOtp({
        email: pending.email,
        verificationId: pending.verificationId,
        isExistingUser: pending.isExistingUser,
        token: code,
        password: pending.isExistingUser ? undefined : pw,
      });
      if (completed.error) { throw completed.error; }
      const nick = name || defaultLocalName();
      if (nick) { myName = nick; lsSet(LS_NAME, { name: myName }); }
      await finishAuth(completed.data, pending.isExistingUser ? T('已登录（这个邮箱之前注册过）', 'Logged in — this email was already registered') : T('注册成功，已登录', 'Signed up and logged in'));
    } catch (e) { ui.busy = false; ui.error = errText(e); renderOverlay(); }
  }

  async function doReset() {
    const email = readVal('rkEmail').trim(), code = readVal('rkCode').trim(), pw = readVal('rkPass');
    ui.draftEmail = email; ui.draftCode = code; ui.draftPass = pw;
    const badEmail = localCheckEmail(email);
    if (badEmail) { ui.error = badEmail; renderOverlay(); return; }
    const reset = ui.reset;
    if (!reset || reset.email !== email) { ui.error = T('请先点「发送验证码」获取重置验证码', 'Tap “Send code” first to get the reset code'); renderOverlay(); return; }
    if (!/^\d{6}$/.test(code)) { ui.error = T('请填入邮箱收到的 6 位数字验证码', 'Enter the 6-digit code from your email'); renderOverlay(); return; }
    const badPw = localCheckPass(pw);
    if (badPw) { ui.error = badPw; renderOverlay(); return; }
    if (ui.busy) { return; }
    if (!ensureCloud()) { ui.error = T('云服务脚本没加载成功', 'The cloud SDK did not load'); renderOverlay(); return; }
    ui.busy = true; ui.error = ''; ui.hint = '';
    renderOverlay();
    try {
      const completed = await reset.updateUser({ nonce: code, password: pw });
      if (completed.error) { throw completed.error; }
      await finishAuth(completed.data, T('密码已重置，已自动登录', 'Password reset — you are logged in'));
    } catch (e) { ui.busy = false; ui.error = errText(e); renderOverlay(); }
  }

  async function doSaveName() {
    const name = readVal('rkName').trim();
    if (!name) { ui.error = T('昵称不能为空', 'Nickname cannot be empty'); renderOverlay(); return; }
    if (!session) { return; }
    ui.busy = true; ui.error = ''; ui.hint = '';
    try {
      myName = name.slice(0, 16); lsSet(LS_NAME, { name: myName });
      const ok = await syncNow(true);
      if (!ok) { throw new Error(T('保存没成功，检查网络后再试', 'Saving failed — check your network and try again')); }
      toast(T('昵称已更新', 'Nickname updated'));
    } catch (e) { ui.error = errText(e); }
    finally { ui.busy = false; renderOverlay(); }
  }

  async function doLogout() {
    try { if (cloud) { await cloud.auth.signOut(); } } catch (e) {}
    session = null; myRow = null; meUser = null; lastSyncedUser = '';
    ui.tab = 'login'; ui.error = ''; ui.hint = '';
    renderOverlay();
    updateCard();
    toast(T('已退出登录，本机进度仍会保留，下次登录继续同步', 'Logged out — local progress stays and syncs next time you log in'));
  }

  function act(arg) {
    if (!arg) { return; }
    if (arg === 'openAccount') { return doOpenAccount(); }
    if (arg === 'openRank') { return doOpenRank(); }
    if (arg === 'refreshRank') { return loadBoard(); }
    if (arg === 'syncNow') {
      tick();
      syncNow(false).then(ok => { if (ok) { toast(T('已同步到云端', 'Synced to the cloud')); if (ui.view === 'account' && ui.tab === 'me') { renderOverlay(); } } });
      return;
    }
    if (arg === 'close') { return closeOverlay(); }
    if (arg === 'logout') { return doLogout(); }
    if (arg === 'saveName') { return doSaveName(); }
    if (arg === 'login') { return doLogin(); }
    if (arg === 'register') { return doRegister(); }
    if (arg === 'reset') { return doReset(); }
    if (arg === 'sendCode') { return doSendCode(); }
    if (arg === 'sendReset') { return doSendReset(); }
    if (arg.indexOf('tab:') === 0) { return doTab(arg.slice(4)); }
    if (arg.indexOf('board:') === 0) {
      const b = arg.slice(6) === 'usage' ? 'usage' : 'points';
      if (ui.board === b && ui.rows && !ui.loadingBoard) { return; }
      ui.board = b; ui.rows = null; ui.me = null; ui.total = 0; ui.error = '';
      loadBoard();
      return;
    }
  }

  /* ---------------- 键盘回车提交 ---------------- */
  document.addEventListener('keydown', function (e) {
    if (e.key !== 'Enter') { return; }
    const t = e.target;
    if (!t || !t.classList || !t.classList.contains('rk-input')) { return; }
    e.preventDefault();
    if (!ui.view || ui.busy) { return; }
    if (ui.view === 'rank') { return; }
    if (session) { doSaveName(); return; }
    if (ui.tab === 'login') { doLogin(); }
    else if (ui.tab === 'register') { doRegister(); }
    else { doReset(); }
  });

  /* ---------------- 生命周期 ---------------- */
  function init(AppRef) {
    App = AppRef;
    if (!onCloudOrigin()) { return; }
    usage = lsGet(LS_USAGE, { sec: 0 });
    if (typeof usage.sec !== 'number' || !(usage.sec >= 0)) { usage.sec = 0; }
    myName = String(lsGet(LS_NAME, { name: '' }).name || '').slice(0, 16);
    lastTickAt = Date.now();
    if (tickTimer) { clearInterval(tickTimer); }
    tickTimer = setInterval(tick, TICK_MS);
    if (syncTimer) { clearInterval(syncTimer); }
    syncTimer = setInterval(function () { tick(); if (session) { syncNow(true); } }, SYNC_MS);
    document.addEventListener('visibilitychange', function () {
      if (document.hidden) { tick(); lsSet(LS_USAGE, usage); if (session) { syncNow(true); } }
      else { lastTickAt = Date.now(); if (session) { syncNow(true); } }
    });
    window.addEventListener('pagehide', function () { tick(); lsSet(LS_USAGE, usage); });

    if (!ensureCloud()) { return; }
    try {
      cloud.auth.onAuthStateChange(function (event, sess) {
        if (event === 'SIGNED_OUT') { applySession(null); return; }
        if (event === 'SIGNED_IN' || event === 'USER_UPDATED' || event === 'PASSWORD_RECOVERY' || event === 'TOKEN_REFRESHED') { applySession(sess); }
      });
    } catch (e) {}
    Promise.resolve(cloud.auth.getSession()).then(function (r) {
      const sess = r && r.data ? r.data : null;
      if (sess) { applySession(sess); }
    }).catch(function () {});
  }
  function onSave() {
    if (!App || !session) { return; }
    scheduleSync(3000);
  }

  window.ZhaoxiRank = { init: init, onSave: onSave, cardHtml: cardHtml, act: act, cloudClient: function () { return ensureCloud(); }, openAccount: function () { return doOpenAccount(); }, get account() { return session; } };
})();
