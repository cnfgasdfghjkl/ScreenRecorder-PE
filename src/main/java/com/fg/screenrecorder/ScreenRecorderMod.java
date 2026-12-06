package com.fg.screenrecorder;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.io.File;

public class ScreenRecorderMod implements ClientModInitializer {
    public static final String MOD_ID = "screenrecorder";
    private static final Recorder recorder = new Recorder();
    static ModConfig config;
    private static boolean nWasDown = false;

    public static ModConfig getConfig() { return config; }

    /** 供 Mixin 在整帧渲染结束后调用（含 HUD/GUI/光影合成） */
    public static void captureFrameNow() { recorder.captureFrame(); }

    @Override
    public void onInitializeClient() {
        I18n.detect();
        config = ModConfig.load();

        // 1.1.0: 不再用 WorldRenderEvents.LAST（那时 HUD/UI/光影还没合成）
        // 改由 MinecraftClientMixin 在 render() 尾部抓帧，录到完整画面 + UI

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // 1.1.0: 不再用 setOverlayMessage 持续显示录制状态条——那会挡视野、被录进视频。
            // 录制状态只在按下 N 的瞬间用聊天栏提示（几秒后自然消失，不录进画面中央）。

            if (client.currentScreen == null) {
                long handle = client.getWindow().getHandle();
                boolean nDown = GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_N) == GLFW.GLFW_PRESS;
                boolean ctrlDown = GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                                || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;

                if (nDown && !nWasDown) {
                    if (ctrlDown) {
                        client.setScreen(new SettingsScreen(null, config));
                    } else {
                        toggleRecording();
                    }
                }
                nWasDown = nDown;
            } else {
                nWasDown = false;
            }
        });
    }

    private void toggleRecording() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (recorder.isRecording()) {
            File file = recorder.stop();
            if (file != null && file.exists()) {
                long sizeKB = file.length() / 1024;
                mc.inGameHud.getChatHud().addMessage(
                    Text.literal(I18n.stopMsg(recorder.getFrameCount(), sizeKB, file.getName()))
                );
            } else {
                mc.inGameHud.getChatHud().addMessage(Text.literal(I18n.notFound()));
            }
        } else {
            boolean started = recorder.start(config.getTargetHeight(), config.getFps(), config);
            if (started) {
                String audioInfo = "";
                if (config.isRecordAudio()) audioInfo += I18n.audioGame();
                if (config.isRecordMic()) audioInfo += I18n.audioMic();
                if (audioInfo.isEmpty()) audioInfo = I18n.audioNone();
                mc.inGameHud.getChatHud().addMessage(
                    Text.literal(I18n.startMsg(config.getResolution(), config.getFps(), audioInfo))
                );
                String warn = recorder.getWarning();
                if (warn != null && !warn.isEmpty()) {
                    mc.inGameHud.getChatHud().addMessage(Text.literal("§e[!] " + warn));
                }
            } else {
                String err = recorder.getFfmpegError();
                mc.inGameHud.getChatHud().addMessage(Text.literal(I18n.fail(err)));
                mc.inGameHud.getChatHud().addMessage(Text.literal(I18n.ffmpegTip()));
            }
        }
    }
}
