package com.piranport.client;

import com.piranport.component.LoadedAmmo;
import com.piranport.aviation.AircraftDefinition;
import com.piranport.aviation.AircraftDefinitionService;
import com.piranport.aviation.AircraftStatsService;
import com.piranport.component.AircraftState;
import com.piranport.npc.deepocean.DeepOceanSubmarineEntity;
import com.piranport.registry.ModDataComponents;
import com.piranport.registry.ModEntityTypes;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/** 用海面剖面同时展示玩家动作和水下反馈。两位演员只由界面渲染，不加入世界、不触发战斗逻辑。 */
final class AswTutorialOverlay extends TutorialOverlay {
    private static final int WATER = 64, IMPACT = 115;
    private final ItemStack sonar = PonderActions.stack("standard_sonar");
    private final ItemStack launcher = PonderActions.stack("depth_charge_launcher");
    private final ItemStack empty = launcher.copy();
    private final ItemStack charge = PonderActions.stack("depth_charge");
    private final ItemStack plane = armedSwordfish();
    private static final PlayerSkin SKIN = new PlayerSkin(ResourceLocation.fromNamespaceAndPath("piranportr",
            "textures/entity/follower/normal/skin_8.png"), null, null, null, PlayerSkin.Model.SLIM, false);
    private RiggingPreviewPlayer ready, spent;
    private DeepOceanSubmarineEntity submarine;

    private AswTutorialOverlay() {
        super("asw_defense_detect_and_attack", 80, 75, 85, 75, 80);
        launcher.set(ModDataComponents.LOADED_AMMO.get(), new LoadedAmmo(1, "piranportr:depth_charge"));
    }

    private static ItemStack armedSwordfish() {
        ItemStack stack = PonderActions.stack("swordfish_asw");
        AircraftDefinition definition = AircraftDefinitionService.resolve(stack);
        int fullFuel = definition == null ? 32768 : AircraftStatsService.resolve(definition).fuelCapacity();
        AircraftState state = AircraftDefinitionService.stateOf(stack)
                .withCurrentFuel(fullFuel)
                .withPayloadLoaded(true);
        stack.set(ModDataComponents.AIRCRAFT_STATE.get(), state);
        return stack;
    }

    static void story(SceneBuilder scene, SceneBuildingUtil util) {
        new AswTutorialOverlay().play(scene, "Dropping Depth Charges");
    }

    private RiggingPreviewPlayer sailor(ClientLevel level, ItemStack item) {
        var actor = new RiggingPreviewPlayer(level, SKIN);
        var core = PonderActions.stack("small_ship_core");
        core.set(ModDataComponents.SHIP_CORE_ARMOR.get(), ItemContainerContents.fromItems(List.of(sonar)));
        actor.getInventory().selected = 0;
        actor.dress(core, new ItemStack[]{item});
        return actor;
    }

