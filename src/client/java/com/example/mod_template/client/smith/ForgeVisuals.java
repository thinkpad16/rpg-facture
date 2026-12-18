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

    /**
     * What a stack shows as: its own picture, or for a blank the picture of what it becomes and how far it is; for a
     * bare blade also its fitting pixels and how many of them show.
     */
    public record Shown(ForgePixels.Picture pic, @Nullable ForgePixels.Forming forming, int done,
                        @Nullable ForgePixels.Fitting fit, int[] revealed) {
        Shown(ForgePixels.Picture pic, @Nullable ForgePixels.Forming forming, int done) {
            this(pic, forming, done, null, new int[2]);
        }
    }

    @Nullable
    public static Shown shown(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        if (ForgeWork.isBlank(stack)) {
            ForgeWork.Work w = ForgeWork.read(stack);
            Item result = BuiltInRegistries.ITEM.get(w.recipe());
            if (ForgeWork.isFinishing(stack)) {
                ForgePixels.Picture full = ForgePixels.picture(result);
                return full == null ? null : new Shown(full, null, -1);
            }
            ForgePixels.Forming f = ForgePixels.forming(result, w.strikes());
            if (f != null && ForgeWork.isBare(stack)) {
                int[] units = ForgeWork.fittedUnits(stack, com.example.mod_template.smith.ForgingRecipes.CLIENT);
                com.example.mod_template.smith.ForgingRecipe r = ForgeWork.recipeOf(w, com.example.mod_template.smith.ForgingRecipes.CLIENT);
                ForgePixels.Fitting fit = ForgePixels.fitting(result, units[1] > 0, units[3] > 0,
                    r != null && "armor".equals(r.kind()));
                if (fit != null) {
                    return new Shown(f.picture(), f, -1, fit, fit.revealed(units));
                }
            }
            return f == null ? null : new Shown(f.picture(), f, w.done());
        }
        ForgePixels.Picture pic = ForgePixels.picture(stack.getItem());
        return pic == null ? null : new Shown(pic, null, -1);
    }

    private static final net.minecraft.tags.TagKey<Item> INGOTS = net.minecraft.tags.TagKey.create(
        net.minecraft.core.registries.Registries.ITEM, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("c", "ingots"));

    private static final java.util.Map<Item, Boolean> DIAGONAL_ITEMS = new java.util.HashMap<>();

    /** An ingot: drawn as a bar of metal. */
    public static boolean isBar(ItemStack stack) {
        if (stack.isEmpty() || isPiece(stack)
            || stack.has(net.minecraft.core.component.DataComponents.FOOD)
            || stack.getItem() instanceof net.minecraft.world.item.BlockItem) {
            return false;
        }
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return stack.is(INGOTS) || path.endsWith("_ingot") || path.startsWith("ingot_") || path.contains("ingot");
    }

    /** A weapon, a blank, armour or a shield: something that lies big along the anvil; an ingot or gem lies small. */
    public static boolean isPiece(ItemStack stack) {
        return ForgeWork.isBlank(stack) || ForgeWork.read(stack) != null
            || com.example.mod_template.smith.ForgingRecipes.CLIENT.isForged(stack.getItem());
    }

    /** Any equipment piece (including vanilla upgrade bases like netherite swords, shields or the mace). */
    public static boolean isGear(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        return isPiece(stack)
            || item instanceof net.minecraft.world.item.ArmorItem
            || item instanceof net.minecraft.world.item.TieredItem
            || item instanceof net.minecraft.world.item.ShieldItem
            || item instanceof net.minecraft.world.item.ProjectileWeaponItem
            || item == net.minecraft.world.item.Items.MACE;
    }

    /** Whether {@code item}'s sprite runs along its diagonal (sticks, bones, rods, tools) rather than upright. */
    public static boolean isDiagonalItem(Item item) {
        Boolean cached = DIAGONAL_ITEMS.get(item);
        if (cached != null) {
            return cached;
        }
        ForgePixels.Picture pic = ForgePixels.picture(item);
        boolean diag = false;
        if (pic != null) {
            boolean[] solid = new boolean[pic.w() * pic.h()];
            for (int y = 0; y < pic.h(); y++) {
                for (int x = 0; x < pic.w(); x++) {
                    solid[y * pic.w() + x] = pic.solid(x, y);
                }
            }
            diag = isDiagonal(pic, solid);
        }
        DIAGONAL_ITEMS.put(item, diag);
        return diag;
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
        drawLying(pose, buffers, stack, size, temp, light, time, spot, game, doneOverride, null);
    }

    /** As above, drawing only the picture's pixels marked in {@code only} (null: all). */
    private static void drawLying(PoseStack pose, MultiBufferSource buffers, ItemStack stack, float size, float temp,
                                  int light, float time, int spot, @Nullable ForgePixels.Overlay game, int doneOverride,
                                  @Nullable boolean[] only) {
        drawLying(pose, buffers, stack, size, temp, light, time, spot, game, doneOverride, only, null, 1f);
    }

    /**
     * As above; for a bare blade whose fittings from {@code fitFrom} on (pixels shown, per group) are just going on,
     * {@code fitProgress} 0..1 of the way.
     */
    public static void drawLying(PoseStack pose, MultiBufferSource buffers, ItemStack stack, float size, float temp,
                                 int light, float time, int spot, @Nullable ForgePixels.Overlay game, int doneOverride,
                                 @Nullable boolean[] only, @Nullable int[] fitFrom, float fitProgress) {
        ForgeShapes.Kind shape = ForgeShapes.kindOf(stack);
        if (shape != ForgeShapes.Kind.NONE) {
            // ingots, raw ores, crystals, gems, scrap, nuggets and chain: solid 3D shapes, not flat pictures
            pose.pushPose();
            ForgeShapes.draw(pose, buffers, stack, shape, size, temp, light, 1f, 0xFFFFFF);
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
            Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED,
                ForgePixels.heatLight(light, temp), OverlayTexture.NO_OVERLAY, pose, buffers, Minecraft.getInstance().level, 0);
            pose.popPose();
            return;
        }
        pose.mulPose(Axis.YP.rotationDegrees(DIAGONAL));
        float ps = size / shown.pic().size();
        pose.scale(ps, ps, ps);
        ForgeMetalLogic.MetalProfile profile = ForgeMetalLogic.profileFor(stack);
        float workable = profile == null || shown.forming() == null ? 0 : profile.minForgeTempC();
        int done = doneOverride >= 0 && shown.forming() != null ? doneOverride : shown.done();
        ForgePixels.Look look = ForgePixels.Look.of(light).heat(temp, workable).spot(spot, time).game(game).only(only)
            .metal(metalColour(stack)).scorch(ForgeWork.scorch(stack));
        if (shown.fit() != null) {
            look.bare(shown.fit(), shown.revealed());
            if (fitFrom != null && fitProgress < 1f) {
                look.fitting(fitFrom, fitProgress);
            }
        } else if (shown.forming() != null) {
            look.forging(done);
        }
        ForgePixels.draw(pose, buffers, shown.pic(), shown.forming(), look);
        pose.popPose();
    }

    /**
     * Draws a pixel-exact wet/glossy oil sheen strictly over the opaque sprite pixels of {@code stack} (zero spillover
     * into empty air around the blade or armor silhouette!), mapping each pixel's heel-to-tip position onto
     * {@code zoneFill[0..zones-1]}. Returns {@code {minZ, maxZ, clothX}} in anvil-local block units (centered around 0)
     * so the gliding cloth tracks the exact pixel centerline of the item.
     */
    public static float[] drawOilSheen(PoseStack pose, MultiBufferSource buffers, ItemStack stack, float size,
                                       float[] zoneFill, float cursor, float time, int light) {
        Shown shown = shown(stack);
        if (shown == null || zoneFill.length == 0) {
            return new float[] {-0.40f, 0.40f, 0f};
        }
        ForgePixels.Picture pic = shown.pic();
        int w = pic.w();
        int h = pic.h();
        float ps = size / pic.size();
        float ox = -w / 2f;
        float oz = -h / 2f;
        float rad = DIAGONAL * (float) (Math.PI / 180.0);
        float cos = net.minecraft.util.Mth.cos(rad);
        float sin = net.minecraft.util.Mth.sin(rad);

        // Pass 1: find exact heel-to-tip lengthwise span of solid pixels along anvil +Z
        float minZ = Float.POSITIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!pic.solid(x, y)) {
                    continue;
                }
                float lx = ox + x + 0.5f;
                float lz = oz + y + 0.5f;
                float zRot = -lx * sin + lz * cos;
                if (zRot < minZ) {
                    minZ = zRot;
                }
                if (zRot > maxZ) {
                    maxZ = zRot;
                }
            }
        }
        if (minZ >= maxZ) {
            return new float[] {-0.40f, 0.40f, 0f};
        }

        // Compute pixel-exact lateral centerline X near the current rag cursor
        float targetZ = net.minecraft.util.Mth.lerp(cursor, minZ, maxZ);
        float bandHalf = Math.max(1.5f, (maxZ - minZ) * 0.12f);
        float sumX = 0f;
        int cntX = 0;

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(DIAGONAL));
        pose.scale(ps, ps, ps);
        var vc = buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityTranslucent(ForgePixels.WHITE));
        PoseStack.Pose p = pose.last();
        int zones = zoneFill.length;
        float span = maxZ - minZ;

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!pic.solid(x, y)) {
                    continue;
                }
                float lx = ox + x + 0.5f;
                float lz = oz + y + 0.5f;
                float xRot = lx * cos + lz * sin;
                float zRot = -lx * sin + lz * cos;
                if (Math.abs(zRot - targetZ) <= bandHalf) {
                    sumX += xRot;
                    cntX++;
                }

                float u = net.minecraft.util.Mth.clamp((zRot - minZ) / span, 0f, 0.9999f);
                int zi = Math.min(zones - 1, (int) (u * zones));
                float fill = zoneFill[zi];
                if (fill <= 0.02f) {
                    continue;
                }
                boolean done = fill >= 0.99f;
                // Progressive pixel-by-pixel coating inside the active zone + diagonal golden specular wave when done
                float localU = u * zones - zi;
                float distFromCenter = Math.abs(localU - 0.5f) * 2.0f;
                if (!done && distFromCenter > fill * 1.15f + 0.15f) {
                    continue;
                }
                float gleam = done ? Math.max(0f, net.minecraft.util.Mth.sin(time * 4.6f - u * 8.0f)) : 0f;
                float r = done ? net.minecraft.util.Mth.lerp(gleam, 0.96f, 1.0f) : 0.42f;
                float g = done ? net.minecraft.util.Mth.lerp(gleam, 0.78f, 0.96f) : 0.80f;
                float b = done ? net.minecraft.util.Mth.lerp(gleam, 0.24f, 0.68f) : 0.94f;
                float a = done ? (0.44f + 0.30f * gleam) : (0.24f + 0.30f * fill);
                int pxLight = (done || gleam > 0.3f) ? net.minecraft.client.renderer.LightTexture.FULL_BRIGHT : light;

                float x0 = ox + x;
                float x1 = x0 + 1.0f;
                float z0 = oz + y;
                float z1 = z0 + 1.0f;
                float topY = 1.045f;
                vc.addVertex(p, x0, topY, z0).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(pxLight).setNormal(p, 0, 1, 0);
                vc.addVertex(p, x0, topY, z1).setColor(r, g, b, a).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(pxLight).setNormal(p, 0, 1, 0);
                vc.addVertex(p, x1, topY, z1).setColor(r, g, b, a).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(pxLight).setNormal(p, 0, 1, 0);
                vc.addVertex(p, x1, topY, z0).setColor(r, g, b, a).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(pxLight).setNormal(p, 0, 1, 0);
            }
        }
        pose.popPose();

        float clothX = cntX > 0 ? (sumX / cntX) * ps : 0f;
        return new float[] {minZ * ps, maxZ * ps, clothX};
    }

    /**
     * Draws a blank as an item (in a slot, the hand, on the ground) in place of its plain icon: the picture of its piece
     * standing up as an item does, as it looks on the anvil, glowing with its heat. False when it has no flat picture.
     */
    public static boolean drawBlankItem(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose,
                                        MultiBufferSource buffers, int light,
                                        net.minecraft.client.resources.model.BakedModel model) {
        if (!ForgeWork.isBlank(stack)) {
            return false;
        }
        Shown shown = shown(stack);
        Minecraft mc = Minecraft.getInstance();
        if (shown == null || mc.level == null) {
            return false;
        }
        long now = mc.level.getGameTime();
        float temp = ForgeMetalLogic.readStackTemperature(stack, now);
        pose.pushPose();
        model.getTransforms().getTransform(context).apply(leftHand, pose);
        // the item's own 0..1 box, its face toward +z: the picture's rows run down, its one pixel of depth toward us
        pose.mulPose(Axis.XP.rotationDegrees(90));
        float ps = 1f / shown.pic().size();
        pose.scale(ps, ps, ps);
        pose.translate(0, -0.5f, 0);
        ForgeMetalLogic.MetalProfile profile = ForgeMetalLogic.profileFor(stack);
        float workable = profile == null || shown.forming() == null ? 0 : profile.minForgeTempC();
        ForgePixels.Look look = ForgePixels.Look.of(light).heat(temp, workable).spot(-1, now / 20f).metal(metalColour(stack))
            .scorch(ForgeWork.scorch(stack)).gui(context == ItemDisplayContext.GUI);
        if (shown.fit() != null) {
            look.bare(shown.fit(), shown.revealed());
        } else if (shown.forming() != null) {
            look.forging(shown.done());
        }
        ForgePixels.draw(pose, buffers, shown.pic(), shown.forming(), look);
        pose.popPose();
        return true;
    }

    /** The colour of the metal a blank is forged of (its ingot's), or -1 when it is no blank. */
    private static int metalColour(ItemStack stack) {
        ForgeWork.Work w = ForgeWork.isBlank(stack) ? ForgeWork.read(stack) : null;
        return w == null ? -1 : ForgePixels.barColour(w.metal());
    }

    /** A see-through 3D shape or pixel picture of an item, for what the anvil will make or still needs. */
    public static void drawGhost(PoseStack pose, MultiBufferSource buffers, Item item, float size, float alpha, int tint) {
        ItemStack sample = new ItemStack(item);
        ForgeShapes.Kind shape = ForgeShapes.kindOf(sample);
        if (shape != ForgeShapes.Kind.NONE) {
            pose.pushPose();
            ForgeShapes.draw(pose, buffers, sample, shape, size, ForgeMetalLogic.AMBIENT_TEMP_C,
                net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, alpha, tint);
            pose.popPose();
            return;
        }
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

    /**
     * Draws one raw material or fitting flush on {@code y = 0} (solid when {@code alpha >= 1}, tinted ghost otherwise).
     * Bars, ores, crystals, gems, scrap, nuggets and chain use sculpted 3D meshes; other flat items extrude as crisp
     * voxel slabs (tablets thicker, upright icons facing the smith at {@code -X}); 3D block models stand flat.
     */
    public static void drawMaterial(PoseStack pose, MultiBufferSource buffers, ItemStack stack, float size,
                                    float temp, int light, float alpha, int tint) {
        ForgeShapes.Kind shape = ForgeShapes.kindOf(stack);
        if (shape != ForgeShapes.Kind.NONE) {
            pose.pushPose();
            ForgeShapes.draw(pose, buffers, stack, shape, size, temp, light, alpha, tint);
            pose.popPose();
            return;
        }
        boolean ghost = alpha < 0.999f;
        Item item = stack.getItem();
        ForgePixels.Picture pic = ForgePixels.picture(item);
        if (pic == null) {
            if (ghost) {
                return;
            }
            pose.pushPose();
            // In FIXED context block models are 0.5-scaled centred on the origin, so +0.25*size seats them on y = 0.
            pose.translate(0, size * 0.25f, 0);
            pose.scale(size, size, size);
            Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED,
                ForgePixels.heatLight(light, temp), OverlayTexture.NO_OVERLAY, pose, buffers, Minecraft.getInstance().level, 0);
            pose.popPose();
            return;
        }
        float yScale = slabThicknessScale(item);
        float ps = size / pic.size();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(isDiagonalItem(item) ? DIAGONAL : -90f));
        pose.scale(ps, ps * yScale, ps);
        ForgePixels.Look look = ForgePixels.Look.of(ghost ? net.minecraft.client.renderer.LightTexture.FULL_BRIGHT : light);
        if (ghost) {
            look.ghost(alpha, tint);
        } else {
            look.heat(temp, 0f);
        }
        ForgePixels.draw(pose, buffers, pic, null, look);
        pose.popPose();
    }

    /** Height (in blocks) of one flat-extruded material layer at {@code size}. */
    public static float materialLayerHeight(Item item, float size) {
        ForgePixels.Picture pic = ForgePixels.picture(item);
        if (pic == null) {
            return size * 0.5f;
        }
        return (size / pic.size()) * slabThicknessScale(item);
    }

    private static float slabThicknessScale(Item item) {
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        if (path.contains("smithing_template") || path.equals("epic_armor_upgrade")) {
            return 2.0f; // carved smithing tablets read as solid stone/metal plates
        }
        return 1.35f;
    }

    // ---------------------------------------------------------------- the anvil

    /** From the anvil's own space (its back block, horn along +z) to the world. */
    public static Matrix4f anvilSpace(BlockPos pos, Direction facing) {
        return new Matrix4f().translate(pos.getX() + 0.5f, pos.getY(), pos.getZ() + 0.5f)
            .rotateY((float) Math.toRadians(-facing.toYRot()));
    }

    /** From the work's pixel space (picture centre at the origin, one unit a pixel) to the world. */
    public static Matrix4f workSpace(BlockPos pos, Direction facing, ForgePixels.Picture pic) {
        return workSpace(pos, facing, pic, false);
    }

    /** As {@link #workSpace(BlockPos, Direction, ForgePixels.Picture)}, mirroring across the blade axis when flipped. */
    public static Matrix4f workSpace(BlockPos pos, Direction facing, ForgePixels.Picture pic, boolean flipped) {
        float ps = ANVIL_SIZE / pic.size();
        Matrix4f m = anvilSpace(pos, facing).translate(0, ANVIL_TOP + 0.002f, ANVIL_ALONG);
        if (flipped) {
            m.scale(-1f, 1f, 1f);
        }
        return m.rotateY((float) Math.toRadians(DIAGONAL)).scale(ps);
    }

    /** Where the eye's ray meets the top of the work, in picture pixels (x, y), or null. */
    @Nullable
    public static float[] pickWork(BlockPos pos, Direction facing, ForgePixels.Picture pic, Vec3 eye, Vec3 look) {
        return pickWork(pos, facing, pic, eye, look, false);
    }

    /** As {@link #pickWork(BlockPos, Direction, ForgePixels.Picture, Vec3, Vec3)}, accounting for a flipped blank. */
    @Nullable
    public static float[] pickWork(BlockPos pos, Direction facing, ForgePixels.Picture pic, Vec3 eye, Vec3 look, boolean flipped) {
        Matrix4f inv = workSpace(pos, facing, pic, flipped).invert();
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
        return workPoint(pos, facing, pic, px, py, false);
    }

    /** As {@link #workPoint(BlockPos, Direction, ForgePixels.Picture, float, float)}, accounting for a flipped blank. */
    public static Vec3 workPoint(BlockPos pos, Direction facing, ForgePixels.Picture pic, float px, float py, boolean flipped) {
        Vector3f v = workSpace(pos, facing, pic, flipped).transformPosition(new Vector3f(px - pic.w() / 2f, 1f, py - pic.h() / 2f));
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
    /** How closely a piece's pixels must follow the picture's diagonal for it to be held as a blade (a correlation). */
    private static final double TONGS_DIAGONAL_FIT = 0.3;
    /** The turn, in the plane between the jaws, that stands a plate's picture upright (a blade's diagonal is 90). */
    private static final float TONGS_PLATE_TURN = 45f;
    /** Tongs-model units per pixel of a plate's picture: a 16-pixel breastplate is 12 model pixels across. */
    private static final float TONGS_PLATE_PIXEL = 0.75f / 16f;

    /** Whether the tongs are currently gripping hot metal ({@code >= 380°C}) so the jaw tips glow with radiant heat. */
    public static boolean isTongsHot(ItemStack tongs, @Nullable net.minecraft.world.level.Level level) {
        if (!(tongs.getItem() instanceof ForgeTongsItem) || !ForgeTongsItem.hasHeldMetal(tongs)) {
            return false;
        }
        net.minecraft.world.level.Level world = level != null ? level : Minecraft.getInstance().level;
        long now = world != null ? world.getGameTime() : 0L;
        return ForgeTongsItem.getHeldTemperature(tongs, now) >= 380.0f;
    }

    /**
     * Whether the tongs should show their tightly closed jaws ({@code forge_tongs_holding}, 1.25 px gap) rather than
     * the wider jaws ({@code forge_tongs}, 4.4 px gap): closed for thin blades/plates, nuggets and chain; wider when
     * empty or gripping chunky 3D ingots, raw ores, crystals, scrap or gems.
     */
    public static boolean usesClosedTongs(ItemStack tongs, @Nullable net.minecraft.world.level.Level level) {
        if (!(tongs.getItem() instanceof ForgeTongsItem) || !ForgeTongsItem.hasHeldMetal(tongs)) {
            return false;
        }
        net.minecraft.world.level.Level world = level != null ? level : Minecraft.getInstance().level;
        if (world == null) {
            return true;
        }
        ItemStack held = heldOf(tongs, world);
        if (held.isEmpty()) {
            return false;
        }
        ForgeShapes.Kind kind = ForgeShapes.kindOf(held);
        return kind == ForgeShapes.Kind.NONE || kind == ForgeShapes.Kind.NUGGET || kind == ForgeShapes.Kind.CHAIN;
    }

    /**
     * Called with the pose in the tongs model's own 0..1 space: draw what the jaws hold, as a smith holds it. Thin
     * blades and plates stand on edge between the closed jaws; chunky 3D ingots, raw ores and crystals sit upright
     * ({@code +Y} up) between the wider jaws so their sculpted tops and silhouettes stay clearly visible.
     */
    public static void drawInTongs(ItemStack tongs, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!(tongs.getItem() instanceof ForgeTongsItem) || !ForgeTongsItem.hasHeldMetal(tongs)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        ItemStack held = heldOf(tongs, mc.level);
        if (held.isEmpty()) {
            return;
        }
        long now = mc.level.getGameTime();
        float temp = ForgeTongsItem.getHeldTemperature(tongs, now);
        pose.pushPose();
        pose.translate(8f / 16f, 8f / 16f, TONGS_SEAT_Z);
        // local +z runs out of the jaws; start with +y turned to the jaws for blades/plates
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.mulPose(Axis.ZP.rotationDegrees(90));
        if (isBar(held)) {
            // Keep the bar upright (+y up) so its sculpted crown/inlays face the player, gripped across its width by
            // the wider open jaws (x = 5.8..10.2, gap 4.4 px, z = -5..0) with the front half projecting past the tips.
            pose.mulPose(Axis.ZP.rotationDegrees(-90));
            float wRatio = ForgeShapes.barWidthRatio(held.getItem());
            float wid = (4.55f / 16f) / wRatio;
            float len = net.minecraft.util.Mth.clamp(0.55f / (float) Math.sqrt(wRatio), 0.50f, 0.56f);
            float hgt = 0.145f;
            pose.translate(0, -0.85f / 16f, TONGS_SEAT_Z - (-4.7f / 16f));
            ForgeShapes.drawBar(pose, buffers, held.getItem(), len, wid, hgt, temp, light, 1f, 0xFFFFFF);
            pose.popPose();
            return;
        }
        ForgeShapes.Kind heldShape = ForgeShapes.kindOf(held);
        if (heldShape != ForgeShapes.Kind.NONE) {
            if (heldShape == ForgeShapes.Kind.CHAIN) {
                // Keep RZ(90) so the chain rings stand on edge between the closed 1.25 px jaws and project past the tips.
                float sz = 0.90f;
                pose.translate(0, -0.02f, TONGS_SEAT_Z - (-6.6f / 16f));
                ForgeShapes.draw(pose, buffers, held, heldShape, sz, temp, light, 1f, 0xFFFFFF);
                pose.popPose();
                return;
            }
            // Raw ores, crystals, scrap, gems and nuggets sit upright (+y up) cleanly between the jaws.
            pose.mulPose(Axis.ZP.rotationDegrees(-90));
            float sz = switch (heldShape) {
                case CRYSTAL -> 0.86f;
                case GEM -> 0.76f;
                case RAW_ORE, SCRAP -> 0.70f;
                case NUGGET -> 0.58f;
                default -> 0.66f;
            };
            float dy = switch (heldShape) {
                case NUGGET -> 0.25f / 16f;
                case CRYSTAL -> -0.70f / 16f;
                case RAW_ORE -> -0.30f / 16f;
                case SCRAP -> -0.35f / 16f;
                default -> -0.55f / 16f;
            };
            float targetZ = switch (heldShape) {
                case NUGGET -> -5.4f / 16f;
                case RAW_ORE, SCRAP -> -4.5f / 16f;
                case CRYSTAL -> -4.2f / 16f;
                case GEM -> -3.8f / 16f;
                default -> -4.0f / 16f;
            };
            pose.translate(0, dy, TONGS_SEAT_Z - targetZ);
            ForgeShapes.draw(pose, buffers, held, heldShape, sz, temp, light, 1f, 0xFFFFFF);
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
        // the one piece of metal the jaws hold: a bit that is not joined to it (a blank's pommel, its grip still to
        // be fitted) would not hang in the air, so it is not drawn
        boolean[] drawn = largestPiece(shown.pic(), drawnPixels(shown));
        if (!isDiagonal(shown.pic(), drawn)) {
            // a plate (armour, a gauntlet) is no blade: it stands upright in its own shape, its face to the side, taken
            // by its lower edge where it balances
            ForgePixels.Picture pic = shown.pic();
            // armour is worn, never held, so it has no size in the hand: a plate is drawn as big as the tongs are long
            // at most, so it does not hide the holder's view
            size = Math.min(size, pic.size() * TONGS_PLATE_PIXEL);
            float px = size / pic.size();
            int[] g = plateGrip(pic, drawn);
            pose.translate(0, 0, TONGS_SEAT_Z - TONGS_ACROSS_Z);
            pose.mulPose(Axis.YP.rotationDegrees(TONGS_PLATE_TURN));
            Vector3f at = new Vector3f((g[0] + 0.5f - pic.w() / 2f) * px, 0, (g[1] + 0.5f - pic.h() / 2f) * px);
            Axis.YP.rotationDegrees(DIAGONAL).transform(at);
            pose.translate(-at.x, -px / 2, -at.z);
            drawLying(pose, buffers, held, size, temp, light, time, -1, null, -1, drawn);
            pose.popPose();
            return;
        }
        // a blade stands upright across the jaws, taken where its metal balances, so its weight does not tip the
        // tongs: a long sword by its blade, its hilt hanging below (a glaive blank, its shaft still to come, by its head)
        int[] span = gripSpan(shown.pic(), drawn);
        float grip = balance(shown.pic(), drawn, span);
        float px = size / shown.pic().size();
        // (local +z runs out of the jaws, so this goes deeper toward their mouth)
        pose.translate(0, 0, TONGS_SEAT_Z - TONGS_ACROSS_Z);
        pose.mulPose(Axis.YP.rotationDegrees(90));
        pose.translate(0, -px / 2, size * gripReach(shown.pic(), grip));
        drawLying(pose, buffers, held, size, temp, light, time, -1, null, -1, drawn);
        pose.popPose();
    }

    /**
     * How far, as a share of the picture's size, its centre lies ahead of the handle end along the diagonal the piece
     * is laid on (items are drawn handle bottom-left, tip top-right), its gripped end.
     */
    /** Which of the picture's pixels are drawn: a blank shows only its metal (wood is fitted after the quench). */
    private static boolean[] drawnPixels(Shown shown) {
        ForgePixels.Picture pic = shown.pic();
        int[] band = shown.forming() != null && shown.done() >= 0 ? shown.forming().band : null;
        boolean[] out = new boolean[pic.w() * pic.h()];
        for (int y = 0; y < pic.h(); y++) {
            for (int x = 0; x < pic.w(); x++) {
                out[y * pic.w() + x] = band != null ? band[y * pic.w() + x] >= 0 : pic.solid(x, y);
            }
        }
        return out;
    }

    /** The largest group of pixels joined to one another (corners count), all others cleared. */
    private static boolean[] largestPiece(ForgePixels.Picture pic, boolean[] drawn) {
        int w = pic.w();
        int h = pic.h();
        int[] group = new int[w * h];
        int[] stack = new int[w * h];
        int bestGroup = 0;
        int bestSize = 0;
        int next = 0;
        for (int start = 0; start < w * h; start++) {
            if (!drawn[start] || group[start] != 0) {
                continue;
            }
            next++;
            int size = 0;
            int top = 0;
            stack[top++] = start;
            group[start] = next;
            while (top > 0) {
                int i = stack[--top];
                size++;
                int x = i % w;
                int y = i / w;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = x + dx;
                        int ny = y + dy;
                        if (nx < 0 || ny < 0 || nx >= w || ny >= h) {
                            continue;
                        }
                        int j = ny * w + nx;
                        if (drawn[j] && group[j] == 0) {
                            group[j] = next;
                            stack[top++] = j;
                        }
                    }
                }
            }
            if (size > bestSize) {
                bestSize = size;
                bestGroup = next;
            }
        }
        boolean[] out = new boolean[w * h];
        for (int i = 0; i < w * h; i++) {
            out[i] = bestGroup != 0 && group[i] == bestGroup;
        }
        return out;
    }

    /**
     * Whether the piece is drawn along the picture's diagonal, as blades, hafts and tools are (handle bottom-left, tip
     * top-right), rather than upright in its own shape, as armour is: by how closely its pixels follow that diagonal.
     */
    private static boolean isDiagonal(ForgePixels.Picture pic, boolean[] drawn) {
        int w = pic.w();
        int h = pic.h();
        double n = 0;
        double sx = 0;
        double sy = 0;
        double sxx = 0;
        double syy = 0;
        double sxy = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (drawn[y * w + x]) {
                    double up = h - 1 - y;
                    n++;
                    sx += x;
                    sy += up;
                    sxx += x * x;
                    syy += up * up;
                    sxy += x * up;
                }
            }
        }
        if (n < 4) {
            return true;
        }
        double vx = sxx / n - (sx / n) * (sx / n);
        double vy = syy / n - (sy / n) * (sy / n);
        double cxy = sxy / n - (sx / n) * (sy / n);
        return vx > 0 && vy > 0 && cxy / Math.sqrt(vx * vy) > TONGS_DIAGONAL_FIT;
    }

    /**
     * Where along the diagonal a piece's main part balances: the mean step of its drawn pixels between {@code span}'s
     * ends (its metal is all of one thickness, so that is its centre of weight).
     */
    private static float balance(ForgePixels.Picture pic, boolean[] drawn, int[] span) {
        int w = pic.w();
        int h = pic.h();
        double sum = 0;
        int n = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int d = x + (h - 1 - y);
                if (drawn[y * w + x] && d >= span[0] && d <= span[1]) {
                    sum += d;
                    n++;
                }
            }
        }
        return n == 0 ? (span[0] + span[1]) / 2f : (float) (sum / n);
    }

    /** Where the jaws take a plate: on its lowest edge straight below where it balances, a pixel up into it. */
    private static int[] plateGrip(ForgePixels.Picture pic, boolean[] drawn) {
        int w = pic.w();
        int h = pic.h();
        double sum = 0;
        int n = 0;
        for (int i = 0; i < w * h; i++) {
            if (drawn[i]) {
                sum += i % w;
                n++;
            }
        }
        if (n == 0) {
            return new int[] {w / 2, h / 2};
        }
        int cx = (int) Math.round(sum / n);
        // the lowest drawn pixel at or nearest that column: a plate with a gap below its middle (leggings) is taken
        // by the nearer leg
        for (int off = 0; off < w; off++) {
            for (int x : new int[] {cx - off, cx + off}) {
                if (x < 0 || x >= w) {
                    continue;
                }
                for (int y = h - 1; y >= 0; y--) {
                    if (drawn[y * w + x]) {
                        return new int[] {x, Math.max(0, y - 1)};
                    }
                }
            }
        }
        return new int[] {w / 2, h / 2};
    }

    /** The first and last diagonal steps of the piece's main part (see the body), for where the jaws take it. */
    private static int[] gripSpan(ForgePixels.Picture pic, boolean[] drawn) {
        int w = pic.w();
        int h = pic.h();
        // which steps along the diagonal have drawn pixels; the jaws take the start of the longest unbroken run, so a
        // glaive blank's little butt spike (its shaft still to come) does not hold the head out on nothing
        boolean[] filled = new boolean[w + h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (drawn[y * w + x]) {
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
            // a step of the diagonal with no metal on it at all is a real break (a blank's grip still to be fitted):
            // the pommel beyond it is not drawn hanging in the air below the jaws
            int gap = 0;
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
    private static ItemStack heldOf(ItemStack tongs, net.minecraft.world.level.Level level) {
        Object data = tongs.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (data != null && data == lastData) {
            return lastHeld;
        }
        lastData = data;
        lastTongsKey = tongs;
        lastHeld = ForgeTongsItem.getHeldMetal(tongs, level.registryAccess());
        return lastHeld;
    }
}
