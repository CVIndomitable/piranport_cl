package com.piranport.client;

import net.createmod.ponder.api.element.PonderOverlayElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.foundation.PonderScene;
import net.createmod.ponder.foundation.element.PonderElementBase;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

import java.util.Arrays;

/** 演示用物品和光标。仅按思索时钟绘制，拖回任意一帧都不需要还原背包或菜单。 */
final class PonderActions extends PonderElementBase implements PonderOverlayElement {
    private static final int GOLD = 0xffffce52;
    private static final int GREEN = 0xff79efb0;
    private final int duration;
    private final Animation animation;
    private int start;

    @FunctionalInterface
    interface Animation {
        void draw(GuiGraphics g, int tick);
    }

    private PonderActions(int duration, Animation animation) {
        this.duration = duration;
        this.animation = animation;
    }

    static void show(SceneBuilder scene, int duration, Animation animation) {
        var panel = new PonderActions(duration, animation);
        scene.addInstruction(s -> {
            panel.start = s.getCurrentTime();
            s.addElement(panel);
            panel.setVisible(true);
        });
    }

    @Override
    public void render(PonderScene scene, PonderUI ui, GuiGraphics g, float partialTick) {
        int tick = scene.getCurrentTime() - start;
        if (tick < 0 || tick >= duration) return;
        // 左侧保留原生章节图标列，右侧留给字幕，下方避开时间轴。
        float scale = Math.clamp(Math.min((ui.width / 2f - 70) / 132, (ui.height - 128) / 64f), .55f, 1.1f);
        g.pose().pushPose();
        g.pose().translate(Math.max(54, ui.width / 2f - 132 * scale - 42),
                Math.min(ui.height / 2f + 12, ui.height - 64 * scale - 58), 200);
        g.pose().scale(scale, scale, 1);
        g.fill(0, 0, 132, 64, 0xff252733);
        g.fill(1, 1, 131, 63, 0xffffffff);
        g.fill(2, 2, 131, 63, 0xff565762);
        g.fill(2, 2, 130, 62, 0xffc6c6c6);
        animation.draw(g, tick);
        g.pose().popPose();
    }

