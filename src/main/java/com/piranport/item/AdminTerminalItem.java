package com.piranport.item;

import com.piranport.dungeon.instance.InstanceMaintenance;
import com.piranport.menu.AdminTerminalMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class AdminTerminalItem extends Item {
    public AdminTerminalItem(Properties properties) { super(properties); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer operator) {
            if (!InstanceMaintenance.authorized(operator)) {
                operator.displayClientMessage(Component.translatable("admin.piranport.denied"), false);
                return InteractionResultHolder.fail(stack);
            }
            operator.openMenu(new SimpleMenuProvider((id, inventory, owner) ->
                    new AdminTerminalMenu(id, inventory, operator), stack.getHoverName()));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
