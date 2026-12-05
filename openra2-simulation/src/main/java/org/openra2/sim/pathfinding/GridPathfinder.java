package org.openra2.sim.pathfinding;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.openra2.sim.world.GameMap;
import org.openra2.sim.world.GridGameMap;
import org.openra2.sim.world.Passability;

/**
 * 确定性的八方向切比雪夫 A* 寻路器。
 *
 * <p>邻居按东、东南、南、西南、西、西北、北、东北的固定顺序展开。每一步代价为
 * 1，启发函数为切比雪夫距离，因此对角与轴向移动等价。开放集用二叉堆维护：相等代价时优先弹出更贴近起终点连线的单元格（叉积偏差更小），再按下标打破平局，保证空地上的最短路与切比雪夫直走一致，且同一世界状态下路径完全相同。
 *
 * <p>起点始终可从自身出发，即使它当前被占用。终点若因地形障碍或其他单位占用而不可进入，则改为走向终点周围最近的可达邻格；若连邻格都不可达，查询失败并返回空，而不是一条走不完全的路径。本实现不使用
 * {@code HashMap}、{@code HashSet}、浮点或 {@link java.lang.Math}。
 */
public final class GridPathfinder implements Pathfinder {

    /** 固定的八方向偏移，顺序必须保持稳定。 */
    private static final int[] NEIGHBOR_DX = {1, 1, 0, -1, -1, -1, 0, 1};

    /** 与 {@link #NEIGHBOR_DX} 对应的 Y 偏移。 */
    private static final int[] NEIGHBOR_DY = {0, 1, 1, 1, 0, -1, -1, -1};

    private static final int UNSET = -1;

    /** 单个查询最多接受的目标格数量：终点自身，或终点周围至多 8 个邻格。 */
    private static final int MAX_GOALS = 8;

    private final GameMap map;
    private final Passability passability;
    private final int mapWidth;
    private final int[] goalIndices;
    private final int[] goalStamps;
    private final int[] gScores;
    private final int[] gStamps;
    private final int[] parents;
    private final int[] closedStamps;
    private final CellHeap openHeap;
    private int currentStamp;

    /**
     * 绑定地图与通过性。占用情况由 {@link Passability} 一并考虑。
     *
     * <p>工作区数组在构造时一次性分配，并按版本号复用，避免每次寻路在大地图上重复分配整图数组。本类不是线程安全的，只能由模拟线程访问。
     *
     * @param map 地图，不得为 {@code null}
     * @param passability 通过性，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public GridPathfinder(GameMap map, Passability passability) {
        this.map = Objects.requireNonNull(map, "map");
        this.passability = Objects.requireNonNull(passability, "passability");
        this.mapWidth = map.width();
        int mapSize = mapWidth * map.height();
        this.goalIndices = new int[MAX_GOALS];
        this.goalStamps = new int[mapSize];
        this.gScores = new int[mapSize];
        this.gStamps = new int[mapSize];
        this.parents = new int[mapSize];
        this.closedStamps = new int[mapSize];
        this.openHeap = new CellHeap(mapSize);
        this.currentStamp = 0;
    }

    /**
     * 在常数时间内判断单位当前起点是否已经站在可接受的目标位置上。
     *
     * <p>目的地可进入时仅起点等于目的地才视为已到达；目的地不可进入时，站在其任意可达八邻格即视为已到达。该判定与 {@link #findPath(PathQuery)}
     * 的目标集定义完全一致，用于避免调用方仅仅为了判断是否到达而触发完整寻路。
     *
     * @param origin 起点单元格，不得为 {@code null}
     * @param destination 目的地单元格，不得为 {@code null}
     * @param unitTypeId 单位类型标识
     * @return 若起点已在可接受目标位置上返回 {@code true}
     * @throws NullPointerException 若任一坐标为 {@code null}
     * @throws IllegalArgumentException 若起点或目的地越界，或单位类型未知
     */
    public boolean isStandingAtAcceptableGoal(CellRef origin, CellRef destination, int unitTypeId) {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(destination, "destination");
        if (!map.inBounds(origin.x(), origin.y())
                || !map.inBounds(destination.x(), destination.y())) {
            throw new IllegalArgumentException("寻路单元格越界: " + origin + " -> " + destination);
        }
        passability.isPassable(origin.x(), origin.y(), unitTypeId);
        if (canStandAsGoal(destination.x(), destination.y(), origin, unitTypeId)) {
            return origin.x() == destination.x() && origin.y() == destination.y();
        }
        return chebyshev(origin.x(), origin.y(), destination.x(), destination.y()) == 1
                && GridGameMap.isWalkableTerrain(map.terrainId(origin.x(), origin.y()));
    }

