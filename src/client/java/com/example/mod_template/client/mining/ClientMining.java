package com.example.mod_template.client.mining;

import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.mining.Polishing;
import com.example.mod_template.mining.VeinGlow;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.registry.ModItems;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.phys.Vec3;

/** The miner on the client: vein outlines seen through stone, and ore grades in tooltips. */
public final class ClientMining {

    private record Glow(int color, long started, long until, int style) {
    }

    private static final Map<BlockPos, Glow> GLOWS = new HashMap<>();

    private ClientMining() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(VeinGlow.Show.TYPE, (payload, context) -> {
            Minecraft mc = Minecraft.getInstance();
            var level = mc.level;
            if (level == null) {
                return;
            }
            long now = level.getGameTime();
            long until = now + payload.ticks();
            for (int i = 0; i < payload.blocks().size(); i++) {
                GLOWS.put(payload.blocks().get(i), new Glow(payload.colors().get(i), now, until, payload.style()));
            }
            if (payload.style() == VeinGlow.STYLE_WISP && !payload.blocks().isEmpty() && mc.player != null) {
                mc.player.playSound(net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, 0.28f, 1.55f);
            }
        });
        WorldRenderEvents.LAST.register(ClientMining::render);
        ItemTooltipCallback.EVENT.register(ClientMining::tooltip);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(MinerWorldSession::tick);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> {
            GLOWS.clear();
            MinerWorldSession.clear();
        });
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, world, hand, pos, dir) -> {
            if (world.isClientSide && MinerWorldSession.isActive()) {
                if (hand == net.minecraft.world.InteractionHand.MAIN_HAND) {
                    MinerWorldSession.onAttackCallback(Minecraft.getInstance());
                }
                return net.minecraft.world.InteractionResult.SUCCESS;
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, world, hand, hit) ->
            (world.isClientSide && MinerWorldSession.isActive())
                ? net.minecraft.world.InteractionResult.CONSUME : net.minecraft.world.InteractionResult.PASS);
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, world, hand) ->
            (world.isClientSide && MinerWorldSession.isActive())
                ? net.minecraft.world.InteractionResultHolder.consume(player.getItemInHand(hand))
                : net.minecraft.world.InteractionResultHolder.pass(player.getItemInHand(hand)));
    }

    private static boolean ore(ItemStack stack) {
        for (RpgOreTier t : RpgOreTier.values()) {
            if (stack.is(ModItems.rawFor(t)) || stack.is(ModItems.ingotFor(t)) || stack.is(ModItems.coreFor(t))
                || stack.getItem() instanceof com.example.mod_template.jeweler.CutGemItem) {
                return true;
            }
        }
        return false;
    }

    private static void tooltip(ItemStack stack, Item.TooltipContext context, TooltipFlag flag, List<Component> lines) {
        if (!ore(stack) && !OreQuality.has(stack)) {
            return;
        }
        OreQuality q = OreQuality.read(stack);
        int at = Math.min(1, lines.size());
        int stars = q.level() + 1; // 1..4 matching ★..★★★★ Blacksmith material ceiling!
        String starStr = "★".repeat(Math.max(1, Math.min(4, stars))) + " ";
        lines.add(at, Component.translatable("tooltip.mod_template.ore.quality",
            Component.literal(starStr).append(Component.translatable(q.translationKey())).withStyle(q.color())).withStyle(ChatFormatting.GRAY));
        if (Polishing.polished(stack)) {
            lines.add(at + 1, Component.translatable("tooltip.mod_template.ore.polished").withStyle(ChatFormatting.AQUA));
        } else if (Polishing.gem(stack) && q != OreQuality.PURE) {
            lines.add(at + 1, Component.translatable("tooltip.mod_template.ore.polishable").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /**
     * Renders ore cues through stone: «Відлуння кайла» draws only a small, soft glowing ember wisp («вогник»),
     * while high-tier senses draw clear vein outlines with a gentle center glint.
     */
    private static void render(WorldRenderContext context) {
        var level = Minecraft.getInstance().level;
        if (GLOWS.isEmpty() || level == null) {
            return;
        }
        long now = level.getGameTime();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        float time = now + partial;
        Vec3 cam = context.camera().getPosition();
        org.joml.Vector3f left = context.camera().getLeftVector();
        org.joml.Vector3f up = context.camera().getUpVector();

        // Purge expired glows first and check which render passes are needed (Tesselator allows 1 builder at a time).
        boolean hasLines = false;
        boolean hasWisps = false;
        for (Iterator<Map.Entry<BlockPos, Glow>> it = GLOWS.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (e.getValue().until() - now <= 0) {
                it.remove();
            } else if (e.getValue().style() == VeinGlow.STYLE_WISP) {
                hasWisps = true;
            } else {
                hasLines = true;
            }
        }
        if (!hasLines && !hasWisps) {
            return;
        }

        org.joml.Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.identity();
        view.mul(context.positionMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        if (hasLines) {
            BufferBuilder lineBuf = Tesselator.getInstance().begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
            for (var e : GLOWS.entrySet()) {
                Glow glow = e.getValue();
                if (glow.style() == VeinGlow.STYLE_WISP) {
                    continue;
                }
                float fade = glowFade(glow, now, partial, time);
                float alpha = fade * (0.72f + 0.24f * (float) Math.sin(time * 0.28f));
                BlockPos p = e.getKey();
                box(lineBuf, (float) (p.getX() - cam.x), (float) (p.getY() - cam.y), (float) (p.getZ() - cam.z), glow.color(), alpha);
            }
            MeshData lineMesh = lineBuf.build();
            if (lineMesh != null) {
                RenderSystem.defaultBlendFunc();
                RenderSystem.lineWidth(2.2f);
                BufferUploader.drawWithShader(lineMesh);
                RenderSystem.lineWidth(1f);
            }
        }

        if (hasWisps) {
            BufferBuilder wispBuf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            for (var e : GLOWS.entrySet()) {
                Glow glow = e.getValue();
                if (glow.style() != VeinGlow.STYLE_WISP) {
                    continue;
                }
                BlockPos p = e.getKey();
                float fade = glowFade(glow, now, partial, time);
                float phase = (p.hashCode() & 63) * 0.25f;
                float pulse = 0.84f + 0.16f * (float) Math.sin(time * 0.24f + phase);
                float bob = 0.06f * (float) Math.sin(time * 0.14f + phase);
                float cx = (float) (p.getX() + 0.5 - cam.x);
                float cy = (float) (p.getY() + 0.5 + bob - cam.y);
                float cz = (float) (p.getZ() + 0.5 - cam.z);
                wisp(wispBuf, cx, cy, cz, left, up, glow.color(), fade * pulse, time + phase);
            }
            MeshData wispMesh = wispBuf.build();
            if (wispMesh != null) {
                RenderSystem.blendFunc(
                    com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                    com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
                RenderSystem.disableCull();
                BufferUploader.drawWithShader(wispMesh);
                RenderSystem.enableCull();
                RenderSystem.defaultBlendFunc();
            }
        }

        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static float glowFade(Glow glow, long now, float partial, float time) {
        float age = Math.max(0f, time - glow.started());
        float fadeIn = Math.min(1f, age / 6f);
        float fadeOut = Math.min(1f, (glow.until() - now - partial) / 18f);
        return Math.max(0f, Math.min(fadeIn, fadeOut));
    }

    /** Soft luminous ember wisp («невеличкий вогник»): outer halo + bright spark diamond + warm core + 2 tiny motes. */
    private static void wisp(BufferBuilder b, float cx, float cy, float cz,
                             org.joml.Vector3f left, org.joml.Vector3f up, int color, float alpha, float t) {
        float r = ((color >> 16) & 0xFF) / 255f;
        float g = ((color >> 8) & 0xFF) / 255f;
        float bl = (color & 0xFF) / 255f;
        // Soft radial colored aura (8-slice fan fading cleanly to 0 at edge)
        radialFan(b, cx, cy, cz, left, up, 0.25f, r, g, bl, 0.40f * alpha, 0.0f);
        // Bright inner flame glow
        radialFan(b, cx, cy, cz, left, up, 0.12f,
            Math.min(1f, r * 0.7f + 0.3f), Math.min(1f, g * 0.7f + 0.3f), Math.min(1f, bl * 0.7f + 0.3f),
            0.82f * alpha, 0.08f * alpha);
        // Hot crisp star core
        radialFan(b, cx, cy, cz, left, up, 0.055f, 1.0f, 0.98f, 0.90f, 0.96f * alpha, 0.25f * alpha);
        // Two delicate orbiting sparks
        for (int i = 0; i < 2; i++) {
            float ang = t * 0.16f + i * 3.14159f;
            float ox = (float) Math.cos(ang) * 0.13f;
            float oy = (float) Math.sin(ang * 1.3f) * 0.11f + 0.04f;
            float mx = cx + left.x * ox + up.x * oy;
            float my = cy + left.y * ox + up.y * oy;
            float mz = cz + left.z * ox + up.z * oy;
            radialFan(b, mx, my, mz, left, up, 0.032f,
                Math.min(1f, r * 0.5f + 0.5f), Math.min(1f, g * 0.5f + 0.5f), Math.min(1f, bl * 0.5f + 0.5f),
                0.70f * alpha, 0.0f);
        }
    }

    private static void radialFan(BufferBuilder b, float cx, float cy, float cz,
                                  org.joml.Vector3f left, org.joml.Vector3f up, float radius,
                                  float r, float g, float bl, float centerA, float edgeA) {
        final int segs = 8;
        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0 * i) / segs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
            float c0 = (float) Math.cos(a0) * radius, s0 = (float) Math.sin(a0) * radius;
            float c1 = (float) Math.cos(a1) * radius, s1 = (float) Math.sin(a1) * radius;
            b.addVertex(cx, cy, cz).setColor(r, g, bl, centerA);
            b.addVertex(cx + left.x * c0 + up.x * s0, cy + left.y * c0 + up.y * s0, cz + left.z * c0 + up.z * s0)
                .setColor(r, g, bl, edgeA);
            b.addVertex(cx + left.x * c1 + up.x * s1, cy + left.y * c1 + up.y * s1, cz + left.z * c1 + up.z * s1)
                .setColor(r, g, bl, edgeA);
        }
    }

    private static void box(BufferBuilder b, float x, float y, float z, int color, float alpha) {
        float r = ((color >> 16) & 0xFF) / 255f;
        float g = ((color >> 8) & 0xFF) / 255f;
        float bl = (color & 0xFF) / 255f;
        float i = 0.02f;
        float x0 = x + i, y0 = y + i, z0 = z + i, x1 = x + 1 - i, y1 = y + 1 - i, z1 = z + 1 - i;
        float[][] edges = {
            {x0, y0, z0, x1, y0, z0}, {x0, y1, z0, x1, y1, z0}, {x0, y0, z1, x1, y0, z1}, {x0, y1, z1, x1, y1, z1},
            {x0, y0, z0, x0, y1, z0}, {x1, y0, z0, x1, y1, z0}, {x0, y0, z1, x0, y1, z1}, {x1, y0, z1, x1, y1, z1},
            {x0, y0, z0, x0, y0, z1}, {x1, y0, z0, x1, y0, z1}, {x0, y1, z0, x0, y1, z1}, {x1, y1, z0, x1, y1, z1}};
        for (float[] e : edges) {
            b.addVertex(e[0], e[1], e[2]).setColor(r, g, bl, alpha);
            b.addVertex(e[3], e[4], e[5]).setColor(r, g, bl, alpha);
        }
    }
}
