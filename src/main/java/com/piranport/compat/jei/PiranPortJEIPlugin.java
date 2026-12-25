package com.piranport.compat.jei;

import com.piranport.PiranPort;
import com.piranport.ammo.AmmoCategory;
import com.piranport.ammo.AmmoRecipeRegistry;
import com.piranport.crafting.WeaponWorkbenchRecipeRegistry;
import com.piranport.crafting.WeaponWorkbenchTabs;
import com.piranport.dungeon.key.DungeonKeyItem;
import com.piranport.registry.ModBlocks;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

@JeiPlugin
public class PiranPortJEIPlugin implements IModPlugin {
    private static final ResourceLocation UID =
            ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "jei_plugin");

    @Override
    public ResourceLocation getPluginUid() { return UID; }

    @Override
    public void registerItemSubtypes(mezz.jei.api.registration.ISubtypeRegistration registration) {
        // 主线关卡钥匙是 30 个独立物品，关卡由物品类型决定；通用活动钥匙仍按组件里的
        // stage 区分，避免不同的活动关卡在 JEI 中被错误去重。
        registration.registerSubtypeInterpreter(com.piranport.registry.ModItems.DUNGEON_KEY.get(),
                (stack, context) -> {
                    String stageId = DungeonKeyItem.getStageId(stack);
                    return stageId.isEmpty() ? "unassigned" : stageId;
                });
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        var guiHelper = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(
                new AmmoWorkbenchRecipeCategory(guiHelper),
                new WeaponWorkbenchRecipeCategory(guiHelper)
        );
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        com.piranport.client.SurvivalSources.forEach((stack, lines) ->
                registration.addIngredientInfo(stack, mezz.jei.api.constants.VanillaTypes.ITEM_STACK, lines));
        // 弹药合成台配方来自硬编码注册表。按 AmmoCategory 枚举顺序注册全部类别，
        // 使 JEI 里的分组顺序与合成台标签页一致（炮弹→鱼雷→航弹→深弹→导弹）。
        // 新增类别时只要加进枚举就会自动出现在 JEI，不再需要改这里。
        List<AmmoWorkbenchJEIRecipe> ammoRecipes = new ArrayList<>();
        for (AmmoCategory category : AmmoCategory.values()) {
            AmmoRecipeRegistry.getRecipesForCategory(category).stream()
                    .map(AmmoWorkbenchJEIRecipe::fromAmmoRecipe)
                    .forEach(ammoRecipes::add);
        }
        registration.addRecipes(AmmoWorkbenchRecipeCategory.RECIPE_TYPE, ammoRecipes);

        // 武器制造台配方同样来自硬编码注册表。按页签 0..TAB_COUNT-1 顺序注册，
        // 使 JEI 的分组顺序与制造台页签一致（火炮→鱼雷→导弹→深弹→飞机→装备）。
        List<WeaponWorkbenchJEIRecipe> weaponRecipes = new ArrayList<>();
        for (int tab = 0; tab < WeaponWorkbenchTabs.TAB_COUNT; tab++) {
            WeaponWorkbenchRecipeRegistry.getRecipesForTab(tab).stream()
                    .map(WeaponWorkbenchJEIRecipe::fromRecipe)
                    .forEach(weaponRecipes::add);
        }
        registration.addRecipes(WeaponWorkbenchRecipeCategory.RECIPE_TYPE, weaponRecipes);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.AMMO_WORKBENCH.get()),
                AmmoWorkbenchRecipeCategory.RECIPE_TYPE);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.WEAPON_WORKBENCH.get()),
                WeaponWorkbenchRecipeCategory.RECIPE_TYPE);
    }
}
