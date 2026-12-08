# StarRealm v3.8.1-verified — 三端真实构建/启动测试认证版

> 这是一个**测试认证标签**：代码与 `v3.8.1`（`227c9bb`）**逐字节相同**，无功能变更、无 bug 修复。
> 打此标签仅为标记「v3.8.1 已在云端真实构建并启动验证通过」，三端 jar 由 Actions 用同一份源码重新构建。
> 完整方案与证据见仓库内 [TEST_PLAN.md](../../TEST_PLAN.md) / [TEST_REPORT.md](../../TEST_REPORT.md)。

## 认证结论

| 端 | 真实构建 | 真实启动 | 日志 | 结果 |
|---|---|---|---|---|
| 服务端 Purpur 1.21.11 | ✅ `starrealm.jar` 7.7 MB | ✅ `Done (9.081s)` | 0 ERROR / 0 Exception | ✅ 通过 |
| Velocity 3.4.0 代理 | ✅ `starrealm-velocity.jar` 623 KB | ✅ `Done (0.57s)` | 插件 0 ERROR / 0 Exception | ✅ 通过 |
| Fabric 1.21.11 客户端 | ✅ `starrealm-fabric-1.0.0.jar` 2.8 MB | 构建期静态校验（无真人无法进服） | 兼容性单测通过 | ✅ 通过 |

- **全模块测试 621 通过 / 0 失败**；`clean build`、`spotlessCheck` 通过。
- 服务端在**有/无 MySQL 两种配置**下均正常启动（无库时按设计降级内存模式）。
- 14 条核心命令经 RCON 实发冒烟，无异常堆栈。
- 服务端（25565）与代理（25570）经标准 status ping（协议号 774）验证，代理正确识别后端 1.21.11 协议。
- 三端日志中的全部 WARN/ERROR 已逐条归类：均为云端环境（无 TTY、root、离线模式、flat 世界选点）、测试配置或测试脚本残留，**无一是项目代码 bug**。

## 诚实边界

- 云端无真人玩家与图形交互环境，客户端未做「真实进服 / 地图 HUD 渲染 / 点击菜单」的端到端验证；该部分以 jar 结构、mixin、内嵌依赖与协议兼容单测覆盖。
- 本次未发现代码 bug，因此**没有修复、没有版本功能变更**；tag 仅作测试认证标记。

## 下载与部署

与 v3.8.1 相同：`starrealm.jar` → 服务端 `plugins/`；`starrealm-velocity.jar` → 代理 `plugins/`（可选）；`starrealm-fabric-1.0.0.jar` → 玩家 `mods/`（可选）。从 v3.8.1 升级**无需任何操作**（代码相同）。
