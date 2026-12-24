package com.example.mod_template.smith;

import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.WeaponOil;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.jeweler.GemLink;
import com.example.mod_template.jeweler.Jewel;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.TalentProbe;
import com.example.mod_template.registry.ModItems;
import java.lang.reflect.Method;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** In-game: the smith's talents without and with them. */
public final class SmithTalentTest {

    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    private SmithTalentTest() {
    }

    private static ItemStack baked(Item item, String kind, boolean legend, ServerPlayer p, Object... perks) {
        ItemStack piece = new ItemStack(item);
        CropQuality.writeToStack(piece, CropQuality.THREE_STARS);
        SmithPerks.bake(SmithPerksSelfTest.marked(kind, perks), piece, false, legend, p.getRandom());
        return piece;
    }

    private static double damage(ItemStack piece) {
        double sum = 0;
        for (var e : SmithPerks.modifiers(piece).modifiers()) {
            sum += e.attribute().is(Attributes.ATTACK_DAMAGE) ? e.modifier().amount() : 0;
        }
        return sum;
    }

    /** How fast a blank cools on the anvil once this smith starts striking it. */
    private static float cooling(ServerLevel level, ServerPlayer p, ForgeAnvilBlockEntity anvil, BlockPos pos) {
        SmithSelfTest.clearAnvil(anvil);
        SmithSelfTest.lay(level, p, anvil, pos, SmithSelfTest.recipeMats(Items.IRON_SWORD, 0));
        long now = level.getGameTime();
        SmithSelfTest.heatMaterialsForWeld(anvil, now);
        for (int w = 0; w < AnvilWork.WELD_HITS; w++) {
            SmithSelfTest.use(level, p, anvil, pos, new ItemStack(ModItems.FORGE_HAMMER));
        }
        ItemStack blank = anvil.work();
        if (!ForgeWork.isBlank(blank)) {
            throw new IllegalStateException("no blank");
        }
        var metal = ForgeMetalLogic.profileFor(blank);
        ForgeWork.setHeatedFlame(blank, ForgeWork.requiredFlame(blank));
        ForgeWork.setNeedsReheat(blank, false);
        ForgeMetalLogic.writeStackTemperature(blank,
            (ForgeWork.effectiveMinForgeTemp(blank, metal) + ForgeWork.effectiveMaxForgeTemp(blank, metal)) * 0.5f, now);
        SmithSelfTest.use(level, p, anvil, pos, new ItemStack(ForgeWork.requiredHammerItem(blank)));
        if (anvil.striker() == null) {
            throw new IllegalStateException("the striking did not start");
        }
        return anvil.coolPerTick();
    }

