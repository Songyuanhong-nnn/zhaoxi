package zhaoxi.desktop;

import org.json.JSONArray;
import org.json.JSONObject;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 桌面版全部页面：宽屏多列布局 + 原生表格/表单控件，适配电脑大屏操作习惯。 */
final class Pages {
    interface Refreshable { void refresh(); }
    interface Banner { void show(String msg, boolean ok); }

    static void async(Runnable work) {
        Thread t = new Thread(work, "zhaoxi-bg-task");
        t.setDaemon(true);
        t.start();
    }

    static GridBagConstraints gbc(int x, int y, double wx, double wy) {
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = x; g.gridy = y; g.weightx = wx; g.weighty = wy;
        g.fill = GridBagConstraints.BOTH; g.insets = new Insets(6, 6, 6, 6);
        return g;
    }

    /* ==================== 智能速记本地解析 ==================== */
    static List<JSONObject> parseQuickText(String raw) {
        List<JSONObject> out = new ArrayList<>();
        if (raw == null) return out;
        String[] parts = raw.split("[；;\n]+");
        LocalDate today = LocalDate.now();
        for (String seg : parts) {
            String s = seg.trim();
            if (s.isEmpty()) continue;
            LocalDate date = today;
            String time = null;
            if (s.contains("后天")) { date = today.plusDays(2); s = s.replace("后天", ""); }
            else if (s.contains("明天")) { date = today.plusDays(1); s = s.replace("明天", ""); }
            else if (s.contains("今天") || s.contains("今晚") || s.contains("今早")) { date = today; s = s.replace("今天", "").replace("今晚", "晚上").replace("今早", "早上"); }
            java.util.regex.Matcher dm = java.util.regex.Pattern.compile("(\\d{1,2})月(\\d{1,2})[日号]").matcher(s);
            if (dm.find()) {
                int m = Integer.parseInt(dm.group(1)), d = Integer.parseInt(dm.group(2));
                try { date = LocalDate.of(today.getYear(), m, d); if (date.isBefore(today.minusDays(30))) date = date.plusYears(1); } catch (Exception ignored) {}
            }
            java.util.regex.Matcher tm = java.util.regex.Pattern.compile("(早上|上午|中午|下午|晚上|傍晚)?\\s*(\\d{1,2})\\s*(?:[:：](\\d{2})|点(半)?)").matcher(s);
            if (tm.find()) {
                int h = Integer.parseInt(tm.group(2));
                String mer = tm.group(1);
                if (mer != null && (mer.equals("下午") || mer.equals("晚上") || mer.equals("傍晚")) && h < 12) h += 12;
                if (mer == null && h < 7) h += 12;
                int min = tm.group(3) != null ? Integer.parseInt(tm.group(3)) : (tm.group(4) != null ? 30 : 0);
                time = String.format("%02d:%02d", Math.min(23, h), Math.min(59, min));
                s = s.substring(0, tm.start()) + s.substring(tm.end());
            }
            String type = "TASK";
            if (s.matches(".*(作业|论文|题|复习|背诵|看书|阅读).*")) type = "HOMEWORK";
            if (s.matches(".*(考试|测验|期末|考研).*")) type = "EXAM";
            if (s.matches(".*(会议|开会|组会|面谈|面试).*")) type = "MEETING";
            if (s.matches(".*(电影|观影|影院).*")) type = "MOVIE";
            if (s.matches(".*(旅行|旅游|出游|度假|去玩).*")) type = "TRIP";
            if (s.matches(".*(聚餐|吃饭|火锅|约饭|晚饭|午饭).*")) type = "MEAL";
            if (s.matches(".*(健身|跑步|游泳|锻炼).*")) type = "FITNESS";
            String title = s.replaceAll("需要|我要|记得|提醒我|把|一下|完成", "").replaceAll("\\s+", " ").trim();
            if (title.isBlank()) title = seg.trim();
            if (title.length() > 40) title = title.substring(0, 40);
            out.add(new JSONObject().put("title", title).put("type", type).put("date", date.toString()).put("time", time == null ? JSONObject.NULL : time).put("raw", seg.trim()));
        }
        return out;
    }

    /* ==================== 1. 今天日程 ==================== */
    static final class TodayPage extends JPanel implements Refreshable {
        final DesktopStore store; final Banner banner; final Runnable openCapture;
        String filter = "未完成", dateFilter = "今天";
        final DefaultTableModel model = new DefaultTableModel(new String[]{"完成", "日期", "时间", "标题", "类型", "地点"}, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };
        final JTable table = new JTable(model);
        List<String> rowIds = new ArrayList<>();
        JTextField quickInput = new JTextField();
        JLabel weatherL = Theme.label("天气：点击刷新获取实时天气与穿搭建议", Font.BOLD, 13, Theme.ink());
        JLabel statL = Theme.label("", Font.PLAIN, 12, Theme.soft());
        JPanel chartPanel;

        TodayPage(DesktopStore store, Banner banner, Runnable openCapture) {
            this.store = store; this.banner = banner; this.openCapture = openCapture;
            setLayout(new GridBagLayout()); setOpaque(false);
            Theme.styleTable(table);
            add(leftCard(), gbc(0, 0, 0.64, 1));
            add(rightCol(), gbc(1, 0, 0.36, 1));
            refresh();
        }

