package org.openra2.mod.yr.ini;

import java.util.Optional;

/** 解析地图预放载具与飞机的图像名、体素标志、阴影节下标、朝向帧与桥上标志。 */
public final class UnitVisualRules {

    /** 禁止实例化。 */
    private UnitVisualRules() {}

    /**
     * 按规则与艺术表解析单位的逻辑图像名。
     *
     * @param typeName 单位类型名
     * @param rules 规则文档，可为 {@code null}
     * @param art 艺术表文档，可为 {@code null}
     * @return 逻辑图像名
     */
    public static String unitImageName(String typeName, IniDocument rules, IniDocument art) {
        String image = typeName;
        if (rules != null) {
            Optional<IniSection> section = rules.section(typeName);
            if (section.isPresent()) {
                String listed = section.get().get("Image").orElse("").strip();
                if (!listed.isEmpty()) {
                    image = listed;
                }
            }
        }
        if (art != null) {
            Optional<IniSection> section = art.section(typeName);
            if (section.isEmpty()) {
                section = art.section(image);
            }
            if (section.isPresent()) {
                String listed = section.get().get("Image").orElse("").strip();
                if (!listed.isEmpty()) {
                    image = listed;
                }
            }
        }
        return image;
    }

    /**
     * 判断单位是否以体素模型绘制（读取艺术节 {@code Voxel=yes}）。
     *
     * @param typeName 类型名
     * @param image 图像名
     * @param art 艺术表文档，可为 {@code null}
     * @return 若以体素绘制返回 {@code true}
     */
    public static boolean unitIsVoxel(String typeName, String image, IniDocument art) {
        Optional<IniSection> section = artSection(art, typeName, image);
        return section.isPresent() && section.get().getBoolean("Voxel", false);
    }

    /**
     * 读取体素单位艺术节声明的阴影投射 limb 下标（{@code ShadowIndex}，缺省 0）。
     *
     * @param art 艺术表文档，可为 {@code null}
     * @param typeName 类型名
     * @param image 图像名
     * @return 非负阴影 section 下标
     */
    public static int voxelShadowSection(IniDocument art, String typeName, String image) {
        Optional<IniSection> section = artSection(art, typeName, image);
        if (section.isEmpty()) {
            return 0;
        }
        return Math.max(0, section.get().getInt("ShadowIndex", 0));
    }

    /**
     * 按先类型名后图像名的顺序查找对象艺术节。
     *
     * @param art 艺术表文档，可为 {@code null}
     * @param typeName 类型名
     * @param image 图像名
     * @return 匹配的艺术节；不存在时为空
     */
    public static Optional<IniSection> artSection(IniDocument art, String typeName, String image) {
        if (art == null) {
            return Optional.empty();
        }
        if (typeName != null && !typeName.isBlank()) {
            Optional<IniSection> section = art.section(typeName);
            if (section.isPresent()) {
                return section;
            }
        }
        if (image != null && !image.isBlank()) {
            return art.section(image);
        }
        return Optional.empty();
    }

    /**
     * 为 SHP 载具或飞机根据朝向与艺术节步态/朝向参数计算静置帧号。
     *
     * @param artSection 单位艺术节，可空
     * @param direction 0–255 朝向角
     * @param frameCount SHP 总帧数
     * @return 帧号；越界时返回 0
     */
    public static int shpVehicleFrame(
            Optional<IniSection> artSection, int direction, int frameCount) {
        int facings = 0;
        int startStand = 0;
        int standing = 0;
        int startWalk = 0;
        int walk = 0;
        if (artSection != null && artSection.isPresent()) {
            IniSection section = artSection.get();
            facings = section.getInt("Facings", 0);
            startStand = section.getInt("StartStandFrame", 0);
            standing = section.getInt("StandingFrames", 0);
            startWalk = section.getInt("StartWalkFrame", 0);
            walk = section.getInt("WalkFrames", 0);
        }
        int frameOffset = 0;
        int facing = direction & 0xFF;
        if (facings == 8) {
            frameOffset = (facing / 32) + 1;
            if (frameOffset >= 8) {
                frameOffset -= 8;
            }
        } else if (facings == 32) {
            frameOffset = facing / 8 + 5;
            if (frameOffset >= 32) {
                frameOffset -= 32;
            }
        }
        int frame;
        if (standing == 0 && startStand == 0 && walk > 0) {
            frame = startWalk + frameOffset * walk;
        } else if (standing == 0 && startStand == 0 && walk == 0) {
            frame = startWalk + frameOffset;
        } else if (standing == 0 && startStand > 0) {
            frame = startStand + frameOffset;
        } else {
            frame = startStand + frameOffset * standing;
        }
        if (frame < 0 || frame >= frameCount) {
            return 0;
        }
        return frame;
    }

    /**
     * 解析 {@code [Units]} 或 {@code [Aircraft]} 记录行的桥上标志（下标 10）。
     *
     * @param fields 已按逗号拆分的字段，可为 {@code null}
     * @return 若处于桥面上返回 {@code true}
     */
    public static boolean unitOnBridge(String[] fields) {
        return fields != null && fields.length > 10 && "1".equals(fields[10].strip());
    }

    /**
     * 解析 {@code [Units]} 或 {@code [Aircraft]} 记录行的朝向字段（下标 5），截取低 8 位。
     *
     * @param fields 已按逗号拆分的字段，可为 {@code null}
     * @return 0–255 朝向；缺失或非法时返回 0
     */
    public static int parseUnitDirection(String[] fields) {
        if (fields == null || fields.length < 6) {
            return 0;
        }
        try {
            return Integer.parseInt(fields[5].strip()) & 0xFF;
        } catch (NumberFormatException ex) {
            return 0;
        }
    }
}
