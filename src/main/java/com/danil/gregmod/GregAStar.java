package com.danil.gregmod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Pure 3D A* pathfinder in Baritone style (no Minecraft imports, unit-testable).
 * Supports WALK, DIAGONAL, ASCEND, DESCEND, PARKOUR, SWIM_UP, BRIDGE, PILLAR_UP, PLACE_ASCEND, and BREAK_STEP (1x3 stairs).
 */
public final class GregAStar {

    public static final byte AIR = 0;
    public static final byte SOLID = 1;
    public static final byte WATER = 2;
    public static final byte HAZARD = 3;
    public static final byte DOOR = 4;

    public interface GridView {
        byte getBlock(int x, int y, int z);
        boolean canBreak(int x, int y, int z);
        float breakCostMultiplier(int x, int y, int z);
        boolean isLoaded(int x, int y, int z);
    }

    public enum MoveType {
        WALK,
        DIAGONAL,
        ASCEND,
        DESCEND,
        PARKOUR,
        SWIM_UP,
        BRIDGE,
        PILLAR_UP,
        PLACE_ASCEND,
        BREAK_STEP
    }

    public record Step(
            int x,
            int y,
            int z,
            MoveType type,
            int[] breakCoords,
            int placeX,
            int placeY,
            int placeZ,
            boolean hasPlace
    ) {
        public boolean modifiesWorld() {
            return hasPlace || (breakCoords != null && breakCoords.length > 0);
        }
    }

    public record PlanOptions(
            boolean allowPlace,
            boolean allowBreak,
            int reachRadius,
            int maxExpandedNodes,
            long maxNanos,
            boolean preferClimb
    ) {}

    public record PlanResult(
            List<Step> steps,
            boolean reachedGoal,
            int expandedNodes,
            boolean usedBuildOrBreak
    ) {}

