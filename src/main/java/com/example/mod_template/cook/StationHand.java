package com.example.mod_template.cook;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Who works a station by hand. A station that cooks on its own over time (the cooking pot) remembers the last player
 * who put ingredients into it; a dish gets stars only if that player is a cook and stands near it when it is done.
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

    /** The station a player has open (or used last): the one whose slots their clicks may fill. */
    private record Opened(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension, net.minecraft.core.BlockPos pos) {
    }

    private static final java.util.Map<UUID, Opened> OPENED = new java.util.concurrent.ConcurrentHashMap<>();

    /** Block entities of cooking stations that keep an owner (the player who last put ingredients in). */
    public static boolean isStation(BlockEntity be) {
        if (be instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity) {
            return true;
        }
        String n = be.getClass().getName();
        return n.contains("CookingPot") || n.contains("Keg") || n.contains("TeaKettle") || n.contains("FermentationBarrel")
            || n.contains("ApplePress") || n.contains("Skillet") || n.contains("Stove") || n.contains("BakingMat");
    }

    /**
     * A player uses a block. The station only remembers which one it was: it belongs to this player once they put
     * ingredients in ({@link #clicked}), not when they merely open it.
     */
    public static void used(@Nullable BlockEntity station, Player player) {
        if (station != null && station.getLevel() != null && player instanceof ServerPlayer sp
            && !(player instanceof net.fabricmc.fabric.api.entity.FakePlayer) && isStation(station)) {
            OPENED.put(sp.getUUID(), new Opened(station.getLevel().dimension(), station.getBlockPos()));
            // Refresh station cook level on interaction (e.g., pouring water bucket into TeaKettle or after leveling up)
            int live = com.example.mod_template.unlock.Unlocks.effectiveLevel(sp, com.example.mod_template.profession.Profession.COOK);
            if (live > handLevel(station) || sp.getUUID().toString().equals(station.getAttached(LAST_HAND))) {
                own(station, sp);
            }
        }
    }

    public static void forget(ServerPlayer player) {
        OPENED.remove(player.getUUID());
    }

    /** Whether this player has a station open that their menu clicks might fill. */
    public static boolean watching(ServerPlayer player) {
        return OPENED.containsKey(player.getUUID());
    }

    /** The stacks of the menu's slots that are not the player's own inventory (what a click may put into a station). */
    public static java.util.List<ItemStack> snapshot(net.minecraft.world.inventory.AbstractContainerMenu menu, Player player) {
        java.util.List<ItemStack> list = new java.util.ArrayList<>(menu.slots.size());
        for (net.minecraft.world.inventory.Slot slot : menu.slots) {
            list.add(slot.container == player.getInventory() ? ItemStack.EMPTY : slot.getItem().copy());
        }
        return list;
    }

    /** After a menu click: if something was put into a slot of the open station, this player now owns it. */
    public static void clicked(ServerPlayer player, net.minecraft.world.inventory.AbstractContainerMenu menu, java.util.List<ItemStack> before) {
        Opened o = OPENED.get(player.getUUID());
        if (o == null || o.dimension() != player.level().dimension()) {
            return;
        }
        boolean put = false;
        boolean started = before.stream().anyMatch(s -> !s.isEmpty());
        for (int i = 0; i < before.size() && i < menu.slots.size(); i++) {
            net.minecraft.world.inventory.Slot slot = menu.slots.get(i);
            if (slot.container == player.getInventory()) {
                continue;
            }
            ItemStack was = before.get(i);
            ItemStack now = slot.getItem();
            if (!now.isEmpty() && (was.isEmpty() || !ItemStack.isSameItemSameComponents(was, now) || now.getCount() > was.getCount())) {
                put = true;
                break;
            }
        }
        if (!put || player.distanceToSqr(o.pos().getCenter()) > 64) {
            return;
        }
        BlockEntity station = player.level().getBlockEntity(o.pos());
        if (station != null && isStation(station)) {
            if (started && station.hasAttached(LAST_HAND) && !CookRules.isCook(player)) {
                return; // a helping hand with the coal does not take the dish from its cook
            }
            own(station, player);
        }
    }

    /** The player owns this station: their cook level is what it may cook, their perks are what it works with. */
    public static void own(BlockEntity station, ServerPlayer sp) {
        String id = sp.getUUID().toString();
        int level = com.example.mod_template.unlock.Unlocks.effectiveLevel(sp,
            com.example.mod_template.profession.Profession.COOK);
        if (!id.equals(station.getAttached(LAST_HAND)) || level != handLevel(station)) {
            station.setAttached(LAST_HAND, id);
            station.setAttached(HAND_LEVEL, level);
            station.setChanged();
        }
    }

    /** The cook working this station now: the last player who put ingredients in, if online, a cook, and within reach. */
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

    /** Whether the station may cook this dish by itself (always honours live cook level of nearby owner). */
    public static boolean mayCook(BlockEntity station, net.minecraft.world.item.ItemStack result) {
        int lvl = handLevel(station);
        ServerPlayer live = cookAt(station);
        if (live != null) {
            lvl = Math.max(lvl, com.example.mod_template.unlock.Unlocks.effectiveLevel(live,
                com.example.mod_template.profession.Profession.COOK));
        }
        boolean may = com.example.mod_template.unlock.Unlocks.stationCanCook(lvl, result);
        if (!may) {
            sayLocked(station, live, result);
        }
        return may;
    }

    /** When each station last said why it stays cold. */
    private static final java.util.Map<BlockEntity, Long> SAID = new java.util.WeakHashMap<>();

    /** A station that will not cook a dish tells whoever stands at it what level the dish asks for. */
    private static void sayLocked(BlockEntity station, @Nullable ServerPlayer owner, net.minecraft.world.item.ItemStack dish) {
        if (!(station.getLevel() instanceof ServerLevel level)) {
            return;
        }
        long now = level.getGameTime();
        Long last = SAID.get(station);
        if (last != null && now - last < 100 && now >= last) {
            return;
        }
        var at = station.getBlockPos().getCenter();
        ServerPlayer p = owner != null && owner.distanceToSqr(at) <= 36 ? owner
            : level.getNearestPlayer(at.x, at.y, at.z, 6, false) instanceof ServerPlayer near ? near : null;
        if (p == null || !watching(p) || !OPENED.get(p.getUUID()).pos().equals(station.getBlockPos())) {
            return;
        }
        SAID.put(station, now);
        com.example.mod_template.profession.Refuse.level(p, "message.mod_template.unlock.dish",
            com.example.mod_template.profession.Profession.COOK,
            com.example.mod_template.unlock.Unlocks.SERVER.dishLevel(dish.getItem()));
    }

    public static int batches(BlockEntity station) {
        return station.getAttachedOrElse(BATCHES, 0);
    }

    public static void madeBatch(BlockEntity station) {
        station.setAttached(BATCHES, batches(station) + 1);
        station.setChanged();
    }
}
