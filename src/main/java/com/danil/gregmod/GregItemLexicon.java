package com.danil.gregmod;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java Russian-to-Minecraft item lexicon (ZERO Minecraft imports).
 * Lets Greg understand virtually any vanilla or modded item by matching
 * Russian stems/words against both localized hover names and registry paths.
 */
public final class GregItemLexicon {

    private static final Map<String, List<String>> STEM_TO_MC_TOKENS = new LinkedHashMap<>();

    private static final Set<String> STOP_WORDS = Set.of(
            "на", "держи", "возьми", "подбери", "забери", "подними", "дай", "дашь",
            "скинь", "подкинь", "передай", "поделись", "выдай", "брось", "кинь", "выкинь",
            "мне", "тебе", "это", "этот", "эту", "этих", "эти", "вот", "вон",
            "тут", "там", "здесь", "рядом", "с", "со", "из", "под", "от", "для", "в", "во",
            "земли", "земле", "пола", "полу", "пожалуйста", "плиз", "пж", "грег",
            "штук", "штуки", "штучку", "шт", "стак", "стака", "стаков", "полстака",
            "пару", "пара", "немного", "чуток", "побольше", "я", "что", "че", "выкинул", "скинул", "бросил"
    );

    private static final String[] RU_ENDINGS = {
            "ами", "ями", "ого", "его", "ому", "ему", "ыми", "ими",
            "ое", "ее", "ые", "ие", "ая", "яя", "ую", "юю", "ой", "ей",
            "ый", "ий", "ом", "ем", "ов", "ев", "ах", "ях", "ам", "ям",
            "ю", "у", "а", "я", "ы", "и", "е", "о", "ь"
    };

