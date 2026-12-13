package com.example.mod_template.client;

import com.example.mod_template.moss.MossCluster;
import com.example.mod_template.moss.MossMinigameLogic;
import com.example.mod_template.moss.RpgMossBlock;
import com.example.mod_template.moss.RpgMossBlockEntity;
import com.example.mod_template.moss.RpgMossBlockEntity.MossState;
import com.example.mod_template.moss.RpgMossTier;
import com.example.mod_template.net.MossHarvestPayload;
import com.example.mod_template.ore.OreFaceBasis;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Intercepts left-clicks (LMB) and non-block right-clicks (RMB) on {@link RpgMossBlock} carpets
 * to drive the connected 3D moss harvesting minigame (Shift-click bypasses cleanly to normal breaking).
 */
public final class MossMinigameClientHandler {

    private MossMinigameClientHandler() { }

    public static void register() {
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) ->
            tryHarvestClick(player, world, hand, pos, direction, false)
        );
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) ->
            tryHarvestClick(player, world, hand, hitResult.getBlockPos(), hitResult.getDirection(), true)
        );
    }

    private static InteractionResult tryHarvestClick(
        Player player,
        Level world,
        InteractionHand hand,
        BlockPos pos,
        Direction clickedSide,
        boolean rightClick
    ) {
        if (!world.isClientSide || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (rightClick && player.getMainHandItem().getItem() instanceof BlockItem) {
            return InteractionResult.PASS;
        }
        BlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof RpgMossBlock mossBlock)) {
            return InteractionResult.PASS;
        }
        if (!(world.getBlockEntity(pos) instanceof RpgMossBlockEntity be)) {
            return InteractionResult.PASS;
        }

        List<Direction> faces = mossBlock.activeFaces(state);
        if (faces.isEmpty()) {
            return InteractionResult.PASS;
        }

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Direction face = resolveAimedFace(pos, faces, clickedSide, eye, look);

        MossCluster cluster = be.getClusterForFace(face);
        RpgMossBlockEntity ctrlBe = (world.getBlockEntity(cluster.controllerPos()) instanceof RpgMossBlockEntity c) ? c : be;
        MossState ms = ctrlBe.getStateIfPresent(cluster.controllerFacing());
        if ((ms != null && ms.isOnCooldown()) || (mossBlock.isRegenerating() && state.getValue(RpgMossBlock.DEPLETED))) {
            return InteractionResult.SUCCESS;
        }

        RpgMossTier tier = mossBlock.getTier();
        int cuts = ms != null ? ms.cutsLanded : 0;
        long seed = cluster.clusterSeed();
        float animTicks = ctrlBe.interpolatedAnimTicks(0.5f);
        boolean nightOrRain = ctrlBe.isNightOrRain();

        Vec3 bestHitWorld = null;
        double bestDistSqr = Double.MAX_VALUE;

        // 1. Check crimson dry-blight traps first (Amber Moss)
        for (Vec3 trap : MossMinigameLogic.blightTrapWorlds(cluster, cuts, seed, animTicks)) {
            Vec3 hit = MossMinigameLogic.raySphereHit(eye, look, trap, 0.165, 7.5);
            if (hit != null) {
                double d2 = eye.distanceToSqr(hit);
                if (d2 < bestDistSqr) {
                    bestDistSqr = d2;
                    bestHitWorld = trap;
                }
            }
        }

        // 2. Check active target node sphere on the connected carpet
        Vec3 targetCenter = MossMinigameLogic.activeTargetWorld(cluster, cuts, seed);
        Vec3 targetHit = MossMinigameLogic.raySphereHit(eye, look, targetCenter, tier.hitRadiusBlocks() + 0.04, 7.5);
        if (targetHit != null) {
            double d2 = eye.distanceToSqr(targetHit);
            if (d2 < bestDistSqr) {
                bestDistSqr = d2;
                bestHitWorld = targetHit;
            }
        }

        // 3. Check 3D orbiting starlight wisp sphere
        if (tier.mechanic() == RpgMossTier.MossMechanic.ORBIT_POLLEN) {
            Vec3 wispCenter = MossMinigameLogic.orbitWispWorld(cluster, cuts, seed, animTicks, nightOrRain);
            Vec3 wispHit = MossMinigameLogic.raySphereHit(eye, look, wispCenter, 0.20, 7.5);
            if (wispHit != null) {
                double d2 = eye.distanceToSqr(wispHit);
                if (d2 < bestDistSqr) {
                    bestDistSqr = d2;
                    bestHitWorld = wispHit;
                }
            }
        }

        // 4. Fallback: project onto the aimed moss face plane so off-target clicks register cleanly as misses
        if (bestHitWorld == null) {
            OreFaceBasis basis = OreFaceBasis.of(face);
            float[] uv = basis.raycastPixel(pos, eye, look, 7.5);
            if (uv != null) {
                bestHitWorld = basis.toWorld(pos, uv[0], uv[1], MossMinigameLogic.NODE_HOVER_HEIGHT);
            } else {
                bestHitWorld = basis.toWorld(pos, 8.0, 8.0, MossMinigameLogic.NODE_HOVER_HEIGHT);
            }
        }

        float relX = (float) (bestHitWorld.x - pos.getX());
        float relY = (float) (bestHitWorld.y - pos.getY());
        float relZ = (float) (bestHitWorld.z - pos.getZ());
        ClientPlayNetworking.send(new MossHarvestPayload(pos, face, relX, relY, relZ));
        player.swing(InteractionHand.MAIN_HAND);
        player.resetAttackStrengthTicker();
        return InteractionResult.SUCCESS;
    }

    private static Direction resolveAimedFace(
        BlockPos pos,
        List<Direction> faces,
        Direction clickedSide,
        Vec3 eye,
        Vec3 look
    ) {
        if (faces.size() == 1) {
            return faces.getFirst();
        }
        Direction best = faces.contains(clickedSide) ? clickedSide : faces.getFirst();
        double bestDistSqr = Double.MAX_VALUE;
        for (Direction f : faces) {
            OreFaceBasis basis = OreFaceBasis.of(f);
            float[] uv = basis.raycastPixel(pos, eye, look, 7.5);
            if (uv != null) {
                Vec3 hit = basis.toWorld(pos, uv[0], uv[1], MossMinigameLogic.NODE_HOVER_HEIGHT);
                double d2 = eye.distanceToSqr(hit);
                if (d2 < bestDistSqr) {
                    bestDistSqr = d2;
                    best = f;
                }
            }
        }
        return best;
    }
}
