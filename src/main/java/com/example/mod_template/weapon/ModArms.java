package com.example.mod_template.weapon;

import net.minecraft.world.item.Item;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Every weapon, bow and shield this mod adds; empty when Spell Engine is absent. Kept apart from {@link RpgWeapons} so that code
 * which must work without Spell Engine can ask.
 */
public final class ModArms {
    public static final Set<Item> ALL = Collections.newSetFromMap(new IdentityHashMap<>());

    private ModArms() {
    }
}