    static {
        // Materials & ores
        reg("алмаз", "diamond");
        reg("незерит", "netherite");
        reg("желез", "iron");
        reg("золот", "gold");
        reg("медн", "copper");
        reg("медь", "copper");
        reg("меди", "copper");
        reg("изумруд", "emerald");
        reg("лазурит", "lapis");
        reg("ляпис", "lapis");
        reg("редстоун", "redstone");
        reg("угол", "coal", "charcoal");
        reg("угл", "coal", "charcoal");
        reg("кварц", "quartz");
        reg("аметист", "amethyst");
        reg("обсидиан", "obsidian");
        reg("камен", "stone", "cobblestone");
        reg("камн", "stone", "cobblestone");
        reg("булыж", "cobblestone");
        reg("сланец", "deepslate");
        reg("сланц", "deepslate");
        reg("базальт", "basalt");
        reg("андезит", "andesite");
        reg("гранит", "granite");
        reg("диорит", "diorite");
        reg("туф", "tuff");
        reg("незер", "nether");
        reg("эндер", "ender");
        reg("энд", "end");
        reg("край", "end");
        reg("края", "end");
        reg("кожан", "leather");
        reg("кож", "leather");
        reg("кольчуж", "chainmail");
        reg("черепаш", "turtle");
        reg("дерев", "wooden", "oak", "log", "planks");
        reg("дуб", "oak");
        reg("берез", "birch");
        reg("елов", "spruce");
        reg("ел", "spruce");
        reg("акац", "acacia");
        reg("вишн", "cherry");
        reg("мангр", "mangrove");
        reg("бамбук", "bamboo");
        reg("тропич", "jungle");
        reg("багров", "crimson");
        reg("искажен", "warped");

        // Tools, weapons, armor
        reg("меч", "sword");
        reg("кирк", "pickaxe");
        reg("топор", "axe");
        reg("лопат", "shovel");
        reg("мотыг", "hoe");
        reg("щит", "shield");
        reg("арбалет", "crossbow");
        reg("лук", "bow");
        reg("стрел", "arrow");
        reg("трезуб", "trident");
        reg("булав", "mace");
        reg("удочк", "fishing_rod");
        reg("шлем", "helmet");
        reg("нагрудн", "chestplate");
        reg("понож", "leggings");
        reg("штан", "leggings");
        reg("ботинк", "boots");
        reg("сапог", "boots");
        reg("элитр", "elytra");
        reg("тотем", "totem_of_undying");
        reg("огнив", "flint_and_steel");
        reg("ножниц", "shears");
        reg("компас", "compass");
        reg("час", "clock");
        reg("поводок", "lead");
        reg("поводк", "lead");
        reg("бирк", "name_tag");
        reg("седл", "saddle");
        reg("подзорн", "spyglass");
        reg("кист", "brush");

        // Utility, redstone, transport, blocks
        reg("факел", "torch");
        reg("фонар", "lantern");
        reg("ведро", "bucket");
        reg("ведр", "bucket");
        reg("вод", "water");
        reg("лав", "lava");
        reg("молок", "milk");
        reg("сундук", "chest");
        reg("бочк", "barrel");
        reg("плавильн", "blast_furnace");
        reg("коптильн", "smoker");
        reg("печ", "furnace", "smoker", "blast_furnace");
        reg("верстак", "crafting_table");
        reg("наковальн", "anvil");
        reg("кроват", "bed");
        reg("двер", "door");
        reg("люк", "trapdoor");
        reg("забор", "fence");
        reg("калитк", "fence_gate");
        reg("лестниц", "ladder", "stairs");
        reg("плит", "slab", "pressure_plate");
        reg("ступен", "stairs");
        reg("стекл", "glass");
        reg("панел", "pane");
        reg("ковер", "carpet");
        reg("ковр", "carpet");
        reg("шерст", "wool");
        reg("бетон", "concrete");
        reg("терракот", "terracotta");
        reg("кирпич", "brick");
        reg("земл", "dirt");
        reg("дерн", "grass_block");
        reg("пес", "sand");
        reg("песк", "sand");
        reg("грав", "gravel");
        reg("глин", "clay");
        reg("снег", "snow");
        reg("снеж", "snow");
        reg("лед", "ice");
        reg("льд", "ice");
        reg("рельс", "rail");
        reg("вагонетк", "minecart");
        reg("лодк", "boat");
        reg("динамит", "tnt");
        reg("тнт", "tnt");
        reg("поршен", "piston");
        reg("поршн", "piston");
        reg("липк", "sticky");
        reg("повторител", "repeater");
        reg("компаратор", "comparator");
        reg("воронк", "hopper");
        reg("раздатчик", "dispenser");
        reg("выбрасывател", "dropper");
        reg("наблюдател", "observer");
        reg("рычаг", "lever");
        reg("кнопк", "button");
        reg("маяк", "beacon");
        reg("шалкер", "shulker");
        reg("костер", "campfire");
        reg("костр", "campfire");
        reg("свеч", "candle");
        reg("книжн", "bookshelf");
        reg("чаров", "enchanting_table");
        reg("зельевар", "brewing_stand");
        reg("флаг", "banner");
        reg("знам", "banner");
        reg("картин", "painting");
        reg("рамк", "item_frame");
        reg("светокам", "glowstone");
        reg("скалк", "sculk");
        reg("губк", "sponge");
        reg("кактус", "cactus");
        reg("лиан", "vine");
        reg("мох", "moss");
        reg("мх", "moss");
        reg("цветок", "flower", "poppy", "dandelion");
        reg("цвет", "flower", "poppy", "dandelion");

        // Food & farming
        reg("хлеб", "bread");
        reg("батон", "bread");
        reg("яблок", "apple");
        reg("стейк", "cooked_beef", "beef");
        reg("говядин", "beef");
        reg("свинин", "porkchop");
        reg("баранин", "mutton");
        reg("куриц", "chicken");
        reg("курятин", "chicken");
        reg("крольч", "rabbit");
        reg("кролик", "rabbit");
        reg("рыб", "cod", "salmon", "fish", "tropical_fish");
        reg("треск", "cod");
        reg("лосос", "salmon");
        reg("иглобрюх", "pufferfish");
        reg("морков", "carrot");
        reg("картош", "potato");
        reg("картоф", "potato");
        reg("свекл", "beetroot");
        reg("пшениц", "wheat");
        reg("семен", "seeds");
        reg("семян", "seeds");
        reg("тыкв", "pumpkin");
        reg("арбуз", "melon");
        reg("ягод", "berries");
        reg("торт", "cake");
        reg("печень", "cookie");
        reg("пирог", "pie");
        reg("суп", "stew", "soup");
        reg("похлебк", "stew", "soup");
        reg("мед", "honey");
        reg("сахар", "sugar");
        reg("какао", "cocoa");
        reg("нарост", "nether_wart");
        reg("тростник", "sugar_cane");
        reg("яйц", "egg");
        reg("гриб", "mushroom");
        reg("ламинар", "kelp");
        reg("водоросл", "kelp");

        // Drops, magic, misc
        reg("жемчуг", "ender_pearl");
        reg("око", "ender_eye");
        reg("глаз", "spider_eye", "ender_eye");
        reg("зелье", "potion");
        reg("зель", "potion");
        reg("пузыр", "bottle");
        reg("бутыл", "bottle");
        reg("книг", "book");
        reg("бумаг", "paper");
        reg("перо", "feather");
        reg("перь", "feather");
        reg("костн", "bone_meal", "bone");
        reg("кост", "bone");
        reg("мук", "bone_meal");
        reg("нит", "string");
        reg("порох", "gunpowder");
        reg("слиз", "slime");
        reg("паутин", "cobweb");
        reg("кремен", "flint");
        reg("кремн", "flint");
        reg("палк", "stick");
        reg("палок", "stick");
        reg("доск", "planks");
        reg("досок", "planks");
        reg("брев", "log");
        reg("сажен", "sapling");
        reg("листв", "leaves");
        reg("стержен", "blaze_rod", "breeze_rod");
        reg("стержн", "blaze_rod", "breeze_rod");
        reg("огнен", "blaze", "fire");
        reg("слез", "ghast_tear");
        reg("магм", "magma");
        reg("звезд", "nether_star");
        reg("пластинк", "music_disc");
        reg("диск", "music_disc");
        reg("ветер", "wind_charge");
        reg("ветр", "wind_charge");
        reg("заряд", "charge");
        reg("слиток", "ingot");
        reg("слитк", "ingot");
        reg("самород", "nugget");
        reg("блок", "block");
        reg("руд", "ore");
        reg("сыр", "raw");
        reg("жарен", "cooked", "baked");
        reg("печен", "baked", "cooked");
        reg("гнил", "rotten_flesh");
        reg("зачар", "enchanted");
        reg("красител", "dye");
        reg("карт", "map");
        reg("фейерверк", "firework");

        // Colors
        reg("бел", "white");
        reg("черн", "black");
        reg("красн", "red");
        reg("син", "blue");
        reg("голуб", "light_blue");
        reg("зелен", "green");
        reg("лайм", "lime");
        reg("желт", "yellow");
        reg("оранж", "orange");
        reg("розов", "pink");
        reg("фиолет", "purple");
        reg("пурпур", "magenta");
        reg("бирюз", "cyan");
        reg("сер", "gray");
        reg("коричн", "brown");
    }

