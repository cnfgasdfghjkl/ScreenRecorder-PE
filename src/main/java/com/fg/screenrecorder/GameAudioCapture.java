package com.fg.screenrecorder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * PE 游戏音频采集 v4：
 * - 沿用 v3 已验证正确的数据解析（format/freq/8-16位）
 * - 改为按 alBufferData 的真实时刻写入时间轴并叠加
 *   => 并发音效在同一时间点混合，不再串行拉长音轨，画面声音对齐。
 */
public final class GameAudioCapture {
    public static final GameAudioCapture INSTANCE = new GameAudioCapture();

    private static final int RATE = 44100;
    private static final int FMT_MONO8 = 4352, FMT_MONO16 = 4353, FMT_STEREO8 = 4354, FMT_STEREO16 = 4355;
    private static final int MAX_FRAMES = 300 * RATE; // 最长5分钟

    private volatile boolean recording = false;
    private long startNanos;
    private byte[] track;              // 交织立体声 16bit LE
    private float[] lBuf, rBuf;        // 浮点累加缓冲(避免环绕)
    private int trackFrames;           // 已分配帧数
    private int usedFrames;            // 实际使用到的帧

    private int calls = 0;
    private java.util.Map<Integer, Integer> formatCounts = new java.util.LinkedHashMap<>();
    private java.util.Map<Integer, Integer> freqCounts = new java.util.LinkedHashMap<>();

    public void start() {
        synchronized (this) {
            trackFrames = 60 * RATE;              // 初始60秒
            track = new byte[trackFrames * 4];
            lBuf = new float[trackFrames]; rBuf = new float[trackFrames];
            usedFrames = 0; calls = 0;
            formatCounts.clear(); freqCounts.clear();
            startNanos = System.nanoTime();
            recording = true;
        }
    }

    public void onBufferData(int bufferId, short[] pcm, int format, int freq) {
        if (!recording || pcm == null || pcm.length == 0) return;
        append(pcm, format, freq);
    }

    public void onBufferDataByte(int bufferId, byte[] bytes, int format, int freq) {
        if (!recording || bytes == null || bytes.length < 2) return;
        short[] pcm = new short[bytes.length / 2];
        java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
        append(pcm, format, freq);
    }

    private void append(short[] pcm, int format, int freq) {
        int ch = (format == FMT_STEREO16 || format == FMT_STEREO8) ? 2 : 1;
        boolean eight = (format == FMT_MONO8 || format == FMT_STEREO8);
        double step = (freq > 0 && freq != RATE) ? (double) freq / RATE : 1.0;
        int frames = (int) (pcm.length / ch / step);
        if (frames <= 0) return;

        // 转成目标采样率立体声
        short[] out = new short[frames * 2];
        for (int i = 0; i < frames; i++) {
            int src = (int) (i * step) * ch;
            if (src >= pcm.length) break;
            int l, r;
            if (eight) {
                l = ((pcm[src] & 0xff) - 128) << 8;
                r = (ch == 2 && src + 1 < pcm.length) ? (((pcm[src+1] & 0xff) - 128) << 8) : l;
            } else {
                l = pcm[src];
                r = (ch == 2 && src + 1 < pcm.length) ? pcm[src+1] : l;
            }
            out[i*2] = (short) (l * 0.4); out[i*2+1] = (short) (r * 0.4);
        }

        // 这次发声在音轨中的起始帧 = alBufferData 调用的真实时刻
        int startFrame = (int) (((System.nanoTime() - startNanos) / 1e9) * RATE);
        if (startFrame < 0 || startFrame >= MAX_FRAMES) return;

        synchronized (this) {
            if (!recording) return;
            calls++;
            formatCounts.merge(format, 1, Integer::sum);
            freqCounts.merge(freq, 1, Integer::sum);
            ensure(startFrame + frames);
            for (int i = 0; i < frames; i++) {
                int pos = (startFrame + i) * 4;
                if (pos + 3 >= track.length) break;
                int idx = startFrame + i;
                lBuf[idx] += out[i*2] / 32768.0f;
                rBuf[idx] += out[i*2+1] / 32768.0f;
            }
            usedFrames = Math.max(usedFrames, startFrame + frames);
        }
    }

