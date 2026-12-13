package com.example.mod_template.mining;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/** What the miner keeps: veins split (for «Серце Гори»), the day of the Awakening, the last «Друге дихання» and ward. */
public final class MinerData {

    public static final Codec<MinerData> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.INT.fieldOf("veins").forGetter(d -> d.veins),
        Codec.LONG.fieldOf("king_day").forGetter(d -> d.kingDay),
        Codec.LONG.fieldOf("wind_at").forGetter(d -> d.windAt),
        Codec.LONG.fieldOf("ward_at").forGetter(d -> d.wardAt)
    ).apply(i, MinerData::new));

    public static final AttachmentType<MinerData> ATTACHMENT = AttachmentRegistry.create(
        ModTemplate.id("miner_data"), builder -> builder.persistent(CODEC).copyOnDeath().initializer(MinerData::new));

    int veins;
    long kingDay;
    long windAt;
    long wardAt;

    public MinerData() {
        this(0, -1, -100000, -100000);
    }

    private MinerData(int veins, long kingDay, long windAt, long wardAt) {
        this.veins = veins;
        this.kingDay = kingDay;
        this.windAt = windAt;
        this.wardAt = wardAt;
    }

    public static MinerData of(ServerPlayer player) {
        return player.getAttachedOrCreate(ATTACHMENT);
    }

    /** One more vein split; returns the count. */
    public int countVein() {
        return ++veins;
    }
}
