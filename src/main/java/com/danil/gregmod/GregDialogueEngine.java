package com.danil.gregmod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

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
        FISH_JUNK_OR_EMPTY
    }

    public record MemoryEvent(EventType type, String detail, long gameTime) {}

    public enum PendingTopic {
        NONE,
        OFFER_CHOP_WOOD,
        OFFER_GUARD,
        OFFER_FOLLOW,
        OFFER_FISH,
        OFFER_GO_HOME,
        TELLING_JOKES,
        WAIT_APOLOGY,
        ASKED_FOR_FOOD,
        PLAYING_RPS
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
        greg.chatToOwner(player, GregSpeech.strikeRefuse());
        return true;
    }

    public static void onReceivedFood(GregEntity greg, Player owner) {
        if (owner == null) return;
        greg.recordEvent(EventType.GOT_FOOD, "");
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
            greg.chatToOwner(owner, GregSpeech.gotFoodThanks());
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
        greg.recordEvent(EventType.OWNER_CHEATED, lowerCmd);

        if (!greg.canCommentCheat()) {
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

    public static void handleCommandChat(
            GregEntity greg,
            ServerPlayer player,
            GregCommandParser.ParsedCommand cmd,
            String rawText
    ) {
        greg.openChatSession(400);
        MoodTier tier = fromMood(greg.getMood());

        // Анти-попугай (не ругаем за шутки и мини-игры)
        String repeatPrefix = "";
        boolean checkRepeat = cmd.action() != GregCommandParser.Action.CHAT_JOKE
                && cmd.action() != GregCommandParser.Action.CHAT_RPS_START
                && cmd.action() != GregCommandParser.Action.CHAT_COIN_FLIP;
        if (checkRepeat) {
            String key = cmd.action().name() + (cmd.textA() != null ? ":" + cmd.textA() : "");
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
                if (greg.getMood() > -10) {
                    reply = GregSpeech.whyAngryNotAngry();
                } else if (greg.hasRecentEvent(EventType.FRIENDLY_FIRE)) {
                    reply = GregSpeech.whyAngryFriendlyFire();
                } else if (greg.hasRecentEvent(EventType.CHOPPED_BAREHAND)) {
                    reply = GregSpeech.whyAngryBarehand();
                } else {
                    reply = GregSpeech.whyAngryGeneral();
                }
            }
            case CHAT_RESPECT -> reply = GregSpeech.chatRespect(tier);
            case CHAT_WHO_IS_COOLER -> reply = greg.hasRecentEvent(EventType.OWNER_CHEATED)
                    ? GregSpeech.roastAfterCheat()
                    : GregSpeech.chatWhoIsCooler(tier);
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
                    boolean playerValuable = isValuableItem(player.getMainHandItem()) || isValuableItem(player.getOffhandItem());
                    reply = (playerValuable || greg.hasValuablesInBackpack())
                            ? GregSpeech.stateRichShare()
                            : GregSpeech.stateRichBroke();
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
                greg.setPendingTopic(PendingTopic.WAIT_APOLOGY);
                reply = GregSpeech.chatInsult(fromMood(greg.getMood()));
                MemoryEvent mem = greg.getLatestMemoryEvent();
                if (mem != null && greg.getRandom().nextFloat() < 0.4f) {
                    reply += " " + GregSpeech.memoryAside(mem);
                }
            }
            case CHAT_SORRY -> {
                handleApology(greg, player);
                return;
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

        greg.chatToOwner(player, repeatPrefix + reply + shoutSuffix);
    }

    private static void handleWhatToDo(GregEntity greg, ServerPlayer player) {
        long dayTime = greg.level().getDayTime() % 24000L;
        boolean isNight = dayTime >= 13000L && dayTime <= 23000L;
        boolean lowHp = greg.getHealth() <= greg.getMaxHealth() * 0.5f || player.getHealth() <= 8.0f;
        boolean stormy = greg.level().isThundering();

        if ((isNight || stormy || lowHp) && greg.hasHomeInCurrentDimension()) {
            greg.setPendingTopic(PendingTopic.OFFER_GO_HOME);
            greg.chatToOwner(player, GregSpeech.proactiveOfferHome());
            return;
        }
        if (isNight) {
            greg.setPendingTopic(PendingTopic.OFFER_GUARD);
            greg.chatToOwner(player, GregSpeech.whatToDoNightGuard());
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

    private static void handleApology(GregEntity greg, Player player) {
        boolean wasOnStrike = greg.isOnStrike();
        greg.adjustMood(18);
        if (wasOnStrike && greg.getMood() < -15) {
            greg.setMood(-15);
        }
        greg.setPendingTopic(PendingTopic.NONE);
        if (wasOnStrike) {
            greg.recordEvent(EventType.STRIKE_RESOLVED, "apology");
            greg.chatToOwner(player, GregSpeech.strikeForgivenApology());
        } else {
            greg.chatToOwner(player, GregSpeech.chatSorry());
        }
    }

    public static boolean handleFollowUp(GregEntity greg, ServerPlayer player, String rawText) {
        PendingTopic topic = greg.getPendingTopic();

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
                    greg.adjustMood(3);
                    greg.chatToOwner(player, GregSpeech.rpsPlayerWin(pName, gName));
                } else {
                    greg.chatToOwner(player, GregSpeech.rpsGregWin(pName, gName));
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
                    boolean hasTool = !greg.getMainHandItem().isEmpty();
                    greg.startChoppingWood(16);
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

        // 3. Конструктор фраз из 3 частей (~55% случаев) или готовый пул по MoodTier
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
            return "на дворе гроза пиздец какая.";
        }
        if (greg.level().isRaining()) {
            return "дождь льёт, всё мокрое к херам.";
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
        if (inCombat || greg.isAwaitingDeliveryChoice() || greg.tickCount % 40 != 0) {
            return;
        }
        if (greg.distanceToSqr(owner) > 400.0) {
            return;
        }

        // 1. Нет еды в рюкзаке и просело HP
        if (greg.canAskForFood()
                && !greg.hasSafeFoodInBackpack()
                && greg.getHealth() < greg.getMaxHealth() * 0.75f) {
            greg.setPendingTopic(PendingTopic.ASKED_FOR_FOOD);
            greg.openChatSession(400);
            greg.chatToOwner(owner, GregSpeech.proactiveAskFood());
            greg.resetAskFoodCooldown();
            return;
        }

        // 2. Перегруз рюкзака (>= 22 из 27 слотов)
        if (greg.canWarnBackpackFull() && greg.countOccupiedBackpackSlots() >= 22) {
            greg.chatToOwner(owner, GregSpeech.backpackAlmostFull());
            greg.resetBackpackWarnCooldown();
            return;
        }

        // 3. Опасность рядом с игроком (TNT/лава у базы, лава рядом с ногами, крутой обрыв)
        if (greg.canWarnHazard() && isOwnerNearHazard(greg, owner)) {
            greg.chatToOwner(owner, GregSpeech.ownerNearHazard());
            greg.resetHazardCooldown();
            return;
        }

        // 4. Точки интереса (железный голем, жители) в радиусе 12 блоков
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
            List<Villager> villagers = greg.level().getEntitiesOfClass(
                    Villager.class,
                    greg.getBoundingBox().inflate(12.0),
                    Villager::isAlive
            );
            if (!villagers.isEmpty()) {
                greg.chatToOwner(owner, GregSpeech.poiVillager());
                greg.resetPoiCooldown();
            }
        }
    }

    public static boolean tryProactiveIdleOffer(GregEntity greg, Player owner) {
        if (greg.isOnStrike()) {
            return false;
        }
        long dayTime = greg.level().getDayTime() % 24000L;
        boolean isNight = dayTime >= 13000L && dayTime <= 23000L;

        if ((isNight || greg.level().isThundering()) && greg.hasHomeInCurrentDimension() && greg.getDistanceToHomeBlocks() > 16) {
            greg.setPendingTopic(PendingTopic.OFFER_GO_HOME);
            greg.openChatSession(400);
            greg.chatToOwner(owner, GregSpeech.proactiveOfferHome());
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

        if (!owner.getAbilities().flying && owner.onGround()) {
            int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] d : dirs) {
                BlockPos edge = ownerPos.offset(d[0], 0, d[1]);
                if (!level.getBlockState(edge).isSolid()) {
                    boolean deepDrop = true;
                    for (int drop = 1; drop <= 5; drop++) {
                        if (level.getBlockState(edge.below(drop)).isSolid()
                                || level.getFluidState(edge.below(drop)).is(FluidTags.WATER)) {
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
