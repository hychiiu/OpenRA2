package org.openra2.mod.yr.map;

import java.util.Objects;
import java.util.Optional;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniSection;

/**
 * 一份已经解析头信息的原版地图 INI。
 *
 * <p>地形包 {@code [IsoMapPack5]} 的二进制解码由资源模块完成，以免内容包依赖 {@code
 * openra2-assets}。本对象只保存在运行时内存中，不把地图正文写入仓库。
 *
 * @param logicalName 逻辑名，例如 {@code IsleLand}
 * @param sourceLabel 来源说明，例如 {@code maps/IsleLand.yro}
 * @param theater 剧场名
 * @param size 全图矩形
 * @param localSize 可玩区域矩形
 * @param document 完整 INI 文档
 */
public record YrMapDocument(
        String logicalName,
        String sourceLabel,
        String theater,
        MapSize size,
        MapSize localSize,
        IniDocument document) {

    /**
     * 校验地图文档。
     *
     * @throws NullPointerException 若任一引用字段为 {@code null}
     * @throws IllegalArgumentException 若名称为空白
     */
    public YrMapDocument {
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
     * 返回本图对应的剧场描述。
     *
     * @return 剧场，永不为 {@code null}
     * @throws IllegalArgumentException 若剧场未知
     */
    public TheaterProfile theaterProfile() {
        return TheaterProfile.require(theater);
    }

    /**
     * 查找一份可选节。
     *
     * @param name 节名，不得为 {@code null}
     * @return 节；不存在时为空
     * @throws NullPointerException 若 {@code name} 为 {@code null}
     */
    public Optional<IniSection> section(String name) {
        return document.section(name);
    }

    /**
     * 返回 {@code [IsoMapPack5]} 节。
     *
     * @return 节，永不为 {@code null}
     * @throws IllegalStateException 若该节不存在
     */
    public IniSection isoMapPack5() {
        return document.section("IsoMapPack5")
                .orElseThrow(() -> new IllegalStateException(sourceLabel + " 缺少 [IsoMapPack5] 节"));
    }
}
