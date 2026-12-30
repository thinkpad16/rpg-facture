package com.example.mod_template.client.alchemy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * An alchemist's own hand at work: the one the game shows anyway, never a second one. It stays where it is and only
 * leans a little towards the thing that is being worked with, and goes along with its movement; it never lies over the
 * work and never touches it, and whatever was held is put away meanwhile. Whoever draws a tool says where it is
 * ({@link #hold}); the hand itself is drawn by the game ({@code ItemInHandRendererMixin} moves it).
 */
public final class WorkHand {

    /** Such a part of the way the hand goes, and never farther than this, in blocks. */
    private static final float SHARE = 0.24f;
    private static final float FARTHEST = 0.21f;
    /** It leans forward sooner than over the table or up: there lie the book and the bowls. */
    private static final float ACROSS = 0.07f;
    private static final float UP = 0.03f;
    /** How much of a tool's own movement the hand makes. */
    private static final float ALONG = 0.45f;

    /** Where the tool is, from the eyes: x to the right, y up, z back. */
    private static final Vector3f TOOL = new Vector3f();
    /** The same, slowly: what the tool does round it is its movement. */
    private static final Vector3f MIDDLE = new Vector3f();
    /** How far the hand has leaned out. */
    private static final Vector3f LEAN = new Vector3f();
    private static float goal;
    private static float out;
    private static boolean fresh = true;
    /** Whether the one who looks is at work and looks at it, and how surely (0..1). */
    private static boolean working;
    private static float calm;
    /** The click of this moment, 0..1: a little push instead of the game's own swing. */
    private static float push;
    private static long before;

    private WorkHand() {
    }

    public static void register() {
        WorldRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, hit) -> {
            move(context.camera());
            return true;
        });
    }

    /** The hand works with what is at the point x, y, z of what is being drawn with this pose now. */
    public static void hold(PoseStack pose, float x, float y, float z) {
        reach(pose, x, y, z, 1f);
    }

    /** The hand is only getting ready for it: it leans less ({@code part} of 1). */
    public static void reach(PoseStack pose, float x, float y, float z, float part) {
        if (goal < part) { // what is done now goes before what comes next
            pose.last().pose().transformPosition(x, y, z, TOOL);
            goal = part;
        }
    }

    /** Whether the hand of the one who looks is to be seen at all. */
    public static boolean seen(Minecraft mc) {
        return mc.player != null && mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == mc.player && !mc.player.isInvisible()
            && !mc.options.hideGui;
    }

    /** Told every frame while the one who looks has work going on at this block; it counts while the eyes are on it, so a blow at a mob stays a blow. */
    public static void working(BlockPos at) {
        working |= Minecraft.getInstance().hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
            && hit.getBlockPos().distManhattan(at) <= 2;
    }

    /** At work a click is no blow: of the game's swing, which would lay the fist on the pot, only a push is left. */
    public static float calmed(InteractionHand hand, float swing) {
        if (hand != InteractionHand.MAIN_HAND) {
            return swing;
        }
        push = Mth.sin(Mth.sqrt(swing) * Mth.PI) * calm;
        return calm > 0.5f ? 0f : swing;
    }

    /** At work the hand is free: what it held is put away, as when another thing is taken, and comes back after it. */
    public static ItemStack freed(InteractionHand hand, ItemStack held) {
        return hand == InteractionHand.MAIN_HAND && calm > 0.5f ? ItemStack.EMPTY : held;
    }

    /** Moves the hand the game is about to draw. */
    public static void lean(InteractionHand hand, PoseStack pose) {
        if (hand != InteractionHand.MAIN_HAND) {
            pose.translate(0f, -0.8f * calm, 0f); // a shield does not hang over the work either
            return;
        }
        if (calm > 0.01f && calm < 0.99f && Minecraft.getInstance().player != null && !Minecraft.getInstance().player.getMainHandItem().isEmpty()) {
            pose.translate(0f, -0.7f * (1f - Math.abs(2f * calm - 1f)), 0f);
        }
        if (push > 0f) {
            pose.translate(0f, -0.02f * push, -0.09f * push);
            pose.mulPose(Axis.XP.rotationDegrees(-5f * push));
        }
        if (out <= 0f) {
            return;
        }
        float t = out * out * (3f - 2f * out);
        pose.translate(LEAN.x * t, LEAN.y * t, LEAN.z * t);
        // the wrist follows: over to where the hand goes, the fingers a little down on the thing
        pose.mulPose(Axis.YP.rotationDegrees(-34f * LEAN.x * t));
        pose.mulPose(Axis.XP.rotationDegrees(26f * LEAN.y * t));
    }

    private static void move(Camera camera) {
        long now = System.nanoTime();
        float dt = Mth.clamp((now - before) / 1e9f, 0f, 0.1f);
        before = now;
        Minecraft mc = Minecraft.getInstance();
        float wanted = seen(mc) ? goal : 0f;
        goal = 0f;
        calm += ((working ? 1f : 0f) - calm) * (1f - (float) Math.exp(-dt * 12f));
        working = false;
        out += (wanted - out) * (1f - (float) Math.exp(-dt * (wanted > out ? 9f : 6f)));
        if (wanted == 0f) { // it goes back from where it is
            if (out < 0.01f) {
                out = 0f;
                fresh = true;
            }
            return;
        }
        float side = mc.player.getMainArm() == HumanoidArm.RIGHT ? 1f : -1f;
        Matrix3f eyes = new Matrix3f(new Vector3f(camera.getLeftVector()).negate(), new Vector3f(camera.getUpVector()),
            new Vector3f(camera.getLookVector()).negate()).transpose();
        Vector3f tool = eyes.transform(TOOL, new Vector3f());
        if (fresh) {
            MIDDLE.set(tool);
        }
        MIDDLE.lerp(tool, 1f - (float) Math.exp(-dt * 2.2f));
        Vector3f to = shortened(new Vector3f(MIDDLE).sub(side * 0.42f, -0.38f, -0.72f).mul(SHARE), FARTHEST);
        to.add(shortened(new Vector3f(tool).sub(MIDDLE).mul(ALONG), 0.12f));
        to.x = side * Math.max(-ACROSS, side * to.x); // it keeps to its own side
        to.y = Math.min(UP, to.y);
        if (fresh) {
            LEAN.set(to);
            fresh = false;
        }
        LEAN.lerp(to, 1f - (float) Math.exp(-dt * 14f));
    }

    private static Vector3f shortened(Vector3f v, float most) {
        float length = v.length();
        return length > most ? v.mul(most / length) : v;
    }
}
