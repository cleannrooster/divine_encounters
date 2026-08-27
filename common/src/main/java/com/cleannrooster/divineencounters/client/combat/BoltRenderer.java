package com.cleannrooster.divineencounters.client.combat;

import com.cleannrooster.divineencounters.DivineEncounters;
import com.cleannrooster.divineencounters.content.bolt.BoltEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/// Draws the bolt by drawing nothing.
///
/// The bolt is made of its own particle trail, emitted server-side in whichever boss's colour threw
/// it, and that is the whole visual — there is no model and no texture to author, which is why the
/// attack could be added without any new art. Minecraft still requires a renderer to be registered
/// for every entity type, so this is it.
///
/// Kept as a real class rather than a lambda so the reason is written down somewhere: an entity that
/// renders nothing looks exactly like an entity whose renderer was forgotten.
public class BoltRenderer extends EntityRenderer<BoltEntity> {
    private static final ResourceLocation TEXTURE = DivineEncounters.id("textures/entity/bolt.png");

    public BoltRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(BoltEntity entity) {
        // Never sampled: nothing is drawn. Present because the contract demands one.
        return TEXTURE;
    }

    @Override
    public void render(
            BoltEntity entity,
            float entityYaw,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource buffers,
            int packedLight
    ) {
        // Intentionally empty. See the class note.
    }

    /// Bolts are lit by their own particles; a shadow under one would read as an object with mass.
    @Override
    public boolean shouldRender(BoltEntity entity, net.minecraft.client.renderer.culling.Frustum frustum,
                                double cameraX, double cameraY, double cameraZ) {
        return false;
    }
}
