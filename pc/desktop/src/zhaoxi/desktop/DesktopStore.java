package zhaoxi.desktop;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** 桌面版本地数据持久化（原子写入 + .bak 备份），JSON 字段与 Android TaskStore 对齐，可直接多端合并同步。 */
public final class DesktopStore {
    public static final String VERSION = "2.17.0";
    public static final File DATA_DIR;
    public static final File DATA_FILE;

    static {
        String osName = System.getProperty("os.name", "").toLowerCase();
        String base;
        if (osName.contains("mac")) base = System.getProperty("user.home") + "/Library/Application Support";
        else base = System.getenv("LOCALAPPDATA");
        DATA_DIR = new File(base != null ? base : System.getProperty("user.home"), "Zhaoxi");
        DATA_DIR.mkdirs();
        DATA_FILE = new File(DATA_DIR, "desktop_data.json");
    }

    private JSONObject root;
    private final Set<Runnable> listeners = new HashSet<>();

    public synchronized void addListener(Runnable r) { listeners.add(r); }
    private void notifyListeners() { for (Runnable r : listeners) { try { r.run(); } catch (Exception ignored) {} } }

    public static String todayIso() { return LocalDate.now().toString(); }
    public static String fmtDay(Date d) { return new java.text.SimpleDateFormat("yyyy-MM-dd").format(d); }

    public static DesktopStore load() {
        DesktopStore s = new DesktopStore();
        s.root = new JSONObject();
        if (DATA_FILE.isFile()) {
            try { s.root = new JSONObject(Files.readString(DATA_FILE.toPath(), StandardCharsets.UTF_8)); }
            catch (Exception ignored) {
                try { s.root = new JSONObject(Files.readString(new File(DATA_DIR, "desktop_data.json.bak").toPath(), StandardCharsets.UTF_8)); }
                catch (Exception ignored2) {}
            }
        }
        s.ensureDefaults();
        return s;
    }

    private void ensureDefaults() {
        if (!root.has("tasks")) root.put("tasks", new JSONArray());
        if (!root.has("diary")) root.put("diary", new JSONArray());
        if (!root.has("checkins")) root.put("checkins", new JSONArray());
        if (!root.has("meta")) root.put("meta", new JSONObject());
        if (!root.has("settings")) root.put("settings", new JSONObject().put("fontDelta", 0).put("dark", false).put("autoSync", true).put("lanHost", false));
        JSONObject meta = root.getJSONObject("meta");
        if (!meta.has("deviceId")) meta.put("deviceId", UUID.randomUUID().toString().replace("-", "").substring(0, 24));
        if (!root.has("session")) root.put("session", new JSONObject());
        // 清理旧版 PC 演示产生的脏字段，保证任务数组结构完整
        JSONArray cleanTasks = new JSONArray();
        JSONArray rawTasks = root.optJSONArray("tasks");
        if (rawTasks != null) for (int i = 0; i < rawTasks.length(); i++) {
            JSONObject o = rawTasks.optJSONObject(i);
            if (o != null && !o.optString("title").isBlank() && !o.optString("date").isBlank()) cleanTasks.put(normalizeTask(o));
        }
        root.put("tasks", cleanTasks);
        JSONArray rawDiary = root.optJSONArray("diary");
        if (rawDiary == null) root.put("diary", new JSONArray());
    }

    public static JSONObject normalizeTask(JSONObject in) {
        long now = System.currentTimeMillis();
        String type = in.optString("type", "TASK");
        if (!Set.of("HOMEWORK", "EXAM", "MEETING", "TRIP", "MEAL", "MOVIE", "FITNESS", "SHOPPING", "MEDICAL", "ANNIVERSARY", "MOVE", "COOK", "PET", "DATE", "COMMUTE", "TASK").contains(type)) type = "TASK";
        return new JSONObject()
                .put("id", in.optString("id").isBlank() ? "pc" + UUID.randomUUID().toString().replace("-", "").substring(0, 16) : in.optString("id"))
                .put("title", in.optString("title", "").trim())
                .put("type", type)
                .put("date", in.optString("date", todayIso()))
                .put("time", in.isNull("time") || in.optString("time").isBlank() ? JSONObject.NULL : in.optString("time"))
                .put("isDeadline", in.optBoolean("isDeadline", false))
                .put("important", in.optBoolean("important", false))
                .put("place", in.optString("place", ""))
                .put("objectName", in.optString("objectName").isBlank() ? JSONObject.NULL : in.optString("objectName"))
                .put("raw", in.optString("raw", in.optString("title", "")))
                .put("rawSegment", in.optString("rawSegment", ""))
                .put("timePhrase", JSONObject.NULL).put("datePhrase", JSONObject.NULL).put("typePhrase", JSONObject.NULL).put("typeReason", JSONObject.NULL)
                .put("confidence", in.optInt("confidence", 100))
                .put("done", in.optBoolean("done", false))
                .put("createdAt", in.optLong("createdAt", now))
                .put("updatedAt", in.optLong("updatedAt", now))
                .put("remindMinutes", in.optInt("remindMinutes", -1))
                .put("note", in.optString("note", ""))
                .put("source", in.optString("source", "pc"))
                .put("explicitDate", in.optBoolean("explicitDate", true))
                .put("attachments", new JSONArray())
                .put("advanceRemindMins", new JSONArray())
                .put("memoryPhoto", "");
    }

