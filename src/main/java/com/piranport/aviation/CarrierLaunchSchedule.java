package com.piranport.aviation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** 单舰放飞状态只存一份，随母舰的持久数据一起进入区块存档和副本快照。 */
public final class CarrierLaunchSchedule {
    private static final String KEY = "PiranCarrierLaunch";
    private static final int TUTORIAL_INTERVAL = 60 * 20;
    private static final int MAX_SLOTS = 8;
    private static final int MISSING_WINDOWS = 3;

    /** 机位按编成固定，不因起飞顺序或某一架先返航而改型。 */
    enum Wing {
        LIGHT(1, 1, 0, 1),
        BASIC(1, 1, 1, 1),
        ADVANCED(2, 2, 2, 1),
        ARMORED(2, 1, 2, 1),
        TAIHOU(2, 3, 2, 2),
        SHINANO(2, 1, 3, 1),
        ZUIKAKU_SHOUKAKU(2, 2, 3, 3);

        final int fighters;
        final int bombers;
        final int size;
        private final String tier;

        Wing(int tier, int fighters, int bombers, int torpedoBombers) {
            this.tier = "_" + tier;
            this.fighters = fighters;
            this.bombers = bombers;
            this.size = fighters + bombers + torpedoBombers;
        }

        String itemId(int slot) {
            String type = slot < fighters ? "fighter" : slot < fighters + bombers ? "bomber" : "torpedo_bomber";
            return "piranportr:deep_sea_" + type + tier;
        }
    }

    private final CompoundTag state;

    public CarrierLaunchSchedule(CompoundTag persistentData) {
        if (!persistentData.contains(KEY, Tag.TAG_COMPOUND)) persistentData.put(KEY, new CompoundTag());
        state = persistentData.getCompound(KEY);
    }

    /** 未发现目标时保持剩余时间；从 1 减到 0 的当刻就开窗，不多等一刻。 */
    public boolean ready(boolean validTarget, int initialDelay) {
        if (!validTarget) return false;
        int remaining = state.contains("Remaining") ? state.getInt("Remaining") : initialDelay;
        if (remaining > 0) state.putInt("Remaining", --remaining);
        return remaining <= 0;
    }

    /** 教学窗即使没有可用机群也只在下一窗补飞，不插入普通轻母的 200 tick 放飞。 */
    public int openWindow(boolean tutorial, int interval, int capacity, Predicate<UUID> presentOrTracked) {
        state.putInt("Remaining", tutorial ? TUTORIAL_INTERVAL : interval);
        // 教学窗可同时出两型，上一窗只剩一架可用时也不应改变本窗的首飞优先级。
        if (tutorial) state.remove("Flown");
        // 不把区块暂时卸载或快照分批恢复当作击落。母舰不在场而错过回收回调时，
        // 只有连续多个窗口都找不到该机、也没有它的战斗区块票登记，才收回孤立占位。
        int occupied = 0;
        for (int i = 0; i < MAX_SLOTS; i++) {
            String key = "Slot" + i;
            if (!state.hasUUID(key)) continue;
            String missing = "Missing" + i;
            if (presentOrTracked.test(state.getUUID(key))) {
                state.remove(missing);
            } else if (state.getInt(missing) + 1 >= MISSING_WINDOWS) {
                state.remove(key);
                state.remove(missing);
                continue;
            } else {
                state.putInt(missing, state.getInt(missing) + 1);
            }
            occupied++;
        }
        // 满库只保留下一次低频失联检查。普通航母已有就绪资格，释放任一机位即可飞。
        state.putBoolean("WaitingForSlot", !tutorial && occupied >= capacity);
        return Math.min(tutorial ? 2 : 1, Math.max(0, capacity - occupied));
    }

    /** 生成被取消不是成功出击；教学关只按窗口开放，不在窗间补发。 */
    public void launchFailed(boolean tutorial) {
        if (!tutorial) state.putInt("Remaining", 0);
    }

    /** 优先本轮还没出动的空位，防止某一型返航快、连续补飞而饿死其他机型。 */
    int nextSlot(Wing wing, int capacity, BooleanSupplier enemyAircraft) {
        int occupied = 0;
        int free = 0;
        for (int i = 0; i < wing.size; i++) {
            if (state.hasUUID("Slot" + i)) occupied++;
            else free |= 1 << i;
        }
        if (occupied >= capacity || free == 0) return -1;
        int candidates = free & ~state.getInt("Flown");
        if (candidates == 0) {
            state.remove("Flown");
            candidates = free;
        }
        int fighterMask = (1 << wing.fighters) - 1;
        int fighters = candidates & fighterMask;
        int strikes = candidates & ~fighterMask;
        // 只有两类都能起飞才查敌机，一窗最多扫描一次。
        return Integer.numberOfTrailingZeros(strikes == 0 || fighters != 0 && enemyAircraft.getAsBoolean()
                ? fighters : strikes);
    }

    /** 入场事件可能立即查询母舰，须在 addFreshEntity 前登记，失败则撤销。 */
    void reserve(int slot, UUID id) {
        state.putUUID("Slot" + slot, id);
    }

    void launched(int slot) {
        state.putInt("Flown", state.getInt("Flown") | (1 << slot));
    }

    public boolean contains(UUID id) {
        return find(id) >= 0;
    }

    public void release(UUID id) {
        int slot = find(id);
        if (slot < 0) return;
        state.remove("Slot" + slot);
        state.remove("Missing" + slot);
        if (state.getBoolean("WaitingForSlot")) {
            state.remove("WaitingForSlot");
            state.putInt("Remaining", 0);
        }
    }

    private int find(UUID id) {
        for (int i = 0; i < MAX_SLOTS; i++) {
            String key = "Slot" + i;
            if (state.hasUUID(key) && state.getUUID(key).equals(id)) return i;
        }
        return -1;
    }
}
