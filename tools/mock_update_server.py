"""Local GitHub Releases mock for DEBUG-build update-flow verification only."""
from http.server import BaseHTTPRequestHandler, HTTPServer
import json, os

PORT = 8766
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
APK = os.path.join(os.path.dirname(ROOT), "dist", "朝夕-Zhaoxi-v1.0.0.apk")
if not os.path.exists(APK):
    APK = os.path.join(ROOT, "app", "build", "outputs", "apk", "debug", "app-debug.apk")


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path.startswith("/releases/latest"):
            size = os.path.getsize(APK) if os.path.exists(APK) else 0
            body = json.dumps({
                "tag_name": "v1.0.2",
                "name": "Zhaoxi v1.0.2 · 更新流程验证",
                "body": "## 本次更新\n- **4×4 习惯日历组件**：桌面直接打卡\n- 新增启动动画与热更新\n- 徽章面板支持收起 / 展开\n- 修复已知问题",
                "html_url": "https://github.com/Songyuanhong-nnn/zhaoxi/zhaoxi/releases/tag/v1.0.2",
                "published_at": "2026-12-22T16:00:00Z",
                "draft": False,
                "prerelease": False,
                "assets": [
                    {"name": "checksums.txt", "size": 128, "browser_download_url": "http://10.0.2.2:%d/checksums.txt" % PORT},
                    {"name": "zhaoxi-v1.0.2.apk", "size": size, "browser_download_url": "http://10.0.2.2:%d/zhaoxi-v1.0.2.apk" % PORT},
                ],
            }, ensure_ascii=False).encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
            print("served release json", flush=True)
        elif self.path.startswith("/zhaoxi-v1.0.2.apk"):
            if not os.path.exists(APK):
                self.send_response(404); self.end_headers(); return
            size = os.path.getsize(APK)
            self.send_response(200)
            self.send_header("Content-Type", "application/vnd.android.package-archive")
            self.send_header("Content-Length", str(size))
            self.send_header("Connection", "close")
            self.end_headers()
            with open(APK, "rb") as f:
                while True:
                    chunk = f.read(64 * 1024)
                    if not chunk:
                        break
                    self.wfile.write(chunk)
            print("served apk", size, flush=True)
        else:
            self.send_response(404); self.end_headers()

    def log_message(self, fmt, *args):
        print("mock-update", fmt % args, flush=True)


if __name__ == "__main__":
    HTTPServer(("0.0.0.0", PORT), Handler).serve_forever()
