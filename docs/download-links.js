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
  var REPO_API = unseal('-ffvTIAhxtP_HN9qL0Mw5IeLqVLaKZAzPzyXCg0URGl7J1_3cFTCkEXuzJ2-3BcHkSvhFtdsiZbiIefFcFxG8Ymyi4es6EJBOiYZUX');
  var LATEST_PAGE = unseal('-ffvTIAhcDUxhpdnZnbZ8EEr4QwXu78a8bHTN_-9q9VpO3uXIa-dmO9fEw2Z_NalDJwwgYh9vRbOiIh44YN');
  var ALL_PAGE = unseal('-ffvTIAhlcgwrQaQtR8IKcGhvgJgI_EHsBFHxjP-xF0fBBygu21FQEyNPr6I1dfJssGlzHJw4I');
  var CACHE_KEY = 'zx_release_assets_v2';
  var CACHE_TTL = 10 * 60 * 1000;

  function isX86Asset(name) {
    return /x86_64|x86-64|amd64/i.test(name || '');
  }

  /** 纯函数：从 release 列表中挑选各平台最新可用资产（便于 node 直接单测）。 */
  function pickAssets(releases) {
    var list = Array.isArray(releases) ? releases.filter(function (r) { return r && !r.draft && !r.prerelease; }) : [];
    var result = { apk: null, x86Apk: null, exe: null, dmg: null, zip: null, releasePage: LATEST_PAGE };
    if (!list.length) return result;

    function assetsOf(r) { return Array.isArray(r.assets) ? r.assets : []; }

    // Android 主包：优先取第一个带非 x86 APK 的正式 Release（最新发布即最新 APK）
    for (var i = 0; i < list.length; i++) {
      var apks = assetsOf(list[i]).filter(function (a) { return /\.apk$/i.test(a.name || ''); });
      var arm = apks.filter(function (a) { return !isX86Asset(a.name); })[0];
      if (arm) {
        result.apk = arm;
        result.x86Apk = apks.filter(function (a) { return isX86Asset(a.name); })[0] || null;
        result.releasePage = list[i].html_url || LATEST_PAGE;
        break;
      }
    }
    // Windows / macOS / 源码 ZIP：在最近 8 个 Release 里找最新一个真实存在的资产，避免装到过时版本或 404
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

  function applyEncodedTokens() {
    if (typeof document === 'undefined') return;
    var nodes = document.querySelectorAll('[data-zx-tok]');
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i];
      if (el.getAttribute('data-zx-promo-lock') === '1') {
        el.setAttribute('href', '');
        el.setAttribute('aria-disabled', 'true');
      } else {
        var real = unseal(el.getAttribute('data-zx-tok') || '');
        if (real) el.setAttribute('href', real);
      }
    }
  }

  function applyToDom(picked) {
    var map = { apk: picked.apk, x86apk: picked.x86Apk, exe: picked.exe, dmg: picked.dmg, zip: picked.zip };
    var nodes = document.querySelectorAll('[data-zx-dl]');
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i];
      var kind = (el.getAttribute('data-zx-dl') || '').toLowerCase();
      var asset = map[kind];
      if (asset && asset.browser_download_url) {
        el.setAttribute('href', asset.browser_download_url);
        el.removeAttribute('target');
        el.removeAttribute('rel');
        el.setAttribute('data-resolved', '1');
      } else {
        el.setAttribute('href', kind === 'apk' ? (picked.releasePage || LATEST_PAGE) : ALL_PAGE);
      }
    }
    var tags = document.querySelectorAll('[data-zx-ver]');
    for (var v = 0; v < tags.length; v++) {
      var kindV = (tags[v].getAttribute('data-zx-ver') || '').toLowerCase();
      var aV = map[kindV];
      var label = aV && aV.name ? (aV.name.match(/v\d+\.\d+\.\d+/i) || [picked.releasePage ? '' : ''])[0] : '';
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
    // 兜底提示文本：没有对应资产时告知去 Releases 页获取，而非保留过时版本号
    var hints = document.querySelectorAll('[data-zx-fallback-hint]');
    for (var h = 0; h < hints.length; h++) {
      var kindH = (hints[h].getAttribute('data-zx-fallback-hint') || '').toLowerCase();
      if (!map[kindH]) hints[h].textContent = '最新桌面版请在 Releases 列表选择对应系统安装包';
    }
  }

  function fallbackDom() {
    var nodes = document.querySelectorAll('[data-zx-dl]');
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i];
      if (el.getAttribute('data-resolved') === '1') continue;
      var kind = (el.getAttribute('data-zx-dl') || '').toLowerCase();
      el.setAttribute('href', kind === 'apk' ? LATEST_PAGE : ALL_PAGE);
    }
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
    } catch (e) { /* 隐私模式下 sessionStorage 不可写时忽略 */ }
  }

  function boot() {
    applyEncodedTokens();
    fallbackDom();
    var cached = readCache();
    if (cached) {
      applyToDom(pickAssets(cached));
      return;
    }
    if (typeof global.fetch !== 'function') return;
    var ctrl = typeof AbortController !== 'undefined' ? new AbortController() : null;
    var timer = setTimeout(function () { if (ctrl) ctrl.abort(); }, 6000);
    global.fetch(REPO_API, {
      headers: { 'Accept': 'application/vnd.github+json' },
      signal: ctrl ? ctrl.signal : undefined
    }).then(function (resp) {
      clearTimeout(timer);
      if (!resp.ok) throw new Error('HTTP ' + resp.status);
      return resp.json();
    }).then(function (json) {
      var list = Array.isArray(json) ? json : [];
      writeCache(list);
      applyToDom(pickAssets(list));
    }).catch(function () {
      clearTimeout(timer);
      fallbackDom();
    });
  }

  var api = { isX86Asset: isX86Asset, pickAssets: pickAssets };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  global.ZhaoxiDownloadLinks = api;
  if (typeof document !== 'undefined') {
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot);
    else boot();
  }
})(typeof window !== 'undefined' ? window : globalThis);
