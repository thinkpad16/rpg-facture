package com.example.mod_template.client.weapon;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** The bodies of the summoned creatures. Written by tools/weapons/creatures.py together with their textures. */
@SuppressWarnings("unused")
final class CreatureShapes {
    private CreatureShapes() {
    }

    static LayerDefinition spirit_lion() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(), PartPose.offset(0, 0, 0));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-4, -4, -9, 8, 9, 18)
            .texOffs(52, 0).addBox(-4.5f, -4.5f, -9.5f, 9, 10, 7)
            .texOffs(56, 27).addBox(-1, -5.4f, -2, 2, 2, 11), PartPose.offset(0, 12, 2));
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(28, 27).addBox(-3.5f, -4, -7, 7, 7, 7)
            .texOffs(0, 53).addBox(-2, -0.5f, -10, 4, 2, 4)
            .texOffs(30, 53).addBox(-3.5f, -6, -4, 2, 2, 1)
            .texOffs(36, 53).addBox(1.5f, -6, -4, 2, 2, 1)
            .texOffs(84, 0).addBox(-6, -6.6f, -2.4f, 12, 13, 4)
            .texOffs(0, 27).addBox(-5, -5.6f, 1, 10, 11, 4)
            .texOffs(82, 27).addBox(-7, -4.4f, -1.4f, 14, 9, 3), PartPose.offset(0, 9, -7));
        PartDefinition jaw = head.addOrReplaceChild("jaw", CubeListBuilder.create()
            .texOffs(16, 53).addBox(-1.5f, 0, -4.4f, 3, 1, 4), PartPose.offset(0, 1.5f, -5));
        PartDefinition right_front_leg = root.addOrReplaceChild("right_front_leg", CubeListBuilder.create()
            .texOffs(116, 27).addBox(-1.5f, 0, -1.5f, 3, 8, 3)
            .texOffs(40, 42).addBox(-2, 8, -2.6f, 4, 2, 5), PartPose.offset(-2.8f, 14, -5));
        PartDefinition left_front_leg = root.addOrReplaceChild("left_front_leg", CubeListBuilder.create()
            .texOffs(0, 42).addBox(-1.5f, 0, -1.5f, 3, 8, 3)
            .texOffs(58, 42).addBox(-2, 8, -2.6f, 4, 2, 5), PartPose.offset(2.8f, 14, -5));
        PartDefinition right_hind_leg = root.addOrReplaceChild("right_hind_leg", CubeListBuilder.create()
            .texOffs(12, 42).addBox(-1.5f, 0, -1.5f, 3, 8, 3)
            .texOffs(76, 42).addBox(-2, 8, -2.6f, 4, 2, 5), PartPose.offset(-2.8f, 14, 9));
        PartDefinition left_hind_leg = root.addOrReplaceChild("left_hind_leg", CubeListBuilder.create()
            .texOffs(24, 42).addBox(-1.5f, 0, -1.5f, 3, 8, 3)
            .texOffs(94, 42).addBox(-2, 8, -2.6f, 4, 2, 5), PartPose.offset(2.8f, 14, 9));
        PartDefinition tail = root.addOrReplaceChild("tail", CubeListBuilder.create()
            .texOffs(36, 42).addBox(-0.5f, 0, -0.5f, 1, 9, 1)
            .texOffs(112, 42).addBox(-1.5f, 8, -1.5f, 3, 4, 3), PartPose.offsetAndRotation(0, 9, 10, 0.6632f, 0.0000f, 0.0000f));
        return LayerDefinition.create(mesh, 128, 128);
    }

    static LayerDefinition ember_golem() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(), PartPose.offset(0, 0, 0));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-6, -11, -3.5f, 12, 8, 7)
            .texOffs(16, 15).addBox(-4.5f, -3, -3, 9, 5, 6)
            .texOffs(98, 27).addBox(-2, -9, -4.2f, 4, 4, 1)
            .texOffs(46, 15).addBox(-8, -13, -3, 5, 4, 6)
            .texOffs(68, 15).addBox(3, -13, -3, 5, 4, 6)
            .texOffs(38, 27).addBox(-6, -16, 1, 2, 5, 2)
            .texOffs(46, 27).addBox(4, -15, 1.4f, 2, 5, 2)
            .texOffs(54, 27).addBox(-1, -14, 3, 2, 5, 2), PartPose.offset(0, 12, 0));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(86, 0).addBox(-3, -6, -4, 6, 6, 6)
            .texOffs(62, 27).addBox(-3.5f, -7, -4.5f, 7, 2, 4)
            .texOffs(84, 27).addBox(-2, -9.4f, -2.4f, 4, 3, 3), PartPose.offset(0, -11, -1));
        PartDefinition right_arm = body.addOrReplaceChild("right_arm", CubeListBuilder.create()
            .texOffs(110, 0).addBox(-2, -1, -2, 4, 8, 4)
            .texOffs(38, 0).addBox(-3, 7, -3, 6, 7, 6)
            .texOffs(108, 27).addBox(-2, 13.2f, -2, 4, 1, 4), PartPose.offset(-7.4f, -10, 0));
        PartDefinition left_arm = body.addOrReplaceChild("left_arm", CubeListBuilder.create()
            .texOffs(0, 15).addBox(-2, -1, -2, 4, 8, 4)
            .texOffs(62, 0).addBox(-3, 7, -3, 6, 7, 6)
            .texOffs(0, 37).addBox(-2, 13.2f, -2, 4, 1, 4), PartPose.offset(7.4f, -10, 0));
        PartDefinition right_leg = root.addOrReplaceChild("right_leg", CubeListBuilder.create()
            .texOffs(90, 15).addBox(-2, 0, -2, 4, 6, 4)
            .texOffs(106, 15).addBox(-2.5f, 6, -3, 5, 4, 6), PartPose.offset(-3, 14, 0));
        PartDefinition left_leg = root.addOrReplaceChild("left_leg", CubeListBuilder.create()
            .texOffs(0, 27).addBox(-2, 0, -2, 4, 6, 4)
            .texOffs(16, 27).addBox(-2.5f, 6, -3, 5, 4, 6), PartPose.offset(3, 14, 0));
        return LayerDefinition.create(mesh, 128, 128);
    }

    static LayerDefinition root_guardian() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(), PartPose.offset(0, 0, 0));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-5, -14, -3.5f, 10, 15, 7)
            .texOffs(0, 22).addBox(-6, -15, -4.4f, 12, 4, 9)
            .texOffs(16, 44).addBox(-5.6f, -11, -4, 3, 5, 1)
            .texOffs(100, 35).addBox(3, -11, 3.2f, 3, 6, 1), PartPose.offset(0, 13, 0));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(34, 0).addBox(-3.5f, -7, -4, 7, 7, 7)
            .texOffs(82, 22).addBox(-4, -8, -4.4f, 8, 3, 8)
            .texOffs(24, 44).addBox(-1, -3.4f, -5.4f, 2, 2, 2), PartPose.offset(0, -14, -2));
        PartDefinition antler_0 = head.addOrReplaceChild("antler_0", CubeListBuilder.create()
            .texOffs(114, 22).addBox(-0.5f, -8, -0.5f, 1, 8, 1)
            .texOffs(56, 44).addBox(-3, -6, -0.5f, 3, 1, 1)
            .texOffs(108, 35).addBox(-2.5f, -10, -1.5f, 5, 4, 3), PartPose.offsetAndRotation(-3, -7, 0, 0.0000f, 0.0000f, -0.4887f));
        PartDefinition antler_1 = head.addOrReplaceChild("antler_1", CubeListBuilder.create()
            .texOffs(118, 22).addBox(-0.5f, -8, -0.5f, 1, 8, 1)
            .texOffs(64, 44).addBox(0.5f, -6, -0.5f, 3, 1, 1)
            .texOffs(0, 44).addBox(-2.5f, -10, -1.5f, 5, 4, 3), PartPose.offsetAndRotation(3, -7, 0, 0.0000f, 0.0000f, 0.4887f));
        PartDefinition right_arm = body.addOrReplaceChild("right_arm", CubeListBuilder.create()
            .texOffs(62, 0).addBox(-1.5f, -1, -1.5f, 3, 11, 3)
            .texOffs(42, 22).addBox(-2.5f, 9, -2.5f, 5, 7, 5)
            .texOffs(0, 35).addBox(-2.9f, 8.4f, -2.9f, 6, 3, 6)
            .texOffs(32, 44).addBox(-2, 16, -2, 1, 2, 1)
            .texOffs(36, 44).addBox(1, 16, -2, 1, 2, 1)
            .texOffs(40, 44).addBox(-0.5f, 16, 1, 1, 2, 1), PartPose.offset(-6.6f, -12, 0));
        PartDefinition left_arm = body.addOrReplaceChild("left_arm", CubeListBuilder.create()
            .texOffs(74, 0).addBox(-1.5f, -1, -1.5f, 3, 11, 3)
            .texOffs(62, 22).addBox(-2.5f, 9, -2.5f, 5, 7, 5)
            .texOffs(24, 35).addBox(-2.9f, 8.4f, -2.9f, 6, 3, 6)
            .texOffs(44, 44).addBox(-2, 16, -2, 1, 2, 1)
            .texOffs(48, 44).addBox(1, 16, -2, 1, 2, 1)
            .texOffs(52, 44).addBox(-0.5f, 16, 1, 1, 2, 1), PartPose.offset(6.6f, -12, 0));
        PartDefinition right_leg = root.addOrReplaceChild("right_leg", CubeListBuilder.create()
            .texOffs(86, 0).addBox(-2, 0, -2, 4, 10, 4)
            .texOffs(48, 35).addBox(-3, 8, -4, 6, 2, 7), PartPose.offset(-3, 14, 0));
        PartDefinition left_leg = root.addOrReplaceChild("left_leg", CubeListBuilder.create()
            .texOffs(102, 0).addBox(-2, 0, -2, 4, 10, 4)
            .texOffs(74, 35).addBox(-3, 8, -4, 6, 2, 7), PartPose.offset(3, 14, 0));
        return LayerDefinition.create(mesh, 128, 128);
    }

    static LayerDefinition soul_shade() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(), PartPose.offset(0, 0, 0));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
            .texOffs(88, 0).addBox(-4, -6, -2.5f, 8, 9, 5)
            .texOffs(48, 21).addBox(-5, -7, -3, 10, 3, 6)
            .texOffs(42, 34).addBox(-1.5f, -5.4f, -3, 3, 3, 1), PartPose.offset(0, 10, 0));
        PartDefinition robe = body.addOrReplaceChild("robe", CubeListBuilder.create()
            .texOffs(4, 0).addBox(-4.5f, 0, -3, 9, 11, 6)
            .texOffs(34, 0).addBox(-3.5f, 1, -2, 7, 12, 4), PartPose.offset(0, 2, 0));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(0, 21).addBox(-3, -7, -3.4f, 6, 7, 6)
            .texOffs(56, 0).addBox(-4, -8, -4, 8, 8, 8, new CubeDeformation(0.1f))
            .texOffs(0, 34).addBox(-3.5f, -9.8f, -1, 1, 4, 2)
            .texOffs(6, 34).addBox(-0.5f, -11, -1, 1, 4, 2)
            .texOffs(12, 34).addBox(2.5f, -9.8f, -1, 1, 4, 2), PartPose.offset(0, -7, 0));
        PartDefinition right_arm = body.addOrReplaceChild("right_arm", CubeListBuilder.create()
            .texOffs(24, 21).addBox(-1.5f, -1, -1.5f, 3, 8, 3)
            .texOffs(80, 21).addBox(-2, 4, -2, 4, 5, 4)
            .texOffs(18, 34).addBox(-1, 8, -1, 2, 3, 2), PartPose.offsetAndRotation(-5, -5, 0, -0.6109f, 0.0000f, 0.0000f));
        PartDefinition left_arm = body.addOrReplaceChild("left_arm", CubeListBuilder.create()
            .texOffs(36, 21).addBox(-1.5f, -1, -1.5f, 3, 8, 3)
            .texOffs(96, 21).addBox(-2, 4, -2, 4, 5, 4)
            .texOffs(26, 34).addBox(-1, 8, -1, 2, 3, 2), PartPose.offsetAndRotation(5, -5, 0, -0.6109f, 0.0000f, 0.0000f));
        PartDefinition staff = right_arm.addOrReplaceChild("staff", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-0.5f, -9, -0.5f, 1, 20, 1)
            .texOffs(112, 21).addBox(-2, -13, -2, 4, 4, 4)
            .texOffs(34, 34).addBox(-1, -16, -1, 2, 3, 2), PartPose.offsetAndRotation(0, 10, 0, 0.6109f, 0.0000f, 0.0000f));
        return LayerDefinition.create(mesh, 128, 128);
    }

    static LayerDefinition valkyrie_spirit() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(), PartPose.offset(0, 0, 0));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
            .texOffs(72, 0).addBox(-3.5f, -4, -2, 7, 8, 4)
            .texOffs(48, 25).addBox(-4, 3, -2.5f, 8, 2, 5), PartPose.offset(0, 8, 0));
        PartDefinition robe = body.addOrReplaceChild("robe", CubeListBuilder.create()
            .texOffs(4, 0).addBox(-4, 0, -2.5f, 8, 11, 5)
            .texOffs(30, 0).addBox(-3, 0, -1.5f, 6, 13, 3), PartPose.offset(0, 5, 0));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(48, 0).addBox(-3, -7, -3, 6, 7, 6)
            .texOffs(94, 0).addBox(-3.4f, -7.4f, -3.4f, 7, 4, 7)
            .texOffs(0, 25).addBox(-3, -4, 1.4f, 6, 9, 2)
            .texOffs(16, 25).addBox(-4.2f, -10, -1, 1, 5, 3)
            .texOffs(24, 25).addBox(3.2f, -10, -1, 1, 5, 3), PartPose.offset(0, -4, 0));
        PartDefinition right_arm = body.addOrReplaceChild("right_arm", CubeListBuilder.create()
            .texOffs(74, 25).addBox(-1.5f, -1, -1.5f, 3, 4, 3)
            .texOffs(32, 25).addBox(-1, 3, -1, 2, 6, 2)
            .texOffs(98, 25).addBox(-1.5f, 5, -1.5f, 3, 3, 3), PartPose.offset(-4.6f, -3, 0));
        PartDefinition left_arm = body.addOrReplaceChild("left_arm", CubeListBuilder.create()
            .texOffs(86, 25).addBox(-1.5f, -1, -1.5f, 3, 4, 3)
            .texOffs(40, 25).addBox(-1, 3, -1, 2, 6, 2)
            .texOffs(110, 25).addBox(-1.5f, 5, -1.5f, 3, 3, 3), PartPose.offset(4.6f, -3, 0));
        PartDefinition staff = right_arm.addOrReplaceChild("staff", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-0.5f, -9, -0.5f, 1, 24, 1)
            .texOffs(0, 36).addBox(-1.5f, -14, -0.5f, 3, 5, 1)
            .texOffs(102, 42).addBox(-0.5f, -16, -0.5f, 1, 2, 1), PartPose.offsetAndRotation(0, 8, 0, 1.3963f, 0.0000f, 0.0000f));
        PartDefinition right_wing = body.addOrReplaceChild("right_wing", CubeListBuilder.create()
            .texOffs(8, 36).addBox(-12, -8, 0, 12, 4, 1)
            .texOffs(34, 36).addBox(-16, -4, 0.3f, 16, 4, 1)
            .texOffs(68, 36).addBox(-13, 0, 0.6f, 13, 4, 1)
            .texOffs(62, 42).addBox(-9, 4, 0.9f, 9, 3, 1), PartPose.offsetAndRotation(-1.6f, -2, 2, 0.0000f, 0.3840f, 0.0000f));
        PartDefinition left_wing = body.addOrReplaceChild("left_wing", CubeListBuilder.create()
            .texOffs(96, 36).addBox(0, -8, 0, 12, 4, 1)
            .texOffs(0, 42).addBox(0, -4, 0.3f, 16, 4, 1)
            .texOffs(34, 42).addBox(0, 0, 0.6f, 13, 4, 1)
            .texOffs(82, 42).addBox(0, 4, 0.9f, 9, 3, 1), PartPose.offsetAndRotation(1.6f, -2, 2, 0.0000f, -0.3840f, 0.0000f));
        return LayerDefinition.create(mesh, 128, 128);
    }

    static LayerDefinition tide_serpent() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create()
            .texOffs(64, 0).addBox(-7, -2, -7, 14, 2, 14), PartPose.offset(0, 24, 0));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-4.5f, -13, -4, 9, 13, 8)
            .texOffs(62, 21).addBox(-0.5f, -12, 4, 1, 10, 3), PartPose.offsetAndRotation(0, 0, 1, -0.2443f, 0.0000f, 0.0000f));
        PartDefinition neck = body.addOrReplaceChild("neck", CubeListBuilder.create()
            .texOffs(34, 0).addBox(-4, -12, -3.5f, 8, 13, 7)
            .texOffs(70, 21).addBox(-0.5f, -11, 3.5f, 1, 10, 3), PartPose.offsetAndRotation(0, -12, 0, 0.3840f, 0.0000f, 0.0000f));
        PartDefinition throat = neck.addOrReplaceChild("throat", CubeListBuilder.create()
            .texOffs(0, 21).addBox(-3, -9, -3, 6, 10, 6)
            .texOffs(94, 21).addBox(-0.5f, -8, 3, 1, 8, 3), PartPose.offsetAndRotation(0, -11, 0, 0.2094f, 0.0000f, 0.0000f));
        PartDefinition head = throat.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(24, 21).addBox(-4, -6, -8, 8, 5, 11)
            .texOffs(32, 37).addBox(-3, -7, -2, 6, 1, 6)
            .texOffs(78, 21).addBox(-0.5f, -11, -2, 1, 5, 7)
            .texOffs(84, 37).addBox(-5, -7, -4.6f, 1, 3, 3)
            .texOffs(56, 37).addBox(-10, -6, 0, 6, 6, 1)
            .texOffs(92, 37).addBox(4, -7, -4.6f, 1, 3, 3)
            .texOffs(70, 37).addBox(4, -6, 0, 6, 6, 1), PartPose.offsetAndRotation(0, -8, 0, -0.2443f, 0.0000f, 0.0000f));
        PartDefinition jaw = head.addOrReplaceChild("jaw", CubeListBuilder.create()
            .texOffs(0, 37).addBox(-3.5f, 0, -8, 7, 2, 9), PartPose.offsetAndRotation(0, -1.4f, 1, 0.2793f, 0.0000f, 0.0000f));
        return LayerDefinition.create(mesh, 128, 128);
    }
}
