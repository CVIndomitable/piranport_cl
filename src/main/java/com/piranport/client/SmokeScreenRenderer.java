package com.piranport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.piranport.block.entity.SmokeScreenBlockEntity;
import com.piranport.registry.ModBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;

/**
 * 烟雾方块的自定义渲染器，根据玩家位置动态调整透明度。
 *
 * <p>设计要点：
 * <ul>
 * <li>BlockEntityRenderer 是单例，所有同类型 BE 共享一个实例</li>
 * <li>使用 per-tick 缓存避免重复检测玩家位置</li>
 * <li>检测范围覆盖玩家碰撞箱（1.8 格高）周围 3x2x3 区域</li>
 * </ul>
 */
public class SmokeScreenRenderer implements BlockEntityRenderer<SmokeScreenBlockEntity> {

    // 方块模型的烟幕贴图全透明。使用图集中的白色精灵，让顶点颜色决定灰度和透明度。
    static final Material SMOKE_MATERIAL = new Material(InventoryMenu.BLOCK_ATLAS,
            ResourceLocation.fromNamespaceAndPath("neoforge", "white"));
    private static final float SMOKE_GRAY = 0.7f;
    private static final float ALPHA_INSIDE = 0.25f;
    private static final float ALPHA_OUTSIDE = 1.0f;

    // per-tick 缓存（单例共享）：同一 tick 内所有 BE 共享一次检测结果，
    // 避免 18 个 BE 每帧各做 18 次方块查询（总计 324 次）
    private long lastCheckTick = -1;
    private boolean cachedInsideSmoke = false;

    public SmokeScreenRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(SmokeScreenBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        Level level = be.getLevel();
        Player player = Minecraft.getInstance().player;
        if (level == null || player == null) return;

        long currentTick = level.getGameTime();
        if (currentTick != lastCheckTick) {
            cachedInsideSmoke = isPlayerInsideSmoke(level, player);
            lastCheckTick = currentTick;
        }

        renderSmoke(buffer.getBuffer(RenderType.translucent()), SMOKE_MATERIAL.sprite(),
                poseStack.last().pose(), cachedInsideSmoke, packedLight);
    }

    static void renderSmoke(VertexConsumer consumer, TextureAtlasSprite white, Matrix4f pose,
                            boolean insideSmoke, int light) {
        // 半透明层绑定整张方块图集，必须把立方体的局部 UV 映射到白色精灵内。
        SimpleEntityRenderShapes.renderCuboid(white.wrap(consumer), pose, 0, 0, 0, 1, 1, 1,
                SMOKE_GRAY, SMOKE_GRAY, SMOKE_GRAY, insideSmoke ? ALPHA_INSIDE : ALPHA_OUTSIDE, light);
    }

    /**
     * 检测玩家是否在烟雾方块内部。
     * 检测范围：玩家脚部位置周围 3x2x3 = 18 格，覆盖玩家 0.6 宽 x 1.8 高碰撞箱。
     * 使用 betweenClosedStream + anyMatch 实现短路优化。
     */
    private boolean isPlayerInsideSmoke(Level level, Player player) {
        BlockPos playerPos = player.blockPosition();
        return BlockPos.betweenClosedStream(
                playerPos.offset(-1, 0, -1),
                playerPos.offset(1, 1, 1)
        ).anyMatch(pos -> level.getBlockState(pos).is(ModBlocks.SMOKE_SCREEN.get()));
    }

    @Override
    public boolean shouldRenderOffScreen(SmokeScreenBlockEntity be) {
        return false;
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
