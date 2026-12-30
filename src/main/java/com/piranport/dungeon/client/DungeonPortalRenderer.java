package com.piranport.dungeon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.piranport.PiranPort;
import com.piranport.dungeon.data.BranchRule;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.entity.DungeonPortalEntity;
import com.piranport.dungeon.event.BranchDoorText;
import com.piranport.dungeon.event.BranchDoors;
import com.piranport.dungeon.instance.TerrainGenerationPipeline;
import com.piranport.dungeon.network.ClientDungeonData;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;

import java.util.ArrayList;
import java.util.List;

/** 水上出口是一片无框的竖直门面。目标海域、潮光、地形采样与标签共用同一个朝向。 */
public class DungeonPortalRenderer extends EntityRenderer<DungeonPortalEntity> {
    private static final ResourceLocation BEAM = ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");
    private static final ResourceLocation SHEET = ResourceLocation.fromNamespaceAndPath(
            PiranPort.MOD_ID, "textures/entity/dungeon_exit.png");
    private static final int WIDTH = 32;
    private static final int HEIGHT = 52;
    private static final int FRAMES = 16;
    private static final int DARK_ROW = 6;

    private static final int COLOR_TITLE = 0xFFFFFFFF;
    private static final int COLOR_DIM = 0xFFB3BFCC;
    private static final int COLOR_OBJECTIVE = 0xFFE1F8FF;
    private static final int COLOR_NEUTRAL = 0xFFC0CBDB;
    private static final int COLOR_MET = 0xFF55FF55;
    private static final int COLOR_UNMET = 0xFFFF8680;
    private static final float SHEET_HALF_WIDTH = 1.0F;
    /** 门面高度（格）：3 格。 */
    private static final int SHEET_HEIGHT = 3;
    private static final int BEAM_HEIGHT = 128;
    private static final float GLOW_RADIUS = 0.17F;
    /** 门面下沿：略微沉进水里 0.25 格，看着才是"漂在水面上"而不是悬在水面上方。 */
    private static final float SHEET_BOTTOM = -0.25F;

    public DungeonPortalRenderer(EntityRendererProvider.Context context) {
        super(context);
        // 一片薄门面投圆影会很突兀，水面上的门不投影子。
        this.shadowRadius = 0.0f;
    }

    @Override
    public boolean shouldRender(DungeonPortalEntity portal, Frustum camera, double x, double y, double z) {
        // 原版只对门体做视锥测试。抬头时单独检查亮门的光柱，保留原版距离限制和服务端触发范围。
        return super.shouldRender(portal, camera, x, y, z)
                || (portal.shouldRender(x, y, z) && BranchDoorClientState.isLit(portal)
                && camera.isVisible(beamBounds(portal.getX(), portal.getY(), portal.getZ())));
    }

    static AABB beamBounds(double x, double y, double z) {
        double bottom = y + SHEET_HEIGHT;
        return new AABB(x - GLOW_RADIUS, bottom, z - GLOW_RADIUS,
                x + GLOW_RADIUS, bottom + BEAM_HEIGHT, z + GLOW_RADIUS);
    }

