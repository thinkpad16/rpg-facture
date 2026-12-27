package net.ledok.potions_ld.blocks.entity;

import net.ledok.potions_ld.blocks.AlchemyTableBlock;
import net.ledok.potions_ld.config.PotionsLdConfig;
import net.ledok.potions_ld.items.StationUpgradeItem;
import net.ledok.potions_ld.registry.ItemRegistry;
import net.ledok.potions_ld.recipe.CountedIngredient;
import net.ledok.potions_ld.recipe.PotionBrewingRecipe;
import net.ledok.potions_ld.recipe.PotionBrewingRecipeType;
import net.ledok.potions_ld.screen.AlchemyTableScreenHandler;
import net.ledok.potions_ld.util.ImplementedInventory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public class AlchemyTableBlockEntity extends BlockEntity implements MenuProvider, ImplementedInventory, WorldlyContainer,
    com.example.mod_template.craft.CraftGame.Host {
    private final NonNullList<ItemStack> inventory = NonNullList.withSize(8, ItemStack.EMPTY);
    private static final int INPUT_SLOT_1 = 0;
    private static final int INPUT_SLOT_2 = 1;
    private static final int INPUT_SLOT_3 = 2;
    private static final int INPUT_SLOT_4 = 3;
    private static final int OUTPUT_SLOT = 4;
    private static final int UPGRADE_SLOT_1 = 5;
    private static final int UPGRADE_SLOT_2 = 6;
    private static final int UPGRADE_SLOT_3 = 7;
    
    private static final int[] TOP_SLOTS = {INPUT_SLOT_1, INPUT_SLOT_2, INPUT_SLOT_3, INPUT_SLOT_4};
    /** Sides take ingredients in and give the finished potion out (hoppers, Create funnels and chutes on any side). */
    private static final int[] SIDE_SLOTS = {INPUT_SLOT_1, INPUT_SLOT_2, INPUT_SLOT_3, INPUT_SLOT_4, OUTPUT_SLOT};
    private static final int[] BOTTOM_SLOTS = {OUTPUT_SLOT};

    protected final ContainerData data;
    private int progress = 0;
    private int maxProgress = 100;
    private RecipeHolder<PotionBrewingRecipe> activeRecipe = null;
    /** The batch's recipe as saved, found again on the first tick (the world is not there yet while loading). */
    private ResourceLocation pendingRecipe = null;
    /** The alchemist's layer: the batch's quality from its gathered ingredients, its stir grade (-1 not stirred),
     * the brewer's perks when they stirred, a stir in play (held brew), the alchemist level of the last hand. */
    private int batchQuality = 1;
    private int stirGrade = -1;
    private int[] brewer = new int[0];
    private String brewerName = "";
    private long stirUntil = 0;
    private int stirToken = 0;
    private int handLevel = 0;
    /** The tier (0..3) of the essence added to this batch, -1 none. */
    private int essenceTier = -1;

    public AlchemyTableBlockEntity(BlockPos pos, BlockState state) {
        super(BlockEntityTypeRegistry.ALCHEMY_TABLE, pos, state);
        this.data = new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case 0 -> AlchemyTableBlockEntity.this.progress;
                    case 1 -> AlchemyTableBlockEntity.this.maxProgress;
                    case 2 -> AlchemyTableBlockEntity.this.stirState();
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) {
                switch (index) {
                    case 0 -> AlchemyTableBlockEntity.this.progress = value;
                    case 1 -> AlchemyTableBlockEntity.this.maxProgress = value;
                }
            }

            @Override
            public int getCount() {
                return 3;
            }
        };
    }

    private AlchemyTableBlockEntity getMainPart() {
        if (this.level == null) return this;
        BlockState state = this.getBlockState();
        if (state.getValue(AlchemyTableBlock.CHEST_TYPE) == ChestType.RIGHT) {
            Direction facing = state.getValue(AlchemyTableBlock.FACING);
            BlockPos mainPos = this.worldPosition.relative(facing.getCounterClockWise());
            BlockEntity be = this.level.getBlockEntity(mainPos);
            if (be instanceof AlchemyTableBlockEntity mainBe) {
                return mainBe;
            }
        }
        return this;
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) return main.getSlotsForFace(side);

        if (side == Direction.DOWN) {
            return BOTTOM_SLOTS;
        } else if (side == Direction.UP) {
            return TOP_SLOTS;
        } else {
            return SIDE_SLOTS;
        }
    }

    @Override
    public boolean canPlaceItemThroughFace(int index, ItemStack itemStack, @Nullable Direction direction) {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) return main.canPlaceItemThroughFace(index, itemStack, direction);

        if (direction != Direction.DOWN) {
            return index >= INPUT_SLOT_1 && index <= INPUT_SLOT_4;
        }
        return false;
    }

    @Override
    public boolean canTakeItemThroughFace(int index, ItemStack stack, Direction direction) {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) return main.canTakeItemThroughFace(index, stack, direction);

        // Out from below and from the sides; the top is input only.
        return direction != Direction.UP && index == OUTPUT_SLOT;
    }

    @Override
    public void setChanged() {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) {
            main.setChanged();
            return;
        }
        updateBlockState();
        super.setChanged();
    }

    private void updateBlockState() {
        if (level != null && !level.isClientSide) {
            BlockState currentState = getBlockState();
            boolean hasSpeed = hasUpgrade(ItemRegistry.SPEED_UPGRADE);
            boolean hasEfficiency = hasUpgrade(ItemRegistry.EFFICIENCY_UPGRADE);
            boolean hasFortune = hasUpgrade(ItemRegistry.FORTUNE_UPGRADE);

            BlockState newState = currentState
                    .setValue(AlchemyTableBlock.HAS_SPEED_UPGRADE, hasSpeed)
                    .setValue(AlchemyTableBlock.HAS_EFFICIENCY_UPGRADE, hasEfficiency)
                    .setValue(AlchemyTableBlock.HAS_FORTUNE_UPGRADE, hasFortune);

            if (currentState != newState) {
                level.setBlock(worldPosition, newState, 3);
            }
        }
    }

    @Override
    public NonNullList<ItemStack> getItems() {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) return main.getItems();
        return inventory;
    }

    @Override
    public @NotNull ItemStack getItem(int slot) {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) return main.getItem(slot);
        return ImplementedInventory.super.getItem(slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) {
            main.setItem(slot, stack);
            return;
        }
        ImplementedInventory.super.setItem(slot, stack);
    }

    @Override
    public boolean isEmpty() {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) return main.isEmpty();
        return ImplementedInventory.super.isEmpty();
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) return main.removeItem(slot, count);
        return ImplementedInventory.super.removeItem(slot, count);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) return main.removeItemNoUpdate(slot);
        return ImplementedInventory.super.removeItemNoUpdate(slot);
    }

    @Override
    public void clearContent() {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) {
            main.clearContent();
            return;
        }
        ImplementedInventory.super.clearContent();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) return main.canPlaceItem(slot, stack);

        if (slot >= INPUT_SLOT_1 && slot <= INPUT_SLOT_4) {
            return true;
        } else if (slot == OUTPUT_SLOT) {
            return false;
        } else if (slot >= UPGRADE_SLOT_1 && slot <= UPGRADE_SLOT_3) {
            return stack.getItem() instanceof StationUpgradeItem && !hasUpgrade(stack.getItem());
        }
        return false;
    }

    private boolean hasUpgrade(Item item) {
        for (int i = UPGRADE_SLOT_1; i <= UPGRADE_SLOT_3; i++) {
            if (inventory.get(i).getItem() == item) {
                return true;
            }
        }
        return false;
    }

    /** Ingredient count required after applying the Efficiency upgrade (if present). */
    private int getRequiredCount(CountedIngredient ingredient) {
        int count = ingredient.count();
        if (hasUpgrade(ItemRegistry.EFFICIENCY_UPGRADE)) {
            count = Math.max(1, Math.round(count * PotionsLdConfig.get().efficiencyCostMultiplier));
        }
        return count;
    }

    @Override
    public @NotNull Component getDisplayName() {
        return Component.translatable("block.potions_ld.alchemy_table");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int syncId, Inventory playerInventory, Player player) {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) return main.createMenu(syncId, playerInventory, player);
        int mine = com.example.mod_template.alchemy.Alchemy.level(player);
        boolean idle = true;
        for (int i = INPUT_SLOT_1; i <= INPUT_SLOT_4; i++) {
            idle &= getItem(i).isEmpty();
        }
        // a lower alchemist looking in does not stop the batches a higher one has laid out
        if (mine >= handLevel || idle) {
            this.handLevel = mine;
        }
        return new AlchemyTableScreenHandler(syncId, playerInventory, this, this.data);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        // Only save inventory if we are the main part
        if (this.getBlockState().getValue(AlchemyTableBlock.CHEST_TYPE) == ChestType.LEFT) {
            ContainerHelper.saveAllItems(tag, inventory, registries);
            tag.putInt("alchemy_table.progress", progress);
            tag.putInt("alchemy_table.max_progress", maxProgress);
            tag.putInt("mod_template.batch_quality", batchQuality);
            tag.putInt("mod_template.stir_grade", stirGrade);
            tag.putIntArray("mod_template.brewer", brewer);
            tag.putString("mod_template.brewer_name", brewerName);
            tag.putInt("mod_template.hand_level", handLevel);
            tag.putInt("mod_template.essence_tier", essenceTier);
            if (activeRecipe != null) {
                tag.putString("alchemy_table.active_recipe", activeRecipe.id().toString());
            }
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // Only load inventory if we are the main part
        if (this.getBlockState().getValue(AlchemyTableBlock.CHEST_TYPE) == ChestType.LEFT) {
            ContainerHelper.loadAllItems(tag, inventory, registries);
            progress = tag.getInt("alchemy_table.progress");
            batchQuality = tag.contains("mod_template.batch_quality") ? tag.getInt("mod_template.batch_quality") : 1;
            stirGrade = tag.contains("mod_template.stir_grade") ? tag.getInt("mod_template.stir_grade") : -1;
            brewer = tag.getIntArray("mod_template.brewer");
            brewerName = tag.getString("mod_template.brewer_name");
            handLevel = tag.getInt("mod_template.hand_level");
            essenceTier = tag.contains("mod_template.essence_tier") ? tag.getInt("mod_template.essence_tier") : -1;
            if (tag.contains("alchemy_table.max_progress")) {
                maxProgress = tag.getInt("alchemy_table.max_progress");
            }
            if (tag.contains("alchemy_table.active_recipe")) {
                this.pendingRecipe = ResourceLocation.parse(tag.getString("alchemy_table.active_recipe"));
            }
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, AlchemyTableBlockEntity entity) {
        if (level == null || level.isClientSide) {
            return;
        }
        
        // Double check we are the main part, though the block ticker should handle this
        if (state.getValue(AlchemyTableBlock.CHEST_TYPE) != ChestType.LEFT) {
            return;
        }

        if (entity.pendingRecipe != null) {
            ResourceLocation id = entity.pendingRecipe;
            entity.pendingRecipe = null;
            if (entity.activeRecipe == null) {
                entity.activeRecipe = recipeById(level, id);
            }
        }
        if (entity.progress > 0) {
            if (entity.activeRecipe == null) {
                entity.resetProgress();
                setChanged(level, pos, state);
                return;
            }
            if (level instanceof ServerLevel serverLevel) {
                spawnBrewingEffects(serverLevel, pos);
                if (entity.stirGrade < 0 && level.getGameTime() % 8 == 0) {
                    serverLevel.sendParticles(ParticleTypes.WITCH, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 2, 0.2, 0.05, 0.2, 0.0);
                }
            }
            if (level.getGameTime() < entity.stirUntil
                || com.example.mod_template.craft.CraftGame.pending(entity.stirToken, level.getGameTime())) {
                setChanged(level, pos, state);
                return;
            }
            entity.progress++;
            if (entity.progress >= entity.maxProgress) {
                craftItem(entity, entity.activeRecipe);
                entity.resetProgress();
            }
        } else {
            Optional<RecipeHolder<PotionBrewingRecipe>> recipe = findRecipe(entity);
            if (recipe.isPresent() && canCraft(entity, recipe.get())) {
                entity.activeRecipe = recipe.get();
                consumeIngredients(entity, entity.activeRecipe);
                entity.progress = 1;
                entity.stirGrade = -1;
                entity.brewer = new int[0];
                if (level instanceof ServerLevel serverLevel) {
                    for (net.minecraft.server.level.ServerPlayer p : serverLevel.players()) {
                        if (p.distanceToSqr(pos.getCenter()) < 100 && com.example.mod_template.alchemy.Alchemy.practises(p)) {
                            p.displayClientMessage(Component.translatable("message.mod_template.table.boiling"), true);
                        }
                    }
                }
                
                int baseTime = entity.activeRecipe.value().cookingTime();
                if (entity.hasUpgrade(ItemRegistry.SPEED_UPGRADE)) {
                    entity.maxProgress = Math.max(1, Math.round(baseTime * PotionsLdConfig.get().speedTimeMultiplier));
                } else {
                    entity.maxProgress = baseTime;
                }
            }
        }
        setChanged(level, pos, state);
    }

    private void resetProgress() {
        this.progress = 0;
        this.activeRecipe = null;
    }

    /** Ambient bubbling particles and an occasional brew sound while a craft is in progress. */
    private static void spawnBrewingEffects(ServerLevel level, BlockPos pos) {
        long time = level.getGameTime();
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 0.9;
        double z = pos.getZ() + 0.5;

        if (time % 4 == 0) {
            level.sendParticles(ParticleTypes.BUBBLE_POP, x, y, z, 2, 0.18, 0.05, 0.18, 0.0);
            level.sendParticles(ParticleTypes.SPLASH, x, y, z, 1, 0.15, 0.0, 0.15, 0.0);
        }
        if (time % 40 == 0) {
            level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.4f, 1.0f);
        }
    }

    @SuppressWarnings("unchecked")
    @Nullable
    private static RecipeHolder<PotionBrewingRecipe> recipeById(Level level, ResourceLocation id) {
        var found = level.getRecipeManager().byKey(id);
        if (found.isPresent() && found.get().value() instanceof PotionBrewingRecipe) {
            return (RecipeHolder<PotionBrewingRecipe>) found.get();
        }
        return com.example.mod_template.alchemy.VanillaBrews.byId(level, id);
    }

    private static Optional<RecipeHolder<PotionBrewingRecipe>> findRecipe(AlchemyTableBlockEntity entity) {
        if (entity.level == null) return Optional.empty();
        RecipeHolder<PotionBrewingRecipe> best = null;
        int bestSize = -1;
        java.util.List<RecipeHolder<PotionBrewingRecipe>> all = new java.util.ArrayList<>(
            entity.level.getRecipeManager().getAllRecipesFor(PotionBrewingRecipeType.INSTANCE));
        all.addAll(com.example.mod_template.alchemy.VanillaBrews.all(entity.level));
        for (RecipeHolder<PotionBrewingRecipe> recipeHolder : all) {
            if (com.example.mod_template.alchemy.Alchemy.recipeLevel(recipeHolder.id()) > entity.handLevel) {
                continue;
            }
            if (matches(recipeHolder.value(), entity)) {
                int size = 0;
                for (CountedIngredient c : recipeHolder.value().ingredients()) {
                    size += c.count();
                }
                if (size > bestSize) {
                    best = recipeHolder;
                    bestSize = size;
                }
            }
        }
        return Optional.ofNullable(best);
    }
    
    private static boolean matches(PotionBrewingRecipe recipe, AlchemyTableBlockEntity entity) {
        NonNullList<ItemStack> availableItems = NonNullList.create();
        for (int i = INPUT_SLOT_1; i <= INPUT_SLOT_4; i++) {
            availableItems.add(entity.getItem(i).copy());
        }

        for (CountedIngredient countedIngredient : recipe.ingredients()) {
            int requiredCount = entity.getRequiredCount(countedIngredient);

            boolean satisfied = false;
            for (ItemStack stackInSlot : availableItems) {
                if (countedIngredient.ingredient().test(stackInSlot)) {
                    int available = stackInSlot.getCount();
                    int needed = Math.min(requiredCount, available);
                    stackInSlot.shrink(needed);
                    requiredCount -= needed;
                    if (requiredCount <= 0) {
                        satisfied = true;
                        break;
                    }
                }
            }
            if (!satisfied) {
                return false;
            }
        }
        return true;
    }

    private static boolean canCraft(AlchemyTableBlockEntity entity, RecipeHolder<PotionBrewingRecipe> recipe) {
        if (entity.level == null) return false;
        ItemStack resultItem = recipe.value().getResultItem(entity.level.registryAccess());
        if (resultItem.isEmpty()) return false;

        ItemStack outputStack = entity.getItem(OUTPUT_SLOT);
        if (outputStack.isEmpty()) return true;
        
        if (!ItemStack.isSameItemSameComponents(outputStack, resultItem)) return false;
        
        return outputStack.getCount() + resultItem.getCount() <= outputStack.getMaxStackSize();
    }

    private static void consumeIngredients(AlchemyTableBlockEntity entity, RecipeHolder<PotionBrewingRecipe> recipe) {
        java.util.List<ItemStack> used = new java.util.ArrayList<>();
        for (CountedIngredient countedIngredient : recipe.value().ingredients()) {
            int ingredientCost = entity.getRequiredCount(countedIngredient);

            for (int i = INPUT_SLOT_1; i <= INPUT_SLOT_4; i++) {
                ItemStack stackInSlot = entity.getItem(i);
                if (countedIngredient.ingredient().test(stackInSlot)) {
                    int toRemove = Math.min(ingredientCost, stackInSlot.getCount());
                    used.add(stackInSlot.copyWithCount(toRemove));
                    stackInSlot.shrink(toRemove);
                    ingredientCost -= toRemove;
                    if (ingredientCost <= 0) {
                        break;
                    }
                }
            }
        }
        entity.batchQuality = com.example.mod_template.alchemy.Alchemy.batchQuality(used);
        // an essence left in the slots (not one of the recipe's own ingredients) is added to the brew: one per batch
        entity.essenceTier = -1;
        for (int i = INPUT_SLOT_1; i <= INPUT_SLOT_4 && entity.essenceTier < 0; i++) {
            ItemStack stackInSlot = entity.getItem(i);
            int tier = com.example.mod_template.alchemy.Alchemy.essenceTier(stackInSlot);
            if (tier < 0) {
                continue;
            }
            boolean ingredient = false;
            for (CountedIngredient c : recipe.value().ingredients()) {
                ingredient |= c.ingredient().test(stackInSlot);
            }
            if (!ingredient) {
                stackInSlot.shrink(1);
                entity.essenceTier = tier;
            }
        }
    }

    private static void craftItem(AlchemyTableBlockEntity entity, RecipeHolder<PotionBrewingRecipe> recipe) {
        if (entity.level == null) return;
        ItemStack resultItem = recipe.value().getResultItem(entity.level.registryAccess()).copy();
        if (resultItem.getMaxStackSize() == 1 && resultItem.getItem() instanceof net.minecraft.world.item.PotionItem) {
            resultItem.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 16);
        }
        int outputAmount = resultItem.getCount();
        if (entity.hasUpgrade(ItemRegistry.FORTUNE_UPGRADE) && entity.level.random.nextFloat() < PotionsLdConfig.get().fortuneChance) {
            outputAmount += PotionsLdConfig.get().fortuneBonus;
        }
        var who = com.example.mod_template.alchemy.Alchemy.Brewer.unpack(entity.brewer);
        var grade = com.example.mod_template.alchemy.Alchemy.batchGrade(entity.batchQuality, entity.stirGrade, who, entity.level.random);
        if (entity.stirGrade >= 0 || grade != com.example.mod_template.alchemy.PotionGrade.PLAIN) {
            com.example.mod_template.alchemy.Alchemy.bake(resultItem, grade, who, entity.level.random);
            if (who.twice() > 0 && entity.level.random.nextInt(100) < 15 * who.twice()) {
                outputAmount++;
            }
        } else {
            // an unstirred plain batch: nothing baked in, but it carries its stars (★★) like every brew of the table
            com.example.mod_template.alchemy.PotionGrade.write(resultItem, grade);
        }
        if (entity.essenceTier >= 0) {
            com.example.mod_template.alchemy.Alchemy.applyEssence(resultItem, entity.essenceTier);
        }
        if (grade == com.example.mod_template.alchemy.PotionGrade.PERFECT) {
            com.example.mod_template.craft.MadeBy.sign(resultItem, entity.brewerName);
        }
        entity.brewerName = "";
        entity.essenceTier = -1;
        entity.stirGrade = -1;
        entity.brewer = new int[0];

        ItemStack outputStack = entity.getItem(OUTPUT_SLOT);
        if (outputStack.isEmpty()) {
            int placed = Math.min(outputAmount, resultItem.getMaxStackSize());
            entity.setItem(OUTPUT_SLOT, resultItem.copyWithCount(placed));
            outputAmount -= placed;
        } else if (ItemStack.isSameItemSameComponents(outputStack, resultItem)) {
            int room = outputStack.getMaxStackSize() - outputStack.getCount();
            int placed = Math.min(outputAmount, room);
            outputStack.grow(placed);
            outputAmount -= placed;
        }
        if (outputAmount > 0) {
            // What does not fit (a different grade than what waits in the slot) is set on the table for the brewer.
            BlockPos at = entity.worldPosition;
            net.minecraft.world.Containers.dropItemStack(entity.level, at.getX() + 0.5, at.getY() + 1.1, at.getZ() + 0.5,
                resultItem.copyWithCount(outputAmount));
        }
    }

    // ---------------------------------------------------------------- the alchemist's stir

    /** 0 nothing to stir, 1 a batch awaits its stir, 2+grade stirred. */
    private int stirState() {
        if (progress <= 0 || activeRecipe == null) return 0;
        return stirGrade < 0 ? 1 : 2 + stirGrade;
    }

    /** A click by an alchemist while a batch brews and is not yet stirred: the stir begins. */
    public boolean tryStir(net.minecraft.server.level.ServerPlayer player) {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) return main.tryStir(player);
        if (progress <= 0 || activeRecipe == null || stirGrade >= 0 || level == null
            || !com.example.mod_template.alchemy.Alchemy.practises(player)) {
            return false;
        }
        if (level.getGameTime() < stirUntil
            || com.example.mod_template.craft.CraftGame.pending(stirToken, level.getGameTime())) {
            player.displayClientMessage(Component.translatable("message.mod_template.alchemy.busy"), true);
            return true;
        }
        int need = com.example.mod_template.alchemy.Alchemy.recipeLevel(activeRecipe.id());
        int mine = com.example.mod_template.alchemy.Alchemy.level(player);
        if (mine < need) {
            com.example.mod_template.profession.Refuse.level(player, "message.mod_template.table.too_hard", com.example.mod_template.profession.Profession.ALCHEMIST, need);
            return true;
        }
        handLevel = Math.max(handLevel, mine);
        ItemStack result = activeRecipe.value().getResultItem(level.registryAccess());
        var pc = result.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        int color = pc != null ? pc.getColor() : 0xD8343A;
        stirToken = com.example.mod_template.craft.CraftGame.start(player, worldPosition,
            com.example.mod_template.craft.CraftGame.STIR, 6, com.example.mod_template.craft.CraftGame.ease(mine), color, this);
        stirUntil = level.getGameTime() + 20 * 30;
        return true;
    }

    @Override
    public boolean waiting(int token) {
        return token == stirToken && progress > 0 && activeRecipe != null && stirGrade < 0;
    }

    @Override
    public void cancelled(net.minecraft.server.level.ServerPlayer player, int token) {
        if (token == stirToken) {
            stirUntil = 0;
            stirToken = 0;
            setChanged();
        }
    }

    @Override
    public void played(net.minecraft.server.level.ServerPlayer player, int grade) {
        stirGrade = grade;
        stirUntil = 0;
        stirToken = 0;
        brewer = com.example.mod_template.alchemy.Alchemy.Brewer.of(player).pack();
        brewerName = com.example.mod_template.craft.Maker.signature(player, com.example.mod_template.profession.Profession.ALCHEMIST);
        String id = activeRecipe.id().toString();
        var journal = com.example.mod_template.alchemy.AlchemistData.of(player);
        boolean known = journal.knows(id);
        int journalRank = com.example.mod_template.alchemy.Alchemy.rank(player, "alchemy_journal");
        if (grade >= 2) {
            journal.record(id);
        }
        if (known && journalRank > 0) {
            progress += Math.round((maxProgress - progress) * 0.15f * journalRank);
        }
        com.example.mod_template.profession.ProfessionXp.award(player, com.example.mod_template.profession.Profession.ALCHEMIST,
            com.example.mod_template.alchemy.Alchemy.brewXp(com.example.mod_template.alchemy.Alchemy.recipeLevel(activeRecipe.id()), grade));
        level.playSound(null, worldPosition, grade >= 2 ? SoundEvents.BREWING_STAND_BREW : SoundEvents.GENERIC_SPLASH,
            SoundSource.BLOCKS, 0.8f, grade >= 2 ? 1.3f : 0.9f);
        player.displayClientMessage(Component.translatable("message.mod_template.table.stirred." + grade), true);
        setChanged();
    }
}
