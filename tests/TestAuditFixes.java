package com.danil.gregmod;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

public class TestAuditFixes {

    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean cond, String detail) {
        if (cond) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: " + name + " -> " + detail);
        }
    }

    public static void main(String[] args) throws Exception {
        // 1. Wood species detection & mixed order handling
        check("wood birch", "birch".equals(GregPolicy.wood("наруби берёзы")), "got " + GregPolicy.wood("наруби берёзы"));
        check("wood oak", "oak".equals(GregPolicy.wood("сруби дуба")), "got " + GregPolicy.wood("сруби дуба"));
        check("wood dark_oak", "dark_oak".equals(GregPolicy.wood("добудь тёмного дуба")), "got " + GregPolicy.wood("добудь тёмного дуба"));
        check("wood spruce", "spruce".equals(GregPolicy.wood("принеси еловых брёвен")), "got " + GregPolicy.wood("принеси еловых брёвен"));
        check("wood jungle", "jungle".equals(GregPolicy.wood("наруби тропического дерева")), "got " + GregPolicy.wood("наруби тропического дерева"));
        check("wood acacia", "acacia".equals(GregPolicy.wood("заготовь акации")), "got " + GregPolicy.wood("заготовь акации"));
        check("wood mangrove", "mangrove".equals(GregPolicy.wood("принеси мангровых брёвен")), "got " + GregPolicy.wood("принеси мангровых брёвен"));
        check("wood cherry", "cherry".equals(GregPolicy.wood("добудь вишнёвых брёвен")), "got " + GregPolicy.wood("добудь вишнёвых брёвен"));
        check("wood mixed returns null", GregPolicy.wood("наруби дуба и берёзы") == null, "expected null");
        check("wood mixed dark_oak and oak", GregPolicy.wood("наруби тёмного дуба и дуба") == null, "expected null");
        check("parser wood dark_oak",
                GregCommandParser.parse("добудь 16 темного дуба").action() == GregCommandParser.Action.CHOP_WOOD
                        && "dark_oak".equals(GregCommandParser.parse("добудь 16 темного дуба").textA()),
                "got " + GregCommandParser.parse("добудь 16 темного дуба"));

        // 2. Expanded advice without breaking CHAT_WHY_ANGRY
        check("advice набросай план",
                GregCommandParser.parse("набросай план защиты базы").action() == GregCommandParser.Action.CHAT_QUESTION,
                "got " + GregCommandParser.parse("набросай план защиты базы"));
        check("advice как быстрее",
                GregCommandParser.parse("как быстрее добыть железо?").action() == GregCommandParser.Action.CHAT_QUESTION,
                "got " + GregCommandParser.parse("как быстрее добыть железо?"));
        check("advice расскажи как",
                GregCommandParser.parse("расскажи как построить ферму").action() == GregCommandParser.Action.CHAT_QUESTION,
                "got " + GregCommandParser.parse("расскажи как построить ферму"));
        check("CHAT_WHY_ANGRY preserved",
                GregCommandParser.parse("почему ты злой").action() == GregCommandParser.Action.CHAT_WHY_ANGRY,
                "got " + GregCommandParser.parse("почему ты злой"));

        // 3. Third-person descriptive statements do not trigger commands
        check("3rd person chop",
                GregCommandParser.parse("он рубит дерево").action() == GregCommandParser.Action.UNKNOWN,
                "got " + GregCommandParser.parse("он рубит дерево"));
        check("3rd person mine",
                GregCommandParser.parse("друг пошел в шахту").action() == GregCommandParser.Action.UNKNOWN,
                "got " + GregCommandParser.parse("друг пошел в шахту"));
        check("3rd person build",
                GregCommandParser.parse("житель строит дом").action() == GregCommandParser.Action.UNKNOWN,
                "got " + GregCommandParser.parse("житель строит дом"));

        // 4. GenerationTracker monotonic safety across disconnect & reconnect
        GregPolicy.GenerationTracker tracker = new GregPolicy.GenerationTracker();
        UUID player = UUID.randomUUID();
        long g1 = tracker.next(player);
        check("gen1 positive", g1 >= 1, "g1=" + g1);
        check("gen1 current matches", tracker.current(player) == g1, "current=" + tracker.current(player));
        tracker.clear(player);
        check("cleared current is 0", tracker.current(player) == 0L, "current=" + tracker.current(player));
        long g2 = tracker.next(player);
        check("reconnect gen strictly greater than g1", g2 > g1, "g1=" + g1 + " g2=" + g2);

        // 5. Local HttpServer stub tests (0 real Gemini calls)
        runHttpStubTests(tracker, player);

        System.out.println("TestAuditFixes: " + passed + " passed, " + failed + " failed.");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void runHttpStubTests(GregPolicy.GenerationTracker tracker, UUID player) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        String baseUrl = "http://127.0.0.1:" + port;

        server.createContext("/ok", ex -> sendText(ex, 200, "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"ок\"}]}}]}"));
        server.createContext("/429", ex -> sendText(ex, 429, "{\"error\":\"rate limit\"}"));
        server.createContext("/500", ex -> sendText(ex, 500, "{\"error\":\"server error\"}"));
        server.createContext("/slow", ex -> {
            try {
                Thread.sleep(600);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            sendText(ex, 200, "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"поздно\"}]}}]}");
        });
        server.start();

        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        try {
            // 200 OK matching generation
            long genOk = tracker.next(player);
            HttpResponse<String> rOk = client.send(
                    HttpRequest.newBuilder().uri(URI.create(baseUrl + "/ok")).timeout(Duration.ofSeconds(2)).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
            );
            GregPolicy.HttpOutcome oOk = GregPolicy.classifyHttp(rOk.statusCode(), null, 1000L, 30_000L);
            check("stub 200 OK", oOk.action() == GregPolicy.HttpAction.OK && tracker.current(player) == genOk,
                    "outcome=" + oOk);

            // 429 backoff
            HttpResponse<String> r429 = client.send(
                    HttpRequest.newBuilder().uri(URI.create(baseUrl + "/429")).timeout(Duration.ofSeconds(2)).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
            );
            GregPolicy.HttpOutcome o429 = GregPolicy.classifyHttp(r429.statusCode(), null, 1000L, 30_000L);
            check("stub 429 triggers 30s backoff",
                    o429.action() == GregPolicy.HttpAction.RATE_LIMITED && o429.backoffUntilMs() == 31_000L,
                    "outcome=" + o429);

            // 500 fallback
            HttpResponse<String> r500 = client.send(
                    HttpRequest.newBuilder().uri(URI.create(baseUrl + "/500")).timeout(Duration.ofSeconds(2)).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
            );
            GregPolicy.HttpOutcome o500 = GregPolicy.classifyHttp(r500.statusCode(), null, 1000L, 30_000L);
            check("stub 500 fallback", o500.action() == GregPolicy.HttpAction.FALLBACK, "outcome=" + o500);

            // Timeout fallback
            Throwable timeoutErr = null;
            try {
                client.send(
                        HttpRequest.newBuilder().uri(URI.create(baseUrl + "/slow")).timeout(Duration.ofMillis(150)).GET().build(),
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
                );
            } catch (HttpTimeoutException e) {
                timeoutErr = e;
            }
            GregPolicy.HttpOutcome oTimeout = GregPolicy.classifyHttp(-1, timeoutErr, 1000L, 30_000L);
            check("stub timeout fallback", timeoutErr != null && oTimeout.action() == GregPolicy.HttpAction.FALLBACK,
                    "err=" + timeoutErr + " outcome=" + oTimeout);

            // Delayed response discarded after player disconnect + reconnect
            long oldGen = tracker.next(player);
            var slowFuture = client.sendAsync(
                    HttpRequest.newBuilder().uri(URI.create(baseUrl + "/slow")).timeout(Duration.ofSeconds(3)).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
            );
            tracker.clear(player);
            long newGen = tracker.next(player);
            HttpResponse<String> slowResp = slowFuture.join();
            check("stub delayed stale reply discarded",
                    slowResp.statusCode() == 200 && tracker.current(player) != oldGen && tracker.current(player) == newGen,
                    "oldGen=" + oldGen + " newGen=" + newGen + " current=" + tracker.current(player));
        } finally {
            server.stop(0);
        }
    }

    private static void sendText(com.sun.net.httpserver.HttpExchange ex, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }
}
