# 最终验证记录

> 本文保留旧版历史结果。1.1.0 浅蓝青改版的构建、运行截图及验证结果见 [新版交付记录](UI_IMPLEMENTATION.md)。

验证日期：2026-11-30（Asia/Shanghai）。

2026-12-26 补充：小米 23113RKC6C / Android 16 真机验收与同期 PostgreSQL 回归见 [真机验收记录](PHYSICAL_DEVICE.md)。下文保留 2026-11-30 的历史验证结果，两次验证的环境与范围分别记录。

## 安卓构建检查

`gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug --no-daemon` 成功。

Android Lint：0 个错误，17 个警告，主要是可更新的依赖/目标 SDK、可选备份规则及 KTX 建议。没有把 `testDebugUnitTest NO-SOURCE` 计作通过的测试。

实际环境：Gradle 9.5.0、AGP 9.3.3、Android SDK 36、Android Studio JBR 25。测试库仅供 androidTest，采用支持现有系统镜像的 AndroidX Test / Espresso 版本，不进入产品运行依赖。

交付 APK：`artifacts/HometownSharedRide-1.0.0-debug.apk`，42,709,351 字节。

SHA-256：`47EF950A73ED023732BB9388967120BD826A3DA004AF401164CF2BFED9613352`。

## PostgreSQL 业务检查

本次暖橙 UI 改版未修改服务端；以下保留已完成的业务测试记录，本次另行重跑安卓真实接口操作流程。

PostgreSQL 17.11、本机独立 `hometown_test` 库：**35 passed**，0 failures，0 errors。

完整报告：[postgresql-tests.xml](test-results/postgresql-tests.xml)。新增身份转换、未结束乘客业务阻止转换、角色与发布并发竞争、旧数据冲突迁移等检查。覆盖座位并发、申请/邀请的双方同意、电话补记与重复关联、多次出行、隐私、意向、接替回滚、并发取消、注册权限、活动需求唯一约束和管理员操作。

测试夹具使用固定用户 ID，已显式推进 PostgreSQL 自增序列，从而让注册用例验证真实的数据库自动分配 ID。测试夹具拒绝使用不符合 `test_*` / `*_test` 命名的 PostgreSQL 数据库，以免误清演示或真实业务数据。

## SQLite 演示配置检查

独立临时文件数据库：**35 passed**，0 failures，0 errors。

完整报告：[sqlite-tests.xml](test-results/sqlite-tests.xml)。与 PostgreSQL 使用同一组业务测试。测试框架有一条 Starlette 关于未来 HTTPX 测试客户端切换的弃用提示，不影响本次断言和接口运行。

## 安卓模拟器集成检查

独立 Android 37.1 x86_64 / 16 KB 页模拟器：**OK (1 test)**，62.346 秒。包含完整约车和身份转换流程。

结果：[android-instrumentation.txt](test-results/android-instrumentation.txt)。这个测试实际通过原生页面完成：

1. 乘客登录并浏览真实后端行程；
2. 关联已有需求，勾选确认含义，提交申请；
3. 查看待确认状态；
4. 退出并切换为车主，接受申请；
5. 补充 `14:30` 接人时间与上车地点；
6. 切回乘客确认能看到新的安排；
7. 打开发布、消息与社区页面；
8. 注册新乘客，提交成为车主申请；
9. 两位已有车主分别提供认识依据，管理员通过审核；
10. 新车主登录后只能看到车主发布及管理入口，乘客和管理员也有各自入口。

自动化测试使用独立的 8001 端口服务和每次新建的测试数据库，不修改 8000 端口的明天验收数据。

本次新增乘客和车主首页的 360dp、320dp 窄屏及 320dp / 1.3 倍字体检查，断言路线、主要操作及导航关键文字的可见宽高，并保存截图。恢复默认显示设置后继续执行约车流程，验证配置变化后操作仍可用。修复了恢复已有登录状态时 `busy` 未复位、按钮不可用的问题。

已查看真实截图，首页、乘车安排、发布页与社区页未见明显重叠、遮挡或截断关键操作；发布和社区长内容可滚动。

![首页](screenshots/02-explore.png)

![已约好并补充接人时间](screenshots/05-pickup.png)

![车主找乘客首页](screenshots/09-driver-home.png)

![车主独立发布页](screenshots/10-driver-publish.png)

![乘客 320dp / 1.3 倍字体](screenshots/responsive-passenger-320-1.3.png)

![车主 320dp / 1.3 倍字体](screenshots/responsive-driver-320-1.3.png)

## 数据迁移与启动检查

- SQLite：空库执行 Alembic `upgrade head`，随后 `alembic check` 返回 `No new upgrade operations detected`。
- PostgreSQL：独立迁移测试库执行全部四次迁移，随后 `alembic check` 返回相同结果。
- `Start-Demo.ps1`：已实际启动、迁移并建立演示数据。
- `Start-PostgresDemo.ps1`：已实际启动本机 PostgreSQL 配套后端，演示 API 使用 8000 端口。
- PowerShell 脚本语法已解析检查。

## 尚需外部配置的检查

高德地图在线底图、在线地点提示与账号授权需要有效的 Android 平台 Key / Web 服务 Key。目前只验证 SDK 编译、无 Key 提示与手工地点业务，不宣称在线地图已验收成功。

Docker 配置已提供，但本机未安装 Docker，因此没有声称运行过容器。真实数据库与 API 验证使用本机 PostgreSQL 便携实例。2026-11-30 未验证真机、发布签名和后台厂商推送；2026-12-26 的真机补充结果见本文开头链接，发布签名和厂商推送仍未验证。
