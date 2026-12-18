package com.example.mod_template.smith;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Persistent Blacksmith player state:
 * <ul>
 *   <li>Field armor repair hourly quota ({@code repairs});</li>
 *   <li>Dual Legendary (★★★★) chat broadcast preferences ({@code announceOwn} for the crafter, {@code receiveLegendChat} for listeners);</li>
 *   <li>Blueprint mastery ledger ({@code forgedRecipes}) &amp; recent-craft window ({@code recentRecipes}) for first-craft
 *       {@code ×2 XP} and variety incentives across weapons, shields, and armor.</li>
 * </ul>
 */
public final class SmithData {

    private static final int RECENT_WINDOW = 3;

    public static final Codec<SmithData> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.LONG.listOf().optionalFieldOf("repairs", List.of()).forGetter(d -> d.repairs),
        Codec.BOOL.optionalFieldOf("announce_own", true).forGetter(d -> d.announceOwn),
        Codec.BOOL.optionalFieldOf("receive_legend_chat", true).forGetter(d -> d.receiveLegendChat),
        ResourceLocation.CODEC.listOf().optionalFieldOf("forged_recipes", List.of()).forGetter(d -> List.copyOf(d.forgedRecipes)),
        ResourceLocation.CODEC.listOf().optionalFieldOf("recent_recipes", List.of()).forGetter(d -> List.copyOf(d.recentRecipes))
    ).apply(i, SmithData::new));

    public static final AttachmentType<SmithData> ATTACHMENT = AttachmentRegistry.create(
        ModTemplate.id("smith_data"), builder -> builder.persistent(CODEC).copyOnDeath().initializer(SmithData::new));

    public record MasteryResult(boolean firstTime, int recentMatches, int totalUnique) { }

    final List<Long> repairs;
    private boolean announceOwn;
    private boolean receiveLegendChat;
    private final Set<ResourceLocation> forgedRecipes;
    private final List<ResourceLocation> recentRecipes;

    public SmithData() {
        this(List.of(), true, true, List.of(), List.of());
    }

    private SmithData(List<Long> repairs, boolean announceOwn, boolean receiveLegendChat,
                      List<ResourceLocation> forgedRecipes, List<ResourceLocation> recentRecipes) {
        this.repairs = new ArrayList<>(repairs);
        this.announceOwn = announceOwn;
        this.receiveLegendChat = receiveLegendChat;
        this.forgedRecipes = new LinkedHashSet<>(forgedRecipes);
        this.recentRecipes = new ArrayList<>(recentRecipes);
        while (this.recentRecipes.size() > RECENT_WINDOW) {
            this.recentRecipes.remove(0);
        }
    }

    public static SmithData of(ServerPlayer player) {
        return player.getAttachedOrCreate(ATTACHMENT);
    }

    /** Takes one of {@code perHour} mends in the last hour of game time; false when they are spent. */
    boolean takeRepair(long now, int perHour) {
        repairs.removeIf(t -> now - t >= 72000L);
        if (repairs.size() >= perHour) {
            return false;
        }
        repairs.add(now);
        return true;
    }

    public boolean announceOwn() {
        return announceOwn;
    }

    public void setAnnounceOwn(boolean announceOwn) {
        this.announceOwn = announceOwn;
    }

    public boolean receiveLegendChat() {
        return receiveLegendChat;
    }

    public void setReceiveLegendChat(boolean receiveLegendChat) {
        this.receiveLegendChat = receiveLegendChat;
    }

    public int uniqueForgedCount() {
        return forgedRecipes.size();
    }

    public boolean hasForged(ResourceLocation recipeId) {
        return recipeId != null && forgedRecipes.contains(recipeId);
    }

    /**
     * Records a completed forged blueprint, returning whether it was forged for the first time ({@code ×2.0 XP}) and how
     * many times it appeared in the last {@value #RECENT_WINDOW} crafts (discouraging identical back-to-back spam).
     */
    public MasteryResult recordForgedRecipe(ResourceLocation recipeId) {
        if (recipeId == null) {
            return new MasteryResult(false, 0, forgedRecipes.size());
        }
        boolean firstTime = forgedRecipes.add(recipeId);
        int matches = 0;
        for (ResourceLocation prev : recentRecipes) {
            if (recipeId.equals(prev)) {
                matches++;
            }
        }
        recentRecipes.add(recipeId);
        while (recentRecipes.size() > RECENT_WINDOW) {
            recentRecipes.remove(0);
        }
        return new MasteryResult(firstTime, matches, forgedRecipes.size());
    }

    /**
     * XP multiplier rewarding forging diverse weapons, shields, and armor:
     * <ul>
     *   <li>First time mastering a blueprint: {@code ×2.0 XP};</li>
     *   <li>Different from the last 3 crafts: {@code ×1.0 XP};</li>
     *   <li>Repeated once recently: {@code ×0.75 XP};</li>
     *   <li>Spammed 2+ times in the last 3 crafts: {@code ×0.55 XP}.</li>
     * </ul>
     */
    public static float varietyMultiplier(boolean firstTime, int recentMatches) {
        if (firstTime) {
            return 2.0f;
        }
        if (recentMatches <= 0) {
            return 1.0f;
        }
        return recentMatches == 1 ? 0.75f : 0.55f;
    }
}
