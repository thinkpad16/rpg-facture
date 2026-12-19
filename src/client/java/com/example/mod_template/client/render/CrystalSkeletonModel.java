package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.mining.crystal.CrystalSkeletonEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Spires-only overlay model: the body is rendered by the vanilla skeleton model with the vanilla texture, and
 * this model (same part hierarchy, empty base parts) adds the crystal spires. Pose is copied from the parent
 * model each frame so the spires follow head / body / arm animation (64x64 Box-UV).
 */
public final class CrystalSkeletonModel extends HumanoidModel<CrystalSkeletonEntity> {

    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ModTemplate.id("crystal_skeleton"), "main");

    public CrystalSkeletonModel(ModelPart root) {
        super(root);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0.0f);
        PartDefinition root = mesh.getRoot();

        // Empty base parts (vanilla skeleton renders the bones); poses are copied from the parent model at render time.
        root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("right_arm", CubeListBuilder.create(), PartPose.offset(-5.0f, 2.0f, 0.0f));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create(), PartPose.offset(5.0f, 2.0f, 0.0f));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create(), PartPose.offset(-2.0f, 12.0f, 0.0f));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create(), PartPose.offset(2.0f, 12.0f, 0.0f));

        // 3D crystal spires erupting cleanly from skull, ribcage spine & shoulder (slight Y yaw -> zero Z-fighting!)
        PartDefinition head = root.getChild("head");
        head.addOrReplaceChild("head_crystal_main",
            CubeListBuilder.create().texOffs(48, 34).addBox(-1.5f, -7.0f, -1.5f, 3.0f, 7.0f, 3.0f),
            PartPose.offsetAndRotation(2.0f, -6.9f, -0.5f, 0.20f, 0.14f, 0.36f));
        head.addOrReplaceChild("head_crystal_bud",
            CubeListBuilder.create().texOffs(50, 48).addBox(-1.0f, -5.0f, -1.0f, 2.0f, 5.0f, 2.0f),
            PartPose.offsetAndRotation(-2.2f, -6.5f, 1.2f, -0.24f, -0.14f, -0.34f));

        PartDefinition body = root.getChild("body");
        body.addOrReplaceChild("back_crystal_l",
            CubeListBuilder.create().texOffs(48, 34).addBox(-1.5f, -7.0f, -1.5f, 3.0f, 7.0f, 3.0f),
            PartPose.offsetAndRotation(-1.6f, 3.5f, 2.15f, -0.48f, -0.12f, -0.30f));
        body.addOrReplaceChild("back_crystal_r",
            CubeListBuilder.create().texOffs(50, 48).addBox(-1.0f, -5.0f, -1.0f, 2.0f, 5.0f, 2.0f),
            PartPose.offsetAndRotation(1.6f, 5.5f, 2.25f, -0.54f, 0.12f, 0.35f));

        PartDefinition rightArm = root.getChild("right_arm");
        rightArm.addOrReplaceChild("shoulder_crystal",
            CubeListBuilder.create().texOffs(50, 48).addBox(-1.0f, -5.0f, -1.0f, 2.0f, 5.0f, 2.0f),
            PartPose.offsetAndRotation(-0.8f, -1.3f, 0.0f, 0.12f, 0.16f, -0.45f));

        return LayerDefinition.create(mesh, 64, 64);
    }
}
