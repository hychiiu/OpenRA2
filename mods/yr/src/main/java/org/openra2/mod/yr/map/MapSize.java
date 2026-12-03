package org.openra2.mod.yr.map;

/**
 * 原版 {@code [Map]} 节中的地图矩形。
 *
 * @param originX 矩形原点 X，必须为非负
 * @param originY 矩形原点 Y，必须为非负
 * @param width 宽度，必须为正
 * @param height 高度，必须为正
 */
public record MapSize(int originX, int originY, int width, int height) {

    /**
     * 校验矩形。
     *
     * @throws IllegalArgumentException 若原点为负或尺寸不是正数
     */
    public MapSize {
        if (originX < 0 || originY < 0) {
            throw new IllegalArgumentException("地图原点不能为负: " + originX + "," + originY);
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("地图尺寸必须为正: " + width + "x" + height);
        }
    }

    /**
     * 解析 {@code X,Y,Width,Height} 或 {@code Width,Height} 形式的字段。
     *
     * @param value 字段值，不得为 {@code null} 或空白
     * @return 矩形，永不为 {@code null}；两段形式时原点为 (0, 0)
     * @throws NullPointerException 若 {@code value} 为 {@code null}
     * @throws IllegalArgumentException 若无法解析为正矩形
     */
    public static MapSize parse(String value) {
        if (value == null) {
            throw new NullPointerException("value");
        }
        String trimmed = value.strip();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("地图尺寸不能为空白");
        }
        String[] parts = splitComma(trimmed);
        if (parts.length == 2) {
            return new MapSize(0, 0, parsePart(parts[0], "宽"), parsePart(parts[1], "高"));
        }
        if (parts.length == 4) {
            return new MapSize(
                    parsePart(parts[0], "原点X"),
                    parsePart(parts[1], "原点Y"),
                    parsePart(parts[2], "宽"),
                    parsePart(parts[3], "高"));
        }
        throw new IllegalArgumentException("无法解析地图尺寸: " + value);
    }

    /**
     * 判断矩形坐标是否落在本矩形内。
     *
     * @param cellX 矩形 X
     * @param cellY 矩形 Y
     * @return 若在范围内返回 {@code true}
     */
    public boolean contains(int cellX, int cellY) {
        return cellX >= originX
                && cellY >= originY
                && cellX < originX + width
                && cellY < originY + height;
    }

    /**
     * 解析一个十进制整数。
     *
     * @param part 片段
     * @param label 说明
     * @return 整数值
     */

    /**
     * 按逗号拆分字段，不使用正则。
     *
     * @param value 原文
     * @return 片段
     */
    private static String[] splitComma(String value) {
        int count = 1;
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) == ',') {
                count++;
            }
        }
        String[] parts = new String[count];
        int start = 0;
        int index = 0;
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) == ',') {
                parts[index++] = value.substring(start, i);
                start = i + 1;
            }
        }
        parts[index] = value.substring(start);
        return parts;
    }

    private static int parsePart(String part, String label) {
        try {
            return Integer.parseInt(part.strip());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("无法解析地图" + label + ": " + part, ex);
        }
    }
}
