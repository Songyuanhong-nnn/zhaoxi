package zhaoxi.desktop;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;

/** 桌面原生可玩游戏厅：舒尔特方格（自适应正方形画布，零滚动）、2048（键盘方向键）、色词干扰。 */
public final class GamesPanel extends JPanel {
    public GamesPanel() {
        super(new BorderLayout());
        setOpaque(false);
        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(Theme.font(Font.BOLD, 13));
        tabs.addTab("舒尔特方格", new SchulteGame());
        tabs.addTab("2048 数字合成", new Game2048());
        tabs.addTab("色词干扰训练", new StroopGame());
        add(tabs, BorderLayout.CENTER);
    }

    // ==================== 舒尔特方格 ====================
    static final class SchulteGame extends JPanel {
        int size = 4, variant = 0, next = 1, stage = 1, errors = 0, best = 0;
        List<Integer> nums = new ArrayList<>();
        Set<Integer> done = new HashSet<>();
        long startMs = 0, elapsed = 0;
        boolean running = false, finished = false;
        int wrongIdx = -1, tapIdx = -1;
        long wrongUntil = 0, tapUntil = 0;
        List<JButton> sizeBtns = new ArrayList<>(), variantBtns = new ArrayList<>();
        JLabel statLabel = Theme.label("", Font.BOLD, 13, Theme.ink());
        JLabel msgLabel = Theme.label("选择规模与玩法，点击「开始」挑战。支持鼠标点格与数字键参考。", Font.PLAIN, 12, Theme.soft());
        javax.swing.Timer timer;
        JPanel canvasWrap = new JPanel(new GridBagLayout());
        SchulteCanvas canvas = new SchulteCanvas();

        SchulteGame() {
            super(new BorderLayout(14, 0));
            setOpaque(false);
            for (int i = 1; i <= 16; i++) nums.add(i);
            resetGrid(4, 0, false);

            JPanel left = new Theme.Card(new GridBagLayout());
            left.setPreferredSize(new Dimension(270, 0));
            GridBagConstraints g = new GridBagConstraints();
            g.gridx = 0; g.fill = GridBagConstraints.HORIZONTAL; g.weightx = 1; g.insets = new Insets(4, 0, 4, 0);

            left.add(Theme.label("规模（点击即时切换）", Font.BOLD, 13, Theme.ink()), g);
            JPanel sizeRow = new JPanel(new GridLayout(1, 4, 5, 0));
            sizeRow.setOpaque(false);
            for (int n : new int[]{3, 4, 5, 6}) {
                JButton b = new Theme.PillButton(n + "×" + n, Theme.deep(), Theme.ink());
                b.setFont(Theme.font(Font.BOLD, 12)); b.setBorder(new javax.swing.border.EmptyBorder(8, 4, 8, 4));
                int nn = n;
                b.addActionListener(e -> { resetGrid(nn, variant, running || finished); });
                sizeBtns.add(b);
                sizeRow.add(b);
            }
            left.add(sizeRow, g);

            left.add(Theme.label("玩法模式", Font.BOLD, 13, Theme.ink()), g);
            String[] vs = {"正序 1→N", "倒序 N→1", "先奇后偶"};
            for (int i = 0; i < 3; i++) {
                JButton b = new Theme.PillButton(vs[i], i == 0 ? Theme.TEAL : Theme.deep(), i == 0 ? Color.WHITE : Theme.ink());
                b.setFont(Theme.font(Font.BOLD, 12));
                int vv = i;
                b.addActionListener(e -> resetGrid(size, vv, running || finished));
                variantBtns.add(b);
                left.add(b, g);
            }
            left.add(new JSeparator(), g);
            g.fill = GridBagConstraints.BOTH; g.weighty = 1;
            JPanel infoBox = new JPanel(new BorderLayout(0, 8));
            infoBox.setOpaque(false);
            statLabel.setVerticalAlignment(SwingConstants.TOP);
            statLabel.setHorizontalAlignment(SwingConstants.LEFT);
            infoBox.add(statLabel, BorderLayout.NORTH);
            msgLabel.setVerticalTextPosition(SwingConstants.TOP);
            msgLabel.setHorizontalTextPosition(SwingConstants.CENTER);
            infoBox.add(msgLabel, BorderLayout.CENTER);
            left.add(infoBox, g);

            g.weighty = 0; g.fill = GridBagConstraints.HORIZONTAL;
            JButton startBtn = new Theme.PillButton("开始 / 重开本局", new Color(0x14231D), Theme.LIME);
            startBtn.addActionListener(e -> startGame());
            left.add(startBtn, g);
            JButton nextBtn = new Theme.PillButton("下一关进阶 ›", new Color(0x2F8F83), Color.WHITE);
            nextBtn.addActionListener(e -> { size = Math.min(6, size + 1); resetGrid(size, variant, true); startGame(); });
            left.add(nextBtn, g);

            add(left, BorderLayout.WEST);
            canvasWrap.setOpaque(false);
            canvasWrap.add(canvas);
            add(canvasWrap, BorderLayout.CENTER);

            timer = new javax.swing.Timer(80, e -> { if (running) { elapsed = System.currentTimeMillis() - startMs; updateInfo(); } });
            timer.start();
            updateInfo();
        }