    public static String run(ServerLevel level, ServerPlayer p, ServerPlayer friend) {
        TalentProbe t = new TalentProbe(p, Profession.BLACKSMITH);
        BlockPos at = p.blockPosition().offset(-2, 1, 1);
        t.part("anvil", () -> {
            ForgeAnvilBlockEntity anvil = SmithSelfTest.placeAnvil(level, at);
            try {
                float plain = cooling(level, p, anvil, at);
                t.rank("eye_for_heat", 5);
                t.is("eye_for_heat", cooling(level, p, anvil, at) / plain, 0.8, 0.005);
                t.rank("eye_for_heat", 0);
                if (friend != null) {
                    TalentProbe.only(friend, Profession.BLACKSMITH);
                    var mine = anvil.striker();
                    friend.setItemInHand(MAIN, new ItemStack(ModItems.FORGE_HAMMER));
                    AnvilWork.use(friend.getMainHandItem(), level, at, friend, MAIN, anvil);
                    t.ok("eye_for_heat", "another smith cannot take over the blow", mine != null && mine.equals(anvil.striker()));
                    friend.getInventory().clearContent();
                }
            } finally {
                SmithSelfTest.clearAnvil(anvil);
                level.setBlock(at.relative(Direction.EAST), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            t.is("steady_hand", SmithPerks.steadied(0.5f, 3), 0.59, 1e-4);
            t.rank("forge_bellows", 2);
            t.is("forge_bellows", SmithPerks.bellowsBoost(p), 1.4, 1e-4);
            t.rank("forge_bellows", 0);
        });
        t.part("grindstone", () -> {
            int[] mended = new int[2];
            for (int r = 0; r < 2; r++) {
                ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
                sword.setDamageValue(1000);
                p.setItemInHand(MAIN, sword);
                t.rank("field_repair", 2 * r);
                SmithWorld.sharpened(p, MAIN, 3);
                mended[r] = 1000 - p.getMainHandItem().getDamageValue();
            }
            t.rank("field_repair", 0);
            t.ok("field_repair", "mends " + mended[0] + "→" + mended[1], mended[0] == 156 && mended[1] == 234);
        });
        t.part("forged pieces", () -> {
            double axe = damage(baked(Items.IRON_AXE, "weapon", false, p));
            t.is("axes_and_hammers", damage(baked(Items.IRON_AXE, "weapon", false, p, "axes_and_hammers", 1)) / axe, 1.08, 1e-4);
            double sword = damage(baked(Items.IRON_SWORD, "weapon", true, p));
            t.is("axes_and_hammers", damage(baked(Items.IRON_SWORD, "weapon", false, p, "axes_and_hammers", 1)) / sword, 1, 1e-4);
            t.is("legendary_blade", damage(baked(Items.IRON_SWORD, "weapon", true, p, "legendary_blade", 1)) / sword, 1.1, 1e-4);
            t.is("legendary_blade", damage(baked(Items.IRON_SWORD, "weapon", false, p, "legendary_blade", 1)) / sword, 1, 1e-4);
            ItemStack rare = baked(Items.IRON_SWORD, "weapon", false, p, "grand_forgemaster", 1, "rare_metal", 1);
            t.is("grand_forgemaster", damage(rare) / sword, 1.08, 1e-4);
            t.is("grand_forgemaster", rare.getMaxDamage() / 250.0, 1.15, 0.003);
            t.is("grand_forgemaster", ForgeWork.legendTriggerChance(1, true) - ForgeWork.legendTriggerChance(1, false), 0.1, 1e-4);
            t.is("damascus_steel", TalentProbe.percent(3000, () -> Jewel.damascus(baked(Items.IRON_SWORD, "weapon", false, p, "damascus_steel", 2))), 25, 4);
            if (GemLink.on()) {
                double usual = TalentProbe.percent(4000, () -> GemLink.sockets(baked(Items.IRON_CHESTPLATE, "armor", false, p)) == 2);
                double spikes = TalentProbe.percent(4000, () -> GemLink.sockets(baked(Items.IRON_CHESTPLATE, "armor", false, p, "spikes", 1)) == 2);
                t.is("spikes", spikes - usual, 4, 2.2);
            }
            t.is("spikes", SmithPerks.fieldRepairShare(1) / SmithPerks.fieldRepairShare(0), 1.25, 1e-4);
            t.is("fireproof", SmithPerks.scorchFactor(SmithPerksSelfTest.marked("armor", "fireproof", 2)), 0.7, 1e-4);
        });
        t.part("in a fight", () -> {
            Zombie zombie = new Zombie(EntityType.ZOMBIE, level);
            zombie.setPos(p.position());
            var blow = level.damageSources().playerAttack(p);
            p.setItemInHand(MAIN, baked(Items.IRON_SWORD, "weapon", false, p));
            double none = TalentProbe.percent(1000, () -> SmithCombat.hurt(zombie, blow, 10) > 10.01f);
            p.setItemInHand(MAIN, baked(Items.IRON_SWORD, "weapon", false, p, "keen_edge", 3));
            double keen = TalentProbe.percent(3000, () -> Math.abs(SmithCombat.hurt(zombie, blow, 10) - 13.5f) < 0.01f);
            t.ok("keen_edge", String.format(java.util.Locale.ROOT, "%.1f→%.1f%% (9)", none, keen), none == 0 && Math.abs(keen - 9) < 2.7);

            float[] healed = new float[2];
            for (int r = 0; r < 2; r++) {
                p.setItemInHand(MAIN, r == 0 ? baked(Items.IRON_SWORD, "weapon", false, p)
                    : baked(Items.IRON_SWORD, "weapon", false, p, "blood_on_steel", 1));
                p.setHealth(5);
                SmithCombat.lifeSteal(zombie, blow, 10);
                healed[r] = p.getHealth() - 5;
            }
            p.setHealth(p.getMaxHealth());
            t.ok("blood_on_steel", "10 damage heals " + healed[0] + "→" + healed[1], healed[0] == 0 && Math.abs(healed[1] - 0.4f) < 0.01f);

            float[] shot = new float[2];
            for (int r = 0; r < 2; r++) {
                t.rank("bows_and_crossbows", 2 * r);
                ItemStack bow = new ItemStack(Items.BOW);
                Arrow arrow = new Arrow(level, p, new ItemStack(Items.ARROW), bow);
                SmithCombat.recordShot(p, arrow, bow);
                shot[r] = SmithCombat.hurt(zombie, level.damageSources().arrow(arrow, p), 10);
            }
            t.rank("bows_and_crossbows", 0);
            t.is("bows_and_crossbows", shot[1] / shot[0], 1.14, 1e-3);

            int[] hits = new int[2];
            for (int r = 0; r < 2; r++) {
                p.setItemInHand(MAIN, new ItemStack(AlchemyContent.POISON_OIL));
                p.setItemInHand(InteractionHand.OFF_HAND, r == 0 ? baked(Items.IRON_SWORD, "weapon", false, p)
                    : baked(Items.IRON_SWORD, "weapon", false, p, "poison_groove", 2));
                p.getMainHandItem().use(level, p, MAIN);
                hits[r] = WeaponOil.coat(p.getOffhandItem()).getInt("hits");
            }
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            t.is("poison_groove", hits[1] - hits[0], 6, 0);

            Method worn = Player.class.getDeclaredMethod("hurtCurrentlyUsedShield", float.class);
            worn.setAccessible(true);
            t.chance("shieldbearer", 2, 0, 30, 1000, () -> {
                ItemStack shield = new ItemStack(Items.SHIELD);
                p.setItemInHand(MAIN, shield);
                p.startUsingItem(MAIN);
                try {
                    worn.invoke(p, 5f);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
                boolean spared = shield.getDamageValue() == 0;
                p.stopUsingItem();
                return spared;
            });
            zombie.discard();
        });
        if (friend != null) {
            t.part("armor_field_repair", () -> {
                SmithData.of(p).repairs.clear(); // the hour's mends of earlier runs in this world
                int[] left = new int[2];
                for (int r = 0; r < 2; r++) {
                    ItemStack chest = new ItemStack(Items.DIAMOND_CHESTPLATE);
                    chest.setDamageValue(400);
                    friend.setItemSlot(EquipmentSlot.CHEST, chest);
                    p.setItemInHand(MAIN, new ItemStack(Items.IRON_INGOT, 3));
                    t.rank("armor_field_repair", 2 * r);
                    SmithWorld.fieldRepair(p, friend);
                    left[r] = friend.getItemBySlot(EquipmentSlot.CHEST).getDamageValue();
                }
                t.rank("armor_field_repair", 0);
                friend.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                t.ok("armor_field_repair", "another player's chestplate: worn " + left[0] + "→" + left[1] + ", one ingot spent "
                    + (p.getMainHandItem().getCount() == 2), left[0] == 400 && left[1] == 400 - Math.round(528 * 0.3f)
                    && p.getMainHandItem().getCount() == 2);
            });
        }
        return t.report();
    }

}
