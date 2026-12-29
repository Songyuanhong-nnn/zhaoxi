package zhaoxi.desktop;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** 轻量 HTTP JSON 客户端（JDK 21 HttpClient + org.json）。 */
public final class JsonHttp {
    public static final String ENDPOINT = "https://zhaoxi-rank.app.workbuddy.host";
    public static final String ACCESS_KEY = "wbpk_g9yriTgGrA7Jtb3x2ceIq6_ohio1IeMhkQ46C8obOrVqrSxm8BTEoGX";
    public static final String AUTH = ENDPOINT + "/.cloud/auth";
    public static final String DB = ENDPOINT + "/.cloud/database/rest";

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(java.time.Duration.ofSeconds(12))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public static final class Resp {
        public final int code;
        public final String body;
        public final String headers;
        public Resp(int code, String body, String headers) { this.code = code; this.body = body; this.headers = headers; }
        public boolean ok() { return code >= 200 && code < 300; }
        public JSONObject obj() { return body == null || body.isBlank() ? new JSONObject() : new JSONObject(body); }
        public JSONArray arr() { return body == null || body.isBlank() ? new JSONArray() : new JSONArray(body); }
    }

    public static Resp call(String method, String url, String token, Object body, String... extraHeaders) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(java.time.Duration.ofSeconds(22))
                .header("Accept", "application/json")
                .header("x-wb-webapp-access-key", ACCESS_KEY)
                .header("User-Agent", "Zhaoxi-Desktop-2.15.0");
        if (token != null && !token.isBlank()) b.header("Authorization", "Bearer " + token);
        String content = null;
        if (body != null) content = body instanceof String ? (String) body : body.toString();
        for (int i = 0; i + 1 < extraHeaders.length; i += 2) b.header(extraHeaders[i], extraHeaders[i + 1]);
        if ("POST".equals(method) || "PATCH".equals(method) || "PUT".equals(method)) {
            b.method(method, HttpRequest.BodyPublishers.ofString(content == null ? "{}" : content, StandardCharsets.UTF_8));
            if (content != null) b.header("Content-Type", "application/json; charset=utf-8");
        } else {
            b.method(method, HttpRequest.BodyPublishers.noBody());
        }
        HttpResponse<String> r = CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return new Resp(r.statusCode(), r.body(), r.headers().map().toString());
    }

    public static String enc(String s) { return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8); }

    public static String isoNow() {
        return Instant.now().toString();
    }

    public static long parseIsoMs(String s) {
        if (s == null || s.isBlank()) return 0L;
        try { return Instant.parse(s).toEpochMilli(); } catch (Exception ignored) {}
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            return f.parse(s.substring(0, Math.min(19, s.length()))).getTime();
        } catch (Exception e) { return 0L; }
    }

    public static String errMessage(Resp r) {
        try {
            JSONObject o = new JSONObject(r.body);
            String m = o.optString("error_description", o.optString("message", o.optString("msg", "")));
            if (m.isBlank()) m = o.optString("error", "");
            if (r.code == 401) return "登录已过期或会话失效，请重新登录";
            if (!m.isBlank()) return m;
        } catch (Exception ignored) {}
        return "请求失败（HTTP " + r.code + "）";
    }

    public static Resp get(String url, String token) throws Exception {
        return call("GET", url, token, null);
    }

    public static Object post(String url, String token, Object body) throws Exception {
        return call("POST", url, token, body).body;
    }
}
