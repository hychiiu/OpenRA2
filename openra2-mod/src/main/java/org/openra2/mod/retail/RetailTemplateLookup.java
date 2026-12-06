package org.openra2.mod.retail;

/** 为内容包提供只读地形模板存在性与尺寸查询能力，避免 {@code openra2-mod} 与内容包依赖具体 TMP 资产类。 */
public interface RetailTemplateLookup {

    /**
     * 判断指定条目名称的模板是否已经加载。
     *
     * @param entryName 模板条目名，不得为 {@code null}
     * @return 若存在返回 {@code true}
     */
    boolean contains(String entryName);

    /**
     * 判断指定模板在给定行列位置是否存在有效子图块。
     *
     * @param entryName 模板条目名，不得为 {@code null}
     * @param column 子图块列索引
     * @param row 子图块行索引
     * @return 若模板与子图块均存在返回 {@code true}
     */
    boolean hasTile(String entryName, int column, int row);

    /**
     * 返回指定模板 X 方向子图块数量；不存在时返回 0。
     *
     * @param entryName 模板条目名，不得为 {@code null}
     * @return 列数
     */
    int tilesX(String entryName);

    /**
     * 返回指定模板 Y 方向子图块数量；不存在时返回 0。
     *
     * @param entryName 模板条目名，不得为 {@code null}
     * @return 行数
     */
    int tilesY(String entryName);
}
