import com.danil.gregmod.voice.GregVoiceQuotaTracker;

public class TestGregVoiceQuota {
    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean cond) {
        if (cond) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: " + name);
        }
    }

    public static void main(String[] args) {
        GregVoiceQuotaTracker t = new GregVoiceQuotaTracker();
        long base = 1_000_000L;

        // 1. Initial state -> -1 (no data)
        check("initial hasData is false", !t.hasData());
        check("initial remaining is -1", t.getRemainingPercent(base, 65000) == -1);

        // 2. Ignores zero/negative promptTokens
        t.recordUsage(base, 0, 50, 50);
        t.recordUsage(base, -1, 50, 50);
        check("ignores non-positive promptTokens", !t.hasData() && t.getRemainingPercent(base, 65000) == -1);

        // 3. Normal usage calculation
        t.recordUsage(base, 6500, 100, 6600);
        check("hasData true after usage", t.hasData());
        check("used is 6500", t.getUsedInLastMinute(base + 100) == 6500);
        check("remaining is 90%", t.getRemainingPercent(base + 100, 65000) == 90);

        // 4. Deduplicates identical consecutive packet within 1500 ms
        t.recordUsage(base + 500, 6500, 100, 6600);
        check("dedupe prevents double count within 1500ms", t.getUsedInLastMinute(base + 600) == 6500);
        check("dedupe keeps 90%", t.getRemainingPercent(base + 600, 65000) == 90);

        // 5. Same numbers after 1500 ms ARE counted (legitimate repeat turn)
        t.recordUsage(base + 2000, 6500, 100, 6600);
        check("counts same usage after 1500ms", t.getUsedInLastMinute(base + 2100) == 13000);
        check("remaining is 80%", t.getRemainingPercent(base + 2100, 65000) == 80);

        // 6. Clamps at 0% when over limit
        t.recordUsage(base + 5000, 60000, 200, 60200);
        check("clamps to 0% when exceeded", t.getRemainingPercent(base + 5100, 65000) == 0);

        // 7. Rolling 60-second recovery
        check("after 60s from first sample, first expires (66500 left -> 0%)",
                t.getRemainingPercent(base + 60_000L, 65000) == 0);
        check("after 62s from base, second also expires (60000 left -> 8%)",
                t.getRemainingPercent(base + 62_000L, 65000) == 8);
        check("after 65s from base, all expire -> 100%",
                t.getRemainingPercent(base + 65_000L, 65000) == 100);
        check("still hasData after expiry so shows 100% not dash",
                t.hasData() && t.getUsedInLastMinute(base + 65_000L) == 0);

        // 8. Invalid limit returns -1
        check("invalid limit <= 0 returns -1", t.getRemainingPercent(base + 65_000L, 0) == -1);

        System.out.println("TestGregVoiceQuota: " + passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }
}
