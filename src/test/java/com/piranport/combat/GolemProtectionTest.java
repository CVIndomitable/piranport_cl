package com.piranport.combat;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class GolemProtectionTest {
    @Test
    void permissionIsLocalToBothPlayerAndGolem() {
        var history = new CompoundTag();
        var player = UUID.randomUUID();
        assertTrue(GolemProtection.protectedFrom(history, player));
        GolemProtection.record(history, player);
        assertFalse(GolemProtection.protectedFrom(history.copy(), player));
        assertTrue(GolemProtection.protectedFrom(history, UUID.randomUUID()));
        assertTrue(GolemProtection.protectedFrom(new CompoundTag(), player));
    }
}
