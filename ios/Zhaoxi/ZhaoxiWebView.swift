import SwiftUI
import WebKit

/// 1) 通过自定义 scheme 加载离线 Web 资源并附 CORS 头，避免 file:// 下 fetch 本地 JSON 被拒；
/// 2) 拦截发往云服务的 fetch，改由原生 URLSession 发送（不附带浏览器 Origin 头，与 Android 原生 HttpURLConnection 行为一致）。
final class LocalSchemeHandler: NSObject, WKURLSchemeHandler {
    func webView(_ webView: WKWebView, start urlSchemeTask: WKURLSchemeTask) {
        guard let url = urlSchemeTask.request.url else {
            urlSchemeTask.didFailWithError(NSError(domain: "zx", code: 1))
            return
        }
        var rel = url.path
        if rel.isEmpty || rel == "/" { rel = "/index.html" }
        let clean = String(rel.dropFirst())
        if clean.hasPrefix(".") || clean.contains("..") {
            urlSchemeTask.didFailWithError(NSError(domain: "zx", code: 403))
            return
        }
        let webDir = Bundle.main.bundleURL.appendingPathComponent("Web", isDirectory: true)
        let fileURL = webDir.appendingPathComponent(clean).standardizedFileURL
        guard fileURL.path.hasPrefix(webDir.standardizedFileURL.path),
              let data = try? Data(contentsOf: fileURL) else {
            let notFound = Data("Not Found".utf8)
            let resp = HTTPURLResponse(url: url, statusCode: 404, httpVersion: "HTTP/1.1", headerFields: ["Content-Type": "text/plain"])!
            urlSchemeTask.didReceive(resp)
            urlSchemeTask.didReceive(notFound)
            urlSchemeTask.didFinish()
            return
        }
        let ext = (clean as NSString).pathExtension.lowercased()
        let mime: String
        switch ext {
        case "html", "htm": mime = "text/html; charset=utf-8"
        case "js", "mjs": mime = "application/javascript; charset=utf-8"
        case "css": mime = "text/css; charset=utf-8"
        case "json", "webmanifest": mime = "application/json; charset=utf-8"
        case "png": mime = "image/png"
        case "jpg", "jpeg": mime = "image/jpeg"
        case "svg": mime = "image/svg+xml"
        case "ico": mime = "image/x-icon"
        case "woff2": mime = "font/woff2"
        case "woff": mime = "font/woff"
        case "txt", "md": mime = "text/plain; charset=utf-8"
        default: mime = "application/octet-stream"
        }
        let headers = [
            "Content-Type": mime,
            "Access-Control-Allow-Origin": "*",
            "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
            "Access-Control-Allow-Headers": "*",
            "Cache-Control": "no-cache"
        ]
        let resp = HTTPURLResponse(url: url, statusCode: 200, httpVersion: "HTTP/1.1", headerFields: headers)!
        urlSchemeTask.didReceive(resp)
        urlSchemeTask.didReceive(data)
        urlSchemeTask.didFinish()
    }

    func webView(_ webView: WKWebView, stop urlSchemeTask: WKURLSchemeTask) {}
}

struct ZhaoxiWebViewContainer: UIViewRepresentable {
    @Binding var reloadToken: UUID

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.setURLSchemeHandler(LocalSchemeHandler(), forURLScheme: "zxapp")
        let prefs = WKWebpagePreferences()
        prefs.allowsContentJavaScript = true
        config.defaultWebpagePreferences = prefs

        // 云端请求转发原生 URLSession + 本机存储备份恢复桥
        let bridgeScript = WKUserScript(source: Self.nativeBridgeJS, injectionTime: .atDocumentStart, forMainFrameOnly: true)
        config.userContentController.addUserScript(bridgeScript)
        config.userContentController.add(context.coordinator, name: "zxBridge")

