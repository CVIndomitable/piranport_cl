package com.piranport.menu;

import com.piranport.item.ShipGirlCoreItem;
import com.piranport.npc.shipgirl.ShipGirlRoster;
import com.piranport.registry.ModItems;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class WarehouseMenuTest {
    @BeforeAll static void register() { ModRegistryFixture.bootstrap(); }
    @Test void checkBothDirectionsWithExactDimensionNames() {
        var rules = List.of("piranportr:dungeon,true,false","example:locked,false,default");
        assertTrue(WarehouseMenu.permission("piranportr:dungeon", false, true, rules));
        assertFalse(WarehouseMenu.permission("piranportr:dungeon", true, true, rules));
        assertTrue(WarehouseMenu.permission("other:dungeon", true, true, rules));
        assertFalse(WarehouseMenu.permission("example:locked", false, true, rules));
        assertTrue(WarehouseMenu.permission("example:locked", true, true, rules));
    }

    @Test void coreIdentitySurvivesRoundTripAndDoesNotUseGearQuota() {
        var access = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var first = ShipGirlCoreItem.create(ShipGirlRoster.CHANGCHUN, UUID.randomUUID());
        var restored = ItemStack.parse(access, first.save(access)).orElseThrow();
        assertTrue(ItemStack.matches(first, restored));
        assertFalse(WarehouseMenu.equipment(first));
        assertFalse(WarehouseMenu.equipment(new ItemStack(Items.CHEST)));
        assertFalse(WarehouseMenu.equipment(new ItemStack(ModItems.FUEL.get())));
        assertFalse(WarehouseMenu.equipment(new ItemStack(ModItems.DEPTH_CHARGE.get())));
        assertTrue(WarehouseMenu.equipment(new ItemStack(ModItems.SHOUKAKU_SCYTHE.get())));
    }
}
