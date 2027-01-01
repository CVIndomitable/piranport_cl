package com.piranport.client;

import com.piranport.aviation.ClientFireControlData;
import com.piranport.aviation.ClientReconData;
import com.piranport.client.input.FireControlInputHandler;
import com.piranport.network.ReconExitPayload;
import org.lwjgl.glfw.GLFW;
import com.piranport.client.CameraShakeHandler;
import com.piranport.combat.TransformationManager;
import com.piranport.client.input.ClientInputCoordinator;
import com.piranport.PiranPort;
import com.piranport.entitycore.ClientEntityCoreData;
import com.piranport.network.EntityCoreRevertPayload;
import com.piranport.network.RecallAllAircraftPayload;
import com.piranport.network.SkinRevertPayload;
import com.piranport.skin.ClientSkinData;
import net.minecraft.ChatFormatting;
import com.piranport.artillery.ArtilleryItem;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.RandomSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = PiranPort.MOD_ID, value = Dist.CLIENT)
public class ClientGameEvents {

    /** Phase 5: 瞄准镜模式下缩放 FOV */
    @SubscribeEvent
    public static void onComputeFov(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov event) {
        if (com.piranport.client.ClientScopeHandler.isFullyScoped()) {
            float zoom = com.piranport.client.ClientScopeHandler.getZoomLevel();
            if (zoom > 0.1f) {
                event.setFOV(event.getFOV() / zoom);
            }
        }
    }

    // P1修复: 使用静态RandomSource实例，避免每帧创建导致震动不连续
    private static final RandomSource SHAKE_RANDOM = RandomSource.create();

    /** Phase 10: 屏幕震动 — 在相机角度计算后施加随机偏移 */
    @SubscribeEvent
    public static void onComputeCameraAngles(net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles event) {
        if (CameraShakeHandler.isShaking()) {
            // 倍率走调试终端 global.camera_shake.intensity_scale，0 即完全关闭震动。
            float intensity = CameraShakeHandler.getShakeIntensity()
                    * com.piranport.config.ModEquipmentConfig.CAMERA_SHAKE_SCALE.get().floatValue();
            if (intensity > 0) {
                event.setYaw(event.getYaw() + (SHAKE_RANDOM.nextFloat() - 0.5f) * intensity * 2);
                event.setPitch(event.getPitch() + (SHAKE_RANDOM.nextFloat() - 0.5f) * intensity * 2);
                event.setRoll(event.getRoll() + (SHAKE_RANDOM.nextFloat() - 0.5f) * intensity * 0.5f);
            }
        }
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        if (!Screen.hasShiftDown()) return;
        for (String key : SurvivalSources.keys(event.getItemStack())) {
            event.getToolTip().add(SurvivalSources.text(key).copy().withStyle(ChatFormatting.GRAY));
        }
        int load = TransformationManager.getItemLoad(event.getItemStack());
        if (load == 0) return;
        event.getToolTip().add(
                Component.translatable("tooltip.piranportr.weight", load)
                        .withStyle(ChatFormatting.GRAY)
        );
    }

    /** 空手 + 蹲下 + 右键 → 恢复皮肤并返还核心；空手 + 右键（不蹲下、已变身）→ 召回所有飞机 */
    @SubscribeEvent
    public static void onRightClickEmpty(PlayerInteractEvent.RightClickEmpty event) {
        // 侦察模式下阻止所有空手操作以防止错误
        if (ClientReconData.isInReconMode()) return;

        if (event.getEntity().isShiftKeyDown()) {
            tryRevertEmptyHand(event.getEntity());
            return;
        }
        // 空手右键 → 召回所有飞机
        if (TransformationManager.isPlayerTransformed(event.getEntity())) {
            PacketDistributor.sendToServer(new RecallAllAircraftPayload());
        }
    }

