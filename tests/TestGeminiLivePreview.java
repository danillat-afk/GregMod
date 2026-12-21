import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TestGeminiLivePreview {
    private static final String MODEL = "models/gemini-3.1-flash-live-preview";
    private static final URI ENDPOINT = URI.create(
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent");
    private static final Path SECRETS_PATH = Path.of("secrets.properties");
    private static final Path WAV_PATH = Path.of("build", "tmp", "live-test", "gemini_live_reply.wav");
    private static final Pattern RATE_PATTERN = Pattern.compile("rate\\s*=\\s*(\\d+)", Pattern.CASE_INSENSITIVE);

    public static void main(String[] args) throws Exception {
        String apiKey = loadApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            System.out.println("FAIL: GEMINI_API_KEY not found in secrets.properties or environment.");
            System.exit(2);
        }

        final String secret = apiKey;
        CountDownLatch setupLatch = new CountDownLatch(1);
        CountDownLatch turnLatch = new CountDownLatch(1);
        AtomicBoolean setupDone = new AtomicBoolean(false);
        AtomicBoolean turnDone = new AtomicBoolean(false);
        AtomicBoolean closed = new AtomicBoolean(false);
        AtomicReference<String> failure = new AtomicReference<>(null);
        AtomicInteger closeCode = new AtomicInteger(-1);
        AtomicReference<String> closeReason = new AtomicReference<>("");
        AtomicInteger sampleRate = new AtomicInteger(24000);
        AtomicInteger audioChunks = new AtomicInteger(0);
        AtomicInteger serverMessages = new AtomicInteger(0);
        AtomicLong firstAudioNanos = new AtomicLong(0);
        AtomicLong turnStartNanos = new AtomicLong(0);
        AtomicLong setupStartNanos = new AtomicLong(System.nanoTime());
        AtomicLong setupDoneNanos = new AtomicLong(0);
        ByteArrayOutputStream pcmOut = new ByteArrayOutputStream();
        StringBuilder transcript = new StringBuilder();
        StringBuilder modelText = new StringBuilder();

        Object stateLock = new Object();

        StringBuilder textBuf = new StringBuilder();
        ByteArrayOutputStream binBuf = new ByteArrayOutputStream();

        WebSocket.Listener listener = new WebSocket.Listener() {
            @Override
            public void onOpen(WebSocket ws) {
                ws.request(1);
            }

            @Override
            public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
                textBuf.append(data);
                if (last) {
                    String msg = textBuf.toString();
                    textBuf.setLength(0);
                    handleMessage(msg);
                }
                ws.request(1);
                return null;
            }

            @Override
            public CompletionStage<?> onBinary(WebSocket ws, ByteBuffer data, boolean last) {
                byte[] chunk = new byte[data.remaining()];
                data.get(chunk);
                binBuf.write(chunk, 0, chunk.length);
                if (last) {
                    String msg = binBuf.toString(StandardCharsets.UTF_8);
                    binBuf.reset();
                    handleMessage(msg);
                }
                ws.request(1);
                return null;
            }

            @Override
            public CompletionStage<?> onClose(WebSocket ws, int statusCode, String reason) {
                closeCode.set(statusCode);
                closeReason.set(sanitize(reason == null ? "" : reason, secret));
                closed.set(true);
                setupLatch.countDown();
                turnLatch.countDown();
                return CompletableFuture.completedFuture(null);
            }

            @Override
            public void onError(WebSocket ws, Throwable error) {
                failure.compareAndSet(null, "WebSocket error: " + sanitize(describeError(error), secret));
                setupLatch.countDown();
                turnLatch.countDown();
            }

            private void handleMessage(String json) {
                serverMessages.incrementAndGet();
                try {
                    Object parsed = new JsonParser(json).parseValue();
                    if (!(parsed instanceof java.util.Map<?, ?> root)) {
                        System.out.println("SERVER_NON_OBJECT: " + sanitize(truncate(json, 400), secret));
                        return;
                    }

                    if (root.containsKey("error")) {
                        String err = sanitize(String.valueOf(root.get("error")), secret);
                        failure.compareAndSet(null, "Server error: " + err);
                        setupLatch.countDown();
                        turnLatch.countDown();
                        return;
                    }

                    if (root.containsKey("setupComplete")) {
                        if (setupDone.compareAndSet(false, true)) {
                            setupDoneNanos.set(System.nanoTime());
                            setupLatch.countDown();
                        }
                    }

                    Object scObj = root.get("serverContent");
                    if (scObj instanceof java.util.Map<?, ?> sc) {
                        Object outTr = sc.get("outputTranscription");
                        if (outTr instanceof java.util.Map<?, ?> trMap) {
                            Object txt = trMap.get("text");
                            if (txt instanceof String s && !s.isEmpty()) {
                                synchronized (stateLock) {
                                    transcript.append(s);
                                }
                            }
                        }

                        Object modelTurn = sc.get("modelTurn");
                        if (modelTurn instanceof java.util.Map<?, ?> mt) {
                            Object partsObj = mt.get("parts");
                            if (partsObj instanceof java.util.List<?> parts) {
                                for (Object p : parts) {
                                    if (!(p instanceof java.util.Map<?, ?> part)) {
                                        continue;
                                    }
                                    Object txt = part.get("text");
                                    if (txt instanceof String s && !s.isEmpty()) {
                                        synchronized (stateLock) {
                                            modelText.append(s);
                                        }
                                    }
                                    Object inlineObj = part.get("inlineData");
                                    if (inlineObj instanceof java.util.Map<?, ?> inline) {
                                        Object mimeObj = inline.get("mimeType");
                                        Object dataObj = inline.get("data");
                                        if (mimeObj instanceof String mime && dataObj instanceof String b64) {
                                            String lower = mime.toLowerCase(Locale.ROOT);
                                            if (lower.startsWith("audio/pcm")) {
                                                Matcher m = RATE_PATTERN.matcher(mime);
                                                if (m.find()) {
                                                    try {
                                                        sampleRate.set(Integer.parseInt(m.group(1)));
                                                    } catch (NumberFormatException ignored) {
                                                    }
                                                }
                                                byte[] decoded = Base64.getDecoder().decode(b64);
                                                if (decoded.length > 0) {
                                                    firstAudioNanos.compareAndSet(0, System.nanoTime());
                                                    audioChunks.incrementAndGet();
                                                    synchronized (stateLock) {
                                                        pcmOut.write(decoded, 0, decoded.length);
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Object tc = sc.get("turnComplete");
                        if (Boolean.TRUE.equals(tc)) {
                            turnDone.set(true);
                            turnLatch.countDown();
                        }
                    }

                    if (!root.containsKey("setupComplete") && !root.containsKey("serverContent")) {
                        System.out.println("SERVER_INFO_KEYS: " + root.keySet());
                        if (root.containsKey("usageMetadata")) {
                            System.out.println("USAGE: " + sanitize(String.valueOf(root.get("usageMetadata")), secret));
                        }
                    }
                } catch (Exception e) {
                    System.out.println("PARSE_WARN: " + sanitize(e.getMessage(), secret)
                            + " payload=" + sanitize(truncate(json, 300), secret));
                }
            }
        };

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();

        System.out.println("Model: " + MODEL);
        System.out.println("Endpoint: " + ENDPOINT);
        System.out.println("Connecting (single attempt, no retries)...");

        WebSocket ws;
        try {
            ws = client.newWebSocketBuilder()
                    .header("x-goog-api-key", apiKey)
                    .connectTimeout(Duration.ofSeconds(10))
                    .buildAsync(ENDPOINT, listener)
                    .get(12, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            if (cause instanceof WebSocketHandshakeException wse) {
                var resp = wse.getResponse();
                System.out.println("HANDSHAKE_FAILED: HTTP " + resp.statusCode());
                System.out.println("HANDSHAKE_BODY: " + sanitize(String.valueOf(resp.body()), secret));
            } else {
                System.out.println("CONNECT_FAILED: " + sanitize(describeError(cause), secret));
            }
            System.exit(1);
            return;
        } catch (Exception e) {
            System.out.println("CONNECT_FAILED: " + sanitize(describeError(e), secret));
            System.exit(1);
            return;
        }

        String setupJson = """
                {
                  "setup": {
                    "model": "models/gemini-3.1-flash-live-preview",
                    "generationConfig": {
                      "responseModalities": ["AUDIO"],
                      "speechConfig": {
                        "voiceConfig": {
                          "prebuiltVoiceConfig": {
                            "voiceName": "Puck"
                          }
                        }
                      }
                    },
                    "outputAudioTranscription": {},
                    "systemInstruction": {
                      "parts": [{"text": "Отвечай коротко по-русски."}]
                    }
                  }
                }
                """;

        setupStartNanos.set(System.nanoTime());
        ws.sendText(setupJson, true).get(5, TimeUnit.SECONDS);

        boolean gotSetup = setupLatch.await(10, TimeUnit.SECONDS);
        if (!setupDone.get()) {
            System.out.println("SETUP_FAILED: gotSetupSignal=" + gotSetup
                    + " closed=" + closed.get()
                    + " closeCode=" + closeCode.get()
                    + " closeReason=" + closeReason.get()
                    + " failure=" + failure.get());
            tryClose(ws);
            System.exit(1);
        }

        double setupMs = (setupDoneNanos.get() - setupStartNanos.get()) / 1_000_000.0;
        System.out.printf(Locale.ROOT, "SETUP_OK: %.1f ms%n", setupMs);

        String turnJson = """
                {
                  "clientContent": {
                    "turns": [
                      {
                        "role": "user",
                        "parts": [
                          {"text": "Привет! Скажи коротко по-русски, что связь с Gemini Live работает."}
                        ]
                      }
                    ],
                    "turnComplete": true
                  }
                }
                """;

        turnStartNanos.set(System.nanoTime());
        ws.sendText(turnJson, true).get(5, TimeUnit.SECONDS);

        boolean gotTurn = turnLatch.await(15, TimeUnit.SECONDS);
        long turnEndNanos = System.nanoTime();
        double turnMs = (turnEndNanos - turnStartNanos.get()) / 1_000_000.0;
        double firstAudioMs = firstAudioNanos.get() > 0
                ? (firstAudioNanos.get() - turnStartNanos.get()) / 1_000_000.0
                : -1.0;

        tryClose(ws);

        byte[] pcmBytes;
        String transcriptStr;
        String modelTextStr;
        synchronized (stateLock) {
            pcmBytes = pcmOut.toByteArray();
            transcriptStr = transcript.toString().trim();
            modelTextStr = modelText.toString().trim();
        }

        System.out.println("TURN_COMPLETE: " + turnDone.get() + " (latchCompleted=" + gotTurn + ")");
        System.out.println("SERVER_MESSAGES: " + serverMessages.get());
        System.out.printf(Locale.ROOT, "TURN_LATENCY_MS: %.1f%n", turnMs);
        if (firstAudioMs >= 0) {
            System.out.printf(Locale.ROOT, "FIRST_AUDIO_MS: %.1f%n", firstAudioMs);
        }
        if (closed.get() && !turnDone.get()) {
            System.out.println("CLOSED_EARLY: code=" + closeCode.get() + " reason=" + closeReason.get());
        }
        if (failure.get() != null) {
            System.out.println("FAILURE: " + failure.get());
        }
        if (!transcriptStr.isEmpty()) {
            System.out.println("TRANSCRIPT: " + transcriptStr);
        }
        if (!modelTextStr.isEmpty()) {
            System.out.println("MODEL_TEXT: " + modelTextStr);
        }

        if (pcmBytes.length > 0) {
            int rate = sampleRate.get();
            writeWav(WAV_PATH, pcmBytes, rate, 1, 16);
            double durationSec = pcmBytes.length / (double) (rate * 2);
            System.out.println("WAV_SAVED: " + WAV_PATH.toAbsolutePath());
            System.out.println("AUDIO_CHUNKS: " + audioChunks.get());
            System.out.println("SAMPLE_RATE_HZ: " + rate);
            System.out.println("PCM_BYTES: " + pcmBytes.length);
            System.out.printf(Locale.ROOT, "DURATION_SEC: %.2f%n", durationSec);
        } else {
            System.out.println("WAV_SAVED: none (0 PCM bytes received)");
            if (!turnDone.get()) {
                System.exit(1);
            }
        }
    }

    private static void tryClose(WebSocket ws) {
        try {
            ws.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(2, TimeUnit.SECONDS);
        } catch (Exception ignored) {
            try {
                ws.abort();
            } catch (Exception ignored2) {
            }
        }
    }

    private static String loadApiKey() throws IOException {
        if (Files.exists(SECRETS_PATH)) {
            Properties props = new Properties();
            try (Reader reader = new InputStreamReader(Files.newInputStream(SECRETS_PATH), StandardCharsets.UTF_8)) {
                props.load(reader);
            }
            String val = props.getProperty("GEMINI_API_KEY");
            if (val != null && !val.isBlank()) {
                return val.trim();
            }
        }
        String env = System.getenv("GEMINI_API_KEY");
        return env == null ? null : env.trim();
    }

    private static void writeWav(Path path, byte[] pcmData, int sampleRate, int channels, int bitsPerSample)
            throws IOException {
        if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
        }
        int byteRate = sampleRate * channels * (bitsPerSample / 8);
        int blockAlign = channels * (bitsPerSample / 8);
        int dataSize = pcmData.length;
        int riffSize = 36 + dataSize;

        ByteBuffer header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        header.put(new byte[]{'R', 'I', 'F', 'F'});
        header.putInt(riffSize);
        header.put(new byte[]{'W', 'A', 'V', 'E'});
        header.put(new byte[]{'f', 'm', 't', ' '});
        header.putInt(16);
        header.putShort((short) 1);
        header.putShort((short) channels);
        header.putInt(sampleRate);
        header.putInt(byteRate);
        header.putShort((short) blockAlign);
        header.putShort((short) bitsPerSample);
        header.put(new byte[]{'d', 'a', 't', 'a'});
        header.putInt(dataSize);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream(44 + dataSize)) {
            out.write(header.array());
            out.write(pcmData);
            Files.write(path, out.toByteArray());
        }
    }

    private static String describeError(Throwable t) {
        if (t == null) return "null";
        String msg = t.getMessage();
        return t.getClass().getSimpleName() + (msg == null || msg.isBlank() ? "" : (": " + msg));
    }

    private static String sanitize(String s, String secret) {
        if (s == null) return "";
        if (secret != null && !secret.isEmpty()) {
            return s.replace(secret, "[REDACTED]");
        }
        return s;
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }

    // Minimal self-contained RFC 8259 JSON parser (zero external dependencies).
    private static final class JsonParser {
        private final String s;
        private int i;

        JsonParser(String s) {
            this.s = s;
        }

        Object parseValue() {
            skipWs();
            if (i >= s.length()) throw new IllegalArgumentException("Unexpected end of JSON");
            char c = s.charAt(i);
            return switch (c) {
                case '{' -> parseObject();
                case '[' -> parseArray();
                case '"' -> parseString();
                case 't' -> parseLiteral("true", Boolean.TRUE);
                case 'f' -> parseLiteral("false", Boolean.FALSE);
                case 'n' -> parseLiteral("null", null);
                default -> {
                    if (c == '-' || (c >= '0' && c <= '9')) yield parseNumber();
                    throw new IllegalArgumentException("Unexpected char '" + c + "' at " + i);
                }
            };
        }

        private java.util.Map<String, Object> parseObject() {
            i++; // '{'
            java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
            skipWs();
            if (i < s.length() && s.charAt(i) == '}') {
                i++;
                return map;
            }
            while (true) {
                skipWs();
                if (i >= s.length() || s.charAt(i) != '"') {
                    throw new IllegalArgumentException("Expected string key at " + i);
                }
                String key = parseString();
                skipWs();
                if (i >= s.length() || s.charAt(i) != ':') {
                    throw new IllegalArgumentException("Expected ':' at " + i);
                }
                i++;
                Object val = parseValue();
                map.put(key, val);
                skipWs();
                if (i >= s.length()) throw new IllegalArgumentException("Unterminated object");
                char sep = s.charAt(i++);
                if (sep == '}') return map;
                if (sep != ',') throw new IllegalArgumentException("Expected ',' or '}' at " + (i - 1));
            }
        }

        private java.util.List<Object> parseArray() {
            i++; // '['
            java.util.List<Object> list = new java.util.ArrayList<>();
            skipWs();
            if (i < s.length() && s.charAt(i) == ']') {
                i++;
                return list;
            }
            while (true) {
                list.add(parseValue());
                skipWs();
                if (i >= s.length()) throw new IllegalArgumentException("Unterminated array");
                char sep = s.charAt(i++);
                if (sep == ']') return list;
                if (sep != ',') throw new IllegalArgumentException("Expected ',' or ']' at " + (i - 1));
            }
        }

        private String parseString() {
            i++; // '"'
            StringBuilder sb = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (i >= s.length()) throw new IllegalArgumentException("Unterminated escape");
                    char e = s.charAt(i++);
                    switch (e) {
                        case '"' -> sb.append('"');
                        case '\\' -> sb.append('\\');
                        case '/' -> sb.append('/');
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (i + 4 > s.length()) throw new IllegalArgumentException("Invalid \\u escape");
                            int code = Integer.parseInt(s.substring(i, i + 4), 16);
                            sb.append((char) code);
                            i += 4;
                        }
                        default -> throw new IllegalArgumentException("Invalid escape '\\" + e + "'");
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated string");
        }

        private Object parseLiteral(String lit, Object value) {
            if (s.startsWith(lit, i)) {
                i += lit.length();
                return value;
            }
            throw new IllegalArgumentException("Expected " + lit + " at " + i);
        }

        private Number parseNumber() {
            int start = i;
            if (s.charAt(i) == '-') i++;
            while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
            boolean isFloat = false;
            if (i < s.length() && s.charAt(i) == '.') {
                isFloat = true;
                i++;
                while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
            }
            if (i < s.length() && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
                isFloat = true;
                i++;
                if (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-')) i++;
                while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
            }
            String num = s.substring(start, i);
            return isFloat ? Double.parseDouble(num) : Long.parseLong(num);
        }

        private void skipWs() {
            while (i < s.length()) {
                char c = s.charAt(i);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') i++;
                else break;
            }
        }
    }
}
