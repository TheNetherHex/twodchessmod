package io.github.hex00.twodchessmod.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.hex00.twodchessmod.chess.TimeControl;
import io.github.hex00.twodchessmod.server.ChessServerManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.commands.SharedSuggestionProvider;

import java.util.Arrays;

public final class ChessCommands {
    private ChessCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                Commands.literal("chess")
                        .then(Commands.literal("invite")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> {
                                            ServerPlayer sender = context.getSource().getPlayerOrException();
                                            ServerPlayer target = EntityArgument.getPlayer(context, "player");
                                            return ChessServerManager.invite(
                                                    context.getSource().getServer(),
                                                    sender,
                                                    target,
                                                    TimeControl.UNLIMITED,
                                                    context.getSource()
                                            );
                                        })
                                        .then(Commands.argument("time", StringArgumentType.word())
                                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                        Arrays.stream(TimeControl.values()).map(TimeControl::getId),
                                                        builder
                                                ))
                                                .executes(context -> {
                                                    ServerPlayer sender = context.getSource().getPlayerOrException();
                                                    ServerPlayer target = EntityArgument.getPlayer(context, "player");
                                                    String timeArg = StringArgumentType.getString(context, "time");
                                                    return ChessServerManager.invite(
                                                            context.getSource().getServer(),
                                                            sender,
                                                            target,
                                                            TimeControl.fromId(timeArg),
                                                            context.getSource()
                                                    );
                                                })
                                        )
                                )
                        )
                        .then(Commands.literal("accept")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> {
                                            ServerPlayer target = context.getSource().getPlayerOrException();
                                            ServerPlayer inviter = EntityArgument.getPlayer(context, "player");
                                            return ChessServerManager.accept(
                                                    context.getSource().getServer(),
                                                    target,
                                                    inviter,
                                                    context.getSource()
                                            );
                                        })
                                )
                        )
                        .then(Commands.literal("decline")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> {
                                            ServerPlayer target = context.getSource().getPlayerOrException();
                                            ServerPlayer inviter = EntityArgument.getPlayer(context, "player");
                                            return ChessServerManager.decline(
                                                    context.getSource().getServer(),
                                                    target,
                                                    inviter,
                                                    context.getSource()
                                            );
                                        })
                                )
                        )
                        .then(Commands.literal("resign")
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    return ChessServerManager.resign(
                                            context.getSource().getServer(),
                                            player,
                                            context.getSource()
                                    );
                                })
                        )
                        .then(Commands.literal("draw")
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    return ChessServerManager.offerDraw(
                                            context.getSource().getServer(),
                                            player,
                                            context.getSource()
                                    );
                                })
                        )
                        .then(Commands.literal("acceptdraw")
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    return ChessServerManager.respondDraw(
                                            context.getSource().getServer(),
                                            player,
                                            true,
                                            context.getSource()
                                    );
                                })
                        )
                        .then(Commands.literal("declinedraw")
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    return ChessServerManager.respondDraw(
                                            context.getSource().getServer(),
                                            player,
                                            false,
                                            context.getSource()
                                    );
                                })
                                .then(Commands.literal("spectate")
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(context -> {
                                                    ServerPlayer spectator = context.getSource().getPlayerOrException();
                                                    ServerPlayer target = EntityArgument.getPlayer(context, "player");
                                                    return ChessServerManager.spectate(
                                                            context.getSource().getServer(),
                                                            spectator,
                                                            target,
                                                            context.getSource()
                                                    );
                                                })
                                        )
                                )
                                .then(Commands.literal("leavespectate")
                                        .executes(context -> {
                                            ServerPlayer spectator = context.getSource().getPlayerOrException();
                                            ChessServerManager.leaveSpectate(context.getSource().getServer(), spectator);
                                            return 1;
                                        })
                                )
                                .then(Commands.literal("ignore")
                                        .then(Commands.argument("player", StringArgumentType.word())
                                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                        context.getSource().getServer().getPlayerNames(),
                                                        builder
                                                ))
                                                .executes(context -> {
                                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                                    String targetName = StringArgumentType.getString(context, "player");
                                                    return ChessServerManager.toggleIgnore(
                                                            context.getSource().getServer(),
                                                            player,
                                                            targetName,
                                                            context.getSource()
                                                    );
                                                })
                                        )
                                )
                        )
        );
    }
}