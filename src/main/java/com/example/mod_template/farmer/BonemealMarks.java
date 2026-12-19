package com.example.mod_template.farmer;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * Crops ripened with bone meal. The plant is marked where bone meal lands on it; the mark is taken off when the plant
 * is harvested or broken. A marked harvest pays {@value HarvestDiary#BONEMEAL_PERCENT}% and is never royal. Marks are
 * kept on the chunk, so they survive a restart.
 */
public final class BonemealMarks {

    private static final Codec<Set<Long>> CODEC = Codec.LONG.listOf().xmap(HashSet::new, List::copyOf);

    public static final AttachmentType<Set<Long>> ATTACHMENT = AttachmentRegistry.create(
        ModTemplate.id("bonemeal_marks"), builder -> builder.persistent(CODEC)
            .syncWith(net.minecraft.network.codec.ByteBufCodecs.fromCodec(CODEC), net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.all()));

    private BonemealMarks() {
    }

    public static void init() {
        // touching the class registers the attachment
    }

    public static void mark(ServerLevel level, BlockPos pos) {
        ChunkAccess chunk = level.getChunk(pos);
        Set<Long> marks = new HashSet<>(chunk.getAttachedOrElse(ATTACHMENT, Set.of()));
        if (marks.add(pos.asLong())) {
            chunk.setAttached(ATTACHMENT, marks);
            chunk.setUnsaved(true);
        }
    }

    public static boolean isMarked(net.minecraft.world.level.Level level, BlockPos pos) {
        Set<Long> marks = level.getChunk(pos).getAttached(ATTACHMENT);
        return marks != null && marks.contains(pos.asLong());
    }

    /** Takes the mark off the plant; true when it was there. */
    public static boolean take(ServerLevel level, BlockPos pos) {
        ChunkAccess chunk = level.getChunk(pos);
        Set<Long> marks = chunk.getAttached(ATTACHMENT);
        if (marks == null || !marks.contains(pos.asLong())) {
            return false;
        }
        Set<Long> left = new HashSet<>(marks);
        left.remove(pos.asLong());
        if (left.isEmpty()) {
            chunk.removeAttached(ATTACHMENT);
        } else {
            chunk.setAttached(ATTACHMENT, left);
        }
        chunk.setUnsaved(true);
        return true;
    }
}
