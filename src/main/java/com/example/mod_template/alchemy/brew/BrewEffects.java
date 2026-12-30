package com.example.mod_template.alchemy.brew;

import com.example.mod_template.alchemy.ether.Ether;
import com.example.mod_template.registry.ModSounds;
import java.util.List;
import net.ledok.potions_ld.blocks.AlchemyTableBlock;
import net.ledok.potions_ld.blocks.entity.AlchemyTableBlockEntity;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The live side of one alchemy table on a client: the movements that run from one moment to the next (the pot rising and
 * tilting, the ladle, the bellows), the steam, the bubbles and the quiet boiling. Only looked at; it changes nothing.
 */
public final class BrewEffects {

    /** A value that glides, with its last tick's place for the frames between. */
    public static final class Glide {
        private float was;
        private float now;

        private void to(float target, float share) {
            was = now;
            now += (target - now) * share;
        }

        public float at(float partial) {
            return Mth.lerp(partial, was, now);
        }
    }

    /** How long an ingredient flies from the table's edge into the pot, in ticks. */
    public static final int FLIGHT = 8;

    /** By this tick of a brew what was in the jug is in the pot. */
    private static final int POURED = 14;

    /** So long after a batch is done its new seal is pressed into the page. */
    public static final int STAMP = 26;
    private static final int[] WAX = {0xD8564A, 0xCCD4DE, 0xF4C850};

    private final AlchemyTableBlockEntity table;
    /** The pot off its fire (0 stands, 1 hangs over the bottles), its tilt, and over which bottle it hangs. */
    public final Glide lift = new Glide();
    public final Glide tilt = new Glide();
    public final Glide over = new Glide();
    /** Turns of the ladle, in radians, growing clockwise. */
    public final Glide ladle = new Glide();
    /** How fast the liquid still goes round. */
    public final Glide swirl = new Glide();
    public final Glide heat = new Glide();
    /** How full the pot is. */
    public final Glide level = new Glide();
    public final Glide page = new Glide();
    /** The fire takes the colour of the ether over it: 0 a plain flame, 1 all of it dyed. */
    public final Glide dye = new Glide();
    /** The ether that dyes it, kept while the flame dies down; null under a calm brew. */
    @org.jetbrains.annotations.Nullable
    private Ether flame;
    private float ladleTo;
    private int pages;
    /** The colour of the liquid as it was drawn last. */
    public int tint = 0x3F76E4;
    /** The colour of what was thrown in last. */
    public int crumb = 0xC8A070;

    private int thrownAt = -100;
    private int strokeAt = -100;
    private int pumpAt = -100;
    private int wordAt = -100;
    private int step = -1;
    private boolean brewed;
    private boolean stamped;
    private boolean golden;
    private float glow;

    public BrewEffects(AlchemyTableBlockEntity table) {
        this.table = table;
    }

    /** 1 at the moment a perfect brew is done, then fading. */
    public float glow() {
        return glow;
    }

