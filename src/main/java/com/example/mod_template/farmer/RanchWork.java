package com.example.mod_template.farmer;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * The rancher's side of the farmer: stars on what animals give a farmer, without minigames.
 *
 * <ul>
 *   <li><b>Breeding.</b> A calf bred by a farmer is «вирощена» (raised); with «Породиста кров» it may be born
 *   «породиста» (pure-blooded). See {@link Pedigree}.</li>
 *   <li><b>Shearing, milking, a bowl on a mooshroom…</b> — anything an animal gives a farmer by hand gets stars by the
 *   animal's pedigree. Dispensers and other players get plain products.</li>
 *   <li><b>Slaughter.</b> Meat and hides from an animal a farmer killed get stars the same way.</li>
 *   <li><b>Eggs</b> laid by a raised chicken get stars on their own: the farmer earned them when breeding it.</li>
 * </ul>
 *
 * <p>Items are caught the same way as a picked crop ({@link PickHarvest}): while the work runs, items spawned into the
 * world or put into the farmer's inventory are the product.
 */
public final class RanchWork {

    /** Never graded: buckets with a mob inside, spawn eggs, and the tag {@code mod_template:farmer/not_animal_products}. */
    public static final TagKey<Item> NOT_PRODUCTS = TagKey.create(Registries.ITEM, ModTemplate.id("farmer/not_animal_products"));

    /** «Лагідна рука»: chance (in %) per rank that shearing gives double. */
    static final int[] GENTLE_HAND_PERCENT = {0, 10, 20, 30};
    /** «М'ясник»: extra meat and hide per drop, per rank. */
    static final int[] BUTCHER_EXTRA = {0, 1, 2};
    /** «Породиста кров»: chance (in %) per rank that a calf is born pure-blooded. */
    static final int[] PURE_BLOOD_PERCENT = {0, 10, 20};
    /** «Присяга Пастуха»: the parents' rest after breeding, in % of vanilla's five minutes. */
    static final int SHEPHERD_REST_PERCENT = 70;

    public enum Kind { TEND, SLAUGHTER, HIVE }

    private static final class Work {
        final ServerPlayer farmer;
        @Nullable final Animal animal;
        final Kind kind;
        final int pedigree;
        CropQuality best = CropQuality.NONE;
        final java.util.Set<ItemStack> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        int products;
        /** «Лагідна рука»: rolled once for the whole fleece. */
        @Nullable Boolean doubleWool;

        Work(ServerPlayer farmer, @Nullable Animal animal, Kind kind, int pedigree) {
            this.farmer = farmer;
            this.animal = animal;
            this.kind = kind;
            this.pedigree = pedigree;
        }

        boolean doublesWool(int rank) {
            if (doubleWool == null) {
                doubleWool = farmer.getRandom().nextInt(100) < GENTLE_HAND_PERCENT[clamp(rank, GENTLE_HAND_PERCENT)];
            }
            return doubleWool;
        }
    }

    @Nullable
    private static Work current;

    private RanchWork() {
    }

    public static boolean active() {
        return current != null;
    }

    public static boolean isWorker(Player player) {
        return current != null && current.farmer == player;
    }

    /** Starts a piece of work if a farmer's own hand does it; returns whether it started (then call {@link #end}). */
    public static boolean begin(Player player, Animal animal, Kind kind) {
        if (current != null || !(player instanceof ServerPlayer farmer) || FarmerRules.isFakePlayer(farmer)
            || !FarmerRules.isFarmer(farmer) || (kind == Kind.TEND && (animal.isBaby() || !HerdCare.ready(animal)))) {
            return false;
        }
        current = new Work(farmer, animal, kind, Pedigree.of(animal));
        return true;
    }

