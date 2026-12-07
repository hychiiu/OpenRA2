package org.openra2.client.retail;

import java.util.List;
import java.util.Objects;
import org.openra2.assets.retail.RetailMapLocator;
import org.openra2.mod.retail.RetailMapSpec;
import org.openra2.mod.retail.RetailTheaterTileset;
import org.openra2.renderer.scene.CellLightingMap;
import org.openra2.renderer.scene.CellTerrainAppearance;
import org.openra2.renderer.scene.SpritePlacement;
import org.openra2.sim.scenario.SyntheticWorldSpec;
import org.openra2.sim.world.GridGameMap;

/**
 * 一次完整的零售地图加载结果会话，包含地形外观、通行地图、嵌入式场景规格及物件统计。
 *
 * @param located 地图定位结果
 * @param mapSpec 结构化地图规格
 * @param tilesets 战区图块表
 * @param map 与全图尺寸一致的网格地图
 * @param appearance 与网格对齐的逐格地形外观
 * @param embeddedSpec 已把起始格和障碍平移到全图锚点上的场景规格
 * @param padOriginX 场景锚点在全图中的原点 X
 * @param padOriginY 场景锚点在全图中的原点 Y
 * @param uniqueTemplates 全图用到的不同模板文件数
 * @param waterCells 全图中被判定为水域或不可通行的格数
 * @param loadedTemplates 已注册到场景资源表的模板名
 * @param mapObjects 覆层、地形物件、建筑、单位与阴影精灵
 * @param loadedSprites 已注册的物件精灵文件名
 * @param overlayCells 落在全图上的覆层格数
 * @param terrainObjects 落在全图上的地形物件数
 * @param shadowSprites 绘制出的阴影精灵数
 * @param skippedObjects 因缺少图像或规则而跳过的物件数
 * @param lightingMap 结合全局 {@code [Lighting]} 与局部光源建筑装配的逐格光照参数，不得为 {@code null}
 */
public record RetailMapSession(
        RetailMapLocator.LocatedMap located,
        RetailMapSpec mapSpec,
        RetailTheaterTileset tilesets,
        GridGameMap map,
        CellTerrainAppearance appearance,
        SyntheticWorldSpec embeddedSpec,
        int padOriginX,
        int padOriginY,
        int uniqueTemplates,
        int waterCells,
        List<String> loadedTemplates,
        List<SpritePlacement> mapObjects,
        List<String> loadedSprites,
        int overlayCells,
        int terrainObjects,
        int shadowSprites,
        int skippedObjects,
        CellLightingMap lightingMap) {

    /**
     * 兼容不携带 {@link CellLightingMap} 的 17 参构造器（默认使用中性光照 {@link CellLightingMap#NEUTRAL}）。
     *
     * @param located 地图定位结果
     * @param mapSpec 结构化地图规格
     * @param tilesets 战区图块表
     * @param map 与全图尺寸一致的网格地图
     * @param appearance 与网格对齐的逐格地形外观
     * @param embeddedSpec 嵌入式场景规格
     * @param padOriginX 场景原点 X
     * @param padOriginY 场景原点 Y
     * @param uniqueTemplates 模板文件数
     * @param waterCells 水域或阻挡格数
     * @param loadedTemplates 已加载模板列表
     * @param mapObjects 地图物件放置列表
     * @param loadedSprites 已加载精灵列表
     * @param overlayCells 覆层格数
     * @param terrainObjects 地形物件数
     * @param shadowSprites 阴影精灵数
     * @param skippedObjects 跳过物件数
     */
    public RetailMapSession(
            RetailMapLocator.LocatedMap located,
            RetailMapSpec mapSpec,
            RetailTheaterTileset tilesets,
            GridGameMap map,
            CellTerrainAppearance appearance,
            SyntheticWorldSpec embeddedSpec,
            int padOriginX,
            int padOriginY,
            int uniqueTemplates,
            int waterCells,
            List<String> loadedTemplates,
            List<SpritePlacement> mapObjects,
            List<String> loadedSprites,
            int overlayCells,
            int terrainObjects,
            int shadowSprites,
            int skippedObjects) {
        this(
                located,
                mapSpec,
                tilesets,
                map,
                appearance,
                embeddedSpec,
                padOriginX,
                padOriginY,
                uniqueTemplates,
                waterCells,
                loadedTemplates,
                mapObjects,
                loadedSprites,
                overlayCells,
                terrainObjects,
                shadowSprites,
                skippedObjects,
                CellLightingMap.NEUTRAL);
    }

    /**
     * 校验会话各字段非空并固化只读集合视图。
     *
     * @throws NullPointerException 若任一引用字段为 {@code null}
     */
    public RetailMapSession {
        Objects.requireNonNull(located, "located");
        Objects.requireNonNull(mapSpec, "mapSpec");
        Objects.requireNonNull(tilesets, "tilesets");
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(appearance, "appearance");
        Objects.requireNonNull(embeddedSpec, "embeddedSpec");
        Objects.requireNonNull(loadedTemplates, "loadedTemplates");
        Objects.requireNonNull(mapObjects, "mapObjects");
        Objects.requireNonNull(loadedSprites, "loadedSprites");
        lightingMap = lightingMap == null ? CellLightingMap.NEUTRAL : lightingMap;
        loadedTemplates = List.copyOf(loadedTemplates);
        mapObjects = List.copyOf(mapObjects);
        loadedSprites = List.copyOf(loadedSprites);
    }

    /**
     * 返回供命令行与测试日志输出的一行摘要。
     *
     * @return 单行摘要字符串，永不为 {@code null}
     */
    public String summary() {
        return "retail-map="
                + located.logicalName()
                + " source="
                + located.sourceLabel()
                + " theater="
                + mapSpec.theater().theater()
                + " size="
                + mapSpec.size().width()
                + "x"
                + mapSpec.size().height()
                + " local="
                + mapSpec.localSize().width()
                + "x"
                + mapSpec.localSize().height()
                + " pad=@"
                + padOriginX
                + ","
                + padOriginY
                + " templates="
                + uniqueTemplates
                + " waterCells="
                + waterCells
                + " overlays="
                + overlayCells
                + " terrain-objects="
                + terrainObjects
                + " shadows="
                + shadowSprites
                + " skipped="
                + skippedObjects;
    }
}