        void resetGrid(int n, int v, boolean autoStart) {
            size = n; variant = v; errors = 0; done.clear(); wrongIdx = -1;
            next = v == 1 ? n * n : 1;
            nums.clear();
            for (int i = 1; i <= n * n; i++) nums.add(i);
            Collections.shuffle(nums, new Random());
            elapsed = 0; finished = false; running = autoStart;
            if (autoStart) startMs = System.currentTimeMillis();
            for (int i = 0; i < sizeBtns.size(); i++) { boolean on = (i + 3) == size; ((Theme.PillButton) sizeBtns.get(i)).setColors(on ? Theme.INK : Theme.deep(), on ? Theme.LIME : Theme.ink()); }
            for (int i = 0; i < variantBtns.size(); i++) { boolean on = i == variant; ((Theme.PillButton) variantBtns.get(i)).setColors(on ? Theme.TEAL : Theme.deep(), on ? Color.WHITE : Theme.ink()); }
            updateInfo(); canvas.repaint();
        }

        void startGame() { resetGrid(size, variant, true); }

        int expected() { return variant == 1 ? size * size - done.size() : (variant == 2 ? expectedOddEven() : done.size() + 1); }
        int expectedOddEven() {
            int total = size * size;
            if (done.size() < (total + 1) / 2) return done.size() * 2 + 1;
            return (done.size() - (total + 1) / 2) * 2 + 2;
        }

        void onCell(int idx) {
            if (!running || idx < 0 || idx >= nums.size()) return;
            int val = nums.get(idx);
            if (val == expected()) {
                done.add(val);
                tapIdx = idx; tapUntil = System.currentTimeMillis() + 180;
                if (done.size() == size * size) {
                    running = false; finished = true; elapsed = System.currentTimeMillis() - startMs;
                    msgLabel.setText("<html>🎉 通关成功！用时 <b>" + String.format("%.2f", elapsed / 1000.0) + "s</b>，失误 " + errors + " 次。<br>可点「下一关进阶」继续挑战。</html>");
                }
            } else {
                errors++; wrongIdx = idx; wrongUntil = System.currentTimeMillis() + 220;
            }
            updateInfo(); canvas.repaint();
        }

        void updateInfo() {
            String txt = running ? "下一个：" + expected() : (finished ? "已通关" : "准备就绪");
            statLabel.setText("<html><div style='font-size:16px'><b>" + txt + "</b></div><br>用时 " + String.format("%.1fs", elapsed / 1000.0) + "<br>失误 " + errors + " 次<br>最佳纪录 " + (best > 0 ? String.format("%.1fs", best / 1000.0) : "—") + "<br><br><span style='color:#5E6A64'>系统模式：" + System.getProperty("os.name") + "</span></div>");
            if (!finished) msgLabel.setText(running ? "按顺序点击数字；随时点左侧切换规模或模式直接开新局。" : "点击「开始本局」开始计时挑战。");
            if (System.currentTimeMillis() > wrongUntil) wrongIdx = -1;
            if (System.currentTimeMillis() > tapUntil) tapIdx = -1;
        }

