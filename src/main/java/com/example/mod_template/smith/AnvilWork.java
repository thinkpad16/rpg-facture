package com.example.mod_template.smith;

import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.forge.ForgeHammerItem;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.forge.ForgeTongsItem;
import com.example.mod_template.net.ForgePayloads;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.unlock.Unlocks;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The rules of the forge anvil.
 *
 * <ul>
 *   <li>Right-click with any material: lay one on the anvil (sneaking: the whole stack). Empty hand: take the last back.</li>
 *   <li>Hammer, sneaking: switch the design among the pieces these materials make.</li>
 *   <li>Hammer: fuse the materials into a blank of the chosen design. With a hot blank on the anvil: beat it (the strike
 *       game). With a finished piece: a reminder to quench it.</li>
 *   <li>Tongs: take the blank or the finished piece, put a blank from the hearth back on the anvil.</li>
 * </ul>
 * Every click answers in the action bar with what the anvil holds and what is still missing.
 */
public final class AnvilWork {

    private AnvilWork() {
    }

    public static ItemInteractionResult use(ItemStack stack, Level level, BlockPos pos, Player player, InteractionHand hand,
                                            ForgeAnvilBlockEntity anvil) {
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        ServerPlayer sp = (ServerPlayer) player;
        long now = level.getGameTime();
        ItemStack work = anvil.work();

        if (stack.getItem() instanceof ForgeHammerItem) {
            if (!work.isEmpty()) {
                if (ForgeWork.isBare(work)) {
                    fitFromHeel(sp, anvil, pos); // the fittings laid out on the heel go on one by one
                } else if (ForgeWork.isBlank(work) && !ForgeWork.isForged(work)) {
                    startStriking(sp, anvil, pos, now);
                } else {
                    cue(level, pos, Cue.READY);
                }
                return ItemInteractionResult.SUCCESS;
            }
            List<ForgingRecipe> ready = ForgingRecipes.SERVER.readyToForge(anvil.materials());
            if (player.isShiftKeyDown() && ready.size() > 1) {
                anvil.setChoice((anvil.choice() + 1) % ready.size());
                level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.5f, 1.4f);
                return ItemInteractionResult.SUCCESS;
            }
            if (ready.isEmpty()) {
                cue(level, pos, Cue.NOPE);
                return ItemInteractionResult.SUCCESS;
            }
            ForgingRecipe recipe = ready.get(Math.floorMod(anvil.choice(), ready.size()));
            if (!Unlocks.canForge(player, recipe.result())) {
                cue(level, pos, Cue.LOCKED);
                return ItemInteractionResult.SUCCESS;
            }
            // only the metal goes into the blank: fittings laid beside it wait on the heel for after the quench
            List<ItemStack> taken = ForgingRecipes.takeToForge(recipe, anvil.materials());
            ItemStack blank = ForgeWork.makeBlank(recipe, taken, isSmith(sp), level.registryAccess());
            if (isSmith(sp)) {
                SmithPerks.stamp(blank, sp, recipe);
            }
            ForgeMetalLogic.writeStackTemperature(blank, ForgeMetalLogic.AMBIENT_TEMP_C, now);
            anvil.setChoice(0);
            anvil.setWork(blank);
            level.playSound(null, pos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.45f, 1.3f);
            return ItemInteractionResult.SUCCESS;
        }

