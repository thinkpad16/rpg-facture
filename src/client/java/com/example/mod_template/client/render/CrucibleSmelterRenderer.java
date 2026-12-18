package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.mining.crucible.CrucibleSmelterBlock;
import com.example.mod_template.mining.crucible.CrucibleSmelterBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 3D BlockEntityRenderer for {@link CrucibleSmelterBlock}: renders raw ore nuggets resting inside the cast-iron
 * crucible bowl, a rising fullbright molten metal pool tinted by ore tier, bubbling molten sheen, and glowing
 * firebox embers underneath when lit.
 */
public final class CrucibleSmelterRenderer implements BlockEntityRenderer<CrucibleSmelterBlockEntity> {

    private static final ResourceLocation WHITE_TEX = ModTemplate.id("textures/misc/white.png");

    public CrucibleSmelterRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(CrucibleSmelterBlockEntity be, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight, int packedOverlay) {
        ItemStack ore = be.oreStack();
        boolean lit = be.getBlockState().getValue(CrucibleSmelterBlock.LIT);
        boolean molten = be.isMolten();
        float frac = be.meltFraction();
        float time = be.getLevel() != null ? (be.getLevel().getGameTime() + partialTick) : 0f;

        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(WHITE_TEX));

        // 1. Glowing firebox coal embers visible inside the front arched grate when fueled
        if (lit || molten) {
            float pulse = 0.85f + 0.15f * Mth.sin(time * 0.28f);
            SmithWorldRenderer.drawBox(pose, vc,
                0.23f, 0.13f, 0.23f, 0.77f, 0.36f, 0.77f,
                1.0f * pulse, 0.42f * pulse, 0.08f, 0.94f, LightTexture.FULL_BRIGHT);
        }

        if (ore.isEmpty()) {
            return;
        }

        // 2. Rising 3D molten metal pool tinted by the exact ore tier
        float fillLevel = Mth.clamp(0.18f + (ore.getCount() / 8.0f) * 0.22f, 0.18f, 0.40f);
        if (frac > 0.04f || molten) {
            int rgb = be.moltenColorRgb();
            float r = ((rgb >> 16) & 0xFF) / 255f;
            float g = ((rgb >> 8) & 0xFF) / 255f;
            float b = (rgb & 0xFF) / 255f;
            float shimmer = 0.88f + 0.12f * Mth.sin(time * 0.22f);
            float y0 = 0.64f;
            float y1 = y0 + fillLevel * Math.max(0.18f, frac) * 0.65f;
            // Outer rim slightly deeper molten shade
            SmithWorldRenderer.drawBox(pose, vc,
                0.20f, y0, 0.20f, 0.80f, y1, 0.80f,
                r * shimmer, g * shimmer, b * shimmer, 0.96f, LightTexture.FULL_BRIGHT);
            // Hot glowing center shimmer
            float cPulse = 0.5f + 0.5f * Mth.sin(time * 0.35f);
            float cr = Mth.lerp(0.45f * cPulse, r, 1.0f);
            float cg = Mth.lerp(0.45f * cPulse, g, 0.96f);
            float cb = Mth.lerp(0.45f * cPulse, b, 0.85f);
            SmithWorldRenderer.drawBox(pose, vc,
                0.29f, y1 - 0.004f, 0.29f, 0.71f, y1 + 0.008f, 0.71f,
                cr, cg, cb, 0.88f, LightTexture.FULL_BRIGHT);

            // When molten & ready to pour: golden beacon halo ring pulsing above the crucible lip!
            if (molten) {
                float haloY = 0.97f + 0.03f * Mth.sin(time * 0.25f);
                float alpha = 0.55f + 0.35f * Mth.sin(time * 0.32f);
                SmithWorldRenderer.drawBox(pose, vc, 0.16f, haloY, 0.16f, 0.84f, haloY + 0.025f, 0.20f, 1.0f, 0.86f, 0.30f, alpha, LightTexture.FULL_BRIGHT);
                SmithWorldRenderer.drawBox(pose, vc, 0.16f, haloY, 0.80f, 0.84f, haloY + 0.025f, 0.84f, 1.0f, 0.86f, 0.30f, alpha, LightTexture.FULL_BRIGHT);
                SmithWorldRenderer.drawBox(pose, vc, 0.16f, haloY, 0.20f, 0.20f, haloY + 0.025f, 0.80f, 1.0f, 0.86f, 0.30f, alpha, LightTexture.FULL_BRIGHT);
                SmithWorldRenderer.drawBox(pose, vc, 0.80f, haloY, 0.20f, 0.84f, haloY + 0.025f, 0.80f, 1.0f, 0.86f, 0.30f, alpha, LightTexture.FULL_BRIGHT);
            }
        }

        // 3. Visible raw ore pieces sinking into the molten bath as they melt (0 -> 85% melt)
        if (!molten && frac < 0.88f) {
            float sink = Mth.clamp(frac / 0.88f, 0f, 1f);
            int show = Math.min(4, ore.getCount());
            var ir = Minecraft.getInstance().getItemRenderer();
            float scale = 0.34f * (1.0f - sink * 0.32f);
            for (int i = 0; i < show; i++) {
                float ang = i * (Mth.TWO_PI / Math.max(1, show)) + 0.4f;
                float rad = show == 1 ? 0f : 0.12f;
                pose.pushPose();
                pose.translate(0.5 + Math.cos(ang) * rad, 0.74 - sink * 0.07, 0.5 + Math.sin(ang) * rad);
                pose.mulPose(Axis.XP.rotationDegrees(90f));
                pose.mulPose(Axis.ZP.rotationDegrees(i * 47f + 15f));
                pose.scale(scale, scale, scale);
                ir.renderStatic(ore, ItemDisplayContext.FIXED, lit ? LightTexture.FULL_BRIGHT : packedLight,
                    OverlayTexture.NO_OVERLAY, pose, buffers, be.getLevel(), i);
                pose.popPose();
            }
        }
    }
}
