package com.piranport.client.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.piranport.PiranPort;
import com.piranport.client.model.AirDefenseDestroyerModel;
import com.piranport.client.model.BattleCruiser910Model;
import com.piranport.client.model.LightCruiserModel;
import com.piranport.client.model.DeepOceanBattleCruiserModel;
import com.piranport.client.model.DeepOceanBattleshipModel;
import com.piranport.client.model.DeepOceanDestroyerModel;
import com.piranport.client.model.DeepOceanHeavyCruiserModel;
import com.piranport.client.model.HeavyCruiser907Model;
import com.piranport.client.model.DeepOceanLightCarrierModel;
import com.piranport.client.model.DeepOceanSubmarineModel;
import com.piranport.client.model.DeepOceanSupplyModel;
import com.piranport.client.model.TorpedoModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.function.Function;

record ModelInspectorJavaPreview(ModelLayerLocation layer, Function<ModelPart, EntityModel<?>> create,
                                 ResourceLocation texture, float centerY, float sizeFactor) {
    private static final Map<String, ModelInspectorJavaPreview> SHIPS = Map.of(
            "destroyer", ship(DeepOceanDestroyerModel.LAYER_LOCATION, DeepOceanDestroyerModel::new, "destroyer"),
            "supply", ship(DeepOceanSupplyModel.LAYER_LOCATION, DeepOceanSupplyModel::new, "supply"),
            "heavy_cruiser", ship(DeepOceanHeavyCruiserModel.LAYER_LOCATION,
                    DeepOceanHeavyCruiserModel::new, "heavy_cruiser"),
            "battle_cruiser", ship(DeepOceanBattleCruiserModel.LAYER_LOCATION,
                    DeepOceanBattleCruiserModel::new, "battle_cruiser"),
            "battleship", ship(DeepOceanBattleshipModel.LAYER_LOCATION, DeepOceanBattleshipModel::new, "battleship"),
            "light_carrier", ship(DeepOceanLightCarrierModel.LAYER_LOCATION,
                    DeepOceanLightCarrierModel::new, "light_carrier"),
            "submarine", ship(DeepOceanSubmarineModel.LAYER_LOCATION, DeepOceanSubmarineModel::new, "submarine"));

    static final ModelInspectorJavaPreview TORPEDO = new ModelInspectorJavaPreview(
            TorpedoModel.LAYER_LOCATION, TorpedoModel::new, PiranPort.modId("textures/entity/torpedo.png"),
            0F, 0.32F);

    static ModelInspectorJavaPreview forShip(String id) {
        if (id.equals("deep_ocean_battle_cruiser")) return BATTLE_CRUISER;
        if (id.equals("deep_ocean_heavy_cruiser")) return HEAVY_CRUISER;
        if (id.equals("deep_ocean_light_cruiser")) return LIGHT_CRUISER;
        if (id.equals("deep_ocean_air_defense_destroyer")) return AIR_DEFENSE;
        return SHIPS.get(id.substring("deep_ocean_".length()).replaceFirst("^high_", ""));
    }

    private static final ModelInspectorJavaPreview AIR_DEFENSE = new ModelInspectorJavaPreview(
            AirDefenseDestroyerModel.LAYER_LOCATION, AirDefenseDestroyerModel::new,
            AirDefenseDestroyerModel.TEXTURE, -1.92F, .11F);

    private static final ModelInspectorJavaPreview LIGHT_CRUISER = new ModelInspectorJavaPreview(
            LightCruiserModel.LAYER, LightCruiserModel::new, LightCruiserModel.TEXTURE, .35F, .31F);

    private static final ModelInspectorJavaPreview HEAVY_CRUISER = new ModelInspectorJavaPreview(
            HeavyCruiser907Model.LAYER, HeavyCruiser907Model::new, HeavyCruiser907Model.TEXTURE, .25F, .30F);

    private static final ModelInspectorJavaPreview BATTLE_CRUISER = new ModelInspectorJavaPreview(
            BattleCruiser910Model.LAYER, BattleCruiser910Model::new, BattleCruiser910Model.TEXTURE, 0F, .28F);

    private static ModelInspectorJavaPreview ship(ModelLayerLocation layer, Function<ModelPart, EntityModel<?>> create,
                                                  String texture) {
        return new ModelInspectorJavaPreview(layer, create,
                PiranPort.modId("textures/entity/deep_ocean/" + texture + "_model.png"), -0.7F, 0.28F);
    }

    EntityModel<?> bake(Minecraft minecraft) {
        return create.apply(minecraft.getEntityModels().bakeLayer(layer));
    }

    void render(EntityModel<?> model, PoseStack pose, MultiBufferSource buffers, int light, float size) {
        float scale = size * sizeFactor;
        pose.scale(scale, scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(180));
        pose.translate(0, -centerY, 0);
        model.renderToBuffer(pose, buffers.getBuffer(model.renderType(texture)), light, OverlayTexture.NO_OVERLAY, -1);
    }
}