    /** «Пасічник» and every farmer: honey and honeycomb from a hive by a farmer's hand get stars. */
    public static boolean beginHive(Player player) {
        if (current != null || !(player instanceof ServerPlayer farmer) || FarmerRules.isFakePlayer(farmer)
            || !FarmerRules.isFarmer(farmer)) {
            return false;
        }
        int keeper = ProfessionService.get(farmer).get(Profession.FARMER).rank("beekeeper");
        current = new Work(farmer, null, Kind.HIVE, Math.min(Pedigree.PURE, keeper));
        return true;
    }

    /** A hive is not fed: the beekeeper's skill stands for the feed, ★★★ from rank 1 and ★★★★ from rank 2. */
    static int hiveCare(int keeper) {
        return keeper <= 0 ? 0 : keeper == 1 ? 4 : 5;
    }

    /** An item the animal just gave: stars by its pedigree and the farmer's perks. */
    public static void produced(ItemStack stack) {
        Work w = current;
        if (w == null || stack.isEmpty() || !isProduct(stack) || CropQuality.isGraded(stack) || !w.seen.add(stack)) {
            return;
        }
        PlayerProfessions.Entry e = ProfessionService.get(w.farmer).get(Profession.FARMER);
        // The loot hook also sees carried inventory and equipped gear. Never multiply a
        // donkey's cargo, a fox's held stack, pet gear or replacement containers.
        if (w.kind == Kind.SLAUGHTER && (w.animal instanceof net.minecraft.world.entity.animal.horse.AbstractChestedHorse
            || w.animal instanceof net.minecraft.world.entity.animal.Fox)) return;
        if (w.kind == Kind.SLAUGHTER && meatOrHide(stack)) {
            stack.grow(Math.max(0, Math.min(stack.getMaxStackSize() - stack.getCount(),
                BUTCHER_EXTRA[clamp(e.rank("butcher"), BUTCHER_EXTRA)])));
        } else if (w.kind == Kind.TEND && stack.is(net.minecraft.tags.ItemTags.WOOL) && w.doublesWool(e.rank("gentle_hand"))) {
            stack.grow(Math.max(0, Math.min(stack.getCount(), stack.getMaxStackSize() - stack.getCount())));
        }
        CropQuality stars = w.products > 0 ? w.best : Pedigree.roll(w.farmer.getRandom(), w.pedigree,
            w.animal == null ? hiveCare(w.pedigree) : HerdCare.care(w.animal));
        if (stars == CropQuality.NONE && e.rank("herd_master") > 0) {
            stars = CropQuality.ONE_STAR;
        }
        CropQuality.writeToStack(stack, stars);
        w.products++;
        if (stars.level() > w.best.level()) {
            w.best = stars;
        }
    }

    /** Ends the work and pays for it, once per animal, by the best stars it gave. */
    public static void end() {
        Work w = current;
        current = null;
        if (w == null || w.products == 0) {
            return;
        }
        if (w.kind == Kind.TEND && w.animal != null) {
            HerdCare.collected(w.animal);
        }
        String key = w.animal == null ? "hive" : (w.kind == Kind.SLAUGHTER ? "slaughter:" : "tend:")
            + BuiltInRegistries.ENTITY_TYPE.getKey(w.animal.getType());
        int base = w.kind == Kind.SLAUGHTER ? ProfessionXp.slaughter(w.best.level()) : ProfessionXp.tend(w.best.level());
        pay(w.farmer, key, base);
    }

