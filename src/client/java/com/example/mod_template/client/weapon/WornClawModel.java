package com.example.mod_template.client.weapon;

import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.function.Supplier;

/** The flat icon everywhere but in the hand, where the gauntlet is worn. */
final class WornClawModel extends ForwardingBakedModel {
    private final ResourceLocation wornId;
    private ItemTransforms transforms;

    WornClawModel(BakedModel icon, ResourceLocation wornId) {
        this.wrapped = icon;
        this.wornId = wornId;
    }

    private BakedModel worn() {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(wornId);
        return model == null ? wrapped : model;
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    public ItemTransforms getTransforms() {
        if (transforms == null) {
            ItemTransforms icon = wrapped.getTransforms();
            ItemTransforms hand = worn().getTransforms();
            transforms = new ItemTransforms(hand.thirdPersonLeftHand, hand.thirdPersonRightHand, hand.firstPersonLeftHand, hand.firstPersonRightHand,
                icon.head, icon.gui, icon.ground, icon.fixed);
        }
        return transforms;
    }

    @Override
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
        ItemDisplayContext mode = context.itemTransformationMode();
        BakedModel model = mode.firstPerson() || mode == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || mode == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND ? worn() : wrapped;
        model.emitItemQuads(stack, random, context);
    }
}
