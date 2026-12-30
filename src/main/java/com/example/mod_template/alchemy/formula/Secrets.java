package com.example.mod_template.alchemy.formula;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.AlchemistData;
import com.example.mod_template.alchemy.PotionGrade;
import com.example.mod_template.alchemy.ether.Ether;
import com.example.mod_template.profession.Deed;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

/**
 * The secret formulas: each world hides its own, three to an ether, so no list from elsewhere helps. A name and an ether
 * are all that is known; a brewer picks one to look for, and every elixir of that ether and of two catalysts he brews
 * answers how much of it is right. What an elder wisp whispers narrows the search. The secret elixir is no stronger than
 * another: it has a spark, a small thing of its own. When all are found, the search goes on for nameless ones, for the
 * name of it.
 */
public final class Secrets extends SavedData {

    public static final int NAMED = 27;
    /** What of a secret can be whispered: where the first catalyst comes from, the second, and the powder. */
    public static final int HINTS = 3;
    /** So many last tries are kept. */
    public static final int TRIES = 12;
    private static final String FILE = ModTemplate.MOD_ID + "_secret_formulas";

    private final List<String> formulas = new ArrayList<>();
    private long seed;

    /** What a try told: how many catalysts were right, and whether the powder was. */
    public record Answer(int catalysts, boolean powder) {
        public boolean solved() {
            return catalysts == 2 && powder;
        }

        public String pack() {
            return catalysts + (powder ? "+" : "-");
        }
    }

