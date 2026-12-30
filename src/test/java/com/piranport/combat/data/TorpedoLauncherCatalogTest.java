package com.piranport.combat.data;

import com.piranport.PiranPort;
import com.piranport.component.LoadedAmmo;
import com.piranport.item.TorpedoLauncherItem;
import com.piranport.registry.ModDataComponents;
import com.piranport.registry.ModItems;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class TorpedoLauncherCatalogTest {
    @BeforeAll
    static void bootstrap() {
        ModRegistryFixture.bootstrap();
    }

    @Test
    void legacyTripleLoadsAsTheCatalogLauncherWithItsComponents() {
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var expected = new ItemStack(ModItems.TRIPLE_533MM_TORPEDO.get());
        expected.setDamageValue(17);
        var loadedAmmo = new LoadedAmmo(3, "piranportr:torpedo_533mm");
        expected.set(ModDataComponents.LOADED_AMMO.get(), loadedAmmo);
        var saved = expected.save(registries);
        assertInstanceOf(net.minecraft.nbt.CompoundTag.class, saved)
                .putString("id", "piranportr:triple_torpedo_launcher");

        var actual = ItemStack.parse(registries, saved).orElseThrow();
        assertFalse(BuiltInRegistries.ITEM.containsKey(PiranPort.modId("triple_torpedo_launcher")));
        assertSame(expected.getItem(), actual.getItem());
        assertEquals(17, actual.getDamageValue());
        assertEquals(loadedAmmo, actual.get(ModDataComponents.LOADED_AMMO.get()));
    }

    @Test
    void everyHeavierVariantHasHigherDurabilityAndShorterCooldown() {
        record Specification(int caliber, int tubes) {}
        List<TorpedoLauncherItem> launchers = new ArrayList<>();
        launchers.add(ModItems.QUAD_TORPEDO_LAUNCHER.get());
        launchers.add(ModItems.QUINTUPLE_TORPEDO_LAUNCHER.get());
        ModItems.CATALOG_TORPEDO_LAUNCHERS.forEach(item -> launchers.add(item.get()));
        var groups = launchers.stream().collect(Collectors.groupingBy(
                launcher -> new Specification(launcher.getCaliber(), launcher.getTubeCount())));

        assertEquals(21, launchers.size());
        assertEquals(10, groups.size());
        groups.forEach((specification, variants) -> {
            variants.sort(Comparator.comparingInt(TorpedoLauncherItem::getWeight));
            for (int i = 1; i < variants.size(); i++) {
                var lighter = variants.get(i - 1);
                var heavier = variants.get(i);
                assertTrue(lighter.getWeight() < heavier.getWeight(), specification.toString());
                assertTrue(new ItemStack(lighter).getMaxDamage() < new ItemStack(heavier).getMaxDamage(),
                        specification.toString());
                assertTrue(lighter.getCooldownTicks() > heavier.getCooldownTicks(), specification.toString());
            }
        });
    }

    @Test
    void common610mmLaunchersReplaceOxygenVariantsAndAcceptBothType93Rounds() {
        for (var entry : Map.of("triple", 3, "quad", 4, "quintuple", 5).entrySet()) {
            String prefix = entry.getKey() + "_61cm_";
            for (String legacy : new String[]{"oxygen_torpedo", "oxygen_torpedo_blueprint"}) {
                assertFalse(BuiltInRegistries.ITEM.containsKey(PiranPort.modId(prefix + legacy)), prefix + legacy);
            }
            var launcher = assertInstanceOf(TorpedoLauncherItem.class,
                    BuiltInRegistries.ITEM.get(PiranPort.modId(prefix + "torpedo")));
            assertEquals(entry.getValue().intValue(), launcher.getTubeCount());
            var stack = new ItemStack(launcher);
            assertTrue(AmmoSelectionRules.matches(stack, ModItems.TORPEDO_610MM_TYPE93_MK1.get(), null));
            assertTrue(AmmoSelectionRules.matches(stack, ModItems.TORPEDO_610MM_TYPE93_MK3.get(), null));
        }
    }
}