    private static void reg(String ruPrefix, String... mcTokens) {
        STEM_TO_MC_TOKENS.put(ruPrefix, List.of(mcTokens));
    }

    private GregItemLexicon() {}

    public static String normalize(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT)
                .replace('ё', 'е')
                .replaceAll("[^\\p{L}\\p{N}_\\s]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    public static String ruStem(String word) {
        if (word == null) return "";
        String w = word.toLowerCase(Locale.ROOT).replace('ё', 'е');
        if (w.length() <= 4) return w;
        for (String end : RU_ENDINGS) {
            if (w.endsWith(end) && w.length() - end.length() >= 3) {
                return w.substring(0, w.length() - end.length());
            }
        }
        return w;
    }

    public static List<String> extractMeaningfulTokens(String rawQuery) {
        String norm = normalize(rawQuery);
        if (norm.isEmpty()) return List.of();
        List<String> out = new ArrayList<>();
        for (String tok : norm.split(" ")) {
            if (tok.isEmpty() || tok.length() < 2) continue;
            if (tok.chars().allMatch(Character::isDigit)) continue;
            if (STOP_WORDS.contains(tok)) continue;
            out.add(tok);
        }
        return out;
    }

    public static List<String> lookupMcTokens(String token) {
        if (token == null || token.isEmpty()) return List.of();
        String norm = token.toLowerCase(Locale.ROOT).replace('ё', 'е');
        String stem = ruStem(norm);
        List<String> result = new ArrayList<>();
        // Exact prefix match first (longest key wins for precision, e.g., "костн" before "кост", "арбалет" before "лук")
        int bestKeyLen = -1;
        for (Map.Entry<String, List<String>> e : STEM_TO_MC_TOKENS.entrySet()) {
            String key = e.getKey();
            if (norm.startsWith(key) || stem.startsWith(key)) {
                if (key.length() > bestKeyLen) {
                    bestKeyLen = key.length();
                    result.clear();
                    result.addAll(e.getValue());
                } else if (key.length() == bestKeyLen) {
                    for (String t : e.getValue()) {
                        if (!result.contains(t)) result.add(t);
                    }
                }
            }
        }
        return result;
    }

