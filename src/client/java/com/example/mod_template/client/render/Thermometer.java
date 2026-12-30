package com.example.mod_template.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** A brewer's thermometer: red spirit in a glass before a little board, a painted stretch on the board to keep it in. */
final class Thermometer {

    private static final float FOOT = 1.7f;
    private static final float TALL = 5f;

    private Thermometer() {
    }

    /** The pose at its foot, in pixels, its face to negative z; all the heats are 0 .. 1. */
    static void draw(PoseStack pose, VertexConsumer vc, float heat, float from, float to, boolean strong, int light) {
        TextureAtlasSprite wood = PxBoxes.sprite("stripped_birch_log");
        TextureAtlasSprite brass = PxBoxes.sprite("gold_block");
        TextureAtlasSprite white = PxBoxes.sprite("white_concrete");
        pose.pushPose();
        pose.mulPose(Axis.XP.rotationDegrees(-7f)); // leans to the one who reads it
        PxBoxes.box(pose, vc, wood, -1.15, 0.6, 0, 1.15, FOOT + TALL + 0.6, 0.4, 0xFFF4E4C4, light);
        PxBoxes.box(pose, vc, brass, -1.35, FOOT + TALL + 0.3, -0.1, 1.35, FOOT + TALL + 0.8, 0.5, 0xFFD0A850, light);
        PxBoxes.box(pose, vc, brass, -1.35, 0.4, -0.1, 1.35, 0.9, 0.5, 0xFFD0A850, light);
        for (int i = 0; i <= 5; i++) { // the lines of its scale
            float y = FOOT + TALL * i / 5f;
            PxBoxes.box(pose, vc, white, 0.45, y - 0.06, -0.03, 0.95, y + 0.06, 0, 0xFF5A3C20, light);
        }
        float y0 = FOOT + TALL * Math.max(0f, from);
        float y1 = FOOT + TALL * Math.min(1f, to);
        boolean in = heat >= from && heat <= to;
        int paint = strong ? 0xFFE8742A : 0xFF5FA83C;
        PxBoxes.box(pose, vc, white, -1.0, y0, -0.06, 1.0, y1, 0, in ? PxBoxes.mix(paint, 0xFFFFFF, 0.18f) : paint, in ? LightTexture.FULL_BRIGHT : light);
        float up = FOOT + TALL * Math.max(0.02f, Math.min(1f, heat));
        PxBoxes.box(pose, vc, white, -0.34, 1.2, -0.45, 0.34, FOOT + TALL + 0.2, -0.06, 0xFFDCE8EC, light); // the tube
        PxBoxes.box(pose, vc, white, -0.24, 1.2, -0.52, 0.24, up, -0.08, 0xFFD02A22, LightTexture.FULL_BRIGHT);
        PxBoxes.box(pose, vc, white, -0.62, 0.7, -0.75, 0.62, 1.8, -0.02, 0xFFD02A22, LightTexture.FULL_BRIGHT);
        PxBoxes.box(pose, vc, white, -0.45, 1.35, -0.8, -0.15, 1.65, -0.72, 0xFFFFB0A0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
