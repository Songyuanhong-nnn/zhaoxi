package zhaoxi.desktop;

import org.json.JSONObject;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.HashSet;

/** 桌面像素小镇漫游面板：支持键盘 WASD/方向键、鼠标点击自动走去建筑互动，联动今日电影/旅行任务显示专属场景。 */
public final class TownPanel extends JPanel {
    record Building(String id, String name, float x, float y, float w, float h, Color roof, Color wall, String kind) {}
    static final List<Building> BUILDINGS = new ArrayList<>();
    static {
        BUILDINGS.add(new Building("workshop", "木工坊", 46, 110, 46, 46, new Color(0xB07A3E), new Color(0xF4E2BE), "house"));
        BUILDINGS.add(new Building("kiln", "陶窑", 112, 110, 42, 42, new Color(0xC4693E), new Color(0xF1D9C4), "house"));
        BUILDINGS.add(new Building("weaving", "织造坊", 178, 110, 44, 44, new Color(0x8A5AA8), new Color(0xF3E8FA), "house"));
        BUILDINGS.add(new Building("shop", "巧工阁", 244, 110, 44, 44, new Color(0xD9774B), new Color(0xF8EBD8), "house"));
        BUILDINGS.add(new Building("star", "星象台", 310, 110, 44, 44, new Color(0x3D5DBF), new Color(0xE6ECFF), "house"));
        BUILDINGS.add(new Building("library", "图书馆", 400, 108, 84, 58, new Color(0x38546E), new Color(0xEDE4CE), "house"));
        BUILDINGS.add(new Building("bakery", "面包房", 560, 108, 54, 44, new Color(0xC9803E), new Color(0xF4E1BE), "house"));
        BUILDINGS.add(new Building("books", "书店", 652, 108, 54, 44, new Color(0x5B7A9E), new Color(0xECE6D8), "house"));
        BUILDINGS.add(new Building("flowers", "花房", 744, 108, 54, 44, new Color(0xD9658B), new Color(0xF7E8EE), "house"));
        BUILDINGS.add(new Building("station", "朝夕火车站", 1025, 108, 128, 60, new Color(0x38546E), new Color(0xEDE4CE), "house"));
        BUILDINGS.add(new Building("cafe", "咖啡馆", 84, 248, 78, 54, new Color(0xC4693E), new Color(0xF3E3C8), "house"));
        BUILDINGS.add(new Building("canteen", "食堂", 238, 248, 84, 54, new Color(0x2F8F83), new Color(0xEDE6D6), "house"));
        BUILDINGS.add(new Building("dorm", "宿舍", 396, 248, 78, 54, new Color(0x7C5CBF), new Color(0xE4E9F2), "house"));
        BUILDINGS.add(new Building("arcade", "游戏厅", 318, 248, 54, 46, new Color(0x7A4BD0), new Color(0x3D2F8F), "house"));
    }

    final DesktopStore store;
    float px = 236f, py = 182f, tx = 236f, ty = 182f;
    boolean walking = false;
    String status = "点击任意房子走过去互动，或用 WASD / 方向键漫游。键盘快捷键可用。";
    Timer timer;
    private final Set<Integer> pressed = new HashSet<>();

