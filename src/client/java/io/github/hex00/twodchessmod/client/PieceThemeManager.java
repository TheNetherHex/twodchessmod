package io.github.hex00.twodchessmod.client;

import com.github.bhlangonijr.chesslib.Piece;
import com.mojang.blaze3d.platform.NativeImage;
import io.github.hex00.twodchessmod.TwoDChessMod;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import com.github.bhlangonijr.chesslib.PieceType;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

public final class PieceThemeManager {
    public static final String DEFAULT_THEME_ID = "builtin:pixeltheme";

    public record PieceTheme(
            String id,
            boolean custom,
            String translationKey,
            String displayName,
            Map<Piece, PieceTextures.SpriteInfo> sprites
    ) {
        public Component getDisplayComponent() {
            if (custom) {
                return Component.translatable("config.twodchessmod.piece_theme_custom_suffix", displayName);
            }
            return Component.translatable(translationKey);
        }
    }

    private record PieceFileSpec(Piece piece, String stdName, String shortName, String key) {
    }

    private static final List<String> BUILTIN_THEMES = List.of(
            "pixeltheme",
            "pixeltheme2",
            "basetheme",
            "cardinaltheme",
            "frescatheme",
            "giocotheme",
            "kiwensuwitheme",
            "maestrotheme",
            "meridatheme",
            "papercuttheme",
            "rhosgfxtheme"
    );

    private static final List<PieceFileSpec> PIECE_SPECS = List.of(
            new PieceFileSpec(Piece.WHITE_PAWN, "w_pawn.png", "wP.png", "w_pawn"),
            new PieceFileSpec(Piece.WHITE_KNIGHT, "w_knight.png", "wN.png", "w_knight"),
            new PieceFileSpec(Piece.WHITE_BISHOP, "w_bishop.png", "wB.png", "w_bishop"),
            new PieceFileSpec(Piece.WHITE_ROOK, "w_rook.png", "wR.png", "w_rook"),
            new PieceFileSpec(Piece.WHITE_QUEEN, "w_queen.png", "wQ.png", "w_queen"),
            new PieceFileSpec(Piece.WHITE_KING, "w_king.png", "wK.png", "w_king"),
            new PieceFileSpec(Piece.BLACK_PAWN, "b_pawn.png", "bP.png", "b_pawn"),
            new PieceFileSpec(Piece.BLACK_KNIGHT, "b_knight.png", "bN.png", "b_knight"),
            new PieceFileSpec(Piece.BLACK_BISHOP, "b_bishop.png", "bB.png", "b_bishop"),
            new PieceFileSpec(Piece.BLACK_ROOK, "b_rook.png", "bR.png", "b_rook"),
            new PieceFileSpec(Piece.BLACK_QUEEN, "b_queen.png", "bQ.png", "b_queen"),
            new PieceFileSpec(Piece.BLACK_KING, "b_king.png", "bK.png", "b_king")
    );

    private static final Path CUSTOM_PIECES_DIR = FabricLoader.getInstance()
            .getConfigDir()
            .resolve(TwoDChessMod.MOD_ID)
            .resolve("pieces");

    private static final Map<String, PieceTheme> THEMES = new LinkedHashMap<>();
    private static final List<ResourceLocation> REGISTERED_CUSTOM_TEXTURES = new ArrayList<>();
    private static PieceTextures.SpriteInfo staticWhitePawn;
    private static boolean loaded = false;

    private PieceThemeManager() {
    }

    public static Path getCustomPiecesDir() {
        return CUSTOM_PIECES_DIR;
    }

