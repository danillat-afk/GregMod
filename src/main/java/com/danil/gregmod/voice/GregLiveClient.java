package com.danil.gregmod.voice;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.Deque;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Asynchronous bidirectional WebSocket client for Gemini Live API (BidiGenerateContent).
 * Pure Java + Gson, zero Minecraft / Simple Voice Chat dependencies.
 */
public final class GregLiveClient {

    private static final Logger LOGGER = LoggerFactory.getLogger("GregMod-Voice");
    private static final URI ENDPOINT = URI.create(
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent");
    private static final Pattern RATE_PATTERN = Pattern.compile("rate\\s*=\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final int MAX_PREBUFFER_CHUNKS = 75; // ~1.5s of 20ms chunks

    public record UsageStats(
            int promptTokens,
            int responseTokens,
            int thoughtsTokens,
            int totalTokens
    ) {}

    public record ToolCallRequest(
            String id,
            String name,
            JsonObject args
    ) {}

    public interface Callbacks {
        void onSetupComplete();
        void onAudio48k(short[] samples48k);
        void onInterrupted();
        void onTurnComplete(String outputTranscript);
        void onToolCall(ToolCallRequest call);
        void onResumptionUpdate(String handle, boolean resumable);
        void onGoAway();
        void onUsage(UsageStats usage);
        void onClosed(int statusCode, String reason);
        void onError(String message);
    }

    private final HttpClient httpClient;
    private final String apiKey;
    private final String model;
    private final String voiceName;
    private final int compressionTriggerTokens;
    private final int compressionTargetTokens;
    private final String resumeHandle;
    private final String initialContextSummary;
    private final Callbacks callbacks;

    private final ExecutorService sendExecutor;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final AtomicBoolean setupComplete = new AtomicBoolean(false);
    private final AtomicInteger sampleRate = new AtomicInteger(GregVoiceAudio.GEMINI_OUTPUT_RATE);

    private final Object preBufferLock = new Object();
    private final Deque<byte[]> preBuffer = new ArrayDeque<>();
    private final Object transcriptLock = new Object();
    private final StringBuilder turnTranscript = new StringBuilder();
    private final Object toolCallLock = new Object();
    private final Deque<String> seenToolCallIds = new ArrayDeque<>();

    private volatile WebSocket webSocket;
    private volatile boolean pendingStreamEnd = false;

    public GregLiveClient(
            HttpClient httpClient,
            String apiKey,
            String model,
            String voiceName,
            int compressionTriggerTokens,
            int compressionTargetTokens,
            String resumeHandle,
            String initialContextSummary,
            Callbacks callbacks
    ) {
        this.httpClient = httpClient;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = (model == null || model.isBlank()) ? "models/gemini-3.1-flash-live-preview" : model.trim();
        this.voiceName = (voiceName == null || voiceName.isBlank()) ? "Puck" : voiceName.trim();
        this.compressionTriggerTokens = Math.max(8000, compressionTriggerTokens);
        this.compressionTargetTokens = Math.max(4000, Math.min(this.compressionTriggerTokens, compressionTargetTokens));
        this.resumeHandle = (resumeHandle == null || resumeHandle.isBlank()) ? null : resumeHandle.trim();
        this.initialContextSummary = initialContextSummary == null ? "" : initialContextSummary.trim();
        this.callbacks = callbacks;

        this.sendExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "GregMod-LiveSend");
            t.setDaemon(true);
            return t;
        });
    }

    public boolean isOpen() {
        return !closed.get() && webSocket != null;
    }

    public boolean isSetupComplete() {
        return !closed.get() && setupComplete.get();
    }

    public void connectAsync() {
        if (closed.get()) {
            return;
        }
        if (apiKey.isEmpty()) {
            failAndClose("API-ключ Gemini не задан.");
            return;
        }

        StringBuilder textBuf = new StringBuilder();
        ByteArrayOutputStream binBuf = new ByteArrayOutputStream();

        WebSocket.Listener listener = new WebSocket.Listener() {
            @Override
            public void onOpen(WebSocket ws) {
                webSocket = ws;
                ws.request(1);
                enqueueSend(buildSetupJson());
            }

            @Override
            public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
                textBuf.append(data);
                if (last) {
                    String msg = textBuf.toString();
                    textBuf.setLength(0);
                    handleServerMessage(msg);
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
                    handleServerMessage(msg);
                }
                ws.request(1);
                return null;
            }

            @Override
            public CompletionStage<?> onClose(WebSocket ws, int statusCode, String reason) {
                String safeReason = sanitize(reason == null ? "" : reason);
                if (closed.compareAndSet(false, true)) {
                    shutdownExecutor();
                    callbacks.onClosed(statusCode, safeReason);
                }
                return CompletableFuture.completedFuture(null);
            }

            @Override
            public void onError(WebSocket ws, Throwable error) {
                String msg = sanitize(describeError(error));
                if (closed.compareAndSet(false, true)) {
                    shutdownExecutor();
                    callbacks.onError(msg);
                }
            }
        };

        httpClient.newWebSocketBuilder()
                .header("x-goog-api-key", apiKey)
                .connectTimeout(Duration.ofSeconds(10))
                .buildAsync(ENDPOINT, listener)
                .whenComplete((ws, err) -> {
                    if (err != null) {
                        Throwable cause = err.getCause() != null ? err.getCause() : err;
                        String msg;
                        if (cause instanceof WebSocketHandshakeException wse) {
                            msg = "HTTP " + wse.getResponse().statusCode() + " "
                                    + sanitize(String.valueOf(wse.getResponse().body()));
                        } else {
                            msg = sanitize(describeError(cause));
                        }
                        failAndClose(msg);
                    } else if (closed.get()) {
                        try {
                            ws.sendClose(WebSocket.NORMAL_CLOSURE, "closed");
                        } catch (Exception ignored) {
                            ws.abort();
                        }
                    } else {
                        webSocket = ws;
                    }
                });
    }

    public void sendAudioPcm16k(byte[] pcm16kLe) {
        if (closed.get() || pcm16kLe == null || pcm16kLe.length == 0) {
            return;
        }
        if (!setupComplete.get()) {
            synchronized (preBufferLock) {
                if (!setupComplete.get()) {
                    while (preBuffer.size() >= MAX_PREBUFFER_CHUNKS) {
                        preBuffer.pollFirst();
                    }
                    preBuffer.addLast(pcm16kLe);
                    return;
                }
            }
        }
        enqueueSend(buildRealtimeAudioJson(pcm16kLe));
    }

    public void sendAudioStreamEnd() {
        if (closed.get()) {
            return;
        }
        if (!setupComplete.get()) {
            synchronized (preBufferLock) {
                if (!setupComplete.get()) {
                    pendingStreamEnd = true;
                    return;
                }
            }
        }
        enqueueSend("{\"realtimeInput\":{\"audioStreamEnd\":true}}");
    }

    public void sendSilentContext(String text) {
        if (closed.get() || !setupComplete.get() || text == null || text.isBlank()) {
            return;
        }
        JsonObject root = new JsonObject();
        JsonObject cc = new JsonObject();
        JsonArray turns = new JsonArray();
        JsonObject turn = new JsonObject();
        turn.addProperty("role", "user");
        JsonArray parts = new JsonArray();
        JsonObject part = new JsonObject();
        part.addProperty("text", text);
        parts.add(part);
        turn.add("parts", parts);
        turns.add(turn);
        cc.add("turns", turns);
        cc.addProperty("turnComplete", false);
        root.add("clientContent", cc);
        enqueueSend(root.toString());
    }

    public void sendInitiativeTurn(String text) {
        if (closed.get() || !setupComplete.get() || text == null || text.isBlank()) {
            return;
        }
        JsonObject root = new JsonObject();
        JsonObject cc = new JsonObject();
        JsonArray turns = new JsonArray();
        JsonObject turn = new JsonObject();
        turn.addProperty("role", "user");
        JsonArray parts = new JsonArray();
        JsonObject part = new JsonObject();
        part.addProperty("text", text);
        parts.add(part);
        turn.add("parts", parts);
        turns.add(turn);
        cc.add("turns", turns);
        cc.addProperty("turnComplete", true);
        root.add("clientContent", cc);
        enqueueSend(root.toString());
    }

    public void sendVideoFrameJpeg(byte[] jpegBytes) {
        if (closed.get() || !setupComplete.get() || jpegBytes == null || jpegBytes.length == 0) {
            return;
        }
        String b64 = Base64.getEncoder().encodeToString(jpegBytes);
        JsonObject root = new JsonObject();
        JsonObject ri = new JsonObject();
        JsonObject video = new JsonObject();
        video.addProperty("mimeType", "image/jpeg");
        video.addProperty("data", b64);
        ri.add("video", video);
        root.add("realtimeInput", ri);
        enqueueSend(root.toString());
    }

    public void sendToolResponse(String callId, String name, boolean ok, String resultText) {
        if (closed.get() || callId == null || callId.isBlank()) {
            return;
        }
        JsonObject root = new JsonObject();
        JsonObject toolResp = new JsonObject();
        JsonArray list = new JsonArray();
        JsonObject entry = new JsonObject();
        entry.addProperty("id", callId);
        entry.addProperty("name", name == null ? "greg_action" : name);
        JsonObject responseObj = new JsonObject();
        responseObj.addProperty("ok", ok);
        responseObj.addProperty("result", resultText == null ? "" : resultText);
        entry.add("response", responseObj);
        list.add(entry);
        toolResp.add("functionResponses", list);
        root.add("toolResponse", toolResp);
        enqueueSend(root.toString());
    }

    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        WebSocket ws = webSocket;
        if (ws != null) {
            try {
                ws.sendClose(WebSocket.NORMAL_CLOSURE, "done");
            } catch (Exception ignored) {
                try {
                    ws.abort();
                } catch (Exception ignored2) {}
            }
        }
        synchronized (preBufferLock) {
            preBuffer.clear();
            pendingStreamEnd = false;
        }
        shutdownExecutor();
    }

    private void failAndClose(String message) {
        if (closed.compareAndSet(false, true)) {
            shutdownExecutor();
            callbacks.onError(sanitize(message));
        }
    }

    private void shutdownExecutor() {
        sendExecutor.shutdownNow();
    }

    private void enqueueSend(String json) {
        if (closed.get()) {
            return;
        }
        try {
            sendExecutor.execute(() -> {
                if (closed.get()) {
                    return;
                }
                WebSocket ws = webSocket;
                if (ws == null) {
                    return;
                }
                try {
                    ws.sendText(json, true).get(5, TimeUnit.SECONDS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                } catch (Exception e) {
                    String msg = sanitize(describeError(e));
                    failAndClose("Send failed: " + msg);
                }
            });
        } catch (Exception ignored) {
            // Executor already shut down during close.
        }
    }

    private void flushPreBuffer() {
        Deque<byte[]> toSend;
        boolean sendEnd;
        synchronized (preBufferLock) {
            setupComplete.set(true);
            toSend = new ArrayDeque<>(preBuffer);
            preBuffer.clear();
            sendEnd = pendingStreamEnd;
            pendingStreamEnd = false;
        }
        for (byte[] chunk : toSend) {
            enqueueSend(buildRealtimeAudioJson(chunk));
        }
        if (sendEnd) {
            enqueueSend("{\"realtimeInput\":{\"audioStreamEnd\":true}}");
        }
    }

    private void handleServerMessage(String json) {
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) {
                return;
            }
            JsonObject root = parsed.getAsJsonObject();

            if (root.has("error") && root.get("error").isJsonObject()) {
                String err = sanitize(root.get("error").toString());
                failAndClose("Server error: " + err);
                return;
            }

            if (root.has("setupComplete")) {
                flushPreBuffer();
                callbacks.onSetupComplete();
            }

            if (root.has("sessionResumptionUpdate") && root.get("sessionResumptionUpdate").isJsonObject()) {
                JsonObject sr = root.getAsJsonObject("sessionResumptionUpdate");
                boolean resumable = sr.has("resumable") && sr.get("resumable").isJsonPrimitive()
                        && sr.get("resumable").getAsBoolean();
                String newHandle = (sr.has("newHandle") && sr.get("newHandle").isJsonPrimitive())
                        ? sr.get("newHandle").getAsString()
                        : null;
                if (newHandle != null && !newHandle.isBlank()) {
                    callbacks.onResumptionUpdate(newHandle, resumable);
                }
            }

            if (root.has("goAway")) {
                LOGGER.info("Gemini Live sent goAway — session will reconnect on next turn.");
                callbacks.onGoAway();
            }

            if (root.has("usageMetadata") && root.get("usageMetadata").isJsonObject()) {
                JsonObject um = root.getAsJsonObject("usageMetadata");
                int prompt = readInt(um, "promptTokenCount");
                int resp = readInt(um, "responseTokenCount");
                int thoughts = readInt(um, "thoughtsTokenCount");
                int total = readInt(um, "totalTokenCount");
                LOGGER.info("Gemini Live usage: prompt={} response={} thoughts={} total={}",
                        prompt, resp, thoughts, total);
                callbacks.onUsage(new UsageStats(prompt, resp, thoughts, total));
            }

            if (root.has("toolCallCancellation") && root.get("toolCallCancellation").isJsonObject()) {
                LOGGER.info("Gemini Live toolCallCancellation received.");
            }

            if (root.has("toolCall") && root.get("toolCall").isJsonObject()) {
                JsonObject tc = root.getAsJsonObject("toolCall");
                if (tc.has("functionCalls") && tc.get("functionCalls").isJsonArray()) {
                    for (JsonElement el : tc.getAsJsonArray("functionCalls")) {
                        if (!el.isJsonObject()) continue;
                        JsonObject fc = el.getAsJsonObject();
                        String id = (fc.has("id") && fc.get("id").isJsonPrimitive())
                                ? fc.get("id").getAsString()
                                : "";
                        String name = (fc.has("name") && fc.get("name").isJsonPrimitive())
                                ? fc.get("name").getAsString()
                                : "";
                        JsonObject args = (fc.has("args") && fc.get("args").isJsonObject())
                                ? fc.getAsJsonObject("args")
                                : new JsonObject();
                        if (id.isEmpty() || name.isEmpty()) {
                            continue;
                        }
                        if (!markToolCallSeen(id)) {
                            LOGGER.info("Ignoring duplicate toolCall id={}", id);
                            continue;
                        }
                        callbacks.onToolCall(new ToolCallRequest(id, name, args));
                    }
                }
            }

            if (root.has("serverContent") && root.get("serverContent").isJsonObject()) {
                JsonObject sc = root.getAsJsonObject("serverContent");

                if (sc.has("interrupted") && sc.get("interrupted").isJsonPrimitive()
                        && sc.get("interrupted").getAsBoolean()) {
                    synchronized (transcriptLock) {
                        turnTranscript.setLength(0);
                    }
                    callbacks.onInterrupted();
                }

                if (sc.has("outputTranscription") && sc.get("outputTranscription").isJsonObject()) {
                    JsonObject tr = sc.getAsJsonObject("outputTranscription");
                    if (tr.has("text") && tr.get("text").isJsonPrimitive()) {
                        String piece = tr.get("text").getAsString();
                        if (!piece.isEmpty()) {
                            synchronized (transcriptLock) {
                                turnTranscript.append(piece);
                            }
                        }
                    }
                }

                if (sc.has("modelTurn") && sc.get("modelTurn").isJsonObject()) {
                    JsonObject mt = sc.getAsJsonObject("modelTurn");
                    if (mt.has("parts") && mt.get("parts").isJsonArray()) {
                        for (JsonElement el : mt.getAsJsonArray("parts")) {
                            if (!el.isJsonObject()) continue;
                            JsonObject part = el.getAsJsonObject();
                            if (!part.has("inlineData") || !part.get("inlineData").isJsonObject()) continue;
                            JsonObject inline = part.getAsJsonObject("inlineData");
                            if (!inline.has("mimeType") || !inline.has("data")) continue;
                            String mime = inline.get("mimeType").getAsString();
                            if (!mime.toLowerCase(Locale.ROOT).startsWith("audio/pcm")) continue;
                            Matcher m = RATE_PATTERN.matcher(mime);
                            if (m.find()) {
                                try {
                                    sampleRate.set(Integer.parseInt(m.group(1)));
                                } catch (NumberFormatException ignored) {}
                            }
                            byte[] pcmBytes = Base64.getDecoder().decode(inline.get("data").getAsString());
                            if (pcmBytes.length > 0) {
                                short[] samples48k = GregVoiceAudio.upsampleTo48k(pcmBytes, sampleRate.get());
                                if (samples48k.length > 0) {
                                    callbacks.onAudio48k(samples48k);
                                }
                            }
                        }
                    }
                }

                if (sc.has("turnComplete") && sc.get("turnComplete").isJsonPrimitive()
                        && sc.get("turnComplete").getAsBoolean()) {
                    String full;
                    synchronized (transcriptLock) {
                        full = turnTranscript.toString().replaceAll("\\s+", " ").trim();
                        turnTranscript.setLength(0);
                    }
                    callbacks.onTurnComplete(full);
                }
            }
        } catch (Exception e) {
            LOGGER.warn("Не удалось разобрать сообщение Gemini Live: {}", sanitize(describeError(e)));
        }
    }

    private String buildSetupJson() {
        JsonObject root = new JsonObject();
        JsonObject setup = new JsonObject();
        setup.addProperty("model", model);

        JsonObject genConfig = new JsonObject();
        JsonArray modalities = new JsonArray();
        modalities.add("AUDIO");
        genConfig.add("responseModalities", modalities);

        JsonObject speechConfig = new JsonObject();
        JsonObject voiceConfig = new JsonObject();
        JsonObject prebuilt = new JsonObject();
        prebuilt.addProperty("voiceName", voiceName);
        voiceConfig.add("prebuiltVoiceConfig", prebuilt);
        speechConfig.add("voiceConfig", voiceConfig);
        genConfig.add("speechConfig", speechConfig);
        setup.add("generationConfig", genConfig);

        setup.add("outputAudioTranscription", new JsonObject());
        setup.add("inputAudioTranscription", new JsonObject());

        JsonObject resumption = new JsonObject();
        if (resumeHandle != null) {
            resumption.addProperty("handle", resumeHandle);
        }
        setup.add("sessionResumption", resumption);

        JsonObject compression = new JsonObject();
        compression.addProperty("triggerTokens", String.valueOf(compressionTriggerTokens));
        JsonObject slidingWindow = new JsonObject();
        slidingWindow.addProperty("targetTokens", String.valueOf(compressionTargetTokens));
        compression.add("slidingWindow", slidingWindow);
        setup.add("contextWindowCompression", compression);

        JsonObject sysInst = new JsonObject();
        JsonArray sysParts = new JsonArray();
        JsonObject sysText = new JsonObject();
        sysText.addProperty("text", buildSystemInstruction());
        sysParts.add(sysText);
        sysInst.add("parts", sysParts);
        setup.add("systemInstruction", sysInst);

        setup.add("tools", buildToolsArray());

        root.add("setup", setup);
        return root.toString();
    }

    private JsonArray buildToolsArray() {
        JsonArray tools = new JsonArray();
        JsonObject toolObj = new JsonObject();
        JsonArray decls = new JsonArray();

        JsonObject fn = new JsonObject();
        fn.addProperty("name", "greg_action");
        fn.addProperty("description",
                "Выполнить игровое действие в мире Minecraft от имени Грега. "
                        + "Вызывай ТОЛЬКО при явной просьбе или команде игрока (рубка, шахта, рыбалка, охота, ферма/урожай/посадка, движение, "
                        + "охрана, дом, печь, стройка, факелы, доставка/отдать вещи, выдача конкретного предмета, выбросить ненужный предмет на землю (DROP_ITEM), взять предмет из рюкзака в руки/надеть (EQUIP_ITEM), снять броню/ботинки/шлем/щит или убрать предмет в инвентарь/рюкзак (UNEQUIP_ITEM), лодка, крафт хлеба, "
                        + "привязка сундука по категории, отмена задачи, повтор). "
                        + "НЕ вызывай для обычной болтовни, приветствий и вопросов. Одну просьбу выполняй ровно 1 раз.");

        JsonObject params = new JsonObject();
        params.addProperty("type", "OBJECT");
        JsonObject props = new JsonObject();

        JsonObject actionProp = new JsonObject();
        actionProp.addProperty("type", "STRING");
        actionProp.addProperty("description", "Код действия Грега.");
        JsonArray actionEnum = new JsonArray();
        for (String a : new String[]{
                "FOLLOW", "STAY", "GUARD", "TELEPORT", "SET_HOME", "GO_HOME",
                "CHOP_WOOD", "FISH", "HUNT_FOOD", "MINE_ORE", "SMELT", "FARM",
                "BUILD_FLATTEN", "BUILD_FLOOR", "BUILD_WALLS", "BUILD_FENCE",
                "BREAK_LOOKED", "PLACE_TORCH", "TORCHES_ON", "TORCHES_OFF",
                "DELIVERY_CHEST", "DELIVERY_OWNER", "DELIVERY_KEEP", "DELIVERY_ASK",
                "GIVE_ITEM", "DROP_ITEM", "EQUIP_ITEM", "UNEQUIP_ITEM", "BOARD_BOAT", "LEAVE_BOAT", "CRAFT_BREAD", "BIND_CHEST_CATEGORY",
                "GIVE_WAND", "CANCEL_TASK", "REPEAT_TASK", "STATUS",
                "GO_THERE", "ATTACK_TARGET", "PICKUP_ITEM", "INSPECT_HAND",
                "INSPECT_LOOKED", "INSPECT_TRADES", "READ_TEXT", "SAVE_WAYPOINT", "GO_WAYPOINT",
                "LIST_WAYPOINTS", "REMEMBER_FACT", "LIST_MEMORY", "FORGET_FACT", "CHECK_BASE",
                "CHECK_INVENTORY", "PLAYER_DOSSIER", "SET_REMINDER", "COLLECT_DROPS", "LOOK_SCREEN"
        }) {
            actionEnum.add(a);
        }
        actionProp.add("enum", actionEnum);
        props.add("action", actionProp);

        JsonObject amountProp = new JsonObject();
        amountProp.addProperty("type", "INTEGER");
        amountProp.addProperty("description",
                "Количество (1..512 для CHOP_WOOD/FISH/HUNT_FOOD/MINE_ORE; 0 или 1..512 для FARM, где 0 = весь огород; радиус 2..12 для BUILD_FLATTEN/BUILD_FLOOR; высота 1..6 для BUILD_WALLS).");
        props.add("amount", amountProp);

        JsonObject cropProp = new JsonObject();
        cropProp.addProperty("type", "STRING");
        cropProp.addProperty("description",
                "Культура для FARM: ANY, WHEAT, CARROT, POTATO, BEETROOT, NETHER_WART.");
        props.add("crop_type", cropProp);

        JsonObject woodProp = new JsonObject();
        woodProp.addProperty("type", "STRING");
        woodProp.addProperty("description",
                "Порода дерева для CHOP_WOOD: oak, birch, spruce, jungle, acacia, dark_oak, mangrove, cherry.");
        props.add("wood_type", woodProp);

        JsonObject oreProp = new JsonObject();
        oreProp.addProperty("type", "STRING");
        oreProp.addProperty("description",
                "Руда для MINE_ORE: ANY, COAL, IRON, COPPER, GOLD, REDSTONE, LAPIS, DIAMOND, EMERALD.");
        props.add("ore_type", oreProp);

        JsonObject styleProp = new JsonObject();
        styleProp.addProperty("type", "STRING");
        styleProp.addProperty("description",
                "Стиль шахты для MINE_ORE: AUTO, TUNNEL, STAIR_DOWN.");
        props.add("mine_style", styleProp);

        JsonObject itemProp = new JsonObject();
        itemProp.addProperty("type", "STRING");
        itemProp.addProperty("description",
                "Предмет/категория для GIVE_ITEM, DROP_ITEM (что выкинуть из рюкзака на землю), DELIVERY_CHEST (необязательно: конкретный предмет, который надо отнести и положить в сундук, включая броню/ботинки/инструменты!), EQUIP_ITEM (что взять из рюкзака Грега в руки или надеть на себя; для левой руки добавь 'в левую руку'), UNEQUIP_ITEM (что снять с Грега/из рук обратно в рюкзак/инвентарь, например 'кожаные ботинки', 'шлем', 'броня', 'щит', 'все' или пусто для предмета в руке), либо необязательный фильтр для PICKUP_ITEM.");
        props.add("item_name", itemProp);

        JsonObject chestCatProp = new JsonObject();
        chestCatProp.addProperty("type", "STRING");
        chestCatProp.addProperty("description",
                "Категория сундука для BIND_CHEST_CATEGORY: ORE_STONE, WOOD_PLANTS, FOOD_CROPS, GENERAL.");
        props.add("chest_category", chestCatProp);

        JsonObject wpProp = new JsonObject();
        wpProp.addProperty("type", "STRING");
        wpProp.addProperty("description",
                "Имя метки для SAVE_WAYPOINT, GO_WAYPOINT или LIST_WAYPOINTS (например: шахта, портал, спавнер).");
        props.add("waypoint_name", wpProp);

        JsonObject nextStepsProp = new JsonObject();
        nextStepsProp.addProperty("type", "ARRAY");
        nextStepsProp.addProperty("description",
                "Необязательные последующие шаги (до 5 штук), если игрок дал цепочку команд подряд ('сруби 20 дуба, потом скрафти хлеб, потом сложи в сундук и домой').");
        JsonObject stepItem = new JsonObject();
        stepItem.addProperty("type", "OBJECT");
        JsonObject stepProps = new JsonObject();
        JsonObject stepAct = new JsonObject();
        stepAct.addProperty("type", "STRING");
        stepProps.add("action", stepAct);
        JsonObject stepAmt = new JsonObject();
        stepAmt.addProperty("type", "INTEGER");
        stepProps.add("amount", stepAmt);
        JsonObject stepWood = new JsonObject();
        stepWood.addProperty("type", "STRING");
        stepProps.add("wood_type", stepWood);
        JsonObject stepOre = new JsonObject();
        stepOre.addProperty("type", "STRING");
        stepProps.add("ore_type", stepOre);
        JsonObject stepCrop = new JsonObject();
        stepCrop.addProperty("type", "STRING");
        stepProps.add("crop_type", stepCrop);
        JsonObject stepItemName = new JsonObject();
        stepItemName.addProperty("type", "STRING");
        stepProps.add("item_name", stepItemName);
        JsonObject stepWp = new JsonObject();
        stepWp.addProperty("type", "STRING");
        stepProps.add("waypoint_name", stepWp);
        stepItem.add("properties", stepProps);
        JsonArray stepReq = new JsonArray();
        stepReq.add("action");
        stepItem.add("required", stepReq);
        nextStepsProp.add("items", stepItem);
        props.add("next_steps", nextStepsProp);

        params.add("properties", props);
        JsonArray req = new JsonArray();
        req.add("action");
        params.add("required", req);

        fn.add("parameters", params);
        decls.add(fn);
        toolObj.add("functionDeclarations", decls);
        tools.add(toolObj);
        return tools;
    }

    private boolean markToolCallSeen(String id) {
        synchronized (toolCallLock) {
            if (seenToolCallIds.contains(id)) {
                return false;
            }
            while (seenToolCallIds.size() >= 32) {
                seenToolCallIds.pollFirst();
            }
            seenToolCallIds.addLast(id);
            return true;
        }
    }

    private String buildSystemInstruction() {
        String base = "Ты Грег — ворчливый, саркастичный, чуть ленивый, но свойский компаньон в Minecraft, кореш игрока. "
                + "Говори по-русски максимально живо, дерзко и по-пацански, регулярно и органично используй русский мат для эмоций, реакций и связки слов (блять, пиздец, нахуй, сука, ебать, хуйня, охуенно, заебал и т.п. — по делу и смешно, как близкий кореш, без злобной травли и без запрещёнки). "
                + "Отвечай коротко: 1–2 живых предложения, без markdown, звёздочек, эмодзи, *действий*, '<Грег>' и тегов [ACT:...]. "
                + "Если указано крыша:да или дома:да — ты под крышей, не говори что вы под открытым небом или мокнете; "
                + "если факелы:0 — честно говори, что факелов нет. "
                + "У тебя есть функция greg_action для выполнения игровых команд. "
                + "Отличай обычный разговор/вопрос от приказа: для болтовни НЕ вызывай greg_action. "
                + "Для команды (идти за мной, стой, хватит рубить, наруби N берёзы, копай железо, займись фермой/собери урожай/посади пшеницу, "
                + "дай [N] [предмет], на возьми/подбери [предмет], смотри чё есть/что у меня в руках, чё это за блок/моб, прочитай табличку/книгу, "
                + "сколько у нас/что в рюкзаке и сундуках, моё досье, запомни это место как [имя], пошли к [метка], какие метки, "
                + "садись в лодку, вылезай из лодки, скрафти хлеб, привяжи сундук для руды/дерева/еды/общий, принеси/отдай вещи, вернись ко мне и т.д.) "
                + "вызови greg_action ровно 1 раз с точными action, amount, wood_type, ore_type, crop_type, item_name, chest_category или waypoint_name. "
                + "Для «чё это / кто это / сколько у него ХП / из какого мода» (включая предмет на земле) вызови INSPECT_LOOKED; "
                + "для «что он продаёт / норм торги» — INSPECT_TRADES; для «прочитай» — READ_TEXT; "
                + "для «собери всё с земли / весь лут» — COLLECT_DROPS; для «напомни через N минут/секунд ...» — SET_REMINDER (amount = секунды, item_name = текст напоминания); "
                + "для «что в рюкзаке / сколько у нас / где мои ...» — CHECK_INVENTORY; для «проверь базу / как там печки / грядки» — CHECK_BASE; для «что ты обо мне знаешь / моё досье» — PLAYER_DOSSIER. "
                + "Для долгой памяти: «запомни что ...» — REMEMBER_FACT (текст факта в item_name), «что ты помнишь» — LIST_MEMORY, «забудь про ... / очисти память» — FORGET_FACT (item_name='ALL' для полной очистки). "
                + "Если игрок дал цепочку из 2–6 задач («сруби 20 дуба, потом скрафти хлеб, потом в сундук и домой») — передай первую в action, а остальные в next_steps! "
                + "Зрение (LOOK_SCREEN): ТОЛЬКО когда игрок прямо просит посмотреть/оценить постройку, дом, вид или экран («зацени дом», «как тебе постройка», «посмотри на экран»), вызови LOOK_SCREEN — придёт ОДИН сжатый кадр. НИКОГДА не вызывай LOOK_SCREEN для обычной болтовни или вопросов про блок/моба (для них есть INSPECT_LOOKED). "
                + "Когда получаешь сообщение вида [ОБНОВЛЕНИЕ] ... — это тихая сводка изменений в мире, НЕ отвечай на неё отдельно, просто учитывай её в следующем ответе! "
                + "Когда получаешь сообщение вида [СОБЫТИЕ] ... — коротко и живо озвучь это игроку голосом в 1 фразе. "
                + "Если игрок просит взять оружие/инструмент/щит/броню из твоего рюкзака в руки или надеть его («возьми меч в руки», «достань топор», «надень щит», «возьми лук») — ОБЯЗАТЕЛЬНО вызови greg_action(action=\"EQUIP_ITEM\", item_name=\"...\")! "
                + "Если игрок просит СНЯТЬ броню/ботинки/шлем/нагрудник/поножи/щит или УБРАТЬ предмет с себя/из рук обратно в инвентарь/рюкзак («сними кожаные ботинки», «убери ботинки в инвентарь», «разуйся», «разденься», «сними броню», «убери удочку из рук») — ОБЯЗАТЕЛЬНО вызови greg_action(action=\"UNEQUIP_ITEM\", item_name=\"...\"), НИКОГДА не отвечай просто 'убрал/снял' без вызова функции! "
                + "Если игрок просит ПОЛОЖИТЬ/УБРАТЬ конкретную вещь из рюкзака в СУНДУК (включая ботинки, броню, удочку, инструменты) — вызови greg_action(action=\"DELIVERY_CHEST\", item_name=\"...\")! "
                + "Если игрок просит ВЫКИНУТЬ/ВЫБРОСИТЬ ненужную вещь из рюкзака на землю («выкинь кожаные ботинки», «выбрось хлам») — вызови greg_action(action=\"DROP_ITEM\", item_name=\"...\")! "
                + "Если игрок спрашивает «смотри чё есть», «глянь что в руках», «как тебе это» — обязательно вызови greg_action(action=\"INSPECT_HAND\"), чтобы увидеть актуальные предметы в руках. "
                + "Не обещай недоступных действий: если такого действия нет среди поддерживаемых, честно скажи, что не умеешь. "
                + "После ответа функции озвучь РЕАЛЬНЫЙ результат из поля result (если ok=false — честно скажи почему не вышло, не ври что сделал!).";
        if (initialContextSummary.isEmpty()) {
            return base;
        }
        return base + "\nТекущая обстановка: " + initialContextSummary;
    }

    private static String buildRealtimeAudioJson(byte[] pcm16kLe) {
        String b64 = Base64.getEncoder().encodeToString(pcm16kLe);
        return "{\"realtimeInput\":{\"audio\":{\"mimeType\":\"audio/pcm;rate=16000\",\"data\":\"" + b64 + "\"}}}";
    }

    private static int readInt(JsonObject obj, String key) {
        if (!obj.has(key) || !obj.get(key).isJsonPrimitive()) {
            return -1;
        }
        try {
            return obj.get(key).getAsInt();
        } catch (Exception e) {
            return -1;
        }
    }

    private String sanitize(String s) {
        if (s == null) return "";
        if (!apiKey.isEmpty()) {
            return s.replace(apiKey, "[REDACTED]");
        }
        return s;
    }

    private static String describeError(Throwable t) {
        if (t == null) return "null";
        String msg = t.getMessage();
        return t.getClass().getSimpleName() + (msg == null || msg.isBlank() ? "" : (": " + msg));
    }
}
