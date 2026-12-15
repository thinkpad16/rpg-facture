package com.example.mod_template.client.smith;

import com.example.mod_template.forge.ForgeAnvilBlock;
import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.net.ForgePayloads;
import com.example.mod_template.smith.AnvilWork;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.ForgingRecipes;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * «Насадка», the client's half: a fitting just put on a bare blade sits loose, and a gold square closes in on it, as on
 * the forging marks. A blow of the hammer (left click) as the square lies on the frame drives it home tight; a little off,
 * snug; late or wide of it, loose. The grade goes to the server, which hears it and notes it on the piece.
 */
public final class SeatSession {

    /** Ticks from the fitting going on to the square lighting: its run onto the blade plays first. */
    private static final int LEAD_IN = 12;
    private static final int MARK_TICKS = 26;
    private static final float ZONE = 0.30f;
    private static final float CORE = 0.11f;
    /** How long past the heart the square waits before the fitting is left loose. */
    private static final float GIVE_UP = 1.3f;

    @Nullable
    private static SeatSession active;
    /** The last loose fitting a session was made for (its time), so one fitting is played once. */
    private static long lastSeen = Long.MIN_VALUE;

    private final BlockPos pos;
    private final long at;
    private final int mark;
    private int ticks;
    private boolean sent;
    private int endIn = -1;
    // the word of the blow, by the crosshair
    private String word = "";
    private int wordColor;
    private int wordAt = -100;
    private int grade;

    private SeatSession(BlockPos pos, long at, int mark) {
        this.pos = pos;
        this.at = at;
        this.mark = mark;
    }

    /** The seating at this anvil, while its square runs. */
    @Nullable
    public static SeatSession at(BlockPos pos) {
        SeatSession a = active;
        return a != null && !a.sent && a.pos.equals(pos) ? a : null;
    }

