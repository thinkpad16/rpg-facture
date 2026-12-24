package com.example.mod_template.jeweler;

import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/**
 * In-game checks of the jeweler on the Jewelry mod: the link, every catalog entry registered, the cutting ceilings
 * (plain ★★, graded core ★★★★), sockets, the ceilings of the ledger and the move of old gems into sockets.
 */
public final class JewelerSelfTest {

    private JewelerSelfTest() {
    }

    private static ItemStack findCut(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (GemLink.entryOf(s) != null) {
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    public static String run(ServerLevel level, ServerPlayer player) {
        List<String> out = new ArrayList<>();
        boolean ok = true;
        if (!GemLink.on()) {
            return "jeweler: Jewelry mod or its sockets are off (skipped) (ok)";
        }
        out.add("link on");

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

        // every catalog entry whose mod is here is in the registry (q1..q4 and legendary)
        int missing = 0;
        int checked = 0;
        for (GemCatalog.Cut c : GemCatalog.ALL) {
            String modId = c.attribute().substring(0, c.attribute().indexOf(':'));
            boolean here = modId.equals("minecraft") || FabricLoader.getInstance().isModLoaded(modId);
            if (!here || GemLink.attribute(c).isEmpty()) {
                continue;
            }
            for (int g = 0; g < 4; g++) {
                checked++;
                missing += GemLink.holder(level, c.entry(g)).isPresent() ? 0 : 1;
            }
            checked++;
            missing += GemLink.holder(level, c.legendaryEntry()).isPresent() ? 0 : 1;
        }
        boolean registry = missing == 0 && checked > 0;
        ok &= registry;
        out.add("registry " + checked + " checked, " + missing + " missing" + (registry ? " ok" : " FAIL"));

        // a plain raw ruby: ★★ at best, even on a perfect game
        var rubyItem = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("jewelry:ruby"));
        if (rubyItem.isPresent() && !GemLink.available(level, "ruby").isEmpty()) {
            ItemStack raw = new ItemStack(rubyItem.get(), 3);
            GemCatalog.Cut cut = GemLink.available(level, "ruby").get(0);
            boolean plain = !OreQuality.has(raw) && JewelerWork.capOf(raw) == OreQuality.STANDARD.level();
            player.setItemInHand(InteractionHand.MAIN_HAND, raw);
            JewelerWork.finishCut(player, InteractionHand.MAIN_HAND, cut, JewelerWork.capOf(raw), Gems.Cut.CABOCHON, 3, false, false);
            GemCatalog.Entry e = GemLink.entryOf(findCut(player));
            boolean cutOk = plain && e != null && e.grade() <= 1 && !e.legendary() && raw.getCount() == 2;
            ok &= cutOk;
            out.add("plain ruby cut: " + (e == null ? "none" : "★".repeat(e.grade() + 1)) + (cutOk ? " ok" : " FAIL"));
        } else {
            out.add("plain ruby: no jewelry ruby");
        }
        player.getInventory().clearContent();

        // a pure sunbrass core, a perfect game: ★★★★ (or its legendary)
        ItemStack core = new ItemStack(ModItems.coreFor(RpgOreTier.SUNBRASS), 2);
        OreQuality.write(core, OreQuality.PURE);
        GemCatalog.Cut sun = GemLink.available(level, "sunbrass").isEmpty() ? null : GemLink.available(level, "sunbrass").get(0);
        if (sun != null) {
            player.setItemInHand(InteractionHand.MAIN_HAND, core);
            boolean rawOk = JewelerWork.rawKind(core) == GemKind.of(RpgOreTier.SUNBRASS) && JewelerWork.capOf(core) == 3;
            JewelerWork.finishCut(player, InteractionHand.MAIN_HAND, sun, JewelerWork.capOf(core), Gems.Cut.CABOCHON, 3, false, false);
            GemCatalog.Entry e = GemLink.entryOf(findCut(player));
            boolean pure = rawOk && e != null && e.grade() == 3 && core.getCount() == 1;
            ok &= pure;
            out.add("pure sunbrass cut: " + (e == null ? "none" : "★".repeat(e.grade() + 1) + (e.legendary() ? " legendary" : "")) + (pure ? " ok" : " FAIL"));
        } else {
            out.add("sunbrass: no cuts");
        }

        // «Переогранка»: even a failed game keeps the stone's grade, and as nothing is spent nothing is paid
        if (sun != null) {
            player.getInventory().clearContent();
            player.setItemInHand(InteractionHand.MAIN_HAND, GemLink.cutGem(level, sun, 2, false));
            data.setLevel(Profession.JEWELER, 90);
            long xp = data.get(Profession.JEWELER).xp();
            JewelerWork.finishCut(player, InteractionHand.MAIN_HAND, sun, 2, Gems.Cut.CABOCHON, 0, false, true);
            GemCatalog.Entry e = GemLink.entryOf(findCut(player));
            boolean recut = e != null && e.grade() == 2 && data.get(Profession.JEWELER).xp() == xp;
            data.setLevel(Profession.JEWELER, 100);
            ok &= recut;
            out.add("recut: grade kept " + (e == null ? "none" : e.grade()) + ", xp " + (data.get(Profession.JEWELER).xp() - xp)
                + (recut ? " ok" : " FAIL"));
        }

        // a cut gem goes into a piece with sockets, one into each, no third
        ItemStack piece = new ItemStack(Items.IRON_SWORD);
        Jewel.setSockets(piece, 2);
        ItemStack a = sun == null ? ItemStack.EMPTY : GemLink.cutGem(level, sun, 2, false);
        boolean insert = !a.isEmpty() && GemLink.sockets(piece) == 2 && GemLink.insert(piece, a) && GemLink.insert(piece, a.copy())
            && !GemLink.insert(piece, a.copy()) && GemLink.gems(piece).size() == 2 && GemLink.filled(piece) == 2;
        ItemStack back = GemLink.takeLast(piece);
        insert &= GemLink.entryOf(back) != null && GemLink.gems(piece).size() == 1;
        ok &= insert;
        out.add("sockets " + insert);
        player.getInventory().clearContent();

        // the ledger's ceiling: six bold rubies ★★★★ give 0.15 of damage, 0.08 is allowed
        GemCatalog.Cut bold = GemCatalog.byId("bold_ruby");
        ResourceLocation dmg = ResourceLocation.parse(bold.attribute());
        double six = 6 * bold.value(3);
        double cap = GemLedger.cap(dmg, false);
        boolean ledger = Math.abs(six - 0.15) < 1e-6 && Math.abs(cap - 0.08) < 1e-9 && six > cap
            && GemLedger.cap(dmg, true) > cap && GemLedger.totals(player).isEmpty();
        ok &= ledger;
        out.add("ledger " + String.format(java.util.Locale.ROOT, "%.3f>%.3f", six, cap) + (ledger ? " ok" : " FAIL"));

        // an old ring's gems move into sockets
        ItemStack old = new ItemStack(Items.IRON_SWORD);
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        CompoundTag g = new CompoundTag();
        g.putString("kind", "sunbrass");
        g.putInt("q", 2);
        list.add(g);
        tag.put(Jewel.GEMS, list);
        tag.putInt(Jewel.SOCKETS, 1);
        old.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        boolean moved = Jewel.convertLegacy(level, old) && GemLink.sockets(old) >= 1 && GemLink.gems(old).size() == 1
            && !Jewel.has(old, Jewel.GEMS) && !Jewel.convertLegacy(level, old);
        ok &= moved;
        out.add("legacy " + moved);

        player.getInventory().clearContent();
        player.setGameMode(mode);
        return String.join("; ", out) + (ok ? " (ok)" : " (FAIL)");
    }
}
