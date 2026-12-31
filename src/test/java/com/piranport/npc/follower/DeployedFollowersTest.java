package com.piranport.npc.follower;

import com.piranport.config.ModEquipmentConfig;
import com.piranport.config.TerminalConfigValue;
import com.piranport.item.ShipGirlCoreItem;
import com.piranport.npc.shipgirl.ShipGirlRoster;
import com.piranport.registry.ModDataComponents;
import com.piranport.terminal.TerminalParameters;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class DeployedFollowersTest {
    @BeforeAll static void register() { ModRegistryFixture.bootstrap(); }

    @Test void disabledByDefaultAndAfterReset() {
        try {
            TerminalParameters.apply(Map.of(), 0);
            assertFalse(ModEquipmentConfig.FOLLOWERS_ENABLED.get());
            assertEquals(1, TerminalConfigValue.specs().stream().filter(s -> s.key().equals("global.followers.enabled")
                    && s.group().equals("ship_girl") && s.baseValue().equals("false")).count());
            TerminalParameters.apply(Map.of("global.followers.enabled", "true"), 1);
            assertTrue(ModEquipmentConfig.FOLLOWERS_ENABLED.get());
            TerminalParameters.apply(Map.of(), 2);
            assertFalse(ModEquipmentConfig.FOLLOWERS_ENABLED.get());
        } finally {
            TerminalParameters.clearServer();
        }
    }

    @Test void disabledEntrySkipsTutorialAndOffersWithoutBlockingThePlayer() {
        try {
            TerminalParameters.apply(Map.of(), 0);
            for (String stage : List.of("1-1", "1-2", "1-3", "1-4", "2-1", "hell_4")) {
                assertTrue(FollowerSummonPool.automaticRecruits(stage, 5, false).orElseThrow().isEmpty(), stage);
            }
            TerminalParameters.apply(Map.of("global.followers.enabled", "true"), 1);
            assertEquals(List.of(-12, -5), FollowerSummonPool.automaticRecruits("1-3", 5, false).orElseThrow());
            assertTrue(FollowerSummonPool.automaticRecruits("2-1", 5, false).isEmpty());
            assertTrue(FollowerSummonPool.automaticRecruits("1-3", 5, true).isEmpty());
            assertTrue(FollowerSummonPool.automaticRecruits("1-3", 0, false).orElseThrow().isEmpty());
        } finally {
            TerminalParameters.clearServer();
        }
    }

    @Test void pendingCoreSurvivesFullInventoryAndRestartWithItsOriginalIdentity() {
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var owner = UUID.randomUUID();
        var core = ShipGirlCoreItem.create(ShipGirlRoster.FUBUKI, owner);
        var state = core.get(ModDataComponents.SHIPGIRL_STATE.get()).copyTag();
        var id = state.getUUID("Identity");
        state.putInt("Level", 27);
        state.putDouble("Affection", 42.5);
        state.putBoolean("Oath", true);
        core.set(ModDataComponents.SHIPGIRL_STATE.get(), CustomData.of(state));
        var data = DeployedFollowers.load(new CompoundTag(), registries);
        data.queueReturn(id, owner, core, registries);
        data.deliver((recipient, stack) -> false);
        var loaded = DeployedFollowers.load(data.save(new CompoundTag(), registries), registries);
        assertTrue(loaded.contains(id));
        assertTrue(loaded.owned(owner).isEmpty());
        loaded.deliver((recipient, stack) -> {
            assertEquals(owner, recipient);
            assertTrue(ItemStack.matches(core, ItemStack.parseOptional(registries, stack)));
            return true;
        });
        assertFalse(loaded.contains(id));
        loaded.deliver((recipient, stack) -> fail("重复交付核心"));
    }
}
