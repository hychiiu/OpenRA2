package org.openra2.sim.state;

import java.util.List;
import org.openra2.core.api.Rules;
import org.openra2.core.math.Fixed16;
import org.openra2.sim.world.ExploredFogOfWar;

/**
 * 确定性每玩家视野与战争迷雾协作者：严格使用整数定点运算按存活单位与建筑的占地和视野半径刷新可见性。
 *
 * <p>1×1 单位采用四舍五入的定点坐标中心作为视野原点，并同时保底点亮其当前占格；多格建筑以整个占地矩形到网格单元格的最短欧氏平方距离计算圆形视野。
 */
final class FogOfWarCollaborator {

    /** 禁止实例化。 */
    private FogOfWarCollaborator() {}

    /**
     * 在结算阶段刷新所有玩家的当前可见与已探索单元格，仅在可见或探索位图实际变动时递增修订版本号。
     *
     * @param world 模拟可变世界状态，不得为 {@code null}
     */
    static void refreshVisibility(WorldState world) {
        int width = world.map().width();
        int height = world.map().height();
        int playerCount = world.playerCount();
        ExploredFogOfWar fog = world.fog();
        fog.beginVisibilityPass();
        List<MobileUnit> units = world.units();
        Rules rules = world.rules();
        for (int i = 0; i < units.size(); i++) {
            MobileUnit unit = units.get(i);
            if (!unit.isAlive()) {
                continue;
            }
            int owner = unit.ownerId();
            if (owner < 0 || owner >= playerCount) {
                continue;
            }
            int sight = rules.unit(unit.typeId()).sightRange();
            int minX;
            int maxX;
            int minY;
            int maxY;
            if (unit.footprintWidth() == 1 && unit.footprintHeight() == 1) {
                int centerX =
                        clamp(
                                (unit.x().raw() + (Fixed16.UNIT >> 1)) >> Fixed16.FRACTION_BITS,
                                0,
                                width - 1);
                int centerY =
                        clamp(
                                (unit.y().raw() + (Fixed16.UNIT >> 1)) >> Fixed16.FRACTION_BITS,
                                0,
                                height - 1);
                minX = centerX;
                maxX = centerX;
                minY = centerY;
                maxY = centerY;
                int occX = unit.occupiedX();
                int occY = unit.occupiedY();
                if (occX >= 0 && occX < width && occY >= 0 && occY < height) {
                    fog.markVisible(owner, occX, occY);
                }
            } else {
                minX = clamp(unit.occupiedX(), 0, width - 1);
                maxX = clamp(unit.occupiedX() + unit.footprintWidth() - 1, 0, width - 1);
                minY = clamp(unit.occupiedY(), 0, height - 1);
                maxY = clamp(unit.occupiedY() + unit.footprintHeight() - 1, 0, height - 1);
            }
            long radiusSq = (long) sight * (long) sight;
            int startX = clamp(minX - sight, 0, width - 1);
            int endX = clamp(maxX + sight, 0, width - 1);
            int startY = clamp(minY - sight, 0, height - 1);
            int endY = clamp(maxY + sight, 0, height - 1);
            for (int y = startY; y <= endY; y++) {
                int dy = y < minY ? (minY - y) : (y > maxY ? y - maxY : 0);
                long dySq = (long) dy * (long) dy;
                for (int x = startX; x <= endX; x++) {
                    int dx = x < minX ? (minX - x) : (x > maxX ? x - maxX : 0);
                    if ((long) dx * (long) dx + dySq <= radiusSq) {
                        fog.markVisible(owner, x, y);
                    }
                }
            }
        }
        fog.commitVisibilityPass();
    }

    /** 将整数坐标钳制到闭区间 {@code [min, max]}。 */
    private static int clamp(int value, int min, int max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }
}
