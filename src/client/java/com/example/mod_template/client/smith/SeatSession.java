package com.example.mod_template.client.smith;

import com.example.mod_template.registry.ModSounds;
import com.example.mod_template.forge.ForgeAnvilBlock;
import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.net.ForgePayloads;
import com.example.mod_template.smith.AnvilWork;
import com.example.mod_template.smith.ForgeRules;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.ForgingRecipes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * «Насадка», the client's half: a fitting just put on a bare blade sits loose and must be driven home through a
 * deliberate multi-blow sequence (3 blows for Common/Rare, 4 for Epic, 5 for Legendary) so assembly feels weighted
 * and authentic instead of finishing on one sudden tap. Each blow grades timing &amp; aim (loose/snug/tight), displays
 * progress pips in the brass HUD card, and sends the averaged grade to the server once the final rivet locks home.
 */
public final class SeatSession {

    @Nullable
    private static SeatSession active;
    /** The last loose fitting a session was made for (its time), so one fitting is played once. */
    private static long lastSeen = Long.MIN_VALUE;

    private final BlockPos pos;
    private final long at;
    private final int[] marks;
    private final int totalBlows;
    private final ForgeRules.Seat rules;
    /** Two numbers to a blow, for the server to judge: ticks since its mark lit (−1: let pass), how far aside. */
    private final int[] moves;
    private final int tier;
    private final int remainingFittings;
    private final int[] blowGrades;
    private final ItemStack resultIcon;
    private int blowIndex;
    private int blowStartTick;
    private int ticks;
    private boolean sent;
    private int endIn = -1;
    // the word of the blow, by the crosshair
    private String word = "";
    private int wordColor;
    private int wordAt = -100;

    private SeatSession(BlockPos pos, long at, int[] marks, int tier, int potionLvl, int remainingFittings, ItemStack resultIcon) {
        this.pos = pos;
        this.at = at;
        this.rules = ForgeRules.Seat.of(tier, potionLvl);
        this.totalBlows = rules.blows();
        this.moves = new int[totalBlows * 2];
        this.marks = marks;
        this.tier = tier;
        this.remainingFittings = remainingFittings;
        this.resultIcon = resultIcon;
        this.blowGrades = new int[totalBlows];
        Arrays.fill(this.blowGrades, -1);
        this.blowStartTick = ForgeRules.Seat.LEAD_IN;
    }

    /** The seating at this anvil, while blows remain. */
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

