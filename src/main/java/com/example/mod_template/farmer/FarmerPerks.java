package com.example.mod_template.farmer;

import com.example.mod_template.compat.Claims;
import com.example.mod_template.ModTemplate;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * The farmer's perks that are not about stars (those live in {@link FarmerRules} and {@link RanchWork}). All of them
 * work only for the farmer's own hand and only while the farmer is around.
 */
public final class FarmerPerks {

    // ---------------------------------------------------------------- tables
    static final int[] GOOD_SOIL_PERCENT = {0, 20, 40, 60};
    static final int[] SEED_STOCK_PERCENT = {0, 15, 30};
    static final int[] SOWING_CALENDAR_PERCENT = {0, 10, 20, 30};
    static final int[] WARM_BEDS_PERCENT = {0, 50, 75};
    static final int[] GENEROUS_EARTH_RADIUS = {0, 1, 2};
    static final int[] DEEP_TILLING_RADIUS = {0, 1, 1, 2};
    static final int[] REAPERS_SICKLE_RADIUS = {0, 1, 2};
    static final int[] VINTNER_EXTRA = {0, 1, 2};
    static final int CROP_ROTATION_PERCENT = 25;
    static final int HARVEST_LORD_PERCENT = 20;
    public static final int SCARECROW_RADIUS = 12;
    static final int[] FAIR_TRADE_PERCENT = {0, 5, 10};
    public static final int TEND_RADIUS = 12;
    static final int DROVER_RADIUS = 20;
    static final int HARVEST_FEAST_RADIUS = 32;
    static final long HARVEST_FEAST_DAYS = 7;
    /** Vanilla: a block gets a random tick about every 68 seconds. */
    private static final double SECONDS_PER_RANDOM_TICK = 68.27;

    /** Last time a perk with a cooldown was used, by game day. */
    public static final AttachmentType<Map<String, Long>> COOLDOWNS = AttachmentRegistry.create(
        ModTemplate.id("farmer_cooldowns"), builder -> builder.persistent(
            Codec.unboundedMap(Codec.STRING, Codec.LONG).xmap(HashMap::new, m -> m)).copyOnDeath());

    private static final AttachmentType<Map<String, String>> LAST_CROP = AttachmentRegistry.create(
        ModTemplate.id("last_crop"), builder -> builder.persistent(
            Codec.unboundedMap(Codec.STRING, Codec.STRING).xmap(HashMap::new, m -> m)));

    /** «Теплі грядки»: spots where a crop was set in the dark by a farmer's warmth; crops there live without light. */
    private static final AttachmentType<List<Long>> WARM_SPOTS = AttachmentRegistry.create(
        ModTemplate.id("warm_spots"), builder -> builder.persistent(Codec.LONG.listOf().xmap(ArrayList::new, l -> l)));

    private static boolean reaping;

    private FarmerPerks() {
    }

    public static int rank(ServerPlayer farmer, String perk) {
        return ProfessionService.get(farmer).get(Profession.FARMER).rank(perk);
    }

