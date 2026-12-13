package net.ledok.potions_ld.items;

import net.ledok.potions_ld.vitality.RpgVitalityBushBlock;
import net.ledok.potions_ld.vitality.RpgVitalityTier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * Rare Vitality Seed obtained from careful RPG Vitality Bush harvests (guaranteed on Pristine!)
 * or brewed in the Alchemy Table. Plants a sprouting {@code stage=0} Vitality Bush that matures
 * naturally (or with bone meal) into a harvestable 3D RPG Vitality Bush.
 */
public class VitalitySeedItem extends BlockItem {

    private final RpgVitalityTier tier;

    public VitalitySeedItem(RpgVitalityTier tier, Block block, Properties properties) {
        super(block, properties);
        this.tier = tier;
    }

    public RpgVitalityTier getTier() {
        return tier;
    }

    @Override
    protected @Nullable BlockState getPlacementState(BlockPlaceContext context) {
        BlockState state = super.getPlacementState(context);
        if (state != null && state.hasProperty(RpgVitalityBushBlock.STAGE)) {
            return state.setValue(RpgVitalityBushBlock.STAGE, 0);
        }
        return state;
    }

    @Override
    public void registerBlocks(Map<Block, Item> blockToItemMap, Item item) {
        // Leave Block.asItem() mapped cleanly to the 3D bush BlockItem (potions_ld:vitality_bush_N)
    }

    @Override
    public String getDescriptionId() {
        return getOrCreateDescriptionId();
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.potions_ld.vitality_seed_tier", tier.romanNumeral())
            .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.potions_ld.vitality_seed." + tier.id())
            .withStyle(ChatFormatting.GRAY));
    }
}
