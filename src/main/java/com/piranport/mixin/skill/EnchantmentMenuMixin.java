package com.piranport.mixin.skill;

import com.piranport.skill.SkillEnchantments;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(EnchantmentMenu.class)
abstract class EnchantmentMenuMixin {
    @Shadow @Final private RandomSource random;
    @Shadow @Final private DataSlot enchantmentSeed;
    @Shadow @Final private Container enchantSlots;
    @Shadow @Final public int[] costs;
    @Shadow @Final public int[] enchantClue;

    @Inject(method = "getEnchantmentList", at = @At("HEAD"), cancellable = true)
    private void piranport$selectSkill(RegistryAccess access, ItemStack stack, int slot, int cost,
                                     CallbackInfoReturnable<List<EnchantmentInstance>> result) {
        if (!SkillEnchantments.isCarrier(stack)) return;
        if (SkillEnchantments.hasSkill(stack)) {
            result.setReturnValue(List.of());
            return;
        }
        random.setSeed((long) enchantmentSeed.get() + slot);
        var candidates = access.registryOrThrow(Registries.ENCHANTMENT).getTag(SkillEnchantments.SKILLS).stream()
                .flatMap(skills -> skills.stream());
        result.setReturnValue(SkillEnchantments.singleOffer(
                EnchantmentHelper.selectEnchantment(random, stack, cost, candidates)));
    }

    @Inject(method = "slotsChanged", at = @At("RETURN"))
    private void piranport$clearUnavailableOffers(Container inventory, CallbackInfo callback) {
        if (inventory != enchantSlots || !SkillEnchantments.isCarrier(inventory.getItem(0))) return;
        for (int slot = 0; slot < costs.length; slot++) {
            if (enchantClue[slot] < 0) costs[slot] = 0;
        }
        ((EnchantmentMenu) (Object) this).broadcastChanges();
    }
}
