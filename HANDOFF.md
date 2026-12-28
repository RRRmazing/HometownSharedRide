# Codex 任务交接记录

- 原 Codex 会话 ID：`01a2b0d7-63b8-7df3-8f9f-37416c89c8bb`
- 会话记录：
  - `C:\Users\xfx\.codex\sessions\2026\12\28\rollout-2026-12-28T01-18-03-01a2b0d7-63b8-7df3-8f9f-37416c89c8bb_01a2b882-661d-7ea3-9d35-21eeb5a5f914.jsonl`（今天 01:18 的接续记录，34 MB，以 `session_id=01a2b0d7-...` 标识）
  - 原始记录：`C:\Users\xfx\.codex\sessions\2026\12\26\rollout-2026-12-26T13-33-55-01a2b0d7-63b8-7df3-8f9f-37416c89c8bb.jsonl`
- 原会话中断：2026-12-28 02:28:59（Asia/Shanghai），原因 `usage_limit_exceeded`
- DSH 接手续作：2026-12-28 02:50 起，03:16 左右完成第一段；03:24 用户追加“首页顶栏对齐行程页 + 安装包推到真机下载”，03:3x 完成，见第 7 节；04:25 用户要求地图切换高德并本地自行填写 Key，见第 8 节

## 1. 接手时的项目状态

- 分支 `main`，接手时 HEAD `11e343e`，工作区有大量未提交的 UI 重设计变更（22 个文件已修改，另有新增的 `NewApp.kt`、`JourneyPages.kt`、`PageComponents.kt`、新版图标资源、模拟器 UI 测试、设计文档与效果图）。
- 用户最新有效需求：按“时笺”浅色蓝青风格重建原生 Android UI，去掉橙色及模板化长条卡片，改用独立页面与新应用图标；重要按钮可用较深颜色、其余保持浅色；保留全部业务规则与既有功能。
- 用户约束：如果在真机上测试，不得伤害真机上的其他应用和设置。第一段接续验收完全使用专用测试模拟器 `emulator-5556`；后续按用户明确要求仅向真机 Download 目录推送了安装包（未自动安装、未清数据、未改设置），见第 7 节。
- Codex 已完成的内容（接手时核对）：原生页面与配色实现、新版 adaptive / monochrome 图标、角色/布局测试脚本、1.1.0 Debug 与 devicecheck 安装包、独立 PostgreSQL 35 项回归（`docs/test-results/postgresql-ui-1.1.0.xml`）、构建与 Lint、最新一轮 `RedesignJourneyTest` 通过。
- 接手时未完成：`RedesignLayoutTest.narrowScreenLargeTextKeyboardAndIcon` 未通过（最新产物 `artifacts/redesign/20261228_022719/summary.json` 中 `passed=false, layoutPassed=false`），`docs/UI_IMPLEMENTATION.md` 仍写着最终模拟器验收进行中，APK 哈希与源码构建产物不一致，改动尚未提交。

## 2. 本次实际完成的工作

1. 只读恢复 Codex 会话上下文，核对 Git、测试产物与文档；创建本交接文件。
2. 查明并修复 `RedesignLayoutTest` 的两个问题（均为测试脚本问题，产品界面没有发现需要修改的缺陷）：
   - 原失败点在 `RedesignLayoutTest.kt:48`：从“顺路行程”按系统返回键回首页后，首页保留离开时的滚动位置（正常体验），标题已在视口上方，测试却要求不滚动即可找到。改为 `find("这次，去哪里？", scroll = true)`，允许向上滚动找回标题。
   - 第二个失败点在 `click("下一步")`：无头模拟器默认关闭“硬件键盘存在时显示软键盘”（`show_ime_with_hard_keyboard=0`），点输入框后软键盘不弹出，随后 `back()` 直接退出发布页。测试改为在专用模拟器上临时设置 `show_ime_with_hard_keyboard=1`，点击字段后通过 `dumpsys input_method` 断言 `mInputShown=true`，在 `finally` 中恢复原值；同时把第二步标题查找改为可滚动。
3. 用最终源码重建 APK，实际复跑：
   - 先单独跑布局测试验证修复（`artifacts/redesign/layout_20261228_030201`，通过），并人工查看键盘弹出、发布步骤、月历、自适应图标截图；
   - 再运行完整隔离脚本，角色流程与布局测试在同一份 Debug APK 上全部通过（`artifacts/redesign/20261228_030314`）；
   - 运行标准构建、Lint、单元测试；
   - 重新构建 Debug 与 devicecheck 两个交付 APK，更新 `artifacts/` 中的副本与文档哈希。
4. 更新验收文档与实现记录，使结果、哈希和验证边界与真实产物一致。
5. 提交源码、测试与文档（保留已忽略的构建产物、测试数据库与本机临时文件，不提交 APK）。

## 3. 修改的文件及原因

### 本次接续修改/新增

- `app/src/androidTest/java/cn/hometown/ride/RedesignLayoutTest.kt`（原 Codex 新建文件，本次修改）：
  - 增加 `imeShown()` 辅助函数；
  - 保存/设置/恢复 `secure show_ime_with_hard_keyboard`，在焦点落到“出发区域（公开展示）”后等待并断言软键盘确实弹出，再截图验证发布页未被软键盘破坏；
  - 返回首页后的标题查找允许滚动；
  - “往返与可见范围”标题查找允许滚动。
- `docs/UI_IMPLEMENTATION.md`：把“验收仍在运行”替换为最终真实结果（角色流程与布局测试耗时、APK 哈希、测试数据库与产物目录、真机与地图边界），Lint 改为实际 `0 errors / 19 warnings`，两个交付包 SHA-256 更新为新构建值。
- `docs/ACCEPTANCE.md`：补充 2026-12-28 的 1.1.0 模拟器角色/布局验收结果与“1.1.0 真机手工验收仍未执行”的边界；把“未配置时有明确提示”改为与当前实现一致的“不展示不可用地图入口”。
- `docs/UI_REPLAN.md`：更新两处过期规划表述——图标已实现 adaptive/单色资源并有模拟器检查；变更记录客户端入口（约定详情 → 约定历史）已存在。
- `HANDOFF.md`：本交接记录。
- `artifacts/HometownSharedRide-1.1.0-debug.apk`、`artifacts/HometownSharedRide-1.1.0-devicecheck.apk`：由最终源码重新生成（`artifacts/` 被 `.gitignore` 忽略，不进入提交）。

