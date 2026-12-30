package com.piranport.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.piranport.client.SkillBookLessons;
import net.createmod.ponder.foundation.PonderTooltipHandler;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = PonderTooltipHandler.class, remap = false)
public abstract class SkillBookTooltipMixin {
    // 原生查询只看物品 ID。技能附魔书需要额外读取栈上存储的附魔。
    @ModifyExpressionValue(method = "updateHovered", at = @At(value = "INVOKE",
            target = "Lnet/createmod/ponder/api/registration/SceneRegistryAccess;doScenesExistForId(Lnet/minecraft/resources/ResourceLocation;)Z"))
    private static boolean piranport$hasSkillLesson(boolean original, ItemStack stack) {
        return original || SkillBookLessons.find(stack) != null;
    }
}
