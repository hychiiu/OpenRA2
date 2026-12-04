package org.openra2.mod.yr.ini;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 把艺术节中的逻辑图像名转换成零售 MIX 里的 SHP 文件名。
 *
 * <p>原版 {@code NewTheater=yes} 会替换文件名的第二个字母：温带为 {@code t}，雪地为 {@code a}，城市为 {@code u}，新城市为 {@code
 * n}，沙漠为 {@code d}，月球为 {@code l}。当剧院专用文件缺失时，游戏会回退到 {@code generic.mix} 里第二个字母为 {@code g}
 * 的通用版本，而不会改用其他剧院的字母。官方图渲染必须按当前剧场字母查找，不得把温带 {@code t} 版本拿到城市或新城市图上。
 */
public final class TheaterSpriteNames {

    /** 温带剧院字母。 */
    public static final char TEMPERATE = 't';

    /** 通用回退字母，对应 {@code generic.mix}。 */
    public static final char GENERIC = 'g';

    /** 雪地（Arctic）剧院字母。 */
    public static final char SNOW = 'a';

    /** 城市剧院字母。 */
    public static final char URBAN = 'u';

    /** 新城市剧院字母。 */
    public static final char NEWURBAN = 'n';

    /** 沙漠剧院字母。 */
    public static final char DESERT = 'd';

    /** 月球剧院字母。 */
    public static final char LUNAR = 'l';

    /** 禁止实例化。 */
    private TheaterSpriteNames() {}

    /**
     * 把逻辑图像名换成小写 SHP 文件名，必要时补上 {@code .shp} 后缀。
     *
     * @param image 逻辑图像名，不得为 {@code null} 或空白
     * @return 文件名，永不为 {@code null}
     * @throws NullPointerException 若 {@code image} 为 {@code null}
     * @throws IllegalArgumentException 若名称为空白
     */
    public static String shpFileName(String image) {
        String stem = stemOf(image);
        return stem + ".shp";
    }

    /**
     * 按 {@code NewTheater} 规则替换文件名的第二个字母。
     *
     * @param image 逻辑图像名，不得为 {@code null}
     * @param theater 剧院字母
     * @return 替换后的 SHP 文件名，永不为 {@code null}
     * @throws NullPointerException 若 {@code image} 为 {@code null}
     * @throws IllegalArgumentException 若名称过短，无法替换第二个字母
     */
    public static String applyTheater(String image, char theater) {
        String stem = stemOf(image);
        if (stem.length() < 2) {
            throw new IllegalArgumentException("图像名过短，无法应用剧院字母: " + image);
        }
        return stem.charAt(0) + String.valueOf(theater) + stem.substring(2) + ".shp";
    }

    /**
     * 判断官方 YR/RA2 渲染是否应对该艺术名做 NewTheater 字母替换。
     *
     * <p>对齐 ccmaps-net {@code Drawable.LoadFromArtEssential}：引擎不低于 RA2 时把 {@code NewTheater}
     * 强制为真，再由 {@code ApplyNewTheaterIfNeeded} 仅在名称第二个字母属于 {@code A}/{@code T}/{@code U}/{@code
     * D}/{@code L}/{@code N} 时替换。艺术节写明 {@code NewTheater=no} 也不会关闭（例如城市图里的 {@code CAGARD01}
     * 岗亭，若按节标志关掉就会落到雪地 {@code ca*} 画）。
     *
     * @param artName 艺术节名或图像名，可为 {@code null}
     * @return 若应替换第二个字母返回 {@code true}
     */
    public static boolean officialAppliesNewTheater(String artName) {
        if (artName == null || artName.isBlank()) {
            return false;
        }
        String stem = stemOf(artName);
        if (stem.length() < 2) {
            return false;
        }
        char letter = Character.toUpperCase(stem.charAt(1));
        return letter == 'A'
                || letter == 'T'
                || letter == 'U'
                || letter == 'D'
                || letter == 'L'
                || letter == 'N';
    }

    /**
     * 给出温带完成态（以及建造动画、活动动画）的查找顺序：先剧院专用 {@code t}，再通用回退 {@code g}。
     *
     * <p>不含雪地 {@code a} 或城市 {@code u}，以免误用其他剧院的像素。
     *
     * @param image 逻辑图像名，不得为 {@code null}
     * @param newTheater 是否启用 {@code NewTheater}
     * @return 按优先顺序排列的文件名，永不为 {@code null} 或空
     * @throws NullPointerException 若 {@code image} 为 {@code null}
     */
    public static List<String> temperateCandidates(String image, boolean newTheater) {
        Objects.requireNonNull(image, "image");
        List<String> names = new ArrayList<>();
        if (newTheater) {
            addUnique(names, applyTheater(image, TEMPERATE));
            addUnique(names, applyTheater(image, GENERIC));
        } else {
            addUnique(names, shpFileName(image));
        }
        return List.copyOf(names);
    }

