package org.openra2.mod.retail;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 由内容包从官方零售地图文件中解析出的完整结构化地图规格，不向运行时暴露原版 INI 节点细节。
 *
 * @param logicalName 逻辑名，例如 {@code IsleLand}
 * @param sourceLabel 相对零售目录的来源描述，例如 {@code maps/IsleLand.yro}
 * @param displayName 地图展示名称，缺失时回退为 {@code logicalName}
 * @param theater 所属战区配置档案
 * @param size 全图矩形边界
 * @param localSize 可玩区域矩形边界
 * @param isoMapPack5 {@code [IsoMapPack5]} 编号 Base64 分片载荷
 * @param overlayPack 可选的 {@code [OverlayPack]} 编号 Base64 分片载荷
 * @param overlayDataPack 可选的 {@code [OverlayDataPack]} 编号 Base64 分片载荷
 * @param hasTerrainSectionEntries 地图文件中 {@code [Terrain]} 节是否包含键记录
 * @param terrainObjects {@code [Terrain]} 中的树木、矿树与地形物件列表
 * @param structures {@code [Structures]} 中的预放建筑列表
 * @param units {@code [Units]} 中的预放地面载具列表
 * @param aircraft {@code [Aircraft]} 中的预放飞行器列表
 * @param waypoints {@code [Waypoints]} 中的玩家出生点与路径点列表
 * @param lighting {@code [Lighting]} 节环境光照覆盖参数
 */
