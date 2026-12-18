package com.example.mod_template.mining;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/**
 * Persistent Miner player state:
 * <ul>
 *   <li>Veins split (for «Серце Гори»);</li>
 *   <li>King-under-the-Mountain daily cooldown &amp; active 3-minute «Благословення надр» window;</li>
 *   <li>Second Wind &amp; Lava Ward cooldowns;</li>
 *   <li>Dual opt-out Legendary (★★★★) vein chat preferences ({@code announceOwn} &amp; {@code receiveLegendChat}) + smelt counter.</li>
 * </ul>
 */
public final class MinerData {

    public static final Codec<MinerData> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.INT.optionalFieldOf("veins", 0).forGetter(d -> d.veins),
        Codec.LONG.optionalFieldOf("king_day", -1L).forGetter(d -> d.kingDay),
        Codec.LONG.optionalFieldOf("wind_at", -100000L).forGetter(d -> d.windAt),
        Codec.LONG.optionalFieldOf("ward_at", -100000L).forGetter(d -> d.wardAt),
        Codec.LONG.optionalFieldOf("blessing_until", 0L).forGetter(d -> d.blessingUntil),
        Codec.BOOL.optionalFieldOf("announce_own", true).forGetter(d -> d.announceOwn),
        Codec.BOOL.optionalFieldOf("receive_legend_chat", true).forGetter(d -> d.receiveLegendChat),
        Codec.INT.optionalFieldOf("smelted_batches", 0).forGetter(d -> d.smeltedBatches)
    ).apply(i, MinerData::new));

    public static final AttachmentType<MinerData> ATTACHMENT = AttachmentRegistry.create(
        ModTemplate.id("miner_data"), builder -> builder.persistent(CODEC).copyOnDeath().initializer(MinerData::new));

    int veins;
    long kingDay;
    long windAt;
    long wardAt;
    long blessingUntil;
    private boolean announceOwn;
    private boolean receiveLegendChat;
    private int smeltedBatches;

    public MinerData() {
        this(0, -1L, -100000L, -100000L, 0L, true, true, 0);
    }

    private MinerData(int veins, long kingDay, long windAt, long wardAt, long blessingUntil,
                      boolean announceOwn, boolean receiveLegendChat, int smeltedBatches) {
        this.veins = veins;
        this.kingDay = kingDay;
        this.windAt = windAt;
        this.wardAt = wardAt;
        this.blessingUntil = blessingUntil;
        this.announceOwn = announceOwn;
        this.receiveLegendChat = receiveLegendChat;
        this.smeltedBatches = smeltedBatches;
    }

    public static MinerData of(ServerPlayer player) {
        return player.getAttachedOrCreate(ATTACHMENT);
    }

    /** One more vein split; returns the count. */
    public int countVein() {
        return ++veins;
    }

    public int veinsSplit() {
        return veins;
    }

    public int countSmeltBatch() {
        return ++smeltedBatches;
    }

    public int smeltedBatches() {
        return smeltedBatches;
    }

    public boolean hasBlessing(long gameTime) {
        return blessingUntil > gameTime;
    }

    public boolean announceOwn() {
        return announceOwn;
    }

    public void setAnnounceOwn(boolean announceOwn) {
        this.announceOwn = announceOwn;
    }

    public boolean receiveLegendChat() {
        return receiveLegendChat;
    }

    public void setReceiveLegendChat(boolean receiveLegendChat) {
        this.receiveLegendChat = receiveLegendChat;
    }
}
