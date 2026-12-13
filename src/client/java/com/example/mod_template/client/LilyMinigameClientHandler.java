package com.example.mod_template.client;

import com.example.mod_template.lily.LilyMinigameLogic;
import com.example.mod_template.lily.RpgLilyBlock;
import com.example.mod_template.lily.RpgLilyBlockEntity;
import com.example.mod_template.lily.RpgLilyTier;
import com.example.mod_template.net.LilyHarvestPayload;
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
 * Intercepts LMB and non-block RMB clicks on floating {@link RpgLilyBlock} water lilies
 * (Shift bypasses to normal breaking).
 */
public final class LilyMinigameClientHandler {

    private LilyMinigameClientHandler() { }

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
        if (!(state.getBlock() instanceof RpgLilyBlock)) {
            return InteractionResult.PASS;
        }
        if (!(world.getBlockEntity(pos) instanceof RpgLilyBlockEntity be)) {
            return InteractionResult.PASS;
        }
        if (be.isOnCooldown()) {
            return InteractionResult.SUCCESS;
        }

        RpgLilyTier tier = be.getTier();
        Direction facing = be.getFacing();
        int variant = be.getVariant();
        int cuts = be.cutsLanded();
        float animTicks = be.interpolatedAnimTicks(0.5f);
        boolean nightOrRain = be.isNightOrRain();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();

        Vec3 bestHitWorld = null;
        double bestDistSqr = Double.MAX_VALUE;

        // 1. Check skittering pond-beetle trap first on Golden Spatterdock
        if (tier.mechanic() == RpgLilyTier.LilyMechanic.WATER_STRIDER_DODGE) {
            Vec3 beetle = LilyMinigameLogic.spatterdockBeetleWorld(pos, facing, variant, cuts, animTicks);
            Vec3 hit = LilyMinigameLogic.raySphereHit(eye, look, beetle, 0.165, 7.5);
            if (hit != null) {
                bestDistSqr = eye.distanceToSqr(hit);
                bestHitWorld = beetle;
            }
        }

        // 2. Check active water lily blossom center
        Vec3 flower = LilyMinigameLogic.flowerCenterWorld(tier, pos, facing, variant, cuts);
        Vec3 flowerHit = LilyMinigameLogic.raySphereHit(eye, look, flower, 0.34, 7.5);
        if (flowerHit != null) {
            double d2 = eye.distanceToSqr(flowerHit);
            if (d2 < bestDistSqr) {
                bestDistSqr = d2;
                bestHitWorld = flowerHit;
            }
        }

        // 3. On Moondew Lily, also accept clicking the drifting moon-dew pearl mote
        if (tier.mechanic() == RpgLilyTier.LilyMechanic.MOONDEW_DRIFT) {
            Vec3 orb = LilyMinigameLogic.moondewOrbWorld(pos, facing, variant, cuts, animTicks, nightOrRain);
            Vec3 orbHit = LilyMinigameLogic.raySphereHit(eye, look, orb, 0.24, 7.5);
            if (orbHit != null && eye.distanceToSqr(orbHit) < bestDistSqr) {
                bestHitWorld = orbHit;
            }
        }

        if (bestHitWorld == null) {
            bestHitWorld = flower;
        }

        float relX = (float) (bestHitWorld.x - pos.getX());
        float relY = (float) (bestHitWorld.y - pos.getY());
        float relZ = (float) (bestHitWorld.z - pos.getZ());
        ClientPlayNetworking.send(new LilyHarvestPayload(pos, relX, relY, relZ));
        player.swing(InteractionHand.MAIN_HAND);
        player.resetAttackStrengthTicker();
        return InteractionResult.SUCCESS;
    }
}
