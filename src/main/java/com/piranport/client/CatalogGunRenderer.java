package com.piranport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.piranport.PiranPort;
import com.piranport.client.RiggingSocketTransforms.MountOffset;
import com.piranport.client.gecko.RiggingRenderContext;
import com.piranport.rigging.RiggingMount;
import com.piranport.component.LoadedAmmo;
import com.piranport.registry.ModDataComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 07 表批量主炮的通用自定义物品渲染（BEWLR）。
 *
 * <p>同一套逻辑服务多门炮：物品栏画 32x32 图标，舰装挂点（FIXED + rigging pass）渲染对应
 * {@code models/item/<id>_3d.json} 的立体炮塔。需要手持 3D 的炮则成对提供
 * {@code models/item/<id>_mounted.json} 与 {@code models/item/<id>_held.json}。
 * 每门炮用 {@link Spec} 描述
 * 物品、图标和模型路径，避免为每门炮重复一份 180 行渲染器。</p>
 *
 * <p>WHY：物品模型无法按显示上下文切换模型，只有 BEWLR 能同时做到
 * 「物品栏/手持/展示框是图标、舰装挂点是立体炮塔」。图标不依赖模型 JSON，直接绑定原贴图，
 * 装填/空膛两态在这里按 LOADED_AMMO 组件选择。</p>
 */
public class CatalogGunRenderer extends BlockEntityWithoutLevelRenderer {

    /**
     * 一门炮的渲染描述。
     *
     * @param id         资源名，用于拼图标与 3D 模型路径
     * @param items      使用同一套素材的全部物品（改型可共享）
     */
    public static final class Spec {
        private final String id;
        private final float modelScale;
        private final List<Supplier<? extends Item>> items;
        private final ResourceLocation iconLoaded;
        private final ResourceLocation iconEmpty;
        private final ModelResourceLocation modelEmpty;
        private final ModelResourceLocation modelLoaded;
        private final ModelResourceLocation heldEmpty;
        private final ModelResourceLocation heldLoaded;

