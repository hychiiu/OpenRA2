package org.openra2.assets.pack;

/**
 * IsoMapPack5 中的一个地形单元格。
 *
 * @param isoX 等距网格 X，必须为非负
 * @param isoY 等距网格 Y，必须为非负
 * @param tileNumber 剧场线性图块编号
 * @param subTile 该模板内的子图块编号，必须为非负
 * @param height 地形高度，必须为非负
 * @param iceGrowth 结冰标志字节，必须为非负
 */
public record IsoMapCell(
        int isoX, int isoY, int tileNumber, int subTile, int height, int iceGrowth) {

    /**
     * 校验单元格字段。
     *
     * @throws IllegalArgumentException 若任一坐标或标志为负
     */
    public IsoMapCell {
        if (isoX < 0 || isoY < 0) {
            throw new IllegalArgumentException("等距坐标不能为负: " + isoX + "," + isoY);
        }
        if (subTile < 0 || height < 0 || iceGrowth < 0) {
            throw new IllegalArgumentException(
                    "子图块、高度和结冰标志不能为负: " + subTile + "," + height + "," + iceGrowth);
        }
    }
}
