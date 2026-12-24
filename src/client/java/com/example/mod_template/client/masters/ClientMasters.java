package com.example.mod_template.client.masters;

import com.example.mod_template.orders.OrderPayloads;
import com.example.mod_template.research.Research;
import com.example.mod_template.royal.Masterwork;
import com.example.mod_template.royal.RoyalContent;
import com.example.mod_template.starfall.StarfallZone;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import org.jetbrains.annotations.Nullable;

/** The masters' windows, the traces of weapons and the falling star on the client. */
public final class ClientMasters {

    private ClientMasters() {
    }

    public static void register() {
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderType.cutout(), RoyalContent.STAR_LANTERN, RoyalContent.ETERNAL_BOUQUET,
            RoyalContent.GOLDEN_SCARECROW, RoyalContent.ORDER_BOARD, RoyalContent.RESEARCH_STAND, RoyalContent.MASTERWORK_TABLE);

        ClientPlayNetworking.registerGlobalReceiver(Masterwork.Open.TYPE, (payload, context) -> {
            if (context.client().screen instanceof MasterworkScreen s) {
                s.update(payload);
            } else if (free(context.client())) {
                context.client().setScreen(new MasterworkScreen(payload));
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(Research.Open.TYPE, (payload, context) -> {
            if (context.client().screen instanceof ResearchScreen s) {
                s.update(payload);
            } else if (free(context.client())) {
                context.client().setScreen(new ResearchScreen(payload));
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(OrderPayloads.Open.TYPE, (payload, context) -> {
            OrderBoardScreen open = board(context.client().screen);
            if (open != null) {
                open.update(payload);
            } else if (free(context.client())) {
                context.client().setScreen(new OrderBoardScreen(payload));
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(OrderPayloads.Part.TYPE, (payload, context) -> {
            OrderBoardScreen open = board(context.client().screen);
            if (open != null) {
                open.add(payload.orders());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(StarfallZone.TYPE, (payload, context) -> StarZone.set(payload));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> StarZone.set(null));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            WeaponTraces.tick(mc);
            StarZone.tick(mc);
        });
    }

    /** Dev checks: presses a button of a masters' window by its words. */
    public static boolean press(Screen screen, String words) {
        return screen instanceof WorkScreen w && w.press(words);
    }

    /** An answer that comes late must not take over another window the player has opened since. */
    private static boolean free(Minecraft mc) {
        return mc.screen == null;
    }

    @Nullable
    private static OrderBoardScreen board(@Nullable Screen screen) {
        return screen instanceof OrderBoardScreen b ? b : screen instanceof OrderNewScreen n ? n.board() : null;
    }
}
