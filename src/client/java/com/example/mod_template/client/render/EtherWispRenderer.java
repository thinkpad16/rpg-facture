package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.ether.EtherLamp;
import com.example.mod_template.alchemy.ether.EtherWisp;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * A wisp of ether: a bright heart in a glow of its colour with a tail behind it, and as many sparks about it as the
 * bottle will have stars. While a lamp draws it, a thread of light runs down to the lamp and a ring about the wisp says
 * how full the bottle is.
 */
public final class EtherWispRenderer extends EntityRenderer<EtherWisp> {

    /** The glow, and the star beside it: one picture, as all of it goes into one buffer. */
    private static final ResourceLocation LIGHT = ModTemplate.id("textures/block/ether/light.png");
    private static final int TAIL = 14;
    private static final int THREAD = 26;
    private static final int RING = 28;
    /** The beads of a spring's rings, and the sparks that rise from it. */
    private static final int OUTER = 40;
    private static final int INNER = 20;
    private static final int COIL = 16;

    private static final class Tail {
        private final Deque<Vec3> at = new ArrayDeque<>();
        private int tick = -1;
    }

    private final Map<EtherWisp, Tail> tails = new WeakHashMap<>();

    public EtherWispRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(EtherWisp w, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        Quaternionf face = entityRenderDispatcher.cameraOrientation();
        int color = w.ether().color();
        int core = w.ether().core();
        float t = w.tickCount + partial + w.getId() * 13;
        float size = (w.elder() ? 1.35f : 1f) * Math.min(1f, (w.tickCount + partial) / 12f);
        if (w.spring()) {
            spring(w, t, partial, pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(LIGHT)), face);
            size *= 1f - Math.min(1f, w.been(partial) / 16f); // its heart goes into the ground
            if (size <= 0.02f) {
                super.render(w, yaw, partial, pose, buffers, light);
                return;
            }
        }
        float beat = 1f + 0.12f * Mth.sin(t * 0.16f);
        Vec3 here = w.getPosition(partial);
        Vec3 heart = new Vec3(0, w.getBbHeight() / 2, 0);

        VertexConsumer glow = buffers.getBuffer(RenderType.entityTranslucentEmissive(LIGHT));
        Tail tail = tails.computeIfAbsent(w, k -> new Tail());
        if (tail.tick != w.tickCount) {
            tail.tick = w.tickCount;
            tail.at.addFirst(w.position());
            while (tail.at.size() > TAIL) {
                tail.at.removeLast();
            }
        }
        int n = 0;
        for (Vec3 was : tail.at) {
            float left = 1f - n++ / (float) TAIL;
            quad(pose, glow, was.subtract(here).add(heart), face, 0.34f * left * size, 0, color, 0.75f * left);
        }
        quad(pose, glow, heart, face, 0.95f * size * beat, 0, color, 0.95f);
        quad(pose, glow, heart, face, 0.62f * size, 0, color, 1f);
        quad(pose, glow, heart, face, 0.42f * size, 0, core, 0.9f, 0.02f, 0, 0.5f, 1);

