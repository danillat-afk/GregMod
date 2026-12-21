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
                     CHOP_WOOD, FISH, HUNT_FOOD, MINE_ORE, FARM, GIVE_WAND, SMELT, BUILD_AREA, BREAK_LOOKED,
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

        // Очередь из 2 задач: сначала явные разделители («а потом», «потом», «затем», «и потом»)
        for (String sep : QUEUE_SEPARATORS) {
            int idx = withoutName.indexOf(sep);
            if (idx > 0) {
                String part1 = withoutName.substring(0, idx).trim();
                String part2 = withoutName.substring(idx + sep.length()).trim();
                ParsedCommand first = parseSingle(part1);
                ParsedCommand second = parseSingle(part2);
                if (first.isActionCommand() && second.isActionCommand()) {
                    return new ParsedCommand(first.action(), first.amount(), first.textA(), first.textB(), second);
                }
            }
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
            return new ParsedCommand(Action.DELIVERY_CHEST, 0);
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
                "статистик", "сколько срубил", "сколько убил", "сколько поймал",
                "мои косяки", "история", "достижен", "счетчик")) {
            return new ParsedCommand(Action.CHAT_STATS, 0);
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

        // 5b. Включение авто-факелов (без ложного срабатывания на вопросы про факелы и подстроку «свет» внутри «рассвет»)
        boolean explicitTorchCmd = containsAny(text,
                "ставь факел", "включи факел", "включи автофакел",
                "освещай", "посвети", "дай свет", "включи свет");
        boolean isTorchQuestion = text.contains("?") || isTorchInventoryQuestion;
        if (explicitTorchCmd || (text.contains("факелы") && !isTorchQuestion)) {
            return new ParsedCommand(Action.TORCHES_ON, 0);
        }

        // 6. Точка дома (ПЕРЕД телепортом и FOLLOW)
        if (containsAny(text,
                "это дом", "тут дом", "здесь дом", "запомни дом", "поставь дом",
                "наш дом", "сохрани дом", "дом тут", "дом здесь",
                "это база", "тут база", "здесь база", "запомни базу", "поставь базу",
                "база тут", "база здесь")) {
            return new ParsedCommand(Action.SET_HOME, 0);
        }

        if (IN_HOME_PATTERN.matcher(text).find() || containsAny(text,
                "домой", "на базу", "к дому", "иди в хату", "вали в хату")) {
            return new ParsedCommand(Action.GO_HOME, 0);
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

        // 9c. Жезл Грега, переплавка/готовка и мини-строитель по зоне (ПЕРЕД CHOP_WOOD/FISH/HUNT_FOOD/MINE_ORE)
        if (containsAny(text,
                "дай жезл", "выдай жезл", "нужен жезл", "жезл грега",
                "дай указк", "выдай указк", "нужна указк", "указка грега")
                || (shortWords <= 2 && (containsWord(shortClean, "жезл")
                || containsWord(shortClean, "указка")
                || containsWord(shortClean, "указку")))) {
            return new ParsedCommand(Action.GIVE_WAND, 0);
        }

        if (containsAny(text,
                "переплав", "расплав", "плавь", "пожарь", "жарь", "запек",
                "в печку", "в печь", "приготовь ед", "приготовь мяс", "приготовь рыб")) {
            return new ParsedCommand(Action.SMELT, 0);
        }

        ParsedCommand breakCmd = parseBreakLooked(text);
        if (breakCmd != null) {
            return breakCmd;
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

        if (containsAny(text, "возьми это", "подбери это", "забери это")
                || (shortWords <= 3 && (containsWord(shortClean, "забери")
                || containsWord(shortClean, "подбери")
                || containsWord(shortClean, "подними")))) {
            return new ParsedCommand(Action.PRONOUN_PICKUP, 0);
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
                "где мы", "что за биом", "какой биом", "куда мы пришли", "где я", "координаты", "где дом", "где база")) {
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

    private static ParsedCommand parseBuildArea(String text) {
        if (containsAny(text,
                "построй стен", "сделай стен", "обнеси стен",
                "построй забор", "сделай забор", "обнеси забор",
                "построй коробк", "сделай коробк", "стены вокруг")) {
            boolean fence = text.contains("забор");
            int h = extractAmount(text, fence ? 1 : 3);
            h = Math.max(1, Math.min(6, h));
            return new ParsedCommand(Action.BUILD_AREA, h, "WALLS", fence ? "FENCE" : "SOLID");
        }
        if (containsAny(text,
                "сделай пол", "построй пол", "замости",
                "сделай платформ", "построй платформ", "выложи пол",
                "сделай площадк", "построй площадк")) {
            int radius = extractAmount(text, 0);
            return new ParsedCommand(Action.BUILD_AREA, radius, "FLOOR", null);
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

        String oreFilter = detectOreFilter(text, hasDigVerb || hasDirectShaft);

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

    private static String detectOreFilter(String text, boolean hasMineVerb) {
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
                 "сноси", "снеси", "убери", "сломай" -> true;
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
