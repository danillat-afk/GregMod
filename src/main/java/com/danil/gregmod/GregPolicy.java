package com.danil.gregmod;

import java.util.ArrayDeque;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

// Pure decisions, independent of Fabric and the HTTP client.
final class GregPolicy {
    private static final Pattern BIRCH = Pattern.compile("(?U)\\bберез(?:а|у|ы|е|ой|ок|ку|ка|ов\\p{L}*)?\\b");
    private static final Pattern DARK_OAK = Pattern.compile("(?U)\\bтемн\\p{L}*\\s+дуб\\p{L}*\\b");
    private static final Pattern OAK = Pattern.compile("(?U)\\bдуб(?:а|у|ом|е|ы|ов|ами|ах|ов\\p{L}*)?\\b");
    private static final Pattern SPRUCE = Pattern.compile("(?U)\\b(?:ел(?:ь|и|ью|е|ей|очк\\p{L}*)|елов\\p{L}*|хвой\\p{L}*)\\b");
    private static final Pattern JUNGLE = Pattern.compile("(?U)\\bтропическ\\p{L}*\\b");
    private static final Pattern ACACIA = Pattern.compile("(?U)\\bакаци\\p{L}*\\b");
    private static final Pattern MANGROVE = Pattern.compile("(?U)\\bмангров\\p{L}*\\b");
    private static final Pattern CHERRY = Pattern.compile("(?U)\\bвишн\\p{L}*\\b");
    private static final Pattern THIRD_PERSON_SUBJECT = Pattern.compile(
            "^(?:он|она|они|друг|житель|сосед|игрок|крипер|зомби|скелет) .*");
    private static final Pattern ADDRESSED_TO_GREG = Pattern.compile(
            "(?U).*\\b(?:ты|давай|пойдем|пошли|иди)\\b.*");

    static String wood(String text) {
        String s = clean(text);
        if (s.isEmpty()) return null;
        String matched = null;
        int count = 0;

        if (BIRCH.matcher(s).find()) { matched = "birch"; count++; }
        String withoutDarkOak = DARK_OAK.matcher(s).replaceAll(" ");
        if (!withoutDarkOak.equals(s)) { matched = "dark_oak"; count++; }
        if (OAK.matcher(withoutDarkOak).find()) { matched = "oak"; count++; }
        if (SPRUCE.matcher(s).find()) { matched = "spruce"; count++; }
        if (JUNGLE.matcher(s).find()) { matched = "jungle"; count++; }
        if (ACACIA.matcher(s).find()) { matched = "acacia"; count++; }
        if (MANGROVE.matcher(s).find()) { matched = "mangrove"; count++; }
        if (CHERRY.matcher(s).find()) { matched = "cherry"; count++; }

        // Mixed species request (e.g. "наруби дуба и берёзы") -> fall back to any logs
        return count == 1 ? matched : null;
    }

    static String clean(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replace('ё', 'е')
                .replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    static String repeatKey(GregCommandParser.ParsedCommand cmd, String raw) {
        return cmd.action().name() + ":" + switch (cmd.action()) {
            case UNKNOWN, CHAT_QUESTION -> clean(raw);
            default -> cmd.textA() == null ? "" : cmd.textA();
        };
    }

    static boolean repeatTask(String raw) {
        return Set.of("повтори задачу", "повтори задание", "сделай то же самое", "повтори работу")
                .contains(clean(raw).replaceFirst("^(грег|грэг|грг) ", ""));
    }

    static boolean advice(String raw) {
        String s = clean(raw).replaceFirst("^(грег|грэг|грг) ", "");
        if (s.matches("^(почему ты злой|почему злишься|почему обиделся)( .*|$)")) {
            return false;
        }
        return s.matches("^(составь план|продумай план|набросай план|придумай план|посоветуй|объясни|расскажи как|подскажи как|как лучше|как правильно|как быстрее|почему|зачем)( .*|$)");
    }

    static boolean isThirdPersonStatement(String raw) {
        String s = clean(raw).replaceFirst("^(грег|грэг|грг) ", "");
        return THIRD_PERSON_SUBJECT.matcher(s).matches()
                && !ADDRESSED_TO_GREG.matcher(s).matches();
    }

    static boolean needsCloud(String raw) {
        String s = clean(raw).replaceFirst("^(грег|грэг|грг) ", "");
        if (s.isEmpty() || Set.of("как сам", "как ты", "что там", "ты тут", "ты здесь", "слышишь",
                "ну да", "все ясно", "я понял", "да ладно", "все понятно", "ну ок", "нормально").contains(s)) {
            return false;
        }
        return s.contains(" ") || raw.contains("?") ||
                s.matches("(почему|объясни|посоветуй|помоги|спланируй|расскажи|подскажи|предложи|поговорим)");
    }

    static boolean rest(boolean working, boolean fighting, boolean burning, boolean injured, long remaining) {
        return working && !fighting && !burning && injured && remaining > 0;
    }

    static final class Budget {
        private final ArrayDeque<Long> times = new ArrayDeque<>();
        private String previous = "";
        private long last;

        synchronized boolean take(String text, long now, int limit) {
            while (!times.isEmpty() && now - times.peekFirst() >= 60000) times.removeFirst();
            String key = clean(text);
            if (times.size() >= limit || (key.equals(previous) && now - last < 15000)) return false;
            times.addLast(now);
            previous = key;
            last = now;
            return true;
        }
    }

    /**
     * Monotonic per-UUID generation tracker so clearing state on player disconnect
     * can never allow a stale HTTP response from an earlier session to match after reconnect.
     */
    static final class GenerationTracker {
        private final AtomicLong global = new AtomicLong(0L);
        private final ConcurrentHashMap<UUID, Long> current = new ConcurrentHashMap<>();

        long next(UUID playerId) {
            if (playerId == null) return 0L;
            long gen = global.incrementAndGet();
            current.put(playerId, gen);
            return gen;
        }

        long current(UUID playerId) {
            if (playerId == null) return 0L;
            return current.getOrDefault(playerId, 0L);
        }

        void clear(UUID playerId) {
            if (playerId == null) return;
            current.remove(playerId);
        }
    }

    enum HttpAction {
        OK,
        RATE_LIMITED,
        FALLBACK
    }

    record HttpOutcome(HttpAction action, long backoffUntilMs) {}

    static HttpOutcome classifyHttp(int statusCode, Throwable error, long nowMs, long backoffMs) {
        if (error != null) {
            return new HttpOutcome(HttpAction.FALLBACK, 0L);
        }
        if (statusCode == 429) {
            return new HttpOutcome(HttpAction.RATE_LIMITED, nowMs + Math.max(0L, backoffMs));
        }
        if (statusCode != 200) {
            return new HttpOutcome(HttpAction.FALLBACK, 0L);
        }
        return new HttpOutcome(HttpAction.OK, 0L);
    }
}
