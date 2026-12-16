package com.example.mod_template.client.profession;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/** Opens the profession chart: key O (rebindable) or the client command /professions. */
public final class ProfessionKeybinds {

    public static final KeyMapping OPEN = new KeyMapping(
        "key.mod_template.professions",
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_O,
        "key.categories.mod_template"
    );

    public static final KeyMapping FORGE_GUIDE = new KeyMapping(
        "key.mod_template.forge_emi_guide",
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_H,
        "key.categories.mod_template"
    );

    private static boolean openRequested;

    private ProfessionKeybinds() {
    }

    public static void register() {
        KeyBindingHelper.registerKeyBinding(OPEN);
        KeyBindingHelper.registerKeyBinding(FORGE_GUIDE);
        ProfessionBench.register();
        com.example.mod_template.client.render.HearthShowcase.register();
        com.example.mod_template.client.render.TongsShowcase.register();
        com.example.mod_template.client.render.FittingSheet.register();
        com.example.mod_template.client.render.FittingShowcase.register();
        com.example.mod_template.api.client.ProfessionScreens.registerNetworking();

        // Also allow pressing FORGE_GUIDE (H) while hovering a live Forge Blank / tool inside any inventory GUI!
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>
                && net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("emi")) {
                net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents.afterKeyPress(screen).register((scr, key, scan, mods) -> {
                    if (FORGE_GUIDE.matches(key, scan)) {
                        com.example.mod_template.client.compat.emi.EmiForgeJump.openFromHoveredGui(client);
                    }
                });
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (OPEN.consumeClick()) {
                if (client.screen == null && client.player != null) {
                    client.setScreen(new ProfessionScreen());
                }
            }
            while (FORGE_GUIDE.consumeClick()) {
                if (client.screen == null && client.player != null
                    && net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("emi")) {
                    com.example.mod_template.client.compat.emi.EmiForgeJump.openFromWorld(client);
                }
            }
            // The chat screen closes itself right after a command runs, so open on the next tick.
            if (openRequested && client.screen == null) {
                openRequested = false;
                client.setScreen(new ProfessionScreen());
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
            dispatcher.register(ClientCommandManager.literal("professions").executes(ctx -> {
                openRequested = true;
                return 1;
            }))
        );
    }
}
