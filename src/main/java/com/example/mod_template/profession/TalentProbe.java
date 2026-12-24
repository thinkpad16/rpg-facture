package com.example.mod_template.profession;

import com.example.mod_template.ModTemplate;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;

/**
 * In-game checks of talents one at a time: the same action without the talent and with it, against what the talent
 * promises. The player practises only the probed profession at level 100 and starts with no talents.
 */
public final class TalentProbe {

    public interface Part {
        void run() throws Exception;
    }

    private final ServerPlayer player;
    private final Profession profession;
    private final PlayerProfessions data;
    private final Set<String> seen = new LinkedHashSet<>();
    private final List<String> lines = new ArrayList<>();
    private boolean allOk = true;

    public TalentProbe(ServerPlayer player, Profession profession) {
        this.player = player;
        this.profession = profession;
        this.data = only(player, profession);
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        player.getInventory().clearContent();
    }

    /** The player practises this profession alone, at level 100 and without talents. */
    public static PlayerProfessions only(ServerPlayer player, Profession profession) {
        PlayerProfessions data = ProfessionService.get(player);
        for (Profession p : data.chosenProfessions()) {
            data.abandon(p);
        }
        data.choose(profession);
        data.setLevel(profession, 100);
        return data;
    }

    public PlayerProfessions data() {
        return data;
    }

    public void rank(String perk, int rank) {
        if (PlayerProfessions.findPerk(ProfessionTrees.get(profession), perk) == null) {
            throw new IllegalArgumentException("no talent " + perk);
        }
        data.forceRank(profession, perk, rank);
    }

    public void ok(String perk, String what, boolean ok) {
        seen.add(perk);
        lines.add(perk + " " + what + (ok ? "" : " (FAIL)"));
        allOk &= ok;
    }

    /** A measured value against the promised one. */
    public void is(String perk, double got, double want, double tolerance) {
        ok(perk, String.format(Locale.ROOT, "%.3g/%.3g", got, want), Math.abs(got - want) <= tolerance);
    }

    /** How often (in %) it happens in n tries. */
    public static double percent(int n, BooleanSupplier hit) {
        int hits = 0;
        for (int i = 0; i < n; i++) {
            hits += hit.getAsBoolean() ? 1 : 0;
        }
        return 100.0 * hits / n;
    }

    /** A chance: {@code before} % without the talent, {@code want} % at this rank, both within five standard deviations. */
    public void chance(String perk, int rank, double before, double want, int n, BooleanSupplier hit) {
        rank(perk, 0);
        double none = percent(n, hit);
        rank(perk, rank);
        double with = percent(n, hit);
        rank(perk, 0);
        ok(perk, String.format(Locale.ROOT, "%.1f→%.1f%% (%.0f→%.0f)", none, with, before, want),
            Math.abs(none - before) <= spread(before, n) && Math.abs(with - want) <= spread(want, n));
    }

    private static double spread(double percent, int n) {
        double p = percent / 100;
        return p <= 0 || p >= 1 ? 1e-9 : 500 * Math.sqrt(p * (1 - p) / n);
    }

    /** Runs a group of checks; an exception fails the group, not the whole run. */
    public void part(String name, Part part) {
        try {
            part.run();
        } catch (Exception | LinkageError e) {
            ModTemplate.LOGGER.error("Talent probe: {}", name, e);
            ok(name, e.toString(), false);
        }
    }

    public String report() {
        player.setShiftKeyDown(false);
        player.getInventory().clearContent();
        for (ProfessionPerk perk : ProfessionTrees.get(profession).perks()) {
            data.forceRank(profession, perk.id(), 0);
        }
        return seen.size() + " checked: " + String.join("; ", lines) + (allOk ? " (ok)" : " (FAIL)");
    }

    // ------------------------------------------------------------------ a second player

    /** A second real player of the server (not a fake one) without a client behind the connection. */
    public static ServerPlayer join(ServerLevel level, ServerPlayer near) {
        String name = "AuditSecond";
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer second = new ServerPlayer(level.getServer(), level, profile, cookie.clientInformation());
        // no client behind it: mods that ask the client for their channels would send it away at once
        Connection connection = new Connection(PacketFlow.SERVERBOUND) {
            @Override
            public void disconnect(net.minecraft.network.DisconnectionDetails details) {
            }

            @Override
            public void handleDisconnection() {
            }
        };
        new EmbeddedChannel(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, second, cookie);
        second.setPos(near.getX() + 1, near.getY(), near.getZ());
        second.setGameMode(GameType.SURVIVAL);
        return second;
    }

    public static void leave(ServerPlayer second) {
        second.getServer().getPlayerList().remove(second);
    }
}
