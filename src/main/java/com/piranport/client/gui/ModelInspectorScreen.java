package com.piranport.client.gui;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.piranport.PiranPort;
import com.piranport.block.PlaceableFoodBlock;
import com.piranport.block.entity.PlaceableFoodBlockEntity;
import com.piranport.client.AircraftRiggingModelRenderer;
import com.piranport.client.gecko.RiggingRenderContext;
import com.piranport.client.gecko.RiggingAnimatable;
import com.piranport.client.gecko.RiggingObjectRenderer;
import com.piranport.component.PlaceableInfo;
import com.piranport.registry.ModDataComponents;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class ModelInspectorScreen extends Screen {
    private static final int PANEL = 0xFF24282D;
    private static final int INSET = 0xFF14191E;
    private static final int PREVIEW_BACKGROUND = 0xFFDCEBD8;
    private static final int PREVIEW_TEXT = 0xFF59675E;
    private static final int BORDER = 0xFF505A62;
    private static final int TEXT = 0xFFF0EEE5;
    private static final int MUTED = 0xFFABB7BC;
    private static final int ACCENT = 0xFFDCC58A;
    private static final int ROW_HEIGHT = 22;

    private final Set<ModelInspectorCatalog.Category> expanded = new HashSet<>();
    private final Set<String> expandedGroups = new HashSet<>();
    private List<ModelInspectorCatalog.Entry> catalog = List.of();
    private ModelInspectorCatalog.Entry selected;
    private InspectorList sidebar;
    private Button modeButton;
    private Button resetButton;
    private String query = "";
    private Entity previewEntity;
    private EntityModel<?> previewJavaModel;
    private RiggingAnimatable previewHull;
    private RiggingObjectRenderer hullRenderer;
    private PlaceableFoodBlockEntity previewFood;
    private boolean previewFailed;
    private boolean mounted;
    private boolean javaModel;
    private boolean orbiting;
    private float yaw;
    private float pitch;
    private float zoom;
    private int left;
    private int top;
    private int right;
    private int bottom;
    private int sidebarWidth;
    private int previewLeft;
    private int previewTop;
    private int previewBottom;

    public ModelInspectorScreen() {
        super(Component.translatable("gui.piranport.debug_terminal.models"));
    }

    @Override
    protected void init() {
        int panelWidth = Math.min(640, width - 12);
        int panelHeight = Math.min(390, height - 12);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        right = left + panelWidth;
        bottom = top + panelHeight;
        sidebarWidth = Mth.clamp(panelWidth * 2 / 5, 100, 220);
        previewLeft = left + sidebarWidth + 13;
        previewTop = top + 51;
        previewBottom = bottom - 33;

        boolean initial = sidebar == null;
        if (initial) {
            ClientLanguage chinese = ClientLanguage.loadFrom(minecraft.getResourceManager(), List.of("zh_cn"), false);
            catalog = ModelInspectorCatalog.collect(chinese);
            if (!catalog.isEmpty()) {
                selected = catalog.getFirst();
            }
        }
        double scroll = initial ? 0 : sidebar.getScrollAmount();
        sidebar = addRenderableWidget(new InspectorList(left + 5, top + 48,
                sidebarWidth, bottom - top - 53));
        EditBox search = addRenderableWidget(new EditBox(font, left + 7, top + 26,
                sidebarWidth - 4, 18, label("search")));
        search.setMaxLength(80);
        search.setHint(label("search"));
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            rebuildSidebar();
            sidebar.setScrollAmount(0);
        });
        addRenderableWidget(Button.builder(Component.literal("×"), button -> onClose())
                .bounds(right - 26, top + 5, 20, 18).tooltip(Tooltip.create(label("close"))).build());
        resetButton = addRenderableWidget(Button.builder(Component.literal("↺"), button -> resetView())
                .bounds(right - 28, bottom - 26, 22, 19).tooltip(Tooltip.create(label("reset"))).build());
        modeButton = addRenderableWidget(Button.builder(label("hand"), button -> switchMode())
                .bounds(previewLeft, bottom - 26, Math.min(112, right - previewLeft - 33), 19)
                .tooltip(Tooltip.create(label("switch_model"))).build());
        rebuildSidebar();
        sidebar.setScrollAmount(scroll);
        if (initial) prepareSelection();
        updateButtons();
    }

    private void rebuildSidebar() {
        String filter = query.strip().toLowerCase(Locale.ROOT);
        List<Row> rows = new ArrayList<>();
        ModelInspectorCatalog.Category previousCategory = null;
        String previousGroup = null;
        for (ModelInspectorCatalog.Entry entry : catalog) {
            if (!filter.isEmpty() && !entry.name().getString().toLowerCase(Locale.ROOT).contains(filter)
                    && !entry.id().toString().contains(filter)) continue;
            if (entry.category() != previousCategory) {
                rows.add(new Row(entry.category(), null, null));
                previousCategory = entry.category();
                previousGroup = null;
            }
            if (filter.isEmpty() && !expanded.contains(entry.category())) continue;
            if (!entry.group().equals(previousGroup)) {
                rows.add(new Row(entry.category(), entry.group(), null));
                previousGroup = entry.group();
            }
            if (!filter.isEmpty() || expandedGroups.contains(entry.group())) {
                rows.add(new Row(entry.category(), entry.group(), entry));
            }
        }
        sidebar.replaceRows(rows);
    }

    private void select(Row row) {
        if (row.entry != null) {
            if (row.entry != selected) {
                selected = row.entry;
                prepareSelection();
                updateButtons();
            }
        } else if (query.isBlank()) {
            if (row.group == null) {
                if (!expanded.remove(row.category)) expanded.add(row.category);
            } else if (!expandedGroups.remove(row.group)) {
                expandedGroups.add(row.group);
            }
            rebuildSidebar();
        }
    }

    private void prepareSelection() {
        previewFailed = false;
        previewEntity = null;
        previewJavaModel = null;
        previewHull = null;
        hullRenderer = null;
        previewFood = null;
        mounted = false;
        javaModel = selected != null && selected.javaPreview() != null && selected.entity() == null;
        if (selected != null && selected.entity() != null && minecraft.level != null) {
            // 只创建预览对象。实体不加入世界，也不执行游戏 tick。
            previewEntity = selected.entity().create(minecraft.level);
        }
        if (selected != null && selected.block() != null && selected.block().getBlock() instanceof PlaceableFoodBlock) {
            PlaceableInfo info = selected.icon().get(ModDataComponents.PLACEABLE_INFO.get());
            if (info != null) {
                // 通用餐具需要方块实体数据来渲染内容物，预览只在界面里初始化。
                previewFood = new PlaceableFoodBlockEntity(BlockPos.ZERO, selected.block());
                previewFood.initialize(selected.id(), info.servings(), info.bonusMultiplier());
            }
        }
        resetView();
    }

    private void resetView() {
        yaw = previewEntity == null ? -32 : 148;
        pitch = 23;
        zoom = 1;
    }

    private void switchMode() {
        if (selected.javaPreview() != null) {
            javaModel = !javaModel;
            resetView();
        } else {
            mounted = !mounted;
        }
        previewFailed = false;
        updateButtons();
    }

    private void updateButtons() {
        resetButton.active = selected != null;
        modeButton.visible = selected != null && (selected.mounted()
                || selected.entity() != null && selected.javaPreview() != null);
        modeButton.setMessage(label(selected != null && selected.javaPreview() != null
                ? (javaModel ? "java" : "entity") : (mounted ? "mounted" : "hand")));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xB0101317);
        graphics.fill(left, top, right, bottom, PANEL);
        graphics.renderOutline(left, top, right - left, bottom - top, BORDER);
        graphics.hLine(left + 1, right - 2, top + 23, BORDER);
        graphics.vLine(previewLeft - 5, top + 24, bottom - 2, BORDER);
        graphics.drawString(font, title, left + 8, top + 9, TEXT, false);

        graphics.fill(previewLeft, previewTop, right - 6, previewBottom, PREVIEW_BACKGROUND);
        graphics.renderOutline(previewLeft, previewTop, right - 6 - previewLeft, previewBottom - previewTop, BORDER);
        if (selected == null) {
            graphics.drawCenteredString(font, label("select"), (previewLeft + right - 6) / 2,
                    (previewTop + previewBottom) / 2, PREVIEW_TEXT);
        } else {
            drawSelection(graphics);
        }
        int textY = sidebar.getY() + 8;
        super.render(graphics, mouseX, mouseY, partialTick);
        if (sidebar.children().isEmpty()) {
            graphics.drawString(font, label("no_results"), left + 10, textY, MUTED, false);
        }
        Row hovered = sidebar.hoveredRow();
        if (hovered != null && hovered.entry != null) {
            graphics.renderComponentTooltip(font, List.of(hovered.entry.name(),
                    Component.literal(hovered.entry.id().toString())), mouseX, mouseY);
        }
    }

    private void drawSelection(GuiGraphics graphics) {
        renderIcon(graphics, selected.icon(), previewLeft, top + 29);
        int nameX = previewLeft + (selected.icon().isEmpty() ? 0 : 21);
        String name = selected.name().getString();
        int nameWidth = right - 7 - nameX;
        graphics.drawString(font, font.plainSubstrByWidth(name, nameWidth), nameX, top + 27, TEXT, false);
        graphics.drawString(font, font.plainSubstrByWidth(selected.id().toString(), nameWidth),
                nameX, top + 39, MUTED, false);

        boolean missing = (selected.category() == ModelInspectorCatalog.Category.AIRCRAFT
                && selected.aircraftVisual() == null) || (selected.entity() != null && previewEntity == null && !javaModel);
        if (!missing && !previewFailed) renderModel(graphics);
        if (missing || previewFailed) {
            graphics.drawCenteredString(font, label(missing ? "unavailable" : "render_failed"),
                    (previewLeft + right - 6) / 2, (previewTop + previewBottom) / 2, PREVIEW_TEXT);
        }
    }

    private void renderModel(GuiGraphics graphics) {
        int viewWidth = right - 6 - previewLeft;
        int viewHeight = previewBottom - previewTop;
        float size = Math.min(viewWidth, viewHeight);
        graphics.enableScissor(previewLeft + 1, previewTop + 1, right - 7, previewBottom - 1);
        PoseStack pose = new PoseStack();
        pose.last().pose().set(graphics.pose().last().pose());
        pose.translate(previewLeft + viewWidth * 0.5, previewTop + viewHeight * 0.5, 250);
        // 界面 Y 轴向下，正 Z 朝向观察者。翻转 Z 会让面裁剪和深度顺序相反。
        pose.scale(1, -1, 1);
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        Lighting.setupForEntityInInventory();
        try {
            renderSelected(graphics, pose, size * zoom);
        } catch (RuntimeException failure) {
            previewFailed = true;
            PiranPort.LOGGER.warn("无法预览模型 {}", selected.id(), failure);
        } finally {
            graphics.flush();
            Lighting.setupFor3DItems();
            graphics.disableScissor();
        }
    }

    private void renderSelected(GuiGraphics graphics, PoseStack pose, float size) {
        var buffers = graphics.bufferSource();
        int light = LightTexture.FULL_BRIGHT;
        if (javaModel && selected.javaPreview() != null) {
            if (previewJavaModel == null) previewJavaModel = selected.javaPreview().bake(minecraft);
            selected.javaPreview().render(previewJavaModel, pose, buffers, light, size);
        } else if (selected.category() == ModelInspectorCatalog.Category.RIGGING) {
            if (previewHull == null) {
                var hull = ModelInspectorCatalog.hull(selected.id());
                hullRenderer = new RiggingObjectRenderer(hull);
                previewHull = new RiggingAnimatable(hull);
            }
            float scale = size * 0.25F;
            pose.scale(scale, scale, scale);
            hullRenderer.render(pose, previewHull, buffers, null, null, light, 0F);
        } else if (selected.aircraftVisual() != null) {
            float scale = size * 0.58F;
            pose.scale(scale, scale, scale);
            pose.translate(0, -0.22, 0);
            AircraftRiggingModelRenderer.render(selected.aircraftVisual(), pose, buffers, light, 1, false);
        } else if (previewEntity != null) {
            float extent = Math.max(previewEntity.getBbWidth(), previewEntity.getBbHeight());
            if (previewEntity instanceof com.piranport.entity.EscortTransportEntity) extent = 6.5F;
            float scale = size * 0.58F / extent;
            pose.scale(scale, scale, scale);
            pose.translate(0, -previewEntity.getBbHeight() * 0.5, 0);
            minecraft.getEntityRenderDispatcher().getRenderer(previewEntity)
                    .render(previewEntity, 0, 1, pose, buffers, light);
        } else if (selected.block() != null) {
            float scale = size * (previewFood == null ? 0.48F : 0.78F);
            pose.scale(scale, scale, scale);
            pose.translate(-0.5, previewFood == null ? -0.5 : -0.25, -0.5);
            minecraft.getBlockRenderer().renderSingleBlock(selected.block(), pose, buffers, light,
                    OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            if (previewFood != null) {
                minecraft.getBlockEntityRenderDispatcher().renderItem(previewFood, pose, buffers, light,
                        OverlayTexture.NO_OVERLAY);
            }
        } else if (selected.projectile() != null) {
            float scale = size * 0.58F;
            pose.scale(scale, scale, scale);
            minecraft.getItemRenderer().renderStatic(selected.projectile(), ItemDisplayContext.NONE, light,
                    OverlayTexture.NO_OVERLAY, pose, buffers, minecraft.level, 0);
        } else {
            float scale = size * (mounted ? 0.46F : 0.65F);
            pose.scale(scale, scale, scale);
            boolean previous = RiggingRenderContext.isRiggingPass();
            RiggingRenderContext.setRiggingPass(mounted);
            try {
                minecraft.getItemRenderer().renderStatic(selected.icon(), mounted ? ItemDisplayContext.FIXED
                                : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, light, OverlayTexture.NO_OVERLAY,
                        pose, buffers, minecraft.level, 0);
            } finally {
                RiggingRenderContext.setRiggingPass(previous);
            }
        }
    }

    private boolean overModel(double mouseX, double mouseY) {
        return selected != null && mouseX > previewLeft && mouseX < right - 6
                && mouseY > previewTop && mouseY < previewBottom;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && overModel(mouseX, mouseY)) {
            orbiting = true;
            setFocused(null);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (orbiting && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            yaw = Mth.wrapDegrees(yaw + (float) dx);
            pitch = Mth.clamp(pitch + (float) dy, -90, 90);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (orbiting && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            orbiting = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        if (overModel(mouseX, mouseY)) {
            zoom = Mth.clamp((float) (zoom * Math.pow(1.15, dy)), 0.2F, 3F);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, dx, dy);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {}

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static Component label(String key) {
        return Component.translatable("gui.piranport.model_inspector." + key);
    }

    private final class InspectorList extends ObjectSelectionList<Row> {
        InspectorList(int x, int y, int width, int height) {
            super(ModelInspectorScreen.this.minecraft, width, height, y, ROW_HEIGHT);
            setX(x);
            centerListVertically = false;
        }

        @Override
        public int getRowWidth() {
            return width - 15;
        }

        @Override
        protected int getScrollbarPosition() {
            return getRight() - 7;
        }

        @Override
        protected void renderListBackground(GuiGraphics graphics) {
            graphics.fill(getX(), getY(), getRight(), getBottom(), INSET);
        }

        @Override
        protected void renderListSeparators(GuiGraphics graphics) {}

        @Override
        protected boolean isSelectedItem(int index) {
            return selected != null && getEntry(index).entry == selected;
        }

        void replaceRows(List<Row> rows) {
            replaceEntries(rows);
            clampScrollAmount();
        }

        Row hoveredRow() {
            return getHovered();
        }
    }

    private final class Row extends ObjectSelectionList.Entry<Row> {
        final ModelInspectorCatalog.Category category;
        final String group;
        final ModelInspectorCatalog.Entry entry;

        Row(ModelInspectorCatalog.Category category, String group, ModelInspectorCatalog.Entry entry) {
            this.category = category;
            this.group = group;
            this.entry = entry;
        }

        @Override
        public Component getNarration() {
            if (entry != null) return entry.name();
            return Component.translatable(group == null ? category.label() : group);
        }

        @Override
        public void render(GuiGraphics graphics, int index, int y, int x, int rowWidth, int rowHeight,
                           int mouseX, int mouseY, boolean hovered, float partialTick) {
            if (hovered && entry != selected) graphics.fill(x - 1, y - 1, x + rowWidth - 2, y + rowHeight, 0xFF303942);
            int textX = x + 4;
            int color = group == null ? ACCENT : TEXT;
            if (entry != null) {
                renderIcon(graphics, entry.icon(), x + 17, y + 2);
                textX = x + 36;
            } else {
                if (group != null) textX += 9;
                boolean open = !query.isBlank() || (group == null ? expanded.contains(category) : expandedGroups.contains(group));
                graphics.drawString(font, open ? "▾" : "▸", textX, y + 6, color, false);
                textX += 12;
            }
            String name = font.plainSubstrByWidth(getNarration().getString(), x + rowWidth - textX - 4);
            graphics.drawString(font, name, textX, y + 6, color, false);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            select(this);
            return true;
        }

        @Override
        public boolean keyPressed(int key, int scanCode, int modifiers) {
            if (key != GLFW.GLFW_KEY_ENTER && key != GLFW.GLFW_KEY_KP_ENTER && key != GLFW.GLFW_KEY_SPACE) return false;
            select(this);
            return true;
        }
    }

    private static void renderIcon(GuiGraphics graphics, ItemStack stack, int x, int y) {
        if (!stack.isEmpty()) graphics.renderFakeItem(stack, x, y);
    }
}
