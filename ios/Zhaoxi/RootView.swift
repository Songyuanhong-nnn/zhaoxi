import SwiftUI
import WebKit
import Darwin

struct RootView: View {
    var body: some View {
        TabView {
            MainZhaoxiTab()
                .tabItem {
                    Label("朝夕", systemImage: "checkmark.circle")
                }
            LanToolsView()
                .tabItem {
                    Label("跨端工具", systemImage: "wrench.and.screwdriver")
                }
        }
        .accentColor(Color(red: 47/255, green: 143/255, blue: 131/255))
    }
}

private struct MainZhaoxiTab: View {
    @State private var reloadToken = UUID()
    @State private var showFeedback = false

    var body: some View {
        ZStack(alignment: .topTrailing) {
            ZhaoxiWebViewContainer(reloadToken: $reloadToken)
                .ignoresSafeArea(edges: .bottom)
                .background(Color(red: 247/255, green: 244/255, blue: 236/255))

            Menu {
                Button("用户反馈与功能建议") { showFeedback = true }
                Button("刷新页面") { reloadToken = UUID() }
            } label: {
                Image(systemName: "ellipsis.circle.fill")
                    .font(.system(size: 18, weight: .semibold))
                    .foregroundStyle(.secondary.opacity(0.75))
                    .padding(8)
                    .background(.ultraThinMaterial, in: Circle())
            }
            .padding(.top, 4)
            .padding(.trailing, 8)
        }
        .sheet(isPresented: $showFeedback) {
            NativeFeedbackView()
        }
    }
}

/// 跨端工具（PC / MacBook / iPhone 共用同一套手机局域网工具门户）：
/// 内嵌 WKWebView 加载 Android 手机工具广播 http://<IP>:8765/tools，支持无损音视频剪辑与附近电量拓扑。
struct LanToolsView: View {
    @AppStorage("zx_lan_tool_host") private var savedHost: String = ""
    @State private var draftHost: String = ""
    @State private var connectedURL: URL? = nil
    @State private var reloadID: Int = 0
    @State private var searching: Bool = false
    @State private var statusText: String = ""

    var body: some View {
        NavigationView {
            VStack(spacing: 0) {
                if let url = connectedURL {
                    HStack(spacing: 8) {
                        Button(action: { connectedURL = nil; draftHost = savedHost }) {
                            Label("换地址", systemImage: "chevron.left")
                                .font(.system(size: 13, weight: .semibold))
                        }
                        Spacer()
                        Text(url.host ?? "")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundColor(.secondary)
                            .lineLimit(1)
                        Button(action: { reloadID += 1 }) {
                            Image(systemName: "arrow.clockwise")
                        }
                        Button(action: { UIApplication.shared.open(url) }) {
                            Image(systemName: "safari")
                        }
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .background(Color(red: 247/255, green: 244/255, blue: 236/255))

                    LanWebView(url: url, reloadID: reloadID)
                        .edgesIgnoringSafeArea(.bottom)
                } else {
                    ScrollView {
                        VStack(alignment: .leading, spacing: 16) {
                            Text("📡 连接手机上的工具集广播")
                                .font(.system(size: 21, weight: .bold))
                            Text("不用装任何东西到对方电脑：只需让手机在「我的 → 音视频工具 → 工具广播 Beta」开启广播，并让本 iPhone 与手机连同一个 Wi-Fi 或手机热点，输入手机的 IP 和端口就能直接用浏览器级工具站无损剪辑音视频、查看附近电量。")
                                .font(.system(size: 13))
                                .foregroundColor(.secondary)
                                .lineSpacing(4)

                            VStack(alignment: .leading, spacing: 8) {
                                Text("手机工具站地址（IP 或 IP:端口）")
                                    .font(.system(size: 12, weight: .semibold))
                                TextField("例如 192.168.1.8:8765", text: $draftHost)
                                    .keyboardType(.URL)
                                    .textInputAutocapitalization(.never)
                                    .autocorrectionDisabled(true)
                                    .padding(12)
                                    .background(Color(.secondarySystemBackground))
                                    .cornerRadius(12)
                            }

                            Button(action: connectManual) {
                                Text("连接工具集（无损剪辑 / 电量拓扑）")
                                    .font(.system(size: 15, weight: .bold))
                                    .foregroundColor(Color(red: 221/255, green: 242/255, blue: 107/255))
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 14)
                                    .background(Color(red: 20/255, green: 47/255, blue: 43/255))
                                    .cornerRadius(14)
                            }

                            Button(action: autoDiscover) {
                                HStack {
                                    if searching { ProgressView().padding(.trailing, 6) }
                                    Text(searching ? "正在同一网络下查找手机工具站…" : "🔍 自动查找同一 Wi-Fi 下的手机工具站")
                                        .font(.system(size: 14, weight: .semibold))
                                }
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(Color(red: 47/255, green: 143/255, blue: 131/255).opacity(0.12))
                                .foregroundColor(Color(red: 47/255, green: 143/255, blue: 131/255))
                                .cornerRadius(12)
                            }
                            .disabled(searching)

                            if !statusText.isEmpty {
                                Text(statusText)
                                    .font(.system(size: 12))
                                    .foregroundColor(.secondary)
                            }

                            VStack(alignment: .leading, spacing: 8) {
                                Text("📱 也可以把本页变成桌面图标")
                                    .font(.system(size: 14, weight: .bold))
                                Text("连接成功后点右上角 Safari 图标在 Safari 中打开 → 底部分享 →「添加到主屏幕」，以后在 iPhone 桌面点图标就能直接用，不必先打开 App。")
                                    .font(.system(size: 12))
                                    .foregroundColor(.secondary)
                                    .lineSpacing(3)
                            }
                            .padding(14)
                            .background(Color(red: 224/255, green: 245/255, blue: 238/255))
                            .cornerRadius(14)
                        }
                        .padding(18)
                    }
                    .onAppear {
                        if draftHost.isEmpty { draftHost = savedHost }
                    }
                }
            }
            .navigationTitle("跨端工具")
            .navigationBarTitleDisplayMode(.inline)
        }
    }

