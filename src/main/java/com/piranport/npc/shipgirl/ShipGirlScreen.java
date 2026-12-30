package com.piranport.npc.shipgirl;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class ShipGirlScreen extends AbstractContainerScreen<ShipGirlMenu> {
    private static final String KEY = "menu.piranportr.shipgirl.";
    private final Button[] tabs = new Button[4];
    private Button change;

    public ShipGirlScreen(ShipGirlMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 178;
        imageHeight = 215;
        inventoryLabelY = 129;
    }

    @Override
    protected void init() {
        super.init();
        String[] names = {"attributes", "equipment", "affection", "appearance"};
        for (int i = 0; i < tabs.length; i++) {
            int page = i;
            tabs[i] = addRenderableWidget(Button.builder(Component.translatable(KEY + names[i]), button -> {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, page);
                menu.selectPage(page);
            }).bounds(leftPos + 8 + i * 41, topPos + 45, 40, 18).build());
        }
        change = addRenderableWidget(Button.builder(Component.translatable(KEY + "change"), button ->
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, ShipGirlMenu.SWITCH))
                .bounds(leftPos + 14, topPos + 95, 150, 18).build());
        addRenderableWidget(Button.builder(Component.translatable(KEY + "recall"), button ->
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, ShipGirlMenu.RECALL))
                .bounds(leftPos + 8, topPos + 22, 74, 18).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float tick) {
        for (int i = 0; i < tabs.length; i++) tabs[i].active = i != menu.page();
        change.visible = menu.page() == ShipGirlMenu.APPEARANCE;
        change.active = menu.stat(14) != 0;
        super.render(graphics, mouseX, mouseY, tick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float tick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF25353C);
        graphics.fill(leftPos + 5, topPos + 67, leftPos + 173, topPos + 123, 0xFF19272E);
        for (var slot : menu.slots) {
            if (slot.isActive()) {
                graphics.fill(leftPos + slot.x - 1, topPos + slot.y - 1,
                        leftPos + slot.x + 17, topPos + slot.y + 17, 0xFF19272E);
                graphics.fill(leftPos + slot.x, topPos + slot.y,
                        leftPos + slot.x + 16, topPos + slot.y + 16, 0xFF41535B);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 8, 7, 0xFFF2F5F6, false);
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, 0xFFCFDDE0, false);
        switch (menu.page()) {
            case ShipGirlMenu.ATTRIBUTES -> {
                line(g, 71, "level", menu.stat(0), menu.stat(8));
                line(g, 83, "health", menu.stat(2), menu.stat(3), menu.stat(10));
                line(g, 95, "fuel", menu.stat(4), menu.stat(5));
                line(g, 107, "load", menu.stat(6), menu.stat(9));
            }
            case ShipGirlMenu.APPEARANCE -> g.drawString(font,
                    Component.translatable("item.piranportr.skin_core_" + menu.stat(13)), 11, 75, 0xFFF2F5F6, false);
            case ShipGirlMenu.AFFECTION -> {
                line(g, 76, "rapport", menu.stat(1), menu.stat(7) == 0 ? 100 : 200);
                line(g, 91, menu.stat(7) == 0 ? "unmarried" : "sworn");
            }
            default -> { }
        }
    }

    private void line(GuiGraphics g, int y, String key, Object... values) {
        g.drawString(font, Component.translatable(KEY + key, values), 9, y, 0xFFE7F0F2, false);
    }
}
