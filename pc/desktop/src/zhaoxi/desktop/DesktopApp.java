package zhaoxi.desktop;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** 桌面应用入口（支持 --capture <目录> 自动逐页渲染截图自检，用于打包验收）。 */
public final class DesktopApp {
    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                String text = "thread=" + t.getName() + "\ntime=" + System.currentTimeMillis() + "\n" + stack(e);
                Files.writeString(new File(DesktopStore.DATA_DIR, "crash.log").toPath(), text, StandardCharsets.UTF_8);
            } catch (Exception ignored) {}
            System.exit(1);
        });

        Theme.installLaf();
        DesktopStore store = DesktopStore.load();
        WhiteNoise noise = new WhiteNoise();
        final CloudApi[] apiHolder = new CloudApi[1];
        CloudApi api = new CloudApi(store, () -> SwingUtilities.invokeLater(() -> {}));
        LanHost lan = new LanHost();
        if (store.snapshot().getJSONObject("settings").optBoolean("lanHost", true)) lan.start();

        Runtime.getRuntime().addShutdownHook(new Thread(() -> { noise.stop(); lan.stop(); }));

        String captureDir = null;
        for (int i = 0; i < args.length; i++) {
            if ("--capture".equals(args[i]) && i + 1 < args.length) captureDir = args[i + 1];
        }
        final String capDir = captureDir;

        SwingUtilities.invokeLater(() -> {
            MainFrame frame = new MainFrame(store, noise, api, lan);
            frame.setVisible(true);
            frame.selectPage("today");
            if (capDir != null) runCapture(frame, new File(capDir));
        });
    }

    private static void runCapture(MainFrame frame, File outDir) {
        outDir.mkdirs();
        String[] keys = {"today", "calendar", "focus", "town", "capture", "account", "feedback"};
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(1800);
                frame.setAlwaysOnTop(true);
                frame.setLocation(40, 40);
                for (String k : keys) {
                    SwingUtilities.invokeLater(() -> frame.selectPage(k));
                    Thread.sleep(900);
                    Frame finalFrame = frame;
                    SwingUtilities.invokeAndWait(() -> {
                        try {
                            Rectangle r = new Rectangle(finalFrame.getX(), finalFrame.getY(), finalFrame.getWidth(), finalFrame.getHeight());
                            Robot robot = new Robot();
                            Image img = robot.createScreenCapture(r);
                            ImageIO.write((java.awt.image.BufferedImage) img, "png", new File(outDir, "pc_" + k + ".png"));
                        } catch (Exception ex) { ex.printStackTrace(); }
                    });
                }
                System.out.println("CAPTURE_DONE " + outDir.getAbsolutePath());
                Thread.sleep(300);
                frame.dispose();
                System.exit(0);
            } catch (Exception e) {
                e.printStackTrace();
                System.exit(2);
            }
        }, "zhaoxi-capture");
        t.setDaemon(true);
        t.start();
    }

    private static String stack(Throwable e) {
        java.io.StringWriter sw = new java.io.StringWriter();
        e.printStackTrace(new java.io.PrintWriter(sw));
        return sw.toString();
    }
}
