package com.example.mod_template.client.weapon;

import com.example.mod_template.weapon.SummonedCreatures.Creature;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.AnimationState;

/** Moves the bodies of {@link CreatureShapes}: grows out of the ground, walks, breathes, strikes and casts. A part a creature lacks is skipped. */
final class CreatureModel extends HierarchicalModel<Creature> {
    enum Kind { BEAST, GOLEM, SPIRIT, SERPENT }

    private static final float GROUND = 24;
    private static final ModelPart NONE = new ModelPart(java.util.List.of(), java.util.Map.of());

    private final Kind kind;
    private final ModelPart root, body, head, jaw, tail, rightArm, leftArm, rightLeg, leftLeg, rightFrontLeg, leftFrontLeg, rightHindLeg, leftHindLeg, robe, rightWing, leftWing, neck, throat;

    CreatureModel(ModelPart layer, Kind kind) {
        this.kind = kind;
        root = layer.getChild("root");
        body = part("body");
        head = part("head");
        jaw = part("jaw");
        tail = part("tail");
        rightArm = part("right_arm");
        leftArm = part("left_arm");
        rightLeg = part("right_leg");
        leftLeg = part("left_leg");
        rightFrontLeg = part("right_front_leg");
        leftFrontLeg = part("left_front_leg");
        rightHindLeg = part("right_hind_leg");
        leftHindLeg = part("left_hind_leg");
        robe = part("robe");
        rightWing = part("right_wing");
        leftWing = part("left_wing");
        neck = part("neck");
        throat = part("throat");
    }

    private ModelPart part(String name) {
        return getAnyDescendantWithName(name).orElse(NONE);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Creature entity, float walk, float amount, float age, float headYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        amount = Math.min(amount, 1);
        head.yRot += Mth.clamp(headYaw, -60, 60) * Mth.DEG_TO_RAD;
        head.xRot += Mth.clamp(headPitch, -50, 50) * Mth.DEG_TO_RAD;
        // a blow: 0 at rest, slightly back, then all the way forward
        float strike = blow(entity.attackAnimationState, age, entity.getAttackAnimationSpeed(20));
        float release = blow(entity.spellReleaseAnimationState, age, entity.getSpellReleaseAnimationSpeed(20));
        float charge = entity.spellCastAnimationState.isStarted() && !entity.spellReleaseAnimationState.isStarted() ? Math.min(1, seconds(entity.spellCastAnimationState, age, 1) * 4) : 0;
        switch (kind) {
            case BEAST -> beast(walk, amount, age, strike);
            case GOLEM -> golem(walk, amount, age, strike);
            case SPIRIT -> spirit(amount, age, Math.max(strike, release), charge);
            case SERPENT -> serpent(age, Math.max(strike, release), charge);
        }
        float shown = 1;
        if (entity.isSpawning()) {
            float t = Mth.clamp(seconds(entity.spawnAnimationState, age, 1) / 0.8f, 0, 1) - 1;
            shown = 1 + 2.2f * t * t * t + 1.2f * t * t; // rises a little too high and settles
        } else if (entity.isDespawning()) {
            float t = Mth.clamp(seconds(entity.despawnAnimationState, age, 1) / 0.9f, 0, 1);
            shown = 1 - t * t;
        }
        shown = Math.max(shown, 0.001f);
        root.xScale = root.zScale = 0.4f + 0.6f * shown;
        root.yScale = shown;
        root.y += GROUND * (1 - shown);
    }

