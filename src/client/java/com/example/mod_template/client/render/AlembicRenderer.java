package com.example.mod_template.client.render;

import com.example.mod_template.alchemy.AlembicBlockEntity;
import com.example.mod_template.alchemy.StationBlockEntity;
import com.example.mod_template.alchemy.brew.HandDistill;
import com.example.mod_template.alchemy.brew.StationParts;
import com.example.mod_template.client.alchemy.WorkHand;
import com.example.mod_template.client.alchemy.StationClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** The alembic at work: the fire in its door, the drops from its beak in the colour of what they are, the three flasks. */
public final class AlembicRenderer extends StationRenderer {

    private static final int HEAD = 0xE6DC6A;
    private static final int TAIL = 0x5E4A34;
    /** Where a flask that has been taken away stands: the head's in front, the heart's behind. */
    private static final float[] AWAY = {3.1f, 12.9f};

    public AlembicRenderer(BlockEntityRendererProvider.Context context) {
    }

    private static final float[] TAG = {0.98f, 0.80f};

    @Override
    float[] tag() {
        return TAG;
    }

    /** The colour of the drops for 0 the head, 1 the heart, 2 the tail, and between them. */
    public static int shade(float part, int heart) {
        return part <= 1f ? PxBoxes.mix(HEAD, heart, part) : PxBoxes.mix(heart, TAIL, part - 1f);
    }

    private static final float[] GLASS = {2.85f, 4.56f, 3.3f, 0.8f};

    @Override
    float[] glass() {
        return GLASS;
    }

    @Override
    void draw(StationBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        VertexConsumer vc = buffers.getBuffer(PxBoxes.SOLID);
        HandDistill d = be.work() instanceof HandDistill w ? w : null;
        door(pose, vc, d, be.getLevel().getGameTime() % 100000 + partial, light);
        VertexConsumer clear = buffers.getBuffer(PxBoxes.CLEAR);
        potions(be, d, pose, clear, light);
        int heart = AlembicBlockEntity.color(be.item(0));
        float x = (float) StationParts.FLASK_X;
        float z = (float) StationParts.FLASK_Z;
        if (d == null) {
            flask(pose, clear, x, 0, z, 0f, 0, light);
            return;
        }
        pose.pushPose(); // on the still's belly, beside the door
        pose.translate(9.7f, 5.2f, 3.9f);
        pose.scale(0.84f, 0.84f, 0.84f);
        Thermometer.draw(pose, buffers.getBuffer(PxBoxes.SOLID), Math.min(1f, d.heat()), HandDistill.LOW, HandDistill.HIGH, true, light);
        pose.popPose();
        float moved = ease((d.time() + partial - d.changedAt()) / 9f);
        for (int i = 0; i <= d.flask(); i++) {
            float fx = x;
            float fy = 0;
            float fz = z;
            if (i < d.flask()) {
                float p = i == d.flask() - 1 ? moved : 1f;
                fz = Mth.lerp(p, z, AWAY[i]);
                fx = x + Mth.sin(p * Mth.PI) * 1.2f;
                if (p < 1f && StationClient.hands(be)) {
                    WorkHand.hold(pose, fx + 0.6f, 5f, fz);
                }
            } else if (i > 0) { // the next one is set down from above
                fy = 5f * (1f - moved);
                fx = x + 3f * (1f - moved);
            }
            int own = i == 0 ? HEAD : i == 1 ? heart : TAIL;
            int other = i == 0 ? heart : i == 1 ? 0x8A7A48 : heart;
            flask(pose, clear, fx, fy, fz, d.full(i), PxBoxes.mix(own, other, Math.min(1f, d.foul(i) * 1.6f)) & 0xFFFFFF, light);
        }
        if (d.drips() && (d.changedAt() < 0 || moved > 0.7f)) {
            int c = 0xFF000000 | shade(d.shade(), heart);
            float beat = d.heat() < HandDistill.LOW ? 15f : d.heat() > HandDistill.HIGH ? 5f : 8f;
            float fall = (d.time() + partial) % beat / beat;
            TextureAtlasSprite white = PxBoxes.sprite("white_concrete");
            float level = 0.5f + 3.4f * d.full(d.flask());
            float y = fall < 0.35f ? 8.1f : Mth.lerp((fall - 0.35f) / 0.65f * (fall - 0.35f) / 0.65f, 8.1f, level);
            float r = fall < 0.35f ? 0.42f * fall / 0.35f : 0.38f; // it swells on the beak, then falls
            PxBoxes.box(pose, vc(buffers), white, x - r * 0.8f, y - r * 1.3f, z - r * 0.8f, x + r * 0.8f, y + r, z + r * 0.8f, c, LightTexture.FULL_BRIGHT);
        }
    }

    private static VertexConsumer vc(MultiBufferSource buffers) {
        return buffers.getBuffer(PxBoxes.SOLID);
    }

