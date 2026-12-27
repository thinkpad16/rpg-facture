package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.client.profession.ProfessionScreen;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiRecipe;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/**
 * Dev-only visual check, on with the environment variable {@code FALLEN_EDEN_AUDIT_SHOTS=1}: logs the tallest card of
 * every kind this mod adds to EMI, then shoots it and the respec question at GUI scales 2, 3 and 4. Changes the
 * player's professions: run it on a disposable world only.
 */
public final class EmiAuditShots {

    static final boolean ON = "1".equals(System.getenv("FALLEN_EDEN_AUDIT_SHOTS"));
    private static final int START = 160;
    private static final int STEP = 10;
    private static final int[] SCALES = {2, 3, 4};

    private static int ticks;
    private static int oldScale;
    private static final List<Map.Entry<String, EmiRecipe>> CARDS = new ArrayList<>();

    private EmiAuditShots() {
    }

    public static void register() {
        if (ON) {
            net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(EmiAuditShots::tick);
        }
    }

    static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || ++ticks < START) {
            return;
        }
        if (ticks == START) {
            prepare(mc);
        }
        int t = ticks - START - 40;
        if (t < 0) {
            return;
        }
        int perScale = CARDS.size() + 1;
        int shot = t / STEP;
        int scaleIndex = shot / perScale;
        if (scaleIndex >= SCALES.length) {
            if (shot == perScale * SCALES.length && t % STEP == 0) {
                mc.options.guiScale().set(oldScale);
                ModTemplate.LOGGER.info("AUDIT SHOTS done");
                mc.stop();
            }
            return;
        }
        int page = shot % perScale;
        if (t % STEP == 0) {
            if (page == 0) {
                mc.options.guiScale().set(SCALES[scaleIndex]);
                mc.resizeDisplay();
                ProfessionScreen screen = new ProfessionScreen(Profession.COOK, null, null);
                mc.setScreen(screen);
                screen.benchRespec();
            } else {
                mc.setScreen(null);
                EmiApi.displayRecipe(CARDS.get(page - 1).getValue());
            }
        } else if (t % STEP == STEP - 2) {
            String name = page == 0 ? "respec" : CARDS.get(page - 1).getKey();
            Screenshot.grab(mc.gameDirectory, "audit_s" + SCALES[scaleIndex] + "_" + name + ".png", mc.getMainRenderTarget(), m -> { });
        }
    }

    private static void prepare(Minecraft mc) {
        oldScale = mc.options.guiScale().get();
        mc.getWindow().setWindowed(1920, 1080);
        Map<String, EmiRecipe> tallest = new TreeMap<>();
        for (EmiRecipe r : EmiApi.getRecipeManager().getRecipes()) {
            if (r.getClass().getName().startsWith("com.example.mod_template.")) {
                tallest.merge(r.getClass().getSimpleName() + (r instanceof EmiHowTo ? r.getId().getPath().replace('/', '_') : r instanceof EmiMasters ? "_" + r.getCategory().getId().getPath() : ""), r, (a, b) -> b.getDisplayHeight() > a.getDisplayHeight() ? b : a);
            }
        }
        CARDS.addAll(tallest.entrySet());
        StringBuilder heights = new StringBuilder();
        tallest.forEach((k, v) -> heights.append(k).append('=').append(v.getDisplayWidth()).append('x').append(v.getDisplayHeight()).append(' '));
        ModTemplate.LOGGER.info("AUDIT SHOTS tallest cards: {}", heights);
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        if (server != null) {
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(id);
                var data = ProfessionService.get(player);
                for (Profession p : data.chosenProfessions()) {
                    data.abandon(p);
                }
                data.choose(Profession.COOK);
                data.setLevel(Profession.COOK, 50);
                data.addXp(Profession.COOK, 20_000);
                data.learnAll(Profession.COOK, List.of("fine_taste", "sharp_blade", "pantry"));
                ProfessionService.sync(player);
            });
        }
    }
}
