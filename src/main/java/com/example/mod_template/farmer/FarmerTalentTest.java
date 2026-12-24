package com.example.mod_template.farmer;

import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.TalentProbe;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;

/** In-game: the farmer's talents the other farmer checks do not cover, without and with them. */
final class FarmerTalentTest {

    private FarmerTalentTest() {
    }

    private static double averageXp(ServerPlayer p, TalentProbe t, CropCatalog.CropInfo crop, int n) {
        double sum = 0;
        for (int i = 0; i < n; i++) {
            HarvestDiary.of(p).clear();
            t.data().setLevel(Profession.FARMER, 50);
            long before = t.data().get(Profession.FARMER).xp();
            FarmerRules.payForHarvest(p, crop, CropQuality.TWO_STARS, true, false, false);
            sum += t.data().get(Profession.FARMER).xp() - before;
        }
        return sum / n;
    }

    static String run(ServerLevel level, ServerPlayer p) {
        TalentProbe t = new TalentProbe(p, Profession.FARMER);
        t.part("harvest", () -> {
            var wheat = CropCatalog.identify(Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
            double usual = averageXp(p, t, wheat, 2000);
            t.rank("calloused_hands", 5);
            double more = averageXp(p, t, wheat, 2000);
            t.rank("calloused_hands", 0);
            t.is("calloused_hands", more / usual, 1.25, 0.03);
            t.data().setLevel(Profession.FARMER, 100);

            int n = 200_000;
            int[] three = new int[2];
            int[] four = new int[2];
            double[] mean = new double[2];
            for (int r = 0; r < 2; r++) {
                t.rank("star_harvest", 2 * r);
                var odds = FarmerRules.oddsOf(p);
                RandomSource random = RandomSource.create(42);
                for (int i = 0; i < n; i++) {
                    int s = FarmerRules.roll(random, 3, false, odds, 4).level();
                    three[r] += s == 3 ? 1 : 0;
                    four[r] += s == 4 ? 1 : 0;
                    mean[r] += (double) s / n;
                }
            }
            t.rank("star_harvest", 0);
            t.is("star_harvest", (double) three[1] / three[0], 1.1, 0.04);
            // ★★★★ keeps its own small odds, the talent must not touch them
            t.ok("star_harvest", String.format(java.util.Locale.ROOT, "mean ★ %.3f→%.3f, ★★★★ %d→%d", mean[0], mean[1], four[0], four[1]),
                mean[1] > mean[0] + 0.02 && Math.abs(four[1] - four[0]) < 5 * Math.sqrt(four[0] + 1) * 1.5);
        });
        t.part("herd", () -> {
            Cow a = new Cow(EntityType.COW, level);
            Cow b = new Cow(EntityType.COW, level);
            a.setPos(p.position());
            b.setPos(p.position());
            a.setAge(6000);
            RanchWork.bred(level, a, b, null, p);
            int usual = a.getAge();
            t.rank("shepherd_oath", 1);
            RanchWork.bred(level, a, b, null, p);
            t.ok("shepherd_oath", "rest " + usual + "→" + a.getAge() + "/" + b.getAge(), usual == 6000 && a.getAge() == 4200 && b.getAge() == 4200);
            t.rank("shepherd_oath", 0);
            t.chance("pure_blood", 2, 0, 20, 1500, () -> {
                Cow calf = new Cow(EntityType.COW, level);
                calf.setBaby(true);
                RanchWork.bred(level, a, b, calf, p);
                return Pedigree.of(calf) == Pedigree.PURE;
            });

            int[] meat = new int[2];
            for (int r = 0; r < 2; r++) {
                t.rank("butcher", 2 * r);
                RanchWork.begin(p, a, RanchWork.Kind.SLAUGHTER);
                ItemStack beef = new ItemStack(Items.BEEF);
                RanchWork.produced(beef);
                RanchWork.end();
                meat[r] = beef.getCount();
            }
            t.rank("butcher", 0);
            t.is("butcher", meat[1] - meat[0], 2, 0);
            t.chance("gentle_hand", 3, 0, 30, 800, () -> {
                Sheep sheep = new Sheep(EntityType.SHEEP, level);
                sheep.setPos(p.position());
                if (!RanchWork.begin(p, sheep, RanchWork.Kind.TEND)) {
                    throw new IllegalStateException("the sheep is not ready");
                }
                ItemStack wool = new ItemStack(Items.WHITE_WOOL, 2);
                RanchWork.produced(wool);
                RanchWork.end();
                return wool.getCount() == 4;
            });
        });
        return t.report();
    }
}
