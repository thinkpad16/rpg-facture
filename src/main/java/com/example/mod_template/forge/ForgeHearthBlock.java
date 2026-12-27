package com.example.mod_template.forge;

import com.example.mod_template.registry.ModSounds;
import com.example.mod_template.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Monumental 3x3x2 Real-Life-Scale Medieval Blacksmith's Forge Hearth ({@code mod_template:forge_hearth}):
 * 2-block-wide stone masonry pedestal with vaulted charcoal alcove, cavernous sunken coal firepot,
 * warm refractory firebrick mouth, grand 4-tier tapered chimney hood & tall hollow flue (3 blocks tall),
 * plus a dedicated full-block giant wooden & leather blacksmith bellows wing on the right side.
 */
public final class ForgeHearthBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public enum HearthPart implements StringRepresentable {
        X0_Y0_Z0(0, 0, 0, "x0_y0_z0"),
        X0_Y0_Z1(0, 0, 1, "x0_y0_z1"),
        X0_Y1_Z0(0, 1, 0, "x0_y1_z0"),
        X0_Y1_Z1(0, 1, 1, "x0_y1_z1"),
        X0_Y2_Z0(0, 2, 0, "x0_y2_z0"),
        X0_Y2_Z1(0, 2, 1, "x0_y2_z1"),
        X1_Y0_Z0(1, 0, 0, "x1_y0_z0"),
        X1_Y0_Z1(1, 0, 1, "x1_y0_z1"),
        X1_Y1_Z0(1, 1, 0, "x1_y1_z0"),
        X1_Y1_Z1(1, 1, 1, "x1_y1_z1"),
        X1_Y2_Z0(1, 2, 0, "x1_y2_z0"),
        X1_Y2_Z1(1, 2, 1, "x1_y2_z1"),
        X2_Y0_Z0(2, 0, 0, "x2_y0_z0"),
        X2_Y0_Z1(2, 0, 1, "x2_y0_z1"),
        X2_Y1_Z0(2, 1, 0, "x2_y1_z0"),
        X2_Y1_Z1(2, 1, 1, "x2_y1_z1"),
        X2_Y2_Z0(2, 2, 0, "x2_y2_z0"),
        X2_Y2_Z1(2, 2, 1, "x2_y2_z1");

        private final int ix;
        private final int iy;
        private final int iz;
        private final String serializedName;

        HearthPart(int ix, int iy, int iz, String serializedName) {
            this.ix = ix;
            this.iy = iy;
            this.iz = iz;
            this.serializedName = serializedName;
        }

        public int ix() { return ix; }
        public int iy() { return iy; }
        public int iz() { return iz; }

        public boolean isController() {
            return ix == 0 && iy == 0 && iz == 0;
        }

        public boolean isBellowsSide() {
            return ix == 2;
        }

        public boolean isFuelAlcove() {
            return iy == 0 && ix <= 1;
        }

        public boolean isFirepot() {
            return iy == 1 && ix <= 1;
        }

        /** Upper hearth body (firepot + stone brow/hood directly above it): accepts elemental flame blocks &amp; Shift+RMB reset. */
        public boolean isUpperHearth() {
            return iy >= 1 && ix <= 1;
        }

