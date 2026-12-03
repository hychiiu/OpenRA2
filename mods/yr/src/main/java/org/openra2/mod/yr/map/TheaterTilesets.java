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
        int waterSet = general == null ? -1 : general.getInt("WaterSet", -1);
        int blackTile = general == null ? -1 : general.getInt("BlackTile", -1);
        int waterCliffs = general == null ? -1 : general.getInt("WaterCliffs", -1);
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
                profile, waterSet, blackTile, waterCliffs, collected.toArray(TileSet[]::new));
    }

    /**
     * 保存已解析的图块表。
     *
     * @param profile 剧场
     * @param waterSet 水域图块集编号，未知时为 -1
     * @param blackTile 黑色占位图块集编号，未知时为 -1
     * @param waterCliffs 水崖图块集编号，未知时为 -1
     * @param sets 按节号排列的图块集
     */
    private TheaterTilesets(
            TheaterProfile profile, int waterSet, int blackTile, int waterCliffs, TileSet[] sets) {
        this.profile = profile;
        this.waterSet = waterSet;
        this.blackTile = blackTile;
        this.waterCliffs = waterCliffs;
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
     * 把线性图块编号解析为具体模板文件。
     *
     * @param tileNumber 线性编号
     * @return 解析结果；编号为占位值（例如 65535）或超出表范围时为空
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
