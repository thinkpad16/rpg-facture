package com.example.mod_template.net;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.config.OreGlobalSettings;
import com.example.mod_template.config.OreSettingsManager;
import com.example.mod_template.config.OreTierSettings;
import com.example.mod_template.ore.RpgOreTier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.EnumMap;

/**
 * Server -> Client payload synchronizing active datapack/config RPG ore settings on join and on {@code /reload}.
 */
public record OreConfigSyncPayload(
    OreGlobalSettings global,
    EnumMap<RpgOreTier, OreTierSettings> tiers
) implements CustomPacketPayload {

    public static final Type<OreConfigSyncPayload> TYPE = new Type<>(ModTemplate.id("ore_config_sync"));

    public static final StreamCodec<FriendlyByteBuf, OreConfigSyncPayload> CODEC = StreamCodec.of(
        OreConfigSyncPayload::write,
        OreConfigSyncPayload::read
    );

    public static OreConfigSyncPayload fromSnapshot(OreSettingsManager.Snapshot snapshot) {
        EnumMap<RpgOreTier, OreTierSettings> copy = new EnumMap<>(RpgOreTier.class);
        for (RpgOreTier t : RpgOreTier.values()) {
            copy.put(t, snapshot.tier(t));
        }
        return new OreConfigSyncPayload(snapshot.global(), copy);
    }

    private static void write(FriendlyByteBuf buf, OreConfigSyncPayload payload) {
        payload.global.writeToBuf(buf);
        for (RpgOreTier t : RpgOreTier.values()) {
            OreTierSettings s = payload.tiers.getOrDefault(t, OreTierSettings.defaultsFor(t));
            s.writeToBuf(buf);
        }
    }

    private static OreConfigSyncPayload read(FriendlyByteBuf buf) {
        OreGlobalSettings global = OreGlobalSettings.readFromBuf(buf);
        EnumMap<RpgOreTier, OreTierSettings> tiers = new EnumMap<>(RpgOreTier.class);
        for (RpgOreTier t : RpgOreTier.values()) {
            tiers.put(t, OreTierSettings.readFromBuf(buf));
        }
        return new OreConfigSyncPayload(global, tiers);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
