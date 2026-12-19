package com.example.mod_template.cook;

import com.example.mod_template.farmer.CropQuality;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.tend1tnuy.florafare.api.FlorafareEvents;
import net.tend1tnuy.florafare.component.ActiveFoodBuff;
import net.tend1tnuy.florafare.component.PlayerFoodComponent;
import net.tend1tnuy.florafare.food.FoodBuffData;
import net.tend1tnuy.florafare.food.FoodSynergyData;
import net.tend1tnuy.florafare.food.FoodSynergyManager;
import org.jetbrains.annotations.Nullable;

/**
 * The cook's table perks on FloraFare's «full meal» synergies (main + side + finish):
 * <ul>
 * <li>«Лицарський бенкет» ({@code knights_banquet}) — all three dishes cooked by one cook with the perk, each ★★★ or
 * better: the synergy's attributes (and health bonus) are +25 % stronger;</li>
 * <li>«Застільна пісня» ({@code table_song}) — all three cooked by one cook with the perk: the synergy lasts +25 %
 * longer.</li>
 * </ul>
 * Dishes carry their cook's name ({@link #markCook}); when FloraFare grants a buff for an eaten dish we remember who
 * cooked it and with how many stars, and {@code FloraFareSynergyMixin} asks {@link #attributePercent} /
 * {@link #durationPercent} when a synergy is applied. The memory is in-game only (it is lost on relog or restart: the
 * synergy then runs without the bonus until the dishes are eaten again).
 */
public final class MealSynergy {

    public static final String KEY = "mod_template_cook";
    public static final String KNIGHTS_BANQUET = "knights_banquet";
    public static final String TABLE_SONG = "table_song";
    public static final int KNIGHTS_PERCENT = 25;
    public static final int SONG_PERCENT = 25;
    public static final int KNIGHTS_MIN_STARS = 3;

    private record Mark(String cook, int stars) {
    }

    /** The cook and stars of every active FloraFare buff (by the buff object; gone with it). */
    private static final Map<ActiveFoodBuff, Mark> MARKS = Collections.synchronizedMap(new WeakHashMap<>());

    private MealSynergy() {
    }

    /** Signs a dish with its cook's name, only for cooks with one of the two perks (so other dishes still stack). */
    public static void markCook(ItemStack dish, @Nullable ServerPlayer cook) {
        if (cook == null || dish.isEmpty()) {
            return;
        }
        if (CookRules.rank(cook, KNIGHTS_BANQUET) <= 0 && CookRules.rank(cook, TABLE_SONG) <= 0) {
            return;
        }
        String name = cook.getGameProfile().getName();
        CustomData.update(DataComponents.CUSTOM_DATA, dish, tag -> tag.putString(KEY, name));
    }

    public static String cookOf(ItemStack dish) {
        CustomData data = dish.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return "";
        }
        CompoundTag tag = data.copyTag();
        return tag.getString(KEY);
    }

    /** Hooks FloraFare's "buff applied" event; call once at startup (does nothing without FloraFare). */
    public static void init() {
        if (FabricLoader.getInstance().isModLoaded("florafare")) {
            Hook.register();
        }
    }

    /** Kept apart so that FloraFare classes are only touched when it is there. */
    private static final class Hook {
        static void register() {
            FlorafareEvents.BUFF_APPLIED.register((Player player, ItemStack stack, ActiveFoodBuff buff) -> {
                if (buff.isSynergy()) {
                    return;
                }
                String cook = cookOf(stack);
                if (cook.isEmpty()) {
                    MARKS.remove(buff);
                } else {
                    MARKS.put(buff, new Mark(cook, CropQuality.readFromStack(stack).level()));
                }
            });
        }
    }

    /** Extra attribute strength in % for this synergy of this player (0 when the perk does not apply). */
    public static int attributePercent(@Nullable Player player, ActiveFoodBuff synergyBuff) {
        if (!(player instanceof ServerPlayer sp) || !synergyBuff.isSynergy()) {
            return 0;
        }
        FoodSynergyData data = FoodSynergyManager.getSynergy(synergyBuff.getTarget());
        return data == null ? 0 : perkPercent(sp, data, KNIGHTS_BANQUET, KNIGHTS_PERCENT, KNIGHTS_MIN_STARS);
    }

    /** Extra duration in % for this synergy of this player. */
    public static int durationPercent(@Nullable Player player, FoodSynergyData data) {
        return player instanceof ServerPlayer sp ? perkPercent(sp, data, TABLE_SONG, SONG_PERCENT, 0) : 0;
    }

    private static int perkPercent(ServerPlayer player, FoodSynergyData data, String perk, int percent, int minStars) {
        if (data.requirements().isEmpty()) {
            return 0;
        }
        PlayerFoodComponent food = componentOf(player);
        if (food == null) {
            return 0;
        }
        List<ActiveFoodBuff> buffs;
        synchronized (MARKS) {
            buffs = new ArrayList<>(food.getActiveBuffs());
            String cook = null;
            for (String req : data.requirements()) {
                String found = null;
                for (ActiveFoodBuff b : buffs) {
                    Mark m = MARKS.get(b);
                    if (m == null || m.stars() < minStars || !PlayerFoodComponent.satisfiesRequirement(b, req)) {
                        continue;
                    }
                    if (cook == null || cook.equals(m.cook())) {
                        found = m.cook();
                        break;
                    }
                }
                if (found == null) {
                    return 0;
                }
                cook = found;
            }
            ServerPlayer chef = cook == null || player.getServer() == null ? null
                : player.getServer().getPlayerList().getPlayerByName(cook);
            return chef != null && CookRules.rank(chef, perk) > 0 ? percent : 0;
        }
    }

    @Nullable
    private static PlayerFoodComponent componentOf(ServerPlayer player) {
        return player instanceof net.tend1tnuy.florafare.component.IFoodComponentProvider p ? p.florafare$getFoodComponent() : null;
    }

    /** The synergy's buff with attributes and health bonus scaled by percent (the original when percent is 0). */
    public static FoodBuffData scaleAttributes(FoodBuffData base, int percent) {
        if (percent <= 0 || base == null) {
            return base;
        }
        double k = 1 + percent / 100.0;
        List<FoodBuffData.AttributeData> attrs = new ArrayList<>();
        for (FoodBuffData.AttributeData a : base.attributes()) {
            attrs.add(new FoodBuffData.AttributeData(a.attributeId(), a.amount() * k, a.operation()));
        }
        return new FoodBuffData(base.target(), base.duration(), base.nutrition(), base.saturation(),
            base.healthBonus() * k, base.effects(), attrs, base.priority(), base.alwaysEdible(), base.aftermath());
    }
}
