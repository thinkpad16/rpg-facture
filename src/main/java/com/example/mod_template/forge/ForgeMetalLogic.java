package com.example.mod_template.forge;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import java.util.Locale;

/**
 * Pure real-life medieval blacksmithing thermodynamics, fuel values, metal forging windows,
 * blackbody glow coloring, and {@link ItemStack} temperature helpers for the RPG Forge system.
 */
public final class ForgeMetalLogic {

    public static final float AMBIENT_TEMP_C = 20.0f;
    /** Natural coal draft without pumping the bellows: warm cherry-red bed that preheats but won't reach steel forging heat. */
    public static final float NATURAL_DRAFT_TEMP_C = 520.0f;
    /** Peak incandescent forging blast achievable by pumping bellows on coal; infused flames reach {@link #MAX_INFUSED_TEMP_C}. */
    public static final float MAX_BLAST_TEMP_C = 1280.0f;
    public static final float MAX_INFUSED_TEMP_C = 1880.0f;
    /** Maximum working proximity (blocks) for interacting with blacksmith stations &amp; active minigames. */
    public static final double STATION_REACH = 3.1;
    public static final double STATION_REACH_SQR = STATION_REACH * STATION_REACH;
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
    public static final String TAG_FLAME = "rpg_forge_flame";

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

    // Every overheatTempC sits strictly below MAX_BLAST_TEMP_C (1280) so over-pumping the bellows can scorch any blank.
    private static final MetalProfile COPPER_PROFILE = new MetalProfile(650, 950, 1060, 0.022f, 0xC8734A);
    private static final MetalProfile GOLD_PROFILE = new MetalProfile(600, 900, 1030, 0.024f, 0xE5B83B);
    private static final MetalProfile IRON_PROFILE = new MetalProfile(850, 1130, 1210, 0.017f, 0xB8C0C8);
    private static final MetalProfile NETHERITE_PROFILE = new MetalProfile(980, 1200, 1255, 0.013f, 0x4A4248);
    private static final MetalProfile SUNBRASS_PROFILE = new MetalProfile(760, 1040, 1160, 0.019f, 0xD9963A);
    private static final MetalProfile GLACITE_PROFILE = new MetalProfile(720, 980, 1120, 0.018f, 0x7CC7E8);
    private static final MetalProfile VERDANTITE_PROFILE = new MetalProfile(840, 1120, 1215, 0.016f, 0x46A874);
    private static final MetalProfile ASTRALITE_PROFILE = new MetalProfile(920, 1170, 1235, 0.014f, 0x8A63C9);
    private static final MetalProfile DRACONITE_PROFILE = new MetalProfile(1020, 1220, 1265, 0.012f, 0xB83238);
    private static final MetalProfile GENERIC_INGOT_PROFILE = new MetalProfile(820, 1120, 1215, 0.017f, 0x9AA2AC);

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

