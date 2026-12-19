package com.piranport.npc.ai;

import com.piranport.config.ModEquipmentConfig;

/** 空气中逐 tick 先位移、再阻尼、最后重力。只求第一条可达的低弹道，不预判目标移动。 */
public final class DeepOceanGunnery {
    private DeepOceanGunnery() {}

    public static double elevation(double horizontal, double height) {
        return solve(horizontal, height, NpcCombatTuning.shellSpeed(),
                ModEquipmentConfig.DEEP_OCEAN_PROJECTILE_GRAVITY.get(), 0,
                ModEquipmentConfig.DEEP_OCEAN_PROJECTILE_LIFETIME_TICKS.get());
    }

    /** 返回瞄准向量所需的 Y 分量；NaN 表示射程外。低阶驱逐另有位移前阻力。 */
    public static double solve(double horizontal, double height, double speed,
                               double gravity, double drag, int lifetime) {
        double reach = 0, drop = 0, step = speed, fall = 0;
        for (int tick = 0; tick < lifetime; tick++) {
            step /= 1 + drag;
            fall /= 1 + drag;
            double y = height + drop + fall;
            double radius = reach + step;
            if (radius * radius >= horizontal * horizontal + y * y) {
                // 在命中 tick 内插值，避免整 tick 取整使炮弹越过目标。
                double lo = 0, hi = 1;
                for (int i = 0; i < 10; i++) {
                    double t = (lo + hi) * 0.5;
                    double h = height + drop + fall * t;
                    double d = reach + step * t;
                    if (d * d >= horizontal * horizontal + h * h) hi = t;
                    else lo = t;
                }
                return height + drop + fall * hi;
            }
            if (fall >= step && y >= radius) break;
            reach = radius;
            drop += fall;
            step *= 0.99F;
            fall = fall * 0.99F + gravity;
        }
        return Double.NaN;
    }
}
