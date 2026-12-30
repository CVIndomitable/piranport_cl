package com.piranport.artillery.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.piranport.PiranPort;
import com.piranport.network.CannonDefinitionsPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.io.BufferedReader;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import java.util.HashSet;

/** 加载 data/piranportr/artillery/cannons/ 下的火炮 JSON 配置 */
@EventBusSubscriber(modid = PiranPort.MOD_ID)
public class ArtilleryConfig extends SimplePreparableReloadListener<Map<String, ArtilleryCannonData>> {
    private static final Gson GSON = new GsonBuilder().create();


    private static volatile Map<String, ArtilleryCannonData> serverData = Map.of();
    private static volatile Map<String, ArtilleryCannonData> clientData = Map.of();
    private static final Map<String, CannonDefinition> DEFINITIONS = new HashMap<>();
    private static final Set<String> MISSING_WARNINGS = new HashSet<>();

    @Override
    protected Map<String, ArtilleryCannonData> prepare(ResourceManager manager, ProfilerFiller profiler) {
        Map<String, ArtilleryCannonData> result = new HashMap<>();
        for (Map.Entry<ResourceLocation, Resource> entry : manager.listResources("artillery/cannons",
                loc -> loc.getPath().endsWith(".json")).entrySet()) {
            ResourceLocation loc = entry.getKey();
            String name = loc.getPath().replaceFirst(".*artillery/cannons/", "").replace(".json", "");
            try (BufferedReader reader = entry.getValue().openAsReader()) {
                ArtilleryCannonData data = GSON.fromJson(reader, ArtilleryCannonData.class);
                if (data != null) {
                    CannonDefinition definition = new CannonDefinition(loc, data);
                    if (!definition.isValid()) {
                        PiranPort.LOGGER.error("Invalid artillery definition {}: {}", loc,
                                String.join("; ", definition.validationErrors()));
                        continue;
                    }
                    result.put(name, data);
                }
            } catch (Exception e) {
                PiranPort.LOGGER.warn("Failed to load artillery config: {}", loc, e);
            }
        }
        return result;
    }

    @Override
    protected void apply(Map<String, ArtilleryCannonData> data, ResourceManager manager, ProfilerFiller profiler) {
        serverData = Map.copyOf(data);
        DEFINITIONS.clear();
        data.forEach((name, cannon) -> {
            // 定义 ID 与物品/覆盖使用的 cannonName 对齐；JSON 所在目录是资源路径，不是逻辑 ID 的一部分。
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, name);
            DEFINITIONS.put(name, new CannonDefinition(id, cannon));
        });
        MISSING_WARNINGS.clear();
        PiranPort.LOGGER.info("Loaded {} artillery cannon config(s)", data.size());
    }

    public static ArtilleryCannonData get(String name) {
        ArtilleryCannonData data = activeData().get(name);
        if (data != null) return data;
        if (MISSING_WARNINGS.add(name)) {
            PiranPort.LOGGER.error("Missing artillery cannon definition '{}'; using default fallback", name);
        }
        return ArtilleryCannonData.DEFAULT;
    }

    /** 查询规范定义；新代码应优先使用此入口而不是把配置名与数据拆开传递。 */
    public static Optional<CannonDefinition> findDefinition(String name) {
        return Optional.ofNullable(DEFINITIONS.get(name));
    }

    /** 缺失时返回空，供启动检查和兼容层区分“缺配置”和“合法默认值”。 */
    public static Optional<ArtilleryCannonData> find(String name) {
        var server = ServerLifecycleHooks.getCurrentServer();
        boolean serverSide = server != null && (server.isDedicatedServer() || server.isSameThread());
        return Optional.ofNullable((serverSide ? serverData : clientData).get(name));
    }

    /** 获取所有已加载的火炮名称，供终端参数目录建立索引。 */
    public static Set<String> getAllCannonNames() {
        return activeData().keySet();
    }

    /** 客户端只替换当前连接的快照，单人游戏的服务端仍拥有独立的数据。 */
    public static void replaceClientData(Map<String, ArtilleryCannonData> data) {
        clientData = Map.copyOf(data);
    }

    private static Map<String, ArtilleryCannonData> activeData() {
        var server = ServerLifecycleHooks.getCurrentServer();
        boolean serverSide = server != null && (server.isDedicatedServer() || server.isSameThread());
        if (serverSide) return serverData;
        return FMLEnvironment.dist == Dist.CLIENT ? clientData : serverData;
    }

    @SubscribeEvent
    public static void sync(OnDatapackSyncEvent event) {
        var payload = new CannonDefinitionsPayload(serverData);
        event.getRelevantPlayers().filter(player -> player.connection.hasChannel(CannonDefinitionsPayload.TYPE))
                .forEach(player -> PacketDistributor.sendToPlayer(player, payload));
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new ArtilleryConfig());
    }
}
