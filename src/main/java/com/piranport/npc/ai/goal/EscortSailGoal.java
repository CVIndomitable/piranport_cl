package com.piranport.npc.ai.goal;

import com.piranport.entity.EscortTransportEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * 护航运输船按航线驶向目标（《副本/12》：3 米/秒 = 0.15 格/tick）。有航线时逐个路径点行进以绕开陆地，
 * 无航线时沿直线驶向目标。
 *
 * <p> 每 tick 直接写水平速度：路径点之间是短直线，写速度比 {@code moveTo} 更可预测。
 */
public class EscortSailGoal extends Goal {

    static final double SAIL_SPEED = 0.15;
    private static final double VERTICAL_GAIN = 0.2;
    private static final double MAX_VERTICAL_SPEED = 0.05;

    private final EscortTransportEntity transport;

    public EscortSailGoal(EscortTransportEntity transport) {
        this.transport = transport;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return transport.getEscortTarget() != null && !transport.getTags().contains("piranport_wait_clear")
                && !transport.getTags().contains("piranport_buoy");
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        transport.setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public void tick() {
        Vec3 target = transport.getEscortTarget();
        if (target == null) return;

        double vx = 0;
        double vz = 0;
        if (!transport.hasArrived()) {
            Vec3 steer = transport.getSteerTarget();
            double dx = steer.x - transport.getX();
            double dz = steer.z - transport.getZ();
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len > 1e-6) {
                vx = dx / len * SAIL_SPEED;
                vz = dz / len * SAIL_SPEED;
            }
        }
        double vy = Math.clamp((target.y - transport.getY()) * VERTICAL_GAIN, -MAX_VERTICAL_SPEED, MAX_VERTICAL_SPEED);
        transport.setDeltaMovement(vx, vy, vz);
        if (vx != 0 || vz != 0) {
            transport.setYRot((float) Math.toDegrees(Math.atan2(-vx, vz)));
            transport.setYHeadRot(transport.getYRot());
        }
    }

    /** 点是否落在箱体的 X/Z 投影内；只看水平面，高度差由垂直速度逐步消除。 */
    public static boolean containsXZ(AABB box, Vec3 point) {
        return point.x >= box.minX && point.x <= box.maxX
                && point.z >= box.minZ && point.z <= box.maxZ;
    }
}
