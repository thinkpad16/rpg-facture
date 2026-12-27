package com.example.mod_template.client.quest.npc;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.client.quest.ClientQuests;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.quest.Quest;
import com.example.mod_template.quest.npc.NpcsLdMentors;
import com.example.mod_template.quest.npc.NpcsLdMentors.ChoiceIs;
import com.example.mod_template.quest.npc.NpcsLdMentors.CoinsGift;
import com.example.mod_template.quest.npc.NpcsLdMentors.ProfessionIs;
import com.example.mod_template.quest.npc.NpcsLdMentors.QuestDo;
import com.example.mod_template.quest.npc.NpcsLdMentors.QuestIs;
import com.example.mod_template.quest.npc.NpcsLdMentors.QuestTask;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.ledok.npcsld.api.NpcsLdClientAddon;
import net.ledok.npcsld.client.editor.Forms;
import net.ledok.npcsld.client.editor.Forms.Field;
import net.ledok.npcsld.client.editor.Forms.Field.Kind;
import net.ledok.npcsld.client.editor.Forms.Form;
import net.ledok.npcsld.client.editor.SuggestionPicker;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * The quests in NPCs_LD's dialog editor: forms with pickers in place of raw JSON, in the player's language. Loaded only
 * through that mod's own client entrypoint ({@code npcs_ld_client}).
 */
public final class NpcsLdForms implements NpcsLdClientAddon {

    private static final String QUESTS = "@mod_template_quests";
    private static final String ITEMS = "@mod_template_items";
    private static final String MOBS = "@entity_types";
    private static final List<String> STATES = List.of("offer", "active", "ready", "handed_in", "done", "later", "full", "lost");
    private static final List<String> DO = List.of("accept", "hand_in", "find_again", "choose");

