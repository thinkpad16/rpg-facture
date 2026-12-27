package com.example.mod_template.quest.npc;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.quest.Mentors;
import com.example.mod_template.quest.Quest;
import com.example.mod_template.quest.QuestLog;
import com.example.mod_template.quest.npc.NpcsLdMentors.QuestDo;
import com.example.mod_template.quest.npc.NpcsLdMentors.QuestIs;
import com.example.mod_template.quest.npc.NpcsLdMentors.QuestTask;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.ledok.npcsld.dialog.DialogContext;
import net.ledok.npcsld.dialog.DialogFlags;
import net.ledok.npcsld.dialog.DialogGraph;
import net.ledok.npcsld.dialog.DialogManager;
import net.ledok.npcsld.dialog.Edge;
import net.ledok.npcsld.dialog.action.Action;
import net.ledok.npcsld.dialog.action.GiveItemAction;
import net.ledok.npcsld.dialog.action.XpAction;
import net.ledok.npcsld.dialog.node.ActionNode;
import net.ledok.npcsld.dialog.node.ConditionNode;
import net.ledok.npcsld.dialog.node.GraphNode;
import net.ledok.npcsld.dialog.node.GroupNode;
import net.ledok.npcsld.dialog.node.InputPinNode;
import net.ledok.npcsld.dialog.node.MergeNode;
import net.ledok.npcsld.dialog.node.OutputPinNode;
import net.ledok.npcsld.dialog.runtime.AmbientContext;
import net.ledok.npcsld.npc.NpcEntity;
import net.ledok.npcsld.util.Placeholders;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

/**
 * Reads the quests' side of the mentors' dialogs: the actions that follow «accept» or «hand in» are the tasks' numbers and
 * the reward. A talk runs them by itself; here they are found for a quest that moves on without one (a command, or a
 * reward lost in a crash). So the dialog is the only place where a reward is written.
 */
final class NpcsLdDialogs {

    private NpcsLdDialogs() {
    }

    /** The dialog the mentor really speaks with: the one the owner gave them, or the mod's own. */
    @Nullable
    static DialogGraph of(MinecraftServer server, String mentor) {
        Entity e = MentorNpcs.find(server, mentor);
        ResourceLocation id = e instanceof NpcEntity npc ? npc.data().dialog().orElse(null) : null;
        if (id == null) {
            Mentors.Seen s = Mentors.get(server).all().get(mentor);
            id = s == null || s.dialog().isEmpty() ? null : ResourceLocation.tryParse(s.dialog());
        }
        DialogGraph graph = id == null ? null : DialogManager.get().graph(id);
        return graph != null ? graph : DialogManager.get().graph(ModTemplate.id(mentor));
    }

    /**
     * Everything done right after the action {@code go} of a quest, up to the next line anybody says; null when the dialog
     * has no such action. The way leads through conditions about this quest («is it done now?»).
     */
    @Nullable
    static List<Action> after(@Nullable DialogGraph graph, String quest, String go, int part) {
        if (graph == null) {
            return null;
        }
        return after(new Place(graph, null, null), quest, go, part);
    }

    /** A graph the search stands in: the dialog itself, or the inside of one of its groups. */
    private record Place(DialogGraph graph, @Nullable GroupNode group, @Nullable Place outer) {
    }

