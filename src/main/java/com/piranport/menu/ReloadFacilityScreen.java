package com.piranport.menu;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public class ReloadFacilityScreen extends AbstractContainerScreen<ReloadFacilityMenu> {
    public static final int SLOT_SPACING = 36;
    private static final ResourceLocation LAUNCHER_HINT = ResourceLocation.fromNamespaceAndPath("piranportr", "textures/gui/launcher_hint.png");
    private static final ResourceLocation TORPEDO_HINT = ResourceLocation.fromNamespaceAndPath("piranportr", "textures/gui/torpedo_hint.png");

    public ReloadFacilityScreen(ReloadFacilityMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = 74;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        // Background
        g.fill(x, y, x + imageWidth, y + imageHeight, 0xFF8B8B8B);
        g.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, 0xFFC6C6C6);

        drawSlotRow(g, font, x + 35, y + 35, menu.getProgress(), menu.getTotalTime());

        // Player inventory (3 rows)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlotBg(g, x + 8 + col * 18, y + 84 + row * 18);
            }
        }
        // Player hotbar
        for (int col = 0; col < 9; col++) {
            drawSlotBg(g, x + 8 + col * 18, y + 142);
        }
    }

    // 容器与思索共用同一行。原点是首格物品左上角，外框由 drawSlotBg 向外扩一像素。
    public static void drawSlotRow(GuiGraphics g, Font font, int x, int y, int progress, int total) {
        for (int i = 0; i < 4; i++) {
            int slotX = x + i * SLOT_SPACING;
            drawSlotBg(g, slotX, y);
            if (i < 3) {
                g.blit(i == 0 ? LAUNCHER_HINT : TORPEDO_HINT, slotX, y + 20, 0, 0, 16, 16, 16, 16);
            }
        }
        g.drawString(font, "+", x + 21, y + 3, 0xFF404040, false);
        int barX = x + 2 * SLOT_SPACING + 18;
        g.fill(barX, y, barX + 16, y + 9, 0xFF4A4A4A);
        int width = total > 0 ? (int) (16.0 * progress / total) : 0;
        if (width > 0) {
            g.fill(barX, y, barX + width, y + 9, 0xFF55AA55);
        }
    }

    private static void drawSlotBg(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF373737);
        g.fill(x, y, x + 16, y + 16, 0xFF8B8B8B);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
