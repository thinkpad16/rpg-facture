package com.example.mod_template.smith;

import com.example.mod_template.jeweler.Gems;
import com.example.mod_template.jeweler.Jewel;
import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/** In-game checks of the smith's perks: the mark baked into pieces, the fight, sharpening, inlay, resmelting. */
public final class SmithPerksSelfTest {

    private SmithPerksSelfTest() {
    }

    private static ItemStack marked(String kind, Object... perks) {
        ItemStack from = new ItemStack(Items.STICK);
        CompoundTag mark = new CompoundTag();
        mark.putString("kind", kind);
        for (int i = 0; i < perks.length; i += 2) {
            mark.putInt((String) perks[i], (Integer) perks[i + 1]);
        }
        CustomData.update(DataComponents.CUSTOM_DATA, from, t -> t.put(SmithPerks.MARK, mark));
        return from;
    }

    private static double sum(ItemStack piece, Holder<Attribute> attribute) {
        double v = 0;
        for (ItemAttributeModifiers.Entry e : SmithPerks.modifiers(piece).modifiers()) {
            if (e.attribute().equals(attribute)) {
                v += e.modifier().amount();
            }
        }
        return v;
    }

    public static String run(ServerLevel level, ServerPlayer player) {
        PlayerProfessions data = ProfessionService.get(player);
        for (Profession p : data.chosenProfessions()) {
            if (p != Profession.BLACKSMITH) {
                data.abandon(p);
            }
        }
        data.choose(Profession.BLACKSMITH);
        data.setLevel(Profession.BLACKSMITH, 100);
        var mode = player.gameMode.getGameModeForPlayer();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.getInventory().clearContent();
        List<String> out = new ArrayList<>();
        boolean ok = true;
        var random = net.minecraft.util.RandomSource.create(1);

        // a sword with the oath (+4%), the master's mark 2 (+8%), balance 2 (+8% speed), tempering 2 (+20% durability)
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        double base = sum(sword, Attributes.ATTACK_DAMAGE);
        SmithPerks.bake(marked("weapon", "blade_oath", 1, "masters_mark", 2, "blade_balance", 2, "tempering", 2), sword, true, false, random);
        boolean weapon = Math.abs(sum(sword, Attributes.ATTACK_DAMAGE) - base * 1.12) < 1e-6
            && Math.abs(sum(sword, Attributes.ATTACK_SPEED) - (sum(new ItemStack(Items.IRON_SWORD), Attributes.ATTACK_SPEED) + 0.08)) < 1e-6
            && sword.getMaxDamage() == Math.round(250 * 1.2f);
        ok &= weapon;
        out.add("sword: damage " + String.format(java.util.Locale.ROOT, "%.2f", sum(sword, Attributes.ATTACK_DAMAGE)) + ", durability "
            + sword.getMaxDamage() + (weapon ? " ok" : " FAIL"));

        ItemStack chest = new ItemStack(Items.IRON_CHESTPLATE);
        ItemStack helm = new ItemStack(Items.IRON_HELMET);
        double armor0 = sum(chest, Attributes.ARMOR);
        SmithPerks.bake(marked("armor", "shield_oath", 1, "dense_weave", 2, "chainmail", 1), chest, false, false, random);
        SmithPerks.bake(marked("armor", "shield_oath", 1, "dense_weave", 2, "chainmail", 1), helm, false, false, random);
        // Verify unique per-slot AttributeModifier IDs so multi-piece armor stacks dense_weave & chainmail cleanly
        java.util.Set<net.minecraft.resources.ResourceLocation> weaveIds = new java.util.HashSet<>();
        for (ItemStack piece : new ItemStack[]{chest, helm}) {
            for (var e : SmithPerks.modifiers(piece).modifiers()) {
                if (e.modifier().id().getPath().startsWith("smith_weave")) {
                    weaveIds.add(e.modifier().id());
                }
            }
        }
        boolean armor = Math.abs(sum(chest, Attributes.ARMOR) - armor0 * 1.05) < 1e-6
            && Math.abs(sum(chest, Attributes.ARMOR_TOUGHNESS) - 2) < 1e-6
            && weaveIds.size() == 2;
        ok &= armor;
        out.add("chest: armor " + String.format(java.util.Locale.ROOT, "%.2f", sum(chest, Attributes.ARMOR)) + ", weaveIds " + weaveIds.size()
            + (armor ? " ok" : " FAIL"));

        // the fight: a sharpened edge (+8%), full heavy plate 2 (−12%), unbreakable
        Zombie zombie = EntityType.ZOMBIE.create(level);
        zombie.moveTo(player.getX() + 2, player.getY(), player.getZ());
        level.addFreshEntity(zombie);
        ItemStack blade = new ItemStack(Items.IRON_SWORD);
        player.setItemInHand(InteractionHand.MAIN_HAND, blade);
        SmithWorld.sharpened(player, InteractionHand.MAIN_HAND, 3);
        int hits = SmithCombat.sharpHits(blade);
        float hit = SmithCombat.hurt(zombie, player.damageSources().playerAttack(player), 10f);
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack a = new ItemStack(slot == EquipmentSlot.HEAD ? Items.IRON_HELMET : slot == EquipmentSlot.CHEST ? Items.IRON_CHESTPLATE
                : slot == EquipmentSlot.LEGS ? Items.IRON_LEGGINGS : Items.IRON_BOOTS);
            SmithPerks.bake(marked("armor", "heavy_plate", 2, "unbreakable", 1), a, false, false, random);
            zombie.setItemSlot(slot, a);
        }
        // A newly joined player can still have spawn protection. Use the armoured mob as target.
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        float taken = SmithCombat.hurt(zombie, player.damageSources().playerAttack(player), 10f);
        ItemStack worn = zombie.getItemBySlot(EquipmentSlot.FEET);
        worn.setDamageValue(worn.getMaxDamage() - 3);
        int spared = SmithCombat.spareBreak(worn, 10);
        zombie.discard();
        boolean fight = Math.abs(hit - 10.8f) < 1e-4 && Math.abs(taken - 8.8f) < 1e-4 && spared == 2 && SmithCombat.sharpHits(blade) == hits - 1
            && hits == 180;
        ok &= fight;
        out.add("fight: sharp " + hit + ", plate " + taken + ", unbreakable " + spared + (fight ? " ok" : " FAIL"));
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            player.setItemSlot(slot, ItemStack.EMPTY);
        }

        data.forceRank(Profession.BLACKSMITH, "armor_field_repair", 1);
        ItemStack ingot = new ItemStack(Items.IRON_INGOT);
        player.setItemInHand(InteractionHand.MAIN_HAND, ingot);
        SmithWorld.fieldRepair(player, player);
        boolean noWaste = ingot.getCount() == 1;
        ok &= noWaste;
        out.add("empty field repair preserves iron " + noWaste);

        // inlay: a cut gem set into a sword's socket (Jewelry's sockets; the bonus itself is Jewelry's and the ledger's)
        player.getInventory().clearContent();
        boolean inlay = true;
        if (com.example.mod_template.jeweler.GemLink.on()) {
            ItemStack socketed = new ItemStack(Items.IRON_SWORD);
            Jewel.setSockets(socketed, 1);
            var cuts = com.example.mod_template.jeweler.GemLink.available(level, "sunbrass");
            ItemStack gem = cuts.isEmpty() ? ItemStack.EMPTY
                : com.example.mod_template.jeweler.GemLink.cutGem(level, cuts.get(0), 3, false);
            inlay = !gem.isEmpty() && com.example.mod_template.jeweler.GemLink.insert(socketed, gem)
                && com.example.mod_template.jeweler.GemLink.gems(socketed).size() == 1
                && Math.abs(sum(socketed, Attributes.ATTACK_DAMAGE) - base) < 1e-6;
        }
        ok &= inlay;
        out.add("inlay " + inlay);

        // resmelting: a worn iron sword gives back one of its two ingots
        player.getInventory().clearContent();
        data.forceRank(Profession.BLACKSMITH, "resmelting", 1);
        ItemStack old = new ItemStack(Items.IRON_SWORD);
        old.setDamageValue(240);
        player.setItemInHand(InteractionHand.MAIN_HAND, old);
        SmithWorld.resmelt(player, InteractionHand.MAIN_HAND, old);
        boolean resmelt = player.getInventory().countItem(Items.IRON_INGOT) == 1 && player.getInventory().countItem(Items.IRON_SWORD) == 0;
        ok &= resmelt;
        out.add("resmelt " + resmelt + (resmelt ? "" : " (" + player.getInventory().items.stream().filter(s -> !s.isEmpty())
            .map(s -> s.getCount() + " " + s.getItem()).toList() + ", hand " + player.getMainHandItem() + ")"));
        player.getInventory().clearContent();

        player.setGameMode(mode);
        return String.join("; ", out) + (ok ? " (ok)" : " (FAIL)");
    }
}
