package com.example.mod_template.mining;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.TalentProbe;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** In-game: every miner's talent without and with it; the underground ones in a room carved below Y=0. */
public final class MinerTalentTest {

    private MinerTalentTest() {
    }

    private static void pick(ServerPlayer p) {
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
    }

    private static double attribute(ServerPlayer p, Holder<Attribute> attribute) {
        return p.getAttributeValue(attribute) / p.getAttributeBaseValue(attribute);
    }

    /** The ratio of an attribute with the talent to that without it, after the miner's tick. */
    private static double ticked(TalentProbe t, ServerPlayer p, String perk, int rank, Holder<Attribute> attribute) {
        t.rank(perk, 0);
        MinerWorld.tick(p.server, p);
        double none = attribute(p, attribute);
        t.rank(perk, rank);
        MinerWorld.tick(p.server, p);
        double with = attribute(p, attribute);
        t.rank(perk, 0);
        MinerWorld.tick(p.server, p);
        return with - none;
    }

    private static float lost(ServerPlayer p, float amount, boolean wall) {
        p.setHealth(p.getMaxHealth());
        p.invulnerableTime = 0;
        p.hurt(wall ? p.damageSources().inWall() : p.damageSources().magic(), amount);
        float lost = p.getMaxHealth() - p.getHealth();
        p.setHealth(p.getMaxHealth());
        p.invulnerableTime = 0;
        return lost;
    }

