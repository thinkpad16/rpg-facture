package com.example.mod_template.client.profession;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * The chart's background is 95% opaque, yet the game kept rendering the whole world behind it every frame.
 * While the chart is open the world is captured each rendered frame; once the opening animation is over the
 * last capture is copied into the frame instead of rendering the world — it looks the same and costs a single
 * framebuffer copy. Closing the chart (or resizing the window) goes back to the live world at once.
 */
public final class WorldBackdrop {

    @Nullable
    private static RenderTarget still;
    private static boolean valid;
    /** Off only for the dev benchmark's "live world" half. */
    static boolean enabled = true;

    private WorldBackdrop() {
    }

    private static boolean chartOpen() {
        return Minecraft.getInstance().screen instanceof ProfessionScreen;
    }

    /** End of a rendered world frame: keep a copy while the chart is on screen. */
    public static void capture() {
        if (!chartOpen()) {
            valid = false;
            return;
        }
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (still == null) {
            still = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        } else if (still.width != main.width || still.height != main.height) {
            still.resize(main.width, main.height, Minecraft.ON_OSX);
        }
        copy(main, still);
        main.bindWrite(true);
        valid = true;
    }

    /** Start of a world frame: true when the still was drawn and the world does not need rendering. */
    public static boolean drawFrozen() {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled || !valid || still == null || !(mc.screen instanceof ProfessionScreen screen) || !screen.coversWorld()) {
            return false;
        }
        RenderTarget main = mc.getMainRenderTarget();
        if (still.width != main.width || still.height != main.height) {
            valid = false;
            return false;
        }
        copy(still, main);
        main.bindWrite(true);
        return true;
    }

    private static void copy(RenderTarget from, RenderTarget to) {
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, from.width, from.height, 0, 0, to.width, to.height,
            GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }
}