public record RetailMapSpec(
        String logicalName,
        String sourceLabel,
        String displayName,
        RetailTheaterProfile theater,
        RetailMapBounds size,
        RetailMapBounds localSize,
        NumberedChunks isoMapPack5,
        Optional<NumberedChunks> overlayPack,
        Optional<NumberedChunks> overlayDataPack,
        boolean hasTerrainSectionEntries,
        List<TerrainObjectPlacement> terrainObjects,
        List<StructurePlacement> structures,
        List<UnitPlacement> units,
        List<UnitPlacement> aircraft,
        List<Waypoint> waypoints,
        LightingOverrides lighting) {

    /**
     * 校验地图规格字段并固化只读集合。
     *
     * @throws NullPointerException 若任一引用字段为 {@code null}
     * @throws IllegalArgumentException 若名称或来源为空白
     */
    public RetailMapSpec {
        Objects.requireNonNull(logicalName, "logicalName");
        Objects.requireNonNull(sourceLabel, "sourceLabel");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(theater, "theater");
        Objects.requireNonNull(size, "size");
        Objects.requireNonNull(localSize, "localSize");
        Objects.requireNonNull(isoMapPack5, "isoMapPack5");
        Objects.requireNonNull(overlayPack, "overlayPack");
        Objects.requireNonNull(overlayDataPack, "overlayDataPack");
        Objects.requireNonNull(terrainObjects, "terrainObjects");
        Objects.requireNonNull(structures, "structures");
        Objects.requireNonNull(units, "units");
        Objects.requireNonNull(aircraft, "aircraft");
        Objects.requireNonNull(waypoints, "waypoints");
        Objects.requireNonNull(lighting, "lighting");
        if (logicalName.isBlank() || sourceLabel.isBlank() || displayName.isBlank()) {
            throw new IllegalArgumentException("地图逻辑名、来源描述和展示名称均不能为空白");
        }
        terrainObjects = List.copyOf(terrainObjects);
        structures = List.copyOf(structures);
        units = List.copyOf(units);
        aircraft = List.copyOf(aircraft);
        waypoints = List.copyOf(waypoints);
    }

    /** 节内编号 Base64 分片载荷。 */
    public static final class NumberedChunks {

        private final int[] numbers;
        private final String[] payloads;

        /**
         * 校验并复制编号与文本分片数组。
         *
         * @param numbers 按出现顺序排列的整数分片编号数组，不得为 {@code null} 或空
         * @param payloads 对应的 Base64 文本分片数组，不得为 {@code null} 且长度须与 {@code numbers} 相等
         * @throws NullPointerException 若数组或元素为 {@code null}
         * @throws IllegalArgumentException 若数组为空、长度不一致或分片为空白
         */
        public NumberedChunks(int[] numbers, String[] payloads) {
            Objects.requireNonNull(numbers, "numbers");
            Objects.requireNonNull(payloads, "payloads");
            if (numbers.length == 0 || numbers.length != payloads.length) {
                throw new IllegalArgumentException("编号分片数组必须非空且长度相等");
            }
            this.numbers = numbers.clone();
            this.payloads = new String[payloads.length];
            for (int i = 0; i < payloads.length; i++) {
                String value = Objects.requireNonNull(payloads[i], "payload").strip();
                if (value.isEmpty()) {
                    throw new IllegalArgumentException("编号 " + numbers[i] + " 的分片不能为空");
                }
                this.payloads[i] = value;
            }
        }

        /**
         * 返回编号数组副本。
         *
         * @return 分片编号数组，永不为 {@code null}
         */
        public int[] numbers() {
            return numbers.clone();
        }

        /**
         * 返回 Base64 文本分片数组副本。
         *
         * @return 文本分片数组，永不为 {@code null}
         */
        public String[] payloads() {
            return payloads.clone();
        }
    }

    /**
     * {@code [Terrain]} 节中的地形物件放置记录。
     *
     * @param isoX 等距 X 坐标
     * @param isoY 等距 Y 坐标
     * @param typeName 物件类型名称，不得为 {@code null} 或空白
     */
    public record TerrainObjectPlacement(int isoX, int isoY, String typeName) {

        /**
         * 校验物件类型名称非空白。
         *
         * @throws NullPointerException 若 {@code typeName} 为 {@code null}
         * @throws IllegalArgumentException 若 {@code typeName} 为空白
         */
        public TerrainObjectPlacement {
            Objects.requireNonNull(typeName, "typeName");
            if (typeName.isBlank()) {
                throw new IllegalArgumentException("地形物件类型名称不能为空白");
            }
        }
    }

    /**
     * {@code [Structures]} 节中的预放建筑记录。
     *
     * @param owner 所属方名称，不得为 {@code null}
     * @param typeName 建筑规则类型名称，不得为 {@code null} 或空白
     * @param health 0–256 刻度的生命值
     * @param isoX 等距 X 坐标
     * @param isoY 等距 Y 坐标
     */
    public record StructurePlacement(
            String owner, String typeName, int health, int isoX, int isoY) {

        /**
         * 校验建筑字段有效。
         *
         * @throws NullPointerException 若 {@code owner} 或 {@code typeName} 为 {@code null}
         * @throws IllegalArgumentException 若 {@code typeName} 为空白
         */
        public StructurePlacement {
            Objects.requireNonNull(owner, "owner");
            Objects.requireNonNull(typeName, "typeName");
            if (typeName.isBlank()) {
                throw new IllegalArgumentException("建筑类型名称不能为空白");
            }
        }
    }

    /**
     * {@code [Units]} 或 {@code [Aircraft]} 节中的预放单位记录。
     *
     * @param owner 所属方名称，不得为 {@code null}
     * @param typeName 单位规则类型名称，不得为 {@code null} 或空白
     * @param health 0–256 刻度的生命值
     * @param isoX 等距 X 坐标
     * @param isoY 等距 Y 坐标
     * @param direction 0–255 离散朝向角
     * @param onBridge 是否位于桥梁之上
     */
    public record UnitPlacement(
            String owner,
            String typeName,
            int health,
            int isoX,
            int isoY,
            int direction,
            boolean onBridge) {

        /**
         * 校验单位字段有效。
         *
         * @throws NullPointerException 若 {@code owner} 或 {@code typeName} 为 {@code null}
         * @throws IllegalArgumentException 若 {@code typeName} 为空白
         */
        public UnitPlacement {
            Objects.requireNonNull(owner, "owner");
            Objects.requireNonNull(typeName, "typeName");
            if (typeName.isBlank()) {
                throw new IllegalArgumentException("单位类型名称不能为空白");
            }
            direction = direction & 0xFF;
        }
    }

    /**
     * {@code [Waypoints]} 节中的路径点或出生点记录。
     *
     * @param index 路径点编号
     * @param isoX 等距 X 坐标
     * @param isoY 等距 Y 坐标
     */
    public record Waypoint(int index, int isoX, int isoY) {}

    /**
     * 地图 {@code [Lighting]} 节环境光参数覆盖值。
     *
     * @param ambient 环境光系数
     * @param ground 地表系数
     * @param level 高度倍率
     * @param red 红通道倍率
     * @param green 绿通道倍率
     * @param blue 蓝通道倍率
     */
    public record LightingOverrides(
            double ambient, double ground, double level, double red, double green, double blue) {}
}
