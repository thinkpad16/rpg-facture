package net.ledok.potions_ld.blocks.entity;

import net.ledok.potions_ld.blocks.AlchemyTableBlock;
import net.ledok.potions_ld.config.PotionsLdConfig;
import net.ledok.potions_ld.items.StationUpgradeItem;
import net.ledok.potions_ld.registry.ItemRegistry;
import net.ledok.potions_ld.recipe.CountedIngredient;
import net.ledok.potions_ld.recipe.PotionBrewingRecipe;
import net.ledok.potions_ld.recipe.PotionBrewingRecipeType;
import net.ledok.potions_ld.util.ImplementedInventory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.example.mod_template.alchemy.Alchemy;
import com.example.mod_template.alchemy.AlchemistData;
import com.example.mod_template.alchemy.PotionGrade;
import com.example.mod_template.alchemy.ProfessionEffects;
import com.example.mod_template.alchemy.RecipeSheet;
import com.example.mod_template.alchemy.brew.BrewBase;
import com.example.mod_template.alchemy.brew.BrewEffects;
import com.example.mod_template.alchemy.brew.BrewNet;
import com.example.mod_template.alchemy.brew.BrewParts;
import com.example.mod_template.alchemy.brew.BrewSeals;
import com.example.mod_template.alchemy.brew.BrewSteps;
import com.example.mod_template.alchemy.brew.BrewStores;
import com.example.mod_template.alchemy.brew.HandBrew;
import com.example.mod_template.alchemy.brew.HandWord;
import com.example.mod_template.alchemy.formula.Atlas;
import com.example.mod_template.alchemy.formula.Formula;
import com.example.mod_template.alchemy.formula.Secrets;
import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.craft.Maker;
import com.example.mod_template.craft.MasterAtWork;
import com.example.mod_template.craft.WorkPose;
import com.example.mod_template.profession.Deed;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.profession.Refuse;
import com.example.mod_template.registry.ModSounds;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

public class AlchemyTableBlockEntity extends BlockEntity implements ImplementedInventory, WorldlyContainer {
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

    private int progress = 0;
    private int maxProgress = 100;
    private RecipeHolder<PotionBrewingRecipe> activeRecipe = null;
    /** The batch's recipe as saved, found again on the first tick (the world is not there yet while loading). */
    private ResourceLocation pendingRecipe = null;
    /** The alchemist's layer: the batch's quality from its gathered ingredients, the grade of the hands that brewed it
     * (-1: the table brewed it by itself), the brewer's perks, the alchemist level of the last hand. */
    private int batchQuality = 1;
    private int stirGrade = -1;
    private int[] brewer = new int[0];
    private String brewerName = "";
    private int handLevel = 0;
    /** The batch in somebody's hands right now, null while the table brews by itself or stands idle. */
    @Nullable
    private HandBrew hand;
    /** The hand brew as saved or sent, waiting for the recipe to be known. */
    @Nullable
    private CompoundTag pendingHand;
    /** The table had already taken the ingredients when the hands took over. */
    private boolean allIn;
    private float ease;
    @Nullable
    private UUID brewerId;
    /** What is laid out by hand waits for the hand; what comes by the menu or a hopper brews at once. */
    private boolean byHand;
    /** What the things laid out would make, for whoever looks at the table. */
    @Nullable
    private ResourceLocation offered;
    private int laidOut = -1;
    /** A batch is just done: the next one is begun at once. */
    private boolean goOn;
    /** On the client: when a batch last came off the table, and how many ticks a self-brewing pot has been seen. */
    private int finishedAt = -1000;
    private int seenTicks;
    @Nullable
    private BrewEffects effects;
    /** The tier (0..3) of the essence added to this batch, -1 none. */
    private int essenceTier = -1;

    public AlchemyTableBlockEntity(BlockPos pos, BlockState state) {
        super(BlockEntityTypeRegistry.ALCHEMY_TABLE, pos, state);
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

        if (direction != Direction.DOWN && index >= INPUT_SLOT_1 && index <= INPUT_SLOT_4) {
            byHand = false; // fed by a hopper: the table brews by itself
            return true;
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

    /** The number (0..2) of an upgrade's medallion on the front edge: speed, efficiency, fortune; -1 for anything else. */
    private static int medal(ItemStack stack) {
        return stack.is(ItemRegistry.SPEED_UPGRADE) ? 0 : stack.is(ItemRegistry.EFFICIENCY_UPGRADE) ? 1 : stack.is(ItemRegistry.FORTUNE_UPGRADE) ? 2 : -1;
    }

    /** Whoever leaves the brewing to the table: from now on it brews all that is laid out by itself. */
    public void leaveToTable(Player player) {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) {
            main.leaveToTable(player);
            return;
        }
        workedBy(player);
        this.byHand = false;
    }

    /** A lower alchemist at the table does not stop the batches a higher one has laid out. */
    private void workedBy(Player player) {
        int mine = Alchemy.level(player);
        if (mine >= handLevel || inputsEmpty()) {
            handLevel = mine;
        }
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
            tag.putBoolean("mod_template.by_hand", byHand);
            tag.putInt("mod_template.seal", seal);
            tag.putInt("mod_template.adorned", adorned);
            tag.putInt("mod_template.stones", stones);
            tag.putInt("mod_template.jug", jug == null ? 0 : jug.pack());
            tag.putInt("mod_template.jug_left", jugLeft);
            tag.putInt("mod_template.base", base == null ? 0 : base.pack());
            if (last != null) {
                tag.putString("mod_template.last", last.toString());
            }
            if (activeRecipe != null) {
                tag.putString("alchemy_table.active_recipe", activeRecipe.id().toString());
            } else if (pendingRecipe != null) {
                tag.putString("alchemy_table.active_recipe", pendingRecipe.toString());
            }
            if (hand != null) {
                CompoundTag h = hand.save();
                h.putBoolean("all_in", allIn);
                h.putFloat("ease", ease);
                if (brewerId != null) {
                    h.putUUID("brewer", brewerId);
                }
                tag.put("mod_template.hand", h);
            } else if (pendingHand != null) {
                tag.put("mod_template.hand", pendingHand);
            }
        }
    }

