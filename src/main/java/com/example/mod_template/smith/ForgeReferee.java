package com.example.mod_template.smith;

import com.example.mod_template.compat.Claims;
import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.ProfessionEffects;
import com.example.mod_template.craft.MasterAtWork;
import com.example.mod_template.craft.WorkPose;
import com.example.mod_template.craft.play.Play;
import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.net.ForgePayloads;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Judges the games on the anvil on the server. The client tells only what the smith did (when the hammer fell, how it was
 * wound up, which rune was struck); the grade is worked out here by {@link ForgeRules}, the same rules the client plays by.
 * How far a blow fell from the mark is the one thing taken on trust: the server has no pictures to measure it on.
 */
public final class ForgeReferee {

    /** One smith's game: what it was started with, the time it has taken so far by the smith's own count. */
    private static final class Game {
        private final ForgePayloads.Start start;
        private final long sentNanos = System.nanoTime();
        private int claimed;
        private ForgeRules.Temper temper;
        private long sealNanos;

        private Game(ForgePayloads.Start start) {
            this.start = start;
        }
    }

    /** A smith who has not struck for so long is no longer at work. */
    private static final int AT_ANVIL_TICKS = 80;
    private static final Map<UUID, Game> GAMES = new HashMap<>();

    private ForgeReferee() {
    }

    /** A game was sent to this smith. */
    static void begin(ServerPlayer player, ForgePayloads.Start start) {
        GAMES.put(player.getUUID(), new Game(start));
        MasterAtWork.show(player, WorkPose.HAMMER, AT_ANVIL_TICKS);
    }

    /** The Seal of Legend begins now. */
    static void beginSeal(ServerPlayer player) {
        Game game = GAMES.get(player.getUUID());
        if (game != null) {
            game.sealNanos = System.nanoTime();
        }
    }

    static void forget(UUID player) {
        GAMES.remove(player);
    }

    /** What the smith did, from the client: judged, then settled by {@link AnvilWork#strike}. */
    static void received(ServerPlayer player, ForgePayloads.Strike strike) {
        BlockPos pos = strike.pos();
        int[] moves = strike.moves();
        int kind = strike.kind();
        if (!player.level().isLoaded(pos) || !ForgeMetalLogic.isWithinReach(player, pos, 0.55)
            || !(player.level().getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil)
            || !Claims.orTell(player, Claims.mayUse(player, pos))) {
            return;
        }
        MasterAtWork.show(player, WorkPose.HAMMER, AT_ANVIL_TICKS);
        if (kind == AnvilWork.FLIP) {
            AnvilWork.strike(player, pos, 1f, kind);
            return;
        }
        if (kind == AnvilWork.SEAT) {
            AnvilWork.strike(player, pos, seat(player, anvil.work(), moves), kind);
            return;
        }
        Game game = GAMES.get(player.getUUID());
        if (game == null || !game.start.pos().equals(pos)) {
            return;
        }
        switch (kind) {
            case AnvilWork.BLOW -> AnvilWork.strike(player, pos, blow(player, game, anvil, moves), kind);
            case AnvilWork.TEMPER_BLOW -> {
                int spot = moves.length == 1 ? temper(game).blow(moves[0]) : -2;
                if (spot > -2) {
                    AnvilWork.strike(player, pos, spot >= 0 ? 1f : 0.2f, kind);
                }
            }
            case AnvilWork.PASSED -> AnvilWork.strike(player, pos, passed(player, game, anvil.work()), kind);
            case AnvilWork.LEGEND -> AnvilWork.strike(player, pos, seal(player, game, moves) / 3f, kind);
            default -> {
            }
        }
    }

    private static ForgeRules.Temper temper(Game game) {
        if (game.temper == null) {
            game.temper = new ForgeRules.Temper(game.start);
        }
        return game.temper;
    }

    private static float blow(ServerPlayer player, Game game, ForgeAnvilBlockEntity anvil, int[] moves) {
        ItemStack blank = anvil.work();
        ForgeWork.Work work = ForgeWork.isBlank(blank) ? ForgeWork.read(blank) : null;
        if (work == null || moves.length != 3) {
            return 0f;
        }
        int stage = ForgeRules.stage(game.start, ForgeWork.flipsDone(blank));
        int ticks = ForgeRules.markTicks(game.start, stage, work.done());
        int since = moves[0];
        if (since < 0 || since > ticks + ForgeRules.LATE + 1 || moves[1] < 0 || moves[2] < 0) {
            return 0f;
        }
        game.claimed += since;
        float temp = ForgeMetalLogic.readStackTemperature(blank, player.level().getGameTime(), anvil.coolPerTick());
        int over = ForgeWork.effectiveOverheatTemp(blank, ForgeMetalLogic.profileFor(blank));
        int grade = ForgeRules.blow(game.start, stage, work.done(), since, moves[1], moves[2], temp > over).grade();
        return Math.min(grade, inTime(player, game) ? 3 : 1) / 3f;
    }

    /** A mark let pass is worth nothing; at the end of the tempering the blows it took are summed up. */
    private static float passed(ServerPlayer player, Game game, ItemStack blank) {
        ForgeWork.Work work = ForgeWork.isBlank(blank) ? ForgeWork.read(blank) : null;
        if (work == null) {
            return 0f;
        }
        if (ForgeWork.temperingStagesFor(blank) <= 0 || work.done() < ForgeWork.marksOf(blank)) {
            int stage = ForgeRules.stage(game.start, ForgeWork.flipsDone(blank));
            game.claimed += ForgeRules.markTicks(game.start, stage, work.done());
            return 0f;
        }
        ForgeRules.Temper temper = temper(game);
        game.claimed += temper.length();
        return inTime(player, game) ? temper.grade() / 3f : 0f;
    }

    private static int seal(ServerPlayer player, Game game, int[] moves) {
        if (moves.length < 2 || game.sealNanos == 0) {
            return 0;
        }
        int until = moves[1];
        if (until < 0 || until > Play.MAX_TICKS || !Play.fits(until, game.sealNanos)) {
            doubt(player, "the Seal of Legend");
            return 0;
        }
        return moves[0] == ForgeRules.SEAL_SPARKS ? ForgeRules.judge(new ForgeRules.Sparks(game.start), moves, 2, until)
            : ForgeRules.judge(ForgeRules.seal(game.start), moves, 2, until);
    }

    private static float seat(ServerPlayer player, ItemStack work, int[] moves) {
        CompoundTag loose = ForgeWork.isBare(work) ? ForgeWork.loose(work) : null;
        if (loose == null) {
            return 0f;
        }
        ForgeRules.Seat seat = ForgeRules.Seat.of(ForgeWork.tier(work),
            ProfessionEffects.level(player, ProfessionEffects.SMITHS_PRECISION));
        // the fitting remembers the world's tick it went on at; a tick of a server that lags lasts longer than 50 ms
        double tickMs = Math.max(50.0, player.server.getAverageTickTimeNanos() / 1_000_000.0);
        double passedMs = (player.level().getGameTime() - loose.getLong("at")) * tickMs;
        if (moves.length == seat.blows() * 2 && seat.length(moves) * 50.0 > passedMs + 2500.0) {
            doubt(player, "a fitting");
            return 0f;
        }
        return seat.judge(moves);
    }

    private static boolean inTime(ServerPlayer player, Game game) {
        if (Play.fits(game.claimed, game.sentNanos)) {
            return true;
        }
        doubt(player, "a forging");
        return false;
    }

    private static void doubt(ServerPlayer player, String what) {
        ModTemplate.LOGGER.warn("{} played {} on the anvil faster than it can be played", player.getScoreboardName(), what);
    }
}
