package com.piranport.client;

import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class ShipCoreLessonsTest {
    @Test
    void submarineHasItsOwnLessonAndSurfaceCoresStillShareTheirs() {
        ModRegistryFixture.bootstrap();
        var boards = new HashMap<ResourceLocation, List<Object>>();
        PortScenes.forEachScene((chapter, deck, story, item, first) -> {
            if (chapter == PortChapter.CORE && item.getPath().endsWith("_ship_core")) {
                boards.computeIfAbsent(item, ignored -> new ArrayList<>()).add(story);
            }
        });
        var small = boards.get(ResourceLocation.parse("piranportr:small_ship_core"));
        assertFalse(small.isEmpty());
        assertEquals(small, boards.get(ResourceLocation.parse("piranportr:medium_ship_core")));
        assertEquals(small, boards.get(ResourceLocation.parse("piranportr:large_ship_core")));
        var submarine = boards.get(ResourceLocation.parse("piranportr:submarine_ship_core"));
        assertFalse(submarine.isEmpty());
        assertTrue(submarine.stream().noneMatch(small::contains));
    }
}
