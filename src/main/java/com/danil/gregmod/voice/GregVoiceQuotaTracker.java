package com.danil.gregmod.voice;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Pure Java rolling 60-second input-token quota tracker based on Gemini Live usageMetadata.
 * Thread-safe, zero Minecraft/SVC dependencies, makes zero extra API calls.
 */
public final class GregVoiceQuotaTracker {

    public static final long WINDOW_MS = 60_000L;
    private static final long DEDUPE_WINDOW_MS = 1_500L;

    private record Sample(long timestampMs, int inputTokens) {}

    private final Deque<Sample> samples = new ArrayDeque<>();
    private boolean hasData = false;
    private long lastRecordMs = -1L;
    private int lastPromptTokens = -1;
    private int lastResponseTokens = -1;
    private int lastTotalTokens = -1;

    public synchronized void recordUsage(long nowMs, int promptTokens, int responseTokens, int totalTokens) {
        if (promptTokens <= 0) {
            return;
        }
        if (hasData
                && lastRecordMs >= 0
                && (nowMs - lastRecordMs) >= 0
                && (nowMs - lastRecordMs) <= DEDUPE_WINDOW_MS
                && promptTokens == lastPromptTokens
                && responseTokens == lastResponseTokens
                && totalTokens == lastTotalTokens) {
            return;
        }
        hasData = true;
        lastRecordMs = nowMs;
        lastPromptTokens = promptTokens;
        lastResponseTokens = responseTokens;
        lastTotalTokens = totalTokens;
        evictOldLocked(nowMs);
        samples.addLast(new Sample(nowMs, promptTokens));
    }

    /**
     * Returns approximate remaining percentage (0..100), or -1 if no usage data has been recorded yet
     * or if limitPerMinute <= 0.
     */
    public synchronized int getRemainingPercent(long nowMs, int limitPerMinute) {
        if (!hasData || limitPerMinute <= 0) {
            return -1;
        }
        int used = getUsedInLastMinuteLocked(nowMs);
        long remaining = Math.max(0L, (long) limitPerMinute - used);
        int pct = (int) Math.round(remaining * 100.0 / limitPerMinute);
        if (pct < 0) return 0;
        if (pct > 100) return 100;
        return pct;
    }

    public synchronized boolean hasData() {
        return hasData;
    }

    public synchronized int getUsedInLastMinute(long nowMs) {
        return getUsedInLastMinuteLocked(nowMs);
    }

    private int getUsedInLastMinuteLocked(long nowMs) {
        evictOldLocked(nowMs);
        long sum = 0L;
        for (Sample s : samples) {
            sum += s.inputTokens();
        }
        return sum > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
    }

    private void evictOldLocked(long nowMs) {
        while (!samples.isEmpty() && (nowMs - samples.peekFirst().timestampMs()) >= WINDOW_MS) {
            samples.pollFirst();
        }
    }
}
