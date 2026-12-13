package com.piranport.menu;

import com.piranport.block.entity.BlueprintChestBlockEntity;
import com.piranport.block.entity.WeaponWorkbenchBlockEntity;
import com.piranport.crafting.WeaponWorkbenchRecipeRegistry;
import com.piranport.registry.ModBlocks;
import com.piranport.registry.ModItems;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 蓝图收纳箱菜单的可执行回归测试。 */
@Tag("mc-bootstrap")
class BlueprintChestMenuTest {

    @BeforeAll
    static void bootstrap() {
        ModRegistryFixture.bootstrap();
    }

    private static BlueprintChestBlockEntity newChest() {
        return new BlueprintChestBlockEntity(BlockPos.ZERO,
                ModBlocks.BLUEPRINT_CHEST.get().defaultBlockState());
    }

    private static ItemStack anyBlueprint() {
        for (var holder : com.piranport.registry.WeaponItems.EQUIPMENT_BLUEPRINTS.values()) {
            return new ItemStack(holder.get());
        }
        fail("EQUIPMENT_BLUEPRINTS 为空");
        return ItemStack.EMPTY;
    }

    private static ItemStack anotherBlueprint(ItemStack exclude) {
        for (var holder : com.piranport.registry.WeaponItems.EQUIPMENT_BLUEPRINTS.values()) {
            if (!holder.get().equals(exclude.getItem())) return new ItemStack(holder.get());
        }
        fail("EQUIPMENT_BLUEPRINTS 里只有一种蓝图，无法测试异种共存");
        return ItemStack.EMPTY;
    }

    @Test
    void dedicatedAmmoBlueprintsCanBeStoredAndCopiedButGenericOnesStayBlocked() {
        var chest = newChest();
        var inventory = chest.getItemHandler();
        var menu = new BlueprintChestMenu(1, new Inventory(null), chest);
        inventory.insertItem(BlueprintChestBlockEntity.PAPER_SLOT, new ItemStack(Items.PAPER, 4), false);
        int slot = 0;
        for (var item : List.of(ModItems.SMALL_TYPE3_SHELL_BLUEPRINT, ModItems.MEDIUM_TYPE3_SHELL_BLUEPRINT,
                ModItems.LARGE_TYPE3_SHELL_BLUEPRINT, ModItems.SMALL_VT_SHELL_BLUEPRINT)) {
            assertTrue(menu.slots.get(slot).mayPlace(item.toStack()));
            assertTrue(inventory.insertItem(slot, item.toStack(), false).isEmpty());
            assertFalse(inventory.insertItem(8, item.toStack(), false).isEmpty());
            assertTrue(chest.previewCopy(slot).is(item.get()));
            assertTrue(chest.consumePaperForCopy());
            assertTrue(chest.getBlueprint(slot++).is(item.get()));
        }
        assertTrue(inventory.getStackInSlot(BlueprintChestBlockEntity.PAPER_SLOT).isEmpty());
        assertTrue(chest.previewCopy(0).isEmpty());
        for (var legacy : List.of(ModItems.STANDARD_WEAPON_BLUEPRINT, ModItems.IMPROVED_WEAPON_BLUEPRINT,
                ModItems.ADVANCED_WEAPON_BLUEPRINT)) {
            assertFalse(menu.slots.get(8).mayPlace(legacy.toStack()));
            assertFalse(inventory.insertItem(8, legacy.toStack(), false).isEmpty());
        }
    }

    @Test
    void normalClickInsertDoesNotThrow() {
        BlueprintChestBlockEntity chest = newChest();
        BlueprintChestMenu menu = new BlueprintChestMenu(1, new Inventory(null), chest);
        ItemStack blueprint = anyBlueprint();
        assertTrue(BlueprintChestBlockEntity.isBlueprint(blueprint));

        Slot blueprintSlot = menu.slots.get(0);
        assertTrue(blueprintSlot.mayPlace(blueprint));
        // 等价于 doClick PICKUP：safeInsert -> setByPlayer -> setStackInSlot
        ItemStack left = blueprintSlot.safeInsert(blueprint.copy(), 1);
        assertTrue(left.isEmpty(), "蓝图应被放入槽 0");
        assertEquals(blueprint.getItem(), blueprintSlot.getItem().getItem());

        // 服务端每 tick 的同步不应抛异常
        assertDoesNotThrow(menu::broadcastChanges);
    }

