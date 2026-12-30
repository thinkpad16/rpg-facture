package com.example.mod_template.client.alchemy;

import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.AlchemyStationBlock;
import com.example.mod_template.alchemy.ShelfBlockEntity;
import com.example.mod_template.alchemy.StationBlockEntity;
import com.example.mod_template.alchemy.brew.BrewNet;
import com.example.mod_template.alchemy.brew.BrewParts;
import com.example.mod_template.alchemy.brew.HandDistill;
import com.example.mod_template.alchemy.brew.HandGrind;
import com.example.mod_template.alchemy.brew.HandRunes;
import com.example.mod_template.alchemy.brew.HandWork;
import com.example.mod_template.alchemy.brew.StationParts;
import com.example.mod_template.client.render.AlembicRenderer;
import com.example.mod_template.client.render.CircleRenderer;
import com.example.mod_template.client.render.MortarRenderer;
import com.example.mod_template.client.render.ShelfRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** The mortar, the alembic and the circle in the player's hands: what is aimed at, the held button, what floats over them. */
public final class StationClient {

    private static boolean released;
    /** The station something is held at: looking away does not let go of it. */
    @Nullable
    private static StationBlockEntity held;

    private StationClient() {
    }

    public static void register() {
        BlockEntityRenderers.register(AlchemyContent.MORTAR_BE, MortarRenderer::new);
        BlockEntityRenderers.register(AlchemyContent.ALEMBIC_BE, AlembicRenderer::new);
        BlockEntityRenderers.register(AlchemyContent.CIRCLE_BE, CircleRenderer::new);
        BlockEntityRenderers.register(AlchemyContent.SHELF_BE, ShelfRenderer::new);
        WorldRenderEvents.BLOCK_OUTLINE.register((context, outline) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!outline.blockState().is(AlchemyContent.SHELF) || context.consumers() == null || mc.level == null
                || !(mc.hitResult instanceof BlockHitResult hit) || !(mc.level.getBlockEntity(outline.blockPos()) instanceof ShelfBlockEntity shelf)) {
                return true;
            }
            ShelfRenderer.outline(shelf, hit, context.matrixStack(), context.consumers(), context.camera().getPosition());
            return false;
        });
        ClientTickEvents.END_CLIENT_TICK.register(StationClient::tick);
        WorldRenderEvents.BLOCK_OUTLINE.register((context, outline) -> {
            Minecraft mc = Minecraft.getInstance();
            StationBlockEntity be = aimed(mc);
            if (be == null || be.work() == null || context.consumers() == null || !(mc.hitResult instanceof BlockHitResult hit)) {
                return true;
            }
            HandWork work = be.work();
            Direction facing = be.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
            int part = StationParts.at(work.kind, work.size, hit.getLocation(), be.getBlockPos(), facing);
            AABB box = null;
            if (work instanceof HandDistill) {
                box = part == HandDistill.FLASK ? new AABB(12.6, 0, 6.4, 15.8, 6.8, 9.6) : new AABB(5.6, 2, 4.5, 10.4, 5.1, 5);
            } else { // the runes show by themselves which one is aimed at
                return !(work instanceof HandRunes);
            }
            if (box != null) {
                Vec3 cam = context.camera().getPosition();
                AABB world = new AABB(BrewParts.toWorld(box.minX, box.minY, box.minZ, be.getBlockPos(), facing),
                    BrewParts.toWorld(box.maxX, box.maxY, box.maxZ, be.getBlockPos(), facing));
                LevelRenderer.renderLineBox(context.matrixStack(), context.consumers().getBuffer(RenderType.lines()),
                    world.move(-cam.x, -cam.y, -cam.z), 1f, 1f, 1f, 0.55f);
            }
            return false;
        });
    }

    /** The station under the crosshair. */
    @Nullable
    public static StationBlockEntity aimed(Minecraft mc) {
        return mc.level != null && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
            && mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof AlchemyStationBlock
            && mc.level.getBlockEntity(hit.getBlockPos()) instanceof StationBlockEntity be ? be : null;
    }

    /** The part of a station at work that its alchemist aims at; -1 none. */
    public static int aimedPart(StationBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        return mine(mc, be) && aimed(mc) == be && mc.hitResult instanceof BlockHitResult hit
            ? StationParts.at(be.work().kind, be.work().size, hit.getLocation(), be.getBlockPos(), be.getBlockState().getValue(HorizontalDirectionalBlock.FACING)) : -1;
    }

    /** Whether the hands of the one who looks are to be drawn at this station's tools. */
    public static boolean hands(StationBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        return mine(mc, be) && WorkHand.seen(mc) && mc.player.distanceToSqr(be.getBlockPos().getCenter()) < 4 * 4;
    }

    /** Whether this player is the one at work there. */
    public static boolean mine(Minecraft mc, @Nullable StationBlockEntity be) {
        return be != null && be.work() != null && mc.player != null && mc.player.getUUID().equals(be.worker());
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            held = null;
            return;
        }
        StationBlockEntity be = aimed(mc);
        be = be != null ? be : held;
        boolean holds = mine(mc, be) && be.work().holding();
        held = holds ? be : null;
        if (!holds) {
            released = false;
        } else if (!mc.options.keyUse.isDown() && !released) {
            released = true;
            ClientPlayNetworking.send(new BrewNet.Release(be.getBlockPos()));
        }
    }

    // ------------------------------------------------------------------------------------------------ over the block

    /**
     * Drawn after the block itself; the pose stands at the block's corner. The tag hangs beside the work, on the side the
     * right arm does not come from: {@code aside} and {@code height} in blocks.
     */
    public static void over(StationBlockEntity be, float aside, float height, float partial, PoseStack pose, MultiBufferSource buffers) {
        Minecraft mc = Minecraft.getInstance();
        HandWork work = be.work();
        if (work == null || mc.player == null || mc.options.hideGui || mc.player.distanceToSqr(be.getBlockPos().getCenter()) > 6 * 6) {
            return;
        }
        boolean mine = mine(mc, be);
        if (mine) {
            WorkHand.working(be.getBlockPos());
        }
        pose.pushPose();
        pose.translate(0.5, height, 0.5);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.translate(-aside, 0, 0.12);
        pose.scale(0.0105f, -0.0105f, 0.0105f);
        if (BrewClient.hints() && (mine || work instanceof HandDistill d && d.wantsAir())) { // the fire is anyone's to blow at
            panel(work, partial, pose, buffers);
        }
        BrewPaint.word(work.word(), work.time() + partial - work.wordAt(), pose, buffers);
        pose.popPose();
    }

    /** A tag with a sketch of what is to be done and how to press for it; the rest is seen on the block itself. */
    private static void panel(HandWork work, float partial, PoseStack pose, MultiBufferSource buffers) {
        String step = work.step(true);
        if (step == null || work instanceof HandDistill d && !d.wantsFlask() && !d.wantsAir()) {
            return;
        }
        String press = work instanceof HandGrind g && g.preparing() && g.prep.hold ? "hold" : work instanceof HandRunes u && u.showing() ? null : "click";
        BrewPaint.tag(pose, buffers, press == null ? 14 : 22);
        float beat = 0.8f * Mth.sin((work.time() + partial) * 0.35f);
        BrewPaint.icon(pose, buffers, BrewClient.picture(step), (press == null ? -10 : -19) - beat / 2, -10 - beat / 2, 20 + beat);
        if (press != null) {
            boolean down = press.equals("hold") ? (work.time() / 6 & 3) != 3 : (work.time() / 5 & 1) == 0;
            BrewPaint.icon(pose, buffers, BrewClient.picture(down ? press : "mouse"), 2, -8, 16);
        }
    }
}