        if (stack.getItem() instanceof ForgeTongsItem) {
            if (ForgeTongsItem.hasHeldMetal(stack)) {
                float temp = ForgeTongsItem.getHeldTemperature(stack, now);
                ItemStack held = ForgeTongsItem.getHeldMetal(stack, level.registryAccess());
                if (ForgeWork.isBlank(held) || ForgeWork.isUnsettled(held)) {
                    if (!work.isEmpty()) {
                        cue(level, pos, Cue.NOPE);
                        return ItemInteractionResult.SUCCESS;
                    }
                    ForgeTongsItem.clearHeldMetal(stack);
                    ForgeMetalLogic.writeStackTemperature(held, temp, now);
                    anvil.setWork(held);
                    level.playSound(null, pos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.35f, 1.6f);
                    if (ForgeWork.isBlank(held) && !ForgeWork.isBare(held)) {
                        startStriking(sp, anvil, pos, now);
                    }
                    return ItemInteractionResult.SUCCESS;
                }
                if (!work.isEmpty()) {
                    cue(level, pos, Cue.NOPE);
                    return ItemInteractionResult.SUCCESS;
                }
                ForgeMetalLogic.clearStackTemperature(held);
                if (anvil.addMaterial(held)) {
                    ForgeTongsItem.clearHeldMetal(stack);
                    level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.6f, 0.8f);
                }
                return ItemInteractionResult.SUCCESS;
            }
            if (!work.isEmpty()) {
                float temp = ForgeMetalLogic.readStackTemperature(work, now);
                ForgeMetalLogic.clearStackTemperature(work);
                ForgeTongsItem.clampMetal(stack, work, temp, now, level.registryAccess());
                anvil.setWork(ItemStack.EMPTY);
                anvil.setStriker(null);
                level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.5f, 1.4f);
                return ItemInteractionResult.SUCCESS;
            }
            return ItemInteractionResult.SUCCESS;
        }

        if (stack.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (stack.getItem() instanceof ForgeOilItem) {
            // «Змащування»: the finished piece lying on the anvil, rubbed with oil
            if (SmithOil.oilable(work)) {
                SmithOil.start(sp, pos, hand, anvil::work);
            } else {
                cue(level, pos, Cue.NOPE);
            }
            return ItemInteractionResult.SUCCESS;
        }
        if (ForgeWork.isBare(work)) {
            fit(stack, sp, anvil, pos, player.isShiftKeyDown());
            return ItemInteractionResult.SUCCESS;
        }
        if (!work.isEmpty()) {
            cue(level, pos, Cue.NOPE);
            return ItemInteractionResult.SUCCESS;
        }
        lay(stack, level, pos, sp, anvil);
        return ItemInteractionResult.SUCCESS;
    }

    // ---------------------------------------------------------------- fittings

    /** Puts a fitting from the hand on the bare blade (sneaking: as many of it as the blade still needs). */
    private static void fit(ItemStack stack, ServerPlayer player, ForgeAnvilBlockEntity anvil, BlockPos pos, boolean all) {
        ItemStack work = anvil.work();
        if (tooHotToFit(player, work, pos)) {
            return;
        }
        settleLoose(player, anvil, pos, work);
        for (ForgingRecipe.Part p : ForgeWork.missingFittings(work, ForgingRecipes.SERVER)) {
            if (!p.test(stack)) {
                continue;
            }
            int n = all ? Math.min(p.count(), stack.getCount()) : 1;
            ItemStack shown = stack.copyWithCount(1);
            if (!player.getAbilities().instabuild) {
                stack.shrink(n);
            }
            fitted(player, anvil, pos, work, p, shown, n);
            return;
        }
        cue(player.serverLevel(), pos, Cue.NOPE);
    }

    /** The hammer on a bare blade: puts on one fitting that lies on the heel. */
    private static void fitFromHeel(ServerPlayer player, ForgeAnvilBlockEntity anvil, BlockPos pos) {
        ItemStack work = anvil.work();
        if (tooHotToFit(player, work, pos)) {
            return;
        }
        if (settleLoose(player, anvil, pos, work) && ForgeWork.missingFittings(work, ForgingRecipes.SERVER).isEmpty()) {
            return; // the last fitting was left loose: now it is on, and the piece is whole
        }
        List<ForgingRecipe.Part> missing = ForgeWork.missingFittings(work, ForgingRecipes.SERVER);
        for (ItemStack m : anvil.materials()) {
            for (ForgingRecipe.Part p : missing) {
                if (!m.isEmpty() && p.test(m)) {
                    ItemStack shown = m.copyWithCount(1);
                    m.shrink(1);
                    anvil.materials().removeIf(ItemStack::isEmpty);
                    fitted(player, anvil, pos, work, p, shown, 1);
                    return;
                }
            }
        }
        cue(player.serverLevel(), pos, missing.isEmpty() ? Cue.READY : Cue.NOPE);
    }

    /** Fittings go on cold: a blade heated again would char a haft and burn a wrap. */
    private static boolean tooHotToFit(ServerPlayer player, ItemStack work, BlockPos pos) {
        if (ForgeMetalLogic.readStackTemperature(work, player.level().getGameTime()) < 150f) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        net.minecraft.world.phys.Vec3 mid = workCentre(level, pos);
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5f, 1.3f);
        level.sendParticles(ParticleTypes.SMOKE, mid.x, mid.y + 0.05, mid.z, 8, 0.2, 0.02, 0.2, 0.01);
        return true;
    }

    /** A fitting went on: heard and seen by its kind; with the last one the piece is whole. */
    private static void fitted(ServerPlayer player, ForgeAnvilBlockEntity anvil, BlockPos pos, ItemStack work,
                               ForgingRecipe.Part part, ItemStack shown, int n) {
        ServerLevel level = player.serverLevel();
        ForgeWork.fit(work, part.key(), n);
        net.minecraft.world.phys.Vec3 mid = workCentre(level, pos);
        String path = BuiltInRegistries.ITEM.getKey(shown.getItem()).getPath();
        level.sendParticles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, shown),
            mid.x, mid.y + 0.06, mid.z, 6, 0.18, 0.02, 0.18, 0.04);
        if (part.grip()) {
            // a haft driven home, a wrap pulled tight, a strap buckled
            net.minecraft.sounds.SoundEvent sound = path.contains("leather") || path.contains("hide")
                ? SoundEvents.ARMOR_EQUIP_LEATHER.value()
                : path.contains("string") || path.contains("wool") || path.contains("fur") ? SoundEvents.WOOL_PLACE
                : path.contains("bone") ? SoundEvents.BONE_BLOCK_PLACE : SoundEvents.WOOD_PLACE;
            level.playSound(null, pos, sound, SoundSource.BLOCKS, 0.8f, 1.15f);
            level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.12f, 1.9f);
        } else if (path.matches(".*(diamond|amethyst|crystal|tear|emerald|ruby|gem|shard|quartz|pearl).*")) {
            // a stone set in the metal
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0f, 1.3f);
            level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.1f, 2.0f);
            level.sendParticles(ParticleTypes.END_ROD, mid.x, mid.y + 0.08, mid.z, 5, 0.22, 0.03, 0.22, 0.01);
        } else {
            // a boss trophy worked into the metal: its power goes in
            level.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 0.9f, 0.9f);
            level.playSound(null, pos, SoundEvents.SOUL_ESCAPE.value(), SoundSource.BLOCKS, 0.7f, 1.1f);
            level.sendParticles(ParticleTypes.ENCHANT, mid.x, mid.y + 0.4, mid.z, 24, 0.3, 0.2, 0.3, 0.6);
            level.sendParticles(ParticleTypes.SOUL, mid.x, mid.y + 0.08, mid.z, 4, 0.2, 0.02, 0.2, 0.01);
        }
        if (isSmith(player)) {
            // «Насадка»: it sits loose until a blow of the hammer drives it home
            ForgeWork.loosen(work, n, part.grip(), player.getUUID(), level.getGameTime());
            anvil.setWork(work);
            return;
        }
        completeIfWhole(level, anvil, pos, work);
    }

    /** Fittings all on and none loose: the piece is whole. */
    private static void completeIfWhole(ServerLevel level, ForgeAnvilBlockEntity anvil, BlockPos pos, ItemStack work) {
        if (!ForgeWork.missingFittings(work, ForgingRecipes.SERVER).isEmpty() || ForgeWork.loose(work) != null) {
            anvil.setWork(work);
            return;
        }
        net.minecraft.world.phys.Vec3 mid = workCentre(level, pos);
        // the last fitting: the piece is whole
        anvil.setWork(ForgeWork.finish(work, true, level.registryAccess()));
        level.playSound(null, pos, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.9f, 1.1f);
        level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.3f, 1.8f);
        level.sendParticles(ParticleTypes.END_ROD, mid.x, mid.y + 0.12, mid.z, 6, 0.3, 0.04, 0.3, 0.02);
    }

    /** A fitting left loose (no blow came): it goes on as it sits, loose. True if there was one. */
    private static boolean settleLoose(ServerPlayer player, ForgeAnvilBlockEntity anvil, BlockPos pos, ItemStack work) {
        if (ForgeWork.loose(work) == null) {
            return false;
        }
        ForgeWork.seat(work, 1);
        player.serverLevel().playSound(null, pos, SoundEvents.CHAIN_STEP, SoundSource.BLOCKS, 0.6f, 1.2f);
        completeIfWhole(player.serverLevel(), anvil, pos, work);
        return true;
    }

    /**
     * «Насадка»: the hammer's blow on a loose fitting, graded by the client's game (0..1: loose, snug, tight). It is
     * heard by how well it went home; with the last one the piece is whole.
     */
    private static void seated(ServerPlayer player, ServerLevel level, BlockPos pos, ForgeAnvilBlockEntity anvil, float accuracy) {
        ItemStack work = anvil.work();
        CompoundTag loose = ForgeWork.isBare(work) ? ForgeWork.loose(work) : null;
        if (loose == null || !player.getUUID().equals(loose.getUUID("by"))) {
            return;
        }
        int grade = Math.max(1, Math.min(3, Math.round(accuracy * 3f)));
        ForgeWork.seat(work, grade);
        net.minecraft.world.phys.Vec3 mid = workCentre(level, pos);
        if (grade == 3) {
            level.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.35f, 1.7f);
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.BLOCKS, 0.9f, 1.4f);
            level.sendParticles(ParticleTypes.CRIT, mid.x, mid.y + 0.08, mid.z, 10, 0.15, 0.03, 0.15, 0.2);
        } else if (grade == 2) {
            level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.3f, 1.5f);
            level.sendParticles(ParticleTypes.CRIT, mid.x, mid.y + 0.08, mid.z, 4, 0.12, 0.02, 0.12, 0.1);
        } else {
            level.playSound(null, pos, SoundEvents.CHAIN_STEP, SoundSource.BLOCKS, 0.7f, 1.2f);
            level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.15f, 0.9f);
        }
        if (grade >= 2) {
            ProfessionXp.award(player, Profession.BLACKSMITH, grade - 1);
        }
        completeIfWhole(level, anvil, pos, work);
    }

    /**
     * Left click on the anvil with a material: lays it like a right click. A weapon with a spell (Spell Engine) casts
     * the spell on right click and never reaches the anvil, so this is how the piece to upgrade gets onto it.
     */
    public static boolean attack(ItemStack stack, Level level, BlockPos pos, Player player, ForgeAnvilBlockEntity anvil) {
        if (!(player instanceof ServerPlayer sp) || !anvil.work().isEmpty()) {
            return false;
        }
        return lay(stack, level, pos, sp, anvil);
    }

    private static boolean lay(ItemStack stack, Level level, BlockPos pos, ServerPlayer sp, ForgeAnvilBlockEntity anvil) {
        Player player = sp;
        ItemStack lay = player.isShiftKeyDown() ? stack.copy() : stack.copyWithCount(1);
        if (!anvil.addMaterial(lay)) {
            cue(level, pos, Cue.NOPE);
            return true;
        }
        if (!player.getAbilities().instabuild) {
            stack.shrink(lay.getCount());
        }
        anvil.setChoice(0);
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.6f, 0.8f);
        return true;
    }

    /** Empty hand: take back the last material, or a cold piece. */
    public static void takeBack(Level level, BlockPos pos, Player player, ForgeAnvilBlockEntity anvil) {
        if (level.isClientSide) {
            return;
        }
        ItemStack work = anvil.work();
        long now = level.getGameTime();
        if (!work.isEmpty()) {
            float temp = ForgeMetalLogic.readStackTemperature(work, now);
            if (temp >= ForgeMetalLogic.BURN_HAZARD_TEMP_C) {
                player.hurt(level.damageSources().hotFloor(), 1.5f);
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5f, 1.4f);
                return;
            }
            ForgeMetalLogic.clearStackTemperature(work);
            ForgeWork.settle(work);
            if (ForgeWork.isBare(work) && ForgeWork.loose(work) != null) {
                // taken up with a fitting still loose: it stays on as it sits
                ForgeWork.seat(work, 1);
                if (ForgeWork.missingFittings(work, ForgingRecipes.SERVER).isEmpty()) {
                    work = ForgeWork.finish(work, true, level.registryAccess());
                }
            }
            // a forged blade left to cool in the air: it becomes the piece, a star short of a quenched one
            give(player, ForgeWork.isForged(work) ? ForgeWork.finish(work, false, level.registryAccess()) : work);
            anvil.setWork(ItemStack.EMPTY);
            return;
        }
        ItemStack back = anvil.takeLastMaterial();
        if (!back.isEmpty()) {
            give(player, back);
            anvil.setChoice(0);
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.6f, 0.9f);
        }
    }

    private static void startStriking(ServerPlayer player, ForgeAnvilBlockEntity anvil, BlockPos pos, long now) {
        ItemStack blank = anvil.work();
        ForgeWork.Work w = ForgeWork.read(blank);
        ForgingRecipe recipe = w == null ? null : ForgeWork.recipeOf(w, ForgingRecipes.SERVER);
        if (recipe == null) {
            return;
        }
        if (anvil.striker() != null && !anvil.striker().equals(player.getUUID()) && now - anvil.lastStrike() < 60) {
            cue(player.serverLevel(), pos, Cue.NOPE);
            return;
        }
        ForgeMetalLogic.MetalProfile profile = ForgeMetalLogic.profileFor(blank);
        float temp = ForgeMetalLogic.readStackTemperature(blank, now);
        if (temp < profile.minForgeTempC()) {
            cue(player.serverLevel(), pos, Cue.COLD);
            // say why nothing happens: how hot the metal is, how hot it must be, and what heats it
            player.displayClientMessage(Component.translatable("message.mod_template.forge.too_cold", Math.round(temp),
                profile.minForgeTempC()).withStyle(ChatFormatting.GOLD), true);
            return;
        }
        if (ForgeWork.isForged(blank)) {
            cue(player.serverLevel(), pos, Cue.READY);
            return;
        }
        anvil.setStriker(player.getUUID());
        anvil.setLastStrike(now);
        // the forging game's pace (as on the EdenProfessions anvil): finer tiers are quicker and tighter, a smith well
        // past the piece's level gets a little more time and room
        int lead = Math.max(0, Unlocks.level(player, Profession.BLACKSMITH) - recipe.level());
        float ease = Math.min(0.3f, lead * 0.01f);
        // finer metal is harder to forge well (EdenProfessions' starHarder): every star of the ingots above plain metal
        // makes the game 9 % quicker and tighter, so ★★★★ from ★★★ ingots is a real feat
        float stars = Math.max(0.8f, Math.min(1.1f, 1f - 0.09f * (w.material() - 2f)));
        float time = Math.max(0.74f, 1f - 0.045f * recipe.tier()) * (1f + ease) * stars;
        float size = Math.max(0.64f, 1f - 0.065f * recipe.tier()) * (1f + ease) * stars
            * (1f + 0.05f * SmithPerks.rank(player, "eye_for_heat"));
        int extraSpots = Math.min(2, recipe.level() / 25);
        ServerPlayNetworking.send(player, new ForgePayloads.Start(pos, BuiltInRegistries.ITEM.getKey(recipe.result()), w.done(),
            w.strikes(), recipe.tier(), temp, profile.minForgeTempC(), extraSpots, size, time,
            ForgeMetalLogic.AIR_COOL_C_PER_TICK));
    }

    /** What a {@link ForgePayloads.Strike} reports. */
    public static final int BLOW = 0;
    public static final int PASSED = 1;
    public static final int TEMPER_BLOW = 2;
    /** The Seal of Legend played to the end, with its grade. */
    public static final int LEGEND = 3;
    /** «Насадка»: a blow that drives a loose fitting home, with its grade. */
    public static final int SEAT = 6;
    /** {@link ForgePayloads.State} states past the strike game's own (0 forging, 1 finished, 2 gone cold). */
    public static final int STATE_LEGEND = 4;
    public static final int STATE_LEGEND_LOST = 5;

    /**
     * A step of the client's forging game: {@link #BLOW} a hammer blow that settles a mark with this grade,
     * {@link #PASSED} a step that settled without a blow (a mark let pass, a tempering pass with its grade),
     * {@link #TEMPER_BLOW} a blow during a tempering pass (heard and felt, graded at the end of the pass).
     */
    public static void strike(ServerPlayer player, BlockPos pos, float accuracy, int kind) {
        ServerLevel level = player.serverLevel();
        if (!(level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil) || player.distanceToSqr(pos.getCenter()) > 49) {
            return;
        }
        long now = level.getGameTime();
        ItemStack blank = anvil.work();
        if (kind == LEGEND) {
            sealed(player, level, pos, anvil, blank, accuracy, now);
            return;
        }
        if (kind == SEAT) {
            seated(player, level, pos, anvil, accuracy);
            return;
        }
        boolean blow = kind != PASSED;
        if (!ForgeWork.isBlank(blank) || ForgeWork.isForged(blank) || !player.getUUID().equals(anvil.striker())
            || (blow && now - anvil.lastStrike() < 3)) {
            return;
        }
        if (kind == TEMPER_BLOW) {
            ForgeMetalLogic.MetalProfile profile = ForgeMetalLogic.profileFor(blank);
            float temp = ForgeMetalLogic.readStackTemperature(blank, now) - 4;
            anvil.setLastStrike(now);
            ForgeMetalLogic.writeStackTemperature(blank, temp, now);
            anvil.setWork(blank);
            level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.3f + 0.25f * accuracy, 1.2f + 0.4f * accuracy);
            if (temp < profile.minForgeTempC()) {
                anvil.setStriker(null);
                ServerPlayNetworking.send(player, new ForgePayloads.State(pos, ForgeWork.read(blank).done(), temp, 2));
                cue(level, pos, Cue.COLD);
            }
            return;
        }
        ForgeMetalLogic.MetalProfile profile = ForgeMetalLogic.profileFor(blank);
        float temp = ForgeMetalLogic.readStackTemperature(blank, now);
        if (temp < profile.minForgeTempC()) {
            ServerPlayNetworking.send(player, new ForgePayloads.State(pos, ForgeWork.read(blank).done(), temp, 2));
            cue(level, pos, Cue.COLD);
            return;
        }
        if (blow) {
            anvil.setLastStrike(now);
        }
        ForgeWork.Work before = ForgeWork.read(blank);
        ForgingRecipe recipe = ForgeWork.recipeOf(before, ForgingRecipes.SERVER);
        float a = Math.max(0, Math.min(1, accuracy));
        if (blow) {
            a += (1 - a) * 0.1f * SmithPerks.rank(player, "steady_hand"); // «Тверда рука»: a poor blow is less poor
        }
        if (blow) {
            temp -= 10 + 2 * (recipe == null ? 2 : recipe.tier()); // a blow takes some heat, not much: one good heat forges most pieces
        }
        ItemStack after = ForgeWork.strike(blank, a, ForgingRecipes.SERVER, level.registryAccess(), now);
        ForgeMetalLogic.writeStackTemperature(after, temp, now);
        if (ForgeWork.isForged(after)) {
            // the game is over: its grade rolls the piece's level (the maker's −5..+10) and its stars
            ForgeWork.roll(after, com.example.mod_template.compat.ItemLevels.characterLevel(player),
                player.getGameProfile().getName(), level.random);
            if (ForgeWork.legendPending(after)) {
                ForgeWork.noteHeat(after, temp);
            }
        }
        anvil.setWork(after);

        if (blow) {
            level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.35f + 0.25f * a, 0.9f + 0.5f * a);
        }

        if (ForgeWork.isForged(after)) {
            ForgeWork.Work w = ForgeWork.read(after);
            if (recipe != null && w != null && w.smith()) {
                ForgeWork.award(player, recipe, w);
            }
            if (ForgeWork.legendPending(after)) {
                // a legendary roll: the Seal of Legend on the anvil decides it, and the striker stays to play it
                ServerPlayNetworking.send(player, new ForgePayloads.State(pos, before.done() + 1, temp, STATE_LEGEND));
                level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.7f, 1.4f);
                return;
            }
            anvil.setStriker(null);
            ServerPlayNetworking.send(player, new ForgePayloads.State(pos, before.done() + 1, temp, 1));
            level.playSound(null, pos, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.9f, 1.0f);
            level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.35f, 1.6f);
            return;
        }
        int state = temp < profile.minForgeTempC() ? 2 : 0;
        ServerPlayNetworking.send(player, new ForgePayloads.State(pos, ForgeWork.read(after).done(), temp, state));
        if (state == 2) {
            anvil.setStriker(null);
            cue(level, pos, Cue.COLD);
        }
    }

    /**
     * The Seal of Legend is over with this grade (0..1; fine or better wins): the piece is legendary or stays ★★★. The
     * blade gets back the heat it had when the seal began, so it can still be quenched.
     */
    private static void sealed(ServerPlayer player, ServerLevel level, BlockPos pos, ForgeAnvilBlockEntity anvil, ItemStack blank,
                               float grade, long now) {
        if (!ForgeWork.legendPending(blank) || !player.getUUID().equals(anvil.striker())) {
            return;
        }
        boolean won = grade >= 2f / 3f - 1e-3f;
        ForgeWork.settleLegend(blank, won);
        float temp = ForgeWork.notedHeat(blank);
        ForgeMetalLogic.writeStackTemperature(blank, temp, now);
        anvil.setWork(blank);
        anvil.setStriker(null);
        ForgeWork.Work w = ForgeWork.read(blank);
        ServerPlayNetworking.send(player, new ForgePayloads.State(pos, w == null ? 0 : w.done(), temp, won ? 1 : STATE_LEGEND_LOST));
        if (won) {
            level.playSound(null, pos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 0.8f, 1.2f);
            net.minecraft.world.phys.Vec3 mid = workCentre(level, pos);
            level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, mid.x, mid.y + 0.1, mid.z, 30, 0.25, 0.1, 0.25, 0.25);
        } else {
            level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.8f, 0.8f);
        }
    }

    public static void stop(ServerPlayer player, BlockPos pos) {
        if (player.serverLevel().getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil && player.getUUID().equals(anvil.striker())) {
            anvil.setStriker(null);
        }
    }

    /** The action-bar line: what the anvil makes of its materials, or what is missing. */
    public static void status(ServerPlayer player, ForgeAnvilBlockEntity anvil) {
        // the anvil shows it itself: the ghost of the design, or the ghosts of what is still missing
    }

    public static Component describe(List<ItemStack> materials, int choice, ForgingRecipes.Book book, Player player) {
        if (materials.isEmpty()) {
            return Component.translatable("message.mod_template.anvil.empty").withStyle(ChatFormatting.GRAY);
        }
        List<ForgingRecipe> ready = book.readyToForge(materials);
        if (!ready.isEmpty()) {
            ForgingRecipe r = ready.get(Math.floorMod(choice, ready.size()));
            MutableComponent line = Component.translatable("message.mod_template.anvil.design", r.result().getDescription())
                .withStyle(ChatFormatting.GOLD);
            if (ready.size() > 1) {
                line.append(Component.translatable("message.mod_template.anvil.more", Math.floorMod(choice, ready.size()) + 1,
                    ready.size()).withStyle(ChatFormatting.GRAY));
            }
            if (!Unlocks.canForge(player, r.result())) {
                line.append(Component.translatable("message.mod_template.anvil.lock", r.level()).withStyle(ChatFormatting.RED));
            }
            return line;
        }
        List<ForgingRecipe> started = book.startedToForge(materials);
        if (started.isEmpty()) {
            return Component.translatable("message.mod_template.anvil.nothing").withStyle(ChatFormatting.RED);
        }
        ForgingRecipe r = started.get(0);
        MutableComponent missing = Component.empty();
        boolean first = true;
        for (ForgingRecipe.Part p : ForgingRecipes.missingToForge(r, materials)) {
            if (!first) {
                missing.append(", ");
            }
            first = false;
            ItemStack pic = p.picture();
            missing.append(p.count() + "× ").append(pic.isEmpty() ? Component.literal(p.key()) : pic.getHoverName());
        }
        return Component.translatable("message.mod_template.anvil.missing", r.result().getDescription(), missing)
            .withStyle(ChatFormatting.YELLOW);
    }

    static boolean isSmith(ServerPlayer player) {
        return Unlocks.level(player, Profession.BLACKSMITH) > 0;
    }

    /** What the anvil answers with instead of words. */
    enum Cue { NOPE, LOCKED, COLD, READY }

    static void cue(Level level, BlockPos pos, Cue cue) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        net.minecraft.world.phys.Vec3 mid = workCentre(level, pos);
        switch (cue) {
            case NOPE -> level.playSound(null, pos, SoundEvents.ANVIL_STEP, SoundSource.BLOCKS, 0.5f, 0.6f);
            case LOCKED -> {
                level.playSound(null, pos, SoundEvents.CHAIN_FALL, SoundSource.BLOCKS, 0.8f, 0.6f);
                server.sendParticles(ParticleTypes.SMOKE, mid.x, mid.y + 0.05, mid.z, 6, 0.2, 0.02, 0.2, 0.01);
            }
            case COLD -> {
                level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.25f, 0.5f);
                server.sendParticles(ParticleTypes.SMOKE, mid.x, mid.y + 0.05, mid.z, 5, 0.15, 0.02, 0.15, 0.01);
            }
            case READY -> level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.2f, 1.9f);
        }
    }

    /** The middle of the work on the anvil: toward the horn from the anvil's back block. */
    static net.minecraft.world.phys.Vec3 workCentre(Level level, BlockPos pos) {
        net.minecraft.world.level.block.state.BlockState st = level.getBlockState(pos);
        net.minecraft.core.Direction horn = st.getBlock() instanceof com.example.mod_template.forge.ForgeAnvilBlock
            ? st.getValue(com.example.mod_template.forge.ForgeAnvilBlock.FACING) : net.minecraft.core.Direction.SOUTH;
        return new net.minecraft.world.phys.Vec3(pos.getX() + 0.5 + horn.getStepX() * 0.42, pos.getY() + 1.05,
            pos.getZ() + 0.5 + horn.getStepZ() * 0.42);
    }

    /** A left click with the hammer from the client: the same as a right click. */
    public static void hammer(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        ItemStack hammer = player.getMainHandItem();
        if (!(hammer.getItem() instanceof ForgeHammerItem) || player.distanceToSqr(pos.getCenter()) > 49
            || !(level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil)) {
            return;
        }
        use(hammer, level, pos, player, InteractionHand.MAIN_HAND, anvil);
    }

    private static void give(Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }
}
