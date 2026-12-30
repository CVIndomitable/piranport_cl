package com.piranport.client;

import static com.piranport.client.PortChapter.*;

enum WeaponTopic {
    FLARE("flare_launcher"), GUN("single_small_gun"), TUBES("quad_533mm_torpedo"),
    STRAIGHT("torpedo_533mm"), MAGNETIC("magnetic_torpedo_533mm"),
    ACOUSTIC("acoustic_torpedo_533mm"), WIRE("wire_guided_torpedo_533mm"),
    ARMOR("small_armor_plate"), ENGINE("standard_engine"), RELOAD("torpedo_reload"),
    CIWS("us_twin_oerlikon_20mm"), RADAR("standard_surface_radar"), AIR_RADAR("standard_aa_radar"),
    SONAR("standard_sonar"), FIRE_CONTROL("standard_fire_control_radar"),
    AIR_TORPEDO("swordfish_torpedo"), SERVICE("fuel"),
    ANTI_SHIP(ORDNANCE, "sy1_launcher", "sy1_missile"),
    ANTI_AIR(ORDNANCE, "seacat_launcher", "seacat_missile"),
    ROCKET(ORDNANCE, "ship_rocket_launcher", "rocket_ammo"),
    DEPTH(DEFENSE, "depth_charge_launcher", "depth_charge"),
    FIGHTER(AIR, "f4f_wildcat", "fuel"),
    AIR_ROCKET(AIR, "f6f_hellcat_rocket", "fuel"),
    DIVE(AIR, "sbd_dauntless", "aerial_bomb"),
    LEVEL(AIR, "b25_bomber", "aerial_bomb"),
    AIR_ASW(AIR, "swordfish_asw", "depth_charge"),
    RECON(AIR, "type0_recon", "fuel"),
    NUCLEAR(AIR, "nuclear_aerial_bomb", "b25_bomber"),
    MELEE(SPECIAL, "richelieu_command_sword"),
    AXE(SPECIAL, "hatsuyuki_main_gun"),
    SPEAR(SPECIAL, "gungnir"),
    RAIL(SPECIAL, "mysterious_weapon"),
    SHIELD(SPECIAL, "eugen_shield"),
    UMBRELLA(SPECIAL, "taihou_umbrella"),
    HARP(SPECIAL, "unicorn_harp"),
    HEADBAND(SPECIAL, "kirin_headband");

    final PortChapter chapter;
    final String icon;
    final String companion;

    WeaponTopic(String icon) {
        this(null, icon, null);
    }

    WeaponTopic(PortChapter chapter, String icon) {
        this(chapter, icon, null);
    }

    WeaponTopic(PortChapter chapter, String icon, String companion) {
        this.chapter = chapter;
        this.icon = icon;
        this.companion = companion;
    }

    String sceneId() {
        return "weapon_lesson_" + name().toLowerCase(java.util.Locale.ROOT);
    }
}
