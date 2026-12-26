package com.danil.gregmod;

import com.danil.gregmod.voice.GregVoiceBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.MushroomCow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.ChestBoat;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

public class GregEntity extends PathfinderMob {

    public enum Mode {
        FOLLOW,
        STAY,
        GUARD,
        GO_HOME,
        CHOP_WOOD,
        FISH,
        HUNT_FOOD,
        MINE_ORE,
        SMELT,
        BUILD,
        FARM,
        DELIVERING,
        GO_CONTEXT_POS,
        PICKUP_ITEM,
        GIVE_ITEM,
        BOARD_BOAT,
        CRAFT_BREAD,
        COLLECT_DROPS,
        TAKE_FROM_CONTAINER
    }

    public enum ChestCategory {
        GENERAL("общий"),
        ORE_STONE("руда и камень"),
        WOOD_PLANTS("дерево и растения"),
        FOOD_CROPS("еда и урожай");

        private final String labelRu;

        ChestCategory(String labelRu) {
            this.labelRu = labelRu;
        }

        public String labelRu() {
            return this.labelRu;
        }

        public static ChestCategory fromName(String raw) {
            if (raw == null || raw.isBlank()) return GENERAL;
            try {
                return ChestCategory.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return GENERAL;
            }
        }
    }

    public record GiveItemResult(boolean found, boolean deliveredNow, String itemLabel, int count) {}

    public record EquipResult(boolean ok, boolean alreadyHeld, boolean unequipped, boolean backpackFull, String itemLabel, String slotLabel) {}

    public record UnequipResult(boolean ok, boolean alreadyInBackpack, boolean backpackFull, boolean nothingEquipped, String itemLabel) {}

    public record StoreItemStartResult(boolean started, boolean found, String itemLabel) {}

    public record DropItemResult(boolean dropped, String itemLabel, int count) {}

    public record SmeltStartResult(boolean started, String message) {}

    public record TakeContainerStartResult(boolean started, String message) {}

    public record BuildStartResult(boolean started, String message) {}

    public enum BoardBoatResult {
        MOUNTED,
        APPROACHING,
        ALREADY_IN,
        NO_BOAT,
        NO_SPACE
    }

    public enum CraftBreadResult {
        STARTED,
        NO_WHEAT,
        NO_TABLE
    }

    private record ChestStop(ChestCategory category, BlockPos pos) {}

    public record Waypoint(String name, BlockPos pos, String dim) {}

    public enum OreFilter {
        ANY("любая руда"),
        COAL("уголь"),
        IRON("железо"),
        COPPER("медь"),
        GOLD("золото"),
        REDSTONE("редстоун"),
        LAPIS("лазурит"),
        DIAMOND("алмазы"),
        EMERALD("изумруды"),
        STONE("камень"),
        DEEPSLATE("сланец"),
        DIRT("землю"),
        SAND("песок"),
        GRAVEL("гравий"),
        CLAY("глину");

        private final String labelRu;

        OreFilter(String labelRu) {
            this.labelRu = labelRu;
        }

        public String labelRu() {
            return this.labelRu;
        }

        public boolean isPlainBlock() {
            return this == STONE || this == DEEPSLATE || this == DIRT
                    || this == SAND || this == GRAVEL || this == CLAY;
        }

        public boolean requiresPickaxe() {
            return !isPlainBlock() || this == STONE || this == DEEPSLATE;
        }

        public static OreFilter fromName(String raw) {
            if (raw == null || raw.isBlank()) return ANY;
            try {
                return OreFilter.valueOf(raw.toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return ANY;
            }
        }

        public boolean matches(BlockState state) {
            if (state == null || state.isAir()) return false;
            Block b = state.getBlock();
            return switch (this) {
                case COAL -> b == Blocks.COAL_ORE || b == Blocks.DEEPSLATE_COAL_ORE;
                case IRON -> b == Blocks.IRON_ORE || b == Blocks.DEEPSLATE_IRON_ORE;
                case COPPER -> b == Blocks.COPPER_ORE || b == Blocks.DEEPSLATE_COPPER_ORE;
                case GOLD -> b == Blocks.GOLD_ORE || b == Blocks.DEEPSLATE_GOLD_ORE || b == Blocks.NETHER_GOLD_ORE;
                case REDSTONE -> b == Blocks.REDSTONE_ORE || b == Blocks.DEEPSLATE_REDSTONE_ORE;
                case LAPIS -> b == Blocks.LAPIS_ORE || b == Blocks.DEEPSLATE_LAPIS_ORE;
                case DIAMOND -> b == Blocks.DIAMOND_ORE || b == Blocks.DEEPSLATE_DIAMOND_ORE;
                case EMERALD -> b == Blocks.EMERALD_ORE || b == Blocks.DEEPSLATE_EMERALD_ORE;
                case STONE -> b == Blocks.STONE || b == Blocks.COBBLESTONE
                        || b == Blocks.ANDESITE || b == Blocks.DIORITE || b == Blocks.GRANITE || b == Blocks.TUFF;
                case DEEPSLATE -> b == Blocks.DEEPSLATE || b == Blocks.COBBLED_DEEPSLATE;
                case DIRT -> b == Blocks.DIRT || b == Blocks.GRASS_BLOCK
                        || b == Blocks.COARSE_DIRT || b == Blocks.ROOTED_DIRT || b == Blocks.PODZOL;
                case SAND -> b == Blocks.SAND || b == Blocks.RED_SAND;
                case GRAVEL -> b == Blocks.GRAVEL;
                case CLAY -> b == Blocks.CLAY;
                case ANY -> b == Blocks.COAL_ORE || b == Blocks.DEEPSLATE_COAL_ORE
                        || b == Blocks.IRON_ORE || b == Blocks.DEEPSLATE_IRON_ORE
                        || b == Blocks.COPPER_ORE || b == Blocks.DEEPSLATE_COPPER_ORE
                        || b == Blocks.GOLD_ORE || b == Blocks.DEEPSLATE_GOLD_ORE || b == Blocks.NETHER_GOLD_ORE
                        || b == Blocks.REDSTONE_ORE || b == Blocks.DEEPSLATE_REDSTONE_ORE
                        || b == Blocks.LAPIS_ORE || b == Blocks.DEEPSLATE_LAPIS_ORE
                        || b == Blocks.DIAMOND_ORE || b == Blocks.DEEPSLATE_DIAMOND_ORE
                        || b == Blocks.EMERALD_ORE || b == Blocks.DEEPSLATE_EMERALD_ORE;
            };
        }

        public int targetMineY() {
            return switch (this) {
                case DIAMOND, REDSTONE -> -54;
                case GOLD, DEEPSLATE -> -16;
                case LAPIS -> 0;
                case IRON -> 16;
                case COPPER -> 42;
                case COAL -> 44;
                case EMERALD -> 32;
                case STONE -> 56;
                case CLAY -> 60;
                case DIRT, SAND, GRAVEL -> 64;
                case ANY -> 12;
            };
        }

        public static String oreBlockNameRu(BlockState state) {
            Block b = state.getBlock();
            if (b == Blocks.COAL_ORE || b == Blocks.DEEPSLATE_COAL_ORE) return "уголь";
            if (b == Blocks.IRON_ORE || b == Blocks.DEEPSLATE_IRON_ORE) return "железо";
            if (b == Blocks.COPPER_ORE || b == Blocks.DEEPSLATE_COPPER_ORE) return "медь";
            if (b == Blocks.GOLD_ORE || b == Blocks.DEEPSLATE_GOLD_ORE || b == Blocks.NETHER_GOLD_ORE) return "золото";
            if (b == Blocks.REDSTONE_ORE || b == Blocks.DEEPSLATE_REDSTONE_ORE) return "редстоун";
            if (b == Blocks.LAPIS_ORE || b == Blocks.DEEPSLATE_LAPIS_ORE) return "лазурит";
            if (b == Blocks.DIAMOND_ORE || b == Blocks.DEEPSLATE_DIAMOND_ORE) return "алмазы";
            if (b == Blocks.EMERALD_ORE || b == Blocks.DEEPSLATE_EMERALD_ORE) return "изумруды";
            if (b == Blocks.STONE || b == Blocks.COBBLESTONE || b == Blocks.ANDESITE
                    || b == Blocks.DIORITE || b == Blocks.GRANITE || b == Blocks.TUFF) return "камень";
            if (b == Blocks.DEEPSLATE || b == Blocks.COBBLED_DEEPSLATE) return "сланец";
            if (b == Blocks.DIRT || b == Blocks.GRASS_BLOCK || b == Blocks.COARSE_DIRT
                    || b == Blocks.ROOTED_DIRT || b == Blocks.PODZOL) return "землю";
            if (b == Blocks.SAND || b == Blocks.RED_SAND) return "песок";
            if (b == Blocks.GRAVEL) return "гравий";
            if (b == Blocks.CLAY) return "глину";
            return "руду";
        }
    }

    public static class EchoSpot {
        public BlockPos pos;
        public String dim;
        public String kind; // "DEATH" или "FIGHT"
        public boolean playerLeftArea;
        public long lastCommentTick;

        public EchoSpot(BlockPos pos, String dim, String kind, boolean playerLeftArea, long lastCommentTick) {
            this.pos = pos.immutable();
            this.dim = dim;
            this.kind = kind;
            this.playerLeftArea = playerLeftArea;
            this.lastCommentTick = lastCommentTick;
        }
    }

    public enum BuildJob {
        FLATTEN,
        FLOOR,
        WALLS,
        SPOT_BREAK;

        public static BuildJob fromName(String raw) {
            if (raw == null || raw.isBlank()) return FLATTEN;
            try {
                return BuildJob.valueOf(raw.toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return FLATTEN;
            }
        }
    }

    public enum CropFilter {
        ANY("урожай"),
        WHEAT("пшеница"),
        CARROT("морковь"),
        POTATO("картофель"),
        BEETROOT("свёкла"),
        NETHER_WART("адский нарост");

        private final String labelRu;

        CropFilter(String labelRu) {
            this.labelRu = labelRu;
        }

        public String labelRu() {
            return this.labelRu;
        }

        public static CropFilter fromName(String raw) {
            if (raw == null || raw.isBlank()) return ANY;
            try {
                return CropFilter.valueOf(raw.toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return ANY;
            }
        }
    }

    private enum FarmOp {
        HARVEST,
        PLANT,
        TILL,
        BONEMEAL
    }

    private record FarmTask(BlockPos pos, FarmOp op) {}

    public enum MineStyle {
        AUTO,
        TUNNEL,
        STAIR_DOWN;

        public static MineStyle fromName(String raw) {
            if (raw == null || raw.isBlank()) return AUTO;
            try {
                return MineStyle.valueOf(raw.toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return AUTO;
            }
        }
    }

    public enum DeliveryMode {
        ASK,
        TO_OWNER,
        TO_CHEST,
        KEEP
    }

    public enum RelationshipTrait {
        NONE,
        GENEROUS,
        CHEATER,
        ABUSIVE,
        RECKLESS,
        RELIABLE
    }

    private enum NavStatus {
        MOVING,
        BLOCKED
    }

    private static final EquipmentSlot[] EQUIP_SLOT_MAP = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET,
            EquipmentSlot.MAINHAND,
            EquipmentSlot.OFFHAND
    };

    private UUID ownerUuid;
    private Mode mode = Mode.FOLLOW;
    private DeliveryMode deliveryMode = DeliveryMode.ASK;
    private DeliveryMode activeDeliveryTarget = DeliveryMode.TO_OWNER;
    private BlockPos linkedChestPos = null;
    private final EnumMap<ChestCategory, BlockPos> categoryChests = new EnumMap<>(ChestCategory.class);
    private final Deque<ChestStop> deliveryStops = new ArrayDeque<>();
    private int deliveryStopsVisited = 0;
    private BlockPos homePos = null;
    private ResourceLocation homeDimension = null;
    private boolean awaitingDeliveryChoice = false;
    private boolean syncingEquipment = false;
    private boolean wasInCombat = false;

    // Настроение Грега от -100 (злой/обижен) до +100 (в отличном духе)
    private int mood = 20;

    private final SimpleContainer equipment = new SimpleContainer(GregMenu.EQUIP_SLOTS) {
        @Override
        public boolean stillValid(Player player) {
            return GregEntity.this.isAlive() && GregEntity.this.distanceToSqr(player) <= 64.0;
        }
    };

    private final SimpleContainer inventory = new SimpleContainer(GregMenu.BACKPACK_SLOTS) {
        @Override
        public boolean stillValid(Player player) {
            return GregEntity.this.isAlive() && GregEntity.this.distanceToSqr(player) <= 64.0;
        }
    };

    // =========================================================================
    // ЕДИНАЯ НАВИГАЦИЯ, ОБХОДЫ, АНТИ-ЗАСТРЕВАНИЕ И ЧЁРНЫЙ СПИСОК
    // =========================================================================
    private int repathCooldown = 0;
    private int stuckTicks = 0;
    private Vec3 lastTrackedPos = null;
    private final Deque<BlockPos> returnBreadcrumbs = new ArrayDeque<>();
    private String breadcrumbDim = "";
    private final GregNavigator baritoneNav = new GregNavigator();
    private int failedTargetsInRow = 0;
    private boolean followBlockedNotified = false;
    private int followBlockedTicks = 0;
    private int followRetryCooldown = 0;
    private final Map<BlockPos, Long> unreachableBlocks = new HashMap<>();

    private static final int REPATH_INTERVAL = 20;
    private static final int STUCK_CHECK_INTERVAL = 20;
    private static final int FOLLOW_BLOCKED_GRACE = 100;
    private static final int MAX_FAILED_TARGETS = 4;
    private static final long BLACKLIST_DURATION = 2400L;

    // =========================================================================
    // БОЙ, ЕДА, ИЗНОС, РЕАКЦИИ НА ВЛАДЕЛЬЦА И ОКРУЖЕНИЕ
    // =========================================================================
    private int creeperWarnCooldown = 0;
    private int eatCooldown = 0;
    private int eatNotifyCooldown = 0;
    private int ambientCooldown = 900;
    private int combatTalkCooldown = 0;
    private int hurtTalkCooldown = 0;
    private int friendlyFireCooldown = 0;
    private int ownerHurtCooldown = 0;
    private int ownerHungryCooldown = 0;
    private int ownerSleepCooldown = 0;
    private int gearCommentCooldown = 0;
    private boolean lowDurabilityWarned = false;

    private LivingEntity lastCombatTarget = null;
    private boolean stateInitialized = false;
    private float lastOwnerHealth = 20.0f;
    private boolean lastOwnerAlive = true;
    private boolean lastOwnerSleeping = false;
    private boolean lastWasNight = false;
    private boolean lastWasInCave = false;
    private boolean lastWasNether = false;
    private boolean lastWasEnd = false;
    private int lastGearScore = 0;

    // =========================================================================
    // ДОБЫЧА ДЕРЕВА (FallingTree + расчистка листвы + защита построек)
    // =========================================================================
    private String woodFilter = null;
    private GregCommandParser.ParsedCommand routine = null;
    private long restUntil = 0L;
    private BlockPos treeOrigin = null;
    private BlockPos treeBest = null;
    private int treeCursor = 0;
    private int treeRange = 0;
    public GregCommandParser.ParsedCommand lastRoutine() { return this.routine; }

    private int woodTargetAmount = 0;
    private int woodCollected = 0;
    private BlockPos currentLogPos = null;
    private BlockPos currentLeafPos = null;
    private List<BlockPos> currentTreeLogs = new ArrayList<>();
    private final Set<Item> taskCollectedItems = new HashSet<>();
    private int chopProgress = 0;
    private int chopDuration = 0;
    private int leafProgress = 0;
    private static final int LEAF_BREAK_DURATION = 8;
    private static final int MIN_NATURAL_LEAVES = 4;
    // =========================================================================
    // ДИАЛОГОВАЯ ПАМЯТЬ, ОЧЕРЕДЬ ЗАДАЧ, ЗАБАСТОВКА И СТАТИСТИКА
    // =========================================================================
    private int chatSessionTicks = 0;
    private GregDialogueEngine.PendingTopic pendingTopic = GregDialogueEngine.PendingTopic.NONE;
    private final Deque<GregDialogueEngine.MemoryEvent> recentEvents = new ArrayDeque<>();
    private static final int MAX_MEMORY_EVENTS = 5;
    private static final long MEMORY_TTL_TICKS = 4800L;

    private final Deque<GregCommandParser.ParsedCommand> taskQueue = new ArrayDeque<>();
    private static final int MAX_TASK_QUEUE = 6;
    private static final int MAX_MEMORY_FACTS = 20;
    private final List<String> memoryFacts = new ArrayList<>();
    private int potionCooldown = 0;
    private int tacticalRetreatTicks = 0;
    private int tacticalRetreatCooldown = 0;
    private int lightningCommentCooldown = 0;
    private final Set<UUID> reactedTamedPets = new HashSet<>();
    private int passiveMoodTicks = 0;
    private int lastSafeFoodCount = -1;
    private int askFoodCooldown = 0;
    private int backpackWarnCooldown = 0;
    private int poiCooldown = 0;
    private int hazardCooldown = 0;

    private int treesChoppedTotal = 0;
    private int mobsKilledTotal = 0;
    private int fishCaughtTotal = 0;
    private int ownerHitsCount = 0;
    private int gregDeathsCount = 0;
    private int ownerDeathsSeen = 0;
    private int ownerCheatsCount = 0;

    private int cheatCommentCooldown = 0;
    private int shoutCooldown = 0;
    private int followArrivalCommentCooldown = 0;
    private boolean wasFarInFollow = false;

    private String lastChatKey = "";
    private int repeatCount = 0;
    private int repeatResetTicks = 0;

    // Скрытые черты отношения (без UI-шкал, влияют только на поведение и речь)
    private final EnumMap<RelationshipTrait, Integer> hiddenTraits = new EnumMap<>(RelationshipTrait.class);

    // Пространственная память (место смерти игрока и найденные точки интереса)
    private BlockPos lastDeathPos = null;
    private String lastDeathDim = null;
    private BlockPos lastPoiPos = null;
    private String lastPoiType = null;
    private String lastPoiDim = null;

    // Отслеживание аномалий и рутины игрока
    private Vec3 lastOwnerPos = null;
    private String lastOwnerHandCategory = "";
    private int anomalyCooldown = 0;
    private int ownerRespawnGrace = 0;
    private Vec3 afkCheckPos = null;
    private int ownerAfkTicks = 0;
    private long lastVoiceInteractionTick = -99999L;
    private int afkWarnCooldown = 0;
    private int ownerToolWarnCooldown = 0;
    private int phantomWarnCooldown = 0;
    private int poiScanCooldown = 0;

    // Мозг 4.0: свидетель, торг, дежавю, отскок от крипера, контекстные местоимения
    private int witnessCreeperIgniteCooldown = 0;
    private int witnessVillagerHitCooldown = 0;
    private int witnessCreeperMeleeCooldown = 0;
    private int witnessPassiveHitCooldown = 0;

    private GregCommandParser.ParsedCommand pendingBargainCommand = null;
    private String pendingBargainReason = "";
    private boolean hadCombatWeaponBeforeBargain = false;

    private final List<EchoSpot> echoSpots = new ArrayList<>();
    private float fightStartGregHp = -1.0f;
    private float fightStartOwnerHp = -1.0f;
    private final Deque<Long> recentKillTicks = new ArrayDeque<>();

    private int creeperDashCooldown = 0;
    private int creeperCheckTicks = 0;
    private float creeperCheckOwnerHp = 20.0f;

    private BlockPos lastContextPos = null;
    private String lastContextDim = null;
    private String lastContextLabel = null;
    private long lastContextTick = -99999L;
    private String lastTaskLabel = "просто шёл";
    private BlockPos contextMoveTarget = null;
    private UUID pickupTargetUuid = null;
    private int pickupApproachTicks = 0;
    private String lastPickedUpSummary = "";
    private long lastPickedUpTick = -99999L;

    public record PickupStartResult(boolean found, boolean pickedNow, String replyText, boolean backpackFull) {}

    private int searchCooldown = 0;
    private int deliveryBlockedRetries = 0;
    private long lastAmbientChatTick = -99999L;
    private String lastKilledMobName = "";
    private long lastKilledMobTick = -99999L;

    // =========================================================================
    // ШАХТЁР v1 (MINE_ORE) И АВТО-ФАКЕЛЫ
    // =========================================================================
    private OreFilter currentOreFilter = OreFilter.ANY;
    private int oreTargetAmount = 0;
    private int oresCollected = 0;
    private int oresMinedTotal = 0;
    private BlockPos currentOrePos = null;
    private BlockPos currentOreStandPos = null;
    private final Deque<BlockPos> veinQueue = new ArrayDeque<>();
    private int mineProgress = 0;
    private int mineDuration = 0;
    private int mineApproachTicks = 0;
    private double mineApproachBestDistSq = Double.MAX_VALUE;
    private int mineNoProgressTicks = 0;
    private final Set<BlockPos> mineUnreachable = new HashSet<>();
    private int mineWeakWarnCooldown = 0;
    private int mineLavaWarnCooldown = 0;
    private int mineValuableWarnCooldown = 0;

    private MineStyle mineStyle = MineStyle.AUTO;
    private Direction mineDir = Direction.NORTH;
    private int mineTargetY = 12;
    private boolean tunnelActive = false;
    private BlockPos tunnelCursor = null;
    private BlockPos currentTunnelBlock = null;
    private int tunnelStepsDug = 0;
    private int tunnelTurnsInRow = 0;
    private int tunnelCursorApproachTicks = 0;
    private int mineTunnelCommentCooldown = 0;
    private static final int MAX_TUNNEL_STEPS = 250;

    // Шахтёр v3: рейс на разгрузку в сундук при полном рюкзаке, крафт факелов, атмосфера шахты
    private boolean mineResumePending = false;
    private int mineTripCount = 0;
    private int resumeTarget = 0;
    private int resumeCollected = 0;
    private int resumeTrips = 0;
    private int resumeSteps = 0;
    private int resumeAtmoFlags = 0;
    private OreFilter resumeFilter = OreFilter.ANY;
    private MineStyle resumeStyle = MineStyle.AUTO;
    private boolean resumeTunnelActive = false;
    private Direction resumeDir = Direction.NORTH;
    private BlockPos resumeCursor = null;
    private BlockPos mineReturnPos = null;
    private int mineReturnTicks = 0;
    private int torchCraftCooldown = 0;
    private int mineAtmoCooldown = 600;
    private int mineAtmoFlags = 0;
    private static final int ATMO_BEDROCK = 1;
    private static final int ATMO_DEEPSLATE = 2;
    private static final int ATMO_DEEPDARK = 4;
    private static final int ATMO_ANCIENT = 8;
    private static final int ATMO_SPAWNER = 16;
    private static final int ATMO_GEODE = 32;
    private static final int ATMO_STORM = 64;
    private static final int ATMO_RAIN = 128;
    private static final int ATMO_NIGHT = 256;

    private boolean autoTorchesEnabled = true;
    private int torchPlaceCooldown = 0;
    private int torchEmptyWarnCooldown = 0;
    private int torchCommentCooldown = 0;

    // =========================================================================
    // РЫБАЛКА
    // =========================================================================
    private static final EntityDataAccessor<Boolean> DATA_FISHING_CAST =
            SynchedEntityData.defineId(GregEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<BlockPos> DATA_FISHING_WATER_POS =
            SynchedEntityData.defineId(GregEntity.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Boolean> DATA_FISHING_BITING =
            SynchedEntityData.defineId(GregEntity.class, EntityDataSerializers.BOOLEAN);

    private int fishTargetAmount = 0;
    private int fishCaught = 0;
    private int fishActualFishCaught = 0;
    private BlockPos fishingStandPos = null;
    private BlockPos fishingWaterPos = null;
    private boolean fishingLineCast = false;
    private int fishingWaitTicks = 0;
    private int fishingBiteTicks = 0;
    private int preFishingMainHandSlot = -1;
    private ItemStack preFishingMainHandSnapshot = ItemStack.EMPTY;

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_FISHING_CAST, false);
        builder.define(DATA_FISHING_WATER_POS, BlockPos.ZERO);
        builder.define(DATA_FISHING_BITING, false);
    }

    private void syncFishingVisuals() {
        if (this.level().isClientSide) return;
        this.entityData.set(DATA_FISHING_CAST, this.fishingLineCast && this.fishingWaterPos != null);
        this.entityData.set(DATA_FISHING_WATER_POS, this.fishingWaterPos != null ? this.fishingWaterPos : BlockPos.ZERO);
        this.entityData.set(DATA_FISHING_BITING, this.fishingBiteTicks > 0);
    }

    public boolean isFishingLineCastSynced() {
        return this.entityData.get(DATA_FISHING_CAST);
    }

    public BlockPos getFishingWaterPosSynced() {
        return this.entityData.get(DATA_FISHING_WATER_POS);
    }

    public boolean isFishingBitingSynced() {
        return this.entityData.get(DATA_FISHING_BITING);
    }

    // =========================================================================
    // ДОБЫЧА ЕДЫ / ОХОТА (HUNT_FOOD)
    // =========================================================================
    private int foodTargetAmount = 0;
    private int foodCollected = 0;
    private int foodHuntedTotal = 0;
    private UUID currentPreyUuid = null;
    private BlockPos currentBerryPos = null;
    private int huntAttackCooldown = 0;
    private int huntLootWaitTicks = 0;
    private int huntStaleTicks = 0;
    private int huntBerryCommentCooldown = 0;
    private final Set<UUID> unreachablePrey = new HashSet<>();
    private final Set<UUID> unreachableDrops = new HashSet<>();

    // =========================================================================
    // ЖЕЗЛ ГРЕГА, ПЕЧЬ (SMELT) И МИНИ-СТРОИТЕЛЬ ПО ЗОНЕ (BUILD)
    // =========================================================================
    private BlockPos linkedFurnacePos = null;
    private BlockPos activeSmeltFurnacePos = null;
    private BlockPos zonePos1 = null;
    private BlockPos zonePos2 = null;
    private ResourceLocation zoneDimension = null;

    private boolean takeFromFurnaceMode = false;
    private String takeItemQuery = null;
    private int takeRequestedAmount = 0;
    private final Deque<BlockPos> takeStops = new ArrayDeque<>();
    private int takeItemsCollected = 0;
    private final Map<String, Integer> takeSummaryCounts = new LinkedHashMap<>();
    private int takeApproachTicks = 0;
    private boolean executingQueuedStep = false;

    private int smeltItemsDone = 0;
    private int smeltIdleTicks = 0;
    private boolean smeltWarnedNoFuel = false;

    private BuildJob buildJob = BuildJob.FLATTEN;
    private boolean buildPreferFence = false;
    private String buildMaterialQuery = null;
    private Block buildChosenBlock = null;
    private int buildWallHeight = 3;
    private BlockPos buildMin = null;
    private BlockPos buildMax = null;
    private int buildTargetY = 64;
    private BlockPos currentBuildBlock = null;
    private int buildProgress = 0;
    private int buildDuration = 0;
    private int buildBlocksDone = 0;
    private final Set<BlockPos> buildSkipped = new HashSet<>();
    private final List<BlockPos> spotBreakTargets = new ArrayList<>();
    private BuildTask activeBuildTask = null;
    private BlockPos activeBuildStandPos = null;
    private int buildApproachTicks = 0;
    private boolean buildStandRetried = false;

    // =========================================================================
    // ФЕРМЕР (FARM)
    // =========================================================================
    private CropFilter currentCropFilter = CropFilter.ANY;
    private int farmTargetAmount = 0;
    private int cropsHarvested = 0;
    private int cropsHarvestedTotal = 0;
    private int farmActionsDone = 0;
    private int farmBonemealUsed = 0;
    private int farmBonemealCooldown = 0;
    private int farmBonemealChatCooldown = 0;
    private BlockPos farmOrigin = null;
    private boolean farmTriedOwnerArea = false;
    private FarmTask activeFarmTask = null;
    private BlockPos activeFarmStandPos = null;
    private int farmApproachTicks = 0;
    private int farmWorkCooldown = 0;
    private boolean farmStandRetried = false;
    private final Set<BlockPos> farmSkipped = new HashSet<>();

    // =========================================================================
    // ЩИТ, ДАЛЬНИЙ БОЙ, ВЫДАЧА ПРЕДМЕТОВ, ВЗАИМОВЫРУЧКА, ПРОСТОЙ, ЛОДКИ, ХЛЕБ
    // =========================================================================
    private int shieldDisabledTicks = 0;
    private int shieldHoldTicks = 0;
    private int shieldBlockTalkCooldown = 0;
    private int rangedTalkCooldown = 0;
    private int rangedNoArrowsCooldown = 0;

    private String giveItemKey = null;
    private String giveItemRaw = null;
    private int giveItemAmount = 0;
    private int giveItemApproachTicks = 0;
    private int mutualAidCooldown = 0;
    private boolean mutualAidApproaching = false;
    private int mutualAidApproachTicks = 0;

    private BlockPos stayAnchorPos = null;
    private int idleBehaviorCooldown = 140;
    private BlockPos idleWalkTarget = null;
    private int idleWalkTimeout = 0;
    private Vec3 idleLookPos = null;
    private int idleLookTicks = 0;
    private int ownerBuildActions = 0;
    private int ownerDigActions = 0;
    private int ownerFarmActions = 0;
    private long ownerLastActivityTick = 0L;
    private long ownerLastBuildTick = 0L;
    private BlockPos ownerLastBuildPos = null;
    private int activityCommentCooldown = 400;
    private int coolItemCommentCooldown = 600;
    private String currentOwnerActivityLabel = "";

    private boolean allowBoatMount = false;
    private UUID targetBoatUuid = null;
    private int boatApproachTicks = 0;

    private BlockPos craftTablePos = null;
    private int craftApproachTicks = 0;

    // Именованные метки и осведомлённость о мире (эффекты, рейд, боссы, структуры, проигрыватель)
    private final LinkedHashMap<String, Waypoint> namedWaypoints = new LinkedHashMap<>();
    private int ownerEffectCommentCooldown = 0;
    private int raidBossCommentCooldown = 0;
    private int structureCommentCooldown = 0;
    private int jukeboxCommentCooldown = 0;
    private String lastCommentedStructure = "";
    private String activeStructureLabel = "";
    private boolean jukeboxDancing = false;
    private String nearbyJukeboxSong = "";

    // Проводник, достижения, напоминалки, сбор дропа
    private int advancementCommentCooldown = 0;
    private boolean guideWaitEnabled = false;
    private int guideWaitAnnounceCooldown = 0;
    private int guideWaitingTicks = 0;

    private static final class GregReminder {
        int ticksLeft;
        final String text;

        GregReminder(int ticksLeft, String text) {
            this.ticksLeft = ticksLeft;
            this.text = text;
        }
    }

    private final List<GregReminder> activeReminders = new ArrayList<>();
    private UUID collectCurrentUuid = null;
    private int collectApproachTicks = 0;
    private int collectTotalPicked = 0;
    private final Set<UUID> collectSkipped = new HashSet<>();

    private record FishingSpot(BlockPos standPos, BlockPos waterPos) {}

    private record OreTarget(BlockPos orePos, BlockPos standPos) {}

    public GregEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setCustomName(Component.literal("Грег"));
        this.setCustomNameVisible(true);
        this.setPersistenceRequired();

        for (EquipmentSlot slot : EQUIP_SLOT_MAP) {
            this.setDropChance(slot, 0.0f);
        }

        this.equipment.addListener(ignored -> {
            if (!this.syncingEquipment) {
                this.lowDurabilityWarned = false;
                syncEquipmentToEntity();
            }
        });

        if (this.getNavigation() instanceof GroundPathNavigation groundNav) {
            groundNav.setCanOpenDoors(true);
            groundNav.setCanPassDoors(true);
        }
    }

    private void syncEquipmentToEntity() {
        if (this.syncingEquipment) return;
        this.syncingEquipment = true;
        try {
            for (int i = 0; i < EQUIP_SLOT_MAP.length; i++) {
                this.setItemSlot(EQUIP_SLOT_MAP[i], this.equipment.getItem(i).copy());
            }
        } finally {
            this.syncingEquipment = false;
        }
    }

    private void syncEntityToEquipment() {
        if (this.syncingEquipment) return;
        this.syncingEquipment = true;
        try {
            for (int i = 0; i < EQUIP_SLOT_MAP.length; i++) {
                this.equipment.setItem(i, this.getItemBySlot(EQUIP_SLOT_MAP[i]).copy());
            }
            this.equipment.setChanged();
        } finally {
            this.syncingEquipment = false;
        }
    }

    private void chat(Player owner, String message) {
        if (owner != null && message != null && !message.isEmpty()) {
            owner.displayClientMessage(Component.literal("<Грег> " + message), false);
        }
    }

    public void chatToOwner(Player owner, String message) {
        chat(owner, message);
    }

    public void chatAmbientToOwner(Player owner, String message) {
        if (owner == null || message == null || message.isEmpty() || isInVoiceConversation()) {
            return;
        }
        long now = this.level().getGameTime();
        if (now - this.lastAmbientChatTick < 30L) {
            return;
        }
        this.lastAmbientChatTick = now;
        chat(owner, message);
    }

    public String getRecentKilledMobSummary() {
        if (this.lastKilledMobName == null || this.lastKilledMobName.isEmpty()) {
            return "";
        }
        long elapsed = this.level().getGameTime() - this.lastKilledMobTick;
        if (elapsed < 0L || elapsed > 900L) {
            return "";
        }
        return this.lastKilledMobName;
    }

    public void adjustMood(int delta) {
        this.mood = Math.max(-100, Math.min(100, this.mood + delta));
    }

    public void setMood(int mood) {
        this.mood = Math.max(-100, Math.min(100, mood));
    }

    public int getMood() {
        return this.mood;
    }

    public boolean isOnStrike() {
        return this.mood <= -50;
    }

    public void openChatSession(int ticks) {
        this.chatSessionTicks = Math.max(this.chatSessionTicks, ticks);
    }

    public boolean isInChatSession() {
        return this.chatSessionTicks > 0;
    }

    public GregDialogueEngine.PendingTopic getPendingTopic() {
        return this.pendingTopic;
    }

    public void setPendingTopic(GregDialogueEngine.PendingTopic topic) {
        this.pendingTopic = topic == null ? GregDialogueEngine.PendingTopic.NONE : topic;
    }

    public void recordEvent(GregDialogueEngine.EventType type, String detail) {
        long now = this.level().getGameTime();
        this.recentEvents.addLast(new GregDialogueEngine.MemoryEvent(type, detail == null ? "" : detail, now));
        while (this.recentEvents.size() > MAX_MEMORY_EVENTS) {
            this.recentEvents.removeFirst();
        }
    }

    public GregDialogueEngine.MemoryEvent getLatestMemoryEvent() {
        cleanupExpiredEvents();
        return this.recentEvents.peekLast();
    }

    private void cleanupExpiredEvents() {
        long now = this.level().getGameTime();
        while (!this.recentEvents.isEmpty() && now - this.recentEvents.peekFirst().gameTime() > MEMORY_TTL_TICKS) {
            this.recentEvents.removeFirst();
        }
    }

    public void setQueuedTask(GregCommandParser.ParsedCommand task) {
        this.taskQueue.clear();
        GregCommandParser.ParsedCommand cur = task;
        while (cur != null && this.taskQueue.size() < MAX_TASK_QUEUE) {
            this.taskQueue.addLast(cur);
            cur = cur.queuedCommand();
        }
    }

    public boolean enqueueTask(GregCommandParser.ParsedCommand task) {
        if (task == null || this.taskQueue.size() >= MAX_TASK_QUEUE) {
            return false;
        }
        this.taskQueue.addLast(task);
        return true;
    }

    public int getTaskQueueSize() {
        return this.taskQueue.size();
    }

    public void clearQueuedTask() {
        this.taskQueue.clear();
    }

    public int rememberFact(String rawFact) {
        if (rawFact == null) return -1;
        String clean = rawFact.replaceAll("\\s+", " ").trim();
        if (clean.isEmpty()) return -1;
        if (clean.length() > 90) clean = clean.substring(0, 90).trim();
        for (String existing : this.memoryFacts) {
            if (existing.equalsIgnoreCase(clean)) {
                return 0; // already known
            }
        }
        if (this.memoryFacts.size() >= MAX_MEMORY_FACTS) {
            this.memoryFacts.remove(0);
        }
        this.memoryFacts.add(clean);
        return 1; // added
    }

    public List<String> getMemoryFacts() {
        return java.util.Collections.unmodifiableList(this.memoryFacts);
    }

    public String forgetFact(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) return null;
        String q = rawQuery.trim().toLowerCase(java.util.Locale.ROOT);
        if ("all".equals(q)) {
            if (this.memoryFacts.isEmpty()) return null;
            this.memoryFacts.clear();
            return "ALL";
        }
        for (int i = this.memoryFacts.size() - 1; i >= 0; i--) {
            String f = this.memoryFacts.get(i);
            if (f.toLowerCase(java.util.Locale.ROOT).contains(q)) {
                this.memoryFacts.remove(i);
                return f;
            }
        }
        return null;
    }

    public String getMemoryFactsForAi() {
        if (this.memoryFacts.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = Math.max(0, this.memoryFacts.size() - 15); i < this.memoryFacts.size(); i++) {
            String f = this.memoryFacts.get(i);
            if (sb.length() + f.length() + 2 > 380) break;
            if (!sb.isEmpty()) sb.append("; ");
            sb.append(f);
        }
        return sb.toString();
    }

    public String describeBackpackCompactForAi(int maxItems) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (st.isEmpty() || isGregWand(st)) continue;
            counts.merge(st.getHoverName().getString(), st.getCount(), Integer::sum);
        }
        if (counts.isEmpty()) return "пусто";
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        List<String> parts = new ArrayList<>();
        int lim = Math.min(maxItems, sorted.size());
        for (int i = 0; i < lim; i++) {
            var e = sorted.get(i);
            parts.add(e.getValue() > 1 ? (e.getKey() + " x" + e.getValue()) : e.getKey());
        }
        if (sorted.size() > lim) {
            parts.add("+" + (sorted.size() - lim));
        }
        return String.join(", ", parts);
    }

    private void announceTaskOrReminder(Player owner, String chatMessage, String voiceEventSummary) {
        if (owner != null && GregVoiceBridge.trySpeakInitiative(owner.getUUID(), voiceEventSummary)) {
            return;
        }
        chat(owner, chatMessage);
    }

    public boolean canAskForFood() { return this.askFoodCooldown <= 0; }
    public void resetAskFoodCooldown() { this.askFoodCooldown = 2400; }
    public boolean canWarnBackpackFull() { return this.backpackWarnCooldown <= 0; }
    public void resetBackpackWarnCooldown() { this.backpackWarnCooldown = 2400; }
    public boolean canCommentPoi() { return this.poiCooldown <= 0; }
    public void resetPoiCooldown() { this.poiCooldown = 2400; }
    public boolean canWarnHazard() { return this.hazardCooldown <= 0; }
    public void resetHazardCooldown() { this.hazardCooldown = 900; }

    public boolean canCommentCheat() { return this.cheatCommentCooldown <= 0; }
    public void resetCheatCommentCooldown() { this.cheatCommentCooldown = 100; }
    public void incrementOwnerCheatsCount() { this.ownerCheatsCount++; }
    public boolean canCommentShout() { return this.shoutCooldown <= 0; }
    public void resetShoutCooldown() { this.shoutCooldown = 200; }

    public int trackChatRepeat(String key) {
        if (key == null || key.isEmpty()) {
            return 1;
        }
        if (this.repeatResetTicks > 0 && key.equals(this.lastChatKey)) {
            this.repeatCount++;
        } else {
            this.lastChatKey = key;
            this.repeatCount = 1;
        }
        this.repeatResetTicks = 600;
        return this.repeatCount;
    }

    public boolean hasRecentEvent(GregDialogueEngine.EventType type) {
        cleanupExpiredEvents();
        for (GregDialogueEngine.MemoryEvent ev : this.recentEvents) {
            if (ev.type() == type) {
                return true;
            }
        }
        return false;
    }

    public boolean hasValuablesInBackpack() {
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (st.isEmpty()) continue;
            if (st.is(Items.DIAMOND) || st.is(Items.DIAMOND_BLOCK)
                    || st.is(Items.EMERALD) || st.is(Items.EMERALD_BLOCK)
                    || st.is(Items.GOLD_INGOT) || st.is(Items.GOLD_BLOCK)
                    || st.is(Items.NETHERITE_INGOT)) {
                return true;
            }
        }
        return false;
    }

    public void syncSafeFoodCount() {
        this.lastSafeFoodCount = countSafeFoodItems();
    }

    public void addTrait(RelationshipTrait trait, int delta) {
        if (trait == null || trait == RelationshipTrait.NONE || delta == 0) return;
        int next = Math.max(0, Math.min(100, this.hiddenTraits.getOrDefault(trait, 0) + delta));
        this.hiddenTraits.put(trait, next);
    }

    public RelationshipTrait getDominantTrait() {
        RelationshipTrait best = RelationshipTrait.NONE;
        int bestVal = 2; // порог >= 3
        for (RelationshipTrait t : RelationshipTrait.values()) {
            if (t == RelationshipTrait.NONE) continue;
            int val = this.hiddenTraits.getOrDefault(t, 0);
            if (val > bestVal) {
                bestVal = val;
                best = t;
            }
        }
        return best;
    }

    public void recordDeathPos(BlockPos pos, String dim) {
        this.lastDeathPos = pos == null ? null : pos.immutable();
        this.lastDeathDim = dim;
    }

    public void recordPoi(BlockPos pos, String type, String dim) {
        this.lastPoiPos = pos == null ? null : pos.immutable();
        this.lastPoiType = type;
        this.lastPoiDim = dim;
    }

    public BlockPos getLastDeathPos() { return this.lastDeathPos; }
    public String getLastDeathDim() { return this.lastDeathDim; }
    public BlockPos getLastPoiPos() { return this.lastPoiPos; }
    public String getLastPoiType() { return this.lastPoiType; }
    public String getLastPoiDim() { return this.lastPoiDim; }

    public Vec3 getLastOwnerPos() { return this.lastOwnerPos; }
    public void setLastOwnerPos(Vec3 pos) { this.lastOwnerPos = pos; }
    public String getLastOwnerHandCategory() { return this.lastOwnerHandCategory; }
    public void setLastOwnerHandCategory(String cat) { this.lastOwnerHandCategory = cat == null ? "" : cat; }
    public boolean canWarnAnomaly() { return this.anomalyCooldown <= 0 && this.ownerRespawnGrace <= 0; }
    public void resetAnomalyCooldown() { this.anomalyCooldown = 300; }

    public Vec3 getAfkCheckPos() { return this.afkCheckPos; }
    public void setAfkCheckPos(Vec3 pos) { this.afkCheckPos = pos; }
    public int getOwnerAfkTicks() { return this.ownerAfkTicks; }
    public void addOwnerAfkTicks(int delta) { this.ownerAfkTicks += delta; }
    public void resetOwnerAfkTicks() { this.ownerAfkTicks = 0; }
    public boolean isVoiceActiveNow() {
        return this.ownerUuid != null && GregVoiceBridge.isVoiceInteractionActive(this.ownerUuid);
    }
    public boolean isRecentlyTalkingWithOwner() {
        return this.isInChatSession()
                || isVoiceActiveNow()
                || (this.level().getGameTime() - this.lastVoiceInteractionTick <= 1200L);
    }
    public boolean isInVoiceConversation() {
        return this.ownerUuid != null
                && (GregVoiceBridge.isVoiceSessionOpen(this.ownerUuid)
                || (this.level().getGameTime() - this.lastVoiceInteractionTick <= 1200L));
    }
    public void clearVoiceConversationCooldown() {
        this.lastVoiceInteractionTick = -99999L;
    }

    public boolean canWarnAfk() { return this.afkWarnCooldown <= 0; }
    public void resetAfkWarnCooldown() { this.afkWarnCooldown = 3600; }
    public boolean canWarnOwnerTool() { return this.ownerToolWarnCooldown <= 0; }
    public void resetOwnerToolWarnCooldown() { this.ownerToolWarnCooldown = 2400; }
    public boolean canWarnPhantoms() { return this.phantomWarnCooldown <= 0; }
    public void resetPhantomWarnCooldown() { this.phantomWarnCooldown = 4800; }
    public boolean canScanPoi() { return this.poiScanCooldown <= 0; }
    public void resetPoiScanCooldown() { this.poiScanCooldown = 80; }

    // Мозг 4.0: свидетель
    public boolean canWitnessCreeperIgnite() { return this.witnessCreeperIgniteCooldown <= 0; }
    public void resetWitnessCreeperIgnite() { this.witnessCreeperIgniteCooldown = 400; }
    public boolean canWitnessVillagerHit() { return this.witnessVillagerHitCooldown <= 0; }
    public void resetWitnessVillagerHit() { this.witnessVillagerHitCooldown = 400; }
    public boolean canWitnessCreeperMelee() { return this.witnessCreeperMeleeCooldown <= 0; }
    public void resetWitnessCreeperMelee() { this.witnessCreeperMeleeCooldown = 360; }
    public boolean canWitnessPassiveHit() { return this.witnessPassiveHitCooldown <= 0; }
    public void resetWitnessPassiveHit() { this.witnessPassiveHitCooldown = 420; }

    // Мозг 4.0: торг
    public void setPendingBargain(GregCommandParser.ParsedCommand cmd, String reason) {
        this.pendingBargainCommand = cmd;
        this.pendingBargainReason = reason == null ? "" : reason;
        this.hadCombatWeaponBeforeBargain = hasCombatWeapon();
    }

    public GregCommandParser.ParsedCommand getPendingBargainCommand() { return this.pendingBargainCommand; }
    public String getPendingBargainReason() { return this.pendingBargainReason; }

    public void clearPendingBargain() {
        this.pendingBargainCommand = null;
        this.pendingBargainReason = "";
    }

    public boolean hasCombatWeapon() {
        ItemStack main = this.getMainHandItem();
        if (main.isEmpty()) return false;
        Item item = main.getItem();
        return item instanceof SwordItem
                || item instanceof AxeItem
                || item instanceof TridentItem
                || item instanceof BowItem
                || item instanceof CrossbowItem;
    }

    public boolean hasAnyArmor() {
        for (int i = 0; i < 4; i++) {
            if (!this.equipment.getItem(i).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    // Мозг 4.0: дежавю
    public List<EchoSpot> getEchoSpots() {
        return this.echoSpots;
    }

    public void recordEchoSpot(BlockPos pos, String dim, String kind) {
        if (pos == null || dim == null || kind == null) return;
        long now = this.level().getGameTime();
        for (EchoSpot spot : this.echoSpots) {
            if (dim.equals(spot.dim) && spot.pos.distSqr(pos) <= 22.0 * 22.0) {
                spot.pos = pos.immutable();
                spot.kind = kind;
                spot.playerLeftArea = false;
                spot.lastCommentTick = now;
                return;
            }
        }
        this.echoSpots.add(new EchoSpot(pos, dim, kind, false, now));
        while (this.echoSpots.size() > 5) {
            this.echoSpots.remove(0);
        }
    }

    // Мозг 4.0: короткий контекст и режимы местоимений
    public void setContextPos(BlockPos pos, String dim, String label) {
        if (pos == null || dim == null) return;
        this.lastContextPos = pos.immutable();
        this.lastContextDim = dim;
        this.lastContextLabel = label == null ? "эта точка" : label;
        this.lastContextTick = this.level().getGameTime();
    }

    public BlockPos getFreshContextPos() {
        if (this.lastContextPos == null) return null;
        if (this.level().getGameTime() - this.lastContextTick > 1800L) return null;
        return this.lastContextPos;
    }

    public String getLastContextDim() { return this.lastContextDim; }
    public String getLastContextLabel() { return this.lastContextLabel == null ? "эта точка" : this.lastContextLabel; }
    public String getLastTaskLabel() { return this.lastTaskLabel; }

    public void startGoContextPos(BlockPos pos) {
        startGoContextPos(pos, false);
    }

    public void startGoContextPos(BlockPos pos, boolean guideWithOwner) {
        if (this.isPassenger()) {
            this.stopRiding();
        }
        clearCurrentChopTarget();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        resetNavigationState();
        this.guideWaitEnabled = guideWithOwner;
        this.guideWaitingTicks = 0;
        this.contextMoveTarget = pos.immutable();
        this.lastTaskLabel = "шёл к «" + getLastContextLabel() + "»";
        this.mode = Mode.GO_CONTEXT_POS;
    }

    public void startPickupItem(ItemEntity item) {
        if (this.isPassenger()) {
            this.stopRiding();
        }
        clearCurrentChopTarget();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        resetNavigationState();
        this.pickupTargetUuid = item.getUUID();
        this.pickupApproachTicks = 200;
        this.lastTaskLabel = "подбирал лут";
        this.mode = Mode.PICKUP_ITEM;
    }

    public String getRecentPickupSummary() {
        if (this.lastPickedUpSummary.isEmpty()) return "";
        if (this.level().getGameTime() - this.lastPickedUpTick > 600L) return "";
        return this.lastPickedUpSummary;
    }

    public PickupStartResult startPickupDroppedItem(Player owner, String itemQuery) {
        if (this.isPassenger()) {
            this.stopRiding();
        }
        String q = (itemQuery == null || itemQuery.isBlank()) ? null : itemQuery.trim();
        // If player didn't name a specific item, prioritize the exact dropped item in their crosshair!
        if (q == null && owner instanceof net.minecraft.server.level.ServerPlayer sp) {
            ItemEntity looked = GregWorldSense.findLookedDroppedItem(sp, 14.0, 14.0 * 14.0);
            if (looked != null) {
                if (this.distanceToSqr(looked) <= 9.0) {
                    return completePickupItem(owner, looked, false);
                }
                startPickupItem(looked);
                GregItemCatalog.ItemInfo info = GregItemCatalog.inspect(looked.getItem());
                return new PickupStartResult(true, false, GregSpeech.pickupItemStartNamed(info.describeDetailed()), false);
            }
        }
        List<ItemEntity> candidates = new ArrayList<>();
        if (owner != null) {
            candidates.addAll(this.level().getEntitiesOfClass(
                    ItemEntity.class,
                    owner.getBoundingBox().inflate(14.0),
                    e -> e.isAlive() && !e.getItem().isEmpty()
                            && !isGregWand(e.getItem())
                            && (q == null || GregItemCatalog.matchesQuery(e.getItem(), q))
            ));
        }
        if (candidates.isEmpty()) {
            candidates.addAll(this.level().getEntitiesOfClass(
                    ItemEntity.class,
                    this.getBoundingBox().inflate(14.0),
                    e -> e.isAlive() && !e.getItem().isEmpty()
                            && !isGregWand(e.getItem())
                            && (q == null || GregItemCatalog.matchesQuery(e.getItem(), q))
            ));
        }
        if (candidates.isEmpty()) {
            return new PickupStartResult(false, false, q == null ? GregSpeech.pronounNoItem() : GregSpeech.pickupItemNotFound(q), false);
        }
        candidates.sort(Comparator.comparingDouble(e -> owner != null ? e.distanceToSqr(owner) : this.distanceToSqr(e)));
        ItemEntity best = candidates.get(0);
        if (this.distanceToSqr(best) <= 9.0) {
            return completePickupItem(owner, best, false);
        }
        startPickupItem(best);
        GregItemCatalog.ItemInfo info = GregItemCatalog.inspect(best.getItem());
        return new PickupStartResult(true, false, GregSpeech.pickupItemStartNamed(info.describeDetailed()), false);
    }

    private PickupStartResult completePickupItem(Player owner, ItemEntity item, boolean announceInChat) {
        this.getNavigation().stop();
        ItemStack stack = item.getItem().copy();
        GregItemCatalog.ItemInfo info = GregItemCatalog.inspect(stack);
        int originalCount = stack.getCount();

        // Picked-up items ALWAYS go to the 27-slot backpack (never auto-equipped!)
        ItemStack rem = this.inventory.addItem(stack);
        int pickedCount = originalCount - rem.getCount();
        boolean partialFull = !rem.isEmpty();
        if (rem.isEmpty()) {
            item.discard();
        } else {
            item.setItem(rem);
        }
        this.inventory.setChanged();
        syncSafeFoodCount();
        this.playSound(SoundEvents.ITEM_PICKUP, 0.7f, 1.0f);
        this.swing(InteractionHand.MAIN_HAND);

        String reply;
        if (pickedCount <= 0) {
            reply = GregSpeech.pickupItemBackpackFull(info.describeDetailed());
        } else {
            this.lastPickedUpSummary = info.describeDetailed();
            this.lastPickedUpTick = this.level().getGameTime();
            if (info.foodSafe()) {
                adjustMood(3);
                reply = GregSpeech.pickupDoneFood(info.displayName(), pickedCount);
            } else if (info.category() == GregItemCatalog.ItemCategory.FOOD_HARMFUL) {
                reply = GregSpeech.pickupDoneHarmfulFood(info.displayName());
            } else if (info.valuable()) {
                adjustMood(4);
                reply = GregSpeech.pickupDoneValuable(info.describeDetailed());
            } else if (info.category() == GregItemCatalog.ItemCategory.WEAPON
                    || info.category() == GregItemCatalog.ItemCategory.RANGED
                    || info.category() == GregItemCatalog.ItemCategory.TOOL
                    || info.category() == GregItemCatalog.ItemCategory.SHIELD
                    || info.category() == GregItemCatalog.ItemCategory.ARMOR) {
                reply = GregSpeech.pickupDoneGear(info.describeDetailed());
            } else {
                reply = GregSpeech.pickupDoneGeneric(info.displayName(), pickedCount);
            }
            if (partialFull) {
                reply += " " + GregSpeech.pickupItemBackpackFull(info.displayName());
            }
            recordEvent(GregDialogueEngine.EventType.PICKED_UP_ITEM, info.describeDetailed());
        }

        this.pickupTargetUuid = null;
        if (this.mode == Mode.PICKUP_ITEM && !runQueuedTaskIfAny(owner)) {
            this.mode = Mode.FOLLOW;
        }
        if (announceInChat) {
            chat(owner, reply);
        }
        return new PickupStartResult(pickedCount > 0, true, reply, partialFull);
    }

    public boolean isAutoTorchesEnabled() {
        return this.autoTorchesEnabled;
    }

    public void setAutoTorchesEnabled(boolean enabled) {
        this.autoTorchesEnabled = enabled;
    }

    public boolean hasAxe() {
        if (this.getMainHandItem().getItem() instanceof AxeItem) {
            return true;
        }
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!st.isEmpty() && st.getItem() instanceof AxeItem) {
                return true;
            }
        }
        return false;
    }

    private boolean ensureAxeEquipped() {
        BlockState oakLog = Blocks.OAK_LOG.defaultBlockState();
        ItemStack current = this.getMainHandItem();
        float bestSpeed = (current.getItem() instanceof AxeItem) ? current.getDestroySpeed(oakLog) : -1.0f;
        int bestSlot = -1;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack candidate = this.inventory.getItem(i);
            if (!candidate.isEmpty() && candidate.getItem() instanceof AxeItem) {
                float speed = candidate.getDestroySpeed(oakLog);
                if (speed > bestSpeed) {
                    bestSpeed = speed;
                    bestSlot = i;
                }
            }
        }
        if (bestSlot == -1) {
            return current.getItem() instanceof AxeItem;
        }
        ItemStack prevMain = this.equipment.getItem(4).copy();
        ItemStack axeCopy = this.inventory.getItem(bestSlot).copy();
        this.inventory.setItem(bestSlot, prevMain);
        this.inventory.setChanged();
        this.equipment.setItem(4, axeCopy);
        syncSafeFoodCount();
        syncGearScore();
        return true;
    }

    public boolean hasPickaxe() {
        if (this.getMainHandItem().getItem() instanceof PickaxeItem) {
            return true;
        }
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!st.isEmpty() && st.getItem() instanceof PickaxeItem) {
                return true;
            }
        }
        return false;
    }

    public int countTorches() {
        int total = 0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!st.isEmpty() && (st.is(Items.TORCH) || st.is(Items.SOUL_TORCH))) {
                total += st.getCount();
            }
        }
        ItemStack offhand = this.equipment.getItem(5);
        if (!offhand.isEmpty() && (offhand.is(Items.TORCH) || offhand.is(Items.SOUL_TORCH))) {
            total += offhand.getCount();
        }
        return total;
    }

    public boolean hasTorches() {
        return countTorches() > 0;
    }

    private boolean ensurePickaxeEquipped() {
        if (this.getMainHandItem().getItem() instanceof PickaxeItem) {
            return true;
        }
        int bestSlot = -1;
        float bestSpeed = -1.0f;
        BlockState stone = Blocks.STONE.defaultBlockState();
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack candidate = this.inventory.getItem(i);
            if (!candidate.isEmpty() && candidate.getItem() instanceof PickaxeItem) {
                float speed = candidate.getDestroySpeed(stone);
                if (speed > bestSpeed) {
                    bestSpeed = speed;
                    bestSlot = i;
                }
            }
        }
        if (bestSlot == -1) {
            return false;
        }
        ItemStack prevMain = this.equipment.getItem(4).copy();
        ItemStack pickCopy = this.inventory.getItem(bestSlot).copy();
        this.inventory.setItem(bestSlot, prevMain);
        this.inventory.setChanged();
        this.equipment.setItem(4, pickCopy);
        syncSafeFoodCount();
        syncGearScore();
        return true;
    }

    public boolean startMiningOre(int amount, OreFilter filter) {
        return startMiningOre(amount, filter, MineStyle.AUTO, null);
    }

    public boolean startMiningOre(int amount, OreFilter filter, MineStyle style, Direction preferredDir) {
        OreFilter resolvedFilter = filter == null ? OreFilter.ANY : filter;
        if (resolvedFilter.requiresPickaxe() && !ensurePickaxeEquipped()) {
            return false;
        }
        if (this.isPassenger()) {
            this.stopRiding();
        }
        clearCurrentChopTarget();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        resetNavigationState();
        this.awaitingDeliveryChoice = false;
        this.failedTargetsInRow = 0;
        this.currentOreFilter = resolvedFilter;
        this.oreTargetAmount = Math.max(1, amount);
        this.oresCollected = 0;
        this.mineUnreachable.clear();
        this.mineApproachTicks = 0;
        this.mineApproachBestDistSq = Double.MAX_VALUE;
        this.mineNoProgressTicks = 0;
        this.mineStyle = style == null ? MineStyle.AUTO : style;
        Direction chosenDir = (preferredDir != null && preferredDir.getAxis().isHorizontal())
                ? preferredDir
                : this.getDirection();
        this.mineDir = chosenDir.getAxis().isHorizontal() ? chosenDir : Direction.NORTH;
        this.mineTargetY = this.currentOreFilter.targetMineY();
        this.tunnelActive = (this.mineStyle == MineStyle.TUNNEL || this.mineStyle == MineStyle.STAIR_DOWN);
        this.tunnelCursor = this.blockPosition().immutable();
        this.currentTunnelBlock = null;
        this.tunnelStepsDug = 0;
        this.tunnelTurnsInRow = 0;
        this.tunnelCursorApproachTicks = 0;
        this.mineResumePending = false;
        this.mineTripCount = 0;
        this.mineReturnPos = null;
        this.mineAtmoFlags = 0;
        restorePreFishingMainHand();
        if (!this.executingQueuedStep) {
            this.taskCollectedItems.clear();
        }
        this.searchCooldown = 0;
        this.mode = Mode.MINE_ORE;
        this.setTarget(null);
        return true;
    }

    private void clearMiningState() {
        if (this.level() instanceof ServerLevel serverLevel) {
            if (this.currentOrePos != null) {
                serverLevel.destroyBlockProgress(this.getId(), this.currentOrePos, -1);
            }
            if (this.currentTunnelBlock != null) {
                serverLevel.destroyBlockProgress(this.getId(), this.currentTunnelBlock, -1);
            }
        }
        this.currentOrePos = null;
        this.currentOreStandPos = null;
        this.veinQueue.clear();
        this.mineProgress = 0;
        this.mineDuration = 0;
        this.mineApproachTicks = 0;
        this.mineApproachBestDistSq = Double.MAX_VALUE;
        this.mineNoProgressTicks = 0;
        this.currentTunnelBlock = null;
        this.tunnelActive = false;
        this.tunnelCursor = null;
        this.tunnelStepsDug = 0;
        this.tunnelTurnsInRow = 0;
        this.tunnelCursorApproachTicks = 0;
    }

    public void executeCommandDirectly(Player owner, GregCommandParser.ParsedCommand cmd) {
        if (cmd == null) return;
        GregDialogueEngine.MoodTier tier = GregDialogueEngine.fromMood(this.mood);
        switch (cmd.action()) {
            case GO_HOME -> commandGoHome(owner);
            case FOLLOW -> {
                setMode(Mode.FOLLOW);
                chat(owner, GregSpeech.follow(tier));
            }
            case STAY -> {
                setMode(Mode.STAY);
                chat(owner, GregSpeech.stay(tier));
            }
            case GUARD -> {
                setMode(Mode.GUARD);
                chat(owner, GregSpeech.guard(tier));
            }
            case CHOP_WOOD -> {
                startChoppingWood(cmd.amount(), cmd.textA());
                boolean hasTool = !this.getMainHandItem().isEmpty();
                chat(owner, GregSpeech.chopStart(cmd.amount(), hasTool, tier));
            }
            case FISH -> {
                if (startFishing(cmd.amount())) {
                    chat(owner, GregSpeech.fishStart(cmd.amount(), tier));
                } else {
                    chat(owner, GregSpeech.fishNoRod());
                }
            }
            case HUNT_FOOD -> {
                startHuntingFood(cmd.amount());
                chat(owner, GregSpeech.huntStart(cmd.amount(), tier));
            }
            case SMELT -> startSmelting(owner);
            case FARM -> {
                CropFilter filter = CropFilter.fromName(cmd.textA());
                startFarming(cmd.amount(), filter);
                chat(owner, GregSpeech.farmStart(cmd.amount(), filter.labelRu(), tier));
            }
            case BUILD_AREA -> {
                BuildJob job = BuildJob.fromName(cmd.textA());
                boolean fence = "FENCE".equalsIgnoreCase(cmd.textB());
                String mat = (!fence && !"SOLID".equalsIgnoreCase(cmd.textB())) ? cmd.textB() : null;
                startBuildingDetailed(owner, job, cmd.amount(), fence, mat);
                BuildStartResult bRes = new BuildStartResult(this.mode == Mode.BUILD, "");
                if (!bRes.started()) {
                    chat(owner, GregSpeech.buildNoBlocks());
                }
            }
            case TAKE_FROM_FURNACE -> {
                TakeContainerStartResult res = startTakeFromFurnace(owner, cmd.textA(), cmd.amount());
                chat(owner, res.message());
            }
            case TAKE_FROM_CHEST -> {
                TakeContainerStartResult res = startTakeFromChest(owner, cmd.textA(), cmd.amount());
                chat(owner, res.message());
            }
            case MINE_ORE -> {
                OreFilter filter = OreFilter.fromName(cmd.textA());
                MineStyle style = MineStyle.fromName(cmd.textB());
                Direction dir = owner != null ? owner.getDirection() : this.getDirection();
                if (startMiningOre(cmd.amount(), filter, style, dir)) {
                    if (style == MineStyle.STAIR_DOWN) {
                        chat(owner, GregSpeech.mineStairsStart(cmd.amount(), filter.labelRu(), filter.targetMineY()));
                    } else if (style == MineStyle.TUNNEL) {
                        chat(owner, GregSpeech.mineTunnelStart(cmd.amount(), filter.labelRu()));
                    } else {
                        chat(owner, GregSpeech.mineStart(cmd.amount(), filter.labelRu(), tier));
                    }
                } else {
                    chat(owner, GregSpeech.mineNoPickaxe());
                }
            }
            case PLACE_TORCH -> {
                setAutoTorchesEnabled(true);
                TorchPlaceResult res = placeTorchNow(owner, true);
                switch (res) {
                    case PLACED -> chat(owner, GregSpeech.torchPlaced());
                    case NO_TORCHES -> chat(owner, GregSpeech.torchesEmpty());
                    case NO_SPACE -> chat(owner, GregSpeech.torchCannotPlace());
                }
            }
            case TORCHES_ON -> {
                setAutoTorchesEnabled(true);
                chat(owner, GregSpeech.torchesOn());
            }
            case TORCHES_OFF -> {
                setAutoTorchesEnabled(false);
                chat(owner, GregSpeech.torchesOff());
            }
            case PRONOUN_ATTACK -> {
                if (owner instanceof net.minecraft.server.level.ServerPlayer sp) {
                    GregDialogueEngine.handleCommandChat(this, sp, cmd, "вали его");
                }
            }
            default -> {
                setMode(Mode.FOLLOW);
            }
        }
    }

    public void onFishingAborted(Player owner) {
        if (this.fishActualFishCaught == 0) {
            recordEvent(GregDialogueEngine.EventType.FISH_JUNK_OR_EMPTY, "");
            if (this.fishCaught > 0 && owner != null) {
                chat(owner, GregSpeech.fishBadLuck());
            }
        }
        this.fishTargetAmount = 0;
        this.fishCaught = 0;
        this.fishActualFishCaught = 0;
    }

    public int countOccupiedBackpackSlots() {
        int count = 0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            if (!this.inventory.getItem(i).isEmpty()) {
                count++;
            }
        }
        return count;
    }

    public int countSafeFoodItems() {
        int total = 0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack stack = this.inventory.getItem(i);
            if (!stack.isEmpty() && stack.get(DataComponents.FOOD) != null && !isHarmfulFood(stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    public boolean hasFishingRod() {
        if (this.getMainHandItem().getItem() instanceof FishingRodItem) {
            return true;
        }
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack stack = this.inventory.getItem(i);
            if (!stack.isEmpty() && stack.getItem() instanceof FishingRodItem) {
                return true;
            }
        }
        return false;
    }

    public boolean hasHomeInCurrentDimension() {
        return this.homePos != null
                && (this.homeDimension == null || this.homeDimension.equals(this.level().dimension().location()));
    }

    public int getDistanceToHomeBlocks() {
        if (this.homePos == null) return 0;
        return (int) Math.round(Math.sqrt(this.blockPosition().distSqr(this.homePos)));
    }

    public boolean isUnderRoof() {
        return !this.level().canSeeSky(this.blockPosition());
    }

    public boolean isAtHome() {
        return hasHomeInCurrentDimension() && getDistanceToHomeBlocks() <= 16;
    }

    public boolean isIndoors() {
        return isUnderRoof() && (this.blockPosition().getY() >= 48
                || (hasHomeInCurrentDimension() && getDistanceToHomeBlocks() <= 24));
    }

    public String getStatsText() {
        return GregSpeech.statsReport(
                this.treesChoppedTotal,
                this.mobsKilledTotal,
                this.fishCaughtTotal,
                this.oresMinedTotal,
                this.foodHuntedTotal,
                this.cropsHarvestedTotal,
                this.ownerHitsCount,
                this.gregDeathsCount,
                this.ownerDeathsSeen,
                this.ownerCheatsCount,
                this.mood
        );
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.ATTACK_DAMAGE, 5.0)
                .add(Attributes.FOLLOW_RANGE, 128.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(2, new GregRangedAttackGoal(this));
        this.goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.25, true) {
            @Override
            public boolean canUse() {
                return !GregEntity.this.canUseRangedAttack() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !GregEntity.this.canUseRangedAttack() && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    @Override
    public boolean startRiding(Entity vehicle, boolean force) {
        if (!this.level().isClientSide && vehicle instanceof Boat && !this.allowBoatMount) {
            return false;
        }
        return super.startRiding(vehicle, force);
    }

    public boolean isOwnerEntity(Entity entity) {
        return entity != null && this.ownerUuid != null && this.ownerUuid.equals(entity.getUUID());
    }

    public boolean isHoldingRangedWeapon() {
        Item item = this.getMainHandItem().getItem();
        return item instanceof BowItem || item instanceof CrossbowItem;
    }

    public boolean hasRangedWeapon() {
        if (isHoldingRangedWeapon()) return true;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!st.isEmpty() && (st.getItem() instanceof BowItem || st.getItem() instanceof CrossbowItem)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasShield() {
        return this.getOffhandItem().is(Items.SHIELD);
    }

    public int countArrowsInBackpack() {
        int total = 0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!st.isEmpty() && st.getItem() instanceof ArrowItem) {
                total += st.getCount();
            }
        }
        return total;
    }

    private int findArrowSlotInBackpack() {
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!st.isEmpty() && st.getItem() instanceof ArrowItem) {
                return i;
            }
        }
        return -1;
    }

    private boolean canUseRangedAttack() {
        return isHoldingRangedWeapon() && findArrowSlotInBackpack() != -1;
    }

    private boolean hasEnchantment(ItemStack stack, String path) {
        if (stack == null || stack.isEmpty() || path == null) return false;
        ItemEnchantments enchs = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        for (var entry : enchs.entrySet()) {
            String key = entry.getKey().unwrapKey().map(k -> k.location().getPath()).orElse("");
            if (path.equals(key) && entry.getIntValue() > 0) {
                return true;
            }
        }
        return false;
    }

    private float scoreAuxItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return -1.0f;
        Item item = stack.getItem();
        float score = 0.0f;
        if (item instanceof HoeItem) {
            score += stack.getDestroySpeed(Blocks.HAY_BLOCK.defaultBlockState()) * 5.0f;
        }
        ItemEnchantments enchs = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        for (var entry : enchs.entrySet()) {
            String path = entry.getKey().unwrapKey().map(k -> k.location().getPath()).orElse("");
            int lvl = entry.getIntValue();
            if (lvl <= 0) continue;
            if (item instanceof FishingRodItem) {
                switch (path) {
                    case "lure" -> score += 30.0f * lvl;
                    case "luck_of_the_sea" -> score += 25.0f * lvl;
                    case "mending" -> score += 35.0f;
                    case "unbreaking" -> score += 10.0f * lvl;
                    default -> {}
                }
            } else if (item instanceof BowItem || item instanceof CrossbowItem) {
                switch (path) {
                    case "power" -> score += 30.0f * lvl;
                    case "infinity" -> score += 45.0f;
                    case "flame" -> score += 25.0f;
                    case "punch" -> score += 15.0f * lvl;
                    case "multishot" -> score += 35.0f;
                    case "quick_charge" -> score += 20.0f * lvl;
                    case "piercing" -> score += 20.0f * lvl;
                    case "mending" -> score += 35.0f;
                    case "unbreaking" -> score += 10.0f * lvl;
                    default -> {}
                }
            } else if (item instanceof HoeItem) {
                switch (path) {
                    case "efficiency" -> score += 20.0f * lvl;
                    case "fortune" -> score += 25.0f * lvl;
                    case "silk_touch" -> score += 15.0f;
                    case "mending" -> score += 35.0f;
                    case "unbreaking" -> score += 10.0f * lvl;
                    default -> {}
                }
            }
        }
        if (stack.isDamageableItem() && stack.getMaxDamage() > 0) {
            score += 2.0f * (1.0f - (float) stack.getDamageValue() / stack.getMaxDamage());
        }
        return score;
    }

    /**
     * Smart selection ONLY for auxiliary ranged weapons (Bow/Crossbow).
     * NEVER replaces player-equipped sword, axe, pickaxe, shovel, trident, or armor.
     */
    private void ensureBestRangedFromBackpack() {
        ItemStack current = this.getMainHandItem();
        boolean holdingEmpty = current.isEmpty();
        boolean holdingRanged = current.getItem() instanceof BowItem || current.getItem() instanceof CrossbowItem;
        if (!holdingEmpty && !holdingRanged) {
            return;
        }
        if (findArrowSlotInBackpack() == -1) {
            return;
        }
        float bestScore = holdingRanged ? scoreAuxItem(current) : -1.0f;
        int bestSlot = -1;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack cand = this.inventory.getItem(i);
            if (cand.isEmpty() || !(cand.getItem() instanceof BowItem || cand.getItem() instanceof CrossbowItem)) {
                continue;
            }
            float s = scoreAuxItem(cand);
            if (s > bestScore + 0.01f) {
                bestScore = s;
                bestSlot = i;
            }
        }
        if (bestSlot == -1) return;
        ItemStack prevMain = this.equipment.getItem(4).copy();
        ItemStack rangedCopy = this.inventory.getItem(bestSlot).copy();
        this.inventory.setItem(bestSlot, prevMain);
        this.inventory.setChanged();
        this.equipment.setItem(4, rangedCopy);
        syncSafeFoodCount();
        syncGearScore();
    }

    private void performRangedShot(LivingEntity target, ItemStack weapon, boolean isCrossbow) {
        if (target == null || !target.isAlive() || target instanceof Creeper || isOwnerEntity(target)) {
            return;
        }
        int arrowSlot = findArrowSlotInBackpack();
        if (arrowSlot == -1) {
            return;
        }
        ItemStack arrowStack = this.inventory.getItem(arrowSlot);
        ItemStack singleArrow = arrowStack.copyWithCount(1);
        boolean multishot = isCrossbow && hasEnchantment(weapon, "multishot");
        float[] yawOffsets = multishot ? new float[]{-10.0f, 0.0f, 10.0f} : new float[]{0.0f};
        boolean infinity = !isCrossbow && hasEnchantment(weapon, "infinity") && arrowStack.is(Items.ARROW);

        for (float yawOff : yawOffsets) {
            AbstractArrow arrow = ProjectileUtil.getMobArrow(this, singleArrow, 1.0f, weapon);
            if (isCrossbow) {
                arrow.setCritArrow(true);
            }
            double dx = target.getX() - this.getX();
            double dy = target.getY(0.3333333333333333) - arrow.getY();
            double dz = target.getZ() - this.getZ();
            double rx = dx;
            double rz = dz;
            if (yawOff != 0.0f) {
                double rad = Math.toRadians(yawOff);
                double cos = Math.cos(rad);
                double sin = Math.sin(rad);
                rx = dx * cos - dz * sin;
                rz = dx * sin + dz * cos;
            }
            double horiz = Math.sqrt(rx * rx + rz * rz);
            arrow.shoot(rx, dy + horiz * (isCrossbow ? 0.12 : 0.2), rz, isCrossbow ? 1.85f : 1.6f, 2.2f);
            arrow.pickup = (infinity || yawOff != 0.0f)
                    ? AbstractArrow.Pickup.CREATIVE_ONLY
                    : AbstractArrow.Pickup.ALLOWED;
            this.level().addFreshEntity(arrow);
        }

        this.playSound(
                isCrossbow ? SoundEvents.CROSSBOW_SHOOT : SoundEvents.ARROW_SHOOT,
                1.0f,
                1.0f / (this.random.nextFloat() * 0.4f + 0.8f)
        );
        if (!infinity) {
            arrowStack.shrink(1);
            this.inventory.setChanged();
        }
        damageMainHandTool(1, this.getOwner());
        if (this.rangedTalkCooldown <= 0) {
            chat(this.getOwner(), GregSpeech.rangedShot());
            this.rangedTalkCooldown = 280;
        }
        if (findArrowSlotInBackpack() == -1 && this.rangedNoArrowsCooldown <= 0) {
            chat(this.getOwner(), GregSpeech.rangedOutOfArrows());
            this.rangedNoArrowsCooldown = 400;
        }
    }

    private static final class GregRangedAttackGoal extends Goal {
        private final GregEntity greg;
        private int chargeTicks = 0;
        private int cooldownTicks = 0;

        GregRangedAttackGoal(GregEntity greg) {
            this.greg = greg;
            this.setFlags(java.util.EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = this.greg.getTarget();
            return t != null && t.isAlive()
                    && !(t instanceof Creeper)
                    && !this.greg.isOwnerEntity(t)
                    && this.greg.canUseRangedAttack();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void stop() {
            if (this.greg.isUsingItem() && this.greg.getUsedItemHand() == InteractionHand.MAIN_HAND) {
                this.greg.stopUsingItem();
            }
            this.chargeTicks = 0;
            this.cooldownTicks = 0;
        }

        @Override
        public void tick() {
            LivingEntity target = this.greg.getTarget();
            if (target == null) return;
            this.greg.getLookControl().setLookAt(target, 30.0f, 30.0f);
            boolean canSee = this.greg.getSensing().hasLineOfSight(target);
            double distSq = this.greg.distanceToSqr(target);

            if (distSq > 256.0 || !canSee) {
                this.greg.getNavigation().moveTo(target, 1.15);
            } else if (distSq < 25.0) {
                Vec3 away = this.greg.position().subtract(target.position());
                double len = Math.hypot(away.x, away.z);
                if (len > 0.05) {
                    BlockPos retreat = BlockPos.containing(
                            this.greg.getX() + (away.x / len) * 5.0,
                            this.greg.getY(),
                            this.greg.getZ() + (away.z / len) * 5.0
                    );
                    if (this.greg.isStandableSpot(retreat) && this.greg.isSafeDodgeSpot(retreat)) {
                        this.greg.getNavigation().moveTo(retreat.getX() + 0.5, retreat.getY(), retreat.getZ() + 0.5, 1.05);
                    } else {
                        this.greg.getNavigation().stop();
                    }
                } else {
                    this.greg.getNavigation().stop();
                }
            } else {
                this.greg.getNavigation().stop();
            }

            if (this.cooldownTicks > 0) {
                this.cooldownTicks--;
                return;
            }
            if (!canSee) {
                if (this.greg.isUsingItem() && this.greg.getUsedItemHand() == InteractionHand.MAIN_HAND) {
                    this.greg.stopUsingItem();
                }
                this.chargeTicks = 0;
                return;
            }

            ItemStack weapon = this.greg.getMainHandItem();
            boolean isCrossbow = weapon.getItem() instanceof CrossbowItem;
            int requiredCharge = isCrossbow ? Math.max(10, CrossbowItem.getChargeDuration(weapon, this.greg)) : 20;
            if (!this.greg.isUsingItem() || this.greg.getUsedItemHand() != InteractionHand.MAIN_HAND) {
                this.greg.startUsingItem(InteractionHand.MAIN_HAND);
                this.chargeTicks = 0;
            }
            this.chargeTicks++;
            if (this.chargeTicks >= requiredCharge) {
                this.greg.performRangedShot(target, weapon, isCrossbow);
                if (this.greg.isUsingItem() && this.greg.getUsedItemHand() == InteractionHand.MAIN_HAND) {
                    this.greg.stopUsingItem();
                }
                this.chargeTicks = 0;
                this.cooldownTicks = isCrossbow ? 18 : 14;
            }
        }
    }

    private boolean canBlockDamageWithShield(DamageSource source) {
        if (!this.getOffhandItem().is(Items.SHIELD) || this.shieldDisabledTicks > 0) {
            return false;
        }
        if (source.is(DamageTypeTags.BYPASSES_SHIELD)) {
            return false;
        }
        Entity attacker = source.getEntity();
        if (attacker != null && this.ownerUuid != null && this.ownerUuid.equals(attacker.getUUID())) {
            return false;
        }
        if (source.getDirectEntity() instanceof AbstractArrow arrow && arrow.getPierceLevel() > 0) {
            return false;
        }
        boolean activelyBlocking = this.isUsingItem() && this.getUsedItemHand() == InteractionHand.OFF_HAND;
        boolean readyInCombat = this.getTarget() != null
                && !(this.isUsingItem() && this.getUsedItemHand() == InteractionHand.MAIN_HAND);
        if (!activelyBlocking && !readyInCombat) {
            return false;
        }
        Vec3 srcPos = source.getSourcePosition();
        if (srcPos == null && source.getDirectEntity() != null) {
            srcPos = source.getDirectEntity().position();
        }
        if (srcPos != null) {
            Vec3 view = this.getViewVector(1.0f);
            Vec3 toSrc = srcPos.subtract(this.position());
            Vec3 flatView = new Vec3(view.x, 0.0, view.z);
            Vec3 flatToSrc = new Vec3(toSrc.x, 0.0, toSrc.z);
            if (flatToSrc.lengthSqr() > 0.001 && flatView.lengthSqr() > 0.001) {
                double dot = flatView.normalize().dot(flatToSrc.normalize());
                return dot > -0.25;
            }
        }
        return activelyBlocking;
    }

    private void tickShieldStance(LivingEntity target, boolean inCombat) {
        if (!this.getOffhandItem().is(Items.SHIELD) || this.shieldDisabledTicks > 0) {
            if (this.isUsingItem() && this.getUsedItemHand() == InteractionHand.OFF_HAND) {
                this.stopUsingItem();
            }
            this.shieldHoldTicks = 0;
            return;
        }
        if (this.isUsingItem() && this.getUsedItemHand() == InteractionHand.MAIN_HAND) {
            return;
        }
        boolean threat = this.shieldHoldTicks > 0;
        if (!threat && inCombat && target != null) {
            boolean rangedMob = target instanceof AbstractSkeleton || target instanceof Pillager || target instanceof Witch;
            double distSq = this.distanceToSqr(target);
            threat = rangedMob || (distSq <= 36.0 && this.swingTime == 0);
        }
        if (!threat) {
            List<Projectile> projectiles = this.level().getEntitiesOfClass(
                    Projectile.class,
                    this.getBoundingBox().inflate(7.0),
                    p -> {
                        if (!p.isAlive() || p.onGround() || p.getOwner() == this || isOwnerEntity(p.getOwner())) {
                            return false;
                        }
                        Vec3 vel = p.getDeltaMovement();
                        if (vel.lengthSqr() <= 0.02) {
                            return false;
                        }
                        Vec3 toGreg = this.getBoundingBox().getCenter().subtract(p.position());
                        return toGreg.lengthSqr() <= 4.0 || toGreg.dot(vel) > 0.0;
                    }
            );
            if (!projectiles.isEmpty()) {
                threat = true;
                this.getLookControl().setLookAt(projectiles.get(0), 30.0f, 30.0f);
            }
        }
        if (threat) {
            if (!this.isUsingItem()) {
                this.startUsingItem(InteractionHand.OFF_HAND);
            }
        } else if (this.isUsingItem() && this.getUsedItemHand() == InteractionHand.OFF_HAND) {
            this.stopUsingItem();
        }
    }

    @Override
    public void setTarget(LivingEntity target) {
        if (target != null) {
            if (target instanceof Creeper) return;
            if (this.ownerUuid != null && this.ownerUuid.equals(target.getUUID())) return;
        }
        LivingEntity previous = this.getTarget();
        super.setTarget(target);

        if (!this.level().isClientSide && target != null && target != previous && this.combatTalkCooldown <= 0) {
            if (!isInVoiceConversation()) {
                chat(this.getOwner(), GregSpeech.combatStart());
            }
            this.combatTalkCooldown = 260;
        }
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        if (target instanceof Creeper) return false;
        if (this.ownerUuid != null && this.ownerUuid.equals(target.getUUID())) return false;
        return super.canAttack(target);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && !this.level().isClientSide) {
            damageMainHandTool(1, this.getOwner());
        }
        return hit;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide && amount > 0.0f && canBlockDamageWithShield(source)) {
            this.shieldHoldTicks = 30;
            if (!this.isUsingItem()) {
                this.startUsingItem(InteractionHand.OFF_HAND);
            }
            this.level().playSound(null, this.blockPosition(), SoundEvents.SHIELD_BLOCK,
                    this.getSoundSource(), 1.0f, 0.8f + this.random.nextFloat() * 0.4f);
            this.level().broadcastEntityEvent(this, (byte) 29);

            int shieldDmg = 1 + Mth.floor(amount);
            ItemStack shield = this.getOffhandItem();
            shield.hurtAndBreak(shieldDmg, this, EquipmentSlot.OFFHAND);
            syncEntityToEquipment();
            syncGearScore();

            boolean disabled = false;
            if (!source.is(DamageTypeTags.IS_PROJECTILE) && source.getDirectEntity() instanceof LivingEntity attacker) {
                attacker.knockback(0.5, this.getX() - attacker.getX(), this.getZ() - attacker.getZ());
                if (attacker.getMainHandItem().getItem() instanceof AxeItem) {
                    this.shieldDisabledTicks = 100;
                    this.shieldHoldTicks = 0;
                    this.stopUsingItem();
                    this.playSound(SoundEvents.SHIELD_BREAK, 0.8f, 0.8f);
                    disabled = true;
                }
            }
            if (this.getOffhandItem().isEmpty()) {
                this.stopUsingItem();
                this.shieldHoldTicks = 0;
                this.playSound(SoundEvents.SHIELD_BREAK, 0.8f, 0.8f + this.random.nextFloat() * 0.4f);
                announceTaskOrReminder(this.getOwner(), GregSpeech.shieldBroken(), "Щит сломался!");
            } else if (disabled) {
                if (this.shieldBlockTalkCooldown <= 0) {
                    if (!isInVoiceConversation()) {
                        chat(this.getOwner(), GregSpeech.shieldDisabled());
                    }
                    this.shieldBlockTalkCooldown = 200;
                }
            } else if (this.shieldBlockTalkCooldown <= 0) {
                if (!isInVoiceConversation()) {
                    chat(this.getOwner(), GregSpeech.shieldBlock());
                }
                this.shieldBlockTalkCooldown = 260;
            }
            return false;
        }
        boolean damaged = super.hurt(source, amount);
        if (damaged && !this.level().isClientSide) {
            syncEntityToEquipment();
            if (!this.isAlive() || amount >= 4.0f || this.getHealth() <= this.getMaxHealth() * 0.35f) {
                clearBreakProgress();
            }
            if (this.mode == Mode.GO_HOME || this.mode == Mode.DELIVERING || this.mode == Mode.GO_CONTEXT_POS) {
                this.baritoneNav.onDamaged(this);
            }

            Player owner = this.getOwner();
            Entity attacker = source.getEntity();
            if (attacker != null && this.ownerUuid != null && this.ownerUuid.equals(attacker.getUUID())) {
                adjustMood(-8);
                this.ownerHitsCount++;
                addTrait(RelationshipTrait.ABUSIVE, 2);
                recordEvent(GregDialogueEngine.EventType.FRIENDLY_FIRE, "");
                if (this.friendlyFireCooldown <= 0) {
                    chat(owner, GregSpeech.hitByOwner());
                    this.friendlyFireCooldown = 80;
                }
            } else if (this.isAlive() && this.hurtTalkCooldown <= 0 && amount >= 1.0f) {
                if (!isInVoiceConversation()) {
                    chat(owner, GregSpeech.gregHurt());
                }
                this.hurtTalkCooldown = 180;
            }
        }
        return damaged;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!this.level().isClientSide && hand == InteractionHand.MAIN_HAND) {
            if (this.ownerUuid == null || this.ownerUuid.equals(player.getUUID())) {
                ensureWandInBackpack(player);
                player.openMenu(new SimpleMenuProvider(
                        (syncId, playerInv, p) -> new GregMenu(syncId, playerInv, this.equipment, this.inventory),
                        Component.literal("Инвентарь Грега")
                ));
                return InteractionResult.CONSUME;
            }
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!this.level().isClientSide) {
            clearBreakProgress();
            clearQueuedTask();
            this.gregDeathsCount++;
            chat(this.getOwner(), GregSpeech.gregDied());
            Containers.dropContents(this.level(), this.blockPosition(), this.equipment);
            Containers.dropContents(this.level(), this.blockPosition(), this.inventory);
            this.spawnAtLocation(createReviveToken());
        }
    }

    private ItemStack createReviveToken() {
        ItemStack token = new ItemStack(Items.ECHO_SHARD, 1);
        token.set(DataComponents.CUSTOM_NAME, Component.literal("Жетон Грега"));
        token.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        token.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("ПКМ по земле — воскресить Грега"),
                Component.literal("Сохраняет характер, дом и сундук")
        )));

        CompoundTag data = new CompoundTag();
        data.putBoolean("GregReviveToken", true);
        if (this.ownerUuid != null) {
            data.putUUID("OwnerUUID", this.ownerUuid);
        }
        data.putString("GregDeliveryMode", this.deliveryMode.name());
        data.putInt("GregMood", this.mood);
        if (this.linkedChestPos != null) {
            data.putInt("ChestX", this.linkedChestPos.getX());
            data.putInt("ChestY", this.linkedChestPos.getY());
            data.putInt("ChestZ", this.linkedChestPos.getZ());
        }
        saveCategoryChests(data);
        if (this.homePos != null) {
            data.putInt("HomeX", this.homePos.getX());
            data.putInt("HomeY", this.homePos.getY());
            data.putInt("HomeZ", this.homePos.getZ());
            if (this.homeDimension != null) {
                data.putString("HomeDim", this.homeDimension.toString());
            }
        }
        saveFurnaceAndZone(data);
        data.putInt("StatTrees", this.treesChoppedTotal);
        data.putInt("StatMobs", this.mobsKilledTotal);
        data.putInt("StatFish", this.fishCaughtTotal);
        data.putInt("StatFood", this.foodHuntedTotal);
        data.putInt("StatOres", this.oresMinedTotal);
        data.putInt("StatCrops", this.cropsHarvestedTotal);
        data.putBoolean("GregAutoTorches", this.autoTorchesEnabled);
        data.putInt("StatOwnerHits", this.ownerHitsCount);
        data.putInt("StatGregDeaths", this.gregDeathsCount);
        data.putInt("StatOwnerDeaths", this.ownerDeathsSeen);
        data.putInt("StatOwnerCheats", this.ownerCheatsCount);
        CompoundTag traitsTag = new CompoundTag();
        for (RelationshipTrait t : RelationshipTrait.values()) {
            if (t == RelationshipTrait.NONE) continue;
            int v = this.hiddenTraits.getOrDefault(t, 0);
            if (v > 0) traitsTag.putInt(t.name(), v);
        }
        data.put("GregTraits", traitsTag);
        if (this.lastDeathPos != null) {
            data.putInt("LastDeathX", this.lastDeathPos.getX());
            data.putInt("LastDeathY", this.lastDeathPos.getY());
            data.putInt("LastDeathZ", this.lastDeathPos.getZ());
            if (this.lastDeathDim != null) data.putString("LastDeathDim", this.lastDeathDim);
        }
        if (this.lastPoiPos != null && this.lastPoiType != null) {
            data.putInt("LastPoiX", this.lastPoiPos.getX());
            data.putInt("LastPoiY", this.lastPoiPos.getY());
            data.putInt("LastPoiZ", this.lastPoiPos.getZ());
            data.putString("LastPoiType", this.lastPoiType);
            if (this.lastPoiDim != null) data.putString("LastPoiDim", this.lastPoiDim);
        }
        data.put("GregEchoSpots", saveEchoSpots());
        data.put("GregWaypoints", saveWaypoints());
        data.put("GregMemoryFacts", saveMemoryFacts());
        token.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        return token;
    }

    public void applyReviveData(CompoundTag data, Player reviver) {
        this.setOwner(reviver);
        if (data.contains("GregDeliveryMode")) {
            try {
                this.deliveryMode = DeliveryMode.valueOf(data.getString("GregDeliveryMode"));
            } catch (IllegalArgumentException ignored) {
                this.deliveryMode = DeliveryMode.ASK;
            }
        }
        if (data.contains("GregMood")) {
            this.mood = Math.max(-100, Math.min(100, data.getInt("GregMood")));
        }
        if (data.contains("ChestX") && data.contains("ChestY") && data.contains("ChestZ")) {
            this.linkedChestPos = new BlockPos(data.getInt("ChestX"), data.getInt("ChestY"), data.getInt("ChestZ"));
        }
        loadCategoryChests(data);
        if (data.contains("HomeX") && data.contains("HomeY") && data.contains("HomeZ")) {
            this.homePos = new BlockPos(data.getInt("HomeX"), data.getInt("HomeY"), data.getInt("HomeZ"));
            this.homeDimension = data.contains("HomeDim")
                    ? ResourceLocation.tryParse(data.getString("HomeDim"))
                    : null;
        }
        loadFurnaceAndZone(data);
        this.treesChoppedTotal = data.getInt("StatTrees");
        this.mobsKilledTotal = data.getInt("StatMobs");
        this.fishCaughtTotal = data.getInt("StatFish");
        this.foodHuntedTotal = data.getInt("StatFood");
        this.oresMinedTotal = data.getInt("StatOres");
        this.cropsHarvestedTotal = data.getInt("StatCrops");
        this.autoTorchesEnabled = !data.contains("GregAutoTorches") || data.getBoolean("GregAutoTorches");
        this.ownerHitsCount = data.getInt("StatOwnerHits");
        this.gregDeathsCount = data.getInt("StatGregDeaths");
        this.ownerDeathsSeen = data.getInt("StatOwnerDeaths");
        this.ownerCheatsCount = data.getInt("StatOwnerCheats");
        if (data.contains("GregTraits", Tag.TAG_COMPOUND)) {
            loadTraitsFromTag(data.getCompound("GregTraits"));
        }
        if (data.contains("LastDeathX") && data.contains("LastDeathY") && data.contains("LastDeathZ")) {
            this.lastDeathPos = new BlockPos(data.getInt("LastDeathX"), data.getInt("LastDeathY"), data.getInt("LastDeathZ"));
            this.lastDeathDim = data.contains("LastDeathDim") ? data.getString("LastDeathDim") : null;
        }
        if (data.contains("LastPoiX") && data.contains("LastPoiY") && data.contains("LastPoiZ") && data.contains("LastPoiType")) {
            this.lastPoiPos = new BlockPos(data.getInt("LastPoiX"), data.getInt("LastPoiY"), data.getInt("LastPoiZ"));
            this.lastPoiType = data.getString("LastPoiType");
            this.lastPoiDim = data.contains("LastPoiDim") ? data.getString("LastPoiDim") : null;
        }
        if (data.contains("GregEchoSpots", Tag.TAG_LIST)) {
            loadEchoSpots(data.getList("GregEchoSpots", Tag.TAG_COMPOUND));
        }
        if (data.contains("GregWaypoints", Tag.TAG_LIST)) {
            loadWaypoints(data.getList("GregWaypoints", Tag.TAG_COMPOUND));
        }
        if (data.contains("GregMemoryFacts", Tag.TAG_LIST)) {
            loadMemoryFacts(data.getList("GregMemoryFacts", Tag.TAG_STRING));
        }
        recordEvent(GregDialogueEngine.EventType.REVIVED, "");
        ensureWandInBackpack(reviver);
        this.mode = Mode.FOLLOW;
    }

    public void setOwner(Player player) {
        if (!player.getUUID().equals(this.ownerUuid)) {
            this.routine = null;
        }
        this.ownerUuid = player.getUUID();
    }

    public UUID getOwnerUuid() {
        return this.ownerUuid;
    }

    public Player getOwner() {
        if (this.ownerUuid == null) return null;
        return this.level().getPlayerByUUID(this.ownerUuid);
    }

    public void setMode(Mode mode) {
        clearBreakProgress();
        if (this.mode != mode) {
            if (this.mode == Mode.CHOP_WOOD) this.lastTaskLabel = "рубил лес";
            else if (this.mode == Mode.FISH) this.lastTaskLabel = "рыбачил";
            else if (this.mode == Mode.HUNT_FOOD) this.lastTaskLabel = "охотился за едой";
            else if (this.mode == Mode.MINE_ORE) this.lastTaskLabel = "копал руду";
            else if (this.mode == Mode.SMELT) this.lastTaskLabel = "плавил в печке";
            else if (this.mode == Mode.BUILD) this.lastTaskLabel = "строил";
            else if (this.mode == Mode.FARM) this.lastTaskLabel = "работал на ферме";
            else if (this.mode == Mode.GUARD) this.lastTaskLabel = "охранял";
            else if (this.mode == Mode.GO_HOME) this.lastTaskLabel = "шёл домой";
            else if (this.mode == Mode.DELIVERING) this.lastTaskLabel = "таскал лут";
            else if (this.mode == Mode.PICKUP_ITEM) this.lastTaskLabel = "подбирал лут";
            else if (this.mode == Mode.GO_CONTEXT_POS) this.lastTaskLabel = "шёл туда";
            else if (this.mode == Mode.GIVE_ITEM) this.lastTaskLabel = "нёс предмет";
            else if (this.mode == Mode.BOARD_BOAT) this.lastTaskLabel = "шёл к лодке";
            else if (this.mode == Mode.CRAFT_BREAD) this.lastTaskLabel = "крафтил хлеб";
            else if (this.mode == Mode.COLLECT_DROPS) this.lastTaskLabel = "собирал лут";
            else if (this.mode == Mode.FOLLOW) this.lastTaskLabel = "просто шёл";
        }
        if (mode != Mode.STAY && mode != Mode.BOARD_BOAT && this.isPassenger()) {
            this.stopRiding();
        }
        this.mode = mode;
        this.mineResumePending = false;
        this.awaitingDeliveryChoice = false;
        this.followBlockedNotified = false;
        this.followBlockedTicks = 0;
        this.followRetryCooldown = 0;
        this.mutualAidApproaching = false;
        this.idleWalkTarget = null;
        resetNavigationState();
        if (mode != Mode.CHOP_WOOD) {
            clearCurrentChopTarget();
        }
        if (mode != Mode.FISH) {
            restorePreFishingMainHand();
            clearFishingState();
        }
        if (mode != Mode.HUNT_FOOD) {
            clearHuntingState();
        }
        if (mode != Mode.MINE_ORE) {
            clearMiningState();
        }
        if (mode != Mode.SMELT && mode != Mode.BUILD) {
            clearSmeltAndBuildState();
        }
        if (mode != Mode.FARM) {
            clearFarmState();
        }
        if (mode != Mode.GO_CONTEXT_POS) {
            this.contextMoveTarget = null;
        }
        if (mode != Mode.PICKUP_ITEM) {
            this.pickupTargetUuid = null;
        }
        if (mode != Mode.GIVE_ITEM) {
            this.giveItemKey = null;
            this.giveItemRaw = null;
            this.giveItemAmount = 0;
            this.giveItemApproachTicks = 0;
        }
        if (mode != Mode.BOARD_BOAT) {
            this.targetBoatUuid = null;
            this.boatApproachTicks = 0;
        }
        if (mode != Mode.CRAFT_BREAD) {
            this.craftTablePos = null;
            this.craftApproachTicks = 0;
        }
        if (mode != Mode.COLLECT_DROPS) {
            this.collectCurrentUuid = null;
            this.collectApproachTicks = 0;
            this.collectSkipped.clear();
        }
        if (mode != Mode.GO_HOME && mode != Mode.GO_CONTEXT_POS) {
            this.guideWaitEnabled = false;
            this.guideWaitingTicks = 0;
        }
        if (mode != Mode.DELIVERING) {
            this.deliveryStops.clear();
            this.deliveryBlockedRetries = 0;
        }
        if (mode != Mode.TAKE_FROM_CONTAINER) {
            clearTakeContainerState();
        }
        if (mode == Mode.STAY) {
            this.stayAnchorPos = this.blockPosition().immutable();
            this.taskQueue.clear();
            this.getNavigation().stop();
            this.setTarget(null);
        } else {
            this.stayAnchorPos = null;
        }
    }

    public Mode getMode() {
        return this.mode;
    }

    public DeliveryMode getDeliveryMode() {
        return this.deliveryMode;
    }

    public void setDeliveryMode(DeliveryMode deliveryMode) {
        this.deliveryMode = deliveryMode;
    }

    public BlockPos getLinkedChestPos() {
        return this.linkedChestPos;
    }

    public void setLinkedChestPos(BlockPos pos) {
        this.linkedChestPos = pos == null ? null : pos.immutable();
    }

    public BlockPos getCategoryChestPos(ChestCategory category) {
        if (category == null || category == ChestCategory.GENERAL) {
            return this.linkedChestPos;
        }
        return this.categoryChests.get(category);
    }

    public void setCategoryChestPos(ChestCategory category, BlockPos pos) {
        if (category == null || category == ChestCategory.GENERAL) {
            setLinkedChestPos(pos);
            return;
        }
        if (pos == null) {
            this.categoryChests.remove(category);
        } else {
            this.categoryChests.put(category, pos.immutable());
        }
    }

    public boolean hasAnyLinkedChest() {
        return this.linkedChestPos != null || !this.categoryChests.isEmpty();
    }

    public String getChestsSummaryForAi() {
        StringBuilder sb = new StringBuilder();
        if (this.linkedChestPos != null) sb.append("общ");
        if (this.categoryChests.containsKey(ChestCategory.ORE_STONE)) {
            if (!sb.isEmpty()) sb.append(",");
            sb.append("руда");
        }
        if (this.categoryChests.containsKey(ChestCategory.WOOD_PLANTS)) {
            if (!sb.isEmpty()) sb.append(",");
            sb.append("дерево");
        }
        if (this.categoryChests.containsKey(ChestCategory.FOOD_CROPS)) {
            if (!sb.isEmpty()) sb.append(",");
            sb.append("еда");
        }
        return sb.isEmpty() ? "нет" : sb.toString();
    }

    private void saveCategoryChests(CompoundTag tag) {
        CompoundTag chestsTag = new CompoundTag();
        for (var entry : this.categoryChests.entrySet()) {
            if (entry.getKey() == ChestCategory.GENERAL || entry.getValue() == null) continue;
            CompoundTag p = new CompoundTag();
            p.putInt("X", entry.getValue().getX());
            p.putInt("Y", entry.getValue().getY());
            p.putInt("Z", entry.getValue().getZ());
            chestsTag.put(entry.getKey().name(), p);
        }
        if (!chestsTag.isEmpty()) {
            tag.put("GregCategoryChests", chestsTag);
        }
    }

    private void loadCategoryChests(CompoundTag tag) {
        this.categoryChests.clear();
        if (!tag.contains("GregCategoryChests", Tag.TAG_COMPOUND)) {
            return;
        }
        CompoundTag chestsTag = tag.getCompound("GregCategoryChests");
        for (ChestCategory cat : ChestCategory.values()) {
            if (cat == ChestCategory.GENERAL) continue;
            if (chestsTag.contains(cat.name(), Tag.TAG_COMPOUND)) {
                CompoundTag p = chestsTag.getCompound(cat.name());
                if (p.contains("X") && p.contains("Y") && p.contains("Z")) {
                    this.categoryChests.put(cat, new BlockPos(p.getInt("X"), p.getInt("Y"), p.getInt("Z")));
                }
            }
        }
    }

    public BlockPos getHomePos() {
        return this.homePos;
    }

    public BlockPos setHomeFromPlayer(Player player) {
        BlockPos chosen = player.blockPosition();
        if (!isStandableSpot(chosen) && isStandableSpot(chosen.below())) {
            chosen = chosen.below();
        }
        this.homePos = chosen.immutable();
        this.homeDimension = player.level().dimension().location();
        return this.homePos;
    }

    public boolean commandGoHome(Player owner) {
        return commandGoHome(owner, "");
    }

    public boolean commandGoHome(Player owner, String suffix) {
        return commandGoHome(owner, suffix, false);
    }

    public boolean commandGoHome(Player owner, String suffix, boolean guideWithOwner) {
        return commandGoHome(owner, suffix, guideWithOwner, false);
    }

    public boolean commandGoHome(Player owner, String suffix, boolean guideWithOwner, boolean silent) {
        String sfx = suffix == null ? "" : suffix;
        if (this.homePos == null) {
            if (!silent) chat(owner, GregSpeech.homeNotSet() + sfx);
            return false;
        }
        if (this.homeDimension != null && !this.homeDimension.equals(this.level().dimension().location())) {
            if (!silent) chat(owner, GregSpeech.homeWrongDimension() + sfx);
            return false;
        }
        if (this.distanceToSqr(Vec3.atCenterOf(this.homePos)) <= 9.0) {
            setMode(Mode.STAY);
            if (!silent) chat(owner, GregSpeech.homeAlreadyThere() + sfx);
            return true;
        }
        if (this.isPassenger()) {
            this.stopRiding();
        }
        clearCurrentChopTarget();
        restorePreFishingMainHand();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        clearTakeContainerState();
        resetNavigationState();
        this.guideWaitEnabled = guideWithOwner;
        this.guideWaitingTicks = 0;
        this.awaitingDeliveryChoice = false;
        this.setTarget(null);
        this.mode = Mode.GO_HOME;
        if (!silent) chat(owner, GregSpeech.homeGoing() + sfx);
        return true;
    }

    public boolean isAwaitingDeliveryChoice() {
        return this.awaitingDeliveryChoice;
    }

    // =========================================================================
    // ДИНАМИЧЕСКИЕ ОТВЕТЫ РАЗГОВОРНИКА (С ДАННЫМИ ИЗ МИРА)
    // =========================================================================

    public String getStatusText() {
        String modeRu = switch (this.mode) {
            case FOLLOW -> "тащусь за тобой";
            case STAY -> "туплю на месте";
            case GUARD -> "охраняю твою спину";
            case GO_HOME -> "топаю домой";
            case CHOP_WOOD -> "валю лес (" + this.woodCollected + "/" + this.woodTargetAmount + ")";
            case FISH -> "рыбачу (" + this.fishCaught + "/" + this.fishTargetAmount + ")";
            case HUNT_FOOD -> "добываю еду (" + this.foodCollected + "/" + this.foodTargetAmount + ")";
            case MINE_ORE -> (this.tunnelActive ? "копаю шахту (" : "копаю ") + this.currentOreFilter.labelRu() + " (" + this.oresCollected + "/" + this.oreTargetAmount + ")";
            case SMELT -> "плавлю в печке (" + this.smeltItemsDone + " шт.)";
            case BUILD -> "строю (" + this.buildBlocksDone + " бл.)";
            case FARM -> "фермерствую (" + this.cropsHarvested + (this.farmTargetAmount > 0 ? "/" + this.farmTargetAmount : " шт.") + ")";
            case DELIVERING -> "тащу лут";
            case GO_CONTEXT_POS -> "иду к метке";
            case PICKUP_ITEM -> "подбираю лут";
            case GIVE_ITEM -> "несу предмет";
            case BOARD_BOAT -> "иду к лодке";
            case CRAFT_BREAD -> "крафчу хлеб";
            case COLLECT_DROPS -> "собираю лут с земли";
            case TAKE_FROM_CONTAINER -> this.takeFromFurnaceMode ? "забираю из печки" : "забираю из сундука";
        };
        String deliveryRu = switch (this.deliveryMode) {
            case ASK -> "спрашивать";
            case TO_OWNER -> "нести тебе";
            case TO_CHEST -> (hasAnyLinkedChest() ? "в сундук (" + getChestsSummaryForAi() + ")" : "в сундук (не задан)");
            case KEEP -> "оставлять себе";
        };
        ItemStack held = this.getMainHandItem();
        String toolRu;
        if (held.isEmpty()) {
            toolRu = "голые кулаки";
        } else if (held.isDamageableItem()) {
            int rem = held.getMaxDamage() - held.getDamageValue();
            toolRu = held.getHoverName().getString() + " (" + rem + "/" + held.getMaxDamage() + ")";
        } else {
            toolRu = held.getHoverName().getString();
        }
        String homeRu = (this.homePos != null)
                ? " | Дом: " + this.homePos.getX() + " " + this.homePos.getY() + " " + this.homePos.getZ()
                : "";
        String torchRu = " | Факелы: " + (this.autoTorchesEnabled ? "авто" : "выкл");
        return "HP: " + Math.round(this.getHealth()) + "/" + Math.round(this.getMaxHealth())
                + " | Делаю: " + modeRu
                + " | Доставка: " + deliveryRu
                + " | В руке: " + toolRu
                + homeRu
                + torchRu;
    }

    public String replyHowAreYou() {
        if (this.getHealth() <= this.getMaxHealth() * 0.4f) {
            return "Хреново, бро — у меня всего " + Math.round(this.getHealth()) + " HP. Покорми меня, пока я ласты не склеил.";
        }
        if (this.mood <= -30) {
            return "Так себе, честно. После твоих приколов настроение в жопе, но я ещё терплю.";
        }
        if (this.level().isThundering()) {
            if (!isUnderRoof()) {
                return "Мокну под грозой, зато жив-здоров. Молния пока мимо бьёт.";
            }
            if (isIndoors()) {
                return "Слышу, там гроза херачит, но я под крышей — мне кайф.";
            }
        } else if (this.level().isRaining()) {
            if (!isUnderRoof()) {
                return "Сыро, мокро, но терпимо. ХП полное (" + Math.round(this.getHealth()) + "), жить можно.";
            }
            if (isIndoors()) {
                return "Слышу, там ливень херачит, но я под крышей — сухо и заебись.";
            }
        }
        if (this.getMainHandItem().isEmpty()) {
            return "Нормально, только руки пустые. Подкинул бы хоть железный меч или топор, жлоб.";
        }
        if (this.mood >= 45) {
            return "Охуенно, брат! Шмот при мне, здоровье в норме (" + Math.round(this.getHealth()) + " HP), готов разносить.";
        }
        return GregSpeech.howAreYouNormal();
    }

    public static String cardinalDirectionRu(double dx, double dz) {
        if (dx * dx + dz * dz < 1.0) {
            return "рядом";
        }
        // In Minecraft: -Z north, +Z south, +X east, -X west
        double angle = Math.toDegrees(Math.atan2(dx, -dz)); // 0=N, 90=E, 180=S, -90=W
        if (angle < 0) angle += 360.0;
        if (angle < 22.5 || angle >= 337.5) return "север";
        if (angle < 67.5) return "северо-восток";
        if (angle < 112.5) return "восток";
        if (angle < 157.5) return "юго-восток";
        if (angle < 202.5) return "юг";
        if (angle < 247.5) return "юго-запад";
        if (angle < 292.5) return "запад";
        return "северо-запад";
    }

    private String dimensionNameRu() {
        if (this.level().dimension() == Level.NETHER) return "Незер";
        if (this.level().dimension() == Level.END) return "Энд";
        return "Обычный мир";
    }

    public String describePositionRelativeForAi(Player player) {
        BlockPos pos = this.blockPosition();
        String base = "X" + pos.getX() + ",Y" + pos.getY() + ",Z" + pos.getZ();
        if (player == null) {
            return base;
        }
        if (this.level() != player.level()) {
            return "другое изм. (" + dimensionNameRu() + " " + base + ")";
        }
        int dist = (int) Math.round(Math.sqrt(this.distanceToSqr(player)));
        if (dist <= 5) {
            return "рядом (" + dist + "б, Y=" + pos.getY() + ")";
        }
        String dir = cardinalDirectionRu(this.getX() - player.getX(), this.getZ() - player.getZ());
        int dy = pos.getY() - player.blockPosition().getY();
        String vert = Math.abs(dy) >= 5 ? (dy < 0 ? " ниже" : " выше") : "";
        return base + " (" + dist + "б " + dir + vert + ")";
    }

    public String replyWhereAreWe() {
        return replyWhereAreWe(this.getOwner());
    }

    public String replyWhereAreWe(Player player) {
        BlockPos pos = this.blockPosition();
        String coords = "X:" + pos.getX() + " Y:" + pos.getY() + " Z:" + pos.getZ();
        String relSuffix = "";
        if (player != null) {
            if (this.level() != player.level()) {
                relSuffix = " Я вообще в другом измерении (" + dimensionNameRu() + ").";
            } else {
                int dist = (int) Math.round(Math.sqrt(this.distanceToSqr(player)));
                if (dist >= 6) {
                    String dir = cardinalDirectionRu(this.getX() - player.getX(), this.getZ() - player.getZ());
                    int dy = pos.getY() - player.blockPosition().getY();
                    String vert = Math.abs(dy) >= 5
                            ? (dy < 0 ? (", ниже на " + (-dy) + " бл.") : (", выше на " + dy + " бл."))
                            : "";
                    relSuffix = " От тебя " + dist + " бл. на " + dir + vert + " — подсветил себя на 10 сек.";
                    this.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0, false, false));
                } else {
                    relSuffix = " Да я прямо рядом с тобой (" + dist + " бл.).";
                }
            }
        }
        String homeSuffix = "";
        if (this.homePos != null) {
            String homeCoords = "X:" + this.homePos.getX() + " Y:" + this.homePos.getY() + " Z:" + this.homePos.getZ();
            if (this.homeDimension != null && !this.homeDimension.equals(this.level().dimension().location())) {
                homeSuffix = " Дом (" + homeCoords + ") в другом измерении.";
            } else {
                int dist = (int) Math.round(Math.sqrt(pos.distSqr(this.homePos)));
                homeSuffix = " До дома (" + homeCoords + ") примерно " + dist + " бл.";
            }
        }
        if (this.level().dimension() == Level.NETHER) {
            return "Я в Незере, блять (" + coords + ")." + relSuffix + homeSuffix;
        }
        if (this.level().dimension() == Level.END) {
            return "Я в Энде (" + coords + ")." + relSuffix + homeSuffix;
        }
        String biomePath = this.level().getBiome(pos)
                .unwrapKey()
                .map(key -> key.location().getPath())
                .orElse("unknown");
        String biomeRu = GregSpeech.translateBiome(biomePath);
        if (pos.getY() < 48 && !this.level().canSeeSky(pos)) {
            return "Торчу под землёй, биом — " + biomeRu + " (" + coords + ")." + relSuffix + homeSuffix;
        }
        return "Я тут: " + biomeRu + " (" + coords + ")." + relSuffix + homeSuffix;
    }

    public String replyFood() {
        if (hasSafeFoodInBackpack()) {
            return "У меня в рюкзаке вообще-то есть перекус — открой меня по ПКМ и поделюсь, я не жадный.";
        }
        return "У меня самого в карманах ветер свистит! Иди корову поймай или хлеба напеки, шеф-повар.";
    }

    public String replyMood() {
        if (this.mood >= 50) {
            return "Настроение огонь! С таким корешом хоть на дракона.";
        }
        if (this.mood >= 10) {
            return "Нормальное, рабочее. Пока не бесишь — я добрый.";
        }
        if (this.mood >= -30) {
            return "Ну такое... Подбешиваешь немного, но терпимо.";
        }
        return "Хуёвое, если честно. Перестань меня обижать и дай нормальный шмот — подобрею.";
    }

    public boolean hasSafeFoodInBackpack() {
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack stack = this.inventory.getItem(i);
            if (!stack.isEmpty() && stack.get(DataComponents.FOOD) != null && !isHarmfulFood(stack)) {
                return true;
            }
        }
        return false;
    }

    public void handleDeliveryChoice(Player owner, DeliveryMode choice) {
        handleDeliveryChoice(owner, choice, false);
    }

    public void handleDeliveryChoice(Player owner, DeliveryMode choice, boolean silent) {
        this.awaitingDeliveryChoice = false;
        if (choice == DeliveryMode.KEEP) {
            if (!silent) chat(owner, GregSpeech.modeKeep());
            this.taskCollectedItems.clear();
            if (!runQueuedTaskIfAny(owner)) {
                this.mode = Mode.FOLLOW;
            }
            return;
        }
        if (choice == DeliveryMode.TO_CHEST && !hasAnyLinkedChest()) {
            if (!silent) chat(owner, GregSpeech.chestNotFound());
            this.awaitingDeliveryChoice = true;
            return;
        }
        startDelivery(owner, choice, silent);
    }

    public void startChoppingWood(int amount) {
        startChoppingWood(this.getOwner(), amount, null);
    }

    public void startChoppingWood(int amount, String wood) {
        startChoppingWood(this.getOwner(), amount, wood);
    }

    public void startChoppingWood(Player owner, int amount, String wood) {
        if (this.isPassenger()) {
            this.stopRiding();
        }
        this.woodFilter = (wood == null || wood.isBlank()) ? null : wood;
        this.routine = new GregCommandParser.ParsedCommand(
                GregCommandParser.Action.CHOP_WOOD, amount, this.woodFilter, null);
        clearCurrentChopTarget();
        restorePreFishingMainHand();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        clearTakeContainerState();
        resetNavigationState();
        this.awaitingDeliveryChoice = false;
        this.failedTargetsInRow = 0;
        this.woodTargetAmount = Math.max(1, amount);
        this.woodCollected = 0;
        if (!this.executingQueuedStep) {
            this.taskCollectedItems.clear();
        }
        this.searchCooldown = 0;
        this.mode = Mode.CHOP_WOOD;
        this.setTarget(null);
        ensureAxeEquipped();
        if (owner != null) {
            HitResult hit = owner.pick(24.0, 0.0f, false);
            if (hit.getType() == HitResult.Type.BLOCK) {
                BlockPos looked = ((BlockHitResult) hit).getBlockPos();
                if (this.level().hasChunkAt(looked) && wantedLog(this.level().getBlockState(looked), this.woodFilter)) {
                    BlockPos bottom = getTrunkBottom(looked);
                    List<BlockPos> logs = collectTreeLogs(bottom, 96, this.woodFilter);
                    if (isNaturalTree(logs)) {
                        this.currentLogPos = bottom.immutable();
                        this.currentTreeLogs = logs;
                        this.chopProgress = 0;
                        BlockState logState = this.level().getBlockState(bottom);
                        ItemStack held = this.getMainHandItem();
                        float toolSpeed = held.isEmpty() ? 1.0f : Math.max(1.0f, held.getDestroySpeed(logState));
                        int ticksPerLog = Math.max(4, Math.round(14.0f / toolSpeed));
                        this.chopDuration = Math.min(200, Math.max(15, logs.size() * ticksPerLog));
                    }
                }
            }
        }
        if (this.getMainHandItem().isEmpty()) {
            adjustMood(-4);
            addTrait(RelationshipTrait.ABUSIVE, 1);
            recordEvent(GregDialogueEngine.EventType.CHOPPED_BAREHAND, "");
        }
    }

    public boolean startFishing(int amount) {
        if (!ensureFishingRodEquipped()) {
            return false;
        }
        if (this.isPassenger()) {
            this.stopRiding();
        }
        clearCurrentChopTarget();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        resetNavigationState();
        this.awaitingDeliveryChoice = false;
        this.failedTargetsInRow = 0;
        this.fishTargetAmount = Math.max(1, amount);
        this.fishCaught = 0;
        this.fishActualFishCaught = 0;
        if (!this.executingQueuedStep) {
            this.taskCollectedItems.clear();
        }
        this.searchCooldown = 0;
        this.routine = new GregCommandParser.ParsedCommand(GregCommandParser.Action.FISH, amount);
        this.mode = Mode.FISH;
        this.setTarget(null);
        return true;
    }

    private void clearFishingState() {
        this.fishingStandPos = null;
        this.fishingWaterPos = null;
        this.fishingLineCast = false;
        this.fishingWaitTicks = 0;
        this.fishingBiteTicks = 0;
        syncFishingVisuals();
    }

    private boolean ensureFishingRodEquipped() {
        ItemStack current = this.getMainHandItem();
        boolean holdingRod = current.getItem() instanceof FishingRodItem;
        float bestScore = holdingRod ? scoreAuxItem(current) : -1.0f;
        int bestSlot = -1;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack candidate = this.inventory.getItem(i);
            if (!candidate.isEmpty() && candidate.getItem() instanceof FishingRodItem) {
                float s = scoreAuxItem(candidate);
                if (s > bestScore + 0.01f) {
                    bestScore = s;
                    bestSlot = i;
                }
            }
        }
        if (bestSlot == -1) {
            return holdingRod;
        }
        ItemStack prevMain = this.equipment.getItem(4).copy();
        if (!holdingRod) {
            this.preFishingMainHandSlot = bestSlot;
            this.preFishingMainHandSnapshot = prevMain.copy();
        }
        ItemStack rodCopy = this.inventory.getItem(bestSlot).copy();
        this.inventory.setItem(bestSlot, prevMain);
        this.inventory.setChanged();
        this.equipment.setItem(4, rodCopy);
        syncSafeFoodCount();
        syncGearScore();
        return true;
    }

    private void restorePreFishingMainHand() {
        int savedSlot = this.preFishingMainHandSlot;
        if (savedSlot < 0) {
            return;
        }
        ItemStack snap = this.preFishingMainHandSnapshot.copy();
        this.preFishingMainHandSlot = -1;
        this.preFishingMainHandSnapshot = ItemStack.EMPTY;

        ItemStack currentMain = this.equipment.getItem(4);
        if (!currentMain.isEmpty() && !(currentMain.getItem() instanceof FishingRodItem)) {
            return;
        }

        if (!snap.isEmpty()) {
            int foundIdx = -1;
            if (savedSlot >= 0 && savedSlot < this.inventory.getContainerSize()) {
                ItemStack cand = this.inventory.getItem(savedSlot);
                if (!cand.isEmpty() && ItemStack.isSameItemSameComponents(cand, snap)) {
                    foundIdx = savedSlot;
                }
            }
            if (foundIdx < 0) {
                for (int i = 0; i < this.inventory.getContainerSize(); i++) {
                    ItemStack cand = this.inventory.getItem(i);
                    if (!cand.isEmpty() && ItemStack.isSameItemSameComponents(cand, snap)) {
                        foundIdx = i;
                        break;
                    }
                }
            }
            if (foundIdx >= 0) {
                ItemStack rodBack = currentMain.copy();
                ItemStack restored = this.inventory.getItem(foundIdx).copy();
                this.equipment.setItem(4, restored);
                this.inventory.setItem(foundIdx, rodBack);
                this.equipment.setChanged();
                this.inventory.setChanged();
                syncEquipmentToEntity();
                syncSafeFoodCount();
                syncGearScore();
            }
        } else if (currentMain.getItem() instanceof FishingRodItem) {
            int emptySlot = findFirstEmptyBackpackSlot();
            if (emptySlot >= 0) {
                this.inventory.setItem(emptySlot, currentMain.copy());
                this.equipment.setItem(4, ItemStack.EMPTY);
                this.equipment.setChanged();
                this.inventory.setChanged();
                syncEquipmentToEntity();
                syncSafeFoodCount();
                syncGearScore();
            }
        }
    }

    private void startDelivery(Player owner, DeliveryMode target) {
        startDelivery(owner, target, false);
    }

    private void startDelivery(Player owner, DeliveryMode target, boolean silent) {
        if (this.isPassenger()) {
            this.stopRiding();
        }
        this.activeDeliveryTarget = target;
        this.deliveryStops.clear();
        this.deliveryStopsVisited = 0;
        this.deliveryBlockedRetries = 0;
        if (target == DeliveryMode.TO_CHEST) {
            buildChestDeliveryStops();
        }
        this.mode = Mode.DELIVERING;
        resetNavigationState();
        if (!silent) {
            if (target == DeliveryMode.TO_CHEST) {
                chat(owner, GregSpeech.deliverToChestStart());
            } else {
                chat(owner, GregSpeech.deliverToOwnerStart());
            }
        }
    }

    private void resetNavigationState() {
        this.repathCooldown = 0;
        this.stuckTicks = 0;
        this.lastTrackedPos = this.position();
        this.baritoneNav.reset(this);
    }

    private void clearBreakProgress() {
        if (this.level() instanceof ServerLevel serverLevel) {
            if (this.currentLogPos != null) {
                serverLevel.destroyBlockProgress(this.getId(), this.currentLogPos, -1);
            }
            if (this.currentLeafPos != null) {
                serverLevel.destroyBlockProgress(this.getId(), this.currentLeafPos, -1);
            }
            if (this.currentOrePos != null) {
                serverLevel.destroyBlockProgress(this.getId(), this.currentOrePos, -1);
            }
            if (this.currentTunnelBlock != null) {
                serverLevel.destroyBlockProgress(this.getId(), this.currentTunnelBlock, -1);
            }
            if (this.currentBuildBlock != null) {
                serverLevel.destroyBlockProgress(this.getId(), this.currentBuildBlock, -1);
            }
        }
        this.baritoneNav.clearBreakProgress(this);
        this.chopProgress = 0;
        this.leafProgress = 0;
        this.mineProgress = 0;
        this.buildProgress = 0;
        this.currentLeafPos = null;
    }

    private void clearCurrentChopTarget() {
        clearBreakProgress();
        this.currentLogPos = null;
        this.currentTreeLogs.clear();
        this.chopDuration = 0;
        this.treeOrigin = null;
        this.treeBest = null;
        this.treeCursor = 0;
    }

    private void cleanupBlacklist() {
        long now = this.level().getGameTime();
        this.unreachableBlocks.entrySet().removeIf(entry -> entry.getValue() <= now);
    }

    void blacklistBlock(BlockPos pos) {
        long expireAt = this.level().getGameTime() + BLACKLIST_DURATION;
        this.unreachableBlocks.put(pos.immutable(), expireAt);
    }

    private boolean isBlacklisted(BlockPos pos) {
        Long expireAt = this.unreachableBlocks.get(pos);
        return expireAt != null && expireAt > this.level().getGameTime();
    }

    Deque<BlockPos> getReturnBreadcrumbs() {
        return this.returnBreadcrumbs;
    }

    String getBreadcrumbDim() {
        return this.breadcrumbDim;
    }

    private boolean isDisposableNavItem(ItemStack st) {
        if (st.isEmpty() || isGregWand(st)) return false;
        return st.is(Items.COBBLESTONE) || st.is(Items.COBBLED_DEEPSLATE)
                || st.is(Items.DIRT) || st.is(Items.COARSE_DIRT)
                || st.is(Items.NETHERRACK) || st.is(Items.TUFF)
                || st.is(Items.ANDESITE) || st.is(Items.DIORITE) || st.is(Items.GRANITE)
                || st.is(Items.STONE) || st.is(Items.DEEPSLATE)
                || st.is(Items.BASALT) || st.is(Items.BLACKSTONE);
    }

    boolean hasDisposableNavBlocks() {
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            if (isDisposableNavItem(this.inventory.getItem(i))) {
                return true;
            }
        }
        return false;
    }

    boolean consumeDisposableNavBlock(BlockPos placePos) {
        BlockState existing = this.level().getBlockState(placePos);
        if (!existing.canBeReplaced() && existing.getFluidState().isEmpty()) {
            return false;
        }
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!isDisposableNavItem(st) || !(st.getItem() instanceof BlockItem bi)) {
                continue;
            }
            BlockState placeState = bi.getBlock().defaultBlockState();
            this.level().setBlock(placePos, placeState, 3);
            st.shrink(1);
            this.inventory.setChanged();
            this.playSound(placeState.getSoundType().getPlaceSound(), 0.7f, 1.0f);
            this.swing(InteractionHand.OFF_HAND);
            return true;
        }
        return false;
    }

    boolean canBreakNavBlock(BlockPos pos, BlockState st) {
        if (st.isAir() || st.getDestroySpeed(this.level(), pos) < 0.0f) {
            return false;
        }
        if (this.level().getBlockEntity(pos) != null) {
            return false;
        }
        Block b = st.getBlock();
        boolean natural = b == Blocks.STONE || b == Blocks.DEEPSLATE || b == Blocks.TUFF
                || b == Blocks.COBBLESTONE || b == Blocks.COBBLED_DEEPSLATE
                || b == Blocks.MOSS_BLOCK || b == Blocks.MOSS_CARPET
                || b == Blocks.MUD || b == Blocks.ROOTED_DIRT || b == Blocks.PODZOL
                || b == Blocks.SOUL_SAND || b == Blocks.SOUL_SOIL || b == Blocks.SNOW_BLOCK
                || b == Blocks.ANDESITE || b == Blocks.DIORITE || b == Blocks.GRANITE
                || b == Blocks.CALCITE || b == Blocks.DRIPSTONE_BLOCK
                || b == Blocks.DIRT || b == Blocks.COARSE_DIRT || b == Blocks.GRASS_BLOCK
                || b == Blocks.GRAVEL || b == Blocks.SAND || b == Blocks.SANDSTONE
                || b == Blocks.CLAY || b == Blocks.NETHERRACK
                || b == Blocks.BASALT || b == Blocks.BLACKSTONE
                || st.is(BlockTags.LEAVES)
                || st.is(BlockTags.COAL_ORES) || st.is(BlockTags.IRON_ORES)
                || st.is(BlockTags.COPPER_ORES) || st.is(BlockTags.GOLD_ORES)
                || st.is(BlockTags.REDSTONE_ORES) || st.is(BlockTags.LAPIS_ORES)
                || st.is(BlockTags.DIAMOND_ORES) || st.is(BlockTags.EMERALD_ORES);
        if (!natural) {
            return false;
        }
        if (this.homePos != null && pos.distSqr(this.homePos) <= 64.0
                && Math.abs(pos.getY() - this.homePos.getY()) <= 8) {
            return false;
        }
        if (isInsideBuildArea(pos)) {
            return false;
        }
        if (hasValidBuildZone()) {
            int minX = Math.min(this.zonePos1.getX(), this.zonePos2.getX());
            int maxX = Math.max(this.zonePos1.getX(), this.zonePos2.getX());
            int minY = Math.min(this.zonePos1.getY(), this.zonePos2.getY()) - 2;
            int maxY = Math.max(this.zonePos1.getY(), this.zonePos2.getY()) + 8;
            int minZ = Math.min(this.zonePos1.getZ(), this.zonePos2.getZ());
            int maxZ = Math.max(this.zonePos1.getZ(), this.zonePos2.getZ());
            if (pos.getX() >= minX && pos.getX() <= maxX
                    && pos.getY() >= minY && pos.getY() <= maxY
                    && pos.getZ() >= minZ && pos.getZ() <= maxZ) {
                return false;
            }
        }
        for (Direction dir : Direction.values()) {
            BlockPos nb = pos.relative(dir);
            if (this.level().getFluidState(nb).is(FluidTags.LAVA)
                    || this.level().getFluidState(nb).is(FluidTags.WATER)) {
                return false;
            }
        }
        return true;
    }

    boolean breakNavBlockWithDrops(ServerLevel sl, BlockPos pos, BlockState st, Player owner) {
        List<ItemStack> drops = Block.getDrops(st, sl, pos, sl.getBlockEntity(pos), this, this.getMainHandItem());
        if (!sl.destroyBlock(pos, false, this)) {
            return false;
        }
        for (ItemStack d : drops) {
            if (d.isEmpty()) continue;
            ItemStack rem = this.inventory.addItem(d);
            if (!rem.isEmpty()) {
                this.spawnAtLocation(rem);
            }
        }
        syncSafeFoodCount();
        damageMainHandTool(1, owner);
        return true;
    }

    private NavStatus navigateTowardTarget(BlockPos targetPos, int reachAccuracy, double speed) {
        boolean allowModify = (this.mode == Mode.GO_HOME
                || this.mode == Mode.DELIVERING
                || this.mode == Mode.FOLLOW
                || this.mode == Mode.GO_CONTEXT_POS
                || this.mode == Mode.MINE_ORE
                || this.mode == Mode.SMELT);

        if (this.baritoneNav.isActive() && this.baritoneNav.isActiveFor(targetPos)) {
            this.getNavigation().stop();
            GregNavigator.Status st = this.baritoneNav.tickMove(
                    this, targetPos, Math.max(1, reachAccuracy), speed, allowModify, getOwner());
            return st == GregNavigator.Status.BLOCKED ? NavStatus.BLOCKED : NavStatus.MOVING;
        }

        BlockPos originNow = this.blockPosition();
        boolean shortFlat = originNow.distSqr(targetPos) <= 32.0 * 32.0
                && Math.abs(targetPos.getY() - originNow.getY()) <= 3;

        if (!shortFlat) {
            this.getNavigation().stop();
            GregNavigator.Status st = this.baritoneNav.tickMove(
                    this, targetPos, Math.max(1, reachAccuracy), speed, allowModify, getOwner());
            return st == GregNavigator.Status.BLOCKED ? NavStatus.BLOCKED : NavStatus.MOVING;
        }

        if (this.repathCooldown > 0) {
            this.repathCooldown--;
        }

        if (this.lastTrackedPos == null) {
            this.lastTrackedPos = this.position();
        } else if (this.tickCount % STUCK_CHECK_INTERVAL == 0) {
            double movedSq = this.position().distanceToSqr(this.lastTrackedPos);
            this.lastTrackedPos = this.position();
            if (movedSq < 0.09) {
                this.stuckTicks += STUCK_CHECK_INTERVAL;
                this.repathCooldown = 0;
            } else {
                this.stuckTicks = 0;
            }
        }

        if (this.stuckTicks >= 35) {
            this.getNavigation().stop();
            GregNavigator.Status st = this.baritoneNav.tickMove(
                    this, targetPos, Math.max(1, reachAccuracy), speed, allowModify, getOwner());
            return st == GregNavigator.Status.BLOCKED ? NavStatus.BLOCKED : NavStatus.MOVING;
        }

        if (this.repathCooldown <= 0 || this.getNavigation().isDone()) {
            Path direct = this.getNavigation().createPath(targetPos, reachAccuracy);
            if (direct != null && direct.canReach()) {
                this.getNavigation().moveTo(direct, speed);
                this.repathCooldown = REPATH_INTERVAL;
                return NavStatus.MOVING;
            }
            this.getNavigation().stop();
            GregNavigator.Status st = this.baritoneNav.tickMove(
                    this, targetPos, Math.max(1, reachAccuracy), speed, allowModify, getOwner());
            return st == GregNavigator.Status.BLOCKED ? NavStatus.BLOCKED : NavStatus.MOVING;
        }

        return NavStatus.MOVING;
    }

    private void tickBreadcrumbs() {
        if (this.tickCount % 20 != 0) return;
        String currentDim = this.level().dimension().location().toString();
        if (!currentDim.equals(this.breadcrumbDim)) {
            this.returnBreadcrumbs.clear();
            this.breadcrumbDim = currentDim;
        }
        if (!this.onGround()) return;
        BlockPos cur = this.blockPosition();
        if (!isStandableSpot(cur)) return;
        BlockPos last = this.returnBreadcrumbs.peekLast();
        if (last == null || cur.distSqr(last) >= 36.0) {
            this.returnBreadcrumbs.addLast(cur.immutable());
            while (this.returnBreadcrumbs.size() > 80) {
                this.returnBreadcrumbs.removeFirst();
            }
        }
    }

    private boolean isStandableSpot(BlockPos pos) {
        BlockState ground = this.level().getBlockState(pos.below());
        BlockState feet = this.level().getBlockState(pos);
        BlockState head = this.level().getBlockState(pos.above());
        return ground.isSolid() && !feet.isSolid() && !head.isSolid();
    }

    // =========================================================================
    // НАБЛЮДЕНИЕ ЗА ВЛАДЕЛЬЦЕМ, ШМОТОМ И ОКРУЖЕНИЕМ
    // =========================================================================

    private int computeGearScore() {
        int score = 0;
        for (int i = 0; i < GregMenu.EQUIP_SLOTS; i++) {
            ItemStack stack = this.equipment.getItem(i);
            if (stack.isEmpty()) continue;
            String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            if (path.contains("netherite")) score += 5;
            else if (path.contains("diamond")) score += 4;
            else if (path.contains("iron")) score += 3;
            else if (path.contains("golden") || path.contains("chainmail")) score += 2;
            else score += 1;
        }
        return score;
    }

    private void syncGearScore() {
        this.lastGearScore = computeGearScore();
    }

    private void tickOwnerAndWorldReactions(Player owner, boolean inCombat) {
        boolean isNightNow = (this.level().getDayTime() % 24000L) >= 13000L && (this.level().getDayTime() % 24000L) <= 23000L;
        boolean inCaveNow = this.level().dimension() == Level.OVERWORLD
                && this.blockPosition().getY() < 48
                && !this.level().canSeeSky(this.blockPosition())
                && !isAtHome();
        boolean inNetherNow = this.level().dimension() == Level.NETHER;
        boolean inEndNow = this.level().dimension() == Level.END;

        if (!this.stateInitialized) {
            this.lastOwnerHealth = owner.getHealth();
            this.lastOwnerAlive = owner.isAlive();
            this.lastOwnerSleeping = owner.isSleeping();
            this.lastWasNight = isNightNow;
            this.lastWasInCave = inCaveNow;
            this.lastWasNether = inNetherNow;
            this.lastWasEnd = inEndNow;
            this.lastGearScore = computeGearScore();
            this.stateInitialized = true;
            return;
        }

        // 1. Реакция на смерть и возрождение владельца
        boolean ownerAliveNow = owner.isAlive();
        if (this.lastOwnerAlive && !ownerAliveNow) {
            this.ownerDeathsSeen++;
            addTrait(RelationshipTrait.RECKLESS, 2);
            String dDim = owner.level().dimension().location().toString();
            recordDeathPos(owner.blockPosition(), dDim);
            recordEchoSpot(owner.blockPosition(), dDim, "DEATH");
            setContextPos(owner.blockPosition(), dDim, "место смерти");
            chat(owner, GregSpeech.ownerDied());
        } else if (!this.lastOwnerAlive && ownerAliveNow) {
            this.ownerRespawnGrace = 100;
            this.lastOwnerPos = owner.position();
            chat(owner, GregSpeech.ownerRespawned());
        }
        this.lastOwnerAlive = ownerAliveNow;

        // 2. Реакция на урон по владельцу + авто-защита от обидчика
        float ownerHpNow = owner.getHealth();
        if (ownerAliveNow && ownerHpNow < this.lastOwnerHealth - 0.5f) {
            // Если владельца кто-то ударил — вступаемся (кроме крипера!)
            if ((this.mode == Mode.FOLLOW || this.mode == Mode.GUARD) && !inCombat) {
                LivingEntity attacker = owner.getLastHurtByMob();
                if (attacker != null && attacker.isAlive()
                        && !(attacker instanceof Creeper)
                        && !attacker.getUUID().equals(this.ownerUuid)
                        && this.distanceToSqr(attacker) < 256.0) {
                    this.setTarget(attacker);
                }
            }

            if (owner.isOnFire()) {
                addTrait(RelationshipTrait.RECKLESS, 1);
                recordEvent(GregDialogueEngine.EventType.OWNER_ON_FIRE, "");
            } else if (ownerHpNow <= 6.0f) {
                addTrait(RelationshipTrait.RECKLESS, 1);
                recordEvent(GregDialogueEngine.EventType.OWNER_NEAR_DEATH, "");
            }

            if (this.ownerHurtCooldown <= 0 && this.distanceToSqr(owner) < 625.0) {
                if (owner.isOnFire()) {
                    chat(owner, GregSpeech.ownerOnFire());
                } else if (ownerHpNow <= 6.0f) {
                    chat(owner, GregSpeech.ownerLowHp());
                } else if (!isInVoiceConversation()) {
                    chat(owner, GregSpeech.ownerHurt());
                }
                this.ownerHurtCooldown = 220;
            }
        }
        this.lastOwnerHealth = ownerHpNow;

        // 3. Реакция на сон владельца
        boolean sleepingNow = owner.isSleeping();
        if (!this.lastOwnerSleeping && sleepingNow && this.ownerSleepCooldown <= 0 && this.distanceToSqr(owner) < 400.0) {
            if (!isInVoiceConversation()) {
                chat(owner, GregSpeech.ownerSleeping());
            }
            this.ownerSleepCooldown = 600;
        }
        this.lastOwnerSleeping = sleepingNow;

        // 4. Реакция на голод владельца (проверяем раз в 2 сек)
        if (this.tickCount % 40 == 0 && ownerAliveNow && !owner.isCreative() && !owner.isSpectator()) {
            if (owner.getFoodData().getFoodLevel() <= 6 && this.ownerHungryCooldown <= 0 && this.distanceToSqr(owner) < 400.0) {
                if (!isInVoiceConversation()) {
                    chat(owner, GregSpeech.ownerHungry());
                }
                this.ownerHungryCooldown = 1800;
            }
        }

        // 5. Реакция на обновление экипировки (проверяем раз в 2 сек, чтобы не спамил на каждый клик)
        if (this.tickCount % 40 == 0) {
            int currentScore = computeGearScore();
            if (currentScore != this.lastGearScore) {
                if (this.gearCommentCooldown <= 0) {
                    if (currentScore >= this.lastGearScore + 3) {
                        adjustMood(6);
                        addTrait(RelationshipTrait.GENEROUS, 2);
                        if (!isInVoiceConversation()) {
                            chat(owner, GregSpeech.gearUpgrade());
                        }
                        this.gearCommentCooldown = 160;
                    } else if (currentScore == 0 && this.lastGearScore >= 3) {
                        adjustMood(-5);
                        if (!isInVoiceConversation()) {
                            chat(owner, GregSpeech.gearStripped());
                        }
                        this.gearCommentCooldown = 160;
                    }
                }
                this.lastGearScore = currentScore;
            }
        }

        // 6. Реакции на смену окружения / рассвет
        if (this.tickCount % 40 == 0 && !inCombat && !this.awaitingDeliveryChoice) {
            if (!isInVoiceConversation()) {
                if (this.lastWasNight && !isNightNow && this.distanceToSqr(owner) < 625.0) {
                    chat(owner, GregSpeech.ambientDawn());
                    this.ambientCooldown = 1400;
                } else if (!this.lastWasNether && inNetherNow) {
                    chat(owner, GregSpeech.ambientNether());
                    this.ambientCooldown = 1400;
                } else if (!this.lastWasEnd && inEndNow) {
                    chat(owner, GregSpeech.ambientEnd());
                    this.ambientCooldown = 1400;
                } else if (!this.lastWasInCave && inCaveNow && this.ambientCooldown < 400) {
                    chat(owner, GregSpeech.ambientCave());
                    this.ambientCooldown = 1600;
                }
            }
            this.lastWasNight = isNightNow;
            this.lastWasInCave = inCaveNow;
            this.lastWasNether = inNetherNow;
            this.lastWasEnd = inEndNow;
        }
    }

    private void tickAmbientChatter(Player owner) {
        if (this.ambientCooldown > 0) {
            this.ambientCooldown--;
            return;
        }
        if (isInVoiceConversation()) {
            return;
        }
        if (this.awaitingDeliveryChoice || this.distanceToSqr(owner) > 400.0) {
            return;
        }

        if (this.getHealth() <= this.getMaxHealth() * 0.4f) {
            chat(owner, GregSpeech.ambientLowHp());
            this.ambientCooldown = 1400;
            return;
        }

        if (this.level().isThundering()) {
            if (!isUnderRoof() && this.random.nextInt(2) == 0) {
                chat(owner, GregSpeech.ambientThunder());
                this.ambientCooldown = 2200;
                return;
            }
            if (isIndoors() && this.random.nextInt(3) == 0) {
                chat(owner, GregSpeech.ambientThunderIndoors());
                this.ambientCooldown = 2400;
                return;
            }
        }

        long dayTime = this.level().getDayTime() % 24000L;
        if (dayTime >= 13000L && dayTime <= 23000L && this.random.nextInt(3) == 0) {
            chat(owner, GregSpeech.ambientNight());
            this.ambientCooldown = 2400;
            return;
        }

        if (this.level().isRaining()) {
            if (!isUnderRoof() && this.random.nextInt(3) == 0) {
                chat(owner, GregSpeech.ambientRain());
                this.ambientCooldown = 2400;
                return;
            }
            if (isIndoors() && this.random.nextInt(4) == 0) {
                chat(owner, GregSpeech.ambientRainIndoors());
                this.ambientCooldown = 2400;
                return;
            }
        }

        if ((this.mode == Mode.STAY || this.mode == Mode.FOLLOW) && this.random.nextInt(2) == 0) {
            if (this.lastPoiPos != null
                    && this.lastPoiType != null
                    && this.lastPoiDim != null
                    && this.lastPoiDim.equals(this.level().dimension().location().toString())) {
                int dist = (int) Math.round(Math.sqrt(this.blockPosition().distSqr(this.lastPoiPos)));
                if (dist > 40 && this.random.nextFloat() < 0.20f) {
                    String label = GregDialogueEngine.poiLabelRu(this.lastPoiType);
                    chat(owner, GregSpeech.ambientPoiReminder(label, dist));
                    this.ambientCooldown = 2400;
                    return;
                }
            }
            if (this.random.nextFloat() < 0.35f && GregDialogueEngine.tryProactiveIdleOffer(this, owner)) {
                this.ambientCooldown = 2200;
                return;
            }
            chat(owner, GregSpeech.ambientIdle());
            this.ambientCooldown = 2200;
            return;
        }

        this.ambientCooldown = 700;
    }

    private boolean tickCreeperAvoidance(Player owner) {
        if (this.creeperWarnCooldown > 0) {
            this.creeperWarnCooldown--;
        }
        if (this.creeperDashCooldown > 0) {
            this.creeperDashCooldown--;
        }
        if (isOnStrike()) {
            return false;
        }
        if (this.tickCount % 2 != 0) {
            return false;
        }

        List<Creeper> creepers = this.level().getEntitiesOfClass(
                Creeper.class,
                this.getBoundingBox().inflate(7.0),
                Creeper::isAlive
        );
        if (creepers.isEmpty()) return false;

        Creeper danger = null;
        boolean dangerSwelling = false;
        double closestSq = Double.MAX_VALUE;
        for (Creeper c : creepers) {
            double d = this.distanceToSqr(c);
            boolean swelling = c.getSwellDir() > 0 || c.isIgnited();
            boolean tooClose = (this.mode != Mode.STAY) && d < 16.0;
            if ((swelling || tooClose) && d < closestSq) {
                closestSq = d;
                danger = c;
                dangerSwelling = swelling;
            }
        }

        if (danger == null) return false;

        clearBreakProgress();
        this.fishingLineCast = false;
        this.fishingBiteTicks = 0;
        syncFishingVisuals();
        if (this.getTarget() instanceof Creeper) {
            this.setTarget(null);
        }

        Vec3 away = this.position().subtract(danger.position());
        double horizLen = Math.hypot(away.x, away.z);
        double baseAngle = horizLen > 0.01 ? Math.atan2(away.z, away.x) : this.random.nextDouble() * Math.PI * 2.0;

        BlockPos safeTarget = null;
        double[] angleOffsets = {0.0, 0.52, -0.52, 1.05, -1.05, 1.57, -1.57};
        for (double off : angleOffsets) {
            double a = baseAngle + off;
            double dist = 7.5;
            BlockPos cand = BlockPos.containing(this.getX() + Math.cos(a) * dist, this.getY(), this.getZ() + Math.sin(a) * dist);
            for (int dy = 1; dy >= -2; dy--) {
                BlockPos check = cand.offset(0, dy, 0);
                if (isStandableSpot(check) && isSafeDodgeSpot(check)) {
                    safeTarget = check;
                    break;
                }
            }
            if (safeTarget != null) break;
        }

        if (safeTarget != null) {
            this.getNavigation().moveTo(safeTarget.getX() + 0.5, safeTarget.getY(), safeTarget.getZ() + 0.5, 1.35);
        } else {
            double dirX = Math.cos(baseAngle);
            double dirZ = Math.sin(baseAngle);
            this.getNavigation().moveTo(this.getX() + dirX * 7.5, this.getY(), this.getZ() + dirZ * 7.5, 1.35);
        }

        if (dangerSwelling && this.creeperDashCooldown <= 0) {
            double dx = Math.cos(baseAngle) * 0.36;
            double dz = Math.sin(baseAngle) * 0.36;
            Vec3 cur = this.getDeltaMovement();
            this.setDeltaMovement(dx, Math.max(cur.y, 0.12), dz);
            this.creeperDashCooldown = 25;
        }

        if (this.creeperWarnCooldown <= 0) {
            recordEvent(GregDialogueEngine.EventType.CREEPER_SCARE, "");
            if (!isInVoiceConversation()) {
                chat(owner, dangerSwelling ? GregSpeech.creeperDodge() : GregSpeech.creeper());
            }
            this.creeperWarnCooldown = dangerSwelling ? 120 : 200;
            if (dangerSwelling && owner != null) {
                this.creeperCheckTicks = 35;
                this.creeperCheckOwnerHp = owner.getHealth();
            }
        }
        return true;
    }

    private boolean isSafeDodgeSpot(BlockPos pos) {
        if (this.level().getFluidState(pos).is(FluidTags.LAVA)
                || this.level().getFluidState(pos.below()).is(FluidTags.LAVA)) {
            return false;
        }
        // Не отпрыгиваем в крутой обрыв >3 блоков
        for (int drop = 1; drop <= 3; drop++) {
            if (this.level().getBlockState(pos.below(drop)).isSolid()
                    || this.level().getFluidState(pos.below(drop)).is(FluidTags.WATER)) {
                return true;
            }
        }
        return false;
    }

    private void tickAutoEat(Player owner) {
        if (this.eatCooldown > 0) {
            this.eatCooldown--;
            return;
        }
        if (this.eatNotifyCooldown > 0) {
            this.eatNotifyCooldown--;
        }

        float missingHp = this.getMaxHealth() - this.getHealth();
        if (missingHp < 4.0f) return;

        int bestNormalSlot = -1;
        float bestNormalHeal = 0.0f;
        float bestNormalOverheal = Float.MAX_VALUE;
        int largestSmallSlot = -1;
        float largestSmallHeal = 0.0f;

        int goldenAppleSlot = -1;
        int enchantedAppleSlot = -1;

        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack stack = this.inventory.getItem(i);
            if (stack.isEmpty()) continue;

            FoodProperties food = stack.get(DataComponents.FOOD);
            if (food == null) continue;
            if (isHarmfulFood(stack)) continue;

            if (stack.is(Items.GOLDEN_APPLE)) {
                if (goldenAppleSlot == -1) goldenAppleSlot = i;
                continue;
            }
            if (stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
                if (enchantedAppleSlot == -1) enchantedAppleSlot = i;
                continue;
            }

            float heal = Math.max(2.0f, food.nutrition());
            if (heal >= missingHp) {
                float overheal = heal - missingHp;
                if (overheal < bestNormalOverheal) {
                    bestNormalOverheal = overheal;
                    bestNormalSlot = i;
                    bestNormalHeal = heal;
                }
            } else if (heal > largestSmallHeal) {
                largestSmallHeal = heal;
                largestSmallSlot = i;
            }
        }

        int chosenSlot = -1;
        float healAmount = 0.0f;

        if (bestNormalSlot != -1) {
            chosenSlot = bestNormalSlot;
            healAmount = bestNormalHeal;
        } else if (largestSmallSlot != -1) {
            chosenSlot = largestSmallSlot;
            healAmount = largestSmallHeal;
        } else if (this.getHealth() <= this.getMaxHealth() * 0.35f) {
            if (goldenAppleSlot != -1) {
                chosenSlot = goldenAppleSlot;
                healAmount = 12.0f;
            } else if (enchantedAppleSlot != -1) {
                chosenSlot = enchantedAppleSlot;
                healAmount = 20.0f;
            }
        }

        if (chosenSlot == -1) return;

        ItemStack foodStack = this.inventory.getItem(chosenSlot);
        Item returnItem = getFoodContainerRemainder(foodStack);

        foodStack.shrink(1);
        this.inventory.setChanged();

        if (returnItem != null) {
            addToBackpackOrDrop(new ItemStack(returnItem, 1));
        }
        syncSafeFoodCount();

        this.heal(healAmount);
        adjustMood(3);
        this.playSound(SoundEvents.GENERIC_EAT, 1.0f, 1.0f);
        this.swing(InteractionHand.OFF_HAND);
        this.eatCooldown = 60;

        if (this.eatNotifyCooldown <= 0) {
            if (!isInVoiceConversation()) {
                chat(owner, GregSpeech.eat(Math.round(this.getHealth()), Math.round(this.getMaxHealth())));
            }
            this.eatNotifyCooldown = 200;
        }
    }

    private boolean isHarmfulFood(ItemStack stack) {
        return stack.is(Items.ROTTEN_FLESH)
                || stack.is(Items.SPIDER_EYE)
                || stack.is(Items.PUFFERFISH)
                || stack.is(Items.POISONOUS_POTATO)
                || stack.is(Items.SUSPICIOUS_STEW)
                || stack.is(Items.CHORUS_FRUIT);
    }

    private Item getFoodContainerRemainder(ItemStack stack) {
        if (stack.is(Items.MUSHROOM_STEW) || stack.is(Items.BEETROOT_SOUP) || stack.is(Items.RABBIT_STEW)) {
            return Items.BOWL;
        }
        if (stack.is(Items.HONEY_BOTTLE)) {
            return Items.GLASS_BOTTLE;
        }
        return null;
    }

    private void addToBackpackOrDrop(ItemStack stack) {
        ItemStack remainder = this.inventory.addItem(stack);
        if (!remainder.isEmpty()) {
            this.spawnAtLocation(remainder);
        }
        syncSafeFoodCount();
    }

    private void damageMainHandTool(int amount, Player owner) {
        damageMainHandTool(amount, owner, false);
    }

    private boolean damageMainHandTool(int amount, Player owner, boolean suppressBreakChat) {
        ItemStack held = this.getMainHandItem();
        if (held.isEmpty() || !held.isDamageableItem() || amount <= 0) return false;

        String itemName = held.getHoverName().getString();
        int beforeRemaining = held.getMaxDamage() - held.getDamageValue();

        held.hurtAndBreak(amount, this, EquipmentSlot.MAINHAND);
        syncEntityToEquipment();
        syncGearScore();

        ItemStack after = this.getMainHandItem();
        if (after.isEmpty()) {
            this.lowDurabilityWarned = false;
            if (!suppressBreakChat) {
                chat(owner, GregSpeech.toolBroken(itemName));
            }
            return true;
        }

        int remaining = after.getMaxDamage() - after.getDamageValue();
        int warnThreshold = Math.max(10, after.getMaxDamage() / 10);
        if (remaining <= warnThreshold && (beforeRemaining > warnThreshold || !this.lowDurabilityWarned)) {
            this.lowDurabilityWarned = true;
            chat(owner, GregSpeech.toolLow(itemName, remaining));
        }
        return false;
    }

    // =========================================================================
    // ОСНОВНОЙ ЦИКЛ (TICK)
    // =========================================================================

    @Override
    public void tick() {
        super.tick();
        if (this.getVehicle() instanceof Boat boat) {
            this.yBodyRot = boat.getYRot();
            this.yBodyRotO = boat.yRotO;
        }
        if (this.level().isClientSide) return;

        if (this.combatTalkCooldown > 0) this.combatTalkCooldown--;
        if (this.hurtTalkCooldown > 0) this.hurtTalkCooldown--;
        if (this.friendlyFireCooldown > 0) this.friendlyFireCooldown--;
        if (this.ownerHurtCooldown > 0) this.ownerHurtCooldown--;
        if (this.ownerHungryCooldown > 0) this.ownerHungryCooldown--;
        if (this.ownerSleepCooldown > 0) this.ownerSleepCooldown--;
        if (this.gearCommentCooldown > 0) this.gearCommentCooldown--;
        if (this.askFoodCooldown > 0) this.askFoodCooldown--;
        if (this.backpackWarnCooldown > 0) this.backpackWarnCooldown--;
        if (this.poiCooldown > 0) this.poiCooldown--;
        if (this.hazardCooldown > 0) this.hazardCooldown--;
        if (this.cheatCommentCooldown > 0) this.cheatCommentCooldown--;
        if (this.shoutCooldown > 0) this.shoutCooldown--;
        if (this.followArrivalCommentCooldown > 0) this.followArrivalCommentCooldown--;
        if (this.anomalyCooldown > 0) this.anomalyCooldown--;
        if (this.ownerRespawnGrace > 0) this.ownerRespawnGrace--;
        if (this.afkWarnCooldown > 0) this.afkWarnCooldown--;
        if (this.ownerToolWarnCooldown > 0) this.ownerToolWarnCooldown--;
        if (this.phantomWarnCooldown > 0) this.phantomWarnCooldown--;
        if (this.poiScanCooldown > 0) this.poiScanCooldown--;
        if (this.witnessCreeperIgniteCooldown > 0) this.witnessCreeperIgniteCooldown--;
        if (this.witnessVillagerHitCooldown > 0) this.witnessVillagerHitCooldown--;
        if (this.witnessCreeperMeleeCooldown > 0) this.witnessCreeperMeleeCooldown--;
        if (this.witnessPassiveHitCooldown > 0) this.witnessPassiveHitCooldown--;
        if (this.mineWeakWarnCooldown > 0) this.mineWeakWarnCooldown--;
        if (this.mineLavaWarnCooldown > 0) this.mineLavaWarnCooldown--;
        if (this.mineValuableWarnCooldown > 0) this.mineValuableWarnCooldown--;
        if (this.mineTunnelCommentCooldown > 0) this.mineTunnelCommentCooldown--;
        if (this.huntAttackCooldown > 0) this.huntAttackCooldown--;
        if (this.huntLootWaitTicks > 0) this.huntLootWaitTicks--;
        if (this.huntBerryCommentCooldown > 0) this.huntBerryCommentCooldown--;
        if (this.torchPlaceCooldown > 0) this.torchPlaceCooldown--;
        if (this.torchCraftCooldown > 0) this.torchCraftCooldown--;
        if (this.mineAtmoCooldown > 0) this.mineAtmoCooldown--;
        if (this.torchEmptyWarnCooldown > 0) this.torchEmptyWarnCooldown--;
        if (this.torchCommentCooldown > 0) this.torchCommentCooldown--;
        if (this.shieldDisabledTicks > 0) this.shieldDisabledTicks--;
        if (this.shieldHoldTicks > 0) this.shieldHoldTicks--;
        if (this.shieldBlockTalkCooldown > 0) this.shieldBlockTalkCooldown--;
        if (this.rangedTalkCooldown > 0) this.rangedTalkCooldown--;
        if (this.rangedNoArrowsCooldown > 0) this.rangedNoArrowsCooldown--;
        if (this.mutualAidCooldown > 0) this.mutualAidCooldown--;
        if (this.activityCommentCooldown > 0) this.activityCommentCooldown--;
        if (this.coolItemCommentCooldown > 0) this.coolItemCommentCooldown--;
        if (this.idleLookTicks > 0) this.idleLookTicks--;
        if (this.idleWalkTimeout > 0) this.idleWalkTimeout--;
        if (this.ownerEffectCommentCooldown > 0) this.ownerEffectCommentCooldown--;
        if (this.raidBossCommentCooldown > 0) this.raidBossCommentCooldown--;
        if (this.structureCommentCooldown > 0) this.structureCommentCooldown--;
        if (this.jukeboxCommentCooldown > 0) this.jukeboxCommentCooldown--;
        if (this.advancementCommentCooldown > 0) this.advancementCommentCooldown--;
        if (this.guideWaitAnnounceCooldown > 0) this.guideWaitAnnounceCooldown--;
        if (this.jukeboxDancing) {
            this.setShiftKeyDown((this.tickCount / 10) % 2 == 0);
        } else if (this.isShiftKeyDown()) {
            this.setShiftKeyDown(false);
        }
        if (this.repeatResetTicks > 0) {
            this.repeatResetTicks--;
            if (this.repeatResetTicks == 0) {
                this.repeatCount = 0;
                this.lastChatKey = "";
            }
        }

        if (this.chatSessionTicks > 0) {
            this.chatSessionTicks--;
            if (this.chatSessionTicks == 0) {
                this.pendingTopic = GregDialogueEngine.PendingTopic.NONE;
                clearPendingBargain();
            }
        }

        // Пассивное остывание обиды (+2 к настроению раз в минуту, пока mood < 0)
        this.passiveMoodTicks++;
        if (this.passiveMoodTicks >= 1200) {
            this.passiveMoodTicks = 0;
            if (this.mood < 0) {
                adjustMood(2);
            }
        }

        if (this.tickCount % 100 == 0 && !this.unreachableBlocks.isEmpty()) {
            cleanupBlacklist();
        }
        if (this.tickCount % 100 == 0 && !this.recentEvents.isEmpty()) {
            cleanupExpiredEvents();
        }

        if (this.tickCount % 5 == 0) {
            this.baritoneNav.tickAutoCloseDoors(this);
        }

        Player owner = this.getOwner();
        tickAutoEat(owner);

        if (owner == null) return;

        // Проверка исхода после упреждающего отскока от шипящего крипера
        if (this.creeperCheckTicks > 0) {
            this.creeperCheckTicks--;
            if (this.creeperCheckTicks == 0) {
                if (owner.isAlive() && owner.getHealth() < this.creeperCheckOwnerHp - 1.5f) {
                    chat(owner, GregSpeech.creeperAfterOwnerHit());
                } else if (this.random.nextBoolean()) {
                    chat(owner, GregSpeech.creeperAfterSafe());
                }
            }
        }

        // Проверка выполнения торга (появилось оружие в руке или дроп рядом)
        if (this.tickCount % 10 == 0
                && this.pendingTopic == GregDialogueEngine.PendingTopic.BARGAIN_CONFIRM
                && this.pendingBargainCommand != null) {
            if (!this.hadCombatWeaponBeforeBargain && hasCombatWeapon()) {
                GregDialogueEngine.onBargainGiftReceived(this, owner);
            } else {
                checkNearbyBargainGiftDrop(owner);
            }
        }

        // Отслеживание подгона безопасной еды в рюкзак (раз в секунду)
        if (this.tickCount % 20 == 0) {
            int safeFoodNow = countSafeFoodItems();
            if (this.lastSafeFoodCount >= 0 && safeFoodNow > this.lastSafeFoodCount) {
                GregDialogueEngine.onReceivedFood(this, owner);
            }
            this.lastSafeFoodCount = safeFoodNow;
        }

        if (tickCreeperAvoidance(owner)) {
            return;
        }

        LivingEntity currentTarget = this.getTarget();
        if (currentTarget instanceof Creeper || (currentTarget != null && currentTarget.getUUID().equals(this.ownerUuid))) {
            this.setTarget(null);
            currentTarget = null;
        }

        // Проверяем, не добил ли Грег свою предыдущую цель
        if (this.lastCombatTarget != null && (!this.lastCombatTarget.isAlive() || this.lastCombatTarget.isDeadOrDying())) {
            this.mobsKilledTotal++;
            addTrait(RelationshipTrait.RELIABLE, 1);
            long nowTick = this.level().getGameTime();
            this.lastKilledMobName = this.lastCombatTarget.getName().getString();
            this.lastKilledMobTick = nowTick;
            this.recentKillTicks.addLast(nowTick);
            while (!this.recentKillTicks.isEmpty() && nowTick - this.recentKillTicks.peekFirst() > 600L) {
                this.recentKillTicks.removeFirst();
            }
            if (this.recentKillTicks.size() >= 3) {
                recordEchoSpot(this.blockPosition(), this.level().dimension().location().toString(), "FIGHT");
            }
            recordEvent(GregDialogueEngine.EventType.MOB_KILLED, this.lastCombatTarget.getName().getString());
            if (this.combatTalkCooldown <= 100) {
                if (!isInVoiceConversation()) {
                    chat(owner, GregSpeech.mobKilled());
                }
                this.combatTalkCooldown = 220;
            }
            this.lastCombatTarget = null;
        }

        boolean inCombat = currentTarget != null && currentTarget.isAlive();
        if (inCombat) {
            this.lastCombatTarget = currentTarget;
            if (!this.wasInCombat) {
                this.fightStartGregHp = this.getHealth();
                this.fightStartOwnerHp = owner.getHealth();
            }
            if (this.getHealth() <= this.getMaxHealth() * 0.25f) {
                recordEchoSpot(this.blockPosition(), this.level().dimension().location().toString(), "DEATH");
            }
        } else if (this.wasInCombat) {
            boolean heavyLoss = (this.fightStartGregHp > 0 && this.fightStartGregHp - this.getHealth() >= this.getMaxHealth() * 0.4f)
                    || (this.fightStartOwnerHp > 0 && this.fightStartOwnerHp - owner.getHealth() >= owner.getMaxHealth() * 0.4f);
            if (heavyLoss) {
                recordEchoSpot(this.blockPosition(), this.level().dimension().location().toString(), "FIGHT");
            }
            this.fightStartGregHp = -1.0f;
            this.fightStartOwnerHp = -1.0f;
        }

        // Наблюдаем за владельцем, шмотом и сменой окружения
        tickReminders(owner);
        tickOwnerAndWorldReactions(owner, inCombat);
        GregDialogueEngine.tickSituationalChatter(this, owner, inCombat);
        GregDialogueEngine.tickEchoSpots(this, owner, inCombat);
        tickAutoTorches(owner, inCombat);
        tickWandZoneParticles(owner);
        tickBreadcrumbs();

        if (this.wasInCombat && !inCombat) {
            resetNavigationState();
        }
        this.wasInCombat = inCombat;

        // Give auto-eating a chance after heavy damage. Never pause escape or combat.
        boolean working = switch (this.mode) {
            case CHOP_WOOD, FISH, MINE_ORE, BUILD, SMELT, FARM -> true;
            default -> false;
        };
        long nowTick = this.level().getGameTime();
        if (working && this.hurtTime > 0) {
            this.restUntil = nowTick + 40;
        }
        if (GregPolicy.rest(working, inCombat, isOnFire() || isInLava() || isInWater(),
                getHealth() <= getMaxHealth() * 0.30f, this.restUntil - nowTick)) {
            clearBreakProgress();
            resetNavigationState();
            getNavigation().stop();
            return;
        }

        if (this.mode == Mode.CHOP_WOOD) {
            if (!inCombat) {
                tickChopWood(owner);
            } else {
                clearBreakProgress();
            }
            return;
        }

        if (this.mode == Mode.MINE_ORE) {
            if (!inCombat) {
                tickMineOre(owner);
            } else {
                clearBreakProgress();
            }
            return;
        }

        if (this.mode == Mode.SMELT) {
            if (!inCombat) {
                tickSmelt(owner);
            }
            return;
        }

        if (this.mode == Mode.BUILD) {
            if (!inCombat) {
                tickBuild(owner);
            } else {
                clearBreakProgress();
            }
            return;
        }

        if (this.mode == Mode.FARM) {
            if (!inCombat) {
                tickFarm(owner);
            } else {
                clearBreakProgress();
            }
            return;
        }

        if (this.mode == Mode.FISH) {
            if (!inCombat) {
                tickFishing(owner);
            } else {
                this.fishingLineCast = false;
                this.fishingBiteTicks = 0;
                syncFishingVisuals();
                restorePreFishingMainHand();
            }
            return;
        }

        if (this.mode == Mode.HUNT_FOOD) {
            if (!inCombat) {
                tickHuntFood(owner);
            }
            return;
        }

        if (this.mode == Mode.GO_HOME) {
            if (!inCombat) {
                tickGoHome(owner);
            }
            return;
        }

        if (this.mode == Mode.DELIVERING) {
            if (!inCombat) {
                tickDelivering(owner);
                if (this.mineResumePending && this.mode != Mode.DELIVERING) {
                    this.mineResumePending = false;
                    this.oreTargetAmount = 0;
                    this.oresCollected = 0;
                }
            }
            return;
        }

        if (this.mode == Mode.GO_CONTEXT_POS) {
            if (!inCombat) {
                tickGoContextPos(owner);
            }
            return;
        }

        if (this.mode == Mode.PICKUP_ITEM) {
            if (!inCombat) {
                tickPickupItem(owner);
            }
            return;
        }

        // Щит, зелья из рюкзака, тактический откат и дальний бой (без авто-переодевания!)
        if (this.potionCooldown > 0) this.potionCooldown--;
        if (this.tacticalRetreatCooldown > 0) this.tacticalRetreatCooldown--;
        if (this.lightningCommentCooldown > 0) this.lightningCommentCooldown--;
        if (this.tickCount % 10 == 0 && this.potionCooldown <= 0) {
            tryDrinkUtilityPotionFromBackpack(owner);
        }
        if (inCombat) {
            ensureBestRangedFromBackpack();
            if (isHoldingRangedWeapon() && findArrowSlotInBackpack() == -1 && this.rangedNoArrowsCooldown <= 0) {
                chat(owner, GregSpeech.rangedOutOfArrows());
                this.rangedNoArrowsCooldown = 400;
            }
            if (tickTacticalCombatBehavior(owner, currentTarget)) {
                tickShieldStance(currentTarget, true);
                return;
            }
        } else if (this.tacticalRetreatTicks > 0) {
            this.tacticalRetreatTicks = 0;
        }
        tickShieldStance(currentTarget, inCombat);

        // Караул у кровати, когда владелец спит
        if (!inCombat && !this.isPassenger() && owner.isSleeping()
                && (this.mode == Mode.FOLLOW || this.mode == Mode.GUARD)
                && this.distanceToSqr(owner) <= 324.0) {
            tickBedGuard(owner);
            return;
        }

        // Зрительный контакт в голосе: пока игрок держит PTT (G) или Грег говорит голосом (если не в бою)
        boolean voiceActive = isVoiceActiveNow();
        if (voiceActive) {
            this.lastVoiceInteractionTick = this.level().getGameTime();
            this.ownerAfkTicks = 0;
        }
        boolean eyeContact = !inCombat && isVoiceEyeContactActive(owner);
        if (eyeContact) {
            this.getLookControl().setLookAt(owner, 30.0f, 30.0f);
        }

        // Взаимовыручка: если у владельца <= 4 HP и рядом есть безопасная еда
        if (!inCombat && !this.isPassenger() && !this.isOnFire() && !this.isInLava()
                && tickMutualAid(owner)) {
            return;
        }

        // Комментарии о действиях игрока и событиях мира (эффекты, рейды, боссы, структуры, проигрыватель)
        tickOwnerActivityComments(owner, inCombat);
        tickWorldAwareness(owner, inCombat);

        if (this.mode == Mode.GIVE_ITEM) {
            if (!inCombat) {
                tickGiveItem(owner);
            }
            return;
        }

        if (this.mode == Mode.BOARD_BOAT) {
            if (!inCombat) {
                tickBoardBoat(owner);
            }
            return;
        }

        if (this.mode == Mode.CRAFT_BREAD) {
            if (!inCombat) {
                tickCraftBread(owner);
            }
            return;
        }

        if (this.mode == Mode.COLLECT_DROPS) {
            if (!inCombat) {
                tickCollectDrops(owner);
            }
            return;
        }

        if (this.mode == Mode.TAKE_FROM_CONTAINER) {
            if (!inCombat) {
                tickTakeFromContainer(owner);
            }
            return;
        }

        // Умный приоритет целей по реальной угрозе владельцу (переключается и посреди боя)
        if ((this.mode == Mode.GUARD || this.mode == Mode.FOLLOW) && this.tickCount % 10 == 0) {
            LivingEntity bestTarget = selectBestCombatTarget(owner, inCombat ? currentTarget : null);
            if (bestTarget != null && bestTarget != currentTarget) {
                this.setTarget(bestTarget);
                this.wasInCombat = true;
                return;
            }
        }

        if (inCombat) return;

        tickAmbientChatter(owner);

        if (this.mode == Mode.STAY) {
            tickIdleBehavior(owner, false, eyeContact);
            return;
        }

        if (this.mode == Mode.FOLLOW) {
            tickFollow(owner);
            if (this.distanceToSqr(owner) < 25.0) {
                tickIdleBehavior(owner, false, eyeContact);
            }
        }
    }

    private void tickGoContextPos(Player owner) {
        if (this.contextMoveTarget == null) {
            this.mode = Mode.FOLLOW;
            return;
        }
        if (shouldWaitAsGuide(owner)) {
            return;
        }
        if (this.distanceToSqr(Vec3.atCenterOf(this.contextMoveTarget)) <= 9.0) {
            this.getNavigation().stop();
            resetNavigationState();
            this.guideWaitEnabled = false;
            this.contextMoveTarget = null;
            this.mode = Mode.STAY;
            chat(owner, "Пришли! Вон «" + getLastContextLabel() + "».");
            return;
        }
        NavStatus status = navigateTowardTarget(this.contextMoveTarget, 2, 1.2);
        if (status == NavStatus.BLOCKED) {
            this.contextMoveTarget = null;
            this.mode = Mode.FOLLOW;
            chat(owner, GregSpeech.homeBlocked());
        }
    }

    private void tickPickupItem(Player owner) {
        if (this.pickupTargetUuid == null || !(this.level() instanceof ServerLevel serverLevel)) {
            this.mode = Mode.FOLLOW;
            return;
        }
        if (this.pickupApproachTicks-- <= 0) {
            this.pickupTargetUuid = null;
            this.mode = Mode.FOLLOW;
            chat(owner, GregSpeech.pickupItemBlocked());
            return;
        }
        Entity entity = serverLevel.getEntity(this.pickupTargetUuid);
        if (!(entity instanceof ItemEntity item) || !item.isAlive() || item.getItem().isEmpty()) {
            this.pickupTargetUuid = null;
            this.mode = Mode.FOLLOW;
            return;
        }
        double distSq = this.distanceToSqr(item);
        if (distSq > 6.25) {
            NavStatus status = navigateTowardTarget(item.blockPosition(), 1, 1.2);
            if (status == NavStatus.BLOCKED) {
                this.pickupTargetUuid = null;
                this.mode = Mode.FOLLOW;
                chat(owner, GregSpeech.pickupItemBlocked());
            }
            return;
        }
        completePickupItem(owner, item, true);
    }

    private void checkNearbyBargainGiftDrop(Player owner) {
        List<ItemEntity> drops = this.level().getEntitiesOfClass(
                ItemEntity.class,
                this.getBoundingBox().inflate(3.0),
                e -> e.isAlive() && !e.getItem().isEmpty()
        );
        for (ItemEntity itemEntity : drops) {
            ItemStack st = itemEntity.getItem();
            boolean isWeapon = st.getItem() instanceof SwordItem || st.getItem() instanceof AxeItem
                    || st.getItem() instanceof TridentItem;
            boolean isFood = st.get(DataComponents.FOOD) != null && !isHarmfulFood(st);

            if ("WEAPON".equals(this.pendingBargainReason) && isWeapon) {
                ItemStack prev = this.equipment.getItem(4).copy();
                this.equipment.setItem(4, st.split(1));
                syncGearScore();
                if (!prev.isEmpty()) addToBackpackOrDrop(prev);
                if (st.isEmpty()) itemEntity.discard();
                this.playSound(SoundEvents.ITEM_PICKUP, 0.7f, 1.0f);
                GregDialogueEngine.onBargainGiftReceived(this, owner);
                return;
            }
            if (("FOOD".equals(this.pendingBargainReason) || "CONDITIONS".equals(this.pendingBargainReason)) && isFood) {
                ItemStack rem = this.inventory.addItem(st.copy());
                if (rem.isEmpty()) itemEntity.discard();
                else itemEntity.setItem(rem);
                syncSafeFoodCount();
                this.playSound(SoundEvents.ITEM_PICKUP, 0.7f, 1.0f);
                GregDialogueEngine.onBargainGiftReceived(this, owner);
                return;
            }
        }
    }

    private boolean isNeutralDaytimeSpider(Monster m) {
        if (!(m instanceof Spider spider)) return false;
        if (spider.getTarget() != null || spider == this.getLastHurtByMob()) return false;
        return spider.getLightLevelDependentMagicValue() >= 0.5f;
    }

    private LivingEntity selectBestCombatTarget(Player owner, LivingEntity currentTarget) {
        // Приоритет 1: моб, который прямо сейчас таргетит или недавно бил владельца (кроме Creeper)
        List<Mob> nearOwner = this.level().getEntitiesOfClass(
                Mob.class,
                owner.getBoundingBox().inflate(24.0),
                m -> m.isAlive() && !(m instanceof Creeper) && m != this && !m.getUUID().equals(this.ownerUuid)
        );
        LivingEntity ownerLastHurtBy = (owner.tickCount - owner.getLastHurtByMobTimestamp() <= 100)
                ? owner.getLastHurtByMob()
                : null;

        Mob bestOwnerThreat = null;
        double bestOwnerThreatDist = Double.MAX_VALUE;
        for (Mob m : nearOwner) {
            boolean targetingOwner = m.getTarget() == owner;
            boolean recentlyHitOwner = m == ownerLastHurtBy;
            if (targetingOwner || recentlyHitOwner) {
                double d = this.distanceToSqr(m);
                if (d < bestOwnerThreatDist) {
                    bestOwnerThreatDist = d;
                    bestOwnerThreat = m;
                }
            }
        }
        if (bestOwnerThreat != null) {
            // Если текущая цель уже относится к приоритету 1 — не дёргаемся туда-сюда
            if (currentTarget instanceof Mob cm && (cm.getTarget() == owner || cm == ownerLastHurtBy)) {
                return currentTarget;
            }
            return bestOwnerThreat;
        }

        if (currentTarget != null && currentTarget.isAlive()) {
            return currentTarget;
        }

        // Приоритет 2: дальнобойные угрозы рядом с владельцем
        List<Monster> ranged = this.level().getEntitiesOfClass(
                Monster.class,
                owner.getBoundingBox().inflate(20.0),
                m -> m.isAlive()
                        && (m instanceof AbstractSkeleton || m instanceof Pillager || m instanceof Witch)
                        && this.hasLineOfSight(m)
        );
        if (!ranged.isEmpty()) {
            ranged.sort(Comparator.comparingDouble(this::distanceToSqr));
            return ranged.get(0);
        }

        // Приоритет 3: обидчик самого Грега, затем ближайший видимый не-крипер
        LivingEntity selfAttacker = this.getLastHurtByMob();
        if (selfAttacker != null && selfAttacker.isAlive()
                && !(selfAttacker instanceof Creeper)
                && !selfAttacker.getUUID().equals(this.ownerUuid)
                && this.distanceToSqr(selfAttacker) <= 576.0) {
            return selfAttacker;
        }

        double radius = (this.mode == Mode.GUARD) ? 24.0 : 14.0;
        List<Monster> monsters = this.level().getEntitiesOfClass(
                Monster.class,
                this.getBoundingBox().inflate(radius),
                m -> m.isAlive() && !(m instanceof Creeper) && !isNeutralDaytimeSpider(m) && this.hasLineOfSight(m)
        );
        if (!monsters.isEmpty()) {
            monsters.sort(Comparator.comparingDouble(this::distanceToSqr));
            return monsters.get(0);
        }
        return null;
    }

    private void tickFollow(Player owner) {
        double distSq = this.distanceToSqr(owner);
        if (distSq > 256.0) {
            this.wasFarInFollow = true;
        }
        if (distSq < 20.25) {
            this.getNavigation().stop();
            this.followBlockedNotified = false;
            this.followBlockedTicks = 0;
            this.followRetryCooldown = 0;
            if (this.wasFarInFollow) {
                this.wasFarInFollow = false;
                if (this.followArrivalCommentCooldown <= 0) {
                    if (owner.isOnFire()) {
                        chat(owner, GregSpeech.arriveAtPlayerFire());
                        this.followArrivalCommentCooldown = 600;
                    } else if (owner.getHealth() <= 6.0f) {
                        chat(owner, GregSpeech.arriveAtPlayerLowHp());
                        this.followArrivalCommentCooldown = 600;
                    } else if (owner.blockPosition().getY() < 48 && !this.level().canSeeSky(owner.blockPosition())) {
                        chat(owner, GregSpeech.arriveAtPlayerUnderground());
                        this.followArrivalCommentCooldown = 600;
                    }
                }
            }
            resetNavigationState();
            return;
        }

        if (this.followRetryCooldown > 0) {
            this.followRetryCooldown--;
            return;
        }

        NavStatus status = navigateTowardTarget(owner.blockPosition(), 2, 1.15);
        if (status == NavStatus.BLOCKED) {
            this.followBlockedTicks += 40;
            this.followRetryCooldown = 40;
            if (!this.followBlockedNotified && this.followBlockedTicks >= FOLLOW_BLOCKED_GRACE) {
                chat(owner, GregSpeech.followBlocked());
                this.followBlockedNotified = true;
            }
        } else if (this.getNavigation().isInProgress() || this.baritoneNav.isActive()) {
            this.followBlockedTicks = 0;
            this.followBlockedNotified = false;
        }
    }

    private void tickGoHome(Player owner) {
        if (this.homePos == null || (this.homeDimension != null && !this.homeDimension.equals(this.level().dimension().location()))) {
            this.mode = Mode.FOLLOW;
            return;
        }
        if (shouldWaitAsGuide(owner)) {
            return;
        }

        if (this.distanceToSqr(Vec3.atCenterOf(this.homePos)) <= 9.0) {
            this.getNavigation().stop();
            resetNavigationState();
            this.guideWaitEnabled = false;
            addTrait(RelationshipTrait.RELIABLE, 1);
            if (countOccupiedBackpackSlots() >= 18) {
                chat(owner, GregSpeech.arriveHomeFull());
            } else {
                chat(owner, GregSpeech.homeArrived());
            }
            if (!runQueuedTaskIfAny(owner)) {
                this.mode = Mode.STAY;
            }
            return;
        }

        NavStatus status = navigateTowardTarget(this.homePos, 2, 1.2);
        if (status == NavStatus.BLOCKED) {
            chat(owner, GregSpeech.homeBlocked());
            this.mode = Mode.FOLLOW;
        }
    }

    private void tickFishing(Player owner) {
        if (this.searchCooldown > 0) this.searchCooldown--;

        if (this.fishCaught >= this.fishTargetAmount) {
            finishFishing(owner, GregSpeech.fishDone(this.fishCaught));
            return;
        }

        if (!ensureFishingRodEquipped()) {
            if (this.fishCaught > 0) {
                finishFishing(owner, GregSpeech.fishRodBrokenPartial(this.fishCaught));
            } else {
                chat(owner, GregSpeech.fishNoRod());
                this.mode = Mode.FOLLOW;
            }
            return;
        }

        if (this.fishingStandPos == null
                || this.fishingWaterPos == null
                || !isValidFishableWater(this.fishingWaterPos)
                || !isStandableSpot(this.fishingStandPos)) {
            clearFishingState();
            if (this.searchCooldown <= 0) {
                FishingSpot spot = findFishingSpot(44);
                if (spot == null) {
                    if (this.fishCaught > 0) {
                        finishFishing(owner, GregSpeech.fishPartial(this.fishCaught));
                    } else if (this.failedTargetsInRow > 0) {
                        chat(owner, GregSpeech.fishBlocked());
                        this.mode = Mode.FOLLOW;
                    } else {
                        chat(owner, GregSpeech.fishNoWater());
                        this.mode = Mode.FOLLOW;
                    }
                    return;
                }
                this.fishingStandPos = spot.standPos().immutable();
                this.fishingWaterPos = spot.waterPos().immutable();
                this.searchCooldown = 10;
                resetNavigationState();
            } else {
                return;
            }
        }

        double standDistSq = this.distanceToSqr(
                this.fishingStandPos.getX() + 0.5,
                this.fishingStandPos.getY(),
                this.fishingStandPos.getZ() + 0.5
        );
        if (standDistSq > 2.25) {
            this.fishingLineCast = false;
            this.fishingBiteTicks = 0;
            syncFishingVisuals();
            NavStatus status = navigateTowardTarget(this.fishingStandPos, 1, 1.15);
            if (status == NavStatus.BLOCKED) {
                blacklistBlock(this.fishingStandPos);
                clearFishingState();
                resetNavigationState();
                this.failedTargetsInRow++;
                this.searchCooldown = 5;
                if (this.failedTargetsInRow >= MAX_FAILED_TARGETS) {
                    if (this.fishCaught > 0) {
                        finishFishing(owner, GregSpeech.fishPartial(this.fishCaught));
                    } else {
                        chat(owner, GregSpeech.fishBlocked());
                        this.mode = Mode.FOLLOW;
                    }
                    this.failedTargetsInRow = 0;
                }
            }
            return;
        }

        this.stuckTicks = 0;
        this.failedTargetsInRow = 0;
        this.getNavigation().stop();
        this.getLookControl().setLookAt(
                this.fishingWaterPos.getX() + 0.5,
                this.fishingWaterPos.getY() + 0.85,
                this.fishingWaterPos.getZ() + 0.5
        );

        if (this.level() instanceof ServerLevel serverLevel) {
            double wx = this.fishingWaterPos.getX() + 0.5;
            double wy = this.fishingWaterPos.getY() + 0.92;
            double wz = this.fishingWaterPos.getZ() + 0.5;

            if (!this.fishingLineCast) {
                this.swing(InteractionHand.MAIN_HAND);
                this.playSound(SoundEvents.FISHING_BOBBER_THROW, 0.5f, 0.4f / (this.random.nextFloat() * 0.4f + 0.8f));
                ItemStack rod = this.getMainHandItem();
                float lureSec = EnchantmentHelper.getFishingTimeReduction(serverLevel, rod, this);
                int wait = 100 + this.random.nextInt(260) - Math.round(lureSec * 20.0f);
                if (serverLevel.isRainingAt(this.fishingWaterPos.above())) {
                    wait = Math.round(wait * 0.8f);
                }
                if (!serverLevel.canSeeSky(this.fishingWaterPos.above())) {
                    wait = Math.round(wait * 1.5f);
                }
                this.fishingWaitTicks = Math.max(30, wait);
                this.fishingBiteTicks = 0;
                this.fishingLineCast = true;
                syncFishingVisuals();
                serverLevel.sendParticles(ParticleTypes.SPLASH, wx, wy, wz, 4, 0.15, 0.05, 0.15, 0.02);
                return;
            }

            if (this.fishingWaitTicks > 0) {
                this.fishingWaitTicks--;
                if (this.fishingWaitTicks % 15 == 0) {
                    serverLevel.sendParticles(ParticleTypes.BUBBLE, wx, wy, wz, 1, 0.1, 0.02, 0.1, 0.01);
                }
                if (this.fishingWaitTicks <= 30 && this.fishingWaitTicks % 5 == 0) {
                    serverLevel.sendParticles(ParticleTypes.FISHING, wx, wy, wz, 2, 0.25, 0.02, 0.25, 0.02);
                }
                if (this.fishingWaitTicks == 0) {
                    this.fishingBiteTicks = 10;
                    syncFishingVisuals();
                    serverLevel.playSound(null, this.fishingWaterPos, SoundEvents.FISHING_BOBBER_SPLASH, this.getSoundSource(), 0.6f, 1.0f + (this.random.nextFloat() - this.random.nextFloat()) * 0.4f);
                    serverLevel.sendParticles(ParticleTypes.SPLASH, wx, wy, wz, 10, 0.2, 0.1, 0.2, 0.05);
                    serverLevel.sendParticles(ParticleTypes.BUBBLE, wx, wy, wz, 6, 0.2, 0.05, 0.2, 0.02);
                }
            } else if (this.fishingBiteTicks > 0) {
                this.fishingBiteTicks--;
                if (this.fishingBiteTicks == 0) {
                    this.swing(InteractionHand.MAIN_HAND);
                    this.playSound(SoundEvents.FISHING_BOBBER_RETRIEVE, 0.8f, 1.0f);
                    ItemStack rod = this.getMainHandItem();
                    int luckBonus = EnchantmentHelper.getFishingLuckBonus(serverLevel, rod, this);
                    boolean openWater = isOpenWaterSpot(this.fishingWaterPos);
                    float treasureChance = openWater ? Math.min(0.15f, 0.05f + 0.02f * luckBonus) : 0.0f;
                    boolean isTreasureRoll = treasureChance > 0.0f && this.random.nextFloat() < treasureChance;

                    LootParams lootParams = new LootParams.Builder(serverLevel)
                            .withParameter(LootContextParams.ORIGIN, new Vec3(wx, wy, wz))
                            .withParameter(LootContextParams.TOOL, rod)
                            .withParameter(LootContextParams.THIS_ENTITY, this)
                            .withLuck((float) luckBonus)
                            .create(LootContextParamSets.FISHING);
                    LootTable table = serverLevel.getServer().reloadableRegistries().getLootTable(
                            isTreasureRoll ? BuiltInLootTables.FISHING_TREASURE : BuiltInLootTables.FISHING
                    );
                    List<ItemStack> drops = table.getRandomItems(lootParams);

                    boolean inventoryFull = false;
                    String treasureName = null;
                    for (ItemStack drop : drops) {
                        if (drop.isEmpty()) continue;
                        if (isTreasureRoll && treasureName == null) {
                            treasureName = drop.getHoverName().getString();
                        }
                        if (drop.is(Items.COD) || drop.is(Items.SALMON) || drop.is(Items.TROPICAL_FISH) || drop.is(Items.PUFFERFISH)) {
                            this.fishActualFishCaught++;
                        }
                        this.taskCollectedItems.add(drop.getItem());
                        ItemStack remainder = this.inventory.addItem(drop);
                        if (!remainder.isEmpty()) {
                            this.spawnAtLocation(remainder);
                            inventoryFull = true;
                        }
                    }
                    syncSafeFoodCount();

                    this.fishCaught++;
                    this.fishCaughtTotal++;
                    damageMainHandTool(1, owner);
                    if (treasureName != null) {
                        adjustMood(5);
                        recordEvent(GregDialogueEngine.EventType.CAUGHT_FISH, treasureName);
                        chat(owner, GregSpeech.fishTreasure(treasureName));
                    } else {
                        recordEvent(GregDialogueEngine.EventType.CAUGHT_FISH, "");
                    }
                    this.fishingLineCast = false;
                    syncFishingVisuals();

                    if (inventoryFull) {
                        finishFishing(owner, GregSpeech.fishInvFull(this.fishCaught));
                    } else if (this.fishCaught >= this.fishTargetAmount) {
                        String doneMsg;
                        if (this.fishCaught > 0 && this.fishActualFishCaught == 0) {
                            recordEvent(GregDialogueEngine.EventType.FISH_JUNK_OR_EMPTY, "");
                            doneMsg = GregSpeech.fishBadLuck();
                        } else if (this.fishCaught >= 10) {
                            doneMsg = GregSpeech.fishBigCatch(this.fishCaught);
                        } else {
                            doneMsg = GregSpeech.fishDone(this.fishCaught);
                        }
                        finishFishing(owner, doneMsg);
                    } else if (!(this.getMainHandItem().getItem() instanceof FishingRodItem) && !ensureFishingRodEquipped()) {
                        finishFishing(owner, GregSpeech.fishRodBrokenPartial(this.fishCaught));
                    }
                }
            }
        }
    }

    private boolean isValidFishableWater(BlockPos waterPos) {
        if (!this.level().getFluidState(waterPos).is(FluidTags.WATER)) return false;
        BlockPos above = waterPos.above();
        if (this.level().getBlockState(above).isSolid() || this.level().getFluidState(above).is(FluidTags.WATER)) {
            return false;
        }
        int adjacentWater = 0;
        if (this.level().getFluidState(waterPos.north()).is(FluidTags.WATER)) adjacentWater++;
        if (this.level().getFluidState(waterPos.south()).is(FluidTags.WATER)) adjacentWater++;
        if (this.level().getFluidState(waterPos.east()).is(FluidTags.WATER)) adjacentWater++;
        if (this.level().getFluidState(waterPos.west()).is(FluidTags.WATER)) adjacentWater++;
        return adjacentWater >= 2;
    }

    private boolean isOpenWaterSpot(BlockPos waterPos) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos p = waterPos.offset(dx, 0, dz);
                if (!this.level().getFluidState(p).is(FluidTags.WATER)) return false;
                if (!this.level().getFluidState(p.below()).is(FluidTags.WATER)) return false;
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos above = waterPos.offset(dx, 1, dz);
                if (this.level().getBlockState(above).isSolid() || this.level().getFluidState(above).is(FluidTags.WATER)) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean hasClearCastLine(BlockPos standPos, BlockPos waterPos) {
        Vec3 eye = new Vec3(standPos.getX() + 0.5, standPos.getY() + this.getEyeHeight(), standPos.getZ() + 0.5);
        Vec3 target = new Vec3(waterPos.getX() + 0.5, waterPos.getY() + 0.9, waterPos.getZ() + 0.5);
        BlockHitResult hit = this.level().clip(new ClipContext(
                eye,
                target,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                this
        ));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(waterPos);
    }

    private BlockPos findShoreForWater(BlockPos waterPos) {
        BlockPos origin = this.blockPosition();
        BlockPos best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) continue;
                for (int dy = 0; dy <= 2; dy++) {
                    BlockPos stand = waterPos.offset(dx, dy, dz);
                    if (isBlacklisted(stand)) continue;
                    if (!isStandableSpot(stand)) continue;
                    if (this.level().getFluidState(stand).is(FluidTags.WATER)
                            || this.level().getFluidState(stand.below()).is(FluidTags.WATER)) {
                        continue;
                    }
                    if (!hasClearCastLine(stand, waterPos)) continue;
                    double d = stand.distSqr(origin);
                    if (d < bestDistSq) {
                        bestDistSq = d;
                        best = stand;
                    }
                }
            }
        }
        return best;
    }

    private FishingSpot findFishingSpot(int radius) {
        BlockPos origin = this.blockPosition();
        // 1. Всегда сначала ищем открытый водоём (река/озеро) в пределах 32 блоков, чтобы не сидеть в бассейне 2x5
        int openRadius = Math.min(radius, 32);
        FishingSpot open = scanFishingSpotPass(origin, openRadius, -12, 8, true);
        if (open != null) {
            return open;
        }
        // 2. Fallback: любой пригодный водоём рядом, затем в полном радиусе
        int nearRadius = Math.min(radius, 12);
        FishingSpot best = scanFishingSpotPass(origin, nearRadius, -10, 6, false);
        if (best != null) {
            return best;
        }
        return scanFishingSpotPass(origin, radius, -16, 10, false);
    }

    private FishingSpot scanFishingSpotPass(BlockPos origin, int radius, int minDy, int maxDy, boolean requireOpenWater) {
        FishingSpot bestSpot = null;
        double bestScore = Double.MAX_VALUE;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = minDy; dy <= maxDy; dy++) {
                    BlockPos pos = origin.offset(dx, dy, dz);
                    if (!this.level().getFluidState(pos).is(FluidTags.WATER)) continue;

                    // Быстрый отсев глубины океана: рядом (по горизонтали или чуть выше) должна быть не-вода (берег)
                    boolean nearEdge = !this.level().getFluidState(pos.north()).is(FluidTags.WATER)
                            || !this.level().getFluidState(pos.south()).is(FluidTags.WATER)
                            || !this.level().getFluidState(pos.east()).is(FluidTags.WATER)
                            || !this.level().getFluidState(pos.west()).is(FluidTags.WATER)
                            || !this.level().getFluidState(pos.north(2)).is(FluidTags.WATER)
                            || !this.level().getFluidState(pos.south(2)).is(FluidTags.WATER)
                            || !this.level().getFluidState(pos.east(2)).is(FluidTags.WATER)
                            || !this.level().getFluidState(pos.west(2)).is(FluidTags.WATER);
                    if (!nearEdge) continue;

                    if (!isValidFishableWater(pos)) continue;
                    boolean openWater = isOpenWaterSpot(pos);
                    if (requireOpenWater && !openWater) continue;

                    BlockPos shore = findShoreForWater(pos);
                    if (shore == null) continue;

                    double score = shore.distSqr(origin);
                    if (openWater) {
                        score -= 400.0;
                    }
                    if (score < bestScore) {
                        bestScore = score;
                        bestSpot = new FishingSpot(shore, pos);
                    }
                }
            }
        }
        return bestSpot;
    }

    private void tickDelivering(Player owner) {
        if (this.activeDeliveryTarget == DeliveryMode.TO_CHEST) {
            if (this.deliveryStops.isEmpty()) {
                buildChestDeliveryStops();
            }
            ChestStop stop = this.deliveryStops.peekFirst();
            if (stop == null) {
                finalizeChestDelivery(owner);
                return;
            }

            BlockPos chestPos = stop.pos();
            Container chest = getContainerAt(chestPos);
            if (chest == null && !this.level().hasChunkAt(chestPos)) {
                NavStatus farStatus = navigateTowardTarget(chestPos, 2, 1.2);
                if (farStatus == NavStatus.BLOCKED) {
                    if (stop.category() != ChestCategory.GENERAL && this.linkedChestPos != null) {
                        this.deliveryStops.pollFirst();
                        ensureGeneralStopAtEnd();
                        resetNavigationState();
                        return;
                    }
                    chat(owner, GregSpeech.deliverBlockedChest());
                    this.deliveryStops.clear();
                    this.mode = Mode.FOLLOW;
                }
                return;
            }
            if (chest == null) {
                setCategoryChestPos(stop.category(), null);
                this.deliveryStops.pollFirst();
                if (stop.category() != ChestCategory.GENERAL && this.linkedChestPos != null) {
                    ensureGeneralStopAtEnd();
                    resetNavigationState();
                    return;
                }
                if (this.deliveryStops.isEmpty()) {
                    chat(owner, GregSpeech.chestNotFound());
                    this.mode = Mode.FOLLOW;
                }
                return;
            }

            double distSq = this.distanceToSqr(
                    chestPos.getX() + 0.5,
                    chestPos.getY() + 0.5,
                    chestPos.getZ() + 0.5
            );
            if (distSq > 12.25) {
                NavStatus status = navigateTowardTarget(chestPos, 2, 1.2);
                if (status == NavStatus.BLOCKED) {
                    if (this.deliveryBlockedRetries < 2) {
                        this.deliveryBlockedRetries++;
                        resetNavigationState();
                        return;
                    }
                    this.deliveryBlockedRetries = 0;
                    if (stop.category() != ChestCategory.GENERAL && this.linkedChestPos != null) {
                        this.deliveryStops.pollFirst();
                        ensureGeneralStopAtEnd();
                        resetNavigationState();
                        return;
                    }
                    chat(owner, GregSpeech.deliverBlockedChest());
                    this.deliveryStops.clear();
                    if (!runQueuedTaskIfAny(owner)) {
                        this.mode = Mode.FOLLOW;
                    }
                }
                return;
            }
            this.deliveryBlockedRetries = 0;

            this.getNavigation().stop();
            int left;
            if (stop.category() == ChestCategory.GENERAL) {
                left = transferLootToContainer(chest);
            } else {
                left = transferCategoryLootToContainer(chest, stop.category());
                if (left > 0 && this.linkedChestPos != null) {
                    ensureGeneralStopAtEnd();
                }
            }
            this.deliveryStopsVisited++;
            this.deliveryStops.pollFirst();
            pruneUnneededChestStops();

            if (!this.deliveryStops.isEmpty()) {
                resetNavigationState();
                return;
            }

            finalizeChestDelivery(owner);
            return;
        }

        double distSq = this.distanceToSqr(owner);
        if (distSq > 12.25) {
            NavStatus status = navigateTowardTarget(owner.blockPosition(), 2, 1.2);
            if (status == NavStatus.BLOCKED) {
                if (this.deliveryBlockedRetries < 2) {
                    this.deliveryBlockedRetries++;
                    resetNavigationState();
                    return;
                }
                this.deliveryBlockedRetries = 0;
                chat(owner, GregSpeech.deliverBlockedOwner());
                if (!runQueuedTaskIfAny(owner)) {
                    this.mode = Mode.FOLLOW;
                }
            }
            return;
        }
        this.deliveryBlockedRetries = 0;

        this.getNavigation().stop();
        int left = transferLootToPlayer(owner);
        if (left > 0) {
            chat(owner, GregSpeech.deliverToOwnerFull());
        } else {
            this.taskCollectedItems.clear();
            announceTaskOrReminder(owner, GregSpeech.deliverToOwnerDone(),
                    "Задача завершена: все вещи доставлены игроку.");
        }
        if (!runQueuedTaskIfAny(owner)) {
            this.mode = Mode.FOLLOW;
        }
    }

    private void tickChopWood(Player owner) {
        if (this.searchCooldown > 0) this.searchCooldown--;

        if (this.woodCollected >= this.woodTargetAmount) {
            finishChopping(owner, GregSpeech.chopDone(this.woodCollected));
            return;
        }

        if (this.currentLogPos == null || !wantedLog(this.level().getBlockState(this.currentLogPos), this.woodFilter)) {
            clearBreakProgress();
            this.currentLogPos = null;
            this.currentTreeLogs.clear();
            this.chopDuration = 0;
            if (this.searchCooldown <= 0) {
                BlockPos found = findNearestLog(52);
                if (found == null) {
                    if (this.treeOrigin != null) return;
                    if (this.woodCollected > 0) {
                        finishChopping(owner, GregSpeech.chopPartial(this.woodCollected));
                    } else if (this.failedTargetsInRow > 0) {
                        chat(owner, GregSpeech.chopBlocked());
                        if (!runQueuedTaskIfAny(owner)) {
                            this.mode = Mode.FOLLOW;
                        }
                    } else {
                        chat(owner, GregSpeech.noWood(this.woodFilter));
                        if (!runQueuedTaskIfAny(owner)) {
                            this.mode = Mode.FOLLOW;
                        }
                    }
                    return;
                }
                this.currentLogPos = found;
                this.currentTreeLogs = collectTreeLogs(found, 96, this.woodFilter);
                this.chopProgress = 0;

                BlockState logState = this.level().getBlockState(found);
                ensureAxeEquipped();
                ItemStack held = this.getMainHandItem();
                float toolSpeed = held.isEmpty() ? 1.0f : Math.max(1.0f, held.getDestroySpeed(logState));
                int ticksPerLog = Math.max(4, Math.round(14.0f / toolSpeed));
                this.chopDuration = Math.min(200, Math.max(15, this.currentTreeLogs.size() * ticksPerLog));

                this.searchCooldown = 10;
                resetNavigationState();
            } else {
                return;
            }
        }

        double distSq = this.distanceToSqr(
                this.currentLogPos.getX() + 0.5,
                this.currentLogPos.getY() + 0.5,
                this.currentLogPos.getZ() + 0.5
        );

        if (distSq > 16.0) {
            clearBreakProgress();
            BlockPos standGoal = findTreeStandPos(this.currentLogPos);
            if (this.level().getBlockState(this.blockPosition().below()).is(BlockTags.LEAVES)) {
                BlockPos belowLeaf = this.blockPosition().below();
                if (this.currentLeafPos == null || !this.currentLeafPos.equals(belowLeaf)) {
                    clearBreakProgress();
                    this.currentLeafPos = belowLeaf;
                }
                tickBreakLeaf(this.currentLeafPos);
                return;
            }
            NavStatus status = navigateTowardTarget(standGoal, 2, 1.2);
            if (status == NavStatus.BLOCKED) {
                handleUnreachableTree(owner);
            }
            return;
        }

        BlockPos blockingPos = getBlockingBlock(this.currentLogPos);

        if (blockingPos != null && this.currentTreeLogs.contains(blockingPos)) {
            clearBreakProgress();
            this.currentLogPos = blockingPos.immutable();
            blockingPos = null;
        }

        if (blockingPos != null && this.level().getBlockState(blockingPos).is(BlockTags.LEAVES)) {
            this.stuckTicks = 0;
            if (this.currentLeafPos == null || !this.currentLeafPos.equals(blockingPos)) {
                clearBreakProgress();
                this.currentLeafPos = blockingPos;
            }
            tickBreakLeaf(this.currentLeafPos);
            return;
        }

        if (blockingPos != null) {
            clearBreakProgress();
            NavStatus status = navigateTowardTarget(this.currentLogPos, 2, 1.2);
            if (status == NavStatus.BLOCKED) {
                handleUnreachableTree(owner);
            }
            return;
        }

        if (this.currentLeafPos != null && this.level() instanceof ServerLevel serverLevel) {
            serverLevel.destroyBlockProgress(this.getId(), this.currentLeafPos, -1);
            this.currentLeafPos = null;
            this.leafProgress = 0;
        }

        this.stuckTicks = 0;
        this.getNavigation().stop();
        this.getLookControl().setLookAt(
                this.currentLogPos.getX() + 0.5,
                this.currentLogPos.getY() + 0.5,
                this.currentLogPos.getZ() + 0.5
        );

        if (this.level() instanceof ServerLevel serverLevel) {
            BlockState baseState = serverLevel.getBlockState(this.currentLogPos);
            if (!wantedLog(baseState, this.woodFilter)) {
                clearCurrentChopTarget();
                return;
            }

            if (this.chopProgress % 5 == 0) {
                this.swing(InteractionHand.MAIN_HAND);
                this.playSound(baseState.getSoundType().getHitSound(), 0.7f, 1.0f);
            }

            this.chopProgress++;
            int stage = Math.min(9, (int) ((this.chopProgress / (float) this.chopDuration) * 10.0f));
            serverLevel.destroyBlockProgress(this.getId(), this.currentLogPos, stage);

            if (this.chopProgress >= this.chopDuration) {
                serverLevel.destroyBlockProgress(this.getId(), this.currentLogPos, -1);
                boolean inventoryFull = false;
                int logsBrokenThisTree = 0;

                // Сортируем сверху вниз, чтобы при частичной рубке большого дерева не оставалось висячих верхушек
                List<BlockPos> sortedLogs = new ArrayList<>(this.currentTreeLogs);
                BlockPos anchor = this.currentLogPos;
                sortedLogs.sort((a, b) -> {
                    int dy = Integer.compare(b.getY(), a.getY());
                    if (dy != 0) return dy;
                    return Double.compare(b.distSqr(anchor), a.distSqr(anchor));
                });
                int remaining = Math.max(1, this.woodTargetAmount - this.woodCollected);
                int maxToBreak = (sortedLogs.size() <= 16 || sortedLogs.size() <= remaining + 6)
                        ? sortedLogs.size()
                        : remaining;

                for (BlockPos logPos : sortedLogs) {
                    if (logsBrokenThisTree >= maxToBreak) break;
                    BlockState state = serverLevel.getBlockState(logPos);
                    if (wantedLog(state, this.woodFilter)) {
                        Item logItem = state.getBlock().asItem();
                        ItemStack logStack = new ItemStack(logItem, 1);
                        if (!serverLevel.destroyBlock(logPos, false, this)) continue;
                        this.taskCollectedItems.add(logItem);
                        ItemStack remainder = this.inventory.addItem(logStack);
                        if (!remainder.isEmpty()) {
                            this.spawnAtLocation(remainder);
                            inventoryFull = true;
                        }
                        this.woodCollected++;
                        logsBrokenThisTree++;
                    }
                }

                if (logsBrokenThisTree == 0) {
                    handleUnreachableTree(owner);
                    return;
                }
                if (logsBrokenThisTree > 0) {
                    syncSafeFoodCount();
                    this.treesChoppedTotal++;
                    damageMainHandTool(logsBrokenThisTree, owner);
                }

                this.failedTargetsInRow = 0;
                clearCurrentChopTarget();
                resetNavigationState();
                this.searchCooldown = 0;

                if (inventoryFull) {
                    finishChopping(owner, GregSpeech.chopInvFull(this.woodCollected));
                }
            }
        }
    }

    private void handleUnreachableTree(Player owner) {
        if (this.currentLogPos != null) {
            blacklistBlock(this.currentLogPos);
        }
        clearCurrentChopTarget();
        resetNavigationState();
        this.failedTargetsInRow++;
        this.searchCooldown = 5;

        if (this.failedTargetsInRow >= MAX_FAILED_TARGETS) {
            if (this.woodCollected > 0) {
                finishChopping(owner, GregSpeech.chopPartial(this.woodCollected));
            } else {
                chat(owner, GregSpeech.chopBlocked());
                if (!runQueuedTaskIfAny(owner)) {
                    this.mode = Mode.FOLLOW;
                }
            }
            this.failedTargetsInRow = 0;
        }
    }

    private void tickBreakLeaf(BlockPos leafPos) {
        this.getNavigation().stop();
        this.getLookControl().setLookAt(
                leafPos.getX() + 0.5,
                leafPos.getY() + 0.5,
                leafPos.getZ() + 0.5
        );

        if (this.level() instanceof ServerLevel serverLevel) {
            BlockState leafState = serverLevel.getBlockState(leafPos);
            if (!leafState.is(BlockTags.LEAVES)) {
                serverLevel.destroyBlockProgress(this.getId(), leafPos, -1);
                this.currentLeafPos = null;
                this.leafProgress = 0;
                return;
            }

            if (this.leafProgress % 4 == 0) {
                this.swing(InteractionHand.MAIN_HAND);
                this.playSound(leafState.getSoundType().getHitSound(), 0.6f, 1.0f);
            }

            this.leafProgress++;
            int stage = Math.min(9, (int) ((this.leafProgress / (float) LEAF_BREAK_DURATION) * 10.0f));
            serverLevel.destroyBlockProgress(this.getId(), leafPos, stage);

            if (this.leafProgress >= LEAF_BREAK_DURATION) {
                serverLevel.destroyBlockProgress(this.getId(), leafPos, -1);
                serverLevel.destroyBlock(leafPos, true, this);
                this.currentLeafPos = null;
                this.leafProgress = 0;
            }
        }
    }

    private BlockPos getBlockingBlock(BlockPos targetLog) {
        Vec3 eyePos = this.getEyePosition();
        Vec3 targetPos = Vec3.atCenterOf(targetLog);
        BlockHitResult hit = this.level().clip(new ClipContext(
                eyePos,
                targetPos,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                this
        ));
        if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(targetLog)) {
            return null;
        }
        return hit.getBlockPos();
    }

    private void finishChopping(Player owner, String message) {
        if (this.woodCollected > 0) {
            addTrait(RelationshipTrait.RELIABLE, 1);
        }
        clearCurrentChopTarget();
        resetNavigationState();
        this.woodTargetAmount = 0;
        this.woodCollected = 0;
        this.failedTargetsInRow = 0;
        finishTaskWithDelivery(owner, message);
    }

    private void finishFishing(Player owner, String message) {
        if (this.fishActualFishCaught > 0) {
            addTrait(RelationshipTrait.RELIABLE, 1);
        }
        String finalMsg = message;
        if (this.fishCaught > 0 && this.fishActualFishCaught == 0 && !hasRecentEvent(GregDialogueEngine.EventType.FISH_JUNK_OR_EMPTY)) {
            recordEvent(GregDialogueEngine.EventType.FISH_JUNK_OR_EMPTY, "");
            finalMsg = GregSpeech.fishBadLuck();
        }
        restorePreFishingMainHand();
        clearFishingState();
        resetNavigationState();
        this.fishTargetAmount = 0;
        this.fishCaught = 0;
        this.fishActualFishCaught = 0;
        this.failedTargetsInRow = 0;
        finishTaskWithDelivery(owner, finalMsg);
    }

    // =========================================================================
    // ШАХТЁР v3: РЕЙС НА РАЗГРУЗКУ, КРАФТ ФАКЕЛОВ, АТМОСФЕРА
    // =========================================================================

    private void onMineInventoryFull(Player owner) {
        int remaining = this.oreTargetAmount - this.oresCollected;
        boolean chestOk = this.linkedChestPos != null
                && this.level().hasChunkAt(this.linkedChestPos)
                && getContainerAt(this.linkedChestPos) != null
                && this.distanceToSqr(Vec3.atCenterOf(this.linkedChestPos)) <= 25600.0;
        if (remaining <= 0 || !chestOk || this.mineTripCount >= 6) {
            finishMining(owner, GregSpeech.mineInvFull(this.oresCollected));
            return;
        }
        this.resumeFilter = this.currentOreFilter;
        this.resumeTarget = this.oreTargetAmount;
        this.resumeCollected = this.oresCollected;
        this.resumeStyle = this.mineStyle;
        this.resumeTunnelActive = this.tunnelActive;
        this.resumeDir = this.mineDir;
        this.resumeCursor = (this.tunnelActive && this.tunnelCursor != null)
                ? this.tunnelCursor.immutable()
                : this.blockPosition().immutable();
        this.resumeSteps = this.tunnelStepsDug;
        this.resumeAtmoFlags = this.mineAtmoFlags;
        this.resumeTrips = this.mineTripCount + 1;

        clearMiningState();
        resetNavigationState();
        this.mineResumePending = true;
        this.activeDeliveryTarget = DeliveryMode.TO_CHEST;
        this.awaitingDeliveryChoice = false;
        this.mode = Mode.DELIVERING;
        chat(owner, GregSpeech.mineResupplyStart(this.resumeCollected));
    }

    private void resumeMiningAfterDelivery(Player owner) {
        this.mineResumePending = false;
        if (!startMiningOre(this.resumeTarget, this.resumeFilter, this.resumeStyle, this.resumeDir)) {
            chat(owner, GregSpeech.minePickaxeBrokenPartial(this.resumeCollected));
            this.mode = Mode.FOLLOW;
            return;
        }
        this.oreTargetAmount = this.resumeTarget;
        this.oresCollected = this.resumeCollected;
        this.mineTripCount = this.resumeTrips;
        this.mineAtmoFlags = this.resumeAtmoFlags;
        this.mineStyle = this.resumeStyle;
        this.mineDir = this.resumeDir;
        this.tunnelActive = this.resumeTunnelActive;
        this.tunnelCursor = this.resumeCursor;
        this.tunnelStepsDug = this.resumeSteps;
        this.mineReturnPos = this.resumeCursor;
        this.mineReturnTicks = 0;
        chat(owner, GregSpeech.mineResupplyBack());
    }

    private boolean canStackIntoExisting(Item item, int count) {
        int space = 0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!st.isEmpty() && st.is(item)) {
                space += st.getMaxStackSize() - st.getCount();
                if (space >= count) return true;
            }
        }
        return false;
    }

    private int countEmptyBackpackSlots() {
        int empty = 0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            if (this.inventory.getItem(i).isEmpty()) empty++;
        }
        return empty;
    }

    private boolean evictOneJunkSlotForCraft() {
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (st.isEmpty() || isGregWand(st)) continue;
            if (st.is(Items.COBBLESTONE) || st.is(Items.COBBLED_DEEPSLATE)
                    || st.is(Items.DIRT) || st.is(Items.GRAVEL)
                    || st.is(Items.NETHERRACK) || st.is(Items.ANDESITE)
                    || st.is(Items.DIORITE) || st.is(Items.GRANITE)
                    || st.is(Items.TUFF)) {
                this.spawnAtLocation(st.copy());
                this.inventory.setItem(i, ItemStack.EMPTY);
                this.inventory.setChanged();
                return true;
            }
        }
        return false;
    }

    private boolean craftTorchBatch() {
        int coalSlot = -1;
        int stickSlot = -1;
        int plankSlot = -1;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (st.isEmpty()) continue;
            if (coalSlot == -1 && (st.is(Items.COAL) || st.is(Items.CHARCOAL))) coalSlot = i;
            else if (stickSlot == -1 && st.is(Items.STICK)) stickSlot = i;
            else if (plankSlot == -1 && st.is(ItemTags.PLANKS) && st.getCount() >= 2) plankSlot = i;
        }
        if (coalSlot == -1) return false;
        if (stickSlot == -1 && plankSlot == -1) return false;

        int freedSlots = (this.inventory.getItem(coalSlot).getCount() == 1 ? 1 : 0);
        int emptySlots = countEmptyBackpackSlots();
        if (stickSlot != -1) {
            freedSlots += (this.inventory.getItem(stickSlot).getCount() == 1 ? 1 : 0);
            int needed = canStackIntoExisting(Items.TORCH, 4) ? 0 : 1;
            if (emptySlots + freedSlots < needed && evictOneJunkSlotForCraft()) {
                emptySlots = countEmptyBackpackSlots();
            }
            if (emptySlots + freedSlots < needed) return false;
            this.inventory.getItem(stickSlot).shrink(1);
        } else {
            freedSlots += (this.inventory.getItem(plankSlot).getCount() == 2 ? 1 : 0);
            int needed = (canStackIntoExisting(Items.TORCH, 4) ? 0 : 1)
                    + (canStackIntoExisting(Items.STICK, 3) ? 0 : 1);
            while (emptySlots + freedSlots < needed && evictOneJunkSlotForCraft()) {
                emptySlots = countEmptyBackpackSlots();
            }
            if (emptySlots + freedSlots < needed) return false;
            this.inventory.getItem(plankSlot).shrink(2);
            ItemStack spare = this.inventory.addItem(new ItemStack(Items.STICK, 3));
            if (!spare.isEmpty()) this.spawnAtLocation(spare);
        }
        this.inventory.getItem(coalSlot).shrink(1);
        ItemStack rem = this.inventory.addItem(new ItemStack(Items.TORCH, 4));
        if (!rem.isEmpty()) this.spawnAtLocation(rem);
        this.inventory.setChanged();
        return true;
    }

    private boolean tryCraftTorches(Player owner, boolean ignoreCooldown, boolean announceChat) {
        if (!ignoreCooldown && this.torchCraftCooldown > 0) return false;
        boolean crafted = craftTorchBatch();
        if (crafted) {
            craftTorchBatch();
            this.playSound(SoundEvents.WOOD_PLACE, 0.6f, 1.2f);
            this.swing(InteractionHand.OFF_HAND);
            syncSafeFoodCount();
            if (announceChat) {
                chat(owner, GregSpeech.torchesCrafted());
            }
            this.torchCraftCooldown = 60;
            return true;
        }
        if (!ignoreCooldown) {
            this.torchCraftCooldown = 100;
        }
        return false;
    }

    private void sayAtmo(Player owner, String line, int flag, int cooldown) {
        this.mineAtmoFlags |= flag;
        this.mineAtmoCooldown = cooldown;
        chat(owner, line);
    }

    private void tickMineAtmosphere(Player owner) {
        if (owner == null || this.mineAtmoCooldown > 0 || this.tickCount % 60 != 0) return;
        Level lvl = this.level();
        BlockPos pos = this.blockPosition();
        int y = pos.getY();
        if (lvl.canSeeSky(pos)) return;

        // Редкие находки рядом: спавнер, геода, древний город
        boolean wantSpawner = (this.mineAtmoFlags & ATMO_SPAWNER) == 0;
        boolean wantGeode = (this.mineAtmoFlags & ATMO_GEODE) == 0;
        boolean wantAncient = (this.mineAtmoFlags & ATMO_ANCIENT) == 0;
        if (wantSpawner || wantGeode || wantAncient) {
            boolean spawner = false;
            boolean geode = false;
            boolean ancient = false;
            for (int dx = -6; dx <= 6; dx++) {
                for (int dz = -6; dz <= 6; dz++) {
                    for (int dy = -4; dy <= 4; dy++) {
                        Block b = lvl.getBlockState(pos.offset(dx, dy, dz)).getBlock();
                        if (b == Blocks.SPAWNER) spawner = true;
                        else if (b == Blocks.BUDDING_AMETHYST || b == Blocks.AMETHYST_CLUSTER) geode = true;
                        else if (b == Blocks.REINFORCED_DEEPSLATE || b == Blocks.SCULK_SHRIEKER
                                || b == Blocks.SCULK_CATALYST) ancient = true;
                    }
                }
            }
            if (ancient && wantAncient) {
                sayAtmo(owner, GregSpeech.mineAtmoAncientCity(), ATMO_ANCIENT, 400);
                return;
            }
            if (spawner && wantSpawner) {
                sayAtmo(owner, GregSpeech.mineAtmoSpawner(), ATMO_SPAWNER, 400);
                return;
            }
            if (geode && wantGeode) {
                sayAtmo(owner, GregSpeech.mineAtmoGeode(), ATMO_GEODE, 400);
                return;
            }
        }

        // Глубина и биом
        String biome = lvl.getBiome(pos).unwrapKey().map(k -> k.location().getPath()).orElse("");
        if ("deep_dark".equals(biome) && (this.mineAtmoFlags & ATMO_DEEPDARK) == 0) {
            sayAtmo(owner, GregSpeech.mineAtmoDeepDark(), ATMO_DEEPDARK, 1200);
            return;
        }
        if (lvl.dimension() == Level.OVERWORLD && y <= -50 && (this.mineAtmoFlags & ATMO_BEDROCK) == 0) {
            sayAtmo(owner, GregSpeech.mineAtmoBedrock(), ATMO_BEDROCK, 1200);
            return;
        }
        if (lvl.dimension() == Level.OVERWORLD && y < 0 && (this.mineAtmoFlags & ATMO_DEEPSLATE) == 0) {
            sayAtmo(owner, GregSpeech.mineAtmoDeepslate(), ATMO_DEEPSLATE, 1200);
            return;
        }

        // Погода и время суток наверху (редко, только в Верхнем мире)
        if (lvl.dimension() == Level.OVERWORLD && y < 50 && this.random.nextFloat() < 0.35f) {
            long dayTime = lvl.getDayTime() % 24000L;
            if (lvl.isThundering() && (this.mineAtmoFlags & ATMO_STORM) == 0) {
                sayAtmo(owner, GregSpeech.mineAtmoStorm(), ATMO_STORM, 2400);
            } else if (lvl.isRaining() && !lvl.isThundering() && (this.mineAtmoFlags & ATMO_RAIN) == 0) {
                sayAtmo(owner, GregSpeech.mineAtmoRain(), ATMO_RAIN, 2400);
            } else if (dayTime >= 13000L && dayTime <= 23000L && (this.mineAtmoFlags & ATMO_NIGHT) == 0) {
                sayAtmo(owner, GregSpeech.mineAtmoNight(), ATMO_NIGHT, 2400);
            }
        }
    }

    private void finishMining(Player owner, String message) {
        if (this.oresCollected > 0) {
            addTrait(RelationshipTrait.RELIABLE, 1);
        }
        clearMiningState();
        resetNavigationState();
        this.oreTargetAmount = 0;
        this.oresCollected = 0;
        this.failedTargetsInRow = 0;
        finishTaskWithDelivery(owner, message);
    }

    // =========================================================================
    // ДОБЫЧА ЕДЫ / ОХОТА (HUNT_FOOD): ЖИВОТНЫЕ + ЯГОДЫ
    // =========================================================================

    public void startHuntingFood(int amount) {
        if (this.isPassenger()) {
            this.stopRiding();
        }
        ensureHuntWeaponEquipped();
        clearCurrentChopTarget();
        restorePreFishingMainHand();
        clearFishingState();
        clearMiningState();
        clearHuntingState();
        clearSmeltAndBuildState();
        clearFarmState();
        clearTakeContainerState();
        resetNavigationState();
        this.awaitingDeliveryChoice = false;
        this.failedTargetsInRow = 0;
        this.foodTargetAmount = Math.max(1, amount);
        this.foodCollected = 0;
        if (!this.executingQueuedStep) {
            this.taskCollectedItems.clear();
        }
        this.searchCooldown = 0;
        this.mode = Mode.HUNT_FOOD;
        this.setTarget(null);
    }

    private void clearHuntingState() {
        this.currentPreyUuid = null;
        this.currentBerryPos = null;
        this.huntLootWaitTicks = 0;
        this.huntStaleTicks = 0;
        this.unreachablePrey.clear();
        this.unreachableDrops.clear();
    }

    private void ensureHuntWeaponEquipped() {
        Item held = this.getMainHandItem().getItem();
        if (held instanceof SwordItem || held instanceof AxeItem) {
            return;
        }
        int bestSlot = -1;
        int bestScore = 0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (st.isEmpty()) continue;
            int score = 0;
            if (st.getItem() instanceof SwordItem) score = 2;
            else if (st.getItem() instanceof AxeItem) score = 1;
            if (score > bestScore) {
                bestScore = score;
                bestSlot = i;
            }
        }
        if (bestSlot == -1) return;
        ItemStack prevMain = this.equipment.getItem(4).copy();
        ItemStack weaponCopy = this.inventory.getItem(bestSlot).copy();
        this.inventory.setItem(bestSlot, prevMain);
        this.inventory.setChanged();
        this.equipment.setItem(4, weaponCopy);
        syncSafeFoodCount();
        syncGearScore();
    }

    private boolean isHuntLootStack(ItemStack st) {
        if (st.isEmpty()) return false;
        if (st.get(DataComponents.FOOD) != null && !isHarmfulFood(st)) return true;
        return st.is(Items.LEATHER) || st.is(Items.FEATHER) || st.is(ItemTags.WOOL);
    }

    private boolean isValidHuntPrey(Animal a) {
        if (a == null || !a.isAlive() || a.isBaby() || a.hasCustomName() || a.isLeashed()) {
            return false;
        }
        if (this.unreachablePrey.contains(a.getUUID())) {
            return false;
        }
        if (a instanceof MushroomCow) return false;
        return a instanceof Cow || a instanceof Pig || a instanceof Sheep
                || a instanceof Chicken || a instanceof Rabbit;
    }

    private Animal findNearestPrey(Player owner) {
        List<Animal> near = this.level().getEntitiesOfClass(
                Animal.class,
                this.getBoundingBox().inflate(24.0),
                this::isValidHuntPrey
        );
        if (!near.isEmpty()) {
            near.sort(Comparator.comparingDouble(this::distanceToSqr));
            return near.get(0);
        }
        List<Animal> far = this.level().getEntitiesOfClass(
                Animal.class,
                this.getBoundingBox().inflate(64.0),
                this::isValidHuntPrey
        );
        if (!far.isEmpty()) {
            far.sort(Comparator.comparingDouble(this::distanceToSqr));
            return far.get(0);
        }
        if (owner != null && owner.level() == this.level()) {
            List<Animal> nearOwner = this.level().getEntitiesOfClass(
                    Animal.class,
                    owner.getBoundingBox().inflate(32.0),
                    this::isValidHuntPrey
            );
            if (!nearOwner.isEmpty()) {
                nearOwner.sort(Comparator.comparingDouble(this::distanceToSqr));
                return nearOwner.get(0);
            }
        }
        return null;
    }

    private BlockPos findNearestBerryBush() {
        BlockPos origin = this.blockPosition();
        BlockPos best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (int dx = -24; dx <= 24; dx++) {
            for (int dz = -24; dz <= 24; dz++) {
                for (int dy = -5; dy <= 5; dy++) {
                    BlockPos p = origin.offset(dx, dy, dz);
                    if (isBlacklisted(p)) continue;
                    BlockState st = this.level().getBlockState(p);
                    if (st.is(Blocks.SWEET_BERRY_BUSH)
                            && st.hasProperty(SweetBerryBushBlock.AGE)
                            && st.getValue(SweetBerryBushBlock.AGE) >= 2) {
                        double d = p.distSqr(origin);
                        if (d < bestDistSq) {
                            bestDistSq = d;
                            best = p.immutable();
                        }
                    }
                }
            }
        }
        return best;
    }

    private void finishHunting(Player owner, String message) {
        if (this.foodCollected > 0) {
            addTrait(RelationshipTrait.RELIABLE, 1);
        }
        clearHuntingState();
        resetNavigationState();
        this.foodTargetAmount = 0;
        this.foodCollected = 0;
        this.failedTargetsInRow = 0;
        finishTaskWithDelivery(owner, message);
    }

    private void tickHuntFood(Player owner) {
        if (this.searchCooldown > 0) this.searchCooldown--;

        if (this.foodCollected >= this.foodTargetAmount) {
            finishHunting(owner, GregSpeech.huntDone(this.foodCollected));
            return;
        }

        // A. Подбираем выпавшую еду и дроп животных в радиусе 20 блоков
        List<ItemEntity> drops = this.level().getEntitiesOfClass(
                ItemEntity.class,
                this.getBoundingBox().inflate(20.0),
                e -> e.isAlive() && !this.unreachableDrops.contains(e.getUUID()) && isHuntLootStack(e.getItem())
        );
        if (!drops.isEmpty()) {
            drops.sort(Comparator.comparingDouble(this::distanceToSqr));
            ItemEntity item = drops.get(0);
            if (this.distanceToSqr(item) > 6.25) {
                NavStatus dropStatus = navigateTowardTarget(item.blockPosition(), 1, 1.3);
                if (dropStatus == NavStatus.BLOCKED) {
                    this.unreachableDrops.add(item.getUUID());
                    resetNavigationState();
                }
                return;
            }
            this.getNavigation().stop();
            ItemStack st = item.getItem().copy();
            int beforeCount = st.getCount();
            boolean isEdible = st.get(DataComponents.FOOD) != null && !isHarmfulFood(st);
            this.taskCollectedItems.add(st.getItem());
            ItemStack rem = this.inventory.addItem(st);
            int picked = beforeCount - rem.getCount();
            if (rem.isEmpty()) {
                item.discard();
            } else {
                item.setItem(rem);
            }
            syncSafeFoodCount();
            if (picked > 0) {
                this.playSound(SoundEvents.ITEM_PICKUP, 0.7f, 1.0f);
                if (isEdible) {
                    this.foodCollected += picked;
                    this.foodHuntedTotal += picked;
                }
            }
            if (!rem.isEmpty()) {
                finishHunting(owner, GregSpeech.huntInvFull(this.foodCollected));
                return;
            }
            if (this.foodCollected >= this.foodTargetAmount) {
                finishHunting(owner, GregSpeech.huntDone(this.foodCollected));
            }
            return;
        }

        if (this.huntLootWaitTicks > 0) {
            this.getNavigation().stop();
            return;
        }

        // B. Сбор спелых ягод, если выбрали куст
        if (this.currentBerryPos != null) {
            BlockState st = this.level().getBlockState(this.currentBerryPos);
            if (!st.is(Blocks.SWEET_BERRY_BUSH)
                    || !st.hasProperty(SweetBerryBushBlock.AGE)
                    || st.getValue(SweetBerryBushBlock.AGE) < 2) {
                this.currentBerryPos = null;
            } else {
                double distSq = this.distanceToSqr(Vec3.atCenterOf(this.currentBerryPos));
                if (distSq > 9.0) {
                    NavStatus status = navigateTowardTarget(this.currentBerryPos, 1, 1.25);
                    if (status == NavStatus.BLOCKED) {
                        blacklistBlock(this.currentBerryPos);
                        this.currentBerryPos = null;
                    }
                    return;
                }
                this.getNavigation().stop();
                int age = st.getValue(SweetBerryBushBlock.AGE);
                int berries = (age >= 3 ? 2 : 1) + this.random.nextInt(2);
                this.level().setBlock(this.currentBerryPos, st.setValue(SweetBerryBushBlock.AGE, 1), 2);
                this.swing(InteractionHand.MAIN_HAND);
                this.playSound(SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, 0.8f, 1.0f);
                ItemStack berryStack = new ItemStack(Items.SWEET_BERRIES, berries);
                this.taskCollectedItems.add(Items.SWEET_BERRIES);
                ItemStack rem = this.inventory.addItem(berryStack);
                int picked = berries - rem.getCount();
                if (!rem.isEmpty()) {
                    this.spawnAtLocation(rem);
                }
                syncSafeFoodCount();
                this.foodCollected += picked;
                this.foodHuntedTotal += picked;
                if (this.huntBerryCommentCooldown <= 0) {
                    chat(owner, GregSpeech.huntBerries());
                    this.huntBerryCommentCooldown = 600;
                }
                this.currentBerryPos = null;
                if (!rem.isEmpty()) {
                    finishHunting(owner, GregSpeech.huntInvFull(this.foodCollected));
                } else if (this.foodCollected >= this.foodTargetAmount) {
                    finishHunting(owner, GregSpeech.huntDone(this.foodCollected));
                }
                return;
            }
        }

        // C. Поиск и охота на безопасных животных
        Animal prey = null;
        if (this.currentPreyUuid != null && this.level() instanceof ServerLevel sl) {
            Entity e = sl.getEntity(this.currentPreyUuid);
            if (e instanceof Animal a && isValidHuntPrey(a)) {
                prey = a;
            } else {
                this.currentPreyUuid = null;
                this.huntStaleTicks = 0;
            }
        }

        if (prey == null) {
            if (this.searchCooldown > 0) return;
            prey = findNearestPrey(owner);
            if (prey != null) {
                this.currentPreyUuid = prey.getUUID();
                this.huntStaleTicks = 0;
                resetNavigationState();
                this.searchCooldown = 10;
            } else {
                BlockPos berry = findNearestBerryBush();
                if (berry != null) {
                    this.currentBerryPos = berry;
                    resetNavigationState();
                    this.searchCooldown = 10;
                    return;
                }
                if (this.foodCollected > 0) {
                    finishHunting(owner, GregSpeech.huntPartial(this.foodCollected));
                } else {
                    chat(owner, GregSpeech.huntNoPrey());
                    this.mode = Mode.FOLLOW;
                }
                return;
            }
        }

        double preyDistSq = this.distanceToSqr(prey);
        if (preyDistSq > 6.25) {
            NavStatus status = navigateTowardTarget(prey.blockPosition(), 1, 1.3);
            this.huntStaleTicks++;
            if (status == NavStatus.BLOCKED || this.huntStaleTicks > 240) {
                this.unreachablePrey.add(prey.getUUID());
                this.currentPreyUuid = null;
                this.huntStaleTicks = 0;
                resetNavigationState();
                this.searchCooldown = 4;
            }
            return;
        }

        this.getNavigation().stop();
        this.getLookControl().setLookAt(prey);
        if (this.huntAttackCooldown <= 0) {
            this.swing(InteractionHand.MAIN_HAND);
            this.doHurtTarget(prey);
            this.huntAttackCooldown = 14;
            this.huntStaleTicks = 0;
            if (!prey.isAlive() || prey.isDeadOrDying()) {
                this.currentPreyUuid = null;
                this.huntLootWaitTicks = 10;
                this.searchCooldown = 0;
            }
        }
    }

    // =========================================================================
    // ШАХТЁР v1 (MINE_ORE): БЕЗОПАСНАЯ ДОБЫЧА РУДЫ И ЖИЛ
    // =========================================================================

    private int computeMineDuration(BlockPos pos, ItemStack held) {
        BlockState oreState = this.level().getBlockState(pos);
        float hardness = Math.max(0.5f, oreState.getDestroySpeed(this.level(), pos));
        float toolSpeed = Math.max(1.0f, held.getDestroySpeed(oreState));
        return Math.max(8, Math.min(70, Math.round((hardness * 30.0f) / toolSpeed)));
    }

    private void abandonCurrentOre(Player owner) {
        if (this.currentOrePos != null) {
            this.mineUnreachable.add(this.currentOrePos.immutable());
        }
        clearBreakProgress();
        this.currentOrePos = null;
        this.currentOreStandPos = null;
        this.mineDuration = 0;
        this.mineApproachTicks = 0;
        this.mineNoProgressTicks = 0;
        this.mineApproachBestDistSq = Double.MAX_VALUE;
        resetNavigationState();
        this.failedTargetsInRow++;
        this.searchCooldown = 2;
        if (!this.tunnelActive && this.failedTargetsInRow >= MAX_FAILED_TARGETS) {
            if (this.oresCollected > 0) {
                finishMining(owner, GregSpeech.minePartial(this.oresCollected));
            } else {
                chat(owner, GregSpeech.mineBlocked());
                this.mode = Mode.FOLLOW;
            }
            this.failedTargetsInRow = 0;
        }
    }

    // =========================================================================
    // ШАХТЁР v2: АВТОНОМНАЯ ПРОХОДКА ТУННЕЛЕЙ (1x2) И ЛЕСТНИЦ ВНИЗ (1x3)
    // =========================================================================

    private boolean isNaturalMineableRock(BlockPos pos, BlockState state) {
        if (state == null || state.isAir()) return false;
        if (state.getDestroySpeed(this.level(), pos) < 0.0f) return false;
        if (this.level().getBlockEntity(pos) != null) return false;
        if (!this.level().getFluidState(pos).isEmpty()) return false;
        if (OreFilter.ANY.matches(state)) return true;
        Block b = state.getBlock();
        return b == Blocks.STONE
                || b == Blocks.DEEPSLATE
                || b == Blocks.TUFF
                || b == Blocks.GRANITE
                || b == Blocks.DIORITE
                || b == Blocks.ANDESITE
                || b == Blocks.CALCITE
                || b == Blocks.DRIPSTONE_BLOCK
                || b == Blocks.SMOOTH_BASALT
                || b == Blocks.BLACKSTONE
                || b == Blocks.BASALT
                || b == Blocks.NETHERRACK
                || b == Blocks.DIRT
                || b == Blocks.COARSE_DIRT
                || b == Blocks.ROOTED_DIRT
                || b == Blocks.GRASS_BLOCK
                || b == Blocks.PODZOL
                || b == Blocks.MYCELIUM
                || b == Blocks.CLAY
                || b == Blocks.MUD
                || b == Blocks.MOSS_BLOCK
                || b == Blocks.GRAVEL
                || b == Blocks.SAND
                || b == Blocks.RED_SAND
                || b == Blocks.SANDSTONE
                || b == Blocks.RED_SANDSTONE
                || b == Blocks.SNOW_BLOCK
                || b == Blocks.ICE
                || b == Blocks.PACKED_ICE;
    }

    private boolean isBulkTunnelJunk(Item item) {
        return item == Items.DIRT
                || item == Items.GRAVEL
                || item == Items.TUFF
                || item == Items.GRANITE
                || item == Items.DIORITE
                || item == Items.ANDESITE
                || item == Items.FLINT
                || item == Items.SAND
                || item == Items.RED_SAND
                || item == Items.NETHERRACK
                || item == Items.BLACKSTONE
                || item == Items.BASALT
                || item == Items.CALCITE
                || item == Items.DRIPSTONE_BLOCK
                || item == Items.SMOOTH_BASALT;
    }

    private int countBuildingRockInBackpack() {
        int count = 0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!st.isEmpty() && (st.is(Items.COBBLESTONE) || st.is(Items.COBBLED_DEEPSLATE))) {
                count += st.getCount();
            }
        }
        return count;
    }

    private boolean addTunnelDropToBackpack(ItemStack drop) {
        if (drop.isEmpty()) return false;
        Item item = drop.getItem();
        if (item == Items.COBBLESTONE || item == Items.COBBLED_DEEPSLATE) {
            int keepRoom = 64 - countBuildingRockInBackpack();
            if (keepRoom <= 0) {
                return false;
            }
            ItemStack toStore = drop.copy();
            if (toStore.getCount() > keepRoom) {
                toStore.setCount(keepRoom);
            }
            this.inventory.addItem(toStore);
            this.inventory.setChanged();
            return false;
        }
        if (isBulkTunnelJunk(item)) {
            return false;
        }
        this.taskCollectedItems.add(item);
        ItemStack remainder = this.inventory.addItem(drop);
        if (!remainder.isEmpty()) {
            this.spawnAtLocation(remainder);
            return true;
        }
        return false;
    }

    private boolean hasFluidHazardAround(BlockPos... cutBlocks) {
        for (BlockPos block : cutBlocks) {
            if (!this.level().getFluidState(block).isEmpty()) {
                return true;
            }
            for (Direction dir : Direction.values()) {
                var fluid = this.level().getFluidState(block.relative(dir));
                if (fluid.is(FluidTags.LAVA) || fluid.is(FluidTags.WATER)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isStepFloorSafeOrBridgeable(BlockPos nextFeet) {
        if (this.level().getFluidState(nextFeet.below()).is(FluidTags.LAVA)
                || this.level().getFluidState(nextFeet.below(2)).is(FluidTags.LAVA)) {
            return false;
        }
        BlockState floor = this.level().getBlockState(nextFeet.below());
        if (floor.isSolid()) {
            return true;
        }
        return floor.canBeReplaced()
                && this.level().getFluidState(nextFeet.below()).isEmpty()
                && countBuildingRockInBackpack() > 0;
    }

    private boolean tryPlaceBridgeBlock(BlockPos floorPos, Player owner) {
        BlockState floorState = this.level().getBlockState(floorPos);
        if (floorState.isSolid()) return true;
        if (!floorState.canBeReplaced() || !this.level().getFluidState(floorPos).isEmpty()) return false;

        int slot = -1;
        boolean useDeepslate = false;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!st.isEmpty() && (st.is(Items.COBBLESTONE) || st.is(Items.COBBLED_DEEPSLATE))) {
                slot = i;
                useDeepslate = st.is(Items.COBBLED_DEEPSLATE);
                break;
            }
        }
        if (slot == -1) return false;

        BlockState placeState = (useDeepslate ? Blocks.COBBLED_DEEPSLATE : Blocks.COBBLESTONE).defaultBlockState();
        this.level().setBlock(floorPos, placeState, 3);
        this.inventory.getItem(slot).shrink(1);
        this.inventory.setChanged();
        this.playSound(SoundEvents.STONE_PLACE, 0.7f, 1.0f);
        this.swing(InteractionHand.OFF_HAND);
        if (this.mineTunnelCommentCooldown <= 0 && owner != null) {
            chat(owner, GregSpeech.mineTunnelBridge());
            this.mineTunnelCommentCooldown = 260;
        }
        return true;
    }

    private boolean canDigTunnelStep(BlockPos cursor, Direction dir, boolean stairDown, ItemStack held) {
        BlockPos nextFeet = stairDown ? cursor.relative(dir).below() : cursor.relative(dir);
        if (stairDown && nextFeet.getY() < this.level().getMinBuildHeight() + 6) {
            return false;
        }
        BlockPos[] cutBlocks = stairDown
                ? new BlockPos[]{nextFeet.above(2), nextFeet.above(), nextFeet}
                : new BlockPos[]{nextFeet.above(), nextFeet};

        if (hasFluidHazardAround(cutBlocks)) {
            return false;
        }
        if (!isStepFloorSafeOrBridgeable(nextFeet)) {
            return false;
        }
        for (BlockPos pos : cutBlocks) {
            if (isOpenForOre(pos)) continue;
            BlockState st = this.level().getBlockState(pos);
            if (!isNaturalMineableRock(pos, st)) {
                return false;
            }
            if (OreFilter.ANY.matches(st) && !held.isCorrectToolForDrops(st)) {
                return false;
            }
        }
        return true;
    }

    private void tickTunnelDigging(Player owner, ItemStack held) {
        if (this.tunnelStepsDug >= MAX_TUNNEL_STEPS) {
            if (this.oresCollected > 0) {
                finishMining(owner, GregSpeech.mineTunnelTired(this.currentOreFilter.labelRu()));
            } else {
                chat(owner, GregSpeech.mineTunnelTired(this.currentOreFilter.labelRu()));
                clearMiningState();
                this.mode = Mode.FOLLOW;
            }
            return;
        }

        int minStopY = Math.max(this.mineTargetY, this.level().getMinBuildHeight() + 6);
        if (this.mineStyle == MineStyle.STAIR_DOWN && this.blockPosition().getY() <= minStopY) {
            this.mineStyle = MineStyle.TUNNEL;
            this.tunnelCursor = this.blockPosition().immutable();
            this.currentTunnelBlock = null;
            this.mineProgress = 0;
            this.tunnelTurnsInRow = 0;
            chat(owner, GregSpeech.mineReachedDepth(this.blockPosition().getY()));
        }

        if (this.tunnelCursor == null) {
            this.tunnelCursor = this.blockPosition().immutable();
        }

        // Если Грег отходил на боковую жилу — сначала возвращаемся к забою
        double cursorDistSq = this.distanceToSqr(Vec3.atCenterOf(this.tunnelCursor));
        if (cursorDistSq > 4.84 && this.currentTunnelBlock == null) {
            this.tunnelCursorApproachTicks++;
            if (this.repathCooldown > 0) this.repathCooldown--;
            if (this.repathCooldown <= 0 || this.getNavigation().isDone()) {
                Path back = this.getNavigation().createPath(this.tunnelCursor, 0);
                if (back != null && back.canReach()) {
                    this.getNavigation().moveTo(back, 1.2);
                    this.repathCooldown = 14;
                } else {
                    this.tunnelCursor = this.blockPosition().immutable();
                    this.tunnelCursorApproachTicks = 0;
                }
            }
            if (this.tunnelCursorApproachTicks >= 60) {
                this.tunnelCursor = this.blockPosition().immutable();
                this.tunnelCursorApproachTicks = 0;
            }
            return;
        }
        this.tunnelCursorApproachTicks = 0;

        boolean stairDown = (this.mineStyle == MineStyle.STAIR_DOWN);
        if (!canDigTunnelStep(this.tunnelCursor, this.mineDir, stairDown, held)) {
            Direction cw = this.mineDir.getClockWise();
            Direction ccw = this.mineDir.getCounterClockWise();
            Direction turned = null;
            if (canDigTunnelStep(this.tunnelCursor, cw, stairDown, held)) {
                turned = cw;
            } else if (canDigTunnelStep(this.tunnelCursor, ccw, stairDown, held)) {
                turned = ccw;
            }

            if (turned != null && this.tunnelTurnsInRow < 4) {
                this.mineDir = turned;
                this.currentTunnelBlock = null;
                this.mineProgress = 0;
                this.tunnelTurnsInRow++;
                if (this.mineTunnelCommentCooldown <= 0) {
                    chat(owner, GregSpeech.mineTunnelTurn());
                    this.mineTunnelCommentCooldown = 200;
                }
            } else if (stairDown) {
                // Если спуск упёрся в лаву/воду/постройку — переходим на горизонтальный штрек
                this.mineStyle = MineStyle.TUNNEL;
                this.tunnelTurnsInRow = 0;
                this.currentTunnelBlock = null;
                this.mineProgress = 0;
                chat(owner, GregSpeech.mineStairsBlocked(this.blockPosition().getY()));
                return;
            } else {
                if (this.oresCollected > 0) {
                    finishMining(owner, GregSpeech.minePartial(this.oresCollected));
                } else {
                    chat(owner, GregSpeech.mineBlocked());
                    clearMiningState();
                    this.mode = Mode.FOLLOW;
                }
                return;
            }
        }

        BlockPos nextFeet = stairDown ? this.tunnelCursor.relative(this.mineDir).below() : this.tunnelCursor.relative(this.mineDir);
        BlockPos[] cutBlocks = stairDown
                ? new BlockPos[]{nextFeet.above(2), nextFeet.above(), nextFeet}
                : new BlockPos[]{nextFeet.above(), nextFeet};

        BlockPos target = null;
        for (BlockPos pos : cutBlocks) {
            if (!isOpenForOre(pos)) {
                target = pos.immutable();
                break;
            }
        }

        if (target == null) {
            if (!this.level().getBlockState(nextFeet.below()).isSolid()) {
                if (!tryPlaceBridgeBlock(nextFeet.below(), owner)) {
                    this.mineDir = this.mineDir.getClockWise();
                    this.tunnelTurnsInRow++;
                    return;
                }
            }
            this.tunnelCursor = nextFeet.immutable();
            this.tunnelStepsDug++;
            this.tunnelTurnsInRow = 0;
            this.currentTunnelBlock = null;
            this.mineProgress = 0;
            this.getNavigation().moveTo(nextFeet.getX() + 0.5, nextFeet.getY(), nextFeet.getZ() + 0.5, 1.2);
            return;
        }

        BlockState targetState = this.level().getBlockState(target);
        if (this.currentOreFilter.matches(targetState)
                && canHarvestMiningBlock(targetState, held)
                && isSafeOreToMine(target, owner)) {
            this.currentTunnelBlock = null;
            this.mineProgress = 0;
            this.currentOrePos = target;
            this.currentOreStandPos = this.blockPosition().immutable();
            this.mineDuration = computeMineDuration(target, held);
            this.mineApproachTicks = 0;
            this.mineNoProgressTicks = 0;
            this.mineApproachBestDistSq = Double.MAX_VALUE;
            return;
        }

        if (this.currentTunnelBlock == null || !this.currentTunnelBlock.equals(target)) {
            if (this.level() instanceof ServerLevel sl && this.currentTunnelBlock != null) {
                sl.destroyBlockProgress(this.getId(), this.currentTunnelBlock, -1);
            }
            this.currentTunnelBlock = target;
            this.mineProgress = 0;
            this.mineDuration = Math.max(6, Math.min(45, computeMineDuration(target, held)));
        }

        Vec3 eyePos = this.getEyePosition();
        if (eyePos.distanceToSqr(Vec3.atCenterOf(target)) > 21.0) {
            this.getNavigation().moveTo(this.tunnelCursor.getX() + 0.5, this.tunnelCursor.getY(), this.tunnelCursor.getZ() + 0.5, 1.2);
            return;
        }

        this.getNavigation().stop();
        this.getLookControl().setLookAt(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);

        if (this.level() instanceof ServerLevel serverLevel) {
            if (this.mineProgress % 5 == 0) {
                this.swing(InteractionHand.MAIN_HAND);
                this.playSound(targetState.getSoundType().getHitSound(), 0.7f, 1.0f);
            }

            this.mineProgress++;
            int stage = Math.min(9, (int) ((this.mineProgress / (float) Math.max(1, this.mineDuration)) * 10.0f));
            serverLevel.destroyBlockProgress(this.getId(), target, stage);

            if (this.mineProgress >= this.mineDuration) {
                serverLevel.destroyBlockProgress(this.getId(), target, -1);
                List<ItemStack> drops = Block.getDrops(
                        targetState, serverLevel, target, serverLevel.getBlockEntity(target), this, held
                );
                if (!serverLevel.destroyBlock(target, false, this)) {
                    finishMining(owner, GregSpeech.blockedTunnel());
                    return;
                }

                boolean inventoryFull = false;
                for (ItemStack drop : drops) {
                    if (addTunnelDropToBackpack(drop)) {
                        inventoryFull = true;
                    }
                }
                syncSafeFoodCount();

                // Разблокируем соседей и сразу подхватываем вскрывшуюся руду вокруг сломанного блока
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dy = -2; dy <= 2; dy++) {
                        for (int dz = -2; dz <= 2; dz++) {
                            this.mineUnreachable.remove(target.offset(dx, dy, dz));
                        }
                    }
                }
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (dx == 0 && dy == 0 && dz == 0) continue;
                            BlockPos n = target.offset(dx, dy, dz);
                            if (this.mineUnreachable.contains(n)) continue;
                            BlockState ns = serverLevel.getBlockState(n);
                            if (this.currentOreFilter.matches(ns) && isExposedOre(n) && !this.veinQueue.contains(n)) {
                                this.veinQueue.addLast(n.immutable());
                            }
                        }
                    }
                }

                String toolNameBefore = this.getMainHandItem().getHoverName().getString();
                boolean toolBroke = damageMainHandTool(1, owner, true);
                this.currentTunnelBlock = null;
                this.mineProgress = 0;
                this.mineDuration = 0;
                this.searchCooldown = 0;

                if (inventoryFull) {
                    if (toolBroke) chat(owner, GregSpeech.toolBroken(toolNameBefore));
                    onMineInventoryFull(owner);
                } else if (this.currentOreFilter.requiresPickaxe()
                        && !(this.getMainHandItem().getItem() instanceof PickaxeItem)
                        && !ensurePickaxeEquipped()) {
                    finishMining(owner, this.oresCollected > 0
                            ? GregSpeech.minePickaxeBrokenPartial(this.oresCollected)
                            : GregSpeech.toolBroken(toolNameBefore));
                } else if (toolBroke) {
                    chat(owner, GregSpeech.toolBroken(toolNameBefore));
                }
            }
        }
    }

    private void tickMineOre(Player owner) {
        if (this.searchCooldown > 0) this.searchCooldown--;
        tickMineAtmosphere(owner);

        // Возврат в забой после разгрузки в сундук
        if (this.mineReturnPos != null) {
            this.mineReturnTicks++;
            double retDistSq = this.distanceToSqr(Vec3.atCenterOf(this.mineReturnPos));
            boolean giveUp = this.mineReturnTicks > 2400;
            if (retDistSq > 9.0 && !giveUp) {
                NavStatus retStatus = navigateTowardTarget(this.mineReturnPos, 2, 1.2);
                if (retStatus != NavStatus.BLOCKED) {
                    return;
                }
                giveUp = true;
            }
            if (giveUp && retDistSq > 9.0 && this.tunnelActive) {
                this.tunnelCursor = this.blockPosition().immutable();
            }
            this.mineReturnPos = null;
            this.mineReturnTicks = 0;
            resetNavigationState();
        }

        if (this.oresCollected >= this.oreTargetAmount) {
            finishMining(owner, GregSpeech.mineDone(this.oresCollected));
            return;
        }

        if (this.currentOreFilter.requiresPickaxe() && !ensurePickaxeEquipped()) {
            if (this.oresCollected > 0) {
                finishMining(owner, GregSpeech.minePickaxeBrokenPartial(this.oresCollected));
            } else {
                chat(owner, GregSpeech.mineNoPickaxe());
                this.mode = Mode.FOLLOW;
            }
            return;
        }

        ItemStack held = this.getMainHandItem();
        if (this.currentOrePos != null) {
            BlockState curState = this.level().getBlockState(this.currentOrePos);
            if (!this.currentOreFilter.matches(curState)
                    || !canHarvestMiningBlock(curState, held)
                    || !isSafeOreToMine(this.currentOrePos, owner)) {
                clearBreakProgress();
                this.currentOrePos = null;
                this.currentOreStandPos = null;
                this.mineDuration = 0;
                this.mineApproachTicks = 0;
                this.mineNoProgressTicks = 0;
                this.mineApproachBestDistSq = Double.MAX_VALUE;
            }
        }

        if (this.currentOrePos == null) {
            if (this.currentTunnelBlock == null && this.searchCooldown <= 0) {
                OreTarget found;
                if (this.tunnelActive) {
                    Map<BlockPos, Boolean> pathCache = new HashMap<>();
                    int[] pathBudget = {24};
                    found = pickBestVeinOre(owner, held, pathCache, pathBudget);
                    if (found == null) {
                        found = scanOrePass(this.blockPosition(), 7, -3, 4, held, owner, pathCache, pathBudget);
                    }
                } else {
                    found = findNearestOre(owner, held);
                }
                if (found != null) {
                    this.currentOrePos = found.orePos().immutable();
                    this.currentOreStandPos = found.standPos() != null ? found.standPos().immutable() : null;
                    this.mineProgress = 0;
                    this.mineDuration = computeMineDuration(this.currentOrePos, held);
                    this.mineApproachTicks = 0;
                    this.mineNoProgressTicks = 0;
                    this.mineApproachBestDistSq = Double.MAX_VALUE;
                    this.searchCooldown = 10;
                    resetNavigationState();
                } else if (!this.tunnelActive) {
                    if (this.currentOreFilter.isPlainBlock() && !this.currentOreFilter.requiresPickaxe()) {
                        if (this.oresCollected > 0) {
                            finishMining(owner, GregSpeech.minePartial(this.oresCollected));
                        } else {
                            chat(owner, GregSpeech.mineNoOre(this.currentOreFilter.labelRu()));
                            clearMiningState();
                            if (!runQueuedTaskIfAny(owner)) {
                                this.mode = Mode.FOLLOW;
                            }
                        }
                        return;
                    }
                    this.tunnelActive = true;
                    this.tunnelCursor = this.blockPosition().immutable();
                    this.tunnelStepsDug = 0;
                    this.tunnelTurnsInRow = 0;
                    this.tunnelCursorApproachTicks = 0;
                    this.currentTunnelBlock = null;
                    this.searchCooldown = 12;
                    boolean shouldDescend = this.level().dimension() == Level.OVERWORLD
                            && this.currentOreFilter != OreFilter.STONE
                            && this.blockPosition().getY() > this.mineTargetY + 6
                            && (this.level().canSeeSky(this.blockPosition())
                                    || this.currentOreFilter == OreFilter.DIAMOND
                                    || this.currentOreFilter == OreFilter.REDSTONE
                                    || this.currentOreFilter == OreFilter.GOLD
                                    || this.currentOreFilter == OreFilter.LAPIS
                                    || (this.currentOreFilter == OreFilter.DEEPSLATE && this.blockPosition().getY() > 0)
                                    || (this.currentOreFilter == OreFilter.IRON && this.blockPosition().getY() > 48)
                                    || (this.currentOreFilter == OreFilter.ANY && this.blockPosition().getY() > 54));
                    if (shouldDescend) {
                        this.mineStyle = MineStyle.STAIR_DOWN;
                        chat(owner, GregSpeech.mineAutoStartStairs(this.mineTargetY));
                    } else {
                        this.mineStyle = MineStyle.TUNNEL;
                        chat(owner, GregSpeech.mineAutoStartTunnel());
                    }
                    tickTunnelDigging(owner, held);
                    return;
                } else {
                    this.searchCooldown = 10;
                }
            }

            if (this.currentOrePos == null) {
                if (this.tunnelActive) {
                    tickTunnelDigging(owner, held);
                }
                return;
            }
        }

        Vec3 eyePos = this.getEyePosition();
        double eyeDistSq = eyePos.distanceToSqr(Vec3.atCenterOf(this.currentOrePos));
        boolean canSeeOre = canSeeOreFrom(eyePos, this.currentOrePos);
        boolean unsafeUnderFeet = this.currentOrePos.equals(this.blockPosition().below())
                && !hasSafeFloorUnder(this.currentOrePos);

        // Если цель в пределах руки, но перекрыта другим подходящим блоком руды — сразу переключаемся на передний блок
        if (!canSeeOre && eyeDistSq <= 21.0) {
            BlockPos frontOre = getBlockingOreIfAny(eyePos, this.currentOrePos, held);
            if (frontOre != null && !(frontOre.equals(this.blockPosition().below()) && !hasSafeFloorUnder(frontOre))) {
                if (!this.veinQueue.contains(this.currentOrePos)) {
                    this.veinQueue.addFirst(this.currentOrePos.immutable());
                }
                this.mineUnreachable.remove(frontOre);
                this.currentOrePos = frontOre.immutable();
                this.currentOreStandPos = this.blockPosition().immutable();
                this.mineProgress = 0;
                this.mineDuration = computeMineDuration(frontOre, held);
                this.mineApproachTicks = 0;
                this.mineNoProgressTicks = 0;
                this.mineApproachBestDistSq = Double.MAX_VALUE;
                canSeeOre = true;
                unsafeUnderFeet = false;
            }
        }

        if (eyeDistSq > 21.0 || !canSeeOre || unsafeUnderFeet) {
            clearBreakProgress();
            boolean validStand = this.currentOreStandPos != null
                    && isSafeMiningStandSpot(this.currentOreStandPos)
                    && (!this.currentOreStandPos.equals(this.currentOrePos.above()) || hasSafeFloorUnder(this.currentOrePos));
            if (!validStand) {
                this.currentOreStandPos = findOreStandPos(this.currentOrePos, new HashMap<>(), new int[]{12});
                this.mineApproachBestDistSq = Double.MAX_VALUE;
                this.mineNoProgressTicks = 0;
            }
            if (this.currentOreStandPos == null) {
                abandonCurrentOre(owner);
                return;
            }

            double distToStandSq = this.distanceToSqr(Vec3.atCenterOf(this.currentOreStandPos));
            if (distToStandSq < this.mineApproachBestDistSq - 0.25) {
                this.mineApproachBestDistSq = distToStandSq;
                this.mineNoProgressTicks = 0;
            } else {
                this.mineNoProgressTicks++;
            }

            if (this.repathCooldown > 0) {
                this.repathCooldown--;
            }

            if (distToStandSq <= 2.25 && this.getNavigation().isDone()) {
                this.getMoveControl().setWantedPosition(
                        this.currentOreStandPos.getX() + 0.5,
                        this.currentOreStandPos.getY(),
                        this.currentOreStandPos.getZ() + 0.5,
                        1.1
                );
                if (distToStandSq <= 0.35) {
                    this.mineNoProgressTicks += 6;
                }
            } else if (this.repathCooldown <= 0 || this.getNavigation().isDone()) {
                BlockPos origin = this.blockPosition();
                Path direct = this.currentOreStandPos.equals(origin)
                        ? null
                        : this.getNavigation().createPath(this.currentOreStandPos, 0);
                if (direct != null && direct.canReach()) {
                    this.getNavigation().moveTo(direct, 1.2);
                    this.repathCooldown = 12;
                } else {
                    BlockPos altStand = findOreStandPos(this.currentOrePos, new HashMap<>(), new int[]{10});
                    if (altStand != null && !altStand.equals(this.currentOreStandPos)) {
                        this.currentOreStandPos = altStand.immutable();
                        this.mineApproachBestDistSq = Double.MAX_VALUE;
                        this.mineNoProgressTicks = 0;
                        Path altPath = altStand.equals(origin)
                                ? null
                                : this.getNavigation().createPath(altStand, 0);
                        if (altPath != null && altPath.canReach()) {
                            this.getNavigation().moveTo(altPath, 1.2);
                            this.repathCooldown = 12;
                        } else if (!altStand.equals(origin)) {
                            abandonCurrentOre(owner);
                            return;
                        }
                    } else if (!this.currentOreStandPos.equals(origin)) {
                        abandonCurrentOre(owner);
                        return;
                    }
                }
            }

            this.mineApproachTicks++;
            if (this.mineNoProgressTicks >= 55 || this.mineApproachTicks >= 200) {
                abandonCurrentOre(owner);
            }
            return;
        }

        this.mineApproachTicks = 0;
        this.mineNoProgressTicks = 0;
        this.mineApproachBestDistSq = Double.MAX_VALUE;
        this.stuckTicks = 0;
        this.failedTargetsInRow = 0;
        this.getNavigation().stop();
        this.getLookControl().setLookAt(
                this.currentOrePos.getX() + 0.5,
                this.currentOrePos.getY() + 0.5,
                this.currentOrePos.getZ() + 0.5
        );

        if (this.level() instanceof ServerLevel serverLevel) {
            BlockState oreState = serverLevel.getBlockState(this.currentOrePos);
            if (!this.currentOreFilter.matches(oreState)) {
                this.currentOrePos = null;
                this.currentOreStandPos = null;
                this.mineProgress = 0;
                return;
            }
            if (!canHarvestMiningBlock(oreState, held)) {
                this.mineUnreachable.add(this.currentOrePos.immutable());
                warnWeakPickaxe(owner, OreFilter.oreBlockNameRu(oreState));
                clearBreakProgress();
                this.currentOrePos = null;
                this.currentOreStandPos = null;
                return;
            }
            if (!isSafeOreToMine(this.currentOrePos, owner)) {
                this.mineUnreachable.add(this.currentOrePos.immutable());
                clearBreakProgress();
                this.currentOrePos = null;
                this.currentOreStandPos = null;
                return;
            }

            if (this.mineProgress % 5 == 0) {
                this.swing(InteractionHand.MAIN_HAND);
                this.playSound(oreState.getSoundType().getHitSound(), 0.7f, 1.0f);
            }

            this.mineProgress++;
            int stage = Math.min(9, (int) ((this.mineProgress / (float) Math.max(1, this.mineDuration)) * 10.0f));
            serverLevel.destroyBlockProgress(this.getId(), this.currentOrePos, stage);

            if (this.mineProgress >= this.mineDuration) {
                BlockPos brokenPos = this.currentOrePos;
                serverLevel.destroyBlockProgress(this.getId(), brokenPos, -1);

                List<ItemStack> drops = Block.getDrops(
                        oreState,
                        serverLevel,
                        brokenPos,
                        serverLevel.getBlockEntity(brokenPos),
                        this,
                        held
                );
                if (!serverLevel.destroyBlock(brokenPos, false, this)) {
                    this.mineUnreachable.add(brokenPos.immutable());
                    this.currentOrePos = null;
                    this.currentOreStandPos = null;
                    this.mineProgress = 0;
                    return;
                }

                boolean inventoryFull = false;
                for (ItemStack drop : drops) {
                    if (drop.isEmpty()) continue;
                    this.taskCollectedItems.add(drop.getItem());
                    ItemStack remainder = this.inventory.addItem(drop);
                    if (!remainder.isEmpty()) {
                        this.spawnAtLocation(remainder);
                        inventoryFull = true;
                    }
                }
                syncSafeFoodCount();

                this.oresCollected++;
                this.oresMinedTotal++;

                Block brokenBlock = oreState.getBlock();
                boolean valuable = brokenBlock == Blocks.DIAMOND_ORE
                        || brokenBlock == Blocks.DEEPSLATE_DIAMOND_ORE
                        || brokenBlock == Blocks.EMERALD_ORE
                        || brokenBlock == Blocks.DEEPSLATE_EMERALD_ORE;
                if (valuable && this.mineValuableWarnCooldown <= 0) {
                    adjustMood(4);
                    chat(owner, GregSpeech.mineFoundValuable(OreFilter.oreBlockNameRu(oreState)));
                    this.mineValuableWarnCooldown = 260;
                }

                // Слом блока открывает новые обзоры и позиции стояния — разблокируем соседей (-2..+2)
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dy = -2; dy <= 2; dy++) {
                        for (int dz = -2; dz <= 2; dz++) {
                            this.mineUnreachable.remove(brokenPos.offset(dx, dy, dz));
                        }
                    }
                }

                // Подхватываем только ОТКРЫТЫХ соседей той же жилы в радиусе 1 (3x3x3)
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (dx == 0 && dy == 0 && dz == 0) continue;
                            BlockPos n = brokenPos.offset(dx, dy, dz);
                            if (this.mineUnreachable.contains(n)) continue;
                            BlockState ns = serverLevel.getBlockState(n);
                            if (this.currentOreFilter.matches(ns) && isExposedOre(n) && !this.veinQueue.contains(n)) {
                                this.veinQueue.addLast(n.immutable());
                            }
                        }
                    }
                }

                String toolNameBefore = this.getMainHandItem().getHoverName().getString();
                boolean toolBroke = damageMainHandTool(1, owner, true);

                this.currentOrePos = null;
                this.currentOreStandPos = null;
                this.mineProgress = 0;
                this.mineDuration = 0;
                this.mineApproachTicks = 0;
                this.mineNoProgressTicks = 0;
                this.mineApproachBestDistSq = Double.MAX_VALUE;
                resetNavigationState();
                this.searchCooldown = 0;

                if (this.oresCollected >= this.oreTargetAmount) {
                    if (toolBroke) chat(owner, GregSpeech.toolBroken(toolNameBefore));
                    finishMining(owner, GregSpeech.mineDone(this.oresCollected));
                } else if (inventoryFull) {
                    if (toolBroke) chat(owner, GregSpeech.toolBroken(toolNameBefore));
                    onMineInventoryFull(owner);
                } else if (this.currentOreFilter.requiresPickaxe()
                        && !(this.getMainHandItem().getItem() instanceof PickaxeItem)
                        && !ensurePickaxeEquipped()) {
                    finishMining(owner, this.oresCollected > 0
                            ? GregSpeech.minePickaxeBrokenPartial(this.oresCollected)
                            : GregSpeech.toolBroken(toolNameBefore));
                } else if (toolBroke) {
                    chat(owner, GregSpeech.toolBroken(toolNameBefore));
                }
            }
        }
    }

    private void warnWeakPickaxe(Player owner, String oreNameRu) {
        if (this.mineWeakWarnCooldown <= 0) {
            chat(owner, GregSpeech.minePickaxeTooWeak(oreNameRu));
            this.mineWeakWarnCooldown = 300;
        }
    }

    private boolean isOpenForOre(BlockPos adj) {
        BlockState st = this.level().getBlockState(adj);
        return !st.isSolid() || st.getCollisionShape(this.level(), adj).isEmpty();
    }

    private boolean isExposedOre(BlockPos orePos) {
        for (Direction dir : Direction.values()) {
            if (isOpenForOre(orePos.relative(dir))) {
                return true;
            }
        }
        return false;
    }

    private boolean hasSafeFloorUnder(BlockPos orePos) {
        BlockPos under = orePos.below();
        if (this.level().getFluidState(under).is(FluidTags.LAVA)) {
            return false;
        }
        return this.level().getBlockState(under).isSolid();
    }

    private boolean canHarvestMiningBlock(BlockState st, ItemStack held) {
        return !st.requiresCorrectToolForDrops() || held.isCorrectToolForDrops(st);
    }

    private boolean isSafePlainBlockToMine(BlockPos pos, Player owner) {
        BlockState st = this.level().getBlockState(pos);
        if (isProtectedBuildBlock(pos, st) || isInsideBuildArea(pos)) {
            return false;
        }
        if (this.homePos != null && pos.distSqr(this.homePos) <= 144.0
                && Math.abs(pos.getY() - this.homePos.getY()) <= 10) {
            return false;
        }
        if (hasValidBuildZone()) {
            int minX = Math.min(this.zonePos1.getX(), this.zonePos2.getX());
            int maxX = Math.max(this.zonePos1.getX(), this.zonePos2.getX());
            int minY = Math.min(this.zonePos1.getY(), this.zonePos2.getY()) - 2;
            int maxY = Math.max(this.zonePos1.getY(), this.zonePos2.getY()) + 8;
            int minZ = Math.min(this.zonePos1.getZ(), this.zonePos2.getZ());
            int maxZ = Math.max(this.zonePos1.getZ(), this.zonePos2.getZ());
            if (pos.getX() >= minX && pos.getX() <= maxX
                    && pos.getY() >= minY && pos.getY() <= maxY
                    && pos.getZ() >= minZ && pos.getZ() <= maxZ) {
                return false;
            }
        }
        if (owner != null && (pos.equals(owner.blockPosition().below()) || pos.equals(owner.blockPosition()))) {
            return false;
        }
        BlockPos above = pos.above();
        BlockState aboveSt = this.level().getBlockState(above);
        if (this.level().getBlockEntity(above) != null || !this.level().getFluidState(above).isEmpty()) {
            return false;
        }
        return !aboveSt.is(BlockTags.BEDS)
                && !aboveSt.is(BlockTags.DOORS)
                && !aboveSt.is(BlockTags.FENCES)
                && !(aboveSt.getBlock() instanceof CropBlock)
                && !aboveSt.is(Blocks.FARMLAND)
                && !aboveSt.is(Blocks.TORCH)
                && !aboveSt.is(Blocks.SOUL_TORCH);
    }

    private boolean isSafeOreToMine(BlockPos orePos, Player owner) {
        if (this.currentOreFilter.isPlainBlock() && !isSafePlainBlockToMine(orePos, owner)) {
            return false;
        }
        for (Direction dir : Direction.values()) {
            if (this.level().getFluidState(orePos.relative(dir)).is(FluidTags.LAVA)) {
                if (this.mineLavaWarnCooldown <= 0 && owner != null) {
                    chat(owner, GregSpeech.mineLavaSkip());
                    this.mineLavaWarnCooldown = 400;
                }
                return false;
            }
        }
        return true;
    }

    private boolean isSafeMiningStandSpot(BlockPos pos) {
        if (!isStandableSpot(pos)) return false;
        if (this.level().getFluidState(pos).is(FluidTags.LAVA)
                || this.level().getFluidState(pos.below()).is(FluidTags.LAVA)) {
            return false;
        }
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos adj = pos.relative(dir);
            if (this.level().getFluidState(adj).is(FluidTags.LAVA)
                    || this.level().getFluidState(adj.below()).is(FluidTags.LAVA)) {
                return false;
            }
        }
        return true;
    }

    private boolean canSeePointForOre(Vec3 eyePos, Vec3 targetPoint, BlockPos orePos) {
        BlockHitResult hit = this.level().clip(new ClipContext(
                eyePos, targetPoint, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
        ));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(orePos);
    }

    private boolean canSeeOreFrom(Vec3 eyePos, BlockPos orePos) {
        Vec3 center = Vec3.atCenterOf(orePos);
        if (canSeePointForOre(eyePos, center, orePos)) {
            return true;
        }
        for (Direction dir : Direction.values()) {
            if (!isOpenForOre(orePos.relative(dir))) {
                continue;
            }
            Vec3 base = center.add(dir.getStepX() * 0.52, dir.getStepY() * 0.52, dir.getStepZ() * 0.52);
            if (canSeePointForOre(eyePos, base, orePos)) {
                return true;
            }
            double o = 0.30;
            if (dir.getAxis() == Direction.Axis.X) {
                if (canSeePointForOre(eyePos, base.add(0, o, o), orePos)
                        || canSeePointForOre(eyePos, base.add(0, o, -o), orePos)
                        || canSeePointForOre(eyePos, base.add(0, -o, o), orePos)
                        || canSeePointForOre(eyePos, base.add(0, -o, -o), orePos)) {
                    return true;
                }
            } else if (dir.getAxis() == Direction.Axis.Y) {
                if (canSeePointForOre(eyePos, base.add(o, 0, o), orePos)
                        || canSeePointForOre(eyePos, base.add(o, 0, -o), orePos)
                        || canSeePointForOre(eyePos, base.add(-o, 0, o), orePos)
                        || canSeePointForOre(eyePos, base.add(-o, 0, -o), orePos)) {
                    return true;
                }
            } else {
                if (canSeePointForOre(eyePos, base.add(o, o, 0), orePos)
                        || canSeePointForOre(eyePos, base.add(o, -o, 0), orePos)
                        || canSeePointForOre(eyePos, base.add(-o, o, 0), orePos)
                        || canSeePointForOre(eyePos, base.add(-o, -o, 0), orePos)) {
                    return true;
                }
            }
        }
        return false;
    }

    private BlockPos getBlockingOreIfAny(Vec3 eyePos, BlockPos targetOre, ItemStack held) {
        Vec3 center = Vec3.atCenterOf(targetOre);
        BlockHitResult centerHit = this.level().clip(new ClipContext(
                eyePos, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
        ));
        if (centerHit.getType() == HitResult.Type.BLOCK && !centerHit.getBlockPos().equals(targetOre)) {
            BlockPos b = centerHit.getBlockPos();
            BlockState state = this.level().getBlockState(b);
            if (this.currentOreFilter.matches(state)
                    && canHarvestMiningBlock(state, held)
                    && isSafeOreToMine(b, null)) {
                return b.immutable();
            }
        }
        for (Direction dir : Direction.values()) {
            if (!isOpenForOre(targetOre.relative(dir))) continue;
            Vec3 face = center.add(dir.getStepX() * 0.48, dir.getStepY() * 0.48, dir.getStepZ() * 0.48);
            BlockHitResult hit = this.level().clip(new ClipContext(
                    eyePos, face, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
            ));
            if (hit.getType() == HitResult.Type.BLOCK && !hit.getBlockPos().equals(targetOre)) {
                BlockPos b = hit.getBlockPos();
                BlockState state = this.level().getBlockState(b);
                if (this.currentOreFilter.matches(state)
                        && canHarvestMiningBlock(state, held)
                        && isSafeOreToMine(b, null)) {
                    return b.immutable();
                }
            }
        }
        return null;
    }

    private boolean isStandSpotPathable(BlockPos stand, BlockPos origin, Map<BlockPos, Boolean> pathCache, int[] pathBudget) {
        if (stand.equals(origin)) return true;
        Boolean cached = pathCache.get(stand);
        if (cached != null) return cached;
        if (pathBudget[0] <= 0) return false;
        pathBudget[0]--;
        Path p = this.getNavigation().createPath(stand, 0);
        boolean ok = (p != null && p.canReach());
        pathCache.put(stand.immutable(), ok);
        return ok;
    }

    private BlockPos findOreStandPos(BlockPos orePos, Map<BlockPos, Boolean> pathCache, int[] pathBudget) {
        BlockPos origin = this.blockPosition();
        double eyeH = this.getEyeHeight();
        Vec3 currentEye = this.getEyePosition();
        if (!origin.equals(orePos.above())
                && currentEye.distanceToSqr(Vec3.atCenterOf(orePos)) <= 20.25
                && canSeeOreFrom(currentEye, orePos)) {
            return origin.immutable();
        }

        List<BlockPos> primaryCandidates = new ArrayList<>();
        BlockPos aboveFallback = null;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                for (int dy = -4; dy <= 3; dy++) {
                    double ex = dx;
                    double ey = dy + eyeH - 0.5;
                    double ez = dz;
                    double eyeDistSq = ex * ex + ey * ey + ez * ez;
                    if (eyeDistSq > 18.5 || eyeDistSq < 0.25) continue;

                    BlockPos stand = orePos.offset(dx, dy, dz);
                    if (stand.equals(orePos)) continue;
                    if (isBlacklisted(stand) || !isSafeMiningStandSpot(stand)) continue;

                    if (stand.equals(orePos.above())) {
                        if (hasSafeFloorUnder(orePos)) {
                            aboveFallback = stand.immutable();
                        }
                        continue;
                    }
                    primaryCandidates.add(stand.immutable());
                }
            }
        }

        primaryCandidates.sort(Comparator.comparingDouble(s -> s.distSqr(origin)));
        int limit = Math.min(12, primaryCandidates.size());
        for (int i = 0; i < limit; i++) {
            BlockPos stand = primaryCandidates.get(i);
            Vec3 standEye = new Vec3(stand.getX() + 0.5, stand.getY() + eyeH, stand.getZ() + 0.5);
            if (!canSeeOreFrom(standEye, orePos)) continue;
            if (isStandSpotPathable(stand, origin, pathCache, pathBudget)) {
                return stand;
            }
        }

        if (aboveFallback != null) {
            Vec3 standEye = new Vec3(aboveFallback.getX() + 0.5, aboveFallback.getY() + eyeH, aboveFallback.getZ() + 0.5);
            if (canSeeOreFrom(standEye, orePos) && isStandSpotPathable(aboveFallback, origin, pathCache, pathBudget)) {
                return aboveFallback;
            }
        }
        return null;
    }

    private OreTarget pickBestVeinOre(Player owner, ItemStack held, Map<BlockPos, Boolean> pathCache, int[] pathBudget) {
        if (this.veinQueue.isEmpty()) return null;

        List<BlockPos> validVein = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        while (!this.veinQueue.isEmpty()) {
            BlockPos queued = this.veinQueue.pollFirst();
            if (!seen.add(queued)) continue;
            if (this.mineUnreachable.contains(queued)) continue;
            BlockState qs = this.level().getBlockState(queued);
            if (!this.currentOreFilter.matches(qs) || !isExposedOre(queued)) continue;
            if (!canHarvestMiningBlock(qs, held)) {
                this.mineUnreachable.add(queued.immutable());
                warnWeakPickaxe(owner, OreFilter.oreBlockNameRu(qs));
                continue;
            }
            if (!isSafeOreToMine(queued, owner)) {
                this.mineUnreachable.add(queued.immutable());
                continue;
            }
            validVein.add(queued.immutable());
        }
        if (validVein.isEmpty()) return null;

        BlockPos origin = this.blockPosition();
        Vec3 eyePos = this.getEyePosition();

        // 1. Сначала берём блок жилы, который уже прямо в пределах руки и виден
        BlockPos bestNow = null;
        double bestNowDistSq = Double.MAX_VALUE;
        for (BlockPos pos : validVein) {
            if (origin.equals(pos.above()) && !hasSafeFloorUnder(pos)) continue;
            double d = eyePos.distanceToSqr(Vec3.atCenterOf(pos));
            if (d <= 20.25 && d < bestNowDistSq && canSeeOreFrom(eyePos, pos)) {
                bestNowDistSq = d;
                bestNow = pos;
            }
        }
        if (bestNow != null) {
            for (BlockPos pos : validVein) {
                if (!pos.equals(bestNow)) {
                    this.veinQueue.addLast(pos);
                }
            }
            return new OreTarget(bestNow, origin.immutable());
        }

        // 2. Иначе берём ближайший блок жилы с проходимой точкой стояния (не баня остальные навсегда)
        validVein.sort(Comparator.comparingDouble(p -> p.distSqr(origin)));
        for (BlockPos pos : validVein) {
            BlockPos stand = findOreStandPos(pos, pathCache, pathBudget);
            if (stand != null) {
                for (BlockPos other : validVein) {
                    if (!other.equals(pos)) {
                        this.veinQueue.addLast(other);
                    }
                }
                return new OreTarget(pos, stand);
            }
        }
        return null;
    }

    private OreTarget findNearestOre(Player owner, ItemStack held) {
        Map<BlockPos, Boolean> pathCache = new HashMap<>();
        int[] pathBudget = {36};

        // 1. Сначала продолжаем текущую жилу (с умным выбором без преждевременного бана)
        OreTarget veinTarget = pickBestVeinOre(owner, held, pathCache, pathBudget);
        if (veinTarget != null) {
            return veinTarget;
        }

        // 2. Ближний проход вокруг Грега (10, dy -5..+6), затем дальний (24, dy -8..+10)
        OreTarget near = scanOrePass(this.blockPosition(), 10, -5, 6, held, owner, pathCache, pathBudget);
        if (near != null) {
            return near;
        }
        OreTarget far = scanOrePass(this.blockPosition(), 24, -8, 10, held, owner, pathCache, pathBudget);
        if (far != null) {
            return far;
        }

        // 3. Если рядом с игроком в том же измерении есть достижимая руда — проверяем и вокруг него
        if (owner != null && owner.level() == this.level()
                && this.distanceToSqr(owner) <= 2304.0
                && this.blockPosition().distSqr(owner.blockPosition()) > 36.0) {
            OreTarget nearOwner = scanOrePass(owner.blockPosition(), 14, -6, 8, held, owner, pathCache, pathBudget);
            if (nearOwner != null) {
                return nearOwner;
            }
        }

        if (this.currentOreFilter != OreFilter.ANY) {
            if (hasMatchingOreForWeakPick(24, -8, 10, held)) {
                warnWeakPickaxe(owner, this.currentOreFilter.labelRu());
            }
        }
        return null;
    }

    private OreTarget scanOrePass(BlockPos scanCenter, int radius, int minDy, int maxDy, ItemStack held, Player owner,
                                  Map<BlockPos, Boolean> pathCache, int[] pathBudget) {
        BlockPos gregOrigin = this.blockPosition();
        Vec3 eyePos = this.getEyePosition();
        BlockPos bestImmediate = null;
        double bestImmediateDistSq = Double.MAX_VALUE;
        List<BlockPos> candidates = new ArrayList<>();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = minDy; dy <= maxDy; dy++) {
                    BlockPos pos = scanCenter.offset(dx, dy, dz);
                    if (this.mineUnreachable.contains(pos)) continue;
                    BlockState state = this.level().getBlockState(pos);
                    if (!this.currentOreFilter.matches(state)) continue;
                    if (!isExposedOre(pos)) continue;
                    if (!canHarvestMiningBlock(state, held)) {
                        if (this.currentOreFilter != OreFilter.ANY) {
                            warnWeakPickaxe(owner, OreFilter.oreBlockNameRu(state));
                        }
                        continue;
                    }
                    if (!isSafeOreToMine(pos, owner)) {
                        this.mineUnreachable.add(pos.immutable());
                        continue;
                    }

                    BlockPos immPos = pos.immutable();
                    double eyeD = eyePos.distanceToSqr(Vec3.atCenterOf(immPos));
                    if (eyeD <= 20.25 && eyeD < bestImmediateDistSq
                            && !gregOrigin.equals(immPos.above())
                            && canSeeOreFrom(eyePos, immPos)) {
                        bestImmediateDistSq = eyeD;
                        bestImmediate = immPos;
                    }
                    candidates.add(immPos);
                }
            }
        }

        if (bestImmediate != null) {
            return new OreTarget(bestImmediate, gregOrigin.immutable());
        }

        if (candidates.isEmpty()) {
            return null;
        }
        candidates.sort(Comparator.comparingDouble(p -> p.distSqr(gregOrigin)));
        int limit = Math.min(40, candidates.size());
        for (int i = 0; i < limit; i++) {
            BlockPos pos = candidates.get(i);
            BlockPos stand = findOreStandPos(pos, pathCache, pathBudget);
            if (stand != null) {
                return new OreTarget(pos, stand);
            }
        }
        return null;
    }

    private boolean hasMatchingOreForWeakPick(int radius, int minDy, int maxDy, ItemStack held) {
        BlockPos origin = this.blockPosition();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = minDy; dy <= maxDy; dy++) {
                    BlockPos pos = origin.offset(dx, dy, dz);
                    BlockState state = this.level().getBlockState(pos);
                    if (this.currentOreFilter.matches(state) && isExposedOre(pos) && !canHarvestMiningBlock(state, held)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // =========================================================================
    // АВТО-ФАКЕЛЫ (ТОЛЬКО ИЗ РЮКЗАКА / ЛЕВОЙ РУКИ ГРЕГА)
    // =========================================================================

    // =========================================================================
    // ЖЕЗЛ ГРЕГА: УПРАВЛЕНИЕ, ПРИВЯЗКА ПЕЧИ И ЗОНЫ, ПЛАВКА И МИНИ-СТРОИТЕЛЬ
    // =========================================================================

    public static ItemStack createGregWand() {
        return new ItemStack(GregMod.GREG_WAND, 1);
    }

    public static boolean isGregWand(ItemStack stack) {
        return !stack.isEmpty() && stack.is(GregMod.GREG_WAND);
    }

    public boolean hasWandInOwnContainers() {
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            if (isGregWand(this.inventory.getItem(i))) return true;
        }
        for (int i = 0; i < this.equipment.getContainerSize(); i++) {
            if (isGregWand(this.equipment.getItem(i))) return true;
        }
        return false;
    }

    public static boolean playerHasWand(Player player) {
        if (player == null) return false;
        if (isGregWand(player.containerMenu.getCarried())) return true;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (isGregWand(player.getInventory().getItem(i))) return true;
        }
        return false;
    }

    public void ensureWandInBackpack(Player owner) {
        if (hasWandInOwnContainers() || playerHasWand(owner)) {
            return;
        }
        for (int i = this.inventory.getContainerSize() - 1; i >= 0; i--) {
            if (this.inventory.getItem(i).isEmpty()) {
                this.inventory.setItem(i, createGregWand());
                this.inventory.setChanged();
                return;
            }
        }
    }

    public BlockPos getLinkedFurnacePos() {
        return this.linkedFurnacePos;
    }

    public void setLinkedFurnacePos(BlockPos pos) {
        this.linkedFurnacePos = pos == null ? null : pos.immutable();
    }

    public void setHomePosDirect(BlockPos pos, ResourceLocation dim) {
        this.homePos = pos == null ? null : pos.immutable();
        this.homeDimension = dim;
    }

    public BlockPos getZonePos1() { return this.zonePos1; }
    public BlockPos getZonePos2() { return this.zonePos2; }

    public void clearBuildZone() {
        this.zonePos1 = null;
        this.zonePos2 = null;
        this.zoneDimension = null;
    }

    public boolean hasValidBuildZone() {
        return this.zonePos1 != null
                && this.zonePos2 != null
                && (this.zoneDimension == null || this.zoneDimension.equals(this.level().dimension().location()));
    }

    public String getZoneSummaryText() {
        if (this.zonePos1 == null) return "не задана";
        if (this.zonePos2 == null) {
            return "т.1 " + this.zonePos1.getX() + " " + this.zonePos1.getY() + " " + this.zonePos1.getZ();
        }
        int w = Math.abs(this.zonePos2.getX() - this.zonePos1.getX()) + 1;
        int d = Math.abs(this.zonePos2.getZ() - this.zonePos1.getZ()) + 1;
        int y = Math.min(this.zonePos1.getY(), this.zonePos2.getY());
        return w + "×" + d + " (Y=" + y + ")";
    }

    public void markZoneCorner(BlockPos pos, ResourceLocation dim, Player player) {
        if (this.zonePos1 == null || this.zonePos2 != null
                || (this.zoneDimension != null && !this.zoneDimension.equals(dim))) {
            this.zonePos1 = pos.immutable();
            this.zonePos2 = null;
            this.zoneDimension = dim;
            chat(player, GregSpeech.wandPoint1(pos.getX(), pos.getY(), pos.getZ()));
            return;
        }
        int w = Math.abs(pos.getX() - this.zonePos1.getX()) + 1;
        int d = Math.abs(pos.getZ() - this.zonePos1.getZ()) + 1;
        if (w > 25 || d > 25) {
            chat(player, GregSpeech.wandZoneTooBig(w, d));
            return;
        }
        this.zonePos2 = pos.immutable();
        int y = Math.min(this.zonePos1.getY(), this.zonePos2.getY());
        chat(player, GregSpeech.wandPoint2(w, d, y));
    }

    private void saveFurnaceAndZone(CompoundTag tag) {
        if (this.linkedFurnacePos != null) {
            tag.putInt("FurnaceX", this.linkedFurnacePos.getX());
            tag.putInt("FurnaceY", this.linkedFurnacePos.getY());
            tag.putInt("FurnaceZ", this.linkedFurnacePos.getZ());
        }
        if (this.zonePos1 != null) {
            tag.putInt("Zone1X", this.zonePos1.getX());
            tag.putInt("Zone1Y", this.zonePos1.getY());
            tag.putInt("Zone1Z", this.zonePos1.getZ());
        }
        if (this.zonePos2 != null) {
            tag.putInt("Zone2X", this.zonePos2.getX());
            tag.putInt("Zone2Y", this.zonePos2.getY());
            tag.putInt("Zone2Z", this.zonePos2.getZ());
        }
        if (this.zoneDimension != null) {
            tag.putString("ZoneDim", this.zoneDimension.toString());
        }
    }

    private void loadFurnaceAndZone(CompoundTag tag) {
        if (tag.contains("FurnaceX") && tag.contains("FurnaceY") && tag.contains("FurnaceZ")) {
            this.linkedFurnacePos = new BlockPos(tag.getInt("FurnaceX"), tag.getInt("FurnaceY"), tag.getInt("FurnaceZ"));
        }
        if (tag.contains("Zone1X") && tag.contains("Zone1Y") && tag.contains("Zone1Z")) {
            this.zonePos1 = new BlockPos(tag.getInt("Zone1X"), tag.getInt("Zone1Y"), tag.getInt("Zone1Z"));
        }
        if (tag.contains("Zone2X") && tag.contains("Zone2Y") && tag.contains("Zone2Z")) {
            this.zonePos2 = new BlockPos(tag.getInt("Zone2X"), tag.getInt("Zone2Y"), tag.getInt("Zone2Z"));
        }
        if (tag.contains("ZoneDim")) {
            this.zoneDimension = ResourceLocation.tryParse(tag.getString("ZoneDim"));
        }
    }

    private void tickWandZoneParticles(Player owner) {
        if (this.tickCount % 15 != 0 || this.zonePos1 == null) return;
        if (!(this.level() instanceof ServerLevel sl)) return;
        if (this.zoneDimension != null && !this.zoneDimension.equals(sl.dimension().location())) return;
        boolean holding = isGregWand(owner.getMainHandItem()) || isGregWand(owner.getOffhandItem());
        if (!holding) return;

        if (this.zonePos2 == null) {
            sl.sendParticles(ParticleTypes.END_ROD,
                    this.zonePos1.getX() + 0.5, this.zonePos1.getY() + 1.2, this.zonePos1.getZ() + 0.5,
                    2, 0.1, 0.2, 0.1, 0.01);
            return;
        }

        int minX = Math.min(this.zonePos1.getX(), this.zonePos2.getX());
        int maxX = Math.max(this.zonePos1.getX(), this.zonePos2.getX());
        int minZ = Math.min(this.zonePos1.getZ(), this.zonePos2.getZ());
        int maxZ = Math.max(this.zonePos1.getZ(), this.zonePos2.getZ());
        double py = Math.min(this.zonePos1.getY(), this.zonePos2.getY()) + 1.15;

        for (int x = minX; x <= maxX; x += Math.max(1, (maxX - minX) / 8)) {
            sl.sendParticles(ParticleTypes.END_ROD, x + 0.5, py, minZ + 0.5, 1, 0, 0, 0, 0);
            sl.sendParticles(ParticleTypes.END_ROD, x + 0.5, py, maxZ + 0.5, 1, 0, 0, 0, 0);
        }
        for (int z = minZ; z <= maxZ; z += Math.max(1, (maxZ - minZ) / 8)) {
            sl.sendParticles(ParticleTypes.END_ROD, minX + 0.5, py, z + 0.5, 1, 0, 0, 0, 0);
            sl.sendParticles(ParticleTypes.END_ROD, maxX + 0.5, py, z + 0.5, 1, 0, 0, 0, 0);
        }
        sl.sendParticles(ParticleTypes.END_ROD, maxX + 0.5, py, maxZ + 0.5, 1, 0, 0, 0, 0);
    }

    private void clearTakeContainerState() {
        this.takeFromFurnaceMode = false;
        this.takeItemQuery = null;
        this.takeRequestedAmount = 0;
        this.takeStops.clear();
        this.takeItemsCollected = 0;
        this.takeSummaryCounts.clear();
        this.takeApproachTicks = 0;
    }

    private void clearSmeltAndBuildState() {
        if (this.level() instanceof ServerLevel sl && this.currentBuildBlock != null) {
            sl.destroyBlockProgress(this.getId(), this.currentBuildBlock, -1);
        }
        this.activeSmeltFurnacePos = null;
        this.smeltItemsDone = 0;
        this.smeltIdleTicks = 0;
        this.smeltWarnedNoFuel = false;
        this.buildMaterialQuery = null;
        this.buildChosenBlock = null;
        this.buildMin = null;
        this.buildMax = null;
        this.currentBuildBlock = null;
        this.buildProgress = 0;
        this.buildDuration = 0;
        this.buildBlocksDone = 0;
        this.buildSkipped.clear();
        this.spotBreakTargets.clear();
        this.activeBuildTask = null;
        this.activeBuildStandPos = null;
        this.buildApproachTicks = 0;
        this.buildStandRetried = false;
    }

    // --- Плавка и готовка в печке (SMELT) ---

    public static String describeFurnaceTypeAccRu(BlockEntity be) {
        if (be instanceof BlastFurnaceBlockEntity) return "плавильню";
        if (be instanceof SmokerBlockEntity) return "коптильню";
        return "печь";
    }

    public static String describeFurnaceTypeNomRu(BlockEntity be) {
        if (be instanceof BlastFurnaceBlockEntity) return "плавильня";
        if (be instanceof SmokerBlockEntity) return "коптильня";
        return "печь";
    }

    private List<BlockPos> findNearbyFurnaces(int radiusFromLinked, int radiusFromSelf) {
        LinkedHashMap<BlockPos, Boolean> unique = new LinkedHashMap<>();
        BlockPos self = this.blockPosition();
        if (this.linkedFurnacePos != null
                && this.level().hasChunkAt(this.linkedFurnacePos)
                && this.level().getBlockEntity(this.linkedFurnacePos) instanceof AbstractFurnaceBlockEntity) {
            unique.put(this.linkedFurnacePos.immutable(), Boolean.TRUE);
            collectFurnacesAround(this.linkedFurnacePos, radiusFromLinked, 4, unique);
        }
        collectFurnacesAround(self, radiusFromSelf, 4, unique);
        return new ArrayList<>(unique.keySet());
    }

    private void collectFurnacesAround(BlockPos origin, int radius, int dyRange, Map<BlockPos, Boolean> out) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -dyRange; dy <= dyRange; dy++) {
                    BlockPos p = origin.offset(dx, dy, dz);
                    if (!this.level().hasChunkAt(p)) continue;
                    if (this.level().getBlockEntity(p) instanceof AbstractFurnaceBlockEntity) {
                        out.putIfAbsent(p.immutable(), Boolean.TRUE);
                    }
                }
            }
        }
    }

    private BlockPos pickBestFurnaceForWork(ServerLevel sl, List<BlockPos> candidates, BlockPos exclude) {
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (BlockPos pos : candidates) {
            if (exclude != null && pos.equals(exclude)) continue;
            if (!sl.hasChunkAt(pos)) continue;
            if (!(sl.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity furnace)) continue;
            RecipeType<? extends AbstractCookingRecipe> recipeType = getRecipeTypeForFurnace(furnace);
            int srcSlot = findSmeltableSlot(sl, recipeType);
            boolean hasInput = !furnace.getItem(0).isEmpty();
            boolean hasOutput = !furnace.getItem(2).isEmpty();
            if (srcSlot == -1 && !hasInput && !hasOutput) continue;

            double score = Math.sqrt(pos.distSqr(this.blockPosition())) * 0.5;
            if (hasOutput || hasInput) {
                score -= 20.0;
            }
            if (srcSlot != -1) {
                ItemStack st = this.inventory.getItem(srcSlot);
                boolean isFood = st.get(DataComponents.FOOD) != null;
                boolean isRawOre = st.is(Items.RAW_IRON) || st.is(Items.RAW_GOLD) || st.is(Items.RAW_COPPER);
                if (isFood && furnace instanceof SmokerBlockEntity) score -= 50.0;
                else if (isRawOre && furnace instanceof BlastFurnaceBlockEntity) score -= 50.0;
                else if (!(furnace instanceof SmokerBlockEntity) && !(furnace instanceof BlastFurnaceBlockEntity)) score -= 15.0;
            }
            if (this.linkedFurnacePos != null && pos.equals(this.linkedFurnacePos)) {
                score -= 8.0;
            }
            if (score < bestScore) {
                bestScore = score;
                best = pos;
            }
        }
        return best;
    }

    public boolean startSmelting(Player owner) {
        SmeltStartResult res = startSmeltingDetailed(owner);
        chat(owner, res.message());
        return res.started();
    }

    public SmeltStartResult startSmeltingDetailed(Player owner) {
        if (this.isPassenger()) {
            this.stopRiding();
        }
        if (!(this.level() instanceof ServerLevel sl)) {
            return new SmeltStartResult(false, GregSpeech.smeltNoFurnace());
        }
        List<BlockPos> furnaces = findNearbyFurnaces(12, 20);
        if (furnaces.isEmpty()) {
            return new SmeltStartResult(false, GregSpeech.smeltNoFurnace());
        }
        BlockPos targetFurnace = pickBestFurnaceForWork(sl, furnaces, null);
        if (targetFurnace == null) {
            if (findSmeltableSlot(sl, RecipeType.SMELTING) != -1) {
                BlockEntity firstBe = sl.getBlockEntity(furnaces.get(0));
                return new SmeltStartResult(false, GregSpeech.smeltWrongFurnace(describeFurnaceTypeNomRu(firstBe)));
            }
            return new SmeltStartResult(false, GregSpeech.smeltNothing());
        }
        if (sl.getBlockEntity(targetFurnace) instanceof AbstractFurnaceBlockEntity f) {
            BlockState fState = sl.getBlockState(targetFurnace);
            boolean isLit = fState.hasProperty(AbstractFurnaceBlock.LIT) && fState.getValue(AbstractFurnaceBlock.LIT);
            if (f.getItem(2).isEmpty() && !isLit && f.getItem(1).isEmpty() && findFuelSlot() == -1) {
                return new SmeltStartResult(false, GregSpeech.smeltNoFuel());
            }
        }
        if (this.linkedFurnacePos == null) {
            this.linkedFurnacePos = targetFurnace;
        }
        clearCurrentChopTarget();
        restorePreFishingMainHand();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        clearTakeContainerState();
        resetNavigationState();
        this.awaitingDeliveryChoice = false;
        if (!this.executingQueuedStep) {
            this.taskCollectedItems.clear();
        }
        this.activeSmeltFurnacePos = targetFurnace;
        this.mode = Mode.SMELT;
        this.setTarget(null);
        return new SmeltStartResult(true, GregSpeech.smeltStart());
    }

    private RecipeType<? extends AbstractCookingRecipe> getRecipeTypeForFurnace(AbstractFurnaceBlockEntity furnace) {
        if (furnace instanceof BlastFurnaceBlockEntity) return RecipeType.BLASTING;
        if (furnace instanceof SmokerBlockEntity) return RecipeType.SMOKING;
        return RecipeType.SMELTING;
    }

    private int findSmeltableSlot(ServerLevel sl, RecipeType<? extends AbstractCookingRecipe> recipeType) {
        int fallbackSlot = -1;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (st.isEmpty() || isGregWand(st)) continue;
            // Сначала сырая руда и еда — не тратим уголь на булыжник/песок, если есть что важнее
            boolean canSmelt = sl.getRecipeManager()
                    .getRecipeFor(recipeType, new SingleRecipeInput(st), sl)
                    .isPresent();
            if (!canSmelt) continue;
            boolean isRawOreOrFood = st.is(Items.RAW_IRON) || st.is(Items.RAW_GOLD) || st.is(Items.RAW_COPPER)
                    || st.get(DataComponents.FOOD) != null;
            if (isRawOreOrFood) {
                return i;
            }
            if (fallbackSlot == -1 && !st.is(Items.COBBLESTONE) && !st.is(Items.COBBLED_DEEPSLATE)) {
                fallbackSlot = i;
            }
        }
        return fallbackSlot;
    }

    private int findFuelSlot() {
        int coalSlot = -1;
        int otherFuelSlot = -1;
        int totalCoal = 0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (st.isEmpty() || isGregWand(st)) continue;
            if (st.is(Items.COAL) || st.is(Items.CHARCOAL)) {
                totalCoal += st.getCount();
                if (coalSlot == -1) coalSlot = i;
            } else if (otherFuelSlot == -1 && AbstractFurnaceBlockEntity.isFuel(st)
                    && !st.is(Items.LAVA_BUCKET) && !(st.getItem() instanceof FishingRodItem)) {
                otherFuelSlot = i;
            }
        }
        if (coalSlot != -1 && (totalCoal > 4 || otherFuelSlot == -1)) {
            return coalSlot;
        }
        return otherFuelSlot;
    }

    private void tickSmelt(Player owner) {
        BlockPos furnacePos = this.activeSmeltFurnacePos != null ? this.activeSmeltFurnacePos : this.linkedFurnacePos;
        if (furnacePos == null) {
            chat(owner, GregSpeech.smeltNoFurnace());
            if (!runQueuedTaskIfAny(owner)) {
                this.mode = Mode.FOLLOW;
            }
            return;
        }
        if (!(this.level() instanceof ServerLevel sl)) return;
        BlockEntity be = sl.getBlockEntity(furnacePos);
        if (!(be instanceof AbstractFurnaceBlockEntity furnace)) {
            if (!sl.hasChunkAt(furnacePos)) {
                NavStatus st = navigateTowardTarget(furnacePos, 2, 1.2);
                if (st == NavStatus.BLOCKED) {
                    chat(owner, GregSpeech.smeltBlocked());
                    clearSmeltAndBuildState();
                    if (!runQueuedTaskIfAny(owner)) {
                        this.mode = Mode.FOLLOW;
                    }
                }
                return;
            }
            chat(owner, GregSpeech.smeltNoFurnace());
            if (furnacePos.equals(this.linkedFurnacePos)) {
                this.linkedFurnacePos = null;
            }
            this.activeSmeltFurnacePos = null;
            clearSmeltAndBuildState();
            if (!runQueuedTaskIfAny(owner)) {
                this.mode = Mode.FOLLOW;
            }
            return;
        }

        double distSq = this.distanceToSqr(Vec3.atCenterOf(furnacePos));
        if (distSq > 12.25) {
            NavStatus status = navigateTowardTarget(furnacePos, 2, 1.2);
            if (status == NavStatus.BLOCKED) {
                chat(owner, GregSpeech.smeltBlocked());
                clearSmeltAndBuildState();
                if (!runQueuedTaskIfAny(owner)) {
                    this.mode = Mode.FOLLOW;
                }
            }
            return;
        }

        this.getNavigation().stop();
        this.getLookControl().setLookAt(Vec3.atCenterOf(furnacePos));
        if (this.tickCount % 10 != 0) return;

        RecipeType<? extends AbstractCookingRecipe> recipeType = getRecipeTypeForFurnace(furnace);

        // 1. Забираем готовое из слота 2
        ItemStack out = furnace.getItem(2);
        if (!out.isEmpty()) {
            int countBefore = out.getCount();
            this.taskCollectedItems.add(out.getItem());
            ItemStack rem = this.inventory.addItem(out.copy());
            int taken = countBefore - rem.getCount();
            furnace.setItem(2, rem);
            furnace.setChanged();
            this.inventory.setChanged();
            syncSafeFoodCount();
            this.smeltItemsDone += taken;
            this.smeltIdleTicks = 0;
        }

        // 2. Докладываем сырьё в слот 0
        ItemStack inSlot = furnace.getItem(0);
        if (inSlot.isEmpty()) {
            int srcSlot = findSmeltableSlot(sl, recipeType);
            if (srcSlot != -1) {
                ItemStack src = this.inventory.getItem(srcSlot);
                furnace.setItem(0, src.copy());
                this.inventory.setItem(srcSlot, ItemStack.EMPTY);
                this.inventory.setChanged();
                furnace.setChanged();
                syncSafeFoodCount();
                this.smeltIdleTicks = 0;
            }
        } else if (inSlot.getCount() < inSlot.getMaxStackSize()) {
            for (int i = 0; i < this.inventory.getContainerSize(); i++) {
                ItemStack st = this.inventory.getItem(i);
                if (!st.isEmpty() && !isGregWand(st) && ItemStack.isSameItemSameComponents(st, inSlot)) {
                    int move = Math.min(st.getCount(), inSlot.getMaxStackSize() - inSlot.getCount());
                    inSlot.grow(move);
                    st.shrink(move);
                    furnace.setItem(0, inSlot);
                    furnace.setChanged();
                    this.inventory.setChanged();
                    syncSafeFoodCount();
                    break;
                }
            }
        }

        // 3. Подкидываем топливо в слот 1
        ItemStack fuelSlot = furnace.getItem(1);
        if (!furnace.getItem(0).isEmpty() && (fuelSlot.isEmpty() || fuelSlot.getCount() < 4)) {
            int srcFuel = findFuelSlot();
            if (srcFuel != -1) {
                ItemStack st = this.inventory.getItem(srcFuel);
                if (fuelSlot.isEmpty()) {
                    int move = Math.min(8, st.getCount());
                    furnace.setItem(1, st.split(move));
                    furnace.setChanged();
                    this.inventory.setChanged();
                    this.smeltWarnedNoFuel = false;
                } else if (ItemStack.isSameItemSameComponents(st, fuelSlot) && fuelSlot.getCount() < fuelSlot.getMaxStackSize()) {
                    int move = Math.min(Math.min(8, st.getCount()), fuelSlot.getMaxStackSize() - fuelSlot.getCount());
                    fuelSlot.grow(move);
                    st.shrink(move);
                    furnace.setItem(1, fuelSlot);
                    furnace.setChanged();
                    this.inventory.setChanged();
                    this.smeltWarnedNoFuel = false;
                }
            }
        }

        BlockState fState = sl.getBlockState(furnacePos);
        boolean isLit = fState.hasProperty(AbstractFurnaceBlock.LIT) && fState.getValue(AbstractFurnaceBlock.LIT);
        boolean hasInput = !furnace.getItem(0).isEmpty();
        boolean hasOutput = !furnace.getItem(2).isEmpty();
        boolean moreSmeltable = findSmeltableSlot(sl, recipeType) != -1;

        if (!hasInput && !hasOutput && !moreSmeltable) {
            BlockPos nextFurnace = pickBestFurnaceForWork(sl, findNearbyFurnaces(12, 16), furnacePos);
            if (nextFurnace != null) {
                this.activeSmeltFurnacePos = nextFurnace;
                this.smeltIdleTicks = 0;
                this.smeltWarnedNoFuel = false;
                resetNavigationState();
                return;
            }
            int done = this.smeltItemsDone;
            clearSmeltAndBuildState();
            resetNavigationState();
            if (done > 0) {
                addTrait(RelationshipTrait.RELIABLE, 1);
                finishTaskWithDelivery(owner, GregSpeech.smeltDone(done));
            } else {
                chat(owner, GregSpeech.smeltNothing());
                if (!runQueuedTaskIfAny(owner)) {
                    this.mode = Mode.FOLLOW;
                }
            }
            return;
        }

        if (hasInput && !isLit && furnace.getItem(1).isEmpty() && findFuelSlot() == -1) {
            if (!this.smeltWarnedNoFuel) {
                this.smeltWarnedNoFuel = true;
                chat(owner, GregSpeech.smeltNoFuel());
            }
            clearSmeltAndBuildState();
            if (!runQueuedTaskIfAny(owner)) {
                this.mode = Mode.FOLLOW;
            }
            return;
        }

        this.smeltIdleTicks += 10;
        if (this.smeltIdleTicks >= 3600) {
            int done = this.smeltItemsDone;
            clearSmeltAndBuildState();
            chat(owner, done > 0 ? GregSpeech.smeltDone(done) : GregSpeech.smeltNothing());
            if (!runQueuedTaskIfAny(owner)) {
                this.mode = Mode.FOLLOW;
            }
        }
    }

    // --- Забор вещей из печек и сундуков (TAKE_FROM_CONTAINER) ---

    public TakeContainerStartResult startTakeFromFurnace(Player owner, String rawItemQuery, int requestedAmount) {
        if (this.isPassenger()) {
            this.stopRiding();
        }
        if (!(this.level() instanceof ServerLevel sl)) {
            return new TakeContainerStartResult(false, GregSpeech.smeltNoFurnace());
        }
        String query = rawItemQuery == null ? "" : rawItemQuery.trim();
        String canonicalKey = query.isEmpty() ? null : GregCommandParser.extractGiveItemKey(query);
        boolean strictModifier = !query.isEmpty() && hasEquipModifier(query);

        LinkedHashMap<BlockPos, Boolean> candidates = new LinkedHashMap<>();
        if (owner != null) {
            HitResult hit = owner.pick(6.0, 0.0f, false);
            if (hit.getType() == HitResult.Type.BLOCK) {
                BlockPos looked = ((BlockHitResult) hit).getBlockPos();
                if (sl.hasChunkAt(looked) && sl.getBlockEntity(looked) instanceof AbstractFurnaceBlockEntity) {
                    candidates.put(looked.immutable(), Boolean.TRUE);
                }
            }
        }
        for (BlockPos p : findNearbyFurnaces(12, 20)) {
            candidates.putIfAbsent(p.immutable(), Boolean.TRUE);
        }
        if (candidates.isEmpty()) {
            return new TakeContainerStartResult(false, GregSpeech.smeltNoFurnace());
        }

        List<BlockPos> stops = new ArrayList<>();
        for (BlockPos pos : candidates.keySet()) {
            if (!(sl.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity f)) continue;
            ItemStack out = f.getItem(2);
            if (out.isEmpty()) continue;
            if (query.isEmpty() || matchesEquipQuery(out, query, canonicalKey, strictModifier)) {
                stops.add(pos);
            }
        }
        if (stops.isEmpty()) {
            return new TakeContainerStartResult(false, GregSpeech.takeFurnaceEmpty(query));
        }
        stops.sort(Comparator.comparingDouble(p -> p.distSqr(this.blockPosition())));

        clearCurrentChopTarget();
        restorePreFishingMainHand();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        clearTakeContainerState();
        resetNavigationState();
        this.awaitingDeliveryChoice = false;
        if (!this.executingQueuedStep) {
            this.taskCollectedItems.clear();
        }
        this.takeFromFurnaceMode = true;
        this.takeItemQuery = query.isEmpty() ? null : query;
        this.takeRequestedAmount = requestedAmount > 0 ? requestedAmount : 512;
        this.takeStops.addAll(stops);
        this.mode = Mode.TAKE_FROM_CONTAINER;
        this.setTarget(null);
        return new TakeContainerStartResult(true, GregSpeech.takeFurnaceStart());
    }

    public TakeContainerStartResult startTakeFromChest(Player owner, String rawItemQuery, int requestedAmount) {
        if (this.isPassenger()) {
            this.stopRiding();
        }
        if (!(this.level() instanceof ServerLevel sl)) {
            return new TakeContainerStartResult(false, GregSpeech.chestNotFound());
        }
        String query = rawItemQuery == null ? "" : rawItemQuery.trim();
        String canonicalKey = query.isEmpty() ? null : GregCommandParser.extractGiveItemKey(query);
        boolean strictModifier = !query.isEmpty() && hasEquipModifier(query);

        LinkedHashMap<BlockPos, Boolean> candidates = new LinkedHashMap<>();
        BlockPos lookedChest = null;
        if (owner != null) {
            HitResult hit = owner.pick(6.0, 0.0f, false);
            if (hit.getType() == HitResult.Type.BLOCK) {
                BlockPos looked = ((BlockHitResult) hit).getBlockPos();
                if (sl.hasChunkAt(looked)
                        && !(sl.getBlockEntity(looked) instanceof AbstractFurnaceBlockEntity)
                        && getContainerAt(looked) != null) {
                    lookedChest = looked.immutable();
                    candidates.put(lookedChest, Boolean.TRUE);
                }
            }
        }
        if (query.isEmpty()) {
            if (lookedChest == null && this.linkedChestPos != null && sl.hasChunkAt(this.linkedChestPos)
                    && getContainerAt(this.linkedChestPos) != null) {
                candidates.put(this.linkedChestPos.immutable(), Boolean.TRUE);
            }
        } else {
            for (BlockPos p : this.categoryChests.values()) {
                if (p != null && sl.hasChunkAt(p) && !(sl.getBlockEntity(p) instanceof AbstractFurnaceBlockEntity)
                        && getContainerAt(p) != null) {
                    candidates.putIfAbsent(p.immutable(), Boolean.TRUE);
                }
            }
            if (this.linkedChestPos != null && sl.hasChunkAt(this.linkedChestPos)
                    && !(sl.getBlockEntity(this.linkedChestPos) instanceof AbstractFurnaceBlockEntity)
                    && getContainerAt(this.linkedChestPos) != null) {
                candidates.putIfAbsent(this.linkedChestPos.immutable(), Boolean.TRUE);
            }
        }

        if (candidates.isEmpty()) {
            BlockPos origin = this.blockPosition();
            for (int dx = -16; dx <= 16; dx++) {
                for (int dz = -16; dz <= 16; dz++) {
                    for (int dy = -4; dy <= 4; dy++) {
                        BlockPos p = origin.offset(dx, dy, dz);
                        if (!sl.hasChunkAt(p)) continue;
                        BlockEntity be = sl.getBlockEntity(p);
                        if (be instanceof AbstractFurnaceBlockEntity) continue;
                        if (be instanceof Container) {
                            candidates.putIfAbsent(p.immutable(), Boolean.TRUE);
                        }
                    }
                }
            }
        }

        if (candidates.isEmpty()) {
            return new TakeContainerStartResult(false, GregSpeech.chestNotFound());
        }

        // Deduplicate double chest halves and filter to containers holding matching item
        Set<BlockPos> seen = new HashSet<>();
        List<BlockPos> stops = new ArrayList<>();
        ItemStack firstMatched = ItemStack.EMPTY;
        for (BlockPos pos : candidates.keySet()) {
            if (seen.contains(pos)) continue;
            BlockState st = sl.getBlockState(pos);
            if (st.getBlock() instanceof ChestBlock) {
                Direction connected = ChestBlock.getConnectedDirection(st);
                if (st.hasProperty(ChestBlock.TYPE) && st.getValue(ChestBlock.TYPE) != net.minecraft.world.level.block.state.properties.ChestType.SINGLE) {
                    seen.add(pos.relative(connected).immutable());
                }
            }
            seen.add(pos);
            Container cont = getContainerAt(pos);
            if (cont == null) continue;
            boolean hasMatch = false;
            for (int i = 0; i < cont.getContainerSize(); i++) {
                ItemStack slotSt = cont.getItem(i);
                if (slotSt.isEmpty()) continue;
                if (query.isEmpty() || matchesEquipQuery(slotSt, query, canonicalKey, strictModifier)) {
                    hasMatch = true;
                    if (firstMatched.isEmpty()) firstMatched = slotSt.copy();
                    break;
                }
            }
            if (hasMatch) {
                stops.add(pos);
            }
        }

        if (stops.isEmpty()) {
            return new TakeContainerStartResult(false,
                    query.isEmpty() ? GregSpeech.takeChestEmpty() : GregSpeech.takeChestNotFound(query));
        }
        stops.sort(Comparator.comparingDouble(p -> p.distSqr(this.blockPosition())));

        int resolvedAmount;
        if (requestedAmount > 0) {
            resolvedAmount = requestedAmount;
        } else if (query.isEmpty()) {
            resolvedAmount = 512;
        } else if (!firstMatched.isEmpty() && firstMatched.getMaxStackSize() == 1) {
            resolvedAmount = 1;
        } else {
            resolvedAmount = 64;
        }

        clearCurrentChopTarget();
        restorePreFishingMainHand();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        clearTakeContainerState();
        resetNavigationState();
        this.awaitingDeliveryChoice = false;
        if (!this.executingQueuedStep) {
            this.taskCollectedItems.clear();
        }
        this.takeFromFurnaceMode = false;
        this.takeItemQuery = query.isEmpty() ? null : query;
        this.takeRequestedAmount = resolvedAmount;
        this.takeStops.addAll(stops);
        this.mode = Mode.TAKE_FROM_CONTAINER;
        this.setTarget(null);
        String label = query.isEmpty() ? "вещи" : query;
        return new TakeContainerStartResult(true, GregSpeech.takeChestStart(label));
    }

    private void tickTakeFromContainer(Player owner) {
        if (!(this.level() instanceof ServerLevel sl)) return;
        BlockPos pos = this.takeStops.peekFirst();
        if (pos == null || this.takeItemsCollected >= this.takeRequestedAmount) {
            finishTakeFromContainer(owner, false, false);
            return;
        }
        if (!sl.hasChunkAt(pos)) {
            this.takeStops.pollFirst();
            return;
        }
        Container cont = this.takeFromFurnaceMode
                ? (sl.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity f ? f : null)
                : getContainerAt(pos);
        if (cont == null) {
            this.takeStops.pollFirst();
            resetNavigationState();
            this.takeApproachTicks = 0;
            return;
        }

        double distSq = this.distanceToSqr(Vec3.atCenterOf(pos));
        if (distSq > 12.25) {
            this.takeApproachTicks++;
            if (this.takeApproachTicks >= 140) {
                this.takeStops.pollFirst();
                this.takeApproachTicks = 0;
                resetNavigationState();
                return;
            }
            NavStatus status = navigateTowardTarget(pos, 2, 1.2);
            if (status == NavStatus.BLOCKED) {
                this.takeStops.pollFirst();
                this.takeApproachTicks = 0;
                resetNavigationState();
                if (this.takeStops.isEmpty() && this.takeItemsCollected == 0) {
                    finishTakeFromContainer(owner, true, false);
                }
            }
            return;
        }

        this.getNavigation().stop();
        this.getLookControl().setLookAt(Vec3.atCenterOf(pos));
        this.takeApproachTicks = 0;

        String query = this.takeItemQuery == null ? "" : this.takeItemQuery;
        String canonicalKey = query.isEmpty() ? null : GregCommandParser.extractGiveItemKey(query);
        boolean strictModifier = !query.isEmpty() && hasEquipModifier(query);
        boolean backpackFull = false;

        int startSlot = this.takeFromFurnaceMode ? 2 : 0;
        int endSlot = this.takeFromFurnaceMode ? 3 : cont.getContainerSize();
        for (int i = startSlot; i < endSlot && this.takeItemsCollected < this.takeRequestedAmount; i++) {
            ItemStack st = cont.getItem(i);
            if (st.isEmpty()) continue;
            if (!query.isEmpty() && !matchesEquipQuery(st, query, canonicalKey, strictModifier)) continue;

            int need = this.takeRequestedAmount - this.takeItemsCollected;
            int attempt = Math.min(st.getCount(), need);
            ItemStack copy = st.copy();
            copy.setCount(attempt);
            ItemStack rem = this.inventory.addItem(copy);
            int taken = attempt - rem.getCount();
            if (taken > 0) {
                String name = st.getHoverName().getString();
                this.takeSummaryCounts.merge(name, taken, Integer::sum);
                this.taskCollectedItems.add(st.getItem());
                st.shrink(taken);
                if (st.isEmpty()) {
                    cont.setItem(i, ItemStack.EMPTY);
                } else {
                    cont.setItem(i, st);
                }
                this.takeItemsCollected += taken;
            }
            if (!rem.isEmpty()) {
                backpackFull = true;
                break;
            }
        }
        cont.setChanged();
        this.inventory.setChanged();
        syncSafeFoodCount();
        syncGearScore();
        if (this.takeItemsCollected > 0) {
            this.playSound(SoundEvents.ITEM_PICKUP, 0.7f, 1.0f);
            this.swing(InteractionHand.MAIN_HAND);
        }
        this.takeStops.pollFirst();
        if (backpackFull || this.takeItemsCollected >= this.takeRequestedAmount || this.takeStops.isEmpty()) {
            finishTakeFromContainer(owner, false, backpackFull);
        } else {
            resetNavigationState();
        }
    }

    private void finishTakeFromContainer(Player owner, boolean blocked, boolean backpackFull) {
        boolean fromFurnace = this.takeFromFurnaceMode;
        int total = this.takeItemsCollected;
        String query = this.takeItemQuery;
        StringBuilder summary = new StringBuilder();
        int shown = 0;
        for (var e : this.takeSummaryCounts.entrySet()) {
            if (shown >= 3) {
                summary.append(" и др.");
                break;
            }
            if (shown > 0) summary.append(", ");
            summary.append(e.getKey()).append(" ×").append(e.getValue());
            shown++;
        }
        clearTakeContainerState();
        resetNavigationState();

        String msg;
        if (blocked && total == 0) {
            msg = GregSpeech.takeContainerBlocked();
        } else if (total == 0) {
            msg = fromFurnace
                    ? GregSpeech.takeFurnaceEmpty(query)
                    : (query == null || query.isBlank() ? GregSpeech.takeChestEmpty() : GregSpeech.takeChestNotFound(query));
        } else if (backpackFull) {
            msg = GregSpeech.takeContainerBackpackFull(total);
        } else {
            msg = fromFurnace
                    ? GregSpeech.takeFurnaceDone(summary.toString(), total)
                    : GregSpeech.takeChestDone(summary.toString(), total);
        }
        if (total > 0) {
            announceTaskOrReminder(owner, msg, "Забрал вещи: " + msg);
        } else {
            chat(owner, msg);
        }
        if (!runQueuedTaskIfAny(owner)) {
            this.mode = Mode.FOLLOW;
        }
    }

    // --- Мини-строитель по выделенной зоне (BUILD: FLATTEN, FLOOR, WALLS) ---

    public void startBuilding(Player owner, BuildJob job, int param, boolean preferFence) {
        BuildStartResult res = startBuildingDetailed(owner, job, param, preferFence, null);
        chat(owner, res.message());
    }

    public BuildStartResult startBuildingDetailed(Player owner, BuildJob job, int param, boolean preferFence, String materialQuery) {
        if (this.isPassenger()) {
            this.stopRiding();
        }
        BuildJob resolvedJob = job == null ? BuildJob.FLATTEN : job;
        String cleanMat = (materialQuery == null || materialQuery.isBlank()
                || "SOLID".equalsIgnoreCase(materialQuery) || "FENCE".equalsIgnoreCase(materialQuery))
                ? null
                : materialQuery.trim();

        clearCurrentChopTarget();
        restorePreFishingMainHand();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        clearTakeContainerState();
        resetNavigationState();
        this.awaitingDeliveryChoice = false;
        if (!this.executingQueuedStep) {
            this.taskCollectedItems.clear();
        }
        this.buildJob = resolvedJob;
        this.buildPreferFence = preferFence;
        this.buildMaterialQuery = cleanMat;

        if (resolvedJob == BuildJob.FLOOR || resolvedJob == BuildJob.WALLS) {
            int blockSlot = findBuildingBlockSlot(preferFence, false);
            if (blockSlot == -2) {
                this.buildMaterialQuery = null;
                this.buildChosenBlock = null;
                return new BuildStartResult(false, GregSpeech.buildNoBlocks());
            }
            ItemStack chosen = blockSlot == -1 ? this.equipment.getItem(5) : this.inventory.getItem(blockSlot);
            if (chosen.getItem() instanceof BlockItem bi) {
                this.buildChosenBlock = bi.getBlock();
            }
        }

        if (hasValidBuildZone()) {
            int minX = Math.min(this.zonePos1.getX(), this.zonePos2.getX());
            int maxX = Math.max(this.zonePos1.getX(), this.zonePos2.getX());
            int minZ = Math.min(this.zonePos1.getZ(), this.zonePos2.getZ());
            int maxZ = Math.max(this.zonePos1.getZ(), this.zonePos2.getZ());
            this.buildTargetY = Math.min(this.zonePos1.getY(), this.zonePos2.getY());
            this.buildMin = new BlockPos(minX, this.buildTargetY, minZ);
            this.buildMax = new BlockPos(maxX, this.buildTargetY, maxZ);
        } else {
            BlockPos center = owner != null ? owner.blockPosition() : this.blockPosition();
            int r = (this.buildJob == BuildJob.WALLS || param <= 0) ? 4 : Math.max(2, Math.min(12, param));
            this.buildTargetY = center.getY() - 1;
            this.buildMin = center.offset(-r, 0, -r);
            this.buildMax = center.offset(r, 0, r);
        }

        if (this.buildJob == BuildJob.WALLS) {
            this.buildWallHeight = (param >= 1 && param <= 6) ? param : (preferFence ? 1 : 3);
        } else {
            this.buildWallHeight = 1;
        }

        int w = this.buildMax.getX() - this.buildMin.getX() + 1;
        int d = this.buildMax.getZ() - this.buildMin.getZ() + 1;
        this.mode = Mode.BUILD;
        this.setTarget(null);

        String msg = switch (this.buildJob) {
            case FLATTEN -> GregSpeech.buildStartFlatten(w, d);
            case FLOOR -> GregSpeech.buildStartFloor(w, d);
            case WALLS -> GregSpeech.buildStartWalls(w, d, this.buildWallHeight);
            case SPOT_BREAK -> GregSpeech.breakLookedStart(this.spotBreakTargets.size());
        };
        return new BuildStartResult(true, msg);
    }

    public int startBreakingLookedBlock(Player owner, boolean preferOverhead) {
        if (owner == null) return 0;
        Level lvl = this.level();
        int floorY = Math.min(owner.blockPosition().getY() - 1, this.blockPosition().getY() - 1);
        BlockPos seed = null;
        boolean directHit = false;

        // 1. Рейкаст от глаз игрока на 28 блоков
        HitResult hit = owner.pick(28.0, 0.0f, false);
        if (hit.getType() == HitResult.Type.BLOCK) {
            BlockPos p = ((BlockHitResult) hit).getBlockPos();
            BlockState st = lvl.getBlockState(p);
            if (!st.isAir() && !isProtectedSpotBreakBlock(p, st)) {
                if (!preferOverhead || p.getY() > floorY + 1) {
                    seed = p.immutable();
                    directHit = true;
                }
            }
        }

        // 2. Fallback: ищем зависший/оставленный блок сверху рядом с игроком и Грегом
        if (seed == null) {
            Vec3 eye = owner.getEyePosition();
            Vec3 look = owner.getLookAngle().normalize();
            BlockPos center = owner.blockPosition();
            boolean hasZone = hasValidBuildZone();
            int zMinX = hasZone ? Math.min(this.zonePos1.getX(), this.zonePos2.getX()) : 0;
            int zMaxX = hasZone ? Math.max(this.zonePos1.getX(), this.zonePos2.getX()) : 0;
            int zMinZ = hasZone ? Math.min(this.zonePos1.getZ(), this.zonePos2.getZ()) : 0;
            int zMaxZ = hasZone ? Math.max(this.zonePos1.getZ(), this.zonePos2.getZ()) : 0;

            double bestScore = Double.MAX_VALUE;
            for (int y = floorY + 2; y <= floorY + 12; y++) {
                for (int dx = -16; dx <= 16; dx++) {
                    for (int dz = -16; dz <= 16; dz++) {
                        BlockPos p = new BlockPos(center.getX() + dx, y, center.getZ() + dz);
                        BlockState st = lvl.getBlockState(p);
                        if (st.isAir() || isProtectedSpotBreakBlock(p, st) || st.is(BlockTags.LEAVES)) {
                            continue;
                        }
                        if (st.is(BlockTags.LOGS) && isNaturalTree(collectTreeLogs(p, 16))) {
                            continue;
                        }
                        boolean inPastZone = hasZone
                                && p.getX() >= zMinX && p.getX() <= zMaxX
                                && p.getZ() >= zMinZ && p.getZ() <= zMaxZ;
                        boolean floating = lvl.getBlockState(p.below()).isAir();
                        if (!floating && !inPastZone) {
                            continue;
                        }
                        Vec3 to = Vec3.atCenterOf(p).subtract(eye);
                        double dist = to.length();
                        double dot = dist > 0.1 ? look.dot(to.normalize()) : 1.0;
                        double distGreg = Math.sqrt(this.blockPosition().distSqr(p));
                        // Чем ближе к лучу взгляда, в прошлой зоне и ближе к Грегу — тем меньше score
                        double score = (1.15 - Math.max(-1.0, dot)) * 18.0 + distGreg * 0.5 - (inPastZone ? 6.0 : 0.0);
                        if (score < bestScore) {
                            bestScore = score;
                            seed = p.immutable();
                        }
                    }
                }
            }
        }

        if (seed == null) {
            return 0;
        }

        List<BlockPos> targets = new ArrayList<>();
        if (directHit && !preferOverhead) {
            // При прямом взгляде ломаем строго указанный блок (не сносим стену под фонарём или 24 соседа)
            targets.add(seed);
        } else if (seed.getY() > floorY + 1) {
            // BFS кластер зависших блоков одного типа рядом с seed (до 12 шт.)
            BlockState seedState = lvl.getBlockState(seed);
            Block seedBlock = seedState.getBlock();
            boolean seedIsLog = seedState.is(BlockTags.LOGS);
            boolean seedIsPlank = seedState.is(BlockTags.PLANKS);
            Set<BlockPos> visited = new HashSet<>();
            Queue<BlockPos> queue = new ArrayDeque<>();
            queue.add(seed);
            visited.add(seed);
            while (!queue.isEmpty() && targets.size() < 12) {
                BlockPos cur = queue.poll();
                BlockState st = lvl.getBlockState(cur);
                boolean isSeed = cur.equals(seed);
                if (st.isAir() || (isSeed ? isProtectedSpotBreakBlock(cur, st) : isProtectedBuildBlock(cur, st))
                        || st.is(BlockTags.LEAVES)) {
                    continue;
                }
                if (!isSeed) {
                    boolean sameFamily = st.is(seedBlock)
                            || (seedIsLog && st.is(BlockTags.LOGS))
                            || (seedIsPlank && st.is(BlockTags.PLANKS));
                    if (!sameFamily) {
                        continue;
                    }
                }
                if (st.is(BlockTags.LOGS) && isNaturalTree(collectTreeLogs(cur, 16))) {
                    continue;
                }
                targets.add(cur);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (dx == 0 && dy == 0 && dz == 0) continue;
                            BlockPos n = cur.offset(dx, dy, dz);
                            if (n.getY() <= floorY + 1 || visited.contains(n)) continue;
                            if (Math.abs(n.getX() - seed.getX()) > 4
                                    || Math.abs(n.getY() - seed.getY()) > 4
                                    || Math.abs(n.getZ() - seed.getZ()) > 4) {
                                continue;
                            }
                            visited.add(n);
                            queue.add(n);
                        }
                    }
                }
            }
            targets.sort((a, b) -> Integer.compare(b.getY(), a.getY()));
        } else {
            targets.add(seed);
        }

        if (targets.isEmpty()) {
            return 0;
        }

        clearCurrentChopTarget();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        resetNavigationState();
        this.awaitingDeliveryChoice = false;
        this.taskCollectedItems.clear();
        this.spotBreakTargets.addAll(targets);
        this.buildTargetY = floorY;
        this.buildJob = BuildJob.SPOT_BREAK;
        this.mode = Mode.BUILD;
        this.setTarget(null);
        return this.spotBreakTargets.size();
    }

    public boolean startManualDelivery(Player owner, DeliveryMode target) {
        return startManualDelivery(owner, target, false);
    }

    public boolean startManualDelivery(Player owner, DeliveryMode target, boolean silent) {
        // Оставляем Грегу 1 тип безопасной еды (желательно не сырое мясо/рыбу)
        Item keptFoodItem = null;
        Item fallbackFood = null;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!st.isEmpty() && st.has(DataComponents.FOOD) && !isHarmfulFood(st)) {
                Item item = st.getItem();
                if (fallbackFood == null) {
                    fallbackFood = item;
                }
                boolean isRawMeatOrFish = item == Items.BEEF || item == Items.PORKCHOP || item == Items.MUTTON
                        || item == Items.CHICKEN || item == Items.RABBIT || item == Items.COD || item == Items.SALMON;
                if (!isRawMeatOrFish) {
                    keptFoodItem = item;
                    break;
                }
            }
        }
        if (keptFoodItem == null) {
            keptFoodItem = fallbackFood;
        }

        Set<Item> toUnload = new HashSet<>();
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (st.isEmpty()) continue;
            if (st.isDamageableItem()
                    || st.is(Items.TORCH)
                    || st.is(Items.SOUL_TORCH)
                    || st.is(Items.BONE_MEAL)
                    || isGregWand(st)) {
                continue;
            }
            if (keptFoodItem != null && st.getItem() == keptFoodItem) {
                continue;
            }
            toUnload.add(st.getItem());
        }
        if (toUnload.isEmpty()) {
            return false;
        }

        clearCurrentChopTarget();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        this.awaitingDeliveryChoice = false;
        this.setTarget(null);
        this.taskCollectedItems.clear();
        this.taskCollectedItems.addAll(toUnload);
        startDelivery(owner, target, silent);
        return true;
    }

    public StoreItemStartResult startManualDeliveryItem(Player owner, DeliveryMode target, String rawItemQuery) {
        return startManualDeliveryItem(owner, target, rawItemQuery, false);
    }

    public StoreItemStartResult startManualDeliveryItem(Player owner, DeliveryMode target, String rawItemQuery, boolean silent) {
        String query = rawItemQuery == null ? "" : rawItemQuery.trim();
        if (query.isEmpty()) {
            boolean ok = startManualDelivery(owner, target, silent);
            return new StoreItemStartResult(ok, ok, "вещи");
        }

        String canonicalKey = GregCommandParser.extractGiveItemKey(query);
        boolean strictModifier = hasEquipModifier(query);
        Set<Item> toUnload = new HashSet<>();
        String matchedLabel = null;

        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (st.isEmpty() || isGregWand(st)) continue;
            if (!matchesEquipQuery(st, query, canonicalKey, strictModifier)) continue;
            toUnload.add(st.getItem());
            if (matchedLabel == null) {
                matchedLabel = st.getHoverName().getString();
            }
        }

        if (toUnload.isEmpty()) {
            // Если предмет сейчас надет на Греге или в руках — снимаем в рюкзак и тоже несём в сундук
            for (int slot = 0; slot < 6; slot++) {
                ItemStack st = this.equipment.getItem(slot);
                if (st.isEmpty() || isGregWand(st)) continue;
                if (!matchesEquipQuery(st, query, canonicalKey, strictModifier)) continue;
                int freeSlot = findFirstEmptyBackpackSlot();
                if (freeSlot < 0) {
                    return new StoreItemStartResult(false, false, st.getHoverName().getString());
                }
                matchedLabel = st.getHoverName().getString();
                toUnload.add(st.getItem());
                this.inventory.setItem(freeSlot, st.copy());
                this.equipment.setItem(slot, ItemStack.EMPTY);
                this.equipment.setChanged();
                this.inventory.setChanged();
                syncEquipmentToEntity();
                syncSafeFoodCount();
                syncGearScore();
                break;
            }
        }

        if (toUnload.isEmpty()) {
            return new StoreItemStartResult(false, false, query);
        }

        clearCurrentChopTarget();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        this.awaitingDeliveryChoice = false;
        this.setTarget(null);
        this.taskCollectedItems.clear();
        this.taskCollectedItems.addAll(toUnload);
        startDelivery(owner, target, silent);
        return new StoreItemStartResult(true, true, matchedLabel != null ? matchedLabel : query);
    }

    public DropItemResult dropRequestedItem(Player owner, String rawItemQuery, int requestedAmount) {
        String query = rawItemQuery == null ? "" : rawItemQuery.trim();
        if (query.isEmpty()) {
            return new DropItemResult(false, "этот предмет", 0);
        }

        String canonicalKey = GregCommandParser.extractGiveItemKey(query);
        boolean strictModifier = hasEquipModifier(query);
        int limit = requestedAmount > 0 ? requestedAmount : Integer.MAX_VALUE;
        int dropped = 0;
        String lastLabel = query;

        for (int i = 0; i < this.inventory.getContainerSize() && dropped < limit; i++) {
            ItemStack st = this.inventory.getItem(i);
            if (st.isEmpty() || isGregWand(st)) continue;
            if (!matchesEquipQuery(st, query, canonicalKey, strictModifier)) continue;
            int take = Math.min(st.getCount(), limit - dropped);
            ItemStack toDrop = st.split(take);
            lastLabel = toDrop.getHoverName().getString();
            dropItemInFront(toDrop);
            dropped += take;
        }

        if (dropped == 0) {
            for (int slot = 0; slot < 6 && dropped < limit; slot++) {
                ItemStack st = this.equipment.getItem(slot);
                if (st.isEmpty() || isGregWand(st)) continue;
                if (!matchesEquipQuery(st, query, canonicalKey, strictModifier)) continue;
                int take = Math.min(st.getCount(), limit - dropped);
                ItemStack toDrop = st.split(take);
                lastLabel = toDrop.getHoverName().getString();
                if (st.isEmpty()) {
                    this.equipment.setItem(slot, ItemStack.EMPTY);
                }
                this.equipment.setChanged();
                dropItemInFront(toDrop);
                dropped += take;
            }
        }

        if (dropped > 0) {
            this.inventory.setChanged();
            syncEquipmentToEntity();
            syncSafeFoodCount();
            syncGearScore();
            return new DropItemResult(true, lastLabel, dropped);
        }
        return new DropItemResult(false, query, 0);
    }

    private void dropItemInFront(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        ItemEntity drop = this.spawnAtLocation(stack, 0.4f);
        if (drop != null) {
            Vec3 look = this.getLookAngle();
            drop.setDeltaMovement(look.x * 0.25, 0.22, look.z * 0.25);
            drop.setPickUpDelay(40);
        }
    }

    private boolean isProtectedBuildBlock(BlockPos pos, BlockState st) {
        if (st.getDestroySpeed(this.level(), pos) < 0.0f) return true;
        if (this.level().getBlockEntity(pos) != null) return true;
        if (!this.level().getFluidState(pos).isEmpty()) return true;
        return st.is(BlockTags.BEDS)
                || st.is(BlockTags.DOORS)
                || st.is(BlockTags.TRAPDOORS)
                || st.is(Blocks.SPAWNER)
                || st.is(Blocks.OBSIDIAN)
                || st.is(Blocks.CRYING_OBSIDIAN);
    }

    private boolean isProtectedSpotBreakBlock(BlockPos pos, BlockState st) {
        if (st.getDestroySpeed(this.level(), pos) < 0.0f) return true;
        if (!this.level().getFluidState(pos).isEmpty()) return true;
        BlockEntity be = this.level().getBlockEntity(pos);
        if (be instanceof Container) return true;
        return st.is(BlockTags.BEDS)
                || st.is(BlockTags.DOORS)
                || st.is(BlockTags.TRAPDOORS)
                || st.is(Blocks.SPAWNER)
                || st.is(Blocks.OBSIDIAN)
                || st.is(Blocks.CRYING_OBSIDIAN)
                || st.is(Blocks.END_PORTAL_FRAME)
                || st.is(Blocks.BEACON)
                || st.is(Blocks.ENDER_CHEST);
    }

    private boolean isDirtLikeBlock(Block b) {
        return b == Blocks.DIRT || b == Blocks.GRASS_BLOCK || b == Blocks.COARSE_DIRT
                || b == Blocks.ROOTED_DIRT || b == Blocks.PODZOL || b == Blocks.MYCELIUM;
    }

    private boolean isReplaceableFloorTerrain(BlockState st) {
        Block b = st.getBlock();
        return isDirtLikeBlock(b)
                || b == Blocks.SAND || b == Blocks.RED_SAND || b == Blocks.GRAVEL
                || b == Blocks.CLAY || b == Blocks.MUD || b == Blocks.STONE
                || b == Blocks.COBBLESTONE || b == Blocks.DEEPSLATE
                || b == Blocks.COBBLED_DEEPSLATE || b == Blocks.TUFF
                || b == Blocks.SNOW_BLOCK;
    }

    private boolean matchesBuildMaterial(ItemStack st, String materialQuery) {
        if (materialQuery == null || materialQuery.isBlank()) return true;
        if (GregItemCatalog.matchesQuery(st, materialQuery)) return true;
        String q = materialQuery.toLowerCase(java.util.Locale.ROOT).replace('ё', 'е').trim();
        Block b = (st.getItem() instanceof BlockItem bi) ? bi.getBlock() : null;
        if (b == null) return false;
        BlockState def = b.defaultBlockState();
        if (q.contains("доск") || q.contains("plank")) return st.is(ItemTags.PLANKS);
        if (q.contains("брев") || q.contains("дерев") || q.contains("log")) return st.is(ItemTags.LOGS) || st.is(ItemTags.PLANKS);
        if (q.contains("булыж") || q.contains("cobble")) return b == Blocks.COBBLESTONE || b == Blocks.COBBLED_DEEPSLATE;
        if (q.contains("кирпич") || q.contains("brick")) return b == Blocks.BRICKS || b == Blocks.STONE_BRICKS || b == Blocks.DEEPSLATE_BRICKS || b == Blocks.NETHER_BRICKS;
        if (q.contains("кам") || q.contains("stone")) return b == Blocks.STONE || b == Blocks.COBBLESTONE || b == Blocks.STONE_BRICKS || b == Blocks.SMOOTH_STONE;
        if (q.contains("стекл") || q.contains("glass")) return b == Blocks.GLASS || def.is(Blocks.GLASS);
        if (q.contains("земл") || q.contains("гряз") || q.contains("dirt")) return isDirtLikeBlock(b);
        return false;
    }

    private boolean sameBuildFamily(Block chosen, ItemStack cand) {
        if (!(cand.getItem() instanceof BlockItem bi)) return false;
        Block b = bi.getBlock();
        if (b == chosen) return true;
        BlockState cDef = chosen.defaultBlockState();
        BlockState bDef = b.defaultBlockState();
        if (cDef.is(BlockTags.PLANKS) && bDef.is(BlockTags.PLANKS)) return true;
        if (cDef.is(BlockTags.LOGS) && bDef.is(BlockTags.LOGS)) return true;
        if (cDef.is(BlockTags.FENCES) && bDef.is(BlockTags.FENCES)) return true;
        return false;
    }

    private boolean isSafeBuildingItem(ItemStack st, boolean preferFence, boolean allowGravity) {
        if (st.isEmpty() || isGregWand(st)) return false;
        if (!(st.getItem() instanceof BlockItem bi)) return false;
        Block b = bi.getBlock();
        if (st.has(DataComponents.FOOD) || b == Blocks.TNT || b == Blocks.TORCH || b == Blocks.SOUL_TORCH) {
            return false;
        }
        BlockState def = b.defaultBlockState();
        if (def.is(BlockTags.BEDS) || def.is(BlockTags.DOORS) || def.is(BlockTags.TRAPDOORS)) {
            return false;
        }
        if (preferFence) {
            return def.is(BlockTags.FENCES);
        }
        if (!allowGravity && (b == Blocks.SAND || b == Blocks.RED_SAND || b == Blocks.GRAVEL)) {
            return false;
        }
        return def.isSolid() && !def.hasBlockEntity();
    }

    // Возвращает индекс слота: 0..26 рюкзак, -1 левая рука (offhand), -2 нет подходящего блока
    private int findBuildingBlockSlot(boolean preferFence, boolean allowGravity) {
        boolean explicitMaterial = this.buildMaterialQuery != null && !this.buildMaterialQuery.isBlank();
        boolean isFloorOrWalls = this.buildJob == BuildJob.FLOOR || this.buildJob == BuildJob.WALLS;
        ItemStack off = this.equipment.getItem(5);

        if (explicitMaterial) {
            if (isSafeBuildingItem(off, preferFence, allowGravity) && matchesBuildMaterial(off, this.buildMaterialQuery)) {
                return -1;
            }
            for (int i = 0; i < this.inventory.getContainerSize(); i++) {
                ItemStack st = this.inventory.getItem(i);
                if (isSafeBuildingItem(st, preferFence, allowGravity) && matchesBuildMaterial(st, this.buildMaterialQuery)) {
                    return i;
                }
            }
            return -2;
        }

        if (isFloorOrWalls && this.buildChosenBlock != null) {
            boolean chosenIsDirt = isDirtLikeBlock(this.buildChosenBlock);
            if (isSafeBuildingItem(off, preferFence, allowGravity)
                    && off.getItem() instanceof BlockItem offBi
                    && (offBi.getBlock() == this.buildChosenBlock)) {
                return -1;
            }
            int familySlot = -2;
            for (int i = 0; i < this.inventory.getContainerSize(); i++) {
                ItemStack st = this.inventory.getItem(i);
                if (!isSafeBuildingItem(st, preferFence, allowGravity)) continue;
                Block b = ((BlockItem) st.getItem()).getBlock();
                if (b == this.buildChosenBlock) {
                    return i;
                }
                if (familySlot == -2 && (chosenIsDirt ? isDirtLikeBlock(b) : sameBuildFamily(this.buildChosenBlock, st))) {
                    familySlot = i;
                }
            }
            if (familySlot != -2) return familySlot;
            if (isSafeBuildingItem(off, preferFence, allowGravity) && sameBuildFamily(this.buildChosenBlock, off)) {
                return -1;
            }
            return -2;
        }

        if (isFloorOrWalls && !preferFence) {
            int nonDirtOff = (isSafeBuildingItem(off, false, allowGravity)
                    && !isDirtLikeBlock(((BlockItem) off.getItem()).getBlock())) ? -1 : -2;
            int nonDirtInv = -2;
            int dirtFallback = -2;
            for (int i = 0; i < this.inventory.getContainerSize(); i++) {
                ItemStack st = this.inventory.getItem(i);
                if (!isSafeBuildingItem(st, false, allowGravity)) continue;
                Block b = ((BlockItem) st.getItem()).getBlock();
                if (!isDirtLikeBlock(b)) {
                    if (nonDirtInv == -2) {
                        nonDirtInv = i;
                    }
                    if (st.is(ItemTags.PLANKS) || b == Blocks.COBBLESTONE || b == Blocks.STONE_BRICKS
                            || b == Blocks.BRICKS || b == Blocks.STONE || st.is(ItemTags.LOGS)) {
                        return i;
                    }
                } else if (dirtFallback == -2) {
                    dirtFallback = i;
                }
            }
            if (nonDirtInv != -2) return nonDirtInv;
            if (nonDirtOff != -2) return nonDirtOff;
            if (isSafeBuildingItem(off, false, allowGravity)) return -1;
            return dirtFallback;
        }

        if (isSafeBuildingItem(off, preferFence, allowGravity)) {
            return -1;
        }
        int fallback = -2;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!isSafeBuildingItem(st, preferFence, allowGravity)) continue;
            if (preferFence) return i;
            if (this.buildJob == BuildJob.FLATTEN
                    && (st.is(Items.DIRT) || st.is(Items.COBBLESTONE) || st.is(Items.COBBLED_DEEPSLATE))) {
                return i;
            }
            if (fallback == -2) fallback = i;
        }
        return fallback;
    }

    void ensureBestToolForBlock(BlockState st) {
        ItemStack cur = this.getMainHandItem();
        float curSpeed = cur.isEmpty() ? 1.0f : cur.getDestroySpeed(st);
        int bestSlot = -1;
        float bestSpeed = curSpeed;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack cand = this.inventory.getItem(i);
            if (cand.isEmpty() || isGregWand(cand)) continue;
            if (!(cand.getItem() instanceof PickaxeItem || cand.getItem() instanceof ShovelItem || cand.getItem() instanceof AxeItem)) {
                continue;
            }
            float sp = cand.getDestroySpeed(st);
            if (sp > bestSpeed + 0.1f) {
                bestSpeed = sp;
                bestSlot = i;
            }
        }
        if (bestSlot != -1) {
            ItemStack prev = this.equipment.getItem(4).copy();
            ItemStack chosen = this.inventory.getItem(bestSlot).copy();
            this.inventory.setItem(bestSlot, prev);
            this.inventory.setChanged();
            this.equipment.setItem(4, chosen);
            syncSafeFoodCount();
            syncGearScore();
        }
    }

    private record BuildTask(BlockPos pos, boolean isBreak) {}

    private boolean isBuildTaskStillValid(BuildTask task) {
        if (task == null || this.buildSkipped.contains(task.pos())) {
            return false;
        }
        Level lvl = this.level();
        BlockPos pos = task.pos();
        BlockState st = lvl.getBlockState(pos);
        if (task.isBreak()) {
            boolean prot = (this.buildJob == BuildJob.SPOT_BREAK)
                    ? isProtectedSpotBreakBlock(pos, st)
                    : isProtectedBuildBlock(pos, st);
            return !st.isAir() && !prot;
        }
        if (!lvl.getFluidState(pos).isEmpty()) {
            return false;
        }
        return st.isAir() || st.canBeReplaced() || (this.buildJob == BuildJob.FLOOR && !st.isSolid());
    }

    private boolean isInsideBuildArea(BlockPos pos) {
        return this.buildMin != null && this.buildMax != null
                && pos.getX() >= this.buildMin.getX() && pos.getX() <= this.buildMax.getX()
                && pos.getZ() >= this.buildMin.getZ() && pos.getZ() <= this.buildMax.getZ();
    }

    private BlockPos findBuildStandPos(BlockPos targetPos, boolean isBreak) {
        return findBuildStandPos(targetPos, isBreak, null);
    }

    private BlockPos findBuildStandPos(BlockPos targetPos, boolean isBreak, BlockPos excludePos) {
        BlockPos gregPos = this.blockPosition();
        boolean gregInside = isInsideBuildArea(gregPos);
        int baseFloorY = Math.min(this.buildTargetY, gregPos.getY() - 1);
        int minSearchY = Math.max(this.level().getMinBuildHeight(), baseFloorY - 1);
        int maxSearchY = Math.max(this.buildTargetY + 2, gregPos.getY() + 1);

        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (int maxRadius = 2; maxRadius <= 4 && best == null; maxRadius++) {
            double maxHoriz = (maxRadius == 2) ? 2.3 : (maxRadius == 3 ? 3.2 : 3.9);
            for (int dx = -maxRadius; dx <= maxRadius; dx++) {
                for (int dz = -maxRadius; dz <= maxRadius; dz++) {
                    if (dx == 0 && dz == 0 && !isBreak) {
                        continue;
                    }
                    for (int y = minSearchY; y <= maxSearchY; y++) {
                        BlockPos cand = new BlockPos(targetPos.getX() + dx, y, targetPos.getZ() + dz);
                        if (excludePos != null && cand.equals(excludePos)) {
                            continue;
                        }
                        if (!isBreak) {
                            if (cand.equals(targetPos) || cand.above().equals(targetPos)) {
                                continue;
                            }
                            if (targetPos.getY() <= cand.getY() && cand.equals(targetPos.above())) {
                                continue;
                            }
                        } else if (dx == 0 && dz == 0 && targetPos.getY() < cand.getY() + 2) {
                            continue;
                        }
                        if (!isStandableSpot(cand)) {
                            continue;
                        }
                        double dHorizTarget = Math.sqrt(dx * dx + dz * dz);
                        double dYTarget = Math.abs((targetPos.getY() + 0.5) - (cand.getY() + this.getEyeHeight()));
                        if (dHorizTarget > maxHoriz) continue;
                        if (isBreak && dYTarget > 10.5) continue;
                        if (!isBreak && dYTarget > 6.5) continue;

                        double distFromGreg = Math.sqrt(cand.distSqr(gregPos));
                        double insideBonus = (gregInside && isInsideBuildArea(cand)) ? -3.0 : 0.0;
                        double score = distFromGreg + dHorizTarget * 1.2 + dYTarget * 0.25 + insideBonus;
                        if (score < bestScore) {
                            bestScore = score;
                            best = cand;
                        }
                    }
                }
            }
        }
        if (best != null) {
            return best;
        }
        return new BlockPos(targetPos.getX(), this.buildTargetY + 1, targetPos.getZ());
    }

    private BuildTask findNextBuildTask() {
        Level lvl = this.level();
        if (this.buildJob == BuildJob.SPOT_BREAK) {
            for (BlockPos p : this.spotBreakTargets) {
                if (this.buildSkipped.contains(p)) continue;
                BlockState st = lvl.getBlockState(p);
                if (st.isAir() || isProtectedSpotBreakBlock(p, st)) continue;
                return new BuildTask(p, true);
            }
            return null;
        }
        if (this.buildMin == null || this.buildMax == null) return null;
        int minX = this.buildMin.getX();
        int maxX = this.buildMax.getX();
        int minZ = this.buildMin.getZ();
        int maxZ = this.buildMax.getZ();
        BlockPos origin = this.blockPosition();

        if (this.buildJob == BuildJob.FLATTEN) {
            // 1. Сначала счищаем блоки выше пола (сверху вниз, до +10)
            BuildTask bestBreak = null;
            int bestY = -9999;
            double bestDistSq = Double.MAX_VALUE;
            for (int y = this.buildTargetY + 10; y >= this.buildTargetY + 1; y--) {
                for (int x = minX; x <= maxX; x++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        BlockPos p = new BlockPos(x, y, z);
                        if (this.buildSkipped.contains(p)) continue;
                        BlockState st = lvl.getBlockState(p);
                        if (st.isAir() || isProtectedBuildBlock(p, st)) continue;
                        double d = p.distSqr(origin);
                        if (y > bestY || (y == bestY && d < bestDistSq)) {
                            bestY = y;
                            bestDistSq = d;
                            bestBreak = new BuildTask(p, true);
                        }
                    }
                }
                if (bestBreak != null) return bestBreak;
            }
            // 2. Потом засыпаем дыры на уровне пола
            BuildTask bestFill = null;
            bestDistSq = Double.MAX_VALUE;
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos p = new BlockPos(x, this.buildTargetY, z);
                    if (this.buildSkipped.contains(p)) continue;
                    BlockState st = lvl.getBlockState(p);
                    if ((st.isAir() || st.canBeReplaced()) && lvl.getFluidState(p).isEmpty()) {
                        double d = p.distSqr(origin);
                        if (d < bestDistSq) {
                            bestDistSq = d;
                            bestFill = new BuildTask(p, false);
                        }
                    }
                }
            }
            return bestFill;
        }

        if (this.buildJob == BuildJob.FLOOR) {
            int placeSlot = findBuildingBlockSlot(false, false);
            BuildTask bestPlace = null;
            double bestDistSq = Double.MAX_VALUE;
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos p = new BlockPos(x, this.buildTargetY, z);
                    if (this.buildSkipped.contains(p)) continue;
                    BlockState st = lvl.getBlockState(p);
                    if ((st.isAir() || st.canBeReplaced() || !st.isSolid()) && lvl.getFluidState(p).isEmpty()) {
                        double d = p.distSqr(origin);
                        if (d < bestDistSq) {
                            bestDistSq = d;
                            bestPlace = new BuildTask(p, false);
                        }
                    }
                }
            }
            if (bestPlace != null) return bestPlace;
            if (placeSlot == -2) return null;

            ItemStack nextStack = placeSlot == -1 ? this.equipment.getItem(5) : this.inventory.getItem(placeSlot);
            Block placeBlock = (nextStack.getItem() instanceof BlockItem bi) ? bi.getBlock() : null;
            if (placeBlock == null) return null;

            boolean explicitMat = this.buildMaterialQuery != null && !this.buildMaterialQuery.isBlank();
            BuildTask bestBreak = null;
            bestDistSq = Double.MAX_VALUE;
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos p = new BlockPos(x, this.buildTargetY, z);
                    if (this.buildSkipped.contains(p)) continue;
                    BlockState st = lvl.getBlockState(p);
                    if (st.isAir() || isProtectedBuildBlock(p, st)) continue;
                    if (st.getBlock() == placeBlock) continue;
                    if (explicitMat && matchesBuildMaterial(new ItemStack(st.getBlock()), this.buildMaterialQuery)) continue;
                    if (!isReplaceableFloorTerrain(st) && !(explicitMat && st.isSolid())) continue;
                    double d = p.distSqr(origin);
                    if (d < bestDistSq) {
                        bestDistSq = d;
                        bestBreak = new BuildTask(p, true);
                    }
                }
            }
            return bestBreak;
        }

        // WALLS: по периметру слой за слоем
        for (int y = this.buildTargetY + 1; y <= this.buildTargetY + this.buildWallHeight; y++) {
            BuildTask best = null;
            double bestDistSq = Double.MAX_VALUE;
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (x != minX && x != maxX && z != minZ && z != maxZ) continue;
                    BlockPos p = new BlockPos(x, y, z);
                    if (this.buildSkipped.contains(p)) continue;
                    BlockState st = lvl.getBlockState(p);
                    if ((st.isAir() || st.canBeReplaced()) && lvl.getFluidState(p).isEmpty()) {
                        double d = p.distSqr(origin);
                        if (d < bestDistSq) {
                            bestDistSq = d;
                            best = new BuildTask(p, false);
                        }
                    }
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    private void finishBuilding(Player owner, String message) {
        if (this.buildBlocksDone > 0) {
            addTrait(RelationshipTrait.RELIABLE, 1);
        }
        clearSmeltAndBuildState();
        resetNavigationState();
        announceTaskOrReminder(owner, message, "Стройка завершена: " + message);
        if (!runQueuedTaskIfAny(owner)) {
            this.mode = Mode.FOLLOW;
        }
    }

    private boolean handleBuildApproachTimeout(BlockPos pos, BuildTask task) {
        this.buildApproachTicks++;
        if (this.buildApproachTicks >= 70 && !this.buildStandRetried) {
            this.buildStandRetried = true;
            this.activeBuildStandPos = findBuildStandPos(pos, task.isBreak(), this.activeBuildStandPos);
            resetNavigationState();
            return false;
        }
        if (this.buildApproachTicks >= 160) {
            this.buildSkipped.add(pos.immutable());
            this.activeBuildTask = null;
            this.activeBuildStandPos = null;
            this.buildApproachTicks = 0;
            this.buildStandRetried = false;
            resetNavigationState();
            return true;
        }
        return false;
    }

    private void tickBuild(Player owner) {
        // Фиксируем текущую задачу, чтобы не метаться между блоками при движении
        if (!isBuildTaskStillValid(this.activeBuildTask)) {
            this.activeBuildTask = findNextBuildTask();
            this.activeBuildStandPos = null;
            this.currentBuildBlock = null;
            this.buildProgress = 0;
            this.buildApproachTicks = 0;
            this.buildStandRetried = false;
            if (this.activeBuildTask == null) {
                finishBuilding(owner, GregSpeech.buildDone(this.buildBlocksDone));
                return;
            }
            this.activeBuildStandPos = findBuildStandPos(this.activeBuildTask.pos(), this.activeBuildTask.isBreak());
            resetNavigationState();
        }

        BuildTask task = this.activeBuildTask;
        BlockPos pos = task.pos();
        double dx = (pos.getX() + 0.5) - this.getX();
        double dz = (pos.getZ() + 0.5) - this.getZ();
        double dy = Math.abs((pos.getY() + 0.5) - this.getEyeY());
        boolean inReach = task.isBreak()
                ? (dx * dx + dz * dz) <= 16.0 && dy <= 10.5
                : (dx * dx + dz * dz) <= 16.0 && dy <= 6.5;

        if (!inReach) {
            if (handleBuildApproachTimeout(pos, task)) {
                return;
            }
            if (this.activeBuildStandPos == null || !isStandableSpot(this.activeBuildStandPos)) {
                this.activeBuildStandPos = findBuildStandPos(pos, task.isBreak());
            }
            if (this.distanceToSqr(Vec3.atCenterOf(this.activeBuildStandPos)) <= 2.25) {
                this.getMoveControl().setWantedPosition(
                        this.activeBuildStandPos.getX() + 0.5,
                        this.activeBuildStandPos.getY(),
                        this.activeBuildStandPos.getZ() + 0.5,
                        1.25
                );
                return;
            }
            NavStatus status = navigateTowardTarget(this.activeBuildStandPos, 0, 1.25);
            if (status == NavStatus.BLOCKED) {
                if (!this.buildStandRetried) {
                    this.buildStandRetried = true;
                    this.activeBuildStandPos = findBuildStandPos(pos, task.isBreak(), this.activeBuildStandPos);
                    resetNavigationState();
                } else {
                    this.buildSkipped.add(pos.immutable());
                    this.activeBuildTask = null;
                    this.activeBuildStandPos = null;
                    this.buildApproachTicks = 0;
                    this.buildStandRetried = false;
                    resetNavigationState();
                }
            }
            return;
        }

        if (!task.isBreak()) {
            // Если хитбокс Грега пересекает место установки блока — отшагиваем на безопасную соседнюю клетку
            if (this.getBoundingBox().intersects(new AABB(pos))) {
                if (handleBuildApproachTimeout(pos, task)) {
                    return;
                }
                boolean gregInside = isInsideBuildArea(this.blockPosition());
                BlockPos bestStep = null;
                double bestStepScore = Double.MAX_VALUE;
                for (int sx = -1; sx <= 1; sx++) {
                    for (int sz = -1; sz <= 1; sz++) {
                        if (sx == 0 && sz == 0) continue;
                        BlockPos cand = this.blockPosition().offset(sx, 0, sz);
                        if (cand.equals(pos) || !isStandableSpot(cand)) continue;
                        double score = (sx * sx + sz * sz) + ((gregInside && isInsideBuildArea(cand)) ? -2.0 : 0.0);
                        if (score < bestStepScore) {
                            bestStepScore = score;
                            bestStep = cand;
                        }
                    }
                }
                if (bestStep != null) {
                    this.getMoveControl().setWantedPosition(bestStep.getX() + 0.5, bestStep.getY(), bestStep.getZ() + 0.5, 1.15);
                    return;
                }
                this.buildSkipped.add(pos.immutable());
                this.activeBuildTask = null;
                this.activeBuildStandPos = null;
                this.buildApproachTicks = 0;
                this.buildStandRetried = false;
                return;
            }
            int slot = findBuildingBlockSlot(this.buildPreferFence, this.buildJob == BuildJob.FLATTEN);
            if (slot == -2) {
                finishBuilding(owner, GregSpeech.buildNoBlocks());
                return;
            }
            ItemStack st = (slot == -1) ? this.equipment.getItem(5) : this.inventory.getItem(slot);
            if (!(st.getItem() instanceof BlockItem bi)) {
                this.buildSkipped.add(pos.immutable());
                this.activeBuildTask = null;
                this.activeBuildStandPos = null;
                this.buildApproachTicks = 0;
                this.buildStandRetried = false;
                return;
            }
            BlockState placeState = bi.getBlock().defaultBlockState();
            this.getNavigation().stop();
            this.getLookControl().setLookAt(Vec3.atCenterOf(pos));
            this.level().setBlock(pos, placeState, 3);
            st.shrink(1);
            if (slot == -1) {
                this.equipment.setChanged();
                syncEquipmentToEntity();
                syncGearScore();
            } else {
                this.inventory.setChanged();
            }
            this.playSound(placeState.getSoundType().getPlaceSound(), 0.7f, 1.0f);
            this.swing(InteractionHand.OFF_HAND);
            this.buildBlocksDone++;
            this.activeBuildTask = null;
            this.activeBuildStandPos = null;
            this.buildApproachTicks = 0;
            this.buildStandRetried = false;
            return;
        }

        // Ломаем лишний блок при выравнивании / точечном сносе
        this.buildApproachTicks = 0;
        this.buildStandRetried = false;
        if (!(this.level() instanceof ServerLevel sl)) return;
        BlockState st = sl.getBlockState(pos);
        if (st.isAir() || isProtectedBuildBlock(pos, st)) {
            this.currentBuildBlock = null;
            this.buildProgress = 0;
            this.activeBuildTask = null;
            this.activeBuildStandPos = null;
            return;
        }
        ensureBestToolForBlock(st);
        if (this.currentBuildBlock == null || !this.currentBuildBlock.equals(pos)) {
            if (this.currentBuildBlock != null) {
                sl.destroyBlockProgress(this.getId(), this.currentBuildBlock, -1);
            }
            this.currentBuildBlock = pos.immutable();
            this.buildProgress = 0;
            float hardness = Math.max(0.2f, st.getDestroySpeed(sl, pos));
            float speed = Math.max(1.0f, this.getMainHandItem().getDestroySpeed(st));
            this.buildDuration = Math.max(4, Math.min(45, Math.round((hardness * 24.0f) / speed)));
        }

        this.getNavigation().stop();
        this.getLookControl().setLookAt(Vec3.atCenterOf(pos));
        if (this.buildProgress % 5 == 0) {
            this.swing(InteractionHand.MAIN_HAND);
            this.playSound(st.getSoundType().getHitSound(), 0.6f, 1.0f);
        }
        this.buildProgress++;
        int stage = Math.min(9, (int) ((this.buildProgress / (float) Math.max(1, this.buildDuration)) * 10.0f));
        sl.destroyBlockProgress(this.getId(), pos, stage);

        if (this.buildProgress >= this.buildDuration) {
            sl.destroyBlockProgress(this.getId(), pos, -1);
            List<ItemStack> drops = Block.getDrops(st, sl, pos, sl.getBlockEntity(pos), this, this.getMainHandItem());
            if (!sl.destroyBlock(pos, false, this)) {
                this.buildSkipped.add(pos.immutable());
                this.currentBuildBlock = null;
                this.buildProgress = 0;
                this.activeBuildTask = null;
                this.activeBuildStandPos = null;
                return;
            }
            boolean full = false;
            for (ItemStack d : drops) {
                if (d.isEmpty()) continue;
                this.taskCollectedItems.add(d.getItem());
                ItemStack rem = this.inventory.addItem(d);
                if (!rem.isEmpty()) {
                    this.spawnAtLocation(rem);
                    full = true;
                }
            }
            syncSafeFoodCount();
            damageMainHandTool(1, owner);
            this.currentBuildBlock = null;
            this.buildProgress = 0;
            this.buildBlocksDone++;
            this.activeBuildTask = null;
            this.activeBuildStandPos = null;
            if (full) {
                finishBuilding(owner, GregSpeech.buildInvFull());
            }
        }
    }

    public boolean hasHoe() {
        if (this.getMainHandItem().getItem() instanceof HoeItem) {
            return true;
        }
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!st.isEmpty() && st.getItem() instanceof HoeItem) {
                return true;
            }
        }
        return false;
    }

    private boolean ensureHoeEquipped() {
        ItemStack current = this.getMainHandItem();
        boolean holdingHoe = current.getItem() instanceof HoeItem;
        float bestScore = holdingHoe ? scoreAuxItem(current) : -1.0f;
        int bestSlot = -1;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack candidate = this.inventory.getItem(i);
            if (!candidate.isEmpty() && candidate.getItem() instanceof HoeItem) {
                float s = scoreAuxItem(candidate);
                if (s > bestScore + 0.01f) {
                    bestScore = s;
                    bestSlot = i;
                }
            }
        }
        if (bestSlot == -1) {
            return holdingHoe;
        }
        ItemStack prevMain = this.equipment.getItem(4).copy();
        ItemStack hoeCopy = this.inventory.getItem(bestSlot).copy();
        this.inventory.setItem(bestSlot, prevMain);
        this.inventory.setChanged();
        this.equipment.setItem(4, hoeCopy);
        syncSafeFoodCount();
        syncGearScore();
        return true;
    }

    private void clearFarmState() {
        this.currentCropFilter = CropFilter.ANY;
        this.farmTargetAmount = 0;
        this.cropsHarvested = 0;
        this.farmActionsDone = 0;
        this.farmBonemealUsed = 0;
        this.farmBonemealCooldown = 0;
        this.farmBonemealChatCooldown = 0;
        this.farmOrigin = null;
        this.farmTriedOwnerArea = false;
        this.activeFarmTask = null;
        this.activeFarmStandPos = null;
        this.farmApproachTicks = 0;
        this.farmWorkCooldown = 0;
        this.farmStandRetried = false;
        this.farmSkipped.clear();
    }

    public void startFarming(int amount, CropFilter filter) {
        if (this.isPassenger()) {
            this.stopRiding();
        }
        CropFilter resolved = filter == null ? CropFilter.ANY : filter;
        int normalizedAmount = Math.max(0, amount);
        this.routine = new GregCommandParser.ParsedCommand(
                GregCommandParser.Action.FARM, normalizedAmount, resolved.name(), null);
        clearCurrentChopTarget();
        restorePreFishingMainHand();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        clearTakeContainerState();
        resetNavigationState();
        this.awaitingDeliveryChoice = false;
        this.failedTargetsInRow = 0;
        this.currentCropFilter = resolved;
        this.farmTargetAmount = normalizedAmount;
        this.farmOrigin = this.blockPosition().immutable();
        if (!this.executingQueuedStep) {
            this.taskCollectedItems.clear();
        }
        this.mode = Mode.FARM;
        this.setTarget(null);
    }

    private void finishFarming(Player owner, String message) {
        int harvested = this.cropsHarvested;
        int actions = this.farmActionsDone;
        clearFarmState();
        resetNavigationState();
        if (harvested > 0) {
            addTrait(RelationshipTrait.RELIABLE, 1);
            finishTaskWithDelivery(owner, message);
        } else if (actions > 0) {
            chat(owner, GregSpeech.farmTendedOnly());
            if (!runQueuedTaskIfAny(owner)) {
                this.mode = Mode.FOLLOW;
            }
        } else {
            chat(owner, GregSpeech.farmNothingToDo());
            this.mode = Mode.FOLLOW;
        }
    }

    private void tickFarm(Player owner) {
        if (!(this.level() instanceof ServerLevel sl)) return;
        if (this.farmBonemealCooldown > 0) {
            this.farmBonemealCooldown--;
        }
        if (this.farmBonemealChatCooldown > 0) {
            this.farmBonemealChatCooldown--;
        }
        if (this.farmTargetAmount > 0 && this.cropsHarvested >= this.farmTargetAmount) {
            finishFarming(owner, GregSpeech.farmDone(this.cropsHarvested));
            return;
        }

        if (!isFarmTaskStillValid(sl, this.activeFarmTask)) {
            this.activeFarmTask = findNextFarmTask(sl, owner);
            this.activeFarmStandPos = null;
            this.farmApproachTicks = 0;
            this.farmStandRetried = false;
            if (this.activeFarmTask == null) {
                finishFarming(owner, GregSpeech.farmDone(this.cropsHarvested));
                return;
            }
            double nextEyeDistSq = this.getEyePosition().distanceToSqr(Vec3.atCenterOf(this.activeFarmTask.pos()));
            double nextDy = Math.abs((this.activeFarmTask.pos().getY() + 0.5) - this.getEyeY());
            if (!(nextEyeDistSq <= 16.0 && nextDy <= 2.5)) {
                this.activeFarmStandPos = findFarmStandPos(sl, this.activeFarmTask.pos(), null);
                resetNavigationState();
            }
        }

        FarmTask task = this.activeFarmTask;
        BlockPos pos = task.pos();
        double eyeDistSq = this.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos));
        double dy = Math.abs((pos.getY() + 0.5) - this.getEyeY());
        boolean inReach = eyeDistSq <= 16.0 && dy <= 2.5;

        if (!inReach) {
            this.farmApproachTicks++;
            if (this.farmApproachTicks >= 40 && !this.farmStandRetried) {
                this.farmStandRetried = true;
                this.activeFarmStandPos = findFarmStandPos(sl, pos, this.activeFarmStandPos);
                resetNavigationState();
                return;
            }
            if (this.farmApproachTicks >= 80) {
                this.farmSkipped.add(pos.immutable());
                this.activeFarmTask = null;
                this.activeFarmStandPos = null;
                this.farmApproachTicks = 0;
                this.farmStandRetried = false;
                resetNavigationState();
                return;
            }
            if (this.activeFarmStandPos == null || !isStandableSpot(this.activeFarmStandPos)) {
                this.activeFarmStandPos = findFarmStandPos(sl, pos, null);
            }
            NavStatus status = navigateTowardTarget(this.activeFarmStandPos, 1, 1.15);
            if (status == NavStatus.BLOCKED) {
                this.farmSkipped.add(pos.immutable());
                this.activeFarmTask = null;
                this.activeFarmStandPos = null;
                this.farmApproachTicks = 0;
                this.farmStandRetried = false;
                resetNavigationState();
            }
            return;
        }

        if (this.farmWorkCooldown > 0) {
            this.farmWorkCooldown--;
            return;
        }
        this.getNavigation().stop();
        this.getLookControl().setLookAt(Vec3.atCenterOf(pos));
        this.farmApproachTicks = 0;
        this.farmStandRetried = false;
        this.farmWorkCooldown = 3;

        switch (task.op()) {
            case HARVEST -> executeFarmHarvest(sl, pos);
            case PLANT -> executeFarmPlant(sl, pos);
            case TILL -> executeFarmTill(sl, pos, owner);
            case BONEMEAL -> {
                if (this.farmBonemealCooldown > 0) {
                    return;
                }
                executeFarmBonemeal(sl, pos, owner);
            }
        }
    }

    private void executeFarmHarvest(ServerLevel sl, BlockPos pos) {
        BlockState state = sl.getBlockState(pos);
        Block block = state.getBlock();
        boolean isCrop = block instanceof CropBlock;
        boolean isWart = block == Blocks.NETHER_WART;
        List<ItemStack> drops = Block.getDrops(state, sl, pos, sl.getBlockEntity(pos), this, this.getMainHandItem());

        if (!sl.destroyBlock(pos, false, this)) {
            this.farmSkipped.add(pos.immutable());
            this.activeFarmTask = null;
            this.activeFarmStandPos = null;
            return;
        }
        this.swing(InteractionHand.MAIN_HAND);

        boolean inventoryFull = false;
        for (ItemStack d : drops) {
            if (d.isEmpty()) continue;
            Item item = d.getItem();
            // Оставляем семена и костную муку для дальнейших посадок
            if (!d.is(Items.WHEAT_SEEDS) && !d.is(Items.BEETROOT_SEEDS) && !d.is(Items.BONE_MEAL)) {
                this.taskCollectedItems.add(item);
            }
            ItemStack rem = this.inventory.addItem(d);
            if (!rem.isEmpty()) {
                this.spawnAtLocation(rem);
                inventoryFull = true;
            }
        }
        this.inventory.setChanged();

        // Мгновенная пересадка
        if (isCrop && sl.getBlockState(pos.below()).is(Blocks.FARMLAND) && sl.getBlockState(pos).isAir()) {
            Item seedItem = getSeedForCrop(block);
            if (seedItem != null && consumeItemFromInventory(seedItem)) {
                sl.setBlock(pos, block.defaultBlockState(), 3);
                this.playSound(SoundEvents.CROP_PLANTED, 0.7f, 1.0f);
                this.swing(InteractionHand.OFF_HAND);
            }
        } else if (isWart && sl.getBlockState(pos.below()).is(Blocks.SOUL_SAND) && sl.getBlockState(pos).isAir()) {
            if (consumeItemFromInventory(Items.NETHER_WART)) {
                sl.setBlock(pos, Blocks.NETHER_WART.defaultBlockState(), 3);
                this.playSound(SoundEvents.CROP_PLANTED, 0.7f, 1.0f);
                this.swing(InteractionHand.OFF_HAND);
            }
        }

        syncSafeFoodCount();
        this.cropsHarvested++;
        this.cropsHarvestedTotal++;
        this.farmActionsDone++;
        this.activeFarmTask = null;
        this.activeFarmStandPos = null;

        if (inventoryFull) {
            Player owner = getOwner();
            finishFarming(owner, GregSpeech.farmInvFull(this.cropsHarvested));
        }
    }

    private void executeFarmPlant(ServerLevel sl, BlockPos pos) {
        BlockState soil = sl.getBlockState(pos.below());
        if (!sl.getBlockState(pos).isAir()) {
            this.activeFarmTask = null;
            this.activeFarmStandPos = null;
            return;
        }
        BlockState toPlace = null;
        Item seedUsed = null;
        if (soil.is(Blocks.SOUL_SAND)) {
            if (matchesCropFilter(CropFilter.NETHER_WART) && hasItemInInventory(Items.NETHER_WART)) {
                toPlace = Blocks.NETHER_WART.defaultBlockState();
                seedUsed = Items.NETHER_WART;
            }
        } else if (soil.is(Blocks.FARMLAND)) {
            seedUsed = findPlantableFarmlandSeed();
            if (seedUsed != null) {
                toPlace = getCropStateForSeed(seedUsed);
            }
        }
        if (toPlace != null && seedUsed != null && consumeItemFromInventory(seedUsed)) {
            sl.setBlock(pos, toPlace, 3);
            this.playSound(SoundEvents.CROP_PLANTED, 0.7f, 1.0f);
            this.swing(InteractionHand.OFF_HAND);
            this.farmActionsDone++;
            syncSafeFoodCount();
        } else {
            this.farmSkipped.add(pos.immutable());
        }
        this.activeFarmTask = null;
        this.activeFarmStandPos = null;
    }

    private void executeFarmTill(ServerLevel sl, BlockPos pos, Player owner) {
        BlockState st = sl.getBlockState(pos);
        if (!isTillableBlock(st) || !sl.getBlockState(pos.above()).isAir() || !ensureHoeEquipped()) {
            this.farmSkipped.add(pos.immutable());
            this.activeFarmTask = null;
            this.activeFarmStandPos = null;
            return;
        }
        sl.setBlock(pos, Blocks.FARMLAND.defaultBlockState(), 3);
        this.playSound(SoundEvents.HOE_TILL, 0.8f, 1.0f);
        this.swing(InteractionHand.MAIN_HAND);
        damageMainHandTool(1, owner);
        this.farmActionsDone++;
        this.activeFarmTask = null;
        this.activeFarmStandPos = null;
    }

    private void executeFarmBonemeal(ServerLevel sl, BlockPos pos, Player owner) {
        BlockState st = sl.getBlockState(pos);
        if (!(st.getBlock() instanceof CropBlock crop)
                || !crop.isValidBonemealTarget(sl, pos, st)
                || this.farmBonemealUsed >= 64
                || !consumeBoneMeal()) {
            this.activeFarmTask = null;
            this.activeFarmStandPos = null;
            return;
        }
        crop.performBonemeal(sl, this.random, pos, st);
        sl.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                pos.getX() + 0.5, pos.getY() + 0.4, pos.getZ() + 0.5,
                6, 0.3, 0.2, 0.3, 0.02);
        this.playSound(SoundEvents.BONE_MEAL_USE, 0.8f, 1.0f);
        this.swing(InteractionHand.OFF_HAND);
        this.farmBonemealUsed++;
        this.farmActionsDone++;
        this.farmBonemealCooldown = 6;
        if (this.farmBonemealChatCooldown <= 0 && this.random.nextInt(4) == 0) {
            this.farmBonemealChatCooldown = 600;
            chat(owner, GregSpeech.farmBonemeal());
        }
        this.activeFarmTask = null;
        this.activeFarmStandPos = null;
    }

    private boolean isFarmTaskStillValid(ServerLevel sl, FarmTask task) {
        if (task == null) return false;
        BlockPos pos = task.pos();
        if (this.farmSkipped.contains(pos) || !sl.hasChunkAt(pos)) return false;
        return switch (task.op()) {
            case HARVEST -> isHarvestableCrop(sl, pos, sl.getBlockState(pos));
            case PLANT -> isPlantableSpot(sl, pos);
            case TILL -> isTillableSpot(sl, pos);
            case BONEMEAL -> isBonemealableCrop(sl, pos, sl.getBlockState(pos));
        };
    }

    private FarmTask findNextFarmTask(ServerLevel sl, Player owner) {
        if (hasValidBuildZone()) {
            int minX = Math.min(this.zonePos1.getX(), this.zonePos2.getX());
            int maxX = Math.max(this.zonePos1.getX(), this.zonePos2.getX());
            int minZ = Math.min(this.zonePos1.getZ(), this.zonePos2.getZ());
            int maxZ = Math.max(this.zonePos1.getZ(), this.zonePos2.getZ());
            int minY = Math.min(this.zonePos1.getY(), this.zonePos2.getY()) - 2;
            int maxY = Math.max(this.zonePos1.getY(), this.zonePos2.getY()) + 3;
            return scanFarmArea(sl, minX, maxX, minY, maxY, minZ, maxZ);
        }

        BlockPos center = this.farmOrigin != null ? this.farmOrigin : this.blockPosition();
        FarmTask found = scanFarmArea(sl,
                center.getX() - 16, center.getX() + 16,
                center.getY() - 4, center.getY() + 4,
                center.getZ() - 16, center.getZ() + 16);
        if (found != null) {
            return found;
        }
        if (!this.farmTriedOwnerArea && owner != null && owner.level() == this.level()) {
            this.farmTriedOwnerArea = true;
            BlockPos oc = owner.blockPosition();
            if (oc.distSqr(center) > 16.0) {
                found = scanFarmArea(sl,
                        oc.getX() - 16, oc.getX() + 16,
                        oc.getY() - 4, oc.getY() + 4,
                        oc.getZ() - 16, oc.getZ() + 16);
                if (found != null) {
                    this.farmOrigin = oc.immutable();
                    return found;
                }
            }
        }
        return null;
    }

    private FarmTask scanFarmArea(ServerLevel sl, int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        BlockPos origin = this.blockPosition();
        BlockPos bestHarvest = null;
        double bestHarvestDist = Double.MAX_VALUE;
        BlockPos bestPlant = null;
        double bestPlantDist = Double.MAX_VALUE;
        BlockPos bestTill = null;
        double bestTillDist = Double.MAX_VALUE;
        BlockPos bestBonemeal = null;
        double bestBonemealDist = Double.MAX_VALUE;

        boolean canPlantFarmland = findPlantableFarmlandSeed() != null;
        boolean canPlantWart = matchesCropFilter(CropFilter.NETHER_WART) && hasItemInInventory(Items.NETHER_WART);
        boolean canTill = hasHoe() && canPlantFarmland;
        boolean canBonemeal = this.farmBonemealUsed < 64 && hasBoneMeal();
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();

        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (!sl.hasChunkAt(mp.set(x, minY, z))) continue;
                for (int y = minY; y <= maxY; y++) {
                    mp.set(x, y, z);
                    if (this.farmSkipped.contains(mp)) continue;
                    BlockState st = sl.getBlockState(mp);
                    double dist = mp.distSqr(origin);

                    if (isHarvestableCrop(sl, mp, st)) {
                        if (dist < bestHarvestDist) {
                            bestHarvestDist = dist;
                            bestHarvest = mp.immutable();
                        }
                        continue;
                    }
                    if ((canPlantFarmland || canPlantWart) && st.isAir()) {
                        BlockState below = sl.getBlockState(mp.below());
                        boolean validPlant = (canPlantFarmland && below.is(Blocks.FARMLAND))
                                || (canPlantWart && below.is(Blocks.SOUL_SAND));
                        if (validPlant && dist < bestPlantDist) {
                            bestPlantDist = dist;
                            bestPlant = mp.immutable();
                        }
                        continue;
                    }
                    if (canBonemeal && isBonemealableCrop(sl, mp, st)) {
                        if (dist < bestBonemealDist) {
                            bestBonemealDist = dist;
                            bestBonemeal = mp.immutable();
                        }
                        continue;
                    }
                    if (canTill && isTillableSpot(sl, mp)) {
                        if (dist < bestTillDist) {
                            bestTillDist = dist;
                            bestTill = mp.immutable();
                        }
                    }
                }
            }
        }

        Vec3 eye = this.getEyePosition();
        BlockPos reachHarvest = (bestHarvest != null && eye.distanceToSqr(Vec3.atCenterOf(bestHarvest)) <= 16.0 && Math.abs((bestHarvest.getY() + 0.5) - eye.y) <= 2.5) ? bestHarvest : null;
        BlockPos reachPlant = (bestPlant != null && eye.distanceToSqr(Vec3.atCenterOf(bestPlant)) <= 16.0 && Math.abs((bestPlant.getY() + 0.5) - eye.y) <= 2.5) ? bestPlant : null;
        BlockPos reachTill = (bestTill != null && eye.distanceToSqr(Vec3.atCenterOf(bestTill)) <= 16.0 && Math.abs((bestTill.getY() + 0.5) - eye.y) <= 2.5) ? bestTill : null;
        BlockPos reachBonemeal = (bestBonemeal != null && eye.distanceToSqr(Vec3.atCenterOf(bestBonemeal)) <= 16.0 && Math.abs((bestBonemeal.getY() + 0.5) - eye.y) <= 2.5) ? bestBonemeal : null;
        if (reachHarvest != null) return new FarmTask(reachHarvest, FarmOp.HARVEST);
        if (reachPlant != null) return new FarmTask(reachPlant, FarmOp.PLANT);
        if (reachTill != null) return new FarmTask(reachTill, FarmOp.TILL);
        if (reachBonemeal != null) return new FarmTask(reachBonemeal, FarmOp.BONEMEAL);

        if (bestHarvest != null) return new FarmTask(bestHarvest, FarmOp.HARVEST);
        if (bestPlant != null) return new FarmTask(bestPlant, FarmOp.PLANT);
        if (bestTill != null) return new FarmTask(bestTill, FarmOp.TILL);
        if (bestBonemeal != null) return new FarmTask(bestBonemeal, FarmOp.BONEMEAL);
        return null;
    }

    private boolean isHarvestableCrop(ServerLevel sl, BlockPos pos, BlockState st) {
        if (st == null || st.isAir()) return false;
        Block b = st.getBlock();
        if (b instanceof CropBlock crop) {
            return crop.isMaxAge(st) && matchesCropBlock(b);
        }
        if (b == Blocks.NETHER_WART) {
            return matchesCropFilter(CropFilter.NETHER_WART)
                    && st.hasProperty(NetherWartBlock.AGE)
                    && st.getValue(NetherWartBlock.AGE) >= 3;
        }
        if (this.currentCropFilter == CropFilter.ANY) {
            if (b == Blocks.SUGAR_CANE) {
                return sl.getBlockState(pos.below()).is(Blocks.SUGAR_CANE);
            }
            if (b == Blocks.PUMPKIN || b == Blocks.MELON) {
                for (Direction dir : Direction.Plane.HORIZONTAL) {
                    if (sl.getBlockState(pos.relative(dir)).getBlock() instanceof AttachedStemBlock) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean isPlantableSpot(ServerLevel sl, BlockPos pos) {
        if (!sl.getBlockState(pos).isAir()) return false;
        BlockState below = sl.getBlockState(pos.below());
        if (below.is(Blocks.FARMLAND)) {
            return findPlantableFarmlandSeed() != null;
        }
        if (below.is(Blocks.SOUL_SAND)) {
            return matchesCropFilter(CropFilter.NETHER_WART) && hasItemInInventory(Items.NETHER_WART);
        }
        return false;
    }

    private boolean isTillableSpot(ServerLevel sl, BlockPos pos) {
        if (!hasHoe() || findPlantableFarmlandSeed() == null) return false;
        BlockState st = sl.getBlockState(pos);
        if (!isTillableBlock(st) || !sl.getBlockState(pos.above()).isAir()) return false;
        if (isProtectedBuildBlock(pos, st)) return false;
        if (!isHydrated(sl, pos)) return false;
        if (!hasValidBuildZone()) {
            boolean adjacentFarmland = false;
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                if (sl.getBlockState(pos.relative(dir)).is(Blocks.FARMLAND)) {
                    adjacentFarmland = true;
                    break;
                }
            }
            if (!adjacentFarmland) return false;
        }
        return true;
    }

    private boolean isBonemealableCrop(ServerLevel sl, BlockPos pos, BlockState st) {
        if (this.farmBonemealUsed >= 64 || !hasBoneMeal()) return false;
        if (!(st.getBlock() instanceof CropBlock crop)) return false;
        if (!matchesCropBlock(st.getBlock())) return false;
        return crop.isValidBonemealTarget(sl, pos, st);
    }

    private static boolean isTillableBlock(BlockState st) {
        return st.is(Blocks.DIRT) || st.is(Blocks.GRASS_BLOCK) || st.is(Blocks.DIRT_PATH);
    }

    private boolean isHydrated(ServerLevel sl, BlockPos pos) {
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                for (int dy = 0; dy <= 1; dy++) {
                    mp.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                    if (sl.hasChunkAt(mp) && sl.getFluidState(mp).is(FluidTags.WATER)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean matchesCropFilter(CropFilter target) {
        return this.currentCropFilter == CropFilter.ANY || this.currentCropFilter == target;
    }

    private boolean matchesCropBlock(Block block) {
        if (this.currentCropFilter == CropFilter.ANY) {
            return block == Blocks.WHEAT || block == Blocks.CARROTS
                    || block == Blocks.POTATOES || block == Blocks.BEETROOTS;
        }
        return switch (this.currentCropFilter) {
            case WHEAT -> block == Blocks.WHEAT;
            case CARROT -> block == Blocks.CARROTS;
            case POTATO -> block == Blocks.POTATOES;
            case BEETROOT -> block == Blocks.BEETROOTS;
            default -> false;
        };
    }

    private Item getSeedForCrop(Block cropBlock) {
        if (cropBlock == Blocks.WHEAT) return Items.WHEAT_SEEDS;
        if (cropBlock == Blocks.CARROTS) return Items.CARROT;
        if (cropBlock == Blocks.POTATOES) return Items.POTATO;
        if (cropBlock == Blocks.BEETROOTS) return Items.BEETROOT_SEEDS;
        return null;
    }

    private BlockState getCropStateForSeed(Item seed) {
        if (seed == Items.WHEAT_SEEDS) return Blocks.WHEAT.defaultBlockState();
        if (seed == Items.CARROT) return Blocks.CARROTS.defaultBlockState();
        if (seed == Items.POTATO) return Blocks.POTATOES.defaultBlockState();
        if (seed == Items.BEETROOT_SEEDS) return Blocks.BEETROOTS.defaultBlockState();
        return null;
    }

    private Item findPlantableFarmlandSeed() {
        return switch (this.currentCropFilter) {
            case WHEAT -> hasItemInInventory(Items.WHEAT_SEEDS) ? Items.WHEAT_SEEDS : null;
            case CARROT -> hasItemInInventory(Items.CARROT) ? Items.CARROT : null;
            case POTATO -> hasItemInInventory(Items.POTATO) ? Items.POTATO : null;
            case BEETROOT -> hasItemInInventory(Items.BEETROOT_SEEDS) ? Items.BEETROOT_SEEDS : null;
            case NETHER_WART -> null;
            case ANY -> {
                if (hasItemInInventory(Items.WHEAT_SEEDS)) yield Items.WHEAT_SEEDS;
                if (hasItemInInventory(Items.CARROT)) yield Items.CARROT;
                if (hasItemInInventory(Items.POTATO)) yield Items.POTATO;
                if (hasItemInInventory(Items.BEETROOT_SEEDS)) yield Items.BEETROOT_SEEDS;
                yield null;
            }
        };
    }

    private boolean hasItemInInventory(Item item) {
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!st.isEmpty() && st.is(item)) return true;
        }
        return false;
    }

    private boolean consumeItemFromInventory(Item item) {
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!st.isEmpty() && st.is(item)) {
                st.shrink(1);
                this.inventory.setChanged();
                return true;
            }
        }
        return false;
    }

    private boolean hasBoneMeal() {
        if (this.equipment.getItem(5).is(Items.BONE_MEAL)) return true;
        return hasItemInInventory(Items.BONE_MEAL);
    }

    private boolean consumeBoneMeal() {
        ItemStack offhand = this.equipment.getItem(5);
        if (!offhand.isEmpty() && offhand.is(Items.BONE_MEAL)) {
            offhand.shrink(1);
            this.equipment.setChanged();
            syncEquipmentToEntity();
            syncGearScore();
            return true;
        }
        return consumeItemFromInventory(Items.BONE_MEAL);
    }

    private BlockPos findFarmStandPos(ServerLevel sl, BlockPos targetPos, BlockPos excludePos) {
        BlockPos gregPos = this.blockPosition();
        BlockPos bestSafe = null;
        double bestSafeScore = Double.MAX_VALUE;
        BlockPos bestFallback = null;
        double bestFallbackScore = Double.MAX_VALUE;

        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (dx == 0 && dz == 0) continue;
                for (int dy = -2; dy <= 1; dy++) {
                    BlockPos cand = targetPos.offset(dx, dy, dz);
                    if (excludePos != null && cand.equals(excludePos)) continue;
                    if (!sl.hasChunkAt(cand) || !isStandableSpot(cand)) continue;
                    double eyeDistSq = Vec3.atCenterOf(targetPos)
                            .distanceToSqr(cand.getX() + 0.5, cand.getY() + this.getEyeHeight(), cand.getZ() + 0.5);
                    if (eyeDistSq > 16.0) continue;
                    double distY = Math.abs((targetPos.getY() + 0.5) - (cand.getY() + this.getEyeHeight()));
                    if (distY > 2.5) continue;

                    boolean onFarmland = sl.getBlockState(cand.below()).is(Blocks.FARMLAND);
                    boolean aboveTarget = cand.getY() > targetPos.getY();
                    double score = Math.sqrt(cand.distSqr(gregPos)) + Math.sqrt(dx * dx + dz * dz) * 0.6;
                    if (aboveTarget) score += 2.0;

                    if (!onFarmland && !aboveTarget) {
                        if (score < bestSafeScore) {
                            bestSafeScore = score;
                            bestSafe = cand;
                        }
                    } else if (score < bestFallbackScore) {
                        bestFallbackScore = score;
                        bestFallback = cand;
                    }
                }
            }
        }
        if (bestSafe != null) return bestSafe;
        if (bestFallback != null) return bestFallback;
        return targetPos;
    }

    public enum TorchPlaceResult {
        PLACED,
        NO_TORCHES,
        NO_SPACE
    }

    public TorchPlaceResult placeTorchNow(Player owner, boolean forceIgnoreLight) {
        int invSlot = -1;
        boolean useOffhand = false;
        boolean isSoul = false;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!st.isEmpty() && (st.is(Items.TORCH) || st.is(Items.SOUL_TORCH))) {
                invSlot = i;
                isSoul = st.is(Items.SOUL_TORCH);
                break;
            }
        }
        if (invSlot == -1) {
            ItemStack offhand = this.equipment.getItem(5);
            if (!offhand.isEmpty() && (offhand.is(Items.TORCH) || offhand.is(Items.SOUL_TORCH))) {
                useOffhand = true;
                isSoul = offhand.is(Items.SOUL_TORCH);
            }
        }

        if (invSlot == -1 && !useOffhand) {
            if (tryCraftTorches(owner, forceIgnoreLight, !forceIgnoreLight)) {
                for (int i = 0; i < this.inventory.getContainerSize(); i++) {
                    ItemStack st = this.inventory.getItem(i);
                    if (!st.isEmpty() && (st.is(Items.TORCH) || st.is(Items.SOUL_TORCH))) {
                        invSlot = i;
                        isSoul = st.is(Items.SOUL_TORCH);
                        break;
                    }
                }
            }
            if (invSlot == -1 && !useOffhand) {
                return TorchPlaceResult.NO_TORCHES;
            }
        }

        Level level = this.level();
        BlockPos feetPos = this.blockPosition();
        BlockState torchState = (isSoul ? Blocks.SOUL_TORCH : Blocks.TORCH).defaultBlockState();

        BlockPos placePos = null;
        if (canPlaceAutoTorchAt(level, feetPos, torchState, forceIgnoreLight)) {
            placePos = feetPos;
        } else if (canPlaceAutoTorchAt(level, feetPos.below(), torchState, forceIgnoreLight)) {
            placePos = feetPos.below();
        } else {
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos cand = feetPos.relative(dir);
                if (canPlaceAutoTorchAt(level, cand, torchState, forceIgnoreLight)) {
                    placePos = cand;
                    break;
                }
                BlockPos candBelow = cand.below();
                if (canPlaceAutoTorchAt(level, candBelow, torchState, forceIgnoreLight)) {
                    placePos = candBelow;
                    break;
                }
            }
        }
        if (placePos == null) {
            return TorchPlaceResult.NO_SPACE;
        }

        level.setBlock(placePos, torchState, 3);
        if (invSlot != -1) {
            this.inventory.getItem(invSlot).shrink(1);
            this.inventory.setChanged();
        } else {
            this.equipment.getItem(5).shrink(1);
            this.equipment.setChanged();
            syncEquipmentToEntity();
            syncGearScore();
        }
        this.playSound(SoundEvents.WOOD_PLACE, 0.7f, 1.0f);
        this.swing(InteractionHand.OFF_HAND);
        this.torchPlaceCooldown = 20;
        return TorchPlaceResult.PLACED;
    }

    private void tickAutoTorches(Player owner, boolean inCombat) {
        if (!this.autoTorchesEnabled || inCombat || isOnStrike() || this.mode == Mode.STAY) {
            return;
        }
        if (this.tickCount % 4 != 0 || this.torchPlaceCooldown > 0) {
            return;
        }
        BlockPos feetPos = this.blockPosition();
        BlockPos belowPos = feetPos.below();
        Level level = this.level();
        // Авто-факелы только под крышей/в пещере (не на улице ночью и не на базе дома, если не копаем руду)
        if (level.canSeeSky(feetPos) || (this.mode != Mode.MINE_ORE && isAtHome())) {
            return;
        }
        // Ориентируемся на реальный уровень света (включая ступеньку под ногами, если Грег в прыжке)
        boolean feetDark = level.getBrightness(LightLayer.BLOCK, feetPos) <= 7
                && level.getMaxLocalRawBrightness(feetPos) <= 7;
        boolean belowDark = level.getBrightness(LightLayer.BLOCK, belowPos) <= 7
                && level.getMaxLocalRawBrightness(belowPos) <= 7;
        if (!feetDark && !belowDark) {
            return;
        }

        TorchPlaceResult res = placeTorchNow(owner, false);
        if (res == TorchPlaceResult.PLACED) {
            if (this.torchCommentCooldown <= 0 && this.random.nextFloat() < 0.12f) {
                chat(owner, GregSpeech.torchPlaced());
                this.torchCommentCooldown = 1800;
            }
        } else if (res == TorchPlaceResult.NO_TORCHES) {
            if ((!level.canSeeSky(feetPos) || this.mode == Mode.MINE_ORE) && this.torchEmptyWarnCooldown <= 0) {
                chat(owner, GregSpeech.torchesEmpty());
                this.torchEmptyWarnCooldown = 1200;
            }
        }
    }

    private boolean canPlaceAutoTorchAt(Level level, BlockPos pos, BlockState torchState, boolean forceIgnoreLight) {
        if (!level.getFluidState(pos).isEmpty()) {
            return false;
        }
        BlockState currentState = level.getBlockState(pos);
        if (!currentState.isAir() && !currentState.canBeReplaced()) {
            return false;
        }
        if (!torchState.canSurvive(level, pos)) {
            return false;
        }
        if (!forceIgnoreLight) {
            if (level.getBrightness(LightLayer.BLOCK, pos) > 7
                    || level.getMaxLocalRawBrightness(pos) > 7) {
                return false;
            }
            // Минимальный анти-спам 2×2×1, чтобы не воткнуть два факела подряд до обновления света
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        Block b = level.getBlockState(pos.offset(dx, dy, dz)).getBlock();
                        if (b == Blocks.TORCH || b == Blocks.WALL_TORCH
                                || b == Blocks.SOUL_TORCH || b == Blocks.SOUL_WALL_TORCH
                                || b == Blocks.LANTERN || b == Blocks.SOUL_LANTERN) {
                            return false;
                        }
                    }
                }
            }
        }
        return true;
    }

    private void finishTaskWithDelivery(Player owner, String message) {
        if (!this.taskQueue.isEmpty()) {
            chat(owner, message);
            if (!runQueuedTaskIfAny(owner)) {
                this.mode = Mode.FOLLOW;
            }
            return;
        }
        if (this.deliveryMode == DeliveryMode.KEEP) {
            announceTaskOrReminder(owner, message + " " + GregSpeech.modeKeep(),
                    "Задача завершена: " + message + " Вещи оставил у себя.");
            this.taskCollectedItems.clear();
            this.mode = Mode.FOLLOW;
        } else if (this.deliveryMode == DeliveryMode.TO_CHEST && hasAnyLinkedChest()) {
            chat(owner, message);
            startDelivery(owner, DeliveryMode.TO_CHEST);
        } else if (this.deliveryMode == DeliveryMode.TO_OWNER) {
            chat(owner, message);
            startDelivery(owner, DeliveryMode.TO_OWNER);
        } else {
            this.awaitingDeliveryChoice = true;
            this.mode = Mode.STAY;
            this.getNavigation().stop();
            announceTaskOrReminder(owner, message + " " + GregSpeech.askDelivery(),
                    "Задача завершена: " + message + " Спроси игрока, куда деть добычу (тебе, в сундук или оставить).");
        }
    }

    public boolean runNextQueuedTask(Player owner) {
        return runQueuedTaskIfAny(owner);
    }

    private boolean runQueuedTaskIfAny(Player owner) {
        GregCommandParser.ParsedCommand next = this.taskQueue.pollFirst();
        if (next == null) {
            return false;
        }
        boolean prevExec = this.executingQueuedStep;
        this.executingQueuedStep = true;
        try {
            return dispatchQueuedTask(owner, next);
        } finally {
            this.executingQueuedStep = prevExec;
        }
    }

    private boolean dispatchQueuedTask(Player owner, GregCommandParser.ParsedCommand next) {
        GregDialogueEngine.MoodTier tier = GregDialogueEngine.fromMood(this.mood);

        switch (next.action()) {
            case GO_HOME -> {
                if (!commandGoHome(owner)) {
                    return runQueuedTaskIfAny(owner);
                }
                return true;
            }
            case FOLLOW -> {
                this.mode = Mode.FOLLOW;
                chat(owner, GregSpeech.follow(tier));
                return true;
            }
            case STAY -> {
                this.mode = Mode.STAY;
                this.getNavigation().stop();
                chat(owner, GregSpeech.stay(tier));
                return true;
            }
            case GUARD -> {
                this.mode = Mode.GUARD;
                chat(owner, GregSpeech.guard(tier));
                return true;
            }
            case TELEPORT -> {
                this.teleportTo(owner.getX() + 2.0, owner.getY(), owner.getZ() + 2.0);
                this.mode = Mode.FOLLOW;
                chat(owner, GregSpeech.teleport());
                return runQueuedTaskIfAny(owner) || true;
            }
            case SET_HOME -> {
                if (owner != null) {
                    BlockPos pos = setHomeFromPlayer(owner);
                    setContextPos(pos, owner.level().dimension().location().toString(), "дом");
                    chat(owner, GregSpeech.homeSet(pos.getX(), pos.getY(), pos.getZ()));
                }
                return runQueuedTaskIfAny(owner) || true;
            }
            case CHOP_WOOD -> {
                startChoppingWood(next.amount(), next.textA());
                boolean hasTool = !this.getMainHandItem().isEmpty();
                chat(owner, GregSpeech.chopStart(next.amount(), hasTool, tier));
                return true;
            }
            case FISH -> {
                if (startFishing(next.amount())) {
                    chat(owner, GregSpeech.fishStart(next.amount(), tier));
                    return true;
                }
                chat(owner, GregSpeech.fishNoRod());
                return runQueuedTaskIfAny(owner);
            }
            case HUNT_FOOD -> {
                startHuntingFood(next.amount());
                chat(owner, GregSpeech.huntStart(next.amount(), tier));
                return true;
            }
            case SMELT -> {
                SmeltStartResult res = startSmeltingDetailed(owner);
                chat(owner, res.message());
                return res.started() || runQueuedTaskIfAny(owner);
            }
            case TAKE_FROM_FURNACE -> {
                TakeContainerStartResult res = startTakeFromFurnace(owner, next.textA(), next.amount());
                chat(owner, res.message());
                return res.started() || runQueuedTaskIfAny(owner);
            }
            case TAKE_FROM_CHEST -> {
                TakeContainerStartResult res = startTakeFromChest(owner, next.textA(), next.amount());
                chat(owner, res.message());
                return res.started() || runQueuedTaskIfAny(owner);
            }
            case FARM -> {
                CropFilter filter = CropFilter.fromName(next.textA());
                startFarming(next.amount(), filter);
                chat(owner, GregSpeech.farmStart(next.amount(), filter.labelRu(), tier));
                return true;
            }
            case BUILD_AREA -> {
                BuildJob job = BuildJob.fromName(next.textA());
                boolean fence = "FENCE".equalsIgnoreCase(next.textB());
                String mat = (!fence && !"SOLID".equalsIgnoreCase(next.textB())) ? next.textB() : null;
                BuildStartResult res = startBuildingDetailed(owner, job, next.amount(), fence, mat);
                chat(owner, res.message());
                return res.started() || runQueuedTaskIfAny(owner);
            }
            case BREAK_LOOKED -> {
                boolean preferOverhead = "OVERHEAD".equalsIgnoreCase(next.textA());
                int c = startBreakingLookedBlock(owner, preferOverhead);
                if (c > 0) {
                    chat(owner, GregSpeech.breakLookedStart(c));
                    return true;
                }
                chat(owner, GregSpeech.breakLookedNothing());
                return runQueuedTaskIfAny(owner);
            }
            case MINE_ORE -> {
                OreFilter filter = OreFilter.fromName(next.textA());
                MineStyle style = MineStyle.fromName(next.textB());
                Direction dir = owner != null ? owner.getDirection() : this.getDirection();
                if (startMiningOre(next.amount(), filter, style, dir)) {
                    if (style == MineStyle.STAIR_DOWN) {
                        chat(owner, GregSpeech.mineStairsStart(next.amount(), filter.labelRu(), filter.targetMineY()));
                    } else if (style == MineStyle.TUNNEL) {
                        chat(owner, GregSpeech.mineTunnelStart(next.amount(), filter.labelRu()));
                    } else {
                        chat(owner, GregSpeech.mineStart(next.amount(), filter.labelRu(), tier));
                    }
                    return true;
                }
                chat(owner, GregSpeech.mineNoPickaxe());
                return runQueuedTaskIfAny(owner);
            }
            case PLACE_TORCH -> {
                setAutoTorchesEnabled(true);
                TorchPlaceResult res = placeTorchNow(owner, true);
                switch (res) {
                    case PLACED -> chat(owner, GregSpeech.torchPlaced());
                    case NO_TORCHES -> chat(owner, GregSpeech.torchesEmpty());
                    case NO_SPACE -> chat(owner, GregSpeech.torchCannotPlace());
                }
                return runQueuedTaskIfAny(owner) || true;
            }
            case TORCHES_ON -> {
                setAutoTorchesEnabled(true);
                chat(owner, GregSpeech.torchesOn());
                return runQueuedTaskIfAny(owner) || true;
            }
            case TORCHES_OFF -> {
                setAutoTorchesEnabled(false);
                chat(owner, GregSpeech.torchesOff());
                return runQueuedTaskIfAny(owner) || true;
            }
            case EQUIP_ITEM -> {
                EquipResult res = equipRequestedItem(owner, next.textA(), next.textB());
                if (res.unequipped()) {
                    chat(owner, res.ok() ? GregSpeech.unequipDone(res.itemLabel())
                            : (res.backpackFull() ? GregSpeech.unequipBackpackFull(res.itemLabel()) : GregSpeech.unequipNothingHeld()));
                } else if (res.alreadyHeld()) {
                    chat(owner, GregSpeech.equipAlreadyHeld(res.itemLabel()));
                } else if (res.ok()) {
                    chat(owner, GregSpeech.equipDone(res.itemLabel(), res.slotLabel()));
                } else if (res.backpackFull()) {
                    chat(owner, GregSpeech.unequipBackpackFull(res.itemLabel()));
                } else {
                    chat(owner, GregSpeech.equipNotFound(res.itemLabel()));
                }
                return runQueuedTaskIfAny(owner) || true;
            }
            case UNEQUIP_ITEM -> {
                UnequipResult res = unequipRequestedItem(owner, next.textA(), next.textB());
                if (res.ok()) {
                    chat(owner, res.backpackFull() ? GregSpeech.unequipPartialBackpackFull(res.itemLabel())
                            : (res.itemLabel().contains(", ") ? GregSpeech.unequipMultipleDone(res.itemLabel())
                            : GregSpeech.unequipDone(res.itemLabel())));
                } else if (res.alreadyInBackpack()) {
                    chat(owner, GregSpeech.unequipAlreadyInBackpack(res.itemLabel()));
                } else if (res.backpackFull()) {
                    chat(owner, GregSpeech.unequipBackpackFull(res.itemLabel()));
                } else {
                    chat(owner, res.itemLabel().isEmpty() ? GregSpeech.unequipNothingHeld() : GregSpeech.unequipNotWorn(res.itemLabel()));
                }
                return runQueuedTaskIfAny(owner) || true;
            }
            case DROP_ITEM -> {
                DropItemResult res = dropRequestedItem(owner, next.textA(), next.amount());
                chat(owner, res.dropped() ? GregSpeech.dropItemDone(res.itemLabel(), res.count())
                        : GregSpeech.dropItemNotFound(res.itemLabel()));
                return runQueuedTaskIfAny(owner) || true;
            }
            case GIVE_ITEM -> {
                GiveItemResult res = startGiveItem(owner, next.textA(), next.textB(), next.amount());
                if (!res.found()) {
                    chat(owner, GregSpeech.giveItemNotFound(res.itemLabel()));
                    return runQueuedTaskIfAny(owner);
                } else if (res.deliveredNow()) {
                    chat(owner, GregSpeech.giveItemDone(res.itemLabel(), res.count()));
                    return runQueuedTaskIfAny(owner) || true;
                }
                chat(owner, GregSpeech.giveItemComing(res.itemLabel()));
                return true;
            }
            case DELIVERY_CHEST -> {
                this.deliveryMode = DeliveryMode.TO_CHEST;
                if (hasAnyLinkedChest()) {
                    String requestedItem = next.textA();
                    if (requestedItem != null && !requestedItem.isBlank()) {
                        StoreItemStartResult res = startManualDeliveryItem(owner, DeliveryMode.TO_CHEST, requestedItem);
                        if (!res.started()) {
                            chat(owner, GregSpeech.giveItemNotFound(res.itemLabel()));
                            return runQueuedTaskIfAny(owner);
                        }
                        chat(owner, GregSpeech.chestStoreItemStart(res.itemLabel()));
                        return true;
                    }
                    if (this.taskCollectedItems.isEmpty()) {
                        if (!startManualDelivery(owner, DeliveryMode.TO_CHEST)) {
                            chat(owner, GregSpeech.chestNothingToStore());
                            return runQueuedTaskIfAny(owner);
                        }
                    } else {
                        startDelivery(owner, DeliveryMode.TO_CHEST);
                    }
                    return true;
                }
                chat(owner, GregSpeech.chestNotFound());
                return runQueuedTaskIfAny(owner);
            }
            case BIND_CHEST_CATEGORY -> {
                if (owner instanceof net.minecraft.server.level.ServerPlayer sp) {
                    ChestCategory cat = ChestCategory.fromName(next.textA());
                    if (GregMod.tryBindLookedChestCategory(sp, this, cat)) {
                        this.deliveryMode = DeliveryMode.TO_CHEST;
                        chat(owner, GregSpeech.chestBoundCategory(cat.labelRu()));
                    } else {
                        chat(owner, GregSpeech.chestNotFound());
                    }
                }
                return runQueuedTaskIfAny(owner) || true;
            }
            case CRAFT_BREAD -> {
                CraftBreadResult res = startCraftBread(owner);
                switch (res) {
                    case STARTED -> {
                        chat(owner, GregSpeech.craftBreadStart());
                        return true;
                    }
                    case NO_WHEAT -> chat(owner, GregSpeech.craftBreadNoWheat());
                    case NO_TABLE -> chat(owner, GregSpeech.craftBreadNoTable());
                }
                return runQueuedTaskIfAny(owner);
            }
            case BOARD_BOAT -> {
                BoardBoatResult res = startBoardBoat(owner);
                switch (res) {
                    case MOUNTED -> {
                        chat(owner, GregSpeech.boatBoarded());
                        return runQueuedTaskIfAny(owner) || true;
                    }
                    case APPROACHING -> {
                        chat(owner, GregSpeech.boatApproaching());
                        return true;
                    }
                    case ALREADY_IN -> {
                        chat(owner, GregSpeech.boatAlreadyIn());
                        return runQueuedTaskIfAny(owner) || true;
                    }
                    case NO_BOAT -> chat(owner, GregSpeech.boatNotFound());
                    case NO_SPACE -> chat(owner, GregSpeech.boatNoSpace());
                }
                return runQueuedTaskIfAny(owner);
            }
            case LEAVE_BOAT -> {
                chat(owner, leaveBoat(owner) ? GregSpeech.boatLeft() : GregSpeech.boatNotInBoat());
                return runQueuedTaskIfAny(owner) || true;
            }
            case DELIVERY_OWNER -> {
                this.deliveryMode = DeliveryMode.TO_OWNER;
                if (this.taskCollectedItems.isEmpty()) {
                    if (!startManualDelivery(owner, DeliveryMode.TO_OWNER)) {
                        chat(owner, GregSpeech.ownerNothingToGive());
                        return runQueuedTaskIfAny(owner);
                    }
                } else {
                    startDelivery(owner, DeliveryMode.TO_OWNER);
                }
                return true;
            }
            case DELIVERY_KEEP -> {
                this.deliveryMode = DeliveryMode.KEEP;
                chat(owner, GregSpeech.modeKeep());
                return runQueuedTaskIfAny(owner) || true;
            }
            case DELIVERY_ASK -> {
                this.deliveryMode = DeliveryMode.ASK;
                chat(owner, GregSpeech.modeAsk());
                return runQueuedTaskIfAny(owner) || true;
            }
            case SAVE_WAYPOINT -> {
                String wpName = next.textA() == null ? "" : next.textA().trim();
                if (!wpName.isEmpty() && owner != null) {
                    BlockPos pos = owner.blockPosition();
                    String dim = owner.level().dimension().location().toString();
                    if (saveWaypoint(wpName, pos, dim)) {
                        setContextPos(pos, dim, wpName);
                        chat(owner, GregSpeech.waypointSaved(wpName, pos.getX(), pos.getY(), pos.getZ()));
                    } else {
                        chat(owner, GregSpeech.waypointFull());
                    }
                }
                return runQueuedTaskIfAny(owner) || true;
            }
            case GO_WAYPOINT -> {
                Waypoint wp = findWaypoint(next.textA());
                if (wp != null && wp.dim().equals(this.level().dimension().location().toString())) {
                    startGoContextPos(wp.pos(), true);
                    chat(owner, GregSpeech.waypointGoing(wp.name()));
                    return true;
                }
                return runQueuedTaskIfAny(owner);
            }
            case REMEMBER_FACT -> {
                String fact = next.textA() == null ? "" : next.textA().trim();
                int st = rememberFact(fact);
                chat(owner, st > 0 ? GregSpeech.memorySaved(fact) : (st == 0 ? GregSpeech.memoryAlreadyKnown(fact) : GregSpeech.memoryEmpty()));
                return runQueuedTaskIfAny(owner) || true;
            }
            case FORGET_FACT -> {
                String q = next.textA() == null ? "" : next.textA().trim();
                String removed = forgetFact(q);
                chat(owner, "ALL".equals(removed) ? GregSpeech.memoryCleared() : (removed != null ? GregSpeech.memoryForgotten(removed) : GregSpeech.memoryNotFound(q)));
                return runQueuedTaskIfAny(owner) || true;
            }
            case SET_REMINDER -> {
                int sec = Math.max(5, Math.min(3600, next.amount() > 0 ? next.amount() : 60));
                String note = (next.textA() == null || next.textA().isBlank()) ? "время вышло" : next.textA().trim();
                if (addReminder(sec, note)) {
                    String label = (sec >= 60 && sec % 60 == 0) ? ((sec / 60) + " мин.") : (sec + " сек.");
                    chat(owner, GregSpeech.reminderSet(label, note));
                } else {
                    chat(owner, GregSpeech.reminderFull());
                }
                return runQueuedTaskIfAny(owner) || true;
            }
            case COLLECT_DROPS -> {
                int c = startCollectDrops(owner);
                if (c > 0) {
                    chat(owner, GregSpeech.collectDropsStart(c));
                    return true;
                }
                return runQueuedTaskIfAny(owner);
            }
            case PRONOUN_GO_THERE -> {
                GregDialogueEngine.ActionReply res = GregDialogueEngine.executePronounGoThere(this);
                chat(owner, res.reply());
                return res.ok() || runQueuedTaskIfAny(owner);
            }
            case PRONOUN_ATTACK -> {
                if (owner instanceof net.minecraft.server.level.ServerPlayer sp) {
                    GregDialogueEngine.ActionReply res = GregDialogueEngine.executePronounAttack(this, sp);
                    chat(owner, res.reply());
                }
                return runQueuedTaskIfAny(owner) || true;
            }
            case PRONOUN_PICKUP -> {
                if (owner instanceof net.minecraft.server.level.ServerPlayer sp) {
                    PickupStartResult res = startPickupDroppedItem(sp, next.textA());
                    chat(owner, res.replyText());
                    if (res.found() && this.mode == Mode.PICKUP_ITEM) {
                        return true;
                    }
                }
                return runQueuedTaskIfAny(owner);
            }
            default -> {
                return false;
            }
        }
    }

    // =========================================================================
    // СДАЧА ТОЛЬКО ДОБЫТОГО ЛУТА
    // =========================================================================

    private boolean shouldDeliverStack(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (!this.taskCollectedItems.isEmpty()) {
            return this.taskCollectedItems.contains(stack.getItem());
        }
        return !isPersonalGearOrFood(stack);
    }

    private boolean isPersonalGearOrFood(ItemStack stack) {
        return stack.has(DataComponents.FOOD)
                || stack.isDamageableItem()
                || stack.is(Items.TORCH)
                || stack.is(Items.SOUL_TORCH)
                || stack.is(Items.BONE_MEAL)
                || isGregWand(stack);
    }

    private Container getContainerAt(BlockPos pos) {
        BlockState state = this.level().getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock chestBlock) {
            return ChestBlock.getContainer(chestBlock, state, this.level(), pos, true);
        }
        BlockEntity be = this.level().getBlockEntity(pos);
        if (be instanceof Container container) {
            return container;
        }
        return null;
    }

    private int transferLootToContainer(Container target) {
        int remainingStacks = 0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack stack = this.inventory.getItem(i);
            if (!shouldDeliverStack(stack)) continue;

            ItemStack leftover = insertIntoContainer(target, stack.copy());
            this.inventory.setItem(i, leftover);
            if (!leftover.isEmpty()) {
                remainingStacks++;
            }
        }
        target.setChanged();
        this.inventory.setChanged();
        syncSafeFoodCount();
        return remainingStacks;
    }

    private int transferCategoryLootToContainer(Container target, ChestCategory category) {
        int remainingStacks = 0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack stack = this.inventory.getItem(i);
            if (!shouldDeliverStack(stack)) continue;
            if (classifyItemForChest(stack) != category) continue;

            ItemStack leftover = insertIntoContainer(target, stack.copy());
            this.inventory.setItem(i, leftover);
            if (!leftover.isEmpty()) {
                remainingStacks++;
            }
        }
        target.setChanged();
        this.inventory.setChanged();
        syncSafeFoodCount();
        return remainingStacks;
    }

    private int countRemainingDeliverableStacks() {
        int count = 0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            if (shouldDeliverStack(this.inventory.getItem(i))) {
                count++;
            }
        }
        return count;
    }

    public static ChestCategory classifyItemForChest(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return ChestCategory.GENERAL;
        Item item = stack.getItem();
        if (stack.has(DataComponents.FOOD)
                || item == Items.WHEAT || item == Items.WHEAT_SEEDS
                || item == Items.CARROT || item == Items.POTATO
                || item == Items.BEETROOT || item == Items.BEETROOT_SEEDS
                || item == Items.MELON_SEEDS || item == Items.PUMPKIN_SEEDS
                || item == Items.SUGAR_CANE || item == Items.NETHER_WART
                || item == Items.COCOA_BEANS || item == Items.EGG || item == Items.MILK_BUCKET) {
            return ChestCategory.FOOD_CROPS;
        }
        if (stack.is(ItemTags.LOGS) || stack.is(ItemTags.PLANKS)
                || stack.is(ItemTags.SAPLINGS) || stack.is(ItemTags.LEAVES)
                || stack.is(ItemTags.FLOWERS) || stack.is(ItemTags.FENCES)
                || stack.is(ItemTags.WOODEN_STAIRS) || stack.is(ItemTags.WOODEN_SLABS)
                || item == Items.STICK || item == Items.BAMBOO || item == Items.CACTUS
                || item == Items.VINE || item == Items.BONE_MEAL) {
            return ChestCategory.WOOD_PLANTS;
        }
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        if (path.contains("ore") || path.contains("raw_") || path.contains("ingot")
                || path.contains("nugget") || path.contains("deepslate") || path.contains("stone")
                || path.contains("cobble") || path.contains("granite") || path.contains("diorite")
                || path.contains("andesite") || path.contains("tuff") || path.contains("calcite")
                || path.contains("basalt") || path.contains("blackstone") || path.contains("gravel")
                || path.contains("flint") || path.contains("quartz") || path.contains("amethyst")
                || item == Items.COAL || item == Items.CHARCOAL || item == Items.DIAMOND
                || item == Items.EMERALD || item == Items.REDSTONE || item == Items.LAPIS_LAZULI
                || item == Items.OBSIDIAN) {
            return ChestCategory.ORE_STONE;
        }
        return ChestCategory.GENERAL;
    }

    private void buildChestDeliveryStops() {
        this.deliveryStops.clear();
        EnumSet<ChestCategory> neededSpecific = EnumSet.noneOf(ChestCategory.class);
        boolean needGeneral = false;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!shouldDeliverStack(st)) continue;
            ChestCategory cat = classifyItemForChest(st);
            if (cat != ChestCategory.GENERAL && this.categoryChests.containsKey(cat)) {
                neededSpecific.add(cat);
            } else {
                needGeneral = true;
            }
        }
        List<ChestStop> specificStops = new ArrayList<>();
        for (ChestCategory cat : neededSpecific) {
            BlockPos p = this.categoryChests.get(cat);
            if (p != null) {
                specificStops.add(new ChestStop(cat, p));
            }
        }
        specificStops.sort(Comparator.comparingDouble(s -> s.pos().distSqr(this.blockPosition())));
        for (ChestStop s : specificStops) {
            this.deliveryStops.addLast(s);
        }
        if (this.linkedChestPos != null && (needGeneral || this.deliveryStops.isEmpty())) {
            this.deliveryStops.addLast(new ChestStop(ChestCategory.GENERAL, this.linkedChestPos));
        } else if (this.deliveryStops.isEmpty() && !this.categoryChests.isEmpty()) {
            // Фолбэк: если общий сундук не задан, но есть категориальный — несём в ближайший привязанный
            ChestCategory bestCat = null;
            BlockPos bestPos = null;
            double bestDist = Double.MAX_VALUE;
            for (var entry : this.categoryChests.entrySet()) {
                BlockPos p = entry.getValue();
                if (p == null) continue;
                double d = p.distSqr(this.blockPosition());
                if (d < bestDist) {
                    bestDist = d;
                    bestCat = entry.getKey();
                    bestPos = p;
                }
            }
            if (bestPos != null) {
                this.deliveryStops.addLast(new ChestStop(bestCat, bestPos));
            }
        }
    }

    private void ensureGeneralStopAtEnd() {
        if (this.linkedChestPos == null) return;
        for (ChestStop s : this.deliveryStops) {
            if (s.category() == ChestCategory.GENERAL) return;
        }
        this.deliveryStops.addLast(new ChestStop(ChestCategory.GENERAL, this.linkedChestPos));
    }

    private void pruneUnneededChestStops() {
        this.deliveryStops.removeIf(stop -> {
            if (stop.category() == ChestCategory.GENERAL) {
                return countRemainingDeliverableStacks() == 0;
            }
            for (int i = 0; i < this.inventory.getContainerSize(); i++) {
                ItemStack st = this.inventory.getItem(i);
                if (shouldDeliverStack(st) && classifyItemForChest(st) == stop.category()) {
                    return false;
                }
            }
            return true;
        });
    }

    private void finalizeChestDelivery(Player owner) {
        int remaining = countRemainingDeliverableStacks();
        if (remaining > 0) {
            chat(owner, GregSpeech.deliverToChestFull());
            if (this.mineResumePending) {
                this.mineResumePending = false;
                this.oreTargetAmount = 0;
                this.oresCollected = 0;
            }
        } else {
            this.taskCollectedItems.clear();
            if (this.mineResumePending) {
                resumeMiningAfterDelivery(owner);
                return;
            }
            chat(owner, this.deliveryStopsVisited >= 2
                    ? GregSpeech.deliverSortedDone()
                    : GregSpeech.deliverToChestDone());
            announceTaskOrReminder(owner, "", "Задача завершена: разгрузил вещи в сундук.");
        }
        if (!runQueuedTaskIfAny(owner)) {
            this.mode = Mode.FOLLOW;
        }
    }

    // =========================================================================
    // ВЫДАЧА ПРЕДМЕТА («ДАЙ ...») И ВЗАИМОВЫРУЧКА
    // =========================================================================

    private void tossOrGiveToOwner(Player owner, ItemStack stack) {
        if (stack == null || stack.isEmpty() || owner == null) return;
        ItemStack copy = stack.copy();
        owner.getInventory().add(copy);
        if (!copy.isEmpty()) {
            ItemEntity drop = new ItemEntity(this.level(), this.getX(), this.getEyeY() - 0.2, this.getZ(), copy);
            Vec3 dir = owner.getEyePosition().subtract(this.getEyePosition());
            if (dir.lengthSqr() > 0.001) {
                dir = dir.normalize().scale(0.28);
                drop.setDeltaMovement(dir.x, Math.max(0.12, dir.y + 0.1), dir.z);
            }
            drop.setPickUpDelay(5);
            this.level().addFreshEntity(drop);
        }
        this.swing(InteractionHand.MAIN_HAND);
        this.playSound(SoundEvents.ITEM_PICKUP, 0.7f, 1.1f);
    }

    private boolean isToolGiveKey(String key) {
        if (key == null) return false;
        return switch (key) {
            case "PICKAXE", "AXE", "SWORD", "SHOVEL", "HOE", "BOW", "SHIELD", "FISHING_ROD" -> true;
            default -> false;
        };
    }

    private boolean matchesGiveRequest(ItemStack stack, String key, String rawQuery) {
        if (stack == null || stack.isEmpty() || isGregWand(stack)) return false;
        Item item = stack.getItem();
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        String k = key == null ? "CUSTOM" : key.toUpperCase(java.util.Locale.ROOT);
        return switch (k) {
            case "FOOD" -> stack.has(DataComponents.FOOD) && !isHarmfulFood(stack);
            case "BREAD" -> item == Items.BREAD;
            case "TORCH" -> item == Items.TORCH || item == Items.SOUL_TORCH;
            case "IRON" -> item == Items.IRON_INGOT || item == Items.RAW_IRON || item == Items.IRON_ORE || item == Items.DEEPSLATE_IRON_ORE;
            case "COAL" -> item == Items.COAL || item == Items.CHARCOAL;
            case "GOLD" -> item == Items.GOLD_INGOT || item == Items.RAW_GOLD || item == Items.GOLD_ORE || item == Items.DEEPSLATE_GOLD_ORE;
            case "DIAMOND" -> item == Items.DIAMOND;
            case "COPPER" -> item == Items.COPPER_INGOT || item == Items.RAW_COPPER || item == Items.COPPER_ORE || item == Items.DEEPSLATE_COPPER_ORE;
            case "EMERALD" -> item == Items.EMERALD;
            case "REDSTONE" -> item == Items.REDSTONE;
            case "LAPIS" -> item == Items.LAPIS_LAZULI;
            case "WOOD" -> stack.is(ItemTags.LOGS) || stack.is(ItemTags.PLANKS);
            case "PLANKS" -> stack.is(ItemTags.PLANKS);
            case "STICK" -> item == Items.STICK;
            case "STONE" -> item == Items.COBBLESTONE || item == Items.STONE || item == Items.COBBLED_DEEPSLATE;
            case "SEEDS" -> item == Items.WHEAT_SEEDS || item == Items.BEETROOT_SEEDS || item == Items.MELON_SEEDS || item == Items.PUMPKIN_SEEDS;
            case "WHEAT" -> item == Items.WHEAT;
            case "CARROT" -> item == Items.CARROT;
            case "POTATO" -> item == Items.POTATO || item == Items.BAKED_POTATO;
            case "BONE_MEAL" -> item == Items.BONE_MEAL;
            case "ARROW" -> item instanceof ArrowItem;
            case "PICKAXE" -> item instanceof PickaxeItem;
            case "AXE" -> item instanceof AxeItem;
            case "SWORD" -> item instanceof SwordItem;
            case "SHOVEL" -> item instanceof ShovelItem;
            case "HOE" -> item instanceof HoeItem;
            case "BOW" -> item instanceof BowItem || item instanceof CrossbowItem;
            case "SHIELD" -> item == Items.SHIELD;
            case "FISHING_ROD" -> item instanceof FishingRodItem;
            case "FISH" -> item == Items.COD || item == Items.COOKED_COD || item == Items.SALMON
                    || item == Items.COOKED_SALMON || item == Items.TROPICAL_FISH;
            case "WOOL" -> stack.is(ItemTags.WOOL);
            case "LEATHER" -> item == Items.LEATHER;
            case "DIRT" -> item == Items.DIRT || item == Items.COARSE_DIRT;
            case "SAND" -> item == Items.SAND || item == Items.RED_SAND;
            case "GLASS" -> item == Items.GLASS;
            case "WATER_BUCKET" -> item == Items.WATER_BUCKET;
            default -> rawQuery != null && !rawQuery.isBlank() && GregItemCatalog.matchesQuery(stack, rawQuery);
        };
    }

    private String describeGiveKeyRu(String key, String rawQuery) {
        if (rawQuery != null && !rawQuery.isBlank() && "CUSTOM".equalsIgnoreCase(key)) {
            return rawQuery.trim();
        }
        String k = key == null ? "" : key.toUpperCase(java.util.Locale.ROOT);
        return switch (k) {
            case "FOOD" -> "еда";
            case "BREAD" -> "хлеб";
            case "TORCH" -> "факелы";
            case "IRON" -> "железо";
            case "COAL" -> "уголь";
            case "GOLD" -> "золото";
            case "DIAMOND" -> "алмазы";
            case "COPPER" -> "медь";
            case "EMERALD" -> "изумруды";
            case "REDSTONE" -> "редстоун";
            case "LAPIS" -> "лазурит";
            case "WOOD" -> "дерево";
            case "PLANKS" -> "доски";
            case "STICK" -> "палки";
            case "STONE" -> "камень";
            case "SEEDS" -> "семена";
            case "WHEAT" -> "пшеница";
            case "CARROT" -> "морковь";
            case "POTATO" -> "картошка";
            case "BONE_MEAL" -> "костная мука";
            case "ARROW" -> "стрелы";
            case "PICKAXE" -> "кирка";
            case "AXE" -> "топор";
            case "SWORD" -> "меч";
            case "SHOVEL" -> "лопата";
            case "HOE" -> "мотыга";
            case "BOW" -> "лук";
            case "SHIELD" -> "щит";
            case "FISHING_ROD" -> "удочка";
            case "FISH" -> "рыба";
            case "WOOL" -> "шерсть";
            case "LEATHER" -> "кожа";
            case "DIRT" -> "земля";
            case "SAND" -> "песок";
            case "GLASS" -> "стекло";
            case "WATER_BUCKET" -> "ведро воды";
            default -> (rawQuery == null || rawQuery.isBlank()) ? "этот предмет" : rawQuery.trim();
        };
    }

    private int countMatchingGiveItems(String key, String rawQuery) {
        int total = 0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (matchesGiveRequest(st, key, rawQuery)) {
                total += st.getCount();
            }
        }
        if (total == 0 && isToolGiveKey(key)) {
            if (matchesGiveRequest(this.equipment.getItem(4), key, rawQuery)) total += this.equipment.getItem(4).getCount();
            if (matchesGiveRequest(this.equipment.getItem(5), key, rawQuery)) total += this.equipment.getItem(5).getCount();
        }
        return total;
    }

    public GiveItemResult startGiveItem(Player owner, String key, String rawQuery, int requestedAmount) {
        if (this.isPassenger()) {
            this.stopRiding();
        }
        int available = countMatchingGiveItems(key, rawQuery);
        if (available <= 0) {
            return new GiveItemResult(false, false, describeGiveKeyRu(key, rawQuery), 0);
        }
        if (owner != null && this.distanceToSqr(owner) <= 12.25) {
            GiveItemResult done = extractAndGiveItems(owner, key, rawQuery, requestedAmount);
            return done;
        }
        clearCurrentChopTarget();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        this.giveItemKey = key;
        this.giveItemRaw = rawQuery;
        this.giveItemAmount = requestedAmount;
        this.giveItemApproachTicks = 200;
        this.mode = Mode.GIVE_ITEM;
        resetNavigationState();
        int planned = requestedAmount > 0 ? Math.min(requestedAmount, available) : Math.min(isToolGiveKey(key) ? 1 : 16, available);
        return new GiveItemResult(true, false, describeGiveKeyRu(key, rawQuery), planned);
    }

    private GiveItemResult extractAndGiveItems(Player owner, String key, String rawQuery, int requestedAmount) {
        boolean toolKey = isToolGiveKey(key);
        int limit = requestedAmount > 0 ? requestedAmount : (toolKey ? 1 : 16);
        int given = 0;
        String lastName = describeGiveKeyRu(key, rawQuery);

        for (int i = 0; i < this.inventory.getContainerSize() && given < limit; i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!matchesGiveRequest(st, key, rawQuery)) continue;
            lastName = st.getHoverName().getString();
            int take = Math.min(limit - given, st.getCount());
            ItemStack toGive = st.split(take);
            tossOrGiveToOwner(owner, toGive);
            given += take;
            if (st.isEmpty()) {
                this.inventory.setItem(i, ItemStack.EMPTY);
            }
        }
        if (given == 0 && toolKey) {
            for (int eqSlot : new int[]{4, 5}) {
                ItemStack st = this.equipment.getItem(eqSlot);
                if (matchesGiveRequest(st, key, rawQuery)) {
                    lastName = st.getHoverName().getString();
                    ItemStack toGive = st.copy();
                    this.equipment.setItem(eqSlot, ItemStack.EMPTY);
                    syncEquipmentToEntity();
                    syncGearScore();
                    tossOrGiveToOwner(owner, toGive);
                    given += toGive.getCount();
                    break;
                }
            }
        }
        this.inventory.setChanged();
        syncSafeFoodCount();
        return new GiveItemResult(given > 0, true, lastName, given);
    }

    private void tickGiveItem(Player owner) {
        if (this.giveItemApproachTicks-- <= 0) {
            chat(owner, GregSpeech.giveItemBlocked());
            this.mode = Mode.FOLLOW;
            return;
        }
        if (this.distanceToSqr(owner) > 12.25) {
            NavStatus status = navigateTowardTarget(owner.blockPosition(), 2, 1.25);
            if (status == NavStatus.BLOCKED) {
                chat(owner, GregSpeech.giveItemBlocked());
                this.mode = Mode.FOLLOW;
            }
            return;
        }
        this.getNavigation().stop();
        GiveItemResult res = extractAndGiveItems(owner, this.giveItemKey, this.giveItemRaw, this.giveItemAmount);
        if (res.found()) {
            chat(owner, GregSpeech.giveItemDone(res.itemLabel(), res.count()));
        } else {
            chat(owner, GregSpeech.giveItemNotFound(res.itemLabel()));
        }
        if (!runQueuedTaskIfAny(owner)) {
            this.mode = Mode.FOLLOW;
        }
    }

    // =========================================================================
    // ЯВНАЯ ЭКИПИРОВКА ПО КОМАНДЕ ИГРОКА (СТРОГО НЕ АВТОМАТИЧЕСКАЯ!)
    // =========================================================================

    public EquipResult equipRequestedItem(Player owner, String rawQuery, String slotHint) {
        String hint = slotHint == null ? "MAINHAND" : slotHint.trim().toUpperCase(java.util.Locale.ROOT);
        if ("UNEQUIP".equalsIgnoreCase(rawQuery)) {
            UnequipResult ur = unequipRequestedItem(owner, "", hint);
            return new EquipResult(ur.ok(), false, true, ur.backpackFull(), ur.itemLabel(),
                    "OFFHAND".equals(hint) ? "левую руку" : "правую руку");
        }

        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.isEmpty()) {
            return new EquipResult(false, false, false, false, "этот предмет", "руку");
        }

        String canonicalKey = GregCommandParser.extractGiveItemKey(query);
        boolean strictModifier = hasEquipModifier(query);

        // Ищем лучший подходящий предмет в рюкзаке
        int bestInvIdx = -1;
        int bestInvScore = Integer.MIN_VALUE;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (st.isEmpty() || isGregWand(st)) continue;
            if (!matchesEquipQuery(st, query, canonicalKey, strictModifier)) continue;
            int score = scoreExplicitEquipCandidate(st, query);
            if (score > bestInvScore) {
                bestInvScore = score;
                bestInvIdx = i;
            }
        }

        // Проверяем, не держит ли Грег подходящий предмет уже в целевом или соседнем слоте
        int preferredHand = "OFFHAND".equals(hint) ? 5 : 4;
        int otherHand = preferredHand == 4 ? 5 : 4;

        ItemStack prefStack = this.equipment.getItem(preferredHand);
        if (!prefStack.isEmpty() && matchesEquipQuery(prefStack, query, canonicalKey, strictModifier)) {
            int prefTargetSlot = resolveEquipTargetSlot(prefStack, hint);
            if (prefTargetSlot == preferredHand) {
                // Если в рюкзаке есть более подходящий/крутой вариант при явном запросе — нет, честно говорим что уже держим
                // (кроме случая когда игрок указал конкретный материал — он уже отфильтрован strictModifier)
                if (bestInvIdx < 0 || !strictModifier) {
                    return new EquipResult(true, true, false, false,
                            prefStack.getHoverName().getString(), describeEquipSlotRu(prefTargetSlot));
                }
            }
        }

        // Проверяем слоты брони, если запрошена броня
        for (int armorIdx = 0; armorIdx < 4; armorIdx++) {
            ItemStack armorSt = this.equipment.getItem(armorIdx);
            if (!armorSt.isEmpty() && matchesEquipQuery(armorSt, query, canonicalKey, strictModifier)) {
                if (resolveEquipTargetSlot(armorSt, hint) == armorIdx && bestInvIdx < 0) {
                    return new EquipResult(true, true, false, false,
                            armorSt.getHoverName().getString(), describeEquipSlotRu(armorIdx));
                }
            }
        }

        // Если подходящий предмет лежит в другой руке (например щит в правой, просят в левую) — меняем руки местами
        ItemStack otherStack = this.equipment.getItem(otherHand);
        if (bestInvIdx < 0 && !otherStack.isEmpty() && matchesEquipQuery(otherStack, query, canonicalKey, strictModifier)) {
            int targetSlot = resolveEquipTargetSlot(otherStack, hint);
            if (targetSlot == 4 || targetSlot == 5) {
                if (targetSlot == otherHand) {
                    return new EquipResult(true, true, false, false,
                            otherStack.getHoverName().getString(), describeEquipSlotRu(targetSlot));
                }
                ItemStack swappedOut = this.equipment.getItem(targetSlot).copy();
                this.equipment.setItem(targetSlot, otherStack.copy());
                this.equipment.setItem(otherHand, swappedOut);
                this.equipment.setChanged();
                syncEquipmentToEntity();
                syncSafeFoodCount();
                syncGearScore();
                return new EquipResult(true, false, false, false,
                        this.equipment.getItem(targetSlot).getHoverName().getString(),
                        describeEquipSlotRu(targetSlot));
            }
        }

        if (bestInvIdx < 0) {
            String label = canonicalKey != null ? describeGiveKeyRu(canonicalKey, query) : query;
            return new EquipResult(false, false, false, false, strictModifier ? query : label, "руку");
        }

        ItemStack invStack = this.inventory.getItem(bestInvIdx);
        int targetSlot = resolveEquipTargetSlot(invStack, hint);
        String slotLabel = describeEquipSlotRu(targetSlot);
        String chosenName = invStack.getHoverName().getString();

        if (targetSlot >= 0 && targetSlot <= 3) {
            ItemStack oldArmor = this.equipment.getItem(targetSlot).copy();
            ItemStack singleNew = invStack.split(1);
            if (invStack.isEmpty()) {
                this.inventory.setItem(bestInvIdx, oldArmor);
            } else if (!oldArmor.isEmpty()) {
                int freeSlot = -1;
                for (int i = 0; i < this.inventory.getContainerSize(); i++) {
                    if (this.inventory.getItem(i).isEmpty()) {
                        freeSlot = i;
                        break;
                    }
                }
                if (freeSlot < 0) {
                    // Возвращаем как было без потери предмета
                    invStack.grow(1);
                    return new EquipResult(false, false, false, true, oldArmor.getHoverName().getString(), slotLabel);
                }
                this.inventory.setItem(freeSlot, oldArmor);
            }
            this.equipment.setItem(targetSlot, singleNew);
        } else {
            ItemStack oldHand = this.equipment.getItem(targetSlot).copy();
            this.equipment.setItem(targetSlot, invStack.copy());
            this.inventory.setItem(bestInvIdx, oldHand);
        }

        this.equipment.setChanged();
        this.inventory.setChanged();
        syncEquipmentToEntity();
        syncSafeFoodCount();
        syncGearScore();
        return new EquipResult(true, false, false, false, chosenName, slotLabel);
    }

    public String describeEquippedForAi() {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            ItemStack st = this.equipment.getItem(i);
            if (!st.isEmpty()) {
                parts.add(st.getHoverName().getString());
            }
        }
        ItemStack off = this.equipment.getItem(5);
        if (!off.isEmpty()) {
            parts.add("лев:" + off.getHoverName().getString());
        }
        return String.join(", ", parts);
    }

    public UnequipResult unequipRequestedItem(Player owner, String rawQuery, String slotHint) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        String hint = slotHint == null ? "AUTO" : slotHint.trim().toUpperCase(java.util.Locale.ROOT);
        String qLow = query.toLowerCase(java.util.Locale.ROOT).replace('ё', 'е');

        boolean removeAllArmor = "ARMOR_ALL".equals(hint)
                || qLow.equals("броня") || qLow.equals("броню") || qLow.equals("всю броню") || qLow.equals("armor");
        boolean removeEverything = "ALL".equals(hint)
                || qLow.equals("все") || qLow.equals("вещи") || qLow.equals("шмот") || qLow.equals("all");

        if (removeAllArmor || removeEverything) {
            int maxSlot = removeEverything ? 5 : 3;
            List<String> removed = new ArrayList<>();
            boolean hitFull = false;
            for (int slot = 0; slot <= maxSlot; slot++) {
                ItemStack st = this.equipment.getItem(slot);
                if (st.isEmpty()) continue;
                int freeSlot = findFirstEmptyBackpackSlot();
                if (freeSlot < 0) {
                    hitFull = true;
                    break;
                }
                removed.add(st.getHoverName().getString());
                this.inventory.setItem(freeSlot, st.copy());
                this.equipment.setItem(slot, ItemStack.EMPTY);
            }
            if (removed.isEmpty()) {
                return hitFull
                        ? new UnequipResult(false, false, true, false, "экипировку")
                        : new UnequipResult(false, false, false, true, query.isEmpty() ? "броню" : query);
            }
            this.equipment.setChanged();
            this.inventory.setChanged();
            syncEquipmentToEntity();
            syncSafeFoodCount();
            syncGearScore();
            return new UnequipResult(true, false, hitFull, false, String.join(", ", removed));
        }

        String canonicalKey = query.isEmpty() ? null : GregCommandParser.extractGiveItemKey(query);
        boolean strictModifier = !query.isEmpty() && hasEquipModifier(query);
        int targetIdx = -1;

        if (query.isEmpty()) {
            int preferred = switch (hint) {
                case "HEAD" -> 0;
                case "CHEST" -> 1;
                case "LEGS" -> 2;
                case "FEET" -> 3;
                case "OFFHAND" -> 5;
                default -> 4;
            };
            if (!this.equipment.getItem(preferred).isEmpty()) {
                targetIdx = preferred;
            } else if ("AUTO".equals(hint) || "MAINHAND".equals(hint)) {
                if (!this.equipment.getItem(5).isEmpty()) {
                    targetIdx = 5;
                }
            }
            if (targetIdx < 0) {
                return new UnequipResult(false, false, false, true, "");
            }
        } else {
            // 1. Точный поиск среди всех 6 слотов экипировки (0..3 броня, 4 правая рука, 5 левая рука)
            for (int slot = 0; slot < 6; slot++) {
                ItemStack st = this.equipment.getItem(slot);
                if (st.isEmpty()) continue;
                if (matchesEquipQuery(st, query, canonicalKey, strictModifier)) {
                    targetIdx = slot;
                    break;
                }
            }
            // 2. Если запрос по слоту (например «ботинки»/«шлем»/«нагрудник»/«поножи»/«щит») и без строгого модификатора
            if (targetIdx < 0) {
                int slotByHint = switch (hint) {
                    case "HEAD" -> 0;
                    case "CHEST" -> 1;
                    case "LEGS" -> 2;
                    case "FEET" -> 3;
                    case "OFFHAND" -> 5;
                    default -> -1;
                };
                if (slotByHint >= 0) {
                    ItemStack st = this.equipment.getItem(slotByHint);
                    if (!st.isEmpty() && (!strictModifier || GregItemCatalog.matchesQuery(st, query))) {
                        targetIdx = slotByHint;
                    }
                }
            }
        }

        if (targetIdx < 0) {
            // Честно проверяем, не лежит ли этот предмет УЖЕ в рюкзаке
            for (int i = 0; i < this.inventory.getContainerSize(); i++) {
                ItemStack st = this.inventory.getItem(i);
                if (st.isEmpty() || isGregWand(st)) continue;
                if (matchesEquipQuery(st, query, canonicalKey, strictModifier)) {
                    return new UnequipResult(false, true, false, false, st.getHoverName().getString());
                }
            }
            return new UnequipResult(false, false, false, true, query);
        }

        ItemStack worn = this.equipment.getItem(targetIdx);
        String wornName = worn.getHoverName().getString();
        int freeSlot = findFirstEmptyBackpackSlot();
        if (freeSlot < 0) {
            return new UnequipResult(false, false, true, false, wornName);
        }
        this.inventory.setItem(freeSlot, worn.copy());
        this.equipment.setItem(targetIdx, ItemStack.EMPTY);
        this.equipment.setChanged();
        this.inventory.setChanged();
        syncEquipmentToEntity();
        syncSafeFoodCount();
        syncGearScore();
        return new UnequipResult(true, false, false, false, wornName);
    }

    private int findFirstEmptyBackpackSlot() {
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            if (this.inventory.getItem(i).isEmpty()) {
                return i;
            }
        }
        return -1;
    }

    private boolean hasEquipModifier(String rawQuery) {
        String n = rawQuery.toLowerCase(java.util.Locale.ROOT).replace('ё', 'е');
        return n.contains("дерев") || n.contains("камен") || n.contains("желез")
                || n.contains("золот") || n.contains("алмаз") || n.contains("незерит")
                || n.contains("медн") || n.contains("кожан") || n.contains("кольчуж")
                || n.contains("черепаш") || n.contains("зачар") || n.contains("wood")
                || n.contains("stone") || n.contains("iron") || n.contains("gold")
                || n.contains("diamond") || n.contains("netherite") || n.contains("leather")
                || n.contains("chainmail");
    }

    private boolean matchesEquipQuery(ItemStack stack, String rawQuery, String canonicalKey, boolean strictModifier) {
        if (strictModifier) {
            return GregItemCatalog.matchesQuery(stack, rawQuery);
        }
        if (GregItemCatalog.matchesQuery(stack, rawQuery)) {
            return true;
        }
        return canonicalKey != null && matchesGiveRequest(stack, canonicalKey, rawQuery);
    }

    private int resolveEquipTargetSlot(ItemStack stack, String slotHint) {
        if ("OFFHAND".equals(slotHint)) {
            return 5;
        }
        if ("MAINHAND".equals(slotHint)) {
            return 4;
        }
        if (stack.is(Items.SHIELD)) {
            return 5;
        }
        if (stack.getItem() instanceof ArmorItem armor) {
            return switch (armor.getEquipmentSlot()) {
                case HEAD -> 0;
                case CHEST -> 1;
                case LEGS -> 2;
                case FEET -> 3;
                default -> 4;
            };
        }
        return 4;
    }

    private String describeEquipSlotRu(int slot) {
        return switch (slot) {
            case 0 -> "слот шлема";
            case 1 -> "слот нагрудника";
            case 2 -> "слот поножей";
            case 3 -> "слот ботинок";
            case 5 -> "левую руку";
            default -> "правую руку";
        };
    }

    private int scoreExplicitEquipCandidate(ItemStack stack, String query) {
        int score = 0;
        String display = stack.getHoverName().getString().toLowerCase(java.util.Locale.ROOT);
        String q = query.toLowerCase(java.util.Locale.ROOT).trim();
        if (display.contains(q)) {
            score += 500;
        }
        if (stack.isEnchanted()) {
            score += 250;
        }
        if (stack.isDamageableItem()) {
            score += Math.min(2000, stack.getMaxDamage());
            int rem = stack.getMaxDamage() - stack.getDamageValue();
            score += Math.min(200, rem / 10);
        }
        score += Math.round(scoreAuxItem(stack) * 10.0f);
        return score;
    }

    private boolean tickMutualAid(Player owner) {
        if (this.mutualAidApproaching) {
            if (!owner.isAlive() || owner.getHealth() > 6.0f
                    || this.mutualAidApproachTicks-- <= 0
                    || this.distanceToSqr(owner) > 400.0
                    || !hasSafeFoodInBackpack()) {
                this.mutualAidApproaching = false;
                return false;
            }
            if (this.distanceToSqr(owner) <= 12.25) {
                deliverMutualAidFood(owner);
                return true;
            }
            navigateTowardTarget(owner.blockPosition(), 2, 1.3);
            return true;
        }
        if (this.tickCount % 10 != 0 || this.mutualAidCooldown > 0) {
            return false;
        }
        if (!owner.isAlive() || owner.isCreative() || owner.isSpectator() || owner.getHealth() > 4.0f) {
            return false;
        }
        if (!hasSafeFoodInBackpack() || this.distanceToSqr(owner) > 256.0) {
            return false;
        }
        if (this.mode == Mode.STAY && this.distanceToSqr(owner) > 36.0) {
            return false;
        }
        if (this.distanceToSqr(owner) <= 12.25) {
            deliverMutualAidFood(owner);
            return true;
        }
        this.mutualAidApproaching = true;
        this.mutualAidApproachTicks = 80;
        return true;
    }

    private void deliverMutualAidFood(Player owner) {
        int bestSlot = -1;
        int bestScore = -1;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (st.isEmpty() || isHarmfulFood(st)) continue;
            FoodProperties food = st.get(DataComponents.FOOD);
            if (food == null) continue;
            int score = food.nutrition();
            if (st.is(Items.GOLDEN_APPLE) || st.is(Items.ENCHANTED_GOLDEN_APPLE)) {
                score = Math.max(1, score - 2); // prefer normal hearty food first
            }
            if (score > bestScore) {
                bestScore = score;
                bestSlot = i;
            }
        }
        this.mutualAidApproaching = false;
        if (bestSlot == -1) return;
        ItemStack src = this.inventory.getItem(bestSlot);
        String name = src.getHoverName().getString();
        int take = Math.min(2, src.getCount());
        ItemStack gift = src.split(take);
        if (src.isEmpty()) {
            this.inventory.setItem(bestSlot, ItemStack.EMPTY);
        }
        this.inventory.setChanged();
        syncSafeFoodCount();
        tossOrGiveToOwner(owner, gift);
        adjustMood(2);
        chat(owner, GregSpeech.mutualAidFood(name));
        this.mutualAidCooldown = 600;
    }

    // =========================================================================
    // ЖИВОЕ ПОВЕДЕНИЕ В ПРОСТОЕ, ДЕЙСТВИЯ ИГРОКА И ЗРИТЕЛЬНЫЙ КОНТАКТ
    // =========================================================================

    private boolean isVoiceEyeContactActive(Player owner) {
        return owner != null
                && this.ownerUuid != null
                && this.distanceToSqr(owner) <= 576.0
                && GregVoiceBridge.isVoiceInteractionActive(this.ownerUuid);
    }

    public void recordOwnerActivity(String kind, BlockPos pos) {
        long now = this.level().getGameTime();
        if (now - this.ownerLastActivityTick > 300L) {
            this.ownerBuildActions = 0;
            this.ownerDigActions = 0;
            this.ownerFarmActions = 0;
        }
        this.ownerLastActivityTick = now;
        if ("BUILD".equals(kind)) {
            this.ownerBuildActions++;
            this.ownerLastBuildTick = now;
            if (pos != null) this.ownerLastBuildPos = pos.immutable();
            this.currentOwnerActivityLabel = "строит";
        } else if ("DIG".equals(kind)) {
            this.ownerDigActions++;
            this.currentOwnerActivityLabel = "копает";
        } else if ("FARM".equals(kind)) {
            this.ownerFarmActions++;
            this.currentOwnerActivityLabel = "на грядках";
        }
    }

    public String getOwnerActivitySummary() {
        long now = this.level().getGameTime();
        if (now - this.ownerLastActivityTick <= 200L && !this.currentOwnerActivityLabel.isEmpty()) {
            return this.currentOwnerActivityLabel;
        }
        if (this.ownerAfkTicks >= 300 && !isRecentlyTalkingWithOwner()) {
            return "стоит без дела";
        }
        return "";
    }

    private void tickIdleBehavior(Player owner, boolean inCombat, boolean eyeContact) {
        if (inCombat || this.awaitingDeliveryChoice || this.isPassenger()) {
            return;
        }
        if (eyeContact) {
            if (this.idleWalkTarget != null) {
                this.getNavigation().stop();
                this.idleWalkTarget = null;
            }
            return;
        }

        long now = this.level().getGameTime();
        boolean ownerBuildingRecently = (now - this.ownerLastBuildTick < 100L) && this.ownerLastBuildPos != null;

        // Не мешаем игроку, если он прямо сейчас строит рядом (только вне STAY)
        if (ownerBuildingRecently && this.mode != Mode.STAY
                && this.distanceToSqr(Vec3.atCenterOf(this.ownerLastBuildPos)) < 6.25) {
            Vec3 away = this.position().subtract(Vec3.atCenterOf(this.ownerLastBuildPos));
            double len = Math.hypot(away.x, away.z);
            if (len > 0.05) {
                BlockPos stepAside = BlockPos.containing(
                        this.getX() + (away.x / len) * 3.0,
                        this.getY(),
                        this.getZ() + (away.z / len) * 3.0
                );
                if (isStandableSpot(stepAside)) {
                    this.getNavigation().moveTo(stepAside.getX() + 0.5, stepAside.getY(), stepAside.getZ() + 0.5, 0.9);
                    this.idleWalkTarget = stepAside;
                    this.idleWalkTimeout = 60;
                }
            }
        }

        if (this.idleLookTicks > 0 && this.idleLookPos != null) {
            this.getLookControl().setLookAt(this.idleLookPos.x, this.idleLookPos.y, this.idleLookPos.z, 20.0f, 20.0f);
        }

        if (this.idleWalkTarget != null) {
            double dSq = this.distanceToSqr(Vec3.atCenterOf(this.idleWalkTarget));
            if (dSq <= 2.25 || this.idleWalkTimeout <= 0) {
                this.getNavigation().stop();
                this.idleWalkTarget = null;
                this.idleLookTicks = 50;
            }
            return;
        }

        if (this.idleBehaviorCooldown-- > 0) {
            return;
        }
        this.idleBehaviorCooldown = 140 + this.random.nextInt(180);

        BlockPos anchor = (this.mode == Mode.STAY && this.stayAnchorPos != null)
                ? this.stayAnchorPos
                : this.blockPosition();
        int maxRadius = (this.mode == Mode.STAY) ? 3 : 5;

        if (this.mode == Mode.STAY && this.stayAnchorPos != null
                && this.blockPosition().distSqr(this.stayAnchorPos) > 16.0) {
            this.getNavigation().moveTo(
                    this.stayAnchorPos.getX() + 0.5,
                    this.stayAnchorPos.getY(),
                    this.stayAnchorPos.getZ() + 0.5,
                    0.9
            );
            this.idleWalkTarget = this.stayAnchorPos;
            this.idleWalkTimeout = 80;
            return;
        }

        BlockPos interest = findNearbyIdleInterestBlock(anchor, maxRadius);
        if (interest != null && this.random.nextFloat() < 0.55f) {
            BlockPos stand = findStandSpotNear(interest, anchor, maxRadius, ownerBuildingRecently ? this.ownerLastBuildPos : null);
            if (stand != null) {
                this.idleLookPos = Vec3.atCenterOf(interest);
                this.idleLookTicks = 80;
                if (this.blockPosition().distSqr(stand) > 2.25) {
                    this.getNavigation().moveTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, 0.85);
                    this.idleWalkTarget = stand;
                    this.idleWalkTimeout = 80;
                }
                return;
            }
        }

        // Просто осматривается вокруг или на игрока
        if (owner != null && this.distanceToSqr(owner) <= 100.0 && this.random.nextBoolean()) {
            this.idleLookPos = owner.getEyePosition();
        } else {
            double ang = this.random.nextDouble() * Math.PI * 2.0;
            this.idleLookPos = new Vec3(
                    this.getX() + Math.cos(ang) * 4.0,
                    this.getEyeY() + (this.random.nextDouble() - 0.5) * 1.2,
                    this.getZ() + Math.sin(ang) * 4.0
            );
        }
        this.idleLookTicks = 50 + this.random.nextInt(40);
    }

    private BlockPos findNearbyIdleInterestBlock(BlockPos anchor, int radius) {
        List<BlockPos> found = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -1; dy <= 2; dy++) {
                    BlockPos p = anchor.offset(dx, dy, dz);
                    Block b = this.level().getBlockState(p).getBlock();
                    if (b instanceof AbstractFurnaceBlock
                            || b instanceof CampfireBlock
                            || b instanceof ChestBlock
                            || b instanceof BarrelBlock
                            || b instanceof CraftingTableBlock
                            || b instanceof BedBlock
                            || b instanceof JukeboxBlock
                            || b instanceof EnchantingTableBlock) {
                        found.add(p.immutable());
                    }
                }
            }
        }
        if (found.isEmpty()) return null;
        return found.get(this.random.nextInt(found.size()));
    }

    private BlockPos findStandSpotNear(BlockPos target, BlockPos anchor, int maxRadius, BlockPos avoidBuildPos) {
        int maxSq = maxRadius * maxRadius;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos cand = target.relative(d);
            for (int dy = 0; dy >= -1; dy--) {
                BlockPos p = cand.offset(0, dy, 0);
                if (p.distSqr(anchor) > maxSq) continue;
                if (avoidBuildPos != null && p.distSqr(avoidBuildPos) < 12.25) continue;
                if (isStandableSpot(p)) {
                    return p.immutable();
                }
            }
        }
        return null;
    }

    private void tickOwnerActivityComments(Player owner, boolean inCombat) {
        if (this.tickCount % 40 != 0) return;
        long now = this.level().getGameTime();
        if (now - this.ownerLastActivityTick > 300L) {
            this.ownerBuildActions = 0;
            this.ownerDigActions = 0;
            this.ownerFarmActions = 0;
            this.currentOwnerActivityLabel = "";
        }
        if (inCombat || this.awaitingDeliveryChoice || isInVoiceConversation() || this.distanceToSqr(owner) > 256.0) {
            return;
        }
        if (this.activityCommentCooldown <= 0) {
            if (this.ownerBuildActions >= 5) {
                this.ownerBuildActions = 0;
                this.activityCommentCooldown = 1100;
                chat(owner, GregSpeech.idleCommentBuilding());
                return;
            }
            if (this.ownerDigActions >= 5) {
                this.ownerDigActions = 0;
                this.activityCommentCooldown = 1100;
                chat(owner, GregSpeech.idleCommentDigging());
                return;
            }
            if (this.ownerFarmActions >= 4) {
                this.ownerFarmActions = 0;
                this.activityCommentCooldown = 1100;
                chat(owner, GregSpeech.idleCommentFarming());
                return;
            }
            if (this.ownerAfkTicks >= 400 && this.ownerAfkTicks < 2000
                    && !isRecentlyTalkingWithOwner()
                    && (this.mode == Mode.STAY || this.mode == Mode.FOLLOW)) {
                this.activityCommentCooldown = 1200;
                chat(owner, GregSpeech.idleCommentIdlePlayer());
                return;
            }
        }
        if (this.coolItemCommentCooldown <= 0) {
            ItemStack hand = owner.getMainHandItem();
            if (isCoolOwnerItem(hand)) {
                this.coolItemCommentCooldown = 1400;
                chat(owner, GregSpeech.idleCommentCoolItem(hand.getHoverName().getString()));
            }
        }
    }

    private boolean isCoolOwnerItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Item item = stack.getItem();
        if (item == Items.ELYTRA || item == Items.TRIDENT || item == Items.TOTEM_OF_UNDYING
                || item == Items.BEACON || item == Items.MACE || item == Items.NETHER_STAR
                || item == Items.DRAGON_EGG) {
            return true;
        }
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        return stack.isEnchanted() && (path.contains("netherite") || path.contains("diamond"));
    }

    // =========================================================================
    // ПУТЕШЕСТВИЯ НА ЛОДКЕ (СТРОГО ПО КОМАНДЕ)
    // =========================================================================

    public BoardBoatResult startBoardBoat(Player owner) {
        if (this.getVehicle() instanceof Boat) {
            return BoardBoatResult.ALREADY_IN;
        }
        List<Boat> boats = this.level().getEntitiesOfClass(
                Boat.class,
                this.getBoundingBox().inflate(20.0),
                Entity::isAlive
        );
        if (boats.isEmpty()) {
            return BoardBoatResult.NO_BOAT;
        }
        List<Boat> free = new ArrayList<>();
        for (Boat b : boats) {
            int maxSeats = (b instanceof ChestBoat) ? 1 : 2;
            if (b.getPassengers().size() < maxSeats) {
                free.add(b);
            }
        }
        if (free.isEmpty()) {
            return BoardBoatResult.NO_SPACE;
        }
        free.sort((a, b) -> {
            boolean aHasOwner = owner != null && a.hasPassenger(owner);
            boolean bHasOwner = owner != null && b.hasPassenger(owner);
            if (aHasOwner != bHasOwner) return aHasOwner ? -1 : 1;
            return Double.compare(this.distanceToSqr(a), this.distanceToSqr(b));
        });
        Boat best = free.get(0);
        if (this.distanceToSqr(best) <= 12.25) {
            mountBoatNow(best);
            return BoardBoatResult.MOUNTED;
        }
        clearCurrentChopTarget();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        this.targetBoatUuid = best.getUUID();
        this.boatApproachTicks = 200;
        this.mode = Mode.BOARD_BOAT;
        resetNavigationState();
        return BoardBoatResult.APPROACHING;
    }

    private void mountBoatNow(Boat boat) {
        this.getNavigation().stop();
        this.allowBoatMount = true;
        try {
            this.startRiding(boat, true);
        } finally {
            this.allowBoatMount = false;
        }
        this.targetBoatUuid = null;
        this.setYRot(boat.getYRot());
        this.setYBodyRot(boat.getYRot());
        this.mode = Mode.STAY;
        this.stayAnchorPos = this.blockPosition().immutable();
    }

    private void tickBoardBoat(Player owner) {
        if (this.targetBoatUuid == null || !(this.level() instanceof ServerLevel sl)) {
            this.mode = Mode.FOLLOW;
            return;
        }
        if (this.boatApproachTicks-- <= 0) {
            chat(owner, GregSpeech.boatBlocked());
            this.mode = Mode.FOLLOW;
            return;
        }
        Entity ent = sl.getEntity(this.targetBoatUuid);
        if (!(ent instanceof Boat boat) || !boat.isAlive()) {
            chat(owner, GregSpeech.boatNotFound());
            this.mode = Mode.FOLLOW;
            return;
        }
        int maxSeats = (boat instanceof ChestBoat) ? 1 : 2;
        if (boat.getPassengers().size() >= maxSeats) {
            chat(owner, GregSpeech.boatNoSpace());
            this.mode = Mode.FOLLOW;
            return;
        }
        if (this.distanceToSqr(boat) <= 12.25) {
            mountBoatNow(boat);
            chat(owner, GregSpeech.boatBoarded());
            return;
        }
        NavStatus status = navigateTowardTarget(boat.blockPosition(), 2, 1.2);
        if (status == NavStatus.BLOCKED) {
            chat(owner, GregSpeech.boatBlocked());
            this.mode = Mode.FOLLOW;
        }
    }

    public boolean leaveBoat(Player owner) {
        if (!this.isPassenger()) {
            return false;
        }
        this.stopRiding();
        this.mode = Mode.FOLLOW;
        return true;
    }

    // =========================================================================
    // КРАФТ ХЛЕБА ИЗ ПШЕНИЦЫ (ПО КОМАНДЕ)
    // =========================================================================

    public int countWheatInBackpack() {
        int total = 0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!st.isEmpty() && st.is(Items.WHEAT)) {
                total += st.getCount();
            }
        }
        return total;
    }

    private BlockPos findNearestCraftingTable(int radius) {
        BlockPos origin = this.blockPosition();
        BlockPos best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -6; dy <= 6; dy++) {
                    BlockPos p = origin.offset(dx, dy, dz);
                    if (isBlacklisted(p)) continue;
                    if (this.level().getBlockState(p).is(Blocks.CRAFTING_TABLE)) {
                        double d = p.distSqr(origin);
                        if (d < bestDistSq) {
                            bestDistSq = d;
                            best = p.immutable();
                        }
                    }
                }
            }
        }
        return best;
    }

    public CraftBreadResult startCraftBread(Player owner) {
        if (countWheatInBackpack() < 3) {
            return CraftBreadResult.NO_WHEAT;
        }
        BlockPos table = findNearestCraftingTable(20);
        if (table == null) {
            return CraftBreadResult.NO_TABLE;
        }
        if (this.isPassenger()) {
            this.stopRiding();
        }
        clearCurrentChopTarget();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        this.craftTablePos = table.immutable();
        this.craftApproachTicks = 240;
        this.mode = Mode.CRAFT_BREAD;
        resetNavigationState();
        return CraftBreadResult.STARTED;
    }

    private void tickCraftBread(Player owner) {
        if (this.craftTablePos == null || !this.level().getBlockState(this.craftTablePos).is(Blocks.CRAFTING_TABLE)) {
            BlockPos found = findNearestCraftingTable(20);
            if (found == null) {
                chat(owner, GregSpeech.craftBreadNoTable());
                this.mode = Mode.FOLLOW;
                return;
            }
            this.craftTablePos = found;
        }
        if (countWheatInBackpack() < 3) {
            chat(owner, GregSpeech.craftBreadNoWheat());
            this.mode = Mode.FOLLOW;
            return;
        }
        if (this.craftApproachTicks-- <= 0) {
            chat(owner, GregSpeech.craftBreadBlocked());
            this.mode = Mode.FOLLOW;
            return;
        }
        if (this.distanceToSqr(Vec3.atCenterOf(this.craftTablePos)) > 9.0) {
            NavStatus status = navigateTowardTarget(this.craftTablePos, 2, 1.2);
            if (status == NavStatus.BLOCKED) {
                blacklistBlock(this.craftTablePos);
                chat(owner, GregSpeech.craftBreadBlocked());
                this.mode = Mode.FOLLOW;
            }
            return;
        }

        this.getNavigation().stop();
        this.getLookControl().setLookAt(
                this.craftTablePos.getX() + 0.5,
                this.craftTablePos.getY() + 0.5,
                this.craftTablePos.getZ() + 0.5
        );
        this.swing(InteractionHand.MAIN_HAND);

        int wheat = countWheatInBackpack();
        int loaves = wheat / 3;
        int toConsume = loaves * 3;
        for (int i = 0; i < this.inventory.getContainerSize() && toConsume > 0; i++) {
            ItemStack st = this.inventory.getItem(i);
            if (!st.isEmpty() && st.is(Items.WHEAT)) {
                int take = Math.min(toConsume, st.getCount());
                st.shrink(take);
                toConsume -= take;
                if (st.isEmpty()) {
                    this.inventory.setItem(i, ItemStack.EMPTY);
                }
            }
        }
        int remainingToAdd = loaves;
        while (remainingToAdd > 0) {
            int batch = Math.min(64, remainingToAdd);
            addToBackpackOrDrop(new ItemStack(Items.BREAD, batch));
            remainingToAdd -= batch;
        }
        if (!this.executingQueuedStep) {
            this.taskCollectedItems.clear();
        }
        this.taskCollectedItems.add(Items.BREAD);
        this.inventory.setChanged();
        syncSafeFoodCount();
        this.playSound(SoundEvents.VILLAGER_WORK_FARMER, 0.9f, 1.05f);
        this.playSound(SoundEvents.ITEM_PICKUP, 0.7f, 1.0f);
        this.craftTablePos = null;
        finishTaskWithDelivery(owner, GregSpeech.craftBreadDone(loaves));
    }

    private ItemStack insertIntoContainer(Container target, ItemStack stack) {
        int size = target.getContainerSize();
        for (int i = 0; i < size && !stack.isEmpty(); i++) {
            ItemStack slot = target.getItem(i);
            if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, stack)) {
                int space = Math.min(target.getMaxStackSize(), slot.getMaxStackSize()) - slot.getCount();
                if (space > 0) {
                    int moved = Math.min(space, stack.getCount());
                    slot.grow(moved);
                    stack.shrink(moved);
                }
            }
        }
        for (int i = 0; i < size && !stack.isEmpty(); i++) {
            if (target.getItem(i).isEmpty() && target.canPlaceItem(i, stack)) {
                int moved = Math.min(target.getMaxStackSize(), stack.getCount());
                target.setItem(i, stack.split(moved));
            }
        }
        return stack;
    }

    private int transferLootToPlayer(Player player) {
        int remainingStacks = 0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack stack = this.inventory.getItem(i);
            if (!shouldDeliverStack(stack)) continue;

            ItemStack copy = stack.copy();
            player.getInventory().add(copy);
            this.inventory.setItem(i, copy);
            if (!copy.isEmpty()) {
                remainingStacks++;
            }
        }
        this.inventory.setChanged();
        syncSafeFoodCount();
        return remainingStacks;
    }

    // =========================================================================
    // ПОИСК НАСТОЯЩИХ ДЕРЕВЬЕВ
    // =========================================================================

    private boolean wantedLog(BlockState state, String wood) {
        if (wood == null || wood.isBlank()) {
            return state.is(BlockTags.LOGS);
        }
        return switch (wood) {
            case "birch" -> state.is(Blocks.BIRCH_LOG);
            case "oak" -> state.is(Blocks.OAK_LOG);
            case "spruce" -> state.is(Blocks.SPRUCE_LOG);
            case "jungle" -> state.is(Blocks.JUNGLE_LOG);
            case "acacia" -> state.is(Blocks.ACACIA_LOG);
            case "dark_oak" -> state.is(Blocks.DARK_OAK_LOG);
            case "mangrove" -> state.is(Blocks.MANGROVE_LOG);
            case "cherry" -> state.is(Blocks.CHERRY_LOG);
            default -> state.is(BlockTags.LOGS);
        };
    }

    private List<BlockPos> collectTreeLogs(BlockPos startPos, int maxLogs) {
        return collectTreeLogs(startPos, maxLogs, null);
    }

    private BlockPos findTreeStandPos(BlockPos trunkBottom) {
        BlockPos best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) continue;
                for (int dy = -2; dy <= 1; dy++) {
                    BlockPos cand = trunkBottom.offset(dx, dy, dz);
                    if (!this.level().hasChunkAt(cand)) continue;
                    if (this.level().getBlockState(cand.below()).is(BlockTags.LEAVES)) continue;
                    if (!isStandableSpot(cand)) continue;
                    double d = cand.distSqr(this.blockPosition());
                    if (d < bestDistSq) {
                        bestDistSq = d;
                        best = cand;
                    }
                }
            }
        }
        return best != null ? best : trunkBottom;
    }

    private List<BlockPos> collectTreeLogs(BlockPos startPos, int maxLogs, String wood) {
        List<BlockPos> result = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        if (!this.level().hasChunkAt(startPos)) return result;
        BlockState seedState = this.level().getBlockState(startPos);
        if (!wantedLog(seedState, wood)) return result;
        Block seedBlock = seedState.getBlock();

        queue.add(startPos);
        visited.add(startPos);

        while (!queue.isEmpty() && result.size() < maxLogs) {
            BlockPos pos = queue.poll();
            if (!this.level().hasChunkAt(pos) || !this.level().getBlockState(pos).is(seedBlock)) {
                continue;
            }
            result.add(pos);

            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos next = pos.offset(dx, dy, dz);
                        if (next.getY() < startPos.getY() - 1) continue;
                        if (Math.abs(next.getX() - startPos.getX()) > 4
                                || Math.abs(next.getZ() - startPos.getZ()) > 4) {
                            continue;
                        }
                        if (!visited.contains(next) && this.level().hasChunkAt(next)
                                && this.level().getBlockState(next).is(seedBlock)) {
                            visited.add(next);
                            queue.add(next);
                        }
                    }
                }
            }
        }
        return result;
    }

    private boolean isNaturalTree(List<BlockPos> logs) {
        if (logs.isEmpty()) return false;

        Set<BlockPos> countedLeaves = new HashSet<>();
        for (BlockPos logPos : logs) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos neighbor = logPos.offset(dx, dy, dz);
                        if (!this.level().hasChunkAt(neighbor) || countedLeaves.contains(neighbor)) continue;

                        BlockState state = this.level().getBlockState(neighbor);
                        if (state.is(BlockTags.LEAVES)) {
                            boolean isPersistent = state.hasProperty(LeavesBlock.PERSISTENT)
                                    && state.getValue(LeavesBlock.PERSISTENT);
                            if (!isPersistent) {
                                countedLeaves.add(neighbor);
                                if (countedLeaves.size() >= MIN_NATURAL_LEAVES) {
                                    return true;
                                }
                            }
                        }
                    }
                }
            }
        }
        return false;
    }

    // Scan nearby first, then extend the search without a 200k-cell single tick.
    private BlockPos findNearestLog(int radius) {
        if (this.treeOrigin == null || this.treeOrigin.distSqr(this.blockPosition()) > 256) {
            this.treeOrigin = this.blockPosition();
            this.treeRange = Math.min(12, radius);
            this.treeCursor = 0;
            this.treeBest = null;
        }
        int width = 2 * this.treeRange + 1;
        int end = width * width * 19;
        Set<BlockPos> checkedBottoms = new HashSet<>();
        for (int budget = 4096; budget > 0 && this.treeCursor < end; budget--) {
            int index = this.treeCursor++;
            int column = index / 19;
            BlockPos pos = this.treeOrigin.offset(column % width - this.treeRange, index % 19 - 6, column / width - this.treeRange);
            if (!this.level().hasChunkAt(pos) || isBlacklisted(pos)
                    || !wantedLog(this.level().getBlockState(pos), this.woodFilter)) {
                continue;
            }
            BlockPos bottom = getTrunkBottom(pos);
            if (!checkedBottoms.add(bottom) || isBlacklisted(bottom)
                    || (this.treeBest != null && bottom.distSqr(this.treeOrigin) >= this.treeBest.distSqr(this.treeOrigin))) {
                continue;
            }
            if (isNaturalTree(collectTreeLogs(bottom, 96, this.woodFilter))) {
                this.treeBest = bottom;
            } else {
                blacklistBlock(bottom);
            }
            budget -= 1024;
        }
        if (this.treeCursor < end) return null;
        if (this.treeBest != null && this.level().hasChunkAt(this.treeBest)
                && wantedLog(this.level().getBlockState(this.treeBest), this.woodFilter)
                && isNaturalTree(collectTreeLogs(this.treeBest, 96, this.woodFilter))) {
            BlockPos found = this.treeBest;
            this.treeOrigin = null;
            this.treeBest = null;
            this.treeCursor = 0;
            return found;
        }
        this.treeBest = null;
        if (this.treeRange < radius) {
            this.treeRange = radius;
            this.treeCursor = 0;
        } else {
            this.treeOrigin = null;
        }
        return null;
    }

    private BlockPos getTrunkBottom(BlockPos logPos) {
        BlockPos bottom = logPos;
        int minY = this.level().getMinBuildHeight();
        for (int steps = 0; steps < 64 && bottom.getY() > minY; steps++) {
            BlockPos below = bottom.below();
            if (!this.level().hasChunkAt(below) || !wantedLog(this.level().getBlockState(below), this.woodFilter)) {
                break;
            }
            bottom = below;
        }
        return bottom;
    }

    // =========================================================================
    // СОХРАНЕНИЕ NBT С ТОЧНЫМИ ИНДЕКСАМИ СЛОТОВ И НАСТРОЕНИЕМ
    // =========================================================================

    private ListTag saveContainerWithSlots(SimpleContainer container) {
        ListTag list = new ListTag();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (!stack.isEmpty()) {
                CompoundTag itemTag = new CompoundTag();
                itemTag.putByte("Slot", (byte) i);
                list.add(stack.save(this.registryAccess(), itemTag));
            }
        }
        return list;
    }

    private void loadContainerWithSlots(SimpleContainer container, ListTag list, boolean fallbackToBackpack) {
        container.clearContent();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag itemTag = list.getCompound(i);
            ItemStack stack = ItemStack.parse(this.registryAccess(), itemTag).orElse(ItemStack.EMPTY);
            if (stack.isEmpty()) continue;

            if (itemTag.contains("Slot", Tag.TAG_ANY_NUMERIC)) {
                int slot = itemTag.getByte("Slot") & 255;
                if (slot < container.getContainerSize()) {
                    container.setItem(slot, stack);
                }
            } else if (fallbackToBackpack) {
                this.inventory.addItem(stack);
            } else {
                container.addItem(stack);
            }
        }
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.routine != null) {
            tag.putString("GregRoutine", this.routine.action().name());
            tag.putInt("GregRoutineCount", this.routine.amount());
            if (this.routine.textA() != null && !this.routine.textA().isBlank()) {
                tag.putString("GregRoutineWood", this.routine.textA());
                if ("birch".equals(this.routine.textA())) {
                    tag.putBoolean("GregRoutineBirch", true);
                }
            }
        }
        if (this.ownerUuid != null) {
            tag.putUUID("OwnerUUID", this.ownerUuid);
        }
        tag.putString("GregMode", this.mode.name());
        tag.putString("GregDeliveryMode", this.deliveryMode.name());
        tag.putInt("GregMood", this.mood);
        if (this.linkedChestPos != null) {
            tag.putInt("ChestX", this.linkedChestPos.getX());
            tag.putInt("ChestY", this.linkedChestPos.getY());
            tag.putInt("ChestZ", this.linkedChestPos.getZ());
        }
        saveCategoryChests(tag);
        if (this.homePos != null) {
            tag.putInt("HomeX", this.homePos.getX());
            tag.putInt("HomeY", this.homePos.getY());
            tag.putInt("HomeZ", this.homePos.getZ());
            if (this.homeDimension != null) {
                tag.putString("HomeDim", this.homeDimension.toString());
            }
        }
        saveFurnaceAndZone(tag);
        tag.putInt("StatTrees", this.treesChoppedTotal);
        tag.putInt("StatMobs", this.mobsKilledTotal);
        tag.putInt("StatFish", this.fishCaughtTotal);
        tag.putInt("StatFood", this.foodHuntedTotal);
        tag.putInt("StatOres", this.oresMinedTotal);
        tag.putInt("StatCrops", this.cropsHarvestedTotal);
        tag.putBoolean("GregAutoTorches", this.autoTorchesEnabled);
        tag.putInt("StatOwnerHits", this.ownerHitsCount);
        tag.putInt("StatGregDeaths", this.gregDeathsCount);
        tag.putInt("StatOwnerDeaths", this.ownerDeathsSeen);
        tag.putInt("StatOwnerCheats", this.ownerCheatsCount);
        CompoundTag traitsTag = new CompoundTag();
        for (RelationshipTrait t : RelationshipTrait.values()) {
            if (t == RelationshipTrait.NONE) continue;
            int v = this.hiddenTraits.getOrDefault(t, 0);
            if (v > 0) traitsTag.putInt(t.name(), v);
        }
        tag.put("GregTraits", traitsTag);
        if (this.lastDeathPos != null) {
            tag.putInt("LastDeathX", this.lastDeathPos.getX());
            tag.putInt("LastDeathY", this.lastDeathPos.getY());
            tag.putInt("LastDeathZ", this.lastDeathPos.getZ());
            if (this.lastDeathDim != null) tag.putString("LastDeathDim", this.lastDeathDim);
        }
        if (this.lastPoiPos != null && this.lastPoiType != null) {
            tag.putInt("LastPoiX", this.lastPoiPos.getX());
            tag.putInt("LastPoiY", this.lastPoiPos.getY());
            tag.putInt("LastPoiZ", this.lastPoiPos.getZ());
            tag.putString("LastPoiType", this.lastPoiType);
            if (this.lastPoiDim != null) tag.putString("LastPoiDim", this.lastPoiDim);
        }
        tag.put("GregEchoSpots", saveEchoSpots());
        tag.put("GregWaypoints", saveWaypoints());
        tag.put("GregReminders", saveReminders());
        tag.put("GregMemoryFacts", saveMemoryFacts());
        tag.put("GregEquipment", saveContainerWithSlots(this.equipment));
        tag.put("GregInventory", saveContainerWithSlots(this.inventory));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        int amountSaved = Math.max(1, Math.min(512, tag.getInt("GregRoutineCount")));
        int farmAmountSaved = Math.max(0, Math.min(512, tag.getInt("GregRoutineCount")));
        String savedWood = tag.contains("GregRoutineWood")
                ? tag.getString("GregRoutineWood")
                : (tag.getBoolean("GregRoutineBirch") ? "birch" : null);
        this.routine = switch (tag.getString("GregRoutine")) {
            case "FISH" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.FISH, amountSaved);
            case "CHOP_WOOD" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.CHOP_WOOD,
                    amountSaved, (savedWood == null || savedWood.isBlank()) ? null : savedWood, null);
            case "FARM" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.FARM,
                    farmAmountSaved, (savedWood == null || savedWood.isBlank()) ? "ANY" : savedWood, null);
            default -> null;
        };
        if (tag.hasUUID("OwnerUUID")) {
            this.ownerUuid = tag.getUUID("OwnerUUID");
        }
        if (tag.contains("GregMode")) {
            try {
                Mode loaded = Mode.valueOf(tag.getString("GregMode"));
                this.mode = (loaded == Mode.CHOP_WOOD || loaded == Mode.DELIVERING || loaded == Mode.FISH
                        || loaded == Mode.HUNT_FOOD || loaded == Mode.MINE_ORE || loaded == Mode.SMELT
                        || loaded == Mode.BUILD || loaded == Mode.FARM || loaded == Mode.GO_HOME
                        || loaded == Mode.GO_CONTEXT_POS || loaded == Mode.PICKUP_ITEM
                        || loaded == Mode.GIVE_ITEM || loaded == Mode.BOARD_BOAT || loaded == Mode.CRAFT_BREAD
                        || loaded == Mode.COLLECT_DROPS)
                        ? Mode.FOLLOW
                        : loaded;
            } catch (IllegalArgumentException ignored) {
                this.mode = Mode.FOLLOW;
            }
        }
        if (tag.contains("GregDeliveryMode")) {
            try {
                this.deliveryMode = DeliveryMode.valueOf(tag.getString("GregDeliveryMode"));
            } catch (IllegalArgumentException ignored) {
                this.deliveryMode = DeliveryMode.ASK;
            }
        }
        if (tag.contains("GregMood")) {
            this.mood = Math.max(-100, Math.min(100, tag.getInt("GregMood")));
        }
        if (tag.contains("ChestX") && tag.contains("ChestY") && tag.contains("ChestZ")) {
            this.linkedChestPos = new BlockPos(tag.getInt("ChestX"), tag.getInt("ChestY"), tag.getInt("ChestZ"));
        }
        loadCategoryChests(tag);
        if (tag.contains("HomeX") && tag.contains("HomeY") && tag.contains("HomeZ")) {
            this.homePos = new BlockPos(tag.getInt("HomeX"), tag.getInt("HomeY"), tag.getInt("HomeZ"));
            this.homeDimension = tag.contains("HomeDim")
                    ? ResourceLocation.tryParse(tag.getString("HomeDim"))
                    : null;
        }
        loadFurnaceAndZone(tag);
        this.treesChoppedTotal = tag.getInt("StatTrees");
        this.mobsKilledTotal = tag.getInt("StatMobs");
        this.fishCaughtTotal = tag.getInt("StatFish");
        this.foodHuntedTotal = tag.getInt("StatFood");
        this.oresMinedTotal = tag.getInt("StatOres");
        this.cropsHarvestedTotal = tag.getInt("StatCrops");
        this.autoTorchesEnabled = !tag.contains("GregAutoTorches") || tag.getBoolean("GregAutoTorches");
        this.ownerHitsCount = tag.getInt("StatOwnerHits");
        this.gregDeathsCount = tag.getInt("StatGregDeaths");
        this.ownerDeathsSeen = tag.getInt("StatOwnerDeaths");
        this.ownerCheatsCount = tag.getInt("StatOwnerCheats");
        if (tag.contains("GregTraits", Tag.TAG_COMPOUND)) {
            loadTraitsFromTag(tag.getCompound("GregTraits"));
        }
        if (tag.contains("LastDeathX") && tag.contains("LastDeathY") && tag.contains("LastDeathZ")) {
            this.lastDeathPos = new BlockPos(tag.getInt("LastDeathX"), tag.getInt("LastDeathY"), tag.getInt("LastDeathZ"));
            this.lastDeathDim = tag.contains("LastDeathDim") ? tag.getString("LastDeathDim") : null;
        }
        if (tag.contains("LastPoiX") && tag.contains("LastPoiY") && tag.contains("LastPoiZ") && tag.contains("LastPoiType")) {
            this.lastPoiPos = new BlockPos(tag.getInt("LastPoiX"), tag.getInt("LastPoiY"), tag.getInt("LastPoiZ"));
            this.lastPoiType = tag.getString("LastPoiType");
            this.lastPoiDim = tag.contains("LastPoiDim") ? tag.getString("LastPoiDim") : null;
        }
        if (tag.contains("GregEchoSpots", Tag.TAG_LIST)) {
            loadEchoSpots(tag.getList("GregEchoSpots", Tag.TAG_COMPOUND));
        }
        if (tag.contains("GregWaypoints", Tag.TAG_LIST)) {
            loadWaypoints(tag.getList("GregWaypoints", Tag.TAG_COMPOUND));
        }
        if (tag.contains("GregReminders", Tag.TAG_LIST)) {
            loadReminders(tag.getList("GregReminders", Tag.TAG_COMPOUND));
        }
        if (tag.contains("GregMemoryFacts", Tag.TAG_LIST)) {
            loadMemoryFacts(tag.getList("GregMemoryFacts", Tag.TAG_STRING));
        }
        if (tag.contains("GregInventory", Tag.TAG_LIST)) {
            loadContainerWithSlots(this.inventory, tag.getList("GregInventory", Tag.TAG_COMPOUND), false);
            syncSafeFoodCount();
        }
        if (tag.contains("GregEquipment", Tag.TAG_LIST)) {
            this.syncingEquipment = true;
            try {
                loadContainerWithSlots(this.equipment, tag.getList("GregEquipment", Tag.TAG_COMPOUND), true);
            } finally {
                this.syncingEquipment = false;
            }
            syncEquipmentToEntity();
            syncGearScore();
        }
    }

    private ListTag saveEchoSpots() {
        ListTag list = new ListTag();
        for (EchoSpot spot : this.echoSpots) {
            CompoundTag t = new CompoundTag();
            t.putInt("X", spot.pos.getX());
            t.putInt("Y", spot.pos.getY());
            t.putInt("Z", spot.pos.getZ());
            t.putString("Dim", spot.dim);
            t.putString("Kind", spot.kind);
            t.putBoolean("Left", spot.playerLeftArea);
            t.putLong("Tick", spot.lastCommentTick);
            list.add(t);
        }
        return list;
    }

    private void loadEchoSpots(ListTag list) {
        this.echoSpots.clear();
        for (int i = 0; i < list.size() && this.echoSpots.size() < 5; i++) {
            CompoundTag t = list.getCompound(i);
            BlockPos pos = new BlockPos(t.getInt("X"), t.getInt("Y"), t.getInt("Z"));
            String dim = t.getString("Dim");
            String kind = t.getString("Kind");
            boolean left = t.getBoolean("Left");
            long tick = t.getLong("Tick");
            this.echoSpots.add(new EchoSpot(pos, dim, kind, left, tick));
        }
    }

    private void loadTraitsFromTag(CompoundTag traitsTag) {
        this.hiddenTraits.clear();
        for (RelationshipTrait t : RelationshipTrait.values()) {
            if (t == RelationshipTrait.NONE) continue;
            if (traitsTag.contains(t.name())) {
                this.hiddenTraits.put(t, Math.max(0, traitsTag.getInt(t.name())));
            }
        }
    }

    // =========================================================================
    // ИМЕНОВАННЫЕ МЕТКИ, ДОСТУП К КОНТЕЙНЕРАМ И ОСВЕДОМЛЁННОСТЬ О МИРЕ
    // =========================================================================

    public SimpleContainer getBackpackContainer() {
        return this.inventory;
    }

    public Container getContainerAtPublic(BlockPos pos) {
        return pos == null ? null : getContainerAt(pos);
    }

    public Map<ChestCategory, BlockPos> getAllBoundChests() {
        Map<ChestCategory, BlockPos> map = new EnumMap<>(ChestCategory.class);
        if (this.linkedChestPos != null) {
            map.put(ChestCategory.GENERAL, this.linkedChestPos);
        }
        map.putAll(this.categoryChests);
        return map;
    }

    public boolean saveWaypoint(String rawName, BlockPos pos, String dim) {
        if (rawName == null || rawName.isBlank() || pos == null || dim == null) return false;
        String cleanName = rawName.trim();
        String key = GregItemLexicon.normalize(cleanName);
        if (key.isEmpty()) return false;
        if (!this.namedWaypoints.containsKey(key) && this.namedWaypoints.size() >= 15) {
            return false;
        }
        this.namedWaypoints.put(key, new Waypoint(cleanName, pos.immutable(), dim));
        return true;
    }

    public Waypoint findWaypoint(String rawName) {
        if (rawName == null || rawName.isBlank() || this.namedWaypoints.isEmpty()) return null;
        String key = GregItemLexicon.normalize(rawName);
        if (key.isEmpty()) return null;
        Waypoint exact = this.namedWaypoints.get(key);
        if (exact != null) return exact;
        String stem = GregItemLexicon.ruStem(key);
        for (var e : this.namedWaypoints.entrySet()) {
            if (e.getKey().startsWith(stem) || stem.startsWith(GregItemLexicon.ruStem(e.getKey()))
                    || e.getKey().contains(key) || key.contains(e.getKey())) {
                return e.getValue();
            }
        }
        return null;
    }

    public List<Waypoint> getNamedWaypoints() {
        return new ArrayList<>(this.namedWaypoints.values());
    }

    public String getWaypointsSummaryForAi() {
        if (this.namedWaypoints.isEmpty()) return "";
        List<String> names = new ArrayList<>();
        for (Waypoint wp : this.namedWaypoints.values()) {
            names.add(wp.name());
            if (names.size() >= 6) break;
        }
        return String.join(",", names);
    }

    private ListTag saveWaypoints() {
        ListTag list = new ListTag();
        for (Waypoint wp : this.namedWaypoints.values()) {
            CompoundTag t = new CompoundTag();
            t.putString("Name", wp.name());
            t.putInt("X", wp.pos().getX());
            t.putInt("Y", wp.pos().getY());
            t.putInt("Z", wp.pos().getZ());
            t.putString("Dim", wp.dim());
            list.add(t);
        }
        return list;
    }

    private void loadWaypoints(ListTag list) {
        this.namedWaypoints.clear();
        for (int i = 0; i < list.size() && this.namedWaypoints.size() < 15; i++) {
            CompoundTag t = list.getCompound(i);
            String name = t.getString("Name");
            String dim = t.getString("Dim");
            if (name.isBlank() || dim.isBlank()) continue;
            BlockPos pos = new BlockPos(t.getInt("X"), t.getInt("Y"), t.getInt("Z"));
            String key = GregItemLexicon.normalize(name);
            if (!key.isEmpty()) {
                this.namedWaypoints.put(key, new Waypoint(name, pos, dim));
            }
        }
    }

    public String getActiveStructureLabel() { return this.activeStructureLabel; }
    public String getNearbyJukeboxSong() { return this.nearbyJukeboxSong; }

    public boolean canCommentAdvancement() { return this.advancementCommentCooldown <= 0; }
    public void resetAdvancementCommentCooldown() { this.advancementCommentCooldown = 160; }

    private boolean shouldWaitAsGuide(Player owner) {
        if (!this.guideWaitEnabled || owner == null || !owner.isAlive()) {
            return false;
        }
        double distSq = this.distanceToSqr(owner);
        if (distSq > 225.0) {
            this.getNavigation().stop();
            this.getLookControl().setLookAt(owner, 30.0f, 30.0f);
            if (this.guideWaitAnnounceCooldown <= 0) {
                chat(owner, GregSpeech.guideWaitForOwner());
                this.guideWaitAnnounceCooldown = 360;
            }
            this.guideWaitingTicks++;
            if (this.guideWaitingTicks > 1200) {
                this.guideWaitEnabled = false;
            }
            return true;
        }
        if (distSq <= 100.0) {
            this.guideWaitingTicks = 0;
        }
        return false;
    }

    public boolean addReminder(int seconds, String text) {
        if (this.activeReminders.size() >= 5) {
            return false;
        }
        int clampedSec = Math.max(5, Math.min(3600, seconds));
        String note = (text == null || text.isBlank()) ? "время вышло" : text.trim();
        this.activeReminders.add(new GregReminder(clampedSec * 20, note));
        return true;
    }

    private void tickReminders(Player owner) {
        if (this.activeReminders.isEmpty()) return;
        for (int i = this.activeReminders.size() - 1; i >= 0; i--) {
            GregReminder r = this.activeReminders.get(i);
            r.ticksLeft--;
            if (r.ticksLeft <= 0) {
                this.activeReminders.remove(i);
                this.playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.0f, 1.15f);
                this.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f, 1.0f);
                if (owner != null) {
                    announceTaskOrReminder(owner, GregSpeech.reminderRing(r.text),
                            "Сработала напоминалка игрока: «" + r.text + "».");
                }
            }
        }
    }

    private ListTag saveReminders() {
        ListTag list = new ListTag();
        for (GregReminder r : this.activeReminders) {
            CompoundTag t = new CompoundTag();
            t.putInt("Ticks", Math.max(20, r.ticksLeft));
            t.putString("Text", r.text);
            list.add(t);
        }
        return list;
    }

    private void loadReminders(ListTag list) {
        this.activeReminders.clear();
        for (int i = 0; i < list.size() && this.activeReminders.size() < 5; i++) {
            CompoundTag t = list.getCompound(i);
            int ticks = Math.max(20, t.getInt("Ticks"));
            String text = t.getString("Text");
            if (!text.isBlank()) {
                this.activeReminders.add(new GregReminder(ticks, text));
            }
        }
    }

    public int startCollectDrops(Player owner) {
        if (this.isPassenger()) {
            this.stopRiding();
        }
        List<ItemEntity> drops = findCollectibleDrops(owner, 12.0);
        if (drops.isEmpty()) {
            return 0;
        }
        clearCurrentChopTarget();
        clearFishingState();
        clearHuntingState();
        clearMiningState();
        clearSmeltAndBuildState();
        clearFarmState();
        this.collectSkipped.clear();
        this.collectTotalPicked = 0;
        this.collectCurrentUuid = null;
        this.collectApproachTicks = 0;
        this.mode = Mode.COLLECT_DROPS;
        resetNavigationState();
        return drops.size();
    }

    private List<ItemEntity> findCollectibleDrops(Player owner, double radius) {
        AABB box = (owner != null ? owner.getBoundingBox() : this.getBoundingBox()).inflate(radius);
        List<ItemEntity> list = new ArrayList<>(this.level().getEntitiesOfClass(
                ItemEntity.class,
                box,
                e -> e.isAlive() && !e.getItem().isEmpty()
                        && !isGregWand(e.getItem())
                        && !this.collectSkipped.contains(e.getUUID())
        ));
        list.sort(Comparator.comparingDouble(this::distanceToSqr));
        return list;
    }

    private void tickCollectDrops(Player owner) {
        if (!(this.level() instanceof ServerLevel sl)) {
            this.mode = Mode.FOLLOW;
            return;
        }
        ItemEntity target = null;
        if (this.collectCurrentUuid != null) {
            Entity e = sl.getEntity(this.collectCurrentUuid);
            if (e instanceof ItemEntity ie && ie.isAlive() && !ie.getItem().isEmpty() && !isGregWand(ie.getItem())) {
                target = ie;
            } else {
                this.collectCurrentUuid = null;
            }
        }
        if (target == null) {
            List<ItemEntity> remaining = findCollectibleDrops(owner, 14.0);
            if (remaining.isEmpty()) {
                announceTaskOrReminder(owner, GregSpeech.collectDropsDone(this.collectTotalPicked),
                        "Сбор лута завершён: подобрал " + this.collectTotalPicked + " шт.");
                if (!runQueuedTaskIfAny(owner)) {
                    this.mode = Mode.FOLLOW;
                }
                return;
            }
            target = remaining.get(0);
            this.collectCurrentUuid = target.getUUID();
            this.collectApproachTicks = 140;
            resetNavigationState();
        }

        if (this.distanceToSqr(target) > 6.25) {
            if (this.collectApproachTicks-- <= 0) {
                this.collectSkipped.add(target.getUUID());
                this.collectCurrentUuid = null;
                return;
            }
            NavStatus status = navigateTowardTarget(target.blockPosition(), 1, 1.25);
            if (status == NavStatus.BLOCKED) {
                this.collectSkipped.add(target.getUUID());
                this.collectCurrentUuid = null;
            }
            return;
        }

        // Insert ONLY into backpack (never auto-equip armor/sword/pickaxe/axe!)
        ItemStack stack = target.getItem().copy();
        int before = stack.getCount();
        ItemStack rem = this.inventory.addItem(stack);
        int taken = before - rem.getCount();
        this.collectTotalPicked += taken;
        this.inventory.setChanged();
        syncSafeFoodCount();
        if (taken > 0) {
            this.playSound(SoundEvents.ITEM_PICKUP, 0.7f, 1.0f);
            this.swing(InteractionHand.MAIN_HAND);
        }
        if (!rem.isEmpty()) {
            target.setItem(rem);
            chat(owner, GregSpeech.collectDropsFull(this.collectTotalPicked));
            this.mode = Mode.FOLLOW;
            return;
        }
        target.discard();
        this.collectCurrentUuid = null;
    }

    private void tickWorldAwareness(Player owner, boolean inCombat) {
        if (this.tickCount % 40 != 0 || owner == null) {
            return;
        }

        // 1. Реакции на эффекты зелий владельца
        if (this.ownerEffectCommentCooldown <= 0 && owner.isAlive() && this.distanceToSqr(owner) <= 324.0) {
            String fxMsg = null;
            if (owner.hasEffect(MobEffects.WITHER)) fxMsg = GregSpeech.effectWither();
            else if (owner.hasEffect(MobEffects.POISON)) fxMsg = GregSpeech.effectPoison();
            else if (owner.hasEffect(MobEffects.INVISIBILITY)) fxMsg = GregSpeech.effectInvisibility();
            else if (owner.hasEffect(MobEffects.BLINDNESS) || owner.hasEffect(MobEffects.DARKNESS)) fxMsg = GregSpeech.effectBlindDark();
            else if (owner.hasEffect(MobEffects.LEVITATION)) fxMsg = GregSpeech.effectLevitation();
            else if (owner.hasEffect(MobEffects.HERO_OF_THE_VILLAGE)) fxMsg = GregSpeech.effectHero();
            else if (owner.hasEffect(MobEffects.DIG_SPEED) || owner.hasEffect(MobEffects.DAMAGE_BOOST)) fxMsg = GregSpeech.effectBuff();

            if (fxMsg != null) {
                this.ownerEffectCommentCooldown = 1200;
                if (!isInVoiceConversation()) {
                    chat(owner, fxMsg);
                }
            }
        }

        if (!(this.level() instanceof ServerLevel sl)) {
            return;
        }

        // 2. Боссы и рейд
        if (this.raidBossCommentCooldown <= 0) {
            List<LivingEntity> bosses = sl.getEntitiesOfClass(
                    LivingEntity.class,
                    this.getBoundingBox().inflate(40.0),
                    e -> e.isAlive() && (e instanceof Warden || e instanceof WitherBoss
                            || e instanceof EnderDragon || e instanceof ElderGuardian)
            );
            if (!bosses.isEmpty()) {
                this.raidBossCommentCooldown = 1600;
                chat(owner, GregSpeech.bossDetected(bosses.get(0).getName().getString()));
            } else {
                Raid raid = sl.getRaidAt(this.blockPosition());
                if (raid != null && raid.isActive()) {
                    this.raidBossCommentCooldown = 2000;
                    chat(owner, GregSpeech.raidDetected());
                }
            }
        }

        // 3. Вход в структуру
        if (this.tickCount % 80 == 0 && !inCombat) {
            GregWorldSense.StructureInfo stInfo = GregWorldSense.detectStructure(sl, this.blockPosition());
            if (stInfo != null) {
                this.activeStructureLabel = stInfo.labelRu();
                if (!stInfo.key().equals(this.lastCommentedStructure) && this.structureCommentCooldown <= 0) {
                    this.lastCommentedStructure = stInfo.key();
                    this.structureCommentCooldown = 2400;
                    if (!isInVoiceConversation()) {
                        chat(owner, GregSpeech.structureEntered(stInfo.labelRu()));
                    }
                }
            } else {
                this.activeStructureLabel = "";
                this.lastCommentedStructure = "";
            }
        }

        // 4. Проигрыватель (пластинки) и танец в простое
        GregWorldSense.JukeboxInfo jb = GregWorldSense.findPlayingJukebox(sl, this.blockPosition(), 12);
        if (jb != null) {
            this.nearbyJukeboxSong = jb.songName();
            if (this.jukeboxCommentCooldown <= 0 && !inCombat) {
                this.jukeboxCommentCooldown = 2400;
                if (!isInVoiceConversation()) {
                    chat(owner, GregSpeech.jukeboxPlaying(jb.songName()));
                }
            }
            this.jukeboxDancing = !inCombat
                    && (this.mode == Mode.STAY || (this.mode == Mode.FOLLOW && this.distanceToSqr(owner) < 25.0))
                    && !this.isPassenger();
        } else {
            this.nearbyJukeboxSong = "";
            this.jukeboxDancing = false;
        }

        // 5. Молния рядом
        if (this.lightningCommentCooldown <= 0) {
            List<LightningBolt> bolts = sl.getEntitiesOfClass(
                    LightningBolt.class,
                    this.getBoundingBox().inflate(20.0),
                    Entity::isAlive
            );
            if (!bolts.isEmpty()) {
                this.lightningCommentCooldown = 1200;
                if (!isInVoiceConversation()) {
                    chat(owner, GregSpeech.worldLightning());
                }
            }
        }

        // 6. Ревность к новым приручённым питомцам владельца (существующих при спавне запоминаем молча)
        if (this.ownerUuid != null && this.tickCount % 80 == 0 && !inCombat && this.reactedTamedPets.size() < 32) {
            List<TamableAnimal> pets = sl.getEntitiesOfClass(
                    TamableAnimal.class,
                    this.getBoundingBox().inflate(10.0),
                    p -> p.isAlive() && p.isTame() && this.ownerUuid.equals(p.getOwnerUUID())
            );
            for (TamableAnimal pet : pets) {
                if (this.reactedTamedPets.add(pet.getUUID()) && this.tickCount >= 200 && !isInVoiceConversation()) {
                    chat(owner, GregSpeech.worldJealousPet(pet.getName().getString()));
                    break;
                }
            }
        }
    }

    private ListTag saveMemoryFacts() {
        ListTag list = new ListTag();
        for (String f : this.memoryFacts) {
            list.add(StringTag.valueOf(f));
        }
        return list;
    }

    private void loadMemoryFacts(ListTag list) {
        this.memoryFacts.clear();
        for (int i = 0; i < list.size() && this.memoryFacts.size() < MAX_MEMORY_FACTS; i++) {
            String f = list.getString(i).trim();
            if (!f.isEmpty()) {
                this.memoryFacts.add(f);
            }
        }
    }

    private void tryDrinkUtilityPotionFromBackpack(Player owner) {
        boolean needFireRes = (this.isOnFire() || this.isInLava()) && !this.hasEffect(MobEffects.FIRE_RESISTANCE);
        boolean needHeal = this.getHealth() <= 7.0f;
        if (!needFireRes && !needHeal) return;

        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack st = this.inventory.getItem(i);
            if (st.isEmpty() || !st.is(Items.POTION)) continue;
            PotionContents pc = st.get(DataComponents.POTION_CONTENTS);
            if (pc == null) continue;

            boolean matchFire = false;
            boolean matchHeal = false;
            for (MobEffectInstance eff : pc.getAllEffects()) {
                if (needFireRes && eff.getEffect() == MobEffects.FIRE_RESISTANCE) {
                    matchFire = true;
                }
                if (needHeal && (eff.getEffect() == MobEffects.HEAL
                        || (eff.getEffect() == MobEffects.REGENERATION && !this.hasEffect(MobEffects.REGENERATION)))) {
                    matchHeal = true;
                }
            }
            if (!matchFire && !matchHeal) continue;

            for (MobEffectInstance eff : pc.getAllEffects()) {
                if (eff.getEffect() == MobEffects.HEAL) {
                    this.heal(4.0f * (eff.getAmplifier() + 1));
                } else {
                    this.addEffect(new MobEffectInstance(eff));
                }
            }
            st.shrink(1);
            if (st.isEmpty()) {
                this.inventory.setItem(i, new ItemStack(Items.GLASS_BOTTLE));
            } else {
                addToBackpackOrDrop(new ItemStack(Items.GLASS_BOTTLE));
            }
            this.inventory.setChanged();
            this.playSound(SoundEvents.GENERIC_DRINK, 1.0f, 1.0f);
            this.potionCooldown = 120;
            if (!isInVoiceConversation()) {
                chat(owner, matchFire ? GregSpeech.potionFireResDrank() : GregSpeech.potionHealDrank());
            }
            return;
        }
    }

    private boolean tickTacticalCombatBehavior(Player owner, LivingEntity target) {
        // 1. Отход от ядовитых луж ведьмы
        if (this.tickCount % 4 == 0) {
            List<AreaEffectCloud> clouds = this.level().getEntitiesOfClass(
                    AreaEffectCloud.class,
                    this.getBoundingBox().inflate(3.5),
                    c -> c.isAlive() && isDangerousCloud(c)
            );
            if (!clouds.isEmpty()) {
                AreaEffectCloud cloud = clouds.get(0);
                Vec3 away = this.position().subtract(cloud.position());
                double len = Math.hypot(away.x, away.z);
                double ang = len > 0.05 ? Math.atan2(away.z, away.x) : (this.random.nextDouble() * Math.PI * 2.0);
                this.getNavigation().moveTo(
                        this.getX() + Math.cos(ang) * 4.5,
                        this.getY(),
                        this.getZ() + Math.sin(ang) * 4.5,
                        1.25
                );
                return true;
            }
        }

        // 2. Тактическое отступление за щит при критическом ХП (если есть еда чтобы отъесться)
        if (this.tacticalRetreatTicks > 0) {
            this.tacticalRetreatTicks--;
            if (this.getHealth() >= 10.0f || target == null || !target.isAlive() || !hasSafeFoodInBackpack()) {
                this.tacticalRetreatTicks = 0;
                return false;
            }
            this.shieldHoldTicks = Math.max(this.shieldHoldTicks, 20);
            Vec3 away = this.position().subtract(target.position());
            double len = Math.hypot(away.x, away.z);
            double ang = len > 0.05 ? Math.atan2(away.z, away.x) : (this.random.nextDouble() * Math.PI * 2.0);
            this.getNavigation().moveTo(
                    this.getX() + Math.cos(ang) * 5.5,
                    this.getY(),
                    this.getZ() + Math.sin(ang) * 5.5,
                    1.25
            );
            this.getLookControl().setLookAt(target, 30.0f, 30.0f);
            return true;
        }
        if (this.getHealth() <= 6.0f && target != null && target.isAlive()
                && hasSafeFoodInBackpack() && this.tacticalRetreatCooldown <= 0) {
            this.tacticalRetreatTicks = 50;
            this.tacticalRetreatCooldown = 260;
            this.shieldHoldTicks = Math.max(this.shieldHoldTicks, 25);
            if (!isInVoiceConversation()) {
                chat(owner, GregSpeech.tacticalRetreat());
            }
            return true;
        }
        return false;
    }

    private boolean isDangerousCloud(AreaEffectCloud cloud) {
        return cloud.getOwner() instanceof Witch
                || cloud.getOwner() instanceof Monster;
    }

    private void tickBedGuard(Player owner) {
        double dSq = this.distanceToSqr(owner);
        if (dSq > 9.0) {
            this.getNavigation().moveTo(owner, 1.0);
        } else {
            this.getNavigation().stop();
            // Смотрим наружу от кровати в карауле
            double outX = this.getX() + (this.getX() - owner.getX()) * 2.0;
            double outZ = this.getZ() + (this.getZ() - owner.getZ()) * 2.0;
            this.getLookControl().setLookAt(outX, this.getEyeY(), outZ, 20.0f, 20.0f);
        }
    }
}