    @Override
    void draw(GuiGraphics g, int step, float t, float time) {
        var mc = Minecraft.getInstance();
        if (ready == null || ready.level() != mc.level) {
            ready = sailor(mc.level, launcher);
            spent = sailor(mc.level, empty);
            submarine = new DeepOceanSubmarineEntity(ModEntityTypes.DEEP_OCEAN_SUBMARINE.get(), mc.level);
        }
        boolean fired = step > 2 || step == 2 && t >= 26;
        float hit = step < 3 ? -1 : step == 3 ? t - 15 : 60;
        int sx = Math.round(144 - 14 * ease(time, 0, 136) + 10 * ease(hit, 0, 10));
        int px = 30 + Math.round(10 * ease(time, 0, 140));
        sea(g, time);
        // 不创建真实弹体。抬手、出手和受击都从当前帧重算，后退时恢复装填图标和姿态。
        float swing = step == 2 ? Mth.sin(Mth.PI * Mth.clamp((t - 15) / 18, 0, 1)) : 0;
        var girl = fired ? spent : ready;
        girl.attackAnim = girl.oAttackAnim = .6f * swing;
        actor(g, girl, px - 3 * swing, 41 + Mth.sin(time * .13f) - 2 * swing, 24, 118 + swing * 25, time);
        submarine.hurtTime = hit >= 0 && hit < 13 ? 8 : 0;
        actor(g, submarine, sx, 111 + 2 * Mth.sin(time * .09f), 18, 218, time);
        g.pose().pushPose();
        g.pose().translate(0, 0, 110);
        g.fill(px - 18, WATER, px + 16, WATER + 2, 0xffe7fdff);
        if (step < 3) {
            int len = 5 + Math.round(2 * Mth.sin(time * .15f));
            for (int a : new int[]{-1, 1}) for (int b : new int[]{-1, 1}) {
                int x = sx + 23 * a, y = 110 + 25 * b;
                g.fill(x, y, x - a * len, y + b * 2, 0xffffde67);
                g.fill(x, y, x + a * 2, y - b * len, 0xffffde67);
            }
        }
        if (step == 0 || step == 1) {
            var name = submarine.getType().getDescription();
            g.drawCenteredString(mc.font, name, Math.min(sx, 172 - mc.font.width(name) / 2), 71, 0xffffea91);
        }
        if (step == 2 && fired) {
            float u = Math.min(1, (t - 26) / 32);
            int x = flightX(px, u);
            int y = flightY(u) + Math.max(0, (int) t - 58);
            PonderActions.icon(g, x - 8, y - 8, charge);
            if (t >= 58) burst(g, IMPACT, WATER, t - 58, true);
            else {
                for (int i = 1; i <= 6; i++) {
                    float trail = u - .048f * i;
                    if (trail <= 0) break;
                    int tx = flightX(px, trail);
                    int ty = flightY(trail);
                    g.fill(tx, ty, tx + 2, ty + 2, 0xb0ffffff);
                }
            }
        }
        if (step == 3) {
            if (hit < 0) PonderActions.icon(g, IMPACT - 8, 83 + (int) t, charge);
            else burst(g, IMPACT, 106, hit, false);
        }
        if (step == 4) {
            PonderActions.icon(g, Math.round(10 + 138 * ease(t, 0, 80)), 7 + Math.round(3 * Mth.sin(t * .09f)), plane);
        }
        ItemStack selected = fired ? empty : launcher;
        int selectionX = Math.round(60 + 20 * ease(time, 85, 103));
        PonderActions.slot(g, 80, 146, selected, 0);
        PonderActions.slot(g, 60, 146, ItemStack.EMPTY, 0);
        PonderActions.slot(g, 100, 146, ItemStack.EMPTY, 0);
        g.renderOutline(selectionX - 2, 144, 20, 20, 0xffffce52);
        g.pose().popPose();
        ItemStack subject = switch (step) {
            case 0 -> sonar;
            case 1, 2 -> selected;
            case 3 -> charge;
            default -> plane;
        };
        caption(g, step, subject, step == 2 ? mc.options.keyUse.getTranslatedKeyMessage() : null,
                step == 2 && t >= 22 && t < 35);
    }

    private static int flightX(int origin, float u) {
        return Math.round(Mth.lerp(u, origin + 8, IMPACT));
    }

    private static int flightY(float u) {
        return Math.round(Mth.lerp(u, 39, WATER) - 99 * u * (1 - u));
    }

    private static void actor(GuiGraphics g, LivingEntity actor, float x, float y, int scale, float yaw, float time) {
        actor.tickCount = (int) time;
        actor.yBodyRotO = actor.yBodyRot = actor.yHeadRotO = actor.yHeadRot = yaw;
        actor.yRotO = yaw;
        actor.setYRot(yaw);
        g.flush();
        InventoryScreen.renderEntityInInventory(g, x, y, scale, new Vector3f(0, actor.getBbHeight() / 2, 0),
                new Quaternionf().rotationZ(Mth.PI).rotateX(.10f), null, actor);
    }

    private static void sea(GuiGraphics g, float time) {
        g.fill(0, 0, 176, 166, 0xff0f1f30);
        g.fillGradient(1, 1, 175, WATER, 0xff5196cb, 0xffe2f5ee);
        g.fillGradient(1, WATER, 175, 165, 0xff1889a2, 0xff092342);
        g.fill(1, WATER - 1, 175, WATER + 1, 0xffbaf6fd);
        for (int i = 0; i < 20; i++) {
            int x = 3 + (i * 67 + (int) (time * .4f)) % 158, y = WATER + (i * 31) % 17;
            g.fill(x, y, x + 4 + i % 9, y + 1, 0x809de9f8);
        }
        for (int i = 0; i < 15; i++) {
            int x = 6 + i * 47 % 160, y = 140 - (int) (time * .4f + i * 19) % 68;
            g.fill(x, y, x + 2, y + 2, 0x7686dfef);
        }
    }

    private static void burst(GuiGraphics g, int x, int y, float age, boolean splash) {
        float p = age / (splash ? 18 : 32);
        if (p >= 1) return;
        for (int i = 0; i < 24; i++) {
            float angle = i * 2.4f;
            float distance = (splash ? 21 : 34) * (1 - (1 - p) * (1 - p)) * (1 - .11f * (i % 4));
            int dx = Math.round(distance * Mth.cos(angle));
            int dy = Math.round(distance * Mth.sin(angle));
            int size = 1 + Math.round((splash ? 2 : 6) * (1 - p));
            int color = splash || i % 3 == 0 ? 0xffddfaff : i % 2 == 0 ? 0xffffa13c : 0xffffeb8e;
            int cy = y + (splash ? -Math.abs(dy) : dy);
            if (splash) g.fill(x + dx - size - 1, cy, x + dx + size, cy + size + 1, 0xff4abbd3);
            g.fill(x + dx - size, cy - size, x + dx + size, cy + size, color);
        }
    }
}
