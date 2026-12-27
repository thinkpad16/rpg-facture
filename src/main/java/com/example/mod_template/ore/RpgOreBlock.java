package com.example.mod_template.ore;

import com.example.mod_template.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Multi-face surface-attached RPG ore outcrop (Glow Lichen / Sculk Vein style):
 * up to 6 faces ({@code UP, DOWN, NORTH, SOUTH, EAST, WEST}) can coexist inside the same air block,
 * allowing floor + wall + ceiling faces to meet seamlessly at 90° inside corners as well as flat
 * seams and 90° outside ledges, all linked into one shared 3D fracture minigame.
 */
public final class RpgOreBlock extends BaseEntityBlock implements LiquidBlockContainer {

    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;
    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    public static final BooleanProperty DEPLETED = BooleanProperty.create("depleted");

    private static final Map<Direction, BooleanProperty> FACE_PROPS = new EnumMap<>(Direction.class);
    private static final VoxelShape[] SHAPE_BY_MASK = new VoxelShape[64];
    private static final VoxelShape[] BOULDER_FULL_SHAPES = new VoxelShape[6];
    private static final VoxelShape[] BOULDER_DEPLETED_SHAPES = new VoxelShape[6];

    static {
        FACE_PROPS.put(Direction.UP, UP);
        FACE_PROPS.put(Direction.DOWN, DOWN);
        FACE_PROPS.put(Direction.NORTH, NORTH);
        FACE_PROPS.put(Direction.SOUTH, SOUTH);
        FACE_PROPS.put(Direction.EAST, EAST);
        FACE_PROPS.put(Direction.WEST, WEST);

        VoxelShape[] faceSlabs = new VoxelShape[6];
        for (Direction dir : Direction.values()) {
            // Sleek flush 1.5px hitbox matching the thin mineral crust & low-profile chunks
            faceSlabs[dir.ordinal()] = OreFaceBasis.slabShape(dir, 0.0, 1.5);
            // Chunky 3D single-block boulder/geode hitbox (full vs hollowed crater)
            BOULDER_FULL_SHAPES[dir.ordinal()] = OreFaceBasis.slabShape(dir, 0.4, 7.2);
            BOULDER_DEPLETED_SHAPES[dir.ordinal()] = OreFaceBasis.slabShape(dir, 0.4, 4.2);
        }
        for (int mask = 0; mask < 64; mask++) {
            VoxelShape combined = Shapes.empty();
            for (Direction dir : Direction.values()) {
                if ((mask & (1 << dir.ordinal())) != 0) {
                    combined = Shapes.or(combined, faceSlabs[dir.ordinal()]);
                }
            }
            SHAPE_BY_MASK[mask] = combined.isEmpty() ? faceSlabs[Direction.UP.ordinal()] : combined;
        }
    }

    private final RpgOreTier tier;
    private final boolean regenerating;
    private final boolean singleNode;
    private final MapCodec<RpgOreBlock> codec;

    public RpgOreBlock(RpgOreTier tier, Properties properties) {
        this(tier, false, false, properties);
    }

    public RpgOreBlock(RpgOreTier tier, boolean regenerating, Properties properties) {
        this(tier, regenerating, false, properties);
    }

    public RpgOreBlock(RpgOreTier tier, boolean regenerating, boolean singleNode, Properties properties) {
        super(properties);
        this.tier = tier;
        this.regenerating = regenerating;
        this.singleNode = singleNode;
        this.codec = simpleCodec(props -> new RpgOreBlock(tier, regenerating, singleNode, props));
        registerDefaultState(stateDefinition.any()
            .setValue(UP, false)
            .setValue(DOWN, false)
            .setValue(NORTH, false)
            .setValue(SOUTH, false)
            .setValue(EAST, false)
            .setValue(WEST, false)
            .setValue(DEPLETED, false));
    }

    public RpgOreTier getTier() {
        return tier;
    }

    public boolean isRegenerating() {
        return regenerating;
    }

    public boolean isSingleNode() {
        return singleNode;
    }

    public double fissurePlaneHeight() {
        return singleNode ? OreFaceBasis.BOULDER_FISSURE_PLANE_HEIGHT : OreFaceBasis.FISSURE_PLANE_HEIGHT;
    }

    public static BooleanProperty faceProp(Direction facing) {
        return FACE_PROPS.get(facing);
    }

    public boolean hasFace(BlockState state, Direction facing) {
        return state.hasProperty(faceProp(facing)) && state.getValue(faceProp(facing));
    }

    public BlockState singleFaceState(Direction facing) {
        return defaultBlockState().setValue(faceProp(facing), true);
    }

    public List<Direction> activeFaces(BlockState state) {
        List<Direction> out = new ArrayList<>(6);
        for (Direction dir : Direction.values()) {
            if (hasFace(state, dir)) {
                out.add(dir);
            }
        }
        return out;
    }

