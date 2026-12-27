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
- 当前工作区不存在 `.env`，也不存在 `local.properties`（或者没有 `amap.android.key`）；用户需按 README“地图配置”在本地新建。不要把真实 Key 写入 `.example`、README、测试、日志或提交历史，也不要用 `git add -f` 强制添加被忽略文件。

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
