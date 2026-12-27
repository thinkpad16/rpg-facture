package com.example.mod_template.compat;

import com.example.mod_template.ModTemplate;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;

/**
 * Whose land it is. Open Parties and Claims guards ordinary clicks and breaking by itself; whatever this mod does past
 * them (harvest and strike packets, wide harvests, growth, mobs it calls) has to ask here first. Without that mod only
 * the game's own rules (spawn protection, world border) count. Only {@link OpacClaims} names its classes.
 */
public final class Claims {

    private static final boolean PRESENT = FabricLoader.getInstance().isModLoaded("openpartiesandclaims");
    /** Another version of the claims mod: its classes do not fit, and will not until the game is restarted. */
    private static boolean misfit;
    private static boolean broken;

    private Claims() {
    }

    public static void init() {
        ask(false, () -> {
            OpacClaims.init();
            return true;
        });
    }

    /** Whether anybody owns this chunk. When the claims cannot be read, every chunk counts as claimed. */
    public static boolean claimed(MinecraftServer server, ResourceLocation dimension, ChunkPos chunk) {
        return PRESENT && ask(true, () -> OpacClaims.claimed(server, dimension, chunk));
    }

    /** The claims are there but cannot be read: a star must not fall, but a quest must not stand still because of it. */
    public static boolean unknown() {
        return broken;
    }

    public static void reset() {
        broken = misfit;
    }

    /** Whether the player may break, plant or grow this block: their own land, a friend's who lets them, or nobody's. */
    public static boolean mayChange(Player player, BlockPos pos) {
        return player.level().mayInteract(player, pos)
            && (!PRESENT || !(player instanceof ServerPlayer sp) || ask(true, () -> OpacClaims.mayTouch(sp, pos, true)));
    }

    /** The same for a vein or a carpet of moss that lies in several chunks: one word for each chunk, and all must agree. */
    public static boolean mayChange(ServerPlayer player, Iterable<BlockPos> all) {
        Set<Long> asked = new HashSet<>();
        for (BlockPos pos : all) {
            if (asked.add(ChunkPos.asLong(pos)) && !mayChange(player, pos)) {
                return false;
            }
        }
        return true;
    }

    /** Whether the player may work at this block (an anvil, a table) without breaking it. */
    public static boolean mayUse(ServerPlayer player, BlockPos pos) {
        return !PRESENT || ask(true, () -> OpacClaims.mayTouch(player, pos, false));
    }

    /** Whether the player may feed or lead away this animal. */
    public static boolean mayTouch(ServerPlayer player, Entity animal) {
        return !PRESENT || ask(true, () -> OpacClaims.mayTouch(player, animal));
    }

    /** Passes the answer on, and says why nothing happens when it is «no». */
    public static boolean orTell(ServerPlayer player, boolean may) {
        if (!may) {
            player.displayClientMessage(Component.translatable("message.mod_template.claimed").withStyle(ChatFormatting.RED), true);
        }
        return may;
    }

    private static boolean ask(boolean otherwise, BooleanSupplier question) {
        if (!PRESENT || broken) {
            return otherwise;
        }
        try {
            return question.getAsBoolean();
        } catch (LinkageError | RuntimeException e) {
            broken = true;
            misfit = e instanceof LinkageError;
            ModTemplate.LOGGER.error("Open Parties and Claims is here, but does not answer: the star will not fall, "
                + "and harvests cannot be kept out of claims", e);
            return otherwise;
        }
    }
}
