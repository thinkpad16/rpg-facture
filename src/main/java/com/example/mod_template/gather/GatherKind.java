package com.example.mod_template.gather;

import com.example.mod_template.bamboo.RpgBambooTier;
import com.example.mod_template.herb.RpgHerbTier;
import com.example.mod_template.lily.RpgLilyTier;
import com.example.mod_template.moss.RpgMossTier;
import com.example.mod_template.reed.RpgReedTier;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.resin.RpgResinTier;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.ledok.potions_ld.registry.ItemRegistry;
import net.ledok.potions_ld.vitality.RpgVitalityTier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShearsItem;
import org.jetbrains.annotations.Nullable;

/**
 * The gatherer's plants: each kind has its tool and, for each tier, the gatherer level it opens at (a new one every 5
 * levels; tier I of everything is open to every player).
 */
public enum GatherKind {
    HERB("herb", Tool.SHEARS, 0, 5, 35, 65),
    MOSS("moss", Tool.HOE, 0, 10, 40, 70),
    LILY("lily", Tool.SHEARS, 0, 15, 45, 75),
    REED("reed", Tool.HOE, 0, 20, 50, 80),
    RESIN("resin", Tool.AXE, 0, 25, 55, 85),
    BAMBOO("bamboo", Tool.SWORD, 0, 30, 60, 90),
    VITALITY("vitality", Tool.SHEARS, 0, 20, 45, 70, 95);

    /** The vanilla tool a plant is gathered with. */
    public enum Tool {
        SHEARS("shears"), HOE("hoe"), AXE("axe"), SWORD("sword");

        private final String id;

        Tool(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public boolean matches(ItemStack stack) {
            return switch (this) {
                case SHEARS -> stack.getItem() instanceof ShearsItem || stack.is(ConventionalItemTags.SHEAR_TOOLS);
                case HOE -> stack.is(ItemTags.HOES);
                case AXE -> stack.is(ItemTags.AXES);
                case SWORD -> stack.is(ItemTags.SWORDS);
            };
        }
    }

    private final String id;
    private final Tool tool;
    private final int[] levels;

    GatherKind(String id, Tool tool, int... levels) {
        this.id = id;
        this.tool = tool;
        this.levels = levels;
    }

    public String id() {
        return id;
    }

    public Tool tool() {
        return tool;
    }

    public int tiers() {
        return levels.length;
    }

    /** The gatherer level the tier opens at. */
    public int level(int tier) {
        return levels[Math.max(0, Math.min(levels.length - 1, tier))];
    }

    /** The tier IV (or V) plants grow by moon and starlight: «Нічний збір» doubles them at night. */
    public boolean nightPlant(int tier) {
        return tier >= 3;
    }

    /** The main harvest of a tier (what carries the quality). */
    @Nullable
    public Item drop(int tier) {
        return switch (this) {
            case HERB -> ModItems.herbFor(RpgHerbTier.values()[tier]);
            case MOSS -> ModItems.mossClumpFor(RpgMossTier.values()[tier]);
            case LILY -> ModItems.lilyDropFor(RpgLilyTier.values()[tier]);
            case REED -> ModItems.reedDropFor(RpgReedTier.values()[tier]);
            case RESIN -> ModItems.resinDropFor(RpgResinTier.values()[tier]);
            case BAMBOO -> ModItems.bambooStalkFor(RpgBambooTier.values()[tier]);
            case VITALITY -> ItemRegistry.herbFor(RpgVitalityTier.values()[tier]);
        };
    }

    /** The best quality level a plant of this tier (0-based) can give: I -> 1 (Standard), II -> 2 (Choice), III+ -> 3 (Pristine). */
    public static int ceiling(int tier) {
        return Math.max(1, Math.min(3, tier + 1));
    }

    /** The quality ceiling of a gathered item, derived from the item itself; -1 when it is not a gatherer's main drop. */
    public static int ceilingOf(ItemStack stack) {
        for (GatherKind kind : values()) {
            for (int t = 0; t < kind.tiers(); t++) {
                Item drop = kind.drop(t);
                if (drop != null && stack.is(drop)) {
                    return ceiling(t);
                }
            }
        }
        return -1;
    }

    /** The side harvest of a tier (essence, seed). */
    @Nullable
    public Item extra(int tier) {
        return switch (this) {
            case HERB -> ModItems.essenceFor(RpgHerbTier.values()[tier]);
            case MOSS -> ModItems.mossEssenceFor(RpgMossTier.values()[tier]);
            case LILY -> ModItems.lilyEssenceFor(RpgLilyTier.values()[tier]);
            case REED -> ModItems.reedEssenceFor(RpgReedTier.values()[tier]);
            case RESIN -> ModItems.resinEssenceFor(RpgResinTier.values()[tier]);
            case BAMBOO -> ModItems.bambooEssenceFor(RpgBambooTier.values()[tier]);
            case VITALITY -> ItemRegistry.seedFor(RpgVitalityTier.values()[tier]);
        };
    }

    /** The plant's block items (wild and eternal), for tooltips. */
    public List<Item> blocks(int tier) {
        List<Item> out = new ArrayList<>(2);
        switch (this) {
            case HERB -> {
                out.add(ModItems.herbBushFor(RpgHerbTier.values()[tier]));
                out.add(ModItems.regeneratingHerbBushFor(RpgHerbTier.values()[tier]));
            }
            case MOSS -> {
                out.add(ModItems.mossBlockFor(RpgMossTier.values()[tier]));
                out.add(ModItems.regeneratingMossBlockFor(RpgMossTier.values()[tier]));
            }
            case LILY -> {
                out.add(ModItems.lilyBlockFor(RpgLilyTier.values()[tier]));
                out.add(ModItems.regeneratingLilyBlockFor(RpgLilyTier.values()[tier]));
            }
            case REED -> {
                out.add(ModItems.reedBlockFor(RpgReedTier.values()[tier]));
                out.add(ModItems.regeneratingReedBlockFor(RpgReedTier.values()[tier]));
            }
            case RESIN -> {
                out.add(ModItems.resinBlockFor(RpgResinTier.values()[tier]));
                out.add(ModItems.regeneratingResinBlockFor(RpgResinTier.values()[tier]));
            }
            case BAMBOO -> {
                out.add(ModItems.bambooBlockFor(RpgBambooTier.values()[tier]));
                out.add(ModItems.regeneratingBambooBlockFor(RpgBambooTier.values()[tier]));
            }
            case VITALITY -> {
                out.add(ItemRegistry.bushFor(RpgVitalityTier.values()[tier]));
                out.add(ItemRegistry.regeneratingBushFor(RpgVitalityTier.values()[tier]));
            }
        }
        out.removeIf(i -> i == null);
        return out;
    }

    /** The herbarium's key of a species. */
    public String species(int tier) {
        return id + ":" + tier;
    }
}
