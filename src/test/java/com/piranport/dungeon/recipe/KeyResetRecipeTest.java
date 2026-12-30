package com.piranport.dungeon.recipe;

import com.mojang.serialization.JsonOps;
import com.google.gson.JsonParser;
import com.piranport.dungeon.key.DungeonKeyItem;
import com.piranport.dungeon.key.DungeonProgress;
import com.piranport.registry.DungeonKeyItems;
import com.piranport.registry.ModItems;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 钥匙复制配方的<b>服务端结算</b>路径（{@code matches} / {@code assemble}）。
 *
 * <p>这里刻意不走 {@code getResultItem}：{@code CraftingMenu.slotChangedCraftingGrid} 在服务端
 * 只认 {@code assemble}，JEI / 配方书展示才用 {@code getResultItem}。本测试证明
 * 「按七格铝+铜摆好后复制到别的关卡」不会发生：每条配方只认自己声明的 {@code key}，
 * 左上 Ingredient 也只包含这一种钥匙。</p>
 *
 * <p>注册表使用项目共享测试夹具。</p>
 *
 * <p><b>必须用 {@code mc-bootstrap} 标签单独跑：</b>普通单测依赖「JVM 从未 bootstrap」
 * （见 {@code DungeonDataValidator.registriesAvailable()}），而 bootstrap 后的
 * {@code BuiltInRegistries} 已冻结、且会让副本数据包校验去检查测试环境里没注册的模组条目。
 * Gradle 里 {@code test} 排除本标签，{@code mcBootstrapTest} 在独立 JVM 只跑本标签。</p>
 */
@Tag("mc-bootstrap")
class KeyResetRecipeTest {

    private static final String NS = "piranportr";

    /** 与 DungeonKeyItems.MAINLINE_STAGES 保持一致的测试镜像；下面会断言两者相等。 */
    private static final List<String> ALL_STAGES = List.of(
            "1-1", "1-2", "1-3", "1-4",
            "2-1", "2-2", "2-3", "2-4",
            "3-1", "3-2", "3-3", "3-4",
            "4-1", "4-2", "4-3", "4-4",
            "5-1", "5-2", "5-3", "5-4", "5-5",
            "6-1", "6-2", "6-3", "6-4",
            "7-1", "7-2", "7-3", "7-4", "7-5");

    private static DungeonKeyItem key32;
    private static DungeonKeyItem key51;
    private static DungeonKeyItem genericKey;
    private static Item aluminum;

    @BeforeAll
    static void bootstrap() {
        ModRegistryFixture.bootstrap();
        key32 = (DungeonKeyItem) ModItems.stageDungeonKey("3-2");
        key51 = (DungeonKeyItem) ModItems.stageDungeonKey("5-1");
        genericKey = ModItems.DUNGEON_KEY.get();
        aluminum = ModItems.ALUMINUM_INGOT.get();

        // 关卡表必须与注册表一致（防止 MAINLINE_STAGES 与 chapters JSON 漂移）。
        assertEquals(ALL_STAGES, DungeonKeyItems.ALL_STAGES);
        assertTrue(DungeonKeyItems.isFinalStage("1-4"));
        assertFalse(DungeonKeyItems.isFinalStage("5-4"));
        assertEquals("5-5", DungeonKeyItems.nextStage("5-4"));
        assertNull(DungeonKeyItems.nextStage("7-5"));

    }

    /** 关卡钥匙：左上自己的钥匙 + 正中铜锭 + 其余七格铝锭。 */
    @Test
    void mainlineLayoutMatchesAndCopiesSourceStage() {
        KeyResetRecipe recipe = copyOf("dungeon_key_3_2");
        ItemStack usedKey = new ItemStack(key32);
        UUID owner = UUID.randomUUID();
        UUID instance = UUID.randomUUID();
        DungeonProgress progress = new DungeonProgress("B", Set.of("A"), Set.of("A", "B"), 1234L, true,
                java.util.Map.of(owner, java.util.Map.of("A", "B")));
        DungeonKeyItem.setProgress(usedKey, progress);
        DungeonKeyItem.setInstanceId(usedKey, instance);

        CraftingInput input = mainlineInput(usedKey);
        assertTrue(recipe.matches(input, null), "合法摆法应匹配");

        ItemStack result = recipe.assemble(input, null);
        assertSame(key32, result.getItem(), "复制的钥匙必须仍是 3-2 钥匙，不能变别的关卡");
        assertEquals("3-2", DungeonKeyItem.getStageId(result));
        assertEquals(DungeonProgress.EMPTY, DungeonKeyItem.getProgress(result));
        assertNull(DungeonKeyItem.getInstanceId(result), "instanceId 应清除");
        ItemStack remaining = recipe.getRemainingItems(input).get(0);
        assertEquals(progress, DungeonKeyItem.getProgress(remaining));
        assertEquals(instance, DungeonKeyItem.getInstanceId(remaining));
    }

