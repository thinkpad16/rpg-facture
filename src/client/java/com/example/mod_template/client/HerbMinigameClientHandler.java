package com.example.mod_template.client;

import com.example.mod_template.herb.HerbMinigameLogic;
import com.example.mod_template.herb.RpgHerbBlock;
import com.example.mod_template.herb.RpgHerbBlockEntity;
import com.example.mod_template.herb.RpgHerbTier;
import com.example.mod_template.net.HerbHarvestPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Intercepts left-clicks (LMB) AND non-block right-clicks (RMB) on mature {@link RpgHerbBlock}s
 * (both herbs and mushrooms! Shift-click bypasses cleanly to normal breaking).
 */
public final class HerbMinigameClientHandler {

    private HerbMinigameClientHandler() { }

    public static void register() {
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) ->
            tryHarvestClick(player, world, hand, pos, false)
        );
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) ->
            tryHarvestClick(player, world, hand, hitResult.getBlockPos(), true)
        );
    }

    private static InteractionResult tryHarvestClick(
        Player player,
        Level world,
        InteractionHand hand,
        BlockPos pos,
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
        if (!(state.getBlock() instanceof RpgHerbBlock)) {
            return InteractionResult.PASS;
        }
        if (!(world.getBlockEntity(pos) instanceof RpgHerbBlockEntity be)) {
            return InteractionResult.PASS;
        }
        if (be.isRegrowing()) {
            return InteractionResult.SUCCESS;
        }

        RpgHerbTier tier = be.getTier();
        float animTicks = be.interpolatedAnimTicks(0.5f);
        boolean nightOrRain = be.isNightOrRain();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 origin = Vec3.atLowerCornerOf(pos);

        // 1. Check crimson thorn / mold traps first
        Vec3 bestHitWorld = null;
        double bestDistSqr = Double.MAX_VALUE;
        for (Vec3 thornLocal : HerbMinigameLogic.thornTrapLocals(tier, be.cutsLanded(), be.herbSeed(), animTicks)) {
            Vec3 center = origin.add(thornLocal);
            Vec3 hit = HerbMinigameLogic.raySphereHit(eye, look, center, 0.16, 7.5);
            if (hit != null) {
                double d2 = eye.distanceToSqr(hit);
                if (d2 < bestDistSqr) {
                    bestDistSqr = d2;
                    bestHitWorld = center;
                }
            }
        }

        // 2. Check active target node sphere
        Vec3 targetCenter = origin.add(HerbMinigameLogic.activeTargetLocal(tier, be.cutsLanded(), be.herbSeed()));
        Vec3 targetHit = HerbMinigameLogic.raySphereHit(eye, look, targetCenter, tier.hitRadiusBlocks() + 0.04, 7.5);
        if (targetHit != null) {
            double d2 = eye.distanceToSqr(targetHit);
            if (d2 < bestDistSqr) {
                bestDistSqr = d2;
                bestHitWorld = targetHit;
            }
        }

        // 3. Check 3D orbiting cavern spore wisp sphere
        if (tier.mechanic() == RpgHerbTier.HerbMechanic.ORBIT_POLLEN) {
            Vec3 wispCenter = origin.add(HerbMinigameLogic.orbitWispLocal(tier, animTicks, be.cutsLanded(), nightOrRain));
            Vec3 wispHit = HerbMinigameLogic.raySphereHit(eye, look, wispCenter, 0.18, 7.5);
            if (wispHit != null) {
                double d2 = eye.distanceToSqr(wispHit);
                if (d2 < bestDistSqr) {
                    bestDistSqr = d2;
                    bestHitWorld = wispHit;
                }
            }
        }

        // 4. Fallback: project look ray to plant center plane so misses register accurately
        if (bestHitWorld == null) {
            double t = targetCenter.subtract(eye).dot(look);
            if (t > 0.0 && t <= 7.5) {
                bestHitWorld = eye.add(look.scale(t));
            } else {
                bestHitWorld = origin.add(0.5, 0.5, 0.5);
            }
        }

        Vec3 local = bestHitWorld.subtract(origin);
        ClientPlayNetworking.send(new HerbHarvestPayload(pos, (float) local.x, (float) local.y, (float) local.z));
        player.swing(InteractionHand.MAIN_HAND);
        player.resetAttackStrengthTicker();
        return InteractionResult.SUCCESS;
    }
}
