package com.example.mod_template.smith;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.cook.CookSeal;
import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.farmer.FarmerContent;
import com.example.mod_template.farmer.SeedBreeding;
import com.example.mod_template.farmer.SeedGenome;
import com.example.mod_template.farmer.TendedFarmlandBlock;
import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.forge.ForgeFlame;
import com.example.mod_template.forge.ForgeHearthBlock;
import com.example.mod_template.forge.ForgeHearthBlockEntity;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.mining.crucible.CrucibleRecipes;
import com.example.mod_template.mining.crucible.CrucibleSmelterBlockEntity;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModItems;
import java.util.List;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Dev-only stages for the client's HUD pictures ({@code FALLEN_EDEN_HUD_SHOTS=1}): the busiest card of every station,
 * then the rules cards of two games. Changes the player's professions: a disposable world only.
 */
public final class HudScenes {

    public static final List<String> NAMES = List.of("anvil_cold", "anvil_hot", "anvil_blank", "anvil_blank_singed",
        "anvil_wrong_hammer", "anvil_missing", "hearth_three", "hearth_one", "crucible_locked", "jeweler_table",
        "crop_plain", "crop_unstable", "crop_stable", "game_rules", "cook_seal");
    /** The scenes that open a screen instead of a block card. */
    public static final int FIRST_SCREEN = NAMES.indexOf("game_rules");

    private static BlockPos floor;
    private static Vec3 target = Vec3.ZERO;

    private HudScenes() {
    }

