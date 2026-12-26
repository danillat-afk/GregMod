package com.danil.gregmod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class TestGregAStar {

    private static int passed = 0;
    private static int failed = 0;

    private static final class MapGrid implements GregAStar.GridView {
        private final Map<Long, Byte> blocks = new HashMap<>();
        private final byte defaultBlock;
        private final Set<Long> unbreakable = new HashSet<>();

        MapGrid(byte defaultBlock) {
            this.defaultBlock = defaultBlock;
        }

        void set(int x, int y, int z, byte type) {
            this.blocks.put(GregAStar.pack(x, y, z), type);
        }

        void setUnbreakable(int x, int y, int z) {
            set(x, y, z, GregAStar.SOLID);
            this.unbreakable.add(GregAStar.pack(x, y, z));
        }

        void fill(int x1, int y1, int z1, int x2, int y2, int z2, byte type) {
            for (int x = x1; x <= x2; x++) {
                for (int y = y1; y <= y2; y++) {
                    for (int z = z1; z <= z2; z++) {
                        set(x, y, z, type);
                    }
                }
            }
        }

        @Override
        public byte getBlock(int x, int y, int z) {
            return this.blocks.getOrDefault(GregAStar.pack(x, y, z), this.defaultBlock);
        }

        @Override
        public boolean canBreak(int x, int y, int z) {
            return getBlock(x, y, z) == GregAStar.SOLID
                    && !this.unbreakable.contains(GregAStar.pack(x, y, z));
        }

        @Override
        public float breakCostMultiplier(int x, int y, int z) {
            return 1.5f;
        }

        @Override
        public boolean isLoaded(int x, int y, int z) {
            return y >= -64 && y <= 320;
        }
    }

    private static void check(String name, boolean condition, String detail) {
        if (condition) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: " + name + " -> " + detail);
        }
    }

    public static void main(String[] args) {
        // 1. Pack / unpack roundtrip including negative coordinates
        long key = GregAStar.pack(-1234, -54, 5678);
        check("pack/unpack X", GregAStar.unpackX(key) == -1234, "got " + GregAStar.unpackX(key));
        check("pack/unpack Y", GregAStar.unpackY(key) == -54, "got " + GregAStar.unpackY(key));
        check("pack/unpack Z", GregAStar.unpackZ(key) == 5678, "got " + GregAStar.unpackZ(key));

        // 2. Flat walk + door
        MapGrid flat = new MapGrid(GregAStar.AIR);
        flat.fill(-5, 0, -5, 15, 0, 5, GregAStar.SOLID);
        flat.set(4, 1, 0, GregAStar.DOOR);
        flat.set(4, 2, 0, GregAStar.DOOR);
        flat.fill(4, 1, -5, 4, 3, -1, GregAStar.SOLID);
        flat.fill(4, 1, 1, 4, 3, 5, GregAStar.SOLID);
        GregAStar.PlanResult doorRes = GregAStar.plan(
                flat, 0, 1, 0, 8, 1, 0,
                new GregAStar.PlanOptions(false, false, 1, 2000, 50_000_000L, false),
                Set.of()
        );
        check("walk through door", doorRes.reachedGoal() && !doorRes.usedBuildOrBreak(),
                "reached=" + doorRes.reachedGoal() + " mod=" + doorRes.usedBuildOrBreak());

        // 3. Parkour over 1-block lava gap
        MapGrid gap = new MapGrid(GregAStar.AIR);
        gap.fill(0, 0, -1, 1, 0, 1, GregAStar.SOLID);
        gap.fill(2, 0, -1, 2, 0, 1, GregAStar.HAZARD);
        gap.fill(3, 0, -1, 6, 0, 1, GregAStar.SOLID);
        GregAStar.PlanResult gapRes = GregAStar.plan(
                gap, 0, 1, 0, 5, 1, 0,
                new GregAStar.PlanOptions(false, false, 1, 2000, 50_000_000L, false),
                Set.of()
        );
        boolean usedParkour = gapRes.steps().stream().anyMatch(s -> s.type() == GregAStar.MoveType.PARKOUR);
        check("parkour over hazard gap", gapRes.reachedGoal() && usedParkour,
                "reached=" + gapRes.reachedGoal() + " parkour=" + usedParkour);

        // 4. Bridge across 3-block gap when allowPlace=true
        MapGrid bridge = new MapGrid(GregAStar.AIR);
        bridge.fill(0, 0, 0, 1, 0, 0, GregAStar.SOLID);
        bridge.fill(5, 0, 0, 7, 0, 0, GregAStar.SOLID);
        GregAStar.PlanResult bridgeNoPlace = GregAStar.plan(
                bridge, 0, 1, 0, 6, 1, 0,
                new GregAStar.PlanOptions(false, false, 1, 1000, 50_000_000L, false),
                Set.of()
        );
        check("cannot cross 3-block gap without place", !bridgeNoPlace.reachedGoal(),
                "unexpectedly reached");
        GregAStar.PlanResult bridgeRes = GregAStar.plan(
                bridge, 0, 1, 0, 6, 1, 0,
                new GregAStar.PlanOptions(true, false, 1, 2000, 50_000_000L, false),
                Set.of()
        );
        boolean usedBridge = bridgeRes.steps().stream().anyMatch(s -> s.type() == GregAStar.MoveType.BRIDGE);
        check("bridge across 3-block gap", bridgeRes.reachedGoal() && usedBridge,
                "reached=" + bridgeRes.reachedGoal() + " bridge=" + usedBridge);

        // 5. Swim up out of water pit
        MapGrid water = new MapGrid(GregAStar.SOLID);
        water.fill(0, 1, 0, 0, 4, 0, GregAStar.WATER);
        water.fill(0, 5, 0, 4, 7, 0, GregAStar.AIR);
        water.set(1, 4, 0, GregAStar.AIR);
        GregAStar.PlanResult swimRes = GregAStar.plan(
                water, 0, 1, 0, 3, 5, 0,
                new GregAStar.PlanOptions(false, false, 1, 2000, 50_000_000L, true),
                Set.of()
        );
        boolean usedSwimUp = swimRes.steps().stream().anyMatch(s -> s.type() == GregAStar.MoveType.SWIM_UP);
        check("swim up out of water", swimRes.reachedGoal() && usedSwimUp,
                "reached=" + swimRes.reachedGoal() + " swimUp=" + usedSwimUp);

        // 6. Pillar up with ceiling break
        MapGrid pillar = new MapGrid(GregAStar.SOLID);
        pillar.fill(0, 1, 0, 0, 2, 0, GregAStar.AIR);
        pillar.fill(0, 4, 0, 2, 6, 0, GregAStar.AIR);
        GregAStar.PlanResult pillarRes = GregAStar.plan(
                pillar, 0, 1, 0, 1, 4, 0,
                new GregAStar.PlanOptions(true, true, 1, 2500, 50_000_000L, true),
                Set.of()
        );
        check("pillar up breaking ceiling", pillarRes.reachedGoal() && pillarRes.usedBuildOrBreak(),
                "reached=" + pillarRes.reachedGoal() + " mod=" + pillarRes.usedBuildOrBreak());

        // 7. Large 35x35 cave map with underground climb (preferClimb=true)
        MapGrid cave = new MapGrid(GregAStar.SOLID);
        cave.fill(0, 1, 0, 34, 4, 34, GregAStar.AIR);
        // Carve natural staircase from (10,1,20) up to upper chamber at (22,12,20)
        for (int i = 1; i < 12; i++) {
            int cx = 10 + i;
            int cy = 1 + i;
            cave.fill(cx, 1, 20, cx, cy - 1, 20, GregAStar.SOLID);
            cave.fill(cx, cy, 20, cx, cy + 2, 20, GregAStar.AIR);
            if (i < 11) {
                cave.set(cx - 1, cy + 2, 20, GregAStar.AIR);
            }
        }
        cave.fill(21, 12, 18, 26, 15, 24, GregAStar.AIR);
        GregAStar.PlanResult cavePass1 = GregAStar.plan(
                cave, 10, 1, 20, 22, 12, 20,
                new GregAStar.PlanOptions(false, false, 1, 4500, 80_000_000L, true),
                Set.of()
        );
        check("35x35 cave climb pass 1", cavePass1.reachedGoal(),
                "reached=" + cavePass1.reachedGoal() + " expanded=" + cavePass1.expandedNodes());

        // 8. Large 35x35 sealed cave with Pass 2 break-step stairs
        MapGrid sealedCave = new MapGrid(GregAStar.SOLID);
        sealedCave.fill(0, 1, 0, 34, 3, 34, GregAStar.AIR);
        sealedCave.fill(0, 10, 0, 34, 13, 34, GregAStar.AIR);
        sealedCave.setUnbreakable(17, 4, 17); // force routing around one unbreakable block
        GregAStar.PlanResult sealedRes = GregAStar.plan(
                sealedCave, 17, 1, 17, 25, 10, 17,
                new GregAStar.PlanOptions(true, true, 2, 6000, 120_000_000L, true),
                Set.of()
        );
        int maxY = sealedRes.steps().stream().mapToInt(GregAStar.Step::y).max().orElse(1);
        check("35x35 sealed cave climb makes progress", sealedRes.reachedGoal() || maxY >= 4,
                "reached=" + sealedRes.reachedGoal() + " maxY=" + maxY + " expanded=" + sealedRes.expandedNodes());

        // 9. isOffPath land vs water
        check("isOffPath land drop -1.8", GregAStar.isOffPath(0.5, 8.2, 0.5, 0, 10, 0, false), "expected true");
        check("isOffPath water drop -1.8", !GregAStar.isOffPath(0.5, 8.2, 0.5, 0, 10, 0, true), "expected false");
        check("isOffPath water drop -2.8", GregAStar.isOffPath(0.5, 7.2, 0.5, 0, 10, 0, true), "expected true");
        check("isOffPath horiz > 3.5", GregAStar.isOffPath(4.5, 10.0, 0.5, 0, 10, 0, false), "expected true");

        // 10. StepProgressTracker: vertical jumping must NOT reset stuck timer
        GregAStar.StepProgressTracker tracker = new GregAStar.StepProgressTracker();
        tracker.onStepStart(0, 0.5, 0.5, 10);
        boolean stuck = false;
        for (int t = 1; t <= 50; t++) {
            int y = (t % 4 < 2) ? 10 : 11; // jumping in place
            if (tracker.tickAndIsStuck(false, GregAStar.MoveType.WALK, false, t, 0.5, 0.5, y)) {
                stuck = true;
                break;
            }
        }
        check("StepProgressTracker detects vertical jump stuck", stuck, "never marked stuck");

        // Breaking pauses tracker
        tracker.reset();
        tracker.onStepStart(0, 0.5, 0.5, 10);
        boolean breakStuck = false;
        for (int t = 1; t <= 100; t++) {
            if (tracker.tickAndIsStuck(true, GregAStar.MoveType.BREAK_STEP, false, t, 0.5, 0.5, 10)) {
                breakStuck = true;
            }
        }
        check("StepProgressTracker pauses while breaking", !breakStuck, "incorrectly stuck while breaking");

        // Water timeout > land timeout (45 -> 95)
        tracker.reset();
        tracker.onStepStart(0, 0.5, 0.5, 10);
        boolean stuckAt60Water = false;
        for (int t = 1; t <= 60; t++) {
            if (tracker.tickAndIsStuck(false, GregAStar.MoveType.SWIM_UP, true, t, 0.5, 0.5, 10)) {
                stuckAt60Water = true;
            }
        }
        check("StepProgressTracker water grace at 60 ticks", !stuckAt60Water, "stuck too early in water");

        // 11. Fence gate detour: prefer walking 4 blocks sideways through gate over pillaring over fence
        MapGrid fence = new MapGrid(GregAStar.AIR);
        fence.fill(-6, 0, -6, 6, 0, 6, GregAStar.SOLID);
        fence.fill(-6, 1, 0, 6, 2, 0, GregAStar.SOLID); // 2-high fence wall
        fence.set(4, 1, 0, GregAStar.DOOR); // gate 4 blocks to the side
        fence.set(4, 2, 0, GregAStar.DOOR);
        GregAStar.PlanResult gateRes = GregAStar.plan(
                fence, 0, 1, -2, 0, 1, 2,
                new GregAStar.PlanOptions(true, false, 1, 2500, 50_000_000L, false),
                Set.of()
        );
        check("fence gate detour avoids pillaring",
                gateRes.reachedGoal() && !gateRes.usedBuildOrBreak(),
                "reached=" + gateRes.reachedGoal() + " mod=" + gateRes.usedBuildOrBreak());

        System.out.println("TestGregAStar: " + passed + " passed, " + failed + " failed.");
        if (failed > 0) {
            System.exit(1);
        }
    }
}