    private void beast(float walk, float amount, float age, float strike) {
        float a = Mth.cos(walk * 0.7f) * 1.1f * amount;
        float b = Mth.cos(walk * 0.7f + 2.6f) * 1.1f * amount;
        rightFrontLeg.xRot += a;
        leftFrontLeg.xRot += b;
        rightHindLeg.xRot += b;
        leftHindLeg.xRot += a;
        body.y += Mth.sin(walk * 1.4f) * amount * 0.7f + Mth.sin(age * 0.09f) * 0.15f;
        head.y += Mth.sin(walk * 1.4f + 0.6f) * amount * 0.7f + Mth.sin(age * 0.09f + 0.5f) * 0.2f;
        tail.yRot += Mth.sin(age * 0.13f) * 0.4f;
        tail.xRot += amount * 0.5f;
        jaw.xRot += 0.08f + Mth.sin(age * 0.09f) * 0.04f + Math.max(0, 0.9f * strike) + Math.max(0, -3 * strike);
        head.z -= 4 * strike;
        head.xRot -= 0.3f * strike;
        body.z -= 2 * strike;
        rightFrontLeg.xRot -= 0.9f * strike;
        leftFrontLeg.xRot -= 0.5f * strike;
    }

    private void golem(float walk, float amount, float age, float strike) {
        float step = Mth.cos(walk * 0.6f) * amount;
        rightLeg.xRot += step * 0.9f;
        leftLeg.xRot -= step * 0.9f;
        rightArm.xRot -= step * 0.7f;
        leftArm.xRot += step * 0.7f;
        body.zRot += step * 0.07f;
        body.y += Mth.sin(age * 0.07f) * 0.25f;
        rightArm.zRot += 0.06f + Mth.sin(age * 0.07f) * 0.04f;
        leftArm.zRot -= 0.06f + Mth.sin(age * 0.07f) * 0.04f;
        // both fists: back over the head, then down
        float lift = strike < 0 ? strike * 6 : -1.5f * strike;
        rightArm.xRot += lift;
        leftArm.xRot += lift;
        body.xRot += 0.35f * strike;
    }

    private void spirit(float amount, float age, float strike, float charge) {
        root.y += Mth.sin(age * 0.1f) * 1.2f - 2;
        body.xRot += amount * 0.25f;
        robe.xRot += amount * 0.3f + Mth.sin(age * 0.12f) * 0.05f;
        leftArm.zRot -= 0.12f + Mth.sin(age * 0.1f) * 0.06f;
        leftArm.xRot -= charge * 1.3f + Math.max(0, strike) * 0.6f;
        rightArm.xRot += Mth.sin(age * 0.1f) * 0.05f - charge * 0.9f - strike * 1.1f;
        head.xRot -= charge * 0.15f;
        float flap = Mth.sin(age * (0.18f + 0.2f * charge)) * (0.22f + 0.2f * charge);
        rightWing.yRot += flap;
        leftWing.yRot -= flap;
    }

    private void serpent(float age, float strike, float charge) {
        body.zRot += Mth.sin(age * 0.09f) * 0.08f;
        neck.zRot += Mth.sin(age * 0.09f - 0.8f) * 0.12f;
        neck.xRot += Mth.sin(age * 0.07f) * 0.06f - charge * 0.3f + strike * 0.45f;
        throat.zRot += Mth.sin(age * 0.09f - 1.6f) * 0.14f;
        throat.xRot -= charge * 0.25f - strike * 0.3f;
        head.xRot += charge * 0.35f - strike * 0.4f;
        jaw.xRot += 0.06f + charge * 0.3f + Math.max(0, strike) * 0.8f;
    }

    private static float blow(AnimationState state, float age, float speed) {
        if (!state.isStarted()) {
            return 0;
        }
        float t = seconds(state, age, speed);
        if (t >= 1) {
            return 0;
        }
        return t < 0.35f ? -0.35f * Mth.sin(t / 0.35f * Mth.HALF_PI) : t < 0.5f ? Mth.lerp((t - 0.35f) / 0.15f, -0.35f, 1) : 1 - Mth.square((t - 0.5f) / 0.5f);
    }

    private static float seconds(AnimationState state, float age, float speed) {
        state.updateTime(age, speed);
        return state.getAccumulatedTime() / 1000f;
    }
}