        @Override
        public String getSerializedName() {
            return serializedName;
        }
    }

    public static final MapCodec<ForgeHearthBlock> CODEC = simpleCodec(ForgeHearthBlock::new);
    public static final EnumProperty<HearthPart> PART = EnumProperty.create("part", HearthPart.class);
    public static final IntegerProperty HEAT_STAGE = IntegerProperty.create("heat", 0, 4);

    /** Preferred placement anchor order: front-center first (natural placement in front of walls!), then fallbacks. */
    private static final HearthPart[] PLACEMENT_ANCHORS = new HearthPart[] {
        HearthPart.X1_Y0_Z1,
        HearthPart.X1_Y0_Z0,
        HearthPart.X0_Y0_Z1,
        HearthPart.X0_Y0_Z0
    };

    private static final Map<HearthPart, Map<Direction, VoxelShape>> SHAPES = new EnumMap<>(HearthPart.class);

    static {
        for (HearthPart part : HearthPart.values()) {
            SHAPES.put(part, new EnumMap<>(Direction.class));
        }
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            // Bottom row (Y=0): massive stone piers + vaulted alcove + bellows oak trestle
            SHAPES.get(HearthPart.X0_Y0_Z0).put(dir, rotBox(dir, 0.0, 0.0, 0.0, 16.0, 16.0, 16.0));
            SHAPES.get(HearthPart.X1_Y0_Z0).put(dir, rotBox(dir, 0.0, 0.0, 0.0, 16.0, 16.0, 16.0));
            SHAPES.get(HearthPart.X0_Y0_Z1).put(dir, rotBox(dir, 0.0, 0.0, 0.0, 16.0, 16.0, 12.0));
            SHAPES.get(HearthPart.X1_Y0_Z1).put(dir, rotBox(dir, 0.0, 0.0, 0.0, 16.0, 16.0, 12.0));
            SHAPES.get(HearthPart.X2_Y0_Z0).put(dir, rotBox(dir, 0.0, 0.0, 7.0, 15.0, 16.0, 16.0));
            SHAPES.get(HearthPart.X2_Y0_Z1).put(dir, rotBox(dir, 0.0, 0.0, 0.0, 15.0, 16.0, 7.0));

            // Middle row (Y=1): waist-high hearth deck, cavernous glowing coal firepot, open mouth + giant leather bellows!
            SHAPES.get(HearthPart.X0_Y1_Z0).put(dir, Shapes.or(
                rotBox(dir, 0.0, 0.0, 0.0, 16.0, 4.5, 16.0),
                rotBox(dir, 0.0, 4.5, 0.0, 16.0, 13.0, 10.0),
                rotBox(dir, 0.0, 13.0, 0.0, 16.0, 16.0, 16.0)
            ));
            SHAPES.get(HearthPart.X1_Y1_Z0).put(dir, Shapes.or(
                rotBox(dir, 0.0, 0.0, 0.0, 16.0, 4.5, 16.0),
                rotBox(dir, 0.0, 4.5, 0.0, 16.0, 13.0, 10.0),
                rotBox(dir, 0.0, 13.0, 0.0, 16.0, 16.0, 16.0)
            ));
            SHAPES.get(HearthPart.X0_Y1_Z1).put(dir, Shapes.or(
                rotBox(dir, 0.0, 0.0, 0.0, 16.0, 4.5, 12.0),
                rotBox(dir, 0.5, 3.5, 8.5, 3.0, 13.0, 11.0),
                rotBox(dir, 0.0, 13.0, 0.0, 16.0, 16.0, 12.0)
            ));
            SHAPES.get(HearthPart.X1_Y1_Z1).put(dir, Shapes.or(
                rotBox(dir, 0.0, 0.0, 0.0, 16.0, 4.5, 12.0),
                rotBox(dir, 13.0, 3.5, 8.5, 15.5, 13.0, 11.0),
                rotBox(dir, 0.0, 13.0, 0.0, 16.0, 16.0, 12.0)
            ));
            SHAPES.get(HearthPart.X2_Y1_Z0).put(dir, rotBox(dir, 0.0, 0.0, 8.0, 16.0, 16.0, 16.0));
            SHAPES.get(HearthPart.X2_Y1_Z1).put(dir, rotBox(dir, 0.0, 0.0, 0.0, 16.0, 16.0, 6.5));

            // Top row (Y=2): grand tapered hood, tall centered square chimney flue + overhead bellows rocker lever!
            SHAPES.get(HearthPart.X0_Y2_Z0).put(dir, Shapes.or(
                rotBox(dir, 1.0, 0.0, 0.0, 16.0, 8.5, 16.0),
                rotBox(dir, 8.0, 8.5, 1.0, 16.0, 16.0, 16.0)
            ));
            SHAPES.get(HearthPart.X1_Y2_Z0).put(dir, Shapes.or(
                rotBox(dir, 0.0, 0.0, 0.0, 15.0, 8.5, 16.0),
                rotBox(dir, 0.0, 8.5, 1.0, 8.0, 16.0, 16.0)
            ));
            SHAPES.get(HearthPart.X0_Y2_Z1).put(dir, rotBox(dir, 1.0, 0.0, 0.0, 16.0, 8.5, 10.0));
            SHAPES.get(HearthPart.X1_Y2_Z1).put(dir, rotBox(dir, 0.0, 0.0, 0.0, 15.0, 8.5, 10.0));
            SHAPES.get(HearthPart.X2_Y2_Z0).put(dir, rotBox(dir, 0.0, 0.0, 12.5, 16.0, 5.5, 16.0));
            SHAPES.get(HearthPart.X2_Y2_Z1).put(dir, rotBox(dir, 0.0, 0.0, 0.0, 16.0, 5.5, 2.5));
        }
    }

    public ForgeHearthBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
            .setValue(FACING, Direction.SOUTH)
            .setValue(PART, HearthPart.X0_Y0_Z0)
            .setValue(HEAT_STAGE, 0));
    }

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
        builder.add(FACING, PART, HEAT_STAGE);
    }

    /** Computes the {@link HearthPart#X0_Y0_Z0} controller origin from any of the 18 forge cells. */
    public static BlockPos originPos(BlockPos pos, BlockState state) {
        HearthPart part = state.getValue(PART);
        return ForgeMetalLogic.hearthOriginFrom(pos, state.getValue(FACING), part.ix(), part.iy(), part.iz());
    }

    /** Computes the world position of a specific {@link HearthPart} given the {@code X0_Y0_Z0} origin and facing. */
    public static BlockPos partPos(BlockPos origin, Direction facing, HearthPart part) {
        return ForgeMetalLogic.hearthPartPos(origin, facing, part.ix(), part.iy(), part.iz());
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos clickedPos = context.getClickedPos();
        Direction facing = context.getHorizontalDirection().getOpposite();
        for (HearthPart anchor : PLACEMENT_ANCHORS) {
            BlockPos origin = ForgeMetalLogic.hearthOriginFrom(clickedPos, facing, anchor.ix(), anchor.iy(), anchor.iz());
            if (canFitAllParts(level, origin, facing, context)) {
                return defaultBlockState()
                    .setValue(FACING, facing)
                    .setValue(PART, anchor)
                    .setValue(HEAT_STAGE, 0);
            }
        }
        return null;
    }

    private static boolean canFitAllParts(Level level, BlockPos origin, Direction facing, BlockPlaceContext context) {
        for (HearthPart part : HearthPart.values()) {
            BlockPos checkPos = partPos(origin, facing, part);
            if (!level.getWorldBorder().isWithinBounds(checkPos)
                || !level.getBlockState(checkPos).canBeReplaced(context)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide) {
            Direction facing = state.getValue(FACING);
            HearthPart placedPart = state.getValue(PART);
            BlockPos origin = originPos(pos, state);
            for (HearthPart part : HearthPart.values()) {
                if (part != placedPart) {
                    level.setBlock(
                        partPos(origin, facing, part),
                        state.setValue(PART, part).setValue(HEAT_STAGE, 0),
                        Block.UPDATE_ALL
                    );
                }
            }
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
        Direction facing = state.getValue(FACING);
        BlockPos origin = originPos(pos, state);
        for (HearthPart part : HearthPart.values()) {
            BlockPos expectedPos = partPos(origin, facing, part);
            if (expectedPos.equals(neighborPos)) {
                if (!neighborState.is(this)
                    || neighborState.getValue(PART) != part
                    || neighborState.getValue(FACING) != facing) {
                    return Blocks.AIR.defaultBlockState();
                }
            }
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        Direction facing = state.getValue(FACING);
        BlockPos origin = originPos(pos, state);
        if (!level.isClientSide) {
            BlockState originState = level.getBlockState(origin);
            if (!state.getValue(PART).isController()
                && originState.is(this)
                && !player.isCreative()
                && player.hasCorrectToolForDrops(originState)) {
                Block.dropResources(originState, level, origin, level.getBlockEntity(origin), player, player.getMainHandItem());
            }
        }
        for (HearthPart part : HearthPart.values()) {
            BlockPos p = partPos(origin, facing, part);
            if (!p.equals(pos)) {
                BlockState s = level.getBlockState(p);
                if (s.is(this) && s.getValue(PART) == part && s.getValue(FACING) == facing) {
                    level.setBlock(
                        p,
                        Blocks.AIR.defaultBlockState(),
                        Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS
                    );
                    if (!level.isClientSide) {
                        level.levelEvent(player, 2001, p, Block.getId(s));
                    } else {
                        level.addDestroyBlockEffect(p, s);
                    }
                }
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide && !state.is(newState.getBlock()) && state.getValue(PART).isController()) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof ForgeHearthBlockEntity hearth) {
                hearth.dropAllWorkpieces(level, pos);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Nullable
    public static ForgeHearthBlockEntity findController(Level level, BlockPos pos, BlockState state) {
        BlockPos origin = originPos(pos, state);
        return level.getBlockEntity(origin) instanceof ForgeHearthBlockEntity hearth ? hearth : null;
    }

    /**
     * Intercepts {@code Shift+RMB} on {@link ForgeHearthBlock} via {@code UseBlockCallback} before vanilla's
     * {@code isSecondaryUseActive()} check skips {@link #useItemOn} (so Shift+RMB Coal reset works reliably and
     * sneaking with an infusion/coal block never slaps a physical block onto the hearth).
     */
    public static InteractionResult handleSneakUse(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!player.isSecondaryUseActive() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ForgeHearthBlock hearthBlock)) {
            return InteractionResult.PASS;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (stack.isEmpty()) {
            return InteractionResult.PASS;
        }
        HearthPart part = state.getValue(PART);
        boolean isInfusion = ForgeFlame.fromInfusionItem(stack) != null;
        boolean isCoalReset = part.isUpperHearth() && (stack.is(Items.COAL) || stack.is(Items.CHARCOAL));
        boolean isFuel = ForgeMetalLogic.fuelTicksFor(stack) > 0;
        // sneaking past the hearth, the tongs would let the hot metal go into bare hands
        boolean isTongs = stack.getItem() instanceof ForgeTongsItem;
        if (!isInfusion && !isCoalReset && !isFuel && !isTongs) {
            return InteractionResult.PASS;
        }
        ItemInteractionResult res = hearthBlock.useItemOn(stack, state, level, pos, player, hand, hit);
        return res.consumesAction() ? InteractionResult.sidedSuccess(level.isClientSide) : InteractionResult.PASS;
    }

    private static void tellFull(Player player) {
        player.displayClientMessage(Component.translatable("message.mod_template.hearth.full", ForgeHearthBlockEntity.SLOT_COUNT)
            .withStyle(ChatFormatting.YELLOW), true);
    }

    private static boolean isHearthActionItem(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof ForgeTongsItem
            || ForgeFlame.fromInfusionItem(stack) != null
            || ForgeMetalLogic.fuelTicksFor(stack) > 0
            || ForgeMetalLogic.isIgniter(stack)
            || stack.is(Items.WATER_BUCKET)
            || ForgeMetalLogic.isHeatableMetal(stack));
    }

    @Override
    protected ItemInteractionResult useItemOn(
        ItemStack stack,
        BlockState state,
        Level level,
        BlockPos pos,
        Player player,
        InteractionHand hand,
        BlockHitResult hit
    ) {
        ForgeHearthBlockEntity hearth = findController(level, pos, state);
        if (hearth == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!ForgeMetalLogic.isWithinReach(player, hit, 0.70)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.mod_template.forge.too_far").withStyle(ChatFormatting.YELLOW), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (ForgeTongsItem.tongsBehindHammer(stack, hand, player)) {
            return useItemOn(player.getOffhandItem(), state, level, pos, player, InteractionHand.OFF_HAND, hit);
        }
        long now = level.getGameTime();
        BlockPos origin = originPos(pos, state);
        Direction facing = state.getValue(FACING);

        // 1. Forge Tongs interaction: place gripped metal into firepot OR safely clamp hottest glowing metal out!
        //    Clicking the right bellows wing with empty tongs still pumps the bellows instead of pulling metal back out!
        if (stack.getItem() instanceof ForgeTongsItem) {
            if (ForgeTongsItem.hasHeldMetal(stack)) {
                if (!level.isClientSide) {
                    ItemStack held = ForgeTongsItem.getHeldMetal(stack, level.registryAccess());
                    float temp = ForgeTongsItem.getHeldTemperature(stack, now);
                    if (!held.isEmpty() && hearth.insertMetal(held, temp)) {
                        ForgeTongsItem.clearHeldMetal(stack);
                        level.playSound(null, pos, SoundEvents.ANVIL_STEP, SoundSource.BLOCKS, 0.55f, 1.25f);
                        warnIfWrongFlame(player, hearth, held);
                        return ItemInteractionResult.SUCCESS;
                    }
                    if (!held.isEmpty()) {
                        tellFull(player);
                    }
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            if (state.getValue(PART).isBellowsSide() && !player.isShiftKeyDown()) {
                pumpBellows(level, pos, hearth, player);
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            if (hearth.hasAnyWorkpiece()) {
                if (!level.isClientSide) {
                    ForgeHearthBlockEntity.ExtractedMetal out = hearth.extractHottestMetal();
                    if (out != null) {
                        if (ForgeTongsItem.clampMetal(stack, out.item(), out.tempC(), now, level.registryAccess())) {
                            level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.55f, 1.45f);
                        } else {
                            // Never lose an unholdable item: hand it straight to the player
                            ItemStack item = out.item();
                            ForgeMetalLogic.writeStackTemperature(item, out.tempC(), now);
                            if (!player.getInventory().add(item)) {
                                player.drop(item, false);
                            }
                        }
                    }
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            if (state.getValue(PART).isBellowsSide()) {
                pumpBellows(level, pos, hearth, player);
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        // 1b. Elemental flame bed infusion (upper firepot / brow ONLY: Soul Sand/Soil, Amethyst, Magma, Crying Obsidian / Dragon's Breath)
        HearthPart part = state.getValue(PART);
        ForgeFlame infused = ForgeFlame.fromInfusionItem(stack);
        if (infused != null) {
            if (!part.isUpperHearth()) {
                if (!level.isClientSide) {
                    level.playSound(null, pos, SoundEvents.STONE_HIT, SoundSource.BLOCKS, 0.55f, 0.9f);
                    player.displayClientMessage(Component.translatable("message.mod_template.hearth.flame_top_only")
                        .withStyle(ChatFormatting.YELLOW), true);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            if (!level.isClientSide) {
                if (hearth.infuseFlame(infused)) {
                    if (stack.is(Items.DRAGON_BREATH)) {
                        player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(Items.GLASS_BOTTLE)));
                    } else if (!player.isCreative()) {
                        stack.shrink(1);
                    }
                    level.playSound(null, pos, infused.infuseSound(), SoundSource.BLOCKS, 0.9f, 1.0f);
                    if (level instanceof ServerLevel sl) {
                        double[] fp = ForgeHearthBlockEntity.localGlobalToWorld(origin, facing, 16.0, 21.0, 14.0);
                        sl.sendParticles(infused.primaryParticle(), fp[0], fp[1], fp[2], 18, 0.36, 0.14, 0.30, 0.03);
                        sl.sendParticles(infused.emberParticle(), fp[0], fp[1] + 0.08, fp[2], 10, 0.30, 0.10, 0.26, 0.025);
                    }
                    String msgKey = hearth.isLit() ? "message.mod_template.hearth.infused_lit"
                        : (hearth.fuelTicks() > 0 ? "message.mod_template.hearth.infused"
                            : "message.mod_template.hearth.infused_need_coal");
                    player.displayClientMessage(Component.translatable(msgKey,
                        Component.translatable(infused.nameKey()).withStyle(infused.chatColor()),
                        Math.round(infused.maxBlastTempC())).withStyle(ChatFormatting.GOLD), true);
                } else {
                    player.displayClientMessage(Component.translatable("message.mod_template.hearth.already_infused",
                        Component.translatable(infused.nameKey()).withStyle(infused.chatColor()))
                        .withStyle(ChatFormatting.GRAY), true);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        // 1c. Coal/Charcoal on the upper firepot (with or without Shift) resets an elemental bed back to plain coal flame
        if (part.isUpperHearth()
            && (stack.is(Items.COAL) || stack.is(Items.CHARCOAL))
            && hearth.flame() != ForgeFlame.COAL) {
            if (!level.isClientSide && hearth.infuseFlame(ForgeFlame.COAL)) {
                level.playSound(null, pos, SoundEvents.GRAVEL_PLACE, SoundSource.BLOCKS, 0.75f, 0.78f);
                if (level instanceof ServerLevel sl) {
                    double[] fp = ForgeHearthBlockEntity.localGlobalToWorld(origin, facing, 16.0, 21.0, 14.0);
                    sl.sendParticles(ParticleTypes.SMOKE, fp[0], fp[1], fp[2], 12, 0.32, 0.08, 0.24, 0.02);
                }
                player.displayClientMessage(Component.translatable("message.mod_template.hearth.flame_reset")
                    .withStyle(ChatFormatting.GRAY), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        // 2. Fuel loading (lower fuel alcove ONLY: Coal, Charcoal, Coal Block, Blaze Rod — up to half a stack of coal)
        int fuelAdd = ForgeMetalLogic.fuelTicksFor(stack);
        if (fuelAdd > 0) {
            if (!part.isFuelAlcove()) {
                if (!level.isClientSide) {
                    level.playSound(null, pos, SoundEvents.STONE_HIT, SoundSource.BLOCKS, 0.55f, 0.8f);
                    player.displayClientMessage(Component.translatable("message.mod_template.hearth.fuel_bottom_only")
                        .withStyle(ChatFormatting.YELLOW), true);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            if (!level.isClientSide) {
                int used = hearth.addFuel(fuelAdd, stack.getCount());
                if (used > 0) {
                    if (!player.isCreative()) {
                        stack.shrink(used);
                    }
                    level.playSound(null, pos, SoundEvents.GRAVEL_PLACE, SoundSource.BLOCKS, 0.8f, 0.72f);
                    if (level instanceof ServerLevel sl) {
                        double[] cp = ForgeHearthBlockEntity.localGlobalToWorld(origin, facing, 16.0, 6.5, 13.0);
                        sl.sendParticles(ParticleTypes.SMOKE, cp[0], cp[1], cp[2], 6, 0.28, 0.08, 0.20, 0.015);
                    }
                    player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mod_template.forge.fuel",
                        ForgeCoalPile.lumps(hearth.fuelTicks()), ForgeCoalPile.MAX_LUMPS).withStyle(net.minecraft.ChatFormatting.GRAY), true);
                } else {
                    player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mod_template.forge.fuel_full",
                        ForgeCoalPile.MAX_LUMPS).withStyle(net.minecraft.ChatFormatting.GOLD), true);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        // 3. Ignition with Flint & Steel or Fire Charge (requires real coal loaded in the bottom alcove)
        if (ForgeMetalLogic.isIgniter(stack)) {
            if (!level.isClientSide) {
                if (hearth.fuelTicks() <= 0) {
                    level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.45f, 1.35f);
                    player.displayClientMessage(Component.translatable("message.mod_template.hearth.need_coal")
                        .withStyle(ChatFormatting.YELLOW), true);
                } else if (hearth.ignite()) {
                    if (stack.is(Items.FLINT_AND_STEEL)) {
                        EquipmentSlot slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
                        stack.hurtAndBreak(1, player, slot);
                        level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.9f, 1.0f);
                    } else {
                        if (!player.isCreative()) {
                            stack.shrink(1);
                        }
                        level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.9f, 1.0f);
                    }
                    ForgeFlame fl = hearth.flame();
                    if (fl != ForgeFlame.COAL) {
                        level.playSound(null, pos, fl.infuseSound(), SoundSource.BLOCKS, 0.65f, 1.05f);
                    }
                    if (level instanceof ServerLevel sl) {
                        double[] cp = ForgeHearthBlockEntity.localGlobalToWorld(origin, facing, 16.0, 6.5, 13.0);
                        sl.sendParticles(ParticleTypes.FLAME, cp[0], cp[1], cp[2], 12, 0.30, 0.12, 0.22, 0.025);
                        double[] fp = ForgeHearthBlockEntity.localGlobalToWorld(origin, facing, 16.0, 21.0, 14.0);
                        sl.sendParticles(fl.primaryParticle(), fp[0], fp[1], fp[2], 18, 0.36, 0.14, 0.30, 0.03);
                        if (fl != ForgeFlame.COAL) {
                            sl.sendParticles(fl.emberParticle(), fp[0], fp[1] + 0.08, fp[2], 10, 0.28, 0.08, 0.24, 0.025);
                        }
                    }
                } else {
                    level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.45f, 1.35f);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        // 4. Water Bucket douses / extinguishes the forge cleanly with steam!
        if (stack.is(Items.WATER_BUCKET)) {
            if (!level.isClientSide) {
                if (hearth.extinguish()) {
                    level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.95f, 0.92f);
                    if (level instanceof ServerLevel sl) {
                        double[] fp = ForgeHearthBlockEntity.localGlobalToWorld(origin, facing, 16.0, 21.2, 14.0);
                        sl.sendParticles(ParticleTypes.CLOUD, fp[0], fp[1], fp[2], 22, 0.42, 0.20, 0.34, 0.03);
                    }
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        // 5. Place any heatable metal directly into the forge firepot coals!
        if (ForgeMetalLogic.isHeatableMetal(stack)) {
            if (!level.isClientSide) {
                float temp = ForgeMetalLogic.readStackTemperature(stack, now);
                if (hearth.insertMetal(stack, temp)) {
                    warnIfWrongFlame(player, hearth, stack);
                    if (!player.isCreative()) {
                        stack.shrink(1);
                    }
                    level.playSound(null, pos, SoundEvents.ANVIL_STEP, SoundSource.BLOCKS, 0.6f, 1.2f);
                    return ItemInteractionResult.SUCCESS;
                }
                tellFull(player);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        // 6. Any other item clicking the right bellows wing still pumps the bellows!
        if (state.getValue(PART).isBellowsSide()) {
            pumpBellows(level, pos, hearth, player);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.getMainHandItem().isEmpty() && isHearthActionItem(player.getOffhandItem())) {
            return InteractionResult.PASS;
        }
        ForgeHearthBlockEntity hearth = findController(level, pos, state);
        if (hearth == null) {
            return InteractionResult.PASS;
        }
        if (!ForgeMetalLogic.isWithinReach(player, hit, 0.70)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.mod_template.forge.too_far").withStyle(ChatFormatting.YELLOW), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (state.getValue(PART).isBellowsSide() && !player.isShiftKeyDown()) {
            pumpBellows(level, pos, hearth, player);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (hearth.hasAnyWorkpiece()) {
            if (!level.isClientSide) {
                ForgeHearthBlockEntity.ExtractedMetal out = hearth.extractHottestMetal();
                if (out != null) {
                    ItemStack result = out.item();
                    ForgeMetalLogic.writeStackTemperature(result, out.tempC(), level.getGameTime());
                    if (out.tempC() >= ForgeMetalLogic.BURN_HAZARD_TEMP_C) {
                        ForgeMetalLogic.burnBareHand(player, level, pos, out.tempC());
                    } else {
                        level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5f, 1.15f);
                    }
                    if (!player.getInventory().add(result)) {
                        player.drop(result, false);
                    }
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        pumpBellows(level, pos, hearth, player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void warnIfWrongFlame(Player player, ForgeHearthBlockEntity hearth, ItemStack stack) {
        if (!com.example.mod_template.smith.ForgeWork.isBlank(stack)
            || com.example.mod_template.smith.ForgeWork.isForged(stack)
            || com.example.mod_template.smith.ForgeWork.isFinishing(stack)) {
            return;
        }
        ForgeFlame req = com.example.mod_template.smith.ForgeWork.requiredFlame(stack);
        if (hearth.flame() != req) {
            int cyc = com.example.mod_template.smith.ForgeWork.currentCycle(stack) + 1;
            int tot = com.example.mod_template.smith.ForgeWork.totalCycles(stack);
            player.displayClientMessage(Component.translatable("message.mod_template.hearth.inserted_wrong_flame",
                cyc, tot,
                Component.translatable(req.nameKey()).withStyle(req.chatColor()),
                Component.translatable(req.sourceKey()).withStyle(ChatFormatting.WHITE))
                .withStyle(ChatFormatting.YELLOW), true);
        }
    }

    private void pumpBellows(Level level, BlockPos pos, ForgeHearthBlockEntity hearth, Player player) {
        if (!level.isClientSide) {
            hearth.pumpBellows(com.example.mod_template.smith.SmithPerks.bellowsBoost(player));
            level.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.24f, 0.72f + level.random.nextFloat() * 0.08f);
            level.playSound(null, pos, ModSounds.FORGE_BELLOWS, SoundSource.BLOCKS, 0.28f, 0.72f + level.random.nextFloat() * 0.08f);
            if (hearth.isLit()) {
                level.playSound(null, pos, SoundEvents.BLASTFURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 0.75f, 0.95f + hearth.airflow() * 0.35f);
            }
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        HearthPart part = state.getValue(PART);
        Direction facing = state.getValue(FACING);
        BlockPos origin = originPos(pos, state);

        if (part == HearthPart.X0_Y1_Z0) {
            int heat = state.getValue(HEAT_STAGE);
            ForgeHearthBlockEntity be = level.getBlockEntity(origin) instanceof ForgeHearthBlockEntity h ? h : null;
            ForgeFlame fl = be != null ? be.flame() : ForgeFlame.COAL;
            boolean lit = be == null || be.isLit();
            if (!lit || heat <= 0) {
                // Subtle ambient shimmer when an unlit elemental flame bed is resting in the firepot
                if (fl != ForgeFlame.COAL && random.nextFloat() < 0.22f) {
                    double gx = 7.5 + random.nextDouble() * 17.0;
                    double gz = 6.5 + random.nextDouble() * 15.0;
                    double[] p = ForgeHearthBlockEntity.localGlobalToWorld(origin, facing, gx, 20.6, gz);
                    level.addParticle(fl.emberParticle(), p[0], p[1], p[2], 0.0, 0.012, 0.0);
                }
                return;
            }
            // the firepot above burns in its active elemental flame (or warm coal orange)...
            int topBursts = fl != ForgeFlame.COAL ? 2 : 1;
            float topChance = (fl != ForgeFlame.COAL ? 0.52f : 0.32f) + heat * 0.16f;
            for (int b = 0; b < topBursts; b++) {
                if (random.nextFloat() < topChance) {
                    double gx = 7.0 + random.nextDouble() * 18.0;
                    double gz = 6.0 + random.nextDouble() * 16.0;
                    double[] p = ForgeHearthBlockEntity.localGlobalToWorld(origin, facing, gx, 20.7, gz);
                    level.addParticle(heat >= 2 || fl != ForgeFlame.COAL ? fl.primaryParticle() : ParticleTypes.SMOKE,
                        p[0], p[1], p[2], 0.0, 0.024 + heat * 0.008, 0.0);
                    if (b == 0 && heat >= 3 && random.nextFloat() < 0.42f) {
                        level.addParticle(fl.emberParticle(), p[0], p[1] + 0.06, p[2], 0.0, 0.038, 0.0);
                    }
                }
            }
            // ...while the lower firebox always burns real coal: warm flames, smoke, and orange embers rise off its heap
            if (be != null && be.isLit()) {
                float air = be.airflow();
                int bursts = 1 + Math.round(air * 2.0f);
                for (int n = 0; n < bursts; n++) {
                    float[] s = ForgeCoalPile.surface(be.heapTicks(), random.nextFloat(), random.nextFloat());
                    if (s == null || random.nextFloat() >= 0.3f + heat * 0.15f) {
                        continue;
                    }
                    double[] p = ForgeHearthBlockEntity.localGlobalToWorld(origin, facing, s[0], s[1], s[2]);
                    level.addParticle(heat >= 2 ? ParticleTypes.SMALL_FLAME : ParticleTypes.SMOKE, p[0], p[1], p[2],
                        0.0, 0.008 + heat * 0.004 + air * 0.015, 0.0);
                    if (heat >= 3 && random.nextFloat() < 0.25f + air * 0.3f) {
                        level.addParticle(ParticleTypes.LAVA, p[0], p[1] + 0.03, p[2], 0.0, 0.0, 0.0);
                    }
                }
            }
            if (random.nextInt(12) == 0) {
                level.playLocalSound(
                    pos.getX() + 0.8, pos.getY() + 0.4, pos.getZ() + 0.8,
                    SoundEvents.BLASTFURNACE_FIRE_CRACKLE, SoundSource.BLOCKS,
                    0.40f + heat * 0.13f, 0.88f + random.nextFloat() * 0.25f, false
                );
            }
        } else if (part == HearthPart.X0_Y2_Z0) {
            BlockState originState = level.getBlockState(origin);
            int heat = originState.is(this) ? originState.getValue(HEAT_STAGE) : 0;
            ForgeHearthBlockEntity be = level.getBlockEntity(origin) instanceof ForgeHearthBlockEntity h ? h : null;
            if ((be != null && !be.isLit()) || heat <= 0) {
                return;
            }
            if (random.nextFloat() < 0.38f + heat * 0.15f) {
                double gx = 12.5 + random.nextDouble() * 7.0;
                double gz = 5.0 + random.nextDouble() * 7.0;
                double[] p = ForgeHearthBlockEntity.localGlobalToWorld(origin, facing, gx, 48.3, gz);
                level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, p[0], p[1], p[2], 0.0, 0.06 + heat * 0.01, 0.0);
                if (heat >= 4 && random.nextFloat() < 0.35f) {
                    ForgeFlame fl = be != null ? be.flame() : ForgeFlame.COAL;
                    level.addParticle(fl.primaryParticle(), p[0], p[1], p[2], 0.0, 0.045, 0.0);
                }
            }
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(PART)).getOrDefault(state.getValue(FACING), Shapes.block());
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART).isController() ? new ForgeHearthBlockEntity(pos, state) : null;
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (!state.getValue(PART).isController() || type != ModBlockEntities.FORGE_HEARTH) {
            return null;
        }
        @SuppressWarnings("unchecked")
        BlockEntityTicker<T> ticker = level.isClientSide
            ? (BlockEntityTicker<T>) (BlockEntityTicker<ForgeHearthBlockEntity>) ForgeHearthBlockEntity::clientTick
            : (BlockEntityTicker<T>) (BlockEntityTicker<ForgeHearthBlockEntity>) ForgeHearthBlockEntity::serverTick;
        return ticker;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.forge_hearth").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.mod_template.forge_hearth_use").withStyle(ChatFormatting.GRAY));
    }
}
