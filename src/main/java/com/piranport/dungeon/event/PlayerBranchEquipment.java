package com.piranport.dungeon.event;

import com.piranport.ammo.CreativeAmmoCache;
import com.piranport.aviation.AircraftDefinition;
import com.piranport.aviation.AircraftDefinitionService;
import com.piranport.aviation.AircraftIndex;
import com.piranport.combat.TransformationManager;
import com.piranport.component.LoadedAmmo;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.dungeon.weather.WeatherRuntime;
import com.piranport.entity.MissileEntity;
import com.piranport.item.*;
import com.piranport.registry.ModDataComponents;
import com.piranport.registry.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

/** 书台预览和分歧门共用本人装备口径，门在首次触发时重新读取。 */
record PlayerBranchEquipment(Set<String> roles, boolean depthCharges) {
    static final String DEPTH_CHARGE = "piranportr:depth_charge";

    static PlayerBranchEquipment read(ServerPlayer player, ItemStack core) {
        if (core.isEmpty()) return new PlayerBranchEquipment(Set.of(), false);
        var inventory = player.getInventory();
        var roles = enhancementRoles(TransformationManager.getCoreStoredContents(core));

        boolean depth = false;
        boolean launch = !WeatherRuntime.blocksLaunch(player.level(), player);
        for (int slot = 0; slot < 10; slot++) {
            var stack = slot == 9 ? player.getOffhandItem() : inventory.getItem(slot);
            depth |= inspectWeapon(roles, stack, launch, item -> CreativeAmmoCache.isInfinite(player, item),
                    item -> inventory.countItem(item) > 0);
        }
        // 放飞后物品离槽，仍在本节点执行任务的本机也能提供职能。
        for (var plane : AircraftIndex.snapshot(player.getUUID())) {
            if (plane.isAlive() && !plane.isFollowerAircraft() && plane.getOwner() == player
                    && plane.getCurrentFuel() > 0 && DungeonNodeBoundary.sameNode(player, plane)) {
                addAircraft(roles, plane.getResolvedDefinition(), plane.remainingAmmo() > 0);
            }
        }
        return new PlayerBranchEquipment(Set.copyOf(roles), depth);
    }

    static Set<String> enhancementRoles(Iterable<ItemStack> equipment) {
        var roles = new HashSet<String>();
        for (ItemStack slot : equipment) {
            if (slot.getItem() instanceof AutoCIWSItem) roles.add("防空");
            if (slot.getItem() instanceof SonarItem) roles.add("声呐");
            if (slot.getItem() instanceof RadarItem || slot.getItem() instanceof SonarItem) roles.add("侦察");
        }
        return roles;
    }

    /** “携带深弹”按本人能实际投放一轮判定。散装弹药、反潜机和队友都不能替代投射器。 */
    static boolean inspectWeapon(Set<String> roles, ItemStack stack, boolean launch,
                                 Predicate<Item> infinite, Predicate<Item> inInventory) {
        if (stack.isEmpty() || WeaponDurabilityBar.isBroken(stack)) return false;
        if (stack.getItem() instanceof DepthChargeLauncherItem launcher) {
            var loaded = stack.getOrDefault(ModDataComponents.LOADED_AMMO.get(), LoadedAmmo.EMPTY);
            if (infinite.test(ModItems.DEPTH_CHARGE.get())
                    || DEPTH_CHARGE.equals(loaded.ammoItemId()) && loaded.count() >= launcher.getChargeCount()) {
                roles.add("反潜");
                return true;
            }
        } else if (stack.getItem() instanceof MissileLauncherItem launcher
                && launcher.getMissileType() == MissileEntity.MissileType.ANTI_AIR) {
            if (stack.getOrDefault(ModDataComponents.LOADED_AMMO.get(), LoadedAmmo.EMPTY).hasAmmo()
                    || infinite.test(launcher.getAmmoItem()) || inInventory.test(launcher.getAmmoItem())) roles.add("防空");
        } else if (launch && stack.getItem() instanceof AircraftItem) {
            var state = AircraftDefinitionService.stateOf(stack);
            if (state.currentFuel() > 0) addAircraft(roles, AircraftDefinitionService.resolve(stack), state.payloadLoaded());
        }
        return false;
    }

    private static void addAircraft(Set<String> roles, AircraftDefinition definition, boolean armed) {
        if (definition == null) return;
        if (definition.isRecon()) roles.add("侦察");
        if (definition.isGunFighter()) roles.add("防空");
        if (definition.hasSonar() && armed) roles.add("反潜");
    }
}
