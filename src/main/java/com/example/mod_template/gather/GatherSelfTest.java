package com.example.mod_template.gather;

import com.example.mod_template.herb.HerbMinigameLogic;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.herb.RpgHerbBlock;
import com.example.mod_template.herb.RpgHerbBlockEntity;
import com.example.mod_template.herb.RpgHerbTier;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.registry.ModBlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** In-game checks of the gatherer: tools, levels, a real mushroom harvest, the satchel, perks and the drying rack. */
public final class GatherSelfTest {

    private GatherSelfTest() {
    }

    public static String run(ServerLevel level, ServerPlayer player, BlockPos pos) {
        PlayerProfessions data = ProfessionService.get(player);
        for (Profession p : data.chosenProfessions()) {
            if (p != Profession.GATHERER) {
                data.abandon(p);
            }
        }
        data.choose(Profession.GATHERER);
        data.setLevel(Profession.GATHERER, 1);
        player.getInventory().clearContent();
        net.minecraft.world.level.GameType mode = player.gameMode.getGameModeForPlayer();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); // creative opens every plant to any hand
        List<String> out = new ArrayList<>();
        boolean ok = true;

        // levels: tier I open to all, tier II of mushrooms from 5
        boolean levels = Gathering.open(player, GatherKind.HERB, 0) && !Gathering.open(player, GatherKind.HERB, 1)
            && GatherKind.BAMBOO.level(3) == 90 && Gathering.openingAt(5) == 1 && Gathering.openingAt(20) == 2;
        ok &= levels;
        out.add("levels " + levels);

        // tools: every kind refuses a bare hand and takes its own tool
        StringBuilder tools = new StringBuilder();
        boolean toolsOk = true;
        for (GatherKind kind : GatherKind.values()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            boolean bare = Gathering.begin(player, kind, 0, pos);
            if (bare) {
                Gathering.end();
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(switch (kind.tool()) {
                case SHEARS -> Items.SHEARS;
                case HOE -> Items.IRON_HOE;
                case AXE -> Items.IRON_AXE;
                case SWORD -> Items.IRON_SWORD;
            }));
            boolean with = Gathering.begin(player, kind, 0, pos);
            if (with) {
                Gathering.end();
            }
            toolsOk &= !bare && with;
            tools.append(kind.id()).append(bare ? "!bare" : "").append(with ? "" : "!tool").append(' ');
        }
        ok &= toolsOk;
        out.add("tools " + tools.toString().trim() + (toolsOk ? " ok" : " FAIL"));