    @Override
    public Optional<Path> findPath(PathQuery query) {
        Objects.requireNonNull(query, "query");
        CellRef origin = query.origin();
        CellRef destination = query.destination();
        int unitTypeId = query.unitTypeId();
        if (!map.inBounds(origin.x(), origin.y())
                || !map.inBounds(destination.x(), destination.y())) {
            throw new IllegalArgumentException("寻路单元格越界: " + origin + " -> " + destination);
        }
        // 通过性查询会校验单位类型是否已知。
        passability.isPassable(origin.x(), origin.y(), unitTypeId);
        int stamp = nextStamp();
        int goalCount = markGoals(origin, destination, unitTypeId, stamp);
        if (goalCount == 0) {
            return Optional.empty();
        }
        int start = index(origin.x(), origin.y());
        if (goalStamps[start] == stamp) {
            return Optional.of(Path.empty());
        }
        gStamps[start] = stamp;
        gScores[start] = 0;
        parents[start] = UNSET;
        openHeap.clear();
        openHeap.push(start, heuristicToGoals(origin.x(), origin.y(), goalCount), 0);
        while (!openHeap.isEmpty()) {
            int current = openHeap.pop();
            if (closedStamps[current] == stamp) {
                continue;
            }
            if (goalStamps[current] == stamp) {
                return Optional.of(reconstruct(current, start));
            }
            closedStamps[current] = stamp;
            int currentX = current % mapWidth;
            int currentY = current / mapWidth;
            int tentative = gScores[current] + 1;
            for (int dir = 0; dir < NEIGHBOR_DX.length; dir++) {
                int nextX = currentX + NEIGHBOR_DX[dir];
                int nextY = currentY + NEIGHBOR_DY[dir];
                if (!map.inBounds(nextX, nextY)) {
                    continue;
                }
                int next = index(nextX, nextY);
                if (closedStamps[next] == stamp || !canTraverse(nextX, nextY, origin, unitTypeId)) {
                    continue;
                }
                int knownScore = gStamps[next] == stamp ? gScores[next] : Integer.MAX_VALUE;
                if (tentative < knownScore) {
                    gStamps[next] = stamp;
                    gScores[next] = tentative;
                    parents[next] = current;
                    openHeap.push(
                            next,
                            tentative + heuristicToGoals(nextX, nextY, goalCount),
                            lineDeviation(
                                    nextX,
                                    nextY,
                                    origin.x(),
                                    origin.y(),
                                    destination.x(),
                                    destination.y()));
                }
            }
        }
        return Optional.empty();
    }

    /**
     * 分配本次寻路的版本号；在溢出前统一清零版本表以保持正确性。
     *
     * @return 正版本号
     */
    private int nextStamp() {
        if (currentStamp == Integer.MAX_VALUE) {
            Arrays.fill(goalStamps, 0);
            Arrays.fill(gStamps, 0);
            Arrays.fill(closedStamps, 0);
            currentStamp = 0;
        }
        currentStamp++;
        return currentStamp;
    }

    /**
     * 标记本次查询可以接受的终点：可进入的目标格，或在目标不可进入时它周围的可达邻格。
     *
     * @param origin 起点
     * @param destination 查询终点
     * @param unitTypeId 单位类型
     * @param stamp 本次查询的版本号
     * @return 目标数量，位于 {@code [0, MAX_GOALS]}
     */
    private int markGoals(CellRef origin, CellRef destination, int unitTypeId, int stamp) {
        if (canStandAsGoal(destination.x(), destination.y(), origin, unitTypeId)) {
            int goalIndex = index(destination.x(), destination.y());
            goalStamps[goalIndex] = stamp;
            goalIndices[0] = goalIndex;
            return 1;
        }
        int count = 0;
        for (int dir = 0; dir < NEIGHBOR_DX.length; dir++) {
            int nextX = destination.x() + NEIGHBOR_DX[dir];
            int nextY = destination.y() + NEIGHBOR_DY[dir];
            if (map.inBounds(nextX, nextY) && canStandAsGoal(nextX, nextY, origin, unitTypeId)) {
                int goalIndex = index(nextX, nextY);
                goalStamps[goalIndex] = stamp;
                goalIndices[count] = goalIndex;
                count++;
            }
        }
        return count;
    }

