package org.openra2.mod.yr.map;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniSection;

/**
 * 一份剧场 {@code temperat.ini} 风格的图块表。
 *
 * <p>IsoMapPack5 中的图块编号是把 {@code TileSet0000} 起各节的 {@code TilesInSet} 按顺序累加后的线性下标。{@code
 * TilesInSet} 为 0 的占位节不占用编号。每个编号再对应 {@code FileName} 加上从 01 起的两位序号和剧场后缀，例如 {@code shore03.tem}。
 */
public final class TheaterTilesets {

    private final TheaterProfile profile;
    private final int waterSet;
    private final int blackTile;
    private final int waterCliffs;
    private final int clearTile;
    private final int roughTile;
    private final int clearToRoughLat;
    private final int sandTile;
    private final int clearToSandLat;
    private final int greenTile;
    private final int clearToGreenLat;
    private final int paveTile;
    private final int clearToPaveLat;
    private final int cliffSet;
    private final int shorePieces;
    private final int rampBase;
    private final int slopeSetPieces;
    private final int cliffRamps;
    private final int waterBridge;
    private final int pavedRoads;
    private final int medians;
    private final int miscPaveTile;
    private final TileSet[] sets;

    /**
     * 从剧场 INI 文档构造图块表。
     *
     * @param profile 剧场，不得为 {@code null}
     * @param document 剧场 INI，不得为 {@code null}
     * @return 图块表，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若找不到连续的 {@code TileSet0000} 节
     */
    public static TheaterTilesets parse(TheaterProfile profile, IniDocument document) {
        Objects.requireNonNull(profile, "profile");
        Objects.requireNonNull(document, "document");
        IniSection general = document.section("General").orElse(null);
        int waterSet = generalInt(general, "WaterSet");
        int blackTile = generalInt(general, "BlackTile");
        int waterCliffs = generalInt(general, "WaterCliffs");
        int clearTile = generalInt(general, "ClearTile");
        int roughTile = generalInt(general, "RoughTile");
        int clearToRoughLat = generalInt(general, "ClearToRoughLat");
        int sandTile = generalInt(general, "SandTile");
        int clearToSandLat = generalInt(general, "ClearToSandLat");
        int greenTile = generalInt(general, "GreenTile");
        int clearToGreenLat = generalInt(general, "ClearToGreenLat");
        int paveTile = generalInt(general, "PaveTile");
        int clearToPaveLat = generalInt(general, "ClearToPaveLat");
        int cliffSet = generalInt(general, "CliffSet");
        int shorePieces = generalInt(general, "ShorePieces");
        int rampBase = generalInt(general, "RampBase");
        int slopeSetPieces = generalInt(general, "SlopeSetPieces");
        int cliffRamps = generalInt(general, "CliffRamps");
        int waterBridge = generalInt(general, "WaterBridge");
        int pavedRoads = generalInt(general, "PavedRoads");
        int medians = generalInt(general, "Medians");
        int miscPaveTile = generalInt(general, "MiscPaveTile");
        List<TileSet> collected = new ArrayList<>();
        for (int index = 0; ; index++) {
            String name = "TileSet" + fourDigits(index);
            Optional<IniSection> section = document.section(name);
            if (section.isEmpty()) {
                break;
            }
            collected.add(parseSet(index, section.get()));
        }
        if (collected.isEmpty()) {
            throw new IllegalArgumentException("剧场 INI 中没有 TileSet0000 节");
        }
        return new TheaterTilesets(
                profile,
                waterSet,
                blackTile,
                waterCliffs,
                clearTile,
                roughTile,
                clearToRoughLat,
                sandTile,
                clearToSandLat,
                greenTile,
                clearToGreenLat,
                paveTile,
                clearToPaveLat,
                cliffSet,
                shorePieces,
                rampBase,
                slopeSetPieces,
                cliffRamps,
                waterBridge,
                pavedRoads,
                medians,
                miscPaveTile,
                collected.toArray(TileSet[]::new));
    }

