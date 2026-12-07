package org.openra2.client.scenario;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.openra2.client.audio.SoundBank;
import org.openra2.client.ui.SidebarSkin;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.Rules;
import org.openra2.core.api.WorldSpec;
import org.openra2.renderer.scene.CellLightingMap;
import org.openra2.renderer.scene.CellTerrainAppearance;
import org.openra2.renderer.scene.IsoSceneBinding;
import org.openra2.renderer.scene.IsoSceneBuilder;
import org.openra2.renderer.scene.SceneAssets;
import org.openra2.renderer.scene.SpritePlacement;
import org.openra2.sim.campaign.Mission;
import org.openra2.sim.world.GridGameMap;

/**
 * 桌面实时客户端启动和驱动一局可玩或演示对局所需的完整只读场景装配契约。
 *
 * @param title 窗口展示标题，不得为 {@code null} 或空白
 * @param mapName 地图逻辑名称，不得为 {@code null} 或空白
 * @param theaterName 战区名称，不得为 {@code null} 或空白
 * @param worldSpec 模拟世界规格，不得为 {@code null}
 * @param rules 模拟规则表，不得为 {@code null}
 * @param map 预解码网格地图；使用规格默认生成地形时可为 {@code null}
 * @param terrainAppearance 逐格地形视觉外观；使用绑定默认模板时可为 {@code null}
 * @param worldAssets 等距世界渲染使用的资产表，不得为 {@code null}
 * @param uiAssets 界面与 HUD 叠加通道使用的资产表，不得为 {@code null}
 * @param sceneBinding 实体与默认地形到精灵/图块的绑定，不得为 {@code null}
 * @param staticMapObjects 地图上的静态物件精灵（树木、覆层、地图预放静态外观等），不得为 {@code null}
 * @param sidebarSkin 侧边栏皮肤，不得为 {@code null}
 * @param cameosByType 类型到生产图标精灵的映射，不得为 {@code null}
 * @param focusWorldX 开局摄像机对准的世界 X 格坐标，必须是有限值
 * @param focusWorldY 开局摄像机对准的世界 Y 格坐标，必须是有限值
 * @param focusElevation 开局摄像机对准格的高度等级
 * @param backgroundArgb 画布背景清除色（ARGB）
 * @param localPlayerId 本地玩家标识，必须非负
 * @param mission 可选的任务胜负目标规则；无预设任务时可为 {@code null}
 * @param lightingMap 全局与局部光源光照模型，为 {@code null} 时自动归一化为 {@link CellLightingMap#NEUTRAL}
 * @param soundBank 运行时只读声音资产库，为 {@code null} 时自动归一化为 {@link SoundBank#EMPTY}
 * @param playableScreenBounds 原点为零、缩放 1 下地图可视区（原版 {@code [Map] LocalSize}）的屏幕矩形；为 {@code null}
 *     时由客户端按完整地图包围盒推导
 */
