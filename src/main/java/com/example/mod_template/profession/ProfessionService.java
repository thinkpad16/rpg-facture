package com.example.mod_template.profession;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.farmer.CropCatalog;
import com.example.mod_template.net.CropTiersPayload;
import com.example.mod_template.net.ProfessionActionPayload;
import com.example.mod_template.net.ProfessionSyncPayload;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Server side of the professions: keeps each player's {@link PlayerProfessions} (saved with the player, kept
 * through death), checks what the chart asks for and sends the result back to the player.
 *
 * <p>Other code reads and changes progress only through here, so every change reaches the client.
 */
public final class ProfessionService {

    public static final AttachmentType<PlayerProfessions> PROGRESS = AttachmentRegistry.create(
        ModTemplate.id("professions"),
        builder -> builder
            .persistent(PlayerProfessions.CODEC)
            .copyOnDeath()
            .initializer(PlayerProfessions::new));

    private ProfessionService() {
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(ProfessionSyncPayload.TYPE, ProfessionSyncPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ProfessionActionPayload.TYPE, ProfessionActionPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(CropTiersPayload.TYPE, CropTiersPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(ProfessionActionPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> handleAction(player, payload));
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            refundOverspent(handler.getPlayer());
            sync(handler.getPlayer());
            sendCropTiers(handler.getPlayer());
            OwedXp.joined(handler.getPlayer());
        });
        // datapacks can retag crops: tell everyone the new ranks (the catalog cache is cleared before this)
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) {
                server.getPlayerList().getPlayers().forEach(ProfessionService::sendCropTiers);
            }
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> sync(newPlayer));
    }

    /** The player's progress (created empty on first use). Call {@link #changed} after changing it. */
    public static PlayerProfessions get(ServerPlayer player) {
        return player.getAttachedOrCreate(PROGRESS);
    }

    /** Marks the progress as changed: saves it with the player and sends it to their client. */
    public static void changed(ServerPlayer player) {
        player.setAttached(PROGRESS, get(player));
        sync(player);
        com.example.mod_template.ledger.PlayerLedger.touch(player);
        MasterTriggers.LEVEL.trigger(player, get(player));
    }

    /**
     * Old saves shared talent points between professions. Any profession whose talents the per-profession rules reject
     * gets them refunded (level and XP stay) and the player is told. Returns the professions that were reset.
     */
    public static java.util.List<Profession> refundOverspent(ServerPlayer player) {
        PlayerProfessions data = get(player);
        java.util.List<PlayerProfessions.TalentReset> reset = data.resetInvalid();
        if (!reset.isEmpty()) {
            player.setAttached(PROGRESS, data);
            for (PlayerProfessions.TalentReset r : reset) {
                player.sendSystemMessage(Component.translatable("message.mod_template.profession.talents_reset",
                    name(r.profession()), r.points(),
                    Component.translatable(r.fault().langKey(), perkName(r.profession(), r.perkId())))
                    .withStyle(ChatFormatting.YELLOW));
            }
        }
        return reset.stream().map(PlayerProfessions.TalentReset::profession).toList();
    }

    private static Component name(Profession profession) {
        return Component.translatable("profession.mod_template." + profession.id());
    }

    /** The perk's name as the chart shows it; a perk that no longer exists keeps its id. */
    private static Component perkName(Profession profession, String perkId) {
        ProfessionPerk perk = PlayerProfessions.findPerk(ProfessionTrees.get(profession), perkId);
        return perk == null ? Component.literal(perkId) : Component.translatableWithFallback(perk.nameKey(), perk.name());
    }

    /** The price the player confirmed still holds: the profession has exactly the experience the chart showed. */
    private static boolean priceHolds(PlayerProfessions data, Profession profession, long seenXp) {
        PlayerProfessions.Entry e = data.get(profession);
        return e.chosen() && PlayerProfessions.cumulativeXp(e.level(), e.xp()) == seenXp;
    }

    public static void sendCropTiers(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, CropTiersPayload.TYPE)) {
            ServerPlayNetworking.send(player, new CropTiersPayload(CropCatalog.itemTiers()));
        }
    }

    public static void sync(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, ProfessionSyncPayload.TYPE)) {
            ServerPlayNetworking.send(player, new ProfessionSyncPayload(get(player).copy()));
        }
    }

    private static void refuse(ServerPlayer player, String key, Component arg) {
        player.sendSystemMessage(Component.translatable(key, arg).withStyle(ChatFormatting.RED));
    }

    private static void handleAction(ServerPlayer player, ProfessionActionPayload payload) {
        Profession profession = Profession.byId(payload.profession());
        if (profession == null) {
            sync(player);
            return;
        }
        PlayerProfessions data = get(player);
        switch (payload.action()) {
            case ProfessionActionPayload.CHOOSE -> {
                if (com.example.mod_template.quest.QuestService.entryNeeded(data,
                    com.example.mod_template.quest.QuestLog.of(player), profession)) {
                    var trial = com.example.mod_template.quest.Quests.get(profession, com.example.mod_template.quest.Quest.Kind.ENTRY, 0);
                    player.sendSystemMessage(Component.translatable("message.mod_template.quest.entry_needed", name(profession),
                        com.example.mod_template.quest.Quest.mentorName(trial.mentor())).withStyle(ChatFormatting.GOLD));
                } else if (data.choose(profession)) {
                    com.example.mod_template.ledger.PlayerLedger.event(player, "chose " + profession.id());
                }
            }
            case ProfessionActionPayload.ABANDON -> {
                if (!priceHolds(data, profession, payload.seenXp()) || !data.forget(profession)) {
                    refuse(player, "message.mod_template.profession.price_changed", name(profession));
                }
            }
            case ProfessionActionPayload.RESPEC -> {
                if (!priceHolds(data, profession, payload.seenXp()) || !data.respecTalents(profession)) {
                    refuse(player, "message.mod_template.profession.price_changed", name(profession));
                }
            }
            case ProfessionActionPayload.LEARN -> {
                String refused = data.learnAll(profession, payload.perks());
                if (refused != null) {
                    ModTemplate.LOGGER.warn("Refused talents of {} in {}: {}", player.getGameProfile().getName(),
                        profession.id(), refused);
                    refuse(player, "message.mod_template.profession.learn_refused", name(profession));
                }
            }
            default -> { }
        }
        // always answer: on success the client keeps what it planned, on refusal it goes back to the truth
        changed(player);
    }
}
