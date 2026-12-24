package com.example.mod_template.smith;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.jeweler.Jewel;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.ore.RpgOreTier;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.jetbrains.annotations.Nullable;

/**
 * The smith's perks live in what they forge: the blank is stamped with the maker's ranks («клеймо»), and the finished
 * piece is baked with them — stronger stats for the oaths and the master's mark, a tougher temper, a Damascus socket —
 * while the combat perks (keen edge, blood on steel, plate, spikes...) are read from the mark when the piece is used.
 */
public final class SmithPerks {

    public static final String MARK = "mod_template_mark";

    /** Perks carried by a forged piece. */
    private static final String[] CARRIED = {
        "tempering", "masters_mark", "grand_forgemaster", "blade_oath", "keen_edge", "blade_balance", "axes_and_hammers",
        "swords_and_spears", "poison_groove", "damascus_steel", "blood_on_steel", "legendary_blade", "shield_oath",
        "dense_weave", "fitting", "chainmail", "fireproof", "heavy_plate", "scale_armor", "spikes", "unbreakable"};

    private SmithPerks() {
    }

    public static int rank(@Nullable Player player, String perk) {
        if (!(player instanceof ServerPlayer sp) || ProfessionXp.isMachine(sp)) {
            return 0;
        }
        var data = ProfessionService.get(sp);
        return data.isChosen(Profession.BLACKSMITH) ? data.get(Profession.BLACKSMITH).rank(perk) : 0;
    }

