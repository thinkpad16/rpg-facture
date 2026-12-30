package com.example.mod_template.client.render;

import com.example.mod_template.alchemy.MortarBlockEntity;
import com.example.mod_template.alchemy.StationBlockEntity;
import com.example.mod_template.alchemy.brew.HandGrind;
import com.example.mod_template.alchemy.brew.HandGrind.Prep;
import com.example.mod_template.client.alchemy.BrewClient;
import com.example.mod_template.client.alchemy.BrewColors;
import com.example.mod_template.client.alchemy.WorkHand;
import com.example.mod_template.client.alchemy.StationClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** The mortar at work: the plant being made ready over the bowl, each in its own way, then the pestle and the powder. */
public final class MortarRenderer extends StationRenderer {

    private static final int HANDLE = 0xFFE6D2AE;
    /** A scratch to cut along, and the same when the blade is over it. */
    private static final int SCRATCH = 0xFFFFF2CC;
    private static final int HOT = 0xFFFFC040;
    /** Whether the one who looks is at work here: then the tools say where they are held. */
    private static boolean mine;

    public MortarRenderer(BlockEntityRendererProvider.Context context) {
    }

    private static final float[] TAG = {0.80f, 0.70f};

    @Override
    float[] tag() {
        return TAG;
    }

    private static final float[] GLASS = {14.3f, 2.56f, 14.3f, 0.8f};

    @Override
    float[] glass() {
        return GLASS;
    }

    @Override
    void draw(StationBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        VertexConsumer vc = buffers.getBuffer(PxBoxes.SOLID);
        ItemStack in = be.item(0);
        HandGrind g = be.work() instanceof HandGrind w ? w : null;
        if (g == null) {
            pestleAtRest(pose, vc, light);
            bunches(pose, vc, in, in.isEmpty() ? 0 : Math.min(4, 1 + in.getCount() / 16), light);
            powderLeft(be, partial, pose, vc, light);
            return;
        }
        int rgb = MortarBlockEntity.color(in);
        TextureAtlasSprite s = Sketch.sprite(in);
        mine = StationClient.hands(be);
        if (g.preparing() || g.resting() && g.struck() == 0 && g.prep != null) {
            boolean last = !g.preparing();
            float back = last ? ease((g.time() + partial - g.wordAt() - 4f) / 8f) : 0f;
            pestleAside(pose, vc, Math.max(back, 1f - ease((g.time() + partial) / 9f)), last ? 1.9f + 6.2f * lifted(g, partial) : 1.8f, last, light);
            pieces(pose, vc, s, g, g.prepared(), partial, light);
            plant(g, s, partial, pose, vc, light);
            if (g.preparing() && g.prep != Prep.SLICE && g.prep != Prep.SPLIT) { // the rim closes when it is to be let go
                float at = g.value(partial);
                pose.pushPose();
                pose.translate(8, 5, 8);
                RimLight.held(pose, buffers, at / Math.max(0.05f, g.mark() - g.wide()), Math.abs(at - g.mark()) <= g.wide(), at > g.mark() + g.wide());
                pose.popPose();
            }
            return;
        }
        pieces(pose, vc, s, g, HandGrind.PREPS, partial, light);
        powder(pose, vc, rgb, BrewColors.of(in), g.struck() / (float) g.strikes(), light);
        strike(g, partial, pose, vc, light);
        if (g.endAt() < 0) { // the rim tells when the pestle is to fall
            float left = g.beatAt() - g.time() - partial;
            pose.pushPose();
            pose.translate(8, 5, 8);
            RimLight.bowl(pose, buffers, left / g.interval(), Math.abs(left) <= g.window());
            pose.popPose();
        }
    }

    // ------------------------------------------------------------------------------------------------- the pestle

