# 家乡顺风车 Android App

面向河源老乡往返广州的原生安卓应用，包含 Kotlin + Jetpack Compose 客户端、FastAPI 后端和 PostgreSQL 数据库配置。

当前版本 1.3.0：原生地图找车首页、每趟独立填写和批量发布、80字备注、远期意向、私密总报价、双方同意开放电话、填写回程。操作与实际验证见 [1.3.0 验收指导](docs/ACCEPTANCE_1.3.md)。旧版本记录保留在 docs。

## 开始验收

1. 安装本机的 `artifacts/HometownSharedRide-1.3.0-devicecheck.apk`，或从 Android Studio 打开项目根目录并运行 `app`。
2. 日常真机体验使用云端地址 `https://hometown-shared-ride-api.onrender.com/`，不需要USB或电脑在线；云端演示密码见本机忽略文件 `.runtime/cloud-accounts.txt`，与下表本地密码不同。Render免费实例休眠后首次请求需要等待唤醒。需要本地开发时，在项目目录打开 PowerShell，运行 `./scripts/Start-PostgresDemo.ps1 -SkipInstall`。本次任务已在 `.tools/` 准备 PostgreSQL 便携环境。保持这个终端运行。
3. 模拟器使用默认地址 `http://10.0.2.2:8000/`。真机与电脑连同一 Wi-Fi，在登录页“连接设置”填写 `http://电脑局域网IP:8000/`。电脑防火墙需允许该本机服务被手机访问。
4. 使用下表账号。数据均为虚构；车主认证仅为课堂演示。

| 角色 | 手机号 | 密码 |
|---|---|---|
| 乘客小谢 | 13800000001 | Hometown123! |
| 阿林师傅 | 13800000002 | Hometown123! |
| 陈师傅 | 13800000003 | Hometown123! |
| 圈管理员 | 13800000009 | Hometown123! |

拿着手机逐步操作见 [按角色轮换登录的验收指导](docs/MANUAL_ACCEPTANCE.md)：每轮集中操作一个账号，完成后按提示换下一个角色。启动及验收范围见 [验收指南](docs/ACCEPTANCE.md)，设计取舍见 [设计文档](docs/DESIGN.md)，后续开发规则见 [AGENTS.md](AGENTS.md)。

新版 1.2.0 的改动与按角色体验步骤见 [1.2.0 验收](docs/ACCEPTANCE_1.2.md)。

1.2.1补齐找车首页地点选择与申请/发布回填，见 [首页地点修正验收](docs/ACCEPTANCE_1.2.1.md)。

## 主要功能

- 原生浅蓝青界面，整页找车输入、时刻表结果、独立约定/名单/接替页、往返月历；视觉规范见 [UI 样式](docs/UI_STYLE.md)。
- 乘客与车主使用独立入口：新账号默认乘客，可在“我的”申请转为车主；审核通过后只使用车主身份，暂不提供双向切换。车主管理集中处理乘客、行程、余座、补记和接替。

- 找顺风车与找乘客分栏，乘客填写起终点与日期，无需先选两个区域；车主主页显示未来行程、余座和熟人认识依据。
- 乘客手动添加每趟日期、地点、人数与备注，一次发布，各趟分别确认或取消；发布后可作为新回程的填写基础。车主仍可批量预排自己的计划。
- 乘客申请 / 车主邀请，由另一方确认；确认才占座，接人时间可后补。
- 电话与微信补记、站外乘客登记、已有申请关联和重复登记检查。
- 我的安排、具体接送位置、联系电话、取消恢复找车、整趟取消、车主接替和变更记录。
- 长期意向不独占需求；仅车主/指定车主可见的私密需求由后端过滤。
- 站内通知、社区留言、认识依据、车主准入审核、成员停用与留言隐藏。
- 按车主找车：车主列表支持姓名/车辆搜索、日期筛选、透明活跃度排序和“红心车主优先”；进入车主行程页可按日期查看未来行程，把自己的开放需求推送给车主，车主审核“纳入行程”后建立约定并占座。
- 行程/需求发布后可在规则内编辑：有待确认/已确认约定时禁止改路线/时间/日期，容量不能低于已占座位；约定保存创建时的路线时间快照，历史不被后续编辑改写。车主发布行程带“备注（选填）”并支持每周重复 1—8 周的批量预排。
- 消息页顶部刷新与“全部已读”，支持“全部/约车请求/行程变动/账号/其他”分类；“全部已读”只作用于当前分类（“全部”标签下才是全量）。
- 高德原生地图选点与地点提示接口；未提供 Key 时可使用手工地址完成核心约车流程。

## 从 Git 源码启动

需要 Python 3.11+、JDK 17+（本机用 Android Studio JBR 25）、Android SDK 36，以及网络下载锁定依赖。Gradle Wrapper 已提交，无需自行安装 Gradle。

### 快速本机演示

```powershell
./scripts/Start-Demo.ps1
```

脚本自动创建虚拟环境、安装锁定依赖、迁移数据库、创建演示账号，并启动 API。默认使用 `.runtime/demo.db` SQLite，方便不安装 PostgreSQL 的同学运行。如果已有 `DATABASE_URL`，脚本使用指定数据库。正式共享数据使用 PostgreSQL。

### PostgreSQL（跨机器可复现）

有 Docker 时，把 `.env.example` 复制为 `.env`，设置随机 `POSTGRES_PASSWORD`，在根目录运行：

```powershell
docker compose up --build -d
docker compose exec api python -m app.seed
```

API 在 8000 端口。容器启动时自动执行 Alembic 迁移。`seed` 只在首次创建虚构演示数据，不在每次服务启动时自动创建演示账号。

本机没有 Docker 时，提供 PostgreSQL 的 `bin` 路径：