    private static CompoundTag markOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? new CompoundTag() : data.copyTag().getCompound(MARK);
    }

    /** The rank of a perk the piece was made with. */
    public static int mark(ItemStack stack, String perk) {
        return markOf(stack).getInt(perk);
    }

    /** How fast an armour blank scorches past its overheat line: «Вогнетривкість» −15/30%, «Клятва Щита» −10% (added). */
    public static float scorchFactor(ItemStack blank) {
        CompoundTag mark = markOf(blank);
        if (!mark.getString("kind").equals("armor")) {
            return 1f;
        }
        return scorchFactor(mark.getInt("fireproof"), mark.getInt("shield_oath"));
    }

    public static float scorchFactor(int fireproof, int shieldOath) {
        return 1f - 0.15f * fireproof - (shieldOath > 0 ? 0.10f : 0f);
    }

    /** «Важкі лати»: chance (in 100) that forging armour leaves one metal ingot over. */
    public static int savedIngotPercent(int heavyPlate) {
        return 15 * heavyPlate;
    }

    /** «Ковальські міхи»: how much stronger this smith's pump heats the hearth. */
    public static float bellowsBoost(Player player) {
        return 1f + 0.20f * rank(player, "forge_bellows");
    }

    /** «Тверда рука»: a poor blow is less poor. */
    static float steadied(float accuracy, int steadyHand) {
        return accuracy + (1 - accuracy) * 0.06f * steadyHand;
    }

    /** The share of a piece's durability one field repair restores: 30%, «Майстер гнізд» makes it a quarter better. */
    public static float fieldRepairShare(int spikes) {
        return spikes > 0 ? 0.375f : 0.30f;
    }

    /** Stamps a fresh blank with its maker's ranks and the piece's kind and metal. */
    public static void stamp(ItemStack blank, ServerPlayer smith, ForgingRecipe recipe) {
        CompoundTag mark = new CompoundTag();
        for (String perk : CARRIED) {
            int r = rank(smith, perk);
            if (r > 0) {
                mark.putInt(perk, r);
            }
        }
        mark.putString("kind", recipe.kind());
        mark.putBoolean("rare_metal", recipe.metal() == ModItems.ingotFor(RpgOreTier.ASTRALITE)
            || recipe.metal() == ModItems.ingotFor(RpgOreTier.DRACONITE)
            || recipe.alloy() == ModItems.ingotFor(RpgOreTier.ASTRALITE) || recipe.alloy() == ModItems.ingotFor(RpgOreTier.DRACONITE));
        CustomData.update(DataComponents.CUSTOM_DATA, blank, t -> t.put(MARK, mark));
    }

    private static boolean is(ItemStack piece, String word) {
        return BuiltInRegistries.ITEM.getKey(piece.getItem()).getPath().contains(word);
    }

    /**
     * Bakes the marked perks into a finished piece (once): copies the mark from the blade it came from, then raises its
     * stats. {@code legend} is whether the piece won its Seal of Legend.
     */
    public static void bake(ItemStack from, ItemStack piece, boolean quenched, boolean legend, RandomSource random) {
        CompoundTag mark = markOf(from);
        if (mark.isEmpty() || mark.getBoolean("baked")) {
            return;
        }
        mark.putBoolean("baked", true);
        CustomData.update(DataComponents.CUSTOM_DATA, piece, t -> t.put(MARK, mark));
        String kind = mark.getString("kind");
        boolean weapon = kind.equals("weapon");
        boolean armorPiece = kind.equals("armor");
        boolean rareMetal = mark.getBoolean("rare_metal");
        boolean grand = mark.getInt("grand_forgemaster") > 0;
        if (weapon || armorPiece) {
            // 1 open socket by default; rare chance (2% base up to 10% max with perks/★★★★) for 2 open sockets on first craft
            int spikesBonus = armorPiece && mark.getInt("spikes") > 0 ? 4 : 0;
            int doublePct = Math.min(10, 2 + mark.getInt("masters_mark") * 2 + (grand ? 2 : 0) + (legend ? 2 : 0) + spikesBonus);
            int targetSockets = (Jewel.stars(piece) >= 3 && random.nextInt(100) < doublePct) ? 2 : 1;
            Jewel.setSockets(piece, targetSockets);
        }
        // Owner A1 + A3: Armor keeps quality (stars), sockets, base defense, RPG stats, enchants & gems,
        // plus Armorer craft/utility durability bonuses (no Blacksmith combat/armor stat buffs).
        if (armorPiece) {
            int temper = mark.getInt("tempering");
            float armorDurBonus = (quenched && temper > 0 ? 0.10f * temper : 0f)
                + (mark.getInt("shield_oath") > 0 ? 0.15f : 0f)
                + 0.10f * mark.getInt("dense_weave")
                + 0.10f * mark.getInt("heavy_plate")
                + (rareMetal && grand ? 0.15f : 0f);
            if (armorDurBonus > 0f && piece.has(DataComponents.MAX_DAMAGE)) {
                int max = piece.getOrDefault(DataComponents.MAX_DAMAGE, 0);
                piece.set(DataComponents.MAX_DAMAGE, Math.round(max * (1 + armorDurBonus)));
            }
            if (mark.getInt("fitting") > 0) {
                dropSlowness(piece);
            }
            return;
        }
        double all = 1 + 0.04 * mark.getInt("masters_mark") + (rareMetal && grand ? 0.08 : 0);
        double damage = all;
        double armor = all;
        double speed = 0;
        if (weapon) {
            damage += mark.getInt("blade_oath") > 0 ? 0.04 : 0;
            damage += mark.getInt("axes_and_hammers") > 0
                && (is(piece, "axe") || is(piece, "hammer") || is(piece, "mace") || is(piece, "halberd")
                    || is(piece, "flail") || is(piece, "club") || is(piece, "maul") || is(piece, "morningstar")
                    || is(piece, "cleaver")) ? 0.08 : 0;
            damage += legend && mark.getInt("legendary_blade") > 0 ? 0.10 : 0;
            speed += 0.04 * mark.getInt("blade_balance");
            speed += mark.getInt("swords_and_spears") > 0
                && (is(piece, "sword") || is(piece, "spear") || is(piece, "glaive") || is(piece, "claymore")
                    || is(piece, "rapier") || is(piece, "katana") || is(piece, "dagger") || is(piece, "sickle")
                    || is(piece, "scythe") || is(piece, "cutlass") || is(piece, "sabre") || is(piece, "scimitar")
                    || is(piece, "blade") || is(piece, "lance") || is(piece, "pike") || is(piece, "trident")
                    || is(piece, "sai") || is(piece, "chakram")) ? 0.08 : 0;
            int damascus = mark.getInt("damascus_steel");
            int damascusChance = damascus >= 2 ? 25 : damascus == 1 ? 12 : 0;
            if (damascusChance > 0 && random.nextInt(100) < damascusChance) {
                // no second socket here (Jewel.socketCap is the one rule): the pattern only marks the piece, so that a jeweler
                // may fit the second socket at ★★★ without «Друге гніздо»
                CustomData.update(DataComponents.CUSTOM_DATA, piece, t -> t.getCompound(MARK).putBoolean("damascus", true));
            }
        } else {
            armor += mark.getInt("shield_oath") > 0 ? 0.05 : 0;
        }
        rebuild(piece, damage, armor, speed);
        int temper = mark.getInt("tempering");
        float durBonus = (quenched && temper > 0 ? 0.10f * temper : 0f) + (rareMetal && grand ? 0.15f : 0f);
        if (durBonus > 0f && piece.has(DataComponents.MAX_DAMAGE)) {
            int max = piece.getOrDefault(DataComponents.MAX_DAMAGE, 0);
            piece.set(DataComponents.MAX_DAMAGE, Math.round(max * (1 + durBonus)));
        }
    }

    /** A piece's modifiers: its own, or its item's defaults (vanilla armour keeps them on the item, not the stack). */
    public static ItemAttributeModifiers modifiers(ItemStack stack) {
        ItemAttributeModifiers own = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        return own.modifiers().isEmpty() ? stack.getItem().getDefaultAttributeModifiers() : own;
    }

    /** «Припасування»: armour that would slow its wearer does not; everything else on the piece stays as it was. */
    private static void dropSlowness(ItemStack piece) {
        ItemAttributeModifiers mods = modifiers(piece);
        List<ItemAttributeModifiers.Entry> kept = mods.modifiers().stream()
            .filter(e -> !(e.attribute().is(Attributes.MOVEMENT_SPEED) && e.modifier().amount() < 0)).toList();
        if (kept.size() < mods.modifiers().size()) {
            piece.set(DataComponents.ATTRIBUTE_MODIFIERS, new ItemAttributeModifiers(kept, mods.showInTooltip()));
        }
    }

    /** Raises damage / armour / speed on the piece's own modifiers (weapons and shields; armour has no stat bonuses). */
    private static void rebuild(ItemStack piece, double damage, double armor, double speed) {
        ItemAttributeModifiers mods = modifiers(piece);
        if (mods.modifiers().isEmpty()) {
            return;
        }
        ItemAttributeModifiers.Builder b = ItemAttributeModifiers.builder();
        EquipmentSlotGroup group = mods.modifiers().get(0).slot();
        for (ItemAttributeModifiers.Entry e : mods.modifiers()) {
            AttributeModifier m = e.modifier();
            double k = 1;
            if (m.amount() > 0 && e.attribute().is(Attributes.ATTACK_DAMAGE)) {
                k = damage;
            } else if (m.amount() > 0 && (e.attribute().is(Attributes.ARMOR) || e.attribute().is(Attributes.ARMOR_TOUGHNESS))) {
                k = armor;
            } else if (m.amount() > 0 && !e.attribute().is(Attributes.ATTACK_SPEED) && !e.attribute().is(Attributes.MOVEMENT_SPEED)) {
                k = 1 + (Math.max(damage, armor) - 1) * 0.5;
            }
            b.add(e.attribute(), k == 1 ? m : new AttributeModifier(m.id(), m.amount() * k, m.operation()), e.slot());
        }
        String slotSuffix = "_" + group.getSerializedName();
        if (speed > 0) {
            b.add(Attributes.ATTACK_SPEED, new AttributeModifier(ModTemplate.id("smith_balance" + slotSuffix), speed,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE), group);
        }
        piece.set(DataComponents.ATTRIBUTE_MODIFIERS, b.build().withTooltip(mods.showInTooltip()));
    }
}
