package com.piranport.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.piranport.PiranPort;
import com.piranport.artillery.ArtilleryItem;
import com.piranport.artillery.config.ArtilleryCannonData;
import com.piranport.aviation.ClientFireControlData;
import com.piranport.combat.BallisticSolver;
import com.piranport.combat.CombatTargeting;
import com.piranport.combat.FireControlPrediction;
import com.piranport.combat.FireControlTargetState;
import com.piranport.combat.TransformationManager;
import com.piranport.combat.util.CombatFireUtils;
import com.piranport.component.LoadedAmmo;
import com.piranport.config.ModArtilleryConfig;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.config.ModProjectilesConfig;
import com.piranport.item.TorpedoItem;
import com.piranport.item.TorpedoLauncherItem;
import com.piranport.item.MissileLauncherItem;
import com.piranport.registry.ModDataComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.UUID;

/**
 * 火控可视化预测（策划决策/火控/06）。纯客户端：不改火控列表，不向服务端发坐标。
 *
 * <ul>
 *   <li>手持火炮：当前预瞄目标前方的预测落点画成 <b>HUD 标记</b>（固定像素大小），
 *       准星射线进入落点球范围（世界空间判定，半径 1 格）时标记变绿。
 *       锁定多个目标时，准星方向离谁最近，预瞄圈就归谁。</li>
 *   <li>手持鱼雷发射器：世界里从玩家画白线到水平拦截点，多联装再画以该线为轴的扇形，
 *       圆心角 = 2 × max|散布角|；拦截点本身同样画成 HUD 标记。
 *       玩家水平朝向落在扇形（单管 ±1°）内时标记变绿。</li>
 *   <li>手持火箭弹 / 防空导弹发射器：世界里画白色拦截线，拦截点同样画成 HUD 标记。
 *       火箭弹压到发射高度；防空导弹保留目标高度（猎物在空中）。</li>
 * </ul>
 * 目标速度按 5 tick 位置采样窗口计算；每个客户端 tick 重算，渲染阶段只绘制最近结果并插值。
 *
 * <p><b>为什么预瞄点画在 HUD 而不是世界里</b>：世界空间的球按透视缩小，越远越小越快看不清
 * （远距离狙击恰恰是最需要落点提示的场景）。改成把落点投影到屏幕、以固定像素尺寸绘制后，
 * 屏幕距离仍能传达"偏左/偏右"，而"看得清"不再随距离劣化。鱼雷的线/扇形是 3D 跨度，
 * 投影到屏幕等于退化成一条线，所以那部分保留在世界空间。
 */
@EventBusSubscriber(modid = PiranPort.MOD_ID, value = Dist.CLIENT)
public final class FireControlVisualRenderer {

    private static final double MAX_RENDER_DISTANCE = 256.0;
    private static final double GRAVITY_SCALE = 196.0;
    private static final double MIN_SPEED = 1.0e-3;
    /** 落点球直径 1.0 格（文档 §4）。 */
    static final double SPHERE_RADIUS = 0.5;
    private static final double SINGLE_TUBE_ACTIVE_DEG = 1.0;
    /** HUD 预瞄标记半径（GUI 缩放像素）与贴边留白。 */
    private static final int HUD_RADIUS = 7;
    private static final int HUD_MARGIN = 12;
    /** 圆圈环宽（像素）：1 = 只有最外一圈像素，中心完全留空不遮准星。 */
    private static final int HUD_RING_THICKNESS = 1;
    private static final int ALPHA = 150;

    private static final RenderType LINES = RenderType.create(
            "piranport_fire_control_visual",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.DEBUG_LINES,
            1024,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setLineState(new RenderStateShard.LineStateShard(OptionalDouble.of(2.0)))
                    .createCompositeState(false));

    /**
     * 鱼雷预瞄线的 RenderType（2px、无深度测试、半透明）。
     * <p>鱼雷机的水面预瞄线复用同一线型，保证「从飞机投影点连到目标投影点」的观感
     * 与玩家鱼雷发射器一致；不要另建一套细线。</p>
     */
    public static RenderType torpedoAimLineType() {
        return LINES;
    }

    private enum Mode { NONE, CANNON, TORPEDO, ROCKET, ANTI_AIR }

