package com.danil.gregmod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Baritone-inspired 3D A* path executor for GregEntity.
 * Features:
 * - Breadcrumb backtracking when underground (returns up Greg's own staircase/path first)
 * - Strict Pass 1 progress check (no wandering into horizontal cave dead ends)
 * - Tick-budgeted Pass 2 on the following tick (bridge, open-air stairs, pillar up with ceiling break, 1x3 rock stairs)
 * - Deterministic ESCAPE_STAIRS_UP fallback if A* fails to gain altitude underground twice in a row
 */
public class GregNavigator {

    public enum Status {
        MOVING,
        REACHED,
        BLOCKED
    }

    private enum BreakResult {
        IN_PROGRESS,
        BROKEN,
        FAILED
    }

    private BlockPos currentGoal = null;
    private List<GregAStar.Step> steps = Collections.emptyList();
    private int stepIndex = 0;
    private final Deque<Long> visitedAnchors = new ArrayDeque<>();
    private final Set<Long> visitedAnchorSet = new HashSet<>();

    private final GregAStar.StepProgressTracker stepTracker = new GregAStar.StepProgressTracker();
    private int failedPlans = 0;
    private int replanCooldown = 0;
    private int breakSubIndex = 0;
    private int pillarJumpAttempts = 0;
    private int planStartY = 0;
    private int recentDamageGraceTicks = 0;
    private int escapeLastY = Integer.MIN_VALUE;
    private BlockPos suffocationBreakPos = null;

    private boolean pendingPass2 = false;
    private int noClimbFailures = 0;

    // Аварийный детерминированный подъём (лестница 1x3 вверх)
    private boolean escapeStairsActive = false;
    private Direction escapeDir = Direction.NORTH;
    private int escapeTurnCount = 0;
    private int escapeStepTicks = 0;
    private BlockPos escapeTargetPos = null;
    private int escapeBreakIndex = 0;

    private BlockPos breakingPos = null;
    private int breakProgress = 0;
    private int breakDuration = 0;

    private boolean jumpedForPillar = false;
    private boolean jumpedForParkour = false;

    // Позиции (нижняя половина для дверей) и тик открытия; НЕ очищается в reset(greg)
    private final Map<BlockPos, Integer> openedDoors = new HashMap<>();
    // Блоки, которые сервер отказался ломать (например, приват/защита); очищается при превышении лимита
    private final Set<Long> failedBreakBlocks = new HashSet<>();

    public boolean isActive() {
        return this.escapeStairsActive
                || this.pendingPass2
                || (!this.steps.isEmpty() && this.stepIndex < this.steps.size());
    }

    public boolean isActiveFor(BlockPos goalPos) {
        if (this.escapeStairsActive) {
            return true;
        }
        return goalPos != null
                && this.currentGoal != null
                && (this.pendingPass2 || (!this.steps.isEmpty() && this.stepIndex < this.steps.size()))
                && this.currentGoal.distSqr(goalPos) <= 36.0;
    }

    public boolean isMidAction() {
        return this.breakingPos != null
                || this.jumpedForPillar
                || this.jumpedForParkour
                || this.escapeStairsActive;
    }

    public boolean isMidAction(GregEntity greg) {
        if (!this.steps.isEmpty() && this.stepIndex < this.steps.size()) {
            GregAStar.Step cur = this.steps.get(this.stepIndex);
            if (GregAStar.isOffPath(greg.getX(), greg.getY(), greg.getZ(), cur.x(), cur.y(), cur.z(), greg.isInWater())
                    || this.stepTracker.isStalling()) {
                return false;
            }
        }
        return isMidAction();
    }

    public void onDamaged(GregEntity greg) {
        if (isActive()) {
            this.recentDamageGraceTicks = 30;
        }
    }

    private int maxFailedPlansFor(boolean allowModifyWorld) {
        return allowModifyWorld ? 10 : 4;
    }

    public void reset(GregEntity greg) {
        clearBreakProgress(greg);
        this.currentGoal = null;
        this.steps = Collections.emptyList();
        this.stepIndex = 0;
        this.visitedAnchors.clear();
        this.visitedAnchorSet.clear();
        this.stepTracker.reset();
        this.failedPlans = 0;
        this.replanCooldown = 0;
        this.breakSubIndex = 0;
        this.pillarJumpAttempts = 0;
        this.planStartY = 0;
        this.recentDamageGraceTicks = 0;
        this.escapeLastY = Integer.MIN_VALUE;
        this.suffocationBreakPos = null;
        this.pendingPass2 = false;
        this.noClimbFailures = 0;
        this.escapeStairsActive = false;
        this.escapeTurnCount = 0;
        this.escapeStepTicks = 0;
        this.escapeTargetPos = null;
        this.escapeBreakIndex = 0;
        this.jumpedForPillar = false;
        this.jumpedForParkour = false;
    }

    public void clearBreakProgress(GregEntity greg) {
        if (greg != null && this.breakingPos != null && greg.level() instanceof ServerLevel sl) {
            sl.destroyBlockProgress(greg.getId(), this.breakingPos, -1);
        }
        this.breakingPos = null;
        this.breakProgress = 0;
        this.breakDuration = 0;
    }

    private void addAnchor(BlockPos pos) {
        long key = GregAStar.pack(pos.getX(), pos.getY(), pos.getZ());
        if (this.visitedAnchorSet.add(key)) {
            this.visitedAnchors.addLast(key);
            while (this.visitedAnchors.size() > 20) {
                long old = this.visitedAnchors.removeFirst();
                this.visitedAnchorSet.remove(old);
            }
        }
    }

    private boolean isNearAnchor(BlockPos pos) {
        for (long anchor : this.visitedAnchorSet) {
            int ax = GregAStar.unpackX(anchor);
            int ay = GregAStar.unpackY(anchor);
            int az = GregAStar.unpackZ(anchor);
            if (pos.getY() >= ay + 3) {
                continue;
            }
            long dx = pos.getX() - ax;
            long dy = pos.getY() - ay;
            long dz = pos.getZ() - az;
            if (dx * dx + dy * dy + dz * dz < 49L) {
                return true;
            }
        }
        return false;
    }

    private boolean isUndergroundClimb(GregEntity greg, BlockPos goalPos) {
        return goalPos.getY() - greg.blockPosition().getY() >= 6
                && !greg.level().canSeeSky(greg.blockPosition());
    }

    public Status tickMove(
            GregEntity greg,
            BlockPos goalPos,
            int reachRadius,
            double speed,
            boolean allowModifyWorld,
            Player owner
    ) {
        // Не сбрасываем активный шаг посреди прыжка/столба/ломки при движении игрока (FOLLOW)
        if (this.currentGoal == null) {
            this.currentGoal = goalPos.immutable();
        } else if (this.currentGoal.distSqr(goalPos) > 36.0) {
            if (!isMidAction(greg)) {
                reset(greg);
            }
            this.currentGoal = goalPos.immutable();
        } else {
            this.currentGoal = goalPos.immutable();
        }

        double reachSq = Math.max(1.5, reachRadius) * Math.max(1.5, reachRadius);
        if (greg.distanceToSqr(Vec3.atCenterOf(goalPos)) <= reachSq) {
            reset(greg);
            return Status.REACHED;
        }

        if (this.recentDamageGraceTicks > 0) {
            this.recentDamageGraceTicks--;
        }

        // Если голову/ноги засыпало гравием или песком — сначала пробиваемся, не тратя таймеры и failedPlans
        if (allowModifyWorld && tickSuffocationEscape(greg, owner)) {
            return Status.MOVING;
        }

        // Аварийный детерминированный подъём по лестнице 1x3 вверх
        if (this.escapeStairsActive) {
            return tickEscapeStairs(greg, goalPos, speed, owner);
        }

        if (this.replanCooldown > 0) {
            this.replanCooldown--;
        }

        // Отложенный Pass 2 на следующем тике (чтобы не складывать время Pass 1 + Pass 2 в одном тике)
        if (this.pendingPass2) {
            this.pendingPass2 = false;
            boolean ok = runPass2(greg, goalPos, Math.max(1, reachRadius), allowModifyWorld);
            if (!ok) {
                handlePlanFailure(greg, goalPos, allowModifyWorld);
                if (this.escapeStairsActive) {
                    return tickEscapeStairs(greg, goalPos, speed, owner);
                }
                if (this.failedPlans >= maxFailedPlansFor(allowModifyWorld)) {
                    reset(greg);
                    return Status.BLOCKED;
                }
            } else {
                onNewPlanReady(greg);
            }
            if (this.steps.isEmpty()) {
                return Status.MOVING;
            }
        }

        // Нужен новый план?
        if (this.steps.isEmpty() || this.stepIndex >= this.steps.size()) {
            if (this.stepIndex >= this.steps.size() && !this.steps.isEmpty()) {
                addAnchor(greg.blockPosition());
                this.failedPlans = 0;
                this.noClimbFailures = 0;
            }
            if (this.replanCooldown > 0) {
                return Status.MOVING;
            }
            boolean started = startPass1OrBreadcrumbs(greg, goalPos, Math.max(1, reachRadius), allowModifyWorld);
            if (this.pendingPass2) {
                return Status.MOVING;
            }
            if (!started) {
                handlePlanFailure(greg, goalPos, allowModifyWorld);
                if (this.escapeStairsActive) {
                    return tickEscapeStairs(greg, goalPos, speed, owner);
                }
                if (this.failedPlans >= maxFailedPlansFor(allowModifyWorld)) {
                    reset(greg);
                    return Status.BLOCKED;
                }
                return Status.MOVING;
            }
            onNewPlanReady(greg);
        }

        GregAStar.Step step = this.steps.get(this.stepIndex);
        boolean inWater = greg.isInWater();

        // Контроль срыва с маршрута (до тика застревания; в воде порог падения мягче)
        if (GregAStar.isOffPath(greg.getX(), greg.getY(), greg.getZ(), step.x(), step.y(), step.z(), inWater)) {
            return abortCurrentPlanAndEscalate(greg, goalPos, speed, allowModifyWorld, owner, false);
        }

        // Контроль застревания (прыжки на месте НЕ сбрасывают таймер; в воде таймаут больше)
        if (this.stepTracker.tickAndIsStuck(
                this.breakingPos != null,
                step.type(),
                inWater,
                greg.tickCount,
                greg.getX(),
                greg.getZ(),
                greg.blockPosition().getY()
        )) {
            return abortCurrentPlanAndEscalate(greg, goalPos, speed, allowModifyWorld, owner, true);
        }

        return executeStep(greg, step, goalPos, speed, allowModifyWorld, owner);
    }

    private boolean tickSuffocationEscape(GregEntity greg, Player owner) {
        Level level = greg.level();
        if (this.suffocationBreakPos != null) {
            BlockState st = level.getBlockState(this.suffocationBreakPos);
            Block b = st.getBlock();
            if (!st.isSolid() || b instanceof DoorBlock || b instanceof FenceGateBlock
                    || !greg.canBreakNavBlock(this.suffocationBreakPos, st)) {
                clearBreakProgress(greg);
                this.suffocationBreakPos = null;
                return false;
            }
            BreakResult res = tickBreakBlock(greg, this.suffocationBreakPos, st, owner);
            if (res == BreakResult.BROKEN) {
                this.suffocationBreakPos = null;
                this.failedPlans = 0;
                this.escapeStepTicks = 0;
                return false;
            }
            if (res == BreakResult.FAILED) {
                this.suffocationBreakPos = null;
                return false;
            }
            return true;
        }
        BlockPos[] check = {greg.blockPosition().above(), greg.blockPosition()};
        for (BlockPos pos : check) {
            BlockState st = level.getBlockState(pos);
            Block b = st.getBlock();
            if (st.isSolid() && !(b instanceof DoorBlock) && !(b instanceof FenceGateBlock)
                    && greg.canBreakNavBlock(pos, st)) {
                this.suffocationBreakPos = pos.immutable();
                BreakResult res = tickBreakBlock(greg, this.suffocationBreakPos, st, owner);
                if (res == BreakResult.BROKEN) {
                    this.suffocationBreakPos = null;
                    this.failedPlans = 0;
                    this.escapeStepTicks = 0;
                    return false;
                }
                if (res == BreakResult.FAILED) {
                    this.suffocationBreakPos = null;
                    return false;
                }
                return true;
            }
        }
        return false;
    }

    private Status abortCurrentPlanAndEscalate(
            GregEntity greg,
            BlockPos goalPos,
            double speed,
            boolean allowModifyWorld,
            Player owner,
            boolean markAnchor
    ) {
        clearBreakProgress(greg);
        if (markAnchor) {
            addAnchor(greg.blockPosition());
        }
        this.steps = Collections.emptyList();
        this.stepIndex = 0;
        this.breakSubIndex = 0;
        this.stepTracker.reset();
        this.jumpedForPillar = false;
        this.jumpedForParkour = false;
        this.pillarJumpAttempts = 0;
        greg.getNavigation().stop();
        // Если Грега откинуло уроном — перепланируем сразу, не сжигая failedPlans
        if (this.recentDamageGraceTicks > 0 && !markAnchor) {
            this.recentDamageGraceTicks = 0;
            this.replanCooldown = 0;
            return Status.MOVING;
        }
        handlePlanFailure(greg, goalPos, allowModifyWorld);
        this.replanCooldown = 0;
        if (this.escapeStairsActive) {
            return tickEscapeStairs(greg, goalPos, speed, owner);
        }
        if (this.failedPlans >= maxFailedPlansFor(allowModifyWorld)) {
            reset(greg);
            return Status.BLOCKED;
        }
        return Status.MOVING;
    }

    private void onNewPlanReady(GregEntity greg) {
        this.planStartY = greg.blockPosition().getY();
        this.stepTracker.onStepStart(greg.tickCount, greg.getX(), greg.getZ(), greg.blockPosition().getY());
        this.breakSubIndex = 0;
        this.jumpedForPillar = false;
        this.jumpedForParkour = false;
        this.pillarJumpAttempts = 0;
    }

    private void handlePlanFailure(GregEntity greg, BlockPos goalPos, boolean allowModifyWorld) {
        this.failedPlans++;
        this.replanCooldown = 10;
        addAnchor(greg.blockPosition());
        if (allowModifyWorld && isUndergroundClimb(greg, goalPos)) {
            this.noClimbFailures++;
            if (this.noClimbFailures >= 2 || this.failedPlans >= 2) {
                startEscapeStairs(greg, goalPos);
            }
        }
    }

    private boolean isUsefulPartial(
            GregEntity greg,
            GregAStar.PlanResult res,
            BlockPos start,
            BlockPos goalPos,
            boolean undergroundClimb
    ) {
        if (res.reachedGoal()) {
            return true;
        }
        if (res.steps().isEmpty()) {
            return false;
        }
        GregAStar.Step last = res.steps().get(res.steps().size() - 1);
        BlockPos endPos = new BlockPos(last.x(), last.y(), last.z());
        if (undergroundClimb) {
            return last.y() >= start.getY() + 3 || greg.level().canSeeSky(endPos);
        }
        double startH = GregAStar.heuristic(start.getX(), start.getY(), start.getZ(),
                goalPos.getX(), goalPos.getY(), goalPos.getZ(), false);
        double endH = GregAStar.heuristic(endPos.getX(), endPos.getY(), endPos.getZ(),
                goalPos.getX(), goalPos.getY(), goalPos.getZ(), false);
        return endH <= startH - 4.0;
    }

    private boolean startPass1OrBreadcrumbs(
            GregEntity greg,
            BlockPos goalPos,
            int reachRadius,
            boolean allowModifyWorld
    ) {
        BlockPos start = greg.blockPosition();
        WorldGridView grid = new WorldGridView(greg, this.failedBreakBlocks);
        boolean undergroundClimb = isUndergroundClimb(greg, goalPos);

        // Шаг 0: под землёй сначала пытаемся вернуться по собственным верхним «хлебным крошкам»
        if (undergroundClimb && tryBreadcrumbRoute(greg, grid, start)) {
            return true;
        }

        // Pass 1: чистое движение (до 5 мс), строгая проверка реального прогресса
        GregAStar.PlanOptions pass1Opts = new GregAStar.PlanOptions(
                false, false, reachRadius, 3500, 5_000_000L, undergroundClimb
        );
        GregAStar.PlanResult pass1 = GregAStar.plan(
                grid,
                start.getX(), start.getY(), start.getZ(),
                goalPos.getX(), goalPos.getY(), goalPos.getZ(),
                pass1Opts,
                this.visitedAnchorSet
        );
        if (isUsefulPartial(greg, pass1, start, goalPos, undergroundClimb)) {
            this.steps = pass1.steps();
            this.stepIndex = 0;
            return !this.steps.isEmpty();
        }

        // Не тратим бюджет текущего тика на Pass 2 — отложим на следующий тик
        if (allowModifyWorld) {
            this.pendingPass2 = true;
            return false;
        }
        return false;
    }

    private boolean tryBreadcrumbRoute(GregEntity greg, WorldGridView grid, BlockPos start) {
        Deque<BlockPos> crumbs = greg.getReturnBreadcrumbs();
        if (crumbs.isEmpty()) return false;
        String currentDim = greg.level().dimension().location().toString();
        if (!currentDim.equals(greg.getBreadcrumbDim())) return false;

        List<BlockPos> upper = new ArrayList<>();
        for (BlockPos cand : crumbs) {
            if (cand.getY() < start.getY() + 2) continue;
            double dSq = cand.distSqr(start);
            if (dSq < 9.0 || dSq > 1296.0) continue; // 3..36 блоков
            if (isNearAnchor(cand)) continue;
            upper.add(cand);
        }
        if (upper.isEmpty()) return false;
        upper.sort((a, b) -> {
            int cmpY = Integer.compare(b.getY(), a.getY());
            if (cmpY != 0) return cmpY;
            return Double.compare(a.distSqr(start), b.distSqr(start));
        });

        int checked = 0;
        for (BlockPos targetCrumb : upper) {
            if (checked++ >= 3) break;
            GregAStar.PlanOptions opts = new GregAStar.PlanOptions(
                    false, false, 1, 1800, 3_000_000L, true
            );
            GregAStar.PlanResult res = GregAStar.plan(
                    grid,
                    start.getX(), start.getY(), start.getZ(),
                    targetCrumb.getX(), targetCrumb.getY(), targetCrumb.getZ(),
                    opts,
                    this.visitedAnchorSet
            );
            if (!res.steps().isEmpty()) {
                GregAStar.Step last = res.steps().get(res.steps().size() - 1);
                if (res.reachedGoal() || last.y() >= start.getY() + 3) {
                    this.steps = res.steps();
                    this.stepIndex = 0;
                    return true;
                }
            }
        }
        return false;
    }

    private boolean runPass2(
            GregEntity greg,
            BlockPos goalPos,
            int reachRadius,
            boolean allowModifyWorld
    ) {
        if (!allowModifyWorld) {
            return false;
        }
        BlockPos start = greg.blockPosition();
        WorldGridView grid = new WorldGridView(greg, this.failedBreakBlocks);
        boolean undergroundClimb = isUndergroundClimb(greg, goalPos);
        boolean canPlace = greg.hasDisposableNavBlocks();

        GregAStar.PlanOptions pass2Opts = new GregAStar.PlanOptions(
                canPlace, true, reachRadius, 4500, 7_000_000L, undergroundClimb
        );
        GregAStar.PlanResult pass2 = GregAStar.plan(
                grid,
                start.getX(), start.getY(), start.getZ(),
                goalPos.getX(), goalPos.getY(), goalPos.getZ(),
                pass2Opts,
                this.visitedAnchorSet
        );
        if (isUsefulPartial(greg, pass2, start, goalPos, undergroundClimb)) {
            this.steps = pass2.steps();
            this.stepIndex = 0;
            return !this.steps.isEmpty();
        }
        return false;
    }

    private void startEscapeStairs(GregEntity greg, BlockPos goalPos) {
        BlockPos cur = greg.blockPosition();
        int dx = goalPos.getX() - cur.getX();
        int dz = goalPos.getZ() - cur.getZ();
        Direction preferred;
        if (Math.abs(dx) >= Math.abs(dz)) {
            preferred = dx >= 0 ? Direction.EAST : Direction.WEST;
        } else {
            preferred = dz >= 0 ? Direction.SOUTH : Direction.NORTH;
        }
        this.escapeDir = preferred;
        // Если в рюкзаке нет блоков — предпочитаем сторону с твёрдой стеной, чтобы добыть камень/землю по пути
        if (!greg.hasDisposableNavBlocks()) {
            Direction[] order = {preferred, preferred.getClockWise(), preferred.getCounterClockWise(), preferred.getOpposite()};
            for (Direction d : order) {
                BlockState side = greg.level().getBlockState(cur.relative(d));
                BlockState sideUp = greg.level().getBlockState(cur.relative(d).above());
                if (side.isSolid() && !side.getFluidState().is(FluidTags.LAVA)
                        && (sideUp.isAir() || greg.canBreakNavBlock(cur.relative(d).above(), sideUp))) {
                    this.escapeDir = d;
                    break;
                }
            }
        }
        this.escapeStairsActive = true;
        this.escapeTurnCount = 0;
        this.escapeStepTicks = 0;
        this.escapeLastY = cur.getY();
        this.escapeTargetPos = null;
        this.escapeBreakIndex = 0;
        this.steps = Collections.emptyList();
        this.stepIndex = 0;
        this.stepTracker.reset();
        this.jumpedForPillar = false;
        this.jumpedForParkour = false;
        this.pillarJumpAttempts = 0;
        clearBreakProgress(greg);
        greg.getNavigation().stop();
    }

    private Status tickEscapeStairs(GregEntity greg, BlockPos goalPos, double speed, Player owner) {
        Level level = greg.level();
        BlockPos cur = greg.blockPosition();

        // Выбрались под небо или поднялись до высоты цели — возвращаемся в обычный A*
        if (level.canSeeSky(cur) || cur.getY() >= goalPos.getY() - 2) {
            this.escapeStairsActive = false;
            this.noClimbFailures = 0;
            this.failedPlans = 0;
            this.escapeTargetPos = null;
            this.escapeBreakIndex = 0;
            this.steps = Collections.emptyList();
            this.stepIndex = 0;
            clearBreakProgress(greg);
            return Status.MOVING;
        }

        if (cur.getY() > this.escapeLastY) {
            this.escapeLastY = cur.getY();
            this.failedPlans = 0;
            this.noClimbFailures = 0;
            this.escapeStepTicks = 0;
        }

        if (this.escapeTargetPos == null) {
            boolean foundDir = false;
            boolean hasBlocks = greg.hasDisposableNavBlocks();
            for (int attempt = 0; attempt < 4; attempt++) {
                BlockPos nextFloor = cur.relative(this.escapeDir);
                BlockPos b1 = cur.above(2);
                BlockPos b2 = nextFloor.above();
                BlockPos b3 = nextFloor.above(2);

                boolean safe = true;
                BlockState floorState = level.getBlockState(nextFloor);
                if (floorState.getFluidState().is(FluidTags.LAVA)
                        || floorState.getBlock() == Blocks.LAVA
                        || floorState.getBlock() == Blocks.MAGMA_BLOCK) {
                    safe = false;
                }
                if (safe && !hasBlocks && !floorState.isSolid()) {
                    safe = false;
                }
                if (safe) {
                    BlockPos[] toCut = {b1, b2, b3};
                    for (BlockPos bp : toCut) {
                        if (!level.hasChunkAt(bp)) {
                            safe = false;
                            break;
                        }
                        BlockState st = level.getBlockState(bp);
                        if (st.getFluidState().is(FluidTags.LAVA) || st.getFluidState().is(FluidTags.WATER)) {
                            safe = false;
                            break;
                        }
                        if (st.isSolid() && !greg.canBreakNavBlock(bp, st)) {
                            safe = false;
                            break;
                        }
                    }
                }

                if (safe) {
                    this.escapeTargetPos = nextFloor.above().immutable();
                    this.escapeBreakIndex = 0;
                    this.escapeStepTicks = 0;
                    foundDir = true;
                    break;
                }

                this.escapeDir = this.escapeDir.getClockWise();
                this.escapeTurnCount++;
            }

            if (!foundDir || this.escapeTurnCount >= 8) {
                this.escapeStairsActive = false;
                clearBreakProgress(greg);
                return Status.BLOCKED;
            }
        }

        BlockPos target = this.escapeTargetPos;
        double targetHoriz = Math.hypot((target.getX() + 0.5) - greg.getX(), (target.getZ() + 0.5) - greg.getZ());
        if (greg.getY() < target.getY() - 2.2 || targetHoriz > 3.5) {
            this.escapeTargetPos = null;
            this.escapeBreakIndex = 0;
            this.escapeStepTicks = 0;
            clearBreakProgress(greg);
            return Status.MOVING;
        }
        BlockPos stepBase = target.below();
        BlockPos b1 = stepBase.relative(this.escapeDir.getOpposite()).above(2);
        BlockPos b2 = target;
        BlockPos b3 = target.above();
        BlockPos[] cutSeq = {b1, b2, b3};

        // 1. Вырезаем 3 блока лестницы вверх
        while (this.escapeBreakIndex < cutSeq.length) {
            BlockPos bp = cutSeq[this.escapeBreakIndex];
            BlockState st = level.getBlockState(bp);
            if (st.isAir() || !st.isSolid()) {
                this.escapeBreakIndex++;
                clearBreakProgress(greg);
                continue;
            }
            if (!greg.canBreakNavBlock(bp, st)) {
                this.escapeDir = this.escapeDir.getClockWise();
                this.escapeTurnCount++;
                this.escapeTargetPos = null;
                clearBreakProgress(greg);
                if (this.escapeTurnCount >= 4) {
                    this.escapeStairsActive = false;
                    return Status.BLOCKED;
                }
                return Status.MOVING;
            }
            BreakResult res = tickBreakBlock(greg, bp, st, owner);
            if (res == BreakResult.BROKEN) {
                this.escapeBreakIndex++;
                this.failedPlans = 0;
                this.escapeStepTicks = 0;
            } else if (res == BreakResult.FAILED) {
                this.escapeDir = this.escapeDir.getClockWise();
                this.escapeTurnCount++;
                this.escapeTargetPos = null;
                clearBreakProgress(greg);
                if (this.escapeTurnCount >= 4) {
                    this.escapeStairsActive = false;
                    return Status.BLOCKED;
                }
            }
            return Status.MOVING;
        }

        // 2. Подкладываем одноразовый блок под ступеньку, если там воздух/вода
        BlockState floorSt = level.getBlockState(stepBase);
        if (!floorSt.isSolid()) {
            if (!greg.consumeDisposableNavBlock(stepBase)) {
                this.escapeDir = this.escapeDir.getClockWise();
                this.escapeTurnCount++;
                this.escapeTargetPos = null;
                if (this.escapeTurnCount >= 4) {
                    this.escapeStairsActive = false;
                    return Status.BLOCKED;
                }
                return Status.MOVING;
            }
        }

        // 3. Зашагиваем / запрыгиваем на новую ступеньку
        double tx = target.getX() + 0.5;
        double ty = target.getY();
        double tz = target.getZ() + 0.5;
        double horiz = Math.hypot(tx - greg.getX(), tz - greg.getZ());
        if (horiz <= 0.6 && greg.getY() >= ty - 0.15) {
            this.escapeTargetPos = null;
            this.escapeBreakIndex = 0;
            this.escapeTurnCount = 0;
            this.escapeStepTicks = 0;
            this.failedPlans = 0;
            this.noClimbFailures = 0;
            return Status.MOVING;
        }

        greg.getNavigation().stop();
        greg.getLookControl().setLookAt(tx, greg.getEyeY(), tz);
        greg.getMoveControl().setWantedPosition(tx, ty, tz, speed);
        if (greg.onGround() && ty > greg.getY() + 0.35 && horiz <= 1.45) {
            greg.getJumpControl().jump();
        }

        this.escapeStepTicks++;
        if (this.escapeStepTicks >= 45) {
            this.escapeDir = this.escapeDir.getClockWise();
            this.escapeTurnCount++;
            this.escapeTargetPos = null;
            this.escapeStepTicks = 0;
            if (this.escapeTurnCount >= 4) {
                this.escapeStairsActive = false;
                return Status.BLOCKED;
            }
        }
        return Status.MOVING;
    }

    private Status executeStep(
            GregEntity greg,
            GregAStar.Step step,
            BlockPos goalPos,
            double speed,
            boolean allowModifyWorld,
            Player owner
    ) {
        if (GregAStar.isOffPath(greg.getX(), greg.getY(), greg.getZ(), step.x(), step.y(), step.z(), greg.isInWater())) {
            return abortCurrentPlanAndEscalate(greg, goalPos, speed, allowModifyWorld, owner, false);
        }

        BlockPos targetFeet = new BlockPos(step.x(), step.y(), step.z());
        Level level = greg.level();

        tryOpenDoorOrGate(greg, level, targetFeet);
        tryOpenDoorOrGate(greg, level, targetFeet.above());

        // 1. Сначала ломаем блоки для ЛЮБОГО типа шага (BREAK_STEP и PILLAR_UP с пробитием потолка)
        if (step.breakCoords().length > 0) {
            int total = step.breakCoords().length / 3;
            while (this.breakSubIndex < total) {
                int bx = step.breakCoords()[this.breakSubIndex * 3];
                int by = step.breakCoords()[this.breakSubIndex * 3 + 1];
                int bz = step.breakCoords()[this.breakSubIndex * 3 + 2];
                BlockPos bp = new BlockPos(bx, by, bz);
                BlockState bs = level.getBlockState(bp);
                if (bs.isAir() || !bs.isSolid()) {
                    this.breakSubIndex++;
                    clearBreakProgress(greg);
                    continue;
                }
                if (!greg.canBreakNavBlock(bp, bs)) {
                    return abortCurrentPlanAndEscalate(greg, goalPos, speed, allowModifyWorld, owner, true);
                }
                BreakResult res = tickBreakBlock(greg, bp, bs, owner);
                if (res == BreakResult.BROKEN) {
                    this.breakSubIndex++;
                } else if (res == BreakResult.FAILED) {
                    return abortCurrentPlanAndEscalate(greg, goalPos, speed, allowModifyWorld, owner, true);
                }
                return Status.MOVING;
            }
        }

        // 2. PILLAR_UP: прыжок + установка блока под ноги
        if (step.type() == GregAStar.MoveType.PILLAR_UP && step.hasPlace()) {
            BlockPos placePos = new BlockPos(step.placeX(), step.placeY(), step.placeZ());
            double cx = placePos.getX() + 0.5;
            double cz = placePos.getZ() + 0.5;
            double horizErr = Math.hypot(cx - greg.getX(), cz - greg.getZ());
            BlockState placeState = level.getBlockState(placePos);
            if (placeState.isSolid()) {
                if (greg.getY() >= step.y() - 0.15) {
                    advanceStep(greg);
                    return Status.MOVING;
                }
                return abortCurrentPlanAndEscalate(greg, goalPos, speed, allowModifyWorld, owner, true);
            }
            if (level.getBlockState(placePos.above(2)).isSolid()) {
                return abortCurrentPlanAndEscalate(greg, goalPos, speed, allowModifyWorld, owner, true);
            }
            if (!greg.hasDisposableNavBlocks()) {
                return abortCurrentPlanAndEscalate(greg, goalPos, speed, allowModifyWorld, owner, true);
            }
            if (!placeState.isAir() && !placeState.canBeReplaced() && placeState.getFluidState().isEmpty()) {
                return abortCurrentPlanAndEscalate(greg, goalPos, speed, allowModifyWorld, owner, true);
            }
            if (horizErr > 0.35) {
                greg.getNavigation().stop();
                greg.getMoveControl().setWantedPosition(cx, greg.getY(), cz, 1.0);
                return Status.MOVING;
            }
            if (!this.jumpedForPillar && greg.onGround()) {
                if (this.pillarJumpAttempts >= 2) {
                    return abortCurrentPlanAndEscalate(greg, goalPos, speed, allowModifyWorld, owner, true);
                }
                if (!placeState.isAir() && placeState.canBeReplaced() && placeState.getFluidState().isEmpty()) {
                    level.destroyBlock(placePos, true, greg);
                }
                greg.getNavigation().stop();
                greg.setDeltaMovement(0.0, 0.42, 0.0);
                greg.hasImpulse = true;
                this.jumpedForPillar = true;
                return Status.MOVING;
            }
            if (this.jumpedForPillar
                    && (greg.getY() >= placePos.getY() + 0.65
                    || (greg.getDeltaMovement().y <= 0.05 && greg.getY() >= placePos.getY() + 0.55))) {
                if (greg.consumeDisposableNavBlock(placePos) && level.getBlockState(placePos).isSolid()) {
                    greg.setPos(cx, placePos.getY() + 1.01, cz);
                    advanceStep(greg);
                    return Status.MOVING;
                }
                return abortCurrentPlanAndEscalate(greg, goalPos, speed, allowModifyWorld, owner, true);
            }
            if (this.jumpedForPillar && greg.onGround()) {
                this.jumpedForPillar = false;
                this.pillarJumpAttempts++;
                if (this.pillarJumpAttempts >= 2) {
                    return abortCurrentPlanAndEscalate(greg, goalPos, speed, allowModifyWorld, owner, true);
                }
            }
            return Status.MOVING;
        }

        // 3. BRIDGE или PLACE_ASCEND: сначала безопасно ставим блок, шагаем ТОЛЬКО на следующем тике
        if ((step.type() == GregAStar.MoveType.BRIDGE || step.type() == GregAStar.MoveType.PLACE_ASCEND)
                && step.hasPlace()) {
            BlockPos placePos = new BlockPos(step.placeX(), step.placeY(), step.placeZ());
            BlockState pst = level.getBlockState(placePos);
            if (!pst.isSolid()) {
                greg.getNavigation().stop();
                Vec3 curVel = greg.getDeltaMovement();
                greg.setDeltaMovement(0.0, curVel.y, 0.0);
                if (greg.getEyePosition().distanceToSqr(Vec3.atCenterOf(placePos)) > 20.25) {
                    greg.getMoveControl().setWantedPosition(
                            placePos.getX() + 0.5, greg.getY(), placePos.getZ() + 0.5, speed * 0.75
                    );
                    return Status.MOVING;
                }
                if (!pst.canBeReplaced() && pst.getFluidState().isEmpty()) {
                    return abortCurrentPlanAndEscalate(greg, goalPos, speed, allowModifyWorld, owner, true);
                }
                if (greg.consumeDisposableNavBlock(placePos) && level.getBlockState(placePos).isSolid()) {
                    // Ждём следующий тик перед шагом на свежепоставленный блок
                    return Status.MOVING;
                }
                return abortCurrentPlanAndEscalate(greg, goalPos, speed, allowModifyWorld, owner, true);
            }
        }

        // 4. Перемещение к точке targetFeet
        double tx = step.x() + 0.5;
        double ty = step.y();
        double tz = step.z() + 0.5;
        double dx = tx - greg.getX();
        double dz = tz - greg.getZ();
        double horizDist = Math.hypot(dx, dz);
        double dy = ty - greg.getY();

        if (horizDist <= 0.55 && Math.abs(dy) <= 0.75) {
            advanceStep(greg);
            return Status.MOVING;
        }
        if (step.type() == GregAStar.MoveType.SWIM_UP && greg.isInWater() && greg.getY() >= ty - 0.35 && horizDist <= 0.7) {
            advanceStep(greg);
            return Status.MOVING;
        }

        greg.getNavigation().stop();
        greg.getLookControl().setLookAt(tx, greg.getEyeY(), tz);
        greg.getMoveControl().setWantedPosition(tx, ty, tz, speed);

        if ((step.type() == GregAStar.MoveType.ASCEND
                || step.type() == GregAStar.MoveType.PLACE_ASCEND
                || step.type() == GregAStar.MoveType.BREAK_STEP)
                && dy > 0.35 && horizDist <= 1.35 && greg.onGround()) {
            greg.getJumpControl().jump();
        }
        if (step.type() == GregAStar.MoveType.PARKOUR && !this.jumpedForParkour
                && greg.onGround() && horizDist <= 2.15 && horizDist >= 0.8) {
            double norm = Math.max(0.01, horizDist);
            greg.setDeltaMovement(
                    (dx / norm) * 0.28,
                    0.44,
                    (dz / norm) * 0.28
            );
            this.jumpedForParkour = true;
        }
        if (greg.isInWater()) {
            if (dy > 0.05 && horizDist <= 1.8) {
                double norm = Math.max(0.01, horizDist);
                Vec3 dm = greg.getDeltaMovement();
                greg.getJumpControl().jump();
                greg.setDeltaMovement(
                        (dx / norm) * 0.22,
                        Math.max(dm.y, 0.38),
                        (dz / norm) * 0.22
                );
            } else if (step.type() == GregAStar.MoveType.SWIM_UP) {
                greg.getJumpControl().jump();
                Vec3 dm = greg.getDeltaMovement();
                if (dm.y < 0.16) {
                    greg.setDeltaMovement(dm.x, 0.18, dm.z);
                }
            }
        }
        return Status.MOVING;
    }

    private void advanceStep(GregEntity greg) {
        this.stepIndex++;
        this.breakSubIndex = 0;
        this.jumpedForPillar = false;
        this.jumpedForParkour = false;
        this.pillarJumpAttempts = 0;
        this.stepTracker.onStepStart(greg.tickCount, greg.getX(), greg.getZ(), greg.blockPosition().getY());
        if (greg.blockPosition().getY() >= this.planStartY + 2) {
            this.noClimbFailures = 0;
            this.failedPlans = 0;
        }
    }

    private BreakResult tickBreakBlock(GregEntity greg, BlockPos pos, BlockState st, Player owner) {
        if (!(greg.level() instanceof ServerLevel sl)) {
            return BreakResult.BROKEN;
        }
        greg.getNavigation().stop();
        greg.ensureBestToolForBlock(st);
        if (this.breakingPos == null || !this.breakingPos.equals(pos)) {
            clearBreakProgress(greg);
            this.breakingPos = pos.immutable();
            this.breakProgress = 0;
            float hardness = Math.max(0.2f, st.getDestroySpeed(sl, pos));
            float speed = Math.max(1.0f, greg.getMainHandItem().getDestroySpeed(st));
            this.breakDuration = Math.max(4, Math.min(50, Math.round((hardness * 24.0f) / speed)));
        }
        greg.getLookControl().setLookAt(Vec3.atCenterOf(pos));
        if (this.breakProgress % 5 == 0) {
            greg.swing(InteractionHand.MAIN_HAND);
            greg.playSound(st.getSoundType().getHitSound(), 0.6f, 1.0f);
        }
        this.breakProgress++;
        int stage = Math.min(9, (int) ((this.breakProgress / (float) Math.max(1, this.breakDuration)) * 10.0f));
        sl.destroyBlockProgress(greg.getId(), pos, stage);

        if (this.breakProgress >= this.breakDuration) {
            sl.destroyBlockProgress(greg.getId(), pos, -1);
            boolean broken = greg.breakNavBlockWithDrops(sl, pos, st, owner);
            this.breakingPos = null;
            this.breakProgress = 0;
            if (!broken) {
                if (this.failedBreakBlocks.size() >= 64) {
                    this.failedBreakBlocks.clear();
                }
                this.failedBreakBlocks.add(GregAStar.pack(pos.getX(), pos.getY(), pos.getZ()));
                greg.blacklistBlock(pos);
                return BreakResult.FAILED;
            }
            return BreakResult.BROKEN;
        }
        return BreakResult.IN_PROGRESS;
    }

    private void tryOpenDoorOrGate(GregEntity greg, Level level, BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        if (st.getBlock() instanceof DoorBlock door && door.type().canOpenByHand() && !door.isOpen(st)) {
            BlockPos lowerPos = (st.hasProperty(DoorBlock.HALF) && st.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER)
                    ? pos.below()
                    : pos;
            BlockState lowerState = lowerPos.equals(pos) ? st : level.getBlockState(lowerPos);
            if (lowerState.getBlock() instanceof DoorBlock lowerDoor
                    && lowerDoor.type().canOpenByHand()
                    && !lowerDoor.isOpen(lowerState)) {
                lowerDoor.setOpen(greg, level, lowerState, lowerPos, true);
            } else {
                door.setOpen(greg, level, st, pos, true);
            }
            this.openedDoors.put(lowerPos.immutable(), greg.tickCount);
        } else if (st.getBlock() instanceof FenceGateBlock && !st.getValue(FenceGateBlock.OPEN)) {
            level.setBlock(pos, st.setValue(FenceGateBlock.OPEN, true), 10);
            level.playSound(null, pos, SoundEvents.FENCE_GATE_OPEN, SoundSource.BLOCKS, 1.0f,
                    level.getRandom().nextFloat() * 0.1f + 0.9f);
            this.openedDoors.put(pos.immutable(), greg.tickCount);
        }
    }

    public void tickAutoCloseDoors(GregEntity greg) {
        if (this.openedDoors.isEmpty()) {
            return;
        }
        Level level = greg.level();
        Iterator<Map.Entry<BlockPos, Integer>> it = this.openedDoors.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Integer> entry = it.next();
            BlockPos pos = entry.getKey();
            int elapsed = greg.tickCount - entry.getValue();
            if (elapsed < 0 || !level.hasChunkAt(pos)) {
                it.remove();
                continue;
            }
            BlockState st = level.getBlockState(pos);
            Block block = st.getBlock();
            boolean isOpenDoor = block instanceof DoorBlock door && door.type().canOpenByHand() && door.isOpen(st);
            boolean isOpenGate = block instanceof FenceGateBlock && st.getValue(FenceGateBlock.OPEN);
            if (!isOpenDoor && !isOpenGate) {
                it.remove();
                continue;
            }
            if (elapsed >= 10 && greg.distanceToSqr(Vec3.atCenterOf(pos)) > 3.2) {
                AABB doorway = new AABB(pos).inflate(0.25, 0.5, 0.25);
                if (level.getEntitiesOfClass(LivingEntity.class, doorway, LivingEntity::isAlive).isEmpty()) {
                    if (isOpenDoor) {
                        ((DoorBlock) block).setOpen(greg, level, st, pos, false);
                    } else {
                        level.setBlock(pos, st.setValue(FenceGateBlock.OPEN, false), 10);
                        level.playSound(null, pos, SoundEvents.FENCE_GATE_CLOSE, SoundSource.BLOCKS, 1.0f,
                                level.getRandom().nextFloat() * 0.1f + 0.9f);
                    }
                    it.remove();
                    continue;
                }
            }
            if (elapsed > 200) {
                it.remove();
            }
        }
    }

    private static final class WorldGridView implements GregAStar.GridView {
        private final GregEntity greg;
        private final Level level;
        private final Set<Long> failedBreakBlocks;
        private final BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        private final Map<Long, Byte> blockCache = new HashMap<>(1024);
        private final Map<Long, Boolean> breakCache = new HashMap<>(256);

        WorldGridView(GregEntity greg, Set<Long> failedBreakBlocks) {
            this.greg = greg;
            this.level = greg.level();
            this.failedBreakBlocks = failedBreakBlocks;
        }

        @Override
        public boolean isLoaded(int x, int y, int z) {
            if (y < this.level.getMinBuildHeight() || y >= this.level.getMaxBuildHeight()) {
                return false;
            }
            return this.level.hasChunkAt(this.mutable.set(x, y, z));
        }

        @Override
        public byte getBlock(int x, int y, int z) {
            long key = GregAStar.pack(x, y, z);
            Byte cached = this.blockCache.get(key);
            if (cached != null) {
                return cached;
            }
            byte result = classify(x, y, z);
            this.blockCache.put(key, result);
            return result;
        }

        private byte classify(int x, int y, int z) {
            if (y < this.level.getMinBuildHeight() || y >= this.level.getMaxBuildHeight()) {
                return GregAStar.HAZARD;
            }
            this.mutable.set(x, y, z);
            if (!this.level.hasChunkAt(this.mutable)) {
                return GregAStar.HAZARD;
            }
            BlockState st = this.level.getBlockState(this.mutable);
            Block block = st.getBlock();

            if (block == Blocks.LAVA || block == Blocks.MAGMA_BLOCK || block == Blocks.FIRE
                    || block == Blocks.SOUL_FIRE || block == Blocks.CAMPFIRE || block == Blocks.SOUL_CAMPFIRE
                    || block == Blocks.CACTUS || block == Blocks.SWEET_BERRY_BUSH
                    || st.getFluidState().is(FluidTags.LAVA)) {
                return GregAStar.HAZARD;
            }
            if (st.getFluidState().is(FluidTags.WATER)) {
                return GregAStar.WATER;
            }
            if (block instanceof DoorBlock door && door.type().canOpenByHand()) {
                return GregAStar.DOOR;
            }
            if (block instanceof FenceGateBlock) {
                return GregAStar.DOOR;
            }
            if (!st.isSolid()) {
                return GregAStar.AIR;
            }
            return GregAStar.SOLID;
        }

        @Override
        public boolean canBreak(int x, int y, int z) {
            long key = GregAStar.pack(x, y, z);
            Boolean cached = this.breakCache.get(key);
            if (cached != null) {
                return cached;
            }
            if (this.failedBreakBlocks.contains(key)) {
                this.breakCache.put(key, false);
                return false;
            }
            BlockPos pos = new BlockPos(x, y, z);
            boolean ok = this.level.hasChunkAt(pos)
                    && this.greg.canBreakNavBlock(pos, this.level.getBlockState(pos));
            this.breakCache.put(key, ok);
            return ok;
        }

        @Override
        public float breakCostMultiplier(int x, int y, int z) {
            this.mutable.set(x, y, z);
            Block b = this.level.getBlockState(this.mutable).getBlock();
            if (b == Blocks.DIRT || b == Blocks.GRASS_BLOCK || b == Blocks.COARSE_DIRT
                    || b == Blocks.GRAVEL || b == Blocks.SAND || b == Blocks.CLAY) {
                return 1.0f;
            }
            if (b == Blocks.DEEPSLATE || b == Blocks.BLACKSTONE || b == Blocks.BASALT) {
                return 2.2f;
            }
            return 1.5f;
        }
    }
}
