package com.piranport.artillery;

import com.google.gson.Gson;
import com.piranport.artillery.config.ArtilleryCannonData;
import com.piranport.combat.cannon.CannonAmmoRules;
import com.piranport.combat.cannon.CannonAmmoRules.CaliberFamily;
import com.piranport.component.EquipmentTier;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 策划决策/数值/06（公式）与 07（注册表）的对表测试。
 * 期望值逐行抄自 07 表（面板/齐射/装填 tick/DPS/负重），不是用公式反算的。
 */
class CannonStatFormulaTest {

    private record Row(String id, int panel, int salvo, double reload, double dps, int weight) {}

    private static final List<Row> TABLE_07 = List.of(
            new Row("oto_twin_76mm_rapid_gun", 2, 4, 8.45, 9.47, 7),
            new Row("british_twin_3inch_rapid_gun", 2, 4, 6.5, 12.31, 7),
            new Row("type79_twin_100mm_gun", 3, 6, 16.37, 7.33, 9),
            new Row("type79b_twin_100mm_gun", 3, 6, 12.59, 9.53, 9),
            new Row("single_small_gun", 5, 5, 27.24, 3.67, 8),
            new Row("bofors_twin_120mm_gun", 5, 10, 23.02, 8.69, 12),
            new Row("german_single_127mm_gun", 5, 5, 30, 3.33, 8),
            new Row("us_single_5inch_gun", 5, 5, 24, 4.17, 8),
            new Row("japanese_127mm_twin_gun", 5, 10, 39, 5.13, 12),
            new Row("us_twin_5inch_gun", 5, 10, 31.2, 6.41, 12),
            new Row("us_twin_5inch_dp_gun", 5, 10, 25.35, 7.89, 12),
            new Row("twin_5inch_l54_dp_gun", 5, 10, 19.5, 10.26, 12),
            new Row("japanese_single_140mm_gun", 6, 6, 35.1, 3.42, 10),
            new Row("british_single_6inch_gun", 7, 7, 40, 3.50, 11),
            new Row("japanese_single_152mm_gun", 7, 7, 32, 4.38, 11),
            new Row("british_twin_6inch_gun", 7, 14, 52, 5.38, 16),
            new Row("japanese_twin_152mm_gun", 7, 14, 41.6, 6.73, 16),
            new Row("british_triple_6inch_gun", 7, 21, 51.2, 8.20, 21),
            new Row("us_triple_6inch_gun", 7, 21, 41.6, 10.10, 21),
            new Row("mk16_triple_6inch_gun_flashless", 7, 21, 40, 10.50, 21),
            new Row("us_mk16dp_twin_6inch_gun", 7, 14, 33.8, 8.28, 16),
            new Row("improved_triple_6inch_gun", 7, 21, 32, 13.13, 21),
            new Row("triple_152mm_dp_gun_46", 7, 21, 30, 14.00, 21),
            new Row("swedish_triple_152mm_gun", 7, 21, 34, 12.35, 21),
            new Row("soviet_triple_180mm_gun", 9, 27, 79.3, 6.81, 25),
            new Row("soviet_improved_triple_180mm_gun", 9, 27, 61, 8.85, 25),
            new Row("british_twin_8inch_gun", 12, 24, 111.1, 4.32, 23),
            new Row("japanese_twin_203mm_gun", 12, 24, 88.8, 5.41, 23),
            new Row("german_twin_203mm_gun", 12, 24, 72.2, 6.65, 23),
            new Row("italian_twin_203mm_gun", 12, 24, 55.5, 8.65, 23),
            new Row("us_triple_8inch_gun", 12, 36, 88.8, 8.11, 30),
            new Row("german_triple_203mm_gun", 12, 36, 68.3, 10.54, 30),
            new Row("german_triple_283mm_gun", 19, 57, 134.6, 8.47, 46),
            new Row("italian_triple_305mm_gun", 22, 66, 182.6, 7.23, 52),
            new Row("us_triple_12inch_gun", 22, 66, 148.4, 8.89, 52),
            new Row("italian_triple_320mm_gun", 25, 75, 161.7, 9.28, 59),
            new Row("japanese_twin_356mm_gun", 28, 56, 174.7, 6.41, 49),
            new Row("us_triple_14inch_gun", 28, 84, 215, 7.81, 65),
            new Row("us_triple_14inch_gun_kai", 28, 84, 134.4, 12.5, 65),
            new Row("british_quad_14inch_gun", 28, 112, 207.5, 10.8, 82),
            new Row("british_quad_14inch_gun_284", 28, 112, 159.6, 14.04, 82),
            new Row("british_twin_15inch_gun", 31, 62, 234.3, 5.29, 54),
            new Row("german_twin_380mm_gun", 31, 62, 187.4, 6.62, 54),
            new Row("british_twin_15inch_gun_kai", 31, 62, 152.3, 8.14, 54),
            new Row("italian_triple_381mm_gun", 31, 93, 187.4, 9.93, 72),
            new Row("italian_triple_381mm_gun_kai", 31, 93, 144.2, 12.9, 72),
            new Row("us_twin_16inch_gun", 35, 70, 249.8, 5.6, 60),
            new Row("japanese_twin_410mm_gun", 35, 70, 199.8, 7.01, 60),
            new Row("us_twin_16inch_gun_kai", 35, 70, 162.4, 8.62, 60),
            new Row("german_twin_406mm_gun", 35, 70, 124.9, 11.21, 60),
            new Row("british_triple_16inch_gun", 35, 105, 245.9, 8.54, 80),
            new Row("us_triple_16inch_gun_mk6", 35, 105, 140, 15.00, 80),
            new Row("british_triple_16inch_gun_kai", 35, 105, 145.6, 14.42, 80),
            new Row("us_triple_16inch_gun_mk7", 35, 105, 112, 18.75, 80),
            new Row("german_skc40_triple_420mm_gun", 36, 108, 158.4, 13.64, 84),
            new Row("british_single_18inch_gun", 42, 42, 140, 6, 48),
            new Row("british_twin_18inch_gun", 42, 84, 224, 7.5, 72),
            new Row("us_twin_18inch_gun", 42, 84, 182, 9.23, 72),
            new Row("japanese_triple_460mm_gun", 42, 126, 128, 19.69, 96),
            new Row("soviet_triple_460mm_gun", 42, 126, 124, 20.32, 96),
            new Row("british_twin_20inch_gun", 49, 98, 247.5, 7.92, 84),
            new Row("us_twin_20inch_gun", 49, 98, 154.7, 12.67, 84)
    );

