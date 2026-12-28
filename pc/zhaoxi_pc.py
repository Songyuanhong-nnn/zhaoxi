# -*- coding: utf-8 -*-
"""朝夕 Zhaoxi · Windows 桌面版启动器（同时充当局域网同服小镇服主）
- 内置跨端网页版；本机用 Edge / Chrome 应用窗口打开；
- HTTP 服务监听 0.0.0.0，内置 /api/ping 与 /api/avatar 位置心跳；
- 同一 WiFi 的手机 / 平板 / 电脑浏览器可打开 http://本机局域网IP:端口/ 进入同一世界（Windows 防火墙首次提示时允许专用网络）。
"""
import http.server
import json
import os
import shutil
import socket
import socketserver
import subprocess
import sys
import threading
import time
import urllib.parse

VERSION = "2.14.4"
APP = "Zhaoxi"
AVATARS = {}
LOCK = threading.Lock()


def data_root():
    base = os.environ.get("LOCALAPPDATA") or os.path.expanduser("~")
    return os.path.join(base, APP)


def ensure_web():
    dst = os.path.join(data_root(), "web-" + VERSION)
    if os.path.exists(os.path.join(dst, "index.html")) and os.path.exists(os.path.join(dst, "online_town.js")):
        return dst
    src = os.path.join(getattr(sys, "_MEIPASS", os.path.dirname(os.path.abspath(__file__))), "webapp")
    for cand in [
        src,
        os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "zhaoxi-web")),
        os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "zhaoxi-web")),
    ]:
        if os.path.isdir(cand):
            src = cand
            break
    tmp = dst + ".tmp"
    shutil.rmtree(tmp, ignore_errors=True)
    shutil.copytree(src, tmp)
    shutil.rmtree(dst, ignore_errors=True)
    os.replace(tmp, dst)
    return dst


def free_port():
    for p in range(8765, 8785):
        s = socket.socket()
        try:
            s.bind(("0.0.0.0", p))
            s.close()
            return p
        except OSError:
            s.close()
    return 0


class QuietHandler(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def end_headers(self):
        self.send_header("Cache-Control", "no-store")
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "*")
        self.send_header("Access-Control-Allow-Private-Network", "true")
        super().end_headers()

    def do_OPTIONS(self):
        self.send_response(204)
        self.send_header("Content-Length", "0")
        self.end_headers()

    def _json(self, obj):
        raw = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(raw)))
        self.end_headers()
        self.wfile.write(raw)

    def do_GET(self):
        u = urllib.parse.urlparse(self.path)
        if u.path == "/api/ping":
            self._json({"ok": True, "app": "zhaoxi-pc-host", "avatar": True, "version": VERSION})
            return
        if u.path == "/api/avatar":
            q = urllib.parse.parse_qs(u.query)
            now = time.time()
            name = (q.get("name", ["同学"])[0] or "同学").strip()[:16] or "同学"
            raw_id = q.get("id", ["web_" + str(abs(hash(name)))])[0]
            pid = "".join(ch for ch in raw_id if ch.isalnum() or ch in "_-")[:40] or "anon"

            def f(k, d):
                try:
                    return float(q.get(k, [d])[0])
                except Exception:
                    return d

            color = q.get("color", ["#2F8F83"])[0]
            if not (len(color) == 7 and color.startswith("#")):
                color = "#2F8F83"
            focus = q.get("focus", ["0"])[0] == "1"
            item = {
                "id": pid, "name": name,
                "x": max(10, min(1270, f("x", 236))), "y": max(40, min(810, f("y", 182))),
                "dir": -1 if f("dir", 1) < 0 else 1, "moving": q.get("moving", ["0"])[0] == "1",
                "action": q.get("action", [""])[0][:8], "color": color,
                "focusing": focus, "focus": 1 if focus else 0,
                "source": "app" if q.get("source", ["web"])[0] == "app" else "web", "seen": now,
            }
            with LOCK:
                for k in list(AVATARS.keys()):
                    if now - AVATARS[k]["seen"] > 18:
                        AVATARS.pop(k, None)
                AVATARS[pid] = item
                players = [{k: v for k, v in v.items() if k != "seen"} for _, v in sorted(AVATARS.items())]
            self._json({"ok": True, "ts": int(now * 1000), "players": players, "birthdays": []})
            return
        super().do_GET()


def main():
    web = ensure_web()
    port = free_port()
    if not port:
        return
    os.chdir(web)
    socketserver.ThreadingTCPServer.allow_reuse_address = True
    srv = socketserver.ThreadingTCPServer(("0.0.0.0", port), QuietHandler)
    srv.daemon_threads = True
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    url = "http://127.0.0.1:%d/index.html?client=pc" % port
    candidates = [
        r"C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe",
        r"C:/Program Files/Microsoft/Edge/Application/msedge.exe",
        r"C:/Program Files/Google/Chrome/Application/chrome.exe",
        r"C:/Program Files (x86)/Google/Chrome/Application/chrome.exe",
    ]
    browser = next((p for p in candidates if os.path.exists(p)), None)
    try:
        if browser:
            proc = subprocess.Popen([browser, "--app=" + url])
            proc.wait()
        else:
            import webbrowser
            webbrowser.open(url)
            while True:
                time.sleep(1)
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