### 原 Codex 已修改/新增、本次一并提交的内容（未改写其实现）

- 已修改：`AGENTS.md`、`README.md`、`app/build.gradle.kts`、`app/gradle.lockfile`、`app/src/main/AndroidManifest.xml`、`data/Models.kt`、`data/RideRepository.kt`、`ui/Components.kt`、`ui/ExploreScreen.kt`、`ui/HometownApp.kt`、`ui/MapPicker.kt`、`ui/MeScreen.kt`、`ui/PlansScreen.kt`、`ui/PublishScreen.kt`、`ui/RideTheme.kt`、`ui/RideViewModel.kt`、`RideJourneyTest.kt`、`docs/ACCEPTANCE.md`、`docs/UI_STYLE.md`、`docs/VERIFICATION.md`、`scripts/Build-Android.ps1`、`scripts/Test-Android.ps1`。
- 新增：`ui/NewApp.kt`、`ui/JourneyPages.kt`、`ui/PageComponents.kt`、`androidTest/.../NativeUiHarness.kt`、`RedesignJourneyTest.kt`、`PhysicalJourneyTest.kt`、`src/test/.../PrivateFieldsTest.kt`、`res/drawable-nodpi/app_icon_art.png`、`res/drawable/ic_launcher_mono.xml`、`res/mipmap-anydpi-v26/ic_launcher.xml`、`docs/MANUAL_ACCEPTANCE.md`、`docs/PHYSICAL_DEVICE.md`、`docs/UI_IMPLEMENTATION.md`、`docs/UI_REPLAN.md`、`docs/design/bluegreen-v2/*`、`docs/screenshots/physical-device-2026-12-26/*`、`docs/test-results/*`、`scripts/Connect-PhysicalDevice.ps1`、`scripts/Test-PhysicalDevice.ps1`。

## 4. 执行的测试及真实结果

> 本节记录 03:03–03:16 第一段验收；03:24 之后的最新构建与结果见第 7 节，哈希以第 7 节为准。

### 接续过程中的失败与修复记录

- `scripts/Test-Android.ps1 -Serial emulator-5556 -AdbPort 5038` 第一次复跑（结果 `artifacts/redesign/20261228_025432`）：`RedesignJourneyTest` 通过 (`OK (1 test)`，134.711 秒)；`RedesignLayoutTest` 在 `click("下一步")` 失败，原因是软键盘未弹出，`back()` 退出了发布页。已按上面第 2 节修复测试并重跑。
- 仅布局测试复跑（`artifacts/redesign/layout_20261228_030201`）：通过，`OK (1 test)`；人工确认 `20-narrow-keyboard.png` 中软键盘真实可见、发布页字段未被破坏，`21-narrow-publish.png`、`22-narrow-calendar.png`、`23-adaptive-icon.png` 正常。

### 最终完整验收（2026-12-28 03:03–03:06，专用模拟器 `emulator-5556`，独立测试数据库）

- 结果目录：`artifacts/redesign/20261228_030314/`；`summary.json`：`passed=true, layoutPassed=true, serial=emulator-5556, database=test_android_20261228_030314, apkSha256=B6654129F50811B45F739BAABEB443E7B713C2C448795F0316FAD6904D36A09C`。
- `RedesignJourneyTest`：`OK (1 test)`，124.619 秒；覆盖登录/导航、申请与确认、电话补记与去重、接替交接、往返日历逐次取消、发布、车主准入。
- `RedesignLayoutTest`：`OK (1 test)`，37.727 秒；覆盖 360dp 宽、1.5 倍字体、首页/结果/详情、系统返回、真实软键盘与发布步骤、月历、自适应与单色图标。
- 测试结束后核对模拟器已恢复原设置：`wm size` 为物理 1080x2400、`wm density` 为物理 420、`font_scale=1.0`、`show_ime_with_hard_keyboard=0`。

### 构建与静态检查

- `scripts/Build-Android.ps1`（`:app:assembleDebug :app:lintDebug :app:testDebugUnitTest`）：`BUILD SUCCESSFUL in 59s`；Lint `0 errors, 19 warnings`；单元测试 3 项，失败 0、错误 0、跳过 0（`PrivateFieldsTest`）。
- `:app:assembleDeviceCheck`：`BUILD SUCCESSFUL in 20s`。
- 最终交付 APK：
  - Debug：`artifacts/HometownSharedRide-1.1.0-debug.apk`，SHA-256 `B6654129F50811B45F739BAABEB443E7B713C2C448795F0316FAD6904D36A09C`（即模拟器两份 UI 测试实际使用的那份构建）。
  - devicecheck：`artifacts/HometownSharedRide-1.1.0-devicecheck.apk`，SHA-256 `543D3F1DDA209D400D6FBF83350B33C2D9B738141F13EBD11F529ACC671C864F`。

### 后端

- 本次接续未改动任何后端源码、模型或迁移。Codex 在 2026-12-28 01:56 用独立 PostgreSQL 数据库跑过 35 项业务/并发测试，记录为 `docs/test-results/postgresql-ui-1.1.0.xml`（35 个 testcase，0 failure，0 error）；本次未重复运行。

### 真机保护

- 第一段验收（截至 03:16）没有向真机发送任何命令。ADB 默认服务（5037）上能看到用户真机 `3de622fb`，测试使用的是另一个 ADB 服务端口 `5038` 上的 `emulator-5556`（脚本同时用 `ro.kernel.qemu=1` 做了模拟器校验）。
- 未运行 `Test-PhysicalDevice.ps1`，未在真机安装/卸载/清数据/改设置。03:34 仅按用户要求把安装包复制到真机 Download，见第 7 节。

## 5. 尚未完成的任务或存在的问题

