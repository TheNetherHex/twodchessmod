package io.github.hex00.twodchessmod.client.mixin;

import com.github.bhlangonijr.chesslib.Piece;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hex00.twodchessmod.client.PieceTextures;
import io.github.hex00.twodchessmod.client.PieceThemeManager;
import io.github.hex00.twodchessmod.client.TwoDChessModClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerTabOverlay.class)
public class PlayerTabOverlayMixin {
	@Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
	private void twodchessmod$padModdedName(PlayerInfo playerInfo, CallbackInfoReturnable<Component> cir) {
		if (playerInfo == null || TwoDChessModClient.GAME_STATE == null) {
			return;
		}
		if (TwoDChessModClient.GAME_STATE.hasServerModPlayer(playerInfo.getProfile().getId())) {
			cir.setReturnValue(cir.getReturnValue().copy().append("   "));
		}
	}

	@Inject(method = "renderPingIcon", at = @At("HEAD"))
	private void twodchessmod$renderPawnIcon(
			GuiGraphics guiGraphics,
			int width,
			int x,
			int y,
			PlayerInfo playerInfo,
			CallbackInfo ci
	) {
		if (playerInfo == null || TwoDChessModClient.GAME_STATE == null) {
			return;
		}
		if (!TwoDChessModClient.GAME_STATE.hasServerModPlayer(playerInfo.getProfile().getId())) {
			return;
		}
		PieceTextures.SpriteInfo sprite = PieceThemeManager.getStaticWhitePawn();
		if (sprite == null || sprite.width() <= 0 || sprite.height() <= 0) {
			return;
		}

		Minecraft mc = Minecraft.getInstance();
		boolean hasScoreboard = mc.level != null
				&& mc.level.getScoreboard().getDisplayObjective(DisplaySlot.LIST) != null;

		int pawnBoxX;
		if (!hasScoreboard) {
			pawnBoxX = x + width - 21;
		} else {
			ClientPacketListener conn = mc.getConnection();
			boolean showHeads = mc.isLocalServer() || (conn != null && conn.getConnection().isEncrypted());
			Component fullName = ((PlayerTabOverlay) (Object) this).getNameForDisplay(playerInfo);
			int baseNameW = Math.max(0, mc.font.width(fullName) - mc.font.width("   "));
			pawnBoxX = x + (showHeads ? 9 : 0) + baseNameW + 2;
		}

		float scale = Math.min(8.0f / sprite.width(), 8.0f / sprite.height());
		int dw = Math.max(1, Math.round(sprite.width() * scale));
		int dh = Math.max(1, Math.round(sprite.height() * scale));
		int px = pawnBoxX + (8 - dw) / 2;
		int py = y + (8 - dh) / 2;

		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
		guiGraphics.blit(sprite.location(), px, py, 0, 0, dw, dh, dw, dh);
		RenderSystem.disableBlend();
	}
}