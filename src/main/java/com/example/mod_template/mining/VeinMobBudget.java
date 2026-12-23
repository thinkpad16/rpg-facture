package com.example.mod_template.mining;

import net.minecraft.nbt.CompoundTag;

/** Lifetime allowance shared by all miners and faces of one vein. Server thread only. */
public final class VeinMobBudget {
    public static final int LIMIT = 5;
    private static final String KEY = "EchoMobsSpent";
    private int remaining = LIMIT;

    public int remaining() { return remaining; }

    public void spawned() {
        if (remaining > 0) remaining--;
    }

    public void save(CompoundTag tag) {
        tag.putInt(KEY, LIMIT - remaining);
    }

    public void load(CompoundTag tag) {
        remaining = LIMIT - Math.clamp(tag.getInt(KEY), 0, LIMIT);
    }

    /** Partition the unused slots instead of giving each fragment a fresh allowance. */
    public void inherit(int available, int fragments, int index) {
        if (fragments < 1 || index < 0 || index >= fragments) throw new IllegalArgumentException("Invalid fragment");
        int share = available / fragments + (index < available % fragments ? 1 : 0);
        remaining = Math.min(remaining, Math.max(0, share));
    }
}
