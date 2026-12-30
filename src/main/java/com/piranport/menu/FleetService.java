package com.piranport.menu;

import com.piranport.artillery.ArtilleryItem;
import com.piranport.item.*;
import com.piranport.npc.follower.DeployedFollowers;
import com.piranport.npc.shipgirl.ShipGirlEntity;
import com.piranport.npc.shipgirl.ShipGirlRoster;
import com.piranport.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;

import java.util.*;

/** 所有预览使用副本。确认时重新查找同一批原件，再一次性提交。 */
final class FleetService {
    private final ServerPlayer player;
    private final BlockPos station;
    private final Set<UUID> selected = new LinkedHashSet<>();
    private final Map<ItemStack,UUID> icons = new IdentityHashMap<>();
    private ItemStack ammo = ItemStack.EMPTY, gear = ItemStack.EMPTY;
    private Plan preview;
    private int mode;
    private record Target(ShipGirlEntity entity, ItemStack core, CompoundTag state, int source) {}
    private record Plan(Map<UUID,CompoundTag> before, Map<UUID,CompoundTag> after, List<ItemStack> supplies,
                        int iron, int aluminum, int fuel, int rounds, Container chest, List<ItemStack> output,
                        ItemStack returned) {}

    FleetService(ServerPlayer player, BlockPos station) {
        this.player = player;
        this.station = station;
    }

    private List<ItemStack> warehouse() { return player.getData(ModAttachmentTypes.WAREHOUSE.get()); }

    private Map<UUID,Target> targets() {
        var result = new LinkedHashMap<UUID,Target>();
        var center = station.getCenter();
        for (var girl : player.serverLevel().getEntitiesOfClass(ShipGirlEntity.class, new AABB(station).inflate(32),
                g -> g.isAlive() && g.isRaisedFollower() && g.distanceToSqr(center) <= 1024
                        && player.getUUID().equals(g.getFollowerOwner()) && g.getFollowerInstance() == null)) {
            CompoundTag state = girl.stationState();
            if (state != null && state.getList("Airborne", Tag.TAG_COMPOUND).isEmpty()) result.put(girl.getUUID(), new Target(girl, ItemStack.EMPTY, state, 0));
        }
        addCores(result, player.getInventory().items, 1);
        if (WarehouseMenu.allowed(player, true) && WarehouseMenu.allowed(player, false)) addCores(result, warehouse(), 2);
        return result;
    }

    private void addCores(Map<UUID,Target> result, List<ItemStack> source, int location) {
        for (var stack : source) {
            CompoundTag state = ShipGirlCoreItem.ownedState(player, stack);
            if (state == null || stack.getCount()!=1 || !state.getList("Airborne", Tag.TAG_COMPOUND).isEmpty()) continue;
            UUID id = state.getUUID("Identity");
            if (!DeployedFollowers.get(player.server).contains(id))
                result.putIfAbsent(id, new Target(null, stack, state, location));
        }
    }

    List<ItemStack> icons(SimpleContainerData data) {
        icons.clear();
        var list = new ArrayList<ItemStack>();
        var available = targets();
        selected.retainAll(available.keySet());
        for (var entry : available.entrySet()) {
            Target t = entry.getValue();
            var state = t.state;
            var icon = ShipGirlCoreItem.stack(state, ItemEnchantments.EMPTY);
            var name = icon.getHoverName();
            int rounds = 0;
            for (Tag tag : state.getList("Cargo", Tag.TAG_COMPOUND)) {
                var item = (CompoundTag) tag;
                if (item.getInt("Slot") >= 18) continue;
                var stack = ItemStack.parseOptional(player.registryAccess(), item.getCompound("Stack"));
                if (ammunition(stack)) rounds += stack.getCount();
            }
            icon.set(DataComponents.CUSTOM_NAME, Component.literal(selected.contains(entry.getKey()) ? "✓ " : "")
                    .append(name).append(" · ").append(Component.translatable("warehouse.piranportr.source"+t.source))
                    .append(Component.translatable("warehouse.piranportr.status", state.getInt("Level"),
                            (int)Math.ceil(state.getFloat("Health")), state.getInt("Fuel"), rounds)));
            icons.put(icon, entry.getKey());
            list.add(icon);
        }
        data.set(6, selected.size());
        data.set(7, preview == null ? -1 : preview.iron);
        data.set(8, preview == null ? 0 : preview.aluminum);
        data.set(9, preview == null ? 0 : preview.fuel);
        data.set(10, preview == null ? 0 : preview.rounds);
        return list;
    }

    void select(ItemStack icon) {
        UUID id = icons.get(icon);
        if (id != null && !selected.add(id)) selected.remove(id);
        preview = null;
    }

