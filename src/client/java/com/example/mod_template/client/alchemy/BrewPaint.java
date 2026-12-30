package com.example.mod_template.client.alchemy;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.brew.HandWord;
import com.example.mod_template.client.smith.ForgeUi;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** What floats over an alchemist's work: a parchment tag, a picture on it, a word on how the last thing went. */
public final class BrewPaint {

    private static final ResourceLocation TAG = ModTemplate.id("textures/gui/brew/tag.png");

    private BrewPaint() {
    }

    /** A scrap of parchment on a thread, {@code half} its width from the middle; the pose looks at the player. */
    public static void tag(PoseStack pose, MultiBufferSource buffers, float half) {
        VertexConsumer vc = buffers.getBuffer(RenderType.text(TAG));
        float left = -half;
        // the ends are kept as they are drawn, the middle is as wide as it has to be
        strip(pose, vc, left - 1, left + 7, 0, 0.25f);
        strip(pose, vc, left + 7, half - 7, 0.25f, 0.75f);
        strip(pose, vc, half - 7, half + 1, 0.75f, 1f);
    }

    private static void strip(PoseStack pose, VertexConsumer vc, float x0, float x1, float u0, float u1) {
        PoseStack.Pose p = pose.last();
        vc.addVertex(p, x0, -17, 0).setColor(-1).setUv(u0, 0).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(p, x0, 15, 0).setColor(-1).setUv(u0, 1).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(p, x1, 15, 0).setColor(-1).setUv(u1, 1).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(p, x1, -17, 0).setColor(-1).setUv(u1, 0).setLight(LightTexture.FULL_BRIGHT);
    }

    public static void icon(PoseStack pose, MultiBufferSource buffers, ResourceLocation texture, float x, float y, float size) {
        VertexConsumer vc = buffers.getBuffer(RenderType.text(texture));
        PoseStack.Pose p = pose.last();
        vc.addVertex(p, x, y, 0.1f).setColor(-1).setUv(0, 0).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(p, x, y + size, 0.1f).setColor(-1).setUv(0, 1).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(p, x + size, y + size, 0.1f).setColor(-1).setUv(1, 1).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(p, x + size, y, 0.1f).setColor(-1).setUv(1, 0).setLight(LightTexture.FULL_BRIGHT);
    }

    public static void word(@Nullable HandWord said, float age, PoseStack pose, MultiBufferSource buffers) {
        word(said, age, 0f, 26f, pose, buffers);
    }

    /**
     * A word on how the last thing went: it pops up, rises and fades; {@code age} in ticks. In the middle and {@code high}
     * over the work, or beginning {@code aside} from it.
     */
    public static void word(@Nullable HandWord said, float age, float aside, float high, PoseStack pose, MultiBufferSource buffers) {
        if (said == null || age < 0 || age > 30) {
            return;
        }
        int rgb = switch (said.tone) {
            case 0 -> ForgeUi.COL_RED;
            case 1 -> ForgeUi.COL_WARN;
            case 2 -> ForgeUi.COL_GREEN;
            case 3 -> ForgeUi.COL_GOLD;
            default -> ForgeUi.COL_CREAM;
        } & 0xFFFFFF;
        float fade = age < 20 ? 1f : 1f - (age - 20) / 10f;
        float big = age < 4 ? 2.0f - age * 0.12f : 1.5f;
        Component text = Component.translatable(said.key());
        Font font = Minecraft.getInstance().font;
        pose.pushPose();
        pose.translate(aside, -high - age * 0.25f, 0.5f);
        pose.scale(big, big, 1f);
        font.drawInBatch8xOutline(text.getVisualOrderText(), aside > 0f ? 0f : -font.width(text) / 2f, -4, Math.max(5, Math.round(fade * 255)) << 24 | rgb,
            Math.max(5, Math.round(fade * 230)) << 24 | 0x1A0E06, pose.last().pose(), buffers, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

}
