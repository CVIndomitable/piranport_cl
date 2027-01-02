package com.piranport.npc.deepocean;

import com.piranport.aviation.AircraftLaunchService;
import com.piranport.aviation.CarrierLaunchSchedule;
import com.piranport.combat.FriendlyFireHelper;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.entity.AircraftEntity;
import com.piranport.entity.CannonProjectileEntity;
import com.piranport.entity.DeepOceanProjectileEntity;
import com.piranport.entity.TorpedoEntity;
import com.piranport.npc.ai.CarrierTargeting;
import com.piranport.npc.ai.FleetGroup;
import com.piranport.npc.ai.FleetGroupManager;
import com.piranport.npc.ai.ProjectileThreatPredictor;
import com.piranport.npc.ai.goal.AntiAircraftAttackGoal;
import com.piranport.npc.ai.goal.EscortTransportTargetGoal;
import com.piranport.npc.ai.goal.SecondaryBatteryGoal;
import com.piranport.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Base class for all Deep Ocean enemy entities.
 * Provides water-walking, fleet group membership, sinking death animation, and shared attributes.
 *
 * <p>索敌分层：默认最近玩家（各子类的 {@code NearestAttackableTargetGoal}）；
 * 航母/战列/旗舰由 {@code LargeShipPriorityTargetGoal} 优先大型船；驱逐由
 * {@code RandomHarassTargetGoal} 随机骚扰。高级轻巡另有独立对空目标
 * （{@link #getAirTarget()}）与 {@code AntiAircraftAttackGoal}；重巡及以上的大型船
 * 通过 {@link #addMinimalAntiAircraftGoal()} 挂最低档保底防空。</p>
 *
 * <p>护航仇恨（《深海/01》§七）：默认仇恨同副本运输船，见 {@link #attacksEscortTransports()}。</p>
 */
public abstract class AbstractDeepOceanEntity extends Monster {

    // --- Synched Data ---
    private static final EntityDataAccessor<Integer> DATA_FLEET_STATE =
            SynchedEntityData.defineId(AbstractDeepOceanEntity.class, EntityDataSerializers.INT);

    // --- Fleet Group ---
    @Nullable
    private UUID fleetGroupId;

    // --- Death animation ---
    private int sinkingTicks = 0;
    private static final int SINKING_DURATION = 40; // 2 seconds
    private boolean isSinking = false;
    private static final int EVASION_HORIZON_TICKS = 8;
    private static final double EVASION_SCAN_RANGE = 24.0;
    private int jumpCooldown;

    // --- Aircraft launch tracking ---
    @Nullable
    private AbstractDeepOceanEntity aircraftOwner;
    private int currentAircraft = 0;
    @Nullable private final CarrierTargeting.Contacts carrierContacts;

    @Nullable
    public CarrierTargeting.Contacts carrierContacts() { return carrierContacts; }

    // --- Anti-air target ---
    /**
     * 对空目标单独存放：{@link AircraftEntity} 继承自 {@code Entity} 而非
     * {@code LivingEntity}，无法放进原版 {@code Mob.target} 字段。
     * 仅供 {@code AntiAircraftAttackGoal} 在服务端读写，不参与实体同步。
     */
    @Nullable
    private AircraftEntity airTarget;

    protected AbstractDeepOceanEntity(EntityType<? extends AbstractDeepOceanEntity> type, Level level) {
        super(type, level);
        carrierContacts = level instanceof ServerLevel && CarrierTargeting.isCarrier(this)
                && com.piranport.dungeon.instance.DungeonNodeBoundary.applies(level) ? new CarrierTargeting.Contacts() : null;
        applyJsonAttributes();
        // 专职航母、战列及其派生舰共用一个注册入口，避免航战重复挂炮。
        if (level instanceof ServerLevel) {
            var battery = SecondaryBatteryGoal.forShip(this);
            if (battery != null) this.goalSelector.addGoal(2, battery);
        }
        if (attacksEscortTransports()) {
            // 优先级 0 早于子类的玩家索敌（优先级 1），仅在玩家未攻击且不在仇恨范围内时才转向运输船
            this.targetSelector.addGoal(0, new EscortTransportTargetGoal(this));
        }
    }

    /** 护航仇恨：深海敌人默认仇恨同副本运输船；运输船自身返回 false。 */
    protected boolean attacksEscortTransports() {
        return true;
    }

    /** Match crosshair picking to the visible ship rigging, not the tiny humanoid fallback box. */
    @Override
    public float getPickRadius() {
        return 0.85F;
    }

    // --- Attributes ---

    public static AttributeSupplier.Builder createDeepOceanAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 50.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.FOLLOW_RANGE, 32.0)
                .add(Attributes.ATTACK_DAMAGE, 5.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6)
                .add(Attributes.ARMOR, 8.0);
    }

    /**
     * 依据：策划决策/架构/03-数据驱动vs硬编码.md
     * <p>查询本实体的 JSON 数据（若存在）。找不到时回退到子类硬编码默认值。</p>
     */
    protected DeepOceanEntityData getJsonData() {
        if (getType() == null) return null;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(getType());
        if (id == null) return null;
        return DeepOceanDataLoader.get(id);
    }

    // --- JSON 属性应用 ---

    /**
     * 把 JSON 的血量、护甲、航速写入属性基础值（《深海/01》§二数值表）。
     *
     * <p>WHY 放在构造器：副本 difficulty_scale 在 addFreshEntity 之前乘在 MAX_HEALTH 基础值上
     * （NodeBattleField.applyDungeonDifficulty）。若这里晚于它写入，会把缩放覆盖掉。
     * setBaseValue 幂等；读档时 NBT 里的属性基础值会再次覆盖，二者不冲突。
     * 客户端 DATA 为空，这里是空操作，血量由服务端同步。</p>
     */
    private void applyJsonAttributes() {
        DeepOceanEntityData data = getJsonData();
        if (data == null) return;
        if (data.maxHealth() != null) {
            var maxHealth = getAttribute(Attributes.MAX_HEALTH);
            if (maxHealth != null) maxHealth.setBaseValue(data.maxHealth());
        }
        if (data.armor() != null) {
            var armor = getAttribute(Attributes.ARMOR);
            if (armor != null) armor.setBaseValue(data.armor());
        }
        if (data.movementSpeed() != null) {
            var speed = getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) speed.setBaseValue(data.movementSpeed());
        }
        // 构造时 LivingEntity 已按旧上限满血，改了上限后要重新填满。
        setHealth(getMaxHealth());
    }

    /**
     * 把 JSON 的 follow_range 写入本舰索敌属性。
     *
     * <p>依据《深海/01》2026-10-19：索敌距离以
     * {@code data/piranportr/npc/deep_ocean/*.json} 的 {@code follow_range} 为准，
     * 子类 {@code createAttributes()} 的硬编码值只在 JSON 缺失时兜底。</p>
     *
     * <p>使用 {@code setBaseValue} 覆盖基础值，不新增 AttributeModifier，
     * 因此无论生成、读档还是区块重载反复调用都不会叠加。</p>
     */
    private void applyJsonFollowRange() {
        DeepOceanEntityData data = getJsonData();
        if (data == null || data.followRange() == null) return;
        var followRange = getAttribute(Attributes.FOLLOW_RANGE);
        if (followRange != null) {
            followRange.setBaseValue(data.followRange());
        }
    }

    @Override
    public boolean checkSpawnRules(LevelAccessor level, MobSpawnType reason) {
        // 副本复用了海洋群系，禁止环境刷舰，关卡和脚本仍按各自编成出场。
        if (reason == MobSpawnType.NATURAL
                && com.piranport.dungeon.instance.DungeonNodeBoundary.applies(level())) {
            return false;
        }
        return super.checkSpawnRules(level, reason);
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData spawnGroupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
        applyJsonFollowRange();
        if (spawnType == MobSpawnType.SPAWN_EGG) {
            // Entities placed by a player with a spawn egg must remain available
            // after the player walks away.  Mark the entity through the vanilla
            // persistence flag so Mob.checkDespawn() skips distance cleanup, and
            // keep a tag for the custom peaceful/scenario rule and saved identity.
            setPersistenceRequired();
            addTag("piranport_spawn_egg");
        }
        return data;
    }

    // --- Synched Data ---

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_FLEET_STATE, FleetGroup.State.IDLE.ordinal());
    }

    // --- Fleet Group ---

    @Nullable
    public UUID getFleetGroupId() {
        return fleetGroupId;
    }

    public void setFleetGroupId(@Nullable UUID id) {
        this.fleetGroupId = id;
    }

    /**
     * Get fleet state from synched data (for client rendering).
     */
    public FleetGroup.State getFleetState() {
        int ordinal = entityData.get(DATA_FLEET_STATE);
        FleetGroup.State[] states = FleetGroup.State.values();
        return ordinal >= 0 && ordinal < states.length ? states[ordinal] : FleetGroup.State.IDLE;
    }

    /**
     * Set fleet state (server only, syncs to client).
     */
    public void setFleetState(FleetGroup.State state) {
        entityData.set(DATA_FLEET_STATE, state.ordinal());
    }

    @Nullable
    public FleetGroup getFleetGroup() {
        if (fleetGroupId == null || level().isClientSide()) return null;
        FleetGroupManager mgr = FleetGroupManager.get((ServerLevel) level());
        return mgr.getGroup(fleetGroupId);
    }

    /**
     * 判断本实体是否为当前编队领舰。
     */
    public boolean isFleetLeader() {
        FleetGroup group = getFleetGroup();
        return group != null && getUUID().equals(group.getLeaderUuid());
    }

    /**
     * 获取本实体在编队队列中的索引（0 = 领舰）。非编队成员返回 -1。
     */
    public int getFleetMemberIndex() {
        FleetGroup group = getFleetGroup();
        if (group == null) return -1;
        List<UUID> members = group.getMembers();
        for (int i = 0; i < members.size(); i++) {
            if (members.get(i).equals(getUUID())) return i;
        }
        return -1;
    }

    // --- Water Walking ---

    @Override
    public void tick() {
        // Sinking death animation — skip AI and water-walking, but keep baseTick
        if (isSinking) {
            sinkingTicks++;
            if (level().isClientSide()) {
                for (int i = 0; i < 3; i++) {
                    level().addParticle(ParticleTypes.BUBBLE,
                            getX() + (random.nextDouble() - 0.5) * getBbWidth(),
                            getY() + random.nextDouble() * getBbHeight(),
                            getZ() + (random.nextDouble() - 0.5) * getBbWidth(),
                            0, 0.05, 0);
                }
            }
            setDeltaMovement(0, -0.05, 0);
            super.tick();
            if (sinkingTicks >= SINKING_DURATION) {
                isSinking = false;
                remove(RemovalReason.KILLED);
            }
            return;
        }

        // 选敌和放飞都在 super.tick() 中，先观测一次，避免给同一目标每刻重复扫海。
        if (carrierContacts != null && level() instanceof ServerLevel server && isAlive() && !isNoAi()) {
            carrierContacts.update(this, server);
        }
        super.tick();

        if (!level().isClientSide()) {
            // Float on water surface (same pattern as LowTierDestroyerEntity)
            if (isInWater() && !isEyeInFluidType(NeoForgeMod.WATER_TYPE.value())) {
                Vec3 vel = getDeltaMovement();
                if (vel.y < 0) {
                    setDeltaMovement(vel.x, 0.0, vel.z);
                }
                resetFallDistance();
            } else if (isInWater()) {
                // Submerged — float up unless this is a submarine
                if (!canSubmerge()) {
                    Vec3 vel = getDeltaMovement();
                    setDeltaMovement(vel.x, Math.max(vel.y, 0.04), vel.z);
                }
            }

            // Sync fleet state
            if (tickCount % 10 == 0) {
                syncFleetState();
            }

            // 战斗中头顶冒愤怒粒子；节流到每秒一次，服务端生成才能同步给所有客户端
            if (tickCount % 20 == 0 && level() instanceof ServerLevel sl
                    && getFleetState() == FleetGroup.State.COMBAT) {
                sl.sendParticles(ParticleTypes.ANGRY_VILLAGER,
                        getX(), getY() + getBbHeight() + 0.5, getZ(),
                        1, 0, 0.02, 0, 0);
            }

            if (jumpCooldown > 0) jumpCooldown--;
            if (jumpCooldown == 0) tryEvasiveJump();
        }

        // Client splash particles (ship wake)
        if (level().isClientSide() && isAlive() && isInWater() && tickCount % 10 == 0) {
            level().addParticle(ParticleTypes.SPLASH,
                    getX() + (random.nextDouble() - 0.5) * 0.8,
                    getY() + 0.1,
                    getZ() + (random.nextDouble() - 0.5) * 0.8,
                    0, 0.05, 0);
        }
    }

    /**
     * Override in submarine to allow staying underwater.
     */
    protected boolean canSubmerge() {
        return false;
    }

    /** 跳跃规避由舰船配置控制，专属实体可覆写。 */
    protected boolean canDodgeJump() {
        DeepOceanEntityData data = getJsonData();
        return data != null && data.canDodgeJump();
    }

    // 用船体中心判定，避免碰撞箱边缘仍沾水时沿岸爬行。水面整格边界取脚下方块。
    private boolean hasWaterAtKeel(double x, double z) {
        BlockPos feet = BlockPos.containing(x, getY(), z);
        return level().getFluidState(feet).is(FluidTags.WATER)
                || (getY() - feet.getY() < 1.0E-5
                    && level().getFluidState(feet.below()).is(FluidTags.WATER));
    }

    @Override
    public void move(MoverType type, Vec3 movement) {
        boolean afloat = hasWaterAtKeel(getX(), getZ());
        boolean grounded = !afloat && onGround();
        if (!afloat || (movement.horizontalDistanceSqr() > 0
                && !hasWaterAtKeel(getX() + movement.x, getZ() + movement.z))) {
            // 在碰撞和自动上台阶之前截停；离水后仍允许规避跳跃落下和沉没。
            double vy = getDeltaMovement().y;
            setDeltaMovement(0, grounded ? Math.min(0, vy) : vy, 0);
            movement = new Vec3(0, grounded ? Math.min(0, movement.y) : movement.y, 0);
        }
        super.move(type, movement);
    }

    private void tryEvasiveJump() {
        if (!canDodgeJump() || !isAlive() || isSinking || !isInWater() || !hasWaterAtKeel(getX(), getZ())) return;

        AABB scanBox = getBoundingBox().inflate(EVASION_SCAN_RANGE);
        for (Projectile projectile : level().getEntitiesOfClass(Projectile.class, scanBox)) {
            if (!isEvasionProjectile(projectile)) continue;
            Entity owner = projectile.getOwner();
            if (owner == this || FriendlyFireHelper.shouldBlockHit(this, owner)) continue;
            if (!ProjectileThreatPredictor.willIntersect(
                    position(), getDeltaMovement(), getBbWidth(), getBbHeight(),
                    projectile.position(), projectile.getDeltaMovement(), projectile.getBbWidth(),
                    EVASION_HORIZON_TICKS)) continue;

            jumpToEvade();
            return;
        }
    }

    private static boolean isEvasionProjectile(Projectile projectile) {
        return projectile instanceof TorpedoEntity
                || projectile instanceof CannonProjectileEntity
                || projectile instanceof DeepOceanProjectileEntity;
    }

    private void jumpToEvade() {
        double width = getBbWidth();
        double jumpHeight = width <= 1.5 ? 2.0 : width <= 1.8 ? 1.0 : 0.5;
        if (!level().noCollision(this, getBoundingBox().expandTowards(0.0, jumpHeight, 0.0))) return;
        jumpCooldown = width <= 1.5 ? 20 : width <= 1.8 ? 60 : 140;
        double jumpVelocity = Math.sqrt(2.0 * 0.08 * jumpHeight);

        Vec3 movement = getDeltaMovement();
        setDeltaMovement(movement.x, Math.max(movement.y, jumpVelocity), movement.z);
    }

    private void syncFleetState() {
        FleetGroup group = getFleetGroup();
        if (group != null) {
            setFleetState(group.getState());
        }
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!level().isClientSide()) {
            // 读档/命令生成不会走 finalizeSpawn，这里补一次；setBaseValue 幂等。
            applyJsonFollowRange();
            syncFleetState();
        }
    }

    // --- Death with sinking animation ---

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isSinking) return false;
        boolean hurt = super.hurt(source, amount);
        if (!hurt || level().isClientSide()
                || this instanceof DeepOceanSupplyEntity
                || !(source.getEntity() instanceof Player attacker)
                || !attacker.isAlive() || !canAttack(attacker)) {
            return hurt;
        }

        // 炮火命中后立即锁定攻击玩家，让移动 Goal 下一 tick 接敌，并通过 setTarget 通知编队。
        setTarget(attacker);
        return true;
    }

    @Override
    public void die(DamageSource source) {
        if (this.isRemoved()) return;
        if (!level().isClientSide() && !isSinking) {
            isSinking = true;
            sinkingTicks = 0;
            // Remove from fleet group
            if (fleetGroupId != null) {
                FleetGroupManager mgr = FleetGroupManager.get((ServerLevel) level());
                mgr.removeMember(fleetGroupId, getUUID());
                // H14 修复：若本实体正是舰队共享目标的提供者/锁定者，需要清除共享 target
                // 避免舰队其他成员继续攻击一个已经死亡的 UUID（不会自动清理，会卡住）
                FleetGroup group = mgr.getGroup(fleetGroupId);
                if (group != null && getUUID().equals(group.getSharedTargetUuid())) {
                    mgr.clearGroupTarget(fleetGroupId);
                }
            }
            // Still call super to trigger drops/xp
            super.die(source);
        } else {
            super.die(source);
        }
    }

    // --- Combat helpers ---

    /**
     * Called when this entity acquires a target — notify fleet group.
     */
    @Override
    public void setTarget(@Nullable LivingEntity target) {
        LivingEntity prev = getTarget();
        super.setTarget(target);
        if (level().isClientSide() || fleetGroupId == null) return;
        FleetGroupManager mgr = FleetGroupManager.get((ServerLevel) level());
        // Notify fleet group when we first acquire a target
        if (target != null && prev == null) {
            mgr.alertGroup(fleetGroupId, target, getUUID());
        } else if (target == null && prev != null) {
            // If this entity was the group's discoverer, clear the shared target so other members go IDLE
            FleetGroup group = mgr.getGroup(fleetGroupId);
            if (group != null && prev.getUUID().equals(group.getSharedTargetUuid())) {
                mgr.clearGroupTarget(fleetGroupId);
            }
        }
    }

    /**
     * Drop ship-type-specific resources on death.
     */
    /**
     * 《经济/01》迷路的运输舰：只掉 1 个战利品（hentai_trophy），跳过战利品表、
     * 章节钥匙与补给舰原掉落。经验照常。
     */
    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {
        if (getTags().contains(com.piranport.dungeon.instance.NodeBattleField.LOST_TRANSPORT_TAG)) {
            if (shouldDropLoot() && level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT)) {
                spawnAtLocation(new ItemStack(ModItems.HENTAI_TROPHY.get(), 1));
            }
            dropExperience(source.getEntity());
            return;
        }
        super.dropAllDeathLoot(level, source);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        // 战斗单位不掉钥匙（《副本/17》§5）：钥匙只经遗迹宝箱、活动与合成等路径获得

        if (this instanceof DeepOceanSupplyEntity) {
            dropSupplyLoot();
        } else if (this instanceof DeepOceanDestroyerEntity) {
            spawnAtLocation(new ItemStack(Items.IRON_INGOT, 1 + random.nextInt(2)));
            if (random.nextFloat() < 0.25f) {
                spawnAtLocation(new ItemStack(ModItems.RAW_ALUMINUM.get(), 1 + random.nextInt(2)));
            }
            spawnAtLocation(new ItemStack(Items.GUNPOWDER, 1 + random.nextInt(2)));
        } else if (this instanceof DeepOceanLightCruiserEntity) {
            spawnAtLocation(new ItemStack(Items.IRON_INGOT, 2 + random.nextInt(2)));
            spawnAtLocation(new ItemStack(Items.GUNPOWDER, 2 + random.nextInt(2)));
            spawnAtLocation(new ItemStack(ModItems.FUEL.get(), 1));
            if (random.nextFloat() < 0.35f) {
                spawnAtLocation(new ItemStack(ModItems.RAW_ALUMINUM.get(), 1 + random.nextInt(2)));
            }
        } else if (this instanceof DeepOceanHeavyCruiserEntity) {
            spawnAtLocation(new ItemStack(Items.IRON_INGOT, 3 + random.nextInt(2)));
            spawnAtLocation(new ItemStack(Items.GUNPOWDER, 2 + random.nextInt(3)));
            spawnAtLocation(new ItemStack(ModItems.FUEL.get(), 1 + random.nextInt(2)));
            spawnAtLocation(new ItemStack(ModItems.RAW_ALUMINUM.get(), 1 + random.nextInt(3)));
        } else if (this instanceof DeepOceanBattleCruiserEntity) {
            spawnAtLocation(new ItemStack(Items.IRON_INGOT, 4 + random.nextInt(2)));
            spawnAtLocation(new ItemStack(Items.GUNPOWDER, 3 + random.nextInt(2)));
            spawnAtLocation(new ItemStack(ModItems.FUEL.get(), 2));
            spawnAtLocation(new ItemStack(ModItems.RAW_ALUMINUM.get(), 2 + random.nextInt(3)));
        } else if (this instanceof DeepOceanBattleshipEntity) {
            var materials = java.util.List.of(new ItemStack(Items.IRON_INGOT, 4 + random.nextInt(3)),
                    new ItemStack(Items.GUNPOWDER, 3 + random.nextInt(3)),
                    new ItemStack(ModItems.FUEL.get(), 2 + random.nextInt(2)),
                    new ItemStack(ModItems.RAW_ALUMINUM.get(), 3 + random.nextInt(4)));
            if (!(this instanceof DeepOceanFlagshipEntity)
                    || !com.piranport.dungeon.event.ExplorationChest.collect(level, this, materials)) {
                materials.forEach(this::spawnAtLocation);
            }
        } else if (this instanceof DeepOceanLightCarrierEntity) {
            spawnAtLocation(new ItemStack(Items.IRON_INGOT, 3 + random.nextInt(2)));
            spawnAtLocation(new ItemStack(ModItems.FUEL.get(), 3 + random.nextInt(2)));
            spawnAtLocation(new ItemStack(ModItems.FUEL.get(), 2 + random.nextInt(2)));
            spawnAtLocation(new ItemStack(ModItems.RAW_ALUMINUM.get(), 2 + random.nextInt(3)));
        } else if (this instanceof DeepOceanCarrierEntity) {
            spawnAtLocation(new ItemStack(Items.IRON_INGOT, 5 + random.nextInt(3)));
            spawnAtLocation(new ItemStack(ModItems.FUEL.get(), 4 + random.nextInt(2)));
            spawnAtLocation(new ItemStack(ModItems.FUEL.get(), 3 + random.nextInt(3)));
            spawnAtLocation(new ItemStack(ModItems.RAW_ALUMINUM.get(), 4 + random.nextInt(5)));
        } else if (this instanceof DeepOceanSubmarineEntity) {
            spawnAtLocation(new ItemStack(Items.IRON_INGOT, 2 + random.nextInt(2)));
            spawnAtLocation(new ItemStack(ModItems.FUEL.get(), 1 + random.nextInt(2)));
        } else if (this instanceof DeepOceanBossEntity) {
            spawnAtLocation(new ItemStack(Items.IRON_INGOT, 5 + random.nextInt(4)));
            spawnAtLocation(new ItemStack(Items.GUNPOWDER, 4 + random.nextInt(3)));
            spawnAtLocation(new ItemStack(ModItems.FUEL.get(), 3 + random.nextInt(3)));
            spawnAtLocation(new ItemStack(ModItems.RAW_ALUMINUM.get(), 4 + random.nextInt(5)));
        }
    }

    /**
     * Get the orbit distance for this ship type. Override in subclasses.
     * 依据：策划决策/架构/03-数据驱动vs硬编码.md — JSON 配置优先，否则子类硬编码值。
     */
    public double getOrbitDistance() {
        DeepOceanEntityData d = getJsonData();
        return d != null ? d.orbitDistance() : 16.0;
    }

    /**
     * Get the fire interval in ticks. Override in subclasses.
     */
    public int getFireInterval() {
        DeepOceanEntityData d = getJsonData();
        return d != null ? d.fireInterval() : 80;
    }

    /**
     * Get shell damage. Override in subclasses.
     */
    public float getShellDamage() {
        DeepOceanEntityData d = getJsonData();
        return d != null ? d.shellDamage() : 5.0f;
    }

    /**
     * Get explosion power. Override in subclasses.
     */
    public float getExplosionPower() {
        DeepOceanEntityData d = getJsonData();
        return d != null ? d.explosionPower() : 1.5f;
    }

    /**
     * How many shots between tracking rounds (min). Override in subclasses.
     */
    public int getTrackingIntervalMin() {
        DeepOceanEntityData d = getJsonData();
        return d != null ? d.trackingIntervalMin() : 3;
    }

    /**
     * How many shots between tracking rounds (max). Override in subclasses.
     */
    public int getTrackingIntervalMax() {
        DeepOceanEntityData d = getJsonData();
        return d != null ? d.trackingIntervalMax() : 6;
    }

    /**
     * Whether this entity can use torpedoes. Override in subclasses.
     */
    public boolean canUseTorpedoes() {
        DeepOceanEntityData d = getJsonData();
        return d != null && d.canUseTorpedoes();
    }

    /**
     * Whether this entity can launch aircraft. Override in subclasses.
     */
    public boolean canLaunchAircraft() {
        DeepOceanEntityData d = getJsonData();
        return d != null && d.canLaunchAircraft();
    }

    /**
     * 血量是否定稿、不随关卡 difficulty_scale 缩放（《深海/01》§八：大凤、信浓、瑞鹤）。
     * 人数倍率仍生效，它是副本通用规则而不是难度系数。
     */
    public boolean keepsFixedHealth() {
        return false;
    }

    /**
     * Torpedo damage. Override in subclasses.
     */
    public float getTorpedoDamage() {
        DeepOceanEntityData d = getJsonData();
        return d != null ? d.torpedoDamage() : 8.0f;
    }

    /**
     * 深海鱼雷装填下限（《深海/01》§六「×3（最低90秒）」）。
     * WHY 只卡 JSON 分支：JSON 值是策划按舰种定稿的装填表，误配成几秒会把齐射打成连发；
     * 全局终端兜底是调试手感口，不在此强行抬高，否则终端里改了也不生效。
     */
    public static final int TORPEDO_RELOAD_FLOOR_TICKS = 1800;

    /**
     * 本舰鱼雷装填时间（《深海/01》§六）：驱逐 1920、轻/重巡与旗舰 2160、潜艇 2400、雷巡另走 1800。
     * JSON 未配置时退回全局 {@code torpedo_salvo.salvo_cooldown}。
     */
    public int getTorpedoCooldownTicks() {
        DeepOceanEntityData data = getJsonData();
        if (data != null && data.torpedoCooldown() != null) {
            return Math.max(TORPEDO_RELOAD_FLOOR_TICKS, data.torpedoCooldown());
        }
        return com.piranport.npc.ai.NpcCombatTuning.salvoCooldown();
    }

    /**
     * 生成时鱼雷是否已装填（《深海/01》§六）：潜艇已装填，水面舰要等一轮装填。
     */
    public boolean startsWithTorpedoesLoaded() {
        return false;
    }

    /**
     * 鱼雷索敌距离。
     *
     * <p>依据《深海/01》2026-10-19 索敌数值表：鱼雷索敌单独定，高级雷 40 格、
     * 低级雷 18 格，不再复用 {@code follow_range}，也不使用全局
     * {@code torpedo_salvo.range}。JSON 未配置时退回本舰常规索敌距离兜底。</p>
     */
    public double getTorpedoDetectionRange() {
        DeepOceanEntityData data = getJsonData();
        if (data != null && data.torpedoRange() != null) {
            return data.torpedoRange();
        }
        return getAttributeValue(Attributes.FOLLOW_RANGE);
    }

    /**
     * Max aircraft capacity for carriers. Override in subclasses.
     */
    public int getMaxAircraft() {
        DeepOceanEntityData d = getJsonData();
        return d != null ? d.maxAircraft() : 0;
    }

    /**
     * 舰载机起飞间隔（tick）。各舰种覆写（轻母 200 / 航母系 160 / 旗舰 240），
     * 基类默认仍读调试终端 {@code global.npc_carrier.*}。
     */
    public int getAircraftLaunchInterval() {
        return ModEquipmentConfig.NPC_CARRIER_READY_INTERVAL_TICKS.get();
    }

    // --- Anti-air target ---

    @Nullable
    public AircraftEntity getAirTarget() {
        return airTarget;
    }

    public void setAirTarget(@Nullable AircraftEntity airTarget) {
        this.airTarget = airTarget;
    }

    // --- Anti-air fallback ---

    /** 大型船保底防空炮默认值：目前全部防空档里最低的一档（高级轻巡 6/80、防驱 8 或 10/100）。 */
    public static final float MINIMAL_AA_DAMAGE = 4.0f;
    public static final int MINIMAL_AA_FIRE_INTERVAL = 160;

    /**
     * 给大型船挂一档保底防空炮（priority 2，DIRECT 直射，不制导）。
     *
     * <p>WHY：重巡及以上的大型船原先完全没有对空能力，玩家舰载机可以贴着它们无代价输出。
     * 统一补最低档防空，保证“大型船至少有自卫火力”，同时不抢高级轻巡/防驱的专职防空定位。
     * 伤害与间隔仍从 JSON 的 {@code aa_damage}/{@code aa_fire_interval} 读取，便于逐舰微调；
     * 只有整份 JSON 缺失时才退回本方法的默认值。</p>
     *
     * <p>注意：{@code DeepOceanFlagshipEntity} 通过 {@code super.registerGoals()} 已继承战列的
     * 防空 Goal，不要再单独调用本方法，否则两个 Goal 会双倍开火。</p>
     */
    protected void addMinimalAntiAircraftGoal() {
        DeepOceanEntityData data = getJsonData();
        float aaDamage = data != null ? data.aaDamage() : MINIMAL_AA_DAMAGE;
        int aaFireInterval = data != null ? data.aaFireInterval() : MINIMAL_AA_FIRE_INTERVAL;
        // 保底防空只覆盖自卫距离，不跟随 FOLLOW_RANGE（航母/Boss 是 192 格对海索敌距离）。
        this.goalSelector.addGoal(2, new AntiAircraftAttackGoal(
                this, aaDamage, aaFireInterval, false, ModEquipmentConfig.AA_MINIMAL_RANGE.get()));
    }

    // --- Aircraft spawn ---

    /** 保留原有的单架放飞入口。 */
    public void spawnAircraft() {
        trySpawnAircraft();
    }

    public boolean trySpawnAircraft() {
        if (!(level() instanceof ServerLevel sl) || sl.getServer() == null || !isAlive() || isSinking
                || !canLaunchAircraft()) return false;
        // 专职航母的容量和轮转均由持久化机位决定，不能再叠加一个读档即清零的在空计数。
        boolean carrier = CarrierTargeting.isCarrier(this);
        if (!carrier && currentAircraft >= getMaxAircraft()) return false;
        AircraftEntity aircraft = AircraftLaunchService.launchCarrier(this, currentAircraft);
        if (aircraft == null) return false;
        if (!carrier) {
            aircraftOwner = this;
            currentAircraft++;
        }
        return true;
    }

    public boolean hasAircraftInFlight(UUID aircraftId) {
        return CarrierTargeting.isCarrier(this) && new CarrierLaunchSchedule(getPersistentData()).contains(aircraftId);
    }

    /** 按机群身份释放；重复回调和旧飞机迟到的回调不能释放新占位。 */
    public void onAircraftReturned(UUID aircraftId) {
        if (CarrierTargeting.isCarrier(this)) new CarrierLaunchSchedule(getPersistentData()).release(aircraftId);
        else onAircraftReturned();
    }

    /** 航战旗舰等非专职航母保留原回收计数。 */
    public void onAircraftReturned() {
        if (currentAircraft > 0) currentAircraft--;
        aircraftOwner = null;
    }

    // --- Glowing & Persistence ---

    @Override
    public boolean isCurrentlyGlowing() {
        // Let client-side highlight system control glow via setGlowingTag()
        // Only override for submarines: hide glow when submerged (stealth)
        if (canSubmerge() && isEyeInFluidType(NeoForgeMod.WATER_TYPE.value())) {
            return false;
        }
        // Use vanilla glow logic: check hasGlowingTag() set by client highlight system
        return super.isCurrentlyGlowing();
    }

    @Override
    public boolean removeWhenFarAway(double distSq) {
        // Natural ocean spawns must obey the normal mob distance cleanup.  Scenario
        // entities are tagged at their spawn site and intentionally survive an
        // unloaded area (and peaceful difficulty) until the scenario removes them.
        return !isScenarioPersistent();
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return !isScenarioPersistent();
    }

    /**
     * Whether this ship belongs to authored content (dungeon/structure/command)
     * rather than the biome's natural monster population.
     *
     * <p>Tags are used instead of an in-memory flag so the rule survives save and
     * reload, including entities created by older dungeon instances.</p>
     */
    protected boolean isScenarioPersistent() {
        return getTags().contains("piranport_dungeon")
                || getTags().contains("piranport_structure_persistent")
                || getTags().contains("piranport_command_spawn")
                || getTags().contains("piranport_spawn_egg")
                || getTags().stream().anyMatch(tag -> tag.startsWith("dungeon_instance_"));
    }

    // --- Persistence ---

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (fleetGroupId != null) {
            tag.putUUID("FleetGroupId", fleetGroupId);
        }
        tag.putBoolean("Sinking", isSinking);
        tag.putInt("SinkingTicks", sinkingTicks);
        tag.putInt("JumpCooldown", jumpCooldown);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("FleetGroupId")) {
            fleetGroupId = tag.getUUID("FleetGroupId");
        }
        isSinking = tag.getBoolean("Sinking");
        sinkingTicks = tag.getInt("SinkingTicks");
        jumpCooldown = Math.max(0, tag.getInt("JumpCooldown"));
    }

    /**
     * 补给舰货物（《深海/01》§九）：2 次独立抽取，每次按权重抽 1 种货物，允许抽中同种；
     * 燃料 ×4 与航空燃料 ×2 按《舰装/02》并入燃料桶后合计 ×6。补给舰不掉钥匙、蓝图或 Boss 专属装备。
     */
    private void dropSupplyLoot() {
        for (int i = 0; i < 2; i++) {
            int roll = random.nextInt(100);
            if (roll < 30) {
                spawnAtLocation(new ItemStack(Items.IRON_INGOT, 8 + random.nextInt(5)));
            } else if (roll < 55) {
                spawnAtLocation(new ItemStack(Items.COPPER_INGOT, 6 + random.nextInt(5)));
            } else if (roll < 75) {
                spawnAtLocation(new ItemStack(Items.COAL, 6 + random.nextInt(5)));
            } else if (roll < 90) {
                spawnAtLocation(new ItemStack(Items.GUNPOWDER, 4 + random.nextInt(5)));
            } else {
                spawnAtLocation(new ItemStack(ModItems.ALUMINUM_INGOT.get(), 3 + random.nextInt(3)));
            }
        }
        spawnAtLocation(new ItemStack(ModItems.FUEL.get(), 6));
    }
}
