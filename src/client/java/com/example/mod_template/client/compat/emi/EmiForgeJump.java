package com.example.mod_template.client.compat.emi;

import com.example.mod_template.forge.ForgeAnvilBlock;
import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.forge.ForgeFlame;
import com.example.mod_template.forge.ForgeHammerItem;
import com.example.mod_template.forge.ForgeHearthBlock;
import com.example.mod_template.forge.ForgeHearthBlockEntity;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.forge.ForgeTongsItem;
import com.example.mod_template.forge.ForgeToolRackBlock;
import com.example.mod_template.forge.IngotPileBlock;
import com.example.mod_template.forge.QuenchBarrelBlock;
import com.example.mod_template.forge.QuenchBarrelBlockEntity;
import com.example.mod_template.jeweler.CutGemItem;
import com.example.mod_template.smith.FieldRepairKitItem;
import com.example.mod_template.smith.ForgeOilItem;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.EmiStackInteraction;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Live context-aware EMI stage launcher: pressing the Forge Guide key ({@code H}) either while standing at a forge
 * station in the world (Anvil, Hearth, Quench Barrel, Grindstone, Ingot Pile, or holding a blank/tongs) OR while
 * hovering a live blank / forged item in any inventory screen opens EMI directly on the <b>exact continuation stage</b>
 * for that specific workpiece.
 */
public final class EmiForgeJump {

    private EmiForgeJump() {
    }

    /** Opens the exact relevant EMI stage page for what the player is looking at or holding in the world. */
    public static boolean openFromWorld(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            return false;
        }
        Level level = mc.level;
        long now = level.getGameTime();

