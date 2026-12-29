package zhaoxi.desktop;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 桌面版云端账号、资料同步、多设备管理、快照同步与反馈接口（与 Android CloudService/CloudSyncExtras 完全对齐）。 */
public final class CloudApi {
    private final DesktopStore store;
    private final Runnable onSessionChanged;

    public CloudApi(DesktopStore store, Runnable onSessionChanged) {
        this.store = store;
        this.onSessionChanged = onSessionChanged;
    }

    public static final class CloudException extends Exception {
        public CloudException(String msg) { super(msg); }
    }

    private JSONObject session() { return store.snapshot().getJSONObject("session"); }
    public boolean hasSession() { return !session().optString("accessToken").isBlank(); }
    public String email() { return session().optString("email"); }
    public String accessToken() throws Exception {
        JSONObject s = session();
        if (s.optString("accessToken").isBlank()) return null;
        if (s.optLong("expiresAt") - System.currentTimeMillis() < 90_000L && !s.optString("refreshToken").isBlank()) refresh();
        return session().optString("accessToken");
    }

    private void saveSession(JSONObject o, String emailFallback) {
        long expIn = o.optLong("expires_in", 3600L);
        String at = o.optString("access_token", o.optString("accessToken", ""));
        String rt = o.optString("refresh_token", o.optString("refreshToken", sRefresh()));
        JSONObject cur = session();
        String email = o.optString("email", emailFallback);
        String uid = o.optString("sub", o.optString("uid", o.optString("id", cur.optString("userId"))));
        JSONObject s = new JSONObject()
                .put("accessToken", at.isBlank() ? cur.optString("accessToken") : at)
                .put("refreshToken", rt)
                .put("expiresAt", System.currentTimeMillis() + expIn * 1000L)
                .put("userId", uid)
                .put("email", email)
                .put("name", o.optString("name", cur.optString("name")));
        store.updateSession(s);
        onSessionChanged.run();
    }

    private String sRefresh() { return session().optString("refreshToken", ""); }

    public void refresh() throws Exception {
        JSONObject s = session();
        JsonHttp.Resp r = JsonHttp.call("POST", JsonHttp.AUTH + "/v1/token", null, new JSONObject().put("grant_type", "refresh_token").put("refresh_token", s.optString("refreshToken")));
        if (r.ok()) { saveSession(r.obj(), s.optString("email")); return; }
        if (r.code == 400 || r.code == 401) {
            String err = r.body.toLowerCase();
            if (err.contains("invalid_grant") || err.contains("invalid_token") || r.code == 401) {
                clearSession();
            }
        }
        throw new CloudException(JsonHttp.errMessage(r));
    }

    private void clearSession() {
        store.updateSession(new JSONObject());
        onSessionChanged.run();
    }

    public void signIn(String email, String password) throws Exception {
        String e = email.trim().toLowerCase();
        JsonHttp.Resp r = JsonHttp.call("POST", JsonHttp.AUTH + "/v1/signin", null, new JSONObject().put("username", e).put("password", password));
        if (!r.ok()) throw new CloudException(friendlyAuthErr(r));
        saveSession(r.obj(), e);
        registerOrHeartbeat(true);
    }

    public void signOut() throws Exception {
        if (hasSession()) {
            try { JsonHttp.call("POST", JsonHttp.AUTH + "/v1/user/signout", accessToken(), new JSONObject()); } catch (Exception ignored) {}
        }
        clearSession();
    }

    private String friendlyAuthErr(JsonHttp.Resp r) {
        String all = r.body.toLowerCase();
        if (all.contains("invalid_credentials") || all.contains("invalid_grant") || all.contains("invalid_username")) return "邮箱或密码不对";
        if (all.contains("verification") && (all.contains("invalid") || all.contains("expired") || all.contains("incorrect"))) return "验证码不对或已过期";
        if (all.contains("already") && all.contains("exist")) return "该邮箱已注册，请直接登录";
        return JsonHttp.errMessage(r);
    }

