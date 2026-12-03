package org.openra2.mod.yr.ini;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 一种单位或建筑在艺术表中的只读记录。
 *
 * <p>本记录只描述图像名、占地、建造动画、活动动画和生产图标名，不进入 {@link org.openra2.core.api.UnitRules}。
 *
 * @param logicalId 逻辑名称，与规则表一致
 * @param image 艺术节中的 {@code Image}，未写时等于逻辑名称
 * @param newTheater 是否启用剧院字母替换
 * @param footprintWidth 占地宽度
 * @param footprintHeight 占地高度
 * @param buildup 建造动画逻辑名；没有时为空字符串
 * @param activeAnim 活动动画逻辑名；没有时为空字符串
 * @param cameo 生产图标逻辑名；没有时为空字符串
 * @param altCameo 备用生产图标逻辑名；没有时为空字符串
 */
public record YrArtEntry(
        String logicalId,
        String image,
        boolean newTheater,
        int footprintWidth,
        int footprintHeight,
        String buildup,
        String activeAnim,
        String cameo,
        String altCameo) {

    /**
     * 校验字段。
     *
     * @throws NullPointerException 若字符串字段为 {@code null}
     * @throws IllegalArgumentException 若名称为空白或占地不是正数
     */
    public YrArtEntry {
        Objects.requireNonNull(logicalId, "logicalId");
        Objects.requireNonNull(image, "image");
        Objects.requireNonNull(buildup, "buildup");
        Objects.requireNonNull(activeAnim, "activeAnim");
        Objects.requireNonNull(cameo, "cameo");
        Objects.requireNonNull(altCameo, "altCameo");
        if (logicalId.isBlank()) {
            throw new IllegalArgumentException("逻辑名称不能为空白");
        }
        if (image.isBlank()) {
            throw new IllegalArgumentException("图像名不能为空白");
        }
        if (footprintWidth <= 0 || footprintHeight <= 0) {
            throw new IllegalArgumentException("占地必须为正: " + footprintWidth + "x" + footprintHeight);
        }
    }

    /**
     * 返回温带完成态主体 SHP 的查找顺序。
     *
     * @return 文件名列表，永不为 {@code null}
     */
    public List<String> temperateIdleNames() {
        return TheaterSpriteNames.temperateCandidates(image, newTheater);
    }

    /**
     * 返回温带建造动画 SHP 的查找顺序；没有建造动画时为空列表。
     *
     * @return 文件名列表，永不为 {@code null}
     */
    public List<String> temperateBuildupNames() {
        if (buildup.isBlank()) {
            return List.of();
        }
        return TheaterSpriteNames.temperateCandidates(buildup, newTheater);
    }

    /**
     * 返回温带活动动画 SHP 的查找顺序；没有活动动画时为空列表。
     *
     * @return 文件名列表，永不为 {@code null}
     */
    public List<String> temperateActiveAnimNames() {
        if (activeAnim.isBlank()) {
            return List.of();
        }
        return TheaterSpriteNames.temperateCandidates(activeAnim, newTheater);
    }

    /**
     * 返回生产图标文件名（小写，带 {@code .shp} 后缀）；没有图标时为空字符串。
     *
     * @return 文件名，永不为 {@code null}
     */
    public String cameoFileName() {
        return spriteFileName(cameo);
    }

    /**
     * 返回备用生产图标文件名（小写，带 {@code .shp} 后缀）；没有图标时为空字符串。
     *
     * @return 文件名，永不为 {@code null}
     */
    public String altCameoFileName() {
        return spriteFileName(altCameo);
    }

    /**
     * 把艺术表中的图标逻辑名转成 MIX 内文件名。
     *
     * @param logical 逻辑名
     * @return 文件名；空白时为空字符串
     */
    private static String spriteFileName(String logical) {
        if (logical.isBlank()) {
            return "";
        }
        String folded = logical.toLowerCase(Locale.ROOT);
        if (folded.endsWith(".shp")) {
            return folded;
        }
        return folded + ".shp";
    }
}
