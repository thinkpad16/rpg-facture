package com.example.mod_template.client.smith;

import com.example.mod_template.jeweler.CutGemItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Compact, solid 3D shapes for the forge's ingots and raw materials (matching {@link ForgePixels#drawBar}'s bevelled,
 * medieval RPG style):
 * <ul>
 *   <li><b>Ingots:</b> vanilla iron, gold, copper and netherite each have subtle authentic cast-bar details; the five
 *       miner's metals (sunbrass, glacite, verdantite, astralite, draconite) each have a strongly distinct thematic
 *       silhouette and inlaid detail whose runes/cores blaze brighter when heated.</li>
 *   <li><b>Raw ores &amp; crystals:</b> vanilla raw iron, raw gold, raw copper, coal, charcoal and flint each have a
 *       distinct silhouette; the five miner's raw ores (raw sunbrass, glacite shard, verdantite chunk, astralite
 *       fragment, draconite clump) have strongly distinct shapes matching their icons and lore.</li>
 *   <li><b>Gems, scrap, nuggets &amp; chain:</b> 8-sided cut gemstones, layered netherite scrap plates, metallic
 *       nuggets and interlocking chain links.</li>
 * </ul>
 *
 * <p>Every shape sits flush on {@code y = 0}, centred on {@code (0, 0)}, uses strictly non-degenerate outward-wound
 * quads with unit normals (safe under Iris/Sodium shaders), glows across the full blackbody curve when heated
 * ({@code temp > 260}), and draws as a single-shell translucent tinted ghost when {@code alpha < 1}.
 */
public final class ForgeShapes {

    public enum Kind {
        /** Ingots (rendered via {@link #drawBar}). */
        BAR,
        /** Chunky raw ore lumps, coal, flint. */
        RAW_ORE,
        /** Tapered crystal shards and RPG forgotten upgrade crystal spires. */
        CRYSTAL,
        /** Faceted cut gemstones, miner cores and RPG Series upgrade crystals. */
        GEM,
        /** Layered dark metal scrap plates (netherite scrap). */
        SCRAP,
        /** Small compact metallic nuggets. */
        NUGGET,
        /** Interlocking forged chain links. */
        CHAIN,
        /** Everything else (drawn as an extruded pixel slab via {@link ForgePixels#draw} or its block model). */
        NONE
    }

    private static final TagKey<Item> RAW_MATERIALS = cTag("raw_materials");
    private static final TagKey<Item> NUGGETS = cTag("nuggets");
    private static final TagKey<Item> GEMS = cTag("gems");

    /** Unit-circle octagon vertices (CCW from +Y, flat edges parallel to X and Z). */
    private static final float[] OCT_X = new float[8];
    private static final float[] OCT_Z = new float[8];
    /** Three convex non-degenerate quads covering any 8-vertex CCW convex ring. */
    private static final int[][] OCT_STRIPS = {{0, 1, 2, 3}, {0, 3, 4, 7}, {7, 4, 5, 6}};

    static {
        for (int i = 0; i < 8; i++) {
            double ang = (i + 0.5) * (Math.PI / 4.0);
            OCT_X[i] = (float) Math.cos(ang);
            OCT_Z[i] = (float) -Math.sin(ang);
        }
    }

    private static final Map<Item, int[]> PALETTES = new HashMap<>();

    private ForgeShapes() {
    }

