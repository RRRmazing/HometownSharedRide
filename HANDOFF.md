# Codex 任务交接记录

- 原 Codex 会话 ID：`01a2b0d7-63b8-7df3-8f9f-37416c89c8bb`
- 会话记录：
  - `C:\Users\xfx\.codex\sessions\2026\12\28\rollout-2026-12-28T01-18-03-01a2b0d7-63b8-7df3-8f9f-37416c89c8bb_01a2b882-661d-7ea3-9d35-21eeb5a5f914.jsonl`（今天 01:18 的接续记录，34 MB，以 `session_id=01a2b0d7-...` 标识）
  - 原始记录：`C:\Users\xfx\.codex\sessions\2026\12\26\rollout-2026-12-26T13-33-55-01a2b0d7-63b8-7df3-8f9f-37416c89c8bb.jsonl`
- 原会话中断：2026-12-28 02:28:59（Asia/Shanghai），原因 `usage_limit_exceeded`
- DSH 接手续作：2026-12-28 02:50 起，03:16 左右完成

## 1. 接手时的项目状态

- 分支 `main`，接手时 HEAD `11e343e`，工作区有大量未提交的 UI 重设计变更（22 个文件已修改，另有新增的 `NewApp.kt`、`JourneyPages.kt`、`PageComponents.kt`、新版图标资源、模拟器 UI 测试、设计文档与效果图）。
- 用户最新有效需求：按“时笺”浅色蓝青风格重建原生 Android UI，去掉橙色及模板化长条卡片，改用独立页面与新应用图标；重要按钮可用较深颜色、其余保持浅色；保留全部业务规则与既有功能。
- 用户约束：如果在真机上测试，不得伤害真机上的其他应用和设置。本次接续遵守得更严格：**完全没有连接或操作任何真机**，仅使用专用测试模拟器 `emulator-5556`。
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

- 全程没有向真机发送任何命令。ADB 默认服务（5037）上能看到用户真机 `3de622fb`，测试使用的是另一个 ADB 服务端口 `5038` 上的 `emulator-5556`（脚本同时用 `ro.kernel.qemu=1` 做了模拟器校验）。
- 未运行 `Test-PhysicalDevice.ps1`，未在真机安装/卸载/清数据/改设置。

## 5. 尚未完成的任务或存在的问题

- 1.1.0 新界面在用户真机上的手工验收尚未执行；旧的 2026-12-26 真机记录仅对应当天安装的旧版本，不能当作新版已通过真机验收。需要用户明确要求后，才可按 `MANUAL_ACCEPTANCE.md` 在真机验收。
- 腾讯地图 Key 未配置，在线底图、地点搜索与真实账号授权仍未验证；无 Key 时的手工地点输入已覆盖。
- 本机还留有本次测试创建的 PostgreSQL 测试数据库（`test_android_20261228_025432`、`test_layout_20261228_030201`、`test_android_20261228_030314`）及被忽略的 `.runtime/`、`artifacts/` 产物，均未删除；正式共享库 `hometown_demo` 与用户手机数据未被触碰。
- `.codex-attachments/` 是用户此前提供的两张图片附件，未纳入本次提交，也未删除。
- 没有已知失败的自动化测试。原 Codex 的额度中断不代表代码未完成，本次已把最终验证与交付文档补齐。

## 6. 后续建议

- 若重新由 Codex 接手：先读本文件，`git status` 除 `.codex-attachments/` 外应为干净；不需要再改 UI 实现。若要复跑验收，直接运行 `./scripts/Test-Android.ps1 -Serial emulator-5556 -AdbPort 5038`（注意专用 ADB 服务端口是 5038，不要使用默认 5037，也不要把 `3de622fb` 填进 `-Serial`）。
- 若要在真机上验收新版：需用户明确授权，使用独立验收包 `HometownSharedRide-1.1.0-devicecheck.apk` 与 `scripts/Test-PhysicalDevice.ps1`/`MANUAL_ACCEPTANCE.md`，避免影响手机上原有应用和数据。
- 交付 APK 位于 `artifacts/`（未入库，按 `.gitignore` 不提交）；SHA-256 已写入 `docs/UI_IMPLEMENTATION.md`。
- 后续若要继续 UI 调整，保持“时笺”浅蓝青方向与独立页面结构，按 `docs/UI_STYLE.md` 和 `docs/UI_REPLAN.md` 执行，并保留 360dp / 1.5 倍字体 / 软键盘回归测试。