    public void tick() {
        Level world = table.getLevel();
        if (world == null) {
            return;
        }
        HandBrew h = table.hand();
        boolean self = h == null && table.brewing() != null;
        RandomSource r = world.random;
        HandBrew.Phase phase = h == null ? null : h.phase();
        boolean pours = phase == HandBrew.Phase.POUR;
        flame(world, r, h, self);
        lift.to(pours ? 1f : 0f, 0.22f);
        tilt.to(pours && h.pouring() ? 1f : 0f, 0.35f);
        over.to(pours ? h.bottle() : 0f, 0.30f);
        heat.to(h != null ? pours ? 0.10f : h.heat() : self ? 0.45f : 0f, 0.25f);
        float full = h == null ? self ? 0.85f : 0f : pours
            ? 0.95f * (1f - (h.bottle() + Math.min(1f, h.fill())) / Math.max(1, h.plan.bottles()))
            : h.time() < 5 && !table.allIn() ? 0f : 0.74f + 0.22f * h.thrown() / Math.max(1f, h.plan.firstThrows() + throwsLeft(h));
        level.to(full, 0.16f);
        if (self) {
            ladleTo += 0.02f;
        }
        ladle.to(ladleTo, 0.28f);
        swirl.to(0f, 0.05f);
        page.to(pages, 0.25f);
        glow = Math.max(0f, glow - 0.02f);

        if (h != null) {
            hands(world, h, r);
        } else {
            thrownAt = strokeAt = pumpAt = wordAt = -100;
            step = -1;
        }
        stamp(world, r);
        if (h == null && !self) {
            if (brewed && glow > 0.9f) {
                sparks(world, r, 26);
            }
            brewed = false;
            return;
        }
        brewed = true;
        if (lift.now < 0.2f && level.now > 0.2f) {
            boil(world, r, heat.now);
            if (h != null) {
                temper(world, r, h);
            }
        }
    }

    /** The flame under an ether turns to its colour as it goes into the pot, and goes out in that colour. */
    private void flame(Level world, RandomSource r, HandBrew h, boolean self) {
        Ether now = h != null ? h.plan.temper().ether() : self ? BrewSteps.temper(table.brewing().value()).ether() : null;
        boolean in = now != null && (h == null || h.time() > POURED);
        if (in && flame != now) {
            flame = now;
            if (h != null && h.time() < POURED + 20) { // seen as it happens: a breath of the ether from under the pot
                for (int i = 0; i < 14; i++) {
                    Vec3 at = onRim(i * Math.PI / 7, 5.4, 16.8 + r.nextDouble());
                    world.addParticle(StationEffects.dust(i % 3 == 0 ? now.core() : now.color(), 0.5f), at.x, at.y, at.z, 0, 0.04, 0);
                }
            }
        } else if (now == null && (h != null || self || heat.now < 0.03f)) {
            flame = null;
        }
        dye.to(in || h == null && !self && flame != null ? 1f : 0f, 0.14f);
    }

    /** The ether whose colour the flame has; null under a calm brew. */
    @org.jetbrains.annotations.Nullable
    public Ether flame() {
        return flame;
    }

