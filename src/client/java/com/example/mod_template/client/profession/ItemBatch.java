package com.example.mod_template.client.profession;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Draws many GUI item icons with a few draw calls. {@link GuiGraphics#renderItem} flushes and switches the
 * lighting for every single item; here items are queued with their pose and drawn together, grouped by tint and
 * by flat/3D lighting. The result is pixel-identical: items sit at z+150 like vanilla, so the depth test keeps
 * them above the z0 fills drawn around them in either order. Drain before a scissor change.
 */
final class ItemBatch {

    private record Entry(ItemStack stack, Matrix4f pose, Matrix3f normal, @Nullable float[] tint, BakedModel model,
                         boolean flat) {
    }

    private static final List<Entry> QUEUE = new ArrayList<>();
    private static final Comparator<Entry> ORDER = Comparator
        .comparing((Entry e) -> e.tint == null ? "" : Arrays.toString(e.tint))
        .thenComparing(e -> e.flat);
    private static boolean active;

    private ItemBatch() {
    }

    /** Starts queueing items; {@link #drain} draws them. */
    static void begin() {
        active = true;
    }

    static boolean active() {
        return active;
    }

    /** Queues an item centred on the current pose origin (what {@code renderItem(stack, -8, -8)} would draw). */
    static void queue(GuiGraphics g, ItemStack stack, @Nullable float[] tint) {
        if (stack.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0);
        PoseStack.Pose last = g.pose().last();
        QUEUE.add(new Entry(stack, new Matrix4f(last.pose()), new Matrix3f(last.normal()), tint, model,
            !model.usesBlockLight()));
    }

    /** Queues like {@code g.renderItem(stack, x, y)}. */
    static void queue(GuiGraphics g, ItemStack stack, int x, int y) {
        if (!active) {
            g.renderItem(stack, x, y);
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x + 8, y + 8, 0f);
        queue(g, stack, null);
        g.pose().popPose();
    }

    /** Draws everything queued and stops queueing. */
    static void drain(GuiGraphics g) {
        active = false;
        if (QUEUE.isEmpty()) {
            return;
        }
        g.flush();
        QUEUE.sort(ORDER);
        ItemRenderer renderer = Minecraft.getInstance().getItemRenderer();
        Entry group = null;
        for (Entry e : QUEUE) {
            if (group == null || ORDER.compare(group, e) != 0) {
                if (group != null) {
                    finish(g, group);
                }
                group = e;
                if (e.tint != null) {
                    RenderSystem.setShaderColor(e.tint[0], e.tint[1], e.tint[2], 1f);
                }
                if (e.flat) {
                    Lighting.setupForFlatItems();
                }
            }
            PoseStack pose = g.pose();
            pose.pushPose();
            pose.last().pose().set(e.pose);
            pose.last().normal().set(e.normal);
            pose.translate(0f, 0f, 150f);
            pose.scale(16f, -16f, 16f);
            renderer.render(e.stack, ItemDisplayContext.GUI, false, pose, g.bufferSource(), 15728880,
                OverlayTexture.NO_OVERLAY, e.model);
            pose.popPose();
        }
        finish(g, group);
        QUEUE.clear();
    }

    private static void finish(GuiGraphics g, Entry group) {
        g.flush();
        if (group.flat) {
            Lighting.setupFor3DItems();
        }
        if (group.tint != null) {
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
    }
}