- 1.1.0 新界面在用户真机上的手工验收尚未执行；最新 deviceCheck 安装包已复制到真机 `Download/`，等待用户手动确认安装。安装后可再按用户要求与 `MANUAL_ACCEPTANCE.md` 验收；旧的 2026-12-26 真机记录仅对应当天安装的旧版本，不能当作新版已通过真机验收。
- 腾讯地图 Key 未配置，在线底图、地点搜索与真实账号授权仍未验证；无 Key 时的手工地点输入已覆盖。
- 本机还留有本次测试创建的 PostgreSQL 测试数据库（`test_android_20261228_025432`、`test_layout_20261228_030201`、`test_android_20261228_030314`）及被忽略的 `.runtime/`、`artifacts/` 产物，均未删除；正式共享库 `hometown_demo` 与用户手机数据未被触碰。
- `.codex-attachments/` 是用户此前提供的两张图片附件，未纳入本次提交，也未删除。
- 没有已知失败的自动化测试。原 Codex 的额度中断不代表代码未完成，本次已把最终验证与交付文档补齐。

## 6. 后续建议

- 若重新由 Codex 接手：先读本文件，`git status` 除 `.codex-attachments/` 外应为干净；不需要再改 UI 实现。若要复跑验收，直接运行 `./scripts/Test-Android.ps1 -Serial emulator-5556 -AdbPort 5038`（注意专用 ADB 服务端口是 5038，不要使用默认 5037，也不要把 `3de622fb` 填进 `-Serial`）。
- 若要在真机上验收新版：需用户明确授权，使用独立验收包 `HometownSharedRide-1.1.0-devicecheck.apk` 与 `scripts/Test-PhysicalDevice.ps1`/`MANUAL_ACCEPTANCE.md`，避免影响手机上原有应用和数据。
- 交付 APK 位于 `artifacts/`（未入库，按 `.gitignore` 不提交）；SHA-256 已写入 `docs/UI_IMPLEMENTATION.md`。
- 后续若要继续 UI 调整，保持“时笺”浅蓝青方向与独立页面结构，按 `docs/UI_STYLE.md` 和 `docs/UI_REPLAN.md` 执行，并保留 360dp / 1.5 倍字体 / 软键盘回归测试。

## 7. 03:24 后续补充任务（首页顶栏对齐 + 真机下载）

### 用户新要求

1. 底部导航首页的顶行到屏幕上沿的距离，以“行程”页为准。
2. 将新的安装包推送到用户真机下载目录，由用户手动点击同意安装。

### 实际修改

- `app/src/main/java/cn/hometown/ride/ui/NewApp.kt` 的 `SearchHome`：把首页自定义顶行（“家乡顺风车 / 河源老乡圈 / 刷新”）改为与“行程”页相同的 `PageBar("家乡顺风车", action = { 河源老乡圈 + 刷新 })`，并把其余表单放入下方滚动列。这样首页顶行在内容区顶部开始、行高 56dp、标题与图标纵向居中，与“行程”页的 `PageBar("我的出行")` 完全一致；底部导航里的车主首页与管理员首页原本就使用 `PageBar`，无需修改。
- `app/src/androidTest/java/cn/hometown/ride/RedesignLayoutTest.kt`：在 360dp 宽、1.5 倍字体下新增断言——首页“家乡顺风车”标题与“行程”页“我的出行”标题的顶部位置相差不超过 2px；通过导航到“行程”再返回“找车”验证。
- `docs/UI_IMPLEMENTATION.md`、`docs/ACCEPTANCE.md`：更新为本次最终构建的耗时、APK 哈希与“首页顶栏与行程页对齐”的验收说明。
- `HANDOFF.md`：补充本节。

### 最新验证与交付（2026-12-28 03:29–03:34）

- 完整隔离验收：`./scripts/Test-Android.ps1 -Serial emulator-5556 -AdbPort 5038` 通过。结果目录 `artifacts/redesign/20261228_032933/`，`summary.json`：`passed=true, layoutPassed=true, database=test_android_20261228_032933, apkSha256=DE4085FA86F165D57963D690B04A171328D1F750A27C21717A5018B633116C7F`。
  - `RedesignJourneyTest`：`OK (1 test)`，127.911 秒。
  - `RedesignLayoutTest`：`OK (1 test)`，38.209 秒，包含首页顶栏与行程页顶栏对齐断言；人工查看 `02-search-home.png`、`17-narrow-large-home.png` 确认外观。
- `scripts/Build-Android.ps1`：`BUILD SUCCESSFUL in 53s`；Lint `0 errors, 19 warnings`；单元测试 3 项全部通过。
- `:app:assembleDeviceCheck`：`BUILD SUCCESSFUL in 26s`。
- 最新交付 APK：
  - Debug：`artifacts/HometownSharedRide-1.1.0-debug.apk`，SHA-256 `DE4085FA86F165D57963D690B04A171328D1F750A27C21717A5018B633116C7F`（即最终两套 UI 测试使用的构建）。
  - devicecheck：`artifacts/HometownSharedRide-1.1.0-devicecheck.apk`，SHA-256 `92845A2BA9F63FCC7ADAB1B2F01F51F6CA9195FBA3088BDBD724B96E7D955EA5`。
- 真机（`3de622fb`，Android 16 / 小米 23113RKC6C）：
  - 只读核对到已安装 `cn.hometown.ride.devicecheck`（`1.1.0-devicecheck`）与测试包；手机上原先没有 `cn.hometown.ride.debug` 用户安装，因此选择推送同包名的 deviceCheck 包以覆盖更新并保留现有数据，而不是另装一个 Debug 应用。
  - 2026-12-28 03:34 用 `adb -P 5037 -s 3de622fb push` 把 `artifacts/HometownSharedRide-1.1.0-devicecheck.apk` 复制为真机 `/sdcard/Download/HometownSharedRide-1.1.0-devicecheck.apk`；未执行 `adb install`、未打开安装器、未改任何系统设置、未清应用数据。
  - 真机端只读校验：文件大小 43,072,236 字节，`sha256sum` 为 `92845a2ba9f63fcc7adab1b2f01f51f6ca9195fba3088bdbd724b96e7d955ea5`，与本地一致。等待用户在手机“文件/下载”中点击该文件并同意安装。
