package com.example.mod_template.client.craft;

import com.example.mod_template.craft.MasterAtWork;
import com.example.mod_template.craft.WorkPose;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;

/** Which of the players in sight are at what work. Drawn only where Player Animation Lib is installed. */
public final class WorkPoses {
    private static final Int2ObjectMap<WorkPose> AT_WORK = new Int2ObjectOpenHashMap<>();

    private WorkPoses() {
    }

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(MasterAtWork.Pose.TYPE, (payload, context) -> {
            WorkPose pose = WorkPose.byId(payload.pose());
            if (pose == WorkPose.NONE) {
                AT_WORK.remove(payload.entity());
            } else {
                AT_WORK.put(payload.entity(), pose);
            }
        });
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> AT_WORK.remove(entity.getId()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(AT_WORK::clear));
        if (FabricLoader.getInstance().isModLoaded("playeranimator")) {
            com.example.mod_template.client.compat.playeranim.WorkAnimation.register();
        }
    }

    public static WorkPose of(int entity) {
        WorkPose pose = AT_WORK.get(entity);
        return pose == null ? WorkPose.NONE : pose;
    }
}
