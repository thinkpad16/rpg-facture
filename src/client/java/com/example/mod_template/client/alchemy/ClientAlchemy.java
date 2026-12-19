package com.example.mod_template.client.alchemy;

import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.PotionGrade;
import com.example.mod_template.alchemy.StationBlockEntity;
import com.example.mod_template.alchemy.WeaponOil;
import com.example.mod_template.client.profession.ProfessionProgress;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.profession.Profession;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.ledok.potions_ld.recipe.CountedIngredient;
import net.ledok.potions_ld.recipe.PotionBrewingRecipeType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/** The alchemist on the client: the games, the blocks' contents drawn, powder and oil colours, tooltips. */
public final class ClientAlchemy {

    private static final Map<Item, List<Component>> USES = new HashMap<>();

    private ClientAlchemy() {
    }

    public static void register() {
        BlockRenderLayerMap.INSTANCE.putBlock(AlchemyContent.ALEMBIC, RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(AlchemyContent.CIRCLE, RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(AlchemyContent.MORTAR, RenderType.cutout());
        BlockEntityRenderers.register(AlchemyContent.MORTAR_BE, c -> ClientAlchemy::renderMortar);
        BlockEntityRenderers.register(AlchemyContent.ALEMBIC_BE, c -> ClientAlchemy::renderAlembic);
        BlockEntityRenderers.register(AlchemyContent.CIRCLE_BE, c -> ClientAlchemy::renderCircle);
        for (var e : AlchemyContent.powders().entrySet()) {
            int color = AlchemyContent.powderColor(e.getKey());
            ColorProviderRegistry.ITEM.register((stack, layer) -> layer == 0 ? FastColor.ARGB32.opaque(color) : -1, e.getValue());
        }
        ItemTooltipCallback.EVENT.register(ClientAlchemy::tooltip);
        BrewLooks.register();
        AlchemyClientCheck.register();
    }

    private static void tooltip(ItemStack stack, Item.TooltipContext context, net.minecraft.world.item.TooltipFlag flag,
                                List<Component> lines) {
        if (lines.isEmpty()) {
            return;
        }
        // another mod's drink: its effect lines as drinking it really gives them (before our lines move them down)
        DrinkTooltip.fix(stack, context, lines);
        PotionGrade grade = PotionGrade.read(stack);
        boolean concentrate = PotionGrade.has(stack, PotionGrade.CONCENTRATE);
        if (PotionGrade.brewed(stack)) {
            // its stars, as every profession shows them: «★★☆☆ Звичайне»
            lines.add(1, Component.literal(grade.starText() + " ").withStyle(ChatFormatting.GOLD)
                .append(Component.translatable(grade.translationKey()).withStyle(grade.color())));
        }
        float drink = PotionGrade.drinkTime(stack);
        int amp = PotionGrade.drinkAmp(stack);
        if ((drink != 1f || amp > 0) && !stack.has(net.minecraft.core.component.DataComponents.POTION_CONTENTS)
            && !(stack.getItem() instanceof WeaponOil)) {
            int pct = Math.round((drink - 1f) * 100);
            lines.add(Math.min(2, lines.size()), Component.translatable(amp > 0 ? "tooltip.mod_template.drink.brewed_strong"
                : "tooltip.mod_template.drink.brewed", (pct >= 0 ? "+" : "") + pct).withStyle(ChatFormatting.DARK_AQUA));
        }
        int essence = PotionGrade.essence(stack);
        if (essence > 0) {
            lines.add(Math.min(2, lines.size()), Component.translatable("tooltip.mod_template.alchemy.essence", essence)
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (concentrate) {
            lines.add(1, Component.translatable("tooltip.mod_template.potion.concentrate").withStyle(ChatFormatting.AQUA));
        }
        var contents = stack.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        if (contents != null) {
            for (var inst : contents.getAllEffects()) {
                String key = com.example.mod_template.alchemy.ProfessionEffects.tooltipKey(inst.getEffect());
                if (key != null) {
                    int tier = Math.max(1, inst.getAmplifier() + 1);
                    int pct = com.example.mod_template.alchemy.ProfessionEffects.tooltipPercent(inst.getEffect(), tier);
                    lines.add(Component.translatable(key, pct).withStyle(ChatFormatting.GOLD));
                }
            }
        }
        if (AlchemyContent.isPowder(stack.getItem())) {
            HerbQuality q = HerbQuality.readFromStack(stack);
            lines.add(1, Component.translatable(q.translationKey()).withStyle(q.color()));
            lines.add(Component.translatable("tooltip.mod_template.powder").withStyle(ChatFormatting.GRAY));
        }
        if (ProfessionProgress.learnedRank(Profession.ALCHEMIST, "ingredient_sense") > 0) {
            List<Component> uses = uses(stack.getItem());
            if (!uses.isEmpty()) {
                lines.add(Component.translatable("tooltip.mod_template.alchemy.uses").withStyle(ChatFormatting.DARK_PURPLE));
                for (Component u : uses) {
                    lines.add(Component.literal(" · ").append(u).withStyle(ChatFormatting.LIGHT_PURPLE));
                }
            }
        }
        CompoundTag coat = WeaponOil.coat(stack);
        if (coat != null) {
            int kind = coat.getInt("kind");
            lines.add(1, Component.translatable("tooltip.mod_template.oil.coat." + WeaponOil.id(kind), coat.getInt("hits"))
                .withStyle(WeaponOil.color(kind)));
        }
        String hint = stack.is(AlchemyContent.MORTAR.asItem()) ? "mortar" : stack.is(AlchemyContent.ALEMBIC.asItem()) ? "alembic"
            : stack.is(AlchemyContent.CIRCLE.asItem()) ? "transmutation_circle"
            : stack.is(AlchemyContent.PHILOSOPHERS_STONE) ? "philosophers_stone" : null;
        if (hint != null) {
            lines.add(Component.translatable("tooltip.mod_template." + hint).withStyle(ChatFormatting.GRAY));
        }
    }

    /** «Чуття інгредієнтів»: which table recipes an ingredient goes into. */
    private static List<Component> uses(Item item) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return List.of();
        }
        return USES.computeIfAbsent(item, it -> {
            List<Component> out = new ArrayList<>();
            ItemStack probe = new ItemStack(it);
            for (var holder : level.getRecipeManager().getAllRecipesFor(PotionBrewingRecipeType.INSTANCE)) {
                for (CountedIngredient c : holder.value().ingredients()) {
                    if (c.ingredient().test(probe)) {
                        Component name = holder.value().getResultItem(level.registryAccess()).getHoverName();
                        if (out.stream().noneMatch(n -> n.getString().equals(name.getString())) && out.size() < 4) {
                            out.add(name);
                        }
                        break;
                    }
                }
            }
            return out;
        });
    }

    // ------------------------------------------------------------------ renderers

    private static float yaw(StationBlockEntity be) {
        return -be.getBlockState().getValue(HorizontalDirectionalBlock.FACING).toYRot();
    }

    private static void renderMortar(StationBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light,
                                     int overlay) {
        ItemStack in = be.item(0);
        if (in.isEmpty()) {
            return;
        }
        int shown = Math.min(4, 1 + in.getCount() / 16);
        for (int i = 0; i < shown; i++) {
            pose.pushPose();
            pose.translate(0.5, 0.22 + i * 0.025, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(yaw(be) + i * 53));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.scale(0.32f, 0.32f, 0.32f);
            Minecraft.getInstance().getItemRenderer().renderStatic(in, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY,
                pose, buffers, be.getLevel(), i);
            pose.popPose();
        }
    }

    private static void renderAlembic(StationBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light,
                                      int overlay) {
        float[][] spots = {{0.22f, 0.78f}, {0.5f, 0.84f}, {0.78f, 0.78f}};
        for (int i = 0; i < be.size(); i++) {
            ItemStack s = be.item(i);
            if (s.isEmpty()) {
                continue;
            }
            pose.pushPose();
            pose.translate(0.5, 0, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(yaw(be)));
            pose.translate(spots[i][0] - 0.5, 0.3, spots[i][1] - 0.5);
            pose.scale(0.3f, 0.3f, 0.3f);
            Minecraft.getInstance().getItemRenderer().renderStatic(s, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY,
                pose, buffers, be.getLevel(), i);
            pose.popPose();
        }
    }

    private static void renderCircle(StationBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light,
                                     int overlay) {
        ItemStack in = be.item(0);
        if (in.isEmpty() || be.getLevel() == null) {
            return;
        }
        float t = be.getLevel().getGameTime() + partial;
        float speed = be.inGame() ? 8f : 2f;
        pose.pushPose();
        pose.translate(0.5, 0.45 + Math.sin(t * 0.08) * 0.05, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(t * speed));
        pose.scale(0.45f, 0.45f, 0.45f);
        Minecraft.getInstance().getItemRenderer().renderStatic(in, ItemDisplayContext.FIXED, 0xF000F0, OverlayTexture.NO_OVERLAY,
            pose, buffers, be.getLevel(), 0);
        pose.popPose();
    }
}
