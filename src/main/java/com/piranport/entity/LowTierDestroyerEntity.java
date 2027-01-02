package com.piranport.entity;

import com.piranport.combat.CombatTargeting;
import com.piranport.combat.cannon.CannonAim;
import com.piranport.combat.cannon.fire.CannonFireRequest;
import com.piranport.combat.cannon.fire.CannonFireService;
import com.piranport.combat.cannon.fire.CannonProjectileFactory;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.config.ModProjectilesConfig;
import com.piranport.npc.ai.DeepOceanGunnery;
import com.piranport.npc.ai.NpcCombatTuning;
import com.piranport.npc.ai.ShipMovement;
import com.piranport.registry.ModEntityTypes;
import com.piranport.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import com.piranport.npc.ai.goal.DeepOceanPlayerTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * Low-tier enemy destroyer NPC for the tutorial dungeon.
 * Hostile, orbits at 15 blocks, fires small-caliber HE shells with occasional tracking rounds.
 * Floats on water surface. Shares alert state with nearby destroyers.
 */
public class LowTierDestroyerEntity extends Monster {

    // --- Tuning ---
    // 手感数值改走调试终端（global.low_tier_destroyer.*，见 ModEquipmentConfig）。
    // 弹速/散布复用既有的 global.shell.*（NpcCombatTuning），与其它 NPC 舰船同一份手感来源。

    // --- State ---

    private final DeepOceanGunnery.TargetTrack track = new DeepOceanGunnery.TargetTrack();
    private int fireCooldown = 0;
    private int shotsFired = 0;
    /** Fire a tracking shot when shotsFired reaches this value. */
    private int nextTrackingShotAt;
    /** Current orbit angle around target (radians). */
    private double orbitAngle;

    public LowTierDestroyerEntity(EntityType<? extends LowTierDestroyerEntity> type, Level level) {
        super(type, level);
        this.nextTrackingShotAt = rollTrackingShotThreshold(); // first tracking at shot 2-5
        this.orbitAngle = random.nextDouble() * Math.PI * 2;
    }

    /**
     * 掷出下一发追踪弹的触发阈值（发）。
     * <p>WHY 这样换算：原写死值是 {@code 2 + random.nextInt(4)}，而 {@code nextInt(n)} 的上界不含，
     * 实际取值 2..5。终端参数按「含两端的最小/最大 tick 数」定义为 min=2 / max=5，故内部用
     * {@code min + nextInt(max - min + 1)}；默认值下 = {@code 2 + nextInt(4)}，与改前逐字节等价。
     */
    private int rollTrackingShotThreshold() {
        int min = ModEquipmentConfig.LOW_TIER_DESTROYER_TRACKING_SHOT_MIN.get();
        int max = ModEquipmentConfig.LOW_TIER_DESTROYER_TRACKING_SHOT_MAX.get();
        int span = Math.max(max - min + 1, 1);
        return min + random.nextInt(span);
    }

