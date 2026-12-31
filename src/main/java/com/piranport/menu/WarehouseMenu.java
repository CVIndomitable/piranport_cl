package com.piranport.menu;

import static com.piranport.config.ModEquipmentConfig.FOLLOWERS_ENABLED;

import com.piranport.artillery.ArtilleryItem;
import com.piranport.combat.TransformationManager;
import com.piranport.config.ModCommonConfig;
import com.piranport.item.*;
import com.piranport.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.*;

@EventBusSubscriber(modid = "piranportr")
public final class WarehouseMenu extends AbstractContainerMenu {
    public static final int SIZE = 45;
    public static final int EQUIPMENT_LIMIT = 500, CORE_LIMIT = 120;
    private final SimpleContainer display = new SimpleContainer(SIZE);
    private final SimpleContainerData data = new SimpleContainerData(12);
    private final Inventory inventory;
    private final BlockPos station;
    private final List<ItemStack> visible = new ArrayList<>();
    private final FleetService service;
    private String query = "";

    public static void open(ServerPlayer player, BlockPos pos) {
        player.openMenu(new SimpleMenuProvider((id, inv, user) -> new WarehouseMenu(id, inv, pos),
                Component.translatable(pos == null ? "warehouse.piranportr.name" : "block.piranportr.fleet_station")),
                buf -> buf.writeBoolean(pos != null));
    }

