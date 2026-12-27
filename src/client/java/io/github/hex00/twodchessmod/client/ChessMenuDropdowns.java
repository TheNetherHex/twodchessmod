package io.github.hex00.twodchessmod.client;

import com.github.bhlangonijr.chesslib.Side;
import io.github.hex00.twodchessmod.chess.TimeControl;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class ChessMenuDropdowns {
    public enum DropdownKind {
        NONE,
        MODE,
        DIFFICULTY,
        COLOR,
        TIME_CONTROL
    }

    public interface Actions {
        Button getAnchorButton(DropdownKind kind);
        void onSelectMode(ChessGameState.GameMode mode);
        void onSelectDifficulty(BotDifficulty difficulty);
        void onSelectColor(Side side);
        void onSelectTimeControl(TimeControl timeControl);
    }

    private record TimeGridSlot(int x, int y, int w, int h, TimeControl timeControl) {
    }

    private static final TimeControl.TimeCategory[] TIME_GRID_CATEGORIES = {
            TimeControl.TimeCategory.BULLET,
            TimeControl.TimeCategory.BLITZ,
            TimeControl.TimeCategory.RAPID
    };

    private DropdownKind openDropdown = DropdownKind.NONE;
    private DropdownKind suppressedDropdown = DropdownKind.NONE;
    private boolean suppressHoverAfterSelect = false;
    private int suppressHoverAtX = -1;
    private int suppressHoverAtY = -1;

    private int[] cachedGridDims;
    private List<TimeGridSlot> cachedGridSlots;
    private int cachedDropX, cachedDropY, cachedDropW, cachedDropH;
    private int cachedAnchorX = -1, cachedAnchorY = -1, cachedAnchorW = -1, cachedScreenW = -1, cachedScreenH = -1;

    public void close() {
        this.openDropdown = DropdownKind.NONE;
        this.suppressedDropdown = DropdownKind.NONE;
    }

    public boolean isOpen() {
        return this.openDropdown != DropdownKind.NONE;
    }

    public DropdownKind getOpenKind() {
        return this.openDropdown;
    }

    public void toggleFromButton(DropdownKind kind) {
        if (this.openDropdown == kind) {
            this.openDropdown = DropdownKind.NONE;
            this.suppressedDropdown = kind;
        } else {
            this.openDropdown = kind;
            this.suppressedDropdown = DropdownKind.NONE;
        }
    }

    public boolean isMouseOverOpenDropdown(
            double mouseX, double mouseY,
            Font font, int screenW, int screenH,
            Actions actions
    ) {
        if (this.openDropdown == DropdownKind.NONE) {
            return false;
        }
        int[] drop = getDropdownBounds(this.openDropdown, font, screenW, screenH, actions);
        return mouseX >= drop[0] && mouseX < drop[0] + drop[2]
                && mouseY >= drop[1] && mouseY < drop[1] + drop[3];
    }

    public void updateHover(
            boolean menuOpen,
            boolean modalOpen,
            int mouseX, int mouseY,
            Font font, int screenW, int screenH,
            Actions actions
    ) {
        if (!menuOpen || modalOpen) {
            close();
            this.suppressHoverAfterSelect = false;
            return;
        }

        if (this.suppressHoverAfterSelect) {
            if (Math.abs(mouseX - this.suppressHoverAtX) <= 2 && Math.abs(mouseY - this.suppressHoverAtY) <= 2) {
                return;
            }
            this.suppressHoverAfterSelect = false;
        }

        if (this.openDropdown != DropdownKind.NONE) {
            if (isMouseOverOpenDropdown(mouseX, mouseY, font, screenW, screenH, actions)) {
                return;
            }
            Button currentAnchor = actions.getAnchorButton(this.openDropdown);
            if (currentAnchor != null && currentAnchor.visible && currentAnchor.active
                    && mouseX >= currentAnchor.getX() && mouseX < currentAnchor.getX() + currentAnchor.getWidth()
                    && mouseY >= currentAnchor.getY() && mouseY < currentAnchor.getY() + currentAnchor.getHeight()) {
                if (this.openDropdown != this.suppressedDropdown) {
                    return;
                }
            }
        }

        DropdownKind hoveredBtn = DropdownKind.NONE;
        DropdownKind[] order = {DropdownKind.MODE, DropdownKind.DIFFICULTY, DropdownKind.COLOR, DropdownKind.TIME_CONTROL};
        for (DropdownKind kind : order) {
            Button btn = actions.getAnchorButton(kind);
            if (btn != null && btn.visible && btn.active
                    && mouseX >= btn.getX() && mouseX < btn.getX() + btn.getWidth()
                    && mouseY >= btn.getY() && mouseY < btn.getY() + btn.getHeight()) {
                hoveredBtn = kind;
                break;
            }
        }

        if (hoveredBtn != DropdownKind.NONE) {
            if (hoveredBtn != this.suppressedDropdown) {
                this.openDropdown = hoveredBtn;
                this.suppressedDropdown = DropdownKind.NONE;
            }
            return;
        }

        this.suppressedDropdown = DropdownKind.NONE;
        this.openDropdown = DropdownKind.NONE;
    }

    public void handleClick(
            double mouseX, double mouseY,
            Font font, int screenW, int screenH,
            Actions actions
    ) {
        DropdownKind kind = this.openDropdown;
        if (kind == DropdownKind.TIME_CONTROL) {
            handleTimeControlGridClick(mouseX, mouseY, font, screenW, screenH, actions);
            return;
        }
        int[] drop = getDropdownBounds(kind, font, screenW, screenH, actions);
        int idx = (int) ((mouseY - (drop[1] + drop[5])) / drop[4]);
        int count = getDropdownItemCount(kind);

        this.openDropdown = DropdownKind.NONE;
        this.suppressHoverAfterSelect = true;
        this.suppressHoverAtX = (int) mouseX;
        this.suppressHoverAtY = (int) mouseY;
        if (idx < 0 || idx >= count) {
            return;
        }

        switch (kind) {
            case MODE -> actions.onSelectMode(ChessGameState.GameMode.values()[idx]);
            case DIFFICULTY -> actions.onSelectDifficulty(BotDifficulty.values()[idx]);
            case COLOR -> actions.onSelectColor(idx == 0 ? Side.WHITE : Side.BLACK);
            default -> {
            }
        }
    }

    public void render(
            GuiGraphics guiGraphics,
            Font font,
            ChessGameState gameState,
            int screenW, int screenH,
            int mouseX, int mouseY,
            Actions actions
    ) {
        if (this.openDropdown == DropdownKind.NONE) {
            return;
        }
        if (this.openDropdown == DropdownKind.TIME_CONTROL) {
            renderTimeControlGrid(guiGraphics, font, gameState, screenW, screenH, mouseX, mouseY, actions);
            return;
        }

        DropdownKind kind = this.openDropdown;
        int[] drop = getDropdownBounds(kind, font, screenW, screenH, actions);
        int dx = drop[0], dy = drop[1], dw = drop[2], dh = drop[3], itemH = drop[4], pad = drop[5];
        int count = getDropdownItemCount(kind);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0f, 0.0f, 300.0f);

        guiGraphics.fill(dx - 1, dy - 1, dx + dw + 1, dy + dh + 1, ChessScreen.COLOR_ACTIVE_BORDER);
        guiGraphics.fill(dx, dy, dx + dw, dy + dh, 0xFA1E1D1A);

        for (int i = 0; i < count; i++) {
            int iy = dy + pad + i * itemH;
            boolean hovered = mouseX >= dx && mouseX < dx + dw && mouseY >= iy && mouseY < iy + itemH;
            boolean selected = isDropdownItemSelected(kind, i, gameState);

            if (selected) {
                guiGraphics.fill(dx + 1, iy, dx + dw - 1, iy + itemH, hovered ? 0xFF33472B : 0xFF283822);
                guiGraphics.fill(dx + 1, iy, dx + 3, iy + itemH, ChessScreen.COLOR_ACTIVE_BORDER);
            } else if (hovered) {
                guiGraphics.fill(dx + 1, iy, dx + dw - 1, iy + itemH, 0xFF383632);
            }

            int textY = iy + (itemH - font.lineHeight) / 2 + 1;
            if (kind == DropdownKind.DIFFICULTY) {
                BotDifficulty diff = BotDifficulty.values()[i];
                String elo = diff.getEloLabel();
                int eloW = font.width(elo);
                guiGraphics.drawString(font, Component.translatable(diff.getTranslationKey()), dx + 6, textY,
                        selected ? 0xFFE6FFD2 : ChessScreen.COLOR_INFO, false);
                guiGraphics.drawString(font, elo, dx + dw - eloW - 5, textY,
                        selected ? 0xFF9CE359 : ChessScreen.COLOR_MUTED, false);
            } else {
                Component label = getDropdownItemLabel(kind, i);
                guiGraphics.drawString(font, label, dx + 6, textY, selected ? 0xFFE6FFD2 : ChessScreen.COLOR_INFO, false);
            }
        }

        guiGraphics.pose().popPose();
    }

    private int[] getDropdownBounds(DropdownKind kind, Font font, int screenW, int screenH, Actions actions) {
        Button anchor = actions.getAnchorButton(kind);
        if (anchor == null) {
            return new int[]{0, 0, 0, 0, 14, 2};
        }
        if (kind == DropdownKind.TIME_CONTROL) {
            ensureTimeGridCache(font, screenW, screenH, actions);
            return new int[]{this.cachedDropX, this.cachedDropY, this.cachedDropW, this.cachedDropH, 0, 0};
        }

        int itemH = 14;
        int pad = 2;
        int count = getDropdownItemCount(kind);
        int maxW = anchor.getWidth();

        switch (kind) {
            case MODE -> {
                for (ChessGameState.GameMode m : ChessGameState.GameMode.values()) {
                    maxW = Math.max(maxW, font.width(getModeOptionLabel(m)) + 16);
                }
            }
            case DIFFICULTY -> {
                for (BotDifficulty d : BotDifficulty.values()) {
                    int w = font.width(Component.translatable(d.getTranslationKey()))
                            + font.width(d.getEloLabel()) + 22;
                    maxW = Math.max(maxW, w);
                }
            }
            case COLOR -> {
                maxW = Math.max(maxW, font.width(Component.translatable("gui.twodchessmod.option_white")) + 16);
                maxW = Math.max(maxW, font.width(Component.translatable("gui.twodchessmod.option_black")) + 16);
            }
            default -> {
            }
        }

        int dropW = Math.min(screenW - 8, maxW);
        int rightX = anchor.getX() + anchor.getWidth();
        int dropX = (rightX + dropW <= screenW - 4) ? rightX : Math.max(4, screenW - dropW - 4);
        int dropH = count * itemH + pad * 2;
        int dropY = Math.max(4, Math.min(anchor.getY(), screenH - dropH - 4));
        return new int[]{dropX, dropY, dropW, dropH, itemH, pad};
    }

    private int getDropdownItemCount(DropdownKind kind) {
        return switch (kind) {
            case MODE -> ChessGameState.GameMode.values().length;
            case DIFFICULTY -> BotDifficulty.values().length;
            case COLOR -> 2;
            case TIME_CONTROL -> TimeControl.values().length;
            case NONE -> 0;
        };
    }

    private static boolean isDropdownItemSelected(DropdownKind kind, int idx, ChessGameState gameState) {
        return switch (kind) {
            case MODE -> ChessGameState.GameMode.values()[idx] == gameState.getMode();
            case DIFFICULTY -> BotDifficulty.values()[idx] == gameState.getDifficulty();
            case COLOR -> ((idx == 0) ? Side.WHITE : Side.BLACK) == gameState.getHumanSide();
            default -> false;
        };
    }

    private static Component getDropdownItemLabel(DropdownKind kind, int idx) {
        return switch (kind) {
            case MODE -> getModeOptionLabel(ChessGameState.GameMode.values()[idx]);
            case COLOR -> Component.translatable(idx == 0 ? "gui.twodchessmod.option_white" : "gui.twodchessmod.option_black");
            default -> Component.empty();
        };
    }

    private static Component getModeOptionLabel(ChessGameState.GameMode mode) {
        return Component.translatable(switch (mode) {
            case VS_BOT -> "gui.twodchessmod.option_mode_bot";
            case LOCAL -> "gui.twodchessmod.option_mode_local";
            case ONLINE -> "gui.twodchessmod.option_mode_online";
        });
    }

    private boolean ensureTimeGridCache(Font font, int screenW, int screenH, Actions actions) {
        Button anchor = actions.getAnchorButton(DropdownKind.TIME_CONTROL);
        if (anchor == null) {
            return false;
        }
        if (this.cachedGridSlots == null
                || anchor.getX() != this.cachedAnchorX
                || anchor.getY() != this.cachedAnchorY
                || anchor.getWidth() != this.cachedAnchorW
                || screenW != this.cachedScreenW
                || screenH != this.cachedScreenH) {
            int[] dims = getTimeControlGridDimensions(font);
            int dw = Math.min(screenW - 8, dims[0]);
            int dh = dims[1];
            int rightX = anchor.getX() + anchor.getWidth();
            int dropX = (rightX + dw <= screenW - 4) ? rightX : Math.max(4, screenW - dw - 4);
            int dropY = Math.max(4, Math.min(anchor.getY(), screenH - dh - 4));

            this.cachedGridDims = dims;
            this.cachedDropX = dropX;
            this.cachedDropY = dropY;
            this.cachedDropW = dw;
            this.cachedDropH = dh;
            this.cachedGridSlots = buildTimeGridSlots(dropX, dropY, dims);
            this.cachedAnchorX = anchor.getX();
            this.cachedAnchorY = anchor.getY();
            this.cachedAnchorW = anchor.getWidth();
            this.cachedScreenW = screenW;
            this.cachedScreenH = screenH;
        }
        return true;
    }

    private int[] getTimeControlGridDimensions(Font font) {
        int pad = 6;
        int cols = 3;
        int cellGapX = 4;
        int cellGapY = 3;
        int btnH = 15;
        int headerH = font.lineHeight + 3;
        int catGap = 5;

        int maxCellW = 34;
        for (TimeControl tc : TimeControl.values()) {
            if (tc.isTimed()) {
                maxCellW = Math.max(maxCellW, font.width(Component.translatable(tc.getTranslationKey())) + 10);
            }
        }

        int minCatW = 0;
        for (TimeControl.TimeCategory cat : TIME_GRID_CATEGORIES) {
            minCatW = Math.max(minCatW, font.width(Component.translatable(cat.getTranslationKey())) + 6);
        }
        int unlimW = font.width(Component.translatable(TimeControl.UNLIMITED.getTranslationKey())) + 16;

        int gridInnerW = Math.max(cols * maxCellW + (cols - 1) * cellGapX, Math.max(minCatW, unlimW));
        int cellW = (gridInnerW - (cols - 1) * cellGapX) / cols;
        int actualInnerW = cols * cellW + (cols - 1) * cellGapX;
        int dw = pad * 2 + actualInnerW;

        int dh = pad * 2;
        for (int i = 0; i < TIME_GRID_CATEGORIES.length; i++) {
            int count = TimeControl.byCategory(TIME_GRID_CATEGORIES[i]).size();
            int rows = (count + cols - 1) / cols;
            dh += headerH + rows * btnH + Math.max(0, rows - 1) * cellGapY;
            if (i < TIME_GRID_CATEGORIES.length - 1) {
                dh += catGap;
            }
        }
        dh += catGap + btnH;

        return new int[]{dw, dh, pad, cols, cellW, btnH, cellGapX, cellGapY, headerH, catGap, actualInnerW};
    }

    private List<TimeGridSlot> buildTimeGridSlots(int dx, int dy, int[] dims) {
        int pad = dims[2], cols = dims[3], cellW = dims[4], btnH = dims[5];
        int cellGapX = dims[6], cellGapY = dims[7], headerH = dims[8], catGap = dims[9], innerW = dims[10];

        List<TimeGridSlot> slots = new ArrayList<>(TimeControl.values().length);
        int curY = dy + pad;
        for (int c = 0; c < TIME_GRID_CATEGORIES.length; c++) {
            curY += headerH;
            List<TimeControl> list = TimeControl.byCategory(TIME_GRID_CATEGORIES[c]);
            int rows = (list.size() + cols - 1) / cols;
            for (int r = 0; r < rows; r++) {
                int rowStart = r * cols;
                int rowCount = Math.min(cols, list.size() - rowStart);
                int rowW = rowCount * cellW + Math.max(0, rowCount - 1) * cellGapX;
                int rowStartX = dx + pad + (innerW - rowW) / 2;
                int sy = curY + r * (btnH + cellGapY);
                for (int col = 0; col < rowCount; col++) {
                    slots.add(new TimeGridSlot(rowStartX + col * (cellW + cellGapX), sy, cellW, btnH, list.get(rowStart + col)));
                }
            }
            curY += rows * btnH + Math.max(0, rows - 1) * cellGapY;
            if (c < TIME_GRID_CATEGORIES.length - 1) {
                curY += catGap;
            }
        }
        curY += catGap;
        slots.add(new TimeGridSlot(dx + pad, curY, innerW, btnH, TimeControl.UNLIMITED));
        return slots;
    }

    private void handleTimeControlGridClick(
            double mouseX, double mouseY,
            Font font, int screenW, int screenH,
            Actions actions
    ) {
        TimeControl chosen = null;
        if (ensureTimeGridCache(font, screenW, screenH, actions)) {
            for (TimeGridSlot slot : this.cachedGridSlots) {
                if (mouseX >= slot.x() && mouseX < slot.x() + slot.w()
                        && mouseY >= slot.y() && mouseY < slot.y() + slot.h()) {
                    chosen = slot.timeControl();
                    break;
                }
            }
        }

        this.openDropdown = DropdownKind.NONE;
        this.suppressHoverAfterSelect = true;
        this.suppressHoverAtX = (int) mouseX;
        this.suppressHoverAtY = (int) mouseY;

        if (chosen != null) {
            actions.onSelectTimeControl(chosen);
        }
    }

    private void renderTimeControlGrid(
            GuiGraphics guiGraphics,
            Font font,
            ChessGameState gameState,
            int screenW, int screenH,
            int mouseX, int mouseY,
            Actions actions
    ) {
        if (!ensureTimeGridCache(font, screenW, screenH, actions)) {
            return;
        }
        int[] dims = this.cachedGridDims;
        int dx = this.cachedDropX, dy = this.cachedDropY, dw = this.cachedDropW, dh = this.cachedDropH;
        int pad = dims[2], cols = dims[3], btnH = dims[5], cellGapY = dims[7], headerH = dims[8], catGap = dims[9], innerW = dims[10];

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0f, 0.0f, 300.0f);

        guiGraphics.fill(dx - 1, dy - 1, dx + dw + 1, dy + dh + 1, ChessScreen.COLOR_PANEL_BORDER);
        guiGraphics.fill(dx, dy, dx + dw, dy + dh, 0xFA1E1D1A);

        int curY = dy + pad;
        for (int c = 0; c < TIME_GRID_CATEGORIES.length; c++) {
            TimeControl.TimeCategory cat = TIME_GRID_CATEGORIES[c];
            Component catTitle = Component.translatable(cat.getTranslationKey());
            guiGraphics.drawString(
                    font,
                    catTitle,
                    dx + pad + (innerW - font.width(catTitle)) / 2,
                    curY + 1,
                    ChessScreen.COLOR_MUTED,
                    false
            );
            curY += headerH;
            int rows = (TimeControl.byCategory(cat).size() + cols - 1) / cols;
            curY += rows * btnH + Math.max(0, rows - 1) * cellGapY;
            if (c < TIME_GRID_CATEGORIES.length - 1) {
                curY += catGap;
            }
        }

        TimeControl current = gameState.getSelectedTimeControl();
        for (TimeGridSlot slot : this.cachedGridSlots) {
            boolean hovered = mouseX >= slot.x() && mouseX < slot.x() + slot.w()
                    && mouseY >= slot.y() && mouseY < slot.y() + slot.h();
            boolean selected = slot.timeControl() == current;

            int borderCol = selected ? ChessScreen.COLOR_ACTIVE_BORDER : (hovered ? 0xFF706D66 : ChessScreen.COLOR_PANEL_BORDER);
            int bgCol = selected ? (hovered ? 0xFF2F4529 : 0xFF263821) : (hovered ? 0xFF383632 : 0xFF282724);

            guiGraphics.fill(slot.x(), slot.y(), slot.x() + slot.w(), slot.y() + slot.h(), borderCol);
            guiGraphics.fill(slot.x() + 1, slot.y() + 1, slot.x() + slot.w() - 1, slot.y() + slot.h() - 1, bgCol);

            int textY = slot.y() + (slot.h() - font.lineHeight) / 2 + 1;
            int textCol = selected ? 0xFFE6FFD2 : (hovered ? 0xFFFFFFFF : ChessScreen.COLOR_INFO);
            guiGraphics.drawCenteredString(
                    font,
                    Component.translatable(slot.timeControl().getTranslationKey()),
                    slot.x() + slot.w() / 2,
                    textY,
                    textCol
            );
        }

        guiGraphics.pose().popPose();
    }
}