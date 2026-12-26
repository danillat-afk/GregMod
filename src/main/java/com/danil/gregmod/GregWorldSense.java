package com.danil.gregmod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * World-sensing helpers:
 * - Line-of-sight inspection of any block or mob (including modded namespace)
 * - Reading signs and written/writable books
 * - Auditing Greg's backpack and bound chests
 * - Player dossier from real vanilla ServerStatsCounter
 * - Structure detection and playing jukebox detection
 */
public final class GregWorldSense {

    public record LookedTargetResult(boolean found, String chatReply, String aiSummary) {}
    public record TradeInspectResult(boolean found, String chatReply, String aiSummary) {}
    public record ReadTextResult(boolean found, String sourceLabel, String text, String chatReply) {}
    public record StockAuditResult(String chatReply, String aiSummary) {}
    public record BaseReportResult(boolean hasAnything, String chatReply, String aiSummary) {}
    public record DossierResult(String chatReply, String aiSummary) {}
    public record StructureInfo(String key, String labelRu) {}
    public record JukeboxInfo(BlockPos pos, String songName) {}

    private GregWorldSense() {}

    public static LookedTargetResult inspectLookedTarget(GregEntity greg, ServerPlayer player) {
        double range = 20.0;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(range));

        // Raycast blocks first so entities behind walls can NEVER be inspected (no wall-hack!)
        HitResult blockHit = player.pick(range, 0.0f, false);
        double maxDistSq = range * range;
        if (blockHit.getType() != HitResult.Type.MISS) {
            maxDistSq = eye.distanceToSqr(blockHit.getLocation());
        }

