package com.example.mod_template.mining;

import com.example.mod_template.compat.Claims;
import com.example.mod_template.ModTemplate;
import com.example.mod_template.ore.RpgOreBlock;
import com.example.mod_template.ore.RpgOreBlockEntity;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.unlock.Unlocks;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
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
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

/** The miner's tools, server-safe break guards, vanilla ore XP, perks, and King-under-the-Mountain blessing. */
public final class MiningContent {

    public static GoldPan GOLD_PAN;

    private static final ThreadLocal<Boolean> EXTRA_BREAK = ThreadLocal.withInitial(() -> false);
    private static final Map<UUID, Integer> BEFORE_DAMAGE = new HashMap<>();

    private MiningContent() {
    }

    public static void init() {
        GOLD_PAN = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("gold_pan"), new GoldPan(new Item.Properties().stacksTo(1).durability(256)));
        PanFinds.init();
        ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, ModTemplate.id("rpg_ores")))
            .register(entries -> {
                entries.accept(GOLD_PAN);
                PanFinds.all().forEach(entries::accept);
            });
        MinerData.ATTACHMENT.identifier();
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            BEFORE_DAMAGE.remove(handler.getPlayer().getUUID());
            com.example.mod_template.mining.crystal.CrystalCaveMobs.clearPlayer(handler.getPlayer().getUUID());
        });

        // Server guard: block Shift-mining / Silk-Touching locked RPG ore veins above Miner level & track real durability spend!
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> {
            if (player instanceof ServerPlayer sp && !sp.isCreative()) {
                if (state.getBlock() instanceof RpgOreBlock oreBlock) {
                    if (!Mining.check(sp, oreBlock.getTier(), oreBlock.isRegenerating())) {
                        return false;
                    }
                    ItemStack held = sp.getMainHandItem();
                    if (!held.is(ItemTags.PICKAXES) || RpgOreBlockEntity.getPickaxeLevel(held) < oreBlock.getTier().requiredPickaxeLevel()) {
                        sp.displayClientMessage(Component.translatable("message.mod_template.pickaxe_too_weak",
                            Component.translatable("hud.mod_template.inspect.ore.pick_" + oreBlock.getTier().requiredPickaxeLevel()),
                            oreBlock.getName()).withStyle(ChatFormatting.RED), true);
                        return false;
                    }
                } else if (state.getBlock() instanceof com.example.mod_template.mining.crystal.RpgCrystalBlock crystalBlock) {
                    if (!Mining.check(sp, crystalBlock.getTier(), false)) {
                        return false;
                    }
                    ItemStack held = sp.getMainHandItem();
                    if (!held.is(ItemTags.PICKAXES) || RpgOreBlockEntity.getPickaxeLevel(held) < crystalBlock.getTier().requiredPickaxeLevel()) {
                        sp.displayClientMessage(Component.translatable("message.mod_template.pickaxe_too_weak",
                            Component.translatable("hud.mod_template.inspect.ore.pick_" + crystalBlock.getTier().requiredPickaxeLevel()),
                            crystalBlock.getName()).withStyle(ChatFormatting.RED), true);
                        return false;
                    }
                }
                ItemStack tool = sp.getMainHandItem();
                if (tool.is(ItemTags.PICKAXES)) {
                    BEFORE_DAMAGE.put(sp.getUUID(), tool.getDamageValue());
                } else {
                    BEFORE_DAMAGE.remove(sp.getUUID());
                }
            }
            return true;
        });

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

    /** Perks &amp; vanilla ore XP on a block broken with a pickaxe: careful tools, wide tunnel, cave-in, echo, gem luck. */
    private static void broken(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        Integer prevDmg = BEFORE_DAMAGE.remove(player.getUUID());
        ItemStack tool = player.getMainHandItem();
        if (!tool.is(ItemTags.PICKAXES) || player.isCreative()) {
            return;
        }
        // Only spare durability if this break ACTUALLY consumed durability (never heal Unbreaking-saved hits!)
        if (prevDmg != null && tool.getDamageValue() > prevDmg && Mining.spareTool(player)) {
            tool.setDamageValue(Math.max(prevDmg, tool.getDamageValue() - 1));
        }
        // Modest server-safe Miner XP for breaking natural vanilla/modded block ores WITHOUT Silk Touch (prevents place-break loops)
        // an ore a player put down (silk-touched and placed again) pays nothing: no place-and-break loops
        boolean placedOre = state.is(ConventionalBlockTags.ORES) && com.example.mod_template.gather.WildForage.takePlaced(level, pos);
        if (state.is(ConventionalBlockTags.ORES) && !(state.getBlock() instanceof RpgOreBlock) && !placedOre
            && !hasSilkTouch(level, tool) && ProfessionXp.practises(player, Profession.MINER)) {
            int oreXp = vanillaOreXp(state);
            if (oreXp > 0) {
                ProfessionXp.award(player, Profession.MINER, oreXp);
            }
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
        boolean naturalStone = state.is(BlockTags.BASE_STONE_OVERWORLD)
            || state.is(BlockTags.BASE_STONE_NETHER)
            || state.is(Blocks.END_STONE);
        if (Mining.rank(player, "pick_echo") > 0 && naturalStone) {
            VeinGlow.echo(player, pos);
        }
        int luck = Mining.rank(player, "gem_luck");
        if (luck > 0 && naturalStone && player.getRandom().nextInt(100) < luck) {
            RpgOreTier gemTier = depthGemTier(pos.getY(), Unlocks.effectiveLevel(player, Profession.MINER), player.getRandom());
            ItemStack gemStack = new ItemStack(ModItems.coreFor(gemTier));
            OreQuality.write(gemStack, OreQuality.STANDARD);
            net.minecraft.world.level.block.Block.popResource(level, pos, gemStack);
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8f, 1.4f);
        }
    }

    private static boolean hasSilkTouch(ServerLevel level, ItemStack tool) {
        var holder = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(Enchantments.SILK_TOUCH);
        return holder.isPresent() && EnchantmentHelper.getItemEnchantmentLevel(holder.get(), tool) > 0;
    }

    private static int vanillaOreXp(BlockState state) {
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (id.contains("debris") || id.contains("diamond") || id.contains("emerald")) return 55;
        if (id.contains("gold") || id.contains("redstone") || id.contains("lapis")) return 35;
        if (id.contains("iron") || id.contains("copper") || id.contains("quartz")) return 25;
        if (id.contains("coal")) return 15;
        return 20;
    }

    private static RpgOreTier depthGemTier(int y, int minerLevel, net.minecraft.util.RandomSource rnd) {
        if (y < -48 && minerLevel >= 65 && rnd.nextInt(4) == 0) {
            return RpgOreTier.DRACONITE;
        }
        if (y < -40 && minerLevel >= 45) {
            return RpgOreTier.ASTRALITE;
        }
        if (y < -16 && minerLevel >= 25) {
            return RpgOreTier.VERDANTITE;
        }
        if (y < 16 && minerLevel >= 10) {
            return RpgOreTier.GLACITE;
        }
        return RpgOreTier.SUNBRASS;
    }

    private static void extraBreak(ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack tool) {
        BlockState s = level.getBlockState(pos);
        if (s.isAir() || s.getDestroySpeed(level, pos) < 0 || !tool.isCorrectToolForDrops(s) || s.hasBlockEntity()
            || !Claims.mayChange(player, pos)) { // asked first: the claims mod would scold for every block
            return;
        }
        EXTRA_BREAK.set(true);
        try {
            player.gameMode.destroyBlock(pos);
        } finally {
            EXTRA_BREAK.set(false);
        }
    }

    /**
     * «Король-під-Горою» (Lv 100): once per Minecraft day, Shift+RMB with a pickaxe grants 3 minutes of
     * «Благословення надр» (reveals all veins within 40 blocks + +15% ore/gem yield) AND wakes any eternal veins in 32b.
     */
    static InteractionResultHolder<ItemStack> awaken(Player player, Level level, net.minecraft.world.InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide || !player.isShiftKeyDown() || !held.is(ItemTags.PICKAXES) || Mining.rank(player, "king_under_mountain") <= 0) {
            return InteractionResultHolder.pass(held);
        }
        ServerPlayer sp = (ServerPlayer) player;
        MinerData data = MinerData.of(sp);
        long day = level.getDayTime() / 24000L;
        if (data.kingDay == day) {
            sp.displayClientMessage(Component.translatable("message.mod_template.mining.king_wait").withStyle(ChatFormatting.YELLOW), true);
            return InteractionResultHolder.pass(held);
        }
        int woke = 0;
        for (RpgOreBlockEntity be : veinsNear((ServerLevel) level, player.blockPosition(), 32)) {
            woke += be.wakeUp() ? 1 : 0;
        }
        data.kingDay = day;
        data.blessingUntil = level.getGameTime() + 20L * 180L; // 3 minutes of Blessing of the Depths
        VeinGlow.blessing(sp);
        level.playSound(null, player.blockPosition(), SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 1f, 0.72f);
        level.playSound(null, player.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.55f, 1.25f);
        sp.displayClientMessage(Component.translatable("message.mod_template.mining.king_blessing", woke)
            .withStyle(ChatFormatting.GOLD), true);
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

    /** Balanced server XP for a completed ~32s gold pan wash (grade 0 = cancelled -> 0 XP). */
    static void panned(ServerPlayer player, int units, int grade) {
        if (grade <= 0 || units <= 0) {
            return;
        }
        int xp = Math.max(30, (42 + 22 * grade) * units / 6);
        ProfessionXp.award(player, Profession.MINER, xp);
        com.example.mod_template.profession.Deed.PANNED.done(player);
    }
}
