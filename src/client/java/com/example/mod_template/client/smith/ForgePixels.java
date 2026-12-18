package com.example.mod_template.client.smith;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.mixin.client.SpriteContentsAccessor;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Draws an item as a slab of little cubes, one per pixel of its picture, so the forge can show it the way a smith sees
 * it: a rough lump of metal that takes the weapon's shape blow by blow, glowing with its heat, with the spot to strike
 * next shining on the metal itself.
 *
 * <p>Drawing works in pixel space: x across the picture, z down it, y up from the anvil (one pixel thick). The caller
 * puts the picture's centre where it lies and scales one pixel to its size in the world.
 */
public final class ForgePixels {

    public static final ResourceLocation WHITE = ModTemplate.id("textures/misc/white.png");

    private ForgePixels() {
    }

    /** An item's picture, pixel by pixel (ARGB; alpha 0 is empty). */
    public record Picture(int w, int h, int[] argb, Object key) {
        public boolean solid(int x, int y) {
            return x >= 0 && y >= 0 && x < w && y < h && (argb[y * w + x] >>> 24) > 24;
        }

        public int size() {
            return Math.max(w, h);
        }
    }

    /**
     * How a picture is beaten out of a blank: its pixels split into as many bands as the blank takes strikes, the
     * order the bands are worked in, the spot of each band, the rough metal around the unworked ones, and the colour of
     * raw metal.
     */
    public static final class Forming {
        final Picture pic;
        final int bands;
        /** Band of every pixel of the picture and of the rough metal around it; -1 for none. */
        final int[] band;
        /** 0 inside the picture, 1 or 2 for rough metal that far out, -1 empty. */
        final byte[] rim;
        /** When each band is worked: rank[band] = 0 for the first strike. */
        final int[] rank;
        /** The pixel to strike for each band. */
        final int[] spot;
        final int raw;
        /** The colour of beaten metal: the picture's own steel, so a worked band is bright metal, never wood or cloth. */
        final int metal;
        /** The diagonal key (x - y) of the grip end and of the tip: how far along the piece a pixel lies. */
        final int keyMin;
        final int keyMax;

        private Forming(Picture pic, int bands, int[] band, byte[] rim, int[] rank, int[] spot, int raw, int metal,
                        int keyMin, int keyMax) {
            this.pic = pic;
            this.bands = bands;
            this.band = band;
            this.rim = rim;
            this.rank = rank;
            this.spot = spot;
            this.raw = raw;
            this.metal = metal;
            this.keyMin = keyMin;
            this.keyMax = keyMax;
        }

        /** How far along the piece, grip 0 to tip 1, pixel (x, y) lies. */
        public float along(int x, int y) {
            return keyMax == keyMin ? 0.5f : (x - y - keyMin) / (float) (keyMax - keyMin);
        }

        /** How many marks the piece is beaten out in. */
        public int markCount() {
            return bands;
        }

        /** The pixel (index into the picture) to strike when {@code done} strikes are made, or -1. */
        public int spotAt(int done) {
            if (done < 0 || done >= bands) {
                return -1;
            }
            for (int b = 0; b < bands; b++) {
                if (rank[b] == done) {
                    return spot[b];
                }
            }
            return -1;
        }

        public Picture picture() {
            return pic;
        }

        /**
         * The blade's pixel this far along it (grip 0 to tip 1) and this far across it (0 one edge, 1 the other): for
         * the Seal of Legend's runes and sparks.
         */
        public int pixelAt(float u, float v) {
            int w = pic.w();
            List<Integer> near = new ArrayList<>();
            int nearest = -1;
            float nearestD = Float.MAX_VALUE;
            for (int i = 0; i < band.length; i++) {
                if (band[i] < 0 || rim[i] != 0) {
                    continue;
                }
                float d = Math.abs(along(i % w, i / w) - u);
                if (d <= 0.05f) {
                    near.add(i);
                }
                if (d < nearestD) {
                    nearestD = d;
                    nearest = i;
                }
            }
            if (near.isEmpty()) {
                return nearest;
            }
            near.sort((a, b) -> Integer.compare(a % w + a / w, b % w + b / w));
            return near.get(Math.round(Mth.clamp(v, 0f, 1f) * (near.size() - 1)));
        }
    }

    /**
     * Which pixels of a piece's picture are its fittings, put on cold after the quench, and the order they go on in:
     * the grip and straps (the wood and leather browns) and the rest (stones, trophies: every other colour that is
     * not metal), each from the grip end on toward the tip.
     */
    public static final class Fitting {
        final Picture pic;
        /** 0 the grip, 1 stones and the rest, -1 metal or empty. */
        final byte[] group;
        /** A fitting pixel's place within its group, from the grip end on. */
        final int[] order;
        final int[] size;
        /** Both kinds of fitting share one set of pixels (the picture shows only one of them). */
        final boolean merged;

        private Fitting(Picture pic, byte[] group, int[] order, int[] size, boolean merged) {
            this.pic = pic;
            this.group = group;
            this.order = order;
            this.size = size;
            this.merged = merged;
        }

        /**
         * How many pixels of each group show, for these fitted units ({grip fitted, grip needed, rest fitted, rest
         * needed}).
         */
        public int[] revealed(int[] units) {
            int[] out = new int[2];
            if (merged) {
                int need = units[1] + units[3];
                int done = units[0] + units[2];
                int n = need <= 0 ? 0 : Math.round(Math.max(size[0], size[1]) * done / (float) need);
                out[0] = n;
                out[1] = n;
                return out;
            }
            for (int g = 0; g < 2; g++) {
                out[g] = units[g * 2 + 1] <= 0 ? size[g] : Math.round(size[g] * units[g * 2] / (float) units[g * 2 + 1]);
            }
            return out;
        }
    }

    private static final Map<Item, Picture> PICTURES = new HashMap<>();
    private static final Map<String, Forming> FORMINGS = new HashMap<>();
    private static final Map<String, Fitting> FITTINGS = new HashMap<>();

    // ---------------------------------------------------------------- pictures

