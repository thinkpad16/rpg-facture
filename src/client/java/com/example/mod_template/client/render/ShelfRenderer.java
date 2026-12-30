package com.example.mod_template.client.render;

import com.example.mod_template.alchemy.Alchemy;
import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.PotionGrade;
import com.example.mod_template.alchemy.ShelfBlockEntity;
import com.example.mod_template.alchemy.WeaponOil;
import com.example.mod_template.alchemy.brew.BrewBase;
import com.example.mod_template.alchemy.brew.BrewEffects;
import com.example.mod_template.alchemy.ether.Ether;
import com.example.mod_template.alchemy.ether.EtherContent;
import com.example.mod_template.client.alchemy.BrewColors;
import com.example.mod_template.herb.HerbQuality;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.ledok.potions_ld.items.PercentageHealItem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.BlockHitResult;

/**
 * What stands on the alchemist's shelf, each thing in its own vessel: draughts in bottles, ethers in round flasks that
 * shine, oils in pots tied with cloth, powders in jars, herbs in trays. The label on the board has the colour of the quality.
 */
public final class ShelfRenderer implements BlockEntityRenderer<ShelfBlockEntity> {

    /** How far back the first vessel of a place stands, and the ones behind it. */
    private static final float FRONT = 10.7f;
    private static final float BEHIND = 13.2f;
    /** The front one stands so far to one side and the one behind it to the other, so that neither reaches the next place. */
    private static final float ASIDE = 0.5f;
    private static final float BOTTLE = 0.80f;

    public ShelfRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public int getViewDistance() {
        return 48;
    }