    private static int faceMask(BlockState state) {
        int mask = 0;
        for (Direction dir : Direction.values()) {
            if (state.getValue(faceProp(dir))) {
                mask |= (1 << dir.ordinal());
            }
        }
        return mask;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(UP, DOWN, NORTH, SOUTH, EAST, WEST, DEPLETED);
    }

    /**
     * Prevents exploit drops when a supporting stone block underneath/behind the ore is broken,
     * pushed by a piston, blown up, or when a block is broken mid-minigame during an active fracture.
     */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        Entity breaker = params.getOptionalParameter(LootContextParams.THIS_ENTITY);
        ItemStack tool = params.getOptionalParameter(LootContextParams.TOOL);
        if (breaker == null || tool == null || tool.isEmpty() || !tool.is(ItemTags.PICKAXES)) {
            return List.of();
        }
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof RpgOreBlockEntity be
            && be.wasDisruptedWhileActive()) {
            return List.of();
        }
        List<ItemStack> drops = super.getDrops(state, params);
        var grade = singleNode ? com.example.mod_template.mining.OreQuality.STANDARD
            : com.example.mod_template.mining.OreQuality.FRACTURED;
        for (ItemStack d : drops) {
            if (d.is(com.example.mod_template.registry.ModItems.rawFor(tier))
                || d.is(com.example.mod_template.registry.ModItems.coreFor(tier))) {
                com.example.mod_template.mining.OreQuality.write(d, grade);
            }
        }
        return drops;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (singleNode) {
            boolean depleted = state.getValue(DEPLETED);
            for (Direction dir : Direction.values()) {
                if (hasFace(state, dir)) {
                    return depleted ? BOULDER_DEPLETED_SHAPES[dir.ordinal()] : BOULDER_FULL_SHAPES[dir.ordinal()];
                }
            }
            return depleted ? BOULDER_DEPLETED_SHAPES[Direction.UP.ordinal()] : BOULDER_FULL_SHAPES[Direction.UP.ordinal()];
        }
        return SHAPE_BY_MASK[faceMask(state)];
    }

    public static boolean canFaceSurvive(LevelReader level, BlockPos pos, Direction facing) {
        BlockPos supportPos = pos.relative(facing.getOpposite());
        return level.getBlockState(supportPos).isFaceSturdy(level, supportPos, facing);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            if (hasFace(state, dir) && canFaceSurvive(level, pos, dir)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Allows placing another face of the same ore tier inside the same air block
     * (e.g. placing a floor face directly underneath a wall-mounted ore!).
     */
    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        if (singleNode || context.isSecondaryUseActive()) {
            return false;
        }
        if (!context.getItemInHand().is(this.asItem())) {
            return false;
        }
        Direction clicked = context.getClickedFace();
        return !hasFace(state, clicked) && canFaceSurvive(context.getLevel(), context.getClickedPos(), clicked);
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        LevelAccessor level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Direction clickedFace = context.getClickedFace();
        BlockState existing = level.getBlockState(pos);

        if (existing.is(this)) {
            if (!hasFace(existing, clickedFace) && canFaceSurvive(level, pos, clickedFace)) {
                return existing.setValue(faceProp(clickedFace), true);
            }
            // Try any other sturdy unoccupied face inside this block
            for (Direction dir : context.getNearestLookingDirections()) {
                Direction face = dir.getOpposite();
                if (!hasFace(existing, face) && canFaceSurvive(level, pos, face)) {
                    return existing.setValue(faceProp(face), true);
                }
            }
            return null;
        }

        if (!level.getFluidState(pos).isEmpty()) {
            return null;
        }
        if (canFaceSurvive(level, pos, clickedFace)) {
            return defaultBlockState().setValue(faceProp(clickedFace), true);
        }
        for (Direction dir : context.getNearestLookingDirections()) {
            Direction face = dir.getOpposite();
            if (canFaceSurvive(level, pos, face)) {
                return defaultBlockState().setValue(faceProp(face), true);
            }
        }
        return null;
    }

    @Override
    protected BlockState updateShape(
        BlockState state,
        Direction direction,
        BlockState neighborState,
        LevelAccessor level,
        BlockPos pos,
        BlockPos neighborPos
    ) {
        // If support block behind face `direction.getOpposite()` broke, strip only that unsupported face
        Direction affectedFace = direction.getOpposite();
        if (hasFace(state, affectedFace) && !canFaceSurvive(level, pos, affectedFace)) {
            BlockState updated = state.setValue(faceProp(affectedFace), false);
            if (faceMask(updated) == 0) {
                return Blocks.AIR.defaultBlockState();
            }
            return updated;
        }
        return state;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        invalidateNearby(level, pos);
    }

    @Override
    public void playerDestroy(
        Level level,
        Player player,
        BlockPos pos,
        BlockState state,
        @Nullable BlockEntity blockEntity,
        ItemStack tool
    ) {
        if (singleNode && regenerating && !state.getValue(DEPLETED) && level instanceof ServerLevel serverLevel) {
            if (tool.is(ItemTags.PICKAXES) && RpgOreBlockEntity.getPickaxeLevel(tool) >= tier.requiredPickaxeLevel()) {
                super.playerDestroy(level, player, pos, state, blockEntity, tool);
                BlockState depletedState = state.setValue(DEPLETED, true);
                serverLevel.setBlock(pos, depletedState, Block.UPDATE_ALL);
                if (serverLevel.getBlockEntity(pos) instanceof RpgOreBlockEntity newBe) {
                    newBe.harvestRegeneratingSingleNode(serverLevel, pos, state, tool,
                        player instanceof net.minecraft.server.level.ServerPlayer sp ? sp : null);
                }
                return;
            }
        }
        if (singleNode && !regenerating && level instanceof ServerLevel serverLevel
            && player instanceof net.minecraft.server.level.ServerPlayer sp
            && tool.is(ItemTags.PICKAXES) && RpgOreBlockEntity.getPickaxeLevel(tool) >= tier.requiredPickaxeLevel()) {
            com.example.mod_template.profession.ProfessionXp.awardMining(sp, tier, false,
                com.example.mod_template.profession.ProfessionXp.singleNodeMining(tier.ordinal()));
            com.example.mod_template.profession.Deed.MINED.done(sp);
        }
        super.playerDestroy(level, player, pos, state, blockEntity, tool);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (singleNode) {
            super.onRemove(state, level, pos, newState, movedByPiston);
            return;
        }
        List<Direction> removedFaces = new ArrayList<>(6);
        for (Direction dir : Direction.values()) {
            boolean hadFace = hasFace(state, dir);
            boolean stillHasFace = newState.is(this) && hasFace(newState, dir);
            if (hadFace && !stillHasFace) {
                removedFaces.add(dir);
            }
        }
        if (!removedFaces.isEmpty() && level instanceof ServerLevel serverLevel && !RpgOreBlockEntity.isInternalShattering()) {
            RpgOreBlockEntity.handleVeinDisruption(serverLevel, pos, removedFaces, tier, regenerating);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
        invalidateNearby(level, pos);
    }

    private void invalidateNearby(Level level, BlockPos center) {
        // Invalidate 3x3x3 neighborhood so flat neighbors, inside corners, and outside wraps refresh immediately
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos p = center.offset(dx, dy, dz);
                    if (level.getBlockEntity(p) instanceof RpgOreBlockEntity be) {
                        be.invalidateClusterCache();
                    }
                }
            }
        }
    }

    /**
     * Any flowing or placed fluid (water, lava, etc.) cleanly washes away/dissolves the ore block
     * without leaving air pockets and without dropping any ore.
     */
    @Override
    public boolean canPlaceLiquid(@Nullable Player player, BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        return true;
    }

    @Override
    public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluidState) {
        if (!level.isClientSide()) {
            level.setBlock(pos, fluidState.createLegacyBlock(), Block.UPDATE_ALL);
            if (fluidState.is(FluidTags.LAVA)) {
                level.playSound(null, pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.35f, 1.35f);
            } else {
                level.playSound(null, pos, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 0.35f, 1.2f);
            }
        }
        return true;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        BlockState out = defaultBlockState().setValue(DEPLETED, state.getValue(DEPLETED));
        for (Direction dir : Direction.values()) {
            if (hasFace(state, dir)) {
                out = out.setValue(faceProp(rotation.rotate(dir)), true);
            }
        }
        return out;
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        BlockState out = defaultBlockState().setValue(DEPLETED, state.getValue(DEPLETED));
        for (Direction dir : Direction.values()) {
            if (hasFace(state, dir)) {
                out = out.setValue(faceProp(mirror.mirror(dir)), true);
            }
        }
        return out;
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RpgOreBlockEntity(pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return createTickerHelper(type, ModBlockEntities.RPG_ORE, RpgOreBlockEntity::clientTick);
        }
        return createTickerHelper(type, ModBlockEntities.RPG_ORE, RpgOreBlockEntity::serverTick);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(
            "tooltip.mod_template.tier_badge",
            tier.romanNumeral(),
            Component.translatable("tier.mod_template.pickaxe." + tier.requiredPickaxeLevel())
        ).withStyle(ChatFormatting.GRAY));
        if (regenerating) {
            tooltip.add(Component.translatable(
                "tooltip.mod_template.regenerating_info",
                tier.regenCooldownTicks() / 20
            ).withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.mod_template.ore." + tier.id()).withStyle(ChatFormatting.GRAY));
        }
        if (!singleNode) {
            tooltip.add(Component.translatable("tooltip.mod_template.connect_hint").withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("tooltip.mod_template.minigame_hint").withStyle(ChatFormatting.GRAY));
        }
    }
}
