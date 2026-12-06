package org.openra2.mod.retail;

import java.util.List;
import java.util.Objects;

/**
 * 原版战区配置与对应调色盘、模板扩展名及 INI 候选表的只读描述。
 *
 * @param theater 战区逻辑名称，例如 {@code TEMPERATE}，不得为 {@code null} 或空白
 * @param iniEntry 主战区图块表文件名，例如 {@code temperat.ini}，不得为 {@code null} 或空白
 * @param isoMix 地形模板主 MIX 档案名，例如 {@code isotemp.mix}，不得为 {@code null} 或空白
 * @param paletteEntry 地形调色盘文件名，例如 {@code isotem.pal}，不得为 {@code null} 或空白
 * @param overlayPaletteEntry 覆层与矿石调色盘文件名，例如 {@code temperat.pal}，不得为 {@code null} 或空白
 * @param tileSuffix 模板文件扩展名，例如 {@code .tem}，不得为 {@code null} 或空白
 * @param iniCandidates 按优先顺序排列的战区图块表候选文件名列表，不得为 {@code null} 或空
 * @param newTheaterChar {@code NewTheater=yes} 精灵使用的战区标识字母
 */
public record RetailTheaterProfile(
        String theater,
        String iniEntry,
        String isoMix,
        String paletteEntry,
        String overlayPaletteEntry,
        String tileSuffix,
        List<String> iniCandidates,
        char newTheaterChar) {

    /**
     * 校验战区描述字段并固化候选列表。
     *
     * @throws NullPointerException 若任一引用字段为 {@code null}
     * @throws IllegalArgumentException 若字符串字段空白或候选列表为空
     */
    public RetailTheaterProfile {
        Objects.requireNonNull(theater, "theater");
        Objects.requireNonNull(iniEntry, "iniEntry");
        Objects.requireNonNull(isoMix, "isoMix");
        Objects.requireNonNull(paletteEntry, "paletteEntry");
        Objects.requireNonNull(overlayPaletteEntry, "overlayPaletteEntry");
        Objects.requireNonNull(tileSuffix, "tileSuffix");
        Objects.requireNonNull(iniCandidates, "iniCandidates");
        if (theater.isBlank()
                || iniEntry.isBlank()
                || isoMix.isBlank()
                || paletteEntry.isBlank()
                || overlayPaletteEntry.isBlank()
                || tileSuffix.isBlank()) {
            throw new IllegalArgumentException("战区配置文本字段不能为空白");
        }
        iniCandidates = List.copyOf(iniCandidates);
        if (iniCandidates.isEmpty()) {
            throw new IllegalArgumentException("战区图块表候选文件列表不能为空");
        }
    }
}
