package com.piranport.advancement;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** 只校验随包资源，不初始化模组注册表或客户端。 */
class GuideAdvancementTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path DATA = RESOURCES.resolve("data/piranportr");
    private static final Path GUIDE = DATA.resolve("advancement/guide");

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private static JsonObject step(String id) throws IOException {
        return read(GUIDE.resolve(id + ".json"));
    }

    private static void assertManual(JsonObject step) {
        var criteria = step.getAsJsonObject("criteria");
        assertEquals(Set.of("done"), criteria.keySet());
        assertEquals("minecraft:impossible", criteria.getAsJsonObject("done").get("trigger").getAsString());
    }

    @Test
    void firstLoginOpensOnlyTheGuideAndPreviewsTheOreChain() throws IOException {
        var root = step("root");
        assertFalse(root.has("parent"));
        assertFalse(root.getAsJsonObject("display").get("show_toast").getAsBoolean());
        for (String id : List.of("root", "transform", "fire", "enter_dungeon")) {
            assertManual(step(id));
        }
        assertEquals("piranportr:guide/root", step("bauxite").get("parent").getAsString());
        assertEquals("piranportr:guide/bauxite", step("aluminum").get("parent").getAsString());
        assertEquals("key.ponder.ponder", root.getAsJsonObject("display").getAsJsonObject("description")
                .getAsJsonArray("with").get(0).getAsJsonObject().get("keybind").getAsString());
    }

    @Test
    void onlyMainlineStagesFollowTheRegisteredChapterOrder() throws IOException {
        String parent = "piranportr:guide/enter_dungeon";
        Set<String> expected = new HashSet<>();
        for (int chapter = 1; chapter <= 7; chapter++) {
            var stages = read(DATA.resolve("dungeon/chapters/chapter_" + chapter + ".json")).getAsJsonArray("stages");
            for (int i = 0; i < stages.size(); i++) {
                String id = stages.get(i).getAsString();
                assertTrue(expected.add(id + ".json"), id);
                var node = step("stage/" + id);
                assertManual(node);
                assertEquals(parent, node.get("parent").getAsString(), id);
                assertEquals(i == stages.size() - 1, node.getAsJsonObject("display").get("show_toast").getAsBoolean(), id);
                parent = "piranportr:guide/stage/" + id;
            }
        }
        try (var paths = Files.list(GUIDE.resolve("stage"))) {
            assertEquals(expected, paths.filter(p -> p.toString().endsWith(".json"))
                    .map(p -> p.getFileName().toString()).collect(java.util.stream.Collectors.toSet()));
        }
    }

    @Test
    void guideStepsArePreviewableLocalizedAndDoNotGrantLoot() throws IOException {
        var zh = read(RESOURCES.resolve("assets/piranportr/lang/zh_cn.json"));
        var en = read(RESOURCES.resolve("assets/piranportr/lang/en_us.json"));
        for (var lang : List.of(zh, en)) {
            String welcome = lang.get("message.piranportr.guide.welcome").getAsString();
            assertTrue(welcome.contains("%1$s") && welcome.contains("%2$s"));
        }
        try (var paths = Files.walk(GUIDE)) {
            for (Path path : paths.filter(p -> p.toString().endsWith(".json")).toList()) {
                var node = read(path);
                var display = node.getAsJsonObject("display");
                assertFalse(display.has("hidden") && display.get("hidden").getAsBoolean(), path.toString());
                assertFalse(display.get("announce_to_chat").getAsBoolean(), path.toString());
                assertFalse(node.has("rewards"), path.toString());
                for (String field : List.of("title", "description")) {
                    String key = display.getAsJsonObject(field).get("translate").getAsString();
                    assertTrue(zh.has(key) && en.has(key), key);
                }
            }
        }
    }
}
