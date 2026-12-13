package com.example.mod_template.jeweler;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/** What the jeweler keeps: the day of the last «Серце Каменю» and the week of the last Artifact. */
public final class JewelerData {

    public static final Codec<JewelerData> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.LONG.fieldOf("heart_day").forGetter(d -> d.heartDay),
        Codec.LONG.fieldOf("artifact_week").forGetter(d -> d.artifactWeek)
    ).apply(i, JewelerData::new));

    public static final AttachmentType<JewelerData> ATTACHMENT = AttachmentRegistry.create(
        ModTemplate.id("jeweler_data"), builder -> builder.persistent(CODEC).copyOnDeath().initializer(JewelerData::new));

    long heartDay;
    long artifactWeek;

    public JewelerData() {
        this(-1, -1);
    }

    private JewelerData(long heartDay, long artifactWeek) {
        this.heartDay = heartDay;
        this.artifactWeek = artifactWeek;
    }

    public static JewelerData of(ServerPlayer player) {
        return player.getAttachedOrCreate(ATTACHMENT);
    }
}
