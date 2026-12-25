package com.example.mod_template.client.weapon;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.weapon.SummonedCreatures;
import com.example.mod_template.weapon.SummonedCreatures.Creature;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

import java.util.function.Supplier;

/** Draws a summoned creature: its texture and, over it, the parts that shine in the dark. */
final class CreatureRenderer extends MobRenderer<Creature, CreatureModel> {
    private final ResourceLocation texture;

    private CreatureRenderer(EntityRendererProvider.Context context, ModelLayerLocation layer, CreatureModel.Kind kind, String name, float shadow) {
        super(context, new CreatureModel(context.bakeLayer(layer), kind), shadow);
        texture = ModTemplate.id("textures/entity/summon/" + name + ".png");
        RenderType glow = RenderType.eyes(ModTemplate.id("textures/entity/summon/" + name + "_glow.png"));
        addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, Creature entity, float walk, float amount, float tick, float age, float yaw, float pitch) {
                getParentModel().renderToBuffer(pose, buffers.getBuffer(glow), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            }
        });
    }

    static void init() {
        register(SummonedCreatures.SPIRIT_LION, "spirit_lion", CreatureModel.Kind.BEAST, 0.6f, CreatureShapes::spirit_lion);
        register(SummonedCreatures.EMBER_GOLEM, "ember_golem", CreatureModel.Kind.GOLEM, 0.6f, CreatureShapes::ember_golem);
        register(SummonedCreatures.ROOT_GUARDIAN, "root_guardian", CreatureModel.Kind.GOLEM, 0.5f, CreatureShapes::root_guardian);
        register(SummonedCreatures.SOUL_SHADE, "soul_shade", CreatureModel.Kind.SPIRIT, 0.35f, CreatureShapes::soul_shade);
        register(SummonedCreatures.VALKYRIE_SPIRIT, "valkyrie_spirit", CreatureModel.Kind.SPIRIT, 0.35f, CreatureShapes::valkyrie_spirit);
        register(SummonedCreatures.TIDE_SERPENT, "tide_serpent", CreatureModel.Kind.SERPENT, 0.5f, CreatureShapes::tide_serpent);
    }

    private static void register(EntityType<Creature> type, String name, CreatureModel.Kind kind, float shadow, Supplier<LayerDefinition> shape) {
        ModelLayerLocation layer = new ModelLayerLocation(ModTemplate.id(name), "main");
        EntityModelLayerRegistry.registerModelLayer(layer, shape::get);
        EntityRendererRegistry.register(type, context -> new CreatureRenderer(context, layer, kind, name, shadow));
    }

    @Override
    public ResourceLocation getTextureLocation(Creature entity) {
        return texture;
    }
}