public record PlayableScenario(
        String title,
        String mapName,
        String theaterName,
        WorldSpec worldSpec,
        Rules rules,
        GridGameMap map,
        CellTerrainAppearance terrainAppearance,
        SceneAssets worldAssets,
        SceneAssets uiAssets,
        IsoSceneBinding sceneBinding,
        List<SpritePlacement> staticMapObjects,
        SidebarSkin sidebarSkin,
        Map<Integer, AssetId> cameosByType,
        float focusWorldX,
        float focusWorldY,
        int focusElevation,
        int backgroundArgb,
        int localPlayerId,
        Mission mission,
        CellLightingMap lightingMap,
        SoundBank soundBank,
        IsoSceneBuilder.ScreenBounds playableScreenBounds) {

    /**
     * 兼容不带可视区矩形的 21 参构造器（可视区置 {@code null}，由客户端按完整地图包围盒推导）。
     *
     * @param title 窗口展示标题，不得为 {@code null} 或空白
     * @param mapName 地图逻辑名称，不得为 {@code null} 或空白
     * @param theaterName 战区名称，不得为 {@code null} 或空白
     * @param worldSpec 模拟世界规格，不得为 {@code null}
     * @param rules 模拟规则表，不得为 {@code null}
     * @param map 预解码网格地图，可为 {@code null}
     * @param terrainAppearance 逐格地形视觉外观，可为 {@code null}
     * @param worldAssets 等距世界渲染资产表，不得为 {@code null}
     * @param uiAssets 界面与 HUD 叠加通道资产表，不得为 {@code null}
     * @param sceneBinding 实体与地形绑定，不得为 {@code null}
     * @param staticMapObjects 静态地图物件，不得为 {@code null}
     * @param sidebarSkin 侧边栏皮肤，不得为 {@code null}
     * @param cameosByType 类型图标映射，不得为 {@code null}
     * @param focusWorldX 开局焦点世界 X
     * @param focusWorldY 开局焦点世界 Y
     * @param focusElevation 开局焦点高度
     * @param backgroundArgb 背景色
     * @param localPlayerId 本地玩家标识
     * @param mission 可选任务规则
     * @param lightingMap 光照映射，可为 {@code null}
     * @param soundBank 声音库，可为 {@code null}
     */
    public PlayableScenario(
            String title,
            String mapName,
            String theaterName,
            WorldSpec worldSpec,
            Rules rules,
            GridGameMap map,
            CellTerrainAppearance terrainAppearance,
            SceneAssets worldAssets,
            SceneAssets uiAssets,
            IsoSceneBinding sceneBinding,
            List<SpritePlacement> staticMapObjects,
            SidebarSkin sidebarSkin,
            Map<Integer, AssetId> cameosByType,
            float focusWorldX,
            float focusWorldY,
            int focusElevation,
            int backgroundArgb,
            int localPlayerId,
            Mission mission,
            CellLightingMap lightingMap,
            SoundBank soundBank) {
        this(
                title,
                mapName,
                theaterName,
                worldSpec,
                rules,
                map,
                terrainAppearance,
                worldAssets,
                uiAssets,
                sceneBinding,
                staticMapObjects,
                sidebarSkin,
                cameosByType,
                focusWorldX,
                focusWorldY,
                focusElevation,
                backgroundArgb,
                localPlayerId,
                mission,
                lightingMap,
                soundBank,
                null);
    }

    /**
     * 兼容不带任务对象与光照模型的 18 参构造器（任务置 {@code null}，光照采用 {@link CellLightingMap#NEUTRAL}）。
     *
     * @param title 窗口展示标题，不得为 {@code null} 或空白
     * @param mapName 地图逻辑名称，不得为 {@code null} 或空白
     * @param theaterName 战区名称，不得为 {@code null} 或空白
     * @param worldSpec 模拟世界规格，不得为 {@code null}
     * @param rules 模拟规则表，不得为 {@code null}
     * @param map 预解码网格地图，可为 {@code null}
     * @param terrainAppearance 逐格地形视觉外观，可为 {@code null}
     * @param worldAssets 等距世界渲染资产表，不得为 {@code null}
     * @param uiAssets 界面与 HUD 叠加通道资产表，不得为 {@code null}
     * @param sceneBinding 实体与地形绑定，不得为 {@code null}
     * @param staticMapObjects 静态地图物件，不得为 {@code null}
     * @param sidebarSkin 侧边栏皮肤，不得为 {@code null}
     * @param cameosByType 类型图标映射，不得为 {@code null}
     * @param focusWorldX 开局焦点世界 X
     * @param focusWorldY 开局焦点世界 Y
     * @param focusElevation 开局焦点高度
     * @param backgroundArgb 背景色
     * @param localPlayerId 本地玩家标识
     */
    public PlayableScenario(
            String title,
            String mapName,
            String theaterName,
            WorldSpec worldSpec,
            Rules rules,
            GridGameMap map,
            CellTerrainAppearance terrainAppearance,
            SceneAssets worldAssets,
            SceneAssets uiAssets,
            IsoSceneBinding sceneBinding,
            List<SpritePlacement> staticMapObjects,
            SidebarSkin sidebarSkin,
            Map<Integer, AssetId> cameosByType,
            float focusWorldX,
            float focusWorldY,
            int focusElevation,
            int backgroundArgb,
            int localPlayerId) {
        this(
                title,
                mapName,
                theaterName,
                worldSpec,
                rules,
                map,
                terrainAppearance,
                worldAssets,
                uiAssets,
                sceneBinding,
                staticMapObjects,
                sidebarSkin,
                cameosByType,
                focusWorldX,
                focusWorldY,
                focusElevation,
                backgroundArgb,
                localPlayerId,
                null,
                CellLightingMap.NEUTRAL,
                SoundBank.EMPTY);
    }

    /**
     * 兼容不带光照模型与声音库的 19 参构造器（光照默认采用 {@link CellLightingMap#NEUTRAL}，声音库置为 {@link SoundBank#EMPTY}）。
     *
     * @param title 窗口展示标题，不得为 {@code null} 或空白
     * @param mapName 地图逻辑名称，不得为 {@code null} 或空白
     * @param theaterName 战区名称，不得为 {@code null} 或空白
     * @param worldSpec 模拟世界规格，不得为 {@code null}
     * @param rules 模拟规则表，不得为 {@code null}
     * @param map 预解码网格地图，可为 {@code null}
     * @param terrainAppearance 逐格地形视觉外观，可为 {@code null}
     * @param worldAssets 等距世界渲染资产表，不得为 {@code null}
     * @param uiAssets 界面与 HUD 叠加通道资产表，不得为 {@code null}
     * @param sceneBinding 实体与地形绑定，不得为 {@code null}
     * @param staticMapObjects 静态地图物件，不得为 {@code null}
     * @param sidebarSkin 侧边栏皮肤，不得为 {@code null}
     * @param cameosByType 类型图标映射，不得为 {@code null}
     * @param focusWorldX 开局焦点世界 X
     * @param focusWorldY 开局焦点世界 Y
     * @param focusElevation 开局焦点高度
     * @param backgroundArgb 背景色
     * @param localPlayerId 本地玩家标识
     * @param mission 可选任务规则
     */
    public PlayableScenario(
            String title,
            String mapName,
            String theaterName,
            WorldSpec worldSpec,
            Rules rules,
            GridGameMap map,
            CellTerrainAppearance terrainAppearance,
            SceneAssets worldAssets,
            SceneAssets uiAssets,
            IsoSceneBinding sceneBinding,
            List<SpritePlacement> staticMapObjects,
            SidebarSkin sidebarSkin,
            Map<Integer, AssetId> cameosByType,
            float focusWorldX,
            float focusWorldY,
            int focusElevation,
            int backgroundArgb,
            int localPlayerId,
            Mission mission) {
        this(
                title,
                mapName,
                theaterName,
                worldSpec,
                rules,
                map,
                terrainAppearance,
                worldAssets,
                uiAssets,
                sceneBinding,
                staticMapObjects,
                sidebarSkin,
                cameosByType,
                focusWorldX,
                focusWorldY,
                focusElevation,
                backgroundArgb,
                localPlayerId,
                mission,
                CellLightingMap.NEUTRAL,
                SoundBank.EMPTY);
    }

    /**
     * 兼容不带声音库的 20 参构造器（声音库默认采用 {@link SoundBank#EMPTY}）。
     *
     * @param title 窗口展示标题，不得为 {@code null} 或空白
     * @param mapName 地图逻辑名称，不得为 {@code null} 或空白
     * @param theaterName 战区名称，不得为 {@code null} 或空白
     * @param worldSpec 模拟世界规格，不得为 {@code null}
     * @param rules 模拟规则表，不得为 {@code null}
     * @param map 预解码网格地图，可为 {@code null}
     * @param terrainAppearance 逐格地形视觉外观，可为 {@code null}
     * @param worldAssets 等距世界渲染资产表，不得为 {@code null}
     * @param uiAssets 界面与 HUD 叠加通道资产表，不得为 {@code null}
     * @param sceneBinding 实体与地形绑定，不得为 {@code null}
     * @param staticMapObjects 静态地图物件，不得为 {@code null}
     * @param sidebarSkin 侧边栏皮肤，不得为 {@code null}
     * @param cameosByType 类型图标映射，不得为 {@code null}
     * @param focusWorldX 开局焦点世界 X
     * @param focusWorldY 开局焦点世界 Y
     * @param focusElevation 开局焦点高度
     * @param backgroundArgb 背景色
     * @param localPlayerId 本地玩家标识
     * @param mission 可选任务规则
     * @param lightingMap 光照映射，可为 {@code null}
     */
    public PlayableScenario(
            String title,
            String mapName,
            String theaterName,
            WorldSpec worldSpec,
            Rules rules,
            GridGameMap map,
            CellTerrainAppearance terrainAppearance,
            SceneAssets worldAssets,
            SceneAssets uiAssets,
            IsoSceneBinding sceneBinding,
            List<SpritePlacement> staticMapObjects,
            SidebarSkin sidebarSkin,
            Map<Integer, AssetId> cameosByType,
            float focusWorldX,
            float focusWorldY,
            int focusElevation,
            int backgroundArgb,
            int localPlayerId,
            Mission mission,
            CellLightingMap lightingMap) {
        this(
                title,
                mapName,
                theaterName,
                worldSpec,
                rules,
                map,
                terrainAppearance,
                worldAssets,
                uiAssets,
                sceneBinding,
                staticMapObjects,
                sidebarSkin,
                cameosByType,
                focusWorldX,
                focusWorldY,
                focusElevation,
                backgroundArgb,
                localPlayerId,
                mission,
                lightingMap,
                SoundBank.EMPTY);
    }

    /**
     * 校验场景装配参数并固化只读集合视图。
     *
     * @throws NullPointerException 若任一必选对象或集合元素为 {@code null}
     * @throws IllegalArgumentException 若名称空白、焦点坐标不是有限值、玩家标识为负或可视区矩形非法
     */
    public PlayableScenario {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(mapName, "mapName");
        Objects.requireNonNull(theaterName, "theaterName");
        Objects.requireNonNull(worldSpec, "worldSpec");
        Objects.requireNonNull(rules, "rules");
        Objects.requireNonNull(worldAssets, "worldAssets");
        Objects.requireNonNull(uiAssets, "uiAssets");
        Objects.requireNonNull(sceneBinding, "sceneBinding");
        Objects.requireNonNull(staticMapObjects, "staticMapObjects");
        Objects.requireNonNull(sidebarSkin, "sidebarSkin");
        Objects.requireNonNull(cameosByType, "cameosByType");
        if (title.isBlank() || mapName.isBlank() || theaterName.isBlank()) {
            throw new IllegalArgumentException("场景标题、地图名和战区名称均不能为空白");
        }
        if (!Float.isFinite(focusWorldX) || !Float.isFinite(focusWorldY)) {
            throw new IllegalArgumentException("开局焦点坐标必须是有限值: " + focusWorldX + "," + focusWorldY);
        }
        if (localPlayerId < 0) {
            throw new IllegalArgumentException("本地玩家标识必须非负: " + localPlayerId);
        }
        if (playableScreenBounds != null
                && (!Float.isFinite(playableScreenBounds.minX())
                        || !Float.isFinite(playableScreenBounds.minY())
                        || !Float.isFinite(playableScreenBounds.maxX())
                        || !Float.isFinite(playableScreenBounds.maxY())
                        || playableScreenBounds.width() <= 0.0f
                        || playableScreenBounds.height() <= 0.0f)) {
            throw new IllegalArgumentException("地图可视区矩形不合法: " + playableScreenBounds);
        }
        lightingMap = lightingMap == null ? CellLightingMap.NEUTRAL : lightingMap;
        soundBank = soundBank == null ? SoundBank.EMPTY : soundBank;
        staticMapObjects = List.copyOf(staticMapObjects);
        cameosByType = Map.copyOf(cameosByType);
    }
}
