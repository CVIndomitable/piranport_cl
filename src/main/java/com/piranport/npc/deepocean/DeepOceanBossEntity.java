package com.piranport.npc.deepocean;

import com.piranport.registry.ModEntityTypes;
import com.piranport.registry.ModItems;
import com.piranport.npc.ai.goal.CannonAttackGoal;
import com.piranport.npc.ai.goal.FleetAlertGoal;
import com.piranport.npc.ai.goal.LargeShipPriorityTargetGoal;
import com.piranport.npc.ai.goal.IdleWanderGoal;
import com.piranport.npc.ai.goal.OrbitTargetGoal;
import com.piranport.npc.ai.goal.FollowLeaderGoal;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 具名深海首领共用行为，具体身份与数值由独立实体类型决定。 */
public class DeepOceanBossEntity extends AbstractDeepOceanEntity {

    public DeepOceanBossEntity(EntityType<? extends DeepOceanBossEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder bossAttributes(double health, double armor) {
        return attributes(health, armor, 0.15, 0.8);
    }

    /** Static fortress bosses retain attacks but have no locomotion or knockback response. */
    public static AttributeSupplier.Builder fortressAttributes(double health, double armor) {
        return attributes(health, armor, 0.0, 1.0);
    }

    private static AttributeSupplier.Builder attributes(double health, double armor,
                                                         double movementSpeed, double knockbackResistance) {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, health)
                .add(Attributes.MOVEMENT_SPEED, movementSpeed)
                .add(Attributes.FOLLOW_RANGE, 128.0)
                .add(Attributes.ATTACK_DAMAGE, 8.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, knockbackResistance)
                .add(Attributes.ARMOR, armor);
    }

    private boolean isStationaryFortress() {
        return getType() == ModEntityTypes.DEEP_OCEAN_SAVOY.get()
                || getType() == ModEntityTypes.DEEP_OCEAN_PACHINA.get();
    }

    @Override
    public void tick() {
        super.tick();
        // Reset residual fluid/collision velocity after normal entity processing. Sinking death remains intact.
        if (isStationaryFortress() && isAlive()) {
            setDeltaMovement(Vec3.ZERO);
        }
    }

    @Override
    protected boolean hasAdvancedAI() {
        return !isStationaryFortress() && super.hasAdvancedAI();
    }

    @Override
    protected void registerGoals() {
        // 普通具名 Boss 跟队/环绕；要塞按策划固定在原地。
        if (!isStationaryFortress()) {
            this.goalSelector.addGoal(1, new FollowLeaderGoal(this, 0.06));
            this.goalSelector.addGoal(1, new OrbitTargetGoal(this, 0.06));
        }
        this.goalSelector.addGoal(2, new CannonAttackGoal(this));
        // 大型船保底防空。
        this.addMinimalAntiAircraftGoal();
        if (!isStationaryFortress()) {
            this.goalSelector.addGoal(5, new IdleWanderGoal(this, 0.4, 32));
        }
        this.goalSelector.addGoal(4, new FleetAlertGoal(this));
        // 《深海/01》§七：航母/战列/旗舰优先锁定大型船；没有大船时回落到最近玩家。
        this.targetSelector.addGoal(0, new LargeShipPriorityTargetGoal(this));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(2, new HurtByTargetGoal(this, AbstractDeepOceanEntity.class));
    }

    /** 环绕距离走 JSON（《深海/01》orbit ≈ follow/2）；JSON 缺失时保留原硬编码值。 */
    @Override
    public double getOrbitDistance() {
        DeepOceanEntityData data = getJsonData();
        return data != null ? data.orbitDistance() : 48.0;
    }
    @Override public float getExplosionPower() { return 4.0f; }
    @Override public int getTrackingIntervalMin() { return 2; }
    @Override public int getTrackingIntervalMax() { return 4; }
    @Override public boolean canUseTorpedoes() { return true; }
    @Override public boolean canLaunchAircraft() { return true; }
    @Override public int getMaxAircraft() { return 6; }
    @Override public int getAircraftLaunchInterval() { return 240; }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        // Boss 击杀掉落高阶资源，精英损管由主线结算发放。
        // MK23 由机密货物合成，不直接掉
        spawnAtLocation(new ItemStack(Items.IRON_INGOT, 5 + random.nextInt(4)));
        spawnAtLocation(new ItemStack(Items.GUNPOWDER, 4 + random.nextInt(3)));
        spawnAtLocation(new ItemStack(ModItems.FUEL.get(), 3 + random.nextInt(3)));
        spawnAtLocation(new ItemStack(ModItems.RAW_ALUMINUM.get(), 4 + random.nextInt(5)));
    }
}
