package com.example.mod_template.smith;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/** What the smith keeps: when they last mended an ally's armour on the road («Ремонт у поході»). */
public final class SmithData {

    public static final Codec<SmithData> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.LONG.listOf().fieldOf("repairs").forGetter(d -> d.repairs)
    ).apply(i, SmithData::new));

    public static final AttachmentType<SmithData> ATTACHMENT = AttachmentRegistry.create(
        ModTemplate.id("smith_data"), builder -> builder.persistent(CODEC).copyOnDeath().initializer(SmithData::new));

    final List<Long> repairs;

    public SmithData() {
        this(List.of());
    }

    private SmithData(List<Long> repairs) {
        this.repairs = new ArrayList<>(repairs);
    }

    public static SmithData of(ServerPlayer player) {
        return player.getAttachedOrCreate(ATTACHMENT);
    }

    /** Takes one of {@code perHour} mends in the last hour of game time; false when they are spent. */
    boolean takeRepair(long now, int perHour) {
        repairs.removeIf(t -> now - t >= 72000L);
        if (repairs.size() >= perHour) {
            return false;
        }
        repairs.add(now);
        return true;
    }
}