    /**
     * 判断单位是否可以把该格当作最终站立点。起点本身始终允许；其他格子必须地形可走且当前未被其他单位占用。
     *
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @param origin 起点
     * @param unitTypeId 单位类型
     * @return 若可作为站立点返回 {@code true}
     */
    private boolean canStandAsGoal(int cellX, int cellY, CellRef origin, int unitTypeId) {
        if (cellX == origin.x() && cellY == origin.y()) {
            return GridGameMap.isWalkableTerrain(map.terrainId(cellX, cellY));
        }
        return passability.isPassable(cellX, cellY, unitTypeId);
    }

    /**
     * 判断搜索过程中是否可以走进该格。起点可以离开自己所在的占用格。
     *
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @param origin 起点
     * @param unitTypeId 单位类型
     * @return 若可穿越返回 {@code true}
     */
    private boolean canTraverse(int cellX, int cellY, CellRef origin, int unitTypeId) {
        if (cellX == origin.x() && cellY == origin.y()) {
            return true;
        }
        return passability.isPassable(cellX, cellY, unitTypeId);
    }

    /**
     * 返回到任一目标格的最小切比雪夫启发值。仅遍历至多 {@link #MAX_GOALS} 个紧凑目标下标，保持常数时间。
     *
     * @param cellX 当前 X
     * @param cellY 当前 Y
     * @param goalCount 本次查询的目标格数量
     * @return 启发距离
     */
    private int heuristicToGoals(int cellX, int cellY, int goalCount) {
        int best = Integer.MAX_VALUE;
        for (int i = 0; i < goalCount; i++) {
            int goalIndex = goalIndices[i];
            int distance = chebyshev(cellX, cellY, goalIndex % mapWidth, goalIndex / mapWidth);
            if (distance < best) {
                best = distance;
            }
        }
        return best == Integer.MAX_VALUE ? 0 : best;
    }

    /**
     * 从目标回溯到起点，生成不含起点本身的路径。
     *
     * @param goal 命中的目标下标
     * @param start 起点下标
     * @return 路径
     */
    private Path reconstruct(int goal, int start) {
        List<CellRef> reversed = new ArrayList<>();
        int current = goal;
        while (current != start) {
            int cellX = current % mapWidth;
            int cellY = current / mapWidth;
            reversed.add(new CellRef(cellX, cellY));
            current = parents[current];
            if (current == UNSET) {
                throw new IllegalStateException("寻路回溯时遇到断裂的父结点链");
            }
        }
        List<CellRef> cells = new ArrayList<>(reversed.size());
        for (int i = reversed.size() - 1; i >= 0; i--) {
            cells.add(reversed.get(i));
        }
        return new Path(cells);
    }

    /**
     * 把坐标转换为行优先下标。
     *
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @return 下标
     */
    private int index(int cellX, int cellY) {
        return cellY * mapWidth + cellX;
    }

    /**
     * 计算切比雪夫距离。
     *
     * @param fromX 起点 X
     * @param fromY 起点 Y
     * @param toX 终点 X
     * @param toY 终点 Y
     * @return 距离
     */
    static int chebyshev(int fromX, int fromY, int toX, int toY) {
        return max(abs(toX - fromX), abs(toY - fromY));
    }

    /**
     * 返回整数绝对值，拒绝无法取反的最小值。
     *
     * @param value 整数
     * @return 绝对值
     */
    private static int abs(int value) {
        if (value == Integer.MIN_VALUE) {
            throw new ArithmeticException("无法对 Integer.MIN_VALUE 取绝对值");
        }
        return value < 0 ? -value : value;
    }

    /**
     * 返回两个整数中的较大者。
     *
     * @param left 左侧
     * @param right 右侧
     * @return 较大值
     */
    private static int max(int left, int right) {
        return left >= right ? left : right;
    }

