package com.example.mod_template.farmer;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** One transaction per harvested plant, regardless of fortune or number of item entities. */
final class SeedHarvest {
    private final SeedGenome genome;
    private final int stars;
    private final ServerPlayer player;
    private final BlockPos root;
    private final boolean good, neighbour, rich;
    private final List<ItemStack> extras = new ArrayList<>();
    private boolean seen, bonus;
    private int cursor;

    static SeedHarvest start(ServerPlayer p, BlockPos root, int fertility, boolean forced, int stars) {
        SeedGenome g = SeedBreeding.at(p.serverLevel(),root);
        if (g == null || FarmerRules.isFakePlayer(p)) return null;
        if (!g.singleUse() && (!SeedBreeding.allowed(p,g)
                || com.example.mod_template.unlock.Unlocks.effectiveLevel(p,com.example.mod_template.profession.Profession.FARMER)
                < SeedGenome.gradeLevel(stars))) g = g.forOneHarvest();
        return new SeedHarvest(p,root,g,stars,fertility,forced);
    }

    private SeedHarvest(ServerPlayer p, BlockPos pos, SeedGenome g, int grade, int fertility, boolean forced) {
        genome = g;
        player = p;
        stars = Math.clamp(grade, 1, 4);
        root = pos.immutable();
        neighbour = g.has(SeedGenome.NEIGHBOUR) && SeedBreeding.hasNeighbour(p.serverLevel(),root,g);
        rich = fertility == 3;
        good = !g.singleUse() && SeedBreeding.careProblem(g, fertility, forced, neighbour) == null;
        cursor = p.getRandom().nextInt(g.crops().size());
    }

    private boolean isSeed(ItemStack item) {
        return !item.isEmpty() && BuiltInRegistries.ITEM.getKey(item.getItem()).toString().equals(genome.seed());
    }

    // Only the original edible output pays for other fruits. Never convert byproducts, tools or seed packets.
    void share(ItemStack item) {
        if (!GraftCrops.isFruit(genome.crops().getFirst(),item)) return;
        seen = true;
        CropQuality grade = CropQuality.readFromStack(item);
        if (!bonus && genome.stable() && good && grade.level() < 2) {
            bonus = true;
            int roll = player.getRandom().nextInt(100);
            if (genome.has(SeedGenome.YIELD) && roll < 3 * stars && item.getCount() < item.getMaxStackSize()) item.grow(1);
            else if ((genome.has(SeedGenome.FINE) && roll >= 12 && roll < 12 + 2 * stars)
                    || (neighbour && roll >= 22 && roll < 27)
                    || (genome.has(SeedGenome.HARDY) && !rich && grade == CropQuality.NONE && roll >= 30 && roll < 30 + 5 * stars)) {
                grade = grade.plusOne();
                CropQuality.writeToStack(item,grade);
            }
        }
        if (genome.crops().size() == 1) return;
        // A randomized start also shares single-item yields. Rotate across all entities of this harvest.
        int[] counts = new int[genome.crops().size()];
        for (int i = 0; i < item.getCount(); i++) {
            counts[cursor]++;
            cursor = (cursor + 1) % counts.length;
        }
        for (int i = 1; i < counts.length; i++) {
            if (counts[i] == 0) continue;
            ItemStack fruit = GraftCrops.fruit(genome.crops().get(i));
            if (fruit.isEmpty()) continue;
            item.shrink(counts[i]);
            fruit.setCount(counts[i]);
            CropQuality.writeToStack(fruit,grade);
            extras.add(fruit);
        }
    }

    private ItemStack reserve(List<ItemStack> drops, boolean substitute) {
        for (ItemStack drop : drops) {
            if (!isSeed(drop)) continue;
            ItemStack parent = drop.split(1);
            CropQuality.writeToStack(parent,CropQuality.NONE);
            return parent;
        }
        if (substitute) {
            for (ItemStack drop : drops) {
                if (!GraftCrops.isFruit(genome.crops().getFirst(),drop)) continue;
                drop.shrink(1);
                return GraftCrops.seed(genome.crops().getFirst());
            }
        }
        return ItemStack.EMPTY;
    }

    List<ItemStack> interrupted(List<ItemStack> drops) {
        if (genome.singleUse()) return drops;
        ItemStack parent = reserve(drops,false);
        if (parent.isEmpty()) return drops;
        SeedBreeding.attach(parent,genome.previous(),stars);
        List<ItemStack> out = new ArrayList<>();
        out.add(parent);
        for (ItemStack drop : drops) if (!drop.isEmpty()) out.add(drop);
        return out;
    }

    private SeedGenome progress() {
        SeedGenome next = good ? genome.next() : genome.previous();
        if (!genome.stable()) {
            if (next.stable()) player.displayClientMessage(SeedBreeding.text("ready",
                "★".repeat(next.targetGrade() > 0 ? next.targetGrade() : stars)).copy().withStyle(net.minecraft.ChatFormatting.GREEN),true);
            else player.displayClientMessage(SeedBreeding.text(good ? "advance" : "loss", next.generation(), next.target()),true);
            if (next.stable() && next.crops().size() >= 2 && Integer.bitCount(next.traits()) >= 2) {
                SeedRegistry.discover(player,next.key());
            }
        }
        return next;
    }

    int drain(int cost) {
        return genome.stable() && good && genome.has(SeedGenome.SOIL) && player.getRandom().nextInt(5) == 0 ? 0 : cost;
    }

    List<ItemStack> broken(List<ItemStack> drops) {
        List<ItemStack> out = new ArrayList<>();
        ItemStack parent = genome.singleUse() ? ItemStack.EMPTY : reserve(drops,true);
        for (ItemStack drop : drops) {
            if (drop.isEmpty()) continue;
            share(drop);
            if (!drop.isEmpty()) out.add(drop);
        }
        if (!parent.isEmpty()) {
            SeedGenome next = progress();
            int earned = next.stable() && next.targetGrade() > 0 ? next.targetGrade() : stars;
            SeedBreeding.attach(parent,next,earned);
            if (stars < 3 && genome.stable() && good && player.getRandom().nextInt(8 * genome.crops().size()) == 0) {
                for (ItemStack drop : out) if (isSeed(drop) && drop.getCount() > 1) {
                    parent.grow(1);
                    drop.shrink(1);
                    break;
                }
            }
            out.addFirst(parent);
        }
        out.removeIf(ItemStack::isEmpty);
        out.addAll(extras);
        return out;
    }

    void picked(boolean survives, boolean early) {
        if (early) {
            if (genome.singleUse()) SeedSelection.clear(player.serverLevel(),root);
            else if (survives && !genome.stable()) SeedBreeding.store(player.serverLevel(),root,genome.previous());
            return;
        }
        if (!seen) return;
        if (genome.singleUse()) SeedSelection.clear(player.serverLevel(),root);
        else if (survives && !genome.stable()) SeedSelection.finishGeneration(player.serverLevel(),root,progress());
        for (ItemStack extra : extras) player.getInventory().placeItemBackInInventory(extra);
    }
}
