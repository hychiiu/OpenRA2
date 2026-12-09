package org.openra2.mod.retail;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import org.openra2.core.api.Rules;

/** 由内容包导出的原版规则与视觉表现只读束，向客户端提供模拟 {@link Rules} 与物件/建筑/染色/光照查询接口。 */
public interface RetailRuleBundle {

    /**
     * 结合地图 {@code [Lighting]} 与规则 {@code [AudioVisual]} 汇总后的环境照明参数。
     *
     * @param ambient 环境光系数
     * @param ground 地表系数
     * @param level 高度倍率
     * @param red 红通道倍率
     * @param green 绿通道倍率
     * @param blue 蓝通道倍率
     * @param extraUnitLight 载具额外照明
     * @param extraAircraftLight 飞行器额外照明
     */
    record Lighting(
            double ambient,
            double ground,
            double level,
            double red,
            double green,
            double blue,
            double extraUnitLight,
            double extraAircraftLight) {}

    /**
     * 0–255 刻度的阵营颜色 HSV 三元组。
     *
     * @param hue 色相，位于 {@code [0, 255]}
     * @param saturation 饱和度，位于 {@code [0, 255]}
     * @param value 明度，位于 {@code [0, 255]}
     */
    record HsvColor(int hue, int saturation, int value) {

        /**
         * 校验 HSV 分量范围。
         *
         * @throws IllegalArgumentException 若任一分量越出 {@code [0, 255]}
         */
        public HsvColor {
            if (hue < 0
                    || hue > 255
                    || saturation < 0
                    || saturation > 255
                    || value < 0
                    || value > 255) {
                throw new IllegalArgumentException(
                        "HSV 分量必须位于 [0, 255]: " + hue + "," + saturation + "," + value);
            }
        }
    }

    /**
     * 受损建筑单处火焰动画挂点配置。
     *
     * @param fireName 火焰动画逻辑名称，不得为 {@code null} 或空白
     * @param artX 艺术节水平像素偏移
     * @param artY 艺术节垂直像素偏移
     * @param drawOffsetY 火焰节声明的垂直绘制偏移
     * @param useUnitPalette 若为真则使用单位调色盘，否则使用动画调色盘
     */
    record DamageFireSpec(
            String fireName, int artX, int artY, int drawOffsetY, boolean useUnitPalette) {

        /**
         * 校验火焰逻辑名称有效。
         *
         * @throws NullPointerException 若 {@code fireName} 为 {@code null}
         * @throws IllegalArgumentException 若 {@code fireName} 为空白
         */
        public DamageFireSpec {
            Objects.requireNonNull(fireName, "fireName");
            if (fireName.isBlank()) {
                throw new IllegalArgumentException("火焰动画名称不能为空白");
            }
        }
    }

    /**
     * 返回完整导入后的模拟规则表；仅加载视觉辅助规则时为空。
     *
     * @return 模拟规则表容器，永不为 {@code null}
     */
    Optional<Rules> rules();

    /**
     * 返回实际参与规则合并的文档名列表。
     *
     * @return 文档名列表，永不为 {@code null}
     */
    List<String> loadedDocuments();

    /**
     * 返回打开但跳过不并入规则系统的文档名列表（如 {@code RA2MD.INI}）。
     *
     * @return 跳过文档名列表，永不为 {@code null}
     */
    List<String> skippedDocuments();

    /**
     * 按规则逻辑名称查找对应单位/建筑类型标识。
     *
     * @param logicalId 规则逻辑名称，不得为 {@code null}
     * @return 类型标识，未找到时为空
     * @throws NullPointerException 若 {@code logicalId} 为 {@code null}
     */
    OptionalInt unitTypeId(String logicalId);

    /**
     * 按类型标识反查规则逻辑名称。
     *
     * @param typeId 单位或建筑类型标识
     * @return 逻辑名称，未找到时为空
     */
    Optional<String> unitLogicalId(int typeId);

    /**
     * 返回所有声明了生产图标的类型标识到小写图标文件名的映射。
     *
     * @return 映射表，永不为 {@code null}
     */
    Map<Integer, String> cameoFileNamesByType();

