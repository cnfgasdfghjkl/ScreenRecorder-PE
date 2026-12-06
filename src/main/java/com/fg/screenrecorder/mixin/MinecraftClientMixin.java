package com.fg.screenrecorder.mixin;

import com.fg.screenrecorder.ScreenRecorderMod;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.1.0 关键修复：在整帧渲染完成（世界 + HUD + GUI + 光影合成）后抓帧。
 * 旧版用 WorldRenderEvents.LAST，那时 HUD/UI 还没画，且光影尚未合成，
 * 所以只录到纯画面。这里改为 render 尾部抓帧，UI 和光影都能录进去。
 */
@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {
    @Inject(method = "render(Z)V", at = @At("TAIL"))
    private void screenRecorder$afterRender(boolean tick, CallbackInfo ci) {
        ScreenRecorderMod.captureFrameNow();
    }
}
