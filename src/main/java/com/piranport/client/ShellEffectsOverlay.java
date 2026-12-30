package com.piranport.client;

import com.piranport.registry.ModItems;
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

/** 只在思索画面绘制示意粒子，不向玩家所在的世界添加实体或特效。 */
final class ShellEffectsOverlay extends PonderElementBase implements PonderOverlayElement {
    enum Shot { VT, TYPE_3, BOTH }

    private final ItemStack vt = new ItemStack(ModItems.SMALL_VT_SHELL.get());
    private final ItemStack type3 = new ItemStack(ModItems.SMALL_TYPE3_SHELL.get());
    private static final Component VT_LABEL = Component.translatable("piranportr.ponder.shell_effects.vt");
    private static final Component TYPE_3_LABEL = Component.translatable("piranportr.ponder.shell_effects.type_3");
    private Shot shot;
    private int start;

    void show(SceneBuilder builder, Shot next) {
        builder.addKeyframe();
        builder.addInstruction(scene -> {
            start = scene.getCurrentTime();
            shot = next;
            scene.addElement(this);
            setVisible(true);
        });
    }

    @Override
    public void render(PonderScene scene, PonderUI ui, GuiGraphics g, float partialTick) {
        float elapsed = scene.getCurrentTime() - start + partialTick;
        // 末段同步慢放并定格，回拖时按同一场景时刻还原所有粒子。
        float t = shot == Shot.BOTH ? Math.min(30, elapsed / 2) : elapsed;
        float scale = Math.min(1.6f, Math.min((ui.width - 124) / 248f, (ui.height - 120) / 112f));
        g.pose().pushPose();
        g.pose().translate(ui.width / 2f, ui.height / 2f, 200);
        g.pose().scale(scale, scale, 1);
        sky(g);
        if (shot != Shot.TYPE_3) smoke(g, t);
        if (shot != Shot.VT) trails(g, t);
        label(g, -62, vt, VT_LABEL, shot != Shot.TYPE_3);
        label(g, 62, type3, TYPE_3_LABEL, shot != Shot.VT);
        g.pose().popPose();
    }

    private static void sky(GuiGraphics g) {
        g.fill(-125, -57, 125, 57, 0xFF111820);
        g.fillGradient(-124, -56, 124, 31, 0xFF37649C, 0xFFF9CE9B);
        for (int i = 0; i < 3; i++) {
            int x = -110 + 93 * i;
            int y = i == 1 ? -45 : -35;
            g.fill(x, y, x + 31, y + 3, 0x70FFE8CF);
            g.fill(x + 9, y - 3, x + 22, y, 0x70FFE8CF);
            g.fill(x + 24, y + 5, x + 37, y + 6, 0x55FFE8CF);
        }
        g.fill(-124, 30, 124, 31, 0xFFFFE7B2);
        g.fillGradient(-124, 31, 124, 56, 0xFF385774, 0xFF12263D);
        for (int i = 0; i < 18; i++) {
            int x = (i * 53) % 230 - 121;
            int y = 32 + i % 3;
            g.fill(x, y, x + 4 + i % 9, y + 1, 0x88ACDEEE);
        }
    }

    private static void label(GuiGraphics g, int x, ItemStack icon, Component name, boolean active) {
        var font = Minecraft.getInstance().font;
        int left = x - (font.width(name) + 19) / 2;
        g.renderFakeItem(icon, left, 36);
        g.drawString(font, name, left + 19, 40, active ? 0xFFFF99 : 0xA7B5C4);
    }

    private static void smoke(GuiGraphics g, float t) {
        float growth = Mth.clamp(t / 17, 0, 1);
        float opacity = Mth.clamp((52 - t) / 19, 0, 1);
        // 固定每一簇烟的偏移，暂停和回放都不会抖动。
        for (int i = 0; i < 14; i++) {
            float a = i * 2.4f;
            float spread = growth * (8 + i % 5 * 2) + t * .17f;
            int x = -65 + Math.round(Mth.cos(a) * spread + t * .12f);
            int y = Math.round(Mth.sin(a) * spread * .75f - t * .53f);
            int r = Math.round((5 + i % 4) * growth);
            puff(g, x, y, r, opacity * .67f, i % 3 == 0 ? 0x636572 : 0x272836);
            puff(g, x + i % 4 - 2, y - r, r / 2, opacity * .48f, 0x414459);
        }
        flash(g, -65, 0, t);
    }

    private static void trails(GuiGraphics g, float t) {
        float opacity = Mth.clamp((52 - t) / 18, 0, 1);
        for (int i = -5; i <= 5; i++) {
            float a = i * .24f;
            float length = (i % 2 == 0 ? 53 : 44) * Mth.clamp(t / 32, 0, 1);
            for (int j = 1; j <= 13; j++) {
                float d = length * j / 13;
                int x = 62 + Math.round(Mth.sin(a) * d);
                int y = 16 - Math.round(Mth.cos(a) * d + (13 - j) * t * .009f);
                if (j == 13) {
                    puff(g, x, y, 3, opacity, 0xE46F2A);
                    puff(g, x, y, 1, opacity, 0xFFFFB8);
                } else {
                    puff(g, x, y, 2, opacity * j / 16, 0xFFF2DF);
                }
            }
        }
        flash(g, 62, 16, t);
    }

    private static void flash(GuiGraphics g, int x, int y, float t) {
        int r = Math.round(10 - Math.abs(t - 4) * 1.5f);
        if (r <= 0) return;
        puff(g, x, y, r, .8f, 0xFFAD46);
        g.fill(x - r * 2, y - 1, x + r * 2, y + 1, 0xFFFFF2CA);
        g.fill(x - 1, y - r, x + 1, y + r, 0xFFFFF2CA);
    }

    private static void puff(GuiGraphics g, int x, int y, int r, float opacity, int rgb) {
        if (r < 1 || opacity <= 0) return;
        int color = (Math.round(255 * opacity) << 24) | rgb;
        int h = (r + 1) / 2;
        g.fill(x - r, y - h, x + r, y + h, color);
        if (h == r) return;
        g.fill(x - h, y - r, x + h, y - h, color);
        g.fill(x - h, y + h, x + h, y + r, color);
    }
}
