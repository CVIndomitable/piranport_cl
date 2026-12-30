package com.piranport.client;

import com.piranport.component.LoadedAmmo;
import com.piranport.menu.ReloadFacilityScreen;
import com.piranport.registry.ModDataComponents;
import net.createmod.ponder.api.element.PonderOverlayElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.foundation.PonderScene;
import net.createmod.ponder.foundation.element.PonderElementBase;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** 只绘制设备槽位，不创建菜单，也不访问玩家背包。 */
final class ReloadLayoutOverlay extends PonderElementBase implements PonderOverlayElement {
    enum Step { OVERVIEW, TOP, SIDES, BOTTOM }

    private static final int WIDTH = 144;
    private static final int HEIGHT = 62;
    private static final Component TITLE = Component.translatable("container.piranportr.reload_facility");
    private static final String MATERIAL_ID = "piranportr:torpedo_610mm";
    private final ItemStack input = PortScenes.item("piranportr:quad_torpedo_launcher");
    private final ItemStack material = PortScenes.item(MATERIAL_ID).copyWithCount(2);
    private final ItemStack output = input.copy();
    private Step step;
    private int startTick;

    ReloadLayoutOverlay() {
        output.set(ModDataComponents.LOADED_AMMO.get(), new LoadedAmmo(4, MATERIAL_ID));
    }

    void show(SceneBuilder builder, Step next) {
        // 在指令播放时切换，暂停、回放和拖动进度条均跟随场景时钟。
        builder.addInstruction(scene -> {
            step = next;
            startTick = scene.getCurrentTime();
            scene.addElement(this);
            setVisible(true);
        });
    }

    @Override
    public void render(PonderScene scene, PonderUI ui, GuiGraphics g, float partialTick) {
        // 木板和设备已经写入深度缓冲，面板背景与物品必须一起置于场景之前。
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        drawPanel(scene, ui, g);
        g.pose().popPose();
    }

    private void drawPanel(PonderScene scene, PonderUI ui, GuiGraphics g) {
        var font = Minecraft.getInstance().font;
        // 左侧避开场景中央和右侧说明，底部留给思索的播放控件。
        int left = Math.max(8, ui.width / 2 - WIDTH - 48);
        int top = Math.min(ui.height / 2 + 6, ui.height - HEIGHT - 58);
        g.fill(left, top, left + WIDTH, top + HEIGHT, 0xFF373737);
        g.fill(left + 1, top + 1, left + WIDTH - 1, top + HEIGHT - 1, 0xFFC6C6C6);
        g.drawString(font, TITLE, left + 8, top + 6, 0xFF404040, false);

        int x = left + 10;
        int y = top + 21;
        int spacing = ReloadFacilityScreen.SLOT_SPACING;
        for (int i = 0; i < 4; i++) {
            boolean active = switch (step) {
                case OVERVIEW -> true;
                case TOP -> i == 0;
                case SIDES -> i == 1 || i == 2;
                case BOTTOM -> i == 3;
            };
            if (active) {
                int slotX = x + i * spacing;
                g.fill(slotX - 3, y - 3, slotX + 19, y + 19, 0xFFFFD04A);
            }
        }
        int progress = switch (step) {
            case OVERVIEW, TOP -> 0;
            case SIDES -> Math.clamp(scene.getCurrentTime() - startTick, 0, 80);
            case BOTTOM -> 80;
        };
        ReloadFacilityScreen.drawSlotRow(g, font, x, y, progress, 80);
        if (step == Step.TOP || step == Step.SIDES) {
            g.renderItem(input, x, y);
        }
        if (step == Step.SIDES) {
            for (int i = 1; i <= 2; i++) {
                g.renderItem(material, x + i * spacing, y);
                g.renderItemDecorations(font, material, x + i * spacing, y);
            }
        } else if (step == Step.BOTTOM) {
            g.renderItem(output, x + 3 * spacing, y);
        }
    }
}
