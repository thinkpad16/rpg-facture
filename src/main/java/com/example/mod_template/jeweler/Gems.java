package com.example.mod_template.jeweler;

import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.ore.RpgOreTier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

/**
 * What a cut gem gives when set (see {@link GemKind}: by its four grades), raised by the cut (brilliant), a star cut, and
 * the lapidary's oath.
 */
public final class Gems {

    public static final String CUT = "mod_template_cut";
    public static final String STAR = "mod_template_star";
    public static final String LAPIDARY = "mod_template_lapidary";

    /** The cuts: plain faceted, brilliant (one grade stronger, a harder game), cabochon (never cracks, an easier game). */
    public enum Cut {
        FACETED, BRILLIANT, CABOCHON;

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private Gems() {
    }

    /** The kind of an uncut stone (an ore's core or a Jewelry gem), or null. */
    @Nullable
    public static GemKind rawKind(ItemStack stack) {
        return GemKind.raw(stack);
    }

    /** The kind of a cut gem, or null. */
    @Nullable
    public static GemKind cutKind(ItemStack stack) {
        return stack.getItem() instanceof CutGemItem g ? g.kind() : null;
    }

    /** The ore a raw core comes from (null for anything else, Jewelry gems too). */
    @Nullable
    public static RpgOreTier rawTier(ItemStack stack) {
        GemKind k = rawKind(stack);
        return k == null ? null : k.tier();
    }

    @Nullable
    public static RpgOreTier cutTier(ItemStack stack) {
        GemKind k = cutKind(stack);
        return k == null ? null : k.tier();
    }

    public static ItemStack cutGem(GemKind kind) {
        return new ItemStack(JewelerContent.CUT_GEMS.get(kind.id()));
    }

    public static ItemStack cutGem(RpgOreTier tier) {
        return cutGem(GemKind.of(tier));
    }

    private static CompoundTag tag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? new CompoundTag() : data.copyTag();
    }

    public static Cut cut(ItemStack stack) {
        String id = tag(stack).getString(CUT);
        for (Cut c : Cut.values()) {
            if (c.id().equals(id)) {
                return c;
            }
        }
        return Cut.FACETED;
    }

    public static boolean star(ItemStack stack) {
        return tag(stack).getBoolean(STAR);
    }

    public static boolean lapidary(ItemStack stack) {
        return tag(stack).getBoolean(LAPIDARY);
    }

    public static void mark(ItemStack stack, Cut cut, boolean star, boolean lapidary) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> {
            if (cut != Cut.FACETED) {
                t.putString(CUT, cut.id());
            }
            if (star) {
                t.putBoolean(STAR, true);
            }
            if (lapidary) {
                t.putBoolean(LAPIDARY, true);
            }
        });
    }

    /** The strength of a cut gem by itself (before what the setting adds). */
    public static double strength(ItemStack gem) {
        GemKind kind = cutKind(gem);
        if (kind == null) {
            return 0;
        }
        double[] by = kind.bonuses().get(0).byGrade();
        int q = OreQuality.read(gem).level();
        double v = by[q];
        if (cut(gem) == Cut.BRILLIANT) {
            v = q < 3 ? by[q + 1] : by[3] * 1.25;
        }
        if (star(gem)) {
            v *= 1.5;
        }
        if (lapidary(gem)) {
            v *= 1.1;
        }
        return v;
    }
}
