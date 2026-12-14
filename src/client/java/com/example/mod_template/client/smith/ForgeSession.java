package com.example.mod_template.client.smith;

import com.example.mod_template.forge.ForgeAnvilBlock;
import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.net.ForgePayloads;
import com.example.mod_template.smith.AnvilWork;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.LegendFinale;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The forging game, played on the anvil itself, after the EdenProfessions forge: three stages, each blow graded
 * 0..3 (spoiled, rough, fine, exquisite).
 * <ol>
 *   <li><b>Marking I</b> and <b>II</b>: a mark lights on the metal, from the grip toward the tip, and a gold square
 *       closes in on its white heart. The smith looks at the mark and strikes (left click) as the square lies on the
 *       frame round the heart: right on it is exquisite, near it fine, else rough; a mark let pass is spoiled. Each
 *       struck mark stays as one pixel in its grade's colour, and the band under it is beaten out.</li>
 *   <li><b>Tempering</b>: sparks rain on the blade and warm it; then a line of light sweeps from the grip to the tip,
 *       a few passes, each with hot spots glowing on the metal. A blow while the line is in a hot spot tempers it; a
 *       blow off the spots is a stray and costs one. The share of spots tempered gives the grade.</li>
 * </ol>
 * The mean grade rolls the piece's level and stars. A legendary roll (★★★★) is then decided by the <b>Seal of
 * Legend</b> ({@link LegendFinale}), played on the same metal: runes light one by one and are struck back in order from
 * memory, then a quick chain of sparks closes in like the marks. The view leans over the work and every blow jolts it. A
 * small panel at the top of the screen names the step, says what to do, shows the heat left and how far the work is;
 * every blow pops a word by the crosshair (exquisite, fine, early, late, missed), so the smith sees why. The steps run one after another, not by the clock, so when the metal goes cold the game waits: back to
 * the hearth, and the game goes on from the same step.
 */
public final class ForgeSession {

    // the pace of the game, in ticks, before the tier's speed (EdenProfessions' defaults, a touch gentler)
    private static final int LEAD_IN = 16;
    private static final int[] MARK_TICKS = {32, 26};
    private static final int[] MARK_GAP = {8, 6};
    private static final float[] MARK_ZONE = {0.30f, 0.26f};
    private static final float[] MARK_CORE = {0.10f, 0.08f};
    private static final int LATE = 6;
    private static final int TEMPER_INTRO = 18;
    private static final int SWEEP_TICKS = 72;
    private static final int SWEEP_GAP = 14;
    private static final float SWEEP_ZONE = 0.24f;

    @Nullable
    private static ForgeSession active;

    /** The game being played, if any (for the panel on screen). */
    @Nullable
    public static ForgeSession current() {
        ForgeSession a = active;
        return a != null && a.state != 3 ? a : null;
    }

    // the word of the last blow, and the heat the work began with (the panel's scale)
    private String word = "";
    private int wordColor;
    private int wordAt = -100;
    private final float startTemp;
    private int streak;

    private void say(String key, int color) {
        word = key;
        wordColor = color;
        wordAt = ticks;
    }

    // the camera springs outlive a session, so the view eases back afterwards
    private static float lean;
    private static float leanPrev;
    private static float kick;
    private static float kickPrev;
    private static float roll;
    private static float rollPrev;
    private static int side = 1;

    private final ForgePayloads.Start start;
    private final int marks;
    private final int firstStage;
    private int done;
    private float temp;
    /** 0 forging, 1 finished, 2 gone cold, 3 left. */
    private int state;
    private int ticks;
    private int lastStrike = -100;
    private int endIn = -1;
    private int assist = 8;
    /** The client's anvil has shown the blank since the start. */
    private boolean seen;
    /** When the current step began (its mark lights, or its sparks fall). */
    private int unitAt;
    /** This step's blow has been sent and is waiting for the server's word. */
    private int waitFor = -1;
    /** The marks struck in this session: pixel, grade. */
    private final java.util.List<int[]> scored = new java.util.ArrayList<>();
    // tempering
    private final int sweeps;
    private final int spots;
    private final int sweepTicks;
    private final float sweepZone;
    private float[] windowsAll = new float[0];
    private int hits;
    private int strays;
    private int strayAt = -100;
    private int lastRunCued = -1;
    // the Seal of Legend
    @Nullable
    private LegendFinale.Run legend;
    private int legendAt;
    private int[] runePix = new int[0];
    private int[] osuPix = new int[0];
    private boolean legendSent;
    private int lastRuneCued = -1;
    private int lastOsuCued = -1;

