package com.example.mod_template.client.alchemy;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.AlchemyStationBlock;
import com.example.mod_template.alchemy.brew.BrewEffects;
import com.example.mod_template.alchemy.brew.BrewNet;
import com.example.mod_template.alchemy.brew.BrewParts;
import com.example.mod_template.alchemy.brew.BrewPlan;
import com.example.mod_template.alchemy.brew.HandBrew;
import com.example.mod_template.alchemy.brew.Temper;
import com.example.mod_template.alchemy.ether.Ether;
import com.example.mod_template.client.profession.ProfessionUiPrefs;
import com.example.mod_template.client.render.AlchemyTableRenderer;
import com.example.mod_template.client.render.RimLight;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.ledok.potions_ld.blocks.AlchemyTableBlock;
import net.ledok.potions_ld.blocks.entity.AlchemyTableBlockEntity;
import net.ledok.potions_ld.blocks.entity.BlockEntityTypeRegistry;
import net.ledok.potions_ld.recipe.PotionBrewingRecipe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The alchemy table in the player's hands: aiming at the things on it, holding the pot while it pours, and what floats
 * over the pot (the next step as a picture, the fire, a word on how the last one went).
 */
public final class BrewClient {

    /** The use button has been up since the last click on a table: a held button is one click, not many. */
    private static boolean armed = true;
    private static boolean released;

    private BrewClient() {
    }

