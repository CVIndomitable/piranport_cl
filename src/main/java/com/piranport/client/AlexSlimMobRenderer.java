package com.piranport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;
import com.piranport.PiranPort;
import com.piranport.npc.shipgirl.ShipGirlEntity;

/** 舰娘随从始终使用 Alex 骨架，普通和誓约服装共用细手臂 UV。 */
public class AlexSlimMobRenderer extends HumanoidMobRenderer<ShipGirlEntity, PlayerModel<ShipGirlEntity>> {
    private static final ResourceLocation ALEX_PLACEHOLDER =
            ResourceLocation.withDefaultNamespace("textures/entity/player/slim/alex.png");
    private static final float PLAYER_MODEL_HEIGHT = 1.8f;

    public AlexSlimMobRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true), 0.5f);
    }

    @Override
    public ResourceLocation getTextureLocation(ShipGirlEntity entity) {
        int oath = ShipGirlRenderer.oathSkinId(entity);
        int skin = oath != 0 ? oath : entity.getSkinVariant();
        if (skin != ShipGirlEntity.KITCHEN_GODDESS_VARIANT && (skin < 4 || skin > 24)) {
            return ALEX_PLACEHOLDER;
        }
        String folder = oath != 0 ? "oath" : "normal";
        return ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID,
                "textures/entity/follower/" + folder + "/skin_" + skin + ".png");
    }

    @Override
    protected void scale(ShipGirlEntity entity, PoseStack poseStack, float partialTickTime) {
        // 玩家模型约 1.8 格高；按碰撞箱高度等比放大，避免大船看起来只有一小截。
        float scale = Math.max(0.1f, entity.getBbHeight()) / PLAYER_MODEL_HEIGHT;
        poseStack.scale(scale, scale, scale);
    }

    @Override
    protected float getShadowRadius(ShipGirlEntity entity) {
        return Math.max(0.3f, entity.getBbWidth() * 0.5f);
    }
}
