package com.example.mod_template.jeweler;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.mining.Mining;
import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.TalentProbe;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** In-game: every jeweler's talent without and with it. */
public final class JewelerTalentTest {

    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private JewelerTalentTest() {
    }

    private static ItemStack core(OreQuality quality) {
        ItemStack core = new ItemStack(ModItems.coreFor(RpgOreTier.SUNBRASS), 8);
        OreQuality.write(core, quality);
        return core;
    }

    private static ItemStack cutOne(ServerPlayer p, GemCatalog.Cut cut, Gems.Cut manner, int grade) {
        p.getInventory().clearContent();
        p.setItemInHand(HAND, core(OreQuality.PURE));
        JewelerWork.finishCut(p, HAND, cut, 3, manner, grade, false, false);
        for (ItemStack s : p.getInventory().items) {
            if (GemLink.entryOf(s) != null) {
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack made(ServerPlayer p, ForgingRecipe recipe, int grade) {
        p.getInventory().clearContent();
        Jewelcraft.make(p, recipe, grade);
        for (ItemStack s : p.getInventory().items) {
            if (s.is(recipe.result())) {
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    private static double averageStars(ServerPlayer p, ForgingRecipe recipe, int n) {
        double sum = 0;
        for (int i = 0; i < n; i++) {
            sum += CropQuality.readFromStack(made(p, recipe, 1)).level();
        }
        return sum / n;
    }

    private static float[] cutGame(ServerPlayer p, BlockPos table, GemCatalog.Cut cut, ItemStack held) {
        CraftGame.forget(p);
        p.setItemInHand(HAND, held);
        JewelerWork.pickCut(p, table, HAND, cut.id(), p.isShiftKeyDown());
        return CraftGame.running(p, table);
    }

    public static String run(ServerLevel level, ServerPlayer p, ServerPlayer friend) {
        if (!GemLink.on() || GemLink.available(level, "sunbrass").isEmpty()) {
            return "skipped, no Jewelry (ok)";
        }
        TalentProbe t = new TalentProbe(p, Profession.JEWELER);
        GemCatalog.Cut cut = GemLink.available(level, "sunbrass").get(0);
        BlockPos at = p.blockPosition().offset(2, 1, 0);

        t.part("cracks", () -> {
            float none = JewelerWork.crackChance(p, 0, Gems.Cut.FACETED, false);
            t.rank("steady_loupe", 5);
            t.is("steady_loupe", JewelerWork.crackChance(p, 0, Gems.Cut.FACETED, false) / none, 0.75, 1e-4);
            t.rank("steady_loupe", 0);
            t.rank("flawless_eye", 2);
            t.is("flawless_eye", JewelerWork.crackChance(p, 0, Gems.Cut.FACETED, false) / none, 0.5, 1e-4);
            t.rank("flawless_eye", 0);
        });
        t.part("cutting game", () -> {
            var was = level.getBlockState(at);
            level.setBlock(at, ModBlocks.JEWELER_TABLE.defaultBlockState(), Block.UPDATE_ALL);
            t.data().setLevel(Profession.JEWELER, 35); // no ease of the level itself
            float[] plain = cutGame(p, at, cut, core(OreQuality.PURE));
            t.rank("fine_files", 3);
            t.is("fine_files", cutGame(p, at, cut, core(OreQuality.PURE))[1] - plain[1], 0.3, 1e-4);
            t.rank("fine_files", 0);
            t.rank("lapidary_oath", 1);
            t.is("lapidary_oath", cutGame(p, at, cut, core(OreQuality.PURE))[1] - plain[1], 0.1, 1e-4);
            t.rank("lapidary_oath", 0);
            t.rank("facet_master", 3);
            t.is("facet_master", cutGame(p, at, cut, core(OreQuality.PURE))[0] - plain[0], 3, 0);
            t.rank("facet_master", 0);
            t.data().setLevel(Profession.JEWELER, 100);
            p.setShiftKeyDown(true);
            float[] shift = cutGame(p, at, cut, core(OreQuality.PURE));
            t.rank("brilliant_cut", 1);
            float[] brilliant = cutGame(p, at, cut, core(OreQuality.PURE));
            t.ok("brilliant_cut", "longer and harder, legend " + JewelerWork.legendaryChance(p, Gems.Cut.BRILLIANT) + "%",
                brilliant[0] == shift[0] + 2 && brilliant[1] < shift[1] - 0.09f
                    && JewelerWork.legendaryChance(p, Gems.Cut.BRILLIANT) == JewelerWork.legendaryChance(p, Gems.Cut.FACETED) + 3);
            t.rank("brilliant_cut", 0);
            p.setShiftKeyDown(false);
            boolean closed = cutGame(p, at, cut, GemLink.cutGem(level, cut, 2, false)) == null;
            t.rank("gem_resonance", 1);
            t.ok("gem_resonance", "recut only with it", closed && cutGame(p, at, cut, GemLink.cutGem(level, cut, 2, false)) != null);
            t.rank("gem_resonance", 0);
            ForgingRecipe any = ForgingRecipes.JEWEL_SERVER.all().iterator().next();
            t.data().setLevel(Profession.JEWELER, 100);
            p.setGameMode(GameType.CREATIVE);
            t.data().setLevel(Profession.JEWELER, 100);
            CraftGame.forget(p);
            Jewelcraft.pick(p, at, any.id().toString());
            float before = CraftGame.running(p, at)[1];
            t.rank("artificer_oath", 1);
            CraftGame.forget(p);
            Jewelcraft.pick(p, at, any.id().toString());
            t.is("artificer_oath", CraftGame.running(p, at)[1] - before, 0.1, 1e-4);
            t.rank("artificer_oath", 0);
            p.setGameMode(GameType.SURVIVAL);
            CraftGame.forget(p);
            level.setBlock(at, was, Block.UPDATE_ALL);
        });
        t.part("cut stones", () -> {
            t.chance("polishing_paste", 2, 0, 30, 500, () -> GemLink.entryOf(cutOne(p, cut, Gems.Cut.CABOCHON, 0)).grade() == 3);
            t.chance("facet_master", 3, 0, 60, 500, () -> GemLink.entryOf(cutOne(p, cut, Gems.Cut.CABOCHON, 0)).grade() == 3);
            t.chance("large_stones", 2, 0, 20, 500, () -> cutOne(p, cut, Gems.Cut.CABOCHON, 2).getCount() == 2);
            t.chance("star_cut", 2, 4, 10, 1500, () -> GemLink.entryOf(cutOne(p, cut, Gems.Cut.CABOCHON, 3)).legendary());
            t.rank("heart_of_stone", 1);
            JewelerData.of(p).heartWeek = -1;
            boolean first = GemLink.entryOf(cutOne(p, cut, Gems.Cut.FACETED, 3)).legendary();
            int more = 0;
            for (int i = 0; i < 100; i++) {
                more += GemLink.entryOf(cutOne(p, cut, Gems.Cut.FACETED, 3)).legendary() ? 1 : 0;
            }
            t.ok("heart_of_stone", "first legendary " + first + ", then " + more + "/100, no cracks",
                first && more < 20 && JewelerWork.crackChance(p, 0, Gems.Cut.FACETED, false) == 0);
            t.rank("heart_of_stone", 0);
        });
        t.part("sockets", () -> {
            t.chance("gold_leaf", 3, 0, 30, 500, () -> {
                p.getInventory().clearContent();
                p.setItemInHand(HAND, new ItemStack(Items.GOLD_INGOT, 2));
                JewelerWork.madeSocket(p, HAND, 2, false);
                return p.getItemInHand(HAND).getCount() == 2;
            });
            t.chance("enchanted_settings", 1, 0, 100, 50, () -> {
                p.getInventory().clearContent();
                p.setItemInHand(HAND, new ItemStack(Items.GOLD_INGOT, 2));
                JewelerWork.madeSocket(p, HAND, 0, false);
                return p.getInventory().countItem(JewelerContent.GEM_SOCKET) == 1;
            });
            t.rank("appraiser", 2);
            t.is("appraiser", JewelerWork.xp(p, 100), 120, 0);
            t.rank("appraiser", 0);
            for (int r = 1; r <= 2; r++) {
                t.chance("resetting", r, 0, 50 * r, 300, () -> {
                    p.getInventory().clearContent();
                    ItemStack piece = new ItemStack(Items.IRON_SWORD);
                    Jewel.setSockets(piece, 1);
                    GemLink.insert(piece, GemLink.cutGem(level, cut, 1, false));
                    JewelerWork.takeOut(p, piece);
                    return p.getInventory().items.stream().anyMatch(s -> GemLink.entryOf(s) != null);
                });
            }
            ItemStack sword = new ItemStack(Items.IRON_SWORD);
            CropQuality.writeToStack(sword, CropQuality.THREE_STARS);
            t.ok("recharge", "★★★ sword " + Jewel.maxSockets(sword, 0) + "→" + Jewel.maxSockets(sword, 1),
                Jewel.maxSockets(sword, 0) == 1 && Jewel.maxSockets(sword, 1) == 2);
        });
        t.part("jewelcraft", () -> {
            ForgingRecipe ring = null;
            ForgingRecipe staff = null;
            for (ForgingRecipe r : ForgingRecipes.JEWEL_SERVER.all()) {
                boolean trinket = Jewel.trinket(new ItemStack(r.result()));
                ring = ring == null && trinket ? r : ring;
                staff = staff == null && !trinket ? r : staff;
            }
            p.setGameMode(GameType.CREATIVE); // no materials needed: the ceiling is a plain ★★
            ForgingRecipe jewel = ring;
            t.chance("crown_jeweler", 1, 0, 100, 40, () -> !made(p, jewel, 0).isEmpty());
            // the same ranks for the two kinds, each must leave the other kind alone
            double ringNone = averageStars(p, ring, 1500);
            double staffNone = averageStars(p, staff, 1500);
            t.rank("ward_charms", 2);
            double ringWard = averageStars(p, ring, 1500);
            double staffWard = averageStars(p, staff, 1500);
            t.rank("ward_charms", 0);
            t.rank("spell_threads", 2);
            double staffThreads = averageStars(p, staff, 1500);
            t.rank("spell_threads", 0);
            // a fifth of the pieces below the ceiling gain a star (every piece here is ★ or ★★)
            t.is("ward_charms", ringWard - ringNone, 0.2 * (2 - ringNone), 0.07);
            t.is("ward_charms", staffWard - staffNone, 0, 0.07);
            t.is("spell_threads", staffThreads - staffNone, 0.2 * (2 - staffNone), 0.07);

            t.rank("matched_set", 1);
            List<ItemStack> set = new ArrayList<>(List.of(made(p, ring, 2).copy(), made(p, ring, 2).copy()));
            boolean two = GemLedger.matchedSet(set);
            set.add(made(p, ring, 2).copy());
            t.ok("matched_set", "2 pieces " + two + ", 3 pieces " + GemLedger.matchedSet(set), !two && GemLedger.matchedSet(set));
            t.rank("royal_regalia", 1);
            t.ok("royal_regalia", "2 pieces are enough", GemLedger.matchedSet(List.of(made(p, ring, 2).copy(), made(p, ring, 2).copy())));
            t.rank("royal_regalia", 0);
            t.rank("matched_set", 0);
            int free = Jewel.bound(made(p, ring, 2));
            t.rank("soul_binding", 2);
            t.ok("soul_binding", "mark " + free + "→" + Jewel.bound(made(p, ring, 2)), free == 0 && Jewel.bound(made(p, ring, 2)) == 2);
            t.rank("soul_binding", 0);
            t.rank("grand_artificer", 1);
            JewelerData.of(p).artifactWeek = -1;
            ItemStack best = made(p, ring, 1).copy();
            int secondSockets = GemLink.sockets(made(p, ring, 1));
            t.ok("grand_artificer", CropQuality.readFromStack(best).level() + "★ " + GemLink.sockets(best) + " sockets, next "
                + secondSockets, CropQuality.readFromStack(best).level() == 2 && GemLink.sockets(best) == 2 && secondSockets == 1);
            t.rank("grand_artificer", 0);
            p.setGameMode(GameType.SURVIVAL);
        });
        t.part("stones in rock", () -> {
            BlockPos near = p.blockPosition().offset(6, 2, 0);
            BlockPos far = p.blockPosition().offset(22, 2, 0);
            level.setBlock(near, ModBlocks.oreNodeFor(RpgOreTier.SUNBRASS).defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(far, ModBlocks.oreNodeFor(RpgOreTier.SUNBRASS).defaultBlockState(), Block.UPDATE_CLIENTS);
            int[] seen = new int[3];
            for (int r = 0; r <= 2; r++) {
                t.rank("stone_whisper", r);
                seen[r] = JewelerContent.tick(p);
            }
            t.rank("stone_whisper", 0);
            level.setBlock(near, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(far, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            t.ok("stone_whisper", "veins shown " + seen[0] + "/" + seen[1] + "/" + seen[2], seen[0] == 0 && seen[1] >= 1 && seen[2] > seen[1]);
        });
        if (friend != null) {
            t.part("miners_friend", () -> {
                var other = TalentProbe.only(friend, Profession.MINER);
                Mining.begin(friend);
                try {
                    // three misses: ordinary gems; one grade better only by the jeweler standing near
                    t.chance("miners_friend", 1, 0, 10, 3000, () -> Mining.drops(1, 1, 3, 0, 6, friend.getRandom()).gem() == OreQuality.SELECT);
                    t.rank("miners_friend", 1);
                    friend.setPos(p.getX() + 20, p.getY(), p.getZ());
                    boolean away = JewelerWork.friendNear(friend);
                    friend.setPos(p.getX() + 1, p.getY(), p.getZ());
                    t.ok("miners_friend", "20 blocks away " + away, !away && JewelerWork.friendNear(friend));
                    t.rank("miners_friend", 0);
                } finally {
                    Mining.end();
                    other.setLevel(Profession.MINER, 1);
                }
            });
        }
        return t.report();
    }
}
