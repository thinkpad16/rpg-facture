package com.example.mod_template.client.inspect;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.orders.Order;
import com.example.mod_template.orders.OrderPayloads;
import com.example.mod_template.orders.Orders;
import com.example.mod_template.orders.RoyalOrders;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.research.Journals;
import com.example.mod_template.research.Mix;
import com.example.mod_template.research.Research;
import com.example.mod_template.royal.Coins;
import com.example.mod_template.royal.Masterwork;
import com.example.mod_template.royal.Parcels;
import com.example.mod_template.royal.RoyalContent;
import com.example.mod_template.royal.Stock;
import com.example.mod_template.royal.WeaponTrace;
import com.example.mod_template.starfall.Starfall;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Dev-only, on with the environment variable {@code FALLEN_EDEN_MASTERS=1}: walks through the royal table, the order
 * board, the research stand, weapon traces and a whole starfall by the client's own packets, writes what came out to the
 * log («MASTERS ok/FAIL») and shoots every window. Changes the player and the world: a disposable world only.
 */
public final class MastersCheck {

    private record Step(int at, Runnable run) {
    }

    private static final List<Step> STEPS = new ArrayList<>();
    private static final Map<String, Object> NOTES = new HashMap<>();
    private static final AtomicReference<Research.Open> RESEARCH = new AtomicReference<>();
    private static int ticks;
    private static int planned = 100;
    private static boolean refuse;
    private static BlockPos base;

    private MastersCheck() {
    }