    private ForgeSession(ForgePayloads.Start start) {
        this.start = start;
        this.done = start.done();
        this.temp = start.temp();
        this.startTemp = Math.max(start.temp(), start.minTemp() + 1);
        this.marks = ForgePixels.marksOf(start.strikes());
        this.firstStage = (marks + 1) / 2;
        this.unitAt = LEAD_IN;
        // tiers 4 and up: one more spot a pass; a piece of a high level: up to two more (EdenProfessions' levels)
        this.sweeps = start.tier() >= 4 ? 3 : 2;
        this.spots = 1 + (start.tier() >= 4 ? 1 : 0) + start.extraSpots();
        this.sweepTicks = Math.round(SWEEP_TICKS * start.time());
        this.sweepZone = Math.min(0.3f, SWEEP_ZONE * start.size());
        this.windowsAll = spotsFor(start.pos().asLong() ^ start.result().hashCode() ^ start.done(), sweeps, spots, sweepZone);
    }

    /** Hot spots for every pass: centres apart from each other, kept off the very grip and tip. */
    private static float[] spotsFor(long seed, int sweeps, int spots, float zone) {
        java.util.Random r = new java.util.Random(seed);
        float[] out = new float[sweeps * spots * 2];
        for (int run = 0; run < sweeps; run++) {
            float[] centres = new float[spots];
            for (int k = 0; k < spots; k++) {
                float c = 0;
                for (int tries = 0; tries < 20; tries++) {
                    c = 0.14f + zone / 2 + r.nextFloat() * (0.72f - zone);
                    boolean apart = true;
                    for (int j = 0; j < k; j++) {
                        apart &= Math.abs(centres[j] - c) > zone * 1.3f;
                    }
                    if (apart) {
                        break;
                    }
                }
                centres[k] = c;
            }
            java.util.Arrays.sort(centres);
            for (int k = 0; k < spots; k++) {
                int w = run * spots + k;
                out[w * 2] = centres[k] - zone / 2;
                out[w * 2 + 1] = centres[k] + zone / 2;
            }
        }
        return out;
    }

    public static void begin(ForgePayloads.Start start) {
        if (active != null && active.start.pos().equals(start.pos()) && active.state == 0) {
            active.done = Math.max(active.done, start.done());
            active.temp = start.temp();
            return;
        }
        active = new ForgeSession(start);
    }

    public static void update(ForgePayloads.State s) {
        ForgeSession a = active;
        if (a == null || !a.start.pos().equals(s.pos())) {
            return;
        }
        a.done = Math.max(a.done, s.done());
        a.temp = s.temp();
        if (s.state() == AnvilWork.STATE_LEGEND) {
            a.startLegend();
        } else if (s.state() == AnvilWork.STATE_LEGEND_LOST) {
            a.state = 1;
            a.endIn = 16;
            a.legendLost();
        } else if (s.state() == 1) {
            a.state = 1;
            a.endIn = 14;
            a.celebrate();
        } else if (s.state() >= 2) {
            a.state = 2;
            a.endIn = 4;
        }
    }

    /** The game going on at this anvil, while the metal can still be worked. */
    @Nullable
    public static ForgeSession at(BlockPos pos) {
        ForgeSession a = active;
        return a != null && a.state == 0 && a.start.pos().equals(pos) ? a : null;
    }

    public int done() {
        return done;
    }

    /** The Seal of Legend is being played: the blade is shown as it is, however it has cooled. */
    public boolean inLegend() {
        return legend != null;
    }

    public static void tick(Minecraft mc) {
        leanPrev = lean;
        kickPrev = kick;
        rollPrev = roll;
        ForgeSession a = active;
        float target = a != null && a.state == 0 ? 1f : 0f;
        lean += (target - lean) * 0.16f;
        kick *= 0.55f;
        roll *= 0.68f;
        if (a == null) {
            return;
        }
        if (mc.player == null || mc.level == null) {
            active = null;
            return;
        }
        a.tickSelf(mc);
    }

    private void tickSelf(Minecraft mc) {
        ticks++;
        BlockPos pos = start.pos();
        if (state == 0) {
            // the seal is played on the blade as it was: it does not cool meanwhile
            temp = legend != null ? temp : Math.max(20f, temp - start.coolPerTick());
            if (legend == null && temp < start.minTemp()) {
                state = 2;
                endIn = 40;
                say("cold", 0xFF80A0E0);
            }
            boolean there = mc.level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil && ForgeWork.isBlank(anvil.work());
            if (there) {
                seen = true;
            }
            // the start can come before the anvil's own update that shows the blank on it: wait for that a moment
            if (!there && (seen || ticks > 20)) {
                state = 3;
                endIn = 1;
            } else if (!there) {
                unitAt = Math.max(unitAt, ticks + LEAD_IN); // not on the client's anvil yet
            } else if (mc.player.distanceToSqr(Vec3.atCenterOf(pos)) > 36) {
                ClientPlayNetworking.send(new ForgePayloads.Stop(pos));
                active = null;
                return;
            } else {
                if (assist > 0) {
                    assist--;
                    lookToward(mc.player, ForgeVisuals.workCentre(pos, facing(mc, pos)), 0.28f);
                }
                if (legend != null) {
                    playLegend(mc);
                } else {
                    play(mc);
                }
            }
        }
        if (endIn > 0 && --endIn == 0) {
            active = null;
        }
    }

