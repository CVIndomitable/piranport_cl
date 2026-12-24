package com.piranport.npc.shipgirl;

import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.entity.AircraftEntity;
import com.piranport.item.RadarItem;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import com.piranport.skill.SkillEnchantments;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

record FollowerRadar(double surface, double air) {
    static FollowerRadar ranges(boolean enabled, int surface, int air, int limit) {
        if (!enabled) return new FollowerRadar(0, 0);
        if (surface == 0 && air == 0) return new FollowerRadar(Math.min(16, limit), Math.min(16, limit));
        return new FollowerRadar(surface > 0 ? Math.min(surface + 16, limit) : 0,
                air > 0 ? Math.min(air + 16, limit) : 0);
    }

    static FollowerRadar scan(ShipGirlEntity girl, ServerLevel level) {
        if (!SkillEnchantments.has(girl, "cold_war_vanguard")) return new FollowerRadar(0, 0);
        int sea = 0;
        int sky = 0;
        for (RadarItem radar : girl.equipment(RadarItem.class).toList()) {
            switch (radar.getTarget()) {
                case SURFACE -> sea = Math.max(sea, radar.getRange());
                case AIR -> sky = Math.max(sky, radar.getRange());
                case SUBMARINE -> { /* 声呐不参与雷达距离计算。 */ }
            }
        }
        int limit = level.getServer().getPlayerList().getSimulationDistance() * 16 - 8;
        var radar = ranges(true, sea, sky, limit);
        // 雷达标记独立于基础索敌与武器射程，近距离虚拟雷达也应产生回波。
        if (radar.surface > 0) {
            for (var enemy : level.getEntitiesOfClass(AbstractDeepOceanEntity.class,
                    girl.getBoundingBox().inflate(radar.surface),
                    e -> e.isAlive() && DungeonNodeBoundary.sameNode(girl, e))) {
                radar.markSurface(girl, enemy);
            }
        }
        if (radar.air > 0) {
            for (var plane : level.getEntitiesOfClass(AircraftEntity.class, girl.getBoundingBox().inflate(radar.air),
                    a -> a.isAlive() && a.isAutonomous() && !a.isFollowerAircraft()
                            && girl.distanceToSqr(a) <= radar.air * radar.air && DungeonNodeBoundary.sameNode(girl, a))) {
                plane.markRadarGlow(10);
            }
        }
        return radar;
    }

    private void markSurface(ShipGirlEntity girl, AbstractDeepOceanEntity enemy) {
        if (surface > 0 && !enemy.isUnderWater() && girl.distanceToSqr(enemy) <= surface * surface) {
            enemy.addEffect(new MobEffectInstance(MobEffects.GLOWING, 10, 0, false, false, false));
        }
    }
}