    private void ensure(int needFrames) {
        if (needFrames <= trackFrames) return;
        int newFrames = Math.min(MAX_FRAMES, Math.max(needFrames, trackFrames * 2));
        byte[] nt = new byte[newFrames * 4];
        System.arraycopy(track, 0, nt, 0, track.length);
        track = nt;
        float[] nl = new float[newFrames], nr = new float[newFrames];
        System.arraycopy(lBuf, 0, nl, 0, lBuf.length);
        System.arraycopy(rBuf, 0, nr, 0, rBuf.length);
        lBuf = nl; rBuf = nr; trackFrames = newFrames;
    }

    private static int clamp(int v) { return Math.max(-32768, Math.min(32767, v)); }
    /** 软限幅：超过 0.7 幅度后平滑压缩，避免多个音效叠加时爆音 */
    private static short softClipF(float v) {
        float a = Math.abs(v);
        float y = a > 0.7f ? (float)Math.signum(v) * (0.7f + 0.3f * (float)Math.tanh((a - 0.7f) / 0.3f)) : v;
        return (short) (y * 32767);
    }
    private static int get16(byte[] b, int p) { return (b[p] & 0xff) | ((b[p+1] & 0xff) << 8); }
    private static void put16(byte[] b, int p, short v) { b[p]=(byte)v; b[p+1]=(byte)(v>>8); }

    public File stop(File out) {
        synchronized (this) {
            recording = false;
            try {
                int frames = Math.min(usedFrames, (int) (((System.nanoTime() - startNanos) / 1e9) * RATE) + 1);
                if (frames <= 0 || track == null) { debug(out, 0, frames); return null; }
                byte[] data = new byte[frames * 4];
                for (int i = 0; i < frames; i++) {
                    short l = softClipF(lBuf[i]), r = softClipF(rBuf[i]);
                    data[i*4]=(byte)l; data[i*4+1]=(byte)(l>>8);
                    data[i*4+2]=(byte)r; data[i*4+3]=(byte)(r>>8);
                }
                writeWav(out, data);
                debug(out, data.length, frames);
                return out;
            } catch (Exception e) { e.printStackTrace(); return null; }
        }
    }

    private static void writeWav(File f, byte[] data) throws IOException {
        try (FileOutputStream os = new FileOutputStream(f)) {
            byte[] h = new byte[44]; int dl = data.length;
            putStr(h,0,"RIFF"); putInt(h,4,36+dl); putStr(h,8,"WAVEfmt ");
            putInt(h,16,16); putShort(h,20,1); putShort(h,22,2);
            putInt(h,24,RATE); putInt(h,28,RATE*4); putShort(h,32,4); putShort(h,34,16);
            putStr(h,36,"data"); putInt(h,40,dl); os.write(h); os.write(data);
        }
    }

    private void debug(File wav, int bytes, int frames) {
        try {
            File f = new File(wav.getParentFile(), "audio_debug.txt");
            try (FileOutputStream os = new FileOutputStream(f)) {
                StringBuilder sb = new StringBuilder();
                sb.append("=== PE Audio Debug v4 ===\n");
                sb.append("duration_ms=").append((System.nanoTime()-startNanos)/1e6).append('\n');
                sb.append("calls=").append(calls).append(" frames=").append(frames)
                  .append(" usedFrames=").append(usedFrames).append(" bytes=").append(bytes).append('\n');
                sb.append("formatCounts=").append(formatCounts).append('\n');
                sb.append("freqCounts=").append(freqCounts).append('\n');
                os.write(sb.toString().getBytes("UTF-8"));
            }
        } catch (Exception ignored) {}
    }

    private static void putStr(byte[] b,int o,String s){System.arraycopy(s.getBytes(java.nio.charset.StandardCharsets.US_ASCII),0,b,o,s.length());}
    private static void putInt(byte[] b,int o,int v){b[o]=(byte)v;b[o+1]=(byte)(v>>8);b[o+2]=(byte)(v>>16);b[o+3]=(byte)(v>>24);}
    private static void putShort(byte[] b,int o,int v){b[o]=(byte)v;b[o+1]=(byte)(v>>8);}
}
