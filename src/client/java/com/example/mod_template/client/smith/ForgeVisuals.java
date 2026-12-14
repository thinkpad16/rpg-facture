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
        drawLying(pose, buffers, stack, size, temp, light, time, spot, game, doneOverride, -1);
    }

    /** As above, leaving out what lies before diagonal step {@code from} of the picture (behind the tongs' jaws). */
    private static void drawLying(PoseStack pose, MultiBufferSource buffers, ItemStack stack, float size, float temp,
                                  int light, float time, int spot, @Nullable ForgePixels.Overlay game, int doneOverride,
                                  int from) {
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
        ForgePixels.Look look = ForgePixels.Look.of(light).heat(temp, workable).spot(spot, time).game(game).from(from);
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

    /**
     * Tongs-model units per pixel of a held piece's picture: a piece in the jaws is the size it is in the hand (weapon
     * mods draw a 32-pixel claymore twice a 16-pixel sword, and the hand holds items at 0.85 to the tongs' 0.64).
     * It also makes the piece 1.25 model pixels thick: the gap the closed jaws of {@code forge_tongs_holding} leave.
     */
    private static final float TONGS_PIXEL = 1.25f / 16f;
    /** The longest a piece in the jaws is drawn, in tongs-model units (a glaive or polearm stays in view). */
    private static final float TONGS_LONGEST = 2.6f;
    /** Where the gripped end of a piece sits: deep in the jaws (they run z = -5..0 model pixels, open end at -5). */
    private static final float TONGS_SEAT_Z = -0.8f / 16f;
    /** Where an upright blade crosses the jaws: between their mouth and their root. */
    private static final float TONGS_ACROSS_Z = -3.0f / 16f;
    /** How far up a blade, from its grip end, the jaws take it: just above the hilt. */
    private static final float TONGS_HOLD_AT = 0.3f;

    /**
     * Called with the pose in the tongs model's own 0..1 space: draw what the jaws hold, as a smith holds it. The jaws
     * close from the sides, so a blade or a plate stands on edge between them, its tang (or a bar's end) deep in the
     * jaws and the rest running straight on out of them, along the line of the tongs.
     */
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
        pose.pushPose();
        pose.translate(8f / 16f, 8f / 16f, TONGS_SEAT_Z);
        // local +z runs out of the jaws; the piece's flat faces turned to the jaws
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.mulPose(Axis.ZP.rotationDegrees(90));
        if (isBar(held)) {
            // a bar: its end in the jaws, its broad faces against them, the rest of it straight out
            float len = 0.56f;
            float wid = 0.24f;
            float thick = 1.4f / 16f;
            pose.translate(0, -thick / 2, len / 2);
            ForgePixels.drawBar(pose, buffers, len, wid, thick, ForgePixels.barColour(held.getItem()), temp, light);
            pose.popPose();
            return;
        }
        Shown shown = shown(held);
        float time = (now + mc.getTimer().getGameTimeDeltaPartialTick(false)) / 20f;
        if (shown == null) {
            // a model with no flat picture (a rough blank for a modelled hammer or shield): upright across the jaws
            // like a blade
            pose.mulPose(Axis.ZP.rotationDegrees(-90));
            pose.translate(0, 0, TONGS_SEAT_Z - TONGS_ACROSS_Z);
            // (its own model lies across the tongs: turned about their line, it stands up)
            pose.mulPose(Axis.ZP.rotationDegrees(90));
            pose.translate(0, -0.03f, 0);
            drawLying(pose, buffers, held, 1.0f, temp, light, time, -1, -1);
            pose.popPose();
            return;
        }
        float size = Math.min(TONGS_LONGEST, shown.pic().size() * TONGS_PIXEL);
        // a blade stands upright across the jaws, gripped just above its hilt: the grip hangs below them, the blade
        // rises above (a glaive blank, its shaft still to come, by the foot of its head)
        int[] span = gripSpan(shown);
        float grip = span[0] + TONGS_HOLD_AT * (span[1] - span[0]);
        float px = size / shown.pic().size();
        // (local +z runs out of the jaws, so this goes deeper toward their mouth)
        pose.translate(0, 0, TONGS_SEAT_Z - TONGS_ACROSS_Z);
        pose.mulPose(Axis.YP.rotationDegrees(90));
        pose.translate(0, -px / 2, size * gripReach(shown.pic(), grip));
        // a bit left behind the jaws (a glaive blank's butt spike) is not drawn on the tongs
        drawLying(pose, buffers, held, size, temp, light, time, -1, null, -1, Math.max(-1, span[0] - 1));
        pose.popPose();
    }

    /**
     * How far, as a share of the picture's size, its centre lies ahead of the handle end along the diagonal the piece
     * is laid on (items are drawn handle bottom-left, tip top-right), its gripped end.
     */
    /** The first and last diagonal steps of the piece's main part (see the body), for where the jaws take it. */
    private static int[] gripSpan(Shown shown) {
        ForgePixels.Picture pic = shown.pic();
        // a blank shows only its metal (a glaive's wooden shaft is fitted after the quench): grip what is drawn
        int[] band = shown.forming() != null && shown.done() >= 0 ? shown.forming().band : null;
        int w = pic.w();
        int h = pic.h();
        // which steps along the diagonal have drawn pixels; the jaws take the start of the longest unbroken run, so a
        // glaive blank's little butt spike (its shaft still to come) does not hold the head out on nothing
        boolean[] filled = new boolean[w + h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (band != null ? band[y * w + x] >= 0 : pic.solid(x, y)) {
                    filled[x + (h - 1 - y)] = true;
                }
            }
        }
        int least = -1;
        int most = -1;
        int best = 0;
        for (int i = 0; i < filled.length; ) {
            if (!filled[i]) {
                i++;
                continue;
            }
            int start = i;
            // a short break (a sword's grip still to be wrapped) does not split the piece; only a long empty shaft does
            int gap = Math.max(4, pic.size() / 4);
            while (i < filled.length) {
                int j = i;
                while (j < filled.length && !filled[j]) {
                    j++;
                }
                if (j >= filled.length || j - i > gap) {
                    break;
                }
                while (j < filled.length && filled[j]) {
                    j++;
                }
                i = j;
            }
            if (i - start > best) {
                best = i - start;
                least = start;
                most = i - 1;
            }
        }
        return least < 0 ? new int[] {0, w + h - 2} : new int[] {least, most};
    }

    private static float gripReach(ForgePixels.Picture pic, float least) {
        int w = pic.w();
        int h = pic.h();
        float centre = (w - 1) / 2f + (h - 1) / 2f;
        // along the diagonal, one step of x + (h - y) is 1/sqrt(2) of a pixel
        float reach = (centre - least) * 0.70710677f;
        return reach / pic.size();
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