    @Test
    void shiftClickMoveIntoAndOutOfChestDoesNotThrow() {
        BlueprintChestBlockEntity chest = newChest();
        Inventory inventory = new Inventory(null);
        BlueprintChestMenu menu = new BlueprintChestMenu(1, inventory, chest);
        ItemStack blueprint = anyBlueprint();

        // 玩家主背包第一格 -> 箱子（menu 槽 19 对应 inventory index 9）
        inventory.setItem(9, blueprint.copy());
        ItemStack result = assertDoesNotThrow(() -> menu.quickMoveStack(null, 19));
        assertFalse(result.isEmpty(), "shift-click 应返回被移动的原栈");
        assertFalse(menu.slots.get(0).getItem().isEmpty(), "蓝图应进入箱子槽 0");

        // 箱子 -> 玩家背包（menu 槽 0）
        ItemStack back = assertDoesNotThrow(() -> menu.quickMoveStack(null, 0));
        assertFalse(back.isEmpty());
        assertTrue(menu.slots.get(0).getItem().isEmpty());
    }

    @Test
    void copySlotPreviewAndTakeConsumesPaper() {
        BlueprintChestBlockEntity chest = newChest();
        BlueprintChestMenu menu = new BlueprintChestMenu(1, new Inventory(null), chest);
        ItemStack blueprint = anyBlueprint();
        chest.getItemHandler().setStackInSlot(0, blueprint.copy());
        chest.getItemHandler().setStackInSlot(BlueprintChestBlockEntity.PAPER_SLOT,
                new ItemStack(Items.PAPER, 2));

        Slot copy = menu.slots.get(BlueprintChestMenu.COPY_SLOT_START);
        assertFalse(copy.getItem().isEmpty(), "有蓝图+纸时复印槽应显示预览");
        assertDoesNotThrow(menu::broadcastChanges);

        ItemStack taken = copy.remove(1);
        assertFalse(taken.isEmpty());
        assertEquals(blueprint.getItem(), taken.getItem());
        assertEquals(1, chest.getItemHandler().getStackInSlot(BlueprintChestBlockEntity.PAPER_SLOT).getCount());
    }

    @Test
    void shiftClickCopySlotDoesNotLoopForever() {
        BlueprintChestBlockEntity chest = newChest();
        Inventory inventory = new Inventory(null);
        BlueprintChestMenu menu = new BlueprintChestMenu(1, inventory, chest);
        chest.getItemHandler().setStackInSlot(0, anyBlueprint());
        chest.getItemHandler().setStackInSlot(BlueprintChestBlockEntity.PAPER_SLOT,
                new ItemStack(Items.PAPER, 64));

        // 模拟 doClick QUICK_MOVE 的 while 循环（原版会反复调用 quickMoveStack）
        int guard = 0;
        ItemStack moved = menu.quickMoveStack(null, BlueprintChestMenu.COPY_SLOT_START);
        while (!moved.isEmpty() && guard++ < 1000) {
            moved = menu.quickMoveStack(null, BlueprintChestMenu.COPY_SLOT_START);
        }
        assertTrue(guard < 1000, "复印槽 shift-click 不应死循环");
    }

    /** 复刻原版 AbstractContainerMenu#doClick 的 QUICK_MOVE 分支：先 mayPickup，再循环 quickMoveStack。 */
    private static void simulateShiftClick(BlueprintChestMenu menu, int slotId) {
        Slot slot = menu.slots.get(slotId);
        if (!slot.mayPickup(null)) return;
        ItemStack moved = menu.quickMoveStack(null, slotId);
        int extraCalls = 0;
        while (!moved.isEmpty() && ItemStack.isSameItem(slot.getItem(), moved)) {
            if (++extraCalls > 1000) fail("quickMoveStack 死循环");
            moved = menu.quickMoveStack(null, slotId);
        }
        assertEquals(0, extraCalls, "一次 shift 点击不应再调用 quickMoveStack");
    }

