package com.piranport.dungeon.client;

import com.google.gson.JsonParser;
import com.piranport.dungeon.data.NodeData;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DungeonNodeLabelTest {
    @Test
    void battleTitleRespectsTranslationsAndHidesRawKeys() {
        var label = DungeonNodeLabel.of(NodeData.NodeType.BATTLE);
        assertEquals("战斗点", label.resolve("dungeon.piranportr.node_type.battle", "zh_cn"));
        assertEquals("Battle", label.resolve("", "en_us"));
        assertEquals("遭遇战", label.resolve("遭遇战", "zh_cn"));
    }

    @Test
    void fallbackMatchesBothLanguageFiles() throws IOException {
        for (String language : new String[]{"zh_cn", "en_us"}) {
            var path = Path.of("src/main/resources/assets/piranportr/lang", language + ".json");
            var translations = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            for (var label : DungeonNodeLabel.values()) {
                assertEquals(translations.get(label.key).getAsString(), label.resolve(label.key, language), label.key);
            }
        }
    }
}