    /**
     * 空手 + 蹲下 + 右键 指向方块时 NeoForge 走 RightClickBlock 而不是 RightClickEmpty，
     * 需要在这里同样触发脱下路径，否则玩家感觉「核心脱不下来」。
     * 副本讲台有自己的潜行右键逻辑（钥匙撤取），那里不准脱核心。
     */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity().level().isClientSide() == false) return;
        if (ClientReconData.isInReconMode()) return;
        if (!event.getEntity().isShiftKeyDown()) return;
        if (!event.getEntity().getMainHandItem().isEmpty()
                || !event.getEntity().getOffhandItem().isEmpty()) return;
        // 讲台 block 自己接管 shift+右键（撤钥匙），避免变身玩家右键讲台时被误脱
        if (event.getEntity().level().getBlockState(event.getPos()).getBlock()
                instanceof com.piranport.dungeon.block.DungeonLecternBlock) return;
        tryRevertEmptyHand(event.getEntity());
    }

    private static void tryRevertEmptyHand(Player player) {
        int currentEntityCore = ClientEntityCoreData.getActiveEntityCore(player.getUUID());
        if (currentEntityCore > 0) {
            PacketDistributor.sendToServer(new EntityCoreRevertPayload());
            return;
        }
        int currentSkin = ClientSkinData.getActiveSkin(player.getUUID());
        if (currentSkin > 0) {
            PacketDistributor.sendToServer(new SkinRevertPayload());
        }
    }

    /**
     * 第一人称手持规则：
     * <ul>
     *   <li>侦察模式：全部隐藏（摄像机在飞机上）</li>
     *   <li>已变身：只隐藏「已挂在舰装上」的武器（判断同第三人称，见
     *       {@link RiggingClientState#isHandItemHidden}）；关闭第一人称舰装时仍显示手持飞机，
     *       副手变身核心隐藏，工具/食物/方块等普通物品原版显示</li>
     * </ul>
     */
    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (ClientReconData.isInReconMode()) {
            event.setCanceled(true);
            return;
        }
        net.minecraft.client.player.AbstractClientPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        boolean mainHand = event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND;
        if (mainHand && event.getItemStack().getItem() instanceof com.piranport.item.AircraftItem
                && !com.piranport.config.ModEquipmentConfig.RIGGING_FP_ENABLED.get()) return;
        if (RiggingClientState.isHandItemHidden(player, mainHand, event.getItemStack())) {
            event.setCanceled(true);
        }
    }

    /** 烟雾隐身：观察者有隐身效果（身处烟雾）时不渲染其他实体 */
    @SubscribeEvent
    public static void onRenderLiving(RenderLivingEvent.Pre<?, ?> event) {
        var viewer = Minecraft.getInstance().player;
        if (viewer != null && viewer.hasEffect(MobEffects.INVISIBILITY) && event.getEntity() != viewer) {
            event.setCanceled(true);
        }
    }

    /**
     * 变身/侦察状态下接管原版「选取方块」的点击队列。
     *
     * <p>WHY: 原版 keyPickItem 默认绑定鼠标中键，与火控选择键头碰头。实测时序
     * （neoforge-21.1.265-sources）：{@code Minecraft.tick()} 内先发 Pre
     * （ClientHooks.fireClientTickPre），再调 {@code handleKeybinds()}（消费
     * keyPickItem 并执行 pickBlock），最后发 Post。所以在 Post 阶段才清队列已经晚了
     * 一步，必须挂在 tick 头部的 Pre；否则创造模式下每按一次火控中键都会替换快捷栏物品。
     *
     * <p><b>仅当两个键确实撞车时才吞</b>：若玩家把「选取方块」改绑到别的键，或把
     * 火控选择改绑到别的键，两者已不再冲突，此时必须放行原版行为——否则玩家会在
     * 变身态下凭空失去「选取方块」功能。
     */
    @SubscribeEvent
    public static void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (!keysCollide(mc.options.keyPickItem, ModKeyMappings.FIRE_CONTROL_SELECT)) return;
        boolean transformed = TransformationManager.isPlayerTransformed(mc.player);
        boolean inRecon = ClientReconData.isInReconMode();
        boolean creativeAim = mc.player.getAbilities().instabuild
                && mc.player.getMainHandItem().getItem() instanceof ArtilleryItem;
        if (transformed || inRecon || creativeAim) {
            while (mc.options.keyPickItem.consumeClick()) {
                // 吞噬原版 pick block，避免与火控中键冲突
            }
        }
    }

    /**
     * 出口传送门的镜头扭曲：在玩家自身 tick <b>之后</b>把
     * {@code LocalPlayer.spinningEffectIntensity} 抬上去。
     *
     * <p>WHY 用 Post：{@code LocalPlayer#handleConfusionTransitionEffect} 在玩家 tick 里
     * 按 -0.05/tick 衰减这个字段；写在 Pre 的值当 tick 就会被扣掉，拿不到完整的上升曲线。</p>
     */
    @SubscribeEvent
    public static void onClientTickPost(ClientTickEvent.Post event) {
        com.piranport.dungeon.client.ClientPortalTransit.tick();

        // 维度兜底：副本 HUD（含 Boss 铭牌）只在副本维度里画。跨维度传送偶尔不会走
        // ClientPlayerNetworkEvent.Clone，服务端清空包也可能丢；这里按玩家当前维度自检，
        // 只要不在副本维度就清掉，避免回主世界后血条还挂在屏幕上。
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && com.piranport.dungeon.client.DungeonHudLayer.isInDungeon()
                && !mc.level.dimension().location().equals(
                        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                                PiranPort.MOD_ID, "dungeon"))) {
            com.piranport.dungeon.client.DungeonHudLayer.clearDungeonState();
        }
    }

    @SubscribeEvent
    public static void onPortalTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof com.piranport.dungeon.entity.DungeonPortalEntity portal)
                || !portal.level().isClientSide() || portal.tickCount % 4 != 0
                || !com.piranport.dungeon.client.BranchDoorClientState.isLit(portal)) return;
        double angle = portal.tickCount * 0.1;
        portal.level().addParticle(net.minecraft.core.particles.ParticleTypes.PORTAL,
                portal.getX() + Math.cos(angle), portal.getY() + portal.level().random.nextDouble() * 3,
                portal.getZ() + Math.sin(angle), 0, 0.02, 0);
    }

    /**
     * 出口传送门的紫色遮罩：自己画，不挂原版反胃效果。
     *
     * <p>WHY 挂在准星覆层的 Pre：原版把眩晕遮罩画在 {@code gui.render()} 之前，
     * 准星是第一个 GUI 覆层，挂它的 Pre 能拿到最接近原版的层次（遮罩在 HUD 之下）；
     * 同时 F1 隐藏 GUI 时准星不渲染，遮罩也自然不画。</p>
     */
    @SubscribeEvent
    public static void onRenderGuiLayerPre(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        if (net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR.equals(event.getName())) {
            com.piranport.dungeon.client.ClientPortalTransit.renderOverlay(event.getGuiGraphics());
        }
    }

    /**
     * 两个按键绑定是否会真的抢同一次按键（物理键码相同，且修饰键语义重叠）。
     *
     * <p>WHY: 光比对键码不够。NeoForge 允许给绑定挂 {@link KeyModifier}（Ctrl / Shift），
     * 玩家把「选取方块」绑到中键、火控绑到 Ctrl+中键时两者本可共存，只比键码会误判成
     * 撞车、把原版 pick block 白白吞掉。这里复用原版 {@link KeyMapping#same} 的语义：
     * 只有修饰键完全相同、或其中一方为 {@link KeyModifier#NONE} 时才算冲突。
     */
    public static boolean keysCollide(KeyMapping a, KeyMapping b) {
        if (!a.getKey().equals(b.getKey())) return false;
        KeyModifier modA = a.getKeyModifier();
        KeyModifier modB = b.getKeyModifier();
        return modA == modB || modA == KeyModifier.NONE || modB == KeyModifier.NONE;
    }

    /** 在原版记录按键前消费侦察点击，避免退出后长按继续使用手中物品。 */
    @SubscribeEvent
    public static void onReconMousePress(InputEvent.MouseButton.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (!ClientReconData.isInReconMode() || event.getAction() != GLFW.GLFW_PRESS
                || mc.screen != null || mc.getOverlay() != null || !mc.mouseHandler.isMouseGrabbed()) return;

        if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            event.setCanceled(true);
            FireControlInputHandler.selectReconTarget(mc);
        } else if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            event.setCanceled(true);
            PacketDistributor.sendToServer(new ReconExitPayload());
        }
    }

    /**
     * 手持火炮时在输入端完全屏蔽左键挖掘。
     * 在 player.swing() 之前触发，能同时阻止手臂动画和进度条。
     * 若需调试可取消下方 LOGGER 注释。
     */
    @SubscribeEvent
    public static void onInteractionKeyMapping(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.isUseItem() && mc.player != null
                && com.piranport.client.ClientTorpedoGuidance.isActive()) {
            event.setCanceled(true);
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                    new com.piranport.network.TorpedoGuidanceExitPayload());
            com.piranport.client.ClientTorpedoGuidance.handleEnd();
            return;
        }

        if (!event.isAttack()) return;
        if (mc.player == null) return;

        ItemStack mainHand = mc.player.getMainHandItem();
        if (mainHand.getItem() instanceof ArtilleryItem) {
            event.setCanceled(true);
            event.setSwingHand(false);
            // 调试日志（如需启用，取消注释即可）：
            // PiranPort.LOGGER.debug("Blocked mining attempt while holding artillery");
        }
    }

    /** Issue 6: 手持火炮时屏蔽左键挖掘，防止装填时持续挖掘 */
    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        var player = event.getEntity();
        if (player == null) return;
        
        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.getItem() instanceof com.piranport.artillery.ArtilleryItem) {
            event.setCanceled(true);
        }
    }

    // 退回主菜单后可能一直没有下一帧世界渲染，必须在卸载时主动断开静态引用。
    private static void clearWorldVisuals(ClientLevel oldLevel) {
        BattleReportHud.clear();
        AircraftLaunchVisualClientState.clearLevel(oldLevel);
        AircraftLandingVisualClientState.clearLevel(oldLevel);
        ProjectileLandingMarkerRenderer.clearLevel(oldLevel);
        if (oldLevel == null || Minecraft.getInstance().level == oldLevel) AircraftLaunchPoseClientState.clear();
        if (oldLevel == null) EntityCorePlayerRenderHandler.clearCache();
        else EntityCorePlayerRenderHandler.clearLevel(oldLevel);
    }

    @SubscribeEvent
    public static void onWorldUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel oldLevel) {
            clearWorldVisuals(oldLevel);
            com.piranport.compat.maid.combat.ClientMaidCombatStats.clear();
        }
    }

    // 同维度重生会复用世界，按旧玩家清理，保留其他玩家尚在播放的动画。
    private static void forgetPlayerVisuals(AbstractClientPlayer player) {
        EntityCorePlayerRenderHandler.forgetPlayer(player);
        AircraftLaunchVisualClientState.forgetPlayer(player);
        AircraftLandingVisualClientState.forgetPlayer(player);
        if (player.level() == Minecraft.getInstance().level) AircraftLaunchPoseClientState.forgetPlayer(player.getId());
    }

    @SubscribeEvent
    public static void onPlayerLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof AbstractClientPlayer player) forgetPlayerVisuals(player);
    }

    /** 断开连接时清理所有客户端静态状态，防止跨服数据泄露 */
    @SubscribeEvent
    public static void onClientDisconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientFireControlData.clear();
        com.piranport.compat.maid.combat.ClientMaidCombatStats.clear();
        ClientReconData.clearRecon();
        ClientInputCoordinator.resetClientState();
        ClientSkinData.clear();
        ClientEntityCoreData.clear();
        clearWorldVisuals(null);
        FireControlHudLayer.clearCache();
        com.piranport.client.ClientScopeHandler.clear();
        com.piranport.dungeon.client.DungeonHudLayer.clearDungeonState();
        com.piranport.dungeon.network.ClientDungeonData.clear();
        com.piranport.dungeon.client.ClientPortalTransit.clear();
    }

    /**
     * 跨越维度（下界/末地/换图）或死亡重生时清理客户端静态状态。
     *
     * <p>跨维度/重生时玩家并没有断线，{@code LoggingOut} 不会触发，但客户端上的战力缓存
     * 仍绑在旧玩家实体上，必须在这里清一遍。用 {@code Clone}（服务端 {@code PlayerList#respawn}
     * 与 {@code ServerPlayer#changeDimension} 都会走到 {@code ClientPacketListener#handleRespawn}，
     * NeoForge 在那里 post 本事件）：它覆盖「死亡重生」与「换维度」两种换实体的场景，
     * 而 {@code LoggedIn} 只在真正登录那一次触发。{@code resetClientState} 是幂等的，重复调用安全。
     */
    @SubscribeEvent
    public static void onClientPlayerClone(ClientPlayerNetworkEvent.Clone event) {
        forgetPlayerVisuals(event.getOldPlayer());
        if (event.getOldPlayer().level() != event.getNewPlayer().level()) {
            clearWorldVisuals((ClientLevel) event.getOldPlayer().level());
        }
        FireControlHudLayer.clearCache();
        ClientInputCoordinator.resetClientState();
        // 换维度/重生都可能复用客户端 HUD 静态状态；离开副本时不能把关卡和节点
        // 文案带到主世界。服务端仍会发送显式空状态，这里作为客户端换实体兜底。
        com.piranport.dungeon.client.DungeonHudLayer.clearDungeonState();
        // 传送演出可能正卡在跨维度/重生瞬间，换实体后镜头不能再继续晃。
        com.piranport.dungeon.client.ClientPortalTransit.clear();
    }
}
