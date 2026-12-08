# 发布记录（Release Notes 归档）

每个版本一个文件夹：`docs/releases/<版本号>/`，内含

| 文件 | 说明 |
|---|---|
| `RELEASE_NOTES.md` | 该版本的发布说明。**GitHub Release 正文与此文件同源**（`release.yml` 按 tag 读取）。 |
| `SHA256SUMS.txt` | 该版本产物的校验和，随 Release 附件一起分发。 |

构建产物（`starrealm.jar` / `starrealm-velocity.jar` / `starrealm-fabric-*.jar`）**不进源码库**，
统一通过 [GitHub Releases](https://github.com/ChaosSurvivalProject/StarRealm/releases) 分发（见 `.gitignore`）。

## 目录

| 版本 | 发布说明 | 校验和 | GitHub Release |
|:---|:---|:---|:---|
| **v3.8.1-verified** | [RELEASE_NOTES.md](v3.8.1-verified/RELEASE_NOTES.md) | —（见 GitHub Release 附件） | [v3.8.1-verified](https://github.com/ChaosSurvivalProject/StarRealm/releases/tag/v3.8.1-verified) |
| **v3.8.1** | [RELEASE_NOTES.md](v3.8.1/RELEASE_NOTES.md) | —（见 GitHub Release 附件） | [v3.8.1](https://github.com/ChaosSurvivalProject/StarRealm/releases/tag/v3.8.1) |
| v3.8.0 | [RELEASE_NOTES.md](v3.8.0/RELEASE_NOTES.md) | [SHA256SUMS.txt](v3.8.0/SHA256SUMS.txt) | [v3.8.0](https://github.com/ChaosSurvivalProject/StarRealm/releases/tag/v3.8.0) |
| v1.2.0 | [RELEASE_NOTES.md](v1.2.0/RELEASE_NOTES.md) | [SHA256SUMS.txt](v1.2.0/SHA256SUMS.txt) | [v1.2.0](https://github.com/ChaosSurvivalProject/StarRealm/releases/tag/v1.2.0) |
| v1.1.0 | [RELEASE_NOTES.md](v1.1.0/RELEASE_NOTES.md) | [SHA256SUMS.txt](v1.1.0/SHA256SUMS.txt) | [v1.1.0](https://github.com/ChaosSurvivalProject/StarRealm/releases/tag/v1.1.0) |
| v1.0.0 | [RELEASE_NOTES.md](v1.0.0/RELEASE_NOTES.md) | [SHA256SUMS.txt](v1.0.0/SHA256SUMS.txt) | [v1.0.0](https://github.com/ChaosSurvivalProject/StarRealm/releases/tag/v1.0.0) |

> v1.3.0 – v3.7.0 只在 GitHub Release 留档，未在仓库内单独存发布说明；
> 其变更已并入 [v3.8.0 发布说明](v3.8.0/RELEASE_NOTES.md) 的「自 v3.4.0 以来的变化」一节。
> v3.5.0 / v3.7.0 两个版本当时未打 tag（内容随后续版本一起发布）。

## 发版流程

1. 在 `docs/releases/<版本号>/RELEASE_NOTES.md` 写好发布说明（本文件同目录约定见上表）。
2. 打附注 tag 并推送：`git tag -a v<版本号> -m "v<版本号>" && git push origin v<版本号>`。
3. CI（`.github/workflows/release.yml`）在 tag 上自动构建三端 jar、生成 `SHA256SUMS.txt`，
   并以该版本的 `RELEASE_NOTES.md` 作为正文创建 GitHub Release。
4. 需要归档校验和时，把 Release 上的 `SHA256SUMS.txt` 放回对应版本目录。
