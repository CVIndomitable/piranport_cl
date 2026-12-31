package com.piranport.menu;

import static com.piranport.config.ModEquipmentConfig.FOLLOWERS_ENABLED;

import com.piranport.config.ConfigToolPermissions;
import com.piranport.item.ShipGirlCoreItem;
import com.piranport.npc.shipgirl.ShipGirlRoster;
import com.piranport.registry.ModMenuTypes;
import net.minecraft.network.chat.Component;
import com.piranport.terminal.TerminalParametersSavedData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/** 服务端决定本次终端会话的权限，普通检查不下发编辑目录。 */
public class DebugTerminalMenu extends AbstractContainerMenu {

    public static final int REPORT = 0;
    public static final int GIVE_CORE = 1;
    private final boolean admin;

    /** 客户端构造函数（从网络） */
    public DebugTerminalMenu(int containerId, Inventory playerInventory, FriendlyByteBuf extraData) {
        this(containerId, playerInventory, extraData.readBoolean());
    }

    /** 服务端构造函数 */
    public DebugTerminalMenu(int containerId, Inventory playerInventory, boolean admin) {
        super(ModMenuTypes.DEBUG_TERMINAL_MENU.get(), containerId);

        this.admin = admin;
        if (admin && playerInventory.player instanceof net.minecraft.server.level.ServerPlayer sp) {
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(sp,
                    com.piranport.network.SyncTerminalParametersPayload.from(
                            TerminalParametersSavedData.get(sp.serverLevel()), ""));
        }
    }

    public boolean isAdmin() {
        return admin;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer sp)
                || !stillValid(sp)) return false;
        if (button == GIVE_CORE && admin && FOLLOWERS_ENABLED.get()) {
            if (sp.getInventory().getFreeSlot() < 0) {
                sp.displayClientMessage(Component.translatable("gui.piranportr.debug_terminal.core_full"), true);
                return false;
            }
            ItemStack core = ShipGirlCoreItem.create(ShipGirlRoster.roll(sp.getRandom()), sp.getUUID());
            return sp.getInventory().add(core);
        }
        if (button != REPORT) return false;
        com.piranport.terminal.TerminalConfigReport.send(sp);
        return true;
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        if (player.level().isClientSide()) {
            return true;
        }
        // 联机掉权限后菜单自动关闭，避免开着的终端继续改数。
        return player.isHolding(com.piranport.registry.ModItems.DEBUG_TERMINAL.get())
                && admin == ConfigToolPermissions.canUse(player);
    }
}
