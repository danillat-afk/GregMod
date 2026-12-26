package com.danil.gregmod;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class GregCommandParser {

    public enum Action {
        // Команды
        TELEPORT,
        FOLLOW,
        STAY,
        GUARD,
        SET_HOME,
        GO_HOME,
        CHOP_WOOD,
        FISH,
        HUNT_FOOD,
        MINE_ORE,
        FARM,
        GIVE_ITEM,
        DROP_ITEM,
        EQUIP_ITEM,
        UNEQUIP_ITEM,
        BOARD_BOAT,
        LEAVE_BOAT,
        CRAFT_BREAD,
        BIND_CHEST_CATEGORY,
        TAKE_FROM_FURNACE,
        TAKE_FROM_CHEST,
        GIVE_WAND,
        SMELT,
        BUILD_AREA,
        BREAK_LOOKED,
        TORCHES_ON,
        TORCHES_OFF,
        PLACE_TORCH,
        DELIVERY_CHEST,
        DELIVERY_OWNER,
        DELIVERY_KEEP,
        DELIVERY_ASK,
        STATUS,
        HELP,
        // Новые диалоговые / мета-команды
        CHAT_STATS,
        CHAT_NEGATION,
        CHAT_OR_CHOICE,
        CHAT_PLAYER_STATE,
        CHAT_WHY_ANGRY,
        CHAT_RESPECT,
        CHAT_WHO_IS_COOLER,
        CHAT_BET,
        CHAT_COIN_FLIP,
        CHAT_RPS_START,
        CHAT_MEMORY_PLACES,
        INSPECT_HAND,
        INSPECT_LOOKED,
        INSPECT_TRADES,
        READ_TEXT,
        SET_REMINDER,
        COLLECT_DROPS,
        SAVE_WAYPOINT,
        GO_WAYPOINT,
        LIST_WAYPOINTS,
        REMEMBER_FACT,
        LIST_MEMORY,
        FORGET_FACT,
        CHECK_BASE,
        LOOK_SCREEN,
        CHECK_INVENTORY,
        PLAYER_DOSSIER,
        PRONOUN_GO_THERE,
        PRONOUN_ATTACK,
        PRONOUN_PICKUP,
        PRONOUN_CANCEL,
        CHAT_BRAG,
        // Разговорник
        CHAT_GREETING,
        CHAT_HOW_ARE_YOU,
        CHAT_PRAISE,
        CHAT_INSULT,
        CHAT_SORRY,
        CHAT_JOKE,
        CHAT_WHO_ARE_YOU,
        CHAT_WHERE_ARE_WE,
        CHAT_WHAT_TO_DO,
        CHAT_GOODBYE,
        CHAT_DANGER,
        CHAT_FOOD,
        CHAT_LAUGH,
        CHAT_MOOD,
        CHAT_QUESTION,
        UNKNOWN
    }

    public enum FollowUp {
        YES,
        NO,
        MORE,
        WHY,
        SORRY,
        INSULT,
        PRAISE,
        LAUGH,
        NONE
    }

    public record ParsedCommand(
            Action action,
            int amount,
            String textA,
            String textB,
            ParsedCommand queuedCommand
    ) {
        public ParsedCommand(Action action, int amount) {
            this(action, amount, null, null, null);
        }

        public ParsedCommand(Action action, int amount, String textA, String textB) {
            this(action, amount, textA, textB, null);
        }

        public boolean isActionCommand() {
            return switch (action) {
                case TELEPORT, FOLLOW, STAY, GUARD, SET_HOME, GO_HOME,
                     CHOP_WOOD, FISH, HUNT_FOOD, MINE_ORE, FARM,
                     GIVE_ITEM, DROP_ITEM, EQUIP_ITEM, UNEQUIP_ITEM, BOARD_BOAT, LEAVE_BOAT, CRAFT_BREAD, BIND_CHEST_CATEGORY,
                     TAKE_FROM_FURNACE, TAKE_FROM_CHEST,
                     SAVE_WAYPOINT, GO_WAYPOINT, REMEMBER_FACT, FORGET_FACT, LOOK_SCREEN, SET_REMINDER, COLLECT_DROPS,
                     GIVE_WAND, SMELT, BUILD_AREA, BREAK_LOOKED,
                     TORCHES_ON, TORCHES_OFF, PLACE_TORCH,
                     DELIVERY_CHEST, DELIVERY_OWNER, DELIVERY_KEEP, DELIVERY_ASK,
                     PRONOUN_GO_THERE, PRONOUN_ATTACK, PRONOUN_PICKUP -> true;
                default -> false;
            };
        }
    }

    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\b(\\d+)\\b");
    private static final Pattern IN_CHEST_PATTERN = Pattern.compile("(?<![а-яa-z0-9_])в сундук(?![а-яa-z0-9_])");
    private static final Pattern IN_HOME_PATTERN = Pattern.compile("(?<![а-яa-z0-9_])в дом(?![а-яa-z0-9_])");

    private static final String[] QUEUE_SEPARATORS = {
            " а потом ",
            " и потом ",
            " потом ",
            " затем "
    };

    private static final String[] COMPACT_QUEUE_SUFFIXES = {
            " и иди домой",
            " и домой",
            " и на базу",
            " и за мной"
    };

    public static ParsedCommand parse(String rawText) {
        String text = normalize(rawText);
        if (GregPolicy.advice(text)) return new ParsedCommand(Action.CHAT_QUESTION, 0);
        if (GregPolicy.isThirdPersonStatement(text)) {
            return new ParsedCommand(text.contains("?") ? Action.CHAT_QUESTION : Action.UNKNOWN, 0);
        }
        String withoutName = stripGregName(text);

        // Многошаговая цепочка задач (до 6 шагов: «а потом», «и потом», «потом», «затем»)
        ParsedCommand chained = parseActionChain(withoutName, 0);
        if (chained != null && chained.queuedCommand() != null) {
            return chained;
        }

        // Компактные хвосты («наруби 16 и домой», «порыбачь 5 и за мной»)
        for (String suffix : COMPACT_QUEUE_SUFFIXES) {
            if (withoutName.endsWith(suffix) && withoutName.length() > suffix.length() + 1) {
                String part1 = withoutName.substring(0, withoutName.length() - suffix.length()).trim();
                String part2 = suffix.substring(3).trim(); // без ведущего " и "
                ParsedCommand first = parseSingle(part1);
                ParsedCommand second = parseSingle(part2);
                if (first.isActionCommand() && second.isActionCommand()) {
                    return new ParsedCommand(first.action(), first.amount(), first.textA(), first.textB(), second);
                }
            }
        }

        return parseSingle(text);
    }

    private static final int MAX_CHAIN_DEPTH = 6;

    private static ParsedCommand parseActionChain(String text, int depth) {
        if (depth >= MAX_CHAIN_DEPTH - 1 || text == null || text.isBlank()) {
            return null;
        }
        int bestIdx = -1;
        String bestSep = null;
        for (String sep : QUEUE_SEPARATORS) {
            int idx = text.indexOf(sep);
            if (idx > 0 && (bestIdx < 0 || idx < bestIdx || (idx == bestIdx && sep.length() > bestSep.length()))) {
                bestIdx = idx;
                bestSep = sep;
            }
        }
        if (bestIdx < 0 || bestSep == null) {
            return null;
        }
        String part1 = text.substring(0, bestIdx).trim();
        String part2 = text.substring(bestIdx + bestSep.length()).trim();
        ParsedCommand first = parseSingle(part1);
        if (!first.isActionCommand()) {
            return null;
        }
        ParsedCommand restChain = parseActionChain(part2, depth + 1);
        ParsedCommand second = (restChain != null) ? restChain : parseSingle(part2);
        if (!second.isActionCommand()) {
            return null;
        }
        return new ParsedCommand(first.action(), first.amount(), first.textA(), first.textB(), second);
    }

    private static ParsedCommand parseSingle(String rawNormalized) {
        String text = normalize(rawNormalized);
        String shortClean = stripGregName(text).replaceAll("[!?.,]", " ").replaceAll("\\s+", " ").trim();
        int shortWords = shortClean.isEmpty() ? 0 : shortClean.split("\\s+").length;
        boolean isLongQuestion = text.contains("?") && shortWords >= 5 && !startsWithCommandWord(shortClean);

        // 1. Помощь / список команд
        if (containsAny(text,
                "помощь", "хелп", "команды", "что умеешь", "че умеешь", "список команд")) {
            return new ParsedCommand(Action.HELP, 0);
        }

        // 2. Наезды и ругань ПЕРЕД командами движения и отрицаниями («иди нахуй» не должно стать FOLLOW)
        if (containsWord(shortClean, "лох") || containsAny(text,
                "иди нахуй", "пошел нахуй", "иди в жопу", "пошел в жопу", "заткнись", "замолчи",
                "тупой", "дебил", "идиот", "дурак", "даун", "уебок", "уебан", "мудак",
                "мудила", "чмо", "пидор", "сука", "бесишь", "заебал", "говно", "бесполезн")) {
            return new ParsedCommand(Action.CHAT_INSULT, 0);
        }

        // 3. Отрицания команд («не руби», «не рыбачь», «не иди», «хватит рубить»)
        ParsedCommand negation = parseNegation(text);
        if (negation != null) {
            return negation;
        }

        // 3a. Привязка сундука по категории (ПЕРЕД обычным DELIVERY_CHEST)
        ParsedCommand bindChestCmd = parseBindChestCategory(text);
        if (bindChestCmd != null) {
            return bindChestCmd;
        }

        // 3a2. Забор предметов из печек и сундуков (ПЕРЕД EQUIP_ITEM, DELIVERY_CHEST, SMELT, PICKUP)
        ParsedCommand takeContainerCmd = parseTakeFromContainer(text, shortClean);
        if (takeContainerCmd != null) {
            return takeContainerCmd;
        }

        // 3b. Явные команды снятия/уборки и экипировки
        // Строго ПЕРЕД DELIVERY_CHEST / DELIVERY_OWNER (там есть «сложи», «в руки») и ПЕРЕД BREAK_LOOKED («убери блок»)
        ParsedCommand unequipCmd = parseUnequipItem(text, shortClean);
        if (unequipCmd != null) {
            return unequipCmd;
        }
        ParsedCommand equipCmd = parseEquipItem(text, shortClean);
        if (equipCmd != null) {
            return equipCmd;
        }

        // 4. Команды доставки / сундука (ПЕРЕД телепортом)
        if (IN_CHEST_PATTERN.matcher(text).find() || containsAny(text,
                "складывай сюда", "положи сюда", "клади сюда", "кидай сюда", "убирай сюда",
                "сюда складывай", "сюда клади", "сюда положи", "сюда кидай",
                "в этот сундук", "складывай в сундук", "неси в сундук",
                "отнеси в сундук", "тащи в сундук", "клади в сундук", "положи в сундук",
                "сложи в сундук", "сложи все", "сложи всё", "иди сложи", "сложи вещи",
                "сложи ресурсы", "сложи лут", "сложи предмет", "разгрузи", "выгрузи",
                "выложи в сундук", "отнеси на склад", "сдай лут", "сдай вещи",
                "в бочку", "складывай в бочку", "положи в бочку", "клади в бочку")) {
            String chestItem = extractChestItemQuery(text, shortClean);
            return new ParsedCommand(Action.DELIVERY_CHEST, 0, chestItem, null);
        }

        if (containsAny(text,
                "собирай у себя", "оставляй у себя", "оставь у себя", "держи у себя",
                "храни у себя", "у себя оставь", "у себя держи", "оставь себе",
                "себе оставь", "себе забирай", "в свой инвентарь", "не отдавай",
                "к себе складывай", "собирай себе", "держи себе")) {
            return new ParsedCommand(Action.DELIVERY_KEEP, 0);
        }

        if (containsAny(text,
                "приноси мне", "неси мне", "отнеси мне", "тащи мне", "отдай мне",
                "давай мне", "мне неси", "мне приноси", "ко мне неси", "принеси мне",
                "в руки", "отдай все", "отдавай мне",
                "отдай вещи", "отдай ресурсы", "отдай лут", "отдай блоки", "отдай добычу",
                "скинь мне", "скинь вещи", "скинь лут")) {
            return new ParsedCommand(Action.DELIVERY_OWNER, 0);
        }

        if (containsAny(text,
                "спрашивай", "спроси куда", "уточняй", "всегда спрашивай")) {
            return new ParsedCommand(Action.DELIVERY_ASK, 0);
        }

        // 5. Статус / статистика
        if (containsAny(text,
                "статус", "сколько хп", "здоровь", "инфо", "прочность", "что делаешь", "че делаешь")) {
            return new ParsedCommand(Action.STATUS, 0);
        }

        if (containsAny(text,
                "что ты обо мне знаешь", "что знаешь обо мне", "мое досье", "досье на меня",
                "прожарь меня", "моя статистика", "расскажи обо мне")
                || containsWord(shortClean, "досье")) {
            return new ParsedCommand(Action.PLAYER_DOSSIER, 0);
        }

        if (containsAny(text,
                "статистик", "сколько срубил", "сколько убил", "сколько поймал",
                "мои косяки", "история", "достижен", "счетчик")) {
            return new ParsedCommand(Action.CHAT_STATS, 0);
        }

        // 5a0. Ревизия рюкзака, сундуков и состояния базы (печки/грядки) — ДО TORCHES_ON и разговорника
        if (parseCheckBase(text)) {
            return new ParsedCommand(Action.CHECK_BASE, 0);
        }
        ParsedCommand invCmd = parseCheckInventory(text);
        if (invCmd != null) {
            return invCmd;
        }

        // 5a1. Чтение табличек и книг с пером
        if (containsAny(text,
                "прочитай", "прочти", "зачитай", "почитай",
                "что написано", "что там написано", "что на табличке", "что в книге")) {
            return new ParsedCommand(Action.READ_TEXT, 0);
        }

        // 5a1b. Игровые напоминалки (ПЕРЕД GO_HOME/SMELT/MINE_ORE, т.к. текст может содержать «печку», «домой» и т.д.)
        ParsedCommand remCmd = parseReminder(text);
        if (remCmd != null) {
            return remCmd;
        }

        // 5a. Явная команда «поставь факел» прямо сейчас (ДО TORCHES_ON и разговорника)
        boolean isTorchInventoryQuestion = containsAny(text,
                "есть", "сколько", "где", "остал", "хватит ли", "много ли");
        boolean explicitPlaceTorchNow = !isTorchInventoryQuestion && containsAny(text,
                "поставь факел", "факел поставь", "кинь факел", "воткни факел",
                "поставь свет", "поставь тут факел", "поставь здесь факел",
                "факел сюда", "факел тут", "факел здесь",
                "поставишь факел", "факел поставишь", "может поставишь факел", "факел может поставишь");
        if (explicitPlaceTorchNow) {
            return new ParsedCommand(Action.PLACE_TORCH, 0);
        }

        // 5a2. Крафт хлеба из пшеницы (ДО GIVE_ITEM, FARM и CHAT_FOOD)
        ParsedCommand craftBreadCmd = parseCraftBread(text);
        if (craftBreadCmd != null) {
            return craftBreadCmd;
        }

        // 5a3. Лодки строго по команде (ДО TELEPORT, STAY, FOLLOW)
        if (!isLongQuestion) {
            ParsedCommand boatCmd = parseBoatCommand(text, shortClean, shortWords);
            if (boatCmd != null) {
                return boatCmd;
            }
        }

        // 5a4. Выдача конкретного предмета / категории («дай 10 факелов», «дай хлеба», «дай кирку»)
        // Проверяем ДО TORCHES_ON (чтобы «дай факелы»/«дай 10 факелов» не включало авто-факелы), но не ломаем «дай свет» и «дай жезл».
        if (containsAny(text,
                "дай жезл", "выдай жезл", "нужен жезл", "жезл грега",
                "дай указк", "выдай указк", "нужна указк", "указка грега")
                || (shortWords <= 2 && (containsWord(shortClean, "жезл")
                || containsWord(shortClean, "указка")
                || containsWord(shortClean, "указку")))) {
            return new ParsedCommand(Action.GIVE_WAND, 0);
        }

        ParsedCommand dropItemCmd = parseDropItem(text, shortClean);
        if (dropItemCmd != null) {
            return dropItemCmd;
        }

        ParsedCommand giveItemCmd = parseGiveItem(text, shortClean);
        if (giveItemCmd != null) {
            return giveItemCmd;
        }

        // 5a5. Уборка всего дропа с земли строго по команде («собери всё с земли», «подбери весь лут»)
        if (parseCollectDrops(text)) {
            return new ParsedCommand(Action.COLLECT_DROPS, 0);
        }

        // 5a5b. Подбор выброшенного предмета строго по команде («на возьми алмаз», «подбери кирку», «возьми это»)
        // Проверяем ДО CHOP_WOOD/FISH/HUNT_FOOD/MINE_ORE, чтобы «на возьми дерево» не стало рубкой!
        ParsedCommand pickupCmd = parsePickupItem(text, shortClean, shortWords);
        if (pickupCmd != null) {
            return pickupCmd;
        }

        // 5a6. Зрение (один снимок экрана по явной команде) и осмотр рук игрока
        if (parseLookScreen(text)) {
            return new ParsedCommand(Action.LOOK_SCREEN, 0);
        }
        if (parseInspectHand(text)) {
            return new ParsedCommand(Action.INSPECT_HAND, 0);
        }

        // 5b. Включение авто-факелов (без ложного срабатывания на вопросы про факелы и подстроку «свет» внутри «рассвет»)
        boolean explicitTorchCmd = containsAny(text,
                "ставь факел", "включи факел", "включи автофакел",
                "освещай", "посвети", "дай свет", "включи свет");
        boolean isTorchQuestion = text.contains("?") || isTorchInventoryQuestion;
        if (explicitTorchCmd || (text.contains("факелы") && !isTorchQuestion && !containsGiveVerb(text, shortClean))) {
            return new ParsedCommand(Action.TORCHES_ON, 0);
        }

        // 6. Точка дома и именованные метки (ПЕРЕД телепортом и FOLLOW)
        ParsedCommand saveWpCmd = parseSaveWaypoint(shortClean);
        if (saveWpCmd != null) {
            return saveWpCmd;
        }

        ParsedCommand memCmd = parseMemoryFact(text, shortClean);
        if (memCmd != null) {
            return memCmd;
        }

        ParsedCommand listWpCmd = parseListWaypoints(text, shortClean);
        if (listWpCmd != null) {
            return listWpCmd;
        }

        if (containsAny(text,
                "это дом", "тут дом", "здесь дом", "запомни дом", "поставь дом",
                "наш дом", "сохрани дом", "дом тут", "дом здесь",
                "это база", "тут база", "здесь база", "запомни базу", "поставь базу",
                "база тут", "база здесь")) {
            return new ParsedCommand(Action.SET_HOME, 0);
        }

        if (IN_HOME_PATTERN.matcher(text).find() || containsAny(text,
                "домой", "на базу", "к дому", "иди в хату", "вали в хату")) {
            boolean guide = containsAny(text,
                    "пошли домой", "пойдем домой", "веди домой",
                    "пошли на базу", "пойдем на базу", "веди на базу");
            return new ParsedCommand(Action.GO_HOME, 0, guide ? "GUIDE" : null, null);
        }

        ParsedCommand goWpCmd = parseGoWaypoint(text, shortClean);
        if (goWpCmd != null) {
            return goWpCmd;
        }

        // 7. Телепорт (в длинном вопросе не перехватываем широкое «сюда» / «ко мне»)
        boolean tpCmd = containsWord(shortClean, "тп") || containsAny(text, "тпш", "тпх", "телепорт", "бегом ко мне");
        if (isLongQuestion
                ? tpCmd
                : (tpCmd || containsAny(text, "ко мне", "сюда", "вернись", "приди", "подлети"))) {
            return new ParsedCommand(Action.TELEPORT, 0);
        }

        // 7a. Короткие местоимения-отмены («хватит», «брось», «отстань», «забей», «хорош») ПЕРЕД STAY
        if (shortWords >= 1 && shortWords <= 3 && (containsWord(shortClean, "хватит")
                || containsWord(shortClean, "брось")
                || containsWord(shortClean, "отстань")
                || containsWord(shortClean, "забей")
                || containsWord(shortClean, "хорош"))) {
            return new ParsedCommand(Action.PRONOUN_CANCEL, 0);
        }

        // 8. Стоп / ожидание
        if (containsWord(shortClean, "стой") || containsWord(shortClean, "постой")
                || containsWord(shortClean, "жди") || containsWord(shortClean, "подожди")
                || containsAny(text,
                        "стоп", "хватит", "отбой", "замри", "остановись",
                        "не двигайся", "хвать", "отмена", "на месте")) {
            return new ParsedCommand(Action.STAY, 0);
        }

        // 9. Мини-игры: монетка и КНБ ПЕРЕД оракулом «А или Б» (чтобы «орел или решка» стало монеткой)
        if (containsAny(text,
                "кинь монетку", "подбрось монетку", "брось монетку", "орел или решка", "монетку", "монетка")) {
            return new ParsedCommand(Action.CHAT_COIN_FLIP, 0);
        }

        if (containsAny(text,
                "камень ножницы бумага", "сыграем в кнб", "давай в кнб", "в кнб")
                || containsWord(text.replaceAll("[!?.,]", " ").replaceAll("\\s+", " ").trim(), "кнб")) {
            return new ParsedCommand(Action.CHAT_RPS_START, 0);
        }

        // 9a. Пространственная память (ПЕРЕД CHOP_WOOD и CHAT_PLAYER_STATE, чтобы «деревня» не ушла в «дерев», а «где я умер» в «я умер»)
        if (containsAny(text,
                "где я умер", "где сдох", "где моя смерть", "где вещи")) {
            return new ParsedCommand(Action.CHAT_MEMORY_PLACES, 0, "death", null);
        }

        if (containsAny(text, "где деревня", "где жители")) {
            return new ParsedCommand(Action.CHAT_MEMORY_PLACES, 0, "village", null);
        }

        if (containsAny(text, "где портал")) {
            return new ParsedCommand(Action.CHAT_MEMORY_PLACES, 0, "portal", null);
        }

        if (containsAny(text, "что ты запомнил", "какие места запомнил", "что запомнил")) {
            return new ParsedCommand(Action.CHAT_MEMORY_PLACES, 0, "all", null);
        }

        // 9b. Оракул «А или Б» проверяем ДО одиночных слов вроде «рыба»/«дерево», если есть явный союз « или »
        ParsedCommand orChoice = parseOrChoice(text);
        if (orChoice != null) {
            return orChoice;
        }

        // 9c. Переплавка/готовка и мини-строитель по зоне (ПЕРЕД CHOP_WOOD/FISH/HUNT_FOOD/MINE_ORE)
        if (containsAny(text,
                "переплав", "расплав", "плавь", "пожарь", "жарь", "запек",
                "в печку", "в печь", "приготовь ед", "приготовь мяс", "приготовь рыб")) {
            return new ParsedCommand(Action.SMELT, 0);
        }

        ParsedCommand breakCmd = parseBreakLooked(text);
        if (breakCmd != null) {
            return breakCmd;
        }

        // 9d. Осмотр торгов жителей/торговца и блока/моба/дропа в прицеле
        if (parseInspectTrades(text)) {
            return new ParsedCommand(Action.INSPECT_TRADES, 0);
        }

        if (parseInspectLooked(text)) {
            return new ParsedCommand(Action.INSPECT_LOOKED, 0);
        }

        ParsedCommand buildCmd = parseBuildArea(text);
        if (buildCmd != null) {
            return buildCmd;
        }

        // 10. Добыча дерева (исключаем слово «деревня» и точечный снос досок)
        if (text.matches(".*(?U)\\bне +(?:сруби|руби|наруби|поруби|вырубай)\\b.*")) {
            return new ParsedCommand(Action.CHAT_QUESTION, 0);
        }
        if (isLongQuestion && (text.contains("дерев") || text.contains("бревн") || GregPolicy.wood(text) != null)
                && !shortClean.matches("^(сруби|наруби|руби|поруби) .*")) {
            return new ParsedCommand(Action.CHAT_QUESTION, 0);
        }
        if ((GregPolicy.wood(text) != null && containsAny(text, "добудь", "принеси", "заготовь"))
                || (text.contains("дерев") && !text.contains("деревн"))
                || containsAny(text, "бревн", "бревен", "сруб", "поруб", "наруб", "лесоруб", "дров", "руби")) {
            int amount = extractAmount(text, 16);
            return new ParsedCommand(Action.CHOP_WOOD, amount, GregPolicy.wood(text), null);
        }

        // 10a. Рыбалка (ПЕРЕД HUNT_FOOD и MINE_ORE, чтобы «добудь рыбы» шло в рыбалку)
        if (containsAny(text,
                "рыбалк", "порыбач", "рыбач", "рыб", "налови", "удочк")) {
            int amount = extractAmount(text, 8);
            return new ParsedCommand(Action.FISH, amount);
        }

        // 10b. Добыча еды / охота (ПЕРЕД MINE_ORE, чтобы «добудь еды»/«надыбай мяса» не ушло в шахтёра)
        ParsedCommand huntCmd = parseHuntFood(text);
        if (huntCmd != null) {
            return huntCmd;
        }

        // 10b2. Фермер (FARM) — ПОСЛЕ SMELT/BUILD_AREA/HUNT_FOOD, но ДО MINE_ORE («вскопай грядки» != MINE_ORE)
        ParsedCommand farmCmd = parseFarm(text);
        if (farmCmd != null) {
            return farmCmd;
        }

        // 10c. Шахтёр v2 (MINE_ORE) — ПОСЛЕ CHOP_WOOD / FISH / HUNT_FOOD / FARM, ДО FOLLOW / GUARD
        ParsedCommand mineCmd = parseMineOre(text);
        if (mineCmd != null) {
            return mineCmd;
        }

        // 10b. Контекстные местоимения («туда», «вали его», «фас», «забери») ПЕРЕД GUARD и FOLLOW
        if (containsAny(shortClean, "иди туда", "пошли туда", "веди туда", "бежим туда")
                || (shortWords <= 3 && containsWord(shortClean, "туда"))) {
            return new ParsedCommand(Action.PRONOUN_GO_THERE, 0);
        }

        if (containsAny(text, "бей его", "вали его", "убей его", "мочи его", "атакуй его")
                || containsWord(shortClean, "фас")
                || (shortWords <= 2 && containsWord(shortClean, "его"))) {
            return new ParsedCommand(Action.PRONOUN_ATTACK, 0);
        }

        // 11. Охрана / атака
        if (containsWord(shortClean, "бей") || containsAny(text,
                "охраняй", "защищай", "атакуй", "убей", "прикрой", "мочи", "стража")) {
            return new ParsedCommand(Action.GUARD, 0);
        }

        // 12. «Что делать / куда пойдем» ПЕРЕД FOLLOW
        if (containsAny(text,
                "что делать", "че делать", "чем займемся", "куда пойдем", "какой план", "скучно", "что дальше", "че дальше")) {
            return new ParsedCommand(Action.CHAT_WHAT_TO_DO, 0);
        }

        // 13. Следование (длинные вопросы со словами «иди»/«пошли» отдаём ИИ/CHAT_QUESTION)
        if (!isLongQuestion && (containsWord(shortClean, "иди") || containsWord(shortClean, "пойди")
                || containsAny(text,
                        "за мной", "пошли", "пойдем", "рядом", "следуй", "двигай", "бежим", "давай за"))) {
            return new ParsedCommand(Action.FOLLOW, 0);
        }

        // =====================================================================
        // РАЗГОВОРНИК (ЕСЛИ ЭТО НЕ КОМАНДА)
        // =====================================================================

        if (containsAny(text,
                "почему ты злой", "что ты злой", "что злой", "за что",
                "ты чего злишься", "почему злишься", "чего обиделся", "почему обиделся")) {
            return new ParsedCommand(Action.CHAT_WHY_ANGRY, 0);
        }

        if (containsAny(text,
                "ты меня уважаешь", "уважаешь меня", "мы друзья", "ты мой бро", "мы кореша", "ты мне друг")) {
            return new ParsedCommand(Action.CHAT_RESPECT, 0);
        }

        if (containsAny(text,
                "кто круче", "кто лучше", "кто сильнее", "кто тут главный", "кто босс")) {
            return new ParsedCommand(Action.CHAT_WHO_IS_COOLER, 0);
        }

        if (containsAny(text,
                "спорим", "на спор", "забьемся")) {
            return new ParsedCommand(Action.CHAT_BET, 0);
        }

        ParsedCommand playerState = parsePlayerState(text);
        if (playerState != null) {
            return playerState;
        }

        if (containsAny(text,
                "как настроение", "ты злой", "ты обиделся", "как относишься", "настроение")) {
            return new ParsedCommand(Action.CHAT_MOOD, 0);
        }

        if (containsAny(text,
                "как дела", "как ты", "че как", "что как", "как сам", "как жизнь", "ты живой", "как оно")) {
            return new ParsedCommand(Action.CHAT_HOW_ARE_YOU, 0);
        }

        if (containsAny(text,
                "где мы", "что за биом", "какой биом", "куда мы пришли", "где я", "координаты", "где дом", "где база",
                "ты где", "где ты", "где грег", "куда пропал", "где пропал", "потерял тебя", "куда ты делся", "где ты там")) {
            return new ParsedCommand(Action.CHAT_WHERE_ARE_WE, 0);
        }

        if (containsAny(text,
                "пошути", "шутка", "шутку", "анекдот", "рассмеши", "смешное")) {
            return new ParsedCommand(Action.CHAT_JOKE, 0);
        }

        if (containsAny(text,
                "ты кто", "кто ты", "о себе", "ты бот", "нейросет", "ты ии", "искусственный интеллект")) {
            return new ParsedCommand(Action.CHAT_WHO_ARE_YOU, 0);
        }

        if (containsAny(text,
                "изи катка", "царь горы", "я царь", "я бог", "я профи", "в соло",
                "непобедимый", "я легенда", "кто тут батя", "разнес")
                || containsWord(shortClean, "изи")
                || containsWord(shortClean, "легко")
                || containsWord(shortClean, "профи")) {
            return new ParsedCommand(Action.CHAT_BRAG, 0);
        }

        if (containsAny(text,
                "молодец", "красава", "красавчик", "лучший", "спасибо", "сяб", "респект",
                "умница", "хорош", "крутой", "люблю", "топчик", "машина")) {
            return new ParsedCommand(Action.CHAT_PRAISE, 0);
        }

        if (containsAny(text,
                "прости", "сорян", "извини", "случайно", "не хотел", "виноват")) {
            return new ParsedCommand(Action.CHAT_SORRY, 0);
        }

        if ((containsWord(shortClean, "пока") && shortWords <= 3)
                || containsWord(shortClean, "бб")
                || containsAny(text, "спокойной ночи", "я спать", "до завтра", "бывай")) {
            return new ParsedCommand(Action.CHAT_GOODBYE, 0);
        }

        if (containsAny(text,
                "привет", "здорово", "дарова", "салам", "доброе утро", "добрый вечер")
                || containsWord(shortClean, "хай")
                || containsWord(shortClean, "ку")) {
            return new ParsedCommand(Action.CHAT_GREETING, 0);
        }

        if (!isLongQuestion && containsAny(text,
                "страшно", "крипер", "зомби", "скелет", "пещера", "темно", "сдохнем", "убьют", "боюсь")) {
            return new ParsedCommand(Action.CHAT_DANGER, 0);
        }

        if (!isLongQuestion && (containsWord(shortClean, "еда") || containsWord(shortClean, "еды") || containsWord(shortClean, "еду")
                || containsAny(text,
                        "жрать", "есть хочу", "хочу есть", "хочу жрать", "голодный", "покорми", "пожрать", "хавать", "кушать"))) {
            return new ParsedCommand(Action.CHAT_FOOD, 0);
        }

        if (containsAny(text,
                "ахах", "хаха", "лол", "кек", "ржу", "смешно", "угар")) {
            return new ParsedCommand(Action.CHAT_LAUGH, 0);
        }

        if (text.contains("?") || containsAny(text,
                "думаешь", "стоит ли", "как считаешь", "можно ли", "будем ли", "как думаешь")) {
            return new ParsedCommand(Action.CHAT_QUESTION, 0);
        }

        return new ParsedCommand(Action.UNKNOWN, 0);
    }

    private static ParsedCommand parseBindChestCategory(String text) {
        if (text.contains("?")) {
            return null;
        }
        boolean hasChestCue = containsAny(text,
                "сундук", "бочк",
                "сюда складывай", "сюда клади", "сюда кидай", "сюда ложи",
                "складывай сюда", "клади сюда", "кидай сюда", "ложи сюда",
                "этот сундук", "это сундук", "это общий",
                "сюда руд", "сюда кам", "сюда дерев", "сюда ед", "сюда урожа",
                "сундук для ", "ящик для ");
        if (!hasChestCue) {
            return null;
        }
        if (containsAny(text, "общий", "общего", "общем", "остальн", "хлам", "разн", "все подряд", "основн")) {
            return new ParsedCommand(Action.BIND_CHEST_CATEGORY, 0, "GENERAL", null);
        }
        if (containsAny(text, "руд", "камен", "камн", "булыж", "желез", "алмаз", "угол", "угл", "слитк", "минерал", "шахт")) {
            return new ParsedCommand(Action.BIND_CHEST_CATEGORY, 0, "ORE_STONE", null);
        }
        if ((text.contains("дерев") && !text.contains("деревн"))
                || containsAny(text, "брев", "доск", "растен", "сажен", "блок дере", "лес")) {
            return new ParsedCommand(Action.BIND_CHEST_CATEGORY, 0, "WOOD_PLANTS", null);
        }
        if (containsAny(text, "ед", "урожа", "ферм", "хлеб", "мяс", "рыб", "пшениц", "овощ", "семен", "жратв", "хавч", "морков", "картош", "свекл")) {
            return new ParsedCommand(Action.BIND_CHEST_CATEGORY, 0, "FOOD_CROPS", null);
        }
        return null;
    }

    private static ParsedCommand parseCraftBread(String text) {
        if (text.contains("?")) {
            return null;
        }
        if (containsAny(text,
                "скрафти хлеб", "скрафтить хлеб", "крафти хлеб", "хлеб скрафти",
                "сделай хлеб", "сделать хлеб", "хлеб сделай",
                "напеки хлеб", "испеки хлеб", "выпеки хлеб", "спеки хлеб",
                "сделай батон", "скрафти батон", "перекрафти пшениц",
                "из пшеницы хлеб", "хлеб из пшеницы")) {
            return new ParsedCommand(Action.CRAFT_BREAD, 0);
        }
        return null;
    }

    private static ParsedCommand parseBoatCommand(String text, String shortClean, int shortWords) {
        if (containsAny(text,
                "слезай с лодк", "слезь с лодк", "вылезай из лодк", "вылезь из лодк",
                "выходи из лодк", "выйди из лодк", "покинь лодк", "выпрыгивай из лодк")) {
            return new ParsedCommand(Action.LEAVE_BOAT, 0);
        }
        if (shortWords >= 1 && shortWords <= 3 && (containsWord(shortClean, "слезай")
                || containsWord(shortClean, "слезь")
                || containsWord(shortClean, "вылезай")
                || containsWord(shortClean, "вылезь")
                || containsWord(shortClean, "выпрыгивай"))) {
            return new ParsedCommand(Action.LEAVE_BOAT, 0);
        }
        if (containsAny(text,
                "садись в лодк", "сядь в лодк", "залезай в лодк", "залезь в лодк",
                "прыгай в лодк", "лезь в лодк", "в лодку")
                && !text.contains("?")) {
            return new ParsedCommand(Action.BOARD_BOAT, 0);
        }
        return null;
    }

    private static boolean containsGiveVerb(String text, String shortClean) {
        return containsWord(shortClean, "дай")
                || containsWord(shortClean, "дашь")
                || containsWord(shortClean, "отдай")
                || containsWord(shortClean, "скинь")
                || containsWord(shortClean, "подкинь")
                || containsWord(shortClean, "передай")
                || containsWord(shortClean, "поделись")
                || containsWord(shortClean, "выдай")
                || containsAny(text, "брось мне", "кинь мне", "выкинь мне", "перекинь мне");
    }

    public static String extractGiveItemKey(String rawText) {
        String text = normalize(rawText);
        if (containsAny(text, "факел")) return "TORCH";
        if (containsAny(text, "хлеб", "батон")) return "BREAD";
        if (containsAny(text, "кирк")) return "PICKAXE";
        if (containsAny(text, "топор")) return "AXE";
        if (containsAny(text, "меч")) return "SWORD";
        if (containsAny(text, "лопат")) return "SHOVEL";
        if (containsAny(text, "мотыг")) return "HOE";
        if (containsAny(text, "стрел")) return "ARROW";
        if (containsAny(text, "арбалет") || Pattern.compile("(?<![а-яa-z0-9_])лук(?:а|у|ом|е)?(?![а-яa-z0-9_])").matcher(text).find()) return "BOW";
        if (containsAny(text, "щит")) return "SHIELD";
        if (containsAny(text, "удочк")) return "FISHING_ROD";
        if (containsAny(text, "желез")) return "IRON";
        if (containsAny(text, "угол", "угля", "угл")) return "COAL";
        if (containsAny(text, "золот")) return "GOLD";
        if (containsAny(text, "алмаз", "брюлик")) return "DIAMOND";
        if (containsAny(text, "медн", "медь", "меди")) return "COPPER";
        if (containsAny(text, "изумруд")) return "EMERALD";
        if (containsAny(text, "редстоун")) return "REDSTONE";
        if (containsAny(text, "лазурит", "ляпис")) return "LAPIS";
        if (containsAny(text, "семен", "семян", "зерн")) return "SEEDS";
        if (containsAny(text, "пшениц")) return "WHEAT";
        if (containsAny(text, "морков")) return "CARROT";
        if (containsAny(text, "картош", "картоф")) return "POTATO";
        if (containsAny(text, "костн")) return "BONE_MEAL";
        if (containsAny(text, "палк", "палок")) return "STICK";
        if (containsAny(text, "доск", "досок")) return "PLANKS";
        if ((text.contains("дерев") && !text.contains("деревн")) || containsAny(text, "бревн", "бревен", "дров")) return "WOOD";
        if (containsAny(text, "камен", "камн", "булыж")) return "STONE";
        if (containsAny(text, "рыб")) return "FISH";
        if (containsAny(text, "шерст")) return "WOOL";
        if (containsAny(text, "кож")) return "LEATHER";
        if (containsAny(text, "земл")) return "DIRT";
        if (containsAny(text, "песок", "песка", "песк")) return "SAND";
        if (containsAny(text, "стекл")) return "GLASS";
        if (containsAny(text, "ведро вод")) return "WATER_BUCKET";
        if (containsAny(text, "еда", "еды", "еду", "пожрать", "жратв", "хавч", "перекус", "мяс", "стейк", "яблок")) return "FOOD";
        return null;
    }

    private static String extractChestItemQuery(String text, String shortClean) {
        if (!IN_CHEST_PATTERN.matcher(text).find() && !text.contains("в бочку")) {
            return null;
        }
        String s = shortClean
                .replaceAll("(?<![а-яa-z0-9_])(?:в\\s+этот\\s+сундук|в\\s+сундук|в\\s+эту\\s+бочку|в\\s+бочку|на\\s+склад|сюда)(?![а-яa-z0-9_])", " ")
                .replaceAll("(?<![а-яa-z0-9_])(?:убери|положи|сложи|клади|складывай|отнеси|неси|тащи|закинь|кинь|кидай|переложи|выложи|убирай|иди|разгрузи|выгрузи|сдай)(?![а-яa-z0-9_])", " ")
                .replaceAll("(?<![а-яa-z0-9_])(?:все|всё|вещи|ресурсы|лут|предмет|предметы|добычу|барахло|хлам|пожалуйста|плиз|пж|эти|этот|эту|это|свои|свой|свою|их|его|ее|её|нахуй|блять|уже|давай|просто|из\\s+рюкзака|из\\s+инвентаря)(?![а-яa-z0-9_])", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return s.isEmpty() ? null : s;
    }

    private static ParsedCommand parseDropItem(String text, String shortClean) {
        if (text.contains("?")) {
            return null;
        }
        if (containsAny(text,
                "мне", "в сундук", "в бочку", "в инвентарь", "в рюкзак", "в сумку",
                "жезл", "указк", "факел поставь", "поставь факел")) {
            return null;
        }
        boolean hasDropVerb = shortClean.matches("^(?:выкинь|выкини|выбрось|выброси)(?:\\s|$).*")
                || containsAny(text, " выкинь ", " выкини ", " выбрось ", " выброси ")
                || (containsAny(text, "сбрось", "скинь") && containsAny(text, "на землю"));
        if (!hasDropVerb) {
            return null;
        }
        int amount = extractAmount(text, 0);
        String itemQuery = shortClean
                .replaceAll("(?<![а-яa-z0-9_])(?:выкинь|выкини|выбрось|выброси|сбрось|скинь)(?![а-яa-z0-9_])", " ")
                .replaceAll("(?<![а-яa-z0-9_])(?:на\\s+землю|из\\s+рюкзака|из\\s+инвентаря|из\\s+сумки|с\\s+себя|пожалуйста|плиз|пж|эти|этот|эту|это|свои|свой|свою|их|нахуй|блять|уже|давай|просто|штук|штуки|шт)(?![а-яa-z0-9_])", " ")
                .replaceAll("\\b\\d+\\b", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (itemQuery.isEmpty() || itemQuery.equals("все") || itemQuery.equals("всё")) {
            return null;
        }
        return new ParsedCommand(Action.DROP_ITEM, amount, itemQuery, null);
    }

    private static ParsedCommand parseGiveItem(String text, String shortClean) {
        if (text.contains("?")) {
            return null;
        }
        if (!containsGiveVerb(text, shortClean)) {
            return null;
        }
        if (containsAny(text, "жезл", "указк", "свет", "пять", "подумать", "знать", "угадать", "шанс", "время", "покой")) {
            return null;
        }
        String key = extractGiveItemKey(text);
        if (key == null) {
            String rawItem = extractRawItemQueryAfterGiveVerb(shortClean);
            if (rawItem != null && !rawItem.isBlank() && GregItemLexicon.hasKnownItemWord(rawItem)) {
                int amount = extractAmount(text, 0);
                return new ParsedCommand(Action.GIVE_ITEM, amount, "CUSTOM", rawItem);
            }
            return null;
        }
        // Only treat explicit number/word count as amount; otherwise 0 (let Greg decide default count)
        int amount = extractAmount(text, 0);
        return new ParsedCommand(Action.GIVE_ITEM, amount, key, null);
    }

    private static String extractRawItemQueryAfterGiveVerb(String shortClean) {
        String s = shortClean.replaceAll("^(?:дай|дашь|отдай|скинь|подкинь|передай|поделись|выдай|брось мне|кинь мне|выкинь мне|перекинь мне)\\s+", "").trim();
        s = s.replaceAll("(?<![а-яa-z0-9_])(?:мне|пожалуйста|плиз|пж|штук|штуки|шт|стак|стака|стаков|полстака|пару|пара|немного|чуток|побольше)(?![а-яa-z0-9_])", " ")
                .replaceAll("\\b\\d+\\b", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return s.isEmpty() ? null : s;
    }

    private static ParsedCommand parseCheckInventory(String text) {
        if (containsAny(text, "глянь у себя", "что у себя")) {
            return null;
        }
        if (containsAny(text,
                "что у тебя в рюкзаке", "что в рюкзаке", "покажи рюкзак",
                "что в инвентаре", "что у тебя в инвентаре", "сколько места в рюкзаке")) {
            return new ParsedCommand(Action.CHECK_INVENTORY, 0, null, "BACKPACK");
        }
        if (containsAny(text,
                "что в сундуке", "что в сундуках", "что на складе", "проверь сундуки")
                && !containsAny(text, "для еды", "для руды", "для дерева")) {
            return new ParsedCommand(Action.CHECK_INVENTORY, 0, null, "CHEST");
        }
        Matcher mWhere = Pattern.compile(
                "(?:где\\s+(?:мои|мой|моя|мое|моё|лежит|лежат)|в\\s+каком\\s+сундуке(?:\\s+лежит|\\s+лежат)?)\\s+(.+?)[?!.,]*$"
        ).matcher(text);
        if (mWhere.find()) {
            String itemQuery = mWhere.group(1)
                    .replaceAll("(?<![а-яa-z0-9_])(?:у нас|у тебя|в рюкзаке|в сундуке|в сундуках|на складе|хранится|лежит|лежат)(?![а-яa-z0-9_])", " ")
                    .replaceAll("\\s+", " ")
                    .trim();
            if (!itemQuery.isEmpty() && !containsAny(itemQuery, "дом", "база", "метк", "точк", "мы", "ты", "он", "она", "лодк")) {
                if (extractGiveItemKey(itemQuery) != null || GregItemLexicon.hasKnownItemWord(itemQuery)) {
                    return new ParsedCommand(Action.CHECK_INVENTORY, 0, itemQuery, "CHEST");
                }
            }
        }
        Matcher m = Pattern.compile(
                "(?:сколько|есть(?:\\s+ли)?)\\s+(?:у\\s+нас|у\\s+тебя|в\\s+сундуках?|на\\s+складе)\\s+(.+?)[?!.,]*$"
        ).matcher(text);
        if (m.find()) {
            String itemQuery = m.group(1)
                    .replaceAll("(?<![а-яa-z0-9_])(?:в рюкзаке|в сундуке|в сундуках|осталось|лежит|хранится)(?![а-яa-z0-9_])", " ")
                    .replaceAll("\\s+", " ")
                    .trim();
            if (!itemQuery.isEmpty() && !containsAny(itemQuery, "хп", "здоров", "дом", "настроен", "проблем", "еще")) {
                if (extractGiveItemKey(itemQuery) != null || GregItemLexicon.hasKnownItemWord(itemQuery)) {
                    boolean chestFocus = containsAny(text, "в сундук", "на склад");
                    return new ParsedCommand(Action.CHECK_INVENTORY, 0, itemQuery, chestFocus ? "CHEST" : "ALL");
                }
            }
        }
        return null;
    }

    private static boolean parseCheckBase(String text) {
        return containsAny(text,
                "проверь базу", "как там база", "как там печк", "что в печк", "что в печах",
                "готова ли печк", "доплавила ли", "доплавилось", "созрели грядк",
                "как там грядк", "как там огород", "как там ферм", "созрел урожай");
    }

    private static boolean parseLookScreen(String text) {
        if (containsAny(text, "в руках", "в руке", "что я держу", "что у меня")) {
            return false;
        }
        return containsAny(text,
                "зацени дом", "зацени мой дом", "зацени постройк", "зацени базу", "зацени вид", "зацени интерьер",
                "оцени дом", "оцени мой дом", "оцени постройк", "оцени базу", "оцени вид",
                "как тебе дом", "как тебе мой дом", "как тебе постройк", "как тебе база", "как тебе вид",
                "посмотри на мой дом", "посмотри на дом", "посмотри на постройк", "посмотри на экран", "посмотри на вид",
                "глянь на экран", "глянь на дом", "глянь на мой дом", "глянь на постройк", "глянь какой вид",
                "что видишь перед собой", "видишь что передо мной", "посмотри вокруг себя", "что вокруг нас");
    }

    private static ParsedCommand parseMemoryFact(String text, String shortClean) {
        if (containsAny(text,
                "что ты помнишь", "что помнишь обо мне", "какие факты помнишь",
                "покажи память", "твой дневник", "что в памяти")) {
            return new ParsedCommand(Action.LIST_MEMORY, 0);
        }
        if (containsAny(text, "очисти память", "забудь все факты", "сотри память", "удали всю память")) {
            return new ParsedCommand(Action.FORGET_FACT, 0, "ALL", null);
        }
        Matcher mSave = Pattern.compile(
                "^(?:запомни|запиши|не\\s+забудь)(?:\\s+себе)?\\s+(?:что|то\\s+что)\\s+(.+)$"
        ).matcher(shortClean);
        if (mSave.find()) {
            String fact = mSave.group(1).trim();
            if (fact.length() > 90) fact = fact.substring(0, 90).trim();
            if (!fact.isEmpty()) {
                return new ParsedCommand(Action.REMEMBER_FACT, 0, fact, null);
            }
        }
        Matcher mForget = Pattern.compile(
                "^(?:забудь\\s+что|забудь\\s+про|удали\\s+из\\s+памяти|сотри\\s+из\\s+памяти)\\s+(.+)$"
        ).matcher(shortClean);
        if (mForget.find()) {
            String query = mForget.group(1).trim();
            if (!query.isEmpty()) {
                return new ParsedCommand(Action.FORGET_FACT, 0, query, null);
            }
        }
        return null;
    }

    private static ParsedCommand parseSaveWaypoint(String shortClean) {
        Matcher m = Pattern.compile(
                "^(?:запомни\\s+(?:это\\s+)?место\\s+как|сохрани\\s+(?:это\\s+)?место\\s+как|сохрани\\s+точку|поставь\\s+метку|запиши\\s+метку|запиши\\s+точку|назови\\s+это\\s+место)\\s+(.+)$"
        ).matcher(shortClean);
        if (!m.find()) {
            return null;
        }
        String name = m.group(1).trim();
        if (name.isEmpty()) return null;
        if (name.length() > 32) name = name.substring(0, 32).trim();
        if (name.equals("дом") || name.equals("база") || name.equals("домом") || name.equals("базой")) {
            return new ParsedCommand(Action.SET_HOME, 0);
        }
        return new ParsedCommand(Action.SAVE_WAYPOINT, 0, name, null);
    }

    private static ParsedCommand parseListWaypoints(String text, String shortClean) {
        if (containsAny(text, "какие метки", "список меток", "мои метки", "покажи метки",
                "все метки", "какие точки", "список точек")) {
            return new ParsedCommand(Action.LIST_WAYPOINTS, 0, null, null);
        }
        Matcher m = Pattern.compile("^(?:где\\s+метка|где\\s+точка)\\s+(.+)$").matcher(shortClean);
        if (m.find()) {
            String name = m.group(1).trim();
            if (!name.isEmpty()) {
                return new ParsedCommand(Action.LIST_WAYPOINTS, 0, name, null);
            }
        }
        return null;
    }

    private static ParsedCommand parseGoWaypoint(String text, String shortClean) {
        if (text.contains("?")) return null;
        Matcher m = Pattern.compile(
                "^(?:пошли\\s+к|пойдем\\s+к|иди\\s+к|веди\\s+к|отведи\\s+к|иди\\s+на\\s+метку|пошли\\s+на\\s+метку|к\\s+метке|на\\s+точку)\\s+(.+)$"
        ).matcher(shortClean);
        if (!m.find()) {
            return null;
        }
        String name = m.group(1).trim();
        if (name.isEmpty() || name.equals("мне") || name.equals("дому") || name.equals("базе")
                || name.equals("себе") || name.equals("тебе") || name.equals("ней") || name.equals("нему")
                || name.equals("лодке") || name.equals("верстаку") || name.equals("печке")
                || name.equals("алмазам") || name.equals("железу") || name.equals("золоту")
                || name.equals("редстоуну") || name.equals("лазуриту") || name.equals("углю")) {
            return null;
        }
        return new ParsedCommand(Action.GO_WAYPOINT, 0, name, null);
    }

    private static ParsedCommand parseReminder(String text) {
        Matcher m1 = Pattern.compile(
                "(?:напомни|поставь\\s+таймер|таймер)(?:\\s+мне)?\\s+(?:через|на)\\s+(\\d+)\\s*(минут[ауы]?|мин|секунд[ауы]?|сек)\\s*(.*)$"
        ).matcher(text);
        if (m1.find()) {
            return buildReminderCmd(m1.group(1), m1.group(2), m1.group(3));
        }
        Matcher m2 = Pattern.compile(
                "через\\s+(\\d+)\\s*(минут[ауы]?|мин|секунд[ауы]?|сек)\\s+(?:напомни|скажи)(?:\\s+мне)?\\s*(.*)$"
        ).matcher(text);
        if (m2.find()) {
            return buildReminderCmd(m2.group(1), m2.group(2), m2.group(3));
        }
        return null;
    }

    private static ParsedCommand buildReminderCmd(String numStr, String unit, String rawText) {
        try {
            int n = Integer.parseInt(numStr);
            int seconds = unit.startsWith("мин") ? n * 60 : n;
            seconds = Math.max(5, Math.min(3600, seconds));
            String note = rawText == null ? "" : rawText.replaceAll("[?!.,]+$", "").trim();
            if (note.isEmpty()) note = "время вышло";
            if (note.length() > 100) note = note.substring(0, 100).trim();
            return new ParsedCommand(Action.SET_REMINDER, seconds, note, null);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static boolean parseCollectDrops(String text) {
        if (text.contains("?")) return false;
        return containsAny(text,
                "собери все с земли", "подбери все с земли", "забери все с земли",
                "собери весь лут", "подбери весь лут", "забери весь лут",
                "собери лут вокруг", "подбери лут вокруг",
                "собери все тут", "подбери все тут",
                "собери все рядом", "подбери все рядом",
                "собери дроп", "подбери дроп",
                "собери все предметы", "подбери все предметы",
                "убери лут с земли");
    }

    private static boolean parseInspectTrades(String text) {
        return containsAny(text,
                "что он продает", "что продает", "что у него в торгах",
                "какие торги", "норм торги", "нормальные торги", "нормально торги",
                "посмотри торги", "глянь торги", "что житель продает",
                "что торговец продает", "стоит торговаться", "почем продает",
                "что в продаже");
    }

    private static boolean parseInspectLooked(String text) {
        if (containsAny(text, "биом", "ты кто", "кто ты", "кто круче", "кто лучше", "кто сильнее", "кто главный", "кто босс")) {
            return false;
        }
        return containsAny(text,
                "что это за", "что это такое", "кто это", "что за моб", "что за блок",
                "что за штука", "что за хрень", "что за фигня", "что за предмет",
                "сколько у него хп", "из какого мода", "из какого это мода",
                "посмотри на этого моба", "посмотри на этот блок", "на что я смотрю");
    }

    private static boolean parseInspectHand(String text) {
        if (containsAny(text,
                "глянь у себя", "посмотри у себя", "что у себя", "покажи что есть")) {
            return false;
        }
        return containsAny(text,
                "смотри что есть", "смотри что у меня", "смотри что я держу", "смотри что в руках",
                "смотри что в руке", "смотри в руку", "смотри в руки", "смотри что нашел",
                "смотри что скрафт", "смотри что выбил", "смотри что добыл",
                "смотри какая", "смотри какой", "смотри какое", "смотри какие",
                "посмотри что у меня", "посмотри что в руках", "посмотри что в руке",
                "посмотри что есть", "посмотри на это", "посмотри что я держу",
                "глянь что у меня", "глянь что есть", "глянь в руку", "глянь в руки",
                "глянь что в руках", "глянь на это", "глянь что я держу",
                "что у меня в руках", "что у меня в руке", "что я держу",
                "угадай что в руках", "как тебе это", "оцени предмет", "оцени что в руках",
                "видишь что у меня", "видишь что в руках", "видишь что я держу");
    }

    private static ParsedCommand parseUnequipItem(String text, String shortClean) {
        if (text.contains("?")) {
            return null;
        }
        if (containsAny(text,
                "сними с меня", "убери у меня", "убери этот блок", "убери блок",
                "убери стену", "убирай сюда", "убери в сундук", "сложи в сундук",
                "положи в сундук", "переложи в сундук")) {
            return null;
        }

        if (containsWord(shortClean, "разуйся") || containsAny(text, "разуйся")) {
            return new ParsedCommand(Action.UNEQUIP_ITEM, 0, "ботинки", "FEET");
        }
        if (containsWord(shortClean, "разденься") || containsAny(text, "разденься")) {
            return new ParsedCommand(Action.UNEQUIP_ITEM, 0, "броня", "ARMOR_ALL");
        }

        boolean hasTakeOffVerb = shortClean.matches("^(?:сними|снять|сбрось|скинь\\s+с\\s+себя)(?:\\s|$).*")
                || containsAny(text, " сними ", " снять ");
        boolean toInventoryTarget = containsAny(text,
                "в инвентарь", "в рюкзак", "в сумку", "к себе в рюкзак", "к себе в инвентарь");
        boolean hasPutAwayVerb = toInventoryTarget && containsAny(text,
                "убери", "сложи", "положи", "переложи", "закинь", "кинь", "спрячь");
        boolean hasHideVerb = shortClean.matches("^спрячь\\s+.+") && !containsAny(text, "спрячься");
        boolean fromHands = containsAny(text,
                "убери из рук", "убери из руки", "убери оружие", "убери инструмент", "спрячь оружие")
                || Pattern.compile("^убери\\s+.+\\s+из\\s+(?:левую\\s+|левой\\s+|вторую\\s+|второй\\s+|правую\\s+|правой\\s+)?рук[и]?$").matcher(shortClean).find();

        if (!hasTakeOffVerb && !hasPutAwayVerb && !hasHideVerb && !fromHands) {
            return null;
        }

        String query = shortClean
                .replaceAll("(?<![а-яa-z0-9_])(?:сними|снять|сбрось|скинь|убери|сложи|положи|переложи|закинь|кинь|спрячь)(?![а-яa-z0-9_])", " ")
                .replaceAll("(?<![а-яa-z0-9_])(?:к\\s+себе\\s+в\\s+рюкзак|к\\s+себе\\s+в\\s+инвентарь|в\\s+инвентарь|в\\s+рюкзак|в\\s+сумку|из\\s+левой\\s+руки|из\\s+второй\\s+руки|из\\s+правой\\s+руки|из\\s+рук|из\\s+руки|с\\s+себя|со\\s+своей\\s+головы|с\\s+ног|со\\s+спины)(?![а-яa-z0-9_])", " ")
                .replaceAll("(?<![а-яa-z0-9_])(?:пожалуйста|плиз|пж|свои|свой|свою|свое|своё|эти|этот|эту|это|их|его|ее|её|нахуй|блять|уже|давай|лучше|просто|а|ну|и)(?![а-яa-z0-9_])", " ")
                .replaceAll("\\s+", " ")
                .trim();

        boolean offhandMention = containsAny(text, "левую", "левой", "вторую", "второй", "оффхенд");
        String slotHint = detectUnequipSlotHint(query, offhandMention, hasTakeOffVerb, fromHands);
        return new ParsedCommand(Action.UNEQUIP_ITEM, 0, query, slotHint);
    }

    private static String detectUnequipSlotHint(String query, boolean offhandMention, boolean hasTakeOffVerb, boolean fromHands) {
        String q = query == null ? "" : query.toLowerCase(Locale.ROOT);
        if (containsAny(q, "ботин", "сапог", "обув", "кроссов", "тапк")) return "FEET";
        if (containsAny(q, "шлем", "шапк", "каск")) return "HEAD";
        if (containsAny(q, "нагруд", "кирас", "броник", "куртк", "рубах", "элитр", "крыл")) return "CHEST";
        if (containsAny(q, "понож", "штан", "леггинс", "брюк")) return "LEGS";
        if (containsAny(q, "брон")) return "ARMOR_ALL";
        if (hasTakeOffVerb && (q.equals("все") || q.equals("всё") || q.equals("вещи") || q.equals("шмот"))) return "ALL";
        if (offhandMention || containsAny(q, "щит")) return "OFFHAND";
        if (q.isEmpty() && fromHands) return offhandMention ? "OFFHAND" : "MAINHAND";
        return "AUTO";
    }

    private static ParsedCommand parseEquipItem(String text, String shortClean) {
        if (text.contains("?")) {
            return null;
        }
        if (containsAny(text,
                "на возьми", "на, возьми", "на держи", "на, держи",
                "с земли", "что я выкинул", "что я скинул",
                "возьми себя", "возьми на заметку", "возьми в долг",
                "надень на меня", "одень на меня",
                "принеси в руки", "отдай в руки", "неси в руки", "скинь в руки")) {
            return null;
        }

        boolean mentionsHand = containsAny(text,
                "в руки", "в руку", "в правую руку", "в левую руку",
                "во вторую руку", "в левую", "в оффхенд", "в основную руку");
        boolean hasHoldVerb = containsAny(text, "возьми", "бери", "подержи");
        boolean hasExplicitEquipVerb = shortClean.matches("^(?:достань|экипируй|вооружись|надень|одень|переключись на|переключи на|смени на)\\s+.+")
                || containsAny(text, " достань ", " экипируй ", " вооружись ", " надень ", " одень ",
                " переключись на ", " переключи на ");

        if (!((hasHoldVerb && mentionsHand) || hasExplicitEquipVerb)) {
            return null;
        }

        String slotHint;
        if (containsAny(text, "в левую руку", "в левую", "во вторую руку", "в оффхенд")) {
            slotHint = "OFFHAND";
        } else if (containsAny(text, "в правую руку", "в правую", "в основную руку", "в руки", "в руку")) {
            slotHint = "MAINHAND";
        } else if (containsAny(text, "надень", "одень")) {
            slotHint = "ARMOR";
        } else {
            slotHint = "AUTO";
        }

        String itemQuery = shortClean
                .replaceAll("(?<![а-яa-z0-9_])(?:возьми|бери|подержи|достань|экипируй|вооружись|надень|одень|переключись|переключи|смени|на)(?![а-яa-z0-9_])", " ")
                .replaceAll("(?<![а-яa-z0-9_])(?:в\\s+левую\\s+руку|во\\s+вторую\\s+руку|в\\s+правую\\s+руку|в\\s+основную\\s+руку|в\\s+левую|в\\s+правую|в\\s+оффхенд|в\\s+руки|в\\s+руку|на\\s+себя|из\\s+рюкзака|из\\s+инвентаря|из\\s+сумки)(?![а-яa-z0-9_])", " ")
                .replaceAll("(?<![а-яa-z0-9_])(?:пожалуйста|плиз|пж|себе|у\\s+себя|свой|свою|свое|своё|свои|быстро|давай|лучше|уже|просто|хотя\\s+бы|а|ну|и)(?![а-яa-z0-9_])", " ")
                .replaceAll("\\s+", " ")
                .trim();

        if (itemQuery.isEmpty()
                || itemQuery.equals("себя")
                || itemQuery.equals("это")
                || itemQuery.equals("все")
                || itemQuery.equals("всё")) {
            return null;
        }
        return new ParsedCommand(Action.EQUIP_ITEM, 0, itemQuery, slotHint);
    }

    private static ParsedCommand parsePickupItem(String text, String shortClean, int shortWords) {
        if (text.contains("?")) {
            return null;
        }
        if (containsAny(text, "возьми себя", "возьми на заметку", "возьми в долг", "держи себя", "держи себе", "оставь себе")) {
            return null;
        }
        boolean explicitHandover = containsAny(text,
                "на возьми", "на, возьми", "на держи", "на, держи", "на подбери", "на, подбери",
                "я тебе кинул", "я тебе скинул", "я тебе бросил", "я тебе выкинул",
                "подбери с земли", "возьми с земли", "забери с земли", "подними с земли",
                "подбери что я выкинул", "возьми что я скинул", "подбери это", "возьми это", "забери это");
        boolean startsWithPickupVerb = shortClean.matches("^(?:подбери|подними|забери|возьми)(?:\\s|$).*");
        if (!explicitHandover && !startsWithPickupVerb) {
            return null;
        }
        // Keep bare "возьми" / "забери" / "подбери" / "подними" <= 3 words as generic pickup
        if (!explicitHandover && shortWords > 6) {
            return null;
        }
        String query = shortClean
                .replaceAll("^(?:на\\s+)?(?:возьми|держи|подбери|подними|забери)\\s*", "")
                .replaceAll("^(?:я\\s+тебе\\s+(?:кинул|скинул|бросил|выкинул))\\s*", "")
                .replaceAll("(?<![а-яa-z0-9_])(?:с земли|что я выкинул|что я скинул|пожалуйста|плиз|пж|это|этот|эту|эти|вот|вон|тут|там|здесь|рядом|вещь|вещи|предмет|лут|штуку|все|всё|тебе|себе)(?![а-яa-z0-9_])", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return new ParsedCommand(Action.PRONOUN_PICKUP, 0, query.isEmpty() ? null : query, null);
    }

    private static ParsedCommand parseNegation(String text) {
        // Выключение авто-факелов проверяем ДО общих отмен и STAY («хватит факелов» != STAY)
        if (containsAny(text,
                "не ставь факел", "хватит факел", "перестань ставить факел",
                "выключи факел", "убери факел", "без факел",
                "выключи автофакел", "не освещай")) {
            return new ParsedCommand(Action.TORCHES_OFF, 0);
        }
        if (containsAny(text,
                "не жарь", "не плавь", "хватит жарить", "хватит плавить", "перестань жарить", "перестань плавить")) {
            return new ParsedCommand(Action.CHAT_NEGATION, 0, "smelt", null);
        }
        if (containsAny(text,
                "не строй", "хватит строить", "перестань строить", "не ровняй", "хватит ровнять")) {
            return new ParsedCommand(Action.CHAT_NEGATION, 0, "build", null);
        }
        if (containsAny(text,
                "не ферм", "хватит ферм", "не сажай", "хватит сажать", "перестань сажать",
                "не сей", "хватит сеять", "не паши", "не собирай урожай", "хватит урожа",
                "заканчивай с ферм")) {
            return new ParsedCommand(Action.CHAT_NEGATION, 0, "farm", null);
        }
        if (containsAny(text,
                "не копай", "хватит копать", "перестань копать", "не добывай", "хватит руды",
                "не рой", "хватит рыть", "перестань рыть", "не бури",
                "вылезай из шахт", "заканчивай с шахт", "хватит шахт")) {
            return new ParsedCommand(Action.CHAT_NEGATION, 0, "mine", null);
        }
        if (containsAny(text,
                "не охот", "хватит охот", "перестань охот",
                "не бей животн", "не трогай коров", "не трогай животн",
                "хватит еды", "хватит мяса")) {
            return new ParsedCommand(Action.CHAT_NEGATION, 0, "hunt", null);
        }
        if (containsAny(text, "не руби", "не пили", "не вали", "не надо рубить", "хватит рубить", "перестань рубить")) {
            return new ParsedCommand(Action.CHAT_NEGATION, 0, "chop", null);
        }
        if (containsAny(text, "не рыбач", "не лови", "не надо рыбач", "хватит рыбач", "перестань рыбач", "хватит ловить")) {
            return new ParsedCommand(Action.CHAT_NEGATION, 0, "fish", null);
        }
        if (containsAny(text, "не иди", "не ходи", "не беги", "перестань идти", "не тащись", "не следуй")) {
            return new ParsedCommand(Action.CHAT_NEGATION, 0, "follow", null);
        }
        if (containsAny(text, "не бей", "не атакуй", "не трогай", "не охраняй", "перестань бить", "хватит бить")) {
            return new ParsedCommand(Action.CHAT_NEGATION, 0, "guard", null);
        }
        if (containsAny(text, "не тащи", "не носи", "не надо тащить")) {
            return new ParsedCommand(Action.CHAT_NEGATION, 0, "generic", null);
        }
        return null;
    }

    private static ParsedCommand parseBreakLooked(String text) {
        if (containsAny(text,
                "на которую смотрю", "на который смотрю", "на что смотрю", "куда смотрю",
                "убери это", "сломай это", "снеси это", "сруби это", "разбей это",
                "убери блок", "сломай блок", "снеси блок", "сруби блок", "разбей блок",
                "убери этот блок", "сломай этот блок", "снеси этот блок", "сруби этот блок",
                "убери доск", "сломай доск", "сруби доск", "снеси доск", "оставшуюся доск", "оставшийся блок",
                "доска сверху", "блок сверху", "сверху остал", "вверху остал", "в воздухе остал",
                "висит блок", "висит доск", "забыл убрать", "забыл срубить", "забыл сломать",
                "остался блок", "осталась доск", "лишний блок", "лишняя доск")) {
            boolean overhead = containsAny(text,
                    "сверху", "вверху", "в воздухе", "висит", "остал", "забыл убрать", "забыл срубить", "забыл сломать", "доск");
            return new ParsedCommand(Action.BREAK_LOOKED, 0, overhead ? "OVERHEAD" : "LOOK", null);
        }
        return null;
    }

    public static String extractCropFilter(String rawText) {
        String text = normalize(rawText);
        if (containsAny(text, "нарост")) return "NETHER_WART";
        if (containsAny(text, "пшениц", "зерн")) return "WHEAT";
        if (containsAny(text, "морков")) return "CARROT";
        if (containsAny(text, "картош", "картоф")) return "POTATO";
        if (containsAny(text, "свекл", "бурак")) return "BEETROOT";
        return "ANY";
    }

    private static ParsedCommand parseFarm(String text) {
        boolean direct = containsAny(text,
                "ферм", "огород", "грядк", "урожа", "засей", "посей", "пересад",
                "вспаш", "вскопай гряд", "вскопай огород", "удобр", "костной мук",
                "посади пшениц", "посади морков", "посади картош", "посади свекл", "посади семен",
                "собери пшениц", "собери морков", "собери картош", "собери свекл",
                "собери тростник", "собери тыкв", "собери арбуз", "собери нарост");
        String crop = extractCropFilter(text);
        boolean verbWithCrop = (!"ANY".equals(crop) || containsAny(text, "тростник", "тыкв", "арбуз", "семен"))
                && containsAny(text, "посади", "собери", "сними", "убери", "высади");
        boolean fieldAction = text.matches(".*(?<![а-яa-z0-9_])пол(?:е|ем|я)(?![а-яa-z0-9_]).*")
                && containsAny(text, "засей", "посей", "собери", "убери", "вспаш", "обработ");
        if (!direct && !verbWithCrop && !fieldAction) {
            return null;
        }
        int amount = extractAmount(text, 0);
        return new ParsedCommand(Action.FARM, amount, crop, null);
    }

    private static final Pattern ALL_WORD_PATTERN = Pattern.compile("(?<![а-яa-z0-9_])(?:все|всё)(?![а-яa-z0-9_])");
    private static final Pattern BUILD_MATERIAL_PATTERN = Pattern.compile("(?<![а-яa-z0-9_])из\\s+([а-яa-z0-9_]+(?:\\s+[а-яa-z0-9_]+)?)");

    private static ParsedCommand parseTakeFromContainer(String text, String shortClean) {
        if (text.contains("?")) {
            return null;
        }
        boolean fromFurnace = containsAny(text, "из печ", "из печк", "из плавильн", "из коптильн");
        boolean fromChest = containsAny(text, "из сундук", "из бочк", "со склад", "из ящик");
        if (!fromFurnace && !fromChest) {
            return null;
        }
        boolean hasTakeVerb = fromFurnace
                ? containsAny(text, "забер", "забр", "возьм", "взят", "достан", "вытащ", "выгруз", "сним", "бери", "принес")
                : containsAny(text, "забер", "забр", "возьм", "взят", "достан", "вытащ", "принес", "бери", "выгруз");
        if (!hasTakeVerb) {
            return null;
        }

        int amount = extractAmount(text, 0);
        if (amount <= 0 && ALL_WORD_PATTERN.matcher(text).find()) {
            amount = 512;
        }

        String itemQuery = shortClean
                .replaceAll("\\b\\d+\\b", " ")
                .replaceAll("(?<![а-яa-z0-9_])(?:из\\s+печки|из\\s+печи|из\\s+печек|из\\s+печей|из\\s+плавильни|из\\s+коптильни|из\\s+сундука|из\\s+сундуков|из\\s+бочки|из\\s+бочек|со\\s+склада|из\\s+ящика)(?![а-яa-z0-9_])", " ")
                .replaceAll("(?<![а-яa-z0-9_])(?:забери|забрать|забирай|возьми|взять|бери|достань|достать|вытащи|вытащить|выгрузи|выгрузить|сними|снять|принеси|принести|все|всё|вещи|ресурсы|лут|предметы|готовое|готовую|готовый|штук|штуки|штуку|шт|пожалуйста|плиз|пж|грег|мне|там|тут|себе|обратно|давай|уже|просто|и|а|ну)(?![а-яa-z0-9_])", " ")
                .replaceAll("\\s+", " ")
                .trim();

        String normalizedItem = itemQuery.isEmpty() ? null : itemQuery;
        return new ParsedCommand(fromFurnace ? Action.TAKE_FROM_FURNACE : Action.TAKE_FROM_CHEST, amount, normalizedItem, null);
    }

    private static String extractBuildMaterial(String text) {
        Matcher m = BUILD_MATERIAL_PATTERN.matcher(text);
        if (!m.find()) {
            return null;
        }
        String raw = m.group(1).trim();
        raw = raw.replaceAll("(?<![а-яa-z0-9_])(?:и|а|но|потом|затем|радиус[а-я]*|высот[а-я]*|размер[а-я]*|блок[а-я]*|пожалуйста|плиз|пж|сделай|построй|тут|здесь|вокруг|зону|участок|мне)(?![а-яa-z0-9_]).*", "")
                .replaceAll("\\s+", " ")
                .trim();
        if (raw.isEmpty() || raw.matches("\\d+")) {
            return null;
        }
        return raw;
    }

    private static ParsedCommand parseBuildArea(String text) {
        if (containsAny(text,
                "построй стен", "сделай стен", "обнеси стен",
                "построй забор", "сделай забор", "обнеси забор",
                "построй коробк", "сделай коробк", "стены вокруг")) {
            boolean fence = text.contains("забор");
            int h = extractAmount(text, fence ? 1 : 3);
            h = Math.max(1, Math.min(6, h));
            String material = fence ? "FENCE" : extractBuildMaterial(text);
            return new ParsedCommand(Action.BUILD_AREA, h, "WALLS", material != null ? material : "SOLID");
        }
        if (containsAny(text,
                "сделай пол", "построй пол", "замости",
                "сделай платформ", "построй платформ", "выложи пол",
                "сделай площадк", "построй площадк")) {
            int radius = extractAmount(text, 0);
            String material = extractBuildMaterial(text);
            return new ParsedCommand(Action.BUILD_AREA, radius, "FLOOR", material);
        }
        if (containsAny(text,
                "выровняй", "разровняй", "выравнивай",
                "расчисти площадк", "расчисти зон", "расчисти участ",
                "расчисти тут", "расчисти территор", "убери все тут", "сровняй",
                "сноси вс", "снеси вс", "ломай вс", "сломай вс", "разбери вс", "убери вс",
                "снеси стен", "сноси стен", "сломай стен", "разбери стен",
                "снеси постройк", "сноси постройк", "разбери постройк", "разбирай постройк",
                "снеси забор", "сноси забор", "разбери забор",
                "снеси коробк", "сноси коробк", "разбери коробк",
                "очисти зон", "очисти участ", "сравни с земл")) {
            int radius = extractAmount(text, 0);
            return new ParsedCommand(Action.BUILD_AREA, radius, "FLATTEN", null);
        }
        boolean hasDemolishVerb = containsAny(text, "сноси", "снеси", "разбери", "разбирай", "ломай", "сломай");
        boolean hasDemolishScope = containsAny(text, "стен", "постройк", "забор", "коробк", "зон", "участ")
                || Pattern.compile("(?<![а-яa-z0-9_])(?:все|всё)(?![а-яa-z0-9_])").matcher(text).find();
        if (hasDemolishVerb && hasDemolishScope) {
            int radius = extractAmount(text, 0);
            return new ParsedCommand(Action.BUILD_AREA, radius, "FLATTEN", null);
        }
        return null;
    }

    private static ParsedCommand parseHuntFood(String text) {
        boolean hasHuntWord = Pattern.compile("(?<![а-яa-z0-9_])(?:охот[ауеы]?|охоться|поохот[а-я]*|охотник[а-я]*)(?![а-яa-z0-9_])").matcher(text).find()
                || containsAny(text, "на охоту", "завали коров", "зарежь", "набей мяс", "набей коров", "набей свин", "набей овец");
        boolean hasFoodTarget = containsAny(text,
                "мяс", "говядин", "свинин", "баранин", "курятин",
                "стейк", "хавчик", "провизи", "жратв", "ягод",
                "коров", "свинь", "свиней", "овец", "овц", "куриц", "кролик")
                || Pattern.compile("(?<![а-яa-z0-9_])(?:еда|еды|еду|едой|еде|кур|куры|курочк[а-я]*)(?![а-яa-z0-9_])").matcher(text).find();
        boolean hasAcquireVerb = containsAny(text,
                "добы", "добуд", "надобы", "надыба", "раздоб", "достан", "достать",
                "принес", "натаска", "собери", "насобира", "найди", "ищи", "поищи",
                "нафарм", "пофарм", "фарм", "набей", "побей", "убей", "завали",
                "сгоняй за", "сходи за", "нужна", "нужно", "нужны", "надо",
                "не хватает", "кончил", "закончил", "мало",
                "помоги с", "займись", "пора за", "го за", "давай за", "погнали за", "пошли за");
        if (hasHuntWord || (hasFoodTarget && (hasAcquireVerb || text.contains("хочу мяс")))) {
            int amount = extractAmount(text, 10);
            return new ParsedCommand(Action.HUNT_FOOD, amount);
        }
        return null;
    }

    private static ParsedCommand parseMineOre(String text) {
        boolean hasDigVerb = containsAny(text,
                "копа", "накопа", "покопа", "прокопа", "выкопа", "раскопа", "копни",
                "пороем", "пророй", "зарой",
                "бури", "пробури", "долби", "пробей",
                "добы", "добуд", "надыба", "раздоб",
                "киркой", "помашем кирк", "помаши кирк")
                || Pattern.compile("(?<![а-яa-z0-9_])(?:рой|роем|ройте|рыть|порыть|прорыть)(?![а-яa-z0-9_])").matcher(text).find();
        boolean hasNeedIntent = containsAny(text,
                "нужн", "нужен", "нужна", "нужно", "надо", "не хватает",
                "кончил", "закончил", "мало", "хочу", "не помеша",
                "помоги с", "займись", "пора за", "го за", "давай за",
                "погнали за", "пошли за", "найди", "ищи", "поищи", "отыщи",
                "собери", "принеси", "сгоняй за", "сходи за",
                "достан", "достать", "натаска", "фарм", "пофарм", "нафарм");
        boolean hasDirectShaft = containsAny(text,
                "шахт", "туннел", "тоннел", "штрек", "рудник", "шахтер", "забой");
        boolean hasPassageWord = containsAny(text,
                "проход", "коридор", "в стену", "сквозь стен");
        boolean hasStairDownCue = containsAny(text,
                "вниз", "вглубь", "глубже", "под земл", "подзем",
                "лестниц", "спуска", "спустись", "до бедрок", "на глубин",
                "на минус", "заройся",
                "к алмаз", "до алмаз", "до желез", "до золот", "до редстоун", "до лазурит");
        boolean hasGenericOreWord = containsAny(text,
                "ресурс", "ресов", "минерал", "ископаем", "жилу", "жилы")
                || Pattern.compile("(?<![а-яa-z0-9_])(?:руда|руду|руды|рудой|руде|руд|ресы|ресами)(?![а-яa-z0-9_])").matcher(text).find();
        boolean mentionsCraftedOrMob = containsAny(text,
                "меч", "брон", "кирк", "топор", "лопат", "мотыг", "щит", "голем",
                "яблок", "морков", "двер", "люк", "решетк", "нагрудник", "шлем", "понож", "ботинк");

        String oreFilter = detectOreFilter(text, hasDigVerb || hasDirectShaft, mentionsCraftedOrMob, hasNeedIntent);

        boolean triggerPassage = hasPassageWord && containsAny(text,
                "делай", "сделай", "тяни", "пролож", "давай", "погнали", "пошли", "вперед", "прямо");
        boolean triggerStairs = hasStairDownCue && (oreFilter != null || hasGenericOreWord
                || containsAny(text, "делай", "сделай", "давай", "погнали", "пошли",
                        "лезь", "залезай", "спустись", "спускаемся", "пора"));
        boolean triggerNeed = (oreFilter != null || hasGenericOreWord) && hasNeedIntent && !mentionsCraftedOrMob;

        if (hasDirectShaft || hasDigVerb || triggerPassage || triggerStairs || triggerNeed) {
            String mineStyle;
            if (hasStairDownCue) {
                mineStyle = "STAIR_DOWN";
            } else if (containsAny(text,
                    "туннел", "тоннел", "штрек", "проход", "коридор",
                    "прокопа", "пробей", "пророй", "в стену", "сквозь стен",
                    "бури", "пробури", "вперед", "прямо")) {
                mineStyle = "TUNNEL";
            } else {
                mineStyle = "AUTO";
            }
            int amount = extractAmount(text, 16);
            return new ParsedCommand(Action.MINE_ORE, amount, oreFilter == null ? "ANY" : oreFilter, mineStyle);
        }
        return null;
    }

    private static String detectOreFilter(String text, boolean hasMineVerb, boolean mentionsCraftedOrMob, boolean hasNeedIntent) {
        if (containsAny(text, "алмаз", "брюлик", "даймонд")) return "DIAMOND";
        if (containsAny(text, "изумруд", "эмеральд")) return "EMERALD";
        if (containsAny(text, "желез")) return "IRON";
        if (containsAny(text, "золот")) return "GOLD";
        if (containsAny(text, "медь", "меди", "медн", "медяк")) return "COPPER";
        if (containsAny(text, "редстоун")
                || (containsAny(text, "красн") && containsAny(text, "руд", "пыл", "камен"))) {
            return "REDSTONE";
        }
        if (containsAny(text, "лазурит", "ляпис")) return "LAPIS";
        if (containsAny(text, "уголь", "угля", "уголек", "уголька", "угольком")
                || (hasMineVerb && text.contains("угол") && !text.contains("угол дом"))) {
            return "COAL";
        }
        if (!mentionsCraftedOrMob && (hasMineVerb || hasNeedIntent)) {
            if (containsAny(text, "сланец", "сланца", "сланцем", "дипслейт")) return "DEEPSLATE";
            if (containsAny(text, "грави")) return "GRAVEL";
            if (containsAny(text, "глин")) return "CLAY";
            if (containsAny(text, "песок", "песк", "песоч")) return "SAND";
            if (containsAny(text, "булыж", "камен", "камн") && !text.contains("красн")) return "STONE";
            boolean earthPrep = containsAny(text, "под земл", "с земл", "на земл", "по земл", "до земл", "в земл");
            if (!earthPrep && containsAny(text, "земл", "дерн", "дёрн", "гряз")) return "DIRT";
        }
        return null;
    }

    private static ParsedCommand parseOrChoice(String text) {
        String cleaned = stripGregName(text)
                .replace("?", "")
                .replace("!", "")
                .replace(".", "")
                .replace(",", " ")
                .replaceAll("\\s+", " ")
                .trim();

        int idx = cleaned.indexOf(" или ");
        if (idx <= 0) {
            return null;
        }

        String left = stripChoiceIntros(cleaned.substring(0, idx).trim());
        String right = cleaned.substring(idx + " или ".length()).trim();

        if (left.isEmpty() || right.isEmpty()) {
            return null;
        }
        int leftWords = left.split("\\s+").length;
        int rightWords = right.split("\\s+").length;
        if (leftWords > 5 || rightWords > 5) {
            return null;
        }
        return new ParsedCommand(Action.CHAT_OR_CHOICE, 0, left, right);
    }

    private static String stripChoiceIntros(String s) {
        String[] intros = {
                "что лучше ", "что выбрать ", "выбери ", "как думаешь ",
                "куда лучше ", "куда пойдем ", "куда ", "скажи ", "подскажи ",
                "лучше ", "нам лучше ", "мне лучше ", "стоит ли "
        };
        String res = s;
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String intro : intros) {
                if (res.startsWith(intro)) {
                    res = res.substring(intro.length()).trim();
                    changed = true;
                }
            }
        }
        return res;
    }

    private static ParsedCommand parsePlayerState(String text) {
        if (containsAny(text, "я устал", "я заебался", "я выдохся")) {
            return new ParsedCommand(Action.CHAT_PLAYER_STATE, 0, "tired", null);
        }
        if (containsAny(text, "я потерялся", "я заблудился")) {
            return new ParsedCommand(Action.CHAT_PLAYER_STATE, 0, "lost", null);
        }
        if (containsAny(text, "я боюсь", "мне страшно")) {
            return new ParsedCommand(Action.CHAT_PLAYER_STATE, 0, "scared", null);
        }
        if (containsAny(text, "я гений", "я умный")) {
            return new ParsedCommand(Action.CHAT_PLAYER_STATE, 0, "genius", null);
        }
        if (containsAny(text, "я богат", "я миллионер")) {
            return new ParsedCommand(Action.CHAT_PLAYER_STATE, 0, "rich", null);
        }
        if (containsAny(text, "я голодн", "я хочу есть", "я хочу жрать")) {
            return new ParsedCommand(Action.CHAT_PLAYER_STATE, 0, "hungry", null);
        }
        if (containsAny(text, "я застрял")) {
            return new ParsedCommand(Action.CHAT_PLAYER_STATE, 0, "stuck", null);
        }
        if (containsAny(text, "я сдохну", "я умру", "я умер", "мне пизда", "я щас сдохну")) {
            return new ParsedCommand(Action.CHAT_PLAYER_STATE, 0, "dying", null);
        }
        return null;
    }

    public static FollowUp parseFollowUp(String rawText) {
        String text = normalize(rawText);
        if (text.isEmpty() || text.length() > 45) {
            return FollowUp.NONE;
        }
        String cleaned = text.replaceAll("[!?.,]", " ").replaceAll("\\s+", " ").trim();

        if (containsAny(cleaned,
                "иди нахуй", "пошел нахуй", "заткнись", "лох", "тупой", "дебил",
                "идиот", "дурак", "мудак", "сука", "бесишь", "заебал", "говно")) {
            return FollowUp.INSULT;
        }
        if (containsAny(cleaned,
                "прости", "сорян", "извини", "мир", "не хотел", "виноват")) {
            return FollowUp.SORRY;
        }
        if (containsAny(cleaned,
                "еще", "давай еще", "продолжай", "дальше", "повтори")) {
            return FollowUp.MORE;
        }
        if (containsAny(cleaned,
                "почему", "зачем", "с чего", "в смысле", "обоснуй", "что так")) {
            return FollowUp.WHY;
        }
        if (containsAny(cleaned,
                "молодец", "красава", "красавчик", "спасибо", "сяб", "респект", "хорош", "крутой")) {
            return FollowUp.PRAISE;
        }
        if (containsAny(cleaned,
                "ахах", "хаха", "лол", "кек", "ржу", "смешно", "угар")) {
            return FollowUp.LAUGH;
        }
        if (containsAny(cleaned, "не надо", "не хочу", "забей", "отмена", "отбой", "неа", "нее", "не-а")
                || containsWord(cleaned, "нет")
                || containsWord(cleaned, "не")) {
            return FollowUp.NO;
        }
        if (containsAny(cleaned, "давай", "погнали", "хорошо", "конечно", "окей", "согласен", "ладно", "валяй", "вперед")
                || containsWord(cleaned, "да")
                || containsWord(cleaned, "го")
                || containsWord(cleaned, "ок")
                || containsWord(cleaned, "ага")
                || containsWord(cleaned, "угу")) {
            return FollowUp.YES;
        }
        return FollowUp.NONE;
    }

    public static Action parseDeliveryAnswer(String rawText) {
        String text = normalize(rawText);

        if (containsAny(text,
                "сундук", "сюда", "бочк", "складывай", "положи", "клади")) {
            return Action.DELIVERY_CHEST;
        }
        if (containsAny(text,
                "у себя", "оставь", "оставляй", "себе", "держи", "не отдавай", "инвентарь", "к себе")) {
            return Action.DELIVERY_KEEP;
        }
        if (containsAny(text,
                "мне", "неси", "приноси", "принеси", "отдай", "давай", "ко мне", "в руки", "сюда неси")) {
            return Action.DELIVERY_OWNER;
        }
        return Action.UNKNOWN;
    }

    public static String parseBargainResponse(String rawText) {
        String text = normalize(rawText);
        if (text.isEmpty() || text.length() > 60) return null;
        String cleaned = stripGregName(text).replaceAll("[!?.,]", " ").replaceAll("\\s+", " ").trim();

        if (containsAny(cleaned,
                "пофиг", "все равно", "я сказал", "иди давай", "пошли", "погнали",
                "плевать", "похуй", "не ной", "делай", "давай иди")) {
            return "INSIST";
        }
        if (containsAny(cleaned, "ладно", "отбой", "забей", "не надо", "отмена", "хватит")
                || containsWord(cleaned, "нет")
                || containsWord(cleaned, "не")) {
            return "CANCEL";
        }
        return null;
    }

    public static int parseDiamondCountAnswer(String rawText) {
        String text = normalize(rawText);
        if (text.isEmpty()) return -1;
        if (containsAny(text, "ноль", "нисколько", "нету", "пусто", "ни одного")
                || containsWord(text.replaceAll("[!?.,]", " ").replaceAll("\\s+", " ").trim(), "нет")) {
            return 0;
        }
        if (text.contains("стак")) {
            return extractAmount(text, 64);
        }
        Matcher m = NUMBER_PATTERN.matcher(text);
        if (m.find()) {
            try {
                int val = Integer.parseInt(m.group(1));
                return Math.max(0, Math.min(val, 9999));
            } catch (NumberFormatException ignored) {}
        }
        return -1;
    }

    public static int parseRpsMove(String rawText) {
        String text = normalize(rawText);
        if (containsAny(text, "камен")) return 0;
        if (containsAny(text, "ножниц")) return 1;
        if (containsAny(text, "бумаг")) return 2;
        return -1;
    }

    public static boolean mentionsGreg(String rawText) {
        return normalize(rawText).contains("грег");
    }

    private static String stripGregName(String text) {
        return text.replaceAll("(?iu)(грег|грэг|грг)[,!?.:]*", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static String normalize(String rawText) {
        if (rawText == null) return "";
        String s = rawText.toLowerCase(Locale.ROOT)
                .replace("ё", "е")
                .trim();
        s = replaceWord(s, "грэг|грг", "грег");
        s = replaceWord(s, "спс|пасиба|пасиб", "спасибо");
        s = replaceWord(s, "пж|плиз", "пожалуйста");
        s = replaceWord(s, "гоу", "го");
        s = replaceWord(s, "норм", "нормально");
        s = replaceWord(s, "че|чо", "что");
        return s;
    }

    private static String replaceWord(String text, String pattern, String replacement) {
        return text.replaceAll("(?<![а-яa-z0-9_])(?:" + pattern + ")(?![а-яa-z0-9_])", replacement);
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsWord(String text, String word) {
        String[] parts = text.split("\\s+");
        for (String p : parts) {
            if (p.equals(word)) {
                return true;
            }
        }
        return false;
    }

    private static boolean startsWithCommandWord(String cleaned) {
        if (cleaned == null || cleaned.isEmpty()) return false;
        String first = cleaned.split("\\s+")[0];
        return switch (first) {
            case "иди", "пошли", "пойдем", "двигай", "бежим", "следуй",
                 "тп", "телепорт", "ставь", "включи", "освещай", "посвети",
                 "принеси", "добудь", "налови", "накопай", "построй", "выровняй",
                 "сноси", "снеси", "убери", "сломай",
                 "дай", "скинь", "подкинь", "передай", "скрафти",
                 "садись", "залезай", "слезай", "вылезай",
                 "смотри", "посмотри", "глянь", "возьми", "подбери", "подними", "забери" -> true;
            default -> false;
        };
    }

    public static int extractAmount(String rawText, int defaultAmount) {
        String text = normalize(rawText);
        Matcher stackNumMatcher = Pattern.compile("(\\d+)\\s*стак").matcher(text);
        if (stackNumMatcher.find()) {
            try {
                int stacks = Integer.parseInt(stackNumMatcher.group(1));
                return clamp(Math.min(stacks, 8) * 64);
            } catch (NumberFormatException ignored) {}
        }

        if (text.contains("два стака") || text.contains("2 стака")) return 128;
        if (text.contains("полстака") || text.contains("пол стака")) return 32;
        if (text.contains("стак")) return 64;
        if (text.contains("десяток")) return 10;
        if (text.contains("пару") || text.contains("пара")) return 2;
        if (text.contains("один") || text.contains("одно") || text.contains("одну")) return 1;

        Matcher m = NUMBER_PATTERN.matcher(text);
        if (m.find()) {
            try {
                return clamp(Integer.parseInt(m.group(1)));
            } catch (NumberFormatException ignored) {}
        }

        if (containsAny(text, "чуток", "немного", "немножко")) return 8;
        if (containsAny(text, "побольше", "много", "дофига", "кучу")) return 32;

        return defaultAmount;
    }

    private static int clamp(int value) {
        return Math.max(1, Math.min(value, 512));
    }
}