        AABB searchBox = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                player,
                eye,
                end,
                searchBox,
                e -> !e.isSpectator() && e.isPickable() && e != player && e != greg,
                maxDistSq
        );

        // Also check dropped ItemEntity along the ray (isPickable() is false on ItemEntity in MC).
        // Strictly capped by block/entity hit distance so items behind walls are NEVER seen.
        double itemMaxDistSq = (entityHit != null) ? eye.distanceToSqr(entityHit.getLocation()) : maxDistSq;
        ItemEntity lookedDrop = findLookedDroppedItem(player, range, itemMaxDistSq);
        if (lookedDrop != null) {
            greg.getLookControl().setLookAt(lookedDrop, 30.0f, 30.0f);
            ItemStack st = lookedDrop.getItem();
            GregItemCatalog.ItemInfo info = GregItemCatalog.inspect(st);
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(st.getItem());
            String modSuffix = "minecraft".equals(itemId.getNamespace()) ? "" : (" [мод: " + itemId.getNamespace() + "]");
            String desc = info.describeDetailed() + modSuffix;
            return new LookedTargetResult(
                    true,
                    GregSpeech.inspectDroppedItem(desc, info.category().labelRu()),
                    "игрок смотрит на лежащий на земле предмет: " + desc
            );
        }

        if (entityHit != null) {
            Entity ent = entityHit.getEntity();
            greg.getLookControl().setLookAt(ent, 30.0f, 30.0f);
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(ent.getType());
            String modSuffix = "minecraft".equals(id.getNamespace()) ? "" : (" [мод: " + id.getNamespace() + "]");
            String name = ent.getName().getString() + modSuffix;

            if (ent instanceof LivingEntity le) {
                int hp = Math.round(le.getHealth());
                int maxHp = Math.round(le.getMaxHealth());
                boolean hostile = le instanceof Monster || le instanceof Enemy;
                String kind = hostile ? "враждебный" : "мирный";
                String armorPart = le.getArmorValue() > 0 ? (", броня " + le.getArmorValue()) : "";
                String aiSummary = "игрок смотрит на моба: " + name + ", " + kind + ", HP " + hp + "/" + maxHp + armorPart;
                return new LookedTargetResult(true, GregSpeech.inspectEntity(name, hp, maxHp, hostile), aiSummary);
            }
            return new LookedTargetResult(true, GregSpeech.inspectGenericObject(name), "игрок смотрит на объект: " + name);
        }

        if (blockHit instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = bhr.getBlockPos();
            ServerLevel sl = player.serverLevel();
            BlockState st = sl.getBlockState(pos);
            Block block = st.getBlock();
            greg.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 30.0f, 30.0f);

            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            String modSuffix = "minecraft".equals(id.getNamespace()) ? "" : (" [мод: " + id.getNamespace() + "]");
            String name = block.getName().getString() + modSuffix;
            float speed = st.getDestroySpeed(sl, pos);
            String toolHint;
            if (speed < 0.0f) toolHint = "неломаемый";
            else if (st.is(BlockTags.MINEABLE_WITH_PICKAXE)) toolHint = "киркой";
            else if (st.is(BlockTags.MINEABLE_WITH_AXE)) toolHint = "топором";
            else if (st.is(BlockTags.MINEABLE_WITH_SHOVEL)) toolHint = "лопатой";
            else if (st.is(BlockTags.MINEABLE_WITH_HOE)) toolHint = "мотыгой";
            else toolHint = "рукой";

            String signExtra = "";
            BlockEntity be = sl.getBlockEntity(pos);
            if (be instanceof SignBlockEntity sign) {
                String txt = extractSignText(sign, player);
                if (!txt.isEmpty()) {
                    signExtra = ", на табличке: \"" + txt + "\"";
                }
            }
            String aiSummary = "игрок смотрит на блок: " + name + " (ломается " + toolHint + ")" + signExtra;
            String reply = signExtra.isEmpty()
                    ? GregSpeech.inspectBlock(name, toolHint)
                    : GregSpeech.readSignText(extractSignText((SignBlockEntity) be, player));
            return new LookedTargetResult(true, reply, aiSummary);
        }

        return new LookedTargetResult(false, GregSpeech.inspectNothing(), "игрок смотрит в пустоту.");
    }

    public static ItemEntity findLookedDroppedItem(ServerPlayer player, double maxRange, double maxDistSq) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(maxRange));
        AABB box = player.getBoundingBox().expandTowards(look.scale(maxRange)).inflate(1.5);
        List<ItemEntity> drops = player.serverLevel().getEntitiesOfClass(
                ItemEntity.class,
                box,
                e -> e.isAlive() && !e.getItem().isEmpty() && !GregEntity.isGregWand(e.getItem())
        );
        ItemEntity best = null;
        double bestDistSq = maxDistSq;
        for (ItemEntity item : drops) {
            AABB bb = item.getBoundingBox();
            AABB tight = new AABB(
                    bb.minX - 0.08,
                    bb.minY + 0.02,
                    bb.minZ - 0.08,
                    bb.maxX + 0.08,
                    bb.maxY + 0.18,
                    bb.maxZ + 0.08
            );
            if (tight.contains(eye)) {
                return item;
            }
            Optional<Vec3> hit = tight.clip(eye, end);
            if (hit.isPresent()) {
                double dSq = eye.distanceToSqr(hit.get());
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    best = item;
                }
            }
        }
        return best;
    }

    public static TradeInspectResult inspectLookedTrades(GregEntity greg, ServerPlayer player) {
        double range = 14.0;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(range));

        HitResult blockHit = player.pick(range, 0.0f, false);
        double maxDistSq = range * range;
        if (blockHit.getType() != HitResult.Type.MISS) {
            maxDistSq = eye.distanceToSqr(blockHit.getLocation());
        }

        Entity merchantEnt = null;
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(
                player,
                eye,
                end,
                player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0),
                e -> e.isAlive() && !e.isSpectator() && e instanceof Merchant,
                maxDistSq
        );
        if (hit != null) {
            merchantEnt = hit.getEntity();
        } else {
            List<Entity> nearby = player.serverLevel().getEntities(
                    player,
                    player.getBoundingBox().inflate(5.0),
                    e -> e.isAlive() && e instanceof Merchant && player.hasLineOfSight(e)
            );
            if (!nearby.isEmpty()) {
                nearby.sort(Comparator.comparingDouble(player::distanceToSqr));
                merchantEnt = nearby.get(0);
            }
        }

        if (!(merchantEnt instanceof Merchant merchant)) {
            return new TradeInspectResult(false, GregSpeech.tradesNoMerchant(), "Рядом нет жителя или торговца.");
        }

        greg.getLookControl().setLookAt(merchantEnt, 30.0f, 30.0f);
        String merchantName = merchantEnt.getName().getString();
        MerchantOffers offers = merchant.getOffers();
        if (offers == null || offers.isEmpty()) {
            return new TradeInspectResult(false, GregSpeech.tradesEmpty(merchantName), "У торговца (" + merchantName + ") нет торгов.");
        }

        List<String> lines = new ArrayList<>();
        boolean hasGoodDeal = false;
        int shown = 0;
        for (MerchantOffer offer : offers) {
            if (shown >= 6) break;
            if (offer.isOutOfStock() && offers.size() > 6) continue;
            ItemStack costA = offer.getCostA();
            ItemStack costB = offer.getCostB();
            ItemStack result = offer.getResult();
            GregItemCatalog.ItemInfo resInfo = GregItemCatalog.inspect(result);

            StringBuilder price = new StringBuilder();
            price.append(costA.getCount()).append(" ").append(costA.getHoverName().getString());
            if (!costB.isEmpty()) {
                price.append(" + ").append(costB.getCount()).append(" ").append(costB.getHoverName().getString());
            }
            String line = price + " -> " + resInfo.describeDetailed() + (offer.isOutOfStock() ? " [нет]" : "");
            lines.add(line);
            shown++;

            String lowerDesc = resInfo.describeDetailed().toLowerCase(Locale.ROOT);
            if (resInfo.valuable()
                    || lowerDesc.contains("починка")
                    || lowerDesc.contains("удача")
                    || lowerDesc.contains("шёлковое")
                    || lowerDesc.contains("эффективность")
                    || lowerDesc.contains("прочность")
                    || lowerDesc.contains("добыча")
                    || lowerDesc.contains("защита")) {
                hasGoodDeal = true;
            }
        }
        String offersText = String.join("; ", lines);
        String reply = GregSpeech.tradesReport(merchantName, offersText, hasGoodDeal);
        String aiSummary = "торги у " + merchantName + ": " + offersText;
        return new TradeInspectResult(true, reply, aiSummary);
    }

    public static ReadTextResult readSignOrBook(GregEntity greg, ServerPlayer player) {
        // 1. Sign in sight (up to 8 blocks)
        HitResult hit = player.pick(8.0, 0.0f, false);
        if (hit instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = bhr.getBlockPos();
            if (player.serverLevel().getBlockEntity(pos) instanceof SignBlockEntity sign) {
                greg.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 30.0f, 30.0f);
                String text = extractSignText(sign, player);
                if (text.isEmpty()) {
                    return new ReadTextResult(false, "табличка", "", GregSpeech.readSignEmpty());
                }
                return new ReadTextResult(true, "табличка", text, GregSpeech.readSignText(text));
            }
        }

        // 2. Book in mainhand or offhand
        for (ItemStack hand : new ItemStack[]{player.getMainHandItem(), player.getOffhandItem()}) {
            if (hand.isEmpty()) continue;
            WrittenBookContent written = hand.get(DataComponents.WRITTEN_BOOK_CONTENT);
            if (written != null) {
                greg.getLookControl().setLookAt(player, 30.0f, 30.0f);
                String title = written.title() != null ? written.title().raw() : "Без названия";
                List<String> lines = new ArrayList<>();
                for (Component page : written.getPages(false)) {
                    String s = page.getString().replace('\n', ' ').replaceAll("\\s+", " ").trim();
                    if (!s.isEmpty()) lines.add(s);
                }
                String excerpt = trimText(String.join(" ", lines), 210);
                if (excerpt.isEmpty()) {
                    return new ReadTextResult(false, "книга", "", GregSpeech.readBookEmpty());
                }
                return new ReadTextResult(true, "книга «" + title + "»", excerpt, GregSpeech.readBookText(title, excerpt));
            }
            WritableBookContent writable = hand.get(DataComponents.WRITABLE_BOOK_CONTENT);
            if (writable != null) {
                greg.getLookControl().setLookAt(player, 30.0f, 30.0f);
                List<String> lines = new ArrayList<>();
                writable.getPages(false).forEach(p -> {
                    String s = p.replace('\n', ' ').replaceAll("\\s+", " ").trim();
                    if (!s.isEmpty()) lines.add(s);
                });
                String excerpt = trimText(String.join(" ", lines), 210);
                if (excerpt.isEmpty()) {
                    return new ReadTextResult(false, "книга с пером", "", GregSpeech.readBookEmpty());
                }
                return new ReadTextResult(true, "книга с пером", excerpt, GregSpeech.readBookText("записи", excerpt));
            }
        }

        return new ReadTextResult(false, "", "", GregSpeech.readNothing());
    }

    private static String extractSignText(SignBlockEntity sign, ServerPlayer player) {
        SignText primary = sign.getText(sign.isFacingFrontText(player));
        String s = joinSignLines(primary);
        if (!s.isEmpty()) return s;
        SignText other = sign.getText(!sign.isFacingFrontText(player));
        return joinSignLines(other);
    }

    private static String joinSignLines(SignText signText) {
        if (signText == null) return "";
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            String line = signText.getMessage(i, false).getString().trim();
            if (!line.isEmpty()) parts.add(line);
        }
        return String.join(" / ", parts);
    }

    public static StockAuditResult auditStock(GregEntity greg, ServerPlayer player, String itemQuery, boolean chestsFocus) {
        Map<BlockPos, String> uniqueChests = new LinkedHashMap<>();
        for (var entry : greg.getAllBoundChests().entrySet()) {
            if (entry.getValue() != null) {
                uniqueChests.putIfAbsent(entry.getValue(), entry.getKey().labelRu());
            }
        }

        String q = (itemQuery == null || itemQuery.isBlank()) ? null : itemQuery.trim();
        if (q == null) {
            int occupied = greg.countOccupiedBackpackSlots();
            Map<String, Integer> bpCounts = new LinkedHashMap<>();
            for (int i = 0; i < greg.getBackpackContainer().getContainerSize(); i++) {
                ItemStack st = greg.getBackpackContainer().getItem(i);
                if (st.isEmpty() || GregEntity.isGregWand(st)) continue;
                String name = st.getHoverName().getString();
                bpCounts.merge(name, st.getCount(), Integer::sum);
            }
            String bpSummary = formatTopEntries(bpCounts, 6);

            String chestsNote = "";
            if (chestsFocus || bpSummary.isEmpty()) {
                if (uniqueChests.isEmpty()) {
                    chestsNote = chestsFocus ? " Сундуки пока не привязаны." : "";
                } else {
                    List<String> perChestSummaries = new ArrayList<>();
                    int unloaded = 0;
                    for (var entry : uniqueChests.entrySet()) {
                        BlockPos pos = entry.getKey();
                        String label = entry.getValue();
                        if (!greg.level().hasChunkAt(pos)) {
                            unloaded++;
                            continue;
                        }
                        Container c = greg.getContainerAtPublic(pos);
                        if (c == null) continue;
                        Map<String, Integer> oneChest = new LinkedHashMap<>();
                        for (int i = 0; i < c.getContainerSize(); i++) {
                            ItemStack st = c.getItem(i);
                            if (st.isEmpty()) continue;
                            oneChest.merge(st.getHoverName().getString(), st.getCount(), Integer::sum);
                        }
                        String s = formatTopEntries(oneChest, 6);
                        if (!s.isEmpty()) {
                            perChestSummaries.add(label + " (" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + "): " + s);
                        }
                    }
                    if (!perChestSummaries.isEmpty()) {
                        chestsNote = " В сундуках: " + String.join("; ", perChestSummaries)
                                + (unloaded > 0 ? " (ещё " + unloaded + " далеко)." : ".");
                    } else if (chestsFocus) {
                        chestsNote = unloaded > 0
                                ? (" Сундуки далеко (" + unloaded + " не прогружены).")
                                : " В привязанных сундуках пусто.";
                    }
                }
            }
            if (chestsFocus && !uniqueChests.isEmpty()) {
                String bpPart = bpSummary.isEmpty() ? "В рюкзаке пусто." : ("В рюкзаке (" + occupied + "/27): " + bpSummary + ".");
                String full = bpPart + chestsNote;
                return new StockAuditResult(full, full);
            }
            if (bpSummary.isEmpty()) {
                String reply = GregSpeech.inventoryEmpty() + chestsNote;
                return new StockAuditResult(reply, reply);
            }
            String reply = GregSpeech.inventorySummary(occupied, bpSummary, chestsNote);
            return new StockAuditResult(reply, reply);
        }

        // Specific item query across backpack (+ equipped tool slots 4/5) and loaded bound chests
        int inBackpack = 0;
        for (int i = 0; i < greg.getBackpackContainer().getContainerSize(); i++) {
            ItemStack st = greg.getBackpackContainer().getItem(i);
            if (!st.isEmpty() && GregItemCatalog.matchesQuery(st, q)) {
                inBackpack += st.getCount();
            }
        }
        if (GregItemCatalog.matchesQuery(greg.getMainHandItem(), q)) inBackpack += greg.getMainHandItem().getCount();
        if (GregItemCatalog.matchesQuery(greg.getOffhandItem(), q)) inBackpack += greg.getOffhandItem().getCount();

        int inChests = 0;
        int unloaded = 0;
        List<String> chestDetails = new ArrayList<>();
        BlockPos firstMatchPos = null;
        for (var entry : uniqueChests.entrySet()) {
            BlockPos pos = entry.getKey();
            String label = entry.getValue();
            if (!greg.level().hasChunkAt(pos)) {
                unloaded++;
                continue;
            }
            Container c = greg.getContainerAtPublic(pos);
            if (c == null) continue;
            int foundHere = 0;
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack st = c.getItem(i);
                if (!st.isEmpty() && GregItemCatalog.matchesQuery(st, q)) {
                    foundHere += st.getCount();
                }
            }
            if (foundHere > 0) {
                inChests += foundHere;
                if (firstMatchPos == null) firstMatchPos = pos;
                chestDetails.add(label + " (" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + "): " + foundHere + " шт.");
            }
        }
        if (firstMatchPos != null) {
            greg.setContextPos(firstMatchPos, greg.level().dimension().location().toString(), "сундук с «" + q + "»");
        }

        if (inBackpack == 0 && inChests == 0) {
            String reply = GregSpeech.stockNotFound(q, unloaded);
            return new StockAuditResult(reply, reply);
        }
        String breakdown = String.join("; ", chestDetails);
        String reply = chestDetails.isEmpty()
                ? GregSpeech.stockFound(q, inBackpack, inChests, unloaded)
                : GregSpeech.stockFoundWithChests(q, inBackpack, breakdown, unloaded);
        return new StockAuditResult(reply, reply);
    }

    public static BaseReportResult inspectBaseState(GregEntity greg, ServerPlayer player) {
        Level level = greg.level();
        BlockPos origin = player != null && greg.distanceToSqr(player) <= 256.0
                ? player.blockPosition()
                : greg.blockPosition();
        int radius = 16;
        int smelting = 0;
        int readyItems = 0;
        int noFuel = 0;
        int ripeCrops = 0;
        int growingCrops = 0;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -4; dy <= 6; dy++) {
                    BlockPos p = origin.offset(dx, dy, dz);
                    if (!level.hasChunkAt(p)) continue;
                    BlockEntity be = level.getBlockEntity(p);
                    BlockState st = level.getBlockState(p);
                    if (be instanceof AbstractFurnaceBlockEntity furn) {
                        ItemStack in = furn.getItem(0);
                        ItemStack fuel = furn.getItem(1);
                        ItemStack out = furn.getItem(2);
                        boolean lit = st.hasProperty(AbstractFurnaceBlock.LIT) && st.getValue(AbstractFurnaceBlock.LIT);
                        if (lit) smelting++;
                        if (!out.isEmpty()) readyItems += out.getCount();
                        if (!in.isEmpty() && fuel.isEmpty() && !lit) noFuel++;
                    }
                    Block b = st.getBlock();
                    if (b instanceof CropBlock crop) {
                        if (crop.isMaxAge(st)) ripeCrops++;
                        else growingCrops++;
                    } else if (b instanceof NetherWartBlock) {
                        if (st.getValue(NetherWartBlock.AGE) >= 3) ripeCrops++;
                        else growingCrops++;
                    }
                }
            }
        }

        if (smelting == 0 && readyItems == 0 && noFuel == 0 && ripeCrops == 0 && growingCrops == 0) {
            String msg = GregSpeech.baseNothingNearby();
            return new BaseReportResult(false, msg, msg);
        }

        List<String> parts = new ArrayList<>();
        if (smelting > 0) parts.add("плавится печек: " + smelting);
        if (readyItems > 0) parts.add("готово в печках: " + readyItems + " шт.");
        if (noFuel > 0) parts.add("без топлива: " + noFuel);
        if (ripeCrops > 0) parts.add("созрело грядок: " + ripeCrops);
        if (growingCrops > 0) parts.add("ещё растёт: " + growingCrops);
        String summary = String.join(", ", parts);
        return new BaseReportResult(true, GregSpeech.baseReport(summary), summary);
    }

    private static String formatTopEntries(Map<String, Integer> counts, int maxEntries) {
        if (counts.isEmpty()) return "";
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        List<String> parts = new ArrayList<>();
        int limit = Math.min(maxEntries, sorted.size());
        for (int i = 0; i < limit; i++) {
            parts.add(sorted.get(i).getKey() + " x" + sorted.get(i).getValue());
        }
        if (sorted.size() > limit) {
            parts.add("и ещё " + (sorted.size() - limit) + " вид.");
        }
        return String.join(", ", parts);
    }

    public static DossierResult buildPlayerDossier(ServerPlayer player) {
        var stats = player.getStats();
        int deaths = stats.getValue(Stats.CUSTOM.get(Stats.DEATHS));
        int mobKills = stats.getValue(Stats.CUSTOM.get(Stats.MOB_KILLS));
        int creepers = stats.getValue(Stats.ENTITY_KILLED.get(EntityType.CREEPER));
        int diamonds = stats.getValue(Stats.BLOCK_MINED.get(Blocks.DIAMOND_ORE))
                + stats.getValue(Stats.BLOCK_MINED.get(Blocks.DEEPSLATE_DIAMOND_ORE));
        int stone = stats.getValue(Stats.BLOCK_MINED.get(Blocks.STONE))
                + stats.getValue(Stats.BLOCK_MINED.get(Blocks.DEEPSLATE));
        double walkKm = (stats.getValue(Stats.CUSTOM.get(Stats.WALK_ONE_CM))
                + stats.getValue(Stats.CUSTOM.get(Stats.SPRINT_ONE_CM))) / 100_000.0;
        int boatM = stats.getValue(Stats.CUSTOM.get(Stats.BOAT_ONE_CM)) / 100;
        int playMin = stats.getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) / 1200;

        String walkStr = String.format(Locale.ROOT, "%.1f", walkKm);
        String chat = GregSpeech.playerDossier(deaths, mobKills, diamonds, stone, walkStr, playMin);
        String aiSummary = "досье игрока: смертей=" + deaths
                + ", мобов=" + mobKills
                + " (криперов=" + creepers + ")"
                + ", алмРуды=" + diamonds
                + ", камня=" + stone
                + ", прошёл=" + walkStr + "км"
                + ", наЛодке=" + boatM + "м"
                + ", время=" + playMin + "мин";
        return new DossierResult(chat, aiSummary);
    }

    public static StructureInfo detectStructure(ServerLevel sl, BlockPos pos) {
        StructureManager sm = sl.structureManager();
        if (!sm.hasAnyStructureAt(pos)) {
            return null;
        }
        var registry = sl.registryAccess().registryOrThrow(Registries.STRUCTURE);
        Map<Structure, ?> all = sm.getAllStructuresAt(pos);
        for (Structure s : all.keySet()) {
            if (!sm.getStructureAt(pos, s).isValid()) continue;
            ResourceLocation id = registry.getKey(s);
            if (id == null) continue;
            String label = translateStructure(id);
            return new StructureInfo(id.toString(), label);
        }
        return null;
    }

    private static String translateStructure(ResourceLocation id) {
        String path = id.getPath();
        if (!"minecraft".equals(id.getNamespace())) {
            return path.replace('_', ' ') + " [" + id.getNamespace() + "]";
        }
        if (path.startsWith("village")) return "Деревня";
        if (path.startsWith("ocean_ruin")) return "Подводные руины";
        if (path.startsWith("shipwreck")) return "Затонувший корабль";
        if (path.startsWith("ruined_portal")) return "Разрушенный портал";
        return switch (path) {
            case "ancient_city" -> "Древний город";
            case "bastion_remnant" -> "Бастион";
            case "fortress" -> "Адская крепость";
            case "stronghold" -> "Крепость Края";
            case "mansion" -> "Лесной особняк";
            case "monument" -> "Подводная крепость";
            case "trial_chambers" -> "Дворец испытаний";
            case "pillager_outpost" -> "Аванпост разбойников";
            case "end_city" -> "Город Края";
            case "desert_pyramid" -> "Пустынный храм";
            case "jungle_pyramid" -> "Храм в джунглях";
            case "swamp_hut" -> "Хижина ведьмы";
            case "igloo" -> "Иглу";
            case "mineshaft", "mineshaft_mesa" -> "Заброшенная шахта";
            case "trail_ruins" -> "Руины троп";
            default -> path.replace('_', ' ');
        };
    }

    public static JukeboxInfo findPlayingJukebox(Level level, BlockPos origin, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -3; dy <= 4; dy++) {
                    BlockPos p = origin.offset(dx, dy, dz);
                    if (!level.hasChunkAt(p)) continue;
                    if (level.getBlockEntity(p) instanceof JukeboxBlockEntity jb && jb.getSongPlayer().isPlaying()) {
                        JukeboxSong song = jb.getSongPlayer().getSong();
                        String title = (song != null && song.description() != null)
                                ? song.description().getString()
                                : jb.getTheItem().getHoverName().getString();
                        return new JukeboxInfo(p.immutable(), title);
                    }
                }
            }
        }
        return null;
    }

    private static String trimText(String s, int maxLen) {
        if (s == null || s.length() <= maxLen) return s == null ? "" : s;
        int cut = s.lastIndexOf(' ', maxLen - 1);
        if (cut < maxLen / 2) cut = maxLen - 1;
        return s.substring(0, cut).trim() + "…";
    }
}
