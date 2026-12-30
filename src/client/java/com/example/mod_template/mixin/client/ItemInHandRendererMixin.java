package com.example.mod_template.mixin.client;

import com.example.mod_template.client.alchemy.WorkHand;
import com.example.mod_template.client.smith.ClientSmith;
import com.example.mod_template.client.smith.ForgeSession;
import com.example.mod_template.client.smith.ForgeVisuals;
import com.example.mod_template.client.smith.SeatSession;
import com.example.mod_template.client.smith.SmithWorldSession;
import com.example.mod_template.forge.ForgeHammerItem;
import com.example.mod_template.forge.ForgeTongsItem;
import com.example.mod_template.jeweler.CutGemItem;
import com.example.mod_template.smith.ForgeOilItem;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.SmithOil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tactile KCD2-inspired first-person smithing hand animations:
 * <ul>
 *   <li>{@link ForgeHammerItem}: smoothly cocks overhead during LMB charge wind-up, trembles subtly if held into
 *       overcharge, and snaps decisively downward on strike recoil;</li>
 *   <li>{@link ForgeTongsItem}: performs a crisp wrist lift &amp; 180° roll when flipping a glowing blank on the anvil.</li>
 * </ul>
 */
@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {

    /**
     * Suppresses vanilla's repetitive left-click punch loop while winding up a charged KCD2 hammer swing so the
     * heavy hammer stays smoothly cocked at the shoulder instead of slapping across the crosshair.
     */
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), ordinal = 2, argsOnly = true)
    private float mod_template$suppressChargeSwing(
        float swingProgress,
        AbstractClientPlayer player,
        float partialTicks,
        float pitch,
        InteractionHand hand,
        float origSwing,
        ItemStack stack
    ) {
        if (SmithWorldSession.isActive()) {
            return 0.0f;
        }
        if (stack.getItem() instanceof ForgeHammerItem
            && (ForgeSession.isHammerCharging() || ForgeSession.hammerWindup(partialTicks) > 0.05f)) {
            return 0.0f;
        }
        return WorkHand.calmed(hand, swingProgress);
    }

    /** And holds nothing meanwhile. */
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack mod_template$freeHand(ItemStack stack, AbstractClientPlayer player, float partialTicks, float pitch, InteractionHand hand) {
        return WorkHand.freed(hand, stack);
    }

    /** An alchemist's hand leans towards the work. */
    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
    private void mod_template$alchemistsHand(AbstractClientPlayer player, float partialTicks, float pitch, InteractionHand hand, float swing,
                                             ItemStack stack, float equipped, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        WorkHand.lean(hand, pose);
    }

    @Inject(
        method = "renderArmWithItem",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
        )
    )
    private void mod_template$smithHandPose(
        AbstractClientPlayer player,
        float partialTicks,
        float pitch,
        InteractionHand hand,
        float swingProgress,
        ItemStack stack,
        float equippedProgress,
        PoseStack poseStack,
        MultiBufferSource buffer,
        int combinedLight,
        CallbackInfo ci
    ) {
        if (stack.isEmpty()) {
            return;
        }
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        float side = arm == HumanoidArm.RIGHT ? 1.0f : -1.0f;
        float t = (player.tickCount + partialTicks) * 0.05f;

        if (stack.getItem() instanceof ForgeHammerItem) {
            float wind = ForgeSession.hammerWindup(partialTicks);
            float over = ForgeSession.hammerOvercharge(partialTicks);
            float rec = ForgeSession.hammerRecoil(partialTicks);
            float seatLift = wind <= 0.004f ? SeatSession.hammerAnticipation(partialTicks) : 0f;
            if (wind > 0.004f || rec > 0.004f || seatLift > 0.004f) {
                float easeW = wind * wind * (3.0f - 2.0f * Math.min(1.0f, wind));
                float shakeX = over > 0.01f ? Mth.sin(t * 48.0f) * 0.012f * over : 0.0f;
                float shakeY = over > 0.01f ? Mth.cos(t * 62.0f) * 0.010f * over : 0.0f;
                // Cock the heavy hammer UP and OUT toward the smith's shoulder so the glowing anvil mark stays 100% clear!
                poseStack.translate(
                    side * (0.19f * easeW + 0.04f * seatLift - 0.05f * rec) + shakeX,
                    0.18f * easeW + 0.07f * seatLift - 0.14f * rec + shakeY,
                    0.04f * easeW - 0.15f * rec
                );
                poseStack.mulPose(Axis.XP.rotationDegrees(24.0f * easeW + 10.0f * seatLift - 46.0f * rec));
                poseStack.mulPose(Axis.ZP.rotationDegrees(side * (-22.0f * easeW - 6.0f * seatLift + 12.0f * rec)));
                poseStack.mulPose(Axis.YP.rotationDegrees(side * (14.0f * easeW - 8.0f * rec)));
            }
            return;
        }

        if (stack.getItem() instanceof ForgeTongsItem) {
            float flip = ForgeSession.tongsFlip(partialTicks);
            if (flip > 0.002f && flip < 0.998f) {
                float arc = Mth.sin(flip * Mth.PI);
                float smooth = flip * flip * (3.0f - 2.0f * flip);
                poseStack.translate(side * -0.05f * arc, 0.11f * arc, -0.10f * arc);
                poseStack.mulPose(Axis.ZP.rotationDegrees(side * 180.0f * smooth));
                poseStack.mulPose(Axis.XP.rotationDegrees(-14.0f * arc));
                return;
            }
            float dip = ClientSmith.tongsDip(partialTicks);
            if (dip > 0.004f) {
                float plunge = Mth.sin(dip * Mth.PI);
                poseStack.translate(side * -0.04f * plunge, -0.19f * plunge, -0.16f * plunge);
                poseStack.mulPose(Axis.XP.rotationDegrees(-34.0f * plunge));
                poseStack.mulPose(Axis.ZP.rotationDegrees(side * 10.0f * plunge));
                return;
            }
            if (ForgeVisuals.isTongsHot(stack, player.level())) {
                float sway = Mth.sin(t * 2.4f) * 0.008f;
                poseStack.translate(0f, sway, 0f);
                poseStack.mulPose(Axis.XP.rotationDegrees(sway * 120.0f));
            }
            return;
        }

        if (SmithWorldSession.isActive()) {
            float blend = SmithWorldSession.entryBlend(partialTicks);
            float easeB = blend * blend * (3.0f - 2.0f * blend);
            if (SmithWorldSession.isSharpening()) {
                // Player-driven first-person sharpening: YOU lean & tilt the blade directly down onto the spinning
                // grindstone wheel, slide heel -> tip across zones, bear down on LMB, and inspect the bevel on zone finish!
                if (ForgeWork.needsSharpen(stack) || stack.isDamageableItem()) {
                    SmithWorldSession sess = SmithWorldSession.current();
                    float press = SmithWorldSession.grindPress(partialTicks);
                    float along = sess != null ? sess.sharpenAlong(partialTicks) : 0.5f;
                    float glint = sess != null ? sess.sharpenGlint(partialTicks) : 0f;
                    boolean biting = sess != null && (sess.inBand() || sess.overPress());
                    float vibX = biting ? Mth.sin(t * 96.0f) * 0.008f * press : 0f;
                    float vibY = biting ? Mth.cos(t * 82.0f) * 0.006f * press : 0f;
                    float sweepX = (0.5f - along) * 0.15f;
                    poseStack.translate(
                        side * (-0.11f * easeB + sweepX * easeB) + vibX,
                        (-0.12f * easeB - 0.09f * press + 0.09f * glint) + vibY,
                        -0.15f * easeB - 0.09f * press
                    );
                    poseStack.mulPose(Axis.XP.rotationDegrees((-34.0f - 24.0f * press + 26.0f * glint) * easeB));
                    poseStack.mulPose(Axis.ZP.rotationDegrees(side * (36.0f + 16.0f * press - 28.0f * glint) * easeB));
                    poseStack.mulPose(Axis.YP.rotationDegrees(side * (22.0f + (along - 0.5f) * 20.0f - 18.0f * glint) * easeB));
                }
                return;
            }
            if (SmithWorldSession.isInlaying()) {
                float tap = SmithWorldSession.inlayTapPulse(partialTicks);
                if (stack.getItem() instanceof CutGemItem) {
                    // Hovering cut gem is rendered directly above the anvil face
                    poseStack.translate(side * 0.16f * easeB, -1.15f * easeB, -0.14f * easeB);
                } else if (tap > 0.01f) {
                    poseStack.translate(0f, -0.08f * tap, -0.10f * tap);
                    poseStack.mulPose(Axis.XP.rotationDegrees(-24.0f * tap));
                }
                return;
            }
            if (stack.getItem() instanceof ForgeOilItem) {
                float wipe = SmithWorldSession.oilWipe(partialTicks);
                float dip = SmithWorldSession.oilDip(partialTicks);
                boolean rub = SmithWorldSession.isOiling();
                boolean inHand = SmithWorldSession.isOilingInHand();
                float scrubX = rub ? Mth.sin(t * 32.0f) * 0.018f : 0f;
                float scrubY = rub ? Mth.cos(t * 32.0f) * 0.012f : 0f;
                float dipArc = Mth.sin(dip * Mth.PI);
                if (inHand) {
                    poseStack.translate(
                        side * (-0.18f * easeB + wipe * (rub ? 0.15f : 0.08f)) + scrubX,
                        0.03f * easeB - 0.05f * (rub ? 1f : 0f) - 0.10f * dipArc + scrubY,
                        -0.16f * easeB
                    );
                    poseStack.mulPose(Axis.XP.rotationDegrees(-26.0f * (rub ? 1f : 0.4f) - 38.0f * dipArc));
                    poseStack.mulPose(Axis.ZP.rotationDegrees(side * (-18.0f + wipe * 20.0f - 14.0f * dipArc)));
                } else {
                    poseStack.translate(
                        side * (-0.06f + wipe * (rub ? 0.09f : 0.04f)) + scrubX * 0.6f,
                        -0.04f * (rub ? 1f : 0f) - 0.11f * dipArc + scrubY * 0.6f,
                        -0.12f - 0.06f * dipArc
                    );
                    poseStack.mulPose(Axis.XP.rotationDegrees(-18.0f * (rub ? 1f : 0.3f) - 42.0f * dipArc));
                    poseStack.mulPose(Axis.ZP.rotationDegrees(side * (-12.0f + wipe * 14.0f - 16.0f * dipArc)));
                }
                return;
            }
            if (SmithWorldSession.isOilingInHand() && SmithOil.oilable(stack)) {
                // Present the offhand blade/armor cleanly flat across lower-center while the oil bottle buffs it!
                float wipe = SmithWorldSession.oilWipe(partialTicks);
                boolean rub = SmithWorldSession.isOiling();
                float tremor = rub ? Mth.sin(t * 28.0f) * 0.005f : 0f;
                poseStack.translate(side * (-0.19f * easeB) + tremor, 0.06f * easeB + tremor, -0.10f * easeB);
                poseStack.mulPose(Axis.YP.rotationDegrees(side * (42.0f * easeB + wipe * 5.0f)));
                poseStack.mulPose(Axis.ZP.rotationDegrees(side * (-36.0f * easeB)));
                poseStack.mulPose(Axis.XP.rotationDegrees(-12.0f * easeB));
            }
        }
    }
}
