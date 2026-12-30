package com.piranport.entity;

import com.piranport.PiranPort;
import com.piranport.aviation.FireControlManager;
import com.piranport.combat.CombatTargeting;
import com.piranport.combat.FriendlyFireHelper;
import com.piranport.config.ModCommonConfig;
import com.piranport.config.ModProjectilesConfig;
import com.piranport.registry.ModEntityTypes;
import com.piranport.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * 导弹/火箭弹实体
 *
 * 所有速度单位：block/tick。加速度每 tick 累加至 maxSpeed。
 * 玩家可感知行为：
 *   ANTI_SHIP — 0→极速约 59 tick (3.0s)，极速下 100m 命中约 2.1s
 *   ANTI_AIR  — 0→极速约 59 tick (3.0s)，更快截击
 *   ROCKET    — 0→极速约 49 tick (2.5s)，短距直射爆发
 */
public class MissileEntity extends ThrowableItemProjectile {

    public enum MissileType {
        /** 反舰导弹 — 中程制导武器，追踪水面目标，直伤+穿甲 */
        ANTI_SHIP("tooltip.piranportr.missile.type.anti_ship", ChatFormatting.RED),
        /** 防空导弹 — 高速截击，只追踪空中目标(isValidTarget 限制)，爆炸伤害 */
        ANTI_AIR("tooltip.piranportr.missile.type.anti_air", ChatFormatting.AQUA),
        /** 火箭弹 — 无制导直射，短距爆发，爆炸伤害 */
        ROCKET("tooltip.piranportr.missile.type.rocket", ChatFormatting.GOLD);

        public final String translationKey;
        public final ChatFormatting color;

        MissileType(String translationKey, ChatFormatting color) {
            this.translationKey = translationKey;
            this.color = color;
        }

        // 速度曲线原写死在枚举里，策划无法调；现改读终端 global.missile_<型号>.*。
        // 默认值 = 下沉前各型号的写死值（见 ModProjectilesConfig）。
        /** 初速（格/tick）。默认 反舰/火箭 0.04、防空 0.05。 */
        public float initialSpeed() {
            return (float) (double) switch (this) {
                case ANTI_SHIP -> ModProjectilesConfig.MISSILE_ANTI_SHIP_SPEED_INITIAL.get();
                case ANTI_AIR -> ModProjectilesConfig.MISSILE_ANTI_AIR_SPEED_INITIAL.get();
                case ROCKET -> ModProjectilesConfig.MISSILE_ROCKET_SPEED_INITIAL.get();
            };
        }

        /** 每 tick 加速度（格/tick²）。默认 反舰/火箭 0.04、防空 0.05。 */
        public float speedIncrement() {
            return (float) (double) switch (this) {
                case ANTI_SHIP -> ModProjectilesConfig.MISSILE_ANTI_SHIP_SPEED_INCREMENT.get();
                case ANTI_AIR -> ModProjectilesConfig.MISSILE_ANTI_AIR_SPEED_INCREMENT.get();
                case ROCKET -> ModProjectilesConfig.MISSILE_ROCKET_SPEED_INCREMENT.get();
            };
        }

        /** 极速（格/tick）。默认 反舰 2.4、防空 3.0、火箭 2.0。 */
        public float maxSpeed() {
            return (float) (double) switch (this) {
                case ANTI_SHIP -> ModProjectilesConfig.MISSILE_ANTI_SHIP_SPEED_MAX.get();
                case ANTI_AIR -> ModProjectilesConfig.MISSILE_ANTI_AIR_SPEED_MAX.get();
                case ROCKET -> ModProjectilesConfig.MISSILE_ROCKET_SPEED_MAX.get();
            };
        }
    }

    private MissileType missileType = MissileType.ANTI_SHIP;
    private float damage = 20f;
    private float armorPen = 0f;
    private float explosionPower = 2.0f;
    private float currentSpeed;
    /** 显示物品（弹药物品）的注册表键 */
    private String displayItemId = "";
    /** 缓存的已解析显示物品（从 displayItemId 惰性解析） */
    private Item cachedDisplayItem = null;
    /** 制导导弹的缓存追踪目标 */
    private Entity trackedTarget = null;
    /** UUID of the tracked target, used for NBT persistence. */
    private UUID trackedTargetUUID = null;
    /** 为 true 时跳过自动目标搜索，保留手动指定的目标 */
    private boolean manualTarget = false;
    /** 距下次目标搜索的 tick 数（节流） */
    private int targetSearchCooldown = 0;

    private static final String AP_PEN_PATH_PREFIX = "missile_ap/";

    /** 实体类型注册所需 */
    public MissileEntity(EntityType<? extends MissileEntity> type, Level level) {
        super(type, level);
        this.currentSpeed = MissileType.ANTI_SHIP.initialSpeed();
    }