    private static final int[][] CARDINALS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1}
    };
    private static final int[][] DIAGONALS = {
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };

    private static final double HEURISTIC_WEIGHT = 1.35;
    private static final double CLIMB_HEURISTIC_WEIGHT = 2.8;
    private static final double BREAK_HEURISTIC_WEIGHT = 3.5;
    private static final int[] EMPTY_COORDS = new int[0];

    private static final class Node implements Comparable<Node> {
        final long key;
        final int x, y, z;
        double g;
        double f;
        Node parent;
        MoveType moveType;
        int[] breakCoords;
        int placeX, placeY, placeZ;
        boolean hasPlace;
        boolean closed;

        Node(long key, int x, int y, int z, double g, double f) {
            this.key = key;
            this.x = x;
            this.y = y;
            this.z = z;
            this.g = g;
            this.f = f;
        }

        @Override
        public int compareTo(Node other) {
            return Double.compare(this.f, other.f);
        }
    }

    private GregAStar() {}

    public static long pack(int x, int y, int z) {
        return (((long) x & 0x3FFFFFFL) << 38)
                | (((long) z & 0x3FFFFFFL) << 12)
                | ((long) y & 0xFFFL);
    }

    public static int unpackX(long key) {
        return (int) (key >> 38);
    }

    public static int unpackZ(long key) {
        return (int) ((key << 26) >> 38);
    }

    public static int unpackY(long key) {
        return (int) ((key << 52) >> 52);
    }

    private static boolean isPassable(byte b) {
        return b == AIR || b == WATER || b == DOOR;
    }

    private static boolean isSolidSupport(byte b) {
        return b == SOLID;
    }

    public static double heuristic(int x, int y, int z, int gx, int gy, int gz, boolean preferClimb) {
        double horiz = Math.hypot(gx - x, gz - z);
        if (preferClimb) {
            double dyUp = Math.max(0, gy - y);
            double dyDown = Math.max(0, y - gy);
            return dyUp * 3.5 + dyDown * 2.5 + horiz * 0.65;
        }
        return horiz + Math.abs(gy - y) * 1.35;
    }

    private static boolean isNearAnchor(int x, int y, int z, Set<Long> visitedAnchors, boolean preferClimb) {
        if (visitedAnchors == null || visitedAnchors.isEmpty()) {
            return false;
        }
        for (long anchor : visitedAnchors) {
            int ax = unpackX(anchor);
            int ay = unpackY(anchor);
            int az = unpackZ(anchor);
            // Подъём на 3+ блока выше старого якоря — это реальный прогресс вверх, а не зацикливание
            if (preferClimb && y >= ay + 3) {
                continue;
            }
            long dx = x - ax;
            long dy = y - ay;
            long dz = z - az;
            if (dx * dx + dy * dy + dz * dz < 49L) { // < 7 блоков
                return true;
            }
        }
        return false;
    }

    public static PlanResult plan(
            GridView grid,
            int sx, int sy, int sz,
            int gx, int gy, int gz,
            PlanOptions opts,
            Set<Long> visitedAnchors
    ) {
        long startNano = System.nanoTime();
        long startKey = pack(sx, sy, sz);
        double startH = heuristic(sx, sy, sz, gx, gy, gz, opts.preferClimb());
        double reachSq = (double) opts.reachRadius() * opts.reachRadius();
        double weight = opts.preferClimb()
                ? CLIMB_HEURISTIC_WEIGHT
                : (opts.allowBreak() ? BREAK_HEURISTIC_WEIGHT : HEURISTIC_WEIGHT);

        Map<Long, Node> nodes = new HashMap<>(1024);
        PriorityQueue<Node> open = new PriorityQueue<>(512);

        Node start = new Node(startKey, sx, sy, sz, 0.0, weight * startH);
        nodes.put(startKey, start);
        open.add(start);

        // Выбираем только узлы с РЕАЛЬНЫМ прогрессом к цели (без слепого bestFallbackNode)
        Node bestSoFar = null;
        double bestProgressScore = Double.MAX_VALUE;
        int expanded = 0;

        while (!open.isEmpty() && expanded < opts.maxExpandedNodes()) {
            if ((expanded & 127) == 0 && expanded > 0
                    && System.nanoTime() - startNano > opts.maxNanos()) {
                break;
            }

            Node cur = open.poll();
            if (cur.closed) {
                continue;
            }
            cur.closed = true;
            expanded++;

            long dgx = cur.x - gx;
            long dgy = cur.y - gy;
            long dgz = cur.z - gz;
            if (dgx * dgx + dgy * dgy + dgz * dgz <= reachSq) {
                return buildResult(cur, true, expanded);
            }

            if (cur.parent != null) {
                long dsx = cur.x - sx;
                long dsy = cur.y - sy;
                long dsz = cur.z - sz;
                long startDistSq = dsx * dsx + dsy * dsy + dsz * dsz;
                if (startDistSq >= 4L && !isNearAnchor(cur.x, cur.y, cur.z, visitedAnchors, opts.preferClimb())) {
                    double curH = heuristic(cur.x, cur.y, cur.z, gx, gy, gz, opts.preferClimb());
                    boolean realProgress = opts.preferClimb()
                            ? (cur.y >= sy + 3)
                            : (curH <= startH - 4.0);
                    if (realProgress) {
                        double score = opts.preferClimb()
                                ? curH - Math.max(0, cur.y - sy) * 1.5
                                : curH;
                        if (score < bestProgressScore - 0.1) {
                            bestProgressScore = score;
                            bestSoFar = cur;
                        }
                    }
                }
            }

            expandNode(grid, cur, gx, gy, gz, opts, nodes, open);
        }

        if (bestSoFar != null) {
            return buildResult(bestSoFar, false, expanded);
        }
        return new PlanResult(Collections.emptyList(), false, expanded, false);
    }

    private static PlanResult buildResult(Node end, boolean reached, int expanded) {
        List<Step> steps = new ArrayList<>();
        boolean usedMod = false;
        Node cur = end;
        while (cur.parent != null) {
            Step step = new Step(
                    cur.x, cur.y, cur.z,
                    cur.moveType,
                    cur.breakCoords != null ? cur.breakCoords : EMPTY_COORDS,
                    cur.placeX, cur.placeY, cur.placeZ,
                    cur.hasPlace
            );
            if (step.modifiesWorld()) {
                usedMod = true;
            }
            steps.add(step);
            cur = cur.parent;
        }
        Collections.reverse(steps);
        return new PlanResult(steps, reached, expanded, usedMod);
    }

    private static void expandNode(
            GridView grid,
            Node cur,
            int gx, int gy, int gz,
            PlanOptions opts,
            Map<Long, Node> nodes,
            PriorityQueue<Node> open
    ) {
        int x = cur.x;
        int y = cur.y;
        int z = cur.z;

        byte curFeet = grid.getBlock(x, y, z);
        byte curBelow = grid.getBlock(x, y - 1, z);
        byte curAboveHead = grid.getBlock(x, y + 2, z);
        boolean inWater = (curFeet == WATER);
        boolean onGround = isSolidSupport(curBelow)
                || (cur.hasPlace && cur.placeX == x && cur.placeY == y - 1 && cur.placeZ == z);

        // 1. Всплытие в воде / водопаде
        if (inWater) {
            byte upFeet = grid.getBlock(x, y + 1, z);
            if (isPassable(upFeet) && isPassable(curAboveHead) && grid.isLoaded(x, y + 1, z)) {
                relax(nodes, open, cur, x, y + 1, z, 2.4, gx, gy, gz, opts.preferClimb(), opts.allowBreak(),
                        MoveType.SWIM_UP, null, 0, 0, 0, false);
            }
        }

        // 2. Кардинальные направления: WALK, ASCEND, DESCEND, PARKOUR, SWIM_UP выход, BRIDGE, PLACE_ASCEND, BREAK_STEP
        for (int[] d : CARDINALS) {
            int dx = d[0];
            int dz = d[1];
            int nx = x + dx;
            int nz = z + dz;
            if (!grid.isLoaded(nx, y, nz)) {
                continue;
            }

            byte nFeet = grid.getBlock(nx, y, nz);
            byte nHead = grid.getBlock(nx, y + 1, nz);
            byte nBelow = grid.getBlock(nx, y - 1, nz);

            // 2a. WALK (dy = 0)
            if (isPassable(nFeet) && isPassable(nHead)
                    && (isSolidSupport(nBelow) || nBelow == WATER || nFeet == WATER)) {
                double cost = 1.0;
                if (nFeet == WATER || nBelow == WATER) cost += 1.2;
                if (nFeet == DOOR || nHead == DOOR) cost += 0.3;
                relax(nodes, open, cur, nx, y, nz, cost, gx, gy, gz, opts.preferClimb(), opts.allowBreak(),
                        MoveType.WALK, null, 0, 0, 0, false);
            }

            // 2b. ASCEND (dy = +1) или выход из воды на уступ
            byte nAboveHead = grid.getBlock(nx, y + 2, nz);
            if ((onGround || inWater) && isSolidSupport(nFeet)
                    && isPassable(nHead) && isPassable(nAboveHead)
                    && isPassable(curAboveHead)) {
                double cost = inWater ? 2.2 : 1.5;
                if (nHead == DOOR || nAboveHead == DOOR) cost += 0.3;
                relax(nodes, open, cur, nx, y + 1, nz, cost, gx, gy, gz, opts.preferClimb(), opts.allowBreak(),
                        inWater ? MoveType.SWIM_UP : MoveType.ASCEND, null, 0, 0, 0, false);
            }

            // 2c. DESCEND (dy = -1..-3)
            if (isPassable(nFeet) && isPassable(nHead) && nBelow != SOLID && nBelow != HAZARD) {
                if (isPassable(nBelow)) {
                    for (int drop = 1; drop <= 3; drop++) {
                        int ty = y - drop;
                        byte landingFeet = grid.getBlock(nx, ty, nz);
                        byte landingBelow = grid.getBlock(nx, ty - 1, nz);
                        if (!isPassable(landingFeet)) {
                            break;
                        }
                        if (isSolidSupport(landingBelow) || landingFeet == WATER) {
                            double cost = switch (drop) {
                                case 1 -> 1.3;
                                case 2 -> 1.8;
                                default -> 2.6;
                            };
                            if (landingFeet == WATER) cost += 0.7;
                            relax(nodes, open, cur, nx, ty, nz, cost, gx, gy, gz, opts.preferClimb(), opts.allowBreak(),
                                    MoveType.DESCEND, null, 0, 0, 0, false);
                            break;
                        }
                        if (landingBelow == HAZARD) {
                            break;
                        }
                    }
                }
            }

            // 2d. PARKOUR (прыжок через провал шириной 1 блок на dy = 0 или dy = +1)
            if (onGround && isPassable(curAboveHead)
                    && isPassable(nFeet) && isPassable(nHead) && isPassable(nAboveHead)
                    && !isSolidSupport(nBelow)) {
                int lx = x + dx * 2;
                int lz = z + dz * 2;
                if (grid.isLoaded(lx, y, lz)) {
                    byte lBelow = grid.getBlock(lx, y - 1, lz);
                    byte lFeet = grid.getBlock(lx, y, lz);
                    byte lHead = grid.getBlock(lx, y + 1, lz);
                    if (isSolidSupport(lBelow) && isPassable(lFeet) && isPassable(lHead)) {
                        relax(nodes, open, cur, lx, y, lz, 2.8, gx, gy, gz, opts.preferClimb(), opts.allowBreak(),
                                MoveType.PARKOUR, null, 0, 0, 0, false);
                    } else if (isSolidSupport(lFeet) && isPassable(lHead)
                            && isPassable(grid.getBlock(lx, y + 2, lz))) {
                        relax(nodes, open, cur, lx, y + 1, lz, 3.2, gx, gy, gz, opts.preferClimb(), opts.allowBreak(),
                                MoveType.PARKOUR, null, 0, 0, 0, false);
                    }
                }
            }

            // 2e. BRIDGE (поставить 1 блок под ноги над воздухом/водой)
            if (opts.allowPlace() && onGround
                    && isPassable(nFeet) && isPassable(nHead)
                    && (nBelow == AIR || nBelow == WATER)) {
                double bridgeCost = opts.preferClimb() ? 6.0 : 11.0;
                relax(nodes, open, cur, nx, y, nz, bridgeCost, gx, gy, gz, opts.preferClimb(), opts.allowBreak(),
                        MoveType.BRIDGE, null, nx, y - 1, nz, true);
            }

            // 2e2. PLACE_ASCEND (открытая лестница вверх посреди пещерного зала)
            if (opts.allowPlace() && onGround
                    && isPassable(curAboveHead)
                    && (nFeet == AIR || nFeet == WATER)
                    && isPassable(nHead) && isPassable(nAboveHead)) {
                double ascendPlaceCost = opts.preferClimb() ? 7.0 : 14.0;
                relax(nodes, open, cur, nx, y + 1, nz, ascendPlaceCost, gx, gy, gz, opts.preferClimb(), opts.allowBreak(),
                        MoveType.PLACE_ASCEND, null, nx, y, nz, true);
            }

            // 2f. BREAK_STEP (пролом горизонтально / лестница 1x3 вверх / спуск)
            if (opts.allowBreak()) {
                // Горизонтальный проход (нужна твёрдая опора под ногами цели)
                if (isSolidSupport(nBelow) && (nFeet == SOLID || nHead == SOLID)) {
                    tryBreakStep(grid, nodes, open, cur, nx, y, nz, gx, gy, gz, opts.preferClimb(),
                            1.5, 5.5,
                            nFeet == SOLID ? new int[]{nx, y, nz} : null,
                            nHead == SOLID ? new int[]{nx, y + 1, nz} : null,
                            null);
                }
                // Лестница 1x3 вверх (dy = +1): пробиваем (x,y+2,z), (nx,y+1,nz), (nx,y+2,nz)
                if (isSolidSupport(nFeet)
                        && (curAboveHead == SOLID || nHead == SOLID || nAboveHead == SOLID)) {
                    tryBreakStep(grid, nodes, open, cur, nx, y + 1, nz, gx, gy, gz, opts.preferClimb(),
                            2.0, 5.5,
                            curAboveHead == SOLID ? new int[]{x, y + 2, z} : null,
                            nHead == SOLID ? new int[]{nx, y + 1, nz} : null,
                            nAboveHead == SOLID ? new int[]{nx, y + 2, nz} : null);
                }
                // Спуск с проломом (dy = -1)
                if (isSolidSupport(grid.getBlock(nx, y - 2, nz))
                        && nBelow != HAZARD
                        && (nHead == SOLID || nFeet == SOLID || nBelow == SOLID)) {
                    tryBreakStep(grid, nodes, open, cur, nx, y - 1, nz, gx, gy, gz, opts.preferClimb(),
                            2.0, 5.5,
                            nHead == SOLID ? new int[]{nx, y + 1, nz} : null,
                            nFeet == SOLID ? new int[]{nx, y, nz} : null,
                            nBelow == SOLID ? new int[]{nx, y - 1, nz} : null);
                }
            }
        }

        // 3. DIAGONAL (без срезания углов через стены или опасности)
        for (int[] d : DIAGONALS) {
            int dx = d[0];
            int dz = d[1];
            int nx = x + dx;
            int nz = z + dz;
            if (!grid.isLoaded(nx, y, nz)) continue;

            byte nFeet = grid.getBlock(nx, y, nz);
            byte nHead = grid.getBlock(nx, y + 1, nz);
            byte nBelow = grid.getBlock(nx, y - 1, nz);
            if (!isPassable(nFeet) || !isPassable(nHead)) continue;
            if (!isSolidSupport(nBelow) && nBelow != WATER && nFeet != WATER) continue;

            byte s1Feet = grid.getBlock(x + dx, y, z);
            byte s1Head = grid.getBlock(x + dx, y + 1, z);
            byte s2Feet = grid.getBlock(x, y, z + dz);
            byte s2Head = grid.getBlock(x, y + 1, z + dz);
            if (!isPassable(s1Feet) || !isPassable(s1Head)
                    || !isPassable(s2Feet) || !isPassable(s2Head)) {
                continue;
            }
            if (s1Feet == DOOR || s2Feet == DOOR) {
                continue;
            }

            double cost = 1.42;
            if (nFeet == WATER || nBelow == WATER) cost += 1.2;
            if (nFeet == DOOR || nHead == DOOR) cost += 0.6;
            relax(nodes, open, cur, nx, y, nz, cost, gx, gy, gz, opts.preferClimb(), opts.allowBreak(),
                    MoveType.DIAGONAL, null, 0, 0, 0, false);
        }

        // 4. PILLAR_UP (обычный столб вверх + столб с пробитием природного потолка y+2)
        if (opts.allowPlace() && onGround && curFeet == AIR
                && grid.getBlock(x, y + 1, z) == AIR
                && grid.isLoaded(x, y + 1, z)) {
            double pillarBaseCost = opts.preferClimb() ? 7.0 : 16.0;
            if (curAboveHead == AIR) {
                relax(nodes, open, cur, x, y + 1, z, pillarBaseCost, gx, gy, gz, opts.preferClimb(), opts.allowBreak(),
                        MoveType.PILLAR_UP, null, x, y, z, true);
            } else if (opts.allowBreak() && curAboveHead == SOLID && grid.canBreak(x, y + 2, z)) {
                double breakCost = 5.5 * Math.max(0.5, grid.breakCostMultiplier(x, y + 2, z));
                relax(nodes, open, cur, x, y + 1, z, pillarBaseCost + breakCost, gx, gy, gz, opts.preferClimb(), true,
                        MoveType.PILLAR_UP, new int[]{x, y + 2, z}, x, y, z, true);
            }
        }
    }

    private static void tryBreakStep(
            GridView grid,
            Map<Long, Node> nodes,
            PriorityQueue<Node> open,
            Node cur,
            int tx, int ty, int tz,
            int gx, int gy, int gz,
            boolean preferClimb,
            double baseCost,
            double perBlockBase,
            int[] c1, int[] c2, int[] c3
    ) {
        int count = 0;
        double breakCost = 0.0;
        int[][] arr = {c1, c2, c3};
        for (int[] c : arr) {
            if (c == null) continue;
            byte b = grid.getBlock(c[0], c[1], c[2]);
            if (b != SOLID) return;
            if (!grid.canBreak(c[0], c[1], c[2])) return;
            breakCost += perBlockBase * Math.max(0.5, grid.breakCostMultiplier(c[0], c[1], c[2]));
            count++;
        }
        if (count == 0) {
            return;
        }
        int[] packed = new int[count * 3];
        int idx = 0;
        for (int[] c : arr) {
            if (c == null) continue;
            packed[idx++] = c[0];
            packed[idx++] = c[1];
            packed[idx++] = c[2];
        }
        relax(nodes, open, cur, tx, ty, tz, baseCost + breakCost, gx, gy, gz, preferClimb, true,
                MoveType.BREAK_STEP, packed, 0, 0, 0, false);
    }

    private static void relax(
            Map<Long, Node> nodes,
            PriorityQueue<Node> open,
            Node cur,
            int nx, int ny, int nz,
            double stepCost,
            int gx, int gy, int gz,
            boolean preferClimb,
            boolean allowBreak,
            MoveType type,
            int[] breakCoords,
            int placeX, int placeY, int placeZ, boolean hasPlace
    ) {
        long nKey = pack(nx, ny, nz);
        Node existing = nodes.get(nKey);
        if (existing != null && existing.closed) {
            return;
        }
        double newG = cur.g + stepCost;
        if (existing == null || newG < existing.g) {
            double h = heuristic(nx, ny, nz, gx, gy, gz, preferClimb);
            double weight = preferClimb
                    ? CLIMB_HEURISTIC_WEIGHT
                    : (allowBreak ? BREAK_HEURISTIC_WEIGHT : HEURISTIC_WEIGHT);
            double newF = newG + weight * h;
            Node node = new Node(nKey, nx, ny, nz, newG, newF);
            node.parent = cur;
            node.moveType = type;
            node.breakCoords = breakCoords;
            node.placeX = placeX;
            node.placeY = placeY;
            node.placeZ = placeZ;
            node.hasPlace = hasPlace;
            if (existing != null) {
                existing.closed = true;
            }
            nodes.put(nKey, node);
            open.add(node);
        }
    }

    /**
     * Checks whether Greg has fallen off the active path step (e.g. off a bridge or into a pit)
     * or drifted horizontally too far from it.
     */
    public static boolean isOffPath(double gregX, double gregY, double gregZ, int stepX, int stepY, int stepZ) {
        return isOffPath(gregX, gregY, gregZ, stepX, stepY, stepZ, false);
    }

    public static boolean isOffPath(
            double gregX,
            double gregY,
            double gregZ,
            int stepX,
            int stepY,
            int stepZ,
            boolean inWater
    ) {
        double maxDrop = inWater ? 2.6 : 1.6;
        if (gregY < stepY - maxDrop) {
            return true;
        }
        double horizDist = Math.hypot((stepX + 0.5) - gregX, (stepZ + 0.5) - gregZ);
        return horizDist > 3.5;
    }

    /**
     * Tracks progress on the current step WITHOUT letting vertical in-place jumps reset stuck timers.
     */
    public static final class StepProgressTracker {
        private int stepElapsedTicks = 0;
        private int horizStuckTicks = 0;
        private double lastHorizX = 0.0;
        private double lastHorizZ = 0.0;
        private int lastCheckTick = 0;
        private int pillarStartY = 0;
        private boolean initialized = false;

        public void reset() {
            this.stepElapsedTicks = 0;
            this.horizStuckTicks = 0;
            this.lastHorizX = 0.0;
            this.lastHorizZ = 0.0;
            this.lastCheckTick = 0;
            this.pillarStartY = 0;
            this.initialized = false;
        }

        public void onStepStart(int tickCount, double x, double z, int blockY) {
            this.stepElapsedTicks = 0;
            this.horizStuckTicks = 0;
            this.lastHorizX = x;
            this.lastHorizZ = z;
            this.lastCheckTick = tickCount;
            this.pillarStartY = blockY;
            this.initialized = true;
        }

        public int getStepElapsedTicks() {
            return this.stepElapsedTicks;
        }

        public int getHorizStuckTicks() {
            return this.horizStuckTicks;
        }

        public boolean isStalling() {
            return this.stepElapsedTicks > 25;
        }

        public boolean tickAndIsStuck(boolean isBreaking, MoveType moveType, int tickCount, double x, double z, int blockY) {
            return tickAndIsStuck(isBreaking, moveType, false, tickCount, x, z, blockY);
        }

        public boolean tickAndIsStuck(
                boolean isBreaking,
                MoveType moveType,
                boolean inWater,
                int tickCount,
                double x,
                double z,
                int blockY
        ) {
            if (isBreaking) {
                return false;
            }
            if (!this.initialized) {
                onStepStart(tickCount, x, z, blockY);
            }
            this.stepElapsedTicks++;
            boolean waterStep = inWater || moveType == MoveType.SWIM_UP;
            int maxElapsed = waterStep ? 95 : (moveType == MoveType.PILLAR_UP ? 35 : 45);
            if (this.stepElapsedTicks > maxElapsed) {
                return true;
            }
            if (tickCount - this.lastCheckTick >= 10) {
                if (moveType == MoveType.PILLAR_UP) {
                    if (blockY <= this.pillarStartY) {
                        this.horizStuckTicks += 10;
                    } else {
                        this.horizStuckTicks = 0;
                        this.pillarStartY = blockY;
                    }
                } else {
                    double dx = x - this.lastHorizX;
                    double dz = z - this.lastHorizZ;
                    if (dx * dx + dz * dz < 0.04) {
                        this.horizStuckTicks += 10;
                    } else {
                        this.horizStuckTicks = 0;
                    }
                }
                this.lastHorizX = x;
                this.lastHorizZ = z;
                this.lastCheckTick = tickCount;
            }
            int maxHorizStuck = waterStep ? 80 : 40;
            return this.horizStuckTicks >= maxHorizStuck;
        }
    }
}
