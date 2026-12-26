package com.danil.gregmod.voice;

import com.danil.gregmod.GregAiService;
import com.danil.gregmod.GregEntity;
import com.danil.gregmod.GregMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.AudioPlayer;
import de.maxhenkel.voicechat.api.audiochannel.EntityAudioChannel;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Manages per-player Simple Voice Chat <-> Gemini Live voice sessions.
 * Network I/O, Opus decoding, and PCM resampling NEVER run on the Minecraft server thread.
 */
public final class GregVoiceSessionManager implements GregVoiceBridge.VoiceHooks {

    private static final Logger LOGGER = LoggerFactory.getLogger("GregMod-Voice");
    private static final long RESUMPTION_HANDLE_TTL_MS = 5 * 60_000L; // 5 minutes
    private static final long RECONNECT_BACKOFF_MS = 5_000L;
    private static final long NOTICE_THROTTLE_MS = 5_000L;
    private static final double MIC_RMS_SPEECH_THRESHOLD = 180.0;
    private static final long MIC_HANGOVER_MS = 400L;
    private static final long DELTA_COOLDOWN_MS = 4_000L;

    private final VoicechatServerApi api;
    private final HttpClient httpClient;
    private final ScheduledExecutorService audioWorker;
    private final ScheduledExecutorService reaper;
    private final ConcurrentHashMap<UUID, PlayerSession> sessions = new ConcurrentHashMap<>();
    private final GregVoiceQuotaTracker quotaTracker = new GregVoiceQuotaTracker();