    private static int paperCount(BlueprintChestBlockEntity chest) {
        return chest.getItemHandler().getStackInSlot(BlueprintChestBlockEntity.PAPER_SLOT).getCount();
    }

    private static int countInInventory(Inventory inventory, ItemStack sample) {
        int total = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, sample)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** 一次 shift 点击只复印一份、扣一张纸；再点一次才再复印一份。 */
    @Test
    void shiftClickCopiesExactlyOnePerClick() {
        BlueprintChestBlockEntity chest = newChest();
        Inventory inventory = new Inventory(null);
        BlueprintChestMenu menu = new BlueprintChestMenu(1, inventory, chest);
        ItemStack blueprint = anyBlueprint();
        chest.getItemHandler().setStackInSlot(0, blueprint.copy());
        chest.getItemHandler().setStackInSlot(BlueprintChestBlockEntity.PAPER_SLOT,
                new ItemStack(Items.PAPER, 5));

        simulateShiftClick(menu, BlueprintChestMenu.COPY_SLOT_START);
        assertEquals(4, paperCount(chest), "一次 shift 点击只应扣 1 张纸");
        assertEquals(1, countInInventory(inventory, blueprint), "一次 shift 点击只应复印 1 份");

        simulateShiftClick(menu, BlueprintChestMenu.COPY_SLOT_START);
        assertEquals(3, paperCount(chest));
        assertEquals(2, countInInventory(inventory, blueprint), "再点一次才应变成 2 份");

        // 普通左键取件不受影响：一次仍是一份
        ItemStack taken = menu.slots.get(BlueprintChestMenu.COPY_SLOT_START).remove(1);
        assertEquals(1, taken.getCount());
        assertEquals(2, paperCount(chest));
    }

    /**
     * 索引/坐标不变量：Screen 的 slotClicked 靠「蓝图槽下标 + COPY_SLOT_START」重映射到复印槽，
     * 一旦槽位注册顺序或常量漂移，点击就会落到玩家背包甚至越界。这里把当前布局钉死。
     */
    @Test
    void slotIndicesAndOverlappingCoordinatesAreStable() {
        BlueprintChestBlockEntity chest = newChest();
        BlueprintChestMenu menu = new BlueprintChestMenu(1, new Inventory(null), chest);

        assertEquals(BlueprintChestBlockEntity.TOTAL_SLOTS
                        + BlueprintChestBlockEntity.BLUEPRINT_SLOTS
                        + 27 + 9, menu.slots.size(), "槽位总数");
        assertEquals(55, menu.slots.size());
        assertEquals(BlueprintChestBlockEntity.TOTAL_SLOTS, BlueprintChestMenu.COPY_SLOT_START);
        assertEquals(BlueprintChestMenu.COPY_SLOT_START + BlueprintChestBlockEntity.BLUEPRINT_SLOTS,
                BlueprintChestMenu.PLAYER_INV_START);
        assertEquals(menu.slots.size(), BlueprintChestMenu.PLAYER_INV_END);

        for (int i = 0; i < BlueprintChestBlockEntity.BLUEPRINT_SLOTS; i++) {
            Slot blueprint = menu.slots.get(i);
            Slot copy = menu.slots.get(BlueprintChestMenu.COPY_SLOT_START + i);
            assertEquals(8 + i * 18, blueprint.x, "蓝图槽 x");
            assertEquals(34, blueprint.y, "蓝图槽 y");
            // 重叠坐标是有意设计：findSlot 先命中蓝图层，Screen 再按 tab 重映射到 CopySlot
            assertEquals(blueprint.x, copy.x, "复印槽应与蓝图槽同 x");
            assertEquals(blueprint.y, copy.y, "复印槽应与蓝图槽同 y");
            assertTrue(copy.index < BlueprintChestMenu.PLAYER_INV_START, "复印槽必须落在玩家背包之前");
        }
        assertEquals(80, menu.slots.get(BlueprintChestBlockEntity.PAPER_SLOT).x, "纸槽 x");
        assertEquals(67, menu.slots.get(BlueprintChestBlockEntity.PAPER_SLOT).y, "纸槽 y");
    }

