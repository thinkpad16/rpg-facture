package com.example.mod_template.client.smith;

import com.example.mod_template.forge.ForgeAnvilBlock;
import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.forge.ForgeFlame;
import com.example.mod_template.net.ForgePayloads;
import com.example.mod_template.smith.AnvilWork;
import com.example.mod_template.smith.AnvilWork;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.LegendFinale;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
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

    // the pace of the game, in ticks, before the tier's speed (blends KCD2 hold-to-charge wind-up with fair, readable windows)
    private static final int LEAD_IN = 16;
    private static final int[] MARK_TICKS = {48, 40};
    private static final int[] MARK_GAP = {10, 8};
    private static final float[] MARK_ZONE = {0.30f, 0.25f};
    private static final float[] MARK_CORE = {0.115f, 0.092f};
    private static final int LATE = 8;
    private static final int CHARGE_FULL_TICKS = 9;
    private static final int CHARGE_MAX_TICKS = 28;
    private static final float CHARGE_BAR_MAX = 1.35f;
    private static final int FLIP_ANIM_TICKS = 9;
    private static final int TEMPER_INTRO = 16;
    private static final int SWEEP_TICKS = 58;
    private static final int SWEEP_GAP = 10;
    private static final float SWEEP_ZONE = 0.22f;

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

    // the impact springs outlive a session so strike recoil settles smoothly (never forcing camera yaw/pitch/lean)
    private static float kick;
    private static float kickPrev;
    private static float roll;
    private static float rollPrev;
    private static float lift;
    private static float liftPrev;
    private static int side = 1;

    private final ForgePayloads.Start start;
    private final int marks;
    private final int[] flipPoints;
    private int done;
    private float temp;
    private float scorch;
    private int flipsDone;
    private int flipCuedFor = -1;
    private boolean flipSent;
    private int flipAnim;
    private int flipAnimPrev;
    private boolean charging;
    private int chargeTicks;
    private boolean sweetCued;
    /** Brief grace hold while switching from Forge Tongs to Forge Hammer right after setting a blank down. */
    private int equipWaitTicks;
    private boolean waitingForHammer;
    private final net.minecraft.world.item.ItemStack resultIcon;
    /** Recorded grades per mark index (-1 = not yet struck, 0..3 = spoiled..exquisite) for HUD pips. */
    private final int[] markGrades;
    /** 0 forging, 1 finished, 2 gone cold, 3 left. */
    private int state;
    private int ticks;
    private int lastStrike = -100;
    private int endIn = -1;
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
    private long hits;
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
    // HUD-based Seal of Legend trial for 3D-modeled items (shields, 3D hammers/crossbows without a flat 2D sprite)
    private boolean legendHudOnly;
    private int legend3dBeat;
    private int legend3dCount;
    private int legend3dTick;
    private int legend3dDur;
    private float legend3dScore;
    private int legend3dMiss;
    private int legend3dMaxSeals;
    private boolean legend3dCued;

    private ForgeSession(ForgePayloads.Start start) {
        this.start = start;
        this.done = start.done();
        this.temp = start.temp();
        this.scorch = start.scorch();
        this.flipsDone = start.flipsDone();
        this.startTemp = Math.max(start.temp(), start.minTemp() + 1);
        // Multi-stage alternating tempering scaled by tier, complexity, material quality, or datapack override (0..10 passes)
        this.sweeps = start.temperStages() >= 0
            ? Math.min(10, start.temperStages())
            : ForgeWork.temperingStagesFor(start.tier(), start.complexity(), start.materialStars());
        this.marks = this.sweeps <= 0 ? Math.max(1, start.strikes()) : ForgePixels.marksOf(start.strikes());
        this.flipPoints = ForgeWork.flipPoints(start.strikes(), start.tier());
        this.markGrades = new int[marks];
        java.util.Arrays.fill(this.markGrades, -1);
        this.resultIcon = new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.get(start.result()));
        this.unitAt = LEAD_IN;
        this.spots = Math.min(3, 1 + (start.tier() >= 4 ? 1 : 0) + (start.extraSpots() > 0 || (start.complexity() >= 3 && start.tier() >= 3) ? 1 : 0));
        this.sweepTicks = Math.max(40, Math.round(SWEEP_TICKS * start.time()));
        this.sweepZone = Mth.clamp(SWEEP_ZONE * start.size(), 0.15f, 0.34f);
        this.windowsAll = this.sweeps > 0
            ? spotsFor(start.pos().asLong() ^ start.result().hashCode() ^ start.done(), sweeps, spots, sweepZone)
            : new float[0];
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
        if (s.state() == AnvilWork.STATE_FLIPPED) {
            int expected = ForgeWork.flipsNeededBy(a.done, a.start.strikes(), a.start.tier());
            a.flipsDone = Math.max(a.flipsDone, expected);
            a.flipSent = false;
            a.waitFor = -1;
            if (a.flipAnim <= 0) {
                a.flipAnim = FLIP_ANIM_TICKS;
                a.flipAnimPrev = FLIP_ANIM_TICKS;
            }
            a.scored.clear();
            a.unitAt = Math.max(a.unitAt, a.ticks + FLIP_ANIM_TICKS + 4);
            a.say("flipped", 0xFFFFD868);
        } else if (s.state() == AnvilWork.STATE_RUINED) {
            a.state = 3;
            a.endIn = 1;
            a.charging = false;
        } else if (s.state() == AnvilWork.STATE_LEGEND) {
            a.startLegend();
        } else if (s.state() == AnvilWork.STATE_LEGEND_LOST) {
            a.state = 1;
            a.endIn = 16;
            a.legendLost();
        } else if (s.state() == 1) {
            a.state = 1;
            a.endIn = 48;
            a.charging = false;
            a.celebrate();
        } else if (s.state() == 2 || s.state() == 3) {
            a.state = s.state();
            a.endIn = s.state() == 2 ? 4 : 1;
            a.charging = false;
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

    public float temp() {
        return temp;
    }

    public boolean flipped() {
        return (flipsDone & 1) == 1;
    }

    /** True whenever a flip checkpoint is reached until the smith turns the blank over with RMB. */
    public boolean needsFlip() {
        return state == 0 && !inLegend()
            && flipsDone < ForgeWork.flipsNeededBy(done, start.strikes(), start.tier());
    }

    /** True while Marking accepts hold-to-charge hammer swings. */
    public boolean usesCharge() {
        return state == 0 && !inLegend() && !tempering() && !needsFlip() && flipAnim <= 0;
    }

    public float chargeMin() {
        float base = start.targetForce() >= 3 ? 0.50f : 0.26f;
        return Mth.clamp(base - 0.05f * start.potionLevel(), 0.16f, 0.60f);
    }

    public float chargeMax() {
        float base = start.targetForce() >= 3 ? 1.08f : 0.80f;
        return Mth.clamp(base + 0.06f * start.potionLevel(), chargeMin() + 0.36f, 1.28f);
    }

    /** True when the player currently holds the exact hammer (Light or Heavy Sledgehammer) required by this blank. */
    public boolean matchesHeldHammer(Minecraft mc) {
        if (mc.player == null) {
            return false;
        }
        return AnvilWork.strikingHammer(mc.player).getItem() instanceof com.example.mod_template.forge.ForgeHammerItem h
            && h.isHeavy() == (start.targetForce() >= 3);
    }

    /** 0..1 progress of the blank's mid-air 180° flip animation, or 0 when resting flat. */
    public float flipProgress(float partial) {
        if (flipAnim <= 0 && flipAnimPrev <= 0) {
            return 0f;
        }
        float rem = Mth.lerp(partial, flipAnimPrev, flipAnim);
        return Mth.clamp(1f - rem / (float) FLIP_ANIM_TICKS, 0f, 1f);
    }

    /** Begins winding up a charged hammer swing (ignoring repeat attack callbacks while held). */
    public void beginCharge(Minecraft mc) {
        if (!usesCharge()) {
            strike(mc);
            return;
        }
        if (charging || ticks - lastStrike < 4 || waitFor >= 0) {
            return;
        }
        charging = true;
        chargeTicks = 0;
        sweetCued = false;
    }

    /** Flips the blank onto its opposite face when requested at a flip checkpoint. */
    public void flip(Minecraft mc) {
        if (!needsFlip() || flipSent || mc.player == null || mc.level == null) {
            return;
        }
        flipSent = true;
        flipsDone++;
        flipAnim = FLIP_ANIM_TICKS;
        flipAnimPrev = FLIP_ANIM_TICKS;
        charging = false;
        chargeTicks = 0;
        sweetCued = false;
        scored.clear();
        unitAt = ticks + FLIP_ANIM_TICKS + 5;
        mc.player.swing(AnvilWork.strikingHammer(mc.player) == mc.player.getMainHandItem() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        send(1f, AnvilWork.FLIP);
        say("flipped", 0xFFFFD868);
        Vec3 c = ForgeVisuals.workCentre(start.pos(), facing(mc, start.pos()));
        for (int i = 0; i < 6; i++) {
            double a = i / 6.0 * Math.PI * 2;
            mc.level.addParticle(ParticleTypes.CRIT, c.x, c.y + 0.05, c.z, Math.cos(a) * 0.12, 0.14, Math.sin(a) * 0.12);
        }
    }

    private void releaseStrike(Minecraft mc) {
        float c = Mth.clamp(chargeTicks / (float) CHARGE_FULL_TICKS, 0f, CHARGE_BAR_MAX);
        charging = false;
        chargeTicks = 0;
        sweetCued = false;
        strikeWithCharge(mc, c);
    }

    /** The Seal of Legend is being played: the blade is shown as it is, however it has cooled. */
    public boolean inLegend() {
        return legend != null || legendHudOnly;
    }

    /** True while the smith is actively holding LMB to wind up a charged hammer blow. */
    public static boolean isHammerCharging() {
        ForgeSession a = active;
        return a != null && a.charging;
    }

    /** Smooth 0..1.15 first-person KCD2 hammer wind-up progress while charging a forging swing. */
    public static float hammerWindup(float partial) {
        return Mth.clamp(Mth.lerp(partial, liftPrev, lift), 0f, 1.15f);
    }

    /** Subtle 0..1 muscle-tension tremor when a charged hammer swing is held past its sweet-spot peak. */
    public static float hammerOvercharge(float partial) {
        ForgeSession a = active;
        if (a == null || !a.charging) {
            return 0f;
        }
        float c = (a.chargeTicks + partial) / (float) CHARGE_FULL_TICKS;
        return Mth.clamp((c - a.chargeMax()) / 0.25f, 0f, 1f);
    }

    /** Crisp 0..1 downward slam recoil right after a forging or seating hammer strike lands. */
    public static float hammerRecoil(float partial) {
        return Mth.clamp(Mth.lerp(partial, kickPrev, kick) / 5.2f, 0f, 1f);
    }

    /** Triggers a compact hammer impact recoil pulse (used by SeatSession riveting blows). */
    public static void pulseTap(float strength) {
        float s = Mth.clamp(strength, 0f, 1f);
        kick = Math.max(kick, 1.4f + 2.2f * s);
        roll = side * (0.6f + 0.8f * s);
        side = -side;
    }

    /** 0..1 wrist-turn progress for Forge Tongs while flipping a blank onto its opposite face. */
    public static float tongsFlip(float partial) {
        ForgeSession a = active;
        return a == null ? 0f : a.flipProgress(partial);
    }

    public static void tick(Minecraft mc) {
        kickPrev = kick;
        rollPrev = roll;
        liftPrev = lift;
        ForgeSession a = active;
        kick *= 0.55f;
        roll *= 0.68f;
        float liftTarget = a != null && a.charging ? Mth.clamp(a.chargeTicks / (float) CHARGE_FULL_TICKS, 0f, 1.15f) : 0f;
        lift += (liftTarget - lift) * 0.28f;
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
        flipAnimPrev = flipAnim;
        if (flipAnim > 0) {
            flipAnim--;
        }
        BlockPos pos = start.pos();
        if (state == 0) {
            boolean holdingHammer = matchesHeldHammer(mc);
            waitingForHammer = !inLegend() && done == start.done() && !holdingHammer && equipWaitTicks < 90;
            if (waitingForHammer) {
                equipWaitTicks++;
                unitAt = Math.max(unitAt, ticks + 8);
            }
            // the seal is played on the blade as it was; tempering sparks and flip pauses slow cooling cleanly!
            float coolMult = inLegend() ? 0f : tempering() ? 0.22f : (waitingForHammer || flipAnim > 0 || needsFlip()) ? 0.35f : 1f;
            temp = Math.max(20f, temp - start.coolPerTick() * coolMult);
            if (!inLegend() && !tempering() && temp < start.minTemp()) {
                state = 2;
                endIn = 56;
                charging = false;
                say("cold", 0xFF80A0E0);
            }
            boolean there = false;
            if (mc.level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil && ForgeWork.isBlank(anvil.work())) {
                there = true;
                scorch = Math.max(scorch, ForgeWork.scorch(anvil.work()));
                flipsDone = Math.max(flipsDone, ForgeWork.flipsDone(anvil.work()));
            }
            if (there) {
                seen = true;
            }
            // the start can come before the anvil's own update that shows the blank on it: wait for that a moment
            if (!there && (seen || ticks > 20)) {
                state = 3;
                endIn = 1;
                charging = false;
            } else if (!there) {
                unitAt = Math.max(unitAt, ticks + LEAD_IN); // not on the client's anvil yet
            } else if (mc.player.getEyePosition().distanceToSqr(ForgeVisuals.workCentre(pos, facing(mc, pos))) > 17.64) {
                ClientPlayNetworking.send(new ForgePayloads.Stop(pos));
                active = null;
                return;
            } else {
                if (charging) {
                    if (!usesCharge() || mc.screen != null) {
                        charging = false;
                        chargeTicks = 0;
                        sweetCued = false;
                    } else if (mc.options.keyAttack.isDown()) {
                        boolean preMark = share(0) < 0;
                        int poiseCap = Math.max(1, Math.round(CHARGE_FULL_TICKS * ((chargeMin() + chargeMax()) * 0.5f)));
                        if (preMark) {
                            // Allow pre-charging during the nextMark preview and holding poised at sweet-spot until mark lights!
                            if (chargeTicks < poiseCap) {
                                chargeTicks++;
                            }
                        } else {
                            chargeTicks++;
                        }
                        if (!sweetCued && chargeTicks / (float) CHARGE_FULL_TICKS >= chargeMin()) {
                            sweetCued = true;
                            mc.level.playLocalSound(pos, SoundEvents.ANVIL_STEP, SoundSource.PLAYERS,
                                0.18f, 1.88f, false);
                        }
                        if (!preMark && chargeTicks >= CHARGE_MAX_TICKS) {
                            releaseStrike(mc);
                        }
                    } else {
                        releaseStrike(mc);
                    }
                }
                if (legend != null) {
                    playLegend(mc);
                } else if (legendHudOnly) {
                    playLegendHud(mc);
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
        return sweeps > 0 && done >= marks;
    }

    private int markingPhase() {
        return Math.min(flipPoints.length, flipsDone);
    }

    private int stage() {
        return Math.min(1, markingPhase());
    }

    private int markTicks() {
        float quicken = start.tier() >= 5 ? Math.max(0.86f, 1f - 0.014f * done)
            : start.tier() >= 4 ? Math.max(0.90f, 1f - 0.010f * done) : 1f;
        int floor = stage() == 0 ? 30 : 26;
        return Math.max(floor, Math.round(MARK_TICKS[stage()] * start.time() * quicken));
    }

    /** How far the live mark has run (0 lit, 0.5 on the frame, 1 in the heart), or -1 before it lights. */
    private float share(float partial) {
        if (tempering() || waitFor >= 0 || needsFlip() || flipAnim > 0) {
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
        float raw = Mth.clamp(into / sweepTicks, 0f, 1f);
        // Alternate forward (grip -> tip) and reverse (tip -> grip) passes across multi-stage tempering!
        return (run & 1) == 1 ? (1f - raw) : raw;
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
        if (flipAnim > 0) {
            return;
        }
        if (needsFlip()) {
            if (flipCuedFor != flipsDone) {
                flipCuedFor = flipsDone;
                mc.level.playLocalSound(pos, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.4f, 1.35f, false);
            }
            unitAt = ticks + 8;
            return;
        }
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
                if (done >= 0 && done < markGrades.length) {
                    markGrades[done] = 0;
                }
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
            int total = Math.max(1, sweeps * spots);
            float net = (hits == 0L ? 0 : Long.bitCount(hits)) - strays * 0.5f;
            float share = net / total;
            int grade = share >= 0.62f ? 3 : share >= 0.42f ? 2 : share >= 0.22f ? 1 : 0;
            send(grade / 3f, AnvilWork.PASSED);
            waitFor = start.strikes();
        }
    }

    /** On to the next step after this pause. */
    private void next(int gap) {
        done++;
        unitAt = ticks + gap;
        if (done >= start.strikes() && sweeps <= 0) {
            waitFor = start.strikes();
        } else if (tempering()) {
            unitAt = ticks + MARK_GAP[1] + 4;
            hits = 0L;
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
        return ForgeVisuals.workPoint(start.pos(), facing(mc, start.pos()), pic, spot % pic.w() + 0.5f, spot / pic.w() + 0.5f, flipped());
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
                o.zone = Math.max(0.18f, MARK_ZONE[stage()] * start.size());
                o.core = Math.max(0.068f, MARK_CORE[stage()] * start.size());
            } else if (!needsFlip() && flipAnim <= 0 && waitFor < 0) {
                o.nextMark = spotPixel(Minecraft.getInstance());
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
                o.hit[k] = (hits & (1L << (run * spots + k))) != 0L;
            }
        }
        return o;
    }

    private static Direction facing(Minecraft mc, BlockPos pos) {
        BlockState s = mc.level.getBlockState(pos);
        return s.getBlock() instanceof ForgeAnvilBlock ? s.getValue(ForgeAnvilBlock.FACING) : Direction.SOUTH;
    }

    /** A blow of the hammer at the work: judged by the game's moment and where the eye points, and told the server. */
    public void strike(Minecraft mc) {
        strikeWithCharge(mc, 0.80f);
    }

    private void strikeWithCharge(Minecraft mc, float charge) {
        if (state != 0 || ticks - lastStrike < 4 || mc.player == null || mc.level == null) {
            return;
        }
        BlockPos pos = start.pos();
        if (needsFlip()) {
            if (mc.player.isShiftKeyDown()) {
                flip(mc);
                return;
            }
            lastStrike = ticks;
            say("flip_first", 0xFFFFD050);
            mc.level.playLocalSound(pos, SoundEvents.ANVIL_STEP, SoundSource.PLAYERS, 0.35f, 0.9f, false);
            return;
        }
        if (!(mc.level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil) || !ForgeWork.isBlank(anvil.work())) {
            return;
        }
        lastStrike = ticks;
        mc.player.swing(AnvilWork.strikingHammer(mc.player) == mc.player.getMainHandItem() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        Direction facing = facing(mc, pos);
        ForgePixels.Forming forming = forming();
        if (legendHudOnly) {
            legendHudBlow(mc, pos, facing);
            return;
        }
        if (forming == null && legend != null) {
            return;
        }
        if (forming == null) {
            // 3D-modeled item (shield, 3D hammer/crossbow): real HUD timing + charge + tempering gameplay (no free auto-pass!)
            Vec3 centre = ForgeVisuals.workCentre(pos, facing);
            if (waitFor >= 0) {
                whiff(mc, pos);
                return;
            }
            if (tempering()) {
                temperBlow(mc, pos, null, null, null, centre);
                return;
            }
            float share = share(0);
            if (share < 0) {
                whiff(mc, pos);
                return;
            }
            float off = Math.abs(share - 0.5f);
            float zone = Math.max(0.165f, MARK_ZONE[stage()] * start.size());
            float core = Math.max(0.060f, MARK_CORE[stage()] * start.size());
            int grade = share > 1f ? 1 : off <= core / 2 ? 3 : off <= zone / 2 ? 2 : 1;
            boolean tap = charge < 0.22f && start.targetForce() > 1;
            boolean weak = !tap && charge < chargeMin();
            boolean over = charge > chargeMax() + 0.10f;
            boolean tooHot = temp > start.overheatTemp();
            if (tap) {
                grade = Math.max(1, Math.min(2, grade));
            } else if (weak || over) {
                grade = Math.max(1, grade - 1);
            }
            if (tooHot) {
                grade = Math.max(1, grade - 1);
                scorch = Math.min(1f, scorch + 0.09f
                    * com.example.mod_template.alchemy.ProfessionEffects.scorchResistFactor(start.potionLevel()));
            }
            if (tooHot) {
                streak = 0;
                say("overheat", 0xFFFF5A30);
            } else if (grade == 3) {
                streak++;
                say("exquisite", 0xFFFFC83C);
            } else if (grade == 2) {
                streak++;
                say(weak ? "weak_ok" : over ? "overcharge" : "fine", weak || over ? 0xFFE8C050 : 0xFF7AD070);
            } else {
                streak = 0;
                String why = tap || weak ? "weak" : over ? "overcharge" : share < 0.5f ? "early" : "late";
                say(why, 0xFFE08A40);
            }
            if (done >= 0 && done < markGrades.length) {
                markGrades[done] = grade;
            }
            send(grade / 3f, AnvilWork.BLOW);
            hit(mc, grade / 3f, centre);
            if (grade == 3) {
                mc.level.playLocalSound(pos, SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.30f,
                    1.48f + 0.04f * Math.min(6, streak), false);
            }
            next(MARK_GAP[stage()]);
            return;
        }
        ForgePixels.Picture pic = forming.picture();
        boolean isFlipped = flipped();
        float[] at = ForgeVisuals.pickWork(pos, facing, pic, mc.player.getEyePosition(), mc.player.getViewVector(1f), isFlipped);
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
        Vec3 where = ForgeVisuals.workPoint(pos, facing, pic, at[0], at[1], isFlipped);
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
        if (d > 6.5f) {
            whiff(mc, pos); // nowhere near the mark: the hammer rings off the anvil, the mark waits
            return;
        }
        float off = Math.abs(share - 0.5f);
        float zone = Math.max(0.165f, MARK_ZONE[stage()] * start.size());
        float core = Math.max(0.060f, MARK_CORE[stage()] * start.size());
        float heartDist = start.tier() >= 5 ? 2.30f : start.tier() == 4 ? 2.50f : 2.80f;
        int grade = share > 1f ? 1 : off <= core / 2 ? 3 : off <= zone / 2 ? 2 : 1;
        if (d > heartDist) {
            grade = Math.max(1, grade - 1); // on the band but off the heart
        }
        boolean tap = charge < 0.22f && start.targetForce() > 1;
        boolean weak = !tap && charge < chargeMin();
        boolean over = charge > chargeMax() + 0.10f;
        boolean tooHot = temp > start.overheatTemp();
        if (tap) {
            grade = Math.max(1, Math.min(2, grade));
        } else if (weak || over) {
            grade = Math.max(1, grade - 1);
        }
        if (tooHot) {
            grade = Math.max(1, grade - 1);
            scorch = Math.min(1f, scorch + 0.09f
                * com.example.mod_template.alchemy.ProfessionEffects.scorchResistFactor(start.potionLevel()));
        }
        if (tooHot) {
            streak = 0;
            say("overheat", 0xFFFF5A30);
        } else if (grade == 3) {
            streak++;
            say("exquisite", 0xFFFFC83C);
        } else if (grade == 2) {
            streak++;
            say(weak ? "weak_ok" : over ? "overcharge" : "fine", weak || over ? 0xFFE8C050 : 0xFF7AD070);
        } else {
            streak = 0;
            String why = tap || weak ? "weak" : over ? "overcharge"
                : d > heartDist && off <= zone / 2 ? "off_heart" : share < 0.5f ? "early" : "late";
            say(why, 0xFFE08A40);
        }
        scored.add(new int[] {spot, grade});
        if (done >= 0 && done < markGrades.length) {
            markGrades[done] = grade;
        }
        send(grade / 3f, AnvilWork.BLOW);
        hit(mc, grade / 3f, ForgeVisuals.workPoint(pos, facing, pic, sx, sy, isFlipped));
        if (grade == 3) {
            mc.level.playLocalSound(pos, SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.30f,
                1.48f + 0.04f * Math.min(6, streak), false);
        }
        if (streak >= 3) {
            mc.level.playLocalSound(pos, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.16f,
                1.62f + 0.06f * Math.min(6, streak - 3), false);
            Vec3 sp = ForgeVisuals.workPoint(pos, facing, pic, sx, sy, isFlipped);
            for (int k = 0; k < 4; k++) {
                double a = (k + mc.level.random.nextDouble()) * Math.PI * 0.5;
                mc.level.addParticle(ParticleTypes.WAX_ON, sp.x, sp.y + 0.05, sp.z,
                    Math.cos(a) * 0.14, 0.16, Math.sin(a) * 0.14);
            }
        }
        next(MARK_GAP[stage()]);
    }

    /** A blow while tempering: in a hot spot under the line it tempers it, anywhere else on the piece it strays. */
    private void temperBlow(Minecraft mc, BlockPos pos, @Nullable ForgePixels.Picture pic, @Nullable ForgePixels.Forming f,
                            @Nullable float[] at, Vec3 where) {
        int run = run(0);
        if (run < 0) {
            whiff(mc, pos);
            return;
        }
        float line = line(0);
        for (int k = 0; k < spots; k++) {
            int w = run * spots + k;
            if ((hits & (1L << w)) == 0L && line >= windowsAll[w * 2] && line <= windowsAll[w * 2 + 1]) {
                hits |= 1L << w;
                send(1f, AnvilWork.TEMPER_BLOW);
                streak++;
                say("tempered", 0xFFFFC83C);
                // the hot spot under the line takes the blow
                float u = (windowsAll[w * 2] + windowsAll[w * 2 + 1]) / 2f;
                Vec3 sparkAt = pic != null
                    ? ForgeVisuals.workPoint(pos, facing(mc, pos), pic, pic.w() * u, pic.h() * (1 - u), flipped())
                    : where;
                hit(mc, 1f, sparkAt);
                mc.level.playLocalSound(pos, SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.30f, 1.36f + 0.14f * run, false);
                mc.level.playLocalSound(pos, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.18f, 1.72f + 0.10f * run, false);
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
        ForgeFlame flame = ForgeFlame.byId(start.flameId());
        for (int i = 0; i < sparks; i++) {
            double vx = (rnd.nextDouble() - 0.5) * 0.35;
            double vy = 0.12 + rnd.nextDouble() * 0.25;
            double vz = (rnd.nextDouble() - 0.5) * 0.35;
            if (i % 3 == 0) {
                // flame licks up off the metal tinted by the cycle's elemental hearth flame
                level.addParticle(flame == ForgeFlame.COAL ? ParticleTypes.SMALL_FLAME : flame.primaryParticle(),
                    where.x, where.y + 0.02, where.z, vx * 0.08, 0.022, vz * 0.08);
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
        streak = 0;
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
            // 3D-modeled item (shield, 3D hammer/crossbow): real crosshair golden-spark Seal of Legend trial (no auto-win!)
            legendHudOnly = true;
            legend3dCount = start.tier() >= 5 ? 6 : 5;
            legend3dDur = Math.max(26, Math.round((start.tier() >= 5 ? 36 : 42) * Mth.clamp(start.time(), 0.78f, 1.25f)));
            legend3dBeat = 0;
            legend3dTick = -16;
            legend3dScore = 0f;
            legend3dMiss = 0;
            legend3dMaxSeals = 3;
            legend3dCued = false;
            legendSent = false;
            waitFor = -1;
            if (mc.player != null) {
                mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mod_template.forge.legend")
                    .withStyle(net.minecraft.ChatFormatting.GOLD), true);
            }
            return;
        }
        float matDiff = ForgeWork.materialDifficulty(start.materialStars(), start.maxMatStar());
        double ease = Math.max(0.0, Math.min(0.32, start.potionLevel() * 0.08 - matDiff * 0.08));
        int bestStar = Math.max(4, start.maxMatStar());
        LegendFinale.Spec spec = LegendFinale.Spec.forCraft(start.tier(), bestStar, start.result().getPath(), ease, start.complexity());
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

    /** Tick loop for the 3D-item crosshair Seal of Legend trial (5–6 golden sparks; >= 80% needed to win). */
    private void playLegendHud(Minecraft mc) {
        BlockPos pos = start.pos();
        if (legendSent) {
            if (ticks - waitFor > 60) {
                state = 1;
                endIn = 1;
            }
            return;
        }
        legend3dTick++;
        if (legend3dTick == 0 && !legend3dCued) {
            legend3dCued = true;
            mc.level.playLocalSound(pos, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.45f,
                1.32f + 0.08f * legend3dBeat, false);
        }
        int curDur = Math.max(20, legend3dDur - legend3dBeat * 2);
        if (legend3dTick > curDur + 6) {
            // Beat expired untouched: cracks a golden seal
            legend3dMiss++;
            legend3dBeat++;
            legend3dTick = -10;
            legend3dCued = false;
            say("passed", 0xFFE05040);
            mc.level.playLocalSound(pos, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.45f, 1.35f, false);
        }
        if (legend3dBeat >= legend3dCount || legend3dMiss >= legend3dMaxSeals) {
            legendSent = true;
            float perf = legend3dCount > 0 ? (legend3dScore / legend3dCount) : 0f;
            int grade = LegendFinale.strictGrade(perf, legend3dMiss, legend3dMaxSeals);
            send(grade / 3f, AnvilWork.LEGEND);
            waitFor = ticks;
        }
    }

    /** Blow during the 3D-item crosshair Seal of Legend trial. */
    private void legendHudBlow(Minecraft mc, BlockPos pos, Direction facing) {
        if (legendSent) {
            return;
        }
        int curDur = Math.max(20, legend3dDur - legend3dBeat * 2);
        if (legend3dTick < 0) {
            whiff(mc, pos);
            return;
        }
        float p = Mth.clamp(legend3dTick / (float) curDur, 0f, 1f);
        float off = Math.abs(p - 0.5f);
        Vec3 centre = ForgeVisuals.workCentre(pos, facing);
        if (off <= 0.09f) {
            legend3dScore += 1.0f;
            say("exquisite", 0xFFFFD848);
            hit(mc, 1.0f, centre);
            mc.level.playLocalSound(pos, SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.40f, 1.55f + 0.07f * legend3dBeat, false);
        } else if (off <= 0.19f) {
            legend3dScore += 0.65f;
            say("fine", 0xFF7AD070);
            hit(mc, 0.7f, centre);
            mc.level.playLocalSound(pos, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.35f, 1.35f, false);
        } else {
            legend3dMiss++;
            say("stray", 0xFFE05040);
            hit(mc, 0.2f, centre);
            mc.level.playLocalSound(pos, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.45f, 1.25f, false);
        }
        legend3dBeat++;
        legend3dTick = -10;
        legend3dCued = false;
        if (legend3dBeat >= legend3dCount || legend3dMiss >= legend3dMaxSeals) {
            legendSent = true;
            float perf = legend3dCount > 0 ? (legend3dScore / legend3dCount) : 0f;
            int grade = LegendFinale.strictGrade(perf, legend3dMiss, legend3dMaxSeals);
            send(grade / 3f, AnvilWork.LEGEND);
            waitFor = ticks;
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
            boolean on = at != null && px >= 0 && near(pic, at, px, 4.2f);
            result = run.clickOsu(on ? node : -1, now);
            hitPix = px;
        } else {
            int rune = -1;
            float best = 3.8f;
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
        mc.player.swing(AnvilWork.strikingHammer(mc.player) == mc.player.getMainHandItem() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        if (result == LegendFinale.RESULT_STRAY) {
            strayAt = ticks;
            mc.level.playLocalSound(pos, SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 0.7f, 0.7f, false);
            kick = 1.5f;
            return;
        }
        Vec3 where = hitPix >= 0 ? ForgeVisuals.workPoint(pos, facing(mc, pos), pic, hitPix % pic.w() + 0.5f, hitPix / pic.w() + 0.5f, flipped())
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

    /** Subtle hammer-strike impact recoil only — never forces camera rotation or idle lean when placing a blank. */
    public static void camera(PoseStack pose, float partial) {
        float k = Mth.lerp(partial, kickPrev, kick);
        float r = Mth.lerp(partial, rollPrev, roll);
        if (Math.abs(k) < 1e-3f && Math.abs(r) < 1e-3f) {
            return;
        }
        pose.mulPose(Axis.ZP.rotationDegrees(r));
        pose.mulPose(Axis.XP.rotationDegrees(k));
    }

    // ---------------------------------------------------------------- the panel on screen

    /** The panel at the top: forged-brass plaque with item icon, thermal spectrum, stage pips, rhythm crest & crosshair gauges. */
    public void renderHud(net.minecraft.client.gui.GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        var font = mc.font;
        int sw = g.guiWidth();
        int sh = g.guiHeight();
        int y0 = 7;
        String step;
        String how;
        String progress;
        net.minecraft.network.chat.MutableComponent stepComp;
        net.minecraft.network.chat.Component howComp;
        if (state == 1) {
            step = "forged";
            how = "forged";
            progress = "";
            stepComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.step.forged");
            howComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.how.forged");
        } else if (legend != null) {
            LegendFinale.Spec sp = legend.spec();
            int phase = legend.phase();
            step = "legend";
            if (phase == LegendFinale.PHASE_MEMORY_SHOW) {
                how = "legend_watch";
                progress = sp.memoryCount() + " ✦";
            } else if (phase == LegendFinale.PHASE_MEMORY_INPUT) {
                how = "legend_recall";
                progress = legend.memoryStep() + "/" + sp.memoryCount();
            } else {
                how = "legend_sparks";
                int doneOsu = 0;
                for (int sc : legend.osuScores()) {
                    if (sc >= 0) doneOsu++;
                }
                progress = doneOsu + "/" + sp.osuCount();
            }
            stepComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.step." + step);
            howComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.how." + how);
        } else if (legendHudOnly) {
            step = "legend";
            how = "legend_sparks";
            progress = Math.min(legend3dBeat, legend3dCount) + "/" + legend3dCount;
            stepComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.step.legend");
            howComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.how.legend_sparks");
        } else if (state == 2) {
            step = "cold";
            how = "cold";
            progress = "";
            ForgeFlame nextFl = ForgeFlame.byId(start.flameId());
            int nextCyc = start.cycle();
            if (mc.level != null && mc.level.getBlockEntity(start.pos()) instanceof ForgeAnvilBlockEntity anvil
                && ForgeWork.isBlank(anvil.work())) {
                nextFl = ForgeWork.requiredFlame(anvil.work());
                nextCyc = ForgeWork.currentCycle(anvil.work());
            }
            if (nextCyc > start.cycle()) {
                stepComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.step.next_cycle",
                    nextCyc + 1, Math.max(1, start.totalCycles()));
                howComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.how.next_cycle",
                    net.minecraft.network.chat.Component.translatable(nextFl.nameKey()).withStyle(nextFl.chatColor()),
                    net.minecraft.network.chat.Component.translatable(nextFl.sourceKey()).withStyle(net.minecraft.ChatFormatting.WHITE));
            } else {
                stepComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.step." + step);
                howComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.how.cold_flame",
                    net.minecraft.network.chat.Component.translatable(nextFl.nameKey()).withStyle(nextFl.chatColor()),
                    net.minecraft.network.chat.Component.translatable(nextFl.sourceKey()).withStyle(net.minecraft.ChatFormatting.WHITE));
            }
        } else if (waitingForHammer) {
            step = "equip_hammer";
            how = "equip_hammer";
            progress = (done + 1) + "/" + marks;
            var reqHammerStack = new net.minecraft.world.item.ItemStack(start.targetForce() >= 3
                ? com.example.mod_template.registry.ModItems.HEAVY_FORGE_HAMMER
                : com.example.mod_template.registry.ModItems.FORGE_HAMMER);
            stepComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.step.equip_hammer");
            howComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.how.equip_hammer",
                reqHammerStack.getHoverName());
        } else if (needsFlip()) {
            step = "flip";
            how = "flip";
            progress = done + "/" + marks;
            stepComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.step." + step);
            howComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.how." + how);
        } else if (!tempering()) {
            int cycIdx = Mth.clamp(start.cycle(), 0, 4);
            step = "cycle_" + cycIdx;
            how = "mark";
            progress = (done + 1) + "/" + marks;
            stepComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.cycle_name." + cycIdx);
            howComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.how." + how);
        } else {
            int run = Math.max(0, run(partial));
            int stageIdx = Math.min(6, run);
            step = "temper";
            how = run(partial) < 0 && ticks - unitAt < TEMPER_INTRO ? "temper_wait"
                : (run & 1) == 1 ? "temper_rev" : "temper";
            progress = Math.min(sweeps, run + 1) + "/" + sweeps + "  " + Long.bitCount(hits) + "/" + sweeps * spots + " ✦";
            stepComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.temper_stage." + stageIdx);
            howComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.how." + how);
        }
        if (!inLegend() && state == 0) {
            ForgeFlame fl = ForgeFlame.byId(start.flameId());
            stepComp = stepComp.copy()
                .append(net.minecraft.network.chat.Component.literal(" · ").withStyle(net.minecraft.ChatFormatting.DARK_GRAY))
                .append(net.minecraft.network.chat.Component.literal((start.cycle() + 1) + "/" + Math.max(1, start.totalCycles()) + " ")
                    .withStyle(net.minecraft.ChatFormatting.GRAY))
                .append(net.minecraft.network.chat.Component.translatable(fl.nameKey()).withStyle(fl.chatColor()));
            if (start.maxMatStar() >= 4 || start.materialStars() >= 3.25f) {
                stepComp = stepComp.copy().append(net.minecraft.network.chat.Component.literal(" ★★★★")
                    .withStyle(net.minecraft.ChatFormatting.GOLD));
            } else if (start.maxMatStar() == 3 || start.materialStars() >= 2.5f) {
                stepComp = stepComp.copy().append(net.minecraft.network.chat.Component.literal(" ★★★")
                    .withStyle(net.minecraft.ChatFormatting.AQUA));
            }
        }
        String tempStr = Math.round(temp) + "°C";
        String right = inLegend() ? progress : (progress.isEmpty() ? tempStr : progress + "  " + tempStr);
        int maxSealsDisp = legend != null ? legend.spec().maxSeals() : (legendHudOnly ? legend3dMaxSeals : 0);
        int sealsW = inLegend() ? maxSealsDisp * 9 + 6 : 0;
        int iconPad = 24;
        int totalSlotsPreview = marks + flipPoints.length + sweeps;
        int pipWPreview = totalSlotsPreview > 19 ? 4 : totalSlotsPreview > 13 ? 6 : 8;
        int gapPreview = totalSlotsPreview > 19 ? 1 : totalSlotsPreview > 13 ? 2 : 3;
        int minPipRowW = totalSlotsPreview * pipWPreview + Math.max(0, totalSlotsPreview - 1) * gapPreview + 20;
        int w = Mth.clamp(
            Math.max(minPipRowW, Math.max(font.width(howComp) + iconPad + 16, font.width(stepComp) + font.width(right) + sealsW + iconPad + 28)),
            262, Math.max(262, sw - 20));
        int x0 = sw / 2 - w / 2;
        boolean overheated = !inLegend() && state == 0 && temp > start.overheatTemp();
        boolean showPips = !inLegend() && state == 0 && marks > 0;
        int panelH = state == 1 ? 42 : (showPips ? 56 : 48);
        ForgeUi.PlaqueTheme theme = inLegend() ? ForgeUi.PlaqueTheme.CRIMSON_DRAGON : ForgeUi.PlaqueTheme.forTier(start.tier());
        int accent = state == 1 ? ForgeUi.COL_GREEN
            : overheated && ticks / 4 % 2 == 0 ? 0xFFFF5030
            : inLegend() ? 0xFFFFE068
            : needsFlip() && ticks / 6 % 2 == 0 ? 0xFFFFD858 : 0;

        ForgeUi.drawPlaque(g, x0, y0, w, panelH, theme, accent);
        ForgeUi.drawItemSocket(g, x0 + 6, y0 + 5, resultIcon, theme);

        int tx = x0 + 28;
        int titleCol = state == 1 ? ForgeUi.COL_GREEN
            : inLegend() ? 0xFFFFE27A : (needsFlip() || waitingForHammer) ? 0xFFFFE27A : ForgeUi.COL_GOLD;
        g.drawString(font, stepComp, tx, y0 + 5, titleCol, true);
        int rightCol = state == 1 ? ForgeUi.COL_GREEN
            : overheated ? (ticks / 4 % 2 == 0 ? 0xFFFF6848 : 0xFFFFD0B0) : ForgeUi.COL_CREAM;
        int rightX = x0 + w - 7 - font.width(right);
        if (inLegend()) {
            int curMiss = legend != null ? legend.misclicks() : legend3dMiss;
            int intact = Math.max(0, maxSealsDisp - curMiss);
            int sx = x0 + w - 7 - maxSealsDisp * 9;
            for (int i = 0; i < maxSealsDisp; i++) {
                boolean ok = i < intact;
                g.drawString(font, ok ? "✦" : "✧", sx + i * 9, y0 + 5, ok ? 0xFFFFD048 : 0xFFD03828, true);
            }
            rightX = sx - 6 - font.width(right);
        }
        g.drawString(font, right, rightX, y0 + 5, rightCol, true);
        g.drawString(font, howComp, tx, y0 + 16, 0xFFDCCEB4, false);

        // Continuous KCD2 blackbody thermal gauge spanning [scaleMin, barTop] with [minTemp..maxTemp] bracket
        int bx = x0 + 7;
        int bw = w - 14;
        int by = y0 + 29;
        if (state == 1) {
            float topQ = Math.max(startTemp, Math.max(start.overheatTemp(), 1200f));
            ForgeUi.drawHeatGauge(g, bx, by, bw, 6, temp, 20f, topQ,
                ForgeWork.QUENCH_MIN_C, topQ, topQ + 50f, false, ticks);
        } else {
            float scaleMin = Math.max(20f, start.minTemp() - 120f);
            float barTop = Math.max(startTemp, Math.max(start.overheatTemp() + 65f, start.minTemp() + 140f));
            ForgeUi.drawHeatGauge(g, bx, by, bw, 6, temp, scaleMin, barTop,
                start.minTemp(), start.maxTemp(), start.overheatTemp(), false, ticks);
        }

        // Framed stage stepper + strike quality pips along bottom strip of panel
        if (showPips) {
            int py = y0 + 43;
            int totalSlots = marks + flipPoints.length + sweeps; // marks + flip diamonds + multi-stage temper pips
            int pipW = totalSlots > 19 ? 4 : totalSlots > 13 ? 6 : 8;
            int gap = totalSlots > 19 ? 1 : totalSlots > 13 ? 2 : 3;
            int rowW = totalSlots * pipW + (totalSlots - 1) * gap;
            int px = sw / 2 - rowW / 2;
            int nextFlipIdx = 0;
            for (int m = 0; m < marks; m++) {
                while (nextFlipIdx < flipPoints.length && flipPoints[nextFlipIdx] == m) {
                    boolean doneFlip = flipsDone > nextFlipIdx;
                    boolean curFlip = needsFlip() && flipsDone == nextFlipIdx;
                    int fc = curFlip ? (ticks / 5 % 2 == 0 ? 0xFFFFE67A : 0xFFFFA830)
                        : doneFlip ? 0xFF60D888 : 0xFF4A3E34;
                    g.fill(px, py - 1, px + pipW, py + 6, 0xCC120B08);
                    g.fill(px + 2, py, px + pipW - 2, py + 5, fc);
                    g.fill(px + 1, py + 1, px + pipW - 1, py + 4, fc);
                    px += pipW + gap;
                    nextFlipIdx++;
                }
                int gr = markGrades[m];
                int col;
                if (gr >= 0) {
                    col = gr == 3 ? 0xFFFFD048 : gr == 2 ? 0xFF7AD870 : gr == 1 ? 0xFFE08A40 : 0xFFE04438;
                } else if (m < done) {
                    col = 0xFF98A88A; // struck in an earlier heat before reheat
                } else if (m == done && !needsFlip() && !tempering()) {
                    col = ticks / 5 % 2 == 0 ? 0xFFFFF4C8 : 0xFFD8B048;
                } else {
                    col = 0xFF3E3228;
                }
                g.fill(px - 1, py, px + pipW + 1, py + 6, 0xCC120B08);
                g.fill(px, py + 1, px + pipW, py + 5, col);
                if (gr >= 2) {
                    g.fill(px, py + 1, px + pipW, py + 2, 0x44FFFFFF);
                }
                px += pipW + gap;
            }
            // Multi-stage tempering progress pips (one pip per tempering pass!)
            int curRun = tempering() ? Math.max(0, run(partial)) : -1;
            for (int r = 0; r < sweeps; r++) {
                int tc;
                if (!tempering()) {
                    tc = 0xFF3E3228;
                } else if (r < curRun) {
                    tc = 0xFF7AD870;
                } else if (r == curRun) {
                    tc = ticks / 4 % 2 == 0 ? 0xFFC488FF : 0xFFFFD058;
                } else {
                    tc = 0xFF4A3A52;
                }
                g.fill(px - 1, py - 1, px + pipW + 1, py + 6, 0xCC120B08);
                g.fill(px, py, px + pipW, py + 5, tc);
                px += pipW + gap;
            }
        }

        // KCD2 Rhythm Combo crest pill beside top plaque
        if (streak >= 2 && state == 0) {
            boolean flow = streak >= 3;
            var crest = net.minecraft.network.chat.Component.translatable(
                flow ? "hud.mod_template.forge.rhythm_flow" : "hud.mod_template.forge.rhythm_streak", streak);
            int pillBg = flow ? 0xCC4A2C0E : 0xB82A1C10;
            int pillRim = flow ? (ticks / 5 % 2 == 0 ? 0xFFFFE270 : ForgeUi.BRASS_HI) : ForgeUi.BRASS_MID;
            int pillTxt = flow ? 0xFFFFE87A : 0xFFE8C878;
            ForgeUi.drawPill(g, font, x0 + w + 5, y0 + 3, crest, pillBg, pillRim, pillTxt);
        }

        if ((scorch >= ForgeWork.SCORCH_SINGED || overheated) && state == 0) {
            int stage = ForgeWork.scorchStage(scorch);
            var badge = overheated
                ? net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.overheat_badge")
                : net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.scorch_badge", Math.round(scorch * 100));
            int bc = overheated || stage >= 3 ? 0xFFFF5038 : stage == 2 ? 0xFFFF8830 : 0xFFFFD858;
            int pw = ForgeUi.pillWidth(font, badge);
            ForgeUi.drawPill(g, font, sw / 2 - pw / 2, y0 + panelH + 4, badge, 0xCC240B08, bc, bc);
        }

        // KCD2 Diegetic Crosshair Twin-Gauge: sleek timing sync bar + hold-to-charge power bar right below crosshair
        if (state == 0 && legendHudOnly && !legendSent) {
            int gw = 108;
            int gx = sw / 2 - gw / 2;
            int gy = sh / 2 + 24;
            int gh = 7;
            g.fill(gx - 2, gy - 2, gx + gw + 2, gy + gh + 2, 0xCC3A1216);
            g.fill(gx - 1, gy - 1, gx + gw + 1, gy + gh + 1, 0xFFFFD248);
            g.fill(gx, gy, gx + gw, gy + gh, 0xE01A0C10);
            int z0 = gx + Math.round(gw * 0.31f);
            int z1 = gx + Math.round(gw * 0.69f);
            int c0 = gx + Math.round(gw * 0.41f);
            int c1 = gx + Math.round(gw * 0.59f);
            g.fill(z0, gy, z1, gy + gh, 0xFF3E8E50);
            g.fill(c0, gy, c1, gy + gh, 0xFFFFD248);
            int curDur = Math.max(20, legend3dDur - legend3dBeat * 2);
            if (legend3dTick >= 0) {
                float p = Mth.clamp((legend3dTick + partial) / (float) curDur, 0f, 1f);
                int curX = gx + Math.round(gw * p);
                boolean inCore = Math.abs(p - 0.5f) <= 0.09f;
                g.fill(curX - 2, gy - 2, curX + 2, gy + gh + 2, inCore ? 0xFFFFFFFF : 0xFFFFE678);
            }
        } else if (state == 0 && !inLegend() && tempering() && forming() == null) {
            int run = run(partial);
            if (run >= 0) {
                int gw = 108;
                int gx = sw / 2 - gw / 2;
                int gy = sh / 2 + 24;
                int gh = 6;
                g.fill(gx - 1, gy - 1, gx + gw + 1, gy + gh + 1, 0xCC120B08);
                g.fill(gx, gy, gx + gw, gy + gh, 0xCC241812);
                for (int k = 0; k < spots; k++) {
                    int idx = run * spots + k;
                    boolean hitSpot = (hits & (1L << idx)) != 0L;
                    int xA = gx + Math.round(gw * Mth.clamp(windowsAll[idx * 2], 0f, 1f));
                    int xB = gx + Math.round(gw * Mth.clamp(windowsAll[idx * 2 + 1], 0f, 1f));
                    g.fill(xA, gy, xB, gy + gh, hitSpot ? 0xFF56D878 : 0xFFFF9A28);
                }
                int lx = gx + Math.round(gw * Mth.clamp(line(partial), 0f, 1f));
                g.fill(lx - 1, gy - 2, lx + 2, gy + gh + 2, 0xFFFFFFFF);
            }
        } else if (state == 0 && !inLegend() && !tempering() && !needsFlip() && flipAnim <= 0 && !waitingForHammer) {
            float liveShare = share(partial);
            int gw = 84;
            int gx = sw / 2 - gw / 2;
            int gy = sh / 2 + 24;
            if (liveShare >= 0f) {
                float zone = Math.max(0.18f, MARK_ZONE[stage()] * start.size());
                float core = Math.max(0.068f, MARK_CORE[stage()] * start.size());
                int th = 4;
                g.fill(gx - 1, gy - 1, gx + gw + 1, gy + th + 1, 0xCC120B08);
                g.fill(gx, gy, gx + gw, gy + th, 0xCC261D17);
                int z0 = gx + Math.round(gw * Mth.clamp(0.5f - zone / 2f, 0f, 1f));
                int z1 = gx + Math.round(gw * Mth.clamp(0.5f + zone / 2f, 0f, 1f));
                int c0 = gx + Math.round(gw * Mth.clamp(0.5f - core / 2f, 0f, 1f));
                int c1 = gx + Math.round(gw * Mth.clamp(0.5f + core / 2f, 0f, 1f));
                g.fill(z0, gy, z1, gy + th, 0xFF3A8E4A);
                g.fill(c0, gy, c1, gy + th, 0xFFFFD248);
                int curX = gx + Math.round(gw * Mth.clamp(liveShare, 0f, 1f));
                boolean inCore = Math.abs(liveShare - 0.5f) <= core / 2f;
                g.fill(curX - 1, gy - 1, curX + 2, gy + th + 1, inCore ? 0xFFFFF8C0 : 0xFFFFFFFF);
                gy += th + 4;
            }
            if (usesCharge()) {
                int ch = 6;
                int s0 = gx + Math.round(gw * Mth.clamp(chargeMin() / CHARGE_BAR_MAX, 0f, 1f));
                int s1 = gx + Math.round(gw * Mth.clamp(chargeMax() / CHARGE_BAR_MAX, 0f, 1f));
                var fLbl = net.minecraft.network.chat.Component.translatable(
                    start.targetForce() >= 3 ? "hud.mod_template.forge.hammer_heavy" : "hud.mod_template.forge.hammer_light");
                if (charging) {
                    float c = Mth.clamp((chargeTicks + partial) / (float) CHARGE_FULL_TICKS, 0f, CHARGE_BAR_MAX);
                    boolean inSweet = c >= chargeMin() && c <= chargeMax() + 0.10f;
                    boolean overC = c > chargeMax() + 0.10f;
                    int rimCol = overC ? 0xFFFF4628 : inSweet ? 0xFFFFE878 : ForgeUi.BRASS_MID;
                    g.fill(gx - 1, gy - 1, gx + gw + 1, gy + ch + 1, rimCol);
                    g.fill(gx, gy, gx + gw, gy + ch, 0xD4241A13);
                    g.fill(s0, gy, s1, gy + ch, 0xFF6E5216);
                    int fillCol = overC ? 0xFFFF4628 : inSweet ? 0xFFFFE66A : 0xFFE6802C;
                    int fillW = Math.round(gw * (c / CHARGE_BAR_MAX));
                    g.fill(gx, gy, gx + fillW, gy + ch, fillCol);
                    if (fillW > 0) {
                        g.fill(gx, gy, gx + fillW, gy + 1, 0x44FFFFFF);
                    }
                    g.fill(s0, gy - 1, s1, gy, 0xFFFFDC60);
                    g.fill(s0, gy + ch, s1, gy + ch + 1, 0xFFFFDC60);
                    g.drawString(font, fLbl, gx + gw + 5, gy - 1, inSweet ? 0xFFFFE878 : ForgeUi.COL_MUTED, true);
                } else {
                    // Ready preview bar so players always see the golden charge sweet spot before holding LMB
                    g.fill(gx - 1, gy - 1, gx + gw + 1, gy + ch + 1, 0xA05A4632);
                    g.fill(gx, gy, gx + gw, gy + ch, 0xA01C1410);
                    g.fill(s0, gy, s1, gy + ch, 0x906E5216);
                    g.fill(s0, gy - 1, s1, gy, 0xB0DCA848);
                    g.fill(s0, gy + ch, s1, gy + ch + 1, 0xB0DCA848);
                    g.drawString(font, fLbl, gx + gw + 5, gy - 1, 0xFFB8A690, false);
                    var cue = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.charge_ready_cue");
                    g.drawCenteredString(font, cue, sw / 2, gy + ch + 3, 0xFFDCC492);
                }
            }
        } else if (needsFlip()) {
            int pulseCol = ticks / 6 % 2 == 0 ? 0xFFFFEC88 : 0xFFFFB83C;
            var flipComp = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.flip_prompt");
            int pw = ForgeUi.pillWidth(font, flipComp);
            ForgeUi.drawPill(g, font, sw / 2 - pw / 2, sh / 2 + 22, flipComp, 0xCC24180E, pulseCol, pulseCol);
        }

        // the word of the last blow, by the crosshair
        float age = ticks + partial - wordAt;
        if (!word.isEmpty() && age < 24) {
            int alpha = Mth.clamp(Math.round(255 * (1 - age / 24f)), 16, 255);
            float scale = age < 4 ? 1.4f - age * 0.1f : 1f;
            g.pose().pushPose();
            g.pose().translate(sw / 2f, sh / 2f + 10 - age * 0.4f, 0);
            g.pose().scale(scale, scale, 1);
            g.drawCenteredString(font, net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.word." + word), 0, 0,
                (wordColor & 0xFFFFFF) | alpha << 24);
            g.pose().popPose();
        }
    }
}
