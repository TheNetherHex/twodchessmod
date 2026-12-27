package io.github.hex00.twodchessmod.client;

import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class ChessConfigScreen {
    private ChessConfigScreen() {
    }

    public static Screen create(Screen parent) {
        ChessConfig config = ChessConfig.get();

        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.translatable("config.twodchessmod.title"))
                .setSavingRunnable(() -> {
                    config.save();
                    TwoDChessModClient.sendPrivacySync();
                });

        ConfigEntryBuilder entries = builder.entryBuilder();

        // Вкладка 1: Внешний вид
        ConfigCategory appearance = builder.getOrCreateCategory(Component.translatable("config.twodchessmod.cat.appearance"));

        appearance.addEntry(entries.startEnumSelector(
                        Component.translatable("config.twodchessmod.board_theme"),
                        BoardTheme.class,
                        config.getBoardTheme())
                .setDefaultValue(BoardTheme.CLASSIC)
                .setEnumNameProvider(e -> Component.translatable(((BoardTheme) e).getTranslationKey()))
                .setSaveConsumer(config::setBoardTheme)
                .build());

        appearance.addEntry(entries.startColorField(
                        Component.translatable("config.twodchessmod.custom_light_color"),
                        config.getCustomLightColor())
                .setDefaultValue(0xEEEED2)
                .setSaveConsumer(config::setCustomLightColor)
                .build());

        appearance.addEntry(entries.startColorField(
                        Component.translatable("config.twodchessmod.custom_dark_color"),
                        config.getCustomDarkColor())
                .setDefaultValue(0x769656)
                .setSaveConsumer(config::setCustomDarkColor)
                .build());

        appearance.addEntry(entries.startIntSlider(
                        Component.translatable("config.twodchessmod.piece_scale"),
                        Math.round(config.getPieceScale() * 100.0f),
                        65,
                        95)
                .setDefaultValue(80)
                .setTextGetter(val -> Component.literal(val + "%"))
                .setSaveConsumer(val -> config.setPieceScale(val / 100.0f))
                .build());

        appearance.addEntry(entries.startEnumSelector(
                        Component.translatable("config.twodchessmod.coordinate_mode"),
                        ChessConfig.CoordinateMode.class,
                        config.getCoordinateMode())
                .setDefaultValue(ChessConfig.CoordinateMode.INSIDE)
                .setEnumNameProvider(e -> Component.translatable(((ChessConfig.CoordinateMode) e).getTranslationKey()))
                .setSaveConsumer(config::setCoordinateMode)
                .build());

        appearance.addEntry(entries.startBooleanToggle(
                        Component.translatable("config.twodchessmod.show_legal_moves"),
                        config.isShowLegalMoves())
                .setDefaultValue(true)
                .setSaveConsumer(config::setShowLegalMoves)
                .build());

        appearance.addEntry(entries.startBooleanToggle(
                        Component.translatable("config.twodchessmod.show_last_move"),
                        config.isShowLastMove())
                .setDefaultValue(true)
                .setSaveConsumer(config::setShowLastMove)
                .build());

        // Вкладка 2: Анимации и управление
        ConfigCategory animations = builder.getOrCreateCategory(Component.translatable("config.twodchessmod.cat.animations"));

        animations.addEntry(entries.startEnumSelector(
                        Component.translatable("config.twodchessmod.animation_style"),
                        ChessConfig.AnimationStyle.class,
                        config.getAnimationStyle())
                .setDefaultValue(ChessConfig.AnimationStyle.SMOOTH_EASE)
                .setEnumNameProvider(e -> Component.translatable(((ChessConfig.AnimationStyle) e).getTranslationKey()))
                .setSaveConsumer(config::setAnimationStyle)
                .build());

        animations.addEntry(entries.startIntSlider(
                        Component.translatable("config.twodchessmod.drag_scale"),
                        Math.round(config.getDragScaleMultiplier() * 100.0f),
                        100,
                        140)
                .setDefaultValue(120)
                .setTextGetter(val -> Component.literal(String.format(Locale.ROOT, "%.2fx", val / 100.0f)))
                .setSaveConsumer(val -> config.setDragScaleMultiplier(val / 100.0f))
                .build());

        // Вкладка 3: Звук и Бот
        ConfigCategory soundBot = builder.getOrCreateCategory(Component.translatable("config.twodchessmod.cat.sound_bot"));

        soundBot.addEntry(entries.startBooleanToggle(
                        Component.translatable("config.twodchessmod.sound_enabled"),
                        config.isSoundEnabled())
                .setDefaultValue(true)
                .setSaveConsumer(config::setSoundEnabled)
                .build());

        soundBot.addEntry(entries.startIntSlider(
                        Component.translatable("config.twodchessmod.sound_volume"),
                        Math.round(config.getSoundVolume() * 100.0f),
                        0,
                        100)
                .setDefaultValue(70)
                .setTextGetter(val -> Component.literal(val + "%"))
                .setSaveConsumer(val -> config.setSoundVolume(val / 100.0f))
                .build());

        soundBot.addEntry(entries.startEnumSelector(
                        Component.translatable("config.twodchessmod.default_difficulty"),
                        BotDifficulty.class,
                        config.getBotDifficulty())
                .setDefaultValue(BotDifficulty.AMATEUR)
                .setEnumNameProvider(e -> Component.translatable(((BotDifficulty) e).getTranslationKey()))
                .setSaveConsumer(config::setDefaultBotDifficultyOnly)
                .build());

        soundBot.addEntry(entries.startIntSlider(
                        Component.translatable("config.twodchessmod.bot_time_limit"),
                        config.getBotTimeLimitMs(),
                        500,
                        5000)
                .setDefaultValue(2000)
                .setTextGetter(val -> Component.literal(val + " ms"))
                .setSaveConsumer(config::setBotTimeLimitMs)
                .build());


        // Вкладка 4: Приватность и приглашения
        ConfigCategory privacy = builder.getOrCreateCategory(Component.translatable("config.twodchessmod.cat.privacy"));

        privacy.addEntry(entries.startEnumSelector(
                        Component.translatable("config.twodchessmod.invite_privacy_mode"),
                        ChessConfig.InvitePrivacyMode.class,
                        config.getInvitePrivacyMode())
                .setDefaultValue(ChessConfig.InvitePrivacyMode.NORMAL)
                .setEnumNameProvider(e -> Component.translatable(((ChessConfig.InvitePrivacyMode) e).getTranslationKey()))
                .setSaveConsumer(config::setInvitePrivacyMode)
                .build());

        privacy.addEntry(entries.startStrList(
                        Component.translatable("config.twodchessmod.ignored_players"),
                        config.getIgnoredPlayers())
                .setDefaultValue(List.of())
                .setSaveConsumer(config::setIgnoredPlayers)
                .build());

        privacy.addEntry(entries.startStrList(
                        Component.translatable("config.twodchessmod.whitelist_players"),
                        config.getWhitelistPlayers())
                .setDefaultValue(List.of())
                .setSaveConsumer(config::setWhitelistPlayers)
                .build());

        return builder.build();
    }
}