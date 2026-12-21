package com.danil.gregmod.voice;

import com.danil.gregmod.GregAiService;
import com.danil.gregmod.GregEntity;
import com.danil.gregmod.GregMod;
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
import java.util.Locale;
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
            GregLiveClient client = s.liveClient;
            if (client != null && client.isOpen()) {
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
        double maxDistSq = (double) cfg.radiusBlocks() * cfg.radiusBlocks();
        if (greg.level() != player.level() || greg.distanceToSqr(player) > maxDistSq) {
            int dist = (int) Math.round(Math.sqrt(greg.distanceToSqr(player)));
            sendThrottledNotice(s, player, "Грег слишком далеко (" + dist + " бл., радиус голоса " + cfg.radiusBlocks() + " бл.).");
            s.canTalkNow = false;
            return;
        }

        long now = System.currentTimeMillis();
        if (now < s.backoffUntilMs) {
            sendThrottledNotice(s, player, "Связь с Gemini Live перезагружается, попробуй через пару секунд.");
            s.canTalkNow = false;
            return;
        }

        // Safe on main server thread: bind/update 3D EntityAudioChannel and snapshot world context.
        ensureEntityChannel(s, greg, player.serverLevel().dimension(), cfg.radiusBlocks());
        String contextSnapshot = GregAiService.buildContextSummaryForVoice(greg, player);

        // Instant barge-in: pressing PTT immediately cuts off Greg's current voice output.
        interruptPlayback(s);

        s.pttHeld = true;
        s.canTalkNow = true;
        s.lastActivityMs = now;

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

        int pct = getApproxRemainingLimitPercent();
        String pctStr = pct < 0 ? "—" : (pct + "%");

        return String.format(Locale.ROOT,
                "Голос: %s | SVC: ок | Модель: %s | Голос: %s | Радиус: %dб | Субтитры: %s | Ключ: %s | Сессия: %s | Resume: %s | Лимит(~): %s | Ходов: %d | Токены: посл=%d сессия=%d всего=%d",
                (cfg.enabled() && playerOn) ? "вкл" : "выкл",
                cfg.model().replace("models/", ""),
                cfg.voiceName(),
                cfg.radiusBlocks(),
                cfg.subtitles() ? "вкл" : "выкл",
                hasKey ? "есть" : "нет",
                connected ? "онлайн" : "ожидание",
                hasResume ? "да" : "нет",
                pctStr,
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

    private void ensureEntityChannel(PlayerSession s, GregEntity greg, ResourceKey<Level> dimension, int radiusBlocks) {
        UUID gregUuid = greg.getUUID();
        EntityAudioChannel ch = s.channel;
        if (ch != null && gregUuid.equals(s.channelGregUuid) && dimension.equals(s.channelDimension)) {
            ch.setDistance((float) radiusBlocks);
            return;
        }
        interruptPlayback(s);
        de.maxhenkel.voicechat.api.Entity wrapped = api.fromEntity(greg);
        if (wrapped == null) {
            return;
        }
        EntityAudioChannel created = api.createEntityAudioChannel(UUID.randomUUID(), wrapped);
        if (created != null) {
            created.setDistance((float) radiusBlocks);
            s.channel = created;
            s.channelGregUuid = gregUuid;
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
                            s.lastActivityMs = System.currentTimeMillis();
                            s.playbackBuffer.offer(samples48k);
                            ensureAudioPlayerRunning(s);
                        }

                        @Override
                        public void onInterrupted() {
                            s.lastActivityMs = System.currentTimeMillis();
                            interruptPlayback(s);
                        }

                        @Override
                        public void onTurnComplete(String outputTranscript) {
                            s.lastActivityMs = System.currentTimeMillis();
                            s.turnsCount.incrementAndGet();
                            s.playbackBuffer.flush();
                            if (s.playbackBuffer.hasPendingData()) {
                                ensureAudioPlayerRunning(s);
                            }
                            if (GregAiService.getVoiceConfig().subtitles()
                                    && outputTranscript != null && !outputTranscript.isBlank()) {
                                MinecraftServer srv = s.server;
                                if (srv != null) {
                                    srv.execute(() -> {
                                        ServerPlayer p = srv.getPlayerList().getPlayer(s.playerId);
                                        if (p != null) {
                                            GregMod.sayVoice(p, outputTranscript);
                                        }
                                    });
                                }
                            }
                        }

                        @Override
                        public void onToolCall(GregLiveClient.ToolCallRequest call) {
                            s.lastActivityMs = System.currentTimeMillis();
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
                                GregMod.VoiceCommandResult res = GregMod.executeVoiceToolAction(
                                        p, action, amount, woodType, oreType, mineStyle, cropType
                                );
                                LOGGER.info("Voice toolCall {} (action={}, amount={}, wood={}, ore={}, style={}, crop={}) -> ok={} {}",
                                        call.id(), action, amount, woodType, oreType, mineStyle, cropType, res.ok(), res.resultText());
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
                            GregLiveClient c = holder[0];
                            if (c != null && s.liveClient == c) {
                                s.liveClient = null;
                                c.close();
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
                            if (s.liveClient == holder[0]) {
                                s.liveClient = null;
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
                            if (s.liveClient == holder[0]) {
                                s.liveClient = null;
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
            byte[] pcm16kLe = GregVoiceAudio.downsample48kTo16kPcmLe(pcm48k);
            if (pcm16kLe.length > 0) {
                s.lastActivityMs = System.currentTimeMillis();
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
            AudioPlayer player = api.createAudioPlayer(ch, api.createEncoder(), s.playbackBuffer::pollFrame);
            s.audioPlayer = player;
            player.startPlaying();
        }
    }

    private void interruptPlayback(PlayerSession s) {
        synchronized (s.playbackLock) {
            s.playbackBuffer.clear();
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
        volatile long backoffUntilMs = 0L;
        volatile long lastNoticeMs = 0L;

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