    // ---------------------------------------------------------------- the steps

    private boolean tempering() {
        return done >= marks;
    }

    private int stage() {
        return done < firstStage ? 0 : 1;
    }

    private int markTicks() {
        // from tier 4 up the rhythm quickens with every mark (to four fifths of the pace)
        float quicken = start.tier() >= 4 ? Math.max(0.8f, 1f - 0.025f * done) : 1f;
        return Math.max(12, Math.round(MARK_TICKS[stage()] * start.time() * quicken));
    }

    /** How far the live mark has run (0 lit, 0.5 on the frame, 1 in the heart), or -1 before it lights. */
    private float share(float partial) {
        if (tempering() || waitFor >= 0) {
            return -1;
        }
        float t = ticks + partial - unitAt;
        return t < 0 ? -1 : t / markTicks();
    }

    /** The tempering pass at this moment, or -1 between passes; and the line's place along the piece. */
    private int run(float partial) {
        float into = ticks + partial - unitAt - TEMPER_INTRO;
        if (into < 0) {
            return -1;
        }
        int run = (int) Math.floor(into / (sweepTicks + SWEEP_GAP));
        return run < sweeps && into - run * (sweepTicks + SWEEP_GAP) <= sweepTicks ? run : -1;
    }

    private float line(float partial) {
        int run = run(partial);
        if (run < 0) {
            return -1;
        }
        float into = ticks + partial - unitAt - TEMPER_INTRO - run * (sweepTicks + SWEEP_GAP);
        return Mth.clamp(into / sweepTicks, 0f, 1f);
    }

    /** The game's own clock: marks lighting and running out, the passes of the tempering. */
    private void play(Minecraft mc) {
        if (waitFor >= 0) {
            if (done >= waitFor || ticks - lastStrike > 40) {
                waitFor = -1;
            }
            return;
        }
        BlockPos pos = start.pos();
        if (!tempering()) {
            float share = share(0);
            if (share >= 0 && ticks - unitAt == 0) {
                mc.level.playLocalSound(pos, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 0.35f,
                    1.22f + 0.12f * stage(), false);
            }
            if (share > 1f + LATE / (float) markTicks()) {
                // let pass: spoiled, and the mark goes red
                int spot = spotPixel(mc);
                scored.add(new int[] {spot, 0});
                send(0f, AnvilWork.PASSED);
                say("passed", 0xFFE05040);
                streak = 0;
                Vec3 at = markPoint(mc, spot);
                if (at != null) {
                    for (int i = 0; i < 4; i++) {
                        mc.level.addParticle(ParticleTypes.SMOKE, at.x, at.y + 0.03, at.z, 0, 0.03, 0);
                    }
                }
                mc.level.playLocalSound(pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.25f, 1.6f, false);
                next(MARK_GAP[stage()]);
            }
            return;
        }
        int t = ticks - unitAt;
        if (t >= 0 && t < TEMPER_INTRO && t % 5 == 0) {
            mc.level.playLocalSound(pos, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.PLAYERS, 0.6f, 1.15f + (t % 4) * 0.1f, false);
            rainSparks(mc);
        }
        int run = run(0);
        if (run >= 0 && run != lastRunCued) {
            lastRunCued = run;
            mc.level.playLocalSound(pos, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.3f, 1.5f + 0.12f * run, false);
        }
        if (t > TEMPER_INTRO + sweeps * (sweepTicks + SWEEP_GAP)) {
            int total = sweeps * spots;
            float net = (hits == 0 ? 0 : Integer.bitCount(hits)) - strays;
            float share = net / total;
            int grade = share >= 2f / 3f ? 3 : share >= 0.5f ? 2 : share >= 1f / 3f ? 1 : 0;
            send(grade / 3f, AnvilWork.PASSED);
            waitFor = start.strikes();
        }
    }

    /** On to the next step after this pause. */
    private void next(int gap) {
        done++;
        unitAt = ticks + gap;
        if (tempering()) {
            unitAt = ticks + MARK_GAP[1] + 4;
            hits = 0;
            strays = 0;
            lastRunCued = -1;
        }
    }

    private void send(float acc, int kind) {
        ClientPlayNetworking.send(new ForgePayloads.Strike(start.pos(), acc, kind));
    }

    /** The heart of the live mark: the spot of its band. */
    private int spotPixel(Minecraft mc) {
        ForgePixels.Forming f = forming();
        return f == null ? -1 : f.spotAt(done);
    }

    @Nullable
    private ForgePixels.Forming forming() {
        return ForgePixels.forming(BuiltInRegistries.ITEM.get(start.result()), start.strikes());
    }

