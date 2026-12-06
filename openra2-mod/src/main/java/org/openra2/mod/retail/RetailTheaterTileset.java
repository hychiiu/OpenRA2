package org.openra2.mod.retail;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** 由内容包提供的已解析战区图块表与地貌过渡（LAT）/变体选图契约。 */
public interface RetailTheaterTileset {

    /**
     * 线性图块编号解析后的模板条目描述。
     *
     * @param entryName 等距 MIX 内的模板文件名，不得为 {@code null}
     * @param setIndex 所属图块集编号，必须非负
     * @param blocked 地面单位是否应视为不可通行
     */
    record ResolvedTile(String entryName, int setIndex, boolean blocked) {

        /**
         * 校验解析条目字段。
         *
         * @throws NullPointerException 若 {@code entryName} 为 {@code null}
         * @throws IllegalArgumentException 若条目名为空白或节号为负
         */
        public ResolvedTile {
            Objects.requireNonNull(entryName, "entryName");
            if (entryName.isBlank() || setIndex < 0) {
                throw new IllegalArgumentException("图块解析条目不合法: " + entryName + " #" + setIndex);
            }
        }
    }

    /**
     * 返回未写入或占位格使用的缺省空地图块（线性编号 0）。
     *
     * @return 解析结果；缺少编号 0 时为空
     */
    Optional<ResolvedTile> defaultClearTile();

    /**
     * 按 {@code IsoMapPack5} 线性图块编号解析模板文件。
     *
     * @param tileNumber 线性图块编号
     * @return 解析结果；为占位值或越界时为空
     */
    Optional<ResolvedTile> resolve(int tileNumber);

    /**
     * 列出地貌自动平铺与空洞垫底所需预先加载的基础模板文件名集合。
     *
     * @return 模板文件名集合，永不为 {@code null}
     */
    Set<String> requiredLatTemplates();

    /**
     * 在基本模板条目名后插入变体字母后缀，扩展名保持不变。
     *
     * @param baseName 基本条目名，不得为 {@code null}
     * @param letter 变体字母（{@code 'a'}..{@code 'z'}）
     * @return 变体条目名，永不为 {@code null}
     * @throws NullPointerException 若 {@code baseName} 为 {@code null}
     * @throws IllegalArgumentException 若字母不在 {@code 'a'}..{@code 'z'} 范围内
     */
    String letteredVariant(String baseName, char letter);

    /**
     * 在两倍分辨率精细网格上依次执行 LAT 地貌过渡替换与棋盘/拉丁方变体选图。
     *
     * @param fine 精细网格二维数组，不得为 {@code null}
     * @param catalog 模板存在性与尺寸查询接口，不得为 {@code null}
     * @param mapWidth 全图 {@code Size} 宽度（用于恢复等距坐标）
     * @throws NullPointerException 若 {@code fine} 或 {@code catalog} 为 {@code null}
     */
    void applyLatAndVariants(RetailLatCell[][] fine, RetailTemplateLookup catalog, int mapWidth);

    /**
     * 根据八邻网格图块集编号与条目名选取地形空洞或悬崖垫底回填模板。
     *
     * @param neighborSets 八邻图块集节号，未知为 {@code -1}
     * @param neighborEntries 八邻模板条目名，未知为 {@code null}
     * @return 回填模板条目名；无可参考邻居时为空
     * @throws NullPointerException 若任一数组为 {@code null}
     */
    Optional<String> holeFillTemplate(int[] neighborSets, String[] neighborEntries);
}
