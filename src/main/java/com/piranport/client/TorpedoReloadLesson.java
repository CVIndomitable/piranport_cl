package com.piranport.client;

import net.createmod.ponder.api.scene.SceneBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

final class TorpedoReloadLesson extends TutorialOverlay {
    private final ItemStack empty;
    private final ItemStack loaded;
    private final ItemStack ammo;
    private final String specification;
    private final boolean compatible;
    private final ItemStack upgrade = PonderActions.stack("torpedo_reload");
    private final ItemStack facility = PonderActions.stack("reload_facility");

    TorpedoReloadLesson(TorpedoExample pair) {
        super("weapon_lesson_tubes", 120, 125, 125, 125, 120);
        compatible = pair.launcher() != null;
        var example = compatible ? pair : TorpedoExample.standard();
        empty = new ItemStack(example.launcher());
        loaded = example.loaded();
        ammo = new ItemStack(example.ammo(), example.launcher().getTubeCount());
        specification = example.launcher().getCaliber() + " mm × " + example.launcher().getTubeCount();
    }

    void start(SceneBuilder scene) {
        play(scene, "Loading and firing torpedoes");
    }

    @Override
    void draw(GuiGraphics g, int step, float t, float time) {
        var font = Minecraft.getInstance().font;
        boolean shore = step == 4;
        float fraction = ease(t, 18, 85);
        boolean ready = (step == 1 || shore) && fraction >= 1;
        ItemStack subject = switch (step) {
            case 2 -> upgrade;
            case 3 -> loaded;
            case 4 -> facility;
            default -> empty;
        };
        if (!compatible && step == 0) {
            caption(g, step, subject, null, false, "piranportr.ponder.weapon_lesson_tubes.unmatched");
        } else {
            caption(g, step, subject, null, false);
        }
        g.fillGradient(3, 19, 176, 148, 0xff213c56, 0xff101f32);
        g.drawCenteredString(font, specification, 89, 31, 0xffffd16a);
        if (step == 3) {
            g.fill(4, 58, 175, 147, 0xff18536b);
            PonderActions.icon(g, 12, 91, t < 18 ? loaded : empty);
            if (t >= 18) {
                for (int i = 0; i < ammo.getCount(); i++) {
                    int x = 28 + Math.round(128 * fraction);
                    int y = 99 + Math.round((ammo.getCount() == 1 ? 0 : i / (ammo.getCount() - 1f) - .5f) * (15 + fraction * 51));
                    g.fill(x - 12, y, x, y + 1, 0xff9bdfee);
                    g.fill(x, y - 1, x + 6, y + 2, 0xffffe6ad);
                }
            }
            return;
        }
        if (step == 2) {
            PonderActions.icon(g, 13, 62, empty);
            PonderActions.icon(g, 13, 99, upgrade);
            bar(g, 66, 1, "150 s");
            bar(g, 103, 20f / 150, "20 s");
            return;
        }
        PonderActions.slot(g, 23, 68, ready ? ItemStack.EMPTY : ammo, 0);
        if (shore) PonderActions.icon(g, 81, 68, facility);
        else PonderActions.arrow(g, 79, 76, Math.round(20 * fraction));
        PonderActions.slot(g, 137, 68, ready ? loaded : empty, ready ? 0xff7ef4bb : 0);
        if (step == 0) {
            g.drawCenteredString(font, Component.literal("Tab"), 89, 110, 0xffc1f7ff);
        } else {
            g.fill(20, 108, 158, 116, 0xff071622);
            g.fill(21, 109, 21 + Math.round(136 * fraction), 115, 0xff7ef4bb);
            if (!shore) g.drawCenteredString(font, "R", 89, 124, 0xffffffff);
        }
    }

    private static void bar(GuiGraphics g, int y, float fraction, String value) {
        g.fill(37, y, 115, y + 8, 0xff091827);
        g.fill(37, y, 37 + Math.round(78 * fraction), y + 8, 0xff79cddd);
        g.drawString(Minecraft.getInstance().font, value, 121, y, 0xffffffff);
    }
}
