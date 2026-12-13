package com.example.mod_template.mining;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.ore.RpgOreBlockEntity;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.registry.ModItems;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

/** The miner's things: the gold pan, the seismic probe, and the perks that act on breaking, using and gems. */
public final class MiningContent {

    public static GoldPan GOLD_PAN;
    public static Seismoprobe SEISMOPROBE;

    private static final ThreadLocal<Boolean> EXTRA_BREAK = ThreadLocal.withInitial(() -> false);

    private MiningContent() {
    }

    public static void init() {
        GOLD_PAN = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("gold_pan"), new GoldPan(new Item.Properties().stacksTo(1).durability(256)));
        SEISMOPROBE = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("seismoprobe"),
            new Seismoprobe(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
        ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, ModTemplate.id("rpg_ores")))
            .register(entries -> {
                entries.accept(GOLD_PAN);
                entries.accept(SEISMOPROBE);
            });
        MinerData.ATTACHMENT.identifier();
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (player instanceof ServerPlayer sp && !EXTRA_BREAK.get()) {
                broken((ServerLevel) level, sp, pos, state);
            }
        });
        UseItemCallback.EVENT.register(MiningContent::awaken);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!level.isClientSide && player instanceof ServerPlayer sp && level.getBlockState(hit.getBlockPos()).is(Blocks.GRINDSTONE)) {
                return Polishing.start(sp, hand, hit.getBlockPos()) ? InteractionResult.SUCCESS : InteractionResult.PASS;
            }
            return InteractionResult.PASS;
        });
        MinerWorld.init();
        VeinGlow.init();
    }

    /** Perks on a block broken with a pickaxe: wide tunnel, cave-in, gem luck, careful tools. */
    private static void broken(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        ItemStack tool = player.getMainHandItem();
        if (!tool.is(ItemTags.PICKAXES) || player.isCreative()) {
            return;
        }
        if (Mining.spareTool(player) && tool.isDamaged()) {
            tool.setDamageValue(tool.getDamageValue() - 1);
        }
        if (Mining.rank(player, "wide_tunnel") > 0 && !player.isShiftKeyDown()) {
            BlockPos other = pos.getY() >= (int) Math.floor(player.getEyeY()) ? pos.below() : pos.above();
            if (Math.abs(player.getXRot()) < 50) {
                extraBreak(level, player, other, tool);
            }
        }
        int cave = Mining.rank(player, "cave_in");
        if (cave > 0 && state.is(ConventionalBlockTags.ORES) && player.getRandom().nextInt(100) < 10 * cave) {
            for (Direction d : Direction.values()) {
                if (level.getBlockState(pos.relative(d)).is(state.getBlock())) {
                    extraBreak(level, player, pos.relative(d), tool);
                    break;
                }
            }
        }
        if (Mining.rank(player, "pick_echo") > 0 && state.is(BlockTags.BASE_STONE_OVERWORLD)) {
            VeinGlow.echo(player, pos);
        }
        int luck = Mining.rank(player, "gem_luck");
        if (luck > 0 && state.is(BlockTags.BASE_STONE_OVERWORLD) && player.getRandom().nextInt(100) < luck) {
            Item gem = ModItems.coreFor(pos.getY() < 0 ? RpgOreTier.GLACITE : RpgOreTier.SUNBRASS);
            net.minecraft.world.level.block.Block.popResource(level, pos, new ItemStack(gem));
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8f, 1.4f);
        }
    }

    private static void extraBreak(ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack tool) {
        BlockState s = level.getBlockState(pos);
        if (s.isAir() || s.getDestroySpeed(level, pos) < 0 || !tool.isCorrectToolForDrops(s) || s.hasBlockEntity()) {
            return;
        }
        EXTRA_BREAK.set(true);
        try {
            player.gameMode.destroyBlock(pos);
        } finally {
            EXTRA_BREAK.set(false);
        }
    }

    /** «Король-під-Горою»: Shift+use with a pickaxe, once a day, wakes every eternal vein within 32 blocks. */
    private static InteractionResultHolder<ItemStack> awaken(Player player, Level level, net.minecraft.world.InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide || !player.isShiftKeyDown() || !held.is(ItemTags.PICKAXES) || Mining.rank(player, "king_under_mountain") <= 0) {
            return InteractionResultHolder.pass(held);
        }
        ServerPlayer sp = (ServerPlayer) player;
        MinerData data = MinerData.of(sp);
        long day = level.getDayTime() / 24000L;
        if (data.kingDay == day) {
            sp.displayClientMessage(Component.translatable("message.mod_template.mining.king_wait"), true);
            return InteractionResultHolder.pass(held);
        }
        int woke = 0;
        for (RpgOreBlockEntity be : veinsNear((ServerLevel) level, player.blockPosition(), 32)) {
            woke += be.wakeUp() ? 1 : 0;
        }
        data.kingDay = day;
        level.playSound(null, player.blockPosition(), SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 1f, 0.6f);
        sp.displayClientMessage(Component.translatable("message.mod_template.mining.king", woke).withStyle(ChatFormatting.GOLD), true);
        return InteractionResultHolder.success(held);
    }

    /** The vein blocks (block entities) loaded within a radius. */
    public static java.util.List<RpgOreBlockEntity> veinsNear(Level level, BlockPos at, int radius) {
        java.util.List<RpgOreBlockEntity> out = new java.util.ArrayList<>();
        int cr = (radius >> 4) + 1;
        for (int dx = -cr; dx <= cr; dx++) {
            for (int dz = -cr; dz <= cr; dz++) {
                LevelChunk chunk = level.getChunkSource().getChunk((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, false);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof RpgOreBlockEntity ore && be.getBlockPos().distSqr(at) <= (double) radius * radius) {
                        out.add(ore);
                    }
                }
            }
        }
        return out;
    }

    @Nullable
    public static RpgOreBlockEntity nearestVein(Level level, BlockPos at, int radius) {
        RpgOreBlockEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (RpgOreBlockEntity be : veinsNear(level, at, radius)) {
            double d = be.getBlockPos().distSqr(at);
            if (d < bestD) {
                bestD = d;
                best = be;
            }
        }
        return best;
    }

    /** XP for a pan washed. */
    static void panned(ServerPlayer player, int units, int grade) {
        ProfessionXp.award(player, Profession.MINER, 1 + units / 2 + grade);
    }
}
