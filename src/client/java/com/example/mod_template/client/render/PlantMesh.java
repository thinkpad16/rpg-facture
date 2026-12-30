package com.example.mod_template.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * An item's own picture as something soft: cut into pieces, bent, wrung, squashed. It stands in the pose with its foot
 * at y 0 and its face to the alchemist (z below 0), in pixels; x grows to the alchemist's left.
 */
public final class PlantMesh {

    /** Moves a point: {@code u} 0 the picture's left edge .. 1, {@code v} 0 its foot .. 1; {@code p} is x, y, z as it lies flat. */
    public interface Bend {
        void at(float u, float v, float[] p);
    }

    public static final Bend STILL = (u, v, p) -> { };

    private PlantMesh() {
    }

    /** The part of a picture between u0..u1 and v0..v1, {@code size} pixels high for the whole of it. */
    public static void draw(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, float u0, float v0, float u1, float v1, float size,
                            Bend bend, int argb, int light) {
        int cols = Math.max(1, Math.round((u1 - u0) * 8));
        int rows = Math.max(1, Math.round((v1 - v0) * 8));
        float[][] p = new float[4][3];
        for (int layer = -1; layer <= 1; layer++) { // three sheets, so that it is not thin as paper
            float z = layer * size * 0.035f;
            for (int i = 0; i < cols; i++) {
                float a = u0 + (u1 - u0) * i / cols;
                float b = u0 + (u1 - u0) * (i + 1) / cols;
                for (int j = 0; j < rows; j++) {
                    float c = v0 + (v1 - v0) * j / rows;
                    float d = v0 + (v1 - v0) * (j + 1) / rows;
                    put(p[0], a, d, z, size, bend);
                    put(p[1], a, c, z, size, bend);
                    put(p[2], b, c, z, size, bend);
                    put(p[3], b, d, z, size, bend);
                    PxBoxes.quad(pose.last(), vc, s, p[0][0], p[0][1], p[0][2], p[1][0], p[1][1], p[1][2], p[2][0], p[2][1], p[2][2],
                        p[3][0], p[3][1], p[3][2], a * 16, (1 - d) * 16, (b - a) * 16, (d - c) * 16, argb, light, 0, 1, 0);
                }
            }
        }
    }

    private static void put(float[] p, float u, float v, float z, float size, Bend bend) {
        p[0] = (0.5f - u) * size;
        p[1] = v * size;
        p[2] = z;
        bend.at(u, v, p);
    }

    /** Turns a point in the picture's plane about another, by an angle in radians (above zero: over to the alchemist's right). */
    public static void turn(float[] p, float x, float y, float angle) {
        float sin = (float) Math.sin(angle);
        float cos = (float) Math.cos(angle);
        float dx = p[0] - x;
        float dy = p[1] - y;
        p[0] = x + dx * cos - dy * sin;
        p[1] = y + dx * sin + dy * cos;
    }
}
