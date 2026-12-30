package com.piranport.architecture;

import com.piranport.PiranPort;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.jar.JarFile;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class ModNamespaceTest {
    // 旧 ID 可能由其他模组使用。检查最终包，覆盖数据生成器、原版标签和压缩结构中的引用。
    private static final Pattern OLD_ID = Pattern.compile(
            "\\bpiranport(?:_daily|_resources|_engineering|_air_control)?(?=[:./\"])");

    @Test
    void packagedResourcesUseCurrentNamespace() throws IOException {
        assertEquals("piranportr", PiranPort.MOD_ID);
        try (var jar = new JarFile(System.getProperty("piranportr.modJar"))) {
            try (var in = jar.getInputStream(jar.getJarEntry("META-INF/neoforge.mods.toml"))) {
                String metadata = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                assertTrue(metadata.contains("modId=\"" + PiranPort.MOD_ID + "\""));
            }
            assertNotNull(jar.getEntry("assets/piranportr/lang/zh_cn.json"));
            assertNotNull(jar.getEntry("assets/piranportr/lang/en_us.json"));
            assertNotNull(jar.getEntry("data/piranportr/dimension/dungeon.json"));
            for (var entry : jar.stream().toList()) {
                String name = entry.getName();
                if (!name.startsWith("assets/") && !name.startsWith("data/")) continue;
                assertFalse(OLD_ID.matcher(name).find(), name);
                if (!name.endsWith(".json") && !name.endsWith(".nbt")) continue;
                try (var in = jar.getInputStream(entry)) {
                    String text = name.endsWith(".nbt")
                            ? NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap()).toString()
                            : new String(in.readAllBytes(), StandardCharsets.UTF_8);
                    assertFalse(OLD_ID.matcher(text).find(), name);
                }
            }
        }
    }
}
