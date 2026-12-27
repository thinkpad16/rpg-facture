package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.client.smith.ForgeVisuals;
import com.example.mod_template.client.smith.SmithWorldSession;
import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;

/**
 * Diegetic world-space 3D animations for vanilla stations used by the Blacksmith (currently {@link Blocks#GRINDSTONE}
 * sharpening), rendered cleanly in {@code WorldRenderEvents.AFTER_ENTITIES} in native Minecraft voxel style:
 * <ul>
 *   <li>Places the smith's actual 3D weapon pressed directly against the spinning stone wheel, sliding smoothly from
 *       heel to tip across the active sharpening zones and tilting dynamically with LMB pressure;</li>
 *   <li>Draws subtle orbiting stone motion ribs around the wheel rim so the grindstone visibly spins faster as you
 *       bear down;</li>
 *   <li>Adds a crisp glowing golden contact flare in the sweet spot, cherry-orange edge glow when overheated, and a
 *       bright silver-gold razor glint sweep each time a blade section completes.</li>
 * </ul>
 */
public final class SmithWorldRenderer {

    private static final ResourceLocation WHITE_TEX = ModTemplate.id("textures/misc/white.png");

    private SmithWorldRenderer() {
    }

    public static void render(WorldRenderContext context) {
        SmithWorldSession session = SmithWorldSession.current();
        if (session == null || !SmithWorldSession.isActive() || session.kind() != CraftGame.SHARPEN) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        PoseStack pose = context.matrixStack();
        MultiBufferSource buffers = context.consumers();
        if (level == null || pose == null || buffers == null) {
            return;
        }
        BlockPos pos = session.pos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.GRINDSTONE)) {
            return;
        }

        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        float time = (level.getGameTime() + partial) * 0.05f;
        float entry = SmithWorldSession.entryBlend(partial);
        float smoothEntry = entry * entry * (3f - 2f * entry);
        float press = SmithWorldSession.grindPress(partial);
        float along = session.sharpenAlong(partial);
        float overheat = session.sharpenOverheat(partial);
        float wheelDeg = session.wheelAngle(partial);
        float glint = session.sharpenGlint(partial);
        boolean inBand = session.inBand();
        boolean overPress = session.overPress();

        Vec3 cam = context.camera().getPosition();
        int light = LevelRenderer.getLightColor(level, pos.above());
        Direction facing = state.getValue(GrindstoneBlock.FACING);
        AttachFace face = state.getValue(GrindstoneBlock.FACE);

        pose.pushPose();
        pose.translate(pos.getX() + 0.5 - cam.x, pos.getY() + 0.5 - cam.y, pos.getZ() + 0.5 - cam.z);

        // Align local frame with vanilla grindstone wheel: +Y = outward top of wheel, +Z = facing front, ±X = axle
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        if (face == AttachFace.WALL) {
            pose.mulPose(Axis.XP.rotationDegrees(90.0f));
        } else if (face == AttachFace.CEILING) {
            pose.mulPose(Axis.XP.rotationDegrees(180.0f));
        }
        // Vanilla floor grindstone wheel center sits at y = 10/16 (+0.125 above block center), radius = 6/16 = 0.375
        pose.translate(0.0f, 0.125f, 0.0f);

        // 1. Subtle rotating stone-grain motion ribs hugging the grindstone wheel circumference
        VertexConsumer transVc = buffers.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
        float wheelR = 0.379f;
        for (int i = 0; i < 4; i++) {
            float deg = (wheelDeg + i * 90.0f) % 360.0f;
            pose.pushPose();
            pose.mulPose(Axis.XP.rotationDegrees(deg));
            float shade = (i % 2 == 0) ? 0.84f : 0.70f;
            float a = 0.16f + 0.14f * press;
            drawBox(pose, transVc, -0.232f, wheelR - 0.002f, -0.018f, 0.232f, wheelR + 0.004f, 0.018f,
                shade, shade * 0.99f, shade * 0.96f, a * smoothEntry, light);
            pose.popPose();
        }

        // 2. Contact flare where steel meets stone (golden sweet-spot gleam / red-orange overheat glow)
        if (inBand || overheat > 0.18f || glint > 0.02f) {
            float pulse = 0.65f + 0.35f * Mth.sin(time * 28.0f);
            float glowR = 1.0f;
            float glowG = overPress || overheat > 0.35f ? 0.34f : 0.84f;
            float glowB = overPress || overheat > 0.35f ? 0.16f : 0.36f;
            float glowA = Math.min(0.85f, (inBand ? 0.45f * pulse : 0.25f) + overheat * 0.45f) * smoothEntry;
            float halfW = 0.09f + 0.05f * press + 0.16f * glint;
            drawBox(pose, transVc, -halfW, 0.376f, 0.02f, halfW, 0.394f, 0.13f,
                glowR, glowG, glowB, glowA, LightTexture.FULL_BRIGHT);
        }

        // 3. In third-person (F5), render the 3D weapon pressed directly against the spinning stone wheel;
        //    in first-person, the player's own held weapon leans & slides directly onto the wheel (no duplicate sword!).
        ItemStack blade = session.targetIcon();
        if (!blade.isEmpty() && !mc.options.getCameraType().isFirstPerson()) {
            float vibX = (inBand || overPress) ? Mth.sin(time * 92.0f) * 0.007f * press : 0f;
            float vibY = (inBand || overPress) ? Mth.cos(time * 76.0f) * 0.005f * press : 0f;
            float liftIn = (1.0f - smoothEntry) * 0.22f;
            float slideX = (along - 0.5f) * 0.44f;
            float contactY = 0.405f - 0.026f * press + liftIn + vibY;

            pose.pushPose();
            pose.translate(slideX + vibX, contactY, 0.08f);
            pose.mulPose(Axis.XP.rotationDegrees(16.0f + 11.0f * press));
            pose.mulPose(Axis.YP.rotationDegrees(-90.0f));
            if (ForgeVisuals.shown(blade) != null) {
                float edgeTemp = overheat > 0.15f
                    ? Mth.lerp(overheat, 420.0f, 980.0f)
                    : ForgeMetalLogic.AMBIENT_TEMP_C;
                ForgeVisuals.drawLying(pose, buffers, blade, 0.86f, edgeTemp,
                    overheat > 0.35f ? LightTexture.FULL_BRIGHT : light, time, -1, -1);
            } else {
                pose.mulPose(Axis.XP.rotationDegrees(90.0f));
                pose.mulPose(Axis.ZP.rotationDegrees(-45.0f));
                pose.scale(0.65f, 0.65f, 0.65f);
                mc.getItemRenderer().renderStatic(blade, ItemDisplayContext.FIXED,
                    overheat > 0.45f ? LightTexture.FULL_BRIGHT : light, OverlayTexture.NO_OVERLAY,
                    pose, buffers, level, 0);
            }
            pose.popPose();
        }
        // Crisp silver-gold razor glint sweep flashing across the wheel top whenever a blade section completes!
        if (glint > 0.02f) {
            float gx = Mth.lerp(1.0f - glint, -0.26f, 0.26f);
            transVc = buffers.getBuffer(RenderType.entityTranslucent(WHITE_TEX)); // the blade has closed the first one
            drawBox(pose, transVc, gx - 0.055f, 0.382f, 0.02f, gx + 0.055f, 0.415f, 0.16f,
                1.0f, 0.96f, 0.72f, 0.72f * glint, LightTexture.FULL_BRIGHT);
        }

        pose.popPose();
    }

    /** Shared crisp Minecraft voxel box helper (coordinates in block units). */
    public static void drawBox(
        PoseStack poseStack,
        VertexConsumer vc,
        float x0, float y0, float z0,
        float x1, float y1, float z1,
        float r, float g, float b, float a,
        int light
    ) {
        PoseStack.Pose p = poseStack.last();
        float side = light == LightTexture.FULL_BRIGHT ? 0.96f : 0.84f;
        quad(p, vc, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, a, light, 0, 1, 0);
        quad(p, vc, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, r * 0.74f, g * 0.74f, b * 0.74f, a, light, 0, -1, 0);
        quad(p, vc, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, r * side, g * side, b * side, a, light, 0, 0, 1);
        quad(p, vc, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, r * side, g * side, b * side, a, light, 0, 0, -1);
        quad(p, vc, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, r * side, g * side, b * side, a, light, 1, 0, 0);
        quad(p, vc, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, r * side, g * side, b * side, a, light, -1, 0, 0);
    }

    private static void quad(
        PoseStack.Pose p, VertexConsumer vc,
        float x0, float y0, float z0,
        float x1, float y1, float z1,
        float x2, float y2, float z2,
        float x3, float y3, float z3,
        float r, float g, float b, float a,
        int light, float nx, float ny, float nz
    ) {
        vc.addVertex(p, x0, y0, z0).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, x1, y1, z1).setColor(r, g, b, a).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, x2, y2, z2).setColor(r, g, b, a).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, x3, y3, z3).setColor(r, g, b, a).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }
}
