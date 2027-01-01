# 正式课程交付

使用 `gradlew.bat :app:assembleClassroom`。输出关闭调试，包名沿用已配置高德授权的 `cn.hometown.ride.devicecheck`，签名使用现有课堂调试证书配置，不代表应用商店发行证书。源码不包含签名私钥；其他电脑构建后应更新高德签名SHA1授权。

课堂版通过 DataStore 生成安装私有随机凭据，随 API 和独立媒体请求发送 `X-Demo-Installation`。普通开发构建不发送此头，继续使用原共享开发环境。首次升级进入课堂模式时只移除本地原开发会话，不调用账号全局退出；不会删共享业务。

服务端 `demo_installations.py` 在 PostgreSQL 中为每个凭据创建独立 schema，从 `demo_template_v1` 复制固定起点，排除 tokens。DDL、复制及序列调整同事务完成；并发首次访问通过锁串行化。后续不自动恢复。空间与令牌均在服务端隔离，同一安装的三端共用一份副本。

本次模板由用户明确授权，从已封存三端母版复制到现有 Neon 数据库的新 schema，当前 public 业务及原母版文件不变。私有快照不提交源码。重部署时，可先配置自己的 PostgreSQL、运行 Alembic 及 `python -m app.seed` 并核对数据，再执行 `python scripts/initialize_classroom_template.py --confirm-copy-from-public` 创建自己的固定模板。已存在模板时脚本拒绝覆盖；普通接口不提供恢复或访问其他安装的入口。

卸载或清除本应用数据会丢失本地安装凭据，随后获得新副本；旧副本不会自动恢复。更新保留凭据和改动，Android 系统备份关闭。初始化上限为500份副本，达到上限需服务维护，不删除既有数据。

数据结构迁移仍由Alembic管理；本次未改变public模型，新schema初始化使用当前模型。后续模型升级需另外设计既有安装副本和模板升级策略，不应直接对旧模板套用不兼容结构。

## 可选ARM64构建

执行`gradlew.bat :app:assembleClassroomArm64`，仅打包arm64-v8a，版本名1.5.1-classroom-arm64。保留关闭调试、签名、包名及安装隔离设置。不支持32位系统，不能仅按CPU宣传判断兼容性。原classroom双架构包保留，不对既有APK做事后删库。新打包配置以main源码及其提交为准，既有v1.5.1标签不强制移动。