    /**
     * 保存已解析的图块表。
     *
     * @param profile 剧场
     * @param waterSet 水域图块集编号，未知时为 -1
     * @param blackTile 黑色占位图块集编号，未知时为 -1
     * @param waterCliffs 水崖图块集编号，未知时为 -1
     * @param clearTile 空地底图块集，未知时为 -1
     * @param roughTile 粗糙底图块集，未知时为 -1
     * @param clearToRoughLat 空地与粗糙的过渡图块集，未知时为 -1
     * @param sandTile 沙地底图块集，未知时为 -1
     * @param clearToSandLat 空地与沙地的过渡图块集，未知时为 -1
     * @param greenTile 绿地底图块集，未知时为 -1
     * @param clearToGreenLat 沙地与绿地的过渡图块集，未知时为 -1
     * @param paveTile 铺装底图块集，未知时为 -1
     * @param clearToPaveLat 铺装过渡图块集，未知时为 -1
     * @param cliffSet 悬崖图块集，未知时为 -1
     * @param shorePieces 岸线图块集，未知时为 -1
     * @param rampBase 坡道底图块集，未知时为 -1
     * @param slopeSetPieces 斜坡零件图块集，未知时为 -1
     * @param cliffRamps 悬崖坡道图块集，未知时为 -1
     * @param waterBridge 水桥图块集，未知时为 -1
     * @param pavedRoads 铺装道路图块集，未知时为 -1
     * @param medians 道路隔离带图块集，未知时为 -1
     * @param miscPaveTile 其他铺装图块集，未知时为 -1
     * @param sets 按节号排列的图块集
     */
    private TheaterTilesets(
            TheaterProfile profile,
            int waterSet,
            int blackTile,
            int waterCliffs,
            int clearTile,
            int roughTile,
            int clearToRoughLat,
            int sandTile,
            int clearToSandLat,
            int greenTile,
            int clearToGreenLat,
            int paveTile,
            int clearToPaveLat,
            int cliffSet,
            int shorePieces,
            int rampBase,
            int slopeSetPieces,
            int cliffRamps,
            int waterBridge,
            int pavedRoads,
            int medians,
            int miscPaveTile,
            TileSet[] sets) {
        this.profile = profile;
        this.waterSet = waterSet;
        this.blackTile = blackTile;
        this.waterCliffs = waterCliffs;
        this.clearTile = clearTile;
        this.roughTile = roughTile;
        this.clearToRoughLat = clearToRoughLat;
        this.sandTile = sandTile;
        this.clearToSandLat = clearToSandLat;
        this.greenTile = greenTile;
        this.clearToGreenLat = clearToGreenLat;
        this.paveTile = paveTile;
        this.clearToPaveLat = clearToPaveLat;
        this.cliffSet = cliffSet;
        this.shorePieces = shorePieces;
        this.rampBase = rampBase;
        this.slopeSetPieces = slopeSetPieces;
        this.cliffRamps = cliffRamps;
        this.waterBridge = waterBridge;
        this.pavedRoads = pavedRoads;
        this.medians = medians;
        this.miscPaveTile = miscPaveTile;
        this.sets = sets;
    }

    /**
     * 返回所属剧场。
     *
     * @return 剧场，永不为 {@code null}
     */
    public TheaterProfile profile() {
        return profile;
    }

    /**
     * 返回已解析的图块集数量。
     *
     * @return 节数
     */
    public int setCount() {
        return sets.length;
    }

    /**
     * 返回指定节号的图块集。
     *
     * @param index 节号
     * @return 图块集；节号越界时为空
     */
    public Optional<TileSet> set(int index) {
        if (index < 0 || index >= sets.length) {
            return Optional.empty();
        }
        return Optional.of(sets[index]);
    }

    /**
     * 按图块集节号和从 1 起的模板序号解析条目。
     *
     * @param setIndex 图块集节号
     * @param fileIndex 从 1 起的模板序号
     * @return 解析结果；节不存在、占位或序号越界时为空
     */
    public Optional<ResolvedTile> resolveSetFile(int setIndex, int fileIndex) {
        Optional<TileSet> maybe = set(setIndex);
        if (maybe.isEmpty()) {
            return Optional.empty();
        }
        TileSet tileSet = maybe.get();
        if (tileSet.tilesInSet() <= 0 || fileIndex <= 0 || fileIndex > tileSet.tilesInSet()) {
            return Optional.empty();
        }
        String entry =
                tileSet.fileName().toLowerCase(Locale.ROOT)
                        + twoDigits(fileIndex)
                        + profile.tileSuffix();
        return Optional.of(
                new ResolvedTile(
                        tileSet.index(),
                        tileSet.fileName(),
                        entry,
                        fileIndex,
                        isBlocked(tileSet, entry)));
    }

    /**
     * 水域图块集节号，未知时为 {@code -1}。
     *
     * @return 节号
     */
    public int waterSet() {
        return waterSet;
    }

