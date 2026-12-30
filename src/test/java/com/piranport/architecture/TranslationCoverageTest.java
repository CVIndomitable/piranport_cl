package com.piranport.architecture;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.piranport.aviation.AircraftClass;
import com.piranport.component.WeaponCategory;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.jar.JarFile;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class TranslationCoverageTest {
    // 包括 switch 返回的完整键。排除拼接前缀，枚举生成的名称单独展开。
    private static final Pattern KEY = Pattern.compile(
            "\"([\\w]+\\.piranportr\\.[\\w.-]*[a-zA-Z0-9])\"(?!\\s*\\+)");
    private static final Pattern REGISTRATION = Pattern.compile(
            "\\b(BLOCKS|ENTITY_TYPES)\\.register(?:SimpleBlock)?\\(\\s*\"(\\w+)\"");
    private static final Pattern ARG = Pattern.compile("%(?:(\\d+)\\$)?(?:\\.\\d+)?([sdf%])");

    @Test
    void packagedTranslationsCoverReferences() throws IOException {
        try (var jar = new JarFile(System.getProperty("piranportr.modJar"))) {
            var zh = read(jar, "zh_cn");
            var en = read(jar, "en_us");
            assertEquals(zh.keySet(), en.keySet());
            zh.forEach((key, value) -> assertEquals(arguments(value), arguments(en.get(key)), key));

            var required = new TreeSet<String>();
            try (var files = Files.walk(Path.of("src/main/java"))) {
                for (var file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                    String source = Files.readString(file);
                    var matcher = KEY.matcher(source);
                    while (matcher.find()) required.add(matcher.group(1));
                    var registration = REGISTRATION.matcher(source);
                    while (registration.find()) {
                        String type = registration.group(1).equals("BLOCKS") ? "block" : "entity";
                        required.add(type + ".piranportr." + registration.group(2));
                    }
                }
            }
            for (var type : AircraftClass.values()) {
                required.add("entity.piranportr.aircraft." + type.getSerializedName());
                required.add("tooltip.piranportr.aircraft_type." + type.getSerializedName());
            }
            for (var type : WeaponCategory.values()) {
                required.add("tooltip.piranportr.weapon_category." + type.getSerializedName());
            }
            required.removeAll(zh.keySet());
            assertTrue(required.isEmpty(), required::toString);
        }
    }

    private static Map<String, String> read(JarFile jar, String locale) throws IOException {
        var result = new HashMap<String, String>();
        var entry = jar.getJarEntry("assets/piranportr/lang/" + locale + ".json");
        assertNotNull(entry, locale);
        try (var reader = new JsonReader(new InputStreamReader(jar.getInputStream(entry), StandardCharsets.UTF_8))) {
            reader.beginObject();
            while (reader.hasNext()) {
                String key = reader.nextName();
                assertEquals(JsonToken.STRING, reader.peek(), key);
                String value = reader.nextString();
                assertFalse(value.isBlank(), key);
                assertNull(result.put(key, value), key);
            }
            reader.endObject();
        }
        return result;
    }

    // 允许译文通过位置编号调整语序，忽略转义的百分号。
    private static List<String> arguments(String text) {
        var args = new ArrayList<String>();
        var matcher = ARG.matcher(text);
        int index = 0;
        while (matcher.find()) {
            if (matcher.group(2).equals("%")) continue;
            String position = matcher.group(1) == null ? Integer.toString(++index) : matcher.group(1);
            args.add(position + matcher.group(2));
        }
        args.sort(null);
        return args;
    }
}
