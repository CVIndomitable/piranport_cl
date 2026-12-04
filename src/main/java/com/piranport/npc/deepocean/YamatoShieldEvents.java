package com.piranport.npc.deepocean;

import com.piranport.PiranPort;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = PiranPort.MOD_ID)
public final class YamatoShieldEvents {
    private YamatoShieldEvents() {}

    @SubscribeEvent
    public static void intercept(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Projectile shell) || !(shell.level() instanceof ServerLevel level)
                || !DeepOceanYamatoEntity.isCannonRound(shell)) return;
        var start = shell.position();
        var end = start.add(shell.getDeltaMovement());
        DeepOceanYamatoEntity closest = null;
        int blockedSlot = -1;
        double nearest = Double.POSITIVE_INFINITY;
        for (DeepOceanYamatoEntity boss : level.getEntitiesOfClass(DeepOceanYamatoEntity.class,
                new AABB(start, end).inflate(DeepOceanYamatoEntity.SHIELD_RADIUS + 1),
                boss -> boss.shieldMask() != 0 && DungeonNodeBoundary.sameNode(boss, shell))) {
            for (int slot = 0; slot < 3; slot++) {
                double fraction = boss.shieldIntersection(shell, start, end, slot);
                if (fraction >= nearest) continue;
                nearest = fraction;
                closest = boss;
                blockedSlot = slot;
            }
        }
        if (closest == null) return;
        var impact = start.lerp(end, nearest);
        closest.consumeShield(blockedSlot);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, impact.x, impact.y, impact.z, 12, 0.2, 0.25, 0.2, 0.09);
        shell.discard();
        event.setCanceled(true);
    }
}
