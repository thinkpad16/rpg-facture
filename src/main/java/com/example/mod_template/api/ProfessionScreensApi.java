package com.example.mod_template.api;

import com.example.mod_template.net.OpenProfessionScreenPayload;
import com.example.mod_template.profession.Profession;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * Server-side API for other mods: open the profession chart on a player's client.
 *
 * <pre>{@code
 * ProfessionScreensApi.open(player);                              // last viewed profession
 * ProfessionScreensApi.open(player, Profession.MINER);            // a given profession tab
 * ProfessionScreensApi.open(player, Profession.COOK, "big_pot");  // a tab with a perk selected
 * }</pre>
 *
 * <p>Client-side code (another mod's button, NPC screen, quest book…) should use
 * {@code com.example.mod_template.api.client.ProfessionScreens} instead — no packet needed.
 * The same is available to datapacks and command blocks as {@code /professionscreen}.
 */
public final class ProfessionScreensApi {

    private ProfessionScreensApi() {
    }

    /** Opens the chart on the last viewed profession. Returns false when the client does not have this mod. */
    public static boolean open(ServerPlayer player) {
        return open(player, null, null);
    }

    public static boolean open(ServerPlayer player, @Nullable Profession profession) {
        return open(player, profession, null);
    }

    /**
     * Opens the chart on a profession tab with a perk selected and scrolled into view.
     *
     * @param profession the tab to show, or null for the last viewed one
     * @param perkId     perk id to focus (see {@code ProfessionTrees}), or null
     */
    public static boolean open(ServerPlayer player, @Nullable Profession profession, @Nullable String perkId) {
        if (!ServerPlayNetworking.canSend(player, OpenProfessionScreenPayload.TYPE)) {
            return false;
        }
        ServerPlayNetworking.send(player, new OpenProfessionScreenPayload(
            profession == null ? "" : profession.id(), perkId == null ? "" : perkId));
        return true;
    }
}
