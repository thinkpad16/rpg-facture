package com.example.mod_template.mixin;

import com.example.mod_template.farmer.FarmerRules;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Every way of breaking a block ends up in one of the two {@code Block.getDrops} overloads — a player, a Create
 * harvester or deployer, water, a piston — so this is where the farmer's harvest is graded.
 */
@Mixin(Block.class)
abstract class BlockDropsMixin {

    @ModifyReturnValue(method = "getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;",
        at = @At("RETURN"))
    private static List<ItemStack> mod_template$gradeHarvest(List<ItemStack> drops, BlockState state, ServerLevel level,
                                                            BlockPos pos, @Nullable BlockEntity blockEntity,
                                                            @Nullable Entity breaker, ItemStack tool) {
        return FarmerRules.onBlockDrops(com.example.mod_template.gather.WildForage.onDrops(com.example.mod_template.mining.GemVeins.grade(com.example.mod_template.cook.DishMarks.onDrops(drops, level, pos), state, breaker), state, level, pos, breaker), state, level, pos, breaker);
    }

    @ModifyReturnValue(method = "getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;)Ljava/util/List;",
        at = @At("RETURN"))
    private static List<ItemStack> mod_template$plainHarvest(List<ItemStack> drops, BlockState state, ServerLevel level,
                                                            BlockPos pos, @Nullable BlockEntity blockEntity) {
        return FarmerRules.onBlockDrops(com.example.mod_template.cook.DishMarks.onDrops(drops, level, pos), state, level, pos, null);
    }
}
