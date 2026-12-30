package com.piranport.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.piranport.client.SkillBookLessons;
import net.createmod.ponder.api.registration.SceneRegistryAccess;
import net.createmod.ponder.foundation.PonderScene;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(value = PonderUI.class, remap = false)
public abstract class SkillBookPonderMixin {
    // 只在持有完整物品栈的入口选择技能，普通附魔书仍由原有插件处理。
    @WrapOperation(method = {
            "of(Lnet/minecraft/world/item/ItemStack;)Lnet/createmod/ponder/foundation/ui/PonderUI;",
            "of(Lnet/minecraft/world/item/ItemStack;Lnet/createmod/ponder/foundation/PonderTag;)Lnet/createmod/ponder/foundation/ui/PonderUI;"
    }, at = @At(value = "INVOKE",
            target = "Lnet/createmod/ponder/api/registration/SceneRegistryAccess;compile(Lnet/minecraft/resources/ResourceLocation;)Ljava/util/List;"), require = 2)
    private static List<PonderScene> piranport$compileSkill(SceneRegistryAccess registry, ResourceLocation item,
            Operation<List<PonderScene>> original, @Local(argsOnly = true) ItemStack stack) {
        var skill = SkillBookLessons.find(stack);
        return skill == null ? original.call(registry, item)
                : registry.compile(List.of(skill.entry(item, stack)));
    }
}