```powershell
./scripts/Start-PostgresDemo.ps1 -PostgresBin 'D:/PostgreSQL/bin'
```

脚本在项目 `.tools/pgdata` 创建仅监听 `127.0.0.1:55432` 的独立开发实例，建立 `hometown_demo` 库，然后运行后端。该便携实例使用本机 trust 认证，只用于本机课程演示。多人部署使用上面的密码认证容器或自行配置 PostgreSQL。

### 构建 APK

```powershell
./scripts/Build-Android.ps1
```

生成的 APK 在 `artifacts/`。也可以执行：

```powershell
./gradlew.bat :app:assembleDebug
```

Debug 包名为 `cn.hometown.ride.debug`，支持 Android 8.0（API 26）及以上。Release 包名为 `cn.hometown.ride`，未配置发布签名，不作为应用商店发布包。

## 地图配置

地图 SDK Key 与 Web 服务 Key 需要在[高德开放平台](https://console.amap.com/dev/key)中分别创建，两个 Key 不能混用：

- Android 平台 Key：服务平台选“Android平台”，可使用服务勾选“Android地图SDK”，绑定包名和调试/发布签名 SHA1。调试包包名 `cn.hometown.ride.debug`，真机独立验收包 `cn.hometown.ride.devicecheck`，正式包 `cn.hometown.ride`；一个 Key 只绑定一个包名。将 Key 写入不提交的 `local.properties`（`amap.android.key=你的安卓Key`），或设置环境变量 `AMAP_ANDROID_KEY`，再重新构建 APK。可运行 `./gradlew.bat :app:signingReport` 查看本机调试 SHA1（本项目当前为 `1B:F2:E0:14:36:44:62:CB:20:2D:7E:F7:07:7C:6A:62:B9:AA:DE:8D`）。
- 地点提示 Key：服务平台选“Web服务”，配置后端环境变量 `AMAP_WEB_KEY`；Docker 使用 `.env` 同名配置。该 Key 用于后端 `/places` 地点输入提示，不要写进 APK。
- 未配置时提供完整手工输入，不展示不可用地图入口。地图不请求后台位置权限；打开原生地图前显示高德地图服务信息并由用户选择。
- 高德原生地图 SDK 当前只包含 ARM 架构地图库；本项目自动化模拟器为 x86_64，在线底图只能在 ARM 设备/真机上验收，模拟器继续验证无 Key 的手工地点流程。

本机填写步骤（真实 Key 只写在被 Git 忽略的文件里，不要写入源码、文档或 `.example` 文件）：

1. 把 [local.properties.example](local.properties.example) 复制为项目根目录的 `local.properties`，或直接在已有 `local.properties` 中追加一行 `amap.android.key=YOUR_AMAP_ANDROID_KEY`，替换成高德“Android平台”Key；已有 `sdk.dir` 不要覆盖。
2. 复制 `.env.example` 为 `.env`，把 `AMAP_WEB_KEY=YOUR_AMAP_WEB_KEY` 替换成高德“Web服务”Key；`Start-Demo.ps1`/`Start-PostgresDemo.ps1` 会自动读取 `.env`（已存在的环境变量优先），修改后需重启后端。只做地图选点可先不配，在线地点搜索会提示未配置。
3. 重新构建 APK：`./scripts/Build-Android.ps1`。deviceCheck 验收包用 `./gradlew.bat :app:assembleDeviceCheck`，产物在 `app/build/outputs/apk/deviceCheck/app-deviceCheck.apk`。

`local.properties` 与 `.env` 已被 `.gitignore` 忽略；提交前不要用 `git add -f` 强制加入，也不要把 Key 写进 `.example`、测试或日志。

## 测试

```powershell
./scripts/Test-Backend.ps1
./scripts/Test-Backend.ps1 -DatabaseUrl 'postgresql+psycopg://hometown@127.0.0.1:55432/hometown_test'
./scripts/Test-Android.ps1 -Serial '你的专用模拟器序列号'
./scripts/Test-PhysicalDevice.ps1 -Serial 'ADB 显示的手机序列号' -KeepBackend
```

后端测试会重建表，务必使用独立的 `*_test` 或 `test_*` 数据库。安卓测试默认使用电脑 18002 端口、新建独立 PostgreSQL 数据库，清除指定专用模拟器上的 Debug 应用数据，再依次运行角色流程、窄屏/大字体/键盘/图标检查，以及编辑/备注/消息分类/找车主/推送需求的新功能流程。PostgreSQL 服务默认在 55432，工具默认在本项目 `.tools/postgresql/pgsql/bin`，其他安装位置可传 `-PostgresBin`，端口可传 `-DatabasePort`。不要指定日常使用的手机。

真机请使用独立的 `Test-PhysicalDevice.ps1`，不要使用上面的模拟器脚本。它安装 `cn.hometown.ride.devicecheck` 验收包、使用新建 PostgreSQL 数据库和 USB 转发，保留原 Debug 应用与手机显示设置。真机操作与实际结果见 [真机验收记录](docs/PHYSICAL_DEVICE.md)。

本次任务的独立模拟器通过专用 ADB 服务连接时可用：

```powershell
./scripts/Test-Android.ps1 -Serial 'emulator-5556' -AdbPort 5038
```

API 文档：服务运行后访问 [本机 OpenAPI](http://127.0.0.1:8000/docs)。

## 提交内容

仓库提交源码、测试、规则与文档、Gradle Wrapper、安卓 `gradle.lockfile` 和后端 `requirements.lock.txt`。不提交虚拟环境、数据库、密钥、签名文件、模拟器、下载的 PostgreSQL 工具、Gradle 缓存和 APK。APK 是本机构建产物，验收可直接安装，重新克隆后可按脚本再构建。
