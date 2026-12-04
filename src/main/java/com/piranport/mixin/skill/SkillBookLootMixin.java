package com.piranport.mixin.skill;

import com.piranport.skill.SkillEnchantments;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.function.Consumer;

@Mixin(LootTable.class)
abstract class SkillBookLootMixin {
    @Shadow public abstract ResourceLocation getLootTableId();

    @ModifyVariable(method = "getRandomItemsRaw(Lnet/minecraft/world/level/storage/loot/LootContext;Ljava/util/function/Consumer;)V",
            at = @At("HEAD"), argsOnly = true)
    private Consumer<ItemStack> piranport$rollSkillBook(Consumer<ItemStack> output, LootContext context) {
        ResourceLocation id = getLootTableId();
        if (ResourceLocation.withDefaultNamespace("gameplay/fishing/treasure").equals(id)) {
            // 原版钓鱼先抽中宝藏子表，宝藏生成后才掷替换概率。
            return treasure -> {
                ItemStack skill = piranport$roll(context, 0.05F);
                output.accept(skill.isEmpty() ? treasure : skill);
            };
        }
        if (ResourceLocation.fromNamespaceAndPath("piranport", "chests/abyssal_base_rare").equals(id)) {
            ItemStack skill = piranport$roll(context, 0.15F);
            if (!skill.isEmpty()) output.accept(skill);
        }
        return output;
    }

    @Unique
    private static ItemStack piranport$roll(LootContext context, float probability) {
        return context.getRandom().nextFloat() < probability
                ? SkillEnchantments.rollBook(context.getLevel().registryAccess(), context.getRandom())
                : ItemStack.EMPTY;
    }
}
