package com.piranport.item;

import com.piranport.registry.ModItems;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

import java.util.function.Predicate;

/** 核心与随行舰娘共用的单次加注结果。余物按每件输入计算。 */
public record ShipFuel(int points, int count, ItemStack remainder) {
    private static final TagKey<Fluid> FUELS = TagKey.create(Registries.FLUID,
            ResourceLocation.fromNamespaceAndPath("piranportr", "ship_fuels"));
    private static final int MB_PER_POINT = 100;
    private static final int TICKS_PER_POINT = 200;
    private static final ShipFuel BLOCKED = new ShipFuel(0, 0, ItemStack.EMPTY);

    /** 非燃料返回 null，已识别但装不下时返回零点，避免继续按其他用途处理。 */
    public static ShipFuel plan(ItemStack input, int space) {
        if (input.isEmpty()) return null;
        if (input.is(ModItems.FUEL.get())) {
            int count = Math.min(input.getCount(), Math.max(space, 0) / 10);
            return new ShipFuel(count * 10, count, ItemStack.EMPTY);
        }
        if (input.is(Items.LAVA_BUCKET)) {
            return space >= 100 ? new ShipFuel(100, 1, new ItemStack(Items.BUCKET)) : BLOCKED;
        }
        // 在单件副本上抽取，失败时原物品及其数据组件保持不变。
        var handler = input.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        if (handler != null) {
            for (int tank = 0; tank < handler.getTanks(); tank++) {
                FluidStack fluid = handler.getFluidInTank(tank);
                if (!fluid.isEmpty() && fluid.is(FUELS)) return drain(handler, fluid, space);
            }
        }
        int ticks = input.getBurnTime(RecipeType.SMELTING);
        if (ticks <= 0) return null;
        return furnace(input, ticks, space);
    }

    /** 合成只接受标签内的整桶流体，不能用普通熔炉燃料替代。 */
    public static ShipFuel packageBucket(ItemStack input) {
        var handler = input.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        if (handler == null) return BLOCKED;
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            FluidStack fluid = handler.getFluidInTank(tank);
            if (fluid.getAmount() >= 1000 && fluid.is(FUELS)) return drain(handler, fluid, 10);
        }
        return BLOCKED;
    }

    static ShipFuel drain(IFluidHandlerItem handler, FluidStack fluid, int space) {
        int points = Math.min(space, fluid.getAmount() / MB_PER_POINT);
        if (points <= 0) return BLOCKED;
        FluidStack request = fluid.copyWithAmount(points * MB_PER_POINT);
        FluidStack drained = handler.drain(request, FluidAction.EXECUTE);
        if (!FluidStack.matches(request, drained)) return BLOCKED;
        return new ShipFuel(points, 1, handler.getContainer());
    }

    static ShipFuel furnace(ItemStack input, int ticks, int space) {
        // 整组取整，只消耗达到这些点数所需的最少件数。
        int count = 0;
        int gained = 0;
        for (int i = 1; i <= input.getCount(); i++) {
            long next = (long) i * ticks / TICKS_PER_POINT;
            if (next > space) break;
            if (next > gained) {
                gained = (int) next;
                count = i;
            }
        }
        return count == 0 ? BLOCKED : new ShipFuel(gained, count, input.copyWithCount(1).getCraftingRemainingItem());
    }

    public boolean consume(ItemStack input, Player player, Predicate<ItemStack> replace) {
        if (count == 0) return false;
        int returns = remainder.isEmpty() ? 0 : count;
        if (returns > 0 && input.getCount() == count) {
            if (!replace.test(remainder.copy())) return false;
            returns--;
        } else {
            input.shrink(count);
        }
        if (!player.level().isClientSide()) {
            for (int i = 0; i < returns; i++) player.getInventory().placeItemBackInInventory(remainder.copy());
        }
        return true;
    }
}
