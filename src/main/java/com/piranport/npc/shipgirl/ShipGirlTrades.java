package com.piranport.npc.shipgirl;

import com.piranport.registry.ModItems;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.Optional;

/** 只构建初始交易，已成交次数仍由实体保存。 */
final class ShipGirlTrades {
    private ShipGirlTrades() {}

    static MerchantOffers createOffers(int rapport) {
        MerchantOffers result = new MerchantOffers();
        result.add(new MerchantOffer(
                new ItemCost(Items.BOOK, 1),
                new ItemStack(ModItems.EXP_SHELL.get(), 1),
                16, 4, 0.05f));
        result.add(new MerchantOffer(
                new ItemCost(ModItems.RAW_ALUMINUM.get(), 8),
                Optional.of(new ItemCost(Items.BOOK, 1)),
                new ItemStack(ModItems.REPAIR_KIT.get(), 1),
                6, 8, 0.05f));
        result.add(new MerchantOffer(
                new ItemCost(ModItems.FUEL.get(), 3),
                new ItemStack(ModItems.FUEL.get(), 2),
                12, 3, 0.05f));
        result.add(new MerchantOffer(
                new ItemCost(Items.PAPER, 12),
                Optional.of(new ItemCost(Items.BOOK, 1)),
                new ItemStack(ModItems.FLAG_J.get(), 1),
                4, 6, 0.05f));
        result.add(new MerchantOffer(
                new ItemCost(ModItems.stageDungeonKey("1-1"), 1),
                Optional.of(new ItemCost(Items.BOOK, 1)),
                new ItemStack(ModItems.SHIP_GIRL_CONTRACT.get(), 1),
                2, 12, 0.05f));
        if (rapport >= 20) {
            result.add(new MerchantOffer(
                    new ItemCost(Items.BOOK, 1),
                    Optional.of(new ItemCost(ModItems.RAW_ALUMINUM.get(), 6)),
                    new ItemStack(ModItems.FUEL.get(), 4),
                    8, 6, 0.05f));
        }
        if (rapport >= 50) {
            result.add(new MerchantOffer(
                    new ItemCost(ModItems.EXP_SHELL.get(), 1),
                    Optional.of(new ItemCost(ModItems.RAW_ALUMINUM.get(), 8)),
                    new ItemStack(ModItems.REPAIR_KIT.get(), 2),
                    6, 8, 0.05f));
        }
        if (rapport >= 80) {
            result.add(new MerchantOffer(
                    new ItemCost(Items.BOOK, 2),
                    Optional.of(new ItemCost(ModItems.FLAG_J.get(), 1)),
                    new ItemStack(ModItems.SHIP_GIRL_CONTRACT.get(), 1),
                    2, 16, 0.05f));
        }
        return result;
    }
}
