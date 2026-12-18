package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.mining.crystal.CrystalZombieEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Minecraft-faithful humanoid zombie model with Blockbench-authored 3D protruding crystal growths
 * matching {@code docs/blockbench/crystal_zombie.bbmodel} (64×64 Box-UV).
 */
public final class CrystalZombieModel extends ZombieModel<CrystalZombieEntity> {

    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ModTemplate.id("crystal_zombie"), "main");

    public CrystalZombieModel(ModelPart root) {
        super(root);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0.0f);
        PartDefinition root = mesh.getRoot();

        // Protruding crystal crown on head (UV 48,34 & 50,48; slight Y yaw prevents any coplanar Z-fighting!)
        PartDefinition head = root.getChild("head");
        head.addOrReplaceChild("head_crystal_main",
            CubeListBuilder.create().texOffs(48, 34).addBox(-1.5f, -7.0f, -1.5f, 3.0f, 7.0f, 3.0f),
            PartPose.offsetAndRotation(2.2f, -6.9f, -0.5f, 0.22f, 0.14f, 0.38f));
        head.addOrReplaceChild("head_crystal_bud",
            CubeListBuilder.create().texOffs(50, 48).addBox(-1.0f, -5.0f, -1.0f, 2.0f, 5.0f, 2.0f),
            PartPose.offsetAndRotation(-2.4f, -6.6f, 1.2f, -0.26f, -0.14f, -0.35f));

        // Crystalline mineral spires erupting cleanly from the upper back
        PartDefinition body = root.getChild("body");
        body.addOrReplaceChild("back_crystal_l",
            CubeListBuilder.create().texOffs(48, 34).addBox(-1.5f, -7.0f, -1.5f, 3.0f, 7.0f, 3.0f),
            PartPose.offsetAndRotation(-1.8f, 3.5f, 2.15f, -0.50f, -0.12f, -0.32f));
        body.addOrReplaceChild("back_crystal_r",
            CubeListBuilder.create().texOffs(50, 48).addBox(-1.0f, -5.0f, -1.0f, 2.0f, 5.0f, 2.0f),
            PartPose.offsetAndRotation(1.8f, 5.5f, 2.25f, -0.56f, 0.12f, 0.36f));

        // Jagged crystal cluster jutting from right shoulder
        PartDefinition rightArm = root.getChild("right_arm");
        rightArm.addOrReplaceChild("shoulder_crystal",
            CubeListBuilder.create().texOffs(48, 34).addBox(-1.5f, -7.0f, -1.5f, 3.0f, 7.0f, 3.0f),
            PartPose.offsetAndRotation(-1.8f, -1.2f, 0.0f, 0.14f, 0.16f, -0.48f));

        return LayerDefinition.create(mesh, 64, 64);
    }
}
