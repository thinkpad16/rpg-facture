package com.example.mod_template.client.inspect;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.AlchemyContent;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;

/**
 * Dev-only, on with the environment variable {@code FALLEN_EDEN_TEXTURE_SHOTS=1}: shoots the redrawn items as the game
 * draws them, then the same ones with the resource pack {@code run/resourcepacks/textures_old} (made of
 * {@code docs/textures_old}) on top. The old powders were tinted in code, so the tint is back for that shot.
 */
public final class TextureShots {

    private static final String[] ITEMS = {"mod_template:mushroom_powder", "mod_template:moss_powder", "mod_template:lily_powder",
        "mod_template:reed_powder", "mod_template:resin_powder", "mod_template:bamboo_powder", "mod_template:seed_bag",
        "mod_template:sylvan_moss_clump", "mod_template:mist_moss_clump", "mod_template:amber_moss_clump",
        "mod_template:starlight_moss_clump", "mod_template:jade_reed_stalk", "mod_template:mist_bamboo_stalk",
        "mod_template:amber_cane_stalk", "mod_template:moon_bamboo_stalk", "potions_ld:healing_potion_1",
        "potions_ld:healing_potion_2", "potions_ld:healing_potion_3", "potions_ld:healing_potion_4",
        "potions_ld:healing_potion_5", "potions_ld:healing_potion_6"};
    private static int ticks;
    private static boolean old;

    private TextureShots() {
    }

    public static void register() {
        if (!"1".equals(System.getenv("FALLEN_EDEN_TEXTURE_SHOTS"))) {
            return;
        }
        for (var e : AlchemyContent.powders().entrySet()) {
            int color = AlchemyContent.powderColor(e.getKey());
            ColorProviderRegistry.ITEM.register((stack, layer) -> old && layer == 0 ? FastColor.ARGB32.opaque(color) : -1, e.getValue());
        }
        ClientTickEvents.END_CLIENT_TICK.register(TextureShots::tick);
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.getOverlay() != null) {
            return;
        }
        switch (++ticks) {
            case 100 -> {
                mc.getWindow().setWindowed(1280, 720);
                mc.options.guiScale().set(3);
                mc.resizeDisplay();
                mc.setScreen(new Sheet());
            }
            case 120, 160 -> Screenshot.grab(mc.gameDirectory, "textures_" + (old ? "old" : "new") + ".png", mc.getMainRenderTarget(), m -> { });
            case 125 -> {
                old = true;
                var packs = mc.getResourcePackRepository();
                packs.reload();
                List<String> on = new ArrayList<>(packs.getSelectedIds());
                on.add("file/textures_old");
                packs.setSelected(on);
                ModTemplate.LOGGER.info("TEXTURE SHOTS packs {}", packs.getSelectedIds());
                mc.reloadResourcePacks();
            }
            case 170 -> {
                ModTemplate.LOGGER.info("TEXTURE SHOTS done");
                mc.stop();
            }
            default -> { }
        }
    }

    private static final class Sheet extends Screen {

        Sheet() {
            super(Component.empty());
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float delta) {
            g.fill(0, 0, width, height, 0xFFC6C6C6);
            for (int i = 0; i <= ITEMS.length; i++) {
                int x = 12 + i % 8 * 50;
                int y = 16 + i / 8 * 72;
                g.fill(x, y, x + 46, y + 46, 0xFF8B8B8B);
                g.pose().pushPose();
                g.pose().translate(x + 3, y + 3, 0);
                g.pose().scale(2.5f, 2.5f, 1);
                if (i < ITEMS.length) {
                    g.renderItem(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(ITEMS[i]))), 0, 0);
                } else {
                    var effect = BuiltInRegistries.MOB_EFFECT.getHolder(ModTemplate.id("craftsmen_insight_grand"));
                    effect.ifPresent(e -> g.blit(0, 0, 0, 16, 16, minecraft.getMobEffectTextures().get(e)));
                }
                g.pose().popPose();
                if (i < ITEMS.length) {
                    g.renderItem(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(ITEMS[i]))), x + 15, y + 50);
                }
            }
        }
    }
}
