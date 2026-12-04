package org.openra2.mod.yr.map;

import java.util.Objects;
import java.util.Optional;

/**
 * 按原版加载地图时的 LAT 规则，为沙地、绿地、粗糙和铺装底图块选择过渡模板。
 *
 * <p>完整流程与游戏以及 ccmaps-net {@code FixTiles}
 * 一致：先把地图里已经写下的连接块（CLAT）还原成对应的底图块集，并把那些格子的画面换成底图第一块模板；再只对底图块查看四个对角方向的邻格：右上、右下、左下、左上分别对应掩码
 * 1、2、4、8。若邻格需要连接，就改画对应的 CLAT 模板，但保持本格的图块集节号不变，以免周围格子把过渡块当成另一种地面而连锁成棋盘格。掩码为 0
 * 时保持还原后的底图，不再保留预写的连接块画面。
 *
 * <p>选模板时必须与游戏 {@code GetTileNumFromSet(clatSet, transitionTile)} 对齐：线性编号是该连接块集首块加上掩码值，对应从 1 起的文件序号
 * {@code mask + 1}（例如掩码 1 画 {@code glat02}，掩码 15 画 {@code glat16}）。若误用 {@code mask}
 * 本身当文件序号，整张过渡会偏一块，草皮边缘会留下菱形接缝。
 *
 * <p>本类的 {@link #transition} 只负责第二步的掩码选择。把连接块还原成底图画面由调用方在调用本方法之前完成。
 *
 * <p>绿地不与岸线或水桥连接。铺装不与铺装道路、隔离带或其他铺装零件连接。除此之外，底图块会与任何不同节号的邻格连接。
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
     * 若本格是 LAT 底图块，且四个对角邻格中有需要连接的地面，则返回应改画的过渡模板。
     *
     * @param tilesets 剧场图块表，不得为 {@code null}
     * @param selfSet 本格图块集节号，未知时为 {@code -1}
     * @param topRightSet 右上邻节号，越界或空洞时为 {@code -1}
     * @param bottomRightSet 右下邻节号
     * @param bottomLeftSet 左下邻节号
     * @param topLeftSet 左上邻节号
     * @return 过渡选择；无需改画时为空
     * @throws NullPointerException 若 {@code tilesets} 为 {@code null}
     */
    public static Optional<Choice> transition(
            TheaterTilesets tilesets,
            int selfSet,
            int topRightSet,
            int bottomRightSet,
            int bottomLeftSet,
            int topLeftSet) {
        Objects.requireNonNull(tilesets, "tilesets");
        int clat = clatSet(tilesets, selfSet);
        if (clat < 0) {
            return Optional.empty();
        }
        int mask = 0;
        if (connects(tilesets, selfSet, topRightSet)) {
            mask |= 1;
        }
        if (connects(tilesets, selfSet, bottomRightSet)) {
            mask |= 2;
        }
        if (connects(tilesets, selfSet, bottomLeftSet)) {
            mask |= 4;
        }
        if (connects(tilesets, selfSet, topLeftSet)) {
            mask |= 8;
        }
        if (mask == 0) {
            return Optional.empty();
        }
        // 与 GetTileNumFromSet(clatSet, transitionTile) 相同：首块线性号 + 掩码 => 文件序号 mask+1。
        int fileIndex = mask + 1;
        Optional<TheaterTilesets.ResolvedTile> tile = tilesets.resolveSetFile(clat, fileIndex);
        if (tile.isEmpty()) {
            return Optional.empty();
        }
        TheaterTilesets.ResolvedTile resolved = tile.get();
        return Optional.of(new Choice(resolved.setIndex(), resolved.fileIndex()));
    }

    /**
     * 判断给定节号是否属于会参与自动过渡的 LAT 底图块（不含连接块本身）。
     *
     * @param tilesets 剧场图块表，不得为 {@code null}
     * @param setIndex 节号
     * @return 若是底图块返回 {@code true}
     * @throws NullPointerException 若 {@code tilesets} 为 {@code null}
     */
    public static boolean isBase(TheaterTilesets tilesets, int setIndex) {
        Objects.requireNonNull(tilesets, "tilesets");
        return clatSet(tilesets, setIndex) >= 0;
    }

    /**
     * 判断给定节号是否属于连接块集（CLAT）。
     *
     * @param tilesets 剧场图块表，不得为 {@code null}
     * @param setIndex 节号
     * @return 若是连接块返回 {@code true}
     * @throws NullPointerException 若 {@code tilesets} 为 {@code null}
     */
    public static boolean isClat(TheaterTilesets tilesets, int setIndex) {
        Objects.requireNonNull(tilesets, "tilesets");
        return latSet(tilesets, setIndex) >= 0;
    }

    /**
     * 把连接块集还原为对应的 LAT 底图块集。
     *
     * @param tilesets 剧场图块表，不得为 {@code null}
     * @param clatSet 连接块节号
     * @return 底图块节号；不是连接块时为 {@code -1}
     * @throws NullPointerException 若 {@code tilesets} 为 {@code null}
     */
    public static int latSet(TheaterTilesets tilesets, int clatSet) {
        Objects.requireNonNull(tilesets, "tilesets");
        if (clatSet < 0) {
            return -1;
        }
        if (clatSet == tilesets.clearToRoughLat()) {
            return tilesets.roughTile();
        }
        if (clatSet == tilesets.clearToSandLat()) {
            return tilesets.sandTile();
        }
        if (clatSet == tilesets.clearToGreenLat()) {
            return tilesets.greenTile();
        }
        if (clatSet == tilesets.clearToPaveLat()) {
            return tilesets.paveTile();
        }
        return -1;
    }

    /**
     * 返回一块 LAT 底图块对应的连接块集。
     *
     * @param tilesets 剧场图块表，不得为 {@code null}
     * @param latSet 底图块节号
     * @return 连接块节号；不是底图块时为 {@code -1}
     * @throws NullPointerException 若 {@code tilesets} 为 {@code null}
     */
    public static int clatSet(TheaterTilesets tilesets, int latSet) {
        Objects.requireNonNull(tilesets, "tilesets");
        if (latSet < 0) {
            return -1;
        }
        if (latSet == tilesets.roughTile()) {
            return tilesets.clearToRoughLat();
        }
        if (latSet == tilesets.sandTile()) {
            return tilesets.clearToSandLat();
        }
        if (latSet == tilesets.greenTile()) {
            return tilesets.clearToGreenLat();
        }
        if (latSet == tilesets.paveTile()) {
            return tilesets.clearToPaveLat();
        }
        return -1;
    }

    /**
     * 判断两个图块集在自动过渡时是否需要连接。
     *
     * @param tilesets 剧场图块表，不得为 {@code null}
     * @param selfSet 本格节号
     * @param neighborSet 邻格节号
     * @return 若应连接返回 {@code true}
     * @throws NullPointerException 若 {@code tilesets} 为 {@code null}
     */
    public static boolean connects(TheaterTilesets tilesets, int selfSet, int neighborSet) {
        Objects.requireNonNull(tilesets, "tilesets");
        if (selfSet < 0 || neighborSet < 0 || selfSet == neighborSet) {
            return false;
        }
        if (exemptPair(tilesets.greenTile(), tilesets.shorePieces(), selfSet, neighborSet)) {
            return false;
        }
        if (exemptPair(tilesets.greenTile(), tilesets.waterBridge(), selfSet, neighborSet)) {
            return false;
        }
        if (exemptPair(tilesets.paveTile(), tilesets.pavedRoads(), selfSet, neighborSet)) {
            return false;
        }
        if (exemptPair(tilesets.paveTile(), tilesets.medians(), selfSet, neighborSet)) {
            return false;
        }
        if (exemptPair(tilesets.paveTile(), tilesets.miscPaveTile(), selfSet, neighborSet)) {
            return false;
        }
        return true;
    }

    /**
     * 判断两个节号是否构成一对不连接的组合（顺序无关）。
     *
     * @param left 左侧
     * @param right 右侧
     * @param selfSet 本格
     * @param neighborSet 邻格
     * @return 若匹配该对返回 {@code true}
     */
    private static boolean exemptPair(int left, int right, int selfSet, int neighborSet) {
        if (left < 0 || right < 0) {
            return false;
        }
        return (selfSet == left && neighborSet == right)
                || (selfSet == right && neighborSet == left);
    }
}
