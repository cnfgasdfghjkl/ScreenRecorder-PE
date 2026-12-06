package com.fg.screenrecorder;

import net.minecraft.client.MinecraftClient;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;

/** 简单中英文切换：按 Minecraft 语言设置（options.txt 的 lang:）决定界面语言。
 *  中文(zh*)显示中文，其他一律英文。用文件读取而非反射，跨 1.20/1.21 通用。 */
public final class I18n {
    public static boolean zh = true;

    public static void detect() {
        try {
            File f = new File(MinecraftClient.getInstance().runDirectory, "options.txt");
            String lang = "";
            if (f.exists()) {
                try (BufferedReader r = new BufferedReader(new FileReader(f))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        if (line.startsWith("lang:")) { lang = line.substring(5).trim(); break; }
                    }
                }
            }
            if (lang.isEmpty()) lang = java.util.Locale.getDefault().getLanguage();
            zh = lang.toLowerCase().startsWith("zh");
        } catch (Exception e) {
            zh = true;
        }
    }

    public static String t(String cn, String en) { return zh ? cn : en; }

    // ---- 常用文案 ----
    public static String title() { return t("录屏设置", "Recording Settings"); }
    public static String quality(String v) { return t("画质: " + v, "Quality: " + v); }
    public static String fps(int v) { return t("帧率: " + v + " fps", "Frame rate: " + v + " fps"); }
    public static String gameAudio(boolean on) { return t("录制游戏声音: " + (on ? "§a开" : "§c关"), "Record game audio: " + (on ? "§aON" : "§cOFF")); }
    public static String mic(boolean on) { return t("录制麦克风: " + (on ? "§a开" : "§c关"), "Record microphone: " + (on ? "§aON" : "§cOFF")); }
    public static String saveBack() { return t("保存并返回", "Save & Back"); }
    public static String cancel() { return t("取消", "Cancel"); }
    public static String hint() { return t("点击按钮循环切换选项", "Click buttons to cycle options"); }
    public static String startMsg(String res, int fps, String audio) {
        return zh ? ("§a[录屏] §f开始录制(含UI) §7(" + res + ", " + fps + "fps, 原速," + audio + ")§f 保存到 screenshots，按 §bN §f停止")
                  : ("§a[Recorder] §fRecording started (with UI) §7(" + res + ", " + fps + "fps, realtime," + audio + ")§f saving to screenshots, press §bN §fto stop");
    }
    public static String stopMsg(int frames, long kb, String name) {
        return zh ? ("§a[录屏] §f录制结束 §7(" + frames + "帧, " + kb + "KB)§f 已保存: §b" + name)
                  : ("§a[Recorder] §fRecording stopped §7(" + frames + " frames, " + kb + "KB)§f saved: §b" + name);
    }
    public static String notFound() { return t("§c[录屏] §f录制结束，但输出文件未找到", "§c[Recorder] §fStopped, but output file not found"); }
    public static String fail(String err) {
        return zh ? ("§c[录屏] §f启动失败！" + err) : ("§c[Recorder] §fFailed to start! " + err);
    }
    public static String ffmpegTip() { return t("§7提示：需要安装 ffmpeg。PC 端直接装 ffmpeg；安卓 Termux 执行 pkg install ffmpeg", "§7Tip: ffmpeg is required. Install it on PC; on Android Termux run: pkg install ffmpeg"); }
    public static String audioNone() { return t(" 无音频", " no audio"); }
    public static String audioFallback() { return t("音频输入不可用，已改用纯视频录制", "Audio input unavailable; recording video only"); }
    public static String gameAudioUnavailablePE() { return t("安卓版不支持录制游戏声音（系统限制），麦克风可用", "Game audio capture is not supported on Android (system restriction); microphone works"); }
    public static String audioGame() { return t(" 游戏声音", " game audio"); }
    public static String audioMic() { return t(" 麦克风", " microphone"); }
}