    /**
     * 根因回归：每条复制配方的左上 Ingredient 只能匹配自己声明的钥匙。
     *
     * <p>旧实现把七章钥匙塞进同一个 Ingredient，JEI「+」/ 原版配方书自动摆放时
     * 会从背包里挑第一个匹配项（通常是第一章钥匙），于是复制 5 章钥匙却产出 1 章钥匙。
     * 拆成按钥匙物品的配方后，3-2 配方不可能接受 5-1 钥匙，自动摆放也无从抓错。</p>
     */
    @Test
    void copyRecipeIngredientAcceptsOnlyItsOwnKey() {
        KeyResetRecipe recipe = copyOf("dungeon_key_3_2");
        var keyIngredient = recipe.getIngredients().get(0);
        assertTrue(keyIngredient.test(new ItemStack(key32)));
        assertFalse(keyIngredient.test(new ItemStack(key51)),
                "3-2 复制配方不能接受 5-1 钥匙，否则自动摆放会复制错关卡");
        assertFalse(keyIngredient.test(new ItemStack(genericKey)));

        // 反向：3-2 钥匙也不能被 5-1 配方接受。
        KeyResetRecipe other = copyOf("dungeon_key_5_1");
        assertFalse(other.getIngredients().get(0).test(new ItemStack(key32)));
    }

    /** 空白关卡钥匙（无 progress 组件）复制后仍是同一把物品。 */
    @Test
    void blankStageKeyCopiesItsOwnItem() {
        KeyResetRecipe recipe = copyOf("dungeon_key_5_1");
        ItemStack blank = new ItemStack(key51);

        CraftingInput input = mainlineInput(blank);
        assertTrue(recipe.matches(input, null));

        ItemStack result = recipe.assemble(input, null);
        assertSame(key51, result.getItem());
        assertEquals("5-1", DungeonKeyItem.getStageId(result));
    }

    /** 通用活动钥匙：正中末影之眼 + 七格紫水晶，产物仍应是那把活动钥匙。 */
    @Test
    void activityLayoutCopiesSourceKey() {
        KeyResetRecipe recipe = new KeyResetRecipe(0, true, CraftingBookCategory.MISC);
        ItemStack activity = new ItemStack(genericKey);
        DungeonKeyItem.setStageId(activity, "delusion_1");
        DungeonKeyItem.setProgress(activity, new DungeonProgress("B", Set.of("A"), Set.of("A", "B"), 100L, true));
        DungeonKeyItem.setInstanceId(activity, UUID.randomUUID());

        CraftingInput input = activityInput(activity);
        assertTrue(recipe.matches(input, null));

        ItemStack result = recipe.assemble(input, null);
        assertSame(genericKey, result.getItem());
        assertEquals("delusion_1", DungeonKeyItem.getStageId(result));
        assertEquals(DungeonProgress.EMPTY, DungeonKeyItem.getProgress(result));
        assertNull(DungeonKeyItem.getInstanceId(result));
    }

    /**
     * 《副本/18》：金猫猫与 ulan 也是活动钥匙，必须用末影之眼 + 紫水晶摆法；
     * 早先 {@code isActivityKey} 只认 delusion_/hell_，这两把会被错当成主线钥匙。
     */
    @Test
    void goldencatcatAndUlanUseActivityLayout() {
        KeyResetRecipe activityRecipe = new KeyResetRecipe(0, true, CraftingBookCategory.MISC);

        for (String stage : new String[]{"goldencatcat", "ulan"}) {
            ItemStack key = new ItemStack(genericKey);
            DungeonKeyItem.setStageId(key, stage);
            assertTrue(activityRecipe.matches(activityInput(key), null),
                    stage + " 应该走活动钥匙摆法（末影之眼 + 紫水晶）");
        }
    }

