package com.example.mod_template.client;

import com.example.mod_template.net.ResinHarvestPayload;
import com.example.mod_template.resin.ResinMinigameLogic;
import com.example.mod_template.resin.RpgResinBlock;
import com.example.mod_template.resin.RpgResinBlockEntity;
import com.example.mod_template.resin.RpgResinTier;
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

/**
 * Intercepts LMB and non-block RMB clicks on {@link RpgResinBlock} pockets (Shift bypasses to normal breaking).
 */
public final class ResinMinigameClientHandler {

    private ResinMinigameClientHandler() { }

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
        if (!(state.getBlock() instanceof RpgResinBlock)) {
            return InteractionResult.PASS;
        }
        if (!(world.getBlockEntity(pos) instanceof RpgResinBlockEntity be)) {
            return InteractionResult.PASS;
        }
        if (be.isOnCooldown()) {
            return InteractionResult.SUCCESS;
        }

        RpgResinTier tier = be.getTier();
        Direction facing = be.getFacing();
        int cuts = be.cutsLanded();
        float animTicks = be.interpolatedAnimTicks(0.5f);
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();

        Vec3 bestHitWorld = null;
        double bestDistSqr = Double.MAX_VALUE;

        // 1. Check charred crust trap first on Crimson Gum
        if (tier.mechanic() == RpgResinTier.ResinMechanic.PUDDLE_RIPPLE) {
            Vec3 trap = ResinMinigameLogic.crimsonCrustTrapWorld(pos, facing, animTicks, cuts);
            Vec3 hit = ResinMinigameLogic.raySphereHit(eye, look, trap, 0.165, 7.5);
            if (hit != null) {
                bestDistSqr = eye.distanceToSqr(hit);
                bestHitWorld = trap;
            }
        }

        // 2. Check main resin pocket, drip lip, falling sap stream, aether wisp, and ground puddle
        double dropH = Math.max(0.0, be.findDropHeightBlocks());
        Vec3 pocket = ResinMinigameLogic.pocketCenterWorld(pos, facing);
        Vec3 lip = ResinMinigameLogic.dripLipWorld(pos, facing);
        Vec3[] targets = switch (tier.mechanic()) {
            case DRIP_INTERCEPT -> new Vec3[] {
                pocket, lip,
                new Vec3(lip.x, ResinMinigameLogic.birchCatchY(pos, dropH, cuts), lip.z),
                ResinMinigameLogic.birchFallingDropWorld(pos, facing, dropH, animTicks, cuts)
            };
            case DUAL_STREAM_HARMONY -> new Vec3[] {
                pocket, lip,
                ResinMinigameLogic.aetherRisingWispWorld(pos, facing, dropH, animTicks, cuts, be.isNightOrRain()),
                ResinMinigameLogic.puddleCenterWorld(pos, facing, dropH)
            };
            default -> new Vec3[] { pocket, lip, ResinMinigameLogic.puddleCenterWorld(pos, facing, dropH) };
        };
        for (Vec3 t : targets) {
            Vec3 hit = ResinMinigameLogic.raySphereHit(eye, look, t, 0.40, 7.5);
            if (hit != null) {
                double d2 = eye.distanceToSqr(hit);
                if (d2 < bestDistSqr) {
                    bestDistSqr = d2;
                    bestHitWorld = hit;
                }
            }
        }

        if (bestHitWorld == null) {
            double distToPocket = Math.max(0.5, Math.min(7.5, eye.distanceTo(pocket)));
            bestHitWorld = eye.add(look.scale(distToPocket));
        }

        float relX = (float) (bestHitWorld.x - pos.getX());
        float relY = (float) (bestHitWorld.y - pos.getY());
        float relZ = (float) (bestHitWorld.z - pos.getZ());
        ClientPlayNetworking.send(new ResinHarvestPayload(pos, relX, relY, relZ));
        player.swing(InteractionHand.MAIN_HAND);
        player.resetAttackStrengthTicker();
        return InteractionResult.SUCCESS;
    }
}