    /**
     * 改型与原型共用同一套 3D 素材（见 ClientModEvents 的 CatalogGunRenderer.Spec）。
     * 这些 id 的装填态模型应检查基础型号，而不是要求每个改型各有一份 _3d_loaded.json。
     */
    private static final Map<String, String> SHARED_3D_MODEL = Map.of(
            "us_triple_14inch_gun_kai", "us_triple_14inch_gun",
            "us_twin_16inch_gun_kai", "us_twin_16inch_gun"
    );

    @Test
    void catalogMatchesTable07RowForRow() {
        assertEquals(62, TABLE_07.size());
        assertEquals(62, CannonCatalog.ENTRIES.size());
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < TABLE_07.size(); i++) {
            Row row = TABLE_07.get(i);
            CannonCatalog.Entry e = CannonCatalog.ENTRIES.get(i);
            assertEquals(row.id(), e.id(), "第 " + (i + 1) + " 行顺序");
            assertTrue(ids.add(e.id()), "重复 id " + e.id());
        }
    }

    @Test
    void formulaReproducesTable07() {
        for (int i = 0; i < TABLE_07.size(); i++) {
            Row row = TABLE_07.get(i);
            CannonCatalog.Entry e = CannonCatalog.ENTRIES.get(i);
            double c = e.caliberInches();
            int n = e.barrels();
            String id = row.id();
            assertEquals(row.panel(), CannonStatFormula.panelDamage(c), id + " 面板");
            assertEquals(row.salvo(), CannonStatFormula.salvoDamage(c, n), id + " 齐射");
            // 07 表装填列按 1~2 位小数显示（如日本14厘米单装炮 35.118 → 35.1），容差取 0.05
            double ticks = e.reloadTime() > 0 ? e.reloadTime() : CannonStatFormula.reloadTicks(c, n, e.tier());
            assertEquals(row.reload(), ticks, 0.051, id + " 装填");
            assertEquals(row.dps(), row.salvo() * 20.0 / ticks, 0.01, id + " DPS");
            assertEquals(row.weight(), CannonStatFormula.weight(c, n, CannonStatFormula.VelocityClass.STANDARD),
                    id + " 负重");
        }
    }

    @Test
    void velocityClassAdjustsWeightAfterBaseCeil() {
        // 5 英寸双联：基础 12 → 高初速 ceil(15.6)=16，低初速 ceil(10.2)=11
        assertEquals(12, CannonStatFormula.baseWeight(5, 2));
        assertEquals(16, CannonStatFormula.weight(5, 2, CannonStatFormula.VelocityClass.HIGH));
        assertEquals(11, CannonStatFormula.weight(5, 2, CannonStatFormula.VelocityClass.LOW));
        assertEquals(CannonStatFormula.VelocityClass.STANDARD, CannonStatFormula.VelocityClass.parse("bogus"));
    }

    @Test
    void tierMultipliers() {
        double base = CannonStatFormula.baseReloadTicks(3, 2);
        assertEquals(13.0, base, 1e-9);
        assertEquals(13.0, CannonStatFormula.reloadTicks(3, 2, EquipmentTier.INITIAL), 1e-9);
        assertEquals(10.4, CannonStatFormula.reloadTicks(3, 2, EquipmentTier.STANDARD), 1e-9);
        assertEquals(8.45, CannonStatFormula.reloadTicks(3, 2, EquipmentTier.IMPROVED), 1e-9);
        assertEquals(6.5, CannonStatFormula.reloadTicks(3, 2, EquipmentTier.ADVANCED), 1e-9);
    }

    @Test
    void resolveTicksAveragesToFractionalReload() {
        assertEquals(6, CannonStatFormula.resolveTicks(6.5, 0.7));
        assertEquals(7, CannonStatFormula.resolveTicks(6.5, 0.2));
        assertEquals(20, CannonStatFormula.resolveTicks(20.0, 0.0));
        assertEquals(0, CannonStatFormula.resolveTicks(-1, 0.1));
        int steps = 10_000;
        long sum = 0;
        for (int i = 0; i < steps; i++) sum += CannonStatFormula.resolveTicks(8.45, (i + 0.5) / steps);
        assertEquals(8.45, sum / (double) steps, 1e-3);
    }

    @Test
    void caliberFamilyThresholds() {
        assertEquals(CaliberFamily.SMALL, CannonAmmoRules.familyForInches(4.99));
        assertEquals(CaliberFamily.SMALL, CannonAmmoRules.familyForInches(5));
        assertEquals(CaliberFamily.MEDIUM, CannonAmmoRules.familyForInches(5.51));
        assertEquals(CaliberFamily.MEDIUM, CannonAmmoRules.familyForInches(12.99));
        assertEquals(CaliberFamily.LARGE, CannonAmmoRules.familyForInches(13));
        assertEquals(4, ArtilleryCannonData.legacyCaliberForInches(4.9));
        assertEquals(4, ArtilleryCannonData.legacyCaliberForInches(5));
        assertEquals(8, ArtilleryCannonData.legacyCaliberForInches(8));
        assertEquals(16, ArtilleryCannonData.legacyCaliberForInches(13));
    }

    @Test
    void cannonJsonMatchesCatalogFallback() throws Exception {
        Gson gson = new Gson();
        for (CannonCatalog.Entry e : CannonCatalog.ENTRIES) {
            String res = "data/piranportr/artillery/cannons/" + e.id() + ".json";
            ArtilleryCannonData json;
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(res)) {
                assertNotNull(in, "缺少 " + res);
                json = gson.fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), ArtilleryCannonData.class);
            }
            ArtilleryCannonData fb = CannonCatalog.fallbackData(e);
            assertEquals(fb, json, e.id() + " JSON 与代码回退值不一致");
            assertEquals(e.caliberInches(), json.caliberInches(), 1e-4, e.id());
            assertEquals(e.tier().id(), json.tier(), e.id());
            // 旧 AUTO 标记只保留数据兼容，装填与射击不依赖此字段。
            assertEquals("british_twin_3inch_rapid_gun".equals(e.id()) ? "AUTO" : "MANUAL",
                    json.loadingMode(), e.id());
            assertEquals(CannonStatFormula.panelDamage(e.caliberInches()), (int) json.damage(), e.id());
            double expectedReload = e.reloadTime() > 0 ? e.reloadTime()
                    : CannonStatFormula.reloadTicks(e.caliberInches(), e.barrels(), e.tier());
            assertEquals(expectedReload, json.reloadTime(), 1e-3, e.id());
            String assetRoot = "assets/piranportr/models/item/" + e.id();
            assertNotNull(getClass().getClassLoader().getResource(assetRoot + ".json"), "缺少模型 " + e.id());

            // 改型共用原型素材时，3D 模型按原型 id 检查；图标面片仍按自身 id 检查。
            String modelId = SHARED_3D_MODEL.getOrDefault(e.id(), e.id());
            String modelRoot = "assets/piranportr/models/item/" + modelId;
            assertNotNull(getClass().getClassLoader().getResource(modelRoot + ".json"),
                    "缺少 3D 模型 " + modelId);
            // 日本12.7cm连装炮改用 BEWLR + 3D 手持模型（f993c99f），装填态模型名为
            // japanese_127mm_twin_gun_3d_loaded.json，不再有通用的 _loaded.json。
            boolean hasLoadedModel = getClass().getClassLoader().getResource(modelRoot + "_loaded.json") != null
                    || getClass().getClassLoader().getResource(modelRoot + "_3d_loaded.json") != null;
            assertTrue(hasLoadedModel, "缺少装填模型 " + modelId);
        }
    }
}
