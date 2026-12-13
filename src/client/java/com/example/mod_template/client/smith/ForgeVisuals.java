package com.example.mod_template.client.smith;

import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.forge.ForgeTongsItem;
import com.example.mod_template.smith.ForgeWork;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Where forge work lies and how it looks: on the anvil (along its length, the tip toward the horn), in the hearth's
 * coals, in the quench barrel and between the jaws of the tongs. A blank is drawn as the metal of the piece it becomes,
 * rough where it is not yet beaten out; a forged blank is the whole blade in bare metal, and only the quench makes it
 * the finished piece with its grip. Everything glows with its heat.
 */
public final class ForgeVisuals {

    /** Height of the anvil's face above the block the anvil's back stands in. */
    public static final float ANVIL_TOP = 1.0f;
    /** How far toward the horn the middle of the work lies. */
    public static final float ANVIL_ALONG = 0.42f;
    /** The side of a picture on the anvil, in blocks (a weapon's diagonal is about one block). */
    public static final float ANVIL_SIZE = 0.74f;
    /** Turns a picture so its grip-to-tip diagonal (bottom left to top right) runs along +z. */
    public static final float DIAGONAL = 225f;

    private ForgeVisuals() {
    }

    /** What a stack shows as: its own picture, or for a blank the picture of what it becomes and how far it is. */
    public record Shown(ForgePixels.Picture pic, @Nullable ForgePixels.Forming forming, int done) {
    }

    @Nullable
    public static Shown shown(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        if (ForgeWork.isBlank(stack)) {
            ForgeWork.Work w = ForgeWork.read(stack);
            Item result = BuiltInRegistries.ITEM.get(w.recipe());
            ForgePixels.Forming f = ForgePixels.forming(result, w.strikes());
            return f == null ? null : new Shown(f.picture(), f, w.done());
        }
        ForgePixels.Picture pic = ForgePixels.picture(stack.getItem());
        return pic == null ? null : new Shown(pic, null, -1);
    }

    private static final net.minecraft.tags.TagKey<Item> INGOTS = net.minecraft.tags.TagKey.create(
        net.minecraft.core.registries.Registries.ITEM, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("c", "ingots"));

    /** An ingot: drawn as a bar of metal. */
    public static boolean isBar(ItemStack stack) {
        if (stack.isEmpty() || isPiece(stack)) {
            return false;
        }
        return stack.is(INGOTS) || BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().contains("ingot");
    }

    /** A weapon, a blank or armour: something that lies big; an ingot or a gem lies small. */
    public static boolean isPiece(ItemStack stack) {
        return ForgeWork.isBlank(stack) || ForgeWork.read(stack) != null
            || com.example.mod_template.smith.ForgingRecipes.CLIENT.isForged(stack.getItem());
    }

    /**
     * Draws the stack lying flat, centred on the pose's origin, its diagonal along +z, {@code size} blocks across.
     * {@code spot} is the pixel to strike, or -1.
     */
    public static void drawLying(PoseStack pose, MultiBufferSource buffers, ItemStack stack, float size, float temp,
                                 int light, float time, int spot, int doneOverride) {
        drawLying(pose, buffers, stack, size, temp, light, time, spot, null, doneOverride);
    }

