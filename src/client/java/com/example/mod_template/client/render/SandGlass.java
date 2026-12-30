package com.example.mod_template.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;

/** The hourglass every piece of the craft is timed by: on the table, beside the small stations, over a drying bunch. */
public final class SandGlass {

    private static final int BRASS = 0xFFD0B060;
    private static final int SAND = 0xE8CE86;

    private SandGlass() {
    }

    /**
     * The pose stands in the glass's middle; it is 3.4 wide and 6.4 high.
     *
     * @param run    how much of the sand is down, 0..1
     * @param turned how far its half-turn is, 0..1 (1: it stands)
     * @param marks  moments of the run something is to be done at: thin rings, bright until the sand has passed them
     * @param calls  0..1 how strongly it asks for a hand
     */
    public static void draw(PoseStack pose, MultiBufferSource buffers, float run, boolean runs, float turned, float[] marks, float calls, int light) {
        VertexConsumer vc = buffers.getBuffer(PxBoxes.SOLID);
        TextureAtlasSprite wood = PxBoxes.sprite("dark_oak_planks");
        TextureAtlasSprite brass = PxBoxes.sprite("gold_block");
        TextureAtlasSprite sand = PxBoxes.sprite("sand");
        TextureAtlasSprite white = PxBoxes.sprite("white_concrete");
        int bright = calls > 0f ? LightTexture.FULL_BRIGHT : light;
        int grain = PxBoxes.mix(SAND, 0xFFF6C0, calls);
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(180f * (1f - turned)));
        for (int side = -1; side <= 1; side += 2) {
            double y = side * 3.2;
            PxBoxes.box(pose, vc, wood, -1.7, Math.min(y, y - side * 0.7), -1.7, 1.7, Math.max(y, y - side * 0.7), 1.7, 0xFFFFFFFF, light);
            for (int k = -1; k <= 1; k += 2) {
                PxBoxes.box(pose, vc, brass, k * 1.4 - 0.2, -2.6, side * 1.4 - 0.2, k * 1.4 + 0.2, 2.6, side * 1.4 + 0.2, BRASS, light);
            }
        }
        float up = 2.2f * (1f - run);
        float low = 2.2f * run;
        if (up > 0.03f) {
            PxBoxes.box(pose, vc, sand, -0.9, 0.25, -0.9, 0.9, 0.25 + up, 0.9, grain, bright);
        }
        if (low > 0.03f) {
            PxBoxes.box(pose, vc, sand, -0.9, -2.45, -0.9, 0.9, -2.45 + low * 0.6, 0.9, grain, bright);
            PxBoxes.box(pose, vc, sand, -0.5, -2.45, -0.5, 0.5, -2.45 + low, 0.5, grain, bright);
        }
        if (runs && run < 0.985f) {
            PxBoxes.box(pose, vc, sand, -0.13, -2.4, -0.13, 0.13, 0.4, 0.13, grain, bright);
        }
        for (float m : marks) {
            float y = 0.25f + 2.2f * (1f - Mth.clamp(m, 0.04f, 0.98f));
            boolean past = run > m + 0.01f;
            int c = past ? 0xFF7A6238 : m - run < 0.10f ? 0xFFFFF0A0 : 0xFFFFB83C;
            int l = past ? light : LightTexture.FULL_BRIGHT;
            float r = 1.28f;
            PxBoxes.box(pose, vc, white, -r, y - 0.11, -r, r, y + 0.11, -r + 0.16, c, l);
            PxBoxes.box(pose, vc, white, -r, y - 0.11, r - 0.16, r, y + 0.11, r, c, l);
            PxBoxes.box(pose, vc, white, -r, y - 0.11, -r + 0.16, -r + 0.16, y + 0.11, r - 0.16, c, l);
            PxBoxes.box(pose, vc, white, r - 0.16, y - 0.11, -r + 0.16, r, y + 0.11, r - 0.16, c, l);
        }
        VertexConsumer clear = buffers.getBuffer(PxBoxes.CLEAR);
        int pane = PxBoxes.alpha(PxBoxes.mix(0xD8ECF4, 0xFFF0A8, calls), 0.24f + 0.24f * calls);
        PxBoxes.box(pose, clear, white, -1.15, 0.3, -1.15, 1.15, 2.5, 1.15, pane, bright);
        PxBoxes.box(pose, clear, white, -1.15, -2.5, -1.15, 1.15, -0.3, 1.15, pane, bright);
        PxBoxes.box(pose, clear, white, -0.35, -0.3, -0.35, 0.35, 0.3, 0.35, pane, bright);
        pose.popPose();
    }

    public static final float[] NO_MARKS = {};
}