    /** The ether shows what it is like: motes of its colour over the pot, each kind moving in its own way. */
    private void temper(Level world, RandomSource r, HandBrew h) {
        Ether ether = h.plan.temper().ether();
        if (ether == null || h.phase() == HandBrew.Phase.FILL) {
            return;
        }
        int t = h.time();
        float rim = potRim();
        switch (ether) {
            case FIRE -> { // tongues along the rim
                if (r.nextInt(5) == 0) {
                    Vec3 at = onRim(r.nextDouble() * Math.PI * 2, 4.4, rim + 0.4);
                    world.addParticle(ParticleTypes.SMALL_FLAME, at.x, at.y, at.z, 0, 0.012, 0);
                }
            }
            case FROST -> { // hoarfrost falls off it
                if (r.nextInt(6) == 0) {
                    Vec3 at = onRim(r.nextDouble() * Math.PI * 2, 5.4, rim + 0.2);
                    world.addParticle(r.nextInt(3) == 0 ? ParticleTypes.SNOWFLAKE : StationEffects.dust(ether.core(), 0.35f), at.x, at.y, at.z, 0, -0.02, 0);
                }
            }
            case AIR -> { // a little whirlwind
                if (t % 2 == 0) {
                    double way = t * 0.55;
                    Vec3 at = onRim(way, 1.6 + (t % 24) * 0.11, rim + (t % 24) * 0.22);
                    world.addParticle(StationEffects.dust(t % 4 == 0 ? ether.core() : ether.color(), 0.32f), at.x, at.y, at.z, 0, 0.01, 0);
                }
            }
            case EARTH -> { // heavy grains hop and fall back
                if (r.nextInt(6) == 0) {
                    Vec3 at = inPot(r, 3f, surface() + 0.8f);
                    world.addParticle(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK,
                        net.minecraft.world.level.block.Blocks.PACKED_MUD.defaultBlockState()), at.x, at.y, at.z, 0, 0.05, 0);
                }
            }
            case WATER -> { // rings go out and come back, as the strokes do
                if (t % 10 == 0) {
                    for (int i = 0; i < 6; i++) {
                        Vec3 at = onRim(i * Math.PI / 3 + t * 0.1, 1 + t / 10 % 3 * 1.1, surface() + 0.3);
                        world.addParticle(StationEffects.dust(i % 2 == 0 ? ether.core() : ether.color(), 0.3f), at.x, at.y, at.z, 0, 0, 0);
                    }
                }
            }
            case LIFE -> { // green sparks climb out
                if (r.nextInt(7) == 0) {
                    Vec3 at = inPot(r, 3.2f, surface() + 1f);
                    world.addParticle(r.nextInt(3) == 0 ? ParticleTypes.HAPPY_VILLAGER : StationEffects.dust(ether.color(), 0.4f), at.x, at.y, at.z, 0, 0.03, 0);
                }
            }
            case ARCANE -> { // two lights that go round each other, now one way and now the other
                if (t % 2 == 0) {
                    double way = Math.sin(t * 0.045) * 7;
                    for (int i = 0; i < 2; i++) {
                        Vec3 at = onRim(way + i * Math.PI, 3.4, rim + 1.4 + Math.sin(t * 0.11 + i * 2) * 0.7);
                        world.addParticle(StationEffects.dust(i == 0 ? ether.color() : ether.core(), 0.38f), at.x, at.y, at.z, 0, 0, 0);
                    }
                }
            }
            case STORM -> { // a crackle from rim to rim
                if (r.nextInt(14) == 0) {
                    double way = r.nextDouble() * Math.PI * 2;
                    for (int i = 0; i <= 6; i++) {
                        double across = 4.4 - i * 8.8 / 6;
                        Vec3 at = onRim(way, across, rim + 0.4 + Math.sin(i * Math.PI / 6) * 2 + (r.nextDouble() - 0.5) * 0.8);
                        world.addParticle(i % 3 == 0 ? ParticleTypes.ELECTRIC_SPARK : StationEffects.dust(ether.core(), 0.32f), at.x, at.y, at.z, 0, 0, 0);
                    }
                }
            }
            case SOUL -> { // pale tongues from under the pot, and more of them when they feed
                boolean fed = h.turnedAt() >= 0 && t - h.turnedAt() < 14 && h.turn() > 0;
                if (r.nextInt(fed ? 1 : 9) == 0) {
                    Vec3 at = onRim(r.nextDouble() * Math.PI * 2, 5.2, fed ? 16.6 : rim);
                    world.addParticle(fed ? ParticleTypes.SOUL_FIRE_FLAME : StationEffects.dust(ether.color(), 0.4f), at.x, at.y, at.z, 0, fed ? 0.03 : 0.015, 0);
                }
            }
        }
    }

    /** A place so far from the middle of the pot, at this height of the model. */
    private Vec3 onRim(double way, double far, double y) {
        return at(BrewParts.POT_X + Math.cos(way) * far, y, BrewParts.POT_Z + Math.sin(way) * far);
    }

    /** A new seal on the page: a knock, and crumbs of its wax. */
    private void stamp(Level world, RandomSource r) {
        boolean due = table.stamped() && table.sinceFinished() >= STAMP;
        if (due && !stamped && table.sinceFinished() < STAMP + 20) {
            Vec3 at = at(8.7, 17.4, 2.4);
            world.playLocalSound(at.x, at.y, at.z, ModSounds.get("brew.stamp"), SoundSource.BLOCKS, 0.9f, 1f, false);
            int wax = WAX[Mth.clamp(table.seal(), 1, WAX.length) - 1];
            for (int i = 0; i < 9; i++) {
                double a = i * Math.PI * 2 / 9;
                world.addParticle(new DustParticleOptions(new Vector3f((wax >> 16 & 255) / 255f, (wax >> 8 & 255) / 255f, (wax & 255) / 255f), 0.45f),
                    at.x + Math.cos(a) * 0.06, at.y, at.z + Math.sin(a) * 0.06, Math.cos(a) * 0.05, 0.02 + r.nextFloat() * 0.03, Math.sin(a) * 0.05);
            }
        }
        stamped = due;
    }

    private static int throwsLeft(HandBrew h) {
        int n = 0;
        for (BrewPlan.Task t : h.plan.tasks()) {
            n += t.kind() == BrewPlan.Kind.THROW ? 1 : 0;
        }
        return n;
    }

    /** What the hands have just done, seen for the first time. */
    private void hands(Level world, HandBrew h, RandomSource r) {
        if (h.thrownAt() != thrownAt && h.time() - h.thrownAt() >= FLIGHT) { // it has flown over and falls in
            if (h.time() - h.thrownAt() < FLIGHT + 6) {
                crumbs(world, r, h.thrown() - 1);
                swirl.now = Math.max(swirl.now, 0.3f);
            }
            thrownAt = h.thrownAt();
        }
        if (h.strokeAt() != strokeAt) {
            if (h.strokeAt() >= 0) {
                ladleTo += h.strokeRight() ? Mth.PI : -Mth.PI;
                swirl.now = (h.strokeRight() ? 1f : -1f) * (h.strokeGood() ? 1f : 0.5f);
            }
            strokeAt = h.strokeAt();
        }
        if (h.pumpAt() != pumpAt) {
            if (h.pumpAt() >= 0) {
                embers(world, r);
            }
            pumpAt = h.pumpAt();
        }
        if (h.wordAt() != wordAt && h.word() != null) {
            switch (h.word()) {
                case WRONG_WAY, BOILS_OVER -> smoke(world, r, h.word() == HandWord.BOILS_OVER ? 14 : 6);
                case CORKED -> cork(world, r, h.bottle() - 1);
                case PERFECT -> sparks(world, r, 4);
                case GOLDEN -> burst(world, r);
                case MENDED -> mend(world);
                default -> { }
            }
            wordAt = h.wordAt();
        }
        boolean gold = h.goldAge() >= 0f;
        if (gold && !golden) { // heard before it is seen
            Vec3 at = at(BrewParts.POT_X, 20, BrewParts.POT_Z);
            world.playLocalSound(at.x, at.y, at.z, ModSounds.get("brew.perfect"), SoundSource.BLOCKS, 0.35f, 1.8f, false);
        }
        golden = gold;
        int now = h.phase().ordinal() * 100 + h.turn() * 10 + (h.open() == null ? 0 : 1 + h.plan.tasks().indexOf(h.open()));
        if (now != step) {
            if (step >= 0) {
                pages++;
            }
            step = now;
        }
        glow = h.phase() == HandBrew.Phase.POUR && h.grade() == 3 ? 1f : glow;
    }

    private void boil(Level world, RandomSource r, float heat) {
        if (r.nextFloat() < 0.10f + heat * 0.8f) {
            Vec3 at = inPot(r, 3.5f, surface());
            world.addParticle(ParticleTypes.BUBBLE_POP, at.x, at.y + 0.01, at.z, 0, 0.01 + heat * 0.02, 0);
        }
        if (r.nextFloat() < 0.03f + heat * 0.08f) {
            Vec3 at = inPot(r, 2.8f, surface() + 1);
            world.addParticle(colour(0.5f), at.x, at.y, at.z, 0, 0.02, 0);
        }
        HandBrew h = table.hand();
        if (h != null && h.foam() > 0.75f && r.nextInt(3) == 0) {
            Vec3 at = inPot(r, 5f, potRim() + 0.5f);
            world.addParticle(ParticleTypes.SMOKE, at.x, at.y, at.z, 0, 0.02, 0);
        }
        if (r.nextFloat() < 0.04f + heat * 0.10f) {
            Vec3 at = at(BrewParts.POT_X, 20, BrewParts.POT_Z);
            world.playLocalSound(at.x, at.y, at.z, ModSounds.get("brew.bubble"), SoundSource.BLOCKS, 0.12f + 0.3f * heat, 0.7f + 0.5f * r.nextFloat(), false);
        }
    }

    /** The height of the liquid, in pixels of the table's model. */
    public float surface() {
        return potFloor() + (potRim() - potFloor() - 0.5f) * level.now;
    }

    public boolean iron() {
        return table.getBlockState().getValue(AlchemyTableBlock.HAS_SPEED_UPGRADE);
    }

    public float potFloor() {
        return 17.6f;
    }

    public float potRim() {
        return iron() ? 21.5f : 21f;
    }

    /** A speck in the potion's colour; it stays over the pot (the game's own effect swirls drift off, into the brewer's eyes). */
    private ParticleOptions colour(float size) {
        return new DustParticleOptions(new Vector3f((tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f, (tint & 255) / 255f), size);
    }

    private Vec3 at(double x, double y, double z) {
        return BrewParts.toWorld(x, y, z, table.getBlockPos(), table.getBlockState().getValue(AlchemyTableBlock.FACING));
    }

    private Vec3 inPot(RandomSource r, float radius, float y) {
        double a = r.nextDouble() * Math.PI * 2;
        double d = Math.sqrt(r.nextDouble()) * radius;
        return at(BrewParts.POT_X + Math.cos(a) * d, y, BrewParts.POT_Z + Math.sin(a) * d);
    }

    private void crumbs(Level world, RandomSource r, int index) {
        boolean falls = !thrown(index).isEmpty();
        for (int i = 0; i < 18; i++) { // a crown of drops, and a puff of what fell in
            double a = i * Math.PI * 2 / 18 + r.nextDouble() * 0.3;
            double out = 1.4 + r.nextDouble() * 1.6;
            Vec3 at = at(BrewParts.POT_X + Math.cos(a) * out, surface() + 0.4 + r.nextDouble() * 1.8, BrewParts.POT_Z + Math.sin(a) * out);
            Vec3 away = at(BrewParts.POT_X + Math.cos(a), 0, BrewParts.POT_Z + Math.sin(a)).subtract(at(BrewParts.POT_X, 0, BrewParts.POT_Z)).scale(1.2);
            world.addParticle(falls && i % 2 == 0 ? StationEffects.dust(crumb, 0.45f) : colour(0.35f), at.x, at.y, at.z, away.x, 0.12, away.z);
        }
    }

    /** One of the ingredient that was thrown in as number {@code index}. */
    public ItemStack thrown(int index) {
        if (table.brewing() == null || index < 0) {
            return ItemStack.EMPTY;
        }
        List<net.ledok.potions_ld.recipe.CountedIngredient> stuffs = BrewSteps.stuffs(table.brewing().value());
        if (index >= stuffs.size()) {
            return ItemStack.EMPTY;
        }
        ItemStack[] items = stuffs.get(index).ingredient().getItems();
        return items.length == 0 ? ItemStack.EMPTY : items[0];
    }

    private void embers(Level world, RandomSource r) {
        for (int i = 0; i < 6; i++) {
            Vec3 at = at(BrewParts.POT_X + (r.nextDouble() - 0.5) * 10.5, 16.8, BrewParts.POT_Z + (r.nextDouble() - 0.5) * 10.5);
            world.addParticle(i < 2 && flame == null ? ParticleTypes.SMALL_FLAME
                    : StationEffects.dust(i < 4 ? flame == null ? 0xFF8A2A : flame.color() : flame == null ? 0xFFD070 : flame.core(), 0.35f), at.x, at.y, at.z,
                (r.nextDouble() - 0.5) * 0.02, 0.015 + r.nextDouble() * 0.02, (r.nextDouble() - 0.5) * 0.02);
        }
    }

    private void smoke(Level world, RandomSource r, int n) {
        for (int i = 0; i < n; i++) {
            Vec3 at = inPot(r, 5f, potRim() + 0.5f);
            world.addParticle(i % 6 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE, at.x, at.y, at.z, (r.nextDouble() - 0.5) * 0.02, 0.03, (r.nextDouble() - 0.5) * 0.02);
        }
    }

    private void cork(Level world, RandomSource r, int bottle) {
        Vec3 at = at(bottleX(bottle, bottles()), 20, BOTTLE_Z);
        for (int i = 0; i < 4; i++) {
            world.addParticle(colour(0.3f), at.x + (r.nextDouble() - 0.5) * 0.07, at.y, at.z + (r.nextDouble() - 0.5) * 0.07, 0, 0.03, 0);
        }
    }

    private void sparks(Level world, RandomSource r, int n) {
        for (int i = 0; i < n; i++) {
            Vec3 at = inPot(r, 3f, potRim() + 0.4f);
            world.addParticle(i % 2 == 0 ? StationEffects.GLEAM : colour(0.4f), at.x, at.y, at.z,
                (r.nextDouble() - 0.5) * 0.06, 0.03 + r.nextDouble() * 0.05, (r.nextDouble() - 0.5) * 0.06);
        }
    }

    /** The ether of life closes over a mistake: a green ring draws together over the brew. */
    private void mend(Level world) {
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            Vec3 at = onRim(a, 5.2, potRim() + 0.8);
            Vec3 in = onRim(a, 1.5, potRim() + 0.8).subtract(at).scale(0.22);
            world.addParticle(i % 4 == 0 ? ParticleTypes.HAPPY_VILLAGER : StationEffects.dust(i % 2 == 0 ? Ether.LIFE.color() : Ether.LIFE.core(), 0.5f),
                at.x, at.y, at.z, in.x, 0.03, in.z);
        }
    }

    /** A golden bubble was caught: gold runs out over the rim. */
    private void burst(Level world, RandomSource r) {
        for (int i = 0; i < 22; i++) {
            double a = i * Math.PI * 2 / 22;
            double far = 1 + r.nextDouble() * 2.5;
            Vec3 at = at(BrewParts.POT_X + Math.cos(a) * far, surface() + 1.2, BrewParts.POT_Z + Math.sin(a) * far);
            Vec3 away = at(BrewParts.POT_X + Math.cos(a), 0, BrewParts.POT_Z + Math.sin(a)).subtract(at(BrewParts.POT_X, 0, BrewParts.POT_Z)).scale(0.6);
            world.addParticle(i % 3 == 0 ? StationEffects.GLEAM : StationEffects.dust(i % 2 == 0 ? 0xFFC83A : 0xFFE99A, 0.5f), at.x, at.y, at.z,
                away.x, 0.05 + r.nextDouble() * 0.06, away.z);
        }
    }

    // ------------------------------------------------------------------------------------ places along the front edge

    public static final float BOTTLE_Z = 1.6f;

    /** The middle of a bottle at the front edge, in the model's pixels. */
    public static float bottleX(int i, int of) {
        return (float) BrewParts.POT_X + (i - (of - 1) / 2f) * 2.9f;
    }

    /** The middle of a bowl with something laid out: two in a row on a board at the brewer's left hand, the first outermost. */
    public static float laidX(int i) {
        return i % 2 == 0 ? 29.7f : 26.4f;
    }

    public static float laidZ(int i) {
        return 3.4f + i / 2 * 3.9f;
    }

    private int bottles() {
        return table.hand() == null ? 1 : table.hand().plan.bottles();
    }
}