    // -------------------------------------------------------------------------- what everyone near the table sees

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        tag.putBoolean("mod_template.look", true);
        tag.putBoolean("mod_template.stamped", stamped);
        if (offered != null) {
            tag.putString("mod_template.offered", offered.toString());
        }
        tag.putInt("mod_template.finished", level == null ? 1000 : (int) Math.min(1000, level.getGameTime() - finishedGame));
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private long finishedGame = -1000;
    private int seal;
    private boolean stamped;
    private int adorned;
    /** The ethers known through and through by a master of this table, a bit for each ({@link Atlas#stones}). */
    private int stones;
    /** The base in the jug and how many brews it is enough for; the base this batch is boiled in. */
    @Nullable
    private BrewBase.Poured jug;
    private int jugLeft;
    @Nullable
    private BrewBase.Poured base;
    /** The brewer of this batch caught its golden bubble. */
    private boolean golden;
    /** What was brewed here last, to be laid out again by one click. */
    @Nullable
    private ResourceLocation last;

    private void show() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** The things on the table and what brews on it, as a number that changes with them. */
    private int look() {
        int h = progress > 0 ? 7 : 3;
        for (int i = INPUT_SLOT_1; i <= OUTPUT_SLOT; i++) {
            ItemStack s = inventory.get(i);
            h = h * 31 + (s.isEmpty() ? 0 : ItemStack.hashItemAndComponents(s) * 31 + s.getCount());
        }
        return ((h * 31 + (byHand ? 1 : 0)) * 31 + jugLeft) * 31 + (jug == null ? 0 : jug.pack());
    }

