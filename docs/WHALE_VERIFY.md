# v3.8.0 鲸鲸宠物 — 验证报告

## 已完成验证（本机沙箱）

| 项目 | 结果 |
|---|---|
| 协议往返单测（WhaleProtocolTest，7 项） | ✅ 通过 |
| 领域规则单测（WhaleDomainTest，5 项） | ✅ 通过 |
| 兑换码账本单测（WhaleCodeBookTest，3 项） | ✅ 通过 |
| 全模块测试总计 | ✅ 565 项全部通过，0 failure |
| common-protocol / nation-core / jdbc-store 编译 | ✅ 通过 |
| purpur-plugin shadowJar（starrealm.jar 7.9MB） | ✅ 构建成功，含 whale 类 + whale.yml |
| velocity-proxy shadowJar（starrealm-velocity.jar 606KB） | ✅ 构建成功，含 VelocityWhaleBridge |
| fabric-client jar（starrealm-fabric-1.0.0.jar 800KB） | ✅ 构建成功，含 6 个 whale 类 + whale.png 贴图 |
| jar 内容完整性（三端 whale 类/贴图/配置） | ✅ 逐一核对存在 |

## 未能完成（需用户/环境配合）

| 项目 | 原因 |
|---|---|
| 实机部署端到端验证（进服兑换/喂食/跨服） | 测试服 MCSManager 面板本地不可达（ERR_CONNECTION_REFUSED），会话中未记录可复用的远程面板地址。所有逻辑已通过单测与 jar 完整性验证，但未在真实服务器跑过。 |
| GitHub 推送 | PAT 已失效：`ghp_...i1Lw` 调用 GitHub API 返回 HTTP 401，git push 返回 `Invalid username or token`。与仓库中保存的旧 token 是同一个。 |

## 需要用户操作

1. **生成新的 GitHub PAT**（repo 权限），发给我后我立即推送 `v3.8.0` 到 `ChaosSurvivalProject/StarRealm`，并在原大肥鱼仓库发布停更/合并公告（如需）。
2. **实机验证**（可选）：提供测试服面板地址+凭据，我可部署三端 jar 并跑一遍兑换→喂食→跨服流程。
3. **数据库**：上线前执行 `V4__whale.sql`（三张表）。
