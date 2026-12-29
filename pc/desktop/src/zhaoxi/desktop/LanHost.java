package zhaoxi.desktop;

import com.sun.net.httpserver.HttpServer;

import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;

/** 局域网「一起专注」轻量同服心跳接口（保留旧 PC 启动器的同服能力，供同一 WiFi 设备加入）。 */
public final class LanHost {
    private HttpServer server;
    private int port = -1;

    public int start() {
        if (server != null) return port;
        try {
            for (int p = 8765; p < 8785; p++) {
                try {
                    server = HttpServer.create(new InetSocketAddress("0.0.0.0", p), 0);
                    port = p;
                    break;
                } catch (Exception ignored) {}
            }
            if (server == null) return -1;
            server.createContext("/api/ping", ex -> reply(ex, "{\"ok\":true,\"app\":\"zhaoxi-pc-desktop\",\"version\":\"2.15.0\"}"));
            server.createContext("/state", ex -> reply(ex, "{\"name\":\"朝夕桌面主机\",\"focusing\":false,\"participants\":[],\"avatars\":[]}"));
            server.setExecutor(null);
            server.start();
            return port;
        } catch (Exception e) { return -1; }
    }

    private void reply(com.sun.net.httpserver.HttpExchange ex, String json) throws java.io.IOException {
        byte[] b = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        ex.sendResponseHeaders(200, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }

    public void stop() { if (server != null) { server.stop(0); server = null; port = -1; } }

    public String address() {
        if (port <= 0) return "未开启";
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                Enumeration<java.net.InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    java.net.InetAddress a = addrs.nextElement();
                    if (!a.isLoopbackAddress() && a.getHostAddress().indexOf('.') > 0) return "http://" + a.getHostAddress() + ":" + port;
                }
            }
        } catch (Exception ignored) {}
        return "http://127.0.0.1:" + port;
    }
}
