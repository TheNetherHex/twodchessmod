package io.github.hex00.twodchessmod.client;

import com.github.bhlangonijr.chesslib.Piece;
import com.mojang.blaze3d.platform.NativeImage;
import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

public final class PieceTextures {
    public record SpriteInfo(ResourceLocation location, int width, int height) {
    }

    private static final Map<Piece, ResourceLocation> LOCATIONS = new EnumMap<>(Piece.class);
    private static final Map<Piece, SpriteInfo> SPRITES = new EnumMap<>(Piece.class);

    static {
        LOCATIONS.put(Piece.WHITE_PAWN, tex("w_pawn.png"));
        LOCATIONS.put(Piece.WHITE_KNIGHT, tex("w_knight.png"));
        LOCATIONS.put(Piece.WHITE_BISHOP, tex("w_bishop.png"));
        LOCATIONS.put(Piece.WHITE_ROOK, tex("w_rook.png"));
        LOCATIONS.put(Piece.WHITE_QUEEN, tex("w_queen.png"));
        LOCATIONS.put(Piece.WHITE_KING, tex("w_king.png"));

        LOCATIONS.put(Piece.BLACK_PAWN, tex("b_pawn.png"));
        LOCATIONS.put(Piece.BLACK_KNIGHT, tex("b_knight.png"));
        LOCATIONS.put(Piece.BLACK_BISHOP, tex("b_bishop.png"));
        LOCATIONS.put(Piece.BLACK_ROOK, tex("b_rook.png"));
        LOCATIONS.put(Piece.BLACK_QUEEN, tex("b_queen.png"));
        LOCATIONS.put(Piece.BLACK_KING, tex("b_king.png"));
    }

    private PieceTextures() {
    }

    private static ResourceLocation tex(String fileName) {
        return ResourceLocation.fromNamespaceAndPath(TwoDChessMod.MOD_ID, "textures/gui/" + fileName);
    }

    public static void reloadSizes() {
        ResourceManager resourceManager = Minecraft.getInstance().getResourceManager();
        for (Map.Entry<Piece, ResourceLocation> entry : LOCATIONS.entrySet()) {
            Piece piece = entry.getKey();
            ResourceLocation location = entry.getValue();
            int width = 1;
            int height = 1;

            Optional<Resource> resourceOpt = resourceManager.getResource(location);
            if (resourceOpt.isPresent()) {
                try (InputStream stream = resourceOpt.get().open();
                     NativeImage image = NativeImage.read(stream)) {
                    width = image.getWidth();
                    height = image.getHeight();
                } catch (Exception e) {
                    TwoDChessMod.LOGGER.warn("Failed to read texture dimensions for {}", location, e);
                }
            }

            SPRITES.put(piece, new SpriteInfo(location, width, height));
        }
    }

    public static SpriteInfo get(Piece piece) {
        if (SPRITES.isEmpty()) {
            reloadSizes();
        }
        return SPRITES.get(piece);
    }
}