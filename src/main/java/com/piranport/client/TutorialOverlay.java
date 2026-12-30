package com.piranport.client;

import net.createmod.ponder.api.element.PonderOverlayElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.foundation.PonderScene;
import net.createmod.ponder.foundation.element.PonderElementBase;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** 整幕演示共用思索的播放、暂停和分段跳转。画面与说明并排，避免原生引线横穿背包或遮住目标。 */
abstract class TutorialOverlay extends PonderElementBase implements PonderOverlayElement {
    private static final int WIDTH = 304;
    private static final int HEIGHT = 166;
    private final String id;
    private final int[] durations;
    private int start;

    TutorialOverlay(String id, int... durations) {
        this.id = id;
        this.durations = durations;
    }

    final void play(SceneBuilder scene, String title) {
        scene.title(id, title);
        scene.configureBasePlate(0, 0, 5);
        scene.removeShadow();
        scene.addInstruction(s -> {
            start = s.getCurrentTime();
            s.addElement(this);
            setVisible(true);
        });
        for (int duration : durations) {
            scene.addKeyframe();
            scene.idle(duration);
        }
        scene.markAsFinished();
    }

    @Override
    public final void render(PonderScene scene, PonderUI ui, GuiGraphics g, float partialTick) {
        if (Minecraft.getInstance().level == null) return;
        float time = Math.max(0, scene.getCurrentTime() - start + partialTick);
        int step = 0;
        float t = time;
        while (step + 1 < durations.length && t >= durations[step]) t -= durations[step++];
        // 给思索左侧的章节、顶部标题和下方时间轴留出空间。
        float scale = Math.min(1.65f, Math.min((ui.width - 82f) / WIDTH, (ui.height - 108f) / HEIGHT));
        g.pose().pushPose();
        g.pose().translate((ui.width - WIDTH * scale) / 2 + 15, (ui.height - HEIGHT * scale) / 2, 180);
        g.pose().scale(scale, scale, 1);
        float localTime = Math.min(t, durations[step]);
        draw(g, step, localTime, time - t + localTime);
        g.pose().popPose();
    }

    abstract void draw(GuiGraphics g, int step, float t, float time);

    final void caption(GuiGraphics g, int step, ItemStack icon, Component action, boolean pressed) {
        caption(g, step, icon, action, pressed, "piranportr.ponder." + id + ".text_" + (step + 1));
    }

    final void caption(GuiGraphics g, int step, ItemStack icon, Component action, boolean pressed, String textKey) {
        var font = Minecraft.getInstance().font;
        int left = 190;
        g.fill(left - 6, 12, WIDTH, 154, 0xee111b27);
        for (int i = 0; i < durations.length; i++) {
            int x = left + i * 108 / durations.length;
            g.fill(x, 19, left + (i + 1) * 108 / durations.length - 2, 21, i == step ? 0xffffd16a : 0xff516476);
        }
        PonderActions.icon(g, left, 29, icon);
        g.drawWordWrap(font, icon.getHoverName(), left + 21, 33, 87, 0xffffd78a);
        g.drawWordWrap(font, Component.translatable(textKey),
                left, 59, 105, 0xfff0f6fc);
        if (action != null) {
            int y = pressed ? 131 : 129;
            g.fill(left, y, WIDTH - 7, 146, pressed ? 0xffffcc60 : 0xff364e66);
            g.drawString(font, action, left + 53 - font.width(action) / 2, y + 4,
                    pressed ? 0xff462f13 : 0xffffffff, !pressed);
        }
    }

    static float ease(float t, float start, float end) {
        float p = Mth.clamp((t - start) / (end - start), 0, 1);
        return p * p * (3 - 2 * p);
    }
}