        star(pose, glow, heart, face, 0.46f * size * beat, t * 0.05f, core, 1f);
        star(pose, glow, heart, face, 0.3f * size, -t * 0.08f, 0xFFFFFF, 1f);
        int sparks = w.grade() + 1; // its stars go round it
        for (int i = 0; i < sparks; i++) {
            float a = t * 0.11f + Mth.TWO_PI * i / sparks;
            Vec3 at = heart.add(Mth.cos(a) * 0.55 * size, Mth.sin(a * 0.7f + i) * 0.2 * size, Mth.sin(a) * 0.55 * size);
            star(pose, glow, at, face, 0.16f, a, core, 1f);
        }
        if (w.level().getEntity(w.holder()) instanceof Player p) {
            thread(w, p, partial, pose, glow, face, here, heart, t);
        }
        // its heart is solid: the clouds, drawn later, do not hide it
        VertexConsumer solid = buffers.getBuffer(RenderType.entityTranslucent(LIGHT));
        quad(pose, solid, heart, face, 0.46f * size * beat, 0, PxBoxes.mix(color, core, 0.5f), 1f, 0.05f, 0, 0.5f, 1);
        quad(pose, solid, heart, face, 0.46f * size * beat, t * 0.05f, core, 1f, 0.06f, 0.5f, 49 / 64f, 17 / 32f);
        super.render(w, yaw, partial, pose, buffers, light);
    }

    /** A spring: a pool of light on the ground, two rings of beads that turn against each other, and sparks going up in a coil. */
    private static void spring(EtherWisp w, float t, float partial, PoseStack pose, VertexConsumer glow, Quaternionf face) {
        int color = w.ether().color();
        int core = w.ether().core();
        float s = Math.min(1f, w.been(partial) / 24f);
        float wide = s * (2 - s); // it opens fast and settles
        float beat = Mth.sin(t * 0.07f);
        Quaternionf flat = new Quaternionf().rotationX(-Mth.HALF_PI);
        quad(pose, glow, new Vec3(0, 0.05, 0), flat, 3.6f * wide, 0, color, 0.55f + 0.08f * beat);
        quad(pose, glow, new Vec3(0, 0.08, 0), flat, 1.5f * wide, 0, core, 0.55f - 0.08f * beat);
        for (int i = 0; i < OUTER; i++) {
            float a = Mth.TWO_PI * i / OUTER + t * 0.012f;
            float r = 2.7f * wide;
            Vec3 at = new Vec3(Mth.cos(a) * r, 0.16 + 0.07 * Mth.sin(a * 3 + t * 0.09f), Mth.sin(a) * r);
            if (i % 5 == 0) {
                star(pose, glow, at.add(0, 0.12, 0), face, 0.24f, a * 2, core, 1f);
            }
            quad(pose, glow, at, face, 0.13f, 0, color, 0.95f);
        }
        for (int i = 0; i < INNER; i++) {
            float a = Mth.TWO_PI * i / INNER - t * 0.022f;
            quad(pose, glow, new Vec3(Mth.cos(a) * 1.5 * wide, 0.12, Mth.sin(a) * 1.5 * wide), face, 0.09f, 0, core, 0.85f);
        }
        for (int i = 0; i < COIL; i++) {
            float up = Mth.frac(i / (float) COIL + t * 0.006f);
            float a = i * 2.4f + t * 0.035f + up * 3f;
            float r = 0.95f * (1f - 0.75f * up) * wide;
            float left = Mth.sin(up * Mth.PI) * wide; // out of the ground and out of sight
            Vec3 at = new Vec3(Mth.cos(a) * r, 0.1 + up * 3.4, Mth.sin(a) * r);
            quad(pose, glow, at, face, 0.17f * (1.1f - 0.7f * up), 0, color, left);
            if (i % 2 == 0) {
                star(pose, glow, at, face, 0.15f, a, core, left);
            }
        }
    }

    /** From the wisp down to the lamp, the beads running towards it. */
    private void thread(EtherWisp w, Player p, float partial, PoseStack pose, VertexConsumer glow, Quaternionf face,
                        Vec3 here, Vec3 heart, float t) {
        Vec3 to = lamp(p, partial).subtract(here);
        Vec3 way = to.subtract(heart);
        Vec3 sag = new Vec3(0, -0.12 * way.length(), 0);
        for (int i = 0; i < THREAD; i++) {
            float s = i / (float) THREAD;
            Vec3 at = heart.add(way.scale(s)).add(sag.scale(4 * s * (1 - s)))
                .add(Mth.sin(t * 0.3f + s * 9) * 0.05 * (1 - s), Mth.cos(t * 0.23f + s * 11) * 0.05 * (1 - s), 0);
            quad(pose, glow, at, face, 0.09f, 0, w.ether().color(), 0.75f);
            float bead = Mth.frac(s * 3 - t * 0.06f);
            if (bead < 0.14f) {
                star(pose, glow, at, face, 0.13f, t * 0.1f, w.ether().core(), 1f);
            }
        }
        int full = Math.round(w.fill() * RING);
        for (int i = 0; i < RING; i++) {
            float a = Mth.HALF_PI - Mth.TWO_PI * i / RING;
            Vec3 out = new Vec3(new org.joml.Vector3f(Mth.cos(a) * 0.78f, Mth.sin(a) * 0.78f, 0).rotate(face));
            quad(pose, glow, heart.add(out), face, i < full ? 0.1f : 0.045f, 0, i < full ? w.ether().core() : w.ether().color(), i < full ? 1f : 0.5f);
        }
    }

    /** Where the lamp is held, as it is seen. */
    public static Vec3 lamp(Player p, float partial) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        boolean left = !(p.getMainHandItem().getItem() instanceof EtherLamp);
        if (p == mc.player && mc.options.getCameraType().isFirstPerson()) {
            var cam = mc.gameRenderer.getMainCamera();
            // the hand is drawn at a fixed angle of view, the world at the player's own
            double wide = Math.tan(Math.toRadians(mc.options.fov().get() / 2.0)) / 0.7;
            Vec3 side = new Vec3(cam.getLeftVector()).scale((left ? 0.74 : -0.74) * wide);
            return cam.getPosition().add(new Vec3(cam.getLookVector()).scale(0.85)).add(side).add(new Vec3(cam.getUpVector()).scale(-0.26 * wide));
        }
        return p.getRopeHoldPosition(partial);
    }

    private static void quad(PoseStack pose, VertexConsumer vc, Vec3 at, Quaternionf face, float half, float roll, int rgb, float bright) {
        quad(pose, vc, at, face, half, roll, rgb, bright, 0, 0, 0.5f, 1);
    }

    /** The star, a hair nearer to the eye than the glow about it. */
    private static void star(PoseStack pose, VertexConsumer vc, Vec3 at, Quaternionf face, float half, float roll, int rgb, float bright) {
        quad(pose, vc, at, face, half, roll, rgb, bright, 0.04f, 0.5f, 49 / 64f, 17 / 32f);
    }

    private static void quad(PoseStack pose, VertexConsumer vc, Vec3 at, Quaternionf face, float half, float roll, int rgb, float bright,
                             float lift, float u0, float u1, float v1) {
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(face);
        if (roll != 0) {
            pose.mulPose(com.mojang.math.Axis.ZP.rotation(roll));
        }
        PoseStack.Pose last = pose.last();
        int color = Math.round(Mth.clamp(bright, 0, 1) * 255) << 24 | rgb & 0xFFFFFF;
        corner(vc, last, -half, -half, lift, u0, v1, color);
        corner(vc, last, half, -half, lift, u1, v1, color);
        corner(vc, last, half, half, lift, u1, 0, color);
        corner(vc, last, -half, half, lift, u0, 0, color);
        pose.popPose();
    }

    private static void corner(VertexConsumer vc, PoseStack.Pose last, float x, float y, float z, float u, float v, int color) {
        vc.addVertex(last, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(0, 1, 0);
    }

    @Override
    public ResourceLocation getTextureLocation(EtherWisp w) {
        return LIGHT;
    }
}
