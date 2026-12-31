package com.piranport.handler;

/** 玩家和舰装女仆共用的水下上浮速度。 */
public final class WaterBuoyancy {
    private WaterBuoyancy() {}

    public static double riseSpeed(double verticalSpeed, double buoyancy) {
        double maxRiseSpeed = Math.max(0.05, Math.min(0.6, buoyancy));
        return Math.min(maxRiseSpeed, Math.max(verticalSpeed, 0.0) + buoyancy * 0.08);
    }

    /** 女仆在水面下保留少量吃水，避免冲出水面后反复切换重力。 */
    public static double surfaceSpeed(double verticalSpeed, double buoyancy, double depth) {
        double remaining = depth - 0.05;
        if (remaining <= 0) return 0;
        return Math.min(remaining, riseSpeed(verticalSpeed, buoyancy));
    }
}
