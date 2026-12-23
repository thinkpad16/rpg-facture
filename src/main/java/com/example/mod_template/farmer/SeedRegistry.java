package com.example.mod_template.farmer;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import com.example.mod_template.net.CultivarLabels;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/** Server-thread only. One catalogue for all dimensions, indexed by canonical cultivar identity. */
public final class SeedRegistry extends SavedData {
    private static final Factory<SeedRegistry> FACTORY = new Factory<>(SeedRegistry::new, SeedRegistry::load, null);
    private static final Pattern NAME = Pattern.compile("[A-Za-zА-Яа-яІіЇїЄєҐґ][A-Za-zА-Яа-яІіЇїЄєҐґ '’0-9-]{1,22}[A-Za-zА-Яа-яІіЇїЄєҐґ0-9]");
    private static final Pattern BLOCKED = Pattern.compile("admin|moderator|server|адмін|модератор|сервер|хуй|хую|пізд|пизд|бляд|блять|fuck|shit|nigg");
    private record Entry(String key, UUID owner, String author, String name) {}
    private record Preview(int id, String name, int nonce, long expires) {}
    private final List<Entry> entries = new ArrayList<>();
    private final Map<String, Integer> ids = new HashMap<>();
    private final Map<String, Integer> names = new HashMap<>();
    private final Map<UUID, Preview> previews = new HashMap<>();
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private long nextBroadcast;
    private int nonce;

