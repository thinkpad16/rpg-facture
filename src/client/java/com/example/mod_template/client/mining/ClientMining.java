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

    private record Glow(int color, long until) {
    }

    private static final Map<BlockPos, Glow> GLOWS = new HashMap<>();

    private ClientMining() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(VeinGlow.Show.TYPE, (payload, context) -> {
            var level = Minecraft.getInstance().level;
            if (level == null) {
                return;
            }
            long until = level.getGameTime() + payload.ticks();
            for (int i = 0; i < payload.blocks().size(); i++) {
                GLOWS.put(payload.blocks().get(i), new Glow(payload.colors().get(i), until));
            }
        });
        WorldRenderEvents.LAST.register(ClientMining::render);
        ItemTooltipCallback.EVENT.register(ClientMining::tooltip);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(MinerWorldSession::tick);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> MinerWorldSession.clear());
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

    /** Coloured outlines, drawn without the depth test so they show through stone, fading out at the end. */
    private static void render(WorldRenderContext context) {
        var level = Minecraft.getInstance().level;
        if (GLOWS.isEmpty() || level == null) {
            return;
        }
        long now = level.getGameTime();
        Vec3 cam = context.camera().getPosition();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        int n = 0;
        for (Iterator<Map.Entry<BlockPos, Glow>> it = GLOWS.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            long left = e.getValue().until() - now;
            if (left <= 0) {
                it.remove();
                continue;
            }
            float alpha = Math.min(1f, left / 20f) * (0.75f + 0.25f * (float) Math.sin((now + context.tickCounter().getGameTimeDeltaPartialTick(false)) * 0.3));
            BlockPos p = e.getKey();
            box(b, (float) (p.getX() - cam.x), (float) (p.getY() - cam.y), (float) (p.getZ() - cam.z), e.getValue().color(), alpha);
            n++;
        }
        MeshData mesh = b.build();
        if (n == 0 || mesh == null) {
            if (mesh != null) {
                mesh.close();
            }
            return;
        }
        // the boxes are camera-relative: draw them with the camera's own rotation, whatever the model-view holds here
        org.joml.Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.identity();
        view.mul(context.positionMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.lineWidth(2.5f);
        BufferUploader.drawWithShader(mesh);
        RenderSystem.lineWidth(1f);
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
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
