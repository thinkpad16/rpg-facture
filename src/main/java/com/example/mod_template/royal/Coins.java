package com.example.mod_template.royal;

import com.example.mod_template.ModTemplate;
import java.lang.reflect.Method;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongConsumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * The coins of Economy_LD, reached by name so the mod stands on its own without it. Its database answers later and on
 * another thread; every answer here comes back on the server's own.
 */
public final class Coins {

    private static final String MANAGER = "net.ledok.economy_ld.manager.EconomyManager";
    private static Method instance;
    private static Method running;
    private static Method peek;
    private static Method take;
    private static Method give;
    private static boolean looked;

    private Coins() {
    }

    private static Object manager() {
        if (!looked) {
            looked = true;
            if (FabricLoader.getInstance().isModLoaded("economy_ld")) {
                try {
                    Class<?> c = Class.forName(MANAGER);
                    Method get = c.getMethod("getInstance");
                    running = c.getMethod("isRunning");
                    peek = c.getMethod("peekBalance", UUID.class);
                    take = c.getMethod("take", UUID.class, String.class, long.class, String.class, String.class);
                    give = c.getMethod("give", UUID.class, String.class, long.class, String.class, String.class);
                    instance = get;
                } catch (ReflectiveOperationException e) {
                    ModTemplate.LOGGER.warn("Economy_LD is here, but its manager is not the one we know: crafts ask for no coins", e);
                }
            }
        }
        try {
            Object m = instance == null ? null : instance.invoke(null);
            return m != null && (boolean) running.invoke(m) ? m : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Whether the pack has coins at all. Where it has none, nothing asks for them. */
    public static boolean exist() {
        manager();
        return instance != null;
    }

    /** Whether the pack has coins, asked without waking the bank: for the client's words. */
    public static boolean installed() {
        return FabricLoader.getInstance().isModLoaded("economy_ld");
    }

    /** Whether the bank answers right now. */
    public static boolean open() {
        return manager() != null;
    }

    /** Gives coins to a player who is here; {@code then} hears whether the bank took them, so what was paid with can be handed back. */
    public static void give(ServerPlayer player, long amount, String note, java.util.function.Consumer<Boolean> then) {
        if (amount <= 0 || !exist()) {
            then.accept(false);
            return;
        }
        call(player.server, give, x -> then.accept(!Boolean.FALSE.equals(x)), (Object) Boolean.FALSE, player.getUUID(),
            player.getGameProfile().getName(), amount, "professions", note);
    }

    /** The player's balance, or -1 when there are no coins or the bank does not answer. */
    public static void balance(ServerPlayer player, LongConsumer then) {
        call(player.server, peek, then, -1L, player.getUUID());
    }

    /** Takes coins; {@code then} hears whether they were really taken. With no coins in the pack everything is paid. */
    public static void take(ServerPlayer player, long amount, String note, java.util.function.Consumer<Boolean> then) {
        if (amount <= 0 || !exist()) {
            then.accept(true);
            return;
        }
        call(player.server, take, then::accept, false, player.getUUID(), player.getGameProfile().getName(), amount, "professions", note);
    }

    /** Gives coins (back, or as a payment); a failure is written to the log with whom and how much. */
    public static void give(MinecraftServer server, UUID who, String name, long amount, String note) {
        if (amount > 0 && exist()) {
            call(server, give, x -> {
                if (x == Boolean.FALSE) {
                    ModTemplate.LOGGER.error("Economy_LD did not take {} coins for {} ({}): {}", amount, name, who, note);
                    com.example.mod_template.royal.Parcels.tell(server, who, net.minecraft.network.chat.Component
                        .translatable("message.mod_template.coins.lost", amount).withStyle(net.minecraft.ChatFormatting.RED));
                }
            }, (Object) Boolean.FALSE, who, name, amount, "professions", note);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> void call(MinecraftServer server, Method method, java.util.function.Consumer<T> then, T failed, Object... args) {
        Object m = manager();
        if (m == null) {
            then.accept(failed);
            return;
        }
        try {
            ((CompletableFuture<T>) method.invoke(m, args)).whenComplete((value, error) -> server.execute(() -> {
                if (error != null) {
                    ModTemplate.LOGGER.warn("Economy_LD answered with an error", error);
                }
                then.accept(error != null ? failed : value);
            }));
        } catch (ReflectiveOperationException | RuntimeException e) {
            ModTemplate.LOGGER.warn("Economy_LD could not be asked", e);
            then.accept(failed);
        }
    }

    private static void call(MinecraftServer server, Method method, LongConsumer then, long failed, Object... args) {
        Coins.<Long>call(server, method, (java.util.function.Consumer<Long>) v -> then.accept(v == null ? failed : v), (Long) failed, args);
    }
}