    public static void register() {
        BlockEntityRenderers.register(BlockEntityTypeRegistry.ALCHEMY_TABLE, AlchemyTableRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(BrewNet.OpenBook.TYPE, (payload, context) ->
            context.client().execute(() -> BrewBookScreen.open(payload)));
        ClientPlayNetworking.registerGlobalReceiver(BrewNet.Rules.TYPE, (payload, context) ->
            context.client().execute(() -> com.example.mod_template.alchemy.formula.ElixirRules.set(payload.strength(), payload.minutes())));
        ClientTickEvents.END_CLIENT_TICK.register(BrewClient::tick);
        ResourceLocation first = ModTemplate.id("one_click"); // before the click is taken by anyone else
        UseBlockCallback.EVENT.addPhaseOrdering(first, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(first, (player, world, hand, hit) -> {
            if (!world.isClientSide || player.isShiftKeyDown() && !player.getMainHandItem().isEmpty() || !byHand(world.getBlockState(hit.getBlockPos()))) {
                return InteractionResult.PASS;
            }
            if (!armed) {
                return InteractionResult.FAIL;
            }
            armed = false;
            return InteractionResult.PASS;
        });
        WorldRenderEvents.BLOCK_OUTLINE.register((context, outline) -> {
            Minecraft mc = Minecraft.getInstance();
            Aim aim = aim(mc, mc.hitResult);
            if (aim == null || aim.part() == BrewParts.TABLE || aim.part() == BrewParts.UPGRADES && aim.medal() < 0
                || context.consumers() == null) {
                return true;
            }
            if (aim.table().hand() != null && aim.part() == BrewParts.POT) {
                return false; // the brew itself is to be seen, not lines round it
            }
            Vec3 cam = context.camera().getPosition();
            float m = BrewParts.medal(Math.max(0, aim.medal()));
            AABB box = aim.medal() >= 0
                ? new AABB(BrewParts.toWorld(m - 1.7, 12.35, -0.4, aim.main(), aim.facing()), BrewParts.toWorld(m + 1.7, 15.75, 0, aim.main(), aim.facing()))
                : aim.part() == BrewParts.BELLOWS
                ? new AABB(BrewParts.toWorld(16.6, 0, -4.2, aim.main(), aim.facing()), BrewParts.toWorld(23.4, 7.6, 4.6, aim.main(), aim.facing()))
                : aim.part().inWorld(aim.main(), aim.facing());
            LevelRenderer.renderLineBox(context.matrixStack(), context.consumers().getBuffer(RenderType.lines()),
                box.move(-cam.x, -cam.y, -cam.z), 0f, 0f, 0f, 0.4f);
            return false;
        });
    }

    private static boolean byHand(BlockState state) {
        return state.getBlock() instanceof AlchemyTableBlock || state.getBlock() instanceof AlchemyStationBlock;
    }

    // ------------------------------------------------------------------------------------------------------- aiming

    /** The thing of a table under the crosshair. */
    public record Aim(AlchemyTableBlockEntity table, BlockPos main, Direction facing, BrewParts part, Vec3 at) {

        /** The upgrade's medallion looked at (0..2), -1 for none. */
        public int medal() {
            int i = BrewParts.medalAt(at.x);
            return part == BrewParts.UPGRADES && table.upgraded(i) ? i : -1;
        }
    }

    @Nullable
    public static Aim aim(Minecraft mc, @Nullable HitResult result) {
        if (mc.level == null || !(result instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        BlockState state = mc.level.getBlockState(hit.getBlockPos());
        AlchemyTableBlockEntity table = AlchemyTableBlock.table(mc.level, hit.getBlockPos(), state);
        if (table == null) {
            return null;
        }
        Direction facing = state.getValue(AlchemyTableBlock.FACING);
        Vec3 at = BrewParts.toModel(hit.getLocation(), table.getBlockPos(), facing);
        return new Aim(table, table.getBlockPos(), facing, BrewParts.at(at), at);
    }

    /**
     * What stands on a table is higher than its block, so the game's own ray often passes over it and finds the wall
     * behind. Here the ray is tried against the things themselves; a hit becomes an ordinary hit on the table's block.
     */
    public static void refine(Minecraft mc, float partial) {
        Entity eyes = mc.getCameraEntity();
        if (mc.level == null || mc.player == null || eyes != mc.player || mc.hitResult == null) {
            return;
        }
        double reach = mc.player.blockInteractionRange();
        Vec3 from = eyes.getEyePosition(partial);
        Vec3 look = eyes.getViewVector(partial);
        double near = mc.hitResult.getType() == HitResult.Type.MISS ? reach : Math.min(reach, mc.hitResult.getLocation().distanceTo(from) + 0.02);
        BlockPos seen = null;
        for (double d = 0.2; d < near + 0.6; d += 0.25) {
            BlockPos at = BlockPos.containing(from.add(look.scale(d)));
            for (int step = 0; step < 6; step++) { // over a table, or in front of it, where the bellows look out
                BlockPos pos = step < 2 ? at.below(step) : at.relative(Direction.from2DDataValue(step - 2));
                BlockState state = mc.level.getBlockState(pos);
                if (!(state.getBlock() instanceof AlchemyTableBlock)) {
                    continue;
                }
                BlockPos main = BrewParts.main(pos, state);
                if (main.equals(seen)) {
                    continue;
                }
                seen = main;
                Direction facing = state.getValue(AlchemyTableBlock.FACING);
                Vec3 best = null;
                for (BrewParts part : BrewParts.STANDING) {
                    Vec3 hit = part.clip(from, from.add(look.scale(reach)), main, facing);
                    if (hit != null && hit.distanceTo(from) <= near && (best == null || hit.distanceTo(from) < best.distanceTo(from))) {
                        best = hit;
                    }
                }
                if (best != null) {
                    BlockPos right = main.relative(facing.getClockWise());
                    BlockPos half = best.distanceToSqr(Vec3.atCenterOf(right)) < best.distanceToSqr(Vec3.atCenterOf(main)) ? right : main;
                    mc.hitResult = new BlockHitResult(best, Direction.UP, half, false);
                    mc.crosshairPickEntity = null;
                    return;
                }
            }
        }
    }

    // ----------------------------------------------------------------------------------------------- the held button

    private static void tick(Minecraft mc) {
        if (!mc.options.keyUse.isDown()) {
            armed = true;
        }
        if (mc.level == null || mc.player == null) {
            return;
        }
        Aim aim = aim(mc, mc.hitResult);
        AlchemyTableBlockEntity table = aim != null ? aim.table() : pouring;
        HandBrew h = table == null ? null : table.hand();
        boolean mine = h != null && h.pouring() && mc.player.getUUID().equals(table.brewerId());
        pouring = mine ? table : null;
        if (!mine) {
            released = false;
        } else if (!mc.options.keyUse.isDown() && !released) {
            released = true;
            ClientPlayNetworking.send(new BrewNet.Release(table.getBlockPos()));
        }
    }

    /** The table whose pot this player holds tilted: looking away does not let go of it. */
    @Nullable
    private static AlchemyTableBlockEntity pouring;

    // -------------------------------------------------------------------------------------------- what is to be shown

    public static boolean hints() {
        return ProfessionUiPrefs.brewHints();
    }

    /** What is being made at this table, or would be made of what lies on it. */
    public static ItemStack made(AlchemyTableBlockEntity table) {
        if (table.brewing() != null) {
            return table.brewing().value().output();
        }
        return output(table, table.offered());
    }

    /** What a recipe of the table makes, by its id. */
    public static ItemStack output(AlchemyTableBlockEntity table, @Nullable ResourceLocation recipe) {
        if (recipe == null || table.getLevel() == null) {
            return ItemStack.EMPTY;
        }
        var known = table.getLevel().getRecipeManager().byKey(recipe);
        if (known.isPresent() && known.get().value() instanceof PotionBrewingRecipe r) {
            return r.output();
        }
        var formula = com.example.mod_template.alchemy.formula.Formula.of(recipe);
        if (formula != null) {
            return formula.recipe().value().output();
        }
        var mix = com.example.mod_template.alchemy.VanillaBrews.byId(table.getLevel(), recipe);
        return mix == null ? ItemStack.EMPTY : mix.value().output();
    }

    public static ResourceLocation picture(String step) {
        return ModTemplate.id("textures/gui/brew/" + step + ".png");
    }

    /** The name of the picture and of the words for what is to be done now; null when nothing is brewed by hand. */
    @Nullable
    public static String step(@Nullable HandBrew h) {
        if (h == null) {
            return null;
        }
        if (h.goldAge() >= 0f && (h.open() == null || h.open().kind() != BrewPlan.Kind.STIR)) {
            return "golden";
        }
        return switch (h.phase()) {
            case FILL -> h.time() < 21 ? null : "throw"; // the jug is still over the pot
            case START, TURN -> "glass";
            case LIFT -> "lift";
            case POUR -> "bottle";
            case RUN -> {
                BrewPlan.Task open = h.open();
                if (open != null) {
                    yield open.kind() == BrewPlan.Kind.THROW ? "throw" : hidden(h) ? "stir_hidden" : open.clockwise(h.strokeIndex()) ? "stir_right" : "stir_left";
                }
                yield h.wantsAir() ? "bellows" : h.vigorous() ? "boil" : "simmer";
            }
            case DONE -> null;
        };
    }

    /** The ether of mystery does not show yet which way the ladle is to go. */
    private static boolean hidden(HandBrew h) {
        return h.plan.temper() == Temper.ARCANE && h.beat(h.strokeIndex()) - h.time() > Temper.VEIL;
    }

    @Nullable
    public static ResourceLocation stepPicture(@Nullable HandBrew h) {
        String step = step(h);
        return step == null ? null : picture(step);
    }

    // -------------------------------------------------------------------------------------------------- over the pot

    /** Drawn after the table itself; the pose stands at the corner of its left block. */
    public static void over(AlchemyTableBlockEntity table, @Nullable HandBrew h, BrewEffects fx, float partial, PoseStack pose, MultiBufferSource buffers) {
        Minecraft mc = Minecraft.getInstance();
        if (h == null || mc.player == null || mc.options.hideGui) {
            return;
        }
        Direction facing = table.getBlockState().getValue(AlchemyTableBlock.FACING);
        Vec3 pot = BrewParts.toWorld(BrewParts.POT_X, 0, BrewParts.POT_Z, BlockPos.ZERO, facing);
        if (mc.player.distanceToSqr(pot.add(Vec3.atLowerCornerOf(table.getBlockPos()))) > 7 * 7) {
            return;
        }
        boolean mine = mc.player.getUUID().equals(table.brewerId());
        if (h.phase() == HandBrew.Phase.RUN && h.open() != null && h.open().kind() == BrewPlan.Kind.STIR) {
            beat(h, fx, partial, facing, pot, pose, buffers);
        }
        float top = fx.potRim() / 16f + 0.48f + fx.lift.at(partial) * 0.42f;
        pose.pushPose();
        pose.translate(pot.x, top, pot.z);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(0.011f, -0.011f, 0.011f);
        float tag = 0f;
        if (hints() && (mine || h.wantsAir())) {
            String step = mine ? step(h) : "bellows";
            tag = panel(h, step, fx, partial, pose, buffers, table);
        }
        // beside the tag, not over it: up there the edge of the screen would cut it off
        BrewPaint.word(h.word(), h.time() + partial - h.wordAt(), tag > 0f ? tag + 5f : 0f, tag > 0f ? 0f : 6f, pose, buffers);
        pose.popPose();
    }

    /** A tag with a sketch of what is to be done now; while the brew only wants watching there is none. Returns half its width. */
    private static float panel(HandBrew h, @Nullable String step, BrewEffects fx, float partial, PoseStack pose, MultiBufferSource buffers,
                              AlchemyTableBlockEntity table) {
        if (step == null || step.equals("simmer") || step.equals("boil")) {
            return 0f;
        }
        boolean second = !step.equals("bellows") && h.wantsAir() && h.phase() == HandBrew.Phase.RUN;
        boolean thing = step.equals("throw");
        BrewPaint.tag(pose, buffers, second || thing ? 23 : 14);
        float x = second || thing ? -20 : -10;
        float beat = 0.8f * Mth.sin((h.time() + partial) * 0.35f);
        BrewPaint.icon(pose, buffers, picture(step), x - beat / 2, -10 - beat / 2, 20 + beat);
        if (thing) {
            ItemStack next = fx.thrown(h.thrown());
            if (!next.isEmpty()) {
                pose.pushPose();
                pose.translate(10, 0, 1);
                pose.scale(17, -17, 0.1f);
                Minecraft.getInstance().getItemRenderer().renderStatic(next, ItemDisplayContext.GUI, LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, pose, buffers, table.getLevel(), 0);
                pose.popPose();
            }
        } else if (second) {
            BrewPaint.icon(pose, buffers, picture("bellows"), 1, -10, 20);
        }
        return second || thing ? 23f : 14f;
    }

    /** A glow runs round the pot's rim the way the ladle is to go; when it has come round, the stroke is due. */
    private static void beat(HandBrew h, BrewEffects fx, float partial, Direction facing, Vec3 pot, PoseStack pose, MultiBufferSource buffers) {
        float left = h.beat(h.strokeIndex()) - h.time() - partial;
        pose.pushPose();
        pose.translate(pot.x, fx.potRim() / 16f, pot.z);
        pose.mulPose(Axis.YP.rotationDegrees(-switch (facing) {
            case EAST -> 90f;
            case SOUTH -> 180f;
            case WEST -> 270f;
            default -> 0f;
        }));
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        Ether ether = h.plan.temper().ether();
        float round = left / h.plan.temper().gap(h.strokeIndex());
        boolean clockwise = h.open().clockwise(h.strokeIndex());
        boolean due = Math.abs(left) <= h.window();
        if (ether == null) {
            RimLight.pot(pose, buffers, round, clockwise, due);
        } else {
            RimLight.ether(pose, buffers, round, clockwise, due && !hidden(h), hidden(h), ether.color(), ether.core());
        }
        pose.popPose();
    }
}
