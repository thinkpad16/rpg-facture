package com.example.mod_template.gather;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.bamboo.RpgBambooBlockEntity;
import com.example.mod_template.herb.RpgHerbBlockEntity;
import com.example.mod_template.lily.RpgLilyBlockEntity;
import com.example.mod_template.moss.RpgMossBlockEntity;
import com.example.mod_template.reed.RpgReedBlockEntity;
import com.example.mod_template.resin.RpgResinBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.ledok.potions_ld.vitality.RpgVitalityBushBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

/** The gatherer's perks that work in the world around them, every second or so. */
final class GatherWorld {

    private static final ResourceLocation BEAST_TRAIL = ModTemplate.id("beast_trail");
    private static final double[] BEAST_TRAIL_SPEED = {0, 0.05, 0.10};
    private static final int[] LAND_LORE_RADIUS = {0, 64, 128};
    private static final TagKey<Biome> SWAMPS = TagKey.create(Registries.BIOME, ResourceLocation.parse("c:is_swamp"));

    private record Keeper(Level level, double x, double y, double z, int percent) {
    }

    private static final List<Keeper> KEEPERS = new ArrayList<>();

    private GatherWorld() {
    }

    static void init() {
        ServerTickEvents.END_SERVER_TICK.register(GatherWorld::tick);
    }

    private static void tick(MinecraftServer server) {
        int t = server.getTickCount();
        if (t % 20 == 0) {
            KEEPERS.clear();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                int grove = Gathering.at(Gathering.GROVE_KEEPER, Gathering.rank(p, "grove_keeper"));
                if (grove > 0) {
                    KEEPERS.add(new Keeper(p.level(), p.getX(), p.getY(), p.getZ(), grove));
                }
                beastTrail(p);
                calmBeasts(p);
            }
        }
        if (t % 40 == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                landLore(p);
            }
        }
    }

    /** «Стежкою звіра»: faster in forests, jungles and swamps. */
    private static void beastTrail(ServerPlayer p) {
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        int rank = Math.min(2, Gathering.rank(p, "beast_trail"));
        double bonus = 0;
        if (rank > 0) {
            Holder<Biome> biome = p.level().getBiome(p.blockPosition());
            if (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_JUNGLE) || biome.is(SWAMPS)
                || biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP)) {
                bonus = BEAST_TRAIL_SPEED[rank];
            }
        }
        AttributeModifier have = speed.getModifier(BEAST_TRAIL);
        if (bonus <= 0) {
            if (have != null) {
                speed.removeModifier(BEAST_TRAIL);
            }
        } else if (have == null || have.amount() != bonus) {
            speed.removeModifier(BEAST_TRAIL);
            speed.addTransientModifier(new AttributeModifier(BEAST_TRAIL, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    /** «Дитя Лісу»: wild animals do not go for the gatherer unless the gatherer struck first. */
    private static void calmBeasts(ServerPlayer p) {
        if (Gathering.rank(p, "child_of_forest") <= 0) {
            return;
        }
        for (Mob mob : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24),
            m -> !(m instanceof Enemy) && m.getTarget() == p && m.getLastHurtByMob() != p)) {
            mob.setTarget(null);
        }
    }

    /** «Знавець угідь»: with a map in hand, the nearest eternal plant is shown above the hotbar. */
    private static void landLore(ServerPlayer p) {
        int radius = Gathering.at(LAND_LORE_RADIUS, Gathering.rank(p, "land_lore"));
        if (radius <= 0 || !(holds(p, Items.MAP) || holds(p, Items.FILLED_MAP))) {
            return;
        }
        ServerLevel level = p.serverLevel();
        BlockPos at = p.blockPosition();
        BlockEntity best = null;
        double bestD = (double) radius * radius;
        int cr = (radius >> 4) + 1;
        int cx0 = at.getX() >> 4;
        int cz0 = at.getZ() >> 4;
        for (int dx = -cr; dx <= cr; dx++) {
            for (int dz = -cr; dz <= cr; dz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx0 + dx, cz0 + dz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!eternal(be)) {
                        continue;
                    }
                    double d = be.getBlockPos().distSqr(at);
                    if (d < bestD) {
                        bestD = d;
                        best = be;
                    }
                }
            }
        }
        if (best == null) {
            p.displayClientMessage(Component.translatable("message.mod_template.gather.land_lore.none", radius)
                .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        BlockPos b = best.getBlockPos();
        double ang = Math.toDegrees(Math.atan2(b.getX() - at.getX(), -(b.getZ() - at.getZ())));
        int sector = (int) Math.round(((ang + 360) % 360) / 45.0) % 8;
        p.displayClientMessage(Component.translatable("message.mod_template.gather.land_lore",
            best.getBlockState().getBlock().getName(), (int) Math.sqrt(bestD),
            Component.translatable("gather.mod_template.direction." + sector)).withStyle(ChatFormatting.DARK_GREEN), true);
    }

    private static boolean holds(ServerPlayer p, net.minecraft.world.item.Item item) {
        return p.getMainHandItem().is(item) || p.getOffhandItem().is(item);
    }

    /** An eternal (regrowing) gatherer plant. */
    static boolean eternal(@Nullable BlockEntity be) {
        return be instanceof RpgHerbBlockEntity h && h.isRegenerating()
            || be instanceof RpgMossBlockEntity m && m.isRegenerating()
            || be instanceof RpgLilyBlockEntity l && l.isRegenerating()
            || be instanceof RpgReedBlockEntity r && r.isRegenerating()
            || be instanceof RpgResinBlockEntity s && s.isRegenerating()
            || be instanceof RpgBambooBlockEntity b && b.isRegenerating() && b.isBaseController()
            || be instanceof RpgVitalityBushBlockEntity v && v.isRegenerating();
    }

    static int groveBonus(Level level, BlockPos pos) {
        for (Keeper k : KEEPERS) {
            if (k.level() == level && pos.distToCenterSqr(k.x(), k.y(), k.z()) <= 16 * 16
                && level.random.nextInt(100) < k.percent()) {
                return 1;
            }
        }
        return 0;
    }

    /** «Вовк-одинак»: no other player within 32 blocks. */
    static boolean alone(ServerPlayer p) {
        for (ServerPlayer other : p.serverLevel().players()) {
            if (other != p && !other.isSpectator() && other.distanceToSqr(p) <= 32 * 32) {
                return false;
            }
        }
        return true;
    }

    static ItemStack none() {
        return ItemStack.EMPTY;
    }
}
