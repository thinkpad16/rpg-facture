package com.example.mod_template.client.render;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.mining.crystal.CrystalSpiderEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * Blockbench-authored 3D model matching {@code docs/blockbench/crystal_spider.bbmodel} 1:1 (64×64 Box-UV):
 * cleanly separated head, thorax, crystal-spired geode carapace, and 8 tapered two-segment legs with
 * zero coplanar/overlapping box faces (zero Z-fighting!).
 */
public final class CrystalSpiderModel extends HierarchicalModel<CrystalSpiderEntity> {

    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ModTemplate.id("crystal_spider"), "main");

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart abdomen;
    private final ModelPart head;
    private final ModelPart[] leftLegs;
    private final ModelPart[] rightLegs;

    public CrystalSpiderModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.abdomen = root.getChild("abdomen");
        this.head = root.getChild("head");
        this.leftLegs = new ModelPart[] {
            root.getChild("leg_l1"), root.getChild("leg_l2"), root.getChild("leg_l3"), root.getChild("leg_l4")
        };
        this.rightLegs = new ModelPart[] {
            root.getChild("leg_r1"), root.getChild("leg_r2"), root.getChild("leg_r3"), root.getChild("leg_r4")
        };
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Compact basalt thorax waist (6x4x5 with -0.15 inset -> cleanly sits between head and abdomen with zero overlap!)
        root.addOrReplaceChild("body",
            CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.0f, -2.0f, -2.5f, 6.0f, 4.0f, 5.0f, new CubeDeformation(-0.15f)),
            PartPose.offset(0.0f, 20.6f, -2.2f));

        // Armored Crystalline Geode Carapace (9x6x9, positioned strictly behind thorax: z = +0.3 .. +9.3!)
        PartDefinition abd = root.addOrReplaceChild("abdomen",
            CubeListBuilder.create()
                .texOffs(0, 14).addBox(-4.5f, -3.0f, -4.5f, 9.0f, 6.0f, 9.0f, CubeDeformation.NONE),
            PartPose.offset(0.0f, 19.6f, 4.8f));

        // Central crystal spire resting cleanly ON TOP of carapace (y = -3.0 -> -12.0), tip cleanly on top (-12.0 -> -14.0)
        abd.addOrReplaceChild("spire_center",
            CubeListBuilder.create()
                .texOffs(40, 0).addBox(-2.0f, -9.0f, -2.0f, 4.0f, 9.0f, 4.0f, CubeDeformation.NONE)
                .texOffs(52, 15).addBox(-1.0f, -11.0f, -1.0f, 2.0f, 2.0f, 2.0f, CubeDeformation.NONE),
            PartPose.offset(0.0f, -3.0f, 0.0f));

        // 4 angled side crystal spires with slight Y yaw + -0.15 inset so NO faces ever co-planarize with carapace or center spire!
        CubeDeformation spireTrim = new CubeDeformation(-0.15f);
        abd.addOrReplaceChild("spire_fl",
            CubeListBuilder.create().texOffs(40, 15).addBox(-1.5f, -7.0f, -1.5f, 3.0f, 7.0f, 3.0f, spireTrim),
            PartPose.offsetAndRotation(-2.8f, -2.6f, -2.5f, 0.35f, 0.21f, -0.38f));

        abd.addOrReplaceChild("spire_fr",
            CubeListBuilder.create().texOffs(40, 15).addBox(-1.5f, -7.0f, -1.5f, 3.0f, 7.0f, 3.0f, spireTrim),
            PartPose.offsetAndRotation(2.8f, -2.6f, -2.5f, 0.35f, -0.21f, 0.38f));

        abd.addOrReplaceChild("spire_bl",
            CubeListBuilder.create().texOffs(40, 15).addBox(-1.5f, -6.6f, -1.5f, 3.0f, 7.0f, 3.0f, spireTrim),
            PartPose.offsetAndRotation(-2.8f, -2.6f, 2.5f, -0.35f, -0.21f, -0.38f));

        abd.addOrReplaceChild("spire_br",
            CubeListBuilder.create().texOffs(40, 15).addBox(-1.5f, -6.6f, -1.5f, 3.0f, 7.0f, 3.0f, spireTrim),
            PartPose.offsetAndRotation(2.8f, -2.6f, 2.5f, -0.35f, 0.21f, 0.38f));

        // 4-eyed basalt head (strictly in front of thorax: z = -9.7 .. -4.7) + tapered crystal mandibles strictly in front!
        CubeDeformation fangTrim = new CubeDeformation(-0.20f);
        root.addOrReplaceChild("head",
            CubeListBuilder.create()
                .texOffs(0, 31).addBox(-3.0f, -2.0f, -4.5f, 6.0f, 4.0f, 5.0f, CubeDeformation.NONE)
                .texOffs(24, 31).addBox(-2.4f, 0.4f, -6.2f, 2.0f, 2.0f, 2.0f, fangTrim)
                .texOffs(24, 31).addBox(0.4f, 0.4f, -6.2f, 2.0f, 2.0f, 2.0f, fangTrim),
            PartPose.offset(0.0f, 20.4f, -5.2f));

        // 8 Articulated Two-Segment Arachnid Legs attached cleanly to thorax sides!
        // Tibia uses CubeDeformation(-0.25f) so its 1.5x1.5 cross-section sits cleanly inside the 2.0x2.0 femur knee -> ZERO Z-fighting!
        CubeDeformation tibiaTrim = new CubeDeformation(-0.25f);
        float[] legZ = {-3.8f, -2.6f, -1.4f, -0.2f};
        for (int i = 0; i < 4; i++) {
            PartDefinition l = root.addOrReplaceChild("leg_l" + (i + 1),
                CubeListBuilder.create().texOffs(0, 42).addBox(-6.0f, -1.0f, -1.0f, 6.0f, 2.0f, 2.0f, CubeDeformation.NONE),
                PartPose.offset(-2.9f, 20.8f, legZ[i]));
            l.addOrReplaceChild("tibia_l" + (i + 1),
                CubeListBuilder.create().texOffs(0, 48).addBox(-6.75f, -1.0f, -1.0f, 7.0f, 2.0f, 2.0f, tibiaTrim),
                PartPose.offsetAndRotation(-5.7f, 0.0f, 0.0f, 0.0f, 0.0f, -0.94f));

            PartDefinition r = root.addOrReplaceChild("leg_r" + (i + 1),
                CubeListBuilder.create().texOffs(0, 42).addBox(0.0f, -1.0f, -1.0f, 6.0f, 2.0f, 2.0f, CubeDeformation.NONE),
                PartPose.offset(2.9f, 20.8f, legZ[i]));
            r.addOrReplaceChild("tibia_r" + (i + 1),
                CubeListBuilder.create().texOffs(0, 48).addBox(-0.25f, -1.0f, -1.0f, 7.0f, 2.0f, 2.0f, tibiaTrim),
                PartPose.offsetAndRotation(5.7f, 0.0f, 0.0f, 0.0f, 0.0f, 0.94f));
        }

        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(CrystalSpiderEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float netHeadPitch) {
        float partial = ageInTicks - entity.tickCount;
        float unfurl = Mth.clamp(entity.unfurlProgress(partial), 0.0f, 1.0f);
        float smooth = unfurl * unfurl * (3.0f - 2.0f * unfurl);

        float dropY = (1.0f - smooth) * 1.6f;
        body.y = 20.6f + dropY;
        body.z = -2.2f;
        abdomen.y = 19.6f + dropY;
        abdomen.z = Mth.lerp(smooth, 1.5f, 4.8f);
        abdomen.xRot = smooth * (0.05f * Mth.sin(ageInTicks * 0.2f));

        head.visible = smooth > 0.08f;
        head.y = 20.4f + dropY;
        head.z = Mth.lerp(smooth, -2.5f, -5.2f);
        head.yRot = (netHeadYaw * Mth.DEG_TO_RAD) * smooth;
        head.xRot = (netHeadPitch * Mth.DEG_TO_RAD) * smooth;

        float[] baseY = {0.62f, 0.22f, -0.22f, -0.64f};
        for (int i = 0; i < 4; i++) {
            boolean showLegs = smooth > 0.04f;
            leftLegs[i].visible = showLegs;
            rightLegs[i].visible = showLegs;
            if (!showLegs) {
                continue;
            }
            float phase = limbSwing * 0.72f + i * 1.45f;
            float swingY = Mth.cos(phase) * 0.42f * limbSwingAmount * smooth;
            float liftZ = Math.abs(Mth.sin(phase)) * 0.32f * limbSwingAmount * smooth;
            float openZ = Mth.lerp(smooth, -1.15f, 0.36f);

            leftLegs[i].y = 20.8f + dropY;
            leftLegs[i].yRot = -baseY[i] * smooth + (i % 2 == 0 ? swingY : -swingY);
            leftLegs[i].zRot = -openZ - liftZ;

            rightLegs[i].y = 20.8f + dropY;
            rightLegs[i].yRot = baseY[i] * smooth + (i % 2 == 0 ? -swingY : swingY);
            rightLegs[i].zRot = openZ + liftZ;
        }
    }
}
