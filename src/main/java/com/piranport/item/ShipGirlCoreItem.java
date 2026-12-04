package com.piranport.item;

import com.piranport.npc.follower.DungeonFollowerManager;
import com.piranport.npc.follower.ShipGirlProgressionManager;
import com.piranport.npc.shipgirl.ShipGirlEntity;
import com.piranport.npc.shipgirl.ShipGirlRoster;
import com.piranport.registry.ModDataComponents;
import com.piranport.registry.ModEntityTypes;
import com.piranport.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;

import java.util.UUID;

public final class ShipGirlCoreItem extends Item {
    public ShipGirlCoreItem(Properties properties) {
        super(properties);
    }

    public static ItemStack create(ShipGirlRoster character, UUID owner) {
        CompoundTag data = new CompoundTag();
        data.putString("Character", character.id());
        data.putUUID("Owner", owner);
        data.putUUID("Identity", UUID.randomUUID());
        data.putInt("Level", 1);
        data.putFloat("Health", (float) character.hull().health(1));
        return stack(data, ItemEnchantments.EMPTY);
    }

    public static ItemStack stack(CompoundTag data, ItemEnchantments enchantments) {
        ItemStack stack = new ItemStack(ModItems.SHIPGIRL_CORE.get());
        stack.set(ModDataComponents.SHIPGIRL_STATE.get(), CustomData.of(data));
        stack.set(DataComponents.ENCHANTMENTS, enchantments);
        return stack;
    }

    @Override
    public int getEnchantmentValue() { return 15; }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return stack.has(ModDataComponents.SHIPGIRL_STATE.get())
                && !com.piranport.skill.SkillEnchantments.hasSkill(stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        var data = stack.get(ModDataComponents.SHIPGIRL_STATE.get());
        if (data == null) return super.getName(stack);
        var character = ShipGirlRoster.byId(data.copyTag().getString("Character"));
        return character == null ? super.getName(stack) : Component.translatable("item.piranport.named_shipgirl_core",
                Component.translatable("shipgirl.piranport." + character.id()));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        var stored = stack.get(ModDataComponents.SHIPGIRL_STATE.get());
        if (player == null || stored == null || !context.getLevel().dimension().equals(Level.OVERWORLD)) return InteractionResult.PASS;
        CompoundTag data = stored.copyTag();
        if (!data.hasUUID("Owner") || !data.getUUID("Owner").equals(player.getUUID()) || !data.hasUUID("Identity")) {
            return InteractionResult.FAIL;
        }
        if (!(context.getLevel() instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;
        if (ShipGirlRoster.byId(data.getString("Character")) == null
                || DungeonFollowerManager.ownedOutsideDungeon(serverPlayer).size() >= ShipGirlProgressionManager.maxFollowers()
                || level.getEntity(data.getUUID("Identity")) != null) return InteractionResult.FAIL;
        ShipGirlEntity girl = ModEntityTypes.SHIP_GIRL.get().create(level);
        if (girl == null) return InteractionResult.FAIL;
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        girl.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), 0);
        girl.loadGrowth(data, stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY));
        if (!level.noCollision(girl) || !level.addFreshEntity(girl)) {
            player.displayClientMessage(Component.translatable("message.piranport.ship_girl_contract_no_space"), true);
            return InteractionResult.FAIL;
        }
        stack.shrink(1);
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, net.minecraft.world.entity.item.ItemEntity entity) {
        entity.setUnlimitedLifetime();
        return false;
    }

    @Override
    public boolean canBeHurtBy(ItemStack stack, net.minecraft.world.damagesource.DamageSource source) {
        return !source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION);
    }
}
