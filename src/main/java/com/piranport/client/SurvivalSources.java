package com.piranport.client;

import com.piranport.handler.VillagerTradeHandler;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/** Shared by the Shift tooltip and optional JEI information pages. */
public final class SurvivalSources {
    private SurvivalSources() {}

    private static final Map<String, List<String>> SOURCES = withSpecialWeapons(Map.ofEntries(
            Map.entry("medium_he_shell", List.of("patrol_shells")),
            Map.entry("bofors_twin_120mm_gun_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("british_quad_14inch_gun_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("british_single_18inch_gun_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("british_triple_16inch_gun_kai_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("british_twin_15inch_gun_kai_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("btd_destroyer_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("depth_charge_launcher_advanced_blueprint", List.of("improved")),
            Map.entry("f4u_corsair_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("f6f_hellcat_rocket_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("flag_c", List.of("pack_c")),
            Map.entry("flag_e", List.of("pack_e")),
            Map.entry("flag_f", List.of("pack_f")),
            Map.entry("flag_g", List.of("pack_g")),
            Map.entry("flag_i", List.of("pack_i")),
            Map.entry("flag_j", List.of("pack_j")),
            Map.entry("flag_u", List.of("pack_u")),
            Map.entry("french_quad_37mm_aa_blueprint", List.of("improved")),
            Map.entry("german_triple_283mm_gun_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("german_twin_203mm_gun_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("improved_aa_radar_blueprint", List.of("improved")),
            Map.entry("improved_engine_blueprint", List.of("improved")),
            Map.entry("improved_fire_control_radar_blueprint", List.of("improved")),
            Map.entry("improved_sonar_blueprint", List.of("improved")),
            Map.entry("improved_surface_radar_blueprint", List.of("improved")),
            Map.entry("italian_triple_320mm_gun_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("italian_triple_381mm_gun_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("japanese_28_tube_aa_rocket_blueprint", List.of("improved")),
            Map.entry("large_type3_shell_blueprint", List.of("type3", "improved", "smith", "logistics", "cost", "copy")),
            Map.entry("medium_type3_shell_blueprint", List.of("type3", "improved", "smith", "logistics", "cost", "copy")),
            Map.entry("mk16_triple_6inch_gun_flashless_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("octuple_pom_pom_40mm_blueprint", List.of("improved")),
            Map.entry("oto_twin_76mm_rapid_gun_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("quad_61cm_torpedo_blueprint", List.of("improved", "smith", "cost", "four")),
            Map.entry("quad_torpedo_launcher_blueprint", List.of("improved")),
            Map.entry("quintuple_21in_torpedo_mk35_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("quintuple_533mm_torpedo_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("quintuple_533mm_torpedo_mk17_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("quintuple_61cm_torpedo_blueprint", List.of("improved", "smith", "cost", "five")),
            Map.entry("quintuple_torpedo_launcher_53_56_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("quintuple_torpedo_launcher_53_65_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("quintuple_torpedo_launcher_blueprint", List.of("improved")),
            Map.entry("repair_kit", List.of("fuel", "flag", "dolphin")),
            Map.entry("saiun_recon_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("skin_core_10", List.of("pack_i")),
            Map.entry("skin_core_11", List.of("pack_j")),
            Map.entry("skin_core_12", List.of("pack_g")),
            Map.entry("skin_core_13", List.of("pack_j")),
            Map.entry("skin_core_14", List.of("pack_c")),
            Map.entry("skin_core_15", List.of("pack_c")),
            Map.entry("skin_core_16", List.of("pack_i")),
            Map.entry("skin_core_17", List.of("pack_g")),
            Map.entry("skin_core_18", List.of("pack_e")),
            Map.entry("skin_core_19", List.of("pack_f")),
            Map.entry("skin_core_20", List.of("pack_u")),
            Map.entry("skin_core_21", List.of("pack_u")),
            Map.entry("skin_core_22", List.of("pack_e")),
            Map.entry("skin_core_23", List.of("pack_e")),
            Map.entry("skin_core_24", List.of("pack_u")),
            Map.entry("skin_core_4", List.of("pack_j")),
            Map.entry("skin_core_5", List.of("pack_c")),
            Map.entry("skin_core_6", List.of("pack_c")),
            Map.entry("skin_core_7", List.of("pack_c")),
            Map.entry("skin_core_8", List.of("pack_j")),
            Map.entry("skin_core_9", List.of("pack_j")),
            Map.entry("skin_pack_c", List.of("pack_c")),
            Map.entry("skin_pack_e", List.of("pack_e")),
            Map.entry("skin_pack_f", List.of("pack_f")),
            Map.entry("skin_pack_g", List.of("pack_g")),
            Map.entry("skin_pack_i", List.of("pack_i")),
            Map.entry("skin_pack_j", List.of("pack_j")),
            Map.entry("skin_pack_u", List.of("pack_u")),
            Map.entry("sm24_zif_twin_57mm_blueprint", List.of("improved")),
            Map.entry("small_type3_shell_blueprint", List.of("type3", "improved", "smith", "logistics", "cost", "copy")),
            Map.entry("small_vt_shell_blueprint", List.of("vt", "advanced", "fixed", "cost", "copy")),
            Map.entry("soviet_triple_180mm_gun_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("suisei_bomber_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("tbf_asw_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("tbf_torpedo_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("tenzan_torpedo_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("torpedo_launcher_61cm_type9_blueprint", List.of("improved", "smith", "cost", "four")),
            Map.entry("type79_twin_100mm_gun_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("us_mk16dp_twin_6inch_gun_blueprint", List.of("improved")),
            Map.entry("us_quad_bofors_40mm_blueprint", List.of("improved")),
            Map.entry("us_triple_12inch_gun_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("us_triple_16inch_gun_mk6_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("us_triple_6inch_gun_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("us_triple_8inch_gun_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("us_twin_16inch_gun_kai_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("us_twin_18inch_gun_blueprint", List.of("improved", "smith", "cost")),
            Map.entry("us_twin_5inch_dp_gun_blueprint", List.of("improved", "smith", "cost"))
    ));

    private static Map<String, List<String>> withSpecialWeapons(Map<String, List<String>> otherSources) {
        var sources = new java.util.HashMap<>(otherSources);
        for (String id : VillagerTradeHandler.SPECIAL_WEAPONS) {
            sources.put(id, List.of("special_weapon"));
        }
        return Map.copyOf(sources);
    }

    public static List<String> keys(ItemStack stack) {
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals("piranportr") ? SOURCES.getOrDefault(id.getPath(), List.of()) : List.of();
    }

    public static Component text(String key) {
        String translation = "tooltip.piranportr.source." + key;
        return "special_weapon".equals(key)
                ? Component.translatable(translation, VillagerTradeHandler.SPECIAL_WEAPON_PRICE)
                : Component.translatable(translation);
    }

    public static void forEach(BiConsumer<ItemStack, Component[]> consumer) {
        SOURCES.forEach((id, keys) -> {
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("piranportr", id));
            consumer.accept(new ItemStack(item), keys.stream().map(SurvivalSources::text).toArray(Component[]::new));
        });
    }
}
