package com.example.mod_template.jeweler;

import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/** In-game checks of the jeweler: levels, cutting, cracks, setting into the crown, resonance, taking out, the crown. */
public final class JewelerSelfTest {

    private JewelerSelfTest() {
    }

    private static int count(ServerPlayer p, net.minecraft.world.item.Item item) {
        return p.getInventory().countItem(item);
    }

    private static ItemStack find(ServerPlayer p, net.minecraft.world.item.Item item) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (p.getInventory().getItem(i).is(item)) {
                return p.getInventory().getItem(i);
            }
        }
        return ItemStack.EMPTY;
    }

    private static double healthOn(ItemStack piece) {
        double v = 0;
        for (ItemAttributeModifiers.Entry e : piece.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).modifiers()) {
            if (e.attribute().equals(Attributes.MAX_HEALTH) && e.slot() == EquipmentSlotGroup.HEAD) {
                v += e.modifier().amount();
            }
        }
        return v;
    }

    public static String run(ServerLevel level, ServerPlayer player) {
        PlayerProfessions data = ProfessionService.get(player);
        for (Profession p : data.chosenProfessions()) {
            if (p != Profession.JEWELER) {
                data.abandon(p);
            }
        }
        data.choose(Profession.JEWELER);
        data.setLevel(Profession.JEWELER, 100);
        var mode = player.gameMode.getGameModeForPlayer();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.getInventory().clearContent();
        List<String> out = new ArrayList<>();
        boolean ok = true;

        boolean levels = JewelerWork.level(RpgOreTier.GLACITE) == 10 && JewelerWork.openingAt(10) == 1 + Jewelcraft.openingAt(10)
            && JewelerWork.openingAt(5) == 1 + Jewelcraft.openingAt(5)
            && JewelerWork.openingAt(15) == 2 + Jewelcraft.openingAt(15) && JewelerWork.openingAt(7) == 0;
        ok &= levels;
        out.add("levels " + levels);

        // cutting: a select core, a perfect game → one pure cut gem
        ItemStack raw = new ItemStack(ModItems.coreFor(RpgOreTier.SUNBRASS), 3);
        OreQuality.write(raw, OreQuality.SELECT);
        player.setItemInHand(InteractionHand.MAIN_HAND, raw);
        JewelerWork.finishCut(player, InteractionHand.MAIN_HAND, GemKind.of(RpgOreTier.SUNBRASS), Gems.Cut.FACETED, 3, false);
        ItemStack cut = find(player, JewelerContent.CUT_GEMS.get("sunbrass"));
        boolean cutting = cut.getCount() == 1 && OreQuality.read(cut) == OreQuality.PURE && raw.getCount() == 2;
        ok &= cutting;
        out.add("cut: " + cut.getCount() + " " + OreQuality.read(cut).id() + (cutting ? " ok" : " FAIL"));

        float plain = JewelerWork.crackChance(player, 0, Gems.Cut.FACETED, false);
        data.forceRank(Profession.JEWELER, "steady_loupe", 5);
        float loupe = JewelerWork.crackChance(player, 0, Gems.Cut.FACETED, true);
        float cab = JewelerWork.crackChance(player, 0, Gems.Cut.CABOCHON, false);
        boolean cracks = Math.abs(plain - 0.5f) < 1e-4 && Math.abs(loupe - 0.1875f) < 1e-4 && cab == 0f;
        ok &= cracks;
        out.add("cracks " + plain + "/" + loupe + "/" + cab + (cracks ? " ok" : " FAIL"));

        // setting the pure gem into the crown: 4 health ×1.1 for a perfect setting, two nuggets spent
        player.getInventory().clearContent();
        ItemStack gem = Gems.cutGem(RpgOreTier.SUNBRASS);
        gem.setCount(2);
        OreQuality.write(gem, OreQuality.PURE);
        player.setItemInHand(InteractionHand.MAIN_HAND, gem);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(JewelerContent.ROYAL_CROWN));
        player.getInventory().add(new ItemStack(Items.GOLD_NUGGET, 4));
        JewelerWork.finishSet(player, InteractionHand.MAIN_HAND, InteractionHand.OFF_HAND, GemKind.of(RpgOreTier.SUNBRASS), 3, false);
        ItemStack crown = player.getOffhandItem();
        double one = healthOn(crown);
        boolean setting = Jewel.gems(crown).size() == 1 && Math.abs(one - 4.4) < 1e-6 && count(player, Items.GOLD_NUGGET) == 2
            && gem.getCount() == 1;
        ok &= setting;
        out.add("set: health " + one + ", nuggets left " + count(player, Items.GOLD_NUGGET) + (setting ? " ok" : " FAIL"));

        // «Резонанс каменів» and «Регалії»: a second sunbrass gem, each 15% stronger
        data.forceRank(Profession.JEWELER, "gem_resonance", 1);
        data.forceRank(Profession.JEWELER, "royal_regalia", 1);
        JewelerWork.finishSet(player, InteractionHand.MAIN_HAND, InteractionHand.OFF_HAND, GemKind.of(RpgOreTier.SUNBRASS), 3, false);
        double two = healthOn(crown);
        boolean resonance = Jewel.gems(crown).size() == 2 && Math.abs(two - 4.4 * 2 * 1.15) < 1e-6 && Jewel.flag(crown, Jewel.REGALIA) > 0;
        ok &= resonance;
        out.add("resonance: health " + String.format(java.util.Locale.ROOT, "%.2f", two) + (resonance ? " ok" : " FAIL"));

        // «Перезакріпка» 2: the last gem comes out whole
        data.forceRank(Profession.JEWELER, "resetting", 2);
        JewelerWork.takeOut(player, crown);
        boolean takeOut = Jewel.gems(crown).size() == 1 && count(player, JewelerContent.CUT_GEMS.get("sunbrass")) >= 1;
        ok &= takeOut;
        out.add("take out " + takeOut);

        // «Коронний Ювелір»: a golden helmet becomes the crown
        player.getInventory().clearContent();
        data.forceRank(Profession.JEWELER, "crown_jeweler", 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_HELMET));
        JewelerWork.makeCrown(player, InteractionHand.MAIN_HAND, player.getMainHandItem());
        boolean made = player.getMainHandItem().getItem() instanceof RoyalCrownItem && Jewel.sockets(player.getMainHandItem()) == 5;
        ok &= made;
        out.add("crown " + made);
        player.getInventory().clearContent();

        // sockets: a pure socket from a gold ingot, fitted into an iron chestplate (it had none), a ruby set in it
        data.forceRank(Profession.JEWELER, "gem_resonance", 0);
        data.forceRank(Profession.JEWELER, "royal_regalia", 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLD_INGOT, 2));
        JewelerWork.madeSocket(player, InteractionHand.MAIN_HAND, 3);
        ItemStack socket = find(player, JewelerContent.GEM_SOCKET);
        OreQuality socketGrade = OreQuality.read(socket);
        ItemStack chest = new ItemStack(Items.IRON_CHESTPLATE);
        boolean before = Jewel.gear(chest) && Jewel.sockets(chest) == 0 && !Jewel.settable(chest);
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, socket);
        player.setItemInHand(InteractionHand.OFF_HAND, chest);
        JewelerWork.fitted(player, InteractionHand.MAIN_HAND, InteractionHand.OFF_HAND, 2);
        chest = player.getOffhandItem();
        boolean sockets = before && socketGrade == OreQuality.PURE && socket.isEmpty() && Jewel.sockets(chest) == 1
            && Jewel.socketGrades(chest).length == 1 && Jewel.settable(chest) && Jewel.maxSockets(chest) == 3;
        ok &= sockets;
        out.add("sockets " + Jewel.sockets(chest) + "/" + Jewel.maxSockets(chest) + (sockets ? " ok" : " FAIL"));

        GemKind ruby = GemKind.byId("ruby");
        ItemStack rubyGem = Gems.cutGem(ruby);
        OreQuality.write(rubyGem, OreQuality.PURE);
        player.setItemInHand(InteractionHand.MAIN_HAND, rubyGem);
        player.getInventory().add(new ItemStack(Items.GOLD_NUGGET, 2));
        JewelerWork.finishSet(player, InteractionHand.MAIN_HAND, InteractionHand.OFF_HAND, ruby, 3, false);
        double dmg = 0;
        for (var e : com.example.mod_template.smith.SmithPerks.modifiers(chest).modifiers()) {
            if (e.attribute().is(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) && e.modifier().id().getPath().startsWith("gem_")) {
                dmg += e.modifier().amount();
            }
        }
        // 5% (pure) × 1.1 (a perfect setting) × 1.25 (a pure socket)
        boolean rubyOk = Jewel.gems(chest).size() == 1 && Math.abs(dmg - 0.05 * 1.1 * 1.25) < 1e-3 && Jewel.full(chest);
        ok &= rubyOk;
        out.add("ruby in armour +" + String.format(java.util.Locale.ROOT, "%.4f", dmg) + (rubyOk ? " ok" : " FAIL"));

        // a spell gem gives both its schools, when Spell Power is there
        GemKind topaz = GemKind.byId("topaz");
        if (topaz.bonuses().get(0).holder().isPresent()) {
            ItemStack sword = new ItemStack(Items.IRON_SWORD);
            Jewel.addSocket(sword, OreQuality.STANDARD);
            ItemStack topazGem = Gems.cutGem(topaz);
            player.setItemInHand(InteractionHand.MAIN_HAND, topazGem);
            player.setItemInHand(InteractionHand.OFF_HAND, sword);
            player.getInventory().add(new ItemStack(Items.GOLD_NUGGET, 2));
            JewelerWork.finishSet(player, InteractionHand.MAIN_HAND, InteractionHand.OFF_HAND, topaz, 2, false);
            int schools = 0;
            for (var e : com.example.mod_template.smith.SmithPerks.modifiers(player.getOffhandItem()).modifiers()) {
                schools += e.modifier().id().getPath().startsWith("gem_") ? 1 : 0;
            }
            boolean spell = schools == 2;
            ok &= spell;
            out.add("topaz schools " + schools + (spell ? " ok" : " FAIL"));
        } else {
            out.add("topaz: no spell power");
        }
        boolean rawKinds = GemKind.raw(new ItemStack(ModItems.coreFor(RpgOreTier.GLACITE))) == GemKind.of(RpgOreTier.GLACITE);
        var jewelryRuby = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.parse("jewelry:ruby"));
        if (jewelryRuby.isPresent()) {
            rawKinds &= GemKind.raw(new ItemStack(jewelryRuby.get())) == ruby;
        }
        ok &= rawKinds;
        out.add("raw kinds " + rawKinds + (jewelryRuby.isPresent() ? " (jewelry)" : ""));
        player.getInventory().clearContent();

        // jewelcraft: a wizard's arcane staff from its materials and a pure gem, a perfect engraving
        com.example.mod_template.smith.ForgingRecipe staffRecipe = net.minecraft.core.registries.BuiltInRegistries.ITEM
            .getOptional(net.minecraft.resources.ResourceLocation.parse("wizards:staff_arcane"))
            .map(com.example.mod_template.smith.ForgingRecipes.JEWEL_SERVER::forResult).orElse(null);
        if (staffRecipe != null) {
            data.setLevel(Profession.JEWELER, 100);
            player.getInventory().clearContent();
            player.getInventory().add(new ItemStack(Items.GOLD_INGOT, 2));
            player.getInventory().add(new ItemStack(Items.AMETHYST_SHARD, 2));
            player.getInventory().add(new ItemStack(Items.ENDER_PEARL));
            player.getInventory().add(new ItemStack(Items.STICK));
            ItemStack focus = Gems.cutGem(GemKind.byId("topaz"));
            OreQuality.write(focus, OreQuality.PURE);
            player.getInventory().add(focus);
            // a slip first: the gold is spent, the gem is kept
            Jewelcraft.make(player, staffRecipe, 0);
            boolean slip = count(player, Items.GOLD_INGOT) == 1 && count(player, JewelerContent.CUT_GEMS.get("topaz")) == 1
                && count(player, staffRecipe.result()) == 0;
            player.getInventory().add(new ItemStack(Items.AMETHYST_SHARD, 2));
            player.getInventory().add(new ItemStack(Items.ENDER_PEARL));
            player.getInventory().add(new ItemStack(Items.STICK));
            Jewelcraft.make(player, staffRecipe, 3);
            ItemStack staff = find(player, staffRecipe.result());
            int stars = staff.isEmpty() ? 0 : staff.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag().getInt(Jewel.JEWELCRAFT);
            double plainArc = arcane(new ItemStack(staffRecipe.result()), false);
            double madeArc = arcane(staff, false);
            boolean focusSet = Jewel.gems(staff).size() == 1 && Jewel.gems(staff).get(0).kind() == GemKind.byId("topaz");
            boolean craftGone = level.getServer().getRecipeManager().getRecipes().stream()
                .noneMatch(h -> h.value().getType() == net.minecraft.world.item.crafting.RecipeType.CRAFTING
                    && h.value().getResultItem(level.registryAccess()).is(staffRecipe.result()));
            boolean jc = slip && !staff.isEmpty() && stars >= 3 && madeArc > plainArc && focusSet && craftGone && count(player, Items.GOLD_INGOT) == 0;
            ok &= jc;
            out.add("jewelcraft: slip " + slip + ", staff ★" + stars + " arcane " + String.format(java.util.Locale.ROOT, "%.2f>%.2f", madeArc, plainArc)
                + ", focus " + focusSet + ", old recipe gone " + craftGone + (jc ? " ok" : " FAIL"));
            player.getInventory().clearContent();
        } else {
            out.add("jewelcraft: no wizards");
        }

        player.setGameMode(mode);
        return String.join("; ", out) + (ok ? " (ok)" : " (FAIL)");
    }

    /** The staff's own arcane spell power (gems left out). */
    private static double arcane(ItemStack stack, boolean gems) {
        double v = 0;
        for (var e : com.example.mod_template.smith.SmithPerks.modifiers(stack).modifiers()) {
            if (e.attribute().unwrapKey().map(k -> k.location().toString().equals("spell_power:arcane")).orElse(false)
                && (gems || !e.modifier().id().getPath().startsWith("gem_"))) {
                v += e.modifier().amount();
            }
        }
        return v;
    }
}