    /**
     * 水崖图块集节号，未知时为 {@code -1}。
     *
     * @return 节号
     */
    public int waterCliffs() {
        return waterCliffs;
    }

    /**
     * 空地底图块集节号，未知时为 {@code -1}。
     *
     * @return 节号
     */
    public int clearTile() {
        return clearTile;
    }

    /**
     * 返回游戏在未写入、或编号为 {@code 0xFFFF} 的 IsoMapPack 格子上使用的缺省空地图块，即线性编号 0。
     *
     * <p>{@link #resolve(int)} 仍把 {@code 0xFFFF} 视为无法解析的占位编号。把缺格还原成空地是地图加载的约定，由调用方完成。
     *
     * @return 解析结果；图块表没有编号 0 时为空
     */
    public Optional<ResolvedTile> defaultClearTile() {
        return resolve(0);
    }

    /**
     * 粗糙底图块集节号，未知时为 {@code -1}。
     *
     * @return 节号
     */
    public int roughTile() {
        return roughTile;
    }

    /**
     * 空地与粗糙的过渡图块集节号，未知时为 {@code -1}。
     *
     * @return 节号
     */
    public int clearToRoughLat() {
        return clearToRoughLat;
    }

    /**
     * 沙地底图块集节号，未知时为 {@code -1}。
     *
     * @return 节号
     */
    public int sandTile() {
        return sandTile;
    }

    /**
     * 空地与沙地的过渡图块集节号，未知时为 {@code -1}。
     *
     * @return 节号
     */
    public int clearToSandLat() {
        return clearToSandLat;
    }

    /**
     * 绿地底图块集节号，未知时为 {@code -1}。
     *
     * @return 节号
     */
    public int greenTile() {
        return greenTile;
    }

    /**
     * 沙地与绿地的过渡图块集节号，未知时为 {@code -1}。
     *
     * @return 节号
     */
    public int clearToGreenLat() {
        return clearToGreenLat;
    }

    /**
     * 铺装底图块集节号，未知时为 {@code -1}。
     *
     * @return 节号
     */
    public int paveTile() {
        return paveTile;
    }

    /**
     * 铺装过渡图块集节号，未知时为 {@code -1}。
     *
     * @return 节号
     */
    public int clearToPaveLat() {
        return clearToPaveLat;
    }

    /**
     * 悬崖图块集节号，未知时为 {@code -1}。
     *
     * @return 节号
     */
    public int cliffSet() {
        return cliffSet;
    }

    /**
     * 岸线图块集节号，未知时为 {@code -1}。
     *
     * @return 节号
     */
    public int shorePieces() {
        return shorePieces;
    }

    /**
     * 坡道底图块集节号，未知时为 {@code -1}。
     *
     * @return 节号
     */
    public int rampBase() {
        return rampBase;
    }

    /**
     * 斜坡零件图块集节号，未知时为 {@code -1}。
     *
     * @return 节号
     */
    public int slopeSetPieces() {
        return slopeSetPieces;
    }

    /**
     * 悬崖坡道图块集节号，未知时为 {@code -1}。
     *
     * @return 节号
     */
    public int cliffRamps() {
        return cliffRamps;
    }

    /**
     * 把线性图块编号解析为具体模板文件。
     *
     * @param tileNumber 线性编号
     * @return 解析结果；编号为占位值（例如 65535）或超出表范围时为空
     */
    /**
     * 返回水桥图块集节号。
     *
     * @return 节号；未知时为 {@code -1}
     */
    public int waterBridge() {
        return waterBridge;
    }

    /**
     * 返回铺装道路图块集节号。
     *
     * @return 节号；未知时为 {@code -1}
     */
    public int pavedRoads() {
        return pavedRoads;
    }

    /**
     * 返回道路隔离带图块集节号。
     *
     * @return 节号；未知时为 {@code -1}
     */
    public int medians() {
        return medians;
    }

    /**
     * 返回其他铺装图块集节号。
     *
     * @return 节号；未知时为 {@code -1}
     */
    public int miscPaveTile() {
        return miscPaveTile;
    }

