package com.piranport.client;

import net.createmod.ponder.api.scene.SceneBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import com.piranport.item.MissileLauncherItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 共用备战画面，第二段按实际攻击方式绘制示意轨迹。 */
final class WeaponLessonOverlay extends TutorialOverlay {
    private final WeaponTopic topic;
    private final ItemStack weapon;
    private final ItemStack companion;

    WeaponLessonOverlay(WeaponTopic topic, Item example) {
        super(topic.sceneId(), 125, 135);
        this.topic = topic;
        weapon = new ItemStack(example);
        companion = example instanceof MissileLauncherItem launcher
                ? new ItemStack(launcher.getAmmoItem()) : PonderActions.stack(topic == WeaponTopic.MELEE && example instanceof com.piranport.item.HatsuyukiMainGunItem
                        ? topic.icon : topic.companion);
    }

    void start(SceneBuilder scene) {
        play(scene, Component.translatable("piranportr.ponder." + topic.sceneId() + ".header").getString());
    }

    @Override
    void draw(GuiGraphics g, int step, float t, float time) {
        caption(g, step, weapon, null, false);
        g.fillGradient(3, 18, 176, 149, 0xff162e45, 0xff446b82);
        if (step == 0) {
            var font = Minecraft.getInstance().font;
            if (topic == WeaponTopic.SPEAR) {
                PonderActions.icon(g, 27 + Math.round(110 * Mth.sin(ease(t, 0, 100) * Mth.PI)), 68, weapon);
                return;
            }
            PonderActions.slot(g, 31, 70, weapon, 0xfff6cd83);
            PonderActions.slot(g, 132, 70, companion, 0xff8addeb);
            g.drawCenteredString(font, topic == WeaponTopic.MELEE ? "/" : "+", 89, 75, 0xffffffff);
            var lines = font.split(companion.getHoverName(), 154);
            for (int i = 0; i < lines.size(); i++) g.drawCenteredString(font, lines.get(i), 89, 104 + i * 10, 0xffd2f6ff);
            PonderActions.drawPointer(g, 146 - Math.round(ease(t, 25, 70) * 100), 85);
            return;
        }
        float u = ease(t % 110, 10, 89);
        g.fill(4, 110, 175, 148, 0xff174c67);
        g.fill(4, 109, 175, 111, 0xff91cee1);
        switch (topic) {
            case FIGHTER, AIR_ROCKET, DIVE, LEVEL, AIR_ASW, RECON, NUCLEAR -> sortie(g, u);
            case SHIELD, UMBRELLA -> {
                boolean above = topic == WeaponTopic.UMBRELLA;
                PonderActions.icon(g, 81, 82, weapon);
                PonderActions.icon(g, above ? 81 : 150 - Math.round(54 * u),
                        above ? 27 + Math.round(40 * u) : 82, companion);
                if (above) g.fill(64, 80, 114, 82, 0xff98f9c2);
                else g.fill(97, 65, 99, 109, 0xff98f9c2);
            }
            case MELEE -> {
                target(g, 107, 96);
                PonderActions.icon(g, 59 + Math.round(29 * Mth.sin(u * Mth.PI)), 86, weapon);
            }
            case SPEAR -> {
                target(g, 133, 92);
                PonderActions.icon(g, 12 + Math.round(132 * Mth.sin(u * Mth.PI)), 84, weapon);
            }
            case RAIL -> {
                PonderActions.icon(g, 15, 81, weapon);
                target(g, 145, 89);
                if (u > .2f && u < .7f) g.fill(31, 88, 146, 91, 0xff95edff);
            }
            case DEPTH -> {
                PonderActions.icon(g, 37, 83, weapon);
                target(g, 104, 134);
                PonderActions.icon(g, 44 + Math.round(52 * Math.min(1, u * 2)), 88 + Math.round(38 * u * u), companion);
            }
            case ANTI_SHIP, ANTI_AIR, ROCKET -> {
                PonderActions.icon(g, 10, 91, weapon);
                int end = topic == WeaponTopic.ANTI_AIR ? 37 : 99;
                target(g, 151, end);
                int y = Math.round(Mth.lerp(u, 99, end));
                if (topic != WeaponTopic.ROCKET) y -= Math.round(25 * Mth.sin(u * Mth.PI));
                PonderActions.icon(g, 19 + Math.round(124 * u), y - 8, companion);
            }
            default -> throw new IllegalStateException(topic.name());
        }
    }

    private void sortie(GuiGraphics g, float u) {
        int x = 20 + Math.round(132 * u);
        int y = 43;
        if (topic == WeaponTopic.DIVE) y += Math.round(42 * Mth.sin(u * Mth.PI));
        PonderActions.icon(g, x - 8, y - 8, topic == WeaponTopic.NUCLEAR ? companion : weapon);
        if (topic == WeaponTopic.RECON) {
            for (int i = 0; i < 58; i++) g.fill(x - i / 3, 51 + i, x + i / 3 + 1, 52 + i, 0x447af4cc);
            return;
        }
        int end = topic == WeaponTopic.AIR_ASW ? 134 : topic == WeaponTopic.FIGHTER ? 56 : 103;
        target(g, 131, end);
        if (u < .43f) return;
        float p = Math.min(1, (u - .43f) / .42f);
        int px = 77 + Math.round(54 * p);
        if (topic == WeaponTopic.FIGHTER || topic == WeaponTopic.AIR_ROCKET) {
            int py = Math.round(Mth.lerp(p, 49, end));
            g.fill(px - 4, py, px + 3, py + 2, 0xffffd271);
        } else {
            int from = topic == WeaponTopic.DIVE ? 84 : 48;
            int py = Math.round(Mth.lerp(p * p, from, end));
            PonderActions.icon(g, px - 8, py - 8, topic == WeaponTopic.NUCLEAR ? weapon : companion);
        }
    }

    private static void target(GuiGraphics g, int x, int y) {
        g.fill(x - 9, y - 3, x + 10, y + 4, 0xffbf474c);
        g.fill(x - 3, y - 7, x + 4, y + 7, 0xfff8ac87);
    }
}