    void equip(ItemStack item) {
        if (!WarehouseMenu.allowed(player, true) || !warehouse().contains(item)) return;
        gear = item;
        preview = null;
        player.displayClientMessage(item.getHoverName(), true);
    }

    private static boolean ammunition(ItemStack stack) {
        return stack.getItem() instanceof AmmoItem || stack.getItem() instanceof TorpedoItem
                || stack.getItem() instanceof MissileItem || stack.is(ModItems.DEPTH_CHARGE.get());
    }

    void ammo(ItemStack stack) {
        if (!ammunition(stack)) return;
        ammo = stack.copyWithCount(1);
        player.setData(ModAttachmentTypes.SUPPLY_PRESET.get(), ammo);
        preview = null;
        player.displayClientMessage(ammo.getHoverName(), true);
    }

    private static List<ItemStack> copy(Container source, int count) {
        List<ItemStack> result = new ArrayList<>();
        for (int i=0;i<count;i++) result.add(source.getItem(i).copy());
        return result;
    }

    private static int take(List<ItemStack> sources, Item item, int count) {
        int left = count;
        for (ItemStack stack : sources) if (stack.is(item)) {
            int n = Math.min(stack.getCount(), left);
            stack.shrink(n);
            left -= n;
            if (left==0) break;
        }
        return count-left;
    }

    private static boolean insert(List<ItemStack> slots, ItemStack stack) {
        for (int i=0;i<slots.size();i++) {
            ItemStack there = slots.get(i);
            if (there.isEmpty()) {
                slots.set(i, stack.copy());
                return true;
            }
            if (ItemStack.isSameItemSameComponents(there, stack) && there.getCount()+stack.getCount()<=there.getMaxStackSize()) {
                there.grow(stack.getCount());
                return true;
            }
        }
        return false;
    }

