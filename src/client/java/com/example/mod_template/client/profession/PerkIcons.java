package com.example.mod_template.client.profession;

import com.example.mod_template.ModTemplate;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Icons for the perk chart.
 *
 * <p>Drop a PNG into {@code assets/mod_template/textures/gui/professions/<profession>/<perk_id>.png}
 * and it replaces the placeholder item. A square image is a still icon; a vertical strip of
 * square frames (e.g. 32x256 = 8 frames) is played as an animation at 8 fps, Fallout-style.
 */
final class PerkIcons {

    record Texture(ResourceLocation location, int width, int height) {
        int frameSize() {
            return width;
        }

        int frames() {
            return Math.max(1, height / Math.max(1, width));
        }
    }

    private static final Map<ResourceLocation, Optional<Texture>> TEXTURES = new HashMap<>();
    private static final Map<String, ItemStack> STACKS = new HashMap<>();

    private PerkIcons() {
    }

    /** Forget cached lookups (called when the screen opens, so new textures show up after F3+T). */
    static void clearCache() {
        TEXTURES.clear();
    }

    static ResourceLocation path(String professionId, String iconName) {
        return ResourceLocation.fromNamespaceAndPath(ModTemplate.MOD_ID,
            "textures/gui/professions/" + professionId + "/" + iconName + ".png");
    }

    @Nullable
    static Texture texture(ResourceLocation location) {
        return TEXTURES.computeIfAbsent(location, PerkIcons::load).orElse(null);
    }

    static ItemStack stack(String itemId) {
        return STACKS.computeIfAbsent(itemId, id -> {
            ResourceLocation key = ResourceLocation.tryParse(id);
            Item item = key == null ? Items.AIR : BuiltInRegistries.ITEM.get(key);
            return new ItemStack(item == Items.AIR ? Items.BARRIER : item);
        });
    }

    private static Optional<Texture> load(ResourceLocation location) {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(location);
        if (resource.isEmpty()) {
            return Optional.empty();
        }
        try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
            return Optional.of(new Texture(location, image.getWidth(), image.getHeight()));
        } catch (IOException e) {
            ModTemplate.LOGGER.warn("Could not read perk icon {}", location, e);
            return Optional.empty();
        }
    }
}
