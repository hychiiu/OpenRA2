# 合成建筑放置规则

本页描述 OpenRA2 当前合成规则下的 `CommandType.PLACE` 行为。权威实现是 `org.openra2.sim.world.BuildingPlacement` 与 `WorldState` 中的放置阶段，这里只做说明。

## 生产与放置

- 建筑（`UnitRules.isStructure()` 为真，合成规则里最大速度必须为零）在 `PRODUCE` 预扣费用并完成建造后，进入该玩家的待放置队列，不会在生产者附近自动出现。
- 步兵和载具仍然在合法空格直接生成并占格。若完成时没有空位，任务停在剩余 0 帧，等到有空位再生成。
- `PLACE` 消耗待放置队列中指定类型最早的一项。已完成的待放置项不能再通过 `CANCEL_PRODUCTION` 取消或退款。
- 非法 `PLACE` 会被忽略：不消耗队列、不生成实体、不改占格、资源和电力，表现与空批次相同（时钟仍会推进一帧）。

## 几何与地形

- 指令给出的单元格是占地矩形的西北角（最小 X、最小 Y）。宽高来自该建筑类型的 `footprintWidth()` 与 `footprintHeight()`。
- 矩形内每一格都必须在地图边界内。
- 可放置地形与可通行地形相同：不能是 `GridGameMap.BLOCKED_TERRAIN_ID`。
- 矩形内每一格当前都必须空闲。

## 邻接

- 占地必须与己方一座存活建筑的占地正交相邻（共享一条边）。仅对角相接不算相邻，矩形重叠也不算。
- 若该玩家还没有任何存活建筑，则必须与己方一座存活单位的占地正交相邻，以便落下第一座建筑。
- 不能靠敌方建筑或单位来满足邻接。

## 电力

- `PlayerEconomyView.powerSupplied()` 与 `powerConsumed()` 是该玩家全部存活单位对应规则值的合计。
- 合成发电厂占地 2×2，供电 100；合成兵营占地 2×3，耗电 10。没有这类建筑时电力为 `0/0`，界面不得编造数值。
- 本节点不模拟电力不足导致的建筑关机或其他惩罚。

## 演示

```bash
./gradlew :openra2-tools:run --args="place-png /tmp/openra2-place.png"
./gradlew :openra2-tools:run --args="sim-png /tmp/openra2-place-before.png --scenario place --ticks 12 --sidebar"
```

默认 `place` 场景会在第 0 帧排队发电厂与兵营，在可放置帧把发电厂放到 (2, 1)、把兵营放到 (4, 1)。
