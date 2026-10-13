package com.wok.commandersupport.client;

import com.wok.commandersupport.WokCommanderSupportMod;
import com.wok.commandersupport.cluster.ClusterBombletEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;

/**
 * Hand-built vanilla model of one cluster bomblet: a blunt-nosed body, a ring at the nose and
 * four tail fins, nose pointing along +Z of the model. The renderer spins it about Y so the nose
 * follows the entity's yaw, and the fins never animate - a bomblet falls straight.
 *
 * <p>The model is drawn about four times the real 0.4-block hit box so a falling bomblet can be
 * seen from the ground it is falling towards. Texture layout is documented in
 * {@code tools/build_cluster_bomblet_texture.py}, which generates
 * {@code textures/entity/cluster_bomblet.png}.</p>
 */
public class ClusterBombletModel extends EntityModel<ClusterBombletEntity> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(WokCommanderSupportMod.MOD_ID,
                    "cluster_bomblet"), "main");

    public static final float RENDER_SCALE = 0.0625F * 4.0F;

    private final ModelPart root;

    public ClusterBombletModel(ModelPart root) {
        this.root = root;
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Body: 4 x 4 x 12 px, centred on the hit box, running along +Z.
        root.addOrReplaceChild("body",
                CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-2.0F, -2.0F, -6.0F, 4.0F, 4.0F, 12.0F),
                PartPose.ZERO);
        // Nose cap: slightly wider ring, so the silhouette reads as a bomb rather than a cube.
        root.addOrReplaceChild("nose",
                CubeListBuilder.create().texOffs(0, 16)
                        .addBox(-2.5F, -2.5F, 6.0F, 5.0F, 5.0F, 2.0F),
                PartPose.ZERO);
        // Four tail fins, 5 x 0.5 x 3 px, crossed at the rear.
        root.addOrReplaceChild("fin_up",
                CubeListBuilder.create().texOffs(14, 16)
                        .addBox(-0.25F, 2.0F, -9.0F, 1.0F, 5.0F, 3.0F),
                PartPose.ZERO);
        root.addOrReplaceChild("fin_down",
                CubeListBuilder.create().texOffs(14, 16)
                        .addBox(-0.25F, -7.0F, -9.0F, 1.0F, 5.0F, 3.0F),
                PartPose.ZERO);
        root.addOrReplaceChild("fin_left",
                CubeListBuilder.create().texOffs(22, 16)
                        .addBox(2.0F, -0.25F, -9.0F, 5.0F, 1.0F, 3.0F),
                PartPose.ZERO);
        root.addOrReplaceChild("fin_right",
                CubeListBuilder.create().texOffs(22, 16)
                        .addBox(-7.0F, -0.25F, -9.0F, 5.0F, 1.0F, 3.0F),
                PartPose.ZERO);

        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public void setupAnim(ClusterBombletEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        // A bomblet does not articulate; the only motion is the fall itself.
        root.yRot = 0.0F;
        root.xRot = 0.0F;
    }

    @Override
    public void renderToBuffer(com.mojang.blaze3d.vertex.PoseStack poseStack,
                               com.mojang.blaze3d.vertex.VertexConsumer consumer,
                               int packedLight, int packedOverlay, float red, float green,
                               float blue, float alpha) {
        root.render(poseStack, consumer, packedLight, packedOverlay, red, green, blue, alpha);
    }

    public ModelPart root() {
        return root;
    }
}
