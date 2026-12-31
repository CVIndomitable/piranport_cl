package com.piranport.dungeon.network;

import com.piranport.registry.ModItems;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class TownScrollUsePayloadTest {
    @BeforeAll
    static void bootstrap() {
        ModRegistryFixture.bootstrap();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void cooldownBelongsToScrollEvenWhenStackBecomesEmpty(int count) {
        var scroll = ModItems.TOWN_SCROLL.get();
        var stack = new ItemStack(scroll, count);
        var cooldowns = new ItemCooldowns();

        TownScrollUsePayload.consumeAfterReturn(stack, cooldowns, 60);

        assertEquals(count - 1, stack.getCount());
        assertTrue(cooldowns.isOnCooldown(scroll));
        assertFalse(cooldowns.isOnCooldown(Items.AIR));
        for (int i = 0; i < 59; i++) cooldowns.tick();
        assertTrue(cooldowns.isOnCooldown(scroll));
        cooldowns.tick();
        assertFalse(cooldowns.isOnCooldown(scroll));
    }
}