    public static void register() {
        if (!"1".equals(System.getenv("FALLEN_EDEN_MASTERS"))) {
            return;
        }
        // stands for a claim or the spawn protection: no block may be used while it is on
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> refuse && !level.isClientSide ? InteractionResult.FAIL : InteractionResult.PASS);
        Minecraft mc = Minecraft.getInstance();
        plan(mc);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null || client.player == null || client.getOverlay() != null) {
                return;
            }
            ticks++;
            while (!STEPS.isEmpty() && STEPS.get(0).at <= ticks) {
                try {
                    STEPS.remove(0).run.run();
                } catch (RuntimeException e) {
                    ModTemplate.LOGGER.error("MASTERS FAIL a step threw", e);
                }
            }
        });
    }

    private static void then(int wait, Runnable run) {
        planned += wait;
        STEPS.add(new Step(planned, run));
    }

    private static void shot(int wait, String name) {
        then(wait, () -> Screenshot.grab(Minecraft.getInstance().gameDirectory, "masters_" + name + ".png",
            Minecraft.getInstance().getMainRenderTarget(), m -> { }));
    }

    private static void check(String what, boolean ok, Object seen) {
        ModTemplate.LOGGER.info("MASTERS {} {}: {}", ok ? "ok  " : "FAIL", what, seen);
    }

    private interface OnServer {
        void run(MinecraftServer server, ServerPlayer p);
    }

    /** Runs on the server's own thread and waits for it, so the next step sees the result. */
    private static void server(OnServer run) {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        server.submit(() -> run.run(server, server.getPlayerList().getPlayer(mc.player.getUUID()))).join();
    }

    private static void use(int dx) {
        Minecraft mc = Minecraft.getInstance();
        BlockPos pos = base.offset(dx, 0, 2);
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
    }

    private static String screen() {
        var s = Minecraft.getInstance().screen;
        return s == null ? "none" : s.getClass().getSimpleName();
    }

    private static ItemStack best(Item item, int count) {
        ItemStack s = new ItemStack(item, count);
        CropQuality.writeToStack(s, CropQuality.FOUR_STARS);
        return s;
    }

    private static void giveParts(ServerPlayer p, StationRecipe r) {
        for (StationRecipe.Part part : r.parts()) {
            Item item = part.ingredient().getItems()[0].getItem();
            for (int left = part.count(); left > 0; ) {
                ItemStack s = best(item, 1);
                s.setCount(Math.min(left, s.getMaxStackSize()));
                left -= s.getCount();
                p.getInventory().add(s);
            }
        }
    }

    private static RecipeHolder<StationRecipe> recipe(StationRecipe.Kind kind, String path) {
        return StationRecipes.of(kind).stream().filter(h -> h.id().getPath().endsWith(path)).findFirst().orElseThrow();
    }

    private static void plan(Minecraft mc) {
        then(0, () -> {
            mc.getWindow().setWindowed(1280, 720);
            mc.options.guiScale().set(3);
            mc.options.pauseOnLostFocus = false;
            mc.resizeDisplay();
            server((server, p) -> {
                p.setGameMode(GameType.SURVIVAL);
                p.getInventory().clearContent();
                p.setInvulnerable(true);
                server.overworld().setDayTime((server.overworld().getDayTime() / 24000L + 1) * 24000L + 6000L);
                PlayerProfessions data = ProfessionService.get(p);
                data.resetAll();
                data.choose(Profession.BLACKSMITH);
                data.choose(Profession.ALCHEMIST);
                data.setLevel(Profession.BLACKSMITH, 100);
                data.setLevel(Profession.ALCHEMIST, 100);
                ProfessionXp.award(p, Profession.BLACKSMITH, 700_000);
                ProfessionService.changed(p);
                ServerLevel level = p.serverLevel();
                BlockPos at = p.blockPosition();
                for (BlockPos b : BlockPos.betweenClosed(at.offset(-4, -1, -4), at.offset(4, 4, 4))) {
                    level.setBlock(b, b.getY() < at.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
                level.setBlock(at.offset(-1, 0, 2), RoyalContent.MASTERWORK_TABLE.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(at.offset(0, 0, 2), RoyalContent.ORDER_BOARD.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(at.offset(1, 0, 2), RoyalContent.RESEARCH_STAND.defaultBlockState(), Block.UPDATE_ALL);
                base = at.immutable();
                p.connection.teleport(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 20);
                Block[] show = {RoyalContent.STAR_LANTERN, RoyalContent.ETERNAL_BOUQUET, RoyalContent.GOLDEN_SCARECROW, RoyalContent.ROYAL_CAKE,
                    RoyalContent.METEOR_ROCK, RoyalContent.METEOR_STAR_ORE};
                for (int i = 0; i < show.length; i++) {
                    level.setBlock(at.offset(i - 2, 0, 4), show[i].defaultBlockState(), Block.UPDATE_ALL);
                }
                check("mastery experience after level 100", data.get(Profession.BLACKSMITH).masteryXp() > 0, data.get(Profession.BLACKSMITH).masteryXp());
                Coins.balance(p, now -> NOTES.put("coins", Math.max(0L, now)));
                NOTES.put("xp", data.get(Profession.BLACKSMITH).masteryXp());
                Orders orders = Orders.get(server);
                for (Order o : List.copyOf(orders.open())) {
                    orders.remove(o);
                }
                for (int i = 0; i < 9; i++) {
                    orders.add(new Order(orders.newId(), new UUID(7, i), "Mira" + i, new ItemStack(i % 2 == 0 ? Items.DIAMOND_SWORD : Items.WHEAT), i % 2 == 0 ? 1 : 32,
                        i % 5, List.of(new ItemStack(Items.EMERALD, 5 + i), new ItemStack(Items.DIAMOND, 2)), 0, i == 3 ? p.getGameProfile().getName() : "",
                        System.currentTimeMillis() + 86_400_000L * (1 + i % 7)));
                }
            });
        });
        shot(40, "00_blocks");

        // ---------------- the royal table (a cook's Seal left from an earlier run may come first: put it aside)
        then(5, () -> mc.setScreen(null));
        then(5, () -> use(-1));
        then(20, () -> check("royal table opens", screen().equals("MasterworkScreen"), screen()));
        shot(1, "01_table");
        then(5, () -> server((server, p) -> {
            StationRecipe r = recipe(StationRecipe.Kind.MASTERWORK, "trace_embers").value();
            giveParts(p, r);
        }));
        shot(10, "02_table_ready");
        if (Coins.exist()) {
            then(5, () -> ClientPlayNetworking.send(new Masterwork.Make(base.offset(-1, 0, 2), recipe(StationRecipe.Kind.MASTERWORK, "trace_embers").id())));
            then(40, () -> server((server, p) -> {
                check("no coins, no work, nothing lost", p.getInventory().countItem(RoyalContent.trace(WeaponTrace.Kind.EMBERS)) == 0
                    && Stock.has(p.getInventory(), recipe(StationRecipe.Kind.MASTERWORK, "trace_embers").value().parts(), 0), "");
                Coins.give(server, p.getUUID(), p.getGameProfile().getName(), 5000, "check");
            }));
            balance(40, "coins given", 5000);
        }
        then(5, () -> ClientPlayNetworking.send(new Masterwork.Make(base.offset(-1, 0, 2), recipe(StationRecipe.Kind.MASTERWORK, "trace_embers").id())));
        then(40, () -> server((server, p) -> check("royal table makes a trace", p.getInventory().countItem(RoyalContent.trace(WeaponTrace.Kind.EMBERS)) == 1,
            p.getInventory().countItem(RoyalContent.trace(WeaponTrace.Kind.EMBERS)))));
        then(5, () -> server((server, p) -> giveParts(p, recipe(StationRecipe.Kind.MASTERY, "blacksmith_1").value())));
        then(10, () -> ClientPlayNetworking.send(new Masterwork.Make(base.offset(-1, 0, 2), recipe(StationRecipe.Kind.MASTERY, "blacksmith_1").id())));
        then(40, () -> server((server, p) -> check("mastery rank taken", ProfessionService.get(p).get(Profession.BLACKSMITH).mastery() == 1,
            ProfessionService.get(p).get(Profession.BLACKSMITH).mastery() + " left " + ProfessionService.get(p).get(Profession.BLACKSMITH).masteryXp())));
        shot(1, "03_table_mastery");
        if (Coins.exist()) {
            balance(5, "the works were paid for", 5000 - 150 - 500);
        }
        then(5, () -> mc.setScreen(null));

        // ---------------- the research stand: solved the way a player would, by what the tries say
        then(5, () -> server((server, p) -> {
            p.getInventory().clearContent();
            for (StationRecipe.Part part : recipe(StationRecipe.Kind.RESEARCH, "miners_glow").value().parts()) {
                p.getInventory().add(new ItemStack(part.ingredient().getItems()[0].getItem(), 64));
            }
            p.getInventory().add(new ItemStack(Items.GLASS_BOTTLE, 4));
            p.getInventory().add(new ItemStack(Items.PAPER, 2));
            p.getInventory().add(new ItemStack(Items.INK_SAC, 2));
        }));
        then(5, () -> use(1));
        then(20, () -> check("research stand opens", screen().equals("ResearchScreen"), screen()));
        shot(1, "04_research");
        for (int i = 0; i < 12; i++) {
            then(12, MastersCheck::guess);
            if (i == 2) {
                shot(12, "05_research_tries");
            }
        }
        then(12, () -> server((server, p) -> {
            String id = recipe(StationRecipe.Kind.RESEARCH, "miners_glow").id().toString();
            check("research solved from its own hints", Journals.get(server).knows(p.getUUID(), id), NOTES.get("tries") + " tries");
            check("the find gives a drink", p.getInventory().countItem(Items.POTION) == 1, p.getInventory().countItem(Items.POTION));
        }));
        then(5, () -> ClientPlayNetworking.send(new Research.Do(base.offset(1, 0, 2), Research.What.MAKE, recipe(StationRecipe.Kind.RESEARCH, "miners_glow").id(), 0, 0, 0)));
        then(10, () -> ClientPlayNetworking.send(new Research.Do(base.offset(1, 0, 2), Research.What.WRITE, recipe(StationRecipe.Kind.RESEARCH, "miners_glow").id(), 0, 0, 0)));
        then(20, () -> server((server, p) -> check("known drink brewed and written down", p.getInventory().countItem(Items.POTION) == 2
            && p.getInventory().countItem(RoyalContent.RESEARCH_NOTES) == 1 && p.getInventory().countItem(Items.GLASS_BOTTLE) == 3,
            p.getInventory().countItem(Items.POTION) + " drinks, " + p.getInventory().countItem(RoyalContent.RESEARCH_NOTES) + " notes")));
        shot(5, "06_research_known");
        then(5, () -> mc.setScreen(null));

        // ---------------- the board, with every block use forbidden as in a claim or at a protected spawn
        then(5, () -> {
            refuse = true;
            use(-1);
        });
        then(15, () -> check("another table stays shut on protected land", mc.screen == null, screen()));
        then(1, () -> use(0));
        then(20, () -> check("the board opens for everybody on protected land", screen().equals("OrderBoardScreen"), screen()));
        shot(5, "07_board");
        then(1, () -> {
            refuse = false;
            server((server, p) -> {
                p.getInventory().clearContent();
                RecipeHolder<StationRecipe> h = RoyalOrders.today(ProfessionService.get(p)).get(0);
                NOTES.put("royal", h);
                giveParts(p, h.value());
                p.getInventory().add(best(Items.DIAMOND_SWORD, 1));
                p.getInventory().add(new ItemStack(Items.EMERALD, 20));
            });
        });
        then(5, () -> click("orders.tab.royal"));
        shot(8, "08_board_royal");
        then(1, () -> ClientPlayNetworking.send(new OrderPayloads.Do(base.offset(0, 0, 2), OrderPayloads.What.ROYAL, 0, royal().id())));
        then(20, () -> server((server, p) -> {
            int n = p.getInventory().countItem(royal().value().result().getItem());
            check("royal order pays", n == royal().value().result().getCount(), royal().id() + " → " + n);
            giveParts(p, royal().value());
        }));
        then(5, () -> ClientPlayNetworking.send(new OrderPayloads.Do(base.offset(0, 0, 2), OrderPayloads.What.ROYAL, 0, royal().id())));
        then(20, () -> server((server, p) -> check("royal order only once a day",
            p.getInventory().countItem(royal().value().result().getItem()) == royal().value().result().getCount(), "")));
        // another player's order delivered
        then(5, () -> server((server, p) -> {
            p.getInventory().clearContent();
            p.getInventory().add(best(Items.DIAMOND_SWORD, 1));
            p.getInventory().add(new ItemStack(Items.EMERALD, 20));
            NOTES.put("order", Orders.get(server).open().stream().filter(o -> o.want().is(Items.DIAMOND_SWORD) && o.stars() == 4).findFirst().orElseThrow());
        }));
        then(5, () -> ClientPlayNetworking.send(new OrderPayloads.Do(base.offset(0, 0, 2), OrderPayloads.What.DELIVER, ((Order) NOTES.get("order")).id(), OrderPayloads.Do.NO_RECIPE)));
        then(20, () -> server((server, p) -> {
            Order o = (Order) NOTES.get("order");
            check("delivery: the sword waits for its owner", Parcels.get(server).of(o.owner()).stream().anyMatch(s -> s.is(Items.DIAMOND_SWORD)), Parcels.get(server).of(o.owner()));
            check("delivery: the payment is mine", p.getInventory().countItem(Items.EMERALD) == 20 + o.pay().get(0).getCount()
                && p.getInventory().countItem(Items.DIAMOND_SWORD) == 0, p.getInventory().countItem(Items.EMERALD));
            check("delivery: the order is gone", Orders.get(server).byId(o.id()) == null, "");
        }));
        // an own order: the form, hanging it, a forged payment, taking it back
        then(5, () -> click("orders.new"));
        shot(8, "09_new_order");
        then(5, () -> server((server, p) -> NOTES.put("emeralds", p.getInventory().countItem(Items.EMERALD))));
        then(2, () -> {
            int slot = mc.player.getInventory().findSlotMatchingItem(new ItemStack(Items.EMERALD));
            ClientPlayNetworking.send(new OrderPayloads.Create(base.offset(0, 0, 2), new ItemStack(Items.CROSSBOW), 1, 3,
                List.of(new OrderPayloads.Paid(slot, new ItemStack(Items.EMERALD, 64))), 0, ""));
        });
        then(20, () -> server((server, p) -> check("a payment the bag does not hold is refused", Orders.get(server).count(p.getUUID()) == 0
            && p.getInventory().countItem(Items.EMERALD) == (int) NOTES.get("emeralds"), Orders.get(server).count(p.getUUID()))));
        then(2, () -> {
            int slot = mc.player.getInventory().findSlotMatchingItem(new ItemStack(Items.EMERALD));
            ClientPlayNetworking.send(new OrderPayloads.Create(base.offset(0, 0, 2), new ItemStack(Items.CROSSBOW), 1, 3,
                List.of(new OrderPayloads.Paid(slot, mc.player.getInventory().getItem(slot).copy())), 0, ""));
        });
        then(20, () -> server((server, p) -> {
            check("own order hangs, the payment left the bag", Orders.get(server).count(p.getUUID()) == 1 && p.getInventory().countItem(Items.EMERALD) == 0,
                p.getInventory().countItem(Items.EMERALD));
            Orders.get(server).open().stream().filter(o -> o.owner().equals(p.getUUID())).findFirst().ifPresent(o -> NOTES.put("own", o.id()));
        }));
        if (Coins.exist()) {
            then(2, () -> ClientPlayNetworking.send(new OrderPayloads.Create(base.offset(0, 0, 2), new ItemStack(Items.TRIDENT), 1, 0, List.of(), 1000, "")));
            balance(40, "coins of an order lie on the board", 3350);
            then(1, () -> server((server, p) -> Orders.get(server).open().stream().filter(o -> o.want().is(Items.TRIDENT)).findFirst()
                .ifPresent(o -> NOTES.put("rich", o.id()))));
            then(1, () -> ClientPlayNetworking.send(new OrderPayloads.Do(base.offset(0, 0, 2), OrderPayloads.What.CANCEL, (int) NOTES.getOrDefault("rich", 0), OrderPayloads.Do.NO_RECIPE)));
            balance(40, "a cancelled order gives the coins back", 4350);
        }
        then(2, () -> mc.screen.onClose());
        then(5, () -> click("orders.tab.mine"));
        shot(8, "10_board_mine");
        then(1, () -> ClientPlayNetworking.send(new OrderPayloads.Do(base.offset(0, 0, 2), OrderPayloads.What.CANCEL, (int) NOTES.getOrDefault("own", 0), OrderPayloads.Do.NO_RECIPE)));
        then(20, () -> server((server, p) -> check("a cancelled order gives everything back", Orders.get(server).count(p.getUUID()) == 0
            && p.getInventory().countItem(Items.EMERALD) == (int) NOTES.get("emeralds"), p.getInventory().countItem(Items.EMERALD))));
        then(2, () -> mc.setScreen(null));

        if (CLAIMS) {
            then(5, () -> server((server, p) -> claim(server, new net.minecraft.world.level.ChunkPos(base.offset(0, 0, 2)), true)));
            then(5, () -> use(-1));
            then(15, () -> check("in another's claim the table stays shut", mc.screen == null, screen()));
            then(1, () -> use(0));
            then(20, () -> check("in another's claim the board opens", screen().equals("OrderBoardScreen"), screen()));
            then(2, () -> {
                mc.setScreen(null);
                server((server, p) -> claim(server, new net.minecraft.world.level.ChunkPos(base.offset(0, 0, 2)), false));
            });
        }

        // ---------------- traces of every kind behind a swing
        for (WeaponTrace.Kind kind : WeaponTrace.Kind.values()) {
            then(4, () -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                server((server, p) -> {
                    ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
                    WeaponTrace.put(sword, kind, 5);
                    p.setItemInHand(InteractionHand.MAIN_HAND, sword);
                });
            });
            then(20, () -> mc.player.swing(InteractionHand.MAIN_HAND));
            shot(5, "11_trace_" + kind.id());
        }

        // ---------------- a star over land that somebody claims while it is on its way
        if (CLAIMS) {
            then(5, () -> server((server, p) -> {
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "starfall start");
                BlockPos c = Starfall.center(server);
                check("a place for the first star was found", c != null, c);
                if (c != null) {
                    NOTES.put("claimed", new net.minecraft.world.level.ChunkPos(c.offset(40, 0, 0)));
                    claim(server, (net.minecraft.world.level.ChunkPos) NOTES.get("claimed"), true);
                }
            }));
            then(660, () -> server((server, p) -> {
                check("the star does not fall on a claim", Starfall.center(server) == null && Starfall.placed(server).isEmpty(), Starfall.center(server));
                claim(server, (net.minecraft.world.level.ChunkPos) NOTES.get("claimed"), false);
            }));
        }

        // ---------------- a whole starfall
        then(5, () -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server((server, p) -> {
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RoyalContent.STAR_COMPASS));
                NOTES.put("back", p.position());
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "starfall start");
                BlockPos c = Starfall.center(server);
                check("a place for the star was found", c != null, c);
                if (c != null) {
                    ServerLevel level = server.overworld();
                    level.getChunk(c.getX() >> 4, (c.getZ() - 20) >> 4);
                    int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, c.getX(), c.getZ() - 20);
                    p.teleportTo(level, c.getX() + 0.5, y + 12, c.getZ() - 20.5, 0, 35);
                    p.getAbilities().mayfly = true;
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                }
            });
        });
        shot(300, "12_star_soon");
        then(420, () -> server((server, p) -> {
            Map<BlockPos, BlockState> was = Starfall.placed(server);
            NOTES.put("placed", was);
            check("the star fell", !was.isEmpty(), was.size() + " blocks");
            check("inside the zone", Starfall.inside(p), "");
            pvp(server, p, true);
        }));
        shot(5, "13_star_fallen");
        then(5, () -> server((server, p) -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "starfall stop")));
        then(20, () -> server((server, p) -> {
            Map<BlockPos, BlockState> was = placed();
            long wrong = was.entrySet().stream().filter(e -> server.overworld().getBlockState(e.getKey()).getBlock() != e.getValue().getBlock()).count();
            pvp(server, p, false);
            check("everything is as it was after the star", wrong == 0 && !Starfall.inside(p), wrong + " of " + was.size() + " differ");
            Vec3 back = (Vec3) NOTES.get("back");
            p.teleportTo(server.overworld(), back.x, back.y, back.z, 0, 0);
        }));
        then(40, () -> {
            ModTemplate.LOGGER.info("MASTERS done");
            mc.stop();
        });
    }

    /** Asks the bank after a while and compares with what the player had when the check began. */
    private static void balance(int wait, String what, long more) {
        then(wait, () -> server((server, p) -> Coins.balance(p, now -> check(what, now == (long) NOTES.getOrDefault("coins", 0L) + more,
            now + ", began with " + NOTES.getOrDefault("coins", 0L)))));
        then(15, () -> { });
    }

    private static final boolean CLAIMS = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("openpartiesandclaims");
    private static final boolean EDEN = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("eden_ld");

    /** Claims a chunk of the overworld for somebody else, or frees it (Open Parties and Claims, by name). */
    private static void claim(MinecraftServer server, net.minecraft.world.level.ChunkPos chunk, boolean on) {
        try {
            Object api = Class.forName("xaero.pac.common.server.api.OpenPACServerAPI").getMethod("get", MinecraftServer.class).invoke(null, server);
            Object claims = Class.forName("xaero.pac.common.server.api.OpenPACServerAPI").getMethod("getServerClaimsManager").invoke(api);
            Class<?> type = Class.forName("xaero.pac.common.server.claims.api.IServerClaimsManagerAPI");
            ResourceLocation overworld = ServerLevel.OVERWORLD.location();
            if (on) {
                type.getMethod("claim", ResourceLocation.class, UUID.class, int.class, int.class, int.class, boolean.class)
                    .invoke(claims, overworld, new UUID(5, 5), -1, chunk.x, chunk.z, false);
            } else {
                type.getMethod("unclaim", ResourceLocation.class, int.class, int.class).invoke(claims, overworld, chunk.x, chunk.z);
            }
        } catch (ReflectiveOperationException e) {
            check("claiming a chunk", false, e);
        }
    }

    /** Two players side by side, in the zone or after it: may they fight, and how much of a blow is left. */
    private static void pvp(MinecraftServer server, ServerPlayer p, boolean zone) {
        var other = net.fabricmc.fabric.api.entity.FakePlayer.get(p.serverLevel(), new com.mojang.authlib.GameProfile(new UUID(9, 9), "Other"));
        other.setPos(p.position());
        if (zone) {
            check("the zone lets them fight", p.canHarmPlayer(other), "");
        }
        if (EDEN) {
            Map<UUID, ServerPlayer> online = Map.of();
            try {
                // Eden asks the server's list, where a made-up player is not: put them there for the question
                var field = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID");
                field.setAccessible(true);
                @SuppressWarnings("unchecked")
                Map<UUID, ServerPlayer> all = (Map<UUID, ServerPlayer>) field.get(server.getPlayerList());
                online = all;
                online.put(other.getUUID(), other);
                Class<?> c = Class.forName("net.ledok.eden_ld.combat.PlayerPvp");
                Object rel = c.getMethod("relation", MinecraftServer.class, net.minecraft.world.entity.Entity.class, UUID.class, UUID.class, boolean.class)
                    .invoke(null, server, p, p.getUUID(), other.getUUID(), false);
                float left = (float) Class.forName("net.ledok.eden_ld.combat.PvpDamage").getMethod("apply", net.minecraft.world.entity.player.Player.class,
                    net.minecraft.world.damagesource.DamageSource.class, float.class).invoke(null, p, p.damageSources().playerAttack(other), 10f);
                check("Eden's PvP " + (zone ? "in the zone: half of 10" : "outside: its own share"), zone == (left == 5f) && zone == rel.toString().equals("ENEMIES"),
                    rel + ", " + left);
            } catch (ReflectiveOperationException e) {
                check("Eden's PvP", false, e);
            } finally {
                if (!online.isEmpty()) {
                    online.remove(other.getUUID());
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<BlockPos, BlockState> placed() {
        return (Map<BlockPos, BlockState>) NOTES.get("placed");
    }

    @SuppressWarnings("unchecked")
    private static RecipeHolder<StationRecipe> royal() {
        return (RecipeHolder<StationRecipe>) NOTES.get("royal");
    }

    /** The next mix that agrees with everything the flask has said so far. */
    private static void guess() {
        ResourceLocation id = recipe(StationRecipe.Kind.RESEARCH, "miners_glow").id();
        List<Mix> tries = new ArrayList<>();
        boolean[] known = {false};
        server((server, p) -> {
            known[0] = Journals.get(server).knows(p.getUUID(), id.toString());
            tries.addAll(Journals.get(server).triesOf(p.getUUID(), id.toString()));
        });
        if (known[0]) {
            return;
        }
        NOTES.put("tries", tries.size() + 1);
        for (int n = 0; n < 216; n++) {
            Mix secret = new Mix(n / 36, n / 6 % 6, n % 6, 3, 0);
            if (tries.stream().allMatch(t -> Mix.tried(secret, t.a(), t.b(), t.c()).equals(t))) {
                ClientPlayNetworking.send(new Research.Do(base.offset(1, 0, 2), Research.What.TRY, id, secret.a(), secret.b(), secret.c()));
                return;
            }
        }
        check("the hints agree with some answer", false, tries);
    }

    /** Presses the window's button that carries these words. */
    private static void click(String key) {
        Minecraft mc = Minecraft.getInstance();
        String text = net.minecraft.network.chat.Component.translatable("screen.mod_template." + key).getString();
        if (mc.screen == null || !com.example.mod_template.client.masters.ClientMasters.press(mc.screen, text)) {
            check("button «" + text + "»", false, screen());
        }
    }
}
