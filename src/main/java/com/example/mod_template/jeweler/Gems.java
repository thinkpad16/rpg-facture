package com.example.mod_template.jeweler;

import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.registry.ModItems;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

/**
 * What a cut gem gives when set: each ore its own strength (health, armour, speed, attack speed, damage), by its four
 * grades, raised by the cut (brilliant), a star cut, and the lapidary's oath.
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

    public record Bonus(Holder<Attribute> attribute, AttributeModifier.Operation operation, double[] byGrade) {
    }

    private Gems() {
    }

    public static Bonus bonus(RpgOreTier tier) {
        return switch (tier) {
            case SUNBRASS -> new Bonus(Attributes.MAX_HEALTH, AttributeModifier.Operation.ADD_VALUE, new double[]{1, 2, 3, 4});
            case GLACITE -> new Bonus(Attributes.ARMOR, AttributeModifier.Operation.ADD_VALUE, new double[]{0.5, 1, 1.5, 2});
            case VERDANTITE -> new Bonus(Attributes.MOVEMENT_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
                new double[]{0.02, 0.03, 0.04, 0.06});
            case ASTRALITE -> new Bonus(Attributes.ATTACK_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
                new double[]{0.03, 0.05, 0.07, 0.10});
            case DRACONITE -> new Bonus(Attributes.ATTACK_DAMAGE, AttributeModifier.Operation.ADD_VALUE, new double[]{0.5, 1, 1.5, 2});
        };
    }

    @Nullable
    public static RpgOreTier rawTier(ItemStack stack) {
        for (RpgOreTier t : RpgOreTier.values()) {
            if (stack.is(ModItems.coreFor(t))) {
                return t;
            }
        }
        return null;
    }

    @Nullable
    public static RpgOreTier cutTier(ItemStack stack) {
        return stack.getItem() instanceof CutGemItem g ? g.tier() : null;
    }

    public static ItemStack cutGem(RpgOreTier tier) {
        return new ItemStack(JewelerContent.CUT_GEMS.get(tier));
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
        RpgOreTier tier = cutTier(gem);
        if (tier == null) {
            return 0;
        }
        double[] by = bonus(tier).byGrade();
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
