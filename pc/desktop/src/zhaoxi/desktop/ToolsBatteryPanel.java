package zhaoxi.desktop;

import org.json.JSONArray;
import org.json.JSONObject;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.Desktop;
import java.io.*;
import java.net.*;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 桌面「跨端工具与电量」页：
 * 1. 一键在浏览器打开手机广播的工具集（无损音视频剪辑 Beta），本机只需输入手机 IP:端口；
 * 2. 本机电量按 BatteryLink LAN 协议（UDP 9876，magic=BLNK）广播给同一 Wi-Fi/热点的手机，并回应 query；
 *    电池读取兼容 Windows（PowerShell CIM）、macOS（pmset）与 Linux（sysfs power_supply），无内置电池的台式机作为纯查看端；
 * 3. 同步接收局域网其他设备（手机 BatteryLink / 朝夕 / 其他电脑）的电量广播并实时显示在表格中。
 */
public final class ToolsBatteryPanel extends JPanel implements Pages.Refreshable {
    private final DesktopStore store;
    private final Pages.Banner banner;
    private final JTextField addrField;
    private final JLabel toolsStatus = Theme.label("未连接手机工具服务", Font.PLAIN, 12, Theme.soft());
    private final JLabel selfBatLabel = Theme.label("", Font.BOLD, 13, Theme.TEAL);
    private final Theme.PillButton toggleBatBtn = new Theme.PillButton("开启本机电量广播", Theme.TEAL, Color.WHITE);

    private static final class PeerRow {
        String id, name, model, os;
        int bat, type;
        boolean chg;
        long lastSeen;
    }

    private final Map<String, PeerRow> peers = new ConcurrentHashMap<>();
    private final DefaultTableModel model;
    private final JTable table;
    private final AtomicBoolean lanRunning = new AtomicBoolean(false);
    private DatagramSocket udpSocket;
    private Thread lanThread, beatThread;
    private String nodeId;
    private volatile String cachedAlias = null;
    private long lastBatReadAt = 0L;
    private int cachedBat = -1;
    private boolean cachedChg = false;

