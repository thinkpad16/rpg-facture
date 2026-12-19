package com.example.mod_template.client.compat.emi;

import com.example.mod_template.forge.ForgeFlame;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.smith.ForgeStagePlan.Step;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.ForgingRecipe;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A row always reads left to right: number, station, action, tools in use order. */
final class ForgeInstruction extends Widget {
    private final Bounds bounds;
    private final Step step;
    private final ForgingRecipe recipe;
    private final int number;
    private final ItemStack station;
    private final List<ItemStack> tools = new ArrayList<>();
    private final Component action;

    ForgeInstruction(ForgingRecipe recipe, Step step, int number, int x, int y, int width, int height) {
        this.recipe = recipe;
        this.step = step;
        this.number = number;
        bounds = new Bounds(x, y, width, height);
        station = switch (step) {
            case PREHEAT, HEAT -> new ItemStack(ModBlocks.FORGE_HEARTH);
            case QUENCH -> new ItemStack(ModBlocks.QUENCH_BARREL);
            case SHARPEN -> new ItemStack(Items.GRINDSTONE);
            default -> new ItemStack(ModBlocks.FORGE_ANVIL);
        };
        switch (step) {
            case PREHEAT -> {
                tools.add(new ItemStack(Items.COAL));
                tools.add(new ItemStack(Items.FLINT_AND_STEEL));
            }
            case FUSE -> {
                tools.add(new ItemStack(ModItems.FORGE_TONGS));
                tools.add(new ItemStack(ForgeWork.requiredHammerItem(recipe)));
            }
            case HEAT -> {
                for (ForgeFlame f : ForgeWork.flameSequence(recipe)) tools.add(new ItemStack(f.iconItem()));
            }
            case FORGE -> tools.add(new ItemStack(ForgeWork.requiredHammerItem(recipe)));
            case QUENCH -> tools.add(new ItemStack(Items.WATER_BUCKET));
            case OIL -> tools.add(new ItemStack(ModItems.FORGE_OIL));
            default -> tools.add(new ItemStack(recipe.result()));
        }
        action = Component.translatable("emi.mod_template.action." + step.key, recipe.strikes());
    }

    @Override public Bounds getBounds() { return bounds; }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        var font = Minecraft.getInstance().font;
        int x = bounds.x(), y = bounds.y(), w = bounds.width(), h = bounds.height();
        boolean hover = bounds.contains(mx, my);
        int color = switch (step) {
            case PREHEAT, HEAT -> 0xFF984411;
            case QUENCH -> 0xFF255C87;
            case SHARPEN, OIL -> 0xFF2F674A;
            default -> 0xFF604228;
        };
        g.fill(x, y, x + w, y + h - 1, hover ? 0xFFFFDB86 : number % 2 == 0 ? 0x28A37A52 : 0x50FFFFFF);
        g.fill(x, y, x + 14, y + h - 1, color);
        int cy = y + h / 2;
        g.drawCenteredString(font, Integer.toString(number), x + 7, cy - 5, 0xFFFFFFFF);
        EmiForgeWidgets.drawMiniItem(g, station, x + 24, cy, 0.78f);
        int first = x + w - 18 - (tools.size() - 1) * 21;
        float scale = Math.min(1f, (first - x - 46f) / Math.max(1, font.width(action)));
        g.pose().pushPose();
        g.pose().translate(x + 35, cy - 5 * scale, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, action, 0, 0, 0xFF352312, false);
        g.pose().popPose();
        for (int i = 0; i < tools.size(); i++) {
            int cx = first + i * 21;
            if (i > 0) g.drawString(font, "›", cx - 12, cy - 5, color, false);
            EmiForgeWidgets.drawMiniItem(g, tools.get(i), cx, cy, 0.75f);
        }
        g.drawString(font, "?", x + w - 7, cy - 5, color, false);
    }

    static List<ClientTooltipComponent> details(ForgingRecipe recipe, Step step) {
        var lines = new ArrayList<ClientTooltipComponent>();
        add(lines, Component.translatable("emi.mod_template.path.step." + step.key + ".name").withStyle(ChatFormatting.GOLD));
        add(lines, Component.translatable("emi.mod_template.explain." + step.key));
        if (step == Step.PREHEAT) {
            for (var part : recipe.forgedNeeds()) {
                ItemStack stack = part.picture();
                if (ForgeWork.requiresWeldHeat(stack)) {
                    int min = ForgeWork.minWeldTempC(ForgeMetalLogic.profileFor(stack));
                    add(lines, Component.literal(part.count() + "× ").append(stack.getHoverName())
                        .append(" ≥ " + min + " °C").withStyle(ChatFormatting.YELLOW));
                }
            }
        } else if (step == Step.HEAT) {
            var profile = ForgeMetalLogic.profileFor(new ItemStack(recipe.metal()));
            int i = 0;
            for (ForgeFlame flame : ForgeWork.flameSequence(recipe)) {
                if (profile == null) break;
                int[] range = EmiForgeStages.shiftedWindow(profile, flame);
                add(lines, Component.literal(++i + ". ").append(flame.iconItem().getDescription())
                    .append("  " + range[0] + "–" + range[1] + " °C").withStyle(ChatFormatting.YELLOW));
            }
            if (i > 1) add(lines, Component.translatable(ForgeWork.requiresMidQuench(recipe)
                ? "emi.mod_template.path.mid_quench" : "emi.mod_template.action.heat").withStyle(ChatFormatting.AQUA));
        } else if (step == Step.FORGE) {
            add(lines, ForgeWork.requiredHammerItem(recipe).getDescription().copy().withStyle(ChatFormatting.YELLOW));
        }
        add(lines, Component.translatable("emi.mod_template.path.click").withStyle(ChatFormatting.GRAY));
        return lines;
    }

    private static void add(List<ClientTooltipComponent> lines, Component text) {
        var mc = Minecraft.getInstance();
        int width = Math.min(232, mc.getWindow().getGuiScaledWidth() - 40);
        for (var line : mc.font.split(text, width)) lines.add(ClientTooltipComponent.create(line));
    }

    @Override public List<ClientTooltipComponent> getTooltip(int mx, int my) {
        if (mx > bounds.x() + 33 && mx < bounds.x() + bounds.width() - 28 - (tools.size() - 1) * 21) return List.of();
        return details(recipe, step);
    }

    @Override public boolean mouseClicked(int mx, int my, int button) {
        if (button != 0 || !bounds.contains(mx, my)) return false;
        var target = EmiForgeStages.stageRecipe(switch (step) {
            case PREHEAT, FUSE, FIT -> EmiForgeStages.Stage.BLANK;
            case HEAT -> EmiForgeStages.Stage.HEAT;
            case FORGE -> EmiForgeStages.Stage.FORGE;
            case QUENCH -> EmiForgeStages.Stage.QUENCH;
            case SHARPEN -> EmiForgeStages.Stage.SHARPEN;
            case OIL -> EmiForgeStages.Stage.OIL;
        });
        if (target == null) return false;
        EmiForgeWidgets.clickSound();
        EmiApi.displayRecipe(target);
        return true;
    }
}
