package com.fg.screenrecorder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * PE 游戏音频采集：把 MC 通过 alBufferData 提交的 PCM 数据，
 * 按录制开始后的真实时间轴混合成一条 WAV。
 *
 * 做法：每个 alBufferData 调用记录了"这一小段声音在时刻 T 被播放"，
 * 我们把它们放到时间轴对应位置累加（mix），最终得到与画面同步的音轨。
 */
public final class GameAudioCapture {
    public static final GameAudioCapture INSTANCE = new GameAudioCapture();

    private static final int RATE = 44100;      // 统一重采样/写入采样率
    private static final int MAX_SECONDS = 600; // 最长10分钟，防止无限增长

    private volatile boolean recording = false;
    private long startNanos;
    private final Object lock = new Object();
    // 时间轴：每 20ms 一个槽，每槽一个 double[2] 累加器（左/右）
    private double[][] mix;
    private int slots;

    public boolean isRecording() { return recording; }

    public void start() {
        synchronized (lock) {
            slots = MAX_SECONDS * 50;           // 50 槽/秒
            mix = new double[slots][2];
            startNanos = System.nanoTime();
            recording = true;
        }
    }

    /** 从 Mixin 调用：data 是本次提交的 PCM，format 决定声道，freq 是源采样率 */
    public void capture(ShortBuffer data, int format, int freq) {
        if (!recording || data == null) return;
        try {
            int remaining = data.remaining();
            short[] pcm = new short[remaining];
            data.get(pcm);
            data.position(data.position() - remaining); // 不消费原buffer
            capturePcm(pcm, format, freq);
        } catch (Exception ignored) {}
    }

    public void capture(ByteBuffer data, int format, int freq) {
        if (!recording || data == null) return;
        try {
            int remaining = data.remaining();
            byte[] bytes = new byte[remaining];
            data.get(bytes);
            data.position(data.position() - remaining);
            short[] pcm = new short[remaining / 2];
            java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
            capturePcm(pcm, format, freq);
        } catch (Exception ignored) {}
    }

    private void capturePcm(short[] pcm, int format, int freq) {
        if (pcm.length == 0 || freq <= 0) return;
        // 计算这次提交对应的时间轴起点（声音提交的时刻）
        long now = System.nanoTime();
        double startSec = (now - startNanos) / 1e9;
        int startSlot = (int) (startSec * 50);
        if (startSlot < 0 || startSlot >= slots) return;

        boolean stereo = (format == 0x10001 || format == 0x20001); // AL_FORMAT_STEREO*
        int ch = stereo ? 2 : 1;
        // 源采样率 -> 目标采样率：以 freq 为时间基准推进
        double step = (double) freq / RATE; // 目标每样本对应源样本数
        int outLen = (int) (pcm.length / ch / step);
        synchronized (lock) {
            if (!recording) return;
            for (int i = 0; i < outLen; i++) {
                int idx = startSlot + i / 882; // 每槽 20ms = 882 帧 @44100
                if (idx >= slots) break;
                int src = (int) (i * step) * ch;
                if (src >= pcm.length) break;
                double l = pcm[src] / 32768.0;
                double r = stereo && src + 1 < pcm.length ? pcm[src+1] / 32768.0 : l;
                mix[idx][0] += l;
                mix[idx][1] += r;
            }
        }
    }

    /** 停止并把时间轴写成 WAV 文件 */
    public File stop(File out) {
        synchronized (lock) {
            recording = false;
            try {
                int used = Math.min(slots, (int) ((System.nanoTime() - startNanos) / 1e9 * 50) + 1);
                short[] pcm = new short[used * 882 * 2]; // 每槽882帧, 立体声2声道
                for (int s = 0; s < used; s++) {
                    for (int j = 0; j < 882; j++) {
                        double l = clamp(mix[s][0]);
                        double r = clamp(mix[s][1]);
                        pcm[s*882 + j*2] = (short)(l * 32767);
                        pcm[s*882 + j*2 + 1] = (short)(r * 32767);
                    }
                }
                writeWav(out, pcm);
                return out;
            } catch (Exception e) {
                e.printStackTrace();
                return null;
            }
        }
    }

    private static double clamp(double v) { return Math.max(-1.0, Math.min(1.0, v)); }

    private static void writeWav(File f, short[] pcm) throws IOException {
        try (FileOutputStream os = new FileOutputStream(f)) {
            byte[] h = new byte[44];
            int dataLen = pcm.length * 2;
            putStr(h, 0, "RIFF"); putInt(h, 4, 36 + dataLen);
            putStr(h, 8, "WAVEfmt "); putInt(h, 16, 16);
            putShort(h, 20, 1); putShort(h, 22, 2);       // PCM, stereo
            putInt(h, 24, RATE); putInt(h, 28, RATE * 4);
            putShort(h, 32, 4); putShort(h, 34, 16);
            putStr(h, 36, "data"); putInt(h, 40, dataLen);
            os.write(h);
            java.nio.ByteBuffer bb = java.nio.ByteBuffer.allocate(dataLen)
                    .order(java.nio.ByteOrder.LITTLE_ENDIAN);
            bb.asShortBuffer().put(pcm);
            os.write(bb.array());
        }
    }
    private static void putStr(byte[] b, int o, String s) { System.arraycopy(s.getBytes(java.nio.charset.StandardCharsets.US_ASCII),0,b,o,s.length()); }
    private static void putInt(byte[] b, int o, int v) { b[o]=(byte)v;b[o+1]=(byte)(v>>8);b[o+2]=(byte)(v>>16);b[o+3]=(byte)(v>>24); }
    private static void putShort(byte[] b, int o, int v) { b[o]=(byte)v;b[o+1]=(byte)(v>>8); }
}