    /**
     * 返回指定逻辑名称在艺术表中解析出的图像名。
     *
     * @param logicalId 逻辑名称，不得为 {@code null}
     * @return 图像名，不存在时为空
     * @throws NullPointerException 若 {@code logicalId} 为 {@code null}
     */
    Optional<String> artImageName(String logicalId);

    /**
     * 结合指定地图的照明覆写与规则 {@code [AudioVisual]} 解析环境照明参数。
     *
     * @param map 地图规格，不得为 {@code null}
     * @return 照明参数，永不为 {@code null}
     * @throws NullPointerException 若 {@code map} 为 {@code null}
     */
    Lighting resolveLighting(RetailMapSpec map);

    /**
     * 判断指定对象是否支持阵营调色盘重映射。
     *
     * @param typeName 类型名，可为 {@code null}
     * @param imageName 图像名，可为 {@code null}
     * @return 若启用重映射返回 {@code true}
     */
    boolean isRemappable(String typeName, String imageName);

    /**
     * 解析指定所属方/国家的阵营 HSV 颜色。
     *
     * @param ownerName 所属方名称，不得为 {@code null} 或空白
     * @return HSV 颜色，永不为 {@code null}
     * @throws NullPointerException 若 {@code ownerName} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code ownerName} 为空白
     */
    HsvColor houseColor(String ownerName);

    /**
     * 根据 {@code [OverlayPack]} 有序下标查询覆层类型逻辑名。
     *
     * @param overlayId 有序表下标
     * @return 逻辑类型名，未定义时为空
     */
    Optional<String> overlayTypeName(int overlayId);

    /**
     * 判断覆层是否属于矿石或宝石。
     *
     * @param overlayId 有序表下标
     * @param typeName 类型逻辑名
     * @return 若按矿石或宝石处理返回 {@code true}
     */
    boolean isTiberiumOverlay(int overlayId, String typeName);

    /**
     * 为矿石或宝石根据坐标与地形坡型挑选池化逻辑图像名。
     *
     * @param overlayId 有序表下标
     * @param typeName 类型逻辑名
     * @param isoX 等距 X 坐标
     * @param isoY 等距 Y 坐标
     * @param rampType 地形图块坡型（0 表示平地，1..4 表示斜坡）
     * @return 逻辑图像名，永不为 {@code null}
     */
    String tiberiumPoolImage(int overlayId, String typeName, int isoX, int isoY, int rampType);

    /**
     * 返回矿石或宝石编号直接对应的原始图像名（用于阴影匹配）。
     *
     * @param overlayId 有序表下标
     * @param typeName 类型逻辑名
     * @return 原始图像名，永不为 {@code null}
     */
    String tiberiumStoredImage(int overlayId, String typeName);

    /**
     * 判断覆层类型是否标记为废墟（{@code IsRubble=yes}）。
     *
     * @param typeName 覆层类型名
     * @return 若是废墟返回 {@code true}
     */
    boolean isOverlayRubble(String typeName);

    /**
     * 判断覆层类型是否为高架桥面。
     *
     * @param typeName 覆层类型名
     * @return 若是高架桥返回 {@code true}
     */
    boolean isHighBridge(String typeName);

    /**
     * 按等距单元格坐标解析高架桥完整跨段变体帧号。
     *
     * @param rawFrame 原始帧号
     * @param isoX 等距 X 坐标
     * @param isoY 等距 Y 坐标
     * @return 实际帧号
     */
    int highBridgeFrame(int rawFrame, int isoX, int isoY);

    /**
     * 判断覆层类型是否为低矮木桥/混凝土低桥。
     *
     * @param typeName 覆层类型名
     * @return 若是低桥返回 {@code true}
     */
    boolean isLowWoodenBridge(String typeName);

    /**
     * 判断覆层类型是否为围墙。
     *
     * @param typeName 覆层类型名
     * @return 若是围墙返回 {@code true}
     */
    boolean isWallOverlay(String typeName);

    /**
     * 判断覆层类型是否为大门。
     *
     * @param typeName 覆层类型名
     * @return 若是大门返回 {@code true}
     */
    boolean isGateOverlay(String typeName);

