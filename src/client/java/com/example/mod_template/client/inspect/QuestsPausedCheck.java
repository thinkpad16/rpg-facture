package com.example.mod_template.client.inspect;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.quest.QuestConfig;
import com.example.mod_template.quest.QuestLog;
import com.example.mod_template.quest.QuestService;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;

/**
 * Dev-only, on with {@code FALLEN_EDEN_QUESTS=3}: the world of QuestsCheck without NPCs_LD. The quests must be on in the
 * settings and yet hold nobody. Names nothing of NPCs_LD, so it runs without it.
 */
public final class QuestsPausedCheck {

    private static int ticks;

    private QuestsPausedCheck() {
    }

    public static void register() {
        if (!"3".equals(System.getenv("FALLEN_EDEN_QUESTS"))) {
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level != null && mc.player != null && mc.getOverlay() == null && ++ticks == 60) {
                mc.getSingleplayerServer().execute(() -> {
                    ServerPlayer p = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    look(p);
                    Minecraft.getInstance().execute(mc::stop);
                });
            }
        });
    }

    private static void look(ServerPlayer p) {
        check("quests are on but wait for NPCs_LD", QuestConfig.get().enabled && QuestConfig.get().paused(), QuestConfig.get().enabled);
        check("the gates are open", QuestService.ceiling(p, Profession.MINER) == Profession.MAX_LEVEL, QuestService.ceiling(p, Profession.MINER));
        PlayerProfessions data = ProfessionService.get(p);
        check("the level stayed", data.level(Profession.MINER) > 5, data.level(Profession.MINER));
        ProfessionXp.award(p, Profession.MINER, 5_000_000);
        check("it grows past the gate of 20", data.level(Profession.MINER) > 20, data.level(Profession.MINER));
        check("what was done is remembered", QuestLog.of(p).rewarded("miner/gate_1"), QuestLog.of(p).allDone());
        check("the quest taken waits", QuestLog.of(p).active("miner/gate_2") != null, QuestLog.of(p).allActive().keySet());
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4), "/profession quests status");
    }

    private static void check(String what, boolean ok, Object seen) {
        ModTemplate.LOGGER.info("QUESTS {} {}: {}", ok ? "ok  " : "FAIL", what, seen);
    }
}