    @Nullable
    private Vec3 markPoint(Minecraft mc, int spot) {
        ForgePixels.Forming f = forming();
        if (f == null || spot < 0) {
            return null;
        }
        ForgePixels.Picture pic = f.picture();
        return ForgeVisuals.workPoint(start.pos(), facing(mc, start.pos()), pic, spot % pic.w() + 0.5f, spot / pic.w() + 0.5f);
    }

    /** The sparks before the tempering, falling on the blade. */
    private void rainSparks(Minecraft mc) {
        ForgePixels.Forming f = forming();
        if (f == null) {
            return;
        }
        ForgePixels.Picture pic = f.picture();
        var rnd = mc.level.random;
        Direction facing = facing(mc, start.pos());
        for (int i = 0; i < 5; i++) {
            float u = 0.1f + rnd.nextFloat() * 0.8f;
            // a point on the blade's middle line this far along it
            float px = pic.w() * u;
            float py = pic.h() * (1 - u);
            Vec3 at = ForgeVisuals.workPoint(start.pos(), facing, pic, px, py);
            mc.level.addParticle(ParticleTypes.FALLING_LAVA, at.x + (rnd.nextDouble() - 0.5) * 0.1, at.y + 0.5 + rnd.nextDouble() * 0.3,
                at.z + (rnd.nextDouble() - 0.5) * 0.1, 0, 0, 0);
        }
    }

    /** What the metal shows of the game this frame. */
    public ForgePixels.Overlay overlay(float partial) {
        if (legend != null) {
            return legendOverlay(partial);
        }
        ForgePixels.Overlay o = new ForgePixels.Overlay();
        int[] flat = new int[scored.size() * 2];
        for (int i = 0; i < scored.size(); i++) {
            flat[i * 2] = scored.get(i)[0];
            flat[i * 2 + 1] = scored.get(i)[1];
        }
        o.scored = flat;
        float strayK = 1f - (ticks + partial - strayAt) / 6f;
        o.stray = Mth.clamp(strayK, 0f, 1f);
        if (!tempering()) {
            float share = share(partial);
            if (share >= 0) {
                o.mark = spotPixel(Minecraft.getInstance());
                o.share = share;
                o.zone = MARK_ZONE[stage()] * start.size();
                o.core = MARK_CORE[stage()] * start.size();
            }
            return o;
        }
        float t = ticks + partial - unitAt;
        if (t >= 0 && t < TEMPER_INTRO) {
            o.warm = t / TEMPER_INTRO;
        } else if (t >= TEMPER_INTRO) {
            o.warm = 1f;
        }
        int run = run(partial);
        if (run >= 0) {
            o.line = line(partial);
            o.windows = java.util.Arrays.copyOfRange(windowsAll, run * spots * 2, (run + 1) * spots * 2);
            o.hit = new boolean[spots];
            for (int k = 0; k < spots; k++) {
                o.hit[k] = (hits & (1 << (run * spots + k))) != 0;
            }
        }
        return o;
    }

    private static Direction facing(Minecraft mc, BlockPos pos) {
        BlockState s = mc.level.getBlockState(pos);
        return s.getBlock() instanceof ForgeAnvilBlock ? s.getValue(ForgeAnvilBlock.FACING) : Direction.SOUTH;
    }

