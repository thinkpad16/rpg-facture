package com.example.mod_template.alchemy.formula;

import com.example.mod_template.alchemy.AlchemistData;
import com.example.mod_template.alchemy.ether.Ether;
import com.example.mod_template.profession.Deed;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * The atlas of elixirs: which catalysts an alchemist has already brewed on each ether, whatever the powder. It makes no
 * elixir stronger. An ether that is known better is easier to live with: its wisps no longer fear a run, then the lamp's
 * thread holds longer, and one known through and through gets a stone of its own in the plate on the master's table.
 */
public final class Atlas {

    /** The steps an ether is learned by; the last one takes every catalyst there is. */
    public static final int FEARLESS = 1;
    public static final int FIRM = 2;
    public static final int WHOLE = 3;
    /** What brewing something for the first time adds to the experience of the brew. */
    public static final float FRESH = 1.25f;

    private Atlas() {
    }

    /** What a catalyst brewed on an ether is noted as. */
    public static String pair(Ether ether, Catalyst catalyst) {
        return ether.id() + "/" + catalyst.id();
    }

    /** Notes what went into an elixir; true when some of it was new. */
    public static boolean note(Collection<String> atlas, Formula f) {
        boolean fresh = atlas.add(pair(f.ether(), f.first()));
        return (f.second() != null && atlas.add(pair(f.ether(), f.second()))) | fresh;
    }

    /** How many of these catalysts were brewed on the ether. */
    public static int count(Collection<String> atlas, Ether ether, List<Catalyst> of) {
        int n = 0;
        for (Catalyst c : of) {
            n += atlas.contains(pair(ether, c)) ? 1 : 0;
        }
        return n;
    }

    /** So many catalysts of {@code all} a step takes: a third, two thirds, all. */
    public static int need(int step, int all) {
        return (all * step + WHOLE - 1) / WHOLE;
    }

    /** How well an ether is known with {@code n} catalysts of {@code all}: 0 to {@link #WHOLE}. */
    public static int step(int n, int all) {
        int step = 0;
        while (all > 0 && step < WHOLE && n >= need(step + 1, all)) {
            step++;
        }
        return step;
    }

    /** How well this alchemist knows an ether. */
    public static int step(ServerPlayer p, Ether ether) {
        List<Catalyst> all = Catalyst.present();
        return step(count(AlchemistData.of(p).atlas(), ether, all), all.size());
    }

    /** The ethers known through and through, a bit for each. */
    public static int stones(ServerPlayer p) {
        int out = 0;
        for (Ether e : Ether.values()) {
            out |= step(p, e) == WHOLE ? 1 << e.ordinal() : 0;
        }
        return out;
    }

    /** An elixir has been brewed, and not spoilt: it is noted, a new step is told of. True when something in it was new. */
    public static boolean brewed(ServerPlayer p, Formula f) {
        int before = step(p, f.ether());
        if (!note(AlchemistData.of(p).atlas(), f)) {
            return false;
        }
        int now = step(p, f.ether());
        if (now > before) {
            p.sendSystemMessage(Component.translatable("message.mod_template.atlas.step." + now, f.ether().title()).withStyle(f.ether().style()));
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f, 0.7f + 0.2f * now);
            // as many as there are, not one more: a mod that brings a catalyst opens a page anew
            Deed.LEARNED.done(p, Integer.bitCount(stones(p)) - Deed.LEARNED.count(p));
        }
        return true;
    }

    /**
     * What to brew next to fill an ether's page: one catalyst that was not brewed on it yet, or two for one who can pair
     * them; those {@code atHand} come first, and every {@code turn} leafs on. Empty when this level has nothing new left.
     */
    public static List<Catalyst> advise(Collection<String> atlas, Ether ether, List<Catalyst> of, int level, Predicate<Catalyst> atHand, int turn) {
        List<Catalyst> fresh = new ArrayList<>();
        int here = 0;
        for (Catalyst c : of) {
            if (c.level() > level || atlas.contains(pair(ether, c))) {
                continue;
            }
            if (atHand.test(c)) {
                fresh.add(here++, c);
            } else {
                fresh.add(c);
            }
        }
        if (fresh.isEmpty()) {
            return List.of();
        }
        int n = fresh.size();
        if (level < Formula.PAIR_LEVEL || n == 1) {
            return List.of(fresh.get(turn % n));
        }
        int at = 2 * turn % n;
        return List.of(fresh.get(at), fresh.get((at + 1) % n));
    }

    /** What a step gives, for the book. */
    public static Component gift(int step) {
        return Component.translatable("screen.mod_template.atlas.gift." + step).withStyle(ChatFormatting.GOLD);
    }
}
