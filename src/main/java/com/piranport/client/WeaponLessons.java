package com.piranport.client;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.piranport.PiranPort;
import com.piranport.artillery.ArtilleryItem;
import com.piranport.aviation.AircraftDefinition;
import com.piranport.entity.MissileEntity.MissileType;
import com.piranport.item.*;
import net.createmod.ponder.api.scene.PonderStoryBoard;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.neoforged.fml.ModList;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;
import java.util.Map;

import static com.piranport.client.PortChapter.*;

/** 由注册物品的行为分组。每幕首件是目录代表，其余物品仍可直接打开该幕。 */
final class WeaponLessons {
    private final Map<WeaponTopic, List<String>> groups = new EnumMap<>(WeaponTopic.class);

    static void register(PortScenes.SceneList scenes) {
        var catalog = new WeaponLessons();
        for (var id : BuiltInRegistries.ITEM.keySet()) {
            if (!id.getNamespace().equals("piranportr")) continue;
            var topic = classify(id, BuiltInRegistries.ITEM.get(id));
            if (topic != null) catalog.groups.computeIfAbsent(topic, ignored -> new ArrayList<>()).add(id.toString());
        }
        catalog.include(WeaponTopic.DEPTH, "depth_charge");
        catalog.include(WeaponTopic.AIR_ASW, "depth_charge");
        catalog.include(WeaponTopic.AIR_TORPEDO, "aerial_torpedo");
        catalog.include(WeaponTopic.DIVE, "aerial_bomb");
        catalog.include(WeaponTopic.LEVEL, "aerial_bomb");
        catalog.include(WeaponTopic.NUCLEAR, "nuclear_aerial_bomb");
        catalog.include(WeaponTopic.SERVICE, "fuel");
        catalog.bind(scenes);
    }

    private void include(WeaponTopic topic, String path) {
        groups.computeIfAbsent(topic, ignored -> new ArrayList<>()).add("piranportr:" + path);
    }

    static WeaponTopic classify(ResourceLocation id, Item item) {
        if (item instanceof FlareLauncherItem) return WeaponTopic.FLARE;
        if (item instanceof ArtilleryItem) return WeaponTopic.GUN;
        if (item instanceof TorpedoLauncherItem) return WeaponTopic.TUBES;
        if (item instanceof TorpedoItem torpedo) {
            if (torpedo.isWireGuided()) return WeaponTopic.WIRE;
            if (torpedo.isAcoustic()) return WeaponTopic.ACOUSTIC;
            if (torpedo.isMagnetic()) return WeaponTopic.MAGNETIC;
            return WeaponTopic.STRAIGHT;
        }
        if (item instanceof MissileLauncherItem launcher) return missile(launcher.getMissileType());
        if (item instanceof MissileItem missile) return missile(missile.getAmmoType());
        if (item instanceof AutoCIWSItem) return WeaponTopic.CIWS;
        if (item instanceof DepthChargeLauncherItem) return WeaponTopic.DEPTH;
        if (item instanceof AircraftItem) return aircraft(id);
        if (item instanceof SonarItem) return WeaponTopic.SONAR;
        if (item instanceof ArmorPlateItem) return WeaponTopic.ARMOR;
        if (item instanceof EngineItem) return WeaponTopic.ENGINE;
        if (item instanceof TorpedoReloadItem) return WeaponTopic.RELOAD;
        if (item instanceof RadarItem radar) return radar.getBaseTarget() == RadarItem.RadarTarget.AIR
                ? WeaponTopic.AIR_RADAR : WeaponTopic.RADAR;
        if (item instanceof FireControlRadarItem) return WeaponTopic.FIRE_CONTROL;
        if (item instanceof HatsuyukiMainGunItem) return WeaponTopic.AXE;
        if (item instanceof SwordItem) return WeaponTopic.MELEE;
        if (item instanceof GungnirItem) return WeaponTopic.SPEAR;
        if (item instanceof MysteriousWeaponItem) return WeaponTopic.RAIL;
        if (item instanceof EugenShieldItem) return WeaponTopic.SHIELD;
        if (item instanceof TaihouUmbrellaItem) return WeaponTopic.UMBRELLA;
        if (item instanceof UnicornHarpItem) return WeaponTopic.HARP;
        if (item instanceof KirinHeadbandItem) return WeaponTopic.HEADBAND;
        return null;
    }

