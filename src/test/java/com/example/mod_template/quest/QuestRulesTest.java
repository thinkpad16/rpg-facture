package com.example.mod_template.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class QuestRulesTest {

    private static final List<Integer> GATES = List.of(5, 20, 40, 60, 80);

    @BeforeAll
    static void game() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void onlyTheLastGateHolds() {
        assertEquals(0, Gates.blockedBy(4, GATES, n -> false));
        assertEquals(1, Gates.blockedBy(5, GATES, n -> false));
        assertEquals(3, Gates.blockedBy(47, GATES, n -> false), "one quest for whoever was past several gates");
        assertEquals(0, Gates.blockedBy(47, GATES, n -> n == 3));
        assertEquals(0, Gates.blockedBy(100, GATES, n -> false));
        assertEquals(47, Gates.ceiling(47, GATES, n -> false));
        assertEquals(60, Gates.ceiling(47, GATES, n -> n == 3));
        assertEquals(100, Gates.ceiling(85, GATES, n -> n == 5));
        assertEquals(100, Gates.ceiling(3, List.of(), n -> false));
    }

    @Test
    void experienceWaitsBehindTheGateAndComesBack() {
        PlayerProfessions p = new PlayerProfessions();
        p.choose(Profession.MINER);
        long cap = Gates.bankCap(5, 3);
        p.addXp(Profession.MINER, 1_000_000, 5, cap);
        assertEquals(5, p.level(Profession.MINER));
        assertEquals(cap, p.get(Profession.MINER).bank());
        long before = p.totalXp(Profession.MINER);
        p.addXp(Profession.MINER, 1_000_000, 5, cap);
        assertEquals(before, p.totalXp(Profession.MINER), "a full bank takes no more");

        JsonElement saved = PlayerProfessions.CODEC.encodeStart(JsonOps.INSTANCE, p).getOrThrow();
        PlayerProfessions read = PlayerProfessions.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
        assertEquals(cap, read.get(Profession.MINER).bank(), "the bank is saved");

        read.addXp(Profession.MINER, 0, 20, 0);
        assertEquals(0, read.get(Profession.MINER).bank());
        assertEquals(before, read.totalXp(Profession.MINER), "nothing is lost when it is paid out");
        assertTrue(read.level(Profession.MINER) >= 7, "three levels wait behind the gate, reached " + read.level(Profession.MINER));
    }

    @Test
    void theQuestLogSurvivesARestart() {
        QuestLog log = new QuestLog();
        QuestLog.Active a = log.start("miner/gate_2");
        a.part(1);
        a.progress(1, 7);
        a.newMark(0);
        a.place(0, GlobalPos.of(Level.OVERWORLD, new BlockPos(12, -3, 400)));
        log.finish("miner/gate_1", true);
        log.finish("miner/entry", false);
        log.choose("miner/gate_1", "home");
        JsonElement saved = QuestLog.CODEC.encodeStart(JsonOps.INSTANCE, log).getOrThrow();
        QuestLog read = QuestLog.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
        QuestLog.Active b = read.active("miner/gate_2");
        assertEquals(1, b.part());
        assertEquals(7, b.progress(1));
        assertEquals(a.mark(0), b.mark(0));
        assertEquals(a.place(0), b.place(0));
        assertTrue(read.done("miner/gate_1") && read.rewarded("miner/gate_1"));
        assertTrue(read.done("miner/entry") && !read.rewarded("miner/entry"));
        assertEquals("home", read.choice("miner/gate_1"));
        assertFalse(read.done("miner/gate_2"));
    }

    @Test
    void whatTheDialogSaidOfATaskStaysWithThePlayer() {
        Quest q = Quest.CODEC.parse(JsonOps.INSTANCE, com.google.gson.JsonParser.parseString("""
            {"profession": "miner", "kind": "gate", "number": 1, "mentor": "hnat", "parts": [
              {"tasks": [{"type": "bring", "count": 10, "items": ["minecraft:coal"], "stars": 1}, {"type": "visit"}]},
              {"tasks": [{"type": "kill", "count": 3}]}]}""")).getOrThrow();
        QuestLog log = new QuestLog();
        QuestLog.Active a = log.start(q.id());
        assertEquals(10, a.tasks(q).get(0).count());
        a.change(0, new Quest.Change(25, 0, List.of("minecraft:gold_ingot"), List.of(), "Gold for Hnat"));
        log.owe("miner/entry");
        QuestLog read = QuestLog.CODEC.parse(JsonOps.INSTANCE, QuestLog.CODEC.encodeStart(JsonOps.INSTANCE, log).getOrThrow()).getOrThrow();
        QuestLog.Active b = read.active(q.id());
        Quest.Task t = b.tasks(q).get(0);
        assertEquals(25, t.count());
        assertEquals(List.of("minecraft:gold_ingot"), t.items());
        assertEquals(1, t.stars(), "what the dialog leaves out stays");
        assertEquals("Gold for Hnat", b.text(q, 0).getString());
        assertEquals(Set.of("miner/entry"), read.owed());
        b.part(1);
        assertEquals(3, b.tasks(q).get(0).count(), "the next part starts clean");
        b.part(2);
        assertEquals(List.of(), b.tasks(q));
    }

    @Test
    void gatesFromACommandAreCleaned() {
        Set<Integer> clean = new HashSet<>(QuestConfig.cleanGates(List.of(60, 5, 5, 0, 140, 20)));
        assertEquals(Set.of(5, 20, 60), clean);
        List<Integer> sorted = QuestConfig.cleanGates(List.of(60, 5, 20));
        assertEquals(List.of(5, 20, 60), sorted);
    }
}
