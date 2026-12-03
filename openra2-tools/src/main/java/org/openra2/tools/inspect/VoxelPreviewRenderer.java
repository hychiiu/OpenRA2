package org.openra2.tools.inspect;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.openra2.assets.io.Fixed16Floats;
import org.openra2.assets.pal.Palette;
import org.openra2.assets.vxl.HvaFile;
import org.openra2.assets.vxl.VoxelPlacement;
import org.openra2.assets.vxl.VxlFile;
import org.openra2.assets.vxl.VxlSection;
import org.openra2.assets.vxl.VxlVoxel;

/**
 * 把 VXL 体素投影成等距预览图。
 *
 * <p>每个实心体素都会按其网格坐标，经部件变换和可选的 HVA 帧变换得到世界坐标，再投影到 2D。这不是随便画一个包围盒：没有体素的格子不会出现在画面中，颜色来自给定调色盘的索引。
 */
public final class VoxelPreviewRenderer {

    /** 单个投影体素在画面上占用的像素边长。 */
    public static final int CELL_SIZE = 6;

    /** 画布边缘留白。 */
    public static final int PADDING = 8;

    /** 没有体素时写出的最小画布边长。 */
    public static final int EMPTY_CANVAS = 8;

    /** 禁止实例化。 */
    private VoxelPreviewRenderer() {}

    /**
     * 把模型在指定帧的体素投影写成 PNG。
     *
     * @param model 模型，不得为 {@code null}
     * @param palette 调色盘，不得为 {@code null}
     * @param animation 可选动画，不得为 {@code null}；为空时只使用部件尾部变换
     * @param frame 动画帧；无动画时忽略
     * @param output 输出 PNG，不得为 {@code null}
     * @throws NullPointerException 若任一引用参数为 {@code null}
     * @throws IllegalArgumentException 若帧越界或动画节数不足
     * @throws IOException 若写文件失败
     */
    public static void writePng(
            VxlFile model, Palette palette, Optional<HvaFile> animation, int frame, Path output)
            throws IOException {
        Objects.requireNonNull(output, "output");
        BufferedImage image = render(model, palette, animation, frame);
        Path parent = output.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        ImageIO.write(image, "png", output.toFile());
    }

    /**
     * 把模型在指定帧的体素投影成 ARGB 图像。
     *
     * @param model 模型，不得为 {@code null}
     * @param palette 调色盘，不得为 {@code null}
     * @param animation 可选动画，不得为 {@code null}
     * @param frame 动画帧；无动画时忽略
     * @return 图像，永不为 {@code null}
     * @throws NullPointerException 若任一引用参数为 {@code null}
     * @throws IllegalArgumentException 若帧越界或动画节数不足
     */
    public static BufferedImage render(
            VxlFile model, Palette palette, Optional<HvaFile> animation, int frame) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(palette, "palette");
        Objects.requireNonNull(animation, "animation");
        int voxelCount = model.voxelCount();
        if (voxelCount == 0) {
            return new BufferedImage(EMPTY_CANVAS, EMPTY_CANVAS, BufferedImage.TYPE_INT_ARGB);
        }
        float[] worldX = new float[voxelCount];
        float[] worldY = new float[voxelCount];
        float[] worldZ = new float[voxelCount];
        int[] colors = new int[voxelCount];
        int index = 0;
        for (int sectionIndex = 0; sectionIndex < model.sectionCount(); sectionIndex++) {
            VxlSection section = model.section(sectionIndex);
            for (VxlVoxel voxel : section.voxels()) {
                VoxelPlacement.Point point =
                        VoxelPlacement.worldPoint(
                                model,
                                animation,
                                frame,
                                sectionIndex,
                                voxel.x(),
                                voxel.y(),
                                voxel.z());
                worldX[index] = Fixed16Floats.toFloat(point.x());
                worldY[index] = Fixed16Floats.toFloat(point.y());
                worldZ[index] = Fixed16Floats.toFloat(point.z());
                colors[index] = argb(palette, voxel.colorIndex());
                index++;
            }
        }
        float[] screenX = new float[voxelCount];
        float[] screenY = new float[voxelCount];
        float[] depth = new float[voxelCount];
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < voxelCount; i++) {
            // 标准等距投影：X 向右、Y 向左下、Z 向上，使空间中相邻的体素落在不同像素上。
            screenX[i] = (worldX[i] - worldY[i]) * CELL_SIZE;
            screenY[i] = (worldX[i] + worldY[i]) * (CELL_SIZE / 2.0f) - worldZ[i] * CELL_SIZE;
            depth[i] = worldX[i] + worldY[i] + worldZ[i];
            minX = Math.min(minX, screenX[i]);
            minY = Math.min(minY, screenY[i]);
            maxX = Math.max(maxX, screenX[i]);
            maxY = Math.max(maxY, screenY[i]);
        }
        int width = Math.max(1, (int) Math.ceil(maxX - minX) + CELL_SIZE + PADDING * 2);
        int height = Math.max(1, (int) Math.ceil(maxY - minY) + CELL_SIZE + PADDING * 2);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        float[] depthBuffer = new float[width * height];
        Arrays.fill(depthBuffer, Float.NEGATIVE_INFINITY);
        for (int i = 0; i < voxelCount; i++) {
            int originX = Math.round(screenX[i] - minX) + PADDING;
            int originY = Math.round(screenY[i] - minY) + PADDING;
            blitVoxel(image, depthBuffer, originX, originY, depth[i], colors[i]);
        }
        return image;
    }

    /**
     * 把一个体素画成边长为 {@link #CELL_SIZE} 的实心方块，并用深度缓冲保留更靠近观察者的颜色。
     *
     * @param image 图像
     * @param depthBuffer 深度
     * @param originX 左上角 X
     * @param originY 左上角 Y
     * @param depth 深度，越大越靠近观察者
     * @param argb 颜色
     */
    private static void blitVoxel(
            BufferedImage image,
            float[] depthBuffer,
            int originX,
            int originY,
            float depth,
            int argb) {
        int width = image.getWidth();
        int height = image.getHeight();
        for (int y = 0; y < CELL_SIZE; y++) {
            int py = originY + y;
            if (py < 0 || py >= height) {
                continue;
            }
            for (int x = 0; x < CELL_SIZE; x++) {
                int px = originX + x;
                if (px < 0 || px >= width) {
                    continue;
                }
                int offset = py * width + px;
                if (depth >= depthBuffer[offset]) {
                    depthBuffer[offset] = depth;
                    image.setRGB(px, py, argb);
                }
            }
        }
    }

    /**
     * 把调色盘索引转为不透明 ARGB。索引 0 在体素中仍表示一种实色，预览不会把它当成透明。
     *
     * @param palette 调色盘
     * @param index 索引
     * @return ARGB
     */
    private static int argb(Palette palette, int index) {
        return 0xFF000000
                | (palette.red(index) << 16)
                | (palette.green(index) << 8)
                | palette.blue(index);
    }
}