    /**
     * 把 IsoMapPack 中的线性图块编号解析成剧场模板。
     *
     * @param tileNumber 线性编号；{@code 0xFFFF} 或负数视为空
     * @return 解析结果；无法对应时为空
     */
    public Optional<ResolvedTile> resolve(int tileNumber) {
        if (tileNumber < 0 || tileNumber == 0xFFFF) {
            return Optional.empty();
        }
        int remaining = tileNumber;
        for (int i = 0; i < sets.length; i++) {
            TileSet set = sets[i];
            if (set.tilesInSet() <= 0) {
                continue;
            }
            if (remaining < set.tilesInSet()) {
                String entry =
                        set.fileName().toLowerCase(Locale.ROOT)
                                + twoDigits(remaining + 1)
                                + profile.tileSuffix();
                boolean blocked = isBlocked(set, entry);
                return Optional.of(
                        new ResolvedTile(
                                set.index(), set.fileName(), entry, remaining + 1, blocked));
            }
            remaining -= set.tilesInSet();
        }
        return Optional.empty();
    }

    /**
     * 判断该图块集是否应视为地面单位不可通行。
     *
     * @param set 图块集
     * @param entry 模板条目名
     * @return 若应阻挡返回 {@code true}
     */
    private boolean isBlocked(TileSet set, String entry) {
        if (set.index() == waterSet || set.index() == blackTile || set.index() == waterCliffs) {
            return true;
        }
        String lower = entry.toLowerCase(Locale.ROOT);
        return lower.startsWith("water");
    }

    /**
     * 读取 {@code [General]} 中的整数项，缺省或不存在时返回 {@code -1}。
     *
     * @param general 总节，可为 {@code null}
     * @param key 键名，不得为 {@code null}
     * @return 整数值；未知时为 {@code -1}
     */
    private static int generalInt(IniSection general, String key) {
        if (general == null) {
            return -1;
        }
        return general.getInt(key, -1);
    }

    /**
     * 解析一个图块集节。
     *
     * @param index 节号
     * @param section 节
     * @return 图块集
     */
    private static TileSet parseSet(int index, IniSection section) {
        String fileName = section.get("FileName").orElse("blank").strip();
        int tiles = section.getInt("TilesInSet", 0);
        if (tiles < 0) {
            throw new IllegalArgumentException(section.name() + " 的 TilesInSet 不能为负: " + tiles);
        }
        return new TileSet(index, fileName, tiles);
    }

    /**
     * 把整数格式化为四位十进制。
     *
     * @param value 数值，必须为非负且小于 10000
     * @return 四位字符串
     */
    static String fourDigits(int value) {
        if (value < 0 || value > 9999) {
            throw new IllegalArgumentException("图块集编号超出范围: " + value);
        }
        String raw = Integer.toString(value);
        return "0000".substring(raw.length()) + raw;
    }

    /**
     * 把整数格式化为两位十进制。
     *
     * @param value 数值，必须在 1..99
     * @return 两位字符串
     */
    static String twoDigits(int value) {
        if (value < 0 || value > 99) {
            throw new IllegalArgumentException("模板序号超出范围: " + value);
        }
        return value < 10 ? "0" + value : Integer.toString(value);
    }

    /**
     * 一个 {@code [TileSetNNNN]} 节。
     *
     * @param index 节号
     * @param fileName 模板基名
     * @param tilesInSet 模板文件个数
     */
    public record TileSet(int index, String fileName, int tilesInSet) {

        /**
         * 校验图块集。
         *
         * @throws NullPointerException 若 {@code fileName} 为 {@code null}
         * @throws IllegalArgumentException 若节号或数量为负
         */
        public TileSet {
            Objects.requireNonNull(fileName, "fileName");
            if (index < 0 || tilesInSet < 0) {
                throw new IllegalArgumentException("图块集节号和数量不能为负");
            }
        }
    }

    /**
     * 线性图块编号解析后的模板文件。
     *
     * @param setIndex 图块集节号
     * @param fileName 模板基名
     * @param entryName 在等距 MIX 中的条目名，已含序号与后缀
     * @param fileIndex 从 1 起的模板序号
     * @param blocked 地面单位是否应视为不可通行
     */
    public record ResolvedTile(
            int setIndex, String fileName, String entryName, int fileIndex, boolean blocked) {

        /**
         * 校验解析结果。
         *
         * @throws NullPointerException 若名称为 {@code null}
         * @throws IllegalArgumentException 若编号不是正数
         */
        public ResolvedTile {
            Objects.requireNonNull(fileName, "fileName");
            Objects.requireNonNull(entryName, "entryName");
            if (setIndex < 0 || fileIndex <= 0) {
                throw new IllegalArgumentException("图块集或模板序号不合法");
            }
        }
    }
}
