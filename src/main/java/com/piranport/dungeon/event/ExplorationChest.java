package com.piranport.dungeon.event;

import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.List;

@EventBusSubscriber(modid = "piranportr")
public final class ExplorationChest {
    private ExplorationChest() {}

    public static BlockPos location(DungeonInstance instance) {
        if (!instance.pooled()) return null;
        return switch (instance.getStageId()) {
            case "6-2" -> instance.getNodeSpawnPos("D").offset(-71,6,-81);
            case "6-4" -> instance.getNodeSpawnPos("D").offset(-120,2,70);
            default -> null;
        };
    }

    public static boolean collect(ServerLevel level, Entity ship, List<ItemStack> items) {
        if (!DungeonNodeBoundary.applies(level) || !ship.getTags().contains("dungeon_node_D")) return false;
        var manager = DungeonInstanceManager.get(level);
        var instance = manager.at(ship.blockPosition());
        if (instance == null || location(instance) == null
                || !ship.getTags().contains("dungeon_instance_" + instance.getInstanceId())) return false;
        if (instance.exploration() == null) {
            var loot = NonNullList.withSize(27, ItemStack.EMPTY);
            for (int i=0; i<items.size(); i++) loot.set(i,items.get(i));
            instance.exploration(ContainerHelper.saveAllItems(new CompoundTag(), loot, level.registryAccess()));
            manager.setDirty();
        }
        return true;
    }

    @SubscribeEvent
    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        if (!DungeonNodeBoundary.applies(event.getLevel())
                || !event.getLevel().getBlockState(event.getPos()).is(net.minecraft.world.level.block.Blocks.BARREL)) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var manager = DungeonInstanceManager.get(player.serverLevel());
        var instance = manager.at(event.getPos());
        if (instance == null || !event.getPos().equals(location(instance))) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand()!=InteractionHand.MAIN_HAND || instance.exploration()==null
                || !instance.getClearedNodes().contains("D") || manager.getInstanceForPlayer(player)!=instance
                || !player.isAlive() || player.isSpectator() || !player.canInteractWithBlock(event.getPos(),0)) return;
        var chest = instance.explorationContainer(player.serverLevel());
        player.openMenu(new SimpleMenuProvider((id,inv,p) -> new TakeOnly(id,inv,chest),
                Component.translatable("container.barrel")));
    }

    public static final class TakeOnly extends ChestMenu {
        public TakeOnly(int id, Inventory inventory, Container chest) {
            super(MenuType.GENERIC_9x3, id, inventory, chest, 3);
        }

        @Override public void clicked(int slot, int button, ClickType type, Player player) {
            if (!stillValid(player) || player.isSpectator()) return;
            if (type==ClickType.QUICK_MOVE && slot>=0 && slot<27
                    || type==ClickType.PICKUP && (slot>=27 || slot==-999 || getCarried().isEmpty())) {
                super.clicked(slot,button,type,player);
            }
        }

        @Override public ItemStack quickMoveStack(Player player,int slot) {
            return slot>=0 && slot<27 && stillValid(player) ? super.quickMoveStack(player,slot) : ItemStack.EMPTY;
        }
    }
}
