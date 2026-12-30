package com.piranport.client;

import com.piranport.combat.TransformationManager;
import com.piranport.component.FuelData;
import com.piranport.item.ShipCoreItem;
import com.piranport.item.ShipFuel;
import com.piranport.registry.ModDataComponents;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.joml.Quaternionf;
import org.joml.Vector2i;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** 背包里的核心操作。每一帧只读演示用物品，既不打开菜单，也不向玩家背包发点击。 */
final class CoreInventoryOverlay extends TutorialOverlay {
    private enum Lesson { INSTALL, REMOVE, FUEL, VOYAGE }
    private record Point(int x, int y) {
        Point towards(Point other, float progress) {
            return new Point(Math.round(Mth.lerp(progress, x, other.x)), Math.round(Mth.lerp(progress, y, other.y)));
        }
    }

    // 原版 InventoryMenu 的物品左上角坐标。副手在人物右侧的盾牌格。
    private static final Point SOURCE = new Point(26, 102), CORE = new Point(134, 102);
    private static final Point SPARE = new Point(26, 120), OFFHAND = new Point(77, 62);
    private static final Component LEFT = Component.translatable("key.mouse.left");
    private static final Component RIGHT = Component.translatable("key.mouse.right");
    private final Lesson lesson;
    private final ItemStack part, before, after;
    private RiggingPreviewPlayer plain, equipped;

    static void install(SceneBuilder scene, Item equipment) {
        new CoreInventoryOverlay(Lesson.INSTALL, new ItemStack(equipment), "enhancement_slot_install_enhancement", 56, 64, 95)
                .play(scene, "Installing an Enhancement");
    }

    static void remove(SceneBuilder scene, Item equipment) {
        new CoreInventoryOverlay(Lesson.REMOVE, new ItemStack(equipment), "enhancement_slot_remove_enhancement", 64, 84)
                .play(scene, "Removing an Enhancement");
    }

    static void fuel(SceneBuilder scene, SceneBuildingUtil util) {
        new CoreInventoryOverlay(Lesson.FUEL, PonderActions.stack("fuel"), "enhancement_slot_fuel_drop", 56, 64, 74, 124)
                .play(scene, "Refueling in Your Inventory");
    }

    static void voyage(SceneBuilder scene, SceneBuildingUtil util) {
        new CoreInventoryOverlay(Lesson.VOYAGE, PonderActions.stack("fuel"), "first_voyage_fuel_and_transform", 56, 64, 74, 96, 92)
                .play(scene, "Fuel and Transformation");
    }

    private CoreInventoryOverlay(Lesson lesson, ItemStack part, String id, int... durations) {
        super(id, durations);
        this.lesson = lesson;
        boolean fuel = lesson == Lesson.FUEL || lesson == Lesson.VOYAGE;
        this.part = part;
        before = PonderActions.stack(lesson == Lesson.VOYAGE ? "small_ship_core" : "medium_ship_core");
        int capacity = ((ShipCoreItem) before.getItem()).getShipType().effectiveFuelCapacity();
        int gain = fuel ? ShipFuel.plan(part, capacity).points() : 0;
        // 补给一幕留一桶的空间，下一桶在同一次演示中被拒收。首次出航则从空油箱开始。
        int initial = lesson == Lesson.FUEL ? capacity - gain : 0;
        before.set(ModDataComponents.SHIP_CORE_FUEL.get(), new FuelData(initial, capacity));
        after = before.copy();
        if (fuel) after.set(ModDataComponents.SHIP_CORE_FUEL.get(), new FuelData(initial + gain, capacity));
        else after.set(ModDataComponents.SHIP_CORE_ARMOR.get(), ItemContainerContents.fromItems(List.of(part)));
    }

    @Override
    void draw(GuiGraphics g, int step, float t, float time) {
        var level = Minecraft.getInstance().level;
        if (plain == null || plain.level() != level) {
            plain = new RiggingPreviewPlayer(level);
            if (lesson == Lesson.VOYAGE) {
                equipped = new RiggingPreviewPlayer(level);
                equipped.dress(after, new ItemStack[0]);
            }
        }
        boolean inOffhand = lesson == Lesson.VOYAGE && (step == 3 && t >= 56 || step == 4 && t < 18);
        inventory(g, inOffhand, (int) time);
        if (lesson == Lesson.REMOVE) removePart(g, step, t);
        else if (step < 3) insert(g, step, t);
        else if (lesson == Lesson.FUEL) fullTank(g, t);
        else moveCore(g, step, t);
    }

    private void inventory(GuiGraphics g, boolean inOffhand, int tick) {
        var mc = Minecraft.getInstance();
        g.blit(InventoryScreen.INVENTORY_LOCATION, 0, 0, 0, 0, 176, 166);
        g.drawString(mc.font, Component.translatable("container.crafting"), 97, 8, 0xff404040, false);
        g.blitSprite(RecipeBookComponent.RECIPE_BUTTON_SPRITES.get(true, false), 104, 61, 20, 18);
        var player = inOffhand ? equipped : plain;
        // 复用原版槽位图集；背包只作布景，物品和实际玩家相互隔离。
        for (var slot : player.inventoryMenu.slots) {
            var empty = slot.getNoItemIcon();
            if (empty != null && !(inOffhand && slot.getSlotIndex() == 40)) {
                g.blit(slot.x, slot.y, 0, 16, 16, mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(empty.getSecond()));
            }
        }
        player.tickCount = tick;
        player.yBodyRotO = player.yBodyRot = player.yHeadRotO = player.yHeadRot = inOffhand ? 138 : 166;
        g.flush();
        InventoryScreen.renderEntityInInventory(g, 51, 44, inOffhand ? 24 : 30, new Vector3f(0, .94f, 0),
                new Quaternionf().rotationZ(Mth.PI).rotateX(.1f), null, player);
    }

