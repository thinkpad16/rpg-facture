package com.example.mod_template.forge;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

import java.util.Locale;

/**
 * Pure real-life medieval blacksmithing thermodynamics, fuel values, metal forging windows,
 * blackbody glow coloring, and {@link ItemStack} temperature helpers for the RPG Forge system.
 */
public final class ForgeMetalLogic {

    public static final float AMBIENT_TEMP_C = 20.0f;
    /** Natural coal draft without pumping the bellows: warm cherry-red bed that preheats but won't reach steel forging heat. */
    public static final float NATURAL_DRAFT_TEMP_C = 520.0f;
    /** Peak incandescent forging blast achievable by steadily pumping the leather bellows. */
    public static final float MAX_BLAST_TEMP_C = 1280.0f;
    /** Bare hands suffer burn damage when grabbing or releasing metal at or above this temperature. */
    public static final float BURN_HAZARD_TEMP_C = 350.0f;
    /** Natural air cooling rate outside the forge (~15 C/sec -> stays at forging heat ~18-22s while carried in tongs!). */
    public static final float AIR_COOL_C_PER_TICK = 0.75f;
    /** Rapid submerged quenching rate in a water barrel (~170 C/sec -> cools 1100 C white-hot bar in ~6s with boiling steam!). */
    public static final float WATER_COOL_C_PER_TICK = 8.5f;
    /** Cumulative quenched heat (degrees C) needed to boil off 1 water level in the quenching barrel (~2-3 hot quenches). */
    public static final float QUENCH_EVAPORATION_THRESHOLD_C = 2200.0f;
    /** Maximum stored coal/charcoal fuel ticks inside the forge firepot (~30 minutes natural burn). */
    /** Half a stack of coal: the firepot holds {@link ForgeCoalPile#MAX_LUMPS} lumps. */
    public static final int MAX_FUEL_TICKS = ForgeCoalPile.MAX_LUMPS * ForgeCoalPile.TICKS_PER_LUMP;

    public static final String TAG_TEMP_C = "rpg_forge_temp_c";
    public static final String TAG_LAST_TICK = "rpg_forge_last_tick";

    private static final TagKey<Item> COMMON_INGOTS = TagKey.create(
        Registries.ITEM,
        ResourceLocation.fromNamespaceAndPath("c", "ingots")
    );

    public record MetalProfile(
        int minForgeTempC,
        int maxForgeTempC,
        int overheatTempC,
        float heatingRatePerTick,
        int coldRgb
    ) { }

    public enum HeatBand {
        COLD("heat.mod_template.cold", ChatFormatting.GRAY),
        WARM("heat.mod_template.warm", ChatFormatting.DARK_RED),
        RED_HOT("heat.mod_template.red_hot", ChatFormatting.RED),
        FORGING("heat.mod_template.forging", ChatFormatting.GOLD),
        OVERHEATED("heat.mod_template.overheated", ChatFormatting.YELLOW);

        private final String translationKey;
        private final ChatFormatting color;

        HeatBand(String translationKey, ChatFormatting color) {
            this.translationKey = translationKey;
            this.color = color;
        }

        public String translationKey() {
            return translationKey;
        }

        public ChatFormatting color() {
            return color;
        }
    }

    private static final MetalProfile COPPER_PROFILE = new MetalProfile(650, 950, 1085, 0.022f, 0xC8734A);
    private static final MetalProfile GOLD_PROFILE = new MetalProfile(600, 900, 1060, 0.024f, 0xE5B83B);
    private static final MetalProfile IRON_PROFILE = new MetalProfile(850, 1150, 1260, 0.017f, 0xB8C0C8);
    private static final MetalProfile NETHERITE_PROFILE = new MetalProfile(980, 1240, 1320, 0.013f, 0x4A4248);
    private static final MetalProfile SUNBRASS_PROFILE = new MetalProfile(760, 1040, 1180, 0.019f, 0xD9963A);
    private static final MetalProfile GLACITE_PROFILE = new MetalProfile(720, 980, 1140, 0.018f, 0x7CC7E8);
    private static final MetalProfile VERDANTITE_PROFILE = new MetalProfile(840, 1120, 1240, 0.016f, 0x46A874);
    private static final MetalProfile ASTRALITE_PROFILE = new MetalProfile(920, 1180, 1270, 0.014f, 0x8A63C9);
    private static final MetalProfile DRACONITE_PROFILE = new MetalProfile(1020, 1250, 1340, 0.012f, 0xB83238);
    private static final MetalProfile GENERIC_INGOT_PROFILE = new MetalProfile(820, 1120, 1250, 0.017f, 0x9AA2AC);

