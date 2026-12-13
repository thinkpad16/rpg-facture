package com.example.mod_template.farmer;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Well-rotted humus. Worked into farmland it turns it into {@link TendedFarmlandBlock tended farmland}; worked into
 * tended farmland it makes it one step richer. Works through the crop too: clicking a plant feeds the soil under it.
 */
public class HumusItem extends Item {

    public HumusItem(Properties properties) {
        super(properties);
    }

    /** How many steps of fertility one use adds. */
    protected int fertilityGain(ItemStack stack) {
        return 1;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState clicked = level.getBlockState(pos);
        if (clicked.getBlock() instanceof CropBlock || clicked.getBlock() instanceof StemBlock) {
            pos = pos.below();
            clicked = level.getBlockState(pos);
        }

        BlockState next;
        int gain = fertilityGain(context.getItemInHand());
        if (clicked.is(Blocks.FARMLAND)) {
            next = FarmerContent.TENDED_FARMLAND.defaultBlockState()
                .setValue(FarmBlock.MOISTURE, clicked.getValue(FarmBlock.MOISTURE))
                .setValue(TendedFarmlandBlock.FERTILITY, Math.min(TendedFarmlandBlock.MAX_FERTILITY, gain));
        } else if (clicked.getBlock() instanceof TendedFarmlandBlock) {
            int fertility = clicked.getValue(TendedFarmlandBlock.FERTILITY);
            if (fertility >= TendedFarmlandBlock.MAX_FERTILITY) {
                Player player = context.getPlayer();
                if (player != null && !level.isClientSide) {
                    player.displayClientMessage(Component.translatable("message.mod_template.humus.full"), true);
                }
                return InteractionResult.FAIL;
            }
            next = clicked.setValue(TendedFarmlandBlock.FERTILITY, Math.min(TendedFarmlandBlock.MAX_FERTILITY, fertility + gain));
        } else {
            return InteractionResult.PASS;
        }

        if (!level.isClientSide) {
            level.setBlock(pos, next, Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.COMPOSTER_FILL_SUCCESS, SoundSource.BLOCKS, 1.0f, 0.9f);
            ((ServerLevel) level).sendParticles(ParticleTypes.HAPPY_VILLAGER,
                pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 8, 0.3, 0.05, 0.3, 0.0);
            Player player = context.getPlayer();
            if (player instanceof ServerPlayer sp && FarmerRules.isFarmer(sp)) {
                ProfessionXp.award(sp, Profession.FARMER, ProfessionXp.FERTILIZE);
            }
            if (player != null) {
                player.displayClientMessage(Component.translatable("message.mod_template.humus.used",
                    TendedFarmlandBlock.fertilityName(next.getValue(TendedFarmlandBlock.FERTILITY))), true);
                if (!player.getAbilities().instabuild) {
                    context.getItemInHand().shrink(1);
                }
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.humus").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.mod_template.humus.lore")
            .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
