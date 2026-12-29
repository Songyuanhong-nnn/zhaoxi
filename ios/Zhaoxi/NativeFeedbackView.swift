import SwiftUI

/// 原生 SwiftUI 用户反馈页：通过 WorkBuddy 云服务 feedback 表插入数据（未登录亦可提交）。
struct NativeFeedbackView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var category = "bug"
    @State private var title = ""
    @State private var content = ""
    @State private var contact = ""
    @State private var busy = false
    @State private var message = ""

    private let endpoint = URL(string: "https://zhaoxi-rank.app.workbuddy.host/.cloud/database/rest/feedback")!
    private let publishableKey = "wbpk_g9yriTgGrA7Jtb3x2ceIq6_ohio1IeMhkQ46C8obOrVqrSxm8BTEoGX"

    var body: some View {
        NavigationStack {
            Form {
                Section("反馈类型") {
                    Picker("类型", selection: $category) {
                        Text("Bug / 闪退").tag("bug")
                        Text("功能推荐").tag("feature")
                        Text("体验优化").tag("experience")
                    }
                    .pickerStyle(.segmented)
                    .labelsHidden()
                }
                Section("具体内容") {
                    TextField("一句话标题（选填）", text: $title)
                    TextField("请描述问题现象或功能建议…", text: $content, axis: .vertical)
                        .lineLimit(5...10)
                    TextField("联系方式（选填）", text: $contact)
                }
                Section {
                    LabeledContent("设备", value: UIDevice.current.localizedModel)
                    LabeledContent("系统", value: "\(UIDevice.current.systemName) \(UIDevice.current.systemVersion)")
                    LabeledContent("App", value: "v2.15.0")
                }
                if !message.isEmpty {
                    Section { Text(message).foregroundStyle(message.hasPrefix("提交成功") ? .green : .red) }
                }
            }
            .navigationTitle("问题反馈与建议")
            .toolbar {
                ToolbarItem(placement: .topBarLeading) { Button("关闭") { dismiss() } }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("提交") { submit() }.disabled(busy || content.trimmingCharacters(in: .whitespacesAndNewlines).count < 2)
                }
            }
        }
    }

    private func submit() {
        busy = true
        message = "正在上传到云端…"
        var req = URLRequest(url: endpoint)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue("application/json", forHTTPHeaderField: "Accept")
        req.setValue(publishableKey, forHTTPHeaderField: "x-wb-webapp-access-key")
        // 不设置 Prefer: return=representation（访客无 SELECT 权限，return=minimal 即可）
        let body: [String: Any] = [
            "category": category,
            "title": String(title.prefix(80)),
            "content": String(content.trimmingCharacters(in: .whitespacesAndNewlines).prefix(3000)),
            "contact": String(contact.prefix(120)),
            "app_version": "2.15.0",
            "platform": UIDevice.current.userInterfaceIdiom == .pad ? "iPadOS" : "iOS",
            "device_model": UIDevice.current.model,
            "os_info": "\(UIDevice.current.systemName) \(UIDevice.current.systemVersion)",
            "crash_log": ""
        ]
        req.httpBody = try? JSONSerialization.data(withJSONObject: body)
        URLSession.shared.dataTask(with: req) { _, resp, err in
            DispatchQueue.main.async {
                busy = false
                let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
                if err == nil && (200..<300).contains(code) {
                    message = "提交成功！已写入云端反馈数据库。"
                    content = ""; title = ""
                } else {
                    message = "提交失败（HTTP \(code)），请检查网络后重试"
                }
            }
        }.resume()
    }
}