    public static Secrets get(MinecraftServer server) {
        Secrets s = server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Secrets::new, Secrets::load, null), FILE);
        if (s.seed == 0) {
            s.seed = server.overworld().getSeed() ^ 0x5EC12E7F0A11AL | 1;
            s.setDirty();
        }
        return s;
    }

    private static Secrets load(CompoundTag tag, HolderLookup.Provider lookup) {
        Secrets s = new Secrets();
        s.seed = tag.getLong("seed");
        tag.getList("formulas", Tag.TAG_STRING).forEach(t -> s.formulas.add(t.getAsString()));
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putLong("seed", seed);
        ListTag list = new ListTag();
        formulas.forEach(f -> list.add(StringTag.valueOf(f)));
        tag.put("formulas", list);
        return tag;
    }

    /** The formula of the n-th secret; one that can no longer be brewed here (a mod went) is made anew. */
    @Nullable
    public Formula formula(int n) {
        if (n < 0 || n > 4096) {
            return null;
        }
        while (formulas.size() <= n) {
            formulas.add("");
        }
        ResourceLocation id = ResourceLocation.tryParse(formulas.get(n));
        Formula f = id == null || formulas.get(n).isEmpty() ? null : Formula.of(id);
        if (f == null) {
            List<Catalyst> here = Catalyst.present();
            f = roll(seed, n, here);
            for (int again = 1; f != null && again < 32 && formulas.contains(f.id().toString()); again++) {
                f = roll(seed + again * 7919L, n, here); // no two secrets are the same elixir
            }
            if (f != null) {
                formulas.set(n, f.id().toString());
                setDirty();
            }
        }
        return f;
    }

    /** The n-th secret of a world: its ether goes round, its catalysts get rarer from the first nine to the last. */
    @Nullable
    public static Formula roll(long seed, int n, List<Catalyst> here) {
        Random random = new Random(seed * 31 + n * 0x9E3779B97F4A7C15L);
        random.nextInt();
        int most = n < 9 ? 45 : n < 18 ? 65 : 100;
        List<Catalyst> from = here.stream().filter(c -> c.level() <= most).toList();
        if (from.size() < 2) {
            return null;
        }
        Catalyst a = from.get(random.nextInt(from.size()));
        Catalyst b = a;
        while (b == a) {
            b = from.get(random.nextInt(from.size()));
        }
        return new Formula(ether(n), Formula.POWDER_KINDS.get(random.nextInt(Formula.POWDER_KINDS.size())), a, b);
    }

    public static Ether ether(int n) {
        return Ether.of(n);
    }

    /** Its name; the nameless ones after the named have a number. */
    public static Component title(int n) {
        return n < NAMED ? Component.translatable("secret.mod_template." + n)
            : Component.translatable("secret.mod_template.nameless", n - NAMED + 1);
    }

    /** The level a secret of this number asks for at most: what may be in it. */
    public static int level(int n) {
        return Math.max(ether(n).level(), n < 9 ? 45 : n < 18 ? 65 : 85);
    }

    public static Answer compare(Formula secret, Formula tried) {
        int right = 0;
        for (Catalyst c : new Catalyst[]{tried.first(), tried.second()}) {
            right += c != null && (c == secret.first() || c == secret.second()) ? 1 : 0;
        }
        return new Answer(right, secret.powder() == tried.powder());
    }

    /** The secret this formula is, -1 when it is none. */
    public int find(Formula f) {
        if (f.second() != null) {
            for (int n = f.ether().ordinal(); n < Math.max(NAMED, formulas.size()); n += Ether.values().length) {
                if (f.equals(formula(n))) {
                    return n;
                }
            }
        }
        return -1;
    }

    /** A brew that hits upon a secret formula comes out as that elixir, whoever brews it. */
    public static ItemStack reveal(MinecraftServer server, ResourceLocation recipe, ItemStack made) {
        Formula f = Formula.of(recipe);
        int n = f == null ? -1 : get(server).find(f);
        if (n < 0) {
            return made;
        }
        ItemStack out = made.copy();
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, out,
            t -> t.putInt(ElixirItem.SECRET, n));
        ElixirItem.fill(out, f, PotionGrade.PLAIN.level(), 1f, 0);
        return out;
    }

    /** An elixir was brewed by hand: the search he is on answers. */
    public static void tried(ServerPlayer p, ResourceLocation recipe) {
        Formula f = Formula.of(recipe);
        if (f == null || f.second() == null) {
            return;
        }
        Secrets all = get(p.server);
        AlchemistData.Search search = AlchemistData.of(p).search();
        int hit = all.find(f);
        if (hit >= 0 && !search.solved().contains(hit)) {
            solve(p, search, hit, f);
            return;
        }
        int sought = search.sought();
        Formula secret = sought < 0 || search.solved().contains(sought) ? null : all.formula(sought);
        if (secret == null || secret.ether() != f.ether()) {
            return;
        }
        Answer a = compare(secret, f);
        search.tried(f.id() + "|" + a.pack());
        p.sendSystemMessage(Component.translatable("message.mod_template.secret.answer", title(sought), a.catalysts(),
            Component.translatable(a.powder() ? "message.mod_template.secret.powder_yes" : "message.mod_template.secret.powder_no"))
            .withStyle(a.catalysts() + (a.powder() ? 1 : 0) > 1 ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GRAY));
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.9f,
            0.7f + 0.3f * (a.catalysts() + (a.powder() ? 1 : 0)));
    }

    private static void solve(ServerPlayer p, AlchemistData.Search search, int n, Formula f) {
        search.solve(n);
        Deed.SECRETS.done(p, search.solved().size() - Deed.SECRETS.count(p));
        ProfessionXp.award(p, Profession.ALCHEMIST, 4 * com.example.mod_template.alchemy.Alchemy.brewXp(f.level(), 3));
        p.sendSystemMessage(Component.translatable("message.mod_template.secret.found", title(n), f.title()).withStyle(ChatFormatting.LIGHT_PURPLE));
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8f, 1.1f);
        p.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, p.getX(), p.getY(1), p.getZ(), 40, 0.5, 0.7, 0.5, 0.06);
        if (n >= NAMED) {
            search.next(n + 1); // the next nameless one comes up in its place
        }
    }

    /** The player takes up the search for this one. */
    public static void seek(ServerPlayer p, int n) {
        AlchemistData.Search search = AlchemistData.of(p).search();
        boolean there = n >= 0 && n < NAMED || n == search.nameless() && toSeek(search, 100) == n;
        if (there && !search.solved().contains(n) && com.example.mod_template.alchemy.Alchemy.practises(p)
            && level(n) <= com.example.mod_template.alchemy.Alchemy.level(p)) {
            search.seek(n);
        }
    }

    /** What the book shows of the secrets: the found with their formulas, the riddles heard, the search and its tries. Nothing else is told. */
    public static CompoundTag page(ServerPlayer p) {
        Secrets all = get(p.server);
        AlchemistData.Search search = AlchemistData.of(p).search();
        CompoundTag tag = new CompoundTag();
        CompoundTag found = new CompoundTag();
        CompoundTag hints = new CompoundTag();
        for (int n = 0; n < NAMED; n++) {
            Formula f = all.formula(n);
            if (f != null && search.solved().contains(n)) {
                found.putString(Integer.toString(n), f.id().toString());
            } else if (f != null && search.hints(n) != 0) {
                hints.put(Integer.toString(n), heard(f, search.hints(n)));
            }
        }
        Formula nameless = search.hints(search.nameless()) == 0 ? null : all.formula(search.nameless());
        if (nameless != null) {
            hints.put(Integer.toString(search.nameless()), heard(nameless, search.hints(search.nameless())));
        }
        ListTag tries = new ListTag();
        search.tries().forEach(t -> tries.add(StringTag.valueOf(t)));
        tag.put("found", found);
        tag.put("hints", hints);
        tag.put("tries", tries);
        tag.putInt("sought", search.sought());
        tag.putInt("nameless", search.nameless());
        return tag;
    }

    private static CompoundTag heard(Formula f, int mask) {
        CompoundTag out = new CompoundTag();
        for (int i = 0; i < HINTS; i++) {
            if ((mask & 1 << i) != 0) {
                out.putString(Integer.toString(i), hintKey(f, i));
            }
        }
        return out;
    }

    /** The first secret not yet found that this alchemist may look for: what a whisper is about when he looks for none. */
    public static int toSeek(AlchemistData.Search search, int level) {
        for (int n = 0; n < NAMED; n++) {
            if (!search.solved().contains(n) && level(n) <= level) {
                return n;
            }
        }
        return search.solved().stream().filter(n -> n < NAMED).count() >= NAMED ? search.nameless() : -1;
    }

    /** An elder wisp is spent: one thing about the secret he looks for, that he did not know. */
    public static void whisper(ServerPlayer p) {
        AlchemistData.Search search = AlchemistData.of(p).search();
        int n = search.sought() >= 0 && !search.solved().contains(search.sought()) ? search.sought()
            : toSeek(search, com.example.mod_template.alchemy.Alchemy.level(p));
        Formula f = n < 0 ? null : get(p.server).formula(n);
        if (f == null) {
            return;
        }
        int known = search.hints(n);
        for (int i = 0; i < HINTS; i++) {
            if ((known & 1 << i) == 0) {
                search.hint(n, i);
                p.sendSystemMessage(Component.translatable("message.mod_template.secret.whisper", title(n), hint(f, i)).withStyle(ChatFormatting.LIGHT_PURPLE));
                p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ALLAY_AMBIENT_WITH_ITEM, SoundSource.PLAYERS, 0.9f, 0.7f);
                return;
            }
        }
        p.sendSystemMessage(Component.translatable("message.mod_template.secret.no_more", title(n)).withStyle(ChatFormatting.GRAY));
    }

    /** A line of the riddle: the kin of a catalyst, or the powder itself. */
    public static Component hint(Formula f, int i) {
        return Component.translatable(hintKey(f, i));
    }

    private static String hintKey(Formula f, int i) {
        return i == 2 ? "riddle.mod_template.powder." + f.powder().id() : "riddle.mod_template.kin." + (i == 0 ? f.first() : f.second()).kin().id();
    }
}