    @SubscribeEvent
    public static void stationUse(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND || event.getEntity().isShiftKeyDown()
                || !event.getLevel().getBlockState(event.getPos()).is(ModBlocks.FLEET_STATION.get())) return;
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer p && !p.isSpectator() && p.isAlive()
                && p.level().dimension() == Level.OVERWORLD && p.canInteractWithBlock(event.getPos(), 0)) {
            // 关闭舰队整备时，仓库仍可存取已有装备和舰娘核心。
            open(p, FOLLOWERS_ENABLED.get() ? event.getPos() : null);
        }
    }

    public static WarehouseMenu fromNetwork(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        return new WarehouseMenu(id, inv, buf.readBoolean() ? BlockPos.ZERO : null);
    }

    private WarehouseMenu(int id, Inventory inv, BlockPos station) {
        super(ModMenuTypes.WAREHOUSE.get(), id);
        this.station = station;
        inventory = inv;
        service = station != null && inv.player instanceof ServerPlayer p ? new FleetService(p, station) : null;
        addDataSlots(data);
        for (int i = 0; i < SIZE; i++) addSlot(new Slot(display, i, 9 + i%9*18, 46 + i/9*18) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
            @Override public boolean mayPickup(Player player) { return false; }
        });
        for (int i=0; i<36; i++) addSlot(new Slot(inv, (i+9)%36, 9+i%9*18, 163+i/9*18+(i>=27 ? 3 : 0)));
        if (service != null) data.set(0, 2);
        if (inv.player instanceof ServerPlayer) refresh();
    }

    @Override public boolean stillValid(Player player) {
        return player == inventory.player && player.isAlive() && !player.isSpectator()
                && (station == null || FOLLOWERS_ENABLED.get() && player.level().dimension() == Level.OVERWORLD
                && player.canInteractWithBlock(station, 0) && player.level().getBlockState(station).is(ModBlocks.FLEET_STATION.get()));
    }

    public boolean station() { return station != null; }
    public int stat(int i) { return data.get(i); }
    public static boolean permission(String dimension, boolean withdraw, boolean fallback, List<? extends String> rules) {
        for (String rule : rules) {
            String[] parts = rule.split(",");
            if (parts.length != 3 || !parts[0].equals(dimension)) continue;
            String value = parts[withdraw ? 2 : 1];
            return value.equals("default") ? fallback : Boolean.parseBoolean(value);
        }
        return fallback;
    }

    static boolean allowed(Player player, boolean withdraw) {
        return permission(player.level().dimension().location().toString(), withdraw,
                (withdraw ? ModCommonConfig.WAREHOUSE_WITHDRAW : ModCommonConfig.WAREHOUSE_DEPOSIT).get(),
                ModCommonConfig.WAREHOUSE_RULES.get());
    }

    static boolean equipment(ItemStack stack) {
        var item = stack.getItem();
        return item instanceof ShipCoreItem || item instanceof SkinCoreItem || item instanceof ArtilleryItem
                || item instanceof TorpedoLauncherItem || item instanceof AircraftItem || item instanceof MissileLauncherItem
                || item instanceof DepthChargeLauncherItem || item instanceof AutoCIWSItem || item instanceof FlareLauncherItem
                || item instanceof ArmorPlateItem || item instanceof RadarItem || item instanceof FireControlRadarItem
                || item instanceof EngineItem || item instanceof SonarItem || item instanceof TorpedoReloadItem
                || item instanceof EugenShieldItem || item instanceof GungnirItem || item instanceof HatsuyukiMainGunItem
                || item instanceof CommandSwordItem || item instanceof TaihouUmbrellaItem || item instanceof UnicornHarpItem
                || item instanceof ShoukakuScytheItem || item instanceof KirinHeadbandItem || item instanceof MysteriousWeaponItem
                || com.piranport.combat.ActiveEquipment.weight(item) >= 0;
    }

    private static boolean core(ItemStack stack) { return stack.getItem() instanceof ShipGirlCoreItem; }
    private static String key(ItemStack stack) {
        var state = stack.get(ModDataComponents.SHIPGIRL_STATE.get());
        return state == null ? BuiltInRegistries.ITEM.getKey(stack.getItem()).toString() : state.copyTag().getString("Character");
    }
    private static int level(ItemStack stack) {
        var state = stack.get(ModDataComponents.SHIPGIRL_STATE.get());
        return state == null ? 0 : state.copyTag().getInt("Level");
    }
    private static int group(ItemStack stack) {
        if (core(stack)) {
            var state = stack.get(ModDataComponents.SHIPGIRL_STATE.get());
            if (state == null) return 0;
            var character = com.piranport.npc.shipgirl.ShipGirlRoster.byId(state.copyTag().getString("Character"));
            return character == null ? 0 : character.hull().ordinal()+1;
        }
        var item = stack.getItem();
        if (item instanceof ShipCoreItem || item instanceof SkinCoreItem) return 1;
        if (item instanceof AircraftItem) return 2;
        if (item instanceof ArtilleryItem || item instanceof MissileLauncherItem || item instanceof TorpedoLauncherItem
                || item instanceof DepthChargeLauncherItem || item instanceof FlareLauncherItem) return 3;
        return 4;
    }

    private List<ItemStack> storage() { return inventory.player.getData(ModAttachmentTypes.WAREHOUSE.get()); }

    public void search(String value) {
        query = value.strip().toLowerCase(Locale.ROOT);
        data.set(1, 0);
        refresh();
    }

    private void refresh() {
        visible.clear();
        display.clearContent();
        boolean deposit = allowed(inventory.player, false), withdraw = allowed(inventory.player, true);
        data.set(4, (deposit ? 1 : 0) | (withdraw ? 2 : 0));
        if (stat(0) == 2 && service != null) {
            visible.addAll(service.icons(data));
            data.set(3, visible.size());
        } else {
            var counts = new HashMap<String,Integer>();
            for (var stack : storage().reversed()) {
                if (core(stack) != (stat(0) == 1)) continue;
                visible.add(stack);
                counts.merge(key(stack), 1, Integer::sum);
            }
            data.set(3, visible.size());
            Comparator<ItemStack> byCount = Comparator.comparingInt(s -> counts.get(key(s)));
            Comparator<ItemStack> byLevel = Comparator.comparingInt(WarehouseMenu::level);
            switch (stat(5)) {
                case 1 -> Collections.reverse(visible);
                case 2 -> visible.sort(byCount.reversed().thenComparing(WarehouseMenu::key));
                case 3 -> visible.sort(byCount.thenComparing(WarehouseMenu::key));
                case 4 -> visible.sort(byLevel.reversed());
                case 5 -> visible.sort(byLevel);
            }
        }
        if (stat(11)!=0) visible.removeIf(s -> group(s)!=stat(11));
        if (!query.isBlank()) visible.removeIf(s -> !key(s).contains(query)
                && !s.getHoverName().getString().toLowerCase(Locale.ROOT).contains(query));
        int pages = Math.max(1, (visible.size()+SIZE-1)/SIZE);
        data.set(2, pages);
        data.set(1, Math.clamp(stat(1), 0, pages-1));
        int start = stat(1)*SIZE;
        for (int i=0; i<SIZE && start+i<visible.size(); i++) display.setItem(i, visible.get(start+i).copy());
    }

    private int deposit(ItemStack stack, boolean bulk) {
        if (stack.isEmpty() || !allowed(inventory.player, false) || TransformationManager.isTransformed(stack)) return 0;
        boolean ship = core(stack);
        if (ship ? bulk : !equipment(stack)) return 0;
        int limit = ship ? CORE_LIMIT : EQUIPMENT_LIMIT;
        var list = storage();
        int space = limit - (int) list.stream().filter(s -> core(s) == ship).count();
        int count = Math.clamp(stack.getCount(), 0, Math.max(0, space));
        for (int i=0; i<count; i++) list.add(stack.split(1));
        inventory.setChanged();
        return count;
    }

    @Override public void clicked(int slot, int button, ClickType type, Player player) {
        // 展示格只映射原件；拒绝拖拽、数字键、复制及客户端游标换物。
        if (!(player instanceof ServerPlayer) || !stillValid(player) || slot < 0 || slot >= slots.size()) return;
        int index = stat(1)*SIZE + slot;
        if (slot < SIZE && index < visible.size() && service != null && type == ClickType.PICKUP) {
            if (stat(0) == 2) service.select(visible.get(index));
            else if (stat(0) == 0) service.equip(visible.get(index));
        } else if (type == ClickType.QUICK_MOVE) quickMoveStack(player, slot);
        else if (slot >= SIZE && service != null && type == ClickType.PICKUP) service.ammo(slots.get(slot).getItem());
        if (type != ClickType.QUICK_MOVE) refresh();
    }

    @Override public ItemStack quickMoveStack(Player p, int index) {
        if (!(p instanceof ServerPlayer) || !stillValid(p) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        if (index >= SIZE) deposit(slots.get(index).getItem(), false);
        else if (stat(0) != 2 && allowed(p, true)) {
            int position = stat(1)*SIZE + index;
            if (position < visible.size()) {
                var stack = visible.get(position);
                if (storage().contains(stack) && (inventory.getFreeSlot() >= 0 || inventory.getSlotWithRemainingSpace(stack) >= 0) && inventory.add(stack.copy())) storage().remove(stack);
            }
        }
        refresh();
        return ItemStack.EMPTY;
    }

    @Override public boolean clickMenuButton(Player player, int action) {
        if (!(player instanceof ServerPlayer owner) || !stillValid(player)) return false;
        switch (action) {
            case 0, 1, 2 -> {
                if (action == 2 && service == null) return false;
                data.set(0, action);
                data.set(1, 0);
                data.set(5, 0);
                data.set(11, 0);
            }
            case 3, 4 -> data.set(1, stat(1) + (action == 3 ? -1 : 1));
            case 5 -> data.set(5, (stat(5)+1) % (stat(0)==1 ? 6 : 4));
            case 12 -> {
                if (stat(0)==2) return false;
                data.set(11,(stat(11)+1)%5);
                data.set(1,0);
            }
            case 6 -> {
                if (!allowed(player, false)) return false;
                int stored = 0, left = 0;
                for (int i=9; i<36; i++) {
                    var stack = inventory.getItem(i);
                    if (stack.isEmpty() || TransformationManager.isTransformed(stack) || !equipment(stack)) continue;
                    stored += deposit(stack, true);
                    left += stack.getCount();
                }
                owner.displayClientMessage(Component.translatable("warehouse.piranportr.stored", stored, left), true);
            }
            case 7, 8, 9, 10, 11 -> {
                if (service == null || stat(0) != 2) return false;
                service.action(action);
            }
            default -> { return false; }
        }
        refresh();
        return true;
    }
}