    private static TagKey<Item> cTag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", path));
    }

    /** Classifies a non-piece item stack into its 3D forge material shape, or {@link Kind#NONE}. */
    public static Kind kindOf(ItemStack stack) {
        if (stack.isEmpty() || stack.has(DataComponents.FOOD) || ForgeVisuals.isPiece(stack)) {
            return Kind.NONE;
        }
        Item item = stack.getItem();
        if (ForgeVisuals.isBar(stack)) {
            return Kind.BAR;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        String ns = key.getNamespace().toLowerCase(Locale.ROOT);
        String path = key.getPath().toLowerCase(Locale.ROOT);

        if (item == Items.NETHERITE_SCRAP || path.endsWith("_scrap")) {
            return Kind.SCRAP;
        }
        if (item == Items.IRON_NUGGET || item == Items.GOLD_NUGGET || stack.is(NUGGETS)
            || path.endsWith("_nugget") || path.startsWith("nugget_")) {
            return Kind.NUGGET;
        }
        if (item == Items.CHAIN || ("loot_n_explore".equals(ns) && path.equals("frozen_chain"))) {
            return Kind.CHAIN;
        }
        if (item instanceof BlockItem) {
            return Kind.NONE;
        }
        if ("mod_template".equals(ns)) {
            return switch (path) {
                case "raw_sunbrass", "verdantite_chunk", "draconite_clump" -> Kind.RAW_ORE;
                case "glacite_shard", "astralite_fragment" -> Kind.CRYSTAL;
                case "sunbrass_core", "glacite_heart", "verdantite_gem",
                    "astralite_singularity", "draconite_ruby" -> Kind.GEM;
                default -> item instanceof CutGemItem ? Kind.GEM : Kind.NONE;
            };
        }
        if (item instanceof CutGemItem) {
            return Kind.GEM;
        }
        if (item == Items.RAW_IRON || item == Items.RAW_GOLD || item == Items.RAW_COPPER
            || item == Items.COAL || item == Items.CHARCOAL || item == Items.FLINT
            || stack.is(RAW_MATERIALS) || path.startsWith("raw_") || path.endsWith("_raw_ore")) {
            return Kind.RAW_ORE;
        }
        if (path.endsWith("_forgotten_upgrade_crystal")) {
            return Kind.CRYSTAL;
        }
        if (path.endsWith("_upgrade_crystal")) {
            return Kind.GEM;
        }
        if (item == Items.AMETHYST_SHARD || item == Items.QUARTZ || item == Items.PRISMARINE_SHARD
            || item == Items.PRISMARINE_CRYSTALS || item == Items.ECHO_SHARD
            || path.equals("charged_amethyst") || path.endsWith("_shard")
            || path.endsWith("_crystal") || path.endsWith("_crystals")) {
            return Kind.CRYSTAL;
        }
        if (item == Items.DIAMOND || item == Items.EMERALD || item == Items.LAPIS_LAZULI
            || stack.is(GEMS) || path.endsWith("_gem")) {
            return Kind.GEM;
        }
        if (("jewelry".equals(ns) || "additional_rpg_jewelry".equals(ns))
            && (path.equals("ruby") || path.equals("sapphire") || path.equals("citrine")
                || path.equals("jade") || path.equals("tanzanite") || path.equals("topaz")
                || path.equals("aquamarine") || path.equals("malachite"))) {
            return Kind.GEM;
        }
        return Kind.NONE;
    }

    /** Clears cached sprite-sampled colours. */
    public static void clearCache() {
        PALETTES.clear();
    }

    /**
     * Stacking height multiplier relative to the standard bar height ({@code size * 0.15f}) so taller and flatter
     * ingots rest flush on top of one another in pyramids and cross-stacks.
     */
    public static float barHeightRatio(Item item) {
        if (item == Items.COPPER_INGOT) {
            return 0.88f;
        }
        if (item == Items.GOLD_INGOT) {
            return 1.08f;
        }
        if (item == Items.NETHERITE_INGOT) {
            return 1.12f;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        if ("mod_template".equals(key.getNamespace())) {
            return switch (key.getPath()) {
                case "sunbrass_ingot" -> 1.06f;
                case "glacite_ingot" -> 1.10f;
                case "verdantite_ingot" -> 1.04f;
                case "astralite_ingot" -> 1.08f;
                case "draconite_ingot" -> 1.16f;
                default -> 1.0f;
            };
        }
        return 1.0f;
    }

    /**
     * Nominal base width multiplier relative to the standard bar width ({@code size * 0.30f}) so forge tongs grip
     * every ingot snugly between the open jaw walls without floating or clipping through them.
     */
    public static float barWidthRatio(Item item) {
        if (item == Items.GOLD_INGOT) {
            return 0.95f;
        }
        if (item == Items.COPPER_INGOT) {
            return 1.08f;
        }
        if (item == Items.NETHERITE_INGOT) {
            return 1.04f;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        if ("mod_template".equals(key.getNamespace())) {
            return switch (key.getPath()) {
                case "sunbrass_ingot" -> 1.08f;
                case "glacite_ingot" -> 0.98f;
                case "verdantite_ingot" -> 1.02f;
                case "astralite_ingot" -> 0.88f;
                case "draconite_ingot" -> 1.06f;
                default -> 1.0f;
            };
        }
        return 1.0f;
    }

    /**
     * Draws {@code stack}'s 3D shape standing on {@code y = 0}, returning {@code true} if handled.
     * Pass {@code alpha < 1} to render a glowing translucent ghost tinted toward {@code tint}.
     */
    public static boolean draw(PoseStack pose, MultiBufferSource buffers, ItemStack stack, Kind kind,
                               float size, float temp, int light, float alpha, int tint) {
        if (kind == Kind.NONE) {
            return false;
        }
        Item item = stack.getItem();
        if (kind == Kind.BAR) {
            drawBar(pose, buffers, item, size * 0.62f, size * 0.30f, size * 0.15f, temp, light, alpha, tint);
            return true;
        }
        boolean ghost = alpha < 0.999f;
        int a = Mth.clamp(Math.round(alpha * 255f), 0, 255);
        VertexConsumer vc = buffers.getBuffer(ghost
            ? RenderType.entityTranslucentCull(ForgePixels.WHITE)
            : RenderType.entityCutoutNoCull(ForgePixels.WHITE));
        int[] pal = palette(item, kind);
        switch (kind) {
            case RAW_ORE -> drawOre(pose, vc, item, size, pal, temp, light, ghost, a, tint);
            case CRYSTAL -> drawCrystalDispatch(pose, vc, item, size, pal, temp, light, ghost, a, tint);
            case GEM -> drawGem(pose, vc, size, pal, item == Items.EMERALD, temp, light, ghost, a, tint);
            case SCRAP -> drawScrap(pose, vc, size, pal, temp, light, ghost, a, tint);
            case NUGGET -> drawNugget(pose, vc, size, pal, temp, light, ghost, a, tint);
            case CHAIN -> drawChain(pose, vc, size, pal, temp, light, ghost, a, tint);
            default -> {
                return false;
            }
        }
        return true;
    }

    /**
     * Draws an ingot bar of nominal dimensions {@code (len, wid, hgt)} (length along {@code Z}, resting on {@code y = 0}).
     * Vanilla metals get subtle distinctive cast silhouettes; the 5 miner's metals get strongly distinct thematic forms;
     * any other modded ingot uses the classic {@link ForgePixels#drawBar}.
     */
    public static void drawBar(PoseStack pose, MultiBufferSource buffers, Item item,
                               float len, float wid, float hgt, float temp, int light, float alpha, int tint) {
        boolean ghost = alpha < 0.999f;
        int a = Mth.clamp(Math.round(alpha * 255f), 0, 255);
        VertexConsumer vc = buffers.getBuffer(ghost
            ? RenderType.entityTranslucentCull(ForgePixels.WHITE)
            : RenderType.entityCutoutNoCull(ForgePixels.WHITE));

        if (item == Items.IRON_INGOT) {
            drawIronBar(pose, vc, item, len, wid, hgt, temp, light, ghost, a, tint);
            return;
        }
        if (item == Items.GOLD_INGOT) {
            drawGoldBar(pose, vc, item, len, wid, hgt, temp, light, ghost, a, tint);
            return;
        }
        if (item == Items.COPPER_INGOT) {
            drawCopperBar(pose, vc, item, len, wid, hgt, temp, light, ghost, a, tint);
            return;
        }
        if (item == Items.NETHERITE_INGOT) {
            drawNetheriteBar(pose, vc, item, len, wid, hgt, temp, light, ghost, a, tint);
            return;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        if ("mod_template".equals(key.getNamespace())) {
            switch (key.getPath()) {
                case "sunbrass_ingot" -> {
                    drawSunbrassBar(pose, vc, len, wid, hgt, temp, light, ghost, a, tint);
                    return;
                }
                case "glacite_ingot" -> {
                    drawGlaciteBar(pose, vc, len, wid, hgt, temp, light, ghost, a, tint);
                    return;
                }
                case "verdantite_ingot" -> {
                    drawVerdantiteBar(pose, vc, len, wid, hgt, temp, light, ghost, a, tint);
                    return;
                }
                case "astralite_ingot" -> {
                    drawAstraliteBar(pose, vc, len, wid, hgt, temp, light, ghost, a, tint);
                    return;
                }
                case "draconite_ingot" -> {
                    drawDraconiteBar(pose, vc, len, wid, hgt, temp, light, ghost, a, tint);
                    return;
                }
                default -> { }
            }
        }
        ForgePixels.drawBar(pose, buffers, len, wid, hgt, ForgePixels.barColour(item), temp, light, alpha, tint);
    }

    /** Approximate standing height (in blocks) of a single piece of {@code kind} at {@code size}. */
    public static float heightOf(Kind kind, float size) {
        return switch (kind) {
            case BAR -> size * 0.15f;
            case RAW_ORE -> size * 0.21f;
            case CRYSTAL -> size * 0.34f;
            case GEM -> size * 0.23f;
            case SCRAP -> size * 0.125f;
            case NUGGET -> size * 0.10f;
            case CHAIN -> size * 0.145f;
            case NONE -> size / 16f;
        };
    }

    // ---------------------------------------------------------------- vanilla bars (subtly distinct)

    private static void drawIronBar(PoseStack pose, VertexConsumer vc, Item item,
                                    float len, float wid, float hgt, float temp, int light, boolean ghost, int a, int tint) {
        int base = ForgePixels.barColour(item);
        int c = resolve(base, temp, ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);
        float tw = wid * 0.66f;
        float tl = len * 0.86f;
        PoseStack.Pose p = pose.last();
        frustumSides(p, vc, 0, 0, 0, wid, len, hgt, tw, tl, c, a, lt, !ghost, true,
            ForgePixels.mix(c, 0xFFFFFF, ghost ? 0.10f : 0.12f));
        if (!ghost) {
            float y = hgt + Math.max(0.0005f, hgt * 0.01f);
            // Classic sunken cast mark + two subtle hammered bloom cross-ribs
            topRect(p, vc, 0, y, 0, tw * 0.56f, tl * 0.68f, ForgePixels.shade(c, 0.84f), a, lt);
            int rib = ForgePixels.mix(c, 0xFFFFFF, 0.18f);
            frustum(p, vc, 0, hgt, -tl * 0.26f, tw * 0.90f, len * 0.048f, hgt * 0.055f,
                tw * 0.80f, len * 0.032f, rib, rib, a, lt);
            frustum(p, vc, 0, hgt, tl * 0.26f, tw * 0.90f, len * 0.048f, hgt * 0.055f,
                tw * 0.80f, len * 0.032f, rib, rib, a, lt);
        }
    }

    private static void drawGoldBar(PoseStack pose, VertexConsumer vc, Item item,
                                    float len, float wid, float hgt, float temp, int light, boolean ghost, int a, int tint) {
        // Taller, steeper classic bullion taper with a stamped royal diamond inside the sunken trough.
        float w = wid * 0.95f;
        float h = hgt * 1.08f;
        float tw = w * 0.54f;
        float tl = len * 0.82f;
        int base = ForgePixels.barColour(item);
        int c = resolve(base, temp, ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);
        PoseStack.Pose p = pose.last();
        frustumSides(p, vc, 0, 0, 0, w, len, h, tw, tl, c, a, lt, !ghost, true,
            ForgePixels.mix(c, 0xFFFFFF, ghost ? 0.12f : 0.20f));
        if (!ghost) {
            float y = h + Math.max(0.0005f, h * 0.01f);
            topRect(p, vc, 0, y, 0, tw * 0.62f, tl * 0.72f, ForgePixels.shade(c, 0.78f), a, lt);
            int stamp = ForgePixels.mix(c, 0xFFF8C8, 0.36f);
            pose.pushPose();
            pose.translate(0, h, 0);
            pose.mulPose(Axis.YP.rotationDegrees(45f));
            float d = tw * 0.34f;
            frustum(pose.last(), vc, 0, 0, 0, d, d, h * 0.055f, d * 0.65f, d * 0.65f, stamp, stamp, a, lt);
            pose.popPose();
        }
    }

    private static void drawCopperBar(PoseStack pose, VertexConsumer vc, Item item,
                                      float len, float wid, float hgt, float temp, int light, boolean ghost, int a, int tint) {
        // Wider, flatter cast trade slab with twin pour depressions and subtle verdigris corner patina.
        float w = wid * 1.08f;
        float h = hgt * 0.88f;
        float tw = w * 0.70f;
        float tl = len * 0.88f;
        int base = ForgePixels.barColour(item);
        int c = resolve(base, temp, ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);
        PoseStack.Pose p = pose.last();
        frustumSides(p, vc, 0, 0, 0, w, len, h, tw, tl, c, a, lt, !ghost, true,
            ForgePixels.mix(c, 0xFFFFFF, ghost ? 0.10f : 0.10f));
        if (!ghost) {
            float y = h + Math.max(0.0005f, h * 0.01f);
            int rec = ForgePixels.shade(c, 0.82f);
            topRect(p, vc, 0, y, -tl * 0.20f, tw * 0.56f, tl * 0.28f, rec, a, lt);
            topRect(p, vc, 0, y, tl * 0.20f, tw * 0.56f, tl * 0.28f, rec, a, lt);
            // Subtle verdigris oxidation flecks in opposite corners (fades smoothly into red heat when forged)
            int patina = resolve(0x438E74, temp, false, tint);
            float py = y + Math.max(0.0003f, h * 0.006f);
            topRect(p, vc, -tw * 0.28f, py, -tl * 0.31f, tw * 0.18f, tl * 0.09f, patina, a, lt);
            topRect(p, vc, tw * 0.26f, py, tl * 0.30f, tw * 0.15f, tl * 0.08f, patina, a, lt);
        }
    }

    private static void drawNetheriteBar(PoseStack pose, VertexConsumer vc, Item item,
                                         float len, float wid, float hgt, float temp, int light, boolean ghost, int a, int tint) {
        // Heavy, steep-sided volcanic block-bar with stepped crown and subtle gilded gold-alloy seams.
        float w = wid * 1.04f;
        float l = len * 1.02f;
        float h = hgt * 1.12f;
        int base = ForgePixels.barColour(item);
        int c = resolve(base, temp, ghost, tint);
        int dark = ForgePixels.shade(c, 0.82f);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);
        PoseStack.Pose p = pose.last();
        // Steep lower block
        frustumSides(p, vc, 0, 0, 0, w, l, h * 0.72f, w * 0.90f, l * 0.94f, dark, a, lt, !ghost, !ghost, c);
        // Heavy stepped upper shoulder plate
        frustumSides(p, vc, 0, h * 0.72f, 0, w * 0.82f, l * 0.88f, h * 0.28f, w * 0.72f, l * 0.80f, c, a, lt, false, true,
            ForgePixels.mix(c, 0xFFFFFF, ghost ? 0.10f : 0.12f));
        if (!ghost) {
            float goldTemp = hotAccent(temp, 110f);
            int gold = resolve(0xB48A34, goldTemp, false, tint);
            int gLt = ForgePixels.heatLight(light, goldTemp);
            float y = h + Math.max(0.0005f, h * 0.01f);
            float tw = w * 0.72f;
            float tl = l * 0.80f;
            topRect(p, vc, 0, y, 0, tw * 0.56f, tl * 0.74f, ForgePixels.shade(dark, 0.86f), a, lt);
            float gy = y + Math.max(0.0003f, h * 0.006f);
            // Twin thin gilded seams nodding to gold + ancient debris scrap
            topRect(p, vc, -tw * 0.15f, gy, 0, tw * 0.10f, tl * 0.70f, gold, a, gLt);
            topRect(p, vc, tw * 0.15f, gy, 0, tw * 0.10f, tl * 0.70f, gold, a, gLt);
        }
    }

    // ---------------------------------------------------------------- miner's 5 bars (strongly distinct RPG forms)

    private static void drawSunbrassBar(PoseStack pose, VertexConsumer vc,
                                        float len, float wid, float hgt, float temp, int light, boolean ghost, int a, int tint) {
        // Tier I — Solar Relic: pinched-waist oxhide-style bronze bar with flared end lugs & raised golden sunburst.
        int body = resolve(0xC97D26, temp, ghost, tint);
        int deep = resolve(0x7E4412, temp, ghost, tint);
        float sunTemp = hotAccent(temp, 140f);
        int gold = resolve(0xFFD256, sunTemp, ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);
        int gLt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, sunTemp);
        PoseStack.Pose p = pose.last();

        // Pinched central waist
        float waistH = hgt * 0.94f;
        frustumSides(p, vc, 0, 0, 0, wid * 0.78f, len * 0.56f, waistH, wid * 0.56f, len * 0.52f,
            body, a, lt, !ghost, true, ForgePixels.mix(body, 0xFFE8A0, ghost ? 0.10f : 0.14f));
        // Flared solar end lugs (ancient Bronze-Age ingot silhouette)
        float earH = hgt * 1.02f;
        float earZ = len * 0.35f;
        frustumSides(p, vc, 0, 0, -earZ, wid * 1.08f, len * 0.30f, earH, wid * 0.80f, len * 0.21f,
            deep, a, lt, !ghost, true, body);
        frustumSides(p, vc, 0, 0, earZ, wid * 1.08f, len * 0.30f, earH, wid * 0.80f, len * 0.21f,
            deep, a, lt, !ghost, true, body);
        if (!ghost) {
            // Bright gold edge bands on the flared lugs
            frustum(p, vc, 0, earH, -earZ, wid * 0.68f, len * 0.08f, hgt * 0.055f,
                wid * 0.56f, len * 0.05f, gold, ForgePixels.mix(gold, 0xFFFFFF, 0.25f), a, gLt);
            frustum(p, vc, 0, earH, earZ, wid * 0.68f, len * 0.08f, hgt * 0.055f,
                wid * 0.56f, len * 0.05f, gold, ForgePixels.mix(gold, 0xFFFFFF, 0.25f), a, gLt);
            // Dark recessed bronze plate on waist + raised octagonal sunburst medallion + 4 sun rays
            float y = waistH + Math.max(0.0005f, hgt * 0.01f);
            topRect(p, vc, 0, y, 0, wid * 0.44f, len * 0.42f, ForgePixels.shade(deep, 0.80f), a, lt);
            float rayH = hgt * 0.08f;
            frustum(p, vc, 0, waistH, 0, wid * 0.11f, len * 0.46f, rayH, wid * 0.07f, len * 0.40f, gold, gold, a, gLt);
            frustum(p, vc, 0, waistH, 0, wid * 0.50f, len * 0.055f, rayH, wid * 0.42f, len * 0.038f, gold, gold, a, gLt);
            float r = wid * 0.24f;
            octFrustum(p, vc, waistH, r, r, hgt * 1.08f, r * 0.72f, r * 0.72f, gold, a, gLt,
                0.86f, 1.0f, false, true, ForgePixels.mix(gold, 0xFFFCE0, 0.35f));
        }
    }

    private static void drawGlaciteBar(PoseStack pose, VertexConsumer vc,
                                       float len, float wid, float hgt, float temp, int light, boolean ghost, int a, int tint) {
        // Tier II — Glacial Frost-Blade Billet: chisel-pointed hexagonal prow bar with pitched crystal ridge & frost facets.
        float l = len * 1.04f;
        float w = wid * 0.98f;
        float h = hgt * 1.10f;
        int deep = resolve(0x216AA6, temp, ghost, tint);
        int ice = resolve(0x68CCF4, temp, ghost, tint);
        float rimeTemp = hotAccent(temp, 120f);
        int rime = resolve(0xE6FBFF, rimeTemp, ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);
        int rLt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, rimeTemp);
        PoseStack.Pose p = pose.last();

        // Lower flared sapphire-ice pointed-hex base
        hexBarFrustum(p, vc, 0, w, l, h * 0.46f, w * 0.90f, l * 0.94f, deep, a, lt, 0.76f, 0.90f, !ghost, false, ice);
        // Upper steep pitched glacial crown narrowing to a crisp flat spine
        hexBarFrustum(p, vc, h * 0.46f, w * 0.90f, l * 0.94f, h, w * 0.24f, l * 0.74f,
            ice, a, lt, 0.84f, 1.0f, false, true, ghost ? ice : rime);
        if (!ghost) {
            // Two tiny angled frost facets jutting from opposite shoulders
            pose.pushPose();
            pose.translate(-w * 0.32f, h * 0.34f, -l * 0.10f);
            pose.mulPose(Axis.YP.rotationDegrees(18f));
            pose.mulPose(Axis.ZP.rotationDegrees(26f));
            frustum(pose.last(), vc, 0, 0, 0, w * 0.16f, l * 0.20f, h * 0.30f, w * 0.06f, l * 0.10f, ice, rime, a, rLt);
            pose.popPose();

            pose.pushPose();
            pose.translate(w * 0.32f, h * 0.34f, l * 0.10f);
            pose.mulPose(Axis.YP.rotationDegrees(-18f));
            pose.mulPose(Axis.ZP.rotationDegrees(-26f));
            frustum(pose.last(), vc, 0, 0, 0, w * 0.16f, l * 0.20f, h * 0.30f, w * 0.06f, l * 0.10f, ice, rime, a, rLt);
            pose.popPose();

            // Crisp rime-white central ridge crest
            frustum(p, vc, 0, h, 0, w * 0.14f, l * 0.62f, h * 0.055f, w * 0.07f, l * 0.50f,
                rime, ForgePixels.mix(rime, 0xFFFFFF, 0.3f), a, rLt);
        }
    }

    private static void drawVerdantiteBar(PoseStack pose, VertexConsumer vc,
                                          float len, float wid, float hgt, float temp, int light, boolean ghost, int a, int tint) {
        // Tier III — Root-Bound Sylvan Jade Bar: emerald billet strapped by twin dark slate-moss iron collars & heart core.
        float w = wid * 0.96f;
        float h = hgt * 0.98f;
        int jade = resolve(0x218654, temp, ghost, tint);
        int collar = resolve(0x2C3B36, temp, ghost, tint);
        int moss = resolve(0x6E945A, temp, ghost, tint);
        float coreTemp = hotAccent(temp, 140f);
        int core = resolve(0x56E896, coreTemp, ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);
        int cLt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, coreTemp);
        PoseStack.Pose p = pose.last();

        frustumSides(p, vc, 0, 0, 0, w, len, h, w * 0.68f, len * 0.88f, jade, a, lt, !ghost, true,
            ForgePixels.mix(jade, 0xA8FFD0, ghost ? 0.10f : 0.16f));
        // Twin forged dark slate-moss binding straps wrapping around the billet
        float strapZ = len * 0.25f;
        float strapH = hgt * 1.04f;
        frustumSides(p, vc, 0, 0, -strapZ, w * 1.06f, len * 0.115f, strapH, w * 0.78f, len * 0.095f,
            collar, a, lt, !ghost, true, moss);
        frustumSides(p, vc, 0, 0, strapZ, w * 1.06f, len * 0.115f, strapH, w * 0.78f, len * 0.095f,
            collar, a, lt, !ghost, true, moss);
        if (!ghost) {
            // Raised emerald-mint bevelled heart bar framed between the two collars
            frustum(p, vc, 0, h, 0, w * 0.42f, len * 0.34f, hgt * 0.10f, w * 0.26f, len * 0.26f,
                core, ForgePixels.mix(core, 0xD8FFEA, 0.38f), a, cLt);
            // Tiny leaf-vein ribs on the two outer ends
            float y = h + Math.max(0.0005f, h * 0.01f);
            topRect(p, vc, 0, y, -len * 0.365f, w * 0.30f, len * 0.04f, core, a, cLt);
            topRect(p, vc, 0, y, len * 0.365f, w * 0.30f, len * 0.04f, core, a, cLt);
        }
    }

    private static void drawAstraliteBar(PoseStack pose, VertexConsumer vc,
                                         float len, float wid, float hgt, float temp, int light, boolean ghost, int a, int tint) {
        // Tier IV — Starforged Arcane Obelisk: sleek violet bar, twin pylon crowns, silver filigree rails & 3-star channel.
        float w = wid * 0.88f;
        float l = len * 1.04f;
        float h = hgt * 0.98f;
        int deep = resolve(0x431C7A, temp, ghost, tint);
        int amethyst = resolve(0x9C54E8, temp, ghost, tint);
        float starTemp = hotAccent(temp, 160f);
        int silver = resolve(0xEED4FF, starTemp, ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);
        int sLt = ghost ? LightTexture.FULL_BRIGHT : minEmissive(ForgePixels.heatLight(light, starTemp), 8);
        PoseStack.Pose p = pose.last();

        frustumSides(p, vc, 0, 0, 0, w, l, h, w * 0.66f, l * 0.90f, amethyst, a, lt, !ghost, true, deep);
        // Twin stepped pylon-collar crowns near both ends
        float capZ = l * 0.37f;
        float capH = hgt * 1.08f;
        frustumSides(p, vc, 0, 0, -capZ, w * 0.98f, l * 0.14f, capH, w * 0.72f, l * 0.10f,
            deep, a, lt, !ghost, true, silver);
        frustumSides(p, vc, 0, 0, capZ, w * 0.98f, l * 0.14f, capH, w * 0.72f, l * 0.10f,
            deep, a, lt, !ghost, true, silver);
        if (!ghost) {
            // Deep midnight-indigo starry spine channel
            float y = h + Math.max(0.0005f, h * 0.01f);
            int voidCol = resolve(0x1D0D3A, temp * 0.85f, false, tint);
            topRect(p, vc, 0, y, 0, w * 0.42f, l * 0.58f, voidCol, a, lt);
            // Thin raised starlight-silver filigree rails along both channel edges
            frustum(p, vc, -w * 0.22f, h, 0, w * 0.075f, l * 0.58f, hgt * 0.055f, w * 0.05f, l * 0.54f, silver, silver, a, sLt);
            frustum(p, vc, w * 0.22f, h, 0, w * 0.075f, l * 0.58f, hgt * 0.055f, w * 0.05f, l * 0.54f, silver, silver, a, sLt);
            // 3 luminous diamond constellation stars inlaid in the channel
            int starCol = ForgePixels.mix(silver, 0xFFFFFF, 0.35f);
            starPip(pose, vc, 0, h, 0, w * 0.19f, hgt * 0.08f, starCol, a, sLt);
            starPip(pose, vc, 0, h, -l * 0.18f, w * 0.12f, hgt * 0.06f, starCol, a, sLt);
            starPip(pose, vc, 0, h, l * 0.18f, w * 0.12f, hgt * 0.06f, starCol, a, sLt);
        }
    }

    private static void drawDraconiteBar(PoseStack pose, VertexConsumer vc,
                                         float len, float wid, float hgt, float temp, int light, boolean ghost, int a, int tint) {
        // Tier V — Dragonfire Scaled Bar: heavy obsidian armor base, smoldering magma fissure, 3 crimson scales & gold clasps.
        float w = wid * 1.06f;
        float l = len * 1.04f;
        float baseH = hgt * 0.88f;
        int obsidian = resolve(0x281D22, temp, ghost, tint);
        int crimson = resolve(0xC8223A, temp, ghost, tint);
        float emberTemp = hotAccent(temp, 160f);
        int ember = resolve(0xFF4238, emberTemp, ghost, tint);
        int gold = resolve(0xEEB238, hotAccent(temp, 100f), ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);
        int eLt = ghost ? LightTexture.FULL_BRIGHT : minEmissive(ForgePixels.heatLight(light, emberTemp), 11);
        PoseStack.Pose p = pose.last();

        // Heavy muscular obsidian lower armor frame
        frustumSides(p, vc, 0, 0, 0, w, l, baseH, w * 0.84f, l * 0.90f, obsidian, a, lt, !ghost, true,
            ForgePixels.mix(obsidian, 0x5A3038, ghost ? 0.12f : 0.25f));
        // 3 overlapping angled imperial-crimson dragon-scale dorsal plates along the spine
        for (int i = -1; i <= 1; i++) {
            pose.pushPose();
            pose.translate(0, baseH * 0.92f, i * l * 0.23f);
            pose.mulPose(Axis.XP.rotationDegrees(-10f));
            frustumSides(pose.last(), vc, 0, 0, 0, w * 0.68f, l * 0.27f, hgt * 0.28f,
                w * 0.44f, l * 0.18f, crimson, a, lt, false, true, ForgePixels.mix(crimson, 0xFF8860, ghost ? 0.10f : 0.22f));
            if (!ghost) {
                // Fine smoldering ember ridge crest down the middle of each dragon scale
                frustum(pose.last(), vc, 0, hgt * 0.28f, 0, w * 0.11f, l * 0.14f, hgt * 0.05f,
                    w * 0.06f, l * 0.10f, ember, gold, a, eLt);
            }
            pose.popPose();
        }
        if (!ghost) {
            // Glowing magma fissure strip peeking underneath the dark scales
            float fy = baseH + Math.max(0.0005f, hgt * 0.01f);
            topRect(p, vc, 0, fy, 0, w * 0.70f, l * 0.80f, ember, a, eLt);
            // 4 burnished-gold corner clasps / rivets anchoring the armor shoulders
            float cx = w * 0.36f;
            float cz = l * 0.38f;
            float rw = w * 0.15f;
            float rl = l * 0.09f;
            float rh = hgt * 0.18f;
            int gLt = ForgePixels.heatLight(light, hotAccent(temp, 100f));
            frustum(p, vc, -cx, baseH * 0.82f, -cz, rw, rl, rh, rw * 0.65f, rl * 0.65f, gold, gold, a, gLt);
            frustum(p, vc, cx, baseH * 0.82f, -cz, rw, rl, rh, rw * 0.65f, rl * 0.65f, gold, gold, a, gLt);
            frustum(p, vc, -cx, baseH * 0.82f, cz, rw, rl, rh, rw * 0.65f, rl * 0.65f, gold, gold, a, gLt);
            frustum(p, vc, cx, baseH * 0.82f, cz, rw, rl, rh, rw * 0.65f, rl * 0.65f, gold, gold, a, gLt);
        }
    }

    private static void starPip(PoseStack pose, VertexConsumer vc, float x, float y, float z,
                                float diag, float h, int col, int a, int light) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(45f));
        frustum(pose.last(), vc, 0, 0, 0, diag, diag, h, diag * 0.55f, diag * 0.55f, col, col, a, light);
        pose.popPose();
    }

    // ---------------------------------------------------------------- raw ores (distinct silhouettes)

    private static void drawOre(PoseStack pose, VertexConsumer vc, Item item, float s, int[] pal,
                                float temp, int light, boolean ghost, int a, int tint) {
        if (item == Items.RAW_GOLD) {
            drawRawGold(pose, vc, s, pal, temp, light, ghost, a, tint);
            return;
        }
        if (item == Items.RAW_COPPER) {
            drawRawCopper(pose, vc, s, pal, temp, light, ghost, a, tint);
            return;
        }
        if (item == Items.CHARCOAL) {
            drawCharcoal(pose, vc, s, pal, temp, light, ghost, a, tint);
            return;
        }
        if (item == Items.FLINT) {
            drawFlint(pose, vc, s, pal, temp, light, ghost, a, tint);
            return;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        if ("mod_template".equals(key.getNamespace())) {
            switch (key.getPath()) {
                case "raw_sunbrass" -> {
                    drawRawSunbrass(pose, vc, s, pal, temp, light, ghost, a, tint);
                    return;
                }
                case "verdantite_chunk" -> {
                    drawVerdantiteChunk(pose, vc, s, pal, temp, light, ghost, a, tint);
                    return;
                }
                case "draconite_clump" -> {
                    drawDraconiteClump(pose, vc, s, pal, temp, light, ghost, a, tint);
                    return;
                }
                default -> { }
            }
        }
        drawGenericOre(pose, vc, s, pal, temp, light, ghost, a, tint);
    }

    private static void drawGenericOre(PoseStack pose, VertexConsumer vc, float s, int[] pal,
                                       float temp, int light, boolean ghost, int a, int tint) {
        // Dense rounded cobble-ore boulder (used for raw iron, coal and generic modded raw ores).
        float rockTemp = temp * 0.80f;
        int rock = resolve(pal[0], rockTemp, ghost, tint);
        int ore = resolve(pal[1], temp, ghost, tint);
        int accent = resolve(pal[2], temp, ghost, tint);
        int rockLt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, rockTemp);
        int oreLt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);
        float lift = ghost ? 0.08f : 0.06f;

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(12f));
        frustumSides(pose.last(), vc, 0, 0, 0, 0.43f * s, 0.38f * s, 0.145f * s, 0.33f * s, 0.29f * s,
            rock, a, rockLt, !ghost, true, ForgePixels.mix(rock, 0xFFFFFF, lift));
        pose.popPose();

        pose.pushPose();
        pose.translate(-0.115f * s, 0, 0.06f * s);
        pose.mulPose(Axis.YP.rotationDegrees(-24f));
        frustumSides(pose.last(), vc, 0, 0, 0, 0.25f * s, 0.22f * s, 0.105f * s, 0.18f * s, 0.155f * s,
            ForgePixels.shade(rock, 0.88f), a, rockLt, !ghost, true, rock);
        pose.popPose();

        int oreTop = ForgePixels.mix(ore, accent, 0.45f);
        int accTop = ForgePixels.mix(accent, 0xFFFFFF, 0.22f);
        nodule(pose, vc, 0.03f * s, 0.115f * s, 0.05f * s, -18f, 0.18f * s, 0.15f * s, 0.072f * s, ore, oreTop, a, oreLt);
        nodule(pose, vc, -0.13f * s, 0.065f * s, 0.045f * s, 28f, 0.15f * s, 0.125f * s, 0.068f * s, ore, oreTop, a, oreLt);
        nodule(pose, vc, 0.125f * s, 0.075f * s, -0.055f * s, 14f, 0.145f * s, 0.12f * s, 0.080f * s, accent, accTop, a, oreLt);
        nodule(pose, vc, 0.13f * s, 0.008f * s, 0.085f * s, -36f, 0.135f * s, 0.11f * s, 0.072f * s, ore, oreTop, a, oreLt);
    }

    private static void drawRawGold(PoseStack pose, VertexConsumer vc, float s, int[] pal,
                                    float temp, int light, boolean ghost, int a, int tint) {
        // Low, wide gold-dominant placer cluster of gleaming fused nuggets over a minimal ochre base.
        int rock = resolve(pal[0], temp * 0.82f, ghost, tint);
        int gold = resolve(pal[1], temp, ghost, tint);
        int hi = resolve(pal[2], temp, ghost, tint);
        int rLt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp * 0.82f);
        int gLt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);

        frustumSides(pose.last(), vc, 0, 0, 0, 0.44f * s, 0.36f * s, 0.075f * s, 0.36f * s, 0.29f * s,
            rock, a, rLt, !ghost, true, gold);
        nodule(pose, vc, -0.11f * s, 0.04f * s, 0.04f * s, 16f, 0.21f * s, 0.18f * s, 0.105f * s, gold, hi, a, gLt);
        nodule(pose, vc, 0.11f * s, 0.03f * s, -0.04f * s, -22f, 0.20f * s, 0.17f * s, 0.095f * s, gold, hi, a, gLt);
        nodule(pose, vc, 0.02f * s, 0.09f * s, 0.02f * s, 38f, 0.17f * s, 0.15f * s, 0.095f * s,
            ForgePixels.mix(gold, hi, 0.4f), ForgePixels.mix(hi, 0xFFFFFF, 0.2f), a, gLt);
        nodule(pose, vc, -0.02f * s, 0.02f * s, -0.12f * s, -8f, 0.16f * s, 0.13f * s, 0.085f * s, gold, hi, a, gLt);
        nodule(pose, vc, 0.14f * s, 0.01f * s, 0.09f * s, 45f, 0.13f * s, 0.12f * s, 0.072f * s, gold, hi, a, gLt);
    }

    private static void drawRawCopper(PoseStack pose, VertexConsumer vc, float s, int[] pal,
                                      float temp, int light, boolean ghost, int a, int tint) {
        // Angular stratified terracotta-orange chunk split by a bold diagonal verdigris teal band + blocky copper cubes.
        int rock = resolve(pal[0], temp * 0.80f, ghost, tint);
        int copper = resolve(pal[1], temp, ghost, tint);
        int teal = resolve(pal[2], temp, ghost, tint);
        int rLt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp * 0.80f);
        int cLt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-18f));
        frustumSides(pose.last(), vc, 0, 0, 0, 0.44f * s, 0.32f * s, 0.135f * s, 0.36f * s, 0.26f * s,
            rock, a, rLt, !ghost, true, copper);
        // Two staggered embedded verdigris oxidation veins flush with the terracotta matrix
        pose.pushPose();
        pose.translate(-0.04f * s, 0.01f * s, 0.01f * s);
        pose.mulPose(Axis.YP.rotationDegrees(34f));
        frustum(pose.last(), vc, 0, 0, 0, 0.24f * s, 0.085f * s, 0.132f * s, 0.18f * s, 0.062f * s,
            teal, ForgePixels.mix(teal, 0xFFFFFF, 0.18f), a, cLt);
        pose.popPose();
        pose.pushPose();
        pose.translate(0.09f * s, 0.01f * s, -0.05f * s);
        pose.mulPose(Axis.YP.rotationDegrees(18f));
        frustum(pose.last(), vc, 0, 0, 0, 0.18f * s, 0.075f * s, 0.130f * s, 0.13f * s, 0.055f * s,
            teal, ForgePixels.mix(teal, 0xFFFFFF, 0.16f), a, cLt);
        pose.popPose();
        // Rugged angular copper cubes protruding from the rock
        nodule(pose, vc, -0.14f * s, 0.08f * s, -0.07f * s, 10f, 0.17f * s, 0.15f * s, 0.095f * s,
            copper, ForgePixels.mix(copper, 0xFFD4B0, 0.30f), a, cLt);
        nodule(pose, vc, 0.14f * s, 0.055f * s, 0.075f * s, -14f, 0.16f * s, 0.135f * s, 0.090f * s,
            copper, ForgePixels.mix(copper, 0xFFD4B0, 0.30f), a, cLt);
        nodule(pose, vc, 0.01f * s, 0.105f * s, 0.045f * s, 42f, 0.11f * s, 0.10f * s, 0.058f * s,
            ForgePixels.mix(copper, 0xFFD4B0, 0.18f), ForgePixels.mix(copper, 0xFFE4C8, 0.36f), a, cLt);
        pose.popPose();
    }

    private static void drawCharcoal(PoseStack pose, VertexConsumer vc, float s, int[] pal,
                                     float temp, int light, boolean ghost, int a, int tint) {
        // Rough elongated charred wood chunk (distinct from blocky coal).
        int dark = resolve(pal[0], temp, ghost, tint);
        int mid = resolve(pal[1], temp, ghost, tint);
        int hi = resolve(pal[2], temp, ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(18f));
        frustumSides(pose.last(), vc, 0, 0, 0, 0.24f * s, 0.46f * s, 0.115f * s, 0.18f * s, 0.40f * s, dark, a, lt, !ghost, true, mid);
        nodule(pose, vc, 0.08f * s, 0, 0.04f * s, -22f, 0.15f * s, 0.30f * s, 0.085f * s, mid, hi, a, lt);
        pose.popPose();
    }

    private static void drawFlint(PoseStack pose, VertexConsumer vc, float s, int[] pal,
                                  float temp, int light, boolean ghost, int a, int tint) {
        // Flat sharp knapped arrowhead wedge.
        int dark = resolve(pal[0], temp, ghost, tint);
        int mid = resolve(pal[1], temp, ghost, tint);
        int hi = resolve(pal[2], temp, ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);
        hexBarFrustum(pose.last(), vc, 0, 0.34f * s, 0.48f * s, 0.095f * s, 0.14f * s, 0.34f * s,
            dark, a, lt, 0.72f, 0.90f, !ghost, true, hi);
        if (!ghost) {
            nodule(pose, vc, 0, 0.06f * s, 0.04f * s, 0f, 0.16f * s, 0.22f * s, 0.05f * s, mid, hi, a, lt);
        }
    }

    private static void drawRawSunbrass(PoseStack pose, VertexConsumer vc, float s, int[] pal,
                                        float temp, int light, boolean ghost, int a, int tint) {
        // Tier I — Pyrite/solar cube rosette bursting out of a weathered sandstone cradle around a domed gold core.
        int rock = resolve(pal[0], temp * 0.80f, ghost, tint);
        int brass = resolve(pal[1], temp, ghost, tint);
        float sunTemp = hotAccent(temp, 130f);
        int gold = resolve(pal[2], sunTemp, ghost, tint);
        int rLt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp * 0.80f);
        int gLt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, sunTemp);

        frustumSides(pose.last(), vc, 0, 0, 0, 0.44f * s, 0.42f * s, 0.085f * s, 0.36f * s, 0.34f * s,
            rock, a, rLt, !ghost, true, brass);
        // 4 radiating terraced pyrite-like brass cubes
        for (int i = 0; i < 4; i++) {
            float ang = i * 90f + 22f;
            float rad = 0.135f * s;
            float cx = Mth.cos((float) Math.toRadians(ang)) * rad;
            float cz = Mth.sin((float) Math.toRadians(ang)) * rad;
            pose.pushPose();
            pose.translate(cx, 0.04f * s, cz);
            pose.mulPose(Axis.YP.rotationDegrees(-ang));
            frustum(pose.last(), vc, 0, 0, 0, 0.17f * s, 0.15f * s, 0.125f * s, 0.145f * s, 0.125f * s,
                brass, gold, a, gLt);
            pose.popPose();
        }
        // Central domed octagonal golden solar core
        octFrustum(pose.last(), vc, 0.08f * s, 0.14f * s, 0.14f * s, 0.21f * s, 0.08f * s, 0.08f * s,
            gold, a, gLt, 0.88f, 1.0f, false, true, ForgePixels.mix(gold, 0xFFFCE0, 0.35f));
    }

    private static void drawVerdantiteChunk(PoseStack pose, VertexConsumer vc, float s, int[] pal,
                                            float temp, int light, boolean ghost, int a, int tint) {
        // Tier III — Split geode: dark slate boulder cupped in the centre, hugged by twin curving emerald crystal lobes.
        int rock = resolve(pal[0], temp * 0.80f, ghost, tint);
        int jade = resolve(pal[1], temp, ghost, tint);
        float gemTemp = hotAccent(temp, 130f);
        int mint = resolve(pal[2], gemTemp, ghost, tint);
        int rLt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp * 0.80f);
        int jLt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, gemTemp);

        // Rugged dark slate geode boulder clearly visible between the cradling emerald lobes
        octFrustum(pose.last(), vc, 0, 0.21f * s, 0.19f * s, 0.115f * s, 0.16f * s, 0.14f * s,
            rock, a, rLt, 0.78f, 0.92f, !ghost, true, ForgePixels.shade(rock, 0.86f));
        // Left & right thick splayed emerald-jade crystal lobes fanning outward from the dark slate core
        pose.pushPose();
        pose.translate(-0.125f * s, 0.03f * s, 0.0f);
        pose.mulPose(Axis.YP.rotationDegrees(10f));
        pose.mulPose(Axis.ZP.rotationDegrees(22f));
        frustum(pose.last(), vc, 0, 0, 0, 0.135f * s, 0.22f * s, 0.185f * s, 0.080f * s, 0.135f * s, jade, mint, a, jLt);
        pose.popPose();

        pose.pushPose();
        pose.translate(0.125f * s, 0.03f * s, 0.0f);
        pose.mulPose(Axis.YP.rotationDegrees(-10f));
        pose.mulPose(Axis.ZP.rotationDegrees(-22f));
        frustum(pose.last(), vc, 0, 0, 0, 0.135f * s, 0.22f * s, 0.170f * s, 0.080f * s, 0.135f * s, jade, mint, a, jLt);
        pose.popPose();

        // Bright mint emerald crystal buds erupting from the open dark slate centre cleft
        pose.pushPose();
        pose.translate(-0.025f * s, 0.10f * s, 0.035f * s);
        pose.mulPose(Axis.YP.rotationDegrees(24f));
        pose.mulPose(Axis.ZP.rotationDegrees(-10f));
        spire(pose.last(), vc, 0.090f * s, 0.080f * s, 0.075f * s, 0.065f * s, jade, mint,
            ForgePixels.mix(mint, 0xFFFFFF, 0.35f), a, jLt);
        pose.popPose();
        nodule(pose, vc, 0.045f * s, 0.10f * s, -0.045f * s, -18f, 0.080f * s, 0.072f * s, 0.062f * s,
            jade, mint, a, jLt);
    }

    private static void drawDraconiteClump(PoseStack pose, VertexConsumer vc, float s, int[] pal,
                                           float temp, int light, boolean ghost, int a, int tint) {
        // Tier V — Cracked volcanic obsidian boulder split by glowing crimson-gold magma veins & erupting ruby fangs.
        int rock = resolve(pal[0], temp * 0.78f, ghost, tint);
        float magmaTemp = hotAccent(temp, 160f);
        int crimson = resolve(pal[1], magmaTemp, ghost, tint);
        int gold = resolve(pal[2], magmaTemp, ghost, tint);
        int rLt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp * 0.78f);
        int mLt = ghost ? LightTexture.FULL_BRIGHT : minEmissive(ForgePixels.heatLight(light, magmaTemp), 11);

        // Rounded rugged obsidian dome
        octFrustum(pose.last(), vc, 0, 0.23f * s, 0.22f * s, 0.125f * s, 0.17f * s, 0.16f * s,
            rock, a, rLt, 0.78f, 0.92f, !ghost, true, ForgePixels.shade(rock, 1.15f));
        // Criss-crossing glowing magma veins bursting cleanly through the dark basalt
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(28f));
        frustum(pose.last(), vc, 0, 0.025f * s, 0, 0.42f * s, 0.055f * s, 0.115f * s, 0.30f * s, 0.042f * s,
            crimson, gold, a, mLt);
        pose.popPose();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-46f));
        frustum(pose.last(), vc, 0, 0.025f * s, 0, 0.39f * s, 0.048f * s, 0.115f * s, 0.28f * s, 0.036f * s,
            crimson, gold, a, mLt);
        pose.popPose();
        // 3 sharp protruding ruby-crimson dragon-fang spires erupting from the cracks
        pose.pushPose();
        pose.translate(-0.07f * s, 0.09f * s, 0.04f * s);
        pose.mulPose(Axis.ZP.rotationDegrees(18f));
        spire(pose.last(), vc, 0.085f * s, 0.075f * s, 0.075f * s, 0.075f * s, crimson, crimson, gold, a, mLt);
        pose.popPose();
        pose.pushPose();
        pose.translate(0.08f * s, 0.08f * s, -0.05f * s);
        pose.mulPose(Axis.ZP.rotationDegrees(-24f));
        pose.mulPose(Axis.XP.rotationDegrees(-14f));
        spire(pose.last(), vc, 0.075f * s, 0.068f * s, 0.065f * s, 0.065f * s, crimson, crimson, gold, a, mLt);
        pose.popPose();
        pose.pushPose();
        pose.translate(0.02f * s, 0.11f * s, 0.07f * s);
        pose.mulPose(Axis.XP.rotationDegrees(22f));
        spire(pose.last(), vc, 0.062f * s, 0.058f * s, 0.055f * s, 0.055f * s, crimson, crimson, gold, a, mLt);
        pose.popPose();
    }

    private static void nodule(PoseStack pose, VertexConsumer vc, float x, float y, float z, float yaw,
                               float w, float d, float h, int col, int topCol, int a, int light) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        frustum(pose.last(), vc, 0, 0, 0, w, d, h, w * 0.62f, d * 0.62f, col, topCol, a, light);
        pose.popPose();
    }

    // ---------------------------------------------------------------- crystals (glacite, astralite & generic)

    private static void drawCrystalDispatch(PoseStack pose, VertexConsumer vc, Item item, float s, int[] pal,
                                            float temp, int light, boolean ghost, int a, int tint) {
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        if ("mod_template".equals(key.getNamespace())) {
            if ("glacite_shard".equals(key.getPath())) {
                drawGlaciteShard(pose, vc, s, pal, temp, light, ghost, a, tint);
                return;
            }
            if ("astralite_fragment".equals(key.getPath())) {
                drawAstraliteFragment(pose, vc, s, pal, temp, light, ghost, a, tint);
                return;
            }
        }
        drawCrystal(pose, vc, s, pal, temp, light, ghost, a, tint);
    }

    private static void drawGlaciteShard(PoseStack pose, VertexConsumer vc, float s, int[] pal,
                                         float temp, int light, boolean ghost, int a, int tint) {
        // Tier II — Sweeping slanted twin-blade frost fang (matches glacite_shard.png).
        int base = resolve(pal[0], temp, ghost, tint);
        int ice = resolve(pal[1], temp, ghost, tint);
        int tip = resolve(pal[2], hotAccent(temp, 110f), ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);

        // Flat crystalline rime skirt seated on y = 0
        hexBarFrustum(pose.last(), vc, 0, 0.34f * s, 0.30f * s, 0.045f * s, 0.24f * s, 0.22f * s,
            base, a, lt, 0.78f, 0.94f, !ghost, true, ice);
        // Dramatic sweeping elongated main frost blade leaning to one side
        pose.pushPose();
        pose.translate(-0.08f * s, 0.025f * s, 0.0f);
        pose.mulPose(Axis.YP.rotationDegrees(10f));
        pose.mulPose(Axis.ZP.rotationDegrees(-34f));
        spire(pose.last(), vc, 0.145f * s, 0.095f * s, 0.24f * s, 0.18f * s, base, ice, tip, a, lt);
        pose.popPose();
        // Shorter parallel frost sliver bracing beside it
        pose.pushPose();
        pose.translate(0.055f * s, 0.025f * s, 0.045f * s);
        pose.mulPose(Axis.YP.rotationDegrees(-14f));
        pose.mulPose(Axis.ZP.rotationDegrees(-48f));
        spire(pose.last(), vc, 0.085f * s, 0.068f * s, 0.13f * s, 0.11f * s, base, ice, tip, a, lt);
        pose.popPose();
    }

    private static void drawAstraliteFragment(PoseStack pose, VertexConsumer vc, float s, int[] pal,
                                              float temp, int light, boolean ghost, int a, int tint) {
        // Tier IV — Upright 4-spire arcane amethyst crown on a dark indigo pedestal with a glowing star-mote.
        int rock = resolve(0x21103C, temp * 0.80f, ghost, tint);
        int base = resolve(pal[0], temp, ghost, tint);
        int mid = resolve(pal[1], temp, ghost, tint);
        float starTemp = hotAccent(temp, 150f);
        int tip = resolve(pal[2], starTemp, ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);
        int sLt = ghost ? LightTexture.FULL_BRIGHT : minEmissive(ForgePixels.heatLight(light, starTemp), 9);

        // Dark octagonal obsidian-indigo pedestal rock
        octFrustum(pose.last(), vc, 0, 0.19f * s, 0.19f * s, 0.065f * s, 0.15f * s, 0.15f * s,
            rock, a, lt, 0.72f, 0.88f, !ghost, true, base);
        // Tall sleek upright central needle spire
        pose.pushPose();
        pose.translate(0, 0.045f * s, 0);
        pose.mulPose(Axis.YP.rotationDegrees(45f));
        spire(pose.last(), vc, 0.11f * s, 0.11f * s, 0.21f * s, 0.17f * s, base, mid, tip, a, sLt);
        pose.popPose();
        // 3 symmetrical radiating crown obelisks around the central spire
        for (int i = 0; i < 3; i++) {
            float yaw = i * 120f + 18f;
            float rad = 0.095f * s;
            pose.pushPose();
            pose.translate(Mth.cos((float) Math.toRadians(yaw)) * rad, 0.04f * s, Mth.sin((float) Math.toRadians(yaw)) * rad);
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
            pose.mulPose(Axis.ZP.rotationDegrees(-24f));
            spire(pose.last(), vc, 0.082f * s, 0.082f * s, 0.145f * s, 0.115f * s, base, mid, tip, a, lt);
            pose.popPose();
        }
        if (!ghost) {
            starPip(pose, vc, 0, 0.065f * s, 0.10f * s, 0.085f * s, 0.055f * s,
                ForgePixels.mix(tip, 0xFFFFFF, 0.45f), a, sLt);
        }
    }

    private static void drawCrystal(PoseStack pose, VertexConsumer vc, float s, int[] pal,
                                    float temp, int light, boolean ghost, int a, int tint) {
        int base = resolve(pal[0], temp, ghost, tint);
        int mid = resolve(pal[1], temp, ghost, tint);
        int tip = resolve(pal[2], temp, ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(15f));
        frustumSides(pose.last(), vc, 0, 0, 0, 0.25f * s, 0.21f * s, 0.055f * s, 0.18f * s, 0.15f * s,
            ForgePixels.shade(base, 0.82f), a, lt, !ghost, true, base);
        pose.popPose();

        pose.pushPose();
        pose.translate(-0.01f * s, 0.035f * s, 0.0f);
        pose.mulPose(Axis.YP.rotationDegrees(22f));
        pose.mulPose(Axis.XP.rotationDegrees(9f));
        pose.mulPose(Axis.ZP.rotationDegrees(-11f));
        spire(pose.last(), vc, 0.135f * s, 0.125f * s, 0.175f * s, 0.125f * s, base, mid, tip, a, lt);
        pose.popPose();

        pose.pushPose();
        pose.translate(0.068f * s, 0.030f * s, -0.025f * s);
        pose.mulPose(Axis.YP.rotationDegrees(-28f));
        pose.mulPose(Axis.XP.rotationDegrees(-14f));
        pose.mulPose(Axis.ZP.rotationDegrees(-24f));
        spire(pose.last(), vc, 0.098f * s, 0.090f * s, 0.125f * s, 0.090f * s, base, mid, tip, a, lt);
        pose.popPose();

        pose.pushPose();
        pose.translate(-0.065f * s, 0.026f * s, 0.048f * s);
        pose.mulPose(Axis.YP.rotationDegrees(46f));
        pose.mulPose(Axis.XP.rotationDegrees(18f));
        pose.mulPose(Axis.ZP.rotationDegrees(22f));
        spire(pose.last(), vc, 0.082f * s, 0.076f * s, 0.088f * s, 0.068f * s, base, mid, tip, a, lt);
        pose.popPose();
    }

    private static void spire(PoseStack.Pose p, VertexConsumer vc, float w, float d, float bodyH, float tipH,
                              int baseCol, int midCol, int tipCol, int a, int light) {
        float mw = w * 0.88f;
        float md = d * 0.88f;
        float tw = w * 0.15f;
        float td = d * 0.15f;
        frustumSides(p, vc, 0, 0, 0, w, d, bodyH, mw, md, midCol, a, light, true, false, baseCol);
        frustumSides(p, vc, 0, bodyH, 0, mw, md, tipH, tw, td,
            ForgePixels.mix(midCol, tipCol, 0.45f), a, light, false, true, ForgePixels.mix(tipCol, 0xFFFFFF, 0.25f));
    }

    // ---------------------------------------------------------------- gems, scrap, nuggets & chain

    private static void drawGem(PoseStack pose, VertexConsumer vc, float s, int[] pal, boolean emeraldCut,
                                float temp, int light, boolean ghost, int a, int tint) {
        int base = resolve(pal[0], temp, ghost, tint);
        int mid = resolve(pal[1], temp, ghost, tint);
        int hi = resolve(pal[2], temp, ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);

        float r = s * 0.185f;
        float rx = emeraldCut ? r * 0.86f : r;
        float rz = emeraldCut ? r * 1.18f : r;
        float h = s * 0.215f;
        float hPav = h * 0.40f;
        float hGir = h * 0.50f;

        PoseStack.Pose p = pose.last();
        octFrustum(p, vc, 0, rx * 0.56f, rz * 0.56f, hPav, rx, rz, base, a, lt, 0.78f, 0.88f, !ghost, false, base);
        octFrustum(p, vc, hPav, rx, rz, hGir, rx, rz, ForgePixels.mix(mid, hi, 0.32f), a, lt, 0.88f, 0.98f, false, false, mid);
        int table = ForgePixels.mix(mid, hi, 0.42f);
        octFrustum(p, vc, hGir, rx, rz, h, rx * 0.62f, rz * 0.62f, mid, a, lt, 0.84f, 1.0f, false, true, table);

        if (!ghost) {
            float gy = h + Math.max(0.0005f, h * 0.012f);
            float gx0 = -rx * 0.32f;
            float gx1 = rx * 0.12f;
            float gz0 = -rz * 0.32f;
            float gz1 = -rz * 0.10f;
            ForgePixels.face(p, vc, gx0, gy, gz0, gx0, gy, gz1, gx1, gy, gz1, gx1, gy, gz0,
                ForgePixels.mix(hi, 0xFFFFFF, 0.40f), 1f, a, lt, 0, 1, 0);
        }
    }

    private static void drawScrap(PoseStack pose, VertexConsumer vc, float s, int[] pal,
                                  float temp, int light, boolean ghost, int a, int tint) {
        int dark = resolve(pal[0], temp, ghost, tint);
        int mid = resolve(pal[1], temp, ghost, tint);
        int hi = resolve(pal[2], temp, ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(8f));
        frustumSides(pose.last(), vc, 0, 0, 0, 0.42f * s, 0.35f * s, 0.044f * s, 0.37f * s, 0.30f * s,
            dark, a, lt, !ghost, true, mid);
        pose.popPose();

        pose.pushPose();
        pose.translate(-0.02f * s, 0.040f * s, -0.02f * s);
        pose.mulPose(Axis.YP.rotationDegrees(-14f));
        frustumSides(pose.last(), vc, 0, 0, 0, 0.33f * s, 0.27f * s, 0.044f * s, 0.27f * s, 0.21f * s,
            mid, a, lt, false, true, ForgePixels.mix(mid, hi, 0.45f));
        pose.popPose();

        pose.pushPose();
        pose.translate(0.03f * s, 0.080f * s, 0.02f * s);
        pose.mulPose(Axis.YP.rotationDegrees(22f));
        frustumSides(pose.last(), vc, 0, 0, 0, 0.21f * s, 0.15f * s, 0.038f * s, 0.14f * s, 0.10f * s,
            hi, a, lt, false, true, ForgePixels.mix(hi, 0xFFFFFF, 0.16f));
        pose.popPose();

        pose.pushPose();
        pose.translate(-0.135f * s, 0.008f * s, 0.075f * s);
        pose.mulPose(Axis.YP.rotationDegrees(-30f));
        frustumSides(pose.last(), vc, 0, 0, 0, 0.135f * s, 0.115f * s, 0.052f * s, 0.095f * s, 0.075f * s,
            mid, a, lt, false, true, hi);
        pose.popPose();
    }

    private static void drawNugget(PoseStack pose, VertexConsumer vc, float s, int[] pal,
                                   float temp, int light, boolean ghost, int a, int tint) {
        int mid = resolve(pal[1], temp, ghost, tint);
        int hi = resolve(pal[2], temp, ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(10f));
        frustumSides(pose.last(), vc, 0, 0, 0, 0.22f * s, 0.18f * s, 0.098f * s, 0.14f * s, 0.11f * s,
            mid, a, lt, !ghost, true, ForgePixels.mix(mid, hi, 0.5f));
        pose.popPose();

        pose.pushPose();
        pose.translate(0.062f * s, 0, 0.042f * s);
        pose.mulPose(Axis.YP.rotationDegrees(-25f));
        frustumSides(pose.last(), vc, 0, 0, 0, 0.13f * s, 0.11f * s, 0.072f * s, 0.08f * s, 0.068f * s,
            ForgePixels.shade(mid, 0.88f), a, lt, !ghost, true, mid);
        pose.popPose();
    }

    private static void drawChain(PoseStack pose, VertexConsumer vc, float rawS, int[] pal,
                                  float temp, int light, boolean ghost, int a, int tint) {
        float s = rawS * 1.18f;
        int dark = resolve(pal[0], temp, ghost, tint);
        int mid = resolve(pal[1], temp, ghost, tint);
        int hi = resolve(pal[2], temp, ghost, tint);
        int lt = ghost ? LightTexture.FULL_BRIGHT : ForgePixels.heatLight(light, temp);

        float lLen = 0.215f * s;
        float lWid = 0.125f * s;
        float barT = 0.033f * s;
        float barH = 0.036f * s;

        pose.pushPose();
        pose.translate(0.015f * s, 0, -0.145f * s);
        pose.mulPose(Axis.YP.rotationDegrees(14f));
        chainLink(pose.last(), vc, lLen, lWid, barT, barH, mid, hi, a, lt);
        pose.popPose();

        pose.pushPose();
        pose.translate(-0.015f * s, 0, 0.145f * s);
        pose.mulPose(Axis.YP.rotationDegrees(-16f));
        chainLink(pose.last(), vc, lLen, lWid, barT, barH, mid, hi, a, lt);
        pose.popPose();

        pose.pushPose();
        pose.translate(0, lWid * 0.52f, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-6f));
        pose.mulPose(Axis.ZP.rotationDegrees(68f));
        pose.translate(0, -barH * 0.5f, 0);
        chainLink(pose.last(), vc, lLen, lWid, barT, barH, dark, mid, a, lt);
        pose.popPose();
    }

    private static void chainLink(PoseStack.Pose p, VertexConsumer vc, float len, float wid, float barT, float barH,
                                  int col, int topCol, int a, int light) {
        float sx = (wid - barT) * 0.5f;
        float sz = (len - barT) * 0.5f;
        frustum(p, vc, -sx, 0, 0, barT, len, barH, barT * 0.88f, len * 0.96f, col, topCol, a, light);
        frustum(p, vc, sx, 0, 0, barT, len, barH, barT * 0.88f, len * 0.96f, col, topCol, a, light);
        frustum(p, vc, 0, 0, -sz, wid - barT * 0.4f, barT, barH, wid - barT * 0.8f, barT * 0.88f, col, topCol, a, light);
        frustum(p, vc, 0, 0, sz, wid - barT * 0.4f, barT, barH, wid - barT * 0.8f, barT * 0.88f, col, topCol, a, light);
    }

    // ---------------------------------------------------------------- quad primitives

    private static void topRect(PoseStack.Pose p, VertexConsumer vc, float cx, float y, float cz,
                                float w, float d, int col, int a, int light) {
        float x0 = cx - w * 0.5f;
        float x1 = cx + w * 0.5f;
        float z0 = cz - d * 0.5f;
        float z1 = cz + d * 0.5f;
        ForgePixels.face(p, vc, x0, y, z0, x0, y, z1, x1, y, z1, x1, y, z0, col, 1f, a, light, 0, 1, 0);
    }

    private static void frustum(PoseStack.Pose p, VertexConsumer vc, float cx, float y0, float cz,
                                float bw, float bd, float h, float tw, float td,
                                int col, int topCol, int a, int light) {
        frustumSides(p, vc, cx, y0, cz, bw, bd, h, tw, td, col, a, light, true, true, topCol);
    }

    private static void frustumSides(PoseStack.Pose p, VertexConsumer vc, float cx, float y0, float cz,
                                     float bw, float bd, float h, float tw, float td,
                                     int col, int a, int light, boolean drawBottom, boolean drawTop, int topCol) {
        float bx0 = cx - bw * 0.5f;
        float bx1 = cx + bw * 0.5f;
        float bz0 = cz - bd * 0.5f;
        float bz1 = cz + bd * 0.5f;
        float tx0 = cx - tw * 0.5f;
        float tx1 = cx + tw * 0.5f;
        float tz0 = cz - td * 0.5f;
        float tz1 = cz + td * 0.5f;
        float y1 = y0 + h;
        if (drawTop) {
            ForgePixels.face(p, vc, tx0, y1, tz0, tx0, y1, tz1, tx1, y1, tz1, tx1, y1, tz0, topCol, 1f, a, light, 0, 1, 0);
        }
        if (drawBottom) {
            ForgePixels.face(p, vc, bx0, y0, bz1, bx0, y0, bz0, bx1, y0, bz0, bx1, y0, bz1, col, 0.50f, a, light, 0, -1, 0);
        }
        quadAuto(p, vc, tx0, y1, tz0, bx0, y0, bz0, bx0, y0, bz1, tx0, y1, tz1, col, 0.72f, a, light);
        quadAuto(p, vc, tx1, y1, tz1, bx1, y0, bz1, bx1, y0, bz0, tx1, y1, tz0, col, 0.78f, a, light);
        quadAuto(p, vc, tx1, y1, tz0, bx1, y0, bz0, bx0, y0, bz0, tx0, y1, tz0, col, 0.84f, a, light);
        quadAuto(p, vc, tx0, y1, tz1, bx0, y0, bz1, bx1, y0, bz1, tx1, y1, tz1, col, 0.88f, a, light);
    }

    /** Elongated pointed-prow hexagonal prism (length along {@code Z}, tiny flat tips so every quad is non-degenerate). */
    private static void hexBarFrustum(PoseStack.Pose p, VertexConsumer vc, float y0, float w0, float l0,
                                      float y1, float w1, float l1, int col, int a, int light,
                                      float shadeBase, float shadeAlt, boolean drawBottom, boolean drawTop, int topCol) {
        float[] bx = new float[8];
        float[] bz = new float[8];
        float[] tx = new float[8];
        float[] tz = new float[8];
        fillHexBarRing(w0, l0, bx, bz);
        fillHexBarRing(w1, l1, tx, tz);
        ringFrustum(p, vc, y0, bx, bz, y1, tx, tz, col, a, light, shadeBase, shadeAlt, drawBottom, drawTop, topCol);
    }

    private static void fillHexBarRing(float w, float l, float[] rx, float[] rz) {
        float hw = w * 0.5f;
        float htw = Math.max(0.001f, w * 0.08f);
        float zb = l * 0.27f;
        float zt = l * 0.50f;
        rx[0] = hw;   rz[0] = -zb;
        rx[1] = htw;  rz[1] = -zt;
        rx[2] = -htw; rz[2] = -zt;
        rx[3] = -hw;  rz[3] = -zb;
        rx[4] = -hw;  rz[4] = zb;
        rx[5] = -htw; rz[5] = zt;
        rx[6] = htw;  rz[6] = zt;
        rx[7] = hw;   rz[7] = zb;
    }

    private static void octFrustum(PoseStack.Pose p, VertexConsumer vc, float y0, float rx0, float rz0,
                                   float y1, float rx1, float rz1, int col, int a, int light,
                                   float shadeBase, float shadeAlt, boolean drawBottom, boolean drawTop, int topCol) {
        float[] bx = new float[8];
        float[] bz = new float[8];
        float[] tx = new float[8];
        float[] tz = new float[8];
        for (int i = 0; i < 8; i++) {
            bx[i] = OCT_X[i] * rx0;
            bz[i] = OCT_Z[i] * rz0;
            tx[i] = OCT_X[i] * rx1;
            tz[i] = OCT_Z[i] * rz1;
        }
        ringFrustum(p, vc, y0, bx, bz, y1, tx, tz, col, a, light, shadeBase, shadeAlt, drawBottom, drawTop, topCol);
    }

    private static void ringFrustum(PoseStack.Pose p, VertexConsumer vc, float y0, float[] bx, float[] bz,
                                    float y1, float[] tx, float[] tz, int col, int a, int light,
                                    float shadeBase, float shadeAlt, boolean drawBottom, boolean drawTop, int topCol) {
        for (int i = 0; i < 8; i++) {
            int j = (i + 1) & 7;
            float sh = (i & 1) == 0 ? shadeBase : shadeAlt;
            quadAuto(p, vc, tx[i], y1, tz[i], bx[i], y0, bz[i], bx[j], y0, bz[j], tx[j], y1, tz[j], col, sh, a, light);
        }
        if (drawTop) {
            ringCap(p, vc, y1, tx, tz, topCol, 1f, a, light, true);
        }
        if (drawBottom) {
            ringCap(p, vc, y0, bx, bz, col, 0.50f, a, light, false);
        }
    }

    private static void ringCap(PoseStack.Pose p, VertexConsumer vc, float y, float[] rx, float[] rz,
                                int col, float shade, int a, int light, boolean up) {
        float ny = up ? 1f : -1f;
        for (int[] st : OCT_STRIPS) {
            int i0 = up ? st[0] : st[3];
            int i1 = up ? st[1] : st[2];
            int i2 = up ? st[2] : st[1];
            int i3 = up ? st[3] : st[0];
            ForgePixels.face(p, vc,
                rx[i0], y, rz[i0], rx[i1], y, rz[i1], rx[i2], y, rz[i2], rx[i3], y, rz[i3],
                col, shade, a, light, 0, ny, 0);
        }
    }

    private static void quadAuto(PoseStack.Pose p, VertexConsumer vc,
                                 float x0, float y0, float z0, float x1, float y1, float z1,
                                 float x2, float y2, float z2, float x3, float y3, float z3,
                                 int col, float shade, int a, int light) {
        float e1x = x1 - x0;
        float e1y = y1 - y0;
        float e1z = z1 - z0;
        float e2x = x2 - x0;
        float e2y = y2 - y0;
        float e2z = z2 - z0;
        float nx = e1y * e2z - e1z * e2y;
        float ny = e1z * e2x - e1x * e2z;
        float nz = e1x * e2y - e1y * e2x;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len > 1e-6f) {
            nx /= len;
            ny /= len;
            nz /= len;
        } else {
            nx = 0f;
            ny = 1f;
            nz = 0f;
        }
        ForgePixels.face(p, vc, x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, col, shade, a, light, nx, ny, nz);
    }

    // ---------------------------------------------------------------- colours & lighting

    /** Boosts inlaid rune/core temperature only while the piece is actually heated, so cold items keep their cold look. */
    private static float hotAccent(float temp, float boost) {
        if (temp <= 260f) {
            return temp;
        }
        float ramp = Mth.clamp((temp - 260f) / 180f, 0f, 1f);
        return temp + boost * ramp;
    }

    private static int minEmissive(int packedLight, int minBlock) {
        return LightTexture.pack(
            Math.max(LightTexture.block(packedLight), minBlock),
            Math.max(LightTexture.sky(packedLight), minBlock / 2)
        );
    }

    private static int resolve(int rgb, float temp, boolean ghost, int tint) {
        return ghost ? ForgePixels.mix(rgb & 0xFFFFFF, tint, 0.70f) : ForgePixels.glow(rgb, temp);
    }

    /** Returns {@code {dark/rock, mid/main, bright/accent}} RGB for {@code item}. */
    private static int[] palette(Item item, Kind kind) {
        int[] cached = PALETTES.get(item);
        if (cached != null) {
            return cached;
        }
        int[] known = knownPalette(item);
        if (known != null) {
            PALETTES.put(item, known);
            return known;
        }
        if (kind == Kind.NUGGET) {
            int bar = ForgePixels.barColour(item);
            int[] out = new int[] {ForgePixels.shade(bar, 0.72f), bar, ForgePixels.mix(bar, 0xFFFFFF, 0.25f)};
            PALETTES.put(item, out);
            return out;
        }
        int[] sampled = samplePalette(item, kind == Kind.RAW_ORE);
        PALETTES.put(item, sampled);
        return sampled;
    }

    private static int[] knownPalette(Item item) {
        if (item == Items.RAW_IRON) {
            return new int[] {0x7C6B5E, 0xC9B199, 0xE7D7C8};
        }
        if (item == Items.RAW_GOLD) {
            return new int[] {0x7A4F1C, 0xEBB82A, 0xFFE66D};
        }
        if (item == Items.RAW_COPPER) {
            return new int[] {0x7B4C38, 0xD67648, 0x48BC94};
        }
        if (item == Items.NETHERITE_SCRAP) {
            return new int[] {0x312628, 0x4E3D3C, 0x735B52};
        }
        if (item == Items.COAL) {
            return new int[] {0x1E1D21, 0x2F2E34, 0x44424A};
        }
        if (item == Items.CHARCOAL) {
            return new int[] {0x26211D, 0x3B332B, 0x52463B};
        }
        if (item == Items.FLINT) {
            return new int[] {0x2A2C32, 0x4B4E57, 0x787D8A};
        }
        if (item == Items.CHAIN) {
            return new int[] {0x3A414B, 0x57616F, 0x808D9E};
        }
        if (item == Items.DIAMOND) {
            return new int[] {0x1C98A0, 0x4AE6DF, 0xB8FFF9};
        }
        if (item == Items.EMERALD) {
            return new int[] {0x107E3E, 0x22D664, 0x9EFFC0};
        }
        if (item == Items.LAPIS_LAZULI) {
            return new int[] {0x1C347C, 0x305ED0, 0x7EA4FF};
        }
        if (item == Items.AMETHYST_SHARD) {
            return new int[] {0x663A9E, 0xA66EE8, 0xE8C8FF};
        }
        if (item == Items.QUARTZ) {
            return new int[] {0xB8AFA4, 0xE4DDD4, 0xFFFFFF};
        }
        if (item == Items.PRISMARINE_SHARD || item == Items.PRISMARINE_CRYSTALS) {
            return new int[] {0x3E7E72, 0x74C4B4, 0xC6F6EC};
        }
        if (item == Items.ECHO_SHARD) {
            return new int[] {0x0C3A44, 0x16808A, 0x5CE0DF};
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        if ("mod_template".equals(key.getNamespace())) {
            return switch (key.getPath()) {
                case "raw_sunbrass" -> new int[] {0x686058, 0xE4962A, 0xFFD466};
                case "glacite_shard" -> new int[] {0x2674B2, 0x6AC8F2, 0xE2FAFF};
                case "verdantite_chunk" -> new int[] {0x444E4E, 0x2FBE6E, 0x9EF6C0};
                case "astralite_fragment" -> new int[] {0x4B2284, 0x9A56E8, 0xF0CCFF};
                case "draconite_clump" -> new int[] {0x281F24, 0xE22C44, 0xFFC64E};
                case "sunbrass_core" -> new int[] {0x9C5214, 0xF0A02E, 0xFFE684};
                case "glacite_heart" -> new int[] {0x2268A8, 0x5CC4F4, 0xD8F8FF};
                case "verdantite_gem" -> new int[] {0x127844, 0x32CE78, 0xA8FFCC};
                case "astralite_singularity" -> new int[] {0x461E7E, 0x9E58F0, 0xF0C8FF};
                case "draconite_ruby" -> new int[] {0x881424, 0xE6324A, 0xFFAC70};
                default -> null;
            };
        }
        if ("loot_n_explore".equals(key.getNamespace())) {
            return switch (key.getPath()) {
                case "frozen_chain" -> new int[] {0x3A5E7A, 0x68A0C8, 0xBCE4FF};
                case "glacier_shard" -> new int[] {0x2A6AA4, 0x64BCEE, 0xD4F4FF};
                case "charged_amethyst" -> new int[] {0x5A2C9E, 0xB868FF, 0xF6D4FF};
                case "withered_obsidian_shard" -> new int[] {0x1C1420, 0x3E2C46, 0x7A5C84};
                default -> null;
            };
        }
        return null;
    }

    /** Samples dark/mid/bright colours straight from the item's sprite so any modded ore or gem matches its icon. */
    private static int[] samplePalette(Item item, boolean preferMutedRock) {
        ForgePixels.Picture pic = ForgePixels.picture(item);
        if (pic == null) {
            return new int[] {0x5A5E66, 0x9CA2AC, 0xD4DAE2};
        }
        int[] src = pic.argb();
        long[] packed = new long[src.length];
        int n = 0;
        for (int c : src) {
            if ((c >>> 24) <= 24) {
                continue;
            }
            int r = (c >> 16) & 0xFF;
            int g = (c >> 8) & 0xFF;
            int b = c & 0xFF;
            int lum = (r * 77 + g * 150 + b * 29) >> 8;
            if (lum < 26) {
                continue; // skip dark pixel-art outline
            }
            packed[n++] = ((long) lum << 32) | (c & 0xFFFFFFL);
        }
        if (n == 0) {
            return new int[] {0x484B52, 0x7A808A, 0xB0B6C0};
        }
        Arrays.sort(packed, 0, n);
        int dark = avgBand(packed, n, 0, Math.max(1, (int) (n * 0.32f)), preferMutedRock, false);
        int mid = avgBand(packed, n, (int) (n * 0.35f), Math.max(1, (int) (n * 0.78f)), false, true);
        int hi = avgBand(packed, n, (int) (n * 0.80f), n, false, false);
        if (preferMutedRock) {
            dark = ForgePixels.shade(dark, 0.82f);
        } else {
            dark = ForgePixels.shade(dark, 1.08f);
            mid = ForgePixels.shade(mid, 1.14f);
            hi = ForgePixels.mix(hi, 0xFFFFFF, 0.22f);
        }
        return new int[] {dark, mid, hi};
    }

    private static int avgBand(long[] packed, int limit, int from, int to, boolean preferLowSat, boolean preferHighSat) {
        int start = Math.max(0, Math.min(from, limit - 1));
        int end = Math.max(start + 1, Math.min(to, limit));
        double sr = 0;
        double sg = 0;
        double sb = 0;
        double sw = 0;
        for (int i = start; i < end; i++) {
            int c = (int) packed[i];
            int r = (c >> 16) & 0xFF;
            int g = (c >> 8) & 0xFF;
            int b = c & 0xFF;
            int mx = Math.max(r, Math.max(g, b));
            int mn = Math.min(r, Math.min(g, b));
            double sat = mx == 0 ? 0.0 : (mx - mn) / (double) mx;
            double w = preferHighSat ? (0.25 + sat * sat * 3.0)
                : preferLowSat ? (0.35 + (1.0 - sat) * 1.8)
                : 1.0;
            sr += r * w;
            sg += g * w;
            sb += b * w;
            sw += w;
        }
        int r = Mth.clamp((int) Math.round(sr / sw), 0, 255);
        int g = Mth.clamp((int) Math.round(sg / sw), 0, 255);
        int b = Mth.clamp((int) Math.round(sb / sw), 0, 255);
        return (r << 16) | (g << 8) | b;
    }
}
