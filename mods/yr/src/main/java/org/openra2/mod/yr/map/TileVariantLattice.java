package org.openra2.mod.yr.map;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * 按原版单元格变体挑选规则，在同一图块条目的字母后缀模板之间选择画面。
 *
 * <p>游戏按单元格坐标从一套变体里取图，而不是永远画无后缀的那一张。变体文件是在基本名后插入字母，例如温带空地 {@code clear01.tem}、{@code clear01a.tem}
 * 直到 {@code clear01g.tem}。套内多于 4 个变体时，用单元格坐标低 3 位检索 8×8 格网；否则用游戏里写死的 4×4 拉丁方。默认 8×8 格网是 {@code (3x
 * + 2y) 对 8 取模}，正交和对角相邻格不会取到同一个编号，与 ccmaps-net 在未指定 {@code --tile-lattice}
 * 时使用的固定格网相同。原版每次开局会另随机一张格网；与 ccmaps-net 默认渲染对比时应以这张固定格网为准。
 *
 * <p>多格子模板按子图块把坐标还原到模板原点后再取模，与原版一致。
 */
public final class TileVariantLattice {

    /** 游戏静态 4×4 变体表（{@code 0x81CCA8}），行主序。 */
    private static final int[] PATTERN_4 = {
        0, 1, 2, 3,
        3, 2, 1, 0,
        2, 3, 0, 1,
        1, 0, 3, 2,
    };

    /** 禁止实例化。 */
    private TileVariantLattice() {}

    /**
     * 返回应使用的变体下标。
     *
     * @param isoX 等距 X（{@code Rx}）
     * @param isoY 等距 Y（{@code Ry}）
     * @param count 可用变体数，必须为正
     * @return 落在 {@code [0, count)} 内的下标
     * @throws IllegalArgumentException 若 {@code count} 不是正数
     */
    public static int index(int isoX, int isoY, int count) {
        if (count <= 0) {
            throw new IllegalArgumentException("变体数量必须为正: " + count);
        }
        if (count == 1) {
            return 0;
        }
        int chosen =
                count > 4 ? (3 * isoX + 2 * isoY) & 7 : PATTERN_4[((isoY & 3) << 2) | (isoX & 3)];
        return chosen >= count ? chosen % count : chosen;
    }

    /**
     * 在基本条目名（无字母后缀）后插入变体字母，扩展名保持不变。{@code letter} 为 0 时返回基本名。
     *
     * @param entryName 基本条目名，例如 {@code clear01.tem}，不得为 {@code null}
     * @param letter 变体字母，{@code 0} 表示无后缀，否则为 {@code a} 到 {@code z}
     * @return 变体条目名，永不为 {@code null}
     * @throws NullPointerException 若 {@code entryName} 为 {@code null}
     * @throws IllegalArgumentException 若字母不是 0 且不在 {@code a-z}
     */
    public static String lettered(String entryName, char letter) {
        Objects.requireNonNull(entryName, "entryName");
        if (letter == 0) {
            return entryName;
        }
        if (letter < 'a' || letter > 'z') {
            throw new IllegalArgumentException("变体字母不合法: " + letter);
        }
        int dot = entryName.lastIndexOf('.');
        if (dot <= 0) {
            return entryName + letter;
        }
        return entryName.substring(0, dot) + letter + entryName.substring(dot);
    }

    /**
     * 去掉扩展名前的单个变体字母，得到基本条目名。{@code clear01a.tem} 还原为 {@code clear01.tem}；本身没有字母后缀的名字保持不变。
     *
     * @param entryName 条目名，不得为 {@code null}
     * @return 基本条目名，永不为 {@code null}
     * @throws NullPointerException 若 {@code entryName} 为 {@code null}
     */
    public static String unsuffixed(String entryName) {
        Objects.requireNonNull(entryName, "entryName");
        int dot = entryName.lastIndexOf('.');
        if (dot < 2) {
            return entryName;
        }
        char last = entryName.charAt(dot - 1);
        char previous = entryName.charAt(dot - 2);
        if (last >= 'a' && last <= 'z' && previous >= '0' && previous <= '9') {
            return entryName.substring(0, dot - 1) + entryName.substring(dot);
        }
        return entryName;
    }

