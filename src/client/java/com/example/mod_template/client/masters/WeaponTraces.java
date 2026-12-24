package com.example.mod_template.client.masters;

import com.example.mod_template.royal.WeaponTrace;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;

/**
 * The light a traced weapon sheds: a spark now and then while it is carried, an arc of them behind a swing. The game's own
 * small particles only, so it sits with the look of the pack; a higher mastery of the maker makes it richer, and the
 * player's particle setting thins it out as usual.
 */
final class WeaponTraces {

    private static final double SEEN = 32;

    private WeaponTraces() {
    }

    static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null || mc.isPaused() || mc.options.particles().get() == net.minecraft.client.ParticleStatus.MINIMAL) {
            return;
        }
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        for (AbstractClientPlayer p : level.players()) {
            WeaponTrace.Trace t = p.isInvisible() || p.isSpectator() || p.distanceToSqr(eye) > SEEN * SEEN ? null : WeaponTrace.of(p.getMainHandItem());
            if (t == null) {
                continue;
            }
            boolean own = p == mc.player && mc.options.getCameraType().isFirstPerson();
            RandomSource random = level.random;
            if (p.swinging && p.swingTime < 6) {
                int n = 2 + (t.power() + 1) / 2;
                for (int i = 0; i < n; i++) {
                    double part = (p.swingTime + i / (double) n) / 6;
                    spawn(level, t, swing(p, part, own), random, 0.02);
                }
            } else if (p.tickCount % Math.max(3, 9 - t.power()) == 0) {
                spawn(level, t, hand(p, 0.35 + random.nextDouble() * 0.5, own), random, 0.005);
            }
        }
    }

    /** Along the blade: the hand at 0, its tip about a block on. */
    private static Vec3 hand(AbstractClientPlayer p, double along, boolean own) {
        double yaw = Math.toRadians(own ? p.getYRot() : p.yBodyRot);
        double side = p.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        Vec3 ahead = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw)).scale(side);
        double up = (p.isCrouching() ? 0.55 : 0.75) + (own ? 0.35 : 0) + along * 0.45;
        return p.position().add(right.scale(own ? 0.55 : 0.4)).add(ahead.scale((own ? 0.7 : 0.35) + along * 0.6)).add(0, up, 0);
    }

    /** The arc of a swing, from the weapon's side across the front; {@code part} 0..1. */
    private static Vec3 swing(AbstractClientPlayer p, double part, boolean own) {
        double side = p.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        double turn = Math.toRadians(p.getYRot() + side * (60 - 120 * part));
        double pitch = Math.toRadians(p.getXRot());
        double far = own ? 1.7 : 1.4;
        return p.position().add(-Math.sin(turn) * Math.cos(pitch) * far, p.getEyeHeight() - 0.35 - Math.sin(pitch) * far + 0.35 - part * 0.6,
            Math.cos(turn) * Math.cos(pitch) * far);
    }

    private static void spawn(ClientLevel level, WeaponTrace.Trace t, Vec3 at, RandomSource random, double speed) {
        double j = 0.06;
        ParticleOptions kind = particle(t, random);
        boolean slow = kind == ParticleTypes.CHERRY_LEAVES;
        level.addParticle(kind, at.x + (random.nextDouble() - 0.5) * j, at.y + (random.nextDouble() - 0.5) * j, at.z + (random.nextDouble() - 0.5) * j,
            slow ? 0 : (random.nextDouble() - 0.5) * speed, slow ? 0 : random.nextDouble() * speed, slow ? 0 : (random.nextDouble() - 0.5) * speed);
    }

    private static ParticleOptions particle(WeaponTrace.Trace t, RandomSource random) {
        // coloured dust carries the kind's own colour, every third or so is the kind's sign; more of them with mastery
        boolean sign = random.nextInt(6) < 2 + t.power() / 2;
        ParticleOptions dust = new DustParticleOptions(Vec3.fromRGB24(t.kind().color()).toVector3f(), 0.55f + t.power() * 0.05f);
        return !sign ? dust : switch (t.kind()) {
            case EMBERS -> ParticleTypes.SMALL_FLAME;
            case GLITTER -> ParticleTypes.END_ROD;
            case VAPOUR -> ParticleTypes.WITCH;
            case PETALS -> ParticleTypes.CHERRY_LEAVES;
            case CRYSTAL -> ParticleTypes.GLOW;
            case GOLDEN -> ParticleTypes.WAX_ON;
            case SPICE -> new DustParticleOptions(Vec3.fromRGB24(random.nextBoolean() ? 0xC23A1E : 0xF2C14A).toVector3f(), 0.6f);
            case STARFALL -> random.nextBoolean() ? ParticleTypes.END_ROD : ParticleTypes.ELECTRIC_SPARK;
        };
    }
}