    /** The item's flat picture, or null when its model is not a flat sprite (a block, a 3D model). */
    @Nullable
    public static Picture picture(Item item) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getItemRenderer().getItemModelShaper().getItemModel(item);
        if (model == null) {
            return null;
        }
        TextureAtlasSprite particle = model.getParticleIcon();
        Picture cached = PICTURES.get(item);
        if (cached != null && cached.key() == particle) {
            return cached.w() == 0 ? null : cached;
        }
        Picture built = build(new ItemStack(item), model);
        if (built == null) {
            PICTURES.put(item, new Picture(0, 0, new int[0], particle));
            return null;
        }
        Picture keyed = new Picture(built.w(), built.h(), built.argb(), particle);
        PICTURES.put(item, keyed);
        FORMINGS.keySet().removeIf(k -> k.startsWith(BuiltInRegistries.ITEM.getKey(item) + "#"));
        return keyed;
    }

    @Nullable
    private static Picture build(ItemStack stack, BakedModel model) {
        List<BakedQuad> layers = new ArrayList<>();
        try {
            for (BakedQuad q : model.getQuads(null, null, RandomSource.create(42L))) {
                if (q.getDirection() == Direction.SOUTH && coversFace(q)) {
                    layers.add(q);
                }
            }
        } catch (RuntimeException e) {
            return null;
        }
        if (layers.isEmpty()) {
            return null;
        }
        int w = 0;
        int h = 0;
        for (BakedQuad q : layers) {
            w = Math.max(w, q.getSprite().contents().width());
            h = Math.max(h, q.getSprite().contents().height());
        }
        if (w <= 0 || h <= 0 || w > 128 || h > 128) {
            return null;
        }
        int[] out = new int[w * h];
        for (BakedQuad q : layers) {
            NativeImage img;
            try {
                img = ((SpriteContentsAccessor) q.getSprite().contents()).mod_template$originalImage();
            } catch (RuntimeException e) {
                return null;
            }
            if (img == null) {
                return null;
            }
            int sw = q.getSprite().contents().width();
            int sh = q.getSprite().contents().height();
            net.minecraft.client.color.item.ItemColor colors = q.isTinted()
                ? net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry.ITEM.get(stack.getItem()) : null;
            int tint = colors == null ? -1 : colors.getColor(stack, q.getTintIndex());
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int abgr;
                    try {
                        abgr = img.getPixelRGBA(x * sw / w, y * sh / h);
                    } catch (RuntimeException e) {
                        return null;
                    }
                    int a = abgr >>> 24;
                    if (a < 25) {
                        continue;
                    }
                    int r = abgr & 0xFF;
                    int g = (abgr >>> 8) & 0xFF;
                    int b = (abgr >>> 16) & 0xFF;
                    if (tint != -1) {
                        r = r * ((tint >> 16) & 0xFF) / 255;
                        g = g * ((tint >> 8) & 0xFF) / 255;
                        b = b * (tint & 0xFF) / 255;
                    }
                    out[y * w + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
                }
            }
        }
        boolean any = false;
        for (int c : out) {
            any |= c != 0;
        }
        return any ? new Picture(w, h, out, null) : null;
    }

    /** A quad of a flat item: the whole 0..1 square facing the viewer. */
    private static boolean coversFace(BakedQuad q) {
        int[] v = q.getVertices();
        int stride = v.length / 4;
        float minX = 9;
        float maxX = -9;
        float minY = 9;
        float maxY = -9;
        for (int i = 0; i < 4; i++) {
            float x = Float.intBitsToFloat(v[i * stride]);
            float y = Float.intBitsToFloat(v[i * stride + 1]);
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
        }
        return minX < 0.01f && maxX > 0.99f && minY < 0.01f && maxY > 0.99f;
    }

    // ---------------------------------------------------------------- forming

    /** The marks of a piece forged in {@code strikes} steps: all but the last, which is the tempering. */
    public static int marksOf(int strikes) {
        return com.example.mod_template.smith.ForgeWork.marksOf(strikes);
    }

    /** How {@code item}'s picture is beaten out in {@code strikes} steps: one band per mark, grip to tip. */
    @Nullable
    public static Forming forming(Item item, int strikes) {
        Picture pic = picture(item);
        if (pic == null || strikes <= 0) {
            return null;
        }
        strikes = marksOf(strikes);
        String key = BuiltInRegistries.ITEM.getKey(item) + "#" + strikes;
        Forming f = FORMINGS.get(key);
        if (f == null || f.pic != pic) {
            f = buildForming(pic, strikes, key.hashCode());
            FORMINGS.put(key, f);
        }
        return f;
    }

    /**
     * Whether a pixel of a weapon's picture is metal: steel greys and the gold of a guard are, the wood, leather and
     * cloth of a grip and the stones set in it are not. Those are fitted after the quench, so the forge shows the bare
     * blade.
     */
    static boolean metalLike(int c) {
        int r = (c >> 16) & 0xFF;
        int g = (c >> 8) & 0xFF;
        int b = c & 0xFF;
        int hi = Math.max(r, Math.max(g, b));
        int lo = Math.min(r, Math.min(g, b));
        if (hi - lo <= Math.max(18, hi * 0.3f)) {
            return true; // grey: steel, iron, netherite, the dark outline
        }
        // gold and brass: bright yellow, not the dull brown of wood and leather
        if (r > 150 && g > 105 && b < g * 0.75f && (0.3f * r + 0.59f * g + 0.11f * b) > 120) {
            return true;
        }
        // the deep orange shading of gold and copper: as saturated as paint, which wood and leather never are
        float sat = (hi - lo) / (float) hi;
        float hue = r >= g && g >= b ? 60f * (g - b) / Math.max(1, hi - lo) : -1;
        return hue >= 18f && hue <= 55f && sat >= 0.86f && hi > 60;
    }

    private static Forming buildForming(Picture pic, int strikes, long seed) {
        int w = pic.w();
        int h = pic.h();
        // Standalone forging forms the full silhouette of the weapon, shield, or armor (never stripping grips/shafts/gems!).
        boolean[] keep = new boolean[w * h];
        List<Integer> shape = new ArrayList<>();
        for (int i = 0; i < w * h; i++) {
            if (pic.solid(i % w, i / w)) {
                keep[i] = true;
                shape.add(i);
            }
        }
        // bands run across the blade: sort along the picture's diagonal, from the grip to the tip
        shape.sort((a, b) -> {
            int ka = (a % w - a / w) * 4096 + (a % w + a / w);
            int kb = (b % w - b / w) * 4096 + (b % w + b / w);
            return Integer.compare(ka, kb);
        });
        int bands = Math.max(1, Math.min(strikes, shape.size()));
        int[] band = new int[w * h];
        byte[] rim = new byte[w * h];
        Arrays.fill(band, -1);
        Arrays.fill(rim, (byte) -1);
        for (int r = 0; r < shape.size(); r++) {
            int i = shape.get(r);
            band[i] = r * bands / shape.size();
            rim[i] = 0;
        }
        // Subtle 1-pixel hammered burr around unworked edges on the anvil (never bloated 2-pixel blobs)
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                if (rim[i] == 0) {
                    continue;
                }
                int best = -1;
                int bestD = 99;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = x + dx;
                        int ny = y + dy;
                        if (nx >= 0 && ny >= 0 && nx < w && ny < h && keep[ny * w + nx]) {
                            int d = Math.abs(dx) + Math.abs(dy);
                            if (d < bestD) {
                                bestD = d;
                                best = ny * w + nx;
                            }
                        }
                    }
                }
                if (best >= 0 && bestD == 1) {
                    band[i] = band[best];
                    rim[i] = 1;
                }
            }
        }
        // the bands are worked from the grip to the tip, as the marks run along the piece
        int[] rank = new int[bands];
        for (int b = 0; b < bands; b++) {
            rank[b] = b;
        }
        // each band's spot: the inner pixel nearest the band's middle
        int[] spot = new int[bands];
        for (int b = 0; b < bands; b++) {
            double cx = 0;
            double cy = 0;
            int n = 0;
            for (int i : shape) {
                if (band[i] == b) {
                    cx += i % w;
                    cy += i / w;
                    n++;
                }
            }
            cx /= Math.max(1, n);
            cy /= Math.max(1, n);
            int best = -1;
            double bestScore = Double.MAX_VALUE;
            for (int i : shape) {
                if (band[i] != b) {
                    continue;
                }
                int x = i % w;
                int y = i / w;
                int inner = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = x + dx;
                        int ny = y + dy;
                        inner += nx >= 0 && ny >= 0 && nx < w && ny < h && keep[ny * w + nx] ? 1 : 0;
                    }
                }
                double score = (x - cx) * (x - cx) + (y - cy) * (y - cy) - inner * 0.6;
                if (score < bestScore) {
                    bestScore = score;
                    best = i;
                }
            }
            spot[b] = best;
        }
        // raw metal: the picture's own colour, dulled
        long sr = 0;
        long sg = 0;
        long sb = 0;
        for (int i : shape) {
            int c = pic.argb()[i];
            sr += (c >> 16) & 0xFF;
            sg += (c >> 8) & 0xFF;
            sb += c & 0xFF;
        }
        int n = Math.max(1, shape.size());
        float r = sr / (float) n;
        float g = sg / (float) n;
        float b = sb / (float) n;
        float grey = 0.3f * r + 0.59f * g + 0.11f * b;
        int raw = rgb(Mth.lerp(0.5f, r, grey) * 0.78f, Mth.lerp(0.5f, g, grey) * 0.78f, Mth.lerp(0.5f, b, grey) * 0.8f);
        // beaten metal: the average of the picture's grey, steely pixels (not the grip's wood or leather)
        long mr = 0;
        long mg = 0;
        long mb = 0;
        int mn = 0;
        int keyMin = Integer.MAX_VALUE;
        int keyMax = Integer.MIN_VALUE;
        for (int i : shape) {
            int c = pic.argb()[i];
            int cr = (c >> 16) & 0xFF;
            int cg = (c >> 8) & 0xFF;
            int cb = c & 0xFF;
            int hi = Math.max(cr, Math.max(cg, cb));
            int lo = Math.min(cr, Math.min(cg, cb));
            if (hi > 60 && hi - lo < hi * 0.28f) {
                mr += cr;
                mg += cg;
                mb += cb;
                mn++;
            }
            keyMin = Math.min(keyMin, i % w - i / w);
            keyMax = Math.max(keyMax, i % w - i / w);
        }
        int metal = mn < 3 ? shade(raw, 1.25f) : rgb(mr / (float) mn, mg / (float) mn, mb / (float) mn);
        return new Forming(pic, bands, band, rim, rank, spot, raw, metal, keyMin, keyMax);
    }

    /** The wood and leather of a grip: a dull warm brown, not the bright yellow of gold or the red of a ruby. */
    static boolean brownish(int c) {
        float r = ((c >> 16) & 0xFF) / 255f;
        float g = ((c >> 8) & 0xFF) / 255f;
        float b = (c & 0xFF) / 255f;
        float hi = Math.max(r, Math.max(g, b));
        float lo = Math.min(r, Math.min(g, b));
        if (hi <= 0 || hi - lo < 0.06f || r < g || g < b * 0.9f) {
            return false;
        }
        float hue = 60f * (g - b) / (hi - lo); // red is the highest here: 0 red .. 60 yellow
        return hue >= 9f && hue <= 52f && hi < 0.9f;
    }

    /**
     * The fitting pixels of {@code item}'s picture, for a piece whose fittings are of these kinds. For armour
     * ({@code whole}) it is all of it: a plate comes off the anvil plain metal, and its straps, lining, trim and paint go
     * on over it, from the top down, until it is the finished piece.
     */
    @Nullable
    public static Fitting fitting(Item item, boolean grips, boolean rest, boolean whole) {
        Picture pic = picture(item);
        if (pic == null) {
            return null;
        }
        String key = BuiltInRegistries.ITEM.getKey(item) + "#" + grips + rest + whole;
        Fitting f = FITTINGS.get(key);
        if (f == null || f.pic != pic) {
            f = whole ? buildWholeFitting(pic) : buildFitting(pic, grips, rest);
            FITTINGS.put(key, f);
        }
        return f;
    }

    private static Fitting buildWholeFitting(Picture pic) {
        int w = pic.w();
        int n = w * pic.h();
        byte[] group = new byte[n];
        int[] order = new int[n];
        Arrays.fill(group, (byte) -1);
        int count = 0;
        for (int i = 0; i < n; i++) {
            if (pic.solid(i % w, i / w)) {
                group[i] = 0;
                order[i] = count++; // row by row, from the top
            }
        }
        return new Fitting(pic, group, order, new int[] {count, count}, true);
    }

    private static Fitting buildFitting(Picture pic, boolean grips, boolean rest) {
        int w = pic.w();
        int n = w * pic.h();
        byte[] group = new byte[n];
        Arrays.fill(group, (byte) -1);
        int[] count = new int[2];
        for (int i = 0; i < n; i++) {
            int c = pic.argb()[i];
            if (!pic.solid(i % w, i / w) || metalLike(c)) {
                continue;
            }
            int g = brownish(c) ? 0 : 1;
            group[i] = (byte) g;
            count[g]++;
        }
        boolean merged = false;
        if (!grips || !rest || count[0] == 0 || count[1] == 0) {
            // one kind of fitting, or a picture that shows one kind: every fitting pixel is one group
            int to = grips && !rest ? 0 : !grips && rest ? 1 : count[0] >= count[1] ? 0 : 1;
            merged = grips && rest;
            for (int i = 0; i < n; i++) {
                if (group[i] >= 0) {
                    group[i] = (byte) to;
                }
            }
            count[to] += count[1 - to];
            count[1 - to] = merged ? count[to] : 0;
        }
        int[] order = new int[n];
        for (int g = 0; g < 2; g++) {
            List<Integer> px = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                if (group[i] == g) {
                    px.add(i);
                }
            }
            // from the grip end (bottom left) on toward the tip
            px.sort((a, b) -> Integer.compare((a % w - a / w) * 4096 + (a % w + a / w), (b % w - b / w) * 4096 + (b % w + b / w)));
            for (int r = 0; r < px.size(); r++) {
                order[px.get(r)] = r;
            }
        }
        return new Fitting(pic, group, order, count, merged);
    }

    /** A forged blade's pixel, all of it beaten metal (for the dev sheets), or 0. */
    public static int formedMetal(Forming forming, int metal, int i) {
        if (forming.band[i] < 0 || forming.rim[i] != 0) {
            return 0;
        }
        int own = forming.pic.argb()[i];
        float lum = (0.3f * ((own >> 16) & 0xFF) + 0.59f * ((own >> 8) & 0xFF) + 0.11f * (own & 0xFF)) / 255f;
        return shade(metal < 0 ? forming.metal : metal, 0.62f + 0.6f * lum);
    }

    /**
     * A bare blade's pixel at rest: its own colour where it is metal or a fitting that is on, the bare metal of the
     * forged blade where a fitting is still to come over it, 0 for nothing.
     */
    public static int bareColour(Picture pic, @Nullable Forming forming, int metal, Fitting fit, int[] revealed, int i) {
        if (!pic.solid(i % pic.w(), i / pic.w())) {
            return 0;
        }
        int own = pic.argb()[i] & 0xFFFFFF;
        int g = fit.group[i];
        if (g < 0 || fit.order[i] < revealed[g]) {
            return own == 0 ? 0x010101 : own;
        }
        if (forming != null && forming.band[i] >= 0 && forming.rim[i] == 0) {
            float lum = (0.3f * ((own >> 16) & 0xFF) + 0.59f * ((own >> 8) & 0xFF) + 0.11f * (own & 0xFF)) / 255f;
            return shade(metal < 0 ? forming.metal : metal, 0.62f + 0.6f * lum);
        }
        return 0;
    }

    // ---------------------------------------------------------------- drawing

    /** A strike's grade 0..3 (spoiled, rough, fine, exquisite): the colour its mark keeps on the metal. */
    public static final int[] SCORE_COLOUR = {0xC84640, 0xC88C42, 0xE2DFD8, 0xFFD048};

    /**
     * The forging game drawn on the metal itself (after the EdenProfessions anvil): the live mark, with a square
     * closing in on its white heart; the marks already struck, each one pixel in its grade's colour; and while
     * tempering, the hot spots of the pass, the line of light sweeping from the grip to the tip, the warmth of the
     * sparks before it.
     */
    public static final class Overlay {
        /** The live mark's heart (pixel index), or -1. */
        public int mark = -1;
        /** Upcoming mark preview shown during lead-in/gap so the smith can aim ahead, or -1. */
        public int nextMark = -1;
        /** How far the live mark has run: the square lies on the frame at 0.5, closes into the heart at 1. */
        public float share;
        public float zone;
        public float core;
        /** Struck marks: pixel index and grade, side by side. */
        public int[] scored = new int[0];
        /** The tempering line along the piece (0 grip .. 1 tip), or -1. */
        public float line = -1;
        /** This pass's hot spots: from, to (along the piece), and whether each was struck. */
        public float[] windows = new float[0];
        public boolean[] hit = new boolean[0];
        /** Warmth of the sparks before the tempering, 0..1. */
        public float warm;
        /** A stray blow's red flash, 0..1. */
        public float stray;
        // the Seal of Legend
        /** The seal is being played: the blade glows gold. */
        public boolean legend;
        /** The runes' pixels, their recall scores (-1 not yet, 0 failed, 1..3), the one lit now (-1 none). */
        public int[] runes = new int[0];
        public int[] runeScores = new int[0];
        public int runeLit = -1;
        /** The runes are dark and waiting to be struck back. */
        public boolean runeRecall;
        /** The spark after the live one, shown faintly, or -1. */
        public int nextSpark = -1;
        /** The golden seals of the blade and how many are cracked. */
        public int seals;
        public int cracked;
    }

    /** How to draw a picture. */
    public static final class Look {
        @Nullable
        Overlay game;
        /** Strikes made, for a blank being forged; -1 for a finished piece. */
        int done = -1;
        float temp = ForgeMetalLogic.AMBIENT_TEMP_C;
        /** The heat the metal can be worked at: from here on it shimmers. 0 for no shimmer. */
        float workable;
        int light = LightTexture.FULL_BRIGHT;
        /** Below 1: a see-through ghost tinted {@link #tint}. */
        float alpha = 1f;
        int tint = 0xFFFFFF;
        /** The pixel to strike (index), or -1. */
        int spot = -1;
        float time;
        /** Only these pixels are drawn (one piece of metal, as tongs hold it), or null for all. */
        @Nullable
        boolean[] only;
        /** A bare blade: its fitting pixels, how many of each group show, from which one they just went on, and how far. */
        @Nullable
        Fitting fit;
        int[] revealed = {0, 0};
        /** The colour of the metal the piece is forged of (its ingot's), or -1 for the picture's own steel. */
        int metal = -1;
        /** Overheat scorch on a blank (0..1): mottles the metal with dark charred scale and ember cracks. */
        float scorch;
        /** True when rendered inside a compact 2D inventory slot (keeps crisp 16×16 silhouette without outer burr bloat). */
        boolean gui;

        public Look scorch(float scorch) {
            this.scorch = Mth.clamp(scorch, 0f, 1f);
            return this;
        }

        public Look gui(boolean gui) {
            this.gui = gui;
            return this;
        }

        /** Forged of this metal: a diamond sword's blank is iron, a golden one gold. */
        public Look metal(int colour) {
            this.metal = colour;
            return this;
        }
        int[] revealFrom = {0, 0};
        float reveal = 1f;

        /** A bare blade with so many fitting pixels showing ({@link Fitting#revealed}). */
        public Look bare(@Nullable Fitting fit, int[] revealed) {
            this.fit = fit;
            this.revealed = revealed;
            this.revealFrom = revealed;
            return this;
        }

        /** The fittings from {@code from} on are just going on, {@code progress} 0..1 of the way. */
        public Look fitting(int[] from, float progress) {
            this.revealFrom = from;
            this.reveal = progress;
            return this;
        }

        public static Look of(int light) {
            Look l = new Look();
            l.light = light;
            return l;
        }

        public Look forging(int done) {
            this.done = done;
            return this;
        }

        public Look heat(float temp, float workable) {
            this.temp = temp;
            this.workable = workable;
            return this;
        }

        /** Draws only the pixels marked (by index), or all for null. */
        public Look only(@Nullable boolean[] only) {
            this.only = only;
            return this;
        }

        public Look ghost(float alpha, int tint) {
            this.alpha = alpha;
            this.tint = tint;
            return this;
        }

        public Look spot(int spot, float time) {
            this.spot = spot;
            this.time = time;
            return this;
        }

        public Look game(@Nullable Overlay game) {
            this.game = game;
            return this;
        }
    }

    /**
     * Draws the picture centred on the pose's origin in pixel units (the caller scales). {@code forming} is needed when
     * {@code look.done >= 0}.
     */
    public static void draw(PoseStack pose, MultiBufferSource buffers, Picture pic, @Nullable Forming forming, Look look) {
        int w = pic.w();
        int h = pic.h();
        int[] col = new int[w * h];
        boolean[] lit = new boolean[w * h];
        boolean blank = forming != null && look.done >= 0;
        boolean hot = look.temp > 560f;
        float shimmer = look.workable > 0 && look.temp >= look.workable
            ? 0.5f + 0.5f * Mth.sin(look.time * 6.0f) : 0f;
        for (int i = 0; i < w * h; i++) {
            int c;
            if (look.only != null && !look.only[i]) {
                continue;
            }
            if (look.fit != null) {
                // a bare blade, quenched: its metal in its own colours, its fittings as they go on
                if (!pic.solid(i % w, i / w)) {
                    continue;
                }
                int own = pic.argb()[i];
                int g = look.fit.group[i];
                int o = look.fit.order[i];
                int from = g < 0 ? 0 : Math.min(look.revealFrom[g], look.revealed[g]);
                if (g >= 0 && look.reveal < 1f && o >= from && o < look.revealed[g]) {
                    // the new fitting runs on from the grip end: each pixel flashes in and settles
                    float rel = (o - from) / (float) Math.max(1, look.revealed[g] - from);
                    float t = Mth.clamp((look.reveal - rel * 0.6f) / 0.4f, 0f, 1f);
                    if (t > 0f) {
                        c = t < 1f ? mix(0xFFF6D8, own, t) : own;
                        lit[i] = t < 1f;
                    } else {
                        c = bareColour(pic, forming, look.metal, look.fit, new int[] {from, from}, i);
                    }
                } else {
                    c = bareColour(pic, forming, look.metal, look.fit, look.revealed, i);
                }
                if (c == 0) {
                    continue;
                }
                c = glow(c, look.temp);
                if (look.alpha < 1f) {
                    c = mix(c, look.tint, 0.62f);
                }
                col[i] = 0xFF000000 | c;
                lit[i] |= hot;
                continue;
            }
            if (blank) {
                int b = forming.band[i];
                if (b < 0) {
                    continue;
                }
                boolean worked = forming.rank[b] < look.done;
                int rim = forming.rim[i];
                int noise = hash(i * 31 + 7);
                if (rim == 0) {
                    int x = i % w;
                    int y = i / w;
                    int own = pic.argb()[i];
                    float lum = (0.3f * ((own >> 16) & 0xFF) + 0.59f * ((own >> 8) & 0xFF) + 0.11f * (own & 0xFF)) / 255f;
                    int metal = look.metal < 0 ? forming.metal : look.metal;
                    int raw = look.metal < 0 ? forming.raw : shade(look.metal, 0.74f);
                    boolean edge = x == 0 || y == 0 || x == w - 1 || y == h - 1
                        || forming.rim[i - 1] != 0 || forming.rim[i + 1] != 0
                        || forming.rim[i - w] != 0 || forming.rim[i + w] != 0;
                    if (worked) {
                        // Beaten metal gleams cleanly with full light/shade detail from the forged silhouette
                        c = shade(metal, 0.68f + 0.62f * lum);
                    } else {
                        // Unworked billet still preserves clear internal shading & silhouette instead of a flat smudge
                        int base = mix(raw, metal, 0.28f);
                        c = shade(base, (0.74f + 0.50f * lum) * (0.94f + (noise & 7) / 80f));
                    }
                    if (edge) {
                        // Crisp dark forged-iron outline around silhouette perimeter (authentic Minecraft item readability)
                        c = shade(c, worked ? 0.70f : 0.64f);
                    }
                } else if (worked || look.gui) {
                    continue;
                } else if (rim == 1 && (noise & 3) == 0) {
                    c = shade(look.metal < 0 ? forming.raw : shade(look.metal, 0.68f), 0.78f + (noise & 15) / 100f);
                } else {
                    continue;
                }
            } else {
                if (!pic.solid(i % w, i / w)) {
                    continue;
                }
                c = pic.argb()[i];
            }
            c = glow(c, look.temp);
            boolean pixelLit = hot;
            if (blank && look.scorch >= 0.12f) {
                float s = Mth.clamp((look.scorch - 0.10f) / 0.80f, 0f, 1f);
                float n = (hash(i * 47 + 19) & 255) / 255f;
                if (look.scorch >= com.example.mod_template.smith.ForgeWork.SCORCH_RUINED) {
                    int charCol = n < 0.22f ? 0x3A3232 : 0x161112;
                    c = mix(c, charCol, 0.78f);
                    pixelLit = look.temp > 920f && n > 0.86f;
                    if (pixelLit) {
                        c = mix(c, 0xB83612, 0.55f);
                    }
                } else if (n < s * 0.90f) {
                    float edge = (s * 0.90f - n) / Math.max(0.05f, s * 0.90f);
                    if (hot && edge < 0.22f) {
                        c = mix(c, 0xB83812, 0.65f);
                        pixelLit = true;
                    } else {
                        c = mix(c, 0x1E1515, Mth.clamp(0.42f + 0.45f * s, 0f, 0.86f));
                        pixelLit = look.temp > 980f && edge < 0.45f;
                    }
                }
            }
            if (shimmer > 0) {
                c = mix(c, 0xFFF0C0, 0.12f * shimmer);
            }
            if (look.alpha < 1f) {
                c = mix(c, look.tint, 0.62f);
            }
            col[i] = 0xFF000000 | c;
            lit[i] = pixelLit;
        }
        float pulse = 0.5f + 0.5f * Mth.sin(look.time * 9.0f);
        List<int[]> raised = new ArrayList<>();
        Overlay game = look.game;
        if (game != null && forming != null && (blank || look.fit != null)) {
            paintGame(pic, forming, game, col, lit, raised, look.time);
        } else if (look.spot >= 0 && look.spot < w * h) {
            int sx = look.spot % w;
            int sy = look.spot / w;
            for (int dy = -2; dy <= 2; dy++) {
                for (int dx = -2; dx <= 2; dx++) {
                    int x = sx + dx;
                    int y = sy + dy;
                    if (x < 0 || y < 0 || x >= w || y >= h || col[y * w + x] == 0) {
                        continue;
                    }
                    int ring = Math.max(Math.abs(dx), Math.abs(dy));
                    float k = ring == 0 ? 1f : ring == 1 ? 0.55f + 0.3f * pulse : 0.5f + 0.15f * pulse;
                    int to = ring == 0 ? 0xFFFBE0 : ring == 1 ? 0xFFC040 : 0x3A1606;
                    col[y * w + x] = 0xFF000000 | mix(col[y * w + x], to, k);
                    lit[y * w + x] = true;
                }
            }
        }

        boolean ghost = look.alpha < 1f;
        VertexConsumer vc = buffers.getBuffer(ghost ? RenderType.entityTranslucent(WHITE) : RenderType.entityCutoutNoCull(WHITE));
        int a = Mth.clamp(Math.round(look.alpha * 255), 0, 255);
        PoseStack.Pose p = pose.last();
        float ox = -w / 2f;
        float oz = -h / 2f;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = col[y * w + x];
                if (c == 0) {
                    continue;
                }
                int light = (lit[y * w + x] || look.gui) ? LightTexture.FULL_BRIGHT
                    : (look.alpha < 1f ? LightTexture.FULL_BRIGHT : heatLight(look.light, look.temp));
                float x0 = ox + x;
                float x1 = x0 + 1;
                float z0 = oz + y;
                float z1 = z0 + 1;
                // top and bottom
                face(p, vc, x0, 1, z0, x0, 1, z1, x1, 1, z1, x1, 1, z0, c, 1f, a, light, 0, 1, 0);
                face(p, vc, x0, 0, z1, x0, 0, z0, x1, 0, z0, x1, 0, z1, c, 0.55f, a, light, 0, -1, 0);
                // edges where the neighbour is empty
                if (x == 0 || col[y * w + x - 1] == 0) {
                    face(p, vc, x0, 1, z0, x0, 0, z0, x0, 0, z1, x0, 1, z1, c, 0.72f, a, light, -1, 0, 0);
                }
                if (x == w - 1 || col[y * w + x + 1] == 0) {
                    face(p, vc, x1, 1, z1, x1, 0, z1, x1, 0, z0, x1, 1, z0, c, 0.72f, a, light, 1, 0, 0);
                }
                if (y == 0 || col[(y - 1) * w + x] == 0) {
                    face(p, vc, x1, 1, z0, x1, 0, z0, x0, 0, z0, x0, 1, z0, c, 0.82f, a, light, 0, 0, -1);
                }
                if (y == h - 1 || col[(y + 1) * w + x] == 0) {
                    face(p, vc, x0, 1, z1, x0, 0, z1, x1, 0, z1, x1, 1, z1, c, 0.82f, a, light, 0, 0, 1);
                }
            }
        }
        // the game's marks stand a little proud of the metal, in their own light
        int fb = LightTexture.FULL_BRIGHT;
        for (int[] r : raised) {
            float x0 = ox + r[0] + 0.06f;
            float z0 = oz + r[1] + 0.06f;
            float x1 = x0 + 0.88f;
            float z1 = z0 + 0.88f;
            float top = 1f + r[3] / 100f;
            int c = r[2];
            face(p, vc, x0, top, z0, x0, top, z1, x1, top, z1, x1, top, z0, c, 1f, 255, fb, 0, 1, 0);
            face(p, vc, x0, top, z0, x0, 0.98f, z0, x0, 0.98f, z1, x0, top, z1, c, 0.8f, 255, fb, -1, 0, 0);
            face(p, vc, x1, top, z1, x1, 0.98f, z1, x1, 0.98f, z0, x1, top, z0, c, 0.8f, 255, fb, 1, 0, 0);
            face(p, vc, x1, top, z0, x1, 0.98f, z0, x0, 0.98f, z0, x0, top, z0, c, 0.88f, 255, fb, 0, 0, -1);
            face(p, vc, x0, top, z1, x0, 0.98f, z1, x1, 0.98f, z1, x1, top, z1, c, 0.88f, 255, fb, 0, 0, 1);
        }
        if (game == null && look.spot >= 0 && look.spot < w * h && col[look.spot] != 0) {
            VertexConsumer glowVc = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
            float grow = 1.6f + 1.4f * (1 - pulse);
            ring(p, glowVc, ox + look.spot % w + 0.5f, 1.06f, oz + look.spot / w + 0.5f, grow, grow + 0.55f, 0xFFB030,
                Math.round(110 * pulse + 40), fb);
        }
    }

    /**
     * Paints the forging game onto the metal: {@code col} and {@code lit} per pixel, and the cells that stand proud
     * (x, y, colour, height in hundredths of a pixel) into {@code raised}.
     */
    private static void paintGame(Picture pic, Forming f, Overlay g, int[] col, boolean[] lit, List<int[]> raised, float time) {
        int w = pic.w();
        int h = pic.h();
        int s = Math.max(1, pic.size() / 16);
        float glowPulse = 0.5f + 0.5f * Mth.sin(time * 13f);
        if (g.legend) {
            paintLegend(pic, f, g, col, lit, raised, time);
        }
        // the sparks' warmth, the tempering's hot spots and the path the line has run
        boolean tempering = g.line >= 0 || g.windows.length > 0 || g.warm > 0;
        if (tempering || g.stray > 0) {
            for (int i = 0; i < w * h; i++) {
                if (col[i] == 0) {
                    continue;
                }
                int x = i % w;
                int y = i / w;
                int base = col[i];
                int c = base;
                if (g.warm > 0) {
                    c = mix(c, 0xFF6824, 0.3f * g.warm);
                }
                if (g.windows.length > 0) {
                    c = shade(c, 0.62f); // the pass dims the rest of the blade, so the hot spots and the line stand out
                }
                float u = f.along(x, y);
                if (g.line >= 0 && u <= g.line) {
                    c = mix(c, 0xFF5A30, 0.24f);
                }
                for (int k = 0; k * 2 + 1 < g.windows.length; k++) {
                    float z0 = g.windows[k * 2];
                    float z1 = g.windows[k * 2 + 1];
                    if (u < z0 || u > z1) {
                        continue;
                    }
                    float mid = (z0 + z1) / 2f;
                    float half = Math.max(0.001f, (z1 - z0) / 2f);
                    float centre = Mth.clamp(1f - Math.abs(u - mid) / half, 0f, 1f);
                    boolean struck = k < g.hit.length && g.hit[k];
                    if (struck) {
                        // tempered steel: an orange-gold heart, blue-violet shoulders
                        c = mix(c, mix(0x9860D0, 0xFF8838, centre), 0.72f);
                    } else if (g.line >= z0 && g.line <= z1) {
                        c = mix(c, mix(0xFFD860, 0xFFFFFF, centre), 0.84f + 0.14f * centre);
                    } else {
                        // a molten band waiting for the line: orange edges, a golden heart, breathing
                        c = mix(c, mix(0xFF7824, 0xFFEE90, centre), 0.42f + 0.34f * centre + 0.18f * glowPulse);
                    }
                    lit[i] = true;
                }
                if (g.stray > 0) {
                    c = mix(c, 0xE02020, 0.55f * g.stray);
                }
                col[i] = 0xFF000000 | c;
            }
        }
        // the line itself, one pixel of white light with a short molten tail behind it
        if (g.line >= 0) {
            float lineKey = f.keyMin + g.line * (f.keyMax - f.keyMin);
            int lk = Math.round(lineKey);
            boolean onHot = false;
            for (int k = 0; k * 2 + 1 < g.windows.length; k++) {
                onHot |= !(k < g.hit.length && g.hit[k]) && g.line >= g.windows[k * 2] && g.line <= g.windows[k * 2 + 1];
            }
            for (int i = 0; i < w * h; i++) {
                if (col[i] == 0) {
                    continue;
                }
                int d = lk - (i % w - i / w);
                if (d == 0) {
                    raised.add(new int[] {i % w, i / w, onHot ? 0xFFFFFF : 0xFFFAEE, 30});
                } else if (d == 1) {
                    raised.add(new int[] {i % w, i / w, onHot ? 0xFFF4B0 : 0xFFD878, 16});
                } else if (d > 1 && d <= 3) {
                    int c = col[i] & 0xFFFFFF;
                    col[i] = 0xFF000000 | mix(c, d == 1 ? 0xFFD878 : d == 2 ? 0xFF8830 : 0xC84018, d == 1 ? 0.72f : d == 2 ? 0.45f : 0.25f);
                    lit[i] = true;
                }
            }
        }
        // marks already struck keep their grade's colour
        for (int k = 0; k + 1 < g.scored.length; k += 2) {
            int at = g.scored[k];
            int grade = Mth.clamp(g.scored[k + 1], 0, 3);
            if (at >= 0 && at < w * h) {
                raised.add(new int[] {at % w, at / w, SCORE_COLOUR[grade], 8});
            }
        }
        // upcoming mark preview during lead-in / gap: soft pulsing amber pip so the player can aim ahead smoothly
        if (g.mark < 0 && g.nextMark >= 0 && g.nextMark < w * h) {
            int nx = g.nextMark % w;
            int ny = g.nextMark / w;
            int pip = mix(0xE88A28, 0xFFF2B0, glowPulse);
            raised.add(new int[] {nx, ny, pip, 12});
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dy == 0) continue;
                    int x = nx + dx, y = ny + dy;
                    if (x >= 0 && y >= 0 && x < w && y < h && col[y * w + x] != 0) {
                        col[y * w + x] = 0xFF000000 | mix(col[y * w + x], 0xFFB848, 0.25f + 0.20f * glowPulse);
                        lit[y * w + x] = true;
                    }
                }
            }
        }
        // the live mark: a gold square with a green band inside closes in on the white heart; on the frame it flares
        if (g.mark >= 0 && g.mark < w * h) {
            int hx = g.mark % w;
            int hy = g.mark / w;
            int target = 1 + s;
            int start = target + 3 * s;
            float share = g.share;
            float radius = share <= 0.5f ? target + (start - target) * (1 - share / 0.5f) : target * (1 - (share - 0.5f) / 0.5f);
            int r = Math.max(0, Math.round(radius));
            float dist = Math.abs(share - 0.5f);
            boolean inCore = dist <= g.core / 2f;
            boolean inZone = dist <= g.zone / 2f;
            boolean late = share > 0.5f + g.zone / 2f;
            // a warm halo in the metal beneath the mark
            int haloR = target + 2 * s;
            int haloCol = late ? 0xD03824 : inCore ? 0xFFF4A8 : 0xFF9838;
            float haloMax = late ? 0.35f : inCore ? 0.62f : 0.36f;
            for (int dy = -haloR; dy <= haloR; dy++) {
                for (int dx = -haloR; dx <= haloR; dx++) {
                    int x = hx + dx;
                    int y = hy + dy;
                    float d = (float) Math.hypot(dx, dy);
                    if (x < 0 || y < 0 || x >= w || y >= h || col[y * w + x] == 0 || d > haloR + 0.3f) {
                        continue;
                    }
                    float fall = 1f - d / (haloR + 0.5f);
                    col[y * w + x] = 0xFF000000 | mix(col[y * w + x], haloCol, haloMax * fall * fall);
                    lit[y * w + x] = true;
                }
            }
            int frameCol = inCore ? 0xFFF8C8 : inZone ? 0xE8C44C : 0xA88A3C;
            int fillCol = inCore ? 0x52EE78 : inZone ? 0x2FA050 : 0x1E6838;
            int heartCol = inCore ? 0xFFFFFF : 0xE8FFE8;
            // Crisp dark-iron contrast bezel around target frame so marks stay razor-sharp even on 1700°C white-hot steel
            int bezel = target + 1;
            for (int dy = -bezel; dy <= bezel; dy++) {
                for (int dx = -bezel; dx <= bezel; dx++) {
                    int ring = Math.max(Math.abs(dx), Math.abs(dy));
                    if (ring == bezel) {
                        int x = hx + dx;
                        int y = hy + dy;
                        if (x >= 0 && y >= 0 && x < w && y < h && col[y * w + x] != 0) {
                            col[y * w + x] = 0xFF000000 | mix(col[y * w + x] & 0xFFFFFF, 0x18100C, 0.58f);
                        }
                        raised.add(new int[] {x, y, 0x1E1410, 4});
                    }
                }
            }
            for (int dy = -target; dy <= target; dy++) {
                for (int dx = -target; dx <= target; dx++) {
                    int ring = Math.max(Math.abs(dx), Math.abs(dy));
                    raised.add(new int[] {hx + dx, hy + dy, ring == 0 ? heartCol : ring == target ? frameCol : fillCol,
                        ring == 0 ? 22 : 8});
                }
            }
            if (inCore) {
                int t = target + 1;
                raised.add(new int[] {hx, hy - t, 0xFFFCE0, 12});
                raised.add(new int[] {hx, hy + t, 0xFFFCE0, 12});
                raised.add(new int[] {hx - t, hy, 0xFFFCE0, 12});
                raised.add(new int[] {hx + t, hy, 0xFFFCE0, 12});
            }
            for (int dy = -r; dy <= r; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    int ring = Math.max(Math.abs(dx), Math.abs(dy));
                    if (ring == r && r > 0) {
                        int x = hx + dx;
                        int y = hy + dy;
                        if (x >= 0 && y >= 0 && x < w && y < h && col[y * w + x] != 0) {
                            col[y * w + x] = 0xFF000000 | mix(col[y * w + x] & 0xFFFFFF, 0x1A100C, 0.45f);
                        }
                        int outer = late ? (dx + dy < 0 ? 0xE85A34 : 0xC03824)
                            : inCore ? (dx + dy < 0 ? 0xFFFFFF : 0xFFF098)
                            : (dx + dy < 0 ? 0xFFE070 : 0xE8B030);
                        raised.add(new int[] {x, y, outer, 16});
                    } else if (ring == r - 1 && ring > 0 && !late && ring != target) {
                        raised.add(new int[] {hx + dx, hy + dy, inCore ? 0x60FF88 : (dx + dy < 0 ? 0x3FB960 : 0x2E8A48), 12});
                    }
                }
            }
        }
    }

    /** Rune colours: a dark socket, a lit rune, a rune struck back. */
    private static final int RUNE_SOCKET = 0x6A3CC8;
    private static final int RUNE_LIT = 0xE8D8FF;
    private static final int RUNE_GLOW = 0xA070FF;

    /**
     * The Seal of Legend on the metal: the blade breathes gold; the runes as violet sockets, the lit one blazing, the
     * ones struck back in their grade's colour; the golden seals along the grip, the cracked ones red.
     */
    private static void paintLegend(Picture pic, Forming f, Overlay g, int[] col, boolean[] lit, List<int[]> raised, float time) {
        int w = pic.w();
        int h = pic.h();
        float breathe = 0.5f + 0.5f * Mth.sin(time * 4f);
        for (int i = 0; i < w * h; i++) {
            if (col[i] != 0) {
                col[i] = 0xFF000000 | mix(col[i] & 0xFFFFFF, 0xFFD870, 0.10f + 0.08f * breathe);
                lit[i] = true;
            }
        }
        for (int k = 0; k < g.runes.length; k++) {
            int at = g.runes[k];
            if (at < 0 || at >= w * h) {
                continue;
            }
            int x = at % w;
            int y = at / w;
            int score = k < g.runeScores.length ? g.runeScores[k] : -1;
            if (k == g.runeLit) {
                // the lit rune: a blazing heart, a violet cross of light round it
                raised.add(new int[] {x, y, RUNE_LIT, 26});
                int[][] arms = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}};
                for (int[] a : arms) {
                    raised.add(new int[] {x + a[0], y + a[1], RUNE_GLOW, 14});
                }
                for (int dy = -3; dy <= 3; dy++) {
                    for (int dx = -3; dx <= 3; dx++) {
                        int xx = x + dx;
                        int yy = y + dy;
                        float d = (float) Math.hypot(dx, dy);
                        if (xx < 0 || yy < 0 || xx >= w || yy >= h || col[yy * w + xx] == 0 || d > 3.3f) {
                            continue;
                        }
                        col[yy * w + xx] = 0xFF000000 | mix(col[yy * w + xx] & 0xFFFFFF, RUNE_GLOW, 0.5f * (1 - d / 3.6f));
                    }
                }
            } else if (score >= 0) {
                raised.add(new int[] {x, y, score == 0 ? SCORE_COLOUR[0] : score == 3 ? 0xFFD048 : 0xC8A0FF, 12});
            } else {
                // a dark socket; while recalling it breathes, so the eye finds it
                int c = g.runeRecall ? mix(RUNE_SOCKET, 0xB890FF, 0.55f * breathe) : RUNE_SOCKET;
                raised.add(new int[] {x, y, c, g.runeRecall ? 14 : 8});
            }
        }
        if (g.nextSpark >= 0 && g.nextSpark < w * h) {
            raised.add(new int[] {g.nextSpark % w, g.nextSpark / w, 0x7A6430, 4});
        }
        // the seals: gold pixels at the grip end of the blade, cracked ones red
        List<Integer> solid = new ArrayList<>();
        for (int j = 0; j < w * h; j++) {
            if (col[j] != 0) {
                solid.add(j);
            }
        }
        solid.sort((p1, p2) -> Float.compare(f.along(p1 % w, p1 / w), f.along(p2 % w, p2 / w)));
        for (int k = 0; k < g.seals && k < solid.size(); k++) {
            int j = solid.get(Math.min(solid.size() - 1, k * 2));
            raised.add(new int[] {j % w, j / w, k < g.seals - g.cracked ? 0xFFC838 : 0xB02820, 9});
        }
    }

    private static final Map<Item, Integer> BAR_COLOURS = new HashMap<>();

    /** The colour of a bar of this metal: its picture's own, a little brighter, as polished metal catches the light. */
    public static int barColour(Item item) {
        if (item == net.minecraft.world.item.Items.CHAIN) {
            item = net.minecraft.world.item.Items.IRON_INGOT; // chain is iron: its links are drawn dark, the metal is not
        }
        Integer cached = BAR_COLOURS.get(item);
        if (cached != null) {
            return cached;
        }
        Picture pic = picture(item);
        int colour = 0xB8BCC4;
        if (pic != null) {
            long r = 0;
            long g = 0;
            long b = 0;
            int n = 0;
            for (int c : pic.argb()) {
                if ((c >>> 24) > 24) {
                    int lum = (int) (0.3f * ((c >> 16) & 0xFF) + 0.59f * ((c >> 8) & 0xFF) + 0.11f * (c & 0xFF));
                    if (lum > 40) { // leave out the dark outline
                        r += (c >> 16) & 0xFF;
                        g += (c >> 8) & 0xFF;
                        b += c & 0xFF;
                        n++;
                    }
                }
            }
            if (n > 0) {
                colour = shade(rgb(r / (float) n, g / (float) n, b / (float) n), 1.08f);
            }
        }
        BAR_COLOURS.put(item, colour);
        return colour;
    }

    /**
     * A bar of metal as an ingot lies: a solid block with sloping sides, its length along z, centred on the origin and
     * standing on y = 0, glowing with its heat. The top shows a cast mark and a bright rim, so it reads as metal.
     */
    public static void drawBar(PoseStack pose, MultiBufferSource buffers, float len, float wid, float hgt, int colour,
                               float temp, int light) {
        drawBar(pose, buffers, len, wid, hgt, colour, temp, light, 1f, 0xFFFFFF);
    }

    /** As {@link #drawBar}, or a see-through ghost tinted toward {@code tint} when {@code alpha < 1}. */
    public static void drawBar(PoseStack pose, MultiBufferSource buffers, float len, float wid, float hgt, int colour,
                               float temp, int light, float alpha, int tint) {
        boolean ghost = alpha < 0.999f;
        int c = ghost ? mix(colour & 0xFFFFFF, tint, 0.70f) : glow(colour, temp);
        int lt = ghost ? LightTexture.FULL_BRIGHT : heatLight(light, temp);
        int a = Mth.clamp(Math.round(alpha * 255f), 0, 255);
        // Back-face culling in ghost mode avoids double-blending back faces through front faces.
        VertexConsumer vc = buffers.getBuffer(ghost ? RenderType.entityTranslucentCull(WHITE) : RenderType.entityCutoutNoCull(WHITE));
        PoseStack.Pose p = pose.last();
        float x0 = -wid / 2;
        float x1 = wid / 2;
        float z0 = -len / 2;
        float z1 = len / 2;
        float tx0 = x0 + wid * 0.17f;
        float tx1 = x1 - wid * 0.17f;
        float tz0 = z0 + len * 0.07f;
        float tz1 = z1 - len * 0.07f;
        int top = mix(c, 0xFFFFFF, (ghost || temp > 560f) ? 0.10f : 0.12f);
        float sn = 0.8944272f;
        float un = 0.4472136f;
        face(p, vc, tx0, hgt, tz0, tx0, hgt, tz1, tx1, hgt, tz1, tx1, hgt, tz0, top, 1f, a, lt, 0, 1, 0);
        if (!ghost) {
            face(p, vc, x0, 0, z1, x0, 0, z0, x1, 0, z0, x1, 0, z1, c, 0.5f, a, lt, 0, -1, 0);
        }
        face(p, vc, tx0, hgt, tz0, x0, 0, z0, x0, 0, z1, tx0, hgt, tz1, c, 0.74f, a, lt, -sn, un, 0);
        face(p, vc, tx1, hgt, tz1, x1, 0, z1, x1, 0, z0, tx1, hgt, tz0, c, 0.74f, a, lt, sn, un, 0);
        face(p, vc, tx1, hgt, tz0, x1, 0, z0, x0, 0, z0, tx0, hgt, tz0, c, 0.86f, a, lt, 0, un, -sn);
        face(p, vc, tx0, hgt, tz1, x0, 0, z1, x1, 0, z1, tx1, hgt, tz1, c, 0.86f, a, lt, 0, un, sn);
        // the cast mark: a shallow darker panel on the top, skipped in ghost mode to keep translucency uniform
        if (!ghost) {
            float y = hgt + Math.max(0.0005f, hgt * 0.01f);
            float mx0 = tx0 + (tx1 - tx0) * 0.22f;
            float mx1 = tx1 - (tx1 - tx0) * 0.22f;
            float mz0 = tz0 + (tz1 - tz0) * 0.16f;
            float mz1 = tz1 - (tz1 - tz0) * 0.16f;
            face(p, vc, mx0, y, mz0, mx0, y, mz1, mx1, y, mz1, mx1, y, mz0, shade(c, 0.84f), 1f, a, lt, 0, 1, 0);
        }
    }

    /** A flat square ring around (cx, cz) between half-widths r0 and r1. */
    private static void ring(PoseStack.Pose p, VertexConsumer vc, float cx, float y, float cz, float r0, float r1, int c, int a, int light) {
        face(p, vc, cx - r1, y, cz - r1, cx - r1, y, cz - r0, cx + r1, y, cz - r0, cx + r1, y, cz - r1, c, 1f, a, light, 0, 1, 0);
        face(p, vc, cx - r1, y, cz + r0, cx - r1, y, cz + r1, cx + r1, y, cz + r1, cx + r1, y, cz + r0, c, 1f, a, light, 0, 1, 0);
        face(p, vc, cx - r1, y, cz - r0, cx - r1, y, cz + r0, cx - r0, y, cz + r0, cx - r0, y, cz - r0, c, 1f, a, light, 0, 1, 0);
        face(p, vc, cx + r0, y, cz - r0, cx + r0, y, cz + r0, cx + r1, y, cz + r0, cx + r1, y, cz - r0, c, 1f, a, light, 0, 1, 0);
    }

    static void face(PoseStack.Pose p, VertexConsumer vc,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             int c, float shade, int a, int light, float nx, float ny, float nz) {
        float r = ((c >> 16) & 0xFF) / 255f * shade;
        float g = ((c >> 8) & 0xFF) / 255f * shade;
        float b = (c & 0xFF) / 255f * shade;
        float af = a / 255f;
        vc.addVertex(p, x0, y0, z0).setColor(r, g, b, af).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, x1, y1, z1).setColor(r, g, b, af).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, x2, y2, z2).setColor(r, g, b, af).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, x3, y3, z3).setColor(r, g, b, af).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }

    // ---------------------------------------------------------------- colour

    /** Metal at this heat: cold it keeps its colour; hot it glows cherry, orange, then near white, keeping its detail. */
    public static int glow(int c, float temp) {
        if (temp <= 260f) {
            return c & 0xFFFFFF;
        }
        int hot = ForgeMetalLogic.blackbodyRgb(c & 0xFFFFFF, temp);
        float lum = (0.3f * ((c >> 16) & 0xFF) + 0.59f * ((c >> 8) & 0xFF) + 0.11f * (c & 0xFF)) / 255f;
        float heatT = Mth.clamp((temp - 400f) / 720f, 0f, 1f);
        // Dark metals (netherite, draconite) keep detail while red-hot, then climb to full incandescence when white-hot.
        float factor = Mth.lerp(heatT, 0.78f + 0.34f * lum, 0.94f + 0.14f * lum);
        return shade(hot, factor);
    }

    /** Lifts packed light smoothly toward {@link LightTexture#FULL_BRIGHT} as heated metal begins glowing cherry-red. */
    public static int heatLight(int worldLight, float temp) {
        if (temp >= 580f) {
            return LightTexture.FULL_BRIGHT;
        }
        if (temp <= 260f) {
            return worldLight;
        }
        float t = (temp - 260f) / 320f;
        int block = Math.max(LightTexture.block(worldLight), Mth.clamp(Math.round(5f + 10f * t), 0, 15));
        int sky = Math.max(LightTexture.sky(worldLight), Mth.clamp(Math.round(3f + 10f * t), 0, 15));
        return LightTexture.pack(block, sky);
    }

    static int mix(int a, int b, float t) {
        float k = Mth.clamp(t, 0f, 1f);
        return rgb(Mth.lerp(k, (a >> 16) & 0xFF, (b >> 16) & 0xFF), Mth.lerp(k, (a >> 8) & 0xFF, (b >> 8) & 0xFF),
            Mth.lerp(k, a & 0xFF, b & 0xFF));
    }

    static int shade(int c, float k) {
        return rgb(((c >> 16) & 0xFF) * k, ((c >> 8) & 0xFF) * k, (c & 0xFF) * k);
    }

    private static int rgb(float r, float g, float b) {
        return (Mth.clamp(Math.round(r), 0, 255) << 16) | (Mth.clamp(Math.round(g), 0, 255) << 8) | Mth.clamp(Math.round(b), 0, 255);
    }

    private static int hash(int x) {
        x ^= x >>> 16;
        x *= 0x7feb352d;
        x ^= x >>> 15;
        x *= 0x846ca68b;
        x ^= x >>> 16;
        return x;
    }
}
