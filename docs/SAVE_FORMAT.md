# OpenRA2 第 1 版存档格式

本格式是显式的小端二进制布局，由 `org.openra2.sim.save.BinarySaveFormat` 编解码。不得使用 Kryo、Java 内置对象序列化或其他隐式格式。权威字段顺序以该类的 JavaDoc 与实现为准。

规则表本身不写入存档，只写入规则指纹。加载时必须提供指纹一致的 `Rules`，否则失败。

## 布局

全部多字节整数均为小端。字符串为 `uint16` 长度前缀后的 UTF-8 字节，不写入 `\0` 终止符。

1. `OR2S`：4 字节 ASCII 文件头。
2. `formatVersion`：int32，当前必须为 `1`。
3. `tick`、`checksum`、`rngState0`、`rngState1`：各 int64。
4. `ticksPerSecond`：int32。
5. `rulesFingerprint`、`randomSeed`：各 int64。
6. `startingResources`：int32。
7. 地图标识：`AssetKind` 名称（uint16 长度 + UTF-8）以及逻辑名称（同样编码）。
8. `width`、`height`：int32。
9. 障碍坐标：先写长度为 int32 的 X 数组，再写同样长度编码的 Y 数组。
10. 地形标识：带 int32 长度前缀的 int32 数组，元素个数必须等于 `width * height`，行优先。
11. 玩家数量 int32，随后每名玩家写出阵营、起始格 X/Y 与当前资源（各 int32）。
12. 每名玩家的生产队列：任务数 int32，随后每项 `typeId`、`remainingTicks`、`cost`。
13. 单位数量 int32，随后每个单位按 `BinaryGameSave.SavedUnit` 字段顺序写出。定点坐标使用 raw int32，朝向使用 brads int32，存活与攻击移动为 `0` 或 `1` 的 u8。
14. 弹道数量 int32，随后每个弹道的标识、玩家、武器、坐标 raw 与目标标识。
15. `nextUnitId`、`nextProjectileId`：int32。
16. 迷雾：已探索位图与可见位图各 `playerCount * width * height` 字节。
17. `OR2E`：4 字节 ASCII 文件尾，用于发现截断。文件尾之后不得再有字节。

无法识别的文件头、不支持的版本、截断、损坏的文件尾或多余字节都会使读取以 `IOException` 失败。

## 恢复约定

加载后必须恢复逻辑时钟、`DeterministicRng` 状态、地图与占格、经济、生产队列、单位（含已死亡单位）、弹道、迷雾和校验和。随后用同一指令序列继续 `step`，校验和必须与未存档的对照局一致。
