package com.piranport.client;

import com.piranport.PiranPort;
import com.piranport.entitycore.ClientEntityCoreData;
import com.piranport.entitycore.EntityCoreDefinition;
import com.piranport.entitycore.EntityCoreDefinitions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@EventBusSubscriber(modid = PiranPort.MOD_ID, value = Dist.CLIENT)
public class EntityCorePlayerRenderHandler {
    private static final Map<UUID, CachedEntity> CACHE = new HashMap<>();

    /**
     * 创建替身失败的核心 id —— 本处理器挂在玩家渲染前钩子上（每帧每玩家一次），
     * 失败后不清缓存就会每帧重试 + 每帧刷 WARN。这些核心的工厂方法失败是确定性的
     * （定义坏了），记下来直接跳过，等重连（clearCaches）再给一次机会。
     */
    private static final Set<Integer> FAILED_CORES = new HashSet<>();

    /**
     * 实体核心替身：只在没人接管玩家渲染时才画。
     *
     * <p>WHY 用 LOWEST + receiveCanceled：Yes Steve Model 等「取消原版渲染、自己画玩家」
     * 的 mod 在 NORMAL 优先级取消 {@link RenderPlayerEvent.Pre}。同为 NORMAL 时谁先注册
     * 谁生效，结果不可控；降到 LOWEST 并放行已取消事件，保证替换渲染的 mod 优先。
     * 官方 YSM 2.6.5 会在更外层跳过原版 {@code PlayerRenderer.render}（{@code EntityRenderDispatcher}
     * 的 WrapWithCondition，或 {@code RenderPlayerEvent.Pre} 取消）；无论走哪条，本事件要么不触发，
     * 要么已被取消，因此这里只覆盖「没人接管」的情况。
     *
     * <p>receiveCanceled=true 不会造成重复渲染：事件一旦被别的 mod 取消，我们直接 return，
     * 不画替身；只有没人取消时（isCanceled=false）才走下面的渲染并自行取消原版渲染。
     */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        // 已有渲染替换者接管（YSM 兼容渲染路径等），替身让位，避免两套模型叠画
        if (event.isCanceled()) return;
        if (!(event.getEntity() instanceof AbstractClientPlayer player)) return;
        if (PlayerRenderVisibility.isHiddenFromSelfRender(player)) return;

        int coreId = ClientEntityCoreData.getActiveEntityCore(player.getUUID());
        if (coreId <= 0) {
            CACHE.remove(player.getUUID());
            return;
        }

        EntityCoreDefinition definition = EntityCoreDefinitions.get(coreId).orElse(null);
        if (definition == null) {
            CACHE.remove(player.getUUID());
            return;
        }

        Entity standIn = getOrCreateStandIn(player, definition);
        if (standIn == null) return;

        syncStandInState(standIn, player);
        renderStandIn(standIn, player, event);
        event.setCanceled(true);
    }

    static void forgetPlayer(AbstractClientPlayer player) {
        CachedEntity cached = CACHE.get(player.getUUID());
        if (cached != null && cached.level() == player.level()) CACHE.remove(player.getUUID());
    }

    static void clearLevel(Level oldLevel) {
        CACHE.values().removeIf(cached -> cached.level() == oldLevel);
    }

    public static void clearCache() {
        CACHE.clear();
        FAILED_CORES.clear();
    }

    private static Entity getOrCreateStandIn(AbstractClientPlayer player, EntityCoreDefinition definition) {
        if (FAILED_CORES.contains(definition.id())) return null;

        CachedEntity cached = CACHE.get(player.getUUID());
        if (cached != null
                && cached.coreId() == definition.id()
                && cached.level() == player.level()
                && !cached.entity().isRemoved()) {
            return cached.entity();
        }

        Entity created = definition.create(player.level());
        if (created == null) {
            // 只有首次失败才记日志：add 返回 true 表示这个核心此前没失败过。
            if (FAILED_CORES.add(definition.id())) {
                PiranPort.LOGGER.warn("Failed to create entity core stand-in for core {}, 已停用该核心的替身渲染",
                        definition.id());
            }
            CACHE.remove(player.getUUID());
            return null;
        }

        created.setId(-100_000 - player.getId());
        created.setUUID(player.getUUID());
        created.noCulling = true;
        created.setSilent(true);
        created.setNoGravity(true);
        if (created instanceof Mob mob) {
            mob.setNoAi(true);
        }

        CACHE.put(player.getUUID(), new CachedEntity(definition.id(), player.level(), created));
        return created;
    }

    private static void syncStandInState(Entity standIn, AbstractClientPlayer player) {
        standIn.copyPosition(player);
        standIn.tickCount = player.tickCount;
        standIn.xOld = player.xOld;
        standIn.yOld = player.yOld;
        standIn.zOld = player.zOld;
        standIn.xo = player.xo;
        standIn.yo = player.yo;
        standIn.zo = player.zo;
        standIn.yRotO = player.yRotO;
        standIn.xRotO = player.xRotO;
        standIn.walkDist = player.walkDist;
        standIn.walkDistO = player.walkDistO;
        standIn.setDeltaMovement(player.getDeltaMovement());
        standIn.setOnGround(player.onGround());
        standIn.setPose(player.getPose());
        standIn.setShiftKeyDown(player.isShiftKeyDown());
        standIn.setSprinting(player.isSprinting());
        standIn.setSwimming(player.isSwimming());
        standIn.setGlowingTag(player.hasGlowingTag());
        standIn.setRemainingFireTicks(player.getRemainingFireTicks());

        if (standIn instanceof LivingEntity living) {
            syncLivingState(living, player);
        }
    }

    private static void syncLivingState(LivingEntity living, AbstractClientPlayer player) {
        living.yBodyRot = player.yBodyRot;
        living.yBodyRotO = player.yBodyRotO;
        living.yHeadRot = player.yHeadRot;
        living.yHeadRotO = player.yHeadRotO;
        living.attackAnim = player.attackAnim;
        living.oAttackAnim = player.oAttackAnim;
        living.swinging = player.swinging;
        living.swingingArm = player.swingingArm;
        living.swingTime = player.swingTime;
        living.hurtTime = player.hurtTime;
        living.hurtDuration = player.hurtDuration;
        living.deathTime = player.deathTime;
        living.walkAnimation.setSpeed(player.walkAnimation.speed());
        living.walkAnimation.update(player.walkAnimation.speed(), 1.0F);
        HarpHandLayout layout = HarpHandLayout.of(player);
        if (layout == HarpHandLayout.VANILLA) {
            living.setItemInHand(InteractionHand.MAIN_HAND, player.getMainHandItem());
            living.setItemInHand(InteractionHand.OFF_HAND, player.getOffhandItem());
        } else {
            // 替身不经过玩家的物品层，只给本地展示用替身映射双手；不写玩家装备。
            boolean playing = UnicornHarpPerformance.isPerforming(player);
            living.setItemInHand(InteractionHand.MAIN_HAND, layout.visibleStack(player, living.getMainArm(), playing));
            living.setItemInHand(InteractionHand.OFF_HAND, layout.visibleStack(player, living.getMainArm().getOpposite(), playing));
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void renderStandIn(Entity standIn, Player player, RenderPlayerEvent.Pre event) {
        EntityRenderer renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(standIn);
        renderer.render(standIn, player.getYRot(), event.getPartialTick(),
                event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
    }

    private record CachedEntity(int coreId, Level level, Entity entity) {}
}