    static int at(int[] table, int rank) {
        return table[Math.max(0, Math.min(table.length - 1, rank))];
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(FarmerPerks::tick);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer sp) || !player.isShiftKeyDown()
                || player.isSpectator() || !player.mayBuild() || FarmerRules.isFakePlayer(sp)
                || !(player.getItemInHand(hand).getItem() instanceof HoeItem) || !FarmerRules.isFarmer(sp)
                || rank(sp, "father_of_fields") <= 0) {
                return InteractionResult.PASS;
            }
            // a click on the crop means its bed
            BlockPos soil = level.getBlockState(hit.getBlockPos()).getBlock() instanceof FarmBlock ? hit.getBlockPos() : hit.getBlockPos().below();
            if (!(level.getBlockState(soil).getBlock() instanceof FarmBlock)) {
                return InteractionResult.PASS;
            }
            return harvestFeast(sp, (ServerLevel) level, soil) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (!reaping && player instanceof ServerPlayer sp && level instanceof ServerLevel sl) {
                reap(sp, sl, pos, state);
            }
        });
    }

    // ---------------------------------------------------------------- harvest

    /**
     * A ripe plant broken by the farmer's hand: «Присяга Плуга» (+1), «Виноградар» (+1/2 grapes and hops),
     * «Сівозміна» (+25% after a different crop on this soil), «Повелитель Врожаю» (20% double), «Насіннєвий запас»
     * (a seed more). Returns the new list of drops.
     */
    public static List<ItemStack> moreHarvest(ServerPlayer farmer, ServerLevel level, BlockPos pos,
                                              CropCatalog.CropInfo crop, List<ItemStack> drops) {
        PlayerProfessions.Entry e = ProfessionService.get(farmer).get(Profession.FARMER);
        RandomSource random = farmer.getRandom();
        List<ItemStack> out = new ArrayList<>(drops.size() + 1);
        boolean rotated = e.rank("crop_rotation") > 0 && rotated(level, pos, crop);
        boolean doubled = e.rank("harvest_lord") > 0 && random.nextInt(100) < HARVEST_LORD_PERCENT;
        boolean first = true;
        ItemStack seed = null;
        for (ItemStack stack : drops) {
            out.add(stack);
            if (stack.isEmpty()) {
                continue;
            }
            if (FarmerRules.isSeed(stack)) {
                seed = seed == null ? stack : seed;
                continue;
            }
            int extra = 0;
            if (first && e.rank("plough_oath") > 0) {
                extra++;
            }
            first = false;
            extra += vintnerExtra(e, stack);
            if (rotated) {
                int quarter = stack.getCount() * CROP_ROTATION_PERCENT;
                extra += quarter / 100 + (random.nextInt(100) < quarter % 100 ? 1 : 0);
            }
            if (doubled) {
                extra += stack.getCount();
            }
            // Fortune and double harvest may exceed a legal stack, especially in modded loot tables.
            int room = Math.max(0, stack.getMaxStackSize() - stack.getCount());
            stack.grow(Math.min(room, extra));
            for (int left = extra - room; left > 0; left -= stack.getMaxStackSize()) {
                out.add(stack.copyWithCount(Math.min(left, stack.getMaxStackSize())));
            }
        }
        if (seed != null && random.nextInt(100) < at(SEED_STOCK_PERCENT, e.rank("seed_stock"))) {
            out.add(seed.copyWithCount(1));
        }
        return out;
    }

    /** The same for a picked crop (bush, vine, fruit tree), per item that comes out. */
    public static void morePicked(ServerPlayer farmer, ItemStack stack, boolean first, boolean doubled) {
        PlayerProfessions.Entry e = ProfessionService.get(farmer).get(Profession.FARMER);
        int extra = (first && e.rank("plough_oath") > 0 ? 1 : 0) + vintnerExtra(e, stack) + (doubled ? stack.getCount() : 0);
        stack.grow(Math.min(extra, Math.max(0, stack.getMaxStackSize() - stack.getCount())));
    }

    public static boolean rollsDouble(ServerPlayer farmer) {
        return rank(farmer, "harvest_lord") > 0 && farmer.getRandom().nextInt(100) < HARVEST_LORD_PERCENT;
    }

    private static int vintnerExtra(PlayerProfessions.Entry e, ItemStack stack) {
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return id.contains("grape") || id.equals("hops") || id.contains("hop_") ? at(VINTNER_EXTRA, e.rank("vintner")) : 0;
    }

    /** Remembers the crop on this soil; true when a different crop grew here before. */
    private static boolean rotated(ServerLevel level, BlockPos pos, CropCatalog.CropInfo crop) {
        var chunk = level.getChunk(pos);
        Map<String, String> history = chunk.getAttachedOrElse(LAST_CROP, Map.of());
        String key = Long.toString(pos.asLong());
        String id = crop.id().toString();
        String before = history.get(key);
        if (id.equals(before)) return false;
        Map<String, String> last = new HashMap<>(history);
        last.put(key, id);
        chunk.setAttached(LAST_CROP, last);
        chunk.setUnsaved(true);
        return before != null;
    }

    /** «Добрий ґрунт» and «Повелитель Врожаю»: how much fertility a hand harvest takes (0 or 1). */
    public static int handDrain(@Nullable ServerPlayer farmer) {
        if (farmer == null || !FarmerRules.isFarmer(farmer)) {
            return 1;
        }
        if (rank(farmer, "harvest_lord") > 0) {
            return 0;
        }
        return farmer.getRandom().nextInt(100) < at(GOOD_SOIL_PERCENT, rank(farmer, "good_soil")) ? 0 : 1;
    }

    // ---------------------------------------------------------------- reaper's sickle

    /** «Жниварський серп»: a ripe crop cut with a hoe takes the ripe ones around it too, and replants them all. */
    static InteractionResult harvestClick(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
        if (reaping || !player.canInteractWithBlock(pos, 0.0)) return InteractionResult.PASS;
        reaping = true;
        try {
            if (!player.gameMode.destroyBlock(pos)) return InteractionResult.FAIL;
        } finally {
            reaping = false;
        }
        reap(player, level, pos, state);
        return InteractionResult.SUCCESS;
    }

    private static void reap(ServerPlayer farmer, ServerLevel level, BlockPos pos, BlockState state) {
        if (farmer.isCreative() || !FarmerRules.isFarmer(farmer) || FarmerRules.isFakePlayer(farmer)) return;
        CropCatalog.CropInfo crop = CropCatalog.identify(state);
        if (crop == null || crop.kind() != CropCatalog.Kind.BED || !CropCatalog.isRipe(state)
            || !FarmerRules.knows(farmer, crop) || farmer.isShiftKeyDown()) return;
        ItemStack tool = farmer.getMainHandItem();
        int radius = tool.getItem() instanceof HoeItem ? at(REAPERS_SICKLE_RADIUS, rank(farmer, "reapers_sickle")) : 0;
        if (tool.is(FarmerSupplies.SICKLE)) radius = Math.max(1, radius);
        reaping = true;
        try {
            replant(level, farmer, pos, state);
            if (radius == 0) return;
            for (BlockPos cursor : BlockPos.betweenClosed(pos.offset(-radius, 0, -radius), pos.offset(radius, 0, radius))) {
                if (tool.isEmpty()) break;
                BlockPos p = cursor.immutable();
                if (p.equals(pos) || !level.hasChunkAt(p) || !Claims.mayChange(farmer, p)) continue;
                BlockState adjacent = level.getBlockState(p);
                CropCatalog.CropInfo c = CropCatalog.identify(adjacent);
                if (c != null && c.kind() == CropCatalog.Kind.BED && CropCatalog.isRipe(adjacent)
                    && !adjacent.hasBlockEntity() && FarmerRules.knows(farmer, c) && farmer.gameMode.destroyBlock(p)) {
                    replant(level, farmer, p, adjacent);
                }
            }
        } finally {
            reaping = false;
        }
    }

    private static void replant(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState harvested) {
        if (!level.isEmptyBlock(pos) || !Claims.mayChange(player, pos)) return;
        BlockState young = harvested.getBlock().defaultBlockState();
        if (CropCatalog.isRipe(young) || !young.canSurvive(level, pos)) return;
        ItemStack seed = harvested.getBlock().getCloneItemStack(level, pos, harvested);
        if (seed.isEmpty() || !com.example.mod_template.unlock.Unlocks.canPlant(player, seed.getItem())) return;
        // Only use fresh drops inside this cell. Never consume a neighbour's selected seed.
        ItemEntity candidate = null;
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos))) {
            ItemStack stack = entity.getItem();
            if (entity.tickCount != 0 || !entity.blockPosition().equals(pos) || !stack.is(seed.getItem())) continue;
            // A plain root and its propagation seed can appear in either entity order.
            if (SeedBreeding.read(stack) != null) {
                candidate = entity;
                break;
            }
            if (candidate == null || SeedSelection.quality(stack) > SeedSelection.quality(candidate.getItem())) {
                candidate = entity;
            }
        }
        if (candidate != null) {
            ItemStack stack = candidate.getItem();
            if (!level.setBlock(pos, young, Block.UPDATE_ALL)) return;
            SeedSelection.planted(level, pos, stack);
            if (stack.getCount() == 1) candidate.discard();
            else candidate.setItem(stack.copyWithCount(stack.getCount() - 1));
            return;
        }
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(seed.getItem()) && SeedSelection.quality(stack) == 0 && !CropQuality.isGraded(stack)
                && level.setBlock(pos, young, Block.UPDATE_ALL)) {
                SeedSelection.planted(level, pos, stack);
                stack.shrink(1);
                return;
            }
        }
    }

    // ---------------------------------------------------------------- tools

    /** «Глибока оранка»: the hoe tills the blocks around too (1×3 ahead, 3×3, 5×5). */
    public static void deepTilling(ServerPlayer farmer, ServerLevel level, BlockPos pos, Block before, Direction facing) {
        int r = rank(farmer, "deep_tilling");
        if (r <= 0 || !FarmerRules.isFarmer(farmer) || FarmerRules.isFakePlayer(farmer) || !farmer.mayBuild()
                || !(level.getBlockState(pos).getBlock() instanceof FarmBlock)) {
            return;
        }
        List<BlockPos> area = new ArrayList<>();
        if (r == 1) {
            area.add(pos.relative(facing));
            area.add(pos.relative(facing, 2));
        } else {
            int radius = at(DEEP_TILLING_RADIUS, r);
            for (BlockPos p : BlockPos.betweenClosed(pos.offset(-radius, 0, -radius), pos.offset(radius, 0, radius))) {
                area.add(p.immutable());
            }
        }
        for (BlockPos p : area) {
            if (!p.equals(pos) && level.hasChunkAt(p) && Claims.mayChange(farmer, p)
                    && level.getBlockState(p).is(before) && level.getBlockState(p.above()).isAir()) {
                level.setBlock(p, Blocks.FARMLAND.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }

    /** «Щедра земля»: bone meal on a crop feeds the crops around it too (3×3 / 5×5). */
    public static void generousEarth(ServerPlayer farmer, ServerLevel level, BlockPos pos) {
        int radius = at(GENEROUS_EARTH_RADIUS, rank(farmer, "generous_earth"));
        if (radius == 0 || !FarmerRules.isFarmer(farmer) || FarmerRules.isFakePlayer(farmer) || !farmer.mayBuild()) {
            return;
        }
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-radius, -1, -radius), pos.offset(radius, 1, radius))) {
            if (p.equals(pos) || !level.hasChunkAt(p) || !Claims.mayChange(farmer, p)) continue;
            BlockState state = level.getBlockState(p);
            var crop = CropCatalog.identify(state);
            if (crop != null && !CropCatalog.isRipe(state) && FarmerRules.knows(farmer, crop)) {
                net.minecraft.world.item.BoneMealItem.growCrop(new ItemStack(net.minecraft.world.item.Items.BONE_MEAL), level, p.immutable());
            }
        }
    }

    /** «Батько Нив»: once a week, sneak and strike farmland with a hoe — every crop around ripens at once. */
    static boolean harvestFeast(ServerPlayer farmer, ServerLevel level, BlockPos pos) {
        long day = HarvestDiary.gameDay(farmer.server);
        Map<String, Long> cd = new HashMap<>(farmer.getAttachedOrElse(COOLDOWNS, Map.of()));
        Long last = cd.get("father_of_fields");
        if (last != null && day - last < HARVEST_FEAST_DAYS) {
            farmer.displayClientMessage(Component.translatable("message.mod_template.harvest_feast.wait",
                HARVEST_FEAST_DAYS - (day - last)).withStyle(ChatFormatting.GRAY), true);
            return true;
        }
        int ripened = 0;
        int r = HARVEST_FEAST_RADIUS;
        // Resolve each loaded chunk once for the 65 x 13 x 65 area. Never force-load distant farmland.
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        for (int cx = (x - r) >> 4; cx <= (x + r) >> 4; cx++) {
            for (int cz = (z - r) >> 4; cz <= (z + r) >> 4; cz++) {
                var chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (BlockPos p : BlockPos.betweenClosed(Math.max(x - r, cx * 16), y - 6, Math.max(z - r, cz * 16),
                        Math.min(x + r, cx * 16 + 15), y + 6, Math.min(z + r, cz * 16 + 15))) {
                    BlockState s = chunk.getBlockState(p);
                    if (s.isAir()) continue;
                    var crop = CropCatalog.identify(s);
                    if (crop == null || CropCatalog.isRipe(s) || !FarmerRules.knows(farmer, crop)
                            || !Claims.mayChange(farmer, p)) continue;
                    BlockState ripe = CropCatalog.ripeState(s);
                    if (ripe != s && level.setBlock(p, ripe, Block.UPDATE_ALL)) ripened++;
                }
            }
        }
        if (ripened == 0) {
            farmer.displayClientMessage(Component.translatable("message.mod_template.harvest_feast.empty"), true);
            return true;
        }
        cd.put("father_of_fields", day);
        farmer.setAttached(COOLDOWNS, cd);
        level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0f, 0.7f);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 60, 4, 1, 4, 0);
        farmer.displayClientMessage(Component.translatable("message.mod_template.harvest_feast", ripened)
            .withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    /** «Опудало»: a farmer with it stands near — nobody tramples the farmland. */
    public static boolean scarecrowNear(Level level, BlockPos pos) {
        for (Player p : level.players()) {
            if (p instanceof ServerPlayer sp && p.distanceToSqr(pos.getCenter()) <= SCARECROW_RADIUS * SCARECROW_RADIUS
                && FarmerRules.isFarmer(sp) && rank(sp, "scarecrow") > 0) {
                return true;
            }
        }
        return false;
    }

    /** «Ярмарковий торг»: villagers want 5/10% fewer farm products for their emeralds. */
    public static int fairTradePercent(Player player) {
        return player instanceof ServerPlayer sp && FarmerRules.isFarmer(sp) ? at(FAIR_TRADE_PERCENT, rank(sp, "fair_trade")) : 0;
    }

    // ---------------------------------------------------------------- warm beds

    /**
     * A crop that would die for lack of light: it lives on a warmed spot, or near a farmer with «Теплі грядки» —
     * then the spot is warmed for good.
     */
    public static boolean warmSpot(Level level, BlockPos pos) {
        List<Long> spots = level.getChunk(pos).getAttachedOrElse(WARM_SPOTS, List.of());
        if (spots.contains(pos.asLong())) {
            return true;
        }
        if (level.isClientSide() || farmerNear(level, pos, "warm_beds", TEND_RADIUS) == null) {
            return false;
        }
        var chunk = level.getChunk(pos);
        List<Long> more = new ArrayList<>(spots);
        more.add(pos.asLong());
        chunk.setAttached(WARM_SPOTS, more);
        chunk.setUnsaved(true);
        return true;
    }

    /** Self-test only: forgets the warmed spots in this box. */
    static void forgetWarmSpots(Level level, BlockPos from, BlockPos to) {
        for (BlockPos p : BlockPos.betweenClosed(from, to)) {
            var chunk = level.getChunk(p);
            List<Long> spots = chunk.getAttached(WARM_SPOTS);
            if (spots != null && spots.contains(p.asLong())) {
                List<Long> left = new ArrayList<>(spots);
                left.remove(Long.valueOf(p.asLong()));
                chunk.setAttached(WARM_SPOTS, left);
            }
        }
    }

    // ---------------------------------------------------------------- around the farmer

    private static void tick(MinecraftServer server) {
        int t = server.getTickCount();
        if (t % 20 != 0) {
            return;
        }
        for (ServerPlayer farmer : server.getPlayerList().getPlayers()) {
            if (!FarmerRules.isFarmer(farmer) || farmer.isSpectator()) {
                continue;
            }
            PlayerProfessions.Entry e = ProfessionService.get(farmer).get(Profession.FARMER);
            ServerLevel level = farmer.serverLevel();
            int calendar = at(SOWING_CALENDAR_PERCENT, e.rank("sowing_calendar"));
            int warm = at(WARM_BEDS_PERCENT, e.rank("warm_beds"));
            if (calendar > 0 || warm > 0) {
                growAround(level, farmer, calendar, warm);
            }
            if (e.rank("drover") > 0) {
                drove(level, farmer);
            }
            if (e.rank("animal_healer") > 0 && t % 100 == 0) {
                healAround(level, farmer);
            }
        }
    }

    /** «Цілитель тварин»: half a heart to every hurt animal within 12 blocks. */
    static void healAround(ServerLevel level, ServerPlayer farmer) {
        for (Animal a : level.getEntitiesOfClass(Animal.class, farmer.getBoundingBox().inflate(TEND_RADIUS))) {
            if (a.getHealth() < a.getMaxHealth()) {
                a.heal(1.0f);
            }
        }
    }

    /**
     * «Календар сівби»: crops around the farmer get extra growth ticks (+10/20/30%). «Теплі грядки»: crops in the dark
     * around the farmer grow anyway, at 50/75% of the speed in light.
     */
    static int growAround(ServerLevel level, ServerPlayer farmer, int calendarPercent, int warmPercent) {
        RandomSource random = level.random;
        int side = TEND_RADIUS * 2 + 1;
        int blocks = side * side * 9;
        double perSecond = blocks / SECONDS_PER_RANDOM_TICK;
        int calendarTicks = (int) Math.round(perSecond * calendarPercent / 100.0);
        int warmTicks = (int) Math.round(perSecond * warmPercent / 100.0);
        BlockPos base = farmer.blockPosition();
        int touched = 0;
        for (int i = 0; i < calendarTicks + warmTicks; i++) {
            BlockPos p = base.offset(random.nextInt(side) - TEND_RADIUS, random.nextInt(9) - 4, random.nextInt(side) - TEND_RADIUS);
            if (!level.hasChunkAt(p)) continue;
            BlockState s = level.getBlockState(p);
            var crop = CropCatalog.identify(s);
            if (crop == null || CropCatalog.isRipe(s) || !FarmerRules.knows(farmer, crop) || !Claims.mayChange(farmer, p)) {
                continue;
            }
            boolean dark = level.getRawBrightness(p, 0) < 9;
            touched++;
            if (i < calendarTicks && !dark && s.isRandomlyTicking()) {
                s.randomTick(level, p, random);
            } else if (i >= calendarTicks && dark && random.nextInt(3) == 0) {
                growOneStage(level, p, s);
            }
        }
        return touched;
    }

    static void growOneStage(ServerLevel level, BlockPos pos, BlockState state) {
        BlockState next = CropCatalog.nextGrowthStage(state);
        if (next != state) level.setBlock(pos, next, Block.UPDATE_CLIENTS);
    }

    /** «Погонич»: animals that want what the farmer holds follow from 20 blocks (vanilla: 10). */
    static void drove(ServerLevel level, ServerPlayer farmer) {
        ItemStack held = farmer.getMainHandItem();
        if (held.isEmpty()) {
            return;
        }
        for (Animal a : level.getEntitiesOfClass(Animal.class, farmer.getBoundingBox().inflate(DROVER_RADIUS))) {
            double d = a.distanceToSqr(farmer);
            if (d > 9 * 9 && a.isFood(held) && !a.isLeashed() && Claims.mayTouch(farmer, a)) {
                a.getNavigation().moveTo(farmer, 1.15);
            }
        }
    }

    /** Nearest farmer around with this perk, or null. */
    @Nullable
    public static ServerPlayer farmerNear(Level level, BlockPos pos, String perk, int radius) {
        for (Player p : level.players()) {
            if (p instanceof ServerPlayer sp && p.distanceToSqr(pos.getCenter()) <= (double) radius * radius
                && FarmerRules.isFarmer(sp) && rank(sp, perk) > 0) {
                return sp;
            }
        }
        return null;
    }
}
