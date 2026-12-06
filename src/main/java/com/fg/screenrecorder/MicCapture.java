package com.fg.screenrecorder;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;

/** PE (Pojav/FCL Edition) 麦克风采集：通过 JNI 调用 Android AAudio。
 *  native 库随 jar 打包，运行时解压加载。不依赖 Termux/ffmpeg 音频设备。 */
public final class MicCapture {
    static {
        try {
            String lib = extractLib("libpe_audio.so");
            System.load(lib);
        } catch (Throwable t) {
            System.err.println("[ScreenRecorder PE] native load failed: " + t);
        }
    }

    private static String extractLib(String name) throws Exception {
        File dir = new File(System.getProperty("java.io.tmpdir"), "screenrecorder-pe-" + System.getProperty("user.name", "u"));
        if (!dir.exists()) dir.mkdirs();
        File out = new File(dir, name);
        try (InputStream in = MicCapture.class.getResourceAsStream("/" + name)) {
            if (in == null) throw new Exception("missing " + name);
            try (OutputStream os = new java.io.FileOutputStream(out)) {
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            }
        }
        out.setExecutable(true, false);
        return out.getAbsolutePath();
    }

    public static native boolean nativeAvailable();
    public static native boolean nativeStart(String path, int rate, int ch);
    public static native long nativeStop();

    private static boolean started = false;
    public static boolean available() { try { return nativeAvailable(); } catch (Throwable t) { return false; } }

    public static boolean start(File wav, int rate, int ch) {
        try { started = nativeStart(wav.getAbsolutePath(), rate, ch); }
        catch (Throwable t) { started = false; }
        return started;
    }
    public static long stop() {
        if (!started) return 0;
        try { return nativeStop(); } catch (Throwable t) { return 0; }
        finally { started = false; }
    }
}
