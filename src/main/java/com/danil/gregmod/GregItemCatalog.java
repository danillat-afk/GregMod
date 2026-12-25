package com.danil.gregmod;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Live Minecraft item catalog backed by BuiltInRegistries.ITEM, ItemTags, and DataComponents.
 * Understands every vanilla and modded item without bloating AI prompts.
 */
public final class GregItemCatalog {

    public enum ItemCategory {
        WEAPON("оружие"),
        RANGED("дальнее оружие"),
        TOOL("инструмент"),
        SHIELD("щит"),
        ARMOR("броня"),
        FOOD_SAFE("еда"),
        FOOD_HARMFUL("стрёмная еда"),
        ORE_MINERAL("руда/минерал"),
        VALUABLE("ценность"),
        WOOD("дерево"),
        STONE_BLOCK("блок"),
        FARM_CROP("урожай/ферма"),
        POTION("зелье"),
        REDSTONE("редстоун"),
        UTILITY("снаряга"),
        MUSIC_DISC("пластинка"),
        JUNK("хлам"),
        OTHER("предмет");

        private final String labelRu;

        ItemCategory(String labelRu) {
            this.labelRu = labelRu;
        }

        public String labelRu() {
            return this.labelRu;
        }
    }

    public record ItemInfo(
            String displayName,
            String registryPath,
            ItemCategory category,
            int count,
            List<String> enchantmentsRu,
            int durabilityPct,
            boolean valuable,
            boolean foodSafe
    ) {
        public String describeDetailed() {
            StringBuilder sb = new StringBuilder(displayName);
            if (count > 1) {
                sb.append(" x").append(count);
            }
            List<String> extras = new ArrayList<>();
            if (!enchantmentsRu.isEmpty()) {
                extras.addAll(enchantmentsRu);
            }
            if (durabilityPct >= 0) {
                extras.add(durabilityPct + "%");
            }
            if (!extras.isEmpty()) {
                sb.append(" (").append(String.join(", ", extras)).append(")");
            }
            return sb.toString();
        }
    }

    private GregItemCatalog() {}

    public static ItemInfo inspect(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return new ItemInfo("пусто", "air", ItemCategory.OTHER, 0, List.of(), -1, false, false);
        }
        Item item = stack.getItem();
        String displayName = stack.getHoverName().getString();
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();

