package com.piranport.dungeon.event;

import com.piranport.PiranPort;
import com.piranport.dungeon.data.NodeData;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class RewardDispatcher {
    private RewardDispatcher() {}

    static void distribute(NodeData.NodeType type, List<ItemStack> items, Consumer<ItemStack> inventory,
                           Consumer<List<ItemStack>> raft) {
        if (type == NodeData.NodeType.RESOURCE) items.forEach(inventory);
        else raft.accept(items);
    }

    static String supplyMessage(List<ItemStack> items, boolean operator) {
        if (items.isEmpty()) return "dungeon.piranportr.resource_empty";
        return operator ? "dungeon.piranportr.resource_collected" : "dungeon.piranportr.resource_teammate";
    }

    static int quantity(int base, double scale) {
        return (int) Math.floor(base * scale);
    }

    public static List<ItemStack> rollShare(List<NodeData.RewardEntry> rewards, double scale, RandomSource random) {
        List<ItemStack> stacks = new ArrayList<>();
        for (NodeData.RewardEntry reward : rewards) {
            if (reward.chance() < 1.0f && random.nextFloat() >= reward.chance()) continue;
            Item item = reward.resolvedItem();
            if (item == null) {
                PiranPort.LOGGER.warn("副本奖励物品未注册，已跳过发放: {}", reward.item());
                continue;
            }
            int count = quantity(reward.count(), scale);
            int limit = item.getDefaultInstance().getMaxStackSize();
            while (count > 0) {
                int batch = Math.min(count, limit);
                stacks.add(new ItemStack(item, batch));
                count -= batch;
            }
        }
        return stacks;
    }
}
