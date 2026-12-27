package com.example.mod_template.craft;

import com.example.mod_template.ModTemplate;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** Tells everyone near a master what work they are at, so that they see the master work and not just stand there. */
public final class MasterAtWork {

    /** Server → client: this player stands so now ({@link WorkPose#NONE}: the work is over). */
    public record Pose(int entity, int pose) implements CustomPacketPayload {
        public static final Type<Pose> TYPE = new Type<>(ModTemplate.id("master_pose"));
        public static final StreamCodec<ByteBuf, Pose> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Pose::entity, ByteBufCodecs.VAR_INT, Pose::pose, Pose::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private record Shown(WorkPose pose, int until, ResourceKey<Level> dim, int entity) {
    }

    private static final Map<UUID, Shown> SHOWN = new HashMap<>();

    private MasterAtWork() {
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(Pose.TYPE, Pose.CODEC);
        EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
            Shown s = SHOWN.get(entity.getUUID());
            if (s != null && s.entity() == entity.getId()) {
                send(viewer, entity.getId(), s.pose());
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> SHOWN.remove(handler.getPlayer().getUUID()));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (SHOWN.isEmpty() || server.getTickCount() % 10 != 0) {
                return;
            }
            for (Iterator<Map.Entry<UUID, Shown>> it = SHOWN.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<UUID, Shown> e = it.next();
                Shown s = e.getValue();
                ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
                if (player == null) {
                    it.remove();
                } else if (server.getTickCount() >= s.until() || !player.isAlive() || player.getId() != s.entity()
                    || !player.level().dimension().equals(s.dim())) {
                    it.remove();
                    tell(player, WorkPose.NONE);
                }
            }
        });
    }

    /** The player is at this work for up to so many ticks, or until {@link #stop}. */
    public static void show(ServerPlayer player, WorkPose pose, int ticks) {
        if (pose == WorkPose.NONE) {
            stop(player);
            return;
        }
        Shown before = SHOWN.put(player.getUUID(),
            new Shown(pose, player.server.getTickCount() + ticks, player.level().dimension(), player.getId()));
        if (before == null || before.pose() != pose || before.entity() != player.getId()) {
            tell(player, pose);
        }
    }

    public static void stop(ServerPlayer player) {
        if (SHOWN.remove(player.getUUID()) != null) {
            tell(player, WorkPose.NONE);
        }
    }

    private static void tell(ServerPlayer player, WorkPose pose) {
        send(player, player.getId(), pose);
        for (ServerPlayer viewer : PlayerLookup.tracking(player)) {
            if (viewer != player) {
                send(viewer, player.getId(), pose);
            }
        }
    }

    private static void send(ServerPlayer to, int entity, WorkPose pose) {
        if (ServerPlayNetworking.canSend(to, Pose.TYPE)) {
            ServerPlayNetworking.send(to, new Pose(entity, pose.ordinal()));
        }
    }
}
