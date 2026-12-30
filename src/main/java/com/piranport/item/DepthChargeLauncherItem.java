package com.piranport.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import com.piranport.component.WeaponCategory;
import com.piranport.platform.ClientHooks;
import com.piranport.registry.ModDataComponents;

import java.util.List;

/**
 * 深弹投射器 — 消耗深水炸弹向前投掷，不同型号有不同散布模式。
 * 标准型：1枚，直线；改良型：2枚，前后散布；先进型：3枚，三角形散布。
 */
public class DepthChargeLauncherItem extends Item {

    public enum SpreadPattern {
        /** 单发直投 */
        SINGLE,
        /** 两枚，一前一后 */
        FRONT_BACK,
        /** 三枚，三角形散布 */
        TRIANGLE
    }

    private final int chargeCount;
    private final int cooldownTicks;
    private final SpreadPattern spreadPattern;

    public DepthChargeLauncherItem(Properties properties, int chargeCount, int cooldownTicks,
                                    SpreadPattern spreadPattern) {
        super(properties);
        this.chargeCount = chargeCount;
        this.cooldownTicks = cooldownTicks;
        this.spreadPattern = spreadPattern;
    }

    public int getChargeCount() {
        return chargeCount;
    }

    public int getCooldownTicks() {
        return cooldownTicks;
    }

    /** 平时隐藏原版耐久条，避免盖住空膛/装填图标；只在损坏时显示空条。 */
    @Override
    public boolean isBarVisible(ItemStack stack) {
        return WeaponDurabilityBar.showWhenBroken(stack);
    }

    public SpreadPattern getSpreadPattern() {
        return spreadPattern;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity entity,
                              int slot, boolean selected) {
        com.piranport.combat.data.WeaponReloadLifecycle.tick(stack, level, entity, slot);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (ShipCoreCombat.tryFireFromInventory(level, player, hand)) {
            return InteractionResultHolder.consume(stack);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context,
                                List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        ExperienceShellItem.appendEnhancementTooltip(stack, tooltipComponents);
        if (WeaponDurabilityBar.isBroken(stack)) {
            tooltipComponents.add(Component.translatable("tooltip.piranportr.weapon.damaged")
                    .withStyle(ChatFormatting.RED));
        }

        WeaponCategory cat = stack.get(ModDataComponents.WEAPON_CATEGORY.get());
        if (cat != null) {
            tooltipComponents.add(Component.translatable("tooltip.piranportr.weapon_category." + cat.getSerializedName())
                    .withStyle(ChatFormatting.DARK_GREEN));
        }
        if (ClientHooks.isClient()) {
            if (ClientHooks.hasShiftDown()) {
                tooltipComponents.add(Component.translatable("tooltip.piranportr.dc_launcher.count", chargeCount)
                        .withStyle(ChatFormatting.AQUA));
                String patternKey = switch (spreadPattern) {
                    case SINGLE -> "tooltip.piranportr.dc_launcher.pattern.single";
                    case FRONT_BACK -> "tooltip.piranportr.dc_launcher.pattern.front_back";
                    case TRIANGLE -> "tooltip.piranportr.dc_launcher.pattern.triangle";
                };
                tooltipComponents.add(Component.translatable(patternKey).withStyle(ChatFormatting.GRAY));
                tooltipComponents.add(Component.translatable("tooltip.piranportr.cooldown",
                        String.format("%.1f", cooldownTicks / 20.0)).withStyle(ChatFormatting.YELLOW));
                if (stack.isDamageableItem()) {
                    tooltipComponents.add(Component.translatable("tooltip.piranportr.durability",
                            stack.getMaxDamage() - stack.getDamageValue(), stack.getMaxDamage())
                            .withStyle(ChatFormatting.GREEN));
                }
            } else {
                tooltipComponents.add(Component.translatable("tooltip.piranportr.shift_for_details")
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        ShipCoreCombat.appendWeaponCooldownTooltip(stack, tooltipComponents);
    }
}
