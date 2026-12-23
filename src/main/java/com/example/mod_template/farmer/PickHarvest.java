package com.example.mod_template.farmer;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Harvests gathered with a right click and left standing: berry and tea bushes, tomato and grape vines, fruit on the
 * boughs. Each mod hands its produce out its own way (dropped at the block, dropped from the face, put straight into
 * the inventory), so instead of knowing every mod this watches the moment itself:
 *
 * <ol>
 *   <li>{@link #begin} — a farmer right-clicks a ripe crop the {@link CropCatalog} knows;</li>
 *   <li>{@link #produced} — every item that appears during that click (dropped or given) is graded;</li>
 *   <li>{@link #end} — when the click is over, the farmer earns experience once for the best grade.</li>
 * </ol>
 *
 * <p>All of it runs on the server thread, one click at a time, so a single slot is enough.
 */
public final class PickHarvest {

    private static final class Pick {
        final ServerPlayer player;
        final BlockPos pos;
        final BlockPos root;
        final int fertility;
        final CropCatalog.CropInfo crop;
        final boolean known;
        final FarmerRules.StarOdds odds;
        final int selection;
        SeedHarvest breeding;
        final java.util.Set<ItemStack> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        /** Ripened with bone meal: the mark comes off with this pick (the bush grows its next crop by itself). */
        final boolean bonemealed;
        /** Picked before the plant was fully grown (fewer berries): half the experience. */
        final boolean early;
        @Nullable
        CropQuality best;
        /** Seeds handed out during the pick; graded only if nothing else was (the seed is then the harvest). */
        final java.util.List<ItemStack> seeds = new java.util.ArrayList<>();
        boolean firstDone;
        boolean doubled;
        int depth = 1;

        Pick(ServerPlayer player, BlockPos pos, BlockPos root, int fertility, CropCatalog.CropInfo crop, boolean bonemealed, boolean early) {
            this.bonemealed = bonemealed;
            this.early = early;
            this.player = player;
            this.pos = pos;
            this.root = root;
            this.fertility = fertility;
            this.crop = crop;
            this.known = FarmerRules.isFarmer(player) && FarmerRules.knows(player, crop);
            this.odds = FarmerRules.oddsOf(player);
            this.selection = SeedSelection.quality(player.serverLevel(), root);
        }
    }

    @Nullable
    private static Pick current;

    private PickHarvest() {
    }

    /** A click on a block starts; opens a pick when a farmer clicks a ripe crop. */
    public static void begin(Level level, Player player, BlockPos pos, BlockState state) {
        if (current != null) {
            current.depth++; // a click inside a click (a mod re-using the block): keep the outer pick
            return;
        }
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer sp) || FarmerRules.isFakePlayer(sp)) {
            return;
        }
        CropCatalog.CropInfo crop = CropCatalog.identify(state);
        if (crop == null || crop.kind() == CropCatalog.Kind.FRUIT) {
            return;
        }
        // a bush or a fruit bough is picked as soon as it shows produce (sweet berries show at the stage before full);
        // beds and pods are broken, not picked: a click on an unripe one is no harvest
        boolean ripe = CropCatalog.isRipe(state);
        boolean picked = crop.kind() == CropCatalog.Kind.BUSH || crop.kind() == CropCatalog.Kind.ORCHARD;
        if (!ripe && !picked) {
            return;
        }
        BlockPos root = CropCatalog.plantRoot(level, pos, state);
        if (!FarmerRules.isFarmer(sp) && SeedBreeding.at(server,root) == null) return;
        BlockState soil = server.getBlockState(root.below());
        int fertility = soil.getBlock() instanceof TendedFarmlandBlock ? soil.getValue(TendedFarmlandBlock.FERTILITY) : -1;
        current = new Pick(sp, pos.immutable(), root.immutable(), fertility, crop,
            BonemealMarks.isMarked(server, pos) || (!root.equals(pos) && BonemealMarks.isMarked(server, root)), !ripe);
        current.breeding = SeedHarvest.start(sp, root, fertility, current.bonemealed || !ripe, current.selection);
        current.doubled = FarmerPerks.rollsDouble(sp);
    }

    /** True while a farmer's pick is open (block drops of the same click are graded here, not twice). */
    public static boolean active() {
        return current != null;
    }

    /** True when this player is the one picking right now. */
    public static boolean isPicker(Player player) {
        return current != null && current.player == player;
    }

    /**
     * An item appeared during the click (dropped into the world or put into the farmer's inventory): grade it.
     * Seeds and the empty stack are left alone.
     */
    public static void produced(ItemStack stack, @Nullable ServerLevel level) {
        Pick pick = current;
        if (pick == null || stack.isEmpty() || stack.isDamageableItem() || CropQuality.isGraded(stack)
            || FarmerRules.isNonProduceDrop(stack) || FarmerRules.hasHerbQuality(stack)
            || (level != null && level != pick.player.serverLevel()) || !pick.seen.add(stack)) {
            return;
        }
        if (FarmerRules.isSeed(stack)) {
            if (pick.known) {
                SeedSelection.inherit(pick.player.serverLevel(), pick.root, stack);
            }
            pick.seeds.add(stack);
            return;
        }
        if (pick.known && !pick.early) {
            FarmerPerks.morePicked(pick.player, stack, !pick.firstDone, pick.doubled);
            pick.firstDone = true;
        }
        grade(pick, stack);
        if (pick.breeding != null && !pick.early) pick.breeding.share(stack);
    }

    private static void grade(Pick pick, ItemStack stack) {
        if (pick.best == null) {
            pick.best = CropQuality.NONE;
            if (pick.known) {
                ServerLevel level = pick.player.serverLevel();
                CropQuality grade = FarmerRules.roll(level.random, pick.fertility, pick.bonemealed || pick.early, pick.odds, pick.selection);
                if (!pick.early && grade == CropQuality.NONE) {
                    grade = CropQuality.ONE_STAR;
                }
                pick.best = SeedSelection.harvest(level, pick.root, stack, grade, pick.bonemealed, pick.early);
            }
        }
        CropQuality.writeToStack(stack, pick.best);
    }

    /** The click is over: pay the farmer for what was picked and close the pick. */
    public static void end() {
        Pick pick = current;
        if (pick == null) {
            return;
        }
        if (--pick.depth > 0) {
            return;
        }
        current = null;
        if (pick.best == null) {
            for (ItemStack seed : pick.seeds) {
                grade(pick, seed);
            }
        }
        if (pick.best != null) {
            BonemealMarks.take(pick.player.serverLevel(), pick.pos);
            if (!pick.root.equals(pick.pos)) {
                BonemealMarks.take(pick.player.serverLevel(), pick.root);
            }
            if (FarmerRules.isFarmer(pick.player)) FarmerRules.payForHarvest(pick.player, pick.crop, pick.best, pick.known, pick.bonemealed, pick.early);
            int cost = FarmerPerks.handDrain(pick.player);
            if (pick.breeding != null) {
                pick.breeding.picked(pick.player.serverLevel().getBlockState(pick.pos).is(pick.crop.block()),pick.early);
                cost = pick.breeding.drain(cost);
            }
            FarmerRules.drainAfterHarvest(pick.player.serverLevel(), pick.root, cost);
            if (!pick.player.serverLevel().getBlockState(pick.pos).is(pick.crop.block())) {
                SeedSelection.clear(pick.player.serverLevel(), pick.pos);
            }
        }
    }
}
