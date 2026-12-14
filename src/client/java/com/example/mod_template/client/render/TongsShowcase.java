package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.forge.ForgeTongsItem;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.ForgingRecipes;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/**
 * Dev only ({@code -PtongsShow}): puts one piece after another in the player's tongs (a dagger, swords, a claymore, a
 * spear, an axe, a chestplate, a blank, an ingot) and photographs each in first person and from the side. Screenshots
 * go to {@code run/screenshots/tongs_*.png}.
 */
public final class TongsShowcase {

    /** Blanks of these (what tongs carry between hearth and anvil), and a plain ingot. */
    private static String[] pieces = {
        "rogues:iron_dagger", "minecraft:iron_sword", "paladins:iron_claymore", "arsenal:iron_spear",
        "minecraft:iron_axe", "minecraft:iron_chestplate", "paladins:iron_great_hammer", "minecraft:iron_ingot"
    };
    private static final int STEP = 14;
    private static int ticks;
    private static float yaw;

    private TongsShowcase() {
    }

    public static void register() {
        if (!Boolean.getBoolean("mod_template.tongsShow")) {
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(TongsShowcase::tick);
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null || ticks < 0) {
            return;
        }
        int t = ++ticks;
        MinecraftServer server = mc.getSingleplayerServer();
        if (t == 140) {
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayers().get(0);
                p.setGameMode(GameType.CREATIVE);
                server.overworld().setDayTime(6000);
                int x0 = 10554;
                int z0 = 9640;
                try {
                    String[] xz = java.nio.file.Files.readString(server.getWorldPath(
                        net.minecraft.world.level.storage.LevelResource.ROOT).resolve("mod_template_testground.txt")).trim().split("\\s+");
                    x0 = Integer.parseInt(xz[0]);
                    z0 = Integer.parseInt(xz[1]);
                } catch (Exception ignored) {
                }
                // the open floor in front of the hub, looking away from the booths
                p.teleportTo(server.overworld(), x0 + 8.5, 121, z0 + 16.5, 0f, 12f);
            });
            yaw = 0f;
            // every piece the smith forges, as a blank, then a bar
            java.util.List<String> ids = new java.util.ArrayList<>();
            for (var r : ForgingRecipes.CLIENT.all()) {
                String id = BuiltInRegistries.ITEM.getKey(r.result()).toString();
                if (!ids.contains(id)) {
                    ids.add(id);
                }
            }
            ids.add("minecraft:iron_ingot");
            String only = System.getProperty("mod_template.tongsShowOnly");
            if (only != null) {
                ids.removeIf(id -> java.util.Arrays.stream(only.split(",")).noneMatch(id::endsWith));
            }
            pieces = ids.toArray(String[]::new);
            ModTemplate.LOGGER.info("Tongs showcase: {} pieces", pieces.length);
            return;
        }
        if (t < 150) {
            return;
        }
        int k = (t - 150) / STEP;
        int phase = (t - 150) % STEP;
        if (k >= pieces.length * 2) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            ModTemplate.LOGGER.info("Tongs showcase done");
            ticks = -1;
            return;
        }
        int piece = k % pieces.length;
        boolean side = k < pieces.length;
        // a still camera whatever happens to the window: no screen, a fixed look over the open floor
        if (mc.screen != null) {
            mc.setScreen(null);
        }
        mc.player.setYRot(yaw);
        mc.player.setYHeadRot(yaw);
        mc.player.setXRot(side ? 0f : 12f);
        if (phase == 0) {
            mc.options.setCameraType(side ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
            String id = pieces[piece];
            server.execute(() -> hold(server, id));
        } else if (phase == STEP - 2) {
            String name = "tongs_" + (side ? "side_" : "fp_") + String.format("%03d", piece) + "_" + pieces[piece].replaceAll(".*:", "") + ".png";
            Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), c -> { });
        }
    }

    private static void hold(MinecraftServer server, String id) {
        ServerPlayer p = server.getPlayerList().getPlayers().get(0);
        ItemStack metal;
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        var recipe = ForgingRecipes.SERVER.forResult(item);
        if (recipe != null) {
            metal = ForgeWork.makeBlank(recipe, List.of(new ItemStack(Items.IRON_INGOT, 4), new ItemStack(Items.STICK)),
                true, server.registryAccess());
            // beaten out to its shape, as it is carried to the quench
            for (int i = 0; i < recipe.strikes(); i++) {
                metal = ForgeWork.strike(metal, 1f, ForgingRecipes.SERVER, server.registryAccess(), 0L);
            }
        } else {
            metal = new ItemStack(item);
        }
        ModTemplate.LOGGER.info("Tongs showcase: {} -> {} (recipe {})", id, metal, recipe != null);
        ItemStack tongs = new ItemStack(ModItems.FORGE_TONGS);
        ForgeTongsItem.clampMetal(tongs, metal, 900f, server.overworld().getGameTime(), server.registryAccess());
        p.setItemInHand(InteractionHand.MAIN_HAND, tongs);
    }
}