        // 恢复上一次备份的 localStorage 键值
        let backup = Self.storageBackupURL()
        if let raw = try? String(contentsOf: backup, encoding: .utf8),
           let data = raw.data(using: .utf8),
           let dict = try? JSONSerialization.jsonObject(with: data) as? [String: String] {
            var js = "try {"
            for (k, v) in dict {
                if let kd = try? JSONSerialization.data(withJSONObject: [k]), let kStr = String(data: kd, encoding: .utf8),
                   let vd = try? JSONSerialization.data(withJSONObject: [v]), let vStr = String(data: vd, encoding: .utf8) {
                    js += "\(kStr.length > 2 ? "" : "")localStorage.setItem((\(kStr))[0], (\(vStr))[0]);"
                }
            }
            js += "} catch(e) {}"
            config.userContentController.addUserScript(WKUserScript(source: js, injectionTime: .atDocumentStart, forMainFrameOnly: true))
        }

        let web = WKWebView(frame: .zero, configuration: config)
        web.scrollView.contentInsetAdjustmentBehavior = .never
        web.navigationDelegate = context.coordinator
        context.coordinator.lastToken = reloadToken
        web.scrollView.bounces = true
        web.allowsBackForwardNavigationGestures = true
        context.coordinator.webView = web

        NotificationCenter.default.addObserver(forName: .zxFlushLocalStorage, object: nil, queue: .main) { [weak web] _ in
            web?.evaluateJavaScript("JSON.stringify(window.localStorage)") { result, _ in
                Self.saveStorageResult(result)
            }
        }
        Self.restoreListenerInstall(web: web)

