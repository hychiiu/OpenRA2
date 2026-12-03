package org.openra2.mod.yr.map;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * 原版剧场与其 INI、等距 MIX、调色盘和模板后缀的对应关系。
 *
 * @param theater 地图中的剧场名，例如 {@code TEMPERATE}
 * @param iniEntry 剧场图块表文件名，例如 {@code temperat.ini}
 * @param isoMix 等距模板所在的 MIX 名
 * @param paletteEntry 地形调色盘文件名
 * @param tileSuffix 模板后缀，例如 {@code .tem}
 */
public record TheaterProfile(
        String theater, String iniEntry, String isoMix, String paletteEntry, String tileSuffix) {

    /**
     * 校验剧场描述。
     *
     * @throws NullPointerException 若任一字段为 {@code null}
     * @throws IllegalArgumentException 若任一字段为空白
     */
    public TheaterProfile {
        Objects.requireNonNull(theater, "theater");
        Objects.requireNonNull(iniEntry, "iniEntry");
        Objects.requireNonNull(isoMix, "isoMix");
        Objects.requireNonNull(paletteEntry, "paletteEntry");
        Objects.requireNonNull(tileSuffix, "tileSuffix");
        if (theater.isBlank()
                || iniEntry.isBlank()
                || isoMix.isBlank()
                || paletteEntry.isBlank()
                || tileSuffix.isBlank()) {
            throw new IllegalArgumentException("剧场描述字段不能为空白");
        }
    }

    /** 温带剧场。 */
    public static final TheaterProfile TEMPERATE =
            new TheaterProfile("TEMPERATE", "temperat.ini", "isotemp.mix", "isotem.pal", ".tem");

    /** 雪地剧场。 */
    public static final TheaterProfile SNOW =
            new TheaterProfile("SNOW", "snow.ini", "isosnow.mix", "isosno.pal", ".sno");

    /** 城市剧场。 */
    public static final TheaterProfile URBAN =
            new TheaterProfile("URBAN", "urban.ini", "isourb.mix", "isourb.pal", ".urb");

    /** 沙漠剧场。 */
    public static final TheaterProfile DESERT =
            new TheaterProfile("DESERT", "desert.ini", "isodes.mix", "isodes.pal", ".des");

    /** 月球剧场。 */
    public static final TheaterProfile LUNAR =
            new TheaterProfile("LUNAR", "lunarmd.ini", "isolun.mix", "isolun.pal", ".lun");

    /** 新城市剧场。 */
    public static final TheaterProfile NEWURBAN =
            new TheaterProfile("NEWURBAN", "urbannmd.ini", "isoubn.mix", "isoubn.pal", ".ubn");

    /**
     * 按地图 {@code Theater} 字段识别剧场。
     *
     * @param theater 剧场名，不得为 {@code null}
     * @return 已知剧场；无法识别时为空
     * @throws NullPointerException 若 {@code theater} 为 {@code null}
     */
    public static Optional<TheaterProfile> find(String theater) {
        Objects.requireNonNull(theater, "theater");
        String folded = theater.strip().toUpperCase(Locale.ROOT);
        if (folded.isEmpty()) {
            return Optional.empty();
        }
        TheaterProfile[] known = {TEMPERATE, SNOW, URBAN, DESERT, LUNAR, NEWURBAN};
        for (int i = 0; i < known.length; i++) {
            if (known[i].theater.equals(folded)) {
                return Optional.of(known[i]);
            }
        }
        return Optional.empty();
    }

    /**
     * 按地图 {@code Theater} 字段取得剧场，无法识别时抛出异常。
     *
     * @param theater 剧场名，不得为 {@code null}
     * @return 剧场，永不为 {@code null}
     * @throws NullPointerException 若 {@code theater} 为 {@code null}
     * @throws IllegalArgumentException 若剧场未知
     */
    public static TheaterProfile require(String theater) {
        return find(theater).orElseThrow(() -> new IllegalArgumentException("不支持的剧场: " + theater));
    }
}
