package com.example.mod_template.command;

import com.example.mod_template.alchemy.PotionGrade;
import com.example.mod_template.alchemy.ProfessionEffects;
import com.example.mod_template.cook.MealSynergy;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.farmer.FarmerContent;
import com.example.mod_template.farmer.Pedigree;
import com.example.mod_template.farmer.SeedBreeding;
import com.example.mod_template.farmer.SeedGenome;
import com.example.mod_template.farmer.TendedFarmlandBlock;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.forge.IngotPileBlock;
import com.example.mod_template.forge.IngotPileBlockEntity;
import com.example.mod_template.forge.QuenchBarrelBlock;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.jeweler.GemCatalog;
import com.example.mod_template.jeweler.GemLink;
import com.example.mod_template.jeweler.Jewel;
import com.example.mod_template.lily.RpgLilyBlock;
import com.example.mod_template.lily.RpgLilyTier;
import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.mining.crystal.CrystalSkeletonEntity;
import com.example.mod_template.mining.crystal.CrystalSpiderEntity;
import com.example.mod_template.mining.crystal.CrystalZombieEntity;
import com.example.mod_template.mining.crystal.RpgCrystalBlock;
import com.example.mod_template.ore.RpgOreBlock;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionPerk;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionTree;
import com.example.mod_template.profession.ProfessionTrees;
import com.example.mod_template.reed.RpgReedBlock;
import com.example.mod_template.reed.RpgReedTier;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModDecorBlocks;
import com.example.mod_template.registry.ModEntities;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.smith.SmithPerks;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * {@code /testground} builds a complete all-mechanics test polygon in the sky:
 * <ul>
 *   <li><b>Row A (8 booths):</b> Hub, Farmer (tended soil, stems, breeding/grafting GUI, seed bag/cabinet, ranch),
 *       Cook (all vanilla + pack stations, FloraFare &amp; feasts), Alchemist (4 stations, 14 profession potions,
 *       5 weapon oils, Philosopher's Stone), Blacksmith (hearth + 4 flames, anvil, quench barrel, floor ingot pile,
 *       repair kits &amp; damaged gear, gem inlay), Jeweler (2 tables, 3 upgrades, crown, sockets, staves),
 *       Miner (2 crucible smelters, gold pan pool, seismoprobe, grindstone, pickaxe echo), Gatherer (2 drying racks,
 *       satchel, herbarium, vitality seeds).</li>
 *   <li><b>Row B:</b> All 8 wild &amp; regenerating plant and multi-face ore vein showcases with labeled banners.</li>
 *   <li><b>Row C:</b> Single-block ore boulders &amp; regenerating veins, all 5×3 cave crystals + wall crystal,
 *       disguised Crystal Spider &amp; Crystal Mob / Weapon Oil arena, Pickaxe Echo &amp; miss-echo tunnel block,
 *       WildForage natural plants patch, and all 16 decorative blocks gallery.</li>
 * </ul>
 * Subcommands: {@code /testground}, {@code /testground rebuild}, {@code /testground perks <profession>},
 * {@code /testground tp <zone>}, {@code /testground spawnmobs}, {@code /testground clearmobs}.
 */
public final class TestGroundCommand {

    private static final int FLOOR = 120;
    private static final int DEEP_Y = -10;
    private static final int BOOTH = 18;
    private static final int ROW_B = 16;
    private static final int ROW_C = 36;
    private static final int DEPTH = ROW_C + 22;
    private static final String MARK_FILE = "mod_template_testground.txt";
    private static final String REBUILD_ONCE_FLAG = "mod_template_testground_rebuild_once.flag";
    private static final List<String> ZONES = List.of(
        "hub", "farmer", "cook", "alchemist", "blacksmith", "jeweler", "miner", "gatherer",
        "boulders", "crystals", "combat", "echo", "deep", "wild", "decor");

    private TestGroundCommand() {
    }

    private static boolean builtThisLaunch;

