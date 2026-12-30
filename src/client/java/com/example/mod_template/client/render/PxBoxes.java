package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Boxes measured in pixels and covered with the game's own block pictures, one picture pixel to one box pixel, as block
 * models are: things that move on a block look made of the same stuff as the block. The pose is to be scaled by 1/16.
 */
public final class PxBoxes {

    public static final RenderType SOLID = RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS);
    public static final RenderType CLEAR = RenderType.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS);

    private PxBoxes() {
    }

    /** A block's picture: the game's, or one of our own that begins with «brew_». */
    public static TextureAtlasSprite sprite(String block) {
        return Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(
            block.startsWith("brew_") ? ModTemplate.id("block/" + block) : ResourceLocation.withDefaultNamespace("block/" + block));
    }

    /** A box from corner to corner, tinted ({@code argb}). */
    public static void box(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, double x0, double y0, double z0,
                           double x1, double y1, double z1, int argb, int light) {
        PoseStack.Pose p = pose.last();
        float ax = (float) x0;
        float ay = (float) y0;
        float az = (float) z0;
        float bx = (float) x1;
        float by = (float) y1;
        float bz = (float) z1;
        float w = Math.min(16, bx - ax);
        float h = Math.min(16, by - ay);
        float d = Math.min(16, bz - az);
        float ux = start(ax, w);
        float uz = start(az, d);
        float vy = start(-by, h);
        quad(p, vc, s, ax, by, az, ax, by, bz, bx, by, bz, bx, by, az, ux, uz, w, d, argb, light, 0, 1, 0);
        quad(p, vc, s, ax, ay, bz, ax, ay, az, bx, ay, az, bx, ay, bz, ux, uz, w, d, argb, light, 0, -1, 0);
        quad(p, vc, s, ax, by, bz, ax, ay, bz, bx, ay, bz, bx, by, bz, ux, vy, w, h, argb, light, 0, 0, 1);
        quad(p, vc, s, bx, by, az, bx, ay, az, ax, ay, az, ax, by, az, ux, vy, w, h, argb, light, 0, 0, -1);
        quad(p, vc, s, bx, by, bz, bx, ay, bz, bx, ay, az, bx, by, az, uz, vy, d, h, argb, light, 1, 0, 0);
        quad(p, vc, s, ax, by, az, ax, ay, az, ax, ay, bz, ax, by, bz, uz, vy, d, h, argb, light, -1, 0, 0);
    }

    /** The upright edges of a glass thing and those of its top, bright and thin: what makes it glass and not mist. */
    public static void edges(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, double x0, double y0, double z0, double x1, double y1, double z1,
                             double w, int argb, int light) {
        for (int i = 0; i < 4; i++) {
            double x = (i & 1) == 0 ? x0 : x1 - w;
            double z = (i & 2) == 0 ? z0 : z1 - w;
            box(pose, vc, s, x, y0, z, x + w, y1, z + w, argb, light);
        }
        box(pose, vc, s, x0 + w, y1 - w, z0, x1 - w, y1, z0 + w, argb, light);
        box(pose, vc, s, x0 + w, y1 - w, z1 - w, x1 - w, y1, z1, argb, light);
        box(pose, vc, s, x0, y1 - w, z0 + w, x0 + w, y1, z1 - w, argb, light);
        box(pose, vc, s, x1 - w, y1 - w, z0 + w, x1, y1, z1 - w, argb, light);
    }

    /** A level piece of a surface, seen from above. */
    public static void top(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, double x0, double y, double z0, double x1, double z1,
                           int argb, int light) {
        float w = (float) (x1 - x0);
        float d = (float) (z1 - z0);
        quad(pose.last(), vc, s, (float) x0, (float) y, (float) z0, (float) x0, (float) y, (float) z1, (float) x1, (float) y, (float) z1,
            (float) x1, (float) y, (float) z0, start((float) x0, w), start((float) z0, d), w, d, argb, light, 0, 1, 0);
    }

    /** Where in the picture a stretch of this length starting there begins, so that it does not run over its edge. */
    private static float start(float at, float length) {
        float u = Mth.positiveModulo(at, 16f);
        return u + length > 16f ? 16f - length : u;
    }

    /** Four corners: top left, bottom left, bottom right, top right; the picture's part from u, v on, w by h pixels. */
    public static void quad(PoseStack.Pose p, VertexConsumer vc, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1,
                            float x2, float y2, float z2, float x3, float y3, float z3, float u, float v, float w, float h,
                            int argb, int light, float nx, float ny, float nz) {
        float u0 = s.getU(u / 16f);
        float u1 = s.getU((u + w) / 16f);
        float v0 = s.getV(v / 16f);
        float v1 = s.getV((v + h) / 16f);
        vc.addVertex(p, x0, y0, z0).setColor(argb).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, x1, y1, z1).setColor(argb).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, x2, y2, z2).setColor(argb).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, x3, y3, z3).setColor(argb).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }

    public static int mix(int a, int b, float t) {
        float f = Mth.clamp(t, 0f, 1f);
        int r = Math.round(Mth.lerp(f, a >> 16 & 255, b >> 16 & 255));
        int g = Math.round(Mth.lerp(f, a >> 8 & 255, b >> 8 & 255));
        int bl = Math.round(Mth.lerp(f, a & 255, b & 255));
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    public static int alpha(int rgb, float a) {
        return Mth.clamp(Math.round(a * 255), 0, 255) << 24 | rgb & 0xFFFFFF;
    }
}