- 模拟器显示/字体/软键盘设置仍在测试后恢复；两次新增测试数据库 `test_android_20261228_032933`、`test_layout_20261228_032820` 留在本机 PostgreSQL，不涉及正式库。

## 8. 04:25 高德地图切换与本地密钥配置

### 用户要求

- 把地图从腾讯切换为支持高德原生 SDK。
- 真实 Key 由用户自己本地填写到配置文件/环境变量，仓库只保留占位符，提交 Git 时绝不能包含真实 Key。
- 用户手机当前安装/验收的包名是 `cn.hometown.ride.devicecheck`，调试签名 SHA1 为 `1B:F2:E0:14:36:44:62:CB:20:2D:7E:F7:07:7C:6A:62:B9:AA:DE:8D`。

### 实际修改

- `app/build.gradle.kts`：删除 `com.tencent.map:tencent-map-vector-sdk:5.9.0`；新增 `com.amap.api:3dmap-location-search:11.3.100_loc11.3.101_sea9.8.1`（官方 Maven Central 最新构件，含 `libAMapSDK_MAP_v11_3_100.so`）。Android Key 读取优先级：环境变量 `AMAP_ANDROID_KEY` → `local.properties` 的 `amap.android.key`；生成 `BuildConfig.AMAP_ANDROID_KEY` 和 manifest 占位。
- `app/src/main/AndroidManifest.xml`：替换为高德要求的 `<meta-data android:name="com.amap.api.v2.apikey" android:value="${AMAP_ANDROID_KEY}" />`；合并清单未新增定位/存储权限，仍只有 `INTERNET` 和 AndroidX 自动生成的动态接收器权限。
- `ui/MapPicker.kt`：改用高德 `MapView`、`AMap`、`MapsInitializer`、`CameraUpdateFactory`、`LatLng`、`MarkerOptions`。仅在用户点击“同意并打开地图”后才构造 MapView，并按高德 8.1+ 合规要求先调用 `updatePrivacyShow(context, true, true)` 与 `updatePrivacyAgree(context, true)`；点击地图添加标记并返回坐标；生命周期中调用 `onCreate/onResume/onPause/onDestroy`。隐私提示文字和链接改为高德开放平台隐私权政策 `https://lbs.amap.com/pages/privacy/`。未配置 Key 时仍显示“可返回手动填写地址”，不创建地图。
- `ui/PublishScreen.kt`：发布页地点搜索/地图按钮改由 `BuildConfig.AMAP_ANDROID_KEY` 控制。
- `backend/app/maps.py`：`/places` 改读环境变量 `AMAP_WEB_KEY`（不再读取 `TENCENT_MAP_KEY`），调用 `https://restapi.amap.com/v3/assistant/inputtips`；把高德 `tips[].name/district/address/location("lng,lat")` 映射为 `{title,address,latitude,longitude}`，跳过无有效坐标条目；缺 Key 返回 503“尚未配置高德地图服务 Key，可先手动填写地点”，高德状态非 `1` 返回 502。
- `backend/tests/test_more.py`：缺 Key 测试改为清理 `AMAP_WEB_KEY`；新增 mock 高德 inputtips 响应测试，断言请求参数、坐标转换、地址拼接、无效条目过滤。切换后 SQLite 全量回归 **36 passed**（43.19 秒）。
- `.env.example`：`AMAP_WEB_KEY=YOUR_AMAP_WEB_KEY` 占位符；`docker-compose.yml` 改为 `AMAP_WEB_KEY`。新增 `local.properties.example`：仅含 `sdk.dir` 与 `amap.android.key=YOUR_AMAP_ANDROID_KEY` 占位符。
- `app/gradle.lockfile`：已通过 Gradle `--write-locks` 刷新并手工清理无法再解析的旧腾讯锁条目；当前仅含高德映射条目。
- `scripts/Start-Demo.ps1`：本地启动时读取项目根目录被忽略的 `.env`（已有环境变量优先），因此 `.env` 中的 `AMAP_WEB_KEY` 对本地 PowerShell 启动和 Docker 都有效；修改后需重启后端。
- `README.md`、`docs/DESIGN.md`、`docs/UI_IMPLEMENTATION.md`、`docs/ACCEPTANCE.md`、`docs/MANUAL_ACCEPTANCE.md`、`docs/VERIFICATION.md`、`docs/PHYSICAL_DEVICE.md`：更新地图供应商、Key 获取与本地填写说明、无 Key 边界、包名/SHA1 说明和验收记录。

### 密钥隔离（已核对）

- `local.properties` 与 `.env` 均已被 `.gitignore` 忽略（`git check-ignore -v` 分别指向 `.gitignore:7` 和 `.gitignore:6`），`git ls-files` 中没有任何 `.env`、`local.properties`、`*.jks`、`*.keystore`。
- 仓库只保留 `.env.example`、`local.properties.example` 的占位符；源码和文档里只有变量名及占位符，没有真实 Key。
- 第 8 节记录时（06:00 前）工作区不存在 `.env` 或 `local.properties`；06:00 后用户提供了高德 Android 平台 Key，已只写入被忽略的本地 `local.properties`（`.env` 仍未创建，Web 服务 Key 仍缺），详见第 10 节。不要把真实 Key 写入 `.example`、README、测试、日志或提交历史，也不要用 `git add -f` 强制添加被忽略文件。

### 用户本地填写方式

1. **Android 平台 Key（地图选点必须）**：在项目根目录把 `local.properties.example` 复制为 `local.properties`（已有则只追加一行），填入 `amap.android.key=你的高德Android平台Key`，或设置环境变量 `AMAP_ANDROID_KEY`。手机测试包名填 `cn.hometown.ride.devicecheck`，调试包填 `cn.hometown.ride.debug`，一个 Key 只绑定一个包名；调试 SHA1 使用上面的 `1B:F2:E0:...`。表单中的发布版 SHA1 在只看测试时先填同一个调试 SHA1。
2. **Web 服务 Key（在线地点搜索必须）**：复制 `.env.example` 为 `.env`，填入 `AMAP_WEB_KEY=你的高德Web服务Key`，或用同名环境变量启动后端；此 Key 不放进 APK。只填 Android Key 时地图选点可用，但“搜索上车/下车地点”会提示未配置。
3. 重新构建：`./scripts/Build-Android.ps1`（常规 Debug）；`./gradlew.bat :app:assembleDeviceCheck`（真机验收包，输出 `app/build/outputs/apk/deviceCheck/app-deviceCheck.apk`）。

