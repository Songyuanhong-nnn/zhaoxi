/* 朝夕 Web / iPad PWA / PC Web：昵称头像与资料云同步、多设备在线管理、全量数据合并同步、用户反馈入库 */
(function () {
  'use strict';
  function cloud() { try { return window.ZhaoxiRank && window.ZhaoxiRank.cloudClient ? window.ZhaoxiRank.cloudClient() : null; } catch (e) { return null; } }
  function getSession() { const c = cloud(); return c ? Promise.resolve(c.auth.getSession()).then(r => r && r.data ? r.data : null).catch(() => null) : Promise.resolve(null); }
  function deviceId() {
    let id = localStorage.getItem('zx_web_device_id');
    if (!id) { id = 'web' + Math.random().toString(36).slice(2, 14) + Date.now().toString(36); localStorage.setItem('zx_web_device_id', id); }
    return id;
  }
  function isIpad() { return /iPad/i.test(navigator.userAgent) || (/Macintosh/i.test(navigator.userAgent) && navigator.maxTouchPoints > 1); }
  function osLabel() {
    const ua = navigator.userAgent;
    if (isIpad()) return 'iPadOS';
    if (/HarmonyOS/i.test(ua)) return 'HarmonyOS';
    if (/iPhone/i.test(ua)) return 'iOS';
    if (/Android/i.test(ua)) return 'Android';
    if (/Windows/i.test(ua)) return 'Windows';
    if (/Mac OS X/i.test(ua)) return 'macOS';
    return 'Web';
  }
  function saveLocal() { if (window.App && window.App.save) window.App.save(); }
  function toastMsg(msg) {
    if (typeof window.toast === 'function') window.toast(msg);
    else { const t = document.getElementById('toast'); if (t) { t.textContent = msg; t.classList.add('show'); setTimeout(() => t.classList.remove('show'), 3200); } }
  }
  function esc(s) { return String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c])); }

  async function upsertOwn(table, match, body, userId) {
    const c = cloud();
    // 与 rank.js 相同的先查后写方式，兼容 PostgREST RLS（不手传 owner_id）
    let q = c.database.from(table).update(body).eq('owner_id', userId);
    for (const k of Object.keys(match)) q = q.eq(k, match[k]);
    const r = await q.select();
    if (r.error) throw r.error;
    const rows = r.data || [];
    if (rows.length > 0) return;
    const ins = await c.database.from(table).insert(body).select();
    if (ins.error) {
      if (String(ins.error.message || '').includes('23505') || String(ins.error.code || '') === '23505') {
        let q2 = c.database.from(table).update(body).eq('owner_id', userId);
        for (const k of Object.keys(match)) q2 = q2.eq(k, match[k]);
        await q2;
      } else throw ins.error;
    }
  }

  function toWebType(ty) { return String(ty || 'task').toLowerCase(); }
  function toAndroidType(ty) {
    const map = { homework: 'HOMEWORK', exam: 'EXAM', meeting: 'MEETING', trip: 'TRIP', meal: 'MEAL', movie: 'MOVIE', fitness: 'FITNESS', shopping: 'SHOPPING', medical: 'MEDICAL', task: 'TASK' };
    const k = String(ty || 'task').toLowerCase();
    return map[k] || String(ty || 'TASK').toUpperCase();
  }
  function mergeTasks(local, remote) {
    const map = new Map();
    for (const raw of [...(remote || []), ...(local || [])]) {
      if (!raw || !raw.title) continue;
      const t = Object.assign({}, raw);
      t.id = String(t.id || ('w' + Math.random().toString(36).slice(2, 10)));
      t.type = toWebType(t.type);
      t.updatedAt = Number(t.updatedAt || t.createdAt || 0);
      const prev = map.get(t.id);
      if (!prev) map.set(t.id, t);
      else {
        const keep = (t.updatedAt !== prev.updatedAt) ? (t.updatedAt > prev.updatedAt ? t : prev) : (t.done ? t : prev);
        keep.done = !!(prev.done || t.done);
        map.set(t.id, keep);
      }
    }
    const byKey = new Map();
    [...map.values()].sort((a, b) => (b.updatedAt || 0) - (a.updatedAt || 0)).forEach(t => {
      const k = `${t.title.trim()}|${t.date}|${t.time || ''}`;
      const prev = byKey.get(k);
      if (!prev) byKey.set(k, t); else prev.done = !!(prev.done || t.done);
    });
    return [...byKey.values()];
  }
  function mergeDiary(local, remote) {
    const map = new Map();
    for (const d of [...(remote || []), ...(local || [])]) {
      if (!d || !d.date) continue;
      const prev = map.get(d.date);
      if (!prev || Number(d.updatedAt || 0) >= Number(prev.updatedAt || 0)) map.set(d.date, d);
    }
    return [...map.values()];
  }

  async function fullSync(userId, sess) {
    const c = cloud(); if (!c) throw new Error('云端组件尚未就绪，请刷新后重试'); const W = window.App; const S = W.S;
    const remoteSnap = await c.database.from('user_sync_snapshots').select('tasks_json').eq('owner_id', userId).maybeSingle();
    if (remoteSnap.error) throw remoteSnap.error;
    const raw = remoteSnap.data && remoteSnap.data.tasks_json;
    let rTasks = [], rDiary = [], rCheck = [];
    if (raw) {
      try { const o = JSON.parse(raw); rTasks = o.tasks || []; rDiary = o.diary || []; rCheck = o.checkins || []; } catch (e) {}
    }
    const mergedTasks = mergeTasks(S.tasks || [], rTasks.map(t => Object.assign({}, t, { type: toWebType(t.type) })));
    S.tasks = mergedTasks.map(t => Object.assign({}, t, { type: toWebType(t.type) }));
    S.diary = mergeDiary(S.diary || [], rDiary);
    S.checkins = [...new Set([...(S.checkins || []), ...rCheck])];
    saveLocal();

    // 上传并集（与 Android TaskStore 格式一致的字段名）
    const payload = JSON.stringify({
      tasks: S.tasks.map(t => Object.assign({}, t, { type: toAndroidType(t.type) })),
      checkins: S.checkins,
      diary: S.diary
    });
    await upsertOwn('user_sync_snapshots', {}, { tasks_json: payload, diary_json: '{}', habits_json: '[]', updated_at: new Date().toISOString() }, userId);

    // 昵称头像同步：以本机昵称为准推上云端（若本机无昵称则拉云端昵称）
    const prof = await c.database.from('user_profiles').select('name,avatar,stage,prefs_json').eq('owner_id', userId).maybeSingle();
    const localName = (S.name || '').trim();
    if (localName) {
      await upsertOwn('user_profiles', {}, { name: localName, avatar: prof && prof.data ? prof.data.avatar || '' : '', stage: S.profile && S.profile.stage ? S.profile.stage : (prof && prof.data ? prof.data.stage || '' : ''), prefs_json: '{}', updated_at: new Date().toISOString() }, userId);
    } else if (prof && prof.data && prof.data.name) {
      S.name = prof.data.name; if (!S.profile) S.profile = {}; if (prof.data.stage) S.profile.stage = prof.data.stage;
      saveLocal();
    }
    if (window.App && window.App.render) window.App.render();
  }

  async function heartbeat(userId) {
    const c = cloud();
    const r = await c.database.from('user_devices').select('active').eq('owner_id', userId).eq('device_id', deviceId()).maybeSingle();
    if (!r.error && r.data && r.data.active === false) {
      try { await c.auth.signOut(); } catch (e) {}
      toastMsg('本设备已被你在其他设备上远程下线，已退出登录');
      return;
    }
    const body = { device_id: deviceId(), device_name: (osLabel() === 'iPadOS' ? 'iPad' : osLabel() === 'Windows' ? '电脑浏览器' : '手机/平板浏览器'), platform: osLabel(), model: navigator.platform || osLabel(), os_info: `${osLabel()} · ${screen.width}×${screen.height}`, app_version: '2.15.0', active: true, last_seen_at: new Date().toISOString() };
    await upsertOwn('user_devices', { device_id: deviceId() }, body, userId);
  }

  let beatTimer = null;
  async function startSessionLoop() {
    if (beatTimer) clearInterval(beatTimer);
    const tickLoop = async () => {
      try { const sess = await getSession(); if (sess && sess.user && sess.user.id) await heartbeat(sess.user.id); } catch (e) {}
    };
    tickLoop();
    beatTimer = setInterval(tickLoop, 60000);
  }

  /* ---------------- 多设备管理弹窗 ---------------- */
  async function openDeviceManager() {
    const W = window.App;
    const sess = await getSession();
    if (!sess || !sess.user || !sess.user.id) {
      W.openModal(`<h3>多设备与账号管理</h3><div class="msub">当前未登录云端账号。登录同一个邮箱即可在多台设备同时在线并同步昵称头像与日程。</div><div style="margin-top:14px;display:flex;gap:8px"><button class="btn primary" id="zxGoLogin">去登录 / 注册</button><button class="btn ghost" id="zxDevClose">关闭</button></div>`);
      document.getElementById('zxGoLogin').onclick = () => { window.ZhaoxiRank.openAccount(); };
      document.getElementById('zxDevClose').onclick = () => W.closeModal();
      return;
    }
    W.openModal(`<h3>账号与多设备管理</h3><div class="msub" id="zxDevMsg">正在加载登录设备…</div><div id="zxDevList" style="margin:12px 0;max-height:320px;overflow:auto"></div>
      <div style="display:flex;gap:8px;flex-wrap:wrap">
        <button class="btn primary" id="zxFullSync">立即全量同步</button>
        <button class="btn ghost" id="zxDevRefresh">刷新设备</button>
        <button class="btn ghost" id="zxDevFeedback">问题反馈</button>
        <button class="btn ghost" id="zxDevClose2">关闭</button>
      </div>`);
    document.getElementById('zxDevClose2').onclick = () => W.closeModal();
    document.getElementById('zxDevFeedback').onclick = () => openFeedback();
    document.getElementById('zxFullSync').onclick = async () => {
      document.getElementById('zxDevMsg').textContent = '正在全量合并同步…';
      try { await fullSync(sess.user.id, sess); document.getElementById('zxDevMsg').textContent = '全量同步完成：昵称、任务日程与日程本已合并。'; } catch (e) { document.getElementById('zxDevMsg').textContent = '同步失败：' + (e.message || e); }
    };
    document.getElementById('zxDevRefresh').onclick = () => loadDevs();
    async function loadDevs() {
      const c = cloud();
      const r = await c.database.from('user_devices').select('*').eq('owner_id', sess.user.id).order('last_seen_at', { ascending: false }).limit(30);
      const list = r.data || [];
      document.getElementById('zxDevList').innerHTML = list.length ? list.map(d => {
        const me = d.device_id === deviceId();
        const seen = String(d.last_seen_at || '').replace('T', ' ').slice(5, 16);
        return `<div style="padding:10px;border:1px solid var(--line);border-radius:12px;margin-bottom:8px;background:${me ? 'var(--teal-soft)' : 'var(--card)'}">
          <div style="display:flex;align-items:center;justify-content:space-between;gap:8px">
            <b>${esc(d.device_name || d.model)}${me ? '（本机）' : ''}</b>
            <span style="font-size:12px;color:${d.active ? 'var(--teal)' : 'var(--ink2)'}">${d.active ? '● 在线' : '○ 已下线'}</span>
          </div>
          <div style="font-size:11px;color:var(--ink2);margin-top:4px">${esc(d.os_info || d.os_info || '')} · v${esc(d.app_version || '')} · ${esc(seen)}</div>
          ${!me && d.active ? `<button class="btn ghost" style="margin-top:6px;padding:4px 10px;font-size:12px" data-zx-revoke="${esc(d.device_id)}">远程下线这台设备</button>` : ''}
        </div>`;
      }).join('') : '<div class="zx-small">暂无设备记录</div>';
      document.querySelectorAll('[data-zx-revoke]').forEach(btn => btn.onclick = async () => {
        await c.database.from('user_devices').update({ active: false }).eq('owner_id', sess.user.id).eq('device_id', btn.dataset.zxRevoke);
        loadDevs();
      });
    }
    document.getElementById('zxDevMsg').textContent = '同邮箱账号的多台设备可同时在线；被下线的设备会在下次心跳（1 分钟内）自动退出。';
    loadDevs();
  }

  /* ---------------- 问题反馈弹窗 ---------------- */
  function openFeedback() {
    const W = window.App;
    W.openModal(`<h3>问题反馈与功能建议</h3>
      <div class="msub">直接上传到云端数据库 feedback 表供开发者查看；支持未登录提交，自动附带设备与系统信息（含鸿蒙/iPad/小米识别）。</div>
      <div style="display:flex;gap:6px;margin:12px 0;flex-wrap:wrap">
        <button class="btn primary" data-zx-fcat="bug">Bug / 闪退</button>
        <button class="btn ghost" data-zx-fcat="feature">功能推荐</button>
        <button class="btn ghost" data-zx-fcat="experience">体验优化</button>
      </div>
      <input class="input" id="zxFbTitle" placeholder="一句话标题（选填）" maxlength="80" style="width:100%;margin-bottom:8px">
      <textarea class="input" id="zxFbBody" rows="5" placeholder="请描述操作步骤与现象（若是鸿蒙/小米切模式闪退，请写明切换了哪个功能）" style="width:100%"></textarea>
      <input class="input" id="zxFbContact" placeholder="联系方式（选填）" style="width:100%;margin-top:8px">
      <div class="zx-small" style="color:var(--ink2);margin-top:8px">附带系统：${esc(osLabel())} · ${esc(navigator.userAgent.slice(0, 80))}</div>
      <div style="display:flex;gap:8px;margin-top:12px;align-items:center"><button class="btn primary" id="zxFbSend">提交反馈</button><span id="zxFbMsg" style="font-size:12px;color:var(--teal)"></span></div>`);
    let cat = 'bug';
    document.querySelectorAll('[data-zx-fcat]').forEach(b => b.onclick = () => {
      cat = b.dataset.zxFcat;
      document.querySelectorAll('[data-zx-fcat]').forEach(x => x.className = 'btn ghost');
      b.className = 'btn primary';
    });
    document.getElementById('zxFbSend').onclick = async () => {
      const body = document.getElementById('zxFbBody').value.trim();
      const msgEl = document.getElementById('zxFbMsg');
      if (body.length < 2) { msgEl.textContent = '请至少写 2 个字'; return; }
      msgEl.textContent = '上传中…';
      try {
        const c = cloud();
        if (!c) throw new Error('云端组件尚未就绪，请刷新后重试');
        // 不链 .select()，PostgREST 默认 return=minimal，游客(anon)也能成功插入
        const r = await c.database.from('feedback').insert({
          category: cat, title: document.getElementById('zxFbTitle').value.trim(),
          content: body, contact: document.getElementById('zxFbContact').value.trim(),
          app_version: '2.15.0', platform: osLabel(), device_model: navigator.platform || 'Web',
          os_info: navigator.userAgent.slice(0, 200), crash_log: ''
        });
        if (r.error) throw r.error;
        msgEl.textContent = '已成功上传到云端反馈库，感谢反馈！';
      } catch (e) { msgEl.style.color = '#B23617'; msgEl.textContent = '提交失败：' + (e.message || e); }
    };
  }

  function injectEntries() {
    const view = document.getElementById('view');
    if (!view || !window.App) return;
    if (window.App.UI.tab === 'me' && !document.getElementById('zxCloudExtrasBar')) {
      const bar = document.createElement('div');
      bar.id = 'zxCloudExtrasBar'; bar.className = 'card flat';
      bar.style.cssText = 'display:flex;gap:10px;flex-wrap:wrap;align-items:center;padding:12px 14px;margin-bottom:12px';
      bar.innerHTML = `<b style="font-size:13px;margin-right:auto">云端同步与反馈</b>
        <button class="btn primary" id="zxOpenDevMgr" style="padding:7px 14px;font-size:12px">多设备与全量同步</button>
        <button class="btn ghost" id="zxOpenFb" style="padding:7px 14px;font-size:12px">问题反馈 / 功能建议</button>`;
      view.insertBefore(bar, view.firstChild.nextSibling ? view.firstChild : null);
      document.getElementById('zxOpenDevMgr').onclick = openDeviceManager;
      document.getElementById('zxOpenFb').onclick = openFeedback;
    }
  }

  function boot() {
    if (!window.App) { setTimeout(boot, 120); return; }
    const view = document.getElementById('view');
    if (view && window.MutationObserver) new MutationObserver(injectEntries).observe(view, { childList: true });
    startSessionLoop();
    window.ZhaoxiExtras = { openDeviceManager, openFeedback, fullSync };
  }
  boot();
})();
