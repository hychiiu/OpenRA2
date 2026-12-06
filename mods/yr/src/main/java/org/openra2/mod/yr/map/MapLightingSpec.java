package org.openra2.mod.yr.map;

import java.util.Objects;
import java.util.Optional;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniSection;

/**
 * 封装从地图 {@code [Lighting]} 与规则 {@code [AudioVisual]} 读取的环境加光配置参数。
 *
 * @param ambient 环境光系数
 * @param ground 地表系数
 * @param level 高度倍率
 * @param red 红通道倍率
 * @param green 绿通道倍率
 * @param blue 蓝通道倍率
 * @param extraUnitLight 载具额外照明
 * @param extraAircraftLight 飞机额外照明
 */
public record MapLightingSpec(
        double ambient,
        double ground,
        double level,
        double red,
        double green,
        double blue,
        double extraUnitLight,
        double extraAircraftLight) {

    /**
     * 从地图 {@code [Lighting]} 与规则 {@code [AudioVisual]} 读取光照配置参数。
     *
     * @param document 地图文档，不得为 {@code null}
     * @param rules 规则文档，可为 {@code null}
     * @return 光照参数配置，永不为 {@code null}
     * @throws NullPointerException 若 {@code document} 为 {@code null}
     */
    public static MapLightingSpec from(MapDocument document, IniDocument rules) {
        Objects.requireNonNull(document, "document");
        return fromSections(
                document.section("Lighting"),
                rules == null ? Optional.empty() : rules.section("AudioVisual"));
    }

    /**
     * 从已解析的 {@code [Lighting]} 与 {@code [AudioVisual]} 节构造光照配置参数。
     *
     * @param lighting 地图光照节，可为空
     * @param audio 规则视听节，可为空
     * @return 光照参数配置，永不为 {@code null}
     */
    public static MapLightingSpec fromSections(
            Optional<IniSection> lighting, Optional<IniSection> audio) {
        Optional<IniSection> light = lighting == null ? Optional.empty() : lighting;
        Optional<IniSection> audiovisual = audio == null ? Optional.empty() : audio;
        return new MapLightingSpec(
                readDouble(light, "Ambient", 1.0),
                readDouble(light, "Ground", 0.0),
                readDouble(light, "Level", 0.0),
                readDouble(light, "Red", 1.0),
                readDouble(light, "Green", 1.0),
                readDouble(light, "Blue", 1.0),
                readDouble(audiovisual, "ExtraUnitLight", 0.0),
                readDouble(audiovisual, "ExtraAircraftLight", 0.0));
    }

    /**
     * 从可选 INI 节中读取指定键的双精度浮点值。
     *
     * @param section 目标 INI 节容器
     * @param key 配置键名
     * @param fallback 键缺失、为空或格式非法时使用的默认值
     * @return 解析得到的浮点数或回退默认值
     */
    private static double readDouble(Optional<IniSection> section, String key, double fallback) {
        if (section.isEmpty()) {
            return fallback;
        }
        Optional<String> raw = section.get().get(key);
        if (raw.isEmpty() || raw.get().isBlank()) {
            return fallback;
        }
        try {
            return Double.parseDouble(raw.get().strip());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
