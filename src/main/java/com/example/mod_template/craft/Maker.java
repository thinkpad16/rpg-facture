package com.example.mod_template.craft;

import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

/** Who made a piece of gear: their name stays on it and shows in its tooltip («Виготовив: …»). */
public final class Maker {

    public static final String KEY = "mod_template_maker";

    private Maker() {
    }

    /** Signs the piece with the player's name, unless someone already made it (an upgrade keeps its first maker). */
    public static void sign(ItemStack stack, ServerPlayer player) {
        sign(stack, player.getGameProfile().getName());
    }

    public static void sign(ItemStack stack, String name) {
        if (stack.isEmpty() || name == null || name.isEmpty() || !nameOf(stack).isEmpty()) {
            return;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(KEY, name));
    }

    /**
     * What a master writes on their work: the name, and with a mastery rank their brand after it
     * ({@code Name|blacksmith:3}; a player's name never has a bar in it). The whole string travels wherever the name
     * does; {@link #name} and {@link #brand} take it apart.
     */
    public static String signature(ServerPlayer player, Profession profession) {
        String name = player.getGameProfile().getName();
        int rank = ProfessionService.get(player).get(profession).mastery();
        return rank <= 0 ? name : name + "|" + profession.id() + ":" + rank;
    }

    /** The name alone. */
    public static String name(String signature) {
        int bar = signature.indexOf('|');
        return bar < 0 ? signature : signature.substring(0, bar);
    }

    /** The brand's rank and profession, null when the signature has none. */
    @Nullable
    public static Brand brand(String signature) {
        int bar = signature.indexOf('|');
        int colon = signature.lastIndexOf(':');
        if (bar < 0 || colon < bar) {
            return null;
        }
        Profession profession = Profession.byId(signature.substring(bar + 1, colon));
        try {
            int rank = Integer.parseInt(signature.substring(colon + 1));
            return profession == null || rank < 1 ? null : new Brand(profession, Math.min(PlayerProfessions.MAX_MASTERY, rank));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public record Brand(Profession profession, int rank) {
    }

    /** The signature on a thing, gear or a stack; empty when nobody signed it. */
    public static String signatureOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        String own = data == null ? "" : data.copyTag().getString(KEY);
        return own.isEmpty() ? MadeBy.signatureOf(stack) : own;
    }

    /** The maker's name, empty when the piece has none. */
    public static String nameOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : name(data.copyTag().getString(KEY));
    }
}