    public static String run(ServerLevel level, ServerPlayer p) {
        TalentProbe t = new TalentProbe(p, Profession.MINER);
        MinerData md = MinerData.of(p);
        md.blessingUntil = 0;
        t.part("splits", () -> {
            Mining.begin(p);
            try {
                t.chance("crack_split", 3, 0, 30, 3000, () -> Mining.splitAtOnce(p));
                t.chance("careful_tools", 2, 0, 30, 3000, () -> Mining.spareTool(p));
                t.chance("gemcutter_oath", 1, 0, 10, 4000, () -> Mining.drops(1, 1, 3, 0, 6, p.getRandom()).cores() == 2);
                t.chance("vein_core", 2, 0, 6, 4000, () -> Mining.drops(1, 1, 3, 0, 6, p.getRandom()).cores() == 2);
                t.chance("pure_ore", 2, 0, 30, 4000, () -> Mining.drops(1, 1, 3, 0, 6, p.getRandom()).raw() == 2);
                t.chance("jewelers_eye", 3, 0, 30, 4000, () -> Mining.drops(1, 1, 3, 0, 6, p.getRandom()).gem() == OreQuality.SELECT);
            } finally {
                Mining.end();
            }
        });
        t.part("polishing", () -> {
            BlockPos stone = p.blockPosition().offset(1, 1, 0);
            ItemStack gem = new ItemStack(ModItems.coreFor(RpgOreTier.SUNBRASS));
            OreQuality.write(gem, OreQuality.STANDARD);
            p.setItemInHand(InteractionHand.MAIN_HAND, gem);
            CraftGame.forget(p);
            Polishing.start(p, InteractionHand.MAIN_HAND, stone);
            boolean closed = CraftGame.running(p, stone) == null;
            t.rank("faceting", 1);
            Polishing.start(p, InteractionHand.MAIN_HAND, stone);
            boolean open = CraftGame.running(p, stone) != null;
            CraftGame.forget(p);
            Polishing.finish(p, gem, 3);
            boolean better = p.getInventory().items.stream().anyMatch(s -> OreQuality.has(s) && OreQuality.read(s) == OreQuality.SELECT);
            t.ok("faceting", "closed without it " + closed + ", opens " + open + ", a grade up " + better, closed && open && better);
            t.rank("faceting", 0);
        });
        t.part("hunger", () -> {
            pick(p);
            double[] spent = new double[2];
            for (int r = 0; r < 2; r++) {
                t.rank("strong_back", 3 * r);
                float before = p.getFoodData().getExhaustionLevel();
                for (int i = 0; i < 100; i++) {
                    p.causeFoodExhaustion(0.005f);
                }
                spent[r] = p.getFoodData().getExhaustionLevel() - before;
            }
            t.rank("strong_back", 0);
            t.is("strong_back", spent[1] / spent[0], 0.7, 0.01);
        });
        t.part("digging speed", () -> {
            t.is("delver_oath", ticked(t, p, "delver_oath", 1, Attributes.BLOCK_BREAK_SPEED), 0.15, 1e-4);
            t.is("depth_breaker", ticked(t, p, "depth_breaker", 1, Attributes.BLOCK_BREAK_SPEED), 0.30, 1e-4);
        });

        Vec3 home = p.position();
        BlockPos room = new BlockPos(p.getBlockX(), -30, p.getBlockZ());
        boolean vulnerable = !p.isInvulnerable();
        BlockPos.betweenClosedStream(room.offset(-6, -3, -6), room.offset(6, 6, 6)).forEach(b ->
            level.setBlock(b, Blocks.DEEPSLATE.defaultBlockState(), Block.UPDATE_CLIENTS));
        BlockPos.betweenClosedStream(room.offset(-2, 0, -2), room.offset(2, 3, 2)).forEach(b ->
            level.setBlock(b, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
        p.setPos(room.getX() + 0.5, room.getY(), room.getZ() + 0.5);
        p.setInvulnerable(false);
        try {
            t.part("underground", () -> {
                if (!MinerWorld.underground(p)) {
                    throw new IllegalStateException("the room is not underground: sky light "
                        + level.getBrightness(LightLayer.SKY, p.blockPosition()));
                }
                t.is("mole_tunnels", ticked(t, p, "mole_tunnels", 2, Attributes.MOVEMENT_SPEED), 0.2, 1e-4);

                BlockPos head = BlockPos.containing(p.getEyePosition());
                int[] light = new int[3];
                for (int r = 0; r < 3; r++) {
                    t.rank("miners_lamp", r);
                    MinerWorld.tick(p.server, p);
                    light[r] = level.getBlockState(head).getLightEmission();
                    t.rank("miners_lamp", 0);
                    MinerWorld.tick(p.server, p);
                }
                t.ok("miners_lamp", "light " + light[0] + "/" + light[1] + "/" + light[2] + ", gone after",
                    light[0] == 0 && light[1] == 9 && light[2] == 13 && level.getBlockState(head).isAir());

                p.removeEffect(MobEffects.NIGHT_VISION);
                MinerWorld.tick(p.server, p);
                boolean dark = !p.hasEffect(MobEffects.NIGHT_VISION);
                t.rank("darksight", 1);
                MinerWorld.tick(p.server, p);
                t.ok("darksight", "night vision only with it", dark && p.hasEffect(MobEffects.NIGHT_VISION));
                t.rank("darksight", 0);
                p.removeEffect(MobEffects.NIGHT_VISION);

                p.removeEffect(MobEffects.REGENERATION);
                md.windAt = -100000L;
                p.setHealth(p.getMaxHealth() * 0.2f);
                MinerWorld.tick(p.server, p);
                boolean none = !p.hasEffect(MobEffects.REGENERATION);
                t.rank("second_wind", 2);
                MinerWorld.tick(p.server, p);
                var regen = p.getEffect(MobEffects.REGENERATION);
                int ticks = regen == null ? 0 : regen.getDuration();
                p.removeEffect(MobEffects.REGENERATION);
                MinerWorld.tick(p.server, p);
                boolean rests = !p.hasEffect(MobEffects.REGENERATION);
                t.ok("second_wind", ticks + " ticks of level " + (regen == null ? 0 : regen.getAmplifier() + 1) + ", then rests " + rests,
                    none && ticks == 160 && regen.getAmplifier() == 1 && rests);
                t.rank("second_wind", 0);
                p.setHealth(p.getMaxHealth());

                float plain = lost(p, 4, false);
                t.rank("iron_endurance", 3);
                float less = lost(p, 4, false);
                t.rank("iron_endurance", 0);
                t.ok("iron_endurance", "−" + plain + "→−" + less, plain > 0 && Math.abs(less / plain - 0.85) < 0.01);

                float choke = lost(p, 2, true);
                float slow = p.getDestroySpeed(Blocks.IRON_ORE.defaultBlockState());
                t.rank("depth_breaker", 1);
                pick(p);
                float free = lost(p, 2, true);
                float fast = p.getDestroySpeed(Blocks.IRON_ORE.defaultBlockState());
                t.rank("depth_breaker", 0);
                t.ok("depth_breaker", "choking −" + choke + "→−" + free + ", ore speed " + slow + "→" + fast,
                    choke > 0 && free == 0 && fast >= 1000 && slow < 1000);
            });
            t.part("lava", () -> {
                p.removeEffect(MobEffects.FIRE_RESISTANCE);
                md.wardAt = -100000L;
                level.setBlock(p.blockPosition(), Blocks.LAVA.defaultBlockState(), Block.UPDATE_CLIENTS);
                p.updateFluidHeightAndDoFluidPushing(FluidTags.LAVA, 0);
                boolean in = p.isInLava();
                MinerWorld.tick(p.server, p);
                boolean none = !p.hasEffect(MobEffects.FIRE_RESISTANCE);
                t.rank("lava_ward", 1);
                MinerWorld.tick(p.server, p);
                int ticks = p.hasEffect(MobEffects.FIRE_RESISTANCE) ? p.getEffect(MobEffects.FIRE_RESISTANCE).getDuration() : 0;
                t.rank("lava_ward", 0);
                level.setBlock(p.blockPosition(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                p.updateFluidHeightAndDoFluidPushing(FluidTags.LAVA, 0);
                p.removeEffect(MobEffects.FIRE_RESISTANCE);
                p.clearFire();
                t.ok("lava_ward", "in lava " + in + ", " + ticks + " ticks", in && none && ticks == 60);
            });
            t.part("breaking blocks", () -> {
                BlockPos wall = room.offset(3, 1, 0);
                p.setXRot(0);
                boolean[] below = new boolean[3];
                for (int k = 0; k < 3; k++) { // without, with, with but sneaking
                    level.setBlock(wall, Blocks.DEEPSLATE.defaultBlockState(), Block.UPDATE_CLIENTS);
                    level.setBlock(wall.below(), Blocks.DEEPSLATE.defaultBlockState(), Block.UPDATE_CLIENTS);
                    pick(p);
                    t.rank("wide_tunnel", k > 0 ? 1 : 0);
                    p.setShiftKeyDown(k == 2);
                    p.gameMode.destroyBlock(wall);
                    below[k] = level.getBlockState(wall.below()).isAir();
                }
                p.setShiftKeyDown(false);
                t.rank("wide_tunnel", 0);
                t.ok("wide_tunnel", "second block " + below[0] + "→" + below[1] + ", sneaking " + below[2], !below[0] && below[1] && !below[2]);

                t.chance("cave_in", 2, 0, 20, 400, () -> {
                    level.setBlock(wall, Blocks.DEEPSLATE_COAL_ORE.defaultBlockState(), Block.UPDATE_CLIENTS);
                    level.setBlock(wall.above(), Blocks.DEEPSLATE_COAL_ORE.defaultBlockState(), Block.UPDATE_CLIENTS);
                    pick(p);
                    p.gameMode.destroyBlock(wall);
                    return level.getBlockState(wall.above()).isAir();
                });
                // the ore beside the broken stone answers, at most once in 15 seconds
                level.setBlock(wall.above(), Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState(), Block.UPDATE_CLIENTS);
                boolean[] echo = new boolean[2];
                for (int r = 0; r < 2; r++) {
                    level.setBlock(wall, Blocks.DEEPSLATE.defaultBlockState(), Block.UPDATE_CLIENTS);
                    pick(p);
                    VeinGlow.ECHO_AT.remove(p.getUUID());
                    t.rank("pick_echo", r);
                    p.gameMode.destroyBlock(wall);
                    echo[r] = VeinGlow.ECHO_AT.containsKey(p.getUUID());
                }
                t.rank("pick_echo", 0);
                t.ok("pick_echo", echo[0] + "→" + echo[1], !echo[0] && echo[1]);
                for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(room).inflate(8))) {
                    e.discard();
                }
            });
            t.part("veins", () -> {
                BlockPos near = room.offset(5, 1, 0);
                BlockPos far = room.offset(22, 1, 0);
                var was = level.getBlockState(far);
                level.setBlock(near, ModBlocks.oreNodeFor(RpgOreTier.ASTRALITE).defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(far, ModBlocks.oreNodeFor(RpgOreTier.DRACONITE).defaultBlockState(), Block.UPDATE_CLIENTS);
                int[] seen = new int[3];
                for (int r = 0; r < 3; r++) {
                    t.rank("dragon_sense", r);
                    seen[r] = VeinGlow.rareVeins(p).size();
                }
                t.rank("dragon_sense", 0);
                level.setBlock(near, Blocks.DEEPSLATE.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(far, was, Block.UPDATE_CLIENTS);
                t.ok("dragon_sense", "rare veins " + seen[0] + "/" + seen[1] + "/" + seen[2], seen[0] == 0 && seen[1] >= 1 && seen[2] > seen[1]);

                pick(p);
                md.kingDay = -1;
                p.setShiftKeyDown(true);
                MiningContent.awaken(p, level, InteractionHand.MAIN_HAND);
                boolean none = !md.hasBlessing(level.getGameTime());
                t.rank("king_under_mountain", 1);
                MiningContent.awaken(p, level, InteractionHand.MAIN_HAND);
                long left = md.blessingUntil - level.getGameTime();
                md.blessingUntil = 0;
                MiningContent.awaken(p, level, InteractionHand.MAIN_HAND);
                boolean once = !md.hasBlessing(level.getGameTime());
                p.setShiftKeyDown(false);
                t.rank("king_under_mountain", 0);
                t.ok("king_under_mountain", "blessing " + left + " ticks, once a day " + once, none && left == 3600 && once);
            });
        } finally {
            p.setPos(home);
            p.setInvulnerable(!vulnerable);
            p.setHealth(p.getMaxHealth());
            md.blessingUntil = 0;
        }
        return t.report();
    }
}
