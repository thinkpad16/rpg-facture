package com.example.mod_template.quest.npc;

import com.example.mod_template.quest.Mentors;
import com.example.mod_template.quest.Quest;
import com.example.mod_template.quest.QuestLog;
import com.example.mod_template.quest.QuestView;
import java.util.List;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** The mentors for the rest of the mod, whether or not NPCs_LD is there. */
public final class MentorNpcs {

    public static final boolean PRESENT = FabricLoader.getInstance().isModLoaded("npcs_ld");

    /** This NPCs_LD has a quest journal of its own (older ones do not). */
    public static final boolean JOURNAL = PRESENT
        && MentorNpcs.class.getClassLoader().getResource("net/ledok/npcsld/quest/QuestJournal.class") != null;

    private MentorNpcs() {
    }

    /** Brings the player's journal up to date, if there is one and something in it changed. */
    public static void journal(ServerPlayer p, QuestView view) {
        if (JOURNAL) {
            NpcsLdJournal.send(p, view);
        }
    }

    /** The player went away; the next time the journal starts empty. */
    public static void left(UUID player) {
        if (JOURNAL) {
            NpcsLdJournal.forget(player);
        }
    }

    /** The quests, the dialogs or the settings may be others now. */
    public static void changed() {
        if (JOURNAL) {
            NpcsLdJournal.again();
        }
    }

    @Nullable
    public static Entity spawn(ServerLevel level, String mentor, Vec3 pos, float yaw) {
        return PRESENT ? NpcsLdMentors.spawn(level, mentor, pos, yaw) : null;
    }

    /** Whether this is one of the mentors, placed by the quest command or by NPCs_LD's own. */
    public static boolean is(Entity entity) {
        return PRESENT && NpcsLdMentors.is(entity);
    }

    /** The mentor as an entity, when its chunk is loaded. */
    @Nullable
    public static Entity find(MinecraftServer server, String mentor) {
        Mentors.Seen s = Mentors.get(server).all().get(mentor);
        ServerLevel level = s == null ? null : server.getLevel(s.pos().dimension());
        return level == null ? null : level.getEntity(s.entity());
    }

    static void remember(MinecraftServer server, String mentor, Entity npc, String dialog) {
        Mentors.get(server).see(mentor, npc.getUUID(), GlobalPos.of(npc.level().dimension(), npc.blockPosition()), dialog);
    }

    /** Sets the numbers the mentor's dialog gives the part that has just begun, for a quest moved on by a command. */
    public static void tasks(MinecraftServer server, Quest q, QuestLog.Active a) {
        if (PRESENT) {
            NpcsLdDialogs.tasks(server, q, a);
        }
    }

    /**
     * Gives what the mentor's dialog gives at the end of the quest, for a quest finished without a talk.
     *
     * @param again after a crash: only what the player's own file has lost (things and experience), not coins or commands
     */
    public static void reward(ServerPlayer p, Quest q, boolean again) {
        if (PRESENT) {
            NpcsLdDialogs.reward(p, q, again);
        }
    }

    /** What the dialogs lack for this quest to be taken, handed in and rewarded. */
    public static List<String> faults(MinecraftServer server, Quest q) {
        return PRESENT ? NpcsLdDialogs.faults(server, q) : List.of();
    }
}
