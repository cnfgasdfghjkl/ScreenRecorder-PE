package com.fg.screenrecorder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * PE 游戏音频采集（v2）：
 * - alBufferData 时把 PCM 按 bufferId 缓存（此刻只是"上传数据"，还没播放）
 * - alSourcei(AL_BUFFER) 时记录 source -> buffer
 * - alSourcePlay 时（真正发声）才把该 buffer 的 PCM 放到当前时间轴
 * 这样声音与播放时刻对齐，不再全部堆在加载瞬间。
 */
public final class GameAudioCapture {
    public static final GameAudioCapture INSTANCE = new GameAudioCapture();

    private static final int RATE = 44100;
    private static final int MAX_SECONDS = 600;
    private static final int AL_BUFFER = 4105;
    private static final int FMT_MONO8 = 4352, FMT_MONO16 = 4353, FMT_STEREO8 = 4354, FMT_STEREO16 = 4355;

    private volatile boolean recording = false;
    private long startNanos;
    private double[][] mix;
    private int slots;
    private final Map<Integer, short[]> buffers = new HashMap<>();
    private final Map<Integer, int[]> sourceBufs = new HashMap<>();

    public void start() {
        synchronized (this) {
            slots = MAX_SECONDS * 50;
            mix = new double[slots][2];
            buffers.clear(); sourceBufs.clear();
            startNanos = System.nanoTime();
            recording = true;
        }
    }

    /** alBufferData: 只缓存数据，不写时间轴 */
    public void onBufferData(int bufferId, short[] pcm, int format, int freq) {
        if (!recording || pcm == null || pcm.length == 0) return;
        try {
            boolean stereo = (format == FMT_STEREO16 || format == FMT_STEREO8);
            boolean eight = (format == FMT_MONO8 || format == FMT_STEREO8);
            int ch = stereo ? 2 : 1;
            // 转成目标采样率的立体声 short[]（交织 L,R）
            double step = (double) freq / RATE;
            int frames = (int) (pcm.length / ch / step);
            short[] out = new short[frames * 2];
            for (int i = 0; i < frames; i++) {
                int src = (int) (i * step) * ch;
                if (src >= pcm.length) break;
                int l, r;
                if (eight) { // 无符号8位
                    l = (pcm[src] & 0xff) - 128;
                    r = stereo && src + 1 < pcm.length ? (pcm[src+1] & 0xff) - 128 : l;
                    l <<= 8; r <<= 8;
                } else {
                    l = pcm[src];
                    r = stereo && src + 1 < pcm.length ? pcm[src+1] : l;
                }
                out[i*2] = (short) l; out[i*2+1] = (short) r;
            }
            synchronized (this) { if (recording) buffers.put(bufferId, out); }
        } catch (Exception ignored) {}
    }

    /** alSourcei(source, AL_BUFFER, buffer): 记录绑定 */
    public void onSourceBuffer(int source, int param, int value) {
        if (!recording || param != AL_BUFFER) return;
        synchronized (this) { sourceBufs.put(source, new int[]{value}); }
    }

    /** alSourcePlay(source): 真正播放时刻，把绑定 buffer 的数据写到时间轴 */
    public void onSourcePlay(int source) {
        if (!recording) return;
        short[] pcm;
        synchronized (this) {
            int[] b = sourceBufs.get(source);
            if (b == null) return;
            pcm = buffers.get(b[0]);
        }
        if (pcm == null || pcm.length == 0) return;
        double startSec = (System.nanoTime() - startNanos) / 1e9;
        int startSlot = (int) (startSec * 50);
        synchronized (this) {
            if (!recording) return;
            for (int i = 0; i < pcm.length / 2; i++) {
                int slot = startSlot + i / 882;
                if (slot >= slots) break;
                if (slot < 0) continue;
                mix[slot][0] += pcm[i*2] / 32768.0;
                mix[slot][1] += pcm[i*2+1] / 32768.0;
            }
        }
    }

    public File stop(File out) {
        synchronized (this) {
            recording = false;
            try {
                int used = Math.min(slots, (int) ((System.nanoTime() - startNanos) / 1e9 * 50) + 1);
                short[] pcm = new short[used * 882 * 2];
                for (int s = 0; s < used; s++)
                    for (int j = 0; j < 882; j++) {
                        pcm[s*882*2 + j*2] = (short)(clamp(mix[s][0]) * 32767);
                        pcm[s*882*2 + j*2+1] = (short)(clamp(mix[s][1]) * 32767);
                    }
                writeWav(out, pcm);
                return out;
            } catch (Exception e) { e.printStackTrace(); return null; }
        }
    }

    private static double clamp(double v) { return Math.max(-1.0, Math.min(1.0, v)); }

    private static void writeWav(File f, short[] pcm) throws IOException {
        try (FileOutputStream os = new FileOutputStream(f)) {
            byte[] h = new byte[44]; int dataLen = pcm.length * 2;
            putStr(h,0,"RIFF"); putInt(h,4,36+dataLen); putStr(h,8,"WAVEfmt ");
            putInt(h,16,16); putShort(h,20,1); putShort(h,22,2);
            putInt(h,24,RATE); putInt(h,28,RATE*4); putShort(h,32,4); putShort(h,34,16);
            putStr(h,36,"data"); putInt(h,40,dataLen); os.write(h);
            java.nio.ByteBuffer bb = java.nio.ByteBuffer.allocate(dataLen).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            bb.asShortBuffer().put(pcm); os.write(bb.array());
        }
    }
    private static void putStr(byte[] b,int o,String s){System.arraycopy(s.getBytes(java.nio.charset.StandardCharsets.US_ASCII),0,b,o,s.length());}
    private static void putInt(byte[] b,int o,int v){b[o]=(byte)v;b[o+1]=(byte)(v>>8);b[o+2]=(byte)(v>>16);b[o+3]=(byte)(v>>24);}
    private static void putShort(byte[] b,int o,int v){b[o]=(byte)v;b[o+1]=(byte)(v>>8);}
}
