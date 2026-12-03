# OpenRA2 编码规范

本规范从仓库初始化起即生效，并由 `./gradlew check` 强制执行。违反即失败，不能先写再补。

## 1. 语言与工具链

- 语言版本为 **JDK 21 LTS**。
- 主构建禁止 `--enable-preview`，禁止使用预览特性。
- 编码为 UTF-8，换行为 LF。
- Java 源码缩进为 4 个空格。Spotless 使用 **google-java-format 的 AOSP 风格**（官方 4 空格变体）；不要改回默认的 2 空格 Google 风格。

## 2. 标识符与注释语言

- 包名、类型名、方法名、字段名、枚举常量一律使用英文。
- JavaDoc、方法注释和行内注释使用中文。

## 3. 文档注释

- 每个公开或受保护的类型、方法、构造器和常量字段都必须有完整 JavaDoc：首句说明职责，并以句号（`.` 或 `。`）结束；`@param`、`@return`、`@throws` 必须写全。
- 每个包必须包含 `package-info.java`。
- 私有方法只要包含非显而易见的逻辑，也必须有方法注释，说明为什么这样做。
- 行内注释只解释“为什么”，以及容易误读的算法、边界、顺序或确定性约束。禁止给 `i++` 这类语句添加废话注释。

## 4. 命名与结构

- 命名必须能从名字读出职责。类型用名词或名词短语（`Simulation`、`CommandBatch`），方法用动词短语（`step`、`publish`、`findPath`），布尔用 `is` / `has` / `can`。
- 禁止 `tmp`、`data1`、`handle`、`process` 这类空名字。
- 一个类型只做一件事。包结构必须与模块边界一致。

## 5. 实现必须优雅

- 抽象要完整，职责要清晰，不要留下半套子。
- 能在当前阶段正确写完的能力，必须一次写对，并配上测试。
- 新增 API 时先把契约想清楚，再写实现，不要用临时分支拼凑。

## 6. 无论何时都不做临时性处理

- 禁止 `TODO`、`FIXME`、`HACK`、`XXX`。Checkstyle 会拒绝这些词。
- 禁止空的 `catch`、吞掉异常、注释掉的死代码、临时开关，以及“先这样写以后再改”的实现。
- 禁止 `throw new UnsupportedOperationException("not implemented")`。
- 禁止返回默认值或空值来假装已经实现。
- 还没有能力正确写完的部分，只落契约接口与不可变数据类型，不要造一个会谎的类。

## 7. 严格按模块职责开发

- 不要把渲染放进 `openra2-simulation`。
- 不要把 INI 解析放进 `openra2-core` 或框架模块；它只属于 `mods/yr`。
- 不要让 `openra2-core` 依赖 LWJGL 或其他原生库。
- `vk*` 与 LWJGL Vulkan 只能出现在 `org.openra2.renderer.vulkan`。
- 内容包只能依赖 `openra2-mod`。
- 渲染只能读取 `WorldView`，不能依赖 simulation 实现。

## 8. 确定性硬约束

适用于 `openra2-core` 与 `openra2-simulation` 的逻辑路径，并由 Checkstyle 额外规则检查：

- 禁止使用 `float`、`double` 和 `java.lang.Math`。必须使用自写定点与确定性数学类型。
- 禁止用 `HashMap`、`HashSet` 或 `IdentityHashMap` 做遍历。需要映射时使用按插入顺序或稳定排序的容器。
- 禁止 `parallelStream()`。若需并行，必须分区计算，再按稳定标识归约。
- 逻辑循环禁止使用虚拟线程。
- 逻辑随机数必须使用 `DeterministicRng`，禁止 `java.util.Random`。

浮点只允许出现在渲染插值和屏幕坐标中。

## 9. 明确不用的依赖

禁止将下列技术作为底座或引入主构建：

- LibGDX
- Ashley 或其他更新顺序不稳定的通用 ECS
- Kryo / KryoNet / Java 内置对象序列化（作为存档或网络的唯一格式）
- 用 Guava EventBus 驱动模拟
- JavaFX（正式游戏界面）

## 10. 日志与空值

- 日志只用 SLF4J，禁止 `System.out` 和 `System.err`。
- 公共 API 默认不允许无文档的 `null`。可选缺失必须使用 `Optional` 或在 JavaDoc 中明确写出。
- 公共入口使用 `Objects.requireNonNull` 校验，并提供有意义的参数名。

## 11. 构建检查

`./gradlew check` 必须同时通过：

- 单元测试（JUnit 5）
- Spotless（google-java-format AOSP）
- Checkstyle（JavaDoc 完整性、未使用的 import、空 catch、禁止临时标记等）
- Error Prone

任何一项失败，构建就不算通过。提交前先运行 `./gradlew check`。
