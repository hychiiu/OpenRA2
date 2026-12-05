package org.openra2.renderer.voxel;

import java.util.List;
import java.util.Objects;
import org.openra2.assets.shp.ShpFile;
import org.openra2.core.api.AssetId;

/** 一次体素投影结果：主体与阴影共享同一画布中心，使放入等距场景后能够对齐单元格中心。 */
public final class VoxelRaster {

    private final int width;
    private final int height;
    private final byte[] body;
    private final byte[] shadow;

    /**
     * 校验并保存光栅化画布。
     *
     * @param width 画布宽度，必须为正
     * @param height 画布高度，必须为正
     * @param body 主体像素，0 表示透明，不得为 {@code null}
     * @param shadow 阴影像素，0 表示透明，不得为 {@code null}
     * @throws NullPointerException 若任一像素数组为 {@code null}
     * @throws IllegalArgumentException 若尺寸不是正数或像素数组长度不匹配
     */
    public VoxelRaster(int width, int height, byte[] body, byte[] shadow) {
        Objects.requireNonNull(body, "body");
        Objects.requireNonNull(shadow, "shadow");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("画布尺寸必须为正: " + width + "x" + height);
        }
        int plane = width * height;
        if (body.length != plane || shadow.length != plane) {
            throw new IllegalArgumentException("像素长度必须为 " + plane);
        }
        this.width = width;
        this.height = height;
        this.body = body;
        this.shadow = shadow;
    }

    /**
     * 返回画布宽度。
     *
     * @return 宽度
     */
    public int width() {
        return width;
    }

    /**
     * 返回画布高度。
     *
     * @return 高度
     */
    public int height() {
        return height;
    }

    /**
     * 返回主体像素数组。
     *
     * @return 主体像素，永不为 {@code null}
     */
    public byte[] body() {
        return body;
    }

    /**
     * 返回阴影像素数组。
     *
     * @return 阴影像素，永不为 {@code null}
     */
    public byte[] shadow() {
        return shadow;
    }

    /**
     * 打包成两帧 SHP：第 0 帧为主体，第 1 帧为阴影。
     *
     * @param id 精灵标识，不得为 {@code null}
     * @return 打包后的 SHP，永不为 {@code null}
     * @throws NullPointerException 若 {@code id} 为 {@code null}
     */
    public ShpFile toSprite(AssetId id) {
        Objects.requireNonNull(id, "id");
        return ShpFile.ofFrames(id, width, height, List.of(body, shadow));
    }

    /**
     * 判断主体是否至少包含一个非透明像素。
     *
     * @return 若主体非空返回 {@code true}
     */
    public boolean hasBody() {
        for (int i = 0; i < body.length; i++) {
            if (body[i] != 0) {
                return true;
            }
        }
        return false;
    }
}