    /** Any seating going on or just over (for the word by the crosshair). */
    @Nullable
    public static SeatSession current() {
        return active;
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            active = null;
            return;
        }
        SeatSession a = active;
        if (a != null) {
            a.ticks++;
            if (a.endIn > 0 && --a.endIn == 0) {
                active = null;
            } else if (!a.sent) {
                a.tickSelf(mc);
            }
            return;
        }
        // a fitting I just put on, loose on an anvil near me: its square lights
        BlockPos near = mc.player.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(near.offset(-5, -3, -5), near.offset(5, 3, 5))) {
            if (!(mc.level.getBlockEntity(p) instanceof ForgeAnvilBlockEntity anvil)) {
                continue;
            }
            ItemStack work = anvil.work();
            CompoundTag loose = ForgeWork.isBare(work) ? ForgeWork.loose(work) : null;
            if (loose == null || !loose.hasUUID("by") || !mc.player.getUUID().equals(loose.getUUID("by"))) {
                continue;
            }
            long time = loose.getLong("at");
            if (time == lastSeen || mc.level.getGameTime() - time > 40) {
                continue;
            }
            lastSeen = time;
            active = new SeatSession(p.immutable(), time, markPixel(work, loose));
            return;
        }
    }

    private void tickSelf(Minecraft mc) {
        if (!(mc.level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil) || ForgeWork.loose(anvil.work()) == null
            || ForgeWork.loose(anvil.work()).getLong("at") != at || mc.player.distanceToSqr(Vec3.atCenterOf(pos)) > 49) {
            // seated some other way (another fitting went on, the piece was taken): nothing to play
            sent = true;
            endIn = 1;
            return;
        }
        if (share(0) > GIVE_UP) {
            settle(1, "loose", 0xFFE08A40);
            mc.level.playLocalSound(pos, SoundEvents.CHAIN_STEP, SoundSource.PLAYERS, 0.6f, 1.2f, false);
        }
    }

    /** How far the square has run: lit at 0, on the frame at 0.5, closed on the heart at 1; -1 before it lights. */
    private float share(float partial) {
        float t = ticks + partial - LEAD_IN;
        return t < 0 ? -1 : t / MARK_TICKS;
    }

    /** The fitting's square on the metal this frame, or null (for the anvil's drawing). */
    @Nullable
    public static ForgePixels.Overlay overlayAt(BlockPos pos, float partial) {
        SeatSession a = at(pos);
        if (a == null || a.mark < 0) {
            return null;
        }
        float share = a.share(partial);
        if (share < 0) {
            return null;
        }
        ForgePixels.Overlay o = new ForgePixels.Overlay();
        o.mark = a.mark;
        o.share = Math.min(share, 1.15f);
        o.zone = ZONE;
        o.core = CORE;
        return o;
    }

    /** The hammer comes down: graded by the square's moment and how near the blow falls to it. */
    public void strike(Minecraft mc) {
        if (sent || mc.player == null || mc.level == null) {
            return;
        }
        mc.player.swing(InteractionHand.MAIN_HAND);
        float share = share(0);
        if (share < 0) {
            // before the square lights: too soon, the fitting has not even settled on the blade
            mc.level.playLocalSound(pos, SoundEvents.ANVIL_STEP, SoundSource.PLAYERS, 0.5f, 0.7f, false);
            say("early", 0xFFE08A40);
            return;
        }
        if (!(mc.level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil)) {
            return;
        }
        ForgeVisuals.Shown shown = ForgeVisuals.shown(anvil.work());
        Direction facing = facing(mc);
        float d = 0f;
        if (shown != null && mark >= 0) {
            ForgePixels.Picture pic = shown.pic();
            float[] hit = ForgeVisuals.pickWork(pos, facing, pic, mc.player.getEyePosition(), mc.player.getViewVector(1f));
            if (hit == null) {
                mc.level.playLocalSound(pos, SoundEvents.ANVIL_STEP, SoundSource.PLAYERS, 0.5f, 0.7f, false);
                say("whiff", 0xFFB0A090);
                return; // off the piece: the hammer rings on the anvil, the square waits
            }
            d = (float) Math.hypot(hit[0] - (mark % pic.w() + 0.5f), hit[1] - (mark / pic.w() + 0.5f)) * 16f / pic.size();
            if (d > 6f) {
                mc.level.playLocalSound(pos, SoundEvents.ANVIL_STEP, SoundSource.PLAYERS, 0.5f, 0.7f, false);
                say("wide", 0xFFB0A090);
                return;
            }
        }
        float off = Math.abs(share - 0.5f);
        int g = share > 0.5f + ZONE / 2 ? 1 : off <= CORE / 2 ? 3 : off <= ZONE / 2 ? 2 : 1;
        if (d > 3f) {
            g = Math.max(1, g - 1); // on the fitting but off its heart
        }
        String w = g == 3 ? "tight" : g == 2 ? "snug" : share < 0.5f ? "early" : "late";
        settle(g, w, g == 3 ? 0xFFFFC83C : g == 2 ? 0xFF7AD070 : 0xFFE08A40);
        Vec3 where = shown != null && mark >= 0
            ? ForgeVisuals.workPoint(pos, facing, shown.pic(), mark % shown.pic().w() + 0.5f, mark / shown.pic().w() + 0.5f)
            : ForgeVisuals.workCentre(pos, facing);
        var rnd = mc.level.random;
        // a cold blow: no fire, a few bright chips and a puff of the fitting's dust
        for (int i = 0; i < 2 + 3 * g; i++) {
            mc.level.addParticle(ParticleTypes.CRIT, where.x, where.y + 0.02, where.z,
                (rnd.nextDouble() - 0.5) * 0.3, 0.08 + rnd.nextDouble() * 0.18, (rnd.nextDouble() - 0.5) * 0.3);
        }
        if (g == 3) {
            mc.level.addParticle(ParticleTypes.FLASH, where.x, where.y + 0.05, where.z, 0, 0, 0);
        }
        mc.level.addParticle(new ItemParticleOption(ParticleTypes.ITEM, anvil.work()), where.x, where.y + 0.03, where.z,
            0, 0.05, 0);
    }

    private void settle(int g, String w, int colour) {
        sent = true;
        grade = g;
        endIn = 26;
        say(w, colour);
        ClientPlayNetworking.send(new ForgePayloads.Strike(pos, g / 3f, AnvilWork.SEAT));
    }

    private void say(String key, int colour) {
        word = key;
        wordColor = colour;
        wordAt = ticks;
    }

    private Direction facing(Minecraft mc) {
        BlockState s = mc.level.getBlockState(pos);
        return s.getBlock() instanceof ForgeAnvilBlock ? s.getValue(ForgeAnvilBlock.FACING) : Direction.SOUTH;
    }

    /**
     * The pixel at the heart of the fitting just put on: among the pixels it revealed (from where the blade showed
     * before), the one nearest their middle.
     */
    private static int markPixel(ItemStack work, CompoundTag loose) {
        ForgeVisuals.Shown shown = ForgeVisuals.shown(work);
        if (shown == null || shown.fit() == null) {
            return -1;
        }
        ForgePixels.Fitting fit = shown.fit();
        int[] now = ForgeWork.fittedUnits(work, ForgingRecipes.CLIENT);
        int[] before = now.clone();
        int k = loose.getBoolean("grip") ? 0 : 2;
        before[k] = Math.max(0, before[k] - Math.max(1, loose.getInt("n")));
        int[] from = fit.revealed(before);
        int[] to = fit.revealed(now);
        ForgePixels.Picture pic = shown.pic();
        int w = pic.w();
        float sx = 0;
        float sy = 0;
        int count = 0;
        java.util.List<Integer> pixels = new java.util.ArrayList<>();
        for (int i = 0; i < fit.group.length; i++) {
            int g = fit.group[i];
            if (g < 0) {
                continue;
            }
            if (fit.order[i] >= from[g] && fit.order[i] < to[g]) {
                pixels.add(i);
                sx += i % w;
                sy += i / w;
                count++;
            }
        }
        if (count == 0) {
            return -1;
        }
        sx /= count;
        sy /= count;
        int best = -1;
        float bestD = Float.MAX_VALUE;
        for (int i : pixels) {
            float d = (i % w - sx) * (i % w - sx) + (i / w - sy) * (i / w - sy);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    /** The word of the blow by the crosshair, and while the square runs, what to do. */
    public void renderHud(net.minecraft.client.gui.GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        var font = mc.font;
        int sw = g.guiWidth();
        if (!sent && share(partial) >= 0) {
            var how = net.minecraft.network.chat.Component.translatable("hud.mod_template.forge.how.seat");
            int w = font.width(how) + 12;
            g.fill(sw / 2 - w / 2, 6, sw / 2 + w / 2, 20, 0xA0201008);
            g.fill(sw / 2 - w / 2, 20, sw / 2 + w / 2, 21, 0xC0C89A40);
            g.drawCenteredString(font, how, sw / 2, 9, 0xFFE8DCC0);
        }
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