    /**
     * 给出温带地形物件或覆层的查找顺序。
     *
     * <p>{@code Theater=yes} 的物件通常使用剧场后缀（温带为 {@code .tem}）。{@code NewTheater=yes} 时仍先试第二个字母为 {@code
     * t} 的 SHP，再试通用 {@code g}，并附带剧场后缀的同样变体，以免漏掉只存在于剧场包中的文件。
     *
     * @param image 逻辑图像名，不得为 {@code null}
     * @param newTheater 是否启用 {@code NewTheater}
     * @param theaterSuffix 剧场后缀，例如 {@code .tem}，不得为 {@code null} 或空白
     * @return 按优先顺序排列的文件名，永不为 {@code null} 或空
     * @throws NullPointerException 若 {@code image} 或 {@code theaterSuffix} 为 {@code null}
     * @throws IllegalArgumentException 若名称为空白
     */
    public static List<String> temperateObjectCandidates(
            String image, boolean newTheater, String theaterSuffix) {
        return objectCandidates(image, newTheater, TEMPERATE, theaterSuffix);
    }

    /**
     * 给出当前剧场地形物件或覆层的查找顺序。
     *
     * <p>对齐 ccmaps-net {@code ApplyNewTheater}：先把第二个字母换成当前剧场字符，缺失时再试通用 {@code
     * g}，不会跨剧院回退。剧场后缀变体附在后面，以免漏掉只存在于剧场包中的文件。
     *
     * @param image 逻辑图像名，不得为 {@code null}
     * @param newTheater 是否启用 {@code NewTheater}
     * @param theater 剧院字母，例如温带 {@code t}、城市 {@code u}、新城市 {@code n}
     * @param theaterSuffix 剧场后缀，例如 {@code .ubn}，不得为 {@code null} 或空白
     * @return 按优先顺序排列的文件名，永不为 {@code null} 或空
     * @throws NullPointerException 若 {@code image} 或 {@code theaterSuffix} 为 {@code null}
     * @throws IllegalArgumentException 若名称为空白
     */
    public static List<String> objectCandidates(
            String image, boolean newTheater, char theater, String theaterSuffix) {
        Objects.requireNonNull(theaterSuffix, "theaterSuffix");
        String suffix = theaterSuffix.strip().toLowerCase(Locale.ROOT);
        if (suffix.isEmpty()) {
            throw new IllegalArgumentException("剧场后缀不能为空白");
        }
        if (suffix.charAt(0) != '.') {
            suffix = "." + suffix;
        }
        char letter = Character.toLowerCase(theater);
        List<String> names = new ArrayList<>();
        if (newTheater) {
            addUnique(names, applyTheater(image, letter));
            addUnique(names, applyTheater(image, GENERIC));
            String stem = stemOf(image);
            if (stem.length() >= 2) {
                addUnique(
                        names,
                        stem.charAt(0) + String.valueOf(letter) + stem.substring(2) + suffix);
                addUnique(
                        names,
                        stem.charAt(0) + String.valueOf(GENERIC) + stem.substring(2) + suffix);
            }
        }
        addUnique(names, stemOf(image) + suffix);
        addUnique(names, shpFileName(image));
        return List.copyOf(names);
    }

    /**
     * 返回去掉扩展名并转为小写的词干。
     *
     * @param image 逻辑图像名，不得为 {@code null} 或空白
     * @return 词干，永不为 {@code null}
     * @throws NullPointerException 若 {@code image} 为 {@code null}
     * @throws IllegalArgumentException 若名称为空白
     */
    public static String stemOf(String image) {
        Objects.requireNonNull(image, "image");
        String trimmed = image.strip().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("图像名不能为空白");
        }
        int dot = trimmed.lastIndexOf('.');
        if (dot > 0) {
            return trimmed.substring(0, dot);
        }
        return trimmed;
    }

    /**
     * 按插入顺序加入尚未出现的名称。
     *
     * @param names 列表
     * @param name 名称
     */
    private static void addUnique(List<String> names, String name) {
        if (!names.contains(name)) {
            names.add(name);
        }
    }
}
