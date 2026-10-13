package com.wok.commandersupport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.wok.commandersupport.WokCommanderSupportMod;
import com.wok.commandersupport.cluster.ClusterBombletEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws one falling cluster bomblet: nose along the fall direction, no shadow (it bursts in the
 * air of a battlefield, and a shadow at a hundred blocks would only be noise).
 */
public class ClusterBombletRenderer extends EntityRenderer<ClusterBombletEntity> {
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            WokCommanderSupportMod.MOD_ID, "textures/entity/cluster_bomblet.png");

    private final ClusterBombletModel model;

    public ClusterBombletRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new ClusterBombletModel(
                context.bakeLayer(ClusterBombletModel.LAYER_LOCATION));
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(ClusterBombletEntity bomblet, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        poseStack.pushPose();
        // Model nose points along +Z; vanilla yaw 0 faces -Z, so turn it round once.
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entityYaw));
        // A slight nose-down attitude so it reads as falling rather than hovering.
        poseStack.mulPose(Axis.XP.rotationDegrees(-9.0F));
        float scale = ClusterBombletModel.RENDER_SCALE;
        poseStack.scale(-scale, -scale, scale);

        VertexConsumer consumer = buffers.getBuffer(model.renderType(TEXTURE));
        model.setupAnim(bomblet, 0.0F, 0.0F, bomblet.tickCount + partialTick, 0.0F, 0.0F);
        model.renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY,
                1.0F, 1.0F, 1.0F, 1.0F);
        poseStack.popPose();
        super.render(bomblet, entityYaw, partialTick, poseStack, buffers, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(ClusterBombletEntity bomblet) {
        return TEXTURE;
    }
}
