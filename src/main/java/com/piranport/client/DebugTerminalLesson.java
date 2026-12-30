package com.piranport.client;

import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** 只画示意界面，不创建真实菜单、不发送参数修改或快照请求。 */
final class DebugTerminalLesson extends TutorialOverlay {
    private final ItemStack terminal = PonderActions.stack("debug_terminal");
    private final ItemStack gun = PonderActions.stack("single_small_gun");

    private DebugTerminalLesson() {
        super("debug_terminal", 130, 115, 125, 135, 135, 140);
    }

    static void story(SceneBuilder scene, SceneBuildingUtil util) {
        new DebugTerminalLesson().play(scene, "Using the Debug Terminal");
    }

    @Override
    void draw(GuiGraphics g, int step, float t, float time) {
        caption(g, step, terminal, null, false);
        g.fill(4, 15, 176, 150, 0xff142334);
        g.fill(4, 15, 176, 17, 0xff67c8ce);
        PonderActions.icon(g, 12, 22, terminal);
        g.drawString(Minecraft.getInstance().font, terminal.getHoverName(), 34, 26, 0xfff1f6fa);
        float move = ease(t, 42, 63);
        boolean later = move > .5f;
        if (step < 2) {
            row(g, 44, "models", step == 0 && !later);
            row(g, 68, "report", step == 0 && later);
            if (step == 1) {
                button(g, 12, 101, 76, label("tab.parameters"), !later);
                button(g, 92, 101, 76, label("tab.controls"), later);
            }
            PonderActions.drawPointer(g, step == 0 ? 141 : 67 + Math.round(80 * move),
                    step == 0 ? 57 + Math.round(24 * move) : 114);
            return;
        }
        button(g, 12, 42, 76, label("tab.parameters"), step != 5);
        button(g, 92, 42, 76, label("tab.controls"), step == 5);
        switch (step) {
            case 2 -> {
                row(g, 67, "category.cannon", !later);
                button(g, 12, 91, 156, gun.getHoverName(), later);
                PonderActions.icon(g, 13, 118, gun);
                text(g, label("property.damage"), 36, 122);
                PonderActions.drawPointer(g, 143, 80 + Math.round(24 * move));
            }
            case 3 -> {
                text(g, label("property.damage"), 14, 72);
                g.fill(99, 66, 167, 85, 0xff08131e);
                g.drawString(Minecraft.getInstance().font, t < 12 ? "1" : "12", 106, 72, 0xff85e8b9);
                row(g, 91, "confirm", !later);
                row(g, 115, "save", later);
                PonderActions.drawPointer(g, 143, 104 + Math.round(24 * move));
            }
            case 4 -> {
                row(g, 67, "refresh", !later);
                row(g, 91, "reset_entry", later);
                row(g, 115, "reset_all", false);
                PonderActions.drawPointer(g, 143, 80 + Math.round(24 * move));
            }
            case 5 -> {
                row(g, 67, "control.debug", t < 34);
                row(g, 91, "control.hit", t >= 34 && t < 68);
                row(g, 115, "control.snapshot", t >= 68);
                PonderActions.drawPointer(g, 143, 80 + Math.round(24 * (ease(t, 24, 40) + ease(t, 58, 74))));
            }
        }
    }

    private static Component label(String key) {
        return Component.translatable("gui.piranportr.debug_terminal." + key);
    }

    private static void row(GuiGraphics g, int y, String key, boolean active) {
        button(g, 12, y, 156, label(key), active);
    }

    private static void text(GuiGraphics g, Component text, int x, int y) {
        g.drawString(Minecraft.getInstance().font, text, x, y, 0xfff1f6fa);
    }

    private static void button(GuiGraphics g, int x, int y, int width, Component title, boolean active) {
        var font = Minecraft.getInstance().font;
        g.fill(x, y, x + width, y + 20, active ? 0xffffd16a : 0xff394e65);
        float scale = Math.min(1f, (width - 8f) / Math.max(1, font.width(title)));
        g.pose().pushPose();
        g.pose().translate(x + width / 2f, y + 10, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, title, -font.width(title) / 2, -4, active ? 0xff30210a : 0xfff1f6fa, false);
        g.pose().popPose();
    }
}
