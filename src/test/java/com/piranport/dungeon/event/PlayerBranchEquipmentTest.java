package com.piranport.dungeon.event;

import com.piranport.component.LoadedAmmo;
import com.piranport.registry.ModDataComponents;
import com.piranport.registry.ModItems;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class PlayerBranchEquipmentTest {
    @BeforeAll static void setup() { ModRegistryFixture.bootstrap(); }

    @Test void enhancementsSupplyRolesWithoutFollowers() {
        assertEquals(Set.of("声呐", "侦察"), PlayerBranchEquipment.enhancementRoles(
                List.of(new ItemStack(ModItems.STANDARD_SONAR.get()))));
        assertEquals(Set.of("防空", "侦察"), PlayerBranchEquipment.enhancementRoles(
                List.of(new ItemStack(ModItems.AK230.get()), new ItemStack(ModItems.STANDARD_SURFACE_RADAR.get()))));
    }

    @Test void depthChargesRequireAWorkingLauncherAndFullSalvo() {
        var roles = new HashSet<String>();
        var stack = new ItemStack(ModItems.DEPTH_CHARGE_LAUNCHER_IMPROVED.get());
        var ammo = ModDataComponents.LOADED_AMMO.get();
        roles.add("声呐");
        assertFalse(PlayerBranchEquipment.inspectWeapon(roles, stack, true, i -> false, i -> true));
        stack.set(ammo, new LoadedAmmo(1, PlayerBranchEquipment.DEPTH_CHARGE));
        assertFalse(PlayerBranchEquipment.inspectWeapon(roles, stack, true, i -> false, i -> true));
        assertFalse(roles.contains("反潜"));
        stack.set(ammo, new LoadedAmmo(2, PlayerBranchEquipment.DEPTH_CHARGE));
        assertTrue(PlayerBranchEquipment.inspectWeapon(roles, stack, true, i -> false, i -> false));
        assertTrue(roles.contains("反潜"));
        stack.remove(ammo);
        assertTrue(PlayerBranchEquipment.inspectWeapon(roles, stack, true, i -> true, i -> false));
        stack.setDamageValue(stack.getMaxDamage() - 1);
        assertFalse(PlayerBranchEquipment.inspectWeapon(roles, stack, true, i -> true, i -> false));
    }
}
