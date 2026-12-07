package com.piranport.terminal;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TerminalParameterValidationTest {
    private static final List<TerminalParameterSpec> SPECS = List.of(
            new TerminalParameterSpec("cannon.test.max_elevation", "cannon", "test", "max_elevation",
                    TerminalParameterSpec.ValueType.DOUBLE, "45", -90, 90),
            new TerminalParameterSpec("global.test.count", "global", "test", "count",
                    TerminalParameterSpec.ValueType.INTEGER, "2", 0, 10),
            new TerminalParameterSpec("global.test.enabled", "global", "test", "enabled",
                    TerminalParameterSpec.ValueType.BOOLEAN, "false", 0, 1));

    @Test
    void validatesWholeEffectiveBatchIndependentOfEditOrder() {
        Map<String, String> valid = Map.of("cannon.test.max_elevation", "70");
        assertEquals(Map.of("cannon.test.max_elevation", "70.0"),
                TerminalParameterValidation.checked(valid, SPECS));
        for (Map<String, String> invalid : List.of(Map.of("missing", "1"),
                Map.of("cannon.test.max_elevation", "91"),
                Map.of("global.test.count", "1.5"), Map.of("global.test.count", "11"),
                Map.of("global.test.enabled", "1"))) {
            assertThrows(RuntimeException.class, () -> TerminalParameterValidation.checked(invalid, SPECS));
        }
    }

    @Test
    void explicitDefaultSurvivesValidationAndCsvRoundTripOnlyForEntityAttributes() throws IOException {
        var health = new TerminalParameterSpec("vanilla_mob.other:mob.max_health", "vanilla_mob", "other:mob",
                "max_health", TerminalParameterSpec.ValueType.DOUBLE, "20", 1, 1000);
        var speed = new TerminalParameterSpec("vanilla_mob.other:mob.movement_speed", "vanilla_mob", "other:mob",
                "movement_speed", TerminalParameterSpec.ValueType.DOUBLE, Double.toString((double) 0.23f), 0, 100);
        var count = SPECS.get(1);
        var specs = List.of(health, speed, count);
        var expected = Map.of(health.key(), "20.0");
        assertEquals(expected, TerminalParameterValidation.checked(Map.of(health.key(), "20", count.key(), "2"), specs));
        String header = "key,base,value,override\n";
        String rows = health.key() + ",20,20,true\n" + speed.key() + ",4.6,4.60,false\n"
                + count.key() + ",2,2,true";
        assertEquals(expected, TerminalParameterCsv.parse(header + rows, Map.of(speed.key(), "1.0"), specs));
        assertEquals(Map.of(), TerminalParameterCsv.parse("key,value\n" + health.key() + ",20", expected, specs));
        assertEquals(Map.of(health.key(), "80.0"), TerminalParameterCsv.parse(
                header + health.key() + ",20,80,false", Map.of(), specs));
        assertThrows(IOException.class, () -> TerminalParameterCsv.parse(
                header + health.key() + ",20,20,typo", expected, specs));
    }

    @Test
    void csvImportIsPureAndRejectsAnyBadRow() throws IOException {
        Map<String, String> previous = Map.of("global.test.count", "3");
        String header = "\uFEFFkey,value\r\n";
        Map<String, String> parsed = TerminalParameterCsv.parse(header
                + "\"global.test.count\",\"4\"\r\n\"global.test.enabled\",\"true\"\r\n", previous, SPECS);
        assertEquals("4", parsed.get("global.test.count"));
        assertEquals("true", parsed.get("global.test.enabled"));
        for (String bad : List.of("unknown,4", "global.test.count,abc", "global.test.count,11",
                "global.test.count,4\r\nglobal.test.count,5", "global.test.count,\"4",
                "global.test.count,4\r\nglobal.test.enabled,maybe")) {
            assertThrows(IOException.class, () -> TerminalParameterCsv.parse(header + bad, previous, SPECS));
            assertEquals(Map.of("global.test.count", "3"), previous);
        }
        assertThrows(IOException.class, () -> TerminalParameterCsv.parse(header + "x".repeat(1_048_576), previous, SPECS));
    }
}
