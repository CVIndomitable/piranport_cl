package com.piranport.dungeon.client;

/** 玩家面朝南时偏航为零，向右转为正。 */
final class DetourBearing {
    private static final String[] DIRECTIONS = {
            "ahead", "ahead_right", "right", "back_right", "behind", "back_left", "left", "ahead_left"
    };

    private DetourBearing() {}

    static String key(double dx, double dz, float yaw) {
        double turn = Math.toDegrees(Math.atan2(-dx, dz)) - yaw;
        int sector = Math.floorMod(Math.round(turn / 45.0), 8);
        return "hud.piranportr.dungeon.detour." + DIRECTIONS[sector];
    }
}
