package com.example.mod_template.alchemy;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.gather.GatherKind;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import org.jetbrains.annotations.Nullable;

/** The alchemist's things: powders, weapon oils, the Philosopher's Stone, the mortar, the alembic and the circle. */
public final class AlchemyContent {

    /** The powder of each kind of gathered plant, and its colour. */
    private static final Map<GatherKind, Item> POWDERS = new EnumMap<>(GatherKind.class);
    private static final Map<GatherKind, Integer> COLORS = new EnumMap<>(GatherKind.class);

    public static WeaponOil POISON_OIL;
    public static WeaponOil FIRE_OIL;
    public static WeaponOil FROST_OIL;
    public static WeaponOil WEAKNESS_OIL;
    public static WeaponOil BLESSED_OIL;
    /** Every weapon oil, in the order of their kinds. */
    private static java.util.List<WeaponOil> oils = java.util.List.of();
    public static Item PHILOSOPHERS_STONE;
    public static AlchemyStationBlock MORTAR;
    public static AlchemyStationBlock ALEMBIC;
    public static AlchemyStationBlock CIRCLE;
    public static RecipeSheet WRITTEN_RECIPE;
    public static ShelfBlock SHELF;
    public static BlockEntityType<ShelfBlockEntity> SHELF_BE;
    public static BlockEntityType<MortarBlockEntity> MORTAR_BE;
    public static BlockEntityType<AlembicBlockEntity> ALEMBIC_BE;
    public static BlockEntityType<CircleBlockEntity> CIRCLE_BE;

    private AlchemyContent() {
    }