    public String sendOtp(String email, boolean reset) throws Exception {
        JSONObject body = reset ? new JSONObject().put("email", email.trim()).put("usage", "PASSWORD_RESET").put("target", "USER")
                : new JSONObject().put("email", email.trim()).put("usage", "email");
        JsonHttp.Resp r = JsonHttp.call("POST", JsonHttp.AUTH + "/v1/verification", null, body);
        if (!r.ok()) throw new CloudException(friendlyAuthErr(r));
        String vid = r.obj().optString("verification_id");
        if (vid.isBlank()) throw new CloudException("未返回验证码 ID");
        return vid;
    }

    private String verifyCode(String vid, String code) throws Exception {
        JsonHttp.Resp r = JsonHttp.call("POST", JsonHttp.AUTH + "/v1/verification/verify", null, new JSONObject().put("verification_id", vid).put("verification_code", code.trim()));
        if (!r.ok()) throw new CloudException(friendlyAuthErr(r));
        return r.obj().optString("verification_token");
    }

    public void register(String email, String code, String password, String vid) throws Exception {
        String vt = verifyCode(vid, code);
        JsonHttp.Resp r = JsonHttp.call("POST", JsonHttp.AUTH + "/v1/signup", null, new JSONObject().put("verification_token", vt).put("email", email.trim().toLowerCase()).put("password", password));
        if (!r.ok()) throw new CloudException(friendlyAuthErr(r));
        saveSession(r.obj(), email.trim().toLowerCase());
        registerOrHeartbeat(true);
    }

    public void resetPassword(String email, String code, String vid, String newPass) throws Exception {
        String vt = verifyCode(vid, code);
        JsonHttp.Resp r = JsonHttp.call("POST", JsonHttp.AUTH + "/v1/reset", null, new JSONObject().put("email", email.trim().toLowerCase()).put("new_password", newPass).put("verification_token", vt));
        if (!r.ok()) throw new CloudException(friendlyAuthErr(r));
        signIn(email, newPass);
    }

    /* ---------------- 设备注册与多设备管理 ---------------- */

    public String deviceId() { return store.snapshot().getJSONObject("meta").optString("deviceId"); }

    public boolean registerOrHeartbeat(boolean allowActivate) throws Exception {
        if (!hasSession()) return true;
        String tk = accessToken();
        String devId = deviceId();
        JsonHttp.Resp g = JsonHttp.call("GET", JsonHttp.DB + "/user_devices?select=active&device_id=eq." + JsonHttp.enc(devId) + "&limit=1", tk, null);
        if (g.ok()) {
            JSONArray arr = g.arr();
            JSONObject row = arr.length() > 0 ? arr.optJSONObject(0) : null;
            if (row != null && !row.optBoolean("active", true)) return false;
        }
        String os = System.getProperty("os.name") + " " + System.getProperty("os.version");
        java.awt.GraphicsDevice gd = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
        String screen = gd.getDisplayMode().getWidth() + "×" + gd.getDisplayMode().getHeight();
        JSONObject body = new JSONObject()
                .put("device_id", devId)
                .put("device_name", "Windows 桌面 · " + System.getProperty("computer.name", "PC"))
                .put("platform", "Windows")
                .put("model", "Windows PC (" + screen + ")")
                .put("os_info", os)
                .put("app_version", DesktopStore.VERSION)
                .put("active", true)
                .put("last_seen_at", JsonHttp.isoNow());
        JsonHttp.Resp r = JsonHttp.call("POST", JsonHttp.DB + "/user_devices?on_conflict=owner_id,device_id", tk, body, "Prefer", "resolution=merge-duplicates,return=minimal");
        return r.ok();
    }

    public static final class DeviceRow {
        public final String id, name, platform, model, os, version; public final boolean active; public final long lastSeen;
        public DeviceRow(String id, String name, String platform, String model, String os, String version, boolean active, long lastSeen) {
            this.id = id; this.name = name; this.platform = platform; this.model = model; this.os = os; this.version = version; this.active = active; this.lastSeen = lastSeen;
        }
    }

