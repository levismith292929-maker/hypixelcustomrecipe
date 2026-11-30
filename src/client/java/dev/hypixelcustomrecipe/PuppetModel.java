package dev.hypixelcustomrecipe;

import net.minecraft.client.model.monster.enderman.EndermanModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.entity.state.EndermanRenderState;

public final class PuppetModel extends EndermanModel {
    private final ModelPart customRoot;
    public PuppetModel() { this(createRoot()); }
    private PuppetModel(ModelPart root) { super(root); this.customRoot = root; }
    private static ModelPart createRoot() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO);
        head.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("right_arm", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("left_arm", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("right_leg", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("left_leg", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("blockbench_geometry", CubeListBuilder.create()
        .texOffs(0,0).addBox(-4,-48,-4,8,8,8)
        .texOffs(0,16).addBox(-4,-40,-2,8,12,4)
        .texOffs(24,16).addBox(-6,-39,-1,2,14,2)
        .texOffs(32,16).addBox(-6,-25,-1,2,14,2)
        .texOffs(24,16).addBox(4,-39,-1,2,14,2)
        .texOffs(32,16).addBox(4,-25,-1,2,14,2)
        .texOffs(24,16).addBox(-3,-28,-1,2,14,2)
        .texOffs(32,16).addBox(-3,-14,-1,2,14,2)
        .texOffs(24,16).addBox(1,-28,-1,2,14,2)
        .texOffs(32,16).addBox(1,-14,-1,2,14,2)
        .texOffs(40,16).addBox(-0.35F,-63.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-0.35F,-79.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-0.35F,-95.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-0.35F,-111.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-0.35F,-112,-0.35F,0.7F,0.5F,0.7F)
        .texOffs(40,16).addBox(-5.35F,-55.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-5.35F,-71.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-5.35F,-87.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-5.35F,-103.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-5.35F,-112,-0.35F,0.7F,8.5F,0.7F)
        .texOffs(40,16).addBox(4.65F,-55.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(4.65F,-71.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(4.65F,-87.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(4.65F,-103.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(4.65F,-112,-0.35F,0.7F,8.5F,0.7F)
        .texOffs(40,16).addBox(-5.35F,-28.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-5.35F,-44.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-5.35F,-60.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-5.35F,-76.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-5.35F,-92.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-5.35F,-108.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-5.35F,-112,-0.35F,0.7F,3.5F,0.7F)
        .texOffs(40,16).addBox(4.65F,-28.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(4.65F,-44.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(4.65F,-60.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(4.65F,-76.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(4.65F,-92.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(4.65F,-108.5F,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(4.65F,-112,-0.35F,0.7F,3.5F,0.7F)
        .texOffs(40,16).addBox(-2.35F,-30,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-2.35F,-46,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-2.35F,-62,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-2.35F,-78,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-2.35F,-94,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-2.35F,-110,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(-2.35F,-112,-0.35F,0.7F,2,0.7F)
        .texOffs(40,16).addBox(1.65F,-30,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(1.65F,-46,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(1.65F,-62,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(1.65F,-78,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(1.65F,-94,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(1.65F,-110,-0.35F,0.7F,16,0.7F)
        .texOffs(40,16).addBox(1.65F,-112,-0.35F,0.7F,2,0.7F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }
    @Override
    public void setupAnim(EndermanRenderState state) {
        customRoot.y = (float)Math.sin(state.ageInTicks * 0.05F) * 0.4F;
    }
}