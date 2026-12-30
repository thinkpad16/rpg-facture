package com.example.mod_template.client.compat.emi;

import com.example.mod_template.farmer.FarmerSupplies;
import com.example.mod_template.farmer.SeedSelection;
import com.example.mod_template.farmer.CropCatalog;
import com.example.mod_template.unlock.Unlocks;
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
import com.example.mod_template.client.smith.AnvilPlan;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.EmiStackInteraction;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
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
                ItemStack held = mc.player.getMainHandItem();
                if (!(held.getItem() instanceof ForgeTongsItem && ForgeTongsItem.hasHeldMetal(held))) {
                    held = mc.player.getOffhandItem();
                }
                EmiRecipe target = held.getItem() instanceof ForgeTongsItem && ForgeTongsItem.hasHeldMetal(held)
                    ? resolveStack(held, level, now) : resolveBarrel(level, pos, now);
                if (display(target)) {
                    return true;
                }
            } else if (state.is(Blocks.GRINDSTONE)) {
                ItemStack main = mc.player.getMainHandItem();
                if (com.example.mod_template.mining.Polishing.gem(main)) {
                    EmiRecipe polish = EmiMining.polishRecipe();
                    if (display(polish)) {
                        return true;
                    }
                }
                EmiRecipe target = resolveStack(main, level, now);
                if (target == null) {
                    target = EmiForgeStages.stageRecipe(EmiForgeStages.Stage.SHARPEN);
                }
                if (display(target)) {
                    return true;
                }
            } else if (state.getBlock() instanceof com.example.mod_template.mining.crucible.CrucibleSmelterBlock) {
                Item loaded = (level.getBlockEntity(pos) instanceof com.example.mod_template.mining.crucible.CrucibleSmelterBlockEntity cbe
                    && !cbe.oreStack().isEmpty()) ? cbe.oreStack().getItem() : null;
                return display(EmiMining.crucibleRecipe(loaded));
            } else if (state.getBlock() instanceof ForgeToolRackBlock || state.getBlock() instanceof IngotPileBlock) {
                return display(EmiForgeStages.stageRecipe(EmiForgeStages.Stage.UTILITY));
            } else if (state.getBlock() instanceof com.example.mod_template.jeweler.JewelerTableBlock) {
                return display(EmiProfessions.guideRecipe(EmiProfessions.Guide.JEWELER));
            } else if (state.getBlock() == com.example.mod_template.alchemy.AlchemyContent.MORTAR
                || state.getBlock() == com.example.mod_template.alchemy.AlchemyContent.ALEMBIC
                || state.getBlock() == com.example.mod_template.alchemy.AlchemyContent.SHELF
                || state.getBlock() == com.example.mod_template.alchemy.AlchemyContent.CIRCLE) {
                return display(EmiProfessions.guideRecipe(EmiProfessions.Guide.ALCHEMY));
            } else if (state.getBlock() instanceof com.example.mod_template.gather.DryingRackBlock
                || state.getBlock() instanceof com.example.mod_template.herb.RpgHerbBlock
                || state.getBlock() instanceof com.example.mod_template.moss.RpgMossBlock
                || state.getBlock() instanceof com.example.mod_template.bamboo.RpgBambooBlock
                || state.getBlock() instanceof com.example.mod_template.resin.RpgResinBlock
                || state.getBlock() instanceof com.example.mod_template.reed.RpgReedBlock
                || state.getBlock() instanceof com.example.mod_template.lily.RpgLilyBlock
                || state.getBlock() instanceof net.ledok.potions_ld.vitality.RpgVitalityBushBlock) {
                return display(EmiProfessions.guideRecipe(EmiProfessions.Guide.GATHER));
            } else if (state.getBlock() instanceof com.example.mod_template.mining.crystal.RpgCrystalBlock) {
                return display(EmiMining.crystalAmbushRecipe());
            } else if (state.getBlock() instanceof com.example.mod_template.ore.RpgOreBlock ore) {
                EmiRecipe vein = EmiMining.veinRecipe(ore.getTier());
                return display(vein != null ? vein : EmiProfessions.guideRecipe(EmiProfessions.Guide.MINING));
            } else if (state.is(SeedSelection.TABLE)) {
                return display(EmiProfessions.guideRecipe(EmiProfessions.Guide.SELECTION));
            } else if (state.getBlock() instanceof net.minecraft.world.level.block.FarmBlock
                || CropCatalog.identify(state) != null || Unlocks.CLIENT.cropLevel(state.getBlock()) >= 0
                || com.example.mod_template.farmer.FarmerRules.isStem(state)) {
                return display(EmiProfessions.guideRecipe(EmiProfessions.Guide.FARM));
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
            AnvilPlan plan = AnvilPlan.of(anvil);
            List<ForgingRecipe> ready = plan.ready();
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
            ForgingRecipe suggestion = plan.suggestion();
            if (suggestion != null) {
                EmiRecipe page = EmiForging.forgingRecipe(suggestion.result());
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
            // Match extractHottestMetal(), including its first-slot tie break.
            int slot = -1;
            float hottest = -1f;
            for (int i = 0; i < ForgeHearthBlockEntity.SLOT_COUNT; i++) {
                if (!hearth.workpiece(i).isEmpty() && hearth.workpieceTempC(i) > hottest) {
                    slot = i;
                    hottest = hearth.workpieceTempC(i);
                }
            }
            if (slot >= 0) {
                ItemStack selected = hearth.workpiece(slot);
                if (ForgeWork.isBlank(selected)) {
                    EmiRecipe path = EmiForgePath.forBlank(selected, hottest, level.getGameTime());
                    if (path != null) return path;
                    EmiRecipe next = pendingStage(selected, hottest);
                    if (next != null) {
                        return next;
                    }
                    if (hearth.isLit() && hearth.flame() == ForgeWork.requiredFlame(selected)
                        && hottest >= ForgeWork.effectiveMinForgeTemp(selected, ForgeMetalLogic.profileFor(selected))) {
                        return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.FORGE);
                    }
                }
                Item metal = metalOf(selected);
                EmiRecipe chart = metal == null ? null : EmiForgeStages.heatingRecipe(metal);
                if (chart != null) {
                    return chart;
                }
            }
        }
        return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.HEAT);
    }

    @Nullable
    private static EmiRecipe resolveBarrel(Level level, BlockPos pos, long now) {
        if (level.getBlockEntity(pos) instanceof QuenchBarrelBlockEntity barrel && barrel.hasItem()) {
            ItemStack st = barrel.storedItem();
            if (ForgeWork.isBlank(st)) {
                EmiRecipe path = EmiForgePath.forBlank(st, barrel.itemTempC(), now);
                if (path != null) return path;
                EmiRecipe next = pendingStage(st, barrel.itemTempC());
                return next != null ? next : resolveStack(st, level, now);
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
            EmiRecipe path = EmiForgePath.forBlank(stack, temp, now);
            if (path != null) return path;
            ForgeWork.Work w = ForgeWork.read(stack);
            EmiRecipe next = pendingStage(stack, temp);
            if (next != null) {
                return next;
            }
            // Still needs forging: if cold or wrong flame -> Heat stage (or exact metal temp chart); if hot -> Forge stage!
            ForgeMetalLogic.MetalProfile prof = ForgeMetalLogic.profileFor(stack);
            float minForge = ForgeWork.effectiveMinForgeTemp(stack, prof);
            boolean wrongFlame = ForgeWork.heatedFlame(stack) != ForgeWork.requiredFlame(stack);
            if (ForgeWork.needsReheat(stack) || wrongFlame || temp < minForge) {
                if (ForgeWork.requiredFlame(stack) != ForgeFlame.COAL) {
                    return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.HEAT);
                }
                Item metal = w != null ? w.metal() : null;
                EmiRecipe h = metal != null ? EmiForgeStages.heatingRecipe(metal) : null;
                return h != null ? h : EmiForgeStages.stageRecipe(EmiForgeStages.Stage.HEAT);
            }
            return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.FORGE);
        }

        // A datapack can disable both finishing steps.
        if (ForgingRecipes.CLIENT.isForged(stack.getItem())) {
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
        // 4. Other profession stations, upgrades, and tools -> jump straight to their EMI Profession Guide!
        if (stack.is(com.example.mod_template.registry.ModBlocks.JEWELER_TABLE.asItem())
            || stack.getItem() instanceof com.example.mod_template.jeweler.JewelerUpgradeItem
            || com.example.mod_template.jeweler.GemLink.isCut(stack)
            || com.example.mod_template.jeweler.GemKind.raw(stack) != null) {
            return EmiProfessions.guideRecipe(EmiProfessions.Guide.JEWELER);
        }
        var ether = com.example.mod_template.alchemy.ether.EtherContent.etherOf(stack);
        if (ether != null || stack.is(com.example.mod_template.alchemy.ether.EtherContent.LAMP)) {
            return EmiHowTo.byPath("/ether/" + (ether == null ? com.example.mod_template.alchemy.ether.Ether.WATER : ether).id());
        }
        var written = com.example.mod_template.alchemy.RecipeSheet.recipe(stack);
        if (stack.is(com.example.mod_template.alchemy.ether.EtherContent.ELIXIR)
            || written != null && com.example.mod_template.alchemy.formula.Formula.is(written)) {
            return EmiHowTo.byPath("/elixir");
        }
        if (stack.is(com.example.mod_template.alchemy.AlchemyContent.MORTAR.asItem())
            || stack.is(com.example.mod_template.alchemy.AlchemyContent.ALEMBIC.asItem())
            || stack.is(com.example.mod_template.alchemy.AlchemyContent.CIRCLE.asItem())
            || stack.is(com.example.mod_template.alchemy.AlchemyContent.SHELF.asItem())
            || stack.is(com.example.mod_template.alchemy.AlchemyContent.PHILOSOPHERS_STONE)
            || stack.is(com.example.mod_template.alchemy.AlchemyContent.WRITTEN_RECIPE)
            || stack.getItem() instanceof com.example.mod_template.alchemy.WeaponOil
            || com.example.mod_template.alchemy.AlchemyContent.isPowder(stack.getItem())) {
            return EmiProfessions.guideRecipe(EmiProfessions.Guide.ALCHEMY);
        }
        if (stack.is(com.example.mod_template.gather.GatherContent.DRYING_RACK_ITEM)
            || stack.is(com.example.mod_template.gather.GatherContent.SATCHEL)) {
            return EmiProfessions.guideRecipe(EmiProfessions.Guide.GATHER);
        }
        if (stack.is(com.example.mod_template.registry.ModItems.CRUCIBLE_SMELTER)) {
            return EmiMining.crucibleRecipe(null);
        }
        if (com.example.mod_template.mining.crucible.CrucibleRecipes.forRaw(stack) != null) {
            return EmiMining.crucibleRecipe(stack.getItem());
        }
        if (stack.is(com.example.mod_template.mining.MiningContent.GOLD_PAN)
            || com.example.mod_template.mining.PanFinds.all().contains(stack.getItem())) {
            return EmiMining.panRecipe();
        }
        if (stack.is(com.example.mod_template.registry.ModItems.CRYSTAL_SPIDER_SPAWN_EGG)
            || stack.is(com.example.mod_template.registry.ModItems.CRYSTAL_ZOMBIE_SPAWN_EGG)
            || stack.is(com.example.mod_template.registry.ModItems.CRYSTAL_SKELETON_SPAWN_EGG)
            || (stack.getItem() instanceof net.minecraft.world.item.BlockItem bi
                && bi.getBlock() instanceof com.example.mod_template.mining.crystal.RpgCrystalBlock)) {
            return EmiMining.crystalAmbushRecipe();
        }
        if (com.example.mod_template.mining.Polishing.gem(stack)) {
            return EmiMining.polishRecipe();
        }
        if (stack.is(SeedSelection.TABLE_ITEM) || SeedSelection.plantable(stack)) {
            return EmiProfessions.guideRecipe(EmiProfessions.Guide.SELECTION);
        }
        if (stack.is(com.example.mod_template.farmer.FarmerContent.HUMUS)
            || stack.is(com.example.mod_template.farmer.FarmerContent.TENDED_FARMLAND.asItem())
            || stack.is(FarmerSupplies.SICKLE) || stack.is(FarmerSupplies.SATCHEL)
            || stack.is(FarmerSupplies.ALCHEMICAL) || stack.is(FarmerSupplies.MINERAL)
            || stack.getItem() instanceof net.minecraft.world.item.HoeItem
            || Unlocks.CLIENT.crops.containsKey(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()))) {
            return EmiProfessions.guideRecipe(EmiProfessions.Guide.FARM);
        }
        return null;
    }

    @Nullable
    private static EmiRecipe pendingStage(ItemStack stack, float temp) {
        if (ForgeWork.isRuined(stack)) {
            return EmiForgeStages.salvageRecipe();
        }
        if (ForgeWork.needsSharpen(stack) || (ForgeWork.isBare(stack) && ForgeWork.requiresSharpen(stack))) {
            return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.SHARPEN);
        }
        if (ForgeWork.needsOil(stack) || (ForgeWork.isBare(stack) && ForgeWork.requiresOil(stack))) {
            return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.OIL);
        }
        if (ForgeWork.legendPending(stack)) {
            return EmiForgeStages.stageRecipe(EmiForgeStages.Stage.FORGE);
        }
        if (ForgeWork.needsMidQuench(stack) || ForgeWork.isForged(stack)) {
            return EmiForgeStages.stageRecipe(temp >= ForgeWork.QUENCH_MIN_C
                ? EmiForgeStages.Stage.QUENCH : EmiForgeStages.Stage.HEAT);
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