    /**
     * 计算单元格相对起点到终点连线的整数叉积偏差。
     *
     * <p>偏差为 0 表示点在连线上。相等代价时优先选择偏差更小的格子，使空地最短路贴近切比雪夫直走，例如 (1,1) 到 (3,1) 会经过 (2,1) 而不是 (2,0)。
     *
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @param originX 起点 X
     * @param originY 起点 Y
     * @param destX 终点 X
     * @param destY 终点 Y
     * @return 非负偏差
     */
    static int lineDeviation(int cellX, int cellY, int originX, int originY, int destX, int destY) {
        int deltaX = cellX - originX;
        int deltaY = cellY - originY;
        int spanX = destX - originX;
        int spanY = destY - originY;
        long cross = (long) deltaX * (long) spanY - (long) deltaY * (long) spanX;
        if (cross < 0) {
            cross = -cross;
        }
        if (cross > Integer.MAX_VALUE) {
            throw new ArithmeticException("寻路叉积偏差溢出");
        }
        return (int) cross;
    }

    /**
     * 按代价、连线偏差再下标排序的最小堆。
     *
     * <p>同一代价时弹出更贴近起终点连线的单元格；连线偏差也相同时再比较行优先下标，以避免相等路径之间的不确定选择。
     */
    private static final class CellHeap {

        private int[] cells;
        private int[] priorities;
        private int[] deviations;
        private int size;

        /**
         * 构造指定容量的空堆。
         *
         * @param capacity 初始容量，必须为正
         */
        private CellHeap(int capacity) {
            int initial = capacity < 8 ? 8 : capacity;
            this.cells = new int[initial];
            this.priorities = new int[initial];
            this.deviations = new int[initial];
        }

        /**
         * 压入一个单元格。
         *
         * @param cell 单元格下标
         * @param priority 优先值（代价 + 启发）
         * @param deviation 相对起终点连线的叉积偏差，必须非负
         */
        private void push(int cell, int priority, int deviation) {
            if (size == cells.length) {
                int[] nextCells = new int[cells.length * 2];
                int[] nextPriorities = new int[priorities.length * 2];
                int[] nextDeviations = new int[deviations.length * 2];
                System.arraycopy(cells, 0, nextCells, 0, size);
                System.arraycopy(priorities, 0, nextPriorities, 0, size);
                System.arraycopy(deviations, 0, nextDeviations, 0, size);
                cells = nextCells;
                priorities = nextPriorities;
                deviations = nextDeviations;
            }
            cells[size] = cell;
            priorities[size] = priority;
            deviations[size] = deviation;
            int index = size;
            size++;
            while (index > 0) {
                int parent = (index - 1) / 2;
                if (!comesBefore(index, parent)) {
                    break;
                }
                swap(index, parent);
                index = parent;
            }
        }

        /**
         * 弹出优先值最小的单元格。
         *
         * @return 单元格下标
         */
        private int pop() {
            int result = cells[0];
            size--;
            cells[0] = cells[size];
            priorities[0] = priorities[size];
            deviations[0] = deviations[size];
            int index = 0;
            while (true) {
                int left = index * 2 + 1;
                int right = left + 1;
                if (left >= size) {
                    break;
                }
                int best = left;
                if (right < size && comesBefore(right, left)) {
                    best = right;
                }
                if (!comesBefore(best, index)) {
                    break;
                }
                swap(index, best);
                index = best;
            }
            return result;
        }

        /** 清空堆内元素，复用底层数组。 */
        private void clear() {
            size = 0;
        }

        /**
         * 判断堆是否为空。
         *
         * @return 若为空返回 {@code true}
         */
        private boolean isEmpty() {
            return size == 0;
        }

        /**
         * 判断下标 {@code first} 是否应排在 {@code second} 之前。
         *
         * @param first 左侧下标
         * @param second 右侧下标
         * @return 若 first 更优先返回 {@code true}
         */
        private boolean comesBefore(int first, int second) {
            if (priorities[first] != priorities[second]) {
                return priorities[first] < priorities[second];
            }
            if (deviations[first] != deviations[second]) {
                return deviations[first] < deviations[second];
            }
            return cells[first] < cells[second];
        }

        /**
         * 交换两个堆元素。
         *
         * @param first 第一个下标
         * @param second 第二个下标
         */
        private void swap(int first, int second) {
            int cell = cells[first];
            cells[first] = cells[second];
            cells[second] = cell;
            int priority = priorities[first];
            priorities[first] = priorities[second];
            priorities[second] = priority;
            int deviation = deviations[first];
            deviations[first] = deviations[second];
            deviations[second] = deviation;
        }
    }
}