    // --- Attributes ---

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 16.0)          // 8 hearts — 深海/01 低级驱逐，教学填充单位
                .add(Attributes.MOVEMENT_SPEED, 0.25)      // ~player walk speed
                .add(Attributes.FOLLOW_RANGE, ModEquipmentConfig.LOW_TIER_DESTROYER_DETECTION_RANGE.get())
                .add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5)
                .add(Attributes.ARMOR, 4.0);
    }

    // --- AI ---

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new OrbitAndShootGoal(this));
        this.targetSelector.addGoal(1, new DeepOceanPlayerTargetGoal(this));
        this.targetSelector.addGoal(2, new HurtByTargetGoal(this, LowTierDestroyerEntity.class));
    }

    // --- Tick ---

    @Override
    public void tick() {
        super.tick();

        if (!level().isClientSide()) {
            // Float on water surface
            if (isInWater()) {
                Vec3 vel = getDeltaMovement();
                setDeltaMovement(vel.x, Math.max(vel.y, 0.04), vel.z);
            }

            // Group alert: share target with nearby idle destroyers
            if (getTarget() != null && tickCount % 20 == 0) {
                alertNearbyDestroyers();
            }

            // 走位 Goal 并非每 tick 执行。补齐观测窗口，同一 tick 开火时取过的样本不重复计入。
            LivingEntity target = getTarget();
            if (target != null && target.isAlive()) track.observe(this, target);
            else track.clear();
            if (fireCooldown > 0) fireCooldown--;
        }

        // Client splash particles (ship wake)
        if (level().isClientSide() && tickCount % 10 == 0) {
            level().addParticle(ParticleTypes.SPLASH,
                    getX() + (random.nextDouble() - 0.5) * 0.8,
                    getY() + 0.1,
                    getZ() + (random.nextDouble() - 0.5) * 0.8,
                    0, 0.05, 0);
        }
    }

    // --- Group Alert ---

    private void alertNearbyDestroyers() {
        LivingEntity target = getTarget();
        if (target == null) return;
        AABB alertBox = getBoundingBox().inflate(ModEquipmentConfig.LOW_TIER_DESTROYER_ALERT_RANGE.get());
        List<LowTierDestroyerEntity> nearby = level().getEntitiesOfClass(
                LowTierDestroyerEntity.class, alertBox, d -> d != this && d.getTarget() == null);
        for (LowTierDestroyerEntity d : nearby) {
            d.setTarget(target);
        }
    }

    // --- Firing ---

    private boolean fireAtTarget(LivingEntity target) {
        if (level().isClientSide() || !track.observe(this, target)) return false;
        Vec3 origin = getEyePosition();
        float shellSpeed = NpcCombatTuning.shellSpeed();
        float drag = 0.015f, gravity = 9.8f;
        // 教学驱逐使用玩家炮弹实体，必须按该实体的时间倍率外推，不能套用常规深海弹速曲线。
        int timeScale = Math.clamp(ModProjectilesConfig.CANNON_TIME_SCALE.get(), 1,
                ModProjectilesConfig.MAX_CANNON_TIME_SCALE);
        var shot = DeepOceanGunnery.predict(origin, CombatTargeting.aimPoint(target), track.velocity(),
                shellSpeed, gravity / 196.0, drag, 200, timeScale);
        if (shot == null) return false;

        shotsFired++;
        boolean tracking = (shotsFired >= nextTrackingShotAt);
        if (tracking) {
            nextTrackingShotAt = shotsFired + rollTrackingShotThreshold();
        }

        float shellDamage = (float) (double) ModEquipmentConfig.LOW_TIER_DESTROYER_SHELL_DAMAGE.get();
        float explosionPower = (float) (double) ModEquipmentConfig.LOW_TIER_DESTROYER_EXPLOSION_POWER.get();
        float shellInaccuracy = NpcCombatTuning.shellInaccuracy();
        ItemStack weapon = new ItemStack(ModItems.SINGLE_SMALL_GUN.get());
        ItemStack shellStack = new ItemStack(ModItems.SMALL_HE_SHELL.get());
        CannonFireRequest request = CannonFireService.request(
                level(), this, weapon, shellStack, shellDamage, explosionPower,
                shellSpeed, drag, gravity, shellInaccuracy, shellInaccuracy,
                4, true, false,
                new CannonAim.DirectAim(shot.point()), origin);
        if (!CannonFireService.isValid(request)) return false;
        var shell = CannonProjectileFactory.create(request);
        Vec3 aim = shot.direction();
        shell.shoot(aim.x, aim.y, aim.z, shellSpeed, shellInaccuracy);

        if (tracking) {
            shell.setTracking(target.getId());
        }

        return level().addFreshEntity(shell);
    }

    // --- Rendering / Dungeon behaviour ---

    /** Always show glowing outline so the entity is visible without a custom model. */
    @Override
    public boolean isCurrentlyGlowing() {
        // Respect vanilla glow priority
        if (super.isCurrentlyGlowing()) return true;
        // Dungeon entities always glow by default
        return true;
    }

    /** Do not despawn — dungeon mobs must persist until killed. */
    @Override
    public boolean removeWhenFarAway(double distSq) {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    // --- Persistence ---

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("ShotsFired", shotsFired);
        tag.putInt("NextTrackingShot", nextTrackingShotAt);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        shotsFired = tag.getInt("ShotsFired");
        nextTrackingShotAt = tag.getInt("NextTrackingShot");
        if (nextTrackingShotAt == 0) {
            nextTrackingShotAt = shotsFired + rollTrackingShotThreshold();
        }
    }

    // =====================================================================
    //  AI Goal — Orbit target at the terminal orbit_distance and fire periodically
    // =====================================================================

    private static class OrbitAndShootGoal extends Goal {
        private final LowTierDestroyerEntity mob;

        OrbitAndShootGoal(LowTierDestroyerEntity mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = mob.getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void tick() {
            LivingEntity target = mob.getTarget();
            if (target == null || !target.isAlive()) return;

            mob.getLookControl().setLookAt(target, 30.0f, 30.0f);

            double dist = mob.distanceTo(target);
            Vec3 toTarget = target.position().subtract(mob.position());
            double hDist = toTarget.horizontalDistance();

            double orbitDistance = ModEquipmentConfig.LOW_TIER_DESTROYER_ORBIT_DISTANCE.get();
            double surfaceSpeed = ModEquipmentConfig.LOW_TIER_DESTROYER_SURFACE_SPEED.get();

            Vec3 movement;
            if (hDist > orbitDistance + 3) {
                // Too far — approach
                Vec3 dir = toTarget.normalize();
                movement = new Vec3(dir.x * surfaceSpeed, 0, dir.z * surfaceSpeed);
            } else if (hDist < orbitDistance - 3) {
                // Too close — retreat
                Vec3 dir = toTarget.normalize();
                movement = new Vec3(-dir.x * surfaceSpeed * 0.8, 0, -dir.z * surfaceSpeed * 0.8);
            } else {
                // Orbit
                mob.orbitAngle += ModEquipmentConfig.LOW_TIER_DESTROYER_ORBIT_ANGULAR_SPEED.get();
                double ox = target.getX() + Math.cos(mob.orbitAngle) * orbitDistance;
                double oz = target.getZ() + Math.sin(mob.orbitAngle) * orbitDistance;
                Vec3 toOrbit = new Vec3(ox - mob.getX(), 0, oz - mob.getZ());
                double oDist = toOrbit.horizontalDistance();
                if (oDist > 0.1) {
                    movement = new Vec3(toOrbit.x / oDist * surfaceSpeed, 0,
                            toOrbit.z / oDist * surfaceSpeed);
                } else {
                    movement = Vec3.ZERO;
                }
            }

            ShipMovement.setHorizontalVelocity(mob, movement);

            // Fire when in range and cooldown ready
            if (dist <= ModEquipmentConfig.LOW_TIER_DESTROYER_DETECTION_RANGE.get() && mob.fireCooldown <= 0
                    && mob.fireAtTarget(target)) {
                mob.fireCooldown = ModEquipmentConfig.LOW_TIER_DESTROYER_FIRE_INTERVAL_TICKS.get();
            }
        }
    }
}
