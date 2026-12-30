package com.piranport.client.gui;

import com.piranport.registry.ModEntityTypes;
import com.piranport.client.gecko.RiggingHullModelDef;
import com.piranport.client.gecko.RiggingHullModelRegistry;

import com.piranport.PiranPort;
import com.piranport.artillery.ArtilleryItem;
import com.piranport.aviation.AircraftDefinition;
import com.piranport.aviation.AircraftDefinitionService;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.minecraft.core.component.DataComponents;
import com.piranport.combat.cannon.CannonAmmoRules;
import com.piranport.item.AircraftItem;
import com.piranport.item.AutoCIWSItem;
import com.piranport.item.DepthChargeLauncherItem;
import com.piranport.item.MissileLauncherItem;
import com.piranport.item.TorpedoLauncherItem;
import com.piranport.registry.ModItems;
import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class ModelInspectorCatalog {
    private ModelInspectorCatalog() {}

    static final ItemCapability<BlockEntity, Void> DISH_PREVIEW = ItemCapability.createVoid(
            ResourceLocation.fromNamespaceAndPath("piranportr_daily", "dish_preview"), BlockEntity.class);

    static List<Entry> collect(ClientLanguage chinese) {
        List<Entry> entries = new ArrayList<>();
        Map<EntityType<?>, ItemStack> eggs = new HashMap<>();
        for (var registered : BuiltInRegistries.ITEM.entrySet()) {
            ResourceLocation id = registered.getKey().location();
            boolean daily = id.getNamespace().equals("piranportr_daily");
            if (!daily && !id.getNamespace().equals(PiranPort.MOD_ID)) continue;
            Item item = registered.getValue();
            ItemStack icon = item.getDefaultInstance();
            if (item instanceof SpawnEggItem egg) {
                eggs.put(egg.getType(icon), icon);
            } else if (item instanceof AircraftItem) {
                AircraftDefinition definition = AircraftDefinitionService.find(id);
                String group = definition == null ? group("unclassified") :
                        "tooltip.piranportr.aircraft_type." + definition.aircraftClass().getSerializedName();
                entries.add(new Entry(Category.AIRCRAFT, group, id, name(chinese, item.getDescriptionId()),
                        icon, definition == null ? null : definition.visualId(), null, null, false, null, null));
            } else if (item instanceof ArtilleryItem cannon) {
                String caliber = CannonAmmoRules.familyForData(cannon.getData()).name().toLowerCase(Locale.ROOT);
                entries.add(hand(Category.CANNON, "tooltip.piranportr.cannon.family." + caliber,
                        chinese, id, icon, true));
            } else if (item instanceof AutoCIWSItem) {
                entries.add(hand(Category.CANNON, group("ciws"), chinese, id, icon, true));
            } else if (item instanceof TorpedoLauncherItem) {
                entries.add(hand(Category.OTHER_WEAPONS, group("torpedo"), chinese, id, icon, true));
            } else if (item instanceof MissileLauncherItem) {
                entries.add(hand(Category.OTHER_WEAPONS, group("missile"), chinese, id, icon, true));
            } else if (item instanceof DepthChargeLauncherItem) {
                entries.add(hand(Category.OTHER_WEAPONS, group("depth_charge"), chinese, id, icon, true));
            } else if (daily && icon.has(DataComponents.FOOD) && !(item instanceof BlockItem)) {
                BlockEntity food = icon.getCapability(DISH_PREVIEW);
                if (food == null) {
                    entries.add(hand(Category.DISHES, group("food_items"), chinese, id, icon, false));
                } else {
                    BlockState state = food.getBlockState();
                    entries.add(new Entry(Category.DISHES, group("placed_food"), id, name(chinese, item.getDescriptionId()),
                            icon, null, null, state, false, null, null));
                }
            } else if (item instanceof BlockItem blockItem) {
                Block block = blockItem.getBlock();
                BlockState state = block.defaultBlockState();
                if (block instanceof CropBlock crop) {
                    for (int age = 0; age <= crop.getMaxAge(); age++) {
                        entries.add(cropStage(chinese, icon, crop.getStateForAge(age), age));
                    }
                } else if (block instanceof SweetBerryBushBlock) {
                    for (int age : SweetBerryBushBlock.AGE.getPossibleValues()) {
                        entries.add(cropStage(chinese, icon, state.setValue(SweetBerryBushBlock.AGE, age), age));
                    }
                } else if (state.getRenderShape() == RenderShape.MODEL) {
                    entries.add(new Entry(Category.BLOCKS, group(state.hasBlockEntity() ? "facilities" : "blocks"),
                            id, name(chinese, item.getDescriptionId()), icon, null, null, state, false, null, null));
                }
            } else if (!id.getPath().startsWith("shell_projectile_") && !id.getPath().startsWith("missile_projectile_")) {
                entries.add(hand(Category.ITEMS, group("items"), chinese, id, icon, false));
            }
        }

        for (var registered : BuiltInRegistries.ENTITY_TYPE.entrySet()) {
            ResourceLocation id = registered.getKey().location();
            if (!id.getNamespace().equals(PiranPort.MOD_ID) || !id.getPath().startsWith("deep_ocean_")) continue;
            EntityType<?> type = registered.getValue();
            if (type == ModEntityTypes.ESCORT_TRANSPORT.get()) {
                entries.add(new Entry(Category.ITEMS, type.getDescriptionId(), id, name(chinese, type.getDescriptionId()),
                        eggs.getOrDefault(type, ItemStack.EMPTY), null, type, null, false, null, null));
                continue;
            }
            if (type.getCategory() != MobCategory.MONSTER) continue;
            String group = switch (id.getPath()) {
                case "deep_ocean_yamato", "deep_ocean_nu", "deep_ocean_bismarck", "deep_ocean_savoy", "deep_ocean_pachina", "deep_ocean_flagship", "deep_ocean_taihou",
                     "deep_ocean_shinano", "deep_ocean_zuikaku" -> group("flagships");
                default -> group(id.getPath().startsWith("deep_ocean_high_") ? "advanced" : "standard");
            };
            entries.add(new Entry(Category.DEEP_OCEAN, group, id, name(chinese, type.getDescriptionId()),
                    eggs.getOrDefault(type, ItemStack.EMPTY), null, type, null, false,
                    ModelInspectorJavaPreview.forShip(id.getPath()), null));
        }

        entries.add(new Entry(Category.OTHER_WEAPONS, group("projectiles"), PiranPort.modId("torpedo_entity"),
                Component.translatable(group("torpedo")), ModItems.TORPEDO_533MM.get().getDefaultInstance(),
                null, null, null, false, ModelInspectorJavaPreview.TORPEDO, null));
        entries.add(projectile(chinese, ModItems.SMALL_HE_SHELL.get(), ModItems.SHELL_PROJECTILE_SMALL.get()));
        entries.add(projectile(chinese, ModItems.MEDIUM_HE_SHELL.get(), ModItems.SHELL_PROJECTILE_MEDIUM.get()));
        entries.add(projectile(chinese, ModItems.LARGE_HE_SHELL.get(), ModItems.SHELL_PROJECTILE_LARGE.get()));
        entries.add(projectile(chinese, ModItems.SEA_DART_MISSILE.get(), ModItems.MISSILE_PROJECTILE_ANTI_AIR.get()));
        entries.add(projectile(chinese, ModItems.HARPOON_MISSILE.get(), ModItems.MISSILE_PROJECTILE_ANTI_SHIP.get()));
        entries.add(projectile(chinese, ModItems.ROCKET_AMMO.get(), ModItems.MISSILE_PROJECTILE_ROCKET.get()));
        for (var hull : HULLS) {
            String path = hull.geoModel().getPath();
            String key = path.substring(path.lastIndexOf('/') + 1, path.length() - ".geo.json".length());
            entries.add(new Entry(Category.RIGGING, group("hulls"), hull.geoModel(),
                    name(chinese, "gui.piranportr.model_inspector.hull." + key), ItemStack.EMPTY,
                    null, null, null, false, null, null));
        }
        entries.sort(Comparator.comparing(Entry::category).thenComparing(Entry::group).thenComparing(Entry::id));
        return List.copyOf(entries);
    }

    private static Entry cropStage(ClientLanguage chinese, ItemStack icon, BlockState state, int age) {
        Block crop = state.getBlock();
        String cropName = crop.getDescriptionId();
        Component label = Component.translatable("gui.piranportr.model_inspector.crop_stage",
                name(chinese, cropName), age + 1);
        return new Entry(Category.CROPS, cropName, BuiltInRegistries.BLOCK.getKey(crop), label,
                icon, null, null, state, false, null, null);
    }

    private static Entry hand(Category category, String group, ClientLanguage chinese, ResourceLocation id,
                              ItemStack icon, boolean mounted) {
        return new Entry(category, group, id, name(chinese, icon.getItem().getDescriptionId()),
                icon, null, null, null, mounted, null, null);
    }

    private static Entry projectile(ClientLanguage chinese, Item icon, Item model) {
        return new Entry(Category.OTHER_WEAPONS, group("projectiles"), BuiltInRegistries.ITEM.getKey(model),
                name(chinese, model.getDescriptionId()), icon.getDefaultInstance(), null, null, null, false,
                null, model.getDefaultInstance());
    }

    private static Component name(ClientLanguage chinese, String key) {
        return chinese != null && chinese.has(key) ? Component.literal(chinese.getOrDefault(key)) :
                Component.translatable(key);
    }

    private static String group(String group) {
        return "gui.piranportr.model_inspector.group." + group;
    }

    private static final List<RiggingHullModelDef> HULLS = List.of(
            RiggingHullModelRegistry.CORAL_SEA, RiggingHullModelRegistry.HOOD, RiggingHullModelRegistry.FUBUKI,
            RiggingHullModelRegistry.MEDIUM, RiggingHullModelRegistry.SMALL_1063, RiggingHullModelRegistry.GENERAL_HULL,
            RiggingHullModelRegistry.CARRIER_HULL, RiggingHullModelRegistry.CARRIER_DECK,
            RiggingHullModelRegistry.WAIST_TORPEDO_RACK);

    static RiggingHullModelDef hull(ResourceLocation id) {
        return HULLS.stream().filter(def -> def.geoModel().equals(id)).findFirst().orElseThrow();
    }

    enum Category {
        RIGGING("rigging"),
        AIRCRAFT("aircraft"), CANNON("cannon"), DEEP_OCEAN("deep_ocean"), OTHER_WEAPONS("other_weapons"),
        BLOCKS("blocks"), CROPS("crops"), DISHES("dishes"), ITEMS("items");

        private final String key;

        Category(String key) {
            this.key = key;
        }

        String label() {
            return "gui.piranportr.model_inspector.category." + key;
        }
    }

    record Entry(Category category, String group, ResourceLocation id, Component name, ItemStack icon,
                 String aircraftVisual, EntityType<?> entity, BlockState block, boolean mounted,
                 ModelInspectorJavaPreview javaPreview, ItemStack projectile) {}
}
