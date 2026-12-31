/* 朝夕官网下载按钮解析：从 GitHub Releases API 读取真实存在的安装包资产地址。
 * 所有 [data-zx-dl] 链接的静态兜底 href 均指向 GitHub Releases 网页（永不 404）；
 * 接口请求失败、超时或某平台暂未发布对应资产时，自动回退到 Releases 页面，绝不拼接不存在的文件名。
 */
(function (global) {
  'use strict';
  var REPO_API = 'https://api.github.com/repos/Songyuanhong-nnn/zhaoxi/releases?per_page=8';
  var LATEST_PAGE = 'https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest';
  var ALL_PAGE = 'https://github.com/Songyuanhong-nnn/zhaoxi/releases';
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