    public TownPanel(DesktopStore store) {
        this.store = store;
        setBackground(new Color(0x8ACF74));
        setFocusable(true);
        timer = new Timer(25, e -> tick());
        timer.start();
        addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                requestFocusInWindow();
                Graphics2D g2 = (Graphics2D) getGraphics();
                float scale = Math.min(getWidth() / 760f, getHeight() / 520f);
                int vw = (int) (getWidth() / scale), vh = (int) (getHeight() / scale);
                float cx = clamp(px - vw / 2f, 0, 1280 - vw), cy = clamp(py - vh / 2f, 0, 820 - vh);
                float wx = e.getX() / scale + cx, wy = e.getY() / scale + cy;
                for (Building b : BUILDINGS) {
                    if (Math.abs(wx - b.x) < b.w / 2 + 14 && Math.abs(wy - b.y + b.h / 2) < b.h / 2 + 24) {
                        wx = b.x; wy = b.y + 14; break;
                    }
                }
                tx = clamp(wx, 20, 1250); ty = clamp(wy, 135, 470); walking = true;
            }
        });
        addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent e) { pressed.add(e.getKeyCode()); requestFocusInWindow(); }
            @Override public void keyReleased(KeyEvent e) { pressed.remove(e.getKeyCode()); }
        });
    }

    private static float clamp(float v, float a, float b) { return Math.max(a, Math.min(b, v)); }

    private boolean solid(float x, float y) {
        if (x < 18 || x > 1262 || y < 125 || y > 490) return false;
        // 镜湖水面椭圆
        double lx = (x - 1045) / 106.0, ly = (y - 355) / 60.0;
        if (lx * lx + ly * ly < 1.0) return false;
        for (Building b : BUILDINGS) {
            if (x > b.x - b.w / 2 - 4 && x < b.x + b.w / 2 + 4 && y > b.y - b.h && y < b.y + 2) return false;
        }
        return true;
    }

    private void tick() {
        float speed = 4.4f;
        float dx = 0, dy = 0;
        if (pressed.contains(KeyEvent.VK_LEFT) || pressed.contains(KeyEvent.VK_A)) dx -= 1;
        if (pressed.contains(KeyEvent.VK_RIGHT) || pressed.contains(KeyEvent.VK_D)) dx += 1;
        if (pressed.contains(KeyEvent.VK_UP) || pressed.contains(KeyEvent.VK_W)) dy -= 1;
        if (pressed.contains(KeyEvent.VK_DOWN) || pressed.contains(KeyEvent.VK_S)) dy += 1;
        if (dx != 0 || dy != 0) {
            walking = false;
            double len = Math.hypot(dx, dy);
            float nx = px + (float) (dx / len) * speed, ny = py + (float) (dy / len) * speed;
            if (solid(nx, py)) px = nx;
            if (solid(px, ny)) py = ny;
            status = "漫游中 · 坐标 (" + (int) px + ", " + (int) py + ")";
        } else if (walking) {
            float vx = tx - px, vy = ty - py, d = (float) Math.hypot(vx, vy);
            if (d < 5) { walking = false; status = "已到达目标附近，点击其他建筑继续探索。"; }
            else {
                float nx = px + vx / d * speed, ny = py + vy / d * speed;
                if (solid(nx, py)) px = nx; else ty = py;
                if (solid(px, ny)) py = ny; else tx = px;
            }
        }
        repaint();
    }

    public void jumpTo(float x, float y) { tx = x; ty = y; walking = true; requestFocusInWindow(); }

    private boolean hasMovieToday() {
        String today = LocalDate.now().toString();
        org.json.JSONArray arr = store.tasks();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject t = arr.getJSONObject(i);
            String title = t.optString("title");
            if (today.equals(t.optString("date")) && ("MOVIE".equals(t.optString("type")) || title.contains("电影") || title.toLowerCase().contains("movie"))) return true;
        }
        return false;
    }

    private boolean hasTravelToday() {
        String today = LocalDate.now().toString();
        org.json.JSONArray arr = store.tasks();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject t = arr.getJSONObject(i);
            String title = t.optString("title");
            if (today.equals(t.optString("date")) && ("TRIP".equals(t.optString("type")) || title.contains("旅行") || title.contains("旅游"))) return true;
        }
        return false;
    }

    @Override protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        float scale = Math.min(getWidth() / 760f, getHeight() / 520f);
        int vw = (int) (getWidth() / scale), vh = (int) (getHeight() / scale);
        float cx = clamp(px - vw / 2f, 0, 1280 - vw), cy = clamp(py - vh / 2f, 0, 820 - vh);
        g2.translate(-cx * scale, -cy * scale);
        g2.scale(scale, scale);

        // 草地与道路
        g2.setColor(new Color(0x95D67E)); g2.fillRect(0, 0, 1280, 820);
        g2.setColor(new Color(0xE6D7B5));
        g2.fillRect(0, 112, 1280, 22);
        g2.fillRect(24, 224, 432, 14);
        g2.fillRect(474, 20, 12, 480);
        g2.fillRect(790, 134, 12, 398);
        // 镜湖
        g2.setColor(new Color(0xBFE7A6)); g2.fillOval(1045 - 111, 355 - 64, 222, 128);
        g2.setColor(new Color(0x58B7DA)); g2.fillOval(1045 - 106, 355 - 60, 212, 120);
        // 广场喷泉
        g2.setColor(new Color(0xF5EFE0)); g2.fillOval(256 - 20, 186 - 12, 40, 24);
        g2.setColor(new Color(0x67C5E8)); g2.fillOval(256 - 14, 186 - 8, 28, 16);

        // 像素联动场景：露天影院 / 旅行出发站
        if (hasMovieToday()) {
            int sx = 1030, sy = 205;
            g2.setColor(new Color(0x2B1F3A)); g2.fillRect(sx - 36, sy - 24, 72, 34);
            g2.setColor(new Color(0xFFF3D1)); g2.fillRect(sx - 32, sy - 20, 64, 26);
            g2.setColor(new Color(0xC0392B));
            for (int i = -1; i <= 1; i++) g2.fillRect(sx + i * 16 - 5, sy + 22, 10, 11);
            drawTag(g2, "🎬 今日影院（联动你的电影行程）", sx, sy - 32, new Color(0x2B1F3A));
        }
        if (hasTravelToday()) {
            int sx = 832, sy = 196;
            g2.setColor(new Color(0x6E4526)); g2.fillRect(sx - 20, sy - 26, 3, 26);
            g2.setColor(new Color(0x2A7F8E)); g2.fillRoundRect(sx - 30, sy - 30, 34, 13, 6, 6);
            drawTag(g2, "🧳 今日出发站台", sx, sy + 20, new Color(0x134E5C));
        }

        // 建筑
        for (Building b : BUILDINGS) {
            float x = b.x - b.w / 2, y = b.y - b.h;
            g2.setColor(new Color(30, 50, 40, 50)); g2.fillOval((int) (b.x - b.w * 0.55), (int) (b.y - 4), (int) (b.w * 1.1), 12);
            g2.setColor(b.wall); g2.fillRect((int) x, (int) (y + b.h * 0.35f), (int) b.w, (int) (b.h * 0.65f));
            g2.setColor(b.roof);
            int[] pxArr = {(int) (x - 4), (int) (b.x), (int) (x + b.w + 4)};
            int[] pyArr = {(int) (y + b.h * 0.4f), (int) (y - 12), (int) (y + b.h * 0.4f)};
            g2.fillPolygon(pxArr, pyArr, 3);
            g2.setColor(new Color(0x6B4A2E)); g2.fillRect((int) (b.x - 5), (int) (b.y - 16), 10, 16);
            drawTag(g2, b.name, b.x, b.y + 14, Theme.INK);
        }

        // 主角小人（卡通形象）
        g2.setColor(new Color(20, 35, 29, 70)); g2.fillOval((int) (px - 10), (int) (py - 3), 20, 7);
        g2.setColor(new Color(0x2F8F83)); g2.fillRoundRect((int) (px - 8), (int) (py - 20), 16, 15, 6, 6);
        g2.setColor(new Color(0xF5CDA6)); g2.fillRoundRect((int) (px - 8), (int) (py - 32), 16, 13, 8, 8);
        g2.setColor(new Color(0x2A1F1A)); g2.fillRect((int) (px - 8), (int) (py - 32), 16, 5);

        g2.dispose();
        g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(new Color(15, 28, 24, 190)); g2.fillRoundRect(12, getHeight() - 44, Math.min(getWidth() - 24, 560), 32, 16, 16);
        g2.setColor(new Color(0xFFF6D6)); g2.setFont(Theme.font(Font.BOLD, 12));
        g2.drawString(status, 24, getHeight() - 23);
        g2.dispose();
    }

    private void drawTag(Graphics2D g2, String text, float cx, float by, Color bg) {
        g2.setFont(Theme.font(Font.BOLD, 11));
        FontMetrics fm = g2.getFontMetrics();
        int w = fm.stringWidth(text) + 14;
        g2.setColor(new Color(0xD81E2E28, true));
        g2.fillRoundRect((int) (cx - w / 2f), (int) (by - 15), w, 20, 10, 10);
        g2.setColor(new Color(0xFFF6D6));
        g2.drawString(text, (int) (cx - fm.stringWidth(text) / 2f), (int) (by - 1));
    }
}