    /** 由 ShipCoreItem 生成；位置、速度和所属者在外部设置 */
    public MissileEntity(Level level, MissileType type, float damage, float armorPen,
                          float explosionPower, String displayItemId) {
        super(ModEntityTypes.MISSILE_ENTITY.get(), level);
        this.missileType = type;
        this.damage = damage;
        this.armorPen = armorPen;
        this.explosionPower = explosionPower;
        this.currentSpeed = type.initialSpeed();
        this.displayItemId = displayItemId;
    }

    /** 手动指定追踪目标，跳过自动搜索逻辑。传 null 仅清目标、恢复自动搜索。 */
    public void setTrackedTarget(Entity target) {
        if (target != null && !isValidTarget(target)) {
            // 防空导弹特殊提示
            if (missileType == MissileType.ANTI_AIR && target.onGround()) {
                com.piranport.debug.PiranPortDebug.event(
                    "防空导弹无法锁定地面目标: {} (onGround=true)",
                    target.getDisplayName().getString());
            }
            // 静默失败，不设置目标（保持向后兼容）
            return;
        }

        this.trackedTarget = target;
        this.trackedTargetUUID = target != null ? target.getUUID() : null;
        this.manualTarget = (target != null);
    }

    @Override
    protected Item getDefaultItem() {
        if (cachedDisplayItem != null) return cachedDisplayItem;
        cachedDisplayItem = resolveDisplayItem();
        return cachedDisplayItem;
    }

    private Item resolveDisplayItem() {
        if (displayItemId != null && !displayItemId.isEmpty()) {
            var rl = ResourceLocation.tryParse(displayItemId);
            if (rl != null) {
                var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(rl);
                if (item.isPresent()) return item.get();
            }
        }
        return ModItems.SY1_MISSILE.get();
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0; // 导弹不受重力影响
    }

    @Override
    public void tick() {
        super.tick();
        if (isRemoved()) return;

        // 超时消失
        if (tickCount > ModProjectilesConfig.MISSILE_LIFETIME_TICKS.get()) {
            if (!level().isClientSide()) discard();
            return;
        }

        if (!level().isClientSide()) {
            // 加速
            currentSpeed = Math.min(currentSpeed + missileType.speedIncrement(), missileType.maxSpeed());

            Vec3 motion = getDeltaMovement();

            if (missileType == MissileType.ROCKET) {
                // 火箭弹：直线飞行，维持速度
                double totalSpeed = motion.length();
                if (totalSpeed > 0.001) {
                    double scale = currentSpeed / totalSpeed;
                    setDeltaMovement(motion.x * scale, motion.y * scale, motion.z * scale);
                }
            } else {
                // 反舰/防空导弹：制导追踪（目标缓存，每5tick重新搜索）
                // Restore target from UUID after chunk reload / server restart
                if (trackedTarget == null && trackedTargetUUID != null
                        && level() instanceof ServerLevel sl) {
                    trackedTarget = sl.getEntity(trackedTargetUUID);
                    if (trackedTarget == null) {
                        trackedTargetUUID = null;
                    }
                }
                // 验证目标有效性（包括防空导弹的空中检查）
                if (trackedTarget != null && !isValidTarget(trackedTarget)) {
                    trackedTarget = null;
                    trackedTargetUUID = null;
                }
                // 手动制导导弹丢失目标后维持直线飞行，不自动重新搜索（与玩家锁定语义一致）
                if (trackedTarget == null && !manualTarget && --targetSearchCooldown <= 0) {
                    trackedTarget = findTarget();
                    targetSearchCooldown = ModProjectilesConfig.MISSILE_SEARCH_INTERVAL.get();
                }
                if (trackedTarget != null) {
                    homeToward(trackedTarget);
                } else {
                    // 无目标：维持方向和速度
                    double totalSpeed = motion.length();
                    if (totalSpeed > 0.001) {
                        double scale = currentSpeed / totalSpeed;
                        setDeltaMovement(motion.x * scale, motion.y * scale, motion.z * scale);
                    }
                }
            }
        }
    }

    /**
     * 验证目标是否符合导弹类型的攻击条件。
     *
     * @param target 待验证的目标实体
     * @return true 如果目标合法，false 否则
     */
    private boolean isValidTarget(Entity target) {
        if (target == null || !target.isAlive() || target.isRemoved()) {
            return false;
        }

        // 排除容器实体（箱子矿车等）
        if (target instanceof net.minecraft.world.Container) {
            return false;
        }

        // 反舰/防空导弹不攻击水下目标
        if ((missileType == MissileType.ANTI_SHIP || missileType == MissileType.ANTI_AIR)
                && target.isUnderWater()) {
            return false;
        }

        // 防空导弹只攻击空中目标（不在地面且不在水中）
        if (missileType == MissileType.ANTI_AIR) {
            // 飞机恒为空中目标：AircraftEntity 不是 LivingEntity，自主飞机也不参与原版重力/onGround 判定
            if (target instanceof AircraftEntity) return true;
            // P1修复: 只检测上升运动，避免将下落中的地面实体误判为空中目标
            return (!target.onGround() && !target.isInWater()) || target.getDeltaMovement().y > 0.1;
        }

        return true;
    }