    private func normalizeHost(_ raw: String) -> String {
        var s = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        s = s.replacingOccurrences(of: "http://", with: "").replacingOccurrences(of: "https://", with: "")
        s = s.components(separatedBy: "/").first ?? s
        if !s.contains(":") { s += ":8765" }
        return s
    }

    private func connectManual() {
        guard !draftHost.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            statusText = "请先输入手机「工具广播」页面显示的 IP 地址"
            return
        }
        let h = normalizeHost(draftHost)
        savedHost = h
        statusText = ""
        connectedURL = URL(string: "http://\(h)/tools")
    }

    private func localWiFiPrefix() -> String? {
        var ifaddr: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&ifaddr) == 0, let first = ifaddr else { return nil }
        defer { freeifaddrs(ifaddr) }
        var ptr: UnsafeMutablePointer<ifaddrs>? = first
        while let cur = ptr {
            let name = String(cString: cur.pointee.ifa_name)
            let family = cur.pointee.ifa_addr.pointee.sa_family
            if name == "en0" && family == UInt8(AF_INET) {
                var addr = cur.pointee.ifa_addr.pointee
                var hostname = [CChar](repeating: 0, count: Int(NI_MAXHOST))
                if getnameinfo(&addr, socklen_t(MemoryLayout<sockaddr_in>.size), &hostname, socklen_t(hostname.count), nil, 0, NI_NUMERICHOST) == 0 {
                    let ip = String(cString: hostname)
                    let parts = ip.components(separatedBy: ".")
                    if parts.count == 4 && parts[0] != "127" { return parts[0...2].joined(separator: ".") }
                }
            }
            ptr = cur.pointee.ifa_next
        }
        return nil
    }

    private func autoDiscover() {
        guard !searching else { return }
        searching = true
        statusText = "正在扫描 Wi-Fi 网段…（首次使用请允许「查找并连接到本地网络上的设备」）"
        guard let prefix = localWiFiPrefix() else {
            searching = false
            statusText = "未读取到本机 Wi-Fi IP，请确认已连接 Wi-Fi（蓝牙热点请手动填对方显示的 IP）。"
            return
        }
        var candidates: [String] = ["\(prefix).1:8765"]
        if let cached = savedHost.components(separatedBy: ":").first, cached.hasPrefix(prefix) {
            candidates.insert("\(cached):8765", at: 0)
        }
        for i in 2...254 { candidates.append("\(prefix).\(i):8765") }

        let cfg = URLSessionConfiguration.ephemeral
        cfg.timeoutIntervalForRequest = 1.6
        cfg.timeoutIntervalForResource = 2.0
        cfg.waitsForConnectivity = false
        let session = URLSession(configuration: cfg)

        func scanBatch(start: Int) {
            guard searching else { return }
            if start >= candidates.count {
                DispatchQueue.main.async {
                    self.searching = false
                    self.statusText = "未自动搜到开放 8765 端口的手机：请确认手机已开启「工具广播 Beta」，或手动输入手机上显示的 IP:端口。"
                }
                return
            }
            let batch = Array(candidates[start..<min(start + 32, candidates.count)])
            let group = DispatchGroup()
            let lock = NSLock()
            var found: String? = nil
            for hp in batch {
                group.enter()
                guard let url = URL(string: "http://\(hp)/api/ping") else { group.leave(); continue }
                session.dataTask(with: url) { data, resp, _ in
                    defer { group.leave() }
                    guard let http = resp as? HTTPURLResponse, http.statusCode == 200,
                          let data = data, let s = String(data: data, encoding: .utf8), s.contains("\"ok\"") else { return }
                    lock.lock()
                    if found == nil { found = hp }
                    lock.unlock()
                }.resume()
            }
            group.notify(queue: .global()) {
                if let hit = found {
                    DispatchQueue.main.async {
                        self.searching = false
                        self.savedHost = hit
                        self.draftHost = hit
                        self.statusText = ""
                        self.connectedURL = URL(string: "http://\(hit)/tools")
                    }
                } else {
                    scanBatch(start: start + 32)
                }
            }
        }
        scanBatch(start: 0)
    }
}

struct LanWebView: UIViewRepresentable {
    let url: URL
    let reloadID: Int

    func makeUIView(context: Context) -> WKWebView {
        let cfg = WKWebViewConfiguration()
        cfg.defaultWebpagePreferences.allowsContentJavaScript = true
        let wv = WKWebView(frame: .zero, configuration: cfg)
        wv.allowsBackForwardNavigationGestures = true
        wv.scrollView.contentInsetAdjustmentBehavior = .automatic
        wv.load(URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 20))
        return wv
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {
        if context.coordinator.lastReload != reloadID {
            context.coordinator.lastReload = reloadID
            uiView.load(URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 20))
        }
    }

    func makeCoordinator() -> Coordinator { Coordinator() }

    final class Coordinator {
        var lastReload: Int = 0
    }
}
