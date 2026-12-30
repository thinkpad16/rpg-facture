package com.example.mod_template.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Pages written by hand: an item drawn in ink and washed over with thin paint, a step of the work, lines of writing. The
 * pose stands at the page's middle, in pixels, x to the reader's left and z away from them; y 0 is the paper.
 */
public final class Sketch {

    private static final int INK = 0xFF4A3018;
    private static final int WASH = 0x9CF0D8B4;
    /** Which pixels of a picture lie on its edge; the pictures themselves are let go of with the resources. */
    private static final Map<TextureAtlasSprite, boolean[]> EDGES = new WeakHashMap<>();

    private Sketch() {
    }

    /** The picture an item is drawn by. */
    public static TextureAtlasSprite sprite(ItemStack stack) {
        return Minecraft.getInstance().getItemRenderer().getModel(stack, null, null, 0).getParticleIcon();
    }

    /** An item in ink and wash, {@code size} pixels across, its middle at x, z. */
    public static void item(PoseStack pose, MultiBufferSource buffers, ItemStack stack, float x, float z, float size, int light) {
        TextureAtlasSprite s = sprite(stack);
        VertexConsumer vc = buffers.getBuffer(PxBoxes.CLEAR);
        float half = size / 2;
        PxBoxes.quad(pose.last(), vc, s, x + half, 0.03f, z + half, x + half, 0.03f, z - half, x - half, 0.03f, z - half,
            x - half, 0.03f, z + half, 0, 0, 16, 16, WASH, light, 0, 1, 0);
        SpriteContents c = s.contents();
        int w = c.width();
        int h = c.height();
        boolean[] edge = EDGES.computeIfAbsent(s, Sketch::edge);
        float px = size / w;
        float py = size / h;
        TextureAtlasSprite white = PxBoxes.sprite("white_concrete");
        for (int i = 0; i < edge.length; i++) {
            if (!edge[i]) {
                continue;
            }
            float x1 = x + half - i % w * px;
            float z1 = z + half - i / w * py;
            stroke(pose, vc, white, x1 - px, z1 - py, x1, z1, 0.05f, INK, light);
        }
    }

    private static boolean[] edge(TextureAtlasSprite s) {
        SpriteContents c = s.contents();
        int w = c.width();
        int h = c.height();
        boolean[] out = new boolean[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out[y * w + x] = !c.isTransparent(0, x, y) && (x == 0 || y == 0 || x == w - 1 || y == h - 1 || c.isTransparent(0, x - 1, y)
                    || c.isTransparent(0, x + 1, y) || c.isTransparent(0, x, y - 1) || c.isTransparent(0, x, y + 1));
            }
        }
        return out;
    }

    /** A picture of its own, in the same thin paint. */
    public static void picture(PoseStack pose, MultiBufferSource buffers, ResourceLocation texture, float x, float z, float size, int light) {
        picture(pose, buffers, texture, x, z, size, 0xD0F4DEBE, light);
    }

    public static void picture(PoseStack pose, MultiBufferSource buffers, ResourceLocation texture, float x, float z, float size, int argb, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentCull(texture));
        PoseStack.Pose p = pose.last();
        float h = size / 2;
        float[][] at = {{x + h, z + h, 0, 0}, {x + h, z - h, 0, 1}, {x - h, z - h, 1, 1}, {x - h, z + h, 1, 0}};
        for (float[] c : at) {
            vc.addVertex(p, c[0], 0.04f, c[1]).setColor(argb).setUv(c[2], c[3])
                .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
        }
    }

    /** Lines of writing from {@code left} to {@code right} (x grows to the reader's left), one below the other; the last one is short. */
    public static void writing(PoseStack pose, MultiBufferSource buffers, float left, float right, float z, int lines, int seed, int light) {
        VertexConsumer vc = buffers.getBuffer(PxBoxes.CLEAR);
        TextureAtlasSprite white = PxBoxes.sprite("white_concrete");
        for (int i = 0; i < lines; i++) {
            float at = left;
            float end = i == lines - 1 ? left - (left - right) * 0.55f : right;
            int word = seed * 31 + i * 7;
            while (at > end + 0.15f) { // words, long and short
                word = word * 1103515245 + 12345;
                float len = Math.min(at - end, 0.3f + 0.13f * ((word >>> 16) % 6));
                stroke(pose, vc, white, at - len, z - i * 0.52f - 0.09f, at, z - i * 0.52f + 0.09f, 0.03f, 0xB05A3C20, light);
                at -= len + 0.17f;
            }
        }
    }

    /** A heading, ruled off. */
    public static void heading(PoseStack pose, MultiBufferSource buffers, float left, float right, float z, int light) {
        VertexConsumer vc = buffers.getBuffer(PxBoxes.CLEAR);
        TextureAtlasSprite white = PxBoxes.sprite("white_concrete");
        float inset = (left - right) * 0.16f;
        stroke(pose, vc, white, right + inset, z - 0.13f, left - inset, z + 0.13f, 0.03f, 0xD09A4A22, light);
        stroke(pose, vc, white, right, z - 0.42f, left, z - 0.36f, 0.03f, 0x905A3C20, light);
    }

    private static void stroke(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, float x0, float z0, float x1, float z1, float y, int argb, int light) {
        PxBoxes.quad(pose.last(), vc, s, x1, y, z1, x1, y, z0, x0, y, z0, x0, y, z1, 4, 4, 1, 1, argb, light, 0, 1, 0);
    }
}
