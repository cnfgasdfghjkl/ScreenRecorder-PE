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
 * PE 游戏音频采集 v2：
 * - alBufferData：缓存 PCM（数据上传，尚未播放）
 * - alSourcei(AL_BUFFER)：记录 source 绑定的 buffer
 * - alSourcePlay：真正发声时刻，把 buffer 数据放到时间轴
 * 这样声音时序正确，不再堆在加载瞬间产生"马赛克噪音"。
 */
@Mixin(AL10.class)
public class OpenALMixin {
    @Inject(method = "alBufferData(IILjava/nio/ShortBuffer;I)V", at = @At("HEAD"))
    private static void onBufShort(int buffer, int format, ShortBuffer data, int freq, CallbackInfo ci) {
        if (data == null) return;
        int n = data.remaining();
        short[] pcm = new short[n];
        data.get(pcm);
        data.position(data.position() - n);
        GameAudioCapture.INSTANCE.onBufferData(buffer, pcm, format, freq);
    }

    @Inject(method = "alBufferData(IILjava/nio/ByteBuffer;I)V", at = @At("HEAD"))
    private static void onBufByte(int buffer, int format, ByteBuffer data, int freq, CallbackInfo ci) {
        if (data == null) return;
        int n = data.remaining();
        byte[] bytes = new byte[n];
        data.get(bytes);
        data.position(data.position() - n);
        short[] pcm = new short[n / 2];
        java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
        GameAudioCapture.INSTANCE.onBufferData(buffer, pcm, format, freq);
    }

    @Inject(method = "alSourcei(III)V", at = @At("HEAD"))
    private static void onSourceI(int source, int param, int value, CallbackInfo ci) {
        GameAudioCapture.INSTANCE.onSourceBuffer(source, param, value);
    }

    @Inject(method = "alSourcePlay(I)V", at = @At("HEAD"))
    private static void onPlay(int source, CallbackInfo ci) {
        GameAudioCapture.INSTANCE.onSourcePlay(source);
    }
}
