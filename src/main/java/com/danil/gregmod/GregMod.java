package com.danil.gregmod;

import com.danil.gregmod.voice.GregVoiceBridge;
import com.danil.gregmod.voice.GregVoicePayloads;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;
import java.util.Locale;

public class GregMod implements ModInitializer {

    public static final String MOD_ID = "gregmod";
    private static volatile GregMod instance;

    public record VoiceCommandResult(boolean ok, String resultText) {}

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
            GregAiService.onPlayerDisconnect(handler.player.getUUID());
            GregVoiceBridge.onPlayerDisconnect(handler.player.getUUID());
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> GregVoiceBridge.onServerStopping());

        PayloadTypeRegistry.playS2C().register(GregWandPayloads.WandStateS2C.TYPE, GregWandPayloads.WandStateS2C.CODEC);
        PayloadTypeRegistry.playC2S().register(GregWandPayloads.WandActionC2S.TYPE, GregWandPayloads.WandActionC2S.CODEC);
        PayloadTypeRegistry.playC2S().register(GregVoicePayloads.VoicePttC2S.TYPE, GregVoicePayloads.VoicePttC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(GregWandPayloads.WandActionC2S.TYPE, (payload, context) ->
                context.server().execute(() -> handleWandAction(context.player(), payload.actionId()))
        );
        ServerPlayNetworking.registerGlobalReceiver(GregVoicePayloads.VoicePttC2S.TYPE, (payload, context) ->
                context.server().execute(() -> GregVoiceBridge.onPttState(context.player(), payload.active()))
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
                        greg.openChatSession(400);
                        say(sp, GregSpeech.witnessCreeperIgnite());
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
                    greg.openChatSession(400);
                    say(sp, GregSpeech.witnessVillagerHit());
                }
                return;
            }

            if (entity instanceof Creeper && sp.distanceToSqr(entity) < 16.0) {
                if (greg.canWitnessCreeperMelee()) {
                    greg.resetWitnessCreeperMelee();
                    greg.addTrait(GregEntity.RelationshipTrait.RECKLESS, 1);
                    greg.openChatSession(400);
                    say(sp, GregSpeech.witnessCreeperMelee());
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
                greg.openChatSession(400);
                say(sp, GregSpeech.witnessPassiveHit());
            }
        });

        // ПКМ «Жезлом Грега» по блокам и воскрешение «Жетоном Грега»
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (hand != InteractionHand.MAIN_HAND) {
                return InteractionResult.PASS;
            }
            ItemStack stack = player.getItemInHand(hand);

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
                        say(sp, GregSpeech.wandBoundFurnace(clicked.getX(), clicked.getY(), clicked.getZ()));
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

                // 1. Ответ на вопрос «куда складывать добычу»
                if (greg.isAwaitingDeliveryChoice()) {
                    GregCommandParser.Action answer = GregCommandParser.parseDeliveryAnswer(raw);
                    if (answer == GregCommandParser.Action.DELIVERY_CHEST) {
                        if (tryBindLookedChest(sender, greg) || greg.getLinkedChestPos() != null) {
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
            queueSuffix = " " + GregSpeech.queuedTaskAck();
        } else if (cmd.isActionCommand()) {
            greg.clearQueuedTask();
        }

        boolean ok = true;
        switch (cmd.action()) {
            case TELEPORT -> {
                greg.clearQueuedTask();
                greg.teleportTo(player.getX() + 2.0, player.getY(), player.getZ() + 2.0);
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
            }
            case GO_HOME -> {
                greg.openChatSession(400);
                if (!greg.commandGoHome(player, queueSuffix + shoutSuffix)) {
                    greg.clearQueuedTask();
                    ok = false;
                    if (capture != null) capture.append("Точка дома не задана или в другом измерении.");
                } else if (capture != null) {
                    capture.append("Грег пошёл домой.");
                }
            }
            case CHOP_WOOD -> {
                greg.startChoppingWood(cmd.amount(), cmd.textA());
                boolean hasTool = !greg.getMainHandItem().isEmpty();
                greg.openChatSession(400);
                String risk = GregDialogueEngine.buildRiskForecast(greg, cmd.action());
                if (capture != null) {
                    capture.append("Начал рубить ")
                            .append(cmd.textA() == null ? "дерево" : cmd.textA())
                            .append(" (цель: ").append(cmd.amount()).append(" брёвен")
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
            }
            case SMELT -> {
                greg.openChatSession(400);
                if (!greg.startSmelting(player)) {
                    greg.clearQueuedTask();
                    ok = false;
                    if (capture != null) capture.append("Не удалось запустить плавку (проверь печь, сырьё или топливо).");
                } else if (capture != null) {
                    capture.append("Грег пошёл плавить ресурсы в привязанную печь.");
                }
            }
            case BUILD_AREA -> {
                greg.openChatSession(400);
                GregEntity.BuildJob job = GregEntity.BuildJob.fromName(cmd.textA());
                boolean fence = "FENCE".equalsIgnoreCase(cmd.textB());
                greg.startBuilding(player, job, cmd.amount(), fence);
                if (capture != null) {
                    boolean started = greg.getMode() == GregEntity.Mode.BUILD;
                    ok = started;
                    capture.append(started
                            ? ("Грег начал стройку: " + job.name() + (fence ? " (забор)" : "") + ".")
                            : "Не удалось начать стройку (проверь выделенную зону или материалы).");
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
                    case PLACED -> emitReply(player, GregSpeech.torchPlaced() + queueSuffix + shoutSuffix, capture);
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
            }
            case TORCHES_OFF -> {
                greg.openChatSession(400);
                greg.setAutoTorchesEnabled(false);
                emitReply(player, GregSpeech.torchesOff() + queueSuffix + shoutSuffix, capture);
            }
            case DELIVERY_CHEST -> {
                greg.openChatSession(400);
                boolean bound = tryBindLookedChest(player, greg);
                if (bound || greg.getLinkedChestPos() != null) {
                    greg.setDeliveryMode(GregEntity.DeliveryMode.TO_CHEST);
                    if (greg.isAwaitingDeliveryChoice()) {
                        greg.handleDeliveryChoice(player, GregEntity.DeliveryMode.TO_CHEST);
                        if (capture != null) capture.append("Режим доставки: сундук.");
                    } else if (!greg.startManualDelivery(player, GregEntity.DeliveryMode.TO_CHEST)) {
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
            case DELIVERY_OWNER -> {
                greg.openChatSession(400);
                greg.setDeliveryMode(GregEntity.DeliveryMode.TO_OWNER);
                if (greg.isAwaitingDeliveryChoice()) {
                    greg.handleDeliveryChoice(player, GregEntity.DeliveryMode.TO_OWNER);
                    if (capture != null) capture.append("Режим доставки: владельцу.");
                } else if (!greg.startManualDelivery(player, GregEntity.DeliveryMode.TO_OWNER)) {
                    ok = false;
                    emitReply(player, GregSpeech.ownerNothingToGive() + queueSuffix + shoutSuffix, capture);
                } else if (capture != null) {
                    capture.append("Грег пошёл отдавать добычу игроку.");
                }
            }
            case DELIVERY_KEEP -> {
                greg.openChatSession(400);
                greg.setDeliveryMode(GregEntity.DeliveryMode.KEEP);
                if (greg.isAwaitingDeliveryChoice()) {
                    greg.handleDeliveryChoice(player, GregEntity.DeliveryMode.KEEP);
                } else {
                    emitReply(player, GregSpeech.modeKeep() + queueSuffix + shoutSuffix, capture);
                }
                if (capture != null && capture.isEmpty()) capture.append("Режим доставки: оставлять у себя.");
            }
            case DELIVERY_ASK -> {
                greg.openChatSession(400);
                greg.setDeliveryMode(GregEntity.DeliveryMode.ASK);
                emitReply(player, GregSpeech.modeAsk() + queueSuffix + shoutSuffix, capture);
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
            String cropType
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
        if (greg.level() != player.level() || greg.distanceToSqr(player) > (double) radius * radius) {
            return new VoiceCommandResult(false, "Грег слишком далеко (радиус " + radius + " бл.).");
        }
        String act = actionName == null ? "" : actionName.trim().toUpperCase(Locale.ROOT);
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

        GregCommandParser.ParsedCommand cmd = switch (act) {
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
                    null
            );
            case "BUILD_WALLS" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.BUILD_AREA,
                    amount > 0 ? clampInt(amount, 1, 6) : 3,
                    "WALLS",
                    "SOLID"
            );
            case "BUILD_FENCE" -> new GregCommandParser.ParsedCommand(
                    GregCommandParser.Action.BUILD_AREA, 1, "WALLS", "FENCE"
            );
            case "BREAK_LOOKED" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.BREAK_LOOKED, 0);
            case "PLACE_TORCH" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.PLACE_TORCH, 0);
            case "TORCHES_ON" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.TORCHES_ON, 0);
            case "TORCHES_OFF" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.TORCHES_OFF, 0);
            case "DELIVERY_CHEST" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.DELIVERY_CHEST, 0);
            case "DELIVERY_OWNER" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.DELIVERY_OWNER, 0);
            case "DELIVERY_KEEP" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.DELIVERY_KEEP, 0);
            case "DELIVERY_ASK" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.DELIVERY_ASK, 0);
            case "GIVE_WAND" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.GIVE_WAND, 0);
            case "STATUS" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.STATUS, 0);
            case "GO_THERE" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.PRONOUN_GO_THERE, 0);
            case "ATTACK_TARGET" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.PRONOUN_ATTACK, 0);
            case "PICKUP_ITEM" -> new GregCommandParser.ParsedCommand(GregCommandParser.Action.PRONOUN_PICKUP, 0);
            default -> null;
        };

        if (cmd == null) {
            return new VoiceCommandResult(false, "Неизвестное или недоступное действие: " + act);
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
            case "ANY", "COAL", "IRON", "COPPER", "GOLD", "REDSTONE", "LAPIS", "DIAMOND", "EMERALD" -> o;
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

    private boolean tryBindLookedChest(ServerPlayer player, GregEntity greg) {
        HitResult hit = player.pick(5.0, 0.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        BlockEntity be = player.serverLevel().getBlockEntity(pos);
        if (be instanceof Container) {
            greg.setLinkedChestPos(pos);
            return true;
        }
        return false;
    }

    public static GregEntity findGreg(ServerPlayer player) {
        if (player == null) return null;
        for (Entity entity : player.serverLevel().getAllEntities()) {
            if (entity instanceof GregEntity g && g.isAlive() && player.getUUID().equals(g.getOwnerUuid())) {
                return g;
            }
        }
        return null;
    }

    public static void openWandMenu(ServerPlayer player) {
        GregEntity greg = findGreg(player);
        ServerPlayNetworking.send(player, buildWandState(greg));
    }

    private static GregWandPayloads.WandStateS2C buildWandState(GregEntity greg) {
        GregAiService.VoiceConfig vcfg = GregAiService.getVoiceConfig();
        int limitPct = GregVoiceBridge.getApproxRemainingLimitPercent();
        if (greg == null) {
            return new GregWandPayloads.WandStateS2C(
                    false, "", "", "", "", "", false, "ASK",
                    vcfg.subtitles(), limitPct, vcfg.voiceName()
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
                vcfg.subtitles(),
                limitPct,
                vcfg.voiceName()
        );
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
            GregAiService.toggleVoiceSubtitles();
            openWandMenu(player);
            return;
        }
        if ("VOICE_CYCLE_VOICE".equals(actionId)) {
            GregAiService.cycleVoiceName();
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
                if (greg.getLinkedChestPos() != null) {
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

    private void say(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal("<Грег> " + text), false);
    }
}