    /**
     * Returns true if this item is a cast metal ingot (vanilla, RPG miner, or modded {@code c:ingots} / {@code *_ingot})
     * that can be stacked neatly on the floor as a 3D {@link IngotPileBlock}.
     */
    public static boolean isPlaceableIngot(ItemStack stack) {
        if (stack.isEmpty() || stack.has(DataComponents.FOOD) || stack.isDamageableItem()) {
            return false;
        }
        Item item = stack.getItem();
        if (item instanceof BlockItem || item == com.example.mod_template.registry.ModItems.FORGE_BLANK) {
            return false;
        }
        if (item == Items.IRON_INGOT || item == Items.GOLD_INGOT
            || item == Items.COPPER_INGOT || item == Items.NETHERITE_INGOT) {
            return true;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        if (key == null) {
            return false;
        }
        String path = key.getPath().toLowerCase(Locale.ROOT);
        return stack.is(COMMON_INGOTS) || path.endsWith("_ingot") || path.startsWith("ingot_");
    }

    /** Scaled bare-hand burn damage when grabbing red-hot metal (5.0 dmg at 350°C up to 14.0 dmg at 1100°C+). */
    public static float bareHandBurnDamage(float tempC) {
        if (tempC < BURN_HAZARD_TEMP_C) {
            return 0.0f;
        }
        float t = Mth.clamp((tempC - BURN_HAZARD_TEMP_C) / 750.0f, 0.0f, 1.0f);
        return Mth.lerp(t, 5.0f, 14.0f);
    }

    /** Fire ignition duration in seconds when seared bare-handed (2s at 350°C up to 6s at 1100°C+). */
    public static int bareHandIgniteSeconds(float tempC) {
        if (tempC < BURN_HAZARD_TEMP_C) {
            return 0;
        }
        float t = Mth.clamp((tempC - BURN_HAZARD_TEMP_C) / 750.0f, 0.0f, 1.0f);
        return 2 + Math.round(t * 4.0f);
    }

    /** Applies severe scaled bare-hand burn damage, ignition, sound, particles, and actionbar warning (no-op in Creative). */
    public static void burnBareHand(Player player, Level level, BlockPos soundPos, float tempC) {
        burnBareHand(player, level, soundPos, tempC, 1.0f);
    }

    /** Applies scaled bare-hand burn damage with {@code scale} (e.g. {@code 0.6f} for continuous holding ticks). */
    public static void burnBareHand(Player player, Level level, BlockPos soundPos, float tempC, float scale) {
        if (tempC < BURN_HAZARD_TEMP_C || player.getAbilities().instabuild || player.isSpectator()) {
            return;
        }
        float dmg = Math.max(2.5f, bareHandBurnDamage(tempC) * scale);
        int fireSec = Math.max(2, Math.round(bareHandIgniteSeconds(tempC) * Math.min(1.0f, scale + 0.25f)));
        if (scale >= 1.0f) {
            player.invulnerableTime = 0;
        }
        player.hurt(level.damageSources().onFire(), dmg);
        player.igniteForSeconds(fireSec);
        level.playSound(null, soundPos, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.85f, 1.25f);
        level.playSound(null, soundPos, SoundEvents.PLAYER_HURT_ON_FIRE, SoundSource.PLAYERS, 0.75f, 0.95f);
        if (level instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getEyeY() - 0.35, player.getZ(),
                8, 0.20, 0.14, 0.20, 0.025);
            sl.sendParticles(ParticleTypes.FLAME, player.getX(), player.getEyeY() - 0.35, player.getZ(),
                6, 0.18, 0.12, 0.18, 0.03);
        }
        player.displayClientMessage(
            Component.translatable("message.mod_template.forge.burn_bare_hand", Math.round(tempC))
                .withStyle(ChatFormatting.RED),
            true
        );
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
            if ("eternal_starlight".equals(key.getNamespace())) {
                if (path.equals("starlit_diamond") || path.equals("malarite") || path.equals("glacite_shard")) {
                    return path.equals("glacite_shard") ? GLACITE_PROFILE : ASTRALITE_PROFILE;
                }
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
        return targetHearthTemp(lit, airflow, ForgeFlame.COAL);
    }

    /** Target firepot temperature determined by ignition state, bellows airflow, and active elemental flame bed. */
    public static float targetHearthTemp(boolean lit, float airflow, ForgeFlame flame) {
        if (!lit) {
            return AMBIENT_TEMP_C;
        }
        ForgeFlame f = flame != null ? flame : ForgeFlame.COAL;
        return f.naturalDraftTempC() + (f.maxBlastTempC() - f.naturalDraftTempC()) * Mth.clamp(airflow, 0.0f, 1.0f);
    }

    /** Advances hearth coal-bed temperature by one tick using smooth real-life thermal inertia. */
    public static float stepHearthTemp(float currentTempC, boolean lit, float airflow) {
        return stepHearthTemp(currentTempC, lit, airflow, ForgeFlame.COAL);
    }

    /** Advances hearth firepot temperature using the active elemental flame bed's max blast range. */
    public static float stepHearthTemp(float currentTempC, boolean lit, float airflow, ForgeFlame flame) {
        float target = targetHearthTemp(lit, airflow, flame);
        float delta = target - currentTempC;
        if (Math.abs(delta) < 0.1f) {
            return target;
        }
        float rate;
        if (delta > 0.0f) {
            rate = 0.015f + Mth.clamp(airflow, 0.0f, 1.0f) * 0.026f;
        } else {
            rate = lit ? 0.007f : 0.012f;
        }
        float ceiling = flame != null ? Math.max(MAX_BLAST_TEMP_C, flame.maxBlastTempC()) : MAX_BLAST_TEMP_C;
        return Mth.clamp(currentTempC + delta * rate, AMBIENT_TEMP_C, ceiling);
    }

    /** Advances a metal workpiece's temperature while nestled inside the forge firepot. */
    public static float stepWorkpieceTemp(float itemTempC, float hearthTempC, MetalProfile profile) {
        return stepWorkpieceTemp(itemTempC, hearthTempC, profile, MAX_BLAST_TEMP_C);
    }

    /** Advances a metal workpiece's temperature up to {@code ceilingC} (raised when heating on infused flames). */
    public static float stepWorkpieceTemp(float itemTempC, float hearthTempC, MetalProfile profile, float ceilingC) {
        float rate = profile != null ? profile.heatingRatePerTick() : 0.017f;
        float delta = hearthTempC - itemTempC;
        if (Math.abs(delta) < 0.08f) {
            return Math.min(hearthTempC, ceilingC);
        }
        float k = delta > 0.0f ? rate : 0.007f;
        return Mth.clamp(itemTempC + delta * k, AMBIENT_TEMP_C, Math.max(MAX_BLAST_TEMP_C, ceilingC));
    }

    /** Stamps the elemental hearth flame this metal/blank was last infused in (persisted alongside heat). */
    public static void writeStackFlame(ItemStack stack, ForgeFlame flame) {
        if (stack.isEmpty() || flame == null) {
            return;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(TAG_FLAME, flame.id()));
    }

    /** Reads the elemental hearth flame last infused into this stack (defaults to {@link ForgeFlame#COAL}). */
    public static ForgeFlame readStackFlame(ItemStack stack) {
        if (stack.isEmpty()) {
            return ForgeFlame.COAL;
        }
        CustomData d = stack.get(DataComponents.CUSTOM_DATA);
        return d == null || !d.contains(TAG_FLAME) ? ForgeFlame.COAL : ForgeFlame.byId(d.copyTag().getInt(TAG_FLAME));
    }

    /** Midpoint of the metal's ideal forging window. */
    public static float idealForgeTemp(MetalProfile profile) {
        return profile == null ? 1000.0f : (profile.minForgeTempC() + profile.maxForgeTempC()) * 0.5f;
    }

    /** Per-tick scorch accumulation while a blank sits above {@link MetalProfile#overheatTempC()}. */
    public static float scorchDeltaPerTick(float tempC, MetalProfile profile, float resistFactor) {
        return profile == null ? 0.0f : scorchDeltaPerTick(tempC, profile.overheatTempC(), resistFactor);
    }

    /** Per-tick scorch accumulation above an explicit (possibly flame-shifted) overheat threshold. */
    public static float scorchDeltaPerTick(float tempC, float overheatTempC, float resistFactor) {
        if (tempC <= overheatTempC || resistFactor <= 0.0f) {
            return 0.0f;
        }
        float excess = tempC - overheatTempC;
        return (0.0012f + 0.00009f * excess) * resistFactor;
    }

    /** Advances a blank's accumulated scorch (0..1) by one tick in the hearth. */
    public static float scorchStep(float currentScorch, float tempC, MetalProfile profile, float resistFactor) {
        return Mth.clamp(currentScorch + scorchDeltaPerTick(tempC, profile, resistFactor), 0.0f, 1.0f);
    }

    /** Applies realistic open-air cooling for metal held outside the forge firepot. */
    public static float coolInAir(float tempC, long elapsedTicks) {
        return coolInAir(tempC, elapsedTicks, AIR_COOL_C_PER_TICK);
    }

    /** Applies open-air cooling at a custom rate (used on the anvil under {@code forge_mastery}). */
    public static float coolInAir(float tempC, long elapsedTicks, float coolPerTick) {
        if (elapsedTicks <= 0L || tempC <= AMBIENT_TEMP_C || coolPerTick <= 0.0f) {
            return Math.max(AMBIENT_TEMP_C, tempC);
        }
        return Math.max(AMBIENT_TEMP_C, tempC - elapsedTicks * coolPerTick);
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
        if (tempC <= 260.0f) {
            return coldRgb;
        }
        int dullRed = 0x7E160E;
        int cherry = 0xB8180E;
        int redOrange = 0xED3E0E;
        int forgeOrange = 0xFF9216;
        int whiteHot = 0xFFF6C4;

        if (tempC < 400.0f) {
            return lerpRgb(coldRgb, dullRed, (tempC - 260.0f) / 140.0f * 0.62f);
        }
        if (tempC < 580.0f) {
            return lerpRgb(lerpRgb(coldRgb, dullRed, 0.62f), cherry, (tempC - 400.0f) / 180.0f);
        }
        if (tempC < 780.0f) {
            return lerpRgb(cherry, redOrange, (tempC - 580.0f) / 200.0f);
        }
        if (tempC < 1000.0f) {
            return lerpRgb(redOrange, forgeOrange, (tempC - 780.0f) / 220.0f);
        }
        return lerpRgb(forgeOrange, whiteHot, Mth.clamp((tempC - 1000.0f) / 240.0f, 0.0f, 1.0f));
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
            tag.putFloat(TAG_TEMP_C, Mth.clamp(tempC, AMBIENT_TEMP_C, MAX_INFUSED_TEMP_C));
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
        copy.remove(TAG_FLAME);
        if (copy.isEmpty()) {
            stack.remove(DataComponents.CUSTOM_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(copy));
        }
    }

    /** Reads live temperature from an ItemStack with lazy open-air cooling relative to {@code gameTime}. */
    public static float readStackTemperature(ItemStack stack, long gameTime) {
        return readStackTemperature(stack, gameTime, AIR_COOL_C_PER_TICK);
    }

    /** Reads live temperature using a custom cooling rate per tick (e.g. during buffered forging). */
    public static float readStackTemperature(ItemStack stack, long gameTime, float coolPerTick) {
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
            return coolInAir(stored, gameTime - lastTick, coolPerTick);
        }
        return Math.max(AMBIENT_TEMP_C, stored);
    }

    /** Returns true when {@code player}'s eyes are within {@code STATION_REACH + extra} blocks of {@code pos}'s center. */
    public static boolean isWithinReach(Player player, BlockPos pos, double extra) {
        double max = STATION_REACH + Math.max(0.0, extra);
        return player.getEyePosition().distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= max * max;
    }

    /**
     * Returns true when {@code player}'s eyes are within {@code STATION_REACH + extra} blocks of the exact clicked
     * surface point OR cell center (fair for deep multi-block stations like the 3×3×2 Forge Hearth &amp; 2-block Anvil).
     */
    public static boolean isWithinReach(Player player, net.minecraft.world.phys.BlockHitResult hit, double extra) {
        double max = STATION_REACH + Math.max(0.0, extra);
        double maxSqr = max * max;
        net.minecraft.world.phys.Vec3 eye = player.getEyePosition();
        BlockPos pos = hit.getBlockPos();
        return eye.distanceToSqr(hit.getLocation()) <= maxSqr
            || eye.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= maxSqr;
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
