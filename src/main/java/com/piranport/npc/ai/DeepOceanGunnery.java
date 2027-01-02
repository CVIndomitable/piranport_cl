package com.piranport.npc.ai;

import com.piranport.combat.FireControlPrediction;
import com.piranport.config.ModEquipmentConfig;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** 对海炮开火前按目标匀速运动求第一条可达弹道；不改变离膛后的散布或制导。 */
public final class DeepOceanGunnery {
    private DeepOceanGunnery() {}

    /** 服务端玩家的瞬时速度不一定反映实际走位，和玩家预瞄圈一样采样连续位置。 */
    public static final class TargetTrack {
        private final FireControlPrediction.PositionSampler sampler = new FireControlPrediction.PositionSampler();
        private int targetId;
        private long lastTick;
        private Vec3 lastPosition;

        public boolean observe(Mob ship, LivingEntity target) {
            if (!ship.getSensing().hasLineOfSight(target)) {
                clear();
                return false;
            }
            return observe(target.getId(), ship.level().getGameTime(), target.position());
        }

        boolean observe(int id, long tick, Vec3 position) {
            if (lastPosition != null && targetId == id && tick == lastTick) return sampler.size() >= 2;
            double maxStep = FireControlPrediction.MAX_SAMPLED_SPEED;
            if (lastPosition == null || id != targetId || tick != lastTick + 1
                    || position.distanceToSqr(lastPosition) > maxStep * maxStep) {
                sampler.clear();
            }
            targetId = id;
            lastTick = tick;
            lastPosition = position;
            sampler.push(position);
            return sampler.size() >= 2;
        }

        public void clear() {
            lastPosition = null;
            sampler.clear();
        }

        public Vec3 velocity() {
            return sampler.velocity();
        }
    }

    /** point 是预瞄点的世界坐标，direction 是补偿下坠后传给 shoot 的方向。 */
    public record Shot(Vec3 point, Vec3 direction, double flightTicks) {}

    @Nullable
    public static Shot predict(Vec3 origin, Vec3 targetEye, Vec3 velocity, double speed) {
        return predict(origin, targetEye, velocity, speed,
                ModEquipmentConfig.DEEP_OCEAN_PROJECTILE_GRAVITY.get(), 0,
                ModEquipmentConfig.DEEP_OCEAN_PROJECTILE_LIFETIME_TICKS.get(), 1);
    }

    /** 巡航判断的是当前位置的物理射程，不依赖某一门炮的采样和装填状态。 */
    public static double elevation(double horizontal, double height) {
        return solve(horizontal, height, NpcCombatTuning.shellSpeed(),
                ModEquipmentConfig.DEEP_OCEAN_PROJECTILE_GRAVITY.get(), 0,
                ModEquipmentConfig.DEEP_OCEAN_PROJECTILE_LIFETIME_TICKS.get());
    }

    public static double solve(double horizontal, double height, double speed,
                               double gravity, double drag, int lifetime) {
        Shot shot = predict(Vec3.ZERO, new Vec3(horizontal, height, 0), Vec3.ZERO,
                speed, gravity, drag, lifetime, 1);
        return shot == null ? Double.NaN : shot.direction().y;
    }

    /**
     * 每个物理段先应用额外阻力，再位移、乘原版空气阻尼、扣重力。
     * 弹丸可达球的半径为 reach，球心随重力下移 drop。逐段与移动眼位求交，
     * 定位到段内小数时刻；只有教学驱逐的实弹会把一段分摊到多个游戏 tick。
     */
    @Nullable
    public static Shot predict(Vec3 origin, Vec3 targetEye, Vec3 velocity, double speed,
                               double gravity, double drag, int lifetime, int timeScale) {
        Vec3 delta = targetEye.subtract(origin);
        Vec3 motion = velocity.scale(timeScale);
        if (!Double.isFinite(delta.lengthSqr()) || !Double.isFinite(motion.lengthSqr())
                || delta.lengthSqr() < 1.0e-12 || !(speed > 0) || timeScale < 1) return null;

        double reach = 0, drop = 0, step = speed, fall = 0;
        for (int segment = 0; segment < lifetime; segment++) {
            step /= 1 + drag;
            fall /= 1 + drag;
            double x = delta.x + motion.x * segment;
            double y = delta.y + motion.y * segment + drop;
            double z = delta.z + motion.z * segment;
            double dy = motion.y + fall;
            if (y > reach && dy >= step) break;

            // |相对位置 + 相对位移·t|² = (reach + step·t)²，整理成 a·t² + 2b·t + c = 0。
            double a = motion.x * motion.x + dy * dy + motion.z * motion.z - step * step;
            double b = x * motion.x + y * dy + z * motion.z - reach * step;
            double c = x * x + y * y + z * z - reach * reach;
            double discriminant = b * b - a * c;
            if (discriminant >= 0) {
                // 首个正根写成 c / (√Δ - b)，也适用于 a = 0，且不能越过本段末尾。
                double divisor = Math.sqrt(discriminant) - b;
                if (divisor > 0 && divisor >= c) {
                    double t = Math.max(0, c / divisor);
                    double ticks = (segment + t) * timeScale;
                    Vec3 point = targetEye.add(velocity.scale(ticks));
                    Vec3 direction = point.subtract(origin).add(0, drop + fall * t, 0);
                    return new Shot(point, direction, ticks);
                }
            }
            reach += step;
            drop += fall;
            step *= 0.99F;
            fall = fall * 0.99F + gravity;
        }
        return null;
    }
}
