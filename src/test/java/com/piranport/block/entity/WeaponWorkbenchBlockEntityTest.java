package com.piranport.block.entity;

import com.piranport.crafting.WeaponWorkbenchRecipeRegistry;
import com.piranport.registry.ModBlocks;
import com.piranport.registry.ModItems;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class WeaponWorkbenchBlockEntityTest {
    @BeforeAll
    static void bootstrap() {
        ModRegistryFixture.bootstrap();
    }

    @Test
    void keepsOwnerWhileSelectingCraftingAndCollectingFirstGun() {
        // 只替代在线玩家的菜单查询，配方、扣料、计时和产出均走服务端逻辑。
        var state = ModBlocks.WEAPON_WORKBENCH.get().defaultBlockState();
        var owner = UUID.randomUUID();
        var bench = new WeaponWorkbenchBlockEntity(BlockPos.ZERO, state) {
            boolean open = true;

            @Override
            WeaponWorkbenchBlockEntity openWorkbenchOf(UUID playerId) {
                return open && owner.equals(playerId) ? this : null;
            }

            void tick(int ticks) {
                for (int i = 0; i < ticks; i++) {
                    WeaponWorkbenchBlockEntity.serverTick(null, BlockPos.ZERO, state, this);
                }
            }
        };
        bench.setCurrentUser(owner);
        bench.tick(200);
        assertEquals(owner, bench.getCurrentUser());

        var guns = WeaponWorkbenchRecipeRegistry.getRecipesForTab(0);
        var gun = guns.stream().filter(r -> r.result() == ModItems.SINGLE_SMALL_GUN.get())
                .findFirst().orElseThrow();
        bench.setSelectedRecipe(guns.indexOf(gun));
        var slots = bench.getItemHandler();
        slots.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 6));
        slots.setStackInSlot(2, new ItemStack(Items.COPPER_INGOT, 2));
        slots.setStackInSlot(3, new ItemStack(Items.REDSTONE, 2));
        assertTrue(bench.startCrafting());
        bench.tick(gun.craftingTime() - 1);
        assertTrue(bench.isCrafting());
        assertEquals(6, slots.getStackInSlot(1).getCount());
        bench.tick(201);
        assertFalse(bench.isCrafting());
        assertEquals(owner, bench.getCurrentUser());
        for (int i = 1; i <= 3; i++) assertTrue(slots.getStackInSlot(i).isEmpty());
        var result = slots.extractItem(WeaponWorkbenchBlockEntity.OUTPUT_SLOT, 64, false);
        assertTrue(result.is(ModItems.SINGLE_SMALL_GUN.get()));
        assertEquals(1, result.getCount());
        assertTrue(slots.getStackInSlot(WeaponWorkbenchBlockEntity.OUTPUT_SLOT).isEmpty());

        bench.open = false;
        bench.tick(1);
        assertNull(bench.getCurrentUser());
    }
}
