package io.github.hex00.twodchessmod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hex00.twodchessmod.TwoDChessMod;
import io.github.hex00.twodchessmod.client.PieceTextures;
import io.github.hex00.twodchessmod.client.PieceThemeManager;
import io.github.hex00.twodchessmod.client.TwoDChessModClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public class EntityNameTagMixin {
    private static final ResourceLocation W_PAWN_TEX =
            ResourceLocation.fromNamespaceAndPath(TwoDChessMod.MOD_ID, "textures/gui/w_pawn.png");

    @Inject(
            method = "renderNameTag",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V")
    )
    private void twodchessmod$renderPawnOnNameTag(
            Entity entity,
            Component displayName,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            float partialTick,
            CallbackInfo ci
    ) {
        if (!(entity instanceof AbstractClientPlayer player) || TwoDChessModClient.GAME_STATE == null) {
            return;
        }
        if (!TwoDChessModClient.GAME_STATE.hasServerModPlayer(player.getUUID())) {
            return;
        }

        Font font = Minecraft.getInstance().font;
        float x0 = font.width(displayName) / 2.0f + 2.0f;
        float y0 = "deadmau5".equals(displayName.getString()) ? -10.0f : 0.0f;
        float size = 8.0f;
        float x1 = x0 + size;
        float y1 = y0 + size;
        int alpha = entity.isDiscrete() ? 100 : 255;

        Matrix4f matrix = poseStack.last().pose();
        PieceTextures.SpriteInfo pawn = PieceThemeManager.getStaticWhitePawn();
        ResourceLocation pawnTex = pawn != null ? pawn.location() : W_PAWN_TEX;
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.text(pawnTex));

        consumer.addVertex(matrix, x0, y0, 0.0f).setColor(255, 255, 255, alpha).setUv(0.0f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight);
        consumer.addVertex(matrix, x0, y1, 0.0f).setColor(255, 255, 255, alpha).setUv(0.0f, 1.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight);
        consumer.addVertex(matrix, x1, y1, 0.0f).setColor(255, 255, 255, alpha).setUv(1.0f, 1.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight);
        consumer.addVertex(matrix, x1, y0, 0.0f).setColor(255, 255, 255, alpha).setUv(1.0f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight);
    }
}