    /** Upright, its foot at y 0: a round head, a slim handle for the fist, a knob. */
    private static void pestle(PoseStack pose, VertexConsumer vc, int light) {
        TextureAtlasSprite wood = PxBoxes.sprite("stripped_birch_log");
        PxBoxes.box(pose, vc, wood, -1, 0, -1, 1, 0.4, 1, 0xFFB8A684, light);
        PxBoxes.box(pose, vc, wood, -1.5, 0.35, -0.95, 1.5, 2.3, 0.95, WHITE, light);
        PxBoxes.box(pose, vc, wood, -0.95, 0.35, -1.5, 0.95, 2.3, 1.5, WHITE, light);
        PxBoxes.box(pose, vc, wood, -1.22, 0.37, -1.22, 1.22, 2.28, 1.22, 0xFFF2E6CC, light);
        PxBoxes.box(pose, vc, wood, -0.85, 2.3, -0.85, 0.85, 3.1, 0.85, 0xFFD8C49C, light);
        PxBoxes.box(pose, vc, wood, -0.6, 3.1, -0.6, 0.6, 9.2, 0.6, HANDLE, light);
        PxBoxes.box(pose, vc, wood, -0.8, 9.1, -0.8, 0.8, 9.5, 0.8, 0xFFB89C70, light);
        PxBoxes.box(pose, vc, wood, -1.05, 9.5, -1.05, 1.05, 10.8, 1.05, WHITE, light);
    }

    /** Where the fist closes on it. */
    private static final float GRIP = 7.2f;

    private static void pestleAtRest(PoseStack pose, VertexConsumer vc, int light) {
        pose.pushPose();
        pose.translate(8.4f, 1.7f, 9f);
        pose.mulPose(Axis.XP.rotationDegrees(-22.5f));
        pose.mulPose(Axis.ZP.rotationDegrees(-6f));
        pestle(pose, vc, light);
        pose.popPose();
    }