    public static boolean hasKnownItemWord(String rawText) {
        for (String tok : extractMeaningfulTokens(rawText)) {
            if (!lookupMcTokens(tok).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static final Set<String> GEAR_PATH_TOKENS = Set.of(
            "sword", "pickaxe", "axe", "shovel", "hoe",
            "helmet", "chestplate", "leggings", "boots",
            "armor", "shield", "bow", "crossbow", "trident",
            "mace", "fishing_rod"
    );

    private static final Set<String> GOLDEN_FOOD_PATHS = Set.of(
            "golden_apple", "enchanted_golden_apple", "golden_carrot", "glistering_melon_slice"
    );

    public static boolean matchesRegistryOrName(String registryPath, String hoverName, String rawQuery) {
        List<String> tokens = extractMeaningfulTokens(rawQuery);
        if (tokens.isEmpty()) {
            return false;
        }
        String normHover = normalize(hoverName);
        String normPath = registryPath == null ? "" : registryPath.toLowerCase(Locale.ROOT).replace(':', '_');
        String spacedPath = normPath.replace('_', ' ');

        // Prevent bare material queries ("алмазы", "железо", "кожа", "золото")
        // from falsely matching tools/armor ("diamond_pickaxe", "iron_hoe", "leather_boots")
        // or golden food ("golden_apple").
        if (isGearItemPath(normPath) && !queryMentionsGear(tokens)) {
            return false;
        }
        if (GOLDEN_FOOD_PATHS.contains(normPath) && !queryMentionsGoldenFood(tokens)) {
            return false;
        }

        for (String tok : tokens) {
            boolean matched = false;
            String stem = ruStem(tok);

            // 1. Direct match against localized hover name (exact word prefix or stem)
            if (!normHover.isEmpty()) {
                if (normHover.contains(tok) || (stem.length() >= 3 && normHover.contains(stem))) {
                    matched = true;
                }
            }

            // 2. Direct English/registry match (e.g., "diamond", "elytra")
            if (!matched && tok.length() >= 3 && (normPath.contains(tok) || spacedPath.contains(tok))) {
                matched = true;
            }

            // 3. Russian stem -> English Minecraft registry token match
            if (!matched) {
                List<String> mcTokens = lookupMcTokens(tok);
                for (String mcTok : mcTokens) {
                    if (containsRegistryToken(normPath, mcTok)) {
                        matched = true;
                        break;
                    }
                }
            }

            if (!matched) {
                return false;
            }
        }
        return true;
    }

    private static boolean isGearItemPath(String normPath) {
        if (normPath.isEmpty()) return false;
        for (String g : GEAR_PATH_TOKENS) {
            if (g.contains("_")) {
                if (normPath.contains(g)) return true;
            } else {
                String[] parts = normPath.split("_");
                for (String p : parts) {
                    if (p.equals(g)) return true;
                }
            }
        }
        return false;
    }

    private static boolean queryMentionsGear(List<String> tokens) {
        for (String tok : tokens) {
            if (GEAR_PATH_TOKENS.contains(tok)) return true;
            if (tok.startsWith("оружи") || tok.startsWith("инструмент") || tok.startsWith("брон")
                    || tok.startsWith("шмот") || tok.startsWith("снаряж") || tok.startsWith("экипир")) {
                return true;
            }
            for (String mcTok : lookupMcTokens(tok)) {
                if (GEAR_PATH_TOKENS.contains(mcTok)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean queryMentionsGoldenFood(List<String> tokens) {
        for (String tok : tokens) {
            if (tok.equals("apple") || tok.equals("carrot") || tok.equals("melon")
                    || tok.startsWith("яблок") || tok.startsWith("морков") || tok.startsWith("арбуз")
                    || tok.startsWith("еда") || tok.startsWith("еды") || tok.startsWith("еду")
                    || tok.startsWith("ломтик")) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsRegistryToken(String normPath, String mcTok) {
        if (normPath.isEmpty() || mcTok.isEmpty()) return false;
        if (mcTok.contains("_")) {
            return normPath.contains(mcTok);
        }
        // Check token boundary so "end" doesn't falsely match "mending" or "pend",
        // while "ender" matches "ender_pearl" and "ore" matches "iron_ore".
        String[] parts = normPath.split("_");
        for (String p : parts) {
            if (p.equals(mcTok)) {
                return true;
            }
            if (mcTok.length() >= 4 && p.contains(mcTok)) {
                return true;
            }
        }
        return false;
    }
}
