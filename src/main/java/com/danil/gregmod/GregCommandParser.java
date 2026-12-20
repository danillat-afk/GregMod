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
                     CHOP_WOOD, FISH, DELIVERY_CHEST, DELIVERY_OWNER,
                     DELIVERY_KEEP, DELIVERY_ASK -> true;
                default -> false;
            };
        }
    }

    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\b(\\d+)\\b");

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

        // 1. Помощь / список команд
        if (containsAny(text,
                "помощь", "хелп", "команды", "что умеешь", "че умеешь", "список команд")) {
            return new ParsedCommand(Action.HELP, 0);
        }

        // 2. Наезды и ругань ПЕРЕД командами движения и отрицаниями («иди нахуй» не должно стать FOLLOW)
        if (containsAny(text,
                "иди нахуй", "пошел нахуй", "иди в жопу", "пошел в жопу", "заткнись", "замолчи",
                "лох", "тупой", "дебил", "идиот", "дурак", "даун", "уебок", "уебан", "мудак",
                "мудила", "чмо", "пидор", "сука", "бесишь", "заебал", "говно", "бесполезн")) {
            return new ParsedCommand(Action.CHAT_INSULT, 0);
        }

        // 3. Отрицания команд («не руби», «не рыбачь», «не иди», «хватит рубить»)
        ParsedCommand negation = parseNegation(text);
        if (negation != null) {
            return negation;
        }

        // 4. Команды доставки / сундука (ПЕРЕД телепортом)
        if (containsAny(text,
                "складывай сюда", "положи сюда", "клади сюда", "кидай сюда", "убирай сюда",
                "сюда складывай", "сюда клади", "сюда положи", "сюда кидай",
                "в этот сундук", "в сундук", "складывай в сундук", "неси в сундук",
                "отнеси в сундук", "тащи в сундук", "клади в сундук", "положи в сундук",
                "в бочку", "складывай в бочку", "положи в бочку", "клади в бочку")) {
            return new ParsedCommand(Action.DELIVERY_CHEST, 0);
        }

        if (containsAny(text,
                "собирай у себя", "оставляй у себя", "оставь у себя", "держи у себя",
                "храни у себя", "у себя оставь", "у себя держи", "оставь себе",
                "себе оставь", "себе забирай", "в свой инвентарь", "не отдавай",
                "к себе складывай", "собирай себе", "держи себе", "у себя")) {
            return new ParsedCommand(Action.DELIVERY_KEEP, 0);
        }

        if (containsAny(text,
                "приноси мне", "неси мне", "отнеси мне", "тащи мне", "отдай мне",
                "давай мне", "мне неси", "мне приноси", "ко мне неси", "принеси мне",
                "в руки", "отдай все", "отдавай мне")) {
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

        // 6. Точка дома (ПЕРЕД телепортом и FOLLOW)
        if (containsAny(text,
                "это дом", "тут дом", "здесь дом", "запомни дом", "поставь дом",
                "наш дом", "сохрани дом", "дом тут", "дом здесь",
                "это база", "тут база", "здесь база", "запомни базу", "поставь базу",
                "база тут", "база здесь")) {
            return new ParsedCommand(Action.SET_HOME, 0);
        }

        if (containsAny(text,
                "домой", "на базу", "к дому", "в дом", "иди в хату", "вали в хату")) {
            return new ParsedCommand(Action.GO_HOME, 0);
        }

        // 7. Телепорт
        if (containsAny(text,
                "тп", "телепорт", "ко мне", "сюда", "вернись", "приди", "подлети", "бегом ко мне")) {
            return new ParsedCommand(Action.TELEPORT, 0);
        }

        // 8. Стоп / ожидание
        if (containsAny(text,
                "стой", "жди", "стоп", "хватит", "отбой", "замри", "остановись",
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

        // 10. Добыча дерева
        if (containsAny(text,
                "дерев", "бревн", "бревен", "доск", "сруб", "поруб", "наруб", "лесоруб", "дров", "руби")) {
            int amount = extractAmount(text, 16);
            return new ParsedCommand(Action.CHOP_WOOD, amount);
        }

        // 10a. Рыбалка (ПЕРЕД GUARD/FOLLOW/CHAT_FOOD)
        if (containsAny(text,
                "рыбалк", "порыбач", "рыбач", "рыб", "налови", "удочк")) {
            int amount = extractAmount(text, 8);
            return new ParsedCommand(Action.FISH, amount);
        }

        // 11. Охрана / атака
        if (containsAny(text,
                "охраняй", "защищай", "бей", "атакуй", "фас", "убей", "прикрой", "мочи", "стража")) {
            return new ParsedCommand(Action.GUARD, 0);
        }

        // 12. «Что делать / куда пойдем» ПЕРЕД FOLLOW
        if (containsAny(text,
                "что делать", "че делать", "чем займемся", "куда пойдем", "какой план", "скучно", "что дальше", "че дальше")) {
            return new ParsedCommand(Action.CHAT_WHAT_TO_DO, 0);
        }

        // 13. Следование
        if (containsAny(text,
                "за мной", "иди", "пошли", "пойдем", "рядом", "следуй", "двигай", "бежим", "давай за")) {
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
                "молодец", "красава", "красавчик", "лучший", "спасибо", "сяб", "респект",
                "умница", "хорош", "крутой", "люблю", "топчик", "машина")) {
            return new ParsedCommand(Action.CHAT_PRAISE, 0);
        }

        if (containsAny(text,
                "прости", "сорян", "извини", "случайно", "не хотел", "виноват")) {
            return new ParsedCommand(Action.CHAT_SORRY, 0);
        }

        if (containsAny(text,
                "пока", "бб", "спокойной ночи", "я спать", "до завтра", "бывай")) {
            return new ParsedCommand(Action.CHAT_GOODBYE, 0);
        }

        if (containsAny(text,
                "привет", "здорово", "дарова", "салам", "хай", "ку", "доброе утро", "добрый вечер")) {
            return new ParsedCommand(Action.CHAT_GREETING, 0);
        }

        if (containsAny(text,
                "страшно", "крипер", "зомби", "скелет", "пещера", "темно", "сдохнем", "убьют", "боюсь")) {
            return new ParsedCommand(Action.CHAT_DANGER, 0);
        }

        if (containsAny(text,
                "жрать", "есть хочу", "голодный", "покорми", "еда", "пожрать", "хавать", "кушать")) {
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

    private static int extractAmount(String text, int defaultAmount) {
        Matcher stackNumMatcher = Pattern.compile("(\\d+)\\s*стак").matcher(text);
        if (stackNumMatcher.find()) {
            try {
                int stacks = Integer.parseInt(stackNumMatcher.group(1));
                return clamp(stacks * 64);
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

        return defaultAmount;
    }

    private static int clamp(int value) {
        return Math.max(1, Math.min(value, 512));
    }
}
