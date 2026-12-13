package com.example.mod_template.client;

import com.example.mod_template.net.OreStrikePayload;
import com.example.mod_template.ore.FissureLayout.SparkSample;
import com.example.mod_template.ore.OreFaceBasis;
import com.example.mod_template.ore.RpgOreBlock;
import com.example.mod_template.ore.RpgOreBlockEntity;
import com.example.mod_template.ore.VeinCluster;
import com.example.mod_template.ore.VeinCluster.SurfaceNode;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Intercepts pickaxe left-clicks on multi-face RPG ore deposits.
 * Tests the player's eye ray first against the active vein spark's plane (guaranteeing 100% reliable
 * hits across flat seams and 90° wall-to-floor corners), then falls back to the closest struck face
 * on the clicked block so misses still register accurately.
 */
public final class OreMinigameClientHandler {

    private OreMinigameClientHandler() { }

    public static void register() {
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            if (!world.isClientSide || hand != InteractionHand.MAIN_HAND) {
                return InteractionResult.PASS;
            }
            if (player.isShiftKeyDown()) {
                return InteractionResult.PASS;
            }
            if (!player.getMainHandItem().is(ItemTags.PICKAXES)) {
                return InteractionResult.PASS;
            }
            BlockState state = world.getBlockState(pos);
            if (!(state.getBlock() instanceof RpgOreBlock oreBlock) || oreBlock.isSingleNode()) {
                return InteractionResult.PASS;
            }

            List<Direction> faces = oreBlock.activeFaces(state);
            if (faces.isEmpty()) {
                return InteractionResult.PASS;
            }

            Vec3 eye = player.getEyePosition();
            Vec3 look = player.getLookAngle();

            // 1. Priority check: intersect eye ray with the active spark's own plane across any vein touching `pos`
            if (world.getBlockEntity(pos) instanceof RpgOreBlockEntity be) {
                for (Direction face : faces) {
                    VeinCluster cluster = be.getClusterForFace(face);
                    if (cluster == null) continue;
                    SurfaceNode ctrl = cluster.controller();
                    if (!(world.getBlockEntity(ctrl.pos()) instanceof RpgOreBlockEntity ctrlBe)) continue;

                    SparkSample sp = ctrlBe.getSparkForControllerFace(ctrl.facing(), 1.0f);
                    OreFaceBasis spBasis = OreFaceBasis.of(sp.facing());
                    float[] aimOnSparkPlane = spBasis.raycastPlaneUnbounded(sp.pos(), eye, look, 8.5, oreBlock.fissurePlaneHeight());
                    if (aimOnSparkPlane != null) {
                        double distPx = Math.hypot(aimOnSparkPlane[0] - sp.u(), aimOnSparkPlane[1] - sp.v());
                        double lockRadius = oreBlock.getTier().hitRadiusPixels() + 0.75;
                        if (distPx <= lockRadius) {
                            ClientPlayNetworking.send(new OreStrikePayload(sp.pos(), sp.facing(), aimOnSparkPlane[0], aimOnSparkPlane[1]));
                            player.swing(InteractionHand.MAIN_HAND);
                            player.resetAttackStrengthTicker();
                            return InteractionResult.SUCCESS;
                        }
                    }
                }
            }

            // 2. Fallback (miss or grazing strike): pick the closest face of `pos` intersected by eye ray
            Direction bestFace = faces.getFirst();
            float bestU = 8.0f;
            float bestV = 8.0f;
            double bestDistSqr = Double.MAX_VALUE;

            double planeH = oreBlock.fissurePlaneHeight();
            for (Direction face : faces) {
                OreFaceBasis basis = OreFaceBasis.of(face);
                float[] hit = basis.raycastPixel(pos, eye, look, 8.0, planeH);
                if (hit != null) {
                    Vec3 hitWorld = basis.toWorld(pos, hit[0], hit[1], planeH);
                    double d2 = eye.distanceToSqr(hitWorld);
                    if (d2 < bestDistSqr) {
                        bestDistSqr = d2;
                        bestFace = face;
                        bestU = hit[0];
                        bestV = hit[1];
                    }
                }
            }

            ClientPlayNetworking.send(new OreStrikePayload(pos, bestFace, bestU, bestV));
            player.swing(InteractionHand.MAIN_HAND);
            player.resetAttackStrengthTicker();
            return InteractionResult.SUCCESS;
        });
    }
}
