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

public final class PuppetHandModel extends EndermanModel {
    private final ModelPart customRoot;
    public PuppetHandModel() { this(createRoot()); }
    private PuppetHandModel(ModelPart root) { super(root); this.customRoot = root; }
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
        root.addOrReplaceChild("blockbench_hand", CubeListBuilder.create()
        .texOffs(0,0).addBox(-4, -16, -2, 8, 7, 4)
        .texOffs(24,0).addBox(-3, -18.5F, -2.5F, 6, 3, 5)
        .texOffs(32,12).addBox(-4.1F,-9.8F,-1,2,1.6F,2,new CubeDeformation(0.05F))
        .texOffs(0,12).addBox(-4.1F,-9,-1,2,4,2)
        .texOffs(32,12).addBox(-4,-5.8F,-0.9F,1.8F,1.6F,1.8F,new CubeDeformation(0.02F))
        .texOffs(8,12).addBox(-4.05F,-5,-0.95F,1.9F,4,1.9F)
        .texOffs(32,12).addBox(-2.05F,-9.8F,-1,2,1.6F,2,new CubeDeformation(0.05F))
        .texOffs(0,12).addBox(-2.05F,-9,-1,2,4,2)
        .texOffs(32,12).addBox(-2,-5.8F,-0.9F,1.8F,1.6F,1.8F,new CubeDeformation(0.02F))
        .texOffs(8,12).addBox(-2.05F,-5,-0.95F,1.9F,4,1.9F)
        .texOffs(32,12).addBox(-1.05F,-9.8F,-1,2,1.6F,2,new CubeDeformation(0.05F))
        .texOffs(0,12).addBox(-1.05F,-9,-1,2,4,2)
        .texOffs(32,12).addBox(-1,-5.8F,-0.9F,1.8F,1.6F,1.8F,new CubeDeformation(0.02F))
        .texOffs(8,12).addBox(-1.05F,-5,-0.95F,1.9F,4,1.9F)
        .texOffs(32,12).addBox(0.05F,-9.8F,-1,2,1.6F,2,new CubeDeformation(0.05F))
        .texOffs(0,12).addBox(0.05F,-9,-1,2,4,2)
        .texOffs(32,12).addBox(0.1F,-5.8F,-0.9F,1.8F,1.6F,1.8F,new CubeDeformation(0.02F))
        .texOffs(8,12).addBox(0.05F,-5,-0.95F,1.9F,4,1.9F)
        .texOffs(32,12).addBox(3,-12.8F,-1,1.8F,1.8F,1.8F,new CubeDeformation(0.05F))
        .texOffs(16,12).addBox(3,-12,-1,2,3,2)
        .texOffs(32,12).addBox(3,-9.8F,-0.9F,1.8F,1.6F,1.8F,new CubeDeformation(0.02F))
        .texOffs(24,12).addBox(3.1F,-9,-0.9F,1.8F,3,1.8F), PartPose.ZERO);
        root.addOrReplaceChild("green_strings", CubeListBuilder.create()
        .texOffs(56,0).addBox(-2.65F,-62,-0.45F,0.9F,44,0.9F)
        .texOffs(56,0).addBox(1.75F,-62,-0.45F,0.9F,44,0.9F)
        .texOffs(56,0).addBox(-3.55F,-53.2F,1.05F,0.9F,44,0.9F)
        .texOffs(56,0).addBox(2.65F,-53.2F,1.05F,0.9F,44,0.9F)
        .texOffs(56,0).addBox(-4.45F,-56.2F,-1.45F,0.9F,44,0.9F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }
    @Override
    public void setupAnim(EndermanRenderState state) {
        float progress = Math.min(1.0F, state.ageInTicks / 23.0F);
        customRoot.y = (1.0F - progress) * -0.4F;
    }
}