    /**
     * 判断覆层类型是否声明为道路地貌（{@code Land=Road}）。
     *
     * @param typeName 覆层类型名
     * @return 若是道路地貌返回 {@code true}
     */
    boolean isRoadLandOverlay(String typeName);

    /**
     * 判断地形物件类型是否声明为矿石生成物（{@code SpawnsTiberium=yes}）。
     *
     * @param typeName 物件类型名
     * @return 若生成矿石返回 {@code true}
     */
    boolean spawnsTiberium(String typeName);

    /**
     * 判断实体或建筑类型是否标记为游戏中不可见（{@code InvisibleInGame=yes}）。
     *
     * @param typeName 类型名
     * @return 若不可见返回 {@code true}
     */
    boolean isInvisibleInGame(String typeName);

    /**
     * 为地图物件或建筑按当前战区生成候选精灵文件名顺序。
     *
     * @param typeName 物件类型名，不得为 {@code null}
     * @param profile 当前战区配置，不得为 {@code null}
     * @return 按优先级排列的候选文件名列表，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    List<String> objectSpriteCandidates(String typeName, RetailTheaterProfile profile);

    /**
     * 把逻辑图像名规范化为小写 {@code .shp} 文件名。
     *
     * @param imageName 逻辑图像名，不得为 {@code null}
     * @return SHP 文件名，永不为 {@code null}
     * @throws NullPointerException 若 {@code imageName} 为 {@code null}
     */
    String shpFileName(String imageName);

    /**
     * 解析载具或飞行器的逻辑图像名。
     *
     * @param typeName 单位类型名，不得为 {@code null}
     * @return 逻辑图像名，永不为 {@code null}
     * @throws NullPointerException 若 {@code typeName} 为 {@code null}
     */
    String unitImageName(String typeName);

    /**
     * 判断载具或飞行器是否使用体素模型绘制。
     *
     * @param typeName 类型名
     * @param imageName 图像名
     * @return 若为体素单位返回 {@code true}
     */
    boolean unitIsVoxel(String typeName, String imageName);

    /**
     * 返回体素单位投射阴影的部件节下标（{@code ShadowIndex}，缺省 0）。
     *
     * @param typeName 类型名
     * @param imageName 图像名
     * @return 非负阴影部件下标
     */
    int voxelShadowSection(String typeName, String imageName);

    /**
     * 根据朝向与艺术节配置计算 SHP 载具或飞行器的静置帧号。
     *
     * @param typeName 类型名
     * @param imageName 图像名
     * @param direction 0–255 朝向角
     * @param frameCount SHP 总帧数
     * @return 帧号
     */
    int shpVehicleFrame(String typeName, String imageName, int direction, int frameCount);

    /**
     * 根据建筑生命值与阈值判断建筑是否处于损坏状态。
     *
     * @param typeName 建筑类型名
     * @param health 当前生命值（0–256）
     * @return 若处于损坏状态返回 {@code true}
     */
    boolean isStructureDamaged(String typeName, int health);

    /**
     * 判断建筑主体 SHP 是否具备废墟帧并应按废墟形态绘制。
     *
     * @param health 当前生命值（0–256）
     * @param bodyFrames 主体 SHP 总帧数
     * @return 若应按废墟绘制返回 {@code true}
     */
    boolean isStructureRubble(int health, int bodyFrames);

    /**
     * 收集指定建筑应绘制的主体与叠加活动动画逻辑名列表。
     *
     * @param typeName 建筑类型名，不得为 {@code null}
     * @param damaged 是否受损
     * @param rubble 是否作为废墟绘制
     * @return 去重有序的逻辑图像名列表，永不为 {@code null}
     */
    List<String> structureImages(String typeName, boolean damaged, boolean rubble);

    /**
     * 查询建筑艺术节声明的地基图像 {@code BibShape}（如战车工厂出口坡道），它与主体共用画布锚点并压在主体之下绘制。
     *
     * @param typeName 建筑类型名，不得为 {@code null}
     * @return 地基逻辑图像名；未声明时为空
     */
    Optional<String> structureBibShape(String typeName);

    /**
     * 计算正常或损坏状态下建筑主体的帧号。
     *
     * @param frameCount SHP 总帧数
     * @param damaged 是否受损
     * @return 主体帧号
     */
    int structureBodyFrame(int frameCount, boolean damaged);

