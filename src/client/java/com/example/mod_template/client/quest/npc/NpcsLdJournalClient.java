package com.example.mod_template.client.quest.npc;

import com.example.mod_template.ModTemplate;
import net.ledok.npcsld.client.quest.ClientJournal;
import net.ledok.npcsld.client.quest.QuestJournalScreen;

/** The client half of NPCs_LD's journal; loaded only when that NPCs_LD has one. */
public final class NpcsLdJournalClient {

    private NpcsLdJournalClient() {
    }

    public static boolean shown() {
        return ClientJournal.has(ModTemplate.id("quests"));
    }

    public static void open(String quest) {
        QuestJournalScreen.open(ModTemplate.id(quest));
    }
}
