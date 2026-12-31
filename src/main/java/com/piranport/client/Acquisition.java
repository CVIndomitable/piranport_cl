package com.piranport.client;

import com.piranport.ammo.AmmoCategory;
import com.piranport.ammo.AmmoRecipeRegistry;
import com.piranport.crafting.WeaponWorkbenchRecipeRegistry;
import com.piranport.dungeon.event.MainlineRewardService;
import com.piranport.handler.VillagerTradeHandler;
import net.createmod.ponder.api.scene.PonderStoryBoard;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

final class Acquisition {
    static PonderStoryBoard story(ResourceLocation item) {
        String stage = MainlineRewardService.exampleRewardStage(item.getPath());
        return TutorialCardOverlay.wrap((scene, util) -> {
            String route;
            if (stage.isEmpty()) {
                route = route(item);
            } else {
                route = MainlineRewardService.hasMainlineBlueprint(item.getPath().replaceFirst("_blueprint$", ""))
                        && item.getPath().endsWith("_blueprint") ? "plan" : "boss";
            }
            var preview = route.equals("craft") ? CraftingPreview.prepare(item) : null;
            if (route.equals("craft") && preview == null) route = "missing";
            String id = "obtain_" + route;
            scene.title(id, "How to obtain");
            Deck deck = Deck.open(scene, util);
            if (preview != null) preview.accept(scene);
            deck.result(1, item.toString());
            deck.explain(2, 1, Component.translatable("piranportr.ponder." + id + ".text_1").getString());
            if (route.equals("trophy")) {
                deck.explain(2, 1, Component.translatable("piranportr.ponder.obtain_trophy.text_2").getString());
            }
            scene.markAsFinished();
        }, stage);
    }

    private static String route(ResourceLocation item) {
        String path = item.getPath();
        if (path.startsWith("dungeon_key_") && !path.equals("dungeon_key_1_1")) return "key";
        if (path.startsWith("skin_core_")) return "skin";
        if (path.endsWith("_blueprint") && !path.equals("creative_blueprint")) return "trade";
        if (path.startsWith("flag_") || path.startsWith("skin_pack_")) return "craft";
        return switch (path) {
            case "bauxite_ore", "raw_aluminum" -> "ore";
            case "aluminum_ingot" -> "ingot";
            case "fuel" -> "fuel";
            case "dungeon_key_1_1" -> "first";
            case "creative_blueprint", "debug_terminal" -> "creative";
            case "hentai_trophy" -> "trophy";
            case "quick_repair" -> "repair";
            case "small_ship_core", "medium_ship_core", "large_ship_core", "submarine_ship_core",
                    "fleet_station", "ammo_workbench", "weapon_workbench", "reload_facility", "blueprint_chest",
                    "dungeon_lectern", "navigation_compass", "town_scroll", "aluminum_block", "smoke_candle",
                    "fire_extinguisher", "flare_launcher" -> "craft";
            default -> equipment(item);
        };
    }

    // 在实际播放时才访问工作台，避免注册教程时提前初始化配方。
    private static String equipment(ResourceLocation id) {
        var item = PortScenes.item(id.toString()).getItem();
        if (VillagerTradeHandler.SPECIAL_WEAPONS.contains(id.getPath())) return "special";
        for (var category : AmmoCategory.values()) {
            for (var recipe : AmmoRecipeRegistry.getRecipesForCategory(category)) {
                if (recipe.resultItem().get() == item) return "ammo";
            }
        }
        for (var recipe : WeaponWorkbenchRecipeRegistry.getAllRecipes()) {
            if (recipe.result() == item) return "weapon";
        }
        return "other";
    }
}
