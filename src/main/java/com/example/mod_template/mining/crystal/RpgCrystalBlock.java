package com.example.mod_template.mining.crystal;

import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.ore.RpgOreBlockEntity;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.registry.ModBlockEntities;
import com.example.mod_template.registry.ModItems;
import com.mojang.serialization.MapCodec;
import java.util.Collections;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * 3D Blockbench-authored wild cave crystal cluster ({@code mod_template:<tier>_crystal}) growing in 3 natural sizes
 * (1 = solo spire, 2 = twin cluster, 3 = grand geode) on cave floors, walls, and ceilings.
 * <p>
 * Hosts an embedded 3D in-crystal fracture minigame via {@link RpgCrystalBlockEntity} directly on the crystal spire
 * surfaces (zero 2D popup bars!). Striking the glowing fracture band with a pickaxe (LMB or RMB) cleanly harvests
 * {@code ★–★★★★} starred gem cores &amp; raw minerals; miss-clicks echo through the cave, summoning ore-tier Crystal
 * Zombies / Skeletons and waking disguised Crystal Spiders!
 */
public final class RpgCrystalBlock extends Block implements EntityBlock {

    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final IntegerProperty SIZE = IntegerProperty.create("size", 1, 3);

    private static final VoxelShape SHAPE_UP = Block.box(3.0, 0.0, 3.0, 13.0, 15.0, 13.0);
    private static final VoxelShape SHAPE_DOWN = Block.box(3.0, 1.0, 3.0, 13.0, 16.0, 13.0);
    private static final VoxelShape SHAPE_NORTH = Block.box(3.0, 3.0, 1.0, 13.0, 13.0, 16.0);
    private static final VoxelShape SHAPE_SOUTH = Block.box(3.0, 3.0, 0.0, 13.0, 13.0, 15.0);
    private static final VoxelShape SHAPE_EAST = Block.box(0.0, 3.0, 3.0, 15.0, 13.0, 13.0);
    private static final VoxelShape SHAPE_WEST = Block.box(1.0, 3.0, 3.0, 16.0, 13.0, 13.0);

    private final RpgOreTier tier;
    private final MapCodec<RpgCrystalBlock> codec;

    public RpgCrystalBlock(RpgOreTier tier, Properties properties) {
        super(properties);
        this.tier = tier;
        this.codec = simpleCodec(p -> new RpgCrystalBlock(tier, p));
        registerDefaultState(stateDefinition.any()
            .setValue(FACING, Direction.UP)
            .setValue(SIZE, 3));
    }

    public RpgOreTier getTier() {
        return tier;
    }

    @Override
    protected MapCodec<RpgCrystalBlock> codec() {
        return codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SIZE);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RpgCrystalBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlockEntities.RPG_CRYSTAL) {
            return null;
        }
        @SuppressWarnings("unchecked")
        BlockEntityTicker<T> ticker = level.isClientSide
            ? (BlockEntityTicker<T>) (BlockEntityTicker<RpgCrystalBlockEntity>) RpgCrystalBlockEntity::clientTick
            : (BlockEntityTicker<T>) (BlockEntityTicker<RpgCrystalBlockEntity>) RpgCrystalBlockEntity::serverTick;
        return ticker;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction face = ctx.getClickedFace();
        int sz = ctx.getPlayer() != null && ctx.getPlayer().isShiftKeyDown() ? 1 : 3;
        BlockState candidate = defaultBlockState().setValue(FACING, face).setValue(SIZE, sz);
        return candidate.canSurvive(ctx.getLevel(), ctx.getClickedPos()) ? candidate : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction face = state.getValue(FACING);
        BlockPos support = pos.relative(face.getOpposite());
        return level.getBlockState(support).isFaceSturdy(level, support, face);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState nbState,
                                     LevelAccessor level, BlockPos pos, BlockPos nbPos) {
        if (dir == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, dir, nbState, level, pos, nbPos);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case DOWN -> SHAPE_DOWN;
            case NORTH -> SHAPE_NORTH;
            case SOUTH -> SHAPE_SOUTH;
            case EAST -> SHAPE_EAST;
            case WEST -> SHAPE_WEST;
            default -> SHAPE_UP;
        };
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rot) {
        return state.setValue(FACING, rot.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        // Pickaxe strikes are handled via exact 3D spire raycasting in CrystalMinigameClientHandler -> CrystalStrikePayload
        if (stack.is(ItemTags.PICKAXES) && !player.isShiftKeyDown()) {
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        // Brute-force Shift-breaking without the in-crystal fracture minigame yields only 1x FRACTURED ★ raw ore!
        ItemStack tool = builder.getOptionalParameter(LootContextParams.TOOL);
        if (tool == null || !tool.is(ItemTags.PICKAXES) || RpgOreBlockEntity.getPickaxeLevel(tool) < tier.requiredPickaxeLevel()) {
            return Collections.emptyList();
        }
        ItemStack raw = new ItemStack(ModItems.rawFor(tier), 1);
        OreQuality.write(raw, OreQuality.FRACTURED);
        return List.of(raw);
    }

    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                              @Nullable BlockEntity be, ItemStack tool) {
        super.playerDestroy(level, player, pos, state, be, tool);
        if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
            wakeNearbySpiders(sl, pos, sp);
        }
    }

    /** Wakes any disguised Crystal Spiders hiding within 4.5 blocks when a Miner harvests, misses, or breaks a crystal! */
    public static void wakeNearbySpiders(ServerLevel level, BlockPos pos, @Nullable Player target) {
        var box = new net.minecraft.world.phys.AABB(pos).inflate(4.5);
        for (var entity : level.getEntitiesOfClass(CrystalSpiderEntity.class, box)) {
            if (entity.isDisguised()) {
                entity.wakeUp(target);
            }
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(8) == 0) {
            int rgb = tierColorRgb(tier);
            Vector3f c = new Vector3f(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f);
            level.addParticle(new DustParticleOptions(c, 0.60f),
                pos.getX() + 0.25 + random.nextDouble() * 0.5,
                pos.getY() + 0.25 + random.nextDouble() * 0.55,
                pos.getZ() + 0.25 + random.nextDouble() * 0.5,
                0.0, 0.015, 0.0);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.rpg_crystal").withStyle(ChatFormatting.GRAY));
    }

    public static int tierColorRgb(RpgOreTier tier) {
        return switch (tier) {
            case SUNBRASS -> 0xFFD048;
            case GLACITE -> 0x62E6FF;
            case VERDANTITE -> 0x56EB8D;
            case ASTRALITE -> 0xC682FF;
            case DRACONITE -> 0xFF5630;
        };
    }
}
