package com.piranport.combat.data;

import com.piranport.PiranPort;
import com.piranport.item.TorpedoLauncherItem;
import com.piranport.registry.ModItems;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class TorpedoLauncherCatalogTest {
    @BeforeAll
    static void bootstrap() {
        ModRegistryFixture.bootstrap();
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