    static ItemStack stack(String id) {
        if (id.isEmpty()) return ItemStack.EMPTY;
        var stack = PortScenes.item(id.contains(":") ? id : "piranport:" + id);
        if (id.equals("minecraft:potion")) {
            stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.WATER));
        }
        return stack;
    }

    static void icon(GuiGraphics g, int x, int y, ItemStack stack) {
        if (stack.isEmpty()) return;
        g.renderFakeItem(stack, x, y);
        if (stack.getCount() > 1) g.renderItemDecorations(Minecraft.getInstance().font, stack, x, y);
    }

    static void slot(GuiGraphics g, int x, int y, ItemStack stack, int border) {
        if (border != 0) g.fill(x - 2, y - 2, x + 18, y + 18, border);
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xfffafafa);
        g.fill(x - 1, y - 1, x + 16, y + 16, 0xff414141);
        g.fill(x, y, x + 16, y + 16, 0xff888888);
        icon(g, x, y, stack);
    }

    static void drag(GuiGraphics g, ItemStack stack, int x, int y, int toX, int toY, float t) {
        float u = Math.clamp(t, 0, 1);
        u = u * u * (3 - 2 * u);
        x += Math.round((toX - x) * u);
        y += Math.round((toY - y) * u - 20 * u * (1 - u));
        g.pose().pushPose();
        g.pose().translate(0, 0, 180);
        icon(g, x, y, stack);
        g.pose().translate(0, 0, 180);
        for (int i = 0; i < 8; i++) {
            int width = Math.min(i, 5);
            g.fill(x + 12, y + 12 + i, x + 14 + width, y + 13 + i, 0xff222222);
            if (i > 0 && i < 7) g.fill(x + 13, y + 12 + i, x + 13 + width, y + 13 + i, 0xffffffff);
        }
        g.pose().popPose();
    }

    static void arrow(GuiGraphics g, int x, int y, int progress) {
        for (int i = 0; i < 20; i++) {
            int h = i < 13 ? 2 : 19 - i;
            g.fill(x + i, y - h, x + i + 1, y + h + 1, i < progress ? 0xff239065 : 0xff777777);
        }
    }

    enum Layout {
        MILL(2, 2), POT(3, 3), CRAFT(3, 3), SINGLE(1, 1), PAIR(1, 2);

        final int columns, rows;

        Layout(int columns, int rows) {
            this.columns = columns;
            this.rows = rows;
        }
    }

    static void recipe(SceneBuilder scene, Layout layout, String result, int count, String... ingredients) {
        recipe(scene, layout, stack(result).copyWithCount(count), ItemStack.EMPTY, ingredients);
    }

    static void recipe(SceneBuilder scene, Layout layout, ItemStack result, ItemStack returned, String... ingredients) {
        var inputs = Arrays.stream(ingredients).map(PonderActions::stack).toArray(ItemStack[]::new);
        int step = Math.min(16, 42 / inputs.length);
        int filled = step * inputs.length;
        show(scene, 90, (g, tick) -> {
            int left = 55 - layout.columns * 9;
            int top = 33 - layout.rows * 9;
            boolean done = tick >= filled + 21;
            boolean machine = layout == Layout.MILL || layout == Layout.POT || layout == Layout.SINGLE;
            for (int i = 0; i < layout.columns * layout.rows; i++) {
                int x = left + (i % layout.columns) * 18;
                int y = top + (i / layout.columns) * 18;
                boolean placed = i < inputs.length && tick >= (i + 1) * step;
                ItemStack value = placed && !(done && machine) ? inputs[i] : ItemStack.EMPTY;
                slot(g, x, y, value, tick / step == i && i < inputs.length ? GOLD : 0);
            }
            arrow(g, 83, 32, tick - filled);
            int outY = layout == Layout.MILL || !returned.isEmpty() ? 15 : 24;
            slot(g, 109, outY, done ? result : ItemStack.EMPTY, done ? GREEN : 0);
            if (outY == 15) slot(g, 109, 35, done ? returned : ItemStack.EMPTY, 0);
            if (tick < filled) {
                int i = tick / step;
                drag(g, inputs[i], 7, 24, left + i % layout.columns * 18, top + i / layout.columns * 18,
                        (float) (tick % step) / (step - 1));
            }
        });
    }

    static void core(SceneBuilder scene, String coreId, String partId, boolean remove, boolean full) {
        var core = stack(coreId);
        var part = stack(partId);
        boolean fuel = partId.equals("fuel");
        show(scene, 90, (g, tick) -> {
            boolean moved = tick >= 40;
            boolean returned = full && tick >= 65;
            slot(g, 11, 14, (!remove && tick < 10) || returned ? part : ItemStack.EMPTY, 0);
            slot(g, 58, 14, core, moved && full ? 0xffff6868 : GOLD);
            if (fuel) {
                int fill = full ? 100 : Math.clamp(15 + 3 * (tick - 40), 15, 100);
                g.fill(14, 43, 118, 52, 0xff484848);
                g.fill(16, 45, 16 + fill, 50, GREEN);
            } else {
                for (int i = 0; i < 3; i++) {
                    boolean installed = i == 0 && (remove ? tick < 10 : moved);
                    slot(g, 36 + i * 22, 40, installed ? part : ItemStack.EMPTY, installed ? GREEN : 0);
                }
            }
            if (remove && tick >= 40) slot(g, 11, 14, part, GREEN);
            if (tick >= 10 && !moved) drag(g, part, remove ? 58 : 11, 14, remove ? 11 : 58, 14, (tick - 10) / 29f);
            if (full && moved && !returned) drag(g, part, 58, 14, 11, 14, (tick - 40) / 24f);
        });
    }
}