    /**
     * 从已登记模板中列出某一基本条目的可用变体，顺序为无后缀、{@code a}、{@code b}……直到缺档。
     *
     * @param entryName 基本条目名，不得为 {@code null}
     * @param templates 已登记模板，不得为 {@code null}
     * @return 变体名列表，至少在基本条目已登记时含一项，否则为空
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static List<String> available(String entryName, Map<String, ?> templates) {
        Objects.requireNonNull(templates, "templates");
        return available(entryName, templates::containsKey);
    }

    /**
     * 按存在性谓词列出某一基本条目的可用变体，顺序为无后缀、{@code a}、{@code b}……直到缺档。
     *
     * @param entryName 基本条目名，不得为 {@code null}
     * @param hasTemplate 判断条目名是否存在的谓词，不得为 {@code null}
     * @return 变体名列表，至少在基本条目存在时含一项，否则为空
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static List<String> available(String entryName, Predicate<String> hasTemplate) {
        Objects.requireNonNull(entryName, "entryName");
        Objects.requireNonNull(hasTemplate, "hasTemplate");
        if (!hasTemplate.test(entryName)) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        names.add(entryName);
        for (char letter = 'a'; letter <= 'z'; letter++) {
            String candidate = lettered(entryName, letter);
            if (!hasTemplate.test(candidate)) {
                break;
            }
            names.add(candidate);
        }
        return List.copyOf(names);
    }

    /**
     * 按标准变体格网为指定等距格挑选变体条目名。没有可用变体时返回原名。
     *
     * @param entryName 基本条目名，不得为 {@code null}
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param templates 已登记模板，不得为 {@code null}
     * @return 选中的条目名，永不为 {@code null}
     * @throws NullPointerException 若 {@code entryName} 或 {@code templates} 为 {@code null}
     */
    public static String choose(String entryName, int isoX, int isoY, Map<String, ?> templates) {
        Objects.requireNonNull(templates, "templates");
        return choose(entryName, isoX, isoY, templates::containsKey);
    }

    /**
     * 按标准变体格网和存在性谓词为指定等距格挑选变体条目名。没有可用变体时返回原名。
     *
     * @param entryName 基本条目名，不得为 {@code null}
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param hasTemplate 判断条目名是否存在的谓词，不得为 {@code null}
     * @return 选中的条目名，永不为 {@code null}
     * @throws NullPointerException 若 {@code entryName} 或 {@code hasTemplate} 为 {@code null}
     */
    public static String choose(
            String entryName, int isoX, int isoY, Predicate<String> hasTemplate) {
        List<String> names = available(entryName, hasTemplate);
        if (names.isEmpty()) {
            return entryName;
        }
        return names.get(index(isoX, isoY, names.size()));
    }

    /**
     * 多格子模板把等距坐标还原到模板原点后再挑选变体。
     *
     * @param isoX 单元格等距 X
     * @param isoY 单元格等距 Y
     * @param subTile 子图块编号
     * @param tilesX 模板列数，必须为正
     * @param tilesY 模板行数，必须为正
     * @return 原点等距 X
     * @throws IllegalArgumentException 若列数或行数不是正数
     */
    public static int originIsoX(int isoX, int isoY, int subTile, int tilesX, int tilesY) {
        checkTemplateSize(tilesX, tilesY);
        if (subTile == 0) {
            return isoX;
        }
        return (isoX - Math.floorMod(subTile, tilesX)) / tilesX;
    }

    /**
     * 多格子模板的原点等距 Y。
     *
     * @param isoX 单元格等距 X
     * @param isoY 单元格等距 Y
     * @param subTile 子图块编号
     * @param tilesX 模板列数，必须为正
     * @param tilesY 模板行数，必须为正
     * @return 原点等距 Y
     * @throws IllegalArgumentException 若列数或行数不是正数
     */
    public static int originIsoY(int isoX, int isoY, int subTile, int tilesX, int tilesY) {
        checkTemplateSize(tilesX, tilesY);
        if (subTile == 0) {
            return isoY;
        }
        return (isoY - Math.floorDiv(subTile, tilesX)) / tilesY;
    }

    /**
     * 校验模板尺寸。
     *
     * @param tilesX 列数
     * @param tilesY 行数
     */
    private static void checkTemplateSize(int tilesX, int tilesY) {
        if (tilesX <= 0 || tilesY <= 0) {
            throw new IllegalArgumentException("模板尺寸不合法: " + tilesX + "x" + tilesY);
        }
    }
}
