package com.example.mod_template.royal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Things that wait for a player: a finished order, a payment, a refund that did not fit or came while they were away.
 * They lie with the world, not in a block, and are taken at any order board; nothing is ever dropped on the ground.
 */
public final class Parcels extends SavedData {

    private static final Factory<Parcels> FACTORY = new Factory<>(Parcels::new, Parcels::load, null);
    private final Map<UUID, List<ItemStack>> waiting = new HashMap<>();
    /** Lines for players who were away when they were to be told, as json. */
    private final Map<UUID, List<String>> notes = new HashMap<>();
    private static final int MAX_NOTES = 20;

    public static Parcels get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "mod_template_parcels");
    }

    /** Into the player's bag, and what does not fit (or all of it, when they are away) into their parcels. */
    public static void give(MinecraftServer server, UUID who, List<ItemStack> stacks) {
        ServerPlayer player = server.getPlayerList().getPlayer(who);
        List<ItemStack> left = new ArrayList<>();
        for (ItemStack s : stacks) {
            ItemStack rest = s.copy();
            if (player != null && player.isAlive()) {
                player.getInventory().add(rest);
            }
            if (!rest.isEmpty()) {
                left.add(rest);
            }
        }
        if (!left.isEmpty()) {
            Parcels p = get(server);
            p.waiting.computeIfAbsent(who, u -> new ArrayList<>()).addAll(left);
            p.setDirty();
            if (player != null) {
                player.sendSystemMessage(Component.translatable("message.mod_template.parcels.waiting").withStyle(ChatFormatting.GOLD));
            }
        }
    }

    /** Tells the player now, or when they next come in. */
    public static void tell(MinecraftServer server, UUID who, Component line) {
        ServerPlayer player = server.getPlayerList().getPlayer(who);
        if (player != null) {
            player.sendSystemMessage(line);
            return;
        }
        Parcels p = get(server);
        List<String> mine = p.notes.computeIfAbsent(who, u -> new ArrayList<>());
        if (mine.size() >= MAX_NOTES) {
            mine.remove(0);
        }
        mine.add(Component.Serializer.toJson(line, server.registryAccess()));
        p.setDirty();
    }

    /** What the player missed while away. */
    public void readNotes(ServerPlayer player) {
        List<String> mine = notes.remove(player.getUUID());
        if (mine == null) {
            return;
        }
        setDirty();
        for (String json : mine) {
            Component line = Component.Serializer.fromJson(json, player.registryAccess());
            if (line != null) {
                player.sendSystemMessage(line);
            }
        }
    }

    public List<ItemStack> of(UUID who) {
        return waiting.getOrDefault(who, List.of());
    }

    /** Hands over all that fits; the rest keeps waiting. False when something had no room. */
    public boolean collect(ServerPlayer player) {
        List<ItemStack> mine = waiting.get(player.getUUID());
        if (mine == null) {
            return true;
        }
        mine.forEach(s -> player.getInventory().add(s));
        mine.removeIf(ItemStack::isEmpty);
        if (mine.isEmpty()) {
            waiting.remove(player.getUUID());
        }
        setDirty();
        return mine.isEmpty();
    }

    private static Parcels load(CompoundTag tag, HolderLookup.Provider registries) {
        Parcels p = new Parcels();
        for (Tag t : tag.getList("players", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) t;
            List<ItemStack> list = new ArrayList<>();
            for (Tag s : one.getList("items", Tag.TAG_COMPOUND)) {
                ItemStack.parse(registries, s).ifPresent(list::add);
            }
            if (!list.isEmpty()) {
                p.waiting.put(one.getUUID("id"), list);
            }
        }
        for (Tag t : tag.getList("notes", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) t;
            List<String> list = new ArrayList<>();
            one.getList("lines", Tag.TAG_STRING).forEach(s -> list.add(s.getAsString()));
            p.notes.put(one.getUUID("id"), list);
        }
        return p;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag players = new ListTag();
        waiting.forEach((id, list) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("id", id);
            ListTag items = new ListTag();
            list.stream().filter(s -> !s.isEmpty()).forEach(s -> items.add(s.save(registries)));
            one.put("items", items);
            players.add(one);
        });
        tag.put("players", players);
        ListTag told = new ListTag();
        notes.forEach((id, list) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("id", id);
            ListTag lines = new ListTag();
            list.forEach(s -> lines.add(net.minecraft.nbt.StringTag.valueOf(s)));
            one.put("lines", lines);
            told.add(one);
        });
        tag.put("notes", told);
        return tag;
    }
}