    /**
     * 计算建筑废墟主体帧号。
     *
     * @param frameCount SHP 总帧数
     * @return 废墟帧号
     */
    int structureRubbleFrame(int frameCount);

    /**
     * 计算建筑叠加活动动画的代表循环帧号。
     *
     * @param animName 动画逻辑名
     * @param frameCount 动画 SHP 总帧数
     * @return 循环帧号
     */
    int structureAnimLoopFrame(String animName, int frameCount);

    /**
     * 查询建筑某叠加动画槽位的深度微调值 {@code ZAdjust}。
     *
     * @param typeName 建筑类型名
     * @param animName 动画逻辑名
     * @return {@code ZAdjust} 值
     */
    int structureAnimZAdjust(String typeName, String animName);

    /**
     * 判断受损建筑是否应当在挂点位置绘制火焰动画。
     *
     * @param typeName 建筑类型名
     * @param health 当前生命值（0–256）
     * @param bodyFrames 主体 SHP 总帧数
     * @return 若应绘制受损火焰返回 {@code true}
     */
    boolean isStructureOnFire(String typeName, int health, int bodyFrames);

    /**
     * 读取指定建筑的受损火焰挂点列表。
     *
     * @param typeName 建筑类型名
     * @param imageName 建筑图像名
     * @return 火焰挂点规格列表，永不为 {@code null}
     */
    List<DamageFireSpec> damageFires(String typeName, String imageName);

    /**
     * 计算火焰动画代表循环帧号。
     *
     * @param fireName 火焰动画逻辑名
     * @param frameCount 火焰 SHP 总帧数
     * @return 循环帧号
     */
    int damageFireLoopFrame(String fireName, int frameCount);

    /**
     * 地图光源建筑（{@code LightPost} / {@code REDLAMP} / {@code NEGLAMP} 等）的点光源光照规格。
     *
     * @param visibilityCells 光照影响半径（单元格数，由原版 leptons 换算），必须为正有限值
     * @param intensity 光照强度系数（允许负值，如 {@code NEGLAMP}），必须为非零有限值
     * @param redTint 红色染色分量，必须为非负有限值
     * @param greenTint 绿色染色分量，必须为非负有限值
     * @param blueTint 蓝色染色分量，必须为非负有限值
     */
    record LightSourceSpec(
            float visibilityCells,
            float intensity,
            float redTint,
            float greenTint,
            float blueTint) {

        /**
         * 校验光源规格参数有效性。
         *
         * @throws IllegalArgumentException 若半径非正、强度为零或任一分量非有限/负色
         */
        public LightSourceSpec {
            if (!Float.isFinite(visibilityCells) || visibilityCells <= 0.0f) {
                throw new IllegalArgumentException("光源影响半径必须为正有限值: " + visibilityCells);
            }
            if (!Float.isFinite(intensity) || intensity == 0.0f) {
                throw new IllegalArgumentException("光源强度必须为非零有限值: " + intensity);
            }
            if (!Float.isFinite(redTint)
                    || redTint < 0.0f
                    || !Float.isFinite(greenTint)
                    || greenTint < 0.0f
                    || !Float.isFinite(blueTint)
                    || blueTint < 0.0f) {
                throw new IllegalArgumentException(
                        "光源色度分量必须为非负有限值: " + redTint + "," + greenTint + "," + blueTint);
            }
        }
    }

    /**
     * 解析指定建筑或地形光源类型的局部点光源规格（缺失或强度为零时返回空）。
     *
     * @param typeName 类型名称，可为 {@code null}
     * @return 点光源规格，未声明光源属性时为空
     */
    default Optional<LightSourceSpec> lightSourceSpec(String typeName) {
        return Optional.empty();
    }

    /**
     * 查询指定动画逻辑节在艺术表中配置的播放帧率（每秒帧数）。
     *
     * <p>{@code Rate} 按原版 {@code 900 / Rate} 个 15Hz 逻辑帧换一帧换算，不是直接的帧率数字。
     *
     * @param animName 动画逻辑名，可为 {@code null}
     * @return 播放帧率（帧/秒）；节缺失时返回 15，{@code Rate=0} 时返回 0
     */
    default int animRateFps(String animName) {
        return 15;
    }

