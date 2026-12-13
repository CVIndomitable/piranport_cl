package com.piranport.compat.jei;

import com.piranport.PiranPort;
import com.piranport.ammo.AmmoCategory;
import com.piranport.ammo.AmmoRecipeRegistry;
import com.piranport.crafting.WeaponWorkbenchRecipeRegistry;
import com.piranport.crafting.WeaponWorkbenchTabs;
import com.piranport.dungeon.key.DungeonKeyItem;
import com.piranport.menu.CookingPotMenu;
import com.piranport.menu.StoneMillMenu;
import com.piranport.recipe.CookingPotRecipe;
import com.piranport.recipe.CuttingBoardRecipe;
import com.piranport.recipe.StoneMillRecipe;
import com.piranport.registry.ModBlocks;
import com.piranport.registry.ModMenuTypes;
import com.piranport.registry.ModRecipeTypes;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;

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
                new CookingPotRecipeCategory(guiHelper),
                new StoneMillRecipeCategory(guiHelper),
                new CuttingBoardRecipeCategory(guiHelper),
                new AmmoWorkbenchRecipeCategory(guiHelper),
                new WeaponWorkbenchRecipeCategory(guiHelper)
        );
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        com.piranport.client.SurvivalSources.forEach((stack, lines) ->
                registration.addIngredientInfo(stack, mezz.jei.api.constants.VanillaTypes.ITEM_STACK, lines));
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        RecipeManager rm = level.getRecipeManager();

        registration.addRecipes(CookingPotRecipeCategory.RECIPE_TYPE,
                rm.getAllRecipesFor(ModRecipeTypes.COOKING_POT_TYPE.get())
                        .stream().map(RecipeHolder::value).toList());

        registration.addRecipes(StoneMillRecipeCategory.RECIPE_TYPE,
                rm.getAllRecipesFor(ModRecipeTypes.STONE_MILL_TYPE.get())
                        .stream().map(RecipeHolder::value).toList());

        registration.addRecipes(CuttingBoardRecipeCategory.RECIPE_TYPE,
                rm.getAllRecipesFor(ModRecipeTypes.CUTTING_BOARD_TYPE.get())
                        .stream().map(RecipeHolder::value).toList());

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
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.COOKING_POT.get()),
                CookingPotRecipeCategory.RECIPE_TYPE);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.STONE_MILL.get()),
                StoneMillRecipeCategory.RECIPE_TYPE);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.CUTTING_BOARD.get()),
                CuttingBoardRecipeCategory.RECIPE_TYPE);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.AMMO_WORKBENCH.get()),
                AmmoWorkbenchRecipeCategory.RECIPE_TYPE);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.WEAPON_WORKBENCH.get()),
                WeaponWorkbenchRecipeCategory.RECIPE_TYPE);
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        // 烹饪锅：输入槽 0-8，玩家背包从槽 10 开始，共 36 槽
        registration.addRecipeTransferHandler(CookingPotMenu.class,
                ModMenuTypes.COOKING_POT_MENU.get(),
                CookingPotRecipeCategory.RECIPE_TYPE,
                0, 9, 10, 36);

        // 石磨：输入槽 0-3，玩家背包从槽 6 开始，共 36 槽
        registration.addRecipeTransferHandler(StoneMillMenu.class,
                ModMenuTypes.STONE_MILL_MENU.get(),
                StoneMillRecipeCategory.RECIPE_TYPE,
                0, 4, 6, 36);
    }
}
