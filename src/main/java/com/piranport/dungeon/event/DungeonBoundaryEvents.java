package com.piranport.dungeon.event;

import com.piranport.PiranPort;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = PiranPort.MOD_ID)
public final class DungeonBoundaryEvents {
    private DungeonBoundaryEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void preventBreak(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof Level level && DungeonNodeBoundary.applies(level)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void preventPlacement(net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof Level level && DungeonNodeBoundary.applies(level)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void preventTools(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        if (!DungeonNodeBoundary.applies(event.getLevel())) return;
        var item = event.getItemStack().getItem();
        if (item instanceof net.minecraft.world.item.BlockItem || item instanceof net.minecraft.world.item.BucketItem
                || item instanceof net.minecraft.world.item.FlintAndSteelItem || item instanceof net.minecraft.world.item.FireChargeItem
                || item instanceof net.minecraft.world.item.BoneMealItem || item instanceof net.minecraft.world.item.DiggerItem) {
            event.setUseItem(net.neoforged.neoforge.common.util.TriState.FALSE);
        }
    }

    @SubscribeEvent
    public static void onTeleport(EntityTeleportEvent event) {
        Entity entity = event.getEntity();
        if (DungeonNodeBoundary.applies(entity.level())
                && DungeonNodeBoundary.tile(entity.blockPosition()) != DungeonNodeBoundary.tile(BlockPos.containing(event.getTarget()))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onTargetChange(LivingChangeTargetEvent event) {
        Entity target = event.getNewAboutToBeSetTarget();
        if (target != null && !DungeonNodeBoundary.sameNode(event.getEntity(), target)) {
            event.setNewAboutToBeSetTarget(null);
        }
    }

    @SubscribeEvent
    public static void beforeTick(EntityTickEvent.Pre event) {
        Entity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level) || !DungeonNodeBoundary.applies(level)) return;
        if (entity instanceof Mob mob && mob.getTarget() != null && !DungeonNodeBoundary.sameNode(mob, mob.getTarget())) {
            mob.setTarget(null);
        }
        if (entity instanceof Projectile projectile) {
            if (DungeonNodeBoundary.tile(entity.blockPosition())
                    != DungeonNodeBoundary.tile(BlockPos.containing(entity.position().add(entity.getDeltaMovement())))) {
                projectile.discard();
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent event) {
        Projectile projectile = event.getProjectile();
        if (!DungeonNodeBoundary.applies(projectile.level())) return;
        var hit = event.getRayTraceResult();
        if (DungeonNodeBoundary.tile(projectile.blockPosition()) != DungeonNodeBoundary.tile(BlockPos.containing(hit.getLocation()))
                || (hit instanceof EntityHitResult entityHit && !DungeonNodeBoundary.sameNode(projectile, entityHit.getEntity()))) {
            projectile.discard();
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDamage(LivingIncomingDamageEvent event) {
        Entity source = event.getSource().getDirectEntity();
        if (source != null && !DungeonNodeBoundary.sameNode(source, event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!DungeonNodeBoundary.applies(event.getLevel())) return;
        long tile = DungeonNodeBoundary.tile(BlockPos.containing(event.getExplosion().center()));
        event.getAffectedBlocks().clear();
        event.getAffectedEntities().removeIf(entity -> DungeonNodeBoundary.tile(entity.blockPosition()) != tile);
    }
}
