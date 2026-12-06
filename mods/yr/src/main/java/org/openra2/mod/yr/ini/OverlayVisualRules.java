package org.openra2.mod.yr.ini;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** 解析地图覆层与地形物件的表现规则，包括 {@code [OverlayTypes]} 顺序表下标、矿石/宝石池选图、高低桥与道路地貌识别。 */
public final class OverlayVisualRules {

    /** 禁止实例化。 */
    private OverlayVisualRules() {}

    /**
     * 按 {@code [OverlayTypes]} 节的声明顺序建立从下标到逻辑类型名的映射。
     *
     * <p>地图 {@code [OverlayPack]} 保存的是有序表的稠密下标而非 INI 键名本身（空值条目跳过），因此必须保持读取顺序而非按数字键补洞。
     *
     * @param rules 规则文档，可为 {@code null}
     * @return 有序表下标到覆层类型名的不可变映射，永不为 {@code null}
     */
    public static Map<Integer, String> overlayTypeNames(IniDocument rules) {
        Map<Integer, String> names = new LinkedHashMap<>();
        if (rules == null) {
            return Map.of();
        }
        Optional<IniSection> section = rules.section("OverlayTypes");
        if (section.isEmpty()) {
            return Map.of();
        }
        List<String> keys = section.get().keyNames();
        int index = 0;
        for (int i = 0; i < keys.size(); i++) {
            String name = section.get().get(keys.get(i)).orElse("").strip();
            if (name.isEmpty()) {
                continue;
            }
            names.put(index, name);
            index++;
        }
        return Map.copyOf(names);
    }

    /**
     * 读取覆层类型规则节中的布尔标记。
     *
     * @param rules 规则文档，可为 {@code null}
     * @param typeName 覆层类型名，可为 {@code null}
     * @param flag 键名，可为 {@code null}
     * @return 标记开启时返回 {@code true}
     */
    public static boolean hasFlag(IniDocument rules, String typeName, String flag) {
        if (rules == null
                || typeName == null
                || typeName.isBlank()
                || flag == null
                || flag.isBlank()) {
            return false;
        }
        Optional<IniSection> section = rules.section(typeName);
        return section.isPresent() && section.get().getBoolean(flag, false);
    }

    /**
     * 判断覆层规则是否声明了 {@code Land=Road}，此类覆层需向下对齐半格高度。
     *
     * @param rules 规则文档，可为 {@code null}
     * @param typeName 覆层类型名，可为 {@code null}
     * @return 若为道路地貌覆层返回 {@code true}
     */
    public static boolean isRoadLand(IniDocument rules, String typeName) {
        if (rules == null || typeName == null || typeName.isBlank()) {
            return false;
        }
        Optional<IniSection> section = rules.section(typeName);
        if (section.isEmpty()) {
            return false;
        }
        String land = section.get().get("Land").orElse("").strip();
        return land.equalsIgnoreCase("Road");
    }

    /**
     * 判断覆层类型是否为跨于低格之上、需要抬升 4 级绘制的高架桥面。
     *
     * @param typeName 覆层类型名，可为 {@code null}
     * @return 若为高桥返回 {@code true}
     */
    public static boolean isHighBridge(String typeName) {
        if (typeName == null) {
            return false;
        }
        String lower = typeName.toLowerCase(Locale.ROOT);
        return lower.startsWith("bridge")
                && !lower.startsWith("bridgel")
                && !lower.contains("lobrdg");
    }

    /**
     * 判断覆层类型是否为低矮木桥或混凝土低桥段。
     *
     * @param typeName 覆层类型名，可为 {@code null}
     * @return 若为低桥返回 {@code true}
     */
    public static boolean isLowWoodenBridge(String typeName) {
        return typeName != null && typeName.toLowerCase(Locale.ROOT).startsWith("lobrdg");
    }

    /**
     * 为高桥完整跨段按等距单元格坐标挑选互换变体帧；地图通常仅写入组首帧 0 或 9。
     *
     * @param frame 覆层数据中的原始帧号
     * @param isoX 等距坐标 X
     * @param isoY 等距坐标 Y
     * @return 应绘制的帧号
     */
    public static int highBridgeFrame(int frame, int isoX, int isoY) {
        if (frame == 0 || frame == 9) {
            return frame + ((isoX + isoY * 2) & 3);
        }
        return frame;
    }

    /**
     * 判断地形物件规则是否标明会生成矿石（矿树）。
     *
     * @param rules 规则文档，可为 {@code null}
     * @param typeName 物件类型名，可为 {@code null}
     * @return 若配置 {@code SpawnsTiberium=yes} 返回 {@code true}
     */
    public static boolean isSpawnsTiberium(IniDocument rules, String typeName) {
        return hasFlag(rules, typeName, "SpawnsTiberium");
    }

    /**
     * 判断覆层是否按矿石或宝石规则进行池化换图与染色绘制。
     *
     * @param typeId {@code [OverlayTypes]} 有序表下标
     * @param typeName 类型名（规则回退）
     * @param rules 规则文档，可为 {@code null}
     * @return 若按矿石或宝石处理返回 {@code true}
     */
    public static boolean isTiberiumOverlay(int typeId, String typeName, IniDocument rules) {
        if (isRipariusId(typeId)
                || isCruentusId(typeId)
                || isViniferaId(typeId)
                || isAboreusId(typeId)) {
            return true;
        }
        return hasFlag(rules, typeName, "Tiberium");
    }

