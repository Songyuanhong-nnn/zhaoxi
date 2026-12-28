-keep class com.zhaoxi.app.data.** { *; }
-keep class com.zhaoxi.app.parser.** { *; }
-keep class com.zhaoxi.app.notify.** { *; }
-keep class com.zhaoxi.app.widget.** { *; }
-keep class com.zhaoxi.app.state.** { *; }
-keep class com.zhaoxi.app.MainActivity { *; }

# v2.11：进一步混淆（反编译可读性更低）。保留 Compose / Kotlin 运行所需默认规则，其余类名压缩到单包。
-repackageclasses 'o'
-allowaccessmodification
-optimizationpasses 5
