package com.example.mod_template.quest;

import com.example.mod_template.ModTemplate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Dev-only, on with {@code FALLEN_EDEN_QUESTS=4}: puts the player where each story sends them, in natural country, and
 * looks where the hiding places turn up. Writes «HIDING» lines to the log and stops the game: a disposable world only.
 */
public final class HidingProbe {

    private static final int SITES = 2;
    private static final int CALLS = 60;

    private record Look(String quest, Quest.Task task) {
    }

    private static final List<Look> TODO = new ArrayList<>();
    private static int ticks;

    private HidingProbe() {
    }

    public static void init() {
        if (!"4".equals(System.getenv("FALLEN_EDEN_QUESTS"))) {
            return;
        }
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getPlayerList().getPlayers().isEmpty() || ++ticks < 60) {
                return;
            }
            if (ticks == 60) {
                Set<String> seen = new HashSet<>();
                for (String id : Quests.ids()) {
                    for (Quest.Part part : Quests.get(id).parts()) {
                        for (Quest.Task t : part.tasks()) {
                            // the time does not change the place
                            if (t.hidden() && seen.add(t.where().biomes() + " " + t.where().minY() + " " + t.where().maxY())) {
                                TODO.add(new Look(id, t));
                            }
                        }
                    }
                }
                rules(server.getPlayerList().getPlayers().get(0));
                String only = System.getenv("FALLEN_EDEN_ONLY"); // «quest,quest»
                TODO.removeIf(l -> only != null && !List.of(only.split(",")).contains(l.quest));
                String skip = System.getenv("FALLEN_EDEN_SKIP"); // what an earlier run has measured
                TODO.subList(0, skip == null ? 0 : Math.min(TODO.size(), Integer.parseInt(skip))).clear();
                return;
            }
            if (TODO.isEmpty()) {
                ModTemplate.LOGGER.info("HIDING end");
                Runtime.getRuntime().halt(0);
            }
            Look one = TODO.remove(0);
            try {
                look(server.overworld(), server.getPlayerList().getPlayers().get(0), one);
            } catch (RuntimeException e) {
                ModTemplate.LOGGER.error("HIDING {} threw", one.quest, e);
            }
        });
    }

    private static void look(ServerLevel level, ServerPlayer p, Look one) {
        Place w = one.task.where();
        p.setInvulnerable(true);
        level.setWeatherParameters(6000, 0, false, false);
        level.setDayTime(switch (w.time()) {
            case "night" -> 18000;
            case "dawn" -> 23500;
            case "dusk" -> 12600;
            default -> 6000;
        });
        boolean deep = w.maxY() < 60;
        RandomSource random = RandomSource.create(one.quest.hashCode());
        BlockPos home = level.getSharedSpawnPos();
        int tried = 0;
        double nearest = -1;
        List<BlockPos> sites = new ArrayList<>();
        // the country round the spawn, ring by ring: how far does the player walk at least?
        for (int r = 250; r < 4000 && sites.size() < SITES; r += 40) {
            for (int n = 0; n < 6 && sites.size() < SITES; n++) {
                tried++;
                double a = random.nextDouble() * Math.PI * 2;
                int x = home.getX() + (int) (Math.cos(a) * r);
                int z = home.getZ() + (int) (Math.sin(a) * r);
                int top = deep ? 0 : level.getChunkSource().getGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level,
                    level.getChunkSource().randomState());
                if (!deep && !w.matches(level, new BlockPos(x, top, z))) {
                    continue;
                }
                BlockPos at = deep ? cave(level, x, z, w, random) : new BlockPos(x, height(level, x, z), z);
                if (at == null || !w.matches(level, at) || !stand(level, at)) { // not inside the leaves of a tree
                    continue;
                }
                if (sites.stream().anyMatch(s -> s.closerThan(at, 300))) {
                    continue;
                }
                nearest = nearest < 0 ? r : nearest;
                sites.add(at);
            }
        }
        int calls = 0;
        long spent = 0;
        int hits = 0;
        int water = 0;
        int dark = 0;
        int cut = 0;
        int wet = 0;
        String bad = "";
        int leaves = 0;
        int depth = 0;
        for (BlockPos at : sites) { // all at once: the chunks are made side by side
            level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.PORTAL, new net.minecraft.world.level.ChunkPos(at), 2, at);
        }
        for (BlockPos at : sites) {
            for (int cx = -2; cx <= 2; cx++) {
                for (int cz = -2; cz <= 2; cz++) {
                    level.getChunk((at.getX() >> 4) + cx, (at.getZ() >> 4) + cz);
                }
            }
            p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            wet += level.getFluidState(at.below()).isEmpty() ? 0 : 1;
            Set<BlockPos> walk = walk(level, at);
            for (int n = 0; n < CALLS; n++) {
                calls++;
                long before = System.nanoTime();
                BlockPos s = Hiding.spot(level, p, one.task);
                spent += System.nanoTime() - before;
                if (s == null) {
                    continue;
                }
                hits++;
                boolean under = !level.getFluidState(s).isEmpty();
                boolean roof = !deep && !under && level.getBrightness(LightLayer.SKY, s) == 0;
                boolean closed = !walk.contains(s);
                water += under ? 1 : 0;
                for (BlockPos up = s; under && !level.getFluidState(up).isEmpty(); up = up.above()) {
                    depth++;
                }
                leaves += level.getBlockState(s.below()).is(net.minecraft.tags.BlockTags.LEAVES) ? 1 : 0;
                dark += roof ? 1 : 0;
                cut += closed ? 1 : 0;
                if (bad.isEmpty() && (under || roof || closed)) {
                    bad = (under ? "water " : "") + (roof ? "dark " : "") + (closed ? "closed " : "") + s.toShortString() + " from " + at.toShortString();
                }
            }
        }
        ModTemplate.LOGGER.info(String.format(Locale.ROOT, "HIDING %s|%s|sites %d|nearest %.0f|hit %.0f%%|seconds %.0f|water %.0f%%|depth %.0f|leaves %.0f%%|dark %.0f%%|closed %.0f%%|on water %d|ms %.1f|%s",
            one.quest, one.task.find(), sites.size(), nearest, 100.0 * hits / Math.max(1, calls), hits == 0 ? -1 : 18.0 * calls / hits,
            100.0 * water / Math.max(1, hits), (double) depth / Math.max(1, water), 100.0 * leaves / Math.max(1, hits), 100.0 * dark / Math.max(1, hits), 100.0 * cut / Math.max(1, hits), wet, spent / 1e6 / Math.max(1, calls), bad));
    }

    // ------------------------------------------------------------------ the dead ends (2026-12-27)

    /** A quest whose thing lies at this place, claimed by a stranger since: whether the place is given up. */
    public static boolean leavesClaim(ServerPlayer p, String quest, BlockPos claimed) {
        QuestConfig.get().enabled = true; // not saved
        QuestConfig.get().findDistance = 0;
        fresh(p, com.example.mod_template.profession.Profession.byId(quest.substring(0, quest.indexOf('/'))), 20);
        Quest q = Quests.get(quest);
        QuestService.forceStart(p, q);
        QuestLog.Active a = QuestLog.of(p).active(quest);
        int i = task(q, a.part(), Quest.Task::hidden);
        a.place(i, net.minecraft.core.GlobalPos.of(p.level().dimension(), claimed));
        Hiding.second(p);
        return a.place(i) == null && Hiding.bar(p.serverLevel(), claimed) == Hiding.Bar.CLAIM;
    }

    public static void fresh(ServerPlayer p, com.example.mod_template.profession.Profession chosen, int level) {
        var data = new com.example.mod_template.profession.PlayerProfessions();
        if (chosen != null) {
            data.choose(chosen);
            data.setLevel(chosen, level);
        }
        p.setAttached(com.example.mod_template.profession.ProfessionService.PROGRESS, data);
        com.example.mod_template.profession.ProfessionService.changed(p);
    }

    private static void rule(String what, boolean ok, Object seen) {
        ModTemplate.LOGGER.info("RULE {} {}: {}", ok ? "ok  " : "FAIL", what, seen);
    }

    private static int task(Quest q, int part, java.util.function.Predicate<Quest.Task> which) {
        List<Quest.Task> tasks = q.parts().get(part).tasks();
        for (int i = 0; i < tasks.size(); i++) {
            if (which.test(tasks.get(i))) {
                return i;
            }
        }
        throw new IllegalStateException(q.id());
    }

    private static void learn(ServerPlayer p, int upTo) {
        try {
            var learn = com.example.mod_template.research.Journals.class.getDeclaredMethod("learn", java.util.UUID.class, String.class);
            learn.setAccessible(true);
            for (var h : com.example.mod_template.station.StationRecipes.of(com.example.mod_template.station.StationRecipe.Kind.RESEARCH)) {
                if (h.value().numbers().level() <= upTo) {
                    learn.invoke(com.example.mod_template.research.Journals.get(p.server), p.getUUID(), h.id().toString());
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void rules(ServerPlayer p) {
        QuestConfig.get().enabled = true; // not saved
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.setInvulnerable(true);
        ServerLevel level = p.serverLevel();
        var alchemist = com.example.mod_template.profession.Profession.ALCHEMIST;
        var smith = com.example.mod_template.profession.Profession.BLACKSMITH;
        // a drink left to discover: the task waits; none left: it is done
        fresh(p, alchemist, 60);
        Quest q = Quests.get("alchemist/gate_4");
        QuestService.forceStart(p, q);
        QuestService.forcePart(p, q);
        QuestLog.Active a = QuestLog.of(p).active(q.id());
        int i = task(q, a.part(), t -> t.deed().isPresent());
        learn(p, 50);
        QuestService.second(p);
        rule("a drink of level 60 is left, the task waits", a.progress(i) == 0, a.progress(i));
        learn(p, 60);
        QuestService.second(p);
        rule("every drink up to 60 is known, the task is done", a.progress(i) == 1, a.progress(i));
        fresh(p, smith, 60);
        q = Quests.get("blacksmith/gate_4");
        QuestService.forceStart(p, q);
        QuestService.forcePart(p, q);
        a = QuestLog.of(p).active(q.id());
        i = task(q, a.part(), t -> t.deed().isPresent() && t.deed().get() == com.example.mod_template.profession.Deed.BLUEPRINTS);
        QuestService.second(p);
        rule("a smith has blueprints left, the task waits", a.progress(i) == 0, a.progress(i));
        // found, lost, told, found again
        q = Quests.get("blacksmith/gate_2");
        QuestService.forceStart(p, q);
        a = QuestLog.of(p).active(q.id());
        i = task(q, 0, Quest.Task::hidden);
        rule("the note tells where it hides", QuestService.note(p, q, a, i).getString().length() > 20, QuestService.note(p, q, a, i).getString());
        QuestService.found(p, q.id(), i);
        rule("found: no note", QuestService.note(p, q, a, i).getString().isEmpty() && !QuestService.lost(p, q), QuestService.progress(p, q, a, i));
        p.getInventory().clearContent();
        QuestService.second(p);
        rule("lost: the note says so", QuestService.lost(p, q) && QuestService.progress(p, q, a, i) == 0, QuestService.note(p, q, a, i).getString());
        rule("the mentor lets it be found again", QuestService.findAgain(p, q) && a.progress(i) == 0 && !QuestService.lost(p, q),
            QuestService.note(p, q, a, i).getString());
        // rain at any hour
        fresh(p, com.example.mod_template.profession.Profession.GATHERER, 80);
        q = Quests.get("gatherer/gate_5");
        int last = q.parts().size() - 1;
        Quest.Task rain = q.parts().get(last).tasks().get(task(q, last, t -> t.type() == Quest.TaskType.VISIT));
        level.setDayTime(6000);
        level.setWeatherParameters(0, 6000, true, false);
        level.setRainLevel(1);
        rule("rain at noon counts", rain.where().matches(level, p.blockPosition()), level.isRaining());
        level.setWeatherParameters(6000, 0, false, false);
        level.setRainLevel(0);
        rule("no rain does not", !rain.where().matches(level, p.blockPosition()), level.isRaining());
        rule("too near spawn", Hiding.bar(level, level.getSharedSpawnPos().east(50)) == Hiding.Bar.SPAWN
            && Hiding.bar(level, level.getSharedSpawnPos().east(400)) == Hiding.Bar.NONE, "bars");
    }

    private static int height(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    /** Somewhere to stand in a cave of this chunk. */
    private static BlockPos cave(ServerLevel level, int x, int z, Place w, RandomSource random) {
        level.getChunk(x >> 4, z >> 4);
        for (int n = 0; n < 200; n++) {
            BlockPos at = new BlockPos((x & ~15) + random.nextInt(16), level.getMinBuildHeight() + 5
                + random.nextInt(Math.max(1, w.maxY() - level.getMinBuildHeight() - 5)), (z & ~15) + random.nextInt(16));
            if (stand(level, at) && level.getFluidState(at).isEmpty() && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)) {
                return at;
            }
        }
        return null;
    }

    private static boolean stand(ServerLevel level, BlockPos at) {
        return empty(level, at) && empty(level, at.above());
    }

    private static boolean empty(ServerLevel level, BlockPos at) {
        return level.getBlockState(at).getCollisionShape(level, at).isEmpty() && !level.getFluidState(at).is(net.minecraft.tags.FluidTags.LAVA);
    }

    /** Where one can walk, jump a block, fall or swim from here without digging or building. */
    private static Set<BlockPos> walk(ServerLevel level, BlockPos from) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        seen.add(from);
        next.add(from);
        while (!next.isEmpty() && seen.size() < 60000) {
            BlockPos at = next.poll();
            boolean swims = !level.getFluidState(at).isEmpty();
            boolean stands = swims || !empty(level, at.below());
            List<BlockPos> ways = new ArrayList<>(List.of(at.below()));
            if (swims) {
                ways.add(at.above());
            }
            for (Direction d : Direction.Plane.HORIZONTAL) {
                ways.add(at.relative(d));
                if (stands && empty(level, at.above(2))) {
                    ways.add(at.relative(d).above());
                }
            }
            for (BlockPos w : ways) {
                if (Math.abs(w.getX() - from.getX()) <= 30 && Math.abs(w.getZ() - from.getZ()) <= 30 && Math.abs(w.getY() - from.getY()) <= 32
                    && !seen.contains(w) && stand(level, w)) {
                    seen.add(w);
                    next.add(w);
                }
            }
        }
        return seen;
    }

    // ------------------------------------------------------------------ for the pictures (QuestsEyeCheck)

    /** The player with this quest, at the right time of day, on the ground there. */
    public static void stand(ServerPlayer p, String quest, int x, int y, int z) {
        Quest q = Quests.get(quest);
        ServerLevel level = p.serverLevel();
        level.setWeatherParameters(6000, 0, false, false);
        for (Quest.Part part : q.parts()) {
            for (Quest.Task t : part.tasks()) {
                if (t.hidden()) {
                    level.setDayTime(switch (t.where().time()) {
                        case "night" -> 14000;
                        case "dawn" -> 23000;
                        case "dusk" -> 12000;
                        default -> 6000;
                    });
                }
            }
        }
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.setInvulnerable(true);
        QuestConfig.get().enabled = true; // not saved
        fresh(p, q.kind() == Quest.Kind.ENTRY ? null : q.profession(), 60);
        QuestService.forceStart(p, q);
        p.teleportTo(level, x + 0.5, y, z + 0.5, 0, 0);
    }

    public static BlockPos place(ServerPlayer p, String quest) {
        QuestLog.Active a = QuestLog.of(p).active(quest);
        for (int i = 0; a != null && i < a.tasks(Quests.get(quest)).size(); i++) {
            if (a.place(i) != null) {
                return a.place(i).pos();
            }
        }
        return null;
    }

    /** So many blocks from the place, on the side the player comes from. */
    public static void near(ServerPlayer p, BlockPos place, int far) {
        net.minecraft.world.phys.Vec3 way = p.position().subtract(place.getCenter()).multiply(1, 0, 1).normalize().scale(far);
        int x = (int) Math.floor(place.getX() + 0.5 + way.x);
        int z = (int) Math.floor(place.getZ() + 0.5 + way.z);
        for (int turn = 0; turn < 8; turn++) { // dry feet, if there is such a side
            net.minecraft.world.phys.Vec3 w = way.yRot((float) (turn * Math.PI / 4));
            int tx = (int) Math.floor(place.getX() + 0.5 + w.x);
            int tz = (int) Math.floor(place.getZ() + 0.5 + w.z);
            int h = height(p.serverLevel(), tx, tz);
            if (p.serverLevel().getFluidState(new BlockPos(tx, h - 1, tz)).isEmpty() && Math.abs(h - place.getY()) < 3) {
                x = tx;
                z = tz;
                break;
            }
        }
        p.teleportTo(p.serverLevel(), x + 0.5, place.getY() < 55 ? place.getY() : height(p.serverLevel(), x, z), z + 0.5, 0, 0);
    }

    /** Why nothing turns up here. */
    public static String why(ServerPlayer p, String quest) {
        Quest q = Quests.get(quest);
        QuestLog.Active a = QuestLog.of(p).active(quest);
        StringBuilder out = new StringBuilder(p.blockPosition().toShortString() + " " + p.serverLevel().getBiome(p.blockPosition()).getRegisteredName()
            + " alive " + p.isAlive() + " state " + QuestService.state(p, q) + " bar " + Hiding.bar(p.serverLevel(), p.blockPosition()));
        for (Quest.Task t : a == null ? List.<Quest.Task>of() : a.tasks(q)) {
            if (t.hidden()) {
                out.append(" matches ").append(t.where().matches(p.serverLevel(), p.blockPosition())).append(" spot ").append(Hiding.spot(p.serverLevel(), p, t));
            }
        }
        return out.toString();
    }
}
