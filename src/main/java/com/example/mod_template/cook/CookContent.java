package com.example.mod_template.cook;

import com.example.mod_template.ModTemplate;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** The cook's registrations: the effect «Натхнення» and the attachments. */
public final class CookContent {

    /** «Натхнення» (perk «Гостинність»): +{@value #INSPIRED_PERCENT}% experience of every profession while it lasts. */
    public static final int INSPIRED_PERCENT = 10;

    public static final Holder<MobEffect> INSPIRED = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
        ModTemplate.id("inspired"), new MobEffect(MobEffectCategory.BENEFICIAL, 0xF2C14E) {
        });

    private CookContent() {
    }

    public static void init() {
        Seasoning.init();
        DishMarks.init();
        StationHand.init();
        ExtraStations.init();
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("brewinandchewin")) {
            KegCooking.init(); // the saved brews must be known before the first keg loads
        }
    }
}