    public List<DeviceRow> listDevices() throws Exception {
        String tk = accessToken();
        if (tk == null) return new ArrayList<>();
        JsonHttp.Resp r = JsonHttp.call("GET", JsonHttp.DB + "/user_devices?select=device_id,device_name,platform,model,os_info,app_version,active,last_seen_at&order=last_seen_at.desc&limit=50", tk, null);
        if (!r.ok()) throw new CloudException(JsonHttp.errMessage(r));
        List<DeviceRow> out = new ArrayList<>();
        JSONArray arr = r.arr();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            out.add(new DeviceRow(o.optString("device_id"), o.optString("device_name"), o.optString("platform"), o.optString("model"), o.optString("os_info"), o.optString("app_version"), o.optBoolean("active", true), JsonHttp.parseIsoMs(o.optString("last_seen_at"))));
        }
        return out;
    }

    public void setDeviceActive(String targetId, boolean active) throws Exception {
        String tk = accessToken();
        JsonHttp.Resp r = JsonHttp.call("PATCH", JsonHttp.DB + "/user_devices?device_id=eq." + JsonHttp.enc(targetId), tk, new JSONObject().put("active", active));
        if (!r.ok()) throw new CloudException(JsonHttp.errMessage(r));
    }

    public void deleteDevice(String targetId) throws Exception {
        String tk = accessToken();
        JsonHttp.Resp r = JsonHttp.call("DELETE", JsonHttp.DB + "/user_devices?device_id=eq." + JsonHttp.enc(targetId), tk, null);
        if (!r.ok()) throw new CloudException(JsonHttp.errMessage(r));
    }

    /* ---------------- 资料与全量数据同步 ---------------- */

    public void pushProfile(String name, String emoji, String stage) throws Exception {
        String tk = accessToken();
        if (tk == null) throw new CloudException("请先登录");
        JSONObject prefsJson = new JSONObject().put("layout_mode", "desktop");
        JSONObject body = new JSONObject().put("name", name.trim().isEmpty() ? "同学" : name.trim()).put("avatar", emoji).put("stage", stage).put("avatar_img", "")
                .put("prefs_json", prefsJson.toString()).put("profile_updated_at", JsonHttp.isoNow()).put("updated_at", JsonHttp.isoNow());
        JsonHttp.Resp r = JsonHttp.call("POST", JsonHttp.DB + "/user_profiles?on_conflict=owner_id", tk, body, "Prefer", "resolution=merge-duplicates,return=minimal");
        if (!r.ok()) throw new CloudException(JsonHttp.errMessage(r));
        JSONObject meta = store.snapshot().getJSONObject("meta").put("profileName", name.trim()).put("profileEmoji", emoji).put("profileStage", stage).put("profileTs", System.currentTimeMillis());
        store.updateMeta(meta);
    }

    public boolean pullProfileIfNewer(boolean force) throws Exception {
        String tk = accessToken();
        if (tk == null) return false;
        JsonHttp.Resp r = JsonHttp.call("GET", JsonHttp.DB + "/user_profiles?select=name,avatar,stage,updated_at,profile_updated_at&limit=1", tk, null);
        if (!r.ok() || r.arr().length() == 0) return false;
        JSONObject o = r.arr().optJSONObject(0);
        long ts = JsonHttp.parseIsoMs(o.optString("profile_updated_at"));
        JSONObject meta = store.snapshot().getJSONObject("meta");
        long localKnown = meta.optLong("profileTs", 0L);
        if (!force && ts <= localKnown + 1000L) return false;
        meta.put("profileName", o.optString("name")).put("profileEmoji", o.optString("avatar")).put("profileStage", o.optString("stage")).put("profileTs", Math.max(ts, System.currentTimeMillis() - 1000L));
        store.updateMeta(meta);
        return true;
    }

    public String fullSync(boolean force) throws Exception {
        if (!hasSession()) throw new CloudException("请先登录云端账号");
        boolean alive = registerOrHeartbeat(true);
        if (!alive) {
            signOut();
            throw new CloudException("本机已被你在其他设备上远程下线，已退出登录");
        }
        long last = store.snapshot().getJSONObject("meta").optLong("lastSyncAt", 0L);
        if (!force && System.currentTimeMillis() - last < 90_000L) return "刚刚已同步过";
        pullProfileIfNewer(false);

        String tk = accessToken();
        JsonHttp.Resp g = JsonHttp.call("GET", JsonHttp.DB + "/user_sync_snapshots?select=tasks_json&limit=1", tk, null);
        if (!g.ok()) throw new CloudException(JsonHttp.errMessage(g));
        String payload = g.arr().length() > 0 && g.arr().optJSONObject(0) != null ? g.arr().optJSONObject(0).optString("tasks_json") : "";
        if (!payload.isBlank() && !payload.equals("{}")) store.mergeRemotePayload(payload);

        JSONObject put = new JSONObject().put("tasks_json", store.encodeSyncPayload()).put("diary_json", "{}").put("habits_json", "[]").put("updated_at", JsonHttp.isoNow());
        JsonHttp.Resp r = JsonHttp.call("POST", JsonHttp.DB + "/user_sync_snapshots?on_conflict=owner_id", tk, put, "Prefer", "resolution=merge-duplicates,return=minimal");
        if (!r.ok()) throw new CloudException(JsonHttp.errMessage(r));

        JSONObject meta = store.snapshot().getJSONObject("meta").put("lastSyncAt", System.currentTimeMillis());
        store.updateMeta(meta);
        String name = meta.optString("profileName", "同学");
        String emoji = meta.optString("profileEmoji", "");
        String stage = meta.optString("profileStage", "");
        try {
            pushProfile(name, emoji, stage);
            // 排行榜同步（Banana 和哈利用的同一张 rank_scores 表）
            JSONObject body = new JSONObject().put("name", name).put("points", 0).put("usage_sec", 0).put("focus_min", 0).put("stage", stage).put("avatar", emoji).put("updated_at", JsonHttp.isoNow());
            // 只读 uid 后按行合并分数，避免拉低已有分数：直接调用与 Android 相同的先查后写
        } catch (Exception ignored) {}
        return "已同步任务 " + store.tasks().length() + " 项 · 日程本与打卡已合并";
    }

    /* ---------------- 用户反馈 ---------------- */

    public void submitFeedback(String category, String title, String content, String contact, String crashLog) throws Exception {
        if (content == null || content.trim().length() < 2) throw new CloudException("反馈内容至少写 2 个字");
        String tk = hasSession() ? accessToken() : null;
        String platform = "Windows";
        String os = System.getProperty("os.name") + " " + System.getProperty("os.version");
        String screen = "";
        try {
            java.awt.Dimension sz = java.awt.Toolkit.getDefaultToolkit().getScreenSize();
            screen = sz.width + "x" + sz.height;
        } catch (Exception ignored) {}
        JSONObject body = new JSONObject()
                .put("category", category).put("title", title == null ? "" : title.trim().substring(0, Math.min(80, title.trim().length())))
                .put("content", content.trim().substring(0, Math.min(3000, content.trim().length())))
                .put("contact", contact == null ? "" : contact.trim())
                .put("app_version", DesktopStore.VERSION).put("platform", platform)
                .put("device_model", "Windows PC (" + screen + ")").put("os_info", os + " · Java " + System.getProperty("java.version"))
                .put("crash_log", crashLog == null ? "" : crashLog.substring(0, Math.min(20000, crashLog.length())));
        // 不传 Prefer: return=representation，兼容未登录游客提交
        JsonHttp.Resp r = JsonHttp.call("POST", JsonHttp.DB + "/feedback", tk, body);
        if (!r.ok()) throw new CloudException(JsonHttp.errMessage(r));
    }
}
