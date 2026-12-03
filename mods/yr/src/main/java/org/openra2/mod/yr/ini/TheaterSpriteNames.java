package org.openra2.mod.yr.ini;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 把艺术节中的逻辑图像名转换成零售 MIX 里的 SHP 文件名。
 *
 * <p>原版 {@code NewTheater=yes} 会替换文件名的第二个字母：温带为 {@code t}，雪地为 {@code a}，城市为 {@code
 * u}。当剧院专用文件缺失时，游戏会回退到 {@code generic.mix} 里第二个字母为 {@code g} 的通用版本。温带预览必须按「先 {@code t}、再 {@code
 * g}」查找，不得把雪地 {@code a} 版本当作温带验收图。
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
