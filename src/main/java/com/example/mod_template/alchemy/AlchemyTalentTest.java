package com.example.mod_template.alchemy;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.TalentProbe;
import java.lang.reflect.Method;
import java.util.List;
import net.ledok.potions_ld.blocks.AlchemyTableBlock;
import net.ledok.potions_ld.blocks.entity.AlchemyTableBlockEntity;
import net.ledok.potions_ld.registry.BlockRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.ChestType;

/** In-game: every alchemist's talent without and with it. */
public final class AlchemyTalentTest {

    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    private AlchemyTalentTest() {
    }

    private static ItemStack pristine(GatherKind kind, int n) {
        ItemStack s = new ItemStack(AlchemyContent.powder(kind), n);
        HerbQuality.writeToStack(s, HerbQuality.PRISTINE);
        return s;
    }

    private static ItemStack brewed(ServerPlayer p, ItemStack stack) {
        Alchemy.bake(stack, PotionGrade.PERFECT, Alchemy.Brewer.of(p), p.getRandom());
        return stack;
    }

    private static int amplifier(ItemStack stack) {
        return stack.get(DataComponents.POTION_CONTENTS).getAllEffects().iterator().next().getAmplifier();
    }

    /** One stirred batch at the table: {ticks after the stir, bottles}. */
    private static int[] batch(ServerLevel level, ServerPlayer p, BlockPos at, AlchemyTableBlockEntity table) {
        table.setItem(4, ItemStack.EMPTY);
        table.setItem(0, pristine(GatherKind.REED, 2));
        table.setItem(1, new ItemStack(Items.NETHER_WART));
        table.setItem(2, new ItemStack(Items.GLASS_BOTTLE, 3));
        table.createMenu(0, p.getInventory(), p);
        AlchemyTableBlockEntity.tick(level, at, level.getBlockState(at), table);
        if (!table.tryStir(p)) {
            throw new IllegalStateException("no batch to stir");
        }
        table.played(p, 3);
        int n = 0;
        while (table.getItem(4).isEmpty() && n < 3000) {
            AlchemyTableBlockEntity.tick(level, at, level.getBlockState(at), table);
            n++;
        }
        return new int[] {n, table.getItem(4).getCount()};
    }

