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

# PDFBox-Android：原生 PDF 文本层读取（排除加密用的 BouncyCastle）
-dontwarn org.bouncycastle.**
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-keep class com.tom_roush.pdfbox.pdmodel.font.** { *; }
-keep class com.tom_roush.pdfbox.cos.** { *; }

# JavaMail Android（IMAP 正文只读拉取）
-keep class javax.mail.** { *; }
-keep class com.sun.mail.** { *; }
-dontwarn javax.mail.**
-dontwarn com.sun.mail.**
-dontwarn javax.activation.**
-dontwarn com.sun.activation.**
