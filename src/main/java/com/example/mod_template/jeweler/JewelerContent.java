package com.example.mod_template.jeweler;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;

/** The jeweler's things: cut gems of the five ores, the Royal Crown, and the perks that act in the world. */
public final class JewelerContent {

    /** Cut gems by {@link GemKind#id()}: the five ores' and the Jewelry mod's six. */
    public static final Map<String, CutGemItem> CUT_GEMS = new java.util.LinkedHashMap<>();
    public static RoyalCrownItem ROYAL_CROWN;
    public static GemSocketItem GEM_SOCKET;
    static final net.minecraft.resources.ResourceLocation KIT = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("jewelry", "jewelers_kit");

    private JewelerContent() {
    }

    public static void init() {
        for (GemKind k : GemKind.ALL) {
            CUT_GEMS.put(k.id(), Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("cut_" + k.id()),
                new CutGemItem(k, new Item.Properties().rarity(k.rarity()))));
        }
        GEM_SOCKET = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("gem_socket"),
            new GemSocketItem(new Item.Properties().rarity(Rarity.UNCOMMON)));
        ROYAL_CROWN = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("royal_crown"),
            new RoyalCrownItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));
        ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, ModTemplate.id("rpg_jeweler")))
            .register(entries -> {
                // the ores' cut gems (their cuts live in the stack); the old Jewelry-stone items and the crown are kept
                // only so old ones do not vanish
                for (GemKind k : GemKind.ALL) {
                    if (!k.jewelry()) {
                        entries.accept(CUT_GEMS.get(k.id()));
                    }
                }
                entries.accept(GEM_SOCKET);
            });
        JewelerData.ATTACHMENT.identifier();
        Jewel.init();
        JewelerWork.init();
        GemLedger.init();
        // the Jewelry mod's own kit no longer cuts: cutting is the jeweler's, at the jeweler's table
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            var state = world.getBlockState(hit.getBlockPos());
            if (BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(KIT)) {
                if (!world.isClientSide) {
                    player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mod_template.jeweler.kit"), true);
                }
                return net.minecraft.world.InteractionResult.sidedSuccess(world.isClientSide);
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        // pieces with the old gems are moved into Jewelry sockets when their owner comes in
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer p = handler.getPlayer();
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                Jewel.convertLegacy(p.level(), p.getInventory().getItem(i));
            }
            if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("trinkets")) {
                TrinketBridge.worn(p).forEach(s -> Jewel.convertLegacy(p.level(), s));
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 40 != 0) {
                return;
            }
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                tick(p);
            }
        });
    }

    /** What the table claims on the client (so the hand is not used as well). */
    public static boolean claims(Player player, ItemStack held) {
        return GemKind.raw(held) != null || GemLink.isCut(held)
            || held.getItem() instanceof GemSocketItem || held.is(Items.GOLD_INGOT) && player.isShiftKeyDown()
            || Jewel.socketable(held) && player.isShiftKeyDown();
    }

    /** Returns how many veins the jeweler was shown. */
    static int tick(ServerPlayer p) {
        if (!ProfessionService.get(p).isChosen(Profession.JEWELER)) {
            return 0;
        }
        int whisper = JewelerWork.rank(p, "stone_whisper");
        if (whisper > 0) {
            return com.example.mod_template.mining.VeinGlow.whisper(p, whisper >= 2 ? 32 : 16);
        }
        return 0;
    }
}
