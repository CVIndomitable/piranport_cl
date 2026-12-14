package com.piranport.client;

import com.piranport.registry.ModItems;
import net.createmod.ponder.api.element.PonderOverlayElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.foundation.PonderScene;
import net.createmod.ponder.foundation.element.PonderElementBase;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** 思索中的轮盘只使用示例物品和场景时钟，拖动时间轴时不依赖上一帧。 */
final class AmmoWheelOverlay extends PonderElementBase implements PonderOverlayElement {
    enum Step { OPEN, BROWSE, CONFIRM }

    private final ItemStack[] entries = {
            new ItemStack(ModItems.SMALL_HE_SHELL.get(), 32),
            new ItemStack(ModItems.SMALL_AP_SHELL.get(), 24),
            new ItemStack(ModItems.SMALL_VT_SHELL.get(), 16),
            new ItemStack(ModItems.SMALL_TYPE3_SHELL.get(), 8)
    };
    private Step step;
    private int startTick;

    void show(SceneBuilder builder, Step next) {
        builder.addInstruction(scene -> {
            step = next;
            startTick = scene.getCurrentTime();
            scene.addElement(this);
            setVisible(true);
        });
    }

    @Override
    public void render(PonderScene scene, PonderUI ui, GuiGraphics g, float partialTick) {
        float t = scene.getCurrentTime() - startTick + partialTick;
        boolean released = step == Step.CONFIRM && t >= 44;
        float open = switch (step) {
            case OPEN -> ease(t, 5, 18);
            case BROWSE -> 1;
            case CONFIRM -> 1 - ease(t, 58, 72);
        };
        // 以正上方为第 0 格，光标和高亮始终从同一个角度计算。
        float position = switch (step) {
            case OPEN -> 0;
            case BROWSE -> ease(t, 6, 26) + ease(t, 38, 58) + ease(t, 70, 90);
            case CONFIRM -> 3 - 2 * ease(t, 2, 32);
        };
        float reach = step == Step.OPEN ? ease(t, 25, 46) : 1;
        int active = Math.round(position);
        // 左侧留出章节按钮，右侧留给思索引线，底部避开进度条。
        float scale = Math.min(1.3f, Math.min((ui.width / 2f - 62) / 120, (ui.height - 116) / 136f));
        g.pose().pushPose();
        g.pose().translate(ui.width / 2f - 61 * scale, ui.height / 2f - 8, 200);
        g.pose().scale(scale, scale, 1);
        if (open > 0) {
            g.pose().pushPose();
            g.pose().scale(open, open, 1);
            drawWheel(g, released, reach > 0.25f ? active : -1, open);
            g.pose().popPose();
        }
        if (released && open < 1) {
            // 收拢时选中格保持原尺寸，从右侧滑到中央。
            drawSlot(g, active, (int) Math.round(AmmoSelectOverlay.WHEEL_RADIUS * open), 0, false, true);
        } else {
            drawKey(g, !released && (step != Step.OPEN || t >= 5));
        }
        if (reach > 0.25f) {
            int y = Math.round(17 + 44 * open);
            var font = Minecraft.getInstance().font;
            var name = entries[active].getHoverName();
            int half = font.width(name) / 2 + 5;
            g.fill(-half, y - 3, half, y + 11, 0xDD101015);
            g.drawCenteredString(font, name, 0, y, released ? 0xFFFFFF : 0xFFFF76);
        }
        if (!released && reach > 0) {
            double angle = position * Math.PI / 2;
            // 光标沿格子内侧移动，避开右下角的数量。
            double distance = reach * (AmmoSelectOverlay.WHEEL_RADIUS - 16);
            drawPointer(g, (int) Math.round(Math.sin(angle) * distance) - 4,
                    (int) Math.round(-Math.cos(angle) * distance) - 5);
        }
        g.pose().popPose();
    }

    private void drawWheel(GuiGraphics g, boolean released, int hovered, float open) {
        // 将实战的全屏遮罩限制在圆盘内，不压暗旁边的讲解文字。
        for (int y = -56; y < 56; y += 2) {
            int x = (int) Math.sqrt(56 * 56 - (y + 1) * (y + 1));
            g.fill(-x, y, x, y + 2, 0xD0151820);
        }
        for (int i = 0; i < entries.length; i++) {
            if (released && open < 1 && i == hovered) continue;
            double angle = i * Math.PI / 2;
            int x = (int) Math.round(AmmoSelectOverlay.WHEEL_RADIUS * Math.sin(angle));
            int y = (int) Math.round(-AmmoSelectOverlay.WHEEL_RADIUS * Math.cos(angle));
            drawSlot(g, i, x, y, !released && hovered == i, i == (released ? hovered : 0));
        }
    }

    private void drawSlot(GuiGraphics g, int index, int x, int y, boolean hovered, boolean selected) {
        int half = AmmoSelectOverlay.SLOT_SIZE / 2;
        var stack = entries[index];
        AmmoSelectOverlay.drawSlot(g, x - half, y - half, stack, Integer.toString(stack.getCount()), hovered, selected);
    }

    private static void drawKey(GuiGraphics g, boolean pressed) {
        int y = pressed ? -7 : -9;
        g.fill(-14, y - 1, 14, 10, 0xFF101015);
        g.fill(-13, y, 13, 9, 0xFF626268);
        g.fill(-13, y, 13, y + 15, pressed ? 0xFFFFD04A : 0xFFE8E8E8);
        g.drawString(Minecraft.getInstance().font, "Tab", -9, y + 4, 0xFF202028, false);
    }

    private static void drawPointer(GuiGraphics g, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(x, y, 220);
        // 像素箭头：先画一圈深色描边，再填白色箭头和柄。
        for (int border = 1; border >= 0; border--) {
            int color = border == 1 ? 0xFF101015 : 0xFFFFFFFF;
            for (int row = 0; row < 8; row++) {
                g.fill(-border, row - border, row + 1 + border, row + 1 + border, color);
            }
            g.fill(-border, 7 - border, 2 + border, 9 + border, color);
            g.fill(3 - border, 7 - border, 5 + border, 9 + border, color);
            g.fill(4 - border, 9 - border, 6 + border, 11 + border, color);
        }
        g.pose().popPose();
    }

    private static float ease(float t, float start, float end) {
        float p = Mth.clamp((t - start) / (end - start), 0, 1);
        return p * p * (3 - 2 * p);
    }
}
