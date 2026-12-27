package com.example.mod_template.mining.crystal;

import com.example.mod_template.mining.VeinMobBudget;
import com.example.mod_template.gather.GameWords;
import com.example.mod_template.mining.MinerData;
import com.example.mod_template.mining.Mining;
import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.ore.RpgOreBlockEntity;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.registry.ModBlockEntities;
import com.example.mod_template.registry.ModItems;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Server-authoritative 3D in-crystal harmonic minigame block entity for {@link RpgCrystalBlock}.
 * <p>
 * Built directly onto the crystal's tall central spire (visible from all 360°, zero 2D popup bars!):
 * <ul>
 *   <li>A high-contrast etched fracture zone sits clearly marked on the central spire while a luminous ring glides
 *       calmly up and down the spire; when the ring enters the zone, the entire band flares gold/emerald-white!</li>
 *   <li>First pickaxe tap gently awakens the crystal (or lands strike #1 immediately if already aligned — zero unfair
 *       surprise misses on click #1!); subsequent strikes (3/4/5 for solo/twin/grand) light up side spires in turn.</li>
 *   <li>0-miss high-precision chiseling can ignite a 2-strike <b>Golden Resonance Finale</b> for true {@code ★★★★ PURE}
 *       gem cores &amp; ore; any miss flashes crimson, permanently locks out {@code ★★★★}, wakes disguised Crystal
 *       Spiders, and triggers {@link CrystalCaveMobs#triggerMissEcho}!</li>
 * </ul>
 */
public final class RpgCrystalBlockEntity extends BlockEntity {

    private static final int IDLE_TIMEOUT_TICKS = 20 * 16;
    private static final int PERIODIC_SYNC_TICKS = 20;

    private static final float[] TARGET_SEQUENCE = { 0.50f, 0.72f, 0.28f, 0.64f, 0.36f };
    private static final float[] LEGEND_TARGETS  = { 0.50f, 0.70f };

    private boolean active;
    private int strikesDone;
    private int perfectHits;
    private int misses;
    private final VeinMobBudget echoBudget = new VeinMobBudget();
    private int combo;
    private float cursorPos = 0.08f;
    private float prevCursorPos = 0.08f;
    private int direction = 1;
    private int idleTicks;
    private int strikeCooldownTicks;
    private int flashTicks;
    private int missFlashTicks;

    // Rare ★★★★ Golden Resonance Finale right on the central spire (0 misses allowed!)
    private boolean legendPending;
    private int legendStrikesDone;
    private int legendStrikesTotal;
    @Nullable
    private UUID legendOwner;

    private int clientAnimTicks;

    public RpgCrystalBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RPG_CRYSTAL, pos, state);
    }

    public RpgOreTier getTier() {
        return getBlockState().getBlock() instanceof RpgCrystalBlock cb ? cb.getTier() : RpgOreTier.SUNBRASS;
    }

    public Direction getFacing() {
        BlockState st = getBlockState();
        return st.hasProperty(RpgCrystalBlock.FACING) ? st.getValue(RpgCrystalBlock.FACING) : Direction.UP;
    }

    public int getClusterSize() {
        BlockState st = getBlockState();
        return st.hasProperty(RpgCrystalBlock.SIZE) ? st.getValue(RpgCrystalBlock.SIZE) : 3;
    }

    public int totalStrikesRequired() {
        return RpgCrystalGeometry.strikeSequence(getClusterSize()).length;
    }

    /** Primary interactive spire is always the tall 360°-visible MAIN spire; side spires glow as progress conduits! */
    public RpgCrystalGeometry.Spire activeSpire() {
        return RpgCrystalGeometry.MAIN;
    }

    /** Normalized target fracture height (0..1) along the central spire for the current strike. */
    public float targetPos() {
        if (legendPending) {
            return LEGEND_TARGETS[Math.floorMod(legendStrikesDone, LEGEND_TARGETS.length)];
        }
        return TARGET_SEQUENCE[Math.floorMod(strikesDone, TARGET_SEQUENCE.length)];
    }

    public boolean isActive() { return active; }
    public int strikesDone() { return strikesDone; }
    public int misses() { return misses; }
    public int flashTicks() { return flashTicks; }
    public int missFlashTicks() { return missFlashTicks; }
    public boolean isLegendPending() { return legendPending; }
    public int legendStrikesDone() { return legendStrikesDone; }
    public int legendStrikesTotal() { return legendStrikesTotal; }
    public int clientAnimTicks() { return clientAnimTicks; }
    public float currentCursor() { return cursorPos; }

    public float interpolatedCursor(float partialTick) {
        return prevCursorPos + (cursorPos - prevCursorPos) * partialTick;
    }

    /** Calm, readable harmonic glide speed (normalized spire-height units per tick) scaled smoothly by ore tier. */
    public float glideSpeed() {
        float base = switch (getTier()) {
            case SUNBRASS -> 0.015f;
            case GLACITE -> 0.018f;
            case VERDANTITE -> 0.021f;
            case ASTRALITE -> 0.024f;
            case DRACONITE -> 0.027f;
        };
        float comboBoost = Math.min(0.006f, combo * 0.0014f);
        return (base + comboBoost) * (legendPending ? 1.15f : 1.0f);
    }

    /** Forgiving, crystal-clear alignment half-window (normalized 0..1 spire height; total zone = 2x this value). */
    public float goodHalfWindow() {
        float base = switch (getTier()) {
            case SUNBRASS -> 0.22f;
            case GLACITE -> 0.205f;
            case VERDANTITE -> 0.19f;
            case ASTRALITE -> 0.175f;
            case DRACONITE -> 0.16f;
        };
        return legendPending ? base * 0.86f : base;
    }

    public float perfectHalfWindow() {
        return goodHalfWindow() * 0.46f;
    }

    private void stepCursor() {
        prevCursorPos = cursorPos;
        float speed = glideSpeed();
        float next = cursorPos + direction * speed;
        if (next >= 0.96f) {
            cursorPos = 0.96f;
            direction = -1;
        } else if (next <= 0.04f) {
            cursorPos = 0.04f;
            direction = 1;
        } else {
            cursorPos = next;
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, RpgCrystalBlockEntity be) {
        if (be.strikeCooldownTicks > 0) be.strikeCooldownTicks--;
        if (be.flashTicks > 0) be.flashTicks--;
        if (be.missFlashTicks > 0) be.missFlashTicks--;

        if (!be.active) {
            return;
        }

        be.stepCursor();
        boolean near = level.hasNearbyAlivePlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 9.0);
        be.idleTicks += near ? 1 : 2;
        if (be.idleTicks >= IDLE_TIMEOUT_TICKS) {
            Player idler = be.legendPending || be.strikesDone > 0
                ? level.getNearestPlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 12.0, false) : null;
            if (idler != null) {
                idler.displayClientMessage(Component.translatable("message.mod_template.mining.faded")
                    .withStyle(ChatFormatting.YELLOW), true);
            }
            if (be.legendPending) {
                be.misses = Math.max(be.misses, 1);
            }
            be.active = false;
            be.strikesDone = 0;
            be.perfectHits = 0;
            be.combo = 0;
            be.idleTicks = 0;
            be.legendPending = false;
            be.legendStrikesDone = 0;
            be.legendStrikesTotal = 0;
            be.legendOwner = null;
            be.cursorPos = 0.08f;
            be.prevCursorPos = 0.08f;
            be.direction = 1;
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    6, 0.12, 0.12, 0.12, 0.01);
            }
            be.setChanged();
            be.syncToClients();
            return;
        }

        if (be.idleTicks % PERIODIC_SYNC_TICKS == 0) {
            be.setChanged();
            be.syncToClients();
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, RpgCrystalBlockEntity be) {
        be.clientAnimTicks++;
        if (be.flashTicks > 0) be.flashTicks--;
        if (be.missFlashTicks > 0) be.missFlashTicks--;
        if (be.active) {
            be.stepCursor();
        } else {
            // Calm breathing showcase glide while idle so players instantly see the ring crossing the target mark!
            be.prevCursorPos = be.cursorPos;
            be.cursorPos = 0.50f + 0.34f * Mth.sin((be.clientAnimTicks + (pos.hashCode() & 63)) * 0.045f);
        }
    }

    /**
     * Authoritative in-crystal pickaxe strike sent from {@link com.example.mod_template.net.CrystalStrikePayload}.
     * First tap gently awakens the crystal (zero unfair surprise miss on click #1!); once active, evaluates
     * exact harmonic alignment between the gliding luminous ring and the etched target fracture band!
     */
    public void handleCrystalStrike(ServerPlayer player, float localX, float localY, float localZ) {
        if (!(level instanceof ServerLevel sl) || strikeCooldownTicks > 0) {
            return;
        }
        Vec3 blockCenter = Vec3.atCenterOf(worldPosition);
        if (player.getEyePosition().distanceToSqr(blockCenter) > 42.0) {
            return;
        }

        ItemStack held = player.getMainHandItem();
        InteractionHand hand = InteractionHand.MAIN_HAND;
        if (!held.is(ItemTags.PICKAXES)) {
            if (player.getOffhandItem().is(ItemTags.PICKAXES)) {
                held = player.getOffhandItem();
                hand = InteractionHand.OFF_HAND;
            } else {
                return;
            }
        }

        RpgOreTier tier = getTier();
        int pickLvl = RpgOreBlockEntity.getPickaxeLevel(held);
        if (!player.isCreative() && !Mining.check(player, tier, false)) {
            strikeCooldownTicks = 10;
            sl.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.4f, 0.6f);
            return;
        }
        if (!player.isCreative() && pickLvl < tier.requiredPickaxeLevel()) {
            strikeCooldownTicks = 8;
            player.displayClientMessage(Component.translatable("message.mod_template.pickaxe_too_weak",
                Component.translatable("hud.mod_template.inspect.ore.pick_" + tier.requiredPickaxeLevel()),
                getBlockState().getBlock().getName()).withStyle(ChatFormatting.RED), true);
            sl.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.4f, 0.55f);
            return;
        }

        Direction facing = getFacing();
        Vec3 ringWorld = RpgCrystalGeometry.resonanceCenterWorld(worldPosition, RpgCrystalGeometry.MAIN, facing, targetPos());

        // Gentle first-tap activation: never punish the player with a surprise miss before the ring starts gliding!
        if (!active) {
            active = true;
            idleTicks = 0;
            strikeCooldownTicks = 6;
            flashTicks = 5;
            cursorPos = 0.06f;
            prevCursorPos = 0.06f;
            direction = 1;
            int rgb = RpgCrystalBlock.tierColorRgb(tier);
            Vector3f col = new Vector3f(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f);
            sl.sendParticles(new DustParticleOptions(col, 0.9f), ringWorld.x, ringWorld.y, ringWorld.z,
                10, 0.14, 0.14, 0.14, 0.02);
            sl.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.85f, 1.15f);
            setChanged();
            syncToClients();
            return;
        }

        float target = targetPos();
        float delta = Math.abs(cursorPos - target);
        // Gentle ±1.5-tick network latency grace window along the travel direction
        float lagCursor = Mth.clamp(cursorPos - direction * glideSpeed() * 1.5f, 0.04f, 0.96f);
        delta = Math.min(delta, Math.abs(lagCursor - target));

        float effectiveGood = (float) Math.min(0.32, Mining.hitRadius(player,
            goodHalfWindow() + (pickLvl > tier.requiredPickaxeLevel() ? 0.015 : 0.0)));
        float effectivePerfect = perfectHalfWindow();
        int required = totalStrikesRequired();

        // ------------------------------------------------------------------
        // GOLDEN RESONANCE FINALE (0 misses allowed for true ★★★★ PURE!)
        // ------------------------------------------------------------------
        if (legendPending) {
            if (legendOwner != null && !legendOwner.equals(player.getUUID()) && idleTicks < 100) {
                return;
            }
            idleTicks = 0;
            if (delta <= effectiveGood) {
                legendStrikesDone++;
                strikeCooldownTicks = 5;
                flashTicks = 8;
                GameWords.hit(player, true, legendStrikesDone, Math.max(1, legendStrikesTotal));
                sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, ringWorld.x, ringWorld.y, ringWorld.z,
                    12, 0.16, 0.16, 0.16, 0.12);
                sl.playSound(null, worldPosition, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS,
                    0.75f, 1.35f + 0.12f * legendStrikesDone);
                if (legendStrikesDone >= Math.max(1, legendStrikesTotal)) {
                    completeCrystal(sl, player, hand, true);
                    return;
                }
                cursorPos = 0.06f;
                prevCursorPos = 0.06f;
                direction = 1;
                setChanged();
                syncToClients();
            } else {
                misses++;
                strikeCooldownTicks = 6;
                missFlashTicks = 10;
                GameWords.say(player, "miss_spark", legendStrikesDone, Math.max(1, legendStrikesTotal));
                sl.playSound(null, worldPosition, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.80f, 0.85f);
                CrystalCaveMobs.triggerMissEcho(sl, worldPosition, tier, player, misses, echoBudget);
                RpgCrystalBlock.wakeNearbySpiders(sl, worldPosition, player);
                player.displayClientMessage(Component.translatable("message.mod_template.mining.legend_lost")
                    .withStyle(ChatFormatting.YELLOW), true);
                // the crystal itself was split without a miss: the lost Seal costs ★★★★, not the ★★★ it already earned
                misses = 0;
                completeCrystal(sl, player, hand, false);
            }
            return;
        }

        // ------------------------------------------------------------------
        // HARMONIC RING ALIGNMENT STRIKE
        // ------------------------------------------------------------------
        if (delta <= effectiveGood) {
            boolean perfect = delta <= effectivePerfect;
            idleTicks = 0;
            strikeCooldownTicks = 5;
            flashTicks = 8;
            strikesDone++;
            combo++;
            if (perfect) {
                perfectHits++;
            }
            GameWords.hit(player, perfect, strikesDone, required);

            int rgb = RpgCrystalBlock.tierColorRgb(tier);
            Vector3f col = new Vector3f(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f);
            sl.sendParticles(new DustParticleOptions(col, perfect ? 1.05f : 0.82f),
                ringWorld.x, ringWorld.y, ringWorld.z, perfect ? 12 : 8, 0.12, 0.12, 0.12, 0.03);
            if (perfect) {
                sl.sendParticles(ParticleTypes.END_ROD, ringWorld.x, ringWorld.y, ringWorld.z,
                    5, 0.10, 0.10, 0.10, 0.04);
            }
            float pitch = Math.min(1.95f, 1.00f + combo * 0.11f + (perfect ? 0.12f : 0f));
            sl.playSound(null, worldPosition, SoundEvents.AMETHYST_CLUSTER_HIT, SoundSource.BLOCKS, 0.85f, pitch);
            if (perfect) {
                sl.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.78f, pitch + 0.15f);
            }

            if (strikesDone >= required) {
                float perfRatio = perfectHits / (float) Math.max(1, required);
                if (misses == 0 && perfRatio >= 0.60f) {
                    float chance = Mining.crystalLegendChance(perfRatio, player);
                    if (chance > 0f && sl.random.nextFloat() < chance) {
                        legendPending = true;
                        legendStrikesDone = 0;
                        legendStrikesTotal = 2;
                        legendOwner = player.getUUID();
                        idleTicks = 0;
                        strikeCooldownTicks = 6;
                        cursorPos = 0.06f;
                        prevCursorPos = 0.06f;
                        direction = 1;
                        sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, ringWorld.x, ringWorld.y, ringWorld.z,
                            18, 0.20, 0.20, 0.20, 0.14);
                        sl.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.8f, 1.45f);
                        player.displayClientMessage(Component.translatable("message.mod_template.mining.legend_seal", legendStrikesTotal)
                            .withStyle(ChatFormatting.GOLD), true);
                        setChanged();
                        syncToClients();
                        return;
                    }
                }
                completeCrystal(sl, player, hand, false);
                return;
            }

            // Start the next ring cleanly away from the new target band so the player gets a smooth readable run-up!
            float nextTarget = targetPos();
            cursorPos = nextTarget >= 0.5f ? 0.06f : 0.94f;
            prevCursorPos = cursorPos;
            direction = nextTarget >= 0.5f ? 1 : -1;
            setChanged();
            syncToClients();
        } else {
            // MISSED TIMING -> crimson crystal flash, wakes spiders, echoes cave ambush, locks out ★★★★!
            idleTicks = 0;
            strikeCooldownTicks = 6;
            missFlashTicks = 10;
            combo = 0;
            misses++;
            GameWords.say(player, "miss_spark", strikesDone, required);

            if (!player.isCreative() && !Mining.spareTool(player)) {
                held.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
            }
            sl.sendParticles(ParticleTypes.SMOKE, ringWorld.x, ringWorld.y, ringWorld.z, 7, 0.10, 0.10, 0.10, 0.02);
            sl.sendParticles(new DustParticleOptions(new Vector3f(0.95f, 0.18f, 0.16f), 0.95f),
                ringWorld.x, ringWorld.y, ringWorld.z, 8, 0.12, 0.12, 0.12, 0.02);
            sl.playSound(null, worldPosition, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.75f, 0.72f);

            CrystalCaveMobs.triggerMissEcho(sl, worldPosition, tier, player, misses, echoBudget);
            RpgCrystalBlock.wakeNearbySpiders(sl, worldPosition, player);

            setChanged();
            syncToClients();
        }
    }

    void completeCrystal(ServerLevel sl, ServerPlayer player, InteractionHand hand, boolean wonLegend) {
        BlockState state = sl.getBlockState(worldPosition);
        if (!(state.getBlock() instanceof RpgCrystalBlock)) {
            return;
        }
        RpgOreTier tier = getTier();
        int sz = getClusterSize();
        var rnd = player.getRandom();

        boolean legendary = wonLegend && misses == 0;
        OreQuality q;
        if (legendary) {
            q = OreQuality.PURE;
        } else if (misses == 0) {
            q = OreQuality.SELECT;
        } else if (misses == 1) {
            q = OreQuality.STANDARD;
        } else {
            q = OreQuality.FRACTURED;
        }

        sl.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);

        ItemStack pick = player.getItemInHand(hand);
        if (!player.isCreative() && pick.is(ItemTags.PICKAXES) && !Mining.spareTool(player)) {
            pick.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        }

        boolean blessed = MinerData.of(player).hasBlessing(sl.getGameTime());
        int coreCount = 1 + ((sz >= 3 && misses == 0 && rnd.nextFloat() < 0.25f) ? 1 : 0);
        if (blessed && rnd.nextFloat() < 0.10f) {
            coreCount++;
        }
        int rawCount = Math.max(1, (sz + 1) / 2 - (misses >= 2 ? 1 : 0));
        if (Mining.rank(player, "pure_ore") > 0 && rnd.nextInt(100) < 15 * Mining.rank(player, "pure_ore")) {
            rawCount++;
        }

        ItemStack coreStack = new ItemStack(ModItems.coreFor(tier), coreCount);
        OreQuality.write(coreStack, q);
        ItemStack rawStack = new ItemStack(ModItems.rawFor(tier), rawCount);
        OreQuality.write(rawStack, q);
        Block.popResource(sl, worldPosition, coreStack);
        Block.popResource(sl, worldPosition, rawStack);

        ProfessionXp.awardMining(player, tier, false, ProfessionXp.crystalMining(tier.ordinal(), q.level()));
        com.example.mod_template.profession.Deed.CRYSTALS.done(player);
        sl.playSound(null, worldPosition, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 0.95f, legendary ? 1.4f : 1.1f);
        int rgb = RpgCrystalBlock.tierColorRgb(tier);
        Vector3f col = new Vector3f(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f);
        sl.sendParticles(new DustParticleOptions(col, 1.15f),
            worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
            18, 0.25, 0.25, 0.25, 0.04);
        if (legendary) {
            sl.playSound(null, worldPosition, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 0.8f, 1.3f);
            sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                worldPosition.getX() + 0.5, worldPosition.getY() + 0.55, worldPosition.getZ() + 0.5,
                16, 0.28, 0.28, 0.28, 0.14);
            Mining.broadcastLegendary(player, tier, coreStack);
        }

        RpgCrystalBlock.wakeNearbySpiders(sl, worldPosition, player);
    }

    private void syncToClients() {
        if (level != null && !level.isClientSide) {
            BlockState st = getBlockState();
            level.sendBlockUpdated(worldPosition, st, st, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Active", active);
        tag.putInt("Strikes", strikesDone);
        tag.putInt("Perfect", perfectHits);
        tag.putInt("Misses", misses);
        echoBudget.save(tag);
        tag.putInt("Combo", combo);
        tag.putFloat("Cursor", cursorPos);
        tag.putInt("Dir", direction);
        tag.putInt("Idle", idleTicks);
        tag.putInt("Flash", flashTicks);
        tag.putInt("MissFlash", missFlashTicks);
        tag.putBoolean("Legend", legendPending);
        tag.putInt("LegendDone", legendStrikesDone);
        tag.putInt("LegendTotal", legendStrikesTotal);
        if (legendOwner != null) {
            tag.putUUID("LegendOwner", legendOwner);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        boolean wasActive = active;
        int oldStrikes = strikesDone;
        int oldDir = direction;
        float oldCursor = cursorPos;
        float oldPrev = prevCursorPos;

        active = tag.getBoolean("Active");
        strikesDone = tag.getInt("Strikes");
        perfectHits = tag.getInt("Perfect");
        misses = tag.getInt("Misses");
        echoBudget.load(tag);
        combo = tag.getInt("Combo");
        cursorPos = tag.contains("Cursor") ? tag.getFloat("Cursor") : 0.08f;
        direction = tag.contains("Dir") ? (tag.getInt("Dir") < 0 ? -1 : 1) : 1;
        idleTicks = tag.getInt("Idle");
        flashTicks = tag.getInt("Flash");
        missFlashTicks = tag.getInt("MissFlash");
        legendPending = tag.getBoolean("Legend");
        legendStrikesDone = tag.getInt("LegendDone");
        legendStrikesTotal = tag.getInt("LegendTotal");
        legendOwner = tag.hasUUID("LegendOwner") ? tag.getUUID("LegendOwner") : null;

        if (level != null && level.isClientSide && wasActive && active
            && oldStrikes == strikesDone && oldDir == direction && Math.abs(oldCursor - cursorPos) < 0.25f) {
            prevCursorPos = oldPrev;
            cursorPos = oldCursor + (cursorPos - oldCursor) * 0.25f;
        } else {
            prevCursorPos = cursorPos;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
