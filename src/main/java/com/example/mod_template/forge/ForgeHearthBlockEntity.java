package com.example.mod_template.forge;

import com.example.mod_template.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Controller BlockEntity (anchored at {@link ForgeHearthBlock.HearthPart#X0_Y0_Z0}) driving real-life
 * blacksmith forge thermodynamics for the monumental 3x3x2 Forge Hearth: coal fuel burn, leather bellows
 * airflow blast, 5 dynamic coal heat stages across the 4 firepot cells, and up to 3 visible heated metal bars.
 */
public final class ForgeHearthBlockEntity extends BlockEntity {

    public static final int SLOT_COUNT = 3;
    public static final int BELLOWS_ANIM_DURATION = 16;

    private int fuelTicks;
    /** How much coal was laid in since the hearth was last empty: the heap keeps that size while it burns. */
    private int heapTicks;
    private boolean lit;
    private float hearthTempC = ForgeMetalLogic.AMBIENT_TEMP_C;
    private float airflow;
    /** Active elemental flame bed infused into the firepot (Soul Sand, Amethyst Block, Magma, Crying Obsidian). */
    private ForgeFlame flame = ForgeFlame.COAL;
    private int flameTicks;

    private final ItemStack[] workpieces = new ItemStack[] {
        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY
    };
    private final float[] workpieceTempsC = new float[] {
        ForgeMetalLogic.AMBIENT_TEMP_C, ForgeMetalLogic.AMBIENT_TEMP_C, ForgeMetalLogic.AMBIENT_TEMP_C
    };
    private final boolean[] readyCued = new boolean[SLOT_COUNT];
    private final boolean[] preOverheatCued = new boolean[SLOT_COUNT];

    private int bellowsAnimTicks;
    private float prevBellowsAnim;
    private int syncTicker;

    public record ExtractedMetal(ItemStack item, float tempC) { }

    public ForgeHearthBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FORGE_HEARTH, pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ForgeHearthBlockEntity be) {
        if (!state.getValue(ForgeHearthBlock.PART).isController()) {
            return;
        }
        boolean dirty = false;

        if (be.bellowsAnimTicks > 0) {
            be.bellowsAnimTicks--;
        }

        if (be.lit) {
            int burn = ForgeMetalLogic.fuelBurnPerTick(be.airflow);
            be.fuelTicks = Math.max(0, be.fuelTicks - burn);
            if (be.flame != ForgeFlame.COAL) {
                be.flameTicks = Math.max(0, be.flameTicks - 1);
                if (be.flameTicks <= 0) {
                    be.resetCoalBed();
                    dirty = true;
                    be.syncToClients();
                }
            }
            if (be.fuelTicks <= 0) {
                be.lit = false;
                be.heapTicks = 0; // burnt out: the heap is gone
                dirty = true;
                be.syncToClients();
            }
        }

        float nextAirflow = ForgeMetalLogic.stepAirflow(be.airflow);
        if (Math.abs(nextAirflow - be.airflow) > 1e-4f) {
            be.airflow = nextAirflow;
        }

        float prevTemp = be.hearthTempC;
        be.hearthTempC = ForgeMetalLogic.stepHearthTemp(be.hearthTempC, be.lit, be.airflow, be.flame);
        if (Math.abs(be.hearthTempC - prevTemp) > 0.05f) {
            dirty = true;
        }

        boolean hasAnyMetal = false;
        boolean forceSync = false;
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = be.workpieces[i];
            if (!stack.isEmpty()) {
                hasAnyMetal = true;
                ForgeMetalLogic.MetalProfile profile = ForgeMetalLogic.profileFor(stack);
                float nextItemTemp = ForgeMetalLogic.stepWorkpieceTemp(be.workpieceTempsC[i], be.hearthTempC, profile,
                    be.flame.maxBlastTempC());
                if (Math.abs(nextItemTemp - be.workpieceTempsC[i]) > 0.05f) {
                    be.workpieceTempsC[i] = nextItemTemp;
                    dirty = true;
                }
                // Stamp active flame infusion onto blanks & hot ingots once glowing inside the lit hearth,
                // and clear the mandatory cycle-reheat latch as soon as the blank reaches forge heat on its required flame.
                if (be.lit && profile != null && nextItemTemp >= Math.min(profile.minForgeTempC() - 120.0f, 480.0f)) {
                    ForgeMetalLogic.writeStackFlame(stack, be.flame);
                    if (com.example.mod_template.smith.ForgeWork.isBlank(stack)) {
                        boolean midQuench = com.example.mod_template.smith.ForgeWork.needsMidQuench(stack);
                        if (!midQuench && com.example.mod_template.smith.ForgeWork.heatedFlame(stack) != be.flame) {
                            com.example.mod_template.smith.ForgeWork.setHeatedFlame(stack, be.flame);
                            dirty = true;
                            forceSync = true;
                        }
                        int effMin = com.example.mod_template.smith.ForgeWork.effectiveMinForgeTemp(stack, profile);
                        if (!midQuench
                            && be.flame == com.example.mod_template.smith.ForgeWork.requiredFlame(stack)
                            && nextItemTemp >= effMin
                            && com.example.mod_template.smith.ForgeWork.needsReheat(stack)) {
                            com.example.mod_template.smith.ForgeWork.setNeedsReheat(stack, false);
                            dirty = true;
                            forceSync = true;
                        }
                    }
                }
                // KCD2 diegetic thermal cues: chime + golden sparks when raw ingots hit weld heat or blanks hit forge heat!
                if (profile != null && level instanceof ServerLevel sl && be.lit) {
                    Direction facing = state.getValue(ForgeHearthBlock.FACING);
                    double gx = i == 0 ? 10.6 : i == 1 ? 16.0 : 21.4;
                    boolean rawWeld = com.example.mod_template.smith.ForgeWork.requiresWeldHeat(stack);
                    int effMin = com.example.mod_template.smith.ForgeWork.effectiveMinForgeTemp(stack, profile);
                    int effMax = com.example.mod_template.smith.ForgeWork.effectiveMaxForgeTemp(stack, profile);
                    float effOverheat = com.example.mod_template.smith.ForgeWork.effectiveOverheatTemp(stack, profile);
                    boolean midQuenchReady = com.example.mod_template.smith.ForgeWork.needsMidQuench(stack);
                    // Give blanks a comfortable +65°C buffer above minForge before chiming ready so they don't dip cold while carried
                    float readyTarget = midQuenchReady
                        ? com.example.mod_template.smith.ForgeWork.QUENCH_MIN_C + 135.0f
                        : rawWeld
                            ? com.example.mod_template.smith.ForgeWork.minWeldTempC(profile) + 25.0f
                            : Math.min(effMax - 25.0f, effMin + 65.0f);
                    if (!be.readyCued[i] && nextItemTemp >= readyTarget && nextItemTemp < effOverheat) {
                        boolean isBlankStack = com.example.mod_template.smith.ForgeWork.isBlank(stack);
                        ForgeFlame reqFlame = isBlankStack ? com.example.mod_template.smith.ForgeWork.requiredFlame(stack) : ForgeFlame.COAL;
                        boolean flameMatches = midQuenchReady || !isBlankStack || be.flame == reqFlame;
                        if (flameMatches) {
                            be.readyCued[i] = true;
                            double[] spPos = localGlobalToWorld(pos, facing, gx, 21.5, 15.4);
                            sl.playSound(null, pos, net.minecraft.sounds.SoundEvents.ANVIL_STEP,
                                net.minecraft.sounds.SoundSource.BLOCKS, 0.42f, rawWeld ? 1.42f : 1.58f);
                            sl.playSound(null, pos, net.minecraft.sounds.SoundEvents.BELL_RESONATE,
                                net.minecraft.sounds.SoundSource.BLOCKS, 0.22f, midQuenchReady ? 1.62f : rawWeld ? 1.35f : 1.55f);
                            sl.sendParticles(midQuenchReady ? ParticleTypes.SOUL_FIRE_FLAME : be.flame.primaryParticle(),
                                spPos[0], spPos[1], spPos[2], 6, 0.10, 0.05, 0.10, 0.02);
                            sl.sendParticles(ParticleTypes.CRIT, spPos[0], spPos[1] + 0.04, spPos[2], 5, 0.10, 0.05, 0.10, 0.08);
                            if (isBlankStack || rawWeld) {
                                var readyMsg = net.minecraft.network.chat.Component.translatable(
                                    midQuenchReady ? "message.mod_template.forge.hearth_quench_ready"
                                        : rawWeld ? "message.mod_template.forge.hearth_weld_ready"
                                            : "message.mod_template.forge.hearth_ready",
                                    Math.round(nextItemTemp))
                                    .withStyle(midQuenchReady ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.GREEN);
                                for (var sp : sl.players()) {
                                    if (sp.distanceToSqr(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5) <= 49.0) {
                                        sp.displayClientMessage(readyMsg, true);
                                    }
                                }
                            }
                        }
                    } else if (be.readyCued[i] && nextItemTemp < readyTarget - 55.0f) {
                        be.readyCued[i] = false;
                    }
                    boolean blank = com.example.mod_template.smith.ForgeWork.isBlank(stack)
                        && !com.example.mod_template.smith.ForgeWork.isBare(stack)
                        && !com.example.mod_template.smith.ForgeWork.isFinishing(stack)
                        && !com.example.mod_template.smith.ForgeWork.isRuined(stack);
                    if (blank && !be.preOverheatCued[i] && nextItemTemp >= effOverheat - 35.0f
                        && nextItemTemp <= effOverheat) {
                        be.preOverheatCued[i] = true;
                        double[] spPos = localGlobalToWorld(pos, facing, gx, 21.6, 15.4);
                        sl.playSound(null, pos, net.minecraft.sounds.SoundEvents.CAMPFIRE_CRACKLE,
                            net.minecraft.sounds.SoundSource.BLOCKS, 0.85f, 1.55f);
                        sl.sendParticles(ParticleTypes.LAVA, spPos[0], spPos[1], spPos[2], 4, 0.09, 0.04, 0.09, 0.02);
                        sl.sendParticles(ParticleTypes.SMOKE, spPos[0], spPos[1], spPos[2], 4, 0.08, 0.04, 0.08, 0.015);
                        var warnMsg = net.minecraft.network.chat.Component.translatable(
                            "message.mod_template.forge.hearth_near_overheat", Math.round(nextItemTemp))
                            .withStyle(net.minecraft.ChatFormatting.GOLD);
                        for (var sp : sl.players()) {
                            if (sp.distanceToSqr(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5) <= 49.0) {
                                sp.displayClientMessage(warnMsg, true);
                            }
                        }
                    } else if (be.preOverheatCued[i] && nextItemTemp < effOverheat - 75.0f) {
                        be.preOverheatCued[i] = false;
                    }
                }
                float scorchOver = profile != null ? com.example.mod_template.smith.ForgeWork.effectiveOverheatTemp(stack, profile) : 9999f;
                if (profile != null && nextItemTemp > scorchOver
                    && com.example.mod_template.smith.ForgeWork.isBlank(stack)
                    && !com.example.mod_template.smith.ForgeWork.isBare(stack)
                    && !com.example.mod_template.smith.ForgeWork.isFinishing(stack)) {
                    boolean ruinedBefore = com.example.mod_template.smith.ForgeWork.isRuined(stack);
                    if (!ruinedBefore) {
                        int forgeLvl = 0;
                        if (level instanceof ServerLevel sl) {
                            for (var sp : sl.players()) {
                                if (sp.distanceToSqr(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5) <= 49.0) {
                                    forgeLvl = Math.max(forgeLvl, com.example.mod_template.alchemy.ProfessionEffects.level(
                                        sp, com.example.mod_template.alchemy.ProfessionEffects.SCORCH_WARD));
                                }
                            }
                        }
                        float resist = com.example.mod_template.alchemy.ProfessionEffects.scorchResistFactor(forgeLvl);
                        float delta = ForgeMetalLogic.scorchDeltaPerTick(nextItemTemp, scorchOver, resist);
                        int stageBefore = com.example.mod_template.smith.ForgeWork.scorchStage(
                            com.example.mod_template.smith.ForgeWork.scorch(stack));
                        float after = com.example.mod_template.smith.ForgeWork.addScorch(stack, delta);
                        int stageAfter = com.example.mod_template.smith.ForgeWork.scorchStage(after);
                        dirty = true;
                        if (level instanceof ServerLevel sl) {
                            Direction facing = state.getValue(ForgeHearthBlock.FACING);
                            double gx = i == 0 ? 10.6 : i == 1 ? 16.0 : 21.4;
                            double[] spPos = localGlobalToWorld(pos, facing, gx, 21.6, 15.4);
                            if (sl.getGameTime() % 4 == 0) {
                                sl.sendParticles(stageAfter >= 2 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE,
                                    spPos[0], spPos[1], spPos[2], stageAfter >= 1 ? 2 : 1, 0.08, 0.04, 0.08, 0.015);
                                if (stageAfter >= 1 || nextItemTemp - scorchOver > 25.0f) {
                                    sl.sendParticles(ParticleTypes.LAVA, spPos[0], spPos[1], spPos[2], 1, 0.06, 0.02, 0.06, 0.01);
                                }
                            }
                            if (stageAfter > stageBefore) {
                                forceSync = true;
                                var snd = stageAfter >= 3 ? net.minecraft.sounds.SoundEvents.ITEM_BREAK
                                    : stageAfter == 2 ? net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH
                                    : net.minecraft.sounds.SoundEvents.CAMPFIRE_CRACKLE;
                                sl.playSound(null, pos, snd, net.minecraft.sounds.SoundSource.BLOCKS,
                                    stageAfter >= 2 ? 0.85f : 0.7f, stageAfter >= 3 ? 0.6f : 1.25f);
                                sl.sendParticles(ParticleTypes.LARGE_SMOKE, spPos[0], spPos[1] + 0.05, spPos[2],
                                    4 + stageAfter * 3, 0.12, 0.06, 0.12, 0.025);
                                var color = stageAfter >= 3 ? net.minecraft.ChatFormatting.DARK_RED
                                    : stageAfter == 2 ? net.minecraft.ChatFormatting.RED
                                    : net.minecraft.ChatFormatting.YELLOW;
                                var msg = net.minecraft.network.chat.Component.translatable(
                                    "message.mod_template.forge.overheat_" + stageAfter).withStyle(color);
                                for (var sp : sl.players()) {
                                    if (sp.distanceToSqr(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5) <= 64.0) {
                                        sp.displayClientMessage(msg, true);
                                    }
                                }
                            }
                        }
                    } else if (level instanceof ServerLevel sl && sl.getGameTime() % 12 == 0) {
                        Direction facing = state.getValue(ForgeHearthBlock.FACING);
                        double gx = i == 0 ? 10.6 : i == 1 ? 16.0 : 21.4;
                        double[] spPos = localGlobalToWorld(pos, facing, gx, 21.5, 15.4);
                        sl.sendParticles(ParticleTypes.SMOKE, spPos[0], spPos[1], spPos[2], 1, 0.06, 0.03, 0.06, 0.01);
                    }
                }
            }
        }
        if (forceSync) {
            be.syncToClients();
        }

        // Sync visual HEAT_STAGE (0..4) across the 4 firepot cells & controller for live coal glow + light!
        int desiredStage = ForgeMetalLogic.heatStageFor(be.lit, be.hearthTempC);
        if (state.getValue(ForgeHearthBlock.HEAT_STAGE) != desiredStage) {
            be.updateFirepotHeatStage(level, pos, state, desiredStage);
            dirty = true;
        }

        if (dirty) {
            be.setChanged();
        }

        be.syncTicker++;
        if (be.syncTicker >= 8) {
            be.syncTicker = 0;
            if (be.lit || be.hearthTempC > ForgeMetalLogic.AMBIENT_TEMP_C + 1.0f || hasAnyMetal) {
                be.syncToClients();
            }
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, ForgeHearthBlockEntity be) {
        be.prevBellowsAnim = be.bellowsAnimTicks;
        if (be.bellowsAnimTicks > 0) {
            be.bellowsAnimTicks--;
        }
    }

    private void updateFirepotHeatStage(Level level, BlockPos originPos, BlockState originState, int stage) {
        Direction facing = originState.getValue(ForgeHearthBlock.FACING);
        level.setBlock(originPos, originState.setValue(ForgeHearthBlock.HEAT_STAGE, stage), Block.UPDATE_ALL);
        for (ForgeHearthBlock.HearthPart part : ForgeHearthBlock.HearthPart.values()) {
            if (part.isFirepot()) {
                BlockPos cellPos = ForgeHearthBlock.partPos(originPos, facing, part);
                BlockState cellState = level.getBlockState(cellPos);
                if (cellState.is(originState.getBlock()) && cellState.getValue(ForgeHearthBlock.PART) == part) {
                    level.setBlock(cellPos, cellState.setValue(ForgeHearthBlock.HEAT_STAGE, stage), Block.UPDATE_ALL);
                }
            }
        }
    }

    public boolean addFuel(int ticks) {
        return addFuel(ticks, 1) > 0;
    }

    /** Pours up to {@code count} pieces of fuel worth {@code ticks} each; returns how many went in. */
    public int addFuel(int ticks, int count) {
        int used = 0;
        while (used < count && ticks > 0 && fuelTicks < ForgeMetalLogic.MAX_FUEL_TICKS) {
            fuelTicks = Math.min(ForgeMetalLogic.MAX_FUEL_TICKS, fuelTicks + ticks);
            used++;
        }
        heapTicks = Math.max(heapTicks, fuelTicks);
        if (used > 0) {
            setChanged();
            syncToClients();
        }
        return used;
    }



    public boolean ignite() {
        if (lit || fuelTicks <= 0) {
            return false;
        }
        lit = true;
        hearthTempC = Math.max(hearthTempC, 340.0f);
        airflow = Math.max(airflow, 0.20f);
        if (level != null && !level.isClientSide) {
            int stage = ForgeMetalLogic.heatStageFor(lit, hearthTempC);
            updateFirepotHeatStage(level, worldPosition, getBlockState(), stage);
        }
        setChanged();
        syncToClients();
        return true;
    }

    public boolean extinguish() {
        boolean changed = lit || hearthTempC > ForgeMetalLogic.AMBIENT_TEMP_C + 5.0f;
        lit = false;
        airflow = 0.0f;
        hearthTempC = ForgeMetalLogic.AMBIENT_TEMP_C;
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (workpieceTempsC[i] > ForgeMetalLogic.AMBIENT_TEMP_C + 5.0f) {
                changed = true;
            }
            workpieceTempsC[i] = ForgeMetalLogic.AMBIENT_TEMP_C;
            readyCued[i] = false;
            preOverheatCued[i] = false;
        }
        if (changed && level != null && !level.isClientSide) {
            updateFirepotHeatStage(level, worldPosition, getBlockState(), 0);
            setChanged();
            syncToClients();
        }
        return changed;
    }

    /** Pumps the giant side-mounted leather bellows: animates boards, injects blast airflow, and erupts sparks! */
    public void pumpBellows() {
        pumpBellows(1f);
    }

    /** {@code boost}: «Ковальські міхи» heat the hearth 15/30% more with each pump. */
    public void pumpBellows(float boost) {
        bellowsAnimTicks = BELLOWS_ANIM_DURATION;
        if (lit) {
            airflow = ForgeMetalLogic.pumpAirflow(airflow);
            hearthTempC = Math.min(flame.maxBlastTempC(), hearthTempC + (48.0f + flame.id() * 16.0f) * boost);
            if (level instanceof ServerLevel sl) {
                Direction facing = getBlockState().getValue(ForgeHearthBlock.FACING);
                // Grand firepot heart in world coords: GX=16.0, GY=21.2, GZ=14.0 (gentle speed so flames stay inside the mouth)
                double[] firePos = localGlobalToWorld(worldPosition, facing, 16.0, 21.2, 14.0);
                sl.sendParticles(flame.primaryParticle(), firePos[0], firePos[1], firePos[2], 12, 0.34, 0.08, 0.28, 0.016);
                sl.sendParticles(flame.emberParticle(), firePos[0], firePos[1] + 0.08, firePos[2], 5, 0.26, 0.05, 0.22, 0.014);
                // Lower coal firebox flare: always classic warm orange flames off the coal pile
                if (heapTicks > 0) {
                    double[] coalPos = localGlobalToWorld(worldPosition, facing, 16.0, 7.0, 13.0);
                    sl.sendParticles(ParticleTypes.FLAME, coalPos[0], coalPos[1], coalPos[2], 5, 0.28, 0.06, 0.20, 0.012);
                }
                // Tall centered chimney flue plume (GX=16.0, GY=48.6, GZ=8.5)
                double[] fluePos = localGlobalToWorld(worldPosition, facing, 16.0, 48.6, 8.5);
                sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, fluePos[0], fluePos[1], fluePos[2], 4, 0.16, 0.06, 0.16, 0.05);
                if (hearthTempC >= 850.0f) {
                    sl.sendParticles(flame.primaryParticle(), fluePos[0], fluePos[1], fluePos[2], 3, 0.12, 0.06, 0.12, 0.035);
                }
            }
        } else if (level instanceof ServerLevel sl) {
            Direction facing = getBlockState().getValue(ForgeHearthBlock.FACING);
            double[] firePos = localGlobalToWorld(worldPosition, facing, 16.0, 20.8, 14.0);
            sl.sendParticles(ParticleTypes.SMOKE, firePos[0], firePos[1], firePos[2], 6, 0.32, 0.06, 0.24, 0.015);
        }
        setChanged();
        syncToClients();
    }

    public boolean insertMetal(ItemStack single, float tempC) {
        if (single.isEmpty()) {
            return false;
        }
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (workpieces[i].isEmpty()) {
                ItemStack copy = single.copyWithCount(1);
                ForgeMetalLogic.clearStackTemperature(copy);
                workpieces[i] = copy;
                workpieceTempsC[i] = Mth.clamp(tempC, ForgeMetalLogic.AMBIENT_TEMP_C, ForgeMetalLogic.MAX_INFUSED_TEMP_C);
                ForgeMetalLogic.MetalProfile prof = ForgeMetalLogic.profileFor(copy);
                if (prof != null) {
                    boolean rawWeld = com.example.mod_template.smith.ForgeWork.requiresWeldHeat(copy);
                    float effMin = rawWeld
                        ? com.example.mod_template.smith.ForgeWork.minWeldTempC(prof)
                        : com.example.mod_template.smith.ForgeWork.effectiveMinForgeTemp(copy, prof);
                    float effOver = com.example.mod_template.smith.ForgeWork.effectiveOverheatTemp(copy, prof);
                    boolean flameOk = rawWeld || !com.example.mod_template.smith.ForgeWork.isBlank(copy)
                        || flame == com.example.mod_template.smith.ForgeWork.requiredFlame(copy);
                    boolean latched = com.example.mod_template.smith.ForgeWork.needsReheat(copy);
                    readyCued[i] = flameOk && !latched && workpieceTempsC[i] >= effMin + (rawWeld ? 25.0f : 65.0f);
                    preOverheatCued[i] = workpieceTempsC[i] >= effOver - 35.0f;
                } else {
                    readyCued[i] = false;
                    preOverheatCued[i] = false;
                }
                setChanged();
                syncToClients();
                return true;
            }
        }
        return false;
    }

    @Nullable
    public ExtractedMetal extractHottestMetal() {
        int bestIdx = -1;
        float bestTemp = -1.0f;
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (!workpieces[i].isEmpty() && workpieceTempsC[i] > bestTemp) {
                bestTemp = workpieceTempsC[i];
                bestIdx = i;
            }
        }
        if (bestIdx < 0) {
            return null;
        }
        ItemStack extracted = workpieces[bestIdx];
        float temp = workpieceTempsC[bestIdx];
        // Final boundary-tick sync so a blank pulled right as it crosses minForge always carries its flame & clears needsReheat
        if (lit && !extracted.isEmpty() && com.example.mod_template.smith.ForgeWork.isBlank(extracted)
            && !com.example.mod_template.smith.ForgeWork.needsMidQuench(extracted)) {
            ForgeMetalLogic.MetalProfile prof = ForgeMetalLogic.profileFor(extracted);
            if (prof != null && temp >= Math.min(prof.minForgeTempC() - 120.0f, 480.0f)) {
                com.example.mod_template.smith.ForgeWork.setHeatedFlame(extracted, flame);
                if (flame == com.example.mod_template.smith.ForgeWork.requiredFlame(extracted)
                    && temp >= com.example.mod_template.smith.ForgeWork.effectiveMinForgeTemp(extracted, prof)) {
                    com.example.mod_template.smith.ForgeWork.setNeedsReheat(extracted, false);
                }
            }
        }
        workpieces[bestIdx] = ItemStack.EMPTY;
        workpieceTempsC[bestIdx] = ForgeMetalLogic.AMBIENT_TEMP_C;
        readyCued[bestIdx] = false;
        preOverheatCued[bestIdx] = false;
        setChanged();
        syncToClients();
        return new ExtractedMetal(extracted, temp);
    }

    public boolean hasAnyWorkpiece() {
        for (ItemStack s : workpieces) {
            if (!s.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public void dropAllWorkpieces(Level level, BlockPos pos) {
        long now = level.getGameTime();
        Direction facing = getBlockState().getValue(ForgeHearthBlock.FACING);
        double[] drop = localGlobalToWorld(pos, facing, 16.0, 22.0, 14.0);
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (!workpieces[i].isEmpty()) {
                ItemStack stack = workpieces[i].copy();
                ForgeMetalLogic.writeStackTemperature(stack, workpieceTempsC[i], now);
                Containers.dropItemStack(level, drop[0], drop[1], drop[2], stack);
                workpieces[i] = ItemStack.EMPTY;
                workpieceTempsC[i] = ForgeMetalLogic.AMBIENT_TEMP_C;
            }
        }
    }

    public int fuelTicks() {
        return fuelTicks;
    }

    /** The coal heap's size: what was laid in, until it has burnt out. */
    public int heapTicks() {
        return fuelTicks > 0 ? Math.max(heapTicks, fuelTicks) : 0;
    }

    /** Sets the fuel outright, as if burnt down to it (tests and showcases); 0 empties the hearth. */
    public void setFuelTicks(int ticks) {
        fuelTicks = Math.max(0, Math.min(ForgeMetalLogic.MAX_FUEL_TICKS, ticks));
        heapTicks = fuelTicks == 0 ? 0 : Math.max(heapTicks, fuelTicks);
        setChanged();
        syncToClients();
    }

    public boolean isLit() {
        return lit;
    }

    public float hearthTempC() {
        return hearthTempC;
    }

    public float airflow() {
        return airflow;
    }

    public ForgeFlame flame() {
        return flame;
    }

    public int flameTicks() {
        return flameTicks;
    }

    /**
     * Infuses the upper firepot with an elemental flame bed (Soul Sand, Amethyst Block, Magma Block, Crying Obsidian /
     * Dragon's Breath). Lower coal firebox fuel stays separate and must still be loaded at the bottom alcove.
     */
    public boolean infuseFlame(ForgeFlame next) {
        if (next == null) {
            return false;
        }
        if (next == ForgeFlame.COAL) {
            if (flame == ForgeFlame.COAL) {
                return false;
            }
            resetCoalBed();
            setChanged();
            syncToClients();
            return true;
        }
        if (flame == next && flameTicks >= next.infusionTicks() - 1200) {
            return false;
        }
        flame = next;
        flameTicks = next.infusionTicks();
        for (int i = 0; i < SLOT_COUNT; i++) {
            readyCued[i] = false;
        }
        setChanged();
        syncToClients();
        return true;
    }

    private void resetCoalBed() {
        flame = ForgeFlame.COAL;
        flameTicks = 0;
        hearthTempC = Math.min(hearthTempC, ForgeMetalLogic.MAX_BLAST_TEMP_C);
        java.util.Arrays.fill(readyCued, false);
    }

    public ItemStack workpiece(int slot) {
        return slot >= 0 && slot < SLOT_COUNT ? workpieces[slot] : ItemStack.EMPTY;
    }

    public float workpieceTempC(int slot) {
        return slot >= 0 && slot < SLOT_COUNT ? workpieceTempsC[slot] : ForgeMetalLogic.AMBIENT_TEMP_C;
    }

    /** Returns smooth 0..1 bellows compression curve (0 = resting open, 1 = fully squeezed down). */
    public float bellowsCompression(float partialTick) {
        if (bellowsAnimTicks <= 0 && prevBellowsAnim <= 0.01f) {
            return 0.0f;
        }
        float remaining = Mth.lerp(partialTick, prevBellowsAnim, bellowsAnimTicks);
        float progress = 1.0f - Mth.clamp(remaining / (float) BELLOWS_ANIM_DURATION, 0.0f, 1.0f);
        if (progress < 0.38f) {
            return Mth.sin((progress / 0.38f) * (Mth.PI * 0.5f));
        }
        return Mth.cos(((progress - 0.38f) / 0.62f) * (Mth.PI * 0.5f));
    }

    /** Transforms global forge pixel coords (gx in [0..48], gy in [0..48], gz in [0..32]) relative to X0_Y0_Z0 into world coords. */
    public static double[] localGlobalToWorld(BlockPos originPos, Direction facing, double gx, double gy, double gz) {
        double lx = gx / 16.0;
        double ly = gy / 16.0;
        double lz = gz / 16.0;
        return switch (facing) {
            case WEST  -> new double[] { originPos.getX() + (1.0 - lz), originPos.getY() + ly, originPos.getZ() + lx };
            case NORTH -> new double[] { originPos.getX() + (1.0 - lx), originPos.getY() + ly, originPos.getZ() + (1.0 - lz) };
            case EAST  -> new double[] { originPos.getX() + lz,         originPos.getY() + ly, originPos.getZ() + (1.0 - lx) };
            default    -> new double[] { originPos.getX() + lx,         originPos.getY() + ly, originPos.getZ() + lz };
        };
    }

    private void syncToClients() {
        if (level instanceof ServerLevel sl) {
            BlockState state = getBlockState();
            sl.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
            Packet<ClientGamePacketListener> pkt = getUpdatePacket();
            if (pkt != null) {
                for (var sp : sl.getChunkSource().chunkMap.getPlayers(new net.minecraft.world.level.ChunkPos(worldPosition), false)) {
                    sp.connection.send(pkt);
                }
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("FuelTicks", fuelTicks);
        tag.putInt("HeapTicks", heapTicks);
        tag.putBoolean("Lit", lit);
        tag.putFloat("HearthTempC", hearthTempC);
        tag.putFloat("Airflow", airflow);
        tag.putInt("BellowsAnim", bellowsAnimTicks);
        tag.putInt("Flame", flame.id());
        tag.putInt("FlameTicks", flameTicks);

        ListTag items = new ListTag();
        for (int i = 0; i < SLOT_COUNT; i++) {
            CompoundTag slotTag = new CompoundTag();
            slotTag.putInt("Slot", i);
            slotTag.putFloat("TempC", workpieceTempsC[i]);
            if (!workpieces[i].isEmpty()) {
                Tag saved = workpieces[i].save(registries);
                if (saved instanceof CompoundTag itemCompound) {
                    slotTag.put("Item", itemCompound);
                }
            }
            items.add(slotTag);
        }
        tag.put("Workpieces", items);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fuelTicks = Math.max(0, tag.getInt("FuelTicks"));
        heapTicks = tag.contains("HeapTicks") ? Math.max(0, tag.getInt("HeapTicks")) : fuelTicks;
        lit = tag.getBoolean("Lit");
        hearthTempC = Mth.clamp(tag.getFloat("HearthTempC"), ForgeMetalLogic.AMBIENT_TEMP_C, ForgeMetalLogic.MAX_INFUSED_TEMP_C);
        airflow = Mth.clamp(tag.getFloat("Airflow"), 0.0f, 1.0f);
        flame = ForgeFlame.byId(tag.getInt("Flame"));
        flameTicks = Math.max(0, tag.getInt("FlameTicks"));
        if (flame != ForgeFlame.COAL && flameTicks <= 0) {
            flame = ForgeFlame.COAL;
        }
        int incomingAnim = Math.max(0, tag.getInt("BellowsAnim"));
        if (incomingAnim > bellowsAnimTicks) {
            bellowsAnimTicks = incomingAnim;
        }

        for (int i = 0; i < SLOT_COUNT; i++) {
            workpieces[i] = ItemStack.EMPTY;
            workpieceTempsC[i] = ForgeMetalLogic.AMBIENT_TEMP_C;
        }
        ListTag items = tag.getList("Workpieces", Tag.TAG_COMPOUND);
        for (int idx = 0; idx < items.size(); idx++) {
            CompoundTag slotTag = items.getCompound(idx);
            int slot = slotTag.getInt("Slot");
            if (slot >= 0 && slot < SLOT_COUNT) {
                workpieceTempsC[slot] = Mth.clamp(slotTag.getFloat("TempC"), ForgeMetalLogic.AMBIENT_TEMP_C, ForgeMetalLogic.MAX_INFUSED_TEMP_C);
                if (slotTag.contains("Item", Tag.TAG_COMPOUND)) {
                    workpieces[slot] = ItemStack.parseOptional(registries, slotTag.getCompound("Item"));
                }
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    @Nullable
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
