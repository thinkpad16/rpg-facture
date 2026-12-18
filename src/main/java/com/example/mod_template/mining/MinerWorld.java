package com.example.mod_template.mining;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;

/**
 * The miner's passive perks, evaluated every half second:
 * «Шахтарська лампа» (dimension-safe invisible overhead light), digging &amp; tunnel movement speed,
 * «Темнозір» (compatible with {@code miners_lamp}!), «Друге дихання», «Підземний оберіг»,
 * rare-vein sensing, and «Король-під-Горою» blessing pulses.
 */
public final class MinerWorld {

    private record LampPos(ResourceKey<Level> dim, BlockPos pos) { }

    private static final ResourceLocation DIG = ModTemplate.id("miner_dig");
    private static final ResourceLocation TUNNELS = ModTemplate.id("mole_tunnels");
    private static final Map<UUID, LampPos> LAMPS = new HashMap<>();

    private MinerWorld() {
    }

    static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 10 != 0) {
                return;
            }
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                tick(server, p);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> clearLamp(server, handler.getPlayer().getUUID()));
    }

    /** Underground or enclosed mountain cave: no sky above (below sea level OR zero sky light). */
    public static boolean underground(ServerPlayer p) {
        BlockPos at = p.blockPosition();
        return !p.level().canSeeSky(at)
            && (at.getY() < p.level().getSeaLevel() || p.level().getBrightness(LightLayer.SKY, at) == 0);
    }

    private static void tick(MinecraftServer server, ServerPlayer p) {
        var data = ProfessionService.get(p);
        boolean miner = data.isChosen(Profession.MINER) && !p.isSpectator() && p.isAlive();
        boolean under = miner && underground(p);
        // digging speed: «Клятва Глибинника» +15%, «Пробивач Глибин» +30%
        double dig = (Mining.rank(p, "delver_oath") > 0 ? 0.15 : 0) + (Mining.rank(p, "depth_breaker") > 0 ? 0.30 : 0);
        modifier(p, Attributes.BLOCK_BREAK_SPEED, DIG, miner ? dig : 0);
        int mole = Mining.rank(p, "mole_tunnels");
        modifier(p, Attributes.MOVEMENT_SPEED, TUNNELS, under ? 0.1 * mole : 0);
        lamp(server, p, under ? Mining.rank(p, "miners_lamp") : 0);
        if (!miner) {
            return;
        }
        ServerLevel level = p.serverLevel();
        MinerData md = MinerData.of(p);
        long now = level.getGameTime();
        if (now % 40 < 10) {
            VeinGlow.sense(p);
            if (md.hasBlessing(now)) {
                VeinGlow.blessing(p);
            }
        }
        int dark = Mining.rank(p, "darksight");
        if (dark > 0 && (under || dark >= 2)) {
            // Never let the miner's own invisible overhead lamp suppress Darksight!
            boolean hasOwnLamp = LAMPS.containsKey(p.getUUID());
            boolean ambientDark = hasOwnLamp
                || (level.getBrightness(LightLayer.BLOCK, p.blockPosition()) < 5
                    && level.getMaxLocalRawBrightness(p.blockPosition()) < 5);
            if (ambientDark) {
                p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, true, false, true));
            }
        }
        int wind = Mining.rank(p, "second_wind");
        if (wind > 0 && under && p.getHealth() < p.getMaxHealth() * 0.3f && now - md.windAt >= 20 * 120) {
            md.windAt = now;
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, wind >= 2 ? 160 : 100, 1));
        }
        if (Mining.rank(p, "lava_ward") > 0 && p.isInLava() && now - md.wardAt >= 20 * 300) {
            md.wardAt = now;
            p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 60, 0));
            p.clearFire();
        }
    }

    private static void modifier(ServerPlayer p, Holder<Attribute> attribute, ResourceLocation id, double amount) {
        AttributeInstance inst = p.getAttribute(attribute);
        if (inst == null) {
            return;
        }
        AttributeModifier had = inst.getModifier(id);
        if (amount <= 0) {
            if (had != null) {
                inst.removeModifier(id);
            }
            return;
        }
        if (had == null || had.amount() != amount) {
            inst.removeModifier(id);
            inst.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    /** «Шахтарська лампа»: dimension-safe invisible light block at the miner's head while underground (level 9 / 13). */
    private static void lamp(MinecraftServer server, ServerPlayer p, int rank) {
        BlockPos head = BlockPos.containing(p.getEyePosition());
        ResourceKey<Level> dim = p.level().dimension();
        LampPos had = LAMPS.get(p.getUUID());
        if (had != null && (rank <= 0 || !had.dim().equals(dim) || !had.pos().equals(head))) {
            clearLamp(server, p.getUUID());
            had = null;
        }
        if (rank <= 0 || had != null) {
            return;
        }
        ServerLevel level = p.serverLevel();
        if (!level.isLoaded(head) || !level.getBlockState(head).isAir() || level.getBrightness(LightLayer.BLOCK, head) >= 9) {
            return;
        }
        level.setBlock(head, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, rank >= 2 ? 13 : 9), 3);
        LAMPS.put(p.getUUID(), new LampPos(dim, head.immutable()));
    }

    private static void clearLamp(MinecraftServer server, UUID uuid) {
        LampPos had = LAMPS.remove(uuid);
        if (had == null) {
            return;
        }
        ServerLevel oldLevel = server.getLevel(had.dim());
        if (oldLevel != null && oldLevel.isLoaded(had.pos()) && oldLevel.getBlockState(had.pos()).is(Blocks.LIGHT)) {
            oldLevel.setBlock(had.pos(), Blocks.AIR.defaultBlockState(), 3);
        }
    }
}