    public synchronized void save() {
        try {
            Path tmp = DATA_DIR.toPath().resolve("desktop_data.json.tmp");
            Files.writeString(tmp, root.toString(), StandardCharsets.UTF_8);
            if (DATA_FILE.isFile()) {
                Files.copy(DATA_FILE.toPath(), new File(DATA_DIR, "desktop_data.json.bak").toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            Files.move(tmp, DATA_FILE.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            System.err.println("Save failed: " + e.getMessage());
        }
        notifyListeners();
    }

    public synchronized JSONObject snapshot() { return new JSONObject(root.toString()); }

    public synchronized void addFocusMinutes(int mins) {
        JSONObject st = root.getJSONObject("settings");
        st.put("focusMinutesTotal", st.optInt("focusMinutesTotal", 0) + mins);
        save();
    }

    public synchronized int focusMinutes() { return root.getJSONObject("settings").optInt("focusMinutesTotal", 0); }

    public synchronized void setSetting(String k, Object v) { root.getJSONObject("settings").put(k, v); save(); }

    public synchronized void updateSession(JSONObject s) {
        root.put("session", new JSONObject(s.toString()));
        save();
    }

    public synchronized void updateMeta(JSONObject m) {
        root.put("meta", new JSONObject(m.toString()));
        save();
    }

    public synchronized JSONArray tasks() { return new JSONArray(root.getJSONArray("tasks").toString()); }

    public synchronized void addTask(JSONObject t) {
        root.getJSONArray("tasks").put(normalizeTask(t));
        save();
    }

    public synchronized void updateTask(String id, JSONObject patch) {
        JSONArray arr = root.getJSONArray("tasks");
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            if (o.optString("id").equals(id)) {
                for (String k : patch.keySet()) o.put(k, patch.get(k));
                o.put("updatedAt", System.currentTimeMillis());
            }
        }
        save();
    }

    public synchronized void toggleTask(String id) {
        JSONArray arr = root.getJSONArray("tasks");
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            if (o.optString("id").equals(id)) {
                o.put("done", !o.optBoolean("done"));
                o.put("updatedAt", System.currentTimeMillis());
            }
        }
        save();
    }

    public synchronized void deleteTask(String id) {
        JSONArray arr = root.getJSONArray("tasks");
        JSONArray next = new JSONArray();
        for (int i = 0; i < arr.length(); i++) if (!arr.getJSONObject(i).optString("id").equals(id)) next.put(arr.getJSONObject(i));
        root.put("tasks", next);
        save();
    }

    public synchronized JSONObject getDiary(String date) {
        JSONArray arr = root.getJSONArray("diary");
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && o.optString("date").equals(date)) return new JSONObject(o.toString());
        }
        return new JSONObject().put("date", date).put("text", "").put("mood", "").put("weather", "").put("gratitude", "").put("tags", new JSONArray()).put("photos", new JSONArray()).put("updatedAt", 0L);
    }

    public synchronized void saveDiary(JSONObject d) {
        String date = d.getString("date");
        d.put("updatedAt", System.currentTimeMillis());
        JSONArray arr = root.getJSONArray("diary");
        JSONArray next = new JSONArray();
        for (int i = 0; i < arr.length(); i++) if (!arr.getJSONObject(i).optString("date").equals(date)) next.put(arr.getJSONObject(i));
        next.put(d);
        root.put("diary", next);
        save();
    }

    public synchronized boolean isCheckedIn(String date) {
        JSONArray arr = root.getJSONArray("checkins");
        for (int i = 0; i < arr.length(); i++) if (date.equals(arr.optString(i))) return true;
        return false;
    }

    public synchronized void checkinToday() {
        String t = todayIso();
        if (!isCheckedIn(t)) root.getJSONArray("checkins").put(t);
        save();
    }

    /** 与 Android TaskStore.encode 子集完全一致（tasks 数组 + checkins 数组 + diary 数组），实现手机与电脑双向互通。 */
    public synchronized String encodeSyncPayload() {
        return new JSONObject()
                .put("tasks", new JSONArray(root.getJSONArray("tasks").toString()))
                .put("checkins", new JSONArray(root.getJSONArray("checkins").toString()))
                .put("diary", new JSONArray(root.getJSONArray("diary").toString()))
                .toString();
    }

    public synchronized void mergeRemotePayload(String payloadJson) {
        if (payloadJson == null || payloadJson.isBlank() || payloadJson.equals("{}")) return;
        JSONObject remote;
        try { remote = new JSONObject(payloadJson); } catch (Exception e) { return; }
        JSONArray rt = remote.optJSONArray("tasks");
        JSONArray rd = remote.optJSONArray("diary");
        JSONArray rc = remote.optJSONArray("checkins");

        // 任务：按 id 合并，updatedAt 新者胜，相同则 done 取并集；再按 标题+日期+时间 跨端去重
        Map<String, JSONObject> byId = new LinkedHashMap<>();
        List<JSONObject> all = new ArrayList<>();
        for (JSONArray src : new JSONArray[]{root.getJSONArray("tasks"), rt == null ? new JSONArray() : rt}) {
            for (int i = 0; i < src.length(); i++) if (src.optJSONObject(i) != null) all.add(normalizeTask(src.getJSONObject(i)));
        }
        for (JSONObject t : all) {
            String id = t.optString("id");
            JSONObject prev = byId.get(id);
            if (prev == null) byId.put(id, t);
            else {
                long u1 = t.optLong("updatedAt"), u2 = prev.optLong("updatedAt");
                JSONObject keep = u1 != u2 ? (u1 > u2 ? t : prev) : (t.optBoolean("done") ? t : prev);
                keep.put("done", prev.optBoolean("done") || t.optBoolean("done"));
                byId.put(id, keep);
            }
        }
        Map<String, JSONObject> byKey = new LinkedHashMap<>();
        List<JSONObject> sortedByU = new ArrayList<>(byId.values());
        sortedByU.sort((a, b) -> Long.compare(b.optLong("updatedAt"), a.optLong("updatedAt")));
        for (JSONObject t : sortedByU) {
            String k = t.optString("title").trim() + "|" + t.optString("date") + "|" + t.optString("time");
            JSONObject prev = byKey.get(k);
            if (prev == null) byKey.put(k, t);
            else prev.put("done", prev.optBoolean("done") || t.optBoolean("done"));
        }
        List<JSONObject> finalTasks = new ArrayList<>(byKey.values());
        finalTasks.sort((a, b) -> {
            int c = a.optString("date").compareTo(b.optString("date"));
            if (c != 0) return c;
            return a.optString("time", "99:99").compareTo(b.optString("time", "99:99"));
        });
        JSONArray outT = new JSONArray();
        for (JSONObject t : finalTasks) outT.put(t);
        root.put("tasks", outT);

        // 日记按日期与 updatedAt 合并
        Map<String, JSONObject> dm = new LinkedHashMap<>();
        for (JSONArray src : new JSONArray[]{root.getJSONArray("diary"), rd == null ? new JSONArray() : rd}) {
            for (int i = 0; i < src.length(); i++) {
                JSONObject d = src.optJSONObject(i);
                if (d == null || d.optString("date").isBlank()) continue;
                JSONObject prev = dm.get(d.optString("date"));
                if (prev == null || d.optLong("updatedAt") >= prev.optLong("updatedAt")) dm.put(d.optString("date"), new JSONObject(d.toString()));
            }
        }
        JSONArray outD = new JSONArray();
        for (JSONObject d : dm.values()) outD.put(d);
        root.put("diary", outD);

        Set<String> checks = new TreeSet<>();
        for (int i = 0; i < root.getJSONArray("checkins").length(); i++) checks.add(root.getJSONArray("checkins").optString(i));
        if (rc != null) for (int i = 0; i < rc.length(); i++) checks.add(rc.optString(i));
        JSONArray outC = new JSONArray();
        for (String s : checks) outC.put(s);
        root.put("checkins", outC);
        save();
    }

    public synchronized void mergeTasksAndDiary(JSONArray tasks, JSONArray diary, JSONArray checkins) {
        JSONObject wrap = new JSONObject().put("tasks", tasks).put("diary", diary).put("checkins", checkins);
        mergeRemotePayload(wrap.toString());
    }
}
