package com.piranport.client;

import com.piranport.artillery.ArtilleryItem;
import com.piranport.component.WeaponCategory;
import com.piranport.handler.VillagerTradeHandler;
import com.piranport.item.*;
import com.piranport.registry.ModDataComponents;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.neoforged.neoforge.common.ItemAbilities;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class WeaponLessonsTest {
    @BeforeAll
    static void bootstrap() {
        ModRegistryFixture.bootstrap();
    }

    @Test
    void everyRegisteredWeaponAndAmmoHasDirectAccess() {
        var bound = new HashSet<ResourceLocation>();
        var representatives = new HashSet<ResourceLocation>();
        PortScenes.forEachScene((chapter, deck, board, id, first) -> {
            bound.add(id);
            if (first) representatives.add(id);
        });
        var categories = EnumSet.of(WeaponCategory.CANNON, WeaponCategory.TORPEDO, WeaponCategory.MISSILE,
                WeaponCategory.AIRCRAFT, WeaponCategory.DEPTH_CHARGE);
        for (var id : BuiltInRegistries.ITEM.keySet()) {
            if (!id.getNamespace().equals("piranportr")) continue;
            var item = BuiltInRegistries.ITEM.get(id);
            var category = item.components().get(ModDataComponents.WEAPON_CATEGORY.get());
            if (categories.contains(category) || item instanceof ArtilleryItem || item instanceof AircraftItem
                    || item instanceof TorpedoLauncherItem || item instanceof MissileLauncherItem
                    || item instanceof DepthChargeLauncherItem || item instanceof AutoCIWSItem
                    || item instanceof TorpedoItem || item instanceof MissileItem || item instanceof AmmoItem
                    || item instanceof SwordItem || item instanceof HatsuyukiMainGunItem || item instanceof GungnirItem
                    || item instanceof FlareLauncherItem || item instanceof MysteriousWeaponItem
                    || item instanceof TaihouUmbrellaItem || item instanceof EugenShieldItem) {
                assertTrue(bound.contains(id), "缺少物品思索 " + id);
            }
        }
        for (var topic : WeaponTopic.values()) {
            if (topic.chapter != null) assertTrue(representatives.contains(ResourceLocation.parse("piranportr:" + topic.icon)), topic.name());
        }
        for (var path : Set.of("terrier_launcher", "mk14_harpoon_launcher", "medium_ap_shell", "advanced_sonar")) {
            assertFalse(representatives.contains(ResourceLocation.parse("piranportr:" + path)), path);
        }
    }

    @Test
    void specialWeaponsUseTheirOwnMechanicsAndOneRepresentativePerTopic() {
        var topics = new HashMap<String, WeaponTopic>();
        var representatives = new EnumMap<WeaponTopic, Integer>(WeaponTopic.class);
        PortScenes.forEachScene((chapter, deck, board, id, first) -> {
            if (chapter != PortChapter.SPECIAL) return;
            var item = BuiltInRegistries.ITEM.get(id);
            var topic = WeaponLessons.classify(id, item);
            assertEquals(PortChapter.SPECIAL, topic.chapter);
            assertNull(topic.companion, "手持演示不需要配方物品 " + id);
            assertNull(topics.put(id.getPath(), topic), id.toString());
            if (first) representatives.merge(topic, 1, Integer::sum);
            if (topic == WeaponTopic.MELEE || topic == WeaponTopic.AXE) {
                assertEquals(topic == WeaponTopic.MELEE,
                        item.getDefaultInstance().canPerformAction(ItemAbilities.SWORD_SWEEP), id.toString());
            }
        });
        for (String item : VillagerTradeHandler.SPECIAL_WEAPONS) {
            assertTrue(topics.containsKey(item), "缺少武器匠特殊武器思索 " + item);
            assertEquals(1, representatives.get(topics.get(item)), item);
        }
        assertSame(WeaponTopic.MELEE, topics.get("richelieu_command_sword"));
        assertSame(WeaponTopic.MELEE, topics.get("shoukaku_scythe"));
        assertSame(WeaponTopic.AXE, topics.get("hatsuyuki_main_gun"));
        assertSame(WeaponTopic.SHIELD, topics.get("eugen_shield"));
        assertSame(WeaponTopic.UMBRELLA, topics.get("taihou_umbrella"));
        assertSame(WeaponTopic.SPEAR, topics.get("gungnir"));
        assertSame(WeaponTopic.RAIL, topics.get("mysterious_weapon"));
        assertSame(WeaponTopic.HARP, topics.get("unicorn_harp"));
        assertSame(WeaponTopic.HEADBAND, topics.get("kirin_headband"));
    }

    @Test
    void enhancementFamiliesHaveSeparateLessonsAndSharedInventorySteps() {
        var families = new EnumMap<WeaponTopic, Set<ResourceLocation>>(WeaponTopic.class);
        var entries = new HashMap<ResourceLocation, Integer>();
        PortScenes.forEachScene((chapter, deck, board, id, first) -> {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (!isEnhancement(item)) return;
            var topic = WeaponLessons.classify(id, item);
            assertNotNull(topic, id.toString());
            var intended = EnhancementLesson.chapterFor(topic);
            assertNotNull(intended, id.toString());
            if (entries.merge(id, 1, Integer::sum) <= 3) assertEquals(intended, chapter, id.toString());
            if (first) families.computeIfAbsent(topic, ignored -> new HashSet<>()).add(id);
        });
        assertEquals(8, families.size());
        families.forEach((topic, ids) -> assertEquals(Set.of(ResourceLocation.parse("piranportr:" + topic.icon)), ids));
        for (var id : BuiltInRegistries.ITEM.keySet()) {
            if (!id.getNamespace().equals("piranportr")) continue;
            Item item = BuiltInRegistries.ITEM.get(id);
            if (isEnhancement(item)) {
                assertTrue(entries.getOrDefault(id, 0) >= 3, id.toString());
            }
        }
    }

    private static boolean isEnhancement(Item item) {
        return item instanceof ArmorPlateItem || item instanceof EngineItem || item instanceof SonarItem
                || item instanceof RadarItem || item instanceof FireControlRadarItem
                || item instanceof TorpedoReloadItem || item instanceof AutoCIWSItem;
    }

    @Test
    void torpedoExamplesPreserveCaliberAndTubeCount() {
        for (Item item : BuiltInRegistries.ITEM) {
            if (!(item instanceof TorpedoLauncherItem || item instanceof TorpedoItem)) continue;
            var pair = TorpedoExample.forItem(item);
            if (item instanceof TorpedoLauncherItem) assertSame(item, pair.launcher());
            else assertSame(item, pair.ammo());
            if (pair.launcher() == null) {
                assertTrue(pair.loaded().isEmpty());
                assertEquals(530, pair.ammo().getCaliber());
                continue;
            }
            assertEquals(pair.launcher().getCaliber(), pair.ammo().getCaliber());
            var loaded = pair.loaded().get(ModDataComponents.LOADED_AMMO.get());
            assertNotNull(loaded);
            assertEquals(pair.launcher().getTubeCount(), loaded.count());
            assertEquals(BuiltInRegistries.ITEM.getKey(pair.ammo()).toString(), loaded.ammoItemId());
        }
    }

    @Test
    void missileAndLauncherShareOnlyTheirOwnFiringMechanism() {
        for (Item item : BuiltInRegistries.ITEM) {
            if (!(item instanceof MissileLauncherItem launcher)) continue;
            var expected = switch (launcher.getMissileType()) {
                case ANTI_AIR -> WeaponTopic.ANTI_AIR;
                case ROCKET -> WeaponTopic.ROCKET;
                case ANTI_SHIP -> WeaponTopic.ANTI_SHIP;
            };
            assertSame(expected, WeaponLessons.classify(BuiltInRegistries.ITEM.getKey(item), item));
            var ammo = launcher.getAmmoItem();
            assertSame(expected, WeaponLessons.classify(BuiltInRegistries.ITEM.getKey(ammo), ammo));
        }
    }
}