    public GregVoiceSessionManager(VoicechatServerApi api) {
        this.api = api;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.audioWorker = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "GregMod-VoiceAudio");
            t.setDaemon(true);
            return t;
        });
        this.reaper = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "GregMod-VoiceReaper");
            t.setDaemon(true);
            return t;
        });
        this.reaper.scheduleAtFixedRate(this::reapIdleSessions, 5, 5, TimeUnit.SECONDS);
    }

    public boolean isAcceptingMic(UUID playerId) {
        PlayerSession s = sessions.get(playerId);
        return s != null && s.canTalkNow && s.voiceEnabled;
    }

    public void submitOpusPacket(UUID playerId, byte[] opusCopy) {
        if (opusCopy == null || opusCopy.length == 0) {
            return;
        }
        PlayerSession s = sessions.get(playerId);
        if (s == null || !s.canTalkNow) {
            return;
        }
        try {
            audioWorker.execute(() -> handleMicrophonePacket(s, opusCopy));
        } catch (Exception ignored) {
            // Worker shutting down.
        }
    }

    @Override
    public void onPttState(ServerPlayer player, boolean active) {
        if (player == null) {
            return;
        }
        UUID playerId = player.getUUID();
        PlayerSession s = sessions.computeIfAbsent(playerId, id -> new PlayerSession(id, player.getServer()));
        s.server = player.getServer();

        if (!active) {
            s.pttHeld = false;
            s.canTalkNow = false;
            boolean hadSpeech = s.speechSentInCurrentPtt;
            s.speechSentInCurrentPtt = false;
            GregLiveClient client = s.liveClient;
            if (hadSpeech && client != null && client.isOpen()) {
                s.lastActivityMs = System.currentTimeMillis();
                audioWorker.execute(client::sendAudioStreamEnd);
            }
            return;
        }

        GregAiService.VoiceConfig cfg = GregAiService.getVoiceConfig();
        if (!cfg.enabled()) {
            sendThrottledNotice(s, player, "Голосовой режим отключён в config/gregmod.json (voiceEnabled=false).");
            s.canTalkNow = false;
            return;
        }
        if (!s.voiceEnabled) {
            sendThrottledNotice(s, player, "Голос выключен для тебя. Включи командой /greg voice on");
            s.canTalkNow = false;
            return;
        }
        String apiKey = GregAiService.getApiKeyForVoice();
        if (apiKey.isEmpty()) {
            sendThrottledNotice(s, player, "Для голоса нужен API-ключ Gemini (secrets.properties или config/gregmod.json).");
            s.canTalkNow = false;
            return;
        }

        GregEntity greg = GregMod.findGreg(player);
        if (greg == null || !greg.isAlive()) {
            sendThrottledNotice(s, player, "Грег сейчас не рядом. Сначала призови его: /greg summon");
            s.canTalkNow = false;
            return;
        }
        long now = System.currentTimeMillis();
        if (now < s.backoffUntilMs) {
            sendThrottledNotice(s, player, "Связь с Gemini Live перезагружается, попробуй через пару секунд.");
            s.canTalkNow = false;
            return;
        }

        // Safe on main server thread: bind/update 3D EntityAudioChannel (radio expands range or attaches to player across dims).
        if (greg.level() == player.level()) {
            int dist = (int) Math.ceil(Math.sqrt(greg.distanceToSqr(player)));
            int channelRange = Math.max(cfg.radiusBlocks(), dist + 16);
            ensureEntityChannel(s, greg, player.serverLevel().dimension(), channelRange);
        } else {
            ensureEntityChannel(s, player, player.serverLevel().dimension(), Math.max(16, cfg.radiusBlocks()));
        }
        Map<String, String> contextFields = GregAiService.buildContextFieldsForVoice(greg, player);
        String contextSnapshot = GregAiService.formatContextFields(contextFields);

        // Instant barge-in: pressing PTT immediately cuts off Greg's current voice output.
        interruptPlayback(s);

        s.speechSentInCurrentPtt = false;
        s.lastSpeechDetectedMs = 0L;
        s.pttHeld = true;
        s.canTalkNow = true;
        s.lastActivityMs = now;

        // Live delta-context update before user audio if session is already ready (0 tokens if nothing changed!)
        GregLiveClient activeClient = s.liveClient;
        if (activeClient != null && activeClient.isSetupComplete()) {
            String delta = computeAndRecordContextDelta(s, contextFields, now);
            if (!delta.isEmpty()) {
                audioWorker.execute(() -> activeClient.sendSilentContext("[ОБНОВЛЕНИЕ] " + delta));
            }
        } else {
            s.lastContextFields = new LinkedHashMap<>(contextFields);
            s.lastDeltaSentMs = now;
        }

        audioWorker.execute(() -> ensureLiveClientConnected(s, apiKey, cfg, contextSnapshot));
    }

    @Override
    public void onPlayerDisconnect(UUID playerId) {
        if (playerId == null) {
            return;
        }
        PlayerSession s = sessions.remove(playerId);
        if (s != null) {
            closeSessionResources(s, true);
        }
    }

    @Override
    public void onServerStopping() {
        GregVoiceBridge.unregister(this);
        reaper.shutdownNow();
        for (PlayerSession s : sessions.values()) {
            closeSessionResources(s, true);
        }
        sessions.clear();
        audioWorker.shutdownNow();
    }

    @Override
    public void setPlayerVoiceEnabled(ServerPlayer player, boolean enabled) {
        PlayerSession s = sessions.computeIfAbsent(player.getUUID(), id -> new PlayerSession(id, player.getServer()));
        s.server = player.getServer();
        s.voiceEnabled = enabled;
        if (!enabled) {
            s.pttHeld = false;
            s.canTalkNow = false;
            closeSessionResources(s, false);
        }
        GregMod.sayVoice(player, enabled
                ? "Ладно, уши открыл. Зажимай кнопку голоса и болтай."
                : "Ну и тишина — кайф. Голос выключен.");
    }

    @Override
    public String getVoiceStatusLine(ServerPlayer player) {
        GregAiService.VoiceConfig cfg = GregAiService.getVoiceConfig();
        PlayerSession s = sessions.get(player.getUUID());
        boolean playerOn = s == null || s.voiceEnabled;
        boolean connected = s != null && s.liveClient != null && s.liveClient.isSetupComplete();
        boolean hasKey = !GregAiService.getApiKeyForVoice().isEmpty();
        long sessionTok = s == null ? 0 : s.sessionTotalTokens.get();
        long totalTok = s == null ? 0 : s.allTimeTotalTokens.get();
        int turns = s == null ? 0 : s.turnsCount.get();
        int lastTotal = s == null ? 0 : s.lastTotalTokens.get();
        boolean hasResume = s != null && s.resumptionHandle != null
                && (System.currentTimeMillis() - s.resumptionSavedAtMs) < RESUMPTION_HANDLE_TTL_MS;

        return String.format(Locale.ROOT,
                "Голос: %s | SVC: ок | Модель: %s | Голос: %s | Радиус: %dб | Субтитры: %s | Ключ: %s | Сессия: %s | Resume: %s | Ходов: %d | Токены: посл=%d сессия=%d всего=%d",
                (cfg.enabled() && playerOn) ? "вкл" : "выкл",
                cfg.model().replace("models/", ""),
                cfg.voiceName(),
                cfg.radiusBlocks(),
                GregAiService.isVoiceSubtitlesEnabled(player.getUUID()) ? "вкл" : "выкл",
                hasKey ? "есть" : "нет",
                connected ? "онлайн" : "ожидание",
                hasResume ? "да" : "нет",
                turns,
                lastTotal,
                sessionTok,
                totalTok
        );
    }

    @Override
    public int getApproxRemainingLimitPercent() {
        return quotaTracker.getRemainingPercent(
                System.currentTimeMillis(),
                GregAiService.getVoiceConfig().inputTpmLimit()
        );
    }

    @Override
    public boolean isVoiceInteractionActive(UUID playerId) {
        if (playerId == null) {
            return false;
        }
        PlayerSession s = sessions.get(playerId);
        if (s == null || s.closed) {
            return false;
        }
        if (s.pttHeld) {
            return true;
        }
        if (s.playbackBuffer.hasPendingData()) {
            return true;
        }
        AudioPlayer ap = s.audioPlayer;
        if (ap != null && !ap.isStopped()) {
            return true;
        }
        return (System.currentTimeMillis() - s.lastVoiceOutputMs) < 700L;
    }

    @Override
    public boolean isVoiceSessionOpen(UUID playerId) {
        if (playerId == null) {
            return false;
        }
        PlayerSession s = sessions.get(playerId);
        if (s == null || s.closed) {
            return false;
        }
        GregLiveClient c = s.liveClient;
        if (c != null && c.isOpen()) {
            return true;
        }
        return isVoiceInteractionActive(playerId);
    }

    @Override
    public boolean trySpeakInitiative(UUID playerId, String eventText) {
        if (playerId == null || eventText == null || eventText.isBlank()) {
            return false;
        }
        PlayerSession s = sessions.get(playerId);
        if (s == null || s.closed || !s.voiceEnabled || s.pttHeld) {
            return false;
        }
        GregLiveClient c = s.liveClient;
        if (c == null || !c.isSetupComplete()) {
            return false;
        }
        if (isVoiceInteractionActive(playerId)) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - s.lastInitiativeMs < 10_000L) {
            return false;
        }
        s.lastInitiativeMs = now;
        s.lastActivityMs = now;
        s.lastVoiceOutputMs = now;
        String prompt = "[СОБЫТИЕ] " + eventText.trim() + " Коротко озвучь это игроку голосом (1 живая фраза).";
        try {
            audioWorker.execute(() -> c.sendInitiativeTurn(prompt));
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private String computeAndRecordContextDelta(PlayerSession s, Map<String, String> fresh, long nowMs) {
        if (nowMs - s.lastDeltaSentMs < DELTA_COOLDOWN_MS) {
            return "";
        }
        Map<String, String> prev = s.lastContextFields;
        StringBuilder sb = new StringBuilder();
        for (var e : fresh.entrySet()) {
            String k = e.getKey();
            String v = e.getValue() == null ? "" : e.getValue();
            String old = prev.getOrDefault(k, "");
            if (v.equals(old)) continue;
            if (("HP".equals(k) || "игрокHP".equals(k)) && isMinorHpChange(old, v)) {
                continue;
            }
            if ("поз".equals(k) && isMinorPositionChange(old, v)) {
                continue;
            }
            if (!sb.isEmpty()) sb.append(" ");
            sb.append(k).append(":").append(v.isEmpty() ? "нет" : v);
        }
        if (!sb.isEmpty()) {
            s.lastContextFields = new LinkedHashMap<>(fresh);
            s.lastDeltaSentMs = nowMs;
        }
        return sb.toString();
    }

    private static boolean isMinorHpChange(String oldVal, String newVal) {
        int oldHp = parseLeadingInt(oldVal, -1);
        int newHp = parseLeadingInt(newVal, -1);
        if (oldHp < 0 || newHp < 0) return false;
        if (newHp <= 6 || oldHp <= 6) return false;
        return Math.abs(newHp - oldHp) < 3;
    }

    private static boolean isMinorPositionChange(String oldVal, String newVal) {
        if (oldVal == null || oldVal.isEmpty() || newVal == null || newVal.isEmpty()) return false;
        boolean oldNear = oldVal.startsWith("рядом");
        boolean newNear = newVal.startsWith("рядом");
        if (oldNear && newNear) return true;
        boolean oldOther = oldVal.startsWith("другое");
        boolean newOther = newVal.startsWith("другое");
        if (oldOther != newOther || oldNear != newNear) return false;
        int oldDist = parseParenDist(oldVal);
        int newDist = parseParenDist(newVal);
        if (oldDist >= 0 && newDist >= 0) {
            return (oldDist / 10) == (newDist / 10);
        }
        return false;
    }

    private static int parseLeadingInt(String s, int fallback) {
        if (s == null || s.isEmpty()) return fallback;
        int end = 0;
        while (end < s.length() && Character.isDigit(s.charAt(end))) end++;
        if (end == 0) return fallback;
        try {
            return Integer.parseInt(s.substring(0, end));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static int parseParenDist(String s) {
        int open = s.indexOf('(');
        if (open < 0) return -1;
        return parseLeadingInt(s.substring(open + 1), -1);
    }

    private void ensureEntityChannel(PlayerSession s, net.minecraft.world.entity.Entity anchor, ResourceKey<Level> dimension, int radiusBlocks) {
        UUID anchorUuid = anchor.getUUID();
        EntityAudioChannel ch = s.channel;
        if (ch != null && anchorUuid.equals(s.channelGregUuid) && dimension.equals(s.channelDimension)) {
            ch.setDistance((float) radiusBlocks);
            return;
        }
        interruptPlayback(s);
        de.maxhenkel.voicechat.api.Entity wrapped = api.fromEntity(anchor);
        if (wrapped == null) {
            return;
        }
        EntityAudioChannel created = api.createEntityAudioChannel(UUID.randomUUID(), wrapped);
        if (created != null) {
            created.setDistance((float) radiusBlocks);
            s.channel = created;
            s.channelGregUuid = anchorUuid;
            s.channelDimension = dimension;
        }
    }

    private void ensureLiveClientConnected(
            PlayerSession s,
            String apiKey,
            GregAiService.VoiceConfig cfg,
            String contextSnapshot
    ) {
        synchronized (s.lifecycleLock) {
            if (s.closed || !s.voiceEnabled) {
                return;
            }
            if (s.liveClient != null && s.liveClient.isOpen()) {
                return;
            }
            if (System.currentTimeMillis() < s.backoffUntilMs) {
                return;
            }

            String handle = null;
            if (s.resumptionHandle != null
                    && (System.currentTimeMillis() - s.resumptionSavedAtMs) < RESUMPTION_HANDLE_TTL_MS) {
                handle = s.resumptionHandle;
            }

            s.sessionTotalTokens.set(0);
            GregLiveClient[] holder = new GregLiveClient[1];
            GregLiveClient client = new GregLiveClient(
                    httpClient,
                    apiKey,
                    cfg.model(),
                    cfg.voiceName(),
                    cfg.compressionTriggerTokens(),
                    cfg.compressionTargetTokens(),
                    handle,
                    contextSnapshot,
                    new GregLiveClient.Callbacks() {
                        @Override
                        public void onSetupComplete() {
                            s.lastActivityMs = System.currentTimeMillis();
                            LOGGER.info("Gemini Live session ready for player {} (model={}, voice={})",
                                    s.playerId, cfg.model(), cfg.voiceName());
                        }

                        @Override
                        public void onAudio48k(short[] samples48k) {
                            long nowMs = System.currentTimeMillis();
                            s.lastActivityMs = nowMs;
                            s.lastVoiceOutputMs = nowMs;
                            s.playbackBuffer.offerStream(samples48k, nowMs);
                            ensureAudioPlayerRunning(s);
                        }

                        @Override
                        public void onInterrupted() {
                            s.lastActivityMs = System.currentTimeMillis();
                            interruptPlayback(s);
                        }

                        @Override
                        public void onTurnComplete(String outputTranscript) {
                            long nowMs = System.currentTimeMillis();
                            s.lastActivityMs = nowMs;
                            s.lastVoiceOutputMs = nowMs;
                            s.turnsCount.incrementAndGet();
                            s.playbackBuffer.markStreamEnd();
                            if (s.playbackBuffer.hasPendingData()) {
                                ensureAudioPlayerRunning(s);
                            }
                            if (GregAiService.isVoiceSubtitlesEnabled(s.playerId)
                                    && outputTranscript != null && !outputTranscript.isBlank()) {
                                MinecraftServer srv = s.server;
                                if (srv != null) {
                                    srv.execute(() -> {
                                        ServerPlayer p = srv.getPlayerList().getPlayer(s.playerId);
                                        if (p != null) {
                                            GregMod.sayVoiceSubtitle(p, outputTranscript);
                                        }
                                    });
                                }
                            }
                            if (s.pendingGoAwayReconnect && !s.pttHeld) {
                                synchronized (s.lifecycleLock) {
                                    GregLiveClient c = holder[0];
                                    if (c != null && s.liveClient == c && !s.pttHeld) {
                                        s.liveClient = null;
                                        s.pendingGoAwayReconnect = false;
                                        c.close();
                                        LOGGER.info("Deferred Gemini Live goAway closed cleanly after turn for {}", s.playerId);
                                    }
                                }
                            }
                        }

                        @Override
                        public void onToolCall(GregLiveClient.ToolCallRequest call) {
                            long nowMs = System.currentTimeMillis();
                            s.lastActivityMs = nowMs;
                            s.playbackBuffer.touchStream(nowMs);
                            GregLiveClient c = holder[0];
                            if (c == null) {
                                return;
                            }
                            if (!"greg_action".equals(call.name())) {
                                c.sendToolResponse(call.id(), call.name(), false, "Неизвестная функция.");
                                return;
                            }
                            MinecraftServer srv = s.server;
                            if (srv == null) {
                                c.sendToolResponse(call.id(), call.name(), false, "Сервер недоступен.");
                                return;
                            }
                            JsonObject args = call.args();
                            String action = readJsonString(args, "action", "");
                            int amount = readJsonInt(args, "amount", 0);
                            String woodType = readJsonString(args, "wood_type", null);
                            String oreType = readJsonString(args, "ore_type", null);
                            String mineStyle = readJsonString(args, "mine_style", null);
                            String cropType = readJsonString(args, "crop_type", null);
                            String itemName = readJsonString(args, "item_name", null);
                            String chestCategory = readJsonString(args, "chest_category", null);
                            String waypointName = readJsonString(args, "waypoint_name", null);
                            List<GregMod.VoiceStep> nextSteps = readNextSteps(args);

                            srv.execute(() -> {
                                ServerPlayer p = srv.getPlayerList().getPlayer(s.playerId);
                                if (p == null) {
                                    c.sendToolResponse(call.id(), call.name(), false, "Игрок не в сети.");
                                    return;
                                }
                                if (!s.voiceEnabled || !GregAiService.getVoiceConfig().enabled()) {
                                    c.sendToolResponse(call.id(), call.name(), false, "Голосовой режим отключён.");
                                    return;
                                }
                                s.playbackBuffer.touchStream(System.currentTimeMillis());

                                if ("LOOK_SCREEN".equalsIgnoreCase(action)) {
                                    GregMod.requestPlayerVisionFrameAsync(p).whenCompleteAsync((vr, err) -> {
                                        s.playbackBuffer.touchStream(System.currentTimeMillis());
                                        if (err != null || vr == null || !vr.ok() || vr.jpegBytes() == null || vr.jpegBytes().length == 0) {
                                            String reason = (vr != null && vr.errorText() != null && !vr.errorText().isBlank())
                                                    ? vr.errorText()
                                                    : "Не удалось получить снимок экрана игрока.";
                                            LOGGER.info("Voice LOOK_SCREEN {} -> failed: {}", call.id(), reason);
                                            c.sendToolResponse(call.id(), call.name(), false, reason);
                                            return;
                                        }
                                        byte[] jpeg = vr.jpegBytes();
                                        LOGGER.info("Voice LOOK_SCREEN {} -> sending single JPEG ({} bytes)", call.id(), jpeg.length);
                                        c.sendVideoFrameJpeg(jpeg);
                                        c.sendToolResponse(call.id(), call.name(), true,
                                                "Снимок экрана игрока передан (" + Math.max(1, jpeg.length / 1024)
                                                        + " КБ). Опиши и живо прокомментируй то, что ты реально видишь на картинке!");
                                    }, audioWorker);
                                    return;
                                }

                                GregMod.VoiceCommandResult res = GregMod.executeVoiceToolAction(
                                        p, action, amount, woodType, oreType, mineStyle, cropType, itemName, chestCategory, waypointName, nextSteps
                                );
                                LOGGER.info("Voice toolCall {} (action={}, amount={}, wood={}, ore={}, style={}, crop={}, item={}, chest={}, wp={}, next={}) -> ok={} {}",
                                        call.id(), action, amount, woodType, oreType, mineStyle, cropType, itemName, chestCategory, waypointName, nextSteps.size(), res.ok(), res.resultText());
                                s.playbackBuffer.touchStream(System.currentTimeMillis());
                                c.sendToolResponse(call.id(), call.name(), res.ok(), res.resultText());
                            });
                        }

                        @Override
                        public void onResumptionUpdate(String newHandle, boolean resumable) {
                            if (resumable && newHandle != null && !newHandle.isBlank()) {
                                s.resumptionHandle = newHandle;
                                s.resumptionSavedAtMs = System.currentTimeMillis();
                            }
                        }

                        @Override
                        public void onGoAway() {
                            synchronized (s.lifecycleLock) {
                                GregLiveClient c = holder[0];
                                if (c == null || s.liveClient != c) {
                                    return;
                                }
                                if (s.pttHeld || isVoiceInteractionActive(s.playerId)) {
                                    s.pendingGoAwayReconnect = true;
                                    LOGGER.info("Gemini Live goAway deferred until turn completes for {}", s.playerId);
                                } else {
                                    s.liveClient = null;
                                    s.pendingGoAwayReconnect = false;
                                    c.close();
                                }
                            }
                        }

                        @Override
                        public void onUsage(GregLiveClient.UsageStats usage) {
                            quotaTracker.recordUsage(
                                    System.currentTimeMillis(),
                                    usage.promptTokens(),
                                    usage.responseTokens(),
                                    usage.totalTokens()
                            );
                            if (usage.promptTokens() >= 0) {
                                s.lastPromptTokens.set(usage.promptTokens());
                            }
                            if (usage.responseTokens() >= 0) {
                                s.lastResponseTokens.set(usage.responseTokens());
                            }
                            if (usage.totalTokens() > 0) {
                                s.lastTotalTokens.set(usage.totalTokens());
                                s.sessionTotalTokens.addAndGet(usage.totalTokens());
                                s.allTimeTotalTokens.addAndGet(usage.totalTokens());
                            }
                        }

                        @Override
                        public void onClosed(int statusCode, String reason) {
                            s.playbackBuffer.markStreamEnd();
                            synchronized (s.lifecycleLock) {
                                if (s.liveClient == holder[0]) {
                                    s.liveClient = null;
                                    s.pendingGoAwayReconnect = false;
                                }
                            }
                            if (statusCode != 1000 && statusCode != 1001) {
                                LOGGER.warn("Gemini Live closed for {} (code={} reason={})",
                                        s.playerId, statusCode, reason);
                                if (statusCode == 1007 || statusCode == 1008) {
                                    // Invalid resumption handle or policy error: drop stale handle.
                                    s.resumptionHandle = null;
                                    s.backoffUntilMs = System.currentTimeMillis() + RECONNECT_BACKOFF_MS;
                                }
                            }
                        }

                        @Override
                        public void onError(String message) {
                            s.playbackBuffer.markStreamEnd();
                            synchronized (s.lifecycleLock) {
                                if (s.liveClient == holder[0]) {
                                    s.liveClient = null;
                                    s.pendingGoAwayReconnect = false;
                                }
                            }
                            s.backoffUntilMs = System.currentTimeMillis() + RECONNECT_BACKOFF_MS;
                            LOGGER.warn("Gemini Live error for {}: {}", s.playerId, message);
                            MinecraftServer srv = s.server;
                            if (srv != null) {
                                srv.execute(() -> {
                                    ServerPlayer p = srv.getPlayerList().getPlayer(s.playerId);
                                    if (p != null) {
                                        sendThrottledNotice(s, p, "Голосовая связь сбилась — проверь лог или попробуй чуть позже.");
                                    }
                                });
                            }
                        }
                    }
            );
            holder[0] = client;
            s.liveClient = client;
            client.connectAsync();
        }
    }

    private void handleMicrophonePacket(PlayerSession s, byte[] opusCopy) {
        if (s.closed || !s.canTalkNow) {
            return;
        }
        GregLiveClient client = s.liveClient;
        if (client == null || !client.isOpen()) {
            return;
        }
        try {
            OpusDecoder decoder = s.decoder;
            if (decoder == null || decoder.isClosed()) {
                decoder = api.createDecoder();
                s.decoder = decoder;
            }
            short[] pcm48k = decoder.decode(opusCopy);
            if (pcm48k == null || pcm48k.length == 0) {
                return;
            }
            long nowMs = System.currentTimeMillis();
            double rms = GregVoiceAudio.computeRms(pcm48k);
            if (rms >= MIC_RMS_SPEECH_THRESHOLD) {
                s.lastSpeechDetectedMs = nowMs;
            } else if ((nowMs - s.lastSpeechDetectedMs) > MIC_HANGOVER_MS) {
                return;
            }
            byte[] pcm16kLe = GregVoiceAudio.downsample48kTo16kPcmLe(pcm48k);
            if (pcm16kLe.length > 0) {
                s.lastActivityMs = nowMs;
                s.speechSentInCurrentPtt = true;
                client.sendAudioPcm16k(pcm16kLe);
            }
        } catch (Exception e) {
            LOGGER.warn("Ошибка декодирования/отправки аудио: {}", e.getMessage());
        }
    }

    private void ensureAudioPlayerRunning(PlayerSession s) {
        synchronized (s.playbackLock) {
            EntityAudioChannel ch = s.channel;
            if (ch == null || s.closed) {
                return;
            }
            if (s.audioPlayer != null && !s.audioPlayer.isStopped()) {
                return;
            }
            AudioPlayer player = api.createAudioPlayer(ch, api.createEncoder(),
                    () -> s.playbackBuffer.pollFrameStreaming(System.currentTimeMillis()));
            player.setOnStopped(() -> {
                synchronized (s.playbackLock) {
                    if (s.audioPlayer == player) {
                        s.audioPlayer = null;
                    }
                }
                if (!s.closed && s.playbackBuffer.hasPendingData()) {
                    try {
                        audioWorker.execute(() -> ensureAudioPlayerRunning(s));
                    } catch (Exception ignored) {
                        // Worker shutting down.
                    }
                }
            });
            s.audioPlayer = player;
            player.startPlaying();
        }
    }

    private void interruptPlayback(PlayerSession s) {
        synchronized (s.playbackLock) {
            s.playbackBuffer.clear();
            s.lastVoiceOutputMs = 0L;
            AudioPlayer ap = s.audioPlayer;
            s.audioPlayer = null;
            if (ap != null) {
                try {
                    ap.stopPlaying();
                } catch (Exception ignored) {}
            }
        }
    }

    private void reapIdleSessions() {
        long now = System.currentTimeMillis();
        long idleLimitMs = GregAiService.getVoiceConfig().idleTimeoutSeconds() * 1000L;
        for (PlayerSession s : sessions.values()) {
            if (s.pttHeld) {
                continue;
            }
            GregLiveClient c = s.liveClient;
            if (c != null && (now - s.lastActivityMs) >= idleLimitMs) {
                LOGGER.info("Closing idle Gemini Live session for {} after {}s silence",
                        s.playerId, idleLimitMs / 1000L);
                synchronized (s.lifecycleLock) {
                    if (s.liveClient == c && !s.pttHeld) {
                        s.liveClient = null;
                        c.close();
                    }
                }
            }
            if (s.resumptionHandle != null && (now - s.resumptionSavedAtMs) >= RESUMPTION_HANDLE_TTL_MS) {
                s.resumptionHandle = null;
            }
        }
    }

    private void closeSessionResources(PlayerSession s, boolean markClosed) {
        synchronized (s.lifecycleLock) {
            if (markClosed) {
                s.closed = true;
            }
            s.pttHeld = false;
            s.canTalkNow = false;
            GregLiveClient c = s.liveClient;
            s.liveClient = null;
            if (c != null) {
                c.close();
            }
        }
        interruptPlayback(s);
        OpusDecoder dec = s.decoder;
        s.decoder = null;
        if (dec != null) {
            try {
                dec.close();
            } catch (Exception ignored) {}
        }
    }

    private void sendThrottledNotice(PlayerSession s, ServerPlayer player, String msg) {
        long now = System.currentTimeMillis();
        if (now - s.lastNoticeMs < NOTICE_THROTTLE_MS) {
            return;
        }
        s.lastNoticeMs = now;
        GregMod.sayVoice(player, msg);
    }

    private static String readJsonString(JsonObject obj, String key, String fallback) {
        if (obj == null || !obj.has(key) || !obj.get(key).isJsonPrimitive()) {
            return fallback;
        }
        try {
            return obj.get(key).getAsString();
        } catch (Exception e) {
            return fallback;
        }
    }

    private static int readJsonInt(JsonObject obj, String key, int fallback) {
        if (obj == null || !obj.has(key) || !obj.get(key).isJsonPrimitive()) {
            return fallback;
        }
        try {
            return obj.get(key).getAsInt();
        } catch (Exception e) {
            return fallback;
        }
    }

    private static List<GregMod.VoiceStep> readNextSteps(JsonObject args) {
        if (args == null || !args.has("next_steps") || !args.get("next_steps").isJsonArray()) {
            return List.of();
        }
        JsonArray arr = args.getAsJsonArray("next_steps");
        List<GregMod.VoiceStep> out = new ArrayList<>();
        int max = Math.min(5, arr.size());
        for (int i = 0; i < max; i++) {
            JsonElement el = arr.get(i);
            if (!el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            String act = readJsonString(o, "action", "");
            if (act == null || act.isBlank()) continue;
            out.add(new GregMod.VoiceStep(
                    act,
                    readJsonInt(o, "amount", 0),
                    readJsonString(o, "wood_type", null),
                    readJsonString(o, "ore_type", null),
                    readJsonString(o, "mine_style", null),
                    readJsonString(o, "crop_type", null),
                    readJsonString(o, "item_name", null),
                    readJsonString(o, "chest_category", null),
                    readJsonString(o, "waypoint_name", null)
            ));
        }
        return out;
    }

    private static final class PlayerSession {
        final UUID playerId;
        final Object lifecycleLock = new Object();
        final Object playbackLock = new Object();
        final GregVoiceAudio.PcmFrameBuffer playbackBuffer = new GregVoiceAudio.PcmFrameBuffer();

        final AtomicInteger turnsCount = new AtomicInteger(0);
        final AtomicInteger lastPromptTokens = new AtomicInteger(0);
        final AtomicInteger lastResponseTokens = new AtomicInteger(0);
        final AtomicInteger lastTotalTokens = new AtomicInteger(0);
        final AtomicLong sessionTotalTokens = new AtomicLong(0);
        final AtomicLong allTimeTotalTokens = new AtomicLong(0);

        volatile MinecraftServer server;
        volatile boolean voiceEnabled = true;
        volatile boolean closed = false;
        volatile boolean pttHeld = false;
        volatile boolean canTalkNow = false;
        volatile long lastActivityMs = System.currentTimeMillis();
        volatile long lastVoiceOutputMs = 0L;
        volatile long backoffUntilMs = 0L;
        volatile long lastNoticeMs = 0L;
        volatile long lastInitiativeMs = 0L;
        volatile long lastDeltaSentMs = 0L;
        volatile long lastSpeechDetectedMs = 0L;
        volatile boolean speechSentInCurrentPtt = false;
        volatile boolean pendingGoAwayReconnect = false;
        volatile Map<String, String> lastContextFields = new LinkedHashMap<>();

        volatile String resumptionHandle;
        volatile long resumptionSavedAtMs = 0L;

        volatile EntityAudioChannel channel;
        volatile UUID channelGregUuid;
        volatile ResourceKey<Level> channelDimension;
        volatile AudioPlayer audioPlayer;
        volatile OpusDecoder decoder;
        volatile GregLiveClient liveClient;

        PlayerSession(UUID playerId, MinecraftServer server) {
            this.playerId = playerId;
            this.server = server;
        }
    }
}
