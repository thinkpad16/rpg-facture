package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.mining.crystal.CrystalSkeletonEntity;
import com.example.mod_template.ore.RpgOreTier;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** Renders {@link CrystalSkeletonEntity} with per-tier crystalline bone 64×64 skin + fullbright glow overlay. */
public final class CrystalSkeletonRenderer extends HumanoidMobRenderer<CrystalSkeletonEntity, CrystalSkeletonModel> {

    private static final Map<RpgOreTier, ResourceLocation> BASE_TEX = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, ResourceLocation> GLOW_TEX = new EnumMap<>(RpgOreTier.class);

    static {
        for (RpgOreTier t : RpgOreTier.values()) {
            BASE_TEX.put(t, ModTemplate.id("textures/entity/crystal_skeleton_" + t.id() + ".png"));
            GLOW_TEX.put(t, ModTemplate.id("textures/entity/crystal_skeleton_" + t.id() + "_glow.png"));
        }
    }

    public CrystalSkeletonRenderer(EntityRendererProvider.Context context) {
        super(context, new CrystalSkeletonModel(context.bakeLayer(CrystalSkeletonModel.LAYER)), 0.5f);
        addLayer(new GlowLayer(this));
    }

    @Override
    public ResourceLocation getTextureLocation(CrystalSkeletonEntity entity) {
        return BASE_TEX.get(entity.getOreTier());
    }

    private static final class GlowLayer extends RenderLayer<CrystalSkeletonEntity, CrystalSkeletonModel> {
        GlowLayer(CrystalSkeletonRenderer parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight,
                           CrystalSkeletonEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            var vc = buffers.getBuffer(RenderType.eyes(GLOW_TEX.get(entity.getOreTier())));
            getParentModel().renderToBuffer(poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        }
    }
}
