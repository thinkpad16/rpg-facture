package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.mining.crystal.CrystalSpiderEntity;
import com.example.mod_template.mining.crystal.RpgCrystalBlock;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.registry.ModBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Renders {@link CrystalSpiderEntity}:
 * <ul>
 *   <li>While disguised ({@code unfurl <= 0.03}), renders the <b>EXACT 1-to-1 {@link RpgCrystalBlock}</b> 3D block
 *       model with zero entity shadow so it blends pixel-for-pixel into wild cave crystal clusters;</li>
 *   <li>Once awakened, renders the articulated Blockbench {@link CrystalSpiderModel} with tier-matched 64×64 armor
 *       and a fullbright glowing eyes &amp; crystal-spire emissive overlay!</li>
 * </ul>
 */
public final class CrystalSpiderRenderer extends MobRenderer<CrystalSpiderEntity, CrystalSpiderModel> {

    private static final Map<RpgOreTier, ResourceLocation> BASE_TEX = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, ResourceLocation> GLOW_TEX = new EnumMap<>(RpgOreTier.class);

    static {
        for (RpgOreTier t : RpgOreTier.values()) {
            BASE_TEX.put(t, ModTemplate.id("textures/entity/crystal_spider_" + t.id() + ".png"));
            GLOW_TEX.put(t, ModTemplate.id("textures/entity/crystal_spider_" + t.id() + "_glow.png"));
        }
    }

    public CrystalSpiderRenderer(EntityRendererProvider.Context context) {
        super(context, new CrystalSpiderModel(context.bakeLayer(CrystalSpiderModel.LAYER)), 0.48f);
        addLayer(new CrystalGlowLayer(this));
    }

    @Override
    public void render(CrystalSpiderEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int packedLight) {
        float unfurl = entity.unfurlProgress(partialTick);
        if (unfurl <= 0.03f && entity.isDisguised()) {
            // Exact 1-to-1 wild cave crystal block rendering with zero entity shadow!
            this.shadowRadius = 0.0f;
            BlockState crystalState = ModBlocks.crystalFor(entity.getOreTier()).defaultBlockState()
                .setValue(RpgCrystalBlock.FACING, Direction.UP)
                .setValue(RpgCrystalBlock.SIZE, entity.getDisguiseSize());
            poseStack.pushPose();
            poseStack.translate(-0.5, 0.0, -0.5);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                crystalState, poseStack, buffers, packedLight, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
            return;
        }
        this.shadowRadius = 0.48f * unfurl;
        super.render(entity, entityYaw, partialTick, poseStack, buffers, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(CrystalSpiderEntity entity) {
        return BASE_TEX.get(entity.getOreTier());
    }

    private static final class CrystalGlowLayer extends RenderLayer<CrystalSpiderEntity, CrystalSpiderModel> {
        CrystalGlowLayer(CrystalSpiderRenderer parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight,
                           CrystalSpiderEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            ResourceLocation glow = GLOW_TEX.get(entity.getOreTier());
            var vc = buffers.getBuffer(RenderType.eyes(glow));
            getParentModel().renderToBuffer(poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        }
    }
}
