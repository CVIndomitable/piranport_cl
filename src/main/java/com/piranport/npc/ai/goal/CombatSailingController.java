package com.piranport.npc.ai.goal;

import com.piranport.npc.ai.DeepOceanMovementPhysics;
import com.piranport.npc.ai.DeepOceanGunnery;
import com.piranport.npc.deepocean.DeepOceanBossEntity;
import com.piranport.npc.deepocean.DeepOceanBattleshipEntity;
import com.piranport.npc.ai.ShipMovement;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static com.piranport.npc.ai.ShipMovement.yawToward;

/** Shared heading-based movement for solo ships, fleet leaders, and fleet followers. */
final class CombatSailingController {
    private static final double TURN_RATE_PER_SPEED = 12.0;
    private static final int FORMATION_LOOKAHEAD_TICKS = 30;

    private final AbstractDeepOceanEntity ship;
    private final double surfaceSpeed;

    private LivingEntity currentTarget;
    private int cruiseSide = 1;
    private int correctionTicks;
    private float courseCorrection;

    CombatSailingController(AbstractDeepOceanEntity ship, double surfaceSpeed) {
        this.ship = ship;
        this.surfaceSpeed = surfaceSpeed;
    }

    void reset() {
        currentTarget = null;
        correctionTicks = 0;
        courseCorrection = 0.0F;
    }

    void brake() {
        DeepOceanMovementPhysics.steer(ship, Vec3.ZERO);
    }

    void sailInCombat(LivingEntity target) {
        selectCruiseSideFor(target);

        Vec3 toTarget = target.position().subtract(ship.position());
        double horizontalDistance = toTarget.horizontalDistance();
        double orbitDistance = ship.getOrbitDistance();
        float desiredYaw;

        // 大型炮舰的巡航带可能在弹道极限之外；航母仍按航空交战距离巡航。
        boolean closeForGuns = (ship instanceof DeepOceanBossEntity || ship instanceof DeepOceanBattleshipEntity)
                && !Double.isFinite(DeepOceanGunnery.elevation(horizontalDistance, target.getEyeY() - ship.getEyeY() + 0.1));
        if (closeForGuns || orbitDistance <= 0.0 || horizontalDistance > orbitDistance * 1.2) {
            desiredYaw = yawToward(toTarget.x, toTarget.z);
        } else if (horizontalDistance < orbitDistance * 0.7) {
            Vec3 awayFromTarget = ship.position().subtract(target.position());
            desiredYaw = yawToward(awayFromTarget.x, awayFromTarget.z);
        } else {
            updateCourseCorrection(orbitDistance);
            double radialX = ship.getX() - target.getX();
            double radialZ = ship.getZ() - target.getZ();
            double tangentX = -radialZ * cruiseSide;
            double tangentZ = radialX * cruiseSide;
            desiredYaw = yawToward(tangentX, tangentZ) + courseCorrection;
        }

        faceTarget(target);
        sailOnHeading(avoidSolidBlocks(desiredYaw), surfaceSpeed);
    }

    void sailToward(Vec3 destination) {
        Vec3 toDestination = destination.subtract(ship.position());
        double horizontalDistance = toDestination.horizontalDistance();
        if (horizontalDistance < 0.5) {
            brake();
            return;
        }

        float desiredYaw = yawToward(toDestination.x, toDestination.z);
        sailOnHeading(avoidSolidBlocks(desiredYaw), surfaceSpeed);
    }

    void matchLeader(AbstractDeepOceanEntity leader) {
        // 从前方归队时僚舰还在减速，提前套用领舰朝向会让它倒着滑行。
        DeepOceanMovementPhysics.steer(ship, leader.getDeltaMovement());
        ShipMovement.faceMovement(ship);
    }

    static Vec3 formationDestination(AbstractDeepOceanEntity leader, Vec3 offset) {
        Vec3 horizontalVelocity = leader.getDeltaMovement().multiply(1.0, 0.0, 1.0);
        return leader.position().add(offset).add(horizontalVelocity.scale(FORMATION_LOOKAHEAD_TICKS));
    }

    private void selectCruiseSideFor(LivingEntity target) {
        if (target == currentTarget) return;
        currentTarget = target;
        cruiseSide = ship.getRandom().nextBoolean() ? 1 : -1;
        correctionTicks = 0;
        courseCorrection = 0.0F;
    }

    private void updateCourseCorrection(double orbitDistance) {
        if (correctionTicks > 0) {
            correctionTicks--;
            return;
        }

        int intervalMin;
        int intervalMax;
        int maximumCorrection;
        if (orbitDistance <= 16.0) {
            intervalMin = 60;
            intervalMax = 80;
            maximumCorrection = 30;
        } else if (orbitDistance <= 24.0) {
            intervalMin = 100;
            intervalMax = 160;
            maximumCorrection = 25;
        } else {
            intervalMin = 160;
            intervalMax = 240;
            maximumCorrection = 15;
        }

        courseCorrection = (ship.getRandom().nextFloat() * 2.0F - 1.0F) * maximumCorrection;
        correctionTicks = intervalMin + ship.getRandom().nextInt(intervalMax - intervalMin + 1);
    }

    private float avoidSolidBlocks(float desiredYaw) {
        if (!hasSolidBlockAhead(desiredYaw)) return desiredYaw;
        return Mth.wrapDegrees(desiredYaw + cruiseSide * 35.0F);
    }

    private boolean hasSolidBlockAhead(float yaw) {
        float radians = yaw * Mth.DEG_TO_RAD;
        double directionX = -Mth.sin(radians);
        double directionZ = Mth.cos(radians);
        double lookAhead = Math.max(2.0, ship.getBbWidth() + 1.0);
        BlockPos feet = BlockPos.containing(
                ship.getX() + directionX * lookAhead,
                ship.getY() + 0.5,
                ship.getZ() + directionZ * lookAhead);
        BlockPos head = feet.above();
        return hasCollision(feet) || hasCollision(head);
    }

    private boolean hasCollision(BlockPos pos) {
        return !ship.level().getBlockState(pos).getCollisionShape(ship.level(), pos).isEmpty();
    }

    private void faceTarget(LivingEntity target) {
        Vec3 toTarget = target.position().subtract(ship.position());
        if (toTarget.horizontalDistanceSqr() > 1.0E-6) {
            ship.setYHeadRot(yawToward(toTarget.x, toTarget.z));
        }
    }

    private void sailOnHeading(float desiredYaw, double speed) {
        float maxTurn = (float) Math.max(0.6, speed * TURN_RATE_PER_SPEED);
        float yaw = Mth.approachDegrees(ship.getYRot(), desiredYaw, maxTurn);
        ship.setYRot(yaw);
        ship.setYBodyRot(yaw);

        float radians = yaw * Mth.DEG_TO_RAD;
        DeepOceanMovementPhysics.steer(ship,
                new Vec3(-Mth.sin(radians) * speed, 0, Mth.cos(radians) * speed));
    }
}
