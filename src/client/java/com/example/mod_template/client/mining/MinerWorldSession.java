package com.example.mod_template.client.mining;

import com.example.mod_template.client.smith.ForgeUi;
import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.mining.GoldPan;
import com.example.mod_template.mining.MiningContent;
import com.example.mod_template.mining.Polishing;
import com.example.mod_template.mining.crucible.CrucibleSmelterBlock;
import com.example.mod_template.mining.crucible.CrucibleSmelterBlockEntity;
import com.example.mod_template.mining.crystal.RpgCrystalBlock;
import com.example.mod_template.registry.ModItems;
import java.util.Arrays;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 100% in-world, popup-free minigame controller for all three Miner craft actions dispatched via {@link CraftGame.Start}:
 * <ul>
 *   <li>{@link CraftGame#PAN} (Gold Pan in water): rhythmic water panning where golden flecks sweep toward the pan rim;</li>
 *   <li>{@link CraftGame#POLISH} (Gem Faceting on Grindstone): crisp crystalline timing beats across the gem facets;</li>
 *   <li>{@link CraftGame#SMELT} (Crucible Smelter): slag skim &amp; molten pour timing preserving {@code ★★★–★★★★} stars!</li>
 * </ul>
 * Never opens a 2D modal window and never forces camera movement; cancelling via ESC or stepping away sends grade 0 cleanly.
 */
public final class MinerWorldSession {

    private static final double MAX_STATION_DIST_SQR = 4.0 * 4.0;
    private static final double MAX_PAN_DIST_SQR = 7.0 * 7.0;
    private static final int LEAD_IN = 8;
    private static final int BEAT_GAP = 8;

    @Nullable
    private static MinerWorldSession active;

    private final CraftGame.Start start;
    private final BlockPos pos;
    private final int kind;
    private final int totalBeats;
    private final int[] beatGrades;
    private final ItemStack icon;
    private final int accentColor;
    private final ForgeUi.PlaqueTheme theme;
    private final float sweetCenter;
    private final float zoneWidth;
    private final float coreWidth;
    private final int beatTicks;

    private int ticks;
    private boolean sent;
    private int endIn = -1;
    private int beatIndex;
    private int beatStartTick = LEAD_IN;
    private boolean wasAttackDown;
    private int lastAttackTick = -10;
    private int shakeTicks;

    // Floating status word below the crosshair bar
    private String wordKey = "";
    private int wordColor = ForgeUi.COL_GOLD;
    private int wordAt = -100;

    private MinerWorldSession(Minecraft mc, CraftGame.Start start) {
        this.start = start;
        this.pos = start.pos().immutable();
        this.kind = start.kind();
        this.totalBeats = switch (kind) {
            case CraftGame.PAN -> Mth.clamp(start.size(), 8, 12);
            case CraftGame.POLISH -> Mth.clamp(start.size(), 4, 6);
            case CraftGame.CRYSTAL -> Mth.clamp(start.size(), 4, 6);
            default -> Mth.clamp(start.size(), 3, 5);
        };
        this.beatGrades = new int[totalBeats];
        Arrays.fill(this.beatGrades, -1);

        float ease = Mth.clamp(start.ease(), -0.25f, 0.72f);
        if (kind == CraftGame.PAN) {
            this.icon = new ItemStack(MiningContent.GOLD_PAN);
            this.accentColor = 0xFFFFCF48;
            this.theme = ForgeUi.PlaqueTheme.IRON_BRASS;
            this.sweetCenter = 0.72f;
            this.zoneWidth = Mth.clamp(0.24f + ease * 0.12f, 0.20f, 0.36f);
            this.coreWidth = Mth.clamp(0.09f + ease * 0.05f, 0.07f, 0.15f);
            // Much longer, meditative river-sifting rhythm: 12 waves × ~50 ticks (~33s total!)
            this.beatTicks = Math.round(Mth.clamp(48f + ease * 10f, 42f, 58f));
        } else if (kind == CraftGame.POLISH) {
            Item gemItem = BuiltInRegistries.ITEM.byId(start.color());
            this.icon = (gemItem != null && gemItem != Items.AIR)
                ? new ItemStack(gemItem) : new ItemStack(Items.AMETHYST_SHARD);
            this.accentColor = 0xFF68E8FF;
            this.theme = ForgeUi.PlaqueTheme.AMETHYST_GILDED;
            this.sweetCenter = 0.50f;
            this.zoneWidth = Mth.clamp(0.26f + ease * 0.14f, 0.20f, 0.40f);
            this.coreWidth = Mth.clamp(0.10f + ease * 0.06f, 0.07f, 0.17f);
            this.beatTicks = Math.round(Mth.clamp(28f + ease * 10f, 22f, 38f));
        } else if (kind == CraftGame.CRYSTAL) {
            ItemStack crystalIcon = new ItemStack(Items.AMETHYST_CLUSTER);
            ForgeUi.PlaqueTheme tTheme = ForgeUi.PlaqueTheme.AMETHYST_GILDED;
            if (mc.level != null && mc.level.getBlockState(pos).getBlock() instanceof RpgCrystalBlock cb) {
                crystalIcon = new ItemStack(ModItems.crystalFor(cb.getTier()));
                tTheme = ForgeUi.PlaqueTheme.forTier(Math.min(5, cb.getTier().ordinal() + 1));
            }
            this.icon = crystalIcon;
            this.accentColor = 0xFF000000 | (start.color() & 0xFFFFFF);
            this.theme = tTheme;
            this.sweetCenter = 0.50f;
            this.zoneWidth = Mth.clamp(0.25f + ease * 0.13f, 0.20f, 0.38f);
            this.coreWidth = Mth.clamp(0.10f + ease * 0.05f, 0.07f, 0.16f);
            this.beatTicks = Math.round(Mth.clamp(27f + ease * 9f, 22f, 36f));
        } else {
            // CraftGame.SMELT (Crucible Smelter)
            ItemStack smelterIcon = new ItemStack(ModItems.CRUCIBLE_SMELTER);
            if (mc.level != null && mc.level.getBlockEntity(pos) instanceof CrucibleSmelterBlockEntity be && !be.oreStack().isEmpty()) {
                smelterIcon = be.oreStack().copyWithCount(1);
            }
            this.icon = smelterIcon;
            this.accentColor = 0xFF000000 | (start.color() & 0xFFFFFF);
            this.theme = ForgeUi.PlaqueTheme.BLAZE_EMBER;
            this.sweetCenter = 0.52f;
            this.zoneWidth = Mth.clamp(0.28f + ease * 0.14f, 0.22f, 0.42f);
            this.coreWidth = Mth.clamp(0.12f + ease * 0.06f, 0.09f, 0.19f);
            this.beatTicks = Math.round(Mth.clamp(32f + ease * 10f, 25f, 42f));
        }
        this.wasAttackDown = mc.options.keyAttack.isDown();
    }

    public static void begin(Minecraft mc, CraftGame.Start start) {
        active = new MinerWorldSession(mc, start);
    }

    public static void clear() {
        active = null;
    }

    @Nullable
    public static MinerWorldSession current() {
        return active;
    }

    public static boolean isActive() {
        MinerWorldSession a = active;
        return a != null && !a.sent;
    }

    public static void onAttackCallback(Minecraft mc) {
        MinerWorldSession a = active;
        if (a == null || a.sent || mc.player == null || mc.level == null) {
            return;
        }
        if (a.ticks - a.lastAttackTick < 2) {
            return;
        }
        a.lastAttackTick = a.ticks;
        a.wasAttackDown = true;
        a.tryStrike(mc);
    }

    public static void tick(Minecraft mc) {
        MinerWorldSession a = active;
        if (a == null) {
            return;
        }
        if (mc.player == null || mc.level == null) {
            active = null;
            return;
        }
        a.ticks++;
        if (a.shakeTicks > 0) {
            a.shakeTicks--;
        }
        if (a.endIn > 0) {
            if (--a.endIn == 0) {
                active = null;
            }
            return;
        }
        if (a.sent) {
            return;
        }
        if (mc.screen != null || !a.stillValid(mc)) {
            a.cancel(mc);
            return;
        }

        boolean attackDown = mc.options.keyAttack.isDown();
        boolean attackEdge = attackDown && !a.wasAttackDown;
        a.wasAttackDown = attackDown;

        if (attackEdge && a.ticks - a.lastAttackTick >= 2) {
            a.lastAttackTick = a.ticks;
            a.tryStrike(mc);
            return;
        }

        // Ambient station particles while active
        if (a.ticks % 5 == 0) {
            a.spawnAmbientParticles(mc);
        }

        // Missed beat timeout (needle reached end without a strike)
        if (a.ticks >= a.beatStartTick + a.currentBeatDuration()) {
            a.recordBeat(mc, 0, "hud.mod_template.miner_game.miss", ForgeUi.COL_RED);
        }
    }

    private int currentBeatDuration() {
        // Subtle rhythmic ramp per beat so later beats stay engaging without becoming unfair
        int delta = (beatIndex % 2 == 1) ? -2 : 0;
        return Math.max(20, beatTicks + delta);
    }

    private float cursorPos(float partial) {
        float age = (ticks + partial) - beatStartTick;
        if (age < 0f) {
            return -1f;
        }
        float frac = Mth.clamp(age / Math.max(1f, currentBeatDuration()), 0f, 1f);
        // Alternating L->R / R->L for Polish & Smelt; steady L->R ripple wash for Gold Pan!
        if (kind != CraftGame.PAN && (beatIndex & 1) == 1) {
            return 1f - frac;
        }
        return frac;
    }

    private float beatSweetCenter() {
        if (kind == CraftGame.PAN) {
            return sweetCenter + ((beatIndex % 3) - 1) * 0.05f;
        }
        if (kind == CraftGame.SMELT) {
            return beatIndex == 0 ? 0.50f : (beatIndex % 2 == 1 ? 0.56f : 0.44f);
        }
        return sweetCenter + ((beatIndex % 3) - 1) * 0.04f;
    }

    private void tryStrike(Minecraft mc) {
        float c = cursorPos(0f);
        if (c < 0f) {
            return; // still in lead-in gap
        }
        float center = beatSweetCenter();
        float dist = Math.abs(c - center);
        if (dist <= coreWidth * 0.5f) {
            recordBeat(mc, 3, "hud.mod_template.miner_game.perfect", ForgeUi.COL_GOLD);
        } else if (dist <= zoneWidth * 0.5f) {
            recordBeat(mc, 2, "hud.mod_template.miner_game.good", ForgeUi.COL_GREEN);
        } else if (dist <= zoneWidth * 0.78f) {
            recordBeat(mc, 1, "hud.mod_template.miner_game.rough", ForgeUi.COL_WARN);
        } else {
            recordBeat(mc, 0, "hud.mod_template.miner_game.miss", ForgeUi.COL_RED);
        }
    }

    private void recordBeat(Minecraft mc, int score, String wordKey, int color) {
        if (beatIndex >= totalBeats) {
            return;
        }
        beatGrades[beatIndex] = score;
        say(wordKey, color);
        if (score == 0) {
            shakeTicks = 6;
        }
        if (mc.player != null) {
            mc.player.swing(InteractionHand.MAIN_HAND);
        }
        spawnHitFeedback(mc, score);

        beatIndex++;
        if (beatIndex >= totalBeats) {
            finish(mc, computeFinalGrade());
        } else {
            beatStartTick = ticks + BEAT_GAP;
        }
    }

    private int computeFinalGrade() {
        int sum = 0;
        int misses = 0;
        int perfects = 0;
        for (int g : beatGrades) {
            int v = Math.max(0, g);
            sum += v;
            if (v == 0) misses++;
            if (v == 3) perfects++;
        }
        float avg = (float) sum / Math.max(1, totalBeats);
        if (misses == 0 && (avg >= 2.45f || perfects * 2 >= totalBeats)) {
            return 3;
        }
        if (avg >= 1.45f) {
            return 2;
        }
        // Always complete at least grade 1 (rough) once all beats are played; 0 is reserved for safe cancel!
        return 1;
    }

    private boolean stillValid(Minecraft mc) {
        double maxDist = kind == CraftGame.PAN ? MAX_PAN_DIST_SQR : MAX_STATION_DIST_SQR;
        if (mc.player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) > maxDist) {
            return false;
        }
        ItemStack main = mc.player.getMainHandItem();
        ItemStack off = mc.player.getOffhandItem();
        if (kind == CraftGame.PAN) {
            boolean hasPan = main.getItem() instanceof GoldPan || off.getItem() instanceof GoldPan;
            boolean hasWash = isWashable(main) || isWashable(off);
            boolean inWater = mc.level.getFluidState(mc.player.blockPosition()).is(FluidTags.WATER);
            return hasPan && hasWash && inWater;
        }
        if (kind == CraftGame.POLISH) {
            return mc.level.getBlockState(pos).is(Blocks.GRINDSTONE)
                && (Polishing.gem(main) || Polishing.gem(off));
        }
        if (kind == CraftGame.CRYSTAL) {
            return mc.level.getBlockState(pos).getBlock() instanceof RpgCrystalBlock
                && (main.is(net.minecraft.tags.ItemTags.PICKAXES) || off.is(net.minecraft.tags.ItemTags.PICKAXES));
        }
        return mc.level.getBlockState(pos).getBlock() instanceof CrucibleSmelterBlock
            && mc.level.getBlockEntity(pos) instanceof CrucibleSmelterBlockEntity be
            && be.isMolten();
    }

    private static boolean isWashable(ItemStack stack) {
        return stack.is(Items.GRAVEL) || stack.is(Items.SAND) || stack.is(Items.RED_SAND);
    }

    private void cancel(Minecraft mc) {
        if (!sent) {
            sent = true;
            endIn = 18;
            say("hud.mod_template.smith_game.cancelled", ForgeUi.COL_MUTED);
            if (mc.getConnection() != null) {
                // Grade 0 cleanly cancels PAN / POLISH / SMELT without consuming gravel, locking gem, or losing molten metal!
                ClientPlayNetworking.send(new CraftGame.Result(start.token(), 0));
            }
        }
    }

    private void finish(Minecraft mc, int grade) {
        sent = true;
        endIn = 24;
        if (mc.getConnection() != null) {
            ClientPlayNetworking.send(new CraftGame.Result(start.token(), grade));
        }
    }

    private void say(String key, int color) {
        this.wordKey = key;
        this.wordColor = color;
        this.wordAt = ticks;
    }

    private void spawnAmbientParticles(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            return;
        }
        var rnd = mc.level.random;
        if (kind == CraftGame.PAN) {
            Vec3 ahead = mc.player.position().add(mc.player.getLookAngle().multiply(0.85, 0.0, 0.85)).add(0, 0.25, 0);
            mc.level.addParticle(ParticleTypes.SPLASH,
                ahead.x + (rnd.nextDouble() - 0.5) * 0.4, ahead.y, ahead.z + (rnd.nextDouble() - 0.5) * 0.4,
                0.0, 0.04, 0.0);
        } else if (kind == CraftGame.POLISH || kind == CraftGame.CRYSTAL) {
            Vec3 c = Vec3.atCenterOf(pos).add(0, 0.22, 0);
            mc.level.addParticle(kind == CraftGame.CRYSTAL ? ParticleTypes.END_ROD : ParticleTypes.CRIT,
                c.x + (rnd.nextDouble() - 0.5) * 0.28, c.y, c.z + (rnd.nextDouble() - 0.5) * 0.28,
                (rnd.nextDouble() - 0.5) * 0.06, 0.05, (rnd.nextDouble() - 0.5) * 0.06);
        } else {
            Vec3 c = Vec3.atCenterOf(pos).add(0, 0.48, 0);
            mc.level.addParticle(ParticleTypes.FLAME,
                c.x + (rnd.nextDouble() - 0.5) * 0.26, c.y, c.z + (rnd.nextDouble() - 0.5) * 0.26,
                0.0, 0.03, 0.0);
        }
    }

    private void spawnHitFeedback(Minecraft mc, int score) {
        if (mc.level == null || mc.player == null) {
            return;
        }
        var rnd = mc.level.random;
        if (kind == CraftGame.PAN) {
            Vec3 ahead = mc.player.position().add(mc.player.getLookAngle().multiply(0.85, 0.0, 0.85)).add(0, 0.30, 0);
            for (int i = 0; i < (score >= 2 ? 7 : 4); i++) {
                mc.level.addParticle(score >= 3 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.SPLASH,
                    ahead.x + (rnd.nextDouble() - 0.5) * 0.45, ahead.y, ahead.z + (rnd.nextDouble() - 0.5) * 0.45,
                    (rnd.nextDouble() - 0.5) * 0.08, 0.08 + rnd.nextDouble() * 0.06, (rnd.nextDouble() - 0.5) * 0.08);
            }
            mc.level.playLocalSound(mc.player.blockPosition(),
                score >= 3 ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.PLAYER_SPLASH,
                SoundSource.PLAYERS, score >= 3 ? 0.65f : 0.45f,
                score >= 3 ? 1.35f + 0.06f * beatIndex : (score >= 1 ? 1.15f : 0.75f), false);
        } else if (kind == CraftGame.POLISH || kind == CraftGame.CRYSTAL) {
            Vec3 c = Vec3.atCenterOf(pos).add(0, 0.28, 0);
            for (int i = 0; i < (score >= 2 ? 8 : 3); i++) {
                mc.level.addParticle(score >= 2 ? ParticleTypes.END_ROD : ParticleTypes.SMOKE,
                    c.x + (rnd.nextDouble() - 0.5) * 0.3, c.y, c.z + (rnd.nextDouble() - 0.5) * 0.3,
                    (rnd.nextDouble() - 0.5) * 0.07, 0.05 + rnd.nextDouble() * 0.06, (rnd.nextDouble() - 0.5) * 0.07);
            }
            mc.level.playLocalSound(pos,
                score >= 2 ? SoundEvents.AMETHYST_CLUSTER_HIT : SoundEvents.STONE_HIT,
                SoundSource.BLOCKS, 0.65f, score >= 3 ? 1.45f + 0.06f * beatIndex : (score >= 1 ? 1.15f : 0.7f), false);
        } else {
            Vec3 c = Vec3.atCenterOf(pos).add(0, 0.50, 0);
            for (int i = 0; i < (score >= 2 ? 7 : 4); i++) {
                mc.level.addParticle(score >= 2 ? ParticleTypes.LAVA : ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    c.x + (rnd.nextDouble() - 0.5) * 0.25, c.y, c.z + (rnd.nextDouble() - 0.5) * 0.25,
                    (rnd.nextDouble() - 0.5) * 0.06, 0.06 + rnd.nextDouble() * 0.06, (rnd.nextDouble() - 0.5) * 0.06);
            }
            mc.level.playLocalSound(pos,
                score >= 3 ? SoundEvents.EXPERIENCE_ORB_PICKUP : score >= 1 ? SoundEvents.LAVA_POP : SoundEvents.FIRE_EXTINGUISH,
                SoundSource.BLOCKS, 0.55f, score >= 3 ? 1.25f + 0.08f * beatIndex : (score >= 1 ? 1.05f : 0.75f), false);
        }
    }

    // ------------------------------------------------------------------ HUD

    public void renderHud(GuiGraphics g, float partial) {
        Font font = Minecraft.getInstance().font;
        int sw = g.guiWidth();
        int sh = g.guiHeight();
        if (!sent) {
            renderActiveHud(g, font, sw, sh, partial);
        }
        float age = ticks + partial - wordAt;
        if (!wordKey.isEmpty() && age >= 0f && age < 22f) {
            int alpha = Mth.clamp(Math.round(255 * (1f - age / 22f)), 18, 255);
            float scale = age < 4f ? 1.28f - age * 0.07f : 1f;
            int wy = sh / 2 + (sent ? 14 : 40) - Math.round(age * 0.35f);
            g.pose().pushPose();
            g.pose().translate(sw / 2f, wy, 0);
            g.pose().scale(scale, scale, 1f);
            g.drawCenteredString(font, Component.translatable(wordKey), 0, 0, (wordColor & 0xFFFFFF) | (alpha << 24));
            g.pose().popPose();
        }
    }

    private void renderActiveHud(GuiGraphics g, Font font, int sw, int sh, float partial) {
        int cur = Math.min(beatIndex + 1, totalBeats);
        String prefix = kind == CraftGame.PAN ? "pan"
            : kind == CraftGame.POLISH ? "polish"
            : kind == CraftGame.CRYSTAL ? "crystal" : "smelt";
        Component title = Component.translatable("hud.mod_template." + prefix + ".title")
            .append(Component.literal(" · " + cur + "/" + totalBeats).withStyle(ChatFormatting.YELLOW));
        Component sub = (kind == CraftGame.SMELT)
            ? Component.translatable(beatIndex == 0 ? "hud.mod_template.smelt.step_skim" : "hud.mod_template.smelt.step_pour")
            : Component.translatable("hud.mod_template." + prefix + ".how");

        int w = Mth.clamp(Math.max(font.width(sub) + 42, font.width(title) + 46), 244, sw - 20);
        int x0 = sw / 2 - w / 2;
        int y0 = 6;
        ForgeUi.drawPlaque(g, x0, y0, w, 46, theme, accentColor);
        ForgeUi.drawItemSocket(g, x0 + 6, y0 + 5, icon, theme);
        g.drawString(font, title, x0 + 28, y0 + 6, accentColor, true);
        g.drawString(font, sub, x0 + 28, y0 + 18, ForgeUi.COL_CREAM, false);

        // Progress pips (compact automatically for 12-wave Gold Panning!)
        int pipW = totalBeats >= 10 ? 11 : totalBeats >= 6 ? 18 : 24;
        int pipGap = totalBeats >= 10 ? 3 : 5;
        int totalPipW = totalBeats * pipW + (totalBeats - 1) * pipGap;
        int px0 = sw / 2 - totalPipW / 2;
        int py = y0 + 34;
        for (int i = 0; i < totalBeats; i++) {
            int px = px0 + i * (pipW + pipGap);
            int c = switch (beatGrades[i]) {
                case 3 -> ForgeUi.COL_GOLD;
                case 2 -> ForgeUi.COL_GREEN;
                case 1 -> ForgeUi.COL_WARN;
                case 0 -> ForgeUi.COL_RED;
                default -> i == beatIndex ? (ticks / 4 % 2 == 0 ? accentColor : 0xFFA09888) : 0xFF342A22;
            };
            g.fill(px - 1, py - 1, px + pipW + 1, py + 6, 0xCC120B08);
            g.fill(px, py, px + pipW, py + 5, c);
        }

        // Compact crosshair timing gauge (never blocks view of water / grindstone / crucible!)
        int bw = 136;
        int shakeX = shakeTicks > 0 ? ((ticks & 1) == 0 ? 2 : -2) : 0;
        int bx = sw / 2 - bw / 2 + shakeX;
        int by = sh / 2 + 16;
        g.fill(bx - 2, by - 2, bx + bw + 2, by + 10, shakeTicks > 0 ? 0xC85A1810 : 0xC8100A07);
        g.fill(bx, by, bx + bw, by + 8, kind == CraftGame.PAN ? 0xFF1A3548 : 0xFF241B15);

        float center = beatSweetCenter();
        int z0 = bx + Math.round(bw * Mth.clamp(center - zoneWidth * 0.5f, 0f, 1f));
        int z1 = bx + Math.round(bw * Mth.clamp(center + zoneWidth * 0.5f, 0f, 1f));
        int c0 = bx + Math.round(bw * Mth.clamp(center - coreWidth * 0.5f, 0f, 1f));
        int c1 = bx + Math.round(bw * Mth.clamp(center + coreWidth * 0.5f, 0f, 1f));
        g.fill(z0, by, z1, by + 8, 0xFF3E8E4C);
        g.fill(c0, by, c1, by + 8, accentColor);
        g.fill(z0, by, z1, by + 1, 0x48FFFFFF);

        float cDraw = cursorPos(partial);
        if (cDraw >= 0f) {
            int cx = bx + Math.round(bw * Mth.clamp(cDraw, 0f, 1f));
            boolean inCore = Math.abs(cDraw - center) <= coreWidth * 0.5f;
            boolean inZone = Math.abs(cDraw - center) <= zoneWidth * 0.5f;
            int nCol = inCore ? 0xFFFFF8C4 : inZone ? 0xFFB8F8C4 : 0xFFFFFFFF;
            g.fill(cx - 2, by - 3, cx + 2, by + 11, 0xCC0D0705);
            g.fill(cx - 1, by - 2, cx + 1, by + 10, nCol);
        }

        Component cue = Component.translatable("hud.mod_template.miner_game.cue_lmb");
        g.drawCenteredString(font, cue, sw / 2, by + 15, ForgeUi.COL_MUTED);
    }
}
