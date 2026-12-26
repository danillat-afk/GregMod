package com.danil.gregmod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class GregDialogueEngine {

    public enum MoodTier {
        ANGRY,
        NEUTRAL,
        BRO
    }

    public enum EventType {
        CREEPER_SCARE,
        FRIENDLY_FIRE,
        REVIVED,
        CAUGHT_FISH,
        CHOPPED_BAREHAND,
        OWNER_NEAR_DEATH,
        OWNER_ON_FIRE,
        MOB_KILLED,
        GOT_FOOD,
        STRIKE_RESOLVED,
        OWNER_CHEATED,
        BRIBED_WITH_FOOD,
        FISH_JUNK_OR_EMPTY,
        PICKED_UP_ITEM
    }

    public record MemoryEvent(EventType type, String detail, long gameTime) {}

    public enum PendingTopic {
        NONE,
        OFFER_CHOP_WOOD,
        OFFER_GUARD,
        OFFER_FOLLOW,
        OFFER_FISH,
        OFFER_HUNT_FOOD,
        OFFER_MINE_ORE,
        OFFER_GO_HOME,
        TELLING_JOKES,
        WAIT_APOLOGY,
        ASKED_FOR_FOOD,
        PLAYING_RPS,
        WAIT_DIAMOND_COUNT,
        BARGAIN_CONFIRM
    }

    private static final String[] RPS_NAMES = {"камень", "ножницы", "бумага"};

    public static MoodTier fromMood(int mood) {
        if (mood <= -25) return MoodTier.ANGRY;
        if (mood >= 40) return MoodTier.BRO;
        return MoodTier.NEUTRAL;
    }

    public static boolean checkStrikeBlock(GregEntity greg, ServerPlayer player) {
        if (!greg.isOnStrike()) {
            return false;
        }
        greg.setPendingTopic(PendingTopic.WAIT_APOLOGY);
        greg.openChatSession(400);
        String msg = greg.getDominantTrait() == GregEntity.RelationshipTrait.ABUSIVE
                ? GregSpeech.traitStrikeAbusive()
                : GregSpeech.strikeRefuse();
        greg.chatToOwner(player, msg);
        return true;
    }

    public static boolean isHighStress(GregEntity greg, Player owner) {
        if (greg.getHealth() <= greg.getMaxHealth() * 0.35f) {
            return true;
        }
        if (owner != null && owner.getHealth() <= owner.getMaxHealth() * 0.35f) {
            return true;
        }
        List<Creeper> creepers = greg.level().getEntitiesOfClass(
                Creeper.class,
                greg.getBoundingBox().inflate(8.0),
                Creeper::isAlive
        );
        if (!creepers.isEmpty()) {
            return true;
        }
        List<Monster> monsters = greg.level().getEntitiesOfClass(
                Monster.class,
                greg.getBoundingBox().inflate(8.0),
                Monster::isAlive
        );
        if (monsters.size() >= 3) {
            return true;
        }
        if (!monsters.isEmpty() && greg.level().getMaxLocalRawBrightness(greg.blockPosition()) < 6) {
            return true;
        }
        return false;
    }

    public static String buildRiskForecast(GregEntity greg, GregCommandParser.Action action) {
        if (action != GregCommandParser.Action.CHOP_WOOD
                && action != GregCommandParser.Action.FISH
                && action != GregCommandParser.Action.HUNT_FOOD
                && action != GregCommandParser.Action.MINE_ORE
                && action != GregCommandParser.Action.GUARD) {
            return "";
        }
        long dayTime = greg.level().getDayTime() % 24000L;
        boolean night = dayTime >= 13000L && dayTime <= 23000L;
        boolean storm = greg.level().isThundering();
        boolean lowHp = greg.getHealth() < greg.getMaxHealth() * 0.6f;
        boolean bareHand = greg.getMainHandItem().isEmpty()
                && (action == GregCommandParser.Action.CHOP_WOOD || action == GregCommandParser.Action.GUARD);
        boolean noTorchesForMine = action == GregCommandParser.Action.MINE_ORE && !greg.hasTorches();

        if (!night && !storm && !lowHp && !bareHand && !noTorchesForMine) {
            return "";
        }

        int chance = 78;
        if (night) chance -= 22;
        if (storm) chance -= 15;
        if (lowHp) chance -= 28;
        if (bareHand) chance -= 20;
        if (noTorchesForMine) chance -= 15;
        chance = Math.max(8, Math.min(85, chance + greg.getRandom().nextInt(11) - 5));
        return " " + GregSpeech.riskForecast(chance);
    }

    public static boolean tryStartBargain(
            GregEntity greg,
            ServerPlayer player,
            GregCommandParser.ParsedCommand cmd
    ) {
        if (greg.isOnStrike()) {
            return false;
        }
        GregCommandParser.Action action = cmd.action();
        boolean isCombat = action == GregCommandParser.Action.GUARD
                || action == GregCommandParser.Action.PRONOUN_ATTACK;
        boolean isRiskyWork = action == GregCommandParser.Action.CHOP_WOOD
                || action == GregCommandParser.Action.FISH
                || action == GregCommandParser.Action.HUNT_FOOD
                || action == GregCommandParser.Action.MINE_ORE;
        if (!isCombat && !isRiskyWork) {
            return false;
        }

        long dayTime = greg.level().getDayTime() % 24000L;
        boolean nightOrStorm = (dayTime >= 13000L && dayTime <= 23000L) || greg.level().isThundering();

        // Условие 1: HP Грега < 45% и нет безопасной еды
        if (greg.getHealth() < greg.getMaxHealth() * 0.45f && !greg.hasSafeFoodInBackpack()) {
            greg.setPendingBargain(cmd, "FOOD");
            greg.setPendingTopic(PendingTopic.BARGAIN_CONFIRM);
            greg.openChatSession(400);
            greg.chatToOwner(player, GregSpeech.bargainNeedFood());
            return true;
        }

        // Условие 2: боевая задача без оружия в руке (или HP < 60% и нет брони)
        if (isCombat && (!greg.hasCombatWeapon() || (greg.getHealth() < greg.getMaxHealth() * 0.60f && !greg.hasAnyArmor()))) {
            greg.setPendingBargain(cmd, "WEAPON");
            greg.setPendingTopic(PendingTopic.BARGAIN_CONFIRM);
            greg.openChatSession(400);
            greg.chatToOwner(player, GregSpeech.bargainNeedWeapon());
            return true;
        }

        // Условие 3: ночь/гроза и у игрока в основной руке почти сломанный инструмент/оружие (<=12%)
        ItemStack playerHand = player.getMainHandItem();
        if (nightOrStorm && !playerHand.isEmpty() && playerHand.isDamageableItem()) {
            int max = playerHand.getMaxDamage();
            int rem = max - playerHand.getDamageValue();
            if (max > 0 && rem * 100 <= max * 12) {
                greg.setPendingBargain(cmd, "CONDITIONS");
                greg.setPendingTopic(PendingTopic.BARGAIN_CONFIRM);
                greg.openChatSession(400);
                greg.chatToOwner(player, GregSpeech.bargainBadConditions());
                return true;
            }
        }
        return false;
    }

    public static void onBargainGiftReceived(GregEntity greg, Player owner) {
        GregCommandParser.ParsedCommand pending = greg.getPendingBargainCommand();
        if (pending == null) return;
        greg.clearPendingBargain();
        greg.setPendingTopic(PendingTopic.NONE);
        greg.adjustMood(8);
        greg.chatToOwner(owner, GregSpeech.bargainAcceptedGift());
        greg.executeCommandDirectly(owner, pending);
    }

    public static void tickEchoSpots(GregEntity greg, Player owner, boolean inCombat) {
        if (inCombat || greg.isInVoiceConversation() || greg.tickCount % 60 != 0 || greg.getEchoSpots().isEmpty()) {
            return;
        }
        String currentDim = greg.level().dimension().location().toString();
        long now = greg.level().getGameTime();
        BlockPos ownerPos = owner.blockPosition();

        for (GregEntity.EchoSpot spot : greg.getEchoSpots()) {
            if (!currentDim.equals(spot.dim)) continue;
            double distSq = ownerPos.distSqr(spot.pos);
            if (distSq > 32.0 * 32.0) {
                spot.playerLeftArea = true;
                continue;
            }
            if (spot.playerLeftArea && distSq <= 14.0 * 14.0 && now - spot.lastCommentTick > 6000L) {
                spot.playerLeftArea = false;
                spot.lastCommentTick = now;
                boolean ownerGeared = owner.getHealth() >= owner.getMaxHealth() * 0.8f
                        && !owner.getMainHandItem().isEmpty()
                        && owner.getArmorValue() >= 4;
                boolean gregGeared = greg.getHealth() >= greg.getMaxHealth() * 0.8f
                        && (greg.hasAnyArmor() || greg.hasCombatWeapon());
                boolean isNight = (greg.level().getDayTime() % 24000L) >= 13000L
                        && (greg.level().getDayTime() % 24000L) <= 23000L;

                if (ownerGeared && gregGeared && !isNight) {
                    greg.chatToOwner(owner, GregSpeech.dejavuGeared());
                } else {
                    greg.chatToOwner(owner, GregSpeech.dejavuUnprepared());
                }
                return;
            }
        }
    }

    public static void onReceivedFood(GregEntity greg, Player owner) {
        if (owner == null) return;
        greg.recordEvent(EventType.GOT_FOOD, "");
        greg.addTrait(GregEntity.RelationshipTrait.GENEROUS, 2);
        if (greg.getPendingTopic() == PendingTopic.BARGAIN_CONFIRM && greg.getPendingBargainCommand() != null) {
            onBargainGiftReceived(greg, owner);
            return;
        }
        boolean wasOnStrike = greg.isOnStrike();
        greg.adjustMood(15);
        if (wasOnStrike) {
            if (greg.getMood() < -15) {
                greg.setMood(-15);
            }
            greg.recordEvent(EventType.STRIKE_RESOLVED, "food");
            greg.recordEvent(EventType.BRIBED_WITH_FOOD, "");
            greg.setPendingTopic(PendingTopic.NONE);
            greg.chatToOwner(owner, GregSpeech.strikeForgivenFood());
        } else {
            if (greg.getPendingTopic() == PendingTopic.ASKED_FOR_FOOD
                    || greg.getPendingTopic() == PendingTopic.WAIT_APOLOGY) {
                greg.setPendingTopic(PendingTopic.NONE);
            }
            if (!greg.isInVoiceConversation()) {
                greg.chatToOwner(owner, GregSpeech.gotFoodThanks());
            }
        }
    }

    public static void onOwnerCheatCommand(GregEntity greg, ServerPlayer player, String cmdName, String rawCommand) {
        String lowerCmd = cmdName.toLowerCase(Locale.ROOT);
        boolean isCheat = switch (lowerCmd) {
            case "gamemode", "give", "tp", "teleport", "time", "weather",
                 "kill", "effect", "xp", "experience", "locate", "fill",
                 "summon", "enchant", "difficulty" -> true;
            default -> false;
        };
        if (!isCheat) return;

        greg.incrementOwnerCheatsCount();
        greg.addTrait(GregEntity.RelationshipTrait.CHEATER, 2);
        greg.recordEvent(EventType.OWNER_CHEATED, lowerCmd);

        if (!greg.canCommentCheat() || greg.isInVoiceConversation()) {
            return;
        }
        greg.resetCheatCommentCooldown();
        greg.openChatSession(400);

        String lowerFull = rawCommand == null ? "" : rawCommand.toLowerCase(Locale.ROOT);
        String msg = switch (lowerCmd) {
            case "gamemode" -> GregSpeech.cheatGamemode(
                    lowerFull.contains("creative") || lowerFull.contains("spectator"));
            case "give" -> GregSpeech.cheatGive();
            case "tp", "teleport" -> GregSpeech.cheatTp();
            case "time" -> GregSpeech.cheatTime();
            case "weather" -> GregSpeech.cheatWeather();
            default -> GregSpeech.cheatGeneric();
        };
        greg.chatToOwner(player, msg);
    }

    public static String checkShoutingSuffix(GregEntity greg, String rawText) {
        if (rawText == null || rawText.isEmpty() || !greg.canCommentShout()) {
            return "";
        }
        int letters = 0;
        int upper = 0;
        for (int i = 0; i < rawText.length(); i++) {
            char c = rawText.charAt(i);
            if (Character.isLetter(c)) {
                letters++;
                if (Character.isUpperCase(c)) {
                    upper++;
                }
            }
        }
        boolean shouting = (letters >= 5 && upper * 100 >= letters * 65)
                || rawText.contains("???")
                || rawText.contains("!!!");
        if (!shouting) {
            return "";
        }
        greg.resetShoutCooldown();
        return " " + GregSpeech.shoutReaction();
    }

    public static String describeModeRu(GregEntity.Mode mode) {
        if (mode == null) return "бездельничает";
        return switch (mode) {
            case FOLLOW -> "идёт за игроком";
            case STAY -> "стоит и ждёт";
            case GUARD -> "охраняет игрока";
            case GO_HOME -> "идёт домой";
            case CHOP_WOOD -> "рубит дерево";
            case FISH -> "рыбачит";
            case HUNT_FOOD -> "охотится за едой";
            case MINE_ORE -> "копает шахту/руду";
            case SMELT -> "переплавляет руду в печке";
            case BUILD -> "строит/выравнивает зону";
            case FARM -> "работает на ферме";
            case DELIVERING -> "несёт добычу";
            case GO_CONTEXT_POS -> "идёт к указанному месту";
            case PICKUP_ITEM -> "подбирает предмет";
            case GIVE_ITEM -> "несёт предмет игроку";
            case BOARD_BOAT -> "идёт к лодке";
            case CRAFT_BREAD -> "крафтит хлеб у верстака";
            case COLLECT_DROPS -> "собирает лут с земли";
            case TAKE_FROM_CONTAINER -> "забирает вещи из контейнера";
        };
    }

    private static boolean isAiChatAction(GregCommandParser.Action action) {
        return action == GregCommandParser.Action.UNKNOWN
                || action == GregCommandParser.Action.CHAT_QUESTION;
    }

    public static void handleCommandChat(
            GregEntity greg,
            ServerPlayer player,
            GregCommandParser.ParsedCommand cmd,
            String rawText
    ) {
        greg.openChatSession(400);
        MoodTier tier = fromMood(greg.getMood());

        // В состоянии сильного стресса переходим на короткие нервные команды
        if (isHighStress(greg, player)
                && (cmd.action() == GregCommandParser.Action.UNKNOWN
                || cmd.action() == GregCommandParser.Action.CHAT_HOW_ARE_YOU
                || cmd.action() == GregCommandParser.Action.CHAT_WHAT_TO_DO
                || cmd.action() == GregCommandParser.Action.CHAT_DANGER)) {
            greg.chatToOwner(player, GregSpeech.stressBark());
            return;
        }

        // Анти-попугай (не ругаем за шутки и мини-игры)
        String repeatPrefix = "";
        boolean checkRepeat = cmd.action() != GregCommandParser.Action.CHAT_JOKE
                && cmd.action() != GregCommandParser.Action.CHAT_RPS_START
                && cmd.action() != GregCommandParser.Action.CHAT_COIN_FLIP;
        if (checkRepeat) {
            String key = GregPolicy.repeatKey(cmd, rawText);
            int rep = greg.trackChatRepeat(key);
            if (rep >= 5) {
                greg.adjustMood(-5);
                greg.chatToOwner(player, GregSpeech.repeatAnnoyed());
                return;
            }
            if (rep >= 3) {
                repeatPrefix = GregSpeech.repeatMild() + " ";
            }
        }

        String shoutSuffix = checkShoutingSuffix(greg, rawText);
        boolean useAi = isAiChatAction(cmd.action());
        String reply;

        switch (cmd.action()) {
            case CHAT_OR_CHOICE -> {
                String a = cmd.textA() == null ? "первое" : cmd.textA();
                String b = cmd.textB() == null ? "второе" : cmd.textB();
                String chosen;
                String rejected;
                if (prefersHomeChoice(greg, a) && !prefersHomeChoice(greg, b)) {
                    chosen = a;
                    rejected = b;
                } else if (prefersHomeChoice(greg, b) && !prefersHomeChoice(greg, a)) {
                    chosen = b;
                    rejected = a;
                } else if (greg.level().isRaining() && containsFishWord(a) && !containsFishWord(b)) {
                    chosen = a;
                    rejected = b;
                } else if (greg.level().isRaining() && containsFishWord(b) && !containsFishWord(a)) {
                    chosen = b;
                    rejected = a;
                } else if (greg.getRandom().nextBoolean()) {
                    chosen = a;
                    rejected = b;
                } else {
                    chosen = b;
                    rejected = a;
                }
                reply = GregSpeech.oracleChoice(chosen, rejected, tier);
            }
            case CHAT_NEGATION -> {
                String kind = cmd.textA() == null ? "generic" : cmd.textA();
                greg.clearQueuedTask();
                greg.setPendingTopic(PendingTopic.NONE);
                switch (kind) {
                    case "chop" -> {
                        if (greg.getMode() == GregEntity.Mode.CHOP_WOOD) {
                            greg.setMode(GregEntity.Mode.FOLLOW);
                        }
                    }
                    case "fish" -> {
                        if (greg.getMode() == GregEntity.Mode.FISH) {
                            greg.onFishingAborted(player);
                            greg.setMode(GregEntity.Mode.FOLLOW);
                        }
                    }
                    case "mine" -> {
                        if (greg.getMode() == GregEntity.Mode.MINE_ORE) {
                            greg.setMode(GregEntity.Mode.FOLLOW);
                        }
                    }
                    case "hunt" -> {
                        if (greg.getMode() == GregEntity.Mode.HUNT_FOOD) {
                            greg.setMode(GregEntity.Mode.FOLLOW);
                        }
                    }
                    case "smelt" -> {
                        if (greg.getMode() == GregEntity.Mode.SMELT) {
                            greg.setMode(GregEntity.Mode.FOLLOW);
                        }
                    }
                    case "build" -> {
                        if (greg.getMode() == GregEntity.Mode.BUILD) {
                            greg.setMode(GregEntity.Mode.FOLLOW);
                        }
                    }
                    case "farm" -> {
                        if (greg.getMode() == GregEntity.Mode.FARM) {
                            greg.setMode(GregEntity.Mode.FOLLOW);
                        }
                    }
                    case "follow" -> {
                        if (greg.getMode() == GregEntity.Mode.FOLLOW) {
                            greg.setMode(GregEntity.Mode.STAY);
                        }
                    }
                    case "guard" -> {
                        if (greg.getMode() == GregEntity.Mode.GUARD) {
                            greg.setMode(GregEntity.Mode.FOLLOW);
                        } else {
                            greg.setTarget(null);
                        }
                    }
                    default -> greg.setMode(GregEntity.Mode.STAY);
                }
                reply = GregSpeech.negationAck(kind);
            }
            case CHAT_WHY_ANGRY -> {
                GregEntity.RelationshipTrait dom = greg.getDominantTrait();
                if (greg.getMood() > -10) {
                    reply = GregSpeech.whyAngryNotAngry();
                } else if (greg.hasRecentEvent(EventType.FRIENDLY_FIRE)) {
                    reply = GregSpeech.whyAngryFriendlyFire();
                } else if (greg.hasRecentEvent(EventType.CHOPPED_BAREHAND)) {
                    reply = GregSpeech.whyAngryBarehand();
                } else if (dom == GregEntity.RelationshipTrait.ABUSIVE) {
                    reply = GregSpeech.traitStrikeAbusive();
                } else if (dom == GregEntity.RelationshipTrait.CHEATER) {
                    reply = GregSpeech.roastAfterCheat();
                } else {
                    reply = GregSpeech.whyAngryGeneral();
                }
            }
            case CHAT_RESPECT -> {
                GregEntity.RelationshipTrait dom = greg.getDominantTrait();
                reply = dom != GregEntity.RelationshipTrait.NONE
                        ? GregSpeech.traitRespect(dom)
                        : GregSpeech.chatRespect(tier);
            }
            case CHAT_WHO_IS_COOLER -> {
                GregEntity.RelationshipTrait dom = greg.getDominantTrait();
                if (greg.hasRecentEvent(EventType.OWNER_CHEATED)) {
                    reply = GregSpeech.roastAfterCheat();
                } else if (dom != GregEntity.RelationshipTrait.NONE && greg.getRandom().nextBoolean()) {
                    reply = GregSpeech.traitCooler(dom);
                } else {
                    reply = GregSpeech.chatWhoIsCooler(tier);
                }
            }
            case CHAT_MEMORY_PLACES -> reply = buildMemoryPlacesReply(greg, cmd.textA());
            case INSPECT_HAND -> {
                String fallback = buildInspectHandReply(greg, player);
                String hint = "игрок показывает в руках: " + GregItemCatalog.describeHandsForAi(player);
                if (GregAiService.tryReplyAsync(greg, player, rawText, fallback, hint)) {
                    return;
                }
                greg.chatToOwner(player, fallback);
                return;
            }
            case INSPECT_LOOKED -> {
                GregWorldSense.LookedTargetResult res = GregWorldSense.inspectLookedTarget(greg, player);
                if (GregAiService.tryReplyAsync(greg, player, rawText, res.chatReply(), res.aiSummary())) {
                    return;
                }
                greg.chatToOwner(player, res.chatReply());
                return;
            }
            case INSPECT_TRADES -> {
                GregWorldSense.TradeInspectResult res = GregWorldSense.inspectLookedTrades(greg, player);
                if (res.found() && GregAiService.tryReplyAsync(greg, player, rawText, res.chatReply(), res.aiSummary())) {
                    return;
                }
                greg.chatToOwner(player, res.chatReply());
                return;
            }
            case READ_TEXT -> {
                GregWorldSense.ReadTextResult res = GregWorldSense.readSignOrBook(greg, player);
                if (res.found()) {
                    String hint = "прочитанный текст (" + res.sourceLabel() + "): " + res.text();
                    if (GregAiService.tryReplyAsync(greg, player, rawText, res.chatReply(), hint)) {
                        return;
                    }
                }
                greg.chatToOwner(player, res.chatReply());
                return;
            }
            case CHECK_INVENTORY -> {
                GregWorldSense.StockAuditResult res = GregWorldSense.auditStock(
                        greg, player, cmd.textA(), "CHEST".equalsIgnoreCase(cmd.textB()));
                greg.chatToOwner(player, res.chatReply());
                return;
            }
            case PLAYER_DOSSIER -> {
                GregWorldSense.DossierResult res = GregWorldSense.buildPlayerDossier(player);
                if (GregAiService.tryReplyAsync(greg, player, rawText, res.chatReply(), res.aiSummary())) {
                    return;
                }
                greg.chatToOwner(player, res.chatReply());
                return;
            }
            case LIST_WAYPOINTS -> {
                reply = buildWaypointsReply(greg, cmd.textA());
            }
            case PRONOUN_GO_THERE -> reply = handlePronounGoThere(greg);
            case PRONOUN_ATTACK -> reply = handlePronounAttack(greg, player);
            case PRONOUN_PICKUP -> reply = handlePronounPickup(greg, player, cmd.textA());
            case PRONOUN_CANCEL -> {
                String task = greg.getLastTaskLabel();
                greg.clearQueuedTask();
                greg.clearPendingBargain();
                greg.setPendingTopic(PendingTopic.NONE);
                greg.setMode(GregEntity.Mode.STAY);
                reply = GregSpeech.pronounCancelTask(task);
            }
            case CHAT_BRAG -> {
                GregEntity.RelationshipTrait dom = greg.getDominantTrait();
                float silentChance = (dom == GregEntity.RelationshipTrait.CHEATER
                        || dom == GregEntity.RelationshipTrait.RECKLESS) ? 0.75f : 0.50f;
                if (greg.getRandom().nextFloat() < silentChance) {
                    reply = GregSpeech.silentBarkBrag();
                } else if (greg.hasRecentEvent(EventType.OWNER_CHEATED)) {
                    reply = GregSpeech.roastAfterCheat();
                } else {
                    reply = GregSpeech.bragMock();
                }
            }
            case CHAT_BET -> reply = GregSpeech.chatBet();
            case CHAT_COIN_FLIP -> {
                int roll = greg.getRandom().nextInt(100);
                int outcome = roll < 5 ? 2 : (roll < 52 ? 0 : 1);
                reply = GregSpeech.coinFlip(outcome);
            }
            case CHAT_RPS_START -> {
                greg.setPendingTopic(PendingTopic.PLAYING_RPS);
                reply = GregSpeech.rpsStart();
            }
            case CHAT_PLAYER_STATE -> {
                String state = cmd.textA();
                if (("rich".equals(state) || "genius".equals(state)) && greg.hasRecentEvent(EventType.OWNER_CHEATED)) {
                    reply = GregSpeech.roastAfterCheat();
                } else if ("rich".equals(state)) {
                    if (greg.getRandom().nextBoolean()) {
                        greg.setPendingTopic(PendingTopic.WAIT_DIAMOND_COUNT);
                        reply = GregSpeech.askDiamondCount();
                    } else {
                        boolean playerValuable = isValuableItem(player.getMainHandItem()) || isValuableItem(player.getOffhandItem());
                        reply = (playerValuable || greg.hasValuablesInBackpack())
                                ? GregSpeech.stateRichShare()
                                : GregSpeech.stateRichBroke();
                    }
                } else {
                    reply = GregSpeech.playerState(state);
                }
            }
            case CHAT_WHAT_TO_DO -> {
                handleWhatToDo(greg, player);
                return;
            }
            case CHAT_WHERE_ARE_WE -> reply = greg.replyWhereAreWe();
            case CHAT_STATS -> reply = greg.getStatsText();
            case CHAT_JOKE -> {
                greg.setPendingTopic(PendingTopic.TELLING_JOKES);
                reply = GregSpeech.chatJoke();
            }
            case CHAT_INSULT -> {
                greg.adjustMood(-12);
                greg.addTrait(GregEntity.RelationshipTrait.ABUSIVE, 1);
                greg.setPendingTopic(PendingTopic.WAIT_APOLOGY);
                reply = GregSpeech.chatInsult(fromMood(greg.getMood()));
                MemoryEvent mem = greg.getLatestMemoryEvent();
                if (mem != null && greg.getRandom().nextFloat() < 0.4f) {
                    reply += " " + GregSpeech.memoryAside(mem);
                }
            }
            case CHAT_SORRY -> {
                boolean wasOnStrike = handleApologyState(greg);
                reply = wasOnStrike ? GregSpeech.strikeForgivenApology() : GregSpeech.chatSorry();
            }
            case CHAT_GREETING -> reply = GregSpeech.chatGreeting(tier);
            case CHAT_HOW_ARE_YOU -> {
                reply = greg.replyHowAreYou();
                MemoryEvent mem = greg.getLatestMemoryEvent();
                if (mem != null && greg.getRandom().nextFloat() < 0.4f) {
                    reply += " " + GregSpeech.memoryAside(mem);
                }
            }
            case CHAT_MOOD -> {
                reply = greg.replyMood();
                MemoryEvent mem = greg.getLatestMemoryEvent();
                if (mem != null && greg.getRandom().nextFloat() < 0.4f) {
                    reply += " " + GregSpeech.memoryAside(mem);
                }
            }
            case CHAT_PRAISE -> {
                greg.adjustMood(10);
                reply = GregSpeech.chatPraise();
            }
            case CHAT_WHO_ARE_YOU -> reply = GregSpeech.chatWhoAreYou();
            case CHAT_GOODBYE -> reply = GregSpeech.chatGoodbye();
            case CHAT_DANGER -> reply = GregSpeech.chatDanger();
            case CHAT_FOOD -> {
                if (!greg.hasSafeFoodInBackpack()) {
                    greg.setPendingTopic(PendingTopic.ASKED_FOR_FOOD);
                }
                reply = greg.replyFood();
            }
            case CHAT_LAUGH -> reply = GregSpeech.chatLaugh();
            case CHAT_QUESTION -> reply = GregSpeech.chatYesNo();
            default -> reply = buildFreeBanter(greg, player, tier);
        }

        String fullFallback = repeatPrefix + reply + shoutSuffix;
        if (useAi && GregAiService.tryReplyAsync(greg, player, rawText, fullFallback, null)) {
            return;
        }
        greg.chatToOwner(player, fullFallback);
    }

    private static void handleWhatToDo(GregEntity greg, ServerPlayer player) {
        long dayTime = greg.level().getDayTime() % 24000L;
        boolean isNight = dayTime >= 13000L && dayTime <= 23000L;
        boolean lowHp = greg.getHealth() <= greg.getMaxHealth() * 0.5f || player.getHealth() <= 8.0f;
        boolean stormy = greg.level().isThundering();

        if ((isNight || stormy || lowHp) && greg.hasHomeInCurrentDimension() && !greg.isAtHome()) {
            greg.setPendingTopic(PendingTopic.OFFER_GO_HOME);
            greg.chatToOwner(player, GregSpeech.proactiveOfferHome());
            return;
        }
        if (isNight) {
            greg.setPendingTopic(PendingTopic.OFFER_GUARD);
            greg.chatToOwner(player, GregSpeech.whatToDoNightGuard());
            return;
        }
        if (!greg.level().canSeeSky(greg.blockPosition()) && greg.blockPosition().getY() < 50 && greg.hasPickaxe()) {
            greg.setPendingTopic(PendingTopic.OFFER_MINE_ORE);
            greg.chatToOwner(player, GregSpeech.proactiveOfferMine());
            return;
        }
        boolean anyoneHasRod = greg.hasFishingRod() || playerHasFishingRod(player);
        if (greg.level().isRaining() || anyoneHasRod) {
            greg.setPendingTopic(PendingTopic.OFFER_FISH);
            greg.chatToOwner(player, GregSpeech.proactiveOfferFish());
            return;
        }
        greg.setPendingTopic(PendingTopic.OFFER_CHOP_WOOD);
        greg.chatToOwner(player, GregSpeech.proactiveOfferWood());
    }

    private static boolean handleApologyState(GregEntity greg) {
        boolean wasOnStrike = greg.isOnStrike();
        greg.adjustMood(18);
        greg.addTrait(GregEntity.RelationshipTrait.GENEROUS, 1);
        if (wasOnStrike && greg.getMood() < -15) {
            greg.setMood(-15);
        }
        greg.setPendingTopic(PendingTopic.NONE);
        if (wasOnStrike) {
            greg.recordEvent(EventType.STRIKE_RESOLVED, "apology");
        }
        return wasOnStrike;
    }

    private static void handleApology(GregEntity greg, Player player) {
        boolean wasOnStrike = handleApologyState(greg);
        if (wasOnStrike) {
            greg.chatToOwner(player, GregSpeech.strikeForgivenApology());
        } else {
            greg.chatToOwner(player, GregSpeech.chatSorry());
        }
    }

    public static boolean handleFollowUp(GregEntity greg, ServerPlayer player, String rawText) {
        PendingTopic topic = greg.getPendingTopic();

        // Торг перед опасной/боевой задачей
        if (topic == PendingTopic.BARGAIN_CONFIRM && greg.getPendingBargainCommand() != null) {
            String decision = GregCommandParser.parseBargainResponse(rawText);
            if ("INSIST".equals(decision)) {
                GregCommandParser.ParsedCommand pending = greg.getPendingBargainCommand();
                greg.clearPendingBargain();
                greg.setPendingTopic(PendingTopic.NONE);
                greg.openChatSession(400);
                greg.chatToOwner(player, GregSpeech.bargainForced());
                greg.executeCommandDirectly(player, pending);
                return true;
            }
            if ("CANCEL".equals(decision)) {
                greg.clearPendingBargain();
                greg.setPendingTopic(PendingTopic.NONE);
                greg.openChatSession(400);
                greg.chatToOwner(player, GregSpeech.bargainCancelled());
                return true;
            }
        }

        // Мини-игра «Камень-ножницы-бумага» перехватывает ход раньше обычного parseFollowUp
        if (topic == PendingTopic.PLAYING_RPS) {
            int playerMove = GregCommandParser.parseRpsMove(rawText);
            if (playerMove != -1) {
                greg.openChatSession(400);
                int gregMove = greg.getRandom().nextInt(3);
                String pName = RPS_NAMES[playerMove];
                String gName = RPS_NAMES[gregMove];
                if (playerMove == gregMove) {
                    greg.chatToOwner(player, GregSpeech.rpsDraw(pName));
                } else if ((playerMove == 0 && gregMove == 1)
                        || (playerMove == 1 && gregMove == 2)
                        || (playerMove == 2 && gregMove == 0)) {
                    greg.adjustMood(4);
                    greg.addTrait(GregEntity.RelationshipTrait.RELIABLE, 1);
                    greg.chatToOwner(player, GregSpeech.rpsPlayerWin(pName, gName));
                } else {
                    greg.chatToOwner(player, GregSpeech.rpsTauntWin(pName, gName));
                }
                return true;
            }
        }

        // Встречный вопрос на 2-3 хода: «ну и сколько у тебя алмазов?»
        if (topic == PendingTopic.WAIT_DIAMOND_COUNT) {
            int count = GregCommandParser.parseDiamondCountAnswer(rawText);
            if (count >= 0) {
                greg.setPendingTopic(PendingTopic.NONE);
                greg.openChatSession(400);
                if (count == 0) {
                    greg.chatToOwner(player, GregSpeech.diamondCountZero());
                } else if (count <= 15) {
                    greg.chatToOwner(player, GregSpeech.diamondCountSmall(count));
                } else if (count <= 63) {
                    greg.chatToOwner(player, GregSpeech.diamondCountMedium(count));
                } else {
                    greg.addTrait(GregEntity.RelationshipTrait.CHEATER, 1);
                    greg.chatToOwner(player, GregSpeech.diamondCountHuge(count));
                }
                return true;
            }
        }

        GregCommandParser.FollowUp fu = GregCommandParser.parseFollowUp(rawText);
        if (fu == GregCommandParser.FollowUp.NONE) {
            return false;
        }

        greg.openChatSession(400);
        MoodTier tier = fromMood(greg.getMood());

        if (fu == GregCommandParser.FollowUp.INSULT) {
            greg.adjustMood(-12);
            greg.setPendingTopic(PendingTopic.WAIT_APOLOGY);
            greg.chatToOwner(player, GregSpeech.chatInsult(fromMood(greg.getMood())));
            return true;
        }
        if (fu == GregCommandParser.FollowUp.SORRY) {
            handleApology(greg, player);
            return true;
        }
        if (fu == GregCommandParser.FollowUp.PRAISE) {
            greg.adjustMood(10);
            greg.chatToOwner(player, GregSpeech.chatPraise());
            return true;
        }
        if (fu == GregCommandParser.FollowUp.LAUGH) {
            greg.chatToOwner(player, GregSpeech.chatLaugh());
            return true;
        }
        if (fu == GregCommandParser.FollowUp.WHY) {
            greg.chatToOwner(player, GregSpeech.followUpWhy());
            return true;
        }

        // Реакции на конкретную открытую тему
        switch (topic) {
            case OFFER_CHOP_WOOD -> {
                if (fu == GregCommandParser.FollowUp.YES) {
                    greg.setPendingTopic(PendingTopic.NONE);
                    if (checkStrikeBlock(greg, player)) return true;
                    greg.startChoppingWood(16);
                    boolean hasTool = !greg.getMainHandItem().isEmpty();
                    greg.chatToOwner(player, GregSpeech.chopStart(16, hasTool, tier));
                    return true;
                }
                if (fu == GregCommandParser.FollowUp.NO) {
                    greg.setPendingTopic(PendingTopic.NONE);
                    greg.chatToOwner(player, GregSpeech.followUpDecline());
                    return true;
                }
            }
            case OFFER_GUARD -> {
                if (fu == GregCommandParser.FollowUp.YES) {
                    greg.setPendingTopic(PendingTopic.NONE);
                    if (checkStrikeBlock(greg, player)) return true;
                    greg.setMode(GregEntity.Mode.GUARD);
                    greg.chatToOwner(player, GregSpeech.guard(tier));
                    return true;
                }
                if (fu == GregCommandParser.FollowUp.NO) {
                    greg.setPendingTopic(PendingTopic.NONE);
                    greg.chatToOwner(player, GregSpeech.followUpDecline());
                    return true;
                }
            }
            case OFFER_FOLLOW -> {
                if (fu == GregCommandParser.FollowUp.YES) {
                    greg.setPendingTopic(PendingTopic.NONE);
                    greg.setMode(GregEntity.Mode.FOLLOW);
                    greg.chatToOwner(player, GregSpeech.follow(tier));
                    return true;
                }
                if (fu == GregCommandParser.FollowUp.NO) {
                    greg.setPendingTopic(PendingTopic.NONE);
                    greg.chatToOwner(player, GregSpeech.followUpDecline());
                    return true;
                }
            }
            case OFFER_FISH -> {
                if (fu == GregCommandParser.FollowUp.YES) {
                    greg.setPendingTopic(PendingTopic.NONE);
                    if (checkStrikeBlock(greg, player)) return true;
                    if (greg.startFishing(8)) {
                        greg.chatToOwner(player, GregSpeech.fishStart(8, tier));
                    } else {
                        greg.chatToOwner(player, GregSpeech.fishNoRod());
                    }
                    return true;
                }
                if (fu == GregCommandParser.FollowUp.NO) {
                    greg.setPendingTopic(PendingTopic.NONE);
                    greg.chatToOwner(player, GregSpeech.followUpDecline());
                    return true;
                }
            }
            case OFFER_HUNT_FOOD -> {
                if (fu == GregCommandParser.FollowUp.YES) {
                    greg.setPendingTopic(PendingTopic.NONE);
                    if (checkStrikeBlock(greg, player)) return true;
                    greg.startHuntingFood(10);
                    greg.chatToOwner(player, GregSpeech.huntStart(10, tier));
                    return true;
                }
                if (fu == GregCommandParser.FollowUp.NO) {
                    greg.setPendingTopic(PendingTopic.NONE);
                    greg.chatToOwner(player, GregSpeech.followUpDecline());
                    return true;
                }
            }
            case OFFER_MINE_ORE -> {
                if (fu == GregCommandParser.FollowUp.YES) {
                    greg.setPendingTopic(PendingTopic.NONE);
                    if (checkStrikeBlock(greg, player)) return true;
                    if (greg.startMiningOre(16, GregEntity.OreFilter.ANY)) {
                        greg.chatToOwner(player, GregSpeech.mineStart(16, GregEntity.OreFilter.ANY.labelRu(), tier));
                    } else {
                        greg.chatToOwner(player, GregSpeech.mineNoPickaxe());
                    }
                    return true;
                }
                if (fu == GregCommandParser.FollowUp.NO) {
                    greg.setPendingTopic(PendingTopic.NONE);
                    greg.chatToOwner(player, GregSpeech.followUpDecline());
                    return true;
                }
            }
            case OFFER_GO_HOME -> {
                if (fu == GregCommandParser.FollowUp.YES) {
                    greg.setPendingTopic(PendingTopic.NONE);
                    greg.commandGoHome(player);
                    return true;
                }
                if (fu == GregCommandParser.FollowUp.NO) {
                    greg.setPendingTopic(PendingTopic.NONE);
                    greg.chatToOwner(player, GregSpeech.followUpDecline());
                    return true;
                }
            }
            case TELLING_JOKES -> {
                if (fu == GregCommandParser.FollowUp.MORE || fu == GregCommandParser.FollowUp.YES) {
                    greg.chatToOwner(player, GregSpeech.followUpMore() + " " + GregSpeech.chatJoke());
                    return true;
                }
                if (fu == GregCommandParser.FollowUp.NO) {
                    greg.setPendingTopic(PendingTopic.NONE);
                    greg.chatToOwner(player, GregSpeech.followUpDecline());
                    return true;
                }
            }
            case WAIT_APOLOGY -> {
                if (fu == GregCommandParser.FollowUp.NO) {
                    greg.adjustMood(-5);
                    greg.chatToOwner(player, GregSpeech.strikeRefuse());
                    return true;
                }
            }
            case PLAYING_RPS -> {
                if (fu == GregCommandParser.FollowUp.MORE || fu == GregCommandParser.FollowUp.YES) {
                    greg.chatToOwner(player, GregSpeech.rpsReplayPrompt());
                    return true;
                }
                if (fu == GregCommandParser.FollowUp.NO) {
                    greg.setPendingTopic(PendingTopic.NONE);
                    greg.chatToOwner(player, GregSpeech.followUpDecline());
                    return true;
                }
            }
            default -> {}
        }

        if (fu == GregCommandParser.FollowUp.MORE) {
            greg.chatToOwner(player, GregSpeech.followUpMore() + " " + GregSpeech.chatJoke());
            return true;
        }
        if (fu == GregCommandParser.FollowUp.YES || fu == GregCommandParser.FollowUp.NO) {
            greg.chatToOwner(player, GregSpeech.chatFreeBanter(tier));
            return true;
        }
        return false;
    }

    private static String buildFreeBanter(GregEntity greg, ServerPlayer player, MoodTier tier) {
        // 1. С шансом ~40% комментируем предмет в основной руке игрока
        if (greg.getRandom().nextFloat() < 0.40f) {
            String handComment = commentPlayerHand(greg, player.getMainHandItem());
            if (handComment != null) {
                return handComment;
            }
        }

        // 2. Если рядом враждебный моб или крипер — переводим разговор на него
        List<Monster> nearbyMobs = greg.level().getEntitiesOfClass(
                Monster.class,
                greg.getBoundingBox().inflate(12.0),
                Monster::isAlive
        );
        if (!nearbyMobs.isEmpty()) {
            nearbyMobs.sort(Comparator.comparingDouble(greg::distanceToSqr));
            Monster m = nearbyMobs.get(0);
            boolean isCreeper = m instanceof Creeper;
            return GregSpeech.nearbyMobRedirect(m.getName().getString(), isCreeper);
        }

        // 3. Скрытая черта отношения (~25%)
        GregEntity.RelationshipTrait dominant = greg.getDominantTrait();
        if (dominant != GregEntity.RelationshipTrait.NONE && greg.getRandom().nextFloat() < 0.25f) {
            return GregSpeech.traitBanter(dominant);
        }

        // 4. Конструктор фраз из 3 частей (~55% случаев) или готовый пул по MoodTier
        if (greg.getRandom().nextFloat() < 0.55f) {
            String fact = pickCurrentWorldFact(greg);
            if (fact != null) {
                return GregSpeech.constructOpen(tier) + " " + fact + " " + GregSpeech.constructClose(tier);
            }
        }

        return GregSpeech.chatFreeBanter(tier);
    }

    private static String commentPlayerHand(GregEntity greg, ItemStack stack) {
        if (stack.isEmpty()) {
            return GregSpeech.handEmpty();
        }
        if (stack.is(Items.SHIELD) && !greg.getOffhandItem().is(Items.SHIELD)) {
            return GregSpeech.handShieldJealous();
        }
        if (stack.is(Items.TNT) || stack.is(Items.TNT_MINECART)) {
            return GregSpeech.handTnt();
        }
        if (stack.is(Items.LAVA_BUCKET)) {
            return GregSpeech.handLava();
        }
        if (stack.is(Items.TOTEM_OF_UNDYING)) {
            return GregSpeech.handTotem();
        }
        if (stack.getItem() instanceof FishingRodItem) {
            return GregSpeech.handFishingRod();
        }
        if (stack.is(Items.DIRT) || stack.is(Items.COBBLESTONE) || stack.is(Items.COBBLED_DEEPSLATE)) {
            return GregSpeech.handDirt();
        }
        if (stack.getItem() instanceof BlockItem blockItem && blockItem.getBlock().defaultBlockState().is(BlockTags.BEDS)) {
            return GregSpeech.handBed();
        }
        if (stack.is(Items.TORCH) || stack.is(Items.SOUL_TORCH)) {
            return GregSpeech.handTorch();
        }
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if (path.contains("diamond") || path.contains("netherite")) {
            return GregSpeech.handDiamond();
        }
        if (stack.get(DataComponents.FOOD) != null) {
            return GregSpeech.handFood();
        }
        return null;
    }

    private static String pickCurrentWorldFact(GregEntity greg) {
        MemoryEvent mem = greg.getLatestMemoryEvent();
        if (mem != null && greg.getRandom().nextFloat() < 0.45f) {
            return GregSpeech.memoryAside(mem);
        }
        if (greg.level().isThundering()) {
            if (!greg.isUnderRoof()) {
                return "на дворе гроза пиздец какая.";
            }
            return greg.isIndoors() ? "за окном гроза ебашит, хорошо хоть под крышей." : null;
        }
        if (greg.level().isRaining()) {
            if (!greg.isUnderRoof()) {
                return "дождь льёт, всё мокрое к херам.";
            }
            return greg.isIndoors() ? "за окном дождь льёт, а мы под крышей." : null;
        }
        if (greg.hasHomeInCurrentDimension()) {
            int dist = greg.getDistanceToHomeBlocks();
            if (dist >= 20) {
                return "от дома мы уже на " + dist + " бл. ушли.";
            }
        }
        int occupied = greg.countOccupiedBackpackSlots();
        if (occupied >= 18) {
            return "у меня рюкзак уже на " + occupied + "/27 забит.";
        }
        if (greg.getHealth() <= greg.getMaxHealth() * 0.6f) {
            return "у меня всего " + Math.round(greg.getHealth()) + " HP осталось.";
        }
        return null;
    }

    public static void tickSituationalChatter(GregEntity greg, Player owner, boolean inCombat) {
        if (greg.isAwaitingDeliveryChoice() || greg.tickCount % 40 != 0) {
            return;
        }
        String currentDim = greg.level().dimension().location().toString();

        // Всегда обновляем отслеживаемые координаты и руку (без спама в голосе и на креативе)
        Vec3 ownerPosNow = owner.position();
        Vec3 prevPos = greg.getLastOwnerPos();
        greg.setLastOwnerPos(ownerPosNow);

        ItemStack handNow = owner.getMainHandItem();
        String handCatNow = classifyOwnerHand(handNow);
        String prevHandCat = greg.getLastOwnerHandCategory();
        greg.setLastOwnerHandCategory(handCatNow);

        // Не перебиваем живой голосовой разговор фоновыми текстовыми репликами и аномалиями
        if (greg.isInVoiceConversation()) {
            greg.setAfkCheckPos(ownerPosNow);
            greg.resetOwnerAfkTicks();
            return;
        }

        // Аномалии (телепорт игрока >28 блоков за 2 сек и внезапно опустевшая рука)
        boolean creativeOrFlying = owner.isCreative() || owner.isSpectator() || owner.getAbilities().flying;
        if (!creativeOrFlying && prevPos != null && owner.isAlive() && greg.canWarnAnomaly()) {
            double jumpSq = ownerPosNow.distanceToSqr(prevPos);
            if (jumpSq > 28.0 * 28.0 && greg.distanceToSqr(owner) <= 900.0) {
                greg.chatAmbientToOwner(owner, GregSpeech.anomalyTeleport());
                greg.resetAnomalyCooldown();
                return;
            }
        }

        // Трекинг AFK игрока (во время голосового/текстового разговора не считаем игрока AFK)
        Vec3 afkPos = greg.getAfkCheckPos();
        if (greg.isRecentlyTalkingWithOwner()) {
            greg.setAfkCheckPos(ownerPosNow);
            greg.resetOwnerAfkTicks();
        } else if (afkPos != null && ownerPosNow.distanceToSqr(afkPos) < 0.25) {
            greg.addOwnerAfkTicks(40);
        } else {
            greg.setAfkCheckPos(ownerPosNow);
            greg.resetOwnerAfkTicks();
        }

        if ("VALUABLE".equals(prevHandCat) && "EMPTY".equals(handCatNow)
                && greg.canWarnAnomaly() && greg.distanceToSqr(owner) <= 400.0
                && greg.getRandom().nextFloat() < 0.25f) {
            greg.chatAmbientToOwner(owner, GregSpeech.anomalyEmptyHand());
            greg.resetAnomalyCooldown();
            return;
        }

        if (inCombat || greg.distanceToSqr(owner) > 400.0) {
            return;
        }

        // 1. Нет еды в рюкзаке и просело HP
        if (greg.canAskForFood()
                && !greg.hasSafeFoodInBackpack()
                && greg.getHealth() < greg.getMaxHealth() * 0.75f) {
            greg.setPendingTopic(PendingTopic.ASKED_FOR_FOOD);
            greg.openChatSession(400);
            greg.chatAmbientToOwner(owner, GregSpeech.proactiveAskFood());
            greg.resetAskFoodCooldown();
            return;
        }

        // 2. Перегруз рюкзака (>= 22 из 27 слотов)
        if (greg.canWarnBackpackFull() && greg.countOccupiedBackpackSlots() >= 22) {
            greg.chatAmbientToOwner(owner, GregSpeech.backpackAlmostFull());
            greg.resetBackpackWarnCooldown();
            return;
        }

        // 3. Рутина: AFK (2 мин), почти сломанный инструмент игрока, недосып (фантомы)
        if (greg.canWarnAfk() && greg.getOwnerAfkTicks() >= 2400 && !greg.isRecentlyTalkingWithOwner()) {
            greg.chatAmbientToOwner(owner, GregSpeech.routineAfk());
            greg.resetAfkWarnCooldown();
            return;
        }
        if (greg.canWarnOwnerTool() && !handNow.isEmpty() && handNow.isDamageableItem()) {
            int max = handNow.getMaxDamage();
            int rem = max - handNow.getDamageValue();
            if (rem > 0 && rem <= Math.max(12, max / 10)) {
                greg.chatAmbientToOwner(owner, GregSpeech.routineLowDurability(handNow.getHoverName().getString(), rem));
                greg.resetOwnerToolWarnCooldown();
                return;
            }
        }
        if (greg.canWarnPhantoms() && owner instanceof ServerPlayer sp) {
            int timeSinceRest = sp.getStats().getValue(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
            if (timeSinceRest >= 72000) {
                greg.addTrait(GregEntity.RelationshipTrait.RECKLESS, 1);
                greg.chatAmbientToOwner(owner, GregSpeech.routinePhantoms());
                greg.resetPhantomWarnCooldown();
                return;
            }
        }

        // 4. Опасность рядом с игроком (TNT/лава у базы, лава рядом с ногами, крутой обрыв)
        if (greg.canWarnHazard() && isOwnerNearHazard(greg, owner)) {
            greg.chatAmbientToOwner(owner, GregSpeech.ownerNearHazard());
            greg.resetHazardCooldown();
            return;
        }

        // 5. Сканирование точек интереса (портал Незера / редкий биом)
        if (greg.canScanPoi()) {
            greg.resetPoiScanCooldown();
            BlockPos origin = greg.blockPosition();
            for (int dx = -8; dx <= 8; dx += 2) {
                for (int dz = -8; dz <= 8; dz += 2) {
                    for (int dy = -2; dy <= 3; dy++) {
                        BlockPos p = origin.offset(dx, dy, dz);
                        if (greg.level().getBlockState(p).is(Blocks.NETHER_PORTAL)) {
                            greg.recordPoi(p, "PORTAL", currentDim);
                            dx = 99;
                            dz = 99;
                            break;
                        }
                    }
                }
            }
            if (greg.getLastPoiPos() == null) {
                String biomePath = greg.level().getBiome(origin).unwrapKey()
                        .map(k -> k.location().getPath()).orElse("");
                if (biomePath.equals("cherry_grove") || biomePath.equals("deep_dark")
                        || biomePath.equals("mushroom_fields") || biomePath.equals("badlands")
                        || biomePath.equals("ice_spikes")) {
                    greg.recordPoi(origin, "BIOME_RARE", currentDim);
                }
            }
        }

        // 6. Точки интереса (железный голем, жители) в радиусе 12 блоков
        List<Villager> villagers = greg.level().getEntitiesOfClass(
                Villager.class,
                greg.getBoundingBox().inflate(12.0),
                Villager::isAlive
        );
        if (!villagers.isEmpty()) {
            greg.recordPoi(villagers.get(0).blockPosition(), "VILLAGE", currentDim);
        }
        if (greg.canCommentPoi()) {
            List<IronGolem> golems = greg.level().getEntitiesOfClass(
                    IronGolem.class,
                    greg.getBoundingBox().inflate(12.0),
                    IronGolem::isAlive
            );
            if (!golems.isEmpty()) {
                greg.chatToOwner(owner, GregSpeech.poiGolem());
                greg.resetPoiCooldown();
                return;
            }
            if (!villagers.isEmpty()) {
                greg.setContextPos(villagers.get(0).blockPosition(), currentDim, "деревня");
                greg.chatToOwner(owner, GregSpeech.poiVillager());
                greg.resetPoiCooldown();
            }
        }
    }

    public record ActionReply(boolean ok, String reply) {}

    public static ActionReply executeVoiceApology(GregEntity greg) {
        boolean wasOnStrike = handleApologyState(greg);
        String msg = (wasOnStrike ? "Забастовка снята. " : "Извинения приняты. ")
                + "Настроение: " + greg.getMood() + ". "
                + (wasOnStrike ? GregSpeech.strikeForgivenApology() : GregSpeech.chatSorry());
        return new ActionReply(true, msg);
    }

    public static ActionReply executePronounGoThere(GregEntity greg) {
        BlockPos pos = greg.getFreshContextPos();
        String dim = greg.getLastContextDim();
        String label = greg.getLastContextLabel();
        if (pos == null) {
            return new ActionReply(false, GregSpeech.pronounNoPlace());
        }
        String currentDim = greg.level().dimension().location().toString();
        if (dim != null && !dim.equals(currentDim)) {
            return new ActionReply(false, GregSpeech.memoryPlaceOtherDim(label));
        }
        int dist = (int) Math.round(Math.sqrt(greg.blockPosition().distSqr(pos)));
        if (dist > 180) {
            return new ActionReply(false, formatMemoryPlace(greg, label, pos, dim, currentDim));
        }
        greg.startGoContextPos(pos);
        return new ActionReply(true, GregSpeech.pronounGoingThere(label));
    }

    public static ActionReply executePronounAttack(GregEntity greg, ServerPlayer player) {
        LivingEntity target = findLookedAtEntity(greg, player, 16.0);
        if (target == null) {
            LivingEntity lastHurt = player.getLastHurtMob();
            if (lastHurt != null && lastHurt.isAlive() && lastHurt != greg && !lastHurt.getUUID().equals(player.getUUID())) {
                target = lastHurt;
            } else {
                LivingEntity lastHurtBy = player.getLastHurtByMob();
                if (lastHurtBy != null && lastHurtBy.isAlive() && lastHurtBy != greg && !lastHurtBy.getUUID().equals(player.getUUID())) {
                    target = lastHurtBy;
                }
            }
        }
        if (target == null) {
            return new ActionReply(false, GregSpeech.pronounNoTarget());
        }
        if (target instanceof Creeper) {
            return new ActionReply(false, GregSpeech.pronounRefuseCreeper());
        }
        if (target instanceof Mob mob && mob.isAlive()) {
            greg.setTarget(mob);
            return new ActionReply(true, GregSpeech.pronounAttackTarget(mob.getName().getString()));
        }
        return new ActionReply(false, GregSpeech.pronounNoTarget());
    }

    private static String handlePronounGoThere(GregEntity greg) {
        return executePronounGoThere(greg).reply();
    }

    private static String handlePronounAttack(GregEntity greg, ServerPlayer player) {
        return executePronounAttack(greg, player).reply();
    }

    private static LivingEntity findLookedAtEntity(GregEntity greg, ServerPlayer player, double maxDist) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        List<LivingEntity> candidates = greg.level().getEntitiesOfClass(
                LivingEntity.class,
                player.getBoundingBox().inflate(maxDist),
                e -> e.isAlive() && e != player && e != greg && e instanceof Mob
        );
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : candidates) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double dist = to.length();
            if (dist < 0.1 || dist > maxDist) continue;
            double dot = look.dot(to.normalize());
            if (dot >= 0.90 && player.hasLineOfSight(e)) {
                double score = dist * (1.2 - dot);
                if (score < bestScore) {
                    bestScore = score;
                    best = e;
                }
            }
        }
        return best;
    }

    public static String buildInspectHandReply(GregEntity greg, Player player) {
        greg.getLookControl().setLookAt(player, 30.0f, 30.0f);
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        if (main.isEmpty() && off.isEmpty()) {
            return GregSpeech.handEmpty();
        }
        ItemStack primary = !main.isEmpty() ? main : off;
        GregItemCatalog.ItemInfo info = GregItemCatalog.inspect(primary);
        if (!info.enchantmentsRu().isEmpty()) {
            return GregSpeech.inspectHandEnchanted(info.describeDetailed());
        }
        if (primary.is(Items.SHIELD) && !greg.getOffhandItem().is(Items.SHIELD)) {
            return GregSpeech.handShieldJealous();
        }
        if (primary.is(Items.TNT) || primary.is(Items.TNT_MINECART)) {
            return GregSpeech.handTnt();
        }
        if (primary.is(Items.LAVA_BUCKET)) {
            return GregSpeech.handLava();
        }
        if (primary.is(Items.TOTEM_OF_UNDYING)) {
            return GregSpeech.handTotem();
        }
        if (info.valuable()) {
            return GregSpeech.inspectHandValuable(info.describeDetailed());
        }
        if (info.category() == GregItemCatalog.ItemCategory.FOOD_SAFE) {
            return GregSpeech.inspectHandFood(info.displayName());
        }
        if (info.category() == GregItemCatalog.ItemCategory.FOOD_HARMFUL) {
            return GregSpeech.inspectHandHarmfulFood(info.displayName());
        }
        if (info.category() == GregItemCatalog.ItemCategory.POTION) {
            return GregSpeech.inspectHandPotion(info.displayName());
        }
        if (info.category() == GregItemCatalog.ItemCategory.WEAPON
                || info.category() == GregItemCatalog.ItemCategory.RANGED
                || info.category() == GregItemCatalog.ItemCategory.TOOL
                || info.category() == GregItemCatalog.ItemCategory.SHIELD
                || info.category() == GregItemCatalog.ItemCategory.ARMOR) {
            return GregSpeech.inspectHandGear(info.describeDetailed());
        }
        return GregSpeech.inspectHandGeneric(info.describeDetailed(), info.category().labelRu());
    }

    private static String handlePronounPickup(GregEntity greg, ServerPlayer player, String itemQuery) {
        GregEntity.PickupStartResult res = greg.startPickupDroppedItem(player, itemQuery);
        return res.replyText();
    }

    public static String poiLabelRu(String poiType) {
        if (poiType == null) return "интересное место";
        return switch (poiType) {
            case "VILLAGE" -> "деревня";
            case "PORTAL" -> "портал в Незер";
            case "BIOME_RARE" -> "редкий биом";
            default -> "метка";
        };
    }

    public static String buildWaypointsReply(GregEntity greg, String requestedName) {
        String currentDim = greg.level().dimension().location().toString();
        if (requestedName != null && !requestedName.isBlank()) {
            GregEntity.Waypoint wp = greg.findWaypoint(requestedName);
            if (wp == null) {
                return GregSpeech.waypointNotFound(requestedName);
            }
            if (!wp.dim().equals(currentDim)) {
                return GregSpeech.waypointOtherDim(wp.name());
            }
            BlockPos origin = greg.blockPosition();
            int dx = wp.pos().getX() - origin.getX();
            int dz = wp.pos().getZ() - origin.getZ();
            int dist = (int) Math.round(Math.sqrt(origin.distSqr(wp.pos())));
            String dir = Math.abs(dx) >= Math.abs(dz)
                    ? (dx >= 0 ? "на восток" : "на запад")
                    : (dz >= 0 ? "на юг" : "на север");
            greg.setContextPos(wp.pos(), wp.dim(), wp.name());
            return GregSpeech.waypointWhere(wp.name(), dist, dir, wp.pos().getX(), wp.pos().getY(), wp.pos().getZ());
        }
        List<GregEntity.Waypoint> list = greg.getNamedWaypoints();
        if (list.isEmpty()) {
            return GregSpeech.waypointListEmpty();
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            GregEntity.Waypoint wp = list.get(i);
            if (i > 0) sb.append(", ");
            sb.append(wp.name()).append(" (").append(wp.pos().getX()).append(" ").append(wp.pos().getY()).append(" ").append(wp.pos().getZ()).append(")");
        }
        return GregSpeech.waypointList(sb.toString());
    }

    private static String buildMemoryPlacesReply(GregEntity greg, String hint) {
        String currentDim = greg.level().dimension().location().toString();
        BlockPos deathPos = greg.getLastDeathPos();
        String deathDim = greg.getLastDeathDim();
        BlockPos poiPos = greg.getLastPoiPos();
        String poiType = greg.getLastPoiType();
        String poiDim = greg.getLastPoiDim();

        String h = hint == null ? "all" : hint;
        if ("death".equals(h)) {
            if (deathPos != null) greg.setContextPos(deathPos, deathDim, "место твоей смерти");
            return formatMemoryPlace(greg, "место твоей смерти", deathPos, deathDim, currentDim);
        }
        if ("village".equals(h)) {
            if ("VILLAGE".equals(poiType) && poiPos != null) {
                greg.setContextPos(poiPos, poiDim, "деревня");
                return formatMemoryPlace(greg, "деревня", poiPos, poiDim, currentDim);
            }
            return "Я пока деревню рядом не запоминал.";
        }
        if ("portal".equals(h)) {
            if ("PORTAL".equals(poiType) && poiPos != null) {
                greg.setContextPos(poiPos, poiDim, "портал в Незер");
                return formatMemoryPlace(greg, "портал в Незер", poiPos, poiDim, currentDim);
            }
            return "Портал я пока не встречал и не записал.";
        }

        StringBuilder sb = new StringBuilder();
        if (deathPos != null) {
            sb.append(formatMemoryPlace(greg, "Место смерти", deathPos, deathDim, currentDim));
        }
        if (poiPos != null && poiType != null) {
            if (!sb.isEmpty()) sb.append(" ");
            sb.append(formatMemoryPlace(greg, poiLabelRu(poiType), poiPos, poiDim, currentDim));
        }
        if (!greg.getNamedWaypoints().isEmpty()) {
            if (!sb.isEmpty()) sb.append(" ");
            sb.append(buildWaypointsReply(greg, null));
        }
        return sb.isEmpty() ? GregSpeech.memoryPlaceNone() : sb.toString();
    }

    private static String formatMemoryPlace(GregEntity greg, String label, BlockPos target, String targetDim, String currentDim) {
        if (target == null) {
            return GregSpeech.memoryPlaceNone();
        }
        if (targetDim != null && !targetDim.equals(currentDim)) {
            return GregSpeech.memoryPlaceOtherDim(label);
        }
        BlockPos origin = greg.blockPosition();
        int dx = target.getX() - origin.getX();
        int dz = target.getZ() - origin.getZ();
        int dist = (int) Math.round(Math.sqrt(origin.distSqr(target)));
        String dir;
        if (Math.abs(dx) >= Math.abs(dz)) {
            dir = dx >= 0 ? "на восток" : "на запад";
        } else {
            dir = dz >= 0 ? "на юг" : "на север";
        }
        return GregSpeech.memoryPlaceReply(label, dist, dir);
    }

    private static String classifyOwnerHand(ItemStack stack) {
        if (stack.isEmpty()) return "EMPTY";
        if (isValuableItem(stack) || stack.getCount() >= 64) return "VALUABLE";
        return "OTHER";
    }

    public static boolean tryProactiveIdleOffer(GregEntity greg, Player owner) {
        if (greg.isOnStrike()) {
            return false;
        }
        long dayTime = greg.level().getDayTime() % 24000L;
        boolean isNight = dayTime >= 13000L && dayTime <= 23000L;

        if ((isNight || greg.level().isThundering()) && greg.hasHomeInCurrentDimension() && !greg.isAtHome()) {
            greg.setPendingTopic(PendingTopic.OFFER_GO_HOME);
            greg.openChatSession(400);
            greg.chatToOwner(owner, GregSpeech.proactiveOfferHome());
            return true;
        }
        if (!greg.level().canSeeSky(greg.blockPosition()) && greg.blockPosition().getY() < 50 && greg.hasPickaxe()) {
            greg.setPendingTopic(PendingTopic.OFFER_MINE_ORE);
            greg.openChatSession(400);
            greg.chatToOwner(owner, GregSpeech.proactiveOfferMine());
            return true;
        }
        if (!isNight && (owner.getFoodData().getFoodLevel() <= 10 || !greg.hasSafeFoodInBackpack()) && greg.getRandom().nextBoolean()) {
            greg.setPendingTopic(PendingTopic.OFFER_HUNT_FOOD);
            greg.openChatSession(400);
            greg.chatToOwner(owner, GregSpeech.proactiveOfferHunt());
            return true;
        }
        if ((greg.level().isRaining() || greg.hasFishingRod()) && greg.getRandom().nextBoolean()) {
            greg.setPendingTopic(PendingTopic.OFFER_FISH);
            greg.openChatSession(400);
            greg.chatToOwner(owner, GregSpeech.proactiveOfferFish());
            return true;
        }
        greg.setPendingTopic(PendingTopic.OFFER_CHOP_WOOD);
        greg.openChatSession(400);
        greg.chatToOwner(owner, GregSpeech.proactiveOfferWood());
        return true;
    }

    private static boolean isOwnerNearHazard(GregEntity greg, Player owner) {
        Level level = greg.level();
        ItemStack hand = owner.getMainHandItem();
        if ((hand.is(Items.TNT) || hand.is(Items.LAVA_BUCKET))
                && greg.hasHomeInCurrentDimension()
                && greg.getDistanceToHomeBlocks() <= 24) {
            return true;
        }

        BlockPos ownerPos = owner.blockPosition();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (level.getFluidState(ownerPos.offset(dx, dy, dz)).is(FluidTags.LAVA)) {
                        return true;
                    }
                }
            }
        }

        boolean ownerIndoorsAtHome = greg.hasHomeInCurrentDimension()
                && ownerPos.distSqr(greg.getHomePos()) <= 256.0
                && !level.canSeeSky(ownerPos);

        if (!ownerIndoorsAtHome && !owner.getAbilities().flying && owner.onGround()) {
            int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] d : dirs) {
                BlockPos edge = ownerPos.offset(d[0], 0, d[1]);
                if (level.getBlockState(edge).getCollisionShape(level, edge).isEmpty()) {
                    boolean deepDrop = true;
                    for (int drop = 1; drop <= 8; drop++) {
                        BlockPos below = edge.below(drop);
                        if (!level.getBlockState(below).getCollisionShape(level, below).isEmpty()
                                || level.getFluidState(below).is(FluidTags.WATER)) {
                            deepDrop = false;
                            break;
                        }
                    }
                    if (deepDrop) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean prefersHomeChoice(GregEntity greg, String option) {
        String lower = option.toLowerCase(Locale.ROOT);
        boolean mentionsHome = lower.contains("дом") || lower.contains("спать") || lower.contains("баз");
        if (!mentionsHome) return false;
        long dayTime = greg.level().getDayTime() % 24000L;
        boolean isNight = dayTime >= 13000L && dayTime <= 23000L;
        return isNight || greg.getHealth() <= greg.getMaxHealth() * 0.5f;
    }

    private static boolean containsFishWord(String option) {
        return option.toLowerCase(Locale.ROOT).contains("рыб");
    }

    private static boolean isValuableItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.is(Items.DIAMOND) || stack.is(Items.DIAMOND_BLOCK)
                || stack.is(Items.EMERALD) || stack.is(Items.EMERALD_BLOCK)
                || stack.is(Items.GOLD_INGOT) || stack.is(Items.GOLD_BLOCK)
                || stack.is(Items.NETHERITE_INGOT);
    }

    private static boolean playerHasFishingRod(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (!st.isEmpty() && st.getItem() instanceof FishingRodItem) {
                return true;
            }
        }
        return false;
    }
}