        loadWeb(web)
        return web
    }

    static func storageBackupURL() -> URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("zhaoxi_localstorage_backup.json")
    }

    static func saveStorageResult(_ result: Any?) {
        guard let s = result as? String, let data = s.data(using: .utf8) else { return }
        try? data.write(to: storageBackupURL(), options: .atomic)
    }

    private static func restoreListenerInstall(web: WKWebView) {
        // 页面加载完成与定期保存由 Coordinator 导航回调触发
    }

    static func loadWeb(_ web: WKWebView) {
        if let u = URL(string: "zxapp://local/index.html?client=ios_native") {
            web.load(URLRequest(url: u))
        }
    }

    func updateUIView(_ web: WKWebView, context: Context) {
        if context.coordinator.lastToken != reloadToken {
            context.coordinator.lastToken = reloadToken
            Self.loadWeb(web)
        }
    }

    private static let nativeBridgeJS: String = """
    (function(){
      window.__ZX_NATIVE_IOS__ = true;
      try { document.addEventListener('DOMContentLoaded', function(){ document.body.classList.add('native-ios'); }); } catch(e) {}
      const pending = {};
      let seq = 1;
      window.ZhaoxiNativeHTTP = function(method, url, headers, body) {
        return new Promise(function(resolve, reject){
          const id = 'req_' + (seq++);
          pending[id] = {resolve: resolve, reject: reject};
          try { window.webkit.messageHandlers.zxBridge.postMessage({type:'http', id:id, method:method, url:url, headers:headers||{}, body:body}); }
          catch(e) { delete pending[id]; reject(e); }
        });
      };
      window.__zxHttpDone = function(id, code, bodyStr, headerObj){
        const p = pending[id]; if (!p) return; delete pending[id];
        const hdrs = new Headers();
        try { Object.keys(headerObj || {}).forEach(k => { try { hdrs.set(k, headerObj[k]); } catch(e){} }); } catch(e) {}
        const resp = new Response(bodyStr, {status: code, headers: hdrs});
        p.resolve(resp);
      };
      const origFetch = window.fetch ? window.fetch.bind(window) : null;
      window.fetch = function(input, init){
        let url = '';
        if (typeof input === 'string') url = input;
        else if (input && input.url) url = input.url;
        if (url.indexOf('https://zhaoxi-rank.app.workbuddy.host/.cloud/') === 0 || url.indexOf('/.cloud/') >= 0) {
          const method = (init && init.method) || (typeof input === 'object' && input.method) || 'GET';
          const headers = {};
          const srcH = (init && init.headers) || (typeof input === 'object' && input.headers);
          if (srcH) {
            try { new Headers(srcH).forEach(function(v, k){ headers[k] = v; }); } catch(e) {}
          }
          // 删除浏览器 Origin / Referer，由原生 URLSession 发送（与 Android 原生一致）
          delete headers.origin; delete headers.Origin; delete headers.referer; delete headers.Referer;
          let bodyStr = (init && typeof init.body === 'string') ? init.body : (typeof input === 'object' && typeof input._bodyText === 'string' ? input._bodyText : null);
          return window.ZhaoxiNativeHTTP(method, url, headers, bodyStr).catch(function(err){
            return origFetch ? origFetch(input, init) : Promise.reject(err);
          });
        }
        return origFetch ? origFetch(input, init) : Promise.reject(new Error('fetch unavailable'));
      };
      window.addEventListener('pagehide', function(){
        try { window.webkit.messageHandlers.zxBridge.postMessage({type:'storage', data: JSON.stringify(window.localStorage)}); } catch(e){}
      });
    })();
    """

    final class Coordinator: NSObject, WKScriptMessageHandler, WKNavigationDelegate {
        weak var webView: WKWebView?
        var lastToken: UUID?

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            webView.evaluateJavaScript("JSON.stringify(window.localStorage)") { result, _ in
                ZhaoxiWebViewContainer.saveStorageResult(result)
            }
        }

        func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
            guard let dict = message.body as? [String: Any], let type = dict["type"] as? String else { return }
            if type == "storage", let s = dict["data"] as? String {
                ZhaoxiWebViewContainer.saveStorageResult(s)
                return
            }
            if type == "http" {
                guard let id = dict["id"] as? String, let urlStr = dict["url"] as? String, let url = URL(string: urlStr) else { return }
                let method = (dict["method"] as? String) ?? "GET"
                let headers = (dict["headers"] as? [String: String]) ?? [:]
                let bodyStr = dict["body"] as? String
                var req = URLRequest(url: url, timeoutInterval: 25)
                req.httpMethod = method
                for (k, v) in headers {
                    let lk = k.lowercased()
                    if lk == "origin" || lk == "referer" || lk == "host" || lk == "content-length" { continue }
                    req.setValue(v, forHTTPHeaderField: k)
                }
                if let b = bodyStr { req.httpBody = b.data(using: .utf8) }
                URLSession.shared.dataTask(with: req) { [weak self] data, resp, err in
                    DispatchQueue.main.async {
                        guard let self = self, let web = self.webView else { return }
                        let code = (resp as? HTTPURLResponse)?.statusCode ?? 503
                        let bodyText = data.flatMap { String(data: $0, encoding: .utf8) } ?? (err != nil ? "{\"error\":\"network\",\"message\":\"\\(err!.localizedDescription)\"}" : "{}")
                        var hMap: [String: String] = [:]
                        (resp as? HTTPURLResponse)?.allHeaderFields.forEach { k, v in
                            if let ks = k as? String { hMap[ks] = String(describing: v) }
                        }
                        if let d1 = try? JSONSerialization.data(withJSONObject: [bodyText]), let s1 = String(data: d1, encoding: .utf8),
                           let d2 = try? JSONSerialization.data(withJSONObject: [hMap]), let s2 = String(data: d2, encoding: .utf8) {
                            let arg1 = String(s1.dropFirst().dropLast())
                            let arg2 = String(s2.dropFirst().dropLast())
                            web.evaluateJavaScript("window.__zxHttpDone && window.__zxHttpDone('\(id)', \(code), \(arg1), \(arg2));", completionHandler: nil)
                        }
                    }
                }.resume()
            }
        }
    }
}
