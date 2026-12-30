package com.piranport.rigging;

import com.piranport.aviation.AircraftIndex;
import com.piranport.combat.TransformationManager;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.entity.AircraftEntity;
import com.piranport.item.AutoCIWSItem;
import com.piranport.item.FireControlRadarItem;
import com.piranport.item.RadarItem;
import com.piranport.item.SonarItem;
import com.piranport.skin.SkinManager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 从核心强化槽、快捷栏与在飞飞机推导舰装挂点分配。
 *
 * <p>服务端在每个玩家的 tick 里调用它生成 {@link RiggingLoadout} 并同步；
 * 客户端只在「本地玩家尚未收到快照」时用它兜底（进服第一帧、单人模式）。
 */
public final class RiggingLoadoutResolver {

    /** 只扫描快捷栏 0~8：背包里的武器不挂到舰装上。 */
    public static final int HOTBAR_SIZE = 9;

    private static final List<RiggingSocket> WAIST_SOCKETS =
            List.of(RiggingSocket.WAIST_LEFT, RiggingSocket.WAIST_RIGHT);
    /** 主手优先占左前炮位；有甲板时只用左侧炮位。 */
    private static final List<RiggingSocket> SIDE_ORDER =
            List.of(RiggingSocket.SIDE_LEFT_2, RiggingSocket.SIDE_RIGHT_2,
                    RiggingSocket.SIDE_LEFT_1, RiggingSocket.SIDE_RIGHT_1);
    private static final List<RiggingSocket> CARRIER_SIDE_ORDER =
            List.of(RiggingSocket.SIDE_LEFT_2, RiggingSocket.SIDE_LEFT_1);
    private static final List<RiggingSocket> DECK_SOCKETS =
            List.of(RiggingSocket.DECK_1, RiggingSocket.DECK_2);
    private static final List<RiggingSocket> BACK_SOCKETS =
            List.of(RiggingSocket.BACK_1, RiggingSocket.BACK_2);

    private RiggingLoadoutResolver() {}

    /** 服务端入口：皮肤 ID 走已同步的 ACTIVE_SKIN 附件。 */
    public static RiggingLoadout resolve(Player player) {
        return resolve(player, SkinManager.getActiveSkin(player));
    }

    /**
     * 客户端兜底入口：皮肤 ID 由调用方给（客户端玩家皮肤在
     * {@code ClientSkinData} 里，不在 ACTIVE_SKIN 附件里）。
     */
    public static RiggingLoadout resolve(Player player, int skinId) {
        return resolve(player, skinId, false);
    }

    /** Clients can preserve an airborne deck from the synced snapshot while using their current hotbar. */
    public static RiggingLoadout resolve(Player player, int skinId, boolean syncedDeck) {
        if (player == null) return RiggingLoadout.EMPTY;
        // 未变身就不挂任何东西；否则挂点会残留在解除变身后的玩家身上。
        ItemStack core = TransformationManager.findTransformedCore(player);
        if (core.isEmpty()) {
            return RiggingLoadout.EMPTY;
        }
        boolean airborne = player.level().isClientSide() && syncedDeck;
        boolean returning = false;
        if (!player.level().isClientSide()) {
            for (AircraftEntity craft : AircraftIndex.snapshot(player.getUUID())) {
                if (craft.isRemoved() || !craft.isAlive() || craft.level() != player.level()) continue;
                airborne = true;
                if (craft.getFlightState() == AircraftEntity.FlightState.RETURNING) {
                    returning = true;
                    break;
                }
            }
        }
        return assign(player.getInventory(), skinId, airborne, returning,
                TransformationManager.getCoreStoredContents(core),
                core.is(com.piranport.registry.ModItems.LARGE_SHIP_CORE.get()),
                core.is(com.piranport.registry.ModItems.SMALL_SHIP_CORE.get()),
                core.is(com.piranport.registry.ModItems.MEDIUM_SHIP_CORE.get()));
    }

    /**
     * 挂点分配规则（只依赖快捷栏内容，便于单元测试与两端复用）：
     * <ol>
     *   <li>主手是主炮、反舰导弹或飞机时，该槽最先占用同类挂点；其余按快捷栏 0→8 顺序</li>
     *   <li>鱼雷 → 腰部左、右</li>
     *   <li>主炮 / 反舰导弹 / 火箭弹 → 按固定顺序占舷侧炮位：
     *       <b>左前 → 右前 → 左后 → 右后</b>。主手是舷侧武器时该槽排最前，
     *       始终落在左前角</li>
     *   <li>有任意舰载机时飞行甲板替代右侧炮架，飞机 → 甲板两个位；
     *       舷侧武器只分配左前、左后两个炮位</li>
     *   <li>深弹 / 防空导弹 → 后背两个位</li>
     *   <li>超出容量的物品直接丢弃（物品栏、数值、开火都不受影响）</li>
     * </ol>
     */
    public static RiggingLoadout assign(Inventory inventory, int skinId) {
        return assign(inventory, skinId, false);
    }

