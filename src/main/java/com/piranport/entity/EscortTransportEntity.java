package com.piranport.entity;

import com.piranport.dungeon.escort.EscortRoute;
import com.piranport.npc.ai.goal.EscortSailGoal;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** 副本护航目标。独立于深海编队，迷路的运输舰另由深海补给舰承担。 */
public final class EscortTransportEntity extends Mob {
    private static final String TAG_ESCORT_X = "EscortX";
    private static final String TAG_ESCORT_Y = "EscortY";
    private static final String TAG_ESCORT_Z = "EscortZ";

    @Nullable
    private Vec3 escortTarget;

    /** 运行时航线，不落盘：重启或区块卸载后由副本侧按 {@link #escortTarget} 重新规划。 */
    @Nullable
    private EscortRoute escortRoute;

    public EscortTransportEntity(EntityType<? extends EscortTransportEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 120.0)
                .add(Attributes.MOVEMENT_SPEED, 0.15)
                .add(Attributes.FOLLOW_RANGE, 32.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8)
                .add(Attributes.ARMOR, 4.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new EscortSailGoal(this));
    }

    @Override
    public boolean canDrownInFluidType(net.neoforged.neoforge.fluids.FluidType type) {
        return type != net.neoforged.neoforge.common.NeoForgeMod.WATER_TYPE.value() && super.canDrownInFluidType(type);
    }

    @Override
    public void travel(Vec3 input) {
        if (escortTarget == null) {
            super.travel(input);
            return;
        }
        // 护航航线指定高度和速度，不叠加原版游泳阻力和重力。
        if (isControlledByLocalInstance()) {
            move(MoverType.SELF, getDeltaMovement());
        }
    }

    public void setEscortTarget(@Nullable Vec3 target) {
        this.escortTarget = target;
    }

    @Nullable
    public Vec3 getEscortTarget() {
        return escortTarget;
    }

    @Nullable
    public EscortRoute getEscortRoute() {
        return escortRoute;
    }

    public void setEscortRoute(@Nullable EscortRoute route) {
        this.escortRoute = route;
    }

    /** 当前应驶向的点：有航线时是下一个路径点，否则直接指向原目标。 */
    @Nullable
    public Vec3 getSteerTarget() {
        if (escortTarget == null) return null;
        return escortRoute != null ? escortRoute.currentWaypoint(getX(), getZ()) : escortTarget;
    }

    /** 航线终点就是抵达判定点：目标可通行时即原目标，否则为最近的可通行点。 */
    public boolean hasArrived() {
        if (escortTarget == null) return false;
        Vec3 arrival = escortRoute != null ? escortRoute.end() : escortTarget;
        return EscortSailGoal.containsXZ(getBoundingBox(), arrival);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (escortTarget != null) {
            if (escortRoute != null) tag.put("EscortRoute", escortRoute.save(escortTarget));
            tag.putDouble(TAG_ESCORT_X, escortTarget.x);
            tag.putDouble(TAG_ESCORT_Y, escortTarget.y);
            tag.putDouble(TAG_ESCORT_Z, escortTarget.z);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains(TAG_ESCORT_X)) {
            escortTarget = new Vec3(tag.getDouble(TAG_ESCORT_X), tag.getDouble(TAG_ESCORT_Y), tag.getDouble(TAG_ESCORT_Z));
            escortRoute = tag.contains("EscortRoute") ? EscortRoute.load(tag.getCompound("EscortRoute"), escortTarget) : null;
        }
    }
}
