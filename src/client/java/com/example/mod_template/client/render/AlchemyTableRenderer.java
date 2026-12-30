package com.example.mod_template.client.render;

import com.example.mod_template.alchemy.brew.BrewBase;
import com.example.mod_template.alchemy.brew.BrewEffects;
import com.example.mod_template.alchemy.brew.BrewParts;
import com.example.mod_template.alchemy.brew.BrewPlan;
import com.example.mod_template.alchemy.brew.BrewSeals;
import com.example.mod_template.alchemy.brew.BrewSteps;
import com.example.mod_template.alchemy.brew.HandBrew;
import com.example.mod_template.alchemy.ether.Ether;
import com.example.mod_template.client.alchemy.BrewClient;
import com.example.mod_template.client.alchemy.BrewColors;
import com.example.mod_template.client.alchemy.WorkHand;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import net.ledok.potions_ld.blocks.AlchemyTableBlock;
import net.ledok.potions_ld.blocks.entity.AlchemyTableBlockEntity;
import net.ledok.potions_ld.recipe.CountedIngredient;
import net.ledok.potions_ld.recipe.PotionBrewingRecipe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The alchemy table at work: the pot on its fire with what is in it, the ladle, the hourglass, the bellows under the top,
 * the bowls with what is laid out, the bottles being filled, the book's pages. Everything runs on the client's
 * own clock ({@link BrewEffects} and the client's copy of {@link HandBrew}).
 */
public final class AlchemyTableRenderer implements BlockEntityRenderer<AlchemyTableBlockEntity> {

    private static final int WHITE = 0xFFFFFFFF;
    /** Whether the one who looks is the brewer: then the tools say where they are held. */
    private static boolean mine;

    public AlchemyTableRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public int getViewDistance() {
        return 40;
    }

    /** The table is drawn from its left block but stands on two, and the word over the pot is higher still. */
    @Override
    public boolean shouldRenderOffScreen(AlchemyTableBlockEntity table) {
        return true;
    }

    @Override
    public void render(AlchemyTableBlockEntity table, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = table.getBlockState();
        BrewEffects fx = table.effects();
        if (!(state.getBlock() instanceof AlchemyTableBlock) || state.getValue(AlchemyTableBlock.CHEST_TYPE) != ChestType.LEFT || fx == null) {
            return;
        }
        HandBrew h = table.hand();
        float time = table.seenTicks() + partial;
        Minecraft mc = Minecraft.getInstance();
        mine = h != null && WorkHand.seen(mc) && mc.player.getUUID().equals(table.brewerId())
            && mc.player.distanceToSqr(table.getBlockPos().getCenter()) < 4 * 4;
        if (mine) {
            WorkHand.working(table.getBlockPos());
        }
        fx.tint = colour(table, h, fx);
        if (h != null && h.thrown() > 0) {
            fx.crumb = BrewColors.of(fx.thrown(h.thrown() - 1));
        }

        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-turn(state)));
        pose.translate(-0.5, 0, -0.5);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);

        // the opaque things first, the glass and the liquids after them
        VertexConsumer solid = buffers.getBuffer(PxBoxes.SOLID);
        bellows(pose, solid, h, partial, light);
        if (!table.allIn() || h == null) {
            jug(table, pose, solid, h, partial, light);
        }
        pose.pushPose();
        stand(pose, fx, h, partial);
        pot(pose, solid, fx.iron(), table.adorned() >= BrewSeals.RICHEST, fx, h, partial, light);
        if (fx.level.at(partial) > 0.15f && fx.lift.at(partial) < 0.5f) {
            ladle(pose, solid, fx, h, partial, light);
        }
        thermometer(pose, solid, fx, h, partial, light);
        foam(pose, solid, fx, h, time, light);
        pose.popPose();
        fire(pose, solid, fx.heat.at(partial), fx.flame(), fx.dye.at(partial), time);
        adornments(pose, solid, table.adorned(), light);
        stones(pose, solid, table.stones(), time, light);
        medals(table, pose, solid, light);
        items(table, fx, h, partial, pose, buffers, light);
        book(table, h, fx, partial, pose, buffers, light);

        VertexConsumer clear = buffers.getBuffer(PxBoxes.CLEAR);
        pose.pushPose();
        stand(pose, fx, h, partial);
        liquid(pose, clear, fx, h, time, partial, light);
        gold(pose, clear, fx, h, time, partial);
        pose.popPose();
        stream(pose, clear, fx, h, partial, light);
        glass(pose, buffers, h, partial, time, light);
        bottles(table, fx, h, partial, pose, clear, light);
        pose.pushPose();
        stand(pose, fx, h, partial);
        steam(pose, buffers.getBuffer(PxBoxes.CLEAR), fx, time, partial, light);
        pose.popPose();
        pose.popPose();

        BrewClient.over(table, h, fx, partial, pose, buffers);
    }

    private static float turn(BlockState state) {
        return switch (state.getValue(AlchemyTableBlock.FACING)) {
            case EAST -> 90f;
            case SOUTH -> 180f;
            case WEST -> 270f;
            default -> 0f;
        };
    }

    // ---------------------------------------------------------------------------------------------------- the colour

    /** The liquid's colour now: of the base, of what went in, and more and more of what it is to be. */
    private static int colour(AlchemyTableBlockEntity table, HandBrew h, BrewEffects fx) {
        if (table.brewing() == null) {
            return fx.tint;
        }
        PotionBrewingRecipe recipe = table.brewing().value();
        int base = table.base() != null ? table.base().base().color : BrewColors.of(BrewSteps.base(recipe));
        int result = BrewColors.of(recipe.output());
        float done = h == null ? table.brewed() : h.done();
        int c = base;
        List<CountedIngredient> stuffs = BrewSteps.stuffs(recipe);
        int in = h == null || table.allIn() ? stuffs.size() : h.time() - h.thrownAt() < BrewEffects.FLIGHT ? h.thrown() - 1 : h.thrown();
        for (int i = 0; i < Math.min(in, stuffs.size()); i++) {
            ItemStack[] items = stuffs.get(i).ingredient().getItems();
            if (items.length > 0) {
                c = PxBoxes.mix(c, BrewColors.of(items[0]), 0.45f);
            }
        }
        c = PxBoxes.mix(c, result, 0.15f + 0.85f * done * done);
        if (h != null && h.foam() > 0.2f) {
            c = PxBoxes.mix(c, 0x2A2018, (h.foam() - 0.2f) * 0.5f);
        }
        if (h != null && h.time() < 6 && !table.allIn()) {
            return base & 0xFFFFFF; // the pot is still empty: nothing to glide from
        }
        return PxBoxes.mix(fx.tint, c, 0.08f) & 0xFFFFFF; // glides, never jumps
    }

    // ------------------------------------------------------------------------------------------------------- the pot

    /** From the table's corner to the pot's own place: its middle, on the fire, or hanging over the bottles. */
    private static void stand(PoseStack pose, BrewEffects fx, HandBrew h, float partial) {
        float lift = ease(fx.lift.at(partial));
        int of = h == null ? 1 : Math.max(1, h.plan.bottles());
        float x = Mth.lerp(lift, (float) BrewParts.POT_X, BrewEffects.bottleX(0, of) + fx.over.at(partial) * 2.9f);
        pose.translate(x, 6.4f * lift, Mth.lerp(lift, (float) BrewParts.POT_Z, 6.2f));
        float tilt = fx.tilt.at(partial) * 34f + lift * 9f;
        if (tilt > 0.1f) {
            pose.translate(0, 20, 0);
            pose.mulPose(Axis.XP.rotationDegrees(-tilt));
            pose.translate(0, -20, 0);
        }
        if (h != null && lift < 0.05f) { // a rolling boil shakes it
            float shake = Mth.clamp((h.heat() - 0.7f) * 3f, 0f, 1f);
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin((h.time() + partial) * 1.9f) * 0.7f * shake));
        }
    }

    /** An eight-sided pot around x 0, z 0, low and wide; copper, or cast iron where the table has its speed upgrade. */
    private static void pot(PoseStack pose, VertexConsumer vc, boolean iron, boolean rich, BrewEffects fx, HandBrew h, float partial, int light) {
        TextureAtlasSprite s = PxBoxes.sprite(iron ? "brew_iron" : "brew_copper");
        float floor = fx.potFloor();
        float rim = fx.potRim();
        float glow = Mth.clamp((fx.heat.at(partial) - 0.55f) * 1.6f, 0f, 0.6f) * (1f - fx.lift.at(partial));
        int low = PxBoxes.mix(0xA08C84, 0xFF6A2A, glow); // sooty, and red over a strong fire
        PxBoxes.box(pose, vc, s, -3, floor - 1, -4, 3, floor, 4, low, light);
        PxBoxes.box(pose, vc, s, -4, floor - 1, -3, -3, floor, 3, low, light);
        PxBoxes.box(pose, vc, s, 3, floor - 1, -3, 4, floor, 3, low, light);
        ring(pose, vc, s, 4, 4.7f, floor - 0.6f, floor + 0.4f, PxBoxes.mix(0xFFFFFF, low, 0.75f), light); // round in the belly, narrow in the neck
        ring(pose, vc, s, 4, 5.2f, floor + 0.4f, rim - 1.5f, PxBoxes.mix(0xF0E4E0, low, 0.25f), light);
        ring(pose, vc, s, 4, 4.8f, rim - 1.5f, rim - 0.7f, 0xFFD8C8C0, light);
        ring(pose, vc, s, 4, 5.4f, rim - 0.7f, rim, WHITE, light);
        if (mine && (h.phase() == HandBrew.Phase.POUR || h.phase() == HandBrew.Phase.LIFT)) {
            float part = h.phase() == HandBrew.Phase.LIFT ? 0.62f : 1f;
            WorkHand.reach(pose, 0f, rim - 1.6f, -4f, part);
        }
        if (rich) { // a golden band round the belly
            TextureAtlasSprite gold = PxBoxes.sprite("gold_block");
            ring(pose, vc, gold, 4, 5.32f, floor + 1.2f, floor + 1.7f, 0xFFF0D8B0, light);
            for (int side = -1; side <= 1; side += 2) {
                PxBoxes.box(pose, vc, gold, side * 5.9 - 0.42, rim - 2.2, -1.75, side * 5.9 + 0.42, rim - 1, -1.2, 0xFFF0D8B0, light);
                PxBoxes.box(pose, vc, gold, side * 5.9 - 0.42, rim - 2.2, 1.2, side * 5.9 + 0.42, rim - 1, 1.75, 0xFFF0D8B0, light);
            }
        }
        for (int side = -1; side <= 1; side += 2) { // two ears to take it by
            double in = side * 5;
            double out = side * 6.2;
            for (int k = -1; k <= 1; k += 2) {
                PxBoxes.box(pose, vc, s, Math.min(in, out), rim - 2, k * 1.5 - 0.4, Math.max(in, out), rim - 1.2, k * 1.5 + 0.4, WHITE, light);
            }
            PxBoxes.box(pose, vc, PxBoxes.sprite("stripped_dark_oak_log"), Math.min(out, out - side), rim - 2.1, -1.2,
                Math.max(out, out - side), rim - 1.1, 1.2, WHITE, light);
        }
    }

    /** The walls: four sides and four corners, from {@code r} to {@code o} pixels from the middle. */
    private static void ring(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, float r, float o, float y0, float y1, int argb, int light) {
        float a = r - 1;
        PxBoxes.box(pose, vc, s, -a, y0, -o, a, y1, -r, argb, light);
        PxBoxes.box(pose, vc, s, -a, y0, r, a, y1, o, argb, light);
        PxBoxes.box(pose, vc, s, -o, y0, -a, -r, y1, a, argb, light);
        PxBoxes.box(pose, vc, s, r, y0, -a, o, y1, a, argb, light);
        float c = o - 1; // the corners
        for (int i = 0; i < 4; i++) {
            int kx = (i & 1) == 0 ? -1 : 1;
            int kz = (i & 2) == 0 ? -1 : 1;
            PxBoxes.box(pose, vc, s, Math.min(kx * a, kx * c), y0, Math.min(kz * a, kz * c), Math.max(kx * a, kx * c), y1, Math.max(kz * a, kz * c), argb, light);
        }
    }

    private static void liquid(PoseStack pose, VertexConsumer vc, BrewEffects fx, HandBrew h, float time, float partial, int light) {
        float full = fx.level.at(partial);
        if (full < 0.03f) {
            return;
        }
        float heat = fx.heat.at(partial);
        float y = fx.potFloor() + (fx.potRim() - fx.potFloor() - 0.5f) * full;
        y += Mth.sin(time * 0.5f) * 0.10f * heat;
        TextureAtlasSprite water = PxBoxes.sprite("water_still");
        int glowing = fx.glow() > 0 || h != null && h.phase() == HandBrew.Phase.POUR && h.grade() == 3 ? LightTexture.FULL_BRIGHT : light;
        int rgb = PxBoxes.mix(fx.tint, 0xFFFFFF, 0.14f);
        int deep = PxBoxes.alpha(PxBoxes.mix(fx.tint, 0x000000, 0.22f), 0.97f); // darker where the wall shades it
        PxBoxes.top(pose, vc, water, -4, y, -3, 4, 3, deep, glowing);
        PxBoxes.top(pose, vc, water, -3, y, -4, 3, -3, deep, glowing);
        PxBoxes.top(pose, vc, water, -3, y, 3, 3, 4, deep, glowing);
        int c = PxBoxes.alpha(rgb, 0.92f);
        PxBoxes.top(pose, vc, water, -3.4, y + 0.03f, -2.4, 3.4, 2.4, c, glowing);
        PxBoxes.top(pose, vc, water, -2.4, y + 0.03f, -3.4, 2.4, -2.4, c, glowing);
        PxBoxes.top(pose, vc, water, -2.4, y + 0.03f, 2.4, 2.4, 3.4, c, glowing);

        // three arms of foam wind in to the middle; they run after the ladle and are never quite still
        TextureAtlasSprite snow = PxBoxes.sprite("white_concrete");
        float speed = fx.swirl.at(partial);
        float swirl = Math.abs(speed);
        float round = fx.ladle.at(partial) - Mth.PI / 4 + time * 0.012f;
        float way = speed < 0 ? -1f : 1f;
        for (int arm = 0; arm < 3; arm++) {
            for (int i = 0; i < 8; i++) {
                float a = round + arm * Mth.TWO_PI / 3 - way * i * 0.34f;
                float d = 3.3f - i * 0.38f;
                float size = 0.36f - i * 0.022f;
                float x = Math.round(Mth.cos(a) * d * 4) / 4f;
                float z = Math.round(Mth.sin(a) * d * 4) / 4f;
                float strong = (0.16f + 0.62f * swirl) * (1f - i * 0.08f);
                PxBoxes.top(pose, vc, snow, x - size, y + 0.05f + i * 0.002f, z - size, x + size, z + size,
                    PxBoxes.alpha(PxBoxes.mix(rgb, 0xFFFFFF, 0.50f), strong), glowing);
            }
        }
        // rings run out from what has just fallen in
        float fell = h == null ? -1f : h.time() + partial - h.thrownAt() - BrewEffects.FLIGHT;
        for (int k = 0; k < 2 && fell >= 0f && fell < 16f; k++) {
            float since = fell - k * 4f;
            if (since < 0f || since > 11f) {
                continue;
            }
            float r = 0.4f + since * 0.30f;
            for (int i = 0; i < 20; i++) {
                float a = i * Mth.TWO_PI / 20;
                float x = Mth.cos(a) * r;
                float z = Mth.sin(a) * r;
                PxBoxes.top(pose, vc, snow, x - 0.22, y + 0.08f, z - 0.22, x + 0.22, z + 0.22,
                    PxBoxes.alpha(PxBoxes.mix(rgb, 0xFFFFFF, 0.7f), 0.75f * (1f - since / 11f)), glowing);
            }
        }
        // bubbles rise and burst
        int n = 4 + Math.round(heat * 9);
        for (int i = 0; i < n; i++) {
            float rate = (0.03f + 0.05f * heat) * (0.8f + 0.4f * hash(i, 1));
            float life = (time * rate + hash(i, 2)) % 1f;
            int born = (int) (time * rate + hash(i, 2));
            float a = hash(i * 31 + born, 3) * Mth.TWO_PI;
            float d = hash(i * 17 + born, 4) * 3.3f;
            float size = Mth.sin(life * Mth.PI) * (0.35f + 0.55f * hash(i + born, 5)) * (0.55f + 0.7f * heat);
            float x = Mth.cos(a) * d;
            float z = Mth.sin(a) * d;
            PxBoxes.box(pose, vc, snow, x - size, y - 0.1f, z - size, x + size, y + size * 0.9f, z + size,
                PxBoxes.alpha(PxBoxes.mix(rgb, 0xFFFFFF, 0.45f), 0.75f), glowing);
        }
    }

    /** Steam stands over the pot as strongly as it boils, a little of the potion's colour in it. */
    private static void steam(PoseStack pose, VertexConsumer vc, BrewEffects fx, float time, float partial, int light) {
        float heat = Mth.clamp(fx.heat.at(partial), 0f, 1.1f);
        float much = Mth.clamp((heat - 0.12f) * 1.5f, 0f, 1f) * Mth.clamp(fx.level.at(partial) * 2f, 0f, 1f) * (1f - fx.lift.at(partial));
        if (much < 0.03f) {
            return;
        }
        TextureAtlasSprite white = PxBoxes.sprite("snow");
        int rgb = PxBoxes.mix(0xF4F4F4, fx.tint, 0.16f);
        int n = 5 + Math.round(11 * much);
        for (int i = 0; i < n; i++) {
            float run = time * (0.011f + 0.016f * much) * (0.8f + 0.5f * hash(i, 11)) + hash(i, 12);
            int born = (int) run;
            float life = run - born;
            float a = hash(i * 13 + born, 13) * Mth.TWO_PI;
            float d = hash(i * 19 + born, 14) * 2.6f * (1f + 0.5f * life);
            float x = Mth.cos(a) * d + Mth.sin(time * 0.05f + i * 1.7f) * 1.1f * life;
            float z = Mth.sin(a) * d + 1.5f * life;
            float up = fx.surface() + 0.4f + life * (6f + 7f * much);
            float size = 0.35f + 0.95f * life * (0.7f + 0.6f * hash(i, 15));
            float seen = Mth.sin(Mth.sqrt(life) * Mth.PI) * (0.14f + 0.20f * much);
            pose.pushPose();
            pose.translate(x, up, z);
            pose.mulPose(Axis.YP.rotation(a + life));
            PxBoxes.box(pose, vc, white, -size, -size * 0.8, -size, size, size * 0.8, size, PxBoxes.alpha(rgb, seen), light);
            pose.popPose();
        }
    }

    /** On the pot's far rim, at the brewer's left: spirit in a glass, and on the board behind it how hot the brew is to be now. */
    private static void thermometer(PoseStack pose, VertexConsumer vc, BrewEffects fx, HandBrew h, float partial, int light) {
        if (h == null || h.phase() == HandBrew.Phase.POUR || h.phase() == HandBrew.Phase.DONE) {
            return;
        }
        pose.pushPose();
        pose.translate(3.3f, fx.potRim() - 1.2f, 4.9f);
        Thermometer.draw(pose, vc, Math.min(1f, fx.heat.at(partial)), h.band()[0], h.band()[1], h.vigorous(), light);
        pose.popPose();
    }

    /** Dark froth: it gathers along the rim and, when there is too much of it, runs down the sides. */
    private static void foam(PoseStack pose, VertexConsumer vc, BrewEffects fx, HandBrew h, float time, int light) {
        float foam = h == null || h.phase() == HandBrew.Phase.POUR ? 0f : h.foam();
        if (foam < 0.12f) {
            return;
        }
        TextureAtlasSprite s = PxBoxes.sprite("white_wool");
        int c = PxBoxes.mix(PxBoxes.mix(fx.tint, 0xFFFFFF, 0.25f), 0x4A3A2A, 0.35f + 0.4f * foam);
        for (int i = 0; i < 12; i++) {
            float a = i * Mth.TWO_PI / 12 + 0.2f;
            float size = (0.5f + 0.9f * hash(i, 7)) * Math.min(1f, foam * 1.5f);
            float y = Mth.lerp(Math.min(1f, foam * 1.3f), fx.surface(), fx.potRim() - 0.4f) + 0.15f * Mth.sin(time * 0.6f + i);
            float x = Mth.cos(a) * 3.6f;
            float z = Mth.sin(a) * 3.6f;
            PxBoxes.box(pose, vc, s, x - size, y - size * 0.5f, z - size, x + size, y + size, z + size, c, light);
            if (foam > 0.6f && i % 2 == 0) {
                float run = (foam - 0.6f) * 8f * (0.5f + hash(i, 8));
                float ox = Mth.cos(a) * 5.4f;
                float oz = Mth.sin(a) * 5.4f;
                PxBoxes.box(pose, vc, s, ox - 0.5, fx.potRim() - run, oz - 0.5, ox + 0.5, fx.potRim() + 0.4, oz + 0.5, c, light);
            }
        }
    }

    /**
     * The fist stays nearly where it is, over the side of the pot at one's right, and the ladle's lower end goes round:
     * so the arm never lies across the brew one is looking at.
     */
    private static void ladle(PoseStack pose, VertexConsumer vc, BrewEffects fx, HandBrew h, float partial, int light) {
        TextureAtlasSprite wood = PxBoxes.sprite("stripped_spruce_log");
        float round = fx.ladle.at(partial) - Mth.PI / 4;
        Vector3f low = new Vector3f(Mth.cos(round) * 2.3f, -1.2f, Mth.sin(round) * 2.3f);
        Vector3f fist = rightOf(pose).mul(4.3f).add(low.x * 0.22f, 4.4f, low.z * 0.22f);
        Vector3f along = fist.sub(low, new Vector3f());
        float far = along.length();
        pose.pushPose();
        pose.translate(low.x, fx.surface() + low.y, low.z);
        pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), along.div(far)));
        PxBoxes.box(pose, vc, wood, -0.4, 0, -0.4, 0.4, 8.8, 0.4, WHITE, light);
        PxBoxes.box(pose, vc, wood, -0.6, 8.4, -0.6, 0.6, 9.2, 0.6, 0xFFD8C0A0, light);
        PxBoxes.box(pose, vc, wood, -1, -0.7, -1, 1, 0.4, 1, WHITE, light);
        if (mine && (h.open() != null && h.open().kind() == BrewPlan.Kind.STIR || h.strokeAt() >= 0 && h.time() - h.strokeAt() < 12)) {
            WorkHand.hold(pose, 0f, Math.min(far, 7.4f), 0f);
        }
        pose.popPose();
    }

    /** From here towards the right hand of the one who works, wherever at the table they stand; for others the front's right. */
    private static Vector3f rightOf(PoseStack pose) {
        if (!mine) {
            return new Vector3f(-1, 0, 0);
        }
        Matrix4f here = pose.last().pose();
        Vector3f to = here.transformPosition(0, 0, 0, new Vector3f()); // the eyes are at nought
        Vector3f right = new Vector3f(-to.z, 0, to.x);
        here.invert(new Matrix4f()).transformDirection(right);
        right.y = 0;
        return right.lengthSquared() < 1e-6f ? right.set(-1, 0, 0) : right.normalize();
    }

    /** The fire under the pot; the flame of an ether grows up through the plain one and takes its place. */
    private static void fire(PoseStack pose, VertexConsumer vc, float heat, @Nullable Ether ether, float dye, float time) {
        if (heat < 0.03f) {
            return;
        }
        float dyed = ether == null ? 0f : dye;
        if (dyed < 0.95f) {
            tongues(pose, vc, PxBoxes.sprite("campfire_fire"), heat, 1f - dyed, 1f, 0f, 2, 14, WHITE, time);
        }
        if (dyed > 0.05f) {
            TextureAtlasSprite s = PxBoxes.sprite("brew_flame");
            tongues(pose, vc, s, heat, dyed, 1f, 0f, 0, 16, 0xFF000000 | ether.color(), time);
            tongues(pose, vc, s, heat, dyed * 0.52f, 0.56f, 0.12f, 0, 16, 0xFF000000 | ether.core(), time); // its light heart
        }
        // the plate glows
        PxBoxes.top(pose, vc, PxBoxes.sprite("magma"), 14.2, 16.34, 4.2, 21.8, 11.8, PxBoxes.mix(0x7A5040, 0xFFE0B0, heat), LightTexture.FULL_BRIGHT);
        if (dyed > 0.05f) {
            int glow = PxBoxes.mix(PxBoxes.mix(ether.color(), 0x000000, 0.62f), PxBoxes.mix(ether.color(), ether.core(), 0.3f), heat);
            double in = 3.8 * (1 - dyed); // spreads from the middle
            PxBoxes.top(pose, vc, PxBoxes.sprite("white_concrete_powder"), 14.2 + in, 16.36, 4.2 + in, 21.8 - in, 11.8 - in, glow, LightTexture.FULL_BRIGHT);
        }
    }

    /** Six tongues round the pot; {@code tall} and {@code broad} make them smaller, {@code out} brings them out a hair. */
    private static void tongues(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, float heat, float tall, float broad, float out,
                                float v, float h, int argb, float time) {
        float high = (1.4f + heat * 3.6f) * tall;
        for (int i = 0; i < 6; i++) {
            float a = i * Mth.PI / 3f + 0.3f;
            float d = i % 2 == 0 ? 4.4f : 3.4f + 1.4f * heat;
            float w = (1.6f + heat * 0.9f) * broad;
            float up = high * (0.75f + 0.35f * Mth.sin(time * 0.9f + i * 2.1f)) * (i % 2 == 0 ? 1f : 0.8f);
            pose.pushPose();
            pose.translate(BrewParts.POT_X + Mth.cos(a) * d, 16.2, BrewParts.POT_Z + Mth.sin(a) * d);
            pose.mulPose(Axis.YP.rotation(-a + Mth.HALF_PI));
            for (int side = out == 0f ? 1 : -1; side <= 1; side += 2) { // the heart is seen from both sides
                PxBoxes.quad(pose.last(), vc, s, -w, up, side * out, -w, 0, side * out, w, 0, side * out, w, up, side * out,
                    0, v, 16, h, argb, LightTexture.FULL_BRIGHT, 0, 1, 0);
            }
            pose.popPose();
        }
    }

    // ------------------------------------------------------------------------------------------------- the hourglass

    private static final float GLASS_X = 9.8f;
    private static final float GLASS_Z = 12.2f;

    /** Its own place and its half-turn in the air. */
    private static void glassPlace(PoseStack pose, HandBrew h, float partial) {
        float p = h == null ? 1f : Mth.clamp((h.time() + partial - h.turnedAt()) / 11f, 0f, 1f);
        float e = ease(p);
        pose.translate(GLASS_X, 20f + Mth.sin(p * Mth.PI) * 3.4f, GLASS_Z);
        pose.scale(1.22f, 1.22f, 1.22f);
        pose.mulPose(Axis.XP.rotationDegrees(180f * (1f - e)));
    }

    /** Its marks are the moments of this turn at which the pot asks for something. */
    private static void glass(PoseStack pose, MultiBufferSource buffers, HandBrew h, float partial, float time, int light) {
        float run = h == null ? 1f : h.phase() == HandBrew.Phase.RUN ? Math.min(1f, h.sand() + partial / h.plan.turnTicks()) : h.sand();
        boolean runs = h != null && h.phase() == HandBrew.Phase.RUN;
        float calls = h != null && (h.phase() == HandBrew.Phase.TURN || h.phase() == HandBrew.Phase.START) ? 0.5f + 0.5f * Mth.sin(time * 0.45f) : 0f;
        float[] marks = SandGlass.NO_MARKS;
        if (h != null && h.phase() != HandBrew.Phase.POUR && h.phase() != HandBrew.Phase.DONE) {
            int turn = h.phase() == HandBrew.Phase.TURN ? h.turn() + 1 : h.turn();
            List<BrewPlan.Task> tasks = h.plan.tasks().stream().filter(t -> t.turn() == turn).toList();
            marks = new float[tasks.size()];
            for (int i = 0; i < marks.length; i++) {
                marks[i] = tasks.get(i).at();
            }
        }
        pose.pushPose();
        glassPlace(pose, h, partial);
        if (mine && h.time() - h.turnedAt() < 11 && h.turnedAt() >= 0) {
            WorkHand.hold(pose, 0f, 0f, 0f);
        } else if (mine && calls > 0f) { // the sand has run out: the hand is on its way
            WorkHand.reach(pose, 0f, 0f, 0f, 0.36f);
        }
        SandGlass.draw(pose, buffers, run, runs, 1f, marks, calls, light);
        pose.popPose();
    }

    // --------------------------------------------------------------------------------------------------- the bellows

    private static void bellows(PoseStack pose, VertexConsumer vc, HandBrew h, float partial, int light) {
        TextureAtlasSprite wood = PxBoxes.sprite("spruce_planks");
        TextureAtlasSprite skin = PxBoxes.sprite("brown_terracotta");
        TextureAtlasSprite pipe = PxBoxes.sprite("brew_copper");
        float age = h == null ? 99f : h.time() + partial - h.pumpAt();
        float press = age < 0 || age > 9 ? 0f : age < 2.5f ? age / 2.5f : 1f - (age - 2.5f) / 6.5f;
        float open = Mth.lerp(ease(press), 34f, 8f);
        // the pipe up to the fire; the bellows lie under the pot and look out from under the table's edge
        PxBoxes.box(pose, vc, pipe, 19, 1.6, 6.6, 21, 12, 8.6, WHITE, light);
        PxBoxes.box(pose, vc, pipe, 18.5, 10.8, 6.1, 21.5, 12, 9.1, WHITE, light);
        PxBoxes.box(pose, vc, pipe, 19.2, 1.8, 4.4, 20.8, 3.2, 6.6, WHITE, light);
        PxBoxes.box(pose, vc, wood, 16.6, 0.8, -4.2, 23.4, 1.9, 4.6, WHITE, light);
        PxBoxes.box(pose, vc, wood, 17.4, 0, -3, 18.6, 0.8, 4, WHITE, light);
        PxBoxes.box(pose, vc, wood, 21.4, 0, -3, 22.6, 0.8, 4, WHITE, light);
        float sin = Mth.sin(open * Mth.DEG_TO_RAD);
        float cos = Mth.cos(open * Mth.DEG_TO_RAD);
        for (int i = 0; i < 6; i++) { // the folds follow the board that presses them
            float near = 0.4f + i * 1.4f;
            float in = i % 2 == 0 ? 0f : 0.5f;
            PxBoxes.box(pose, vc, skin, 17 + in, 1.9, 4.4 - (near + 1.4f) * cos, 23 - in, 1.9 + (near + 0.9f) * sin, 4.4 - near * cos,
                i % 2 == 0 ? 0xFFFFD8B8 : 0xFFC09070, light);
        }
        pose.pushPose();
        pose.translate(20, 2, 4.4);
        pose.mulPose(Axis.XP.rotationDegrees(open));
        PxBoxes.box(pose, vc, wood, -3.4, 0, -9, 3.4, 1, 0, WHITE, light);
        PxBoxes.box(pose, vc, pipe, -3.6, 0.2, -7.6, 3.6, 1.2, -6.6, WHITE, light);
        PxBoxes.box(pose, vc, PxBoxes.sprite("stripped_oak_log"), -0.8, 0.1, -12, 0.8, 1.1, -9, WHITE, light);
        if (mine && age >= 0 && age < 9) {
            WorkHand.hold(pose, 0f, 0.8f, -11f);
        }
        pose.popPose();
    }

    // -------------------------------------------------------------------------------------------- the jug, the stream

    /** The jug the brew starts from: water, or a base, told by its colour in the mouth and by the ribbon round the neck. */
    private static void jug(AlchemyTableBlockEntity table, PoseStack pose, VertexConsumer vc, HandBrew h, float partial, int light) {
        TextureAtlasSprite clay = PxBoxes.sprite("terracotta");
        float t = h == null ? 99f : h.time() + partial;
        float p = t >= 22f ? 0f : t < 5f ? ease(t / 5f) : t > 16f ? ease(1f - (t - 16f) / 6f) : 1f;
        BrewBase.Poured in = h != null && t < 22f && table.base() != null ? table.base() : table.jug();
        pose.pushPose();
        pose.translate(Mth.lerp(p, 29.3f, 22.6f), 16f + 7.8f * p + 3.5f * Mth.sin(p * Mth.PI), Mth.lerp(p, 13.4f, 8f));
        pose.translate(0, 2, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(72f * p));
        pose.translate(0, -2, 0);
        int shade = 0xFFE6CFB8;
        PxBoxes.box(pose, vc, clay, -1.3, 0, -1.3, 1.3, 0.5, 1.3, shade, light);
        PxBoxes.box(pose, vc, clay, -1.7, 0.5, -1.35, 1.7, 2.6, 1.35, WHITE, light);
        PxBoxes.box(pose, vc, clay, -1.35, 0.5, -1.7, 1.35, 2.6, 1.7, WHITE, light);
        PxBoxes.box(pose, vc, clay, -1.3, 2.6, -1.3, 1.3, 3.1, 1.3, shade, light);
        PxBoxes.box(pose, vc, clay, -0.95, 3.1, -0.95, 0.95, 3.9, 0.95, WHITE, light);
        for (int i = 0; i < 4; i++) { // the lip is open: what is in the jug is seen
            boolean along = i < 2;
            double side = (i & 1) == 0 ? -1.3 : 0.9;
            PxBoxes.box(pose, vc, clay, along ? side : -0.9, 3.9, along ? -1.3 : side, along ? side + 0.4 : 0.9, 4.5, along ? 1.3 : side + 0.4, shade, light);
        }
        PxBoxes.box(pose, vc, clay, 1.7, 1.0, -0.3, 2.3, 1.5, 0.3, shade, light);
        PxBoxes.box(pose, vc, clay, 2.0, 1.5, -0.3, 2.4, 3.3, 0.3, shade, light);
        PxBoxes.box(pose, vc, clay, 0.95, 3.2, -0.3, 2.3, 3.6, 0.3, shade, light);
        int liquid = in == null ? BrewColors.of(ItemStack.EMPTY) : in.base().color;
        PxBoxes.top(pose, vc, PxBoxes.sprite("white_concrete"), -0.9, 4.15, -0.9, 0.9, 0.9, 0xFF000000 | PxBoxes.mix(liquid, 0xFFFFFF, 0.10f), light);
        if (in != null) {
            int ribbon = 0xFF000000 | in.base().color;
            PxBoxes.box(pose, vc, PxBoxes.sprite("white_wool"), -1.1, 3.15, -1.1, 1.1, 3.6, 1.1, ribbon, light);
            PxBoxes.box(pose, vc, PxBoxes.sprite("white_wool"), -0.5, 1.9, -1.85, -0.05, 3.3, -1.6, ribbon, light);
            PxBoxes.box(pose, vc, PxBoxes.sprite("white_wool"), 0.15, 2.2, -1.85, 0.55, 3.3, -1.6, PxBoxes.mix(ribbon, 0, 0.18f) | 0xFF000000, light);
        }
        if (mine && t < 20f) {
            WorkHand.hold(pose, 1.9f, 1.7f, 0f);
        }
        pose.popPose();
    }

    /** The table's upgrades: medallions on its front edge, each in its own place. */
    private static void medals(AlchemyTableBlockEntity table, PoseStack pose, VertexConsumer vc, int light) {
        for (int i = 0; i < 3; i++) {
            if (table.upgraded(i)) {
                float x = BrewParts.medal(i);
                float y = 14.05f;
                float r = 1.7f;
                PxBoxes.box(pose, vc, PxBoxes.sprite("gold_block"), x - 1.25, y - 1.25, -0.28, x + 1.25, y + 1.25, 0, 0xFFB08850, light);
                PxBoxes.quad(pose.last(), vc, PxBoxes.sprite("brew_medal_" + i), x + r, y + r, -0.32f, x + r, y - r, -0.32f, x - r, y - r, -0.32f,
                    x - r, y + r, -0.32f, 0, 0, 16, 16, WHITE, light, 0, 0, -1);
            }
        }
    }

    /** A golden bubble swells up among the others, sways, and is gone when nobody catches it. */
    private static void gold(PoseStack pose, VertexConsumer vc, BrewEffects fx, HandBrew h, float time, float partial) {
        float age = h == null ? -1f : h.goldAge();
        if (age < 0f) {
            return;
        }
        age = Math.min(1f, age + partial / HandBrew.GOLD_LIFE);
        float grown = ease(Math.min(1f, age / 0.22f)) * ease(Math.min(1f, (1f - age) / 0.12f));
        float r = 1.55f * grown * (1f + 0.05f * Mth.sin(time * 0.7f));
        float x = 1.1f * Mth.sin(time * 0.11f);
        float z = -0.6f + 0.7f * Mth.cos(time * 0.09f);
        float y = fx.surface() + 0.35f + 0.9f * grown + 0.15f * Mth.sin(time * 0.35f);
        TextureAtlasSprite white = PxBoxes.sprite("white_concrete");
        for (int i = 0; i < 16; i++) { // light on the liquid round it
            float a = i * Mth.TWO_PI / 16 + time * 0.03f;
            float d = r + 0.55f + 0.2f * Mth.sin(time * 0.3f + i);
            PxBoxes.top(pose, vc, white, x + Mth.cos(a) * d - 0.2, fx.surface() + 0.12f, z + Mth.sin(a) * d - 0.2, x + Mth.cos(a) * d + 0.2, z + Mth.sin(a) * d + 0.2,
                PxBoxes.alpha(0xFFE9A0, 0.55f * grown), LightTexture.FULL_BRIGHT);
        }
        // round, of thin slices, clear as a bubble is: dark honey below, light above
        int slices = 9;
        for (int i = 0; i < slices; i++) {
            float from = -1f + 2f * i / slices;
            float middle = from + 1f / slices;
            float w = r * Mth.sqrt(1f - middle * middle);
            int c = PxBoxes.alpha(PxBoxes.mix(0xFF8A00, 0xFFE650, (i + 0.5f) / slices), 0.78f);
            double y0 = y + from * r;
            double y1 = y0 + 2f * r / slices;
            PxBoxes.box(pose, vc, white, x - w, y0, z - w * 0.42, x + w, y1, z + w * 0.42, c, LightTexture.FULL_BRIGHT);
            PxBoxes.box(pose, vc, white, x - w * 0.42, y0, z - w, x + w * 0.42, y1, z + w, c, LightTexture.FULL_BRIGHT);
            PxBoxes.box(pose, vc, white, x - w * 0.76, y0, z - w * 0.76, x + w * 0.76, y1, z + w * 0.76, c, LightTexture.FULL_BRIGHT);
        }
        // the glint of the window on it, towards the alchemist
        PxBoxes.box(pose, vc, white, x + r * 0.22, y + r * 0.34, z - r * 0.98, x + r * 0.5, y + r * 0.66, z - r * 0.7, 0xF0FFFFFF, LightTexture.FULL_BRIGHT);
        PxBoxes.box(pose, vc, white, x + r * 0.56, y + r * 0.08, z - r * 0.9, x + r * 0.7, y + r * 0.24, z - r * 0.62, 0xD0FFFFFF, LightTexture.FULL_BRIGHT);
        // three sparks go round it
        for (int i = 0; i < 3; i++) {
            float a = time * 0.16f + i * Mth.TWO_PI / 3;
            float d = r * 1.45f;
            float s = 0.09f + 0.09f * Mth.abs(Mth.sin(time * 0.25f + i * 1.7f));
            float up = y + r * 0.7f * Mth.sin(time * 0.11f + i * 2.1f);
            PxBoxes.box(pose, vc, white, x + Mth.cos(a) * d - s, up - s, z + Mth.sin(a) * d - s, x + Mth.cos(a) * d + s, up + s, z + Mth.sin(a) * d + s,
                PxBoxes.alpha(0xFFF6C8, grown), LightTexture.FULL_BRIGHT);
        }
    }

    private static void stream(PoseStack pose, VertexConsumer vc, BrewEffects fx, HandBrew h, float partial, int light) {
        if (h == null) {
            return;
        }
        TextureAtlasSprite water = PxBoxes.sprite("water_still");
        float t = h.time() + partial;
        int c = PxBoxes.alpha(PxBoxes.mix(fx.tint, 0xFFFFFF, 0.15f), 0.9f);
        if (t > 5f && t < 17f && fx.level.at(partial) > 0.02f && h.phase() == HandBrew.Phase.FILL) { // from the jug
            float wob = Mth.sin(t * 1.7f) * 0.12f;
            PxBoxes.box(pose, vc, water, 18.9 + wob, fx.surface(), 7.6, 19.7 + wob, 26, 8.4, c, light);
        }
        if (h.phase() == HandBrew.Phase.POUR && fx.tilt.at(partial) > 0.55f && h.pouring()) {
            float x = BrewEffects.bottleX(h.bottle(), Math.max(1, h.plan.bottles()));
            float wob = Mth.sin(t * 2.1f) * 0.07f;
            float down = 16.4f + 2.4f * Math.min(1f, h.fill());
            PxBoxes.box(pose, vc, water, x - 0.32 + wob, down, BrewEffects.BOTTLE_Z - 0.32, x + 0.32 + wob, 24.2, BrewEffects.BOTTLE_Z + 0.32, c, light);
        }
    }

    // -------------------------------------------------------------------------------------- bottles and things laid out

    private static void bottles(AlchemyTableBlockEntity table, BrewEffects fx, HandBrew h, float partial, PoseStack pose, VertexConsumer vc, int light) {
        if (h != null && h.phase() == HandBrew.Phase.POUR || h != null && h.phase() == HandBrew.Phase.LIFT) {
            int n = h.plan.bottles();
            for (int i = 0; i < n; i++) {
                float full = i < h.bottle() ? 1f : i == h.bottle() ? h.fill() + (h.pouring() ? partial / HandBrew.BOTTLE_TICKS : 0f) : 0f;
                bottle(pose, vc, BrewEffects.bottleX(i, n), full, i < h.bottle(), fx.tint, h.filled(i) == 1, light);
            }
            return;
        }
        ItemStack out = table.getItem(4);
        if (!out.isEmpty() && (h == null || h.phase() == HandBrew.Phase.POUR) && bottled(out)) {
            int n = Math.min(4, out.getCount());
            boolean crowded = laid(table) > 0;
            for (int i = 0; i < n; i++) {
                float x = crowded ? 24.6f + 2.5f * (i % 2) : BrewEffects.bottleX(i, n); // behind the board
                pose.pushPose();
                pose.translate(0, 0, crowded ? 12.6f - 2.7f * (i / 2) : 0);
                bottle(pose, vc, x, 0.92f, true, BrewColors.of(out), false, light);
                pose.popPose();
            }
        }
    }

    private static boolean bottled(ItemStack out) {
        return !(out.getItem() instanceof net.minecraft.world.item.BlockItem) && out.getMaxStackSize() <= 16
            || out.getItem() instanceof net.minecraft.world.item.PotionItem;
    }

    /** A bottle at the front edge; {@code full} may run over 1. */
    static void bottle(PoseStack pose, VertexConsumer vc, float x, float full, boolean corked, int tint, boolean spilled, int light) {
        TextureAtlasSprite white = PxBoxes.sprite("white_concrete");
        TextureAtlasSprite water = PxBoxes.sprite("water_still");
        float z = BrewEffects.BOTTLE_Z;
        float up = Math.min(1f, full);
        if (up > 0.02f) {
            int c = 0xFF000000 | tint;
            PxBoxes.box(pose, vc, white, x - 0.85, 16.2, z - 0.85, x + 0.85, 16.2 + 2.2 * Math.min(1f, up / 0.85f), z + 0.85, c, light);
            if (up > 0.85f) {
                PxBoxes.box(pose, vc, white, x - 0.35, 18.4, z - 0.35, x + 0.35, 18.4 + 1.1 * (up - 0.85f) / 0.15f, z + 0.35, c, light);
            }
        }
        if (corked) {
            PxBoxes.box(pose, vc, PxBoxes.sprite("stripped_oak_log"), x - 0.4, 19.4, z - 0.4, x + 0.4, 20.4, z + 0.4, 0xFFC8A070, light);
        }
        int glass = PxBoxes.alpha(0xDCEEF6, 0.15f);
        int edge = PxBoxes.alpha(0xEAF6FC, 0.55f);
        PxBoxes.box(pose, vc, white, x - 1.1, 16.02, z - 1.1, x + 1.1, 18.5, z + 1.1, glass, light);
        PxBoxes.edges(pose, vc, white, x - 1.12, 16.02, z - 1.12, x + 1.12, 18.52, z + 1.12, 0.13, edge, light);
        PxBoxes.box(pose, vc, white, x - 0.55, 18.5, z - 0.55, x + 0.55, 19.8, z + 0.55, glass, light);
        PxBoxes.box(pose, vc, white, x - 0.75, 19.5, z - 0.75, x + 0.75, 19.9, z + 0.75, PxBoxes.alpha(0xF4FAFF, 0.34f), light);
        if (spilled) {
            PxBoxes.top(pose, vc, water, x - 1.8, 16.04, z - 1.4, x + 1.7, z + 1.5, PxBoxes.alpha(tint, 0.75f), light);
        }
    }

    private static int laid(AlchemyTableBlockEntity table) {
        int n = 0;
        for (int i = 0; i < 4; i++) {
            n += table.getItem(i).isEmpty() ? 0 : 1;
        }
        return n;
    }

    /** The bowls with what is laid out, on a board at the brewer's left, and what is just flying into the pot. */
    private static void items(AlchemyTableBlockEntity table, BrewEffects fx, HandBrew h, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        VertexConsumer vc = buffers.getBuffer(PxBoxes.SOLID);
        if (h == null) {
            int n = laid(table);
            if (n > 0) {
                board(pose, vc, n, light);
            }
            for (int i = 0, k = 0; i < 4; i++) {
                ItemStack in = table.getItem(i);
                if (!in.isEmpty()) {
                    bowl(table, in, k++, 0f, in.getCount(), pose, buffers, light, light);
                }
            }
            ItemStack out = table.getItem(4);
            if (!out.isEmpty() && !bottled(out)) {
                int shown = Math.min(3, out.getCount());
                for (int k = 0; k < shown; k++) {
                    upright(table, out, BrewEffects.bottleX(k, shown), 16.05f, BrewEffects.BOTTLE_Z + 0.2f, 3.6f, 0f, pose, buffers, light);
                }
            }
            return;
        }
        if (table.brewing() == null || table.allIn()) {
            return;
        }
        List<CountedIngredient> stuffs = BrewSteps.stuffs(table.brewing().value());
        float age = h.time() + partial - h.thrownAt();
        board(pose, vc, stuffs.size(), light);
        for (int i = 0; i < stuffs.size(); i++) {
            ItemStack what = fx.thrown(i);
            if (i >= h.thrown()) {
                boolean called = i == h.thrown() && (h.phase() == HandBrew.Phase.FILL || h.open() != null && h.open().kind() == BrewPlan.Kind.THROW);
                if (mine && called) {
                    WorkHand.reach(pose, BrewEffects.laidX(i) + 0.8f, 18.4f, BrewEffects.laidZ(i), 0.4f);
                }
                float hop = called ? Math.abs(Mth.sin((h.time() + partial) * 0.22f)) * 1.1f : 0f;
                bowl(table, what, i, hop, stuffs.get(i).count(), pose, buffers, light, called ? LightTexture.FULL_BRIGHT : light);
                continue;
            }
            bowl(table, ItemStack.EMPTY, i, 0f, 0, pose, buffers, light, light);
            if (i == h.thrown() - 1 && age < BrewEffects.FLIGHT) {
                float p = age / BrewEffects.FLIGHT;
                boolean dust = powdery(what);
                if (mine && p < 0.75f) { // the hand goes with it over the pot and lets go
                    float q = Mth.clamp(p * 1.3f, 0f, 0.8f);
                    WorkHand.hold(pose, Mth.lerp(q, BrewEffects.laidX(i), (float) BrewParts.POT_X) + 0.8f, 18.4f + 9f * Mth.sin(q * Mth.PI * 0.80f),
                        Mth.lerp(q, BrewEffects.laidZ(i), (float) BrewParts.POT_Z));
                }
                for (int k = 0; k < (dust ? 9 : 3); k++) { // a handful, not one thing
                    float q = Mth.clamp(p * 1.3f - k * (dust ? 0.035f : 0.12f), 0f, 1f);
                    float x = Mth.lerp(q, BrewEffects.laidX(i), (float) BrewParts.POT_X) + (k % 3 - 1) * 0.7f;
                    float y = 17.6f + 9f * Mth.sin(q * Mth.PI * 0.80f);
                    float z = Mth.lerp(q, BrewEffects.laidZ(i), (float) BrewParts.POT_Z) + (k / 3 - 1) * 0.6f;
                    if (dust) {
                        float r = 0.34f + 0.12f * (k & 1);
                        PxBoxes.box(pose, buffers.getBuffer(PxBoxes.SOLID), PxBoxes.sprite("white_concrete_powder"), x - r, y - r, z - r, x + r, y + r, z + r,
                            0xFF000000 | BrewColors.of(what), light);
                    } else {
                        upright(table, what, x, y, z, 3f, q * 260f + k * 40f, pose, buffers, light);
                    }
                }
            }
        }
    }

    /** What a master's flawless recipes have brought the table (see {@link BrewSeals#adorned}); all of it is out of the way of the work. */
    private static void adornments(PoseStack pose, VertexConsumer vc, int rich, int light) {
        if (rich >= 1) { // herbs hung up to dry under the top, in front of its leg
            herb(pose, vc, 25.4f, 0.9f, 5.4f, 0xFF6E8A4A, 0xFF9A6CC0, light);
            herb(pose, vc, 28.0f, 0.7f, 6.6f, 0xFF7E8E48, 0xFFE0B040, light);
            herb(pose, vc, 30.6f, 1.0f, 5.0f, 0xFF5E8252, 0xFFC85A50, light);
        }
        if (rich >= 2) { // a cloth under the book, hanging over the edge
            TextureAtlasSprite s = PxBoxes.sprite("brew_cloth");
            PoseStack.Pose p = pose.last();
            float x0 = 1.6f;
            float x1 = 11.6f;
            PxBoxes.quad(p, vc, s, x1, 16.06f, -0.22f, x1, 6.06f, -0.22f, x0, 6.06f, -0.22f, x0, 16.06f, -0.22f, 0, 0, 10, 10, WHITE, light, 0, 0, -1);
            PxBoxes.quad(p, vc, s, x0, 16.04f, 6.4f, x0, 16.04f, -0.22f, x1, 16.04f, -0.22f, x1, 16.04f, 6.4f, 0, 10, 10, 6, WHITE, light, 0, 1, 0);
        }
        if (rich >= 3) { // brass on the corners, and a rail along the edges
            TextureAtlasSprite s = PxBoxes.sprite("gold_block");
            int brass = 0xFFD8B888;
            for (int i = 0; i < 4; i++) {
                double x = (i & 1) == 0 ? -0.12 : 32.12;
                double z = (i & 2) == 0 ? -0.12 : 16.12;
                double in = (i & 1) == 0 ? 1 : -1;
                double back = (i & 2) == 0 ? 1 : -1;
                corner(pose, vc, s, x, z, x + in * 2.2, z + back * 0.5, brass, light);
                corner(pose, vc, s, x, z, x + in * 0.5, z + back * 2.2, brass, light);
            }
            PxBoxes.box(pose, vc, s, 2, 12.4, -0.1, 30, 13, 0.1, brass, light);
            PxBoxes.box(pose, vc, s, -0.1, 12.4, 2, 0.1, 13, 14, brass, light);
            PxBoxes.box(pose, vc, s, 31.9, 12.4, 2, 32.1, 13, 14, brass, light);
        }
    }

    /** The plate of the ethers right of the medallions: a shining stone for each that a master at this table knows through and through. */
    private static void stones(PoseStack pose, VertexConsumer vc, int stones, float time, int light) {
        if (stones == 0) {
            return;
        }
        PxBoxes.box(pose, vc, PxBoxes.sprite("brew_copper"), 24.5, 13.25, -0.22, 29.7, 15.75, 0, WHITE, light);
        TextureAtlasSprite s = PxBoxes.sprite("white_concrete");
        for (Ether e : Ether.values()) {
            int n = e.ordinal();
            double x = n < 5 ? 25.1 + n : 25.6 + (n - 5); // five above, four below, as a honeycomb lies
            double y = n < 5 ? 15.05 : 13.95;
            PxBoxes.box(pose, vc, s, x - 0.42, y - 0.42, -0.26, x + 0.42, y + 0.42, -0.2, 0xFF3A2218, light);
            if ((stones & 1 << n) != 0) {
                float beat = 0.5f + 0.5f * Mth.sin(time * 0.06f + n * 1.7f);
                PxBoxes.box(pose, vc, s, x - 0.34, y - 0.34, -0.42, x + 0.34, y + 0.34, -0.2, PxBoxes.mix(ether(e, 0.15f), ether(e, 0.55f), beat), LightTexture.FULL_BRIGHT);
                PxBoxes.box(pose, vc, s, x - 0.02, y + 0.04, -0.46, x + 0.24, y + 0.26, -0.4, 0xFF000000 | e.core(), LightTexture.FULL_BRIGHT);
            }
        }
    }

    private static int ether(Ether e, float light) {
        return PxBoxes.mix(e.color(), e.core(), light);
    }

    private static void corner(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, double x0, double z0, double x1, double z1, int argb, int light) {
        PxBoxes.box(pose, vc, s, Math.min(x0, x1), 12.1, Math.min(z0, z1), Math.max(x0, x1), 16.1, Math.max(z0, z1), argb, light);
    }

    /** A bunch of herbs hanging head down. */
    private static void herb(PoseStack pose, VertexConsumer vc, float x, float z, float length, int stalks, int flowers, int light) {
        TextureAtlasSprite leaf = PxBoxes.sprite("moss_block");
        TextureAtlasSprite twine = PxBoxes.sprite("stripped_oak_log");
        float top = 12f;
        PxBoxes.box(pose, vc, twine, x - 0.15, top - 0.9, z - 0.15, x + 0.15, top, z + 0.15, 0xFFB89868, light);
        PxBoxes.box(pose, vc, leaf, x - 0.35, top - 2.2, z - 0.35, x + 0.35, top - 0.7, z + 0.35, stalks, light);
        PxBoxes.box(pose, vc, twine, x - 0.45, top - 1.8, z - 0.45, x + 0.45, top - 1.3, z + 0.45, 0xFFD8B888, light);
        for (int i = 0; i < 4; i++) { // the stalks spread a little, each to its own length
            float dx = (i & 1) == 0 ? -0.5f : 0.5f;
            float dz = (i & 2) == 0 ? -0.35f : 0.35f;
            float end = top - length + 0.7f * (i * 2 % 3);
            PxBoxes.box(pose, vc, leaf, x + dx - 0.2, end, z + dz - 0.2, x + dx + 0.2, top - 2, z + dz + 0.2, PxBoxes.mix(stalks, 0, 0.06f * i), light);
            PxBoxes.box(pose, vc, PxBoxes.sprite("white_wool"), x + dx - 0.4, end - 0.7, z + dz - 0.4, x + dx + 0.4, end + 0.5, z + dz + 0.4,
                PxBoxes.mix(flowers, i % 2 == 0 ? 0xFFFFFF : 0, 0.12f), light);
        }
    }

    /** The board the bowls stand on; as deep as there are rows. */
    private static void board(PoseStack pose, VertexConsumer vc, int bowls, int light) {
        float deep = bowls > 2 ? 9.4f : 5.5f;
        TextureAtlasSprite wood = PxBoxes.sprite("stripped_oak_log");
        PxBoxes.box(pose, vc, wood, 24.7, 16, 1.3, 31.4, 16.4, deep, 0xFFE8D8C0, light);
        PxBoxes.box(pose, vc, wood, 24.4, 16, 1.7, 24.7, 16.4, deep - 0.4, 0xFFD0B898, light);
        PxBoxes.box(pose, vc, wood, 31.4, 16, 1.7, 31.7, 16.4, deep - 0.4, 0xFFD0B898, light);
    }

    /** A little wooden bowl with an ingredient in it: a heap of powder, or the thing itself; empty bottles stand by themselves. */
    private static void bowl(AlchemyTableBlockEntity table, ItemStack what, int i, float hop, int count, PoseStack pose, MultiBufferSource buffers,
                             int light, int itsLight) {
        float x = BrewEffects.laidX(i);
        float z = BrewEffects.laidZ(i);
        if (what.is(net.minecraft.world.item.Items.GLASS_BOTTLE)) {
            VertexConsumer clear = buffers.getBuffer(PxBoxes.CLEAR);
            for (int k = 0; k < Math.min(3, count); k++) {
                pose.pushPose();
                pose.translate(x + (k == 0 ? 0f : k == 1 ? 1.1f : -1.1f), 0.4f, z + (k == 0 ? -0.8f : 0.8f) - BrewEffects.BOTTLE_Z);
                pose.scale(0.92f, 1f, 1f);
                bottle(pose, clear, 0f, 0f, false, 0, false, light);
                pose.popPose();
            }
            return;
        }
        VertexConsumer vc = buffers.getBuffer(PxBoxes.SOLID);
        TextureAtlasSprite wood = PxBoxes.sprite("stripped_spruce_log");
        pose.pushPose();
        pose.translate(x, 16.4f, z);
        PxBoxes.box(pose, vc, wood, -1, 0, -1, 1, 0.35, 1, 0xFFC8A888, light);
        PxBoxes.box(pose, vc, wood, -1.15, 0.35, -1.15, 1.15, 0.5, 1.15, 0xFFA88868, light);
        for (int side = -1; side <= 1; side += 2) {
            PxBoxes.box(pose, vc, wood, -1.15, 0.35, Math.min(side * 1.15, side * 1.5), 1.15, 1.35, Math.max(side * 1.15, side * 1.5), 0xFFF0D8B8, light);
            PxBoxes.box(pose, vc, wood, Math.min(side * 1.15, side * 1.5), 0.35, -1.15, Math.max(side * 1.15, side * 1.5), 1.35, 1.15, 0xFFE0C4A0, light);
        }
        if (!what.isEmpty() && powdery(what)) {
            TextureAtlasSprite dust = PxBoxes.sprite("white_concrete_powder");
            int c = 0xFF000000 | BrewColors.of(what);
            float up = 0.95f + 0.12f * Math.min(4, count) + hop * 0.4f;
            PxBoxes.box(pose, vc, dust, -1.15, 0.5, -1.15, 1.15, up, 1.15, PxBoxes.mix(c, 0, 0.10f), itsLight);
            PxBoxes.box(pose, vc, dust, -0.8, up, -0.75, 0.75, up + 0.4, 0.8, c, itsLight);
            PxBoxes.box(pose, vc, dust, -0.4, up + 0.4, -0.45, 0.45, up + 0.75, 0.4, PxBoxes.mix(c, 0xFFFFFF, 0.14f), itsLight);
        } else if (!what.isEmpty()) {
            int shown = count >= 4 ? 3 : Math.min(2, count);
            for (int k = shown - 1; k >= 0; k--) {
                upright(table, what, (k == 0 ? 0f : k == 1 ? 0.7f : -0.75f) * (shown == 1 ? 0 : 1) - (shown == 2 && k == 0 ? 0.35f : 0f),
                    0.45f + hop, k * 0.55f - 0.15f, shown > 1 ? 2.9f : 3.4f, 0f, pose, buffers, itsLight);
            }
        }
        pose.popPose();
    }

    /** What is ground is shown as a heap in its colour, not as the sack it is carried in. */
    private static boolean powdery(ItemStack what) {
        if (com.example.mod_template.alchemy.AlchemyContent.isPowder(what.getItem())) {
            return true;
        }
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(what.getItem()).getPath();
        return id.endsWith("_dust") || id.endsWith("_powder") || id.equals("redstone") || id.equals("sugar") || id.equals("gunpowder") || id.equals("bone_meal");
    }

    /** A thing standing up and leaning back a little, its face to the brewer; {@code y} is its foot. */
    private static void upright(AlchemyTableBlockEntity table, ItemStack stack, float x, float y, float z, float size, float tumble, PoseStack pose,
                                MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(x, y + size * 0.46f, z);
        pose.mulPose(Axis.XP.rotationDegrees(24f + tumble));
        pose.scale(size, size, size);
        // an item in a frame looks to the south; the brewer stands to the north of the table's own front
        pose.mulPose(Axis.YP.rotationDegrees(FIXED_TURN));
        Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY,
            pose, buffers, table.getLevel(), 0);
        pose.popPose();
    }

    private static final float FIXED_TURN = 0f;

    // -------------------------------------------------------------------------------------------------------- the book

    /** The open pages, written by hand: what is being made on one, the step to do now on the other; a page turns with every step. */
    private static void book(AlchemyTableBlockEntity table, HandBrew h, BrewEffects fx, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        ItemStack made = BrewClient.made(table);
        boolean finished = made.isEmpty() && !table.getItem(4).isEmpty();
        if (finished) { // the page stays open at what has just been made
            made = table.getItem(4);
        }
        pose.pushPose();
        pose.translate(6.6, 17.12, 4.1);
        pose.mulPose(Axis.YP.rotationDegrees(-22.5f));
        // the brewer stands at z 0: the page reads the right way up from there, its left page is on the +x side
        float left = 3.35f;
        float gap = 0.55f;
        if (made.isEmpty()) {
            Sketch.writing(pose, buffers, left, gap, 2.1f, 8, 3, light);
            Sketch.writing(pose, buffers, -gap, -left, 2.1f, 6, 5, light);
        } else {
            int seed = made.getItem().hashCode();
            Sketch.heading(pose, buffers, left, gap, 2.35f, light);
            Sketch.item(pose, buffers, made, (left + gap) / 2, 0.45f, 2.7f, light);
            Sketch.writing(pose, buffers, left, gap, -1.35f, 3, seed, light);
            if (finished || table.brewing() != null) {
                seal(table, finished, partial, pose, buffers, light);
            }
            ResourceLocation step = BrewClient.stepPicture(h);
            if (step != null) {
                Sketch.picture(pose, buffers, step, -(left + gap) / 2, 0.95f, 2.6f, light);
                Sketch.writing(pose, buffers, -gap, -left, -0.85f, 4, seed + h.turn() * 7 + h.phase().ordinal(), light);
            } else {
                int rows = 0; // what goes into it, one under the other
                for (int i = 0; i < 4 && rows < 3; i++) {
                    ItemStack in = table.getItem(i);
                    if (!in.isEmpty()) {
                        float z = 1.75f - rows * 1.65f;
                        Sketch.item(pose, buffers, in, -gap - 0.65f, z, 1.35f, light);
                        Sketch.writing(pose, buffers, -gap - 1.55f, -left, z + 0.26f, 2, seed + i, light);
                        rows++;
                    }
                }
                if (rows == 0) {
                    Sketch.writing(pose, buffers, -gap, -left, 2.1f, 7, seed, light);
                }
            }
        }
        float turning = fx.page.at(partial) % 1f;
        if (h != null && turning > 0.04f && turning < 0.96f) {
            TextureAtlasSprite paper = PxBoxes.sprite("quartz_block_side");
            pose.mulPose(Axis.ZP.rotationDegrees(180f - 180f * turning));
            PxBoxes.box(pose, buffers.getBuffer(PxBoxes.SOLID), paper, 0, 0.02, -3, 3.7, 0.12, 3, WHITE, light);
        }
        pose.popPose();
    }

    /** The seal the recipe has in its brewer's book; a new one is pressed into the page before their eyes. */
    private static void seal(AlchemyTableBlockEntity table, boolean finished, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        if (table.seal() <= 0) {
            return;
        }
        float fall = finished && table.stamped() ? (table.sinceFinished() + partial - BrewEffects.STAMP + 6) / 6f : 1f;
        if (fall <= 0f) {
            return;
        }
        float left = 1f - Math.min(1f, fall * fall);
        pose.pushPose();
        pose.translate(1.3f, 0.02f + 5f * left, -2.1f);
        pose.mulPose(Axis.YP.rotationDegrees(14f + 40f * left));
        Sketch.picture(pose, buffers, BrewClient.picture("seal_" + Math.min(BrewSeals.GOLDEN, table.seal())), 0f, 0f, 1.9f + left, WHITE, light);
        pose.popPose();
    }

    // ------------------------------------------------------------------------------------------------------------------

    static float ease(float p) {
        float c = Mth.clamp(p, 0f, 1f);
        return c * c * (3f - 2f * c);
    }

    private static float hash(int i, int salt) {
        int x = i * 0x27D4EB2D + salt * 0x165667B1;
        x ^= x >>> 15;
        x *= 0x85EBCA6B;
        x ^= x >>> 13;
        return (x & 0xFFFF) / 65535f;
    }

    /** For the picking and the outline: what can be aimed at, in the world. */
    public static AABB bounds(AlchemyTableBlockEntity table, BrewParts part) {
        return part.inWorld(table.getBlockPos(), table.getBlockState().getValue(AlchemyTableBlock.FACING));
    }
}
