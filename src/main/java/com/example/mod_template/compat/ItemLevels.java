package com.example.mod_template.compat;

import com.example.mod_template.ModTemplate;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.component.CustomData;

/**
 * Gear made by a player comes out at the player's level, as loot does in the pack.
 *
 * <p>The character level is the pack's loot stage: the {@code loot_stage:loot_stage} attribute of the player (the
 * loot-stage add-on). The level is laid on the item by Dungeon Difficulty itself, {@code ItemScaling.scale(stack,
 * level)}, so it grows by that mod's own config ({@code loot_scaling} in {@code dungeon_difficulty/difficulty_v2.json}:
 * weapons and armor, how much per level) and shows its own «Power Level» line. Without those mods nothing changes.
 */
public final class ItemLevels {

    /** Where Dungeon Difficulty keeps an item's level, in its custom data. */
    public static final String LEVEL_KEY = "dd.rsf";
    private static final ResourceLocation LOOT_STAGE = ResourceLocation.fromNamespaceAndPath("loot_stage", "loot_stage");
    private static final int CAP = 100;

    private static Method scale;
    private static boolean looked;
    private static boolean warned;

    private ItemLevels() {
    }

    /** The player's level: their loot stage (players start at 1), 0 when the pack has none. */
    public static int characterLevel(ServerPlayer player) {
        Holder<Attribute> stage = BuiltInRegistries.ATTRIBUTE.getHolder(LOOT_STAGE).orElse(null);
        if (stage == null) {
            return 0;
        }
        AttributeInstance instance = player.getAttribute(stage);
        if (instance == null) {
            return 0;
        }
        return (int) Math.max(0, Math.min(CAP, Math.round(instance.getValue())));
    }

    /** Whether Dungeon Difficulty can give this item a level: weapons, bows, armor and shields. */
    public static boolean canHaveLevel(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof TieredItem || stack.getItem() instanceof ProjectileWeaponItem
            || stack.getItem() instanceof ArmorItem || stack.getItem() instanceof ShieldItem);
    }

    /** The item's level, 0 when it has none. */
    public static int levelOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : data.copyTag().getInt(LEVEL_KEY);
    }

    /** Gives a piece the maker's level, unless it already has one (a smithing upgrade keeps its own). */
    public static void stamp(ServerPlayer maker, ItemStack stack) {
        if (levelOf(stack) <= 0) {
            apply(stack, characterLevel(maker));
        }
    }

    /**
     * Raises a piece with no level yet to this level by Dungeon Difficulty's config. Its stats as they are now (stars
     * included) are what the level multiplies.
     */
    public static void apply(ItemStack stack, int level) {
        if (level < 1 || !canHaveLevel(stack) || levelOf(stack) > 0) {
            return;
        }
        Method m = scaler();
        if (m == null) {
            return;
        }
        try {
            m.invoke(null, stack, level);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!warned) {
                warned = true;
                ModTemplate.LOGGER.warn("Dungeon Difficulty could not give {} level {}", stack, level, e);
            }
        }
    }

    /** Takes the level off a piece's data, so it can be given anew (an upgraded piece gets new stats). */
    public static void clear(ItemStack stack) {
        if (levelOf(stack) > 0) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(LEVEL_KEY));
        }
    }

    /** The loot stage attribute, for tests that set a level; null without the loot-stage add-on. */
    @org.jetbrains.annotations.Nullable
    public static AttributeInstance stageOf(ServerPlayer player) {
        return BuiltInRegistries.ATTRIBUTE.getHolder(LOOT_STAGE).map(player::getAttribute).orElse(null);
    }

    private static synchronized Method scaler() {
        if (!looked) {
            looked = true;
            if (FabricLoader.getInstance().isModLoaded("dungeon_difficulty")) {
                try {
                    scale = Class.forName("net.dungeon_difficulty.logic.ItemScaling")
                        .getMethod("scale", ItemStack.class, int.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    ModTemplate.LOGGER.warn("Dungeon Difficulty is here but its item scaling is not: crafted gear keeps level 0", e);
                }
            }
        }
        return scale;
    }
}
