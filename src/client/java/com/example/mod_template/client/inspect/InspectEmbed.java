package com.example.mod_template.client.inspect;

import com.example.mod_template.client.profession.ProfessionInspectHud;
import com.example.mod_template.client.smith.ForgeInspectHud;
import java.util.function.Predicate;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Where the profession cards go when a block tooltip mod (Jade) draws its own box at the top of the screen, the same
 * place as ours. A block's card is drawn inside that box (by {@code compat.jade.JadeInspect}, loaded only with
 * Jade); our own card of that block is then left out. A card that is not a block's (the metal held in the tongs)
 * goes below the box. Without Jade nothing here is ever set, and the cards stay where they always were.
 */
public final class InspectEmbed {

    /** How long after its last frame the tooltip still counts as shown (a frame or two at low frame rates). */
    private static final long FRESH_NANOS = 150_000_000L;
    public static final int TOP = 7;

    private static volatile long embeddedAt;
    private static volatile long boxAt;
    private static volatile int boxBottom;
    @Nullable
    private static volatile Predicate<BlockState> externalActive;

    private InspectEmbed() {
    }

    /** Installs a synchronous check from Jade so our standalone HUD never flashes on the first hover frame. */
    public static void setExternalActiveCheck(@Nullable Predicate<BlockState> check) {
        externalActive = check;
    }

    /** The card of the block the player looks at, ready for the other tooltip; null when the block has none. */
    @Nullable
    public static InspectPanel blockPanel(BlockHitResult hit, float partial) {
        InspectPanel panel = ForgeInspectHud.blockPanel(hit, partial);
        return panel != null ? panel : ProfessionInspectHud.blockPanel(hit, partial);
    }

    /** The other tooltip has just drawn our block card. */
    public static void markEmbedded() {
        embeddedAt = System.nanoTime();
    }

    /** The other tooltip has just drawn its box, its bottom edge at {@code bottom} (GUI pixels). */
    public static void markBox(int bottom) {
        boxBottom = bottom;
        boxAt = System.nanoTime();
    }

    /** Whether the block's card is in the other tooltip now, so ours is not to be drawn. */
    public static boolean embedded() {
        return System.nanoTime() - embeddedAt < FRESH_NANOS;
    }

    /**
     * Frame-0 accurate check: returns true immediately when Jade is active and configured to embed our card for
     * {@code state}, preventing any 1-2 frame flash of the standalone HUD before Jade's tooltip renders.
     */
    public static boolean embedded(@Nullable BlockState state) {
        Predicate<BlockState> check = externalActive;
        if (check != null && state != null) {
            return check.test(state);
        }
        return embedded();
    }

    /** Where a card of our own starts: under the other tooltip's box while it is shown, else at the top. */
    public static int top() {
        return System.nanoTime() - boxAt < FRESH_NANOS ? Math.max(TOP, boxBottom + 4) : TOP;
    }
}