    private Container chest() {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos pos = station.relative(d);
            if (player.serverLevel().hasChunkAt(pos) && player.serverLevel().getBlockEntity(pos) instanceof ChestBlockEntity c
                    && c.getClass() == ChestBlockEntity.class && c.getLootTable() == null && c.canOpen(player)) return c;
        }
        return null;
    }

    private Plan plan(Map<UUID,Target> targets) {
        if (selected.isEmpty() || !targets.keySet().containsAll(selected)) return null;
        var input = copy(player.getInventory(), 36);
        var before = new LinkedHashMap<UUID,CompoundTag>();
        var after = new LinkedHashMap<UUID,CompoundTag>();
        Container chest = mode==10 ? chest() : null;
        if (mode==10 && chest==null) return null;
        var output = chest == null ? List.<ItemStack>of() : copy(chest, chest.getContainerSize());
        int iron=0, aluminum=0, fuel=0, rounds=0;
        ItemStack returned = ItemStack.EMPTY;
        for (UUID id : selected) {
            Target target = targets.get(id);
            before.put(id, target.state);
            var state = target.state.copy();
            var hull = ShipGirlRoster.byId(state.getString("Character")).hull();
            double max = hull.health(state.getInt("Level"));
            if (state.getFloat("Health") > max + 0.01) return null;
            if (mode==7) {
                int repair = Math.max(0, (int)Math.ceil((max-state.getFloat("Health"))/10));
                int a = take(input, Items.IRON_INGOT, repair);
                int b = take(input, ModItems.ALUMINUM_INGOT.get(), repair-a);
                if (a+b!=repair) return null;
                iron+=a;
                aluminum+=b;
                int barrels = Math.max(0,(hull.fuelCapacity()-state.getInt("Fuel"))/10);
                if (take(input, ModItems.FUEL.get(), barrels)!=barrels) return null;
                fuel+=barrels;
                state.putFloat("Health", (float)max);
                state.putInt("Fuel", state.getInt("Fuel")+10*barrels);
            } else {
                ListTag cargo = state.getList("Cargo", Tag.TAG_COMPOUND);
                state.put("Cargo", cargo);
                var occupied = new HashMap<Integer,CompoundTag>();
                for (var raw : cargo) {
                    var slot = (CompoundTag) raw;
                    if (occupied.put(slot.getInt("Slot"), slot)!=null) return null;
                }
                if (mode==9) {
                    ItemStack preset = ammo.isEmpty() ? player.getData(ModAttachmentTypes.SUPPLY_PRESET.get()) : ammo;
                    if (preset.isEmpty() || !ammunition(preset)) return null;
                    int i=0;
                    while (i<18 && occupied.containsKey(i)) i++;
                    if (i==18) return null;
                    int need = Math.min(16, preset.getMaxStackSize());
                    int left=need;
                    for (var stack : input) if (ItemStack.isSameItemSameComponents(stack,preset)) {
                        int n=Math.min(left,stack.getCount());
                        stack.shrink(n);
                        left-=n;
                        if (left==0) break;
                    }
                    if (left>0) return null;
                    rounds+=need;
                    cargo.add(slot(i,preset.copyWithCount(need)));
                } else if (mode==10) {
                    for (var slot : occupied.values()) {
                        int i=slot.getInt("Slot");
                        if (i<0 || i>=18) continue;
                        var stack=ItemStack.parseOptional(player.registryAccess(),slot.getCompound("Stack"));
                        if (stack.isEmpty() || !net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("minecraft")
                                || !stack.getComponentsPatch().isEmpty() || !stack.isStackable() || stack.has(DataComponents.CONTAINER)
                                || stack.has(DataComponents.BUNDLE_CONTENTS) || stack.getItem() instanceof BlockItem block
                                && block.getBlock() instanceof net.minecraft.world.level.block.EntityBlock) continue;
                        if (!insert(output,stack)) return null;
                        cargo.remove(slot);
                    }
                } else if (mode==11) {
                    if (selected.size()!=1 || gear.isEmpty() || !warehouse().contains(gear)
                            || !WarehouseMenu.allowed(player,true) || !WarehouseMenu.allowed(player,false)) return null;
                    var item = gear.getItem();
                    boolean weapon = item instanceof ArtilleryItem || item instanceof AircraftItem || item instanceof TorpedoLauncherItem;
                    if (!weapon && !(item instanceof ArmorPlateItem || item instanceof SonarItem || item instanceof EngineItem
                            || item instanceof AutoCIWSItem || item instanceof RadarItem || item instanceof FireControlRadarItem
                            || item instanceof DepthChargeLauncherItem)) return null;
                    int start=weapon?18:22, limit=start+(weapon?hull.weaponSlots():hull.enhancementSlots());
                    if (limit==start) return null;
                    int i=start;
                    while (i<limit && occupied.containsKey(i)) i++;
                    if (i==limit) {
                        i=start;
                        var old=occupied.get(i);
                        returned=ItemStack.parseOptional(player.registryAccess(),old.getCompound("Stack"));
                        if (returned.isEmpty() || returned.getCount()!=1) return null;
                        cargo.remove(old);
                    }
                    cargo.add(slot(i,gear));
                } else return null;
            }
            after.put(id,state);
        }
        return new Plan(before,after,input,iron,aluminum,fuel,rounds,chest,output,returned);
    }

    private CompoundTag slot(int i, ItemStack stack) {
        CompoundTag value = new CompoundTag();
        value.putInt("Slot",i);
        value.put("Stack",stack.save(player.registryAccess()));
        return value;
    }

    void action(int action) {
        var targets = targets();
        if (action!=8) {
            mode=action;
            preview=plan(targets);
            if (preview==null) message("unavailable");
            return;
        }
        var expected=preview;
        preview=null;
        if (expected==null) return;
        var result=plan(targets);
        if (result==null || !result.before.equals(expected.before) || !result.after.equals(expected.after)
                || result.iron!=expected.iron || result.aluminum!=expected.aluminum || result.chest!=expected.chest
                || result.output.size() != expected.output.size() || java.util.stream.IntStream.range(0, result.output.size())
                .anyMatch(i -> !ItemStack.matches(result.output.get(i),expected.output.get(i)))) {
            message("changed");
            return;
        }
        // 预览期间核心和装备可能被移动。先重新校验，再在服务端主线程提交差量。
        for (int i=0;i<36;i++) {
            var original=player.getInventory().getItem(i);
            int cost=original.getCount()-result.supplies.get(i).getCount();
            if (cost>0) original.shrink(cost);
        }
        if (mode==11) {
            warehouse().remove(gear);
            if (!result.returned.isEmpty()) warehouse().add(result.returned);
            gear=ItemStack.EMPTY;
        }
        if (result.chest!=null) {
            for (int i=0;i<result.output.size();i++) result.chest.setItem(i,result.output.get(i));
            result.chest.setChanged();
        }
        result.after.forEach((id,state) -> {
            var target=targets.get(id);
            if (target.entity!=null) target.entity.applyStationState(state);
            else target.core.set(ModDataComponents.SHIPGIRL_STATE.get(),CustomData.of(state));
        });
        player.getInventory().setChanged();
        message("done");
    }

    private void message(String key) {
        player.displayClientMessage(Component.translatable("warehouse.piranportr."+key), true);
    }
}
