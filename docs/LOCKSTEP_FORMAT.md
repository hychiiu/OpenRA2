# OpenRA2 第 1 版锁步帧格式

本格式是显式的小端二进制布局，由 `org.openra2.sim.network.LockstepWireFormat` 编解码。不得使用 Kryo、KryoNet 或 Java 内置对象序列化。进程内锁步可以直接交换对象；本布局用于测试往返和未来的字节流传输。权威字段顺序以该类的 JavaDoc 与实现为准。

## 布局

全部多字节整数均为小端。字符串为 `uint16` 长度前缀后的 UTF-8 字节。

1. `OR2L`：4 字节 ASCII 帧头。
2. `formatVersion`：int32，当前必须为 `1`。
3. `kind`：u8。`1` 表示指令批次，`2` 表示校验和。
4. `playerId`、`tick`：各 int32。
5. 若为指令帧：指令数量 int32，随后每条指令写出 `tick`、`playerId`、种类名称（uint16 长度 + UTF-8）、主目标、次目标、单元格 X/Y、类型标识与数量（各 int32）。
6. 若为校验和帧：`checksum` 为 int64。校验和对应报告时的 `WorldView.tick()`，也就是步进后发布的快照帧。
7. `OR2E`：4 字节 ASCII 帧尾。帧尾之后不得再有字节。

无法识别的帧头、版本、种类、截断、损坏的帧尾或多余字节都会使读取以 `IOException` 失败。

## 会话规则

各方必须在同一逻辑帧提交已排序的 `CommandBatch`。只有全部到齐后才能取出合并批次并 `step`。不得回滚、跳帧或追帧。某方指令未到时，`isTickReady` 保持为假，整局等待。调用方若不再等待，应以 `TIMED_OUT` 结束会话，而不是推进不完整的帧。全部参与者报告同一快照帧的校验和后，若不一致则会话进入 `DESYNC` 并抛出明确异常。
