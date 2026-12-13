package com.piranport.terminal;

import com.piranport.PiranPort;
import com.piranport.aviation.AircraftStatsService;
import com.piranport.combat.BallisticSolver;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 存档级终端覆盖；始终存于主世界，批量导入只在全部校验成功后调用 replace。 */
public final class TerminalParametersSavedData extends SavedData {
    private static final String DATA_NAME = "piranport_parameters";
    private Map<String, String> overrides = Map.of();
    // 目录随数据包更新，有效值还随覆盖变更。快照归当前存档所有，供网络线程只读使用。
    private List<TerminalParameterSpec> catalog;
    private Map<String, String> effectiveValues;
    private long revision;

    public Map<String, String> overrides() { return overrides; }

    List<TerminalParameterSpec> catalog() {
        if (catalog == null) catalog = List.copyOf(TerminalParameterCatalog.all());
        return catalog;
    }

    // 目录描述和有效值共用同一截断范围，存档校验仍使用完整目录。
    public List<TerminalParameterSpec> syncCatalog() {
        List<TerminalParameterSpec> specs = catalog();
        return specs.size() <= TerminalParameterSpec.MAX_ENTRIES ? specs
                : specs.subList(0, TerminalParameterSpec.MAX_ENTRIES);
    }

    public Map<String, String> effectiveValues() {
        if (effectiveValues == null) {
            Map<String, String> values = new HashMap<>();
            for (TerminalParameterSpec spec : syncCatalog()) {
                values.put(spec.key(), overrides.getOrDefault(spec.key(), spec.baseValue()));
            }
            effectiveValues = Map.copyOf(values);
        }
        return effectiveValues;
    }

    public long revision() { return revision; }

    public boolean put(String key, String raw) {
        Map<String, String> proposed = new HashMap<>(overrides);
        proposed.put(key, raw);
        return replace(proposed);
    }

    public boolean remove(String key) {
        if (!overrides.containsKey(key)) return false;
        Map<String, String> proposed = new HashMap<>(overrides);
        proposed.remove(key);
        return replace(proposed);
    }

    public boolean clearAll() {
        if (overrides.isEmpty()) return false;
        overrides = Map.of();
        changed();
        return true;
    }

    /** Removes only the overrides belonging to one terminal object. */
    public boolean clearTarget(String group, String target) {
        Map<String, String> proposed = new HashMap<>(overrides);
        Map<String, TerminalParameterSpec> specs = new HashMap<>();
        catalog().forEach(spec -> specs.put(spec.key(), spec));
        proposed.keySet().removeIf(key -> {
            TerminalParameterSpec spec = specs.get(key);
            return spec != null && spec.group().equals(group) && spec.target().equals(target);
        });
        return replace(proposed);
    }

    public boolean replace(Map<String, String> proposed) {
        // 先整批验证；这里也阻断绕过网络/CSV 调用本方法的非法值。
        Map<String, String> checked = TerminalParameterValidation.checked(proposed, catalog());
        if (overrides.equals(checked)) return false;
        overrides = Map.copyOf(checked);
        changed();
        return true;
    }

    public void refreshCatalog() {
        TerminalParameters.invalidateServerSpecIndex();
        // 即使修订号未变，重载也可能改变默认值。
        catalog = List.copyOf(TerminalParameterCatalog.all());
        effectiveValues = null;
        Map<String, TerminalParameterSpec> specs = new HashMap<>();
        catalog.forEach(spec -> specs.put(spec.key(), spec));
        Map<String, String> valid = new HashMap<>();
        for (var entry : overrides.entrySet()) {
            TerminalParameterSpec spec = specs.get(entry.getKey());
            if (spec == null) continue;
            try {
                String value = spec.canonical(entry.getValue());
                if (spec.keepsOverride(value, true)) valid.put(entry.getKey(), value);
            } catch (RuntimeException e) {
                PiranPort.LOGGER.warn("Skipping invalid reloaded terminal override {}: {}", entry.getKey(), e.getMessage());
            }
        }
        if (!overrides.equals(valid)) {
            overrides = Map.copyOf(valid);
            changed();
        } else {
            TerminalParameters.apply(overrides, revision);
        }
    }

    private void changed() {
        effectiveValues = null;
        revision++;
        setDirty();
        TerminalParameters.apply(overrides, revision);
        AircraftStatsService.clear();
        BallisticSolver.clearCache();
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        CompoundTag values = new CompoundTag();
        overrides.forEach(values::putString);
        tag.put("values", values);
        tag.putLong("revision", revision);
        return tag;
    }

    public static TerminalParametersSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        TerminalParametersSavedData data = new TerminalParametersSavedData();
        Map<String, String> candidates = new HashMap<>();
        if (tag.contains("values", Tag.TAG_COMPOUND)) {
            CompoundTag values = tag.getCompound("values");
            Map<String, TerminalParameterSpec> specs = new HashMap<>();
            data.catalog().forEach(spec -> specs.put(spec.key(), spec));
            for (String key : values.getAllKeys()) {
                if (values.getTagType(key) != Tag.TAG_STRING) continue;
                TerminalParameterSpec spec = specs.get(key);
                if (spec != null) {
                    try {
                        String value = spec.canonical(values.getString(key));
                        candidates.put(key, value);
                    } catch (RuntimeException e) {
                        PiranPort.LOGGER.warn("Skipping invalid terminal parameter {}: {}", key, e.getMessage());
                    }
                }
            }
        }
        try {
            data.overrides = Map.copyOf(TerminalParameterValidation.checked(candidates, data.catalog()));
        } catch (RuntimeException e) {
            // 成对约束失败时不激活半批旧值；原始文件仍保留供人工修复。
            PiranPort.LOGGER.warn("Ignoring invalid coupled terminal overrides: {}", e.getMessage());
        }
        data.revision = Math.max(0L, tag.getLong("revision"));
        return data;
    }

    public static TerminalParametersSavedData get(ServerLevel level) {
        TerminalParametersSavedData data = level.getServer().overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(TerminalParametersSavedData::new, TerminalParametersSavedData::load, null),
                DATA_NAME);
        TerminalParameters.apply(data.overrides, data.revision);
        return data;
    }

}
