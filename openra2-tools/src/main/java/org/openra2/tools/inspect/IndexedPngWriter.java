package org.openra2.tools.inspect;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import javax.imageio.ImageIO;
import org.openra2.assets.pal.Palette;
import org.openra2.assets.shp.ShpSprite;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;

/**
 * 把调色盘索引图像写成 PNG，供人工检查合成或自有资源。
 *
 * <p>精灵与地形像素的索引 0 被写成全透明；调色盘色板预览则把每一项都写成不透明方块。
 */
public final class IndexedPngWriter {

    /** 调色盘预览中每个颜色方块的边长。 */
    public static final int SWATCH_SIZE = 16;

    private IndexedPngWriter() {}

    /**
     * 把一个精灵的全部帧写成 PNG，文件名为 {@code <前缀>_000.png} 这种零填充序号。
     *
     * @param sprite 精灵，不得为 {@code null}
     * @param palette 调色盘，不得为 {@code null}
     * @param outputDirectory 输出目录，不得为 {@code null}；不存在时会创建
     * @param filePrefix 文件名前缀，不得为 {@code null} 或空白
     * @return 写出的文件数量
     * @throws NullPointerException 若任一引用参数为 {@code null}
     * @throws IllegalArgumentException 若前缀为空白
     * @throws IOException 若创建目录或写文件失败
     */
    public static int writeShpFrames(
            ShpSprite sprite, Palette palette, Path outputDirectory, String filePrefix)
            throws IOException {
        Objects.requireNonNull(sprite, "sprite");
        Objects.requireNonNull(palette, "palette");
        Objects.requireNonNull(outputDirectory, "outputDirectory");
        Objects.requireNonNull(filePrefix, "filePrefix");
        if (filePrefix.isBlank()) {
            throw new IllegalArgumentException("文件名前缀不能为空白");
        }
        Files.createDirectories(outputDirectory);
        int written = 0;
        for (int frame = 0; frame < sprite.frameCount(); frame++) {
            int width = sprite.width(frame);
            int height = sprite.height(frame);
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int index = sprite.colorIndex(frame, x, y);
                    image.setRGB(x, y, index == 0 ? 0 : paletteArgb(palette, index));
                }
            }
            Path file =
                    outputDirectory.resolve(
                            filePrefix + "_" + String.format("%03d", frame) + ".png");
            writePng(image, file);
            written++;
        }
        return written;
    }

    /**
     * 把 TMP 模板中的每个非空图块写成 PNG，必要时把附加图形合成到包围盒中。
     *
     * @param tileset 模板，不得为 {@code null}
     * @param palette 调色盘，不得为 {@code null}
     * @param outputDirectory 输出目录，不得为 {@code null}
     * @param filePrefix 文件名前缀，不得为 {@code null} 或空白
     * @return 写出的文件数量
     * @throws NullPointerException 若任一引用参数为 {@code null}
     * @throws IllegalArgumentException 若前缀为空白
     * @throws IOException 若创建目录或写文件失败
     */
    public static int writeTmpTiles(
            TmpFile tileset, Palette palette, Path outputDirectory, String filePrefix)
            throws IOException {
        Objects.requireNonNull(tileset, "tileset");
        Objects.requireNonNull(palette, "palette");
        Objects.requireNonNull(outputDirectory, "outputDirectory");
        Objects.requireNonNull(filePrefix, "filePrefix");
        if (filePrefix.isBlank()) {
            throw new IllegalArgumentException("文件名前缀不能为空白");
        }
        Files.createDirectories(outputDirectory);
        int written = 0;
        for (TmpTile tile : tileset.tiles()) {
            BufferedImage image = renderTile(tile, palette);
            Path file =
                    outputDirectory.resolve(
                            filePrefix + "_" + tile.column() + "_" + tile.row() + ".png");
            writePng(image, file);
            written++;
        }
        return written;
    }

    /**
     * 把 256 色调色盘写成 16×16 方块组成的色板 PNG。
     *
     * @param palette 调色盘，不得为 {@code null}
     * @param outputFile 输出文件，不得为 {@code null}；父目录不存在时会创建
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IOException 若创建目录或写文件失败
     */
    public static void writePaletteSwatch(Palette palette, Path outputFile) throws IOException {
        Objects.requireNonNull(palette, "palette");
        Objects.requireNonNull(outputFile, "outputFile");
        BufferedImage image =
                new BufferedImage(16 * SWATCH_SIZE, 16 * SWATCH_SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int index = 0; index < Palette.SIZE; index++) {
            int originX = (index % 16) * SWATCH_SIZE;
            int originY = (index / 16) * SWATCH_SIZE;
            int argb = paletteArgb(palette, index);
            for (int y = 0; y < SWATCH_SIZE; y++) {
                for (int x = 0; x < SWATCH_SIZE; x++) {
                    image.setRGB(originX + x, originY + y, argb);
                }
            }
        }
        writePng(image, outputFile);
    }

    /**
     * 把单个图块渲染到恰好包住单元格与附加图形的图像上。
     *
     * @param tile 图块
     * @param palette 调色盘
     * @return 图像
     */
    private static BufferedImage renderTile(TmpTile tile, Palette palette) {
        int minX = 0;
        int minY = 0;
        int maxX = tile.width();
        int maxY = tile.height();
        if (tile.hasExtraGraphics()) {
            minX = Math.min(minX, tile.extraX());
            minY = Math.min(minY, tile.extraY());
            maxX = Math.max(maxX, tile.extraX() + tile.extraWidth());
            maxY = Math.max(maxY, tile.extraY() + tile.extraHeight());
        }
        int width = maxX - minX;
        int height = maxY - minY;
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < tile.height(); y++) {
            for (int x = 0; x < tile.width(); x++) {
                int index = tile.colorIndex(x, y);
                if (index == 0) {
                    continue;
                }
                image.setRGB(x - minX, y - minY, paletteArgb(palette, index));
            }
        }
        if (tile.hasExtraGraphics()) {
            for (int y = 0; y < tile.extraHeight(); y++) {
                for (int x = 0; x < tile.extraWidth(); x++) {
                    int index = tile.extraColorIndex(x, y);
                    if (index == 0) {
                        continue;
                    }
                    image.setRGB(
                            tile.extraX() + x - minX,
                            tile.extraY() + y - minY,
                            paletteArgb(palette, index));
                }
            }
        }
        return image;
    }

    /**
     * 把调色盘项转为不透明 ARGB。
     *
     * @param palette 调色盘
     * @param index 下标
     * @return 颜色
     */
    private static int paletteArgb(Palette palette, int index) {
        return 0xFF000000
                | (palette.red(index) << 16)
                | (palette.green(index) << 8)
                | palette.blue(index);
    }

    /**
     * 把图像写成 PNG。
     *
     * @param image 图像
     * @param file 目标文件
     * @throws IOException 若写文件失败
     */
    private static void writePng(BufferedImage image, Path file) throws IOException {
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        if (!ImageIO.write(image, "png", file.toFile())) {
            throw new IOException("当前 JDK 无法写出 PNG: " + file);
        }
    }
}
