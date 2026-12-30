package com.example.mod_template.alchemy.ether;

import com.example.mod_template.alchemy.AlchemistData;
import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.OilKind;
import com.example.mod_template.alchemy.PotionGrade;
import com.example.mod_template.alchemy.WeaponOil;
import com.example.mod_template.alchemy.formula.Atlas;
import com.example.mod_template.alchemy.formula.Catalyst;
import com.example.mod_template.alchemy.formula.ElixirEffects;
import com.example.mod_template.alchemy.formula.ElixirItem;
import com.example.mod_template.alchemy.formula.ElixirRules;
import com.example.mod_template.alchemy.formula.Formula;
import com.example.mod_template.alchemy.formula.Secrets;
import com.example.mod_template.alchemy.formula.Sparks;
import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.profession.Deed;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.ledok.potions_ld.blocks.entity.AlchemyTableBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Dev-only, a part of the alchemist's check in the game: the ethers, the elixirs, the secrets and the fused oils. */
public final class EtherCheck {

    private EtherCheck() {
    }

    public static boolean run(ServerLevel level, ServerPlayer p, AlchemyTableBlockEntity table, BlockPos tp, List<String> out) {
        boolean ok = true;
        p.removeAllEffects();
        p.getInventory().clearContent();

        // a wisp fills its two bottles while the eye is on it, an elder one three and a whisper
        AlchemistData.Search search = AlchemistData.of(p).search();
        p.getInventory().add(new ItemStack(Items.GLASS_BOTTLE, 8));
        int bottles = Deed.ETHERS.count(p);
        List<EtherWisp> swarm = EtherWorld.call(level, tp.above(2), Ether.FROST, 60, false);
        EtherWisp one = swarm.get(0);
        for (int i = 0; i < 3 * EtherWisp.BOTTLE_TICKS && !one.isRemoved(); i++) {
            one.drawn(p);
        }
        int frost = p.getInventory().countItem(EtherContent.flask(Ether.FROST));
        int drawn = Deed.ETHERS.count(p) - bottles;
        int springs = Deed.SPRINGS.count(p);
        search.seek(0);
        EtherWisp old = EtherWorld.call(level, tp.above(2), Ether.SOUL, 60, true).get(0);
        for (int i = 0; i < 4 * EtherWisp.BOTTLE_TICKS && !old.isRemoved(); i++) {
            old.drawn(p);
        }
        int soul = p.getInventory().countItem(EtherContent.flask(Ether.SOUL));
        int heard = Integer.bitCount(search.hints(0));
        int empty = p.getInventory().countItem(Items.GLASS_BOTTLE);
        // then the elder leads on, waits for the one it leads, and where it stops there is a spring with wisps of its own
        boolean led = old.leads();
        boolean waited = led;
        Vec3 stood = p.position();
        Vec3 left = old.position();
        for (int i = 0; i < 6000 && old.leads(); i++) {
            old.tick();
            if (i > 400 && i % 5 == 0) { // for the first twenty seconds nobody follows
                p.setPos(old.position());
            } else if (i == 400) {
                waited = old.leads() && old.position().distanceTo(left) < 40;
            }
        }
        boolean spring = old.spring();
        List<EtherWisp> round = level.getEntitiesOfClass(EtherWisp.class, old.getBoundingBox().inflate(14), EtherWisp::free);
        double far = old.position().distanceTo(left);
        p.setPos(stood);
        level.getEntitiesOfClass(EtherWisp.class, p.getBoundingBox().inflate(160)).forEach(EtherWisp::discard);
        ok &= say(out, "trail: led " + led + ", waited " + waited + ", went " + Math.round(far) + ", spring " + spring + " with " + round.size(),
            led && waited && spring && round.size() >= EtherWorld.SPRING);
        ok &= say(out, "wisps: " + swarm.size() + " came, " + frost + " bottles of one, " + soul + " of an elder, hints " + heard + ", empty left " + empty,
            swarm.size() >= 3 && frost == 2 && soul == 3 && heard == 1 && empty == 3 && one.isRemoved() && old.isRemoved());

        springs = Deed.SPRINGS.count(p) - springs;
        ok &= say(out, "counted: " + drawn + " bottles, " + springs + " springs", drawn == 2 && springs == 1);

        // every catalyst of the pack does something, and what it says
        int dead = 0;
        StringBuilder wrong = new StringBuilder();
        for (Catalyst c : Catalyst.present()) {
            Holder<Attribute> at = Ether.attribute(c.attribute());
            AttributeInstance mine = p.getAttribute(at);
            double before = mine == null ? 0 : mine.getValue();
            p.addEffect(new MobEffectInstance(ElixirEffects.catalyst(c), 100, 4));
            double after = mine == null ? 0 : mine.getValue();
            p.removeEffect(ElixirEffects.catalyst(c));
            // a share of nothing is nothing: armour and a bow's damage need the thing itself on
            boolean bare = before == 0 && (c.attribute().getNamespace().equals("minecraft") || c.attribute().getPath().equals("damage"));
            if (mine == null || !(after > before || bare) || Math.abs(mine.getValue() - before) > 1e-6) {
                dead++;
                wrong.append(' ').append(c.id()).append(mine == null ? "(none)" : "(" + before + "->" + after + ")");
            }
        }
        ok &= say(out, "catalysts: " + Catalyst.present().size() + " here, idle " + dead + wrong, Catalyst.present().size() >= 7 && dead == 0);

        // an elixir from the table: laid out from the book, brewed by itself, drunk, driven out by another
        for (int i = 0; i < 5; i++) {
            table.setItem(i, ItemStack.EMPTY);
        }
        p.getInventory().clearContent();
        Formula f = new Formula(Ether.EARTH, GatherKind.RESIN, Catalyst.IRON, Catalyst.CARROT);
        p.getInventory().add(EtherContent.flask(Ether.EARTH, 2).copyWithCount(3));
        ItemStack powder = new ItemStack(AlchemyContent.powder(GatherKind.RESIN), 2);
        HerbQuality.writeToStack(powder, HerbQuality.PRISTINE);
        p.getInventory().add(powder);
        p.getInventory().add(new ItemStack(Items.IRON_NUGGET));
        p.getInventory().add(new ItemStack(Items.GOLDEN_CARROT));
        table.layOut(p, f.id(), false);
        boolean laid = !table.getItem(0).isEmpty() && !table.getItem(3).isEmpty() && p.getInventory().isEmpty();
        table.leaveToTable(p);
        for (int i = 0; i < 2400 && !(table.getItem(0).isEmpty() && table.brewing() == null); i++) {
            AlchemyTableBlockEntity.tick(level, tp, level.getBlockState(tp), table);
        }
        ItemStack made = table.getItem(4).copy();
        table.setItem(4, ItemStack.EMPTY);
        boolean brewed = made.getCount() == 3 && f.equals(ElixirItem.formula(made)) && PotionGrade.read(made) == PotionGrade.PLAIN;
        double health = p.getMaxHealth();
        ItemStack best = ElixirItem.make(f, 3, 1f);
        best.finishUsingItem(level, p);
        double raised = p.getMaxHealth() / health;
        boolean first = p.hasEffect(ElixirEffects.catalyst(Catalyst.CARROT)) && p.hasEffect(ElixirEffects.ether(Ether.EARTH)) && Math.abs(raised - 1.08) < 0.005;
        ElixirItem.make(new Formula(Ether.AIR, GatherKind.HERB, Catalyst.SUGAR, null), 0, 1f).finishUsingItem(level, p);
        boolean alone = !p.hasEffect(ElixirEffects.catalyst(Catalyst.CARROT)) && !p.hasEffect(ElixirEffects.ether(Ether.EARTH))
            && p.hasEffect(ElixirEffects.ether(Ether.AIR)) && Math.abs(p.getMaxHealth() - health) < 1e-6;
        ElixirItem.clear(p);
        ok &= say(out, "elixir: laid out " + laid + ", brewed " + brewed + " (" + made.getHoverName().getString() + " × " + made.getCount() + "), health ×"
            + Math.round(raised * 100) / 100.0 + ", one at a time " + alone, laid && brewed && first && alone);

        // the server's rules reach the bottle and the drinker, and are taken back
        ElixirRules.set(50, 4);
        ItemStack half4 = ElixirItem.make(f, 3, 1f);
        half4.finishUsingItem(level, p);
        double halved = p.getMaxHealth() / health;
        MobEffectInstance short4 = p.getEffect(ElixirEffects.ether(Ether.EARTH));
        boolean brief = short4 != null && short4.getDuration() == 4 * 1200;
        ElixirItem.clear(p);
        ElixirRules.set(ElixirRules.STRENGTH, ElixirRules.MINUTES);
        ok &= say(out, "rules: at half strength health ×" + Math.round(halved * 1000) / 1000.0 + ", four minutes " + brief,
            Math.abs(halved - 1.04) < 0.005 && brief && Math.abs(p.getMaxHealth() - health) < 1e-6);

        // the secrets of this world are 27 different ones; a try answers, the right one is told apart and sealed
        Secrets secrets = Secrets.get(p.server);
        Set<String> all = new HashSet<>();
        for (int n = 0; n < Secrets.NAMED; n++) {
            all.add(secrets.formula(n).id().toString());
        }
        search.seek(4);
        Formula secret = secrets.formula(4);
        Catalyst other = Catalyst.present().stream().filter(c -> c != secret.first() && c != secret.second()).findFirst().orElseThrow();
        Secrets.tried(p, new Formula(secret.ether(), secret.powder(), secret.first(), other).id());
        String answer = search.tries().isEmpty() ? "none" : search.tries().get(0);
        ItemStack bottle = Secrets.reveal(p.server, secret.id(), ElixirItem.make(secret, 1, 1f));
        Secrets.tried(p, secret.id());
        boolean solved = search.solved().contains(4) && ElixirItem.secret(bottle) == 4 && search.sought() == -1;
        bottle.finishUsingItem(level, p);
        boolean feather = Sparks.has(p, Ether.AIR) && Sparks.fall(p, 10) == 5f;
        ElixirItem.clear(p);
        ok &= say(out, "secrets: " + all.size() + " different, a try answered " + answer.substring(answer.indexOf('|') + 1) + ", solved " + solved + ", spark " + feather,
            all.size() == Secrets.NAMED && answer.endsWith("|1+") && solved && feather);

        // the atlas: each catalyst counts once for an ether, all of them set its stone, and it is kept with the rest
        AlchemistData mine = AlchemistData.of(p);
        mine.atlas().clear();
        int fresh = 0;
        int half = 0;
        List<Catalyst> stuffs = Catalyst.present();
        for (int i = 0; i < 2 * stuffs.size(); i++) {
            fresh += Atlas.brewed(p, new Formula(Ether.EARTH, i % 2 == 0 ? GatherKind.HERB : GatherKind.MOSS, stuffs.get(i / 2), null)) ? 1 : 0;
            half = i == stuffs.size() ? Atlas.step(p, Ether.EARTH) : half;
        }
        var kept = AlchemistData.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, mine)
            .flatMap(t -> AlchemistData.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, t)).getOrThrow();
        boolean stone = Atlas.stones(p) == 1 << Ether.EARTH.ordinal();
        boolean counted = Deed.LEARNED.count(p) >= 1 && Deed.SECRETS.count(p) >= search.solved().size();
        ok &= say(out, "atlas: " + fresh + " of " + stuffs.size() + " new, half-way step " + half + ", stone " + stone + ", kept " + kept.atlas().size() + ", counted " + counted,
            counted && fresh == stuffs.size() && half == Atlas.FEARLESS && stone && kept.atlas().equals(mine.atlas()));
        mine.atlas().clear();

        // the oils of the schools: a swordsman without power still strikes harder, and burns no one
        BlockPos at = tp.offset(9, 0, 3);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                level.setBlock(at.offset(x, -1, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        StringBuilder fused = new StringBuilder();
        boolean all7 = true;
        for (net.minecraft.world.item.Item oil : AlchemyContent.oils()) {
            Ether ether = OilKind.of(((WeaponOil) oil).kind()).ether();
            if (ether == null) {
                continue;
            }
            float bare = strike(level, p, at, ItemStack.EMPTY);
            ItemStack rub = new ItemStack(oil);
            PotionGrade.write(rub, PotionGrade.PERFECT);
            float oiled = strike(level, p, at, rub);
            boolean more = oiled > bare + 0.5f && oiled < bare + 6f;
            all7 &= more;
            fused.append(' ').append(ether.id()).append(" +").append(Math.round((oiled - bare) * 10) / 10.0).append(more ? "" : " FAIL");
        }
        SchoolPower.lend(p);
        Holder<Attribute> fire = Ether.attribute(Ether.FIRE.power());
        boolean gone = fire == null || p.getAttribute(fire) == null || p.getAttribute(fire).getModifiers().stream().noneMatch(m -> m.id().getPath().equals("lent_power"));
        ok &= say(out, "fused oils:" + fused + ", what was lent is taken back " + gone, all7 && gone);

        p.getInventory().clearContent();
        p.removeAllEffects();
        return ok;
    }

    /** What a golem loses to one blow of an iron sword of ten, with this oil on it. */
    private static float strike(ServerLevel level, ServerPlayer p, BlockPos at, ItemStack oil) {
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_SWORD));
        p.setItemInHand(InteractionHand.MAIN_HAND, oil);
        if (!oil.isEmpty()) {
            WeaponOil.rub(p, InteractionHand.MAIN_HAND);
        }
        p.setItemInHand(InteractionHand.MAIN_HAND, p.getOffhandItem());
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        // the weapon's stats reach the player on its next tick: written here by hand
        ItemStack sword = p.getMainHandItem();
        sword.forEachModifier(net.minecraft.world.entity.EquipmentSlot.MAINHAND, (a, m) -> {
            AttributeInstance i = p.getAttribute(a);
            if (i != null) {
                i.removeModifier(m.id());
                i.addTransientModifier(m);
            }
        });
        SchoolPower.lend(p);
        rested();
        IronGolem golem = EntityType.IRON_GOLEM.create(level);
        golem.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        golem.setNoAi(true);
        level.addFreshEntity(golem);
        float before = golem.getHealth();
        ((LivingEntity) golem).hurt(level.damageSources().playerAttack(p), 10f);
        float lost = before - golem.getHealth();
        boolean burns = golem.isOnFire();
        golem.discard();
        sword.forEachModifier(net.minecraft.world.entity.EquipmentSlot.MAINHAND, (a, m) -> {
            AttributeInstance i = p.getAttribute(a);
            if (i != null) {
                i.removeModifier(m.id());
            }
        });
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return burns ? -1 : lost;
    }

    /** The library fuses once a second for a striker: here all the blows fall in one tick. */
    private static void rested() {
        for (var field : LivingEntity.class.getDeclaredFields()) {
            if (field.getName().contains("FUSE_COOLDOWN")) {
                try {
                    field.setAccessible(true);
                    ((java.util.Map<?, ?>) field.get(null)).clear();
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
    }

    private static boolean say(List<String> out, String what, boolean ok) {
        out.add(what + (ok ? " ok" : " FAIL"));
        return ok;
    }
}
