package zhaoxi.desktop;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/** 桌面主题与组件工厂：原生 Windows 观感 + 朝夕品牌纸感配色（浅/深色、字号缩放）。 */
public final class Theme {
    public static final Color INK = new Color(0x14231D);
    public static final Color LIME = new Color(0xDDF26B);
    public static final Color TEAL = new Color(0x2F8F83);

    public static boolean dark = false;
    public static int fontDelta = 0;

    public static Color paper() { return dark ? new Color(0x17231F) : new Color(0xF7F4EC); }
    public static Color card() { return dark ? new Color(0x22322C) : new Color(0xFFFDF7); }
    public static Color line() { return dark ? new Color(0x3A4D46) : new Color(0xE4DECF); }
    public static Color ink() { return dark ? new Color(0xEEF3EE) : new Color(0x14231D); }
    public static Color soft() { return dark ? new Color(0xA9BBB3) : new Color(0x5E6A64); }
    public static Color deep() { return dark ? new Color(0x2C3F38) : new Color(0xEFEAD9); }

    public static Font font(int style, int size) {
        String os = System.getProperty("os.name", "").toLowerCase();
        String family = os.contains("mac") ? "PingFang SC" : (os.contains("linux") ? "SansSerif" : "Microsoft YaHei UI");
        return new Font(family, style, Math.max(9, size + fontDelta));
    }

    public static void installLaf() {
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) {}
        UIManager.put("ToolTip.font", font(Font.PLAIN, 12));
        UIManager.put("OptionPane.messageFont", font(Font.PLAIN, 13));
    }

    public static void applyPalette(Container root) {
        for (Component c : root.getComponents()) {
            applyPalette(c instanceof Container ? (Container) c : null);
            styleLeaf(c);
        }
    }

    private static void styleLeaf(Component c) {
        if (c instanceof JComponent jc) {
            Font f = jc.getFont();
            Integer base = (Integer) jc.getClientProperty("baseFontSize");
            if (base == null) { base = f.getSize(); jc.putClientProperty("baseFontSize", base); }
            if (c instanceof JLabel || c instanceof JButton || c instanceof JTextField || c instanceof JTextArea || c instanceof JComboBox || c instanceof JTable || c instanceof JTabbedPane) {
                jc.setFont(font(f.getStyle(), base));
            }
        }
        if (c instanceof JPanel && c.getBackground() != null && c.getBackground().getRed() > 230 && c.getBackground().getBlue() < 245) {
            c.setBackground(card());
        } else if (c instanceof JTextArea || c instanceof JTextField || c instanceof JTable) {
            if (!dark) { c.setBackground(Color.WHITE); c.setForeground(new Color(0x14231D)); }
        }
        if (c instanceof JTable t) styleTable(t);
    }

    public static void styleTable(JTable t) {
        t.setRowHeight(34);
        t.setFont(font(Font.PLAIN, 13));
        t.setGridColor(line());
        t.setShowVerticalLines(false);
        t.setSelectionBackground(new Color(0xE3F4EF));
        t.setSelectionForeground(new Color(0x14231D));
        JTableHeader h = t.getTableHeader();
        h.setFont(font(Font.BOLD, 12));
        h.setBackground(deep());
        h.setForeground(ink());
        h.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, line()));
        t.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
                super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                setBackground(isSelected ? new Color(0xDDF0EA) : (dark ? (row % 2 == 0 ? new Color(0x22322C) : new Color(0x1E2D27)) : (row % 2 == 0 ? new Color(0xFFFDF7) : new Color(0xF7F4EC))));
                setForeground(dark ? new Color(0xEEF3EE) : new Color(0x14231D));
                setBorder(new EmptyBorder(0, 10, 0, 10));
                return this;
            }
        });
    }

    public static class Card extends JPanel {
        public Card(LayoutManager lm) {
            super(lm);
            setOpaque(false);
            setBorder(new EmptyBorder(14, 16, 14, 16));
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(card());
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);
            g2.setColor(line());
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 20, 20);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static class PillButton extends JButton {
        private Color bg;
        private Color fg;
        public void setColors(Color b, Color f) { this.bg = b; this.fg = f; setForeground(f); repaint(); }
        public PillButton(String text, Color bg, Color fg) {
            super(text);
            this.bg = bg; this.fg = fg;
            setContentAreaFilled(false); setBorderPainted(false); setFocusPainted(false);
            setOpaque(false); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setFont(font(Font.BOLD, 13));
            setForeground(fg);
            setBorder(new EmptyBorder(8, 16, 8, 16));
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(getModel().isRollover() ? bg.brighter() : bg);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static JLabel label(String text, int style, int size, Color c) {
        JLabel l = new JLabel(text);
        l.setFont(font(style, size));
        l.setForeground(c);
        return l;
    }

    public static JPanel formRow(String label, JComponent field) {
        JPanel p = new JPanel(new BorderLayout(12, 0));
        p.setOpaque(false);
        JLabel l = label(label, Font.BOLD, 13, ink());
        l.setPreferredSize(new Dimension(108, 32));
        p.add(l, BorderLayout.WEST);
        p.add(field, BorderLayout.CENTER);
        return p;
    }

    public static String niceType(String t) {
        switch (t) {
            case "HOMEWORK": return "作业"; case "EXAM": return "考试"; case "MEETING": return "会议"; case "TRIP": return "旅游";
            case "MEAL": return "聚餐"; case "MOVIE": return "电影"; case "FITNESS": return "健身"; case "SHOPPING": return "购物";
            case "MEDICAL": return "看病"; case "COOK": return "做饭"; default: return "任务";
        }
    }
}
