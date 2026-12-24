package com.example.mod_template.gather;

import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.herb.RpgHerbTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.TalentProbe;
import com.example.mod_template.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** In-game: the gatherer's talents without and with them (the client's «Зоркий погляд» is only read). */
public final class GatherTalentTest {

    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    private GatherTalentTest() {
    }

    /** A finished harvest of n of a plant; how many came. */
    private static int harvest(ServerPlayer p, GatherKind kind, int tier, BlockPos pos, int n) {
        p.getInventory().clearContent();
        p.setItemInHand(MAIN, new ItemStack(switch (kind.tool()) {
            case SHEARS -> Items.SHEARS;
            case HOE -> Items.IRON_HOE;
            case AXE -> Items.IRON_AXE;
            case SWORD -> Items.IRON_SWORD;
        }));
        if (!Gathering.begin(p, kind, tier, pos)) {
            throw new IllegalStateException("harvest refused");
        }
        Gathering.harvested(p, 0);
        int got = Gathering.drop(new ItemStack(kind.drop(tier), n)).getCount();
        Gathering.end();
        return got;
    }

    public static String run(ServerLevel level, ServerPlayer p, ServerPlayer friend) {
        TalentProbe t = new TalentProbe(p, Profession.GATHERER);
        BlockPos at = p.blockPosition().offset(2, 1, 2);
        var server = level.getServer();
        t.part("harvest", () -> {
            int usual = harvest(p, GatherKind.BAMBOO, 0, at, 4);
            t.rank("wide_swing", 2);
            t.is("wide_swing", harvest(p, GatherKind.BAMBOO, 0, at, 4) - usual, 2, 0);
            t.is("wide_swing", harvest(p, GatherKind.REED, 0, at, 4) - usual, 2, 0);
            t.rank("wide_swing", 0);

            t.rank("sap_of_life", 1);
            p.setItemInHand(MAIN, new ItemStack(Items.SHEARS));
            Gathering.begin(p, GatherKind.HERB, 0, at);
            t.is("sap_of_life", Gathering.regrow(1000), 850, 0);
            Gathering.end();
            t.rank("sap_of_life", 0);

            Gathering.INSTINCT.remove(p.getUUID());
            harvest(p, GatherKind.HERB, 0, at, 1);
            boolean none = !Gathering.INSTINCT.containsKey(p.getUUID());
            t.rank("wild_instinct", 1);
            harvest(p, GatherKind.HERB, 0, at, 1);
            Long until = Gathering.INSTINCT.remove(p.getUUID());
            t.ok("wild_instinct", "marks for " + (until == null ? 0 : until - level.getGameTime()) + " ticks",
                none && until != null && until - level.getGameTime() == 100);
            t.rank("wild_instinct", 0);

            // a miss on a plant left unfinished must not spoil the clean harvest of the next one
            t.rank("hunters_path", 1);
            Gathering.EASED.remove(p.getUUID());
            p.setItemInHand(MAIN, new ItemStack(Items.SHEARS));
            Gathering.begin(p, GatherKind.HERB, 0, at.above(3));
            Gathering.forgive();
            Gathering.end();
            harvest(p, GatherKind.HERB, 0, at, 1);
            boolean clean = Gathering.EASED.contains(p.getUUID());
            harvest(p, GatherKind.HERB, 0, at.above(3), 1);
            boolean missed = Gathering.EASED.contains(p.getUUID());
            harvest(p, GatherKind.HERB, 0, at, 1);
            p.setItemInHand(MAIN, new ItemStack(Items.SHEARS));
            Gathering.begin(p, GatherKind.HERB, 0, at);
            double eased = TalentProbe.percent(3000, Gathering::forgive);
            Gathering.end();
            t.rank("hunters_path", 0);
            t.ok("hunters_path", "after a clean one " + clean + ", after a missed one " + missed + ", forgives "
                + Math.round(eased) + "%", clean && !missed && Math.abs(eased - 10) < 2.8);
            Gathering.EASED.remove(p.getUUID());

            int[] i = {0};
            t.chance("lord_of_thickets", 1, 0, 25, 1500, () -> {
                p.setItemInHand(MAIN, new ItemStack(Items.SHEARS));
                Gathering.begin(p, GatherKind.HERB, 0, at.offset(0, 10 + i[0]++, 0));
                boolean forgiven = Gathering.forgive() && Gathering.forgive() && Gathering.forgive();
                Gathering.end();
                return forgiven;
            });
            t.chance("lord_of_thickets", 1, 0, 2.5, 4000, () -> harvest(p, GatherKind.HERB, 0, at.offset(1, 10 + i[0]++, 0), 4) == 6);
        });
        t.part("around the gatherer", () -> {
            t.rank("satchel", 0);
            int rows = Satchel.rows(p);
            t.rank("satchel", 3);
            t.ok("satchel", "rows " + rows + "→" + Satchel.rows(p), rows == 1 && Satchel.rows(p) == 4);
            t.rank("satchel", 0);

            var speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
            p.hurtTime = 0;
            double[] v = new double[3];
            for (int k = 0; k < 3; k++) { // without, with shears, with an empty hand
                t.rank("beast_trail", k == 0 ? 0 : 2);
                p.setItemInHand(MAIN, k == 2 ? ItemStack.EMPTY : new ItemStack(Items.SHEARS));
                GatherWorld.everySecond(server);
                v[k] = speed.getValue();
            }
            t.rank("beast_trail", 0);
            t.ok("beast_trail", String.format(java.util.Locale.ROOT, "×%.3f, empty hand ×%.3f", v[1] / v[0], v[2] / v[0]),
                Math.abs(v[1] / v[0] - 1.1) < 0.005 && v[2] == v[0]);

            BlockPos plant = p.blockPosition().offset(30, 3, 0);
            var was = level.getBlockState(plant);
            level.setBlock(plant, ModBlocks.regeneratingHerbFor(RpgHerbTier.BROWNCAP).defaultBlockState(), Block.UPDATE_CLIENTS);
            var near = GatherWorld.nearestEternal(level, p.blockPosition(), 64);
            boolean outside = GatherWorld.nearestEternal(level, plant.offset(0, 100, 0), 20) == null;
            level.setBlock(plant, was, Block.UPDATE_CLIENTS);
            t.ok("land_lore", "an eternal plant within 64: " + (near != null) + ", none beyond the radius " + outside, near != null && outside);

            Wolf wolf = new Wolf(EntityType.WOLF, level);
            Zombie zombie = new Zombie(EntityType.ZOMBIE, level);
            for (var mob : new net.minecraft.world.entity.Mob[] {wolf, zombie}) {
                mob.setNoAi(true);
                mob.setPos(p.getX() + 2, p.getY(), p.getZ());
                level.addFreshEntity(mob);
                mob.setTarget(p);
            }
            GatherWorld.everySecond(server);
            boolean angry = wolf.getTarget() == p;
            t.rank("child_of_forest", 1);
            GatherWorld.everySecond(server);
            t.ok("child_of_forest", "wolf " + angry + "→" + (wolf.getTarget() == p) + ", zombie still " + (zombie.getTarget() == p),
                angry && wolf.getTarget() == null && zombie.getTarget() == p);
            wolf.discard();
            zombie.discard();
            double child = TalentProbe.percent(4000, () -> GatherWorld.groveBonus(level, p.blockPosition().offset(10, 0, 0)) == 1);
            t.rank("child_of_forest", 0);
            t.is("child_of_forest", child, 20, 3.2);
            t.rank("grove_keeper", 2);
            GatherWorld.everySecond(server);
            double grove = TalentProbe.percent(4000, () -> GatherWorld.groveBonus(level, p.blockPosition().offset(10, 0, 0)) == 1);
            double beyond = TalentProbe.percent(200, () -> GatherWorld.groveBonus(level, p.blockPosition().offset(20, 0, 0)) == 1);
            t.is("grove_keeper", grove, 50, 4);
            t.is("grove_keeper", beyond, 0, 0);
            if (friend != null) {
                var other = TalentProbe.only(friend, Profession.GATHERER);
                other.forceRank(Profession.GATHERER, "grove_keeper", 1);
                GatherWorld.everySecond(server);
                t.is("grove_keeper", TalentProbe.percent(4000,
                    () -> GatherWorld.groveBonus(level, p.blockPosition().offset(5, 0, 0)) == 1), 50, 4);
                t.rank("grove_keeper", 0);
                GatherWorld.everySecond(server);
                t.is("grove_keeper", TalentProbe.percent(4000,
                    () -> GatherWorld.groveBonus(level, p.blockPosition().offset(5, 0, 0)) == 1), 25, 3.5);
                other.forceRank(Profession.GATHERER, "grove_keeper", 0);
            }
            t.rank("grove_keeper", 0);
            GatherWorld.everySecond(server);
        });
        t.part("under water", () -> {
            BlockPos feet = p.blockPosition();
            var low = level.getBlockState(feet);
            var high = level.getBlockState(feet.above());
            level.setBlock(feet, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(feet.above(), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(feet.above(2), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
            p.baseTick();
            p.baseTick();
            int[] air = new int[2];
            for (int r = 0; r < 2; r++) {
                t.rank("iron_lungs", 3 * r);
                p.setAirSupply(100);
                p.setItemInHand(MAIN, new ItemStack(Items.SHEARS));
                Gathering.begin(p, GatherKind.HERB, 0, at);
                Gathering.end();
                air[r] = p.getAirSupply() - 100;
            }
            boolean under = p.isUnderWater();
            t.rank("iron_lungs", 0);
            level.setBlock(feet, low, Block.UPDATE_CLIENTS);
            level.setBlock(feet.above(), high, Block.UPDATE_CLIENTS);
            level.setBlock(feet.above(2), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            p.baseTick();
            p.setAirSupply(p.getMaxAirSupply());
            t.ok("iron_lungs", "under water " + under + ", air +" + air[0] + "→+" + air[1], under && air[0] == 0 && air[1] == 30);
        });
        t.part("drying rack", () -> {
            level.setBlock(at, GatherContent.DRYING_RACK.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH),
                Block.UPDATE_CLIENTS);
            BlockHitResult hit = new BlockHitResult(new Vec3(at.getX() + 3.5 / 16, at.getY() + 0.6, at.getZ() + 0.5), Direction.NORTH, at, false);
            int[] ticks = new int[2];
            int[] better = new int[2];
            int runs = 80;
            for (int r = 0; r < 2; r++) {
                t.rank("dew_freshness", 2 * r);
                for (int i = 0; i < runs; i++) {
                    DryingRackBlockEntity rack = (DryingRackBlockEntity) level.getBlockEntity(at);
                    ItemStack herb = new ItemStack(GatherKind.HERB.drop(1));
                    HerbQuality.writeToStack(herb, HerbQuality.STANDARD);
                    p.setItemInHand(MAIN, herb);
                    rack.use(p, MAIN, herb, hit);
                    int n = 0;
                    while (!rack.dried(0) && n < 3000) {
                        DryingRackBlockEntity.tick(level, at, rack, level.getGameTime() + n);
                        n++;
                    }
                    ticks[r] = Math.max(ticks[r], n);
                    better[r] += HerbQuality.readFromStack(rack.stack(0)) == HerbQuality.CHOICE ? 1 : 0;
                    p.setItemInHand(MAIN, ItemStack.EMPTY);
                    rack.use(p, MAIN, ItemStack.EMPTY, hit);
                }
            }
            t.rank("dew_freshness", 0);
            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            t.ok("dew_freshness", ticks[0] + "→" + ticks[1] + " ticks, better unturned " + better[0] + "→" + better[1] + " of " + runs,
                ticks[0] - ticks[1] == 600 && better[0] == 0 && better[1] >= 4 && better[1] <= 32);
        });
        return t.report();
    }
}
