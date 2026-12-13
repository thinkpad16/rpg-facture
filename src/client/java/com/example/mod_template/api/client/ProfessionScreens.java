package com.example.mod_template.api.client;

import com.example.mod_template.client.profession.ProfessionScreen;
import com.example.mod_template.client.profession.ProfessionProgress;
import com.example.mod_template.net.OpenProfessionScreenPayload;
import com.example.mod_template.net.ProfessionSyncPayload;
import com.example.mod_template.profession.Profession;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.jetbrains.annotations.Nullable;

/**
 * Client-side API for other mods: the profession chart is a regular {@link Screen}, one per profession tab.
 *
 * <pre>{@code
 * ProfessionScreens.open(Profession.MINER);                        // open a tab
 * ProfessionScreens.open(Profession.COOK, "big_pot");             // open a tab with a perk focused
 * minecraft.setScreen(ProfessionScreens.create(Profession.FARMER, myScreen)); // Esc returns to myScreen
 * }</pre>
 *
 * <p>Opening is queued to the next client task, so it is safe from commands, key handlers, packet handlers and
 * other screens. From the server use {@code com.example.mod_template.api.ProfessionScreensApi}.
 */
public final class ProfessionScreens {

    private ProfessionScreens() {
    }

    /** A new chart screen on the last viewed profession. */
    public static Screen create() {
        return new ProfessionScreen(null, null, null);
    }

    /** A new chart screen on this profession's tab. */
    public static Screen create(@Nullable Profession profession) {
        return new ProfessionScreen(profession, null, null);
    }

    /** A new chart screen; closing it (Esc) returns to {@code parent} instead of the game. */
    public static Screen create(@Nullable Profession profession, @Nullable Screen parent) {
        return new ProfessionScreen(profession, parent, null);
    }

    /**
     * A new chart screen with a perk selected and scrolled into view.
     *
     * @param profession the tab, or null for the last viewed one
     * @param parent     screen to return to on close, or null for the game
     * @param perkId     perk id to focus, or null
     */
    public static Screen create(@Nullable Profession profession, @Nullable Screen parent, @Nullable String perkId) {
        return new ProfessionScreen(profession, parent, perkId);
    }

    public static void open() {
        show(create());
    }

    public static void open(@Nullable Profession profession) {
        show(create(profession));
    }

    public static void open(@Nullable Profession profession, @Nullable String perkId) {
        show(create(profession, null, perkId));
    }

    /** Opens the chart over the current screen; Esc goes back to it. */
    public static void openFrom(@Nullable Profession profession, Screen parent) {
        show(create(profession, parent));
    }

    /** Whether the chart is the screen on display. */
    public static boolean isOpen() {
        return Minecraft.getInstance().screen instanceof ProfessionScreen;
    }

    /** The profession tab on display, or null when the chart is not open. */
    @Nullable
    public static Profession openProfession() {
        return Minecraft.getInstance().screen instanceof ProfessionScreen screen ? screen.profession() : null;
    }

    private static void show(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        // tell() always queues: a chat command closes the chat right after running, which would close us too
        mc.tell(() -> mc.setScreen(screen));
    }

    /** Internal: handles the server's open request. Called once from the client initializer. */
    public static void registerNetworking() {
        ClientPlayNetworking.registerGlobalReceiver(ProfessionSyncPayload.TYPE,
            (payload, context) -> ProfessionProgress.applySync(payload.data()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(ProfessionProgress::clear));
        ClientPlayNetworking.registerGlobalReceiver(OpenProfessionScreenPayload.TYPE, (payload, context) -> {
            Profession profession = payload.profession().isEmpty() ? null : Profession.byId(payload.profession());
            String perk = payload.perk().isEmpty() ? null : payload.perk();
            show(create(profession, null, perk));
        });
    }
}
