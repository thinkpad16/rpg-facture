package com.example.mod_template.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;

/**
 * The beat, told by the vessel itself: a glow runs along its rim, pixel by pixel, and the hand is to move when it has
 * gone all the way round. On the pot it runs the way the ladle is to go; on the mortar it comes from both sides and
 * closes before the alchemist.
 */
public final class RimLight {

    private static final int EMBER = 0xFF7A1E;
    private static final int GLOW = 0xFFB030;
    private static final int HOT = 0xFFDC78;

    /** One pixel of a rim, seen from above: where it is, and how far it lies from the far side, 0 .. 1 clockwise. */
    private record Cell(float x0, float z0, float x1, float z1, float round) {
        static Cell of(float x0, float z0, float x1, float z1) {
            double a = Math.atan2((z0 + z1) / 2, (x0 + x1) / 2) - Math.PI / 2;
            return new Cell(x0, z0, x1, z1, (float) Mth.positiveModulo(a / (Math.PI * 2), 1.0));
        }
    }

    private static final List<Cell> POT = new ArrayList<>();
    private static final List<Cell> BOWL = new ArrayList<>();

    static {
        for (int side = -1; side <= 1; side += 2) {
            float in = side * 4f;
            float out = side * 5.4f;
            for (int i = -3; i < 3; i++) {
                POT.add(Cell.of(i, Math.min(in, out), i + 1, Math.max(in, out)));
                POT.add(Cell.of(Math.min(in, out), i, Math.max(in, out), i + 1));
            }
            for (int other = -1; other <= 1; other += 2) {
                POT.add(Cell.of(Math.min(side * 3f, side * 4.4f), Math.min(other * 3f, other * 4.4f), Math.max(side * 3f, side * 4.4f), Math.max(other * 3f, other * 4.4f)));
            }
        }
        for (int x = -4; x < 4; x++) {
            for (int z = -4; z < 4; z++) {
                if (x == -4 || x == 3 || z == -4 || z == 3) {
                    BOWL.add(Cell.of(x, z, x + 1, z + 1));
                }
            }
        }
        POT.sort(Comparator.comparingDouble(Cell::round));
        BOWL.sort(Comparator.comparingDouble(Cell::round));
    }

    private RimLight() {
    }

    /** The pose in the middle of the pot at the height of its rim, in pixels, the alchemist at negative z. {@code left}: 1 a whole beat away .. 0 now. */
    public static void pot(PoseStack pose, MultiBufferSource buffers, float left, boolean clockwise, boolean due) {
        draw(pose, buffers, POT, left, due, false, c -> clockwise ? c.round : 1f - c.round);
    }

    /**
     * The pot of a brew on ether: the light has the ether's colour. {@code hidden}: it still runs both ways, and which of
     * them is the right one nobody can tell yet.
     */
    public static void ether(PoseStack pose, MultiBufferSource buffers, float left, boolean clockwise, boolean due, boolean hidden, int color, int core) {
        draw(pose, buffers, POT, left, due, false, hidden ? c -> Math.min(c.round, 1f - c.round) : c -> clockwise ? c.round : 1f - c.round,
            PxBoxes.mix(color, 0x000000, 0.25f), color, PxBoxes.mix(color, core, 0.75f));
    }

    public static void bowl(PoseStack pose, MultiBufferSource buffers, float left, boolean due) {
        draw(pose, buffers, BOWL, left, due, false, c -> 1f - Math.abs(2f * c.round - 1f));
    }

    /** The same for something that is held and let go of: {@code share} of the way to the right moment, red when it is past. */
    public static void held(PoseStack pose, MultiBufferSource buffers, float share, boolean due, boolean past) {
        draw(pose, buffers, BOWL, 1f - Math.min(1f, share), due, past, c -> 1f - Math.abs(2f * c.round - 1f));
    }

    private interface Way {
        float of(Cell c);
    }

    private static void draw(PoseStack pose, MultiBufferSource buffers, List<Cell> cells, float left, boolean due, boolean past, Way way) {
        draw(pose, buffers, cells, left, due, past, way, EMBER, GLOW, HOT);
    }

    private static void draw(PoseStack pose, MultiBufferSource buffers, List<Cell> cells, float left, boolean due, boolean past, Way way,
                             int ember, int glow, int hot) {
        float gone = 1f - left; // so much of the rim glows
        if (gone <= 0f) {
            return;
        }
        VertexConsumer vc = buffers.getBuffer(PxBoxes.CLEAR);
        TextureAtlasSprite white = PxBoxes.sprite("snow");
        float fade = Mth.clamp(1f + left * 2.2f, 0f, 1f); // it cools when the moment has passed
        for (Cell c : cells) {
            float behind = gone - way.of(c);
            if (behind < 0f && !due) {
                continue;
            }
            float head = Mth.clamp(1f - behind * 5f, 0f, 1f); // brightest where it has just come to
            int rgb = past ? 0xE03A20 : due ? hot : PxBoxes.mix(PxBoxes.mix(ember, glow, 0.35f + 0.65f * gone), hot, head);
            float a = (due ? 0.95f : 0.80f + 0.15f * head) * fade;
            PxBoxes.box(pose, vc, white, c.x0 - 0.03, -0.35, c.z0 - 0.03, c.x1 + 0.03, 0.06, c.z1 + 0.03, PxBoxes.alpha(rgb, a), LightTexture.FULL_BRIGHT);
            if (due || head > 0.5f) { // its light stands a little over the metal
                PxBoxes.box(pose, vc, white, c.x0 + 0.1, 0.06, c.z0 + 0.1, c.x1 - 0.1, due ? 0.6 : 0.45, c.z1 - 0.1, PxBoxes.alpha(rgb, 0.22f * fade), LightTexture.FULL_BRIGHT);
            }
        }
    }
}
