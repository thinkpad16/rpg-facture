package com.example.mod_template.client.farmer;

import com.example.mod_template.client.profession.ProfessionProgress;
import com.example.mod_template.farmer.CropCatalog;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.farmer.SeedSelection;
import com.example.mod_template.net.CropTiersPayload;
import com.example.mod_template.profession.Profession;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Shows the stars of a farmer's harvest right under the item name, on any crop from any mod ("★★☆☆ Добірний урожай"). From which level a crop or dish opens is told by
 * {@link com.example.mod_template.client.unlock.ClientUnlocks}.
 */
public final class CropQualityTooltip {

    private static final boolean FLORAFARE = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("florafare");

    /** Item → crop rank, as the server sent it. */
    private static volatile Map<ResourceLocation, Integer> tiers = Map.of();

    private CropQualityTooltip() {
    }

    public static void register() {
        FarmerOverlay.register();
        SeedPreviewScreen.register();
        var labels = new java.util.HashMap<String,String>();
        ClientPlayNetworking.registerGlobalReceiver(com.example.mod_template.net.CultivarLabels.TYPE,
            (payload, context) -> labels.putAll(payload.labels()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> labels.clear());
        ClientPlayNetworking.registerGlobalReceiver(CropTiersPayload.TYPE, (payload, context) -> tiers = payload.tiers());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> tiers = Map.of());
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            if (lines.isEmpty()) {
                return;
            }
            SeedSelection.Variety variety = SeedSelection.variety(stack);
            var genome = com.example.mod_template.farmer.SeedBreeding.read(stack);
            if (genome != null) {
                String name = labels.get(genome.key());
                if (genome.stable() && name != null && !name.isEmpty())
                    lines.add(Component.literal(name).withStyle(ChatFormatting.GOLD));
                com.example.mod_template.farmer.SeedBreeding.describe(genome, lines);
                lines.add(Component.translatable("breeding.mod_template.grade", "★".repeat(SeedSelection.quality(stack))).withStyle(ChatFormatting.GRAY));
                if (genome.stable()) {
                    int level = Math.max(genome.level(),com.example.mod_template.farmer.SeedGenome.gradeLevel(SeedSelection.quality(stack)));
                    for (String id : genome.crops()) {
                        int gate = com.example.mod_template.farmer.GraftCrops.unlockLevel(id,com.example.mod_template.unlock.Unlocks.CLIENT);
                        if (gate != Integer.MAX_VALUE) level = Math.max(level,gate);
                    }
                    lines.add(Component.translatable("breeding.mod_template.tradeHint",level).withStyle(ChatFormatting.YELLOW));
                }
            } else if (variety != SeedSelection.Variety.PLAIN) {
                lines.add(variety.title().copy().append(" " + "★".repeat(SeedSelection.quality(stack))).withStyle(ChatFormatting.GREEN));
                lines.add(variety.description().copy().withStyle(ChatFormatting.GRAY));
            }
            addCookBonus(stack, lines);
            // plain food gives no effects at all, only food points: they start at ★ (FloraFareStars)
            if (FLORAFARE && com.example.mod_template.cook.FloraFareStars.buffWithheld(stack)) {
                lines.add(Math.min(lines.size(), 1),
                    Component.translatable("tooltip.mod_template.food.no_stars").withStyle(ChatFormatting.GRAY));
            }
            // a forged weapon or armour piece has its own line (stars and strength) from ClientSmith
            if (!CropQuality.isGraded(stack) || com.example.mod_template.smith.ForgingRecipes.CLIENT.isForged(stack.getItem())) {
                return;
            }
            CropQuality quality = CropQuality.readFromStack(stack);
            TextColor color = TextColor.fromRgb(quality.color());
            lines.add(1, Component.literal(quality.stars() + " ").withStyle(ChatFormatting.GOLD)
                .append(Component.translatable(quality.translationKey()).withStyle(s -> s.withColor(color))));
        });
    }

    /** What the cook put into the dish, in one line: «Рука кухаря: Шедевр · прянощі ×2 · бафи +25% довше». */
    private static void addCookBonus(ItemStack stack, List<Component> lines) {
        com.example.mod_template.cook.CookBonus b = com.example.mod_template.cook.CookBonus.read(stack);
        if (b.isEmpty()) {
            return;
        }
        // only what still works: the cook gives no effects of his own any more (older dishes' extras are not shown)
        List<Component> parts = new java.util.ArrayList<>();
        if (b.masterpiece()) parts.add(Component.translatable("tooltip.mod_template.cook.masterpiece"));
        if (b.durationPercent() > 0) parts.add(Component.translatable("tooltip.mod_template.cook.duration", b.durationPercent()));
        if (b.spices() > 0) parts.add(Component.translatable("tooltip.mod_template.cook.spices",
            com.example.mod_template.cook.Seasoning.percent(b.spices())));
        if (b.powerPercent() > 0) parts.add(Component.translatable("tooltip.mod_template.cook.power", b.powerPercent()));
        if (b.amplifier() > 0) parts.add(Component.translatable("tooltip.mod_template.cook.amplifier"));
        if (b.clean()) parts.add(Component.translatable("tooltip.mod_template.cook.clean"));
        if (parts.isEmpty()) {
            return;
        }
        net.minecraft.network.chat.MutableComponent line = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) line.append(Component.literal(" · "));
            line.append(parts.get(i));
        }
        int at = Math.min(lines.size(), 1);
        lines.add(at, Component.translatable("tooltip.mod_template.cook_bonus", line).withStyle(ChatFormatting.LIGHT_PURPLE));
    }
}
