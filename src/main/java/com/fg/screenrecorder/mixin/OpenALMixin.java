package com.fg.screenrecorder.mixin;

import com.fg.screenrecorder.GameAudioCapture;
import org.lwjgl.openal.AL10;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;
import java.nio.ShortBuffer;

/**
 * PE 方案核心：拦截 OpenAL 的 alBufferData。
 * Minecraft 所有音效/音乐都通过此方法把解码后的 PCM 数据送进 OpenAL。
 * 在同一 JVM 内直接拿到这份数据，按提交时间混合成 WAV，
 * 从而录到"游戏内部声音"，完全绕开 Android 的系统音频隔离。
 */
@Mixin(AL10.class)
public class OpenALMixin {
    @Inject(method = "alBufferData(IILjava/nio/ShortBuffer;I)V", at = @At("HEAD"))
    private static void onShort(int buffer, int format, ShortBuffer data, int freq, CallbackInfo ci) {
        GameAudioCapture.INSTANCE.capture(data, format, freq);
    }

    @Inject(method = "alBufferData(IILjava/nio/ByteBuffer;I)V", at = @At("HEAD"))
    private static void onByte(int buffer, int format, ByteBuffer data, int freq, CallbackInfo ci) {
        GameAudioCapture.INSTANCE.capture(data, format, freq);
    }
}
