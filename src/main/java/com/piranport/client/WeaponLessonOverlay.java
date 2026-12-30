package com.piranport.client;

import com.piranport.aviation.AircraftDefinitionService;
import com.piranport.aviation.AircraftStatsService;
import com.piranport.component.LoadedAmmo;
import com.piranport.item.DepthChargeLauncherItem;
import com.piranport.item.MissileLauncherItem;
import com.piranport.registry.ModDataComponents;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 共用备战画面，第二段按实际攻击方式绘制示意轨迹。 */
final class WeaponLessonOverlay extends TutorialOverlay {
    private final WeaponTopic topic;
    private final ItemStack weapon;
    private final ItemStack empty;
    private final ItemStack loaded;
    private final ItemStack supply;
    private final ItemStack facility;
    private RiggingPreviewPlayer sailor;
    private boolean equipped;

    WeaponLessonOverlay(WeaponTopic topic, Item example) {
        super(topic.sceneId(), 125, 135);
        this.topic = topic;
        weapon = new ItemStack(example);
        ItemStack companion = example instanceof MissileLauncherItem launcher
                ? new ItemStack(launcher.getAmmoItem()) : PonderActions.stack(topic.companion);
        // 从核航弹打开时，演示用的主手物品是兼容的水平轰炸机。
        empty = topic == WeaponTopic.NUCLEAR ? companion : weapon;
        loaded = empty.copy();
        supply = topic == WeaponTopic.NUCLEAR ? weapon : companion;
        facility = example instanceof MissileLauncherItem launcher && launcher.canReloadInFacility()
                ? PonderActions.stack("reload_facility") : ItemStack.EMPTY;
        if (topic.chapter == PortChapter.AIR) {
            var definition = AircraftDefinitionService.resolve(empty);
            if (definition != null) {
                int capacity = AircraftStatsService.resolve(definition).fuelCapacity();
                var state = AircraftDefinitionService.stateOf(empty).withCurrentFuel(capacity)
                        .withPayload(definition.requiresPayload(), topic == WeaponTopic.NUCLEAR);
                loaded.set(ModDataComponents.AIRCRAFT_STATE.get(), state);
            }
        } else {
            int count = switch (example) {
                case DepthChargeLauncherItem depth -> depth.getChargeCount();
                case MissileLauncherItem missile -> missile.canReloadInFacility() ? missile.getBurstCount() : 1;
                default -> throw new IllegalArgumentException(topic.name());
            };
            loaded.set(ModDataComponents.LOADED_AMMO.get(),
                    new LoadedAmmo(count, BuiltInRegistries.ITEM.getKey(supply.getItem()).toString()));
        }
    }

    void start(SceneBuilder scene) {
        play(scene, Component.translatable("piranportr.ponder." + topic.sceneId() + ".header").getString());
    }

    @Override
    void draw(GuiGraphics g, int step, float t, float time) {
        if (step == 0) {
            prepare(g, t);
            return;
        }
        caption(g, step, weapon, null, false);
        g.fillGradient(3, 18, 176, 149, 0xff162e45, 0xff446b82);
        float u = ease(t, 10, 104);
        g.fill(4, 110, 175, 148, 0xff174c67);
        g.fill(4, 109, 175, 111, 0xff91cee1);
        switch (topic) {
            case FIGHTER, AIR_ROCKET, DIVE, LEVEL, AIR_ASW, RECON, NUCLEAR -> sortie(g, u);
            case DEPTH -> {
                PonderActions.icon(g, 37, 83, loaded);
                target(g, 104, 134);
                PonderActions.icon(g, 44 + Math.round(52 * Math.min(1, u * 2)), 88 + Math.round(38 * u * u), supply);
            }
            case ANTI_SHIP, ANTI_AIR, ROCKET -> {
                PonderActions.icon(g, 10, 91, loaded);
                int end = topic == WeaponTopic.ANTI_AIR ? 37 : 99;
                target(g, 151, end);
                int y = Math.round(Mth.lerp(u, 99, end));
                if (topic != WeaponTopic.ROCKET) y -= Math.round(25 * Mth.sin(u * Mth.PI));
                PonderActions.icon(g, 19 + Math.round(124 * u), y - 8, supply);
            }
            default -> throw new IllegalStateException(topic.name());
        }
    }

    // 设施装填与手动整备的操作不同，前者展示机器，后者展示变身后的快捷栏和按键。
    private void prepare(GuiGraphics g, float t) {
        var mc = Minecraft.getInstance();
        // 防空导弹和深弹按键即装入，没有设施或舰载机的等待读条。
        boolean instant = topic == WeaponTopic.ANTI_AIR || topic == WeaponTopic.DEPTH;
        float progress = instant ? (t >= 33 ? 1 : 0) : ease(t, 33, 98);
        boolean ready = progress >= 1;
        ItemStack current = ready ? loaded : empty;
        TutorialActors.deck(g);
        if (!facility.isEmpty()) {
            caption(g, 0, weapon, null, false);
            g.pose().pushPose();
            g.pose().translate(61, 66, 0);
            g.pose().scale(3.4f, 3.4f, 1);
            PonderActions.icon(g, 0, 0, facility);
            g.pose().popPose();
            g.drawCenteredString(mc.font, facility.getHoverName(), 88, 41, 0xffffffff);
        } else {
            if (sailor == null || sailor.level() != mc.level || equipped != ready) {
                sailor = new RiggingPreviewPlayer(mc.level);
                sailor.getInventory().selected = 0;
                sailor.dress(PonderActions.stack("large_ship_core"), new ItemStack[]{current});
                equipped = ready;
            }
            boolean select = (topic == WeaponTopic.LEVEL || topic == WeaponTopic.NUCLEAR) && t < 25;
            var key = select ? ModKeyMappings.SWITCH_AMMO : ModKeyMappings.MANUAL_RELOAD;
            caption(g, 0, weapon, key.getTranslatedKeyMessage(), select ? t >= 6 && t < 22 : t >= 31 && t < 43);
            TutorialActors.draw(g, sailor, 88, 83, 38, 160, t);
        }
        g.fill(3, 3, 173, 32, 0xcc10202d);
        PonderActions.icon(g, 9, 9, supply);
        g.drawWordWrap(mc.font, supply.getHoverName(), 31, 9, 138, 0xffe3f5ff);
        PonderActions.slot(g, 24, 135, current, ready ? 0xff7df3bd : 0xffffd274);
        if (instant) {
            int count = loaded.get(ModDataComponents.LOADED_AMMO.get()).count();
            g.drawString(mc.font, (ready ? count : 0) + " / " + count, 52, 140, 0xffffffff);
            return;
        }
        g.fill(49, 139, 153, 149, 0xff142535);
        g.fill(51, 141, 51 + Math.round(100 * progress), 147, 0xff7df3bd);
    }

    private void sortie(GuiGraphics g, float u) {
        int x = 20 + Math.round(132 * u);
        int y = 43;
        if (topic == WeaponTopic.DIVE) y += Math.round(42 * Mth.sin(u * Mth.PI));
        PonderActions.icon(g, x - 8, y - 8, loaded);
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
            PonderActions.icon(g, px - 8, py - 8, supply);
        }
    }

    private static void target(GuiGraphics g, int x, int y) {
        g.fill(x - 9, y - 3, x + 10, y + 4, 0xffbf474c);
        g.fill(x - 3, y - 7, x + 4, y + 7, 0xfff8ac87);
    }
}
