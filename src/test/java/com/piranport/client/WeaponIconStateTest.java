package com.piranport.client;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class WeaponIconStateTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
    }

    @Test
    void onlyAnAmmoFailureForTheCurrentWeaponShowsEmpty() {
        var weapon = new ItemStack(Items.CROSSBOW);
        var original = weapon.copy();
        WeaponIconState.renderMaidIcon(weapon, null, () -> assertTrue(WeaponIconState.isLoaded(weapon)));
        WeaponIconState.renderMaidIcon(weapon, Items.CROSSBOW, () -> {
            assertFalse(WeaponIconState.isLoaded(weapon));
            assertEquals(Boolean.FALSE, WeaponIconState.overrideFor(weapon));
        });
        WeaponIconState.renderMaidIcon(weapon, Items.BOW, () -> assertTrue(WeaponIconState.isLoaded(weapon)));
        WeaponIconState.renderMaidIcon(weapon, null, () -> assertTrue(WeaponIconState.isLoaded(weapon)));
        assertNull(WeaponIconState.overrideFor(weapon));
        assertTrue(ItemStack.matches(original, weapon));
    }

    @Test
    void sameItemElsewhereAndFailedNestedDrawDoNotLeakState() {
        var weapon = new ItemStack(Items.BOW);
        var other = weapon.copy();
        WeaponIconState.renderMaidIcon(weapon, null, () -> {
            assertNull(WeaponIconState.overrideFor(other));
            assertThrows(IllegalStateException.class, () ->
                    WeaponIconState.renderMaidIcon(other, Items.BOW, () -> {
                        assertFalse(WeaponIconState.isLoaded(other));
                        throw new IllegalStateException();
                    }));
            assertTrue(WeaponIconState.isLoaded(weapon));
            assertNull(WeaponIconState.overrideFor(other));
        });
        assertNull(WeaponIconState.overrideFor(weapon));
    }
}
