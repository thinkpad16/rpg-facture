package com.example.mod_template.profession;

import com.example.mod_template.unlock.Unlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/**
 * Lines above the hotbar for work the player cannot do yet. Each says why and what to do about it: the level needed and
 * the player's own, the talent and the level it opens at, or the key of the professions menu.
 */
public final class Refuse {

    private Refuse() {
    }

    /** «...from level %s (you have %s)»: the key's text takes these two after any arguments of its own. */
    public static void level(ServerPlayer p, String key, Profession profession, int need, Object... before) {
        Object[] args = java.util.Arrays.copyOf(before, before.length + 2);
        args[before.length] = need;
        args[before.length + 1] = Unlocks.effectiveLevel(p, profession);
        show(p, Component.translatable(key, args));
    }

    /** The key's text takes the level the talent opens at and the key of the professions menu. */
    public static void talent(ServerPlayer p, String key, Profession profession, String perk) {
        ProfessionPerk found = PlayerProfessions.findPerk(ProfessionTrees.get(profession), perk);
        show(p, Component.translatable(key, found == null ? 1 : found.levelForRank(0), menu()));
    }

    /** The key's text takes the key of the professions menu. */
    public static void profession(ServerPlayer p, String key) {
        show(p, Component.translatable(key, menu()));
    }

    private static Component menu() {
        return Component.keybind("key.mod_template.professions");
    }

    private static void show(ServerPlayer p, MutableComponent line) {
        p.displayClientMessage(line.withStyle(ChatFormatting.RED), true);
    }
}
