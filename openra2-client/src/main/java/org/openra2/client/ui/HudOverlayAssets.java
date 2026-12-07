package org.openra2.client.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.scene.MemorySceneAssets;

/**
 * 战术 HUD 叠加层调色盘与矩形分片条精灵资源（选框角标、血条、框选框、命令标记与攻击瞄准准星）。
 *
 * <p>完全使用纯程序生成的调色盘与单色条片 SHP，不依赖原版美术，可在合成沙盒与零售官方地图双通道共用。
 */
public final class HudOverlayAssets {

    /** HUD 专用调色盘标识。 */
    public static final AssetId PALETTE_ID = AssetId.of(AssetKind.PAL, "openra2-hud.pal");

    /** 1×1 像素块。 */
    public static final AssetId PIXEL_ID = AssetId.of(AssetKind.SHP, "openra2-hud-pixel.shp");

    /** 8×1 水平短条。 */
    public static final AssetId HBAR8_ID = AssetId.of(AssetKind.SHP, "openra2-hud-hbar8.shp");

    /** 1×8 垂直短条。 */
    public static final AssetId VBAR8_ID = AssetId.of(AssetKind.SHP, "openra2-hud-vbar8.shp");

    /** 64×1 水平长条。 */
    public static final AssetId HBAR64_ID = AssetId.of(AssetKind.SHP, "openra2-hud-hbar64.shp");

    /** 1×64 垂直长条。 */
    public static final AssetId VBAR64_ID = AssetId.of(AssetKind.SHP, "openra2-hud-vbar64.shp");

    /** 白色帧（友方选中角标）。 */
    public static final int FRAME_WHITE = 0;

    /** 绿色帧（高生命值与移动标记）。 */
    public static final int FRAME_GREEN = 1;

    /** 黄色帧（中等生命值）。 */
    public static final int FRAME_YELLOW = 2;

    /** 红色帧（低生命值、敌方角标与攻击标记）。 */
    public static final int FRAME_RED = 3;

    /** 深色帧（血条底框）。 */
    public static final int FRAME_DARK = 4;

    /** 浅蓝绿框选帧（鼠标拖拽框选）。 */
    public static final int FRAME_MARQUEE = 5;

    /** 琥珀色帧（攻击移动模式）。 */
    public static final int FRAME_AMBER = 6;

    /** 天蓝色帧（警戒/停止标记）。 */
    public static final int FRAME_SKY = 7;

    /** 淡青悬停微标帧。 */
    public static final int FRAME_HOVER = 8;

    /** 纯黑帧（地图 {@code LocalSize} 可视区之外的世界视口遮罩）。 */
    public static final int FRAME_BLACK = 9;

    private static final int FRAME_COUNT = 10;

    /** 禁止实例化。 */
    private HudOverlayAssets() {}

    /**
     * 幂等地将 HUD 调色盘与分片条精灵注册到场景资产构建器中。
     *
     * @param builder 场景资产构建器，不得为 {@code null}
     * @throws NullPointerException 若 {@code builder} 为 {@code null}
     */
    public static void register(MemorySceneAssets.Builder builder) {
        Objects.requireNonNull(builder, "builder");
        if (builder.hasSprite(PIXEL_ID)) {
            return;
        }
        builder.addPalette(palette())
                .addSprite(solidBar(PIXEL_ID, 1, 1))
                .addSprite(solidBar(HBAR8_ID, 8, 1))
                .addSprite(solidBar(VBAR8_ID, 1, 8))
                .addSprite(solidBar(HBAR64_ID, 64, 1))
                .addSprite(solidBar(VBAR64_ID, 1, 64));
    }

    /** 构造 HUD 调色盘，下标 1..9 一一对应 {@code FRAME_*}。 */
    private static PalFile palette() {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        setRgb(reds, greens, blues, FRAME_WHITE + 1, 0xFF, 0xFF, 0xFF);
        setRgb(reds, greens, blues, FRAME_GREEN + 1, 0x38, 0xE0, 0x48);
        setRgb(reds, greens, blues, FRAME_YELLOW + 1, 0xF4, 0xD0, 0x3F);
        setRgb(reds, greens, blues, FRAME_RED + 1, 0xE0, 0x30, 0x30);
        setRgb(reds, greens, blues, FRAME_DARK + 1, 0x12, 0x16, 0x20);
        setRgb(reds, greens, blues, FRAME_MARQUEE + 1, 0xA8, 0xF0, 0xFF);
        setRgb(reds, greens, blues, FRAME_AMBER + 1, 0xFF, 0x9E, 0x2C);
        setRgb(reds, greens, blues, FRAME_SKY + 1, 0x5D, 0xC8, 0xFF);
        setRgb(reds, greens, blues, FRAME_HOVER + 1, 0xC8, 0xE6, 0xFF);
        setRgb(reds, greens, blues, FRAME_BLACK + 1, 0x00, 0x00, 0x00);
        return PalFile.ofRgb(PALETTE_ID, reds, greens, blues);
    }

    /** 生成每种颜色一帧的实心矩形条精灵。 */
    private static ShpFile solidBar(AssetId id, int width, int height) {
        List<byte[]> frames = new ArrayList<>(FRAME_COUNT);
        int size = width * height;
        for (int frame = 0; frame < FRAME_COUNT; frame++) {
            byte colorIndex = (byte) (frame + 1);
            byte[] pixels = new byte[size];
            for (int i = 0; i < size; i++) {
                pixels[i] = colorIndex;
            }
            frames.add(pixels);
        }
        return ShpFile.ofFrames(id, width, height, frames);
    }

    /** 写入调色盘单个表项。 */
    private static void setRgb(
            int[] reds, int[] greens, int[] blues, int index, int r, int g, int b) {
        reds[index] = r;
        greens[index] = g;
        blues[index] = b;
    }
}
