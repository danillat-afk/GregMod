package com.danil.gregmod;

import com.danil.gregmod.voice.GregVoiceBridge;
import com.danil.gregmod.voice.GregVoicePayloads;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class GregMod implements ModInitializer {

    public static final String MOD_ID = "gregmod";
    private static volatile GregMod instance;

    private static final long VISION_COOLDOWN_MS = 10_000L;
    private static final long VISION_TIMEOUT_SEC = 5L;
    private static final AtomicInteger VISION_REQ_SEQ = new AtomicInteger(1);
    private static final ConcurrentHashMap<UUID, PendingVision> PENDING_VISION = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, Long> LAST_VISION_MS = new ConcurrentHashMap<>();

    private record PendingVision(int requestId, CompletableFuture<VisionFrameResult> future) {}

    public record VisionFrameResult(boolean ok, byte[] jpegBytes, String errorText) {}

    public record VoiceCommandResult(boolean ok, String resultText) {}

    public record VoiceStep(
            String action,
            int amount,
            String woodType,
            String oreType,
            String mineStyle,
            String cropType,
            String itemName,
            String chestCategory,
            String waypointName
    ) {}

    public static final EntityType<GregEntity> GREG = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(MOD_ID, "greg"),
            EntityType.Builder.of(GregEntity::new, MobCategory.CREATURE)
                    .sized(0.6f, 1.8f)
                    .build()
    );

    public static final MenuType<GregMenu> GREG_MENU = Registry.register(
            BuiltInRegistries.MENU,
            ResourceLocation.fromNamespaceAndPath(MOD_ID, "greg_menu"),
            new MenuType<>(GregMenu::new, FeatureFlags.VANILLA_SET)
    );

    public static final Item GREG_WAND = Registry.register(
            BuiltInRegistries.ITEM,
            ResourceLocation.fromNamespaceAndPath(MOD_ID, "greg_wand"),
            new GregWandItem(new Item.Properties().stacksTo(1))
    );

    @Override
    public void onInitialize() {
        instance = this;
        FabricDefaultAttributeRegistry.register(GREG, GregEntity.createAttributes());
        GregAiService.init();

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID pid = handler.player.getUUID();
            GregAiService.onPlayerDisconnect(pid);
            GregVoiceBridge.onPlayerDisconnect(pid);
            clearPendingVision(pid);
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> GregVoiceBridge.onServerStopping());

        PayloadTypeRegistry.playS2C().register(GregWandPayloads.WandStateS2C.TYPE, GregWandPayloads.WandStateS2C.CODEC);
        PayloadTypeRegistry.playC2S().register(GregWandPayloads.WandActionC2S.TYPE, GregWandPayloads.WandActionC2S.CODEC);
        PayloadTypeRegistry.playC2S().register(GregVoicePayloads.VoicePttC2S.TYPE, GregVoicePayloads.VoicePttC2S.CODEC);
        PayloadTypeRegistry.playS2C().register(GregVoicePayloads.VisionRequestS2C.TYPE, GregVoicePayloads.VisionRequestS2C.CODEC);
        PayloadTypeRegistry.playC2S().register(GregVoicePayloads.VisionFrameC2S.TYPE, GregVoicePayloads.VisionFrameC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(GregWandPayloads.WandActionC2S.TYPE, (payload, context) ->
                context.server().execute(() -> handleWandAction(context.player(), payload.actionId()))
        );
        ServerPlayNetworking.registerGlobalReceiver(GregVoicePayloads.VoicePttC2S.TYPE, (payload, context) ->
                context.server().execute(() -> GregVoiceBridge.onPttState(context.player(), payload.active()))
        );
        ServerPlayNetworking.registerGlobalReceiver(GregVoicePayloads.VisionFrameC2S.TYPE, (payload, context) ->
                context.server().execute(() -> handleVisionFrameFromClient(context.player(), payload.requestId(), payload.jpegBytes()))
        );

        // Свидетель: игрок поджигает крипера огнивом или огненным шаром рядом с Грегом
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (!world.isClientSide && entity instanceof Creeper && player instanceof ServerPlayer sp) {
                ItemStack held = player.getItemInHand(hand);
                if (held.is(Items.FLINT_AND_STEEL) || held.is(Items.FIRE_CHARGE)) {
                    GregEntity greg = findGreg(sp);
                    if (greg != null && greg.distanceToSqr(sp) <= 576.0 && greg.canWitnessCreeperIgnite()) {
                        greg.resetWitnessCreeperIgnite();
                        greg.addTrait(GregEntity.RelationshipTrait.RECKLESS, 1);
                        if (!greg.isInVoiceConversation()) {
                            greg.openChatSession(400);
                            say(sp, GregSpeech.witnessCreeperIgnite());
                        }
                    }
                }
            }
            return InteractionResult.PASS;
        });

        // Свидетель: игрок бьёт жителя/голема, крипера в упор или мирное животное / питомца
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
            if (entity.level().isClientSide || !(source.getEntity() instanceof ServerPlayer sp)) {
                return;
            }
            if (entity instanceof GregEntity) return;
            GregEntity greg = findGreg(sp);
            if (greg == null || greg.distanceToSqr(sp) > 576.0) return;

            if (entity instanceof Villager || entity instanceof IronGolem) {
                if (greg.canWitnessVillagerHit()) {
                    greg.resetWitnessVillagerHit();
                    greg.addTrait(GregEntity.RelationshipTrait.RECKLESS, 1);
                    if (!greg.isInVoiceConversation()) {
                        greg.openChatSession(400);
                        say(sp, GregSpeech.witnessVillagerHit());
                    }
                }
                return;
            }

            if (entity instanceof Creeper && sp.distanceToSqr(entity) < 16.0) {
                if (greg.canWitnessCreeperMelee()) {
                    greg.resetWitnessCreeperMelee();
                    greg.addTrait(GregEntity.RelationshipTrait.RECKLESS, 1);
                    if (!greg.isInVoiceConversation()) {
                        greg.openChatSession(400);
                        say(sp, GregSpeech.witnessCreeperMelee());
                    }
                }
                return;
            }

            boolean isTamedPet = entity instanceof TamableAnimal ta && ta.isTame();
            boolean isPassiveAnimal = entity instanceof Animal;
            boolean allowPassiveWitness = isTamedPet
                    || (isPassiveAnimal
                    && greg.getMode() != GregEntity.Mode.GUARD
                    && greg.getMode() != GregEntity.Mode.HUNT_FOOD
                    && sp.getFoodData().getFoodLevel() > 14);
            if (allowPassiveWitness && greg.canWitnessPassiveHit()) {
                greg.resetWitnessPassiveHit();
                greg.addTrait(GregEntity.RelationshipTrait.ABUSIVE, 1);
                if (!greg.isInVoiceConversation()) {
                    greg.openChatSession(400);
                    say(sp, GregSpeech.witnessPassiveHit());
                }
            }
        });

        // Отслеживание действий игрока (копание / сбор урожая) для комментариев в простое
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (world.isClientSide || !(player instanceof ServerPlayer sp)) return;
            GregEntity greg = findGreg(sp);
            if (greg == null || greg.distanceToSqr(sp) > 400.0) return;
            Block b = state.getBlock();
            if (b instanceof CropBlock || b instanceof NetherWartBlock || b instanceof SugarCaneBlock
                    || b == Blocks.MELON || b == Blocks.PUMPKIN) {
                greg.recordOwnerActivity("FARM", pos);
            } else if (state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.DIRT)
                    || state.is(BlockTags.SAND) || b == Blocks.GRAVEL
                    || state.is(BlockTags.COAL_ORES) || state.is(BlockTags.IRON_ORES)
                    || state.is(BlockTags.COPPER_ORES) || state.is(BlockTags.GOLD_ORES)
                    || state.is(BlockTags.DIAMOND_ORES) || state.is(BlockTags.REDSTONE_ORES)
                    || state.is(BlockTags.LAPIS_ORES) || state.is(BlockTags.EMERALD_ORES)) {
                greg.recordOwnerActivity("DIG", pos);
            }
        });

        // ПКМ «Жезлом Грега» по блокам и воскрешение «Жетоном Грега»
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (hand != InteractionHand.MAIN_HAND) {
                return InteractionResult.PASS;
            }
            ItemStack stack = player.getItemInHand(hand);

            if (!world.isClientSide && player instanceof ServerPlayer sp
                    && !GregEntity.isGregWand(stack) && !stack.isEmpty()) {
                GregEntity greg = findGreg(sp);
                if (greg != null && greg.distanceToSqr(sp) <= 400.0) {
                    Item it = stack.getItem();
                    boolean isFarmItem = it instanceof HoeItem || it == Items.BONE_MEAL
                            || it == Items.WHEAT_SEEDS || it == Items.BEETROOT_SEEDS
                            || it == Items.CARROT || it == Items.POTATO
                            || it == Items.MELON_SEEDS || it == Items.PUMPKIN_SEEDS
                            || it == Items.NETHER_WART;
                    if (isFarmItem) {
                        greg.recordOwnerActivity("FARM", hitResult.getBlockPos());
                    } else if (it instanceof BlockItem) {
                        greg.recordOwnerActivity("BUILD", hitResult.getBlockPos().relative(hitResult.getDirection()));
                    }
                }
            }

            if (GregEntity.isGregWand(stack)) {
                if (world.isClientSide) {
                    return InteractionResult.SUCCESS;
                }
                if (player instanceof ServerPlayer sp) {
                    GregEntity greg = findGreg(sp);
                    if (greg == null) {
                        sp.displayClientMessage(Component.literal("Сначала призови Грега командой /greg summon"), false);
                        return InteractionResult.SUCCESS;
                    }
                    BlockPos clicked = hitResult.getBlockPos();
                    if (sp.isShiftKeyDown()) {
                        greg.markZoneCorner(clicked, world.dimension().location(), sp);
                        return InteractionResult.SUCCESS;
                    }
                    BlockEntity be = world.getBlockEntity(clicked);
                    if (be instanceof AbstractFurnaceBlockEntity) {
                        greg.setLinkedFurnacePos(clicked);
                        say(sp, GregSpeech.wandBoundFurnace(
                                GregEntity.describeFurnaceTypeAccRu(be),
                                clicked.getX(), clicked.getY(), clicked.getZ()));
                        return InteractionResult.SUCCESS;
                    }
                    if (be instanceof Container) {
                        greg.setLinkedChestPos(clicked);
                        say(sp, GregSpeech.wandBoundChest(clicked.getX(), clicked.getY(), clicked.getZ()));
                        return InteractionResult.SUCCESS;
                    }
                    if (world.getBlockState(clicked).is(BlockTags.BEDS)) {
                        greg.setHomePosDirect(clicked, world.dimension().location());
                        greg.setContextPos(clicked, world.dimension().location().toString(), "дом");
                        say(sp, GregSpeech.homeSet(clicked.getX(), clicked.getY(), clicked.getZ()));
                        return InteractionResult.SUCCESS;
                    }
                    openWandMenu(sp);
                    return InteractionResult.SUCCESS;
                }
                return InteractionResult.SUCCESS;
            }

            if (world.isClientSide) {
                return InteractionResult.PASS;
            }

            CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
            if (customData == null) {
                return InteractionResult.PASS;
            }
            CompoundTag tag = customData.copyTag();
            if (!tag.getBoolean("GregReviveToken")) {
                return InteractionResult.PASS;
            }

            if (world instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
                GregEntity existing = findGreg(serverPlayer);
                if (existing != null) {
                    say(serverPlayer, GregSpeech.alreadyAlive());
                    return InteractionResult.SUCCESS;
                }

                BlockPos spawnPos = hitResult.getBlockPos().relative(hitResult.getDirection());
                GregEntity greg = GREG.create(serverLevel);
                if (greg != null) {
                    greg.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5, serverPlayer.getYRot(), 0);
                    greg.applyReviveData(tag, serverPlayer);
                    serverLevel.addFreshEntity(greg);
                    serverLevel.playSound(null, spawnPos, SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.8f, 1.0f);
                    if (!serverPlayer.getAbilities().instabuild) {
                        stack.shrink(1);
                    }
                    say(serverPlayer, GregSpeech.revived());
                    return InteractionResult.SUCCESS;
                }
            }
            return InteractionResult.PASS;
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("greg")
                    .then(Commands.literal("summon").executes(ctx -> {
                        summonGreg(ctx.getSource().getPlayerOrException());
                        return 1;
                    }))
                    .then(Commands.literal("come").executes(ctx -> {
                        executeAction(ctx.getSource().getPlayerOrException(),
                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.TELEPORT, 0), true, "");
                        return 1;
                    }))
                    .then(Commands.literal("follow").executes(ctx -> {
                        executeAction(ctx.getSource().getPlayerOrException(),
                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.FOLLOW, 0), true, "");
                        return 1;
                    }))
                    .then(Commands.literal("stay").executes(ctx -> {
                        executeAction(ctx.getSource().getPlayerOrException(),
                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.STAY, 0), true, "");
                        return 1;
                    }))
                    .then(Commands.literal("guard").executes(ctx -> {
                        executeAction(ctx.getSource().getPlayerOrException(),
                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.GUARD, 0), true, "");
                        return 1;
                    }))
                    .then(Commands.literal("status").executes(ctx -> {
                        executeAction(ctx.getSource().getPlayerOrException(),
                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.STATUS, 0), true, "");
                        return 1;
                    }))
                    .then(Commands.literal("sethome").executes(ctx -> {
                        executeAction(ctx.getSource().getPlayerOrException(),
                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.SET_HOME, 0), true, "");
                        return 1;
                    }))
                    .then(Commands.literal("home").executes(ctx -> {
                        executeAction(ctx.getSource().getPlayerOrException(),
                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.GO_HOME, 0), true, "");
                        return 1;
                    }))
                    .then(Commands.literal("chop")
                            .executes(ctx -> {
                                executeAction(ctx.getSource().getPlayerOrException(),
                                        new GregCommandParser.ParsedCommand(GregCommandParser.Action.CHOP_WOOD, 16), true, "");
                                return 1;
                            })
                            .then(Commands.argument("amount", IntegerArgumentType.integer(1, 512))
                                    .executes(ctx -> {
                                        int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                        executeAction(ctx.getSource().getPlayerOrException(),
                                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.CHOP_WOOD, amount), true, "");
                                        return 1;
                                    }))
                    )
                    .then(Commands.literal("fish")
                            .executes(ctx -> {
                                executeAction(ctx.getSource().getPlayerOrException(),
                                        new GregCommandParser.ParsedCommand(GregCommandParser.Action.FISH, 8), true, "");
                                return 1;
                            })
                            .then(Commands.argument("amount", IntegerArgumentType.integer(1, 512))
                                    .executes(ctx -> {
                                        int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                        executeAction(ctx.getSource().getPlayerOrException(),
                                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.FISH, amount), true, "");
                                        return 1;
                            }))
                    )
                    .then(Commands.literal("hunt")
                            .executes(ctx -> {
                                executeAction(ctx.getSource().getPlayerOrException(),
                                        new GregCommandParser.ParsedCommand(GregCommandParser.Action.HUNT_FOOD, 10), true, "");
                                return 1;
                            })
                            .then(Commands.argument("amount", IntegerArgumentType.integer(1, 512))
                                    .executes(ctx -> {
                                        int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                        executeAction(ctx.getSource().getPlayerOrException(),
                                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.HUNT_FOOD, amount), true, "");
                                        return 1;
                                    }))
                    )
                    .then(Commands.literal("farm")
                            .executes(ctx -> {
                                executeAction(ctx.getSource().getPlayerOrException(),
                                        new GregCommandParser.ParsedCommand(GregCommandParser.Action.FARM, 0, "ANY", null), true, "");
                                return 1;
                            })
                            .then(Commands.argument("amount", IntegerArgumentType.integer(1, 512))
                                    .executes(ctx -> {
                                        int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                        executeAction(ctx.getSource().getPlayerOrException(),
                                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.FARM, amount, "ANY", null), true, "");
                                        return 1;
                                    }))
                    )
                    .then(Commands.literal("mine")
                            .executes(ctx -> {
                                executeAction(ctx.getSource().getPlayerOrException(),
                                        new GregCommandParser.ParsedCommand(GregCommandParser.Action.MINE_ORE, 16, "ANY", "AUTO"), true, "");
                                return 1;
                            })
                            .then(Commands.literal("tunnel")
                                    .executes(ctx -> {
                                        executeAction(ctx.getSource().getPlayerOrException(),
                                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.MINE_ORE, 16, "ANY", "TUNNEL"), true, "");
                                        return 1;
                                    })
                                    .then(Commands.argument("amount", IntegerArgumentType.integer(1, 512))
                                            .executes(ctx -> {
                                                int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                                executeAction(ctx.getSource().getPlayerOrException(),
                                                        new GregCommandParser.ParsedCommand(GregCommandParser.Action.MINE_ORE, amount, "ANY", "TUNNEL"), true, "");
                                                return 1;
                                            })))
                            .then(Commands.literal("down")
                                    .executes(ctx -> {
                                        executeAction(ctx.getSource().getPlayerOrException(),
                                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.MINE_ORE, 16, "ANY", "STAIR_DOWN"), true, "");
                                        return 1;
                                    })
                                    .then(Commands.argument("amount", IntegerArgumentType.integer(1, 512))
                                            .executes(ctx -> {
                                                int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                                executeAction(ctx.getSource().getPlayerOrException(),
                                                        new GregCommandParser.ParsedCommand(GregCommandParser.Action.MINE_ORE, amount, "ANY", "STAIR_DOWN"), true, "");
                                                return 1;
                                            })))
                            .then(Commands.argument("amount", IntegerArgumentType.integer(1, 512))
                                    .executes(ctx -> {
                                        int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                        executeAction(ctx.getSource().getPlayerOrException(),
                                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.MINE_ORE, amount, "ANY", "AUTO"), true, "");
                                        return 1;
                                    }))
                    )
                    .then(Commands.literal("wand").executes(ctx -> {
                        executeAction(ctx.getSource().getPlayerOrException(),
                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.GIVE_WAND, 0), true, "");
                        return 1;
                    }))
                    .then(Commands.literal("smelt").executes(ctx -> {
                        executeAction(ctx.getSource().getPlayerOrException(),
                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.SMELT, 0), true, "");
                        return 1;
                    }))
                    .then(Commands.literal("bread").executes(ctx -> {
                        executeAction(ctx.getSource().getPlayerOrException(),
                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.CRAFT_BREAD, 0), true, "");
                        return 1;
                    }))
                    .then(Commands.literal("boat").executes(ctx -> {
                        executeAction(ctx.getSource().getPlayerOrException(),
                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.BOARD_BOAT, 0), true, "");
                        return 1;
                    }))
                    .then(Commands.literal("dismount").executes(ctx -> {
                        executeAction(ctx.getSource().getPlayerOrException(),
                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.LEAVE_BOAT, 0), true, "");
                        return 1;
                    }))
                    .then(Commands.literal("build")
                            .then(Commands.literal("flatten")
                                    .executes(ctx -> {
                                        executeAction(ctx.getSource().getPlayerOrException(),
                                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.BUILD_AREA, 0, "FLATTEN", null), true, "");
                                        return 1;
                                    })
                                    .then(Commands.argument("radius", IntegerArgumentType.integer(2, 12))
                                            .executes(ctx -> {
                                                int r = IntegerArgumentType.getInteger(ctx, "radius");
                                                executeAction(ctx.getSource().getPlayerOrException(),
                                                        new GregCommandParser.ParsedCommand(GregCommandParser.Action.BUILD_AREA, r, "FLATTEN", null), true, "");
                                                return 1;
                                            })))
                            .then(Commands.literal("floor")
                                    .executes(ctx -> {
                                        executeAction(ctx.getSource().getPlayerOrException(),
                                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.BUILD_AREA, 0, "FLOOR", null), true, "");
                                        return 1;
                                    })
                                    .then(Commands.argument("radius", IntegerArgumentType.integer(2, 12))
                                            .executes(ctx -> {
                                                int r = IntegerArgumentType.getInteger(ctx, "radius");
                                                executeAction(ctx.getSource().getPlayerOrException(),
                                                        new GregCommandParser.ParsedCommand(GregCommandParser.Action.BUILD_AREA, r, "FLOOR", null), true, "");
                                                return 1;
                                            })))
                            .then(Commands.literal("walls")
                                    .executes(ctx -> {
                                        executeAction(ctx.getSource().getPlayerOrException(),
                                                new GregCommandParser.ParsedCommand(GregCommandParser.Action.BUILD_AREA, 3, "WALLS", "SOLID"), true, "");
                                        return 1;
                                    })
                                    .then(Commands.argument("height", IntegerArgumentType.integer(1, 6))
                                            .executes(ctx -> {
                                                int h = IntegerArgumentType.getInteger(ctx, "height");
                                                executeAction(ctx.getSource().getPlayerOrException(),
                                                        new GregCommandParser.ParsedCommand(GregCommandParser.Action.BUILD_AREA, h, "WALLS", "SOLID"), true, "");
                                                return 1;
                                            })))
                    )
                    .then(Commands.literal("torches")
                            .then(Commands.literal("on").executes(ctx -> {
                                executeAction(ctx.getSource().getPlayerOrException(),
                                        new GregCommandParser.ParsedCommand(GregCommandParser.Action.TORCHES_ON, 0), true, "");
                                return 1;
                            }))
                            .then(Commands.literal("off").executes(ctx -> {
                                executeAction(ctx.getSource().getPlayerOrException(),
                                        new GregCommandParser.ParsedCommand(GregCommandParser.Action.TORCHES_OFF, 0), true, "");
                                return 1;
                            }))
                    )
                    .then(Commands.literal("voice")
                            .then(Commands.literal("on").executes(ctx -> {
                                ServerPlayer player = ctx.getSource().getPlayerOrException();
                                if (!GregVoiceBridge.setPlayerVoiceEnabled(player, true)) {
                                    player.displayClientMessage(Component.literal(GregVoiceBridge.getVoiceStatusLine(player)), false);
                                }
                                return 1;
                            }))
                            .then(Commands.literal("off").executes(ctx -> {
                                ServerPlayer player = ctx.getSource().getPlayerOrException();
                                if (!GregVoiceBridge.setPlayerVoiceEnabled(player, false)) {
                                    player.displayClientMessage(Component.literal(GregVoiceBridge.getVoiceStatusLine(player)), false);
                                }
                                return 1;
                            }))
                            .then(Commands.literal("status").executes(ctx -> {
                                ServerPlayer player = ctx.getSource().getPlayerOrException();
                                player.displayClientMessage(Component.literal(GregVoiceBridge.getVoiceStatusLine(player)), false);
                                return 1;
                            }))
                    )
                    .then(Commands.literal("remove").executes(ctx -> {
                        ServerPlayer player = ctx.getSource().getPlayerOrException();
                        GregEntity greg = findGreg(player);
                        if (greg != null) {
                            greg.discard();
                            say(player, GregSpeech.remove());
                        } else {
                            player.displayClientMessage(Component.literal("Грег сейчас не рядом."), false);
                        }
                        return 1;
                    }))
            );
        });

        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
            String raw = message.decoratedContent().getString();

            sender.server.execute(() -> {
                GregAiService.markNewPlayerMessage(sender.getUUID());
                GregEntity greg = findGreg(sender);
                boolean mentionsGreg = GregCommandParser.mentionsGreg(raw);

                if (greg == null) {
                    if (mentionsGreg) {
                        sender.displayClientMessage(Component.literal("Сначала призови Грега командой /greg summon"), false);
                    }
                    return;
                }
                greg.clearVoiceConversationCooldown();

                // 1. Ответ на вопрос «куда складывать добычу»
                if (greg.isAwaitingDeliveryChoice()) {
                    GregCommandParser.Action answer = GregCommandParser.parseDeliveryAnswer(raw);
                    if (answer == GregCommandParser.Action.DELIVERY_CHEST) {
                        if (tryBindLookedChest(sender, greg) || greg.hasAnyLinkedChest()) {
                            greg.handleDeliveryChoice(sender, GregEntity.DeliveryMode.TO_CHEST);
                        } else {
                            say(sender, GregSpeech.chestNotFound());
                        }
                        greg.openChatSession(400);
                        return;
                    } else if (answer == GregCommandParser.Action.DELIVERY_OWNER) {
                        greg.handleDeliveryChoice(sender, GregEntity.DeliveryMode.TO_OWNER);
                        greg.openChatSession(400);
                        return;
                    } else if (answer == GregCommandParser.Action.DELIVERY_KEEP) {
                        greg.handleDeliveryChoice(sender, GregEntity.DeliveryMode.KEEP);
                        greg.openChatSession(400);
                        return;
                    }
                }

                // 2. Короткий ответ по открытой теме диалога (предложения, шутки, извинения, КНБ)
                if (greg.isInChatSession() && greg.getPendingTopic() != GregDialogueEngine.PendingTopic.NONE) {
                    if (GregDialogueEngine.handleFollowUp(greg, sender, raw)) {
                        greg.openChatSession(400);
                        return;
                    }
                }

                // 3. Чат = территория Грега: любое сообщение владельца обрабатывается без обязательного «грег»
                GregCommandParser.ParsedCommand parsed;
                if (GregPolicy.clean(raw).matches(".*(?U)\\bне +(?:сруби|руби|наруби|поруби|вырубай)\\b.*")) {
                    if (greg.getMode() == GregEntity.Mode.CHOP_WOOD) {
                        greg.clearQueuedTask();
                        greg.setMode(GregEntity.Mode.STAY);
                    }
                    greg.chatToOwner(sender, GregSpeech.noChop());
                    return;
                }
                if (GregPolicy.repeatTask(raw)) {
                    parsed = greg.lastRoutine();
                    if (parsed == null || greg.isAwaitingDeliveryChoice()
                            || (greg.getMode() != GregEntity.Mode.FOLLOW && greg.getMode() != GregEntity.Mode.STAY)) {
                        greg.chatToOwner(sender, GregSpeech.cannotRepeat(parsed == null));
                        return;
                    }
                } else {
                    parsed = GregCommandParser.parse(raw);
                }
                executeAction(sender, parsed, false, raw);
            });
        });
    }

    public static void onPlayerSlashCommand(ServerPlayer player, String rawCommand) {
        if (player == null || rawCommand == null) return;
        String trimmed = rawCommand.trim();
        if (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1).trim();
        }
        if (trimmed.isEmpty()) return;

        int spaceIdx = trimmed.indexOf(' ');
        String cmdName = (spaceIdx == -1 ? trimmed : trimmed.substring(0, spaceIdx)).toLowerCase(Locale.ROOT);

        switch (cmdName) {
            case "greg", "help", "list", "msg", "tell", "w", "me", "say", "teammsg", "seed" -> {
                return;
            }
            default -> {}
        }

        GregEntity greg = findGreg(player);
        if (greg == null) return;
        GregDialogueEngine.onOwnerCheatCommand(greg, player, cmdName, trimmed);
    }

    public static void onPlayerAdvancement(ServerPlayer player, String advId, String title, String typeName) {
        if (player == null || title == null || title.isBlank()) return;
        GregEntity greg = findGreg(player);
        if (greg == null || !greg.isAlive() || greg.distanceToSqr(player) > 2304.0) return;
        if (greg.isInVoiceConversation()) return;
        if (!greg.canCommentAdvancement()) return;
        greg.resetAdvancementCommentCooldown();
        greg.openChatSession(400);
        String msg = switch (typeName == null ? "" : typeName.toUpperCase(Locale.ROOT)) {
            case "CHALLENGE" -> GregSpeech.advancementChallenge(title);
            case "GOAL" -> GregSpeech.advancementGoal(title);
            default -> GregSpeech.advancementTask(title);
        };
        sayVoice(player, msg);
    }

    private void summonGreg(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        GregEntity existing = findGreg(player);
        if (existing != null) {
            existing.teleportTo(player.getX() + 2.5, player.getY(), player.getZ() + 2.5);
            existing.setMode(GregEntity.Mode.FOLLOW);
            say(player, GregSpeech.alreadyHere());
            return;
        }

        GregEntity greg = GREG.create(level);
        if (greg != null) {
            greg.moveTo(player.getX() + 2.5, player.getY(), player.getZ() + 2.5, player.getYRot(), 0);
            greg.setOwner(player);
            greg.ensureWandInBackpack(player);
            level.addFreshEntity(greg);
            say(player, GregSpeech.summon());
        }
    }

    private void executeAction(
            ServerPlayer player,
            GregCommandParser.ParsedCommand cmd,
            boolean fromSlashCommand,
            String rawText
    ) {
        executeActionInternal(player, cmd, fromSlashCommand, rawText, null);
    }

    private boolean executeActionInternal(
            ServerPlayer player,
            GregCommandParser.ParsedCommand cmd,
            boolean fromSlashCommand,
            String rawText,
            StringBuilder capture
    ) {
        GregEntity greg = findGreg(player);
        if (greg == null) {
            if (capture != null) {
                capture.append("Грег не призван.");
            } else {
                player.displayClientMessage(Component.literal("Сначала призови Грега командой /greg summon"), false);
            }
            return false;
        }

        if (fromSlashCommand && cmd.isActionCommand()) {
            GregAiService.markNewPlayerMessage(player.getUUID());
        }

        // Проверка микро-забастовки только для рабочих чат-команд (слэш-команды всегда работают)
        if (!fromSlashCommand
                && (cmd.action() == GregCommandParser.Action.CHOP_WOOD
                || cmd.action() == GregCommandParser.Action.FISH
                || cmd.action() == GregCommandParser.Action.HUNT_FOOD
                || cmd.action() == GregCommandParser.Action.FARM
                || cmd.action() == GregCommandParser.Action.MINE_ORE
                || cmd.action() == GregCommandParser.Action.SMELT
                || cmd.action() == GregCommandParser.Action.CRAFT_BREAD
                || cmd.action() == GregCommandParser.Action.BUILD_AREA
                || cmd.action() == GregCommandParser.Action.BREAK_LOOKED
                || cmd.action() == GregCommandParser.Action.GUARD
                || cmd.action() == GregCommandParser.Action.PRONOUN_ATTACK)) {
            if (capture != null) {
                if (greg.isOnStrike()) {
                    capture.append("Отказ: у Грега забастовка из-за низкого настроения (")
                            .append(greg.getMood()).append(").");
                    return false;
                }
            } else {
                if (GregDialogueEngine.checkStrikeBlock(greg, player)) {
                    return false;
                }
                if (GregDialogueEngine.tryStartBargain(greg, player, cmd)) {
                    return false;
                }
            }
        }

        GregDialogueEngine.MoodTier tier = GregDialogueEngine.fromMood(greg.getMood());
        String shoutSuffix = fromSlashCommand ? "" : GregDialogueEngine.checkShoutingSuffix(greg, rawText);
        String queueSuffix = "";
        if (cmd.queuedCommand() != null) {
            greg.setQueuedTask(cmd.queuedCommand());
            int qCount = greg.getTaskQueueSize();
            queueSuffix = " " + (qCount > 1 ? GregSpeech.chainQueued(qCount + 1) : GregSpeech.queuedTaskAck());
        } else if (cmd.isActionCommand()) {
            greg.clearQueuedTask();
        }

        boolean ok = true;
        boolean immediateStepCompleted = false;
        switch (cmd.action()) {
            case TELEPORT -> {
                if (cmd.queuedCommand() == null) {
                    greg.clearQueuedTask();
                }
                if (greg.isPassenger()) {
                    greg.stopRiding();
                }
                if (greg.level() != player.level()) {
                    greg.teleportTo(player.serverLevel(), player.getX() + 2.0, player.getY(), player.getZ() + 2.0,
                            java.util.Set.of(), player.getYRot(), 0.0f);
                } else {
                    greg.teleportTo(player.getX() + 2.0, player.getY(), player.getZ() + 2.0);
                }
                greg.setMode(GregEntity.Mode.FOLLOW);
                greg.openChatSession(400);
                String arriveMsg;
                if (player.isOnFire()) {
                    arriveMsg = GregSpeech.arriveAtPlayerFire();
                } else if (player.getHealth() <= 6.0f) {
                    arriveMsg = GregSpeech.arriveAtPlayerLowHp();
                } else if (player.blockPosition().getY() < 48 && !player.serverLevel().canSeeSky(player.blockPosition())) {
                    arriveMsg = GregSpeech.arriveAtPlayerUnderground();
                } else if (GregDialogueEngine.isHighStress(greg, player)) {
                    arriveMsg = GregSpeech.stressBark();
                } else {
                    arriveMsg = GregSpeech.teleport();
                }
                emitReply(player, arriveMsg + shoutSuffix, capture);
                immediateStepCompleted = true;
            }
            case FOLLOW -> {
                greg.setMode(GregEntity.Mode.FOLLOW);
                greg.openChatSession(400);
                emitReply(player, GregSpeech.follow(tier) + queueSuffix + shoutSuffix, capture);
            }
            case STAY -> {
                greg.clearQueuedTask();
                greg.setMode(GregEntity.Mode.STAY);
                greg.openChatSession(400);
                emitReply(player, GregSpeech.stay(tier) + shoutSuffix, capture);
            }
            case GUARD -> {
                greg.setMode(GregEntity.Mode.GUARD);
                greg.openChatSession(400);
                String risk = GregDialogueEngine.buildRiskForecast(greg, cmd.action());
                emitReply(player, GregSpeech.guard(tier) + risk + queueSuffix + shoutSuffix, capture);
            }
            case STATUS -> {
                greg.openChatSession(400);
                emitReply(player, greg.getStatusText() + shoutSuffix, capture);
            }
            case HELP -> {
                greg.openChatSession(400);
                emitReply(player, GregSpeech.help(), capture);
            }
            case SET_HOME -> {
                BlockPos pos = greg.setHomeFromPlayer(player);
                greg.setContextPos(pos, player.level().dimension().location().toString(), "дом");
                greg.openChatSession(400);
                emitReply(player, GregSpeech.homeSet(pos.getX(), pos.getY(), pos.getZ()) + queueSuffix + shoutSuffix, capture);
                immediateStepCompleted = true;
            }
            case GO_HOME -> {
                greg.openChatSession(400);
                boolean guide = "GUIDE".equalsIgnoreCase(cmd.textA());
                boolean silent = capture != null;
                if (!greg.commandGoHome(player, queueSuffix + shoutSuffix, guide, silent)) {
                    greg.clearQueuedTask();
                    ok = false;
                    if (capture != null) {
                        capture.append(greg.getHomePos() == null
                                ? GregSpeech.homeNotSet()
                                : GregSpeech.homeWrongDimension());
                    }
                } else if (capture != null) {
                    capture.append(guide ? "Грег повёл домой (будет ждать, если отстанешь)." : "Грег пошёл домой.");
                }
            }
            case CHOP_WOOD -> {
                greg.startChoppingWood(player, cmd.amount(), cmd.textA());
                boolean hasTool = !greg.getMainHandItem().isEmpty();
                greg.openChatSession(400);
                String risk = GregDialogueEngine.buildRiskForecast(greg, cmd.action());
                if (capture != null) {
                    capture.append("Начал рубить ")
                            .append(GregSpeech.woodNameRu(cmd.textA()))
                            .append(" (цель: ").append(GregSpeech.formatLogsRu(cmd.amount()))
                            .append(hasTool ? "" : ", без топора").append(").").append(risk);
                } else {
                    say(player, GregSpeech.chopStart(cmd.amount(), hasTool, tier) + risk + queueSuffix + shoutSuffix);
                }
            }
            case FISH -> {
                greg.openChatSession(400);
                if (greg.startFishing(cmd.amount())) {
                    String risk = GregDialogueEngine.buildRiskForecast(greg, cmd.action());
                    emitReply(player, GregSpeech.fishStart(cmd.amount(), tier) + risk + queueSuffix + shoutSuffix, capture);
                } else {
                    greg.clearQueuedTask();
                    ok = false;
                    emitReply(player, GregSpeech.fishNoRod() + shoutSuffix, capture);
                }
            }
            case HUNT_FOOD -> {
                greg.openChatSession(400);
                greg.startHuntingFood(cmd.amount());
                String risk = GregDialogueEngine.buildRiskForecast(greg, cmd.action());
                emitReply(player, GregSpeech.huntStart(cmd.amount(), tier) + risk + queueSuffix + shoutSuffix, capture);
            }
            case FARM -> {
                greg.openChatSession(400);
                GregEntity.CropFilter filter = GregEntity.CropFilter.fromName(cmd.textA());
                greg.startFarming(cmd.amount(), filter);
                emitReply(player, GregSpeech.farmStart(cmd.amount(), filter.labelRu(), tier) + queueSuffix + shoutSuffix, capture);
            }
            case MINE_ORE -> {
                greg.openChatSession(400);
                GregEntity.OreFilter filter = GregEntity.OreFilter.fromName(cmd.textA());
                GregEntity.MineStyle style = GregEntity.MineStyle.fromName(cmd.textB());
                if (greg.startMiningOre(cmd.amount(), filter, style, player.getDirection())) {
                    String risk = GregDialogueEngine.buildRiskForecast(greg, cmd.action());
                    String startMsg = switch (style) {
                        case STAIR_DOWN -> GregSpeech.mineStairsStart(cmd.amount(), filter.labelRu(), filter.targetMineY());
                        case TUNNEL -> GregSpeech.mineTunnelStart(cmd.amount(), filter.labelRu());
                        case AUTO -> GregSpeech.mineStart(cmd.amount(), filter.labelRu(), tier);
                    };
                    emitReply(player, startMsg + risk + queueSuffix + shoutSuffix, capture);
                } else {
                    greg.clearQueuedTask();
                    ok = false;
                    emitReply(player, GregSpeech.mineNoPickaxe() + shoutSuffix, capture);
                }
            }
            case GIVE_WAND -> {
                greg.openChatSession(400);
                if (!GregEntity.playerHasWand(player)) {
                    ItemStack wand = GregEntity.createGregWand();
                    if (!player.getInventory().add(wand)) {
                        player.drop(wand, false);
                    }
                }
                emitReply(player, GregSpeech.wandGiven() + shoutSuffix, capture);
                immediateStepCompleted = true;
            }
            case SMELT -> {
                greg.openChatSession(400);
                GregEntity.SmeltStartResult res = greg.startSmeltingDetailed(player);
                if (!res.started()) {
                    greg.clearQueuedTask();
                    ok = false;
                    emitReply(player, res.message() + shoutSuffix, capture);
                } else {
                    emitReply(player, res.message() + queueSuffix + shoutSuffix, capture);
                }
            }
            case TAKE_FROM_FURNACE -> {
                greg.openChatSession(400);
                GregEntity.TakeContainerStartResult res = greg.startTakeFromFurnace(player, cmd.textA(), cmd.amount());
                if (!res.started()) {
                    greg.clearQueuedTask();
                    ok = false;
                    emitReply(player, res.message() + shoutSuffix, capture);
                } else {
                    emitReply(player, res.message() + queueSuffix + shoutSuffix, capture);
                }
            }
            case TAKE_FROM_CHEST -> {
                greg.openChatSession(400);
                GregEntity.TakeContainerStartResult res = greg.startTakeFromChest(player, cmd.textA(), cmd.amount());
                if (!res.started()) {
                    greg.clearQueuedTask();
                    ok = false;
                    emitReply(player, res.message() + shoutSuffix, capture);
                } else {
                    emitReply(player, res.message() + queueSuffix + shoutSuffix, capture);
                }
            }
            case BUILD_AREA -> {
                greg.openChatSession(400);
                GregEntity.BuildJob job = GregEntity.BuildJob.fromName(cmd.textA());
                boolean fence = "FENCE".equalsIgnoreCase(cmd.textB());
                String mat = (!fence && !"SOLID".equalsIgnoreCase(cmd.textB())) ? cmd.textB() : null;
                GregEntity.BuildStartResult res = greg.startBuildingDetailed(player, job, cmd.amount(), fence, mat);
                if (!res.started()) {
                    greg.clearQueuedTask();
                    ok = false;
                    emitReply(player, res.message() + shoutSuffix, capture);
                } else {
                    emitReply(player, res.message() + queueSuffix + shoutSuffix, capture);
                }
            }
            case BREAK_LOOKED -> {
                greg.openChatSession(400);
                boolean preferOverhead = "OVERHEAD".equalsIgnoreCase(cmd.textA());
                int count = greg.startBreakingLookedBlock(player, preferOverhead);
                if (count > 0) {
                    emitReply(player, GregSpeech.breakLookedStart(count) + queueSuffix + shoutSuffix, capture);
                } else {
                    greg.clearQueuedTask();
                    ok = false;
                    emitReply(player, GregSpeech.breakLookedNothing() + shoutSuffix, capture);
                }
            }
            case PLACE_TORCH -> {
                greg.openChatSession(400);
                greg.setAutoTorchesEnabled(true);
                GregEntity.TorchPlaceResult res = greg.placeTorchNow(player, true);
                switch (res) {
                    case PLACED -> {
                        emitReply(player, GregSpeech.torchPlaced() + queueSuffix + shoutSuffix, capture);
                        immediateStepCompleted = true;
                    }
                    case NO_TORCHES -> {
                        ok = false;
                        emitReply(player, GregSpeech.torchesEmpty() + shoutSuffix, capture);
                    }
                    case NO_SPACE -> {
                        ok = false;
                        emitReply(player, GregSpeech.torchCannotPlace() + shoutSuffix, capture);
                    }
                }
            }
            case TORCHES_ON -> {
                greg.openChatSession(400);
                greg.setAutoTorchesEnabled(true);
                emitReply(player, GregSpeech.torchesOn() + queueSuffix + shoutSuffix, capture);
                immediateStepCompleted = true;
            }
            case TORCHES_OFF -> {
                greg.openChatSession(400);
                greg.setAutoTorchesEnabled(false);
                emitReply(player, GregSpeech.torchesOff() + queueSuffix + shoutSuffix, capture);
                immediateStepCompleted = true;
            }
            case DELIVERY_CHEST -> {
                greg.openChatSession(400);
                boolean silent = capture != null;
                boolean bound = tryBindLookedChest(player, greg);
                String requestedItem = cmd.textA();
                if (requestedItem != null && !requestedItem.isBlank()) {
                    if (bound || greg.hasAnyLinkedChest()) {
                        greg.setDeliveryMode(GregEntity.DeliveryMode.TO_CHEST);
                        GregEntity.StoreItemStartResult res = greg.startManualDeliveryItem(
                                player, GregEntity.DeliveryMode.TO_CHEST, requestedItem, silent);
                        if (res.started()) {
                            emitReply(player, GregSpeech.chestStoreItemStart(res.itemLabel()) + queueSuffix + shoutSuffix, capture);
                        } else {
                            ok = false;
                            emitReply(player, GregSpeech.giveItemNotFound(res.itemLabel()) + shoutSuffix, capture);
                        }
                    } else {
                        greg.clearQueuedTask();
                        ok = false;
                        emitReply(player, GregSpeech.chestNotFound() + shoutSuffix, capture);
                    }
                } else if (bound || greg.hasAnyLinkedChest()) {
                    greg.setDeliveryMode(GregEntity.DeliveryMode.TO_CHEST);
                    if (greg.isAwaitingDeliveryChoice()) {
                        greg.handleDeliveryChoice(player, GregEntity.DeliveryMode.TO_CHEST, silent);
                        if (capture != null) capture.append("Режим доставки: сундук.");
                    } else if (!greg.startManualDelivery(player, GregEntity.DeliveryMode.TO_CHEST, silent)) {
                        if (!bound) ok = false;
                        emitReply(player, (bound ? GregSpeech.chestBound() : GregSpeech.chestNothingToStore()) + queueSuffix + shoutSuffix, capture);
                    } else if (capture != null) {
                        capture.append("Грег пошёл складывать вещи в сундук.");
                    }
                } else {
                    greg.clearQueuedTask();
                    ok = false;
                    emitReply(player, GregSpeech.chestNotFound() + shoutSuffix, capture);
                }
            }
            case DROP_ITEM -> {
                greg.openChatSession(400);
                GregEntity.DropItemResult res = greg.dropRequestedItem(player, cmd.textA(), cmd.amount());
                if (res.dropped()) {
                    emitReply(player, GregSpeech.dropItemDone(res.itemLabel(), res.count()) + queueSuffix + shoutSuffix, capture);
                    immediateStepCompleted = true;
                } else {
                    ok = false;
                    emitReply(player, GregSpeech.dropItemNotFound(res.itemLabel()) + shoutSuffix, capture);
                }
            }
            case BIND_CHEST_CATEGORY -> {
                greg.openChatSession(400);
                GregEntity.ChestCategory cat = GregEntity.ChestCategory.fromName(cmd.textA());
                if (tryBindLookedChestCategory(player, greg, cat)) {
                    greg.setDeliveryMode(GregEntity.DeliveryMode.TO_CHEST);
                    emitReply(player, GregSpeech.chestBoundCategory(cat.labelRu()) + queueSuffix + shoutSuffix, capture);
                    immediateStepCompleted = true;
                } else {
                    greg.clearQueuedTask();
                    ok = false;
                    emitReply(player, GregSpeech.chestNotFound() + shoutSuffix, capture);
                }
            }
            case GIVE_ITEM -> {
                greg.openChatSession(400);
                GregEntity.GiveItemResult res = greg.startGiveItem(player, cmd.textA(), cmd.textB(), cmd.amount());
                if (!res.found()) {
                    ok = false;
                    emitReply(player, GregSpeech.giveItemNotFound(res.itemLabel()) + shoutSuffix, capture);
                } else if (res.deliveredNow()) {
                    emitReply(player, GregSpeech.giveItemDone(res.itemLabel(), res.count()) + queueSuffix + shoutSuffix, capture);
                    immediateStepCompleted = true;
                } else {
                    emitReply(player, GregSpeech.giveItemComing(res.itemLabel()) + queueSuffix + shoutSuffix, capture);
                }
            }
            case EQUIP_ITEM -> {
                greg.openChatSession(400);
                GregEntity.EquipResult res = greg.equipRequestedItem(player, cmd.textA(), cmd.textB());
                if (res.unequipped()) {
                    if (res.ok()) {
                        emitReply(player, GregSpeech.unequipDone(res.itemLabel()) + queueSuffix + shoutSuffix, capture);
                        immediateStepCompleted = true;
                    } else if (res.backpackFull()) {
                        ok = false;
                        emitReply(player, GregSpeech.unequipBackpackFull(res.itemLabel()) + shoutSuffix, capture);
                    } else {
                        ok = false;
                        emitReply(player, GregSpeech.unequipNothingHeld() + shoutSuffix, capture);
                    }
                } else if (res.alreadyHeld()) {
                    emitReply(player, GregSpeech.equipAlreadyHeld(res.itemLabel()) + queueSuffix + shoutSuffix, capture);
                    immediateStepCompleted = true;
                } else if (res.ok()) {
                    emitReply(player, GregSpeech.equipDone(res.itemLabel(), res.slotLabel()) + queueSuffix + shoutSuffix, capture);
                    immediateStepCompleted = true;
                } else if (res.backpackFull()) {
                    ok = false;
                    emitReply(player, GregSpeech.unequipBackpackFull(res.itemLabel()) + shoutSuffix, capture);
                } else {
                    ok = false;
                    emitReply(player, GregSpeech.equipNotFound(res.itemLabel()) + shoutSuffix, capture);
                }
            }
            case UNEQUIP_ITEM -> {
                greg.openChatSession(400);
                GregEntity.UnequipResult res = greg.unequipRequestedItem(player, cmd.textA(), cmd.textB());
                if (res.ok()) {
                    if (res.backpackFull()) {
                        emitReply(player, GregSpeech.unequipPartialBackpackFull(res.itemLabel()) + queueSuffix + shoutSuffix, capture);
                    } else if (res.itemLabel().contains(", ")) {
                        emitReply(player, GregSpeech.unequipMultipleDone(res.itemLabel()) + queueSuffix + shoutSuffix, capture);
                    } else {
                        emitReply(player, GregSpeech.unequipDone(res.itemLabel()) + queueSuffix + shoutSuffix, capture);
                    }
                    immediateStepCompleted = true;
                } else if (res.alreadyInBackpack()) {
                    ok = false;
                    emitReply(player, GregSpeech.unequipAlreadyInBackpack(res.itemLabel()) + shoutSuffix, capture);
                } else if (res.backpackFull()) {
                    ok = false;
                    emitReply(player, GregSpeech.unequipBackpackFull(res.itemLabel()) + shoutSuffix, capture);
                } else if (res.itemLabel().isEmpty()) {
                    ok = false;
                    emitReply(player, GregSpeech.unequipNothingHeld() + shoutSuffix, capture);
                } else {
                    ok = false;
                    emitReply(player, GregSpeech.unequipNotWorn(res.itemLabel()) + shoutSuffix, capture);
                }
            }
            case BOARD_BOAT -> {
                greg.openChatSession(400);
                GregEntity.BoardBoatResult res = greg.startBoardBoat(player);
                switch (res) {
                    case MOUNTED -> {
                        emitReply(player, GregSpeech.boatBoarded() + shoutSuffix, capture);
                        immediateStepCompleted = true;
                    }
                    case APPROACHING -> emitReply(player, GregSpeech.boatApproaching() + shoutSuffix, capture);
                    case ALREADY_IN -> {
                        emitReply(player, GregSpeech.boatAlreadyIn() + shoutSuffix, capture);
                        immediateStepCompleted = true;
                    }
                    case NO_BOAT -> {
                        ok = false;
                        emitReply(player, GregSpeech.boatNotFound() + shoutSuffix, capture);
                    }
                    case NO_SPACE -> {
                        ok = false;
                        emitReply(player, GregSpeech.boatNoSpace() + shoutSuffix, capture);
                    }
                }
            }
            case LEAVE_BOAT -> {
                greg.openChatSession(400);
                if (greg.leaveBoat(player)) {
                    emitReply(player, GregSpeech.boatLeft() + queueSuffix + shoutSuffix, capture);
                    immediateStepCompleted = true;
                } else {
                    ok = false;
                    emitReply(player, GregSpeech.boatNotInBoat() + shoutSuffix, capture);
                }
            }
            case CRAFT_BREAD -> {
                greg.openChatSession(400);
                GregEntity.CraftBreadResult res = greg.startCraftBread(player);
                switch (res) {
                    case STARTED -> emitReply(player, GregSpeech.craftBreadStart() + queueSuffix + shoutSuffix, capture);
                    case NO_WHEAT -> {
                        greg.clearQueuedTask();
                        ok = false;
                        emitReply(player, GregSpeech.craftBreadNoWheat() + shoutSuffix, capture);
                    }
                    case NO_TABLE -> {
                        greg.clearQueuedTask();
                        ok = false;
                        emitReply(player, GregSpeech.craftBreadNoTable() + shoutSuffix, capture);
                    }
                }
            }
            case INSPECT_HAND -> {
                greg.openChatSession(400);
                greg.getLookControl().setLookAt(player, 30.0f, 30.0f);
                if (capture != null) {
                    capture.append("В руках у игрока сейчас: ").append(GregItemCatalog.describeHandsForAi(player));
                } else {
                    GregDialogueEngine.handleCommandChat(greg, player, cmd, rawText);
                }
            }
            case INSPECT_LOOKED -> {
                greg.openChatSession(400);
                if (capture != null) {
                    GregWorldSense.LookedTargetResult res = GregWorldSense.inspectLookedTarget(greg, player);
                    ok = res.found();
                    capture.append(res.aiSummary());
                } else {
                    GregDialogueEngine.handleCommandChat(greg, player, cmd, rawText);
                }
            }
            case INSPECT_TRADES -> {
                greg.openChatSession(400);
                if (capture != null) {
                    GregWorldSense.TradeInspectResult res = GregWorldSense.inspectLookedTrades(greg, player);
                    ok = res.found();
                    capture.append(res.aiSummary());
                } else {
                    GregDialogueEngine.handleCommandChat(greg, player, cmd, rawText);
                }
            }
            case SET_REMINDER -> {
                greg.openChatSession(400);
                int sec = Math.max(5, Math.min(3600, cmd.amount() > 0 ? cmd.amount() : 60));
                String note = (cmd.textA() == null || cmd.textA().isBlank()) ? "время вышло" : cmd.textA().trim();
                if (greg.addReminder(sec, note)) {
                    String label = (sec >= 60 && sec % 60 == 0) ? ((sec / 60) + " мин.") : (sec + " сек.");
                    emitReply(player, GregSpeech.reminderSet(label, note) + queueSuffix + shoutSuffix, capture);
                    immediateStepCompleted = true;
                } else {
                    ok = false;
                    emitReply(player, GregSpeech.reminderFull() + shoutSuffix, capture);
                }
            }
            case COLLECT_DROPS -> {
                greg.openChatSession(400);
                int found = greg.startCollectDrops(player);
                if (found > 0) {
                    emitReply(player, GregSpeech.collectDropsStart(found) + queueSuffix + shoutSuffix, capture);
                } else {
                    ok = false;
                    emitReply(player, GregSpeech.collectDropsNone() + shoutSuffix, capture);
                }
            }
            case READ_TEXT -> {
                greg.openChatSession(400);
                if (capture != null) {
                    GregWorldSense.ReadTextResult res = GregWorldSense.readSignOrBook(greg, player);
                    ok = res.found();
                    capture.append(res.found()
                            ? ("Источник: " + res.sourceLabel() + ". Текст: " + res.text())
                            : res.chatReply());
                } else {
                    GregDialogueEngine.handleCommandChat(greg, player, cmd, rawText);
                }
            }
            case CHECK_INVENTORY -> {
                greg.openChatSession(400);
                boolean includeChests = !"BACKPACK".equalsIgnoreCase(cmd.textB());
                GregWorldSense.StockAuditResult res = GregWorldSense.auditStock(
                        greg, player, cmd.textA(), includeChests);
                emitReply(player, res.chatReply(), capture);
            }
            case PLAYER_DOSSIER -> {
                greg.openChatSession(400);
                if (capture != null) {
                    GregWorldSense.DossierResult res = GregWorldSense.buildPlayerDossier(player);
                    capture.append(res.aiSummary());
                } else {
                    GregDialogueEngine.handleCommandChat(greg, player, cmd, rawText);
                }
            }
            case SAVE_WAYPOINT -> {
                greg.openChatSession(400);
                String wpName = cmd.textA() == null ? "" : cmd.textA().trim();
                BlockPos pos = player.blockPosition();
                String dim = player.level().dimension().location().toString();
                if (wpName.isEmpty()) {
                    ok = false;
                    emitReply(player, GregSpeech.waypointNotFound("без имени"), capture);
                } else if (greg.saveWaypoint(wpName, pos, dim)) {
                    greg.setContextPos(pos, dim, wpName);
                    emitReply(player, GregSpeech.waypointSaved(wpName, pos.getX(), pos.getY(), pos.getZ()) + queueSuffix + shoutSuffix, capture);
                    immediateStepCompleted = true;
                } else {
                    ok = false;
                    emitReply(player, GregSpeech.waypointFull() + shoutSuffix, capture);
                }
            }
            case GO_WAYPOINT -> {
                greg.openChatSession(400);
                String wpName = cmd.textA() == null ? "" : cmd.textA().trim();
                GregEntity.Waypoint wp = greg.findWaypoint(wpName);
                String currentDim = player.level().dimension().location().toString();
                if (wp == null) {
                    greg.clearQueuedTask();
                    ok = false;
                    emitReply(player, GregSpeech.waypointNotFound(wpName) + shoutSuffix, capture);
                } else if (!wp.dim().equals(currentDim)) {
                    greg.clearQueuedTask();
                    ok = false;
                    emitReply(player, GregSpeech.waypointOtherDim(wp.name()) + shoutSuffix, capture);
                } else {
                    greg.setContextPos(wp.pos(), wp.dim(), wp.name());
                    greg.startGoContextPos(wp.pos(), true);
                    emitReply(player, GregSpeech.waypointGoing(wp.name()) + queueSuffix + shoutSuffix, capture);
                }
            }
            case LIST_WAYPOINTS -> {
                greg.openChatSession(400);
                emitReply(player, GregDialogueEngine.buildWaypointsReply(greg, cmd.textA()), capture);
            }
            case CHECK_BASE -> {
                greg.openChatSession(400);
                GregWorldSense.BaseReportResult res = GregWorldSense.inspectBaseState(greg, player);
                emitReply(player, res.chatReply() + shoutSuffix, capture);
            }
            case REMEMBER_FACT -> {
                greg.openChatSession(400);
                String fact = cmd.textA() == null ? "" : cmd.textA().trim();
                int st = greg.rememberFact(fact);
                if (st > 0) {
                    emitReply(player, GregSpeech.memorySaved(fact) + queueSuffix + shoutSuffix, capture);
                    immediateStepCompleted = true;
                } else if (st == 0) {
                    emitReply(player, GregSpeech.memoryAlreadyKnown(fact) + queueSuffix + shoutSuffix, capture);
                    immediateStepCompleted = true;
                } else {
                    ok = false;
                    emitReply(player, GregSpeech.memoryEmpty() + shoutSuffix, capture);
                }
            }
            case LIST_MEMORY -> {
                greg.openChatSession(400);
                List<String> facts = greg.getMemoryFacts();
                if (facts.isEmpty()) {
                    emitReply(player, GregSpeech.memoryEmpty() + shoutSuffix, capture);
                } else {
                    emitReply(player, GregSpeech.memoryList(String.join("; ", facts)) + shoutSuffix, capture);
                }
            }
            case FORGET_FACT -> {
                greg.openChatSession(400);
                String q = cmd.textA() == null ? "" : cmd.textA().trim();
                String removed = greg.forgetFact(q);
                if ("ALL".equals(removed)) {
                    emitReply(player, GregSpeech.memoryCleared() + queueSuffix + shoutSuffix, capture);
                    immediateStepCompleted = true;
                } else if (removed != null) {
                    emitReply(player, GregSpeech.memoryForgotten(removed) + queueSuffix + shoutSuffix, capture);
                    immediateStepCompleted = true;
                } else {
                    ok = false;
                    emitReply(player, GregSpeech.memoryNotFound(q) + shoutSuffix, capture);
                }
            }
            case LOOK_SCREEN -> {
                greg.openChatSession(400);
                if (capture != null) {
                    capture.append("Для зрения используй голосовой запрос LOOK_SCREEN.");
                } else {
                    triggerVisionChat(player, greg, rawText);
                }
            }
            case PRONOUN_PICKUP -> {
                greg.openChatSession(400);
                GregEntity.PickupStartResult res = greg.startPickupDroppedItem(player, cmd.textA());
                ok = res.found();
                emitReply(player, res.replyText() + queueSuffix + shoutSuffix, capture);
            }
            case DELIVERY_OWNER -> {
                greg.openChatSession(400);
                boolean silent = capture != null;
                greg.setDeliveryMode(GregEntity.DeliveryMode.TO_OWNER);
                if (greg.isAwaitingDeliveryChoice()) {
                    greg.handleDeliveryChoice(player, GregEntity.DeliveryMode.TO_OWNER, silent);
                    if (capture != null) capture.append("Режим доставки: владельцу.");
                } else if (!greg.startManualDelivery(player, GregEntity.DeliveryMode.TO_OWNER, silent)) {
                    ok = false;
                    emitReply(player, GregSpeech.ownerNothingToGive() + queueSuffix + shoutSuffix, capture);
                } else if (capture != null) {
                    capture.append("Грег пошёл отдавать добычу игроку.");
                }
            }
            case DELIVERY_KEEP -> {
                greg.openChatSession(400);
                boolean silent = capture != null;
                greg.setDeliveryMode(GregEntity.DeliveryMode.KEEP);
                if (greg.isAwaitingDeliveryChoice()) {
                    greg.handleDeliveryChoice(player, GregEntity.DeliveryMode.KEEP, silent);
                } else {
                    emitReply(player, GregSpeech.modeKeep() + queueSuffix + shoutSuffix, capture);
                }
                if (capture != null && capture.isEmpty()) capture.append("Режим доставки: оставлять у себя.");
                immediateStepCompleted = true;
            }
            case DELIVERY_ASK -> {
                greg.openChatSession(400);
                greg.setDeliveryMode(GregEntity.DeliveryMode.ASK);
                emitReply(player, GregSpeech.modeAsk() + queueSuffix + shoutSuffix, capture);
                immediateStepCompleted = true;
            }
            case PRONOUN_GO_THERE -> {
                greg.openChatSession(400);
                GregDialogueEngine.ActionReply res = GregDialogueEngine.executePronounGoThere(greg);
                ok = res.ok();
                emitReply(player, res.reply() + shoutSuffix, capture);
            }
            case PRONOUN_ATTACK -> {
                greg.openChatSession(400);
                GregDialogueEngine.ActionReply res = GregDialogueEngine.executePronounAttack(greg, player);
                ok = res.ok();
                emitReply(player, res.reply() + shoutSuffix, capture);
                immediateStepCompleted = ok;
            }
            case CHAT_WHERE_ARE_WE -> {
                greg.openChatSession(400);
                emitReply(player, greg.replyWhereAreWe(player) + shoutSuffix, capture);
            }
            case CHAT_SORRY -> {
                greg.openChatSession(400);
                if (capture != null) {
                    GregDialogueEngine.ActionReply res = GregDialogueEngine.executeVoiceApology(greg);
                    ok = res.ok();
                    emitReply(player, res.reply(), capture);
                } else {
                    GregDialogueEngine.handleCommandChat(greg, player, cmd, rawText);
                }
            }

            // Весь разговорник, оракул, отрицания, статистика и свободная болтовня — в GregDialogueEngine
            default -> {
                GregDialogueEngine.handleCommandChat(greg, player, cmd, rawText);
                if (capture != null) {
                    capture.append("Команда выполнена, текущий режим: ")
                            .append(GregDialogueEngine.describeModeRu(greg.getMode())).append(".");
                }
            }
        }
        if (ok && immediateStepCompleted && greg.getTaskQueueSize() > 0) {
            greg.runNextQueuedTask(player);
            if (capture != null) {
                capture.append(" Следующий шаг цепочки запущен.");
            }
        }
        return ok;
    }

    private void emitReply(ServerPlayer player, String text, StringBuilder capture) {
        if (capture != null) {
            if (!capture.isEmpty()) capture.append(" ");
            capture.append(text);
        } else {
            say(player, text);
        }
    }

    public static VoiceCommandResult executeVoiceToolAction(
            ServerPlayer player,
            String actionName,
            int amount,
            String woodType,
            String oreType,
            String mineStyle,
            String cropType,
            String itemName,
            String chestCategory,
            String waypointName,
            List<VoiceStep> nextSteps
    ) {
        GregMod mod = instance;
        if (mod == null || player == null) {
            return new VoiceCommandResult(false, "Мод недоступен.");
        }
        GregEntity greg = findGreg(player);
        if (greg == null || !greg.isAlive()) {
            return new VoiceCommandResult(false, "Грег не призван.");
        }
        int radius = GregAiService.getVoiceConfig().radiusBlocks();
        String act = actionName == null ? "" : actionName.trim().toUpperCase(Locale.ROOT);
        boolean sameDim = greg.level() == player.level();
        boolean radioSameDim = isLongRangeRadioAction(act);
        boolean radioCrossDim = isCrossDimensionRadioAction(act);
        if (!sameDim && !radioCrossDim) {
            return new VoiceCommandResult(false, "Грег сейчас в другом измерении — позови его (TELEPORT) или спроси где он (WHERE_ARE_WE).");
        }
        if (sameDim && !radioSameDim && greg.distanceToSqr(player) > (double) radius * radius) {
            int dist = (int) Math.round(Math.sqrt(greg.distanceToSqr(player)));
            return new VoiceCommandResult(false, "Грег слишком далеко (" + dist + " бл.) — позови его (TELEPORT) или подойди ближе.");
        }
        if (act.equals("CANCEL_TASK")) {
            greg.clearQueuedTask();
            greg.setMode(GregEntity.Mode.STAY);
            greg.openChatSession(400);
            return new VoiceCommandResult(true, "Текущая задача отменена, Грег остановился.");
        }
        if (act.equals("REPEAT_TASK")) {
            GregCommandParser.ParsedCommand prev = greg.lastRoutine();
            if (prev == null || greg.isAwaitingDeliveryChoice()
                    || (greg.getMode() != GregEntity.Mode.FOLLOW && greg.getMode() != GregEntity.Mode.STAY)) {
                return new VoiceCommandResult(false, GregSpeech.cannotRepeat(prev == null));
            }
            StringBuilder cap = new StringBuilder();
            boolean ok = mod.executeActionInternal(player, prev, false, "", cap);
            return new VoiceCommandResult(ok, cap.toString().trim());
        }

        GregCommandParser.ParsedCommand cmd = buildVoiceParsedCommand(
                act, amount, woodType, oreType, mineStyle, cropType, itemName, chestCategory, waypointName);

        if (cmd == null) {
            return new VoiceCommandResult(false, "Неизвестное или недоступное действие: " + act);
        }

        if (nextSteps != null && !nextSteps.isEmpty()) {
            GregCommandParser.ParsedCommand tail = null;
            for (int i = nextSteps.size() - 1; i >= 0; i--) {
                VoiceStep st = nextSteps.get(i);
                if (st == null || st.action() == null) continue;
                String sAct = st.action().trim().toUpperCase(Locale.ROOT);
                GregCommandParser.ParsedCommand sc = buildVoiceParsedCommand(
                        sAct, st.amount(), st.woodType(), st.oreType(), st.mineStyle(),
                        st.cropType(), st.itemName(), st.chestCategory(), st.waypointName());
                if (sc != null && sc.isActionCommand()) {
                    tail = new GregCommandParser.ParsedCommand(sc.action(), sc.amount(), sc.textA(), sc.textB(), tail);
                }
            }
            if (tail != null) {
                cmd = new GregCommandParser.ParsedCommand(cmd.action(), cmd.amount(), cmd.textA(), cmd.textB(), tail);
            }
        }

        StringBuilder cap = new StringBuilder();
        boolean ok = mod.executeActionInternal(player, cmd, false, "", cap);
        String msg = cap.toString().trim();
        if (msg.isEmpty()) {
            msg = ok
                    ? ("Готово, режим: " + GregDialogueEngine.describeModeRu(greg.getMode()))
                    : "Не удалось выполнить действие.";
        }
        return new VoiceCommandResult(ok, msg);
    }

    private static GregCommandParser.ParsedCommand buildVoiceParsedCommand(
            String act,
            int amount,
            String woodType,
            String oreType,
            String mineStyle,
            String cropType,
            String itemName,
            String chestCategory,
            String waypointName
    ) {
        return switch (act) {
            case "FOLLOW" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.FOLLOW, 0);
            case "STAY" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.STAY, 0);
            case "GUARD" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.GUARD, 0);
            case "TELEPORT" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.TELEPORT, 0);
            case "SET_HOME" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.SET_HOME, 0);
            case "GO_HOME" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.GO_HOME, 0);
            case "CHOP_WOOD" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.CHOP_WOOD,
                    clampInt(amount > 0 ? amount : 16, 1, 512),
                    normalizeVoiceWood(woodType),
                    null
            );
            case "FISH" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.FISH,
                    clampInt(amount > 0 ? amount : 8, 1, 512)
            );
            case "HUNT_FOOD" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.HUNT_FOOD,
                    clampInt(amount > 0 ? amount : 10, 1, 512)
            );
            case "FARM" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.FARM,
                    amount > 0 ? clampInt(amount, 1, 512) : 0,
                    normalizeVoiceCrop(cropType),
                    null
            );
            case "MINE_ORE" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.MINE_ORE,
                    clampInt(amount > 0 ? amount : 16, 1, 512),
                    normalizeVoiceOre(oreType),
                    normalizeVoiceMineStyle(mineStyle)
            );
            case "SMELT" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.SMELT, 0);
            case "TAKE_FROM_FURNACE" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.TAKE_FROM_FURNACE,
                    amount > 0 ? clampInt(amount, 1, 512) : 0,
                    (itemName == null || itemName.isBlank()) ? null : itemName.trim(),
                    null
            );
            case "TAKE_FROM_CHEST" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.TAKE_FROM_CHEST,
                    amount > 0 ? clampInt(amount, 1, 512) : 0,
                    (itemName == null || itemName.isBlank()) ? null : itemName.trim(),
                    null
            );
            case "APOLOGIZE" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.CHAT_SORRY, 0);
            case "WHERE_ARE_WE" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.CHAT_WHERE_ARE_WE, 0);
            case "BUILD_FLATTEN" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.BUILD_AREA,
                    amount > 0 ? clampInt(amount, 2, 12) : 0,
                    "FLATTEN",
                    null
            );
            case "BUILD_FLOOR" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.BUILD_AREA,
                    amount > 0 ? clampInt(amount, 2, 12) : 0,
                    "FLOOR",
                    (itemName == null || itemName.isBlank()) ? null : itemName.trim()
            );
            case "BUILD_WALLS" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.BUILD_AREA,
                    amount > 0 ? clampInt(amount, 1, 6) : 3,
                    "WALLS",
                    (itemName == null || itemName.isBlank()) ? "SOLID" : itemName.trim()
            );
            case "BUILD_FENCE" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.BUILD_AREA, 1, "WALLS", "FENCE"
            );
            case "BREAK_LOOKED" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.BREAK_LOOKED, 0);
            case "PLACE_TORCH" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.PLACE_TORCH, 0);
            case "TORCHES_ON" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.TORCHES_ON, 0);
            case "TORCHES_OFF" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.TORCHES_OFF, 0);
            case "DELIVERY_CHEST" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.DELIVERY_CHEST, 0,
                    (itemName == null || itemName.isBlank()) ? null : itemName.trim(), null);
            case "DROP_ITEM" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.DROP_ITEM,
                    amount > 0 ? clampInt(amount, 1, 512) : 0,
                    (itemName == null || itemName.isBlank()) ? null : itemName.trim(), null);
            case "DELIVERY_OWNER" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.DELIVERY_OWNER, 0);
            case "DELIVERY_KEEP" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.DELIVERY_KEEP, 0);
            case "DELIVERY_ASK" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.DELIVERY_ASK, 0);
            case "GIVE_WAND" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.GIVE_WAND, 0);
            case "GIVE_ITEM" -> {
                String rawItem = itemName == null ? "" : itemName.trim();
                String key = normalizeVoiceGiveItemKey(rawItem);
                if (key == null) {
                    yield new GregCommandParser.ParsedCommand(GregCommandParser.Action.GIVE_ITEM,
                            amount > 0 ? clampInt(amount, 1, 512) : 0, "CUSTOM", rawItem);
                }
                yield new GregCommandParser.ParsedCommand(GregCommandParser.Action.GIVE_ITEM,
                        amount > 0 ? clampInt(amount, 1, 512) : 0, key, rawItem);
            }
            case "EQUIP_ITEM" -> {
                String rawItem = itemName == null ? "" : itemName.trim();
                String low = rawItem.toLowerCase(java.util.Locale.ROOT).replace('ё', 'е');
                if (low.equals("unequip") || low.startsWith("убери ") || low.startsWith("сними ")
                        || low.startsWith("спрячь ") || low.equals("убери") || low.equals("сними") || low.equals("спрячь")) {
                    yield buildVoiceUnequipCommand(rawItem);
                }
                String slotHint;
                if (low.contains("offhand") || low.contains("лев") || low.contains("втор")) {
                    slotHint = "OFFHAND";
                } else if (low.contains("mainhand") || low.contains("прав") || low.contains("основн") || low.contains("right")) {
                    slotHint = "MAINHAND";
                } else {
                    slotHint = "AUTO";
                }
                String cleaned = rawItem
                        .replaceAll("(?i)(?:in\\s+offhand|offhand|in\\s+mainhand|mainhand|in\\s+right\\s+hand|right\\s+hand|в\\s+левую\\s+руку|во\\s+вторую\\s+руку|в\\s+правую\\s+руку|в\\s+основную\\s+руку|в\\s+руки|в\\s+руку|в\\s+левую|в\\s+правую)", " ")
                        .replaceAll("\\s+", " ")
                        .trim();
                yield new GregCommandParser.ParsedCommand(GregCommandParser.Action.EQUIP_ITEM, 0,
                        cleaned.isEmpty() ? rawItem : cleaned, slotHint);
            }
            case "UNEQUIP_ITEM" -> buildVoiceUnequipCommand(itemName);
            case "BOARD_BOAT" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.BOARD_BOAT, 0);
            case "LEAVE_BOAT" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.LEAVE_BOAT, 0);
            case "CRAFT_BREAD" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.CRAFT_BREAD, 0);
            case "BIND_CHEST_CATEGORY" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.BIND_CHEST_CATEGORY, 0, normalizeVoiceChestCategory(chestCategory), null
            );
            case "STATUS" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.STATUS, 0);
            case "GO_THERE" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.PRONOUN_GO_THERE, 0);
            case "ATTACK_TARGET" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.PRONOUN_ATTACK, 0);
            case "INSPECT_HAND" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.INSPECT_HAND, 0);
            case "INSPECT_LOOKED" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.INSPECT_LOOKED, 0);
            case "INSPECT_TRADES" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.INSPECT_TRADES, 0);
            case "SET_REMINDER" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.SET_REMINDER,
                    clampInt(amount > 0 ? amount : 60, 5, 3600),
                    (itemName == null || itemName.isBlank()) ? "время вышло" : itemName.trim(),
                    null
            );
            case "COLLECT_DROPS" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.COLLECT_DROPS, 0);
            case "READ_TEXT" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.READ_TEXT, 0);
            case "CHECK_INVENTORY" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.CHECK_INVENTORY, 0,
                    (itemName == null || itemName.isBlank()) ? null : itemName.trim(),
                    "ALL"
            );
            case "PLAYER_DOSSIER" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.PLAYER_DOSSIER, 0);
            case "SAVE_WAYPOINT" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.SAVE_WAYPOINT, 0,
                    (waypointName == null || waypointName.isBlank()) ? itemName : waypointName.trim(), null
            );
            case "GO_WAYPOINT" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.GO_WAYPOINT, 0,
                    (waypointName == null || waypointName.isBlank()) ? itemName : waypointName.trim(), null
            );
            case "LIST_WAYPOINTS" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.LIST_WAYPOINTS, 0,
                    (waypointName == null || waypointName.isBlank()) ? null : waypointName.trim(), null
            );
            case "CHECK_BASE" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.CHECK_BASE, 0);
            case "REMEMBER_FACT" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.REMEMBER_FACT, 0,
                    (itemName == null || itemName.isBlank()) ? waypointName : itemName.trim(), null
            );
            case "LIST_MEMORY" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.LIST_MEMORY, 0);
            case "FORGET_FACT" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.FORGET_FACT, 0,
                    (itemName == null || itemName.isBlank()) ? "ALL" : itemName.trim(), null
            );
            case "PICKUP_ITEM" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.PRONOUN_PICKUP, 0,
                    (itemName == null || itemName.isBlank()) ? null : itemName.trim(), null);
            default -> null;
        };
    }

    public static CompletableFuture<VisionFrameResult> requestPlayerVisionFrameAsync(ServerPlayer player) {
        if (player == null) {
            return CompletableFuture.completedFuture(new VisionFrameResult(false, new byte[0], "Игрок не найден."));
        }
        UUID pid = player.getUUID();
        long now = System.currentTimeMillis();
        Long lastMs = LAST_VISION_MS.get(pid);
        if (lastMs != null && (now - lastMs) < VISION_COOLDOWN_MS) {
            int waitSec = (int) Math.max(1, Math.ceil((VISION_COOLDOWN_MS - (now - lastMs)) / 1000.0));
            return CompletableFuture.completedFuture(new VisionFrameResult(false, new byte[0], GregSpeech.visionCooldown(waitSec)));
        }
        if (!ServerPlayNetworking.canSend(player, GregVoicePayloads.VisionRequestS2C.TYPE)) {
            return CompletableFuture.completedFuture(new VisionFrameResult(false, new byte[0], GregSpeech.visionFailed()));
        }
        if (PENDING_VISION.containsKey(pid)) {
            return CompletableFuture.completedFuture(new VisionFrameResult(false, new byte[0], "Уже жду снимок экрана, не части."));
        }
        int reqId = VISION_REQ_SEQ.getAndIncrement();
        CompletableFuture<VisionFrameResult> future = new CompletableFuture<>();
        PendingVision pv = new PendingVision(reqId, future);
        PENDING_VISION.put(pid, pv);
        LAST_VISION_MS.put(pid, now);
        future.completeOnTimeout(
                new VisionFrameResult(false, new byte[0], GregSpeech.visionFailed()),
                VISION_TIMEOUT_SEC,
                TimeUnit.SECONDS
        ).whenComplete((r, err) -> PENDING_VISION.remove(pid, pv));
        ServerPlayNetworking.send(player, new GregVoicePayloads.VisionRequestS2C(reqId));
        return future;
    }

    public static void triggerVisionChat(ServerPlayer player, GregEntity greg, String rawMessage) {
        if (player == null || greg == null) return;
        CompletableFuture<VisionFrameResult> fut = requestPlayerVisionFrameAsync(player);
        if (fut.isDone()) {
            VisionFrameResult immediate = fut.getNow(null);
            if (immediate != null && !immediate.ok()) {
                sayVoice(player, immediate.errorText());
                return;
            }
        }
        sayVoice(player, GregSpeech.visionLooking());
        var server = player.getServer();
        UUID pid = player.getUUID();
        fut.whenComplete((vr, err) -> {
            if (server == null) return;
            server.execute(() -> {
                ServerPlayer live = server.getPlayerList().getPlayer(pid);
                if (live == null) return;
                GregEntity liveGreg = findGreg(live);
                if (liveGreg == null) return;
                if (err != null || vr == null || !vr.ok() || vr.jpegBytes() == null || vr.jpegBytes().length == 0) {
                    sayVoice(live, (vr != null && vr.errorText() != null && !vr.errorText().isBlank())
                            ? vr.errorText()
                            : GregSpeech.visionFailed());
                    return;
                }
                GregAiService.requestVisionChatReply(liveGreg, live, rawMessage, vr.jpegBytes());
            });
        });
    }

    private static void handleVisionFrameFromClient(ServerPlayer player, int reqId, byte[] jpegBytes) {
        if (player == null) return;
        UUID pid = player.getUUID();
        PendingVision pv = PENDING_VISION.get(pid);
        if (pv == null || pv.requestId() != reqId) {
            return;
        }
        PENDING_VISION.remove(pid, pv);
        if (jpegBytes == null || jpegBytes.length == 0 || jpegBytes.length > GregVoicePayloads.MAX_VISION_JPEG_BYTES) {
            pv.future().complete(new VisionFrameResult(false, new byte[0], GregSpeech.visionFailed()));
            return;
        }
        pv.future().complete(new VisionFrameResult(true, jpegBytes, ""));
    }

    private static void clearPendingVision(UUID pid) {
        PendingVision pv = PENDING_VISION.remove(pid);
        if (pv != null && !pv.future().isDone()) {
            pv.future().complete(new VisionFrameResult(false, new byte[0], "Игрок отключился."));
        }
    }

    private static int clampInt(int v, int min, int max) {
        if (v < min) return min;
        if (v > max) return max;
        return v;
    }

    private static String normalizeVoiceWood(String wood) {
        if (wood == null || wood.isBlank()) return null;
        String w = wood.trim().toLowerCase(Locale.ROOT);
        return switch (w) {
            case "oak", "birch", "spruce", "jungle", "acacia", "dark_oak", "mangrove", "cherry" -> w;
            default -> GregPolicy.wood(w);
        };
    }

    private static String normalizeVoiceOre(String ore) {
        if (ore == null || ore.isBlank()) return "ANY";
        String o = ore.trim().toUpperCase(Locale.ROOT);
        return switch (o) {
            case "ANY", "COAL", "IRON", "COPPER", "GOLD", "REDSTONE", "LAPIS", "DIAMOND", "EMERALD",
                 "STONE", "DEEPSLATE", "DIRT", "SAND", "GRAVEL", "CLAY" -> o;
            default -> "ANY";
        };
    }

    private static String normalizeVoiceMineStyle(String style) {
        if (style == null || style.isBlank()) return "AUTO";
        String s = style.trim().toUpperCase(Locale.ROOT);
        return switch (s) {
            case "AUTO", "TUNNEL", "STAIR_DOWN" -> s;
            default -> "AUTO";
        };
    }

    private static String normalizeVoiceCrop(String crop) {
        if (crop == null || crop.isBlank()) return "ANY";
        String c = crop.trim().toUpperCase(Locale.ROOT);
        return switch (c) {
            case "ANY", "WHEAT", "CARROT", "POTATO", "BEETROOT", "NETHER_WART" -> c;
            default -> GregCommandParser.extractCropFilter(crop);
        };
    }

    private static String normalizeVoiceGiveItemKey(String itemName) {
        if (itemName == null || itemName.isBlank()) return null;
        String upper = itemName.trim().toUpperCase(Locale.ROOT);
        return switch (upper) {
            case "FOOD", "BREAD", "TORCH", "IRON", "COAL", "GOLD", "DIAMOND",
                 "COPPER", "EMERALD", "REDSTONE", "LAPIS", "WOOD", "PLANKS",
                 "STICK", "STONE", "SEEDS", "WHEAT", "CARROT", "POTATO",
                 "BONE_MEAL", "ARROW", "PICKAXE", "AXE", "SWORD", "SHOVEL",
                 "HOE", "BOW", "SHIELD", "FISHING_ROD", "FISH", "WOOL",
                 "LEATHER", "DIRT", "SAND", "GLASS", "WATER_BUCKET" -> upper;
            default -> GregCommandParser.extractGiveItemKey(itemName);
        };
    }

    private static String normalizeVoiceChestCategory(String cat) {
        if (cat == null || cat.isBlank()) return "GENERAL";
        String upper = cat.trim().toUpperCase(Locale.ROOT);
        return switch (upper) {
            case "ORE_STONE", "WOOD_PLANTS", "FOOD_CROPS", "GENERAL" -> upper;
            case "ORE", "STONE", "ORES" -> "ORE_STONE";
            case "WOOD", "PLANTS" -> "WOOD_PLANTS";
            case "FOOD", "CROPS" -> "FOOD_CROPS";
            default -> "GENERAL";
        };
    }

    private boolean tryBindLookedChest(ServerPlayer player, GregEntity greg) {
        return tryBindLookedChestCategory(player, greg, GregEntity.ChestCategory.GENERAL);
    }

    public static boolean tryBindLookedChestCategory(ServerPlayer player, GregEntity greg, GregEntity.ChestCategory category) {
        HitResult hit = player.pick(5.0, 0.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        BlockEntity be = player.serverLevel().getBlockEntity(pos);
        if (be instanceof Container) {
            greg.setCategoryChestPos(category, pos);
            return true;
        }
        return false;
    }

    private static boolean isLongRangeRadioAction(String act) {
        return switch (act) {
            case "TELEPORT", "WHERE_ARE_WE", "STATUS", "GO_HOME", "FOLLOW", "STAY",
                 "CANCEL_TASK", "CHECK_BASE", "CHECK_INVENTORY", "LIST_WAYPOINTS",
                 "LIST_MEMORY", "APOLOGIZE" -> true;
            default -> false;
        };
    }

    private static boolean isCrossDimensionRadioAction(String act) {
        return switch (act) {
            case "TELEPORT", "WHERE_ARE_WE", "STATUS", "APOLOGIZE" -> true;
            default -> false;
        };
    }

    public static GregEntity findGreg(ServerPlayer player) {
        if (player == null) return null;
        for (Entity entity : player.serverLevel().getAllEntities()) {
            if (entity instanceof GregEntity g && g.isAlive() && player.getUUID().equals(g.getOwnerUuid())) {
                return g;
            }
        }
        if (player.getServer() != null) {
            ServerLevel current = player.serverLevel();
            for (ServerLevel lvl : player.getServer().getAllLevels()) {
                if (lvl == current) continue;
                for (Entity entity : lvl.getAllEntities()) {
                    if (entity instanceof GregEntity g && g.isAlive() && player.getUUID().equals(g.getOwnerUuid())) {
                        return g;
                    }
                }
            }
        }
        return null;
    }

    public static void openWandMenu(ServerPlayer player) {
        GregEntity greg = findGreg(player);
        ServerPlayNetworking.send(player, buildWandState(player, greg));
    }

    private static GregWandPayloads.WandStateS2C buildWandState(ServerPlayer player, GregEntity greg) {
        boolean subtitles = GregAiService.isVoiceSubtitlesEnabled(player != null ? player.getUUID() : null);
        if (greg == null) {
            return new GregWandPayloads.WandStateS2C(
                    false, "", "", "", "", "", false, "ASK",
                    subtitles
            );
        }
        String chest = greg.getLinkedChestPos() == null
                ? "не задан"
                : greg.getLinkedChestPos().getX() + " " + greg.getLinkedChestPos().getY() + " " + greg.getLinkedChestPos().getZ();
        String furnace = greg.getLinkedFurnacePos() == null
                ? "не задана"
                : greg.getLinkedFurnacePos().getX() + " " + greg.getLinkedFurnacePos().getY() + " " + greg.getLinkedFurnacePos().getZ();
        String home = greg.getHomePos() == null
                ? "не задан"
                : greg.getHomePos().getX() + " " + greg.getHomePos().getY() + " " + greg.getHomePos().getZ();
        String modeRu = switch (greg.getMode()) {
            case FOLLOW -> "За тобой";
            case STAY -> "Стоит";
            case GUARD -> "Охрана";
            case GO_HOME -> "Домой";
            case CHOP_WOOD -> "Рубка";
            case FISH -> "Рыбалка";
            case HUNT_FOOD -> "Охота";
            case MINE_ORE -> "Шахта";
            case SMELT -> "Печь";
            case BUILD -> "Стройка";
            case FARM -> "Ферма";
            case DELIVERING -> "Доставка";
            case GO_CONTEXT_POS -> "К метке";
            case PICKUP_ITEM -> "Сбор";
            case GIVE_ITEM -> "Выдача";
            case BOARD_BOAT -> "В лодку";
            case CRAFT_BREAD -> "Хлеб";
            case COLLECT_DROPS -> "Сбор лута";
            case TAKE_FROM_CONTAINER -> "Забор";
        };
        String status = "HP " + Math.round(greg.getHealth()) + "/" + Math.round(greg.getMaxHealth())
                + " | Настр. " + greg.getMood()
                + " | " + modeRu;
        return new GregWandPayloads.WandStateS2C(
                true,
                status,
                chest,
                furnace,
                home,
                greg.getZoneSummaryText(),
                greg.isAutoTorchesEnabled(),
                greg.getDeliveryMode().name(),
                subtitles
        );
    }

    private static GregCommandParser.ParsedCommand buildVoiceUnequipCommand(String rawItem) {
        String s = rawItem == null ? "" : rawItem.trim();
        String low = s.toLowerCase(java.util.Locale.ROOT).replace('ё', 'е');
        if (low.equals("unequip")) {
            return new GregCommandParser.ParsedCommand(GregCommandParser.Action.UNEQUIP_ITEM, 0, "", "AUTO");
        }
        String cleaned = s
                .replaceAll("(?iu)(?:^|\\s+)(?:unequip|убери|сними|снять|спрячь|положи|переложи|в\\s+инвентарь|в\\s+рюкзак|в\\s+сумку|из\\s+рук|из\\s+руки|из\\s+левой\\s+руки|из\\s+правой\\s+руки|с\\s+себя|offhand)(?=\\s|$)", " ")
                .replaceAll("\\s+", " ")
                .trim();
        String cLow = cleaned.toLowerCase(java.util.Locale.ROOT).replace('ё', 'е');
        String hint;
        if (cLow.contains("ботин") || cLow.contains("сапог") || cLow.contains("boots")) hint = "FEET";
        else if (cLow.contains("шлем") || cLow.contains("helmet")) hint = "HEAD";
        else if (cLow.contains("нагруд") || cLow.contains("chestplate")) hint = "CHEST";
        else if (cLow.contains("понож") || cLow.contains("штан") || cLow.contains("leggings")) hint = "LEGS";
        else if (cLow.contains("брон") || cLow.contains("armor")) hint = "ARMOR_ALL";
        else if (cLow.equals("все") || cLow.equals("all")) hint = "ALL";
        else if (low.contains("offhand") || low.contains("лев") || low.contains("втор") || cLow.contains("щит") || cLow.contains("shield")) hint = "OFFHAND";
        else hint = "AUTO";
        return new GregCommandParser.ParsedCommand(GregCommandParser.Action.UNEQUIP_ITEM, 0, cleaned, hint);
    }

    private void handleWandAction(ServerPlayer player, String actionId) {
        if (actionId == null) {
            openWandMenu(player);
            return;
        }
        if (!GregEntity.playerHasWand(player)) {
            return;
        }
        if ("VOICE_TOGGLE_SUBTITLES".equals(actionId)) {
            GregAiService.toggleVoiceSubtitles(player.getUUID());
            openWandMenu(player);
            return;
        }
        GregEntity greg = findGreg(player);
        if (greg == null) {
            openWandMenu(player);
            return;
        }
        switch (actionId) {
            case "FOLLOW" -> executeAction(player, new GregCommandParser.ParsedCommand(GregCommandParser.Action.FOLLOW, 0), true, "");
            case "STAY" -> executeAction(player, new GregCommandParser.ParsedCommand(GregCommandParser.Action.STAY, 0), true, "");
            case "GUARD" -> executeAction(player, new GregCommandParser.ParsedCommand(GregCommandParser.Action.GUARD, 0), true, "");
            case "HOME" -> executeAction(player, new GregCommandParser.ParsedCommand(GregCommandParser.Action.GO_HOME, 0), true, "");
            case "TP" -> executeAction(player, new GregCommandParser.ParsedCommand(GregCommandParser.Action.TELEPORT, 0), true, "");
            case "DEL_ASK" -> {
                greg.setDeliveryMode(GregEntity.DeliveryMode.ASK);
                say(player, GregSpeech.modeAsk());
            }
            case "DEL_OWNER" -> {
                greg.setDeliveryMode(GregEntity.DeliveryMode.TO_OWNER);
                say(player, GregSpeech.modeOwner());
            }
            case "DEL_CHEST" -> {
                if (greg.hasAnyLinkedChest()) {
                    greg.setDeliveryMode(GregEntity.DeliveryMode.TO_CHEST);
                    say(player, GregSpeech.chestModeExisting());
                } else {
                    say(player, GregSpeech.chestNotFound());
                }
            }
            case "DEL_KEEP" -> {
                greg.setDeliveryMode(GregEntity.DeliveryMode.KEEP);
                say(player, GregSpeech.modeKeep());
            }
            case "CHOP" -> executeAction(player, new GregCommandParser.ParsedCommand(GregCommandParser.Action.CHOP_WOOD, 16), true, "");
            case "FISH" -> executeAction(player, new GregCommandParser.ParsedCommand(GregCommandParser.Action.FISH, 8), true, "");
            case "MINE" -> executeAction(player, new GregCommandParser.ParsedCommand(GregCommandParser.Action.MINE_ORE, 16, "ANY", "AUTO"), true, "");
            case "HUNT" -> executeAction(player, new GregCommandParser.ParsedCommand(GregCommandParser.Action.HUNT_FOOD, 10), true, "");
            case "FARM" -> executeAction(player, new GregCommandParser.ParsedCommand(GregCommandParser.Action.FARM, 0, "ANY", null), true, "");
            case "SMELT" -> executeAction(player, new GregCommandParser.ParsedCommand(GregCommandParser.Action.SMELT, 0), true, "");
            case "TOGGLE_TORCHES" -> {
                boolean next = !greg.isAutoTorchesEnabled();
                greg.setAutoTorchesEnabled(next);
                say(player, next ? GregSpeech.torchesOn() : GregSpeech.torchesOff());
            }
            case "BUILD_FLATTEN" -> executeAction(player, new GregCommandParser.ParsedCommand(GregCommandParser.Action.BUILD_AREA, 0, "FLATTEN", null), true, "");
            case "BUILD_FLOOR" -> executeAction(player, new GregCommandParser.ParsedCommand(GregCommandParser.Action.BUILD_AREA, 0, "FLOOR", null), true, "");
            case "BUILD_WALLS" -> executeAction(player, new GregCommandParser.ParsedCommand(GregCommandParser.Action.BUILD_AREA, 3, "WALLS", "SOLID"), true, "");
            case "BUILD_FENCE" -> executeAction(player, new GregCommandParser.ParsedCommand(GregCommandParser.Action.BUILD_AREA, 1, "WALLS", "FENCE"), true, "");
            case "CLEAR_ZONE" -> {
                greg.clearBuildZone();
                say(player, GregSpeech.wandZoneCleared());
            }
            default -> {}
        }
        openWandMenu(player);
    }

    public static void sayVoice(ServerPlayer player, String text) {
        if (player != null && text != null && !text.isBlank()) {
            player.displayClientMessage(Component.literal("<Грег> " + text), false);
        }
    }

    public static void sayVoiceSubtitle(ServerPlayer player, String text) {
        if (player != null && text != null && !text.isBlank()) {
            player.displayClientMessage(Component.literal("§7[Голос] §r<Грег> " + text), false);
        }
    }

    private void say(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal("<Грег> " + text), false);
    }
}