    private static final EntityUuidCache ENTITY_CACHE = new EntityUuidCache();
    /**
     * 每个火控目标各保留一份速度采样器。
     *
     * <p>WHY 不再共用一个：多目标时准星靠近谁就切到谁，如果每次切换都清空采样器，
     * 新目标的提前量会有一整个采样窗口（5 tick）是零速度，预瞄圈会明显跳一下。</p>
     */
    private static final Map<UUID, FireControlPrediction.PositionSampler> SAMPLERS = new HashMap<>();
    /** 当前预瞄圈归属的目标；变化时重置插值，避免圆圈从旧目标飞到新目标。 */
    private static UUID selectedTarget;

    private static Mode mode = Mode.NONE;
    private static boolean active;
    /** CANNON: 准星对准预瞄圈时的预测落点；开火解算改指向它。 */
    private static Vec3 leadPoint;
    /** CANNON: 落点球心；TORPEDO / ROCKET / ANTI_AIR: 拦截点。 */
    private static Vec3 point;
    private static Vec3 previousPoint;
    /** TORPEDO / ROCKET / ANTI_AIR: 线起点（玩家发射位置）。 */
    private static Vec3 origin;
    private static Vec3 previousOrigin;
    private static double fanHalfDeg;
    /** CANNON: 目标是否超出「最大射程」——为 true 时落点已钉在最大射程处，HUD 出「超过射程」提示。 */
    private static boolean outOfRange;
    /**
     * CANNON: 当前火炮对目标「没有可信弹道解」（太高、太远、或提前量点已超出物理射程）。
     * 此时落点钉在目标当前位置、圈永不转绿，HUD 提示超出弹道范围 —— 有反馈但不伪造命中。
     */
    private static boolean noSolution;
    private static Vec3 renderCamera = Vec3.ZERO;

    // ===== HUD 投影结果（世界渲染阶段算好，GUI 阶段直接画）=====
    /** 本帧是否有可画的预瞄标记（相机背后 / 超出渲染距离时为 false；无解标记不受距离限制）。 */
    private static boolean hudVisible;
    /** 标记是否落在屏幕内；false 表示已贴边钳制（目标在视野外）。 */
    private static boolean hudOnScreen;
    private static float hudX, hudY;

    private FireControlVisualRenderer() {}

    /** 每个客户端 tick 在火控输入处理之后调用。 */
    public static void tick(Minecraft mc) {
        Mode previousMode = mode;
        previousPoint = point;
        previousOrigin = origin;
        mode = Mode.NONE;
        point = null;
        origin = null;
        active = false;
        leadPoint = null;
        outOfRange = false;
        noSolution = false;
        fanHalfDeg = 0;
        update(mc);
        if (mode != previousMode) {
            previousPoint = null;
            previousOrigin = null;
        }
    }

    public static void reset() {
        mode = Mode.NONE;
        point = previousPoint = origin = previousOrigin = null;
        active = false;
        outOfRange = false;
        noSolution = false;
        hudVisible = false;
        hudOnScreen = false;
        SAMPLERS.clear();
        selectedTarget = null;
        ENTITY_CACHE.clear();
    }

    /** 本 tick 准星是否对准火炮预瞄圈；是则返回预测落点，否则 null。 */
    public static Vec3 leadAimPoint() {
        return leadPoint;
    }