    /** A farmer bred two animals: the calf is raised (maybe pure-blooded); the farmer gets experience. */
    public static void bred(ServerLevel level, Animal parent, Animal mate, @Nullable AgeableMob baby, ServerPlayer farmer) {
        if (FarmerRules.isFakePlayer(farmer) || !FarmerRules.isFarmer(farmer)) {
            return;
        }
        PlayerProfessions.Entry e = ProfessionService.get(farmer).get(Profession.FARMER);
        if (e.rank("shepherd_oath") > 0) {
            int rest = 6000 * SHEPHERD_REST_PERCENT / 100;
            parent.setAge(rest);
            mate.setAge(rest);
        }
        if (baby == null) {
            return;
        }
        int pureChance = PURE_BLOOD_PERCENT[clamp(e.rank("pure_blood"), PURE_BLOOD_PERCENT)] * (e.rank("herd_master") > 0 ? 2 : 1);
        if (pureChance > 0) {
            pureChance += Math.min(HerdCare.care(parent), HerdCare.care(mate)) * 2;
            pureChance += Math.min(Pedigree.of(parent), Pedigree.of(mate)) * 3;
        }
        boolean pure = farmer.getRandom().nextInt(100) < pureChance;
        if (baby instanceof net.minecraft.world.entity.animal.horse.AbstractHorse horse && e.rank("horse_whisperer") > 0) {
            double factor = 1 + 0.1 * Math.min(2, e.rank("horse_whisperer"));
            for (var attr : java.util.List.of(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED,
                net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH,
                net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH)) {
                var inst = horse.getAttribute(attr);
                if (inst != null) {
                    // Preserve stronger modded foals without multiplying an inherited bonus every generation.
                    double ceiling = attr == net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH ? 36.0
                        : attr == net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH ? 1.2 : 0.405;
                    double base = inst.getBaseValue();
                    inst.setBaseValue(Math.max(base, Math.min(ceiling, base * factor)));
                }
            }
            horse.setHealth(horse.getMaxHealth());
        }
        Pedigree.set(baby, pure ? Pedigree.PURE : Pedigree.RAISED);
        if (pure) {
            level.playSound(null, baby.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.5f, 1.6f);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                baby.getX(), baby.getY() + 0.6, baby.getZ(), 12, 0.4, 0.4, 0.4, 0.0);
        }
        pay(farmer, "breed:" + BuiltInRegistries.ENTITY_TYPE.getKey(baby.getType()), ProfessionXp.BREED);
    }

    /** Eggs (and the like) an animal drops on its own: stars by its pedigree; only animals a farmer raised. */
    public static void laid(Animal animal, ItemStack stack) {
        int pedigree = Pedigree.of(animal);
        if (pedigree > Pedigree.NONE && !stack.isEmpty() && isProduct(stack) && !CropQuality.isGraded(stack)) {
            CropQuality.writeToStack(stack, Pedigree.roll(animal.getRandom(), pedigree, HerdCare.care(animal)));
        }
    }

    private static boolean meatOrHide(ItemStack stack) {
        return stack.is(Items.BEEF) || stack.is(Items.COOKED_BEEF) || stack.is(Items.PORKCHOP)
            || stack.is(Items.COOKED_PORKCHOP) || stack.is(Items.CHICKEN) || stack.is(Items.COOKED_CHICKEN)
            || stack.is(Items.MUTTON) || stack.is(Items.COOKED_MUTTON) || stack.is(Items.RABBIT)
            || stack.is(Items.COOKED_RABBIT) || stack.is(Items.RABBIT_HIDE) || stack.is(Items.LEATHER);
    }

    public static boolean isProduct(ItemStack stack) {
        return !stack.isDamageableItem() && !stack.is(net.minecraft.world.item.Items.BUCKET)
            && !stack.is(net.minecraft.world.item.Items.GLASS_BOTTLE) && !stack.is(net.minecraft.world.item.Items.BOWL)
            && !(stack.getItem() instanceof MobBucketItem) && !(stack.getItem() instanceof SpawnEggItem)
            && !stack.is(NOT_PRODUCTS);
    }

    private static void pay(ServerPlayer farmer, String key, int base) {
        HarvestDiary diary = HarvestDiary.of(farmer);
        long day = HarvestDiary.gameDay(farmer.server);
        int tired = diary.record(day, key);
        int diversity = HarvestDiary.diversityPercent(diary.cropsToday(day));
        ProfessionXp.award(farmer, Profession.FARMER, HarvestDiary.apply(base, tired, diversity, false));
        com.example.mod_template.profession.Deed.TENDED.done(farmer);
    }

    private static int clamp(int rank, int[] table) {
        return Math.max(0, Math.min(table.length - 1, rank));
    }
}
