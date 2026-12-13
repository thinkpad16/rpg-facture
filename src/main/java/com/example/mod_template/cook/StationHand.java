package com.example.mod_template.cook;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Who works a station by hand. A station that cooks on its own over time (the cooking pot) remembers the last player
 * who opened it; a dish gets stars only if that player is a cook and stands near it when it is done.
 */
public final class StationHand {

    public static final int REACH = 16;

    public static final AttachmentType<String> LAST_HAND = AttachmentRegistry.create(
        ModTemplate.id("last_hand"), builder -> builder.persistent(Codec.STRING));
    /** Dishes a station has made, for the cook's chances ({@link CookRules#dish}). */
    public static final AttachmentType<Integer> BATCHES = AttachmentRegistry.create(
        ModTemplate.id("batches"), builder -> builder.persistent(Codec.INT));

    /**
     * Cook level of the last player who opened the station, taken when they opened it: what the station may cook by
     * itself ({@link com.example.mod_template.unlock.Unlocks#stationCanCook}). Creative mode counts as no limit.
     */
    public static final AttachmentType<Integer> HAND_LEVEL = AttachmentRegistry.create(
        ModTemplate.id("hand_level"), builder -> builder.persistent(Codec.INT));

    private StationHand() {
    }

    public static void init() {
        // touching the class registers the attachments
    }

    public static void used(@Nullable BlockEntity station, Player player) {
        if (station != null && player instanceof ServerPlayer sp && !(player instanceof net.fabricmc.fabric.api.entity.FakePlayer)) {
            String id = sp.getUUID().toString();
            int level = com.example.mod_template.unlock.Unlocks.effectiveLevel(sp,
                com.example.mod_template.profession.Profession.COOK);
            if (!id.equals(station.getAttached(LAST_HAND)) || level != handLevel(station)) {
                station.setAttached(LAST_HAND, id);
                station.setAttached(HAND_LEVEL, level);
                station.setChanged();
            }
        }
    }

    /** The cook working this station now: the last player who opened it, if online, a cook, and within reach. */
    @Nullable
    public static ServerPlayer cookAt(BlockEntity station) {
        String id = station.getAttached(LAST_HAND);
        if (id == null || !(station.getLevel() instanceof ServerLevel level)) {
            return null;
        }
        ServerPlayer p;
        try {
            p = level.getServer().getPlayerList().getPlayer(UUID.fromString(id));
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (p == null || p.level() != level || !CookRules.isCook(p)
            || p.distanceToSqr(station.getBlockPos().getCenter()) > REACH * REACH) {
            return null;
        }
        return p;
    }

    /** What the station may cook: the cook level of whoever last opened it (0 when nobody did). */
    public static int handLevel(BlockEntity station) {
        return station.getAttachedOrElse(HAND_LEVEL, 0);
    }

    /** Whether the station may cook this dish by itself. */
    public static boolean mayCook(BlockEntity station, net.minecraft.world.item.ItemStack result) {
        return com.example.mod_template.unlock.Unlocks.stationCanCook(handLevel(station), result);
    }

    public static int batches(BlockEntity station) {
        return station.getAttachedOrElse(BATCHES, 0);
    }

    public static void madeBatch(BlockEntity station) {
        station.setAttached(BATCHES, batches(station) + 1);
        station.setChanged();
    }
}
