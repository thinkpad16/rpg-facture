package com.example.mod_template.client;

import com.example.mod_template.net.ReedHarvestPayload;
import com.example.mod_template.reed.ReedMinigameLogic;
import com.example.mod_template.reed.RpgReedBlock;
import com.example.mod_template.reed.RpgReedBlockEntity;
import com.example.mod_template.reed.RpgReedTier;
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
 * Intercepts LMB and non-block RMB clicks on either half of a 2-block tall {@link RpgReedBlock} cattail clump
 * (Shift bypasses to normal breaking). Routes clicks cleanly to the {@code LOWER} root {@link RpgReedBlockEntity}.
 */
public final class ReedMinigameClientHandler {

    private ReedMinigameClientHandler() { }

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
        if (!(state.getBlock() instanceof RpgReedBlock)) {
            return InteractionResult.PASS;
        }

        BlockPos basePos = RpgReedBlock.basePos(pos, state);
        if (!(world.getBlockEntity(basePos) instanceof RpgReedBlockEntity be)) {
            return InteractionResult.PASS;
        }
        if (be.isOnCooldown()) {
            return InteractionResult.SUCCESS;
        }

        RpgReedTier tier = be.getTier();
        int variant = be.getVariant();
        int cuts = be.cutsLanded();
        float animTicks = be.interpolatedAnimTicks(0.5f);
        boolean nightOrRain = be.isNightOrRain();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();

        Vec3 bestHitWorld = null;
        double bestDistSqr = Double.MAX_VALUE;

        // 1. Check saw-sedge thorn trap first on Russet Bulrush
        if (tier.mechanic() == RpgReedTier.ReedMechanic.BRAMBLE_TRIM) {
            Vec3 thorn = ReedMinigameLogic.bulrushThornTrapWorld(basePos, variant, cuts, animTicks);
            Vec3 hit = ReedMinigameLogic.raySphereHit(eye, look, thorn, 0.165, 7.5);
            if (hit != null) {
                bestDistSqr = eye.distanceToSqr(hit);
                bestHitWorld = thorn;
            }
        }

        // 2. Check active cattail / plume / bulrush / lantern husk node (10% visibility margin)
        Vec3 node = ReedMinigameLogic.nodeWorldPos(tier, basePos, variant, cuts, animTicks);
        Vec3 nodeHit = ReedMinigameLogic.raySphereHit(eye, look, node, 0.38, 7.5);
        if (nodeHit != null) {
            double d2 = eye.distanceToSqr(nodeHit);
            if (d2 < bestDistSqr) {
                bestDistSqr = d2;
                bestHitWorld = nodeHit;
            }
        }

        // 3. On Lantern Reed, allow clicking directly on the orbiting warm firefly mote
        if (tier.mechanic() == RpgReedTier.ReedMechanic.FIREFLY_CONVERGENCE) {
            Vec3 fly = ReedMinigameLogic.lanternFireflyWorld(basePos, variant, cuts, animTicks, nightOrRain);
            Vec3 flyHit = ReedMinigameLogic.raySphereHit(eye, look, fly, 0.28, 7.5);
            if (flyHit != null && eye.distanceToSqr(flyHit) < bestDistSqr) {
                bestHitWorld = flyHit;
            }
        }

        if (bestHitWorld == null) {
            double distToNode = Math.max(0.5, Math.min(7.5, eye.distanceTo(node)));
            bestHitWorld = eye.add(look.scale(distToNode));
        }

        float relX = (float) (bestHitWorld.x - basePos.getX());
        float relY = (float) (bestHitWorld.y - basePos.getY());
        float relZ = (float) (bestHitWorld.z - basePos.getZ());
        ClientPlayNetworking.send(new ReedHarvestPayload(basePos, relX, relY, relZ));
        player.swing(InteractionHand.MAIN_HAND);
        player.resetAttackStrengthTicker();
        return InteractionResult.SUCCESS;
    }
}
