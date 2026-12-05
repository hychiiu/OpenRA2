package org.openra2.renderer.scene;

import org.openra2.renderer.api.Camera;

/** 将艺术节中的战术像素偏移（如 {@code DamageFireOffset*}）通过战术坐标逆矩阵投影到单元格菱形顶点的屏幕偏移。 */
public final class TacticalOffsetProjection {

    /** 战术坐标逆矩阵 X 分量（约 4.2667）。 */
    public static final float TACTICAL_INV_X = Float.intBitsToFloat(0x408888CE);

    /** 战术坐标逆矩阵 Y 分量（约 8.5334）。 */
    public static final float TACTICAL_INV_Y = Float.intBitsToFloat(0x410888CE);

    /** 禁止实例化。 */
    private TacticalOffsetProjection() {}

    /**
     * 把艺术节像素偏移换成相对单元格顶点的屏幕偏移。
     *
     * <p>先把像素对经战术逆矩阵变换为 lepton（double 乘加后收成 float 再截断），加到等距格 {@code (cellX, cellY)} 的中心 lepton
     * 上，再按整数除法投影回客户端坐标并减去单元格顶点坐标。必须保留单元格项再作整数除法，以免产生 1 像素偏差。
     *
     * @param cellX 所在等距格 X
     * @param cellY 所在等距格 Y
     * @param artOffsetX 艺术节 X 偏移
     * @param artOffsetY 艺术节 Y 偏移
     * @return {@code {screenX, screenY}}，相对单元格菱形顶点的屏幕像素偏移
     */
    public static int[] screenOffset(int cellX, int cellY, int artOffsetX, int artOffsetY) {
        int halfW = Camera.CLASSIC_TILE_WIDTH / 2;
        int halfH = Camera.CLASSIC_TILE_HEIGHT / 2;
        int dx =
                (int)
                        (float)
                                ((double) TACTICAL_INV_X * artOffsetX
                                        + (double) TACTICAL_INV_Y * artOffsetY);
        int dy =
                (int)
                        (float)
                                (-(double) TACTICAL_INV_X * artOffsetX
                                        + (double) TACTICAL_INV_Y * artOffsetY);
        int fx = cellX * 256 + dx;
        int fy = cellY * 256 + dy;
        int px = halfW * (fx - fy) / 256;
        int py = halfH * (fx + fy) / 256;
        return new int[] {px - halfW * (cellX - cellY), py - halfH * (cellX + cellY)};
    }

    /**
     * 返回精灵放置使用的屏幕偏移（本引擎精灵画布中心已对齐单元格顶点）。
     *
     * @param cellX 所在等距格 X
     * @param cellY 所在等距格 Y
     * @param artOffsetX 艺术节 X 偏移
     * @param artOffsetY 艺术节 Y 偏移
     * @return {@code {screenX, screenY}}，可直接写入 {@link SpritePlacement}
     */
    public static int[] placementOffset(int cellX, int cellY, int artOffsetX, int artOffsetY) {
        return screenOffset(cellX, cellY, artOffsetX, artOffsetY);
    }

    /**
     * 计算损坏火焰的 {@code ZAdjust} 深度偏移。
     *
     * @param artOffsetY 艺术节 Y 偏移
     * @param foundationWidth 建筑占地宽
     * @param foundationHeight 建筑占地高
     * @return 深度调整值（通常为负，使火焰绘制在建筑主体之前）
     */
    public static int damageFireZAdjust(int artOffsetY, int foundationWidth, int foundationHeight) {
        int halfH = Camera.CLASSIC_TILE_HEIGHT / 2;
        return Math.min(
                0, (((artOffsetY - (foundationWidth + foundationHeight) * halfH) * 3) >> 1) - 10);
    }
}