    public static void ensureCustomDirAndReadme() {
        try {
            Files.createDirectories(CUSTOM_PIECES_DIR);
            Path readme = CUSTOM_PIECES_DIR.resolve("README.txt");
            if (!Files.exists(readme)) {
                String text = """
                        2D Chess Mod — Custom Piece Themes / Пользовательские темы фигур
                        ==================================================================

                        Create a subfolder here with your theme name and put 12 PNG files inside:
                        Создайте здесь подпапку с названием вашей темы и положите внутрь 12 PNG-файлов:

                          White / Белые:
                            w_pawn.png   (or wP.png)
                            w_knight.png (or wN.png)
                            w_bishop.png (or wB.png)
                            w_rook.png   (or wR.png)
                            w_queen.png  (or wQ.png)
                            w_king.png   (or wK.png)

                          Black / Чёрные:
                            b_pawn.png   (or bP.png)
                            b_knight.png (or bN.png)
                            b_bishop.png (or bB.png)
                            b_rook.png   (or bR.png)
                            b_queen.png  (or bQ.png)
                            b_king.png   (or bK.png)

                        Missing textures automatically fall back to pixeltheme.
                        Недостающие текстуры автоматически подставляются из pixeltheme.
                        """;
                Files.writeString(readme, text, StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            TwoDChessMod.LOGGER.warn("Failed to initialize custom pieces directory at {}", CUSTOM_PIECES_DIR, e);
        }
    }

    public static synchronized void ensureLoaded() {
        if (!loaded) {
            reload();
        }
    }

    public static synchronized void reload() {
        loaded = true;
        ensureCustomDirAndReadme();
        releaseCustomTextures();
        THEMES.clear();

        Minecraft mc = Minecraft.getInstance();
        ResourceManager resourceManager = mc.getResourceManager();
        TextureManager textureManager = mc.getTextureManager();

        Map<Piece, PieceTextures.SpriteInfo> fallbackSprites = loadBuiltinFolder(resourceManager, "pixeltheme");
        THEMES.put(DEFAULT_THEME_ID, new PieceTheme(
                DEFAULT_THEME_ID,
                false,
                "piece_theme.twodchessmod.pixeltheme",
                "pixeltheme",
                fallbackSprites
        ));

        for (String name : BUILTIN_THEMES) {
            if ("pixeltheme".equals(name)) {
                continue;
            }
            String id = "builtin:" + name;
            Map<Piece, PieceTextures.SpriteInfo> sprites = loadBuiltinFolder(resourceManager, name);
            fillMissingWithFallback(sprites, fallbackSprites);
            THEMES.put(id, new PieceTheme(
                    id,
                    false,
                    "piece_theme.twodchessmod." + name,
                    name,
                    sprites
            ));
        }

        staticWhitePawn = resolveStaticWhitePawn(resourceManager, fallbackSprites);
        scanCustomThemes(textureManager, fallbackSprites);
    }

    private static Map<Piece, PieceTextures.SpriteInfo> loadBuiltinFolder(ResourceManager resourceManager, String themeFolder) {
        Map<Piece, PieceTextures.SpriteInfo> map = new EnumMap<>(Piece.class);
        for (PieceFileSpec spec : PIECE_SPECS) {
            ResourceLocation loc = ResourceLocation.fromNamespaceAndPath(
                    TwoDChessMod.MOD_ID,
                    "textures/gui/" + themeFolder + "/" + spec.stdName()
            );
            Optional<Resource> resOpt = resourceManager.getResource(loc);
            if (resOpt.isEmpty() && "pixeltheme".equals(themeFolder)) {
                ResourceLocation legacyLoc = ResourceLocation.fromNamespaceAndPath(
                        TwoDChessMod.MOD_ID,
                        "textures/gui/" + spec.stdName()
                );
                resOpt = resourceManager.getResource(legacyLoc);
                if (resOpt.isPresent()) {
                    loc = legacyLoc;
                }
            }
            if (resOpt.isPresent()) {
                try (InputStream stream = resOpt.get().open();
                     NativeImage image = NativeImage.read(stream)) {
                    map.put(spec.piece(), createSpriteInfo(loc, image));
                } catch (Exception e) {
                    TwoDChessMod.LOGGER.warn("Failed to read built-in piece texture {}", loc, e);
                }
            }
        }
        return map;
    }

    private static PieceTextures.SpriteInfo resolveStaticWhitePawn(
            ResourceManager resourceManager,
            Map<Piece, PieceTextures.SpriteInfo> pixelThemeSprites
    ) {
        ResourceLocation staticLegacy = ResourceLocation.fromNamespaceAndPath(TwoDChessMod.MOD_ID, "textures/gui/w_pawn.png");
        Optional<Resource> resOpt = resourceManager.getResource(staticLegacy);
        if (resOpt.isPresent()) {
            try (InputStream stream = resOpt.get().open();
                 NativeImage image = NativeImage.read(stream)) {
                return createSpriteInfo(staticLegacy, image);
            } catch (Exception e) {
                TwoDChessMod.LOGGER.warn("Failed to read static white pawn {}", staticLegacy, e);
            }
        }
        return pixelThemeSprites.get(Piece.WHITE_PAWN);
    }

    private static void scanCustomThemes(
            TextureManager textureManager,
            Map<Piece, PieceTextures.SpriteInfo> fallbackSprites
    ) {
        if (!Files.isDirectory(CUSTOM_PIECES_DIR)) {
            return;
        }
        List<Path> subDirs;
        try (Stream<Path> stream = Files.list(CUSTOM_PIECES_DIR)) {
            subDirs = stream
                    .filter(Files::isDirectory)
                    .sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .toList();
        } catch (IOException e) {
            TwoDChessMod.LOGGER.warn("Failed to scan custom piece themes in {}", CUSTOM_PIECES_DIR, e);
            return;
        }

        int folderIndex = 0;
        for (Path dir : subDirs) {
            String folderName = dir.getFileName().toString();
            Map<String, Path> filesByLowerName = new HashMap<>();
            try (Stream<Path> files = Files.list(dir)) {
                files.filter(Files::isRegularFile).forEach(p ->
                        filesByLowerName.putIfAbsent(p.getFileName().toString().toLowerCase(Locale.ROOT), p)
                );
            } catch (IOException e) {
                TwoDChessMod.LOGGER.warn("Failed to list files in custom piece theme '{}'", folderName, e);
                continue;
            }

            Map<Piece, PieceTextures.SpriteInfo> sprites = new EnumMap<>(Piece.class);
            int validCount = 0;
            for (PieceFileSpec spec : PIECE_SPECS) {
                Path file = filesByLowerName.get(spec.stdName().toLowerCase(Locale.ROOT));
                if (file == null) {
                    file = filesByLowerName.get(spec.shortName().toLowerCase(Locale.ROOT));
                }
                if (file == null) {
                    continue;
                }
                try (InputStream in = Files.newInputStream(file)) {
                    NativeImage image = NativeImage.read(in);
                    int w = image.getWidth();
                    int h = image.getHeight();
                    if (w <= 0 || h <= 0) {
                        image.close();
                        TwoDChessMod.LOGGER.warn("Invalid image dimensions in custom theme '{}': {}", folderName, file.getFileName());
                        continue;
                    }
                    ResourceLocation texId = ResourceLocation.fromNamespaceAndPath(
                            TwoDChessMod.MOD_ID,
                            "custom_pieces/" + folderIndex + "_" + Integer.toHexString(folderName.hashCode()) + "/" + spec.key()
                    );
                    PieceTextures.SpriteInfo info = createSpriteInfo(texId, image);
                    DynamicTexture dynTex = new DynamicTexture(image);
                    textureManager.register(texId, dynTex);
                    REGISTERED_CUSTOM_TEXTURES.add(texId);
                    sprites.put(spec.piece(), info);
                    validCount++;
                } catch (Exception e) {
                    TwoDChessMod.LOGGER.warn("Failed to load custom piece texture '{}' in theme '{}'", file.getFileName(), folderName, e);
                }
            }

            if (validCount == 0) {
                continue;
            }
            if (validCount < PIECE_SPECS.size()) {
                TwoDChessMod.LOGGER.warn(
                        "Custom piece theme '{}' is missing {} texture(s); using pixeltheme fallback.",
                        folderName,
                        PIECE_SPECS.size() - validCount
                );
            }
            fillMissingWithFallback(sprites, fallbackSprites);
            String themeId = "custom:" + folderName;
            THEMES.put(themeId, new PieceTheme(themeId, true, "", folderName, sprites));
            folderIndex++;
        }
    }

    private static void fillMissingWithFallback(
            Map<Piece, PieceTextures.SpriteInfo> target,
            Map<Piece, PieceTextures.SpriteInfo> fallback
    ) {
        for (PieceFileSpec spec : PIECE_SPECS) {
            if (!target.containsKey(spec.piece())) {
                PieceTextures.SpriteInfo fb = fallback.get(spec.piece());
                if (fb != null) {
                    target.put(spec.piece(), fb);
                }
            }
        }
    }

    private static void releaseCustomTextures() {
        if (REGISTERED_CUSTOM_TEXTURES.isEmpty()) {
            return;
        }
        TextureManager tm = Minecraft.getInstance().getTextureManager();
        for (ResourceLocation loc : REGISTERED_CUSTOM_TEXTURES) {
            tm.release(loc);
        }
        REGISTERED_CUSTOM_TEXTURES.clear();
    }

    public static List<PieceTheme> getAllThemes() {
        ensureLoaded();
        return List.copyOf(THEMES.values());
    }

    public static PieceTheme resolveTheme(String themeId) {
        ensureLoaded();
        if (themeId != null) {
            PieceTheme found = THEMES.get(themeId);
            if (found != null) {
                return found;
            }
        }
        return THEMES.get(DEFAULT_THEME_ID);
    }

    public static PieceTextures.SpriteInfo getSprite(String themeId, Piece piece) {
        PieceTheme theme = resolveTheme(themeId);
        if (theme == null) {
            return null;
        }
        return theme.sprites().get(piece);
    }

    public static PieceTextures.SpriteInfo getCurrentSprite(Piece piece) {
        return getSprite(ChessConfig.get().getPieceThemeId(), piece);
    }

    public static PieceTextures.SpriteInfo getStaticWhitePawn() {
        ensureLoaded();
        return staticWhitePawn;
    }

    private static PieceTextures.SpriteInfo createSpriteInfo(ResourceLocation loc, NativeImage image) {
        int texW = image.getWidth();
        int texH = image.getHeight();
        int minX = texW;
        int minY = texH;
        int maxX = -1;
        int maxY = -1;

        for (int py = 0; py < texH; py++) {
            for (int px = 0; px < texW; px++) {
                int alpha = (image.getPixelRGBA(px, py) >>> 24) & 0xFF;
                if (alpha > 8) {
                    if (px < minX) minX = px;
                    if (py < minY) minY = py;
                    if (px > maxX) maxX = px;
                    if (py > maxY) maxY = py;
                }
            }
        }

        if (maxX < minX || maxY < minY) {
            return new PieceTextures.SpriteInfo(loc, texW, texH);
        }
        return new PieceTextures.SpriteInfo(loc, texW, texH, minX, minY, maxX - minX + 1, maxY - minY + 1);
    }

    public static float getPieceScaleFactor(PieceType type, float configPieceScale) {
        float base = switch (type) {
            case PAWN -> 0.66f;
            case KNIGHT, BISHOP, ROOK -> 0.74f;
            case QUEEN, KING -> 0.80f;
            default -> 0.74f;
        };
        return Math.min(0.95f, base * (configPieceScale / 0.80f));
    }
}