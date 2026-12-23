package com.example.mod_template;

import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.farmer.SeedVaultLogic;
import com.example.mod_template.gather.Satchel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for Stage 8: dynamic compact SeedBag (max 32 distinct variants, legacy slots 33..36 take-only)
 * and unlimited paginated SeedCabinet.
 */
final class SeedStorageTest {

    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ItemStack taggedCarrot(int id, int stars) {
        ItemStack s = new ItemStack(Items.CARROT, 1);
        CompoundTag tag = new CompoundTag();
        tag.putInt("test_lineage", id);
        CustomData.set(DataComponents.CUSTOM_DATA, s, tag);
        if (stars > 0) {
            CropQuality.writeToStack(s, CropQuality.values()[Math.min(stars, CropQuality.values().length - 1)]);
        }
        return s;
    }

    @Test
    void seedBagRowsGrowDynamicallyAndPreserveLegacySlots() {
        NonNullList<ItemStack> items = NonNullList.withSize(Satchel.SIZE, ItemStack.EMPTY);
        assertEquals(1, Satchel.seedBagRows(items), "Empty bag opens 1 compact row");

        for (int i = 0; i < 8; i++) {
            items.set(i, taggedCarrot(i, 1));
        }
        assertEquals(1, Satchel.seedBagRows(items), "8 variants + 1 empty = 9 slots -> 1 row");

        items.set(8, taggedCarrot(8, 1));
        assertEquals(2, Satchel.seedBagRows(items), "9 variants + 1 empty = 10 slots -> 2 rows");

        for (int i = 9; i < 32; i++) {
            items.set(i, taggedCarrot(i, 1));
        }
        assertEquals(4, Satchel.seedBagRows(items), "32 variants -> 4 rows");

        // Legacy bag with item in slot 34 (index 34 >= 32) opens 4 rows even if 0..31 are empty
        NonNullList<ItemStack> legacy = NonNullList.withSize(Satchel.SIZE, ItemStack.EMPTY);
        legacy.set(34, taggedCarrot(99, 2));
        assertEquals(4, Satchel.seedBagRows(legacy), "Legacy overflow slot 34 stays accessible");
    }

    @Test
    void seedBagEnforces32DistinctVariantsAndDistinguishesComponents() {
        NonNullList<ItemStack> items = NonNullList.withSize(Satchel.SIZE, ItemStack.EMPTY);
        for (int i = 0; i < 31; i++) {
            items.set(i, taggedCarrot(i, 1));
        }
        assertTrue(Satchel.canInsertSeedVariant(items, taggedCarrot(31, 1)), "32nd distinct variant fits");

        items.set(31, taggedCarrot(31, 1));
        assertFalse(Satchel.canInsertSeedVariant(items, taggedCarrot(32, 1)),
            "33rd distinct variant must be rejected");
        assertTrue(Satchel.canInsertSeedVariant(items, taggedCarrot(0, 1)),
            "Identical existing variant still stacks into its existing slot");
        assertFalse(Satchel.canInsertSeedVariant(items, taggedCarrot(0, 2)),
            "Same item with different star quality is a distinct variant and cannot exceed 32");
    }

    @Test
    void seedCabinetStoresUnlimitedDistinctVariantsAndSortsByStars() {
        List<ItemStack> vault = new ArrayList<>();
        for (int i = 0; i < 150; i++) {
            ItemStack seed = taggedCarrot(i, (i % 4) + 1);
            assertTrue(SeedVaultLogic.insert(vault, seed, true).isEmpty(),
                "Unlimited cabinet must accept variant #" + i);
        }
        assertEquals(150, vault.size(), "All 150 distinct variants stored beyond legacy 54 cap");

        // Inserting duplicate of variant #5 merges into existing stack without growing vault size
        assertTrue(SeedVaultLogic.insert(vault, taggedCarrot(5, (5 % 4) + 1), true).isEmpty());
        assertEquals(150, vault.size(), "Identical variant merges cleanly");
        assertEquals(2, vault.get(5).getCount(), "Merged stack count increments to 2");

        SeedVaultLogic.sort(vault, true);
        assertEquals(4, CropQuality.readFromStack(vault.getFirst()).level(),
            "Sorting by stars puts ★★★★ first");
    }
}
