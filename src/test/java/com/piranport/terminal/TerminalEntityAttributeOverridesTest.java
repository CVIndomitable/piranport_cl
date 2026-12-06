package com.piranport.terminal;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class TerminalEntityAttributeOverridesTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
    }

    @Test
    void enforcingAndReleasingPreservesOriginalAndExternalModifiers() {
        var health = new AttributeInstance(Attributes.MAX_HEALTH, ignored -> {});
        health.setBaseValue(37);
        health.addTransientModifier(new AttributeModifier(ResourceLocation.parse("example:bonus"), 5,
                AttributeModifier.Operation.ADD_VALUE));
        var owned = new CompoundTag();
        TerminalEntityAttributeOverrides.enforce(owned, "max_health", health, 80);
        assertEquals(85, health.getValue());
        assertEquals(Set.of("max_health"), owned.getAllKeys());
        health.setBaseValue(41);
        TerminalEntityAttributeOverrides.enforce(owned, "max_health", health, 80);
        assertEquals(80, health.getBaseValue());
        TerminalEntityAttributeOverrides.enforce(owned, "max_health", health, 60);

        var reloaded = owned.copy();
        TerminalEntityAttributeOverrides.release(reloaded, "max_health", health);
        assertEquals(37, health.getBaseValue());
        assertEquals(42, health.getValue());
        assertTrue(reloaded.isEmpty());
    }

    @Test
    void releaseKeepsExternalWriteAndOtherActiveField() {
        var health = new AttributeInstance(Attributes.MAX_HEALTH, ignored -> {});
        var armor = new AttributeInstance(Attributes.ARMOR, ignored -> {});
        var owned = new CompoundTag();
        TerminalEntityAttributeOverrides.enforce(owned, "max_health", health, 80);
        TerminalEntityAttributeOverrides.enforce(owned, "armor", armor, 9);
        health.setBaseValue(53);
        TerminalEntityAttributeOverrides.release(owned, "max_health", health);
        assertEquals(53, health.getBaseValue());
        assertEquals(9, armor.getBaseValue());
        assertEquals(Set.of("armor"), owned.getAllKeys());
    }
}