### 本次验证（2026-12-28 04:36–04:40）

- 后端 SQLite 全量回归：36 passed，43.19 秒（新增高德 maps 用例）。
- Android：`:app:assembleDebug`、`:app:assembleDebugAndroidTest`、`:app:assembleDeviceCheck`、`:app:lintDebug`、`:app:testDebugUnitTest` 通过；Lint 0 errors / 18 warnings；3 项单元测试通过。
- 专用模拟器 `emulator-5556` 无 Key 完整 UI 验收通过：结果目录 `artifacts/redesign/20261228_043639/`，`summary.json` 为 `passed=true, layoutPassed=true, database=test_android_20261228_043639, apkSha256=5C795AD2027CB0EAF98B522E997573B91C502226D6EDC63ABDD2F21FF7C2D475`；`RedesignJourneyTest` `OK (1 test)` 137.053 秒，`RedesignLayoutTest` `OK (1 test)` 42.536 秒；无 Key 时发布页隐藏地图/地点搜索入口，手工地点流程通过。
- 最新本地 APK（未配置 Key 的构建，已在 `artifacts/`）：
  - Debug：`HometownSharedRide-1.1.0-debug.apk`，SHA-256 `5C795AD2027CB0EAF98B522E997573B91C502226D6EDC63ABDD2F21FF7C2D475`，约 101.6 MB（高德 native 库使体积增加约 58 MB）。
  - devicecheck：`HometownSharedRide-1.1.0-devicecheck.apk`，SHA-256 `6B82079E7A7BFC1A70DAB178335270C142ECFDC6536CA44374E2FCCC0C254D5A`，约 100.8 MB。
- **尚未验证**：没有真实 Key，因此高德在线底图、地点输入提示和真实账号授权未在设备上验收；高德 SDK 只有 ARM native 地图库，x86_64 模拟器无法运行在线地图，需要用户在真机上填写 Key 后重建安装包验收。真机 `Download/` 中仍是 03:34 推送的旧的非高德包（SHA-256 `92845A...`），本次没有把无 Key 新包推给用户；等用户填好 Key、重建后再推送新的 deviceCheck 包。

## 9. 05:15 后补齐三项需求与行程备注

用户追问“为什么卡住了”后，确认不是技术阻塞，而是上一轮把方案停在等确认；随后直接按方案实现了三项需求和车主发布行程备注框。

### 实现内容

- **行程/需求编辑**
  - 后端 `PUT /trips/{id}`、`PUT /demands/{id}`：仅本人、仅在规则内可编辑。
  - 行程：已取消/已过去/有完成记录不可编辑；有待确认或已确认约定时禁止改日期、时间、起终点；容量可在 1—7 且不低于已占座位数时调整；备注可改。
  - 需求：仅 `open` 且该次需求没有待确认/已确认约定时可改日期、时间、路线、人数、接送地点、可见范围、指定车主；只改单次 Occurrence，不改同组其他日期；`matched/completed/cancelled` 不可改。
  - 约定新增 `date/time_window/origin/destination` 快照（迁移 `f1a2b3c4d5e6`），之后编辑行程不会改写历史约定展示；新约定和手机补记创建时写入快照，接替成功时更新为目标行程快照。
  - 并发：编辑对 Trip/Occurrence 加行锁并重查活动约定；确认、申请、承接邀请、补记也加行程锁/刷新，保持原来的锁顺序；后端新增编辑/快照测试，PostgreSQL 并发回归通过。
  - Android：名单页“编辑行程”、需求详情“编辑”；复用 `PublishScreen` 编辑模式并预填；只修改单条需求，不暴露周数/往返结构修改。
- **发布行程备注与批量预排**
  - 车主发布行程改为单页表单，新增“备注（选填）”多行框，灰色占位提示为“备注：行李情况、沿途可停靠区域、是否可带宠物等（选填）”；仍保存 `Trip.note`，不新增字段。
  - 车主发布页增加“每周同一天重复，共几周（1—8）”，大于 1 时调用 `POST /trips/batch` 一次创建多趟独立行程（事务内全成或全败）；编辑行程时隐藏重复字段。
- **车主列表、活跃度、红心、筛选与推送**
  - 新表 `driver_favorites`（`passenger_id/driver_id` 唯一）；`PUT/DELETE /me/favorite-drivers/{id}`，仅乘客可点红心，不能收藏非已通过/停用车手；红心只影响本人排序，不公开、不通知车主、不改变审核结果。
  - `GET /drivers/discover?q=&date=&favorites_first=`：只返回已通过且未停用的车主；`q` 匹配车主姓名/车辆；`date` 只保留该日有未取消行程（open/paused）的车主；支持红心车主分组置顶。
  - 活跃度公式实现在后端 `driver_activity`：`100 × (0.4×min(近30天 confirmed/completed 约定数,10)/10 + 0.3×min(近90天 completed 约定数,10)/10 + 0.3×min(未来30天 open 行程数,5)/5)`；同分按下一次行程日期、车主 ID 排序；接口返回分项计数便于解释。
  - `GET /drivers/{id}/schedule`：返回车主公开信息、活跃度、红心和未来 open/paused 行程，按 `date, id` 升序；Android 新增“找车首页 → 按车主找车”入口、车主列表页、车主行程页。
  - `POST /trips/{id}/push-requests`（body `occurrence_id`）：乘客把自己的 open 同日需求推送给目标车主，创建 `source=passenger_push` 的 pending 约定，不占座；车主在约定详情用“纳入行程/不纳入”确认或拒绝；确认复用原子占座、需求 matched、其他待确认撤回、通知与历史逻辑。显式推送视为乘客对该车主的一次性授权，即使原需求为“指定车主”也可推送；精确地点/电话仍只在确认后开放。重复推送同一行程/需求返回已有约定。
  - 车主列表页红心按钮、搜索框（姓名/车辆）、日期筛选、“红心车主优先”筛选芯片；车主行程页展示活跃度分项和可推送的需求入口。
