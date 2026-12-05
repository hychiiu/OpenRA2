# 参与 OpenRA2

在修改代码或文档前，请按顺序阅读：

- [开发代理与协作者规范（AGENTS.md）](AGENTS.md)
- [架构说明（ARCHITECTURE.md）](ARCHITECTURE.md)
- [开发路线图与里程碑（docs/ROADMAP.md）](docs/ROADMAP.md)
- [编码规范（docs/CODING_STANDARDS.md）](docs/CODING_STANDARDS.md)
- 若涉及渲染：[渲染管线审计报告（docs/RENDERING_AUDIT.md）](docs/RENDERING_AUDIT.md)

## 提交前必检

1. 若完成了某个里程碑或调整了范围，必须在同一个提交中更新 [docs/ROADMAP.md](docs/ROADMAP.md) 的状态与「里程碑调整与偏差记录」。
2. 严禁提交任何原版零售文件，严禁在 Apache-2.0 协议下直接复制/直译 GPL-3.0 源码。
3. 在仓库根目录运行以下全量门禁，保证 Spotless、Checkstyle、Error Prone 与全部测试 100% 通过后方可提交：

```bash
./gradlew spotlessApply && ./gradlew check
```
