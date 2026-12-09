package com.piranport.entity;

import com.piranport.combat.TorpedoAirDropBallistics;
import com.piranport.combat.TorpedoAirFallBallistics;
import com.piranport.combat.TorpedoGuidanceManager;
import com.piranport.config.ModCommonConfig;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.platform.ClientHooks;
import com.piranport.registry.ModEntityTypes;
import com.piranport.registry.ModItems;
import com.piranport.registry.ModMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public class TorpedoEntity extends ThrowableItemProjectile {

    /** 磁性近炸和主动命中扫描的启用延迟：发射后 5 秒（100 tick）。 */
    private static final int PROXIMITY_SCAN_ARM_TICKS = 100;

    // ===== 同步字段（方案2）：客户端要跑同一套运动 AI，必须知道航速与模式标志 =====
    // 这些标志原本是服务端私有字段，客户端实体走默认构造器（速度 1.0、标志全 false），
    // 声导/氧气/空投等改航速时两边速度不一致，客户端每 tick 被服务端硬校正 → 抖动主因。
    private static final EntityDataAccessor<Float> DATA_SPEED =
            SynchedEntityData.defineId(TorpedoEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DATA_MAGNETIC =
            SynchedEntityData.defineId(TorpedoEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_WIRE_GUIDED =
            SynchedEntityData.defineId(TorpedoEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_ACOUSTIC =
            SynchedEntityData.defineId(TorpedoEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_OXYGEN =
            SynchedEntityData.defineId(TorpedoEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_AIR_DROP =
            SynchedEntityData.defineId(TorpedoEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DATA_AIR_DROP_DIR_X =
            SynchedEntityData.defineId(TorpedoEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_AIR_DROP_DIR_Z =
            SynchedEntityData.defineId(TorpedoEntity.class, EntityDataSerializers.FLOAT);
    /** 航空鱼雷标记：只由鱼雷机投放，玩家任何发射器都装不进去。 */
    private static final EntityDataAccessor<Boolean> DATA_AERIAL =
            SynchedEntityData.defineId(TorpedoEntity.class, EntityDataSerializers.BOOLEAN);
    /** 潜艇鱼雷发射后上浮至水面附近巡航。 */
    private static final EntityDataAccessor<Boolean> DATA_SURFACE_SEEKING =
            SynchedEntityData.defineId(TorpedoEntity.class, EntityDataSerializers.BOOLEAN);

    // ===== 方案1：客户端位置插值（照抄 CannonProjectileEntity 的成熟写法）=====
    // 原版 Entity.lerpTo 直接 setPos，导致 xo==x、partial-tick 插值失效 → 抖动。
    private int clientLerpSteps;
    private double clientLerpX, clientLerpY, clientLerpZ;

    // ===== 水下贴水面（用户口径 2026-10-05）=====
    /** 水面搜索的哨兵值：列内窗口没找到水。 */
    private static final int NO_WATER = Integer.MIN_VALUE;
    /** 原版静止水面顶面相对所在方块底边的高度（物理恒等量，非手感参数）。 */
    private static final double STILL_WATER_SURFACE_HEIGHT = 0.875;

    private int caliber = 533;
    // 兜底值全部走调试终端（global.torpedo.*）：默认 = 下沉前写死值。真实发射路径
    // （TorpedoFireStrategy）会按型号覆盖伤害/航速/寿命，见类尾口径说明。
    private float damage = (float) (double) ModEquipmentConfig.TORPEDO_DEFAULT_DAMAGE.get();
    private float torpedoSpeed = 0.3f;
    private int lifetime = ModEquipmentConfig.TORPEDO_DEFAULT_LIFETIME.get();
    private float explosionRadius = (float) (double) ModEquipmentConfig.TORPEDO_DEFAULT_EXPLOSION_RADIUS.get();
    private boolean magnetic = false;
    private boolean exploded = false;
    private Component sourceAircraftName;
    private Entity sourceAircraft;

    // 线导鱼雷状态
    private boolean wireGuided = false;
    private Vec3 launchPos = null;
    private static final double WIRE_FALLBACK_RANGE = 16.0;

    // 声导鱼雷状态（手感数值全部读终端 global.torpedo.acoustic_*）
    private boolean acoustic = false;

    private static double acousticDetectRange() { return ModEquipmentConfig.TORPEDO_ACOUSTIC_DETECT_RANGE.get(); }
    private static double acousticSneakRange() { return ModEquipmentConfig.TORPEDO_ACOUSTIC_SNEAK_RANGE.get(); }
    private static float acousticMaxTurnDeg() { return (float) (double) ModEquipmentConfig.TORPEDO_ACOUSTIC_MAX_TURN_DEG.get(); }
    private static int acousticArmTicks() { return ModEquipmentConfig.TORPEDO_ACOUSTIC_ARM_TICKS.get(); }
    private static double acousticCloseRange() { return ModEquipmentConfig.TORPEDO_ACOUSTIC_CLOSE_RANGE.get(); }
    private static double acousticMidRange() { return ModEquipmentConfig.TORPEDO_ACOUSTIC_MID_RANGE.get(); }
    private static float acousticCloseTurnMultiplier() { return (float) (double) ModEquipmentConfig.TORPEDO_ACOUSTIC_CLOSE_TURN_MULTIPLIER.get(); }
    private static float acousticFarTurnMultiplier() { return (float) (double) ModEquipmentConfig.TORPEDO_ACOUSTIC_FAR_TURN_MULTIPLIER.get(); }
    private static int acousticScanInterval() { return ModEquipmentConfig.TORPEDO_ACOUSTIC_SCAN_INTERVAL.get(); }
    private static int lockMinDuration() { return ModEquipmentConfig.TORPEDO_LOCK_MIN_DURATION.get(); }
    private static double lockBreakDistance() { return ModEquipmentConfig.TORPEDO_LOCK_BREAK_DISTANCE.get(); }
    private static double targetSwitchThreshold() { return ModEquipmentConfig.TORPEDO_TARGET_SWITCH_THRESHOLD.get(); }

    // Phase 27：策划 §3.3 氧气鱼雷状态（无可见航迹 + 高速）
    private boolean oxygen = false;
    private Entity lockedTarget = null;
    private UUID lockedTargetUuid = null;
    private int lockDuration = 0;

    // 空投下落阶段
    private boolean airDrop = false;
    private Vec3 airDropDirection = Vec3.ZERO;
    /** 本次空投已持续 tick 数：只用于“投到无水区域”时的兜底结束，不参与角度解算。 */
    private int airDropTicks = 0;

    // 航空鱼雷：技术性雷种，只由鱼雷机投放。用于把默认物品/显示名解析为「航空鱼雷」，
    // 而不是落到 caliber 对应的 533mm 标准鱼雷。
    private boolean aerialTorpedo = false;
    private boolean surfaceSeeking = false;

    // 磁性近炸（读终端 global.torpedo.magnetic_*）
    private static double magneticDetonateDist() { return ModEquipmentConfig.TORPEDO_MAGNETIC_DETONATE_DIST.get(); }
    /** 扫描启用延迟：默认至少 5 秒，保留终端参数作为可调的更长延迟。 */
    private static int proximityScanArmTicks() {
        return Math.max(PROXIMITY_SCAN_ARM_TICKS, ModEquipmentConfig.TORPEDO_MAGNETIC_ARM_TICKS.get());
    }

    public TorpedoEntity(EntityType<? extends TorpedoEntity> type, Level level) {
        super(type, level);
    }

    public TorpedoEntity(Level level, LivingEntity shooter, int caliber) {
        super(ModEntityTypes.TORPEDO_ENTITY.get(), shooter, level);
        this.caliber = caliber;
        // 口径兜底值：610 走重雷档，其余走常规档；全部可从终端调（global.torpedo.*）。
        if (caliber == 610) {
            this.damage = (float) (double) ModEquipmentConfig.TORPEDO_HEAVY_DAMAGE.get();
            this.lifetime = ModEquipmentConfig.TORPEDO_DEFAULT_LIFETIME.get();
            this.explosionRadius = (float) (double) ModEquipmentConfig.TORPEDO_HEAVY_EXPLOSION_RADIUS.get();
        } else {
            this.damage = (float) (double) ModEquipmentConfig.TORPEDO_DEFAULT_DAMAGE.get();
            this.lifetime = ModEquipmentConfig.TORPEDO_DEFAULT_LIFETIME.get();
            this.explosionRadius = (float) (double) ModEquipmentConfig.TORPEDO_DEFAULT_EXPLOSION_RADIUS.get();
        }
        // 走 setter 而非直接赋字段：同步字段要同时写进 entityData，随生成包下发给客户端。
        setSpeed(0.3f);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SPEED, 0.3f);
        builder.define(DATA_MAGNETIC, false);
        builder.define(DATA_WIRE_GUIDED, false);
        builder.define(DATA_ACOUSTIC, false);
        builder.define(DATA_OXYGEN, false);
        builder.define(DATA_AIR_DROP, false);
        builder.define(DATA_AIR_DROP_DIR_X, 0.0f);
        builder.define(DATA_AIR_DROP_DIR_Z, 0.0f);
        builder.define(DATA_AERIAL, false);
        builder.define(DATA_SURFACE_SEEKING, false);
    }

    public float getTorpedoSpeed() { return torpedoSpeed; }

    public void setDamage(float damage) { this.damage = damage; }

    public void setSpeed(float speed) {
        this.torpedoSpeed = speed;
        entityData.set(DATA_SPEED, speed);
    }

    public void setLifetime(int lifetime) { this.lifetime = lifetime; }

    public void setMagnetic(boolean magnetic) {
        this.magnetic = magnetic;
        entityData.set(DATA_MAGNETIC, magnetic);
    }

    public void setWireGuided(boolean wireGuided) {
        this.wireGuided = wireGuided;
        entityData.set(DATA_WIRE_GUIDED, wireGuided);
        if (wireGuided) wireMaxRange = -1; // 重置缓存，下次使用时重新读取模拟距离
    }

    public boolean isWireGuided() { return wireGuided; }

    public void setAirDrop(boolean airDrop, Vec3 direction) {
        this.airDrop = airDrop;
        this.airDropTicks = 0;
        Vec3 horizontal = new Vec3(direction.x, 0, direction.z);
        double horizontalLen = horizontal.length();
        if (horizontalLen < 0.001) {
            this.airDropDirection = new Vec3(0, 0, 1);
        } else {
            this.airDropDirection = horizontal.normalize();
        }
        // 方向也要同步：客户端会跑同一个空投分支，方向不同会让入水瞬间被服务端拽回。
        entityData.set(DATA_AIR_DROP, airDrop);
        entityData.set(DATA_AIR_DROP_DIR_X, (float) this.airDropDirection.x);
        entityData.set(DATA_AIR_DROP_DIR_Z, (float) this.airDropDirection.z);
    }

    /**
     * 空投阶段的固定速度矢量：水平分量 = 鱼雷航速，垂直分量按入水角反解。
     *
     * <p>解算逻辑在 {@link com.piranport.combat.TorpedoAirDropBallistics}；这里只负责
     * 把同步状态（航速、空投方向、终端入水角）喂进去，客户端与服务端跑同一段。
     */
    public Vec3 currentAirDropVelocity() {
        return TorpedoAirDropBallistics.entryVelocity(airDropDirection, torpedoSpeed,
                ModEquipmentConfig.TORPEDO_BOMBER_TORPEDO_ENTRY_ANGLE.get());
    }

    /** 标记为航空鱼雷（仅鱼雷机投放路径调用）。 */
    public void setAerialTorpedo(boolean aerialTorpedo) {
        this.aerialTorpedo = aerialTorpedo;
        entityData.set(DATA_AERIAL, aerialTorpedo);
    }

    public boolean isAerialTorpedo() { return aerialTorpedo; }

    /** 让潜艇发射的鱼雷自行升至水面附近巡航。 */
    public void setSurfaceSeeking(boolean surfaceSeeking) {
        this.surfaceSeeking = surfaceSeeking;
        entityData.set(DATA_SURFACE_SEEKING, surfaceSeeking);
    }

    public void setAcoustic(boolean acoustic) {
        this.acoustic = acoustic;
        entityData.set(DATA_ACOUSTIC, acoustic);
    }

    /** Phase 27：策划 §3.3 氧气鱼雷 — 高速且无可见航迹 */
    public void setOxygen(boolean oxygen) {
        this.oxygen = oxygen;
        entityData.set(DATA_OXYGEN, oxygen);
    }

    public boolean isOxygen() { return oxygen; }

    public void cutWire() { setWireGuided(false); }

    /** 线长等于服务器模拟距离，超出时断开（缓存值，避免每tick访问Server→PlayerList） */
    private double wireMaxRange = -1;

    private double getWireMaxRange() {
        if (wireMaxRange < 0 && level().getServer() != null) {
            int simChunks = level().getServer().getPlayerList().getSimulationDistance();
            wireMaxRange = simChunks > 0 ? simChunks * 16.0 : WIRE_FALLBACK_RANGE;
        }
        return wireMaxRange > 0 ? wireMaxRange : WIRE_FALLBACK_RANGE;
    }

    /**
     * 玩家制导：跟随玩家视线方向，并按水面参数维持"水面之下贴水面"的深度。
     *
     * <p><b>方案4（2026-10-05）：线导期间客户端权威</b>。两侧都跑本方法：
     * <ul>
     *   <li>客户端：本地玩家正在引导本鱼雷时，用 {@code mc.player} 的视线直接写 deltaMovement，
     *       不再等 2 tick 一次的服务端输入回包。配合 {@link #isControlledByLocalInstance()}
     *       让原版跳过服务端位置校正，玩家看到的就是本地预测的真实位置。</li>
     *   <li>服务端：仍按上传的输入包驱动一份权威副本（供命中/爆炸判定），并对断线、超程、
     *       寿命等做兜底；它不是渲染来源，但必须与客户端保持一致以免命中分叉。</li>
     * </ul>
     *
     * <p>垂直方向：玩家有垂直输入时以输入为准（仅在会冲出水面时截断为不上浮）；
     * 无垂直输入时复用 {@code global.torpedo.surface_*} 参数向目标深度收敛，
     * 因此线导鱼雷也会从发射深度下潜到水面之下。
     */
    private boolean applyGuidedMovement() {
        // ---- 1) 取方向输入：客户端看本地视线，服务端看上传包 ----
        double ix, iy, iz;
        boolean hasInput;
        if (level().isClientSide()) {
            Player local = ClientHooks.getClientPlayer();
            if (local == null || !ClientHooks.isGuidingTorpedo(getId())) return false;
            Vec3 look = local.getLookAngle();
            ix = look.x;
            iy = look.y;
            iz = look.z;
            hasInput = true;
        } else {
            Entity owner = getOwner();
            if (!(owner instanceof ServerPlayer sp)) return false;
            UUID guided = TorpedoGuidanceManager.getGuidedTorpedo(sp.getUUID());
            if (guided == null || !guided.equals(getUUID())) return false;
            // 先消费新包；没有新包的 tick 复用上一包，避免服务端垂直解算与客户端逐 tick 预测交替分叉。
            float[] input = TorpedoGuidanceManager.consumeInput(sp.getUUID());
            if (input == null) input = TorpedoGuidanceManager.getLastInput(sp.getUUID());
            hasInput = input != null && (input[0] != 0 || input[1] != 0 || input[2] != 0);
            if (hasInput) {
                ix = input[0];
                iy = input[1];
                iz = input[2];
            } else {
                Vec3 h = headingFromMotion();
                ix = h.x;
                iy = 0;
                iz = h.z;
            }
        }

        // ---- 2) 水平方向归一化，垂直单独解算 ----
        double hLen = Math.sqrt(ix * ix + iz * iz);
        double dirX, dirZ;
        if (hLen < 0.001) {
            Vec3 h = headingFromMotion();
            dirX = h.x;
            dirZ = h.z;
        } else {
            dirX = ix / hLen;
            dirZ = iz / hLen;
        }

        Vec3 motion = getDeltaMovement();
        double vy;
        double horizSpeed = torpedoSpeed;
        if (hasInput && Math.abs(iy) > ModEquipmentConfig.TORPEDO_WIRE_VERTICAL_DEADZONE.get()) {
            // 玩家垂直输入优先：按完整视线归一化，水平随俯仰角缩短，总速不超过鱼雷航速
            // （与旧实现一致；若只给水平满速+垂直输入，俯冲时总速会超标到 √2 倍）。
            double len = Math.sqrt(ix * ix + iy * iy + iz * iz);
            if (len < 0.001) {
                vy = 0;
            } else {
                horizSpeed = torpedoSpeed * (hLen / len);
                vy = torpedoSpeed * (iy / len);
            }
        } else {
            vy = solveSurfaceVy();
            if (Double.isNaN(vy)) {
                // 无水面 / 在水面之上且未进入捕获窗口：水平保持玩家朝向的航速平飞，
                // 垂直走与无人鱼雷相同的空中回退弹道（重力 + 下坠限速，不再越落越陡）。
                setDeltaMovement(dirX * torpedoSpeed,
                        TorpedoAirFallBallistics.nextVerticalSpeed(motion.y,
                                airFallVerticalAccel(), airFallTerminalSpeed()),
                        dirZ * torpedoSpeed);
                return true;
            }
        }

        // 不得冲出水面：上方无液体时禁止上浮（与旧逻辑一致）
        if (vy > 0 && !hasWaterAbove()) vy = 0;

        setDeltaMovement(dirX * horizSpeed, vy, dirZ * horizSpeed);
        return true;
    }

    /** 鱼雷正上方 0.5 格处是否为液体；用于阻止鱼雷冲出水面。 */
    private boolean hasWaterAbove() {
        BlockPos above = BlockPos.containing(getX(), getY() + 0.5, getZ());
        return level().getBlockState(above).getFluidState().is(Fluids.WATER);
    }

    private Vec3 headingFromMotion() {
        Vec3 m = getDeltaMovement();
        double len = m.length();
        if (len < 0.001) return new Vec3(0, 0, 1);
        return m.scale(1.0 / len);
    }

    // ==================== 客户端插值（方案1） ====================

    /**
     * 客户端位置插值：只存目标位置，在 tick() 里按步数指数衰减逼近。
     * 原版 Entity.lerpTo 直接 setPos，导致 xo/yo/zo 与 x/y/z 相同、partial-tick 插值失效，
     * 服务端每 tick 一同步就把客户端模拟位置拽回 → 抖动。旋转不插值：鱼雷朝向由速度矢量
     * 决定（TorpedoRenderer），且线导时客户端用玩家视角直接写 yRot/xRot，插值会与之打架。
     */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (level().isClientSide()) {
            this.clientLerpSteps = steps + 2;
            this.clientLerpX = x;
            this.clientLerpY = y;
            this.clientLerpZ = z;
            return;
        }
        super.lerpTo(x, y, z, yRot, xRot, steps);
    }

    @Override public double lerpTargetX() { return clientLerpSteps > 0 ? clientLerpX : getX(); }
    @Override public double lerpTargetY() { return clientLerpSteps > 0 ? clientLerpY : getY(); }
    @Override public double lerpTargetZ() { return clientLerpSteps > 0 ? clientLerpZ : getZ(); }

    /**
     * 方案4：线导期间本地玩家驾驶时忽略服务端速度包。
     *
     * <p>原版 {@code ClientPacketListener.handleSetEntityMotion} 直接调用 {@code entity.lerpMotion}，
     * 不走 {@code isControlledByLocalInstance} 判定；NeoForge 的 {@code EntityType.defaultTrackDeltasSupplier}
     * 对鱼雷返回 true，服务端每 tick 都会广播速度包。若不忽略，服务端速度会在实体 tick 前覆盖本地预测
     * （{@code ThrowableProjectile.tick} 先按当前 deltaMovement 移动），位置仍被悄悄拽向服务端。
     */
    @Override
    public void lerpMotion(double x, double y, double z) {
        if (level().isClientSide()
                && entityData.get(DATA_WIRE_GUIDED)
                && ClientHooks.isGuidingTorpedo(getId())) {
            return;
        }
        super.lerpMotion(x, y, z);
    }

    /**
     * 方案4：线导期间客户端权威，跳过原版服务端位置/传送校正。
     *
     * <p>原版 {@code Entity.isControlledByLocalInstance()}（1.21.1 {@code Entity.java:3215}）对非载具实体
     * 返回 {@code isEffectiveAi()}，即客户端恒 false、服务端恒 true。客户端因此会在
     * {@code ClientPacketListener.handleMoveEntity}（{@code ClientPacketListener.java:625}）与
     * {@code handleTeleportEntity}（{@code :578}）里用服务端位置调用 {@code lerpTo}，把本地预测硬拽回去。
     * 线导时本地玩家就是驾驶者，位置以本地预测为准，故对"本地玩家正在引导的线导鱼雷"返回 true。
     *
     * <p>注意只影响线导中的本地鱼雷：其它玩家/无人鱼雷仍按原版接受校正。
     */
    @Override
    public boolean isControlledByLocalInstance() {
        if (level().isClientSide()
                && entityData.get(DATA_WIRE_GUIDED)
                && ClientHooks.isGuidingTorpedo(getId())) {
            return true;
        }
        return super.isControlledByLocalInstance();
    }

    /** 客户端每 tick 从同步数据刷新本地状态，保证与服务端跑同一套运动 AI。 */
    private void syncClientState() {
        this.torpedoSpeed = entityData.get(DATA_SPEED);
        this.magnetic = entityData.get(DATA_MAGNETIC);
        this.wireGuided = entityData.get(DATA_WIRE_GUIDED);
        this.acoustic = entityData.get(DATA_ACOUSTIC);
        this.oxygen = entityData.get(DATA_OXYGEN);
        this.airDrop = entityData.get(DATA_AIR_DROP);
        this.aerialTorpedo = entityData.get(DATA_AERIAL);
        this.surfaceSeeking = entityData.get(DATA_SURFACE_SEEKING);
        if (this.airDrop) {
            this.airDropDirection = new Vec3(
                    entityData.get(DATA_AIR_DROP_DIR_X), 0, entityData.get(DATA_AIR_DROP_DIR_Z));
        }
    }

    @Override
    protected Item getDefaultItem() {
        // 航空鱼雷不是可装填型号：命中提示、拾取结果都解析到专用弹药物品「航空鱼雷」。
        if (aerialTorpedo) return ModItems.AERIAL_TORPEDO.get();
        return switch (caliber) {
            case 610 -> ModItems.TORPEDO_610MM.get();
            case 720 -> ModItems.TORPEDO_720MM_TYPE0.get();
            case 530 -> ModItems.TORPEDO_530MM_TYPE95.get();
            default -> ModItems.TORPEDO_533MM.get();
        };
    }

    // ==================== tick 方法 ====================

    /**
     * Tick 调用链（短路执行，首次匹配成功的模式接管本 tick）：
     *   resolveLockedTarget → tickLifetime → tickMagneticProximity → tickProximityHit
     *   → tickWireGuidance【线导激活时 return，跳过声导和后续】
     *   → tickAcousticHoming
     *   → tickAirDrop【空投阶段强制接管运动，跳过水面AI】
     *   → tickSurfaceAI
     *
     * 模式互斥关系：
     *   - 线导激活时：声导归位被线导 return 短路
     *   - 空投阶段：接管运动控制，跳过水面巡航
     *   - 磁性近炸：独立于运动模式，只检查是否引爆，不接管运动
     */
    @Override
    public void tick() {
        super.tick();
        if (isRemoved()) return;

        if (level().isClientSide()) {
            // 方案1：向服务端目标位置按步数平滑逼近，避免 setPos 硬拽。
            if (clientLerpSteps > 0) {
                double d = 1.0 / (double) clientLerpSteps;
                setPos(getX() + (clientLerpX - getX()) * d,
                       getY() + (clientLerpY - getY()) * d,
                       getZ() + (clientLerpZ - getZ()) * d);
                clientLerpSteps--;
            }
            // 方案2：先同步航速/模式标志，再跑与服务端相同的运动 AI。
            syncClientState();
        }

        resolveLockedTarget();
        if (tickLifetime()) return;
        if (tickMagneticProximity()) return;
        if (tickProximityHit()) return;
        if (tickWireGuidance()) return;
        tickAcousticHoming();
        if (tickAirDrop()) return;
        tickSurfaceAI();
    }

    /** 从 UUID 恢复锁定目标（跨区块加载后） */
    private void resolveLockedTarget() {
        if (lockedTarget == null && lockedTargetUuid != null && level() instanceof ServerLevel sl) {
            Entity entity = sl.getEntity(lockedTargetUuid);
            if (entity instanceof LivingEntity living && living.isAlive()) {
                lockedTarget = living;
                lockedTargetUuid = null;
            } else {
                lockedTargetUuid = null;
                lockDuration = 0;
            }
        }
    }

    /**
     * 剩余航程检查：超时爆炸。
     *
     * <p>寿命由服务端裁决：{@code lifetime} 字段不下发（客户端默认 1200，服务端是
     * {@code range*20}，可能被调试终端按型号改过），客户端自行倒计时会与服务端分叉——
     * 线导时表现为客户端雷体提前 discard、第一人称镜头被强制退出。客户端改为只等服务端移除包。
     */
    private boolean tickLifetime() {
        if (level().isClientSide()) return false;
        if (--lifetime > 0) return false;
        if (!exploded) {
            exploded = true;
            explodeCurrentPos();
        }
        discard();
        return true;
    }

    /** 磁性近炸检测 */
    private boolean tickMagneticProximity() {
        if (level().isClientSide() || !magnetic || tickCount <= proximityScanArmTicks()) return false;
        checkMagneticProximity();
        return exploded;
    }

    /** 水面巡航阶段主动近炸检测（扁平 hitbox 易滑过目标） */
    private boolean tickProximityHit() {
        if (level().isClientSide() || exploded || airDrop
                || tickCount <= proximityScanArmTicks() || isRemoved()) return false;
        Entity nearby = findProximityHitTarget();
        if (nearby != null) {
            onHitEntity(new EntityHitResult(nearby));
            return true;
        }
        return false;
    }

    /** 线导：断线检测 + 玩家制导 */
    private boolean tickWireGuidance() {
        if (level().isClientSide()) {
            // 方案4：客户端权威。本地玩家在引导本鱼雷时，由本地预测直接驱动运动。
            // 断线/超程/寿命等服务端专属判定不在此镜像，靠服务端下发 wireGuided=false 或移除实体兜底。
            return wireGuided && applyGuidedMovement();
        }
        if (wireGuided && launchPos == null) {
            launchPos = position();
        }
        if (wireGuided) {
            double maxRange = getWireMaxRange();
            Entity owner = getOwner();
            if (owner == null) {
                setWireGuided(false);
            } else {
                double dist = position().distanceTo(owner.position());
                if (dist > maxRange) {
                    setWireGuided(false);
                    if (owner instanceof ServerPlayer sp) {
                        TorpedoGuidanceManager.endGuidance(sp);
                        sp.displayClientMessage(
                                Component.translatable("message.piranport.torpedo_wire_lost"), true);
                    }
                }
            }
        }
        if (wireGuided && applyGuidedMovement()) return true;
        return false;
    }

    /** 声导追踪 */
    private void tickAcousticHoming() {
        if (!level().isClientSide() && acoustic && tickCount > acousticArmTicks()) {
            acousticHoming();
        }
    }

    /** 空投下落阶段：按固定入水角下落，脚部真正入水后切换巡航 */
    private boolean tickAirDrop() {
        if (!airDrop) return false;
        BlockPos pos = blockPosition();
        BlockState state = level().getBlockState(pos);
        boolean inWater = state.getFluidState().is(Fluids.WATER);
        airDropTicks++;
        // 入水判定只认“脚部所在方块真正是水”：这样最后一步扎进水里的速度方向仍是配置角度
        // （默认 45°）。旧实现“脚下方块是水就提前结束”会提前约 1 格切到 tickSurfaceAI 的
        // 空中回退（当时是 0.70 衰减 + 0.25/tick 加速度），视觉上仍是接近垂直入水。
        // 兜底：投到陆地/建筑（脚部方块固体）或长期无水（虚空、无水柱）时必须结束，
        // 否则空投段会永久接管运动（它跳过 tickSurfaceAI，且速度不含重力）。
        if (TorpedoAirDropBallistics.shouldEndAirDrop(inWater, state.isSolid(), airDropTicks)) {
            airDrop = false;
            entityData.set(DATA_AIR_DROP, false);
            if (inWater) {
                // 入水后只保留水平巡航速度：俯角只属于空投段，贴水面航行时雷轴应回到水平。
                setDeltaMovement(TorpedoAirDropBallistics.cruiseVelocity(airDropDirection, torpedoSpeed));
            }
            // 非入水结束（固体/超时）保留当前速度，下一 tick 由 tickSurfaceAI 的空中回退接管坠落。
            return true;
        }
        // 固定入水角（终端 global.torpedo_bomber_combat.entry_angle，默认 45°）：
        // 每 tick 按水平分量和角度重算 vy，不做水平衰减、也不累加垂直加速度。
        setDeltaMovement(currentAirDropVelocity());
        return true;
    }

    /**
     * 水下航行 AI：鱼雷保持在水面之下一点航行（用户口径 2026-10-05）。
     *
     * <p>旧实现只在"脚部在空气、正下方是水"时把垂直速度清零，于是雷体正好卡在水面
     * 之上的空气方块里 → 视觉上"浮在水面上"。现改为按列内水柱顶面定位：
     * 目标脚部 Y = 水面顶面 − 中心目标深度 − 半高，使雷体中心稳定停在水面之下
     * {@code TORPEDO_SURFACE_DEPTH} 格处。
     *
     * <p>普通鱼雷在深水中保持既有垂直运动。潜艇发射的鱼雷带有上浮标志，会搜索同列水面并
     * 自行上浮至配置深度。水面搜索只读取实体所在区块的高度图和水方块状态，客户端与服务端
     * 跑的是同一段代码。
     */
    private void tickSurfaceAI() {
        Vec3 motion = getDeltaMovement();

        // 水平方向始终按航速巡航（方向沿用当前速度方向）
        double h = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
        double dirX = h > 0.001 ? motion.x / h : 0.0;
        double dirZ = h > 0.001 ? motion.z / h : 0.0;

        double vy = solveSurfaceVy();
        if (Double.isNaN(vy)) {
            // 附近没有水（陆地上空等）／在水面之上且未进入捕获窗口：
            // 保留水平航速平飞，垂直按「接近原版重力 + 下坠限速」落回水面
            // （旧实现水平乘 0.70，几 tick 就吃光水平速度，鱼雷几乎是垂直扎进水里）。
            setDeltaMovement(TorpedoAirFallBallistics.nextMotion(motion,
                    airFallHorizontalDecay(), airFallVerticalAccel(), airFallTerminalSpeed()));
            return;
        }

        setDeltaMovement(dirX * torpedoSpeed, vy, dirZ * torpedoSpeed);
    }

    /**
     * 按列内水柱顶面与 {@code global.torpedo.surface_*} 参数解算"水下贴水面"的目标垂直速度。
     * 线导（{@link #applyGuidedMovement()}）与无人巡航（{@link #tickSurfaceAI()}）共用，保证两侧手感一致。
     *
     * @return 目标 vy；返回 {@link Double#NaN} 表示当前不适用（附近无水，或在水面之上且尚未进入捕获窗口），
     *         调用方应退回空中坠落手感。
     */
    private double solveSurfaceVy() {
        int topWaterY = findTopWaterY();
        if (topWaterY == NO_WATER) return Double.NaN;

        double targetFeetY = topWaterY + STILL_WATER_SURFACE_HEIGHT
                - surfaceDepth() - getBbHeight() * 0.5;
        double err = targetFeetY - getY();
        double capture = surfaceCaptureRange();

        if (Math.abs(err) <= capture) {
            // 已在目标深度附近：按比例逼近，并限制垂直速度（避免上浮/下潜过猛）
            double maxVy = surfaceVerticalMaxSpeed();
            return Mth.clamp(err * surfaceVerticalAdjust(), -maxVy, maxVy);
        }
        if (err < 0) {
            // 水面之上但还没进入捕获窗口：交由调用方按原空中手感下坠
            return Double.NaN;
        }
        if (surfaceSeeking) {
            // 潜艇鱼雷从深处发射时主动上浮；到达捕获窗口后沿用贴水深度修正。
            return Mth.clamp(err * surfaceVerticalAdjust(), -surfaceVerticalMaxSpeed(),
                    surfaceVerticalMaxSpeed());
        }
        // 普通鱼雷水下且离目标深度超出捕获窗口：保持既有垂直运动（深水巡航）
        return getDeltaMovement().y;
    }

    /**
     * 搜索鱼雷所在列的水柱顶面（最高水方块的 Y）。
     * 普通鱼雷只检查捕获窗口附近，避免把深水鱼雷拉上水面。潜艇鱼雷通过高度图定位表面，
     * 从深处上浮至配置深度后再贴水巡航。
     */
    private int findTopWaterY() {
        BlockPos base = blockPosition();
        if (surfaceSeeking) {
            // 海水表面通常就是该列的运动阻挡高度，避免深水鱼雷只在捕获范围内搜水，
            // 同时保持每 tick 查询为常数开销。若表面有海草或冰，向下找到水面水方块。
            int topY = level().getHeight(Heightmap.Types.MOTION_BLOCKING, base.getX(), base.getZ()) - 1;
            for (int y = topY; y >= base.getY(); y--) {
                if (level().getBlockState(new BlockPos(base.getX(), y, base.getZ()))
                        .getFluidState().is(Fluids.WATER)) {
                    return y;
                }
            }
            return NO_WATER;
        }
        int up = Mth.ceil(surfaceCaptureRange()) + 1;
        int down = up + 1;
        for (int dy = up; dy >= -down; dy--) {
            BlockPos p = base.offset(0, dy, 0);
            if (level().getBlockState(p).getFluidState().is(Fluids.WATER)) {
                return p.getY();
            }
        }
        return NO_WATER;
    }

    private static double surfaceDepth() {
        return ModEquipmentConfig.TORPEDO_SURFACE_DEPTH.get();
    }

    private static double surfaceVerticalAdjust() {
        return ModEquipmentConfig.TORPEDO_SURFACE_VERTICAL_ADJUST.get();
    }

    private static double surfaceVerticalMaxSpeed() {
        return ModEquipmentConfig.TORPEDO_SURFACE_VERTICAL_MAX_SPEED.get();
    }

    private static double surfaceCaptureRange() {
        return ModEquipmentConfig.TORPEDO_SURFACE_CAPTURE_RANGE.get();
    }

    // 空中回退（非空投）：手感参数全部读终端 global.torpedo.air_fall_*。
    private static double airFallHorizontalDecay() {
        return ModEquipmentConfig.TORPEDO_AIR_FALL_HORIZONTAL_DECAY.get();
    }

    private static double airFallVerticalAccel() {
        return ModEquipmentConfig.TORPEDO_AIR_FALL_VERTICAL_ACCEL.get();
    }

    private static double airFallTerminalSpeed() {
        return ModEquipmentConfig.TORPEDO_AIR_FALL_TERMINAL_SPEED.get();
    }

    // ==================== 辅助方法 ====================

    /** 在当前位置产生爆炸 */
    private void explodeCurrentPos() {
        Level.ExplosionInteraction interaction = ModCommonConfig.EXPLOSION_BLOCK_DAMAGE.get()
                ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE;
        level().explode(this, getX(), getY(), getZ(), explosionRadius, interaction);
    }

    /** 扫描鱼雷周围的有效命中目标 */
    private Entity findProximityHitTarget() {
        AABB scanBox = getBoundingBox().inflate(0.8, 1.2, 0.8);
        Entity best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (Entity e : level().getEntities(this, scanBox, e -> {
            if (!e.isAlive() || !e.isPickable()) return false;
            // 发射者可以被主动命中扫描命中；其他内部友伤规则仍由统一辅助类处理。
            return e == getOwner()
                    || !com.piranport.combat.FriendlyFireHelper.shouldBlockHit(e, getOwner());
        })) {
            double d = distanceToSqr(e);
            if (d < bestDistSq) {
                bestDistSq = d;
                best = e;
            }
        }
        return best;
    }

    private void checkMagneticProximity() {
        double detonateDist = magneticDetonateDist();
        AABB searchBox = getBoundingBox().inflate(detonateDist);
        java.util.List<Entity> nearby = level().getEntities(this, searchBox, e -> {
            if (!e.isAlive() || !e.isPickable()) return false;
            // 发射者可以触发磁性近炸；其他内部友伤规则仍由统一辅助类处理。
            return e == getOwner()
                    || !com.piranport.combat.FriendlyFireHelper.shouldBlockHit(e, getOwner());
        });

        for (Entity entity : nearby) {
            if (entity.distanceTo(this) <= detonateDist) {
                magneticDetonate();
                return;
            }
        }
    }

    // P2优化: 声导扫描节流，避免每tick扫描
    private int acousticScanCooldown = 0;

    /** 声导追踪：向最近的有声目标转向 */
    private void acousticHoming() {
        // 验证当前锁定目标是否仍然有效
        if (lockedTarget != null && (!lockedTarget.isAlive() || lockedTarget.isRemoved()
                || distanceTo(lockedTarget) > lockBreakDistance())) {
            lockedTarget = null;
            lockDuration = 0;
        }

        // 如果有锁定目标且在稳定期内，继续追踪
        if (lockedTarget != null && lockDuration < lockMinDuration()) {
            lockDuration++;
            turnTowardsTarget(lockedTarget, distanceTo(lockedTarget));
            return;
        }

        // P2优化: 如果有锁定目标且冷却中，继续追踪不扫描
        if (lockedTarget != null && --acousticScanCooldown > 0) {
            turnTowardsTarget(lockedTarget, distanceTo(lockedTarget));
            return;
        }
        acousticScanCooldown = acousticScanInterval(); // 默认每5tick扫描一次

        // 扫描新目标
        Entity bestTarget = scanForTarget();
        if (bestTarget != null) {
            double newDist = distanceTo(bestTarget);
            if (lockedTarget == null) {
                lockedTarget = bestTarget;
                lockDuration = 0;
            } else {
                double currentDist = distanceTo(lockedTarget);
                if (newDist < currentDist * targetSwitchThreshold()) {
                    lockedTarget = bestTarget;
                    lockDuration = 0;
                }
            }
        }

        // 转向锁定目标
        if (lockedTarget != null) {
            turnTowardsTarget(lockedTarget, distanceTo(lockedTarget));
        }
    }

    private Entity scanForTarget() {
        // 一次扫描内缓存参数，避免逐个实体重复查表
        double detectRange = acousticDetectRange();
        double sneakRange = acousticSneakRange();
        AABB searchBox = getBoundingBox().inflate(detectRange);
        Entity bestTarget = null;
        double bestDist = Double.MAX_VALUE;

        for (Entity e : level().getEntities(this, searchBox, e -> {
            if (e == getOwner()) return false;
            if (com.piranport.combat.FriendlyFireHelper.shouldBlockHit(e, getOwner())) return false;
            return e.isAlive() && e.isPickable() && e instanceof LivingEntity;
        })) {
            double dist = distanceTo(e);
            double range = (e instanceof LivingEntity living && living.isShiftKeyDown())
                    ? sneakRange : detectRange;
            if (dist > range) continue;
            Vec3 vel = e.getDeltaMovement();
            double speed = vel.x * vel.x + vel.y * vel.y + vel.z * vel.z;
            if (speed < 0.0001 && e instanceof LivingEntity living && living.isShiftKeyDown()) continue;
            if (dist < bestDist) {
                bestDist = dist;
                bestTarget = e;
            }
        }
        return bestTarget;
    }

    private void turnTowardsTarget(Entity target, double distance) {
        Vec3 motion = getDeltaMovement();
        double hSpeed = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
        if (hSpeed < 0.001) return;

        double currentYaw = Math.atan2(motion.z, motion.x);
        double dx = target.getX() - getX();
        double dz = target.getZ() - getZ();
        double targetYaw = Math.atan2(dz, dx);

        double deltaYaw = targetYaw - currentYaw;
        while (deltaYaw > Math.PI) deltaYaw -= 2 * Math.PI;
        while (deltaYaw < -Math.PI) deltaYaw += 2 * Math.PI;

        double maxTurnRad = Math.toRadians(getAdaptiveTurnRate(distance));

        if (Math.abs(Math.abs(deltaYaw) - Math.PI) < 0.1) {
            boolean leftClear = !hasObstacleInDirection(currentYaw - maxTurnRad, hSpeed);
            boolean rightClear = !hasObstacleInDirection(currentYaw + maxTurnRad, hSpeed);
            if (leftClear && !rightClear) deltaYaw = -maxTurnRad;
            else if (rightClear && !leftClear) deltaYaw = maxTurnRad;
            else deltaYaw = (random.nextBoolean() ? 1 : -1) * maxTurnRad;
        } else {
            if (deltaYaw > maxTurnRad) deltaYaw = maxTurnRad;
            if (deltaYaw < -maxTurnRad) deltaYaw = -maxTurnRad;
        }

        double newYaw = currentYaw + deltaYaw;
        setDeltaMovement(Math.cos(newYaw) * hSpeed, motion.y, Math.sin(newYaw) * hSpeed);
    }

    private float getAdaptiveTurnRate(double distanceToTarget) {
        float base = acousticMaxTurnDeg();
        if (distanceToTarget < acousticCloseRange()) return base * acousticCloseTurnMultiplier();
        else if (distanceToTarget < acousticMidRange()) return base;
        else return base * acousticFarTurnMultiplier();
    }

    private boolean hasObstacleInDirection(double yaw, double distance) {
        Vec3 start = position();
        Vec3 end = start.add(Math.cos(yaw) * distance, 0, Math.sin(yaw) * distance);
        BlockHitResult hit = level().clip(
                new net.minecraft.world.level.ClipContext(start, end,
                        net.minecraft.world.level.ClipContext.Block.COLLIDER,
                        net.minecraft.world.level.ClipContext.Fluid.NONE, this));
        return hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS;
    }

    private void magneticDetonate() {
        if (exploded) return;
        exploded = true;
        explodeCurrentPos();
        discard();
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        // 普通投射物碰撞允许伤害发射者。扫描器也在解锁后允许发射者作为目标；这里只保留
        // 对其他目标的内部防呆规则（深海互伤、女仆/飞机归属保护等）。
        if (target != getOwner()
                && com.piranport.combat.FriendlyFireHelper.shouldBlockHit(target, getOwner())) return false;
        return super.canHitEntity(target);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (!level().isClientSide() && !exploded) {
            Entity target = result.getEntity();
            Entity directSource = sourceAircraft != null ? sourceAircraft : this;

            if (magnetic) {
                com.piranport.dungeon.weather.WeatherDamageHandler.hurt(target,
                        damageSources().explosion(directSource, getOwner()), damage, aerialTorpedo);
                magneticDetonate();
            } else {
                com.piranport.dungeon.weather.WeatherDamageHandler.hurt(target,
                        damageSources().thrown(directSource, getOwner()), damage, aerialTorpedo);
                if (target instanceof LivingEntity living) {
                    // 依据：策划决策/战斗/02-Buff系统核心设计.md（进水时长 8 秒 = 160 tick）
                    living.addEffect(new MobEffectInstance(ModMobEffects.FLOODING, 160, 0));
                }
                discard();
            }

            if (target instanceof LivingEntity living) {
                Entity ownerEntity = getOwner();
                if (ownerEntity instanceof LivingEntity lo) {
                    living.setLastHurtByMob(lo);
                } else if (ownerEntity instanceof com.piranport.entity.AircraftEntity ac && ac.getOwner() instanceof LivingEntity lo) {
                    living.setLastHurtByMob(lo);
                }
            }

            notifyOwner(target);
        }
    }

    public void setSourceAircraftName(Component name) { this.sourceAircraftName = name; }

    public void setSourceAircraft(Entity aircraft) { this.sourceAircraft = aircraft; }

    private void notifyOwner(Entity target) {
        Entity owner = getOwner();
        if (!(owner instanceof Player player)) return;
        Component weaponName = sourceAircraftName != null ? sourceAircraftName : getDefaultItem().getDescription();
        String key = target.isAlive() ? "message.piranport.weapon_hit" : "message.piranport.weapon_kill";
        com.piranport.combat.HitNotifier.send(player, Component.translatable(key, weaponName, target.getDisplayName()));
    }

    /**
     * 3D 模型比碰撞箱长得多（雷体 1.25 格，碰撞箱只有 0.5x0.25），
     * 放宽视锥剔除盒，免得雷头雷尾还画面上时整根雷被剔掉。
     */
    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(0.75);
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        BlockState hitState = level().getBlockState(result.getBlockPos());
        if (isPassThroughForTorpedo(hitState)) return;

        // 纯水不是实体碰撞面；waterlogged 实心方块则仍按障碍物处理并爆炸
        if (isPureWater(hitState)) return;

        super.onHitBlock(result);
        if (!level().isClientSide() && !exploded) {
            if (magnetic) {
                magneticDetonate();
            } else {
                explodeCurrentPos();
                discard();
            }
        }
    }

    private static boolean isPassThroughForTorpedo(BlockState state) {
        return state.is(Blocks.KELP) || state.is(Blocks.KELP_PLANT);
    }

    private static boolean isPureWater(BlockState state) {
        return state.getFluidState().is(Fluids.WATER)
                && state.getFluidState().isSource()
                && (!state.hasProperty(BlockStateProperties.WATERLOGGED)
                        || !state.getValue(BlockStateProperties.WATERLOGGED));
    }

    @Override
    protected double getDefaultGravity() { return 0.0; }

    /** 鱼雷免疫爆炸击退，防止多枚鱼雷互相干扰弹道 */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (source.is(DamageTypeTags.IS_EXPLOSION)) return true;
        return super.isInvulnerableTo(source);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide() && wireGuided) {
            Entity owner = getOwner();
            if (owner instanceof ServerPlayer sp) {
                UUID guided = TorpedoGuidanceManager.getGuidedTorpedo(sp.getUUID());
                if (guided != null && guided.equals(getUUID())) {
                    TorpedoGuidanceManager.endGuidance(sp);
                }
            }
        }
        super.remove(reason);
    }

    /** 死亡消息等场景按「航空鱼雷」显示，而不是通用实体名「鱼雷」。 */
    @Override
    public Component getDisplayName() {
        if (aerialTorpedo) return ModItems.AERIAL_TORPEDO.get().getDescription();
        return super.getDisplayName();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Caliber", caliber);
        tag.putFloat("Damage", damage);
        tag.putFloat("TorpedoSpeed", torpedoSpeed);
        tag.putInt("Lifetime", lifetime);
        tag.putFloat("ExplosionRadius", explosionRadius);
        tag.putBoolean("Magnetic", magnetic);
        tag.putBoolean("WireGuided", wireGuided);
        tag.putBoolean("Acoustic", acoustic);
        tag.putBoolean("Oxygen", oxygen);
        tag.putBoolean("AirDrop", airDrop);
        tag.putBoolean("AerialTorpedo", aerialTorpedo);
        tag.putBoolean("SurfaceSeeking", surfaceSeeking);
        if (airDrop) {
            tag.putDouble("AirDropDirX", airDropDirection.x);
            tag.putDouble("AirDropDirZ", airDropDirection.z);
        }
        if (launchPos != null) {
            tag.putDouble("LaunchX", launchPos.x);
            tag.putDouble("LaunchY", launchPos.y);
            tag.putDouble("LaunchZ", launchPos.z);
        }
        if (sourceAircraftName != null) {
            tag.putString("SourceAircraftName",
                    Component.Serializer.toJson(sourceAircraftName, registryAccess()));
        }
        if (lockedTarget != null) {
            tag.putUUID("LockedTargetUUID", lockedTarget.getUUID());
        } else if (lockedTargetUuid != null) {
            tag.putUUID("LockedTargetUUID", lockedTargetUuid);
        }
        tag.putInt("LockDuration", lockDuration);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        caliber = tag.getInt("Caliber");
        damage = tag.getFloat("Damage");
        torpedoSpeed = tag.getFloat("TorpedoSpeed");
        if (torpedoSpeed <= 0) torpedoSpeed = 0.3f;
        lifetime = tag.getInt("Lifetime");
        if (lifetime <= 0) lifetime = ModEquipmentConfig.TORPEDO_DEFAULT_LIFETIME.get();
        explosionRadius = tag.getFloat("ExplosionRadius");
        if (explosionRadius <= 0) explosionRadius = (float) (double) ModEquipmentConfig.TORPEDO_DEFAULT_EXPLOSION_RADIUS.get();
        magnetic = tag.getBoolean("Magnetic");
        wireGuided = tag.getBoolean("WireGuided");
        acoustic = tag.getBoolean("Acoustic");
        oxygen = tag.getBoolean("Oxygen");
        airDrop = tag.getBoolean("AirDrop");
        aerialTorpedo = tag.getBoolean("AerialTorpedo");
        surfaceSeeking = tag.getBoolean("SurfaceSeeking");
        if (airDrop && tag.contains("AirDropDirX")) {
            airDropDirection = new Vec3(tag.getDouble("AirDropDirX"), 0, tag.getDouble("AirDropDirZ"));
        }
        if (tag.contains("LaunchX")) {
            launchPos = new Vec3(tag.getDouble("LaunchX"), tag.getDouble("LaunchY"), tag.getDouble("LaunchZ"));
        }
        if (tag.contains("SourceAircraftName")) {
            try {
                sourceAircraftName = Component.Serializer.fromJson(
                        tag.getString("SourceAircraftName"), registryAccess());
            } catch (Exception e) {
                com.piranport.PiranPort.LOGGER.warn("Failed to deserialize SourceAircraftName: {}", tag.getString("SourceAircraftName"), e);
                sourceAircraftName = null;
            }
        }
        if (tag.hasUUID("LockedTargetUUID")) {
            this.lockedTargetUuid = tag.getUUID("LockedTargetUUID");
        }
        this.lockDuration = tag.getInt("LockDuration");

        // NBT 只在服务端反序列化；把同步字段推进 entityData，随生成包下发给客户端，
        // 否则读档后的鱼雷在客户端仍是默认速度/标志，两边 AI 又会不一致。
        entityData.set(DATA_SPEED, torpedoSpeed);
        entityData.set(DATA_MAGNETIC, magnetic);
        entityData.set(DATA_WIRE_GUIDED, wireGuided);
        entityData.set(DATA_ACOUSTIC, acoustic);
        entityData.set(DATA_OXYGEN, oxygen);
        entityData.set(DATA_AIR_DROP, airDrop);
        entityData.set(DATA_AIR_DROP_DIR_X, (float) airDropDirection.x);
        entityData.set(DATA_AIR_DROP_DIR_Z, (float) airDropDirection.z);
        entityData.set(DATA_AERIAL, aerialTorpedo);
        entityData.set(DATA_SURFACE_SEEKING, surfaceSeeking);
    }
}
