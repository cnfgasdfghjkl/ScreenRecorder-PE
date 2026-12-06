package com.fg.screenrecorder;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** 录屏设置界面（Ctrl+N 打开）。1.1.1: 按 Minecraft 语言自动中/英切换。 */
public class SettingsScreen extends Screen {
    private final Screen parent;
    private final ModConfig config;

    public SettingsScreen(Screen parent, ModConfig config) {
        super(Text.literal(I18n.title()));
        this.parent = parent;
        this.config = config;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int y = this.height / 2 - 80;
        int btnH = 20;
        int gap = 4;

        this.addDrawableChild(ButtonWidget.builder(
            Text.literal(I18n.quality(config.getResolution())),
            btn -> {
                config.nextResolution();
                btn.setMessage(Text.literal(I18n.quality(config.getResolution())));
            }
        ).dimensions(centerX - 100, y, 200, btnH).build());
        y += btnH + gap;

        this.addDrawableChild(ButtonWidget.builder(
            Text.literal(I18n.fps(config.getFps())),
            btn -> {
                config.nextFps();
                btn.setMessage(Text.literal(I18n.fps(config.getFps())));
            }
        ).dimensions(centerX - 100, y, 200, btnH).build());
        y += btnH + gap;

        this.addDrawableChild(ButtonWidget.builder(
            Text.literal(I18n.gameAudio(config.isRecordAudio())),
            btn -> {
                config.toggleRecordAudio();
                btn.setMessage(Text.literal(I18n.gameAudio(config.isRecordAudio())));
            }
        ).dimensions(centerX - 100, y, 200, btnH).build());
        y += btnH + gap;

        this.addDrawableChild(ButtonWidget.builder(
            Text.literal(I18n.mic(config.isRecordMic())),
            btn -> {
                config.toggleRecordMic();
                btn.setMessage(Text.literal(I18n.mic(config.isRecordMic())));
            }
        ).dimensions(centerX - 100, y, 200, btnH).build());
        y += btnH + gap + 8;

        this.addDrawableChild(ButtonWidget.builder(
            Text.literal(I18n.saveBack()),
            btn -> {
                config.save();
                this.client.setScreen(parent);
            }
        ).dimensions(centerX - 100, y, 200, btnH).build());
        y += btnH + gap;

        this.addDrawableChild(ButtonWidget.builder(
            Text.literal(I18n.cancel()),
            btn -> this.client.setScreen(parent)
        ).dimensions(centerX - 100, y, 200, btnH).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackgroundCompat(context, mouseX, mouseY, delta);
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 20, 0xFFFFFF);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(I18n.hint()),
            this.width / 2, this.height / 2 - 72, 0xAAAAAA);
    }

    /** 跨版本兼容：1.20.1 用单参数，1.20.2+/1.21 用四参数 */
    private void renderBackgroundCompat(DrawContext context, int mouseX, int mouseY, float delta) {
        try {
            java.lang.reflect.Method m = Screen.class.getMethod("renderBackground",
                DrawContext.class, int.class, int.class, float.class);
            m.invoke(this, context, mouseX, mouseY, delta);
        } catch (NoSuchMethodException e) {
            try {
                java.lang.reflect.Method m = Screen.class.getMethod("renderBackground", DrawContext.class);
                m.invoke(this, context);
            } catch (Exception ignored) {}
        } catch (Exception ignored) {}
    }

    @Override
    public boolean shouldPause() { return true; }
}