        JComponent leftCard() {
            JPanel c = new Theme.Card(new BorderLayout(0, 10));
            JPanel top = new JPanel(new BorderLayout(8, 0)); top.setOpaque(false);
            top.add(Theme.label("今日安排与任务列表", Font.BOLD, 17, Theme.ink()), BorderLayout.WEST);
            JPanel filters = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0)); filters.setOpaque(false);
            for (String f : new String[]{"全部", "未完成", "已完成"}) {
                JButton b = new Theme.PillButton(f, f.equals(filter) ? Theme.TEAL : Theme.deep(), f.equals(filter) ? Color.WHITE : Theme.ink());
                b.addActionListener(e -> { filter = f; refresh(); });
                filters.add(b);
            }
            for (String df : new String[]{"今天", "全部日期"}) {
                JButton b = new Theme.PillButton(df, df.equals(dateFilter) ? Theme.INK : Theme.deep(), df.equals(dateFilter) ? Theme.LIME : Theme.ink());
                b.addActionListener(e -> { dateFilter = df; refresh(); });
                filters.add(b);
            }
            top.add(filters, BorderLayout.EAST);
            c.add(top, BorderLayout.NORTH);
            c.add(new JScrollPane(table), BorderLayout.CENTER);
            JPanel ops = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0)); ops.setOpaque(false);
            JButton add = new Theme.PillButton("+ 新建任务", Theme.INK, Theme.LIME); add.addActionListener(e -> addTaskDialog()); ops.add(add);
            JButton done = new Theme.PillButton("完成 / 恢复", Theme.TEAL, Color.WHITE); done.addActionListener(e -> toggleSelected()); ops.add(done);
            JButton tom = new Theme.PillButton("顺延明天", Theme.deep(), Theme.ink()); tom.addActionListener(e -> shiftSelected()); ops.add(tom);
            JButton edit = new Theme.PillButton("编辑", Theme.deep(), Theme.ink()); edit.addActionListener(e -> editSelected()); ops.add(edit);
            JButton del = new Theme.PillButton("删除", new Color(0xFDE8E4), new Color(0xB23617)); del.addActionListener(e -> delSelected()); ops.add(del);
            c.add(ops, BorderLayout.SOUTH);
            table.addMouseListener(new MouseAdapter() { public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2) editSelected(); } });
            return c;
        }

        JComponent rightCol() {
            JPanel col = new JPanel(); col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS)); col.setOpaque(false);
            JPanel wx = new Theme.Card(new BorderLayout(0, 10));
            wx.setAlignmentX(0f);
            weatherL.setText("<html>天气与签到<br><span style='font-size:12px;font-weight:normal'>加载本地日期信息中…</span></html>");
            wx.add(weatherL, BorderLayout.CENTER);
            JPanel wxBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)); wxBtns.setOpaque(false);
            JButton ref = new Theme.PillButton("刷新天气", Theme.deep(), Theme.ink()); ref.addActionListener(e -> loadWeather()); wxBtns.add(ref);
            JButton ck = new Theme.PillButton("今日签到", Theme.INK, Theme.LIME); ck.addActionListener(e -> { store.checkinToday(); refresh(); banner.show("今日签到成功！", true); }); wxBtns.add(ck);
            wx.add(wxBtns, BorderLayout.SOUTH);
            col.add(wx);

            statL.setBorder(BorderFactory.createEmptyBorder(10, 2, 6, 2));
            col.add(statL);

            JPanel chartCard = new Theme.Card(new BorderLayout());
            chartCard.add(Theme.label("近 7 天任务完成统计（单位：项）", Font.BOLD, 13, Theme.ink()), BorderLayout.NORTH);
            chartPanel = new JPanel() {
                @Override protected void paintComponent(Graphics g) {
                    super.paintComponent(g);
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    int max = 5;
                    JSONArray tasks = store.tasks();
                    int[] vals = new int[7];
                    LocalDate today = LocalDate.now();
                    for (int i = 0; i < tasks.length(); i++) {
                        JSONObject t = tasks.getJSONObject(i);
                        try {
                            LocalDate d = LocalDate.parse(t.optString("date"));
                            int idx = 6 - (int) (today.toEpochDay() - d.toEpochDay());
                            if (idx >= 0 && idx < 7 && t.optBoolean("done")) vals[idx]++;
                        } catch (Exception ignored) {}
                    }
                    for (int v : vals) max = Math.max(max, v);
                    int w = getWidth() - 40, h = getHeight() - 50;
                    for (int i = 0; i < 7; i++) {
                        int bh = max == 0 ? 0 : vals[i] * h / max;
                        int bx = 26 + i * (w / 7);
                        g2.setColor(i == 6 ? Theme.TEAL : new Color(0xA8D8C8));
                        g2.fillRoundRect(bx, 18 + (h - bh), w / 11, bh, 8, 8);
                        g2.setColor(Theme.soft());
                        g2.setFont(Theme.font(Font.PLAIN, 11));
                        LocalDate d = today.minusDays(6 - i);
                        String lbl = String.format("%d/%d", d.getMonthValue(), d.getDayOfMonth());
                        g2.drawString(lbl, bx - 4, getHeight() - 8);
                    }
                    g2.dispose();
                }
            };
            chartPanel.setPreferredSize(new Dimension(200, 170));
            chartPanel.setOpaque(false);
            chartCard.add(chartPanel, BorderLayout.CENTER);
            col.add(chartCard);
            return col;
        }

        void loadWeather() {
            weatherL.setText("天气：正在获取淮安实时天气…");
            async(() -> {
                String result;
                try {
                    String geo = java.net.http.HttpClient.newHttpClient().send(
                            java.net.http.HttpRequest.newBuilder(java.net.URI.create("https://geocoding-api.open-meteo.com/v1/search?name=" + JsonHttp.enc("淮安") + "&count=1&language=zh&format=json")).timeout(java.time.Duration.ofSeconds(8)).build(),
                            java.net.http.HttpResponse.BodyHandlers.ofString()).body();
                    JSONObject g0 = new JSONObject(geo).getJSONArray("results").getJSONObject(0);
                    double lat = g0.getDouble("latitude"), lon = g0.getDouble("longitude");
                    String wjson = java.net.http.HttpClient.newHttpClient().send(
                            java.net.http.HttpRequest.newBuilder(java.net.URI.create("https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon + "&current=temperature_2m,weather_code,wind_speed_10m&timezone=Asia%2FShanghai")).timeout(java.time.Duration.ofSeconds(8)).build(),
                            java.net.http.HttpResponse.BodyHandlers.ofString()).body();
                    JSONObject cur = new JSONObject(wjson).getJSONObject("current");
                    int code = cur.getInt("weather_code");
                    String desc = code == 0 ? "晴" : code < 4 ? "多云间晴" : code < 50 ? "阴/雾" : code < 70 ? "有雨" : "雪/阵雪";
                    int temp = (int) Math.round(cur.getDouble("temperature_2m"));
                    String clothes = temp <= 8 ? "羽绒服或厚外套" : temp <= 16 ? "毛衣/针织衫加外套" : temp <= 23 ? "长袖薄外套" : "短袖轻装";
                    result = "<html>淮安 · " + desc + " " + temp + "°C<br><span style='font-size:12px;font-weight:normal'>穿搭建议：" + clothes + " · 风速 " + cur.getDouble("wind_speed_10m") + "km/h</span></html>";
                } catch (Exception ex) { result = "天气获取失败（检查网络）· 点击重试"; }
                String r = result;
                SwingUtilities.invokeLater(() -> weatherL.setText(r));
            });
        }

        void addTaskDialog() {
            String input = JOptionPane.showInputDialog(this, "输入一句话（如：今天19:30看电影《xxx》 或 明天下午3点开会）", "新建任务", JOptionPane.PLAIN_MESSAGE);
            if (input == null || input.trim().isBlank()) return;
            List<JSONObject> parsed = parseQuickText(input);
            for (JSONObject p : parsed) store.addTask(p);
            refresh();
            banner.show("已添加 " + parsed.size() + " 项任务", true);
        }

        String selectedId() {
            int r = table.getSelectedRow();
            if (r < 0 || r >= rowIds.size()) { banner.show("请先选中一行任务", false); return null; }
            return rowIds.get(r);
        }

        void toggleSelected() { String id = selectedId(); if (id != null) { store.toggleTask(id); refresh(); } }
        void shiftSelected() {
            String id = selectedId(); if (id == null) return;
            store.updateTask(id, new JSONObject().put("date", LocalDate.now().plusDays(1).toString())); refresh();
        }

        void editSelected() {
            String id = selectedId(); if (id == null) return;
            for (int i = 0; i < model.getRowCount(); i++) {
                JSONObject t = findTask(id);
                if (t == null) break;
                JTextField titleF = new JTextField(t.optString("title"));
                JTextField dateF = new JTextField(t.optString("date"));
                JTextField timeF = new JTextField(t.optString("time", ""));
                String[] types = {"TASK", "HOMEWORK", "EXAM", "MEETING", "TRIP", "MEAL", "MOVIE", "FITNESS", "SHOPPING"};
                JComboBox<String> typeF = new JComboBox<>(types); typeF.setSelectedItem(t.optString("type"));
                JPanel form = new JPanel(new GridLayout(0, 1, 6, 6));
                form.add(new JLabel("任务标题")); form.add(titleF);
                form.add(new JLabel("日期 (yyyy-MM-dd)")); form.add(dateF);
                form.add(new JLabel("时间 (HH:mm 可空)")); form.add(timeF);
                form.add(new JLabel("类型")); form.add(typeF);
                if (JOptionPane.showConfirmDialog(this, form, "编辑任务", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                    store.updateTask(id, new JSONObject().put("title", titleF.getText().trim()).put("date", dateF.getText().trim()).put("time", timeF.getText().isBlank() ? JSONObject.NULL : timeF.getText().trim()).put("type", typeF.getSelectedItem()));
                    refresh();
                }
                break;
            }
        }

        JSONObject findTask(String id) {
            JSONArray arr = store.tasks();
            for (int i = 0; i < arr.length(); i++) if (arr.getJSONObject(i).optString("id").equals(id)) return arr.getJSONObject(i);
            return null;
        }

        void delSelected() {
            String id = selectedId(); if (id == null) return;
            if (JOptionPane.showConfirmDialog(this, "确定删除这条任务？", "确认删除", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) { store.deleteTask(id); refresh(); }
        }

        @Override public void refresh() {
            model.setRowCount(0); rowIds.clear();
            JSONArray arr = store.tasks();
            String today = LocalDate.now().toString();
            int doneN = 0, totalToday = 0;
            List<JSONObject> items = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject t = arr.getJSONObject(i);
                boolean tToday = today.equals(t.optString("date"));
                if (tToday) { totalToday++; if (t.optBoolean("done")) doneN++; }
                if ("未完成".equals(filter) && t.optBoolean("done")) continue;
                if ("已完成".equals(filter) && !t.optBoolean("done")) continue;
                if ("今天".equals(dateFilter) && !tToday) continue;
                items.add(t);
            }
            items.sort((a, b) -> {
                if (a.optBoolean("done") != b.optBoolean("done")) return a.optBoolean("done") ? 1 : -1;
                String da = a.optString("date"), db = b.optString("date");
                if (!da.equals(db)) return da.compareTo(db);
                return a.optString("time", "99:99").compareTo(b.optString("time", "99:99"));
            });
            for (JSONObject t : items) {
                rowIds.add(t.optString("id"));
                String tm = t.isNull("time") || t.optString("time").isBlank() ? "全天" : t.optString("time");
                model.addRow(new Object[]{t.optBoolean("done") ? "已完成" : "未完成", t.optString("date"), tm, t.optString("title"), Theme.niceType(t.optString("type")), t.optString("place", "")});
            }
            int pct = totalToday == 0 ? 0 : doneN * 100 / totalToday;
            statL.setText("<html><b>今日进度</b>：" + doneN + " / " + totalToday + "（" + pct + "%）<br>签到状态：" + (store.isCheckedIn(today) ? "今日已签到 ✓" : "今日未签到") + "<br>点击「刷新天气」获取本地实时天气穿搭</html>");
            chartPanel.repaint();
        }
    }

    /* ==================== 2. 日历与日程本 ==================== */
    static final class CalendarPage extends JPanel implements Refreshable {
        final DesktopStore store; final Banner banner;
        YearMonth month = YearMonth.now();
        LocalDate selected = LocalDate.now();
        final DefaultTableModel model = new DefaultTableModel(new String[]{"周一", "周二", "周三", "周四", "周五", "周六", "周日"}, 6) { public boolean isCellEditable(int r, int c) { return false; } };
        final JTable grid = new JTable(model);
        JLabel monthL = Theme.label("", Font.BOLD, 18, Theme.ink());
        JLabel dayTitle = Theme.label("", Font.BOLD, 16, Theme.ink());
        final DefaultTableModel taskModel = new DefaultTableModel(new String[]{"时间", "任务", "完成"}, 0) { public boolean isCellEditable(int r, int c) { return false; } };
        JComboBox<String> moodBox = new JComboBox<>(new String[]{"😊 开心", "😌 平静", "🔥 充实", "😴 疲惫", "😢 低落", "🤩 惊喜"});
        JComboBox<String> weatherBox = new JComboBox<>(new String[]{"晴 ☀", "多云 ⛅", "阴 ☁", "小雨 🌧", "雪 ❄"});
        JTextField gratitudeField = new JTextField();
        JTextArea bodyArea = new JTextArea();

        CalendarPage(DesktopStore store, Banner banner) {
            this.store = store; this.banner = banner;
            setLayout(new GridBagLayout()); setOpaque(false);
            Theme.styleTable(grid); Theme.styleTable(new JTable(taskModel));
            grid.setRowHeight(54);
            grid.getSelectionModel().addListSelectionListener(e -> {
                if (e.getValueIsAdjusting()) return;
                int r = grid.getSelectedRow(), c = grid.getSelectedColumn();
                if (r >= 0 && c >= 0 && r * 7 + c < model.getColumnCount() * 6) {
                    Object v = model.getValueAt(r, c);
                    if (v != null) {
                        try { selected = LocalDate.parse(v.toString().split(" ")[0]); refreshDetail(); } catch (Exception ignored) {}
                    }
                }
            });
            add(calendarCard(), gbc(0, 0, 0.52, 1));
            add(detailCard(), gbc(1, 0, 0.48, 1));
            refresh();
        }

        JComponent calendarCard() {
            JPanel c = new Theme.Card(new BorderLayout(0, 10));
            JPanel top = new JPanel(new BorderLayout()); top.setOpaque(false);
            JPanel nav = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)); nav.setOpaque(false);
            JButton prev = new Theme.PillButton("< 上个月", Theme.deep(), Theme.ink()); prev.addActionListener(e -> { month = month.minusMonths(1); refreshGrid(); }); nav.add(prev);
            JButton next = new Theme.PillButton("下个月 >", Theme.deep(), Theme.ink()); next.addActionListener(e -> { month = month.plusMonths(1); refreshGrid(); }); nav.add(next);
            JButton today = new Theme.PillButton("回到今天", Theme.INK, Theme.LIME); today.addActionListener(e -> { month = YearMonth.now(); selected = LocalDate.now(); refresh(); }); nav.add(today);
            top.add(monthL, BorderLayout.NORTH); top.add(nav, BorderLayout.SOUTH);
            c.add(top, BorderLayout.NORTH);
            c.add(new JScrollPane(grid), BorderLayout.CENTER);
            c.add(Theme.label("单元格格式：日期 · 任务数（点选查看当天详情）", Font.PLAIN, 11, Theme.soft()), BorderLayout.SOUTH);
            return c;
        }

        JComponent detailCard() {
            JPanel c = new Theme.Card(new BorderLayout(0, 10));
            dayTitle.setText(selected.toString());
            c.add(dayTitle, BorderLayout.NORTH);
            JTabbedPane tabs = new JTabbedPane();
            JPanel tasksTab = new JPanel(new BorderLayout(0, 8)); tasksTab.setOpaque(false);
            JTable tt = new JTable(taskModel); Theme.styleTable(tt);
            tasksTab.add(new JScrollPane(tt), BorderLayout.CENTER);
            JButton quickAdd = new Theme.PillButton("＋ 给这一天加任务", Theme.TEAL, Color.WHITE);
            quickAdd.addActionListener(e -> {
                String in = JOptionPane.showInputDialog(this, "任务内容与时间（默认日期 " + selected + "）", "添加当日任务", JOptionPane.PLAIN_MESSAGE);
                if (in != null && !in.isBlank()) {
                    List<JSONObject> ps = parseQuickText(in);
                    for (JSONObject p : ps) { p.put("date", selected.toString()); store.addTask(p); }
                    refresh();
                }
            });
            tasksTab.add(quickAdd, BorderLayout.SOUTH);
            tabs.addTab("当日日程清单", tasksTab);

            JPanel diary = new JPanel(new BorderLayout(0, 8)); diary.setOpaque(false);
            JPanel form = new JPanel(new GridLayout(0, 1, 6, 6)); form.setOpaque(false);
            form.add(Theme.formRow("心情", moodBox)); form.add(Theme.formRow("天气", weatherBox)); form.add(Theme.formRow("小确幸", gratitudeField));
            diary.add(form, BorderLayout.NORTH);
            bodyArea.setLineWrap(true); bodyArea.setWrapStyleWord(true); bodyArea.setFont(Theme.font(Font.PLAIN, 14)); bodyArea.setRows(8);
            diary.add(new JScrollPane(bodyArea), BorderLayout.CENTER);
            JPanel saveBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); saveBar.setOpaque(false);
            JButton save = new Theme.PillButton("保存日程本这一页", Theme.INK, Theme.LIME);
            save.addActionListener(e -> saveDiaryPage());
            JButton exp = new Theme.PillButton("导出 Markdown", Theme.deep(), Theme.ink());
            exp.addActionListener(e -> exportDay());
            saveBar.add(exp); saveBar.add(save);
            diary.add(saveBar, BorderLayout.SOUTH);
            tabs.addTab("日程本 · 手记", diary);
            c.add(tabs, BorderLayout.CENTER);
            return c;
        }

        void saveDiaryPage() {
            JSONObject d = new JSONObject().put("date", selected.toString()).put("text", bodyArea.getText()).put("mood", moodBox.getSelectedItem().toString()).put("weather", weatherBox.getSelectedItem().toString()).put("gratitude", gratitudeField.getText());
            store.saveDiary(d); refreshGrid();
            banner.show(selected + " 的日程本页面已保存", true);
        }

        void exportDay() {
            JFileChooser ch = new JFileChooser(); ch.setSelectedFile(new File("朝夕日程本-" + selected + ".md"));
            if (ch.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
            JSONObject d = store.getDiary(selected.toString());
            StringBuilder sb = new StringBuilder("# 朝夕日程本 · ").append(selected).append("\n\n");
            sb.append("心情：").append(d.optString("mood")).append(" · 天气：").append(d.optString("weather")).append("\n\n## 当日日程\n");
            JSONArray arr = store.tasks();
            for (int i = 0; i < arr.length(); i++) { JSONObject t = arr.getJSONObject(i); if (selected.toString().equals(t.optString("date"))) sb.append("- ").append(t.optBoolean("done") ? "[x] " : "[ ] ").append(t.optString("time", "全天")).append(" ").append(t.optString("title")).append("\n"); }
            sb.append("\n## 手记\n").append(d.optString("text")).append("\n\n小确幸：").append(d.optString("gratitude")).append("\n");
            try { Files.writeString(ch.getSelectedFile().toPath(), sb.toString(), StandardCharsets.UTF_8); banner.show("已导出 Markdown 文件", true); }
            catch (Exception ex) { banner.show("导出失败：" + ex.getMessage(), false); }
        }

        void refreshGrid() {
            monthL.setText(month.getYear() + " 年 " + month.getMonthValue() + " 月");
            model.setRowCount(6);
            for (int r = 0; r < 6; r++) {
                for (int c = 0; c < 7; c++) {
                    int dayNum = r * 7 + c - month.atDay(1).getDayOfWeek().getValue() + 2;
                    if (dayNum >= 1 && dayNum <= month.lengthOfMonth()) {
                        LocalDate d = month.atDay(dayNum);
                        String ds = d.toString();
                        int cnt = 0; JSONArray arr = store.tasks();
                        for (int i = 0; i < arr.length(); i++) if (ds.equals(arr.getJSONObject(i).optString("date"))) cnt++;
                        model.setValueAt(dayNum + (cnt > 0 ? " · " + cnt + "项" : ""), r, c);
                    } else model.setValueAt("", r, c);
                }
            }
        }

        void refreshDetail() {
            dayTitle.setText("" + selected + "（" + selected.getDayOfWeek() + "）");
            taskModel.setRowCount(0);
            JSONArray arr = store.tasks();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject t = arr.getJSONObject(i);
                if (selected.toString().equals(t.optString("date"))) taskModel.addRow(new Object[]{t.optString("time", "全天"), t.optString("title"), t.optBoolean("done") ? "已完成" : "进行中"});
            }
            JSONObject d = store.getDiary(selected.toString());
            bodyArea.setText(d.optString("text")); bodyArea.setCaretPosition(0);
            gratitudeField.setText(d.optString("gratitude"));
            String mood = d.optString("mood"); for (int i = 0; i < moodBox.getItemCount(); i++) if (moodBox.getItemAt(i).equals(mood)) moodBox.setSelectedIndex(i);
            String w = d.optString("weather"); for (int i = 0; i < weatherBox.getItemCount(); i++) if (weatherBox.getItemAt(i).equals(w)) weatherBox.setSelectedIndex(i);
            grid.repaint();
        }

        @Override public void refresh() { refreshGrid(); refreshDetail(); }
    }

    /* ==================== 3. 专注与游戏厅 ==================== */
    static final class FocusPage extends JPanel implements Refreshable {
        final WhiteNoise noise;
        final DesktopStore store;
        int remainSec = 25 * 60; boolean running = false;
        JLabel timerL = Theme.label("25:00", Font.BOLD, 48, Theme.ink());
        JLabel noiseStatus = Theme.label("白噪音未播放", Font.BOLD, 12, Theme.soft());
        JLabel focusStat = Theme.label("", Font.PLAIN, 12, Theme.soft());
        JComboBox<String> noiseMode = new JComboBox<>(new String[]{"雨声", "白噪音", "低频棕噪", "林涧溪水"});
        JSlider vol = new JSlider(0, 80, 18);
        javax.swing.Timer timer;

        FocusPage(WhiteNoise noise, DesktopStore store) {
            this.noise = noise; this.store = store;
            setLayout(new BorderLayout(14, 0)); setOpaque(false);
            JPanel left = new Theme.Card(new GridBagLayout());
            left.setPreferredSize(new Dimension(310, 0));
            GridBagConstraints g = gbc(0, 0, 1, 0);
            g.gridwidth = 1;
            timerL.setHorizontalAlignment(SwingConstants.CENTER);
            left.add(timerL, g);
            JPanel presets = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 4)); presets.setOpaque(false);
            for (int m : new int[]{15, 25, 45, 60}) {
                JButton b = new Theme.PillButton(m + "分", Theme.deep(), Theme.ink());
                b.addActionListener(e -> { running = false; remainSec = m * 60; updateTimer(); }); presets.add(b);
            }
            left.add(presets, gbc(0, 1, 1, 0));
            JPanel ctrl = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 4)); ctrl.setOpaque(false);
            JButton start = new Theme.PillButton("开始 / 继续", Theme.INK, Theme.LIME); start.addActionListener(e -> { running = true; }); ctrl.add(start);
            JButton pause = new Theme.PillButton("暂停", Theme.deep(), Theme.ink()); pause.addActionListener(e -> { running = false; }); ctrl.add(pause);
            left.add(ctrl, gbc(0, 2, 1, 0));

            left.add(new JSeparator(), gbc(0, 3, 1, 0));
            left.add(Theme.label("桌面内置白噪音合成", Font.BOLD, 13, Theme.ink()), gbc(0, 4, 1, 0));
            left.add(noiseMode, gbc(0, 5, 1, 0));
            JPanel nbtns = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 4)); nbtns.setOpaque(false);
            JButton nplay = new Theme.PillButton("播放白噪音", Theme.TEAL, Color.WHITE); nplay.addActionListener(e -> { noise.start((String) noiseMode.getSelectedItem()); noise.setVolume(vol.getValue() / 100.0); noiseStatus.setText("正在播放：" + noise.getMode()); }); nbtns.add(nplay);
            JButton nstop = new Theme.PillButton("停止", Theme.deep(), Theme.ink()); nstop.addActionListener(e -> { noise.stop(); noiseStatus.setText("白噪音已停止"); }); nbtns.add(nstop);
            left.add(nbtns, gbc(0, 6, 1, 0));
            left.add(vol, gbc(0, 7, 1, 0));
            vol.addChangeListener(e -> { noise.setVolume(vol.getValue() / 100.0); });
            left.add(noiseStatus, gbc(0, 8, 1, 0));
            left.add(new JSeparator(), gbc(0, 9, 1, 0));
            left.add(focusStat, gbc(0, 10, 1, 0));

            add(left, BorderLayout.WEST);
            JPanel right = new JPanel(new BorderLayout(0, 8)); right.setOpaque(false);
            right.add(Theme.label("专注游戏厅 · 自适应大屏布局（舒尔特无需滑到底）", Font.BOLD, 15, Theme.ink()), BorderLayout.NORTH);
            right.add(new GamesPanel(), BorderLayout.CENTER);
            add(right, BorderLayout.CENTER);

            timer = new javax.swing.Timer(1000, e -> {
                if (running) {
                    remainSec--; updateTimer();
                    if (remainSec <= 0) {
                        running = false; remainSec = 25 * 60; updateTimer();
                        Toolkit.getDefaultToolkit().beep();
                        store.addFocusMinutes((int) 25);
                        refreshStats();
                        JOptionPane.showMessageDialog(this, "太棒了！本段专注完成，已记入累计专注统计。", "专注完成", JOptionPane.INFORMATION_MESSAGE);
                    }
                }
            });
            timer.start();
            refreshStats();
        }

        void updateTimer() { timerL.setText(String.format("%02d:%02d", remainSec / 60, remainSec % 60)); }
        void refreshStats() { focusStat.setText("<html><b>累计专注统计</b><br>累计分钟：" + store.focusMinutes() + " 分钟<br>白噪音可在后台持续播放</html>"); }
        @Override public void refresh() { updateTimer(); refreshStats(); }
    }

    /* ==================== 4. 速记拆解 ==================== */
    static final class CapturePage extends JPanel implements Refreshable {
        final DesktopStore store; final Banner banner;
        JTextArea input = new JTextArea("今天19:30去看电影《流浪地球》；明天下午3点开组会；后天上午10点去杭州旅行");
        final DefaultTableModel model = new DefaultTableModel(new String[]{"标题", "日期", "时间", "类型"}, 0) { public boolean isCellEditable(int r, int c) { return false; } };
        List<JSONObject> drafts = new ArrayList<>();

        CapturePage(DesktopStore store, Banner banner) {
            this.store = store; this.banner = banner;
            setLayout(new GridBagLayout()); setOpaque(false);
            JPanel top = new Theme.Card(new BorderLayout(0, 10));
            top.add(Theme.label("智能速记拆解（本地离线解析时间 / 日期 / 类型）", Font.BOLD, 17, Theme.ink()), BorderLayout.NORTH);
            input.setLineWrap(true); input.setFont(Theme.font(Font.PLAIN, 15));
            top.add(new JScrollPane(input), BorderLayout.CENTER);
            JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0)); bar.setOpaque(false);
            JButton p = new Theme.PillButton("开始拆解预览", Theme.INK, Theme.LIME); p.addActionListener(e -> preview()); bar.add(p);
            JButton add = new Theme.PillButton("确认全部加入日程", Theme.TEAL, Color.WHITE); add.addActionListener(e -> { for (JSONObject d : drafts) store.addTask(d); banner.show("已加入 " + drafts.size() + " 项任务", true); drafts.clear(); model.setRowCount(0); }); bar.add(add);
            JButton ex = new Theme.PillButton("填入示例", Theme.deep(), Theme.ink()); ex.addActionListener(e -> input.setText("今天晚上7点去看电影；明天上午9点半开会；12月31日去旅行；周五交高数作业")); bar.add(ex);
            top.add(bar, BorderLayout.SOUTH);
            add(top, gbc(0, 0, 1, 0.45));

            JPanel bottom = new Theme.Card(new BorderLayout(0, 8));
            bottom.add(Theme.label("拆解结果预览（确认无误后一键写入今天与日历）", Font.BOLD, 14, Theme.ink()), BorderLayout.NORTH);
            JTable t = new JTable(model); Theme.styleTable(t);
            bottom.add(new JScrollPane(t), BorderLayout.CENTER);
            add(bottom, gbc(0, 1, 1, 0.55));
        }

        void preview() {
            drafts = parseQuickText(input.getText());
            model.setRowCount(0);
            for (JSONObject d : drafts) model.addRow(new Object[]{d.optString("title"), d.optString("date"), d.optString("time", "全天"), Theme.niceType(d.optString("type"))});
        }
        @Override public void refresh() {}
    }

    /* ==================== 5. 像素小镇 ==================== */
    static final class TownPage extends JPanel implements Refreshable {
        final TownPanel town; final DesktopStore store;
        JLabel hint = Theme.label("", Font.PLAIN, 12, Theme.soft());

        TownPage(DesktopStore store) {
            this.store = store;
            setLayout(new BorderLayout(12, 0)); setOpaque(false);
            town = new TownPanel(store);
            add(town, BorderLayout.CENTER);
            JPanel side = new Theme.Card(new BorderLayout(0, 10));
            side.setPreferredSize(new Dimension(250, 0));
            side.add(Theme.label("小镇快速导览", Font.BOLD, 15, Theme.ink()), BorderLayout.NORTH);
            JPanel btns = new JPanel(); btns.setLayout(new BoxLayout(btns, BoxLayout.Y_AXIS)); btns.setOpaque(false);
            for (Object[] q : new Object[][]{{"中心广场喷泉", 236f, 186f}, {"木工坊门口", 46f, 126f}, {"朝夕火车站", 1025f, 126f}, {"镜湖草坪影院", 1030f, 238f}, {"旅行出发站台", 832f, 206f}}) {
                JButton b = new Theme.PillButton((String) q[0], Theme.deep(), Theme.ink());
                float x = (Float) q[1], y = (Float) q[2];
                b.setMaximumSize(new Dimension(220, 36)); b.setAlignmentX(0f);
                b.addActionListener(e -> town.jumpTo(x, y)); btns.add(b);
                btns.add(Box.createVerticalStrut(8));
            }
            side.add(btns, BorderLayout.CENTER);
            hint.setText("<html>联动真实世界：<br>· 今天有「电影」任务时，镜湖北岸会出现露天影院与银幕座椅。<br>· 今天有「旅行」任务时，东侧大道会出现出发站台。<br>· 普通作业/会议不会触发，避免打扰小镇。</html>");
            side.add(hint, BorderLayout.SOUTH);
            add(side, BorderLayout.EAST);
        }
        @Override public void refresh() { town.repaint(); }
    }

    /* ==================== 6. 账号与多设备管理 ==================== */
    static final class AccountPage extends JPanel implements Refreshable {
        final DesktopStore store; final CloudApi api; final Banner banner;
        JPanel rootCards = new JPanel(new CardLayout());
        JTextField emailF = new JTextField(), nameF = new JTextField(), stageF = new JTextField(), codeF = new JTextField(), emojiF = new JTextField("🐰");
        JPasswordField passF = new JPasswordField();
        JLabel loginStatus = Theme.label("", Font.PLAIN, 12, Theme.soft());
        String verificationId = "";
        JLabel loggedInfo = Theme.label("", Font.BOLD, 14, Theme.TEAL);
        JLabel syncStatus = Theme.label("自动同步已开启（每 60 秒心跳检查）", Font.PLAIN, 12, Theme.soft());
        JCheckBox autoSyncBox = new JCheckBox("启用后台自动同步（昵称、头像、任务与日程本）", true);
        final DefaultTableModel devModel = new DefaultTableModel(new String[]{"设备", "平台/系统", "版本", "最后活跃", "状态", "备注"}, 0) { public boolean isCellEditable(int r, int c) { return false; } };
        final JTable devTable = new JTable(devModel);
        List<CloudApi.DeviceRow> devRows = new ArrayList<>();
        long lastDevRefresh = 0;

        AccountPage(DesktopStore store, CloudApi api, Banner banner) {
            this.store = store; this.api = api; this.banner = banner;
            setLayout(new BorderLayout()); setOpaque(false);
            rootCards.add(buildLoginCard(), "guest");
            rootCards.add(buildLoggedCard(), "user");
            add(rootCards, BorderLayout.CENTER);
            refresh();
        }

        JComponent buildLoginCard() {
            JPanel outer = new JPanel(new GridBagLayout()); outer.setOpaque(false);
            JPanel c = new Theme.Card(new BorderLayout(0, 12));
            c.setPreferredSize(new Dimension(580, 560));
            JLabel h = Theme.label("登录 / 注册朝夕云端账号", Font.BOLD, 22, Theme.ink());
            JLabel intro = Theme.label("一个邮箱可同时登录多台手机、平板和电脑。登录后昵称、头像、任务与日程本自动同步。", Font.PLAIN, 12, Theme.soft());
            JPanel north = new JPanel(new GridLayout(2, 1, 0, 8)); north.setOpaque(false);
            north.add(h); north.add(intro);
            c.add(north, BorderLayout.NORTH);

            JPanel form = new JPanel(); form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS)); form.setOpaque(false);
            emailF.setText(api.email());
            JPanel r1 = Theme.formRow("邮箱", emailF); r1.setMaximumSize(new Dimension(540, 38)); form.add(r1); form.add(Box.createVerticalStrut(10));
            passF.setText("");
            JPanel r2 = Theme.formRow("密码", passF); r2.setMaximumSize(new Dimension(540, 38)); form.add(r2); form.add(Box.createVerticalStrut(10));
            JPanel codeRow = new JPanel(new BorderLayout(8, 0)); codeRow.setOpaque(false);
            codeRow.add(codeF, BorderLayout.CENTER);
            JButton otp = new Theme.PillButton("发验证码", Theme.deep(), Theme.ink());
            otp.addActionListener(ev -> {
                String em = emailF.getText();
                async(() -> {
                    try { String vid = api.sendOtp(em, false); SwingUtilities.invokeLater(() -> { verificationId = vid; loginStatus.setText("验证码已发送，请查收邮箱（10 分钟内有效）"); }); }
                    catch (Exception ex) { SwingUtilities.invokeLater(() -> loginStatus.setText(ex.getMessage())); }
                });
            });
            codeRow.add(otp, BorderLayout.EAST);
            JPanel r3 = Theme.formRow("邮箱验证码", codeRow); r3.setMaximumSize(new Dimension(540, 38)); form.add(r3); form.add(Box.createVerticalStrut(16));

            JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0)); btns.setOpaque(false);
            JButton login = new Theme.PillButton("登录", Theme.INK, Theme.LIME);
            login.addActionListener(ev -> runAuth(0)); btns.add(login);
            JButton reg = new Theme.PillButton("注册并登录", Theme.TEAL, Color.WHITE);
            reg.addActionListener(ev -> runAuth(1)); btns.add(reg);
            JButton rp = new Theme.PillButton("重置密码", Theme.deep(), Theme.ink());
            rp.addActionListener(ev -> runAuth(2)); btns.add(rp);
            form.add(btns);
            c.add(form, BorderLayout.CENTER);

            JPanel south = new JPanel(new BorderLayout()); south.setOpaque(false);
            south.add(loginStatus, BorderLayout.NORTH);
            south.add(Theme.label("提示：本机日程数据始终保存在本地，云端仅在你主动同步时合并。", Font.PLAIN, 11, Theme.soft()), BorderLayout.SOUTH);
            c.add(south, BorderLayout.SOUTH);
            outer.add(c);
            return outer;
        }

        void runAuth(int mode) {
            String em = emailF.getText(), pass = new String(passF.getPassword()), code = codeF.getText();
            loginStatus.setText("正在连接云服务…");
            async(() -> {
                try {
                    if (mode == 0) api.signIn(em, pass);
                    else if (mode == 1) {
                        if (verificationId.isBlank() || code.length() != 6) throw new CloudApi.CloudException("请先点「发验证码」并填入 6 位验证码");
                        api.register(em, code, pass, verificationId);
                    } else {
                        if (verificationId.isBlank() || code.length() != 6) throw new CloudApi.CloudException("重置密码需先发送并填入 6 位验证码");
                        api.resetPassword(em, code, verificationId, pass);
                    }
                    try { api.fullSync(true); } catch (Exception ignored) {}
                    SwingUtilities.invokeLater(() -> { refresh(); banner.show("已登录云端账号，数据同步完成", true); });
                } catch (Exception ex) { SwingUtilities.invokeLater(() -> loginStatus.setText(ex.getMessage())); }
            });
        }

        JComponent buildLoggedCard() {
            JPanel p = new JPanel(new GridBagLayout()); p.setOpaque(false);
            JPanel top = new Theme.Card(new BorderLayout(10, 0));
            loggedInfo.setText("已登录：" + api.email());
            JButton logout = new Theme.PillButton("退出本机登录", new Color(0xFDE8E4), new Color(0xB23617));
            logout.addActionListener(e -> async(() -> { try { api.signOut(); } catch (Exception ignored) {} SwingUtilities.invokeLater(this::refresh); }));
            top.add(loggedInfo, BorderLayout.WEST); top.add(logout, BorderLayout.EAST);
            p.add(top, gbc(0, 0, 1, 0)); p.getComponent(0).setPreferredSize(null);
            ((GridBagConstraints) ((GridBagLayout) p.getLayout()).getConstraints(p.getComponent(0))).gridwidth = 2;

            // 资料同步卡
            JPanel prof = new Theme.Card(new GridLayout(0, 1, 8, 8));
            prof.add(Theme.label("昵称 / 头像 / 学段全量云同步", Font.BOLD, 15, Theme.ink()));
            prof.add(Theme.formRow("昵称", nameF));
            prof.add(Theme.formRow("头像 emoji", emojiF));
            prof.add(Theme.formRow("学段", stageF));
            JButton saveProf = new Theme.PillButton("保存资料并同步到云端", Theme.INK, Theme.LIME);
            saveProf.addActionListener(e -> {
                String nm = nameF.getText(), em = emojiF.getText(), st = stageF.getText();
                async(() -> {
                    try { api.pushProfile(nm, em, st); SwingUtilities.invokeLater(() -> banner.show("昵称与头像已同步到云端，其他设备将自动更新", true)); }
                    catch (Exception ex) { SwingUtilities.invokeLater(() -> banner.show(ex.getMessage(), false)); }
                });
            });
            prof.add(saveProf);
            p.add(prof, gbc(0, 1, 1, 0));

            // 多设备同步卡
            JPanel sync = new Theme.Card(new BorderLayout(0, 10));
            JPanel syncTop = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0)); syncTop.setOpaque(false);
            syncTop.add(autoSyncBox);
            syncTop.add(syncStatus);
            sync.add(syncTop, BorderLayout.NORTH);
            Theme.styleTable(devTable);
            sync.add(new JScrollPane(devTable), BorderLayout.CENTER);
            JPanel dbtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)); dbtns.setOpaque(false);
            JButton ref = new Theme.PillButton("刷新设备列表", Theme.deep(), Theme.ink()); ref.addActionListener(e -> loadDevices(true)); dbtns.add(ref);
            JButton kick = new Theme.PillButton("远程下线选中设备", new Color(0xFDE8E4), new Color(0xB23617)); kick.addActionListener(e -> kickSelected()); dbtns.add(kick);
            JButton kickOthers = new Theme.PillButton("下线所有其他设备", Theme.TEAL, Color.WHITE); kickOthers.addActionListener(e -> kickAllOthers()); dbtns.add(kickOthers);
            JButton full = new Theme.PillButton("立即全量同步数据", Theme.INK, Theme.LIME);
            full.addActionListener(e -> runFullSync()); dbtns.add(full);
            sync.add(dbtns, BorderLayout.SOUTH);
            p.add(sync, gbc(1, 1, 1.3, 0.7));

            JPanel bottom = new Theme.Card(new BorderLayout());
            bottom.add(Theme.label("多设备说明：登录采用每设备独立会话，彼此不互踢。远程下线写入设备表后，对方设备下次心跳会自动退出。", Font.PLAIN, 12, Theme.soft()), BorderLayout.CENTER);
            p.add(bottom, gbc(0, 2, 1, 0));
            return p;
        }

        void runFullSync() {
            syncStatus.setText("正在全量同步…");
            async(() -> {
                try { String m = api.fullSync(true); SwingUtilities.invokeLater(() -> { syncStatus.setText(m); refresh(); banner.show(m, true); }); }
                catch (Exception ex) { SwingUtilities.invokeLater(() -> { syncStatus.setText(ex.getMessage()); banner.show(ex.getMessage(), false); }); }
            });
        }

        void loadDevices(boolean showMsg) {
            lastDevRefresh = System.currentTimeMillis();
            async(() -> {
                try {
                    List<CloudApi.DeviceRow> list = api.listDevices();
                    SwingUtilities.invokeLater(() -> { devRows = list; renderDevTable(); if (showMsg) banner.show("设备列表已刷新，共 " + list.size() + " 台", true); });
                } catch (Exception ex) { SwingUtilities.invokeLater(() -> syncStatus.setText(ex.getMessage())); }
            });
        }

        void renderDevTable() {
            devModel.setRowCount(0);
            String myId = api.deviceId();
            for (CloudApi.DeviceRow d : devRows) {
                String last = d.lastSeen > 0 ? new java.text.SimpleDateFormat("MM-dd HH:mm").format(new Date(d.lastSeen)) : "—";
                devModel.addRow(new Object[]{d.name, d.platform + " · " + d.os, "v" + d.version, last, d.active ? "在线" : "已下线", d.id.equals(myId) ? "本机" : ""});
            }
        }

        void kickSelected() {
            int r = devTable.getSelectedRow();
            if (r < 0 || r >= devRows.size()) { banner.show("请先选中要下线的其他设备行", false); return; }
            CloudApi.DeviceRow d = devRows.get(r);
            if (d.id.equals(api.deviceId())) { banner.show("要退出本机请点右上角「退出本机登录」", false); return; }
            async(() -> { try { api.setDeviceActive(d.id, false); SwingUtilities.invokeLater(() -> { loadDevices(false); banner.show("已下线设备：" + d.name, true); }); } catch (Exception ex) { SwingUtilities.invokeLater(() -> banner.show(ex.getMessage(), false)); } });
        }

        void kickAllOthers() {
            async(() -> {
                try { for (CloudApi.DeviceRow d : devRows) if (d.active && !d.id.equals(api.deviceId())) api.setDeviceActive(d.id, false); SwingUtilities.invokeLater(() -> { loadDevices(false); banner.show("已请求下线所有其他设备", true); }); }
                catch (Exception ex) { SwingUtilities.invokeLater(() -> banner.show(ex.getMessage(), false)); }
            });
        }

        @Override public void refresh() {
            boolean in = api.hasSession();
            CardLayout cl = (CardLayout) rootCards.getLayout();
            if (in) {
                cl.show(rootCards, "user");
                loggedInfo.setText("已登录云端账号：" + api.email());
                JSONObject meta = store.snapshot().getJSONObject("meta");
                nameF.setText(meta.optString("profileName", "Banana"));
                emojiF.setText(meta.optString("profileEmoji", "🐰"));
                stageF.setText(meta.optString("profileStage", ""));
                autoSyncBox.setSelected(meta.optBoolean("autoSync", true));
                if (System.currentTimeMillis() - lastDevRefresh > 25_000) loadDevices(false);
            } else cl.show(rootCards, "guest");
        }
    }

    /* ==================== 7. 用户反馈 ==================== */
    static final class FeedbackPage extends JPanel implements Refreshable {
        final CloudApi api; final Banner banner;
        JComboBox<String> catBox = new JComboBox<>(new String[]{"bug - Bug / 闪退反馈", "feature - 新功能推荐", "experience - 使用体验优化"});
        JTextField titleF = new JTextField(), contactF = new JTextField();
        JTextArea body = new JTextArea();
        JLabel result = Theme.label(" ", Font.BOLD, 13, Theme.TEAL);
        JCheckBox includeCrash = new JCheckBox("附带本机异常日志（如有）", true);

        FeedbackPage(CloudApi api, Banner banner) {
            this.api = api; this.banner = banner;
            setLayout(new GridBagLayout()); setOpaque(false);
            JPanel c = new Theme.Card(new BorderLayout(0, 12));
            JPanel header = new JPanel(new GridLayout(2, 1, 0, 8)); header.setOpaque(false);
            header.add(Theme.label("用户反馈中心（直接上传至云端数据库）", Font.BOLD, 20, Theme.ink()));
            header.add(Theme.label("反馈会写入云数据库 feedback 表供开发者查看处理；支持未登录直接提交。", Font.PLAIN, 12, Theme.soft()));
            c.add(header, BorderLayout.NORTH);

            JPanel form = new JPanel(); form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS)); form.setOpaque(false);
            JPanel r1 = Theme.formRow("反馈类型", catBox); r1.setMaximumSize(new Dimension(900, 38)); form.add(r1); form.add(Box.createVerticalStrut(10));
            JPanel r2 = Theme.formRow("标题（选填）", titleF); r2.setMaximumSize(new Dimension(900, 38)); form.add(r2); form.add(Box.createVerticalStrut(10));
            body.setRows(8); body.setLineWrap(true); body.setFont(Theme.font(Font.PLAIN, 14));
            JPanel bodyRow = new JPanel(new BorderLayout(12, 0)); bodyRow.setOpaque(false);
            JLabel bl = Theme.label("详细内容", Font.BOLD, 13, Theme.ink()); bl.setPreferredSize(new Dimension(108, 30)); bl.setVerticalAlignment(SwingConstants.TOP);
            bodyRow.add(bl, BorderLayout.WEST); bodyRow.add(new JScrollPane(body), BorderLayout.CENTER);
            bodyRow.setPreferredSize(new Dimension(800, 150)); bodyRow.setMaximumSize(new Dimension(900, 170));
            form.add(bodyRow); form.add(Box.createVerticalStrut(10));
            JPanel r3 = Theme.formRow("联系方式（选填）", contactF); r3.setMaximumSize(new Dimension(900, 38)); form.add(r3); form.add(Box.createVerticalStrut(12));

            String sysInfo = "自动附带：Windows PC · 系统 " + System.getProperty("os.version") + " · 屏幕 " + Toolkit.getDefaultToolkit().getScreenSize().width + "x" + Toolkit.getDefaultToolkit().getScreenSize().height + " · 桌面版 v" + DesktopStore.VERSION;
            JPanel info = new JPanel(new GridLayout(2, 1, 0, 4)); info.setOpaque(false);
            info.add(Theme.label(sysInfo, Font.PLAIN, 11, Theme.soft())); info.add(includeCrash);
            form.add(info); form.add(Box.createVerticalStrut(12));
            JButton send = new Theme.PillButton("上传反馈到云端", Theme.INK, Theme.LIME);
            send.setMaximumSize(new Dimension(260, 44)); send.setAlignmentX(Component.LEFT_ALIGNMENT);
            form.add(send);
            c.add(form, BorderLayout.CENTER);

            JPanel bottom = new JPanel(new BorderLayout()); bottom.setOpaque(false); bottom.add(result, BorderLayout.WEST);
            c.add(bottom, BorderLayout.SOUTH);
            send.addActionListener(e -> {
                String cat = catBox.getSelectedItem().toString().substring(0, 7).trim();
                String title = titleF.getText(), content = body.getText(), contact = contactF.getText();
                String tmpCrash = null;
                if (includeCrash.isSelected()) {
                    try { File f = new File(DesktopStore.DATA_DIR, "crash.log"); if (f.isFile()) tmpCrash = Files.readString(f.toPath(), StandardCharsets.UTF_8); } catch (Exception ignored) {}
                }
                final String crash = tmpCrash;
                result.setForeground(Theme.TEAL); result.setText("正在上传到云端…");
                async(() -> {
                    try { api.submitFeedback(cat, title, content, contact, crash); SwingUtilities.invokeLater(() -> { result.setText("已成功上传到云端反馈库，感谢你的反馈！"); titleF.setText(""); body.setText(""); }); }
                    catch (Exception ex) { SwingUtilities.invokeLater(() -> { result.setForeground(new Color(0xB23617)); result.setText("上传失败：" + ex.getMessage()); }); }
                });
            });
            GridBagConstraints g = gbc(0, 0, 1, 1); g.fill = GridBagConstraints.BOTH;
            add(c, g);
        }
        @Override public void refresh() {}
    }

    /* ==================== 8. 设置与数据管理 ==================== */
    static final class SettingsPage extends JPanel implements Refreshable {
        final DesktopStore store; final Runnable onThemeChange; final Banner banner; final LanHost lan;
        JLabel dataDirL;

        SettingsPage(DesktopStore store, Runnable onThemeChange, Banner banner, LanHost lan) {
            this.store = store; this.onThemeChange = onThemeChange; this.banner = banner; this.lan = lan;
            setLayout(new GridBagLayout()); setOpaque(false);
            JPanel c = new Theme.Card(new GridBagLayout());
            GridBagConstraints g = gbc(0, 0, 1, 0); g.fill = GridBagConstraints.HORIZONTAL; g.insets = new Insets(9, 12, 9, 12);
            c.add(Theme.label("数据、显示与局域网设置", Font.BOLD, 20, Theme.ink()), g); g.gridy++;

            JSpinner fontSp = new JSpinner(new SpinnerNumberModel(Theme.fontDelta, -3, 8, 1));
            fontSp.addChangeListener(e -> { Theme.fontDelta = (Integer) fontSp.getValue(); Theme.applyPalette(SwingUtilities.getWindowAncestor(this)); onThemeChange.run(); });
            c.add(Theme.formRow("全局字号微调", fontSp), g); g.gridy++;

            JCheckBox darkBox = new JCheckBox("深色护眼主题（切换后立即重绘界面）", Theme.dark);
            darkBox.addActionListener(e -> { Theme.dark = darkBox.isSelected(); onThemeChange.run(); });
            c.add(darkBox, g); g.gridy++;

            JCheckBox lanBox = new JCheckBox("开启局域网「一起专注」同服端口（开启后系统可能提示防火墙授权）", false);
            lanBox.addActionListener(e -> { if (lanBox.isSelected()) { lan.start(); banner.show("局域网同服已开启：" + lan.address(), true); } else { lan.stop(); banner.show("局域网同服已关闭", true); } });
            c.add(lanBox, g); g.gridy++;
            c.add(Theme.label("局域网同服地址：" + lan.address(), Font.PLAIN, 12, Theme.TEAL), g); g.gridy++;

            dataDirL = Theme.label("数据保存目录：" + DesktopStore.DATA_DIR.getAbsolutePath(), Font.PLAIN, 12, Theme.soft());
            JPanel pathRow = new JPanel(new BorderLayout(10, 0)); pathRow.setOpaque(false);
            pathRow.add(dataDirL, BorderLayout.CENTER);
            JButton openDir = new Theme.PillButton("打开文件夹", Theme.deep(), Theme.ink());
            openDir.addActionListener(e -> { try { Desktop.getDesktop().open(DesktopStore.DATA_DIR); } catch (Exception ex) { banner.show(ex.getMessage(), false); } });
            pathRow.add(openDir, BorderLayout.EAST);
            c.add(pathRow, g); g.gridy++;

            JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0)); btns.setOpaque(false);
            JButton exp = new Theme.PillButton("导出完整 JSON 备份", Theme.INK, Theme.LIME);
            exp.addActionListener(e -> {
                JFileChooser ch = new JFileChooser(); ch.setSelectedFile(new File("Zhaoxi-Backup-" + LocalDate.now() + ".json"));
                if (ch.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                    try { Files.writeString(ch.getSelectedFile().toPath(), store.snapshot().toString(2), StandardCharsets.UTF_8); banner.show("备份已导出", true); }
                    catch (Exception ex) { banner.show("导出失败：" + ex.getMessage(), false); }
                }
            });
            JButton imp = new Theme.PillButton("从 JSON 备份恢复", Theme.deep(), Theme.ink());
            imp.addActionListener(e -> {
                JFileChooser ch = new JFileChooser();
                if (ch.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
                try {
                    String txt = Files.readString(ch.getSelectedFile().toPath(), StandardCharsets.UTF_8);
                    JSONObject o = new JSONObject(txt);
                    JSONArray ts = o.optJSONArray("tasks");
                    if (ts != null) store.mergeTasksAndDiary(ts, o.optJSONArray("diary"), o.optJSONArray("checkins"));
                    banner.show("备份数据已合并恢复", true);
                } catch (Exception ex) { banner.show("导入失败：" + ex.getMessage(), false); }
            });
            btns.add(exp); btns.add(imp);
            c.add(btns, g); g.gridy++;
            c.add(Theme.label("关于朝夕桌面版 v2.15.0 · 原生桌面多栏界面 · 内置游戏厅与白噪音 · 云端多端互通", Font.BOLD, 12, Theme.ink()), g); g.gridy++;
            c.add(Theme.label("快捷键：Ctrl+1~8 切换页面 · Ctrl+N 快速新建 · F5 刷新 · F11 全屏", Font.PLAIN, 12, Theme.soft()), g);
            add(c, gbc(0, 0, 1, 1));
        }
        @Override public void refresh() {}
    }
}
