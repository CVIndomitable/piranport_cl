package com.piranport.entity;

import com.piranport.combat.FireApplyHelper;
import com.piranport.config.ModCommonConfig;
import com.piranport.registry.ModEntityTypes;
import com.piranport.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import java.util.UUID;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

public class AerialBombEntity extends ThrowableItemProjectile {

    private float damage = 10f;
    private float explosionPower = 2.5f;
    private boolean exploded = false;
    private Component sourceAircraftName;
    private UUID sourceAircraftUuid;
    /** 投弹位置抖动折算成的等效角度散布标准差（度）。同步给客户端，用于落点圈收缩。 */
    private static final EntityDataAccessor<Float> DISPERSION_DEG =
            SynchedEntityData.defineId(AerialBombEntity.class, EntityDataSerializers.FLOAT);

    /** 实体类型注册所需 */
    public AerialBombEntity(EntityType<? extends AerialBombEntity> type, Level level) {
        super(type, level);
    }

    /** 由 AircraftEntity 生成；位置和速度在构造后由外部设置 */
    public AerialBombEntity(Level level, float damage, float explosionPower) {
        super(ModEntityTypes.AERIAL_BOMB.get(), level);
        this.damage = damage;
        this.explosionPower = explosionPower;
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.AERIAL_BOMB.get();
    }

    private static final int MAX_LIFETIME = 600; // 30 seconds

    /** 同批次先爆的航弹冲击波不能把后面还没落下的弹炸飞，否则弹道被打乱、投弹失去意义。 */
    @Override
    public boolean ignoreExplosion(Explosion explosion) {
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && tickCount > MAX_LIFETIME) discard();
    }

    /**
     * 航弹重力（每 tick 的垂直加速度，格/tick²），强于原版投掷物默认的 0.03，模拟自由落体炸弹。
     *
     * <p>数值来自调试终端参数 {@code global.aerial_bomb.gravity}（默认 0.06），
     * 「实体物理、客户端落点标记、投弹提前量解算」三处共用这一个读取入口：
     * 任何一处单独写死数字都会随调参漂移，导致标记指向与实际弹着点、提前量互相错位。
     */
    public static double gravity() {
        return com.piranport.config.ModProjectilesConfig.AERIAL_BOMB_GRAVITY.get();
    }

    /** 重力强于默认值(0.03)，模拟自由落体炸弹 */
    @Override
    protected double getDefaultGravity() {
        return gravity();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DISPERSION_DEG, 0f);
    }

    public void setDispersionDeg(float degrees) {
        getEntityData().set(DISPERSION_DEG, degrees);
    }

    public float getDispersionDeg() {
        return getEntityData().get(DISPERSION_DEG);
    }

    /** Gravity exposed to the client landing marker prediction. */
    public double getMarkerGravity() {
        return gravity();
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (com.piranport.combat.FriendlyFireHelper.shouldBlockHit(target, getOwner())) return false;
        return super.canHitEntity(target);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (!level().isClientSide() && !exploded) {
            exploded = true;
            Entity target = result.getEntity();
            target.invulnerableTime = 0;

            // Use the aircraft as the direct source if available, otherwise use this bomb
            Entity directSource = this;
            if (sourceAircraftUuid != null && level() instanceof net.minecraft.server.level.ServerLevel sl) {
                Entity aircraft = sl.getEntity(sourceAircraftUuid);
                if (aircraft != null) directSource = aircraft;
            }
            com.piranport.dungeon.weather.WeatherDamageHandler.hurt(target,
                    damageSources().thrown(directSource, getOwner()), damage, true);

            Level.ExplosionInteraction interaction = ModCommonConfig.EXPLOSION_BLOCK_DAMAGE.get() && !com.piranport.dungeon.instance.DungeonNodeBoundary.applies(level())
                    ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE;
            level().explode(this, getX(), getY(), getZ(), explosionPower, interaction);

            // 依据：策划决策/战斗/04-起火Debuff替代原版着火.md（航弹单次判定 r<0.4→+2 / r<0.8→+1 / 否则失败）
            if (target instanceof net.minecraft.world.entity.LivingEntity living) {
                FireApplyHelper.tryApplyFire(living, null, true);
            }

            // 显式设置最后受伤来源，使敌对生物进入仇恨状态
            if (target instanceof net.minecraft.world.entity.LivingEntity living) {
                Entity ownerEntity = getOwner();
                if (ownerEntity instanceof net.minecraft.world.entity.LivingEntity lo) {
                    living.setLastHurtByMob(lo);
                } else if (ownerEntity instanceof AircraftEntity ac && ac.getOwner() instanceof net.minecraft.world.entity.LivingEntity lo) {
                    living.setLastHurtByMob(lo);
                }
            }

            notifyOwner(target);
            discard();
        }
    }

    public void setSourceAircraftName(Component name) {
        this.sourceAircraftName = name;
    }

    public void setSourceAircraft(Entity aircraft) {
        this.sourceAircraftUuid = aircraft.getUUID();
    }

    boolean wasDroppedBy(AircraftEntity aircraft) {
        return aircraft.getUUID().equals(sourceAircraftUuid);
    }

    private void notifyOwner(Entity target) {
        Entity owner = getOwner();
        if (!(owner instanceof Player player)) return;
        Component weaponName = sourceAircraftName != null ? sourceAircraftName : getDefaultItem().getDescription();
        String key = target.isAlive() ? "message.piranportr.weapon_hit" : "message.piranportr.weapon_kill";
        com.piranport.combat.HitNotifier.send(player, Component.translatable(key, weaponName, target.getDisplayName()));
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (!level().isClientSide() && !exploded) {
            exploded = true;
            Level.ExplosionInteraction interaction = ModCommonConfig.EXPLOSION_BLOCK_DAMAGE.get() && !com.piranport.dungeon.instance.DungeonNodeBoundary.applies(level())
                    ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE;
            level().explode(this, getX(), getY(), getZ(), explosionPower, interaction);
            discard();
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("BombDamage", damage);
        tag.putFloat("ExplosionPower", explosionPower);
        if (sourceAircraftName != null) {
            tag.putString("SourceAircraftName",
                    Component.Serializer.toJson(sourceAircraftName, registryAccess()));
        }
        if (sourceAircraftUuid != null) {
            tag.putUUID("SourceAircraftUUID", sourceAircraftUuid);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("BombDamage")) damage = tag.getFloat("BombDamage");
        if (tag.contains("ExplosionPower")) explosionPower = tag.getFloat("ExplosionPower");
        if (tag.contains("SourceAircraftName")) {
            try {
                sourceAircraftName = Component.Serializer.fromJson(
                        tag.getString("SourceAircraftName"), registryAccess());
            } catch (Exception e) {
                com.piranport.PiranPort.LOGGER.warn("Failed to deserialize SourceAircraftName: {}", tag.getString("SourceAircraftName"), e);
                sourceAircraftName = null;
            }
        }
        if (tag.hasUUID("SourceAircraftUUID")) {
            sourceAircraftUuid = tag.getUUID("SourceAircraftUUID");
        }
    }
}
