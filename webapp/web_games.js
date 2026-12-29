/* 朝夕 Web / iPad PWA 游戏厅（自适应平板大屏与 PC 桌面，舒尔特无需滑到底） */
(function () {
  'use strict';
  let current = 'schulte';
  // Schulte state
  let size = 4, variant = 0, numbers = [], done = new Set(), running = false, finished = false, startMs = 0, elapsed = 0, errors = 0, wrongIdx = -1, tickTimer = null;
  // 2048 state
  let b2048 = [], score2048 = 0;
  // Stroop state
  const SC = [['红', '#E0563A'], ['黄', '#D99B00'], ['蓝', '#2F6FED'], ['绿', '#159A6B'], ['紫', '#8A4FD6'], ['橙', '#F08A24']];
  let stRun = false, stScore = 0, stLeft = 30, stWord = '红', stColor = '红', stTimer = null;

  function esc(s) { return String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c])); }

  function schulteOrder(n, v) {
    const a = []; for (let i = 1; i <= n * n; i++) a.push(i);
    if (v === 1) return a.reverse();
    if (v === 2) return a.filter(x => x % 2 === 1).concat(a.filter(x => x % 2 === 0));
    return a;
  }
  function resetSchulte(autoStart) {
    numbers = []; for (let i = 1; i <= size * size; i++) numbers.push(i);
    for (let i = numbers.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); const t = numbers[i]; numbers[i] = numbers[j]; numbers[j] = t; }
    done = new Set(); errors = 0; wrongIdx = -1; elapsed = 0; finished = false;
    running = !!autoStart; startMs = Date.now();
    if (tickTimer) clearInterval(tickTimer);
    tickTimer = setInterval(() => {
      if (running) { elapsed = Date.now() - startMs; const el = document.getElementById('zxSchTime'); if (el) el.textContent = (elapsed / 1000).toFixed(1) + 's'; }
    }, 80);
  }

  function renderModal() {
    const W = window.App;
    const body = current === 'schulte' ? renderSchulteHtml() : current === 'g2048' ? render2048Html() : renderStroopHtml();
    const html = `<div class="zx-games-modal">
      <div style="display:flex;align-items:center;justify-content:space-between;gap:10px;margin-bottom:12px;flex-wrap:wrap">
        <b style="font-size:19px">专注游戏厅 · 自适应大屏</b>
        <button class="btn ghost" data-zx-close="1">关闭</button>
      </div>
      <div style="display:flex;gap:8px;margin-bottom:12px;flex-wrap:wrap">
        ${[['schulte', '舒尔特方格'], ['g2048', '2048 数字合成'], ['stroop', '色词干扰']].map(([k, l]) => `<button class="btn ${current === k ? 'primary' : 'ghost'}" data-zx-tab="${k}">${l}</button>`).join('')}
      </div>
      <div id="zxGameBody">${body}</div>
    </div>`;
    W.openModal(html, { wide: true, cls: 'zx-modal-fit' });
    bindModal();
  }

  function renderSchulteHtml() {
    const order = schulteOrder(size, variant);
    const exp = variant === 1 ? size * size - done.size : variant === 2 ? (done.size < Math.ceil(size * size / 2) ? done.size * 2 + 1 : (done.size - Math.ceil(size * size / 2)) * 2 + 2) : done.size + 1;
    let cells = '';
    numbers.forEach((v, idx) => {
      const d = done.has(v), w = wrongIdx === idx;
      cells += `<button class="zx-sch-cell ${d ? 'done' : ''} ${w ? 'wrong' : ''}" data-zx-cell="${idx}" ${!running ? 'disabled' : ''}>${v}</button>`;
    });
    return `<div class="zx-sch-wrap">
      <div class="zx-sch-controls">
        <div class="zx-small">规模（运行中也可直接切换）</div>
        <div style="display:grid;grid-template-columns:repeat(4,1fr);gap:6px;margin:6px 0 10px">
          ${[3, 4, 5, 6].map(n => `<button class="btn ${size === n ? 'primary' : 'ghost'}" data-zx-size="${n}">${n}×${n}</button>`).join('')}
        </div>
        <div class="zx-small">玩法模式</div>
        <div style="display:flex;flex-direction:column;gap:6px;margin:6px 0 10px">
          ${['正序 1→N', '倒序 N→1', '先奇后偶'].map((l, i) => `<button class="btn ${variant === i ? 'primary' : 'ghost'}" data-zx-var="${i}">${l}</button>`).join('')}
        </div>
        <div class="card flat" style="padding:10px;margin:0">
          <div>下一个数字：<b style="color:var(--teal);font-size:20px">${running ? exp : '—'}</b></div>
          <div>用时 <span id="zxSchTime">${(elapsed / 1000).toFixed(1)}s</span> · 失误 ${errors}</div>
        </div>
        <button class="btn primary" style="width:100%;margin-top:10px" data-zx-start="1">${running ? '重新开局' : (finished ? '再来一次' : '开始游戏')}</button>
        ${finished ? `<div style="margin-top:8px;color:var(--teal);font-weight:700">通关成功！用时 ${(elapsed / 1000).toFixed(2)} 秒</div>` : `<div class="zx-small" style="margin-top:8px;color:var(--ink2)">顺序参考：${order.slice(0, 8).join('→')}…</div>`}
      </div>
      <div class="zx-sch-stage"><div class="zx-sch-board" style="grid-template-columns:repeat(${size},minmax(0,1fr))">${cells}</div></div>
    </div>`;
  }

  function clickCell(idx) {
    if (!running) return;
    const v = numbers[idx];
    const exp = variant === 1 ? size * size - done.size : variant === 2 ? (done.size < Math.ceil(size * size / 2) ? done.size * 2 + 1 : (done.size - Math.ceil(size * size / 2)) * 2 + 2) : done.size + 1;
    if (v === exp) {
      done.add(v);
      if (done.size === size * size) { running = false; finished = true; elapsed = Date.now() - startMs; if (tickTimer) clearInterval(tickTimer); }
    } else { errors++; wrongIdx = idx; }
    const W = window.App;
    const html = renderSchulteHtml();
    const el = document.getElementById('zxGameBody'); if (el) { el.innerHTML = html; bindSchulteOnly(); }
  }

  function bindSchulteOnly() {
    document.querySelectorAll('[data-zx-size]').forEach(b => b.onclick = () => { size = parseInt(b.dataset.zxSize, 10); resetSchulte(true); refreshBody(); });
    document.querySelectorAll('[data-zx-var]').forEach(b => b.onclick = () => { variant = parseInt(b.dataset.zxVar, 10); resetSchulte(true); refreshBody(); });
    const st = document.querySelector('[data-zx-start]'); if (st) st.onclick = () => { resetSchulte(true); refreshBody(); };
    document.querySelectorAll('[data-zx-cell]').forEach(b => b.onclick = () => clickCell(parseInt(b.dataset.zxCell, 10)));
  }
  function refreshBody() {
    const el = document.getElementById('zxGameBody');
    if (!el) return;
    el.innerHTML = current === 'schulte' ? renderSchulteHtml() : current === 'g2048' ? render2048Html() : renderStroopHtml();
    if (current === 'schulte') bindSchulteOnly(); else if (current === 'g2048') bind2048(); else bindStroop();
  }

  /* ---------------- 2048 ---------------- */
  function init2048() { b2048 = [[0, 0, 0, 0], [0, 0, 0, 0], [0, 0, 0, 0], [0, 0, 0, 0]]; score2048 = 0; add2048(); add2048(); }
  function add2048() {
    const emp = []; b2048.forEach((r, i) => r.forEach((v, j) => { if (!v) emp.push([i, j]); }));
    if (!emp.length) return; const [i, j] = emp[Math.floor(Math.random() * emp.length)]; b2048[i][j] = Math.random() < 0.9 ? 2 : 4;
  }
  function line2048(a) {
    const n = a.filter(x => x); const out = [0, 0, 0, 0]; let k = 0;
    for (let i = 0; i < n.length; i++) { if (k > 0 && out[k - 1] === n[i]) { out[k - 1] *= 2; score2048 += out[k - 1]; k++; } else out[k++] = n[i]; }
    return out;
  }
  function move2048(dir) {
    const prev = JSON.stringify(b2048);
    for (let i = 0; i < 4; i++) {
      let row = [0, 1, 2, 3].map(j => (dir === 'l' || dir === 'u') ? (dir === 'l' ? b2048[i][j] : b2048[j][i]) : (dir === 'r' ? b2048[i][3 - j] : b2048[3 - j][i]));
      row = line2048(row);
      for (let j = 0; j < 4; j++) { if (dir === 'l') b2048[i][j] = row[j]; else if (dir === 'r') b2048[i][3 - j] = row[j]; else if (dir === 'u') b2048[j][i] = row[j]; else b2048[3 - j][i] = row[j]; }
    }
    if (JSON.stringify(b2048) !== prev) add2048();
    refreshBody();
  }
  function render2048Html() {
    return `<div style="max-width:440px;margin:0 auto">
      <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px"><b>分数：${score2048}</b><button class="btn ghost" id="zx2048New">新一局</button></div>
      <div class="zx-2048-grid">${b2048.flat().map(v => `<div class="zx-2048-cell">${v || ''}</div>`).join('')}</div>
      <div style="display:grid;grid-template-columns:repeat(3,1fr);gap:6px;max-width:240px;margin:10px auto 0">
        <span></span><button class="btn ghost" data-zx-mv="u">↑</button><span></span>
        <button class="btn ghost" data-zx-mv="l">←</button><button class="btn ghost" data-zx-mv="d">↓</button><button class="btn ghost" data-zx-mv="r">→</button>
      </div>
      <div class="zx-small" style="text-align:center;color:var(--ink2);margin-top:6px">支持键盘方向键滑动</div>
    </div>`;
  }
  function bind2048() {
    document.querySelectorAll('[data-zx-mv]').forEach(b => b.onclick = () => move2048(b.dataset.zxMv));
    const n = document.getElementById('zx2048New'); if (n) n.onclick = () => { init2048(); refreshBody(); };
  }

  /* ---------------- Stroop ---------------- */
  function nextStroop() {
    stWord = SC[Math.floor(Math.random() * 4)][0];
    stColor = SC[Math.floor(Math.random() * 4)][0];
  }
  function renderStroopHtml() {
    const col = (SC.find(x => x[0] === stColor) || SC[0])[1];
    return `<div style="max-width:460px;margin:0 auto;text-align:center">
      <div style="font-size:14px;margin-bottom:10px">${stRun ? `剩余 ${stLeft} 秒 · 得分 ${stScore}` : (stScore > 0 ? `上次得分 ${stScore}` : '看墨水颜色，不读文字')}</div>
      <div style="font-size:56px;font-weight:800;color:${col};margin:14px 0 20px">${stWord}</div>
      <div style="display:grid;grid-template-columns:repeat(3,1fr);gap:10px">
        ${SC.map(([n, c]) => `<button class="btn" style="background:${c};color:#fff;padding:12px 0" data-zx-sc="${n}">${n}</button>`).join('')}
      </div>
      <button class="btn primary" style="margin-top:14px" id="zxStStart">${stRun ? '重新开始' : '开始 30 秒挑战'}</button>
    </div>`;
  }
  function bindStroop() {
    document.querySelectorAll('[data-zx-sc]').forEach(b => b.onclick = () => { if (!stRun) return; stScore += b.dataset.zxSc === stColor ? 1 : -1; nextStroop(); refreshBody(); });
    const s = document.getElementById('zxStStart');
    if (s) s.onclick = () => {
      stScore = 0; stLeft = 30; stRun = true; nextStroop(); refreshBody();
      if (stTimer) clearInterval(stTimer);
      stTimer = setInterval(() => { if (!stRun) { clearInterval(stTimer); return; } stLeft--; if (stLeft <= 0) stRun = false; if (current === 'stroop') refreshBody(); }, 1000);
    };
  }

  function bindModal() {
    document.querySelectorAll('[data-zx-close]').forEach(b => b.onclick = () => window.App.closeModal());
    document.querySelectorAll('[data-zx-tab]').forEach(b => b.onclick = () => { current = b.dataset.zxTab; renderModal(); });
    bindSchulteOnly(); bind2048(); bindStroop();
  }

  function openArcade(tab) {
    if (!tab) tab = 'schulte';
    current = tab;
    resetSchulte(false);
    if (!b2048.length) init2048();
    if (!stColor) nextStroop();
    renderModal();
  }

  // 键盘方向键支持（2048）
  window.addEventListener('keydown', e => {
    if (current !== 'g2048' || !document.querySelector('.zx-2048-grid')) return;
    const map = { ArrowUp: 'u', ArrowLeft: 'l', ArrowDown: 'd', ArrowRight: 'r' };
    if (map[e.key]) { e.preventDefault(); move2048(map[e.key]); }
  });

  function boot() {
    if (!window.App) { setTimeout(boot, 100); return; }
    window.App.ACTIONS.openArcade = () => openArcade('schulte');
    window.App.ACTIONS.openGames = () => openArcade('schulte');
    // 在专注页标题与我的页标题插入游戏厅/云反馈入口（幂等，不干扰原渲染）
    const view = document.getElementById('view');
    if (view && window.MutationObserver) {
      const inject = () => {
        if (window.App.UI.tab === 'focus' && !document.getElementById('zxOpenArcadeBtn')) {
          const host = view.querySelector('.page-head .right') || view.querySelector('.page-head');
          if (host) {
            const btn = document.createElement('button'); btn.id = 'zxOpenArcadeBtn'; btn.className = 'icon-btn light'; btn.title = '游戏厅（舒尔特 / 2048 / 色词）'; btn.textContent = '🎮';
            btn.style.cssText = 'width:40px;height:40px;display:inline-grid;place-items:center;cursor:pointer';
            btn.onclick = () => openArcade('schulte');
            host.appendChild(btn);
          }
        }
      };
      new MutationObserver(inject).observe(view, { childList: true, subtree: true });
      inject();
    }
  }
  boot();
})();
