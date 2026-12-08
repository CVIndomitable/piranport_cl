package com.piranport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.piranport.client.gecko.RiggingAnimatable;
import com.piranport.client.gecko.RiggingModelDef;
import com.piranport.client.gecko.RiggingModelRegistry;
import com.piranport.client.gecko.RiggingObjectRenderer;
import com.piranport.registry.ModDataComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

import java.util.Set;

final class HarpoonHandRenderer extends BlockEntityWithoutLevelRenderer {
    static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        private HarpoonHandRenderer renderer;

        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (renderer == null) renderer = new HarpoonHandRenderer(Minecraft.getInstance());
            return renderer;
        }
    };

    private RiggingObjectRenderer model;
    private RiggingAnimatable animation;

    private HarpoonHandRenderer(Minecraft minecraft) {
        super(minecraft.getBlockEntityRenderDispatcher(), minecraft.getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poses,
                             MultiBufferSource buffers, int light, int overlay) {
        RiggingModelDef def = RiggingModelRegistry.find(stack);
        if (def == null) return;
        if (model == null) {
            model = new RiggingObjectRenderer(def);
            animation = new RiggingAnimatable(def);
        }
        var ammo = stack.get(ModDataComponents.LOADED_AMMO.get());
        model.setHiddenBoneCubes(ammo != null && ammo.hasAmmo() ? Set.of() : Set.of("missile"));
        poses.pushPose();
        try {
            poses.translate(0.5, 0.25, 0.5);
            poses.scale(def.scale(), def.scale(), def.scale());
            float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            model.render(poses, animation, buffers, null, null, light, partialTick);
        } finally {
            poses.popPose();
        }
    }
}
