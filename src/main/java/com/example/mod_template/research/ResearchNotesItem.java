package com.example.mod_template.research;

import com.example.mod_template.profession.Profession;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.unlock.Unlocks;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** A discovery written down: another alchemist who reads it knows the drink (with their own three powders). */
public final class ResearchNotesItem extends Item {

    private static final String KEY = "mod_template_research";

    public ResearchNotesItem(Properties properties) {
        super(properties);
    }

    public static void write(ItemStack notes, ResourceLocation recipe) {
        CustomData.update(DataComponents.CUSTOM_DATA, notes, t -> t.putString(KEY, recipe.toString()));
    }

    @Nullable
    private static RecipeHolder<StationRecipe> of(ItemStack notes) {
        CustomData data = notes.get(DataComponents.CUSTOM_DATA);
        ResourceLocation id = data == null ? null : ResourceLocation.tryParse(data.copyTag().getString(KEY));
        return id == null ? null : Research.find(id);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack notes = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            RecipeHolder<StationRecipe> h = of(notes);
            if (h == null) {
                p.displayClientMessage(Component.translatable("message.mod_template.research.blank").withStyle(ChatFormatting.GRAY), true);
                return InteractionResultHolder.fail(notes);
            }
            int need = h.value().numbers().level();
            int have = Unlocks.effectiveLevel(p, Profession.ALCHEMIST);
            Journals journals = Journals.get(p.server);
            if (have < need) {
                p.displayClientMessage(Component.translatable("message.mod_template.research.level", need, have).withStyle(ChatFormatting.RED), true);
                return InteractionResultHolder.fail(notes);
            }
            if (journals.knows(p.getUUID(), h.id().toString())) {
                p.displayClientMessage(Component.translatable("message.mod_template.research.known").withStyle(ChatFormatting.GRAY), true);
                return InteractionResultHolder.fail(notes);
            }
            journals.learn(p.getUUID(), h.id().toString());
            p.sendSystemMessage(Component.translatable("message.mod_template.research.read", h.value().result().getHoverName())
                .withStyle(s -> s.withColor(Profession.ALCHEMIST.color())));
            level.playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1f);
            notes.consume(1, p);
        }
        return InteractionResultHolder.sidedSuccess(notes, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        RecipeHolder<StationRecipe> h = of(stack);
        if (h == null) {
            tooltip.add(Component.translatable("tooltip.mod_template.research_notes.blank").withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltip.add(h.value().result().getHoverName().copy().withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("tooltip.mod_template.research_notes.how", h.value().numbers().level()).withStyle(ChatFormatting.GRAY));
    }
}