    /**
     * 寻找目标：优先火控锁定 → 最近敌对生物（防空优先空中单位）
     */
    private Entity findTarget() {
        Entity owner = getOwner();
        if (owner instanceof Player player && level() instanceof ServerLevel serverLevel) {
            // 1. 火控锁定目标
            List<UUID> fcTargets = FireControlManager.getTargets(player.getUUID());
            for (UUID targetUUID : fcTargets) {
                Entity target = serverLevel.getEntity(targetUUID);
                if (target != null && isValidTarget(target)) {
                    return target;
                }
            }
        }

        // 2. 半径32格内最近敌对生物
        double searchRange = ModProjectilesConfig.MISSILE_SEARCH_RANGE.get();
        AABB searchBox = getBoundingBox().inflate(searchRange);
        Entity bestTarget = null;
        double bestDist = Double.MAX_VALUE;

        for (Entity e : level().getEntities(this, searchBox, e -> {
            if (e == getOwner()) return false;
            if (FriendlyFireHelper.shouldBlockHit(e, getOwner())) return false;
            if (e instanceof AircraftEntity) {
                // 敌机不是 LivingEntity/Enemy，必须单独判定。
                // 只有防空导弹自动追飞机；玩家以外owner保持原有 Enemy 口径，不新增对空能力。
                if (missileType != MissileType.ANTI_AIR) return false;
                if (!(getOwner() instanceof Player player)) return false;
                if (!CombatTargeting.isHostileTarget(player, e)) return false;
                return e.isPickable() && isValidTarget(e);
            }
            // Phantom 继承 FlyingMob（非 Monster）— 用 Enemy 接口覆盖所有敌对生物
            if (!(e instanceof Enemy)) return false;
            if (!e.isPickable()) return false;
            return isValidTarget(e);
        })) {
            double dist = distanceTo(e);
            if (dist > searchRange) continue;
            if (dist < bestDist) {
                bestTarget = e;
                bestDist = dist;
            }
        }
        return bestTarget;
    }

