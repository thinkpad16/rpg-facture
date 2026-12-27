package com.example.mod_template.client.smith;

import com.example.mod_template.registry.ModSounds;
import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.craft.play.OilPlay;
import com.example.mod_template.craft.play.Play;
import com.example.mod_template.craft.play.ProngPlay;
import com.example.mod_template.craft.play.SharpenPlay;
import com.example.mod_template.forge.ForgeAnvilBlock;
import com.example.mod_template.forge.ForgeAnvilBlockEntity;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.smith.ForgeOilItem;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.SmithOil;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 100% in-world, popup-free blacksmithing minigame controller for the three finishing/inlay actions dispatched via
 * {@link CraftGame.Start}:
 * <ul>
 *   <li>{@link CraftGame#SHARPEN} (Grindstone): KCD2-style blade-pressure honing across 3–5 edge segments (hold LMB
 *       to keep pressure inside the drifting golden band; sparks fly straight off the spinning wheel);</li>
 *   <li>{@link CraftGame#OIL} (Forge Anvil or in-hand): rhythmic cloth-wiping across 3–6 dry-steel zones (hold LMB
 *       over dry steel, release over glossy steel, tap RMB to re-dip the rag; golden sheen beads across the blade);</li>
 *   <li>{@link CraftGame#SET} (Forge Anvil gem inlay): crisp 3-prong timing taps to lock a cut gem into its socket.</li>
 * </ul>
 * Never opens a modal screen and never rotates or forces the player's camera.
 */
public final class SmithWorldSession {

    private static final double MAX_DIST_SQR = 3.8 * 3.8;
    private static final double MAX_HAND_DIST_SQR = 4.6 * 4.6;
    /** 2× longer tactile sharpening per blade segment (40 ticks of sweet-spot honing per zone). */
    public static final int SHARPEN_ZONE_GOAL = SharpenPlay.ZONE_GOAL;

    @Nullable
    private static SmithWorldSession active;

    private final CraftGame.Start start;
    private final BlockPos pos;
    private final int kind;
    private final int totalZones;
    private final ItemStack icon;
    private final ItemStack inlayGemIcon;
    private final ItemStack inlayGearIcon;
    private final boolean mandatory;
    private final boolean atAnvil;
    private final int accentColor;
    private final ForgeUi.PlaqueTheme theme;

    /** The game itself (one of the three below); the server plays it over from the same start and the moves sent. */
    private final Play play;
    private final SharpenPlay sharpen;
    private final OilPlay oil;
    private final ProngPlay prong;

    private int ticks;
    private boolean sent;
    private int endIn = -1;
    private boolean wasAttackDown;
    private boolean wasUseDown;

    // Floating status word below the crosshair gauge
    private String wordKey = "";
    private int wordColor = ForgeUi.COL_GOLD;
    private int wordAt = -100;

    private int smudgeFlash;
    // what only the screen shows: the wheel turning, the glint of a finished stretch, the dip, the tap
    private float wheelAngle;
    private float wheelAnglePrev;
    private float sharpenGlint;
    private float sharpenGlintPrev;
    private float dipAnim;
    private float dipAnimPrev;
    private float inlayTap;
    private float inlayTapPrev;

    private SmithWorldSession(Minecraft mc, CraftGame.Start start) {
        this.start = start;
        this.pos = start.pos().immutable();
        this.kind = start.kind();
        this.atAnvil = mc.level != null && mc.level.getBlockState(pos).getBlock() instanceof ForgeAnvilBlock;
        this.play = Play.of(kind, kind == CraftGame.SET, start.seed(), start.size(), start.ease());
        this.sharpen = play instanceof SharpenPlay p ? p : null;
        this.oil = play instanceof OilPlay p ? p : null;
        this.prong = play instanceof ProngPlay p ? p : null;
        this.totalZones = sharpen != null ? sharpen.totalZones : oil != null ? oil.totalZones : prong.totalZones;
        if (kind == CraftGame.SET) {
            this.accentColor = 0xFF000000 | (start.color() & 0xFFFFFF);
            this.mandatory = false;
            ItemStack gem = ItemStack.EMPTY;
            ItemStack gear = ItemStack.EMPTY;
            if (mc.player != null) {
                ItemStack main = mc.player.getMainHandItem();
                ItemStack off = mc.player.getOffhandItem();
                if (main.getItem() instanceof com.example.mod_template.jeweler.CutGemItem) {
                    gem = main.copyWithCount(1);
                    gear = off.copyWithCount(1);
                } else if (off.getItem() instanceof com.example.mod_template.jeweler.CutGemItem) {
                    gem = off.copyWithCount(1);
                    gear = main.copyWithCount(1);
                }
            }
            this.inlayGemIcon = gem.isEmpty() ? new ItemStack(Items.AMETHYST_SHARD) : gem;
            this.inlayGearIcon = gear;
            this.icon = !gem.isEmpty() ? gem : new ItemStack(ModBlocks.FORGE_ANVIL);
            this.theme = ForgeUi.PlaqueTheme.AMETHYST_GILDED;
        } else {
            Item target = BuiltInRegistries.ITEM.byId(start.color());
            this.icon = target != Items.AIR ? new ItemStack(target) : new ItemStack(Items.IRON_SWORD);
            this.inlayGemIcon = ItemStack.EMPTY;
            this.inlayGearIcon = ItemStack.EMPTY;
            this.mandatory = detectMandatory(mc, kind, pos, atAnvil);
            this.accentColor = kind == CraftGame.SHARPEN ? ForgeUi.COL_GOLD : ForgeUi.COL_CYAN;
            var rec = com.example.mod_template.smith.ForgingRecipes.CLIENT.forResult(target);
            this.theme = ForgeUi.PlaqueTheme.forTier(rec != null ? rec.tier() : 2);
        }

        this.wasAttackDown = mc.options.keyAttack.isDown();
        this.wasUseDown = mc.options.keyUse.isDown();
    }

    private static boolean detectMandatory(Minecraft mc, int kind, BlockPos pos, boolean atAnvil) {
        if (mc.player == null || mc.level == null) {
            return false;
        }
        if (kind == CraftGame.SHARPEN) {
            return ForgeWork.needsSharpen(mc.player.getMainHandItem())
                || ForgeWork.needsSharpen(mc.player.getOffhandItem());
        }
        if (kind == CraftGame.OIL) {
            if (atAnvil && mc.level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil) {
                return ForgeWork.needsOil(anvil.work());
            }
            return ForgeWork.needsOil(mc.player.getMainHandItem())
                || ForgeWork.needsOil(mc.player.getOffhandItem());
        }
        return false;
    }

    /** Starts an in-world session, cleanly cancelling any stale one first. */
    public static void begin(Minecraft mc, CraftGame.Start payload) {
        if (active != null && !active.sent) {
            active.cancel(mc);
        }
        active = new SmithWorldSession(mc, payload);
    }

    /** Clears active session state on disconnect without sending network packets. */
    public static void clear() {
        active = null;
    }

    /** Any session currently running or displaying its closing word. */
    @Nullable
    public static SmithWorldSession current() {
        return active;
    }

    /** True while an interactive session is actively waiting for player input. */
    public static boolean isActive() {
        return active != null && !active.sent;
    }

    /** Returns the active interactive session bound to {@code pos}, or {@code null}. */
    @Nullable
    public static SmithWorldSession at(BlockPos pos) {
        SmithWorldSession a = active;
        return a != null && !a.sent && a.pos.equals(pos) ? a : null;
    }

    /** Active station block position (Grindstone or Forge Anvil), or {@code null}. */
    @Nullable
    public static BlockPos activePos() {
        SmithWorldSession a = active;
        return a != null && !a.sent ? a.pos : null;
    }

    public static int activeKind() {
        SmithWorldSession a = active;
        return a != null && !a.sent ? a.kind : -1;
    }

    public static boolean isSharpening() {
        SmithWorldSession a = active;
        return a != null && !a.sent && a.kind == CraftGame.SHARPEN;
    }

    public static boolean isOilingInHand() {
        SmithWorldSession a = active;
        return a != null && !a.sent && a.kind == CraftGame.OIL && !a.atAnvil;
    }

    public static boolean isInlaying() {
        SmithWorldSession a = active;
        return a != null && !a.sent && a.kind == CraftGame.SET;
    }

    /** Smooth 0..1 entry blend over the first 6 ticks so first-person &amp; world transitions glide naturally. */
    public static float entryBlend(float partial) {
        SmithWorldSession a = active;
        if (a == null || a.sent) {
            return 0f;
        }
        return Mth.clamp((a.ticks + partial) / 6.0f, 0f, 1f);
    }

    public BlockPos pos() {
        return pos;
    }

    public int kind() {
        return kind;
    }

    public int totalZones() {
        return totalZones;
    }

    public int zoneIndex() {
        return sharpen != null ? sharpen.zoneIndex : prong != null ? prong.zoneIndex : oil.doneZones;
    }

    public ItemStack targetIcon() {
        return icon;
    }

    public ItemStack inlayGemIcon() {
        return inlayGemIcon;
    }

    public ItemStack inlayGearIcon() {
        return inlayGearIcon;
    }

    public int accentColor() {
        return accentColor;
    }

    /** Smooth overall sharpening blade sweep position (0 = heel .. 1 = tip) across all zones. */
    public float sharpenAlong(float partial) {
        float prog = Mth.lerp(partial, sharpen.zoneProgressPrev, sharpen.zoneProgress) / SHARPEN_ZONE_GOAL;
        return Mth.clamp((sharpen.zoneIndex + Mth.clamp(prog, 0f, 1f)) / Math.max(1f, totalZones), 0f, 1f);
    }

    public float sharpenOverheat(float partial) {
        return Mth.lerp(partial, sharpen.overheatPrev, sharpen.overheat);
    }

    public float wheelAngle(float partial) {
        return Mth.lerp(partial, wheelAnglePrev, wheelAngle);
    }

    public float sharpenGlint(float partial) {
        return Mth.lerp(partial, sharpenGlintPrev, sharpenGlint);
    }

    public boolean inBand() {
        return sharpen.inBand;
    }

    public boolean overPress() {
        return sharpen.overPress;
    }

    public float oilCursor(float partial) {
        return Mth.lerp(partial, oil.cursorPrev, oil.cursor);
    }

    public float oilZoneFill(int idx) {
        return idx >= 0 && idx < oil.zoneFill.length ? oil.zoneFill[idx] : 0f;
    }

    public float inlayProgress(float partial) {
        return prong.share(partial);
    }

    public float inlayZoneWidth() {
        return prong.zone;
    }

    public float inlayCoreWidth() {
        return prong.core;
    }

    public int lockedProngs() {
        return prong.lockedProngs;
    }

    public static float inlayTapPulse(float partial) {
        SmithWorldSession a = active;
        if (a == null || a.sent || a.kind != CraftGame.SET) {
            return 0f;
        }
        return Mth.lerp(partial, a.inlayTapPrev, a.inlayTap);
    }

    /** Normalized grindstone press (0..1) for smooth first-person blade pose. */
    public static float grindPress(float partial) {
        SmithWorldSession a = active;
        if (a == null || a.sent || a.kind != CraftGame.SHARPEN) {
            return 0f;
        }
        return Mth.lerp(partial, a.sharpen.pressurePrev, a.sharpen.pressure);
    }

    /** True while blade is actively sparking inside or near the grindstone band. */
    public static boolean isGrinding() {
        SmithWorldSession a = active;
        return a != null && !a.sent && a.kind == CraftGame.SHARPEN && a.sharpen.pressure > 0.24f;
    }

    /** Signed oil-wipe offset (-1..+1) for smooth first-person bottle/rag sway. */
    public static float oilWipe(float partial) {
        SmithWorldSession a = active;
        if (a == null || a.sent || a.kind != CraftGame.OIL) {
            return 0f;
        }
        return (Mth.lerp(partial, a.oil.cursorPrev, a.oil.cursor) - 0.5f) * 2.0f;
    }

    /** True while the oiled rag is actively pressed down during an oil session. */
    public static boolean isOiling() {
        SmithWorldSession a = active;
        return a != null && !a.sent && a.kind == CraftGame.OIL && a.oil.rubbing;
    }

    /** Dip pulse (0..1) when re-wetting the rag on RMB. */
    public static float oilDip(float partial) {
        SmithWorldSession a = active;
        if (a == null || a.sent || a.kind != CraftGame.OIL) {
            return 0f;
        }
        return Mth.lerp(partial, a.dipAnimPrev, a.dipAnim);
    }

    /** Forwarded from client {@code AttackBlockCallback} so taps onto blocks register immediately without mining. */
    public static void onAttackCallback(Minecraft mc) {
        SmithWorldSession a = active;
        if (a != null && !a.sent && a.kind == CraftGame.SET) {
            a.tapInlay(mc);
        }
    }

    /** Forwarded from client use callbacks so RMB re-dips the oiled rag instead of restarting the minigame. */
    public static void onUseCallback(Minecraft mc) {
        SmithWorldSession a = active;
        if (a != null && !a.sent && a.kind == CraftGame.OIL) {
            a.redipRag(mc);
        }
    }

    public static void tick(Minecraft mc) {
        SmithWorldSession a = active;
        if (a == null) {
            return;
        }
        if (mc.player == null || mc.level == null) {
            active = null;
            return;
        }
        a.ticks++;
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
        boolean useDown = mc.options.keyUse.isDown();
        boolean attackEdge = attackDown && !a.wasAttackDown;
        boolean useEdge = useDown && !a.wasUseDown;
        a.wasAttackDown = attackDown;
        a.wasUseDown = useDown;

        switch (a.kind) {
            case CraftGame.SHARPEN -> a.tickSharpen(mc, attackDown);
            case CraftGame.OIL -> a.tickOil(mc, attackDown, useEdge);
            case CraftGame.SET -> a.tickInlay(mc, attackEdge);
            default -> a.cancel(mc);
        }
    }

    private boolean stillValid(Minecraft mc) {
        double maxDist = (kind == CraftGame.OIL && !atAnvil) ? MAX_HAND_DIST_SQR : MAX_DIST_SQR;
        if (mc.player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) > maxDist) {
            return false;
        }
        ItemStack main = mc.player.getMainHandItem();
        ItemStack off = mc.player.getOffhandItem();
        if (kind == CraftGame.SHARPEN) {
            if (!mc.level.getBlockState(pos).is(Blocks.GRINDSTONE)) {
                return false;
            }
            return isSharpenCandidate(main) || isSharpenCandidate(off);
        }
        if (kind == CraftGame.OIL) {
            boolean hasOil = main.getItem() instanceof ForgeOilItem || off.getItem() instanceof ForgeOilItem;
            if (!hasOil) {
                return false;
            }
            if (atAnvil) {
                return mc.level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil
                    && SmithOil.oilable(anvil.work());
            }
            return SmithOil.oilable(main) || SmithOil.oilable(off);
        }
        return mc.level.getBlockState(pos).getBlock() instanceof ForgeAnvilBlock;
    }

    private static boolean isSharpenCandidate(ItemStack stack) {
        return !stack.isEmpty() && (ForgeWork.needsSharpen(stack) || stack.isDamageableItem());
    }

    private void cancel(Minecraft mc) {
        if (!sent) {
            sent = true;
            endIn = 18;
            say("hud.mod_template.smith_game.cancelled", ForgeUi.COL_MUTED);
            if (mc.getConnection() != null) {
                ClientPlayNetworking.send(CraftGame.Result.closed(start.token()));
            }
        }
    }

    private void endIfOver(Minecraft mc) {
        if (sent || !play.over()) {
            return;
        }
        sent = true;
        endIn = 26;
        if (mc.getConnection() != null) {
            ClientPlayNetworking.send(CraftGame.Result.of(start.token(), play));
        }
    }

    private void say(String key, int color) {
        this.wordKey = key;
        this.wordColor = color;
        this.wordAt = ticks;
    }

    // ------------------------------------------------------------------ SHARPEN

    private void tickSharpen(Minecraft mc, boolean holding) {
        if (smudgeFlash > 0) {
            smudgeFlash--;
        }
        wheelAnglePrev = wheelAngle;
        sharpenGlintPrev = sharpenGlint;
        sharpenGlint = Math.max(0f, sharpenGlint - 0.11f);
        sharpen.hold(holding);
        sharpen.tick();
        wheelAngle += 14.0f + sharpen.pressure * 24.0f;
        boolean inCore = sharpen.inCore;
        boolean inBand = sharpen.inBand;

        Vec3 wheel = grindPoint(mc);
        Vec3 toPlayer = mc.player.getEyePosition().subtract(wheel).normalize();
        var rnd = mc.level.random;

        if (inBand) {
            if (ticks % (inCore ? 4 : 5) == 0) {
                mc.level.playLocalSound(pos, ModSounds.FORGE_SHARPEN, SoundSource.BLOCKS,
                    inCore ? 0.34f : 0.24f, inCore ? 1.48f + 0.06f * sharpen.zoneIndex : 1.24f, false);
            }
            int sparks = inCore ? 3 : 2;
            for (int i = 0; i < sparks; i++) {
                mc.level.addParticle(ParticleTypes.CRIT,
                    wheel.x + (rnd.nextDouble() - 0.5) * 0.14,
                    wheel.y + (rnd.nextDouble() - 0.5) * 0.10,
                    wheel.z + (rnd.nextDouble() - 0.5) * 0.14,
                    toPlayer.x * 0.22 + (rnd.nextDouble() - 0.5) * 0.18,
                    0.12 + rnd.nextDouble() * 0.16,
                    toPlayer.z * 0.22 + (rnd.nextDouble() - 0.5) * 0.18);
            }
            if (inCore && ticks % 2 == 0) {
                mc.level.addParticle(ParticleTypes.WAX_ON,
                    wheel.x + (rnd.nextDouble() - 0.5) * 0.16,
                    wheel.y + 0.06,
                    wheel.z + (rnd.nextDouble() - 0.5) * 0.16,
                    toPlayer.x * 0.08, 0.10, toPlayer.z * 0.08);
            }
        } else if (sharpen.overPress) {
            if (ticks % 4 == 0) {
                mc.level.playLocalSound(pos, ModSounds.FORGE_SHARPEN, SoundSource.BLOCKS, 0.36f, 0.64f, false);
                mc.level.addParticle(ParticleTypes.LAVA, wheel.x, wheel.y + 0.04, wheel.z, 0, 0.06, 0);
            }
            mc.level.addParticle(ParticleTypes.SMOKE,
                wheel.x + (rnd.nextDouble() - 0.5) * 0.18, wheel.y + 0.08, wheel.z + (rnd.nextDouble() - 0.5) * 0.18,
                0, 0.04, 0);
            if (sharpen.burned) {
                smudgeFlash = 10;
                say("hud.mod_template.sharpen.word.burn", ForgeUi.COL_RED);
                mc.level.playLocalSound(pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.35f, 1.45f, false);
            }
        } else {
            if (holding && ticks % 7 == 0) {
                mc.level.playLocalSound(pos, SoundEvents.STONE_STEP, SoundSource.BLOCKS, 0.22f, 0.95f, false);
            }
        }

        if (sharpen.zoneDone > 0) {
            int g = sharpen.zoneDone;
            sharpenGlint = 1.0f;
            mc.level.playLocalSound(pos, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.18f, 1.50f + 0.11f * sharpen.zoneIndex, false);
            if (g == 3) {
                mc.level.addParticle(ParticleTypes.FLASH, wheel.x, wheel.y + 0.08, wheel.z, 0, 0, 0);
                say("hud.mod_template.sharpen.word.razor", ForgeUi.COL_GOLD);
            } else if (g == 2) {
                say("hud.mod_template.sharpen.word.sharp", ForgeUi.COL_GREEN);
            } else {
                say("hud.mod_template.sharpen.word.rough", ForgeUi.COL_WARN);
            }
            for (int i = 0; i < 6 + g * 2; i++) {
                mc.level.addParticle(ParticleTypes.CRIT, wheel.x, wheel.y + 0.06, wheel.z,
                    (rnd.nextDouble() - 0.5) * 0.32, 0.14 + rnd.nextDouble() * 0.20, (rnd.nextDouble() - 0.5) * 0.32);
            }
        }
        endIfOver(mc);
    }

    private Vec3 grindPoint(Minecraft mc) {
        Vec3 c = Vec3.atCenterOf(pos).add(0, 0.16, 0);
        Vec3 dir = mc.player.getEyePosition().subtract(c);
        Vec3 flat = new Vec3(dir.x, 0, dir.z);
        if (flat.lengthSqr() > 1e-4) {
            c = c.add(flat.normalize().scale(0.18));
        }
        return c;
    }

    // ------------------------------------------------------------------ OIL

    private void redipRag(Minecraft mc) {
        int before = oil.dips;
        oil.input(Play.DIP);
        if (oil.dips == before) {
            return;
        }
        dipAnim = 1.0f;
        mc.level.playLocalSound(pos, SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.42f, 1.28f, false);
        say("hud.mod_template.oil.word.dipped", ForgeUi.COL_CYAN);
        Vec3 p = oilPoint(mc, oil.cursor);
        for (int i = 0; i < 4; i++) {
            mc.level.addParticle(ParticleTypes.WAX_ON,
                p.x + (mc.level.random.nextDouble() - 0.5) * 0.18,
                p.y + 0.08,
                p.z + (mc.level.random.nextDouble() - 0.5) * 0.18,
                0, 0.06, 0);
        }
    }

    private void tickOil(Minecraft mc, boolean holding, boolean useEdge) {
        dipAnimPrev = dipAnim;
        dipAnim = Math.max(0f, dipAnim - 0.14f);
        if (smudgeFlash > 0) {
            smudgeFlash--;
        }
        if (useEdge) {
            redipRag(mc);
        }
        oil.hold(holding);
        oil.tick();
        Vec3 p = oilPoint(mc, oil.cursor);
        var rnd = mc.level.random;

        if (oil.rub == OilPlay.DRY) {
            if (ticks % 8 == 0) {
                mc.level.playLocalSound(pos, SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 0.28f, 0.72f, false);
            }
            return;
        }
        if (oil.rub == OilPlay.LIFTED) {
            return;
        }
        if (oil.rub == OilPlay.CLEAN) {
            if (ticks % 2 == 0) {
                mc.level.addParticle(ParticleTypes.WAX_ON,
                    p.x + (rnd.nextDouble() - 0.5) * 0.12,
                    p.y + 0.05,
                    p.z + (rnd.nextDouble() - 0.5) * 0.12,
                    0, 0.05, 0);
            }
            if (ticks % 6 == 0) {
                mc.level.playLocalSound(pos, ModSounds.FORGE_OIL, SoundSource.PLAYERS, 0.26f, 1.15f + 0.15f * oil.cursor, false);
                mc.level.playLocalSound(pos, SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.PLAYERS, 0.10f, 1.25f, false);
            }
            if (oil.zoneDone) {
                mc.level.playLocalSound(pos, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.14f, 1.58f + 0.08f * oil.doneZones, false);
                for (int i = 0; i < 6; i++) {
                    mc.level.addParticle(ParticleTypes.WAX_ON,
                        p.x + (rnd.nextDouble() - 0.5) * 0.18,
                        p.y + 0.08,
                        p.z + (rnd.nextDouble() - 0.5) * 0.18,
                        (rnd.nextDouble() - 0.5) * 0.08, 0.09, (rnd.nextDouble() - 0.5) * 0.08);
                }
                say("hud.mod_template.oil.word.glossy", ForgeUi.COL_GOLD);
                if (oil.over()) {
                    say(oil.grade >= 3 ? "hud.mod_template.oil.word.mirror" : "hud.mod_template.oil.word.glossy",
                        oil.grade >= 3 ? ForgeUi.COL_GOLD : ForgeUi.COL_GREEN);
                    endIfOver(mc);
                }
            }
        } else {
            smudgeFlash = 7;
            if (ticks % 6 == 0) {
                mc.level.addParticle(ParticleTypes.SMOKE, p.x, p.y + 0.06, p.z, 0, 0.025, 0);
                mc.level.playLocalSound(pos, SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 0.20f, 0.78f, false);
            }
        }
    }

    private Vec3 oilPoint(Minecraft mc, float along) {
        if (atAnvil) {
            BlockState st = mc.level.getBlockState(pos);
            Direction facing = st.getBlock() instanceof ForgeAnvilBlock ? st.getValue(ForgeAnvilBlock.FACING) : Direction.SOUTH;
            Vec3 center = ForgeVisuals.workCentre(pos, facing);
            Vec3 step = new Vec3(facing.getStepX(), 0, facing.getStepZ());
            return center.add(step.scale((along - 0.5f) * 0.90f)).add(0, 0.03, 0);
        }
        Vec3 eye = mc.player.getEyePosition();
        Vec3 look = mc.player.getViewVector(1f);
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() > 1e-4) {
            right = right.normalize();
        }
        return eye.add(look.scale(1.05)).add(right.scale((along - 0.5f) * 0.45)).add(0, -0.22, 0);
    }

    // ------------------------------------------------------------------ INLAY (SET)

    private void tickInlay(Minecraft mc, boolean attackEdge) {
        inlayTapPrev = inlayTap;
        inlayTap = Math.max(0f, inlayTap - 0.16f);
        int before = prong.taps;
        prong.tick();
        if (prong.ticks == prong.prongStartTick) {
            mc.level.playLocalSound(pos, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS,
                0.28f, 1.32f + 0.12f * prong.zoneIndex, false);
        }
        if (prong.taps != before) {
            mc.level.playLocalSound(pos, ModSounds.get("craft.prong_slip"), SoundSource.PLAYERS, 0.50f, 0.90f, false);
            say("hud.mod_template.inlay.word.slip", ForgeUi.COL_RED);
            endIfOver(mc);
        } else if (attackEdge) {
            tapInlay(mc);
        }
    }

    private void tapInlay(Minecraft mc) {
        if (sent) {
            return;
        }
        int before = prong.taps;
        prong.input(Play.PRESS);
        if (prong.taps == before) {
            return;
        }
        int g = prong.lastTap;
        if (g < 0) {
            mc.level.playLocalSound(pos, SoundEvents.ANVIL_STEP, SoundSource.PLAYERS, 0.40f, 0.72f, false);
            say("hud.mod_template.forge.word.early", ForgeUi.COL_WARN);
            return;
        }
        BlockState st = mc.level.getBlockState(pos);
        Direction facing = st.getBlock() instanceof ForgeAnvilBlock ? st.getValue(ForgeAnvilBlock.FACING) : Direction.SOUTH;
        Vec3 c = ForgeVisuals.workCentre(pos, facing).add(0, 0.08, 0);
        var rnd = mc.level.random;
        mc.level.playLocalSound(pos, ModSounds.get("craft.prong_set"), SoundSource.PLAYERS, 0.24f, 1.48f + 0.14f * g, false);
        if (g >= 2) {
            mc.level.playLocalSound(pos, SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 0.34f, 1.55f + 0.10f * prong.zoneIndex, false);
        }
        for (int i = 0; i < 4 + g * 3; i++) {
            mc.level.addParticle(g == 3 && i % 2 == 0 ? ParticleTypes.END_ROD : ParticleTypes.CRIT,
                c.x, c.y, c.z,
                (rnd.nextDouble() - 0.5) * 0.24, 0.08 + rnd.nextDouble() * 0.16, (rnd.nextDouble() - 0.5) * 0.24);
        }
        String key = g == 3 ? "hud.mod_template.inlay.word.locked"
            : g == 2 ? "hud.mod_template.inlay.word.snug" : "hud.mod_template.inlay.word.loose";
        int col = g == 3 ? ForgeUi.COL_GOLD : g == 2 ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN;
        inlayTap = 1.0f;
        say(key, col);
        endIfOver(mc);
    }

    // ------------------------------------------------------------------ HUD

    public void renderHud(GuiGraphics g, float partial) {
        Font font = Minecraft.getInstance().font;
        int sw = g.guiWidth();
        int sh = g.guiHeight();
        if (!sent) {
            switch (kind) {
                case CraftGame.SHARPEN -> renderSharpenHud(g, font, sw, sh, partial);
                case CraftGame.OIL -> renderOilHud(g, font, sw, sh, partial);
                case CraftGame.SET -> renderInlayHud(g, font, sw, sh, partial);
                default -> { }
            }
        }
        float age = ticks + partial - wordAt;
        if (!wordKey.isEmpty() && age >= 0f && age < 24f) {
            int alpha = Mth.clamp(Math.round(255 * (1f - age / 24f)), 18, 255);
            float scale = age < 4f ? 1.32f - age * 0.08f : 1f;
            int wy = sh / 2 + (sent ? 14 : 44) - Math.round(age * 0.4f);
            g.pose().pushPose();
            g.pose().translate(sw / 2f, wy, 0);
            g.pose().scale(scale, scale, 1f);
            g.drawCenteredString(font, Component.translatable(wordKey), 0, 0, (wordColor & 0xFFFFFF) | (alpha << 24));
            g.pose().popPose();
        }
    }

    private void renderSharpenHud(GuiGraphics g, Font font, int sw, int sh, float partial) {
        int cur = Math.min(sharpen.zoneIndex + 1, totalZones);
        Component title = Component.translatable("hud.mod_template.sharpen.title")
            .append(Component.literal(" · " + cur + "/" + totalZones).withStyle(ChatFormatting.YELLOW));
        Component badge = Component.translatable(mandatory
            ? "hud.mod_template.smith_game.mandatory" : "hud.mod_template.sharpen.refresh");
        Component zoneName = Component.translatable("hud.mod_template.sharpen.zone." + sharpenZoneKey(sharpen.zoneIndex, totalZones));
        Component how = Component.translatable("hud.mod_template.sharpen.how");

        int w = Mth.clamp(Math.max(font.width(how) + 20, font.width(title) + font.width(badge) + 46), 258, sw - 20);
        int x0 = sw / 2 - w / 2;
        int y0 = 6;
        ForgeUi.drawPlaque(g, x0, y0, w, 54, theme, mandatory ? ForgeUi.COL_GOLD : 0);
        ForgeUi.drawItemSocket(g, x0 + 6, y0 + 5, icon, theme);

        int tx = x0 + 28;
        g.drawString(font, title, tx, y0 + 5, ForgeUi.COL_GOLD, true);
        int pw = ForgeUi.pillWidth(font, badge);
        ForgeUi.drawPill(g, font, x0 + w - 7 - pw, y0 + 4, badge,
            mandatory ? 0xC0503810 : 0x90262018, mandatory ? ForgeUi.COL_GOLD : ForgeUi.BRASS_MID,
            mandatory ? ForgeUi.COL_GOLD : ForgeUi.COL_CREAM);
        g.drawString(font, zoneName, tx, y0 + 16, ForgeUi.COL_CREAM, false);

        // Segment pips
        int pipW = totalZones >= 6 ? 20 : 24;
        int pipGap = 5;
        int totalPipW = totalZones * pipW + (totalZones - 1) * pipGap;
        int px0 = sw / 2 - totalPipW / 2;
        int py = y0 + 29;
        for (int i = 0; i < totalZones; i++) {
            int px = px0 + i * (pipW + pipGap);
            g.fill(px - 1, py - 1, px + pipW + 1, py + 7, 0xCC120B08);
            g.fill(px, py, px + pipW, py + 6, 0xFF2B211A);
            if (i < sharpen.zoneIndex) {
                int c = sharpen.zoneGrades[i] >= 3 ? ForgeUi.COL_GOLD : sharpen.zoneGrades[i] == 2 ? ForgeUi.COL_GREEN : ForgeUi.COL_WARN;
                g.fill(px, py, px + pipW, py + 6, c);
                g.fill(px, py, px + pipW, py + 1, 0x48FFFFFF);
            } else if (i == sharpen.zoneIndex) {
                int fw = Math.round(pipW * Mth.clamp(sharpen.zoneProgress / SHARPEN_ZONE_GOAL, 0f, 1f));
                g.fill(px, py, px + fw, py + 6, ForgeUi.COL_CYAN);
                g.fill(px, py, px + pipW, py + 1, 0x80FFE290);
            }
        }
        g.drawCenteredString(font, how, sw / 2, y0 + 40, ForgeUi.COL_MUTED);

        // Compact crosshair pressure gauge (leaves the spinning stone & sparks fully unobstructed!)
        int bw = 128;
        int shakeX = smudgeFlash > 0 ? ((ticks & 1) == 0 ? 2 : -2) : 0;
        int bx = sw / 2 - bw / 2 + shakeX;
        int by = sh / 2 + 16;
        g.fill(bx - 2, by - 2, bx + bw + 2, by + 10, 0xC8100A07);
        g.fill(bx, by, bx + bw, by + 8, 0xFF241B15);
        int z0 = bx + Math.round(bw * Mth.clamp(sharpen.bandCenter - sharpen.halfBand, 0f, 1f));
        int z1 = bx + Math.round(bw * Mth.clamp(sharpen.bandCenter + sharpen.halfBand, 0f, 1f));
        int c0 = bx + Math.round(bw * Mth.clamp(sharpen.bandCenter - sharpen.halfBand * 0.48f, 0f, 1f));
        int c1 = bx + Math.round(bw * Mth.clamp(sharpen.bandCenter + sharpen.halfBand * 0.48f, 0f, 1f));
        int o0 = bx + Math.round(bw * Mth.clamp(sharpen.bandCenter + sharpen.halfBand + 0.09f, 0f, 1f));
        g.fill(z0, by, z1, by + 8, 0xFF3E8E4C);
        g.fill(c0, by, c1, by + 8, 0xFFFFD048);
        if (o0 < bx + bw) {
            g.fill(o0, by, bx + bw, by + 8, 0x99A8241C);
        }
        g.fill(z0, by, z1, by + 1, 0x48FFFFFF);

        float pDraw = Mth.lerp(partial, sharpen.pressurePrev, sharpen.pressure);
        int nx = bx + Math.round(bw * Mth.clamp(pDraw, 0f, 1f));
        boolean inBand = Math.abs(pDraw - sharpen.bandCenter) <= sharpen.halfBand;
        boolean over = pDraw > sharpen.bandCenter + sharpen.halfBand + 0.09f;
        int nCol = over ? ForgeUi.COL_RED : inBand ? 0xFFFFF8C4 : 0xFFFFFFFF;
        g.fill(nx - 2, by - 3, nx + 2, by + 11, 0xCC0D0705);
        g.fill(nx - 1, by - 2, nx + 1, by + 10, nCol);

        // Slim current-zone progress strip + overheat glow
        int py2 = by + 12;
        g.fill(bx - 1, py2 - 1, bx + bw + 1, py2 + 4, 0xB8100A07);
        g.fill(bx, py2, bx + bw, py2 + 3, 0xFF201812);
        int fillW = Math.round(bw * Mth.clamp(sharpen.zoneProgress / SHARPEN_ZONE_GOAL, 0f, 1f));
        g.fill(bx, py2, bx + fillW, py2 + 3, inBand ? ForgeUi.COL_GOLD : ForgeUi.COL_CYAN);
        if (sharpen.overheat > 0.08f) {
            int ow = Math.round(bw * sharpen.overheat);
            g.fill(bx, by - 4, bx + ow, by - 2, ticks / 3 % 2 == 0 ? ForgeUi.COL_RED : 0xFFFF9868);
        }
        if (sharpen.overheat > 0.35f) {
            Component warnPill = Component.translatable("hud.mod_template.sharpen.overheat_pill");
            int wp = ForgeUi.pillWidth(font, warnPill);
            int pCol = ticks / 4 % 2 == 0 ? 0xFFFF5840 : 0xFFFFC878;
            ForgeUi.drawPill(g, font, sw / 2 - wp / 2, by - 18, warnPill, 0xCC2A0B08, pCol, pCol);
        }

        String cueKey = over ? "hud.mod_template.sharpen.cue.release"
            : inBand ? "hud.mod_template.sharpen.cue.hold"
            : "hud.mod_template.sharpen.cue.press";
        int cueCol = over ? ForgeUi.COL_RED : inBand ? ForgeUi.COL_GREEN : ForgeUi.COL_CREAM;
        g.drawCenteredString(font, Component.translatable(cueKey), sw / 2, by + 19, cueCol);
    }

    private static int sharpenZoneKey(int idx, int total) {
        if (idx <= 0) {
            return 0;
        }
        if (idx >= total - 1) {
            return 4;
        }
        if (total == 3) {
            return 2;
        }
        if (total == 4) {
            return idx == 1 ? 1 : 3;
        }
        return Mth.clamp(idx, 0, 4);
    }

    private void renderOilHud(GuiGraphics g, Font font, int sw, int sh, float partial) {
        Component title = Component.translatable("hud.mod_template.oil.title")
            .append(Component.literal(" · " + oil.doneZones + "/" + totalZones).withStyle(ChatFormatting.AQUA));
        Component badge = Component.translatable(mandatory
            ? "hud.mod_template.smith_game.mandatory" : "hud.mod_template.oil.refresh");
        Component sub = Component.translatable(oil.ragOil <= 0.14f
            ? "hud.mod_template.oil.redip" : "hud.mod_template.oil.how_short");
        Component how = Component.translatable("hud.mod_template.oil.how");

        int w = Mth.clamp(Math.max(font.width(how) + 20, font.width(title) + font.width(badge) + 46), 258, sw - 20);
        int x0 = sw / 2 - w / 2;
        int y0 = 6;
        ForgeUi.drawPlaque(g, x0, y0, w, 46, theme, mandatory ? ForgeUi.COL_GOLD : ForgeUi.COL_CYAN);
        ForgeUi.drawItemSocket(g, x0 + 6, y0 + 5, icon, theme);

        int tx = x0 + 28;
        g.drawString(font, title, tx, y0 + 5, ForgeUi.COL_CYAN, true);
        int pw = ForgeUi.pillWidth(font, badge);
        ForgeUi.drawPill(g, font, x0 + w - 7 - pw, y0 + 4, badge,
            mandatory ? 0xC0503810 : 0x90182C34, mandatory ? ForgeUi.COL_GOLD : ForgeUi.COL_CYAN,
            mandatory ? ForgeUi.COL_GOLD : ForgeUi.COL_CYAN);
        g.drawString(font, sub, tx, y0 + 16,
            oil.ragOil <= 0.14f ? (ticks / 4 % 2 == 0 ? ForgeUi.COL_WARN : 0xFFFFFFFF) : ForgeUi.COL_CREAM, false);
        g.drawCenteredString(font, how, sw / 2, y0 + 31, ForgeUi.COL_MUTED);

        // Segmented dry-steel strip below the crosshair with oscillating rag cursor
        int segW = 24;
        int gap = 3;
        int bw = totalZones * segW + (totalZones - 1) * gap;
        int shakeX = smudgeFlash > 0 ? ((ticks & 1) == 0 ? 2 : -2) : 0;
        int bx = sw / 2 - bw / 2 + shakeX;
        int by = sh / 2 + 16;
        g.fill(bx - 3, by - 3, bx + bw + 3, by + 11, smudgeFlash > 0 ? 0xC85A1810 : 0xC8100A07);
        for (int i = 0; i < totalZones; i++) {
            int sx = bx + i * (segW + gap);
            float f = oil.zoneFill[i];
            g.fill(sx, by, sx + segW, by + 8, f >= 1f ? 0xFFC89832 : 0xFF3E3B39);
            if (f > 0f && f < 1f) {
                int fh = Math.max(1, Math.round(8 * f));
                g.fill(sx, by + 8 - fh, sx + segW, by + 8, 0xFF5CC4DE);
            }
            if (f >= 1f) {
                g.fill(sx, by, sx + segW, by + 2, 0x70FFF6CC);
            }
        }
        float cDraw = Mth.lerp(partial, oil.cursorPrev, oil.cursor);
        int cx = bx + Math.round(bw * Mth.clamp(cDraw, 0f, 1f));
        int curCol = oil.ragOil <= 0.02f ? ForgeUi.COL_WARN : oil.rubbing ? 0xFFFFF4B8 : 0xFFE6DEC8;
        g.fill(cx - 2, by - 4, cx + 2, by + 12, 0xCC0D0705);
        g.fill(cx - 1, by - 3, cx + 1, by + 11, curCol);

        // Rag oil meter underneath
        int ry = by + 13;
        g.fill(bx - 1, ry - 1, bx + bw + 1, ry + 4, 0xB8100A07);
        g.fill(bx, ry, bx + bw, ry + 3, 0xFF201812);
        int rw = Math.round(bw * oil.ragOil);
        g.fill(bx, ry, bx + rw, ry + 3, oil.ragOil <= 0.20f ? ForgeUi.COL_WARN : 0xFFDCA63C);
        if (oil.ragOil <= 0.25f) {
            Component redipPill = Component.translatable("hud.mod_template.oil.redip_pill");
            int rp = ForgeUi.pillWidth(font, redipPill);
            int rCol = ticks / 5 % 2 == 0 ? 0xFFFFD868 : ForgeUi.COL_WARN;
            ForgeUi.drawPill(g, font, sw / 2 - rp / 2, by - 18, redipPill, 0xCC24170A, rCol, rCol);
        }

        int z = Mth.clamp((int) (cDraw * totalZones), 0, totalZones - 1);
        String cueKey = oil.ragOil <= 0.02f ? "hud.mod_template.oil.cue.redip"
            : oil.zoneFill[z] >= 1f ? "hud.mod_template.oil.cue.lift"
            : "hud.mod_template.oil.cue.rub";
        int cueCol = oil.ragOil <= 0.02f ? ForgeUi.COL_WARN
            : oil.zoneFill[z] >= 1f ? ForgeUi.COL_MUTED : ForgeUi.COL_GOLD;
        g.drawCenteredString(font, Component.translatable(cueKey), sw / 2, by + 20, cueCol);
    }

    private void renderInlayHud(GuiGraphics g, Font font, int sw, int sh, float partial) {
        int cur = Math.min(prong.zoneIndex + 1, totalZones);
        Component title = Component.translatable("hud.mod_template.inlay.title")
            .append(Component.literal(" · " + cur + "/" + totalZones).withStyle(ChatFormatting.YELLOW));
        Component how = Component.translatable("hud.mod_template.inlay.how");
        int w = Mth.clamp(Math.max(font.width(how) + 40, font.width(title) + 46), 240, sw - 20);
        int x0 = sw / 2 - w / 2;
        int y0 = 6;
        ForgeUi.drawPlaque(g, x0, y0, w, 46, theme, accentColor);
        ForgeUi.drawItemSocket(g, x0 + 6, y0 + 5, icon, theme);
        g.drawString(font, title, x0 + 28, y0 + 6, accentColor, true);
        g.drawString(font, how, x0 + 28, y0 + 18, ForgeUi.COL_CREAM, false);

        int pipW = 18;
        int pipGap = 6;
        int totalPipW = totalZones * pipW + (totalZones - 1) * pipGap;
        int px0 = sw / 2 - totalPipW / 2;
        int py = y0 + 34;
        for (int i = 0; i < totalZones; i++) {
            int px = px0 + i * (pipW + pipGap);
            int c = switch (prong.zoneGrades[i]) {
                case 3 -> ForgeUi.COL_GOLD;
                case 2 -> ForgeUi.COL_GREEN;
                case 1 -> ForgeUi.COL_WARN;
                case 0 -> ForgeUi.COL_RED;
                default -> i == prong.zoneIndex ? (ticks / 4 % 2 == 0 ? accentColor : 0xFFA09888) : 0xFF342A22;
            };
            g.fill(px - 1, py - 1, px + pipW + 1, py + 6, 0xCC120B08);
            g.fill(px, py, px + pipW, py + 5, c);
        }

        int bw = 128;
        int shakeX = smudgeFlash > 0 ? ((ticks & 1) == 0 ? 2 : -2) : 0;
        int bx = sw / 2 - bw / 2 + shakeX;
        int by = sh / 2 + 16;
        g.fill(bx - 2, by - 2, bx + bw + 2, by + 9, 0xC8100A07);
        g.fill(bx, by, bx + bw, by + 7, 0xFF241B15);
        int z0 = bx + Math.round(bw * (0.5f - prong.zone / 2f));
        int z1 = bx + Math.round(bw * (0.5f + prong.zone / 2f));
        int c0 = bx + Math.round(bw * (0.5f - prong.core / 2f));
        int c1 = bx + Math.round(bw * (0.5f + prong.core / 2f));
        g.fill(z0, by, z1, by + 7, 0xFF3E8E4C);
        g.fill(c0, by, c1, by + 7, accentColor);
        float sDraw = prong.share(partial);
        if (sDraw >= 0f) {
            int cx = bx + Math.round(bw * Mth.clamp(sDraw, 0f, 1f));
            boolean inCore = Math.abs(sDraw - 0.5f) <= prong.core / 2f;
            g.fill(cx - 1, by - 3, cx + 2, by + 10, inCore ? 0xFFFFF8C4 : 0xFFFFFFFF);
        }
    }
}
