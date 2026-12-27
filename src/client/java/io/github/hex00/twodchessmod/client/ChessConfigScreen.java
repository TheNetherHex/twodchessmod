package io.github.hex00.twodchessmod.client;

import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import me.shedaniel.clothconfig2.api.AbstractConfigListEntry;
import me.shedaniel.clothconfig2.gui.entries.TooltipListEntry;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import java.util.Optional;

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

        AbstractConfigListEntry<BoardTheme> boardThemeEntry = entries.startEnumSelector(
                        Component.translatable("config.twodchessmod.board_theme"),
                        BoardTheme.class,
                        config.getBoardTheme())
                .setDefaultValue(BoardTheme.CLASSIC)
                .setEnumNameProvider(e -> Component.translatable(((BoardTheme) e).getTranslationKey()))
                .setSaveConsumer(config::setBoardTheme)
                .build();
        appearance.addEntry(boardThemeEntry);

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

        AbstractConfigListEntry<Integer> pieceScaleEntry = entries.startIntSlider(
                        Component.translatable("config.twodchessmod.piece_scale"),
                        Math.round(config.getPieceScale() * 100.0f),
                        65,
                        95)
                .setDefaultValue(80)
                .setTextGetter(val -> Component.literal(val + "%"))
                .setSaveConsumer(val -> config.setPieceScale(val / 100.0f))
                .build();
        appearance.addEntry(pieceScaleEntry);

        PieceThemePreviewEntry pieceThemeEntry = new PieceThemePreviewEntry(
                Component.translatable("config.twodchessmod.piece_theme"),
                config.getPieceThemeId(),
                () -> PieceThemeManager.DEFAULT_THEME_ID,
                config::setPieceThemeId,
                () -> {
                    Object v = boardThemeEntry.getValue();
                    return (v instanceof BoardTheme bt) ? bt : config.getBoardTheme();
                },
                () -> {
                    Object v = pieceScaleEntry.getValue();
                    return (v instanceof Integer pct) ? (pct / 100.0f) : config.getPieceScale();
                },
                Optional::empty
        );
        appearance.addEntry(pieceThemeEntry);

        appearance.addEntry(new ActionButtonEntry(
                Component.translatable("config.twodchessmod.open_pieces_folder"),
                Component.translatable("config.twodchessmod.open_pieces_folder_btn"),
                () -> {
                    PieceThemeManager.ensureCustomDirAndReadme();
                    Util.getPlatform().openFile(PieceThemeManager.getCustomPiecesDir().toFile());
                }
        ));

        appearance.addEntry(new ActionButtonEntry(
                Component.translatable("config.twodchessmod.reload_piece_themes"),
                Component.translatable("config.twodchessmod.reload_piece_themes_btn"),
                () -> {
                    PieceThemeManager.reload();
                    pieceThemeEntry.onThemesReloaded();
                }
        ));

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
                        Component.translatable("config.twodchessmod.sound_pack"),
                        ChessConfig.SoundPackMode.class,
                        config.getSoundPackMode())
                .setDefaultValue(ChessConfig.SoundPackMode.CHESS)
                .setEnumNameProvider(e -> Component.translatable(((ChessConfig.SoundPackMode) e).getTranslationKey()))
                .setSaveConsumer(config::setSoundPackMode)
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

        privacy.addEntry(entries.startStrField(
                        Component.translatable("config.twodchessmod.ignored_players"),
                        String.join(", ", config.getIgnoredPlayers()))
                .setDefaultValue("")
                .setTooltip(Component.translatable("config.twodchessmod.player_list_tooltip"))
                .setSaveConsumer(val -> config.setIgnoredPlayers(parsePlayerList(val)))
                .build());

        privacy.addEntry(entries.startStrField(
                        Component.translatable("config.twodchessmod.whitelist_players"),
                        String.join(", ", config.getWhitelistPlayers()))
                .setDefaultValue("")
                .setTooltip(Component.translatable("config.twodchessmod.player_list_tooltip"))
                .setSaveConsumer(val -> config.setWhitelistPlayers(parsePlayerList(val)))
                .build());
        return builder.build();
    }

    private static List<String> parsePlayerList(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split("[,\\s]+"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
    private static final class ActionButtonEntry extends TooltipListEntry<Object> {
        private final Button button;
        private final List<Button> widgets;

        ActionButtonEntry(Component fieldName, Component buttonText, Runnable action) {
            super(fieldName, Optional::empty, false);
            this.button = Button.builder(buttonText, btn -> action.run()).bounds(0, 0, 120, 20).build();
            this.widgets = List.of(this.button);
        }

        @Override
        public Object getValue() {
            return null;
        }

        @Override
        public Optional<Object> getDefaultValue() {
            return Optional.empty();
        }

        @Override
        public boolean isEdited() {
            return false;
        }

        @Override
        public void save() {
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return this.widgets;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return this.widgets;
        }

        @Override
        public void render(
                GuiGraphics guiGraphics, int index, int y, int x, int entryWidth, int entryHeight,
                int mouseX, int mouseY, boolean isHovered, float delta
        ) {
            super.render(guiGraphics, index, y, x, entryWidth, entryHeight, mouseX, mouseY, isHovered, delta);
            var font = Minecraft.getInstance().font;
            int btnW = Math.min(150, Math.max(90, entryWidth / 3));
            guiGraphics.drawString(
                    font,
                    font.plainSubstrByWidth(getDisplayedFieldName().getString(), Math.max(20, entryWidth - btnW - 8)),
                    x, y + 6, 0xFFFFFFFF, false
            );
            this.button.setX(x + entryWidth - btnW);
            this.button.setY(y + 1);
            this.button.setWidth(btnW);
            this.button.render(guiGraphics, mouseX, mouseY, delta);
        }
    }
}