package com.piranport.client;

import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.Set;

enum PortChapter {
    CORE("core", "piranport:small_ship_core", "Cores and Rigging",
            "Explore transformation, weight, upgrades, outfits and shipgirl orders."),
    LIFE("life", "piranport_daily:cooking_pot", "Harbor Life",
            "Grow rice, harvest tea, collect salt and prepare meals."),
    SUPPLY("supply", "piranport:reload_facility", "Production and Supply",
            "Explore workbenches, the reload facility and harbor trades."),
    GUNS("guns", "piranport:single_small_gun", "Guns and Shells",
            "Explore gun controls, the shell selection wheel and the aiming view."),
    ORDNANCE("ordnance", "piranport:torpedo_533mm", "Torpedoes and Missiles",
            "Browse torpedo types, reload rules and automatic air defense."),
    AIR("air", "piranport:f4f_wildcat", "Carrier Aviation",
            "Explore aircraft servicing, sortie supplies and attack runs."),
    DETECTION("detection", "piranport:standard_surface_radar", "Detection and Fire Control",
            "Explore radar, sonar and the fire control display."),
    DEFENSE("defense", "piranport:fire_extinguisher", "ASW and Damage Control",
            "Explore submarine detection, smoke screens and damage control."),
    DUNGEON("dungeon", "piranport:dungeon_lectern", "Sea Zones and Dungeons",
            "Explore the lectern, stage keys, branching routes and checkpoints."),
    COFFEE("coffee", "piranport_daily:grinder", "Harbor Coffee",
            "Explore grinding, brewing and milk preparation."),
    RESOURCES("resources", "piranport_daily:chorus_tree_leaf_pile", "Resource Trees and Leaf Piles",
            "Browse resource tree leaves and their leaf piles.");

    final ResourceLocation id;
    private final ResourceLocation icon;
    private final String title;
    private final String description;

    PortChapter(String path, String icon, String title, String description) {
        this.id = ResourceLocation.fromNamespaceAndPath("piranport", path);
        this.icon = ResourceLocation.parse(icon);
        this.title = title;
        this.description = description;
    }

    void register(PonderTagRegistrationHelper<ResourceLocation> helper, Set<ResourceLocation> items) {
        // 附属可能只注册了部分设备，图标回退到本章第一个有效入口。
        ResourceLocation main = items.contains(icon) ? icon : items.iterator().next();
        // 仅用作图标，物品仍在网格内；独立主按钮会在钥匙等满行章节中被挤出屏幕。
        helper.registerTag(id).title(title).description(description)
                .item(BuiltInRegistries.ITEM.get(main), true, false).addToIndex().register();
        items.forEach(item -> helper.addTagToComponent(item, id));
    }
}
