package com.example.mod_template.client.inspect;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.PotionGrade;
import com.example.mod_template.alchemy.StationBlockEntity;
import com.example.mod_template.alchemy.brew.BrewParts;
import com.example.mod_template.alchemy.brew.HandDistill;
import com.example.mod_template.alchemy.brew.HandGrind;
import com.example.mod_template.alchemy.brew.HandRunes;
import com.example.mod_template.alchemy.brew.HandWork;
import com.example.mod_template.alchemy.brew.StationParts;
import com.example.mod_template.gather.DryingRackBlockEntity;
import com.example.mod_template.gather.GatherContent;
import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Dev-only, the part of {@link BrewShots} for the small blocks: «grind:lily», «rack», «distill», «runes», «!» for badly. */
final class StationShots {

    private static BlockPos at;
    private static String name;
    private static boolean badly;
    private static int slips;
    private static int lastPart = -1;
    private static int wordAt;
    private static int tapped;

    private StationShots() {
    }

    private static boolean still(String what) {
        return what.equals("distill") || what.equals("blend");
    }

    static void begin(ServerPlayer p, BlockPos pos, String what, boolean bad) {
        at = pos;
        boolean high = what.endsWith("^");
        name = high ? what.substring(0, what.length() - 1) : what;
        badly = bad;
        slips = 0;
        lastPart = -1;
        wordAt = -100;
        tapped = -1;
        ServerLevel level = p.serverLevel();
        BlockState air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        level.setBlock(pos.above(), air, Block.UPDATE_ALL);
        level.setBlock(pos, high ? net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState() : air, Block.UPDATE_ALL);
        at = high ? pos.above() : pos;
        what = name;
        level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(12)).forEach(e -> e.discard());
        p.getInventory().clearContent();
        var data = ProfessionService.get(p);
        data.setLevel(Profession.ALCHEMIST, what.equals("blend") ? 60 : 40);
        for (String perk : new String[] {"distillation", "transmuter_seal", "ore_to_metal", "metal_to_gem"}) {
            data.forceRank(Profession.ALCHEMIST, perk, 1);
        }
        ProfessionService.sync(p);
        if (what.equals("shelf")) {
            shelf(p, level, pos);
            return;
        }
        BlockState state = (what.startsWith("grind:") ? AlchemyContent.MORTAR : what.equals("rack") ? GatherContent.DRYING_RACK
            : still(what) ? AlchemyContent.ALEMBIC : AlchemyContent.CIRCLE).defaultBlockState()
            .setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH);
        level.setBlock(at, state, Block.UPDATE_ALL);
        if (what.startsWith("grind:")) {
            ItemStack herbs = new ItemStack(GatherKind.valueOf(what.substring(6).toUpperCase(Locale.ROOT)).drop(0), 8);
            HerbQuality.writeToStack(herbs, HerbQuality.PRISTINE);
            p.getInventory().add(herbs);
        } else if (what.equals("rack")) {
            for (GatherKind k : new GatherKind[] {GatherKind.HERB, GatherKind.MOSS, GatherKind.LILY, GatherKind.REED}) {
                p.getInventory().add(new ItemStack(k.drop(0), 1));
            }
        } else if (still(what)) {
            for (int i = 0; i < 2; i++) {
                ItemStack potion = new ItemStack(Items.POTION);
                potion.set(DataComponents.POTION_CONTENTS, new PotionContents(i == 1 && what.equals("blend") ? Potions.REGENERATION : Potions.SWIFTNESS));
                PotionGrade.write(potion, PotionGrade.PERFECT);
                p.getInventory().add(potion);
            }
        } else {
            ItemStack powder = new ItemStack(AlchemyContent.powder(GatherKind.HERB), 16);
            HerbQuality.writeToStack(powder, HerbQuality.PRISTINE);
            p.getInventory().add(powder);
        }
        boolean flat = what.equals("runes");
        p.connection.teleport(at.getX() + 0.5, pos.getY(), at.getZ() - (high ? 0.85 : flat ? 0.75 : 0.95), 0f, 40f);
    }

    static void step(Minecraft mc, int since) {
        if (name.equals("rack")) {
            rack(mc, since);
            return;
        }
        if (name.equals("shelf")) {
            shelf(mc, since);
            return;
        }
        StationBlockEntity be = mc.level.getBlockEntity(at) instanceof StationBlockEntity s ? s : null;
        if (be == null) {
            return;
        }
        HandWork work = be.work();
        if (work == null) {
            look(mc, name.equals("runes") ? 8 : 8, name.equals("runes") ? 0.5 : 4, 8);
            if (lastPart == -2) { // it was at work, and is done
                if (since % 1000 == 999 || be.sinceDone(0) == 3) {
                    BrewShots.shot(mc, "8_done");
                }
                if (be.sinceDone(0) > 12) {
                    StringBuilder got = new StringBuilder();
                    for (ItemStack s : mc.player.getInventory().items) {
                        if (!s.isEmpty()) {
                            got.append(' ').append(s.getCount()).append("x").append(s.getItem()).append(' ')
                                .append(HerbQuality.readFromStack(s).id()).append('/').append(PotionGrade.read(s).starText());
                        }
                    }
                    ModTemplate.LOGGER.info("BREW ok   {} {}->{}", name, badly ? "badly " : "", got);
                    BrewShots.next(mc);
                }
                return;
            }
            int load = still(name) ? 2 : 1;
            if (since < 14 + load * 10 && since % 10 == 4) {
                mc.player.getInventory().selected = since / 10 - 1 < 0 ? 0 : since / 10 - 1;
            } else if (since > 10 && since < 14 + load * 10 && since % 10 == 9) {
                BrewShots.tap(mc);
            } else if (since == 20 + load * 10) {
                mc.player.getInventory().selected = 8;
                BrewShots.shot(mc, "0_loaded");
            } else if (since == 26 + load * 10) {
                BrewShots.tap(mc);
            } else if (since > 200) {
                ModTemplate.LOGGER.info("BREW FAIL {} did not begin", name);
                BrewShots.next(mc);
            }
            return;
        }
        lastPart = -2;
        if (work.word() != null && work.wordAt() != wordAt) {
            wordAt = work.wordAt();
            ModTemplate.LOGGER.info("BREW word {} t{} {} {}", name, work.time(), work.word(), work instanceof HandGrind g ? g.last() + " of " + g.mark(Math.max(0, g.prepared() - 1)) : "");
        }
        if (work.word() != null && work.time() - work.wordAt() == 3) {
            BrewShots.shot(mc, "7_word_" + work.word().name().toLowerCase(Locale.ROOT));
        }
        if (work instanceof HandGrind g) {
            grind(mc, g);
        } else if (work instanceof HandDistill d) {
            distill(mc, d);
        } else if (work instanceof HandRunes u) {
            runes(mc, u);
        }
    }

    private static void grind(Minecraft mc, HandGrind g) {
        look(mc, 8, 5, 8);
        if (g.preparing()) {
            if (g.resting()) {
                if (g.time() - g.wordAt() == 5 && g.prepared() > 0) {
                    BrewShots.shot(mc, "2_made" + g.prepared());
                }
                return;
            }
            float v = g.value(0f);
            float aim = badly && g.prepared() == 0 ? 0.45f : g.mark();
            if (g.prep.hold) {
                if (!g.holding() && g.time() > 14 && g.time() - g.actAt() > 20) {
                    BrewShots.press(mc, true);
                } else if (g.holding()) {
                    if (v > aim * 0.8f) {
                        BrewShots.shot(mc, "1_" + g.prep.id() + g.prepared());
                    }
                    if (v + 1f / g.prep.ticks >= aim) {
                        BrewShots.press(mc, false);
                    }
                }
            } else if (g.time() > 20 && g.time() - g.wordAt() > 24) {
                if (Math.abs(v - g.mark()) < 0.12f) {
                    BrewShots.shot(mc, "1_" + g.prep.id() + g.prepared());
                }
                float next = g.value(1f);
                if (Math.min(v, next) <= aim + 0.02f && Math.max(v, next) >= aim - 0.02f && g.time() - g.actAt() > 20) {
                    BrewShots.tap(mc);
                }
            }
            return;
        }
        if (g.resting() && g.time() - g.wordAt() == 5) {
            BrewShots.shot(mc, "2_made" + g.prepared());
        }
        int left = g.beatAt() - g.time();
        if (left == 6 && (g.struck() == 1 || g.struck() == 4)) {
            BrewShots.shot(mc, "3_ring" + g.struck());
        }
        if (g.time() - g.actAt() == 4 && g.struck() > 0) {
            BrewShots.shot(mc, "3_blow" + g.struck());
        }
        if (left <= (badly && g.struck() < 2 ? 9 : 1) && tapped != g.beatAt()) {
            tapped = g.beatAt();
            BrewShots.tap(mc);
        }
    }

    private static void distill(Minecraft mc, HandDistill d) {
        boolean flask = d.wantsFlask() || d.flask() < 2 && d.shade() > d.flask() + 0.3f;
        if (flask) {
            look(mc, StationParts.FLASK_X, 5, 7);
        } else {
            look(mc, 8, 3.6, 4.8);
        }
        if (d.time() == 60 || d.time() == 120) {
            BrewShots.shot(mc, "1_run" + d.time());
        }
        if (d.wantsFlask()) {
            BrewShots.shot(mc, "2_change" + d.flask());
            if (!badly && d.time() - d.changedAt() > 12 && mc.player.tickCount % 4 == 0) {
                BrewShots.tap(mc);
            }
        } else if (!flask && d.heat() < 0.44f && d.time() - d.blowAt() > 9) {
            BrewShots.tap(mc);
        }
        if (d.time() - d.blowAt() == 3) {
            BrewShots.shot(mc, "3_blow");
        }
        if (d.changedAt() > 0 && d.time() - d.changedAt() == 5) {
            BrewShots.shot(mc, "4_changed" + d.flask());
        }
        if (d.changedAt() > 0 && d.time() - d.changedAt() == 20 && d.flask() == 2) {
            BrewShots.shot(mc, "5_three");
        }
    }

    private static void runes(Minecraft mc, HandRunes u) {
        if (u.showing()) {
            look(mc, 8, 0.5, 7);
            for (int i = 0; i < u.size; i++) {
                if (u.light(i, 0f) > 0.95f) {
                    BrewShots.shot(mc, "1_show" + i);
                }
            }
            return;
        }
        int rune = u.wanted();
        if (rune < 0) {
            BrewShots.shot(mc, "5_all");
            return;
        }
        if (badly && slips < 1 && u.touchedCount() == 1) {
            rune = (rune + 1) % u.size;
            rune = u.touched(rune) ? (rune + 1) % u.size : rune;
        }
        look(mc, StationParts.runeX(rune, u.size), 0.3, StationParts.runeZ(rune, u.size));
        if (u.time() - u.actAt() == 8 && u.touchedCount() > 0) {
            BrewShots.shot(mc, "3_touched" + u.touchedCount());
        }
        if (u.wrong() >= 0) {
            slips++;
        }
        if (u.time() - Math.max(u.shown(), u.actAt()) > 16 && u.time() % 8 == 0) {
            BrewShots.tap(mc);
        }
    }

    // ----------------------------------------------------------------------------------------------------- the rack

    private static void rack(Minecraft mc, int since) {
        if (!(mc.level.getBlockEntity(at) instanceof DryingRackBlockEntity rack)) {
            return;
        }
        if (since < 60) { // hang the four
            int hook = Math.min(3, since / 12);
            look(mc, DryingRackBlockEntity.along(hook), DryingRackBlockEntity.low(hook) ? 5 : 9, 7);
            if (since % 12 == 3) {
                mc.player.getInventory().selected = hook;
            } else if (since % 12 == 8 && since < 48) {
                BrewShots.tap(mc);
            }
            return;
        }
        look(mc, 8, 10, 7);
        boolean all = true;
        for (int h = 0; h < DryingRackBlockEntity.HOOKS; h++) {
            if (rack.curled(h) && rack.turnLeft(h) < 0.6f && h != 3) {
                look(mc, DryingRackBlockEntity.along(h), DryingRackBlockEntity.low(h) ? 5 : 9, 7);
                BrewShots.shot(mc, "2_turn_now");
                if (since % 6 == 0) {
                    BrewShots.tap(mc);
                }
            }
            all &= rack.dried(h);
        }
        if (since == 90 || since == 300 || since == 700 || since == 1050) {
            BrewShots.shot(mc, "1_drying" + since);
        }
        if (all || since > 1700) {
            BrewShots.shot(mc, "3_dry");
            ModTemplate.LOGGER.info("BREW {} rack caught {} {} {} {}", all ? "ok  " : "FAIL", rack.caught(0), rack.caught(1), rack.caught(2), rack.caught(3));
            BrewShots.next(mc);
        }
    }

    /** A shelf at the height of the eyes with one of everything on it. */
    private static void shelf(ServerPlayer p, ServerLevel level, BlockPos pos) {
        at = pos.above();
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(at, AlchemyContent.SHELF.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        if (level.getBlockEntity(at) instanceof com.example.mod_template.alchemy.ShelfBlockEntity shelf) {
            ItemStack potion = PotionContents.createItemStack(Items.POTION, Potions.REGENERATION);
            PotionGrade.write(potion, PotionGrade.PERFECT);
            ItemStack powder = new ItemStack(AlchemyContent.powder(GatherKind.MOSS), 20);
            HerbQuality.writeToStack(powder, HerbQuality.CHOICE);
            ItemStack herb = new ItemStack(GatherKind.HERB.drop(0), 12);
            HerbQuality.writeToStack(herb, HerbQuality.PRISTINE);
            var ether = com.example.mod_template.alchemy.ether.Ether.values();
            ItemStack[] all = {potion, com.example.mod_template.alchemy.ether.EtherContent.flask(ether[0], 3).copyWithCount(4),
                com.example.mod_template.alchemy.ether.EtherContent.flask(ether[ether.length - 1], 1), new ItemStack(AlchemyContent.FIRE_OIL, 3),
                powder, new ItemStack(AlchemyContent.powder(GatherKind.RESIN), 1), herb, new ItemStack(GatherKind.LILY.drop(0), 1),
                new ItemStack(Items.GLASS_BOTTLE, 16), new ItemStack(com.example.mod_template.alchemy.brew.BrewBase.WINE.item(), 2),
                new ItemStack(Items.BLAZE_POWDER, 9)};
            for (int i = 0; i < all.length; i++) {
                shelf.setItem(i, all[i]);
            }
            p.getInventory().items.set(0, powder.copyWithCount(7));
        }
        p.connection.teleport(at.getX() + 0.5, pos.getY(), at.getZ() - 0.95, 0f, 0f);
    }

    private static void shelf(Minecraft mc, int since) {
        int nook = since < 60 ? 4 : 1;
        look(mc, com.example.mod_template.alchemy.ShelfBlockEntity.across(nook), com.example.mod_template.alchemy.ShelfBlockEntity.board(nook) + 2, 8.5);
        mc.player.getInventory().selected = since < 46 ? 0 : 8;
        switch (since) {
            case 30 -> BrewShots.shot(mc, "0_day");
            case 36, 62 -> BrewShots.tap(mc);
            case 40 -> BrewShots.shot(mc, "1_put");
            case 70 -> BrewShots.shot(mc, "2_taken");
            case 74 -> time(mc, 18000);
            case 110 -> BrewShots.shot(mc, "3_night");
            case 116 -> {
                boolean ok = mc.level.getBlockEntity(at) instanceof com.example.mod_template.alchemy.ShelfBlockEntity s && s.getItem(4).getCount() == 27
                    && s.getItem(1).isEmpty() && mc.player.getMainHandItem().getCount() == 4;
                ModTemplate.LOGGER.info("BREW {} shelf", ok ? "ok  " : "FAIL");
                time(mc, 6000);
                BrewShots.next(mc);
            }
            default -> { }
        }
    }

    private static void time(Minecraft mc, long ticks) {
        var server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> server.overworld().setDayTime(ticks));
        }
    }

    private static void look(Minecraft mc, double x, double y, double z) {
        BrewShots.face(mc, BrewParts.toWorld(x, y, z, at, Direction.NORTH));
    }

    static Vec3 place() {
        return at.getCenter();
    }
}
