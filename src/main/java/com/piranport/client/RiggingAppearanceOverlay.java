package com.piranport.client;

import com.piranport.rigging.RiggingLoadoutResolver;
import net.createmod.ponder.api.element.PonderOverlayElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.foundation.PonderScene;
import net.createmod.ponder.foundation.element.PonderElementBase;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;

/** 用同一视角对照核心与快捷栏；每个关键帧完整描述一套搭配，支持拖回重看。 */
final class RiggingAppearanceOverlay extends PonderElementBase implements PonderOverlayElement {
    private static final String PREFIX = "piranportr.ponder.rigging_appearance.";
    private static final int DURATION = 104;
    private static final String SMALL = "small_ship_core", LARGE = "large_ship_core";
    private static final String LIGHT = "single_small_gun", HEAVY = "british_triple_16inch_gun";
    private static final String PLANE = "f4f_wildcat";

    private record Look(String key, ItemStack core, ItemStack... items) {
        Look(String key, String core, String... ids) {
            this(key, PortScenes.item("piranportr:" + core), Arrays.stream(ids)
                    .map(id -> PortScenes.item("piranportr:" + id)).toArray(ItemStack[]::new));
        }

        ItemStack slot(int i) {
            return i < items.length ? items[i] : ItemStack.EMPTY;
        }
    }

    private final Look[] looks = {
            new Look("standard", SMALL, LIGHT),
            new Look("fubuki", SMALL, LIGHT, "quad_torpedo_launcher"),
            new Look("back", SMALL, HEAVY),
            new Look("hood", LARGE, HEAVY),
            new Look("mixed", LARGE, HEAVY, PLANE),
            new Look("carrier", LARGE, PLANE),
            new Look("medium", "medium_ship_core", LIGHT, HEAVY, LIGHT)
    };
    private RiggingPreviewPlayer preview;
    private int step, start;

    static void story(SceneBuilder builder, SceneBuildingUtil util) {
        builder.title("rigging_appearance", "Rigging by Loadout");
        builder.configureBasePlate(0, 0, 5);
        var overlay = new RiggingAppearanceOverlay();
        for (int i = 0; i < overlay.looks.length; i++) {
            int index = i;
            builder.addKeyframe();
            builder.addInstruction(scene -> {
                overlay.step = index;
                overlay.start = scene.getCurrentTime();
                overlay.preview = null;
                scene.addElement(overlay);
                overlay.setVisible(true);
            });
            builder.idle(DURATION);
        }
        builder.markAsFinished();
    }

    @Override
    public void render(PonderScene scene, PonderUI ui, GuiGraphics g, float partialTick) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Look look = looks[step];
        Look previous = looks[Math.max(0, step - 1)];
        if (preview == null || preview.level() != mc.level) {
            preview = new RiggingPreviewPlayer(mc.level);
            preview.dress(look.core, look.items);
        }
        float t = Mth.clamp((scene.getCurrentTime() - start + partialTick) / DURATION, 0, 1);
        float scale = Math.min(1.6f, Math.min((ui.width - 92) / 284f, (ui.height - 110) / 142f));
        g.pose().pushPose();
        g.pose().translate(ui.width / 2f, ui.height / 2f, 180);
        g.pose().scale(scale, scale, scale);
        g.fill(-142, -71, 142, 71, 0xFF0E151C);
        g.fillGradient(-141, -70, 1, 40, 0xFF364A5D, 0xFF809396);
        g.fill(1, -70, 141, 40, 0xFF1D2831);
        g.fill(-141, 40, 141, 41, 0xFF627581);
        String key = PREFIX + look.key;
        g.drawString(mc.font, Component.translatable(key), 10, -60, 0xFFFFD588);
        g.drawWordWrap(mc.font, Component.translatable(key + ".text"), 10, -43, 124, 0xFFE9F1F5);
        int pulse = Mth.lerpInt(Math.min(1, t * 3), 255, 175);
        int accent = 0xFFFF0038 | (pulse << 8);
        slot(g, -135, look.core, !ItemStack.isSameItem(look.core, previous.core), accent);
        var coreName = mc.font.split(look.core.getHoverName(), 74);
        int top = 56 - coreName.size() * mc.font.lineHeight / 2;
        for (int i = 0; i < coreName.size(); i++) {
            g.drawString(mc.font, coreName.get(i), -113, top + i * mc.font.lineHeight, 0xFFE9F1F5);
        }
        for (int i = 0; i < RiggingLoadoutResolver.HOTBAR_SIZE; i++) {
            slot(g, -34 + 19 * i, look.slot(i), !ItemStack.isSameItem(look.slot(i), previous.slot(i)), accent);
        }
        // 以场景时间转身，暂停、跳转均不读取客户端墙钟。
        float yaw = 38 * Mth.sin(t * 2 * Mth.PI);
        preview.yBodyRot = preview.yBodyRotO = preview.yHeadRot = preview.yHeadRotO = yaw;
        preview.setYRot(yaw);
        preview.yRotO = yaw;
        preview.tickCount = scene.getCurrentTime();
        g.flush();
        InventoryScreen.renderEntityInInventory(g, -70, -10, 35, new Vector3f(0, .94f, 0),
                new Quaternionf().rotationZ(Mth.PI).rotateX(.22f), null, preview);
        g.pose().popPose();
    }

    private static void slot(GuiGraphics g, int x, ItemStack stack, boolean changed, int accent) {
        g.fill(x - 1, 47, x + 17, 65, changed ? accent : 0xFF657580);
        g.fill(x, 48, x + 16, 64, changed ? 0xFF624625 : 0xFF293640);
        if (!stack.isEmpty()) g.renderFakeItem(stack, x, 48);
    }
}
