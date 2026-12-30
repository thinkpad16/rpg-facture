package com.example.mod_template.client.quest.npc;

import static com.example.mod_template.client.quest.npc.QuestsCheck.check;
import static com.example.mod_template.client.quest.npc.QuestsCheck.command;
import static com.example.mod_template.client.quest.npc.QuestsCheck.field;
import static com.example.mod_template.client.quest.npc.QuestsCheck.offered;
import static com.example.mod_template.client.quest.npc.QuestsCheck.server;
import static com.example.mod_template.client.quest.npc.QuestsCheck.then;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.client.inspect.QuestsEyeCheck;
import com.example.mod_template.client.profession.ProfessionScreen;
import com.example.mod_template.quest.Quest;
import com.example.mod_template.quest.QuestLog;
import com.example.mod_template.quest.QuestService;
import com.example.mod_template.quest.Quests;
import com.example.mod_template.quest.npc.MentorNpcs;
import net.ledok.npcsld.dialog.runtime.DialogSession;
import net.ledok.npcsld.dialog.runtime.DialogSessions;
import net.ledok.npcsld.npc.NpcEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;

/**
 * Dev-only, {@code FALLEN_EDEN_QUESTS=7}: goes through the quests of {@code FALLEN_EDEN_TOUR} («alchemist/gate_1:1;…» with the number of their parts) as a player
 * does, clicking the mentor and turning every page, and photographs what the player sees: the talk, the reminder, the
 * profession menu, the end. A disposable world only.
 */
final class QuestsTour {

    private static final int PAGES = 4;
    private static boolean turned;

    private QuestsTour() {
    }

    static void plan() {
        String tour = System.getenv("FALLEN_EDEN_TOUR");
        then(5, () -> {
            if (Minecraft.getInstance().player.isDeadOrDying()) { // left so by an earlier run
                Minecraft.getInstance().player.respawn();
                Minecraft.getInstance().setScreen(null);
            }
        });
        then(40, () -> {
            Minecraft.getInstance().options.pauseOnLostFocus = false; // not saved
            Minecraft.getInstance().getWindow().setWindowed(1280, 720);
            Minecraft.getInstance().options.guiScale().set(2);
            Minecraft.getInstance().resizeDisplay();
            server((server, p) -> {
                p.setGameMode(GameType.SURVIVAL);
                p.setInvulnerable(true);
                for (String c : new String[] {"/gamerule doMobSpawning false", "/difficulty peaceful", "/time set 4000", "/weather clear",
                    "/gamerule doDaylightCycle false", "/profession quests on", "/tick rate 40"}) {
                    command(p, c);
                }
                for (String m : Quests.mentors()) {
                    if (MentorNpcs.find(server, m) instanceof NpcEntity npc) {
                        check("a mentor that stood here has its own face", npc.data().skin().toString().contains("mod_template:entity/mentor/" + m), m + " " + npc.data().skin());
                    }
                }
                // an even yard, the mentors apart from each other
                BlockPos o = new BlockPos(p.getBlockX(), 180, p.getBlockZ());
                p.connection.teleport(o.getX() + 0.5, 181, o.getZ() - 4.5, 0, 4);
                String box = "/fill " + (o.getX() - 30) + " %d " + (o.getZ() - 9) + " " + (o.getX() + 30) + " %d " + (o.getZ() + 4) + " ";
                command(p, String.format(box, 180, 180) + "grass_block");
                int n = 0;
                for (String m : Quests.mentors()) {
                    command(p, "/profession npc remove " + m);
                    command(p, "/profession npc spawn " + m + " " + (o.getX() - 26 + 4 * n++) + " 181 " + o.getZ());
                }
            });
        });
        then(30, () -> server((server, p) -> stand(p, "melaniia")));
        yard();
        if (tour != null && tour.startsWith("journal")) {
            journal();
            tour = tour.contains(";") ? tour.substring(8) : "";
        }
        for (String id : (tour == null ? "alchemist/gate_1:1" : tour).split(";")) {
            if (id.isEmpty()) {
                continue;
            }
            quest(id.split(":")[0], Integer.parseInt(id.split(":")[1]));
        }
        then(20, () -> {
            ModTemplate.LOGGER.info("QUESTS shot end");
            Minecraft.getInstance().stop();
        });
    }