    @Override
    @SuppressWarnings("unchecked")
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // Only load inventory if we are the main part
        if (this.getBlockState().getValue(AlchemyTableBlock.CHEST_TYPE) == ChestType.LEFT) {
            inventory.clear();
            ContainerHelper.loadAllItems(tag, inventory, registries);
            progress = tag.getInt("alchemy_table.progress");
            batchQuality = tag.contains("mod_template.batch_quality") ? tag.getInt("mod_template.batch_quality") : 1;
            stirGrade = tag.contains("mod_template.stir_grade") ? tag.getInt("mod_template.stir_grade") : -1;
            brewer = tag.getIntArray("mod_template.brewer");
            brewerName = tag.getString("mod_template.brewer_name");
            handLevel = tag.getInt("mod_template.hand_level");
            essenceTier = tag.contains("mod_template.essence_tier") ? tag.getInt("mod_template.essence_tier") : -1;
            byHand = tag.getBoolean("mod_template.by_hand");
            seal = tag.getInt("mod_template.seal");
            adorned = tag.getInt("mod_template.adorned");
            stones = tag.getInt("mod_template.stones");
            jug = BrewBase.Poured.unpack(tag.getInt("mod_template.jug"));
            jugLeft = jug == null ? 0 : Math.max(0, tag.getInt("mod_template.jug_left"));
            base = BrewBase.Poured.unpack(tag.getInt("mod_template.base"));
            last = tag.contains("mod_template.last") ? ResourceLocation.tryParse(tag.getString("mod_template.last")) : null;
            stamped = tag.getBoolean("mod_template.stamped");
            pendingHand = tag.contains("mod_template.hand") ? tag.getCompound("mod_template.hand") : null;
            if (tag.contains("mod_template.look")) { // sent, not saved: what is gone is gone
                activeRecipe = null;
                pendingRecipe = null;
                hand = pendingHand == null ? null : hand;
                offered = tag.contains("mod_template.offered") ? ResourceLocation.parse(tag.getString("mod_template.offered")) : null;
                finishedAt = seenTicks - tag.getInt("mod_template.finished");
            }
            if (tag.contains("alchemy_table.max_progress")) {
                maxProgress = tag.getInt("alchemy_table.max_progress");
            }
            if (tag.contains("alchemy_table.active_recipe")) {
                this.pendingRecipe = ResourceLocation.parse(tag.getString("alchemy_table.active_recipe"));
            }
            if (level != null && level.isClientSide) {
                recall(); // at once, or the pot would blink empty for a frame
            }
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, AlchemyTableBlockEntity entity) {
        if (level == null || state.getValue(AlchemyTableBlock.CHEST_TYPE) != ChestType.LEFT) {
            return;
        }
        entity.recall();
        if (level.isClientSide) {
            entity.watch();
            return;
        }
        if (entity.hand != null) {
            entity.handTick((ServerLevel) level);
        } else if (entity.progress > 0) {
            if (entity.activeRecipe == null) {
                entity.resetProgress();
            } else {
                if (level.getGameTime() % 40 == 0) {
                    level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.4f, 1.0f);
                }
                if (++entity.progress >= entity.maxProgress) {
                    craftItem(entity, entity.activeRecipe);
                    entity.resetProgress();
                    entity.goOn = true;
                }
            }
        } else if (!entity.byHand && (entity.goOn || entity.laidOut != entity.look() || level.getGameTime() % 20 == 0)) {
            entity.goOn = false;
            Optional<RecipeHolder<PotionBrewingRecipe>> recipe = findRecipe(entity);
            if (recipe.isPresent() && canCraft(entity, recipe.get())) {
                entity.takeIn(recipe.get());
                entity.progress = 1;
                entity.maxProgress = entity.brewTime(entity.activeRecipe);
                for (ServerPlayer p : ((ServerLevel) level).players()) {
                    if (p.distanceToSqr(pos.getCenter()) < 100 && Alchemy.practises(p)) {
                        p.displayClientMessage(Component.translatable("message.mod_template.table.boiling"), true);
                    }
                }
            }
        }
        setChanged(level, pos, state);
        int look = entity.look();
        if (look != entity.laidOut) {
            entity.laidOut = look;
            entity.offered = entity.hand == null && entity.progress <= 0 ? findRecipe(entity).map(RecipeHolder::id).orElse(null) : null;
            entity.show();
        }
    }

    /** The recipe and the hands of a batch that was saved or sent, once the world and its recipes are there. */
    private void recall() {
        if (pendingRecipe != null) {
            ResourceLocation id = pendingRecipe;
            pendingRecipe = null;
            if (activeRecipe == null) {
                activeRecipe = recipeById(level, id);
            }
        }
        if (pendingHand != null) {
            CompoundTag tag = pendingHand;
            pendingHand = null;
            hand = null;
            if (activeRecipe != null) {
                allIn = tag.getBoolean("all_in");
                ease = tag.getFloat("ease");
                brewerId = tag.hasUUID("brewer") ? tag.getUUID("brewer") : null;
                HandBrew h = new HandBrew(BrewSteps.plan(level, activeRecipe, maxProgress, allIn), ease, allIn);
                if (h.load(tag)) {
                    hand = h;
                }
            }
        }
    }

    /** The recipe's ingredients leave the slots and are this table's batch from now on. */
    private void takeIn(RecipeHolder<PotionBrewingRecipe> recipe) {
        activeRecipe = recipe;
        consumeIngredients(this, recipe);
        stirGrade = -1;
        brewer = new int[0];
        seal = 0;
        stamped = false;
        golden = false;
        last = recipe.id();
        base = null;
        if (jug != null && jugLeft > 0 && jug.base().suits(recipe.value().output())) { // boiled in what stands in the jug
            base = jug;
            if (--jugLeft == 0) {
                jug = null;
            }
        }
    }

    /** How many of this ingredient the table takes, its upgrades counted. */
    public int needs(CountedIngredient c) {
        return getRequiredCount(c);
    }

    /** How long the table brews this recipe by itself. */
    private int brewTime(RecipeHolder<PotionBrewingRecipe> recipe) {
        int base = recipe.value().cookingTime();
        return hasUpgrade(ItemRegistry.SPEED_UPGRADE) ? Math.max(1, Math.round(base * PotionsLdConfig.get().speedTimeMultiplier)) : base;
    }

    /** The client's own tick: the brew runs on between two words from the server. */
    private void watch() {
        seenTicks++;
        if (hand != null) {
            hand.tick();
        } else if (progress > 0 && progress < maxProgress) {
            progress++;
        }
        if (effects == null) {
            effects = new BrewEffects(this);
        }
        effects.tick();
    }

    private void resetProgress() {
        this.progress = 0;
        this.activeRecipe = null;
        this.hand = null;
        this.brewerId = null;
        this.finishedGame = level == null ? -1000 : level.getGameTime();
    }

    @SuppressWarnings("unchecked")
    @Nullable
    private static RecipeHolder<PotionBrewingRecipe> recipeById(Level level, ResourceLocation id) {
        var found = level.getRecipeManager().byKey(id);
        if (found.isPresent() && found.get().value() instanceof PotionBrewingRecipe) {
            return (RecipeHolder<PotionBrewingRecipe>) found.get();
        }
        com.example.mod_template.alchemy.formula.Formula formula = com.example.mod_template.alchemy.formula.Formula.of(id);
        if (formula != null) {
            return formula.recipe();
        }
        return com.example.mod_template.alchemy.VanillaBrews.byId(level, id);
    }

    private static Optional<RecipeHolder<PotionBrewingRecipe>> findRecipe(AlchemyTableBlockEntity entity) {
        if (entity.level == null || entity.inputsEmpty()) return Optional.empty();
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
        // an elixir is nobody's recipe: whatever is laid out by its rule brews
        com.example.mod_template.alchemy.formula.Formula formula = com.example.mod_template.alchemy.formula.Formula.read(
            entity.inventory.subList(INPUT_SLOT_1, INPUT_SLOT_4 + 1));
        if (formula != null && formula.level() <= entity.handLevel && matches(formula.recipe().value(), entity)) {
            best = formula.recipe();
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

    /** What the recipe makes here: an elixir that hits upon a secret formula of this world is that one. */
    private static ItemStack made(AlchemyTableBlockEntity entity, RecipeHolder<PotionBrewingRecipe> recipe) {
        ItemStack made = recipe.value().getResultItem(entity.level.registryAccess());
        return entity.level.getServer() == null ? made
            : com.example.mod_template.alchemy.formula.Secrets.reveal(entity.level.getServer(), recipe.id(), made);
    }

    /** Whether the bottles of this recipe, as the table would make them by itself now, find a place beside the ones that stand there. */
    private static boolean canCraft(AlchemyTableBlockEntity entity, RecipeHolder<PotionBrewingRecipe> recipe) {
        if (entity.level == null) return false;
        ItemStack made = made(entity, recipe);
        if (made.isEmpty()) return false;

        ItemStack there = entity.getItem(OUTPUT_SLOT);
        if (there.isEmpty()) return true;
        if (!there.is(made.getItem()) || there.getCount() + made.getCount() > there.getMaxStackSize()) return false;

        Taken taken = entity.taken(recipe);
        BrewBase.Poured in = entity.jug != null && entity.jug.base().suits(recipe.value().output()) ? entity.jug : null;
        ItemStack bottles = dressed(made, Alchemy.batchGrade(Alchemy.batchQuality(taken.used), -1, Alchemy.Brewer.NONE, entity.level.random),
            false, Alchemy.Brewer.NONE, taken.essence, in, entity.level.random);
        return ItemStack.isSameItemSameComponents(there, bottles);
    }

    /** What one brew takes: how many from each place, all of it for its quality, and the tier of an essence laid beside it (-1 none). */
    private record Taken(int[] counts, java.util.List<ItemStack> used, int essence) {
    }

    private Taken taken(RecipeHolder<PotionBrewingRecipe> recipe) {
        int[] counts = new int[4];
        java.util.List<ItemStack> used = new java.util.ArrayList<>();
        for (CountedIngredient c : recipe.value().ingredients()) {
            int left = getRequiredCount(c);
            for (int i = INPUT_SLOT_1; i <= INPUT_SLOT_4 && left > 0; i++) {
                ItemStack in = getItem(i);
                int n = c.ingredient().test(in) ? Math.min(left, in.getCount() - counts[i]) : 0;
                if (n > 0) {
                    used.add(in.copyWithCount(n));
                    counts[i] += n;
                    left -= n;
                }
            }
        }
        // an essence left on the table (not one of the recipe's own ingredients) is added to the brew: one per batch
        int essence = -1;
        for (int i = INPUT_SLOT_1; i <= INPUT_SLOT_4 && essence < 0; i++) {
            ItemStack in = getItem(i);
            int tier = Alchemy.essenceTier(in);
            if (tier >= 0 && recipe.value().ingredients().stream().noneMatch(c -> c.ingredient().test(in))) {
                counts[i]++;
                essence = tier;
            }
        }
        return new Taken(counts, used, essence);
    }

    private static void consumeIngredients(AlchemyTableBlockEntity entity, RecipeHolder<PotionBrewingRecipe> recipe) {
        Taken taken = entity.taken(recipe);
        for (int i = INPUT_SLOT_1; i <= INPUT_SLOT_4; i++) {
            entity.getItem(i).shrink(taken.counts[i]);
        }
        entity.batchQuality = Alchemy.batchQuality(taken.used);
        entity.essenceTier = taken.essence;
    }

    /** The recipe's drink as this brew makes it: its grade, the brewer's perks, the essence and the base in it. */
    private static ItemStack dressed(ItemStack made, PotionGrade grade, boolean stirred, Alchemy.Brewer who, int essence,
                                     @Nullable BrewBase.Poured base, net.minecraft.util.RandomSource random) {
        ItemStack out = made.copy();
        if (out.getMaxStackSize() == 1 && out.getItem() instanceof net.minecraft.world.item.PotionItem) {
            out.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 16);
        }
        if (BrewBase.of(out) == null && (stirred || grade != PotionGrade.PLAIN)) {
            Alchemy.bake(out, grade, who, random);
        } else {
            // an unstirred plain batch: nothing baked in, but it carries its stars (★★) like every brew of the table
            PotionGrade.write(out, grade);
        }
        if (essence >= 0 && BrewBase.of(out) == null) {
            Alchemy.applyEssence(out, essence);
        }
        if (base != null) {
            BrewBase.write(out, base);
        }
        return out;
    }

    private static void craftItem(AlchemyTableBlockEntity entity, RecipeHolder<PotionBrewingRecipe> recipe) {
        if (entity.level == null) return;
        ItemStack made = made(entity, recipe);
        int outputAmount = made.getCount();
        if (entity.hasUpgrade(ItemRegistry.FORTUNE_UPGRADE) && entity.level.random.nextFloat() < PotionsLdConfig.get().fortuneChance) {
            outputAmount += PotionsLdConfig.get().fortuneBonus;
        }
        var who = Alchemy.Brewer.unpack(entity.brewer);
        var grade = Alchemy.batchGrade(entity.batchQuality, entity.stirGrade, who, entity.level.random);
        ItemStack resultItem = dressed(made, grade, entity.stirGrade >= 0, who, entity.essenceTier, entity.base, entity.level.random);
        if (who.twice() > 0 && entity.level.random.nextInt(100) < 15 * who.twice()) {
            outputAmount++;
        }
        if (entity.golden) { // the bubble was one bottle more
            outputAmount++;
        }
        if (grade == PotionGrade.PERFECT) {
            com.example.mod_template.craft.MadeBy.sign(resultItem, entity.brewerName);
        }
        entity.brewerName = "";
        entity.essenceTier = -1;
        entity.stirGrade = -1;
        entity.brewer = new int[0];
        entity.base = null;
        entity.golden = false;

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

    private boolean inputsEmpty() {
        for (int i = INPUT_SLOT_1; i <= INPUT_SLOT_4; i++) {
            if (!inventory.get(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    // -------------------------------------------------------------------------------- the alchemist's own hands

    /**
     * A click on one of the things of the table ({@link BrewParts}); an empty hand is an empty stack. {@code at}: where, in
     * the model's pixels; {@code right}: on the pot's right side. Sneaking takes things back and leaves the pot to the table.
     * Whoever is no alchemist can lay things out, let the table brew them and help at the bellows.
     */
    public void touch(ServerPlayer player, BrewParts part, Vec3 at, ItemStack held, boolean right, boolean sneaking) {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) {
            main.touch(player, part, at, held, right, sneaking);
            return;
        }
        if (level == null || player.connection == null) {
            return;
        }
        boolean alchemist = Alchemy.practises(player);
        if (medal(held) >= 0) {
            fit(player, held);
            return;
        }
        if (BrewBase.of(held) != null) {
            fill(player, held);
            return;
        }
        if (hand == null && part != BrewParts.GLASS && part != BrewParts.BELLOWS && follow(player, held, sneaking)) {
            return;
        }
        int lag = Math.min(6, Math.max(0, player.connection.latency()) / 50);
        switch (part) {
            case POT -> {
                if (hand == null && (sneaking || !alchemist)) {
                    if (held.isEmpty() || progress > 0 || findRecipe(this).isPresent() || !layOut(player, held)) {
                        brewAlone(player);
                    }
                } else {
                    pot(player, held, right, lag);
                }
            }
            case GLASS -> {
                if (hand == null) {
                    sound(ModSounds.get("brew.sand"), 0.6f, 1f);
                } else if (mine(player) && hand.glass(lag)) {
                    sound(ModSounds.get("brew.sand"), 0.9f, 0.9f);
                    MasterAtWork.show(player, WorkPose.TURN_GLASS, 24);
                }
                show();
            }
            case BELLOWS -> {
                if (hand == null || hand.pump(!player.getUUID().equals(brewerId))) {
                    sound(ModSounds.FORGE_BELLOWS, 0.7f, 1.25f);
                    MasterAtWork.show(player, WorkPose.BELLOWS, 24);
                    show();
                }
            }
            case JUG -> jug(player, held);
            case BOOK -> {
                if (!alchemist) {
                    Refuse.profession(player, "message.mod_template.table.book_closed");
                    return;
                }
                if (held.is(net.minecraft.world.item.Items.PAPER)) {
                    write(player, held);
                    return;
                }
                BrewNet.openBook(player, worldPosition, hasUpgrade(ItemRegistry.SPEED_UPGRADE) ? (float) PotionsLdConfig.get().speedTimeMultiplier : 1f,
                    BrewStores.of(player, worldPosition, getBlockState(), BrewSteps.wanted(level, Alchemy.level(player))).stored());
            }
            case UPGRADES -> {
                if (!sneaking || !held.isEmpty() || !unfit(player, BrewParts.medalAt(at.x))) {
                    laid(player, held);
                }
            }
            default -> { // the front edge, the bowls, the bare table
                if (hand != null) {
                    return; // a click beside the pot is no harm
                }
                if (held.isEmpty() && part != BrewParts.TABLE) {
                    takeBack(player, sneaking);
                } else {
                    laid(player, held);
                }
            }
        }
    }

    /** A thing held over the table: laid out when some brew needs it, else the player is told that none does. */
    private void laid(ServerPlayer player, ItemStack held) {
        if (hand == null && !held.isEmpty() && !layOut(player, held)) {
            player.displayClientMessage(Component.translatable("message.mod_template.table.no_use", held.getHoverName()), true);
        }
    }

    /** An upgrade is put on the table's edge. */
    private void fit(ServerPlayer player, ItemStack held) {
        if (hasUpgrade(held.getItem())) {
            player.displayClientMessage(Component.translatable("message.mod_template.table.upgrade_there", held.getHoverName()), true);
            return;
        }
        for (int i = UPGRADE_SLOT_1; i <= UPGRADE_SLOT_3; i++) {
            if (inventory.get(i).isEmpty()) {
                player.displayClientMessage(Component.translatable("message.mod_template.table.upgrade_on", held.getHoverName()), true);
                inventory.set(i, held.copyWithCount(1));
                held.consume(1, player);
                level.playSound(null, worldPosition, SoundEvents.ARMOR_EQUIP_CHAIN.value(), SoundSource.BLOCKS, 0.9f, 1.1f);
                setChanged();
                show();
                return;
            }
        }
    }

    /** And taken off it. */
    private boolean unfit(ServerPlayer player, int medal) {
        for (int i = UPGRADE_SLOT_1; i <= UPGRADE_SLOT_3; i++) {
            if (medal(inventory.get(i)) == medal) {
                player.getInventory().placeItemBackInInventory(inventory.get(i).copy());
                inventory.set(i, ItemStack.EMPTY);
                level.playSound(null, worldPosition, SoundEvents.ARMOR_EQUIP_CHAIN.value(), SoundSource.BLOCKS, 0.8f, 0.8f);
                setChanged();
                show();
                return true;
            }
        }
        return false;
    }

    /** Pours a bottle of a base into the jug; two different ones are never mixed, and of two qualities the lower stays. */
    private void fill(ServerPlayer player, ItemStack held) {
        BrewBase.Poured in = BrewBase.of(held).poured(held);
        if (jug != null && jug.base() != in.base()) {
            player.displayClientMessage(Component.translatable("message.mod_template.table.jug_other", jug.base().item().getDescription()), true);
            return;
        }
        if (jugLeft >= BrewBase.room(adorned)) {
            player.displayClientMessage(Component.translatable("message.mod_template.table.jug_full", jugLeft), true);
            return;
        }
        jug = jug == null || jug.grade() > in.grade() ? in : jug;
        jugLeft++;
        player.displayClientMessage(Component.translatable("message.mod_template.table.jug_poured", held.getItem().getDescription(),
            jugLeft, BrewBase.room(adorned)), true);
        held.consume(1, player);
        if (!player.getAbilities().instabuild) {
            player.getInventory().placeItemBackInInventory(new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE));
        }
        sound(SoundEvents.BOTTLE_EMPTY, 0.8f, 0.9f);
        setChanged();
        show();
    }

    /** A click on the jug itself: an empty bottle takes a base out again, a hand asks what is in it. */
    private void jug(ServerPlayer player, ItemStack held) {
        if (jug == null) {
            if (held.isEmpty() || hand != null || !layOut(player, held)) {
                player.displayClientMessage(Component.translatable("message.mod_template.table.jug_water"), true);
            }
            return;
        }
        if (!held.is(net.minecraft.world.item.Items.GLASS_BOTTLE)) {
            player.displayClientMessage(Component.translatable("message.mod_template.table.jug_holds", jug.base().item().getDescription(),
                jugLeft, BrewBase.room(adorned)), true);
            return;
        }
        ItemStack bottle = new ItemStack(jug.base().item());
        PotionGrade.write(bottle, PotionGrade.of(jug.grade()));
        if (--jugLeft == 0) {
            jug = null;
        }
        held.consume(1, player);
        player.getInventory().placeItemBackInInventory(bottle);
        sound(SoundEvents.BOTTLE_FILL, 0.8f, 1f);
        setChanged();
        show();
    }

    /** The pot is left to the table: it brews what is laid out, one batch after another, ★★ at most. */
    private void brewAlone(ServerPlayer player) {
        if (hand != null) {
            return;
        }
        if (progress > 0) {
            player.displayClientMessage(Component.translatable("message.mod_template.table.boiling"), true);
            return;
        }
        workedBy(player);
        collect(player);
        RecipeHolder<PotionBrewingRecipe> recipe = findRecipe(this).orElse(null);
        if (recipe == null) {
            player.displayClientMessage(Component.translatable(inputsEmpty() ? Alchemy.practises(player) ? "message.mod_template.table.empty"
                : "message.mod_template.table.lay_out" : "message.mod_template.table.incomplete"), true);
            return;
        }
        byHand = false;
        MasterAtWork.show(player, WorkPose.POUR, 30);
        sound(ModSounds.get("brew.pour"), 0.9f, 0.9f);
        setChanged();
    }

    private void pot(ServerPlayer player, ItemStack held, boolean right, int lag) {
        if (hand == null) {
            // when all is laid out the click begins the brew, whatever is left in the hand
            if (held.isEmpty() || progress > 0 || findRecipe(this).isPresent() || !layOut(player, held)) {
                tryStir(player);
            }
            return;
        }
        if (!mine(player)) {
            return;
        }
        HandBrew.Phase was = hand.phase();
        int throwsBefore = hand.thrown();
        int stroke = hand.strokeAt();
        WorkPose pose = was == HandBrew.Phase.POUR || was == HandBrew.Phase.LIFT ? WorkPose.POUR : WorkPose.STIR;
        if (hand.pot(right, lag)) {
            if (hand.word() == HandWord.GOLDEN && hand.wordAt() == hand.time()) {
                sound(ModSounds.get("brew.perfect"), 0.6f, 1.5f);
                Deed.GOLDEN.done(player);
                pose = WorkPose.SPRINKLE;
            } else if (hand.thrown() > throwsBefore) {
                sound(ModSounds.get("craft.splash"), 0.8f, 1.05f);
                pose = WorkPose.SPRINKLE;
            } else if (hand.strokeAt() != stroke) {
                sound(ModSounds.get("craft.stir"), 0.8f, hand.strokeGood() ? 1.1f : 0.8f);
            } else if (was == HandBrew.Phase.LIFT) {
                sound(ModSounds.get("brew.lift"), 0.8f, 1f);
            } else if (was == HandBrew.Phase.POUR) {
                sound(ModSounds.get("brew.pour"), 0.7f, 1f + 0.08f * hand.bottle());
            }
            MasterAtWork.show(player, pose, 50);
        }
        show();
    }

    /** The pouring hand let go of the button. */
    public void release(ServerPlayer player) {
        if (hand != null && player.getUUID().equals(brewerId)
            && hand.release(Math.min(6, Math.max(0, player.connection.latency()) / 50))) {
            if (hand.word() == HandWord.CORKED && hand.wordAt() == hand.time()) {
                sound(ModSounds.get("brew.cork"), 0.8f, 1f + 0.08f * hand.bottle());
            }
            show();
        }
    }

    private boolean mine(ServerPlayer player) {
        if (player.getUUID().equals(brewerId)) {
            return true;
        }
        player.displayClientMessage(Component.translatable("message.mod_template.table.busy", Maker.name(brewerName)), true);
        return false;
    }

    /**
     * An alchemist's click on the pot: brews by hand what is laid out, or takes over what the table has begun to brew by
     * itself; at an empty table it lays out what was brewed here last. False when there is nothing to brew.
     */
    public boolean tryStir(ServerPlayer player) {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) return main.tryStir(player);
        if (hand != null || level == null || !Alchemy.practises(player)) {
            return false;
        }
        boolean running = progress > 0 && activeRecipe != null;
        int mine = Alchemy.level(player);
        workedBy(player);
        RecipeHolder<PotionBrewingRecipe> recipe = running ? activeRecipe : findRecipe(this).orElse(null);
        if (recipe == null) {
            if (inputsEmpty() && last != null && recipeById(level, last) != null && Alchemy.recipeLevel(last) <= mine) {
                collect(player);
                layOut(player, last, false);
                return true;
            }
            player.displayClientMessage(Component.translatable(inputsEmpty() ? "message.mod_template.table.empty"
                : "message.mod_template.table.incomplete"), true);
            return false;
        }
        int need = Alchemy.recipeLevel(recipe.id());
        if (mine < need) {
            Refuse.level(player, "message.mod_template.table.too_hard", Profession.ALCHEMIST, need);
            return true;
        }
        if (!running) {
            collect(player); // the bottles of the last batch make room for this one
            takeIn(recipe);
        }
        byHand = true;
        allIn = running;
        brewerId = player.getUUID();
        brewerName = Maker.signature(player, Profession.ALCHEMIST);
        brewer = Alchemy.Brewer.of(player).pack();
        ease = CraftGame.ease(mine) + ProfessionEffects.craftEaseBonus(player, CraftGame.STIR);
        // what is written in the brewer's own journal goes quicker from the first pour
        int journal = AlchemistData.of(player).knows(com.example.mod_template.alchemy.formula.Formula.note(recipe.id())) ? Alchemy.rank(player, "alchemy_journal") : 0;
        maxProgress = Math.max(1, Math.round(brewTime(recipe) * (1f - 0.15f * journal)));
        progress = 1;
        seal = BrewSeals.of(AlchemistData.of(player).flawless().getOrDefault(com.example.mod_template.alchemy.formula.Formula.note(recipe.id()), 0));
        stamped = false;
        adorn(player);
        player.displayClientMessage(Component.empty(), true); // "click the pot to begin" is done with
        hand = new HandBrew(BrewSteps.plan(level, recipe, maxProgress, allIn), ease, allIn);
        if (hand.plan.temper() != com.example.mod_template.alchemy.brew.Temper.CALM) {
            player.displayClientMessage(Component.translatable(hand.plan.temper().key()).withStyle(net.minecraft.ChatFormatting.GOLD), true);
        }
        if (level.random.nextInt(100) < BrewSeals.goldenPercent(seal)) {
            hand.golden(0.06f + 0.8f * level.random.nextFloat());
        }
        sound(ModSounds.get(allIn ? "craft.stir" : "brew.pour"), 0.9f, 0.9f);
        MasterAtWork.show(player, WorkPose.POUR, 30);
        setChanged();
        show();
        return true;
    }

    private void handTick(ServerLevel level) {
        if (hand.tick()) {
            if (hand.word() != null && hand.wordAt() == hand.time()) {
                switch (hand.word()) {
                    case BOILS_OVER -> sound(ModSounds.get("brew.boil_over"), 0.7f, 0.9f);
                    case SPILLED -> sound(ModSounds.get("craft.splash"), 0.6f, 1.3f);
                    case THROWN_LATE -> sound(ModSounds.get("craft.splash"), 0.7f, 0.9f);
                    default -> { }
                }
            } else if (hand.phase() == HandBrew.Phase.TURN || hand.phase() == HandBrew.Phase.LIFT) {
                sound(ModSounds.get("brew.steam"), 0.7f, 1f); // the sand is out
            }
            show();
        }
        ServerPlayer who = brewerId == null ? null : level.getServer().getPlayerList().getPlayer(brewerId);
        boolean here = who != null && who.level() == level && who.isAlive() && who.distanceToSqr(worldPosition.getCenter()) < 8 * 8;
        if (hand.phase() == HandBrew.Phase.DONE) {
            int grade = hand.grade();
            float poured = hand.poured();
            golden = hand.gold();
            hand = null;
            if (who != null) {
                graded(who, grade, poured);
            } else {
                stirGrade = -1;
            }
            craftItem(this, activeRecipe);
            resetProgress();
            show();
        } else if (hand.alone() || !here && level.getGameTime() % 40 == 0) {
            // left half-way: nothing is lost, the table brews on as if nobody had touched it
            progress = Math.max(1, Math.round(hand.done() * (maxProgress - 1)));
            hand = null;
            brewerId = null;
            brewerName = "";
            brewer = new int[0];
            stirGrade = -1;
            if (who != null) {
                who.displayClientMessage(Component.translatable("message.mod_template.table.left"), true);
                MasterAtWork.stop(who);
            }
            show();
        } else {
            progress = 1 + Math.round(hand.done() * Math.max(0, maxProgress - 2));
        }
    }

    /** For the checks: the hands' work is over with this grade, and the table finishes the batch. */
    public void played(ServerPlayer player, int grade) {
        hand = null;
        graded(player, grade, 1f);
    }

    /** The hands' work is over: the grade, the experience, the journal. */
    private void graded(ServerPlayer player, int grade, float poured) {
        stirGrade = grade;
        brewer = Alchemy.Brewer.of(player).pack();
        brewerName = Maker.signature(player, Profession.ALCHEMIST);
        if (grade >= 2) {
            AlchemistData.of(player).record(com.example.mod_template.alchemy.formula.Formula.note(activeRecipe.id()));
        }
        boolean richer = false;
        if (grade >= 3) {
            Deed.PERFECT.done(player);
            int times = AlchemistData.of(player).brewedFlawless(com.example.mod_template.alchemy.formula.Formula.note(activeRecipe.id()));
            if (times == 1) {
                Deed.SEALED.done(player);
            }
            stamped = BrewSeals.of(times) > BrewSeals.of(times - 1);
            seal = BrewSeals.of(times);
            richer = adorn(player);
        }
        com.example.mod_template.alchemy.formula.Formula elixir = grade > 0 ? com.example.mod_template.alchemy.formula.Formula.of(activeRecipe.id()) : null;
        boolean fresh = elixir != null && Atlas.brewed(player, elixir);
        if (elixir != null) {
            Deed.ELIXIRS.done(player);
        }
        if (grade > 0) {
            Deed.BREWED.done(player);
        }
        stones |= fresh ? Atlas.stones(player) : 0;
        ProfessionXp.award(player, Profession.ALCHEMIST,
            Math.round(Alchemy.brewXp(Alchemy.recipeLevel(activeRecipe.id()), grade) * poured * (fresh ? Atlas.FRESH : 1f)));
        sound(ModSounds.get(grade >= 3 ? "brew.perfect" : grade >= 1 ? "craft.done" : "craft.failed"), 0.8f, 1f);
        MasterAtWork.stop(player);
        if (grade > 0) {
            com.example.mod_template.alchemy.formula.Secrets.tried(player, activeRecipe.id());
        }
        player.displayClientMessage(Component.translatable(richer ? "message.mod_template.table.adorned"
            : "message.mod_template.table.stirred." + grade), true);
        setChanged();
    }

    /** The table keeps the adornments of the best master that brewed at it. True when it has just got a new one. */
    private boolean adorn(ServerPlayer player) {
        stones |= Atlas.stones(player);
        int due = BrewSeals.adorned(AlchemistData.of(player).flawless().size());
        if (due <= adorned) {
            return false;
        }
        adorned = due;
        return true;
    }

    /** Lays a held ingredient out on the table (the whole stack, as into a slot). False when no brew needs it. */
    private boolean layOut(ServerPlayer player, ItemStack held) {
        workedBy(player);
        if (!BrewSteps.ingredient(level, held, handLevel)) {
            return false;
        }
        int before = held.getCount();
        ItemStack rest = held.copy();
        for (int pass = 0; pass < 2 && !rest.isEmpty(); pass++) {
            for (int i = INPUT_SLOT_1; i <= INPUT_SLOT_4 && !rest.isEmpty(); i++) {
                ItemStack in = inventory.get(i);
                if (pass == 0 && ItemStack.isSameItemSameComponents(in, rest)) {
                    int n = Math.min(rest.getCount(), in.getMaxStackSize() - in.getCount());
                    in.grow(n);
                    rest.shrink(n);
                } else if (pass == 1 && in.isEmpty()) {
                    inventory.set(i, rest.split(rest.getMaxStackSize()));
                }
            }
        }
        if (rest.getCount() == before) {
            player.displayClientMessage(Component.translatable("message.mod_template.table.full"), true);
            return true;
        }
        if (progress <= 0) {
            byHand = true;
        }
        if (!player.getAbilities().instabuild) {
            held.setCount(rest.getCount());
        }
        level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.7f, 1.2f);
        setChanged();
        return true;
    }

    /** An empty hand at the front edge: the finished bottles, or the last thing laid out; sneaking, everything at once. */
    private void takeBack(ServerPlayer player, boolean all) {
        boolean some = collect(player);
        for (int i = INPUT_SLOT_4; i >= INPUT_SLOT_1 && progress <= 0 && (all || !some); i--) {
            if (!inventory.get(i).isEmpty()) {
                player.getInventory().placeItemBackInInventory(inventory.get(i).copy());
                inventory.set(i, ItemStack.EMPTY);
                some = true;
                setChanged();
            }
        }
    }

    private boolean collect(ServerPlayer player) {
        ItemStack out = inventory.get(OUTPUT_SLOT);
        if (out.isEmpty()) {
            return false;
        }
        inventory.set(OUTPUT_SLOT, ItemStack.EMPTY);
        level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.3f, 1.4f);
        player.getInventory().placeItemBackInInventory(out);
        setChanged();
        return true;
    }

    /**
     * A recipe chosen in the book: what it needs is laid out from the player's own pockets and the chests beside the table,
     * and what lies on the table already goes back into the pockets. With {@code many}, enough for as many brews as fit.
     * Says what is missing.
     */
    public void layOut(ServerPlayer player, ResourceLocation id, boolean many) {
        RecipeHolder<PotionBrewingRecipe> recipe = level == null ? null : recipeById(level, id);
        if (recipe == null || hand != null || progress > 0 || !Alchemy.practises(player)) {
            return;
        }
        int need = Alchemy.recipeLevel(id);
        if (Alchemy.level(player) < need) {
            Refuse.level(player, "message.mod_template.table.not_yet", Profession.ALCHEMIST, need);
            return;
        }
        for (int i = INPUT_SLOT_1; i <= INPUT_SLOT_4; i++) {
            if (!inventory.get(i).isEmpty()) {
                player.getInventory().placeItemBackInInventory(inventory.get(i).copy());
                inventory.set(i, ItemStack.EMPTY);
            }
        }
        workedBy(player);
        java.util.List<CountedIngredient> all = recipe.value().ingredients();
        BrewStores at = BrewStores.of(player, worldPosition, getBlockState(), all);
        int brews = 1;
        java.util.List<BrewStores.Portion> portions = null;
        for (int n = many ? 21 : 1; n >= 1 && portions == null; n--) {
            brews = n;
            portions = at.portions(all, this::needs, n, 4, false);
        }
        Component missing = null;
        if (portions == null) {
            portions = at.portions(all, this::needs, 1, 4, true);
            for (CountedIngredient c : all) {
                int there = 0;
                for (BrewStores.Portion p : portions) {
                    there += c.ingredient().test(p.pile().one) ? p.count() : 0;
                }
                if (missing == null && there < needs(c)) {
                    missing = BrewSteps.name(c.ingredient()).copy().append(" × " + (needs(c) - there));
                }
            }
        }
        int slot = INPUT_SLOT_1;
        for (BrewStores.Portion p : portions) {
            inventory.set(slot++, at.take(p));
        }
        at.used().forEach(this::comesFrom);
        byHand = true;
        player.displayClientMessage(missing != null ? Component.translatable("message.mod_template.table.missing", missing)
            : brews > 1 ? Component.translatable("message.mod_template.table.laid_out_many", brews)
            : Component.translatable("message.mod_template.table.laid_out"), true);
        level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.7f, 1.1f);
        setChanged();
    }

    /**
     * A written recipe held over the table: its brew is laid out as the book would do it, or as many of them as there is
     * enough for. False when the thing held is no such sheet.
     */
    public boolean follow(ServerPlayer player, ItemStack sheet, boolean many) {
        AlchemyTableBlockEntity main = getMainPart();
        if (main != this) return main.follow(player, sheet, many);
        ResourceLocation id = RecipeSheet.recipe(sheet);
        if (id == null || level == null) {
            return false;
        }
        if (!Alchemy.practises(player)) {
            Refuse.profession(player, "message.mod_template.written_recipe.not_alchemist");
        } else if (hand != null || progress > 0) {
            player.displayClientMessage(Component.translatable("screen.mod_template.brew_book.lay_out.busy"), true);
        } else if (recipeById(level, id) == null) {
            player.displayClientMessage(Component.translatable("message.mod_template.written_recipe.lost"), true);
        } else {
            layOut(player, id, many);
        }
        return true;
    }

    /**
     * Paper held to the book: what brews here, or lies laid out, or was brewed last is written down on a sheet. A secret
     * elixir goes under its own name only for one who has found it.
     */
    private void write(ServerPlayer player, ItemStack paper) {
        ResourceLocation id = progress > 0 && activeRecipe != null ? activeRecipe.id() : findRecipe(this).map(RecipeHolder::id).orElse(inputsEmpty() ? last : null);
        RecipeHolder<PotionBrewingRecipe> recipe = id == null ? null : recipeById(level, id);
        if (recipe == null) {
            player.displayClientMessage(Component.translatable("message.mod_template.written_recipe.nothing"), true);
            return;
        }
        int need = Alchemy.recipeLevel(id);
        if (Alchemy.level(player) < need) {
            Refuse.level(player, "message.mod_template.written_recipe.too_hard", Profession.ALCHEMIST, need);
            return;
        }
        ItemStack made = recipe.value().output();
        Formula formula = Formula.of(id);
        int secret = formula == null ? -1 : Secrets.get(player.server).find(formula);
        if (secret >= 0 && AlchemistData.of(player).search().solved().contains(secret)) {
            if (!com.example.mod_template.royal.MastersConfig.get().elixirs.secretSheets) {
                player.displayClientMessage(Component.translatable("message.mod_template.written_recipe.secret"), true);
                return;
            }
            made = Secrets.reveal(player.server, id, made);
        }
        ItemStack sheet = RecipeSheet.write(id, recipe.value(), made);
        Component name = sheet.getHoverName();
        paper.consume(1, player);
        player.getInventory().placeItemBackInInventory(sheet);
        sound(ModSounds.get("brew.page"), 0.9f, 0.9f);
        MasterAtWork.show(player, WorkPose.FINE, 24);
        player.displayClientMessage(Component.translatable("message.mod_template.written_recipe.done", name), true);
    }

    /** The book has called for something out of a store beside the table: its signs fly from there to the bowls. */
    private void comesFrom(BlockPos store) {
        if (!(level instanceof ServerLevel world)) {
            return;
        }
        // these signs fly in a bow and come down a little over a block lower than they are sent to
        Vec3 to = BrewParts.toWorld(28, 18, 5, worldPosition, getBlockState().getValue(AlchemyTableBlock.FACING)).add(0, 1.2, 0);
        Vec3 way = store.getCenter().subtract(to);
        for (int i = 0; i < 7; i++) {
            world.sendParticles(net.minecraft.core.particles.ParticleTypes.ENCHANT, to.x, to.y, to.z, 0, way.x + (world.random.nextDouble() - 0.5) * 0.6,
                way.y + (world.random.nextDouble() - 0.5) * 0.6, way.z + (world.random.nextDouble() - 0.5) * 0.6, 1);
        }
        world.playSound(null, store, SoundEvents.CHISELED_BOOKSHELF_PICKUP, SoundSource.BLOCKS, 0.6f, 1.2f);
    }

    private void sound(net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        if (level != null) {
            Vec3 at = BrewParts.toWorld(BrewParts.POT_X, 20, BrewParts.POT_Z, worldPosition, getBlockState().getValue(AlchemyTableBlock.FACING));
            level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, volume, pitch * (0.96f + 0.08f * level.random.nextFloat()));
        }
    }

    // ------------------------------------------------------------------------------------- for the ones who look on

    @Nullable
    public HandBrew hand() {
        return hand;
    }

    @Nullable
    public UUID brewerId() {
        return brewerId;
    }

    public String brewerName() {
        return brewerName;
    }

    /** What brews now, by hand or by itself; null when nothing does. */
    @Nullable
    public RecipeHolder<PotionBrewingRecipe> brewing() {
        return progress > 0 ? activeRecipe : null;
    }

    /** What the things laid out would make; null when nothing. */
    @Nullable
    public ResourceLocation offered() {
        return offered;
    }

    public float brewed() {
        return maxProgress <= 0 ? 0f : Math.min(1f, (float) progress / maxProgress);
    }

    public boolean waitsForHand() {
        return byHand;
    }

    /** On the client: what moves, bubbles and sounds at this table; null before its first tick. */
    @Nullable
    public BrewEffects effects() {
        return effects;
    }

    public boolean allIn() {
        return allIn;
    }

    /** For the client's drawings: ticks this table has been in sight. */
    public int seenTicks() {
        return seenTicks;
    }

    /** The seal of the recipe on the table in its brewer's book (see {@link BrewSeals#of}). */
    public int seal() {
        return seal;
    }

    /** Whether the last batch has just earned that seal. */
    public boolean stamped() {
        return stamped;
    }

    /** The stones in the plate on the front edge: a bit for each ether. */
    public int stones() {
        return stones;
    }

    /** How richly the table is adorned (see {@link BrewSeals#adorned}). */
    public int adorned() {
        return adorned;
    }

    /** The base in the jug, null for water. */
    @Nullable
    public BrewBase.Poured jug() {
        return jug;
    }

    public int jugLeft() {
        return jugLeft;
    }

    /** The base of the batch that is brewing, null for water. */
    @Nullable
    public BrewBase.Poured base() {
        return base;
    }

    /** What was brewed here last; null at a new table. */
    @Nullable
    public ResourceLocation last() {
        return last;
    }

    /** Whether the front edge carries this upgrade's medallion (0 speed, 1 efficiency, 2 fortune). */
    public boolean upgraded(int medal) {
        return getBlockState().getValue(medal == 0 ? AlchemyTableBlock.HAS_SPEED_UPGRADE : medal == 1 ? AlchemyTableBlock.HAS_EFFICIENCY_UPGRADE
            : AlchemyTableBlock.HAS_FORTUNE_UPGRADE);
    }

    /** For the client's drawings: ticks since the last batch was done. */
    public int sinceFinished() {
        return seenTicks - finishedAt;
    }
}
