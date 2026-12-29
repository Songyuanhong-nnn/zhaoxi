import SwiftUI

@main
struct ZhaoxiApp: App {
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            RootView()
        }
        .onChange(of: scenePhase) { phase in
            if phase == .background {
                NotificationCenter.default.post(name: .zxFlushLocalStorage, object: nil)
            }
        }
    }
}

extension Notification.Name {
    static let zxFlushLocalStorage = Notification.Name("zxFlushLocalStorage")
}