    private ForgeMetalLogic() { }

    /** Returns coal/charcoal fuel ticks for valid blacksmith forge fuels, or 0 if not a forge fuel. */
    public static int fuelTicksFor(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        Item item = stack.getItem();
        if (item == Items.COAL || item == Items.CHARCOAL) {
            return 2400;
        }
        if (item == Items.COAL_BLOCK) {
            return 18000;
        }
        if (item == Items.BLAZE_ROD) {
            return 4800;
        }
        return 0;
    }

    /** Returns true if the item can be ignited with (flint & steel or fire charge). */
    public static boolean isIgniter(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE));
    }

    /** Returns true if this item can be heated inside the blacksmith's forge firepot. */
    public static boolean isHeatableMetal(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return profileFor(stack) != null;
    }

    /** Resolves realistic forging temperature profile for vanilla metals, RPG ores, and modded ingots. */
    public static MetalProfile profileFor(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        Item item = stack.getItem();
        if (item == com.example.mod_template.registry.ModItems.FORGE_BLANK) {
            // a blank heats like the metal it is beaten from
            com.example.mod_template.smith.ForgeWork.Work work = com.example.mod_template.smith.ForgeWork.read(stack);
            return work == null ? IRON_PROFILE : profileFor(new ItemStack(work.metal()));
        }
        if (item == Items.IRON_INGOT || item == Items.RAW_IRON || item == Items.IRON_NUGGET || item == Items.CHAIN) {
            return IRON_PROFILE;
        }
        if (item == Items.GOLD_INGOT || item == Items.RAW_GOLD || item == Items.GOLD_NUGGET) {
            return GOLD_PROFILE;
        }
        if (item == Items.COPPER_INGOT || item == Items.RAW_COPPER) {
            return COPPER_PROFILE;
        }
        if (item == Items.NETHERITE_INGOT || item == Items.NETHERITE_SCRAP) {
            return NETHERITE_PROFILE;
        }

        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        if (key != null) {
            String path = key.getPath().toLowerCase(Locale.ROOT);
            if ("mod_template".equals(key.getNamespace())) {
                return switch (path) {
                    case "raw_sunbrass", "sunbrass_ingot" -> SUNBRASS_PROFILE;
                    case "glacite_shard", "glacite_ingot" -> GLACITE_PROFILE;
                    case "verdantite_chunk", "verdantite_ingot" -> VERDANTITE_PROFILE;
                    case "astralite_fragment", "astralite_ingot" -> ASTRALITE_PROFILE;
                    case "draconite_clump", "draconite_ingot" -> DRACONITE_PROFILE;
                    default -> null;
                };
            }
            if (stack.is(COMMON_INGOTS) || path.endsWith("_ingot") || path.startsWith("ingot_")) {
                return GENERIC_INGOT_PROFILE;
            }
        }
        return null;
    }

    /** Adds one realistic leather bellows air-blast pulse (3 steady pumps reach peak forging blast). */
    public static float pumpAirflow(float currentAirflow) {
        return Mth.clamp(currentAirflow + 0.38f, 0.0f, 1.0f);
    }

    /** Decays bellows airflow back to natural draft over ~11 seconds when pumping pauses. */
    public static float stepAirflow(float currentAirflow) {
        return Math.max(0.0f, currentAirflow - 0.0045f);
    }

    /** Computes coal fuel consumption ticks per game tick (burns faster under active bellows blast). */
    public static int fuelBurnPerTick(float airflow) {
        return 1 + Math.round(Mth.clamp(airflow, 0.0f, 1.0f) * 2.5f);
    }

    /** Target coal-bed temperature determined by ignition state and bellows airflow. */
    public static float targetHearthTemp(boolean lit, float airflow) {
        if (!lit) {
            return AMBIENT_TEMP_C;
        }
        return NATURAL_DRAFT_TEMP_C + (MAX_BLAST_TEMP_C - NATURAL_DRAFT_TEMP_C) * Mth.clamp(airflow, 0.0f, 1.0f);
    }

    /** Advances hearth coal-bed temperature by one tick using smooth real-life thermal inertia. */
    public static float stepHearthTemp(float currentTempC, boolean lit, float airflow) {
        float target = targetHearthTemp(lit, airflow);
        float delta = target - currentTempC;
        if (Math.abs(delta) < 0.1f) {
            return target;
        }
        float rate;
        if (delta > 0.0f) {
            rate = 0.014f + Mth.clamp(airflow, 0.0f, 1.0f) * 0.024f;
        } else {
            rate = lit ? 0.007f : 0.012f;
        }
        return Mth.clamp(currentTempC + delta * rate, AMBIENT_TEMP_C, MAX_BLAST_TEMP_C);
    }

    /** Advances a metal workpiece's temperature while nestled inside the forge firepot. */
    public static float stepWorkpieceTemp(float itemTempC, float hearthTempC, MetalProfile profile) {
        float rate = profile != null ? profile.heatingRatePerTick() : 0.017f;
        float delta = hearthTempC - itemTempC;
        if (Math.abs(delta) < 0.08f) {
            return hearthTempC;
        }
        float k = delta > 0.0f ? rate : 0.007f;
        return Mth.clamp(itemTempC + delta * k, AMBIENT_TEMP_C, MAX_BLAST_TEMP_C);
    }

    /** Applies realistic open-air cooling for metal held outside the forge firepot. */
    public static float coolInAir(float tempC, long elapsedTicks) {
        if (elapsedTicks <= 0L || tempC <= AMBIENT_TEMP_C) {
            return Math.max(AMBIENT_TEMP_C, tempC);
        }
        return Math.max(AMBIENT_TEMP_C, tempC - elapsedTicks * AIR_COOL_C_PER_TICK);
    }

    /** Applies rapid real-life water quenching cooling per tick for metal submerged in the Quenching Barrel. */
    public static float coolInWaterStep(float tempC) {
        if (tempC <= AMBIENT_TEMP_C) {
            return AMBIENT_TEMP_C;
        }
        return Math.max(AMBIENT_TEMP_C, tempC - WATER_COOL_C_PER_TICK);
    }

    /** Maps hearth state & temperature to 5 visual coal/light stages (0=cold .. 4=white-hot bellows blast). */
    public static int heatStageFor(boolean lit, float hearthTempC) {
        if (!lit && hearthTempC < 220.0f) {
            return 0;
        }
        if (hearthTempC < 520.0f) {
            return 1;
        }
        if (hearthTempC < 780.0f) {
            return 2;
        }
        if (hearthTempC < 1040.0f) {
            return 3;
        }
        return 4;
    }

    /** Block light level emitted by each heat stage (0 -> 6 -> 10 -> 13 -> 15). */
    public static int lightLevelForStage(int heatStage) {
        return switch (Mth.clamp(heatStage, 0, 4)) {
            case 1 -> 6;
            case 2 -> 10;
            case 3 -> 13;
            case 4 -> 15;
            default -> 0;
        };
    }

    /** Categorizes live temperature relative to a metal's forging window. */
    public static HeatBand classifyHeat(float tempC, MetalProfile profile) {
        int minForge = profile != null ? profile.minForgeTempC() : 850;
        int overheat = profile != null ? profile.overheatTempC() : 1240;
        if (tempC < 160.0f) {
            return HeatBand.COLD;
        }
        if (tempC < 480.0f) {
            return HeatBand.WARM;
        }
        if (tempC < minForge) {
            return HeatBand.RED_HOT;
        }
        if (tempC < overheat) {
            return HeatBand.FORGING;
        }
        return HeatBand.OVERHEATED;
    }

    /** Computes realistic blackbody incandescence RGB blended from cold metal color -> cherry -> orange -> white-hot. */
    public static int blackbodyRgb(int coldRgb, float tempC) {
        if (tempC <= 360.0f) {
            return coldRgb;
        }
        int cherry = 0x8F1810;
        int redOrange = 0xE64610;
        int forgeOrange = 0xFF961A;
        int whiteHot = 0xFFF5BC;

        if (tempC < 580.0f) {
            return lerpRgb(coldRgb, cherry, (tempC - 360.0f) / 220.0f);
        }
        if (tempC < 800.0f) {
            return lerpRgb(cherry, redOrange, (tempC - 580.0f) / 220.0f);
        }
        if (tempC < 1020.0f) {
            return lerpRgb(redOrange, forgeOrange, (tempC - 800.0f) / 220.0f);
        }
        return lerpRgb(forgeOrange, whiteHot, Mth.clamp((tempC - 1020.0f) / 230.0f, 0.0f, 1.0f));
    }

    private static int lerpRgb(int a, int b, float t) {
        float c = Mth.clamp(t, 0.0f, 1.0f);
        int ar = (a >>> 16) & 0xFF, ag = (a >>> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >>> 16) & 0xFF, bg = (b >>> 8) & 0xFF, bb = b & 0xFF;
        int r = Math.round(ar + (br - ar) * c);
        int g = Math.round(ag + (bg - ag) * c);
        int bl = Math.round(ab + (bb - ab) * c);
        return (r << 16) | (g << 8) | bl;
    }

    /** Writes live temperature onto an ItemStack (or clears heat tags once cooled to ambient so items restack!). */
    public static void writeStackTemperature(ItemStack stack, float tempC, long gameTime) {
        if (stack.isEmpty()) {
            return;
        }
        if (tempC <= AMBIENT_TEMP_C + 5.0f) {
            clearStackTemperature(stack);
            return;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putFloat(TAG_TEMP_C, Mth.clamp(tempC, AMBIENT_TEMP_C, MAX_BLAST_TEMP_C));
            tag.putLong(TAG_LAST_TICK, gameTime);
        });
    }

    /** Clears heat metadata so quenched or cooled ingots stack cleanly with normal ingots. */
    public static void clearStackTemperature(ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        CustomData existing = stack.get(DataComponents.CUSTOM_DATA);
        if (existing == null || !existing.contains(TAG_TEMP_C)) {
            return;
        }
        CompoundTag copy = existing.copyTag();
        copy.remove(TAG_TEMP_C);
        copy.remove(TAG_LAST_TICK);
        if (copy.isEmpty()) {
            stack.remove(DataComponents.CUSTOM_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(copy));
        }
    }

    /** Reads live temperature from an ItemStack with lazy open-air cooling relative to {@code gameTime}. */
    public static float readStackTemperature(ItemStack stack, long gameTime) {
        if (stack.isEmpty()) {
            return AMBIENT_TEMP_C;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(TAG_TEMP_C)) {
            return AMBIENT_TEMP_C;
        }
        CompoundTag tag = data.copyTag();
        float stored = tag.getFloat(TAG_TEMP_C);
        long lastTick = tag.getLong(TAG_LAST_TICK);
        if (gameTime > 0L && lastTick > 0L && gameTime > lastTick) {
            return coolInAir(stored, gameTime - lastTick);
        }
        return Math.max(AMBIENT_TEMP_C, stored);
    }

    /** Pure 3x3x2 multi-block forge cell coordinate calculation matching blockstate Y rotations (SOUTH=0..EAST=270). */
    public static BlockPos hearthPartPos(BlockPos origin, Direction facing, int ix, int iy, int iz) {
        return origin
            .relative(facing.getCounterClockWise(), ix)
            .above(iy)
            .relative(facing, iz);
    }

    /** Pure inverse coordinate mapping from any 3x3x2 forge cell back to its {@code (0,0,0)} controller origin. */
    public static BlockPos hearthOriginFrom(BlockPos partPos, Direction facing, int ix, int iy, int iz) {
        return partPos
            .relative(facing.getClockWise(), ix)
            .below(iy)
            .relative(facing.getOpposite(), iz);
    }
}
