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
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("mc-bootstrap")
class AerialBombExplosionTest {
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        ModRegistryFixture.bootstrapModEntities();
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