    @Override
    public void render(DungeonPortalEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        String target = entity.getTargetNodeId();
        StageData stage = ClientDungeonData.getStage(entity.getStageId());
        NodeData source = stage == null ? null : stage.nodes().get(entity.getSourceNodeId());
        BranchDoors.Door door = BranchDoorClientState.find(entity.getInstanceKey(), entity.getSourceNodeId(), target);
        BranchDoors.State state = BranchDoorClientState.stateFor(source, target, door);
        if (state == BranchDoors.State.HIDDEN) return;

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
        boolean lit = state == BranchDoors.State.LIT;
        long time = entity.level().getGameTime();
        if (lit) {
            poseStack.pushPose();
            poseStack.translate(-0.5, 0, -0.5);
            BeaconRenderer.renderBeaconBeam(poseStack, buffer, BEAM, partialTick, 1,
                    time, SHEET_HEIGHT, BEAM_HEIGHT, 0xFF66BBFF, 0.12f, GLOW_RADIUS);
            poseStack.popPose();
        }

        // 只朝相机所在的水平位置转动。玩家原地环视时门不会跟着转，侧看也不会薄成一条线。
        var eye = entityRenderDispatcher.camera.getPosition();
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotation((float) Math.atan2(eye.x - entity.getX(), eye.z - entity.getZ())));
        NodeData destination = stage == null ? null : stage.nodes().get(target);
        renderSheet(entity, destination, lit, time, poseStack.last(), buffer);
        if (!target.isBlank()) {
            renderLabel(buildRows(entity, source, destination, door), poseStack, buffer);
        }
        poseStack.popPose();
    }

    /** 图集每行一个场景，各行的 16 帧横排。回程用漩涡，熄灭的门只占末行第一帧。 */
    static int sheetRow(boolean lit, NodeData destination) {
        if (!lit) return DARK_ROW;
        if (destination == null) return 5;
        return switch (destination.scene()) {
            case NIGHT -> 1;
            case STORM -> 2;
            case FOG -> 3;
            case HOT_SUN -> 4;
            case DAY, CLEAR -> 0;
            case null -> 0;
        };
    }

    private static void renderSheet(DungeonPortalEntity entity, NodeData destination, boolean lit, long time,
                                    PoseStack.Pose pose, MultiBufferSource buffer) {
        int row = sheetRow(lit, destination);
        int frame = lit ? Math.floorMod(time / 3, FRAMES) : 0;
        // 同一张图集按门面、岛礁水线的次序绘制，禁止按各自中心距重排小面片。
        VertexConsumer pixels = buffer.getBuffer(NeoForgeRenderTypes.getUnlitTranslucent(SHEET, false));
        quad(pixels, pose, -SHEET_HALF_WIDTH, SHEET_BOTTOM, SHEET_HALF_WIDTH, SHEET_HEIGHT, 0,
                frame * WIDTH, row * HEIGHT, WIDTH, HEIGHT);
        if (lit && destination != null) renderSurface(entity.getSurfacePreview(), pixels, pose);
    }

    /** 只在门内海面画下一节点的实际采样。把同一排的连续采样并成一条带反光的水线。 */
    private static void renderSurface(String preview, VertexConsumer pixels, PoseStack.Pose pose) {
        int columns = TerrainGenerationPipeline.PREVIEW_COLUMNS;
        int rows = TerrainGenerationPipeline.PREVIEW_ROWS;
        if (preview.length() != columns * rows) return;
        for (int row = rows - 1; row >= 0; row--) {
            float distance = (float) row / rows;
            float halfWidth = 0.62f - 0.18f * distance;
            float y = 0.68f + 0.64f * distance;
            for (int column = 0; column < columns;) {
                int start = column++;
                char tile = preview.charAt(row * columns + start);
                if (tile < '1' || tile > '4') continue;
                while (column < columns && preview.charAt(row * columns + column) == tile) column++;
                float left = halfWidth * (2f * start / columns - 1);
                float right = halfWidth * (2f * column / columns - 1);
                // 图集末行紧接暗门的是四种地貌的颜色和倒影，保持与海面相同的像素尺度。
                quad(pixels, pose, left, y, right, y + (tile == '1' ? 0.04f : 0.08f), 0.004f,
                        WIDTH + tile - '1', DARK_ROW * HEIGHT, 1, 2);
            }
        }
    }

    private static void quad(VertexConsumer pixels, PoseStack.Pose pose, float left, float bottom,
                             float right, float top, float depth, int x, int y, int width, int height) {
        vertex(pixels, pose, left, bottom, depth, x, y + height);
        vertex(pixels, pose, right, bottom, depth, x + width, y + height);
        vertex(pixels, pose, right, top, depth, x + width, y);
        vertex(pixels, pose, left, top, depth, x, y);
    }

    private static void vertex(VertexConsumer pixels, PoseStack.Pose pose, float x, float y, float depth, int u, int v) {
        pixels.addVertex(pose.pose(), x, y, depth).setColor(0xFFFFFFFF)
                .setUv((float) u / (WIDTH * FRAMES), (float) v / (HEIGHT * (DARK_ROW + 1)))
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);
    }

    private void renderLabel(List<Row> rows, PoseStack poseStack, MultiBufferSource buffer) {
        Font font = getFont();
        float y = 2.52f;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int width = font.width(row.text());
            // 与门共面，正向 X 保证文字绕序正确。长目标按可用宽度缩小，避免压住两侧潮光。
            float scale = Math.min(i == 0 ? 0.026f : 0.021f, 1.36f / Math.max(1, width));
            poseStack.pushPose();
            poseStack.translate(0, y, 0.02);
            poseStack.scale(scale, -scale, scale);
            font.drawInBatch(row.text(), -width / 2.0f, 0, row.color(), true,
                    poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            poseStack.popPose();
            y -= (font.lineHeight + 2) * scale;
        }
    }

    private static List<Row> buildRows(DungeonPortalEntity entity, NodeData source, NodeData targetNode,
                                       BranchDoors.Door door) {
        String target = entity.getTargetNodeId();
        if (targetNode == null) return List.of(new Row(Component.translatable("dungeon.piranportr.node_type.portal"), COLOR_TITLE));
        BranchDoors.State state = door == null ? null : door.state();

        List<Row> rows = new ArrayList<>();
        boolean cleared = state == BranchDoors.State.DARK && door.unmetMask() == 0;
        rows.add(new Row(Component.translatable(nodeTypeKey(targetNode.type())),
                state == null || state == BranchDoors.State.LIT ? COLOR_TITLE : COLOR_DIM));

        if (state == BranchDoors.State.PASSED) {
            rows.add(new Row(Component.translatable("dungeon.piranportr.branch.passed"), COLOR_DIM));
            return rows;
        }
        if (cleared) {
            rows.add(new Row(Component.translatable("dungeon.piranportr.branch.cleared"), COLOR_DIM));
            return rows;
        }

        if (targetNode.effect()!=NodeData.Effect.NONE) {
            rows.add(new Row(DungeonNodeMapRenderer.effectName(targetNode), COLOR_OBJECTIVE));
        } else if ("7-5".equals(entity.getStageId()) && "B".equals(target)) {
            rows.add(new Row(Component.translatable("dungeon.piranportr.branch.air_route"), COLOR_OBJECTIVE));
        }
        // 站房只提示柜台目标，不在进房时结算。
        if (targetNode.type() == NodeData.NodeType.RESOURCE) {
            rows.add(new Row(Component.translatable("dungeon.piranportr.branch.supply"), COLOR_OBJECTIVE));
        } else if (targetNode.type() == NodeData.NodeType.COST) {
            for (NodeData.CostEntry cost : targetNode.cost()) {
                var item = cost.resolvedItem();
                Component name = item == null ? Component.literal(cost.item()) : item.getDescription();
                rows.add(new Row(Component.translatable("dungeon.piranportr.branch.toll", name, cost.count()),
                        COLOR_OBJECTIVE));
            }
        } else if (!entity.getObjectiveKey().isBlank()) {
            rows.add(new Row(Component.translatable(entity.getObjectiveKey()), COLOR_OBJECTIVE));
        }

        BranchRule rule = ruleFor(source, door, target);
        if (rule != null) {
            for (BranchDoorText.Line line : BranchDoorText.conditions(rule)) {
                int color;
                if (state == null) color = COLOR_NEUTRAL;
                else if ((door.unmetMask() & line.bit()) != 0) color = COLOR_UNMET;
                else color = COLOR_MET;
                rows.add(new Row(line.text(), color));
            }
        }
        return rows;
    }

    private static String nodeTypeKey(NodeData.NodeType type) {
        return switch (type) {
            case BATTLE -> "dungeon.piranportr.node_type.battle";
            case BOSS -> "dungeon.piranportr.node_type.boss";
            case RESOURCE -> "dungeon.piranportr.node_type.resource";
            case COST -> "dungeon.piranportr.node_type.cost";
            case DETOUR -> "dungeon.piranportr.node_type.detour";
        };
    }

    private static BranchRule ruleFor(NodeData source, BranchDoors.Door door, String target) {
        if (source == null) return null;
        List<BranchRule> rules = source.branches();
        if (door != null && door.ruleIndex() >= 0 && door.ruleIndex() < rules.size()) {
            return rules.get(door.ruleIndex());
        }
        for (BranchRule rule : rules) {
            if (rule.to().equals(target)) return rule;
        }
        return null;
    }

    @Override
    public ResourceLocation getTextureLocation(DungeonPortalEntity entity) {
        return SHEET;
    }

    private record Row(Component text, int color) {}
}
