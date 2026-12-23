package com.example.mod_template.farmer;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Selection is independent of food stars. A four-star seed is never a four-star meal. */
public final class SeedSelection {
    public enum Variety {
        PLAIN("plain"), FINE("fine"), BOUNTIFUL("bountiful"), HARDY("hardy");

        private final String key;

        Variety(String key) {
            this.key = "selection.mod_template." + key;
        }

        public Component title() {
            return Component.translatable(key);
        }

        public Component description() {
            return Component.translatable(key + ".desc");
        }
    }

    private static final String KEY = "mod_template_seed_line";
    public static final SeedSelectionTableBlock TABLE = Registry.register(BuiltInRegistries.BLOCK,
        ModTemplate.id("selection_table"), new SeedSelectionTableBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.CRAFTING_TABLE).noOcclusion()));
    public static final BlockItem TABLE_ITEM = Registry.register(BuiltInRegistries.ITEM,
        ModTemplate.id("selection_table"), new BlockItem(TABLE, new Item.Properties()) {
            @Override
            public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                lines.add(Component.translatable("selection.mod_template.how").withStyle(net.minecraft.ChatFormatting.GREEN));
                lines.add(Component.translatable("selection.mod_template.sample").withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        });

    // One integer per selected crop: signed Y, local X/Z, variety and grade. No data for ordinary plants.
    private static final Codec<Map<Integer, Integer>> CODEC = Codec.INT.listOf().xmap(entries -> {
        Map<Integer, Integer> lines = new HashMap<>();
        for (int entry : entries) {
            lines.put(entry >> 5, entry & 31);
        }
        return lines;
    }, lines -> lines.entrySet().stream().map(e -> (e.getKey() << 5) | e.getValue()).toList());
    private static final AttachmentType<Map<Integer, Integer>> LINES = AttachmentRegistry.create(
        ModTemplate.id("seed_lines"), builder -> builder.persistent(CODEC)
            .syncWith(ByteBufCodecs.fromCodec(CODEC), AttachmentSyncPredicate.all()));

    private SeedSelection() {}

    public static void init() {
        SeedBreeding.init();
        ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, ModTemplate.id("rpg_farmer")))
            .register(entries -> entries.accept(TABLE_ITEM));
    }

    /** A root can keep a line as it matures. Saplings that generate a separate canopy are deliberately excluded. */
    public static boolean plantable(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem seed)) {
            return false;
        }
        BlockState state = seed.getBlock().defaultBlockState();
        CropCatalog.CropInfo crop = CropCatalog.identify(state);
        return FarmerRules.isStem(state) || CropCatalog.isNursery(state) || (crop != null && crop.kind() != CropCatalog.Kind.FRUIT
            && crop.kind() != CropCatalog.Kind.ORCHARD);
    }

    private static int key(BlockPos pos) {
        return (pos.getY() << 8) | ((pos.getX() & 15) << 4) | (pos.getZ() & 15);
    }

    private static int line(ItemStack stack) {
        CustomData tag = stack.get(DataComponents.CUSTOM_DATA);
        return tag == null || !tag.contains(KEY) ? 0 : tag.copyTag().getInt(KEY);
    }

    private static int line(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return 0;
        }
        BlockState state = level.getBlockState(pos);
        pos = CropCatalog.plantRoot(level, pos, state);
        CropCatalog.CropInfo crop = CropCatalog.identify(state);
        if (crop != null && crop.kind() == CropCatalog.Kind.FRUIT) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos stem = pos.relative(side);
                if (!level.hasChunkAt(stem)) {
                    continue;
                }
                BlockState neighbor = level.getBlockState(stem);
                if (neighbor.getBlock() instanceof AttachedStemBlock
                    && neighbor.getValue(HorizontalDirectionalBlock.FACING) == side.getOpposite()) {
                    pos = stem;
                    break;
                }
            }
        }
        return level.getChunk(pos).getAttachedOrElse(LINES, Map.of()).getOrDefault(key(pos), 0);
    }

    private static int grade(int line) {
        return line >= 9 && line <= 28 && (line & 7) <= 4 ? line & 7 : 0;
    }

    private static Variety type(int line) {
        return grade(line) == 0 ? Variety.PLAIN : Variety.values()[line >> 3];
    }

    public static int quality(ItemStack stack) { return grade(line(stack)); }
    public static int quality(Level level, BlockPos pos) { return grade(line(level, pos)); }
    public static Variety variety(ItemStack stack) { return type(line(stack)); }
    public static Variety variety(Level level, BlockPos pos) { return type(line(level, pos)); }

    static void select(ItemStack stack, Variety variety, int grade) {
        int value = (variety.ordinal() << 3) | grade;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(KEY, value));
    }

    public static void planted(ServerLevel level, BlockPos pos, ItemStack seed) {
        planted(level,pos,seed,false);
    }

    public static void planted(ServerLevel level, BlockPos pos, ItemStack seed, boolean singleUse) {
        int value = line(seed);
        SeedGenome g = SeedBreeding.read(seed);
        if (singleUse && g != null) {
            g = g.forOneHarvest();
            value = 0;
        }
        SeedBreeding.store(level, pos, g);
        store(level, pos, grade(value) > 0 ? value : 0);
    }

    static void finishGeneration(ServerLevel level,BlockPos root,SeedGenome g) {
        SeedBreeding.store(level,root,g);
        if (g.stable() && g.targetGrade() > 0) {
            store(level,root,((Integer.numberOfTrailingZeros(g.traits()) + 1) << 3) | g.targetGrade());
        }
    }

    static void improveBranch(ServerLevel level, BlockPos pos, int grade) {
        store(level, pos, (Variety.FINE.ordinal() << 3) | Math.clamp(grade, 1, 4));
    }

    public static void clear(ServerLevel level, BlockPos pos) {
        SeedBreeding.store(level, pos, null);
        store(level, pos, 0);
    }

    private static void store(ServerLevel level, BlockPos pos, int value) {
        ChunkAccess chunk = level.getChunk(pos);
        Map<Integer, Integer> old = chunk.getAttachedOrElse(LINES, Map.of());
        int key = key(pos);
        if (old.getOrDefault(key, 0) == value) {
            return;
        }
        Map<Integer, Integer> updated = new HashMap<>(old);
        if (value == 0) {
            updated.remove(key);
        } else {
            updated.put(key, value);
        }
        if (updated.isEmpty()) {
            chunk.removeAttached(LINES);
        } else {
            chunk.setAttached(LINES, updated);
        }
        chunk.setUnsaved(true);
    }

    public static void inherit(ServerLevel level, BlockPos pos, ItemStack stack) {
        int value = line(level, pos);
        if (grade(value) > 0 && SeedBreeding.at(level, pos) == null && plantable(stack)) {
            select(stack, type(value), grade(value));
        }
    }

    /** Only low-grade produce benefits. Never turn a bulk crop into rare ingredients. */
    public static CropQuality harvest(ServerLevel level, BlockPos pos, ItemStack drop, CropQuality grade,
                                      boolean bonemealed, boolean early) {
        int value = line(level, pos);
        int stars = grade(value);
        if (stars == 0 || SeedBreeding.at(level, pos) != null) {
            return grade;
        }
        inherit(level, pos, drop);
        if (grade.level() >= 2 || early || bonemealed) {
            return grade;
        }
        switch (type(value)) {
            case FINE -> {
                if (level.random.nextInt(100) < 2 * stars) {
                    return grade.plusOne();
                }
            }
            case BOUNTIFUL -> {
                if (drop.getCount() < drop.getMaxStackSize() && level.random.nextInt(100) < 3 * stars) {
                    drop.grow(1);
                }
            }
            case HARDY -> {
                BlockState soil = level.getBlockState(pos.below());
                if (grade == CropQuality.NONE && (!(soil.getBlock() instanceof TendedFarmlandBlock)
                    || soil.getValue(TendedFarmlandBlock.FERTILITY) == 0) && level.random.nextInt(100) < 5 * stars) {
                    return CropQuality.ONE_STAR;
                }
            }
            default -> {}
        }
        return grade;
    }
}
