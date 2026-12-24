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

    public List<ItemStack> of(UUID who) {
        return waiting.getOrDefault(who, List.of());
    }

    /** Hands over all that fits; the rest keeps waiting. */
    public void collect(ServerPlayer player) {
        List<ItemStack> mine = waiting.get(player.getUUID());
        if (mine == null) {
            return;
        }
        mine.forEach(s -> player.getInventory().add(s));
        mine.removeIf(ItemStack::isEmpty);
        if (mine.isEmpty()) {
            waiting.remove(player.getUUID());
        }
        setDirty();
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
        return tag;
    }
}
