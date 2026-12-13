package com.example.mod_template.unlock;

import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import java.util.Map;
import java.util.function.ToIntFunction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * What a profession opens on the way up: the cook opens dishes, the farmer opens crops to plant.
 *
 * <p>Every dish and every crop has a level ({@link #STEPS}, a new step every five levels). Level 0 is open to every
 * player, profession or not — the simplest bread and the field crops. A dish above the player's cook level cannot be
 * cooked at all (the recipe is hidden from them and the station does not start), a crop above the farmer level cannot
 * be planted. Eating, gathering and trading are never limited. Creative mode has no limits.
 *
 * <p>The levels are worked out on the server from the pack's own food buffs ({@link UnlockBuilder}) and sent to every
 * client ({@link UnlockService}); a datapack can set any of them by hand ({@link UnlockOverrides}).
 */
public final class Unlocks {

    /** The levels at which something opens: 0 is for everyone, then the first level of the profession, then every 5. */
    public static final int[] STEPS = {0, 1, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55, 60, 65, 70, 75, 80, 85, 90, 95};

    /** One side's picture of the levels: the server's (worked out) or the client's (received). */
    public static final class Table {
        /** Dish item → cook level. Items not here are no dish: anyone can make them. */
        public volatile Map<ResourceLocation, Integer> dishes = Map.of();
        /** Item that plants a crop (seed, sapling, berry, the crop's own block item) → farmer level. */
        public volatile Map<ResourceLocation, Integer> plants = Map.of();
        /** Weapon or armour piece forged on the anvil → blacksmith level. */
        public volatile Map<ResourceLocation, Integer> forged = Map.of();
        /** One item standing for each crop (its harvest, or its seed) → farmer level: what the chart shows. */
        public volatile Map<ResourceLocation, Integer> crops = Map.of();

        /** Crop block → farmer level (the server's own: the stars of a harvest depend on it). */
        public volatile Map<net.minecraft.world.level.block.Block, Integer> cropBlocks = Map.of();

        /** Farmer level of a crop; -1 when the table does not know it (not worked out yet). */
        public int cropLevel(net.minecraft.world.level.block.Block block) {
            return cropBlocks.getOrDefault(block, -1);
        }

        public int dishLevel(Item item) {
            return dishes.getOrDefault(BuiltInRegistries.ITEM.getKey(item), 0);
        }

        public int forgeLevel(Item item) {
            return forged.getOrDefault(BuiltInRegistries.ITEM.getKey(item), 0);
        }

        public int plantLevel(Item item) {
            return plants.getOrDefault(BuiltInRegistries.ITEM.getKey(item), 0);
        }

        /** How many dishes (cook) or crops (farmer) open exactly at this level. */
        public int openingAt(Profession profession, int level) {
            if (profession == Profession.GATHERER) {
                return com.example.mod_template.gather.Gathering.openingAt(level);
            }
            if (profession == Profession.JEWELER) {
                return com.example.mod_template.jeweler.JewelerWork.openingAt(level);
            }
            if (profession == Profession.MINER) {
                return com.example.mod_template.mining.Mining.openingAt(level);
            }
            if (profession == Profession.ALCHEMIST) {
                return com.example.mod_template.alchemy.Alchemy.openingAt(level);
            }
            Map<ResourceLocation, Integer> map = profession == Profession.COOK ? dishes
                : profession == Profession.FARMER ? crops : profession == Profession.BLACKSMITH ? forged : Map.of();
            int n = 0;
            for (int l : map.values()) {
                n += l == level ? 1 : 0;
            }
            return n;
        }
    }

    public static final Table SERVER = new Table();
    public static final Table CLIENT = new Table();

    /** Set by the client: the local player's level in a profession (0 when not taken up). */
    @Nullable
    public static volatile ToIntFunction<Profession> clientLevel;

    private Unlocks() {
    }

    public static Table table(Player player) {
        return player.level().isClientSide() ? CLIENT : SERVER;
    }

    /** The player's level in a profession for unlocks: 0 when they have not taken it up; fake players have none. */
    public static int level(Player player, Profession profession) {
        if (player.level().isClientSide()) {
            ToIntFunction<Profession> f = clientLevel;
            return f == null ? 0 : Math.max(0, f.applyAsInt(profession));
        }
        if (!(player instanceof ServerPlayer sp) || player instanceof net.fabricmc.fabric.api.entity.FakePlayer) {
            return 0;
        }
        var data = ProfessionService.get(sp);
        return data.isChosen(profession) ? data.level(profession) : 0;
    }

    /** Level used to judge a player: creative mode opens everything. */
    public static int effectiveLevel(@Nullable Player player, Profession profession) {
        if (player == null) {
            return 0;
        }
        if (player.getAbilities().instabuild) {
            return Integer.MAX_VALUE;
        }
        return level(player, profession);
    }

    public static boolean canCook(@Nullable Player player, ItemStack result) {
        if (result.isEmpty()) {
            return true;
        }
        Table t = player == null ? SERVER : table(player);
        return t.dishLevel(result.getItem()) <= effectiveLevel(player, Profession.COOK);
    }

    /** For a station that cooks by itself: judged by the cook level stored when its last user opened it. */
    public static boolean stationCanCook(int handLevel, ItemStack result) {
        return result.isEmpty() || SERVER.dishLevel(result.getItem()) <= handLevel;
    }

    public static boolean canForge(@Nullable Player player, Item item) {
        Table t = player == null ? SERVER : table(player);
        return t.forgeLevel(item) <= effectiveLevel(player, Profession.BLACKSMITH);
    }

    public static boolean canPlant(@Nullable Player player, Item item) {
        Table t = player == null ? SERVER : table(player);
        return t.plantLevel(item) <= effectiveLevel(player, Profession.FARMER);
    }

    /** The step a level belongs to: the highest step not above it. */
    public static int stepOf(int level) {
        int s = 0;
        for (int step : STEPS) {
            if (step <= level) {
                s = step;
            }
        }
        return s;
    }
}