        final class SchulteCanvas extends JPanel {
            SchulteCanvas() {
                setOpaque(false);
                setPreferredSize(new Dimension(480, 480));
                addMouseListener(new MouseAdapter() {
                    @Override public void mousePressed(MouseEvent e) {
                        int n = size;
                        int side = Math.min(getWidth() - 24, getHeight() - 24);
                        int x0 = (getWidth() - side) / 2, y0 = (getHeight() - side) / 2;
                        if (e.getX() < x0 || e.getX() > x0 + side || e.getY() < y0 || e.getY() > y0 + side) return;
                        int col = (int) ((e.getX() - x0) * n / side);
                        int row = (int) ((e.getY() - y0) * n / side);
                        if (!running && !finished) startGame();
                        else onCell(row * n + col);
                    }
                });
            }
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int side = Math.min(getWidth() - 16, getHeight() - 16);
                int x0 = (getWidth() - side) / 2, y0 = (getHeight() - side) / 2;
                g2.setColor(Theme.card());
                g2.fillRoundRect(x0, y0, side, side, 22, 22);
                g2.setColor(Theme.line());
                g2.drawRoundRect(x0, y0, side, side, 22, 22);
                int pad = 14;
                int inner = side - pad * 2;
                int n = size;
                int gap = 6;
                int cell = (inner - gap * (n - 1)) / n;
                Font numFont = Theme.font(Font.BOLD, Math.max(12, Math.min(38, cell * 46 / 100)));
                g2.setFont(numFont);
                for (int r = 0; r < n; r++) for (int c = 0; c < n; c++) {
                    int idx = r * n + c;
                    int v = nums.get(idx);
                    boolean d = done.contains(v), w = wrongIdx == idx;
                    int cx = x0 + pad + c * (cell + gap), cy = y0 + pad + r * (cell + gap);
                    g2.setColor(d ? new Color(0xBFE8DC) : (w ? new Color(0xFFE0D6) : (Theme.dark ? new Color(0x2E423A) : new Color(0xF5F2EA))));
                    g2.fillRoundRect(cx, cy, cell, cell, 14, 14);
                    g2.setColor(d ? Theme.TEAL : (w ? new Color(0xC2401E) : Theme.line()));
                    g2.drawRoundRect(cx, cy, cell, cell, 14, 14);
                    g2.setColor(d ? Theme.TEAL : (w ? new Color(0xC2401E) : Theme.ink()));
                    FontMetrics fm = g2.getFontMetrics();
                    g2.drawString(String.valueOf(v), cx + (cell - fm.stringWidth(String.valueOf(v))) / 2, cy + (cell - fm.getHeight()) / 2 + fm.getAscent());
                }
                if (!running && !finished) {
                    g2.setColor(new Color(20, 35, 29, 45));
                    g2.fillRoundRect(x0, y0, side, side, 22, 22);
                    g2.setColor(new Color(0x14231D));
                    g2.fillRoundRect(x0 + side / 2 - 70, y0 + side / 2 - 26, 140, 52, 26, 26);
                    g2.setColor(Theme.LIME);
                    g2.setFont(Theme.font(Font.BOLD, 17));
                    String s = "开始 " + size + "×" + size;
                    FontMetrics fm = g2.getFontMetrics();
                    g2.drawString(s, x0 + side / 2 - fm.stringWidth(s) / 2, y0 + side / 2 + 7);
                }
                g2.dispose();
            }
        }
    }

    // ==================== 2048 ====================
    static final class Game2048 extends JPanel {
        int[][] board = new int[4][4];
        int score = 0, best = 0;
        JButton[] btns = new JButton[16];
        JLabel scoreL = Theme.label("", Font.BOLD, 14, Theme.ink());
        JButton[][] dirBtns = new JButton[3][3];

        Game2048() {
            super(new BorderLayout(14, 0));
            setOpaque(false);
            JPanel card = new Theme.Card(new BorderLayout(0, 12));
            JPanel grid = new JPanel(new GridLayout(4, 4, 8, 8));
            grid.setOpaque(false);
            grid.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
            for (int i = 0; i < 16; i++) {
                JButton b = new JButton("0");
                b.setFont(Theme.font(Font.BOLD, 28));
                b.setFocusable(false);
                grid.add(b); btns[i] = b;
            }
            card.add(grid, BorderLayout.CENTER);
            JPanel side = new Theme.Card(new BorderLayout(0, 10));
            side.setPreferredSize(new Dimension(230, 0));
            scoreL.setText("得分 0 · 最高 0");
            side.add(scoreL, BorderLayout.NORTH);
            JPanel pad = new JPanel(new GridLayout(3, 3, 6, 6));
            pad.setOpaque(false);
            String[] arrows = {"", "↑", "", "←", "新局", "→", "", "↓", ""};
            int[] dr = {-1, -1, -1, 0, 0, 0, 1, 1, 1}, dc = {-1, 0, 1, -1, 0, 1, -1, 0, 1};
            for (int i = 0; i < 9; i++) {
                if (arrows[i].isEmpty()) { pad.add(new JLabel()); continue; }
                JButton b = new Theme.PillButton(arrows[i], Theme.INK, Theme.LIME);
                int r = dr[i], c = dc[i];
                b.addActionListener(e -> {
                    if (r == 0 && c == 0) init(); else moveDir(r, c);
                });
                pad.add(b);
            }
            side.add(pad, BorderLayout.CENTER);
            JLabel tip = Theme.label("<html>键盘方向键或 WASD 移动<br>合并数字冲击 2048<br>支持鼠标点击方向键</html>", Font.PLAIN, 12, Theme.soft());
            side.add(tip, BorderLayout.SOUTH);
            add(card, BorderLayout.CENTER);
            add(side, BorderLayout.EAST);

            KeyStroke[] keys = {KeyStroke.getKeyStroke(KeyEvent.VK_UP, 0), KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0), KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0), KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0), KeyStroke.getKeyStroke('w'), KeyStroke.getKeyStroke('a'), KeyStroke.getKeyStroke('d'), KeyStroke.getKeyStroke('s')};
            int[][] dirs = {{-1, 0}, {0, -1}, {0, 1}, {1, 0}, {-1, 0}, {0, -1}, {0, 1}, {1, 0}};
            for (int i = 0; i < keys.length; i++) {
                int fi = i;
                getInputMap(WHEN_IN_FOCUSED_WINDOW).put(keys[i], "mv" + i);
                getActionMap().put("mv" + i, new AbstractAction() { public void actionPerformed(ActionEvent e) { moveDir(dirs[fi][0], dirs[fi][1]); } });
            }
            init();
        }

        void init() {
            for (int r = 0; r < 4; r++) Arrays.fill(board[r], 0);
            score = 0; spawn(); spawn(); render();
        }

        void spawn() {
            List<int[]> empty = new ArrayList<>();
            for (int r = 0; r < 4; r++) for (int c = 0; c < 4; c++) if (board[r][c] == 0) empty.add(new int[]{r, c});
            if (empty.isEmpty()) return;
            int[] p = empty.get(new Random().nextInt(empty.size()));
            board[p[0]][p[1]] = new Random().nextInt(10) == 0 ? 4 : 2;
        }

        boolean slideLine(int[] line) {
            int[] out = new int[4]; int k = 0, gain = 0;
            for (int i = 0; i < 4; i++) {
                if (line[i] == 0) continue;
                if (k > 0 && out[k - 1] == line[i]) { out[k - 1] *= 2; gain += out[k - 1]; k++; }
                else out[k++] = line[i];
            }
            boolean ch = false;
            for (int i = 0; i < 4; i++) { if (line[i] != out[i]) ch = true; line[i] = out[i]; }
            score += gain;
            return ch;
        }

        void moveDir(int dr, int dc) {
            boolean changed = false;
            if (dr != 0) {
                for (int c = 0; c < 4; c++) {
                    int[] line = new int[4];
                    for (int i = 0; i < 4; i++) line[i] = board[dr > 0 ? 3 - i : i][c];
                    if (slideLine(line)) changed = true;
                    for (int i = 0; i < 4; i++) board[dr > 0 ? 3 - i : i][c] = line[i];
                }
            } else {
                for (int r = 0; r < 4; r++) {
                    int[] line = new int[4];
                    for (int i = 0; i < 4; i++) line[i] = board[r][dc > 0 ? 3 - i : i];
                    if (slideLine(line)) changed = true;
                    for (int i = 0; i < 4; i++) board[r][dc > 0 ? 3 - i : i] = line[i];
                }
            }
            if (changed) { spawn(); best = Math.max(best, score); render(); }
        }

        void render() {
            scoreL.setText("得分 " + score + " · 最高 " + best);
            for (int r = 0; r < 4; r++) for (int c = 0; c < 4; c++) {
                int v = board[r][c];
                JButton b = btns[r * 4 + c];
                b.setText(v == 0 ? "" : String.valueOf(v));
                Color bg = v == 0 ? new Color(0xEFEAD9) : switch (v) { case 2 -> new Color(0xEEE4DA); case 4 -> new Color(0xEDE0C8); case 8 -> new Color(0xF2B179); case 16 -> new Color(0xF59563); case 32 -> new Color(0xF67C5F); case 64 -> new Color(0xF65E3B); default -> new Color(0xEDCF72); };
                b.setBackground(bg);
                b.setOpaque(true); b.setBorderPainted(false);
                b.setForeground(v <= 4 ? new Color(0x4A3B2A) : (v < 2048 ? new Color(0x2B2118) : new Color(0x14231D)));
            }
        }
    }

    // ==================== 色词干扰 ====================
    static final class StroopGame extends JPanel {
        String[][] pairs4 = {{"红", "blue"}, {"黄", "yellow"}, {"蓝", "blue"}, {"绿", "green"}};
        String word = "红", colorName = "红";
        Map<String, Color> colors = initColors();
        int score = 0, left = 30;
        boolean running = false;
        JLabel big = new JLabel("准备", SwingConstants.CENTER);
        JLabel info = Theme.label("选择墨水颜色而不是文字本身；答对 +1 分，答错不扣分。", Font.PLAIN, 13, Theme.soft());

        private Map<String, Color> initColors() {
            Map<String, Color> m = new LinkedHashMap<>();
            m.put("红", new Color(0xE0563A)); m.put("黄", new Color(0xD99B00)); m.put("蓝", new Color(0x2F6FED)); m.put("绿", new Color(0x159A6B)); m.put("紫", new Color(0x8A4FD6)); m.put("橙", new Color(0xF08A24));
            return m;
        }

        StroopGame() {
            super(new BorderLayout(16, 16));
            setOpaque(false);
            JPanel c = new Theme.Card(new BorderLayout(0, 14));
            big.setFont(Theme.font(Font.BOLD, 56));
            big.setPreferredSize(new Dimension(0, 130));
            c.add(big, BorderLayout.CENTER);
            JPanel opts = new JPanel(new GridLayout(2, 3, 10, 10));
            opts.setOpaque(false);
            for (String s : new String[]{"红", "黄", "蓝", "绿", "紫", "橙"}) {
                JButton b = new Theme.PillButton(s, colors.get(s), Color.WHITE);
                b.addActionListener(e -> answer(s));
                opts.add(b);
            }
            c.add(opts, BorderLayout.SOUTH);
            JPanel top = new JPanel(new FlowLayout(FlowLayout.CENTER, 16, 6));
            top.setOpaque(false);
            JButton start = new Theme.PillButton("开始 30 秒挑战", Theme.INK, Theme.LIME);
            start.addActionListener(e -> start());
            top.add(start); top.add(info);
            add(top, BorderLayout.NORTH);
            add(c, BorderLayout.CENTER);
            new javax.swing.Timer(1000, e -> { if (running) { left--; if (left <= 0) { running = false; info.setText("挑战结束！最终得分：" + score + " 分"); } else info.setText("剩余 " + left + " 秒 · 当前得分 " + score); } }).start();
        }

        void start() { running = true; score = 0; left = 30; info.setText("剩余 30 秒 · 得分 0"); nextQ(); }
        void nextQ() {
            List<String> keys = new ArrayList<>(colors.keySet());
            word = keys.get(new Random().nextInt(4));
            colorName = keys.get(new Random().nextInt(4));
            while (colorName.equals(word) && Math.random() < 0.8) colorName = keys.get(new Random().nextInt(4));
            big.setText(word); big.setForeground(colors.get(colorName));
        }
        void answer(String picked) {
            if (!running) return;
            if (picked.equals(colorName)) score++; else score = Math.max(0, score - 1);
            info.setText("剩余 " + left + " 秒 · 当前得分 " + score);
            nextQ();
        }
    }
}
