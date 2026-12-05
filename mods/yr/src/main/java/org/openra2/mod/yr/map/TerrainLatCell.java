package org.openra2.mod.yr.map;

/** 表示精细地形显示网格中的单个菱形格状态（含整数格与奇偶半格），供 LAT 过渡解析与变体选图原地更新。 */
public final class TerrainLatCell {

    private final float worldX;
    private final float worldY;
    private int setIndex;
    private String entryName;
    private int subTile;
    private int height;
    private int column;
    private int row;

    /**
     * 构造一个显示网格单元格状态对象。
     *
     * @param worldX 世界坐标 X（可落在半格）
     * @param worldY 世界坐标 Y（可落在半格）
     * @param setIndex 图块集节号
     * @param entryName 模板条目名，空洞可为 {@code null}
     * @param subTile 子图块序号
     * @param height 地形高度级
     * @param column 模板列索引
     * @param row 模板行索引
     */
    public TerrainLatCell(
            float worldX,
            float worldY,
            int setIndex,
            String entryName,
            int subTile,
            int height,
            int column,
            int row) {
        this.worldX = worldX;
        this.worldY = worldY;
        this.setIndex = setIndex;
        this.entryName = entryName;
        this.subTile = subTile;
        this.height = height;
        this.column = column;
        this.row = row;
    }

    /**
     * 返回世界坐标 X。
     *
     * @return 世界坐标 X
     */
    public float worldX() {
        return worldX;
    }

    /**
     * 返回世界坐标 Y。
     *
     * @return 世界坐标 Y
     */
    public float worldY() {
        return worldY;
    }

    /**
     * 返回图块集节号。
     *
     * @return 图块集节号
     */
    public int setIndex() {
        return setIndex;
    }

    /**
     * 更新图块集节号。
     *
     * @param setIndex 新的图块集节号
     */
    public void setSetIndex(int setIndex) {
        this.setIndex = setIndex;
    }

    /**
     * 返回模板条目名。
     *
     * @return 条目名；空洞格为 {@code null}
     */
    public String entryName() {
        return entryName;
    }

    /**
     * 更新模板条目名。
     *
     * @param entryName 新的模板条目名
     */
    public void setEntryName(String entryName) {
        this.entryName = entryName;
    }

    /**
     * 返回子图块序号。
     *
     * @return 子图块序号
     */
    public int subTile() {
        return subTile;
    }

    /**
     * 更新子图块序号。
     *
     * @param subTile 新的子图块序号
     */
    public void setSubTile(int subTile) {
        this.subTile = subTile;
    }

    /**
     * 返回地形高度级。
     *
     * @return 高度级
     */
    public int height() {
        return height;
    }

    /**
     * 更新地形高度级。
     *
     * @param height 新的高度级
     */
    public void setHeight(int height) {
        this.height = height;
    }

    /**
     * 返回模板列索引。
     *
     * @return 模板列索引
     */
    public int column() {
        return column;
    }

    /**
     * 更新模板列索引。
     *
     * @param column 新的模板列索引
     */
    public void setColumn(int column) {
        this.column = column;
    }

    /**
     * 返回模板行索引。
     *
     * @return 模板行索引
     */
    public int row() {
        return row;
    }

    /**
     * 更新模板行索引。
     *
     * @param row 新的模板行索引
     */
    public void setRow(int row) {
        this.row = row;
    }
}
