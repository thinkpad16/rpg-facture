package com.example.mod_template.gather;

import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The drying rack and its little game. Hang a stack of fresh herbs (mushrooms, moss, lilies, reeds, vitality herbs)
 * on one of the four hooks; it dries in about a minute. Twice while it dries the bunch curls up (it sways and
 * sparkles, a rustle sounds): right-click it within four seconds to turn it over. For a gatherer, both turns caught
 * make the bunch one quality step better, one turn a half chance; a turn missed costs nothing. Dried herbs keep their
 * quality and are marked dried (the alchemist's better ingredient).
 */
public final class DryingRackBlockEntity extends BlockEntity {

    public static final int HOOKS = 4;
    public static final int DRY_TICKS = 1200;
    public static final int CURL_WINDOW = 80;
    public static final int TURNS = 2;
    public static final String DRIED_KEY = "mod_template_dried";
    static final int[] DEW_FASTER = {0, 25, 50};
    static final int[] DEW_STEP = {0, 10, 20};

    private final ItemStack[] stacks = new ItemStack[HOOKS];
    private final int[] progress = new int[HOOKS];
    private final int[] total = new int[HOOKS];
    private final long[] curlEnd = new long[HOOKS];
    private final int[] turns = new int[HOOKS];
    private final int[] caught = new int[HOOKS];
    private final boolean[] done = new boolean[HOOKS];
    @Nullable
    private final UUID[] owner = new UUID[HOOKS];

    public DryingRackBlockEntity(BlockPos pos, BlockState state) {
        super(GatherContent.DRYING_RACK_BE, pos, state);
        java.util.Arrays.fill(stacks, ItemStack.EMPTY);
    }

    private static Set<Item> dryable;

    /** Fresh herbs that can be dried. */
    public static boolean dryable(ItemStack stack) {
        if (stack.isEmpty() || isDried(stack)) {
            return false;
        }
        if (dryable == null) {
            Set<Item> set = new HashSet<>();
            for (GatherKind kind : new GatherKind[]{GatherKind.HERB, GatherKind.MOSS, GatherKind.LILY, GatherKind.REED,
                GatherKind.VITALITY}) {
                for (int t = 0; t < kind.tiers(); t++) {
                    if (kind.drop(t) != null) {
                        set.add(kind.drop(t));
                    }
                }
            }
            dryable = set;
        }
        return dryable.contains(stack.getItem());
    }

    public static boolean isDried(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && !data.isEmpty() && data.copyTag().getBoolean(DRIED_KEY);
    }

    // ---- for the renderer
    public ItemStack stack(int hook) {
        return stacks[hook];
    }

    public boolean curled(int hook) {
        return curlEnd[hook] > 0;
    }

    public boolean dried(int hook) {
        return done[hook];
    }

    public float progress(int hook) {
        return total[hook] <= 0 ? 0 : Math.min(1f, progress[hook] / (float) total[hook]);
    }

    /** Which hook a click points at. */
    public int hookAt(Vec3 hit) {
        Direction facing = getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        double along = facing.getAxis() == Direction.Axis.Z ? hit.x - worldPosition.getX() : hit.z - worldPosition.getZ();
        int hook = (int) Math.floor((along * 16 - 1.75) / 3.25);
        return Math.max(0, Math.min(HOOKS - 1, hook));
    }

    /** A right-click: hang a bunch, turn a curled one, take a dried one (or, sneaking, any). */
    boolean use(Player player, InteractionHand hand, ItemStack held, BlockHitResult hit) {
        int hook = hookAt(hit.getLocation());
        if (level == null) {
            return false;
        }
        if (level.isClientSide) {
            return true;
        }
        ServerLevel sl = (ServerLevel) level;
        ItemStack on = stacks[hook];
        if (on.isEmpty()) {
            if (!dryable(held)) {
                if (!held.isEmpty()) {
                    player.displayClientMessage(Component.translatable("message.mod_template.drying.not_herb")
                        .withStyle(ChatFormatting.GRAY), true);
                }
                return !held.isEmpty();
            }
            // Exactly 1 item per hook (preserving all components; stack of 4 -> 3 in hand, 1 on hook)
            stacks[hook] = held.copyWithCount(1);
            if (!player.getAbilities().instabuild) {
                held.shrink(1);
            }
            owner[hook] = player.getUUID();
            int faster = player instanceof ServerPlayer sp ? Gathering.at(DEW_FASTER, Gathering.rank(sp, "dew_freshness")) : 0;
            total[hook] = DRY_TICKS * (100 - faster) / 100;
            progress[hook] = 0;
            curlEnd[hook] = 0;
            turns[hook] = 0;
            caught[hook] = 0;
            done[hook] = false;
            sl.playSound(null, worldPosition, SoundEvents.AZALEA_LEAVES_PLACE, SoundSource.BLOCKS, 0.8f, 1.1f);
            changed();
            return true;
        }
        if (curlEnd[hook] > 0) {
            curlEnd[hook] = 0;
            turns[hook]++;
            caught[hook]++;
            Vec3 at = hookPos(hook);
            sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.x, at.y, at.z, 8, 0.12, 0.12, 0.12, 0.02);
            sl.playSound(null, worldPosition, SoundEvents.AZALEA_LEAVES_HIT, SoundSource.BLOCKS, 0.9f, 1.4f);
            sl.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 0.5f, 1.6f);
            changed();
            return true;
        }
        if (done[hook] || player.isShiftKeyDown()) {
            ItemStack out = on.copy();
            clear(hook);
            if (!player.getInventory().add(out)) {
                player.drop(out, false);
            }
            sl.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.5f, 1.2f);
            changed();
            return true;
        }
        player.displayClientMessage(Component.translatable("message.mod_template.drying.wait",
            Math.round(progress(hook) * 100)).withStyle(ChatFormatting.GRAY), true);
        return true;
    }

    private void clear(int hook) {
        stacks[hook] = ItemStack.EMPTY;
        progress[hook] = 0;
        total[hook] = 0;
        curlEnd[hook] = 0;
        turns[hook] = 0;
        caught[hook] = 0;
        done[hook] = false;
        owner[hook] = null;
    }

    Vec3 hookPos(int hook) {
        Direction facing = getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        double along = (3.5 + 3 * hook) / 16.0;
        double x = facing.getAxis() == Direction.Axis.Z ? along : 0.5;
        double z = facing.getAxis() == Direction.Axis.Z ? 0.5 : along;
        return new Vec3(worldPosition.getX() + x, worldPosition.getY() + 0.55, worldPosition.getZ() + z);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, DryingRackBlockEntity be) {
        ServerLevel sl = (ServerLevel) level;
        long now = level.getGameTime();
        boolean changed = false;
        for (int h = 0; h < HOOKS; h++) {
            if (be.stacks[h].isEmpty() || be.done[h]) {
                continue;
            }
            if (be.curlEnd[h] > 0) {
                if (now >= be.curlEnd[h]) {
                    be.curlEnd[h] = 0;
                    be.turns[h]++;
                    changed = true;
                } else if (now % 10 == 0) {
                    Vec3 at = be.hookPos(h);
                    sl.sendParticles(ParticleTypes.WAX_ON, at.x, at.y, at.z, 3, 0.1, 0.12, 0.1, 0.01);
                }
                continue;
            }
            be.progress[h]++;
            int want = be.turns[h] + 1;
            if (be.turns[h] < TURNS && be.progress[h] >= be.total[h] * want / (TURNS + 1)) {
                be.curlEnd[h] = now + CURL_WINDOW;
                sl.playSound(null, pos, SoundEvents.AZALEA_LEAVES_STEP, SoundSource.BLOCKS, 1.0f, 0.7f);
                changed = true;
            } else if (be.progress[h] >= be.total[h] && be.turns[h] >= TURNS) {
                be.finish(sl, h);
                changed = true;
            }
        }
        if (changed) {
            be.changed();
        }
    }

    /** A bunch is dry: marked dried; a gatherer's well-turned bunch gets a quality step better. */
    private void finish(ServerLevel sl, int h) {
        done[h] = true;
        ItemStack s = stacks[h];
        CustomData.update(DataComponents.CUSTOM_DATA, s, tag -> tag.putBoolean(DRIED_KEY, true));
        ServerPlayer p = owner[h] == null ? null : sl.getServer().getPlayerList().getPlayer(owner[h]);
        if (p != null && ProfessionXp.practises(p, Profession.GATHERER)) {
            int chance = caught[h] >= TURNS ? 100 : caught[h] == 1 ? 50 : 0;
            int steps = sl.random.nextInt(100) < chance ? 1 : 0;
            if (sl.random.nextInt(100) < Gathering.at(DEW_STEP, Gathering.rank(p, "dew_freshness"))) {
                steps++;
            }
            // the rack lifts only up to the plant's ceiling (derived from the item's tier); an unknown item is not lifted
            HerbQuality.writeToStack(s, HerbQuality.byLevel(lifted(s, steps)));
            ProfessionXp.award(p, Profession.GATHERER, 2 + caught[h] * 2);
        }
        Vec3 at = hookPos(h);
        sl.sendParticles(ParticleTypes.COMPOSTER, at.x, at.y, at.z, 10, 0.12, 0.15, 0.12, 0.02);
        sl.playSound(null, worldPosition, SoundEvents.COMPOSTER_READY, SoundSource.BLOCKS, 0.6f, 1.3f);
    }

    /** The quality level of a bunch lifted by {@code steps}, never above its plant's ceiling (and never lowered). */
    static int lifted(ItemStack s, int steps) {
        int have = HerbQuality.readFromStack(s).level();
        int ceiling = GatherKind.ceilingOf(s);
        return ceiling < 0 ? have : Math.max(have, Math.min(ceiling, have + steps));
    }

    /** For tests: the hooks' state. */
    public int turns(int hook) {
        return turns[hook];
    }

    public int caught(int hook) {
        return caught[hook];
    }

    void dropAll() {
        if (level == null || level.isClientSide) {
            return;
        }
        for (int h = 0; h < HOOKS; h++) {
            if (!stacks[h].isEmpty()) {
                Block.popResource(level, worldPosition, stacks[h]);
                clear(h);
            }
        }
    }

    private void changed() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (int h = 0; h < HOOKS; h++) {
            CompoundTag t = new CompoundTag();
            if (!stacks[h].isEmpty()) {
                t.put("item", stacks[h].save(registries));
            }
            t.putInt("progress", progress[h]);
            t.putInt("total", total[h]);
            t.putLong("curl", curlEnd[h]);
            t.putInt("turns", turns[h]);
            t.putInt("caught", caught[h]);
            t.putBoolean("done", done[h]);
            if (owner[h] != null) {
                t.putUUID("owner", owner[h]);
            }
            list.add(t);
        }
        tag.put("hooks", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        net.minecraft.nbt.ListTag list = tag.getList("hooks", Tag.TAG_COMPOUND);
        for (int h = 0; h < HOOKS; h++) {
            CompoundTag t = h < list.size() ? list.getCompound(h) : new CompoundTag();
            stacks[h] = t.contains("item") ? ItemStack.parseOptional(registries, t.getCompound("item")) : ItemStack.EMPTY;
            progress[h] = t.getInt("progress");
            total[h] = t.getInt("total");
            curlEnd[h] = t.getLong("curl");
            turns[h] = t.getInt("turns");
            caught[h] = t.getInt("caught");
            done[h] = t.getBoolean("done");
            owner[h] = t.hasUUID("owner") ? t.getUUID("owner") : null;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