- **消息分类与按分类全部已读**
  - `Notice.category`（迁移同 `f1a2b3c4d5e6`）：`request` 约车请求、`change` 行程变动、`account` 账号、`other` 其他/旧数据；全部 `notify()` 调用点已写入分类。
  - `GET /notices?category=...` 支持按分类；`POST /notices/read` body 选项 `category`，不传/`{}` 标记全部，传分类则只标记当前用户该分类；`/notices` 返回 `category`。
  - Android 消息页顶部右侧“刷新”和“全部已读”，下方横向可滚动标签 `全部/约车请求/行程变动/账号/其他`；当前标签标签显示未读数；全部已读只作用于当前标签（“全部”下才是全量），旧通知默认归“其他”。

### 本次验证（2026-12-28 05:15–05:40）

- 后端：SQLite 全量 **43 passed**；独立 PostgreSQL 测试库 `test_features_20261228` 全量 **43 passed**（51.68 秒）；最新迁移 `f1a2b3c4d5e6` 在专用 PostgreSQL 库升级成功，`alembic check` 输出 `No new upgrade operations detected.`。
- Android：`:app:assembleDebug`、`:app:assembleDeviceCheck`、`:app:assembleDebugAndroidTest`、`:app:lintDebug`、`:app:testDebugUnitTest` 通过；`Build-Android.ps1` 49 秒，Lint **0 errors / 18 warnings**，单元测试 3 项通过。
- 模拟器（`emulator-5556`，ADB 5038，独立数据库 `test_android_20261228_053522`，无高德 Key 的 Debug APK）：`scripts/Test-Android.ps1` 三轮测试全部通过；结果目录 `artifacts/redesign/20261228_053522/`：
  - `RedesignJourneyTest` `OK (1 test)`，130.346 秒；
  - `RedesignLayoutTest` `OK (1 test)`，39.555 秒；
  - 新增 `FeatureJourneyTest` `OK (1 test)`，45.619 秒（注册新乘客、发布并编辑需求、编辑车主行程与备注、消息分类及当前分类全部已读、找车主、按日期/活跃度列表、红心提示、推送需求、车主“纳入行程”、核对座位和需求 matched）。
  - `summary.json`：`passed=true, layoutPassed=true, featurePassed=true, apkSha256=10FC17FF0D2D5172900376E6A1B0BDC28DE5D0ECA1CE97CB76355286CAA0E639`；新截图 `30-driver-list.png`、`31-driver-schedule.png`、`32-notice-category.png` 已人工查看。
- 最新产物（未配置高德 Key）：
  - Debug `artifacts/HometownSharedRide-1.1.0-debug.apk`，SHA-256 `10FC17FF0D2D5172900376E6A1B0BDC28DE5D0ECA1CE97CB76355286CAA0E639`，约 101.6 MB。
  - deviceCheck `artifacts/HometownSharedRide-1.1.0-devicecheck.apk`，SHA-256 `E9B849F51E4C3C20EE588CD79B6E8E174392885FC027A0B498A201495BAFF999`，约 100.8 MB。

### 边界与注意事项

- 车主行程列表没有增加结构化 `start_time`，因此同日行程按日期 + ID 排序（不做自由文本时间解析）；搜索只按车主姓名/车辆，不按线路关键词。这是本次按简化方案实现，后续可再加。
- 没有任何活动约定的限制是**待确认/已确认**；已取消/已拒绝/已撤回的历史约定因有快照不受后续编辑影响。已存在完成约定的行程不可编辑。
- “全部已读”在“全部”标签下发送空对象标记全部；在具体标签下只标记该分类；标签未读数由客户端已加载的最近 200 条通知计算。
- 高德 Key 仍需用户本地填写；`local.properties`/`.env` 已被忽略，无真实 Key 入库。2026-12-28 05:4x 已把最新的 deviceCheck 包（含本次全部新功能，SHA-256 `E9B849F5...`，无高德 Key 的构建）覆盖到真机 `/sdcard/Download/HometownSharedRide-1.1.0-devicecheck.apk`，等待用户手动安装；在线地图仍需用户配置 Key 后重建并验证。
- 2026-12-28 05:4x 已将本机演示库 `hometown_demo` 从 `7e34c110e04a` 迁移到 `f1a2b3c4d5e6`，并重启 18001 后端（新 PID，`/health` 返回 ok、未登录访问 `/drivers/discover` 返回 401，确认新代码已加载）；未清空演示数据。若之后新增 `.env` 的 `AMAP_WEB_KEY`，需再次重启后端使其生效。

## 10. 06:00 高德 Android Key 接入与带 Key 构建

- 用户提供了高德 Android 平台 Key。该值只写入项目根目录被 `.gitignore:7` 忽略的 `local.properties`（`amap.android.key=...`），同时补了本机 `sdk.dir`；**真实 Key 未写入任何被跟踪文件、文档、测试或提交历史**。`git check-ignore` 已确认忽略，提交前检查了 `git ls-files` 无 `local.properties`/`.env`。
- 用该 Key 实测高德 Web 输入提示接口返回 `status=0, info=USERKEY_PLAT_NOMATCH`，说明它是 Android 平台 Key，不能作为后端 `AMAP_WEB_KEY` 使用；未把该 Key 写入 `.env`。在线地点搜索仍需用户在高德控制台另建“Web服务”平台 Key，并填入本地 `.env`。
- 使用本地 Android Key 重新构建并复跑完整隔离验收：`scripts/Test-Android.ps1` 三轮测试全部通过（结果目录 `artifacts/redesign/20261228_055710/`，`summary.json` 为 `passed=true, layoutPassed=true, featurePassed=true, database=test_android_20261228_055710, apkSha256=16FCB8ACAB8B749EFB4A1758C897C139F543E2999B663888346C2DCDF72D8A39`）：
  - `RedesignJourneyTest` `OK (1 test)`，127.404 秒；
  - `RedesignLayoutTest` `OK (1 test)`，39.216 秒；
  - `FeatureJourneyTest` `OK (1 test)`，44.851 秒。
  带 Key 的构建中发布页地点搜索/地图入口已显示；模拟器为 x86_64，不执行地图 native 库，未验证真实底图渲染。