    /**
     * 向目标追踪转向，每tick最多转 MAX_TURN_DEG 度。
     */
    private void homeToward(Entity target) {
        Vec3 motion = getDeltaMovement();
        // 统一瞄点：取目标眼睛位置（见 CombatTargeting#aimPoint）。
        Vec3 toTarget = CombatTargeting.aimPoint(target).subtract(position());
        double dist = toTarget.length();
        if (dist < 0.001) return;

        Vec3 targetDir = toTarget.normalize();
        Vec3 currentDir = motion.length() > 0.001 ? motion.normalize() : targetDir;

        double dot = currentDir.dot(targetDir);
        dot = Math.max(-1.0, Math.min(1.0, dot));
        double angleBetween = Math.acos(dot);
        double maxTurnRad = Math.toRadians(ModProjectilesConfig.MISSILE_MAX_TURN_DEG.get());

        Vec3 newDir;
        if (angleBetween <= maxTurnRad) {
            newDir = targetDir;
        } else {
            double t = maxTurnRad / angleBetween;
            newDir = new Vec3(
                    currentDir.x + (targetDir.x - currentDir.x) * t,
                    currentDir.y + (targetDir.y - currentDir.y) * t,
                    currentDir.z + (targetDir.z - currentDir.z) * t
            ).normalize();
        }

        setDeltaMovement(newDir.x * currentSpeed, newDir.y * currentSpeed, newDir.z * currentSpeed);
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (FriendlyFireHelper.shouldBlockHit(target, getOwner())) return false;
        // 与 findTarget 一致：导弹飞行路径上不应被箱子矿车/船等容器实体拦截
        if (target instanceof net.minecraft.world.Container) return false;
        return super.canHitEntity(target);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (!level().isClientSide()) {
            Entity target = result.getEntity();
            // 齐射/多发命中同目标：清无敌帧让每发满伤
            target.invulnerableTime = 0;

            if (missileType == MissileType.ANTI_SHIP) {
                // 反舰导弹：直接伤害 + 穿甲
                if (armorPen > 0 && target instanceof LivingEntity living) {
                    AttributeInstance armorAttr = living.getAttribute(Attributes.ARMOR);
                    // 每次命中用 entity UUID 生成唯一 ID，避免同 tick 多枚导弹命中同一目标时
                    // addTransientModifier 因 ID 重复抛 IllegalArgumentException
                    ResourceLocation apId = ResourceLocation.fromNamespaceAndPath(
                            PiranPort.MOD_ID, AP_PEN_PATH_PREFIX + getUUID());
                    boolean applied = false;
                    if (armorAttr != null) {
                        armorAttr.removeModifier(apId);
                        armorAttr.addTransientModifier(new AttributeModifier(
                                apId, -armorPen,
                                AttributeModifier.Operation.ADD_VALUE));
                        applied = true;
                    }
                    try {
                        living.hurt(damageSources().thrown(this, getOwner()), damage);
                    } finally {
                        if (applied) {
                            armorAttr.removeModifier(apId);
                        }
                    }
                } else {
                    target.hurt(damageSources().thrown(this, getOwner()), damage);
                }
            } else {
                // 防空导弹 / 火箭弹：爆炸
                target.hurt(damageSources().explosion(this, getOwner()), damage);
                Level.ExplosionInteraction interaction = ModCommonConfig.EXPLOSION_BLOCK_DAMAGE.get() && !com.piranport.dungeon.instance.DungeonNodeBoundary.applies(level())
                        ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE;
                level().explode(this, getX(), getY(), getZ(), explosionPower, interaction);
            }

            notifyOwner(target);
            discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (!level().isClientSide()) {
            if (missileType != MissileType.ANTI_SHIP) {
                // 防空导弹 / 火箭弹：碰到方块爆炸
                Level.ExplosionInteraction interaction = ModCommonConfig.EXPLOSION_BLOCK_DAMAGE.get() && !com.piranport.dungeon.instance.DungeonNodeBoundary.applies(level())
                        ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE;
                level().explode(this, getX(), getY(), getZ(), explosionPower, interaction);
            }
            notifyOwnerMiss();
            discard();
        }
    }

    private void notifyOwner(Entity target) {
        Entity owner = getOwner();
        if (!(owner instanceof Player player)) return;
        Component weaponName = getDefaultItem().getDescription();
        String key = target.isAlive() ? "message.piranportr.weapon_hit" : "message.piranportr.weapon_kill";
        com.piranport.combat.HitNotifier.send(player, Component.translatable(key, weaponName, target.getDisplayName()));
    }

    private void notifyOwnerMiss() {
        Entity owner = getOwner();
        if (!(owner instanceof Player player)) return;
        Component weaponName = getDefaultItem().getDescription();
        com.piranport.combat.HitNotifier.send(player, Component.translatable("message.piranportr.weapon_miss", weaponName));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        // 写 name() 以避免枚举重排/新增时旧存档读成错误类型
        tag.putString("MissileType", missileType.name());
        tag.putFloat("MissileDamage", damage);
        tag.putFloat("ArmorPen", armorPen);
        tag.putFloat("ExplosionPower", explosionPower);
        tag.putFloat("CurrentSpeed", currentSpeed);
        tag.putString("DisplayItemId", displayItemId);
        tag.putBoolean("ManualTarget", manualTarget);
        if (trackedTargetUUID != null) {
            tag.putUUID("TrackedTargetUUID", trackedTargetUUID);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        missileType = readMissileType(tag);
        damage = tag.getFloat("MissileDamage");
        armorPen = tag.getFloat("ArmorPen");
        explosionPower = tag.getFloat("ExplosionPower");
        currentSpeed = tag.getFloat("CurrentSpeed");
        if (currentSpeed <= 0) currentSpeed = missileType.initialSpeed();
        displayItemId = tag.getString("DisplayItemId");
        cachedDisplayItem = null;
        manualTarget = tag.getBoolean("ManualTarget");
        if (tag.hasUUID("TrackedTargetUUID")) {
            trackedTargetUUID = tag.getUUID("TrackedTargetUUID");
        }
    }

    private static MissileType readMissileType(CompoundTag tag) {
        // 新存档（字符串 name）
        if (tag.contains("MissileType", net.minecraft.nbt.Tag.TAG_STRING)) {
            String name = tag.getString("MissileType");
            try {
                return MissileType.valueOf(name);
            } catch (IllegalArgumentException ignored) {
                return MissileType.ANTI_SHIP;
            }
        }
        // 旧存档兼容（int ordinal）
        if (tag.contains("MissileType", net.minecraft.nbt.Tag.TAG_ANY_NUMERIC)) {
            int ord = tag.getInt("MissileType");
            MissileType[] vals = MissileType.values();
            if (ord >= 0 && ord < vals.length) return vals[ord];
        }
        return MissileType.ANTI_SHIP;
    }
}
