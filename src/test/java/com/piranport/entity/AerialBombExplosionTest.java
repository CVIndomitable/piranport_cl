package com.piranport.entity;

import com.piranport.registry.ModEntityTypes;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("mc-bootstrap")
class AerialBombExplosionTest {
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        ModRegistryFixture.bootstrapModEntities();
    }

    @Test
    void restoresFirstContactRatherThanBombStartOrTargetFeet() {
        var target = new AircraftEntity(ModEntityTypes.AIRCRAFT_ENTITY.get(), null);
        target.setBoundingBox(new AABB(-1, 0, -1, 1, 3, 1));
        var start = new Vec3(0, 6, 0.5);
        var movement = new Vec3(1, -6, 0);
        var impact = AerialBombEntity.impactPoint(new EntityHitResult(target), start, movement);
        assertEquals(0.45, impact.x, 1e-6);
        assertEquals(3.3, impact.y, 1e-6);
        assertEquals(0.5, impact.z, 1e-6);

        var explicit = new Vec3(0.5, 3, 0.5);
        assertEquals(explicit, AerialBombEntity.impactPoint(new EntityHitResult(target, explicit), start, movement));
    }

    @Test
    void handlesEmbeddedStartAndMissingIntersection() {
        var target = new AircraftEntity(ModEntityTypes.AIRCRAFT_ENTITY.get(), null);
        target.setBoundingBox(new AABB(-1, 0, -1, 1, 3, 1));
        var hit = new EntityHitResult(target);
        var inside = new Vec3(0, 2, 0);
        assertEquals(inside, AerialBombEntity.impactPoint(hit, inside, new Vec3(0, -5, 0)));
        assertEquals(hit.getLocation(), AerialBombEntity.impactPoint(hit, new Vec3(0, 6, 0), new Vec3(0, -1, 0)));
    }

    @Test
    void onlyDroppingAircraftIgnoresItsBombEvenWithoutPlayerOwner() {
        var bomber = new AircraftEntity(ModEntityTypes.AIRCRAFT_ENTITY.get(), null);
        var other = new AircraftEntity(ModEntityTypes.AIRCRAFT_ENTITY.get(), null);
        var bomb = new AerialBombEntity(ModEntityTypes.AERIAL_BOMB.get(), null);
        assertFalse(bomber.ignoreExplosion(explosion(bomb)));

        bomb.setSourceAircraft(bomber);
        var blast = explosion(bomb);
        assertTrue(bomber.ignoreExplosion(blast));
        assertFalse(other.ignoreExplosion(blast));
        assertFalse(bomber.ignoreExplosion(explosion(null)));
    }

    // 只测试原版爆炸过滤入口，显式提供伤害源以免构造时访问世界。
    private static Explosion explosion(Entity source) {
        var damage = new DamageSource(Holder.direct(new DamageType("explosion", 0)), source, null);
        return new Explosion(null, source, damage, null, 0, 0, 0, 4, false,
                Explosion.BlockInteraction.KEEP, ParticleTypes.EXPLOSION,
                ParticleTypes.EXPLOSION_EMITTER, SoundEvents.GENERIC_EXPLODE);
    }
}
