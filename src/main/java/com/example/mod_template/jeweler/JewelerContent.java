package com.example.mod_template.jeweler;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import java.util.EnumMap;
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

    public static final Map<RpgOreTier, CutGemItem> CUT_GEMS = new EnumMap<>(RpgOreTier.class);
    public static RoyalCrownItem ROYAL_CROWN;

    private JewelerContent() {
    }

    public static void init() {
        for (RpgOreTier t : RpgOreTier.values()) {
            Rarity rarity = t.ordinal() >= 3 ? Rarity.EPIC : t.ordinal() >= 1 ? Rarity.RARE : Rarity.UNCOMMON;
            CUT_GEMS.put(t, Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("cut_" + t.name().toLowerCase(java.util.Locale.ROOT)),
                new CutGemItem(t, new Item.Properties().rarity(rarity))));
        }
        ROYAL_CROWN = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("royal_crown"),
            new RoyalCrownItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));
        ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, ModTemplate.id("rpg_jeweler")))
            .register(entries -> {
                CUT_GEMS.values().forEach(entries::accept);
                entries.accept(ROYAL_CROWN);
            });
        JewelerData.ATTACHMENT.identifier();
        Jewel.init();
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
        return Gems.rawTier(held) != null || Gems.cutTier(held) != null || held.is(Items.GOLDEN_HELMET)
            || Jewel.jewelry(held) && player.isShiftKeyDown();
    }

    private static void tick(ServerPlayer p) {
        ItemStack head = p.getItemBySlot(EquipmentSlot.HEAD);
        if (head.getItem() instanceof RoyalCrownItem && Jewel.flag(head, Jewel.REGALIA) > 0) {
            for (ServerPlayer o : p.serverLevel().players()) {
                if (o.distanceToSqr(p) <= 8 * 8) {
                    o.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0, true, false, true));
                }
            }
        }
        if (!ProfessionService.get(p).isChosen(Profession.JEWELER)) {
            return;
        }
        int whisper = JewelerWork.rank(p, "stone_whisper");
        if (whisper > 0) {
            com.example.mod_template.mining.VeinGlow.whisper(p, whisper >= 2 ? 32 : 16);
        }
    }
}
