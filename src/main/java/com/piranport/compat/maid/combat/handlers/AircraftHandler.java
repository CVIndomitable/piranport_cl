package com.piranport.compat.maid.combat.handlers;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.piranport.PiranPort;
import com.piranport.aviation.AircraftLaunchService;
import com.piranport.compat.maid.combat.AmmoConsumer;
import com.piranport.compat.maid.combat.WeaponHandler;
import com.piranport.item.AircraftItem;
import com.piranport.registry.ModItems;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class AircraftHandler implements WeaponHandler {

    @Override
    public boolean handles(Item item) {
        return item instanceof AircraftItem;
    }

    @Override
    public int cooldownTicks(ItemStack stack) {
        return 600;
    }

    @Override
    public boolean hasAmmo(EntityMaid maid, ItemStack stack) {
        return AmmoConsumer.forMaid(maid).available(ModItems.FUEL.get(), 1) > 0;
    }

    @Override
    public boolean fire(EntityMaid maid, LivingEntity target, ItemStack stack) {
        AmmoConsumer supply = AmmoConsumer.forMaid(maid);
        if (supply.available(ModItems.FUEL.get(), 1) == 0) return false;

        Level level = maid.level();
        Vec3 spawn = maid.position().add(0, 2.0, 0);
        try {
            var plane = AircraftLaunchService.createAutonomous(level, spawn, stack, target, null);
            if (plane == null || !level.addFreshEntity(plane)) return false;
            supply.consumeOne(ModItems.FUEL.get());
            return true;
        } catch (Throwable t) {
            PiranPort.LOGGER.warn("[Compat/Maid] Aircraft autonomous launch failed: {}", t.toString());
        }
        return false;
    }
}
