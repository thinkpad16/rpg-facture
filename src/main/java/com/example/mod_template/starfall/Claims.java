package com.example.mod_template.starfall;

import com.example.mod_template.ModTemplate;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;

/**
 * The claims of Open Parties and Claims, asked by name so the mod stands on its own without it. If it is there but cannot
 * be asked, every chunk counts as claimed: the star rather does not fall than falls on somebody's home.
 */
final class Claims {

    private static final String API = "xaero.pac.common.server.api.OpenPACServerAPI";
    private static Method server;
    private static Method manager;
    private static Method claim;
    private static boolean looked;
    private static boolean broken;

    private Claims() {
    }

    static boolean claimed(MinecraftServer mc, ResourceLocation dimension, ChunkPos chunk) {
        if (!FabricLoader.getInstance().isModLoaded("openpartiesandclaims")) {
            return false;
        }
        if (!looked) {
            looked = true;
            try {
                Class<?> api = Class.forName(API);
                server = api.getMethod("get", MinecraftServer.class);
                manager = api.getMethod("getServerClaimsManager");
                claim = manager.getReturnType().getMethod("get", ResourceLocation.class, ChunkPos.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                broken = true;
                ModTemplate.LOGGER.error("Open Parties and Claims is here, but its claims cannot be read: the star will not fall", e);
            }
        }
        if (broken) {
            return true;
        }
        try {
            return claim.invoke(manager.invoke(server.invoke(null, mc)), dimension, chunk) != null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            broken = true;
            ModTemplate.LOGGER.error("The claims stopped answering: the star will not fall", e);
            return true;
        }
    }

    static void reset() {
        broken = looked && server == null;
    }
}