    /**
     * 为矿石或宝石从平地池或四向斜坡池中选择逻辑图像名。
     *
     * @param typeId {@code [OverlayTypes]} 有序表下标
     * @param typeName 类型名
     * @param rules 规则文档，可为 {@code null}
     * @param isoX 等距坐标 X
     * @param isoY 等距坐标 Y
     * @param rampType 所在地形图块坡型（1–4 表示四向斜坡，0 表示平地）
     * @return 逻辑图像名，永不为 {@code null}
     */
    public static String tiberiumPoolImage(
            int typeId, String typeName, IniDocument rules, int isoX, int isoY, int rampType) {
        String prefix = null;
        int poolSize = 0;
        if (isRipariusId(typeId)) {
            prefix = "TIB";
            poolSize = 20;
        } else if (isCruentusId(typeId)) {
            prefix = "GEM";
            poolSize = 12;
        } else if (isViniferaId(typeId)) {
            prefix = "TIB2_";
            poolSize = 20;
        } else if (isAboreusId(typeId)) {
            prefix = "TIB3_";
            poolSize = 20;
        }
        if (prefix != null) {
            int numImages = Math.min(12, poolSize);
            int numSlopes = poolSize - numImages;
            int cellProduct = isoX * isoY;
            int index;
            if (rampType >= 1 && rampType <= 4 && numSlopes >= 8) {
                index = numImages + Math.floorMod(cellProduct, 2) + (rampType - 1) * 2 + 1;
            } else {
                index = Math.floorMod(cellProduct, numImages) + 1;
            }
            return prefix + twoDigits(index);
        }
        if (rules != null && typeName != null && !typeName.isBlank()) {
            Optional<IniSection> section = rules.section(typeName);
            if (section.isPresent()) {
                String image = section.get().get("Image").orElse("").strip();
                if (!image.isEmpty()) {
                    return image;
                }
            }
        }
        return typeName == null ? "" : typeName;
    }

    /**
     * 返回地图存档矿石或宝石编号直接对应的原始图像名，用作阴影模板来源。
     *
     * @param typeId {@code [OverlayTypes]} 有序表下标
     * @param typeName 类型名回退
     * @param rules 规则文档，可为 {@code null}
     * @return 逻辑图像名，永不为 {@code null}
     */
    public static String tiberiumStoredImage(int typeId, String typeName, IniDocument rules) {
        if (isRipariusId(typeId)) {
            return "TIB" + twoDigits(typeId - 102 + 1);
        }
        if (isCruentusId(typeId)) {
            return "GEM" + twoDigits(typeId - 27 + 1);
        }
        if (isViniferaId(typeId)) {
            return "TIB2_" + twoDigits(typeId - 127 + 1);
        }
        if (isAboreusId(typeId)) {
            return "TIB3_" + twoDigits(typeId - 147 + 1);
        }
        if (rules != null && typeName != null && !typeName.isBlank()) {
            Optional<IniSection> section = rules.section(typeName);
            if (section.isPresent()) {
                String image = section.get().get("Image").orElse("").strip();
                if (!image.isEmpty()) {
                    return image;
                }
            }
        }
        return typeName == null ? "" : typeName;
    }

    /**
     * 判断覆盖层编号是否属于 Riparius 矿石图块范围。
     *
     * @param typeId 地图覆盖层类型编号
     * @return 若属于该矿石范围则返回 {@code true}
     */
    private static boolean isRipariusId(int typeId) {
        return typeId >= 102 && typeId <= 121;
    }

    /**
     * 判断覆盖层编号是否属于 Cruentus 矿石图块范围。
     *
     * @param typeId 地图覆盖层类型编号
     * @return 若属于该矿石范围则返回 {@code true}
     */
    private static boolean isCruentusId(int typeId) {
        return typeId >= 27 && typeId <= 38;
    }

    /**
     * 判断覆盖层编号是否属于 Vinifera 矿石图块范围。
     *
     * @param typeId 地图覆盖层类型编号
     * @return 若属于该矿石范围则返回 {@code true}
     */
    private static boolean isViniferaId(int typeId) {
        return typeId >= 127 && typeId <= 146;
    }

    /**
     * 判断覆盖层编号是否属于 Aboreus 矿石图块范围。
     *
     * @param typeId 地图覆盖层类型编号
     * @return 若属于该矿石范围则返回 {@code true}
     */
    private static boolean isAboreusId(int typeId) {
        return typeId >= 147 && typeId <= 166;
    }

    /**
     * 将非负整数格式化为至少两位数字的十进制字符串。
     *
     * @param value 待格式化的非负整数
     * @return 不足 10 时前补零的两位或多位字符串，永不为 {@code null}
     */
    private static String twoDigits(int value) {
        return value < 10 ? "0" + value : Integer.toString(value);
    }
}
