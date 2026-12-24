package com.example.mod_template.craft;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;

/**
 * The signature on things that stack: a ★★★★ potion or dish names its maker. Every signature equals every other one, so
 * the same brew or dish of two makers goes into one stack; the stack shows the name it already had. (Gear does not stack
 * and is signed by {@link Maker}.)
 */
public record MadeBy(String name) {

    /** Never {@code cacheEncoding()}: the cache looks values up by equality and would send another maker's name. */
    public static final DataComponentType<MadeBy> TYPE = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
        ModTemplate.id("made_by"), DataComponentType.<MadeBy>builder()
            .persistent(Codec.STRING.xmap(MadeBy::new, MadeBy::name))
            .networkSynchronized(ByteBufCodecs.STRING_UTF8.map(MadeBy::new, MadeBy::name))
            .build());

    /** Loads the class, so the component is registered while the registries are open. */
    public static void init() {
    }

    public static void sign(ItemStack stack, String name) {
        if (!stack.isEmpty() && name != null && !name.isEmpty()) {
            stack.set(TYPE, new MadeBy(name));
        }
    }

    /** The maker's name, empty when nobody signed it. */
    public static String nameOf(ItemStack stack) {
        return Maker.name(signatureOf(stack));
    }

    /** The name with the master's brand ({@link Maker#signature}). */
    static String signatureOf(ItemStack stack) {
        MadeBy by = stack.get(TYPE);
        return by == null ? "" : by.name();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof MadeBy;
    }

    @Override
    public int hashCode() {
        return 1;
    }
}
