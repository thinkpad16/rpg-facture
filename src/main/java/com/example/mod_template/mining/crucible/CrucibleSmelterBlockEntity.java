package com.example.mod_template.mining.crucible;

import com.example.mod_template.mining.MinerData;
import com.example.mod_template.mining.Mining;
import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.registry.ModBlockEntities;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * BlockEntity for the Miner's 3D {@link CrucibleSmelterBlock} («Плавильня / Тигель Шахтаря»):
 * batch-melts 1–8 same-quality raw ores into a glowing molten pool tinted by ore tier, then pours clean
 * {@code ★–★★★★} ingots via an interactive in-world pour trial with server-safe multiplayer locking.
 */
public final class CrucibleSmelterBlockEntity extends BlockEntity {

    public static final int MAX_BATCH = 8;
    public static final int MAX_FUEL = 3600;

    private ItemStack oreStack = ItemStack.EMPTY;
    private int fuelTicks;
    private float meltProgress;
    private int meltDuration;
    private float speedBonus = 1.0f;
    private boolean molten;
    private long lastStokeTick = -100L;
    private int syncTicker;

    // Transient server-side multiplayer lock during an active in-world pour minigame
    @Nullable
    private UUID activePourer;
    private long pourLockedUntil;

    public CrucibleSmelterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CRUCIBLE_SMELTER, pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, CrucibleSmelterBlockEntity be) {
        boolean litBefore = state.getValue(CrucibleSmelterBlock.LIT);
        boolean moltenBefore = state.getValue(CrucibleSmelterBlock.MOLTEN);
        boolean dirty = false;

        if (!be.oreStack.isEmpty() && !be.molten && be.fuelTicks > 0) {
            be.fuelTicks = Math.max(0, be.fuelTicks - 1);
            be.meltProgress += Math.max(1.0f, be.speedBonus);
            dirty = true;

            if (level instanceof ServerLevel sl && level.getGameTime() % 6L == 0L) {
                StationRecipe entry = CrucibleRecipes.forRaw(be.oreStack);
                int rgb = entry != null ? entry.numbers().rgb(0xFF8A28) : 0xFF8A28;
                Vector3f c = new Vector3f(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f);
                sl.sendParticles(new DustParticleOptions(c, 0.9f),
                    pos.getX() + 0.5, pos.getY() + 0.96, pos.getZ() + 0.5, 2, 0.16, 0.04, 0.16, 0.01);
                sl.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.02, pos.getZ() + 0.5, 1, 0.12, 0.03, 0.12, 0.015);
            }

            if (be.meltProgress >= Math.max(20, be.meltDuration)) {
                be.meltProgress = Math.max(20, be.meltDuration);
                be.molten = true;
                level.playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 0.55f, 1.42f);
                level.playSound(null, pos, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 0.75f, 1.1f);
                if (level instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5, 8, 0.18, 0.06, 0.18, 0.04);
                }
                dirty = true;
            }
        } else if (be.molten && level instanceof ServerLevel sl && level.getGameTime() % 10L == 0L) {
            sl.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.96, pos.getZ() + 0.5, 1, 0.14, 0.02, 0.14, 0.01);
        }

        boolean litNow = be.fuelTicks > 0 && (!be.oreStack.isEmpty() || be.molten);
        if (litNow != litBefore || be.molten != moltenBefore) {
            level.setBlock(pos, state.setValue(CrucibleSmelterBlock.LIT, litNow)
                .setValue(CrucibleSmelterBlock.MOLTEN, be.molten), Block.UPDATE_ALL);
            dirty = true;
        }

        if (dirty) {
            be.setChanged();
        }
        be.syncTicker++;
        if (be.syncTicker >= 5 && (dirty || (!be.oreStack.isEmpty() && be.fuelTicks > 0))) {
            be.syncTicker = 0;
            be.syncToClients();
        }
    }

    public boolean addFuel(int ticks) {
        if (ticks <= 0 || fuelTicks >= MAX_FUEL) {
            return false;
        }
        fuelTicks = Math.min(MAX_FUEL, fuelTicks + ticks);
        setChanged();
        syncToClients();
        return true;
    }

    /**
     * Loads up to {@code maxAdd} matching raw ores into the crucible (rejecting mixed qualities or molten batches).
     * Returns the exact number of items inserted.
     */
    public int addOre(ItemStack stack, int maxAdd, float playerSpeedBonus) {
        if (stack.isEmpty() || maxAdd <= 0 || molten) {
            return 0;
        }
        StationRecipe entry = CrucibleRecipes.forRaw(stack);
        if (entry == null) {
            return 0;
        }
        if (oreStack.isEmpty()) {
            int take = Math.min(Math.min(maxAdd, MAX_BATCH), stack.getCount());
            oreStack = stack.copyWithCount(take);
            meltDuration = CrucibleRecipes.meltTicks(entry, take);
            meltProgress = 0f;
            speedBonus = Math.max(1.0f, playerSpeedBonus);
            molten = false;
            setChanged();
            syncToClients();
            return take;
        }
        if (!ItemStack.isSameItemSameComponents(oreStack, stack) || oreStack.getCount() >= MAX_BATCH) {
            return 0;
        }
        int room = MAX_BATCH - oreStack.getCount();
        int take = Math.min(Math.min(maxAdd, room), stack.getCount());
        oreStack.grow(take);
        meltDuration = CrucibleRecipes.meltTicks(entry, oreStack.getCount());
        speedBonus = Math.max(speedBonus, playerSpeedBonus);
        setChanged();
        syncToClients();
        return take;
    }

    /** Active bellows stoke while melting: boosts melt progress cleanly with a short 10-tick cooldown. */
    public boolean stoke(long now, float playerSpeedBonus) {
        if (oreStack.isEmpty() || molten || fuelTicks <= 0 || now - lastStokeTick < 10L) {
            return false;
        }
        lastStokeTick = now;
        speedBonus = Math.max(speedBonus, playerSpeedBonus);
        meltProgress = Math.min(Math.max(20, meltDuration), meltProgress + 16.0f * speedBonus);
        setChanged();
        syncToClients();
        return true;
    }

    /** Safely extracts unmelted raw ores before the batch turns molten. */
    public ItemStack extractUnmelted() {
        if (oreStack.isEmpty() || molten) {
            return ItemStack.EMPTY;
        }
        ItemStack out = oreStack;
        oreStack = ItemStack.EMPTY;
        meltProgress = 0f;
        meltDuration = 0;
        setChanged();
        syncToClients();
        return out;
    }

    static boolean canSmelt(ServerPlayer player) {
        return player.isCreative() || ProfessionXp.practises(player, Profession.MINER);
    }

    public boolean tryLockPour(ServerPlayer player, long now) {
        if (!molten || oreStack.isEmpty() || !canSmelt(player)) {
            return false;
        }
        if (activePourer != null && !activePourer.equals(player.getUUID()) && now < pourLockedUntil
            && player.server.getPlayerList().getPlayer(activePourer) != null) {
            return false;
        }
        activePourer = player.getUUID();
        pourLockedUntil = now + com.example.mod_template.craft.CraftGame.ANSWER_TICKS;
        return true;
    }

    public boolean isLockedBy(ServerPlayer player, long now) {
        return activePourer != null && activePourer.equals(player.getUUID()) && now < pourLockedUntil && molten && !oreStack.isEmpty();
    }

    public void releasePourLock(ServerPlayer player) {
        if (activePourer != null && activePourer.equals(player.getUUID())) {
            activePourer = null;
            pourLockedUntil = 0L;
        }
    }

    /**
     * Finalizes the molten batch after the in-world Skim Slag &amp; Pour minigame (grade 0 = safe cancel, 1..3 = pour).
     * Returns the forged ingot stack (empty if cancelled).
     */
    public ItemStack finishPour(ServerPlayer player, int grade) {
        if (!isLockedBy(player, player.level().getGameTime())) return ItemStack.EMPTY;
        releasePourLock(player);
        if (grade <= 0 || !canSmelt(player)) {
            return ItemStack.EMPTY;
        }
        StationRecipe entry = CrucibleRecipes.forRaw(oreStack);
        if (entry == null) {
            return ItemStack.EMPTY;
        }
        int batchCount = oreStack.getCount();
        boolean hadQuality = OreQuality.has(oreStack);
        OreQuality inQ = OreQuality.read(oreStack);

        // Determine output quality (preserves ★★★ & ★★★★ on clean pour; purifies FRACTURED ★ -> ★★ 50% on flawless!)
        OreQuality outQ = inQ;
        boolean purified = false;
        boolean spoiled = false;
        if (grade >= 3 && hadQuality && inQ == OreQuality.FRACTURED && player.getRandom().nextBoolean()) {
            outQ = OreQuality.STANDARD;
            purified = true;
        } else if (grade == 1 && hadQuality && inQ.level() > OreQuality.STANDARD.level()) {
            outQ = OreQuality.of(inQ.level() - 1);
            spoiled = true;
        }

        // Server-balanced bonus ingot roll on flawless pour (batches >= 2, max +1 ingot — never infinite 2× printing!)
        int bonusIngot = 0;
        if (grade >= 3 && batchCount >= 2 && player.getRandom().nextFloat() < Mining.smeltBonusIngotChance(player)) {
            bonusIngot = 1;
        }

        ItemStack result = entry.result().copyWithCount(batchCount * entry.result().getCount() + bonusIngot);
        if (hadQuality || result.is(CrucibleRecipes.GRADED_METALS)) {
            OreQuality.write(result, hadQuality ? outQ : OreQuality.STANDARD);
        }

        // Clear molten batch atomically before granting items (zero dupe possible!)
        oreStack = ItemStack.EMPTY;
        meltProgress = 0f;
        meltDuration = 0;
        molten = false;
        setChanged();
        if (level != null) {
            BlockState st = getBlockState();
            if (st.getBlock() instanceof CrucibleSmelterBlock) {
                level.setBlock(worldPosition, st.setValue(CrucibleSmelterBlock.MOLTEN, false)
                    .setValue(CrucibleSmelterBlock.LIT, false), Block.UPDATE_ALL);
            }
            syncToClients();
        }

        if (ProfessionXp.practises(player, Profession.MINER)) {
            MinerData.of(player).countSmeltBatch();
            float mult = grade >= 3 ? 1.25f : grade == 2 ? 1.0f : 0.70f;
            int xp = Math.max(15, Math.round(batchCount * entry.numbers().xp() * mult));
            ProfessionXp.award(player, Profession.MINER, xp);
            com.example.mod_template.profession.Deed.SMELTED.done(player);
        }

        if (level instanceof ServerLevel sl) {
            sl.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.75f, 1.15f);
            sl.playSound(null, worldPosition, grade >= 3 ? SoundEvents.BELL_RESONATE : SoundEvents.ANVIL_USE,
                SoundSource.BLOCKS, 0.55f, grade >= 3 ? 1.52f : 1.15f);
            sl.sendParticles(ParticleTypes.CLOUD, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0,
                worldPosition.getZ() + 0.5, 10, 0.20, 0.08, 0.20, 0.025);
            if (grade >= 3) {
                sl.sendParticles(ParticleTypes.END_ROD, worldPosition.getX() + 0.5, worldPosition.getY() + 1.05,
                    worldPosition.getZ() + 0.5, 8, 0.22, 0.12, 0.22, 0.03);
            }
        }
        String key = bonusIngot > 0
            ? "message.mod_template.crucible.poured_bonus"
            : purified ? "message.mod_template.crucible.poured_purified"
            : spoiled ? "message.mod_template.crucible.poured_rough" : "message.mod_template.crucible.poured";
        player.displayClientMessage(Component.translatable(key, result.getCount(), result.getHoverName())
            .withStyle(grade >= 3 ? ChatFormatting.GOLD : grade == 2 ? ChatFormatting.GREEN : ChatFormatting.YELLOW), true);
        return result;
    }

    public void dropContents(Level level, BlockPos pos) {
        if (!oreStack.isEmpty()) {
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, oreStack.copy());
            oreStack = ItemStack.EMPTY;
            molten = false;
            meltProgress = 0f;
        }
    }

    public ItemStack oreStack() { return oreStack; }
    public int fuelTicks() { return fuelTicks; }
    public boolean isMolten() { return molten; }
    public float meltFraction() {
        if (molten) return 1.0f;
        if (oreStack.isEmpty() || meltDuration <= 0) return 0.0f;
        return Mth.clamp(meltProgress / (float) meltDuration, 0.0f, 1.0f);
    }

    public int moltenColorRgb() {
        StationRecipe e = CrucibleRecipes.forRaw(oreStack);
        return e != null ? e.numbers().rgb(0xFF8A28) : 0xFF8A28;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!oreStack.isEmpty()) {
            tag.put("Ore", oreStack.save(registries));
        }
        tag.putInt("Fuel", fuelTicks);
        tag.putFloat("Melt", meltProgress);
        tag.putInt("Duration", meltDuration);
        tag.putFloat("Speed", speedBonus);
        tag.putBoolean("Molten", molten);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        oreStack = tag.contains("Ore", Tag.TAG_COMPOUND)
            ? ItemStack.parseOptional(registries, tag.getCompound("Ore"))
            : ItemStack.EMPTY;
        fuelTicks = tag.getInt("Fuel");
        meltProgress = tag.getFloat("Melt");
        meltDuration = tag.getInt("Duration");
        speedBonus = tag.contains("Speed") ? Math.max(1.0f, tag.getFloat("Speed")) : 1.0f;
        molten = tag.getBoolean("Molten");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public void syncToClients() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }
}
