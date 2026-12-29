# MedTrack 构建与发布

## 当前状态

1.5.1 使用 com.medtrack.app 和本地独立签名，versionCode 为 11。授权范围为私有仓库 woinjun/MedTrack 的源码与签名 APK 草稿。密钥留在本地，本次不使用云端签名。后续升级必须沿用相同密钥并递增版本号。

## 版本与检查

1. 在 version.properties 写入递增的 versionCode、三段式 versionName 和 stage。CHANGELOG.md 最上面的二级标题应为「版本名-阶段」，例如 0.7.0-stage7。
2. 使用 JDK 17、Node 22、Android SDK 35、Build Tools 35.0.0 与项目 Gradle Wrapper。执行以下检查。

```sh
node scripts/version.mjs
./gradlew testDebugUnitTest :core:model:test lintDebug :app:assembleDebug :app:assembleRelease
```

3. CI 接收 push、pull_request 和手动触发，校验版本、编译、运行测试和 Lint，上传 Debug APK 与摘要，保留 14 天。全新运行器生成的调试证书可能与本地不同。请勿用 CI 临时包替换存有数据的本地测试版。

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

## 正式发布流程

1. 获得授权后，从 main 手动触发 Signed release draft，填写与版本文件匹配的标签，例如 v0.7.0。版本回退、已有正式标签或版本不匹配会中止。重新运行请重跑完整工作流。
2. 构建作业验证并上传未签名 APK 和更新说明，保留 1 天。审批后的签名作业使用独立运行器，通过 Android apksigner 签名并核验证书摘要，生成 SHA256SUMS。签名产物保留 14 天。
3. 工作流使用 [gh release create --draft](https://cli.github.com/manual/gh_release_create) 生成未发布草稿。核对提交、包名、证书、文件摘要、安装与升级后，另行取得用户明确确认才可发布。不得通过聊天传输密钥。
4. GitHub 构建默认使用当前仓库地址。本地包可在设置的版本页填写受信任的 owner/repo。使用系统浏览器登录私有仓库并手动检查发布页，未发布的草稿不会作为普通更新提供。
5. 下载 APK 后从版本页核对版本、包名、证书和 SHA-256，逐字比对可信来源的摘要。最终验签由 Android 安装器执行。调试版与正式版数据独立，迁移前创建并验证加密备份。
