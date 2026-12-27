package io.github.hex00.twodchessmod.client;

import com.github.bhlangonijr.chesslib.Side;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.hex00.twodchessmod.chess.MatchStatus;
import io.github.hex00.twodchessmod.network.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.C2SPlayChannelEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import io.github.hex00.twodchessmod.network.ChessIgnoreSyncS2CPayload;
import io.github.hex00.twodchessmod.network.SyncPrivacyC2SPayload;
import net.minecraft.client.gui.components.toasts.SystemToast;
import io.github.hex00.twodchessmod.TwoDChessMod;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;


public class TwoDChessModClient implements ClientModInitializer {
	private static final SystemToast.SystemToastId CHESS_INVITE_TOAST_ID = new SystemToast.SystemToastId();
	public static ChessGameState GAME_STATE;

	private static KeyMapping openBoardKey;

	@Override
	public void onInitializeClient() {
		ChessConfig.get();
		PieceThemeManager.ensureCustomDirAndReadme();
		ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(
				new SimpleSynchronousResourceReloadListener() {
					@Override
					public ResourceLocation getFabricId() {
						return TwoDChessMod.id("client_textures_reload");
					}

					@Override
					public void onResourceManagerReload(ResourceManager resourceManager) {
						if (Minecraft.getInstance().getTextureManager() != null) {
							PieceThemeManager.reload();
							BotAvatars.reload();
						}
					}
				}
		);
		GAME_STATE = new ChessGameState();

		openBoardKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.twodchessmod.open_board",
				InputConstants.Type.KEYSYM,
				GLFW.GLFW_KEY_K,
				"key.categories.twodchessmod"
		));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (openBoardKey.consumeClick()) {
				if (client.screen == null) {
					client.setScreen(new ChessScreen(GAME_STATE));
				}
			}
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			GAME_STATE.clearIncomingInvites();
			GAME_STATE.clearOnlineMatch();
			GAME_STATE.clearServerPlayerCache();
		});

		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> sendPrivacySync());
		C2SPlayChannelEvents.REGISTER.register((handler, sender, client, channels) -> {
			if (channels.contains(SyncPrivacyC2SPayload.TYPE.id())) {
				client.execute(TwoDChessModClient::sendPrivacySync);
			}
		});

		registerClientReceivers();
	}


	private void registerClientReceivers() {
		ClientPlayNetworking.registerGlobalReceiver(ChessInviteReceivedS2CPayload.TYPE, (payload, context) -> {
			Minecraft client = context.client();
			client.execute(() -> {
				GAME_STATE.addIncomingInvite(payload.inviterUuid(), payload.inviterName(), payload.ttlMs());
				Component title = Component.translatable("toast.twodchessmod.invite_title");
				Component body = Component.translatable("toast.twodchessmod.invite_body", payload.inviterName());
				client.getToasts().addToast(SystemToast.multiline(client, CHESS_INVITE_TOAST_ID, title, body));
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(ChessInviteRemovedS2CPayload.TYPE, (payload, context) -> {
			Minecraft client = context.client();
			client.execute(() -> {
				if (payload.clearAll()) {
					GAME_STATE.clearIncomingInvites();
				} else {
					GAME_STATE.removeIncomingInvite(payload.inviterUuid());
				}
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(VoteStateS2CPayload.TYPE, (payload, context) -> {
			Minecraft client = context.client();
			client.execute(() -> {
				if (client.screen instanceof ChessVoteScreen voteScreen) {
					voteScreen.updateState(payload);
				} else {
					client.setScreen(new ChessVoteScreen(payload));
				}
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(VoteCloseS2CPayload.TYPE, (payload, context) -> {
			Minecraft client = context.client();
			client.execute(() -> {
				if (client.screen instanceof ChessVoteScreen) {
					client.setScreen(null);
				}
				if (!payload.translationKey().isEmpty() && client.player != null) {
					Component msg = payload.arg().isEmpty()
							? Component.translatableWithFallback(payload.translationKey(), payload.fallbackMessage())
							: Component.translatableWithFallback(payload.translationKey(), payload.fallbackMessage(), payload.arg());
					client.player.displayClientMessage(msg, false);
				}
			});
		});
		ClientPlayNetworking.registerGlobalReceiver(ChessIgnoreSyncS2CPayload.TYPE, (payload, context) -> {
			Minecraft client = context.client();
			client.execute(() -> ChessConfig.get().setPlayerIgnored(payload.playerName(), payload.ignored()));
		});

		ClientPlayNetworking.registerGlobalReceiver(PlayerListSyncS2CPayload.TYPE, (payload, context) -> {
			Minecraft client = context.client();
			client.execute(() -> GAME_STATE.applyPlayerListSync(payload.players()));
		});

		ClientPlayNetworking.registerGlobalReceiver(ChessMatchStartS2CPayload.TYPE, (payload, context) -> {
			Minecraft client = context.client();
			client.execute(() -> {
				GAME_STATE.startOnlineMatch(
						payload.opponentName(),
						payload.whiteSide() ? Side.WHITE : Side.BLACK,
						payload.fen(),
						payload.whiteTimeMs(),
						payload.blackTimeMs(),
						payload.incrementMs(),
						payload.lastMoveServerTimestamp(),
						payload.timeControlId()
				);
				client.setScreen(new ChessScreen(GAME_STATE));
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(ChessSpectateStartS2CPayload.TYPE, (payload, context) -> {
			Minecraft client = context.client();
			client.execute(() -> {
				GAME_STATE.startSpectateMatch(payload);
				client.setScreen(new ChessScreen(GAME_STATE));
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(ChessMatchUpdateS2CPayload.TYPE, (payload, context) -> {
			Minecraft client = context.client();
			client.execute(() -> {
				GAME_STATE.applyOnlineUpdate(
						payload.fen(),
						payload.lastFrom(),
						payload.lastTo(),
						payload.statusCode(),
						payload.winnerSide(),
						payload.whiteTimeMs(),
						payload.blackTimeMs(),
						payload.incrementMs(),
						payload.lastMoveServerTimestamp()
				);

				if (!(client.screen instanceof ChessScreen) && client.player != null) {
					if (MatchStatus.PLAYING.name().equals(payload.statusCode())
							&& GAME_STATE.isOnlineMatchActive()
							&& !GAME_STATE.isSpectating()
							&& GAME_STATE.getBoard().getSideToMove() == GAME_STATE.getOnlineMySide()) {
						client.player.displayClientMessage(
								Component.translatable("message.twodchessmod.your_turn_actionbar"),
								true
						);
					} else if (!MatchStatus.PLAYING.name().equals(payload.statusCode())) {
						client.player.displayClientMessage(
								Component.translatable("message.twodchessmod.match_ended_actionbar"),
								true
						);
					}
				}
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(ChessDrawOfferS2CPayload.TYPE, (payload, context) -> {
			Minecraft client = context.client();
			client.execute(() -> GAME_STATE.setIncomingDrawOffer(payload.senderName()));
		});

		ClientPlayNetworking.registerGlobalReceiver(ChessErrorS2CPayload.TYPE, (payload, context) -> {
			Minecraft client = context.client();
			client.execute(() -> {
				if (payload.resyncFen() && GAME_STATE.isOnlineMatchActive()) {
					GAME_STATE.resyncOnlineFen(payload.fen());
				}
				GAME_STATE.handleServerError(payload.translationKey());
				Component msg = payload.arg().isEmpty()
						? Component.translatableWithFallback(payload.translationKey(), payload.fallbackMessage())
						: Component.translatableWithFallback(payload.translationKey(), payload.fallbackMessage(), payload.arg());
				GAME_STATE.setOnlineNotice(msg);

				if (!(client.screen instanceof ChessScreen) && client.player != null) {
					client.player.displayClientMessage(msg, false);
				}
			});
		});
	}
	public static void sendPrivacySync() {
		if (!ClientPlayNetworking.canSend(SyncPrivacyC2SPayload.TYPE)) {
			return;
		}
		ChessConfig cfg = ChessConfig.get();
		ClientPlayNetworking.send(new SyncPrivacyC2SPayload(
				cfg.getInvitePrivacyMode() == ChessConfig.InvitePrivacyMode.WHITELIST,
				cfg.getIgnoredPlayers(),
				cfg.getWhitelistPlayers()
		));
	}
}