package com.example.mod_template.client.quest.npc;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.quest.HiddenFind;
import com.example.mod_template.quest.Mentors;
import com.example.mod_template.quest.Quest;
import com.example.mod_template.quest.QuestConfig;
import com.example.mod_template.quest.QuestLog;
import com.example.mod_template.quest.QuestService;
import com.example.mod_template.quest.Quests;
import com.example.mod_template.quest.npc.MentorNpcs;
import com.example.mod_template.royal.Coins;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.ledok.npcsld.client.editor.ActionEditor;
import net.ledok.npcsld.dialog.DialogGraph;
import net.ledok.npcsld.dialog.DialogManager;
import net.ledok.npcsld.dialog.node.ActionNode;
import net.ledok.npcsld.dialog.node.GraphNode;
import net.ledok.npcsld.dialog.node.GroupNode;
import net.ledok.npcsld.dialog.runtime.DialogSession;
import net.ledok.npcsld.dialog.runtime.DialogSessions;
import net.ledok.npcsld.network.EditorPayloads;
import net.ledok.npcsld.npc.NpcEntity;
import net.ledok.npcsld.quest.JournalEntry;
import net.ledok.vectorlib.client.canvas.CanvasGroup;
import net.ledok.vectorlib.client.canvas.VectorCanvas;
import net.ledok.vectorlib.client.presentation.CanvasScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/**
 * Dev-only, on with the environment variable {@code FALLEN_EDEN_QUESTS}: 1 places the mentors, plays every quest through
 * its dialog, changes a reward as the editor does and ends the game without saving; 2 (the same world again) looks whether
 * anything was lost. Needs NPCs_LD, VectorLib and Economy_LD loaded (-PdevMods with a folder that has them). Writes «QUESTS ok/FAIL» to the log. Changes the player and the world: a disposable world only.
 */
public final class QuestsCheck {

    private record Step(int at, Runnable run) {
    }

    private static final List<Step> STEPS = new ArrayList<>();
    private static final Map<ResourceLocation, Map<String, String>> TEXTS = new HashMap<>();
    private static int ticks;
    private static int planned = 100;
    private static int good;
    private static int bad;

    private QuestsCheck() {
    }