        private Spec(String id, String iconId, boolean hasHeldModel, float modelScale,
                     List<Supplier<? extends Item>> items) {
            this.id = id;
            this.modelScale = modelScale;
            this.items = items;
            this.iconLoaded = ResourceLocation.fromNamespaceAndPath(
                    PiranPort.MOD_ID, "textures/item/" + iconId + (SUFFIXED_ICONS.contains(id) ? "_loaded.png" : ".png"));
            this.iconEmpty = ResourceLocation.fromNamespaceAndPath(
                    PiranPort.MOD_ID, "textures/item/" + iconId + "_empty.png");
            String mountedSuffix = hasHeldModel ? "_mounted" : "_3d";
            this.modelEmpty = ModelResourceLocation.standalone(
                    ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID,
                            "item/" + id + mountedSuffix));
            this.modelLoaded = ModelResourceLocation.standalone(
                    ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID,
                            "item/" + id + mountedSuffix + "_loaded"));
            this.heldEmpty = hasHeldModel ? ModelResourceLocation.standalone(
                    ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID,
                            "item/" + id + "_held")) : null;
            this.heldLoaded = hasHeldModel ? ModelResourceLocation.standalone(
                    ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID,
                            "item/" + id + "_held_loaded")) : null;
        }

        public String id() {
            return id;
        }

        public List<Supplier<? extends Item>> items() {
            return items;
        }

        public ModelResourceLocation modelEmpty() {
            return modelEmpty;
        }

        public ModelResourceLocation modelLoaded() {
            return modelLoaded;
        }

        public ModelResourceLocation heldEmpty() {
            return heldEmpty;
        }

        public ModelResourceLocation heldLoaded() {
            return heldLoaded;
        }

        public boolean hasHeldModel() {
            return heldEmpty != null;
        }

        private boolean matches(ItemStack stack) {
            for (Supplier<? extends Item> item : items) {
                if (stack.is(item.get())) return true;
            }
            return false;
        }
    }

    private static final java.util.Set<String> SUFFIXED_ICONS = java.util.Set.of(
            "sy1_launcher", "mk14_harpoon_launcher", "ship_rocket_launcher", "torpedo_launcher_61cm_type9");
    private static final List<Spec> SPECS = new ArrayList<>();
    private static final Map<Spec, CatalogGunRenderer> INSTANCES = new IdentityHashMap<>();

    static {
        for (var item : List.of(com.piranport.registry.WeaponItems.SY1_LAUNCHER,
                com.piranport.registry.WeaponItems.MK14_HARPOON_LAUNCHER,
                com.piranport.registry.WeaponItems.TERRIER_LAUNCHER,
                com.piranport.registry.WeaponItems.SHIP_ROCKET_LAUNCHER,
                com.piranport.registry.WeaponItems.SEA_DART_LAUNCHER,
                com.piranport.registry.WeaponItems.SEACAT_LAUNCHER)) {
            specWithHeldModel(item.getId().getPath(), item);
        }
        for (var item : List.of(com.piranport.registry.WeaponItems.DEPTH_CHARGE_LAUNCHER,
                com.piranport.registry.WeaponItems.DEPTH_CHARGE_LAUNCHER_IMPROVED,
                com.piranport.registry.WeaponItems.DEPTH_CHARGE_LAUNCHER_ADVANCED)) {
            specWithHeldModel(item.getId().getPath(), item);
        }
        for (var item : com.piranport.registry.WeaponItems.CIWS_ITEMS) {
            specWithHeldModel(item.getId().getPath(), item);
        }
    }

    private final Spec spec;

    private CatalogGunRenderer(BlockEntityRenderDispatcher dispatcher,
                              net.minecraft.client.model.geom.EntityModelSet modelSet,
                              Spec spec) {
        super(dispatcher, modelSet);
        this.spec = spec;
    }

    /** 注册一份渲染描述；在 {@link ClientModEvents} 静态初始化时调用。 */
    @SafeVarargs
    public static Spec spec(String id, Supplier<? extends Item>... items) {
        return registerSpec(id, id, false, 1.0F, List.of(items));
    }

    public static Spec spec(String id, String iconId, Supplier<? extends Item> item) {
        return registerSpec(id, iconId, false, 1.0F, List.of(item));
    }

    /** 注册同时具备手持与舰装 3D 模型的火炮。 */
    @SafeVarargs
    public static Spec specWithHeldModel(String id, Supplier<? extends Item>... items) {
        return specWithHeldModel(id, 1.0F, items);
    }

    @SafeVarargs
    public static Spec specWithHeldModel(String id, float modelScale, Supplier<? extends Item>... items) {
        return registerSpec(id, id, true, modelScale, List.of(items));
    }

    public static Spec specWithHeldModel(String id, String iconId, Supplier<? extends Item> item) {
        return registerSpec(id, iconId, true, 1.0F, List.of(item));
    }

    private static Spec registerSpec(String id, String iconId, boolean hasHeldModel, float modelScale,
                                     List<Supplier<? extends Item>> items) {
        Spec spec = new Spec(id, iconId, hasHeldModel, modelScale, items);
        SPECS.add(spec);
        return spec;
    }

    public static List<Spec> specs() {
        return SPECS;
    }

    /** 在 FMLClientSetupEvent 里创建全部渲染器实例。 */
    public static synchronized void initAll() {
        Minecraft mc = Minecraft.getInstance();
        for (Spec spec : SPECS) {
            INSTANCES.computeIfAbsent(spec, s -> new CatalogGunRenderer(
                    mc.getBlockEntityRenderDispatcher(), mc.getEntityModels(), s));
        }
    }

    public static IClientItemExtensions extensionsFor(Spec spec) {
        return new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                CatalogGunRenderer renderer = INSTANCES.get(spec);
                if (renderer == null) {
                    initAll();
                    renderer = INSTANCES.get(spec);
                }
                if (renderer == null) {
                    throw new IllegalStateException(
                            "CatalogGunRenderer not initialized for " + spec.id());
                }
                return renderer;
            }
        };
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext displayContext,
                             PoseStack poseStack, MultiBufferSource bufferSource,
                             int packedLight, int packedOverlay) {
        if (!spec.matches(stack)) return;

        // 近防强化件和深弹投射器只有一张原始图标，不使用空膛后缀。
        boolean loaded = usesLoadedModel(stack);
        if (displayContext == ItemDisplayContext.FIXED && RiggingRenderContext.isRiggingPass()) {
            if (renderGun3D(loaded ? spec.modelLoaded() : spec.modelEmpty(), poseStack,
                    bufferSource, packedLight, packedOverlay)) return;
        } else if (spec.hasHeldModel() && isHandContext(displayContext)) {
            if (renderGun3D(loaded ? spec.heldLoaded() : spec.heldEmpty(), poseStack,
                    bufferSource, packedLight, packedOverlay)) return;
        }
        renderFlatIcon(displayContext, loaded, poseStack, bufferSource, packedLight, packedOverlay);
    }

    private static boolean isHandContext(ItemDisplayContext context) {
        return context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
    }

    private static boolean usesLoadedModel(ItemStack stack) {
        return stack.getItem() instanceof com.piranport.item.AutoCIWSItem
                || stack.getItem() instanceof com.piranport.item.DepthChargeLauncherItem || isLoaded(stack);
    }

    private static boolean isLoaded(ItemStack stack) {
        LoadedAmmo ammo = stack.get(ModDataComponents.LOADED_AMMO.get());
        return ammo != null && ammo.hasAmmo();
    }

    /**
     * 渲染 3D 炮塔。模型是 standalone 注册的，按 LOADED_AMMO 选空膛/装填版本。
     * 坐标空间：物品渲染管线已在 pose 中做过 translate(-0.5)，模型坐标即 0..1。
     */
    private boolean renderGun3D(ModelResourceLocation resource, PoseStack poseStack,
                                MultiBufferSource bufferSource,
                                int packedLight, int packedOverlay) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getModelManager().getModel(resource);
        if (model == null || model == mc.getModelManager().getMissingModel()) return false;

        VertexConsumer consumer = bufferSource.getBuffer(Sheets.translucentItemSheet());
        poseStack.pushPose();
        scaleModel(poseStack, spec.modelScale);
        PoseStack.Pose pose = poseStack.last();
        RandomSource random = RandomSource.create(42L);

        for (Direction direction : Direction.values()) {
            random.setSeed(42L);
            for (BakedQuad quad : model.getQuads(null, direction, random)) {
                consumer.putBulkData(pose, quad, 1.0F, 1.0F, 1.0F, 1.0F,
                        packedLight, packedOverlay);
            }
        }
        random.setSeed(42L);
        for (BakedQuad quad : model.getQuads(null, null, random)) {
            consumer.putBulkData(pose, quad, 1.0F, 1.0F, 1.0F, 1.0F,
                    packedLight, packedOverlay);
        }
        poseStack.popPose();
        return true;
    }

    // 按烘焙模型缓存，换资源包后旧模型可以随资源释放。
    private static final Map<BakedModel, MountOffset> BASE_OFFSETS = new java.util.WeakHashMap<>();

    /** 只需贴面高度的舰装仍沿用模型原有的水平中心。 */
    public static float mountedBaseOffset(ItemStack stack) {
        return mountedOffset(stack).y();
    }

    /** 只有平台和腰架使用真实底面，其余挂点保留各自的物品中心。 */
    static MountOffset generalItemBase(RiggingMount mount) {
        return switch (mount.socket()) {
            case SIDE_LEFT_1, SIDE_LEFT_2, SIDE_RIGHT_1, SIDE_RIGHT_2, WAIST_LEFT, WAIST_RIGHT ->
                    mountedOffset(mount.stack(), MountOffset.BOTTOM);
            default -> MountOffset.BOTTOM;
        };
    }

    public static MountOffset mountedOffset(ItemStack stack) {
        return mountedOffset(stack, MountOffset.CENTER);
    }

    private static MountOffset mountedOffset(ItemStack stack, MountOffset fallback) {
        var renderer = IClientItemExtensions.of(stack).getCustomRenderer();
        ModelResourceLocation resource;
        float scale = 1;
        if (renderer instanceof CatalogGunRenderer catalog) {
            resource = usesLoadedModel(stack) ? catalog.spec.modelLoaded() : catalog.spec.modelEmpty();
            scale = catalog.spec.modelScale;
        } else if (renderer instanceof CatalogTorpedoLauncherRenderer launcher) {
            resource = launcher.mountedModel(stack);
        } else if (renderer instanceof Japanese127mmTwinGunRenderer) {
            resource = isLoaded(stack) ? Japanese127mmTwinGunRenderer.MODEL_LOADED : Japanese127mmTwinGunRenderer.MODEL_EMPTY;
            scale = com.piranport.rigging.RiggingGeometry.COMPACT_TWIN_GUN_MODEL_SCALE;
        } else if (renderer instanceof Japanese12cmSingleGunRenderer) {
            resource = isLoaded(stack) ? Japanese12cmSingleGunRenderer.MODEL_LOADED : Japanese12cmSingleGunRenderer.MODEL_EMPTY;
        } else return fallback;
        var manager = Minecraft.getInstance().getModelManager();
        BakedModel model = manager.getModel(resource);
        if (model == null || model == manager.getMissingModel()) return fallback;
        return BASE_OFFSETS.computeIfAbsent(model, CatalogGunRenderer::measureBaseOffset).scaled(scale);
    }

    private static MountOffset measureBaseOffset(BakedModel model) {
        float bottom = Float.POSITIVE_INFINITY;
        float minX = 0, maxX = 0, minZ = 0, maxZ = 0;
        RandomSource random = RandomSource.create(42L);
        Direction[] sides = Direction.values();
        // 与渲染一样包含无剔除面的顶点。只取最低平面的包围盒，长出的上层不影响挂点。
        for (int i = 0; i <= sides.length; i++) {
            random.setSeed(42L);
            for (BakedQuad quad : model.getQuads(null, i == sides.length ? null : sides[i], random)) {
                int[] data = quad.getVertices();
                for (int vertex = 0; vertex < 4; vertex++) {
                    int p = vertex * (data.length / 4);
                    float y = Float.intBitsToFloat(data[p + 1]);
                    if (y > bottom) continue;
                    float x = Float.intBitsToFloat(data[p]);
                    float z = Float.intBitsToFloat(data[p + 2]);
                    if (y < bottom) {
                        bottom = y;
                        minX = maxX = x;
                        minZ = maxZ = z;
                    } else {
                        minX = Math.min(minX, x);
                        maxX = Math.max(maxX, x);
                        minZ = Math.min(minZ, z);
                        maxZ = Math.max(maxZ, z);
                    }
                }
            }
        }
        return Float.isFinite(bottom) ? MountOffset.fromBase((minX + maxX) / 2, bottom, (minZ + maxZ) / 2)
                : MountOffset.CENTER;
    }

    static void scaleModel(PoseStack poseStack, float scale) {
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.scale(scale, scale, scale);
        poseStack.translate(-0.5F, -0.5F, -0.5F);
    }

    /**
     * GUI/地面/展示框用的平面图标。
     * 坐标用方块空间 0..1（渲染管线已在 pose 里 translate(-0.5)，会把它居中）。
     * u/v 按物品图标习惯：左下 (0,1)、右上 (1,0)。
     */
    private void renderFlatIcon(ItemDisplayContext context, boolean loaded,
                                PoseStack poseStack, MultiBufferSource bufferSource,
                                int packedLight, int packedOverlay) {
        ResourceLocation texture = loaded ? spec.iconLoaded : spec.iconEmpty;
        // GUI 里用 emissive：图标按原色显示。entity 的 cutout 渲染会吃
        // gui 的两盏方向光，比原版 item shader 暗一档。
        RenderType type = context == ItemDisplayContext.GUI
                ? RenderType.entityTranslucentEmissive(texture)
                : RenderType.entityCutoutNoCull(texture);
        VertexConsumer consumer = bufferSource.getBuffer(type);
        PoseStack.Pose pose = poseStack.last();
        Vector3f normal = pose.transformNormal(0.0F, 0.0F, 1.0F, new Vector3f());

        iconVertex(consumer, pose, normal, 0.0F, 0.0F, 0.5F, 0.0F, 1.0F,
                packedLight, packedOverlay);
        iconVertex(consumer, pose, normal, 1.0F, 0.0F, 0.5F, 1.0F, 1.0F,
                packedLight, packedOverlay);
        iconVertex(consumer, pose, normal, 1.0F, 1.0F, 0.5F, 1.0F, 0.0F,
                packedLight, packedOverlay);
        iconVertex(consumer, pose, normal, 0.0F, 1.0F, 0.5F, 0.0F, 0.0F,
                packedLight, packedOverlay);
    }

    private static void iconVertex(VertexConsumer consumer, PoseStack.Pose pose,
                                   Vector3f normal, float x, float y, float z,
                                   float u, float v, int packedLight, int packedOverlay) {
        Vector3f pos = pose.pose().transformPosition(x, y, z, new Vector3f());
        consumer.addVertex(pos.x(), pos.y(), pos.z())
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(packedOverlay)
                .setLight(packedLight)
                .setNormal(normal.x(), normal.y(), normal.z());
    }
}
