package com.example.mod_template.profession;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.StatFormatter;
import net.minecraft.stats.Stats;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.Nullable;

/**
 * What a master has done with their own hands. Each is an ordinary custom statistic of the game
 * ({@code mod_template:<id>}), so the statistics screen, quests and scoreboards read it as any other; the achievements
 * hang on the same numbers ({@link MasterTriggers#DEED}). Counting is silent.
 */
public enum Deed implements StringRepresentable {
    GATHERED(Profession.GATHERER),
    HARVESTED(Profession.FARMER),
    TENDED(Profession.FARMER),
    MINED(Profession.MINER),
    CRYSTALS(Profession.MINER),
    PANNED(Profession.MINER),
    SMELTED(Profession.MINER),
    POLISHED(Profession.MINER),
    GEMS_CUT(Profession.JEWELER),
    JEWELS(Profession.JEWELER),
    SOCKETS(Profession.JEWELER),
    DISHES(Profession.COOK),
    FORGED(Profession.BLACKSMITH),
    BLUEPRINTS(Profession.BLACKSMITH),
    SHARPENED(Profession.BLACKSMITH),
    OILED(Profession.BLACKSMITH),
    TEMPERED(Profession.BLACKSMITH),
    GROUND(Profession.ALCHEMIST),
    DISTILLED(Profession.ALCHEMIST),
    TRANSMUTED(Profession.ALCHEMIST),
    RESEARCHED(Profession.ALCHEMIST),
    SEALED(Profession.ALCHEMIST),
    BLENDED(Profession.ALCHEMIST),
    GOLDEN(Profession.ALCHEMIST),
    BREWED(Profession.ALCHEMIST),
    ETHERS(Profession.ALCHEMIST),
    SPRINGS(Profession.ALCHEMIST),
    ELIXIRS(Profession.ALCHEMIST),
    LEARNED(Profession.ALCHEMIST),
    SECRETS(Profession.ALCHEMIST),
    PERFECT(null),
    LEGENDS(null),
    ORDERS(null),
    MASTERWORKS(null),
    STARS(null);

    public static final Codec<Deed> CODEC = StringRepresentable.fromEnum(Deed::values);

    @Nullable
    private final Profession profession;
    private final String id;
    private final ResourceLocation stat;

    Deed(@Nullable Profession profession) {
        this.profession = profession;
        this.id = name().toLowerCase(java.util.Locale.ROOT);
        this.stat = ModTemplate.id(id);
    }

    public static void init() {
        for (Deed deed : values()) {
            Registry.register(BuiltInRegistries.CUSTOM_STAT, deed.stat, deed.stat);
            Stats.CUSTOM.get(deed.stat, StatFormatter.DEFAULT);
        }
    }

    /** The profession's own deeds, then those every master shares. */
    public static List<Deed> of(Profession profession) {
        return Stream.concat(Stream.of(values()).filter(d -> d.profession == profession),
            Stream.of(values()).filter(d -> d.profession == null)).toList();
    }

    public ResourceLocation stat() {
        return stat;
    }

    public String translationKey() {
        return "stat." + ModTemplate.MOD_ID + "." + id;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    public void done(@Nullable ServerPlayer player) {
        done(player, 1);
    }

    public void done(@Nullable ServerPlayer player, int times) {
        if (player == null || times <= 0 || ProfessionXp.isMachine(player)) {
            return;
        }
        player.awardStat(stat, times);
        MasterTriggers.DEED.trigger(player, this, count(player));
        com.example.mod_template.quest.QuestService.deed(player, this, times);
    }

    public int count(ServerPlayer player) {
        return player.getStats().getValue(Stats.CUSTOM.get(stat));
    }

    /** Never less than what an older record already knows (from before the counters). */
    void atLeast(ServerPlayer player, int known) {
        int missing = known - count(player);
        if (missing > 0) {
            player.awardStat(stat, missing);
        }
    }
}
