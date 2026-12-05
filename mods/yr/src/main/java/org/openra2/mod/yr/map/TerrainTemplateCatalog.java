package org.openra2.mod.yr.map;

/** 为 LAT 过渡与变体挑选提供只读模板元数据查询接口，避免模组规则层直接依赖资源模块的 TMP 实现类。 */
public interface TerrainTemplateCatalog {

    /**
     * 判断指定条目名的模板是否已登记加载。
     *
     * @param entryName 模板条目名，不得为 {@code null}
     * @return 若模板存在返回 {@code true}
     */
    boolean contains(String entryName);

    /**
     * 判断指定条目模板在给定行列位置是否存在有效子图块。
     *
     * @param entryName 模板条目名，不得为 {@code null}
     * @param column 子图块列索引
     * @param row 子图块行索引
     * @return 若模板及子图块存在返回 {@code true}
     */
    boolean hasTile(String entryName, int column, int row);

    /**
     * 返回模板在 X 方向的子图块数量；模板不存在时返回 0。
     *
     * @param entryName 模板条目名，不得为 {@code null}
     * @return 子图块列数
     */
    int tilesX(String entryName);

    /**
     * 返回模板在 Y 方向的子图块数量；模板不存在时返回 0。
     *
     * @param entryName 模板条目名，不得为 {@code null}
     * @return 子图块行数
     */
    int tilesY(String entryName);
}
