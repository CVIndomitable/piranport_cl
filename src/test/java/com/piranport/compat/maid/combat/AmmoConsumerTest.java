package com.piranport.compat.maid.combat;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class AmmoConsumerTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
    }

    private final ItemStackHandler maid = new ItemStackHandler(2);
    private final Inventory owner = new Inventory(null);
    private final InvWrapper player = new InvWrapper(owner);
    private final AmmoConsumer supply = new AmmoConsumer(maid, player, item -> false, ItemStack.EMPTY);

    @Test
    void combinesStacksAndOnlyChargesEmittedShots() {
        maid.setStackInSlot(0, new ItemStack(Items.ARROW, 2));
        owner.setItem(0, new ItemStack(Items.ARROW, 1));
        assertTrue(supply.planSalvo(List.of(Items.ARROW, Items.ARROW), 4).isEmpty());
        var shots = supply.planSalvo(List.of(Items.ARROW), 3);
        assertEquals(3, shots.size());
        assertEquals(3, supply.available(Items.ARROW, 5));
        assertTrue(supply.consumeOne(shots.getFirst()));
        assertTrue(supply.consumeOne(shots.get(1)));
        assertTrue(maid.getStackInSlot(0).isEmpty());
        assertEquals(1, owner.getItem(0).getCount());
        assertTrue(supply.consumeOne(shots.getLast()));
        assertTrue(owner.getItem(0).isEmpty());
    }

    @Test
    void recheckingAfterShortageWaitsForAFullSalvoWithoutConsumingIt() {
        var types = List.of(Items.ARROW);
        maid.setStackInSlot(0, new ItemStack(Items.ARROW, 1));
        assertTrue(supply.planSalvo(types, 2).isEmpty());
        owner.setItem(0, new ItemStack(Items.ARROW, 1));
        assertEquals(2, supply.planSalvo(types, 2).size());
        assertEquals(1, maid.getStackInSlot(0).getCount());
        assertEquals(1, owner.getItem(0).getCount());
    }

    @Test
    void offlineOwnerNeedsNoFallback() {
        maid.setStackInSlot(1, new ItemStack(Items.COAL));
        var alone = new AmmoConsumer(maid, null, item -> false, ItemStack.EMPTY);
        assertEquals(List.of(Items.COAL), alone.planSalvo(List.of(Items.COAL), 1));
        assertTrue(alone.consumeOne(Items.COAL));
        assertFalse(alone.consumeOne(Items.COAL));
    }

    @Test
    void mixedRoundsRespectBackpackThenExplicitOffhand() {
        maid.setStackInSlot(0, new ItemStack(Items.ARROW, 2));
        var preferred = new ItemStack(Items.SPECTRAL_ARROW);
        owner.setItem(40, preferred);
        var types = List.of(Items.SPECTRAL_ARROW, Items.ARROW);
        assertEquals(List.of(Items.ARROW, Items.ARROW, Items.SPECTRAL_ARROW), supply.planSalvo(types, 3));
        assertEquals(List.of(Items.ARROW, Items.ARROW, Items.SPECTRAL_ARROW), supply.matching(types::contains, 4));
        var selected = new AmmoConsumer(maid, player, item -> false, preferred);
        assertEquals(types, selected.planSalvo(types, 2));
        assertTrue(selected.consumeOne(Items.SPECTRAL_ARROW));
        assertTrue(owner.getItem(40).isEmpty());
    }

    @Test
    void infiniteAmmoSkipsBothSourcesButDamageControlRequiresPhysicalItems() {
        maid.setStackInSlot(0, new ItemStack(Items.ARROW));
        owner.setItem(0, new ItemStack(Items.ARROW));
        var cache = new AmmoConsumer(maid, player, item -> item == Items.ARROW, ItemStack.EMPTY);
        assertEquals(3, cache.planSalvo(List.of(Items.ARROW), 3).size());
        assertTrue(cache.consumeOne(Items.ARROW));
        assertTrue(cache.consumePhysical(Items.ARROW));
        assertTrue(maid.getStackInSlot(0).isEmpty());
        assertEquals(1, owner.getItem(0).getCount());
        assertTrue(cache.consumePhysical(Items.ARROW));
        assertFalse(cache.consumePhysical(Items.ARROW));
    }
}
