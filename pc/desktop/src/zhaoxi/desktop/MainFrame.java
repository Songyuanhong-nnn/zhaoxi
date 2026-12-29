package zhaoxi.desktop;

import org.json.JSONObject;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** 桌面主窗口：原生菜单栏 + 左侧深色导航栏 + 顶栏全局速记 + 多页 CardLayout + 状态栏 + 系统托盘。 */
public final class MainFrame extends JFrame {
    final DesktopStore store; final WhiteNoise noise; final CloudApi api; final LanHost lan;
    final CardLayout cards = new CardLayout();
    final JPanel content = new JPanel(cards);
    final Map<String, Pages.Refreshable> pages = new LinkedHashMap<>();
    final List<JButton> navBtns = new ArrayList<>();
    String currentKey = "today";
    JLabel titleL = Theme.label("", Font.BOLD, 20, Theme.ink());
    JLabel subTitleL = Theme.label("", Font.PLAIN, 12, Theme.soft());
    JLabel cloudStatusL = Theme.label("", Font.BOLD, 12, Theme.soft());
    JLabel statusBarL = Theme.label("", Font.PLAIN, 11, Theme.soft());
    JLabel sideAccountL = Theme.label("", Font.BOLD, 12, Theme.LIME);
    JTextField globalQuick = new JTextField();
    final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "zhaoxi-sync-scheduler"); t.setDaemon(true); return t; });

    static final String[][] NAV = {
            {"today", "今天日程", "今日任务、签到、实时天气与周统计"},
            {"calendar", "日历与日程本", "月历总览与每日一页日程手记"},
            {"focus", "专注与游戏厅", "番茄专注计时 · 白噪音 · 舒尔特 / 2048 / 色词"},
            {"town", "像素小镇漫游", "桌面小镇互动 · 联动今日电影与旅行行程"},
            {"capture", "速记拆解", "一句话批量拆出时间、日期与任务类型"},
            {"account", "账号与多设备", "邮箱登录 · 昵称头像同步 · 多设备同时在线与管理"},
            {"feedback", "问题反馈", "Bug 报告与功能建议直接上传云端数据库"},
            {"settings", "数据与设置", "本地备份 · 界面主题 · 局域网同服设置"},
            {"tools", "跨端工具与电量", "手机工具集广播 · 无损音视频剪辑 · BatteryLink 电量互看"},
    };

    public MainFrame(DesktopStore store, WhiteNoise noise, CloudApi api, LanHost lan) {
        super("朝夕 Zhaoxi · 桌面版 v" + DesktopStore.VERSION);
        this.store = store; this.noise = noise; this.api = api; this.lan = lan;
        Theme.dark = store.snapshot().getJSONObject("settings").optBoolean("dark", false);
        Theme.fontDelta = store.snapshot().getJSONObject("settings").optInt("fontDelta", 0);
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1080, 680));
        setSize(1380, 880);
        setLocationRelativeTo(null);
        setIconImage(createIcon());

        buildPages();
        buildMenuBar();
        buildLayout();
        installShortcuts();
        installTray();
        refreshAll();
        applyColors(this);

        scheduler.scheduleWithFixedDelay(() -> {
            if (api.hasSession() && store.snapshot().getJSONObject("settings").optBoolean("autoSync", true)) {
                try { api.fullSync(false); } catch (Exception ignored) {}
            }
        }, 45, 60, TimeUnit.SECONDS);
    }

    void buildPages() {
        Pages.Banner banner = this::toast;
        content.add(new Pages.TodayPage(store, banner, () -> selectPage("capture")), "today");
        content.add(new Pages.CalendarPage(store, banner), "calendar");
        content.add(new Pages.FocusPage(noise, store), "focus");
        content.add(new Pages.TownPage(store), "town");
        content.add(new Pages.CapturePage(store, banner), "capture");
        content.add(new Pages.AccountPage(store, api, banner), "account");
        content.add(new Pages.FeedbackPage(api, banner), "feedback");
        content.add(new Pages.SettingsPage(store, this::onThemeChanged, banner, lan), "settings");
        content.add(new ToolsBatteryPanel(store, banner), "tools");
        for (String[] n : NAV) {
            // 查找对应组件
        }
        for (int i = 0; i < content.getComponentCount(); i++) {
            Component c = content.getComponent(i);
            if (c instanceof Pages.Refreshable r) pages.put(NAV[i][0], r);
        }
    }

    void onThemeChanged() {
        store.setSetting("dark", Theme.dark);
        store.setSetting("fontDelta", Theme.fontDelta);
        SwingUtilities.invokeLater(() -> { applyColors(this); repaint(); });
    }

    private void applyColors(Component c) {
        // 不递归覆盖子组件定制背景色（深色侧栏、卡片、按钮各自管理配色），仅刷新主背景
        setContentPane(getContentPane());
    }

    void buildMenuBar() {
        JMenuBar bar = new JMenuBar();
        JMenu file = new JMenu("文件(F)");
        JMenuItem newItem = new JMenuItem("新建任务…"); newItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_N, InputEvent.CTRL_DOWN_MASK)); newItem.addActionListener(e -> quickAddDialog()); file.add(newItem);
        JMenuItem exportItem = new JMenuItem("数据备份目录"); exportItem.addActionListener(e -> selectPage("settings")); file.add(exportItem);
        file.addSeparator();
        JMenuItem exitItem = new JMenuItem("退出"); exitItem.addActionListener(e -> exitApp()); file.add(exitItem);
        bar.add(file);

        JMenu view = new JMenu("视图(V)");
        for (int i = 0; i < NAV.length; i++) {
            final int idx = i;
            JMenuItem mi = new JMenuItem(NAV[i][1]);
            mi.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_1 + i, InputEvent.CTRL_DOWN_MASK));
            mi.addActionListener(e -> selectPage(NAV[idx][0]));
            view.add(mi);
        }
        JMenuItem f11 = new JMenuItem("切换全屏"); f11.setAccelerator(KeyStroke.getKeyStroke("F11")); f11.addActionListener(e -> toggleFullScreen()); view.addSeparator(); view.add(f11);
        bar.add(view);

        JMenu focus = new JMenu("专注与工具");
        JMenuItem f25 = new JMenuItem("前往专注与游戏厅"); f25.addActionListener(e -> selectPage("focus")); focus.add(f25);
        JMenuItem noiseMi = new JMenuItem("开关雨声白噪音"); noiseMi.addActionListener(e -> { if (noise.isPlaying()) noise.stop(); else noise.start("雨声"); }); focus.add(noiseMi);
        JMenuItem townMi = new JMenuItem("进入像素小镇"); townMi.addActionListener(e -> selectPage("town")); focus.add(townMi);
        bar.add(focus);

        JMenu help = new JMenu("帮助(H)");
        JMenuItem about = new JMenuItem("关于朝夕桌面版"); about.addActionListener(e -> JOptionPane.showMessageDialog(this, "朝夕 Zhaoxi 桌面版 v" + DesktopStore.VERSION + "\n\n跨平台桌面软件（支持 Windows / macOS / Linux，原生包自带运行时）。\n支持多栏自适应桌面布局、游戏厅、像素小镇、云端多端资料与日程同步。\n数据保存在本机用户数据目录（Windows：%LOCALAPPDATA%/Zhaoxi，macOS：~/Library/Application Support/Zhaoxi）。", "关于朝夕", JOptionPane.INFORMATION_MESSAGE)); help.add(about);
        JMenuItem feedbackMi = new JMenuItem("提交问题反馈 / 功能建议"); feedbackMi.addActionListener(e -> selectPage("feedback")); help.add(feedbackMi);
        bar.add(help);
        setJMenuBar(bar);
    }

    void buildLayout() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.paper());

        // 左侧深色侧边栏
        JPanel side = new JPanel();
        side.setBackground(Theme.INK);
        side.setLayout(new BorderLayout());
        side.setPreferredSize(new Dimension(228, 0));

        JPanel brandBox = new JPanel(new BorderLayout(10, 0));
        brandBox.setOpaque(false); brandBox.setBorder(BorderFactory.createEmptyBorder(22, 20, 20, 16));
        JPanel logo = new JPanel() {
            @Override protected void paintComponent(Graphics g) {
                g.setColor(Theme.LIME); ((Graphics2D) g).setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.fillRoundRect(0, 0, 42, 42, 13, 13);
                g.setColor(Theme.INK); g.setFont(new Font("Serif", Font.BOLD, 21));
                g.drawString("朝", 10, 30);
            }
        };
        logo.setPreferredSize(new Dimension(42, 42)); logo.setOpaque(false);
        brandBox.add(logo, BorderLayout.WEST);
        JPanel bt = new JPanel(new GridLayout(2, 1)); bt.setOpaque(false);
        bt.add(Theme.label("朝夕 Zhaoxi", Font.BOLD, 17, Color.WHITE));
        bt.add(Theme.label("DESKTOP · v" + DesktopStore.VERSION, Font.BOLD, 9, Theme.LIME));
        brandBox.add(bt, BorderLayout.CENTER);
        side.add(brandBox, BorderLayout.NORTH);

        JPanel navPanel = new JPanel(new GridLayout(NAV.length, 1, 0, 4));
        navPanel.setOpaque(false); navPanel.setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 12));
        for (String[] n : NAV) {
            JButton b = new JButton(n[1]) {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    boolean on = Boolean.TRUE.equals(getClientProperty("selectedNav"));
                    if (on) { g2.setColor(Theme.LIME); g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12); }
                    else if (getModel().isRollover()) { g2.setColor(new Color(0x243C33)); g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12); }
                    g2.dispose();
                    super.paintComponent(g);
                }
            };
            b.setOpaque(false); b.setContentAreaFilled(false);
            b.setHorizontalAlignment(SwingConstants.LEFT);
            b.setFont(Theme.font(Font.BOLD, 14));
            b.setFocusPainted(false); b.setBorderPainted(false);
            b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            b.setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 10));
            String key = n[0];
            b.putClientProperty("selectedNav", key.equals("today"));
            b.setForeground(key.equals("today") ? Theme.INK : new Color(0xEAF2EE));
            b.addActionListener(e -> selectPage(key));
            navBtns.add(b);
            navPanel.add(b);
        }
        side.add(navPanel, BorderLayout.CENTER);

        JPanel sideBottom = new JPanel(new BorderLayout(0, 6));
        sideBottom.setOpaque(false); sideBottom.setBorder(BorderFactory.createEmptyBorder(12, 20, 18, 20));
        sideAccountL.setText("未登录云端账号");
        JButton accBtn = new Theme.PillButton("登录 / 账号管理 ›", new Color(0x2B4138), Theme.LIME);
        accBtn.addActionListener(e -> selectPage("account"));
        sideBottom.add(sideAccountL, BorderLayout.NORTH);
        sideBottom.add(accBtn, BorderLayout.SOUTH);
        side.add(sideBottom, BorderLayout.SOUTH);
        root.add(side, BorderLayout.WEST);

        // 中央区域：顶栏 + 内容 + 状态栏
        JPanel center = new JPanel(new BorderLayout()); center.setBackground(Theme.paper());
        JPanel top = new JPanel(new BorderLayout(16, 0));
        top.setOpaque(false); top.setBorder(BorderFactory.createEmptyBorder(14, 22, 8, 22));
        JPanel titles = new JPanel(new GridLayout(2, 1, 0, 2)); titles.setOpaque(false);
        titles.add(titleL); titles.add(subTitleL);
        top.add(titles, BorderLayout.WEST);

        JPanel quickBar = new JPanel(new BorderLayout(8, 0)); quickBar.setOpaque(false);
        globalQuick.setText(""); globalQuick.setToolTipText("一句话快速添加，如：今天19:30看电影");
        globalQuick.putClientProperty("JTextField.placeholderText", "一句话快速添加任务（回车加入）…");
        globalQuick.setFont(Theme.font(Font.PLAIN, 13));
        globalQuick.addActionListener(e -> addGlobalQuick(globalQuick.getText()));
        JButton addBtn = new Theme.PillButton("+ 添加", Theme.INK, Theme.LIME); addBtn.addActionListener(e -> addGlobalQuick(globalQuick.getText()));
        JButton syncBtn = new Theme.PillButton("云同步", Theme.TEAL, Color.WHITE);
        syncBtn.addActionListener(e -> manualSync());
        JPanel qRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); qRight.setOpaque(false);
        qRight.add(addBtn); qRight.add(syncBtn);
        JPanel quickWrap = new JPanel(new BorderLayout(8, 0)); quickWrap.setOpaque(false); quickWrap.setPreferredSize(new Dimension(480, 36));
        quickWrap.add(globalQuick, BorderLayout.CENTER); quickWrap.add(qRight, BorderLayout.EAST);
        top.add(quickWrap, BorderLayout.EAST);

        content.setBackground(Theme.paper());
        JPanel centerBody = new JPanel(new BorderLayout(0, 4)); centerBody.setBackground(Theme.paper());
        centerBody.add(top, BorderLayout.NORTH);
        centerBody.add(content, BorderLayout.CENTER);
        JPanel statusBar = new JPanel(new BorderLayout(12, 0));
        statusBar.setBackground(Theme.deep()); statusBar.setBorder(BorderFactory.createEmptyBorder(5, 16, 5, 16));
        cloudStatusL.setText("");
        statusBar.add(statusBarL, BorderLayout.WEST); statusBar.add(cloudStatusL, BorderLayout.EAST);
        centerBody.add(statusBar, BorderLayout.SOUTH);
        center.add(centerBody, BorderLayout.CENTER);
        root.add(center, BorderLayout.CENTER);
        setContentPane(root);
    }

    void addGlobalQuick(String text) {
        if (text == null || text.trim().isEmpty()) return;
        List<JSONObject> list = Pages.parseQuickText(text);
        for (JSONObject p : list) store.addTask(p);
        globalQuick.setText("");
        refreshAll();
        toast("已快速添加 " + list.size() + " 项任务到日程", true);
    }

    void quickAddDialog() {
        String s = JOptionPane.showInputDialog(this, "输入任务（如：今天19:30去看电影）", "新建任务", JOptionPane.PLAIN_MESSAGE);
        if (s != null) addGlobalQuick(s);
    }

    void manualSync() {
        if (!api.hasSession()) { selectPage("account"); toast("请先登录云端账号后再同步", false); return; }
        toast("正在与云端全量同步…", true);
        new Thread(() -> {
            try { String m = api.fullSync(true); SwingUtilities.invokeLater(() -> { refreshAll(); toast(m, true); }); }
            catch (Exception ex) { SwingUtilities.invokeLater(() -> toast(ex.getMessage(), false)); }
        }, "zhaoxi-manual-sync").start();
    }

    public void selectPage(String key) {
        currentKey = key;
        cards.show(content, key);
        for (String[] n : NAV) if (n[0].equals(key)) { titleL.setText(n[1]); subTitleL.setText(n[2]); }
        for (int i = 0; i < NAV.length; i++) {
            JButton b = navBtns.get(i);
            boolean on = NAV[i][0].equals(key);
            b.putClientProperty("selectedNav", on);
            b.setBackground(on ? Theme.LIME : Theme.INK);
            b.setForeground(on ? Theme.INK : new Color(0xEAF2EE));
            b.repaint();
        }
        if (pages.containsKey(key)) pages.get(key).refresh();
    }

    public void refreshAll() {
        for (Pages.Refreshable p : pages.values()) { try { p.refresh(); } catch (Exception ignored) {} }
        boolean in = api.hasSession();
        sideAccountL.setText(in ? "" + api.email() : "未登录云端账号（本地模式）");
        cloudStatusL.setText(in ? "云端已连接" : "本地模式 · 登录后可多端同步");
        statusBarL.setText("数据目录 " + DesktopStore.DATA_DIR.getAbsolutePath() + "  ·  局域网同服 " + lan.address() + "  ·  Ctrl+1~8 切页");
    }

    public void toast(String msg, boolean ok) {
        SwingUtilities.invokeLater(() -> { statusBarL.setText((ok ? "[完成] " : "[提示] ") + msg); setTitle((ok ? "[完成] " : "[提示] ") + msg + " — 朝夕 Zhaoxi"); });
    }

    void toggleFullScreen() {
        if (getExtendedState() == Frame.MAXIMIZED_BOTH) setExtendedState(Frame.NORMAL); else setExtendedState(Frame.MAXIMIZED_BOTH);
    }

    void installShortcuts() {
        JRootPane rp = getRootPane();
        for (int i = 0; i < 8; i++) {
            final String key = NAV[i][0];
            rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_1 + i, InputEvent.CTRL_DOWN_MASK), "pg" + i);
            rp.getActionMap().put("pg" + i, new AbstractAction() { public void actionPerformed(ActionEvent e) { selectPage(key); } });
        }
        rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("F5"), "refresh");
        rp.getActionMap().put("refresh", new AbstractAction() { public void actionPerformed(ActionEvent e) { refreshAll(); } });
        rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("F11"), "fs");
        rp.getActionMap().put("fs", new AbstractAction() { public void actionPerformed(ActionEvent e) { toggleFullScreen(); } });
    }

    void installTray() {
        try {
            if (!SystemTray.isSupported()) return;
            SystemTray tray = SystemTray.getSystemTray();
            PopupMenu pm = new PopupMenu();
            MenuItem show = new MenuItem("打开朝夕桌面版"); show.addActionListener(e -> { setVisible(true); setExtendedState(Frame.NORMAL); toFront(); }); pm.add(show);
            MenuItem quit = new MenuItem("退出朝夕"); quit.addActionListener(e -> exitApp()); pm.add(quit);
            TrayIcon ti = new TrayIcon(createIcon(), "朝夕 Zhaoxi", pm);
            ti.setImageAutoSize(true);
            ti.addActionListener(e -> { setVisible(true); toFront(); });
            tray.add(ti);
        } catch (Exception ignored) {}
    }

    void exitApp() { try { noise.stop(); } catch (Exception ignored) {} dispose(); System.exit(0); }

    static Image createIcon() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(Theme.INK); g.fillRoundRect(0, 0, 64, 64, 16, 16);
        g.setColor(Theme.LIME); g.setFont(new Font("Serif", Font.BOLD, 34)); g.drawString("朝", 14, 45);
        g.dispose();
        return img;
    }
}