    public static void register() {
        String phase = System.getenv("FALLEN_EDEN_QUESTS");
        if (phase == null) {
            return;
        }
        if (phase.equals("1")) {
            first();
        } else if (phase.equals("2")) {
            second();
        } else if (phase.equals("7")) {
            QuestsTour.plan();
        }
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null || client.player == null || client.getOverlay() != null) {
                return;
            }
            ticks++;
            while (!STEPS.isEmpty() && STEPS.get(0).at <= ticks) {
                try {
                    STEPS.remove(0).run.run();
                } catch (Throwable e) {
                    bad++;
                    ModTemplate.LOGGER.error("QUESTS FAIL a step threw", e);
                }
            }
        });
    }

    static void then(int wait, Runnable run) {
        planned += wait;
        STEPS.add(new Step(planned, run));
    }

    static void shot(int wait, String name) {
        then(wait, () -> Screenshot.grab(Minecraft.getInstance().gameDirectory, "quests_" + name + ".png",
            Minecraft.getInstance().getMainRenderTarget(), m -> { }));
    }

    static void check(String what, boolean ok, Object seen) {
        if (ok) {
            good++;
        } else {
            bad++;
        }
        ModTemplate.LOGGER.info("QUESTS {} {}: {}", ok ? "ok  " : "FAIL", what, seen);
    }

    interface OnServer {
        void run(MinecraftServer server, ServerPlayer p) throws Exception;
    }

    static void server(OnServer run) {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        server.submit(() -> {
            try {
                run.run(server, server.getPlayerList().getPlayer(mc.player.getUUID()));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }).join();
    }

    /** What the command answered. */
    static String command(ServerPlayer p, String command) {
        StringBuilder said = new StringBuilder();
        CommandSource ear = new CommandSource() {
            @Override
            public void sendSystemMessage(Component text) {
                said.append(text.getString()).append(" | ");
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
        CommandSourceStack src = new CommandSourceStack(ear, p.position(), p.getRotationVector(), p.serverLevel(), 4, "check",
            Component.literal("check"), p.server, p);
        p.server.getCommands().performPrefixedCommand(src, command);
        return said.toString();
    }

    // ------------------------------------------------------------------ talking

    static Object field(Object of, String name) throws ReflectiveOperationException {
        Field f = of.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }

    private static Object call(Object of, String name) throws ReflectiveOperationException {
        Method m = of.getClass().getDeclaredMethod(name);
        m.setAccessible(true);
        return m.invoke(of);
    }

    private static String text(ServerPlayer p, ResourceLocation graph, String node) {
        return TEXTS.computeIfAbsent(graph, g -> {
            Map<String, String> all = new HashMap<>();
            JsonObject json = json(p, DialogManager.get().graph(g));
            for (JsonElement n : flat(json, "nodes")) {
                all.put(n.getAsJsonObject().get("id").getAsString(), n.toString());
            }
            return all;
        }).getOrDefault(node, "");
    }

    /** The nodes or edges of a dialog with those inside its groups. */
    private static List<JsonElement> flat(JsonObject graph, String what) {
        List<JsonElement> all = new ArrayList<>(graph.getAsJsonArray(what).asList());
        for (JsonElement n : graph.getAsJsonArray("nodes")) {
            if (n.getAsJsonObject().has("graph")) {
                all.addAll(flat(n.getAsJsonObject().getAsJsonObject("graph"), what));
            }
        }
        return all;
    }

    private static List<GraphNode> nodes(DialogGraph graph) {
        List<GraphNode> all = new ArrayList<>(graph.nodes().values());
        for (GraphNode n : graph.nodes().values()) {
            if (n instanceof GroupNode g) {
                all.addAll(nodes(g.graph()));
            }
        }
        return all;
    }

    private static JsonObject json(ServerPlayer p, DialogGraph graph) {
        return DialogGraph.CODEC.encodeStart(p.registryAccess().createSerializationContext(JsonOps.INSTANCE), graph).getOrThrow().getAsJsonObject();
    }

    static int offered(ServerPlayer p, DialogSession s, String key) throws ReflectiveOperationException {
        List<?> all = (List<?>) field(s, "offered");
        for (int i = 0; i < all.size(); i++) {
            GraphNode node = (GraphNode) call(all.get(i), "node");
            if ((boolean) call(all.get(i), "enabled") && text(p, s.graphId(), node.id()).contains("{t:mod_template." + key + "}")) {
                return i;
            }
        }
        return -1;
    }

    private static DialogSession talk(ServerPlayer p, String mentor) {
        NpcEntity npc = (NpcEntity) MentorNpcs.find(p.server, mentor);
        DialogSessions.end(p);
        return DialogSessions.open(p, npc, npc.data().dialog().orElseThrow());
    }

    /** Turns pages until the player may say this, and says it. */
    private static boolean say(ServerPlayer p, DialogSession s, String key) throws ReflectiveOperationException {
        for (int page = 0; page < 20 && !s.isClosed(); page++) {
            int i = offered(p, s, key);
            if (i >= 0) {
                s.choose((int) field(s, "viewId"), i);
                return true;
            }
            if (!(boolean) field(s, "canContinue")) {
                return false;
            }
            s.choose((int) field(s, "viewId"), -1);
        }
        return false;
    }

    /** Listens to the end, taking the first answer where there is a choice. */
    private static void listen(ServerPlayer p, DialogSession s, Quest q) throws ReflectiveOperationException {
        for (int page = 0; page < 20 && !s.isClosed(); page++) {
            if ((boolean) field(s, "canContinue")) {
                s.choose((int) field(s, "viewId"), -1);
                continue;
            }
            List<?> all = (List<?>) field(s, "offered");
            boolean choice = !all.isEmpty() && text(p, s.graphId(), ((GraphNode) call(all.get(0), "node")).id()).contains(".choice.");
            if (!choice) {
                break;
            }
            s.choose((int) field(s, "viewId"), 0);
        }
        DialogSessions.end(p);
    }

    // ------------------------------------------------------------------ one quest

    static void prepare(ServerPlayer p, Quest q) {
        PlayerProfessions data = ProfessionService.get(p);
        QuestLog log = QuestLog.of(p);
        data.resetAll();
        log.clear();
        p.getInventory().clearContent();
        if (q.kind() != Quest.Kind.ENTRY) {
            data.choose(q.profession());
            data.setLevel(q.profession(), q.kind() == Quest.Kind.GATE ? QuestConfig.get().gates.get(q.number() - 1) : Profession.MAX_LEVEL);
        }
        if (q.kind() == Quest.Kind.RANK) {
            data.setMastery(q.profession(), q.number() - 1);
        }
        for (int i = 1; q.kind() == Quest.Kind.MASTER && i < q.number(); i++) {
            log.finish(Quest.id(q.profession(), Quest.Kind.MASTER, i), true);
        }
        ProfessionService.changed(p);
        QuestService.refresh(p);
    }

    private static Item thing(ServerPlayer p, Quest.Task t) {
        for (String s : t.items()) {
            if (s.startsWith("#")) {
                var tag = BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, ResourceLocation.parse(s.substring(1))));
                if (tag.isPresent() && tag.get().size() > 0) {
                    return tag.get().get(0).value();
                }
            } else if (BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(s))) {
                return BuiltInRegistries.ITEM.get(ResourceLocation.parse(s));
            }
        }
        return Items.AIR;
    }

    /** Does the part's tasks: brings what is asked for, finds what is hidden, counts the rest as done. */
    static void work(ServerPlayer p, Quest q, QuestLog.Active a) throws ReflectiveOperationException {
        List<Quest.Task> tasks = a.tasks(q);
        for (int i = 0; i < tasks.size(); i++) {
            Quest.Task t = tasks.get(i);
            switch (t.type()) {
                case BRING -> {
                    Item item = thing(p, t);
                    for (int left = t.count(); left > 0; left -= item.getDefaultMaxStackSize()) {
                        ItemStack s = new ItemStack(item, Math.min(left, item.getDefaultMaxStackSize()));
                        stars(s, t.stars());
                        p.getInventory().add(s);
                    }
                }
                case FIND -> {
                    Method found = QuestService.class.getDeclaredMethod("found", ServerPlayer.class, String.class, int.class);
                    found.setAccessible(true);
                    found.invoke(null, p, q.id(), i);
                }
                case DEED -> { // the way the craft itself counts it
                    for (int n = a.progress(i); n < t.count(); n++) {
                        t.deed().orElseThrow().done(p);
                    }
                }
                default -> a.progress(i, t.count());
            }
        }
    }

    private static void stars(ItemStack s, int stars) {
        if (stars <= 0) {
            return;
        }
        if (s.getItem() instanceof com.example.mod_template.alchemy.formula.ElixirItem) {
            com.example.mod_template.alchemy.PotionGrade.write(s, com.example.mod_template.alchemy.PotionGrade.of(stars - 1));
        } else if (BuiltInRegistries.ITEM.getKey(s.getItem()).getNamespace().equals(ModTemplate.MOD_ID)) {
            com.example.mod_template.herb.HerbQuality.writeToStack(s, com.example.mod_template.herb.HerbQuality.byLevel(stars - 1));
        } else {
            CropQuality.writeToStack(s, CropQuality.byLevel(stars));
        }
    }

    private static Map<String, Integer> bag(ServerPlayer p) {
        Map<String, Integer> all = new TreeMap<>();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.isEmpty()) {
                all.merge(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), s.getCount(), Integer::sum);
            }
        }
        return all;
    }

    /** The things written after the last «hand in» in the dialog's own JSON. */
    private static Map<String, Integer> promised(ServerPlayer p, Quest q) {
        Map<String, Integer> all = new TreeMap<>();
        String mentor = q.mentorOf(q.parts().size() - 1);
        JsonObject json = json(p, DialogManager.get().graph(((NpcEntity) MentorNpcs.find(p.server, mentor)).data().dialog().orElseThrow()));
        String gift = null;
        for (int hop = 0; hop < 3; hop++) {
            for (JsonElement e : flat(json, hop == 0 ? "nodes" : "edges")) {
                JsonObject o = e.getAsJsonObject();
                if (hop == 0 && o.toString().contains("\"" + q.id() + "\"") && o.toString().contains("hand_in\"")
                    && o.has("actions") && o.toString().contains("\"part\":" + q.parts().size())) {
                    gift = o.get("id").getAsString();
                } else if (hop > 0 && o.get("from").getAsString().equals(gift)
                    && (hop == 1 || o.has("from_port") && o.get("from_port").getAsString().equals("true"))) {
                    gift = o.get("to").getAsString();
                    break;
                }
            }
        }
        for (JsonElement e : flat(json, "nodes")) {
            if (e.getAsJsonObject().get("id").getAsString().equals(gift)) {
                for (JsonElement one : e.getAsJsonObject().getAsJsonArray("actions")) {
                    JsonObject act = one.getAsJsonObject().has("action") ? one.getAsJsonObject().getAsJsonObject("action") : one.getAsJsonObject();
                    if (act.get("type").getAsString().equals("npcs_ld:give_item")) {
                        all.merge(act.get("item").getAsString(), act.has("count") ? act.get("count").getAsInt() : 1, Integer::sum);
                    }
                }
            }
        }
        return all;
    }

    /** The server's side of NPCs_LD's journal: what this player was last told of the quests. */
    @SuppressWarnings("unchecked")
    private static List<JournalEntry> told(ServerPlayer p) throws ReflectiveOperationException {
        Field sent = net.ledok.npcsld.quest.QuestJournal.class.getDeclaredField("SENT");
        sent.setAccessible(true);
        return ((Map<java.util.UUID, Map<ResourceLocation, List<JournalEntry>>>) sent.get(null)).getOrDefault(p.getUUID(), Map.of())
            .getOrDefault(ModTemplate.id("quests"), List.of());
    }

    /** Whether the journal says of the quest what is true now; {@code things} is what its reward must be. */
    private static boolean noted(ServerPlayer p, Quest q, JournalEntry.Status status, Map<String, Integer> things) throws ReflectiveOperationException {
        QuestService.refresh(p);
        JournalEntry e = told(p).stream().filter(x -> x.id().equals(ModTemplate.id(q.id()))).findFirst().orElse(null);
        QuestLog.Active a = QuestLog.of(p).active(q.id());
        String wrong = e == null ? "is not there" : e.status() != status ? "says " + e.status() : "";
        if (wrong.isEmpty()) {
            String words = e.description().getString();
            Map<String, Integer> gifts = new TreeMap<>();
            e.rewards().forEach(s -> gifts.merge(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), s.getCount(), Integer::sum));
            boolean done = status == JournalEntry.Status.COMPLETED;
            wrong = words.length() < 20 || words.contains("{t:") || words.contains("{player}") || words.contains("mod_template") ? "has bad words: " + words
                : a != null && e.objectives().size() != a.tasks(q).size() ? "has " + e.objectives().size() + " tasks"
                : e.giverAt().flatMap(JournalEntry.Place::npc).isEmpty() ? "does not know the mentor"
                : status == JournalEntry.Status.READY && e.target().isEmpty() ? "does not say where to go"
                : done && !gifts.equals(things) ? "promises " + gifts : "";
        }
        if (!wrong.isEmpty()) {
            check(q.id() + " in the journal, " + status, false, wrong);
        }
        return wrong.isEmpty();
    }

    private static void play(ServerPlayer p, Quest q) throws ReflectiveOperationException {
        prepare(p, q);
        String key = q.id().replace('/', '.');
        boolean noted = noted(p, q, JournalEntry.Status.AVAILABLE, null);
        if (QuestService.state(p, q) != QuestService.State.OFFER) {
            check(q.id(), false, "is not offered: " + QuestService.state(p, q));
            return;
        }
        long total = 0;
        if (q.kind() == Quest.Kind.GATE) {
            ProfessionXp.award(p, q.profession(), 100_000_000);
            total = ProfessionService.get(p).totalXp(q.profession());
            if (ProfessionService.get(p).level(q.profession()) != QuestConfig.get().gates.get(q.number() - 1)) {
                check(q.id(), false, "the gate did not hold");
            }
        }
        DialogSession s = talk(p, q.mentor());
        if (!say(p, s, key + ".offer") || !say(p, s, key + ".yes") || QuestLog.of(p).active(q.id()) == null) {
            check(q.id(), false, "could not be taken");
            return;
        }
        for (int part = 0; part < q.parts().size(); part++) {
            QuestLog.Active a = QuestLog.of(p).active(q.id());
            if (a == null || a.part() != part) {
                check(q.id(), false, "part " + (part + 1) + " did not begin");
                return;
            }
            noted &= noted(p, q, JournalEntry.Status.ACTIVE, null);
            boolean early = say(p, talk(p, q.mentorOf(part)), key + ".ready");
            work(p, q, a);
            noted &= noted(p, q, JournalEntry.Status.READY, null);
            if (early || QuestService.state(p, q) != QuestService.State.READY) {
                check(q.id(), false, "part " + (part + 1) + (early ? " could be handed in at once" : " is not ready: " + a.tasks(q)));
                return;
            }
            s = talk(p, q.mentorOf(part));
            if (!say(p, s, key + ".ready")) {
                check(q.id(), false, "part " + (part + 1) + " could not be handed in");
                return;
            }
            listen(p, s, q);
        }
        Map<String, Integer> bag = bag(p);
        Map<String, Integer> promised = promised(p, q);
        noted &= noted(p, q, JournalEntry.Status.COMPLETED, promised);
        boolean opened = switch (q.kind()) {
            case ENTRY -> ProfessionService.get(p).isChosen(q.profession());
            case GATE -> ProfessionService.get(p).level(q.profession()) > QuestConfig.get().gates.get(q.number() - 1)
                && ProfessionService.get(p).totalXp(q.profession()) == total;
            case RANK -> QuestService.rankOpen(p, q.profession(), q.number());
            case MASTER -> true;
        };
        check(q.id(), noted && QuestLog.of(p).rewarded(q.id()) && opened && !promised.isEmpty() && bag.equals(promised),
            bag + (bag.equals(promised) ? "" : " but promised " + promised) + (opened ? "" : " and nothing opened"));
    }

    // ------------------------------------------------------------------ first run

    private static void first() {
        then(20, () -> server((server, p) -> {
            p.setGameMode(GameType.SURVIVAL);
            command(p, "/gamerule doMobSpawning false");
            command(p, "/difficulty peaceful");
            check("before the mentors", true, command(p, "/profession quests on"));
            int n = 0;
            for (String m : Quests.mentors()) {
                BlockPos at = p.blockPosition().offset(-7 + n++, 0, 3);
                command(p, "/profession npc spawn " + m + " " + at.getX() + " " + at.getY() + " " + at.getZ());
            }
            check("mentors stand", Mentors.get(server).all().size() == 14, Mentors.get(server).all().size());
            check("status", QuestConfig.get().enabled && !QuestConfig.get().paused(), command(p, "/profession quests status"));
            check("quests check finds nothing", command(p, "/profession quests check").contains("Помилок немає"), command(p, "/profession quests check"));
            check("coins of Economy_LD", true, Coins.exist());
        }));
        shot(60, "1_mentors");
        for (int i = 0; i < 98; i++) {
            int n = i;
            then(2, () -> server((server, p) -> play(p, Quests.get(Quests.ids().get(n)))));
        }
        then(10, () -> server((server, p) -> { // the player's own copy was built from the changes alone
            List<JournalEntry> mine = new ArrayList<>();
            Method all = net.ledok.npcsld.client.quest.ClientJournal.class.getDeclaredMethod("all");
            all.setAccessible(true);
            for (Object e : (List<?>) all.invoke(null)) {
                mine.add((JournalEntry) e);
            }
            List<JournalEntry> told = told(p);
            boolean same = mine.size() == told.size() && !told.isEmpty();
            for (int i = 0; same && i < told.size(); i++) {
                same = told.get(i).sameAs(mine.get(i));
            }
            check("the client's journal is the server's", same, mine.size() + " and " + told.size());
        }));
        // the talk as a player sees it
        then(20, () -> server((server, p) -> {
            prepare(p, Quests.get("miner/gate_1"));
            Entity hnat = MentorNpcs.find(server, "hnat");
            p.connection.teleport(hnat.getX(), hnat.getY(), hnat.getZ() - 2, 0, 0);
        }));
        then(10, () -> {
            Minecraft mc = Minecraft.getInstance();
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof NpcEntity npc && npc.data().dialog().map(d -> d.getPath().equals("hnat")).orElse(false)) {
                    mc.gameMode.interact(mc.player, e, InteractionHand.MAIN_HAND);
                }
            }
        });
        shot(30, "2_talk");
        then(5, () -> server((server, p) -> check("a click on the mentor opens the talk", DialogSessions.get(p) != null, DialogSessions.get(p) != null)));
        then(5, () -> server((server, p) -> {
            say(p, DialogSessions.get(p), "miner.gate_1.offer");
        }));
        shot(20, "3_offer");
        then(5, () -> server((server, p) -> twice(p)));
        then(5, () -> server((server, p) -> away(p)));
        editor();
        hidden();
        crash();
    }

    /** The page «done» is open while an admin finishes the quest: the click must not pay a second time. */
    private static void twice(ServerPlayer p) throws ReflectiveOperationException {
        Quest q = Quests.get("miner/gate_1");
        prepare(p, q);
        QuestService.accept(p, q);
        work(p, q, QuestLog.of(p).active(q.id()));
        DialogSession s = talk(p, q.mentor());
        for (int page = 0; page < 5 && offered(p, s, "miner.gate_1.ready") < 0; page++) {
            s.choose((int) field(s, "viewId"), -1);
        }
        command(p, "/profession quest complete " + p.getGameProfile().getName() + " miner/gate_1");
        Map<String, Integer> once = bag(p);
        say(p, s, "miner.gate_1.ready");
        check("an admin's «complete» gives the dialog's reward", once.entrySet().containsAll(promised(p, q).entrySet()), once);
        check("nothing is paid twice", bag(p).equals(once), bag(p));
        DialogSessions.end(p);
    }

    /** The other commands an admin has. */
    private static void away(ServerPlayer p) {
        String me = p.getGameProfile().getName();
        Quest q = Quests.get("cook/gate_2");
        prepare(p, q);
        command(p, "/profession quest start " + me + " cook/gate_2");
        QuestLog.Active a = QuestLog.of(p).active("cook/gate_2");
        check("quest start", a != null, command(p, "/profession quest show " + me));
        command(p, "/profession bank set " + me + " cook 500");
        check("bank set", ProfessionService.get(p).get(Profession.COOK).bank() == 500, ProfessionService.get(p).get(Profession.COOK).bank());
        command(p, "/profession quest unlock " + me + " cook/gate_2");
        check("quest unlock opens and pays the bank", QuestLog.of(p).done("cook/gate_2") && ProfessionService.get(p).get(Profession.COOK).bank() == 0
            && bag(p).isEmpty(), ProfessionService.get(p).level(Profession.COOK));
        command(p, "/profession quest reset " + me + " all");
        check("quest reset", QuestLog.of(p).allDone().isEmpty(), QuestLog.of(p).allDone());
        check("stuck", command(p, "/profession quests stuck").contains(me), command(p, "/profession quests stuck"));
        command(p, "/profession quests off");
        check("off opens the gates", QuestService.ceiling(p, Profession.COOK) == Profession.MAX_LEVEL, QuestService.ceiling(p, Profession.COOK));
        command(p, "/profession quests on");
        check("on holds them again", QuestService.ceiling(p, Profession.COOK) == 20, QuestService.ceiling(p, Profession.COOK));
    }

    /** Opens the editor on a mentor, looks at the forms, saves a copy with another reward and plays it. */
    private static void editor() {
        ResourceLocation own = ModTemplate.id("hnat");
        ResourceLocation copy = ResourceLocation.fromNamespaceAndPath("world", "hnat");
        int[] npc = new int[1];
        then(10, () -> {
            server((server, p) -> npc[0] = MentorNpcs.find(server, "hnat").getId());
            Minecraft.getInstance().setScreen(null);
            ClientPlayNetworking.send(new EditorPayloads.RequestOpen(own, npc[0]));
        });
        then(20, () -> look(null));
        shot(30, "4_editor");
        then(5, () -> look("miner_gate_1"));
        shot(30, "4_group");
        for (String[] one : new String[][] {{"hand_in reward", "npcs_ld:give_item", "5_reward"}, {"task", "mod_template:quest_task", "6_task"},
            {"hand in", "\"hand_in\"", "7_hand_in"}}) {
            then(10, () -> {
                if (!(Minecraft.getInstance().screen instanceof CanvasScreen screen)) {
                    check("the editor is open", false, Minecraft.getInstance().screen);
                    return;
                }
                try {
                    Field f = CanvasScreen.class.getDeclaredField("canvas");
                    f.setAccessible(true);
                    VectorCanvas canvas = (VectorCanvas) f.get(screen);
                    server((server, p) -> {
                        for (GraphNode node : nodes(DialogManager.get().graph(own))) {
                            if (node instanceof ActionNode doing && text(p, own, node.id()).contains(one[1])) {
                                int at = 0;
                                while (!text(p, own, node.id()).contains(one[1]) || !DialogJson.of(p, doing, at).contains(one[1])) {
                                    at++;
                                }
                                int entry = at;
                                List<ActionNode.Entry> all = new ArrayList<>(doing.entries());
                                Minecraft.getInstance().execute(() -> ActionEditor.open(canvas, one[0], entry, () -> all, (list, x) -> { }, () -> { }));
                                return;
                            }
                        }
                    });
                    check("form: " + one[0], true, "opened");
                } catch (ReflectiveOperationException e) {
                    check("form: " + one[0], false, e);
                }
            });
            shot(30, one[2]);
            then(5, () -> {
                Minecraft.getInstance().setScreen(null);
                ClientPlayNetworking.send(new EditorPayloads.RequestOpen(own, npc[0]));
            });
            then(30, () -> { });
        }
        then(10, () -> {
            Minecraft.getInstance().setScreen(null);
            String[] text = new String[1];
            server((server, p) -> {
                JsonObject json = json(p, DialogManager.get().graph(own));
                String all = json.toString();
                int from = all.indexOf("minecraft:torch", all.indexOf("miner_gate_1\",\"pos"));
                String before = all.substring(0, from);
                String after = all.substring(from).replaceFirst("minecraft:torch\",\"count\":\\d+",
                    "minecraft:diamond_sword\",\"count\":1,\"data\":{\"minecraft:enchantments\":{\"levels\":{\"minecraft:sharpness\":3}}}");
                text[0] = before + after;
            });
            ClientPlayNetworking.send(new EditorPayloads.Save(copy, text[0], npc[0]));
        });
        then(30, () -> server((server, p) -> {
            NpcEntity e = (NpcEntity) MentorNpcs.find(server, "hnat");
            check("the mentor speaks the owner's copy", e.data().dialog().filter(copy::equals).isPresent(), e.data().dialog());
            TEXTS.clear();
            check("quests check with the copy", command(p, "/profession quests check").contains("Помилок немає"), command(p, "/profession quests check"));
            String given = "";
            for (String id : List.of("miner/entry", "miner/gate_1")) {
                play(p, Quests.get(id));
                for (ItemStack s : p.getInventory().items) {
                    given += s.is(Items.DIAMOND_SWORD) ? s + " " + s.getEnchantments() : "";
                }
            }
            check("the changed reward is given, enchanted", given.contains("sharpness"), given);
            command(p, "/profession npc remove hnat");
            BlockPos at = p.blockPosition().offset(2, 0, 2);
            command(p, "/profession npc spawn hnat " + at.getX() + " " + at.getY() + " " + at.getZ());
            e = (NpcEntity) MentorNpcs.find(server, "hnat");
            check("placed again with the owner's copy", e != null && e.data().dialog().filter(copy::equals).isPresent(), e == null ? null : e.data().dialog());
        }));
    }

    /** Shows the whole dialog, or the inside of one group. */
    private static void look(String group) {
        try {
            Object view = field(Minecraft.getInstance().screen, "view");
            if (group != null) {
                view.getClass().getMethod("openGroup", String.class).invoke(view, group);
            }
            CanvasGroup world = (CanvasGroup) field(view, "world");
            float zoom = group == null ? 0.25F : 0.35F;
            world.transform.x = group == null ? 200 : 20;
            world.transform.y = group == null ? 180 : 60;
            world.transform.scaleX = zoom;
            world.transform.scaleY = zoom;
        } catch (ReflectiveOperationException e) {
            check("the editor shows " + group, false, e);
        }
    }

    /** A hiding place turns up by itself, only in the right country, and a click opens it. */
    private static void hidden() {
        then(10, () -> server((server, p) -> {
            Quest q = Quests.get("miner/gate_1");
            prepare(p, q);
            QuestService.accept(p, q);
            BlockPos far = server.overworld().getSharedSpawnPos().offset(1500, 0, 1500);
            command(p, "/execute positioned " + far.getX() + " 0 " + far.getZ() + " run forceload add ~-32 ~-32 ~32 ~32");
        }));
        then(200, () -> server((server, p) -> {
            BlockPos far = server.overworld().getSharedSpawnPos().offset(1500, 0, 1500);
            String box = (far.getX() - 28) + " %d " + (far.getZ() - 28) + " " + (far.getX() + 28) + " %d " + (far.getZ() + 28);
            command(p, "/gamerule commandModificationBlockLimit 100000");
            command(p, "/fill " + String.format(box, 4, 4) + " stone");
            command(p, "/fill " + String.format(box, 5, 12) + " air");
            command(p, "/tp @s " + far.getX() + " 5 " + far.getZ());
        }));
        int[] found = new int[1];
        Runnable[] look = new Runnable[1];
        for (int i = 0; i < 60; i++) {
            then(40, look[0] = look[0] != null ? look[0] : () -> {
                Minecraft mc = Minecraft.getInstance();
                for (Entity e : mc.level.entitiesForRendering()) {
                    if (e instanceof HiddenFind) {
                        found[0] = e.getId();
                        server((server, p) -> p.connection.teleport(e.getX() + 1.5, e.getY(), e.getZ(), 90, 30));
                        // found: no need to wait for the rest of the looks
                        int before = STEPS.size();
                        STEPS.removeIf(s -> s.run == look[0]);
                        int saved = 40 * (before - STEPS.size());
                        STEPS.replaceAll(s -> new Step(s.at - saved, s.run));
                        return;
                    }
                }
            });
        }
        shot(30, "8_hidden");
        then(5, () -> {
            Minecraft mc = Minecraft.getInstance();
            Entity e = mc.level.getEntity(found[0]);
            check("a hiding place turned up", e != null, e);
            if (e != null) {
                mc.gameMode.interact(mc.player, e, InteractionHand.MAIN_HAND);
            }
        });
        then(20, () -> server((server, p) -> check("its thing is in the bag", bag(p).containsKey("mod_template:quest_item"), bag(p))));
    }

    /** Hands a quest in and stops the game as a power cut would: nothing is saved but the ledger. */
    private static void crash() {
        then(20, () -> server((server, p) -> {
            var home = Mentors.get(server).all().get("dubyn").pos().pos();
            p.connection.teleport(home.getX() + 0.5, home.getY(), home.getZ() - 1.5, 0, 0);
            p.getInventory().clearContent();
            QuestLog.of(p).clear();
            server.saveEverything(true, true, true); // from here on the player's own file knows nothing
        }));
        then(60, () -> server((server, p) -> {
            for (String m : List.of("hnat")) { // the talk needs the mentor near
                if (MentorNpcs.find(server, m) == null) {
                    Mentors.Seen s = Mentors.get(server).all().get(m);
                    server.overworld().getChunk(s.pos().pos());
                }
            }
            play(p, Quests.get("miner/gate_1"));
            ProfessionService.get(p).setLevel(Profession.MINER, 20);
            ProfessionService.changed(p);
            QuestService.accept(p, Quests.get("miner/gate_2"));
            ModTemplate.LOGGER.info("QUESTS before the crash: {} level {} coins {}", bag(p), ProfessionService.get(p).level(Profession.MINER), Coins.exist());
            ModTemplate.LOGGER.info("QUESTS result of run 1: {} ok, {} FAIL", good, bad);
        }));
        then(40, () -> Runtime.getRuntime().halt(7));
    }

    // ------------------------------------------------------------------ after the crash

    private static void second() {
        then(20, () -> server((server, p) -> {
            QuestLog log = QuestLog.of(p);
            Map<String, Integer> bag = bag(p);
            check("the quest is still done", log.rewarded("miner/gate_1"), log.allDone());
            check("the quest taken last is still in hand", log.active("miner/gate_2") != null, log.allActive().keySet());
            check("the level is still there", ProfessionService.get(p).level(Profession.MINER) == 20, ProfessionService.get(p).level(Profession.MINER));
            check("the reward came back, the owner's one", bag.containsKey("minecraft:diamond_sword")
                && bag.entrySet().containsAll(promised(p, Quests.get("miner/gate_1")).entrySet()), bag);
            check("the mentors stand", Mentors.get(server).all().size() == 14, Mentors.get(server).all().size());
            check("switched on still", QuestConfig.get().enabled, QuestConfig.get().gates);
            check("data log", true, command(p, "/profession data log " + p.getGameProfile().getName() + " 6"));
            check("data backups", command(p, "/profession data backups").length() > 5, command(p, "/profession data backups"));
            ModTemplate.LOGGER.info("QUESTS result of run 2: {} ok, {} FAIL", good, bad);
        }));
        then(20, () -> Minecraft.getInstance().stop());
    }

    private static final class DialogJson {
        static String of(ServerPlayer p, ActionNode node, int entry) {
            return ActionNode.Entry.CODEC.encodeStart(p.registryAccess().createSerializationContext(JsonOps.INSTANCE), node.entries().get(entry))
                .getOrThrow().toString();
        }
    }
}