    private static void door(PoseStack pose, VertexConsumer vc, HandDistill d, float time, int light) {
        PxBoxes.box(pose, vc, PxBoxes.sprite("brew_copper"), 5.7, 2, 4.7, 10.3, 5, 5, WHITE, light);
        PxBoxes.box(pose, vc, PxBoxes.sprite("coal_block"), 6.3, 2.3, 4.6, 9.7, 4.6, 4.72, d == null ? 0xFF404040 : 0xFF806050, light);
        if (d == null) {
            return;
        }
        float heat = Mth.clamp(d.heat(), 0f, 1.1f);
        float blown = Mth.clamp(1f - (d.time() - d.blowAt()) / 10f, 0f, 1f);
        PxBoxes.box(pose, vc, PxBoxes.sprite("magma"), 6.3, 2.3, 4.55, 9.7, 2.3 + 0.8 + heat, 4.6, PxBoxes.mix(0x6A3A28, 0xFFE0A0, heat), LightTexture.FULL_BRIGHT);
        TextureAtlasSprite fire = PxBoxes.sprite("campfire_fire");
        float high = 1f + 2.6f * heat + 1.6f * blown;
        for (int i = 0; i < 3; i++) {
            float up = high * (0.8f + 0.25f * Mth.sin(time * 0.8f + i * 2f));
            float x = 6.9f + i * 1.1f;
            float z = 4.45f - i * 0.05f - blown * 0.5f;
            PxBoxes.quad(pose.last(), vc, fire, x - 1f, 2.3f + up, z, x - 1f, 2.3f, z, x + 1f, 2.3f, z, x + 1f, 2.3f + up, z, 0, 2, 16, 14, WHITE,
                LightTexture.FULL_BRIGHT, 0, 1, 0);
        }
        // the pot's belly takes the colour of the fire
        if (heat > 0.6f) {
            int red = PxBoxes.mix(0xE8D8D0, 0xFF7A3A, (heat - 0.6f) * 1.6f);
            PxBoxes.box(pose, vc, PxBoxes.sprite("brew_copper"), 4.55, 5.1, 5.55, 11.45, 6.1, 10.45, red, light);
            PxBoxes.box(pose, vc, PxBoxes.sprite("brew_copper"), 5.55, 5.1, 4.55, 10.45, 6.1, 11.45, red, light);
            PxBoxes.box(pose, vc, PxBoxes.sprite("brew_copper"), 4.9, 5.1, 4.9, 11.1, 6.1, 11.1, red, light);
        }
    }

    /** A round-bellied flask, its foot at y. */
    private static void flask(PoseStack pose, VertexConsumer vc, float x, float y, float z, float full, int rgb, int light) {
        TextureAtlasSprite white = PxBoxes.sprite("white_concrete");
        pose.pushPose();
        pose.translate(x, y, z);
        if (full > 0.02f) {
            int c = 0xFF000000 | rgb;
            float up = 0.3f + 3.6f * full;
            PxBoxes.box(pose, vc, white, -1.25, 0.25, -1.25, 1.25, Math.min(up, 3.3f), 1.25, c, light);
            if (up > 3.3f) {
                PxBoxes.box(pose, vc, white, -0.8, 3.3, -0.8, 0.8, up, 0.8, c, light);
            }
        }
        int glass = PxBoxes.alpha(0xDCEEF6, 0.20f);
        int edge = PxBoxes.alpha(0xEAF6FC, 0.62f);
        PxBoxes.box(pose, vc, white, -1.55, 0.02, -1.55, 1.55, 3.6, 1.55, glass, light);
        PxBoxes.edges(pose, vc, white, -1.57, 0.02, -1.57, 1.57, 3.62, 1.57, 0.16, edge, light);
        PxBoxes.box(pose, vc, white, -1, 3.62, -1, 1, 4.3, 1, glass, light);
        PxBoxes.box(pose, vc, white, -0.6, 4.3, -0.6, 0.6, 6.2, 0.6, glass, light);
        PxBoxes.edges(pose, vc, white, -0.62, 4.3, -0.62, 0.62, 6.2, 0.62, 0.13, edge, light);
        PxBoxes.box(pose, vc, white, -0.9, 6.1, -0.9, 0.9, 6.6, 0.9, PxBoxes.alpha(0xF4FAFF, 0.60f), light);
        PxBoxes.box(pose, vc, white, -1.65, 0, -1.65, 1.65, 0.25, 1.65, PxBoxes.alpha(0xF4FAFF, 0.55f), light);
        PxBoxes.box(pose, vc, white, 0.55, 1.4, -1.62, 0.95, 3.0, -1.57, PxBoxes.alpha(0xFFFFFF, 0.80f), light); // a gleam
        pose.popPose();
    }

    /** The potions to be distilled wait on the hearth at the alembic's other side; what has run through the still is gone from them. */
    private static void potions(StationBlockEntity be, HandDistill d, PoseStack pose, VertexConsumer clear, int light) {
        float gone = d == null ? 0f : Math.min(1f, (d.full(0) + d.full(1) + d.full(2)) / 3f);
        for (int i = 0; i < be.size(); i++) {
            ItemStack s = be.item(i);
            if (s.isEmpty()) {
                continue;
            }
            pose.pushPose();
            pose.translate(3f, 2f - 16f, 7.6f + i * 2.9f - 1.6f);
            AlchemyTableRenderer.bottle(pose, clear, 0f, 0.92f * (1f - gone), d == null, AlembicBlockEntity.color(s), false, light);
            pose.popPose();
        }
    }
}