        List<String> enchs = new ArrayList<>();
        collectEnchantments(stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY), enchs);
        collectEnchantments(stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY), enchs);

        int durabilityPct = -1;
        if (stack.isDamageableItem() && stack.getMaxDamage() > 0) {
            int rem = Math.max(0, stack.getMaxDamage() - stack.getDamageValue());
            durabilityPct = Math.round((rem * 100.0f) / stack.getMaxDamage());
        }

        boolean harmfulFood = isHarmfulFood(item);
        boolean isFood = stack.has(DataComponents.FOOD);
        boolean foodSafe = isFood && !harmfulFood;

        boolean valuable = isValuableItem(item, path, !enchs.isEmpty());
        ItemCategory category = classify(stack, item, path, isFood, harmfulFood, valuable);

        return new ItemInfo(displayName, path, category, stack.getCount(), enchs, durabilityPct, valuable, foodSafe);
    }

    public static String describeHandsForAi(Player player) {
        if (player == null) return "пусто";
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        if (main.isEmpty() && off.isEmpty()) {
            return "пусто";
        }
        if (!main.isEmpty() && off.isEmpty()) {
            return inspect(main).describeDetailed();
        }
        if (main.isEmpty()) {
            return "лев:" + inspect(off).describeDetailed();
        }
        return "осн:" + inspect(main).describeDetailed() + ", лев:" + inspect(off).describeDetailed();
    }

    public static boolean matchesQuery(ItemStack stack, String rawQuery) {
        if (stack == null || stack.isEmpty() || GregEntity.isGregWand(stack)) {
            return false;
        }
        if (rawQuery == null || rawQuery.isBlank()) {
            return false;
        }
        String norm = GregItemLexicon.normalize(rawQuery);
        ItemInfo info = inspect(stack);

        // Broad category keywords first
        if (norm.equals("еда") || norm.equals("еды") || norm.equals("еду")
                || norm.equals("жратва") || norm.equals("жратву") || norm.equals("хавчик")
                || norm.equals("перекус")) {
            return info.foodSafe();
        }
        if (norm.equals("оружие")) {
            return info.category() == ItemCategory.WEAPON || info.category() == ItemCategory.RANGED;
        }
        if (norm.equals("инструмент") || norm.equals("инструменты")) {
            return info.category() == ItemCategory.TOOL;
        }
        if (norm.equals("броня") || norm.equals("броню")) {
            return info.category() == ItemCategory.ARMOR;
        }
        if (norm.equals("руда") || norm.equals("руду") || norm.equals("руды")) {
            return info.category() == ItemCategory.ORE_MINERAL;
        }
        if (norm.equals("блоки") || norm.equals("блок")) {
            return stack.getItem() instanceof BlockItem;
        }
        if (norm.equals("зелье") || norm.equals("зелья")) {
            return info.category() == ItemCategory.POTION;
        }
        if (norm.equals("дерево") || norm.equals("дерева") || norm.equals("бревна") || norm.equals("бревно")) {
            return info.category() == ItemCategory.WOOD;
        }
        if (norm.equals("семена") || norm.equals("семян")) {
            return info.registryPath().contains("seeds");
        }

        return GregItemLexicon.matchesRegistryOrName(info.registryPath(), info.displayName(), rawQuery);
    }

    private static boolean isHarmfulFood(Item item) {
        return item == Items.ROTTEN_FLESH
                || item == Items.SPIDER_EYE
                || item == Items.PUFFERFISH
                || item == Items.POISONOUS_POTATO
                || item == Items.SUSPICIOUS_STEW
                || item == Items.CHORUS_FRUIT;
    }

    private static boolean isValuableItem(Item item, String path, boolean hasEnchants) {
        if (item == Items.TOTEM_OF_UNDYING || item == Items.ELYTRA
                || item == Items.TRIDENT || item == Items.MACE
                || item == Items.BEACON || item == Items.NETHER_STAR
                || item == Items.DRAGON_EGG || item == Items.ENCHANTED_GOLDEN_APPLE
                || item == Items.GOLDEN_APPLE || item == Items.DIAMOND
                || item == Items.EMERALD || item == Items.NETHERITE_INGOT
                || item == Items.NETHERITE_SCRAP || item == Items.ANCIENT_DEBRIS
                || item == Items.DIAMOND_BLOCK || item == Items.EMERALD_BLOCK
                || item == Items.NETHERITE_BLOCK || item == Items.GOLD_BLOCK
                || item == Items.HEART_OF_THE_SEA || item == Items.HEAVY_CORE) {
            return true;
        }
        if (path.contains("shulker_box")) {
            return true;
        }
        return hasEnchants && (path.contains("netherite") || path.contains("diamond"));
    }

    private static ItemCategory classify(
            ItemStack stack,
            Item item,
            String path,
            boolean isFood,
            boolean harmfulFood,
            boolean valuable
    ) {
        if (item instanceof BowItem || item instanceof CrossbowItem) return ItemCategory.RANGED;
        if (item instanceof SwordItem || item instanceof TridentItem || item instanceof MaceItem) return ItemCategory.WEAPON;
        if (item instanceof AxeItem) return ItemCategory.TOOL;
        if (item instanceof PickaxeItem || item instanceof ShovelItem || item instanceof HoeItem
                || item instanceof FishingRodItem) return ItemCategory.TOOL;
        if (item instanceof ShieldItem) return ItemCategory.SHIELD;
        if (item instanceof ArmorItem) return ItemCategory.ARMOR;
        if (item instanceof PotionItem) return ItemCategory.POTION;
        if (harmfulFood) return ItemCategory.FOOD_HARMFUL;
        if (isFood) return ItemCategory.FOOD_SAFE;
        if (path.startsWith("music_disc")) return ItemCategory.MUSIC_DISC;
        if (valuable) return ItemCategory.VALUABLE;
        if (stack.is(ItemTags.LOGS) || stack.is(ItemTags.PLANKS) || stack.is(ItemTags.SAPLINGS)
                || stack.is(ItemTags.LEAVES) || item == Items.STICK) return ItemCategory.WOOD;
        if (path.contains("ore") || path.contains("raw_") || path.contains("ingot")
                || path.contains("nugget") || item == Items.COAL || item == Items.CHARCOAL
                || item == Items.LAPIS_LAZULI || item == Items.QUARTZ || item == Items.AMETHYST_SHARD) {
            return ItemCategory.ORE_MINERAL;
        }
        if (path.contains("redstone") || path.contains("repeater") || path.contains("comparator")
                || path.contains("piston") || path.contains("observer") || path.contains("hopper")
                || path.contains("dispenser") || path.contains("dropper") || path.contains("lever")) {
            return ItemCategory.REDSTONE;
        }
        if (path.contains("seeds") || item == Items.WHEAT || item == Items.BONE_MEAL
                || item == Items.SUGAR_CANE || item == Items.NETHER_WART) {
            return ItemCategory.FARM_CROP;
        }
        if (item == Items.DIRT || item == Items.COBBLESTONE || item == Items.GRAVEL
                || item == Items.COBBLED_DEEPSLATE || item == Items.ANDESITE
                || item == Items.DIORITE || item == Items.GRANITE || item == Items.ROTTEN_FLESH) {
            return ItemCategory.JUNK;
        }
        if (item == Items.TORCH || item == Items.SOUL_TORCH || item == Items.FLINT_AND_STEEL
                || item == Items.WATER_BUCKET || item == Items.LAVA_BUCKET || item == Items.BUCKET
                || item == Items.COMPASS || item == Items.CLOCK || item == Items.SHEARS
                || item == Items.LEAD || item == Items.ENDER_PEARL || item == Items.TNT) {
            return ItemCategory.UTILITY;
        }
        if (item instanceof BlockItem) return ItemCategory.STONE_BLOCK;
        return ItemCategory.OTHER;
    }

    private static void collectEnchantments(ItemEnchantments enchs, List<String> out) {
        if (enchs == null || enchs.isEmpty()) return;
        for (var entry : enchs.entrySet()) {
            String key = entry.getKey().unwrapKey().map(k -> k.location().getPath()).orElse("");
            int lvl = entry.getIntValue();
            if (lvl <= 0 || key.isEmpty()) continue;
            out.add(translateEnchantment(key, lvl));
        }
    }

    private static String translateEnchantment(String path, int level) {
        String name = switch (path) {
            case "sharpness" -> "Острота";
            case "smite" -> "Небесная кара";
            case "bane_of_arthropods" -> "Бич членистоногих";
            case "knockback" -> "Отдача";
            case "fire_aspect" -> "Заговор огня";
            case "looting" -> "Добыча";
            case "sweeping_edge" -> "Разящий клинок";
            case "efficiency" -> "Эффективность";
            case "silk_touch" -> "Шёлковое касание";
            case "fortune" -> "Удача";
            case "unbreaking" -> "Прочность";
            case "mending" -> "Починка";
            case "protection" -> "Защита";
            case "fire_protection" -> "Огнеупорность";
            case "feather_falling" -> "Невесомость";
            case "blast_protection" -> "Взрывоустойчивость";
            case "projectile_protection" -> "Защита от снарядов";
            case "respiration" -> "Подводное дыхание";
            case "aqua_affinity" -> "Подводник";
            case "thorns" -> "Шипы";
            case "depth_strider" -> "Подводная ходьба";
            case "frost_walker" -> "Ледоход";
            case "soul_speed" -> "Скорость души";
            case "swift_sneak" -> "Проворство";
            case "power" -> "Сила";
            case "punch" -> "Отбрасывание";
            case "flame" -> "Воспламенение";
            case "infinity" -> "Бесконечность";
            case "multishot" -> "Тройной выстрел";
            case "quick_charge" -> "Быстрая перезарядка";
            case "piercing" -> "Пронзающая стрела";
            case "loyalty" -> "Верность";
            case "impaling" -> "Пронзатель";
            case "riptide" -> "Тягун";
            case "channeling" -> "Громовержец";
            case "luck_of_the_sea" -> "Везучий рыбак";
            case "lure" -> "Приманка";
            case "density" -> "Плотность";
            case "breach" -> "Пробивание";
            case "wind_burst" -> "Порыв ветра";
            default -> path.replace('_', ' ');
        };
        if (path.equals("mending") || path.equals("silk_touch") || path.equals("infinity")
                || path.equals("flame") || path.equals("multishot") || path.equals("channeling")
                || path.equals("aqua_affinity")) {
            return name;
        }
        return name + " " + toRoman(level);
    }

    private static String toRoman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(n);
        };
    }
}