    private static void update(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        List<UUID> targets = ClientFireControlData.getTargets();
        if (targets.isEmpty()) {
            SAMPLERS.clear();
            selectedTarget = null;
            return;
        }

        // 先给所有锁定目标采样，再按准星挑一个：切换目标时速度窗口不会清零。
        List<Candidate> candidates = new ArrayList<>(targets.size());
        for (UUID id : targets) {
            Entity candidate = findTarget(mc, id);
            // 死亡下沉中的实体仍可能被客户端解析到，必须按同一口径判失效。
            if (FireControlTargetState.lost(candidate)) {
                SAMPLERS.remove(id);
                continue;
            }
            FireControlPrediction.PositionSampler sampler = SAMPLERS.computeIfAbsent(
                    id, ignored -> new FireControlPrediction.PositionSampler());
            sampler.push(candidate.position());
            candidates.add(new Candidate(id, candidate, sampler.velocity()));
        }
        SAMPLERS.keySet().retainAll(targets);
        if (candidates.isEmpty()) {
            selectedTarget = null;
            return;
        }

        ItemStack held = mc.player.getMainHandItem();
        boolean transformed = TransformationManager.isPlayerTransformed(mc.player);
        boolean creative = mc.player.getAbilities().instabuild;
        if (!(transformed || creative)) return;

        // 多目标时：谁离准星最近，预瞄圈就归谁。单目标时结果与旧行为一致。
        // 用相机实体而不是玩家取视线方向：侦察模式相机在侦察机上。
        Entity camera = mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player;
        Vec3 eye = camera.getEyePosition();
        Vec3 look = camera.getLookAngle();
        Candidate best = candidates.get(0);
        double bestAngle = Double.MAX_VALUE;
        for (Candidate candidate : candidates) {
            Vec3 toTarget = CombatTargeting.aimPoint(candidate.target()).subtract(eye);
            double angle = toTarget.lengthSqr() < 1.0E-9 ? 0.0
                    : Math.acos(Math.max(-1.0, Math.min(1.0, look.dot(toTarget.normalize()))));
            if (angle < bestAngle) {
                bestAngle = angle;
                best = candidate;
            }
        }

        if (!best.id().equals(selectedTarget)) {
            // 换目标不做跨目标插值：否则圆圈会从上一个目标的落点一路滑到新目标。
            previousPoint = null;
            previousOrigin = null;
            selectedTarget = best.id();
        }

        Entity target = best.target();
        Vec3 targetVelocity = best.velocity();
        if (held.getItem() instanceof ArtilleryItem artillery) {
            updateCannon(mc, artillery, target, targetVelocity);
        } else if (held.getItem() instanceof TorpedoLauncherItem launcher) {
            updateTorpedo(mc, held, launcher, target, targetVelocity);
        } else if (held.getItem() instanceof MissileLauncherItem launcher) {
            // 同为导弹发射器，按弹种分流：火箭弹打水面（水平拦截），防空导弹打空中目标（保留高度）。
            // WHY 必须显式放行 ANTI_AIR：此前这里只认 ROCKET，防空导弹落到所有分支之外，
            // 玩家锁定深海飞机后 mode 始终是 NONE，完全没有预瞄 —— 而防空导弹恰恰是
            // 玩家手里最常用来锁飞机的武器。
            switch (launcher.getMissileType()) {
                case ROCKET -> updateRocket(mc, launcher, target, targetVelocity);
                case ANTI_AIR -> updateAntiAirMissile(mc, target, targetVelocity);
                default -> { }
            }
        }
    }

    /** 多目标选择用的候选：目标实体 + 该目标自己的速度采样。 */
    private record Candidate(UUID id, Entity target, Vec3 velocity) {}

