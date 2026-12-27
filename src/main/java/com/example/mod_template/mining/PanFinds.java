package com.example.mod_template.mining;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.royal.Coins;
import com.example.mod_template.royal.MastersConfig;
import com.example.mod_template.royal.Parcels;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * What only the gold pan brings up. How often each is found lies in {@code recipe/panning}; gold dust and the tooth are
 * worked at a crafting table, the pearl and the amber go to the king's orders and carry stars like the miner's stones.
 */
public final class PanFinds {

    /** Where the letters in bottles may lead. */
    public static final TagKey<Structure> TREASURES = TagKey.create(Registries.STRUCTURE, ModTemplate.id("on_bottled_notes"));
    /** Chunks around the reader, as far as the maps in shipwrecks look. */
    private static final int REACH = 50;
    private static final int NUGGETS = 3;

    public static Item GOLD_DUST;
    public static Item OLD_COIN;
    public static Item FOSSIL_TOOTH;
    public static Item RIVER_PEARL;
    public static Item INSECT_AMBER;
    public static Item BOTTLED_NOTE;

    private PanFinds() {
    }

    static void init() {
        TreasureHunt.init();
        GOLD_DUST = item("gold_dust", new Find(new Item.Properties()));
        FOSSIL_TOOTH = item("fossil_tooth", new Find(new Item.Properties()));
        OLD_COIN = item("old_coin", new OldCoin(new Item.Properties()));
        RIVER_PEARL = item("river_pearl", new Find(new Item.Properties().rarity(Rarity.UNCOMMON)));
        INSECT_AMBER = item("insect_amber", new Find(new Item.Properties().rarity(Rarity.RARE)));
        BOTTLED_NOTE = item("bottled_note", new BottledNote(new Item.Properties().rarity(Rarity.RARE).stacksTo(16)));
    }

    public static List<Item> all() {
        return List.of(GOLD_DUST, FOSSIL_TOOTH, OLD_COIN, RIVER_PEARL, INSECT_AMBER, BOTTLED_NOTE);
    }

    /** The pearl and the amber: they carry stars and the grindstone may lift them. */
    static boolean precious(ItemStack stack) {
        return stack.is(RIVER_PEARL) || stack.is(INSECT_AMBER);
    }

    private static Item item(String id, Item item) {
        return Registry.register(BuiltInRegistries.ITEM, ModTemplate.id(id), item);
    }

    private static void hand(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    private static class Find extends Item {

        Find(Properties properties) {
            super(properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("tooltip." + getDescriptionId().substring("item.".length())).withStyle(ChatFormatting.GRAY));
        }
    }

    /** Goes to the player's purse, all in the hand when sneaking; a pack without coins melts it into nuggets. */
    static final class OldCoin extends Find {

        OldCoin(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack held = player.getItemInHand(hand);
            if (player instanceof ServerPlayer sp) {
                int n = sp.isShiftKeyDown() ? held.getCount() : 1;
                if (Coins.exist() && !Coins.open()) {
                    sp.displayClientMessage(Component.translatable("message.mod_template.old_coin.closed").withStyle(ChatFormatting.RED), true);
                    return InteractionResultHolder.fail(held);
                }
                ItemStack spent = held.copyWithCount(n);
                held.consume(n, sp);
                if (Coins.exist()) {
                    long worth = (long) n * MastersConfig.get().finds.oldCoin;
                    boolean free = sp.getAbilities().instabuild;
                    var server = sp.server;
                    var id = sp.getUUID();
                    Coins.give(sp, worth, "old coin", paid -> {
                        if (paid) {
                            sp.displayClientMessage(Component.translatable("message.mod_template.old_coin.purse", worth)
                                .withStyle(ChatFormatting.GOLD), true);
                        } else if (!free) {
                            Parcels.give(server, id, List.of(spent));
                            Parcels.tell(server, id, Component.translatable("message.mod_template.old_coin.back").withStyle(ChatFormatting.RED));
                        }
                    });
                } else {
                    for (int left = n * NUGGETS; left > 0; left -= 64) {
                        hand(sp, new ItemStack(Items.GOLD_NUGGET, Math.min(64, left)));
                    }
                }
                level.playSound(null, sp.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5f, 0.7f);
            }
            return InteractionResultHolder.sidedSuccess(held, level.isClientSide);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable(Coins.installed() ? "tooltip.mod_template.old_coin" : "tooltip.mod_template.old_coin.nuggets")
                .withStyle(ChatFormatting.GRAY));
        }
    }

    /** Opened, it turns into a map with a cross. Where no treasure lies near, the letter stays in its bottle. */
    static final class BottledNote extends Find {

        BottledNote(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack held = player.getItemInHand(hand);
            if (player instanceof ServerPlayer sp && TreasureHunt.start(sp, REACH)) {
                sp.getCooldowns().addCooldown(this, 100);
                sp.displayClientMessage(Component.translatable("message.mod_template.bottled_note.reading").withStyle(ChatFormatting.GRAY), true);
            }
            return InteractionResultHolder.sidedSuccess(held, level.isClientSide);
        }
    }

    /** The search is over: a letter the player still has turns into the map. */
    static void read(ServerPlayer sp, ServerLevel world, BlockPos at) {
        if (at == null) {
            sp.displayClientMessage(Component.translatable("message.mod_template.bottled_note.nothing").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        int slot = sp.getInventory().findSlotMatchingItem(new ItemStack(BOTTLED_NOTE));
        ItemStack letter = sp.getOffhandItem().is(BOTTLED_NOTE) ? sp.getOffhandItem() : slot < 0 ? ItemStack.EMPTY : sp.getInventory().getItem(slot);
        if (letter.isEmpty()) {
            return;
        }
        letter.consume(1, sp);
        ItemStack map = MapItem.create(world, at.getX(), at.getZ(), (byte) 2, true, true);
        TreasureSketch.draw(world, map);
        MapItemSavedData.addTargetDecoration(map, at, "+", MapDecorationTypes.RED_X);
        map.set(DataComponents.ITEM_NAME, Component.translatable("item.mod_template.bottled_note.map"));
        hand(sp, map);
        hand(sp, new ItemStack(Items.GLASS_BOTTLE));
        sp.displayClientMessage(Component.translatable("message.mod_template.bottled_note.map").withStyle(ChatFormatting.GOLD), true);
        world.playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1f);
    }
}
