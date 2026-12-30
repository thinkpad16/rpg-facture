package com.example.mod_template.client.quest;

import com.example.mod_template.client.quest.npc.NpcsLdJournalClient;
import com.example.mod_template.quest.npc.MentorNpcs;

/** NPCs_LD's journal for the rest of the client, whether or not the NPCs_LD at hand has one. */
public final class QuestJournal {

    private QuestJournal() {
    }

    /** The quests stand in the journal and on the screen by NPCs_LD's own hand: this mod's card is not needed. */
    public static boolean shown() {
        return MentorNpcs.JOURNAL && NpcsLdJournalClient.shown();
    }

    /** @param quest {@code alchemist/gate_2} */
    public static void open(String quest) {
        if (MentorNpcs.JOURNAL) {
            NpcsLdJournalClient.open(quest);
        }
    }
}