    private static void updateCannon(Minecraft mc, ArtilleryItem artillery, Entity target, Vec3 targetVelocity) {
        ArtilleryCannonData data = artillery.getEffectiveData(mc.level);
        double speed = data.initialSpeed();
        if (!Double.isFinite(speed) || speed <= MIN_SPEED) return;
        double drag = Math.max(0.0, data.dragCoeff());
        double gravity = data.gravity() > 0.0f ? data.gravity() / GRAVITY_SCALE : BallisticSolver.DEFAULT_GRAVITY;
        Vec3 eye = mc.player.getEyePosition();
        // 统一瞄点：取目标眼睛位置，与实弹瞄准口径一致（见 CombatTargeting#aimPoint）。
        Vec3 aim = CombatTargeting.aimPoint(target);
        double maxElevation = Math.toRadians(data.maxElevation());

        // 射程截断：目标水平距离超过终端「最大射程」时，不预测目标落点，把落点钉在最大射程处
        // （沿目标水平方向、与眼位同高），并置超程标志让 HUD 出「超过射程」。与 CannonAiming
        // 服务端开火的截断口径一致，避免 HUD 画出一个服务端根本不会飞到的落点。
        double horizontalDist = Math.sqrt((aim.x - eye.x) * (aim.x - eye.x) + (aim.z - eye.z) * (aim.z - eye.z));
        double maxRange = ModArtilleryConfig.ARTILLERY_MAX_RANGE.get();
        // 单炮最大水平射程（策划决策/武器/17）：取全局截断与单炮封顶中更紧的一条，与服务端口径一致。
        double cannonCap = data.maxHorizontalRange();
        double effectiveRange = cannonCap > 0 ? Math.min(maxRange, cannonCap) : maxRange;
        Vec3 predicted;
        if (BallisticSolver.beyondMaxRange(horizontalDist, effectiveRange)) {
            outOfRange = true;
            Vec3 flat = new Vec3(aim.x - eye.x, 0.0, aim.z - eye.z);
            predicted = flat.lengthSqr() < 1.0e-9 ? eye : eye.add(flat.normalize().scale(effectiveRange));
        } else {
            // 提前量点必须检查「打不打得中」：predictImpact 在目标/提前量点超出该炮物理射程时，
            // 飞行时间会退化到 400 tick 上限，预测点被甩到目标位置 + 速度 × 400。
            // 深海飞机速度约 0.5~0.7 格/tick，这一甩就是 200~280 格 —— 恰好越过 HUD 的
            // 256 格渲染上限，于是整圈被下面的提前 return 吃掉，表现为「锁飞机没圈、锁舰船有圈」。
            // 无解时把标记钉在目标当前位置（不再是假提前量），圈不转绿，HUD 出「超出弹道范围」；
            // 这比画一个玩家以为能命中的圈诚实，也比什么都不画更符合「锁定了就有反馈」。
            BallisticSolver.PredictedImpact impact = BallisticSolver.predictImpact(eye, aim, targetVelocity,
                    speed, drag, gravity, BallisticSolver.UNRESTRICTED_MIN_ANGLE, maxElevation,
                    ModEquipmentConfig.PREDICTION_ITERATIONS.get(), ModProjectilesConfig.CANNON_TIME_SCALE.get());
            predicted = impact.point();
            if (!impact.solvable()) {
                noSolution = true;
                predicted = aim;
            }
        }
        if (!isFinite(predicted)) return;
        // 无解标记钉在真实目标上：即使目标在 256 格外也要保留 HUD 反馈（渲染阶段同样放行）。
        if (!noSolution && predicted.distanceToSqr(eye) > MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE) return;
        mode = Mode.CANNON;
        point = predicted;
        // 无解时永不激活：避免玩家沿用于「绿圈 = 能命中」的既有语义。
        active = !noSolution
                && FireControlPrediction.rayHitsSphere(eye, mc.player.getViewVector(1.0f), predicted, SPHERE_RADIUS);
        leadPoint = active ? predicted : null;
    }

    private static void updateTorpedo(Minecraft mc, ItemStack held, TorpedoLauncherItem launcher,
                                      Entity target, Vec3 targetVelocity) {
        double speed = torpedoSpeed(held, launcher);
        Vec3 start = new Vec3(mc.player.getX(), mc.player.getEyeY() - 0.3, mc.player.getZ());
        Vec3 hit = FireControlPrediction.torpedoIntercept(start, target.position(), targetVelocity, speed);
        if (hit == null) return;
        hit = new Vec3(hit.x, start.y, hit.z);
        if (hit.distanceToSqr(start) > MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE) return;
        mode = Mode.TORPEDO;
        origin = start;
        point = hit;
        int tubes = launcher.getTubeCount();
        fanHalfDeg = tubes >= 2
                ? FireControlPrediction.fanAngleDegrees(CombatFireUtils.getSpreadAngles(tubes)) / 2.0 : 0.0;
        // 激活：玩家水平朝向落在扇形内（单管取 ±1°）。
        Vec3 look = mc.player.getLookAngle();
        Vec3 toHit = hit.subtract(start);
        double lookYaw = Math.atan2(look.z, look.x);
        double hitYaw = Math.atan2(toHit.z, toHit.x);
        double diff = Math.toDegrees(Math.abs(Math.atan2(Math.sin(lookYaw - hitYaw), Math.cos(lookYaw - hitYaw))));
        active = diff <= Math.max(SINGLE_TUBE_ACTIVE_DEG, fanHalfDeg);
    }

