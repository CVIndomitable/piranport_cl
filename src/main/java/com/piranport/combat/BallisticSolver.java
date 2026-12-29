package com.piranport.combat;

import com.piranport.config.ModArtilleryConfig;
import com.piranport.config.ModEquipmentConfig;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 弹道解算引擎：给定初速度、阻力、重力、目标距离，计算最佳发射仰角。
 * 使用三分法和牛顿迭代法同时计算，取最精确结果。
 * 阻力/重力模型与 {@link com.piranport.entity.CannonProjectileEntity} 一致。
 *
 * <p>参数来源（按优先级）：
 * <ul>
 *   <li>max_iterations / max_steps / accuracy / cache_size → {@link ModEquipmentConfig}</li>
 *   <li>no_solution_threshold / cache_solutions → {@link ModArtilleryConfig}</li>
 * </ul>
 */
public final class BallisticSolver {

    /** 默认重力值（blocks/tick²），匹配 CannonProjectileEntity.getDefaultGravity() */
    public static final double DEFAULT_GRAVITY = 0.05;
    /**
     * 无限制下界角。
     *
     * <p>火炮不再限制俯角（玩法上不做「最近射程」，见
     * {@code docs/策划决策/武器/16-火炮无俯角限制.md}），因此所有火炮瞄准路径的
     * 角度区间下界都取此常量，只保留 {@code maxElevation} 作为上界。
     * 非火炮物品历来走这个下界，两类调用方现在同值。
     */
    public static final double UNRESTRICTED_MIN_ANGLE = Math.toRadians(-89.0);
    private static final double UNRESTRICTED_MAX_ANGLE = Math.toRadians(89.0);
    private static final int PRECISE_SCAN_STEPS = 512;
    private static final int PRECISE_REFINE_ITERS = 80;
    private static final double PRECISE_VERTICAL_EPSILON = 1.0e-4;
    private static final double PRECISE_ANGLE_EPSILON = 1.0e-9;
    /** 策划精度上限；数值相近的有效解优先使用低弹道。 */
    private static final double MAX_ACCEPTABLE_ERROR = 0.5;

    /**
     * 策划精度上限（格）的公开只读视图。
     *
     * <p>供需要与解算器共用同一可达性判据的调用方复用，
     * 避免两处各写一个常量后漂移。
     */
    public static double maxAcceptableError() {
        return MAX_ACCEPTABLE_ERROR;
    }
    private static final double LOW_ARC_EQUIVALENCE_ERROR = 0.01;

    /**
     * 闭式解快速路径开关。默认开启；关闭后 solve() 完全走原有的三分+牛顿精确路径。
     * 依据：docs/技术实现指南/06-弹道闭式解法优化.md（已按实测修正搜索策略）。
     */
    private static boolean closedFormEnabled = true;

    /** 闭式解收敛容差（步数 N 的相对变化）。 */
    private static final double CLOSED_FORM_N_TOLERANCE = 1.0e-12;
    /** 闭式解 N 的不动点迭代上限（实测 5-8 次即收敛）。 */
    private static final int CLOSED_FORM_MAX_ITER = 60;

    private static final Map<SolutionKey, Result> cache = createLRUCache();
    private static boolean cacheEnabled = true;

    // ===== 可注入的 config supplier（默认懒加载指向 ModEquipmentConfig / ModArtilleryConfig，
    //       测试可通过 setConfigSuppliers 替换为常量，避免触发 MC 类静态初始化）=====
    // 注意：方法引用会强制加载目标类，因此必须用 lambda 包裹以延迟初始化到首次调用时
    private static java.util.function.IntSupplier maxIterationsSupplier = () -> {
        try { return ModEquipmentConfig.BALLISTIC_MAX_ITERATIONS.get(); }
        catch (Throwable t) { return 100; }
    };
    private static java.util.function.IntSupplier maxStepsSupplier = () -> {
        try { return ModEquipmentConfig.BALLISTIC_MAX_STEPS.get(); }
        catch (Throwable t) { return 200; }
    };
    private static java.util.function.DoubleSupplier accuracySupplier = () -> {
        try { return ModEquipmentConfig.BALLISTIC_ACCURACY.get(); }
        catch (Throwable t) { return 0.01; }
    };
    private static java.util.function.DoubleSupplier noSolutionThresholdSupplier = () -> {
        try { return ModArtilleryConfig.BALLISTIC_NO_SOLUTION_THRESHOLD.get(); }
        catch (Throwable t) { return 5.0; }
    };
    private static java.util.function.IntSupplier cacheSizeSupplier = () -> {
        try { return ModEquipmentConfig.BALLISTIC_CACHE_SIZE.get(); }
        catch (Throwable t) { return 32; }
    };
    private static java.util.function.BooleanSupplier perfCacheEnabledSupplier = () -> {
        try { return ModArtilleryConfig.PERF_CACHE_SOLUTIONS.get(); }
        catch (Throwable t) { return true; }
    };

    /** 测试钩子：替换所有 config supplier。返回原 supplier 用于恢复。 */
    public static ConfigSuppliers setConfigSuppliers(int maxIters, int maxSteps,
                                                       double accuracy, double noSolutionThreshold,
                                                       int cacheSize, boolean perfCacheEnabled) {
        ConfigSuppliers prev = new ConfigSuppliers(
                maxIterationsSupplier, maxStepsSupplier, accuracySupplier,
                noSolutionThresholdSupplier, cacheSizeSupplier, perfCacheEnabledSupplier);
        maxIterationsSupplier = () -> maxIters;
        maxStepsSupplier = () -> maxSteps;
        accuracySupplier = () -> accuracy;
        noSolutionThresholdSupplier = () -> noSolutionThreshold;
        cacheSizeSupplier = () -> cacheSize;
        perfCacheEnabledSupplier = () -> perfCacheEnabled;
        // 重建缓存以应用新的 cacheSize
        return prev;
    }

    /** 保存原始 supplier 以便恢复。 */
    public record ConfigSuppliers(
            java.util.function.IntSupplier maxIterations,
            java.util.function.IntSupplier maxSteps,
            java.util.function.DoubleSupplier accuracy,
            java.util.function.DoubleSupplier noSolutionThreshold,
            java.util.function.IntSupplier cacheSize,
            java.util.function.BooleanSupplier perfCacheEnabled) {
        public void restore() {
            maxIterationsSupplier = maxIterations;
            maxStepsSupplier = maxSteps;
            accuracySupplier = accuracy;
            noSolutionThresholdSupplier = noSolutionThreshold;
            cacheSizeSupplier = cacheSize;
            perfCacheEnabledSupplier = perfCacheEnabled;
        }
    }

