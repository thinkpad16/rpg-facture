package com.example.mod_template.forge;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Large 2-block-long Medieval Blacksmith's Forge Anvil ({@code mod_template:forge_anvil}).
 * Spans {@link AnvilPart#BACK} (heel, broad flat steel working face & rear flared foot)
 * and {@link AnvilPart#FRONT} (front working shoulder, cutting step & sleek 4-step medieval horn)
 * along {@link #FACING} (the direction the horn points).
 */
public final class ForgeAnvilBlock extends HorizontalDirectionalBlock implements net.minecraft.world.level.block.EntityBlock {

    public enum AnvilPart implements StringRepresentable {
        BACK("back"),
        FRONT("front");

        private final String serializedName;

        AnvilPart(String serializedName) {
            this.serializedName = serializedName;
        }

        @Override
        public String getSerializedName() {
            return serializedName;
        }
    }

    public static final MapCodec<ForgeAnvilBlock> CODEC = simpleCodec(ForgeAnvilBlock::new);
    public static final EnumProperty<AnvilPart> PART = EnumProperty.create("part", AnvilPart.class);

    private static final Map<Direction, VoxelShape> BACK_SHAPES = new EnumMap<>(Direction.class);
    private static final Map<Direction, VoxelShape> FRONT_SHAPES = new EnumMap<>(Direction.class);

    static {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BACK_SHAPES.put(dir, Shapes.or(
                rotBox(dir, 2.0, 0.0, 8.0, 14.0, 2.5, 16.0),
                rotBox(dir, 3.4, 2.5, 9.2, 12.6, 3.5, 16.0),
                rotBox(dir, 4.8, 3.5, 10.4, 11.2, 10.5, 16.0),
                rotBox(dir, 3.6, 10.5, 8.5, 12.4, 11.5, 16.0),
                rotBox(dir, 3.0, 11.5, 7.5, 13.0, 16.0, 16.0),
                rotBox(dir, 4.6, 11.5, 4.8, 11.4, 12.5, 7.5),
                rotBox(dir, 3.6, 12.5, 2.5, 12.4, 16.0, 7.5)
            ));
            FRONT_SHAPES.put(dir, Shapes.or(
                rotBox(dir, 2.0, 0.0, 0.0, 14.0, 2.5, 5.5),
                rotBox(dir, 3.4, 2.5, 0.0, 12.6, 3.5, 4.3),
                rotBox(dir, 4.8, 3.5, 0.0, 11.2, 10.5, 3.1),
                rotBox(dir, 3.6, 10.5, 0.0, 12.4, 11.5, 4.4),
                rotBox(dir, 3.0, 11.5, 0.0, 13.0, 16.0, 5.0),
                rotBox(dir, 4.4, 12.4, 5.0, 11.6, 16.0, 9.5),
                rotBox(dir, 6.0, 13.8, 9.5, 10.0, 16.0, 13.6)
            ));
        }
    }

    public ForgeAnvilBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
            .setValue(FACING, Direction.SOUTH)
            .setValue(PART, AnvilPart.BACK));
    }

    /** Rotates a SOUTH-oriented (y=0) box matching our blockstate Y rotations: SOUTH=0, WEST=90, NORTH=180, EAST=270. */
    private static VoxelShape rotBox(Direction facing, double x0, double y0, double z0, double x1, double y1, double z1) {
        return switch (facing) {
            case WEST  -> Block.box(16.0 - z1, y0, x0, 16.0 - z0, y1, x1);
            case NORTH -> Block.box(16.0 - x1, y0, 16.0 - z1, 16.0 - x0, y1, 16.0 - z0);
            case EAST  -> Block.box(z0, y0, 16.0 - x1, z1, y1, 16.0 - x0);
            default    -> Block.box(x0, y0, z0, x1, y1, z1);
        };
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }

    /** Returns the position of the paired half for any placed {@code ForgeAnvilBlock}. */
    public static BlockPos pairedPos(BlockPos pos, BlockState state) {
        Direction hornDir = state.getValue(FACING);
        return state.getValue(PART) == AnvilPart.BACK ? pos.relative(hornDir) : pos.relative(hornDir.getOpposite());
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Direction look = context.getHorizontalDirection();
        // Prefer broad side facing the player with horn extending cleanly to the right (fallback left if right is blocked)
        Direction right = look.getClockWise();
        Direction left = look.getCounterClockWise();
        if (canPlaceFrontAt(level, pos.relative(right), context)) {
            return defaultBlockState().setValue(FACING, right).setValue(PART, AnvilPart.BACK);
        }
        if (canPlaceFrontAt(level, pos.relative(left), context)) {
            return defaultBlockState().setValue(FACING, left).setValue(PART, AnvilPart.BACK);
        }
        if (canPlaceFrontAt(level, pos.relative(look), context)) {
            return defaultBlockState().setValue(FACING, look).setValue(PART, AnvilPart.BACK);
        }
        return null;
    }

    private static boolean canPlaceFrontAt(Level level, BlockPos frontPos, BlockPlaceContext context) {
        return level.getWorldBorder().isWithinBounds(frontPos)
            && level.getBlockState(frontPos).canBeReplaced(context);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && state.getValue(PART) == AnvilPart.BACK) {
            Direction hornDir = state.getValue(FACING);
            BlockPos frontPos = pos.relative(hornDir);
            level.setBlock(
                frontPos,
                state.setValue(PART, AnvilPart.FRONT),
                Block.UPDATE_ALL
            );
        }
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
        Direction expected = state.getValue(PART) == AnvilPart.BACK
            ? state.getValue(FACING)
            : state.getValue(FACING).getOpposite();
        if (direction == expected) {
            if (!neighborState.is(this)
                || neighborState.getValue(PART) == state.getValue(PART)
                || neighborState.getValue(FACING) != state.getValue(FACING)) {
                return Blocks.AIR.defaultBlockState();
            }
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos otherPos = pairedPos(pos, state);
        BlockState otherState = level.getBlockState(otherPos);
        if (otherState.is(this) && otherState.getValue(PART) != state.getValue(PART)) {
            if (!level.isClientSide) {
                if (state.getValue(PART) == AnvilPart.FRONT && !player.isCreative() && player.hasCorrectToolForDrops(otherState)) {
                    Block.dropResources(otherState, level, otherPos, null, player, player.getMainHandItem());
                }
                level.setBlock(
                    otherPos,
                    Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS
                );
                level.levelEvent(player, 2001, otherPos, Block.getId(otherState));
            } else {
                level.setBlock(
                    otherPos,
                    Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS
                );
                level.addDestroyBlockEffect(otherPos, otherState);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Direction facing = state.getValue(FACING);
        return state.getValue(PART) == AnvilPart.FRONT
            ? FRONT_SHAPES.getOrDefault(facing, FRONT_SHAPES.get(Direction.SOUTH))
            : BACK_SHAPES.getOrDefault(facing, BACK_SHAPES.get(Direction.SOUTH));
    }

    /** The half that keeps what lies on the anvil. */
    public static BlockPos workPos(BlockPos pos, BlockState state) {
        return state.getValue(PART) == AnvilPart.BACK ? pos : pairedPos(pos, state);
    }

    @Override
    @Nullable
    public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == AnvilPart.BACK ? new ForgeAnvilBlockEntity(pos, state) : null;
    }

    /**
     * Intercepts {@code Shift+RMB} on {@link ForgeAnvilBlock} via {@code UseBlockCallback} before vanilla's
     * {@code isSecondaryUseActive()} check skips {@link #useItemOn} — so Hammer Force/Balance calibration, design
     * cycling, and Shift+RMB full-stack laying work reliably in real gameplay!
     */
    public static net.minecraft.world.InteractionResult handleSneakUse(Player player, Level level,
                                                                       net.minecraft.world.InteractionHand hand,
                                                                       net.minecraft.world.phys.BlockHitResult hit) {
        if (!player.isSecondaryUseActive() || player.isSpectator()) {
            return net.minecraft.world.InteractionResult.PASS;
        }
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ForgeAnvilBlock anvilBlock)) {
            return net.minecraft.world.InteractionResult.PASS;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (stack.isEmpty()) {
            return net.minecraft.world.InteractionResult.PASS;
        }
        net.minecraft.world.ItemInteractionResult res = anvilBlock.useItemOn(stack, state, level, pos, player, hand, hit);
        return res.consumesAction() ? net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide)
            : net.minecraft.world.InteractionResult.PASS;
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                                  Player player, net.minecraft.world.InteractionHand hand,
                                                                  net.minecraft.world.phys.BlockHitResult hit) {
        BlockPos work = workPos(pos, state);
        if (!(level.getBlockEntity(work) instanceof ForgeAnvilBlockEntity anvil)) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!ForgeMetalLogic.isWithinReach(player, hit, 0.45)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.mod_template.forge.too_far").withStyle(ChatFormatting.YELLOW), true);
            }
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (com.example.mod_template.jeweler.GemLink.isCut(stack)) {
            if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp) {
                com.example.mod_template.smith.SmithWorld.inlay(sp, hand, stack, work);
            }
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return com.example.mod_template.smith.AnvilWork.use(stack, level, work, player, hand, anvil, state.getValue(PART));
    }

    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                                                   net.minecraft.world.phys.BlockHitResult hit) {
        BlockPos work = workPos(pos, state);
        if (level.getBlockEntity(work) instanceof ForgeAnvilBlockEntity anvil) {
            if (!ForgeMetalLogic.isWithinReach(player, hit, 0.45)) {
                if (!level.isClientSide) {
                    player.displayClientMessage(Component.translatable("message.mod_template.forge.too_far").withStyle(ChatFormatting.YELLOW), true);
                }
                return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
            }
            com.example.mod_template.smith.AnvilWork.takeBack(level, work, player, anvil, hit);
            return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
        }
        return net.minecraft.world.InteractionResult.PASS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil) {
            anvil.dropContents(level, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /** Local (rendererX, rendererZ) coordinates matching {@code ForgeAnvilRenderer.SIDE_SLOTS} for hot-metal smoke and exact click-picking. */
    public static final float[][] SIDE_SMOKE_XZ = {
        {-0.172f, -0.190f}, {0.172f, -0.190f},
        {-0.205f, 0.055f}, {0.205f, 0.055f},
        {-0.212f, 0.275f}, {0.212f, 0.275f},
        {-0.215f, 0.490f}, {0.215f, 0.490f},
        {-0.215f, 0.690f}, {0.215f, 0.690f}
    };

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, net.minecraft.util.RandomSource random) {
        if (state.getValue(PART) != AnvilPart.BACK
            || !(level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil)) {
            return;
        }
        long now = level.getGameTime();
        float workTemp = ForgeMetalLogic.readStackTemperature(anvil.work(), now);
        double along;
        double across;
        float temp;
        if (workTemp >= 460.0f) {
            along = 0.14 + random.nextDouble() * 0.56;
            across = (random.nextDouble() - 0.5) * 0.28;
            temp = workTemp;
        } else {
            // Match ForgeAnvilRenderer: a single gear item sits at the centre; other piles occupy SIDE_SMOKE_XZ.
            List<ItemStack> mats = anvil.materials();
            int centerIdx = -1;
            if (anvil.work().isEmpty()) {
                for (int i = 0; i < mats.size(); i++) {
                    ItemStack m = mats.get(i);
                    if (m.getCount() == 1 && m.isDamageableItem()) {
                        centerIdx = i;
                        break;
                    }
                }
            }
            float hotTemp = 0f;
            int hotCount = 0;
            int chosenSlot = -1;
            int slotIdx = 0;
            for (int i = 0; i < mats.size(); i++) {
                ItemStack m = mats.get(i);
                if (m.isEmpty()) {
                    continue;
                }
                int thisSlot = i == centerIdx ? -2 : slotIdx++;
                float mt = ForgeMetalLogic.readStackTemperature(m, now);
                if (mt >= 460.0f) {
                    hotCount++;
                    if (random.nextInt(hotCount) == 0) {
                        hotTemp = mt;
                        chosenSlot = thisSlot;
                    }
                }
            }
            if (hotCount == 0) {
                return;
            }
            temp = hotTemp;
            if (chosenSlot == -2) {
                along = 0.22 + random.nextDouble() * 0.40;
                across = (random.nextDouble() - 0.5) * 0.24;
            } else {
                float[] xz = SIDE_SMOKE_XZ[Math.min(chosenSlot, SIDE_SMOKE_XZ.length - 1)];
                // horn.getClockWise() points toward the smith (-rendererX).
                across = -xz[0] + (random.nextDouble() - 0.5) * 0.10;
                along = xz[1] + (random.nextDouble() - 0.5) * 0.12;
            }
        }
        Direction horn = state.getValue(FACING);
        double px = pos.getX() + 0.5 + horn.getStepX() * along + horn.getClockWise().getStepX() * across;
        double pz = pos.getZ() + 0.5 + horn.getStepZ() * along + horn.getClockWise().getStepZ() * across;
        double py = pos.getY() + 1.07;
        if (random.nextFloat() < 0.45f) {
            boolean scorched = workTemp >= 460.0f && com.example.mod_template.smith.ForgeWork.scorch(anvil.work())
                >= com.example.mod_template.smith.ForgeWork.SCORCH_BURNT;
            level.addParticle(scorched ? net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE
                : net.minecraft.core.particles.ParticleTypes.SMOKE, px, py, pz, 0.0, 0.014, 0.0);
        }
        if (temp >= 820.0f && random.nextFloat() < 0.28f) {
            ForgeFlame fl = com.example.mod_template.smith.ForgeWork.isBlank(anvil.work())
                ? com.example.mod_template.smith.ForgeWork.heatedFlame(anvil.work()) : ForgeFlame.COAL;
            level.addParticle(fl == ForgeFlame.COAL ? net.minecraft.core.particles.ParticleTypes.SMALL_FLAME : fl.smallParticle(),
                px, py + 0.02, pz, 0.0, 0.015, 0.0);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.forge_anvil").withStyle(ChatFormatting.GRAY));
    }
}
