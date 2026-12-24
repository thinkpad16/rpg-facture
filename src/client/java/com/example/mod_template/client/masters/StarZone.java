package com.example.mod_template.client.masters;

import com.example.mod_template.royal.RoyalContent;
import com.example.mod_template.starfall.StarfallZone;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** The falling star as a player sees it: the red edge of its zone, the light over it, and what the star compass says. */
final class StarZone {

    private static final double EDGE_SEEN = 40;
    private static final double LIGHT_SEEN = 260;
    private static final String[] ARROWS = {"⬆", "⬈", "➡", "⬊", "⬇", "⬋", "⬅", "⬉"};

    @Nullable
    private static StarfallZone zone;
    private static long at;

    private StarZone() {
    }

    static void set(@Nullable StarfallZone now) {
        zone = now;
        at = now == null || now.left() < 0 ? -1 : Util.getMillis() + now.left();
    }

    static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        ClientLevel level = mc.level;
        if (p == null || level == null || zone == null || mc.isPaused()) {
            return;
        }
        boolean here = level.dimension().location().equals(zone.dimension());
        double dx = zone.center().getX() + 0.5 - p.getX();
        double dz = zone.center().getZ() + 0.5 - p.getZ();
        double far = Math.sqrt(dx * dx + dz * dz);
        if (here && zone.stage() > 0) {
            edge(level, p, far, dx, dz);
            light(level, far);
        }
        if (p.tickCount % 5 == 0 && (p.getMainHandItem().is(RoyalContent.STAR_COMPASS) || p.getOffhandItem().is(RoyalContent.STAR_COMPASS))) {
            p.displayClientMessage(word(p, here, far, dx, dz), true);
        }
    }

    /** Red dust along the nearest stretch of the edge: enough to see where it is, only where one is close to it. */
    private static void edge(ClientLevel level, LocalPlayer p, double far, double dx, double dz) {
        if (Math.abs(far - zone.radius()) > EDGE_SEEN || far < 1) {
            return;
        }
        double facing = Math.atan2(-dz, -dx);
        double reach = EDGE_SEEN / zone.radius();
        DustParticleOptions red = new DustParticleOptions(Vec3.fromRGB24(zone.stage() == 2 ? 0xFF3A30 : 0xF0A040).toVector3f(), 1.4f);
        for (int i = 0; i < 10; i++) {
            double turn = facing + (level.random.nextDouble() * 2 - 1) * reach;
            double x = zone.center().getX() + 0.5 + Math.cos(turn) * zone.radius();
            double z = zone.center().getZ() + 0.5 + Math.sin(turn) * zone.radius();
            int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
            double y = Math.abs(ground - p.getY()) < 12 ? ground : p.getY() - 1;
            level.addParticle(red, true, x, y + level.random.nextDouble() * 4, z, 0, 0.02, 0);
        }
    }

    /** A column of light over the star; while it is still on its way, sparks fall there out of the sky. */
    private static void light(ClientLevel level, double far) {
        if (far > LIGHT_SEEN) {
            return;
        }
        double x = zone.center().getX() + 0.5;
        double z = zone.center().getZ() + 0.5;
        double floor = zone.stage() == 2 ? zone.center().getY() : level.getSeaLevel();
        boolean soon = zone.stage() == 1 && at - Util.getMillis() < 8000;
        for (int i = 0; i < (soon ? 12 : 5); i++) {
            double y = floor + 4 + level.random.nextDouble() * 90;
            double wide = soon ? 3 : 0.4;
            level.addParticle(ParticleTypes.END_ROD, true, x + (level.random.nextDouble() - 0.5) * wide, y, z + (level.random.nextDouble() - 0.5) * wide,
                0, soon ? -1.2 : 0.03, 0);
        }
    }

    private static Component word(LocalPlayer p, boolean here, double far, double dx, double dz) {
        long left = Math.max(0, at - Util.getMillis());
        if (zone.stage() == 0) {
            return (at < 0 ? Component.translatable("message.mod_template.star_compass.never")
                : Component.translatable("message.mod_template.star_compass.next", time(left))).withStyle(ChatFormatting.AQUA);
        }
        if (!here) {
            return Component.translatable("message.mod_template.star_compass.elsewhere").withStyle(ChatFormatting.AQUA);
        }
        double toStar = Math.toDegrees(Math.atan2(-dx, dz));
        String arrow = ARROWS[Math.floorMod(Math.round((float) (toStar - p.getYRot()) / 45f), 8)];
        return Component.translatable(zone.stage() == 1 ? "message.mod_template.star_compass.soon" : "message.mod_template.star_compass.way",
            arrow, Math.round(far), time(left)).withStyle(ChatFormatting.AQUA);
    }

    /** «3:07» — hours and minutes, or minutes and seconds under an hour. */
    private static Component time(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? Component.translatable("message.mod_template.star_compass.hours", s / 3600, s / 60 % 60)
            : Component.translatable("message.mod_template.star_compass.minutes", s / 60, s % 60);
    }
}
