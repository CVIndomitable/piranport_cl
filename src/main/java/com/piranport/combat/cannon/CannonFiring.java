package com.piranport.combat.cannon;

import com.piranport.advancement.ModAdvancements;
import com.piranport.combat.data.WeaponState;
import com.piranport.component.LoadedAmmo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import static com.piranport.combat.cannon.CannonStats.getBarrelCount;
import static com.piranport.combat.cannon.CannonStats.isCannonDamaged;
import static com.piranport.combat.cannon.CannonAmmoRules.isHEShell;
import static com.piranport.combat.cannon.CannonAmmoRules.isVTShell;
import static com.piranport.combat.cannon.CannonAmmoRules.isType3Shell;
import static com.piranport.combat.cannon.CannonAmmoRules.isLoadedCannonAmmoValid;
import static com.piranport.combat.cannon.CannonAmmoRules.createAmmoStack;
import static com.piranport.combat.cannon.CannonProjectiles.fireCannonSalvo;

/** 火炮射击事务：校验已装弹状态、派发炮弹并进入下一轮装填。 */
public final class CannonFiring {
    private CannonFiring() {}

    public static boolean fireLoadedCannon(Level level, Player player, ItemStack coreStack, Inventory inv,
            int weaponSlot, int coreSlot, ItemStack weapon, CannonAim aim) {
        if (level.isClientSide() || !player.isAlive() || player.isSpectator()) return false;
        if (new WeaponState(weapon).isOnCooldown(level.getGameTime())) return false;
        int barrelCount = getBarrelCount(weapon, level);

        if (isCannonDamaged(weapon, level)) {
            player.displayClientMessage(Component.translatable("message.piranportr.cannon_damaged"), true);
            return true;
        }

        WeaponState ws = new WeaponState(weapon);
        LoadedAmmo loaded = ws.getLoadedAmmo();
        if (!isLoadedCannonAmmoValid(loaded, weapon, barrelCount, level)) {
            ws.clearLoadedAmmo();
            // 空膛的读条由服务端 tick 启动。
            player.displayClientMessage(Component.translatable("message.piranportr.weapon_not_loaded"), true);
            return true;
        }

        ItemStack shellForRender = createAmmoStack(loaded.ammoItemId());
        if (shellForRender.isEmpty()) {
            ws.clearLoadedAmmo();
            player.displayClientMessage(Component.translatable("message.piranportr.weapon_not_loaded"), true);
            return true;
        }

        boolean isType3 = isType3Shell(shellForRender);
        boolean isVT = isVTShell(shellForRender);
        boolean isHE = isHEShell(shellForRender) || isVT;
        var result = fireCannonSalvo(level, player, weaponSlot, weapon, shellForRender, loaded.count(),
                isType3, isVT, isHE, aim);
        if (result.shots() == 0) {
            return true;
        }
        int remaining = loaded.count() - result.shots();
        if (remaining > 0) ws.setLoadedAmmo(remaining, loaded.ammoItemId());
        else ws.clearLoadedAmmo();

        // 决策/数值/05 §定稿修订 #3：大口径主炮开火触发 5 秒防空静默窗口
        com.piranport.combat.AASilenceManager.onCannonFire(player, shellForRender);

        // 此处已确认至少一发成功入场并扣弹；空膛、损坏或弹体限额拒绝均不计入。
        if (player instanceof ServerPlayer serverPlayer) {
            ModAdvancements.awardGuide(serverPlayer, "fire");
        }

        // 开火后由服务端 tick 启动下一轮装填。
        com.piranport.debug.PiranPortDebug.event(
                "Fire cannon | weapon={} ammo={} barrels={}",
                BuiltInRegistries.ITEM.getKey(weapon.getItem()).getPath(),
                loaded.ammoItemId(),
                barrelCount);
        return true;
    }
}
