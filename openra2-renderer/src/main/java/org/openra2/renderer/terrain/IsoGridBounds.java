package org.openra2.renderer.terrain;

/**
 * 等距地图的矩形边界及显示网格原始坐标换算。
 *
 * @param originX 矩形原点 X，必须为非负
 * @param originY 矩形原点 Y，必须为非负
 * @param width 矩形宽度，必须为正
 * @param height 矩形高度，必须为正
 */
public record IsoGridBounds(int originX, int originY, int width, int height) {

    /**
     * 校验矩形边界。
     *
     * @throws IllegalArgumentException 若原点为负或宽高不是正数
     */
    public IsoGridBounds {
        if (originX < 0 || originY < 0) {
            throw new IllegalArgumentException("地图原点不能为负: " + originX + "," + originY);
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("地图尺寸必须为正: " + width + "x" + height);
        }
    }

    /**
     * 返回显示网格的总列数（{@code width * 2 - 1}）。
     *
     * @return 显示网格列数
     */
    public int rawWidth() {
        return width * 2 - 1;
    }

    /**
     * 返回显示网格的总行数（{@code height * 2}）。
     *
     * @return 显示网格行数
     */
    public int rawHeight() {
        return height * 2;
    }

    /**
     * 判断显示网格原始坐标是否落在有效槽位内且奇偶性匹配。
     *
     * @param rawX 显示网格 X
     * @param rawY 显示网格 Y
     * @return 若落在有效槽位内返回 {@code true}
     */
    public boolean rawInRange(int rawX, int rawY) {
        return rawX >= 0
                && rawY >= 0
                && rawX < rawWidth()
                && rawY < rawHeight()
                && ((rawX + rawY) & 1) == 0;
    }

    /**
     * 由显示网格原始坐标计算等距世界 X。
     *
     * @param rawX 显示网格 X
     * @param rawY 显示网格 Y
     * @return 世界 X
     */
    public static float worldXFromRaw(int rawX, int rawY) {
        return (rawX + rawY) / 2.0f;
    }

    /**
     * 由显示网格原始坐标计算等距世界 Y。
     *
     * @param rawX 显示网格 X
     * @param rawY 显示网格 Y
     * @return 世界 Y
     */
    public static float worldYFromRaw(int rawX, int rawY) {
        return (rawY - rawX) / 2.0f;
    }

    /**
     * 由矩形网格坐标（含子格插值）计算等距间距下的世界 X。
     *
     * @param cellX 矩形 X
     * @param cellY 矩形 Y
     * @return 世界 X
     */
    public float worldXFromRect(float cellX, float cellY) {
        float rawX = 2.0f * (cellX - originX);
        float rawY = 2.0f * (cellY - originY);
        return (rawX + rawY) / 2.0f;
    }

    /**
     * 由矩形网格坐标（含子格插值）计算等距间距下的世界 Y。
     *
     * @param cellX 矩形 X
     * @param cellY 矩形 Y
     * @return 世界 Y
     */
    public float worldYFromRect(float cellX, float cellY) {
        float rawX = 2.0f * (cellX - originX);
        float rawY = 2.0f * (cellY - originY);
        return (rawY - rawX) / 2.0f;
    }

    /**
     * 由等距世界坐标逆映射回矩形网格 X 坐标，作为 {@link #worldXFromRect(float, float)} 的逆变换。
     *
     * @param worldX 等距世界 X
     * @param worldY 等距世界 Y
     * @return 矩形网格 X（含子格小数）
     */
    public float rectXFromWorld(float worldX, float worldY) {
        return originX + (worldX - worldY) / 2.0f;
    }

    /**
     * 由等距世界坐标逆映射回矩形网格 Y 坐标，作为 {@link #worldYFromRect(float, float)} 的逆变换。
     *
     * @param worldX 等距世界 X
     * @param worldY 等距世界 Y
     * @return 矩形网格 Y（含子格小数）
     */
    public float rectYFromWorld(float worldX, float worldY) {
        return originY + (worldX + worldY) / 2.0f;
    }
}
