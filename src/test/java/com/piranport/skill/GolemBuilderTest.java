package com.piranport.skill;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class GolemBuilderTest {
    @Test
    void simultaneousPlacementsMatchOnceInTheirOwnDimensionAndTick() {
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        var feet = new BlockPos(15, 63, -2);
        GolemBuilder.remember(Level.OVERWORLD, 42, feet.above(2), first);
        GolemBuilder.remember(Level.OVERWORLD, 42, feet.east().above(2), second);
        assertNull(GolemBuilder.claim(Level.NETHER, 42, feet));
        assertNull(GolemBuilder.claim(Level.OVERWORLD, 43, feet));
        assertEquals(second, GolemBuilder.claim(Level.OVERWORLD, 42, feet.east()));
        assertEquals(first, GolemBuilder.claim(Level.OVERWORLD, 42, feet));
        assertNull(GolemBuilder.claim(Level.OVERWORLD, 42, feet));
    }
}
