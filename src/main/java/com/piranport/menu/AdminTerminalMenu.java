package com.piranport.menu;

import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.instance.InstanceMaintenance;
import com.piranport.dungeon.saved.DungeonRaftRewards;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** 原版六行菜单。图标仅作按钮，服务端按当前页的 UUID 处理操作。 */
public final class AdminTerminalMenu extends ChestMenu {
    private static final int[] FILTERS = {7, 30, 90};
    private static final int PAGE_SIZE = 36;
    private final ServerPlayer owner;
    private final UUID[] rows = new UUID[PAGE_SIZE];
    private int page, pages, days = 30;
    private UUID selected;
    private long visit;
    private int confirmAfter;

    public AdminTerminalMenu(int id, Inventory inventory, ServerPlayer owner) {
        super(MenuType.GENERIC_9x6, id, inventory, new SimpleContainer(54), 6);
        this.owner = owner;
        render();
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("admin.piranport." + key, args);
    }

    private void button(int slot, Item icon, Component name, Component... lines) {
        var stack = new ItemStack(icon);
        stack.set(DataComponents.CUSTOM_NAME, name);
        stack.set(DataComponents.LORE, new ItemLore(List.of(lines)));
        getContainer().setItem(slot, stack);
    }

    private void showInstance(int slot, DungeonInstance instance, long now) {
        var pos = instance.getLecternPos();
        var completed = instance.getState() == DungeonInstance.State.COMPLETED;
        button(slot, completed ? Items.WRITTEN_BOOK : Items.BOOK,
                text("instance", instance.getStageId(), instance.getInstanceIndex()),
                text("idle", InstanceMaintenance.idleDays(instance, now), text(completed ? "completed" : "unfinished")),
                text("members", instance.getPlayerUuids().size(), instance.getClearedNodes().size()),
                text("unclaimed", DungeonRaftRewards.get(owner.serverLevel()).unclaimed(instance.getInstanceId())),
                text("anchor", instance.getLecternDimension() == null ? "-" : instance.getLecternDimension(),
                        pos == null ? "-" : pos.toShortString()), Component.literal(instance.getInstanceId().toString()));
    }

    private void render() {
        selected = null;
        Arrays.fill(rows, null);
        getContainer().clearContent();
        long now = System.currentTimeMillis();
        var all = DungeonInstanceManager.get(owner.serverLevel()).getAllInstances();
        var candidates = all.stream().filter(i -> InstanceMaintenance.idleDays(i, now) >= days)
                .sorted(Comparator.comparingLong(DungeonInstance::lastVisit)
                        .thenComparingInt(DungeonInstance::getInstanceIndex)).toList();
        pages = Math.max(1, (candidates.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.min(page, pages - 1);
        for (int n = 0; n < FILTERS.length; n++) {
            int filter = FILTERS[n];
            button(n, days == filter ? Items.LIME_DYE : Items.GRAY_DYE, text("filter", filter));
        }
        button(4, Items.CLOCK, text("summary", candidates.size(), all.size()), text("hint"), text("retention"));
        button(8, Items.SPYGLASS, text("refresh"));
        if (candidates.isEmpty()) button(22, Items.PAPER, text("empty"), text("retention"));
        for (int n = 0; n < PAGE_SIZE && page * PAGE_SIZE + n < candidates.size(); n++) {
            var instance = candidates.get(page * PAGE_SIZE + n);
            rows[n] = instance.getInstanceId();
            showInstance(n + 9, instance, now);
        }
        if (page > 0) button(45, Items.ARROW, text("prev"));
        button(49, Items.MAP, text("page", page + 1, pages));
        if (page + 1 < pages) button(53, Items.ARROW, text("next"));
    }

    private void review(UUID id) {
        var instance = DungeonInstanceManager.get(owner.serverLevel()).getInstance(id);
        if (instance == null) { render(); return; }
        selected = id;
        visit = instance.lastVisit();
        confirmAfter = owner.server.getTickCount() + 20;
        getContainer().clearContent();
        showInstance(13, instance, System.currentTimeMillis());
        button(29, Items.LIME_WOOL, text("back"));
        button(31, Items.BARRIER, text("warning"), text("loss"), text("terrain"));
        if (InstanceMaintenance.available(owner, instance, days, visit)) {
            button(33, Items.RED_WOOL, text("confirm", instance.getStageId(), instance.getInstanceIndex())
                    .copy().withStyle(ChatFormatting.RED), text("loss"), text("delay"));
        } else {
            button(33, Items.IRON_BARS, text("protected"));
            confirmAfter = -1;
        }
    }

    @Override public boolean stillValid(Player player) {
        return owner == player && InstanceMaintenance.authorized(owner);
    }

    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }

    @Override public void clicked(int slot, int mouse, ClickType type, Player player) {
        if (!stillValid(player)) { owner.closeContainer(); return; }
        if (type == ClickType.PICKUP && mouse == 0 && slot >= 0 && slot < 54 && getCarried().isEmpty()) {
            if (selected != null) {
                if (slot == 29) render();
                else if (slot == 33 && confirmAfter >= 0 && owner.server.getTickCount() >= confirmAfter) {
                    boolean removed = InstanceMaintenance.purge(owner, selected, days, visit);
                    owner.displayClientMessage(text(removed ? "removed" : "changed", selected.toString()), false);
                    render();
                }
            } else if (slot < FILTERS.length) {
                days = FILTERS[slot];
                page = 0;
                render();
            } else if (slot >= 9 && slot < 45 && rows[slot - 9] != null) review(rows[slot - 9]);
            else if (slot == 8) render();
            else if (slot == 45 && page > 0) { page--; render(); }
            else if (slot == 53 && page + 1 < pages) { page++; render(); }
        }
        sendAllDataToRemote();
    }
}
