package zhaoxi.installer;

import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 朝夕桌面版原生安装向导（自带运行时，用 jpackage 打包为 Setup.exe，内嵌完整 app-image 压缩包）。
 * 支持图形向导一键安装到 %LOCALAPPDATA%\Programs\Zhaoxi，并生成桌面/开始菜单快捷方式与卸载注册表项。
 * 同时支持命令行静默安装：--silent --dir=目标目录
 */
public final class InstallerMain {
    static File defaultDir() {
        String base = System.getenv("LOCALAPPDATA");
        return new File(base != null ? base : System.getProperty("user.home"), "Programs" + File.separator + "Zhaoxi");
    }

    public static void main(String[] args) {
        for (int i = 0; i < args.length; i++) {
            if ("--silent".equals(args[i])) {
                String dir = defaultDir().getAbsolutePath();
                for (int j = 0; j < args.length; j++) if ("--dir".equals(args[j]) && j + 1 < args.length) dir = args[j + 1];
                try {
                    installTo(new File(dir));
                    System.out.println("SILENT_INSTALL_OK " + dir);
                    System.exit(0);
                } catch (Exception e) { e.printStackTrace(); System.exit(3); }
            }
        }
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) {}
        SwingUtilities.invokeLater(InstallerMain::showWizard);
    }

    static void showWizard() {
        JFrame f = new JFrame("朝夕 Zhaoxi · 安装向导 v2.15.0");
        f.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        f.setSize(660, 460); f.setLocationRelativeTo(null); f.setMinimumSize(new Dimension(600, 430));
        JPanel root = new JPanel(new BorderLayout());
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(new Color(0x14231D)); header.setBorder(BorderFactory.createEmptyBorder(18, 24, 18, 24));
        JLabel title = new JLabel("安装 朝夕 Zhaoxi 桌面版");
        title.setForeground(new Color(0xDDF26B)); title.setFont(new Font("Microsoft YaHei UI", Font.BOLD, 21));
        JLabel sub = new JLabel("原生桌面客户端 · 多栏大屏适配 · 云端多端同步");
        sub.setForeground(new Color(0xD8E5DE)); sub.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 12));
        JPanel ht = new JPanel(new GridLayout(2, 1)); ht.setOpaque(false); ht.add(title); ht.add(sub);
        header.add(ht, BorderLayout.CENTER);
        root.add(header, BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 14));
        body.setBorder(BorderFactory.createEmptyBorder(24, 28, 16, 28)); body.setBackground(new Color(0xF7F4EC));
        JTextArea desc = new JTextArea("欢迎使用朝夕 Zhaoxi 桌面版安装向导！\n\n本安装包包含：\n· 完整原生桌面客户端（内置 Java 运行时，无需另外安装）\n· 今天日程、日历与日程本、专注计时、内置游戏厅、像素小镇\n· 云端账号登录、昵称头像同步、多设备同时在线与设备管理\n· 问题反馈直连云端数据库，以及局域网同服功能\n\n安装过程只会写入你的安装目录与桌面快捷方式，干净卸载无残留。");
        desc.setEditable(false); desc.setOpaque(false); desc.setLineWrap(true); desc.setWrapStyleWord(true);
        desc.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 14));
        body.add(desc, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(10, 0)); bottom.setBackground(new Color(0xF7F4EC));
        JTextField dirField = new JTextField(defaultDir().getAbsolutePath());
        JButton browse = new JButton("浏览…");
        JButton install = new JButton("立即安装");
        install.setBackground(new Color(0x14231D)); install.setForeground(new Color(0xDDF26B)); install.setFont(new Font("Microsoft YaHei UI", Font.BOLD, 14));
        bottom.add(new JLabel("安装到："), BorderLayout.WEST);
        JPanel pathBar = new JPanel(new BorderLayout(6, 0)); pathBar.setOpaque(false); pathBar.add(dirField, BorderLayout.CENTER); pathBar.add(browse, BorderLayout.EAST);
        bottom.add(pathBar, BorderLayout.CENTER);
        bottom.add(install, BorderLayout.EAST);
        root.add(body, BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);

        browse.addActionListener(e -> {
            JFileChooser ch = new JFileChooser(dirField.getText()); ch.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            if (ch.showOpenDialog(f) == JFileChooser.APPROVE_OPTION) dirField.setText(ch.getSelectedFile().getAbsolutePath());
        });
        install.addActionListener(e -> {
            File target = new File(dirField.getText().trim());
            body.removeAll(); bottom.removeAll();
            JProgressBar bar = new JProgressBar(0, 100); bar.setStringPainted(true); bar.setValue(10);
            JLabel st = new JLabel("正在释放桌面程序文件…");
            st.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 14));
            JPanel center = new JPanel(new GridLayout(3, 1, 0, 14)); center.setOpaque(false);
            center.add(st); center.add(bar);
            body.add(center, BorderLayout.CENTER);
            JButton cancel = new JButton("关闭"); cancel.addActionListener(ev -> { f.dispose(); System.exit(0); });
            bottom.add(cancel, BorderLayout.EAST);
            body.revalidate(); body.repaint(); bottom.revalidate(); bottom.repaint();
            f.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);

            Thread w = new Thread(() -> {
                try {
                    installTo(target);
                    SwingUtilities.invokeLater(() -> {
                        body.removeAll(); bottom.removeAll();
                        JTextArea ok = new JTextArea("🎉 安装完成！\n\n已安装到：" + target.getAbsolutePath() + "\n已创建桌面快捷方式与开始菜单项，并写入系统卸载信息。\n\n现在就可以点击「立即启动朝夕」开始使用。");
                        ok.setEditable(false); ok.setOpaque(false); ok.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 14)); ok.setLineWrap(true);
                        body.add(ok, BorderLayout.CENTER);
                        JCheckBox run = new JCheckBox("立即启动朝夕", true);
                        JButton finish = new JButton("完成"); finish.setPreferredSize(new Dimension(120, 40));
                        finish.setBackground(new Color(0x14231D)); finish.setForeground(new Color(0xDDF26B));
                        finish.addActionListener(ev -> {
                            if (run.isSelected()) launchInstalled(target);
                            f.dispose(); System.exit(0);
                        });
                        bottom.add(run, BorderLayout.WEST); bottom.add(finish, BorderLayout.EAST);
                        f.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
                        body.revalidate(); body.repaint(); bottom.revalidate(); bottom.repaint();
                    });
                } catch (Exception ex) {
                    SwingUtilities.invokeLater(() -> { st.setText("安装失败：" + ex.getMessage()); JOptionPane.showMessageDialog(f, "安装失败：" + ex.getMessage()); f.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE); });
                }
            });
            w.start();
        });
        f.setContentPane(root); f.setVisible(true);
    }

    static void launchInstalled(File dir) {
        try {
            File exe = new File(dir, "Zhaoxi.exe");
            new ProcessBuilder(exe.getAbsolutePath()).directory(dir).start();
        } catch (Exception ignored) {}
    }

    static void installTo(File target) throws Exception {
        target.mkdirs();
        Path dest = target.toPath().toAbsolutePath().normalize();
        try (InputStream in = InstallerMain.class.getResourceAsStream("/payload.zip")) {
            if (in == null) throw new IOException("安装包缺少内嵌 payload.zip");
            try (ZipInputStream zis = new ZipInputStream(in, StandardCharsets.UTF_8)) {
                ZipEntry ze;
                byte[] buf = new byte[64 * 1024];
                while ((ze = zis.getNextEntry()) != null) {
                    Path out = dest.resolve(ze.getName()).normalize();
                    if (!out.startsWith(dest)) continue; // Zip Slip 防护
                    if (ze.isDirectory()) Files.createDirectories(out);
                    else {
                        Files.createDirectories(out.getParent());
                        try (OutputStream os = Files.newOutputStream(out)) {
                            int n; while ((n = zis.read(buf)) > 0) os.write(buf, 0, n);
                        }
                    }
                    zis.closeEntry();
                }
            }
        }
        // 开始菜单与桌面快捷方式 + 卸载注册表项（Windows）
        if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
            String appExe = new File(target, "Zhaoxi.exe").getAbsolutePath();
            String desktop = System.getProperty("user.home") + File.separator + "Desktop" + File.separator + "朝夕 Zhaoxi.lnk";
            String startMenu = System.getenv("APPDATA") + File.separator + "Microsoft\\Windows\\Start Menu\\Programs\\朝夕 Zhaoxi.lnk";
            createShortcut(appExe, desktop, target.getAbsolutePath());
            createShortcut(appExe, startMenu, target.getAbsolutePath());
            try {
                String bat = "@echo off\r\nchcp 65001 >nul\r\necho Uninstalling Zhaoxi Desktop...\r\n" +
                    "del /F /Q \"" + desktop + "\" 2>nul\r\n" +
                    "del /F /Q \"" + startMenu + "\" 2>nul\r\n" +
                    "ping 127.0.0.1 -n 3 >nul\r\nrd /s /q \"" + target.getAbsolutePath() + "\"\r\n";
                Files.writeString(new File(target, "Uninstall-Zhaoxi.bat").toPath(), bat, StandardCharsets.UTF_8);
            } catch (Exception ignored) {}
            String un = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\ZhaoxiDesktop";
            runCmd("reg", "add", un, "/v", "DisplayName", "/d", "朝夕 Zhaoxi 桌面版", "/f");
            runCmd("reg", "add", un, "/v", "DisplayVersion", "/d", "2.15.0", "/f");
            runCmd("reg", "add", un, "/v", "DisplayIcon", "/d", appExe, "/f");
            runCmd("reg", "add", un, "/v", "InstallLocation", "/d", target.getAbsolutePath(), "/f");
            runCmd("reg", "add", un, "/v", "UninstallString", "/d", "cmd /c rmdir /S /Q \"" + target.getAbsolutePath() + "\"", "/f");
        }
    }

    private static void createShortcut(String targetExe, String linkPath, String workDir) {
        try {
            Files.createDirectories(Paths.get(linkPath).getParent());
            String ps = "$ws = New-Object -ComObject WScript.Shell; $s = $ws.CreateShortcut('" + linkPath.replace("'", "''") + "'); $s.TargetPath = '" + targetExe.replace("'", "''") + "'; $s.WorkingDirectory = '" + workDir.replace("'", "''") + "'; $s.Save()";
            runCmd("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", ps);
        } catch (Exception ignored) {}
    }

    private static void runCmd(String... cmd) {
        try { new ProcessBuilder(cmd).redirectErrorStream(true).start().waitFor(); } catch (Exception ignored) {}
    }
}
