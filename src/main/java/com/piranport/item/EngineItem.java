package com.piranport.item;

import com.piranport.component.EquipmentTier;
import com.piranport.component.WeaponCategory;
import com.piranport.platform.ClientHooks;
import com.piranport.registry.ModDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class EngineItem extends Item {
    private final double speedBonus;
    private final int weight;

    private final EquipmentTier tier;

    public EngineItem(Properties properties, double speedBonus, int weight) {
        this(properties, speedBonus, weight, null);
    }

    public EngineItem(Properties properties, double speedBonus, int weight, EquipmentTier tier) {
        super(properties);
        this.speedBonus = speedBonus;
        this.weight = weight;
        this.tier = tier;
    }

    public double getSpeedBonus() { return speedBonus; }
    public int getWeight() { return weight; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        if (tier != null) tooltip.add(tier.tooltip());
        WeaponCategory cat = stack.get(ModDataComponents.WEAPON_CATEGORY.get());
        if (cat != null) {
            tooltip.add(Component.translatable("tooltip.piranportr.weapon_category." + cat.getSerializedName())
                    .withStyle(ChatFormatting.DARK_GREEN));
        }
        if (ClientHooks.isClient()) {
            if (ClientHooks.hasShiftDown()) {
                tooltip.add(Component.translatable("tooltip.piranportr.engine.speed_bonus",
                        String.format("%.0f", speedBonus * 100)).withStyle(ChatFormatting.GREEN));
            } else {
                tooltip.add(Component.translatable("tooltip.piranportr.shift_for_details")
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
        }
    }
}
