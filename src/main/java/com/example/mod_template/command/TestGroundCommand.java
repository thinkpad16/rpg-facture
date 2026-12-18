package com.example.mod_template.command;

import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionPerk;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionTree;
import com.example.mod_template.profession.ProfessionTrees;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * {@code /testground} builds a test ground in the sky above the player: one booth per profession with its stations,
 * signs that tell step by step what to check (green signs run a command when clicked: become this profession at level
 * 100 or 1, learn every perk, open the perk tree), chests with everything the checks need, and a written checklist
 * book in each booth. A second row holds every gathering plant and ore vein. {@code /testground perks <profession>}
 * learns every perk of a profession at its top rank (test only).
 */
public final class TestGroundCommand {

    private static final int FLOOR = 120;
    private static final int BOOTH = 18;
    private static final int ROW_B = 16;

    private TestGroundCommand() {
    }

    private static boolean builtThisLaunch;

    /** With -Dmod_template.testGround=true the ground is built for the first player who joins (once per launch). */
    public static void init() {
        if (!Boolean.getBoolean("mod_template.testGround")) {
            return;
        }
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (builtThisLaunch) {
                return;
            }
            builtThisLaunch = true;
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
                // built on the next tick, outside this command, so the showcase commands it runs take effect at once
                server.tell(new TickTask(server.getTickCount() + 1, () -> build(player, false)));
                ctx.getSource().sendSuccess(() -> Component.literal("Будую полігон…").withStyle(ChatFormatting.GOLD), false);
                return 1;
            })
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

    // ------------------------------------------------------------------------------------------------ building

    /**
     * Builds the ground. On a launch with the flag it is rebuilt where it already stands (the world spawn the last build
     * set, on the floor's level) so chests refill and nothing doubles; the command builds it anew by the player.
     */
    private static void build(ServerPlayer player, boolean inPlace) {
        ServerLevel level = player.serverLevel();
        MinecraftServer server = level.getServer();
        BlockPos at = player.blockPosition();
        int x0 = at.getX() - 4;
        int z0 = at.getZ() + 2;
        // where the ground stands is kept in a small file of the world, so a later launch rebuilds it in the same place
        java.nio.file.Path mark = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
            .resolve("mod_template_testground.txt");
        if (inPlace) {
            try {
                String[] xz = java.nio.file.Files.readString(mark).trim().split("\\s+");
                x0 = Integer.parseInt(xz[0]);
                z0 = Integer.parseInt(xz[1]);
            } catch (Exception none) {
                // not built in this world yet: by the player
            }
        }
        try {
            java.nio.file.Files.writeString(mark, x0 + " " + z0);
        } catch (java.io.IOException e) {
            com.example.mod_template.ModTemplate.LOGGER.warn("Test ground: could not keep its place", e);
        }
        Ground g = new Ground(level, player, x0, z0);

        String[] ids = {"hub", "farmer", "cook", "alchemist", "blacksmith", "jeweler", "miner", "gatherer"};
        int width = ids.length * BOOTH + 2;
        int depth = ROW_B + 30;
        // clear the air and lay the floor
        for (int x = x0 - 3; x <= x0 + width; x++) {
            for (int z = z0 - 3; z <= z0 + depth; z++) {
                for (int y = FLOOR + 1; y <= FLOOR + 16; y++) {
                    g.set(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                }
                boolean edge = x == x0 - 3 || x == x0 + width || z == z0 - 3 || z == z0 + depth;
                g.set(new BlockPos(x, FLOOR - 1, z), Blocks.STONE.defaultBlockState());
                boolean lamp = Math.floorMod(x, 6) == 0 && Math.floorMod(z, 6) == 0;
                g.set(new BlockPos(x, FLOOR, z), (lamp ? Blocks.SEA_LANTERN : edge ? Blocks.POLISHED_DEEPSLATE
                    : (z > z0 + ROW_B - 3 ? Blocks.GRASS_BLOCK : Blocks.SMOOTH_STONE)).defaultBlockState());
                if (edge) {
                    g.set(new BlockPos(x, FLOOR + 1, z), Blocks.GLASS_PANE.defaultBlockState());
                    g.set(new BlockPos(x, FLOOR + 2, z), Blocks.GLASS_PANE.defaultBlockState());
                }
            }
        }
        // the row of plants and veins, each by its own showcase command (they build ahead of the player)
        String[][] shows = {{"herb showcase"}, {"moss showcase"}, {"lily showcase"}, {"reed showcase"},
            {"resin showcase"}, {"bamboo showcase"}, {"vitality showcase"}, {"orevein showcase"}};
        for (int i = 0; i < shows.length; i++) {
            BlockPos stand = new BlockPos(x0 + 9 + i * BOOTH, FLOOR + 1, z0 + ROW_B);
            player.teleportTo(level, stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, 0f, 0f);
            for (String cmd : shows[i]) {
                server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(4).withSuppressedOutput(), cmd);
            }
        }

        hub(g, x0);
        farmer(g, x0 + BOOTH);
        cook(g, x0 + BOOTH * 2);
        alchemist(g, x0 + BOOTH * 3);
        smith(g, x0 + BOOTH * 4);
        jeweler(g, x0 + BOOTH * 5);
        miner(g, x0 + BOOTH * 6);
        gatherer(g, x0 + BOOTH * 7);

        for (String cmd : List.of("gamerule doMobSpawning false", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
            "gamerule keepInventory true", "gamerule spawnRadius 0", "time set day", "weather clear")) {
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(4).withSuppressedOutput(), cmd);
        }
        level.setDefaultSpawnPos(new BlockPos(x0 + 8, FLOOR + 1, z0 + 8), 180f);
        player.teleportTo(level, x0 + 8.5, FLOOR + 1, z0 + 9.5, 180f, 0f);
        player.setRespawnPosition(level.dimension(), new BlockPos(x0 + 8, FLOOR + 1, z0 + 9), 180f, true, false);
        player.sendSystemMessage(Component.literal("Полігон готовий. Таблички на стінах — що перевірити; зелені — клацни.")
            .withStyle(ChatFormatting.GREEN));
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

        void sign(BlockPos pos, DyeColor color, boolean glow, List<Component> lines) {
            sign(pos, Blocks.BIRCH_WALL_SIGN, color, glow, lines);
        }

        void sign(BlockPos pos, Block kind, DyeColor color, boolean glow, List<Component> lines) {
            set(pos, kind.defaultBlockState().setValue(WallSignBlock.FACING, Direction.SOUTH));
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

        /** The steps, one sign each, left to right on two rows of the wall. */
        void steps(int bx, String... steps) {
            for (int i = 0; i < Math.min(16, steps.length); i++) {
                int dx = i;
                int dy = 3;
                List<Component> lines = new ArrayList<>();
                String[] parts = steps[i].split("\\|", -1);
                for (int k = 0; k < parts.length; k++) {
                    lines.add(k == 0 ? line(parts[k]).withStyle(ChatFormatting.DARK_BLUE) : line(parts[k]));
                }
                sign(at(bx, dx, dy, 1), DyeColor.BLACK, false, lines);
            }
        }

        /** A green sign that runs commands when clicked: one command per line, line by line. */
        void button(int bx, int dx, int dy, String[] lines, String... commands) {
            List<Component> out = new ArrayList<>();
            for (int i = 0; i < lines.length; i++) {
                Style style = Style.EMPTY.withColor(i == 0 ? ChatFormatting.GREEN : ChatFormatting.WHITE).withBold(i == 0);
                if (i < commands.length) {
                    style = style.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, commands[i]));
                }
                out.add(Component.literal(lines[i]).withStyle(style));
            }
            // a sign runs only the commands on its lines: put any extra command on an empty line
            for (int i = lines.length; i < commands.length && out.size() < 4; i++) {
                out.add(Component.literal("").withStyle(Style.EMPTY.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, commands[i]))));
            }
            // dark wood and glowing letters: a button reads apart from the plain birch notes
            sign(at(bx, dx, dy, 1), Blocks.DARK_OAK_WALL_SIGN, DyeColor.WHITE, true, out);
        }

        /** The usual buttons of a profession booth: become it at 100 / at 1, every perk, the perk tree. */
        void professionButtons(int bx, Profession p) {
            String id = p.id();
            String name = p.defaultName();
            button(bx, 9, 1, new String[] {"▶ Стати", name, "рівень 100", "скидає інші"},
                "/profession reset @s", "/profession setlevel @s " + id + " 100");
            button(bx, 11, 1, new String[] {"▶ " + name, "рівень 1", "(усе закрите)"},
                "/profession reset @s", "/profession setlevel @s " + id + " 1");
            button(bx, 13, 1, new String[] {"▶ Усі перки", name, "одразу"}, "/testground perks " + id);
            button(bx, 15, 1, new String[] {"▶ Дерево", "перків"}, "/professionscreen @s " + id);
        }

        /** A chest at the wall, labelled by the sign above it. */
        void chest(int bx, int dx, String label, List<ItemStack> items) {
            BlockPos pos = at(bx, dx, 1, 1);
            set(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH).setValue(ChestBlock.TYPE, ChestType.SINGLE));
            if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
                int slot = 0;
                for (ItemStack s : items) {
                    if (!s.isEmpty() && slot < chest.getContainerSize()) {
                        chest.setItem(slot++, s);
                    }
                }
                chest.setChanged();
            }
            sign(at(bx, dx, 2, 1), DyeColor.BROWN, false, List.of(line("Скриня:"), line(label)));
        }

        /** Places a block the way a player would (facing the player, both halves of a two-block station). */
        void place(BlockPos pos, String id) {
            Item item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElse(Items.AIR);
            if (!(item instanceof BlockItem blockItem)) {
                return;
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
        }

        void book(int bx, int dx, String title, String... pages) {
            ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
            List<Filterable<Component>> list = new ArrayList<>();
            for (String p : pages) {
                list.add(Filterable.passThrough(Component.literal(p)));
            }
            book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(title), "Полігон", 0, list, true));
            BlockPos pos = at(bx, 8, 1, 2);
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

    private static ItemStack with(ItemStack s, Consumer<ItemStack> f) {
        if (!s.isEmpty()) {
            f.accept(s);
        }
        return s;
    }

    private static List<ItemStack> list(ItemStack... s) {
        return new ArrayList<>(Arrays.asList(s));
    }

    // ------------------------------------------------------------------------------------------------ booths

    private static void hub(Ground g, int bx) {
        g.wall(bx, Blocks.POLISHED_ANDESITE, DyeColor.WHITE, "ПОЛІГОН", "професій");
        g.steps(bx,
            "1. Таблички|на стінах —|що перевірити|по кроках",
            "2. Зелені|таблички —|клацни, і вони|виконають дію",
            "3. Під ними|скрині з усім|потрібним",
            "4. На пюпітрі —|книга: повний|список",
            "5. Професій|лише дві:|«Стати…» скидає|решту",
            "6. Перевіряй у|виживанні: у|творчому немає|обмежень",
            "7. Ряд нижче —|рослини й жили|для збирача|і шахтаря",
            "8. Нові слова,|панелі, правила|перед грою —|дивись уважно");
        g.button(bx, 9, 1, new String[] {"▶ Виживання"}, "/gamemode survival @s");
        g.button(bx, 11, 1, new String[] {"▶ Творчий"}, "/gamemode creative @s");
        g.button(bx, 13, 1, new String[] {"▶ День", "ясно"}, "/time set day", "/weather clear");
        g.button(bx, 15, 1, new String[] {"▶ Ніч"}, "/time set midnight");
        g.button(bx, 9, 2, new String[] {"▶ Дощ"}, "/weather rain");
        g.button(bx, 11, 2, new String[] {"▶ Мій рівень", "і досвід"}, "/profession show");
        g.button(bx, 13, 2, new String[] {"▶ Скинути", "професії"}, "/profession reset @s");
        g.button(bx, 15, 2, new String[] {"▶ Вилікувати", "й нагодувати"}, "/effect give @s minecraft:instant_health 1 10",
            "/effect give @s minecraft:saturation 1 10");
        g.chest(bx, 1, "інструменти", list(item("netherite_pickaxe", 1), item("iron_pickaxe", 1), item("shears", 1),
            item("iron_hoe", 1), item("iron_axe", 1), item("iron_sword", 1), item("shield", 1), item("cooked_beef", 64),
            item("torch", 64), item("water_bucket", 1), item("bucket", 1), item("map", 1), item("compass", 1), item("clock", 1)));
        g.chest(bx, 3, "броня", list(item("iron_helmet", 1), item("iron_chestplate", 1), item("iron_leggings", 1),
            item("iron_boots", 1), item("diamond_chestplate", 1), item("elytra", 1)));
        g.book(bx, 6, "Полігон: як перевіряти",
            "ПОЛІГОН ПРОФЕСІЙ\n\nЗліва направо: Фермер, Кухар, Алхімік, Коваль, Ювелір, Шахтар, Збирач.\n\nРяд південніше: гриби, мох, лілії, очерет, смола, бамбук, вітальність, жили руди.",
            "Як перевіряти:\n1. Зелена табличка «Стати … 100».\n2. Таблички-кроки на стіні по черзі.\n3. Скрині під табличками.\n4. «Рівень 1» — що все закрито й підказки червоні.",
            "Що дивитись у кожній мінігрі:\n- картка правил перед грою (3 рядки, що дає ★★★/★★/★);\n- слово після кожного руху;\n- серія ×N;\n- зірки у підказці предмета.",
            "Записуй, що не так: назва гри, що робив, що побачив. Скріншот — F2 (лежить у screenshots).");
    }

    private static void farmer(Ground g, int bx) {
        g.wall(bx, Blocks.OAK_PLANKS, DyeColor.YELLOW, "ФЕРМЕР", "без мінігор");
        g.professionButtons(bx, Profession.FARMER);
        g.steps(bx,
            "1. Посади|насіння на|ріллю перед|стіною",
            "2. Дорости|кістковим|борошном",
            "3. Зламай|стиглу: урожай|зі зірками ★|(1–4)",
            "4. З борошном —|не вище ★★★|і чверть|досвіду",
            "5. Мішечок|перегною ПКМ|по ріллі →|плекана рілля",
            "6. ПКМ ще раз —|родючість|росте, ★★★★|частіше",
            "7. Нагодуй|пару корів|пшеницею →|теля",
            "8. Стрижи,|дої корову —|продукти|із зірками",
            "9. Рівень 1:|рідкісне|насіння не|садиться");
        g.chest(bx, 1, "насіння", list(item("wheat_seeds", 64), item("carrot", 64), item("potato", 64), item("beetroot_seeds", 64),
            item("melon_seeds", 16), item("pumpkin_seeds", 16), item("sweet_berries", 32), item("croptopia:tomato_seed", 16),
            item("croptopia:vanilla_seeds", 16), item("croptopia:saffron_seed", 16), item("farmersdelight:rice", 16),
            item("farmersdelight:cabbage_seeds", 16)));
        g.chest(bx, 3, "добрива", list(item("bone_meal", 64), item("bone_meal", 64), item("mod_template:humus", 32),
            item("iron_hoe", 1), item("diamond_hoe", 1), item("shears", 1), item("bucket", 2), item("wheat", 64), item("water_bucket", 1)));
        g.chest(bx, 5, "зразки ★", list(stars("wheat", 16, 1), stars("wheat", 16, 2), stars("wheat", 16, 3), stars("wheat", 16, 4),
            stars("carrot", 16, 4), stars("potato", 16, 3), stars("egg", 16, 4), stars("milk_bucket", 1, 4)));
        // the field: 7x5 of farmland around a water line
        for (int dx = 1; dx <= 7; dx++) {
            for (int dz = 3; dz <= 7; dz++) {
                g.set(g.at(bx, dx, 0, dz), dz == 5 ? Blocks.WATER.defaultBlockState() : Blocks.FARMLAND.defaultBlockState());
            }
        }
        // a pen with animals
        for (int dx = 9; dx <= 15; dx++) {
            for (int dz = 3; dz <= 8; dz++) {
                boolean border = dx == 9 || dx == 15 || dz == 3 || dz == 8;
                if (border) {
                    g.set(g.at(bx, dx, 1, dz), (dx == 12 && dz == 8 ? Blocks.OAK_FENCE_GATE : Blocks.OAK_FENCE).defaultBlockState());
                }
            }
        }
        g.set(g.at(bx, 12, 1, 8), Blocks.OAK_FENCE_GATE.defaultBlockState());
        EntityType<?>[] animals = {EntityType.COW, EntityType.COW, EntityType.SHEEP, EntityType.SHEEP, EntityType.CHICKEN, EntityType.CHICKEN};
        for (int i = 0; i < animals.length; i++) {
            var e = animals[i].spawn(g.level, g.at(bx, 10 + i % 4, 1, 4 + i / 4 * 2), MobSpawnType.COMMAND);
            if (e instanceof net.minecraft.world.entity.Mob mob) {
                mob.setPersistenceRequired();
            }
        }
        g.book(bx, 8, "Фермер: перевірка",
            "ФЕРМЕР (мінігор немає)\n\n1. Стань фермером 100.\n2. Посади пшеницю, дорости борошном, зламай рукою: зірки в підказці.\n3. З борошном не вище ★★★.",
            "4. Мішечок перегною → плекана рілля, ПКМ — родючість росте.\n5. Тварини: нагодуй пару → теля; стрижи/дої — зірки.\n6. Рівень 1: рідкісне насіння Croptopia не садиться, підказка червона.",
            "Анімації: частинки на плеканій ріллі, іскри стиглих культур (перк «Зоркий погляд» у збирача).");
    }

    private static void cook(Ground g, int bx) {
        g.wall(bx, Blocks.BRICKS, DyeColor.ORANGE, "КУХАР", "Печать легенди");
        g.professionButtons(bx, Profession.COOK);
        g.steps(bx,
            "1. Стань|кухарем 100",
            "2. Верстак:|хліб з 3|пшениці ★★★★",
            "3. Почнеться|«Печать|легенди» —|закрий меню",
            "4. Руни|спалахують —|клацни їх|по порядку",
            "5. Потім іскри:|клацай, коли|кільце ляже|на рамку",
            "6. Чисто → уся|партія ★★★★,|добре →|половина",
            "7. Казан FD:|поклади, стій|поруч, страва|зі зірками",
            "8. Піч, вогонь,|коптильня —|зірки|переходять",
            "9. Дошка:|шматки мають|зірки цілого",
            "10. Чайник,|бочка — як|казан",
            "11. Зʼїж страву|★★★★ — бафи|FloraFare|довші");
        g.chest(bx, 1, "продукти ★★★★", list(stars("wheat", 64, 4), stars("carrot", 32, 4), stars("potato", 32, 4),
            stars("beef", 16, 4), stars("porkchop", 16, 4), stars("chicken", 16, 4), stars("egg", 16, 4), stars("milk_bucket", 1, 4),
            stars("sugar_cane", 16, 4), stars("cocoa_beans", 16, 4), stars("brown_mushroom", 16, 4), stars("red_mushroom", 16, 4),
            stars("apple", 16, 4), stars("sweet_berries", 16, 4), stars("pumpkin", 4, 4), stars("melon_slice", 16, 4)));
        g.chest(bx, 3, "продукти ★★", list(stars("wheat", 64, 2), stars("carrot", 32, 2), stars("potato", 32, 3), stars("beef", 16, 2),
            item("wheat", 64), item("carrot", 32), item("beef", 16)));
        g.chest(bx, 5, "посуд і інше", list(item("bowl", 32), item("glass_bottle", 32), item("bucket", 2), item("water_bucket", 2),
            item("farmersdelight:iron_knife", 1), item("farmersdelight:flint_knife", 1), item("coal", 64), item("charcoal", 32),
            item("farmersdelight:onion", 16), item("farmersdelight:tomato", 16), item("farmersdelight:rice", 16),
            item("farmersdelight:cabbage", 16), item("sugar", 32), item("honey_bottle", 8)));
        g.place(g.at(bx, 1, 1, 4), "crafting_table");
        g.place(g.at(bx, 3, 1, 4), "furnace");
        g.place(g.at(bx, 5, 1, 4), "smoker");
        g.place(g.at(bx, 7, 1, 4), "campfire");
        g.place(g.at(bx, 9, 1, 4), "campfire");
        g.place(g.at(bx, 9, 2, 4), "farmersdelight:cooking_pot");
        g.place(g.at(bx, 11, 1, 4), "farmersdelight:cutting_board");
        g.place(g.at(bx, 13, 1, 4), "campfire");
        g.place(g.at(bx, 13, 2, 4), "herbalbrews:tea_kettle");
        g.place(g.at(bx, 15, 1, 4), "brewinandchewin:keg");
        g.book(bx, 8, "Кухар: перевірка",
            "КУХАР\n\n1. Стань кухарем 100.\n2. Хліб з 3 пшениці ★★★★ (скриня «★★★★»). Закрий верстак — почнеться Печать легенди.",
            "Печать: страва великою, 4 руни спалахують — повтори порядок; 8 іскор — клацай на рамці. Угорі золоті печатки ламаються від промахів.",
            "3. Казан FD над багаттям: поклади продукти ★★, стій поруч.\n4. Піч, коптильня, багаття: смажене з ★★ сирого = ★★.\n5. Дошка: шматки ★ цілого.",
            "6. З'їж ★★★★ і звичайне: порівняй тривалість ефектів FloraFare.\n7. Рівень 1: складні страви не крафтяться, в EMI замок.");
    }

    private static void alchemist(Ground g, int bx) {
        g.wall(bx, Blocks.PURPUR_BLOCK, DyeColor.PURPLE, "АЛХІМІК", "4 мінігри");
        g.professionButtons(bx, Profession.ALCHEMIST);
        g.steps(bx,
            "1. Тисни|«Усі перки»|(куб і коло|потребують)",
            "2. Ступка: ПКМ|травами, потім|порожньою|рукою",
            "3. Розтирання:|клацай, коли|кільце ляже|на позначку",
            "4. Стіл: 2|порошки,|наріст, 3|пляшки",
            "5. ПКМ по столу|без Shift →|«Помішування»",
            "6. Клацай, коли|ополоник|у золотій|дузі",
            "7. Куб: 2|однакові зілля,|порожньою →|«Перегонка»",
            "8. Тримай жар|кнопкою|в зеленій|смузі",
            "9. Коло: руда|в центр,|порожньою →|«Руни кола»",
            "10. Повтори|руни в тому ж|порядку",
            "11. Напій LNE:|3 яблука,|цукор, 2|пляшки на стіл",
            "12. Зільеварка:|звичайні|рецепти теж|на столі");
        g.chest(bx, 1, "трави", list(
            herb("mod_template:browncap_mushroom", 32, HerbQuality.CHOICE), herb("mod_template:browncap_mushroom", 32, HerbQuality.PRISTINE),
            herb("mod_template:sylvan_moss_clump", 32, HerbQuality.CHOICE), herb("mod_template:sylvan_moss_clump", 32, HerbQuality.PRISTINE),
            herb("mod_template:meadow_lily_blossom", 32, HerbQuality.CHOICE), herb("mod_template:river_cattail_head", 32, HerbQuality.CHOICE),
            herb("mod_template:raw_oak_sap_drop", 32, HerbQuality.CHOICE), herb("mod_template:jade_reed_stalk", 32, HerbQuality.CHOICE),
            herb("mod_template:scarletcap_mushroom", 16, HerbQuality.PRISTINE), herb("mod_template:amber_moss_clump", 16, HerbQuality.CHOICE),
            item("potions_ld:vitality_herb_1", 16), item("potions_ld:vitality_herb_2", 16)));
        g.chest(bx, 3, "порошки", list(
            herb("mod_template:mushroom_powder", 16, HerbQuality.STANDARD), herb("mod_template:mushroom_powder", 16, HerbQuality.PRISTINE),
            herb("mod_template:reed_powder", 16, HerbQuality.CHOICE), herb("mod_template:lily_powder", 16, HerbQuality.CHOICE),
            herb("mod_template:resin_powder", 16, HerbQuality.CHOICE), herb("mod_template:moss_powder", 16, HerbQuality.CHOICE),
            herb("mod_template:bamboo_powder", 16, HerbQuality.CHOICE)));
        g.chest(bx, 5, "для варки", list(item("nether_wart", 64), item("glass_bottle", 64), item("redstone", 32), item("glowstone_dust", 32),
            item("spider_eye", 16), item("slime_ball", 16), item("blaze_powder", 16), item("gunpowder", 16), item("apple", 32), item("sugar", 32),
            item("sweet_berries", 32), item("cocoa_beans", 16), item("honey_bottle", 8), item("amethyst_shard", 16), item("glistering_melon_slice", 8),
            item("golden_carrot", 8), item("magma_cream", 8), item("rabbit_foot", 4), item("pufferfish", 4), item("blaze_rod", 8)));
        g.chest(bx, 7, "куб і коло", list(
            item("potions_ld:healing_potion_1", 2), item("potions_ld:healing_potion_1", 2),
            PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS), PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS),
            PotionContents.createItemStack(Items.POTION, Potions.STRENGTH), PotionContents.createItemStack(Items.POTION, Potions.STRENGTH),
            PotionContents.createItemStack(Items.POTION, Potions.FIRE_RESISTANCE),
            ore("mod_template:raw_sunbrass", 16, OreQuality.SELECT), ore("mod_template:glacite_shard", 16, OreQuality.SELECT),
            item("mod_template:sunbrass_ingot", 16), item("mod_template:glacite_ingot", 8), item("mod_template:astralite_ingot", 8),
            item("nether_star", 1), item("iron_sword", 1)));
        g.place(g.at(bx, 1, 1, 4), "potions_ld:alchemy_table");
        g.place(g.at(bx, 5, 1, 4), "mod_template:mortar");
        g.place(g.at(bx, 7, 1, 4), "mod_template:alembic");
        g.place(g.at(bx, 10, 1, 5), "mod_template:transmutation_circle");
        g.place(g.at(bx, 13, 1, 4), "brewing_stand");
        g.place(g.at(bx, 15, 1, 4), "mod_template:drying_rack");
        g.book(bx, 9, "Алхімік: перевірка",
            "АЛХІМІК\n\n1. Стань алхіміком 100, тисни «Усі перки».\n2. Ступка: ПКМ травами, порожньою — «Розтирання» (8 кілець).\n3. Порошки — у підказці якість.",
            "4. Стіл: 2 порошки + наріст + 3 пляшки. ПКМ без Shift — «Помішування» (6 помахів).\n5. У меню столу видно, чи помішано. Якість зілля в підказці.",
            "6. Куб: 2 однакові зілля, порожньою — «Перегонка» (тримай жар у смузі 8 с) → концентрат.\n7. Коло: сира руда в центр — «Руни кола».",
            "8. Напій LNE: 3 яблука + цукор + 2 пляшки → яблучний сік; у підказці «діє довше».\n9. Перед кожною грою — картка правил.");
    }

    private static void smith(Ground g, int bx) {
        g.wall(bx, Blocks.DEEPSLATE_BRICKS, DyeColor.RED, "КОВАЛЬ", "кування");
        g.professionButtons(bx, Profession.BLACKSMITH);
        g.steps(bx,
            "1. Горн: вугілля|ВНИЗ (до 32),|вогонь УВЕРХ|і кресалом",
            "2. Бочка: ПКМ|відром води|до 3/3",
            "3. Розігрій злитки|у горні й перенеси|кліщами на|ковадло",
            "4. 3 удари|молотом →|зварка|заготовки",
            "5. Обери молот:|Легкий або|Важку кувалду|(як в EMI)",
            "6. Грій заготовку|в потрібному|полум'ї, качай|міхи справа",
            "7. Жовтий жар —|кліщами на|ковадло, гра|почнеться",
            "8. Затискай ЛКМ|у золоту зону|й відпускай у|центр кільця",
            "9. На ромбі ПКМ|переверни; між|циклами грій|у новому вогні",
            "10. Гартування:|3–6 проходів,|бий по плямах|під променем",
            "11. Бочка: занур|кліщами 2–5×|гарячим ≥450°C,|забери рукою",
            "12. Точило (2×):|3–5 зон для|мечів, потім|Олива на ковадлі",
            "13. Злитки ★★★★|→ складніша гра|й «Печатка|Легенди»",
            "14. Камінь у руці,|зброя в іншій,|ПКМ по ковадлу|→ Оправа",
            "15. [H] біля|станції чи речі|→ гайд в EMI!");
        g.chest(bx, 1, "інструменти", list(item("mod_template:forge_hammer", 1), item("mod_template:heavy_forge_hammer", 1),
            item("mod_template:forge_tongs", 1), item("mod_template:forge_oil", 32),
            item("flint_and_steel", 1), item("coal", 64), item("coal", 64), item("charcoal", 64), item("water_bucket", 1),
            item("water_bucket", 1), item("soul_sand", 16), item("amethyst_block", 16), item("magma_block", 16),
            item("crying_obsidian", 16), item("dragon_breath", 8), item("mod_template:field_repair_kit_1", 2),
            item("mod_template:field_repair_kit_2", 2), item("mod_template:field_repair_kit_3", 2)));
        g.chest(bx, 3, "метал", list(item("iron_ingot", 64), stars("iron_ingot", 16, 4), stars("iron_ingot", 16, 3),
            stars("iron_ingot", 16, 2), stars("iron_ingot", 16, 1),
            item("gold_ingot", 32), item("diamond", 32), item("netherite_ingot", 16), item("netherite_upgrade_smithing_template", 8),
            ore("mod_template:sunbrass_ingot", 16, OreQuality.PURE), stars("mod_template:sunbrass_ingot", 16, 3),
            ore("mod_template:glacite_ingot", 16, OreQuality.SELECT), stars("mod_template:glacite_ingot", 16, 4),
            ore("mod_template:verdantite_ingot", 16, OreQuality.PURE), stars("mod_template:astralite_ingot", 16, 4),
            ore("mod_template:draconite_ingot", 16, OreQuality.PURE), stars("mod_template:draconite_ingot", 16, 4)));
        g.chest(bx, 5, "деталі", list(item("stick", 64), item("leather", 32), item("string", 32), item("amethyst_shard", 32),
            item("oak_planks", 64), item("feather", 16), item("flint", 16), item("blaze_rod", 16), item("blaze_powder", 16),
            item("magma_cream", 16), item("prismarine_crystals", 16), item("obsidian", 16), item("chain", 16),
            item("emerald", 16), item("tripwire_hook", 8)));
        g.chest(bx, 7, "зброя й камені", list(item("iron_sword", 1), item("diamond_sword", 1), item("iron_axe", 1),
            item("arsenal:unique_sickle_2", 1), item("arsenal:unique_claymore_1", 1), item("rogues:iron_dagger", 1),
            item("iron_chestplate", 1),
            ore("mod_template:cut_sunbrass", 2, OreQuality.PURE), ore("mod_template:cut_glacite", 2, OreQuality.SELECT),
            ore("mod_template:cut_ruby", 2, OreQuality.PURE), ore("mod_template:cut_topaz", 2, OreQuality.SELECT)));
        g.place(g.at(bx, 1, 1, 5), "mod_template:forge_hearth");
        g.place(g.at(bx, 7, 1, 4), "mod_template:forge_anvil");
        g.place(g.at(bx, 11, 1, 4), "mod_template:quench_barrel");
        g.place(g.at(bx, 13, 1, 4), "mod_template:forge_tool_rack");
        g.place(g.at(bx, 15, 1, 4), "grindstone");
        g.book(bx, 9, "Коваль: перевірка",
            "КОВАЛЬ\n\n1. Стань ковалем 100.\n2. Горн: вугілля клади ВНИЗ (у паливну нішу, до 32 шт.), а блоки полум'я (пісок душ, аметист, магма, плакучий обсидіан) — У ВЕРХНЮ ЧАШУ. Підпали кресалом.\n3. Бочка: наповни водою до 3/3.",
            "4. Розігрій злитки в горні (≥360–560°C), виклади кліщами на ковадло разом із холодними деталями й вдар молотом 3 рази → заготовка.\n5. Візьми потрібний молот: Легкий ковальський молот (мечі, кинджали, луки, шоломи) або Важкий молот-кувалда (клеймори, сокири, молоти, щити, кіраси).\n6. Качай міхи справа, грій заготовку в потрібному полум'ї та перенось кліщами на ковадло.",
            "7. Кування: затискай ЛКМ у золоту дугу, відпускай у центр кільця. На ромбі переверни (ПКМ). Між циклами грій у наступному полум'ї.\n8. Гартування: 3–6 проходів (+1 за ★★★★ метал) — бий по світлих плямах під променем.\n9. Бочка: занур гарячим (≥450°C) 2–5 разів (+1 за ★★★★), забери рукою.",
            "10. Обов'язкове завершення: для клинкової зброї — Точило (3–5 довгих зон), потім Ковальська олива на ковадлі (для броні, щитів і луків — одразу Олива).\n11. Змішування зірок (40% метал + 60% руда, працює і OreQuality шахтаря!): ★★★–★★★★ метал ускладнює мініігри та відкриває Печатку Легенди!\n12. Натисни [H] біля станції або на заготовці — відкриється точний розділ EMI.");
    }

    private static void jeweler(Ground g, int bx) {
        g.wall(bx, Blocks.QUARTZ_BRICKS, DyeColor.PINK, "ЮВЕЛІР", "посохи й камені");
        g.professionButtons(bx, Profession.JEWELER);
        g.steps(bx,
            "1. Огранка: ПКМ|сирим каменем|по столу",
            "2. «Огранюван-|ня»: клацни,|коли лезо на|золотій лінії",
            "3. Оправа:|камінь у руці,|кільце в|іншій, ПКМ",
            "4. Тримай|кнопку, пусти|в зеленій|смузі",
            "5. Гніздо:|Shift+ПКМ|золотим|злитком",
            "6. Гніздо в|руці, броня в|іншій, ПКМ|по столу",
            "7. Вироби: ПКМ|порожньою|рукою →|список",
            "8. Вкладки:|жезли, посохи,|інструменти,|кільця",
            "9. «Гравіюван-|ня»: тримай|кнопку, веди|за вогником",
            "10. Посох:|камінь сідає|в гніздо",
            "11. Корона:|5 гнізд",
            "12. Лампа,|ваги, лещата: ПКМ|ними по|столу",
            "13. Рівень 1:|посохи|червоні|в списку",
            "14. EMI:|рецепти й|рівні в|підказці");
        g.chest(bx, 1, "сирі камені", list(
            ore("mod_template:sunbrass_core", 4, OreQuality.SELECT), ore("mod_template:sunbrass_core", 4, OreQuality.PURE),
            ore("mod_template:glacite_heart", 4, OreQuality.SELECT), ore("mod_template:verdantite_gem", 4, OreQuality.SELECT),
            ore("mod_template:astralite_singularity", 4, OreQuality.PURE), ore("mod_template:draconite_ruby", 4, OreQuality.PURE),
            item("jewelry:ruby", 16), item("jewelry:jade", 16), item("jewelry:sapphire", 16), item("jewelry:topaz", 16),
            item("jewelry:citrine", 16), item("jewelry:tanzanite", 16)));
        List<ItemStack> cut = list();
        for (String id : List.of("sunbrass", "glacite", "verdantite", "astralite", "draconite", "ruby", "jade", "sapphire", "topaz", "citrine", "tanzanite")) {
            cut.add(ore("mod_template:cut_" + id, 4, OreQuality.PURE));
        }
        cut.add(ore("mod_template:gem_socket", 4, OreQuality.SELECT));
        cut.add(item("mod_template:royal_crown", 1));
        g.chest(bx, 3, "огранені", cut);
        g.chest(bx, 5, "прикраси й броня", list(item("gold_nugget", 64), item("gold_ingot", 64), item("jewelry:gold_ring", 2),
            item("jewelry:iron_ring", 2), item("jewelry:copper_ring", 2), item("jewelry:emerald_necklace", 1), item("jewelry:diamond_necklace", 1),
            item("iron_chestplate", 1), item("diamond_helmet", 1), item("iron_sword", 1), item("wizards:wizard_robe_chest", 1),
            item("mod_template:jeweler_magnifier_upgrade", 1), item("mod_template:jeweler_scale_upgrade", 1),
            item("mod_template:jeweler_vise_upgrade", 1)));
        g.chest(bx, 7, "для посохів", list(item("gold_ingot", 64), item("stick", 64), item("amethyst_shard", 64), item("string", 32),
            item("diamond", 32), item("netherite_ingot", 16), item("netherite_upgrade_smithing_template", 8), item("iron_ingot", 32),
            item("copper_ingot", 16), item("ender_pearl", 16), item("prismarine_crystals", 8), item("phantom_membrane", 8),
            item("snowball", 16), item("wind_charge", 8), item("obsidian", 8), item("nether_star", 2),
            item("mod_template:sunbrass_ingot", 16), item("mod_template:glacite_ingot", 16), item("mod_template:verdantite_ingot", 16),
            item("mod_template:astralite_ingot", 16), item("mod_template:draconite_ingot", 8), item("birch_planks", 16),
            item("elemental_wizards_rpg:elemental_essence", 8), item("clay_ball", 8), item("feather", 8), item("kelp", 8), item("coal", 8)));
        g.place(g.at(bx, 3, 1, 4), "mod_template:jeweler_table");
        g.place(g.at(bx, 9, 1, 4), "mod_template:jeweler_table");
        g.book(bx, 13, "Ювелір: перевірка",
            "ЮВЕЛІР\n\n1. Стань ювеліром 100.\n2. Сирий камінь ПКМ по столу → «Огранювання». Перед грою — картка правил. Лезо на золотій лінії: «Ідеально».",
            "3. Огранений камінь + кільце в іншій руці → «Оправа» (лапки).\n4. Shift+ПКМ золотим злитком → гніздо. Гніздо + броня → вставити. Камінь + броня → оправити.",
            "5. ПКМ порожньою рукою по столу → список виробів. Зелене — можна, сіре — бракує, червоне — закрите.\n6. «Гравіювати» → «Гравіювання»: тримай кнопку й веди за вогником.",
            "7. Посох: у підказці зірки, рівень, гніздо з каменем-фокусом.\n8. Невдача: камінь лишається.\n9. Перевір EMI: як зробити посох.");
    }

    private static void miner(Ground g, int bx) {
        g.wall(bx, Blocks.COBBLED_DEEPSLATE, DyeColor.LIGHT_GRAY, "ШАХТАР", "жили й лоток");
        g.professionButtons(bx, Profession.MINER);
        g.steps(bx,
            "1. Жили —|ряд нижче,|справа",
            "2. Бий кайлом|по іскрі,|що світиться",
            "3. Біля мітки:|оцінка удару|і лічильник",
            "4. Без промахів|→ чиста руда",
            "5. Лоток: стань|у воду, гравій|в іншій руці,|ПКМ",
            "6. Клацай|крупинки,|поки їх не|змило",
            "7. Сейсмощуп|ПКМ → де|найближча|жила",
            "8. Точило:|самоцвіт ПКМ|→ «Шліфуван-|ня» (перк)",
            "9. Піч: з|добірної руди|— добірний|злиток",
            "10. Рівень 1:|старші жили|не б'ються");
        g.chest(bx, 1, "інструменти", list(item("netherite_pickaxe", 1), item("diamond_pickaxe", 1), item("iron_pickaxe", 1),
            item("mod_template:gold_pan", 1), item("mod_template:seismoprobe", 1), item("gravel", 64), item("sand", 64), item("coal", 64)));
        g.chest(bx, 3, "руда й самоцвіти", list(ore("mod_template:raw_sunbrass", 16, OreQuality.SELECT),
            ore("mod_template:glacite_shard", 16, OreQuality.PURE), ore("mod_template:sunbrass_core", 4, OreQuality.SELECT),
            ore("mod_template:glacite_heart", 4, OreQuality.SELECT), ore("mod_template:verdantite_gem", 4, OreQuality.SELECT),
            item("mod_template:verdantite_chunk", 16), item("mod_template:astralite_fragment", 16), item("mod_template:draconite_clump", 8)));
        for (int dx = 1; dx <= 5; dx++) {
            for (int dz = 3; dz <= 6; dz++) {
                g.set(g.at(bx, dx, 0, dz), Blocks.WATER.defaultBlockState());
            }
        }
        g.place(g.at(bx, 8, 1, 4), "grindstone");
        g.place(g.at(bx, 10, 1, 4), "furnace");
        g.place(g.at(bx, 12, 1, 4), "blast_furnace");
        g.book(bx, 14, "Шахтар: перевірка",
            "ШАХТАР\n\n1. Стань шахтарем 100.\n2. Жили в ряду нижче (останні справа). Бий кайлом по іскрі: біля прицілу «Ідеально/Добре/Повз іскру» і 3/8.",
            "3. Якість руди в підказці.\n4. Лоток: стань у воду, лоток + гравій, ПКМ → «Промивання». Картка правил, крупинки, слово після кліку.",
            "5. Сейсмощуп ПКМ: напрям до жили.\n6. «Усі перки», потім самоцвіт ПКМ по точилу → «Шліфування».\n7. Рівень 1: старші жили пишуть рівень.");
    }

    private static void gatherer(Ground g, int bx) {
        g.wall(bx, Blocks.MOSSY_STONE_BRICKS, DyeColor.GREEN, "ЗБИРАЧ", "рослини");
        g.professionButtons(bx, Profession.GATHERER);
        g.steps(bx,
            "1. Рослини —|ряд нижче:|звичайні й|вічні",
            "2. Гриби,|лілії, кущі —|ножиці",
            "3. Мох,|очерет —|мотика; смола|— сокира",
            "4. Бамбук —|меч",
            "5. Бий по|мітці, що|світиться на|рослині",
            "6. Біля мітки:|оцінка і|лічильник 3/8",
            "7. Сушарка: ПКМ|свіжими|травами",
            "8. Скрутилось —|встигни ПКМ|за 4 секунди",
            "9. Торба:|урожай падає|одразу в неї",
            "10. Гербарій:|ПКМ — нові|види",
            "11. Рівень 1:|старші рослини|не даються");
        g.chest(bx, 1, "інструменти", list(item("shears", 1), item("iron_hoe", 1), item("iron_axe", 1), item("iron_sword", 1),
            item("mod_template:gatherer_satchel", 1), item("mod_template:herbarium", 1), item("map", 1), item("bone_meal", 32)));
        g.chest(bx, 3, "свіжі трави", list(herb("mod_template:browncap_mushroom", 16, HerbQuality.STANDARD),
            herb("mod_template:sylvan_moss_clump", 16, HerbQuality.STANDARD), herb("mod_template:meadow_lily_blossom", 16, HerbQuality.CHOICE),
            herb("mod_template:river_cattail_head", 16, HerbQuality.STANDARD)));
        g.place(g.at(bx, 6, 1, 4), "mod_template:drying_rack");
        g.place(g.at(bx, 9, 1, 4), "mod_template:drying_rack");
        g.book(bx, 13, "Збирач: перевірка",
            "ЗБИРАЧ\n\n1. Стань збирачем 100.\n2. Ряд нижче: гриби, мох, лілії, очерет, смола, бамбук, вітальність.\n3. Візьми потрібний інструмент.",
            "4. Бий по мітці на рослині: біля прицілу «Ідеально/Добре/Мимо/Колючка» і лічильник.\n5. Якість урожаю в підказці.\n6. Без інструмента — підказка над хотбаром.",
            "7. Сушарка: ПКМ стаком свіжих трав; коли скручується — ПКМ за 4 с.\n8. Торба й Гербарій.\n9. Рівень 1: старші рослини пишуть рівень.");
    }
}