    @Override
    public void render(ShelfBlockEntity shelf, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Direction facing = shelf.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        float time = (shelf.getLevel() == null ? 0 : shelf.getLevel().getGameTime() % 24000L) + partial;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180f - facing.toYRot()));
        pose.translate(-0.5, 0, -0.5);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        // the opaque things first, the glass after them
        for (boolean glass : new boolean[]{false, true}) {
            for (int n = 0; n < ShelfBlockEntity.NOOKS; n++) {
                ItemStack stack = shelf.getItem(n);
                if (stack.isEmpty()) {
                    continue;
                }
                float left = 1f - AlchemyTableRenderer.ease(shelf.settled(n, partial));
                int many = Math.min(2, stack.getCount());
                pose.pushPose();
                pose.translate(ShelfBlockEntity.across(n), ShelfBlockEntity.board(n) + 0.02f, 0);
                if (!glass) {
                    label(stack, pose, buffers, light);
                }
                pose.translate(0, 0.5f * Mth.sin(left * Mth.PI), 0);
                for (int k = many - 1; k >= 0; k--) { // from the back, so that glass shows what is behind it
                    pose.pushPose();
                    pose.translate(many == 1 ? 0f : k == 0 ? -ASIDE : ASIDE, 0, k == 0 ? FRONT - 2.6f * left : BEHIND);
                    vessel(shelf, stack, n * 2 + k, k, time, glass, pose, buffers, light);
                    pose.popPose();
                }
                pose.popPose();
            }
        }
        pose.popPose();
    }

    private static void vessel(ShelfBlockEntity shelf, ItemStack stack, int seed, int k, float time, boolean glass, PoseStack pose, MultiBufferSource buffers, int light) {
        Ether ether = EtherContent.etherOf(stack);
        if (ether != null) {
            if (glass) {
                flask(ether, time + seed * 17f, pose, buffers.getBuffer(PxBoxes.CLEAR), light);
            }
        } else if (stack.getItem() instanceof WeaponOil) {
            if (!glass) {
                pot(BrewColors.of(stack), pose, buffers.getBuffer(PxBoxes.SOLID), light);
            }
        } else if (AlchemyContent.isPowder(stack.getItem())) {
            jar(BrewColors.of(stack), glass, pose, buffers, light);
        } else if (stack.is(Items.GLASS_BOTTLE) || stack.getItem() instanceof PotionItem || stack.getItem() instanceof PercentageHealItem
            || BrewBase.of(stack) != null) {
            if (glass) {
                pose.scale(BOTTLE, BOTTLE, BOTTLE);
                pose.translate(0, -16f, -BrewEffects.BOTTLE_Z);
                boolean empty = stack.is(Items.GLASS_BOTTLE);
                AlchemyTableRenderer.bottle(pose, buffers.getBuffer(PxBoxes.CLEAR), 0f, empty ? 0f : 0.92f, !empty, BrewColors.of(stack), false, light);
            }
        } else if (!glass && k == 0) {
            tray(shelf, stack, pose, buffers, light);
        }
    }

    /** A round flask with an ether in it: the drink shines and its heart beats slowly. */
    private static void flask(Ether ether, float time, PoseStack pose, VertexConsumer vc, int light) {
        TextureAtlasSprite white = PxBoxes.sprite("white_concrete");
        float beat = 0.5f + 0.5f * Mth.sin(time * 0.09f);
        float heart = 0.42f + 0.10f * beat;
        int bright = LightTexture.FULL_BRIGHT;
        PxBoxes.box(pose, vc, white, -0.95, 0.25, -0.75, 0.95, 1.75, 0.75, 0xFF000000 | ether.color(), bright);
        PxBoxes.box(pose, vc, white, -0.75, 0.25, -0.95, 0.75, 1.75, 0.95, 0xFF000000 | ether.color(), bright);
        PxBoxes.box(pose, vc, white, -heart, 1.0 - heart, -1.0, heart, 1.0 + heart, 1.0, 0xFF000000 | ether.core(), bright);
        PxBoxes.box(pose, vc, PxBoxes.sprite("stripped_oak_log"), -0.36, 3.05, -0.36, 0.36, 3.7, 0.36, 0xFFC8A070, light);
        int glass = PxBoxes.alpha(0xDCEEF6, 0.16f);
        PxBoxes.box(pose, vc, white, -1.2, 0.02, -1.2, 1.2, 2.3, 1.2, glass, light);
        PxBoxes.edges(pose, vc, white, -1.22, 0.02, -1.22, 1.22, 2.32, 1.22, 0.13, PxBoxes.alpha(PxBoxes.mix(0xEAF6FC, ether.color(), 0.35f), 0.6f), light);
        PxBoxes.box(pose, vc, white, -0.5, 2.3, -0.5, 0.5, 3.2, 0.5, glass, light);
        PxBoxes.box(pose, vc, PxBoxes.sprite("copper_block"), -0.6, 2.5, -0.6, 0.6, 2.75, 0.6, 0xFFE8C8A8, light);
    }

    /** A clay pot of oil; the cloth over it is in the oil's colour. */
    private static void pot(int color, PoseStack pose, VertexConsumer vc, int light) {
        TextureAtlasSprite clay = PxBoxes.sprite("terracotta");
        TextureAtlasSprite cloth = PxBoxes.sprite("white_wool");
        PxBoxes.box(pose, vc, clay, -0.85, 0, -0.85, 0.85, 0.35, 0.85, 0xFFC09A88, light);
        PxBoxes.box(pose, vc, clay, -1.2, 0.35, -1.2, 1.2, 1.9, 1.2, 0xFFE0BCA8, light);
        PxBoxes.box(pose, vc, clay, -0.9, 1.9, -0.9, 0.9, 2.25, 0.9, 0xFFC8A290, light);
        PxBoxes.box(pose, vc, PxBoxes.sprite("stripped_spruce_log"), -1.0, 2.2, -1.0, 1.0, 2.42, 1.0, 0xFFF0D8B0, light); // the string
        PxBoxes.box(pose, vc, cloth, -1.12, 2.42, -1.12, 1.12, 2.7, 1.12, 0xFF000000 | color, light);
        PxBoxes.box(pose, vc, cloth, -0.8, 2.7, -0.8, 0.8, 2.98, 0.8, PxBoxes.mix(color, 0xFFFFFF, 0.18f), light);
    }

    /** A jar with a wooden lid and a heap of powder in it. */
    private static void jar(int color, boolean glass, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!glass) {
            VertexConsumer vc = buffers.getBuffer(PxBoxes.SOLID);
            TextureAtlasSprite dust = PxBoxes.sprite("white_concrete_powder");
            PxBoxes.box(pose, vc, dust, -0.95, 0.15, -0.95, 0.95, 1.35, 0.95, 0xFF000000 | color, light);
            PxBoxes.box(pose, vc, dust, -0.6, 1.35, -0.5, 0.45, 1.65, 0.6, PxBoxes.mix(color, 0xFFFFFF, 0.12f), light);
            TextureAtlasSprite wood = PxBoxes.sprite("stripped_spruce_log");
            PxBoxes.box(pose, vc, wood, -1.2, 2.6, -1.2, 1.2, 3.0, 1.2, 0xFFE0C4A0, light);
            PxBoxes.box(pose, vc, wood, -0.4, 3.0, -0.4, 0.4, 3.35, 0.4, 0xFFC8A888, light);
            return;
        }
        VertexConsumer vc = buffers.getBuffer(PxBoxes.CLEAR);
        TextureAtlasSprite white = PxBoxes.sprite("white_concrete");
        PxBoxes.box(pose, vc, white, -1.1, 0.02, -1.1, 1.1, 2.6, 1.1, PxBoxes.alpha(0xDCEEF6, 0.14f), light);
        PxBoxes.edges(pose, vc, white, -1.12, 0.02, -1.12, 1.12, 2.6, 1.12, 0.13, PxBoxes.alpha(0xEAF6FC, 0.5f), light);
    }

    /** A little wooden tray with the thing itself standing in it, one behind another when there are more. */
    private static void tray(ShelfBlockEntity shelf, ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light) {
        VertexConsumer vc = buffers.getBuffer(PxBoxes.SOLID);
        TextureAtlasSprite wood = PxBoxes.sprite("stripped_spruce_log");
        pose.translate(stack.getCount() == 1 ? 0f : ASIDE, 0, 0.6f); // it fills the place alone
        PxBoxes.box(pose, vc, wood, -1.5, 0, -1.2, 1.5, 0.25, 1.9, 0xFFA88868, light);
        for (int side = -1; side <= 1; side += 2) {
            PxBoxes.box(pose, vc, wood, Math.min(side * 1.35, side * 1.6), 0.0, -1.45, Math.max(side * 1.35, side * 1.6), 0.75, 2.1, 0xFFE0C4A0, light);
        }
        PxBoxes.box(pose, vc, wood, -1.35, 0, -1.45, 1.35, 0.75, -1.2, 0xFFF0D8B8, light);
        int shown = stack.getCount() == 1 ? 1 : stack.getCount() < 8 ? 2 : 3;
        for (int i = shown - 1; i >= 0; i--) {
            float size = 2.8f;
            pose.pushPose();
            pose.translate(shown == 1 ? 0f : i == 1 ? 0.35f : -0.3f, 0.2f + size * 0.46f, -0.5f + i * 0.95f);
            pose.mulPose(Axis.XP.rotationDegrees(12f));
            pose.scale(size, size, size);
            Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY,
                pose, buffers, shelf.getLevel(), 0);
            pose.popPose();
        }
    }

    /** The paper label on the board under a thing: grey, green, blue or gold, as its quality is. */
    private static void label(ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light) {
        VertexConsumer vc = buffers.getBuffer(PxBoxes.SOLID);
        TextureAtlasSprite paper = PxBoxes.sprite("white_concrete");
        PxBoxes.box(pose, vc, paper, -0.9, -0.88, 8.86, 0.9, -0.16, 9.0, 0xFFEADCB8, light);
        ChatFormatting quality = quality(stack);
        if (quality != null && quality.getColor() != null) {
            PxBoxes.box(pose, vc, paper, -0.65, -0.68, 8.80, 0.65, -0.36, 8.9, 0xFF000000 | quality.getColor(), light);
        }
    }

    /** The colour of a thing's quality, null when it has none. */
    @org.jetbrains.annotations.Nullable
    public static ChatFormatting quality(ItemStack stack) {
        return PotionGrade.graded(stack) ? PotionGrade.read(stack).color()
            : Alchemy.qualityIngredient(stack) ? HerbQuality.readFromStack(stack).color() : null;
    }

    /** The frame round the place looked at, in the place of the block's own outline. */
    public static void outline(ShelfBlockEntity shelf, BlockHitResult hit, PoseStack pose, MultiBufferSource buffers, net.minecraft.world.phys.Vec3 cam) {
        int n = shelf.nookAt(hit.getLocation());
        Direction facing = shelf.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        pose.pushPose();
        pose.translate(shelf.getBlockPos().getX() - cam.x + 0.5, shelf.getBlockPos().getY() - cam.y, shelf.getBlockPos().getZ() - cam.z + 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180f - facing.toYRot()));
        pose.translate(-0.5, 0, -0.5);
        float x = ShelfBlockEntity.across(n) / 16f;
        float y = ShelfBlockEntity.board(n) / 16f;
        LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), x - 1.75f / 16, y, 8.9f / 16, x + 1.75f / 16, y + 4f / 16, 15f / 16, 1f, 1f, 1f, 0.5f);
        pose.popPose();
    }
}
