package com.example.mod_template.mining;

import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** In-game checks of the miner: vein levels, ore grades, the furnace, the pan, polishing, perks. */
public final class MiningSelfTest {

    private MiningSelfTest() {
    }

    public static String run(ServerLevel level, ServerPlayer player) {
        PlayerProfessions data = ProfessionService.get(player);
        for (Profession p : data.chosenProfessions()) {
            if (p != Profession.MINER) {
                data.abandon(p);
            }
        }
        data.choose(Profession.MINER);
        var mode = player.gameMode.getGameModeForPlayer();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.getInventory().clearContent();
        List<String> out = new ArrayList<>();
        boolean ok = true;

        data.setLevel(Profession.MINER, 5);
        boolean levels = Mining.level(RpgOreTier.GLACITE, false) == 10 && Mining.level(RpgOreTier.SUNBRASS, true) == 5
            && Mining.openingAt(10) == 1 && Mining.openingAt(5) == 1 && Mining.open(player, RpgOreTier.SUNBRASS, true)
            && !Mining.open(player, RpgOreTier.GLACITE, false);
        ok &= levels;
        out.add("levels " + levels);
        data.setLevel(Profession.MINER, 100);

        boolean grades = OreQuality.fromSplit(0, 4, 6) == OreQuality.PURE && OreQuality.fromSplit(1, 0, 6) == OreQuality.SELECT
            && OreQuality.fromSplit(3, 0, 6) == OreQuality.STANDARD && OreQuality.fromSplit(5, 0, 6) == OreQuality.FRACTURED;
        ItemStack raw = new ItemStack(ModItems.rawFor(RpgOreTier.SUNBRASS));
        OreQuality.write(raw, OreQuality.SELECT);
        ItemStack ingot = OreQuality.carry(raw, new ItemStack(ModItems.ingotFor(RpgOreTier.SUNBRASS)));
        boolean furnace = OreQuality.read(ingot) == OreQuality.SELECT;
        ok &= grades && furnace;
        out.add("grades " + grades + ", furnace keeps grade " + furnace);

        // «Серце Гори»: among ten veins split badly, exactly one gives a pure gem
        data.forceRank(Profession.MINER, "heart_of_mountain", 1);
        int pureGems = 0;
        Mining.begin(player);
        try {
            for (int i = 0; i < 10; i++) {
                var d = Mining.drops(4, 0, 5, 0, 6, level.random);
                pureGems += d.gem() == OreQuality.PURE && d.cores() >= 1 ? 1 : 0;
                ok &= d.ore() == OreQuality.FRACTURED;
            }
        } finally {
            Mining.end();
        }
        ok &= pureGems == 1;
        out.add("heart of mountain " + pureGems + "/10");

        // gold pan: a great wash of 8 gravel
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MiningContent.GOLD_PAN));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.GRAVEL, 20));
        GoldPan.wash(player, InteractionHand.OFF_HAND, 3);
        int found = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (!s.is(Items.GRAVEL) && !s.is(MiningContent.GOLD_PAN)) {
                found += s.getCount();
            }
        }
        boolean pan = player.getOffhandItem().getCount() == 12 && found > 0;
        ok &= pan;
        out.add("pan: gravel left " + player.getOffhandItem().getCount() + ", finds " + found + (pan ? " ok" : " FAIL"));
        player.getInventory().clearContent();

        // polishing: a perfect polish lifts an ordinary gem to select
        ItemStack gems = new ItemStack(ModItems.coreFor(RpgOreTier.SUNBRASS), 2);
        player.getInventory().setItem(0, gems);
        Polishing.finish(player, gems, 3);
        boolean polish = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            polish |= Polishing.polished(s) && OreQuality.read(s) == OreQuality.SELECT;
        }
        polish &= gems.getCount() == 1;
        ok &= polish;
        out.add("polish " + polish);
        player.getInventory().clearContent();

        // perks
        data.forceRank(Profession.MINER, "miners_sense", 5);
        data.forceRank(Profession.MINER, "eternal_veins", 2);
        data.forceRank(Profession.MINER, "diggers_luck", 1);
        data.forceRank(Profession.MINER, "dowsing_rod", 2);
        double radius = Mining.hitRadius(player, 4.0);
        int regrow;
        int fortune;
        Mining.begin(player);
        try {
            regrow = Mining.regrow(1000);
            fortune = Mining.fortune(2);
        } finally {
            Mining.end();
        }
        boolean perks = Math.abs(radius - 5.0) < 1e-6 && regrow == 600 && fortune == 3 && Seismoprobe.radius(player) == 96;
        ok &= perks;
        out.add("perks: hit radius " + radius + ", regrow " + regrow + ", fortune " + fortune + ", probe " + Seismoprobe.radius(player)
            + (perks ? " ok" : " FAIL"));

        player.setGameMode(mode);
        return String.join("; ", out) + (ok ? " (ok)" : " (FAIL)");
    }
}