    public static void init() {
        ProfessionEffects.init();
        powder(GatherKind.HERB, "mushroom_powder", 0xB98A64);
        powder(GatherKind.MOSS, "moss_powder", 0x6FAE3E);
        powder(GatherKind.LILY, "lily_powder", 0xE7A3D6);
        powder(GatherKind.REED, "reed_powder", 0xDCCB7A);
        powder(GatherKind.RESIN, "resin_powder", 0xE58B1C);
        powder(GatherKind.BAMBOO, "bamboo_powder", 0xA4CF5C);
        POISON_OIL = oil("poison_oil", WeaponOil.POISON);
        FIRE_OIL = oil("fire_oil", WeaponOil.FIRE);
        FROST_OIL = oil("frost_oil", WeaponOil.FROST);
        WEAKNESS_OIL = oil("weakness_oil", WeaponOil.WEAKNESS);
        BLESSED_OIL = oil("blessed_oil", WeaponOil.BLESSED);
        java.util.List<WeaponOil> all = new java.util.ArrayList<>(java.util.List.of(POISON_OIL, FIRE_OIL, FROST_OIL, WEAKNESS_OIL, BLESSED_OIL));
        for (int k = all.size(); k < OilKind.values().length; k++) {
            all.add(oil(OilKind.of(k).id() + "_oil", k));
        }
        oils = java.util.List.copyOf(all);
        com.example.mod_template.alchemy.ether.EtherContent.init();
        for (com.example.mod_template.alchemy.brew.BrewBase base : com.example.mod_template.alchemy.brew.BrewBase.values()) {
            base.is(Registry.register(BuiltInRegistries.ITEM, ModTemplate.id(base.id()), new Item(new Item.Properties().stacksTo(16))));
        }
        PHILOSOPHERS_STONE = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("philosophers_stone"),
            new Item(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()) {
                @Override
                public boolean isFoil(net.minecraft.world.item.ItemStack stack) {
                    return true;
                }
            });
        WRITTEN_RECIPE = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("written_recipe"), new RecipeSheet(new Item.Properties().stacksTo(16)));
        MORTAR = block("mortar", AlchemyStationBlock.Kind.MORTAR, BlockBehaviour.Properties.of().mapColor(MapColor.STONE)
            .sound(SoundType.STONE).strength(1.5f).noOcclusion());
        ALEMBIC = block("alembic", AlchemyStationBlock.Kind.ALEMBIC, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE)
            .sound(SoundType.COPPER).strength(2f).noOcclusion().lightLevel(s -> 5));
        CIRCLE = block("transmutation_circle", AlchemyStationBlock.Kind.CIRCLE, BlockBehaviour.Properties.of()
            .mapColor(MapColor.SNOW).sound(SoundType.CALCITE).strength(0.5f).noOcclusion().noCollission().lightLevel(s -> 4));
        SHELF = Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id("alchemist_shelf"), new ShelfBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD).sound(SoundType.WOOD).strength(2f).noOcclusion().ignitedByLava()
            .lightLevel(s -> s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT) ? 6 : 0)));
        Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("alchemist_shelf"), new BlockItem(SHELF, new Item.Properties()));
        SHELF_BE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ModTemplate.id("alchemist_shelf"),
            BlockEntityType.Builder.of(ShelfBlockEntity::new, SHELF).build(null));
        MORTAR_BE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ModTemplate.id("mortar"),
            BlockEntityType.Builder.of(MortarBlockEntity::new, MORTAR).build(null));
        ALEMBIC_BE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ModTemplate.id("alembic"),
            BlockEntityType.Builder.of(AlembicBlockEntity::new, ALEMBIC).build(null));
        CIRCLE_BE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ModTemplate.id("transmutation_circle"),
            BlockEntityType.Builder.of(CircleBlockEntity::new, CIRCLE).build(null));
        ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            ResourceLocation.fromNamespaceAndPath("potions_ld", "potions_ld_group"))).register(entries -> {
                entries.accept(MORTAR);
                entries.accept(ALEMBIC);
                entries.accept(CIRCLE);
                entries.accept(SHELF);
                POWDERS.values().forEach(entries::accept);
                oils.forEach(entries::accept);
                entries.accept(com.example.mod_template.alchemy.ether.EtherContent.LAMP);
                com.example.mod_template.alchemy.ether.EtherContent.flasks().forEach(entries::accept);
                for (com.example.mod_template.alchemy.brew.BrewBase base : com.example.mod_template.alchemy.brew.BrewBase.values()) {
                    entries.accept(base.item());
                }
                entries.accept(PHILOSOPHERS_STONE);
                for (var potion : ProfessionEffects.allPotions()) {
                    entries.accept(net.minecraft.world.item.alchemy.PotionContents.createItemStack(
                        net.minecraft.world.item.Items.POTION, potion));
                }
            });
        AlchemistData.ATTACHMENT.identifier();
    }

    private static WeaponOil oil(String id, int kind) {
        return Registry.register(BuiltInRegistries.ITEM, ModTemplate.id(id), new WeaponOil(kind, new Item.Properties().stacksTo(16)));
    }

    public static java.util.List<WeaponOil> oils() {
        return oils;
    }

    private static void powder(GatherKind kind, String id, int color) {
        POWDERS.put(kind, Registry.register(BuiltInRegistries.ITEM, ModTemplate.id(id), new Item(new Item.Properties())));
        COLORS.put(kind, color);
    }

    private static AlchemyStationBlock block(String id, AlchemyStationBlock.Kind kind, BlockBehaviour.Properties props) {
        AlchemyStationBlock block = Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id(id), new AlchemyStationBlock(kind, props));
        Registry.register(BuiltInRegistries.ITEM, ModTemplate.id(id), new BlockItem(block, new Item.Properties()));
        return block;
    }

    public static Item powder(GatherKind kind) {
        return POWDERS.get(kind);
    }

    public static Map<GatherKind, Item> powders() {
        return POWDERS;
    }

    public static int powderColor(@Nullable GatherKind kind) {
        return kind == null ? 0xC0C0C0 : COLORS.getOrDefault(kind, 0xC0C0C0);
    }

    public static boolean isPowder(Item item) {
        return POWDERS.containsValue(item);
    }

    @Nullable
    public static GatherKind powderKind(Item item) {
        for (var e : POWDERS.entrySet()) {
            if (e.getValue() == item) {
                return e.getKey();
            }
        }
        return null;
    }

    /** Whether the player carries the Philosopher's Stone. */
    public static boolean carriesStone(Player player) {
        return PHILOSOPHERS_STONE != null && player.getInventory().contains(new net.minecraft.world.item.ItemStack(PHILOSOPHERS_STONE));
    }
}
