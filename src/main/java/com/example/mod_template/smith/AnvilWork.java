package com.example.mod_template.smith;

import com.example.mod_template.compat.Claims;
import com.example.mod_template.registry.ModSounds;
import com.example.mod_template.forge.ForgeAnvilBlock;
import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.forge.ForgeFlame;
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
import net.minecraft.core.component.DataComponents;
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
import net.minecraft.world.item.component.CustomData;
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

    /** Number of hammer blows needed to weld raw laid materials on the anvil into a forge blank. */
    public static final int WELD_HITS = 3;

    private AnvilWork() {
    }

    /**
     * Returns true when a player holding a Forge Hammer in their main hand and Forge Tongs in their offhand should
     * pass right-click through to the offhand tongs (placing a clamped blank on an empty anvil, or lifting a finished
     * or too-cold blank off the anvil without juggling hotbar slots).
     */
    public static boolean shouldPassToOffhandTongs(ItemStack offhand, ForgeAnvilBlockEntity anvil, ItemStack work, long now) {
        if (!(offhand.getItem() instanceof ForgeTongsItem)) {
            return false;
        }
        boolean tongsLoaded = ForgeTongsItem.hasHeldMetal(offhand);
        if (work.isEmpty()) {
            return tongsLoaded && anvil.materials().size() < ForgeAnvilBlockEntity.MAX_MATERIALS;
        }
        if (tongsLoaded || ForgeWork.isBare(work) || ForgeWork.isFinishing(work) || ForgeWork.isRuined(work)) {
            return false;
        }
        if (ForgeWork.isForged(work)) {
            return !ForgeWork.legendPending(work) && ForgeTongsItem.canHold(work);
        }
        if (ForgeWork.isBlank(work)) {
            ForgeMetalLogic.MetalProfile prof = ForgeMetalLogic.profileFor(work);
            float liveTemp = ForgeMetalLogic.readStackTemperature(work, now);
            return ForgeWork.heatedFlame(work) != ForgeWork.requiredFlame(work)
                || (prof != null && liveTemp < ForgeWork.effectiveMinForgeTemp(work, prof));
        }
        return false;
    }

    public static ItemInteractionResult use(ItemStack stack, Level level, BlockPos pos, Player player, InteractionHand hand,
                                            ForgeAnvilBlockEntity anvil) {
        return use(stack, level, pos, player, hand, anvil, ForgeAnvilBlock.AnvilPart.BACK);
    }

    public static ItemInteractionResult use(ItemStack stack, Level level, BlockPos pos, Player player, InteractionHand hand,
                                            ForgeAnvilBlockEntity anvil, ForgeAnvilBlock.AnvilPart part) {
        long now = level.getGameTime();
        ItemStack work = anvil.work();
        // Two-handed KCD2 flow: Hammer in mainhand + Forge Tongs in offhand lets RMB seamlessly clamp/place blanks
        // (never trigger during an active forging/legend session or while sneaking to calibrate Hammer Force & Balance).
        boolean activeStriker = player.getUUID().equals(anvil.striker()) && now - anvil.lastStrike() < 120;
        if (stack.getItem() instanceof ForgeHammerItem && hand == InteractionHand.MAIN_HAND
            && !activeStriker
            && shouldPassToOffhandTongs(player.getOffhandItem(), anvil, work, now)) {
            // The default block action takes materials back before vanilla tries the offhand.
            return use(player.getOffhandItem(), level, pos, player, InteractionHand.OFF_HAND, anvil, part);
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        ServerPlayer sp = (ServerPlayer) player;
        if (!ForgeMetalLogic.isWithinReach(sp, pos, 0.45)) {
            sp.displayClientMessage(Component.translatable("message.mod_template.forge.too_far")
                .withStyle(ChatFormatting.YELLOW), true);
            return ItemInteractionResult.SUCCESS;
        }
        if (com.example.mod_template.craft.CraftGame.playing(sp, pos)) {
            return ItemInteractionResult.SUCCESS;
        }

        if (stack.getItem() instanceof ForgeHammerItem) {
            if (!work.isEmpty()) {
                if (ForgeWork.isBare(work)) {
                    // Legacy bare blade from an older save: advance straight into sharpening/oiling without soft-lock
                    ItemStack advanced = ForgeWork.finish(work, true, level.registryAccess());
                    anvil.setWork(advanced);
                    cue(level, pos, Cue.READY);
                    sp.displayClientMessage(Component.translatable(
                        ForgeWork.needsSharpen(advanced) ? "message.mod_template.anvil.needs_sharpen" : "message.mod_template.anvil.needs_oil")
                        .withStyle(ChatFormatting.GOLD), true);
                } else if (ForgeWork.isRuined(work)) {
                    shatterRuined(sp, (ServerLevel) level, pos, anvil, work);
                } else if (ForgeWork.needsSharpen(work)) {
                    cue(level, pos, Cue.READY);
                    sp.displayClientMessage(Component.translatable("message.mod_template.anvil.needs_sharpen")
                        .withStyle(ChatFormatting.GOLD), true);
                } else if (ForgeWork.needsOil(work)) {
                    cue(level, pos, Cue.READY);
                    sp.displayClientMessage(Component.translatable("message.mod_template.anvil.needs_oil")
                        .withStyle(ChatFormatting.AQUA), true);
                } else if (ForgeWork.isBlank(work) && !ForgeWork.isForged(work)) {
                    if (!ForgeWork.matchesRequiredHammer(work, stack)) {
                        cue(level, pos, Cue.NOPE);
                        boolean heavy = ForgeWork.requiresHeavyHammer(work);
                        sp.displayClientMessage(Component.translatable("message.mod_template.forge.wrong_hammer",
                            ForgeWork.requiredHammerItem(work).getDescription().copy()
                                .withStyle(heavy ? ChatFormatting.GOLD : ChatFormatting.AQUA))
                            .withStyle(ChatFormatting.YELLOW), true);
                    } else if (sp.getUUID().equals(anvil.striker()) && ForgeWork.needsFlip(work)) {
                        performFlip(sp, (ServerLevel) level, pos, anvil, work, now);
                    } else if (!activeStriker) {
                        startStriking(sp, anvil, pos, now, stack);
                    }
                } else if (ForgeWork.legendPending(work)) {
                    // Never restart an active Seal of Legend on an accidental RMB misclick!
                    if (!anvil.sameSession(sp) || now - anvil.lastStrike() > 300) {
                        resumeLegend(sp, anvil, pos, now);
                    }
                } else if (ForgeWork.isForged(work)) {
                    cue(level, pos, Cue.READY);
                    sp.displayClientMessage(Component.translatable("message.mod_template.anvil.ready_quench")
                        .withStyle(ChatFormatting.GOLD), true);
                } else {
                    cue(level, pos, Cue.READY);
                }
                return ItemInteractionResult.SUCCESS;
            }
            List<ForgingRecipe> ready = ForgingRecipes.SERVER.readyToForge(anvil.materials());
            if (player.isShiftKeyDown() && ready.size() > 1) {
                int nextIdx = (anvil.choice() + 1) % ready.size();
                anvil.setChoice(nextIdx);
                level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.5f, 1.4f);
                ForgingRecipe picked = ready.get(nextIdx);
                sp.displayClientMessage(Component.translatable("message.mod_template.anvil.design", picked.result().getDescription())
                    .withStyle(ChatFormatting.GOLD)
                    .append(Component.translatable("message.mod_template.anvil.more", nextIdx + 1, ready.size())
                        .withStyle(ChatFormatting.GRAY)), true);
                return ItemInteractionResult.SUCCESS;
            }
            if (ready.isEmpty()) {
                cue(level, pos, Cue.NOPE);
                sp.displayClientMessage(describe(anvil.materials(), anvil.choice(), ForgingRecipes.SERVER, sp), true);
                return ItemInteractionResult.SUCCESS;
            }
            ForgingRecipe recipe = ready.get(Math.floorMod(anvil.choice(), ready.size()));
            if (!canWorkRecipe(sp, pos, recipe)) {
                return ItemInteractionResult.SUCCESS;
            }
            // Logical forge-welding: all required metal/alloy ingots & ores must be heated in the hearth first!
            ForgeWork.ColdMetal cold = ForgeWork.coldestUnheatedMetal(recipe, anvil.materials(), now);
            if (cold != null) {
                anvil.setWeldHits(0, now);
                cue(level, pos, Cue.COLD);
                sp.displayClientMessage(Component.translatable("message.mod_template.anvil.weld_cold",
                    cold.stack().getHoverName(), Math.round(cold.tempC()), cold.minWeldC())
                    .withStyle(ChatFormatting.RED), true);
                return ItemInteractionResult.SUCCESS;
            }
            // Deliberate 3-blow welding sequence so forging a blank feels tactile rather than popping in 1 click.
            int priorHits = (now - anvil.lastWeldTick() > 200) ? 0 : anvil.weldHits();
            int nextHits = priorHits + 1;
            net.minecraft.world.phys.Vec3 mid = workCentre(level, pos);
            if (nextHits < WELD_HITS) {
                anvil.setWeldHits(nextHits, now);
                level.playSound(null, pos, ModSounds.FORGE_STRIKE, SoundSource.BLOCKS, 0.38f, 0.94f + 0.14f * nextHits);
                level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.28f, 1.20f + 0.12f * nextHits);
                ((ServerLevel) level).sendParticles(ParticleTypes.CRIT, mid.x, mid.y + 0.04, mid.z,
                    4 + nextHits * 2, 0.16, 0.04, 0.16, 0.12);
                sp.displayClientMessage(Component.translatable("message.mod_template.anvil.welding",
                    nextHits, WELD_HITS, recipe.result().getDescription()).withStyle(ChatFormatting.GOLD), true);
                return ItemInteractionResult.SUCCESS;
            }
            // Take the hottest (and highest-star) matching stacks first so weld validation and star blending always align!
            List<ItemStack> taken = ForgingRecipes.takeToForge(recipe, anvil.materials(), now);
            ItemStack blank = ForgeWork.makeBlank(recipe, taken, isSmith(sp), level.registryAccess());
            if (isSmith(sp)) {
                SmithPerks.stamp(blank, sp, recipe);
                spareIngot(sp, recipe, taken);
            }
            float tempSum = 0f;
            int heatCount = 0;
            for (ItemStack t : taken) {
                if (ForgeWork.requiresWeldHeat(t)) {
                    tempSum += ForgeWork.weldTempOf(t, now) * t.getCount();
                    heatCount += t.getCount();
                }
            }
            float blankTemp = heatCount > 0 ? tempSum / heatCount : ForgeMetalLogic.AMBIENT_TEMP_C;
            ForgeMetalLogic.writeStackTemperature(blank, blankTemp, now);
            anvil.setChoice(0);
            anvil.setWork(blank);
            level.playSound(null, pos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.5f, 1.25f);
            level.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.4f, 1.45f);
            ((ServerLevel) level).sendParticles(ParticleTypes.CRIT, mid.x, mid.y + 0.06, mid.z, 10, 0.20, 0.05, 0.20, 0.18);
            ((ServerLevel) level).sendParticles(ParticleTypes.SMOKE, mid.x, mid.y + 0.06, mid.z, 5, 0.14, 0.04, 0.14, 0.02);
            ForgeMetalLogic.MetalProfile bProf = ForgeMetalLogic.profileFor(blank);
            boolean hotEnoughToForge = bProf != null && blankTemp >= ForgeWork.effectiveMinForgeTemp(blank, bProf);
            sp.displayClientMessage(Component.translatable(
                hotEnoughToForge ? "message.mod_template.anvil.blank_ready_hot" : "message.mod_template.anvil.blank_ready",
                recipe.result().getDescription()).withStyle(ChatFormatting.GOLD), true);
            return ItemInteractionResult.SUCCESS;
        }

        if (stack.getItem() instanceof ForgeTongsItem) {
            if (ForgeTongsItem.hasHeldMetal(stack)) {
                float temp = ForgeTongsItem.getHeldTemperature(stack, now);
                ItemStack held = ForgeTongsItem.getHeldMetal(stack, level.registryAccess());
                if (ForgeWork.isBlank(held) || ForgeWork.isUnsettled(held)) {
                    if (!work.isEmpty()) {
                        refuse(sp, pos, "message.mod_template.anvil.busy");
                        return ItemInteractionResult.SUCCESS;
                    }
                    ForgeTongsItem.clearHeldMetal(stack);
                    ForgeMetalLogic.writeStackTemperature(held, temp, now);
                    anvil.setWork(held);
                    level.playSound(null, pos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.35f, 1.6f);
                    if (ForgeWork.isBlank(held) && !ForgeWork.isForged(held) && !ForgeWork.isBare(held) && !ForgeWork.isFinishing(held)) {
                        ItemStack other = hand == InteractionHand.MAIN_HAND ? sp.getOffhandItem() : sp.getMainHandItem();
                        if (ForgeWork.matchesRequiredHammer(held, other)) {
                            startStriking(sp, anvil, pos, now, other);
                        }
                    }
                    return ItemInteractionResult.SUCCESS;
                }
                if (!work.isEmpty()) {
                    refuse(sp, pos, "message.mod_template.anvil.busy");
                    return ItemInteractionResult.SUCCESS;
                }
                // Preserve live temperature when setting heated ingots or ores from tongs onto the anvil.
                ForgeMetalLogic.writeStackTemperature(held, temp, now);
                if (anvil.addMaterial(held)) {
                    ForgeTongsItem.clearHeldMetal(stack);
                    level.playSound(null, pos, temp >= ForgeMetalLogic.BURN_HAZARD_TEMP_C ? SoundEvents.ANVIL_STEP : SoundEvents.ITEM_FRAME_ADD_ITEM,
                        SoundSource.BLOCKS, 0.55f, temp >= ForgeMetalLogic.BURN_HAZARD_TEMP_C ? 1.35f : 0.8f);
                } else {
                    refuse(sp, pos, "message.mod_template.anvil.full");
                }
                return ItemInteractionResult.SUCCESS;
            }
            if (!work.isEmpty()) {
                if (!canMoveSeal(anvil, sp, now) && isLockedByOther(anvil, sp, now)) {
                    refuse(sp, pos, "message.mod_template.anvil.other");
                    return ItemInteractionResult.SUCCESS;
                }
                // Finished weapons/spears/armor cannot be clamped by tongs — safely hand them to the player instead of deleting them!
                if (!ForgeTongsItem.canHold(work)) {
                    takeBack(level, pos, player, anvil);
                    return ItemInteractionResult.SUCCESS;
                }
                float temp = ForgeMetalLogic.readStackTemperature(work, now);
                ItemStack toClamp = work.copy();
                ForgeMetalLogic.clearStackTemperature(toClamp);
                if (ForgeTongsItem.clampMetal(stack, toClamp, temp, now, level.registryAccess())) {
                    anvil.setWork(ItemStack.EMPTY);
                    anvil.setStriker(null);
                    level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.5f, 1.4f);
                } else {
                    cue(level, pos, Cue.NOPE);
                }
                return ItemInteractionResult.SUCCESS;
            }
            // Empty tongs can also safely lift the hottest holdable ingot or ore back off the anvil.
            List<ItemStack> mats = anvil.materials();
            int bestIdx = -1;
            float bestTemp = -1f;
            for (int i = 0; i < mats.size(); i++) {
                ItemStack m = mats.get(i);
                if (!m.isEmpty() && ForgeTongsItem.canHold(m)) {
                    float t = ForgeWork.requiresWeldHeat(m) ? ForgeWork.weldTempOf(m, now)
                        : ForgeMetalLogic.readStackTemperature(m, now);
                    if (bestIdx < 0 || t >= bestTemp) {
                        bestIdx = i;
                        bestTemp = t;
                    }
                }
            }
            if (bestIdx >= 0) {
                ItemStack candidate = mats.get(bestIdx).copyWithCount(1);
                ForgeMetalLogic.clearStackTemperature(candidate);
                if (ForgeTongsItem.clampMetal(stack, candidate, bestTemp, now, level.registryAccess())) {
                    mats.get(bestIdx).shrink(1);
                    if (mats.get(bestIdx).isEmpty()) {
                        mats.remove(bestIdx);
                    }
                    anvil.setChoice(0);
                    anvil.changed();
                    level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.5f, 1.45f);
                }
            }
            return ItemInteractionResult.SUCCESS;
        }

        if (stack.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (stack.getItem() instanceof ForgeOilItem) {
            // «Змащування»: mandatory final stage for unoiled forged blanks, or refreshing oil coat on finished gear
            if (SmithOil.oilable(work)) {
                SmithOil.start(sp, pos, hand, anvil::work, anvil::setWork);
            } else {
                refuse(sp, pos, SmithOil.refusal(work));
            }
            return ItemInteractionResult.SUCCESS;
        }
        // Allow placing assembled finishing blanks (needsSharpen / needsOil) back onto the anvil by hand; auto-finish legacy bare blanks
        if (work.isEmpty() && (ForgeWork.isBare(stack) || ForgeWork.isFinishing(stack) || ForgeWork.legendPending(stack))) {
            ItemStack placed = stack.copyWithCount(1);
            if (ForgeWork.isBare(placed)) {
                placed = ForgeWork.finish(placed, true, level.registryAccess());
            }
            anvil.setWork(placed);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            level.playSound(null, pos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.35f, 1.35f);
            return ItemInteractionResult.SUCCESS;
        }
        if (ForgeWork.isBare(work)) {
            anvil.setWork(ForgeWork.finish(work, true, level.registryAccess()));
            return ItemInteractionResult.SUCCESS;
        }
        if (!work.isEmpty()) {
            refuse(sp, pos, "message.mod_template.anvil.busy");
            return ItemInteractionResult.SUCCESS;
        }
        lay(stack, level, pos, sp, anvil);
        return ItemInteractionResult.SUCCESS;
    }

    // ---------------------------------------------------------------- fittings

    /** Puts a fitting from the hand on the bare blade (sneaking: as many of it as the blade still needs). */
    private static void fit(ItemStack stack, ServerPlayer player, ForgeAnvilBlockEntity anvil, BlockPos pos, boolean all) {
        ItemStack work = anvil.work();
        if (tooHotToFit(player, work, pos) || activeSeatingGuard(player, pos, work)) {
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
        if (tooHotToFit(player, work, pos) || activeSeatingGuard(player, pos, work)) {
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

    /** Prevents accidental RMB double-clicks from skipping an active «Насадка» seating session. */
    private static boolean activeSeatingGuard(ServerPlayer player, BlockPos pos, ItemStack work) {
        CompoundTag loose = ForgeWork.loose(work);
        if (loose == null || !loose.hasUUID("by") || !player.getUUID().equals(loose.getUUID("by"))) {
            return false;
        }
        long age = player.level().getGameTime() - loose.getLong("at");
        if (age >= 0 && age < 200) {
            player.level().playSound(null, pos, SoundEvents.ANVIL_STEP, SoundSource.BLOCKS, 0.35f, 1.3f);
            player.displayClientMessage(Component.translatable("message.mod_template.anvil.seating_active")
                .withStyle(ChatFormatting.GOLD), true);
            return true;
        }
        return false;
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
        completeIfWhole(level, player, anvil, pos, work);
    }

    /** Fittings all on and none loose: the piece is whole. */
    private static void completeIfWhole(ServerLevel level, @org.jetbrains.annotations.Nullable ServerPlayer player,
                                        ForgeAnvilBlockEntity anvil, BlockPos pos, ItemStack work) {
        if (!ForgeWork.missingFittings(work, ForgingRecipes.SERVER).isEmpty() || ForgeWork.loose(work) != null) {
            anvil.setWork(work);
            return;
        }
        net.minecraft.world.phys.Vec3 mid = workCentre(level, pos);
        // the last fitting: the piece is whole
        ItemStack donePiece = ForgeWork.finish(work, true, level.registryAccess());
        anvil.setWork(donePiece);
        level.playSound(null, pos, ModSounds.FORGE_DONE, SoundSource.BLOCKS, 0.78f, 1.08f);
        level.playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 0.34f, 1.45f);
        level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.15f, 1.92f);
        level.sendParticles(ParticleTypes.END_ROD, mid.x, mid.y + 0.12, mid.z, 10, 0.3, 0.05, 0.3, 0.025);
        if (player != null) {
            String key = ForgeWork.needsSharpen(donePiece)
                ? "message.mod_template.anvil.assembled_sharpen"
                : "message.mod_template.anvil.assembled_oil";
            player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.GOLD), true);
        }
    }

    /** A fitting left loose (no blow came): it goes on as it sits, loose. True if there was one. */
    private static boolean settleLoose(ServerPlayer player, ForgeAnvilBlockEntity anvil, BlockPos pos, ItemStack work) {
        if (ForgeWork.loose(work) == null) {
            return false;
        }
        ForgeWork.seat(work, 1);
        player.serverLevel().playSound(null, pos, SoundEvents.CHAIN_STEP, SoundSource.BLOCKS, 0.6f, 1.2f);
        completeIfWhole(player.serverLevel(), player, anvil, pos, work);
        return true;
    }

    /** «Важкі лати»: of the metal just forged into armour one ingot may be left over, cold, with the quality it had. */
    static void spareIngot(ServerPlayer smith, ForgingRecipe recipe, List<ItemStack> taken) {
        int rank = SmithPerks.rank(smith, "heavy_plate");
        if (rank <= 0 || !recipe.kind().equals("armor") || recipe.metalCount() < 2 || smith.getAbilities().instabuild
            || smith.getRandom().nextInt(100) >= SmithPerks.savedIngotPercent(rank)) {
            return;
        }
        for (ItemStack t : taken) {
            if (t.is(recipe.metal())) {
                ItemStack spare = t.copyWithCount(1);
                ForgeMetalLogic.writeStackTemperature(spare, ForgeMetalLogic.AMBIENT_TEMP_C, smith.level().getGameTime());
                Component name = spare.getHoverName();
                if (!smith.getInventory().add(spare)) {
                    smith.drop(spare, false);
                }
                smith.displayClientMessage(Component.translatable("message.mod_template.anvil.spared_ingot", name)
                    .withStyle(ChatFormatting.GREEN), false);
                return;
            }
        }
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
        float safe = Float.isFinite(accuracy) ? Math.max(0f, Math.min(1f, accuracy)) : 0f;
        int grade = Math.max(1, Math.min(3, Math.round(safe * 3f)));
        ForgeWork.seat(work, grade);
        net.minecraft.world.phys.Vec3 mid = workCentre(level, pos);
        if (grade == 3) {
            level.playSound(null, pos, ModSounds.FORGE_FIT, SoundSource.BLOCKS, 0.34f, 1.65f);
            level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.42f, 1.48f);
            level.playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 0.24f, 1.68f);
            level.sendParticles(ParticleTypes.CRIT, mid.x, mid.y + 0.08, mid.z, 10, 0.15, 0.03, 0.15, 0.2);
        } else if (grade == 2) {
            level.playSound(null, pos, ModSounds.FORGE_FIT, SoundSource.BLOCKS, 0.3f, 1.5f);
            level.sendParticles(ParticleTypes.CRIT, mid.x, mid.y + 0.08, mid.z, 4, 0.12, 0.02, 0.12, 0.1);
        } else {
            level.playSound(null, pos, SoundEvents.CHAIN_STEP, SoundSource.BLOCKS, 0.7f, 1.2f);
            level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.15f, 0.9f);
        }
        if (grade >= 2) {
            ProfessionXp.award(player, Profession.BLACKSMITH, grade - 1);
        }
        completeIfWhole(level, player, anvil, pos, work);
    }

    /**
     * Left click on the anvil with a material: lays it like a right click. A weapon with a spell (Spell Engine) casts
     * the spell on right click and never reaches the anvil, so this is how the piece to upgrade gets onto it.
     */
    public static boolean attack(ItemStack stack, Level level, BlockPos pos, Player player, ForgeAnvilBlockEntity anvil) {
        if (!(player instanceof ServerPlayer sp) || !ForgeMetalLogic.isWithinReach(sp, pos, 0.45)
            || com.example.mod_template.craft.CraftGame.playing(sp, pos)
            || !anvil.work().isEmpty()) {
            return false;
        }
        return lay(stack, level, pos, sp, anvil);
    }

    private static boolean lay(ItemStack stack, Level level, BlockPos pos, ServerPlayer sp, ForgeAnvilBlockEntity anvil) {
        Player player = sp;
        ItemStack lay = player.isShiftKeyDown() ? stack.copy() : stack.copyWithCount(1);
        if (!anvil.addMaterial(lay)) {
            refuse(sp, pos, "message.mod_template.anvil.full");
            return true;
        }
        if (!player.getAbilities().instabuild) {
            stack.shrink(lay.getCount());
        }
        anvil.setChoice(0);
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.55f, 0.85f);
        if (!ForgingRecipes.SERVER.readyToForge(anvil.materials()).isEmpty()) {
            level.playSound(null, pos, SoundEvents.ANVIL_STEP, SoundSource.BLOCKS, 0.28f, 1.68f);
        }
        return true;
    }

    /** Empty hand: take back the clicked material (or last material when called without a hit), or the piece on the anvil. */
    public static void takeBack(Level level, BlockPos pos, Player player, ForgeAnvilBlockEntity anvil) {
        takeBack(level, pos, player, anvil, null);
    }

    /**
     * Exact-slot anvil pickup (Stage 7.1): transforms the player's click position into anvil-local coordinates
     * matching {@link ForgeAnvilBlock#SIDE_SMOKE_XZ} so clicking a specific pile picks only that pile, and
     * clicking empty anvil space picks nothing.
     */
    public static void takeBack(Level level, BlockPos pos, Player player, ForgeAnvilBlockEntity anvil,
                                @org.jetbrains.annotations.Nullable net.minecraft.world.phys.BlockHitResult hit) {
        if (level.isClientSide || (player instanceof ServerPlayer sp && com.example.mod_template.craft.CraftGame.playing(sp, pos))) {
            return;
        }
        ItemStack work = anvil.work();
        long now = level.getGameTime();
        boolean creative = player.getAbilities().instabuild;
        if (!work.isEmpty()) {
            if (isLockedByOther(anvil, player, now)) {
                refuse(player, pos, "message.mod_template.anvil.other");
                return;
            }
            float temp = ForgeMetalLogic.readStackTemperature(work, now);
            boolean hot = temp >= ForgeMetalLogic.BURN_HAZARD_TEMP_C;
            // Misclick safety: never let an accidental bare-hand RMB destroy a pending Seal of Legend or hot quench!
            if (ForgeWork.legendPending(work) && !player.isShiftKeyDown()) {
                cue(level, pos, Cue.READY);
                player.displayClientMessage(Component.translatable("message.mod_template.anvil.legend_bare_guard")
                    .withStyle(ChatFormatting.GOLD), true);
                return;
            }
            if (ForgeWork.isForged(work) && !player.isShiftKeyDown()) {
                cue(level, pos, Cue.READY);
                player.displayClientMessage(Component.translatable("message.mod_template.anvil.quench_bare_guard")
                    .withStyle(ChatFormatting.YELLOW), true);
                return;
            }
            if (hot && !creative) {
                ForgeMetalLogic.burnBareHand(player, level, pos, temp);
            }
            if (hot) {
                ForgeMetalLogic.writeStackTemperature(work, temp, now);
            } else {
                ForgeMetalLogic.clearStackTemperature(work);
            }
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
            anvil.setStriker(null);
            if (!hot || creative) {
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.6f, 0.9f);
            }
            return;
        }
        List<ItemStack> mats = anvil.materials();
        if (!mats.isEmpty()) {
            int pickIdx = -1;
            if (hit != null && level.getBlockState(pos).hasProperty(com.example.mod_template.forge.ForgeAnvilBlock.FACING)) {
                pickIdx = pickMaterialByHit(level, pos, mats, hit);
                if (pickIdx < 0) {
                    // Clicked empty space on the anvil — do not grab an unrelated stack.
                    return;
                }
            } else {
                pickIdx = mats.size() - 1;
                if (!creative) {
                    // Prefer taking the last cold stack first so one glowing ingot does not block picking up cold metal.
                    for (int i = mats.size() - 1; i >= 0; i--) {
                        if (ForgeMetalLogic.readStackTemperature(mats.get(i), now) < ForgeMetalLogic.BURN_HAZARD_TEMP_C) {
                            pickIdx = i;
                            break;
                        }
                    }
                }
            }
            ItemStack chosen = mats.get(pickIdx);
            float live = ForgeMetalLogic.readStackTemperature(chosen, now);
            boolean hot = live >= ForgeMetalLogic.BURN_HAZARD_TEMP_C;
            if (hot && !creative) {
                ForgeMetalLogic.burnBareHand(player, level, pos, live);
            }
            ItemStack back = anvil.takeMaterialAt(pickIdx);
            if (!back.isEmpty()) {
                ForgeMetalLogic.writeStackTemperature(back, live, now); // clears expired heat tags so cold items restack
                give(player, back);
                anvil.setChoice(0);
                if (!hot || creative) {
                    level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.6f, 0.9f);
                }
            }
        }
    }

    /** Matches {@link com.example.mod_template.forge.ForgeAnvilBlock#SIDE_SMOKE_XZ} to return the exact clicked material index, or -1 if empty space. */
    public static int pickMaterialByHit(Level level, BlockPos pos, List<ItemStack> mats,
                                        net.minecraft.world.phys.BlockHitResult hit) {
        net.minecraft.core.Direction horn = level.getBlockState(pos).getValue(com.example.mod_template.forge.ForgeAnvilBlock.FACING);
        net.minecraft.world.phys.Vec3 loc = hit.getLocation();
        double dx = loc.x - (pos.getX() + 0.5);
        double dz = loc.z - (pos.getZ() + 0.5);
        double along = dx * horn.getStepX() + dz * horn.getStepZ();
        double across = dx * horn.getClockWise().getStepX() + dz * horn.getClockWise().getStepZ();

        int centerIdx = -1;
        for (int i = 0; i < mats.size(); i++) {
            ItemStack m = mats.get(i);
            if (m.getCount() == 1 && m.isDamageableItem()) {
                centerIdx = i;
                break;
            }
        }
        int bestIdx = -1;
        double bestDistSq = Double.MAX_VALUE;
        int slotIdx = 0;
        float[][] slots = com.example.mod_template.forge.ForgeAnvilBlock.SIDE_SMOKE_XZ;
        for (int i = 0; i < mats.size(); i++) {
            if (mats.get(i).isEmpty()) {
                continue;
            }
            double sAlong;
            double sAcross;
            double maxR;
            if (i == centerIdx) {
                sAlong = 0.42;
                sAcross = 0.0;
                maxR = 0.28;
            } else {
                float[] xz = slots[Math.min(slotIdx++, slots.length - 1)];
                sAlong = xz[1];
                sAcross = -xz[0];
                maxR = 0.19;
            }
            double dA = along - sAlong;
            double dC = across - sAcross;
            double distSq = dA * dA + dC * dC;
            if (distSq <= maxR * maxR && distSq < bestDistSq) {
                bestDistSq = distSq;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    private static void startStriking(ServerPlayer player, ForgeAnvilBlockEntity anvil, BlockPos pos, long now,
                                      ItemStack hammerStack) {
        ItemStack blank = anvil.work();
        if (ForgeWork.isForged(blank)) {
            return;
        }
        if (ForgeWork.isRuined(blank)) {
            shatterRuined(player, player.serverLevel(), pos, anvil, blank);
            return;
        }
        ForgeWork.Work w = ForgeWork.read(blank);
        ForgingRecipe recipe = w == null ? null : ForgeWork.recipeOf(w, ForgingRecipes.SERVER);
        if (recipe == null || !canWorkRecipe(player, pos, recipe)) {
            return;
        }
        if (isLockedByOther(anvil, player, now)) {
            refuse(player, pos, "message.mod_template.anvil.other");
            return;
        }
        ForgeMetalLogic.MetalProfile profile = ForgeMetalLogic.profileFor(blank);
        if (!ForgeMetalLogic.isWithinReach(player, pos, 0.45)) {
            player.displayClientMessage(Component.translatable("message.mod_template.forge.too_far")
                .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (ForgeWork.needsMidQuench(blank)) {
            cue(player.serverLevel(), pos, Cue.COLD);
            player.displayClientMessage(Component.translatable("message.mod_template.forge.need_mid_quench")
                .withStyle(ChatFormatting.AQUA), true);
            return;
        }
        int effMin = ForgeWork.effectiveMinForgeTemp(blank, profile);
        int effMax = ForgeWork.effectiveMaxForgeTemp(blank, profile);
        int effOver = ForgeWork.effectiveOverheatTemp(blank, profile);
        ForgeFlame reqFlame = ForgeWork.requiredFlame(blank);
        ForgeFlame curFlame = ForgeWork.heatedFlame(blank);
        int cycle = ForgeWork.currentCycle(blank);
        int totalCycles = ForgeWork.totalCycles(blank);
        float temp = ForgeMetalLogic.readStackTemperature(blank, now);
        if (temp < effMin) {
            cue(player.serverLevel(), pos, Cue.COLD);
            player.displayClientMessage(Component.translatable("message.mod_template.forge.too_cold_flame",
                Math.round(temp), effMin,
                Component.translatable(reqFlame.nameKey()).withStyle(reqFlame.chatColor()),
                Component.translatable(reqFlame.sourceKey()).withStyle(ChatFormatting.GRAY))
                .withStyle(ChatFormatting.GOLD), true);
            return;
        }
        if (curFlame != reqFlame) {
            cue(player.serverLevel(), pos, Cue.COLD);
            player.displayClientMessage(Component.translatable("message.mod_template.forge.wrong_flame",
                cycle + 1, totalCycles,
                Component.translatable(reqFlame.nameKey()).withStyle(reqFlame.chatColor()),
                Component.translatable(reqFlame.sourceKey()).withStyle(ChatFormatting.WHITE))
                .withStyle(ChatFormatting.RED), true);
            return;
        }
        // Blank is genuinely heated >= effMin in the exact required flame: clear any cycle-reheat latch (also recovers legacy blanks).
        if (ForgeWork.needsReheat(blank)) {
            ForgeWork.setNeedsReheat(blank, false);
            anvil.setWork(blank);
        }
        boolean needsHeavy = ForgeWork.requiresHeavyHammer(blank);
        int reqForce = needsHeavy ? 3 : 1;
        int reqBalance = needsHeavy ? 3 : 1;
        if (!ForgeWork.matchesRequiredHammer(blank, hammerStack)) {
            cue(player.serverLevel(), pos, Cue.NOPE);
            var reqHammer = ForgeWork.requiredHammerItem(blank);
            player.displayClientMessage(Component.translatable("message.mod_template.forge.wrong_hammer",
                reqHammer.getDescription().copy().withStyle(needsHeavy ? ChatFormatting.GOLD : ChatFormatting.AQUA))
                .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (ForgeWork.isForged(blank) || ForgeWork.isFinishing(blank)) {
            cue(player.serverLevel(), pos, Cue.READY);
            return;
        }
        int precisionLvl = com.example.mod_template.alchemy.ProfessionEffects.level(player,
            com.example.mod_template.alchemy.ProfessionEffects.SMITHS_PRECISION);
        int thermalLvl = com.example.mod_template.alchemy.ProfessionEffects.level(player,
            com.example.mod_template.alchemy.ProfessionEffects.THERMAL_HOLD);
        ForgeWork.ItemComplexity complexity = ForgeWork.complexityOf(recipe);
        int maxMatStar = ForgeWork.maxMaterialStar(blank);
        float matDiff = ForgeWork.materialDifficulty(w.material(), maxMatStar);
        float tierCool = recipe.tier() >= 5 ? 1.12f : recipe.tier() == 4 ? 1.06f : recipe.tier() == 3 ? 1.00f : 0.94f;
        int eyeRank = SmithPerks.rank(player, "eye_for_heat");
        float coolRate = ForgeMetalLogic.AIR_COOL_C_PER_TICK * tierCool * complexity.coolFactor()
            * (1.0f + 0.12f * matDiff)
            * (1.0f - 0.04f * eyeRank)
            * com.example.mod_template.alchemy.ProfessionEffects.anvilCoolFactor(thermalLvl);
        // Re-stamp heat at now so lazy cooling shifts smoothly onto the active session's coolRate.
        ForgeWork.setNeedsReheat(blank, false);
        ForgeMetalLogic.writeStackTemperature(blank, temp, now);
        anvil.setWork(blank);
        anvil.beginSession(player);
        anvil.setCoolPerTick(coolRate);
        anvil.setLastStrike(now);
        // Clean, bounded difficulty scaling by tier, complexity, material quality (★★★/★★★★ Legendary metal!), and skill
        int lead = Math.max(0, Unlocks.level(player, Profession.BLACKSMITH) - recipe.level());
        float ease = Math.min(0.24f, lead * 0.008f);
        float tierTime = recipe.tier() >= 5 ? 0.84f : recipe.tier() == 4 ? 0.90f : recipe.tier() == 3 ? 0.98f : 1.05f;
        float tierSize = recipe.tier() >= 5 ? 0.82f : recipe.tier() == 4 ? 0.90f : recipe.tier() == 3 ? 0.98f : 1.06f;
        float compMod = complexity == ForgeWork.ItemComplexity.HEAVY ? 0.94f
            : complexity == ForgeWork.ItemComplexity.LIGHT ? 1.06f : 1.00f;
        float matTimeMod = 1.0f - 0.14f * matDiff;
        float matSizeMod = 1.0f - 0.15f * matDiff;
        float time = net.minecraft.util.Mth.clamp(tierTime * compMod * matTimeMod * (1f + ease)
            * com.example.mod_template.alchemy.ProfessionEffects.forgeTimeFactor(precisionLvl), 0.68f, 1.35f);
        float size = net.minecraft.util.Mth.clamp(tierSize * compMod * matSizeMod * (1f + ease)
            * (1f + 0.04f * eyeRank)
            * com.example.mod_template.alchemy.ProfessionEffects.forgeSizeFactor(precisionLvl), 0.64f, 1.35f);
        int extraSpots = (recipe.tier() >= 5 ? 1 : 0) + (matDiff >= 0.70f ? 1 : 0);
        int temperStages = ForgeWork.temperingStagesFor(blank);
        send(player, new ForgePayloads.Start(pos, BuiltInRegistries.ITEM.getKey(recipe.result()), w.done(),
            w.strikes(), recipe.tier(), complexity.level(), temp, effMin, effMax, effOver,
            ForgeWork.scorch(blank), ForgeWork.flipsDone(blank), precisionLvl, extraSpots, size, time, coolRate,
            reqFlame.id(), cycle, totalCycles, reqForce, reqBalance, w.material(), maxMatStar, temperStages));
    }

    /**
     * Resumes a pending Seal of Legend ({@code ★★★★}) on the anvil if the smith stepped away or pressed ESC before
     * completing it — restoring the saved heat so the legendary roll is never soft-locked.
     */
    private static void resumeLegend(ServerPlayer player, ForgeAnvilBlockEntity anvil, BlockPos pos, long now) {
        ItemStack blank = anvil.work();
        if (!ForgeWork.legendPending(blank)) {
            return;
        }
        if (isLockedByOther(anvil, player, now)) {
            cue(player.serverLevel(), pos, Cue.NOPE);
            return;
        }
        ForgeWork.Work w = ForgeWork.read(blank);
        ForgingRecipe recipe = w == null ? null : ForgeWork.recipeOf(w, ForgingRecipes.SERVER);
        if (recipe == null || !canWorkRecipe(player, pos, recipe)) {
            return;
        }
        ForgeMetalLogic.MetalProfile profile = ForgeMetalLogic.profileFor(blank);
        int minT = ForgeWork.effectiveMinForgeTemp(blank, profile);
        int maxT = ForgeWork.effectiveMaxForgeTemp(blank, profile);
        int overT = ForgeWork.effectiveOverheatTemp(blank, profile);
        float savedTemp = Math.max(ForgeWork.notedHeat(blank), (float) minT);
        ForgeWork.noteHeat(blank, savedTemp);
        ForgeMetalLogic.writeStackTemperature(blank, savedTemp, now);
        reserveSeal(blank, player, now);
        anvil.setWork(blank);
        anvil.beginSession(player);
        anvil.setLastStrike(now);
        int precisionLvl = com.example.mod_template.alchemy.ProfessionEffects.level(player,
            com.example.mod_template.alchemy.ProfessionEffects.SMITHS_PRECISION);
        send(player, new ForgePayloads.Start(pos, BuiltInRegistries.ITEM.getKey(recipe.result()),
            w.done(), w.strikes(), recipe.tier(), ForgeWork.complexityOf(recipe).level(), savedTemp, minT, maxT, overT,
            ForgeWork.scorch(blank), ForgeWork.flipsDone(blank), precisionLvl, 0, 1f, 1f, ForgeMetalLogic.AIR_COOL_C_PER_TICK,
            ForgeWork.requiredFlame(blank).id(), ForgeWork.currentCycle(blank), ForgeWork.totalCycles(blank),
            ForgeWork.targetForce(blank), ForgeWork.targetBalance(blank), w.material(), ForgeWork.maxMaterialStar(blank),
            ForgeWork.temperingStagesFor(blank)));
        ForgeReferee.beginSeal(player);
        ServerPlayNetworking.send(player, new ForgePayloads.State(pos, w.done(), savedTemp, STATE_LEGEND));
        player.serverLevel().playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 0.55f, 1.35f);
    }

    private static void send(ServerPlayer player, ForgePayloads.Start start) {
        ForgeReferee.begin(player, start);
        ServerPlayNetworking.send(player, start);
    }

    /** What a {@link ForgePayloads.Strike} reports. */
    public static final int BLOW = 0;
    public static final int PASSED = 1;
    public static final int TEMPER_BLOW = 2;
    /** The Seal of Legend played to the end, with its grade. */
    public static final int LEGEND = 3;
    /** «Насадка»: a blow that drives a loose fitting home, with its grade. */
    public static final int SEAT = 6;
    /** Turning the blank onto its opposite face between Marking I and II (KCD2-style flip). */
    public static final int FLIP = 7;
    /** {@link ForgePayloads.State} states past the strike game's own (0 forging, 1 finished, 2 gone cold). */
    public static final int STATE_LEGEND = 4;
    public static final int STATE_LEGEND_LOST = 5;
    public static final int STATE_FLIPPED = 8;
    public static final int STATE_RUINED = 9;

    /**
     * A step of the client's forging game: {@link #BLOW} a hammer blow that settles a mark with this grade,
     * {@link #PASSED} a step that settled without a blow (a mark let pass, a tempering pass with its grade),
     * {@link #TEMPER_BLOW} a blow during a tempering pass (heard and felt, graded at the end of the pass).
     */
    public static void strike(ServerPlayer player, BlockPos pos, float accuracy, int kind) {
        ServerLevel level = player.serverLevel();
        if (!ForgeMetalLogic.isWithinReach(player, pos, 0.55) || !level.isLoaded(pos)
            || !(level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil)) {
            return;
        }
        if (kind != BLOW && kind != PASSED && kind != TEMPER_BLOW && kind != LEGEND && kind != SEAT && kind != FLIP) {
            return;
        }
        float safeAcc = Float.isFinite(accuracy) ? Math.max(0f, Math.min(1f, accuracy)) : 0f;
        long now = level.getGameTime();
        ItemStack blank = anvil.work();
        if (kind == LEGEND) {
            sealed(player, level, pos, anvil, blank, safeAcc, now);
            return;
        }
        if (kind == SEAT) {
            seated(player, level, pos, anvil, safeAcc);
            return;
        }
        if (ForgeWork.isRuined(blank)) {
            shatterRuined(player, level, pos, anvil, blank);
            ServerPlayNetworking.send(player, new ForgePayloads.State(pos, 0, ForgeMetalLogic.AMBIENT_TEMP_C, STATE_RUINED));
            return;
        }
        if (kind == FLIP) {
            if (ForgeWork.isBlank(blank) && !ForgeWork.isForged(blank) && player.getUUID().equals(anvil.striker())
                && ForgeWork.needsFlip(blank)) {
                performFlip(player, level, pos, anvil, blank, now);
            }
            return;
        }
        boolean blow = kind != PASSED;
        if (!ForgeWork.isBlank(blank) || ForgeWork.isForged(blank) || ForgeWork.isFinishing(blank)
            || !player.getUUID().equals(anvil.striker())
            || (blow && now - anvil.lastStrike() < 3)) {
            return;
        }
        if (blow && !ForgeWork.matchesRequiredHammer(blank, strikingHammer(player))) {
            return;
        }
        int thermalLvl = com.example.mod_template.alchemy.ProfessionEffects.level(player,
            com.example.mod_template.alchemy.ProfessionEffects.THERMAL_HOLD);
        int wardLvl = com.example.mod_template.alchemy.ProfessionEffects.level(player,
            com.example.mod_template.alchemy.ProfessionEffects.SCORCH_WARD);
        // the rate the session began with, the one the smith's screen counts by: metal, complexity and «Око на жар»
        float coolRate = anvil.coolPerTick();
        int blankTier = ForgeWork.tier(blank);
        float coolFactor = com.example.mod_template.alchemy.ProfessionEffects.anvilCoolFactor(thermalLvl);
        ForgeMetalLogic.MetalProfile profile = ForgeMetalLogic.profileFor(blank);
        if (ForgeWork.needsMidQuench(blank)) {
            cue(player.serverLevel(), pos, Cue.COLD);
            player.displayClientMessage(Component.translatable("message.mod_template.forge.need_mid_quench")
                .withStyle(ChatFormatting.AQUA), true);
            return;
        }
        int effMin = ForgeWork.effectiveMinForgeTemp(blank, profile);
        int effOver = ForgeWork.effectiveOverheatTemp(blank, profile);
        ForgeFlame reqFlame = ForgeWork.requiredFlame(blank);
        ForgeWork.Work before = ForgeWork.read(blank);
        boolean inTemperingStep = before != null && ForgeWork.temperingStagesFor(blank) > 0 && before.done() >= ForgeWork.marksOf(blank);
        // Tempering sparks actively keep the blade glowing during the sweep passes so Dragon Flame / final sweeps never freeze out!
        float effectiveCoolRate = inTemperingStep ? coolRate * 0.22f : coolRate;
        if (kind == TEMPER_BLOW) {
            if (!inTemperingStep) {
                return;
            }
            float temp = ForgeMetalLogic.readStackTemperature(blank, now, effectiveCoolRate) - 1.5f * coolFactor;
            anvil.setLastStrike(now);
            ForgeMetalLogic.writeStackTemperature(blank, Math.max(effMin - 120f, temp), now);
            anvil.setWork(blank);
            float heavyPitch = ForgeWork.requiresHeavyHammer(blank) ? 0.84f : 1.0f;
            level.playSound(null, pos, ModSounds.FORGE_TEMPER, SoundSource.BLOCKS, 0.3f + 0.25f * safeAcc,
                (1.2f + 0.4f * safeAcc) * heavyPitch);
            return;
        }
        float temp = ForgeMetalLogic.readStackTemperature(blank, now, effectiveCoolRate);
        // Never abort the final tempering completion packet because of passive cooling during the sweep animation!
        boolean completingTemper = !blow && inTemperingStep;
        if (!completingTemper && temp < effMin) {
            ServerPlayNetworking.send(player, new ForgePayloads.State(pos, before.done(), temp, 2));
            cue(level, pos, Cue.COLD);
            return;
        }
        if (completingTemper) {
            temp = Math.max(temp, ForgeWork.QUENCH_MIN_C + 220f);
        }
        int cycleBefore = ForgeWork.cycleOf(before.done(), before.strikes(), ForgeWork.totalCycles(blank));
        if (ForgeWork.needsFlip(blank)) {
            ServerPlayNetworking.send(player, new ForgePayloads.State(pos, before.done(), temp, 0));
            return;
        }
        if (!blow && !inTemperingStep) {
            // Expired mark sent by client: must ALWAYS score 0f and cannot bypass strike cadence
            if (now - anvil.lastStrike() < 3) {
                return;
            }
            safeAcc = 0f;
            anvil.setLastStrike(now);
        }
        if (blow) {
            anvil.setLastStrike(now);
        }
        ForgingRecipe recipe = ForgeWork.recipeOf(before, ForgingRecipes.SERVER);
        if (recipe == null || !canWorkRecipe(player, pos, recipe)) {
            anvil.setStriker(null);
            return;
        }
        float a = safeAcc;
        if (blow) {
            a = SmithPerks.steadied(a, SmithPerks.rank(player, "steady_hand"));
            if (profile != null && temp > effOver) {
                // Hammering overheated metal scales and degrades the blank (gentler increment so warnings register first).
                float resist = com.example.mod_template.alchemy.ProfessionEffects.scorchResistFactor(wardLvl);
                ForgeWork.addScorch(blank, 0.06f * resist);
                a = Math.min(a, 0.55f);
                net.minecraft.world.phys.Vec3 mid = workCentre(level, pos);
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.45f, 1.45f);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, mid.x, mid.y + 0.04, mid.z, 4, 0.14, 0.03, 0.14, 0.015);
                level.sendParticles(ParticleTypes.LAVA, mid.x, mid.y + 0.04, mid.z, 2, 0.12, 0.03, 0.12, 0.02);
                if (ForgeWork.isRuined(blank)) {
                    shatterRuined(player, level, pos, anvil, blank);
                    ServerPlayNetworking.send(player, new ForgePayloads.State(pos, before.done(), temp, STATE_RUINED));
                    return;
                }
            } else if (profile != null && temp < effMin + 40.0f) {
                a *= 0.90f;
            }
            int tier = recipe == null ? blankTier : recipe.tier();
            boolean overheatedNow = profile != null && temp > effOver;
            if (!overheatedNow && a >= 0.65f) {
                anvil.setRhythmStreak(anvil.rhythmStreak() + 1);
            } else {
                anvil.setRhythmStreak(0);
            }
            // KCD2 Rhythm Flow: 3+ consecutive fine/exquisite blows conserve 25% anvil heat so skilled smiths stay in flow.
            float rhythmSave = anvil.rhythmStreak() >= 3 ? 0.75f : 1.0f;
            temp -= (10 + 2 * tier) * coolFactor * rhythmSave;
        } else {
            anvil.setRhythmStreak(0);
        }
        ItemStack after = ForgeWork.strike(blank, a, ForgingRecipes.SERVER, level.registryAccess(), now);
        ForgeWork.Work afterWork = ForgeWork.read(after);
        int totalCycles = ForgeWork.totalCycles(after);
        int cycleAfter = afterWork == null ? cycleBefore : ForgeWork.cycleOf(afterWork.done(), afterWork.strikes(), totalCycles);
        boolean crossedCycle = !ForgeWork.isForged(after) && cycleAfter > cycleBefore;
        if (crossedCycle) {
            boolean doMidQuench = ForgeWork.requiresMidQuench(after);
            ForgeWork.setNeedsMidQuench(after, doMidQuench);
            ForgeWork.setNeedsReheat(after, true);
            if (doMidQuench) {
                // Keep the blank hot inside the juicy Thermal Shock band (595–820°C) so the smith can immediately lift it
                // with Tongs and plunge it into the Quench Barrel before moving to the next Hearth flame!
                temp = Math.max(ForgeWork.QUENCH_MIN_C + 145f, Math.min(Math.max(temp - 35f, 620f), 820f));
            } else {
                int nextMin = ForgeWork.effectiveMinForgeTemp(after, profile);
                temp = Math.min(temp, Math.max(ForgeMetalLogic.AMBIENT_TEMP_C + 120f, nextMin - 90f));
            }
        }
        ForgeMetalLogic.writeStackTemperature(after, temp, now);
        if (ForgeWork.isForged(after)) {
            // the game is over: its grade rolls the piece's level (the maker's −5..+10) and its stars
            boolean smith = isSmith(player);
            ForgeWork.reassignSmith(after, smith);
            if (smith) {
                SmithPerks.stamp(after, player, recipe);
            }
            ForgeWork.roll(after, com.example.mod_template.compat.ItemLevels.characterLevel(player),
                com.example.mod_template.craft.Maker.signature(player, com.example.mod_template.profession.Profession.BLACKSMITH), level.random);
            if (ForgeWork.legendPending(after)) {
                ForgeWork.noteHeat(after, temp);
                reserveSeal(after, player, now);
            }
        }
        anvil.setWork(after);

        if (blow) {
            level.playSound(null, pos, ModSounds.FORGE_STRIKE, SoundSource.BLOCKS, 0.35f + 0.25f * a, 0.9f + 0.5f * a);
            if (reqFlame != ForgeFlame.COAL) {
                net.minecraft.world.phys.Vec3 mid = workCentre(level, pos);
                level.sendParticles(reqFlame.primaryParticle(), mid.x, mid.y + 0.06, mid.z, 3 + Math.round(a * 4), 0.16, 0.05, 0.16, 0.03);
            }
        }

        if (ForgeWork.isForged(after)) {
            ForgeWork.Work w = ForgeWork.read(after);
            if (recipe != null && w != null && w.smith()) {
                ForgeWork.award(player, recipe, w);
            }
            if (ForgeWork.legendPending(after)) {
                // a legendary roll: the Seal of Legend on the anvil decides it, and the striker stays to play it
                ForgeReferee.beginSeal(player);
                ServerPlayNetworking.send(player, new ForgePayloads.State(pos, before.done() + 1, temp, STATE_LEGEND));
                level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.7f, 1.4f);
                return;
            }
            anvil.setStriker(null);
            if (!ForgeWork.requiresFinalQuench(after)) {
                ItemStack post = ForgeWork.finish(after, true, level.registryAccess());
                anvil.setWork(post);
                after = post;
                if (!ForgeWork.isBlank(post)) {
                    ForgeWork.broadcastLegendary(player, post);
                }
            }
            ServerPlayNetworking.send(player, new ForgePayloads.State(pos, before.done() + 1, temp, 1));
            level.playSound(null, pos, ModSounds.FORGE_DONE, SoundSource.BLOCKS, 0.78f, 1.02f);
            level.playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 0.34f, 1.40f);
            level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.15f, 1.88f);
            if (w != null && w.smith() && (ForgeWork.starCap(w) >= 4 || (recipe != null && recipe.tier() >= 5))) {
                int outStars = ForgeWork.outcomeStars(after, w);
                if (outStars < 4) {
                    player.displayClientMessage(Component.translatable(ForgeWork.missedLegend(after, w), outStars)
                        .withStyle(ChatFormatting.YELLOW), true);
                }
            }
            return;
        }
        int state = (crossedCycle || temp < effMin) ? 2 : 0;
        ServerPlayNetworking.send(player, new ForgePayloads.State(pos, ForgeWork.read(after).done(), temp, state));
        if (state == 2) {
            anvil.setStriker(null);
            cue(level, pos, Cue.COLD);
            if (crossedCycle) {
                ForgeFlame nextFlame = ForgeWork.requiredFlame(after);
                net.minecraft.world.phys.Vec3 mid = workCentre(level, pos);
                level.playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 0.32f, 1.48f);
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.45f, 1.32f);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, mid.x, mid.y + 0.08, mid.z, 8, 0.18, 0.05, 0.18, 0.02);
                level.sendParticles(ParticleTypes.CLOUD, mid.x, mid.y + 0.09, mid.z, 7, 0.16, 0.06, 0.16, 0.02);
                if (ForgeWork.needsMidQuench(after)) {
                    player.displayClientMessage(Component.translatable("message.mod_template.forge.cycle_quench",
                        cycleBefore + 1, totalCycles,
                        Component.translatable(nextFlame.nameKey()).withStyle(nextFlame.chatColor()))
                        .withStyle(ChatFormatting.AQUA), true);
                } else {
                    player.displayClientMessage(Component.translatable("message.mod_template.forge.cycle_reheat",
                        cycleBefore + 1, totalCycles,
                        Component.translatable(nextFlame.nameKey()).withStyle(nextFlame.chatColor()),
                        Component.translatable(nextFlame.sourceKey()).withStyle(ChatFormatting.WHITE))
                        .withStyle(ChatFormatting.GOLD), true);
                }
            }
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
        // Seal of Legend is truly prestigious: requires >= 80% precision on the golden sparks!
        boolean won = grade >= 0.80f - 1e-3f;
        ForgeWork.settleLegend(blank, won);
        float temp = ForgeWork.notedHeat(blank);
        ForgeMetalLogic.writeStackTemperature(blank, temp, now);
        ForgeWork.Work w = ForgeWork.read(blank);
        if (!ForgeWork.requiresFinalQuench(blank)) {
            blank = ForgeWork.finish(blank, true, level.registryAccess());
            if (!ForgeWork.isBlank(blank)) {
                ForgeWork.broadcastLegendary(player, blank);
            }
        }
        anvil.setWork(blank);
        anvil.setStriker(null);
        ServerPlayNetworking.send(player, new ForgePayloads.State(pos, w == null ? 0 : w.done(), temp, won ? 1 : STATE_LEGEND_LOST));
        if (won) {
            level.playSound(null, pos, ModSounds.SEAL_WON, SoundSource.BLOCKS, 0.8f, 1.2f);
            net.minecraft.world.phys.Vec3 mid = workCentre(level, pos);
            level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, mid.x, mid.y + 0.1, mid.z, 30, 0.25, 0.1, 0.25, 0.25);
        } else {
            level.playSound(null, pos, ModSounds.SEAL_LOST, SoundSource.BLOCKS, 0.8f, 0.8f);
        }
    }

    /** Flips a hot blank onto its opposite face between Marking I and II. */
    private static void performFlip(ServerPlayer player, ServerLevel level, BlockPos pos, ForgeAnvilBlockEntity anvil,
                                    ItemStack blank, long now) {
        ForgeMetalLogic.MetalProfile profile = ForgeMetalLogic.profileFor(blank);
        float coolRate = anvil.coolPerTick();
        float temp = ForgeMetalLogic.readStackTemperature(blank, now, coolRate) - 4f;
        ForgeWork.recordFlip(blank);
        ForgeMetalLogic.writeStackTemperature(blank, temp, now);
        anvil.setLastStrike(now);
        anvil.setWork(blank);
        net.minecraft.world.phys.Vec3 mid = workCentre(level, pos);
        level.playSound(null, pos, ModSounds.FORGE_FLIP, SoundSource.BLOCKS, 0.65f, 1.35f);
        level.playSound(null, pos, SoundEvents.ANVIL_STEP, SoundSource.BLOCKS, 0.55f, 1.55f);
        level.sendParticles(ParticleTypes.CRIT, mid.x, mid.y + 0.05, mid.z, 5, 0.18, 0.03, 0.18, 0.08);
        ForgeWork.Work w = ForgeWork.read(blank);
        int done = w == null ? 0 : w.done();
        int nextState = profile != null && temp < ForgeWork.effectiveMinForgeTemp(blank, profile) ? 2 : STATE_FLIPPED;
        ServerPlayNetworking.send(player, new ForgePayloads.State(pos, done, temp, nextState));
        if (nextState == 2) {
            anvil.setStriker(null);
            cue(level, pos, Cue.COLD);
        }
    }

    /** Breaks a completely burnt blank into slag coal and a small amount of recovered metal. */
    private static void shatterRuined(ServerPlayer player, ServerLevel level, BlockPos pos, ForgeAnvilBlockEntity anvil,
                                      ItemStack blank) {
        ForgeWork.Work w = ForgeWork.read(blank);
        ForgingRecipe r = w == null ? null : ForgeWork.recipeOf(w, ForgingRecipes.SERVER);
        anvil.setWork(ItemStack.EMPTY);
        anvil.setStriker(null);
        give(player, new ItemStack(net.minecraft.world.item.Items.COAL, 1));
        if (w != null) {
            int count = r == null ? 2 : r.metalCount();
            if (w.metal() == net.minecraft.world.item.Items.IRON_INGOT) {
                give(player, new ItemStack(net.minecraft.world.item.Items.IRON_NUGGET, Math.min(9, Math.max(2, count))));
            } else if (w.metal() == net.minecraft.world.item.Items.GOLD_INGOT) {
                give(player, new ItemStack(net.minecraft.world.item.Items.GOLD_NUGGET, Math.min(9, Math.max(2, count))));
            } else if (count >= 4) {
                give(player, new ItemStack(w.metal(), 1));
            } else {
                give(player, new ItemStack(net.minecraft.world.item.Items.COAL, 1));
            }
        }
        net.minecraft.world.phys.Vec3 mid = workCentre(level, pos);
        level.playSound(null, pos, SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 0.9f, 0.65f);
        level.playSound(null, pos, SoundEvents.BASALT_BREAK, SoundSource.BLOCKS, 0.8f, 0.85f);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, mid.x, mid.y + 0.06, mid.z, 10, 0.22, 0.06, 0.22, 0.02);
        level.sendParticles(ParticleTypes.ASH, mid.x, mid.y + 0.10, mid.z, 16, 0.26, 0.10, 0.26, 0.02);
        player.displayClientMessage(Component.translatable("message.mod_template.forge.ruined_shatter")
            .withStyle(ChatFormatting.DARK_RED), true);
    }

    public static void stop(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        if (ForgeMetalLogic.isWithinReach(player, pos, 4.0) && level.isLoaded(pos)
            && level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil
            && player.getUUID().equals(anvil.striker())) {
            anvil.setStriker(null);
        }
    }

    private static boolean canWorkRecipe(ServerPlayer player, BlockPos pos, ForgingRecipe recipe) {
        if (Unlocks.canForge(player, recipe.result())) {
            return true;
        }
        cue(player.serverLevel(), pos, Cue.LOCKED);
        com.example.mod_template.profession.Refuse.level(player, "message.mod_template.anvil.locked", com.example.mod_template.profession.Profession.BLACKSMITH, recipe.level(), recipe.result().getDescription());
        return false;
    }

    // Keep ownership on the workpiece across disconnects, chunk unloads and moves between anvils.
    private static void reserveSeal(ItemStack blank, ServerPlayer player, long now) {
        CustomData.update(DataComponents.CUSTOM_DATA, blank, root -> {
            CompoundTag work = root.getCompound(ForgeWork.KEY);
            work.putUUID("seal_owner", player.getUUID());
            work.putLong("seal_started", now);
        });
    }

    private static CompoundTag sealData(ItemStack blank) {
        return blank.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(ForgeWork.KEY);
    }

    private static boolean canMoveSeal(ForgeAnvilBlockEntity anvil, ServerPlayer player, long now) {
        if (!player.isShiftKeyDown() || !ForgeWork.legendPending(anvil.work())) {
            return false;
        }
        CompoundTag data = sealData(anvil.work());
        if (!data.hasUUID("seal_owner") || now - data.getLong("seal_started") < 300) {
            return false;
        }
        Player owner = player.serverLevel().getPlayerByUUID(data.getUUID("seal_owner"));
        return owner == null || !ForgeMetalLogic.isWithinReach(owner, anvil.getBlockPos(), 4.0);
    }

    /** True when another smith is actively striking or owns the pending Seal of Legend. */
    private static boolean isLockedByOther(ForgeAnvilBlockEntity anvil, Player player, long now) {
        if (ForgeWork.legendPending(anvil.work())) {
            CompoundTag data = sealData(anvil.work());
            if (data.hasUUID("seal_owner") && !data.getUUID("seal_owner").equals(player.getUUID())) {
                player.displayClientMessage(Component.translatable("message.mod_template.anvil.seal_reserved")
                    .withStyle(ChatFormatting.YELLOW), true);
                return true;
            }
        }
        return anvil.striker() != null && !anvil.striker().equals(player.getUUID())
            && (now - anvil.lastStrike() < 120 || ForgeWork.legendPending(anvil.work()));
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
        ForgingRecipe r = started.stream().filter(candidate -> Unlocks.canForge(player, candidate.result()))
            .findFirst().orElse(started.getFirst());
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
        return player.getAbilities().instabuild || Unlocks.level(player, Profession.BLACKSMITH) > 0;
    }

    /** What the anvil answers with instead of words. */
    enum Cue { NOPE, LOCKED, COLD, READY }

    /** A click the anvil does not take: the dull knock and the reason. */
    private static void refuse(Player player, BlockPos pos, String key) {
        cue(player.level(), pos, Cue.NOPE);
        player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.YELLOW), true);
    }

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

    /** After placing a blank with main-hand tongs the hammer can still be in the other hand. */
    public static ItemStack strikingHammer(Player player) {
        ItemStack main = player.getMainHandItem();
        return main.getItem() instanceof ForgeTongsItem && !ForgeTongsItem.hasHeldMetal(main)
            && player.getOffhandItem().getItem() instanceof ForgeHammerItem ? player.getOffhandItem() : main;
    }

    /** A left click with the hammer from the client: the same as a right click. */
    public static void hammer(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        ItemStack hammer = strikingHammer(player);
        if (!(hammer.getItem() instanceof ForgeHammerItem) || !level.isLoaded(pos)) {
            return;
        }
        if (!ForgeMetalLogic.isWithinReach(player, pos, 0.45)) {
            player.displayClientMessage(Component.translatable("message.mod_template.forge.too_far")
                .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (!(level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil) || !Claims.orTell(player, Claims.mayUse(player, pos))) {
            return;
        }
        use(hammer, level, pos, player, hammer == player.getMainHandItem() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, anvil);
    }

    private static void give(Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }
}