    /** Turns the view a little toward the work, so the work comes into view. */
    private static void lookToward(LocalPlayer player, Vec3 target, float k) {
        Vec3 d = target.subtract(player.getEyePosition());
        double flat = Math.sqrt(d.x * d.x + d.z * d.z);
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) (-(Mth.atan2(d.y, flat) * Mth.RAD_TO_DEG));
        player.setYRot(Mth.rotLerp(k, player.getYRot(), yaw));
        player.setXRot(Mth.lerp(k, player.getXRot(), Mth.clamp(pitch, -90f, 90f)));
        player.setYHeadRot(player.getYRot());
    }

    /** A blow of the hammer at the work: judged by the game's moment and where the eye points, and told the server. */
    public void strike(Minecraft mc) {
        if (state != 0 || ticks - lastStrike < 4 || mc.player == null || mc.level == null) {
            return;
        }
        BlockPos pos = start.pos();
        if (!(mc.level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil) || !ForgeWork.isBlank(anvil.work())) {
            return;
        }
        lastStrike = ticks;
        mc.player.swing(InteractionHand.MAIN_HAND);
        Direction facing = facing(mc, pos);
        ForgePixels.Forming forming = forming();
        if (forming == null && legend != null) {
            return;
        }
        if (forming == null) {
            // a piece with no flat picture: no marks to show, every blow on the step is a fine one
            if (waitFor < 0 && !tempering()) {
                send(2f / 3f, AnvilWork.BLOW);
                hit(mc, 0.7f, ForgeVisuals.workCentre(pos, facing));
                next(MARK_GAP[stage()]);
            } else if (waitFor < 0) {
                send(2f / 3f, AnvilWork.PASSED);
                waitFor = start.strikes();
            }
            return;
        }
        ForgePixels.Picture pic = forming.picture();
        float[] at = ForgeVisuals.pickWork(pos, facing, pic, mc.player.getEyePosition(), mc.player.getViewVector(1f));
        if (legend != null && at == null) {
            legendBlow(mc, pic, null); // off the blade: a stray that cracks a seal
            return;
        }
        if (at == null || waitFor >= 0) {
            whiff(mc, pos);
            return;
        }
        if (legend != null) {
            legendBlow(mc, pic, at);
            return;
        }
        Vec3 where = ForgeVisuals.workPoint(pos, facing, pic, at[0], at[1]);
        if (tempering()) {
            temperBlow(mc, pos, pic, forming, at, where);
            return;
        }
        float share = share(0);
        int spot = forming.spotAt(done);
        if (share < 0 || spot < 0) {
            whiff(mc, pos);
            return;
        }
        float sx = spot % pic.w() + 0.5f;
        float sy = spot / pic.w() + 0.5f;
        float d = (float) Math.hypot(at[0] - sx, at[1] - sy) * 16f / pic.size();
        if (d > 5.5f) {
            whiff(mc, pos); // nowhere near the mark: the hammer rings off the anvil, the mark waits
            return;
        }
        float off = Math.abs(share - 0.5f);
        float zone = MARK_ZONE[stage()] * start.size();
        float core = MARK_CORE[stage()] * start.size();
        int grade = share > 1f ? 1 : off <= core / 2 ? 3 : off <= zone / 2 ? 2 : 1;
        if (d > 2.6f) {
            grade = Math.max(1, grade - 1); // on the band but off the heart
        }
        if (grade == 3) {
            streak++;
            say("exquisite", 0xFFFFC83C);
        } else if (grade == 2) {
            streak++;
            say("fine", 0xFF7AD070);
        } else {
            streak = 0;
            say(d > 2.6f && off <= zone / 2 ? "off_heart" : share < 0.5f ? "early" : "late", 0xFFE08A40);
        }
        scored.add(new int[] {spot, grade});
        send(grade / 3f, AnvilWork.BLOW);
        hit(mc, grade / 3f, ForgeVisuals.workPoint(pos, facing, pic, sx, sy));
        if (grade == 3) {
            mc.level.playLocalSound(pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.5f, false);
        }
        next(MARK_GAP[stage()]);
    }

    /** A blow while tempering: in a hot spot under the line it tempers it, anywhere else on the piece it strays. */
    private void temperBlow(Minecraft mc, BlockPos pos, ForgePixels.Picture pic, ForgePixels.Forming f, float[] at, Vec3 where) {
        int run = run(0);
        if (run < 0) {
            whiff(mc, pos);
            return;
        }
        float line = line(0);
        for (int k = 0; k < spots; k++) {
            int w = run * spots + k;
            if ((hits & (1 << w)) == 0 && line >= windowsAll[w * 2] && line <= windowsAll[w * 2 + 1]) {
                hits |= 1 << w;
                send(1f, AnvilWork.TEMPER_BLOW);
                streak++;
                say("tempered", 0xFFFFC83C);
                // the hot spot under the line takes the blow
                float u = (windowsAll[w * 2] + windowsAll[w * 2 + 1]) / 2f;
                hit(mc, 1f, ForgeVisuals.workPoint(pos, facing(mc, pos), pic, pic.w() * u, pic.h() * (1 - u)));
                mc.level.playLocalSound(pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.2f + 0.15f * run, false);
                return;
            }
        }
        strays++;
        strayAt = ticks;
        streak = 0;
        say("stray", 0xFFE05040);
        send(0.2f, AnvilWork.TEMPER_BLOW);
        hit(mc, 0.2f, where);
    }

    private void hit(Minecraft mc, float acc, Vec3 where) {
        kick = 2.0f + 3.2f * acc;
        roll = side * (1.0f + 1.8f * acc);
        side = -side;
        var level = mc.level;
        var rnd = level.random;
        int sparks = acc >= 0.95f ? 16 : acc >= 0.5f ? 9 : acc > 0f ? 4 : 0;
        for (int i = 0; i < sparks; i++) {
            double vx = (rnd.nextDouble() - 0.5) * 0.35;
            double vy = 0.12 + rnd.nextDouble() * 0.25;
            double vz = (rnd.nextDouble() - 0.5) * 0.35;
            if (i % 3 == 0) {
                // flame does not fall: it keeps its speed, so it only licks up off the metal
                level.addParticle(ParticleTypes.SMALL_FLAME, where.x, where.y + 0.02, where.z, vx * 0.08, 0.015, vz * 0.08);
            } else {
                level.addParticle(ParticleTypes.CRIT, where.x, where.y + 0.02, where.z, vx, vy, vz);
            }
        }
        // scale flying off the hot metal: bright drops that jump and fall
        for (int i = 0; i < (acc >= 0.95f ? 3 : acc >= 0.5f ? 1 : 0); i++) {
            level.addParticle(ParticleTypes.LAVA, where.x, where.y + 0.02, where.z, 0, 0, 0);
        }
        if (acc >= 0.95f) {
            level.addParticle(ParticleTypes.FLASH, where.x, where.y + 0.05, where.z, 0, 0, 0);
        }
        if (acc < 0.3f) {
            for (int i = 0; i < 4; i++) {
                level.addParticle(ParticleTypes.SMOKE, where.x, where.y + 0.03, where.z,
                    (rnd.nextDouble() - 0.5) * 0.04, 0.03, (rnd.nextDouble() - 0.5) * 0.04);
            }
        }
    }

    /** The hammer comes down on the bare anvil: a dull ring, no blow counted. */
    private void whiff(Minecraft mc, BlockPos pos) {
        if (legend == null && waitFor < 0) {
            say("whiff", 0xFFB0A090);
        }
        mc.level.playLocalSound(pos, SoundEvents.ANVIL_STEP, SoundSource.PLAYERS, 0.5f, 0.7f, false);
        kick = 1.2f;
        roll = side * 0.6f;
        side = -side;
    }

    // ---------------------------------------------------------------- the Seal of Legend

    /** The forging rolled a legendary piece: the seal begins on the finished blade. */
    private void startLegend() {
        Minecraft mc = Minecraft.getInstance();
        ForgePixels.Forming f = forming();
        if (f == null) {
            // no flat picture to play it on: the seal is granted
            ClientPlayNetworking.send(new ForgePayloads.Strike(start.pos(), 1f, AnvilWork.LEGEND));
            return;
        }
        LegendFinale.Spec spec = LegendFinale.Spec.forCraft(start.tier(), 4, null, 0);
        long seed = start.pos().asLong() * 31 ^ start.result().hashCode();
        LegendFinale.Plan plan = LegendFinale.plan(spec, seed);
        runePix = pixels(f, plan.memUs(), plan.memVs());
        osuPix = pixels(f, plan.osuUs(), plan.osuVs());
        legend = new LegendFinale.Run(spec, plan, 0);
        legendAt = ticks;
        legendSent = false;
        lastRuneCued = -1;
        lastOsuCued = -1;
        waitFor = -1;
        if (mc.player != null) {
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mod_template.forge.legend")
                .withStyle(net.minecraft.ChatFormatting.GOLD), true);
        }
    }

    /** The plan's places (along, across) as pixels of the blade, each its own where it can be. */
    private static int[] pixels(ForgePixels.Forming f, float[] us, float[] vs) {
        int[] out = new int[us.length];
        java.util.Set<Integer> used = new java.util.HashSet<>();
        for (int i = 0; i < us.length; i++) {
            int px = f.pixelAt(us[i], vs[i]);
            for (int k = 1; k < 6 && used.contains(px); k++) {
                px = f.pixelAt(us[i], (vs[i] + 0.17f * k) % 1f);
            }
            out[i] = px;
            used.add(px);
        }
        return out;
    }

    private float legendNow(float partial) {
        return ticks + partial - legendAt;
    }

    private void playLegend(Minecraft mc) {
        LegendFinale.Run run = legend;
        BlockPos pos = start.pos();
        long now = (long) Math.floor(legendNow(0));
        run.expire(now);
        LegendFinale.Spec spec = run.spec();
        // each rune rings as it lights
        for (int i = 0; i < spec.memoryCount(); i++) {
            if (i > lastRuneCued && now >= LegendFinale.memoryShowStart(spec, run.start(), i)) {
                lastRuneCued = i;
                mc.level.playLocalSound(pos, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8f, 0.9f + 0.1f * i, false);
            }
        }
        if (run.phase() == LegendFinale.PHASE_OSU) {
            int node = run.nextOsuNode();
            if (node >= 0 && node > lastOsuCued && now >= LegendFinale.osuAppear(run.plan(), run.memoryDoneAt(), node)) {
                lastOsuCued = node;
                mc.level.playLocalSound(pos, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.35f, 1.4f, false);
            }
        }
        if (run.finished() && !legendSent) {
            legendSent = true;
            int grade = LegendFinale.strictGrade(run.performance(), run.misclicks(), spec.maxSeals());
            send(grade / 3f, AnvilWork.LEGEND);
            waitFor = ticks;
        }
        if (legendSent && ticks - waitFor > 60) {
            state = 1; // no word from the server: leave it be
            endIn = 1;
        }
    }

    /** A blow during the seal: a rune struck back from memory, or a spark struck as its ring closes. */
    private void legendBlow(Minecraft mc, ForgePixels.Picture pic, @Nullable float[] at) {
        LegendFinale.Run run = legend;
        if (legendSent) {
            return;
        }
        float now = legendNow(0);
        int result;
        int hitPix = -1;
        if (run.phase() == LegendFinale.PHASE_OSU) {
            int node = run.nextOsuNode();
            int px = node >= 0 ? osuPix[node] : -1;
            boolean on = at != null && px >= 0 && near(pic, at, px, 3.4f);
            result = run.clickOsu(on ? node : -1, now);
            hitPix = px;
        } else {
            int rune = -1;
            float best = 3.0f;
            for (int i = 0; at != null && i < runePix.length; i++) {
                float d = dist(pic, at, runePix[i]);
                if (d < best) {
                    best = d;
                    rune = i;
                }
            }
            result = run.clickMemory(rune, now);
            hitPix = rune >= 0 ? runePix[rune] : -1;
        }
        BlockPos pos = start.pos();
        if (result == LegendFinale.RESULT_IGNORED) {
            whiff(mc, pos);
            return;
        }
        mc.player.swing(InteractionHand.MAIN_HAND);
        if (result == LegendFinale.RESULT_STRAY) {
            strayAt = ticks;
            mc.level.playLocalSound(pos, SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 0.7f, 0.7f, false);
            kick = 1.5f;
            return;
        }
        Vec3 where = hitPix >= 0 ? ForgeVisuals.workPoint(pos, facing(mc, pos), pic, hitPix % pic.w() + 0.5f, hitPix / pic.w() + 0.5f)
            : ForgeVisuals.workCentre(pos, facing(mc, pos));
        hit(mc, result / 3f, where);
        if (result == 3) {
            mc.level.playLocalSound(pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9f, 1.6f, false);
        }
    }

    private static float dist(ForgePixels.Picture pic, float[] at, int px) {
        return (float) Math.hypot(at[0] - (px % pic.w() + 0.5f), at[1] - (px / pic.w() + 0.5f)) * 16f / pic.size();
    }

    private static boolean near(ForgePixels.Picture pic, float[] at, int px, float within) {
        return dist(pic, at, px) <= within;
    }

    /** What the metal shows of the seal: the runes, the live spark with its closing ring, the sparks already struck. */
    private ForgePixels.Overlay legendOverlay(float partial) {
        ForgePixels.Overlay o = new ForgePixels.Overlay();
        LegendFinale.Run run = legend;
        LegendFinale.Spec spec = run.spec();
        float now = legendNow(partial);
        o.legend = true;
        o.stray = Mth.clamp(1f - (ticks + partial - strayAt) / 6f, 0f, 1f);
        o.runes = runePix;
        o.runeScores = run.memoryScores();
        o.runeLit = -1;
        if (run.phase() == LegendFinale.PHASE_MEMORY_SHOW) {
            for (int i = 0; i < spec.memoryCount(); i++) {
                if (now >= LegendFinale.memoryShowStart(spec, run.start(), i) && now < LegendFinale.memoryShowEnd(spec, run.start(), i)) {
                    o.runeLit = i;
                }
            }
        }
        o.runeRecall = run.phase() == LegendFinale.PHASE_MEMORY_INPUT
            || (run.phase() == LegendFinale.PHASE_MEMORY_SHOW && now >= LegendFinale.memoryInputStart(spec, run.start()));
        if (run.phase() == LegendFinale.PHASE_OSU || run.phase() == LegendFinale.PHASE_DONE) {
            o.runes = new int[0]; // the runes are sealed: on to the sparks
            int[] scores = run.osuScores();
            java.util.List<Integer> flat = new java.util.ArrayList<>();
            for (int i = 0; i < scores.length; i++) {
                if (scores[i] >= 0) {
                    flat.add(osuPix[i]);
                    flat.add(scores[i]);
                }
            }
            o.scored = flat.stream().mapToInt(Integer::intValue).toArray();
            int node = run.nextOsuNode();
            if (node >= 0 && run.memoryDoneAt() >= 0) {
                double appear = LegendFinale.osuAppear(run.plan(), run.memoryDoneAt(), node);
                if (now >= appear) {
                    float approach = spec.osuApproachTicks();
                    o.mark = osuPix[node];
                    o.share = (float) (0.5 * (now - appear) / approach);
                    o.zone = spec.osuGood() / approach;
                    o.core = spec.osuPerfect() / approach;
                }
                if (node + 1 < osuPix.length) {
                    o.nextSpark = osuPix[node + 1];
                }
            }
        }
        o.seals = spec.maxSeals();
        o.cracked = run.misclicks();
        return o;
    }

    private void legendLost() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Vec3 c = ForgeVisuals.workCentre(start.pos(), facing(mc, start.pos()));
        for (int i = 0; i < 12; i++) {
            mc.level.addParticle(ParticleTypes.SMOKE, c.x + (mc.level.random.nextDouble() - 0.5) * 0.4, c.y + 0.05,
                c.z + (mc.level.random.nextDouble() - 0.5) * 0.4, 0, 0.04, 0);
        }
        legend = null;
    }

    private void celebrate() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Vec3 c = ForgeVisuals.workCentre(start.pos(), facing(mc, start.pos()));
        var rnd = mc.level.random;
        for (int i = 0; i < 24; i++) {
            double a = i / 24.0 * Math.PI * 2;
            double s = i % 2 == 0 ? 0.25 : 1.0; // flame keeps its speed, so it gets less of it
            mc.level.addParticle(i % 2 == 0 ? ParticleTypes.SMALL_FLAME : ParticleTypes.WAX_OFF, c.x, c.y + 0.05, c.z,
                Math.cos(a) * 0.12 * s, (0.08 + rnd.nextDouble() * 0.1) * s, Math.sin(a) * 0.12 * s);
        }
        kick = 4f;
    }

    /** The leaning, jolting view: added to the camera after the hurt wobble. */
    public static void camera(PoseStack pose, float partial) {
        float l = Mth.lerp(partial, leanPrev, lean);
        float k = Mth.lerp(partial, kickPrev, kick);
        float r = Mth.lerp(partial, rollPrev, roll);
        if (Math.abs(l) < 1e-3f && Math.abs(k) < 1e-3f && Math.abs(r) < 1e-3f) {
            return;
        }
        pose.mulPose(Axis.ZP.rotationDegrees(-3.0f * l + r));
        pose.mulPose(Axis.XP.rotationDegrees(k));
    }

    // ---------------------------------------------------------------- the panel on screen

    /** The panel at the top: the step and what to do in it, the heat left, the work done; and the word of the last blow. */
    public void renderHud(net.minecraft.client.gui.GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        var font = mc.font;
        int sw = g.guiWidth();
        int w = 230;
        int x0 = sw / 2 - w / 2;
        int y0 = 6;
        String step;
        String how;
        String progress;
        if (legend != null) {
            step = "legend";
            how = "legend";
            progress = "";
        } else if (state == 2) {
            step = "cold";
            how = "cold";
            progress = "";
        } else if (!tempering()) {
            step = stage() == 0 ? "mark1" : "mark2";
            how = "mark";
            progress = (done + 1) + "/" + marks;
        } else {
            int run = Math.max(0, run(partial));
            step = "temper";
            how = run(partial) < 0 && ticks - unitAt < TEMPER_INTRO ? "temper_wait" : "temper";
            progress = Math.min(sweeps, run + 1) + "/" + sweeps + "  " + Integer.bitCount(hits) + "/" + sweeps * spots + " ✦";
        }
        g.fill(x0, y0, x0 + w, y0 + 40, 0xA0201008);
        g.fill(x0, y0 + 40, x0 + w, y0 + 41, 0xC0C89A40);
        g.drawString(font, net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.step." + step), x0 + 6, y0 + 4,
            0xFFFFC83C, true);
        if (!progress.isEmpty()) {
            g.drawString(font, progress, x0 + w - 6 - font.width(progress), y0 + 4, 0xFFE8DCC0, true);
        }
        g.drawString(font, net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.how." + how), x0 + 6, y0 + 16,
            0xFFD8CCB0, false);
        // heat: from the work's start down to where it can no longer be worked
        float heat = Mth.clamp((temp - start.minTemp()) / (startTemp - start.minTemp()), 0f, 1f);
        int bx = x0 + 6;
        int bw = w - 12;
        int by = y0 + 30;
        g.fill(bx, by, bx + bw, by + 5, 0xFF302820);
        int hc = heat > 0.5f ? 0xFFFF8A30 : heat > 0.25f ? 0xFFE8B040 : (ticks / 4 % 2 == 0 ? 0xFFE04030 : 0xFF902018);
        g.fill(bx, by, bx + Math.round(bw * heat), by + 5, hc);
        if (streak >= 3) {
            String st = "×" + streak;
            g.drawString(font, st, x0 + w + 4, y0 + 4, 0xFFFFC83C, true);
        }
        // the word of the last blow, by the crosshair
        float age = ticks + partial - wordAt;
        if (!word.isEmpty() && age < 24) {
            int alpha = Mth.clamp(Math.round(255 * (1 - age / 24f)), 16, 255);
            float scale = age < 4 ? 1.4f - age * 0.1f : 1f;
            g.pose().pushPose();
            g.pose().translate(sw / 2f, g.guiHeight() / 2f + 14 - age * 0.4f, 0);
            g.pose().scale(scale, scale, 1);
            g.drawCenteredString(font, net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.word." + word), 0, 0,
                (wordColor & 0xFFFFFF) | alpha << 24);
            g.pose().popPose();
        }
    }
}
