package org.openra2.renderer.scene;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import javax.imageio.ImageIO;

/** 把 {@link ArgbImage} 写成 PNG 文件，供无窗口环境验收。 */
public final class ArgbPng {

    private ArgbPng() {}

    /**
     * 把画布写成 PNG。若父目录不存在则创建。
     *
     * @param image 画布，不得为 {@code null}
     * @param file 输出文件，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IOException 若创建目录或写文件失败
     */
    public static void write(ArgbImage image, Path file) throws IOException {
        Objects.requireNonNull(image, "image");
        Objects.requireNonNull(file, "file");
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        BufferedImage buffered =
                new BufferedImage(image.width(), image.height(), BufferedImage.TYPE_INT_ARGB);
        int[] pixels = image.pixelsCopy();
        buffered.setRGB(0, 0, image.width(), image.height(), pixels, 0, image.width());
        if (!ImageIO.write(buffered, "png", file.toFile())) {
            throw new IOException("当前 JDK 无法写出 PNG: " + file);
        }
    }
}
