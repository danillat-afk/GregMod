package com.danil.gregmod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class GregAiService {

    private static final Logger LOGGER = LoggerFactory.getLogger("GregMod-AI");
    private static final String ENDPOINT_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent";
    private static final String EMBEDDED_RESOURCE = "/gregmod_ai.properties";
    private static final int MAX_HISTORY_TURNS = 4; // 2 последних обмена (user + model)
    private static final long HISTORY_TTL_MS = 90_000L; // 90 секунд
    private static final int MAX_REPLY_LENGTH = 220;
    private static final long RATE_LIMIT_BACKOFF_MS = 30_000L;

    private static final Pattern ACTION_TAG_PATTERN = Pattern.compile("\\[ACT:([A-Z_]+)]");
    private static final Set<String> TRIVIAL_FILLERS = Set.of(
            "ясно", "понятно", "понял", "ладно", "окей", "норм", "бывает", "жиза",
            "ага", "угу", "пон", "ок", "хз", "хм", "мм", "ну", "да", "нет", "не", "лол", "кек"
    );

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private static final ConcurrentHashMap<UUID, Long> LAST_REQUEST_AT_MS = new ConcurrentHashMap<>();
    private static final GregPolicy.GenerationTracker GENERATIONS = new GregPolicy.GenerationTracker();
    private static final ConcurrentHashMap<UUID, GregPolicy.Budget> BUDGETS = new ConcurrentHashMap<>();
    private static final Set<UUID> IN_FLIGHT = ConcurrentHashMap.newKeySet();
    private static final ConcurrentHashMap<UUID, Deque<ChatTurn>> HISTORIES = new ConcurrentHashMap<>();

    private static volatile Config config = new Config();
    private static volatile String embeddedApiKey = "";
    private static volatile long rateLimitedUntilMs = 0L;
    private static volatile boolean initialized = false;

    private record ChatTurn(String role, String text, long timestampMs) {}
    private record ParsedAiReply(String actionTag, String text) {}

    public static final List<String> SUPPORTED_VOICES = List.of(
            "Puck", "Charon", "Kore", "Fenrir", "Aoede", "Zephyr", "Leda", "Orus"
    );

    public record VoiceConfig(
            boolean enabled,
            String model,
            String voiceName,
            int radiusBlocks,
            boolean subtitles,
            int idleTimeoutSeconds,
            int compressionTriggerTokens,
            int compressionTargetTokens,
            int inputTpmLimit
    ) {}

    private static final ConcurrentHashMap<UUID, Boolean> PLAYER_SUBTITLES = new ConcurrentHashMap<>();

    private static final class Config {
        boolean aiEnabled = true;
        String apiKey = "";
        int maxRequestsPerMinute = 6;
        int cooldownSeconds = 2;
        int timeoutSeconds = 8;

        Boolean voiceEnabled = true;
        String voiceModel = "models/gemini-3.1-flash-live-preview";
        String voiceName = "Puck";
        Integer voiceRadiusBlocks = 24;
        Boolean voiceSubtitles = true;
        Integer voiceIdleTimeoutSeconds = 60;
        Integer voiceCompressionTriggerTokens = 12000;
        Integer voiceCompressionTargetTokens = 5500;
        Integer voiceInputTpmLimit = 65000;
    }

    public static long markNewPlayerMessage(UUID playerId) {
        return GENERATIONS.next(playerId);
    }

    private static long currentGeneration(UUID playerId) {
        return GENERATIONS.current(playerId);
    }

    public static void onPlayerDisconnect(UUID playerId) {
        if (playerId == null) {
            return;
        }
        GENERATIONS.clear(playerId);
        LAST_REQUEST_AT_MS.remove(playerId);
        BUDGETS.remove(playerId);
        HISTORIES.remove(playerId);
        IN_FLIGHT.remove(playerId);
    }

    private GregAiService() {}

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        embeddedApiKey = loadEmbeddedApiKey();
        config = loadOrCreateConfig();

        String activeKey = getActiveApiKey();
        if (!config.aiEnabled) {
            LOGGER.info("Gemini AI выключен в конфиге (aiEnabled=false). Используются оффлайн-фразы.");
        } else if (activeKey.isEmpty()) {
            LOGGER.info("API-ключ Gemini не задан ни в config/gregmod.json, ни в сборке. Используются оффлайн-фразы.");
        } else {
            String source = (config.apiKey != null && !config.apiKey.trim().isEmpty())
                    ? "config/gregmod.json"
                    : "встроенный в сборку";
            LOGGER.info("Gemini AI активен (модель gemini-3.5-flash-lite, источник ключа: {}, кулдаун: {} сек).",
                    source, config.cooldownSeconds);
        }
    }

    private static String loadEmbeddedApiKey() {
        try (InputStream is = GregAiService.class.getResourceAsStream(EMBEDDED_RESOURCE)) {
            if (is == null) {
                return "";
            }
            Properties props = new Properties();
            props.load(is);
            String value = props.getProperty("gemini_api_key", "");
            return value == null ? "" : value.trim();
        } catch (Exception e) {
            LOGGER.warn("Не удалось прочитать встроенные настройки AI: {}", e.getMessage());
            return "";
        }
    }

    private static Config loadOrCreateConfig() {
        Config cfg = new Config();
        Path configPath = FabricLoader.getInstance().getConfigDir().resolve("gregmod.json");
        try {
            if (Files.notExists(configPath)) {
                Files.createDirectories(configPath.getParent());
                Files.writeString(configPath, GSON.toJson(cfg), StandardCharsets.UTF_8);
                return cfg;
            }
            String raw = Files.readString(configPath, StandardCharsets.UTF_8);
            Config parsed = GSON.fromJson(raw, Config.class);
            if (parsed != null) {
                cfg.aiEnabled = parsed.aiEnabled;
                cfg.maxRequestsPerMinute = clamp(parsed.maxRequestsPerMinute, 0, 60);
                cfg.apiKey = parsed.apiKey == null ? "" : parsed.apiKey.trim();
                cfg.cooldownSeconds = clamp(parsed.cooldownSeconds, 1, 30);
                cfg.timeoutSeconds = clamp(parsed.timeoutSeconds, 3, 20);

                cfg.voiceEnabled = parsed.voiceEnabled != null ? parsed.voiceEnabled : true;
                cfg.voiceModel = (parsed.voiceModel != null && !parsed.voiceModel.trim().isEmpty())
                        ? normalizeModelName(parsed.voiceModel.trim())
                        : "models/gemini-3.1-flash-live-preview";
                cfg.voiceName = "Puck";
                cfg.voiceRadiusBlocks = clamp(parsed.voiceRadiusBlocks != null ? parsed.voiceRadiusBlocks : 24, 4, 64);
                cfg.voiceSubtitles = parsed.voiceSubtitles != null ? parsed.voiceSubtitles : true;
                cfg.voiceIdleTimeoutSeconds = clamp(
                        parsed.voiceIdleTimeoutSeconds != null ? parsed.voiceIdleTimeoutSeconds : 60, 15, 300);
                int rawTrigger = parsed.voiceCompressionTriggerTokens != null ? parsed.voiceCompressionTriggerTokens : 12000;
                int rawTarget = parsed.voiceCompressionTargetTokens != null ? parsed.voiceCompressionTargetTokens : 5500;
                boolean migrateOldDefaults = (rawTrigger == 25600 && rawTarget == 12800);
                if (migrateOldDefaults) {
                    rawTrigger = 12000;
                    rawTarget = 5500;
                }
                cfg.voiceCompressionTriggerTokens = clamp(rawTrigger, 6000, 100000);
                int maxTarget = Math.min(50000, cfg.voiceCompressionTriggerTokens);
                cfg.voiceCompressionTargetTokens = clamp(rawTarget, 3000, maxTarget);
                cfg.voiceInputTpmLimit = clamp(
                        parsed.voiceInputTpmLimit != null ? parsed.voiceInputTpmLimit : 65000,
                        5000, 1000000);
                if (migrateOldDefaults) {
                    try {
                        Files.writeString(configPath, GSON.toJson(cfg), StandardCharsets.UTF_8);
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) {
            LOGGER.warn("Не удалось прочитать config/gregmod.json ({}). Используются настройки по умолчанию.", e.getMessage());
        }
        return cfg;
    }

    private static int clamp(int value, int min, int max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }

    private static String normalizeModelName(String model) {
        return model.startsWith("models/") ? model : ("models/" + model);
    }

    public static VoiceConfig getVoiceConfig() {
        if (!initialized) {
            init();
        }
        Config c = config;
        return new VoiceConfig(
                c.voiceEnabled == null || c.voiceEnabled,
                (c.voiceModel == null || c.voiceModel.isBlank())
                        ? "models/gemini-3.1-flash-live-preview"
                        : normalizeModelName(c.voiceModel.trim()),
                "Puck",
                clamp(c.voiceRadiusBlocks != null ? c.voiceRadiusBlocks : 24, 4, 64),
                c.voiceSubtitles == null || c.voiceSubtitles,
                clamp(c.voiceIdleTimeoutSeconds != null ? c.voiceIdleTimeoutSeconds : 60, 15, 300),
                clamp(c.voiceCompressionTriggerTokens != null ? c.voiceCompressionTriggerTokens : 12000, 6000, 100000),
                clamp(c.voiceCompressionTargetTokens != null ? c.voiceCompressionTargetTokens : 5500, 3000, 50000),
                clamp(c.voiceInputTpmLimit != null ? c.voiceInputTpmLimit : 65000, 5000, 1000000)
        );
    }

    public static boolean isVoiceSubtitlesEnabled(UUID playerId) {
        if (playerId != null) {
            Boolean perPlayer = PLAYER_SUBTITLES.get(playerId);
            if (perPlayer != null) {
                return perPlayer;
            }
        }
        return getVoiceConfig().subtitles();
    }

    public static boolean toggleVoiceSubtitles(UUID playerId) {
        if (playerId == null) {
            return toggleVoiceSubtitles();
        }
        boolean current = isVoiceSubtitlesEnabled(playerId);
        boolean next = !current;
        PLAYER_SUBTITLES.put(playerId, next);
        return next;
    }

    public static synchronized boolean toggleVoiceSubtitles() {
        if (!initialized) {
            init();
        }
        boolean next = !(config.voiceSubtitles == null || config.voiceSubtitles);
        config.voiceSubtitles = next;
        saveConfigLocked();
        return next;
    }

    private static synchronized void saveConfigLocked() {
        try {
            Path configPath = FabricLoader.getInstance().getConfigDir().resolve("gregmod.json");
            Files.createDirectories(configPath.getParent());
            Files.writeString(configPath, GSON.toJson(config), StandardCharsets.UTF_8);
        } catch (Exception e) {
            LOGGER.warn("Не удалось сохранить config/gregmod.json: {}", e.getMessage());
        }
    }

    public static String getApiKeyForVoice() {
        if (!initialized) {
            init();
        }
        return getActiveApiKey();
    }

    public static String buildContextSummaryForVoice(GregEntity greg, ServerPlayer player) {
        if (greg == null || player == null) {
            return "";
        }
        return formatContextFields(buildContextFieldsForVoice(greg, player));
    }

    public static Map<String, String> buildContextFieldsForVoice(GregEntity greg, ServerPlayer player) {
        Map<String, String> m = new LinkedHashMap<>();
        if (greg == null || player == null) {
            return m;
        }
        m.put("HP", Math.round(greg.getHealth()) + "/" + Math.round(greg.getMaxHealth()));
        m.put("игрокHP", Math.round(player.getHealth()) + "/" + Math.round(player.getMaxHealth()));
        m.put("настр", String.valueOf(greg.getMood()));
        if (greg.isOnStrike()) {
            m.put("статус", "ЗАБАСТОВКА");
        }
        m.put("дело", GregDialogueEngine.describeModeRu(greg.getMode()));
        m.put("поз", greg.describePositionRelativeForAi(player));
        m.put("рука", describeItem(greg.getMainHandItem()));
        String equipped = greg.describeEquippedForAi();
        if (!equipped.isEmpty()) {
            m.put("надето", equipped);
        }
        m.put("рюк", greg.countOccupiedBackpackSlots() + "/27");
        m.put("рюкПредм", greg.describeBackpackCompactForAi(6));
        m.put("уИгрока", GregItemCatalog.describeHandsForAi(player));
        String lastKilled = greg.getRecentKilledMobSummary();
        if (!lastKilled.isEmpty()) {
            m.put("убил", lastKilled);
        }
        String structLabel = greg.getActiveStructureLabel();
        if (!structLabel.isEmpty()) {
            m.put("место", structLabel);
        }
        if (greg.isAtHome()) {
            m.put("дома", "да");
        } else if (greg.hasHomeInCurrentDimension()) {
            m.put("дом", greg.getDistanceToHomeBlocks() + "б");
        }
        m.put("крыша", greg.isUnderRoof() ? "да" : "нет");
        m.put("факелы", String.valueOf(greg.countTorches()));
        long dayTime = greg.level().getDayTime() % 24000L;
        String weather = (dayTime >= 13000L && dayTime <= 23000L) ? "ночь" : "день";
        if (greg.level().isThundering()) weather += "/гроза";
        else if (greg.level().isRaining()) weather += "/дождь";
        m.put("время", weather);
        List<Monster> nearbyMobs = greg.level().getEntitiesOfClass(
                Monster.class,
                greg.getBoundingBox().inflate(12.0),
                Monster::isAlive
        );
        if (!nearbyMobs.isEmpty()) {
            nearbyMobs.sort(Comparator.comparingDouble(greg::distanceToSqr));
            Monster closest = nearbyMobs.get(0);
            m.put("враг", closest instanceof Creeper ? "крипер" : closest.getName().getString());
        }
        String memFacts = greg.getMemoryFactsForAi();
        if (!memFacts.isEmpty()) {
            m.put("память", memFacts);
        }
        return m;
    }

    public static String formatContextFields(Map<String, String> fields) {
        if (fields == null || fields.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("[К]");
        for (var e : fields.entrySet()) {
            sb.append(" ").append(e.getKey()).append(":").append(e.getValue());
        }
        return sb.toString();
    }

    public static void requestVisionChatReply(
            GregEntity greg,
            ServerPlayer player,
            String rawPlayerMessage,
            byte[] jpegBytes
    ) {
        if (!initialized) init();
        if (greg == null || player == null || jpegBytes == null || jpegBytes.length == 0) {
            if (greg != null && player != null) greg.chatToOwner(player, GregSpeech.visionFailed());
            return;
        }
        String apiKey = getActiveApiKey();
        if (!config.aiEnabled || apiKey.isEmpty()) {
            greg.chatToOwner(player, GregSpeech.visionFailed());
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null) return;
        UUID playerId = player.getUUID();
        if (System.currentTimeMillis() < rateLimitedUntilMs || !IN_FLIGHT.add(playerId)) {
            greg.chatToOwner(player, GregSpeech.visionFailed());
            return;
        }
        try {
            String contextLine = buildContextSummary(greg, player, null);
            String prompt = contextLine + " Игрок показал снимок экрана и сказал: \""
                    + (rawPlayerMessage == null ? "зацени" : rawPlayerMessage.trim())
                    + "\". Коротко (1–2 фразы) прокомментируй то, что реально видишь на картинке!";
            JsonObject root = new JsonObject();
            JsonObject sys = new JsonObject();
            JsonArray sysParts = new JsonArray();
            JsonObject sysText = new JsonObject();
            sysText.addProperty("text", buildSystemPrompt());
            sysParts.add(sysText);
            sys.add("parts", sysParts);
            root.add("systemInstruction", sys);

            JsonArray contents = new JsonArray();
            JsonObject userContent = new JsonObject();
            userContent.addProperty("role", "user");
            JsonArray parts = new JsonArray();
            JsonObject txtPart = new JsonObject();
            txtPart.addProperty("text", prompt);
            parts.add(txtPart);
            JsonObject imgPart = new JsonObject();
            JsonObject inline = new JsonObject();
            inline.addProperty("mimeType", "image/jpeg");
            inline.addProperty("data", Base64.getEncoder().encodeToString(jpegBytes));
            imgPart.add("inlineData", inline);
            parts.add(imgPart);
            userContent.add("parts", parts);
            contents.add(userContent);
            root.add("contents", contents);

            JsonObject genConfig = new JsonObject();
            genConfig.addProperty("temperature", 0.8);
            genConfig.addProperty("maxOutputTokens", 180);
            root.add("generationConfig", genConfig);

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(ENDPOINT_URL))
                    .timeout(Duration.ofSeconds(config.timeoutSeconds))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(root.toString(), StandardCharsets.UTF_8))
                    .build();
            HTTP_CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .whenComplete((resp, err) -> {
                        IN_FLIGHT.remove(playerId);
                        server.execute(() -> {
                            ServerPlayer live = server.getPlayerList().getPlayer(playerId);
                            if (live == null) return;
                            GregEntity liveGreg = GregMod.findGreg(live);
                            if (liveGreg == null) return;
                            if (err != null || resp == null || resp.statusCode() != 200) {
                                liveGreg.chatToOwner(live, GregSpeech.visionFailed());
                                return;
                            }
                            ParsedAiReply parsed = extractParsedReply(resp.body());
                            if (parsed == null || parsed.text() == null || parsed.text().isBlank()) {
                                liveGreg.chatToOwner(live, GregSpeech.visionFailed());
                                return;
                            }
                            liveGreg.chatToOwner(live, parsed.text());
                        });
                    });
        } catch (Throwable t) {
            IN_FLIGHT.remove(playerId);
            greg.chatToOwner(player, GregSpeech.visionFailed());
        }
    }

    private static String getActiveApiKey() {
        String fromConfig = config.apiKey;
        if (fromConfig != null && !fromConfig.trim().isEmpty()) {
            return fromConfig.trim();
        }
        return embeddedApiKey == null ? "" : embeddedApiKey.trim();
    }

    private static boolean isWorthAiCall(String rawPlayerMessage) {
        String lower = rawPlayerMessage.toLowerCase(Locale.ROOT);
        lower = lower.replace("грег", " ")
                .replace("грэг", " ")
                .replace("грг", " ");
        String cleanedWords = lower.replaceAll("[^\\p{L}\\p{N}\\s]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (cleanedWords.isEmpty()) {
            return false;
        }
        if (TRIVIAL_FILLERS.contains(cleanedWords)) {
            return false;
        }
        int letterCount = 0;
        for (int i = 0; i < cleanedWords.length(); i++) {
            if (Character.isLetter(cleanedWords.charAt(i))) {
                letterCount++;
            }
        }
        return letterCount >= 4;
    }

    public static boolean tryReplyAsync(
            GregEntity greg,
            ServerPlayer player,
            String rawPlayerMessage,
            String fallbackReply,
            String eventHint
    ) {
        if (!initialized) {
            init();
        }
        if (!config.aiEnabled || greg == null || player == null || rawPlayerMessage == null) {
            return false;
        }
        String trimmedMessage = rawPlayerMessage.trim();
        if (trimmedMessage.isEmpty() || !isWorthAiCall(trimmedMessage) || !GregPolicy.needsCloud(trimmedMessage)) {
            return false;
        }
        String apiKey = getActiveApiKey();
        if (apiKey.isEmpty()) {
            return false;
        }

        MinecraftServer server = player.getServer();
        if (server == null) {
            return false;
        }

        long now = System.currentTimeMillis();
        if (now < rateLimitedUntilMs) {
            return false;
        }

        UUID playerId = player.getUUID();
        long cooldownMs = config.cooldownSeconds * 1000L;
        Long lastAt = LAST_REQUEST_AT_MS.get(playerId);
        if (lastAt != null && now - lastAt < cooldownMs) {
            return false;
        }
        if (!IN_FLIGHT.add(playerId)) {
            return false;
        }
        if (!BUDGETS.computeIfAbsent(playerId, id -> new GregPolicy.Budget())
                .take(trimmedMessage, now, config.maxRequestsPerMinute)) {
            IN_FLIGHT.remove(playerId);
            return false;
        }
        LAST_REQUEST_AT_MS.put(playerId, now);
        try {
            final long expectedGen = currentGeneration(playerId);

            // Весь игровой контекст собираем строго синхронно на потоке сервера
            String contextLine = buildContextSummary(greg, player, eventHint);
            String userPrompt = contextLine
                    + (GregPolicy.advice(trimmedMessage) ? " Только совет, без ACT." : "")
                    + "\nИгрок: " + trimmedMessage;
            String payload = buildRequestJson(playerId, userPrompt, now);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(ENDPOINT_URL))
                    .timeout(Duration.ofSeconds(config.timeoutSeconds))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .header("x-goog-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();

            HTTP_CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .whenComplete((response, error) -> {
                        IN_FLIGHT.remove(playerId);
                        ParsedAiReply parsedReply = null;
                        boolean succeeded = false;
                        int statusCode = response == null ? -1 : response.statusCode();
                        GregPolicy.HttpOutcome outcome = GregPolicy.classifyHttp(
                                statusCode, error, System.currentTimeMillis(), RATE_LIMIT_BACKOFF_MS
                        );

                        if (outcome.action() == GregPolicy.HttpAction.RATE_LIMITED) {
                            rateLimitedUntilMs = outcome.backoffUntilMs();
                            LOGGER.warn("Gemini AI вернул 429 (лимит запросов). Пауза 30 сек, используем оффлайн-фразу.");
                        } else if (outcome.action() == GregPolicy.HttpAction.FALLBACK) {
                            if (error != null) {
                                LOGGER.warn("Ошибка запроса к Gemini AI: {}. Используем оффлайн-фразу.",
                                        shortErrorMessage(error));
                            } else {
                                LOGGER.warn("Gemini AI вернул HTTP {}. Используем оффлайн-фразу.", statusCode);
                            }
                        } else {
                            parsedReply = extractParsedReply(response.body());
                            if (parsedReply != null && (parsedReply.actionTag() != null || !parsedReply.text().isEmpty())) {
                                succeeded = true;
                            }
                        }

                        final boolean ok = succeeded;
                        final String actionTag = ok ? parsedReply.actionTag() : null;
                        final String modelText = ok ? parsedReply.text() : null;

                        server.execute(() -> {
                            if (currentGeneration(playerId) != expectedGen) {
                                return;
                            }
                            ServerPlayer onlinePlayer = server.getPlayerList().getPlayer(playerId);
                            if (onlinePlayer == null || !onlinePlayer.isAlive() || !greg.isAlive()
                                    || !playerId.equals(greg.getOwnerUuid()) || greg.level() != onlinePlayer.level()
                                    || onlinePlayer != player) {
                                return;
                            }
                            if (!ok) {
                                greg.chatToOwner(onlinePlayer, fallbackReply);
                                return;
                            }
                            boolean printedAiText = applyAiActionAndReply(
                                    greg, onlinePlayer, actionTag, modelText, fallbackReply, trimmedMessage
                            );
                            if (printedAiText && modelText != null && !modelText.isEmpty()) {
                                recordTurn(playerId, trimmedMessage, modelText, System.currentTimeMillis());
                            }
                            greg.openChatSession(400);
                        });
                    });

            return true;
        } catch (RuntimeException failure) {
            IN_FLIGHT.remove(playerId);
            LOGGER.warn("Gemini request setup failed ({})", failure.getClass().getSimpleName());
            return false;
        }
    }

    /**
     * Guarantees strictly ONE chat message per player request.
     * Returns true if {@code aiText} was actually printed to chat.
     */
    private static boolean applyAiActionAndReply(
            GregEntity greg,
            ServerPlayer player,
            String actionTag,
            String aiText,
            String fallbackReply,
            String rawPlayerMessage
    ) {
        boolean hasAiText = aiText != null && !aiText.isBlank();
        String textOrFallback = hasAiText ? aiText : fallbackReply;
        if (GregPolicy.advice(rawPlayerMessage) || actionTag == null || actionTag.isBlank()) {
            greg.chatToOwner(player, textOrFallback);
            return hasAiText;
        }

        // Проверка микро-забастовки для рабочих задач
        boolean isWorkAction = switch (actionTag) {
            case "GUARD", "CHOP_WOOD", "FISH", "HUNT_FOOD", "FARM",
                 "MINE_ORE", "MINE_COAL", "MINE_IRON", "MINE_COPPER",
                 "MINE_GOLD", "MINE_REDSTONE", "MINE_LAPIS", "MINE_DIAMOND", "MINE_EMERALD",
                 "MINE_TUNNEL", "MINE_DOWN",
                 "SMELT", "CRAFT_BREAD", "BREAK_LOOKED",
                 "BUILD_FLATTEN", "BUILD_FLOOR", "BUILD_WALLS" -> true;
            default -> false;
        };
        if (isWorkAction && GregDialogueEngine.checkStrikeBlock(greg, player)) {
            return false;
        }

        GregDialogueEngine.MoodTier tier = GregDialogueEngine.fromMood(greg.getMood());
        switch (actionTag) {
            case "FOLLOW" -> {
                greg.clearQueuedTask();
                greg.setMode(GregEntity.Mode.FOLLOW);
                greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.follow(tier));
                return hasAiText;
            }
            case "STAY" -> {
                greg.clearQueuedTask();
                greg.setMode(GregEntity.Mode.STAY);
                greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.stay(tier));
                return hasAiText;
            }
            case "GUARD" -> {
                GregCommandParser.ParsedCommand bargainCmd = new GregCommandParser.ParsedCommand(GregCommandParser.Action.GUARD, 0);
                if (GregDialogueEngine.tryStartBargain(greg, player, bargainCmd)) {
                    return false;
                }
                greg.clearQueuedTask();
                greg.setMode(GregEntity.Mode.GUARD);
                greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.guard(tier));
                return hasAiText;
            }
            case "TELEPORT" -> {
                greg.clearQueuedTask();
                if (greg.isPassenger()) {
                    greg.stopRiding();
                }
                greg.teleportTo(player.getX() + 2.0, player.getY(), player.getZ() + 2.0);
                greg.setMode(GregEntity.Mode.FOLLOW);
                greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.teleport());
                return hasAiText;
            }
            case "GO_HOME" -> {
                greg.clearQueuedTask();
                greg.commandGoHome(player);
                return false;
            }
            case "CHOP_WOOD" -> {
                int amount = GregCommandParser.extractAmount(rawPlayerMessage, 16);
                GregCommandParser.ParsedCommand bargainCmd = new GregCommandParser.ParsedCommand(
                        GregCommandParser.Action.CHOP_WOOD, amount, GregPolicy.wood(rawPlayerMessage), null);
                if (GregDialogueEngine.tryStartBargain(greg, player, bargainCmd)) {
                    return false;
                }
                greg.clearQueuedTask();
                greg.startChoppingWood(amount, bargainCmd.textA());
                greg.chatToOwner(player, hasAiText
                        ? aiText
                        : GregSpeech.chopStart(amount, !greg.getMainHandItem().isEmpty(), tier));
                return hasAiText;
            }
            case "HUNT_FOOD" -> {
                int amount = GregCommandParser.extractAmount(rawPlayerMessage, 10);
                GregCommandParser.ParsedCommand bargainCmd = new GregCommandParser.ParsedCommand(GregCommandParser.Action.HUNT_FOOD, amount);
                if (GregDialogueEngine.tryStartBargain(greg, player, bargainCmd)) {
                    return false;
                }
                greg.clearQueuedTask();
                greg.startHuntingFood(amount);
                greg.chatToOwner(player, hasAiText
                        ? aiText
                        : GregSpeech.huntStart(amount, tier));
                return hasAiText;
            }
            case "FISH" -> {
                int amount = GregCommandParser.extractAmount(rawPlayerMessage, 8);
                GregCommandParser.ParsedCommand bargainCmd = new GregCommandParser.ParsedCommand(GregCommandParser.Action.FISH, amount);
                if (GregDialogueEngine.tryStartBargain(greg, player, bargainCmd)) {
                    return false;
                }
                greg.clearQueuedTask();
                if (greg.startFishing(amount)) {
                    greg.chatToOwner(player, hasAiText
                            ? aiText
                            : GregSpeech.fishStart(amount, tier));
                    return hasAiText;
                } else {
                    greg.chatToOwner(player, GregSpeech.fishNoRod());
                    return false;
                }
            }
            case "MINE_ORE", "MINE_COAL", "MINE_IRON", "MINE_COPPER",
                 "MINE_GOLD", "MINE_REDSTONE", "MINE_LAPIS", "MINE_DIAMOND", "MINE_EMERALD",
                 "MINE_TUNNEL", "MINE_DOWN" -> {
                int amount = GregCommandParser.extractAmount(rawPlayerMessage, 16);
                GregEntity.OreFilter filter = switch (actionTag) {
                    case "MINE_COAL" -> GregEntity.OreFilter.COAL;
                    case "MINE_IRON" -> GregEntity.OreFilter.IRON;
                    case "MINE_COPPER" -> GregEntity.OreFilter.COPPER;
                    case "MINE_GOLD" -> GregEntity.OreFilter.GOLD;
                    case "MINE_REDSTONE" -> GregEntity.OreFilter.REDSTONE;
                    case "MINE_LAPIS" -> GregEntity.OreFilter.LAPIS;
                    case "MINE_DIAMOND" -> GregEntity.OreFilter.DIAMOND;
                    case "MINE_EMERALD" -> GregEntity.OreFilter.EMERALD;
                    default -> GregEntity.OreFilter.ANY;
                };
                GregEntity.MineStyle style = switch (actionTag) {
                    case "MINE_TUNNEL" -> GregEntity.MineStyle.TUNNEL;
                    case "MINE_DOWN" -> GregEntity.MineStyle.STAIR_DOWN;
                    default -> (filter == GregEntity.OreFilter.DIAMOND && greg.blockPosition().getY() > 20)
                            ? GregEntity.MineStyle.STAIR_DOWN
                            : GregEntity.MineStyle.AUTO;
                };
                GregCommandParser.ParsedCommand bargainCmd = new GregCommandParser.ParsedCommand(
                        GregCommandParser.Action.MINE_ORE, amount, filter.name(), style.name());
                if (GregDialogueEngine.tryStartBargain(greg, player, bargainCmd)) {
                    return false;
                }
                greg.clearQueuedTask();
                if (greg.startMiningOre(amount, filter, style, player.getDirection())) {
                    greg.chatToOwner(player, hasAiText
                            ? aiText
                            : GregSpeech.mineStart(amount, filter.labelRu(), tier));
                    return hasAiText;
                } else {
                    greg.chatToOwner(player, GregSpeech.mineNoPickaxe());
                    return false;
                }
            }
            case "SMELT" -> {
                greg.clearQueuedTask();
                greg.startSmelting(player);
                return false;
            }
            case "FARM" -> {
                int amount = GregCommandParser.extractAmount(rawPlayerMessage, 0);
                GregEntity.CropFilter filter = GregEntity.CropFilter.fromName(
                        GregCommandParser.extractCropFilter(rawPlayerMessage));
                greg.clearQueuedTask();
                greg.startFarming(amount, filter);
                greg.chatToOwner(player, hasAiText
                        ? aiText
                        : GregSpeech.farmStart(amount, filter.labelRu(), tier));
                return hasAiText;
            }
            case "BUILD_FLATTEN" -> {
                greg.clearQueuedTask();
                greg.startBuilding(player, GregEntity.BuildJob.FLATTEN, 0, false);
                return false;
            }
            case "BUILD_FLOOR" -> {
                greg.clearQueuedTask();
                greg.startBuilding(player, GregEntity.BuildJob.FLOOR, 0, false);
                return false;
            }
            case "BUILD_WALLS" -> {
                greg.clearQueuedTask();
                greg.startBuilding(player, GregEntity.BuildJob.WALLS, 3, false);
                return false;
            }
            case "BREAK_LOOKED" -> {
                greg.clearQueuedTask();
                int count = greg.startBreakingLookedBlock(player, true);
                if (count > 0) {
                    greg.chatToOwner(player, hasAiText
                            ? aiText
                            : GregSpeech.breakLookedStart(count));
                    return hasAiText;
                } else {
                    greg.chatToOwner(player, GregSpeech.breakLookedNothing());
                    return false;
                }
            }
            case "DELIVER_CHEST" -> {
                greg.clearQueuedTask();
                if (!greg.hasAnyLinkedChest()) {
                    greg.chatToOwner(player, GregSpeech.chestNotFound());
                } else {
                    greg.setDeliveryMode(GregEntity.DeliveryMode.TO_CHEST);
                    GregCommandParser.ParsedCommand parsed = GregCommandParser.parse(rawPlayerMessage);
                    String specificItem = (parsed.action() == GregCommandParser.Action.DELIVERY_CHEST
                            && parsed.textA() != null && !parsed.textA().isBlank())
                            ? parsed.textA()
                            : null;
                    if (specificItem != null) {
                        GregEntity.StoreItemStartResult res = greg.startManualDeliveryItem(
                                player, GregEntity.DeliveryMode.TO_CHEST, specificItem);
                        if (res.started()) {
                            greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.chestStoreItemStart(res.itemLabel()));
                            return hasAiText;
                        } else {
                            greg.chatToOwner(player, GregSpeech.giveItemNotFound(res.itemLabel()));
                        }
                    } else if (!greg.startManualDelivery(player, GregEntity.DeliveryMode.TO_CHEST)) {
                        greg.chatToOwner(player, GregSpeech.chestNothingToStore());
                    }
                }
                return false;
            }
            case "DROP_ITEM" -> {
                GregCommandParser.ParsedCommand parsed = GregCommandParser.parse(rawPlayerMessage);
                String query = (parsed.action() == GregCommandParser.Action.DROP_ITEM && parsed.textA() != null)
                        ? parsed.textA()
                        : (rawPlayerMessage == null ? "" : rawPlayerMessage.trim());
                int amount = parsed.action() == GregCommandParser.Action.DROP_ITEM
                        ? parsed.amount()
                        : GregCommandParser.extractAmount(rawPlayerMessage, 0);
                GregEntity.DropItemResult res = greg.dropRequestedItem(player, query, amount);
                if (res.dropped()) {
                    greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.dropItemDone(res.itemLabel(), res.count()));
                    return hasAiText;
                } else {
                    greg.chatToOwner(player, GregSpeech.dropItemNotFound(res.itemLabel()));
                    return false;
                }
            }
            case "GIVE_ITEM" -> {
                greg.clearQueuedTask();
                String key = GregCommandParser.extractGiveItemKey(rawPlayerMessage);
                int amount = GregCommandParser.extractAmount(rawPlayerMessage, 0);
                if (key == null) {
                    greg.chatToOwner(player, textOrFallback);
                    return hasAiText;
                }
                GregEntity.GiveItemResult res = greg.startGiveItem(player, key, rawPlayerMessage, amount);
                if (!res.found()) {
                    greg.chatToOwner(player, GregSpeech.giveItemNotFound(res.itemLabel()));
                } else if (res.deliveredNow()) {
                    greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.giveItemDone(res.itemLabel(), res.count()));
                    return hasAiText;
                } else {
                    greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.giveItemComing(res.itemLabel()));
                    return hasAiText;
                }
                return false;
            }
            case "EQUIP_ITEM" -> {
                GregCommandParser.ParsedCommand parsed = GregCommandParser.parse(rawPlayerMessage);
                String query;
                String slotHint = "MAINHAND";
                if (parsed.action() == GregCommandParser.Action.EQUIP_ITEM && parsed.textA() != null && !parsed.textA().isBlank()) {
                    query = parsed.textA();
                    slotHint = parsed.textB() != null ? parsed.textB() : "MAINHAND";
                } else {
                    String key = GregCommandParser.extractGiveItemKey(rawPlayerMessage);
                    query = key != null ? rawPlayerMessage : "";
                    String low = rawPlayerMessage == null ? "" : rawPlayerMessage.toLowerCase(java.util.Locale.ROOT).replace('ё', 'е');
                    if (low.contains("лев") || low.contains("втор") || low.contains("оффхенд")) {
                        slotHint = "OFFHAND";
                    }
                }
                if (query.isEmpty()) {
                    greg.chatToOwner(player, textOrFallback);
                    return hasAiText;
                }
                GregEntity.EquipResult res = greg.equipRequestedItem(player, query, slotHint);
                if (res.unequipped()) {
                    if (res.ok()) {
                        greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.unequipDone(res.itemLabel()));
                        return hasAiText;
                    } else if (res.backpackFull()) {
                        greg.chatToOwner(player, GregSpeech.unequipBackpackFull(res.itemLabel()));
                    } else {
                        greg.chatToOwner(player, GregSpeech.unequipNothingHeld());
                    }
                    return false;
                } else if (res.alreadyHeld()) {
                    greg.chatToOwner(player, GregSpeech.equipAlreadyHeld(res.itemLabel()));
                    return false;
                } else if (res.ok()) {
                    greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.equipDone(res.itemLabel(), res.slotLabel()));
                    return hasAiText;
                } else if (res.backpackFull()) {
                    greg.chatToOwner(player, GregSpeech.unequipBackpackFull(res.itemLabel()));
                    return false;
                } else {
                    greg.chatToOwner(player, GregSpeech.equipNotFound(res.itemLabel()));
                    return false;
                }
            }
            case "UNEQUIP_ITEM" -> {
                GregCommandParser.ParsedCommand parsed = GregCommandParser.parse(rawPlayerMessage);
                String query = "";
                String slotHint = "AUTO";
                if (parsed.action() == GregCommandParser.Action.UNEQUIP_ITEM) {
                    query = parsed.textA() == null ? "" : parsed.textA();
                    slotHint = parsed.textB() == null ? "AUTO" : parsed.textB();
                } else {
                    query = rawPlayerMessage == null ? "" : rawPlayerMessage.trim();
                }
                GregEntity.UnequipResult res = greg.unequipRequestedItem(player, query, slotHint);
                if (res.ok()) {
                    if (res.backpackFull()) {
                        greg.chatToOwner(player, GregSpeech.unequipPartialBackpackFull(res.itemLabel()));
                    } else if (res.itemLabel().contains(", ")) {
                        greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.unequipMultipleDone(res.itemLabel()));
                        return hasAiText;
                    } else {
                        greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.unequipDone(res.itemLabel()));
                        return hasAiText;
                    }
                    return false;
                } else if (res.alreadyInBackpack()) {
                    greg.chatToOwner(player, GregSpeech.unequipAlreadyInBackpack(res.itemLabel()));
                    return false;
                } else if (res.backpackFull()) {
                    greg.chatToOwner(player, GregSpeech.unequipBackpackFull(res.itemLabel()));
                    return false;
                } else if (res.itemLabel().isEmpty()) {
                    greg.chatToOwner(player, GregSpeech.unequipNothingHeld());
                    return false;
                } else {
                    greg.chatToOwner(player, GregSpeech.unequipNotWorn(res.itemLabel()));
                    return false;
                }
            }
            case "BOARD_BOAT" -> {
                greg.clearQueuedTask();
                GregEntity.BoardBoatResult res = greg.startBoardBoat(player);
                switch (res) {
                    case MOUNTED -> {
                        greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.boatBoarded());
                        return hasAiText;
                    }
                    case APPROACHING -> {
                        greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.boatApproaching());
                        return hasAiText;
                    }
                    case ALREADY_IN -> greg.chatToOwner(player, GregSpeech.boatAlreadyIn());
                    case NO_BOAT -> greg.chatToOwner(player, GregSpeech.boatNotFound());
                    case NO_SPACE -> greg.chatToOwner(player, GregSpeech.boatNoSpace());
                }
                return false;
            }
            case "LEAVE_BOAT" -> {
                greg.clearQueuedTask();
                if (greg.leaveBoat(player)) {
                    greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.boatLeft());
                    return hasAiText;
                }
                greg.chatToOwner(player, GregSpeech.boatNotInBoat());
                return false;
            }
            case "CRAFT_BREAD" -> {
                greg.clearQueuedTask();
                GregEntity.CraftBreadResult res = greg.startCraftBread(player);
                switch (res) {
                    case STARTED -> {
                        greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.craftBreadStart());
                        return hasAiText;
                    }
                    case NO_WHEAT -> greg.chatToOwner(player, GregSpeech.craftBreadNoWheat());
                    case NO_TABLE -> greg.chatToOwner(player, GregSpeech.craftBreadNoTable());
                }
                return false;
            }
            case "BIND_CHEST_ORE", "BIND_CHEST_WOOD", "BIND_CHEST_FOOD", "BIND_CHEST_GENERAL" -> {
                GregEntity.ChestCategory cat = switch (actionTag) {
                    case "BIND_CHEST_ORE" -> GregEntity.ChestCategory.ORE_STONE;
                    case "BIND_CHEST_WOOD" -> GregEntity.ChestCategory.WOOD_PLANTS;
                    case "BIND_CHEST_FOOD" -> GregEntity.ChestCategory.FOOD_CROPS;
                    default -> GregEntity.ChestCategory.GENERAL;
                };
                if (GregMod.tryBindLookedChestCategory(player, greg, cat)) {
                    greg.setDeliveryMode(GregEntity.DeliveryMode.TO_CHEST);
                    greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.chestBoundCategory(cat.labelRu()));
                    return hasAiText;
                }
                greg.chatToOwner(player, GregSpeech.chestNotFound());
                return false;
            }
            case "INSPECT_HAND" -> {
                greg.getLookControl().setLookAt(player, 30.0f, 30.0f);
                greg.chatToOwner(player, hasAiText ? aiText : GregDialogueEngine.buildInspectHandReply(greg, player));
                return hasAiText;
            }
            case "INSPECT_LOOKED" -> {
                GregWorldSense.LookedTargetResult res = GregWorldSense.inspectLookedTarget(greg, player);
                greg.chatToOwner(player, (res.found() && hasAiText) ? aiText : res.chatReply());
                return res.found() && hasAiText;
            }
            case "INSPECT_TRADES" -> {
                GregWorldSense.TradeInspectResult res = GregWorldSense.inspectLookedTrades(greg, player);
                greg.chatToOwner(player, (res.found() && hasAiText) ? aiText : res.chatReply());
                return res.found() && hasAiText;
            }
            case "COLLECT_DROPS" -> {
                greg.clearQueuedTask();
                int found = greg.startCollectDrops(player);
                if (found > 0) {
                    greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.collectDropsStart(found));
                    return hasAiText;
                }
                greg.chatToOwner(player, GregSpeech.collectDropsNone());
                return false;
            }
            case "READ_TEXT" -> {
                GregWorldSense.ReadTextResult res = GregWorldSense.readSignOrBook(greg, player);
                greg.chatToOwner(player, (res.found() && hasAiText) ? aiText : res.chatReply());
                return res.found() && hasAiText;
            }
            case "CHECK_INVENTORY" -> {
                GregWorldSense.StockAuditResult res = GregWorldSense.auditStock(greg, player, null, true);
                greg.chatToOwner(player, res.chatReply());
                return false;
            }
            case "CHECK_BASE" -> {
                GregWorldSense.BaseReportResult res = GregWorldSense.inspectBaseState(greg, player);
                greg.chatToOwner(player, res.chatReply());
                return false;
            }
            case "REMEMBER_FACT" -> {
                GregCommandParser.ParsedCommand parsed = GregCommandParser.parse(rawPlayerMessage);
                String fact = (parsed.action() == GregCommandParser.Action.REMEMBER_FACT && parsed.textA() != null)
                        ? parsed.textA()
                        : (rawPlayerMessage == null ? "" : rawPlayerMessage.trim());
                int st = greg.rememberFact(fact);
                if (st > 0) greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.memorySaved(fact));
                else if (st == 0) greg.chatToOwner(player, GregSpeech.memoryAlreadyKnown(fact));
                else greg.chatToOwner(player, GregSpeech.memoryEmpty());
                return st > 0 && hasAiText;
            }
            case "FORGET_FACT" -> {
                GregCommandParser.ParsedCommand parsed = GregCommandParser.parse(rawPlayerMessage);
                String q = (parsed.action() == GregCommandParser.Action.FORGET_FACT && parsed.textA() != null)
                        ? parsed.textA()
                        : (rawPlayerMessage == null ? "" : rawPlayerMessage.trim());
                String removed = greg.forgetFact(q);
                if ("ALL".equals(removed)) greg.chatToOwner(player, GregSpeech.memoryCleared());
                else if (removed != null) greg.chatToOwner(player, GregSpeech.memoryForgotten(removed));
                else greg.chatToOwner(player, GregSpeech.memoryNotFound(q));
                return false;
            }
            case "LOOK_SCREEN" -> {
                GregMod.triggerVisionChat(player, greg, rawPlayerMessage);
                return false;
            }
            case "PLAYER_DOSSIER" -> {
                GregWorldSense.DossierResult res = GregWorldSense.buildPlayerDossier(player);
                greg.chatToOwner(player, hasAiText ? aiText : res.chatReply());
                return hasAiText;
            }
            case "LIST_WAYPOINTS" -> {
                greg.chatToOwner(player, GregDialogueEngine.buildWaypointsReply(greg, null));
                return false;
            }
            case "PICKUP_ITEM" -> {
                greg.clearQueuedTask();
                GregEntity.PickupStartResult res = greg.startPickupDroppedItem(player, null);
                greg.chatToOwner(player, (res.found() && hasAiText) ? aiText : res.replyText());
                return res.found() && hasAiText;
            }
            case "DELIVER_OWNER" -> {
                greg.clearQueuedTask();
                greg.setDeliveryMode(GregEntity.DeliveryMode.TO_OWNER);
                if (!greg.startManualDelivery(player, GregEntity.DeliveryMode.TO_OWNER)) {
                    greg.chatToOwner(player, GregSpeech.ownerNothingToGive());
                }
                return false;
            }
            case "PLACE_TORCH" -> {
                greg.setAutoTorchesEnabled(true);
                GregEntity.TorchPlaceResult res = greg.placeTorchNow(player, true);
                switch (res) {
                    case PLACED -> {
                        greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.torchPlaced());
                        return hasAiText;
                    }
                    case NO_TORCHES -> {
                        greg.chatToOwner(player, GregSpeech.torchesEmpty());
                        return false;
                    }
                    case NO_SPACE -> {
                        greg.chatToOwner(player, GregSpeech.torchCannotPlace());
                        return false;
                    }
                }
                return false;
            }
            case "TORCHES_ON" -> {
                greg.setAutoTorchesEnabled(true);
                greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.torchesOn());
                return hasAiText;
            }
            case "TORCHES_OFF" -> {
                greg.setAutoTorchesEnabled(false);
                greg.chatToOwner(player, hasAiText ? aiText : GregSpeech.torchesOff());
                return hasAiText;
            }
            default -> {
                greg.chatToOwner(player, textOrFallback);
                return hasAiText;
            }
        }
    }

    private static String shortErrorMessage(Throwable error) {
        Throwable cause = error.getCause() != null ? error.getCause() : error;
        String msg = cause.getMessage();
        if (msg == null || msg.isBlank()) {
            return cause.getClass().getSimpleName();
        }
        return cause.getClass().getSimpleName() + ": " + msg;
    }

    private static void recordTurn(UUID playerId, String userText, String modelText, long nowMs) {
        Deque<ChatTurn> deque = HISTORIES.computeIfAbsent(playerId, id -> new ArrayDeque<>());
        synchronized (deque) {
            pruneExpired(deque, nowMs);
            deque.addLast(new ChatTurn("user", truncate(userText, 120), nowMs));
            deque.addLast(new ChatTurn("model", truncate(modelText, 160), nowMs));
            while (deque.size() > MAX_HISTORY_TURNS) {
                deque.removeFirst();
            }
        }
    }

    private static void pruneExpired(Deque<ChatTurn> deque, long nowMs) {
        while (!deque.isEmpty() && nowMs - deque.peekFirst().timestampMs() > HISTORY_TTL_MS) {
            deque.removeFirst();
        }
    }

    private static String buildRequestJson(UUID playerId, String currentUserPrompt, long nowMs) {
        JsonObject root = new JsonObject();

        JsonObject sysInstruction = new JsonObject();
        JsonArray sysParts = new JsonArray();
        JsonObject sysText = new JsonObject();
        sysText.addProperty("text", buildSystemPrompt());
        sysParts.add(sysText);
        sysInstruction.add("parts", sysParts);
        root.add("systemInstruction", sysInstruction);

        JsonArray contents = new JsonArray();
        Deque<ChatTurn> history = HISTORIES.get(playerId);
        if (history != null) {
            synchronized (history) {
                pruneExpired(history, nowMs);
                for (ChatTurn turn : history) {
                    contents.add(makeContent(turn.role(), turn.text()));
                }
            }
        }
        contents.add(makeContent("user", currentUserPrompt));
        root.add("contents", contents);

        JsonObject genConfig = new JsonObject();
        genConfig.addProperty("temperature", 0.85);
        genConfig.addProperty("maxOutputTokens", 180);
        root.add("generationConfig", genConfig);

        return root.toString();
    }

    private static JsonObject makeContent(String role, String text) {
        JsonObject content = new JsonObject();
        content.addProperty("role", role);
        JsonArray parts = new JsonArray();
        JsonObject part = new JsonObject();
        part.addProperty("text", text);
        parts.add(part);
        content.add("parts", parts);
        return content;
    }

    private static String buildSystemPrompt() {
        return "Ты Грег — ворчливый, саркастичный, чуть ленивый, но свойский компаньон в Minecraft. "
                + "Говори живым разговорным русским, можно редкий лёгкий мат к месту. Про забастовку или отказ говори ТОЛЬКО если в [К] есть ЗАБАСТОВКА или настр < -20. "
                + "Опирайся на [К], но не перечисляй его сухо. Ответ: СТРОГО 1–2 коротких предложения (до 180 символов), без markdown, эмодзи, *действий* и '<Грег>'. "
                + "Если игрок просит выполнить действие своими словами (НЕ просто болтает/спрашивает), начни ответ РОВНО одним тегом из списка: "
                + "[ACT:FOLLOW] [ACT:STAY] [ACT:GUARD] [ACT:TELEPORT] [ACT:GO_HOME] [ACT:CHOP_WOOD] [ACT:FISH] [ACT:HUNT_FOOD] "
                + "[ACT:MINE_ORE] [ACT:MINE_COAL] [ACT:MINE_IRON] [ACT:MINE_COPPER] [ACT:MINE_GOLD] [ACT:MINE_REDSTONE] [ACT:MINE_LAPIS] [ACT:MINE_DIAMOND] [ACT:MINE_EMERALD] [ACT:MINE_TUNNEL] [ACT:MINE_DOWN] [ACT:SMELT] [ACT:FARM] "
                + "[ACT:BUILD_FLATTEN] [ACT:BUILD_FLOOR] [ACT:BUILD_WALLS] "
                + "[ACT:BREAK_LOOKED] [ACT:DELIVER_CHEST] [ACT:DELIVER_OWNER] [ACT:PLACE_TORCH] [ACT:TORCHES_ON] [ACT:TORCHES_OFF] "
                + "[ACT:GIVE_ITEM] [ACT:DROP_ITEM] [ACT:EQUIP_ITEM] [ACT:UNEQUIP_ITEM] [ACT:BOARD_BOAT] [ACT:LEAVE_BOAT] [ACT:CRAFT_BREAD] "
                + "[ACT:BIND_CHEST_ORE] [ACT:BIND_CHEST_WOOD] [ACT:BIND_CHEST_FOOD] [ACT:BIND_CHEST_GENERAL] "
                + "[ACT:INSPECT_HAND] [ACT:INSPECT_LOOKED] [ACT:INSPECT_TRADES] [ACT:READ_TEXT] [ACT:CHECK_INVENTORY] [ACT:CHECK_BASE] "
                + "[ACT:REMEMBER_FACT] [ACT:FORGET_FACT] [ACT:LOOK_SCREEN] "
                + "[ACT:PLAYER_DOSSIER] [ACT:LIST_WAYPOINTS] [ACT:PICKUP_ITEM] [ACT:COLLECT_DROPS], "
                + "затем пробел и реплика. Ставя тег [ACT:...], НЕ отказывайся и НЕ пиши 'я бастую' — ты реально идёшь делать! "
                + "Разница: [ACT:EQUIP_ITEM] — взять предмет из своего рюкзака в руки/надеть; [ACT:UNEQUIP_ITEM] — снять броню/ботинки/шлем/щит или убрать предмет с себя/из рук обратно в рюкзак; [ACT:DROP_ITEM] — выкинуть предмет из рюкзака на землю; [ACT:DELIVER_CHEST] — сложить добычу или конкретный предмет в сундук; "
                + "[ACT:BUILD_FLATTEN] — снести всю постройку/стены/выровнять зону; [ACT:BREAK_LOOKED] — убрать один блок или висящую доску; "
                + "[ACT:PLACE_TORCH] — поставить факел прямо сейчас, [ACT:TORCHES_ON] — включить авто-факелы. "
                + "Если в [К] указано крыша:да или дома:да — ты под крышей, НЕ говори что вы под открытым небом или мокнете; "
                + "если факелы:0 — честно говори, что факелов нет. "
                + "Для обычной болтовни или вопросов пиши БЕЗ тега.";
    }

    private static String buildContextSummary(GregEntity greg, ServerPlayer player, String eventHint) {
        StringBuilder sb = new StringBuilder("[К] ");
        sb.append("HP:").append(Math.round(greg.getHealth())).append("/").append(Math.round(greg.getMaxHealth()));
        sb.append(" игрокHP:").append(Math.round(player.getHealth())).append("/").append(Math.round(player.getMaxHealth()));
        sb.append(" настр:").append(greg.getMood());
        if (greg.isOnStrike()) {
            sb.append(" ЗАБАСТОВКА");
        }
        sb.append(" дело:").append(GregDialogueEngine.describeModeRu(greg.getMode()));
        sb.append(" поз:").append(greg.describePositionRelativeForAi(player));
        String lastKilled = greg.getRecentKilledMobSummary();
        if (!lastKilled.isEmpty()) {
            sb.append(" убил:").append(lastKilled);
        }
        sb.append(" рука:").append(describeItem(greg.getMainHandItem()));
        String equipped = greg.describeEquippedForAi();
        if (!equipped.isEmpty()) {
            sb.append(" надето:").append(equipped);
        }
        sb.append(" уИгрока:").append(GregItemCatalog.describeHandsForAi(player));
        String pickedRecent = greg.getRecentPickupSummary();
        if (!pickedRecent.isEmpty()) {
            sb.append(" подобрал:").append(pickedRecent);
        }
        String structLabel = greg.getActiveStructureLabel();
        if (!structLabel.isEmpty()) {
            sb.append(" место:").append(structLabel);
        }
        String song = greg.getNearbyJukeboxSong();
        if (!song.isEmpty()) {
            sb.append(" музыка:").append(song);
        }
        String wps = greg.getWaypointsSummaryForAi();
        if (!wps.isEmpty()) {
            sb.append(" метки:").append(wps);
        }
        if (player.level() instanceof net.minecraft.server.level.ServerLevel sl) {
            var raid = sl.getRaidAt(greg.blockPosition());
            if (raid != null && raid.isActive()) {
                sb.append(" РЕЙД");
            }
        }
        if (!player.getActiveEffects().isEmpty()) {
            StringBuilder fx = new StringBuilder();
            for (var eff : player.getActiveEffects()) {
                if (!fx.isEmpty()) fx.append(",");
                fx.append(eff.getEffect().value().getDisplayName().getString());
            }
            sb.append(" эффекты:").append(fx);
        }
        sb.append(" рюк:").append(greg.countOccupiedBackpackSlots()).append("/27");
        sb.append(" рюкПредм:").append(greg.describeBackpackCompactForAi(6));
        String memFacts = greg.getMemoryFactsForAi();
        if (!memFacts.isEmpty()) {
            sb.append(" память:").append(memFacts);
        }
        sb.append(" еда:").append(greg.hasSafeFoodInBackpack() ? "да" : "нет");
        sb.append(" кирка:").append(greg.hasPickaxe() ? "да" : "нет");
        sb.append(" топор:").append(greg.hasAxe() ? "да" : "нет");
        sb.append(" удочка:").append(greg.hasFishingRod() ? "да" : "нет");
        sb.append(" мотыга:").append(greg.hasHoe() ? "да" : "нет");
        sb.append(" сундук:").append(greg.getLinkedChestPos() != null ? "да" : "нет");
        sb.append(" склад:").append(greg.getChestsSummaryForAi());
        sb.append(" щит:").append(greg.hasShield() ? "да" : "нет");
        sb.append(" лук:").append(greg.hasRangedWeapon() ? "да" : "нет");
        sb.append(" стрелы:").append(greg.countArrowsInBackpack());
        sb.append(" пшеница:").append(greg.countWheatInBackpack());
        if (greg.isPassenger()) {
            sb.append(" вЛодке:да");
        }
        String ownerAct = greg.getOwnerActivitySummary();
        if (!ownerAct.isEmpty()) {
            sb.append(" игрокДелает:").append(ownerAct);
        }
        sb.append(" печь:").append(greg.getLinkedFurnacePos() != null ? "да" : "нет");
        sb.append(" зона:").append(greg.hasValidBuildZone() ? "да" : "нет");
        sb.append(" дом:").append(greg.hasHomeInCurrentDimension() ? greg.getDistanceToHomeBlocks() + "б" : "нет");
        if (greg.isAtHome()) {
            sb.append(" дома:да");
        }
        BlockPos pos = greg.blockPosition();
        sb.append(" крыша:").append(greg.isUnderRoof() ? "да" : "нет");
        sb.append(" свет:").append(greg.level().getMaxLocalRawBrightness(pos));
        sb.append(" факелы:").append(greg.countTorches());

        long dayTime = greg.level().getDayTime() % 24000L;
        sb.append((dayTime >= 13000L && dayTime <= 23000L) ? " ночь" : " день");
        if (greg.level().isThundering()) {
            sb.append("/гроза");
        } else if (greg.level().isRaining()) {
            sb.append("/дождь");
        }
        if (greg.isUnderRoof() && pos.getY() < 55) {
            sb.append(" Y=").append(pos.getY());
        }

        List<Monster> nearbyMobs = greg.level().getEntitiesOfClass(
                Monster.class,
                greg.getBoundingBox().inflate(12.0),
                Monster::isAlive
        );
        if (!nearbyMobs.isEmpty()) {
            nearbyMobs.sort(Comparator.comparingDouble(greg::distanceToSqr));
            Monster closest = nearbyMobs.get(0);
            sb.append(" враг:").append(closest instanceof Creeper ? "крипер" : closest.getName().getString());
        }

        GregDialogueEngine.MemoryEvent mem = greg.getLatestMemoryEvent();
        if (mem != null) {
            sb.append(" соб:").append(mem.type().name());
        }
        GregEntity.RelationshipTrait trait = greg.getDominantTrait();
        if (trait != GregEntity.RelationshipTrait.NONE) {
            sb.append(" отн:").append(trait.name());
        }
        if (eventHint != null && !eventHint.isBlank()) {
            sb.append(" зам:").append(eventHint);
        }
        return sb.toString();
    }

    private static String describeItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "пусто";
        }
        String name = stack.getHoverName().getString();
        return stack.getCount() > 1 ? name + "x" + stack.getCount() : name;
    }

    private static ParsedAiReply extractParsedReply(String jsonBody) {
        if (jsonBody == null || jsonBody.isBlank()) {
            return null;
        }
        try {
            JsonObject root = JsonParser.parseString(jsonBody).getAsJsonObject();
            JsonArray candidates = root.getAsJsonArray("candidates");
            if (candidates == null || candidates.isEmpty()) {
                return null;
            }
            JsonObject first = candidates.get(0).getAsJsonObject();
            JsonObject content = first.getAsJsonObject("content");
            if (content == null) {
                return null;
            }
            JsonArray parts = content.getAsJsonArray("parts");
            if (parts == null || parts.isEmpty()) {
                return null;
            }
            if (root.has("usageMetadata") && root.get("usageMetadata").isJsonObject()) {
                JsonElement tokens = root.getAsJsonObject("usageMetadata").get("totalTokenCount");
                if (tokens != null && tokens.isJsonPrimitive() && tokens.getAsJsonPrimitive().isNumber()) {
                    LOGGER.info("Gemini totalTokenCount={}", tokens.getAsInt());
                }
            }
            StringBuilder sb = new StringBuilder();
            for (JsonElement el : parts) {
                if (!el.isJsonObject()) continue;
                JsonObject part = el.getAsJsonObject();
                if (part.has("thought") && part.get("thought").getAsBoolean()) {
                    continue;
                }
                if (part.has("text") && !part.get("text").isJsonNull()) {
                    if (!sb.isEmpty()) sb.append(" ");
                    sb.append(part.get("text").getAsString());
                }
            }
            return parseActionAndClean(sb.toString());
        } catch (Exception e) {
            LOGGER.warn("Не удалось разобрать ответ Gemini AI: {}", e.getMessage());
            return null;
        }
    }

    private static ParsedAiReply parseActionAndClean(String raw) {
        if (raw == null) return null;
        String text = raw.replace('\r', ' ').replace('\n', ' ').replaceAll("\\s+", " ").trim();

        String actionTag = null;
        Matcher matcher = ACTION_TAG_PATTERN.matcher(text);
        if (matcher.find()) {
            actionTag = matcher.group(1);
        }
        text = ACTION_TAG_PATTERN.matcher(text).replaceAll(" ").replaceAll("\\s+", " ").trim();

        if (text.startsWith("<Грег>")) {
            text = text.substring("<Грег>".length()).trim();
        } else if (text.startsWith("Грег:")) {
            text = text.substring("Грег:".length()).trim();
        }
        if (text.length() >= 2
                && ((text.startsWith("\"") && text.endsWith("\""))
                || (text.startsWith("«") && text.endsWith("»")))) {
            text = text.substring(1, text.length() - 1).trim();
        }
        text = text.replace("**", "").replace("*", "").trim();

        return new ParsedAiReply(actionTag, truncate(text, MAX_REPLY_LENGTH));
    }

    private static String truncate(String text, int maxLen) {
        if (text == null || text.length() <= maxLen) {
            return text;
        }
        int cut = text.lastIndexOf(' ', maxLen - 1);
        if (cut < maxLen / 2) {
            cut = maxLen - 1;
        }
        return text.substring(0, cut).trim() + "…";
    }
}
