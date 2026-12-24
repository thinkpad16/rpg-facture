package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.gather.GatherContent;
import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import java.util.ArrayList;
import java.util.List;
import net.ledok.potions_ld.registry.BlockRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** The ribbon «where from → where to»: every stop of a plant's way to a potion, the card's own one lit. A click opens that stop. */
final class EmiChain extends Widget {

    static final int HEIGHT = 20;
    /** The stops, in order. */
    static final int WHERE = 0;
    static final int DRY = 1;
    static final int GRIND = 2;
    static final int BREW = 3;
    static final int DISTILL = 4;

    private record Stop(int id, ItemStack icon, Runnable open) {
    }

    private final Bounds bounds;
    private final List<Stop> stops = new ArrayList<>();
    private final int current;

    /** The way of this gathered plant. */
    EmiChain(int y, int width, Item plant, int current) {
        this.bounds = new Bounds(4, y, width - 8, HEIGHT);
        this.current = current;
        GatherKind kind = null;
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(plant);
        for (GatherKind k : GatherKind.values()) {
            for (int t = 0; t < k.tiers() && kind == null; t++) {
                kind = k.drop(t) == plant ? k : null;
            }
        }
        if (kind == null) {
            return;
        }
        Item powder = AlchemyContent.powder(kind);
        stops.add(new Stop(WHERE, new ItemStack(plant), card("/gather_where/" + kind.id() + "/" + key.getPath())));
        ResourceLocation dry = work(StationRecipe.Kind.DRYING, plant);
        if (dry != null) {
            stops.add(new Stop(DRY, new ItemStack(GatherContent.DRYING_RACK_ITEM), card(dry)));
        }
        ResourceLocation grind = work(StationRecipe.Kind.MORTAR, plant);
        if (grind != null) {
            stops.add(new Stop(GRIND, new ItemStack(AlchemyContent.MORTAR), card(grind)));
        }
        EmiIngredient brewed = EmiStack.of(powder != null ? powder : plant);
        stops.add(new Stop(BREW, new ItemStack(BlockRegistry.ALCHEMY_TABLE), () -> EmiApi.displayUses(brewed)));
        stops.add(new Stop(DISTILL, new ItemStack(AlchemyContent.ALEMBIC), card(EmiHowTo.ALEMBIC)));
    }

    /** The first plant that gives this potion ingredient (its powder, or the herb itself); null when it is no plant's. */
    @Nullable
    static Item plantOf(Item ingredient) {
        for (GatherKind kind : GatherKind.values()) {
            for (int t = 0; t < kind.tiers(); t++) {
                Item drop = kind.drop(t);
                if (drop != null && (drop == ingredient || AlchemyContent.powder(kind) == ingredient)) {
                    return drop;
                }
            }
        }
        return null;
    }

    /** The station recipe that takes this plant, null when none does. */
    @Nullable
    private static ResourceLocation work(StationRecipe.Kind kind, Item plant) {
        ItemStack stack = new ItemStack(plant);
        for (var h : StationRecipes.of(kind)) {
            if (h.value().takes(stack)) {
                return h.id();
            }
        }
        return null;
    }

    private static Runnable card(String path) {
        return card(ModTemplate.id(path));
    }

    private static Runnable card(ResourceLocation id) {
        return () -> {
            var recipe = EmiApi.getRecipeManager().getRecipe(id);
            if (recipe != null) {
                EmiApi.displayRecipe(recipe);
            }
        };
    }

    @Override public Bounds getBounds() { return bounds; }

    private int step() {
        return bounds.width() / Math.max(1, stops.size());
    }

    @Nullable
    private Stop at(int mx, int my) {
        int i = bounds.contains(mx, my) ? (mx - bounds.x()) / Math.max(1, step()) : -1;
        return i >= 0 && i < stops.size() ? stops.get(i) : null;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        int x = bounds.x();
        int y = bounds.y();
        g.fill(x, y, x + bounds.width(), y + HEIGHT, 0x30604222);
        Stop hovered = at(mx, my);
        for (int i = 0; i < stops.size(); i++) {
            Stop s = stops.get(i);
            int cx = x + i * step() + step() / 2;
            if (s.id() == current || s == hovered) {
                g.fill(cx - 10, y, cx + 10, y + HEIGHT, s.id() == current ? 0xFFC8902C : 0xFF8A6A3A);
                g.fill(cx - 9, y + 1, cx + 9, y + HEIGHT - 1, s.id() == current ? 0xFFFFE9A8 : 0xFFF3E2BC);
            }
            g.renderItem(s.icon(), cx - 8, y + 2);
            if (i + 1 < stops.size()) {
                g.drawCenteredString(Minecraft.getInstance().font, "→", cx + step() / 2, y + 6, 0xFFE8B442);
            }
        }
    }

    @Override
    public List<ClientTooltipComponent> getTooltip(int mx, int my) {
        Stop s = at(mx, my);
        if (s == null) {
            return List.of();
        }
        List<ClientTooltipComponent> out = new ArrayList<>();
        out.add(ClientTooltipComponent.create(Component.translatable("emi.mod_template.chain." + s.id())
            .withStyle(ChatFormatting.GOLD).getVisualOrderText()));
        out.add(ClientTooltipComponent.create(Component.translatable(s.id() == current ? "emi.mod_template.chain.here"
            : "emi.mod_template.chain.open").withStyle(ChatFormatting.GRAY).getVisualOrderText()));
        return out;
    }

    @Override
    public boolean mouseClicked(int mx, int my, int button) {
        Stop s = at(mx, my);
        if (button != 0 || s == null || s.id() == current) {
            return false;
        }
        EmiForgeWidgets.clickSound();
        s.open().run();
        return true;
    }
}