    public ToolsBatteryPanel(DesktopStore store, Pages.Banner banner) {
        super(new BorderLayout(0, 14));
        this.store = store;
        this.banner = banner;
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));

        // ---------------- 上方卡片：连接手机工具集 ----------------
        Theme.Card toolsCard = new Theme.Card(new BorderLayout(12, 10));
        JPanel toolsTop = new JPanel(new BorderLayout(8, 6));
        toolsTop.setOpaque(false);
        toolsTop.add(Theme.label("📡 手机工具集广播（Beta）· 无损音视频剪辑", Font.BOLD, 17, Theme.ink()), BorderLayout.NORTH);
        JLabel intro = Theme.label("在手机「我的 → 小工具 → 音视频工具 → 工具广播 Beta」开启广播后，填入手机的地址即可在这里用电脑调用手机处理音视频。", Font.PLAIN, 12, Theme.soft());
        toolsTop.add(intro, BorderLayout.CENTER);
        toolsCard.add(toolsTop, BorderLayout.NORTH);

        String savedAddr = store.snapshot().getJSONObject("settings").optString("phoneToolsAddr", "");
        addrField = new JTextField(savedAddr.isBlank() ? "192.168.1.100:8765" : savedAddr);
        addrField.setFont(Theme.font(Font.PLAIN, 14));

        JPanel addrRow = new JPanel(new BorderLayout(10, 0));
        addrRow.setOpaque(false);
        addrRow.add(Theme.formRow("手机地址", addrField), BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        btns.setOpaque(false);
        Theme.PillButton probeBtn = new Theme.PillButton("探测服务", Theme.deep(), Theme.ink());
        Theme.PillButton openToolsBtn = new Theme.PillButton("在浏览器使用无损剪辑工具集", Theme.TEAL, Color.WHITE);
        Theme.PillButton releasesBtn = new Theme.PillButton("下载 PC / Mac / iOS 安装包", new Color(0x142F2B), Theme.LIME);
        btns.add(probeBtn); btns.add(openToolsBtn); btns.add(releasesBtn);
        addrRow.add(btns, BorderLayout.EAST);
        toolsCard.add(addrRow, BorderLayout.CENTER);

        JPanel statusRow = new JPanel(new BorderLayout());
        statusRow.setOpaque(false);
        statusRow.add(toolsStatus, BorderLayout.WEST);
        toolsCard.add(statusRow, BorderLayout.SOUTH);

        // ---------------- 中部卡片：本机与附近电量 ----------------
        Theme.Card batCard = new Theme.Card(new BorderLayout(0, 10));
        JPanel batTop = new JPanel(new BorderLayout(10, 4));
        batTop.setOpaque(false);
        batTop.add(Theme.label("🔋 附近设备电量（兼容 BatteryLink UDP 9876 协议）", Font.BOLD, 17, Theme.ink()), BorderLayout.NORTH);
        JPanel selfRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        selfRow.setOpaque(false);
        selfRow.add(selfBatLabel);
        selfRow.add(toggleBatBtn);
        batTop.add(selfRow, BorderLayout.CENTER);
        batCard.add(batTop, BorderLayout.NORTH);

        model = new DefaultTableModel(new Object[]{"设备名称", "型号 / 系统", "电量", "状态", "类型", "最近更新"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(model);
        Theme.styleTable(table);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setPreferredSize(new Dimension(800, 260));
        scroll.getViewport().setBackground(Theme.card());
        batCard.add(scroll, BorderLayout.CENTER);

        JPanel wrap = new JPanel(new BorderLayout(0, 14));
        wrap.setOpaque(false);
        wrap.add(toolsCard, BorderLayout.NORTH);
        wrap.add(batCard, BorderLayout.CENTER);
        add(wrap, BorderLayout.NORTH);

        nodeId = loadOrCreateNodeId();

        probeBtn.addActionListener(e -> probePhone());
        openToolsBtn.addActionListener(e -> openToolsPortal());
        releasesBtn.addActionListener(e -> browse("https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest"));
        toggleBatBtn.addActionListener(e -> {
            if (lanRunning.get()) stopBatteryLan(); else startBatteryLan();
        });

        javax.swing.Timer uiTimer = new javax.swing.Timer(3000, e -> refreshPeerTable());
        uiTimer.start();
        refreshSelfLabel();
    }

    private String loadOrCreateNodeId() {
        String id = store.snapshot().getJSONObject("settings").optString("blNodeId", "");
        if (id.length() < 6) {
            id = "BL-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
            store.setSetting("blNodeId", id);
        }
        return id;
    }

    private String cleanAddr() {
        String s = addrField.getText().trim().replace("http://", "").replace("https://", "").replaceAll("/.*$", "");
        if (!s.contains(":")) s = s + ":8765";
        store.setSetting("phoneToolsAddr", s);
        return s;
    }

    private void probePhone() {
        String addr = cleanAddr();
        toolsStatus.setText("正在探测 " + addr + " …");
        Pages.async(() -> {
            try {
                HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
                HttpRequest req = HttpRequest.newBuilder(URI.create("http://" + addr + "/api/tools/info")).timeout(Duration.ofSeconds(5)).GET().build();
                HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
                JSONObject o = new JSONObject(resp.body());
                boolean ok = o.optBoolean("ok", false);
                SwingUtilities.invokeLater(() -> {
                    if (ok) {
                        toolsStatus.setText("✅ 已连上工具主机：" + o.optString("device", "Android 设备") + " · 工具端口 " + o.optInt("port", 8765) + "（点右侧按钮打开网页使用）");
                    } else toolsStatus.setText("⚠ 地址可达，但响应不是朝夕工具广播服务（请核对端口）");
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> toolsStatus.setText("❌ 未连上 " + addr + "：请确认手机已开启「工具广播 Beta」且在同一 Wi-Fi/热点下（" + ex.getMessage() + "）"));
            }
        });
    }

    private void openToolsPortal() {
        browse("http://" + cleanAddr() + "/tools");
    }

    private void browse(String url) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
            } else {
                new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
            }
        } catch (Exception ex) {
            banner.show("无法调起默认浏览器，请手动复制地址：" + url, false);
        }
    }

    // ---------------- BatteryLink LAN 通道 ----------------

    private void startBatteryLan() {
        lanRunning.set(true);
        toggleBatBtn.setText("停止电量广播");
        toggleBatBtn.setColors(new Color(0xDE5A4B), Color.WHITE);

        // 立即读一次电池，若台式机无内置电池提示纯查看模式
        readBattery(true);
        refreshSelfLabel();

        lanThread = new Thread(() -> {
            long backoff = 1000L;
            while (lanRunning.get()) {
                try {
                    DatagramSocket s = new DatagramSocket(null);
                    s.setReuseAddress(true);
                    s.setBroadcast(true);
                    s.setSoTimeout(2000);
                    s.bind(new InetSocketAddress(9876));
                    udpSocket = s;
                    backoff = 1000L;
                    byte[] buf = new byte[4096];
                    while (lanRunning.get()) {
                        DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                        s.receive(pkt);
                        handlePacket(new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8));
                    }
                } catch (Exception ignored) {
                    if (!lanRunning.get()) break;
                    try { Thread.sleep(backoff); } catch (InterruptedException ie) { break; }
                    backoff = Math.min(15000L, backoff * 2);
                }
            }
        }, "zx-pc-bat-lan-listen");
        lanThread.setDaemon(true);
        lanThread.start();

        beatThread = new Thread(() -> {
            try { Thread.sleep(500); } catch (InterruptedException ignored) {}
            sendUdp(buildAnnounce(), broadcastTargets());
            while (lanRunning.get()) {
                try { Thread.sleep(15000L); } catch (InterruptedException ignored) { break; }
                // 状态变化或心跳均广播一次 announce
                sendUdp(buildAnnounce(), broadcastTargets());
            }
        }, "zx-pc-bat-announce");
        beatThread.setDaemon(true);
        beatThread.start();
        banner.show("已开启本机电量广播：同 Wi-Fi/热点下的朝夕或 BatteryLink 可看到你的电脑电量", true);
    }

    private void stopBatteryLan() {
        lanRunning.set(false);
        if (udpSocket != null) try { udpSocket.close(); } catch (Exception ignored) {}
        if (lanThread != null) lanThread.interrupt();
        if (beatThread != null) beatThread.interrupt();
        toggleBatBtn.setText("开启本机电量广播");
        toggleBatBtn.setColors(Theme.TEAL, Color.WHITE);
        refreshSelfLabel();
    }

    private void handlePacket(String text) {
        try {
            JSONObject o = new JSONObject(text);
            if (!"BLNK".equals(o.optString("magic"))) return;
            String fromId = o.optString("id", "");
            if (fromId.isBlank() || fromId.equals(nodeId)) return;
            String t = o.optString("t");
            if ("query".equals(t)) {
                // 新节点查询时立即广播回包，让查询方快速收到本机电量
                sendUdp(buildAnnounce(), broadcastTargets());
                return;
            }
            if (!"announce".equals(t)) return;
            int bat = o.optInt("bat", -1);
            if (bat < 0 || bat > 100) return;
            PeerRow r = new PeerRow();
            r.id = fromId; r.name = o.optString("name", "设备"); r.model = o.optString("model", "");
            r.os = o.optString("os", ""); r.bat = bat; r.chg = o.optBoolean("chg", false);
            r.type = o.optInt("type", 1); r.lastSeen = System.currentTimeMillis();
            peers.put(fromId, r);
        } catch (Exception ignored) {}
    }

    private JSONObject buildAnnounce() {
        readBattery(false);
        JSONObject o = new JSONObject();
        o.put("v", 2); o.put("magic", "BLNK"); o.put("t", "announce");
        o.put("id", nodeId); o.put("h", (nodeId.hashCode() & 0x7fffffff));
        o.put("name", hostAlias()); o.put("model", System.getProperty("os.name") + " PC");
        o.put("os", System.getProperty("os.name") + " " + System.getProperty("os.version"));
        int t = cachedBat >= 0 ? 3 : 6;
        o.put("type", t); o.put("bat", cachedBat >= 0 ? cachedBat : 100); o.put("chg", cachedChg);
        o.put("ps", false); o.put("ts", System.currentTimeMillis());
        o.put("peers", new JSONArray());
        return o;
    }

    private void sendUdp(JSONObject json, List<InetAddress> targets) {
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        try (DatagramSocket ds = new DatagramSocket()) {
            ds.setBroadcast(true);
            for (InetAddress a : targets) {
                try { ds.send(new DatagramPacket(bytes, bytes.length, a, 9876)); } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
    }

    private List<InetAddress> broadcastTargets() {
        java.util.Set<InetAddress> set = new java.util.LinkedHashSet<>();
        try { set.add(InetAddress.getByName("255.255.255.255")); } catch (Exception ignored) {}
        try {
            java.util.Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis != null && nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                try {
                    if (!ni.isUp() || ni.isLoopback()) continue;
                    for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                        InetAddress b = ia.getBroadcast();
                        if (b instanceof Inet4Address) set.add(b);
                    }
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
        return new java.util.ArrayList<>(set);
    }

    private String hostAlias() {
        if (cachedAlias != null) return cachedAlias;
        String h = System.getenv("COMPUTERNAME");
        if (h == null || h.isBlank()) {
            try { h = InetAddress.getLocalHost().getHostName(); } catch (Exception ignored) { h = "我的电脑"; }
        }
        cachedAlias = h.length() > 20 ? h.substring(0, 20) : h;
        return cachedAlias;
    }

    /** 跨平台电池读取（15 秒缓存一次，避免频繁拉起外部进程）。 */
    private synchronized void readBattery(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - lastBatReadAt < 15_000L) return;
        lastBatReadAt = now;
        String os = System.getProperty("os.name", "").toLowerCase();
        try {
            if (os.contains("win")) {
                String cmd = "Get-CimInstance Win32_Battery | Select-Object EstimatedChargeRemaining,BatteryStatus | ConvertTo-Json -Compress";
                Process p = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", cmd).redirectErrorStream(true).start();
                String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
                boolean finished = p.waitFor(6, java.util.concurrent.TimeUnit.SECONDS);
                if (!finished) { p.destroyForcibly(); return; }
                if (out.startsWith("{")) {
                    JSONObject o = new JSONObject(out);
                    cachedBat = o.optInt("EstimatedChargeRemaining", -1);
                    int st = o.optInt("BatteryStatus", 1);
                    cachedChg = (st == 2 || st >= 6);
                } else if (out.startsWith("[")) {
                    JSONArray arr = new JSONArray(out);
                    if (!arr.isEmpty()) {
                        JSONObject o = arr.getJSONObject(0);
                        cachedBat = o.optInt("EstimatedChargeRemaining", -1);
                        int st = o.optInt("BatteryStatus", 1);
                        cachedChg = (st == 2 || st >= 6);
                    } else { cachedBat = -1; cachedChg = false; }
                }
            } else if (os.contains("mac")) {
                Process p = new ProcessBuilder("pmset", "-g", "batt").redirectErrorStream(true).start();
                String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)%").matcher(out);
                if (m.find()) cachedBat = Integer.parseInt(m.group(1));
                else cachedBat = -1;
                String lower = out.toLowerCase();
                cachedChg = lower.contains(" ac power") || (lower.contains("charging") && !lower.contains("discharging"));
            } else {
                File base = new File("/sys/class/power_supply");
                File[] bats = base.listFiles((d, n) -> n.startsWith("BAT"));
                if (bats != null && bats.length > 0) {
                    Path cap = new File(bats[0], "capacity").toPath();
                    if (Files.exists(cap)) cachedBat = Integer.parseInt(Files.readString(cap).trim());
                    Path st = new File(bats[0], "status").toPath();
                    if (Files.exists(st)) { String s = Files.readString(st).trim(); cachedChg = s.contains("Charging") || s.contains("Full"); }
                } else { cachedBat = -1; cachedChg = false; }
            }
        } catch (Exception ignored) { cachedBat = -1; }
    }

    private void refreshSelfLabel() {
        readBattery(false);
        SwingUtilities.invokeLater(() -> {
            if (cachedBat >= 0) {
                selfBatLabel.setText("本机「" + hostAlias() + "」电量：" + cachedBat + "%" + (cachedChg ? "（充电中/已接电源）" : "（未接电源）") + (lanRunning.get() ? " · 正在局域网广播" : " · 未开启广播"));
            } else {
                selfBatLabel.setText("本机未检测到电池（可能是台式机，仍可作为查看端看其他设备电量）");
            }
        });
    }

    private void refreshPeerTable() {
        long now = System.currentTimeMillis();
        peers.entrySet().removeIf(e -> now - e.getValue().lastSeen > 65_000L);
        SwingUtilities.invokeLater(() -> {
            model.setRowCount(0);
            for (PeerRow r : peers.values().stream().sorted((a, b) -> Long.compare(b.lastSeen, a.lastSeen)).toList()) {
                long sec = Math.max(0, (now - r.lastSeen) / 1000);
                model.addRow(new Object[]{
                        r.name + (r.chg ? " ⚡" : ""), (r.model + " " + r.os).trim(),
                        r.bat + "%", r.chg ? "充电中" : "使用电池",
                        typeLabel(r.type), sec + " 秒前"
                });
            }
        });
        refreshSelfLabel();
    }

    private static String typeLabel(int t) {
        switch (t) {
            case 1: return "手机"; case 2: return "平板"; case 3: return "笔记本";
            case 4: return "手环"; case 5: return "手表"; case 6: return "台式机"; default: return "设备";
        }
    }

    @Override public void refresh() { refreshSelfLabel(); refreshPeerTable(); }
}