    /** NPCs_LD's journal, its list on the screen and its marks, as a player meets them: with clicks and keys. */
    private static void journal() {
        then(10, () -> server((server, p) -> {
            QuestsCheck.prepare(p, Quests.get("alchemist/gate_3"));
            var data = com.example.mod_template.profession.ProfessionService.get(p);
            data.choose(com.example.mod_template.profession.Profession.BLACKSMITH);
            data.setLevel(com.example.mod_template.profession.Profession.BLACKSMITH, 20);
            for (String done : new String[] {"alchemist/entry", "alchemist/gate_1", "alchemist/gate_2", "blacksmith/entry", "blacksmith/gate_1"}) {
                QuestLog.of(p).finish(done, true);
            }
            com.example.mod_template.profession.ProfessionService.changed(p);
            QuestService.refresh(p);
            BlockPos o = MentorNpcs.find(server, "hordii").blockPosition();
            p.connection.teleport(o.getX() + 0.5, 181, o.getZ() - 8.5, 0, 2);
        }));
        photo(50, "journal_01_marks", false);
        then(2, () -> server((server, p) -> {
            QuestService.accept(p, Quests.get("alchemist/gate_3"));
            QuestService.accept(p, Quests.get("blacksmith/gate_2"));
        }));
        photo(30, "journal_02_taken", false);
        then(2, () -> server((server, p) -> {
            QuestLog.Active a = QuestLog.of(p).active("alchemist/gate_3");
            for (int i = 0; i < a.tasks(Quests.get("alchemist/gate_3")).size(); i++) {
                a.progress(i, i + 4);
            }
            QuestService.refresh(p);
        }));
        photo(8, "journal_03_counted", false);
        then(2, () -> server((server, p) -> {
            QuestsCheck.work(p, Quests.get("blacksmith/gate_2"), QuestLog.of(p).active("blacksmith/gate_2"));
            QuestService.refresh(p);
            p.connection.teleport(p.getX() + 3, 181, p.getZ() + 1, 65, 6);
        }));
        photo(45, "journal_04_ready", false);
        then(2, () -> Minecraft.getInstance().setScreen(Book.open()));
        photo(12, "journal_05_book", false);
        then(2, () -> tap(80, 92, 0));
        photo(8, "journal_06_second", false);
        then(2, () -> tap(210, 252, 0)); // «on the screen»
        photo(8, "journal_07_unpinned", false);
        then(2, () -> tap(210, 252, 0));
        then(4, () -> tap(300, 21, 0)); // the second tab
        photo(10, "journal_08_done", false);
        then(2, () -> tap(434, 21, 0)); // the gear
        photo(12, "journal_09_settings", false);
        then(2, () -> Minecraft.getInstance().screen.onClose());
        then(4, () -> tap(230, 21, 0));
        size(1920, 1080, 3);
        photo(15, "journal_10_book_1080", false);
        then(2, () -> Minecraft.getInstance().setScreen(null));
        photo(10, "journal_11_list_1080", false);
        size(1280, 720, 1);
        photo(15, "journal_12_list_scale1", false);
        size(1280, 720, 3);
        photo(15, "journal_13_list_scale3", false);
        then(2, () -> Minecraft.getInstance().setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(Minecraft.getInstance().player)));
        photo(15, "journal_14_inventory", false);
        then(2, () -> Minecraft.getInstance().setScreen(null));
        size(1280, 720, 2);
        then(5, () -> server((server, p) -> stand(p, "hordii")));
        click("blacksmith/gate_2", 0);
        photo(45, "journal_15_talk", false);
        then(2, QuestsTour::close);
        then(5, () -> prefs("toggle"));
        photo(12, "journal_16_hidden", false);
        then(5, () -> prefs("toggle"));
        photo(12, "journal_17_back", false);
        then(2, () -> server((server, p) -> command(p, "/profession quests off")));
        photo(60, "journal_18_off", false);
        then(2, () -> Minecraft.getInstance().setScreen(Book.open()));
        photo(12, "journal_19_empty", false);
        then(2, () -> server((server, p) -> {
            command(p, "/profession quests on");
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(null));
        }));
        photo(50, "journal_20_again", false);
        // somebody new: every mentor has a trial for them
        then(5, () -> server((server, p) -> {
            QuestsCheck.prepare(p, Quests.get("miner/entry"));
            BlockPos o = MentorNpcs.find(server, "solomiia").blockPosition();
            p.connection.teleport(o.getX() + 0.5, 181, o.getZ() - 6.5, 0, 2);
        }));
        photo(50, "journal_21_newcomer", false);
        then(2, () -> Minecraft.getInstance().setScreen(Book.open()));
        photo(12, "journal_22_trials", false);
        then(5, () -> server((server, p) -> {
            QuestsCheck.prepare(p, Quests.get("miner/gate_1"));
            QuestLog.of(p).finish("miner/entry", true);
            QuestLog.of(p).finish("miner/gate_1", true);
            QuestService.refresh(p);
        }));
        then(12, () -> tap(80, 70, 0));
        photo(8, "journal_23_ahead", false);
        then(2, () -> Minecraft.getInstance().setScreen(null));
        then(5, () -> Minecraft.getInstance().setScreen(new ProfessionScreen(com.example.mod_template.profession.Profession.MINER, null, null)));
        then(2, () -> Minecraft.getInstance().setScreen(null));
    }

    private static void size(int width, int height, int gui) {
        then(4, () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.getWindow().setWindowed(width, height);
            mc.options.guiScale().set(gui);
            mc.resizeDisplay();
        });
    }

    private static void prefs(String method) {
        try {
            var m = Class.forName("net.ledok.npcsld.client.quest.JournalPrefs").getDeclaredMethod(method);
            m.setAccessible(true);
            m.invoke(null);
        } catch (ReflectiveOperationException e) {
            check("journal " + method, false, e);
        }
    }

    /** A real click at a point of the open journal, in its own units. */
    private static void tap(float x, float y, int button) {
        Minecraft mc = Minecraft.getInstance();
        var window = mc.getWindow();
        double scale = Math.max(1, Math.floor(Math.min(window.getWidth() / 488f, window.getHeight() / 288f))) / window.getGuiScale();
        double gx = window.getGuiScaledWidth() / 2.0 + (x - 238) * scale;
        double gy = window.getGuiScaledHeight() / 2.0 + (y - 138) * scale;
        mc.screen.mouseMoved(gx, gy);
        mc.screen.mouseClicked(gx, gy, button);
        mc.screen.mouseReleased(gx, gy, button);
    }

    /** Everyone's face and what they hold. */
    private static void yard() {
        String faces = System.getenv("FALLEN_EDEN_FACES");
        for (String m : faces == null ? java.util.List.<String>of() : java.util.List.of(faces.split(";"))) {
            then(5, () -> server((server, p) -> stand(p, m)));
            then(20, () -> turned = true);
            photo(1, "face_" + m, false);
        }
    }

    private static void quest(String id, int parts) {
        String name = id.replace('/', '_');
        String key = id.replace('/', '.');
        then(5, () -> server((server, p) -> {
            QuestsCheck.prepare(p, Quests.get(id));
            stand(p, Quests.get(id).mentor());
        }));
        click(id, 0);
        photo(35, name + "_1_greets", false);
        choose(key + ".offer");
        pages(name + "_2_offer");
        choose(key + ".yes");
        photo(20, name + "_3_taken", false);
        for (int part = 0; part < parts; part++) {
            int now = part;
            String on = name + "_4" + (char) ('a' + part);
            then(5, () -> server((server, p) -> stand(p, Quests.get(id).mentorOf(Math.min(now, Quests.get(id).parts().size() - 1)))));
            click(id, part);
            choose(key + ".active");
            photo(35, on + "_reminds", true);
            then(2, () -> {
                close();
                if (under(id, now)) {
                    Minecraft.getInstance().setScreen(new ProfessionScreen(Quests.get(id).profession(), null, null));
                }
            });
            then(25, () -> {
                if (Minecraft.getInstance().screen instanceof ProfessionScreen) {
                    QuestsEyeCheck.hover(Minecraft.getInstance());
                }
            });
            photo(8, on + "_menu", true);
            then(2, () -> {
                close();
                server((server, p) -> {
                    QuestLog.Active a = QuestLog.of(p).active(id);
                    if (a != null && a.part() == now) {
                        QuestsCheck.work(p, Quests.get(id), a);
                        QuestService.refresh(p);
                    }
                });
            });
            photo(12, on + "_worked", true);
            click(id, part);
            choose(key + ".ready");
            pages(on + "_told");
            then(2, QuestsTour::close);
        }
        then(5, () -> server((server, p) -> check("tour " + id, QuestLog.of(p).done(id), QuestLog.of(p).allDone())));
    }

    private static boolean under(String id, int part) {
        boolean[] yes = new boolean[1];
        server((server, p) -> {
            QuestLog.Active a = QuestLog.of(p).active(id);
            yes[0] = a != null && a.part() == part;
        });
        return yes[0];
    }

    private static void close() {
        Minecraft.getInstance().setScreen(null);
        server((server, p) -> DialogSessions.end(p));
    }

    private static void stand(ServerPlayer p, String mentor) {
        Entity npc = MentorNpcs.find(p.server, mentor);
        if (npc == null) {
            BlockPos at = p.blockPosition().offset(0, 0, 3);
            command(p, "/profession npc spawn " + mentor + " " + at.getX() + " " + at.getY() + " " + at.getZ());
            npc = MentorNpcs.find(p.server, mentor);
        }
        p.setHealth(p.getMaxHealth());
        p.connection.teleport(npc.getX(), npc.getY(), npc.getZ() - 2.6, 0, 4);
    }

    /** A real right click on the mentor of this part, if the part is there. */
    private static void click(String id, int part) {
        then(14, () -> {
            Quest q = Quests.get(id);
            turned = part < q.parts().size();
            if (!turned) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof NpcEntity npc && npc.data().dialog().map(d -> d.getPath().equals(q.mentorOf(part))).orElse(false)) {
                    mc.gameMode.interact(mc.player, e, InteractionHand.MAIN_HAND);
                    return;
                }
            }
            check("tour " + id, false, q.mentorOf(part) + " is not seen");
        });
    }

    private static void choose(String option) {
        then(6, () -> {
            if (!turned) {
                return;
            }
            server((server, p) -> {
                DialogSession s = DialogSessions.get(p);
                for (int page = 0; s != null && page < 6 && offered(p, s, option) < 0 && (boolean) field(s, "canContinue"); page++) {
                    s.choose((int) field(s, "viewId"), -1);
                }
                int i = s == null ? -1 : offered(p, s, option);
                if (i < 0) {
                    check("tour: " + option, false, s == null ? "no talk" : "is not among the answers");
                    turned = false;
                    return;
                }
                s.choose((int) field(s, "viewId"), i);
            });
        });
    }

    /** Every page of what the mentor says. */
    private static void pages(String name) {
        for (int n = 1; n <= PAGES; n++) {
            photo(50, name + n, true);
            then(1, () -> server((server, p) -> {
                DialogSession s = DialogSessions.get(p);
                turned = turned && s != null && !s.isClosed() && (boolean) field(s, "canContinue");
                if (turned) {
                    s.choose((int) field(s, "viewId"), -1);
                }
            }));
        }
        then(1, () -> turned = true);
    }

    private static void photo(int wait, String name, boolean onlyIfTurned) {
        then(wait, () -> {
            if (!onlyIfTurned || turned) {
                Screenshot.grab(Minecraft.getInstance().gameDirectory, "tour_" + name + ".png", Minecraft.getInstance().getMainRenderTarget(), m -> { });
            }
        });
    }

    /** Apart, so that the rest of the tour also runs with an NPCs_LD that has no journal. */
    private static final class Book {
        static net.minecraft.client.gui.screens.Screen open() {
            return new net.ledok.npcsld.client.quest.QuestJournalScreen();
        }
    }
}
