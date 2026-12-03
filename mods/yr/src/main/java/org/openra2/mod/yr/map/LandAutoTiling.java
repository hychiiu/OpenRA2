package org.openra2.mod.yr.map;

import java.util.Objects;
import java.util.Optional;

/**
 * 按剧场 {@code [General]} 中的 LAT 配对，为底图块选择过渡子模板。
 *
 * <p>原版地图常常只在单元格里写下底图块（例如绿地 {@code GreenTile}），邻接另一种地面时要改画对应的 16 块过渡模板（例如 {@code
 * glat}）。掩码的四个比特依次表示矩形网格中北、东、南、西四个邻居是否属于配对的另一方或已经是过渡块。掩码为 0 时仍使用底图块。
 */
public final class LandAutoTiling {

    /** 禁止实例化。 */
    private LandAutoTiling() {}

    /**
     * 一次过渡选择。
     *
     * @param setIndex 应绘制的图块集节号
     * @param fileIndex 从 1 起的模板序号
     */
    public record Choice(int setIndex, int fileIndex) {

        /**
         * 校验选择。
         *
         * @throws IllegalArgumentException 若节号为负或序号不是正数
         */
        public Choice {
            if (setIndex < 0 || fileIndex <= 0) {
                throw new IllegalArgumentException("图块集或模板序号不合法: " + setIndex + "/" + fileIndex);
            }
        }
    }

    /**
     * 若本格是可变形的 LAT 底图块，且四邻中有配对地面，则返回应改画的过渡模板。
     *
     * @param tilesets 剧场图块表，不得为 {@code null}
     * @param selfSet 本格图块集节号，未知时为 {@code -1}
     * @param northSet 北邻节号，越界或空洞时为 {@code -1}
     * @param eastSet 东邻节号
     * @param southSet 南邻节号
     * @param westSet 西邻节号
     * @return 过渡选择；无需改画时为空
     * @throws NullPointerException 若 {@code tilesets} 为 {@code null}
     */
    public static Optional<Choice> transition(
            TheaterTilesets tilesets,
            int selfSet,
            int northSet,
            int eastSet,
            int southSet,
            int westSet) {
        Objects.requireNonNull(tilesets, "tilesets");
        Pair[] pairs = pairsOf(tilesets, selfSet);
        for (int i = 0; i < pairs.length; i++) {
            Pair pair = pairs[i];
            int mask = 0;
            if (pair.isPartner(selfSet, northSet)) {
                mask |= 1;
            }
            if (pair.isPartner(selfSet, eastSet)) {
                mask |= 2;
            }
            if (pair.isPartner(selfSet, southSet)) {
                mask |= 4;
            }
            if (pair.isPartner(selfSet, westSet)) {
                mask |= 8;
            }
            if (mask == 0) {
                continue;
            }
            Optional<TheaterTilesets.ResolvedTile> tile =
                    tilesets.resolveSetFile(pair.latSet, mask);
            if (tile.isPresent()) {
                TheaterTilesets.ResolvedTile resolved = tile.get();
                return Optional.of(new Choice(resolved.setIndex(), resolved.fileIndex()));
            }
        }
        return Optional.empty();
    }

    /**
     * 判断给定节号是否属于某个 LAT 底图块（不含过渡集本身）。
     *
     * @param tilesets 剧场图块表，不得为 {@code null}
     * @param setIndex 节号
     * @return 若是底图块返回 {@code true}
     * @throws NullPointerException 若 {@code tilesets} 为 {@code null}
     */
    public static boolean isBase(TheaterTilesets tilesets, int setIndex) {
        Objects.requireNonNull(tilesets, "tilesets");
        return pairsOf(tilesets, setIndex).length > 0;
    }

    /**
     * 找出本格所属的 LAT 配对。一块底图块可能同时出现在多对中（例如空地既对粗糙又对沙地）；优先使用邻居也能对上的那一对，本方法只按本格节号取第一对。
     *
     * @param tilesets 图块表
     * @param selfSet 本格节号
     * @return 配对；不是底图块时为 {@code null}
     */
    private static Pair[] pairsOf(TheaterTilesets tilesets, int selfSet) {
        if (selfSet < 0) {
            return new Pair[0];
        }
        Pair[] all =
                new Pair[] {
                    new Pair(
                            tilesets.clearTile(),
                            tilesets.roughTile(),
                            tilesets.clearToRoughLat(),
                            -1),
                    new Pair(
                            tilesets.clearTile(),
                            tilesets.sandTile(),
                            tilesets.clearToSandLat(),
                            tilesets.shorePieces()),
                    new Pair(
                            tilesets.greenTile(),
                            -1,
                            tilesets.clearToGreenLat(),
                            tilesets.shorePieces()),
                    new Pair(
                            tilesets.paveTile(),
                            tilesets.clearTile(),
                            tilesets.clearToPaveLat(),
                            -1)
                };
        int count = 0;
        for (int i = 0; i < all.length; i++) {
            if (all[i].containsBase(selfSet) && all[i].latSet >= 0) {
                count++;
            }
        }
        Pair[] matches = new Pair[count];
        int w = 0;
        for (int i = 0; i < all.length; i++) {
            if (all[i].containsBase(selfSet) && all[i].latSet >= 0) {
                matches[w++] = all[i];
            }
        }
        return matches;
    }

    /**
     * 一对可互相过渡的底图块。
     *
     * @param left 左侧底图块集
     * @param right 右侧底图块集，没有时为 {@code -1}
     * @param latSet 16 块过渡图块集
     * @param extraPartner 额外视为“另一侧”的图块集（例如岸线），没有时为 {@code -1}
     */
    private record Pair(int left, int right, int latSet, int extraPartner) {

        private boolean containsBase(int setIndex) {
            return setIndex >= 0 && (setIndex == left || setIndex == right);
        }

        private boolean isPartner(int selfSet, int neighborSet) {
            if (neighborSet < 0 || neighborSet == selfSet) {
                return false;
            }
            if (neighborSet == latSet) {
                return true;
            }
            if (extraPartner >= 0 && neighborSet == extraPartner) {
                return true;
            }
            if (selfSet == left) {
                return right >= 0 && neighborSet == right;
            }
            if (selfSet == right) {
                return left >= 0 && neighborSet == left;
            }
            return false;
        }
    }
}