    private static SeedRegistry get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "mod_template_cultivars");
    }

    private static SeedRegistry load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new SeedRegistry();
        ListTag rows = tag.getList("Entries", Tag.TAG_COMPOUND);
        for (int i = 0; i < rows.size(); i++) {
            CompoundTag row = rows.getCompound(i);
            data.append(new Entry(row.getString("Key"), row.getUUID("Owner"), row.getString("Author"), row.getString("Name")));
        }
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag rows = new ListTag();
        for (var entry : entries) {
            CompoundTag row = new CompoundTag();
            row.putString("Key", entry.key);
            row.putUUID("Owner", entry.owner);
            row.putString("Author", entry.author);
            row.putString("Name", entry.name);
            rows.add(row);
        }
        tag.put("Entries", rows);
        return tag;
    }

    private void append(Entry e) {
        entries.add(e);
        ids.put(e.key, entries.size());
        if (!e.name.isEmpty()) names.put(fold(e.name), entries.size());
    }

    private static MutableComponent msg(String key, Object... args) {
        return Component.translatable("cultivar.mod_template." + key, args);
    }

    public static void discover(ServerPlayer player, String canonicalKey) {
        SeedRegistry data = get(player.serverLevel());
        if (canonicalKey.isBlank() || data.ids.containsKey(canonicalKey)) return;
        data.append(new Entry(canonicalKey, player.getUUID(), player.getGameProfile().getName(), ""));
        data.setDirty();
        int id = data.entries.size();
        player.sendSystemMessage(msg("first", id).withStyle(ChatFormatting.GOLD).append(" ").append(nameButton(id)));
    }

    private static Component nameButton(int id) {
        return msg("suggest").withStyle(s -> s.withColor(ChatFormatting.GREEN).withUnderlined(true)
            .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/cultivar name " + id + " ")));
    }

    public static String label(ServerLevel level, String canonicalKey) {
        SeedRegistry data = get(level);
        Integer id = data.ids.get(canonicalKey);
        if (id == null) return "";
        Entry e = data.entries.get(id - 1);
        return e.name.isEmpty() ? "" : "#" + id + " " + e.name + " · " + e.author;
    }

    private static String fold(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[ ’'-]", "");
    }

    private static int fail(ServerPlayer p, String key) {
        p.sendSystemMessage(msg(key).withStyle(ChatFormatting.RED));
        return 0;
    }

    private int list(ServerPlayer p, int page) {
        int found = 0;
        for (int i = entries.size(); i > 0; i--) {
            Entry e = entries.get(i - 1);
            if (!e.owner.equals(p.getUUID())) continue;
            if (found++ < (page - 1L) * 6) continue;
            if (found > page * 6L) {
                p.sendSystemMessage(msg("next", page + 1));
                break;
            }
            var label = Component.literal("#" + i + " ");
            for (String crop : e.key.split("[|]",2)[0].split(",")) {
                label.append(GraftCrops.fruit(crop).getHoverName()).append(" ");
            }
            p.sendSystemMessage(label.append(
                e.name.isEmpty() ? nameButton(i) : Component.literal(e.name)));
        }
        return found <= (page - 1L) * 6 ? fail(p, "empty") : 1;
    }

    private int set(ServerPlayer p, int id, String input, boolean admin, boolean confirm) {
        if (id < 1 || id > entries.size()) return fail(p, "unknown");
        Entry current = entries.get(id - 1);
        if (!admin && (!current.owner.equals(p.getUUID()) || !current.name.isEmpty())) return fail(p, "locked");
        long now = p.serverLevel().getServer().overworld().getGameTime();
        String name = Normalizer.normalize(input.strip(), Normalizer.Form.NFC).replaceAll(" +", " ");
        if (!(admin && input.isEmpty())) {
            if (!NAME.matcher(name).matches() || BLOCKED.matcher(fold(name)).find()) return fail(p, "invalid");
            if (names.getOrDefault(fold(name), id) != id) return fail(p, "taken");
        }
        if (!admin && !confirm) {
            if (cooldown.getOrDefault(p.getUUID(), 0L) > now) return fail(p, "slow");
            cooldown.put(p.getUUID(), now + 60);
            int token = ++nonce;
            previews.put(p.getUUID(), new Preview(id, name, token, now + 1200));
            p.sendSystemMessage(msg("warning", id, name).withStyle(ChatFormatting.YELLOW));
            p.sendSystemMessage(msg("confirm", id, token).withStyle(s -> s.withColor(ChatFormatting.GREEN)
                .withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                    "/cultivar confirm " + id + " " + token))));
            return 1;
        }
        names.remove(fold(current.name));
        if (!name.isEmpty()) names.put(fold(name), id);
        entries.set(id - 1, new Entry(current.key, current.owner, current.author, name));
        setDirty();
        CultivarLabels update = new CultivarLabels(Map.of(current.key, label(p.serverLevel(),current.key)));
        for (ServerPlayer online : p.serverLevel().getServer().getPlayerList().getPlayers()) {
            if (ServerPlayNetworking.canSend(online, CultivarLabels.TYPE)) ServerPlayNetworking.send(online, update);
        }
        p.sendSystemMessage(msg("saved", id, name));
        if (!admin && now >= nextBroadcast) {
            nextBroadcast = now + 1200;
            p.serverLevel().getServer().getPlayerList().broadcastSystemMessage(
                msg("announced", current.author, id, name).withStyle(ChatFormatting.GOLD), false);
        }
        return 1;
    }

    private int confirm(ServerPlayer p, int id, int token) {
        Preview preview = previews.get(p.getUUID());
        if (preview == null || preview.id != id || preview.nonce != token
                || preview.expires <= p.serverLevel().getServer().overworld().getGameTime()) return fail(p, "expired");
        previews.remove(p.getUUID());
        return set(p, id, preview.name, false, true);
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(CultivarLabels.TYPE, CultivarLabels.CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (!ServerPlayNetworking.canSend(handler.player,CultivarLabels.TYPE)) return;
            Map<String,String> batch = new HashMap<>();
            for (Entry entry : get(server.overworld()).entries) {
                if (entry.name.isEmpty()) continue;
                batch.put(entry.key, label(server.overworld(), entry.key));
                if (batch.size() == 128) {
                    sender.sendPacket(new CultivarLabels(Map.copyOf(batch)));
                    batch.clear();
                }
            }
            if (!batch.isEmpty()) sender.sendPacket(new CultivarLabels(batch));
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
            var root = Commands.literal("cultivar");
            root.then(Commands.literal("list").executes(c -> get(c.getSource().getLevel()).list(c.getSource().getPlayerOrException(), 1))
                .then(Commands.argument("page", IntegerArgumentType.integer(1)).executes(c ->
                    get(c.getSource().getLevel()).list(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "page")))));
            for (boolean admin : new boolean[]{false, true}) {
                root.then(Commands.literal(admin ? "rename" : "name").requires(s -> !admin || s.hasPermission(2))
                    .then(Commands.argument("id", IntegerArgumentType.integer(1))
                    .then(Commands.argument("name", StringArgumentType.greedyString()).executes(c ->
                        get(c.getSource().getLevel()).set(c.getSource().getPlayerOrException(),
                            IntegerArgumentType.getInteger(c, "id"), StringArgumentType.getString(c, "name"), admin, false)))));
            }
            root.then(Commands.literal("confirm").then(Commands.argument("id", IntegerArgumentType.integer(1))
                .then(Commands.argument("token", IntegerArgumentType.integer()).executes(c ->
                    get(c.getSource().getLevel()).confirm(c.getSource().getPlayerOrException(),
                        IntegerArgumentType.getInteger(c, "id"), IntegerArgumentType.getInteger(c, "token"))))));
            root.then(Commands.literal("clear").requires(s -> s.hasPermission(2))
                .then(Commands.argument("id", IntegerArgumentType.integer(1)).executes(c ->
                    get(c.getSource().getLevel()).set(c.getSource().getPlayerOrException(),
                        IntegerArgumentType.getInteger(c, "id"), "", true, false))));
            dispatcher.register(root);
        });
    }
}
