package com.example.mod_template.jeweler;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/**
 * What the jeweler keeps: the week of the last «Серце каменю» legendary, the week of the last «Шедевр», and the day and
 * uses of «Жива оправа».
 */
public final class JewelerData {

    public static final Codec<JewelerData> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.LONG.optionalFieldOf("heart_week", -1L).forGetter(d -> d.heartWeek),
        Codec.LONG.optionalFieldOf("artifact_week", -1L).forGetter(d -> d.artifactWeek),
        Codec.LONG.optionalFieldOf("living_day", -1L).forGetter(d -> d.livingDay),
        Codec.INT.optionalFieldOf("living_uses", 0).forGetter(d -> d.livingUses)
    ).apply(i, JewelerData::new));

    public static final AttachmentType<JewelerData> ATTACHMENT = AttachmentRegistry.create(
        ModTemplate.id("jeweler_data"), builder -> builder.persistent(CODEC).copyOnDeath().initializer(JewelerData::new));

    long heartWeek;
    long artifactWeek;
    long livingDay;
    int livingUses;

    public JewelerData() {
        this(-1, -1, -1, 0);
    }

    private JewelerData(long heartWeek, long artifactWeek, long livingDay, int livingUses) {
        this.heartWeek = heartWeek;
        this.artifactWeek = artifactWeek;
        this.livingDay = livingDay;
        this.livingUses = livingUses;
    }

    public static JewelerData of(ServerPlayer player) {
        return player.getAttachedOrCreate(ATTACHMENT);
    }
}
