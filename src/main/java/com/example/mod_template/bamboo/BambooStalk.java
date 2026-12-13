package com.example.mod_template.bamboo;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Discovers a vertical connected column of {@link RpgBambooBlock} segments of the same tier & mode
 * (1..{@link #MAX_HEIGHT} blocks tall), resolving to its canonical bottom {@code basePos} controller.
 */
public record BambooStalk(BlockPos basePos, int height, RpgBambooTier tier, boolean regenerating) {

    public static final int MAX_HEIGHT = 6;

    public BlockPos topPos() {
        return basePos.above(Math.max(0, height - 1));
    }

    public int totalCutsRequired() {
        return computeCutsRequired(tier, height);
    }

    public static int computeCutsRequired(RpgBambooTier tier, int stalkHeight) {
        int h = Math.max(1, Math.min(MAX_HEIGHT, stalkHeight));
        return tier.baseCutsRequired() + Math.min(3, Math.max(0, h - 2));
    }

    public long stalkSeed() {
        long h = basePos.asLong() * 0x9E3779B97F4A7C15L ^ (tier.ordinal() * 0xBF58476D1CE4E5B9L);
        h ^= (h >>> 33);
        return h;
    }

    public static BambooStalk discover(BlockGetter level, BlockPos anyPos, RpgBambooTier tier, boolean regenerating) {
        BlockPos base = anyPos.immutable();
        int stepsDown = 0;
        while (stepsDown < MAX_HEIGHT && matches(level, base.below(), tier, regenerating)) {
            base = base.below();
            stepsDown++;
        }
        int height = 1;
        while (height < MAX_HEIGHT && matches(level, base.above(height), tier, regenerating)) {
            height++;
        }
        return new BambooStalk(base, height, tier, regenerating);
    }

    public static boolean matches(BlockGetter level, BlockPos pos, RpgBambooTier tier, boolean regenerating) {
        BlockState st = level.getBlockState(pos);
        return st.getBlock() instanceof RpgBambooBlock b
            && b.getTier() == tier
            && b.isRegenerating() == regenerating;
    }
}