- 最终 APK：
  - Debug：`artifacts/HometownSharedRide-1.1.0-debug.apk`，SHA-256 `16FCB8ACAB8B749EFB4A1758C897C139F543E2999B663888346C2DCDF72D8A39`。
  - deviceCheck：`artifacts/HometownSharedRide-1.1.0-devicecheck.apk`，SHA-256 `D34CD8EDA91B4C136C87A60F8A7B57E63E32CAA5230435E5FB265CCA00F9048C`。
- 已把带 Key 的 deviceCheck 包推送到真机 `/sdcard/Download/HometownSharedRide-1.1.0-devicecheck.apk`，真机端 `sha256sum` 为 `d34cd8eda91b4c136c87a60f8a7b57e63e32caa5230435e5fb265cca00f9048c`，与本地一致；未自动安装。最近一次只读检查显示真机已安装版本仍是 03:39 的旧包，用户需手动点击新文件并同意安装。
- 下一步真机验收：安装后以乘客 `13800000001` 登录 → 发布乘车需求 → 下一步，应出现“搜索上车地点/地图选择上车位置”等入口；地图选点要求高德 Key 的 PackageName 为 `cn.hometown.ride.devicecheck` 且 SHA1 为项目调试签名 SHA1。若地图白屏/无底图，先核对控制台包名与 SHA1；地点搜索需另配 Web 服务 Key 并重启 18001 后端。

## 11. Codex 接续：Web 服务 Key 启用

- 用户补充了高德 Web 服务 Key 和 Web 端 Key；只保存于被 Git 忽略的 `.env`，分别为 `AMAP_WEB_KEY` 与备用 `AMAP_JS_KEY`，未将真实值写入文档或源码。Android Key 继续由 `local.properties` 提供。
- Web 服务输入提示接口实际联网返回 `status=1 / info=OK / infocode=10000`，10 条候选。重启前核对后端监听进程及本项目虚拟环境启动器；仅重启本机 18001 后端，数据库继续使用 `hometown_demo`，未迁移、未重建、未清空数据。
- 新后端启动器 PID 53344；`/health` HTTP 200。通过演示账号认证后调用实际 `/places`，HTTP 200，10 条候选，latitude/longitude 均有效。未输出认证令牌或真实 Key。
- Web 端 JS Key 仅保留备用；当前原生 Android 已有点击地图添加标记并返回坐标的实现，不引入网页/WebView。服务端搜索验证不等于真机地图界面已通过验收。
- 接手只读核验：手机已安装 APK 的 SHA-256 与最新 deviceCheck 交付包 `D34CD8EDA91B4C136C87A60F8A7B57E63E32CAA5230435E5FB265CCA00F9048C` 一致，已不是第 10 节所说的旧安装。此次未向手机安装、清数据或修改设置。

## 12. 原生选点：搜索直接选用与按需微调

- 用户要求村镇位置能精确手选，并补充不应强制手动移动、按成熟约车流程处理。
- MapPicker 增加地图内搜索；搜索候选可直接回填或把地图定位到该处。已有坐标回显；中央固定大头针，支持点地图重新居中、拖图/缩放后取中心坐标，只有移动过程中暂不可提交，不要求先拖动。保留手填地点名称/接人说明，不把人工坐标吸附回 POI。
- 地图区域移除外层滚动以避免手势冲突；针尖精确对齐视口中心，监听相机结束回调；原生 SDK 不变，Web JS Key 仍未接入。
- 修正本地 SDK properties 路径转义及 example；真实 Android Key 保持原值未输出。
- 构建 Debug/deviceCheck/测试包、Lint、3 项客户端单元测试通过，Lint 0 errors / 18 warnings。独立模拟器数据库 `test_android_20261228_064211`，三套回归全部通过：角色 106.369s、布局 31.774s、新功能 36.684s。证据在 `docs/test-results/map-selection-*`；本轮无后端业务/模型更改，未重跑 PostgreSQL 业务测试。
- 最新 Debug SHA-256 `7ACF1ECDA8DCF5A08340552BCB85D1EEA17D2BEFC116E35E3BD0B8F65E061A5C`；deviceCheck SHA-256 `E6E1345FF676E74E7F418F2F3E19CF328C9A124FD2A0D97F78E107B83ECC4DFB`。
- 新地图拖动、针尖对齐与在线底图仍待 ARM 真机验收；模拟器业务通过不能代替该项。交付继续用手机 Download APK 手动安装，不自动安装或清数据。

## 13. 丰富演示数据与用户授权真机安装

