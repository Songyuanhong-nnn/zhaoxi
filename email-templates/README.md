# 朝夕验证码邮件模板（品牌化）

WorkBuddy 云服务的邮箱验证码默认从平台发信（主题「邮箱验证码」、发件人 `cloudbase_noreply@tencent.com`）。
该发信配置与模板属于 **WorkBuddy 运营后台（受信管理面）**，App 端与自动化脚本无法直接修改，需要在 WorkBuddy 中手动粘贴一次。

## 启用步骤（约 1 分钟）

1. 打开 WorkBuddy → 该应用（朝夕账号与排行，`wbapp_g9yriTgGrA7Jtb3x2ceIq6`）→「云服务」→「认证 / Auth」→「邮箱」。
2. 模板模式选择 **自定义（custom）**。
3. 依次粘贴本目录两个文件的内容：
   - 中文模板（注册 / 登录）：`zhaoxi-zh.html`
   - 英文模板（注册 / 登录）：`zhaoxi-en.html`
   - 如后台另有「默认模板（default）」字段，也一并粘贴对应文件。
4. 保存。此后验证码邮件将使用朝夕的米白 / 墨绿 / 青柠品牌样式与文案，仍保留必需的 `{{.VerificationCode}}` 变量。
5. 发信地址若想从 `cloudbase_noreply@tencent.com` 换成自定义域名，需要在同一卡片里切到自定义 SMTP（需自备邮箱 SMTP 授权码），当前保持平台发信即可。

> 说明：模板变量必须保留 `{{.VerificationCode}}`，否则后台会拒绝保存。
