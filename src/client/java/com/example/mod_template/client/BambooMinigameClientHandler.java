package com.example.mod_template.client;

import com.example.mod_template.bamboo.BambooMinigameLogic;
import com.example.mod_template.bamboo.BambooStalk;
import com.example.mod_template.bamboo.RpgBambooBlock;
import com.example.mod_template.bamboo.RpgBambooBlockEntity;
import com.example.mod_template.bamboo.RpgBambooTier;
import com.example.mod_template.net.BambooHarvestPayload;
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
 * Intercepts left-clicks (LMB) and non-block right-clicks (RMB) on any segment of an
 * {@link RpgBambooBlock} stalk to slice the active vertical joint ring (Shift bypasses to normal breaking).
 */
public final class BambooMinigameClientHandler {

    private BambooMinigameClientHandler() { }

    public static void register() {
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) ->
            tryCutClick(player, world, hand, pos, false)
        );
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) ->
            tryCutClick(player, world, hand, hitResult.getBlockPos(), true)
        );
    }

    private static InteractionResult tryCutClick(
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
        if (!(state.getBlock() instanceof RpgBambooBlock)) {
            return InteractionResult.PASS;
        }
        if (!(world.getBlockEntity(pos) instanceof RpgBambooBlockEntity clickedBe)) {
            return InteractionResult.PASS;
        }

        BambooStalk stalk = clickedBe.discoverStalk();
        RpgBambooBlockEntity baseBe = (world.getBlockEntity(stalk.basePos()) instanceof RpgBambooBlockEntity b) ? b : clickedBe;
        if (baseBe.isOnCooldown()) {
            return InteractionResult.SUCCESS;
        }

        RpgBambooTier tier = stalk.tier();
        int cuts = baseBe.cutsLanded();
        float animTicks = baseBe.interpolatedAnimTicks(0.5f);
        boolean nightOrRain = baseBe.isNightOrRain();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();

        Vec3 bestHitWorld = null;
        double bestDistSqr = Double.MAX_VALUE;

        // 1. Check orbiting crimson thorn-knots first (Amber Cane)
        for (Vec3 knot : BambooMinigameLogic.thornKnotWorlds(stalk, cuts, animTicks)) {
            Vec3 hit = BambooMinigameLogic.raySphereHit(eye, look, knot, 0.175, 7.5);
            if (hit != null) {
                double d2 = eye.distanceToSqr(hit);
                if (d2 < bestDistSqr) {
                    bestDistSqr = d2;
                    bestHitWorld = knot;
                }
            }
        }

        // 2. Check active horizontal bamboo joint target sphere
        Vec3 jointCenter = BambooMinigameLogic.activeJointCenter(stalk, cuts);
        Vec3 jointHit = BambooMinigameLogic.raySphereHit(eye, look, jointCenter, BambooMinigameLogic.RING_RADIUS + tier.hitRadiusBlocks() * 0.65, 7.5);
        if (jointHit != null) {
            double d2 = eye.distanceToSqr(jointHit);
            if (d2 < bestDistSqr) {
                bestDistSqr = d2;
                bestHitWorld = jointHit;
            }
        }

        // 3. Check Mist Bamboo gliding sap ring OR Moon Bamboo helical spirit wisp
        if (tier.mechanic() == RpgBambooTier.BambooMechanic.SLIDING_SAP_RING) {
            Vec3 ringCenter = new Vec3(jointCenter.x, BambooMinigameLogic.slidingRingWorldY(stalk, animTicks, cuts), jointCenter.z);
            Vec3 ringHit = BambooMinigameLogic.raySphereHit(eye, look, ringCenter, BambooMinigameLogic.RING_RADIUS + 0.14, 7.5);
            if (ringHit != null) {
                double d2 = eye.distanceToSqr(ringHit);
                if (d2 < bestDistSqr) {
                    bestDistSqr = d2;
                    bestHitWorld = ringHit;
                }
            }
        } else if (tier.mechanic() == RpgBambooTier.BambooMechanic.SPIRAL_SPIRIT) {
            Vec3 wispCenter = BambooMinigameLogic.spiralWispWorld(stalk, cuts, animTicks, nightOrRain);
            Vec3 wispHit = BambooMinigameLogic.raySphereHit(eye, look, wispCenter, 0.22, 7.5);
            if (wispHit != null) {
                double d2 = eye.distanceToSqr(wispHit);
                if (d2 < bestDistSqr) {
                    bestDistSqr = d2;
                    bestHitWorld = wispHit;
                }
            }
        }

        // 4. Fallback: project look ray onto the bamboo stalk's vertical center axis!
        if (bestHitWorld == null) {
            Vec3 stalkAxis = new Vec3(stalk.basePos().getX() + 0.5, pos.getY() + 0.5, stalk.basePos().getZ() + 0.5);
            double t = stalkAxis.subtract(eye).dot(look);
            if (t > 0.0 && t <= 7.5) {
                bestHitWorld = eye.add(look.scale(t));
            } else {
                bestHitWorld = stalkAxis;
            }
        }

        float relX = (float) (bestHitWorld.x - pos.getX());
        float relY = (float) (bestHitWorld.y - pos.getY());
        float relZ = (float) (bestHitWorld.z - pos.getZ());
        ClientPlayNetworking.send(new BambooHarvestPayload(pos, relX, relY, relZ));
        player.swing(InteractionHand.MAIN_HAND);
        player.resetAttackStrengthTicker();
        return InteractionResult.SUCCESS;
    }
}
