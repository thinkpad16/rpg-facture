package com.example.mod_template.compat;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.quest.npc.MentorNpcs;
import com.example.mod_template.starfall.Starfall;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import org.jetbrains.annotations.Nullable;
import xaero.pac.common.event.api.v3.OPACServerAddonRegister;
import xaero.pac.common.server.api.OpenPACServerAPI;
import xaero.pac.common.server.claims.protection.override.api.ChunkAccessOverride;
import xaero.pac.common.server.claims.protection.override.api.ChunkAccessOverrideType;
import xaero.pac.common.server.claims.protection.override.api.IChunkAccessOverriderAPI;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigAPI;

/** Open Parties and Claims itself. Loaded only when that mod is there: everything else asks {@link Claims}. */
final class OpacClaims {

    /** Asked before the claims mod's own guard. The order board has its own way past it: PublicBoardMixin. */
    private static final ResourceLocation FIRST = ModTemplate.id("before_claims");
    private static final ResourceLocation GUARD = ResourceLocation.fromNamespaceAndPath("openpartiesandclaims", "protection");

    private OpacClaims() {
    }

    static void init() {
        OPACServerAddonRegister.EVENT.register(context -> context.getChunkAccessOverriderManagerAPI().register(new StarForAll()));
        UseEntityCallback.EVENT.addPhaseOrdering(FIRST, GUARD);
        UseEntityCallback.EVENT.register(FIRST, OpacClaims::talk);
    }

    static boolean claimed(MinecraftServer server, ResourceLocation dimension, ChunkPos chunk) {
        return OpenPACServerAPI.get(server).getServerClaimsManager().get(dimension, chunk) != null;
    }

    static boolean mayTouch(ServerPlayer player, BlockPos pos, boolean breaking) {
        return !OpenPACServerAPI.get(player.server).getChunkProtection().onBlockInteraction(player, InteractionHand.MAIN_HAND,
            player.getMainHandItem(), player.serverLevel(), pos, Direction.UP, breaking, false);
    }

    static boolean mayTouch(ServerPlayer player, Entity animal) {
        return !OpenPACServerAPI.get(player.server).getChunkProtection().onEntityInteraction(null, player, animal,
            player.getMainHandItem(), InteractionHand.MAIN_HAND, false, false);
    }

    private static boolean claimed(Level level, BlockPos pos) {
        return level.getServer() != null && Claims.claimed(level.getServer(), level.dimension().location(), new ChunkPos(pos));
    }

    /** A mentor answers everybody, also in the town's claim; only talk gets through, not a name tag or a lead. */
    private static InteractionResult talk(Player player, Level level, InteractionHand hand, Entity entity, @Nullable EntityHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide || player.isSpectator() || hand != InteractionHand.MAIN_HAND || held.is(Items.NAME_TAG)
            || held.is(Items.LEAD) || held.getItem() instanceof SpawnEggItem || !MentorNpcs.is(entity)
            || !claimed(level, entity.blockPosition())) {
            return InteractionResult.PASS;
        }
        if (hit == null) { // the game asks twice, first with the spot that was clicked
            entity.interact(player, hand);
        }
        return InteractionResult.SUCCESS;
    }

    /** A star never falls on a claim, so land claimed around one that lies there does not keep the others from it. */
    private static final class StarForAll implements IChunkAccessOverriderAPI {

        private static final ChunkAccessOverride ALLOW = new ChunkAccessOverride(ChunkAccessOverrideType.ALLOW);

        @Override
        public String getName() {
            return "mod_template_starfall";
        }

        @Override
        public ChunkAccessOverride overrideChunkAccess(ResourceLocation dimension, int x, int z, IPlayerConfigAPI config,
                                                       @Nullable Entity entity, @Nullable UUID id, MinecraftServer server,
                                                       ChunkAccessOverride before) {
            return entity instanceof ServerPlayer && Starfall.liesIn(server, dimension, x, z) ? ALLOW : before;
        }
    }
}
