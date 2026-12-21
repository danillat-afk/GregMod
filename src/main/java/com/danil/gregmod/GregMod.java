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
        GregEntity greg = findGreg(player);
        if (greg == null) {
            player.displayClientMessage(Component.literal("Сначала призови Грега командой /greg summon"), false);
            return;
        }

        if (fromSlashCommand && cmd.isActionCommand()) {
            GregAiService.markNewPlayerMessage(player.getUUID());
        }

        // Проверка микро-забастовки только для рабочих чат-команд (слэш-команды всегда работают)
        if (!fromSlashCommand
                && (cmd.action() == GregCommandParser.Action.CHOP_WOOD
                || cmd.action() == GregCommandParser.Action.FISH
                || cmd.action() == GregCommandParser.Action.HUNT_FOOD
                || cmd.action() == GregCommandParser.Action.MINE_ORE
                || cmd.action() == GregCommandParser.Action.SMELT
                || cmd.action() == GregCommandParser.Action.BUILD_AREA
                || cmd.action() == GregCommandParser.Action.BREAK_LOOKED
                || cmd.action() == GregCommandParser.Action.GUARD
                || cmd.action() == GregCommandParser.Action.PRONOUN_ATTACK)) {
            if (GregDialogueEngine.checkStrikeBlock(greg, player)) {
                return;
            }
            if (GregDialogueEngine.tryStartBargain(greg, player, cmd)) {
                return;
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
                say(player, arriveMsg + shoutSuffix);
            }
            case FOLLOW -> {
                greg.setMode(GregEntity.Mode.FOLLOW);
                greg.openChatSession(400);
                say(player, GregSpeech.follow(tier) + queueSuffix + shoutSuffix);
            }
            case STAY -> {
                greg.clearQueuedTask();
                greg.setMode(GregEntity.Mode.STAY);
                greg.openChatSession(400);
                say(player, GregSpeech.stay(tier) + shoutSuffix);
            }
            case GUARD -> {
                greg.setMode(GregEntity.Mode.GUARD);
                greg.openChatSession(400);
                String risk = GregDialogueEngine.buildRiskForecast(greg, cmd.action());
                say(player, GregSpeech.guard(tier) + risk + queueSuffix + shoutSuffix);
            }
            case STATUS -> {
                greg.openChatSession(400);
                say(player, greg.getStatusText() + shoutSuffix);
            }
            case HELP -> {
                greg.openChatSession(400);
                say(player, GregSpeech.help());
            }
            case SET_HOME -> {
                BlockPos pos = greg.setHomeFromPlayer(player);
                greg.setContextPos(pos, player.level().dimension().location().toString(), "дом");
                greg.openChatSession(400);
                say(player, GregSpeech.homeSet(pos.getX(), pos.getY(), pos.getZ()) + queueSuffix + shoutSuffix);
            }
            case GO_HOME -> {
                greg.openChatSession(400);
                if (!greg.commandGoHome(player, queueSuffix + shoutSuffix)) {
                    greg.clearQueuedTask();
                }
            }
            case CHOP_WOOD -> {
                greg.startChoppingWood(cmd.amount(), cmd.textA());
                boolean hasTool = !greg.getMainHandItem().isEmpty();
                greg.openChatSession(400);
                String risk = GregDialogueEngine.buildRiskForecast(greg, cmd.action());
                say(player, GregSpeech.chopStart(cmd.amount(), hasTool, tier) + risk + queueSuffix + shoutSuffix);
            }
            case FISH -> {
                greg.openChatSession(400);
                if (greg.startFishing(cmd.amount())) {
                    String risk = GregDialogueEngine.buildRiskForecast(greg, cmd.action());
                    say(player, GregSpeech.fishStart(cmd.amount(), tier) + risk + queueSuffix + shoutSuffix);
                } else {
                    greg.clearQueuedTask();
                    say(player, GregSpeech.fishNoRod() + shoutSuffix);
                }
            }
            case HUNT_FOOD -> {
                greg.openChatSession(400);
                greg.startHuntingFood(cmd.amount());
                String risk = GregDialogueEngine.buildRiskForecast(greg, cmd.action());
                say(player, GregSpeech.huntStart(cmd.amount(), tier) + risk + queueSuffix + shoutSuffix);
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
                    say(player, startMsg + risk + queueSuffix + shoutSuffix);
                } else {
                    greg.clearQueuedTask();
                    say(player, GregSpeech.mineNoPickaxe() + shoutSuffix);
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
                say(player, GregSpeech.wandGiven() + shoutSuffix);
            }
            case SMELT -> {
                greg.openChatSession(400);
                if (!greg.startSmelting(player)) {
                    greg.clearQueuedTask();
                }
            }
            case BUILD_AREA -> {
                greg.openChatSession(400);
                GregEntity.BuildJob job = GregEntity.BuildJob.fromName(cmd.textA());
                boolean fence = "FENCE".equalsIgnoreCase(cmd.textB());
                greg.startBuilding(player, job, cmd.amount(), fence);
            }
            case BREAK_LOOKED -> {
                greg.openChatSession(400);
                boolean preferOverhead = "OVERHEAD".equalsIgnoreCase(cmd.textA());
                int count = greg.startBreakingLookedBlock(player, preferOverhead);
                if (count > 0) {
                    say(player, GregSpeech.breakLookedStart(count) + queueSuffix + shoutSuffix);
                } else {
                    greg.clearQueuedTask();
                    say(player, GregSpeech.breakLookedNothing() + shoutSuffix);
                }
            }
            case PLACE_TORCH -> {
                greg.openChatSession(400);
                greg.setAutoTorchesEnabled(true);
                GregEntity.TorchPlaceResult res = greg.placeTorchNow(player, true);
                switch (res) {
                    case PLACED -> say(player, GregSpeech.torchPlaced() + queueSuffix + shoutSuffix);
                    case NO_TORCHES -> say(player, GregSpeech.torchesEmpty() + shoutSuffix);
                    case NO_SPACE -> say(player, GregSpeech.torchCannotPlace() + shoutSuffix);
                }
            }
            case TORCHES_ON -> {
                greg.openChatSession(400);
                greg.setAutoTorchesEnabled(true);
                say(player, GregSpeech.torchesOn() + queueSuffix + shoutSuffix);
            }
            case TORCHES_OFF -> {
                greg.openChatSession(400);
                greg.setAutoTorchesEnabled(false);
                say(player, GregSpeech.torchesOff() + queueSuffix + shoutSuffix);
            }
            case DELIVERY_CHEST -> {
                greg.openChatSession(400);
                boolean bound = tryBindLookedChest(player, greg);
                if (bound || greg.getLinkedChestPos() != null) {
                    greg.setDeliveryMode(GregEntity.DeliveryMode.TO_CHEST);
                    if (greg.isAwaitingDeliveryChoice()) {
                        greg.handleDeliveryChoice(player, GregEntity.DeliveryMode.TO_CHEST);
                    } else if (!greg.startManualDelivery(player, GregEntity.DeliveryMode.TO_CHEST)) {
                        say(player, (bound ? GregSpeech.chestBound() : GregSpeech.chestNothingToStore()) + queueSuffix + shoutSuffix);
                    }
                } else {
                    greg.clearQueuedTask();
                    say(player, GregSpeech.chestNotFound() + shoutSuffix);
                }
            }
            case DELIVERY_OWNER -> {
                greg.openChatSession(400);
                greg.setDeliveryMode(GregEntity.DeliveryMode.TO_OWNER);
                if (greg.isAwaitingDeliveryChoice()) {
                    greg.handleDeliveryChoice(player, GregEntity.DeliveryMode.TO_OWNER);
                } else if (!greg.startManualDelivery(player, GregEntity.DeliveryMode.TO_OWNER)) {
                    say(player, GregSpeech.ownerNothingToGive() + queueSuffix + shoutSuffix);
                }
            }
            case DELIVERY_KEEP -> {
                greg.openChatSession(400);
                greg.setDeliveryMode(GregEntity.DeliveryMode.KEEP);
                if (greg.isAwaitingDeliveryChoice()) {
                    greg.handleDeliveryChoice(player, GregEntity.DeliveryMode.KEEP);
                } else {
                    say(player, GregSpeech.modeKeep() + queueSuffix + shoutSuffix);
                }
            }
            case DELIVERY_ASK -> {
                greg.openChatSession(400);
                greg.setDeliveryMode(GregEntity.DeliveryMode.ASK);
                say(player, GregSpeech.modeAsk() + queueSuffix + shoutSuffix);
            }

            // Весь разговорник, оракул, отрицания, статистика и свободная болтовня — в GregDialogueEngine
            default -> GregDialogueEngine.handleCommandChat(greg, player, cmd, rawText);
        }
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
        if (greg == null) {
            return new GregWandPayloads.WandStateS2C(false, "", "", "", "", "", false, "ASK");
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
                greg.getDeliveryMode().name()
        );
    }

    private void handleWandAction(ServerPlayer player, String actionId) {
        GregEntity greg = findGreg(player);
        if (greg == null || actionId == null) {
            openWandMenu(player);
            return;
        }
        if (!GregEntity.playerHasWand(player)) {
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