    @Override
    public void registerClient() {
        SuggestionPicker.register(QUESTS, ClientQuests::ids, id -> id + " · " + I18n.get("quest.mod_template." + id.replace('/', '.')));
        SuggestionPicker.register(ITEMS, () -> {
            List<String> all = new ArrayList<>();
            BuiltInRegistries.ITEM.getTagNames().forEach(t -> all.add("#" + t.location()));
            BuiltInRegistries.ITEM.keySet().forEach(id -> all.add(id.toString()));
            return all;
        });
        forms();
        // the labels are plain strings, so they are made again whenever the language is
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() {
                return ModTemplate.id("npc_editor_forms");
            }

            @Override
            public void onResourceManagerReload(ResourceManager manager) {
                forms();
            }
        });
    }

    private static void forms() {
        Forms.group(ModTemplate.MOD_ID, tr("group"));
        List<String> professions = Arrays.stream(Profession.values()).map(Profession::id).toList();

        Forms.condition(NpcsLdMentors.QUEST_IS, tr("quest_is"), () -> new QuestIs("", "offer", 0), Form.of(
            field("quest", Kind.TEXT, List.of(QUESTS), QuestIs::quest, (c, s) -> new QuestIs(s.trim(), c.state(), c.part())),
            field("state", Kind.ENUM, STATES, QuestIs::state, (c, s) -> new QuestIs(c.quest(), s, c.part())),
            field("part", Kind.INT, List.of(), c -> "" + c.part(), (c, s) -> new QuestIs(c.quest(), c.state(), number(s, c.part(), 0, 99)))));
        Forms.condition(NpcsLdMentors.PROFESSION_IS, tr("profession_is"), () -> new ProfessionIs(professions.get(0), 0), Form.of(
            field("profession", Kind.ENUM, professions, ProfessionIs::profession, (c, s) -> new ProfessionIs(s, c.level())),
            field("level", Kind.INT, List.of(), c -> "" + c.level(),
                (c, s) -> new ProfessionIs(c.profession(), number(s, c.level(), 0, Profession.MAX_LEVEL)))));
        Forms.condition(NpcsLdMentors.CHOICE_IS, tr("choice_is"), () -> new ChoiceIs("", ""), Form.of(
            field("quest", Kind.TEXT, List.of(QUESTS), ChoiceIs::quest, (c, s) -> new ChoiceIs(s.trim(), c.value())),
            field("value", Kind.TEXT, List.of(), ChoiceIs::value, (c, s) -> new ChoiceIs(c.quest(), s.trim()))));

        Forms.action(NpcsLdMentors.QUEST_DO, tr("quest_do"), () -> new QuestDo("", "accept", 0, ""), Form.of(
            field("quest", Kind.TEXT, List.of(QUESTS), QuestDo::quest, (a, s) -> new QuestDo(s.trim(), a.go(), a.part(), a.value())),
            field("do", Kind.ENUM, DO, QuestDo::go, (a, s) -> new QuestDo(a.quest(), s, a.part(), a.value())),
            field("part", Kind.INT, List.of(), a -> "" + a.part(),
                (a, s) -> new QuestDo(a.quest(), a.go(), number(s, a.part(), 0, 99), a.value())),
            field("choice", Kind.TEXT, List.of(), QuestDo::value, (a, s) -> new QuestDo(a.quest(), a.go(), a.part(), s.trim()))));
        Forms.action(NpcsLdMentors.QUEST_TASK, tr("quest_task"),
            () -> new QuestTask("", 1, new Quest.Change(0, 0, List.of(), List.of(), "")), Form.of(
                field("quest", Kind.TEXT, List.of(QUESTS), QuestTask::quest, (a, s) -> new QuestTask(s.trim(), a.task(), a.change())),
                field("task", Kind.INT, List.of(), a -> "" + a.task(), (a, s) -> new QuestTask(a.quest(), number(s, a.task(), 1, 99), a.change())),
                field("count", Kind.INT, List.of(), a -> "" + a.change().count(), (a, s) -> with(a,
                    new Quest.Change(number(s, a.change().count(), 0, 100_000), a.change().stars(), a.change().items(), a.change().mobs(), a.change().text()))),
                field("stars", Kind.INT, List.of(), a -> "" + a.change().stars(), (a, s) -> with(a,
                    new Quest.Change(a.change().count(), number(s, a.change().stars(), 0, 4), a.change().items(), a.change().mobs(), a.change().text()))),
                field("items", Kind.LIST, List.of(ITEMS), a -> SuggestionPicker.joinList(a.change().items()), (a, s) -> with(a,
                    new Quest.Change(a.change().count(), a.change().stars(), SuggestionPicker.splitList(s), a.change().mobs(), a.change().text()))),
                field("mobs", Kind.LIST, List.of(MOBS), a -> SuggestionPicker.joinList(a.change().mobs()), (a, s) -> with(a,
                    new Quest.Change(a.change().count(), a.change().stars(), a.change().items(), SuggestionPicker.splitList(s), a.change().text()))),
                field("text", Kind.TEXT, List.of(), a -> a.change().text(), (a, s) -> with(a,
                    new Quest.Change(a.change().count(), a.change().stars(), a.change().items(), a.change().mobs(), s)))));
        Forms.action(NpcsLdMentors.COINS, tr("coins"), () -> new CoinsGift(50), Form.of(
            field("amount", Kind.INT, List.of(), a -> "" + a.amount(), (a, s) -> new CoinsGift(number(s, a.amount(), 0, 1_000_000)))));
    }

    private static QuestTask with(QuestTask a, Quest.Change change) {
        return new QuestTask(a.quest(), a.task(), change);
    }

    private static <T> Field<T> field(String label, Kind kind, List<String> options, Function<T, String> get, BiFunction<T, String, T> set) {
        return new Field<>(tr("field." + label), kind, options, get, set);
    }

    private static String tr(String key) {
        return I18n.get("ui.mod_template.npc_editor." + key);
    }

    /** What was typed, kept in bounds; the old number while it is not one yet. */
    private static int number(String typed, int old, int min, int max) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(typed.trim())));
        } catch (NumberFormatException e) {
            return typed.isBlank() ? min : old;
        }
    }
}
