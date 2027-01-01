package com.piranport.menu;

import com.piranport.ammo.AmmoCategory;
import com.piranport.ammo.AmmoRecipe;
import com.piranport.ammo.AmmoRecipeRegistry;
import com.piranport.compat.MaterialCompat;
import com.piranport.network.AmmoWorkbenchCancelPayload;
import com.piranport.network.AmmoWorkbenchCraftPayload;
import com.piranport.registry.ModItems;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public class AmmoWorkbenchScreen extends AbstractContainerScreen<AmmoWorkbenchMenu> {

    private static final int TAB_W = 26, TAB_H = 24;
    private static final int INV_X = 34;
    private static final int DROPDOWN_VISIBLE = 8;
    private static final String ARROW_UP = "\u25B2";
    private static final String ARROW_DOWN = "\u25BC";

    private static final List<Supplier<Item>> TAB_ICONS = List.of(
            () -> ModItems.SMALL_HE_SHELL.get(),
            () -> ModItems.TORPEDO_533MM.get(),
            () -> ModItems.AERIAL_BOMB.get(),
            () -> ModItems.DEPTH_CHARGE.get(),
            () -> ModItems.SY1_MISSILE.get()
    );

    private AmmoCategory selectedCategory = AmmoCategory.SHELL;
    private int selectedTypeIndex = 0;
    private int selectedCaliberIndex = 0;
    private EditBox quantityField;

    private boolean typeDropdownOpen = false;
    private boolean caliberDropdownOpen = false;
    private int typeScrollOffset = 0;
    private int caliberScrollOffset = 0;

    private List<String> currentTypes = List.of();
    private List<String> currentCalibers = List.of();
    private AmmoRecipe currentRecipe;

    private final Map<Item, Integer> cachedInventory = new HashMap<>();

    public AmmoWorkbenchScreen(AmmoWorkbenchMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 230;
        this.imageHeight = 236;
        this.inventoryLabelX = INV_X;
        this.inventoryLabelY = 146;
    }

    @Override
    protected void init() {
        super.init();
        quantityField = new EditBox(font, leftPos + 38, topPos + 30, 36, 14,
                Component.literal(""));
        quantityField.setValue("1");
        quantityField.setMaxLength(2);
        quantityField.setFilter(s -> s.isEmpty() || s.matches("\\d+"));
        quantityField.setResponder(s -> updateRecipe());
        addRenderableWidget(quantityField);

        refreshDropdowns();
    }

    /** 后来打开菜单或另一位玩家开工时，都显示台上实际在做的弹种和批数。 */
    private void syncCraftingSelection() {
        boolean crafting = menu.isCrafting();
        quantityField.setEditable(!crafting);
        quantityField.active = !crafting;
        if (!crafting) return;
        quantityField.setFocused(false);
        typeDropdownOpen = false;
        caliberDropdownOpen = false;
        AmmoRecipe recipe = menu.getCraftingRecipe();
        if (recipe == null || menu.getCraftingQuantity() <= 0) return;
        if (currentRecipe != recipe) {
            selectedCategory = recipe.category();
            currentTypes = AmmoRecipeRegistry.getTypesForCategory(selectedCategory);
            selectedTypeIndex = currentTypes.indexOf(recipe.typeName());
            currentCalibers = AmmoRecipeRegistry.getCalibersForType(selectedCategory, recipe.typeName());
            selectedCaliberIndex = currentCalibers.indexOf(recipe.caliberName());
            typeScrollOffset = Math.max(0, selectedTypeIndex - DROPDOWN_VISIBLE + 1);
            caliberScrollOffset = Math.max(0, selectedCaliberIndex - DROPDOWN_VISIBLE + 1);
            currentRecipe = recipe;
        }
        if (getQuantity() != menu.getCraftingQuantity()) {
            quantityField.setValue(Integer.toString(menu.getCraftingQuantity()));
        }
    }

    private void refreshDropdowns() {
        currentTypes = AmmoRecipeRegistry.getTypesForCategory(selectedCategory);
        selectedTypeIndex = 0;
        typeScrollOffset = 0;
        caliberScrollOffset = 0;
        refreshCalibers();
    }

    private void refreshCalibers() {
        if (currentTypes.isEmpty()) {
            currentCalibers = List.of();
        } else {
            String type = currentTypes.get(selectedTypeIndex);
            currentCalibers = AmmoRecipeRegistry.getCalibersForType(selectedCategory, type);
        }
        selectedCaliberIndex = 0;
        updateRecipe();
    }

    private void updateRecipe() {
        if (currentTypes.isEmpty() || currentCalibers.isEmpty()) {
            currentRecipe = null;
            return;
        }
        currentRecipe = AmmoRecipeRegistry.findRecipe(
                selectedCategory,
                currentTypes.get(selectedTypeIndex),
                currentCalibers.get(selectedCaliberIndex));
    }

    private int getQuantity() {
        try {
            return Integer.parseInt(quantityField.getValue());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private Map<Item, Integer> scanMaterialSlots() {
        cachedInventory.clear();
        for (int i = 0; i < com.piranport.block.entity.AmmoWorkbenchBlockEntity.MATERIAL_COUNT; i++) {
            ItemStack stack = menu.getSlot(com.piranport.block.entity.AmmoWorkbenchBlockEntity.MATERIAL_START + i).getItem();
            if (!stack.isEmpty()) cachedInventory.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
        return cachedInventory;
    }

    private boolean allMaterialsSufficient(Map<Item, Integer> available, int quantity) {
        if (currentRecipe == null || quantity <= 0) return false;
        for (AmmoRecipe.MaterialRequirement mat : currentRecipe.materials()) {
            int required = mat.getRequired(quantity);
            int has = MaterialCompat.count(available, mat.item().get());
            if (has < required) return false;
        }
        return menu.hasBlueprint(currentRecipe);
    }

    private int outputLimit() {
        return currentRecipe == null ? 0 : currentRecipe.maxBatchesForOutput(menu.getSlot(0).getItem());
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;

        g.fill(x, y, x + imageWidth, y + imageHeight, 0xFF8B8B8B);
        g.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, 0xFFC6C6C6);

        renderTabs(g, x, y, mouseX, mouseY);

        renderDropdownButton(g, x + 6, y + 13, 96, 14,
                currentTypes.isEmpty() ? "---" : currentTypes.get(selectedTypeIndex));
        renderDropdownButton(g, x + 106, y + 13, 96, 14,
                currentCalibers.isEmpty() ? "---" : currentCalibers.get(selectedCaliberIndex));

        g.drawString(font, Component.translatable("gui.piranportr.ammo_workbench.quantity"),
                x + 6, y + 33, 0xFF404040, false);

        if (currentRecipe != null && getQuantity() == 0) {
            Component hint = Component.translatable("gui.piranportr.ammo_workbench.invalid_quantity");
            g.drawString(font, hint, x + (imageWidth - font.width(hint)) / 2, y + 48, 0xFFAA0000, false);
        } else if (currentRecipe != null) {
            int qty = getQuantity();
            int limit = outputLimit();
            boolean overLimit = qty > limit && !menu.isCrafting();
            ItemStack preview = currentRecipe.getResultStack(overLimit ? 1 : qty);
            g.renderItem(preview, x + 110, y + 29);
            if (!overLimit) g.renderItemDecorations(font, preview, x + 110, y + 29);
            Component label = overLimit ? AmmoRecipe.outputLimitMessage(limit) : currentRecipe.getResultName();
            g.drawString(font, label, x + (imageWidth - font.width(label)) / 2, y + 48,
                    overLimit ? 0xFFAA0000 : 0xFF404040, false);
            String countText = "×" + (currentRecipe.outputCount() * qty);
            g.drawString(font, countText, x + 128, y + 33, 0xFF606060, false);
        }

        g.fill(x + 4, y + 58, x + imageWidth - 4, y + 59, 0xFF8B8B8B);

        renderMaterialBars(g, x, y);
        renderCraftButton(g, x, y, mouseX, mouseY);
        renderCancelButton(g, x, y, mouseX, mouseY);
        renderProgressBar(g, x, y);

        drawSlotBg(g, x + 206, y + 103);
        for (int i = 0; i < com.piranport.block.entity.AmmoWorkbenchBlockEntity.MATERIAL_COUNT; i++) {
            drawSlotBg(g, x + AmmoWorkbenchMenu.INPUT_X - 1 + i * 18, y + AmmoWorkbenchMenu.INPUT_Y - 1);
        }
        drawSlotBg(g, x + AmmoWorkbenchMenu.BLUEPRINT_X - 1, y + AmmoWorkbenchMenu.INPUT_Y - 1);
        if (currentRecipe != null && currentRecipe.requiredBlueprint() != null
                && menu.getSlot(com.piranport.block.entity.AmmoWorkbenchBlockEntity.BLUEPRINT_SLOT).getItem().isEmpty()) {
            g.renderItem(new ItemStack(currentRecipe.requiredBlueprint().get()),
                    x + AmmoWorkbenchMenu.BLUEPRINT_X, y + AmmoWorkbenchMenu.INPUT_Y);
        }

        g.fill(x + 4, y + 155, x + imageWidth - 4, y + 156, 0xFF8B8B8B);

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlotBg(g, x + INV_X - 1 + col * 18, y + 157 + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlotBg(g, x + INV_X - 1 + col * 18, y + 215);
        }
    }

    private void renderTabs(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        AmmoCategory[] cats = AmmoCategory.values();
        for (int i = 0; i < cats.length; i++) {
            int tx = x - TAB_W;
            int ty = y + 4 + i * (TAB_H + 2);
            boolean selected = cats[i] == selectedCategory;

            if (selected) {
                g.fill(tx, ty, tx + TAB_W + 1, ty + TAB_H, 0xFFC6C6C6);
                g.fill(tx - 1, ty - 1, tx + TAB_W + 1, ty, 0xFF8B8B8B);
                g.fill(tx - 1, ty + TAB_H, tx + TAB_W + 1, ty + TAB_H + 1, 0xFF8B8B8B);
                g.fill(tx - 1, ty - 1, tx, ty + TAB_H + 1, 0xFF8B8B8B);
            } else {
                g.fill(tx + 2, ty, tx + TAB_W, ty + TAB_H, 0xFFA0A0A0);
                g.fill(tx + 1, ty - 1, tx + TAB_W, ty, 0xFF8B8B8B);
                g.fill(tx + 1, ty + TAB_H, tx + TAB_W, ty + TAB_H + 1, 0xFF8B8B8B);
                g.fill(tx + 1, ty - 1, tx + 2, ty + TAB_H + 1, 0xFF8B8B8B);
            }

            if (i < TAB_ICONS.size()) {
                ItemStack icon = new ItemStack(TAB_ICONS.get(i).get());
                g.renderItem(icon, tx + 5, ty + 4);
            }
        }
    }

    // Recipe lookup uses the original identifiers even when the UI language changes.
    private static String localizedOption(String value) {
        String key = switch (value) {
            case "炮弹" -> "shells";
            case "鱼雷" -> "torpedoes";
            case "航弹" -> "bombs";
            case "深弹" -> "depth_charges";
            case "导弹" -> "missiles";
            case "HE弹" -> "he";
            case "AP弹" -> "ap";
            case "VT弹" -> "vt";
            case "三式弹" -> "type_3";
            case "核炮弹" -> "nuclear_shell";
            case "小口径" -> "small";
            case "中口径" -> "medium";
            case "大口径" -> "large";
            case "一式" -> "type_1";
            case "九一式" -> "type_91";
            case "超重弹" -> "super_heavy";
            case "反舰导弹" -> "anti_ship";
            case "鱼叉" -> "harpoon";
            case "声导" -> "acoustic";
            case "标准" -> "standard";
            case "530mm 九五式" -> "530mm_type_95";
            case "610mm 九一式" -> "610mm_type_91";
            case "610mm 九三式一型" -> "610mm_t93_mod_1";
            case "610mm 九三式三型" -> "610mm_t93_mod_3";
            case "610mm 九五式二型" -> "610mm_t95_mod_2";
            case "720mm 零式" -> "720mm_type_0";
            case "核航弹" -> "nuclear_bomb";
            case "氧气" -> "oxygen";
            case "610mm 九二式" -> "610mm_type_92";
            case "深水炸弹" -> "depth_charge";
            case "火箭弹" -> "rocket";
            case "磁性" -> "magnetic";
            case "线导" -> "wire_guided";
            case "航空" -> "airborne";
            case "航空鱼雷" -> "air_torpedo";
            case "防空导弹" -> "anti_air";
            case "小猎犬" -> "terrier";
            case "海猫" -> "sea_cat";
            case "箭型" -> "sea_dart";
            default -> null;
        };
        return key == null ? value : Component.translatable("gui.piranportr.ammo_workbench.option." + key).getString();
    }

    private void renderDropdownButton(GuiGraphics g, int x, int y, int w, int h, String text) {
        g.fill(x, y, x + w, y + h, 0xFF373737);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFFFFFFF);
        text = localizedOption(text);
        String display = font.width(text) > w - 14 ? font.plainSubstrByWidth(text, w - 14) + ".." : text;
        g.drawString(font, display, x + 3, y + 3, 0xFF000000, false);
        g.drawString(font, ARROW_DOWN, x + w - 10, y + 3, 0xFF606060, false);
    }

    private void renderMaterialBars(GuiGraphics g, int x, int y) {
        boolean crafting = menu.isCrafting();
        g.drawString(font, Component.translatable(crafting
                        ? "gui.piranportr.ammo_workbench.committed" : "gui.piranportr.ammo_workbench.materials"),
                x + 6, y + 62, 0xFF404040, false);

        if (currentRecipe == null) {
            g.drawString(font, Component.translatable("gui.piranportr.ammo_workbench.select_type"),
                    x + 60, y + 62, 0xFF808080, false);
            return;
        }

        int qty = getQuantity();
        if (qty == 0) return;
        Map<Item, Integer> available = scanMaterialSlots();
        List<AmmoRecipe.MaterialRequirement> mats = currentRecipe.materials();

        for (int i = 0; i < mats.size(); i++) {
            int barY = y + 62 + i * 8;
            AmmoRecipe.MaterialRequirement mat = mats.get(i);
            int required = mat.getRequired(qty);
            int has = crafting ? required : MaterialCompat.count(available, mat.item().get());
            boolean sufficient = has >= required;

            ItemStack icon = new ItemStack(mat.item().get());
            g.pose().pushPose();
            g.pose().translate(x + 50, barY - 1, 0);
            g.pose().scale(0.5f, 0.5f, 1.0f);
            g.renderItem(icon, 0, 0);
            g.pose().popPose();

            int barX = x + 60;
            int barW = 100;
            int barH = 7;
            g.fill(barX, barY, barX + barW, barY + barH, 0xFF373737);
            g.fill(barX + 1, barY + 1, barX + barW - 1, barY + barH - 1, 0xFF555555);

            float ratio = required > 0 ? Math.min((float) has / required, 1.0f) : 0;
            int fillW = (int) ((barW - 2) * ratio);
            int fillColor = sufficient ? 0xFF44CC44 : 0xFFCC4444;
            if (fillW > 0) {
                g.fill(barX + 1, barY + 1, barX + 1 + fillW, barY + barH - 1, fillColor);
            }

            String countText = has + "/" + required;
            int textColor = sufficient ? 0xFF208020 : 0xFFCC2020;
            g.drawString(font, countText, barX + barW + 4, barY, textColor, false);
        }
    }

    private void renderCraftButton(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        int bx = x + 6, by = y + 104, bw = 56, bh = 14;
        boolean crafting = menu.isCrafting();
        Map<Item, Integer> available = scanMaterialSlots();
        int qty = getQuantity();
        boolean canCraft = !crafting && currentRecipe != null
                && qty <= outputLimit() && allMaterialsSufficient(available, qty);

        boolean hovered = mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + bh;

        int bgColor = canCraft ? (hovered ? 0xFF5588CC : 0xFF4477BB) : 0xFF888888;
        g.fill(bx, by, bx + bw, by + bh, 0xFF373737);
        g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, bgColor);

        Component label = crafting
                ? Component.translatable("gui.piranportr.ammo_workbench.crafting")
                : Component.translatable("gui.piranportr.ammo_workbench.craft");
        int textColor = canCraft ? 0xFFFFFFFF : 0xFFCCCCCC;
        int labelW = font.width(label);
        g.drawString(font, label, bx + (bw - labelW) / 2, by + 3, textColor, false);
    }

    private void renderCancelButton(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        boolean crafting = menu.isCrafting();
        if (!crafting) return;

        int bx = x + 66, by = y + 104, bw = 56, bh = 14;
        boolean hovered = mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + bh;

        int bgColor = hovered ? 0xFFCC5555 : 0xFFBB4444;
        g.fill(bx, by, bx + bw, by + bh, 0xFF373737);
        g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, bgColor);

        Component label = Component.translatable("gui.piranportr.ammo_workbench.cancel");
        int labelW = font.width(label);
        g.drawString(font, label, bx + (bw - labelW) / 2, by + 3, 0xFFFFFFFF, false);
    }

    private void renderProgressBar(GuiGraphics g, int x, int y) {
        int progress = menu.getProgress();
        int total = menu.getTotalTime();
        if (total <= 0) return;

        int barX = x + 126, barY = y + 107, barW = 50, barH = 8;
        g.fill(barX, barY, barX + barW, barY + barH, 0xFF373737);
        g.fill(barX + 1, barY + 1, barX + barW - 1, barY + barH - 1, 0xFF555555);

        int fillW = (int) ((barW - 2f) * progress / total);
        g.fill(barX + 1, barY + 1, barX + 1 + fillW, barY + barH - 1, 0xFF44AAFF);

        int pct = (int) (100f * progress / total);
        String pctText = pct + "%";
        g.drawString(font, pctText, barX + barW + 4, barY, 0xFF404040, false);
    }

    private void drawSlotBg(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFF373737);
        g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        syncCraftingSelection();
        super.render(g, mouseX, mouseY, partialTick);

        if (typeDropdownOpen) {
            renderDropdownList(g, leftPos + 6, topPos + 27, 96, currentTypes, selectedTypeIndex,
                    typeScrollOffset, mouseX, mouseY);
        }
        if (caliberDropdownOpen) {
            renderDropdownList(g, leftPos + 106, topPos + 27, 96, currentCalibers,
                    selectedCaliberIndex, caliberScrollOffset, mouseX, mouseY);
        }

        AmmoCategory[] cats = AmmoCategory.values();
        for (int i = 0; i < cats.length; i++) {
            int tx = leftPos - TAB_W;
            int ty = topPos + 4 + i * (TAB_H + 2);
            if (mouseX >= tx && mouseX < tx + TAB_W && mouseY >= ty && mouseY < ty + TAB_H) {
                g.renderTooltip(font, Component.literal(localizedOption(cats[i].getDisplayName())), mouseX, mouseY);
            }
        }

        renderTooltip(g, mouseX, mouseY);
    }

    private void renderDropdownList(GuiGraphics g, int x, int y, int w, List<String> items,
                                     int selectedIndex, int scrollOffset, int mouseX, int mouseY) {
        int visible = Math.min(items.size() - scrollOffset, DROPDOWN_VISIBLE);
        if (visible <= 0) return;

        int listH = visible * 12 + 2;

        g.fill(x - 1, y - 1, x + w + 1, y + listH + 1, 0xFF373737);
        g.fill(x, y, x + w, y + listH, 0xFFFFFFFF);

        for (int i = 0; i < visible; i++) {
            int idx = i + scrollOffset;
            int iy = y + 1 + i * 12;
            boolean hovered = mouseX >= x && mouseX < x + w && mouseY >= iy && mouseY < iy + 12;
            boolean selected = idx == selectedIndex;

            if (selected) {
                g.fill(x, iy, x + w, iy + 12, 0xFF4477BB);
            } else if (hovered) {
                g.fill(x, iy, x + w, iy + 12, 0xFFDDDDFF);
            }

            String text = localizedOption(items.get(idx));
            if (font.width(text) > w - 4) {
                text = font.plainSubstrByWidth(text, w - 8) + "..";
            }
            int textColor = selected ? 0xFFFFFFFF : 0xFF000000;
            g.drawString(font, text, x + 3, iy + 2, textColor, false);
        }

        if (scrollOffset > 0) {
            g.drawString(font, ARROW_UP, x + w - 10, y + 1, 0xFF808080, false);
        }
        if (scrollOffset + DROPDOWN_VISIBLE < items.size()) {
            g.drawString(font, ARROW_DOWN, x + w - 10, y + listH - 10, 0xFF808080, false);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, (imageWidth - font.width(title)) / 2, 3, 0xFF404040, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF404040, false);
        if (menu.isCrafting()) {
            Component hint = Component.translatable("gui.piranportr.ammo_workbench.background");
            g.drawString(font, hint, imageWidth - font.width(hint) - 6, inventoryLabelY, 0xFF205572, false);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return super.mouseClicked(mx, my, button);

        int x = leftPos;
        int y = topPos;

        if (menu.isCrafting() && my >= y + 13 && my < y + 44 && mx >= x && mx < x + imageWidth) return true;

        if (typeDropdownOpen) {
            if (handleDropdownClick(x + 6, y + 27, 96, currentTypes, typeScrollOffset,
                    (int) mx, (int) my, true)) {
                return true;
            }
            typeDropdownOpen = false;
            return true;
        }
        if (caliberDropdownOpen) {
            if (handleDropdownClick(x + 106, y + 27, 96, currentCalibers, caliberScrollOffset,
                    (int) mx, (int) my, false)) {
                return true;
            }
            caliberDropdownOpen = false;
            return true;
        }

        AmmoCategory[] cats = AmmoCategory.values();
        for (int i = 0; i < cats.length; i++) {
            int tx = x - TAB_W;
            int ty = y + 4 + i * (TAB_H + 2);
            if (mx >= tx && mx < tx + TAB_W && my >= ty && my < ty + TAB_H) {
                if (!menu.isCrafting() && cats[i] != selectedCategory) {
                    selectedCategory = cats[i];
                    refreshDropdowns();
                }
                return true;
            }
        }

        if (mx >= x + 6 && mx < x + 102 && my >= y + 13 && my < y + 27) {
            typeDropdownOpen = true;
            caliberDropdownOpen = false;
            return true;
        }

        if (mx >= x + 106 && mx < x + 202 && my >= y + 13 && my < y + 27) {
            caliberDropdownOpen = true;
            typeDropdownOpen = false;
            return true;
        }

        int bx = x + 6, by = y + 104, bw = 56, bh = 14;
        if (mx >= bx && mx < bx + bw && my >= by && my < by + bh) {
            if (!menu.isCrafting() && currentRecipe != null) {
                int qty = getQuantity();
                Map<Item, Integer> available = scanMaterialSlots();
                if (qty <= outputLimit() && allMaterialsSufficient(available, qty)) {
                    PacketDistributor.sendToServer(
                            new AmmoWorkbenchCraftPayload(menu.getBlockPos(),
                                    currentRecipe.id(), qty));
                }
            }
            return true;
        }

        // Cancel button
        int cbx = x + 66, cby = y + 104, cbw = 56, cbh = 14;
        if (mx >= cbx && mx < cbx + cbw && my >= cby && my < cby + cbh) {
            if (menu.isCrafting()) {
                PacketDistributor.sendToServer(
                        new AmmoWorkbenchCancelPayload(menu.getBlockPos(), menu.getOrderId()));
            }
            return true;
        }

        return super.mouseClicked(mx, my, button);
    }

    private boolean handleDropdownClick(int listX, int listY, int listW, List<String> items,
                                         int scrollOffset, int mx, int my, boolean isTypeDropdown) {
        int visible = Math.min(items.size() - scrollOffset, DROPDOWN_VISIBLE);
        for (int i = 0; i < visible; i++) {
            int iy = listY + 1 + i * 12;
            if (mx >= listX && mx < listX + listW && my >= iy && my < iy + 12) {
                int idx = i + scrollOffset;
                if (isTypeDropdown) {
                    selectedTypeIndex = idx;
                    typeDropdownOpen = false;
                    refreshCalibers();
                } else {
                    selectedCaliberIndex = idx;
                    caliberDropdownOpen = false;
                    updateRecipe();
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (typeDropdownOpen) {
            int maxScroll = Math.max(0, currentTypes.size() - DROPDOWN_VISIBLE);
            typeScrollOffset = Math.max(0, Math.min(maxScroll,
                    typeScrollOffset - (int) scrollY));
            return true;
        }
        if (caliberDropdownOpen) {
            int maxScroll = Math.max(0, currentCalibers.size() - DROPDOWN_VISIBLE);
            caliberScrollOffset = Math.max(0, Math.min(maxScroll,
                    caliberScrollOffset - (int) scrollY));
            return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (quantityField.isFocused()) {
            if (keyCode == 256) { // ESC — first clears focus, second closes (vanilla)
                quantityField.setFocused(false);
                return true;
            }
            return quantityField.keyPressed(keyCode, scanCode, modifiers)
                    || super.keyPressed(keyCode, scanCode, modifiers);
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
