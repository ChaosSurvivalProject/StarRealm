# StarRealm v1.1.0 — 2D/3D 地图 + 跨服 + MySQL

在 v1.0.0（融合 nation-realm + ImprovedFactions）基础上，把此前标注为"进行中/骨架"的部分全部落地。

## 下载

| 文件 | 用途 | 部署位置 | 环境 |
|---|---|---|---|
| `starrealm.jar` | 服务端主插件（含 MySQL 驱动与 JDBC 仓储） | `plugins/` | **Purpur 1.21.11 / Java 21** |
| `starrealm-fabric-1.0.0.jar` | 客户端地图（2D/3D + 阵营叠加 + 地点标记） | 玩家 `mods/`（可选） | **Fabric 1.21.11 / Java 21** |
| `starrealm-velocity.jar` | 跨服状态桥（版本仲裁 + 幂等转发） | Velocity 代理 `plugins/`（可选） | **Velocity 3.4 / Java 17+** |
| `SHA256SUMS.txt` | 校验和 | `sha256sum -c SHA256SUMS.txt` | — |

## 本次更新

- **合并极简 2D 小地图**（simple-minimap 已停更）：地形色块采样、探索持久化、地点标记 GUI、行游程 HUD 渲染，与服务端权威阵营归属叠加为同一张图；未探索区域保持中性灰。
- **3D 等距地图**：`IsometricProjector` 高度投影 + `ViewFrustum` 视锥裁剪 + `HeightStore` LRU 有界缓存（默认 2048 区块≈2MB）；V 键切换 2D/3D，B 键切换色盲图案，G 键管理标记。
- **跨服模块**：Velocity 3.4 代理桥，按版本仲裁后幂等转发占领更新，代理只转发状态不参与规则判定。
- **MySQL 仓储**：`JdbcFactionRepository` 全参数化查询（防注入）+ 单事务回滚 + 快照往返；未配置数据库用户名时自动降级为内存仓储。MySQL 驱动已打入 fat jar，无需另装。
- 服务端 fat jar 6.9MB，**129 项自动化测试全部通过**。

## 按键

`M` 地图 · `V` 2D/3D · `B` 色盲 · `G` 地点标记

## 部署提示

- 数据库：执行 `V1__baseline.sql` → `V2__radio.sql` → `V3__factions.sql`；在 `config.yml` 填 `database.user/password` 即启用 MySQL 持久化，留空则内存运行。
- 跨服：把 `starrealm-velocity.jar` 放入 Velocity 代理 `plugins/`，插件消息通道 `starrealm:data`。
- 客户端安装完全可选：不装也能正常进服游玩，所有规则由服务端权威判定。
