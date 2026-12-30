package com.piranport.client;

import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.Set;

enum PortChapter {
    CORE("core", "piranportr:small_ship_core", "Cores and Rigging",
            "Explore transformation, weight, upgrades, outfits and shipgirl orders."),
    SUPPLY("supply", "piranportr:reload_facility", "Production and Supply",
            "Explore workbenches, the reload facility and harbor trades."),
    GUNS("guns", "piranportr:single_small_gun", "Guns and Shells",
            "Explore gun controls, the shell selection wheel and the aiming view."),
    ORDNANCE("ordnance", "piranportr:torpedo_533mm", "Torpedoes and Missiles",
            "Browse torpedo types, reload rules and automatic air defense."),
    AIR("air", "piranportr:f4f_wildcat", "Carrier Aviation",
            "Explore aircraft servicing, sortie supplies and attack runs."),
    DETECTION("detection", "piranportr:standard_surface_radar", "Detection and Fire Control",
            "Explore radar, sonar and the fire control display."),
    DEFENSE("defense", "piranportr:fire_extinguisher", "ASW and Damage Control",
            "Explore submarine detection, smoke screens and damage control."),
    SPECIAL("special_weapons", "piranportr:gungnir", "Special Weapons",
            "Practice melee attacks, blocking, throwing, shooting, healing and invisibility."),
    DUNGEON("dungeon", "piranportr:dungeon_lectern", "Sea Zones and Dungeons",
            "Explore the lectern, stage keys, branching routes and checkpoints.");

    final ResourceLocation id;
    private final ResourceLocation icon;
    private final String title;
    private final String description;

    PortChapter(String path, String icon, String title, String description) {
        this.id = ResourceLocation.fromNamespaceAndPath("piranportr", path);
        this.icon = ResourceLocation.parse(icon);
        this.title = title;
        this.description = description;
    }

    void register(PonderTagRegistrationHelper<ResourceLocation> helper, Set<ResourceLocation> items) {
        // 图标回退到本章第一个有效入口。
        ResourceLocation main = items.contains(icon) ? icon : items.iterator().next();
        // 仅用作图标，物品仍在网格内；独立主按钮会在钥匙等满行章节中被挤出屏幕。
        helper.registerTag(id).title(title).description(description)
                .item(BuiltInRegistries.ITEM.get(main), true, false).addToIndex().register();
        items.forEach(item -> helper.addTagToComponent(item, id));
    }
}