    public static void stage(ServerPlayer p, int scene) {
        ServerLevel level = p.serverLevel();
        if (floor == null) {
            floor = p.blockPosition().atY(220);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            level.setDayTime(6000);
        }
        BlockPos.betweenClosedStream(floor.offset(-3, 0, -3), floor.offset(3, 4, 5)).forEach(b ->
            level.setBlock(b, (b.getY() == floor.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState(), Block.UPDATE_ALL));
        level.getEntitiesOfClass(ItemEntity.class, new AABB(floor).inflate(12)).forEach(ItemEntity::discard);
        p.teleportTo(level, floor.getX() + 0.5, floor.getY() + 1, floor.getZ() + 0.3, 0, 0);
        PlayerProfessions data = ProfessionService.get(p);
        for (Profession old : data.chosenProfessions()) {
            data.abandon(old);
        }
        String name = NAMES.get(scene);
        Profession profession = name.startsWith("crop") ? Profession.FARMER : name.startsWith("crucible") ? Profession.MINER
            : name.startsWith("jeweler") ? Profession.JEWELER : name.startsWith("game") ? Profession.ALCHEMIST
            : name.startsWith("cook") ? Profession.COOK : Profession.BLACKSMITH;
        data.choose(profession);
        data.setLevel(profession, name.startsWith("crucible") ? 1 : 100);
        ProfessionService.sync(p);
        p.getInventory().clearContent();
        p.containerMenu.setCarried(ItemStack.EMPTY);

        BlockPos at = floor.offset(0, 1, 2);
        Vec3 look = Vec3.atCenterOf(at);
        long now = level.getGameTime();
        ItemStack hand = ItemStack.EMPTY;
        if (name.startsWith("anvil")) {
            ForgeAnvilBlockEntity anvil = SmithSelfTest.placeAnvil(level, at);
            look = look.add(0.4, 0.2, 0);
            List<ItemStack> mats = SmithSelfTest.recipeMats(Items.IRON_SWORD, 0);
            if (name.equals("anvil_missing")) {
                List<ItemStack> longest = mats; // the recipe with the longest list of parts
                for (ForgingRecipe recipe : ForgingRecipes.SERVER.all()) {
                    longest = recipe.needs().size() > longest.size() ? SmithSelfTest.recipeMats(recipe.result(), 0) : longest;
                }
                SmithSelfTest.lay(level, p, anvil, at, List.of(longest.getFirst()));
            } else {
                SmithSelfTest.lay(level, p, anvil, at, mats);
                if (!name.equals("anvil_cold")) {
                    SmithSelfTest.heatMaterialsForWeld(anvil, now);
                }
            }
            hand = new ItemStack(ModItems.FORGE_HAMMER);
            if (name.startsWith("anvil_blank") || name.equals("anvil_wrong_hammer")) {
                for (int i = 0; i < AnvilWork.WELD_HITS; i++) {
                    SmithSelfTest.use(level, p, anvil, at, new ItemStack(ModItems.FORGE_HAMMER));
                }
                ItemStack blank = anvil.work();
                var metal = ForgeMetalLogic.profileFor(blank);
                ForgeWork.setHeatedFlame(blank, ForgeWork.requiredFlame(blank));
                ForgeWork.setNeedsReheat(blank, false);
                ForgeMetalLogic.writeStackTemperature(blank, ForgeWork.effectiveMaxForgeTemp(blank, metal), now);
                if (!name.equals("anvil_blank")) {
                    ForgeWork.setScorch(blank, 0.3f);
                }
                hand = name.equals("anvil_wrong_hammer") ? new ItemStack(Items.STICK) : new ItemStack(ForgeWork.requiredHammerItem(blank));
            }
            anvil.setChanged();
            level.sendBlockUpdated(at, level.getBlockState(at), level.getBlockState(at), Block.UPDATE_ALL);
        } else if (name.startsWith("hearth")) {
            Direction facing = Direction.NORTH;
            for (ForgeHearthBlock.HearthPart part : ForgeHearthBlock.HearthPart.values()) {
                level.setBlock(ForgeHearthBlock.partPos(at, facing, part), ModBlocks.FORGE_HEARTH.defaultBlockState()
                    .setValue(ForgeHearthBlock.FACING, facing).setValue(ForgeHearthBlock.PART, part)
                    .setValue(ForgeHearthBlock.HEAT_STAGE, 0), Block.UPDATE_ALL);
            }
            ForgeHearthBlockEntity hearth = (ForgeHearthBlockEntity) level.getBlockEntity(at);
            hearth.addFuel(6000);
            hearth.ignite();
            hearth.infuseFlame(ForgeFlame.SOUL);
            for (int i = 0; i < (name.equals("hearth_three") ? 3 : 1); i++) {
                hearth.insertMetal(new ItemStack(i == 0 ? Items.IRON_INGOT : i == 1 ? Items.GOLD_INGOT : Items.COPPER_INGOT), 300 + 200 * i);
            }
            look = Vec3.atCenterOf(ForgeHearthBlock.partPos(at, facing, ForgeHearthBlock.HearthPart.X0_Y1_Z0));
        } else if (name.startsWith("crucible")) {
            level.setBlock(at, ModBlocks.CRUCIBLE_SMELTER.defaultBlockState(), Block.UPDATE_ALL);
            CrucibleSmelterBlockEntity crucible = (CrucibleSmelterBlockEntity) level.getBlockEntity(at);
            crucible.addFuel(1200);
            for (var item : BuiltInRegistries.ITEM) {
                if (CrucibleRecipes.forRaw(new ItemStack(item)) != null && crucible.addOre(new ItemStack(item, 4), 4, 0) > 0) {
                    break;
                }
            }
        } else if (name.startsWith("jeweler")) {
            level.setBlock(at, ModBlocks.JEWELER_TABLE.defaultBlockState(), Block.UPDATE_ALL);
        } else if (name.startsWith("crop")) {
            level.setBlock(at, FarmerContent.TENDED_FARMLAND.defaultBlockState().setValue(TendedFarmlandBlock.FERTILITY, 1), Block.UPDATE_ALL);
            BlockPos plant = at.above();
            level.setBlock(plant, Blocks.CARROTS.defaultBlockState().setValue(CropBlock.AGE, 5), Block.UPDATE_ALL);
            if (!name.equals("crop_plain")) {
                SeedGenome young = new SeedGenome("minecraft:carrot", List.of("minecraft:carrot", "minecraft:beetroot",
                    "minecraft:potato"), SeedGenome.FINE | SeedGenome.YIELD, 1);
                SeedGenome line = name.equals("crop_unstable") ? young
                    : new SeedGenome(young.seed(), young.crops(), young.traits(), young.target());
                try {
                    var store = SeedBreeding.class.getDeclaredMethod("store", ServerLevel.class, BlockPos.class, SeedGenome.class);
                    store.setAccessible(true);
                    store.invoke(null, level, plant, line);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
            look = Vec3.atCenterOf(plant).add(0, -0.2, 0);
        } else if (name.startsWith("game")) {
            CraftGame.start(p, at, CraftGame.STIR, 6, 0.1f, 0xD8343A, new CraftGame.Host() {
                @Override
                public void played(ServerPlayer player, int grade) {
                    ModTemplate.LOGGER.info("HUD SHOTS rules card: FAIL, closed unread game was played with grade {}", grade);
                }

                @Override
                public boolean waiting(int token) {
                    return true;
                }

                @Override
                public void cancelled(ServerPlayer player, int token) {
                    ModTemplate.LOGGER.info("HUD SHOTS rules card: closed unread, nothing played (ok)");
                }
            });
        } else {
            ItemStack bread = new ItemStack(Items.BREAD, 4);
            CookSeal.mark(bread);
            p.getInventory().add(bread);
        }
        p.setItemInHand(InteractionHand.MAIN_HAND, hand);
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        p.teleportTo(level, floor.getX() + 0.5, floor.getY() + 1, floor.getZ() + 0.3, 0, 0);
        target = look;
        aim(p);
    }

    /** Turns the player to the staged block again, should the mouse have moved. */
    public static void aim(ServerPlayer p) {
        p.lookAt(EntityAnchorArgument.Anchor.EYES, target);
    }
}
