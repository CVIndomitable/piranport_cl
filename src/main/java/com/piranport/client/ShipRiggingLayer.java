package com.piranport.client;

import com.piranport.client.gecko.CoralSeaRigging;
import com.piranport.client.gecko.HoodRigging;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.piranport.client.gecko.RiggingModelRegistry;
import com.piranport.client.gecko.RiggingRenderContext;
import com.piranport.rigging.RiggingCategory;
import com.piranport.rigging.RiggingLoadout;
import com.piranport.rigging.RiggingMount;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import com.piranport.item.SonarItem;
import com.piranport.item.FireControlRadarItem;
import com.piranport.item.RadarItem;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;

/**
 * 玩家舰装渲染层：只负责「还没有 GeckoLib 模型」的武器占位。
 *
 * <p>船体、飞行甲板、腰部鱼雷架已改由 {@link com.piranport.client.gecko.RiggingHullLayer}
 * 用 GeckoLib 模型绘制（2026-11-01），这里不再画任何程序化几何。
 * 已登记 GeckoLib 模型的武器也由 {@code RiggingAttachedLayer} 绘制，本层跳过，
 * 避免同一挂点出现双份。
 *
 * <p><b>数据来源</b>：挂点分配由服务端算好放进
 * {@link com.piranport.registry.ModAttachmentTypes#RIGGING_LOADOUT}，
 * 所有看得见该玩家的客户端都只读这份快照 —— 远程玩家的背包客户端根本拿不到。
 * 只有本地玩家在快照到达之前（进服第一帧 / 单人模式）才用
 * {@link com.piranport.rigging.RiggingLoadoutResolver} 现场兜底。
 */
