package com.example.mod_template.farmer;

import com.example.mod_template.compat.Claims;
import com.example.mod_template.ModTemplate;
import com.example.mod_template.gather.Satchel;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.unlock.Unlocks;
import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class FarmerSupplies {
    private FarmerSupplies() {}

    public static final Item SATCHEL = register("harvest_satchel", new Satchel(new Item.Properties().stacksTo(1), true));
    public static final Item SICKLE = register("harvest_sickle", new HoeItem(Tiers.IRON,
        new Item.Properties().attributes(HoeItem.createAttributes(Tiers.IRON, -2f, -1f))) {
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("tooltip.mod_template.harvest_sickle").withStyle(ChatFormatting.GREEN));
        }
    });
    public static final Item MINERAL = register("mineral_fertilizer", new Fertilizer());
    public static final Item ALCHEMICAL = register("alchemical_fertilizer", new Fertilizer());

    private static Item register(String name, Item item) {
        return Registry.register(BuiltInRegistries.ITEM, ModTemplate.id(name), item);
    }

    private static final class Fertilizer extends Item {
        Fertilizer() { super(new Properties()); }
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("tooltip." + getDescriptionId(stack)).withStyle(ChatFormatting.GREEN));
        }
    }

    public static void init() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(player instanceof ServerPlayer sp) || !(world instanceof ServerLevel level)
                || player.isSpectator() || !player.mayBuild() || FarmerRules.isFakePlayer(sp)) return InteractionResult.PASS;
            ItemStack held = player.getItemInHand(hand);
            BlockPos center = hit.getBlockPos();
            var state = world.getBlockState(center);
            if (!level.mayInteract(player, center)) return InteractionResult.PASS;
            boolean farmer = FarmerRules.isFarmer(sp);
            if (!player.isShiftKeyDown() && farmer && hand == InteractionHand.MAIN_HAND
                && (held.isEmpty() || held.getItem() instanceof HoeItem)) {
                var crop = CropCatalog.identify(state);
                if (crop != null && crop.kind() == CropCatalog.Kind.BED && CropCatalog.isRipe(state)
                    && !state.hasBlockEntity() && FarmerRules.knows(sp, crop) && !sp.isCreative()) {
                    return FarmerPerks.harvestClick(sp, level, center, state);
                }
            }
            boolean mineral = held.is(MINERAL);
            boolean alchemical = held.is(ALCHEMICAL);
            if (alchemical && farmer && player.isShiftKeyDown()) {
                var branch = CropCatalog.identify(state);
                if (branch != null && branch.kind() == CropCatalog.Kind.ORCHARD) {
                    if (!FarmerRules.knows(sp, branch)) {
                        sp.displayClientMessage(Component.translatable("message.mod_template.orchard.unknown"), true);
                        return InteractionResult.FAIL;
                    }
                    int grade = SeedSelection.quality(level, center);
                    int cap = SeedSelectionTableBlock.ceiling(Unlocks.effectiveLevel(player, Profession.FARMER));
                    if (grade < cap) {
                        SeedSelection.improveBranch(level, center, ++grade);
                        if (!sp.isCreative()) held.shrink(1);
                        level.levelEvent(1505, center, 0);
                    }
                    sp.displayClientMessage(Component.translatable("message.mod_template.orchard", grade, cap), true);
                    return InteractionResult.SUCCESS;
                }
            }
            boolean humus = held.is(FarmerContent.HUMUS) && player.isShiftKeyDown() && farmer;
            boolean sow = player.isShiftKeyDown() && farmer && hit.getDirection() == Direction.UP
                && state.getBlock() instanceof FarmBlock && SeedSelection.plantable(held);
            if (!mineral && !alchemical && !humus && !sow) return InteractionResult.PASS;
            int skill = Unlocks.level(player, Profession.FARMER);
            if (sow && (skill < 10 || !Unlocks.canPlant(player, held.getItem()))) return InteractionResult.PASS;
            int radius = farmer && player.isShiftKeyDown() && skill >= 10 ? (skill >= 35 ? 2 : 1) : 0;
            if (!sow && !(state.getBlock() instanceof FarmBlock) && level.getBlockState(center.below()).getBlock() instanceof FarmBlock)
                center = center.below();
            int changed = 0;
            // Spend scarce supplies on the center first, then expand outwards.
            for (int ring = 0; ring <= radius && !held.isEmpty(); ring++) {
                for (BlockPos cursor : BlockPos.betweenClosed(center.offset(-ring, 0, -ring), center.offset(ring, 0, ring))) {
                    if (held.isEmpty()) break;
                    BlockPos soil = cursor.immutable();
                    if (Math.max(Math.abs(soil.getX() - center.getX()), Math.abs(soil.getZ() - center.getZ())) != ring
                        || !level.hasChunkAt(soil) || !Claims.mayChange(sp, soil) || !Claims.mayChange(sp, soil.above())
                        || !sp.mayUseItemAt(soil, Direction.UP, held)) continue;
                    if (sow) {
                        if (!(level.getBlockState(soil).getBlock() instanceof FarmBlock) || !level.isEmptyBlock(soil.above())) continue;
                        BlockHitResult target = new BlockHitResult(Vec3.atBottomCenterOf(soil.above()), Direction.UP, soil, false);
                        int count = held.getCount();
                        if (held.useOn(new UseOnContext(sp, hand, target)).consumesAction()) changed++;
                        if (sp.isCreative()) held.setCount(count);
                    } else if (fertilize(level, soil, mineral, alchemical)) {
                        if (!sp.isCreative()) held.shrink(1);
                        changed++;
                    }
                }
            }
            if (changed > 0) {
                if (farmer && (humus || alchemical) && !sp.isCreative()) {
                    com.example.mod_template.profession.ProfessionXp.award(sp, Profession.FARMER,
                        changed * com.example.mod_template.profession.ProfessionXp.FERTILIZE);
                }
                if (!sow) level.playSound(null, center, SoundEvents.COMPOSTER_FILL_SUCCESS, SoundSource.BLOCKS, 0.8f, 1f);
                sp.displayClientMessage(Component.translatable(sow ? "message.mod_template.sown" : "message.mod_template.fed_beds", changed), true);
                return InteractionResult.SUCCESS;
            }
            if (!sow && (level.getBlockState(center).getBlock() instanceof FarmBlock || CropCatalog.identify(state) != null)) {
                sp.displayClientMessage(Component.translatable(mineral ? "message.mod_template.fertilizer.no_crop"
                    : level.getBlockState(center).getBlock() instanceof FarmBlock ? "message.mod_template.humus.full"
                    : "message.mod_template.fertilizer.no_soil"), true);
            }
            return InteractionResult.PASS;
        });
    }

    private static boolean fertilize(ServerLevel level, BlockPos soil, boolean mineral, boolean alchemical) {
        var ground = level.getBlockState(soil);
        if (!ground.is(Blocks.FARMLAND) && !ground.is(FarmerContent.TENDED_FARMLAND)) return false;
        BlockPos plant = soil.above();
        var crop = level.getBlockState(plant);
        if (mineral) {
            var info = CropCatalog.identify(crop);
            if (info == null || info.kind() != CropCatalog.Kind.BED || CropCatalog.isRipe(crop)) return false;
            FarmerPerks.growOneStage(level, plant, crop);
            if (level.getBlockState(plant) == crop) return false;
            BonemealMarks.mark(level, plant);
        } else {
            int value = ground.is(Blocks.FARMLAND) ? 0 : ground.getValue(TendedFarmlandBlock.FERTILITY);
            if (value >= TendedFarmlandBlock.MAX_FERTILITY) return false;
            var next = FarmerContent.TENDED_FARMLAND.defaultBlockState()
                .setValue(FarmBlock.MOISTURE, ground.getValue(FarmBlock.MOISTURE))
                .setValue(TendedFarmlandBlock.FERTILITY, alchemical ? TendedFarmlandBlock.MAX_FERTILITY : value + 1);
            if (!level.setBlockAndUpdate(soil, next)) return false;
        }
        level.levelEvent(1505, plant, 0);
        return true;
    }
}