    /** As {@link #drawLying(PoseStack, MultiBufferSource, ItemStack, float, float, int, float, int, int)}, with the forging game on it. */
    public static void drawLying(PoseStack pose, MultiBufferSource buffers, ItemStack stack, float size, float temp,
                                 int light, float time, int spot, @Nullable ForgePixels.Overlay game, int doneOverride) {
        if (isBar(stack)) {
            // an ingot: a solid bar of metal, not a flat picture
            pose.pushPose();
            ForgePixels.drawBar(pose, buffers, size * 0.62f, size * 0.3f, size * 0.15f,
                ForgePixels.barColour(stack.getItem()), temp, light);
            pose.popPose();
            return;
        }
        Shown shown = shown(stack);
        pose.pushPose();
        if (shown == null) {
            // not a flat picture: lay the ordinary model down
            pose.translate(0, size * 0.03f, 0);
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.mulPose(Axis.ZP.rotationDegrees(45));
            pose.scale(size, size, size);
            Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, light,
                OverlayTexture.NO_OVERLAY, pose, buffers, Minecraft.getInstance().level, 0);
            pose.popPose();
            return;
        }
        pose.mulPose(Axis.YP.rotationDegrees(DIAGONAL));
        float ps = size / shown.pic().size();
        pose.scale(ps, ps, ps);
        ForgeMetalLogic.MetalProfile profile = ForgeMetalLogic.profileFor(stack);
        float workable = profile == null || shown.forming() == null ? 0 : profile.minForgeTempC();
        int done = doneOverride >= 0 && shown.forming() != null ? doneOverride : shown.done();
        ForgePixels.Look look = ForgePixels.Look.of(light).heat(temp, workable).spot(spot, time).game(game);
        if (shown.forming() != null) {
            look.forging(done);
        }
        ForgePixels.draw(pose, buffers, shown.pic(), shown.forming(), look);
        pose.popPose();
    }

    /** A see-through picture of an item, for what the anvil will make or still needs. */
    public static void drawGhost(PoseStack pose, MultiBufferSource buffers, Item item, float size, float alpha, int tint) {
        ForgePixels.Picture pic = ForgePixels.picture(item);
        if (pic == null) {
            return;
        }
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(DIAGONAL));
        float ps = size / pic.size();
        pose.scale(ps, ps, ps);
        ForgePixels.draw(pose, buffers, pic, null, ForgePixels.Look.of(net.minecraft.client.renderer.LightTexture.FULL_BRIGHT)
            .ghost(alpha, tint));
        pose.popPose();
    }

    // ---------------------------------------------------------------- the anvil

    /** From the anvil's own space (its back block, horn along +z) to the world. */
    public static Matrix4f anvilSpace(BlockPos pos, Direction facing) {
        return new Matrix4f().translate(pos.getX() + 0.5f, pos.getY(), pos.getZ() + 0.5f)
            .rotateY((float) Math.toRadians(-facing.toYRot()));
    }

    /** From the work's pixel space (picture centre at the origin, one unit a pixel) to the world. */
    public static Matrix4f workSpace(BlockPos pos, Direction facing, ForgePixels.Picture pic) {
        float ps = ANVIL_SIZE / pic.size();
        return anvilSpace(pos, facing).translate(0, ANVIL_TOP + 0.002f, ANVIL_ALONG)
            .rotateY((float) Math.toRadians(DIAGONAL)).scale(ps);
    }

    /** Where the eye's ray meets the top of the work, in picture pixels (x, y), or null. */
    @Nullable
    public static float[] pickWork(BlockPos pos, Direction facing, ForgePixels.Picture pic, Vec3 eye, Vec3 look) {
        Matrix4f inv = workSpace(pos, facing, pic).invert();
        Vector3f a = inv.transformPosition(new Vector3f((float) eye.x, (float) eye.y, (float) eye.z));
        Vec3 end = eye.add(look.scale(6));
        Vector3f b = inv.transformPosition(new Vector3f((float) end.x, (float) end.y, (float) end.z));
        float dy = b.y - a.y;
        if (Math.abs(dy) < 1e-5f) {
            return null;
        }
        float t = (1f - a.y) / dy;
        if (t < 0 || t > 1) {
            return null;
        }
        float x = a.x + (b.x - a.x) * t;
        float z = a.z + (b.z - a.z) * t;
        return new float[] {x + pic.w() / 2f, z + pic.h() / 2f};
    }

    /** The world point of a picture pixel's top on the anvil. */
    public static Vec3 workPoint(BlockPos pos, Direction facing, ForgePixels.Picture pic, float px, float py) {
        Vector3f v = workSpace(pos, facing, pic).transformPosition(new Vector3f(px - pic.w() / 2f, 1f, py - pic.h() / 2f));
        return new Vec3(v.x, v.y, v.z);
    }

    /** The middle of the work on the anvil. */
    public static Vec3 workCentre(BlockPos pos, Direction facing) {
        Vector3f v = anvilSpace(pos, facing).transformPosition(new Vector3f(0, ANVIL_TOP + 0.03f, ANVIL_ALONG));
        return new Vec3(v.x, v.y, v.z);
    }

    // ---------------------------------------------------------------- the tongs

    /** Called with the pose in the tongs model's own 0..1 space: draw what the jaws hold. */
    public static void drawInTongs(ItemStack tongs, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!(tongs.getItem() instanceof ForgeTongsItem) || !ForgeTongsItem.hasHeldMetal(tongs)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        ItemStack held = heldOf(tongs, mc);
        if (held.isEmpty()) {
            return;
        }
        long now = mc.level.getGameTime();
        float temp = ForgeTongsItem.getHeldTemperature(tongs, now);
        boolean piece = isPiece(held);
        if (isBar(held)) {
            // an ingot is gripped flat between the jaws, its end in them and the rest of the bar out past their tips
            float s = 0.62f;
            pose.pushPose();
            pose.translate(8f / 16f, 8f / 16f - s * 0.075f, -4.4f / 16f);
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.translate(0, 0, s * 0.62f * 0.36f);
            ForgePixels.drawBar(pose, buffers, s * 0.62f, s * 0.3f, s * 0.15f, ForgePixels.barColour(held.getItem()), temp, light);
            pose.popPose();
            return;
        }
        float size = piece ? 0.95f : 0.55f;
        pose.pushPose();
        // the jaws close around x = 8, y = 8 at z = -2..-5 (model pixels); the piece stands on edge between them
        pose.translate(8f / 16f, 8f / 16f, -3.2f / 16f);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.mulPose(Axis.ZP.rotationDegrees(90));
        // its grip end in the jaws, the rest reaching out past them
        pose.translate(0, -size * 0.022f, size * (piece ? 0.5f : 0.38f));
        drawLying(pose, buffers, held, size, temp, light, (now + mc.getTimer().getGameTimeDeltaPartialTick(false)) / 20f, -1, -1);
        pose.popPose();
    }

    private static ItemStack lastTongsKey = ItemStack.EMPTY;
    private static Object lastData;
    private static ItemStack lastHeld = ItemStack.EMPTY;

    /** The tongs' piece, decoded once per change rather than every frame. */
    private static ItemStack heldOf(ItemStack tongs, Minecraft mc) {
        Object data = tongs.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (data != null && data == lastData) {
            return lastHeld;
        }
        lastData = data;
        lastTongsKey = tongs;
        lastHeld = ForgeTongsItem.getHeldMetal(tongs, mc.level.registryAccess());
        return lastHeld;
    }
}