        // a real mushroom harvest: refused bare-handed, then done with shears; the drops go into the satchel
        level.setBlock(pos.below(), Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(pos, ModBlocks.regeneratingHerbFor(RpgHerbTier.BROWNCAP).defaultBlockState(), Block.UPDATE_ALL);
        RpgHerbBlockEntity herb = (RpgHerbBlockEntity) level.getBlockEntity(pos);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        Vec3 target = HerbMinigameLogic.activeTargetLocal(RpgHerbTier.BROWNCAP, 0, herb.herbSeed());
        herb.handleCutAttempt(player, (float) target.x, (float) target.y, (float) target.z);
        boolean refused = herb.cutsLanded() == 0;
        ItemStack shears = new ItemStack(Items.SHEARS);
        player.setItemInHand(InteractionHand.MAIN_HAND, shears);
        player.getInventory().add(new ItemStack(GatherContent.SATCHEL));
        long xp = data.get(Profession.GATHERER).xp();
        int species = GathererData.of(player).species().size();
        for (int i = 0; i < 60 && !herb.isRegrowing(); i++) {
            Vec3 t = HerbMinigameLogic.activeTargetLocal(RpgHerbTier.BROWNCAP, herb.cutsLanded(), herb.herbSeed());
            herb.handleCutAttempt(player, (float) t.x, (float) t.y, (float) t.z);
            for (int k = 0; k < 8; k++) {
                RpgHerbBlockEntity.serverTick(level, pos, level.getBlockState(pos), herb);
            }
        }
        boolean harvested = herb.isRegrowing();
        int inSatchel = 0;
        for (ItemStack s : player.getInventory().items) {
            if (s.is(GatherContent.SATCHEL)) {
                for (ItemStack in : Satchel.read(s)) {
                    inSatchel += in.is(GatherKind.HERB.drop(0)) ? in.getCount() : 0;
                }
            }
        }
        int onGround = 0;
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3))) {
            onGround += e.getItem().is(GatherKind.HERB.drop(0)) ? e.getItem().getCount() : 0;
            e.discard();
        }
        boolean worn = shears.getDamageValue() == 1;
        boolean paid = data.get(Profession.GATHERER).xp() > xp || data.level(Profession.GATHERER) > 1;
        boolean noted = GathererData.of(player).species().size() == species + 1 || species > 0;
        boolean harvest = refused && harvested && inSatchel > 0 && onGround == 0 && worn && paid && noted;
        ok &= harvest;
        out.add("mushroom: bare hand refused " + refused + ", harvested " + harvested + ", in satchel " + inSatchel
            + ", on ground " + onGround + ", shears worn " + worn + ", xp " + paid + ", herbarium " + noted + (harvest ? " ok" : " FAIL"));
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);

        // perks: «Друге цвітіння» and «Смоляр» shorten regrowth; «Легка рука» forgives misses sometimes
        data.forceRank(Profession.GATHERER, "second_bloom", 3);
        data.forceRank(Profession.GATHERER, "resin_tapper", 2);
        data.forceRank(Profession.GATHERER, "light_hand", 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        Gathering.begin(player, GatherKind.RESIN, 0, pos);
        int regrow = Gathering.regrow(1000);
        int forgiven = 0;
        for (int i = 0; i < 1000; i++) {
            forgiven += Gathering.forgive() ? 1 : 0;
        }
        Gathering.end();
        boolean perks = regrow == 200 && forgiven > 220 && forgiven < 380;
        ok &= perks;
        out.add("perks: resin regrows in " + regrow + "/1000 ticks, light hand forgave " + forgiven + "/1000" + (perks ? " ok" : " FAIL"));

        // the drying rack: hang 1 mushroom from a stack of 3 (2 remain in hand!), turn both curls -> dried and +1 quality
        BlockPos r = pos.offset(3, 0, 0);
        level.setBlock(r.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(r, GatherContent.DRYING_RACK.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH),
            Block.UPDATE_ALL);
        DryingRackBlockEntity rack = (DryingRackBlockEntity) level.getBlockEntity(r);
        ItemStack fresh = new ItemStack(GatherKind.HERB.drop(1), 3); // tier II: its ceiling is Choice
        HerbQuality.writeToStack(fresh, HerbQuality.STANDARD);
        BlockHitResult hit = new BlockHitResult(new Vec3(r.getX() + 3.5 / 16, r.getY() + 0.6, r.getZ() + 0.5), Direction.NORTH, r, false);
        rack.use(player, InteractionHand.MAIN_HAND, fresh, hit);
        boolean hung = rack.stack(0).getCount() == 1 && fresh.getCount() == 2;
        for (int t = 0; t < 2000 && !rack.dried(0); t++) {
            DryingRackBlockEntity.serverTick(level, r, level.getBlockState(r), rack);
            if (rack.curled(0)) {
                rack.use(player, InteractionHand.MAIN_HAND, ItemStack.EMPTY, hit);
            }
        }
        ItemStack dried = rack.stack(0).copy();
        int caught = rack.caught(0);
        boolean dryOk = hung && rack.dried(0) && caught == 2 && DryingRackBlockEntity.isDried(dried)
            && HerbQuality.readFromStack(dried) == HerbQuality.CHOICE && dried.getCount() == 1;
        rack.use(player, InteractionHand.MAIN_HAND, ItemStack.EMPTY, hit);
        boolean taken = rack.stack(0).isEmpty();
        ok &= dryOk && taken;
        out.add("drying rack: hung " + hung + ", turns caught " + caught + ", dried " + DryingRackBlockEntity.isDried(dried)
            + ", quality " + HerbQuality.readFromStack(dried).id() + ", taken back " + taken + (dryOk && taken ? " ok" : " FAIL"));
        // the owner is away when it is dry: the quality still rises by their skill, the experience waits and is paid once
        java.util.UUID away = java.util.UUID.randomUUID();
        rack.use(player, InteractionHand.MAIN_HAND, fresh, hit);
        CompoundTag saved = rack.saveWithoutMetadata(level.registryAccess());
        saved.getList("hooks", net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0).putUUID("owner", away);
        rack.loadWithComponents(saved, level.registryAccess());
        for (int t = 0; t < 2000 && !rack.dried(0); t++) {
            DryingRackBlockEntity.serverTick(level, r, level.getBlockState(r), rack);
            if (rack.curled(0)) {
                rack.use(player, InteractionHand.MAIN_HAND, ItemStack.EMPTY, hit);
            }
        }
        boolean awayQuality = rack.dried(0) && HerbQuality.readFromStack(rack.stack(0)) == HerbQuality.CHOICE;
        var owed = com.example.mod_template.profession.OwedXp.get(level.getServer());
        java.util.Map<String, Integer> waiting = owed.take(away);
        boolean awayOk = awayQuality && Integer.valueOf(6).equals(waiting.get("gatherer")) && owed.take(away).isEmpty();
        ok &= awayOk;
        out.add("rack without its owner: quality " + awayQuality + ", owed " + waiting + (awayOk ? " ok" : " FAIL"));
        level.setBlock(r, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);

        // the rack never lifts above the plant's usual best (tier I: Standard, II+: Choice); Pristine stays
        ItemStack t1 = new ItemStack(GatherKind.HERB.drop(0));
        HerbQuality.writeToStack(t1, HerbQuality.STANDARD);
        ItemStack t2 = new ItemStack(GatherKind.HERB.drop(1));
        HerbQuality.writeToStack(t2, HerbQuality.STANDARD);
        ItemStack t3 = new ItemStack(GatherKind.HERB.drop(2));
        HerbQuality.writeToStack(t3, HerbQuality.CHOICE);
        boolean rackCap = DryingRackBlockEntity.lifted(t1, 3) == 1 && DryingRackBlockEntity.lifted(t2, 3) == 2
            && DryingRackBlockEntity.lifted(t3, 3) == 2 && DryingRackBlockEntity.lifted(t3, 0) == 2;
        HerbQuality.writeToStack(t3, HerbQuality.PRISTINE);
        rackCap &= DryingRackBlockEntity.lifted(t3, 0) == 3 && DryingRackBlockEntity.lifted(t3, 3) == 3;
        ok &= rackCap;
        out.add("rack ceiling " + rackCap + (rackCap ? " ok" : " FAIL"));

        // perks lift an ordinary herb only to its tier's typical grade (★ in I, ★★ above); a PRISTINE won in the game stays
        // the x2.5 count cap, with every quality and amount perk learned
        String[][] all = {{"heart_of_grove", "1"}, {"quiet_hand", "3"}, {"rare_find", "2"}, {"herbalist_oath", "1"},
            {"weather_sense", "1"}, {"warden_oath", "1"}, {"lone_wolf", "2"}, {"double_basket", "2"},
            {"flower_tongue", "2"}, {"night_harvest", "1"}};
        for (String[] perk : all) {
            data.forceRank(Profession.GATHERER, perk[0], Integer.parseInt(perk[1]));
        }
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
        data.setLevel(Profession.GATHERER, 100); // every tier open
        int[] best = new int[3];
        int most = 0;
        boolean kept = true;
        int base = 4;
        for (int tier = 0; tier < 3; tier++) {
            if (Gathering.begin(player, GatherKind.HERB, tier, pos)) {
                Gathering.harvested(player, 0);
                for (int i = 0; i < 400; i++) {
                    ItemStack drop = new ItemStack(GatherKind.HERB.drop(tier), base);
                    HerbQuality.writeToStack(drop, HerbQuality.STANDARD);
                    ItemStack got = Gathering.drop(drop);
                    best[tier] = Math.max(best[tier], HerbQuality.readFromStack(got).level());
                    most = Math.max(most, got.getCount());
                }
                ItemStack won = new ItemStack(GatherKind.HERB.drop(tier), base);
                HerbQuality.writeToStack(won, HerbQuality.PRISTINE);
                kept &= HerbQuality.readFromStack(Gathering.drop(won)) == HerbQuality.PRISTINE;
                Gathering.end();
            }
        }
        boolean cap = kept && best[0] == 1 && best[1] == 2 && best[2] == 2 && most > base && most <= base * 5 / 2;
        ok &= cap;
        data.setLevel(Profession.GATHERER, 1);
        out.add("ceiling: tier I best " + best[0] + ", II " + best[1] + ", III " + best[2] + ", most " + most + " of " + base
            + (cap ? " ok" : " FAIL"));
        for (String[] perk : all) {
            data.forceRank(Profession.GATHERER, perk[0], 0);
        }

        data.forceRank(Profession.GATHERER, "second_bloom", 0);
        data.forceRank(Profession.GATHERER, "resin_tapper", 0);
        data.forceRank(Profession.GATHERER, "light_hand", 0);
        ProfessionService.changed(player);
        player.setGameMode(mode);
        return String.join("; ", out) + (ok ? " (ok)" : " (FAIL)");
    }

    static boolean herbBlock(Block block) {
        return block instanceof RpgHerbBlock;
    }
}
