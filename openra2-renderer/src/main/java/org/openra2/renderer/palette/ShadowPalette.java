package org.openra2.renderer.palette;

import org.openra2.assets.pal.PalFile;
import org.openra2.assets.pal.Palette;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

/**
 * 地面投影阴影所用的调色盘标识与占位调色盘工厂。
 *
 * <p>体素与 SHP 的阴影帧均为索引遮罩；软件与 Vulkan 渲染后端在遇到 {@link #ID} 时将目标像素的 RGB 各通道减半，实现一致的 50% 暗化叠画。
 */
public final class ShadowPalette {

    /** 阴影调色盘逻辑标识，供放置项、精灵批与渲染后端共用。 */
    public static final AssetId ID = AssetId.of(AssetKind.PAL, "openra2-shadow.pal");

    /** 禁止实例化。 */
    private ShadowPalette() {}

    /**
     * 构造一份占位阴影调色盘，供需要按 {@link #ID} 注册资源表的场景构建器使用。
     *
     * @return 256 色阴影占位调色盘，永不为 {@code null}
     */
    public static PalFile create() {
        int[] reds = new int[Palette.SIZE];
        int[] greens = new int[Palette.SIZE];
        int[] blues = new int[Palette.SIZE];
        for (int i = 1; i < Palette.SIZE; i++) {
            reds[i] = 0x18;
            greens[i] = 0x18;
            blues[i] = 0x20;
        }
        return PalFile.ofRgb(ID, reds, greens, blues);
    }
}