    private void insert(GuiGraphics g, int step, float t) {
        boolean lifted = step > 0 || t >= 35;
        boolean stored = step > 1 || step == 1 && t >= 46;
        Point cursor = step == 0 ? new Point(80, 126).towards(SOURCE, ease(t, 3, 24))
                : step == 1 ? SOURCE.towards(CORE, ease(t, 0, 35)) : CORE;
        if (step < 2 && !stored) {
            Point target = step == 0 ? SOURCE : CORE;
            g.renderOutline(target.x - 1, target.y - 1, 18, 18, 0xfff6d96f);
        }
        if (!lifted) item(g, SOURCE, part);
        if (lesson == Lesson.FUEL) item(g, SPARE, part);
        item(g, CORE, stored ? after : before);
        boolean click = step == 0 && t >= 30 && t < 41 || step == 1 && t >= 40 && t < 52;
        caption(g, step, step == 0 ? part : after, step == 0 ? LEFT : step == 1 ? RIGHT : null, click);
        pointer(g, cursor, lifted && !stored ? part : ItemStack.EMPTY, click);
        if (step == 2) tooltip(g, after);
    }

    private void removePart(GuiGraphics g, int step, float t) {
        boolean taken = step == 1 || t >= 44;
        boolean placed = step == 1 && t >= 53;
        item(g, CORE, taken ? before : after);
        if (placed) item(g, SOURCE, part);
        boolean click = step == 0 ? t >= 38 && t < 50 : t >= 47 && t < 59;
        caption(g, step, step == 0 ? after : part, step == 0 ? RIGHT : LEFT, click);
        pointer(g, step == 0 ? CORE : CORE.towards(SOURCE, ease(t, 3, 42)),
                taken && !placed ? part : ItemStack.EMPTY, click);
        if (step == 0 && !taken) tooltip(g, after);
    }

    private void fullTank(GuiGraphics g, float t) {
        item(g, CORE, after);
        if (t < 30 || t >= 108) item(g, SPARE, part);
        Point cursor = t < 30 ? CORE.towards(SPARE, ease(t, 0, 23)) : t < 76
                ? SPARE.towards(CORE, ease(t, 35, 60)) : CORE.towards(SPARE, ease(t, 82, 104));
        boolean refused = t >= 65 && t < 79;
        if (refused) g.renderOutline(CORE.x - 3, CORE.y - 3, 22, 22, 0xffff5353);
        caption(g, 3, part, t < 35 || t >= 82 ? LEFT : RIGHT, refused || Math.abs(t - 30) < 5 || Math.abs(t - 108) < 5);
        pointer(g, cursor, t >= 30 && t < 108 ? part : ItemStack.EMPTY, false);
    }

    private void moveCore(GuiGraphics g, int step, float t) {
        Point from = step == 3 ? CORE : OFFHAND, to = step == 3 ? OFFHAND : CORE;
        if (t < 18) item(g, from, after);
        if (t >= 56) item(g, to, after);
        boolean click = Math.abs(t - 18) < 6 || Math.abs(t - 56) < 6;
        caption(g, step, after, LEFT, click);
        pointer(g, from.towards(to, ease(t, 22, 50)), t >= 18 && t < 56 ? after : ItemStack.EMPTY, click);
    }

    private static void item(GuiGraphics g, Point p, ItemStack stack) {
        g.renderFakeItem(stack, p.x, p.y);
        g.renderItemDecorations(Minecraft.getInstance().font, stack, p.x, p.y);
    }

    private static void pointer(GuiGraphics g, Point p, ItemStack held, boolean pressed) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 220);
        if (!held.isEmpty()) item(g, new Point(p.x - 4, p.y - 5), held);
        if (pressed) g.renderOutline(p.x - 2, p.y - 2, 20, 20, 0xffffcf4a);
        PonderActions.drawPointer(g, p.x + 10, p.y + 10);
        g.pose().popPose();
    }

    private void tooltip(GuiGraphics g, ItemStack core) {
        // 只展开教学相关的几行，避免把真实玩家的负重、按键状态和其他模组的附加提示带入演示。
        var type = ((ShipCoreItem) core.getItem()).getShipType();
        var lines = new ArrayList<Component>();
        lines.add(core.getHoverName());
        lines.add(Component.translatable("tooltip.piranportr.core_armor_slots", type.effectiveBaseArmor(), type.enhancementSlots));
        for (var stored : TransformationManager.getCoreStoredContents(core)) {
            if (!stored.isEmpty()) lines.add(Component.literal("  • ").append(stored.getHoverName()).withStyle(ChatFormatting.YELLOW));
        }
        var fuel = core.get(ModDataComponents.SHIP_CORE_FUEL.get());
        lines.add(Component.translatable("tooltip.piranportr.fuel_tank", fuel.currentFuel(), fuel.maxFuel())
                .withStyle(lesson == Lesson.FUEL || lesson == Lesson.VOYAGE ? ChatFormatting.YELLOW : ChatFormatting.WHITE));
        g.renderTooltip(Minecraft.getInstance().font, lines.stream().map(Component::getVisualOrderText).toList(),
                (w, h, x, y, width, height) -> new Vector2i(164 - width, CORE.y - height - 8), CORE.x, CORE.y);
    }
}
