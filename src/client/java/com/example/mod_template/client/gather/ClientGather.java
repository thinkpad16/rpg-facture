package com.example.mod_template.client.gather;

import com.example.mod_template.bamboo.RpgBambooBlockEntity;
import com.example.mod_template.client.profession.ProfessionProgress;
import com.example.mod_template.gather.DryingRackBlockEntity;
import com.example.mod_template.gather.GatherContent;
import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.herb.RpgHerbBlockEntity;
import com.example.mod_template.lily.RpgLilyBlockEntity;
import com.example.mod_template.moss.RpgMossBlockEntity;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.reed.RpgReedBlockEntity;
import com.example.mod_template.resin.RpgResinBlockEntity;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.ledok.potions_ld.vitality.RpgVitalityBushBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

/** The gatherer on the client: tooltips (tool, level), «Зоркий погляд», the herbarium, the drying rack. */
public final class ClientGather {

    private record Place(GatherKind kind, int tier) {
    }

    private static Map<Item, Place> places;

    private ClientGather() {
    }

    public static void register() {
        BlockEntityRenderers.register(GatherContent.DRYING_RACK_BE, DryingRackRenderer::new);
        // Darken dried herbs visibly in hand, inventory, and EMI (~18% darker warm dried tint)
        java.util.List<Item> dryableItems = new java.util.ArrayList<>();
        for (GatherKind kind : new GatherKind[] { GatherKind.HERB, GatherKind.MOSS, GatherKind.LILY, GatherKind.REED, GatherKind.VITALITY }) {
            for (int t = 0; t < kind.tiers(); t++) {
                Item drop = kind.drop(t);
                if (drop != null) {
                    dryableItems.add(drop);
                }
            }
        }
        if (!dryableItems.isEmpty()) {
            net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry.ITEM.register(
                (stack, tintIndex) -> DryingRackBlockEntity.isDried(stack) ? 0xFFB8A48C : 0xFFFFFFFF,
                dryableItems.toArray(new Item[0])
            );
        }
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            if (lines.isEmpty()) {
                return;
            }
            Place place = places().get(stack.getItem());
            if (place != null) {
                int level = place.kind().level(place.tier());
                int mine = Math.max(0, ProfessionProgress.levelIn(Profession.GATHERER));
                boolean open = level <= mine || Minecraft.getInstance().player != null
                    && Minecraft.getInstance().player.getAbilities().instabuild;
                lines.add(Component.translatable(level <= 0 ? "tooltip.mod_template.gather.tool_any" : "tooltip.mod_template.gather.tool",
                        Component.translatable("gather.mod_template.tool." + place.kind().tool().id()), level)
                    .withStyle(open ? ChatFormatting.DARK_GREEN : ChatFormatting.RED));
            }
            int essence = com.example.mod_template.alchemy.Alchemy.essenceTier(stack);
            if (essence >= 0) {
                lines.add(1, Component.translatable("tooltip.mod_template.essence_use",
                    com.example.mod_template.alchemy.Alchemy.essencePercent(essence)).withStyle(ChatFormatting.GOLD));
            }
            if (DryingRackBlockEntity.isDried(stack)) {
                lines.add(1, Component.translatable("tooltip.mod_template.dried").withStyle(ChatFormatting.GOLD));
                if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("florafare")) {
                    lines.add(2, Component.translatable("tooltip.mod_template.dried.spice").withStyle(ChatFormatting.GRAY));
                }
            } else if (stack.is(GatherContent.DRYING_RACK_ITEM)) {
                lines.add(Component.translatable("tooltip.mod_template.drying_rack").withStyle(ChatFormatting.GRAY));
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(ClientGather::keenEye);
    }

    private static Map<Item, Place> places() {
        if (places == null) {
            Map<Item, Place> map = new HashMap<>();
            for (GatherKind kind : GatherKind.values()) {
                for (int t = 0; t < kind.tiers(); t++) {
                    Place p = new Place(kind, t);
                    for (Item block : kind.blocks(t)) {
                        map.put(block, p);
                    }
                    if (kind.drop(t) != null) {
                        map.put(kind.drop(t), p);
                    }
                }
            }
            places = map;
        }
        return places;
    }

    /** «Зоркий погляд»: plants ready to gather, open to the player, sparkle within 8/12/16/20/24 blocks. */
    private static void keenEye(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.isPaused() || mc.level.getGameTime() % 10 != 0) {
            return;
        }
        int rank = ProfessionProgress.learnedRank(Profession.GATHERER, "keen_eye");
        if (rank <= 0) {
            return;
        }
        int radius = 4 + 4 * Math.min(5, rank);
        int mine = Math.max(0, ProfessionProgress.levelIn(Profession.GATHERER));
        ClientLevel level = mc.level;
        BlockPos at = mc.player.blockPosition();
        int cr = (radius >> 4) + 1;
        for (int dx = -cr; dx <= cr; dx++) {
            for (int dz = -cr; dz <= cr; dz++) {
                LevelChunk chunk = level.getChunkSource().getChunk((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, false);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    Place p = ready(be);
                    if (p == null || p.kind().level(p.tier()) > mine || be.getBlockPos().distSqr(at) > (double) radius * radius) {
                        continue;
                    }
                    BlockPos b = be.getBlockPos();
                    level.addParticle(ParticleTypes.HAPPY_VILLAGER, b.getX() + 0.2 + level.random.nextDouble() * 0.6,
                        b.getY() + 0.6 + level.random.nextDouble() * 0.6, b.getZ() + 0.2 + level.random.nextDouble() * 0.6, 0, 0.02, 0);
                }
            }
        }
    }

    private static Place ready(BlockEntity be) {
        if (be instanceof RpgHerbBlockEntity h && !h.isRegrowing()) {
            return new Place(GatherKind.HERB, h.getTier().ordinal());
        }
        if (be instanceof RpgVitalityBushBlockEntity v && !v.isRegrowing()) {
            return new Place(GatherKind.VITALITY, v.getTier().ordinal());
        }
        if (be instanceof RpgMossBlockEntity m) {
            return new Place(GatherKind.MOSS, m.getTier().ordinal());
        }
        if (be instanceof RpgLilyBlockEntity l && !l.isOnCooldown()) {
            return new Place(GatherKind.LILY, l.getTier().ordinal());
        }
        if (be instanceof RpgReedBlockEntity r && !r.isOnCooldown()) {
            return new Place(GatherKind.REED, r.getTier().ordinal());
        }
        if (be instanceof RpgResinBlockEntity s && !s.isOnCooldown()) {
            return new Place(GatherKind.RESIN, s.getTier().ordinal());
        }
        if (be instanceof RpgBambooBlockEntity b && b.isBaseController() && !b.isOnCooldown()) {
            return new Place(GatherKind.BAMBOO, b.getTier().ordinal());
        }
        return null;
    }
}
