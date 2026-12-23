package com.example.mod_template.client.render;

import com.example.mod_template.farmer.CropCatalog;
import com.example.mod_template.farmer.GraftCrops;
import com.example.mod_template.farmer.SeedBreeding;
import com.example.mod_template.farmer.SeedGenome;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Draw ripe fruit at fixed branch positions, using the pack's own item models. */
public final class GraftRenderer {
    private static final int LIMIT = 32;
    private static final List<Branch> nearby = new ArrayList<>();
    private static WeakReference<ClientLevel> world = new WeakReference<>(null);
    private static long refreshed = Long.MIN_VALUE;
    private record Plant(BlockPos pos, double distance, String data) {}
    private record Branch(BlockPos pos, AABB bounds, List<ItemStack> fruit) {}

    private GraftRenderer() {}

    // Only visit synced planted positions. Never request an unavailable chunk or scan its blocks.
    private static void collect(ClientLevel level, Vec3 eye) {
        nearby.clear();
        var closest = new PriorityQueue<Plant>(Comparator.comparingDouble(Plant::distance).reversed());
        BlockPos center = BlockPos.containing(eye);
        int sx = center.getX() >> 4, sz = center.getZ() >> 4;
        for (int x = sx - 1; x <= sx + 1; x++) {
            for (int z = sz - 1; z <= sz + 1; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (var entry : SeedBreeding.entries(chunk).entrySet()) {
                    if (entry.getValue().indexOf(',') == -1) continue;
                    int packed = entry.getKey();
                    BlockPos pos = new BlockPos((x << 4) + (packed >> 4 & 15), packed >> 8, (z << 4) + (packed & 15));
                    double d = pos.distToCenterSqr(eye);
                    if (d > 144 || (closest.size() == LIMIT && closest.peek().distance <= d)) continue;
                    if (!CropCatalog.isRipe(chunk.getBlockState(pos))) continue;
                    if (closest.size() == LIMIT) closest.poll();
                    closest.offer(new Plant(pos, d, entry.getValue()));
                }
            }
        }
        for (Plant plant : closest) {
            SeedGenome.decode(plant.data).ifPresent(line -> nearby.add(new Branch(plant.pos, new AABB(plant.pos),
                line.crops().stream().map(GraftCrops::fruit).filter(s -> !s.isEmpty()).toList())));
        }
    }

    public static void render(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        var pose = context.matrixStack();
        var buffers = context.consumers();
        if (level == null || pose == null || buffers == null) return;
        Vec3 eye = context.camera().getPosition();
        long tick = level.getGameTime();
        if (world.get() != level || tick < refreshed || tick - refreshed >= 6) {
            world = new WeakReference<>(level);
            refreshed = tick;
            collect(level, eye);
        }
        for (Branch b : nearby) {
            if (context.frustum() != null && !context.frustum().isVisible(b.bounds)) continue;
            if (!level.hasChunkAt(b.pos) || !CropCatalog.isRipe(level.getBlockState(b.pos))) continue;
            int light = LevelRenderer.getLightColor(level, b.pos);
            for (int i = 0; i < b.fruit.size(); i++) {
                double angle = 2 * Math.PI * i / b.fruit.size() + 0.65;
                pose.pushPose();
                pose.translate(b.pos.getX() + 0.5 + Math.cos(angle) * 0.32 - eye.x,
                    b.pos.getY() + 0.63 + (i % 2) * 0.16 - eye.y,
                    b.pos.getZ() + 0.5 + Math.sin(angle) * 0.32 - eye.z);
                pose.mulPose(context.camera().rotation());
                pose.scale(0.26f, 0.26f, 0.26f);
                mc.getItemRenderer().renderStatic(b.fruit.get(i), ItemDisplayContext.FIXED, light,
                    OverlayTexture.NO_OVERLAY, pose, buffers, level, 0);
                pose.popPose();
            }
        }
    }
}
