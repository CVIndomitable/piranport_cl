package com.piranport.skill;

import static com.piranport.config.ModEquipmentConfig.FOLLOWERS_ENABLED;

import com.piranport.combat.TransformationManager;
import com.piranport.item.ShipCoreItem;
import com.piranport.item.ShipGirlCoreItem;
import com.piranport.npc.shipgirl.ShipGirlEntity;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.List;

public final class SkillEnchantments {
    public static final TagKey<Enchantment> SKILLS = TagKey.create(Registries.ENCHANTMENT,
            ResourceLocation.fromNamespaceAndPath("piranportr", "skills"));

    private SkillEnchantments() {}

    public static <T> List<T> singleOffer(List<T> selected) {
        return selected.size() <= 1 ? selected : List.of(selected.getFirst());
    }

    public static boolean isCarrier(ItemStack stack) {
        return stack.getItem() instanceof ShipCoreItem || FOLLOWERS_ENABLED.get() && stack.getItem() instanceof ShipGirlCoreItem;
    }

    public static boolean hasSkill(ItemStack stack) {
        return EnchantmentHelper.getEnchantmentsForCrafting(stack).keySet().stream().anyMatch(skill -> skill.is(SKILLS));
    }

    public static boolean has(Entity entity, String skill) {
        return ResourceLocation.fromNamespaceAndPath("piranportr", "skill_" + skill).equals(activeSkill(entity));
    }

    static ResourceLocation activeSkill(Entity entity) {
        ItemEnchantments enchantments;
        if (entity instanceof Player player && player.isAlive() && !player.isSpectator()) {
            enchantments = TransformationManager.findTransformedCore(player).getEnchantments();
        } else if (entity instanceof ShipGirlEntity girl && FOLLOWERS_ENABLED.get() && girl.isAlive()) {
            enchantments = girl.growthEnchantments();
        } else {
            return null;
        }
        return enchantments.keySet().stream().filter(holder -> holder.is(SKILLS))
                .flatMap(holder -> holder.unwrapKey().stream()).map(key -> key.location())
                .min(ResourceLocation::compareTo).orElse(null);
    }

    public static ItemStack rollBook(RegistryAccess registries, RandomSource random) {
        var pool = registries.registryOrThrow(Registries.ENCHANTMENT).getTag(SKILLS).stream()
                .flatMap(skills -> skills.stream()).toList();
        if (pool.isEmpty()) return ItemStack.EMPTY;
        return EnchantedBookItem.createForEnchantment(new EnchantmentInstance(pool.get(random.nextInt(pool.size())), 1));
    }
}
