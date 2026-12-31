package com.piranport.compat.maid.combat;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.piranport.PiranPort;
import com.piranport.compat.maid.combat.handlers.AircraftHandler;
import com.piranport.compat.maid.combat.handlers.CannonHandler;
import com.piranport.compat.maid.combat.handlers.DepthChargeHandler;
import com.piranport.compat.maid.combat.handlers.FlareHandler;
import com.piranport.compat.maid.combat.handlers.GungnirHandler;
import com.piranport.compat.maid.combat.handlers.MissileHandler;
import com.piranport.compat.maid.combat.handlers.RailgunHandler;
import com.piranport.compat.maid.combat.handlers.SmokeCandleHandler;
import com.piranport.compat.maid.combat.handlers.TorpedoHandler;
import com.piranport.component.WeaponCooldown;
import com.piranport.registry.ModAttachmentTypes;
import com.piranport.registry.ModDataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public final class MaidWeaponFirer {
    private static final List<WeaponHandler> HANDLERS = List.of(
            new CannonHandler(),
            new TorpedoHandler(),
            new MissileHandler(),
            new DepthChargeHandler(),
            new GungnirHandler(),
            new RailgunHandler(),
            new FlareHandler(),
            new SmokeCandleHandler(),
            new AircraftHandler()
    );

    private MaidWeaponFirer() {}

    public static WeaponHandler findHandler(ItemStack stack) {
        if (stack.isEmpty()) return null;
        for (WeaponHandler h : HANDLERS) {
            if (h.handles(stack.getItem())) return h;
        }
        return null;
    }

    public static boolean isSupported(ItemStack stack) {
        return findHandler(stack) != null;
    }

    public static boolean isOffensiveWeapon(ItemStack stack) {
        WeaponHandler h = findHandler(stack);
        return h != null && h.isOffensive();
    }

    public static void fire(EntityMaid maid, LivingEntity target) {
        if (maid.level().isClientSide) return;
        ItemStack stack = maid.getMainHandItem();
        WeaponHandler h = findHandler(stack);
        if (h == null) return;
        long now = maid.level().getGameTime();
        WeaponCooldown cd = stack.get(ModDataComponents.WEAPON_COOLDOWN.get());
        if (cd != null && cd.isOnCooldown(now)) return;
        if (!h.canFireAtTarget(maid, target, stack)) return;
        // 冷却、无效目标和发射失败都不能推断缺弹。只记录实际取弹检查的结果。
        var key = ModAttachmentTypes.MAID_EMPTY_WEAPON.get();
        if (!h.hasAmmo(maid, stack)) {
            if (maid.getExistingDataOrNull(key) != stack.getItem()) maid.setData(key, stack.getItem());
            return;
        }
        if (maid.hasData(key)) maid.removeData(key);
        boolean fired = false;
        boolean failed = false;
        try {
            fired = h.fire(maid, target, stack);
            if (fired) {
                MaidCombatStats.recordShot(maid);
                MaidCombatEvents.syncStats(maid);
            }
        } catch (Throwable t) {
            failed = true;
            PiranPort.LOGGER.error("[Compat/Maid] Weapon fire failed for {}", stack.getItem(), t);
        } finally {
            if (fired || failed) {
                int ticks = h.cooldownTicks(maid, stack);
                if (ticks > 0) {
                    stack.set(ModDataComponents.WEAPON_COOLDOWN.get(), WeaponCooldown.of(now + ticks, ticks));
                }
            }
        }
    }
}