    /** 复印 N 号槽必须取 N 号蓝图，不能串位（重映射 +COPY_SLOT_START 的前提）。 */
    @Test
    void eachCopySlotPreviewsItsOwnBlueprint() {
        BlueprintChestBlockEntity chest = newChest();
        BlueprintChestMenu menu = new BlueprintChestMenu(1, new Inventory(null), chest);

        var blueprints = new java.util.ArrayList<ItemStack>();
        for (var holder : com.piranport.registry.WeaponItems.EQUIPMENT_BLUEPRINTS.values()) {
            blueprints.add(new ItemStack(holder.get()));
            if (blueprints.size() == BlueprintChestBlockEntity.BLUEPRINT_SLOTS) break;
        }
        assertEquals(BlueprintChestBlockEntity.BLUEPRINT_SLOTS, blueprints.size(), "至少需要 9 种专属蓝图");
        for (int i = 0; i < blueprints.size(); i++) {
            chest.getItemHandler().setStackInSlot(i, blueprints.get(i).copy());
        }
        chest.getItemHandler().setStackInSlot(BlueprintChestBlockEntity.PAPER_SLOT,
                new ItemStack(Items.PAPER, 64));

        for (int i = 0; i < blueprints.size(); i++) {
            ItemStack preview = menu.slots.get(BlueprintChestMenu.COPY_SLOT_START + i).getItem();
            assertEquals(blueprints.get(i).getItem(), preview.getItem(), "复印槽 " + i + " 串位");
        }
    }

    /** 制造台存档只记下标，原来的配方不能被新飞机挤到别的位置。 */
    @Test
    void oldAircraftRecipeIndicesSurviveTheUpdate() {
        var ids = WeaponWorkbenchRecipeRegistry.getRecipesForTab(4).stream()
                .map(recipe -> BuiltInRegistries.ITEM.getKey(recipe.result()).getPath()).toList();
        assertEquals(List.of("swordfish_torpedo", "swordfish_asw", "tbf_torpedo", "tbf_asw",
                "tenzan_torpedo", "type97_torpedo", "petrel_bomber", "type99_dive_bomber",
                "sbd_dauntless", "firefly_as_mk5", "suisei_bomber", "seiun_kai_bomber", "b25_bomber",
                "f6f_hellcat_rocket", "seafire", "zero_model52", "f4f_wildcat", "f4u_corsair",
                "type0_recon", "c1_recon", "saiun_recon"), ids.subList(0, 21));
    }

