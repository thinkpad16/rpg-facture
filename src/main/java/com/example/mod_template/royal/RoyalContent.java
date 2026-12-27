package com.example.mod_template.royal;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.orders.OrderBoard;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.research.Research;
import com.example.mod_template.smith.FieldRepairKitItem;
import com.example.mod_template.starfall.StarCompassItem;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * What the masters work with after level 30: the king's materials (two a profession), the metal of the fallen star, the
 * royal table, the order board, the research stand, and the things made of it all. None of it makes anybody stronger.
 */
public final class RoyalContent {

    /** The king's materials: [0] from orders of level 30, [1] from orders of level 60. */
    private static final Map<Profession, Item[]> ROYAL = new EnumMap<>(Profession.class);
    private static final Map<WeaponTrace.Kind, WeaponTrace> TRACES = new EnumMap<>(WeaponTrace.Kind.class);
    private static final List<Item> ALL = new ArrayList<>();

    public static Item STAR_FRAGMENT;
    public static Item STAR_DUST;
    public static Item METEOR_HEART;
    public static Item STAR_STEEL;
    public static Item RESEARCH_NOTES;
    public static Item STAR_COMPASS;
    public static MasterBlock MASTERWORK_TABLE;
    public static MasterBlock ORDER_BOARD;
    public static MasterBlock RESEARCH_STAND;
    public static MasterBlock GOLDEN_SCARECROW;
    public static Block METEOR_ROCK;
    public static Block METEOR_STAR_ORE;
    public static Block STAR_LANTERN;
    public static Block ETERNAL_BOUQUET;
    public static Block ROYAL_CAKE;

    private RoyalContent() {
    }

