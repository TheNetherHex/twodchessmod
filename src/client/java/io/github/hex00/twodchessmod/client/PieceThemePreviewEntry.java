package io.github.hex00.twodchessmod.client;

import com.github.bhlangonijr.chesslib.Piece;
import com.mojang.blaze3d.systems.RenderSystem;
import me.shedaniel.clothconfig2.gui.entries.TooltipListEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class PieceThemePreviewEntry extends TooltipListEntry<String> {
    private static final Piece[][] PREVIEW_PIECES = {
            {
                    Piece.WHITE_KING, Piece.WHITE_QUEEN, Piece.WHITE_ROOK,
                    Piece.WHITE_BISHOP, Piece.WHITE_KNIGHT, Piece.WHITE_PAWN
            },
            {
                    Piece.BLACK_KING, Piece.BLACK_QUEEN, Piece.BLACK_ROOK,
                    Piece.BLACK_BISHOP, Piece.BLACK_KNIGHT, Piece.BLACK_PAWN
            }
    };

    private String value;
    private final String originalValue;
    private final Supplier<String> defaultValue;
    private final Consumer<String> saveConsumer;
    private final Supplier<BoardTheme> boardThemeSupplier;
    private final Supplier<Float> pieceScaleSupplier;
    private final Button cycleButton;
    private final Button resetButton;
    private final List<AbstractWidget> widgets;

    public PieceThemePreviewEntry(
            Component fieldName,
            String initialValue,
            Supplier<String> defaultValue,
            Consumer<String> saveConsumer,
            Supplier<BoardTheme> boardThemeSupplier,
            Supplier<Float> pieceScaleSupplier,
            Supplier<Optional<Component[]>> tooltipSupplier
    ) {
        super(fieldName, tooltipSupplier, false);
        this.value = PieceThemeManager.resolveTheme(initialValue).id();
        this.originalValue = this.value;
        this.defaultValue = defaultValue;
        this.saveConsumer = saveConsumer;
        this.boardThemeSupplier = boardThemeSupplier;
        this.pieceScaleSupplier = pieceScaleSupplier;

        this.cycleButton = Button.builder(Component.empty(), btn -> cycleNextTheme())
                .bounds(0, 0, 100, 20)
                .build();
        this.resetButton = Button.builder(Component.translatable("text.cloth-config.reset_value"), btn -> {
                    this.value = PieceThemeManager.resolveTheme(this.defaultValue.get()).id();
                    updateButtonText();
                })
                .bounds(0, 0, 44, 20)
                .build();
        this.widgets = List.of(this.cycleButton, this.resetButton);
        updateButtonText();
    }

    private void cycleNextTheme() {
        List<PieceThemeManager.PieceTheme> themes = PieceThemeManager.getAllThemes();
        if (themes.isEmpty()) {
            return;
        }
        int idx = 0;
        for (int i = 0; i < themes.size(); i++) {
            if (themes.get(i).id().equals(this.value)) {
                idx = (i + 1) % themes.size();
                break;
            }
        }
        this.value = themes.get(idx).id();
        updateButtonText();
    }

    public void onThemesReloaded() {
        this.value = PieceThemeManager.resolveTheme(this.value).id();
        updateButtonText();
    }

    private void updateButtonText() {
        this.cycleButton.setMessage(PieceThemeManager.resolveTheme(this.value).getDisplayComponent());
    }

    @Override
    public String getValue() {
        return this.value;
    }

    @Override
    public Optional<String> getDefaultValue() {
        return Optional.ofNullable(this.defaultValue.get());
    }

    @Override
    public boolean isEdited() {
        return !Objects.equals(this.value, this.originalValue);
    }

    @Override
    public void save() {
        if (this.saveConsumer != null) {
            this.saveConsumer.accept(getValue());
        }
    }

    @Override
    public int getItemHeight() {
        return 82;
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
            GuiGraphics guiGraphics,
            int index,
            int y,
            int x,
            int entryWidth,
            int entryHeight,
            int mouseX,
            int mouseY,
            boolean isHovered,
            float delta
    ) {
        super.render(guiGraphics, index, y, x, entryWidth, entryHeight, mouseX, mouseY, isHovered, delta);

        Font font = Minecraft.getInstance().font;
        int rightColW = Math.min(168, Math.max(148, entryWidth / 2));
        int resetW = Math.max(38, font.width(resetButton.getMessage()) + 8);
        int cycleW = Math.max(60, rightColW - resetW - 2);
        int rightX = x + entryWidth - rightColW;

        Component displayedName = getDisplayedFieldName();
        int maxLabelW = Math.max(20, entryWidth - rightColW - 8);
        guiGraphics.drawString(
                font,
                font.plainSubstrByWidth(displayedName.getString(), maxLabelW),
                x,
                y + 6,
                isEnabled() ? 0xFFFFFFFF : 0xFFAAAAAA,
                false
        );

        this.cycleButton.setX(rightX);
        this.cycleButton.setY(y + 1);
        this.cycleButton.setWidth(cycleW);
        this.cycleButton.active = isEditable();
        this.cycleButton.render(guiGraphics, mouseX, mouseY, delta);

        this.resetButton.setX(rightX + cycleW + 2);
        this.resetButton.setY(y + 1);
        this.resetButton.setWidth(resetW);
        this.resetButton.active = isEditable() && !Objects.equals(this.value, this.defaultValue.get());
        this.resetButton.render(guiGraphics, mouseX, mouseY, delta);

        int previewX = rightX;
        int previewY = y + 24;
        int previewW = rightColW;
        int previewH = 54;

        guiGraphics.fill(previewX, previewY, previewX + previewW, previewY + previewH, 0xFF3D3B38);
        guiGraphics.fill(previewX + 1, previewY + 1, previewX + previewW - 1, previewY + previewH - 1, 0xFF1E1D1A);

        int cellSize = 24;
        int boardW = cellSize * 6;
        int boardH = cellSize * 2;
        int gridX = previewX + (previewW - boardW) / 2;
        int gridY = previewY + (previewH - boardH) / 2;

        BoardTheme boardTheme = boardThemeSupplier != null ? boardThemeSupplier.get() : ChessConfig.get().getBoardTheme();
        int lightCol = boardTheme.getLightSquare();
        int darkCol = boardTheme.getDarkSquare();

        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 6; col++) {
                int sx = gridX + col * cellSize;
                int sy = gridY + row * cellSize;
                boolean isLight = (row + col) % 2 == 0;
                guiGraphics.fill(sx, sy, sx + cellSize, sy + cellSize, isLight ? lightCol : darkCol);
            }
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        float configScale = pieceScaleSupplier != null ? pieceScaleSupplier.get() : ChessConfig.get().getPieceScale();
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 6; col++) {
                Piece piece = PREVIEW_PIECES[row][col];
                PieceTextures.SpriteInfo sprite = PieceThemeManager.getSprite(this.value, piece);
                if (sprite != null && sprite.cropW() > 0 && sprite.cropH() > 0) {
                    int maxPieceSize = Math.max(6, Math.round(
                            cellSize * PieceThemeManager.getPieceScaleFactor(piece.getPieceType(), configScale)
                    ));
                    float scale = Math.min(
                            (float) maxPieceSize / sprite.cropW(),
                            (float) maxPieceSize / sprite.cropH()
                    );
                    int dw = Math.max(1, Math.round(sprite.cropW() * scale));
                    int dh = Math.max(1, Math.round(sprite.cropH() * scale));
                    int px = gridX + col * cellSize + (cellSize - dw) / 2;
                    int sy = gridY + row * cellSize + (cellSize - dh) / 2;
                    guiGraphics.blit(
                            sprite.location(),
                            px,
                            sy,
                            dw,
                            dh,
                            (float) sprite.cropX(),
                            (float) sprite.cropY(),
                            sprite.cropW(),
                            sprite.cropH(),
                            sprite.width(),
                            sprite.height()
                    );
                }
            }
        }
        RenderSystem.disableBlend();
    }
}