    /**
     * 数据包里的复制配方 JSON 必须能被 {@link KeyResetRecipe.Serializer#CODEC} 解出来，
     * 且 {@code key} 与文件名、展示产物对得上。30 关各一条 + 活动通用，缺一条就复制不了对应钥匙。
     */
    @Test
    void bundledCopyRecipeJsonFilesDecode() throws Exception {
        Path dir = Path.of("src/main/resources/data/piranportr/recipe");

        for (String stage : ALL_STAGES) {
            String file = "dungeon_key_copy_" + stage.replace('-', '_') + ".json";
            ResourceLocation expected = itemRl(stage);
            var json = JsonParser.parseString(Files.readString(dir.resolve(file))).getAsJsonObject();
            KeyResetRecipe recipe = KeyResetRecipe.Serializer.CODEC.codec()
                    .parse(JsonOps.INSTANCE, json)
                    .getOrThrow();
            assertEquals(expected, recipe.keyId(), file + " 的 key 字段不对");
            assertFalse(recipe.activity(), file);
            assertSame(BuiltInRegistries.ITEM.get(expected),
                    recipe.getResultItem(null).getItem(), file + " 的展示产物不对");
        }

        var activityJson = JsonParser.parseString(
                Files.readString(dir.resolve("dungeon_key_copy.json"))).getAsJsonObject();
        KeyResetRecipe activityRecipe = KeyResetRecipe.Serializer.CODEC.codec()
                .parse(JsonOps.INSTANCE, activityJson)
                .getOrThrow();
        assertNull(activityRecipe.keyId());
        assertEquals(0, activityRecipe.chapter());
        assertTrue(activityRecipe.activity());

        try (var paths = Files.list(dir)) {
            assertEquals(30, paths.filter(p -> p.getFileName().toString()
                    .matches("dungeon_key_copy_\\d+_\\d+\\.json")).count(),
                    "30 关各需要一条复制配方，否则该关钥匙无法复制");
        }
    }

    /**
     * 展示侧回归：本配方的展示结果必须是它自己声明的钥匙，不能是别的关卡。
     */
    @Test
    void displayResultIsTheRecipeOwnKey() {
        KeyResetRecipe recipe = copyOf("dungeon_key_3_2");
        ItemStack shown = recipe.getResultItem(null);
        assertFalse(shown.isEmpty(), "结果为空会被 JEI 直接过滤掉（CategoryRecipeValidator）");
        assertSame(key32, shown.getItem(), "3-2 复制配方应展示 3-2 钥匙");

        KeyResetRecipe other = copyOf("dungeon_key_5_1");
        assertSame(key51, other.getResultItem(null).getItem());
    }

    /**
     * 记录一条原版限制（不是本模组能靠配方侧修掉的）：配方书放料时用
     * {@code StackedContents.fromStackingIndex()} 新建<b>默认组件</b>的栈，再用
     * {@code Inventory.findSlotMatchingUnusedItem()}（{@code isSameItemSameComponents}）
     * 去背包里找源物品。带 progress / instanceId 的钥匙因此永远匹配不上，
     * 点配方书里的复制配方只会放上铜锭和铝锭、放不进钥匙。
     *
     * <p>这也是为什么不能靠「让玩家走配方书」来复制：必须手工把钥匙放到左上格。</p>
     */
    @Test
    void vanillaRecipeBookCannotPlaceKeyWithComponents() {
        ItemStack usedKey = new ItemStack(key32);
        DungeonKeyItem.setProgress(usedKey,
                new DungeonProgress("B", Set.of("A"), Set.of("A"), 100L, true));
        DungeonKeyItem.setInstanceId(usedKey, UUID.randomUUID());

        // 记账只看物品 id：配方书认为"背包里有可用的钥匙"。
        assertEquals(
                net.minecraft.world.entity.player.StackedContents.getStackingIndex(new ItemStack(key32)),
                net.minecraft.world.entity.player.StackedContents.getStackingIndex(usedKey));

        // 放料时却拿默认组件栈去找，组件不同 → 找不到。
        ItemStack representative = net.minecraft.world.entity.player.StackedContents
                .fromStackingIndex(net.minecraft.world.entity.player.StackedContents.getStackingIndex(usedKey));
        assertTrue(representative.is(key32));
        assertFalse(ItemStack.isSameItemSameComponents(representative, usedKey),
                "带组件的已使用钥匙与原版配方书的默认组件栈不相等，配方书放不进合成格");
    }

    private static KeyResetRecipe copyOf(String itemName) {
        return new KeyResetRecipe(ResourceLocation.fromNamespaceAndPath(NS, itemName),
                CraftingBookCategory.MISC);
    }

    private static String itemId(String stage) {
        return "dungeon_key_" + stage.replace('-', '_');
    }

    private static ResourceLocation itemRl(String stage) {
        return ResourceLocation.fromNamespaceAndPath(NS, itemId(stage));
    }

    private static CraftingInput mainlineInput(ItemStack key) {
        List<ItemStack> items = new ArrayList<>();
        items.add(key);
        for (int i = 1; i < 9; i++) {
            items.add(i == 4 ? new ItemStack(Items.COPPER_INGOT) : new ItemStack(aluminum));
        }
        return CraftingInput.of(3, 3, items);
    }

    private static CraftingInput activityInput(ItemStack key) {
        List<ItemStack> items = new ArrayList<>();
        items.add(key);
        for (int i = 1; i < 9; i++) {
            items.add(i == 4 ? new ItemStack(Items.ENDER_EYE)
                    : new ItemStack(Items.AMETHYST_SHARD));
        }
        return CraftingInput.of(3, 3, items);
    }

}