    /**
     * 活动动画的循环、折返、排序与帧率。
     *
     * @param loopStart 循环起始帧
     * @param loopLength 循环帧数
     * @param pingPong 是否折返播放
     * @param ySort 排序点向屏幕下方的像素偏移
     * @param framesPerSecond 播放帧率
     */
    record StructureAnimTiming(
            int loopStart, int loopLength, boolean pingPong, int ySort, int framesPerSecond) {

        /**
         * 校验循环区间与帧率。
         *
         * @throws IllegalArgumentException 若循环非法或帧率为负
         */
        public StructureAnimTiming {
            if (loopStart < 0 || loopLength <= 0 || framesPerSecond < 0) {
                throw new IllegalArgumentException(
                        "活动动画时序非法: " + loopStart + "+" + loopLength + " @" + framesPerSecond);
            }
        }
    }

    /**
     * 解析建筑叠加动画的循环区间、折返、{@code YSort} 与帧率。
     *
     * @param typeName 建筑类型名，可为 {@code null}
     * @param animName 动画逻辑名，可为 {@code null}
     * @param frameCount SHP 总帧数
     * @return 时序；缺省为从第 0 帧播放全部帧、15fps、不折返
     */
    default StructureAnimTiming structureAnimTiming(
            String typeName, String animName, int frameCount) {
        int frames = Math.max(1, frameCount);
        return new StructureAnimTiming(0, frames, false, 0, animRateFps(animName));
    }

    /**
     * 返回当前内容包解析得到的音效、EVA 语音与单位/武器音频目录。
     *
     * @return 只读音频目录，永不为 {@code null}
     */
    default RetailAudioCatalog audioCatalog() {
        return RetailAudioCatalog.EMPTY;
    }

    /**
     * 返回指定步兵类型的序列动作定义（来自 {@code art.ini} 的 {@code Sequence} 节）。
     *
     * @param typeName 单位类型名，不可为 {@code null}
     * @return 解析得到的步兵序列定义，无定义时为空
     */
    default Optional<InfantrySequence> infantrySequence(String typeName) {
        return Optional.empty();
    }

    /**
     * 返回指定建筑的建造动画（{@code Buildup} / {@code *mk.shp}）候选文件名列表。
     *
     * @param typeName 建筑类型名，不可为 {@code null}
     * @param theater 当前战区配置，可为 {@code null}
     * @return 按优先级排序的 SHP 候选文件名列表
     */
    default List<String> structureBuildupCandidates(String typeName, RetailTheaterProfile theater) {
        return List.of();
    }

    /**
     * 判断指定建筑或单位是否属于可建造科技等级（通常 {@code TechLevel} 在 {@code 1..10}）。
     *
     * @param typeName 类型名，不可为 {@code null}
     * @return 可在侧栏建造时返回 {@code true}
     */
    default boolean isPlayableBuildItem(String typeName) {
        return true;
    }

    /**
     * 步兵动作序列切片：描述 {@code Ready} 与 {@code Walk} 的起始帧、单朝向帧数与朝向步长。
     *
     * @param readyStart 待机动作起始帧
     * @param readyCount 待机动作帧数
     * @param readyFacingStride 待机动作每个朝向之间的帧距
     * @param walkStart 行走动作起始帧
     * @param walkCount 行走动作帧数
     * @param walkFacingStride 行走动作每个朝向之间的帧距
     */
    record InfantrySequence(
            int readyStart,
            int readyCount,
            int readyFacingStride,
            int walkStart,
            int walkCount,
            int walkFacingStride) {

        /**
         * 校验步兵动作序列帧索引与步长均为非负整数。
         *
         * @throws IllegalArgumentException 若任一参数为负
         */
        public InfantrySequence {
            if (readyStart < 0
                    || readyCount < 0
                    || readyFacingStride < 0
                    || walkStart < 0
                    || walkCount < 0
                    || walkFacingStride < 0) {
                throw new IllegalArgumentException("步兵序列参数不能为负");
            }
        }
    }
}
