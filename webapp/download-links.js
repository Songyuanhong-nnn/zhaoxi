/* 朝夕官网下载按钮解析：从 GitHub Releases API 读取真实存在的安装包资产地址。
 * 静态 href 留空并以编码串存放在 data-zx-tok 中，页面加载时解密写入真实地址；
 * 接口请求失败、超时或某平台暂未发布对应资产时，自动回退到 Releases 页面，绝不拼接不存在的文件名。
 */
(function (global) {
  'use strict';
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

  var __vaultOpen = __mkVault();
  function unseal(s) { try { return __vaultOpen(s); } catch (e) { return ''; } }
  // 仅请求公开 Releases JSON 接口（地址栏不显示，亦不跳转）；仓库页面 URL 不在本站使用
  var REPO_API = unseal('-ffvTIAhxtP_HN9qL0Mw5IeLqVLaKZAzPzyXCg0URGl7J1_3cFTCkEXuzJ2-3BcHkSvhFtdsiZbiIefFcFxG8Ymyi4es6EJBOiYZUX');
  var REPO_BASE = String(REPO_API || '').replace(/\/releases.*$/, '');
  var CACHE_KEY = 'zx_release_assets_v3';
  var CACHE_TTL = 10 * 60 * 1000;
  var statePromise = null;

  function isX86Asset(name) {
    return /x86_64|x86-64|amd64/i.test(name || '');
  }

  /** 纯函数：从 release 列表中挑选各平台最新可用资产（返回资产元数据，不含跳转链接）。 */
  function pickAssets(releases) {
    var list = Array.isArray(releases) ? releases.filter(function (r) { return r && !r.draft && !r.prerelease; }) : [];
    var result = { apk: null, x86Apk: null, exe: null, dmg: null, zip: null, tag: list.length ? (list[0].tag_name || '') : '' };
    if (!list.length) return result;

    function assetsOf(r) { return Array.isArray(r.assets) ? r.assets : []; }

    for (var i = 0; i < list.length; i++) {
      var apks = assetsOf(list[i]).filter(function (a) { return /\.apk$/i.test(a.name || ''); });
      var arm = apks.filter(function (a) { return !isX86Asset(a.name); })[0];
      if (arm) {
        result.apk = arm;
        result.tag = list[i].tag_name || result.tag;
        result.x86Apk = apks.filter(function (a) { return isX86Asset(a.name); })[0] || null;
        break;
      }
    }
    for (var j = 0; j < list.length; j++) {
      var as = assetsOf(list[j]);
      if (!result.exe) result.exe = as.filter(function (a) { return /\.exe$/i.test(a.name || ''); })[0] || null;
      if (!result.dmg) result.dmg = as.filter(function (a) { return /\.dmg$/i.test(a.name || ''); })[0] || null;
      if (!result.zip) result.zip = as.filter(function (a) { return /web.*\.zip$/i.test(a.name || '') || /\.zip$/i.test(a.name || ''); })[0] || null;
    }
    return result;
  }

  function mbText(asset) {
    if (!asset || !asset.size) return '';
    return (asset.size / (1024 * 1024)).toFixed(1) + ' MB';
  }

  /** 旧加密链接 token 一律不写入 href：外部 http(s) 链接绝不落进 DOM，避免引导到外部仓库页面。 */
  function applyEncodedTokens() {
    if (typeof document === 'undefined') return;
    var nodes = document.querySelectorAll('[data-zx-tok]');
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i];
      var cur = el.getAttribute('href') || '';
      if (cur.indexOf('http') === 0) el.setAttribute('href', '#');
      if (el.getAttribute('data-zx-promo-lock') === '1') el.setAttribute('aria-disabled', 'true');
    }
  }

  function assetMap(picked) {
    return { apk: picked.apk, x86apk: picked.x86Apk, exe: picked.exe, dmg: picked.dmg, zip: picked.zip };
  }

  function localHrefFor(el) {
    var h = el.getAttribute('href') || '';
    if (h.indexOf('http') === 0 || h.indexOf('//') === 0) return '#download';
    if (!h || h.indexOf('javascript:') === 0) return '#download';
    return h;
  }

  function applyToDom(picked) {
    var map = assetMap(picked);
    var nodes = document.querySelectorAll('[data-zx-dl]');
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i];
      var kind = (el.getAttribute('data-zx-dl') || '').toLowerCase();
      var asset = map[kind];
      el.__zxAsset = asset || null;
      el.setAttribute('href', localHrefFor(el));
      el.removeAttribute('target');
      el.removeAttribute('rel');
      el.removeAttribute('data-zx-tok');
      el.setAttribute('data-resolved', asset ? '1' : '0');
      if (asset) el.style.opacity = '';
      else if (kind !== 'apk') el.style.opacity = '.62';
    }
    var tags = document.querySelectorAll('[data-zx-ver]');
    for (var v = 0; v < tags.length; v++) {
      var kindV = (tags[v].getAttribute('data-zx-ver') || '').toLowerCase();
      var aV = map[kindV];
      var label = aV && aV.name ? (aV.name.match(/v\d+\.\d+\.\d+/i) || [''])[0] : '';
      if (label) tags[v].textContent = label;
    }
    var sizes = document.querySelectorAll('[data-zx-size]');
    for (var s = 0; s < sizes.length; s++) {
      var kindS = (sizes[s].getAttribute('data-zx-size') || '').toLowerCase();
      var txt = mbText(map[kindS]);
      if (txt) sizes[s].textContent = txt;
    }
    var names = document.querySelectorAll('[data-zx-name]');
    for (var n = 0; n < names.length; n++) {
      var kindN = (names[n].getAttribute('data-zx-name') || '').toLowerCase();
      if (map[kindN] && map[kindN].name) names[n].textContent = map[kindN].name;
    }
    var hints = document.querySelectorAll('[data-zx-fallback-hint]');
    for (var h = 0; h < hints.length; h++) {
      var kindH = (hints[h].getAttribute('data-zx-fallback-hint') || '').toLowerCase();
      if (!map[kindH]) hints[h].textContent = '该格式最新版暂未提供安装包';
    }
  }

  function fallbackDom() {
    var nodes = document.querySelectorAll('[data-zx-dl]');
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i];
      el.setAttribute('href', localHrefFor(el));
      el.removeAttribute('target');
      el.removeAttribute('rel');
    }
  }

  /** 页内 Blob 下载：通过资产 API（Accept: application/octet-stream）拉取二进制并本地保存，浏览器地址栏始终停留在本站。 */
  function downloadAsset(asset, btn) {
    if (!asset || !asset.id || !global.fetch) return Promise.resolve(false);
    if (btn && btn.__zxBusy) return Promise.resolve(false);
    var apiUrl = REPO_BASE + '/releases/assets/' + asset.id;
    var origHtml = btn ? (btn.__zxOrigHtml || btn.innerHTML) : '';
    if (btn) {
      btn.__zxBusy = true;
      if (!btn.__zxOrigHtml) btn.__zxOrigHtml = origHtml;
      btn.textContent = '准备下载…';
    }
    function resetLater(ms, label) {
      if (!btn) return;
      if (label) btn.textContent = label;
      setTimeout(function () { btn.innerHTML = btn.__zxOrigHtml || origHtml; btn.__zxBusy = false; }, ms);
    }
    return global.fetch(apiUrl, { headers: { 'Accept': 'application/octet-stream' }, credentials: 'omit' })
      .then(function (resp) {
        if (!resp.ok) throw new Error('HTTP ' + resp.status);
        var total = parseInt(resp.headers.get('Content-Length') || '0', 10) || (asset.size || 0);
        if (!resp.body || !resp.body.getReader) {
          return resp.blob().then(function (b) { return { blob: b }; });
        }
        var reader = resp.body.getReader();
        var chunks = [], received = 0;
        function pump() {
          return reader.read().then(function (r) {
            if (r.done) return { chunks: chunks, total: total };
            chunks.push(r.value);
            received += r.value.byteLength;
            if (btn && total > 0) {
              var pct = Math.min(99, Math.floor(received * 100 / total));
              btn.textContent = '下载中 ' + pct + '%';
            } else if (btn) {
              btn.textContent = '下载中 ' + (received / 1048576).toFixed(1) + 'MB';
            }
            return pump();
          });
        }
        return pump();
      })
      .then(function (out) {
        var blob = out.blob || new Blob(out.chunks, { type: 'application/octet-stream' });
        var objUrl = URL.createObjectURL(blob);
        var a = document.createElement('a');
        a.href = objUrl;
        a.download = asset.name || 'zhaoxi-download';
        a.style.display = 'none';
        (document.body || document.documentElement).appendChild(a);
        a.click();
        setTimeout(function () { if (a.parentNode) a.parentNode.removeChild(a); }, 2000);
        setTimeout(function () { try { URL.revokeObjectURL(objUrl); } catch (e) {} }, 120000);
        resetLater(1200, '已开始保存');
        return true;
      })
      .catch(function () {
        resetLater(2800, '下载未完成 · 点此重试');
        return false;
      });
  }

  function flashUnavailable(el) {
    if (!el || el.__zxBusy) return;
    var orig = el.__zxOrigHtml || el.innerHTML;
    el.__zxOrigHtml = orig;
    el.textContent = '该格式暂未发布安装包';
    setTimeout(function () { el.innerHTML = el.__zxOrigHtml; }, 2400);
  }

  function ensureDataLoaded() {
    if (statePromise) return statePromise;
    if (typeof global.fetch !== 'function' || !REPO_API) return Promise.resolve(null);
    var ctrl = typeof AbortController !== 'undefined' ? new AbortController() : null;
    var timer = setTimeout(function () { if (ctrl) ctrl.abort(); }, 8000);
    statePromise = global.fetch(REPO_API, {
      headers: { 'Accept': 'application/vnd.github+json' },
      credentials: 'omit',
      signal: ctrl ? ctrl.signal : undefined
    }).then(function (resp) {
      clearTimeout(timer);
      if (!resp.ok) throw new Error('HTTP ' + resp.status);
      return resp.json();
    }).then(function (json) {
      var list = Array.isArray(json) ? json : [];
      writeCache(list);
      var picked = pickAssets(list);
      applyToDom(picked);
      return picked;
    }).catch(function () {
      clearTimeout(timer);
      return null;
    });
    return statePromise;
  }

  function bindClicks() {
    if (typeof document === 'undefined' || global.__zxDlDelegatedBound) return;
    global.__zxDlDelegatedBound = true;
    document.addEventListener('click', function (ev) {
      var t = ev.target;
      var el = (t && t.closest) ? t.closest('[data-zx-dl]') : null;
      if (!el) return;
      ev.preventDefault();
      ev.stopPropagation();
      var kind = (el.getAttribute('data-zx-dl') || '').toLowerCase();
      if (el.__zxAsset) { downloadAsset(el.__zxAsset, el); return; }
      ensureDataLoaded().then(function (picked) {
        var map = picked ? assetMap(picked) : {};
        if (map[kind]) downloadAsset(map[kind], el);
        else flashUnavailable(el);
      });
    }, true);
  }

  function readCache() {
    try {
      var raw = global.sessionStorage && global.sessionStorage.getItem(CACHE_KEY);
      if (!raw) return null;
      var parsed = JSON.parse(raw);
      if (!parsed || Date.now() - parsed.t > CACHE_TTL) return null;
      return parsed.releases;
    } catch (e) { return null; }
  }

  function writeCache(releases) {
    try {
      if (global.sessionStorage) global.sessionStorage.setItem(CACHE_KEY, JSON.stringify({ t: Date.now(), releases: releases }));
    } catch (e) { /* 隐私模式下忽略 */ }
  }

  function boot() {
    applyEncodedTokens();
    bindClicks();
    fallbackDom();
    var cached = readCache();
    if (cached) {
      applyToDom(pickAssets(cached));
      ensureDataLoaded();
      return;
    }
    ensureDataLoaded();
  }

  var api = { isX86Asset: isX86Asset, pickAssets: pickAssets, downloadAsset: downloadAsset };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  global.ZhaoxiDownloadLinks = api;
  if (typeof document !== 'undefined') {
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot);
    else boot();
  }
})(typeof window !== 'undefined' ? window : globalThis);
