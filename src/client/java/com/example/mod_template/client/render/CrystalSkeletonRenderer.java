package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.mining.crystal.CrystalSkeletonEntity;
import com.example.mod_template.ore.RpgOreTier;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.model.SkeletonModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** Renders {@link CrystalSkeletonEntity} with per-tier crystalline bone 64×64 skin + fullbright glow overlay. */
public final class CrystalSkeletonRenderer extends HumanoidMobRenderer<CrystalSkeletonEntity, SkeletonModel<CrystalSkeletonEntity>> {

    private static final Map<RpgOreTier, ResourceLocation> BASE_TEX = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, ResourceLocation> GLOW_TEX = new EnumMap<>(RpgOreTier.class);

    static {
        for (RpgOreTier t : RpgOreTier.values()) {
            BASE_TEX.put(t, ModTemplate.id("textures/entity/crystal_skeleton_" + t.id() + ".png"));
            GLOW_TEX.put(t, ModTemplate.id("textures/entity/crystal_skeleton_" + t.id() + "_glow.png"));
        }
    }

    private static final ResourceLocation VANILLA_SKELETON =
        ResourceLocation.withDefaultNamespace("textures/entity/skeleton/skeleton.png");

    public CrystalSkeletonRenderer(EntityRendererProvider.Context context) {
        super(context, new SkeletonModel<>(context.bakeLayer(ModelLayers.SKELETON)), 0.5f);
        addLayer(new HumanoidArmorLayer<>(this,
            new SkeletonModel<>(context.bakeLayer(ModelLayers.SKELETON_INNER_ARMOR)),
            new SkeletonModel<>(context.bakeLayer(ModelLayers.SKELETON_OUTER_ARMOR)),
            context.getModelManager()));
        addLayer(new SpireLayer(this, new CrystalSkeletonModel(context.bakeLayer(CrystalSkeletonModel.LAYER))));
    }

    @Override
    public ResourceLocation getTextureLocation(CrystalSkeletonEntity entity) {
        return VANILLA_SKELETON;
    }

    /** Crystal spires (tier texture) on top of the vanilla skeleton, then the fullbright glow on the spires only. */
    private static final class SpireLayer extends RenderLayer<CrystalSkeletonEntity, SkeletonModel<CrystalSkeletonEntity>> {
        private final CrystalSkeletonModel spires;

        SpireLayer(CrystalSkeletonRenderer parent, CrystalSkeletonModel spires) {
            super(parent);
            this.spires = spires;
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight,
                           CrystalSkeletonEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (entity.isInvisible()) {
                return;
            }
            getParentModel().copyPropertiesTo(spires);
            int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0.0f);
            var base = buffers.getBuffer(RenderType.entityCutoutNoCull(BASE_TEX.get(entity.getOreTier())));
            spires.renderToBuffer(poseStack, base, packedLight, overlay);
            var glow = buffers.getBuffer(RenderType.eyes(GLOW_TEX.get(entity.getOreTier())));
            spires.renderToBuffer(poseStack, glow, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        }
    }
}