    /** It waits lying beside the bowl while the plant is made ready; {@code in}: 1 in the bowl (or over it, {@code high}) .. 0 aside. */
    private static void pestleAside(PoseStack pose, VertexConsumer vc, float in, float high, boolean taken, int light) {
        pose.pushPose();
        pose.translate(Mth.lerp(in, 2f, 8f), Mth.lerp(in, 1.1f, high) + 4f * Mth.sin(in * Mth.PI), Mth.lerp(in, 12.6f, 8f));
        pose.mulPose(Axis.YP.rotationDegrees(7f * (1f - in)));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(in, -90f, taken ? 4f : -22.5f)));
        pestle(pose, vc, light);
        if (mine && in > 0.02f && (taken || in < 0.98f)) {
            WorkHand.hold(pose, 0f, GRIP, 0f);
        }
        pose.popPose();
    }

    /** How high the pestle is, 0 on the bottom .. 1. */
    public static float lifted(HandGrind g, float partial) {
        float now = g.time() + partial;
        float since = now - g.actAt();
        float next = Math.max(8f, g.beatAt() - g.actAt());
        if (g.struck() == 0) {
            return ease(1f - (g.beatAt() - now - 8f) / 12f);
        }
        if (since < 2.2f) {
            return (1f - since / 2.2f) * (1f - since / 2.2f);
        }
        return g.endAt() >= 0 || since < 6f ? 0f : ease((since - 6f) / Math.max(4f, next - 11f));
    }

    /** Down at the click, a turn on the bottom, and up again for the next beat. */
    private static void strike(HandGrind g, float partial, PoseStack pose, VertexConsumer vc, int light) {
        float since = g.time() + partial - g.actAt();
        float up = 6.2f * lifted(g, partial);
        float round = g.struck() == 0 ? 0f : Mth.sin(Mth.clamp((since - 1.5f) / 5.5f, 0f, 1f) * Mth.PI);
        pose.pushPose();
        pose.translate(8f, 1.9f + up, 8f);
        pose.mulPose(Axis.YP.rotationDegrees(g.struck() * 70f + round * 90f));
        pose.mulPose(Axis.XP.rotationDegrees(4f + round * 13f));
        pestle(pose, vc, light);
        if (mine) {
            WorkHand.hold(pose, 0f, GRIP, 0f);
        }
        pose.popPose();
    }

    // -------------------------------------------------------------------------------------------- what is in the bowl

    /** Whole plants standing about in the bowl. */
    private static void bunches(PoseStack pose, VertexConsumer vc, ItemStack in, int n, int light) {
        if (n == 0) {
            return;
        }
        TextureAtlasSprite s = Sketch.sprite(in);
        for (int i = 0; i < n; i++) {
            pose.pushPose();
            pose.translate(8, 1.5, 8);
            pose.mulPose(Axis.YP.rotationDegrees(i * 90f - 35f + 180f * (i & 1)));
            pose.translate(0, 0, -1.4 - 0.2 * i);
            pose.mulPose(Axis.XP.rotationDegrees(-15f));
            PlantMesh.draw(pose, vc, s, 0, 0, 1, 1, 6.2f, PlantMesh.STILL, WHITE, light);
            pose.popPose();
        }
    }

    /** What has been cut, wrung and broken off lies in the bowl and gets smaller with every blow. */
    private static void pieces(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, HandGrind g, int preps, float partial, int light) {
        float left = 1f - g.struck() / (float) g.strikes();
        int n = g.prep == null ? 8 : preps * 4;
        for (int i = 0; i < n && left > 0.05f; i++) {
            float a = i * 2.4f + 0.5f;
            float d = 0.7f + (i * 37 % 10) * 0.17f;
            float r = (0.8f + (i * 53 % 10) * 0.05f) * (0.35f + 0.65f * left);
            float u = (i * 29 % 10) / 14f + 0.15f;
            float v = (i * 71 % 10) / 14f + 0.15f;
            pose.pushPose();
            pose.translate(8 + Mth.cos(a) * d, 1.75 + (i % 3) * 0.5 * left + r * 0.4, 8 + Mth.sin(a) * d);
            pose.mulPose(Axis.YP.rotation(a * 1.7f));
            pose.mulPose(Axis.XP.rotationDegrees(62f + i * 11 % 30));
            pose.translate(-(0.5f - (u + 0.11f)) * r * 6, -(v + 0.11f) * r * 6, 0); // the piece itself in the middle
            PlantMesh.draw(pose, vc, s, u, v, u + 0.22f, v + 0.22f, r * 6, PlantMesh.STILL, WHITE, light);
            pose.popPose();
        }
    }

    /** The powder rises as the pieces go: coarse and mottled at first, then even. */
    private static void powder(PoseStack pose, VertexConsumer vc, int rgb, int plant, float share, int light) {
        if (share <= 0f) {
            return;
        }
        TextureAtlasSprite dust = PxBoxes.sprite("white_concrete_powder");
        int c = PxBoxes.mix(plant, rgb, 0.3f + 0.7f * share);
        float y = 1.5f + 1.7f * share;
        PxBoxes.box(pose, vc, dust, 5, 1.5, 5, 11, y, 11, c, light);
        PxBoxes.box(pose, vc, dust, 6, y, 6.2, 10.2, y + 0.45 * share, 10, PxBoxes.mix(c, 0xFFFFFF, 0.10f), light);
        PxBoxes.box(pose, vc, dust, 7, y + 0.45 * share, 7, 9.1, y + 0.8 * share, 9.2, PxBoxes.mix(c, 0xFFFFFF, 0.18f), light);
    }

    /** For a moment after the work the powder still runs out of the bowl. */
    private static void powderLeft(StationBlockEntity be, float partial, PoseStack pose, VertexConsumer vc, int light) {
        float since = be.sinceDone(partial);
        if (since >= 0 && since < 10f && !be.doneWith().isEmpty()) {
            int rgb = MortarBlockEntity.color(be.doneWith());
            powder(pose, vc, rgb, rgb, 1f - since / 10f, light);
        }
    }

    // ------------------------------------------------------------------------------------ the plant being made ready

    private static final float FOOT = 5.7f;

    private static void plant(HandGrind g, TextureAtlasSprite s, float partial, PoseStack pose, VertexConsumer vc, int light) {
        boolean rest = g.resting();
        float since = g.time() + partial - g.wordAt();
        float p = rest ? 0f : g.value(partial);
        boolean good = !rest && Math.abs(p - g.mark()) <= g.wide() && BrewClient.hints();
        int tint = good && (g.prep.hold ? g.holding() : g.prep == Prep.PLUCK) ? 0xFFFFF0B0 : WHITE;
        int shine = tint == WHITE ? light : LightTexture.FULL_BRIGHT;
        int n = g.prepared();
        pose.pushPose();
        pose.translate(8, FOOT, 8);
        switch (g.prep) {
            case SLICE -> {
                table(pose, vc, boards(g, since, rest, partial), light);
                float size = 8f;
                pose.translate(-1.3f, 0, 0);
                slices(g, s, size, n, since, rest, pose, vc, light);
                if (g.preparing()) {
                    knot(pose, vc, (1f - g.mark()) * size, size * 0.42f, g.wide() * size, good);
                }
                // from the top down, the hand at the right of it: what is still to be cut is never under the arm
                float knife = rest ? Mth.lerp(ease((since - 6f) / 6f), g.last(), 0f) : p;
                saw(pose, vc, (1f - knife) * size, rest ? since : 99f, n == HandGrind.PREPS ? ease((since - 6f) / 5f) : 0f, light);
            }
            case SPLIT -> {
                table(pose, vc, boards(g, since, rest, partial), light);
                float size = 9f;
                pose.translate(-1.3f, 0, 0);
                float cut = n == 0 ? -1f : g.mark(0);
                float open = n == 0 ? 0f : rest && n == 1 ? 14f * ease(since / 6f) : rest ? 14f + 16f * ease(since / 6f) : 14f;
                float drop = n == HandGrind.PREPS ? ease((since - 6f) / 6f) : 0f; // over the board's edge into the bowl
                for (int half = -1; half <= 1; half += 2) {
                    float way = half * open * Mth.DEG_TO_RAD * (rest && n == 2 ? 1.2f : 1f);
                    float from = half < 0 ? 0.5f : 0f;
                    PlantMesh.Bend lean = (u, v, q) -> {
                        if (cut >= 0 && v > Math.min(cut, 0.35f)) {
                            PlantMesh.turn(q, 0, Math.min(cut, 0.35f) * size, way);
                        }
                        q[0] += drop * 3.6f;
                        q[1] -= drop * drop * 9f;
                    };
                    PlantMesh.draw(pose, vc, s, from, 0, from + 0.5f, 1, size, lean, WHITE, light);
                }
                if (g.preparing()) {
                    knot(pose, vc, g.mark() * size, size * 0.42f, g.wide() * size, good);
                }
                saw(pose, vc, (rest ? g.last() : p) * size, rest ? since : 99f, n == HandGrind.PREPS ? ease((since - 6f) / 5f) : 0f, light);
            }
            case PLUCK -> {
                float size = 9.5f;
                pose.mulPose(Axis.XP.rotationDegrees(38f)); // it lies open to the hand
                float[][] petals = {{0.64f, 1f}, {0f, 0.36f}};
                PlantMesh.draw(pose, vc, s, 0.36f, 0, 0.64f, 1, size, PlantMesh.STILL, WHITE, light);
                for (int i = 0; i < 2; i++) {
                    if (i < n - 1 || i < n && !rest) {
                        continue; // it is off
                    }
                    boolean falling = i < n;
                    boolean lifting = i == n && !rest;
                    float up = falling ? g.last() : lifting ? p : 0f;
                    int side = i == 0 ? 1 : -1;
                    float hinge = (0.5f - (i == 0 ? 0.64f : 0.36f)) * size;
                    float gone = falling ? since / 12f : 0f;
                    PlantMesh.Bend lift = (u, v, q) -> {
                        float far = Math.abs(q[0] - hinge);
                        q[0] = hinge - side * far * (1f - 0.35f * up);
                        q[2] -= far * up * 0.95f;
                        q[0] -= side * gone * 2.5f;
                        q[2] -= gone * 3.5f * (1f - gone) * 2f;
                        q[1] -= gone * gone * 5f;
                    };
                    if (mine && lifting) { // by its tip
                        float wide = (petals[i][1] - petals[i][0]) * size;
                        WorkHand.hold(pose, hinge - side * wide * (1f - 0.35f * up), size * 0.55f, -wide * up * 0.95f);
                    }
                    PlantMesh.draw(pose, vc, s, petals[i][0], 0, petals[i][1], 1, size, lift, lifting ? tint : WHITE, lifting ? shine : light);
                }
            }
            case WRING -> {
                float size = 9f;
                float twist = rest ? Math.min(1f, g.last()) * (1f - ease(since / 10f)) : Math.min(1.12f, p);
                pose.translate(0, 0.6f, 0);
                PlantMesh.Bend wring = (u, v, q) -> {
                    float a = (v - 0.5f) * twist * 5.2f;
                    float thin = 1f - 0.45f * Math.min(1f, twist) * Mth.sin(v * Mth.PI);
                    float x = q[0] * thin;
                    float z = q[2] * (1f + 2f * twist);
                    q[0] = x * Mth.cos(a) - z * Mth.sin(a);
                    q[2] = x * Mth.sin(a) + z * Mth.cos(a);
                    q[1] *= 1f + 0.10f * twist;
                };
                int dry = PxBoxes.mix(0xE8F4FF, 0xFFE8B8, n * 0.5f); // wet and dark at first, paler as the water goes
                PlantMesh.draw(pose, vc, s, 0, 0, 1, 1, size, wring, tint == WHITE ? dry : tint, shine);
                if (!rest) { // the water comes faster the harder it is wrung
                    TextureAtlasSprite drop = PxBoxes.sprite("white_concrete");
                    for (int k = 0; k < Math.round(4 * Math.min(1f, twist)); k++) {
                        float fall = ((g.time() + partial) * 0.09f + k * 0.37f) % 1f;
                        double dx = 1.5 * Mth.sin(k * 2.4f);
                        double dz = 0.5 * Mth.cos(k * 1.7f);
                        double dy = size * 0.18 - (size * 0.18 + 5.4) * fall * fall;
                        PxBoxes.box(pose, vc, drop, dx - 0.16, dy, dz - 0.16, dx + 0.16, dy + 0.55, dz + 0.16, 0xFF9CD2F2, light);
                    }
                }
                if (mine) {
                    WorkHand.hold(pose, -1.6f, size * (0.86f + 0.06f * twist), 0f);
                }
            }
            case MELT -> {
                float size = 7.5f;
                float soft = rest ? Math.min(1f, g.last()) * (1f - 0.6f * ease(since / 12f)) : p;
                float gone = 1f - 0.28f * n; // half of it has run into the bowl
                TextureAtlasSprite fire = PxBoxes.sprite("campfire_fire");
                float high = 2.6f + 1.2f * Math.min(1f, soft);
                for (int k = 0; k < 2; k++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(45f + 90f * k));
                    PxBoxes.quad(pose.last(), vc, fire, -1.8f, high - 0.6f, 0, -1.8f, -0.6f, 0, 1.8f, -0.6f, 0, 1.8f, high - 0.6f, 0, 0, 2, 16, 14, WHITE,
                        LightTexture.FULL_BRIGHT, 0, 1, 0);
                    pose.popPose();
                }
                pose.translate(0, 2.9f, 0);
                TextureAtlasSprite spoon = PxBoxes.sprite("brew_iron"); // held over the flame on an iron spoon
                PxBoxes.box(pose, vc, spoon, -2.6, -0.6, -1.6, 2.6, 0, 1.6, PxBoxes.mix(0xFFFFFF, 0xFF6A2A, soft * 0.7f), light);
                PxBoxes.box(pose, vc, spoon, -9, -0.4, -0.4, -2.6, 0, 0.4, WHITE, light);
                if (mine) {
                    WorkHand.hold(pose, -8f, -0.2f, 0f);
                }
                PlantMesh.Bend run = (u, v, q) -> {
                    q[0] *= gone * (1f + 0.55f * soft * (1f - v));
                    q[1] *= gone * (1f - 0.55f * Math.min(1f, soft)) * (1f - 0.12f * soft * Mth.sin(u * 9f));
                };
                int hot = p > 1f ? PxBoxes.mix(0xFFC060, 0x3A2010, (p - 1f) * 7f) : PxBoxes.mix(0xFFFFFF, 0xFFC868, soft * 0.8f);
                PlantMesh.draw(pose, vc, s, 0, 0, 1, 1, size, run, hot, soft > 0.4f ? LightTexture.FULL_BRIGHT : light);
            }
            case SNAP -> {
                float size = 11f;
                float from = 0f;
                float top = n == 0 || n == 1 && rest ? 1f : 0.56f; // the upper half is already in the bowl
                float middle = (from + top) / 2f;
                float bent = (rest ? Math.min(1f, g.last()) : Math.min(1.12f, p)) * 1.25f;
                boolean broken = rest && g.last() > 0f;
                float fall = rest ? ease(since / 10f) : 0f;
                pose.translate(0, 0.4f, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(-8f));
                PlantMesh.Bend bow = (u, v, q) -> {
                    float d = (v - middle) / (top - from) * 2f; // -1 the lower end .. 1 the upper one
                    float a = bent * 0.5f * (broken ? Math.signum(d) : d) * (1f + (broken ? 0.7f * fall : 0f));
                    PlantMesh.turn(q, 0, middle * size, a * (broken ? 1f : Math.abs(d) * 0.4f + 0.6f));
                    if (broken && d > 0) {
                        q[1] -= fall * fall * 7f;
                        q[0] -= fall * 1.6f;
                    }
                };
                if (mine && !broken) { // bent over by both its ends
                    float a = bent * 0.5f;
                    float half = (top - from) * size * 0.42f;
                    WorkHand.hold(pose, -half * Mth.sin(a), middle * size + half * Mth.cos(a), 0f);
                }
                if (!(n == 2 && fall > 0.95f)) {
                    PlantMesh.draw(pose, vc, s, 0, from, 1, middle, size, bow, tint, shine);
                    PlantMesh.draw(pose, vc, s, 0, middle, 1, top, size, bow, tint, shine);
                }
            }
        }
        pose.popPose();
    }

    /** The mushroom, cut from the top down: what is off tips over the board's edge into the bowl; at the end the stump goes after it. */
    private static void slices(HandGrind g, TextureAtlasSprite s, float size, int n, float since, boolean rest, PoseStack pose, VertexConsumer vc, int light) {
        float[] at = {0f, n > 0 ? g.mark(0) : 1f, n > 1 ? g.mark(1) : 1f, 1f};
        for (int i = 0; i <= n; i++) {
            boolean stump = i == n;
            float gone = stump ? n == HandGrind.PREPS ? (since - 5f) / 8f : 0f : i == n - 1 && rest ? since / 10f : 1f;
            if (gone >= 1f) {
                continue;
            }
            float off = ease(Math.max(0f, gone) * 1.3f);
            float down = Math.max(0f, gone) * Math.max(0f, gone);
            float middle = (1f - (at[i] + at[i + 1]) / 2f) * size;
            PlantMesh.Bend fall = (u, v, q) -> {
                PlantMesh.turn(q, 0, middle, -95f * Mth.DEG_TO_RAD * off * (stump ? 0.5f : 1f));
                q[0] += off * 4.3f;
                q[1] -= down * (middle + 4f);
            };
            PlantMesh.draw(pose, vc, s, 0, 1 - at[i + 1], 1, 1 - at[i], size, fall, WHITE, light);
        }
    }

    /** How far the board is pushed over the bowl: it comes from the right, and goes there when nothing is left to cut. */
    private static float boards(HandGrind g, float since, boolean rest, float partial) {
        float in = ease((g.time() + partial) / 8f);
        return rest && g.prepared() == HandGrind.PREPS ? Math.min(in, 1f - ease((since - 7f) / 5f)) : in;
    }

    /** A little board over the bowl's right half, for what is cut; the left half is open to what falls. */
    private static void table(PoseStack pose, VertexConsumer vc, float in, int light) {
        if (in < 0.02f) {
            return;
        }
        double x = -7f * (1f - in);
        double y = 1.6f * Mth.sin(in * Mth.PI);
        TextureAtlasSprite wood = PxBoxes.sprite("stripped_oak_log");
        PxBoxes.box(pose, vc, wood, x - 5.8, y - 0.7, -2.8, x + 1.5, y, 2.8, 0xFFF0DCB8, light);
        PxBoxes.box(pose, vc, wood, x - 7.6, y - 0.6, -0.7, x - 5.8, y - 0.1, 0.7, 0xFFD8BC90, light); // its handle
    }

    /** The knife held level at the right of the plant, its edge to it; for a moment after the click it goes through. */
    private static void saw(PoseStack pose, VertexConsumer vc, float y, float since, float away, int light) {
        if (away > 0.98f) {
            return;
        }
        float in = since < 6f ? Mth.sin(since / 6f * Mth.PI) * 4.2f : 0f;
        pose.pushPose();
        pose.translate(in - 3.5f - 4f * away, y - 2f * away, -0.7f - 2f * away);
        pose.mulPose(Axis.YP.rotationDegrees(26f)); // the handle to the alchemist's right
        pose.mulPose(Axis.ZP.rotationDegrees(90f));
        blade(pose, vc, light);
        pose.popPose();
    }

    /** Its edge down along z, the handle towards the alchemist. */
    private static void blade(PoseStack pose, VertexConsumer vc, int light) {
        TextureAtlasSprite iron = PxBoxes.sprite("iron_block");
        PxBoxes.box(pose, vc, iron, -0.16, 0, -2.6, 0.16, 1.9, 2.8, 0xFFE8EEF4, light);
        PxBoxes.box(pose, vc, iron, -0.10, -0.25, -2.4, 0.10, 0, 2.4, 0xFFFFFFFF, light);
        PxBoxes.box(pose, vc, PxBoxes.sprite("stripped_dark_oak_log"), -0.42, 0.5, -6.4, 0.42, 1.7, -2.6, WHITE, light);
        if (mine) {
            WorkHand.hold(pose, 0f, 1.1f, -4.8f);
        }
        PxBoxes.box(pose, vc, PxBoxes.sprite("gold_block"), -0.5, 0.4, -2.9, 0.5, 1.8, -2.5, 0xFFD8B860, light);
    }

    /** Where the plant is to be cut: a scratched line and a notch at its left. */
    private static void knot(PoseStack pose, VertexConsumer vc, float y, float half, float wide, boolean now) {
        TextureAtlasSprite white = PxBoxes.sprite("snow");
        for (float x = -half; x < half; x += 1.2f) {
            PxBoxes.box(pose, vc, white, x, y - 0.2, -0.66, Math.min(half, x + 0.8f), y + 0.2, -0.5, now ? HOT : SCRATCH, LightTexture.FULL_BRIGHT);
        }
        PxBoxes.box(pose, vc, white, half, y - wide, -0.75, half + 0.5, y + wide, -0.4, now ? HOT : SCRATCH, LightTexture.FULL_BRIGHT);
    }
}