    public static void init() {
        VoxelShape full = Shapes.block();
        MASTERWORK_TABLE = block("masterwork_table", new MasterBlock(wood(2.5f), full, full, Masterwork::open), Rarity.UNCOMMON);
        ORDER_BOARD = block("order_board", new MasterBlock(wood(2f), Block.box(0, 0, 5, 16, 16, 11), Block.box(5, 0, 0, 11, 16, 16),
            OrderBoard::open), Rarity.COMMON);
        RESEARCH_STAND = block("research_stand", new MasterBlock(wood(2f), Block.box(0, 0, 0, 16, 14, 16), Block.box(0, 0, 0, 16, 14, 16),
            Research::open), Rarity.COMMON);
        royal(Profession.BLACKSMITH, "royal_flux", "forge_heart_ember");
        royal(Profession.JEWELER, "royal_wire", "queens_tear");
        royal(Profession.ALCHEMIST, "royal_quicksilver", "phoenix_ash");
        royal(Profession.GATHERER, "royal_rose", "firebird_feather");
        royal(Profession.MINER, "royal_nugget", "mountain_eye");
        royal(Profession.FARMER, "royal_grain", "royal_honey");
        royal(Profession.COOK, "royal_saffron", "black_truffle");
        STAR_FRAGMENT = item("star_fragment", new Item(rare().fireResistant()));
        STAR_DUST = item("star_dust", new Item(new Item.Properties().rarity(Rarity.UNCOMMON)));
        METEOR_HEART = item("meteor_heart", new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()) {
            @Override
            public boolean isFoil(ItemStack stack) {
                return true;
            }
        });
        STAR_STEEL = item("star_steel_ingot", new Item(rare().fireResistant()));
        RESEARCH_NOTES = item("research_notes", new com.example.mod_template.research.ResearchNotesItem(new Item.Properties().stacksTo(16)));
        for (WeaponTrace.Kind kind : WeaponTrace.Kind.values()) {
            TRACES.put(kind, item("trace_" + kind.id(), new WeaponTrace(kind, rare().stacksTo(16))));
        }
        for (com.example.mod_template.smith.Tempering.Kind kind : com.example.mod_template.smith.Tempering.Kind.values()) {
            item("quench_infusion_" + kind.id(), new com.example.mod_template.smith.Tempering.Infusion(kind, rare().stacksTo(16)));
        }
        item("star_repair_kit", new FieldRepairKitItem(3, 100, rare().stacksTo(16)));
        item("festive_flask", new FestiveFlaskItem(new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON)));
        STAR_COMPASS = item("star_compass", new StarCompassItem(rare().stacksTo(1)));
        STAR_LANTERN = block("star_lantern", new LanternBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DIAMOND).forceSolidOn()
            .strength(2.5f).sound(SoundType.LANTERN).lightLevel(s -> 15).noOcclusion().pushReaction(PushReaction.DESTROY)), Rarity.UNCOMMON);
        ETERNAL_BOUQUET = block("eternal_bouquet", new BouquetBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission()
            .instabreak().sound(SoundType.CHERRY_LEAVES).lightLevel(s -> 6).pushReaction(PushReaction.DESTROY)), Rarity.RARE);
        GOLDEN_SCARECROW = block("golden_scarecrow", new MasterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(1f)
            .sound(SoundType.GRASS).noOcclusion(), Block.box(4, 0, 4, 12, 16, 12), Block.box(4, 0, 4, 12, 16, 12), null), Rarity.RARE);
        ROYAL_CAKE = block("royal_cake", new RoyalCakeBlock(BlockBehaviour.Properties.of().forceSolidOn().strength(0.5f)
            .sound(SoundType.WOOL).pushReaction(PushReaction.DESTROY)), Rarity.RARE);
        METEOR_ROCK = block("meteor_rock", new Block(rock(3f)), Rarity.COMMON);
        METEOR_STAR_ORE = block("meteor_star_ore", new Block(rock(6f).lightLevel(s -> 9)), Rarity.RARE);

        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, ModTemplate.id("masters"), FabricItemGroup.builder()
            .title(Component.translatable("itemGroup.mod_template.masters"))
            .icon(() -> new ItemStack(MASTERWORK_TABLE))
            .displayItems((params, output) -> ALL.forEach(output::accept)).build());

        Masterwork.init();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> Masterwork.reset());
    }

    private static Item.Properties rare() {
        return new Item.Properties().rarity(Rarity.RARE);
    }

    private static BlockBehaviour.Properties wood(float strength) {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(strength).sound(SoundType.WOOD).noOcclusion();
    }

    private static BlockBehaviour.Properties rock(float strength) {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(strength, 1200f).sound(SoundType.DEEPSLATE)
            .requiresCorrectToolForDrops().pushReaction(PushReaction.BLOCK);
    }

    private static void royal(Profession profession, String first, String second) {
        ROYAL.put(profession, new Item[]{item(first, new Item(new Item.Properties().rarity(Rarity.UNCOMMON))),
            item(second, new Item(rare().fireResistant()))});
    }

    private static <T extends Item> T item(String id, T item) {
        ALL.add(item);
        return Registry.register(BuiltInRegistries.ITEM, ModTemplate.id(id), item);
    }

    private static <T extends Block> T block(String id, T block, Rarity rarity) {
        Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id(id), block);
        item(id, new BlockItem(block, new Item.Properties().rarity(rarity)));
        return block;
    }

    /** The king's material of a profession: {@code second} for the rarer one. */
    public static Item royal(Profession profession, boolean second) {
        return ROYAL.get(profession)[second ? 1 : 0];
    }

    public static WeaponTrace trace(WeaponTrace.Kind kind) {
        return TRACES.get(kind);
    }

    public static List<Item> all() {
        return List.copyOf(ALL);
    }

    /** How far a golden scarecrow keeps the farmland from being trampled. */
    private static final int SCARECROW = 8;

    /** Asked only when somebody lands on farmland, so looking around for a scarecrow is cheap enough. */
    public static boolean scarecrowNear(Level level, BlockPos pos) {
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-SCARECROW, -2, -SCARECROW), pos.offset(SCARECROW, 3, SCARECROW))) {
            if (level.isLoaded(p) && level.getBlockState(p).is(GOLDEN_SCARECROW)) {
                return true;
            }
        }
        return false;
    }
}
