package com.example.mod_template.client.alchemy;

import com.example.mod_template.alchemy.OilKind;
import com.example.mod_template.alchemy.WeaponOil;
import com.example.mod_template.alchemy.ether.Ether;
import com.example.mod_template.alchemy.ether.EtherContent;
import com.example.mod_template.alchemy.ether.EtherLamp;
import com.example.mod_template.alchemy.ether.EtherWisp;
import com.example.mod_template.alchemy.ether.SchoolPower;
import com.example.mod_template.client.render.EtherWispRenderer;
import com.example.mod_template.client.render.PxBoxes;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.phys.Vec3;

/** The ethers on the client: the lamp leans towards the nearest wisp and takes its colour, an oiled blade drips. */
public final class ClientEther {

    /** From so far the lamp feels a wisp. */
    private static final double FEELS = 90;
    private static final int DIM = 0x7F97A8;

    private static EtherWisp near;
    private static int ticks;

    private ClientEther() {
    }

    public static void register() {
        EntityRendererRegistry.register(EtherContent.WISP, EtherWispRenderer::new);
        ColorProviderRegistry.ITEM.register((stack, layer) -> {
            PotionContents pc = layer == 0 ? stack.get(DataComponents.POTION_CONTENTS) : null;
            return pc == null ? -1 : 0xFF000000 | pc.getColor();
        }, EtherContent.ELIXIR);
        ColorProviderRegistry.ITEM.register((stack, layer) -> layer == 0 ? 0xFF000000 | lamp(stack) : -1, EtherContent.LAMP);
        ClientTickEvents.END_CLIENT_TICK.register(ClientEther::tick);
    }

    /** The lamp's light: a dull one (with a breath of the ether it is set to), or that of the nearest wisp, beating the faster the nearer it is. */
    private static int lamp(ItemStack stack) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (near == null || near.isRemoved() || p == null) {
            Ether tuned = EtherLamp.tuned(stack);
            return tuned == null ? DIM : PxBoxes.mix(DIM, tuned.color(), 0.55f) & 0xFFFFFF;
        }
        float close = 1f - (float) Mth.clamp(near.distanceTo(p) / FEELS, 0, 1);
        float beat = 0.5f + 0.5f * Mth.sin((ticks + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false)) * (0.12f + 0.5f * close * close));
        return PxBoxes.mix(near.ether().color(), near.ether().core(), beat * (0.3f + 0.7f * close)) & 0xFFFFFF;
    }

    /** The lamp's light once more over the lamp, as bright by night as by day. */
    public static void glow(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int overlay, BakedModel model) {
        if (context == ItemDisplayContext.GUI || !(stack.getItem() instanceof EtherLamp)) {
            return;
        }
        int rgb = lamp(stack);
        VertexConsumer vc = buffers.getBuffer(Sheets.translucentCullBlockSheet());
        RandomSource random = RandomSource.create(42);
        for (int d = -1; d < 6; d++) {
            for (BakedQuad q : model.getQuads(null, d < 0 ? null : Direction.from3DDataValue(d), random)) {
                if (q.getTintIndex() == 0) {
                    vc.putBulkData(pose.last(), q, (rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, 1f, 0xF000F0, overlay);
                }
            }
        }
    }

    private static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.isPaused()) {
            near = null;
            return;
        }
        ticks++;
        boolean held = p.getMainHandItem().getItem() instanceof EtherLamp || p.getOffhandItem().getItem() instanceof EtherLamp;
        if (ticks % 5 == 0 || near != null && near.isRemoved()) {
            near = null;
            for (Entity e : held ? mc.level.entitiesForRendering() : java.util.List.<Entity>of()) {
                if (e instanceof EtherWisp w && !w.spring() && w.distanceTo(p) < (near == null ? FEELS : near.distanceTo(p))) {
                    near = w;
                }
            }
        }
        if (held && near != null && near.holder() != p.getId() && near.distanceTo(p) > 7) {
            // a bead of light leaves the lamp the way one has to go
            float s = ticks % 16 / 16f;
            if (s < 0.75f) {
                Vec3 from = EtherWispRenderer.lamp(p, 1f);
                Vec3 to = near.heart().subtract(from).normalize();
                Vec3 at = from.add(to.scale(0.4 + s * 4.2));
                mc.level.addParticle(SchoolPower.dust(near.ether().color(), 0.45f - 0.15f * s), at.x, at.y + 0.1 * Mth.sin(s * 9), at.z, 0, 0, 0);
            }
        }
        if (ticks % 9 == 0) {
            for (Player who : mc.level.players()) {
                if (who.distanceTo(p) < 24 && who.getRandom().nextInt(3) == 0) {
                    drip(mc, who);
                }
            }
        }
    }

    /** A drop of the oil falls off the weapon in hand. */
    private static void drip(Minecraft mc, Player who) {
        CompoundTag coat = WeaponOil.coat(who.getMainHandItem());
        if (coat == null || who.isInvisible()) {
            return;
        }
        Vec3 at;
        if (who == mc.player && mc.options.getCameraType().isFirstPerson()) {
            var cam = mc.gameRenderer.getMainCamera();
            at = cam.getPosition().add(new Vec3(cam.getLookVector()).scale(1.1)).add(new Vec3(cam.getLeftVector()).scale(-0.55)).add(0, -0.25, 0);
        } else {
            at = who.getRopeHoldPosition(1f).add(who.getViewVector(1f).scale(0.35));
        }
        mc.level.addParticle(SchoolPower.dust(OilKind.of(coat.getInt("kind")).color(), 0.6f), at.x, at.y, at.z, 0, -0.6, 0);
    }
}