    private static WeaponTopic missile(MissileType type) {
        return switch (type) {
            case ANTI_SHIP -> WeaponTopic.ANTI_SHIP;
            case ANTI_AIR -> WeaponTopic.ANTI_AIR;
            case ROCKET -> WeaponTopic.ROCKET;
        };
    }

    private static InputStream openAircraftDefinition(String path) throws IOException {
        // 独立注册表测试运行在普通类路径上，游戏内从 NeoForge 挂载的模组文件读取。
        if (!WeaponLessons.class.getModule().isNamed()) {
            return WeaponLessons.class.getClassLoader().getResourceAsStream(path);
        }
        var file = ModList.get().getModFileById(PiranPort.MOD_ID).getFile();
        return Files.newInputStream(file.findResource(path));
    }

    // 思索在进入世界前注册，此时服务端飞机定义尚未同步。直接复用模组内置定义和校验。
    static WeaponTopic aircraft(ResourceLocation id) {
        String path = "data/" + PiranPort.MOD_ID + "/aircraft/" + id.getPath() + ".json";
        try (var stream = openAircraftDefinition(path)) {
            if (stream == null) throw new IllegalStateException("缺少飞机定义 " + id);
            var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            var definition = AircraftDefinition.JsonDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().withId(id);
            if (definition.isRecon()) return WeaponTopic.RECON;
            return switch (definition.attackProfile()) {
                case GUN -> WeaponTopic.FIGHTER;
                case ROCKET -> WeaponTopic.AIR_ROCKET;
                case FIGHTER_BOMBER, DIVE_BOMB -> WeaponTopic.DIVE;
                case LEVEL_BOMB -> WeaponTopic.LEVEL;
                case TORPEDO -> WeaponTopic.AIR_TORPEDO;
                case DEPTH_CHARGE -> WeaponTopic.AIR_ASW;
                case NONE -> WeaponTopic.SERVICE;
            };
        } catch (IOException ex) {
            throw new IllegalStateException("无法读取飞机定义 " + id, ex);
        }
    }

    private List<String> items(WeaponTopic topic) {
        return groups.getOrDefault(topic, List.of());
    }

    private String[] subjects(WeaponTopic first, WeaponTopic... others) {
        var ids = new LinkedHashSet<String>();
        String preferred = "piranportr:" + first.icon;
        if (items(first).contains(preferred)) ids.add(preferred);
        ids.addAll(items(first));
        for (var topic : others) ids.addAll(items(topic));
        return ids.toArray(String[]::new);
    }

    // 同一教程从不同型号打开时，替换示例物品，不增加分类页入口。
    private static void variants(PortScenes.SceneList scenes, PortChapter chapter, String[] ids,
                                 Function<Item, PonderStoryBoard> lesson) {
        boolean first = true;
        for (String name : ids) {
            var id = ResourceLocation.parse(name);
            if (!BuiltInRegistries.ITEM.containsKey(id)) continue;
            scenes.accept(chapter, "deck5", lesson.apply(BuiltInRegistries.ITEM.get(id)), id, first);
            first = false;
        }
    }

