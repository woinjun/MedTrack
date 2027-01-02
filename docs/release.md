# MedTrack 构建与发布

## 当前状态

3.5.0 使用 com.medtrack.app，versionCode 为 37。正式 APK 沿用本地签名。公开仓库 woinjun/MedTrack 的 Releases 提供安装包和 SHA256SUMS，历史版本可通过 Git 标签查看源代码。

正式构建启用 R8 裁剪未使用的依赖。保留 com.medtrack 包内的类、成员、源文件名和行号，关闭混淆与优化。发版前核验签名、DEX 和 Room 生成类，真机重点复测冷启动与覆盖升级。

## 版本与检查

1. 在 version.properties 写入递增的 versionCode、三段式 versionName 和 stage。CHANGELOG.md 最上面的二级标题应为「版本名-阶段」，例如 3.5.0-stage33。
2. 使用 JDK 17、Node 22、Android SDK 35、Build Tools 35.0.0 与项目 Gradle Wrapper。执行以下检查。

```sh
node scripts/version.mjs
./gradlew testDebugUnitTest :core:model:test lintDebug :app:assembleDebug :app:assembleRelease
```

3. CI 接收 push、pull_request 和手动触发，校验版本、编译、运行测试和 Lint，上传 Debug APK 与摘要，保留 14 天。全新运行器生成的调试证书可能与本地不同。请勿用 CI 临时包替换存有数据的本地测试版。

## 正式版验收

- 通过 Node.js 24 执行 `node scripts/volume-check.mjs` 可复核大样本的 SQLite 查询及汇总。详见[验证记录](validation.md)。
- 使用 Android 构建工具核验对齐、包名、版本码和签名证书。发布后将远端 APK 的 SHA-256 与本地签名包及 SHA256SUMS 比对。
- 3.0.0 发布时清理旧 Release 及附件，保留 Git 标签和提交历史。应用更新始终查询最新公开正式版。
- 设备安装、WebDAV 和大账本体验的检查见[真机清单](device-acceptance.md)。

## 可选的云端签名环境（当前未启用）

在 GitHub 的 production 环境中设置仅允许 main、必需审批人、禁止自行审批等保护，限制工作流和主分支修改权限。若仓库方案不支持所需审批保护，先不要装入生产密钥。对照 [GitHub 环境配置文档](https://docs.github.com/en/actions/how-tos/deploy/configure-and-manage-deployments/manage-environments) 核实可用能力。

| 名称 | 类型 | 内容 |
|---|---|---|
| MEDTRACK_STORE_BASE64 | 环境 Secret | 离线保管的发布密钥库的 Base64 文本 |
| MEDTRACK_STORE_PASSWORD | 环境 Secret | 密钥库密码 |
| MEDTRACK_KEY_ALIAS | 环境 Secret | 发布别名 |
| MEDTRACK_KEY_PASSWORD | 环境 Secret | 私钥密码 |
| MEDTRACK_CERT_SHA256 | 环境变量 | 经独立核对的证书 SHA-256，小写十六进制，无冒号 |

不要把以上内容写进源码、仓库变量文件、聊天或 APK。妥善离线备份发布密钥。GitHub Actions 自动提供的 GITHUB_TOKEN 仅在对应作业中使用。

## 可选的云端发布流程

1. 获得授权后，从 main 手动触发 Signed release draft，填写与版本文件匹配的标签，例如 v3.5.0。版本回退、已有正式标签或版本不匹配会中止。重新运行请重跑完整工作流。
2. 构建作业验证并上传未签名 APK 和更新说明，保留 1 天。审批后的签名作业使用独立运行器，通过 Android apksigner 签名并核验证书摘要，生成 SHA256SUMS。签名产物保留 14 天。
3. 工作流使用 [gh release create --draft](https://cli.github.com/manual/gh_release_create) 生成未发布草稿。核对提交、包名、证书、文件摘要、安装与升级后，另行取得用户明确确认才可发布。不得通过聊天传输密钥。
4. 版本页内置公开仓库地址。检查更新读取最新正式 Release，草稿不参与更新。
5. 应用在下载后自动检查包名、版本、签名与文件摘要。调试版与正式版数据独立，迁移前创建并验证加密备份。