        // 1. Check the targeted forge station in front of the player first
        if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
            && mc.player.getEyePosition().distanceToSqr(hit.getLocation()) <= 36.0) {
            BlockPos pos = hit.getBlockPos();
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof ForgeAnvilBlock) {
                EmiRecipe target = resolveAnvil(level, pos, state, now);
                if (display(target)) {
                    return true;
                }
            } else if (state.getBlock() instanceof ForgeHearthBlock) {
                EmiRecipe target = resolveHearth(level, pos, state);
                if (display(target)) {
                    return true;
                }
            } else if (state.getBlock() instanceof QuenchBarrelBlock) {
                EmiRecipe target = resolveBarrel(level, pos, now);
                if (display(target)) {
                    return true;
                }
            } else if (state.is(Blocks.GRINDSTONE)) {
                EmiRecipe target = resolveStack(mc.player.getMainHandItem(), level, now);
                if (target == null) {
                    target = EmiForgeStages.stageRecipe(EmiForgeStages.Stage.SHARPEN);
                }
                if (display(target)) {
                    return true;
                }
            } else if (state.getBlock() instanceof ForgeToolRackBlock || state.getBlock() instanceof IngotPileBlock) {
                return display(EmiForgeStages.stageRecipe(EmiForgeStages.Stage.UTILITY));
            }
        }

        // 2. Check main hand, then offhand (live Forge Blank, Forge Tongs holding metal, forged piece, oil, gem, kit)
        EmiRecipe fromMain = resolveStack(mc.player.getMainHandItem(), level, now);
        if (display(fromMain)) {
            return true;
        }
        EmiRecipe fromOff = resolveStack(mc.player.getOffhandItem(), level, now);
        if (display(fromOff)) {
            return true;
        }

        // 3. Fallback: open the Step-by-Step Forging Stages category so the player always sees the full guide!
        EmiApi.displayRecipeCategory(EmiForgeStages.STAGES_CATEGORY);
        return true;
    }

    /** Opens the exact next stage page for whatever stack is hovered under the cursor inside an inventory/GUI screen. */
    public static boolean openFromHoveredGui(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            return false;
        }
        EmiStackInteraction hovered = EmiApi.getHoveredStack(false);
        if (hovered == null || hovered.isEmpty()) {
            return false;
        }
        EmiStack first = hovered.getStack().getEmiStacks().isEmpty() ? null : hovered.getStack().getEmiStacks().get(0);
        if (first == null) {
            return false;
        }
        ItemStack stack = first.getItemStack();
        if (stack.isEmpty()) {
            return false;
        }
        EmiRecipe target = resolveStack(stack, mc.level, mc.level.getGameTime());
        return display(target);
    }

    @Nullable
    private static EmiRecipe resolveAnvil(Level level, BlockPos pos, BlockState state, long now) {
        BlockPos back = ForgeAnvilBlock.workPos(pos, state);
        if (!(level.getBlockEntity(back) instanceof ForgeAnvilBlockEntity anvil)) {
            return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.BLANK);
        }
        ItemStack work = anvil.work();
        if (!work.isEmpty()) {
            return resolveStack(work, level, now);
        }
        List<ItemStack> mats = anvil.materials();
        if (!mats.isEmpty()) {
            List<ForgingRecipe> ready = ForgingRecipes.CLIENT.readyToForge(mats);
            if (!ready.isEmpty()) {
                ForgingRecipe r = ready.get(Math.floorMod(anvil.choice(), ready.size()));
                ForgeWork.ColdMetal cold = ForgeWork.coldestUnheatedMetal(r, mats, now);
                if (cold != null) {
                    EmiRecipe h = EmiForgeStages.heatingRecipe(cold.stack().getItem());
                    return h != null ? h : EmiForgeStages.stageRecipe(EmiForgeStages.Stage.HEAT);
                }
                EmiRecipe page = EmiForging.forgingRecipe(r.result());
                if (page != null) {
                    return page;
                }
            }
            List<ForgingRecipe> started = ForgingRecipes.CLIENT.startedToForge(mats);
            if (!started.isEmpty()) {
                EmiRecipe page = EmiForging.forgingRecipe(started.get(0).result());
                if (page != null) {
                    return page;
                }
            }
        }
        return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.BLANK);
    }

    @Nullable
    private static EmiRecipe resolveHearth(Level level, BlockPos pos, BlockState state) {
        ForgeHearthBlockEntity hearth = ForgeHearthBlock.findController(level, pos, state);
        if (hearth != null) {
            for (int i = 0; i < ForgeHearthBlockEntity.SLOT_COUNT; i++) {
                ItemStack st = hearth.workpiece(i);
                if (!st.isEmpty()) {
                    Item metal = metalOf(st);
                    if (metal != null) {
                        EmiRecipe h = EmiForgeStages.heatingRecipe(metal);
                        if (h != null) {
                            return h;
                        }
                    }
                }
            }
        }
        return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.HEAT);
    }

    @Nullable
    private static EmiRecipe resolveBarrel(Level level, BlockPos pos, long now) {
        if (level.getBlockEntity(pos) instanceof QuenchBarrelBlockEntity barrel && barrel.hasItem()) {
            ItemStack st = barrel.storedItem();
            if (ForgeWork.isBare(st) || ForgeWork.isFinishing(st)) {
                return resolveStack(st, level, now);
            }
        }
        return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.QUENCH);
    }

    /** Maps any live item stack (blank at any stage, tongs, finished gear, oil, gem, kit, metal) to its exact EMI stage. */
    @Nullable
    static EmiRecipe resolveStack(ItemStack stack, Level level, long now) {
        if (stack.isEmpty()) {
            return null;
        }
        // Unwrap Forge Tongs so holding a hot blank or ingot in tongs opens its exact next stage!
        float temp = ForgeMetalLogic.readStackTemperature(stack, now);
        if (stack.getItem() instanceof ForgeTongsItem) {
            if (!ForgeTongsItem.hasHeldMetal(stack)) {
                return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.HEAT);
            }
            temp = ForgeTongsItem.getHeldTemperature(stack, now);
            stack = ForgeTongsItem.getHeldMetal(stack, level.registryAccess());
            if (stack.isEmpty()) {
                return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.HEAT);
            }
        }

        // 1. Live Forge Blank: detect exact current forging stage!
        if (ForgeWork.isBlank(stack)) {
            ForgeWork.Work w = ForgeWork.read(stack);
            Item resultItem = w == null ? null : BuiltInRegistries.ITEM.get(w.recipe());
            if (ForgeWork.isRuined(stack)) {
                return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.HEAT);
            }
            if (ForgeWork.needsSharpen(stack)) {
                return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.SHARPEN);
            }
            if (ForgeWork.needsOil(stack)) {
                return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.OIL);
            }
            if (ForgeWork.isBare(stack)) {
                return EmiForgeStages.stageRecipe(resultItem != null && ForgeWork.finishedBySharpening(new ItemStack(resultItem))
                    ? EmiForgeStages.Stage.SHARPEN : EmiForgeStages.Stage.OIL);
            }
            if (ForgeWork.legendPending(stack)) {
                return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.FORGE);
            }
            if (ForgeWork.isForged(stack)) {
                return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.QUENCH);
            }
            // Still needs forging: if cold or wrong flame -> Heat stage (or exact metal temp chart); if hot -> Forge stage!
            ForgeMetalLogic.MetalProfile prof = ForgeMetalLogic.profileFor(stack);
            float minForge = ForgeWork.effectiveMinForgeTemp(stack, prof);
            boolean wrongFlame = ForgeWork.heatedFlame(stack) != ForgeWork.requiredFlame(stack);
            if (wrongFlame || temp < minForge) {
                if (ForgeWork.requiredFlame(stack) != ForgeFlame.COAL) {
                    return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.HEAT);
                }
                Item metal = w != null ? w.metal() : null;
                EmiRecipe h = metal != null ? EmiForgeStages.heatingRecipe(metal) : null;
                return h != null ? h : EmiForgeStages.stageRecipe(EmiForgeStages.Stage.HEAT);
            }
            return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.FORGE);
        }

        // 2. Finished forged piece: check if it still needs Sharpening / Oiling (final third of stars!), else show Forging/Finishing!
        if (ForgingRecipes.CLIENT.isForged(stack.getItem())) {
            var stage = ForgeWork.stage(stack);
            if (stage != null && stage.getFloat("finish") < 0.99f) {
                EmiRecipe fin = EmiForging.finishingRecipe(stack.getItem());
                if (fin != null) {
                    return fin;
                }
                return EmiForgeStages.stageRecipe(ForgeWork.finishedBySharpening(stack)
                    ? EmiForgeStages.Stage.SHARPEN : EmiForgeStages.Stage.OIL);
            }
            EmiRecipe fin = EmiForging.finishingRecipe(stack.getItem());
            return fin != null ? fin : EmiForging.forgingRecipe(stack.getItem());
        }

        // 3. Blacksmith tools, oils, cut gems, repair kits, and heatable metals
        if (stack.getItem() instanceof ForgeHammerItem) {
            return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.FORGE);
        }
        if (stack.getItem() instanceof ForgeOilItem) {
            return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.OIL);
        }
        if (stack.getItem() instanceof CutGemItem) {
            EmiRecipe inlay = EmiForging.inlayRecipe(stack.getItem());
            return inlay != null ? inlay : EmiForgeStages.stageRecipe(EmiForgeStages.Stage.INLAY);
        }
        if (stack.getItem() instanceof FieldRepairKitItem) {
            return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.UTILITY);
        }
        if (ForgeFlame.fromInfusionItem(stack) != null) {
            EmiRecipe flames = EmiForgeStages.flamesRecipe();
            return flames != null ? flames : EmiForgeStages.stageRecipe(EmiForgeStages.Stage.HEAT);
        }
        EmiRecipe heat = EmiForgeStages.heatingRecipe(stack.getItem());
        if (heat != null) {
            return heat;
        }
        return null;
    }

    @Nullable
    private static Item metalOf(ItemStack stack) {
        if (ForgeWork.isBlank(stack)) {
            ForgeWork.Work w = ForgeWork.read(stack);
            return w == null ? null : w.metal();
        }
        return stack.getItem();
    }

    private static boolean display(@Nullable EmiRecipe recipe) {
        if (recipe == null) {
            return false;
        }
        EmiForgeWidgets.clickSound();
        EmiApi.displayRecipe(recipe);
        return true;
    }
}
