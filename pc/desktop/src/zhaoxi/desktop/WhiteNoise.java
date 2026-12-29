package zhaoxi.desktop;

import javax.sound.sampled.*;
import java.util.Random;

/** 桌面内置白噪音/粉噪/棕噪/雨声合成播放（无需外部音频文件）。 */
public final class WhiteNoise {
    private Thread thread;
    private volatile boolean running = false;
    private volatile double volume = 0.18;
    private volatile String mode = "雨声";
    private String b0, b1, b2;

    public boolean isPlaying() { return running; }
    public String getMode() { return mode; }
    public double getVolume() { return volume; }

    public void start(String newMode) {
        stop();
        mode = newMode;
        running = true;
        thread = new Thread(this::loop, "zhaoxi-white-noise");
        thread.setDaemon(true);
        thread.start();
    }

    public void stop() {
        running = false;
        Thread t = thread;
        if (t != null) { t.interrupt(); thread = null; }
    }

    public void setVolume(double v) { volume = Math.max(0.0, Math.min(0.8, v)); }

    private void loop() {
        AudioFormat fmt = new AudioFormat(22050f, 16, 1, true, false);
        SourceDataLine line = null;
        try {
            line = AudioSystem.getSourceDataLine(fmt);
            line.open(fmt, 8192);
            line.start();
            Random rnd = new Random();
            double b0 = 0, b1 = 0, b2 = 0, brown = 0;
            byte[] buf = new byte[1024];
            int idx = 0;
            while (running && !Thread.currentThread().isInterrupted()) {
                if (idx == buf.length) {
                    line.write(buf, 0, buf.length);
                    idx = 0;
                }
                double white = rnd.nextDouble() * 2.0 - 1.0;
                double sample;
                switch (mode) {
                    case "白噪音": sample = white * 0.35; break;
                    case "低频棕噪": brown = (brown + 0.02 * white) / 1.02; sample = brown * 3.2; break;
                    case "林涧溪水": b0 = 0.99765 * b0 + white * 0.099046; b1 = 0.96300 * b1 + white * 0.2965164; b2 = 0.57000 * b2 + white * 1.0526913; sample = (b0 + b1 + b2 + white * 0.5) * 0.06 + Math.sin(System.nanoTime() / 1e7) * 0.04; break;
                    default: { // 雨声（粉噪 + 水滴高频脉冲）
                        b0 = 0.99765 * b0 + white * 0.099046; b1 = 0.96300 * b1 + white * 0.2965164; b2 = 0.57000 * b2 + white * 1.0526913;
                        double drop = rnd.nextInt(180) == 0 ? (rnd.nextDouble() - 0.5) * 0.5 : 0;
                        sample = (b0 + b1 + b2 + white * 0.2) * 0.045 + drop;
                    }
                }
                int val = (int) (sample * volume * 9000);
                val = Math.max(-32000, Math.min(32000, val));
                buf[idx++] = (byte) (val & 0xff);
                buf[idx++] = (byte) ((val >> 8) & 0xff);
            }
            line.drain();
        } catch (Exception ignored) {
        } finally {
            if (line != null) { try { line.stop(); } catch (Exception ignored) {} line.close(); }
        }
    }
}