    public static String run(ServerLevel level, ServerPlayer p) {
        TalentProbe t = new TalentProbe(p, Profession.ALCHEMIST);
        BlockPos at = p.blockPosition().offset(3, 1, -2);
        t.part("brews", () -> {
            t.chance("ingredient_sense", 5, 25, 0, 3000, () -> Alchemy.batchGrade(3, 1, Alchemy.Brewer.of(p), p.getRandom()).level() < 3);
            t.chance("strong_brew", 3, 0, 30, 2000, () -> amplifier(brewed(p, PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS))) == 1);
            t.chance("clean_flask", 3, 0, 15, 4000, () -> Alchemy.cleanFlask(p));
            Item heal = BuiltInRegistries.ITEM.stream().filter(i -> i instanceof net.ledok.potions_ld.items.PercentageHealItem).findFirst().orElseThrow();
            float[] potency = new float[3];
            for (int r = 0; r < 3; r++) {
                t.rank("healing_spring", r);
                ItemStack flask = new ItemStack(heal);
                Alchemy.bake(flask, PotionGrade.PLAIN, Alchemy.Brewer.of(p), p.getRandom());
                potency[r] = PotionGrade.potency(flask);
            }
            t.rank("healing_spring", 0);
            t.ok("healing_spring", "×" + potency[0] + "/" + potency[1] + "/" + potency[2],
                Math.abs(potency[1] / potency[0] - 1.2) < 1e-3 && Math.abs(potency[2] / potency[0] - 1.4) < 1e-3);
        });
        t.part("table", () -> {
            var left = BlockRegistry.ALCHEMY_TABLE.defaultBlockState().setValue(AlchemyTableBlock.FACING, Direction.NORTH)
                .setValue(AlchemyTableBlock.CHEST_TYPE, ChestType.LEFT);
            BlockPos right = at.relative(Direction.NORTH.getClockWise());
            level.setBlock(at, left, Block.UPDATE_ALL);
            level.setBlock(right, left.setValue(AlchemyTableBlock.CHEST_TYPE, ChestType.RIGHT), Block.UPDATE_ALL);
            AlchemyTableBlockEntity table = (AlchemyTableBlockEntity) level.getBlockEntity(at);
            try {
                batch(level, p, at, table); // the first good stir writes the recipe down
                int[] known = batch(level, p, at, table);
                t.rank("alchemy_journal", 2);
                int[] faster = batch(level, p, at, table);
                t.rank("alchemy_journal", 0);
                t.is("alchemy_journal", (double) faster[0] / known[0], 0.7, 0.02);
                int usual = known[1];
                int extra = 0;
                int wrong = 0;
                t.rank("double_brew", 2);
                for (int i = 0; i < 100; i++) {
                    int n = batch(level, p, at, table)[1] - usual;
                    extra += n == 1 ? 1 : 0;
                    wrong += n < 0 || n > 1 ? 1 : 0;
                }
                t.rank("double_brew", 0);
                t.ok("double_brew", "a bottle more in " + extra + " of 100 (30)", wrong == 0 && extra >= 8 && extra <= 52);
            } finally {
                table.clearContent();
                level.setBlock(right, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        });
        t.part("mortar", () -> {
            level.setBlock(at, AlchemyContent.MORTAR.defaultBlockState(), Block.UPDATE_CLIENTS);
            MortarBlockEntity mortar = (MortarBlockEntity) level.getBlockEntity(at);
            double[] mean = new double[3];
            for (int r = 0; r < 3; r++) {
                t.rank("mortar_pestle", r);
                for (int i = 0; i < 200; i++) {
                    p.getInventory().clearContent();
                    mortar.items.set(0, new ItemStack(GatherKind.REED.drop(0), 8));
                    mortar.finish(p, 3);
                    mean[r] += p.getInventory().countItem(AlchemyContent.powder(GatherKind.REED)) / 200.0;
                }
            }
            t.rank("mortar_pestle", 0);
            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            t.is("mortar_pestle", mean[1] / mean[0], 1.1, 0.03);
            t.is("mortar_pestle", mean[2] / mean[0], 1.2, 0.03);
        });
        t.part("alembic", () -> {
            level.setBlock(at, AlchemyContent.ALEMBIC.defaultBlockState(), Block.UPDATE_CLIENTS);
            AlembicBlockEntity alembic = (AlembicBlockEntity) level.getBlockEntity(at);
            AlchemistData.of(p).takeElixirDay(-5);
            Runnable three = () -> {
                p.getInventory().clearContent();
                alembic.items.set(0, PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS));
                alembic.items.set(1, PotionContents.createItemStack(Items.POTION, Potions.STRENGTH));
                alembic.items.set(2, PotionContents.createItemStack(Items.POTION, Potions.FIRE_RESISTANCE));
            };
            three.run();
            boolean none = !alembic.elixir(p);
            t.rank("elixir_of_eternity", 1);
            alembic.finish(p, 2);
            ItemStack elixir = p.getInventory().items.stream().filter(s -> s.is(Items.POTION)).findFirst().orElse(ItemStack.EMPTY);
            int effects = 0;
            boolean times = true;
            if (!elixir.isEmpty()) {
                for (MobEffectInstance e : elixir.get(DataComponents.POTION_CONTENTS).getAllEffects()) {
                    effects++;
                    times &= e.is(MobEffects.DAMAGE_BOOST) ? e.getDuration() == 36000 : e.isInfiniteDuration();
                }
            }
            three.run();
            boolean once = !alembic.elixir(p);
            t.rank("elixir_of_eternity", 0);
            AlchemistData.of(p).takeElixirDay(-5);
            for (int i = 0; i < 3; i++) {
                alembic.items.set(i, ItemStack.EMPTY);
            }
            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            t.ok("elixir_of_eternity", effects + " effects, 30 min for strength and endless for the rest " + times + ", once a day " + once,
                none && effects == 3 && times && once);
        });
        t.part("circle", () -> {
            p.getInventory().clearContent();
            ItemStack star = new ItemStack(Items.NETHER_STAR);
            boolean none = CircleBlockEntity.plan(p, star, null) == null;
            t.rank("magnum_opus", 1);
            var opus = CircleBlockEntity.plan(p, star, null);
            t.rank("magnum_opus", 0);
            p.getInventory().add(new ItemStack(AlchemyContent.PHILOSOPHERS_STONE));
            double boils = TalentProbe.percent(1000, () -> Alchemy.batchGrade(3, 1, Alchemy.Brewer.of(p), p.getRandom()).level() < 3);
            p.getInventory().clearContent();
            t.ok("magnum_opus", "the Stone only with it, weak stirs lost beside it " + boils + "%",
                none && opus != null && opus.out().get(0).is(AlchemyContent.PHILOSOPHERS_STONE) && boils == 0);

            t.rank("metal_to_gem", 1);
            ItemStack powders = pristine(GatherKind.REED, 48);
            GatherKind kind = GatherKind.REED;
            for (GatherKind k : GatherKind.values()) { // a plant that has an essence
                if (AlchemyContent.powderKind(AlchemyContent.powder(GatherKind.REED)) != null && k != GatherKind.VITALITY
                    && CircleBlockEntity.essenceOf(AlchemyContent.powder(k)) != null) {
                    kind = k;
                    powders = pristine(k, 48);
                    break;
                }
            }
            ItemStack in = powders;
            double[] cost = new double[2];
            for (int r = 0; r < 2; r++) {
                t.rank("balance_of_elements", 2 * r);
                for (int i = 0; i < 400; i++) {
                    cost[r] += CircleBlockEntity.plan(p, in, p.getRandom()).cost() / 400.0;
                }
            }
            t.rank("balance_of_elements", 0);
            t.is("balance_of_elements", cost[1] / cost[0], 0.8, 0.03);
            int three = CircleBlockEntity.plan(p, in, null).out().get(0).getCount();
            t.rank("great_transmuter", 1);
            int four = CircleBlockEntity.plan(p, in, null).out().get(0).getCount();
            t.rank("great_transmuter", 0);
            t.ok("great_transmuter", "48 powders give " + three + "→" + four + " essences", three == 3 && four == 4);
            t.rank("solvent", 2);
            double[] back = new double[2];
            for (int r = 0; r < 2; r++) {
                t.rank("great_transmuter", r);
                for (int i = 0; i < 300; i++) {
                    var plan = CircleBlockEntity.plan(p, new ItemStack(Items.CHEST), p.getRandom());
                    back[r] += plan == null ? 0 : plan.out().stream().mapToInt(ItemStack::getCount).sum() / 300.0;
                }
            }
            t.rank("great_transmuter", 0);
            t.rank("solvent", 0);
            t.is("great_transmuter", back[1] / 8, 0.75, 0.05);
            t.is("great_transmuter", back[0] / 8, 0.6, 0.05);

            level.setBlock(at, AlchemyContent.CIRCLE.defaultBlockState(), Block.UPDATE_CLIENTS);
            CircleBlockEntity circle = (CircleBlockEntity) level.getBlockEntity(at);
            t.rank("transmuter_seal", 1);
            float[][] game = new float[3][];
            for (int k = 0; k < 3; k++) {
                circle.items.set(0, in.copy());
                CraftGame.forget(p);
                t.rank("fools_gold", k == 1 ? 2 : 0);
                t.rank("aether_crucible", k == 2 ? 2 : 0);
                circle.serverUse(p, MAIN, ItemStack.EMPTY);
                game[k] = CraftGame.running(p, at);
            }
            CraftGame.forget(p);
            for (String perk : List.of("fools_gold", "aether_crucible", "transmuter_seal", "metal_to_gem")) {
                t.rank(perk, 0);
            }
            circle.items.set(0, ItemStack.EMPTY);
            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            t.is("fools_gold", game[1][1] - game[0][1], 0.2, 1e-4);
            t.ok("aether_crucible", "runes " + game[0][0] + "→" + game[2][0], game[0][0] == 5 && game[2][0] == 3);
        });
        t.part("oils and flasks", () -> {
            Cow cow = new Cow(EntityType.COW, level);
            cow.setPos(p.getX() + 1, p.getY(), p.getZ());
            level.addFreshEntity(cow);
            int[] hits = new int[2];
            int[] poison = new int[2];
            for (int r = 0; r < 2; r++) {
                t.rank("battle_oils", 2 * r);
                t.rank("poisoner", 2 * r);
                p.setItemInHand(MAIN, new ItemStack(AlchemyContent.POISON_OIL));
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_SWORD));
                p.getMainHandItem().use(level, p, MAIN);
                p.setItemInHand(MAIN, p.getOffhandItem().copy());
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                hits[r] = WeaponOil.coat(p.getMainHandItem()).getInt("hits");
                cow.removeAllEffects();
                WeaponOil.struck(cow, level.damageSources().playerAttack(p));
                poison[r] = cow.hasEffect(MobEffects.POISON) ? cow.getEffect(MobEffects.POISON).getDuration() : 0;
            }
            t.rank("battle_oils", 0);
            t.rank("poisoner", 0);
            t.is("battle_oils", hits[1] - hits[0], 4, 0);
            t.is("poisoner", (double) poison[1] / poison[0], 1.3, 0.02);

            boolean harmed = p.addEffect(new MobEffectInstance(MobEffects.POISON, 40), p);
            p.removeEffect(MobEffects.POISON);
            t.rank("immunity", 1);
            boolean own = p.addEffect(new MobEffectInstance(MobEffects.POISON, 40), p);
            boolean foreign = p.addEffect(new MobEffectInstance(MobEffects.POISON, 40), cow);
            p.removeEffect(MobEffects.POISON);
            t.rank("immunity", 0);
            t.ok("immunity", "own poison " + harmed + "→" + own + ", another's still " + foreign, harmed && !own && foreign);

            Method splash = ThrownPotion.class.getDeclaredMethod("applySplash", Iterable.class, Entity.class);
            splash.setAccessible(true);
            cow.setPos(p.getX() + 5, p.getY(), p.getZ());
            boolean[] reached = new boolean[2];
            for (int r = 0; r < 2; r++) {
                t.rank("sprayer", r);
                cow.removeAllEffects();
                ThrownPotion flask = new ThrownPotion(level, p);
                flask.setItem(PotionContents.createItemStack(Items.SPLASH_POTION, Potions.SWIFTNESS));
                flask.setPos(p.position());
                splash.invoke(flask, List.of(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 2000)), null);
                reached[r] = cow.hasEffect(MobEffects.MOVEMENT_SPEED);
                flask.discard();
            }
            t.rank("sprayer", 0);
            p.removeEffect(MobEffects.MOVEMENT_SPEED);
            cow.discard();
            t.ok("sprayer", "a cow 5 blocks away " + reached[0] + "→" + reached[1], !reached[0] && reached[1]);
        });
        return t.report();
    }
}