    @Test
    void newAircraftCanStartWithPreciselyTheirSurvivalIngredients() {
        var aluminum = ModItems.ALUMINUM_INGOT.get();
        var recipes = WeaponWorkbenchRecipeRegistry.getRecipesForTab(4);
        record Group(List<String> ids, List<ItemStack> materials, int ticks, boolean blueprint) {}
        for (var group : List.of(
                new Group(List.of("type96_fighter", "f2a_buffalo"),
                        List.of(new ItemStack(aluminum, 8), new ItemStack(Items.REDSTONE, 4)), 200, false),
                new Group(List.of("barracuda", "ju87c"),
                        List.of(new ItemStack(aluminum, 12), new ItemStack(Items.DIAMOND)), 250, false),
                new Group(List.of("btd_destroyer"),
                        List.of(new ItemStack(aluminum, 16), new ItemStack(Items.DIAMOND, 2)), 300, true),
                new Group(List.of("seafang", "wyvern", "xf5u", "f4u7", "skyraider", "reppu", "tenga", "ryusei"),
                        List.of(new ItemStack(aluminum, 20), new ItemStack(Items.NETHERITE_SCRAP, 3),
                                new ItemStack(Items.END_CRYSTAL)), 400, true))) {
            for (String id : group.ids()) {
                var recipe = recipes.stream().filter(r -> BuiltInRegistries.ITEM.getKey(r.result()).getPath().equals(id))
                        .findFirst().orElseThrow(() -> new AssertionError(id));
                assertEquals(group.ticks(), recipe.craftingTime(), id);
                assertNull(recipe.unlockStage(), id);
                var bench = new WeaponWorkbenchBlockEntity(BlockPos.ZERO, ModBlocks.WEAPON_WORKBENCH.get().defaultBlockState());
                bench.setSelectedTab(4);
                bench.setSelectedRecipe(recipes.indexOf(recipe));
                for (int i = 0; i < group.materials().size(); i++) {
                    bench.getItemHandler().setStackInSlot(WeaponWorkbenchBlockEntity.MATERIAL_START + i, group.materials().get(i).copy());
                }
                if (group.blueprint()) {
                    assertFalse(bench.startCrafting(), id);
                    var slot = WeaponWorkbenchBlockEntity.BLUEPRINT_SLOT;
                    var wrong = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("piranport:b25_bomber_blueprint")).orElseThrow();
                    bench.getItemHandler().setStackInSlot(slot, new ItemStack(wrong));
                    assertFalse(bench.startCrafting(), id);
                    var matching = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("piranport:" + id + "_blueprint")).orElseThrow();
                    bench.getItemHandler().setStackInSlot(slot, new ItemStack(matching));
                }
                assertTrue(bench.startCrafting(), id);
            }
        }
    }

    @Test
    void splitVillagerPaymentConsumesBothEmeraldStacks() throws Exception {
        var factory = com.piranport.handler.VillagerTradeHandler.class.getDeclaredMethod("offer",
                net.minecraft.world.level.ItemLike.class, int.class, ItemStack.class,
                int.class, int.class, float.class);
        factory.setAccessible(true);
        for (int price : List.of(72, 80, 88, 96)) {
            var offer = (net.minecraft.world.item.trading.MerchantOffer) factory.invoke(
                    null, Items.EMERALD, price, new ItemStack(ModItems.TORPEDO_533MM.get(), 8), 12, 10, 0.05f);
            assertEquals(64, offer.getCostA().getCount());
            assertEquals(price - 64, offer.getCostB().getCount());
            ItemStack first = new ItemStack(Items.EMERALD, 64);
            ItemStack second = new ItemStack(Items.EMERALD, price - 65);
            assertFalse(offer.take(first, second));
            second.grow(1);
            assertTrue(offer.take(first, second));
            assertTrue(first.isEmpty());
            assertTrue(second.isEmpty());
        }
    }

    @Test
    void frenchQuad380RequiresItsOwnBlueprintAndAdvancedLargeGunMaterials() {
        var recipes = WeaponWorkbenchRecipeRegistry.getRecipesForTab(0);
        var matches = recipes.stream().filter(r -> r.result() == ModItems.FRENCH_QUAD_380MM_GUN.get()).toList();
        assertEquals(1, matches.size());
        var recipe = matches.getFirst();
        assertEquals(800, recipe.craftingTime());
        assertTrue(WeaponWorkbenchRecipeRegistry.unlocked(recipe, 0));

        var bench = new WeaponWorkbenchBlockEntity(BlockPos.ZERO, ModBlocks.WEAPON_WORKBENCH.get().defaultBlockState());
        bench.setSelectedTab(0);
        bench.setSelectedRecipe(recipes.indexOf(recipe));
        var slots = bench.getItemHandler();
        int first = WeaponWorkbenchBlockEntity.MATERIAL_START;
        slots.setStackInSlot(first, new ItemStack(Items.IRON_INGOT, 28));
        slots.setStackInSlot(first + 1, new ItemStack(ModItems.ALUMINUM_INGOT.get(), 12));
        slots.setStackInSlot(first + 2, new ItemStack(Items.NETHERITE_SCRAP, 3));
        assertFalse(bench.startCrafting());
        var blueprints = com.piranport.registry.WeaponItems.EQUIPMENT_BLUEPRINTS;
        slots.setStackInSlot(WeaponWorkbenchBlockEntity.BLUEPRINT_SLOT, blueprints.get("italian_triple_381mm_gun").get().getDefaultInstance());
        assertFalse(bench.startCrafting());
        slots.setStackInSlot(WeaponWorkbenchBlockEntity.BLUEPRINT_SLOT, blueprints.get("french_quad_380mm_gun").get().getDefaultInstance());
        slots.setStackInSlot(first + 3, new ItemStack(Items.END_CRYSTAL));
        slots.setStackInSlot(first + 2, new ItemStack(Items.NETHERITE_SCRAP, 2));
        assertFalse(bench.startCrafting());
        slots.setStackInSlot(first + 2, new ItemStack(Items.NETHERITE_SCRAP, 3));
        assertTrue(bench.startCrafting());
    }

    @Test
    void sonarCraftingRequiresTheMatchingBlueprintAndAllMaterials() {
        var recipes = WeaponWorkbenchRecipeRegistry.getRecipesForTab(5);
        for (boolean advanced : List.of(false, true)) {
            String id = advanced ? "advanced_sonar" : "improved_sonar";
            var result = advanced ? ModItems.ADVANCED_SONAR.get() : ModItems.IMPROVED_SONAR.get();
            var recipe = recipes.stream().filter(r -> r.result() == result).findFirst().orElseThrow();
            assertTrue(WeaponWorkbenchRecipeRegistry.unlocked(recipe, 0), id);
            assertEquals(advanced ? 400 : 300, recipe.craftingTime(), id);
            var bench = new WeaponWorkbenchBlockEntity(BlockPos.ZERO, ModBlocks.WEAPON_WORKBENCH.get().defaultBlockState());
            bench.setSelectedTab(5);
            bench.setSelectedRecipe(recipes.indexOf(recipe));
            var inputs = List.of(new ItemStack(Items.IRON_INGOT, 8), new ItemStack(Items.COPPER_INGOT, 4),
                    new ItemStack(Items.COMPARATOR), advanced ? new ItemStack(Items.CONDUIT) : new ItemStack(Items.PRISMARINE_CRYSTALS, 4),
                    advanced ? new ItemStack(Items.NETHERITE_SCRAP, 2) : new ItemStack(Items.DIAMOND));
            var slots = bench.getItemHandler();
            for (int i = 0; i < inputs.size(); i++) slots.setStackInSlot(WeaponWorkbenchBlockEntity.MATERIAL_START + i, inputs.get(i));
            assertFalse(bench.startCrafting(), id);
            String other = advanced ? "improved_sonar" : "advanced_sonar";
            slots.setStackInSlot(WeaponWorkbenchBlockEntity.BLUEPRINT_SLOT, BuiltInRegistries.ITEM
                    .getOptional(ResourceLocation.parse("piranport:" + other + "_blueprint")).orElseThrow().getDefaultInstance());
            assertFalse(bench.startCrafting(), id);
            slots.setStackInSlot(WeaponWorkbenchBlockEntity.BLUEPRINT_SLOT, BuiltInRegistries.ITEM
                    .getOptional(ResourceLocation.parse("piranport:" + id + "_blueprint")).orElseThrow().getDefaultInstance());
            slots.setStackInSlot(WeaponWorkbenchBlockEntity.MATERIAL_START, new ItemStack(Items.IRON_INGOT, 7));
            assertFalse(bench.startCrafting(), id);
            slots.setStackInSlot(WeaponWorkbenchBlockEntity.MATERIAL_START, inputs.getFirst());
            assertTrue(bench.startCrafting(), id);
        }
    }

    @Test
    void armorAndReloadRequireTheirSurvivalMaterialsAndTheReloadBlueprint() {
        var recipes = WeaponWorkbenchRecipeRegistry.getRecipesForTab(5);
        for (var item : List.of(ModItems.SMALL_ARMOR_PLATE.get(), ModItems.MEDIUM_ARMOR_PLATE.get(),
                ModItems.LARGE_ARMOR_PLATE.get(), ModItems.TORPEDO_RELOAD.get())) {
            var matches = recipes.stream().filter(r -> r.result() == item).toList();
            assertEquals(1, matches.size());
            var recipe = matches.getFirst();
            assertTrue(WeaponWorkbenchRecipeRegistry.unlocked(recipe, 0));
            assertEquals(1, recipe.getResultStack().getCount());
            var bench = new WeaponWorkbenchBlockEntity(BlockPos.ZERO, ModBlocks.WEAPON_WORKBENCH.get().defaultBlockState());
            bench.setSelectedTab(5);
            bench.setSelectedRecipe(recipes.indexOf(recipe));
            var inputs = recipe.materials();
            for (int i = 0; i < inputs.size() - 1; i++) {
                bench.getItemHandler().setStackInSlot(WeaponWorkbenchBlockEntity.MATERIAL_START + i, inputs.get(i).copy());
            }
            int lastSlot = WeaponWorkbenchBlockEntity.MATERIAL_START + inputs.size() - 1;
            ItemStack last = inputs.getLast();
            bench.getItemHandler().setStackInSlot(lastSlot, last.copyWithCount(last.getCount() - 1));
            assertFalse(bench.startCrafting());
            bench.getItemHandler().setStackInSlot(lastSlot, last.copy());
            if (item == ModItems.TORPEDO_RELOAD.get()) {
                assertFalse(bench.startCrafting());
                var blueprint = com.piranport.registry.WeaponItems.EQUIPMENT_BLUEPRINTS.get("torpedo_reload").get();
                assertSame(blueprint, recipe.requiredBlueprint());
                bench.getItemHandler().setStackInSlot(WeaponWorkbenchBlockEntity.BLUEPRINT_SLOT,
                        blueprint.getDefaultInstance());
            }
            assertTrue(bench.startCrafting());
        }
    }

    /** 同一种蓝图不允许放进第二个格子（策划决策 资源/01）。 */
    @Test
    void duplicateBlueprintIsRejectedByHandler() {
        BlueprintChestBlockEntity chest = newChest();
        ItemStack blueprint = anyBlueprint();
        assertTrue(chest.getItemHandler().insertItem(0, blueprint.copy(), false).isEmpty());
        ItemStack rejected = chest.getItemHandler().insertItem(1, blueprint.copy(), false);
        assertFalse(rejected.isEmpty(), "同一种蓝图不应进入第二个格子");
    }

    /**
     * GUI 放置不走 insertItem，而是 SafeInsert / setByPlayer → setStackInSlot。
     * 去重必须挂在这些路径共同的前置闸门 mayPlace 上，且拒绝时物品要留在手里。
     */
    @Test
    void guiPlacementRejectsDuplicateBlueprintWithoutLosingItem() {
        BlueprintChestBlockEntity chest = newChest();
        BlueprintChestMenu menu = new BlueprintChestMenu(1, new Inventory(null), chest);
        ItemStack blueprint = anyBlueprint();
        chest.getItemHandler().setStackInSlot(0, blueprint.copy());

        Slot second = menu.slots.get(1);
        assertFalse(second.mayPlace(blueprint), "同种蓝图必须被第二个格子拒绝");
        ItemStack left = second.safeInsert(blueprint.copy(), 1);
        assertEquals(1, left.getCount(), "被拒绝的蓝图必须留在手里，不能被 safeInsert 吞掉");
        assertTrue(second.getItem().isEmpty());

        // 目标槽自身不能把自己挡住：否则已放入的那份无法再参与同格点击
        assertTrue(menu.slots.get(0).mayPlace(blueprint), "已占用槽不应因自己而拒绝");

        // 不同蓝图各占一格
        ItemStack other = anotherBlueprint(blueprint);
        assertTrue(second.mayPlace(other), "不同蓝图应可共存");
        assertTrue(second.safeInsert(other.copy(), 1).isEmpty());
        assertFalse(second.getItem().isEmpty());
    }

    /** 旧存档可能已经存了重复蓝图：读档必须原样恢复，去重只拦新放入。 */
    @Test
    void duplicateBlueprintsFromOldSaveSurviveNbtLoad() {
        ItemStack blueprint = anyBlueprint();
        BlueprintChestBlockEntity source = newChest();
        source.getItemHandler().setStackInSlot(0, blueprint.copy());
        source.getItemHandler().setStackInSlot(1, blueprint.copy());
        CompoundTag tag = source.getItemHandler().serializeNBT(RegistryAccess.EMPTY);

        BlueprintChestBlockEntity loaded = newChest();
        loaded.getItemHandler().deserializeNBT(RegistryAccess.EMPTY, tag);

        assertEquals(blueprint.getItem(), loaded.getItemHandler().getStackInSlot(0).getItem());
        assertEquals(blueprint.getItem(), loaded.getItemHandler().getStackInSlot(1).getItem(),
                "读档不能静默丢弃旧存档里的重复蓝图");
    }

    /** 两个重叠的槽组按标签页互斥显隐；原版 findSlot 只认 isActive 的槽。 */
    @Test
    void slotVisibilityFollowsCurrentTab() {
        BlueprintChestBlockEntity chest = newChest();
        BlueprintChestMenu menu = new BlueprintChestMenu(1, new Inventory(null), chest);

        for (int i = 0; i < BlueprintChestBlockEntity.TOTAL_SLOTS; i++) {
            assertTrue(BlueprintChestMenu.isSlotVisibleOnTab(i, 0), "查看页应显示菜单槽 " + i);
            assertFalse(BlueprintChestMenu.isSlotVisibleOnTab(i, 1), "复印页应隐藏菜单槽 " + i);
        }
        for (int i = BlueprintChestMenu.COPY_SLOT_START; i < BlueprintChestMenu.PLAYER_INV_START; i++) {
            assertFalse(BlueprintChestMenu.isSlotVisibleOnTab(i, 0), "查看页应隐藏复印槽 " + i);
            assertTrue(BlueprintChestMenu.isSlotVisibleOnTab(i, 1), "复印页应显示复印槽 " + i);
        }
        for (int i = BlueprintChestMenu.PLAYER_INV_START; i < BlueprintChestMenu.PLAYER_INV_END; i++) {
            assertTrue(BlueprintChestMenu.isSlotVisibleOnTab(i, 0), "玩家背包应始终可见");
            assertTrue(BlueprintChestMenu.isSlotVisibleOnTab(i, 1), "玩家背包应始终可见");
        }

        menu.setCurrentTab(0);
        for (int i = 0; i < BlueprintChestBlockEntity.BLUEPRINT_SLOTS; i++) {
            assertTrue(menu.slots.get(i).isActive(), "查看页蓝图槽应可见");
            assertFalse(menu.slots.get(BlueprintChestMenu.COPY_SLOT_START + i).isActive(),
                    "查看页复印槽应隐藏（坐标与蓝图槽重叠）");
        }
        assertTrue(menu.slots.get(BlueprintChestBlockEntity.PAPER_SLOT).isActive());
        assertTrue(menu.slots.get(BlueprintChestMenu.PLAYER_INV_START).isActive());

        menu.setCurrentTab(1);
        for (int i = 0; i < BlueprintChestBlockEntity.BLUEPRINT_SLOTS; i++) {
            assertFalse(menu.slots.get(i).isActive(), "复印页蓝图槽应隐藏");
            assertTrue(menu.slots.get(BlueprintChestMenu.COPY_SLOT_START + i).isActive(),
                    "复印页复印槽应可见");
        }
        assertFalse(menu.slots.get(BlueprintChestBlockEntity.PAPER_SLOT).isActive(),
                "复印页不应显示纸槽");
        assertTrue(menu.slots.get(BlueprintChestMenu.PLAYER_INV_START).isActive());
    }

    @Test
    void nonBlueprintAndPaperRouting() {
        BlueprintChestBlockEntity chest = newChest();
        assertFalse(chest.getItemHandler().isItemValid(0, new ItemStack(Items.PAPER)));
        assertTrue(chest.getItemHandler().isItemValid(BlueprintChestBlockEntity.PAPER_SLOT,
                new ItemStack(Items.PAPER)));
    }
}