    /** Subtle 0..1 hammer anticipation lift while a riveting square is closing toward its golden frame. */
    public static float hammerAnticipation(float partial) {
        SeatSession a = active;
        if (a == null || a.sent) {
            return 0f;
        }
        float sh = a.share(partial);
        if (sh < 0f || sh > 0.72f) {
            return 0f;
        }
        return Mth.sin(Mth.clamp(sh / 0.55f, 0f, 1f) * Mth.HALF_PI);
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
        // a fitting I just put on, loose on an anvil near me: its multi-blow sequence lights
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
            int tier = ForgeWork.tier(work);
            int potionLvl = com.example.mod_template.alchemy.ProfessionEffects.level(mc.player,
                com.example.mod_template.alchemy.ProfessionEffects.SMITHS_PRECISION);
            int rem = 0;
            for (var mp : ForgeWork.missingFittings(work, ForgingRecipes.CLIENT)) {
                rem += mp.count();
            }
            ForgeWork.Work wk = ForgeWork.read(work);
            ItemStack icon = wk != null
                ? new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(wk.recipe()))
                : work.copyWithCount(1);
            active = new SeatSession(p.immutable(), time, markPixels(work, loose, ForgeRules.Seat.blowsForTier(tier)), tier, potionLvl, rem, icon);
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
        if (ticks == blowStartTick) {
            mc.level.playLocalSound(pos, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS,
                0.30f, 1.25f + 0.10f * blowIndex, false);
        }
        if (share(0) > ForgeRules.Seat.GIVE_UP) {
            mc.level.playLocalSound(pos, SoundEvents.CHAIN_STEP, SoundSource.PLAYERS, 0.6f, 1.15f, false);
            moves[blowIndex * 2] = -1;
            recordBlow(1, "loose", 0xFFE08A40);
        }
    }

    private int currentMark() {
        return marks.length == 0 ? -1 : marks[Math.min(blowIndex, marks.length - 1)];
    }

    private int currentMarkTicks() {
        return rules.ticks(blowIndex);
    }

    /** How far the active blow's square has run: lit at 0, on the frame at 0.5, closed on the heart at 1; -1 before it lights. */
    private float share(float partial) {
        float t = ticks + partial - blowStartTick;
        return t < 0 ? -1 : t / currentMarkTicks();
    }

    /** The fitting's square on the metal this frame, or null (for the anvil's drawing). */
    @Nullable
    public static ForgePixels.Overlay overlayAt(BlockPos pos, float partial) {
        SeatSession a = at(pos);
        if (a == null) {
            return null;
        }
        int mk = a.currentMark();
        if (mk < 0) {
            return null;
        }
        float share = a.share(partial);
        ForgePixels.Overlay o = new ForgePixels.Overlay();
        if (share < 0) {
            o.nextMark = mk;
            return o;
        }
        o.mark = mk;
        o.share = Math.min(share, 1.15f);
        o.zone = a.rules.zone();
        o.core = a.rules.core();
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
            // before the square lights: too soon, wait for the next rivet mark
            mc.level.playLocalSound(pos, ModSounds.FORGE_MISS, SoundSource.PLAYERS, 0.5f, 0.7f, false);
            say("early", 0xFFE08A40);
            return;
        }
        if (!(mc.level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil)) {
            return;
        }
        int mk = currentMark();
        ForgeVisuals.Shown shown = ForgeVisuals.shown(anvil.work());
        Direction facing = facing(mc);
        float d = 0f;
        if (shown != null && mk >= 0) {
            ForgePixels.Picture pic = shown.pic();
            float[] hit = ForgeVisuals.pickWork(pos, facing, pic, mc.player.getEyePosition(), mc.player.getViewVector(1f));
            if (hit == null) {
                mc.level.playLocalSound(pos, ModSounds.FORGE_MISS, SoundSource.PLAYERS, 0.5f, 0.7f, false);
                say("whiff", 0xFFB0A090);
                return; // off the piece: the hammer rings on the anvil, the square waits
            }
            d = (float) Math.hypot(hit[0] - (mk % pic.w() + 0.5f), hit[1] - (mk / pic.w() + 0.5f)) * 16f / pic.size();
            if (d > 6f) {
                mc.level.playLocalSound(pos, ModSounds.FORGE_MISS, SoundSource.PLAYERS, 0.5f, 0.7f, false);
                say("wide", 0xFFB0A090);
                return;
            }
        }
        int since = ticks - blowStartTick;
        int aside = Math.round(d * 100f);
        int g = rules.grade(blowIndex, since, aside);
        moves[blowIndex * 2] = since;
        moves[blowIndex * 2 + 1] = aside;
        String w = g == 3 ? "tight" : g == 2 ? "snug" : share < 0.5f ? "early" : "late";
        int col = g == 3 ? 0xFFFFC83C : g == 2 ? 0xFF7AD070 : 0xFFE08A40;
        Vec3 where = shown != null && mk >= 0
            ? ForgeVisuals.workPoint(pos, facing, shown.pic(), mk % shown.pic().w() + 0.5f, mk / shown.pic().w() + 0.5f)
            : ForgeVisuals.workCentre(pos, facing);
        var rnd = mc.level.random;
        // a cold blow: bright chips, rising metallic pitch per rivet blow + first-person hammer recoil
        ForgeSession.pulseTap(g / 3f);
        float pitchStep = 0.08f * blowIndex;
        if (g == 3) {
            mc.level.playLocalSound(pos, ModSounds.FORGE_FIT, SoundSource.PLAYERS, 0.32f, 1.42f + pitchStep, false);
            mc.level.playLocalSound(pos, SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 0.38f, 1.48f + pitchStep, false);
            mc.level.addParticle(ParticleTypes.FLASH, where.x, where.y + 0.05, where.z, 0, 0, 0);
        } else if (g == 2) {
            mc.level.playLocalSound(pos, ModSounds.FORGE_FIT, SoundSource.PLAYERS, 0.28f, 1.24f + pitchStep, false);
        } else {
            mc.level.playLocalSound(pos, SoundEvents.CHAIN_STEP, SoundSource.PLAYERS, 0.55f, 1.08f, false);
        }
        for (int i = 0; i < 2 + 3 * g; i++) {
            mc.level.addParticle(ParticleTypes.CRIT, where.x, where.y + 0.02, where.z,
                (rnd.nextDouble() - 0.5) * 0.3, 0.08 + rnd.nextDouble() * 0.18, (rnd.nextDouble() - 0.5) * 0.3);
        }
        mc.level.addParticle(new ItemParticleOption(ParticleTypes.ITEM, anvil.work()), where.x, where.y + 0.03, where.z,
            0, 0.05, 0);
        recordBlow(g, w, col);
    }

    private void recordBlow(int g, String w, int colour) {
        if (blowIndex < blowGrades.length) {
            blowGrades[blowIndex] = g;
        }
        blowIndex++;
        say(w, colour);
        if (blowIndex >= totalBlows) {
            sent = true;
            endIn = 26;
            ClientPlayNetworking.send(new ForgePayloads.Strike(pos, AnvilWork.SEAT, moves));
        } else {
            blowStartTick = ticks + ForgeRules.Seat.BLOW_GAP;
        }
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
     * Picks {@code count} well-spaced pixels across the newly revealed fitting so each blow seats a distinct spot
     * along the grip, guard, strap, or gem setting.
     */
    private static int[] markPixels(ItemStack work, CompoundTag loose, int count) {
        ForgeVisuals.Shown shown = ForgeVisuals.shown(work);
        if (shown == null || shown.fit() == null) {
            int[] none = new int[count];
            Arrays.fill(none, -1);
            return none;
        }
        ForgePixels.Fitting fit = shown.fit();
        int[] now = ForgeWork.fittedUnits(work, ForgingRecipes.CLIENT);
        int[] before = now.clone();
        int k = loose.getBoolean("grip") ? 0 : 2;
        before[k] = Math.max(0, before[k] - Math.max(1, loose.getInt("n")));
        int[] from = fit.revealed(before);
        int[] to = fit.revealed(now);
        List<Integer> pixels = new ArrayList<>();
        for (int i = 0; i < fit.group.length; i++) {
            int g = fit.group[i];
            if (g >= 0 && fit.order[i] >= from[g] && fit.order[i] < to[g]) {
                pixels.add(i);
            }
        }
        int[] out = new int[count];
        if (pixels.isEmpty()) {
            Arrays.fill(out, -1);
            return out;
        }
        // Order pixels along the fitting's reveal order so blows step neatly from tang to pommel / edge to edge.
        pixels.sort(java.util.Comparator.comparingInt(i -> fit.order[i]));
        for (int b = 0; b < count; b++) {
            int idx = count == 1 ? pixels.size() / 2
                : Math.min(pixels.size() - 1, Math.round(b * (pixels.size() - 1) / (float) (count - 1)));
            out[b] = pixels.get(idx);
        }
        return out;
    }

    /** The word of the blow by the crosshair, and while the blows run, a forged-brass timing plaque with rivet pips. */
    public void renderHud(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        var font = mc.font;
        int sw = g.guiWidth();
        if (!sent) {
            float sh = share(partial);
            var title = Component.translatable("hud.mod_template.forge.step.seat")
                .append(Component.literal(" · " + Math.min(blowIndex + 1, totalBlows) + "/" + totalBlows)
                    .withStyle(ChatFormatting.YELLOW));
            if (tier >= 4) {
                title = title.copy().append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable(tier >= 5 ? "hud.mod_template.tier.5" : "hud.mod_template.tier.4")
                        .withStyle(tier >= 5 ? ChatFormatting.GOLD : ChatFormatting.LIGHT_PURPLE));
            }
            var right = remainingFittings <= 0
                ? Component.translatable("hud.mod_template.forge.seat.last")
                : Component.translatable("hud.mod_template.forge.seat.left", remainingFittings);
            var how = Component.translatable("hud.mod_template.forge.how.seat");
            int iconPad = 24;
            int w = Mth.clamp(Math.max(font.width(how) + iconPad + 16, font.width(title) + font.width(right) + iconPad + 28),
                244, Math.max(244, sw - 20));
            int x0 = sw / 2 - w / 2;
            int y0 = 6;
            int panelH = 54;
            ForgeUi.drawPlaque(g, x0, y0, w, panelH, remainingFittings <= 0 ? ForgeUi.COL_GOLD : 0);
            ForgeUi.drawItemSocket(g, x0 + 6, y0 + 5, resultIcon);

            int tx = x0 + 28;
            g.drawString(font, title, tx, y0 + 5, ForgeUi.COL_GOLD, true);
            g.drawString(font, right, x0 + w - 7 - font.width(right), y0 + 5,
                remainingFittings <= 0 ? ForgeUi.COL_GREEN : ForgeUi.COL_CREAM, true);
            g.drawString(font, how, tx, y0 + 16, 0xFFDCCEB4, false);

            // Framed timing bar
            int bx = x0 + 7;
            int bw = w - 14;
            int by = y0 + 29;
            g.fill(bx - 1, by - 1, bx + bw + 1, by + 7, 0xFF100A07);
            g.fill(bx, by, bx + bw, by + 6, 0xFF281F18);
            int z0 = bx + Math.round(bw * Mth.clamp(0.5f - rules.zone() / 2f, 0f, 1f));
            int z1 = bx + Math.round(bw * Mth.clamp(0.5f + rules.zone() / 2f, 0f, 1f));
            int c0 = bx + Math.round(bw * Mth.clamp(0.5f - rules.core() / 2f, 0f, 1f));
            int c1 = bx + Math.round(bw * Mth.clamp(0.5f + rules.core() / 2f, 0f, 1f));
            g.fill(z0, by, z1, by + 6, 0xFF3E8E4C);
            g.fill(c0, by, c1, by + 6, 0xFFFFD048);
            g.fill(z0, by, z1, by + 1, 0x44FFFFFF);
            if (sh >= 0f) {
                int cx = bx + Math.round(bw * Mth.clamp(sh, 0f, 1f));
                boolean inCore = Math.abs(sh - 0.5f) <= rules.core() / 2f;
                g.fill(cx - 1, by - 2, cx + 2, by + 8, inCore ? 0xFFFFF8C0 : 0xFFFFFFFF);
            }

            // Framed rivet progress pips underneath the timing bar
            int pipW = 14;
            int pipGap = 5;
            int totalPipW = totalBlows * pipW + (totalBlows - 1) * pipGap;
            int px0 = sw / 2 - totalPipW / 2;
            int py = y0 + 42;
            for (int i = 0; i < totalBlows; i++) {
                int px = px0 + i * (pipW + pipGap);
                int bg = switch (blowGrades[i]) {
                    case 3 -> 0xFFFFC83C; // tight (gold)
                    case 2 -> 0xFF6AD068; // snug (green)
                    case 1 -> 0xFFE08A40; // loose (amber)
                    default -> i == blowIndex ? (ticks / 5 % 2 == 0 ? 0xFFE8D090 : 0xFFA89878) : 0xFF3A2E24;
                };
                g.fill(px - 1, py - 1, px + pipW + 1, py + 6, 0xCC120B08);
                g.fill(px, py, px + pipW, py + 5, bg);
                if (blowGrades[i] >= 2) {
                    g.fill(px, py, px + pipW, py + 1, 0x48FFFFFF);
                }
            }
        }
        float age = ticks + partial - wordAt;
        if (!word.isEmpty() && age < 24) {
            int alpha = Mth.clamp(Math.round(255 * (1 - age / 24f)), 16, 255);
            float scale = age < 4 ? 1.4f - age * 0.1f : 1f;
            g.pose().pushPose();
            g.pose().translate(sw / 2f, g.guiHeight() / 2f + 14 - age * 0.4f, 0);
            g.pose().scale(scale, scale, 1);
            g.drawCenteredString(font, Component.translatable("hud.mod_template.forge.word." + word), 0, 0,
                (wordColor & 0xFFFFFF) | alpha << 24);
            g.pose().popPose();
        }
    }
}