    public static RiggingLoadout assign(Inventory inventory, int skinId, boolean airborne) {
        return assign(inventory, skinId, airborne, false);
    }

    static RiggingLoadout assign(Inventory inventory, int skinId, boolean airborne, boolean returning) {
        return assign(inventory, skinId, airborne, returning, List.of());
    }

    static RiggingLoadout assign(Inventory inventory, int skinId, boolean airborne, boolean returning,
                                 List<ItemStack> enhancements) {
        return assign(inventory, skinId, airborne, returning, enhancements, false);
    }

    static RiggingLoadout assign(Inventory inventory, int skinId, boolean airborne, boolean returning,
                                 List<ItemStack> enhancements, boolean largeCore) {
        return assign(inventory, skinId, airborne, returning, enhancements, largeCore, false);
    }

    static RiggingLoadout assign(Inventory inventory, int skinId, boolean airborne, boolean returning,
                                 List<ItemStack> enhancements, boolean largeCore, boolean smallCore) {
        return assign(inventory, skinId, airborne, returning, enhancements, largeCore, smallCore, false);
    }

    static RiggingLoadout assign(Inventory inventory, int skinId, boolean airborne, boolean returning,
                                 List<ItemStack> enhancements, boolean largeCore, boolean smallCore, boolean mediumCore) {
        // 专有舰装会提前筛掉部分挂点，关闭时必须从分配阶段就走通用布局。
        boolean special = ModEquipmentConfig.SPECIAL_RIGGING_ENABLED.get();
        int selectedSlot = inventory.selected;

        List<Candidate> candidates = new ArrayList<>();
        boolean parkedAircraft = false;
        for (int slot = 0; slot < HOTBAR_SIZE; slot++) {
            ItemStack stack = inventory.items.get(slot);
            RiggingCategory category = RiggingCategory.resolve(stack);
            if (category == null) continue;
            candidates.add(new Candidate(slot, category, stack));
            if (category == RiggingCategory.AIRCRAFT) {
                parkedAircraft = true;
            }
        }

        // 清空快捷栏武器后恢复双侧炮架。仅在接机期间或仍有其他武器时为在飞飞机留甲板。
        boolean hasAircraft = parkedAircraft || returning || (airborne && !candidates.isEmpty());

        // 1061 的外观按快捷栏顺序固定，不能让选中格重排左右舷。
        if (special && mediumCore && !candidates.isEmpty()) {
            List<RiggingMount> visible = new ArrayList<>(2);
            for (Candidate candidate : candidates) {
                if (candidate.category() != RiggingCategory.CANNON) continue;
                visible.add(new RiggingMount(SIDE_ORDER.get(visible.size()), candidate.category(),
                        candidate.stack(), candidate.slot()));
                if (visible.size() == 2) break;
            }
            return new RiggingLoadout(visible, hasAircraft, RiggingLoadout.HULL_MEDIUM_1061, selectedSlot, returning);
        }
        // 各类别的挂点独立计数，提前主手只会改变它所在类别的分配。
        RiggingCategory selectedCategory = selectedSlot >= 0 && selectedSlot < HOTBAR_SIZE
                ? RiggingCategory.resolve(inventory.items.get(selectedSlot))
                : null;
        if (selectedCategory == RiggingCategory.CANNON || selectedCategory == RiggingCategory.MISSILE_ASM
                || selectedCategory == RiggingCategory.AIRCRAFT) {
            candidates.sort(Comparator.comparingInt(candidate ->
                    candidate.slot() == selectedSlot ? -1 : candidate.slot()));
        }

        // 小型核心纯大口径外观。保留候选槽号，使客户端能把上一件选中物品收回背后。
        if (special && smallCore && !hasAircraft && !returning && !candidates.isEmpty()
                && candidates.stream().allMatch(c -> {
                    if (c.category() != RiggingCategory.CANNON) return false;
                    String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(c.stack().getItem()).getPath();
                    return com.piranport.artillery.CannonCatalog.find(id).map(entry ->
                            com.piranport.combat.cannon.CannonAmmoRules.familyForInches(entry.caliberInches()).name().equals("LARGE"))
                            .orElse(false);
                })) {
            List<RiggingMount> stored = new ArrayList<>();
            for (Candidate candidate : candidates) {
                stored.add(new RiggingMount(RiggingSocket.values()[stored.size()], candidate.category(),
                        candidate.stack(), candidate.slot()));
            }
            return new RiggingLoadout(stored, false, RiggingLoadout.HULL_SMALL_1063, selectedSlot, false);
        }
        if (special && smallCore && candidates.stream().anyMatch(c -> c.category() == RiggingCategory.TORPEDO)) {
            // 选中格优先，仅在同类小型炮中选择；发射器仍按快捷栏顺序。
            for (Candidate c : candidates) {
                if (c.category() != RiggingCategory.CANNON) continue;
                String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(c.stack().getItem()).getPath();
                var entry = com.piranport.artillery.CannonCatalog.find(id);
                if (entry.isEmpty() || !com.piranport.combat.cannon.CannonAmmoRules.familyForInches(
                        entry.get().caliberInches()).name().equals("SMALL")) continue;
                List<RiggingMount> visible = new ArrayList<>(3);
                visible.add(new RiggingMount(RiggingSocket.SIDE_LEFT_2, c.category(), c.stack(), c.slot()));
                for (Candidate pod : candidates) {
                    if (pod.category() != RiggingCategory.TORPEDO) continue;
                    visible.add(new RiggingMount(WAIST_SOCKETS.get(visible.size() - 1), pod.category(),
                            pod.stack(), pod.slot()));
                    if (visible.size() == 3) break;
                }
                return new RiggingLoadout(visible, hasAircraft, RiggingLoadout.HULL_FUBUKI, selectedSlot, returning);
            }
        }
        List<RiggingSocket> sideOrder = sideSockets(hasAircraft);
        List<RiggingMount> mounts = new ArrayList<>();
        int waist = 0;
        int side = 0;
        int deck = 0;
        // 背部平台按强化槽顺序显示前两件，剩余位置才分配给快捷栏。
        for (ItemStack stack : enhancements) {
            if (stack.isEmpty()) continue;
            var item = stack.getItem();
            if (item instanceof AutoCIWSItem || item instanceof RadarItem
                    || item instanceof FireControlRadarItem || item instanceof SonarItem) {
                mounts.add(new RiggingMount(BACK_SOCKETS.get(mounts.size()), RiggingCategory.ENHANCEMENT, stack));
                if (mounts.size() == BACK_SOCKETS.size()) break;
            }
        }
        int back = mounts.size();
        for (Candidate candidate : candidates) {
            RiggingSocket socket = switch (candidate.category()) {
                case ENHANCEMENT -> null; // 快捷栏不分配强化件
                case TORPEDO -> waist < WAIST_SOCKETS.size() ? WAIST_SOCKETS.get(waist++) : null;
                case CANNON, MISSILE_ASM -> side < sideOrder.size() ? sideOrder.get(side++) : null;
                case AIRCRAFT -> hasAircraft && deck < DECK_SOCKETS.size()
                        ? DECK_SOCKETS.get(deck++)
                        : null;
                case DEPTH_CHARGE, MISSILE_SAM -> back < BACK_SOCKETS.size()
                        ? BACK_SOCKETS.get(back++)
                        : null;
            };
            if (socket != null) {
                mounts.add(new RiggingMount(socket, candidate.category(), candidate.stack(), candidate.slot()));
            }
        }

        // 必须看全部候选：背位被强化件占满时，混装装备可能没有分到挂点。
        boolean pureAir = special && hasAircraft && candidates.stream().allMatch(c -> c.category() == RiggingCategory.AIRCRAFT);
        int hullProfile = pureAir ? RiggingLoadout.HULL_CORAL_SEA : hullProfileForSkin(skinId, hasAircraft);
        if (special && largeCore && !hasAircraft && !returning && !candidates.isEmpty()
                && candidates.stream().allMatch(c -> c.category() == RiggingCategory.CANNON)) {
            hullProfile = RiggingLoadout.HULL_HOOD;
        }
        return new RiggingLoadout(mounts, hasAircraft, hullProfile, selectedSlot, returning);
    }

    /**
     * 皮肤 → 舰体轮廓。原先是客户端的私有判定，服务端同步快照需要同一结果，故下沉到这里。
     */
    public static int hullProfileForSkin(int skinId, boolean hasAircraft) {
        return switch (skinId) {
            case 4, 18, 20 -> RiggingLoadout.HULL_CARRIER;
            case 5, 6, 7, 8, 9, 13, 14, 15, 21, 22 -> RiggingLoadout.HULL_DESTROYER;
            case 10, 11, 12, 16, 19 -> RiggingLoadout.HULL_CRUISER;
            case 17 -> RiggingLoadout.HULL_SUBMARINE;
            default -> hasAircraft ? RiggingLoadout.HULL_CARRIER : RiggingLoadout.HULL_DEFAULT;
        };
    }

    public static List<RiggingSocket> sideSockets(boolean hasAircraft) {
        return hasAircraft ? CARRIER_SIDE_ORDER : SIDE_ORDER;
    }

    private record Candidate(int slot, RiggingCategory category, ItemStack stack) {}
}
