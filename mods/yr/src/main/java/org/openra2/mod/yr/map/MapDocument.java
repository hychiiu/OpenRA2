package org.openra2.mod.yr.map;

import java.util.Objects;
import java.util.Optional;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniSection;

/**
 * 一份已经解析头信息的 RA2/YR 地图 INI 文档。
 *
 * <p>地形包 {@code [IsoMapPack5]} 的二进制解码由资源模块完成，以免内容模块依赖 {@code openra2-assets}。
 *
 * @param logicalName 逻辑名，例如 {@code IsleLand}
 * @param sourceLabel 来源说明，例如 {@code maps/IsleLand.yro}
 * @param theater 剧场名
 * @param size 全图矩形
 * @param localSize 可玩区域矩形
 * @param document 完整 INI 文档
 */
public record MapDocument(
        String logicalName,
        String sourceLabel,
        String theater,
        MapSize size,
        MapSize localSize,
        IniDocument document) {

    /**
     * 校验地图文档字段非空且有效。
     *
     * @throws NullPointerException 若任一引用字段为 {@code null}
     * @throws IllegalArgumentException 若名称、来源或剧场为空白
     */
    public MapDocument {
        Objects.requireNonNull(logicalName, "logicalName");
        Objects.requireNonNull(sourceLabel, "sourceLabel");
        Objects.requireNonNull(theater, "theater");
        Objects.requireNonNull(size, "size");
        Objects.requireNonNull(localSize, "localSize");
        Objects.requireNonNull(document, "document");
        if (logicalName.isBlank() || sourceLabel.isBlank() || theater.isBlank()) {
            throw new IllegalArgumentException("地图名称、来源或剧场不能为空白");
        }
    }

    /**
     * 返回本图对应的剧场配置描述。
     *
     * @return 剧场描述，永不为 {@code null}
     * @throws IllegalArgumentException 若剧场名未知
     */
    public TheaterProfile theaterProfile() {
        return TheaterProfile.require(theater);
    }

    /**
     * 查找一份可选 INI 节。
     *
     * @param name 节名，不得为 {@code null}
     * @return INI 节；不存在时为空
     * @throws NullPointerException 若 {@code name} 为 {@code null}
     */
    public Optional<IniSection> section(String name) {
        return document.section(name);
    }

    /**
     * 返回 {@code [IsoMapPack5]} 节。
     *
     * @return {@code [IsoMapPack5]} 节，永不为 {@code null}
     * @throws IllegalStateException 若该节不存在
     */
    public IniSection isoMapPack5() {
        return document.section("IsoMapPack5")
                .orElseThrow(() -> new IllegalStateException(sourceLabel + " 缺少 [IsoMapPack5] 节"));
    }
}