    /**
     * With {@code -Dmod_template.testGround=true} or a one-shot {@value #REBUILD_ONCE_FLAG} file in the save root,
     * the polygon is rebuilt in-place for the first player who joins (once per launch; the flag file is removed).
     */
    public static void init() {
        boolean jvmFlag = Boolean.getBoolean("mod_template.testGround");
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (builtThisLaunch) {
                return;
            }
            Path onceFlag = server.getWorldPath(LevelResource.ROOT).resolve(REBUILD_ONCE_FLAG);
            boolean hasOnceFlag = Files.exists(onceFlag);
            if (!jvmFlag && !hasOnceFlag) {
                return;
            }
            builtThisLaunch = true;
            if (hasOnceFlag) {
                try {
                    Files.deleteIfExists(onceFlag);
                } catch (java.io.IOException e) {
                    com.example.mod_template.ModTemplate.LOGGER.warn("Test ground: could not clear one-shot flag", e);
                }
            }
            ServerPlayer player = handler.getPlayer();
            server.tell(new TickTask(server.getTickCount() + 40, () -> build(player, true)));
        });
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("testground")
            .requires(src -> src.hasPermission(2))
            .executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                MinecraftServer server = ctx.getSource().getServer();
                server.tell(new TickTask(server.getTickCount() + 1, () -> build(player, false)));
                ctx.getSource().sendSuccess(() -> Component.literal("Будую повний полігон…").withStyle(ChatFormatting.GOLD), false);
                return 1;
            })
            .then(Commands.literal("rebuild")
                .executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    MinecraftServer server = ctx.getSource().getServer();
                    server.tell(new TickTask(server.getTickCount() + 1, () -> build(player, true)));
                    ctx.getSource().sendSuccess(() -> Component.literal("Оновлюю полігон на місці…").withStyle(ChatFormatting.GOLD), false);
                    return 1;
                }))
            .then(Commands.literal("tp").then(Commands.argument("zone", StringArgumentType.word())
                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(ZONES, b))
                .executes(ctx -> teleportZone(ctx.getSource(), StringArgumentType.getString(ctx, "zone")))))
            .then(Commands.literal("spawnmobs")
                .executes(ctx -> respawnCombatMobs(ctx.getSource())))
            .then(Commands.literal("clearmobs")
                .executes(ctx -> clearCombatMobs(ctx.getSource())))
            .then(Commands.literal("perks").then(Commands.argument("profession", StringArgumentType.word())
                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Arrays.stream(Profession.values()).map(Profession::id), b))
                .executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    Profession p = Profession.byId(StringArgumentType.getString(ctx, "profession"));
                    if (p == null) {
                        ctx.getSource().sendFailure(Component.literal("Немає такої професії"));
                        return 0;
                    }
                    int n = learnAll(player, p);
                    ctx.getSource().sendSuccess(() -> Component.literal("Вивчено перків: " + n + " (" + p.defaultName() + ")")
                        .withStyle(ChatFormatting.GREEN), false);
                    return n;
                }))));
    }

    /** Every perk of the profession at its top rank (the profession is taken first if it is not yet). */
    static int learnAll(ServerPlayer player, Profession p) {
        PlayerProfessions data = ProfessionService.get(player);
        if (!data.isChosen(p) && !data.choose(p)) {
            return 0;
        }
        ProfessionTree tree = ProfessionTrees.get(p);
        if (tree == null) {
            return 0;
        }
        int n = 0;
        for (ProfessionPerk perk : tree.perks()) {
            data.forceRank(p, perk.id(), perk.maxRank());
            n++;
        }
        ProfessionService.changed(player);
        return n;
    }

    private static int[] savedOrigin(MinecraftServer server) {
        Path mark = server.getWorldPath(LevelResource.ROOT).resolve(MARK_FILE);
        try {
            String[] xz = Files.readString(mark).trim().split("\\s+");
            return new int[] { Integer.parseInt(xz[0]), Integer.parseInt(xz[1]) };
        } catch (Exception ignored) {
            return null;
        }
    }

    private static int teleportZone(CommandSourceStack src, String zone) {
        ServerPlayer player;
        try {
            player = src.getPlayerOrException();
        } catch (Exception e) {
            return 0;
        }
        int[] xz = savedOrigin(src.getServer());
        if (xz == null) {
            src.sendFailure(Component.literal("Полігон ще не побудовано — введи /testground"));
            return 0;
        }
        int x0 = xz[0];
        int z0 = xz[1];
        double tx;
        double ty = FLOOR + 1;
        double tz;
        float yaw = 180f;
        switch (zone.toLowerCase()) {
            case "hub" -> { tx = x0 + 8.5; tz = z0 + 9.5; }
            case "farmer" -> { tx = x0 + BOOTH + 8.5; tz = z0 + 10.5; }
            case "cook" -> { tx = x0 + BOOTH * 2 + 8.5; tz = z0 + 10.5; }
            case "alchemist" -> { tx = x0 + BOOTH * 3 + 8.5; tz = z0 + 10.5; }
            case "blacksmith" -> { tx = x0 + BOOTH * 4 + 8.5; tz = z0 + 10.5; }
            case "jeweler" -> { tx = x0 + BOOTH * 5 + 8.5; tz = z0 + 10.5; }
            case "miner" -> { tx = x0 + BOOTH * 6 + 8.5; tz = z0 + 10.5; }
            case "gatherer" -> { tx = x0 + BOOTH * 7 + 8.5; tz = z0 + 10.5; }
            case "boulders" -> { tx = x0 + 13.5; tz = z0 + ROW_C + 2.5; yaw = 0f; }
            case "crystals" -> { tx = x0 + 45.5; tz = z0 + ROW_C + 2.5; yaw = 0f; }
            case "combat" -> { tx = x0 + 84.5; tz = z0 + ROW_C + 2.5; yaw = 0f; }
            case "echo" -> { tx = x0 + 114.5; tz = z0 + ROW_C + 2.5; yaw = 0f; }
            case "deep" -> { tx = x0 + 113.5; ty = DEEP_Y + 1; tz = z0 + ROW_C + 8.5; yaw = 180f; }
            case "wild" -> { tx = x0 + 130.5; tz = z0 + ROW_C + 2.5; yaw = 0f; }
            case "decor" -> { tx = x0 + 140.5; tz = z0 + ROW_C + 2.5; yaw = 0f; }
            default -> {
                src.sendFailure(Component.literal("Невідома зона: " + zone));
                return 0;
            }
        }
        player.teleportTo(player.serverLevel(), tx, ty, tz, yaw, 0f);
        return 1;
    }

    private static int clearCombatMobs(CommandSourceStack src) {
        int[] xz = savedOrigin(src.getServer());
        if (xz == null) {
            return 0;
        }
        ServerLevel level = src.getLevel();
        AABB box = new AABB(xz[0] + 64, FLOOR, xz[1] + ROW_C, xz[0] + 107, FLOOR + 14, xz[1] + ROW_C + 22);
        int removed = 0;
        for (Entity e : level.getEntities((Entity) null, box, ent -> !(ent instanceof ServerPlayer) && ent instanceof Mob)) {
            e.discard();
            removed++;
        }
        final int count = removed;
        src.sendSuccess(() -> Component.literal("Прибрано мобів на арені: " + count).withStyle(ChatFormatting.YELLOW), false);
        return count;
    }

    private static int respawnCombatMobs(CommandSourceStack src) {
        int[] xz = savedOrigin(src.getServer());
        if (xz == null) {
            src.sendFailure(Component.literal("Полігон ще не побудовано — введи /testground"));
            return 0;
        }
        clearCombatMobs(src);
        int spawned = spawnArenaMobs(src.getLevel(), xz[0], xz[1]);
        src.sendSuccess(() -> Component.literal("Заспавнено тестових мобів на арені: " + spawned
            + " (перевір, щоб складність була не Мирна!)").withStyle(ChatFormatting.GREEN), false);
        return spawned;
    }

    // ------------------------------------------------------------------------------------------------ building

    /**
     * Builds the ground. When {@code inPlace} is true it is rebuilt where it already stands so chests refill,
     * stations refresh, and entities never double.
     */
    private static void build(ServerPlayer player, boolean inPlace) {
        ServerLevel level = player.serverLevel();
        MinecraftServer server = level.getServer();
        BlockPos at = player.blockPosition();
        int x0 = at.getX() - 4;
        int z0 = at.getZ() + 2;
        Path mark = server.getWorldPath(LevelResource.ROOT).resolve(MARK_FILE);
        if (inPlace) {
            int[] saved = savedOrigin(server);
            if (saved != null) {
                x0 = saved[0];
                z0 = saved[1];
            }
        }
        try {
            Files.writeString(mark, x0 + " " + z0);
        } catch (java.io.IOException e) {
            com.example.mod_template.ModTemplate.LOGGER.warn("Test ground: could not keep its place", e);
        }
        Ground g = new Ground(level, player, x0, z0);

        String[] ids = {"hub", "farmer", "cook", "alchemist", "blacksmith", "jeweler", "miner", "gatherer"};
        int width = ids.length * BOOTH + 2;

        // Clean existing non-player entities inside the polygon box (and deep cave) so animals/mobs never duplicate
        AABB clearBox = new AABB(x0 - 4, FLOOR - 4, z0 - 4, x0 + width + 4, FLOOR + 18, z0 + DEPTH + 4);
        for (Entity e : level.getEntities((Entity) null, clearBox, ent -> !(ent instanceof ServerPlayer))) {
            e.discard();
        }
        AABB deepClear = new AABB(x0 + 106, DEEP_Y - 2, z0 + ROW_C, x0 + 123, DEEP_Y + 8, z0 + ROW_C + 16);
        for (Entity e : level.getEntities((Entity) null, deepClear, ent -> !(ent instanceof ServerPlayer))) {
            e.discard();
        }

        // Clear the air and lay the floor across Row A, Row B, and Row C
        for (int x = x0 - 3; x <= x0 + width; x++) {
            for (int z = z0 - 3; z <= z0 + DEPTH; z++) {
                for (int y = FLOOR + 1; y <= FLOOR + 16; y++) {
                    g.set(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                }
                boolean edge = x == x0 - 3 || x == x0 + width || z == z0 - 3 || z == z0 + DEPTH;
                g.set(new BlockPos(x, FLOOR - 1, z), Blocks.STONE.defaultBlockState());
                boolean lamp = Math.floorMod(x, 6) == 0 && Math.floorMod(z, 6) == 0;
                boolean rowBZone = z >= z0 + ROW_B - 1 && z <= z0 + ROW_B + 14;
                boolean walkway = (z >= z0 + 12 && z <= z0 + 14) || (z >= z0 + 31 && z <= z0 + 34);
                Block floorBlock = lamp ? Blocks.SEA_LANTERN
                    : edge ? Blocks.POLISHED_DEEPSLATE
                    : walkway ? Blocks.POLISHED_ANDESITE
                    : rowBZone ? Blocks.GRASS_BLOCK
                    : z >= z0 + ROW_C ? Blocks.DEEPSLATE_TILES
                    : Blocks.SMOOTH_STONE;
                g.set(new BlockPos(x, FLOOR, z), floorBlock.defaultBlockState());
                if (edge) {
                    g.set(new BlockPos(x, FLOOR + 1, z), Blocks.GLASS_PANE.defaultBlockState());
                    g.set(new BlockPos(x, FLOOR + 2, z), Blocks.GLASS_PANE.defaultBlockState());
                }
            }
        }

        // Row B: all 8 plant & multi-face ore vein showcases with labeled banners
        String[][] shows = {
            {"herb showcase", "ГРИБИ (4 тири)", "Ножиці · звичайні й вічні"},
            {"moss showcase", "МОХ (4 тири)", "Мотика · підлога й стіни"},
            {"lily showcase", "ЛАТАТТЯ (4 тири)", "Ножиці · вода й брижі"},
            {"reed showcase", "ОЧЕРЕТ (4 тири)", "Мотика · 2 блоки заввишки"},
            {"resin showcase", "СМОЛА (4 тири)", "Сокира · краплі й калюжі"},
            {"bamboo showcase", "БАМБУК (4 тири)", "Меч · сегменти вгору"},
            {"vitality showcase", "КУЩІ ЖИТТЄСИЛИ", "Ножиці · 5 тирів + насіння"},
            {"orevein showcase", "ЖИЛИ РУДИ (5 тирів)", "Кайло · 90° кути й іскри"}
        };
        for (int i = 0; i < shows.length; i++) {
            int cx = x0 + 9 + i * BOOTH;
            BlockPos stand = new BlockPos(cx, FLOOR + 1, z0 + ROW_B);
            player.teleportTo(level, stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, 0f, 0f);
            server.getCommands().performPrefixedCommand(
                player.createCommandSourceStack().withPermission(4).withSuppressedOutput(), shows[i][0]);
            // Pillar + glowing label sign facing the Row A/B walkway
            BlockPos post = new BlockPos(cx - 5, FLOOR + 1, z0 + ROW_B - 1);
            g.set(post, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
            g.set(post.above(), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
            g.signDir(post.above().north(), Blocks.DARK_OAK_WALL_SIGN, Direction.NORTH, DyeColor.YELLOW, true, List.of(
                line("▼ РЯД Б ▼").withStyle(ChatFormatting.GOLD),
                line(shows[i][1]).withStyle(ChatFormatting.BOLD),
                line(shows[i][2]),
                line("ЛКМ/ПКМ по точці")));
        }

        // Row A: all 8 profession booths
        hub(g, x0);
        farmer(g, x0 + BOOTH);
        cook(g, x0 + BOOTH * 2);
        alchemist(g, x0 + BOOTH * 3);
        smith(g, x0 + BOOTH * 4);
        jeweler(g, x0 + BOOTH * 5);
        miner(g, x0 + BOOTH * 6);
        gatherer(g, x0 + BOOTH * 7);

        // Row C: boulders, eternal veins, 5x3 cave crystals, crystal mob & weapon oil arena, pickaxe echo, deep dark cave (Y=-10), wild forage, decor
        rowCBouldersAndEternal(g, x0 + 1);
        rowCCrystals(g, x0 + 29);
        rowCMobsAndOils(g, x0 + 65);
        rowCEchoTunnel(g, x0 + 107);
        buildDeepCave(g, x0 + 108);
        rowCWildAndDecor(g, x0 + 125);

        for (String cmd : List.of(
            "gamerule doMobSpawning false", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
            "gamerule keepInventory true", "gamerule spawnRadius 0", "time set day", "weather clear", "difficulty normal")) {
            server.getCommands().performPrefixedCommand(
                player.createCommandSourceStack().withPermission(4).withSuppressedOutput(), cmd);
        }

        // Spawn crystal spiders, crystal zombies/skeletons, and oil targets AFTER difficulty is set to normal!
        spawnArenaMobs(level, x0, z0);

        level.setDefaultSpawnPos(new BlockPos(x0 + 8, FLOOR + 1, z0 + 8), 180f);
        player.teleportTo(level, x0 + 8.5, FLOOR + 1, z0 + 9.5, 180f, 0f);
        player.setRespawnPosition(level.dimension(), new BlockPos(x0 + 8, FLOOR + 1, z0 + 9), 180f, true, false);
        player.sendSystemMessage(Component.literal(
            "Повний полігон готовий! Ряд А: 8 стендів професій; Ряд Б: усі 8 рослин і жил; Ряд В: валуни, 5×3 кристали, арена кристальних мобів і масел, Відлуння кайла, WildForage й декор.")
            .withStyle(ChatFormatting.GREEN));
    }

    /** Spawns all 5 disguised Crystal Spiders + Crystal Zombies/Skeletons + Undead Oil targets in Row C Zone 3. */
    private static int spawnArenaMobs(ServerLevel level, int x0, int z0) {
        int spawned = 0;
        RpgOreTier[] tiers = RpgOreTier.values();
        // Pen 1 (x0+66..82, z0+41..52): 5 disguised Crystal Spiders mixed right beside real cave crystals
        int[][] spiderSpots = { {69, 43}, {72, 46}, {75, 43}, {78, 47}, {74, 50} };
        for (int i = 0; i < tiers.length; i++) {
            CrystalSpiderEntity spider = ModEntities.CRYSTAL_SPIDER.create(level);
            if (spider == null) continue;
            spider.setOreTier(tiers[i]);
            spider.setDisguiseSize((i % 3) + 1);
            spider.setDisguised(true);
            spider.setPersistenceRequired();
            spider.moveTo(x0 + spiderSpots[i][0] + 0.5, FLOOR + 1, z0 + spiderSpots[i][1] + 0.5, i * 72f, 0f);
            if (level.addFreshEntity(spider)) {
                spawned++;
            }
        }

        // Pen 2 (x0+85..103, z0+41..52, roofed shade): 2 Crystal Zombies + 2 Crystal Skeletons + 2 Plain Zombies (Blessed Oil)
        RpgOreTier[] zTiers = { RpgOreTier.GLACITE, RpgOreTier.DRACONITE };
        for (int i = 0; i < zTiers.length; i++) {
            CrystalZombieEntity z = ModEntities.CRYSTAL_ZOMBIE.create(level);
            if (z == null) continue;
            z.setOreTier(zTiers[i]);
            z.setBaby(false);
            z.setPersistenceRequired();
            z.moveTo(x0 + 88.5 + i * 4, FLOOR + 1, z0 + 44.5, 180f, 0f);
            if (level.addFreshEntity(z)) spawned++;
        }
        RpgOreTier[] sTiers = { RpgOreTier.VERDANTITE, RpgOreTier.ASTRALITE };
        for (int i = 0; i < sTiers.length; i++) {
            CrystalSkeletonEntity s = ModEntities.CRYSTAL_SKELETON.create(level);
            if (s == null) continue;
            s.setOreTier(sTiers[i]);
            s.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            s.setPersistenceRequired();
            s.moveTo(x0 + 88.5 + i * 4, FLOOR + 1, z0 + 48.5, 180f, 0f);
            if (level.addFreshEntity(s)) spawned++;
        }
        for (int i = 0; i < 2; i++) {
            Zombie dummy = EntityType.ZOMBIE.create(level);
            if (dummy == null) continue;
            dummy.setBaby(false);
            dummy.setPersistenceRequired();
            dummy.setCustomName(Component.literal("Нежить-ціль (Благосл. масло)").withStyle(ChatFormatting.YELLOW));
            dummy.setCustomNameVisible(true);
            dummy.moveTo(x0 + 97.5 + i * 2.5, FLOOR + 1, z0 + 44.5, 180f, 0f);
            if (level.addFreshEntity(dummy)) spawned++;
        }
        // Living non-undead, non-spider targets for Poison Oil + Poisoner perk (undead & spiders are immune to Poison!)
        Pillager livingHostile = EntityType.PILLAGER.create(level);
        if (livingHostile != null) {
            livingHostile.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            livingHostile.setPersistenceRequired();
            livingHostile.setCustomName(Component.literal("Живий ворог (Отрута/Масла)").withStyle(ChatFormatting.GREEN));
            livingHostile.setCustomNameVisible(true);
            livingHostile.moveTo(x0 + 97.5, FLOOR + 1, z0 + 49.5, 180f, 0f);
            if (level.addFreshEntity(livingHostile)) spawned++;
        }
        Cow livingCow = EntityType.COW.create(level);
        if (livingCow != null) {
            livingCow.setPersistenceRequired();
            livingCow.setCustomName(Component.literal("Жива ціль (Отрута/Масла)").withStyle(ChatFormatting.GREEN));
            livingCow.setCustomNameVisible(true);
            livingCow.moveTo(x0 + 100.5, FLOOR + 1, z0 + 49.5, 180f, 0f);
            if (level.addFreshEntity(livingCow)) spawned++;
        }
        return spawned;
    }

    /** Places blocks, signs and chests of the ground; booths sit with their wall at z0 and face south. */
    private static final class Ground {
        final ServerLevel level;
        final ServerPlayer player;
        final int x0;
        final int z0;

        Ground(ServerLevel level, ServerPlayer player, int x0, int z0) {
            this.level = level;
            this.player = player;
            this.x0 = x0;
            this.z0 = z0;
        }

        void set(BlockPos pos, BlockState state) {
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        }

        BlockPos at(int bx, int dx, int dy, int dz) {
            return new BlockPos(bx + dx, FLOOR + dy, z0 + dz);
        }

        /** The back wall of a booth, with its title on top. */
        void wall(int bx, Block block, DyeColor color, String title, String sub) {
            for (int dx = 0; dx < BOOTH - 2; dx++) {
                for (int dy = 1; dy <= 5; dy++) {
                    set(at(bx, dx, dy, 0), block.defaultBlockState());
                }
            }
            sign(at(bx, 7, 4, 1), color, true, List.of(line("════════"), line(title).withStyle(ChatFormatting.BOLD),
                line(sub), line("════════")));
            sign(at(bx, 8, 4, 1), color, true, List.of(line("════════"), line(title).withStyle(ChatFormatting.BOLD),
                line(sub), line("════════")));
        }

        /** Smaller wall segment for Row C zones. */
        void zoneWall(int startX, int len, int zOff, Block block, DyeColor color, String title, String sub) {
            for (int dx = 0; dx < len; dx++) {
                for (int dy = 1; dy <= 4; dy++) {
                    set(new BlockPos(startX + dx, FLOOR + dy, z0 + zOff), block.defaultBlockState());
                }
            }
            int mid = startX + len / 2;
            sign(new BlockPos(mid, FLOOR + 3, z0 + zOff + 1), color, true, List.of(
                line("════════"), line(title).withStyle(ChatFormatting.BOLD), line(sub), line("════════")));
        }

        void sign(BlockPos pos, DyeColor color, boolean glow, List<Component> lines) {
            signDir(pos, Blocks.BIRCH_WALL_SIGN, Direction.SOUTH, color, glow, lines);
        }

        void sign(BlockPos pos, Block kind, DyeColor color, boolean glow, List<Component> lines) {
            signDir(pos, kind, Direction.SOUTH, color, glow, lines);
        }

        void signDir(BlockPos pos, Block kind, Direction facing, DyeColor color, boolean glow, List<Component> lines) {
            set(pos, kind.defaultBlockState().setValue(WallSignBlock.FACING, facing));
            if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
                SignText text = new SignText().setColor(color).setHasGlowingText(glow);
                for (int i = 0; i < Math.min(4, lines.size()); i++) {
                    text = text.setMessage(i, lines.get(i));
                }
                sign.setText(text, true);
                sign.setWaxed(true);
                sign.setChanged();
            }
        }

        /** The steps, one sign each, left to right on the wall. */
        void steps(int bx, String... steps) {
            for (int i = 0; i < Math.min(16, steps.length); i++) {
                List<Component> lines = new ArrayList<>();
                String[] parts = steps[i].split("\\|", -1);
                for (int k = 0; k < parts.length; k++) {
                    lines.add(k == 0 ? line(parts[k]).withStyle(ChatFormatting.DARK_BLUE) : line(parts[k]));
                }
                sign(at(bx, i, 3, 1), DyeColor.BLACK, false, lines);
            }
        }

        /** A clickable dark-oak sign that runs commands line by line. */
        void button(int bx, int dx, int dy, String[] lines, String... commands) {
            buttonAt(at(bx, dx, dy, 1), Direction.SOUTH, lines, commands);
        }

        void buttonAt(BlockPos pos, Direction facing, String[] lines, String... commands) {
            List<Component> out = new ArrayList<>();
            for (int i = 0; i < lines.length; i++) {
                Style style = Style.EMPTY.withColor(i == 0 ? ChatFormatting.GREEN : ChatFormatting.WHITE).withBold(i == 0);
                if (i < commands.length) {
                    style = style.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, commands[i]));
                }
                out.add(Component.literal(lines[i]).withStyle(style));
            }
            for (int i = lines.length; i < commands.length && out.size() < 4; i++) {
                out.add(Component.literal("").withStyle(Style.EMPTY.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, commands[i]))));
            }
            signDir(pos, Blocks.DARK_OAK_WALL_SIGN, facing, DyeColor.WHITE, true, out);
        }

        /** Standard profession booth buttons: level 100, level 1, all perks, perk tree, and TP to Hub. */
        void professionButtons(int bx, Profession p) {
            String id = p.id();
            String name = p.defaultName();
            button(bx, 9, 1, new String[] {"▶ Стати", name, "рівень 100", "скидає інші"},
                "/profession reset @s", "/profession setlevel @s " + id + " 100");
            button(bx, 11, 1, new String[] {"▶ " + name, "рівень 1", "(усе закрите)"},
                "/profession reset @s", "/profession setlevel @s " + id + " 1");
            button(bx, 13, 1, new String[] {"▶ Усі перки", name, "одразу"}, "/testground perks " + id);
            button(bx, 15, 1, new String[] {"▶ Дерево", "перків"}, "/professionscreen @s " + id);
            button(bx, 15, 2, new String[] {"▶ У Хаб"}, "/testground tp hub");
        }

        /** A chest at the wall, labelled by the sign above it. */
        void chest(int bx, int dx, String label, List<ItemStack> items) {
            chestAt(at(bx, dx, 1, 1), Direction.SOUTH, label, items);
        }

        void chestAt(BlockPos pos, Direction facing, String label, List<ItemStack> items) {
            set(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing).setValue(ChestBlock.TYPE, ChestType.SINGLE));
            if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
                int slot = 0;
                for (ItemStack s : items) {
                    if (!s.isEmpty() && slot < chest.getContainerSize()) {
                        chest.setItem(slot++, s);
                    }
                }
                chest.setChanged();
            }
            signDir(pos.above(), Blocks.BIRCH_WALL_SIGN, facing, DyeColor.BROWN, false, List.of(line("Скриня:"), line(label)));
        }

        /** Places a block the way a player would (facing the player, both halves of a two-block station). */
        boolean place(BlockPos pos, String id) {
            Item item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id.contains(":") ? id : "minecraft:" + id)).orElse(Items.AIR);
            if (!(item instanceof BlockItem blockItem)) {
                return false;
            }
            set(pos, Blocks.AIR.defaultBlockState());
            player.teleportTo(level, pos.getX() + 0.5, FLOOR + 1, pos.getZ() + 4.5, 180f, 0f);
            player.setYRot(180f);
            player.setYHeadRot(180f);
            ItemStack stack = new ItemStack(blockItem);
            ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos.below()).add(0, 0.5, 0), Direction.UP, pos.below(), false);
            blockItem.place(new BlockPlaceContext(level, player, InteractionHand.MAIN_HAND, stack, hit));
            player.setItemInHand(InteractionHand.MAIN_HAND, held);
            return true;
        }

        /** Places an optional block by id directly (no player placement flag, so WildForage stays genuinely wild). */
        boolean setBlockId(BlockPos pos, String id) {
            return setBlockWithProps(pos, id);
        }

        /** Places an optional block by id and applies any matching blockstate properties ("key=value"). */
        boolean setBlockWithProps(BlockPos pos, String id, String... kvPairs) {
            Block b = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id.contains(":") ? id : "minecraft:" + id)).orElse(null);
            if (b == null || b == Blocks.AIR) {
                return false;
            }
            BlockState st = b.defaultBlockState();
            for (String kv : kvPairs) {
                int eq = kv.indexOf('=');
                if (eq <= 0) continue;
                String key = kv.substring(0, eq);
                String val = kv.substring(eq + 1);
                Property<?> prop = b.getStateDefinition().getProperty(key);
                if (prop != null) {
                    st = applyProp(st, prop, val);
                }
            }
            set(pos, st);
            return true;
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static BlockState applyProp(BlockState st, Property prop, String val) {
            return (BlockState) prop.getValue(val).map(v -> st.setValue(prop, (Comparable) v)).orElse(st);
        }

        void book(int bx, int dx, String title, String... pages) {
            ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
            List<Filterable<Component>> list = new ArrayList<>();
            for (String p : pages) {
                list.add(Filterable.passThrough(Component.literal(p)));
            }
            book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(title), "Полігон", 0, list, true));
            BlockPos pos = at(bx, dx, 1, 2);
            set(pos, Blocks.LECTERN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
            net.minecraft.world.level.block.LecternBlock.tryPlaceBook(player, level, pos, level.getBlockState(pos), book);
        }
    }

    private static net.minecraft.network.chat.MutableComponent line(String s) {
        return Component.literal(s);
    }

    // ------------------------------------------------------------------------------------------------ items

    private static ItemStack item(String id, int count) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id.contains(":") ? id : "minecraft:" + id))
            .map(i -> new ItemStack(i, Math.max(1, Math.min(count, new ItemStack(i).getMaxStackSize()))))
            .orElse(ItemStack.EMPTY);
    }

    private static ItemStack stars(String id, int count, int stars) {
        ItemStack s = item(id, count);
        if (!s.isEmpty()) {
            CropQuality.writeToStack(s, CropQuality.byLevel(stars));
        }
        return s;
    }

    private static ItemStack herb(String id, int count, HerbQuality q) {
        ItemStack s = item(id, count);
        if (!s.isEmpty()) {
            HerbQuality.writeToStack(s, q);
        }
        return s;
    }

    private static ItemStack ore(String id, int count, OreQuality q) {
        ItemStack s = item(id, count);
        if (!s.isEmpty()) {
            OreQuality.write(s, q);
        }
        return s;
    }

    private static ItemStack oil(String id, int count, PotionGrade grade) {
        ItemStack s = item(id, count);
        if (!s.isEmpty()) {
            PotionGrade.write(s, grade);
        }
        return s;
    }

    private static ItemStack profPotion(Holder<Potion> holder, PotionGrade grade) {
        if (holder == null) {
            return ItemStack.EMPTY;
        }
        ItemStack s = PotionContents.createItemStack(Items.POTION, holder);
        PotionGrade.write(s, grade);
        return s;
    }

    private static ItemStack gradedPotion(Item bottle, Holder<Potion> holder, PotionGrade grade) {
        if (holder == null) {
            return ItemStack.EMPTY;
        }
        ItemStack s = PotionContents.createItemStack(bottle, holder);
        PotionGrade.write(s, grade);
        return s;
    }

    private static ItemStack cookedBy(ItemStack s, String cookName) {
        if (!s.isEmpty() && cookName != null && !cookName.isEmpty()) {
            CustomData.update(DataComponents.CUSTOM_DATA, s, tag -> tag.putString(MealSynergy.KEY, cookName));
        }
        return s;
    }

    private static ItemStack jewelCrafted(ItemStack s, int stars) {
        if (!s.isEmpty()) {
            CustomData.update(DataComponents.CUSTOM_DATA, s, tag -> tag.putInt(Jewel.JEWELCRAFT, stars));
        }
        return s;
    }

    private static ItemStack cutGem(ServerLevel level, String cutId, int grade, boolean legendary, int count) {
        GemCatalog.Cut cut = GemCatalog.byId(cutId);
        if (cut == null || !GemLink.on()) {
            return ItemStack.EMPTY;
        }
        ItemStack s = GemLink.cutGem(level, cut, grade, legendary);
        if (!s.isEmpty()) {
            s.setCount(Math.max(1, Math.min(count, s.getMaxStackSize())));
            OreQuality.write(s, OreQuality.PURE);
        }
        return s;
    }

    /** Creates a gear/jewelry piece with stars, open sockets, and optional pre-seated cut gems (prefix "!" = legendary). */
    private static ItemStack socketedPiece(ServerLevel level, String itemId, int stars, boolean jewelcraft, int sockets, String... cutIds) {
        ItemStack s = item(itemId, 1);
        if (s.isEmpty()) {
            return s;
        }
        if (jewelcraft) {
            jewelCrafted(s, stars);
        } else if (stars > 0) {
            CropQuality.writeToStack(s, CropQuality.byLevel(stars));
        }
        if (sockets > 0 && GemLink.on()) {
            Jewel.setSockets(s, sockets);
            for (String cid : cutIds) {
                boolean leg = cid.startsWith("!");
                ItemStack gem = cutGem(level, leg ? cid.substring(1) : cid, 3, leg, 1);
                if (!gem.isEmpty()) {
                    GemLink.insert(s, gem);
                }
            }
        }
        return s;
    }

    /** Creates a forged piece pre-stamped with SmithPerks.MARK for immediate combat/unbreakable/fireproof testing. */
    private static ItemStack smithMarked(String itemId, int stars, String kind, int sockets, int remainingDurability, String... perks) {
        ItemStack s = stars(itemId, 1, stars);
        if (s.isEmpty()) {
            return s;
        }
        CompoundTag mark = new CompoundTag();
        mark.putBoolean("baked", true);
        mark.putString("kind", kind);
        mark.putBoolean("rare_metal", true);
        for (String perk : perks) {
            mark.putInt(perk, 2);
        }
        CustomData.update(DataComponents.CUSTOM_DATA, s, tag -> tag.put(SmithPerks.MARK, mark));
        if (sockets > 0 && GemLink.on()) {
            Jewel.setSockets(s, sockets);
        }
        if (remainingDurability > 0 && s.isDamageableItem() && s.getMaxDamage() > remainingDurability) {
            s.setDamageValue(s.getMaxDamage() - remainingDurability);
        }
        return s;
    }

    private static ItemStack damaged(String id, float wearFrac) {
        ItemStack s = item(id, 1);
        if (!s.isEmpty() && s.isDamageableItem()) {
            s.setDamageValue(Math.max(1, Math.min(s.getMaxDamage() - 2, Math.round(s.getMaxDamage() * wearFrac))));
        }
        return s;
    }

    private static ItemStack silkPick(ServerLevel level, Item pick) {
        ItemStack s = new ItemStack(pick);
        level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
            .get(Enchantments.SILK_TOUCH).ifPresent(h -> s.enchant(h, 1));
        return s;
    }

    private static ItemStack fortunePick(ServerLevel level, Item pick) {
        ItemStack s = new ItemStack(pick);
        level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
            .get(Enchantments.FORTUNE).ifPresent(h -> s.enchant(h, 3));
        return s;
    }

    private static ItemStack cultivar(String seedItemId, String cropId, int traits, int generation, int stars) {
        return multiCultivar(seedItemId, List.of(cropId), traits, generation, stars);
    }

    private static ItemStack multiCultivar(String seedItemId, List<String> crops, int traits, int generation, int stars) {
        ItemStack s = item(seedItemId, 1);
        if (!s.isEmpty()) {
            SeedGenome g = new SeedGenome(seedItemId, crops, traits, generation);
            SeedBreeding.attach(s, g, stars);
        }
        return s;
    }

    private static ItemStack with(ItemStack s, Consumer<ItemStack> f) {
        if (!s.isEmpty()) {
            f.accept(s);
        }
        return s;
    }

    private static List<ItemStack> list(ItemStack... s) {
        return new ArrayList<>(Arrays.asList(s));
    }

    // ------------------------------------------------------------------------------------------------ Row A booths

    private static void hub(Ground g, int bx) {
        g.wall(bx, Blocks.POLISHED_ANDESITE, DyeColor.WHITE, "ПОЛІГОН", "усі механіки");
        g.steps(bx,
            "1. Ряд А — 8|стендів професій|з усіма|станціями",
            "2. Ряд Б —|усі 7 рослин|і 5 жил руди|(звичайні/вічні)",
            "3. Ряд В —|валуни, кристали|5×3, арена мобів,|Відлуння, декор",
            "4. Зелені|таблички —|клацни, щоб|виконати дію",
            "5. Професій|макс. 2:|«Стати…» скидає|решту",
            "6. Перевіряй у|Виживанні та на|Норм. складності|(для мобів)",
            "7. Клавіші:|U — Відкриття,|H — гайд EMI,|F1 — довідка",
            "8. Оновити|полігон і скрині|— кнопка|«Оновити»");

        // World / mode / utility buttons (wall row 1 & 2, x=8..15)
        g.button(bx, 8, 1, new String[] {"▶ Виживання"}, "/gamemode survival @s");
        g.button(bx, 9, 1, new String[] {"▶ Творчий"}, "/gamemode creative @s");
        g.button(bx, 10, 1, new String[] {"▶ День", "ясно"}, "/time set day", "/weather clear");
        g.button(bx, 11, 1, new String[] {"▶ Світанок", "(Збирач XP)"}, "/time set 23000");
        g.button(bx, 12, 1, new String[] {"▶ Ніч", "(тьмяні IV)"}, "/time set midnight");
        g.button(bx, 13, 1, new String[] {"▶ Дощ"}, "/weather rain");
        g.button(bx, 14, 1, new String[] {"▶ Складність", "Норм"}, "/difficulty normal");
        g.button(bx, 15, 1, new String[] {"▶ Складність", "Мирна"}, "/difficulty peaceful");

        g.button(bx, 8, 2, new String[] {"▶ Поранення", "10 HP"}, "/damage @s 10");
        g.button(bx, 9, 2, new String[] {"▶ +500 XP", "(ковадло/коло)"}, "/xp add @s 500");
        g.button(bx, 10, 2, new String[] {"▶ Мій рівень", "і досвід"}, "/profession show");
        g.button(bx, 11, 2, new String[] {"▶ Скинути", "професії"}, "/profession reset @s");
        g.button(bx, 12, 2, new String[] {"▶ Вилікувати", "й нагодувати"},
            "/effect give @s minecraft:instant_health 1 10", "/effect give @s minecraft:saturation 1 10");
        g.button(bx, 13, 2, new String[] {"▶ Очистити", "ефекти"}, "/effect clear @s");
        g.button(bx, 14, 2, new String[] {"▶ Чат ★★★★", "Коваль/Шахтар"}, "/smith", "/miner");
        g.button(bx, 15, 2, new String[] {"▶ Оновити", "полігон"}, "/testground rebuild");

        // Quick-teleport kiosk stand in the Hub courtyard (z0 + 5, facing south, all 14 zones!)
        String[][] tps = {
            {"▶ Фермер", "farmer"}, {"▶ Кухар", "cook"}, {"▶ Алхімік", "alchemist"},
            {"▶ Коваль", "blacksmith"}, {"▶ Ювелір", "jeweler"}, {"▶ Шахтар", "miner"}, {"▶ Збирач", "gatherer"},
            {"▶ Валуни", "boulders"}, {"▶ Кристали", "crystals"}, {"▶ Арена мобів", "combat"},
            {"▶ Відлуння", "echo"}, {"▶ Шахта Y=-10", "deep"}, {"▶ Дикі (Wild)", "wild"}, {"▶ Декор (16)", "decor"}
        };
        for (int i = 0; i < 7; i++) {
            BlockPos p = g.at(bx, 2 + i * 2, 1, 5);
            g.set(p, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
            g.set(p.above(), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
            g.buttonAt(p.south(), Direction.SOUTH, new String[] {tps[i][0], "телепорт"}, "/testground tp " + tps[i][1]);
            g.buttonAt(p.above().south(), Direction.SOUTH, new String[] {tps[i + 7][0], "телепорт"}, "/testground tp " + tps[i + 7][1]);
        }

        // Hub chests
        g.chest(bx, 1, "інструменти", list(
            item("netherite_pickaxe", 1), item("diamond_pickaxe", 1), silkPick(g.level, Items.DIAMOND_PICKAXE),
            item("iron_pickaxe", 1), item("shears", 1), item("iron_hoe", 1), item("iron_axe", 1),
            item("diamond_sword", 1), item("shield", 1), item("cooked_beef", 64), item("golden_apple", 16),
            item("torch", 64), item("water_bucket", 1), item("bucket", 1), item("map", 1), item("compass", 1), item("clock", 1)));
        g.chest(bx, 3, "екіпірування", list(
            item("diamond_helmet", 1), item("diamond_chestplate", 1), item("diamond_leggings", 1), item("diamond_boots", 1),
            item("iron_helmet", 1), item("iron_chestplate", 1), item("iron_leggings", 1), item("iron_boots", 1),
            item("elytra", 1), item("firework_rocket", 64)));
        List<ItemStack> allPots = new ArrayList<>();
        for (Holder<Potion> pot : ProfessionEffects.allPotions()) {
            allPots.add(profPotion(pot, PotionGrade.PERFECT));
        }
        g.chest(bx, 5, "14 зілль проф.", allPots);

        g.book(bx, 7, "Полігон: повний гід",
            "ПОВНИЙ ПОЛІГОН ПРОФЕСІЙ\n\nРяд А (зліва направо):\nХаб, Фермер, Кухар, Алхімік, Коваль, Ювелір, Шахтар, Збирач.\n\nРяд Б: 7 рослин (звичайні й вічні) + 5 жил руди.",
            "Ряд В (нове!):\n• Одинарні валуни руди й вічні жили;\n• Печерні кристали (5 тирів × 3 розміри + стінний);\n• Арена кристальних павучків (засідка 1-в-1), зомбі, скелетів і тест масел;\n• Стенд «Відлуння кайла» і тунель;\n• Дикі рослини (WildForage) і 16 декор-блоків.",
            "Швидкі команди:\n/testground tp <зона>\n/testground rebuild — скинути все й наповнити скрині\n/testground spawnmobs — заспавнити кристальних мобів\n/smith та /miner — чат легенд ★★★★\n/farmer crops — каталог культур.",
            "Клавіші перевірки:\n• [P] / дерево перків -> [U] Відкриття, [F1] довідка\n• [H] біля станції -> EMI-гайд\n• [Tab] біля блоку -> HUD ховається за списком гравців\n• Скриня «14 зілль проф.» у Хабі має всі 11 одиночних + 3 Великі Еліксири!");
    }

    private static void farmer(Ground g, int bx) {
        g.wall(bx, Blocks.OAK_PLANKS, DyeColor.YELLOW, "ФЕРМЕР", "рілля й селекція");
        g.professionButtons(bx, Profession.FARMER);
        g.steps(bx,
            "1. Плекана рілля:|звичайний ПКМ|садить насіння|(без Shift!)",
            "2. Shift+ПКМ|насінням/гумусом|→ посів/живлення|3×3 (10+) / 5×5",
            "3. Гарбуз/кавун:|стебла в Jade,|кістк. борошно|→ макс ★★★",
            "4. Темна грядка|(під дахом):|перевір перк|«Теплі грядки»",
            "5. Стіл селекції:|порожньою зміна,|3 насінини →|GUI прогнозу!",
            "6. Щеплення:|закріплений сорт|+ сумісне в|другій руці",
            "7. Мутації (55+):|Азалія (Симбіоз)|або Гумус|(Ощадлива)",
            "8. Серп: ПКМ по|стиглому →|збір + автопосів|з інвентарю",
            "9. Торба й Шафа:|Сумка насіння,|Шафа (54 сл.),|Компостер 32→Гум",
            "10. Скотарство:|корів/овець|годуй, дої,|стрижи → ★–★★★★");
        g.button(bx, 11, 2, new String[] {"▶ Оглянути", "культуру"}, "/farmer crop");
        g.button(bx, 13, 2, new String[] {"▶ Усі культури", "збірки"}, "/farmer crops");

        g.chest(bx, 1, "насіння й саджанці", list(
            item("wheat_seeds", 64), item("carrot", 64), item("potato", 64), item("beetroot_seeds", 64),
            item("melon_seeds", 16), item("pumpkin_seeds", 16), item("sweet_berries", 32),
            item("cocoa_beans", 16), item("nether_wart", 16),
            item("croptopia:tomato_seed", 16), item("croptopia:vanilla_seeds", 16), item("croptopia:hops_seed", 16),
            item("farmersdelight:rice", 16), item("farmersdelight:cabbage_seeds", 16), item("farmersdelight:tomato_seeds", 16),
            item("farmersdelight:onion", 16), item("vinery:red_grape_seeds", 16),
            item("vinery:apple_tree_sapling", 4), item("croptopia:apple_sapling", 4)));
        g.chest(bx, 3, "знаряддя й ранчо", list(
            item("mod_template:humus", 32), item("mod_template:mineral_fertilizer", 32), item("mod_template:alchemical_fertilizer", 32),
            item("mod_template:harvest_sickle", 1), item("mod_template:harvest_satchel", 1), item("mod_template:seed_bag", 1),
            item("bone_meal", 64), item("dirt", 32), item("flowering_azalea", 16),
            item("iron_hoe", 1), item("diamond_hoe", 1), item("shears", 1), item("glass_bottle", 16),
            item("bucket", 2), item("wheat", 64), item("golden_carrot", 16), item("water_bucket", 1),
            item("iron_sword", 1), item("zombie_spawn_egg", 4)));
        // Pre-made cultivars so player can immediately test ALL Selection Table GUI branches + non-genome samples + /cultivar discovery
        g.chest(bx, 5, "селекція (готові)", list(
            item("wheat_seeds", 12), item("carrot", 12), item("beetroot_seeds", 12),
            cultivar("minecraft:carrot", "minecraft:carrot", SeedGenome.FINE, 1, 1),
            cultivar("minecraft:carrot", "minecraft:carrot", SeedGenome.FINE, 1, 2),
            cultivar("minecraft:carrot", "minecraft:carrot", SeedGenome.HARDY, 1, 2),
            cultivar("minecraft:carrot", "minecraft:carrot", SeedGenome.YIELD, 1, 2),
            multiCultivar("minecraft:carrot", List.of("minecraft:carrot", "minecraft:beetroot"),
                SeedGenome.FINE | SeedGenome.HARDY, 2, 2),
            cultivar("minecraft:wheat_seeds", "minecraft:wheat", SeedGenome.FINE, 0, 1),
            item("flowering_azalea", 8), item("mod_template:humus", 16),
            stars("wheat", 16, 1), stars("wheat", 16, 2), stars("wheat", 16, 3), stars("wheat", 16, 4),
            stars("carrot", 16, 4), stars("melon_slice", 8, 4), stars("pumpkin", 4, 4),
            stars("egg", 16, 4), stars("milk_bucket", 1, 4)));

        // Stations along z0+3: Selection Table, Seed Cabinet, Composter
        g.place(g.at(bx, 1, 1, 3), "mod_template:selection_table");
        g.place(g.at(bx, 3, 1, 3), "mod_template:seed_cabinet");
        g.place(g.at(bx, 5, 1, 3), "composter");

        // Field (x=1..7, z=5..7): water channel at z=7 with MUD beneath so farmersdelight:rice plants cleanly!
        for (int dx = 1; dx <= 7; dx++) {
            for (int dz = 5; dz <= 8; dz++) {
                if (dz == 7) {
                    g.set(g.at(bx, dx, -1, dz), Blocks.MUD.defaultBlockState());
                    g.set(g.at(bx, dx, 0, dz), Blocks.WATER.defaultBlockState());
                } else if (dz == 5 && dx <= 4) {
                    g.set(g.at(bx, dx, 0, dz), FarmerContent.TENDED_FARMLAND.defaultBlockState()
                        .setValue(TendedFarmlandBlock.FERTILITY, dx - 1)
                        .setValue(FarmBlock.MOISTURE, 7));
                } else if (dz == 6 && dx <= 4) {
                    g.set(g.at(bx, dx, 0, dz), FarmerContent.TENDED_FARMLAND.defaultBlockState()
                        .setValue(TendedFarmlandBlock.FERTILITY, 3)
                        .setValue(FarmBlock.MOISTURE, 7));
                } else if (dz == 8 && dx >= 4) {
                    // Reserved for sealed dark cellar below
                } else {
                    g.set(g.at(bx, dx, 0, dz), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
                }
            }
        }
        // Pre-planted rice in water channel, ripe wheat, young crops (BoneMealArea / father_of_fields), stems
        g.setBlockId(g.at(bx, 2, 0, 7), "farmersdelight:rice");
        g.set(g.at(bx, 1, 1, 6), Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7));
        g.set(g.at(bx, 2, 1, 6), Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7));
        g.set(g.at(bx, 3, 1, 6), Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 1));
        g.set(g.at(bx, 4, 1, 6), Blocks.CARROTS.defaultBlockState().setValue(BlockStateProperties.AGE_7, 1));
        g.set(g.at(bx, 5, 1, 5), Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 1));
        g.set(g.at(bx, 6, 1, 5), Blocks.CARROTS.defaultBlockState().setValue(BlockStateProperties.AGE_7, 1));
        g.set(g.at(bx, 7, 1, 5), Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 1));
        g.set(g.at(bx, 5, 1, 6), Blocks.MELON_STEM.defaultBlockState().setValue(BlockStateProperties.AGE_7, 5));
        g.set(g.at(bx, 7, 1, 6), Blocks.PUMPKIN_STEM.defaultBlockState().setValue(BlockStateProperties.AGE_7, 5));
        g.set(g.at(bx, 1, 1, 8), Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 1));
        g.set(g.at(bx, 2, 1, 8), Blocks.CARROTS.defaultBlockState().setValue(BlockStateProperties.AGE_7, 1));
        g.set(g.at(bx, 3, 1, 8), Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 1));
        // Sweet berry bushes (stage 2 & 3) + Pod crops (Nether Wart & Cocoa)
        g.set(g.at(bx, 1, 0, 9), Blocks.GRASS_BLOCK.defaultBlockState());
        g.set(g.at(bx, 1, 1, 9), Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 2));
        g.set(g.at(bx, 2, 0, 9), Blocks.GRASS_BLOCK.defaultBlockState());
        g.set(g.at(bx, 2, 1, 9), Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3));
        g.set(g.at(bx, 1, 0, 10), Blocks.SOUL_SAND.defaultBlockState());
        g.set(g.at(bx, 1, 1, 10), Blocks.NETHER_WART.defaultBlockState().setValue(NetherWartBlock.AGE, 3));
        g.set(g.at(bx, 3, 1, 10), Blocks.JUNGLE_LOG.defaultBlockState());
        g.set(g.at(bx, 3, 2, 10), Blocks.JUNGLE_LOG.defaultBlockState());
        g.set(g.at(bx, 3, 1, 11), Blocks.COCOA.defaultBlockState()
            .setValue(CocoaBlock.FACING, Direction.NORTH).setValue(CocoaBlock.AGE, 2));

        // Sealed dark shed (x=4..7, z=8..11) with ZERO lanterns inside so light < 8 during daytime (WarmBedsMixin!)
        for (int dx = 4; dx <= 7; dx++) {
            for (int dz = 8; dz <= 11; dz++) {
                boolean wall = dx == 4 || dx == 7 || dz == 8 || dz == 11;
                boolean doorCol = dx == 5 && dz == 11;
                g.set(g.at(bx, dx, 0, dz), (!wall && dz == 9 ? Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7)
                    : Blocks.SMOOTH_STONE.defaultBlockState()));
                for (int dy = 1; dy <= 3; dy++) {
                    if (wall) {
                        if (doorCol && dy <= 2) {
                            g.set(g.at(bx, dx, dy, dz), Blocks.SPRUCE_DOOR.defaultBlockState()
                                .setValue(DoorBlock.FACING, Direction.NORTH)
                                .setValue(DoorBlock.HALF, dy == 1 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER));
                        } else {
                            g.set(g.at(bx, dx, dy, dz), Blocks.SPRUCE_PLANKS.defaultBlockState());
                        }
                    } else {
                        g.set(g.at(bx, dx, dy, dz), Blocks.AIR.defaultBlockState());
                    }
                }
                g.set(g.at(bx, dx, 4, dz), Blocks.SPRUCE_PLANKS.defaultBlockState());
            }
        }
        g.signDir(g.at(bx, 6, 2, 12), Blocks.DARK_OAK_WALL_SIGN, Direction.SOUTH, DyeColor.YELLOW, true, List.of(
            line("ТЕМНА ГРЯДКА").withStyle(ChatFormatting.GOLD), line("Світло < 8"), line("Тест перку"), line("«Теплі грядки»")));

        // Animal pen (x=9..15, z=3..7): wild + Pedigree.PURE pairs + 2 tamed horses (horse_whisperer!)
        for (int dx = 9; dx <= 15; dx++) {
            for (int dz = 3; dz <= 7; dz++) {
                boolean border = dx == 9 || dx == 15 || dz == 3 || dz == 7;
                if (border) {
                    g.set(g.at(bx, dx, 1, dz), (dx == 12 && dz == 7 ? Blocks.OAK_FENCE_GATE : Blocks.OAK_FENCE).defaultBlockState());
                }
            }
        }
        EntityType<?>[] animals = {EntityType.COW, EntityType.COW, EntityType.SHEEP, EntityType.SHEEP, EntityType.CHICKEN, EntityType.CHICKEN};
        String[] pureNames = {"Племінна корова", null, "Племінна вівця", null, "Племінна курка", null};
        for (int i = 0; i < animals.length; i++) {
            var e = animals[i].spawn(g.level, g.at(bx, 10 + i % 4, 1, 4 + i / 4 * 2), MobSpawnType.COMMAND);
            if (e instanceof Mob mob) {
                mob.setPersistenceRequired();
                if (pureNames[i] != null) {
                    Pedigree.set(mob, Pedigree.PURE);
                    mob.setCustomName(Component.literal(pureNames[i]).withStyle(ChatFormatting.GOLD));
                    mob.setCustomNameVisible(true);
                }
            }
        }
        for (int h = 0; h < 2; h++) {
            Horse horse = EntityType.HORSE.create(g.level);
            if (horse != null) {
                horse.setTamed(true);
                horse.setPersistenceRequired();
                Pedigree.set(horse, Pedigree.PURE);
                horse.moveTo(bx + 13.5 + h, FLOOR + 1, g.z0 + 4.5 + h, 180f, 0f);
                g.level.addFreshEntity(horse);
            }
        }

        // Untilled 5×3 dirt/grass patch (x=8..12, z=9..11) for FarmToolsMixin (deep_tilling 1×3/3×3/5×5)
        for (int dx = 8; dx <= 12; dx++) {
            for (int dz = 9; dz <= 11; dz++) {
                g.set(g.at(bx, dx, 0, dz), Blocks.GRASS_BLOCK.defaultBlockState());
            }
        }

        // Beehive (honey_level=5) + flower + 2 bees (BeeCalmMixin + RanchWork.beginHive)
        g.set(g.at(bx, 13, 0, 11), Blocks.GRASS_BLOCK.defaultBlockState());
        g.set(g.at(bx, 13, 1, 11), Blocks.POPPY.defaultBlockState());
        g.set(g.at(bx, 13, 1, 10), Blocks.BEEHIVE.defaultBlockState()
            .setValue(BeehiveBlock.FACING, Direction.SOUTH).setValue(BeehiveBlock.HONEY_LEVEL, 5));
        for (int b = 0; b < 2; b++) {
            var bee = EntityType.BEE.spawn(g.level, g.at(bx, 13, 2, 10 + b), MobSpawnType.COMMAND);
            if (bee instanceof Mob mob) {
                mob.setPersistenceRequired();
            }
        }

        // Mini Orchard fruit tree (Kind.ORCHARD: PickHarvest + alchemical_fertilizer branch upgrade)
        g.set(g.at(bx, 14, 1, 9), Blocks.OAK_LOG.defaultBlockState());
        g.setBlockWithProps(g.at(bx, 14, 2, 9), "vinery:apple_leaves", "has_apples=true", "age=3", "persistent=true");
        g.setBlockWithProps(g.at(bx, 14, 2, 10), "vinery:dark_cherry_leaves", "has_cherries=true", "age=3", "persistent=true");

        // Farmer Villager stall (VillagerFairTradeMixin — locked Farmer profession with crop trades)
        g.set(g.at(bx, 15, 1, 9), Blocks.OAK_FENCE.defaultBlockState());
        g.set(g.at(bx, 14, 1, 10), Blocks.OAK_FENCE.defaultBlockState());
        g.set(g.at(bx, 15, 1, 11), Blocks.OAK_SLAB.defaultBlockState());
        g.set(g.at(bx, 16, 1, 10), Blocks.OAK_FENCE.defaultBlockState());
        Villager farmerNpc = EntityType.VILLAGER.create(g.level);
        if (farmerNpc != null) {
            farmerNpc.setVillagerData(farmerNpc.getVillagerData().setProfession(VillagerProfession.FARMER).setLevel(2));
            farmerNpc.setVillagerXp(10);
            farmerNpc.setPersistenceRequired();
            farmerNpc.setCustomName(Component.literal("Фермер (Ярмарк. торг)").withStyle(ChatFormatting.YELLOW));
            farmerNpc.setCustomNameVisible(true);
            farmerNpc.moveTo(bx + 15.5, FLOOR + 1, g.z0 + 10.5, 0f, 0f);
            g.level.addFreshEntity(farmerNpc);
        }

        g.book(bx, 7, "Фермер: повна перевірка",
            "ФЕРМЕР — УСІ МЕХАНІКИ\n\n1. Плекана рілля (0/3..3/3): звичайний ПКМ садить без Shift; Shift+ПКМ (10+/35+) сіє/живить 3×3 / 5×5.\n2. Наведи на стебла кавуна/гарбуза — повна картка в Jade.\n3. Рис FD росте в каналі з мулом; поруч молоді сходи (борошно по площі), ягоди (2/3 і 3/3), какао й пекельний наріст.",
            "4. Темна хатинка (світло 0 удень): тест «Теплих грядок».\n5. Стіл селекції: порожня рука → вибір риси; 3 насінини → GUI прогнозу!\n   У 3-й скрині є готові сорти (щеплення, підвищення, мутації, майже стабільний сорт для /cultivar list + зразки кавуна/гарбуза).",
            "6. Грядка трави 5×3 (справа): тест «Глибокої оранки» мотикою.\n7. Вулик (мед 5/5 + бджоли): тест «Пасічника» без агресії (ножиці/пляшка).\n8. Фруктове дерево (яблука/вишні): збір + Shift+ПКМ Алхім. добривом по кроні.\n9. Фермер-торговець: тест «Ярмаркового торгу».",
            "10. Загін: племінні (Pedigree.PURE) vs дикі корови/вівці/курки + 2 приручених коні («Шепіт коней» + морква) + меч/яйце зомбі («Різник» і «Вівчар»).");
    }

    private static void cook(Ground g, int bx) {
        g.wall(bx, Blocks.BRICKS, DyeColor.ORANGE, "КУХАР", "станції й бафи");
        g.professionButtons(bx, Profession.COOK);
        g.steps(bx,
            "1. Стань|кухарем 100,|натисни «Усі|перки»",
            "2. Верстак:|1-й ★★★★ хліб=|«Шедевр шефа»;|2-й→Печать!",
            "3. Закрий меню:|4 руни по|порядку, потім|8 іскор у рамку",
            "4. Піч, багаття,|коптильня,|Автоверстак:|зірки й замки",
            "5. Казан FD,|сковорідка,|дошка нарізки:|стій поруч!",
            "6. Чайник HB|(на плиті!),|бочка B&C:|чай, пиво, сир",
            "7. Дод. станції:|сушарка ES,|килимок, 2 форми,|прес і бочка Vin.",
            "8. Бенкети:|постав ★ чи ★★★★|блок, ріж/їж →|перк «Бенкет»",
            "9. Синергія 3|страв (4-та скр.):|з'їж сет Паладина|чи Воїна!",
            "10. Натисни [U]|у дереві перків:|базова їжа L0,|зілля прибрано!");
        g.button(bx, 11, 2, new String[] {"▶ Зголодніти", "(тест їжі)"},
            "/effect give @s minecraft:hunger 5 25");

        String cookName = g.player.getGameProfile().getName();
        g.chest(bx, 1, "продукти ★★★★", list(
            stars("wheat", 64, 4), stars("carrot", 32, 4), stars("potato", 32, 4),
            stars("beef", 16, 4), stars("porkchop", 16, 4), stars("chicken", 16, 4),
            stars("egg", 16, 4), stars("milk_bucket", 1, 4), stars("sugar_cane", 16, 4),
            stars("cocoa_beans", 16, 4), stars("brown_mushroom", 16, 4), stars("red_mushroom", 16, 4),
            stars("apple", 16, 4), stars("sweet_berries", 16, 4), stars("pumpkin", 4, 4), stars("melon_slice", 16, 4),
            stars("farmersdelight:tomato", 16, 4), stars("farmersdelight:onion", 16, 4), stars("farmersdelight:cabbage", 16, 4),
            stars("farmersdelight:rice", 16, 4), stars("vinery:red_grape", 16, 4),
            stars("kelp", 16, 4), stars("rotten_flesh", 16, 4),
            stars("wheat_seeds", 16, 4), stars("pumpkin_seeds", 16, 4)));
        g.chest(bx, 3, "★–★★★★, чай, сир", list(
            stars("beef", 16, 1), stars("chicken", 16, 1),
            stars("wheat", 64, 2), stars("carrot", 32, 2), stars("potato", 32, 3), stars("beef", 16, 2),
            item("wheat", 64), item("carrot", 32), item("beef", 16), item("egg", 16),
            item("bread", 8), stars("bread", 8, 1), stars("bread", 8, 4),
            item("cooked_beef", 8), stars("cooked_beef", 8, 4),
            stars("brewinandchewin:unripe_flaxen_cheese_wheel", 2, 4),
            stars("herbalbrews:dried_green_tea", 16, 4), stars("herbalbrews:hibiscus", 16, 4),
            stars("herbalbrews:rooibos_leaf", 16, 4), stars("vinery:red_grapejuice", 8, 4)));
        g.chest(bx, 5, "посуд і станції", list(
            item("bowl", 32), item("glass_bottle", 32), item("bucket", 2), item("water_bucket", 2),
            item("farmersdelight:iron_knife", 1), item("coal", 64), item("charcoal", 32), item("blaze_powder", 16),
            item("sugar", 32), item("honey_bottle", 8), item("honeycomb", 8), item("florafare:food_journal", 1),
            stars("frightsdelight:soul_berry_syrup_bottle", 4, 4), item("frightsdelight:bone_shard", 16),
            item("ubesdelight:rolling_pin_iron", 1), item("vinery:wine_bottle", 16), item("brewinandchewin:tankard", 16),
            profPotion(ProfessionEffects.CHEFS_PALATE_POTION, PotionGrade.PERFECT),
            profPotion(ProfessionEffects.GRAND_ARTISAN_ELIXIR, PotionGrade.PERFECT)));
        g.chest(bx, 7, "бенкети й синерг.", list(
            stars("farmersdelight:roast_chicken_block", 2, 4),
            stars("farmersdelight:apple_pie", 2, 4),
            stars("farmersdelight:apple_pie", 2, 1),
            stars("brewinandchewin:pizza", 2, 4),
            stars("brewinandchewin:flaxen_cheese_wheel", 2, 4),
            // Real 3-dish Paladin synergy set (main + side + finish), stamped with mod_template_cook
            cookedBy(stars("farmersdelight:roasted_mutton_chops", 4, 4), cookName),
            cookedBy(stars("bread", 4, 4), cookName),
            cookedBy(stars("farmersdelight:apple_pie_slice", 4, 4), cookName),
            // Real 3-dish Warrior synergy set (main + side + finish), stamped with mod_template_cook
            cookedBy(stars("cooked_beef", 4, 4), cookName),
            cookedBy(stars("farmersdelight:beef_patty", 4, 4), cookName),
            cookedBy(stars("brewinandchewin:beer", 4, 4), cookName)));

        // Row 1 of stations (z0 + 4): vanilla + Auto-Crafter + Farmer's Delight + HerbalBrews (on stove!) + Brewin' & Chewin'
        g.place(g.at(bx, 1, 1, 4), "crafting_table");
        g.place(g.at(bx, 2, 1, 4), "crafter");
        g.set(g.at(bx, 2, 2, 4), Blocks.STONE_BUTTON.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE,
            net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        g.place(g.at(bx, 3, 1, 4), "furnace");
        g.place(g.at(bx, 5, 1, 4), "smoker");
        g.place(g.at(bx, 7, 1, 4), "campfire");
        if (!g.place(g.at(bx, 9, 1, 4), "farmersdelight:stove")) {
            g.place(g.at(bx, 9, 1, 4), "campfire");
        }
        g.place(g.at(bx, 9, 2, 4), "farmersdelight:cooking_pot");
        g.place(g.at(bx, 11, 1, 4), "farmersdelight:cutting_board");
        if (!g.place(g.at(bx, 13, 1, 4), "herbalbrews:stove")) {
            g.place(g.at(bx, 13, 1, 4), "farmersdelight:stove");
        }
        g.place(g.at(bx, 13, 2, 4), "herbalbrews:tea_kettle");
        g.place(g.at(bx, 15, 1, 4), "brewinandchewin:keg");

        // Row 2 of stations (z0 + 7): Eternal Starlight Drying Rack + Skillet + ExtraStations (Ubes, Frights x2, Vinery x3)
        g.place(g.at(bx, 1, 1, 7), "campfire");
        g.place(g.at(bx, 1, 2, 7), "eternal_starlight:drying_rack");
        g.place(g.at(bx, 3, 1, 7), "campfire");
        g.place(g.at(bx, 3, 2, 7), "farmersdelight:skillet");
        g.place(g.at(bx, 6, 1, 7), "ubesdelight:baking_mat_bamboo");
        g.place(g.at(bx, 8, 1, 7), "frightsdelight:lollipop_mold");
        g.place(g.at(bx, 10, 1, 7), "frightsdelight:ring_candy_mold");
        g.place(g.at(bx, 12, 1, 7), "vinery:fermentation_barrel");
        g.place(g.at(bx, 14, 1, 7), "vinery:apple_press");
        g.place(g.at(bx, 15, 1, 7), "vinery:grapevine_pot");

        g.book(bx, 8, "Кухар: повна перевірка",
            "КУХАР — УСІ МЕХАНІКИ\n\n1. Стань кухарем 100 + «Усі перки».\n2. Хліб із 3 пшениці ★★★★ у верстаку: 1-й крафт за день дає миттєвий «Шедевр шефа» (★★★★), 2-й відкриває «Печать легенди» (4 руни + 8 іскор).",
            "3. Усі станції працюють із повним набором інгредієнтів:\n• Верстак + Автоверстак (перевірка блокування) / Піч / Коптильня / Багаття\n• Казан FD / Сковорідка FD / Дошка FD\n• Чайник HerbalBrews (на плиті! + чай і blaze_powder) / Бочка B&C (кружки, насіння, сир)\n• 2-й ряд: Сушарка Eternal Starlight (ламінарія/гниль), Килимок Ubes, 2 форми Frights (сироп ★★★★ + bone_shard), Бочка + Прес + Чан Vinery (пляшки вина й сік).",
            "4. Бенкети й перки ★→★★: ★ м'ясо в коптильні/багатті («Ідеальна прожарка» / «Похідний вогонь») і ★ пиріг на столі («Бенкет»).\n5. Синергії 3 страв (4-та скриня, вже з підписом кухаря): натисни «Зголодніти» і з'їж сет Паладина (баранина + хліб + шматок пирога) або Воїна (стейк + котлета + пиво) → +25% сили й тривалості!",
            "6. Перевір «Відкриття» ([U] у дереві Кухаря): немає зілль і loot_n_explore, базова їжа L0.");
    }

    private static void alchemist(Ground g, int bx) {
        g.wall(bx, Blocks.PURPUR_BLOCK, DyeColor.PURPLE, "АЛХІМІК", "зілля й масла");
        g.professionButtons(bx, Profession.ALCHEMIST);
        g.steps(bx,
            "1. Тисни|«Усі перки»|(куб, коло й|масла)",
            "2. Ступка: ПКМ|травами, потім|порожньою →|«Розтирання»",
            "3. Стіл: апгрейди|в 1-й скр., варка|+ ПКМ без Shift|→ «Помішування»",
            "4. Куб: 2 однак.|★★★+ зілля (4 скр.)|або 3 різні →|Еліксир Вічності",
            "5. Коло: 4 порош.|(обмін), 16 гриб.|→ есенції, скриня|→ розчин, XP<100",
            "6. Камінь|Філософа:|Зірка Незеру в|Коло або в 4 скр.",
            "7. Масла (5):|масло + меч ПКМ;|перевір у Арені|(живий + нежить!)",
            "8. Хілки I–VI:|V→концентрат,|VI→відмова;|кнопка -10HP!",
            "9. Сплеш-зілля:|тест «Розпилювач»,|«Імунітет» і|«Стійке тіло»",
            "10. Стійка варки:|котел води поруч,|незграбні зілля|й подих дракона");
        g.button(bx, 9, 2, new String[] {"▶ Рівень 90", "+500 XP (Коло)"},
            "/profession setlevel @s alchemist 90", "/xp add @s 500");
        g.button(bx, 11, 2, new String[] {"▶ Поранення", "10 HP (хілки)"}, "/damage @s 10");
        g.button(bx, 13, 2, new String[] {"▶ До арени", "(тест масел)"}, "/testground tp combat");

        g.chest(bx, 1, "трави, есенції, апгр.", list(
            // Legal Tier I STANDARD + Tier II-IV CHOICE/PRISTINE for Mortar YIELD scaling
            herb("mod_template:browncap_mushroom", 32, HerbQuality.STANDARD),
            herb("mod_template:sylvan_moss_clump", 32, HerbQuality.STANDARD),
            herb("mod_template:meadow_lily_blossom", 32, HerbQuality.STANDARD),
            herb("mod_template:river_cattail_head", 32, HerbQuality.STANDARD),
            herb("mod_template:raw_oak_sap_drop", 32, HerbQuality.STANDARD),
            herb("mod_template:jade_reed_stalk", 32, HerbQuality.STANDARD),
            herb("mod_template:scarletcap_mushroom", 16, HerbQuality.CHOICE),
            herb("mod_template:ambermorel_mushroom", 16, HerbQuality.PRISTINE),
            herb("mod_template:gloomshroom_mushroom", 16, HerbQuality.PRISTINE),
            herb("mod_template:amber_moss_clump", 16, HerbQuality.CHOICE),
            herb("mod_template:emerald_moss_clump", 16, HerbQuality.PRISTINE),
            item("mod_template:forest_spores", 8), item("mod_template:scarlet_spores", 8),
            item("mod_template:golden_mycelium", 8), item("mod_template:abyssal_spores", 8),
            item("potions_ld:vitality_herb_1", 16), item("potions_ld:vitality_herb_2", 16),
            item("potions_ld:vitality_herb_3", 16), item("potions_ld:vitality_herb_4", 16), item("potions_ld:vitality_herb_5", 8),
            item("potions_ld:speed_upgrade", 1), item("potions_ld:efficiency_upgrade", 1), item("potions_ld:fortune_upgrade", 1)));
        g.chest(bx, 3, "порошки й реагенти", list(
            herb("mod_template:mushroom_powder", 16, HerbQuality.STANDARD), herb("mod_template:mushroom_powder", 32, HerbQuality.PRISTINE),
            herb("mod_template:reed_powder", 16, HerbQuality.CHOICE), herb("mod_template:lily_powder", 16, HerbQuality.CHOICE),
            herb("mod_template:resin_powder", 16, HerbQuality.CHOICE), herb("mod_template:moss_powder", 16, HerbQuality.CHOICE),
            herb("mod_template:bamboo_powder", 16, HerbQuality.CHOICE),
            item("dandelion", 16), item("poppy", 16), item("short_grass", 24),
            item("lapis_lazuli", 24), item("gold_nugget", 24), item("fermented_spider_eye", 8), item("packed_ice", 16),
            item("crimson_fungus", 8), item("ender_eye", 8), item("golden_apple", 8), item("chorus_fruit", 8),
            item("enchanted_golden_apple", 2), item("poisonous_potato", 8), item("echo_shard", 8),
            item("glow_berries", 16), item("raw_gold", 16), item("iron_ingot", 16), item("coal", 16)));
        g.chest(bx, 5, "варка, LNE, стійка", list(
            item("nether_wart", 64), item("glass_bottle", 64), item("redstone", 32), item("glowstone_dust", 32),
            item("spider_eye", 16), item("slime_ball", 16), item("blaze_powder", 16), item("gunpowder", 16),
            item("dragon_breath", 8),
            PotionContents.createItemStack(Items.POTION, Potions.WATER),
            PotionContents.createItemStack(Items.POTION, Potions.AWKWARD),
            PotionContents.createItemStack(Items.POTION, Potions.AWKWARD),
            item("apple", 32), item("sugar", 32), item("sweet_berries", 32), item("cocoa_beans", 16),
            item("honey_bottle", 8), item("amethyst_shard", 16), item("glistering_melon_slice", 8),
            item("golden_carrot", 8), item("magma_cream", 8), item("rabbit_foot", 4), item("pufferfish", 4),
            item("blaze_rod", 8), item("ghast_tear", 8), item("phantom_membrane", 8)));
        g.chest(bx, 7, "масла, куб, коло", list(
            oil("mod_template:poison_oil", 4, PotionGrade.PERFECT),
            oil("mod_template:fire_oil", 4, PotionGrade.PERFECT),
            oil("mod_template:frost_oil", 4, PotionGrade.PERFECT),
            oil("mod_template:weakness_oil", 4, PotionGrade.PERFECT),
            oil("mod_template:blessed_oil", 4, PotionGrade.PERFECT),
            item("iron_sword", 1), item("diamond_sword", 1), item("mod_template:philosophers_stone", 1),
            // Alembic-ready CLEAR (★★★) potions: pairs + 3rd distinct effect (Elixir of Eternity) + Healing V vs VI!
            oil("potions_ld:healing_potion_1", 4, PotionGrade.CLEAR),
            oil("potions_ld:healing_potion_5", 4, PotionGrade.CLEAR),
            oil("potions_ld:healing_potion_6", 4, PotionGrade.CLEAR),
            gradedPotion(Items.POTION, Potions.SWIFTNESS, PotionGrade.CLEAR),
            gradedPotion(Items.POTION, Potions.SWIFTNESS, PotionGrade.CLEAR),
            gradedPotion(Items.POTION, Potions.STRENGTH, PotionGrade.CLEAR),
            gradedPotion(Items.POTION, Potions.STRENGTH, PotionGrade.CLEAR),
            gradedPotion(Items.POTION, Potions.NIGHT_VISION, PotionGrade.CLEAR),
            // Harmful splash potions for sprayer / immunity / hardy_body
            gradedPotion(Items.SPLASH_POTION, Potions.POISON, PotionGrade.PERFECT),
            gradedPotion(Items.SPLASH_POTION, Potions.SLOWNESS, PotionGrade.PERFECT),
            // Transmutation Circle inputs: solvent (chest), magnum_opus (nether_star), equivalent_exchange (XP)
            item("chest", 8), item("nether_star", 1), item("experience_bottle", 32),
            profPotion(ProfessionEffects.ALCHEMISTS_CLARITY_POTION, PotionGrade.PERFECT),
            profPotion(ProfessionEffects.CRAFTSMEN_INSIGHT_POTION, PotionGrade.PERFECT),
            profPotion(ProfessionEffects.GRAND_ARTISAN_ELIXIR, PotionGrade.PERFECT)));

        g.place(g.at(bx, 1, 1, 4), "potions_ld:alchemy_table");
        g.place(g.at(bx, 5, 1, 4), "mod_template:mortar");
        g.place(g.at(bx, 7, 1, 4), "mod_template:alembic");
        g.place(g.at(bx, 10, 1, 5), "mod_template:transmutation_circle");
        g.place(g.at(bx, 13, 1, 4), "brewing_stand");
        g.set(g.at(bx, 13, 1, 6), Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        g.place(g.at(bx, 15, 1, 4), "mod_template:drying_rack");

        g.book(bx, 8, "Алхімік: повна перевірка",
            "АЛХІМІК — УСІ МЕХАНІКИ\n\n1. Ступка: ПКМ травами I–IV тирів → «Розтирання» (вихід 0.5–3 порошки).\n2. Алхім. стіл: постав 3 апгрейди (швидкість/ефективність/удача з 1-ї скр.); усі інгредієнти для Хілок I–VI, 5 Масел, 14 зілль професій і напоїв LNE лежать у скринях 1–3.",
            "3. Перегінний куб (4-та скр. вже має ★★★ CLEAR зілля!):\n• 2 однакові (Швидкість/Сила/Хілка I або V) → концентрат (Хілка V → 75%, Хілка VI → відмова!);\n• 3 різні (Швидкість + Сила + Нічний зір) → Еліксир Вічності.",
            "4. Коло трансмутації (НЕ для руди!):\n• 4 порошки + цільовий порошок у другій руці → Обмін порошків;\n• 16 грибного PRISTINE порошку + Золотий міцелій/Спори безодні в другій руці → Есенція;\n• Скриня в коло → Розчинник; Зірка Незеру → Філософський Камінь;\n• Кнопка «Рівень 90 +500 XP» → Shift+ПКМ по порожньому колу → Рівноцінний обмін (XP → проф-досвід!).",
            "5. 5 Масел + Арена (нежить + жива ціль під Отруту!) + сплеш-зілля Отрути/Сповільнення («Розпилювач», «Імунітет», «Стійке тіло»).");
    }

    private static void smith(Ground g, int bx) {
        g.wall(bx, Blocks.DEEPSLATE_BRICKS, DyeColor.RED, "КОВАЛЬ", "кування й ремонт");
        g.professionButtons(bx, Profession.BLACKSMITH);
        g.steps(bx,
            "1. Горн: вугілля|ВНИЗ (до 32),|вогонь УВЕРХ|і кресалом",
            "2. Бочка вже|3/3; грій злитки|й кліщами на|ковадло",
            "3. 3 удари|молотом →|зварка|заготовки",
            "4. Молот:|Легкий або|Важка кувалда|(дивись гід)",
            "5. Міхи справа,|4 типи полум'я,|перегрів псує|заготовку!",
            "6. Кування:|затисни ЛКМ,|відпусти в центр;|ромб = ПКМ",
            "7. Доковка:|3–7 проходів по|плямах; бочка|≥450°C (1 занур.)",
            "8. Завершення:|Точило (2×) +|Ковальська|олива (ПКМ)",
            "9. Злитки ★★★★|→ складніше й|«Печатка|Легенди»",
            "10. Набори|ремонту I/II/III|→ 30%/50%/70%|по побитій речі",
            "11. Shift+ПКМ|злитком по|підлозі → 3D|стопка злитків",
            "12. Огран. камінь|+ річ з гніздом|на ковадлі →|Інкрустація!");
        g.button(bx, 11, 2, new String[] {"▶ Чат легенд", "Коваль (/smith)"}, "/smith");
        g.button(bx, 13, 2, new String[] {"▶ До арени", "(тест бою)"}, "/testground tp combat");

        g.chest(bx, 1, "інструм. й вогонь", list(
            item("mod_template:forge_hammer", 1), item("mod_template:heavy_forge_hammer", 1),
            item("mod_template:forge_tongs", 1), item("mod_template:forge_oil", 32),
            item("flint_and_steel", 1), item("coal", 64), item("coal", 64), item("charcoal", 64),
            item("water_bucket", 1), item("water_bucket", 1),
            item("soul_sand", 16), item("amethyst_block", 16), item("magma_block", 16),
            item("crying_obsidian", 16), item("dragon_breath", 8),
            item("mod_template:field_repair_kit_1", 4), item("mod_template:field_repair_kit_2", 4),
            item("mod_template:field_repair_kit_3", 4)));
        g.chest(bx, 3, "метал ★–★★★★", list(
            item("iron_ingot", 64), stars("iron_ingot", 16, 4), stars("iron_ingot", 16, 3),
            stars("iron_ingot", 16, 2), stars("iron_ingot", 16, 1),
            item("gold_ingot", 32), item("diamond", 32), item("netherite_ingot", 16),
            ore("mod_template:sunbrass_ingot", 16, OreQuality.PURE), stars("mod_template:sunbrass_ingot", 16, 3),
            ore("mod_template:glacite_ingot", 16, OreQuality.SELECT), stars("mod_template:glacite_ingot", 16, 4),
            ore("mod_template:verdantite_ingot", 16, OreQuality.PURE), stars("mod_template:astralite_ingot", 16, 4),
            ore("mod_template:draconite_ingot", 16, OreQuality.PURE), stars("mod_template:draconite_ingot", 16, 4)));
        g.chest(bx, 5, "деталі рецептів", list(
            item("stick", 64), item("leather", 32), item("string", 32), item("amethyst_shard", 32),
            item("oak_planks", 64), item("feather", 16), item("flint", 16), item("blaze_rod", 16),
            item("blaze_powder", 16), item("magma_cream", 16), item("prismarine_crystals", 16),
            item("obsidian", 16), item("chain", 16), item("emerald", 16), item("tripwire_hook", 8),
            item("netherite_upgrade_smithing_template", 4)));
        g.chest(bx, 7, "ремонт, інкруст., бій", list(
            damaged("iron_sword", 0.85f), damaged("diamond_sword", 0.85f), damaged("diamond_chestplate", 0.85f),
            // Socketed gear + real GemComponents.CUT gems (both mod_template & jewelry!) for immediate Forge Anvil inlay
            socketedPiece(g.level, "diamond_sword", 4, false, 1),
            socketedPiece(g.level, "iron_chestplate", 3, false, 1),
            cutGem(g.level, "sunbrass_vigor", 3, false, 2),
            cutGem(g.level, "glacite_bulwark", 2, false, 2),
            cutGem(g.level, "bold_ruby", 3, false, 2),
            // Pre-marked forged combat gear (keen_edge, blood_on_steel, poison_groove, unbreakable at 2 HP, fireproof, spikes)
            smithMarked("diamond_sword", 4, "weapon", 1, 0, "masters_mark", "keen_edge", "blood_on_steel", "poison_groove"),
            smithMarked("diamond_chestplate", 4, "armor", 1, 2, "masters_mark", "unbreakable", "heavy_plate", "scale_armor", "spikes", "fireproof"),
            item("shield", 1), stars("crossbow", 1, 4), stars("bow", 1, 4), item("arrow", 64),
            item("arsenal:unique_sickle_2", 1), item("arsenal:unique_claymore_1", 1), item("rogues:iron_dagger", 1),
            profPotion(ProfessionEffects.SMITHS_PRECISION_POTION, PotionGrade.PERFECT),
            profPotion(ProfessionEffects.THERMAL_HOLD_POTION, PotionGrade.PERFECT),
            profPotion(ProfessionEffects.SCORCH_WARD_POTION, PotionGrade.PERFECT),
            profPotion(ProfessionEffects.GRAND_BLACKSMITH_ELIXIR, PotionGrade.PERFECT)));

        g.place(g.at(bx, 1, 1, 5), "mod_template:forge_hearth");
        g.place(g.at(bx, 7, 1, 4), "mod_template:forge_anvil");
        BlockPos barrelPos = g.at(bx, 11, 1, 4);
        g.place(barrelPos, "mod_template:quench_barrel");
        if (g.level.getBlockState(barrelPos).is(ModBlocks.QUENCH_BARREL)) {
            g.set(barrelPos, g.level.getBlockState(barrelPos).setValue(QuenchBarrelBlock.WATER_LEVEL, 3));
        }
        g.place(g.at(bx, 13, 1, 4), "mod_template:forge_tool_rack");
        g.place(g.at(bx, 15, 1, 4), "grindstone");
        g.place(g.at(bx, 15, 1, 6), "smithing_table");
        g.set(g.at(bx, 13, 0, 7), Blocks.MAGMA_BLOCK.defaultBlockState());

        // Pre-placed 3D floor ingot pile demo beside the anvil (z0+7)
        BlockPos pilePos = g.at(bx, 8, 1, 7);
        g.set(pilePos, ModBlocks.INGOT_PILE.defaultBlockState()
            .setValue(IngotPileBlock.FACING, Direction.SOUTH)
            .setValue(IngotPileBlock.LAYERS, 1));
        if (g.level.getBlockEntity(pilePos) instanceof IngotPileBlockEntity pile) {
            long now = g.level.getGameTime();
            for (RpgOreTier t : RpgOreTier.values()) {
                ItemStack ing = new ItemStack(ModItems.ingotFor(t));
                OreQuality.write(ing, OreQuality.PURE);
                pile.addIngot(ing, ForgeMetalLogic.AMBIENT_TEMP_C, now);
            }
            pile.addIngot(new ItemStack(Items.IRON_INGOT), ForgeMetalLogic.AMBIENT_TEMP_C, now);
        }

        g.book(bx, 8, "Коваль: повна перевірка",
            "КОВАЛЬ — УСІ МЕХАНІКИ\n\n1. Горн: вугілля ВНИЗ, полум'я (пісок душ/аметист/магма/плак. обсидіан) УВЕРХ, кресалом. Бочка вже 3/3.\n2. Розігрій метал, кліщами на ковадло + холодні деталі → 3 удари → заготовка.",
            "3. Обери молот (Легкий або Важка кувалда). Клавіша гіда (типово H) покаже точний рецепт в EMI.\n4. Кування + переворот (ромб ПКМ) + доковка (3–7 проходів) + бочка (1 занурення між циклами й фінал) + Точило + Олива.",
            "5. У 4-й скрині:\n• побиті речі (85%) під польові набори ремонту I/II/III і переплавку (Shift+ПКМ по Точилу);\n• речі з гніздом + справжні огранені камені (латунь, гляцит, рубін) для інкрустації ПКМ по ковадлу;\n• виковані з клеймом меч, майже зламана броня (2 міцн. → тест «Незламна» й «Вогнетривка» на блоці магми справа!), щит, лук/арбалет ★★★★ + стріли.",
            "6. Стіл коваля (справа) + шаблон Незериту: перевірка збереження рівня й майстра при апгрейді.\n7. Стопка злитків перед ковадлом (Shift+ПКМ по підлозі) і 4 зілля Коваля.");
    }

    private static void jeweler(Ground g, int bx) {
        g.wall(bx, Blocks.QUARTZ_BRICKS, DyeColor.PINK, "ЮВЕЛІР", "камені й посохи");
        g.professionButtons(bx, Profession.JEWELER);
        g.steps(bx,
            "1. Огранка: ПКМ|сирим каменем|по столу →|«Огранювання»",
            "2. Оправа:|Shift+ПКМ золот.|злитком →|гніздо (socket)",
            "3. Вставка гнізда:|гніздо в руці,|річ в іншій,|ПКМ по столу",
            "4. Вставка каменя:|ванільне КОВАДЛО|(справа) + камінь|з 2-ї скрині!",
            "5. Перезакріпка:|Shift+ПКМ по|столу річчю з|каменями",
            "6. Переогранка:|Shift+ПКМ по|столу ограненим|каменем",
            "7. Порожня рука|по столу →|посохи, кільця,|намиста, корони",
            "8. 3 апгрейди:|Лупа, Ваги,|Лещата — ПКМ|по столу зліва",
            "9. Набір Jewelry|справа: ПКМ →|перенаправляє|на наш стіл",
            "10. Легенд. камені|(2 стати!), 2-ге|гніздо (★★★/★★★★)|і «Гарнітур»");

        g.chest(bx, 1, "сирі камені (★–★★★★)", list(
            ore("mod_template:sunbrass_core", 4, OreQuality.SELECT), ore("mod_template:sunbrass_core", 4, OreQuality.PURE),
            ore("mod_template:glacite_heart", 4, OreQuality.SELECT), ore("mod_template:verdantite_gem", 4, OreQuality.SELECT),
            ore("mod_template:astralite_singularity", 4, OreQuality.PURE), ore("mod_template:draconite_ruby", 4, OreQuality.PURE),
            item("jewelry:ruby", 16), item("jewelry:jade", 16), item("jewelry:sapphire", 16), item("jewelry:topaz", 16),
            item("jewelry:citrine", 16), item("jewelry:tanzanite", 16),
            ore("jewelry:ruby", 8, OreQuality.PURE), ore("jewelry:jade", 8, OreQuality.PURE),
            ore("jewelry:sapphire", 8, OreQuality.PURE), ore("jewelry:topaz", 8, OreQuality.PURE),
            ore("jewelry:citrine", 8, OreQuality.PURE), ore("jewelry:tanzanite", 8, OreQuality.PURE),
            item("additional_rpg_jewelry:aquamarine", 8), item("additional_rpg_jewelry:malachite", 8),
            item("experience_bottle", 32)));
        List<ItemStack> cut = list();
        // Real cut gems carrying GemComponents.CUT (works with all 46 #mod_template:cut_gems recipes, anvil & gem_resonance!)
        for (String cid : List.of(
            "sunbrass_vigor", "glacite_bulwark", "verdantite_bloom", "astralite_insight", "draconite_bloodthirst",
            "bold_ruby", "precise_jade", "solid_sapphire", "runed_topaz", "radiant_citrine", "glacial_tanzanite")) {
            cut.add(cutGem(g.level, cid, 3, false, 4));
        }
        // Legendary cut gems (2 stats!) for JewelryLegendaryMixin & JewelryStarsMixin
        cut.add(cutGem(g.level, "bold_ruby", 3, true, 2));
        cut.add(cutGem(g.level, "draconite_bloodthirst", 3, true, 2));
        cut.add(item("mod_template:gem_socket", 8));
        cut.add(profPotion(ProfessionEffects.JEWELERS_EYE_POTION, PotionGrade.PERFECT));
        cut.add(profPotion(ProfessionEffects.GRAND_ARTISAN_ELIXIR, PotionGrade.PERFECT));
        g.chest(bx, 3, "огранені + Легенд.", cut);
        g.chest(bx, 5, "прикраси, гнізда, апгр.", list(
            item("gold_nugget", 64), item("gold_ingot", 64), item("jewelry:gold_ring", 2),
            item("jewelry:iron_ring", 2), item("jewelry:copper_ring", 2), item("jewelry:emerald_necklace", 1),
            item("jewelry:diamond_necklace", 1), item("iron_chestplate", 1), item("diamond_helmet", 1),
            item("iron_sword", 1), item("wizards:wizard_robe_chest", 1),
            // ★★★/★★★★ pieces ready for 2nd socket (recharge) + pre-socketed pieces (resetting, GemLedger, Legendary 2nd stat)
            jewelCrafted(item("jewelry:gold_ring", 1), 3),
            stars("diamond_helmet", 1, 4),
            socketedPiece(g.level, "jewelry:gold_ring", 4, true, 2, "bold_ruby", "!draconite_bloodthirst"),
            socketedPiece(g.level, "diamond_chestplate", 4, false, 2, "solid_sapphire", "!bold_ruby"),
            item("mod_template:jeweler_magnifier_upgrade", 1), item("mod_template:jeweler_scale_upgrade", 1),
            item("mod_template:jeweler_vise_upgrade", 1),
            // Missing T1/T4/T5 jewelry, crown & Netherite staff/wand ingredients
            item("chain", 32), item("netherite_upgrade_smithing_template", 8), item("quartz", 16),
            item("pointed_dripstone", 16), item("bone", 16), item("aquamirae:abyssal_amethyst", 8),
            item("totem_of_undying", 2), item("friendsandfoes:wildfire_crown_fragment", 10)));
        g.chest(bx, 7, "для посохів", list(
            item("gold_ingot", 64), item("stick", 64), item("amethyst_shard", 64), item("string", 32),
            item("diamond", 32), item("netherite_ingot", 16), item("iron_ingot", 32), item("copper_ingot", 16),
            item("ender_pearl", 16), item("prismarine_crystals", 8), item("phantom_membrane", 8),
            item("snowball", 16), item("wind_charge", 8), item("obsidian", 8), item("nether_star", 2),
            item("mod_template:sunbrass_ingot", 16), item("mod_template:glacite_ingot", 16), item("mod_template:verdantite_ingot", 16),
            item("mod_template:astralite_ingot", 16), item("mod_template:draconite_ingot", 8), item("birch_planks", 16),
            item("elemental_wizards_rpg:elemental_essence", 8), item("clay_ball", 8), item("feather", 8), item("kelp", 8), item("coal", 8)));

        g.place(g.at(bx, 3, 1, 4), "mod_template:jeweler_table");
        g.place(g.at(bx, 9, 1, 4), "mod_template:jeweler_table");
        g.place(g.at(bx, 12, 1, 4), "anvil");
        g.place(g.at(bx, 15, 1, 4), "jewelry:jewelers_kit");
        g.book(bx, 8, "Ювелір: повна перевірка",
            "ЮВЕЛІР — УСІ МЕХАНІКИ\n\n1. Огранювання: сирий камінь (звичайний або ★★★★ PURE з 1-ї скр.) ПКМ по столу → «Огранювання» (можна вирізати ★★★★ й Легендарні!).\n2. Оправа: Shift+ПКМ золотим злитком по столу → gem_socket.\n3. Вставка гнізда: gem_socket у руці + річ в іншій → ПКМ по столу (★★★/★★★★ приймають 2-ге гніздо!).",
            "4. Вставка каменя у гніздо: ванільне КОВАДЛО справа (у 2-й скр. справжні огранені камені + 2 Легендарних із подвійним статом; у 1-й скр. пляшки досвіду).\n5. Перезакріпка: Shift+ПКМ оправленою річчю (у 3-й скр. вже є готові кільце й нагрудник!) по столу.\n6. Переогранка: Shift+ПКМ не-легендарним ограненим каменем по столу.",
            "7. Гравіювання: порожня рука по столу → усі тири T1–T5 посохів, жезлів, кілець, намист, інструментів і корон (ланцюги, шаблон Незериту, кварц, тотем, уламки корони додані в 3-ю скр.!).\n8. 3 апгрейди столу (Лупа, Ваги, Лещата) + редірект набору Jewelry справа + «Шепіт каменю» (жили в Ряді Б).");
    }

    private static void miner(Ground g, int bx) {
        g.wall(bx, Blocks.COBBLED_DEEPSLATE, DyeColor.LIGHT_GRAY, "ШАХТАР", "плавильня й жили");
        g.professionButtons(bx, Profession.MINER);
        g.steps(bx,
            "1. Плавильня:|паливо + 1–8|сирої руди →|злитки ★–★★★★!",
            "2. Роздувай|вогонь ПКМ;|розплавилось →|забери злитки",
            "3. Жили — ряд|Б справа; валуни|й кристали —|ряд В!",
            "4. Лоток: стань|у воду, гравій|в іншій руці,|ПКМ → Промивання",
            "5. Сейсмощуп|ПКМ → напрям|до жили й скан|павуків-крист.",
            "6. Точило:|самоцвіт ПКМ|→ «Шліфування»|(є і jewelry:ruby)",
            "7. Темна шахта|(Y=-10, кнопка):|лампа, темнозір,|лава, витривалість",
            "8. Король-під-|Горою (L100):|Shift+ПКМ кайлом|→ 3 хв баф",
            "9. Місклік по|кристалу/жилі|→ засідка мобів|(у Норм. реж.)",
            "10. Шовк. дотик:|алмазне кайло,|руди й блоки у|Плавильню!");
        g.button(bx, 7, 2, new String[] {"▶ Темна шахта", "(Y=-10, лава)"}, "/testground tp deep");
        g.button(bx, 9, 2, new String[] {"▶ Чат ★★★★", "Шахтар (/miner)"}, "/miner");
        g.button(bx, 11, 2, new String[] {"▶ Валуни й", "Кристали"}, "/testground tp crystals");
        g.button(bx, 13, 2, new String[] {"▶ Стенд", "Відлуння"}, "/testground tp echo");

        g.chest(bx, 1, "інструм. й зілля", list(
            item("netherite_pickaxe", 1), item("diamond_pickaxe", 1),
            silkPick(g.level, Items.DIAMOND_PICKAXE), fortunePick(g.level, Items.DIAMOND_PICKAXE),
            item("iron_pickaxe", 1), item("mod_template:gold_pan", 1),
            item("mod_template:old_coin", 8), item("mod_template:bottled_note", 2), item("mod_template:river_pearl", 3),
            item("gravel", 64), item("sand", 64), item("coal", 64), item("charcoal", 64),
            item("blaze_rod", 16), item("coal_block", 16), item("lava_bucket", 1),
            profPotion(ProfessionEffects.MINERS_FOCUS_POTION, PotionGrade.PERFECT),
            profPotion(ProfessionEffects.MINERS_GREED_POTION, PotionGrade.PERFECT),
            profPotion(ProfessionEffects.GRAND_GATHERER_ELIXIR, PotionGrade.PERFECT)));
        g.chest(bx, 3, "руда для Плавильні", list(
            ore("mod_template:raw_sunbrass", 8, OreQuality.FRACTURED),
            ore("mod_template:raw_sunbrass", 16, OreQuality.PURE), ore("mod_template:raw_sunbrass", 16, OreQuality.SELECT),
            ore("mod_template:glacite_shard", 16, OreQuality.PURE), ore("mod_template:verdantite_chunk", 16, OreQuality.PURE),
            ore("mod_template:astralite_fragment", 16, OreQuality.PURE), ore("mod_template:draconite_clump", 16, OreQuality.PURE),
            item("raw_iron", 32), item("raw_gold", 32), item("raw_copper", 32),
            item("iron_ore", 16), item("deepslate_gold_ore", 16),
            ore("jewelry:ruby", 4, OreQuality.SELECT),
            ore("mod_template:sunbrass_core", 4, OreQuality.STANDARD), ore("mod_template:glacite_heart", 4, OreQuality.SELECT),
            ore("mod_template:verdantite_gem", 4, OreQuality.SELECT), ore("mod_template:astralite_singularity", 4, OreQuality.SELECT),
            ore("mod_template:draconite_ruby", 4, OreQuality.SELECT)));
        g.chest(bx, 5, "кристали й яйця", list(
            item("mod_template:sunbrass_crystal", 4), item("mod_template:glacite_crystal", 4),
            item("mod_template:verdantite_crystal", 4), item("mod_template:astralite_crystal", 4),
            item("mod_template:draconite_crystal", 4),
            item("mod_template:sunbrass_node", 4), item("mod_template:glacite_node", 4),
            item("mod_template:verdantite_node", 4), item("mod_template:astralite_node", 4),
            item("mod_template:draconite_node", 4),
            item("mod_template:crystal_spider_spawn_egg", 8),
            item("mod_template:crystal_zombie_spawn_egg", 8),
            item("mod_template:crystal_skeleton_spawn_egg", 8)));

        // Water pool for Gold Pan (x=1..5, z=3..6)
        for (int dx = 1; dx <= 5; dx++) {
            for (int dz = 3; dz <= 6; dz++) {
                g.set(g.at(bx, dx, 0, dz), Blocks.WATER.defaultBlockState());
            }
        }
        // Two Crucible Smelters + Grindstone + Negative-check Furnace/Blast Furnace
        g.place(g.at(bx, 7, 1, 4), "mod_template:crucible_smelter");
        g.place(g.at(bx, 9, 1, 4), "mod_template:crucible_smelter");
        g.place(g.at(bx, 11, 1, 4), "grindstone");
        g.place(g.at(bx, 13, 1, 4), "furnace");
        g.place(g.at(bx, 15, 1, 4), "blast_furnace");
        g.signDir(g.at(bx, 14, 1, 5), Blocks.BIRCH_WALL_SIGN, Direction.SOUTH, DyeColor.RED, false, List.of(
            line("НЕГ. ПЕРЕВІРКА").withStyle(ChatFormatting.DARK_RED), line("Ванільна піч НЕ"), line("плавить руди —"), line("плавка в Тиглі!")));

        g.book(bx, 8, "Шахтар: повна перевірка",
            "ШАХТАР — УСІ МЕХАНІКИ\n\n1. Плавильня Шахтаря (2 шт.): паливо + 1–8 сирої руди ★–★★★★ (або рудні блоки з Шовк. дотиком, а ★ FRACTURED очищується до ★★!).\n2. Промивний лоток: стань у воду, лоток + гравій → «Промивання».",
            "3. Сейсмощуп: ПКМ вказує найближчу жилу руди й підсвічує замаскованих павуків-кристалів поруч (перевір біля Арени!).\n4. Точило: самоцвіт (RPG ядро або jewelry:ruby ★+) ПКМ → «Шліфування».\n5. Кайло з Удачею III + Шовковий дотик (Алмазне) — у 1-й скрині.",
            "6. Кнопка «Темна шахта (Y=-10)»: справжня темна печера без неба й світла на Y=-10 з лавою, GemVeins (jewelry:gem_vein) і кнопкою -14HP → перевіряє «Шахтарську лампу», «Кротячі нори», «Темнозір», «Залізну витривалість (Y<0)», «Захист від лави» й «Друге дихання»!",
            "7. Ряд Б — жили 5 тирів; Ряд В — валуни, вічні жили, 5×3 кристали, арена мобів і стенд «Відлуння кайла» (вогник із КД 15 с) + GemVeins.");
    }

    private static void gatherer(Ground g, int bx) {
        g.wall(bx, Blocks.MOSSY_STONE_BRICKS, DyeColor.GREEN, "ЗБИРАЧ", "7 рослин і дикі");
        g.professionButtons(bx, Profession.GATHERER);
        g.steps(bx,
            "1. Ряд Б — усі|7 рослин:|звичайні й|вічні!",
            "2. Інструменти:|Ножиці=гриби/|лілії/кущі;|Мотика=мох/очер.",
            "3. Сокира=смола,|Меч=бамбук;|ЛКМ або ПКМ по|світлій точці",
            "4. Перевір фікс:|прямий клік по|Мухомору/моху|дає «Ідеально»!",
            "5. Ніч і Дощ|у Хабі: бонус|на тир IV|(тьмяні види)",
            "6. Сушарка: ПКМ|свіжими травами;|скрутилось →|ПКМ за 4 сек!",
            "7. Торба:|автопідбір|урожаю; Гербарій|ПКМ → види",
            "8. Насіння|Життєсили:|посади й полий|кістк. борошном",
            "9. WildForage:|ряд В справа —|дикі гриби/квіти|→ зірки й XP",
            "10. Рівень 1:|старші рослини|не даються");
        g.button(bx, 11, 2, new String[] {"▶ Дикі рослини", "(WildForage)"}, "/testground tp wild");

        g.chest(bx, 1, "інструм. й зілля", list(
            item("shears", 1), item("iron_hoe", 1), item("iron_axe", 1), item("iron_sword", 1),
            item("mod_template:gatherer_satchel", 1),
            item("map", 1), item("bone_meal", 64),
            profPotion(ProfessionEffects.HERBALISTS_SIGHT_POTION, PotionGrade.PERFECT),
            profPotion(ProfessionEffects.GRAND_GATHERER_ELIXIR, PotionGrade.PERFECT)));
        g.chest(bx, 3, "для Сушарки (+1★)", list(
            // Dryable Tier II-IV plants strictly BELOW their tier ceiling so curling turns & dew_freshness upgrade quality +1!
            herb("mod_template:scarletcap_mushroom", 16, HerbQuality.STANDARD),
            herb("mod_template:ambermorel_mushroom", 16, HerbQuality.CHOICE),
            herb("mod_template:mist_moss_clump", 16, HerbQuality.STANDARD),
            herb("mod_template:pond_lotus_flower", 16, HerbQuality.STANDARD),
            herb("mod_template:golden_sedge_plume", 16, HerbQuality.STANDARD),
            herb("potions_ld:vitality_herb_2", 16, HerbQuality.STANDARD),
            herb("potions_ld:vitality_herb_3", 16, HerbQuality.CHOICE)));
        g.chest(bx, 5, "насіння Життєсили", list(
            item("potions_ld:vitality_seed_1", 8), item("potions_ld:vitality_seed_2", 8),
            item("potions_ld:vitality_seed_3", 8), item("potions_ld:vitality_seed_4", 8),
            item("potions_ld:vitality_seed_5", 8), item("bone_meal", 64)));

        g.place(g.at(bx, 7, 1, 4), "mod_template:drying_rack");
        g.place(g.at(bx, 10, 1, 4), "mod_template:drying_rack");
        // Dirt patch for planting Vitality Seeds right in the booth
        for (int dx = 1; dx <= 5; dx++) {
            g.set(g.at(bx, dx, 0, 7), Blocks.GRASS_BLOCK.defaultBlockState());
        }
        // Neutral beast pen (x=6..8, z=7..9) for «Дитя лісу» (child_of_forest calms beasts targeting gatherer)
        for (int dx = 6; dx <= 8; dx++) {
            for (int dz = 7; dz <= 9; dz++) {
                if (dx == 6 || dx == 8 || dz == 7 || dz == 9) {
                    g.set(g.at(bx, dx, 1, dz), (dx == 7 && dz == 9 ? Blocks.OAK_FENCE_GATE : Blocks.OAK_FENCE).defaultBlockState());
                }
            }
        }
        Wolf forestWolf = EntityType.WOLF.create(g.level);
        if (forestWolf != null) {
            forestWolf.setPersistenceRequired();
            forestWolf.setCustomName(Component.literal("Вовк (Дитя лісу)").withStyle(ChatFormatting.GREEN));
            forestWolf.setCustomNameVisible(true);
            forestWolf.moveTo(bx + 7.5, FLOOR + 1, g.z0 + 8.5, 0f, 0f);
            g.level.addFreshEntity(forestWolf);
        }
        // 3×3×2-deep diving basin (x=11..15, z=6..10) with regenerating Lily + waterlogged Reed for «Залізні легені» (iron_lungs)!
        for (int dx = 11; dx <= 15; dx++) {
            for (int dz = 6; dz <= 10; dz++) {
                boolean rim = dx == 11 || dx == 15 || dz == 6 || dz == 10;
                if (rim) {
                    g.set(g.at(bx, dx, 0, dz), Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
                    g.set(g.at(bx, dx, -1, dz), Blocks.STONE.defaultBlockState());
                    g.set(g.at(bx, dx, -2, dz), Blocks.STONE.defaultBlockState());
                } else {
                    g.set(g.at(bx, dx, -3, dz), Blocks.STONE.defaultBlockState());
                    g.set(g.at(bx, dx, -2, dz), Blocks.CLAY.defaultBlockState());
                    g.set(g.at(bx, dx, -1, dz), Blocks.WATER.defaultBlockState());
                    g.set(g.at(bx, dx, 0, dz), Blocks.WATER.defaultBlockState());
                }
            }
        }
        // Submerged regenerating waterlogged Reed on clay floor + floating regenerating Lily above
        BlockPos uwReed = g.at(bx, 12, -1, 8);
        Block reedBlock = ModBlocks.regeneratingReedFor(RpgReedTier.GOLDEN_SEDGE);
        g.set(uwReed, reedBlock.defaultBlockState()
            .setValue(RpgReedBlock.HALF, DoubleBlockHalf.LOWER)
            .setValue(RpgReedBlock.WATERLOGGED, true));
        g.set(uwReed.above(), reedBlock.defaultBlockState()
            .setValue(RpgReedBlock.HALF, DoubleBlockHalf.UPPER)
            .setValue(RpgReedBlock.WATERLOGGED, true));
        g.set(g.at(bx, 14, 1, 8), ModBlocks.regeneratingLilyFor(RpgLilyTier.LOTUS).defaultBlockState()
            .setValue(RpgLilyBlock.FACING, Direction.SOUTH));
        g.signDir(g.at(bx, 13, 1, 10), Blocks.DARK_OAK_WALL_SIGN, Direction.SOUTH, DyeColor.CYAN, true, List.of(
            line("БАСЕЙН (2 БЛ.)").withStyle(ChatFormatting.AQUA), line("Пірни й збирай"), line("очерет/латаття →"), line("«Залізні легені»")));

        g.book(bx, 8, "Збирач: повна перевірка",
            "ЗБИРАЧ — УСІ МЕХАНІКИ\n\n1. Ряд Б: гриби, мох, латаття, очерет, смола, бамбук, кущі життєсили (звичайні + вічні; вода латать і очерету тепер втоплена і не підтоплює мох!).\n2. Ножиці: гриби/латаття/кущі; Мотика: мох/очерет; Сокира: смола; Меч: бамбук.",
            "3. Сушарка (2-га скр. — тільки сушимі трави II–IV тирів нижче стелі якості!): повертай скручування за 4 с → реальний +1 рівень якості!\n4. Глибокий басейн справа: пірни під воду (2 бл.) і клікай по водному очерету/лататтю → тест «Залізних легень» (+кисень).",
            "5. Вовк у вольєрі: тест «Дитя лісу» (спокій звірів); у Хабі кнопка «Світанок» (23000) + «Ніч» + «Дощ» для «Чуття погоди».\n6. Торба, Гербарій, Насіння Життєсили (3-я скр.) та WildForage (кнопка «Дикі рослини»).");
    }

    // ------------------------------------------------------------------------------------------------ Row C zones

    /** Zone C1 (x0+1..27): 5 Single Ore Boulders, 5 Regenerating Boulders, 5 Regenerating Multi-Face Veins. */
    private static void rowCBouldersAndEternal(Ground g, int sx) {
        g.zoneWall(sx, 26, ROW_C, Blocks.COBBLED_DEEPSLATE, DyeColor.YELLOW, "ВАЛУНИ Й ВІЧНІ", "одинарні + реген");
        g.sign(new BlockPos(sx + 2, FLOOR + 2, g.z0 + ROW_C + 1), DyeColor.BLACK, false, List.of(
            line("1-й ряд:").withStyle(ChatFormatting.DARK_BLUE), line("Одинарні валуни"), line("(5 тирів)"), line("Кайло по іскрі")));
        g.sign(new BlockPos(sx + 5, FLOOR + 2, g.z0 + ROW_C + 1), DyeColor.BLACK, false, List.of(
            line("2-й ряд:").withStyle(ChatFormatting.DARK_BLUE), line("Вічні валуни"), line("відновлюються"), line("після збору")));
        g.sign(new BlockPos(sx + 8, FLOOR + 2, g.z0 + ROW_C + 1), DyeColor.BLACK, false, List.of(
            line("3-й ряд:").withStyle(ChatFormatting.DARK_BLUE), line("Вічні жили"), line("тест пробудж."), line("Король-під-Гор.")));
        g.buttonAt(new BlockPos(sx + 22, FLOOR + 1, g.z0 + ROW_C + 1), Direction.SOUTH,
            new String[] {"▶ До Шахтаря"}, "/testground tp miner");

        RpgOreTier[] tiers = RpgOreTier.values();
        for (int i = 0; i < tiers.length; i++) {
            RpgOreTier tier = tiers[i];
            Block host = hostFor(tier);
            int x = sx + 3 + i * 5;
            // Row 1 (z+4): single-block boulder
            BlockPos p1 = new BlockPos(x, FLOOR + 1, g.z0 + ROW_C + 4);
            g.set(p1.below(), host.defaultBlockState());
            g.set(p1, ModBlocks.oreNodeFor(tier).singleFaceState(Direction.UP));
            // Row 2 (z+8): regenerating single-block boulder
            BlockPos p2 = new BlockPos(x, FLOOR + 1, g.z0 + ROW_C + 8);
            g.set(p2.below(), host.defaultBlockState());
            g.set(p2, ModBlocks.regeneratingOreNodeFor(tier).singleFaceState(Direction.UP));
            // Row 3 (z+12): regenerating multi-face vein (floor + wall 90° bend)
            BlockPos p3 = new BlockPos(x, FLOOR + 1, g.z0 + ROW_C + 12);
            g.set(p3.below(), host.defaultBlockState());
            g.set(p3.south(), host.defaultBlockState());
            g.set(p3.south().above(), host.defaultBlockState());
            RpgOreBlock reg = ModBlocks.regeneratingOreFor(tier);
            g.set(p3, reg.defaultBlockState()
                .setValue(RpgOreBlock.faceProp(Direction.UP), true)
                .setValue(RpgOreBlock.faceProp(Direction.NORTH), true));
            g.set(p3.above(), reg.singleFaceState(Direction.NORTH));
        }
    }

    /** Zone C2 (x0+29..63): All 5 RPG Cave Crystal tiers in Sizes 1, 2, 3 + wall-mounted crystal. */
    private static void rowCCrystals(Ground g, int sx) {
        g.zoneWall(sx, 34, ROW_C, Blocks.AMETHYST_BLOCK, DyeColor.LIGHT_BLUE, "ПЕЧЕРНІ КРИСТАЛИ", "5 тирів × 3 розм.");
        g.sign(new BlockPos(sx + 2, FLOOR + 2, g.z0 + ROW_C + 1), DyeColor.BLACK, false, List.of(
            line("1-й удар:").withStyle(ChatFormatting.DARK_BLUE), line("пробуджує гру"), line("на центральному"), line("шпилі")));
        g.sign(new BlockPos(sx + 5, FLOOR + 2, g.z0 + ROW_C + 1), DyeColor.BLACK, false, List.of(
            line("Далі бий:").withStyle(ChatFormatting.DARK_BLUE), line("коли біле кільце"), line("входить у зону"), line("розлому!")));
        g.sign(new BlockPos(sx + 8, FLOOR + 2, g.z0 + ROW_C + 1), DyeColor.BLACK, false, List.of(
            line("Чистий кристал:").withStyle(ChatFormatting.DARK_BLUE), line("без темних смуг,"), line("1-в-1 як павук"), line("у засідці!")));
        g.buttonAt(new BlockPos(sx + 30, FLOOR + 1, g.z0 + ROW_C + 1), Direction.SOUTH,
            new String[] {"▶ У Хаб"}, "/testground tp hub");

        RpgOreTier[] tiers = RpgOreTier.values();
        for (int i = 0; i < tiers.length; i++) {
            RpgOreTier tier = tiers[i];
            Block host = hostFor(tier);
            int x = sx + 4 + i * 6;
            for (int sz = 1; sz <= 3; sz++) {
                BlockPos cp = new BlockPos(x, FLOOR + 1, g.z0 + ROW_C + 3 + sz * 3);
                g.set(cp.below(), host.defaultBlockState());
                g.set(cp, ModBlocks.crystalFor(tier).defaultBlockState()
                    .setValue(RpgCrystalBlock.FACING, Direction.UP)
                    .setValue(RpgCrystalBlock.SIZE, sz));
            }
            // Wall-mounted crystal (facing NORTH) on a 2-block host pillar at z+16
            BlockPos pillar = new BlockPos(x, FLOOR + 1, g.z0 + ROW_C + 16);
            g.set(pillar, host.defaultBlockState());
            g.set(pillar.above(), host.defaultBlockState());
            g.set(pillar.above().north(), ModBlocks.crystalFor(tier).defaultBlockState()
                .setValue(RpgCrystalBlock.FACING, Direction.NORTH)
                .setValue(RpgCrystalBlock.SIZE, 2));
        }
    }

    /** Zone C3 (x0+65..105): Crystal Spider Disguise Pen + Roofed Crystal Zombie/Skeleton & Weapon Oil Arena. */
    private static void rowCMobsAndOils(Ground g, int sx) {
        g.zoneWall(sx, 40, ROW_C, Blocks.POLISHED_BLACKSTONE_BRICKS, DyeColor.RED, "КРИСТАЛЬНІ МОБИ", "засідки й масла");
        g.buttonAt(new BlockPos(sx + 2, FLOOR + 1, g.z0 + ROW_C + 1), Direction.SOUTH,
            new String[] {"▶ Складність", "Норм"}, "/difficulty normal");
        g.buttonAt(new BlockPos(sx + 5, FLOOR + 1, g.z0 + ROW_C + 1), Direction.SOUTH,
            new String[] {"▶ Мирний", "режим"}, "/difficulty peaceful");
        g.buttonAt(new BlockPos(sx + 8, FLOOR + 1, g.z0 + ROW_C + 1), Direction.SOUTH,
            new String[] {"▶ Заспавнити", "мобів"}, "/testground spawnmobs");
        g.buttonAt(new BlockPos(sx + 11, FLOOR + 1, g.z0 + ROW_C + 1), Direction.SOUTH,
            new String[] {"▶ Прибрати", "мобів"}, "/testground clearmobs");
        g.buttonAt(new BlockPos(sx + 36, FLOOR + 1, g.z0 + ROW_C + 1), Direction.SOUTH,
            new String[] {"▶ У Хаб"}, "/testground tp hub");

        g.chestAt(new BlockPos(sx + 15, FLOOR + 1, g.z0 + ROW_C + 1), Direction.SOUTH, "бій і 5 масел", list(
            item("netherite_pickaxe", 1), item("diamond_sword", 1), item("iron_sword", 1), item("shield", 1),
            stars("crossbow", 1, 4), stars("bow", 1, 4), item("arrow", 64),
            oil("mod_template:poison_oil", 4, PotionGrade.PERFECT),
            oil("mod_template:fire_oil", 4, PotionGrade.PERFECT),
            oil("mod_template:frost_oil", 4, PotionGrade.PERFECT),
            oil("mod_template:weakness_oil", 4, PotionGrade.PERFECT),
            oil("mod_template:blessed_oil", 4, PotionGrade.PERFECT),
            item("mod_template:crystal_spider_spawn_egg", 8),
            item("mod_template:crystal_zombie_spawn_egg", 8),
            item("mod_template:crystal_skeleton_spawn_egg", 8),
            item("golden_apple", 16)));

        // Pen 1 (sx+1..17, z+4..17): Disguised Crystal Spiders mixed with real crystals (glass roof prevents climb-out!)
        for (int dx = 1; dx <= 17; dx++) {
            for (int dz = 4; dz <= 17; dz++) {
                boolean border = dx == 1 || dx == 17 || dz == 4 || dz == 17;
                if (border) {
                    boolean gate = dz == 4 && dx == 9;
                    if (gate) {
                        g.set(new BlockPos(sx + dx, FLOOR + 1, g.z0 + ROW_C + dz), Blocks.OAK_FENCE_GATE.defaultBlockState());
                        g.set(new BlockPos(sx + dx, FLOOR + 3, g.z0 + ROW_C + dz), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                    } else {
                        g.set(new BlockPos(sx + dx, FLOOR + 1, g.z0 + ROW_C + dz), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                        g.set(new BlockPos(sx + dx, FLOOR + 2, g.z0 + ROW_C + dz), Blocks.GLASS.defaultBlockState());
                        g.set(new BlockPos(sx + dx, FLOOR + 3, g.z0 + ROW_C + dz), Blocks.GLASS.defaultBlockState());
                    }
                }
                g.set(new BlockPos(sx + dx, FLOOR + 4, g.z0 + ROW_C + dz), Blocks.GLASS.defaultBlockState());
            }
        }
        // Decoy real crystals inside Pen 1 so disguised spiders blend 1:1
        RpgOreTier[] tiers = RpgOreTier.values();
        int[][] realSpots = { {3, 8}, {6, 13}, {10, 8}, {14, 13}, {12, 11} };
        for (int i = 0; i < tiers.length; i++) {
            BlockPos rp = new BlockPos(sx + realSpots[i][0], FLOOR + 1, g.z0 + ROW_C + realSpots[i][1]);
            g.set(rp.below(), Blocks.DEEPSLATE.defaultBlockState());
            g.set(rp, ModBlocks.crystalFor(tiers[i]).defaultBlockState()
                .setValue(RpgCrystalBlock.FACING, Direction.UP)
                .setValue(RpgCrystalBlock.SIZE, (i % 3) + 1));
        }
        g.signDir(new BlockPos(sx + 6, FLOOR + 1, g.z0 + ROW_C + 3), Blocks.DARK_OAK_WALL_SIGN, Direction.NORTH, DyeColor.YELLOW, true, List.of(
            line("ЗАСІДКА ПАВУКІВ").withStyle(ChatFormatting.GOLD), line("5 павуків серед"), line("5 справжніх крист."), line("Кайло = ×1.45 урон")));

        // Pen 2 (sx+19..39, z+4..17): Shaded roofed arena so Crystal Zombies/Skeletons & Undead Oil Targets never burn in sun
        for (int dx = 19; dx <= 39; dx++) {
            for (int dz = 4; dz <= 17; dz++) {
                boolean border = dx == 19 || dx == 39 || dz == 4 || dz == 17;
                if (border) {
                    boolean gate = dz == 4 && dx == 29;
                    if (gate) {
                        g.set(new BlockPos(sx + dx, FLOOR + 1, g.z0 + ROW_C + dz), Blocks.OAK_FENCE_GATE.defaultBlockState());
                        g.set(new BlockPos(sx + dx, FLOOR + 3, g.z0 + ROW_C + dz), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                    } else {
                        g.set(new BlockPos(sx + dx, FLOOR + 1, g.z0 + ROW_C + dz), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                        g.set(new BlockPos(sx + dx, FLOOR + 2, g.z0 + ROW_C + dz), Blocks.GLASS.defaultBlockState());
                        g.set(new BlockPos(sx + dx, FLOOR + 3, g.z0 + ROW_C + dz), Blocks.GLASS.defaultBlockState());
                    }
                }
                // Shaded roof at y+4 (keeps sun out so undead don't catch fire)
                g.set(new BlockPos(sx + dx, FLOOR + 4, g.z0 + ROW_C + dz), Blocks.TINTED_GLASS.defaultBlockState());
            }
        }
        // Magma block hazard in corner of Pen 2 for Smith fireproof check
        g.set(new BlockPos(sx + 37, FLOOR, g.z0 + ROW_C + 6), Blocks.MAGMA_BLOCK.defaultBlockState());
        g.signDir(new BlockPos(sx + 26, FLOOR + 1, g.z0 + ROW_C + 3), Blocks.DARK_OAK_WALL_SIGN, Direction.NORTH, DyeColor.RED, true, List.of(
            line("ЗОМБІ / ЖИВІ").withStyle(ChatFormatting.RED), line("Нежить = Благосл."), line("Живі = Отрута!"), line("Перевір 5 масел")));
    }

    /** Zone C4 (x0+107..123): Natural stone + vanilla ore + GemVeins mining block with hidden RPG vein/crystal for Pickaxe Echo & Miss-Echo tunnel. */
    private static void rowCEchoTunnel(Ground g, int sx) {
        g.zoneWall(sx, 16, ROW_C, Blocks.STONE_BRICKS, DyeColor.CYAN, "ВІДЛУННЯ КАЙЛА", "вогник і тунель");
        g.sign(new BlockPos(sx + 2, FLOOR + 2, g.z0 + ROW_C + 1), DyeColor.BLACK, false, List.of(
            line("1. Ламай камінь:").withStyle(ChatFormatting.DARK_BLUE), line("всередині захована"), line("жила й кристал →"), line("вогник (КД 15с)!")));
        g.sign(new BlockPos(sx + 5, FLOOR + 2, g.z0 + ROW_C + 1), DyeColor.BLACK, false, List.of(
            line("2. Перки кайла:").withStyle(ChatFormatting.DARK_BLUE), line("Широкий хід 1×2,"), line("Пробивач Глибин,"), line("GemVeins + Удача")));
        g.sign(new BlockPos(sx + 8, FLOOR + 2, g.z0 + ROW_C + 1), DyeColor.BLACK, false, List.of(
            line("3. За стіною:").withStyle(ChatFormatting.DARK_BLUE), line("місклік по крист."), line("у Вижив.+Норм →"), line("ехо-засідка моба")));
        g.buttonAt(new BlockPos(sx + 13, FLOOR + 1, g.z0 + ROW_C + 1), Direction.SOUTH,
            new String[] {"▶ Шахта Y=-10", "(темрява/лава)"}, "/testground tp deep");

        // 9×4×6 natural Stone/Deepslate block with vanilla ores + GemVeins on front and hidden Astralite vein + Draconite crystal inside
        for (int dx = 3; dx <= 11; dx++) {
            for (int dy = 1; dy <= 4; dy++) {
                for (int dz = 5; dz <= 10; dz++) {
                    Block b = dy <= 2 ? Blocks.DEEPSLATE : Blocks.STONE;
                    if (dz == 5 && dy == 2 && (dx == 4 || dx == 5)) b = Blocks.COAL_ORE;
                    if (dz == 5 && dy == 2 && (dx == 9 || dx == 10)) b = Blocks.IRON_ORE;
                    if (dz == 6 && dy == 2 && (dx == 6 || dx == 7)) b = Blocks.DIAMOND_ORE;
                    g.set(new BlockPos(sx + dx, FLOOR + dy, g.z0 + ROW_C + dz), b.defaultBlockState());
                }
            }
        }
        // Embed jewelry:gem_vein & jewelry:deepslate_gem_vein on the mining face (tests GemVeins + Polishing!)
        g.setBlockId(new BlockPos(sx + 4, FLOOR + 3, g.z0 + ROW_C + 5), "jewelry:gem_vein");
        g.setBlockId(new BlockPos(sx + 10, FLOOR + 1, g.z0 + ROW_C + 5), "jewelry:deepslate_gem_vein");
        // Carve small hidden pocket at (sx+7, y+2, z+8) holding an RPG Astralite vein + Draconite crystal for Pickaxe Echo wisp!
        BlockPos pocket = new BlockPos(sx + 7, FLOOR + 2, g.z0 + ROW_C + 8);
        g.set(pocket, ModBlocks.oreFor(RpgOreTier.ASTRALITE).singleFaceState(Direction.UP));
        g.set(pocket.east(), ModBlocks.crystalFor(RpgOreTier.DRACONITE).defaultBlockState()
            .setValue(RpgCrystalBlock.FACING, Direction.UP).setValue(RpgCrystalBlock.SIZE, 2));

        // Open test crystal at z+14 with long clear corridor behind it (ideal for triggerMissEcho 9..16b mob spawn!)
        BlockPos echoCrystal = new BlockPos(sx + 7, FLOOR + 1, g.z0 + ROW_C + 14);
        g.set(echoCrystal.below(), Blocks.DEEPSLATE.defaultBlockState());
        g.set(echoCrystal, ModBlocks.crystalFor(RpgOreTier.GLACITE).defaultBlockState()
            .setValue(RpgCrystalBlock.FACING, Direction.UP).setValue(RpgCrystalBlock.SIZE, 3));
    }

    /** Sealed dark deep cave at Y=-10 (SKY=0, BLOCK=0) for Miner underground, darkness, Y<0, lava_ward & second_wind perks! */
    private static void buildDeepCave(Ground g, int sx) {
        int zStart = g.z0 + ROW_C + 2;
        for (int dx = 0; dx <= 10; dx++) {
            for (int dz = 0; dz <= 10; dz++) {
                boolean wall = dx == 0 || dx == 10 || dz == 0 || dz == 10;
                for (int dy = 0; dy <= 4; dy++) {
                    BlockPos p = new BlockPos(sx + dx, DEEP_Y + dy, zStart + dz);
                    if (dy == 0 || dy == 4 || wall) {
                        g.set(p, Blocks.DEEPSLATE.defaultBlockState());
                    } else {
                        g.set(p, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
        // Recessed 1-block lava pit for lava_ward (contained at floor level in SE corner with solid deepslate beneath)
        g.set(new BlockPos(sx + 8, DEEP_Y - 1, zStart + 8), Blocks.DEEPSLATE.defaultBlockState());
        g.set(new BlockPos(sx + 8, DEEP_Y, zStart + 8), Blocks.LAVA.defaultBlockState());
        // Rich deep mining wall along north interior wall (dz=1) with Deepslate ores, GemVeins & Astralite vein
        g.set(new BlockPos(sx + 2, DEEP_Y + 2, zStart + 1), Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState());
        g.set(new BlockPos(sx + 3, DEEP_Y + 2, zStart + 1), Blocks.DEEPSLATE_IRON_ORE.defaultBlockState());
        g.setBlockId(new BlockPos(sx + 4, DEEP_Y + 2, zStart + 1), "jewelry:deepslate_gem_vein");
        g.setBlockId(new BlockPos(sx + 5, DEEP_Y + 2, zStart + 1), "jewelry:gem_vein");
        g.set(new BlockPos(sx + 7, DEEP_Y + 2, zStart + 2), ModBlocks.oreFor(RpgOreTier.ASTRALITE).singleFaceState(Direction.SOUTH));
        // Glowing clickable signs (0 light emission!) for exit & second_wind (<30% HP) test
        g.buttonAt(new BlockPos(sx + 2, DEEP_Y + 2, zStart + 9), Direction.NORTH,
            new String[] {"▶ На поверхню", "(до Шахтаря)"}, "/testground tp miner");
        g.buttonAt(new BlockPos(sx + 4, DEEP_Y + 2, zStart + 9), Direction.NORTH,
            new String[] {"▶ Поранення 14HP", "(Друге дихання)"}, "/damage @s 14");
        g.signDir(new BlockPos(sx + 6, DEEP_Y + 2, zStart + 9), Blocks.DARK_OAK_WALL_SIGN, Direction.NORTH, DyeColor.YELLOW, true, List.of(
            line("ТЕМНА ШАХТА").withStyle(ChatFormatting.GOLD), line("Y=-10, світло 0"), line("Лампа, Темнозір,"), line("Лава, Витрив. Y<0")));
    }

    /** Zone C5 (x0+125..144): WildForage natural wild plants + all 16 ModDecorBlocks gallery. */
    private static void rowCWildAndDecor(Ground g, int sx) {
        g.zoneWall(sx, 19, ROW_C, Blocks.MOSS_BLOCK, DyeColor.LIME, "ДИКІ Й ДЕКОР", "WildForage + 16 бл.");
        g.sign(new BlockPos(sx + 2, FLOOR + 2, g.z0 + ROW_C + 1), DyeColor.BLACK, false, List.of(
            line("Зліва — дикі:").withStyle(ChatFormatting.DARK_BLUE), line("Збирачем ламай"), line("→ зірки + XP;"), line("посадив = звичайні")));
        g.sign(new BlockPos(sx + 5, FLOOR + 2, g.z0 + ROW_C + 1), DyeColor.BLACK, false, List.of(
            line("Справа — декор:").withStyle(ChatFormatting.DARK_BLUE), line("усі 16 блоків"), line("ModDecorBlocks"), line("для будівництва")));
        g.buttonAt(new BlockPos(sx + 16, FLOOR + 1, g.z0 + ROW_C + 1), Direction.SOUTH,
            new String[] {"▶ У Хаб"}, "/testground tp hub");

        // WildForage natural patch (sx+1..9, z+4..15): placed via setBlock (NOT player-placed) so Gatherer gets wild stars + XP!
        String[] wildIds = {
            "minecraft:red_mushroom", "minecraft:brown_mushroom", "minecraft:crimson_fungus", "minecraft:warped_fungus",
            "farmersdelight:wild_carrots", "farmersdelight:wild_potatoes", "farmersdelight:wild_cabbages", "farmersdelight:wild_tomatoes",
            "farmersdelight:wild_onions", "herbalbrews:lavender", "herbalbrews:hibiscus", "farmersdelight:wild_beetroots",
            "rusticdelight:wild_bell_peppers", "ubesdelight:wild_garlic", "ubesdelight:wild_ginger"
        };
        int idx = 0;
        for (int row = 0; row < 5 && idx < wildIds.length; row++) {
            for (int col = 0; col < 3 && idx < wildIds.length; col++) {
                BlockPos wp = new BlockPos(sx + 2 + col * 3, FLOOR + 1, g.z0 + ROW_C + 4 + row * 2);
                String id = wildIds[idx++];
                Block ground = id.contains("crimson") ? Blocks.CRIMSON_NYLIUM
                    : id.contains("warped") ? Blocks.WARPED_NYLIUM
                    : id.contains("mushroom") ? Blocks.PODZOL : Blocks.GRASS_BLOCK;
                g.set(wp.below(), ground.defaultBlockState());
                g.setBlockId(wp, id);
            }
        }

        // Gallery of all 16 ModDecorBlocks (sx+12..18, z+4..18)
        ModDecorBlocks.DecorSpec[] specs = ModDecorBlocks.specs();
        for (int i = 0; i < specs.length; i++) {
            int col = i % 2;
            int row = i / 2;
            Block block = ModDecorBlocks.allBlocks().get(specs[i].blockId());
            if (block != null) {
                g.set(new BlockPos(sx + 13 + col * 3, FLOOR + 1, g.z0 + ROW_C + 4 + row * 2), block.defaultBlockState());
            }
        }
    }

    private static Block hostFor(RpgOreTier tier) {
        return switch (tier) {
            case SUNBRASS -> Blocks.STONE;
            case GLACITE -> Blocks.PACKED_ICE;
            case VERDANTITE -> Blocks.DEEPSLATE;
            case ASTRALITE -> Blocks.OBSIDIAN;
            case DRACONITE -> Blocks.SMOOTH_BASALT;
        };
    }
}
