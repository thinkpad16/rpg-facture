package com.example.mod_template.registry;

import com.example.mod_template.ModTemplate;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

/**
 * The mod's own sounds: the hammer, the quench, the bellows, the cut of a gem, the Seal of Legend. Which recording each
 * plays is written in {@code assets/mod_template/sounds.json}; a sound without a recording of its own plays the game's
 * nearest one there, so putting a recording in never touches the code. Each has its line of subtitles.
 */
public final class ModSounds {

    private static final Map<String, SoundEvent> ALL = new LinkedHashMap<>();

    public static final SoundEvent FORGE_STRIKE = sound("forge.strike");
    public static final SoundEvent FORGE_PERFECT = sound("forge.perfect");
    public static final SoundEvent FORGE_MISS = sound("forge.miss");
    public static final SoundEvent FORGE_TEMPER = sound("forge.temper");
    public static final SoundEvent FORGE_FLIP = sound("forge.flip");
    public static final SoundEvent FORGE_FIT = sound("forge.fit");
    public static final SoundEvent FORGE_QUENCH = sound("forge.quench");
    public static final SoundEvent FORGE_BELLOWS = sound("forge.bellows");
    public static final SoundEvent FORGE_SHARPEN = sound("forge.sharpen");
    public static final SoundEvent FORGE_OIL = sound("forge.oil");
    public static final SoundEvent FORGE_DONE = sound("forge.done");

    public static final SoundEvent SEAL_RUNE = sound("seal.rune");
    public static final SoundEvent SEAL_SPARK = sound("seal.spark");
    public static final SoundEvent SEAL_CRACK = sound("seal.crack");
    public static final SoundEvent SEAL_WON = sound("seal.won");
    public static final SoundEvent SEAL_LOST = sound("seal.lost");

    public static final SoundEvent MINING_PAN = sound("mining.pan");
    public static final SoundEvent MINING_POLISH = sound("mining.polish");
    public static final SoundEvent MINING_POUR = sound("mining.pour");

    static {
        for (String id : new String[] {"stir", "splash", "grind", "grind_miss", "drip", "cut", "cut_spoiled", "prong_bend",
            "prong_set", "prong_slip", "engrave", "engrave_slip", "engrave_done", "rune", "rune_wrong", "done", "failed"}) {
            sound("craft." + id);
        }
        for (String id : new String[] {"pour", "sand", "steam", "bubble", "boil_over", "lift", "cork", "perfect", "page", "stamp"}) {
            sound("brew." + id);
        }
        for (String id : new String[] {"slice", "wring", "pluck", "split", "melt", "snap", "done"}) {
            sound("prep." + id);
        }
    }

    private ModSounds() {
    }

    private static SoundEvent sound(String id) {
        SoundEvent event = SoundEvent.createVariableRangeEvent(ModTemplate.id(id));
        ALL.put(id, event);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, event.getLocation(), event);
    }

    /** Loads the class, so the sounds are registered. */
    public static void init() {
    }

    /** The sound of this name ({@code craft.stir}). */
    public static SoundEvent get(String id) {
        SoundEvent event = ALL.get(id);
        if (event == null) {
            throw new IllegalArgumentException("no such sound: " + id);
        }
        return event;
    }

    public static Map<String, SoundEvent> all() {
        return java.util.Collections.unmodifiableMap(ALL);
    }
}