    @Nullable
    private static List<Action> after(Place here, String quest, String go, int part) {
        for (GraphNode node : here.graph.nodes().values()) {
            if (node instanceof GroupNode group) {
                List<Action> inside = after(new Place(group.graph(), group, here), quest, go, part);
                if (inside != null) {
                    return inside;
                }
            }
            if (!(node instanceof ActionNode doing)) {
                continue;
            }
            List<Action> all = doing.actions();
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i) instanceof QuestDo d && d.quest().equals(quest) && d.go().equals(go)
                    && (part <= 0 || d.part() <= 0 || d.part() == part)) {
                    List<Action> found = new ArrayList<>(all.subList(i + 1, all.size()));
                    Set<GraphNode> seen = Collections.newSetFromMap(new IdentityHashMap<>());
                    seen.add(node);
                    follow(here, here.graph.outgoing(node.id()), quest, seen, found);
                    return found;
                }
            }
        }
        return null;
    }

    private static void follow(Place here, List<Edge> ways, String quest, Set<GraphNode> seen, List<Action> found) {
        for (Edge way : ways) {
            GraphNode next = here.graph.node(way.toNode());
            if (next instanceof GroupNode group) { // several ways may lead into a group, each by its own pin
                GraphNode pin = group.graph().node(way.toPort());
                pin = pin instanceof InputPinNode ? pin : group.firstFlowInput().orElse(null);
                if (pin != null && seen.add(pin)) {
                    follow(new Place(group.graph(), group, here), group.graph().outgoing(pin.id()), quest, seen, found);
                }
                continue;
            }
            if (next == null || !seen.add(next)) {
                continue;
            }
            if (next instanceof ActionNode doing) {
                found.addAll(doing.actions());
                follow(here, here.graph.outgoing(next.id()), quest, seen, found);
            } else if (next instanceof MergeNode) {
                follow(here, here.graph.outgoing(next.id()), quest, seen, found);
            } else if (next instanceof OutputPinNode && here.outer != null) {
                follow(here.outer, here.outer.graph.outgoing(here.group.id(), next.id()), quest, seen, found);
            } else if (next instanceof ConditionNode asks && asks.condition() instanceof QuestIs is && is.quest().equals(quest)) {
                follow(here, here.graph.outgoing(next.id(), "true"), quest, seen, found);
            }
        }
    }

    static void tasks(MinecraftServer server, Quest q, QuestLog.Active a) {
        List<Action> said = a.part() == 0 ? after(of(server, q.mentor()), q.id(), "accept", 0)
            : after(of(server, q.mentorOf(a.part() - 1)), q.id(), "hand_in", a.part());
        if (said == null) {
            return;
        }
        for (Action one : said) {
            if (one instanceof QuestTask t && t.quest().equals(q.id()) && t.task() <= a.tasks(q).size()) {
                a.change(t.task() - 1, t.change());
            }
        }
    }

    static void reward(ServerPlayer p, Quest q, boolean again) {
        String mentor = q.mentorOf(q.parts().size() - 1);
        List<Action> given = after(of(p.server, mentor), q.id(), "hand_in", q.parts().size());
        if (given == null) {
            ModTemplate.LOGGER.warn("The dialog of {} does not end the quest {}: no reward for {}", mentor, q.id(), p.getGameProfile().getName());
            return;
        }
        DialogContext talk = new Alone(new AmbientContext(p, MentorNpcs.find(p.server, mentor)));
        for (Action one : given) {
            if (!again || one instanceof GiveItemAction || one instanceof XpAction) {
                one.execute(talk);
            }
        }
    }

    static List<String> faults(MinecraftServer server, Quest q) {
        List<String> out = new ArrayList<>();
        if (after(of(server, q.mentor()), q.id(), "accept", 0) == null) {
            out.add(q.id() + ": у діалозі «" + q.mentor() + "» цей квест не можна взяти");
        }
        for (int part = 1; part <= q.parts().size(); part++) {
            String mentor = q.mentorOf(part - 1);
            List<Action> then = after(of(server, mentor), q.id(), "hand_in", part);
            if (then == null) {
                out.add(q.id() + ": у діалозі «" + mentor + "» не можна здати частину " + part);
            } else if (part == q.parts().size() && then.stream().allMatch(QuestTask.class::isInstance)) {
                out.add(q.id() + ": у діалозі «" + mentor + "» немає нагороди");
            }
        }
        return out;
    }

    /** A reward without a talk: nothing to close or open, but commands of the owner's still run. */
    private record Alone(AmbientContext base) implements DialogContext {
        @Override
        public ServerPlayer player() {
            return base.player();
        }

        @Override
        public Entity npc() {
            return base.npc();
        }

        @Override
        public DialogFlags flags() {
            return base.flags();
        }

        @Override
        public void runCommand(String command, RunAs as, int level) {
            ServerPlayer p = player();
            CommandSourceStack src = as == RunAs.PLAYER ? p.createCommandSourceStack()
                : p.server.createCommandSourceStack().withLevel(p.serverLevel()).withPosition(p.position());
            p.server.getCommands().performPrefixedCommand(src.withPermission(level).withSuppressedOutput(), Placeholders.apply(command, p, npc()));
        }

        @Override
        public void closeDialog() {
        }

        @Override
        public void openDialog(ResourceLocation dialog) {
        }
    }
}