    private Item exampleWeapon(WeaponTopic topic, Item subject) {
        if (subject instanceof MissileItem) {
            for (String name : items(topic)) {
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(name));
                if (item instanceof MissileLauncherItem launcher && launcher.getAmmoItem() == subject) return item;
            }
        }
        if (subject instanceof AmmoItem && topic != WeaponTopic.NUCLEAR) {
            return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("piranportr", topic.icon));
        }
        return subject;
    }

    private void bind(PortScenes.SceneList scenes) {
        var guns = subjects(WeaponTopic.GUN);
        scenes.add(GUNS, "deck5", PortScenes::cannon_cycle_aim_fire_reload, guns);
        scenes.add(GUNS, "deck5", PortScenes::fire_control_scope_basic, guns);
        scenes.add(GUNS, "deck5", PortScenes::fire_control_scope_toggle, guns);
        ShellLessons.register(scenes, List.of(guns));

        for (var topic : WeaponTopic.values()) {
            var chapter = EnhancementLesson.chapterFor(topic);
            if (chapter != null) {
                String[] parts = subjects(topic);
                variants(scenes, chapter, parts, item -> (scene, util) -> new EnhancementLesson(topic, item).start(scene));
                variants(scenes, chapter, parts, item -> (scene, util) -> CoreInventoryOverlay.install(scene, item));
                variants(scenes, chapter, parts, item -> (scene, util) -> CoreInventoryOverlay.remove(scene, item));
                continue;
            }
            if (topic.chapter == null) continue;
            if (topic.chapter == SPECIAL) {
                variants(scenes, SPECIAL, subjects(topic), item -> (scene, util) ->
                        new SpecialWeaponLesson(topic, item).start(scene));
                continue;
            }
            variants(scenes, topic.chapter, subjects(topic), subject -> {
                Item weapon = exampleWeapon(topic, subject);
                return (scene, util) -> new WeaponLessonOverlay(topic, weapon).start(scene);
            });
        }
        var types = List.of(WeaponTopic.STRAIGHT, WeaponTopic.MAGNETIC, WeaponTopic.ACOUSTIC, WeaponTopic.WIRE);
        for (int i = 0; i < types.size(); i++) {
            int focus = i;
            variants(scenes, ORDNANCE, subjects(types.get(i)), subject -> {
                var pair = TorpedoExample.forItem(subject);
                return (scene, util) -> TorpedoGuidanceOverlay.focused(scene, focus, pair);
            });
        }
        var reload = new ArrayList<>(List.of(subjects(WeaponTopic.TUBES)));
        types.forEach(type -> reload.addAll(items(type)));
        reload.addAll(items(WeaponTopic.RELOAD));
        variants(scenes, ORDNANCE, reload.toArray(String[]::new), subject -> {
            var pair = TorpedoExample.forItem(subject);
            return (scene, util) -> new TorpedoReloadLesson(pair).start(scene);
        });
        scenes.add(ORDNANCE, "deck5", TorpedoGuidanceOverlay::story, subjects(WeaponTopic.TUBES));
        scenes.add(ORDNANCE, "deck5", PortScenes::air_defense_automatic_defense,
                subjects(WeaponTopic.CIWS, WeaponTopic.ANTI_AIR));
        scenes.add(DETECTION, "deck5", PortScenes::detection_equipment_detection,
                subjects(WeaponTopic.RADAR, WeaponTopic.AIR_RADAR, WeaponTopic.SONAR));
        scenes.add(DETECTION, "deck5", PortScenes::detection_equipment_fire_control,
                subjects(WeaponTopic.FIRE_CONTROL));
        scenes.add(DEFENSE, "deck5", PortScenes::damage_control_flare_launcher, subjects(WeaponTopic.FLARE));
        scenes.add(DEFENSE, "deck5", AswTutorialOverlay::story,
                subjects(WeaponTopic.DEPTH, WeaponTopic.SONAR, WeaponTopic.AIR_ASW));
        scenes.add(AIR, "deck9", PortScenes::torpedo_run_torpedo_attack_profile, subjects(WeaponTopic.AIR_TORPEDO));
        String[] servicing = subjects(WeaponTopic.FIGHTER, WeaponTopic.AIR_ROCKET, WeaponTopic.DIVE,
                WeaponTopic.LEVEL, WeaponTopic.AIR_TORPEDO, WeaponTopic.AIR_ASW, WeaponTopic.RECON,
                WeaponTopic.SERVICE, WeaponTopic.NUCLEAR);
        scenes.add(AIR, "deck5", PortScenes::aviation_servicing_sortie_supplies, servicing);
        scenes.add(AIR, "deck5", PortScenes::aviation_servicing_reload_bar, servicing);
    }
}
