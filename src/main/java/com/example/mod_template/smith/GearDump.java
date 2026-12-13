package com.example.mod_template.smith;

import com.example.mod_template.ModTemplate;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;

/**
 * Development aid, off unless the game runs with {@code -Dmod_template.gearDump=true}: writes every weapon and armour
 * piece of the loaded mods, with its stats, tags and the recipes that make it, to {@code run/mod_template/gear_dump.txt}.
 * The forging tables are drawn up from it.
 */
public final class GearDump {

    private static final boolean ENABLED = Boolean.getBoolean("mod_template.gearDump");

    private GearDump() {
    }

    public static void init() {
        if (ENABLED) {
            ServerLifecycleEvents.SERVER_STARTED.register(GearDump::dump);
        }
    }

    private static void dump(MinecraftServer server) {
        Map<Item, List<String>> makes = new LinkedHashMap<>();
        for (RecipeHolder<?> h : server.getRecipeManager().getRecipes()) {
            ItemStack out = h.value().getResultItem(server.registryAccess());
            if (out.isEmpty()) {
                continue;
            }
            StringBuilder b = new StringBuilder(String.valueOf(BuiltInRegistries.RECIPE_TYPE.getKey(h.value().getType())).replace("minecraft:", "")).append('(');
            List<Ingredient> ings = new ArrayList<>(h.value().getIngredients());
            if (h.value() instanceof SmithingTransformRecipe) {
                b.append("smithing ");
            }
            Map<String, Integer> count = new LinkedHashMap<>();
            for (Ingredient ing : ings) {
                ItemStack[] options = ing.getItems();
                if (options.length > 0) {
                    count.merge(BuiltInRegistries.ITEM.getKey(options[0].getItem()).toString(), 1, Integer::sum);
                }
            }
            b.append(count.entrySet().stream().map(e -> e.getValue() + "×" + e.getKey()).collect(Collectors.joining(" ")));
            b.append(')');
            makes.computeIfAbsent(out.getItem(), k -> new ArrayList<>()).add(b.toString());
        }
        List<String> lines = new ArrayList<>();
        lines.add("# id\tkind\tclass\tstats\ttags\trecipes");
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack stack = new ItemStack(item);
            ItemAttributeModifiers mods = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            String kind = item instanceof ArmorItem a ? "armor_" + a.getType().getName()
                : item instanceof ShieldItem ? "shield"
                : item instanceof ProjectileWeaponItem ? "ranged"
                : mods.modifiers().stream().anyMatch(e -> e.attribute().is(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE))
                    ? "melee" : null;
            if (kind == null) {
                continue;
            }
            String stats = mods.modifiers().stream()
                .map(e -> e.attribute().unwrapKey().map(k -> k.location().getPath()).orElse("?") + "=" + Math.round(e.modifier().amount() * 100) / 100.0)
                .collect(Collectors.joining(","));
            String tags = stack.getTags().map(t -> t.location().toString())
                .filter(t -> !t.startsWith("minecraft:enchantable") && !t.startsWith("c:enchantables"))
                .sorted().collect(Collectors.joining(","));
            lines.add(BuiltInRegistries.ITEM.getKey(item) + "\t" + kind + "\t" + item.getClass().getSimpleName() + "\t" + stats
                + "\t" + tags + "\t" + String.join(" | ", makes.getOrDefault(item, List.of())));
        }
        Path file = FabricLoader.getInstance().getGameDir().resolve(ModTemplate.MOD_ID).resolve("gear_dump.txt");
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, lines);
            ModTemplate.LOGGER.info("Gear dump: {} items written to {}", lines.size() - 1, file);
        } catch (IOException e) {
            ModTemplate.LOGGER.warn("Could not write the gear dump", e);
        }
    }
}
