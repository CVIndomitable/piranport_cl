package com.piranport.client;

import com.piranport.combat.ReloadHelper;
import com.piranport.combat.cannon.FireControlRadarTracking;
import com.piranport.item.*;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/** 每种强化功能独立成幕，参数取自本次打开的物品。 */
final class EnhancementLesson extends TutorialOverlay {
    private final WeaponTopic topic;
    private final ItemStack part;
    private final Component effect;
    private final Component weight;

    static boolean isCorePart(Item item) {
        return item instanceof ArmorPlateItem || item instanceof EngineItem || item instanceof TorpedoReloadItem;
    }

    static PortChapter chapterFor(WeaponTopic topic) {
        return switch (topic) {
            case ARMOR, ENGINE, RELOAD -> PortChapter.CORE;
            case SONAR, RADAR, AIR_RADAR, FIRE_CONTROL -> PortChapter.DETECTION;
            case CIWS -> PortChapter.ORDNANCE;
            default -> null;
        };
    }

    static String id(WeaponTopic topic) {
        return "equipment_lesson_" + topic.name().toLowerCase(Locale.ROOT);
    }

    EnhancementLesson(WeaponTopic topic, Item item) {
        super(id(topic), 125, 135);
        this.topic = topic;
        part = new ItemStack(item);
        int load;
        switch (item) {
            case ArmorPlateItem plate -> {
                load = plate.getWeight();
                effect = Component.translatable("tooltip.piranportr.armor_bonus", plate.getArmorBonus())
                        .append("   ").append(Component.translatable("tooltip.piranportr.protection_level", plate.getProtectionLevel()));
            }
            case EngineItem engine -> {
                load = engine.getWeight();
                effect = Component.translatable("tooltip.piranportr.engine.speed_bonus", Math.round(engine.getSpeedBonus() * 100));
            }
            case SonarItem sonar -> {
                load = sonar.getWeight();
                effect = Component.translatable("tooltip.piranportr.sonar.radius", sonar.getRadius());
            }
            case RadarItem radar -> {
                load = radar.getWeight();
                effect = Component.translatable("tooltip.piranportr.radar.range", radar.getRange());
            }
            case FireControlRadarItem radar -> {
                load = radar.getWeight();
                var tracking = FireControlRadarTracking.forLevel(radar.getLevel());
                effect = Component.translatable("piranportr.ponder.equipment.tracking", radar.getLevel(), Math.round(tracking.range()));
            }
            case TorpedoReloadItem reload -> {
                load = reload.getWeight();
                effect = Component.literal(ReloadHelper.STANDARD_TORPEDO_RELOAD_TICKS / 20 + " s → "
                        + ReloadHelper.TORPEDO_RELOAD_TICKS / 20 + " s");
            }
            case AutoCIWSItem gun -> {
                load = gun.getWeight();
                effect = Component.translatable("piranportr.ponder.equipment.ciws_range", gun.getConfig().range().get());
            }
            default -> throw new IllegalArgumentException(item.toString());
        }
        weight = Component.translatable("tooltip.piranportr.weight", load);
    }

    void start(SceneBuilder scene) {
        play(scene, Component.translatable("piranportr.ponder." + id(topic) + ".header").getString());
    }

    @Override
    void draw(GuiGraphics g, int step, float t, float time) {
        caption(g, step, part, null, false);
        var font = Minecraft.getInstance().font;
        g.fill(3, 12, 177, 154, 0xff102337);
        g.fill(3, 12, 177, 14, 0xff66ced1);
        PonderActions.icon(g, 13, 21, part);
        g.drawString(font, weight, 37, 25, 0xffffd686);
        g.fillGradient(8, 44, 172, 102, 0xff263e62, 0xff75b1cb);
        g.fillGradient(8, 102, 172, 124, 0xff205677, 0xff11314a);
        g.fill(8, 101, 172, 102, 0xffbeeaf5);
        float u = ease(t % 112, 8, 88);
        switch (topic) {
            case ARMOR -> {
                ship(g, 54, 99);
                for (int i = 0; i < 3; i++) g.fill(74 + 4 * i, 76, 77 + 4 * i, 104, 0xffb4d9ea);
                int x = 156 - Math.round(70 * u);
                g.fill(x, 88, x + 8, 91, 0xffffac55);
                if (u > .9f) g.fill(85, 82, 88, 97, 0xffffedab);
            }
            case ENGINE -> {
                int x = 30 + Math.round(115 * u);
                ship(g, x, 99);
                for (int i = 0; i < 4; i++) {
                    int end = x - 12 - (int) ((t + i * 5) % 18);
                    if (end > 14) g.fill(end - 6, 102 + i * 3, end, 103 + i * 3, 0xffb9f2ff);
                }
            }
            case RELOAD -> {
                int slow = ReloadHelper.STANDARD_TORPEDO_RELOAD_TICKS;
                int fast = ReloadHelper.TORPEDO_RELOAD_TICKS;
                for (int i = 0; i < 2; i++) {
                    int y = 55 + 25 * i;
                    if (i == 1) PonderActions.icon(g, 14, y - 4, part);
                    g.fill(36, y, 159, y + 9, 0xff0a1c31);
                    float fill = Math.min(1f, u * slow / (i == 0 ? slow : fast));
                    g.fill(37, y + 1, 37 + Math.round(121 * fill), y + 8, i == 0 ? 0xffafc8dc : 0xff7de7ad);
                }
            }
            case SONAR, RADAR, AIR_RADAR -> {
                ship(g, 28, 99);
                int y = topic == WeaponTopic.SONAR ? 114 : topic == WeaponTopic.AIR_RADAR ? 62 : 99;
                int x = 41 + Math.round(116 * u);
                g.fill(x, 47, x + 2, 122, 0x997cf4d7);
                if (topic == WeaponTopic.AIR_RADAR) plane(g, 132, y);
                else ship(g, 132, y);
                if (x >= 119) g.renderOutline(115, y - 13, 34, 20, 0xffffdd6b);
            }
            case FIRE_CONTROL, CIWS -> {
                ship(g, 28, 99);
                boolean air = topic == WeaponTopic.CIWS;
                if (air) plane(g, 143, 59);
                else {
                    ship(g, 143, 99);
                    g.renderOutline(126, 85, 34, 20, 0xffffc563);
                }
                for (int i = 0; i < (air ? 5 : 1); i++) {
                    float f = air ? (u + .12f * i) % 1 : u;
                    int x = 38 + Math.round(105 * f);
                    int y = Math.round(91 - (air ? 32 * f : 79 * f * (1 - f)));
                    g.fill(x, y, x + 4, y + 2, 0xffffd275);
                }
            }
            default -> throw new IllegalStateException(topic.name());
        }
        g.drawCenteredString(font, effect, 90, 133, 0xffa3f3d7);
    }

    private static void ship(GuiGraphics g, int x, int y) {
        g.fill(x - 4, y - 10, x + 4, y - 3, 0xffd7e2e8);
        g.fill(x - 12, y - 4, x + 13, y + 1, 0xff253247);
        g.fill(x - 10, y + 1, x + 10, y + 3, 0xffd05b54);
    }

    private static void plane(GuiGraphics g, int x, int y) {
        g.fill(x - 10, y - 2, x + 11, y + 1, 0xffefefea);
        g.fill(x - 2, y - 8, x + 2, y + 6, 0xffb5d6ea);
        g.fill(x + 7, y - 5, x + 10, y, 0xffed705d);
    }
}
