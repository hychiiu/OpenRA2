package org.openra2.mod.retail;

/** 表示两倍分辨率精细地形显示网格中的单个单元格，供战区图块表执行 LAT 边缘过渡与变体选图更新。 */
public final class RetailLatCell {

    private final float worldX;
    private final float worldY;
    private int setIndex;
    private String entryName;
    private int subTile;
    private int height;
    private int column;
    private int row;

    /**
     * 构造一个精细显示网格单元格状态对象。
     *
     * @param worldX 世界坐标 X（可为半格）
     * @param worldY 世界坐标 Y（可为半格）
     * @param setIndex 图块集编号
     * @param entryName 模板条目名，空洞格可为 {@code null}
     * @param subTile 子图块序号
     * @param height 高度等级
     * @param column 模板列索引
     * @param row 模板行索引
     */
    public RetailLatCell(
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
     * @return 世界 X
     */
    public float worldX() {
        return worldX;
    }

    /**
     * 返回世界坐标 Y。
     *
     * @return 世界 Y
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
     * 返回地形高度等级。
     *
     * @return 高度等级
     */
    public int height() {
        return height;
    }

    /**
     * 更新地形高度等级。
     *
     * @param height 新的高度等级
     */
    public void setHeight(int height) {
        this.height = height;
    }

    /**
     * 返回模板列索引。
     *
     * @return 列索引
     */
    public int column() {
        return column;
    }

    /**
     * 更新模板列索引。
     *
     * @param column 新的列索引
     */
    public void setColumn(int column) {
        this.column = column;
    }

    /**
     * 返回模板行索引。
     *
     * @return 行索引
     */
    public int row() {
        return row;
    }

    /**
     * 更新模板行索引。
     *
     * @param row 新的行索引
     */
    public void setRow(int row) {
        this.row = row;
    }
}