    /** 创建 LRU 缓存 */
    private static Map<SolutionKey, Result> createLRUCache() {
        return new LinkedHashMap<SolutionKey, Result>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<SolutionKey, Result> eldest) {
                return size() > cacheSizeSupplier.getAsInt();
            }
        };
    }

    /** 线程安全的缓存读（弹道解算可能从多个渲染线程调用） */
    private static Result cacheGet(SolutionKey key) {
        synchronized (cache) { return cache.get(key); }
    }

    /** 线程安全的缓存写 */
    private static void cachePut(SolutionKey key, Result value) {
        synchronized (cache) { cache.put(key, value); }
    }

    /** 缓存键量化步长（格）。0 = 不量化，绝对精确。 */
    private static final double DISTANCE_QUANTUM = 0.0;

    private BallisticSolver() {}

    /** 弹道解算结果。 */
    public record Result(double angle, boolean outOfRange) {}

    /** 内部求解结果（含迭代次数）。 */
    private record SolveResult(double angle, int iterations) {}

    /** 误差指标，单位均为格。 */
    private record ErrorMetrics(double vertical, double horizontal) {
        double total() { return Math.hypot(vertical, horizontal); }
    }

    /** 解算器内部使用的 3D 速度。 */
    private record Velocity(double vx, double vy, double vz) {}

    /** 原版 ThrowableProjectile 在空气中的每 tick 速度保留比例。 */
    private static final double VANILLA_AIR_DRAG = (double) 0.99F;

    /**
     * 弹道解算入口。从 ModEquipmentConfig / ModArtilleryConfig 读取参数。
     * @param vz0 垂直于射击平面的初速度分量（用于精确计算 3D 阻力），通常为 0
     */
    public static Result solve(double initialSpeed, double dragCoeff, double gravity,
                                double horizontalDist, double verticalDist, double vz0) {
        return solve(initialSpeed, dragCoeff, gravity, horizontalDist, verticalDist, vz0,
                UNRESTRICTED_MIN_ANGLE, UNRESTRICTED_MAX_ANGLE);
    }

    /**
     * 带搜索角度范围的弹道解算入口。
     * @param minAngle 最小发射仰角（弧度，向上为正）
     * @param maxAngle 最大发射仰角（弧度，向上为正）
     */
    public static Result solve(double initialSpeed, double dragCoeff, double gravity,
                                double horizontalDist, double verticalDist, double vz0,
                                double minAngle, double maxAngle) {
        if (initialSpeed <= 0 || horizontalDist <= 0)
            return new Result(clampAngle(Math.toRadians(45.0), minAngle, maxAngle), true);

        if (maxAngle < minAngle) {
            double t = maxAngle;
            maxAngle = minAngle;
            minAngle = t;
        }

        // 量化距离以提高缓存命中率
        double qHDist = quantize(horizontalDist);
        double qVDist = quantize(verticalDist);

        if (isCacheEnabled()) {
            SolutionKey key = new SolutionKey(initialSpeed, dragCoeff, gravity, qHDist, qVDist, minAngle, maxAngle);
            Result cached = cacheGet(key);
            if (cached != null) {
                // 缓存命中率统计：用于评估「神经网络替换解算器」方案的收益
                // （该方案的加速只体现在 miss 路径，稳态瞄准时上网络是负优化）
                BallisticSolverStats.getInstance().recordCacheHit();
                return cached;
            }
        }

        long solveStart = System.nanoTime();
        int maxIters = maxIterationsSupplier.getAsInt();
        double accuracyThreshold = accuracySupplier.getAsDouble();
        if (accuracyThreshold <= 0.0) accuracyThreshold = 0.01;
        double noSolutionThreshold = noSolutionThresholdSupplier.getAsDouble();

        BallisticSolverStats stats = BallisticSolverStats.getInstance();

        // ===== 三分法求解 =====
        long ternaryStart = System.nanoTime();
        SolveResult ternaryResult = solveTernary(initialSpeed, dragCoeff, gravity, horizontalDist, verticalDist,
                maxIters, accuracyThreshold, noSolutionThreshold, vz0, minAngle, maxAngle);
        long ternaryElapsed = System.nanoTime() - ternaryStart;
        double ternaryAngle = ternaryResult.angle();

        // 计算三分法精度（误差）
        ErrorMetrics ternaryError = evaluateError(initialSpeed, ternaryAngle, dragCoeff, gravity,
                horizontalDist, verticalDist, vz0);
        stats.recordTernary(ternaryElapsed, ternaryError.vertical(), ternaryError.horizontal());
        stats.setLastTernaryIters(ternaryResult.iterations());

        // ===== 牛顿迭代法求解 =====
        long newtonStart = System.nanoTime();
        SolveResult newtonResult = solveNewton(initialSpeed, dragCoeff, gravity, horizontalDist, verticalDist,
                maxIters, accuracyThreshold, noSolutionThreshold, vz0, minAngle, maxAngle);
        long newtonElapsed = System.nanoTime() - newtonStart;
        double newtonAngle = newtonResult.angle();

        // 计算牛顿法精度（误差）
        ErrorMetrics newtonError = evaluateError(initialSpeed, newtonAngle, dragCoeff, gravity,
                horizontalDist, verticalDist, vz0);
        stats.recordNewton(newtonElapsed, newtonError.vertical(), newtonError.horizontal());
        stats.setLastNewtonIters(newtonResult.iterations());

        // ===== 取最精确的结果 =====
        double bestAngle;
        ErrorMetrics bestError;
        BallisticSolverStats.Algorithm chosen;

        if (isBetter(newtonError, newtonAngle, ternaryError, ternaryAngle)) {
            bestAngle = newtonAngle;
            bestError = newtonError;
            chosen = BallisticSolverStats.Algorithm.NEWTON;
        } else {
            bestAngle = ternaryAngle;
            bestError = ternaryError;
            chosen = BallisticSolverStats.Algorithm.TERNARY;
        }

        // ===== 精确解算 =====
        // 三分法/牛顿法给出候选角后，再全范围找垂直根并以总误差收敛，避免高低弹道或局部解造成偏差。
        SolveResult preciseResult = solvePrecise(initialSpeed, dragCoeff, gravity, horizontalDist, verticalDist,
                maxIters, accuracyThreshold, vz0, minAngle, maxAngle);
        double preciseAngle = preciseResult.angle();
        ErrorMetrics preciseError = evaluateError(initialSpeed, preciseAngle, dragCoeff, gravity,
                horizontalDist, verticalDist, vz0);
        if (isBetter(preciseError, preciseAngle, bestError, bestAngle)) {
            bestAngle = preciseAngle;
            bestError = preciseError;
            chosen = BallisticSolverStats.Algorithm.COMBINED;
        }

        long totalElapsed = System.nanoTime() - solveStart;
        stats.recordCombined(bestError.vertical(), bestError.horizontal(), chosen, totalElapsed);
        // 缓存未命中统计（完整解算路径的实际成本与发生率）
        stats.recordCacheMiss(totalElapsed);

        // 有效命中遵守策划的 0.5 格精度，不能因为回退阈值较宽就把近似解当作命中。
        // no_solution_threshold 仍控制何时放弃最佳近似角、改用最大射程角。
        boolean outOfRange = !Double.isFinite(bestError.total())
                || bestError.total() > MAX_ACCEPTABLE_ERROR;
        if (!Double.isFinite(bestError.total()) || bestError.total() > noSolutionThreshold) {
            bestAngle = calculateMaxRangeAngle(initialSpeed, dragCoeff, gravity, minAngle, maxAngle);
        }

        Result result = new Result(bestAngle, outOfRange);
        if (isCacheEnabled()) {
            cachePut(new SolutionKey(initialSpeed, dragCoeff, gravity, qHDist, qVDist, minAngle, maxAngle), result);
        }
        return result;
    }

    private static ErrorMetrics evaluateError(double v0, double angle, double dragCoeff, double gravity,
                                              double targetX, double targetY, double vz0) {
        double vertical = Math.abs(simulate(v0, angle, dragCoeff, gravity, targetX, vz0) - targetY);
        double horizontal = computeHorizontalError(v0, angle, dragCoeff, gravity, targetX, targetY, vz0);
        return new ErrorMetrics(vertical, horizontal);
    }

    private static SolveResult solvePrecise(double initialSpeed, double dragCoeff, double gravity,
                                            double horizontalDist, double verticalDist,
                                            int maxIters, double accuracyThreshold,
                                            double vz0, double minAngle, double maxAngle) {
        int totalIters = 0;
        int scanSteps = Math.max(32, PRECISE_SCAN_STEPS);
        if (maxAngle - minAngle <= 0.0) return new SolveResult(minAngle, 0);

        double bestSampleAngle = minAngle;
        double bestSampleAbs = Double.MAX_VALUE;
        SolveResult bestRoot = null;
        ErrorMetrics bestRootError = null;

        // 闭式种子：解析解先给出低弹道所在的扫描区间，避免在整个 [minAngle, maxAngle]
        // 上盲扫 512 步，也避免落在错误的一侧。种子不可达（null）时退回全区间盲扫。
        double scanLow = minAngle;
        double scanHigh = maxAngle;
        if (closedFormEnabled) {
            Double seed = closedFormSeed(initialSpeed, dragCoeff, gravity, horizontalDist, verticalDist);
            if (seed != null) {
                double seedAngle = clampAngle(seed, minAngle, maxAngle);
                // 种子本身即近似解，先记为候选
                ErrorMetrics seedError = evaluateError(initialSpeed, seedAngle, dragCoeff, gravity,
                        horizontalDist, verticalDist, vz0);
                totalIters++;
                bestSampleAngle = seedAngle;
                bestSampleAbs = Math.abs(seedError.vertical());
                // 在种子附近收窄扫描窗口（±15°，覆盖插值偏差与 float 参数误差）
                double halfWindow = Math.toRadians(15.0);
                scanLow = Math.max(minAngle, seedAngle - halfWindow);
                scanHigh = Math.min(maxAngle, seedAngle + halfWindow);
                if (scanHigh - scanLow < (maxAngle - minAngle) * 0.05) {
                    scanLow = minAngle;
                    scanHigh = maxAngle;
                }
            }
        }

        double prevAngle = scanLow;
        double prevF = verticalErrorSigned(initialSpeed, prevAngle, dragCoeff, gravity, horizontalDist, verticalDist, vz0);
        totalIters++;
        if (Double.isFinite(prevF)) {
            bestSampleAbs = Math.abs(prevF);
        }

        double scanSpan = scanHigh - scanLow;
        double step = scanSpan / scanSteps;

        for (int i = 1; i <= scanSteps; i++) {
            double angle = scanLow + step * i;
            double f = verticalErrorSigned(initialSpeed, angle, dragCoeff, gravity, horizontalDist, verticalDist, vz0);
            totalIters++;

            if (Double.isFinite(f) && Math.abs(f) < bestSampleAbs) {
                bestSampleAbs = Math.abs(f);
                bestSampleAngle = angle;
            }

            if (Double.isFinite(f) && Math.abs(f) <= PRECISE_VERTICAL_EPSILON) {
                ErrorMetrics error = evaluateError(initialSpeed, angle, dragCoeff, gravity,
                        horizontalDist, verticalDist, vz0);
                if (bestRoot == null || isBetter(error, angle, bestRootError, bestRoot.angle())) {
                    bestRoot = new SolveResult(angle, totalIters);
                    bestRootError = error;
                }
            }

            if (Double.isFinite(prevF) && Double.isFinite(f) && prevF * f < 0.0) {
                SolveResult root = solveVerticalRootBisection(initialSpeed, dragCoeff, gravity,
                        horizontalDist, verticalDist, vz0, prevAngle, angle, prevF, f,
                        Math.max(maxIters, PRECISE_REFINE_ITERS),
                        Math.min(accuracyThreshold, PRECISE_VERTICAL_EPSILON));
                totalIters += root.iterations();
                ErrorMetrics error = evaluateError(initialSpeed, root.angle(), dragCoeff, gravity,
                        horizontalDist, verticalDist, vz0);
                if (bestRoot == null || isBetter(error, root.angle(), bestRootError, bestRoot.angle())) {
                    bestRoot = root;
                    bestRootError = error;
                }
            }

            prevAngle = angle;
            prevF = f;
        }

        if (bestRoot != null) {
            return new SolveResult(bestRoot.angle(), totalIters);
        }

        SolveResult minimized = minimizeTotalError(initialSpeed, dragCoeff, gravity, horizontalDist, verticalDist,
                vz0, minAngle, maxAngle, bestSampleAngle);
        return new SolveResult(minimized.angle(), totalIters + minimized.iterations());
    }

    private static SolveResult solveVerticalRootBisection(double initialSpeed, double dragCoeff, double gravity,
                                                          double horizontalDist, double verticalDist, double vz0,
                                                          double lowAngle, double highAngle,
                                                          double lowF, double highF,
                                                          int maxIters, double verticalEpsilon) {
        double bestAngle = Math.abs(lowF) <= Math.abs(highF) ? lowAngle : highAngle;
        double bestAbs = Math.min(Math.abs(lowF), Math.abs(highF));
        int iters = 0;

        for (int iter = 0; iter < maxIters; iter++) {
            iters++;
            double mid = (lowAngle + highAngle) * 0.5;
            double f = verticalErrorSigned(initialSpeed, mid, dragCoeff, gravity, horizontalDist, verticalDist, vz0);
            if (Double.isFinite(f) && Math.abs(f) < bestAbs) {
                bestAbs = Math.abs(f);
                bestAngle = mid;
            }
            if (!Double.isFinite(f) || Math.abs(f) <= verticalEpsilon || highAngle - lowAngle <= PRECISE_ANGLE_EPSILON) {
                break;
            }
            if (lowF * f <= 0.0) {
                highAngle = mid;
                highF = f;
            } else {
                lowAngle = mid;
                lowF = f;
            }
        }

        return new SolveResult(bestAngle, iters);
    }

    private static SolveResult minimizeTotalError(double initialSpeed, double dragCoeff, double gravity,
                                                  double horizontalDist, double verticalDist, double vz0,
                                                  double minAngle, double maxAngle, double seedAngle) {
        int iters = 0;
        int gridSteps = Math.max(64, PRECISE_SCAN_STEPS / 2);
        double gridStep = (maxAngle - minAngle) / gridSteps;
        double bestAngle = clampAngle(seedAngle, minAngle, maxAngle);
        ErrorMetrics bestError = evaluateError(initialSpeed, bestAngle, dragCoeff, gravity,
                horizontalDist, verticalDist, vz0);
        iters++;

        for (int i = 0; i <= gridSteps; i++) {
            double angle = minAngle + gridStep * i;
            ErrorMetrics error = evaluateError(initialSpeed, angle, dragCoeff, gravity,
                    horizontalDist, verticalDist, vz0);
            iters++;
            if (isBetter(error, angle, bestError, bestAngle)) {
                bestAngle = angle;
                bestError = error;
            }
        }

        double low = Math.max(minAngle, bestAngle - gridStep * 2.0);
        double high = Math.min(maxAngle, bestAngle + gridStep * 2.0);
        for (int iter = 0; iter < PRECISE_REFINE_ITERS && high - low > PRECISE_ANGLE_EPSILON; iter++) {
            iters += 2;
            double mid1 = low + (high - low) / 3.0;
            double mid2 = high - (high - low) / 3.0;
            ErrorMetrics e1 = evaluateError(initialSpeed, mid1, dragCoeff, gravity, horizontalDist, verticalDist, vz0);
            ErrorMetrics e2 = evaluateError(initialSpeed, mid2, dragCoeff, gravity, horizontalDist, verticalDist, vz0);

            if (isBetter(e1, mid1, bestError, bestAngle)) {
                bestAngle = mid1;
                bestError = e1;
            }
            if (isBetter(e2, mid2, bestError, bestAngle)) {
                bestAngle = mid2;
                bestError = e2;
            }

            if (e1.total() > e2.total()) {
                low = mid1;
            } else {
                high = mid2;
            }
        }

        return new SolveResult(bestAngle, iters);
    }

    private static double verticalErrorSigned(double v0, double angle, double dragCoeff, double gravity,
                                              double targetX, double targetY, double vz0) {
        return simulate(v0, angle, dragCoeff, gravity, targetX, vz0) - targetY;
    }

    private static boolean isBetter(ErrorMetrics candidate, double candidateAngle,
                                    ErrorMetrics current, double currentAngle) {
        if (current == null) return true;
        double candidateTotal = candidate.total();
        double currentTotal = current.total();
        double accuracy = accuracySupplier.getAsDouble();
        if (!Double.isFinite(accuracy) || accuracy <= 0.0) accuracy = 0.01;
        double equivalentAccuracy = Math.min(LOW_ARC_EQUIVALENCE_ERROR,
                Math.max(PRECISE_VERTICAL_EPSILON, accuracy));
        // 两个根都达到命中精度后，继续比较微小浮点误差会随机切换高低弹道。
        // 优先较低仰角，避免平射目标突然变成持续数秒的高抛射击。
        if (candidateTotal <= equivalentAccuracy && currentTotal <= equivalentAccuracy) {
            return candidateAngle < currentAngle;
        }
        if (candidateTotal < currentTotal - 1.0e-6) return true;
        if (Math.abs(candidateTotal - currentTotal) <= 1.0e-6) {
            return Math.abs(candidateAngle) < Math.abs(currentAngle);
        }
        return false;
    }

    /**
     * 三分法求解：网格搜索 + 三分法精细搜索
     */
    private static SolveResult solveTernary(double initialSpeed, double dragCoeff, double gravity,
                                        double horizontalDist, double verticalDist,
                                        int maxIters, double accuracyThreshold, double noSolutionThreshold,
                                        double vz0, double minAngle, double maxAngle) {
        double searchLow = minAngle;
        double searchHigh = maxAngle;
        double bestAngle = clampAngle(Math.toRadians(45.0), searchLow, searchHigh);
        double minError = Double.MAX_VALUE;
        int totalIters = 0;

        // 粗网格扫描（64 步），找到全局最优区域
        int gridSteps = 64;
        double gridStep = (searchHigh - searchLow) / gridSteps;
        double bestGridAngle = searchLow;
        for (int g = 0; g <= gridSteps; g++) {
            double a = searchLow + g * gridStep;
            double err = Math.abs(simulate(initialSpeed, a, dragCoeff, gravity, horizontalDist, vz0) - verticalDist);
            if (err < minError) {
                minError = err;
                bestAngle = a;
                bestGridAngle = a;
            }
        }
        totalIters = gridSteps + 1;

        if (minError > accuracyThreshold) {
            // 以网格最优点为中心，三分法精细搜索
            double refineRadius = gridStep * 2;
            double lowAngle = Math.max(searchLow, bestGridAngle - refineRadius);
            double highAngle = Math.min(searchHigh, bestGridAngle + refineRadius);

            for (int iter = 0; iter < maxIters; iter++) {
                if (highAngle - lowAngle < 1e-7) break;

                double mid1 = lowAngle + (highAngle - lowAngle) / 3;
                double mid2 = highAngle - (highAngle - lowAngle) / 3;

                double err1 = Math.abs(simulate(initialSpeed, mid1, dragCoeff, gravity, horizontalDist, vz0) - verticalDist);
                double err2 = Math.abs(simulate(initialSpeed, mid2, dragCoeff, gravity, horizontalDist, vz0) - verticalDist);

                if (err1 < minError) { minError = err1; bestAngle = mid1; }
                if (err2 < minError) { minError = err2; bestAngle = mid2; }

                totalIters += 2;

                if (err1 < accuracyThreshold || err2 < accuracyThreshold) break;

                if (err1 > err2) {
                    lowAngle = mid1;
                } else {
                    highAngle = mid2;
                }
            }
        }

        return new SolveResult(bestAngle, totalIters);
    }

    /**
     * 牛顿迭代法求解：使用数值导数进行迭代
     */
    private static SolveResult solveNewton(double initialSpeed, double dragCoeff, double gravity,
                                       double horizontalDist, double verticalDist,
                                       int maxIters, double accuracyThreshold, double noSolutionThreshold,
                                       double vz0, double minAngle, double maxAngle) {
        // 初始猜测：使用俯仰范围中点
        double angle = (minAngle + maxAngle) * 0.5;
        double delta = 1e-5; // 数值导数的微小增量
        int iters = 0;

        for (int iter = 0; iter < maxIters; iter++) {
            iters++;
            double f = simulate(initialSpeed, angle, dragCoeff, gravity, horizontalDist, vz0) - verticalDist;

            // 检查是否满足精度要求
            if (Math.abs(f) < accuracyThreshold) {
                return new SolveResult(angle, iters);
            }

            // 数值导数：f'(x) ≈ (f(x+δ) - f(x-δ)) / (2δ)
            double fPlus = simulate(initialSpeed, angle + delta, dragCoeff, gravity, horizontalDist, vz0) - verticalDist;
            double fMinus = simulate(initialSpeed, angle - delta, dragCoeff, gravity, horizontalDist, vz0) - verticalDist;
            double derivative = (fPlus - fMinus) / (2 * delta);

            // 避免除以零
            if (Math.abs(derivative) < 1e-10) {
                break;
            }

            // 牛顿迭代：x_{n+1} = x_n - f(x_n) / f'(x_n)
            double newAngle = angle - f / derivative;

            // 限制角度范围
            newAngle = clampAngle(newAngle, minAngle, maxAngle);

            // 检查收敛
            if (Math.abs(newAngle - angle) < 1e-10) {
                return new SolveResult(newAngle, iters);
            }

            angle = newAngle;
        }

        // 牛顿法未收敛，返回当前最佳估计
        return new SolveResult(angle, iters);
    }

    /**
     * 闭式解：直接解析计算发射仰角，作为精确路径的种子。
     *
     * <p><b>推导</b>（与 {@link #simulate} 的每 tick 顺序严格一致）：
     * <pre>
     *   step n: vx *= s;  vy *= s;       // s = 1/(1+drag)
     *           x += vx;  y += vy;
     *           vx *= 0.99;  vy = vy*0.99 - g;
     * </pre>
     * 令 d = 0.99 × s，则第 n 步速度 vx_n = vx₀·s·d^n，于是
     * <pre>
     *   X_N = vx₀ · A(N),   A(N) = s(1 - d^N)/(1 - d)
     *   Y_N = vy₀ · A(N) - g·s·B(N),
     *   B(N) = (N-1)/(1-d) - d(1 - d^(N-1))/(1 - d)²   (N ≥ 2, B(1)=0)
     * </pre>
     *
     * <p><b>关键修正</b>：不能用「枚举 N，取 |V_needed(N) - V| 最小」。
     * 实测 V_needed(N) 是山谷形而非单调，最小值可低于 V（此时无根），
     * 且最小误差点落在<b>高弹道</b>（如 V=2.5/D=50 给出 50.66°，而所需低弹道是 19.28°）。
     *
     * <p>正确做法：对每个 N 由 sin²+cos²=1 消去 θ 得
     * <pre>
     *   A(N)² = (D² + (H + g·s·B(N))²) / V²
     * </pre>
     * 因 A(N) 关于 N <b>严格单调递增</b>，可解析反解（B(N) 含 N，做不动点迭代）：
     * <pre>
     *   d^N = 1 - A_target·(1-d)/s   →   N = ln(1 - A_target(1-d)/s) / ln d
     * </pre>
     * N ≤ 1 或 1-A_target(1-d)/s ≤ 0 表示目标不可达（超出最大射程）。
     * 最后由 θ = atan2(H + g·s·B(N), D) 得到<b>低弹道</b>解。
     *
     * <p><b>精度与用法</b>：A(N)/B(N) 是整数 tick 处的精确位置，而命中判定用的是
     * x 跨越目标点时的<b>线性插值</b>高度。实测插值落点误差 0.0008-0.0062 格
     * （远优于 0.02 格判据），但为稳妥起见本方法只作为种子，仍需
     * {@link #solvePrecise} 在 θ 域做精修（尤其小初速/大高差场景）。
     *
     * @return 种子角度（弧度）；目标不可达时返回 null
     */
    static Double closedFormSeed(double initialSpeed, double dragCoeff, double gravity,
                                 double horizontalDist, double verticalDist) {
        if (!(initialSpeed > 0.0) || !(horizontalDist > 0.0)
                || !Double.isFinite(initialSpeed) || !Double.isFinite(dragCoeff)
                || !Double.isFinite(gravity) || !Double.isFinite(horizontalDist)
                || !Double.isFinite(verticalDist)) {
            return null;
        }

        double drag = Math.max(0.0, dragCoeff);
        double s = 1.0 / (1.0 + drag);
        double d = VANILLA_AIR_DRAG * s;
        double oneMinusD = 1.0 - d;

        // d 退化到 1（零阻力极限）：A(N) = N，本闭式不再适用，交回精确路径。
        if (oneMinusD < 1.0e-9 || d <= 0.0) {
            return null;
        }

        // 不动点迭代求自洽的 N。
        double n = 1.0;
        double aTarget = Math.hypot(horizontalDist, verticalDist) / initialSpeed; // B=0 的初值
        for (int iter = 0; iter < CLOSED_FORM_MAX_ITER; iter++) {
            double bN = gravityAccumulation(n, s, oneMinusD, d);
            aTarget = Math.sqrt(horizontalDist * horizontalDist
                    + (verticalDist + gravity * s * bN) * (verticalDist + gravity * s * bN))
                    / initialSpeed;
            // A(N) = s(1-d^N)/(1-d) = aTarget  →  d^N = 1 - aTarget(1-d)/s
            double dPowN = 1.0 - aTarget * oneMinusD / s;
            if (dPowN <= 0.0) {
                return null; // 所需 A 超过 A(∞) = s/(1-d)，超出最大射程
            }
            double nextN = Math.log(dPowN) / Math.log(d);
            if (nextN < 1.0) {
                return null; // 目标比 1 tick 可达的最近点还近
            }
            if (Math.abs(nextN - n) <= CLOSED_FORM_N_TOLERANCE * Math.max(1.0, n)) {
                n = nextN;
                break;
            }
            n = nextN;
        }

        double bN = gravityAccumulation(n, s, oneMinusD, d);
        double vyNumerator = verticalDist + gravity * s * bN;
        double angle = Math.atan2(vyNumerator, horizontalDist);

        if (!Double.isFinite(angle)) return null;
        return angle;
    }

    /** B(N) 的重力累积项；N 为实数（闭式反解得到的是实值步数）。 */
    private static double gravityAccumulation(double n, double s, double oneMinusD, double d) {
        if (n <= 1.0) return 0.0;
        return (n - 1.0) / oneMinusD - d * (1.0 - Math.pow(d, n - 1.0)) / (oneMinusD * oneMinusD);
    }

    /** 闭式解快速路径开关（调试/性能测试用）。 */
    public static void setClosedFormEnabled(boolean enabled) {
        closedFormEnabled = enabled;
    }

    /**
     * 数值弹道模拟，模型与 CannonProjectileEntity.tick() 严格一致。
     * 最大步数从 ModEquipmentConfig.BALLISTIC_MAX_STEPS 读取。
     *
     * 物理模型：
     * 1. 自定义阻力：每 tick 按 dragCoeff 做比例阻尼
     * 2. 位置更新与碰撞检测使用阻力后的当前速度
     * 3. 原版空气阻力 0.99 与重力在位置更新后影响下一 tick 速度
     *
     * 时间步长固定为 1.0 tick，与实体 tick 周期一致。
     */
    private static double simulate(double v0, double angle, double dragCoeff, double gravity,
                                   double targetX, double vz0) {
        double vx = v0 * Math.cos(angle);
        double vy = v0 * Math.sin(angle);
        double vz = vz0;
        double x = 0, y = 0;
        int maxSteps = simulationStepLimit(v0, targetX);

        for (int step = 0; step < maxSteps; step++) {
            double prevX = x;
            double prevY = y;

            // 1. 应用自定义阻力：使用 3D 速度计算（与 CannonProjectileEntity.tick() 一致）
            Velocity dragged = applyLinearDrag(vx, vy, vz, dragCoeff);
            vx = dragged.vx();
            vy = dragged.vy();
            vz = dragged.vz();

            // 2. 位置更新（实体在 super.tick() 中先移动，随后才应用原版阻力/重力）
            x += vx;
            y += vy;

            // 到达目标水平距离：用线性插值估算跨越目标点那一刻的高度，避免远距离整 tick 量化误差
            if (x >= targetX) {
                double dx = x - prevX;
                if (Math.abs(dx) < 1e-9) return y;
                double t = (targetX - prevX) / dx;
                return prevY + (y - prevY) * t;
            }

            // 3. 原版空气阻力 + 重力影响下一 tick 速度
            vx *= VANILLA_AIR_DRAG;
            vy *= VANILLA_AIR_DRAG;
            vz *= VANILLA_AIR_DRAG;
            vy -= gravity;

            // 落地（远低于发射点，放宽以支持大高低差场景）
            if (y < -300) break;
        }
        return y;
    }

    /**
     * 计算弹丸从出膛到抵达目标水平距离所需的飞行时间（tick）。
     *
     * <p>与 {@link #simulate} 使用同一套逐 tick 积分模型（阻力 → 移动 → 原版空气阻力 + 重力），
     * 区别只是把积分步数当作返回值。跨过目标点的那一 tick 内做线性插值，否则远距离下
     * 整 tick 量化会让读数比实际偏大最多 1 tick（0.05 秒）。
     *
     * <p><b>为什么单独算而不塞进 {@link Result}</b>：开镜读数和火控提前量需要飞行时间，
     * 解算器内部（误差评估、缓存键、超射程判定）都不需要它；放进 Result 会污染缓存语义。
     * 调用方拿到仰角后再回代一次即可，代价是一次与误差评估同量级的积分。
     *
     * <p><b>超射程时返回 NaN</b>：回退角是最大射程角，弹丸根本到不了目标水平距离，
     * 此时任何「落弹时间」都是假的，必须由调用方判断。
     *
     * @return 飞行时间（tick，含跨点插值）；参数非法或步数上限内未抵达目标水平距离时返回 NaN
     */
    public static double flightTimeTicks(double v0, double angle, double dragCoeff, double gravity,
                                         double targetX, double vz0) {
        return flightTimeTicks(v0, angle, dragCoeff, gravity, targetX, vz0, 1);
    }

    public static double flightTimeTicks(double v0, double angle, double dragCoeff, double gravity,
                                         double targetX, double vz0, int timeScale) {
        return flightTimeSegments(v0, angle, dragCoeff, gravity, targetX, vz0,
                simulationStepLimit(v0, targetX)) * timeScale;
    }

    /** 开镜读数和预瞄共用跨点时刻，各自限制积分步数；时间倍率由调用方只换算一次。 */
    private static double flightTimeSegments(double v0, double angle, double dragCoeff, double gravity,
                                             double targetX, double vz0, int maxSteps) {
        if (!Double.isFinite(v0) || v0 <= 0.0
                || !Double.isFinite(angle) || !Double.isFinite(targetX) || targetX <= 0.0) {
            return Double.NaN;
        }
        double vx = v0 * Math.cos(angle);
        double vy = v0 * Math.sin(angle);
        double vz = vz0;
        double x = 0.0;
        double y = 0.0;

        for (int step = 0; step < maxSteps; step++) {
            Velocity dragged = applyLinearDrag(vx, vy, vz, dragCoeff);
            vx = dragged.vx();
            vy = dragged.vy();
            vz = dragged.vz();

            double prevX = x;
            x += vx;
            y += vy;

            if (x >= targetX) {
                double dx = x - prevX;
                // step 是 0 基索引：prevX 是第 step tick 结束时的位置，
                // 因此跨点时刻 = step + 本 tick 内的插值比例
                // 子步沿同一线段匀速，交点的线性插值比例不变。
                return dx < 1.0e-9 ? step + 1.0 : step + (targetX - prevX) / dx;
            }

            vx *= VANILLA_AIR_DRAG;
            vy *= VANILLA_AIR_DRAG;
            vz *= VANILLA_AIR_DRAG;
            vy -= gravity;

            if (y < -300) break;
        }
        return Double.NaN;
    }

    private static double computeHorizontalError(double v0, double angle, double dragCoeff, double gravity,
                                                 double targetX, double targetY, double vz0) {
        double vx = v0 * Math.cos(angle);
        double vy = v0 * Math.sin(angle);
        double vz = vz0;
        double x = 0.0;
        double y = 0.0;
        double bestCrossingError = Double.MAX_VALUE;
        double bestFallbackX = 0.0;
        double bestFallbackVertical = Math.abs(targetY);
        int maxSteps = simulationStepLimit(v0, targetX);

        for (int step = 0; step < maxSteps; step++) {
            double prevX = x;
            double prevY = y;

            Velocity dragged = applyLinearDrag(vx, vy, vz, dragCoeff);
            vx = dragged.vx();
            vy = dragged.vy();
            vz = dragged.vz();

            x += vx;
            y += vy;

            double fallbackVertical = Math.abs(y - targetY);
            if (fallbackVertical < bestFallbackVertical) {
                bestFallbackVertical = fallbackVertical;
                bestFallbackX = x;
            }

            double prevRel = prevY - targetY;
            double currRel = y - targetY;
            if (prevRel == 0.0) {
                bestCrossingError = Math.min(bestCrossingError, Math.abs(prevX - targetX));
            }
            if (prevRel * currRel <= 0.0) {
                double dy = y - prevY;
                double crossX = Math.abs(dy) < 1e-9
                        ? x
                        : prevX + (x - prevX) * ((targetY - prevY) / dy);
                bestCrossingError = Math.min(bestCrossingError, Math.abs(crossX - targetX));
            }

            vx *= VANILLA_AIR_DRAG;
            vy *= VANILLA_AIR_DRAG;
            vz *= VANILLA_AIR_DRAG;
            vy -= gravity;

            if (y < -300) break;
        }

        return bestCrossingError == Double.MAX_VALUE
                ? Math.abs(bestFallbackX - targetX)
                : bestCrossingError;
    }

    // ===== 最大射程截断（2026-10-09 项目所有者：控制火炮最大射程）=====

    /**
     * 目标水平距离是否超出配置的最大射程。
     *
     * <p>WHY 单独判定而不复用 {@link Result#outOfRange()}：后者衡量的是「解算误差 &gt; 0.5 格」，
     * 即物理不可达；而「最大射程」是策划可调的人为上限，可能小于物理射程——此时目标物理上
     * 够得着，但按截断规则不允许打过去。两者判定口径不同，不能互相替代。
     */
    public static boolean beyondMaxRange(double horizontalDist, double maxRange) {
        return Double.isFinite(horizontalDist) && Double.isFinite(maxRange)
                && maxRange > 0.0 && horizontalDist > maxRange;
    }

    /**
     * 最大射程截断弹道角：落点取在水平距离 {@code maxRange}、与发射点同高处的<b>低弹道</b>仰角。
     *
     * <p><b>为什么不是最大仰角</b>：目标超出射程时若直接打物理最大射程角，弹丸会飞过配置的射程
     * 上限。截断要求「按设定的最大射程射击」，即把落点固定在最大射程点求解：垂直距离取 0
     * （落点回到发射高度，与 {@link #calculateMaxHorizontalRange} 对「射程」的定义一致），
     * 水平距离取配置值。求角仍走 {@link #solve}，因此沿用「A(N) 单调反解取低弹道」的正确算法。
     *
     * <p>配置值一旦超过物理最大射程，solve 找不到根会按既有规则回退到物理最大射程角，
     * 与不启用截断时的行为一致（默认 256 格即处于这一档）。
     */
    public static double truncatedAngle(double v0, double dragCoeff, double gravity, double maxRange,
                                        double minAngle, double maxAngle) {
        return solve(v0, dragCoeff, gravity, maxRange, 0.0, 0.0, minAngle, maxAngle).angle();
    }

    /** 计算最大射程发射角（有阻力时略高于 45°） */
    public static double calculateMaxRangeAngle(double v0, double dragCoeff, double gravity) {
        return calculateMaxRangeAngle(v0, dragCoeff, gravity, UNRESTRICTED_MIN_ANGLE, UNRESTRICTED_MAX_ANGLE);
    }

    /** 计算给定搜索角度范围内的最大平射距离发射角。 */
    public static double calculateMaxRangeAngle(double v0, double dragCoeff, double gravity,
                                                double minAngle, double maxAngle) {
        if (maxAngle < minAngle) {
            double t = maxAngle;
            maxAngle = minAngle;
            minAngle = t;
        }
        if (v0 <= 0) return clampAngle(Math.toRadians(45.0), minAngle, maxAngle);
        if (Math.abs(maxAngle - minAngle) < 1e-9) return minAngle;

        double bestAngle = minAngle;
        double bestRange = -1.0;
        int gridSteps = 96;
        double gridStep = (maxAngle - minAngle) / gridSteps;
        for (int g = 0; g <= gridSteps; g++) {
            double angle = minAngle + g * gridStep;
            double range = simulateHorizontalRange(v0, angle, dragCoeff, gravity, 0.0);
            if (range > bestRange) {
                bestRange = range;
                bestAngle = angle;
            }
        }

        double low = Math.max(minAngle, bestAngle - gridStep * 2);
        double high = Math.min(maxAngle, bestAngle + gridStep * 2);
        for (int iter = 0; iter < 48 && high - low > 1e-7; iter++) {
            double mid1 = low + (high - low) / 3.0;
            double mid2 = high - (high - low) / 3.0;
            double r1 = simulateHorizontalRange(v0, mid1, dragCoeff, gravity, 0.0);
            double r2 = simulateHorizontalRange(v0, mid2, dragCoeff, gravity, 0.0);
            if (r1 < r2) {
                low = mid1;
                if (r2 > bestRange) {
                    bestRange = r2;
                    bestAngle = mid2;
                }
            } else {
                high = mid2;
                if (r1 > bestRange) {
                    bestRange = r1;
                    bestAngle = mid1;
                }
            }
        }
        return bestAngle;
    }

    /**
     * 计算给定初速、阻力、重力条件下的最大水平射程（格）。
     * 内部使用最大射程仰角进行模拟，步长与 CannonProjectileEntity 一致。
     */
    public static double calculateMaxHorizontalRange(double initialSpeed, double dragCoeff, double gravity) {
        if (initialSpeed <= 0) return 0.0;
        double maxAngle = calculateMaxRangeAngle(initialSpeed, dragCoeff, gravity);
        return simulateHorizontalRange(initialSpeed, maxAngle, dragCoeff, gravity, 0.0);
    }

    private static double simulateHorizontalRange(double v0, double angle, double dragCoeff,
                                                  double gravity, double vz0) {
        double vx = v0 * Math.cos(angle);
        double vy = v0 * Math.sin(angle);
        double vz = vz0;
        double x = 0.0;
        double y = 0.0;
        int maxSteps = Math.max(maxStepsSupplier.getAsInt(), 1000);

        for (int step = 0; step < maxSteps; step++) {
            double prevX = x;
            double prevY = y;

            Velocity dragged = applyLinearDrag(vx, vy, vz, dragCoeff);
            vx = dragged.vx();
            vy = dragged.vy();
            vz = dragged.vz();

            x += vx;
            y += vy;

            if (step > 0 && y <= 0.0) {
                double dy = y - prevY;
                if (Math.abs(dy) < 1e-9) return Math.max(0.0, x);
                double t = (0.0 - prevY) / dy;
                return Math.max(0.0, prevX + (x - prevX) * t);
            }

            vx *= VANILLA_AIR_DRAG;
            vy *= VANILLA_AIR_DRAG;
            vz *= VANILLA_AIR_DRAG;
            vy -= gravity;
        }
        return Math.max(0.0, x);
    }

    private static Velocity applyLinearDrag(double vx, double vy, double vz, double dragCoeff) {
        if (!Double.isFinite(dragCoeff) || dragCoeff <= 0.0) return new Velocity(vx, vy, vz);
        double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (speed <= 1.0e-9) return new Velocity(0.0, 0.0, 0.0);
        double scale = 1.0 / (1.0 + Math.max(0.0, dragCoeff));
        return new Velocity(vx * scale, vy * scale, vz * scale);
    }

    private static int simulationStepLimit(double initialSpeed, double targetX) {
        int configured = maxStepsSupplier.getAsInt();
        if (targetX <= 0.0 || initialSpeed <= 0.0) return configured;

        double conservativeHorizontalSpeed = Math.max(0.05, initialSpeed * 0.15);
        int distanceDriven = (int) Math.ceil(targetX / conservativeHorizontalSpeed) + 200;
        return Math.min(4000, Math.max(configured, distanceDriven));
    }

    private static double clampAngle(double angle, double minAngle, double maxAngle) {
        if (maxAngle < minAngle) {
            double t = maxAngle;
            maxAngle = minAngle;
            minAngle = t;
        }
        return Math.max(minAngle, Math.min(maxAngle, angle));
    }

    /** 将距离量化到 DISTANCE_QUANTUM 精度。0 = 不量化。 */
    private static double quantize(double value) {
        if (DISTANCE_QUANTUM <= 0) return value;
        return Math.round(value / DISTANCE_QUANTUM) * DISTANCE_QUANTUM;
    }

    /** 从 ModArtilleryConfig 读取缓存开关。 */
    private static boolean isCacheEnabled() {
        return cacheEnabled && perfCacheEnabledSupplier.getAsBoolean();
    }

    /** 强制开关缓存（用于调试/性能测试）。 */
    public static void setCacheEnabled(boolean enabled) {
        cacheEnabled = enabled;
        if (!enabled) cache.clear();
    }

    public static void clearCache() {
        cache.clear();
    }

    // ===== 客户端预测落点接口（策划决策/火控/06 §6）=====

    private static final int PREDICT_MAX_FLIGHT_TICKS = 400;

    /**
     * 客户端预瞄结果：预测落点，以及<b>该落点是否有真实弹道解</b>。
     *
     * <p>WHY 需要把「有解」与「预测点」一起返回：{@link #estimateFlightTicks} 在目标超出
     * 该炮物理射程时会退化到 {@link #PREDICT_MAX_FLIGHT_TICKS} 上限，调用方若只拿到
     * 「预测点 = 目标位置 + 速度 × 400」，会得到远在数百格外的假提前量。对深海飞机
     * （速度约 0.5~0.7 格/tick）这一点恰好越过火控 HUD 的 256 格渲染上限，表现为
     * 「锁定了却完全没有预瞄圈」；对慢速舰船则只是画出一个悄悄跑偏的圈。把 solvable
     * 一并返回后，调用方可以把无解情况降级成「钉在目标当前位置 + 明确提示」，
     * 而不是伪造一个能命中的圈。</p>
     */
    public record PredictedImpact(net.minecraft.world.phys.Vec3 point, boolean solvable) {}

    /** 估算飞行时间的内部结果：{@code solvable=false} 表示该落点没有可信弹道解。 */
    private record FlightEstimate(double ticks, boolean solvable) {}

    /**
     * 估算炮弹到达目标水平距离所需的未缩放 tick，保留跨点时刻的小数部分。
     * 客户端用它计算提前量，准星对准预瞄圈时会将预测点用于开火。
     */
    public static double estimateFlightTicks(net.minecraft.world.phys.Vec3 origin, net.minecraft.world.phys.Vec3 target,
                                             double speed, double drag, double gravity,
                                             double minAngle, double maxAngle) {
        return estimateFlightTicksDetailed(origin, target, speed, drag, gravity, minAngle, maxAngle).ticks();
    }

    /**
     * {@link #estimateFlightTicks} 的详细版：同时报告解算结果是否可信。
     *
     * <p>{@code solvable} 取最后一次 {@link #solve} 的 {@code outOfRange}（误差 &gt; 0.5 格），
     * 并在「400 tick 内都没走到目标水平距离」时强制为 false —— 只靠航程判定不够，
     * 因为高仰角回退解的水平速度可能极小，航程永远追不上。</p>
     */
    private static FlightEstimate estimateFlightTicksDetailed(
            net.minecraft.world.phys.Vec3 origin, net.minecraft.world.phys.Vec3 target,
            double speed, double drag, double gravity,
            double minAngle, double maxAngle) {
        net.minecraft.world.phys.Vec3 delta = target.subtract(origin);
        double horizontalDistance = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        if (horizontalDistance < 0.05) return new FlightEstimate(1.0, true);
        Result solution = solve(speed, drag, gravity, horizontalDistance, delta.y,
                0.0, minAngle, maxAngle);
        // 按跨过目标的瞬间计算提前量，不能向上取整，否则横移目标会被多预判近一整段。
        double ticks = flightTimeSegments(speed, solution.angle(), drag, gravity, horizontalDistance,
                0.0, PREDICT_MAX_FLIGHT_TICKS);
        if (!Double.isFinite(ticks)) return new FlightEstimate(PREDICT_MAX_FLIGHT_TICKS, false);
        return new FlightEstimate(ticks, !solution.outOfRange());
    }

    /**
     * 预测落点：目标按 {@code targetVelocity}（格/tick）匀速运动，迭代修正飞行时间后返回
     * 炮弹与目标相遇的瞄准点，并附带该落点是否有真实弹道解。客户端专用。
     */
    public static PredictedImpact predictImpact(
            net.minecraft.world.phys.Vec3 origin, net.minecraft.world.phys.Vec3 targetAimPoint,
            net.minecraft.world.phys.Vec3 targetVelocity, double speed, double drag, double gravity,
            double minAngle, double maxAngle, int iterations) {
        return predictImpact(origin, targetAimPoint, targetVelocity, speed, drag, gravity,
                minAngle, maxAngle, iterations, 1);
    }

    public static PredictedImpact predictImpact(
            net.minecraft.world.phys.Vec3 origin, net.minecraft.world.phys.Vec3 targetAimPoint,
            net.minecraft.world.phys.Vec3 targetVelocity, double speed, double drag, double gravity,
            double minAngle, double maxAngle, int iterations, int timeScale) {
        FlightEstimate estimate = estimateFlightTicksDetailed(
                origin, targetAimPoint, speed, drag, gravity, minAngle, maxAngle);
        double flightTicks = estimate.ticks();
        boolean solvable = estimate.solvable();
        net.minecraft.world.phys.Vec3 predicted = targetAimPoint;
        for (int i = 0; i < Math.max(1, iterations); i++) {
            predicted = targetAimPoint.add(targetVelocity.scale(flightTicks * timeScale));
            estimate = estimateFlightTicksDetailed(origin, predicted, speed, drag, gravity, minAngle, maxAngle);
            flightTicks = estimate.ticks();
            solvable = estimate.solvable();
        }
        return new PredictedImpact(predicted, solvable);
    }

    /**
     * 旧签名：只返回预测落点。保留给既有调用方/单测；需要判断打不打得中时用
     * {@link #predictImpact}。
     */
    public static net.minecraft.world.phys.Vec3 predictImpactPoint(
            net.minecraft.world.phys.Vec3 origin, net.minecraft.world.phys.Vec3 targetAimPoint,
            net.minecraft.world.phys.Vec3 targetVelocity, double speed, double drag, double gravity,
            double minAngle, double maxAngle, int iterations) {
        return predictImpact(origin, targetAimPoint, targetVelocity, speed, drag, gravity,
                minAngle, maxAngle, iterations).point();
    }

    /** 缓存键：包含所有影响弹道的参数，距离已量化 */
    private record SolutionKey(double speed, double drag, double gravity, double hDist, double vDist,
                               double minAngle, double maxAngle) {}
}