public class ShipRiggingLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    public ShipRiggingLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                       AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (PlayerRenderVisibility.isHiddenFromSelfRender(player)) return;
        if (!RiggingClientState.isRenderedAsTransformed(player)) return;

        RiggingLoadout loadout = RiggingClientState.resolveLoadout(player);
        if (com.piranport.client.gecko.MediumRigging.active(loadout)) {
            poseStack.pushPose();
            // 1063 按 Alex 的肩线建模，背垫已留出躯干厚度，不再叠加通用舰体的后移和下沉。
            if (loadout.hullProfile() == RiggingLoadout.HULL_SMALL_1063) {
                getParentModel().body.translateAndRotate(poseStack);
            } else {
                RiggingSocketTransforms.applyHullBase(poseStack, getParentModel(), 0);
            }
            poseStack.scale(1, -1, 1);
            com.piranport.client.gecko.MediumRigging.render(player, loadout, poseStack, bufferSource,
                    packedLight, partialTick);
            poseStack.popPose();
            return;
        }
        if (com.piranport.client.gecko.FubukiRigging.active(loadout)) {
            com.piranport.client.gecko.FubukiRigging.render(player, getParentModel(), loadout, poseStack,
                    bufferSource, packedLight, partialTick);
            return;
        }
        boolean showDeck = RiggingDeckClientState.showDeck(loadout, player.getId());
        float launchPose = AircraftLaunchPoseClientState.intensity(player.getId(), partialTick);
        float deckPitch = RiggingDeckClientState.pitch(player.getId(), partialTick);
        if (CoralSeaRigging.active(loadout) || HoodRigging.active(loadout)) {
            poseStack.pushPose();
            RiggingSocketTransforms.applyHullBase(poseStack, getParentModel(), launchPose);
            RiggingSocketTransforms.applyThirdPersonBreathing(poseStack, null);
            poseStack.scale(1, -1, 1);
            if (HoodRigging.active(loadout)) {
                HoodRigging.render(player, loadout, poseStack, bufferSource, packedLight, partialTick);
            } else {
                CoralSeaRigging.render(player, loadout, poseStack, bufferSource, packedLight, partialTick, false);
            }
            poseStack.popPose();
            return;
        }

        for (RiggingMount original : loadout.mounts()) {
            RiggingMount mount = RiggingDeckClientState.parkedMount(player.getId(), loadout, original, partialTick);
            if (mount == null) continue;
            if (RiggingDeckClientState.hidesSideMount(mount, showDeck)) continue;
            // 已有 GeckoLib 模型的装备由 RiggingAttachedLayer 绘制，这里不能再画一份物品模型。
            if (RiggingModelRegistry.isRegistered(mount.stack())) continue;
            renderMount(poseStack, bufferSource, packedLight, player, mount, launchPose, deckPitch);
        }
        poseStack.pushPose();
        RiggingSocketTransforms.applyHullBase(poseStack, getParentModel(), launchPose);
        RiggingSocketTransforms.applyThirdPersonBreathing(poseStack, null);
        poseStack.scale(1, -1, 1);
        RiggingDeckClientState.renderAircraft(player.getId(), poseStack,
                bufferSource, packedLight, partialTick, false);
        poseStack.popPose();
    }

    static final ModelResourceLocation RADAR = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath("piranport", "item/rigging_radar"));
    static final ModelResourceLocation SONAR = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath("piranport", "item/rigging_sonar"));

    /**
     * 按挂点摆一个 3D 物品模型（BEWLR 武器炮塔 / 鱼雷发射器）。
     *
     * <p>挂点参考系统一由 {@link RiggingSocketTransforms} 提供，和 GeckoLib 层共用，
     * 避免两套坐标漂移。
     *
     * <p>用 {@link ItemDisplayContext#FIXED}：它的 display 只有 180° Y 旋转、scale 1、
     * 无平移，最适合「模型底部原点直接落在挂点」的场景。BEWLR 只看上下文无法区分
     * 「展示框的 FIXED」（要图标）与「舰装挂点的 FIXED」（要 3D），所以这里额外用
     * {@link RiggingRenderContext} 标记「本次是舰装渲染」，BEWLR 只在
     * {@code FIXED && isRiggingPass()} 时走 3D 分支。
     */
    private void renderMount(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                             AbstractClientPlayer player, RiggingMount mount, float launchPose, float deckPitch) {
        if (renderDeckAircraft(poseStack, bufferSource, packedLight, mount, launchPose, deckPitch)) return;

        poseStack.pushPose();
        RiggingSocketTransforms.applyBase(poseStack, this.getParentModel(), mount.socket(), launchPose);
        RiggingSocketTransforms.applyThirdPersonBreathing(poseStack, mount.socket());

        RiggingSocketTransforms.MountPose pose =
                RiggingSocketTransforms.mountPose(mount.socket(), false);
        RiggingSocketTransforms.applyMountFrame(poseStack, pose);

        // 物品模型坐标系 +Y 朝上、炮口朝 +Z；玩家模型坐标系 +Y 朝下、+Z 朝前。
        // 绕 X 翻 180° 把模型的「上」翻成玩家模型的「下」（底座落在平台上），
        // 同时 +Z 仍朝前（炮口朝前）。FIXED 自带的 180° Y 与本翻转组合等价于
        // 绕 Z 转 180°：模型立起来且不左右调头。
        // 必须在挂点 yaw/pitch/roll 之后、缩放之前，与 GeckoLib 层的 Axis.XP(180) 语义一致。
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0f));
        poseStack.scale(pose.scale(), pose.scale(), pose.scale());

        // BEWLR 无法区分「展示框的 FIXED」和「舰装挂点的 FIXED」，用标记告诉它这次要 3D。
        // try/finally 防止异常时把标记留在 true，导致后续展示框/手持变成 3D。
        RiggingRenderContext.setRiggingPass(true);
        try {
            var item = mount.stack().getItem();
            if (item instanceof RadarItem || item instanceof FireControlRadarItem || item instanceof SonarItem) {
                var mc = Minecraft.getInstance();
                var model = mc.getModelManager().getModel(item instanceof SonarItem ? SONAR : RADAR);
                mc.getItemRenderer().render(mount.stack(), ItemDisplayContext.FIXED, false, poseStack,
                        bufferSource, packedLight, OverlayTexture.NO_OVERLAY, model);
            } else Minecraft.getInstance().getItemRenderer().renderStatic(
                    mount.stack(), ItemDisplayContext.FIXED, packedLight, OverlayTexture.NO_OVERLAY,
                    poseStack, bufferSource, player.level(),
                    player.getId() * 31 + mount.socket().ordinal());
        } finally {
            RiggingRenderContext.setRiggingPass(false);
        }
        poseStack.popPose();
    }

    /**
     * 甲板飞机：复用飞行实体的 3D 模型，平放在甲板顶面、机头朝船首。
     *
     * <p>不能套 {@link RiggingSocketTransforms#mountPose} 的 DECK pitch=-90：那是给平面
     * 物品图标「躺平」用的。这里只借挂点的 x/z，进入与 {@code RiggingHullLayer}
     * 相同的 +Y 朝上模型坐标系后，按甲板顶面高度落点。
     *
     * @return true 表示已按 3D 模型画出；false 表示不是飞机或没有定义，调用方走物品图标。
     */
    private boolean renderDeckAircraft(PoseStack poseStack, MultiBufferSource bufferSource,
                                       int packedLight, RiggingMount mount, float launchPose, float deckPitch) {
        if (mount.category() != RiggingCategory.AIRCRAFT) return false;

        poseStack.pushPose();
        RiggingSocketTransforms.applyBase(poseStack, this.getParentModel(), mount.socket(), launchPose);
        RiggingSocketTransforms.applyThirdPersonBreathing(poseStack, mount.socket());
        // 与 RiggingHullLayer 一致：玩家模型 +Y 朝下 → 舰装模型 +Y 朝上（甲板/飞机的坐标系）。
        poseStack.scale(1.0f, -1.0f, 1.0f);
        RiggingSocketTransforms.applyDeckPose(poseStack, deckPitch, false);
        AircraftRiggingModelRenderer.translateToDeck(poseStack, mount.socket(), false);
        // 玩家模型层的 -Z 才是角色前方（+Z 是后，用户实机确认），传 true 让机头转到 -Z。
        boolean rendered = AircraftRiggingModelRenderer.render(
                mount.stack(), poseStack, bufferSource, packedLight,
                AircraftRiggingModelRenderer.DECK_SCALE, true);
        poseStack.popPose();
        return rendered;
    }
}