- 用户要求给演示账号补充数据，重点按车主寻找；随后明确要求直接安装 APK 到手机。
- 已通过 adb install -r 成功覆盖安装当前 deviceCheck APK（E6E1345F…），最后更新时间 2026-12-28 06:47:45；未卸载、未清数据，USB 18001 转发仍存在。
- 新增显式脚本 `backend/app/seed_discovery.py`：仅允许本机 PostgreSQL 的 hometown_demo/test_*，必须 --apply；事务级 advisory lock、整批事务、固定批次标记保护重复运行；已占用的预留号码导致整批中止，不覆盖账号。
- 先在独立库验证首次生成、第二次无变化、座位总账、活跃度梯度和红心优先；备份 hometown_demo 到 .runtime/*.dump 后实际添加。旧记录全部保留。
- 新增 6 位虚构准入车主（含两位演示认识依据及管理员夹具审计）、6 位乘客、48 条未来行程（含取消1条，公开47条）、26条完成历史，另含已约/待确认/线下登记/两周往返/不同可见需求及红心。
- 真实 18001 API 验证：8位车主、明天8位、47条可见未来行程，活跃度94/80/73/62/48/41/34/30，红心分组正确。全库16账号/76行程/51单次需求/39约定。没有写死活跃度分数。
- PostgreSQL独立业务回归43通过，51.58秒；报告 docs/test-results/rich-demo-postgresql.xml。数据使用与新账号说明见 docs/DEMO_DATA.md。

## 14. 1.2.0 讨论项落地与真机安装

- 已实现找车主日期默认不限、框内动画粗×清除；乘客行程页去加号；长期需求按计划分组但各次独立操作；消息长卡片左滑露出删除、Snackbar撤销；历史行程再来一单/一键返程；取消圈子与重复区域输入、取消新需求可见范围选择；发布后进入同日且余座足够的候选行程并邀请车主。候选尚无道路级顺路评分，页面明确要求核对路线。
- 后端新增通知本人软删除与恢复接口、`Notice.deleted` 及迁移 `a128_notice_deletion`（已应用演示库）。普通乘客不能浏览他人需求，公开主页隐藏电话；已确认双方保留私密地点与联系能力。新需求由坐标反查粗行政区域，失败时保守占位；旧指定车主限制保留。业务锁与占座规则未放宽。
- `backend/app/tidy_demo.py` 在备份后整理小谢活动需求为1个单次及1个4次长期计划，归档额外夹具、无已确认约定被取消；补充虚构已完成行程40供返程体验。脚本独立库幂等/总账验证通过，真实API核对 `[1,4]`、历史可用、8车主。
- 构建 Debug/deviceCheck/测试包、Lint 0错误18警告、3项单元测试通过；独立 PostgreSQL 47项通过（73秒）；专用模拟器4套流程全绿（114.010/28.154/39.208/23.901秒）。证据 `docs/test-results/review-1.2-*`，最新按角色说明 `docs/ACCEPTANCE_1.2.md`。
- 2026-12-28 07:52:43 已按用户授权 `adb install -r` 覆盖安装真实小米手机，保留数据。包 `cn.hometown.ride.devicecheck`，versionCode3，versionName1.2.0-devicecheck。手机SHA与交付包一致：`8EC78FAA9235B6506BE67B5F396FC45B963816D58AE5EE254E7A10900E60193C`。Debug SHA `2E8344CCAA296BA89E2A833361E16A45B6197476FE4B4EB7FF6CAF40025B63C4`。交付路径 `artifacts/HometownSharedRide-1.2.0-{debug,devicecheck}.apk`。
- 主后端18001已以新代码/迁移重启（启动器37564，Python51496，日志`.runtime/review-backend*.log`），健康200，USB reverse18001保留。手机保持USB可用 `http://127.0.0.1:18001/`。本轮手机手工交互及ARM地图底图/针尖/拖动仍待用户体验，安装和模拟器通过不代表地图已真机验证。
- 未自动Git提交；保留此前未提交工作和用户附件。真实Key仍只在忽略的本地配置中。

## 15. 云部署与1.2.1首页补漏

- 用户明确授权推送私有仓库 `https://github.com/RRRmazing/HometownSharedRide.git`，已配置origin/main。1.2.0及部署配置提交f771642、云验证记录40da134已推送。真实Key、数据、APK、用户附件均忽略；上传前扫描本地Key和全部历史对象未发现真实Key。
- Neon Free新加坡PostgreSQL18.7；Render Free Docker `https://hometown-shared-ride-api.onrender.com/`。迁移已到a128，空库整批导入16账号/77行程/52需求/40约定，排除tokens，密码单独随机设置到忽略的`.runtime/cloud-accounts.txt`，本地密码未变。备份`.runtime/before-cloud-*.dump`；总账0差异，公网三角色/权限/地点搜索通过，见云部署记录。客户端尚无自动唤醒，休眠需先浏览器访问`/health`。
- 本机TUN曾让Neon域名解析到虚拟IP导致PostgreSQL断连；关闭TUN并保留系统代理后成功。Git推送需单次读取Windows系统代理使用`git -c http.proxy=... push`，不输出/提交代理凭据。不要向第三方DNS发送数据库主机名；此前公共DNS诊断被自动审批拒绝，未执行。
- 用户反馈找车仍需两项区域，确认1.2.0只改了发布页、遗漏首页/结果筛选。1.2.1补齐首页上/下车地点及搜索/地图入口，地点日期人数带入发布与申请；乘客筛选无区域，车主只有可选路线关键词。精确地点不再与粗路线做字符串筛选，列表诚实标为候选（日期/余座），未实现道路级匹配。自动复用需求还需精确上下车点和人数一致。
- Debug/deviceCheck/测试包、Lint、3单元测试通过；专用模拟器4套122.842/32.136/41.600/31.701秒全绿，证据`docs/test-results/home-places-1.2.1-*`，流程`docs/ACCEPTANCE_1.2.1.md`。后端代码未变，未重跑PG47项。2026-12-28 09:11:07已install-r真机，versionCode4/1.2.1-devicecheck，保留数据。deviceCheck SHA `09A30FA4FF5DD882DD2BCD5B6CA019AAA8A10B4CC5B4F2EB9C6F5005785476EA`。手机手工地图等仍待用户体验。

## 1.3.0 本轮收尾（2026-12-28）

- Android地图找车首页、独立多趟草稿/80字备注、逐趟手选日期、私密总报价、双方开放电话、回程复用已实现。正式真机包versionCode5已覆盖安装，原数据保留。
- 后端提交05f9b79、fae7c59已推送并部署Render，Neon迁移b201_multi_journey_quotes；升级前排除tokens备份，没有重灌云库。
- PostgreSQL57项回归与并发测试通过；安卓Lint、6项单元检查通过；真机3组业务全部通过，artifacts/phone/20261228_143037。360dp/1.5字体模拟器专项通过。
- 修复实际表单闲置后连接失效：写操作独立新连接且不自动重试，只读连接允许恢复。
- 操作、证据、构建校验值见docs/ACCEPTANCE_1.3.md。云端密码在忽略的.runtime/cloud-accounts.txt，不是源码中的本地课堂密码。

- 未完成边界：最后地图专项停在真实手机云端连接/唤醒，未进入地图页；用户要求控制耗时，已结束且未计作通过。三组真机业务验收是USB到独立本机测试库，不等于手机公网验证。正式应用仍在，测试副本/组件已卸载。后续优先核对手机公网访问/health，再检查真实底图和拖针，不要重跑整套已绿业务回归。