    /** 火箭弹独立预瞄：按火箭「逐 tick 加速、封顶极速」的真实速度曲线求水平拦截点。 */
    private static void updateRocket(Minecraft mc, MissileLauncherItem launcher,
                                     Entity target, Vec3 targetVelocity) {
        var rocket = com.piranport.entity.MissileEntity.MissileType.ROCKET;
        Vec3 start = new Vec3(mc.player.getX(), mc.player.getEyeY() - 0.3, mc.player.getZ());
        // 与 MissileEntity#tick 同口径：初速、每 tick 加速度、极速、寿命都读同一套终端参数。
        Vec3 hit = FireControlPrediction.acceleratingIntercept(start, target.position(), targetVelocity,
                rocket.initialSpeed(), rocket.speedIncrement(), rocket.maxSpeed(),
                com.piranport.config.ModProjectilesConfig.MISSILE_LIFETIME_TICKS.get());
        if (hit == null) return;
        hit = new Vec3(hit.x, start.y, hit.z);
        if (hit.distanceToSqr(start) > MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE) return;
        mode = Mode.ROCKET;
        origin = start;
        point = hit;
        fanHalfDeg = 0.0;
        Vec3 look = mc.player.getLookAngle();
        Vec3 toHit = hit.subtract(start);
        double lookYaw = Math.atan2(look.z, look.x);
        double hitYaw = Math.atan2(toHit.z, toHit.x);
        double diff = Math.toDegrees(Math.abs(Math.atan2(Math.sin(lookYaw - hitYaw), Math.cos(lookYaw - hitYaw))));
        active = diff <= SINGLE_TUBE_ACTIVE_DEG;
    }

    /**
     * 防空导弹预瞄：与火箭弹同构，但<b>保留目标高度</b>。
     *
     * <p>WHY 不像火箭弹那样把 y 压到发射高度：火箭弹打的是水面目标，压平是为了让预瞄线
     * 贴着水面；防空导弹的猎物在几十格高空，压平会把圈画在海面上 —— 玩家抬头瞄飞机时
     * 圈却在脚底，等于没有反馈。瞄点统一取 {@link CombatTargeting#aimPoint}（飞机取 eyeY），
     * 与导弹实体 {@code homeToward} 的追踪口径一致。</p>
     *
     * <p>速度曲线（初速 / 每 tick 加速 / 极速 / 寿命）全部读 {@code MissileType} 与调试终端，
     * 不写死，保证终端改手感后预瞄圈同步变化。与火箭分支共用世界线线型与 HUD 圈样式。</p>
     */
    private static void updateAntiAirMissile(Minecraft mc, Entity target, Vec3 targetVelocity) {
        var antiAir = com.piranport.entity.MissileEntity.MissileType.ANTI_AIR;
        Vec3 start = new Vec3(mc.player.getX(), mc.player.getEyeY() - 0.3, mc.player.getZ());
        Vec3 aim = CombatTargeting.aimPoint(target);
        // 与 MissileEntity#tick 同口径：初速、每 tick 加速度、极速、寿命都读同一套参数。
        Vec3 hit = FireControlPrediction.acceleratingIntercept(start, aim, targetVelocity,
                antiAir.initialSpeed(), antiAir.speedIncrement(), antiAir.maxSpeed(),
                com.piranport.config.ModProjectilesConfig.MISSILE_LIFETIME_TICKS.get());
        if (hit == null) return;
        if (hit.distanceToSqr(start) > MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE) return;
        mode = Mode.ANTI_AIR;
        origin = start;
        point = hit;
        fanHalfDeg = 0.0;
        // 激活口径与火箭弹一致：水平朝向压进 ±1° 即视为瞄准（导弹自身会转向追踪）。
        Vec3 look = mc.player.getLookAngle();
        Vec3 toHit = hit.subtract(start);
        double lookYaw = Math.atan2(look.z, look.x);
        double hitYaw = Math.atan2(toHit.z, toHit.x);
        double diff = Math.toDegrees(Math.abs(Math.atan2(Math.sin(lookYaw - hitYaw), Math.cos(lookYaw - hitYaw))));
        active = diff <= SINGLE_TUBE_ACTIVE_DEG;
    }

    /** 与 TorpedoFireStrategy 一致：装填弹种读 TorpedoItem.getSpeed()，否则 0.3。 */
    private static double torpedoSpeed(ItemStack launcherStack, TorpedoLauncherItem launcher) {
        LoadedAmmo loaded = launcherStack.getOrDefault(ModDataComponents.LOADED_AMMO.get(), LoadedAmmo.EMPTY);
        if (loaded.hasAmmo()) {
            ResourceLocation id = ResourceLocation.tryParse(loaded.ammoItemId());
            Item item = id == null ? null : BuiltInRegistries.ITEM.get(id);
            if (item instanceof TorpedoItem torpedo) return torpedo.getSpeed();
        }
        return 0.3;
    }

    private static Entity findTarget(Minecraft mc, UUID uuid) {
        Entity cached = ENTITY_CACHE.get(mc.level, uuid);
        return cached != null ? cached : mc.level.getPlayerByUUID(uuid);
    }

