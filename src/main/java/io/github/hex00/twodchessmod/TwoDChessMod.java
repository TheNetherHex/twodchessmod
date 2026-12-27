package io.github.hex00.twodchessmod;

import com.github.bhlangonijr.chesslib.Board;
import io.github.hex00.twodchessmod.command.ChessCommands;
import io.github.hex00.twodchessmod.network.ChessDrawOfferC2SPayload;
import io.github.hex00.twodchessmod.network.ChessDrawOfferS2CPayload;
import io.github.hex00.twodchessmod.network.ChessDrawResponseC2SPayload;
import io.github.hex00.twodchessmod.network.ChessErrorS2CPayload;
import io.github.hex00.twodchessmod.network.ChessInviteC2SPayload;
import io.github.hex00.twodchessmod.network.ChessInviteResponseC2SPayload;
import io.github.hex00.twodchessmod.network.ChessMatchStartS2CPayload;
import io.github.hex00.twodchessmod.network.ChessMatchUpdateS2CPayload;
import io.github.hex00.twodchessmod.network.ChessMoveC2SPayload;
import io.github.hex00.twodchessmod.network.ChessResignC2SPayload;
import io.github.hex00.twodchessmod.server.ChessServerManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import io.github.hex00.twodchessmod.network.ChessSpectateStartS2CPayload;
import io.github.hex00.twodchessmod.network.LeaveSpectateC2SPayload;
import io.github.hex00.twodchessmod.network.PlayerListSyncS2CPayload;
import io.github.hex00.twodchessmod.network.RequestPlayerListC2SPayload;
import io.github.hex00.twodchessmod.network.SpectateRequestC2SPayload;
import net.fabricmc.fabric.api.networking.v1.S2CPlayChannelEvents;
import io.github.hex00.twodchessmod.network.ChessIgnoreSyncS2CPayload;
import io.github.hex00.twodchessmod.network.SyncPrivacyC2SPayload;

public class TwoDChessMod implements ModInitializer {
	public static final String MOD_ID = "twodchessmod";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		Board board = new Board();
		LOGGER.info("Chesslib initialized. Legal starting moves: {}", board.legalMoves().size());

		registerPayloads();
		registerServerReceivers();

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				ChessCommands.register(dispatcher)
		);

		ServerTickEvents.END_SERVER_TICK.register(ChessServerManager::tick);

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
				ChessServerManager.schedulePlayerListSync()
		);

		S2CPlayChannelEvents.REGISTER.register((handler, sender, server, channels) -> {
			if (channels.contains(PlayerListSyncS2CPayload.TYPE.id())) {
				server.execute(() -> ChessServerManager.broadcastPlayerList(server, null));
			}
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
				ChessServerManager.onPlayerDisconnect(server, handler.getPlayer())
		);

		ServerLifecycleEvents.SERVER_STOPPING.register(server -> ChessServerManager.clearAll());
	}

	private void registerPayloads() {
		PayloadTypeRegistry.playC2S().register(SyncPrivacyC2SPayload.TYPE, SyncPrivacyC2SPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(ChessIgnoreSyncS2CPayload.TYPE, ChessIgnoreSyncS2CPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(ChessInviteC2SPayload.TYPE, ChessInviteC2SPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(ChessInviteResponseC2SPayload.TYPE, ChessInviteResponseC2SPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(ChessMoveC2SPayload.TYPE, ChessMoveC2SPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(ChessResignC2SPayload.TYPE, ChessResignC2SPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(ChessDrawOfferC2SPayload.TYPE, ChessDrawOfferC2SPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(ChessDrawResponseC2SPayload.TYPE, ChessDrawResponseC2SPayload.CODEC);

		PayloadTypeRegistry.playS2C().register(ChessMatchStartS2CPayload.TYPE, ChessMatchStartS2CPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(ChessMatchUpdateS2CPayload.TYPE, ChessMatchUpdateS2CPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(ChessErrorS2CPayload.TYPE, ChessErrorS2CPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(ChessDrawOfferS2CPayload.TYPE, ChessDrawOfferS2CPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(RequestPlayerListC2SPayload.TYPE, RequestPlayerListC2SPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(SpectateRequestC2SPayload.TYPE, SpectateRequestC2SPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(LeaveSpectateC2SPayload.TYPE, LeaveSpectateC2SPayload.CODEC);

		PayloadTypeRegistry.playS2C().register(PlayerListSyncS2CPayload.TYPE, PlayerListSyncS2CPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(ChessSpectateStartS2CPayload.TYPE, ChessSpectateStartS2CPayload.CODEC);
	}

	private void registerServerReceivers() {
		ServerPlayNetworking.registerGlobalReceiver(SyncPrivacyC2SPayload.TYPE, (payload, context) ->
				ChessServerManager.updatePrivacySettings(
						context.player(),
						payload.whitelistMode(),
						payload.ignoredPlayers(),
						payload.whitelistPlayers()
				)
		);
		ServerPlayNetworking.registerGlobalReceiver(ChessInviteC2SPayload.TYPE, (payload, context) ->
				ChessServerManager.inviteByName(
						context.server(),
						context.player(),
						payload.targetName(),
						payload.timeControlId()
				)
		);

		ServerPlayNetworking.registerGlobalReceiver(RequestPlayerListC2SPayload.TYPE, (payload, context) ->
				ChessServerManager.sendPlayerList(context.server(), context.player())
		);

		ServerPlayNetworking.registerGlobalReceiver(SpectateRequestC2SPayload.TYPE, (payload, context) ->
				ChessServerManager.spectateByName(context.server(), context.player(), payload.targetName())
		);

		ServerPlayNetworking.registerGlobalReceiver(LeaveSpectateC2SPayload.TYPE, (payload, context) ->
				ChessServerManager.leaveSpectate(context.server(), context.player())
		);

		ServerPlayNetworking.registerGlobalReceiver(ChessInviteResponseC2SPayload.TYPE, (payload, context) -> {
			if (payload.accept()) {
				ChessServerManager.acceptByName(context.server(), context.player(), payload.inviterName());
			} else {
				ChessServerManager.declineByName(context.server(), context.player(), payload.inviterName());
			}
		});

		ServerPlayNetworking.registerGlobalReceiver(ChessMoveC2SPayload.TYPE, (payload, context) ->
				ChessServerManager.handleMove(
						context.server(),
						context.player(),
						payload.uciMove()
				)
		);

		ServerPlayNetworking.registerGlobalReceiver(ChessResignC2SPayload.TYPE, (payload, context) ->
				ChessServerManager.resign(context.server(), context.player(), null)
		);

		ServerPlayNetworking.registerGlobalReceiver(ChessDrawOfferC2SPayload.TYPE, (payload, context) ->
				ChessServerManager.offerDraw(context.server(), context.player(), null)
		);

		ServerPlayNetworking.registerGlobalReceiver(ChessDrawResponseC2SPayload.TYPE, (payload, context) ->
				ChessServerManager.respondDraw(context.server(), context.player(), payload.accept(), null)
		);
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}