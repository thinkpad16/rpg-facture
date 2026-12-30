package com.example.mod_template.client.render;

import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.StationBlockEntity;
import com.example.mod_template.alchemy.brew.HandRunes;
import com.example.mod_template.alchemy.brew.StationParts;
import com.example.mod_template.client.alchemy.BrewColors;
import com.example.mod_template.client.alchemy.WorkHand;
import com.example.mod_template.client.alchemy.StationClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * The circle: rings, a star and five signs in chalk (drawn by tools/textures/circle.py, on the same pixels as the
 * block's own picture). A rune that speaks burns in its element's colour; fire runs along the floor from rune to rune.
 */
public final class CircleRenderer extends StationRenderer {

    private static final int CHALK = 0xECE4FF;
    private static final int SOOT = 0x1A1228;

    public CircleRenderer(BlockEntityRendererProvider.Context context) {
    }

    private static final float[] TAG = {0.84f, 0.62f};

    @Override
    float[] tag() {
        return TAG;
    }

    /** Candles at its corners burn down instead of sand. */
    @Override
    float[] glass() {
        return null;
    }

    @Override
    void draw(StationBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        HandRunes u = be.work() instanceof HandRunes w ? w : null;
        ItemStack in = be.item(0);
        float time = be.getLevel().getGameTime() % 100000 + partial;
        candles(u, be, partial, time, pose, buffers, light);
        VertexConsumer vc = buffers.getBuffer(PxBoxes.CLEAR);
        float after = u == null && !be.doneWith().isEmpty() ? Mth.clamp(1f - be.sinceDone(partial) / 16f, 0f, 1f) : 0f; // the fire dies down
        int n = u != null ? u.size : after > 0f ? be.seen[3] : 5;
        boolean won = u != null && u.endAt() >= 0 && u.touchedCount() == n;
        boolean lost = u != null && u.endAt() >= 0 && !won;
        float end = u == null || u.endAt() < 0 ? 0f : Mth.clamp(1f - (u.endAt() - u.time() - partial) / 14f, 0f, 1f);
        int aimed = u == null || u.showing() ? -1 : StationClient.aimedPart(be);

        // the chalk on the floor; it lights up when all the runes speak together
        int chalk = PxBoxes.mix(0xFFFFFF, 0xFFE9B0, won ? end : after);
        flat(pose, vc, "brew_star_" + n, 8, 0.29f, 8, 8, 16, PxBoxes.alpha(chalk, lost ? 1f - 0.6f * end : 1f), won ? LightTexture.FULL_BRIGHT : light);
        if (u != null) {
            for (int i = 1; i < u.touchedCount(); i++) {
                fire(u, i, partial, pose, vc);
            }
        }
        if (u != null && u.actAt() >= 0 && u.time() - u.actAt() < 5 && StationClient.hands(be)) { // laid on the rune for a moment
            int on = u.wrong() >= 0 ? u.wrong() : u.touchedAs(Math.max(0, u.touchedCount() - 1));
            if (on >= 0) {
                WorkHand.hold(pose, (float) StationParts.runeX(on, n), 1.6f, (float) StationParts.runeZ(on, n) - 1f);
            }
        }
        for (int i = 0; i < n; i++) {
            float x = (float) StationParts.runeX(i, n);
            float z = (float) StationParts.runeZ(i, n);
            float lit = u == null ? after * after : u.light(i, partial);
            boolean wrong = u != null && u.wrong() == i;
            int rgb = wrong ? 0xFF3A30 : HandRunes.colour(i);
            float burn = wrong ? 1f : lit;
            int shine = burn > 0.05f ? LightTexture.FULL_BRIGHT : light;
            float shake = wrong ? Mth.sin(time * 2.6f) * 0.25f : 0f;
            // with something laid in the middle the signs begin to glimmer
            float glimmer = u != null ? 0.35f : in.isEmpty() ? 0f : 0.45f + 0.20f * Mth.sin(time * 0.07f + i * 1.3f);
            int sign = burn > 0.05f ? PxBoxes.mix(rgb, 0xFFFFFF, 0.55f * burn) : PxBoxes.mix(CHALK, rgb, glimmer);
            flat(pose, vc, "brew_rune_burn", x, 0.33f, z, 3, 12, PxBoxes.alpha(PxBoxes.mix(SOOT, rgb, 0.42f * burn), 1f), shine);
            if (burn > 0.05f || aimed == i) {
                flat(pose, vc, "brew_rune_seat", x, 0.37f, z, 3, 12,
                    PxBoxes.alpha(burn > 0.05f ? PxBoxes.mix(rgb, 0xFFFFFF, 0.25f) : CHALK, Math.max(burn, 0.9f)), LightTexture.FULL_BRIGHT);
            }
            flat(pose, vc, "brew_rune_" + i, x + shake, 0.41f, z, 3, 12, PxBoxes.alpha(sign, lost ? 1f - 0.6f * end : 1f),
                u != null || aimed == i ? LightTexture.FULL_BRIGHT : shine);
            if (lit > 0.05f) {
                motes(pose, vc, i, x, z, rgb, lit, won ? end : 0f, time);
            }
        }
        if (!in.isEmpty()) {
            offering(in, u, won ? end : 0f, partial, time, pose, buffers, light, be);
        }
    }

    /** How high the thing in the middle rises when all the runes speak. */
    private static final float RISEN = 8f;

    /** What is to be changed lies in the empty middle, clear of the runes; when it is done it goes up in light. */
    private static void offering(ItemStack in, HandRunes u, float end, float partial, float time, PoseStack pose, MultiBufferSource buffers, int light,
                                 StationBlockEntity be) {
        float up = u == null ? 0f : ease((u.time() + partial) / 14f);
        float told = u == null ? 0f : u.touchedCount() / (float) u.size;
        boolean dust = AlchemyContent.isPowder(in.getItem());
        if (end > 0.45f || dust && end > 0f) { // it is turning into something else: a spark, whirling
            float p = (end - (dust ? 0f : 0.45f)) / (dust ? 1f : 0.55f);
            float burst = Mth.sin(p * Mth.PI);
            float r = 0.2f + 0.45f * burst;
            float ray = 2.6f * burst;
            TextureAtlasSprite white = PxBoxes.sprite("snow");
            VertexConsumer vc = buffers.getBuffer(PxBoxes.CLEAR);
            int beam = PxBoxes.alpha(0xFFE08A, 0.9f);
            pose.pushPose();
            pose.translate(8, 1 + RISEN * ease(end), 8);
            pose.mulPose(Axis.YP.rotationDegrees(time * 24f));
            pose.mulPose(Axis.XP.rotationDegrees(time * 17f));
            PxBoxes.box(pose, vc, white, -r, -r, -r, r, r, r, 0xFFFFFBE8, LightTexture.FULL_BRIGHT);
            PxBoxes.box(pose, vc, white, -ray, -0.13, -0.13, ray, 0.13, 0.13, beam, LightTexture.FULL_BRIGHT);
            PxBoxes.box(pose, vc, white, -0.13, -ray, -0.13, 0.13, ray, 0.13, beam, LightTexture.FULL_BRIGHT);
            PxBoxes.box(pose, vc, white, -0.13, -0.13, -ray, 0.13, 0.13, ray, beam, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        if (dust) { // a little heap
            float left = 1f - ease(end * 2f);
            if (left > 0.02f) {
                TextureAtlasSprite sand = PxBoxes.sprite("white_concrete_powder");
                VertexConsumer vc = buffers.getBuffer(PxBoxes.SOLID);
                int c = PxBoxes.mix(0xFF000000 | BrewColors.of(in), 0xFFFFFF, 0.35f * told);
                int l = told > 0f ? LightTexture.FULL_BRIGHT : light;
                PxBoxes.box(pose, vc, sand, 8 - 1.7 * left, 0.3, 8 - 1.5 * left, 8 + 1.6 * left, 0.3 + 0.55 * left, 8 + 1.6 * left, PxBoxes.mix(c, 0, 0.12f), l);
                PxBoxes.box(pose, vc, sand, 8 - 1.1 * left, 0.3, 8 - 1.1 * left, 8 + 1.2 * left, 0.3 + 1.05 * left, 8 + 1.0 * left, c, l);
                PxBoxes.box(pose, vc, sand, 8 - 0.5 * left, 0.3, 8 - 0.6 * left, 8 + 0.6 * left, 0.3 + 1.5 * left, 8 + 0.5 * left, PxBoxes.mix(c, 0xFFFFFF, 0.16f), l);
            }
            return;
        }
        if (end > 0.75f) {
            return;
        }
        pose.pushPose();
        pose.translate(8, 0.75f + up * (1.5f + 0.35f * Mth.sin(time * 0.10f)) + RISEN * ease(end), 8);
        pose.mulPose(Axis.YP.rotationDegrees(up * 7f * Mth.sin(time * 0.06f) + end * end * 700f));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(up, 90f, 52f))); // lying at first, then a hand's breadth over the floor, its face to the alchemist
        float size = 4.6f * (1f - ease(end * 1.3f) * 0.7f);
        pose.scale(size, size, size);
        Minecraft.getInstance().getItemRenderer().renderStatic(in, ItemDisplayContext.FIXED, up > 0.5f ? LightTexture.FULL_BRIGHT : light,
            OverlayTexture.NO_OVERLAY, pose, buffers, be.getLevel(), 0);
        pose.popPose();
    }

    /** One after another they burn down while the runes are to be touched: the time that is left, at the circle's own corners. */
    private static void candles(HandRunes u, StationBlockEntity be, float partial, float time, PoseStack pose, MultiBufferSource buffers, int light) {
        VertexConsumer vc = buffers.getBuffer(PxBoxes.SOLID);
        TextureAtlasSprite wax = PxBoxes.sprite("white_concrete");
        for (int i = 0; i < StationParts.CANDLES.length; i++) {
            float x = StationParts.CANDLES[i][0];
            float z = StationParts.CANDLES[i][1];
            float left = u == null ? be.doneWith().isEmpty() ? 1f : ease(be.sinceDone(partial) / 12f) : StationParts.candle(i, u.sand(partial));
            boolean lit = u != null && left > 0f && u.time() > 3 + i * 3 && !(u.endAt() >= 0 && u.touchedCount() < u.size);
            float high = 0.7f + (3.3f - 0.4f * (i * 5 % 4)) * left;
            PxBoxes.box(pose, vc, PxBoxes.sprite("brew_iron"), x - 1.05, 0, z - 1.05, x + 1.05, 0.35, z + 1.05, WHITE, light);
            int warm = lit ? 0xFFFFE2A8 : 0xFFE9DEC4;
            PxBoxes.box(pose, vc, wax, x - 0.7, 0.35, z - 0.7, x + 0.7, high, z + 0.7, lit ? warm : 0xFFDCCFB2, light);
            PxBoxes.box(pose, vc, wax, x - 0.72, high - Math.min(0.7, high * 0.4), z - 0.72, x + 0.72, high + 0.02, z + 0.72, warm, lit ? LightTexture.FULL_BRIGHT : light);
            PxBoxes.box(pose, vc, wax, x + (i % 2 == 0 ? 0.6 : -0.9), 0.35, z - 0.5, x + (i % 2 == 0 ? 0.9 : -0.6), 0.35 + (high - 0.35) * 0.55, z - 0.1, warm, light); // a run of wax
            PxBoxes.box(pose, vc, PxBoxes.sprite("coal_block"), x - 0.12, high, z - 0.12, x + 0.12, high + 0.5, z + 0.12, WHITE, light);
            if (lit) {
                float tall = 1.15f + 0.22f * Mth.sin(time * 0.9f + i * 2.3f) + 0.12f * Mth.sin(time * 2.1f + i);
                float sway = 0.12f * Mth.sin(time * 0.31f + i * 1.7f);
                PxBoxes.box(pose, vc, wax, x - 0.36, high + 0.3, z - 0.36, x + 0.36, high + 0.3 + tall * 0.62, z + 0.36, 0xFFFF9A2A, LightTexture.FULL_BRIGHT);
                PxBoxes.box(pose, vc, wax, x - 0.2 + sway, high + 0.3 + tall * 0.5, z - 0.2, x + 0.2 + sway, high + 0.3 + tall, z + 0.2, 0xFFFFC850, LightTexture.FULL_BRIGHT);
                PxBoxes.box(pose, vc, wax, x - 0.4, high + 0.38, z - 0.2, x + 0.4, high + 0.3 + tall * 0.42, z + 0.2, 0xFFFFF2B0, LightTexture.FULL_BRIGHT);
            }
        }
    }

    /** A picture lying on the floor around x, z, its top to the far side; {@code r}: half its width, {@code px}: how many of its pixels. */
    private static void flat(PoseStack pose, VertexConsumer vc, String picture, float x, float y, float z, float r, int px, int argb, int light) {
        PxBoxes.quad(pose.last(), vc, PxBoxes.sprite(picture), x + r, y, z + r, x + r, y, z - r, x - r, y, z - r, x - r, y, z + r,
            0, 0, px, px, argb, light, 0, 1, 0);
    }

    /** Sparks that rise from a burning sign; at the end they all fly into what lies over the middle. */
    private static void motes(PoseStack pose, VertexConsumer vc, int rune, float x, float z, int rgb, float lit, float end, float time) {
        TextureAtlasSprite white = PxBoxes.sprite("snow");
        float in = end * end;
        for (int k = 0; k < 7; k++) {
            float run = time * (0.022f + 0.004f * (k % 3)) + k * 0.37f + rune * 0.21f;
            int born = Mth.floor(run);
            float life = run - born;
            float a = (born * 47 + k * 131 + rune * 17) % 63 / 10f;
            float d = 0.6f + (born * 29 + k * 7) % 10 * 0.19f;
            float size = 0.25f * (1f - 0.7f * life) * lit;
            float px = Mth.lerp(in, x + Mth.cos(a) * d, 8);
            float pz = Mth.lerp(in, z + Mth.sin(a) * d, 8);
            float py = Mth.lerp(in, 0.5f + life * 4.5f, 1f + RISEN);
            PxBoxes.box(pose, vc, white, px - size, py - size, pz - size, px + size, py + size, pz + size,
                PxBoxes.alpha(PxBoxes.mix(rgb, 0xFFFFFF, 0.5f - 0.5f * life), Math.max(in, 1f - life * life)), LightTexture.FULL_BRIGHT);
        }
    }

    /** The fire from the rune touched before to this one, pixel after pixel along the floor. */
    private static void fire(HandRunes u, int i, float partial, PoseStack pose, VertexConsumer vc) {
        int from = u.touchedAs(i - 1);
        int to = u.touchedAs(i);
        float now = u.time() + partial;
        float p = i == u.touchedCount() - 1 ? Mth.clamp((now - u.actAt()) / 7f, 0f, 1f) : 1f;
        float ax = (float) StationParts.runeX(from, u.size);
        float az = (float) StationParts.runeZ(from, u.size);
        float bx = (float) StationParts.runeX(to, u.size);
        float bz = (float) StationParts.runeZ(to, u.size);
        TextureAtlasSprite white = PxBoxes.sprite("snow");
        int steps = Math.round(Math.max(Math.abs(bx - ax), Math.abs(bz - az)) * 2);
        for (int k = 0; k <= steps * p; k++) {
            float at = k / (float) steps;
            float x = Mth.floor(Mth.lerp(at, ax, bx) * 2 - 0.01f) / 2f;
            float z = Mth.floor(Mth.lerp(at, az, bz) * 2 - 0.01f) / 2f;
            float flicker = 0.25f + 0.25f * Mth.sin(now * 0.5f + k * 1.7f);
            float head = p < 1f ? Mth.clamp(1f - (p - at) * 4f, 0f, 1f) : 0f;
            int c = PxBoxes.mix(PxBoxes.mix(HandRunes.colour(from), HandRunes.colour(to), at), 0xFFFFFF, Math.max(flicker, head));
            PxBoxes.box(pose, vc, white, x, 0.26, z, x + 0.5, 0.31 + 0.6 * head, z + 0.5, 0xFF000000 | c, LightTexture.FULL_BRIGHT);
        }
    }
}