    private static boolean isFinite(Vec3 v) {
        return v != null && Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z);
    }

    // ===== 渲染 =====

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        // 先清本帧的 HUD 状态：下面任何一条提前返回都不能留下上一帧的标记
        hudVisible = false;
        if (mode == Mode.NONE || point == null) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        Vec3 renderPoint = previousPoint == null ? point : previousPoint.lerp(point, partial);
        // 无解标记钉在真实目标上，和「预测落点」不同：超远目标也要给反馈，不能按渲染距离丢弃。
        if (!noSolution && renderPoint.distanceToSqr(camera) > MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE) return;

        // 无解（锁上了但算不出弹道）优先转红：告诉玩家「瞄准已生效，只是这一炮打不了」，
        // 避免白色圈被误读成可以命中的落点。有解时才按「未激活白 / 激活绿」变色。
        int rgb = noSolution ? ModEquipmentConfig.PREDICTION_LINE_INVALID_COLOR.get()
                : active ? ModEquipmentConfig.PREDICTION_LINE_ACTIVE_COLOR.get()
                : ModEquipmentConfig.PREDICTION_LINE_COLOR.get();
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;

        projectToHud(event, renderPoint, mc);

        // 预瞄点本身画在 HUD（见类注释）；世界空间只保留鱼雷的线/扇形这类 3D 跨度提示。
        if (mode == Mode.TORPEDO || mode == Mode.ROCKET || mode == Mode.ANTI_AIR) {
            Vec3 start = previousOrigin == null || origin == null ? origin : previousOrigin.lerp(origin, partial);
            if (start != null) {
                PoseStack poseStack = event.getPoseStack();
                poseStack.pushPose();
                renderCamera = camera;
                Matrix4f pose = poseStack.last().pose();
                VertexConsumer c = mc.renderBuffers().bufferSource().getBuffer(LINES);
                // 单管也画预测线（《火控/06》）：鱼雷/火箭是水平拦截点，防空导弹保留目标高度；
                // 扇形只在多联装鱼雷时才存在。
                line(c, pose, start, renderPoint, r, g, b);
                if (fanHalfDeg > 0) {
                    drawFan(c, pose, start, renderPoint, fanHalfDeg, r, g, b);
                }
                mc.renderBuffers().bufferSource().endBatch(LINES);
                poseStack.popPose();
            }
        }
    }

    /**
     * 把预测落点投影到屏幕（GUI 缩放坐标）。
     *
     * <p>用本阶段真实的投影矩阵与相机朝向，因此开镜缩放（改的是 FOV，即投影矩阵）自动跟随，
     * 不需要另算一份 FOV。WHY 在这里算而不是在 GUI 阶段算：GUI 阶段 RenderSystem 的投影矩阵
     * 已被换成正交矩阵，那时再投影必然错。
     */
    private static void projectToHud(RenderLevelStageEvent event, Vec3 worldPoint, Minecraft mc) {
        hudVisible = false;
        FireControlPrediction.ScreenPoint p = FireControlPrediction.projectToScreen(
                worldPoint, event.getCamera().getPosition(), event.getCamera().rotation(),
                event.getProjectionMatrix(),
                mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), HUD_MARGIN);
        if (p == null) return;
        hudX = p.x();
        hudY = p.y();
        hudOnScreen = p.onScreen();
        hudVisible = true;
    }

    /** HUD 层：每帧把预测落点画成固定像素大小的圆圈标记。 */
    @SubscribeEvent
    public static void onRenderGuiLayer(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(VanillaGuiLayers.CROSSHAIR) || !hudVisible) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        // 无解（锁上了但算不出弹道）优先转红：告诉玩家「瞄准已生效，只是这一炮打不了」，
        // 避免白色圈被误读成可以命中的落点。有解时才按「未激活白 / 激活绿」变色。
        int rgb = noSolution ? ModEquipmentConfig.PREDICTION_LINE_INVALID_COLOR.get()
                : active ? ModEquipmentConfig.PREDICTION_LINE_ACTIVE_COLOR.get()
                : ModEquipmentConfig.PREDICTION_LINE_COLOR.get();
        GuiGraphics graphics = event.getGuiGraphics();
        drawHudMarker(graphics, Math.round(hudX), Math.round(hudY), rgb, hudOnScreen);
        // 两种「打不到」提示互斥：
        // - outOfRange：超出策划配置的最大射程，落点钉在最大射程处；
        // - noSolution：弹道本身无解（太高/太远/提前量点超出物理射程），标记钉在目标当前位置。
        // 都用红色文字说明原因，避免玩家把白色圈误读成「瞄这里就能中」。
        String hintKey = noSolution
                ? "hud.piranportr.fire_control.no_ballistic_solution"
                : outOfRange ? "hud.piranportr.fire_control.out_of_range" : null;
        if (hintKey != null) {
            Component text = Component.translatable(hintKey);
            graphics.drawString(mc.font, text,
                    Math.round(hudX) - mc.font.width(text) / 2, Math.round(hudY) - HUD_RADIUS - 10,
                    0xFFFF5555, true);
        }
    }

    /**
     * 预瞄标记：屏幕内画圆圈（圆环，中心留空不遮准星），视野外画实心小方块
     * （说明"落点在那个方向、不在视野里"）。固定像素尺寸 —— 这正是从世界空间搬到 HUD 的目的。
     */
    private static void drawHudMarker(GuiGraphics g, int x, int y, int rgb, boolean onScreen) {
        int color = 0xFF000000 | rgb;
        if (!onScreen) {
            g.fill(x - 3, y - 3, x + 3, y + 3, 0xFF000000 | rgb);
            return;
        }
        // 圆环 = 半径 HUD_RADIUS 的实心圆 − 半径小 HUD_RING_THICKNESS 的内圆。
        // 逐行扫描线求两个圆在该行的半宽，差集即左右两段环；内圆半宽钳到「外圆半宽 − 1」
        // 是为了在圆顶/圆底取整后两半宽相等时仍留出 1 像素环，避免圆出现缺口。
        for (int dy = -HUD_RADIUS; dy <= HUD_RADIUS; dy++) {
            int outer = rowHalfWidth(HUD_RADIUS, dy);
            int inner = Math.min(rowHalfWidth(HUD_RADIUS - HUD_RING_THICKNESS, dy), outer - 1);
            g.fill(x - outer, y + dy, x - inner, y + dy + 1, color);      // 左半环
            g.fill(x + inner + 1, y + dy, x + outer + 1, y + dy + 1, color); // 右半环
        }
    }

    /** 实心圆在第 dy 行（圆心所在行为 0）的半宽像素数；该行整行落在圆外时返回 -1。 */
    private static int rowHalfWidth(int radius, int dy) {
        if (Math.abs(dy) > radius) return -1;
        return (int) Math.round(Math.sqrt((double) radius * radius - (double) dy * dy));
    }

    /** 以 start→end 为对称轴的水平扇形：两条边线 + 圆弧。 */
    private static void drawFan(VertexConsumer c, Matrix4f pose, Vec3 start, Vec3 end, double halfDeg,
                                int r, int g, int b) {
        Vec3 axis = end.subtract(start);
        double len = Math.sqrt(axis.x * axis.x + axis.z * axis.z);
        if (len < 1.0e-3) return;
        double baseYaw = Math.atan2(axis.z, axis.x);
        double half = Math.toRadians(halfDeg);
        int arcSegments = Math.max(4, (int) Math.ceil(halfDeg * 2));
        Vec3 prev = null;
        for (int i = 0; i <= arcSegments; i++) {
            double yaw = baseYaw - half + (2 * half) * i / arcSegments;
            Vec3 p = start.add(Math.cos(yaw) * len, 0, Math.sin(yaw) * len);
            if (i == 0 || i == arcSegments) line(c, pose, start, p, r, g, b);
            if (prev != null) line(c, pose, prev, p, r, g, b);
            prev = p;
        }
    }

    /** 先在 double 精度下减去相机位置再转 float，避免远离原点时顶点抖动。 */
    private static void line(VertexConsumer c, Matrix4f pose, Vec3 a, Vec3 b, int r, int g, int bl) {
        Vec3 cam = renderCamera;
        c.addVertex(pose, (float) (a.x - cam.x), (float) (a.y - cam.y), (float) (a.z - cam.z)).setColor(r, g, bl, ALPHA);
        c.addVertex(pose, (float) (b.x - cam.x), (float) (b.y - cam.y), (float) (b.z - cam.z)).setColor(r, g, bl, ALPHA);
    }
}
