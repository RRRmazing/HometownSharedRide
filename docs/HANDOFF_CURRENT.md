# 当前交接：车主改版收尾

## 0. 2026-12-31 接手完成记录

本节以下内容记录接手时的待办；这些待办已完成，保留原文供追溯：

- 真机 `3de622fb` 已重新连接（默认 ADB 5037；测试脚本 `Test-HandoffDevice.py` 增加 `--adb-port`，默认仍为 5038）。最新追加版短真机用例 `familiarDetailActionsAndIndependentMenu` 通过，45.206 秒；原应用 783 个持久文件完整备份并恢复零差异；APK SHA-256 `7f29e058851286c831c16759d6c7b8f36551b8d25e356b1638f97b7b9589b9a1`。
- 本地提交 `817b52b`、`6d7bda7`、`c27ef68` 已推送至 `origin/main`，Render 自动部署完成；后续文档/脚本提交不改后端业务代码。Neon 迁移仍为 `e409_vouch_requests`。
- 公网只读核对通过：`/health` 200、`/features` 的 `driver_workspace_v2: true`、OpenAPI 含 `POST /vouches/{vouch_id}/ignore`；云端 78 行程 / 59 需求 / 41 约定 / 16 账号，座位总账差异 0，地点修复剩余 0，受保护原坐标 6 组，pending 熟人申请 1 条未处理。
- 真机原账号、原 HTTPS 服务地址刷新正常，有效订单页四项标签和对话列表中的【刘建国】熟人认证申请均正常显示；未点击忽略/同意，未写入云端业务数据。
- 专用测试后端端口 18015–18018 已停止并清理 PID，`test_driver_refine_20261231` 及四个 `test_handoff_*_20261231` 测试库已删除；保留用户 18001 后端与本地 PostgreSQL。验收记录更新见 `ACCEPTANCE_DRIVER_REFINEMENT_2026-12-31.md`、`ACCEPTANCE.md`、`CLOUD_DEPLOYMENT.md`。

以下为交接时原文。

本文件替代旧 HANDOFF.md、HANDOFF_2026-12-31_DRIVER_STAGES.md 和 ACCEPTANCE_HANDOFF_2026-12-31.md。接手先读本文件及根目录 AGENTS.md，再按需要读 ACCEPTANCE_DRIVER_REFINEMENT_2026-12-31.md。不要照旧截图恢复已取消的旧流程。

## 1. 状态与下一步

- 项目：原生 Android Kotlin / Compose，后端 FastAPI / PostgreSQL，不能改为网页或 WebView。
- 分支 main；业务实现最新本地提交 `6d7bda7`，前一个本地提交 `817b52b`。这两个实现提交均未在本轮推送/部署。
- 云端最后已知源码 `346a844`，迁移 `e409_vouch_requests`，来自前序交接，接手应实时核实，不能把它当成最新发布已验证。本轮没有模型变更或新增迁移。
- 现有真机安装的是追加修改之前的 APK；最新构建已有“忽略 / 同意”和独立熟人列表，但真机在测试开始前断连，因此这版没有覆盖安装或真机验收。
- 演示数据修正已经写入现有云端数据库，见第 4 节。数据已同步不代表新版后端已部署。
- 用户要求节制测试，重点真机与实际问题，不要为了重复全量回归消耗大半工作时间。禁止创建额外 agent。

接手待完成顺序：重新确认设备连接 → 对最新两处 UI 做短真机验收并保留数据 → 核对提交/远端差异与发布授权 → 推送部署新版后端 → 做有限只读云端验证和真机云端读取 → 更新验收并报告实际完成项。不能只回复“代码写完”。

## 2. 已实现的产品要求（以此为准）

- 车主公开主页：车辆、未来行程、认识的车主之间有分隔线，去掉底部关闭栏，认识的车主名字用【】。
- 车主准入由管理员决定，去掉熟人人数硬门槛与“待加入车主”；认识依据不是现实担保。AGENTS.md 第 10 条已随用户新要求更新。
- 熟人申请出现在对话列表；左滑删除等于静默忽略。详情底部两个按钮“忽略 / 同意”；忽略成功后自动返回对话列表且消息移除。
- “我的”中“熟人车主列表”为独立入口，不再嵌在车辆与准入中；仅显示双方已认证关系，可进入车主公开主页。
- 车主行程页标签为“有效订单 / 出行计划 / 我的意向 / 乘客意向”。无接替标签；申请在对话处理，报价在我的意向，避免重复乘客意向。
- 有效订单首页按车主发布的行程聚合，不是单个乘客卡片；点击行程进入有色条状乘客列表，再点乘客才看精确地点、联系方式和移交入口。有空座且行程可用时显示“+ APP外的乘客”，线下登记保留防重复扣座逻辑。
- 移交给已认证熟悉车主：固定高度搜索框、有限高度滚动列表、选择合适行程、备注最多 50 字；提示先沟通，以及对方接受前订单仍归原车主。接收申请在对话处理，接受前不释放原座位。
- 删除补充接人安排、完成乘车、交由车主接替等旧入口，不扩展乘后执行流程。旧后端兼容接口/历史可能仍存在，不据此重新加入 UI。
- 发布加号只放在出行计划页刷新左侧；发布页去掉多余大标题和顶端空白，区域为只读可点击行。
- 区域选择支持搜索、层级返回、停在省/市/区县、选中后清空关键词；最近/常用可展开收起、垃圾箱进入删除模式、长按最近设常用。行政区资源目前大陆 31 省级，不含港澳台；最近/常用为本机按账号存储，不跨设备。
- 找乘客去掉旧车主行程页签、中途承接、冗余标题和底部发布入口。发送意向内仍需关联可用车主行程：单个自动选、多个可选；日期未定意向不强绑行程。
- 找乘客筛选属性：日期（日历不可手改）、起点/终点区域（文本匹配）、人数（居中 − x +，默认 1，范围 1–10）、拼车/专车（选属性即生效，输入框不响应）。切换属性清空旧条件。
- 提供联系方式的相关表单默认勾选已保存联系方式；不要把业务承诺复选框也默认勾选。
- 隐私最终口径：普通找乘客列表只显示区域；有效订单内乘客详情显示精确地点和获授权联系方式，服务端负责保护。
- 现有部分文案将专车 `charter` 显示为“包整车”，不是数据仍为拼车；是否全局统一措辞未扩大修改。

前序 `817b52b` 还修复：无线上需求补记订单不错误借用别的对话、旧需求报价隐藏、确认通知不重复、确定日期仅通知已报价车主、无效行程选择清理、关联往返修改时禁止覆盖日期路线但允许另外发布。保留这些修复。

已知保留边界：回程仅当天往返；旧语音长旅程仅更新编译，未完整重跑录音播放；车主过期行程卡的左滑移除未在本轮扩展。不要声称全历史端到端用例都复验了。

## 3. 已做测试与还需要哪些测试

| 范围 | 实际结果及本机证据 |
| --- | --- |
| PostgreSQL 全量（本轮主改版） | 109 passed / 160.75 秒，artifacts/driver-refine-backend.txt |
| 后续准入/熟人专项 | 17 passed，artifacts/driver-refine-backend-final.txt |
| 后续移交 DTO/权限专项 | 4 passed，artifacts/driver-refine-backend-last.txt |
| Android debug 编译、lint、JVM 单测 | 通过，artifacts/driver-refine-final-debug.log |
| 主改版模拟器旅程 | 1 项通过，artifacts/driver-refine-emulator/ |
| 窄屏/大字体专项 | 3 项通过，artifacts/driver-refine-layout.txt |
| 主改版真机旅程 | 1 项通过 / 60.568 秒，artifacts/driver-refine-phone/；原 746 个持久文件恢复核对零差异 |
| 最新追加版构建与 lint | assembleDeviceCheck、assembleDeviceCheckAndroidTest、lintDeviceCheck 通过，artifacts/driver-refine-familiar-build.log |
| 最新追加版短用例 | 1 项通过 / 27.763 秒，artifacts/driver-familiar-short/；验证忽略返回且移除、同意、独立入口及准入页不含列表，截图已人工核对 |

最新 APK：`app/build/outputs/apk/deviceCheck/app-deviceCheck.apk`，SHA-256 `7f29e058851286c831c16759d6c7b8f36551b8d25e356b1638f97b7b9589b9a1`。真机上旧一版哈希 `3c3070850dc0e84fb3711076bc663906c64e7a504473b54f4ad079be6c0db50a`，不要混用。

追加版一次较长模拟器旅程被 LOW_MEMORY 杀死，不算通过；随后短用例通过。真机尝试在备份/清理前即报 device not found，未改手机数据。

**待测最小范围**：最新追加版短真机用例；确认“忽略”与“同意”、返回列表、独立入口、原账号恢复。原有行程/移交主线已有真机通过证据，除非修了相关代码不必再整套重复。后端无新改动时不用重新跑 109 项；如改锁、座位或权限，必须在专用 PostgreSQL 库复验相关并发。

## 4. 已经完成的数据同步（不要重复灌库）

现有云端演示库已经做过以下限定修改，均非本地测试库结果：

1. 旧演示区域/精确公共交通 POI 修正：78 条 trips、51 条 occurrences、41 条 agreements 的展示字段更新。总数核对仍为 78 行程 / 59 需求 / 41 约定；原 6 组受保护坐标保留，座位账差异 0。公共地点目录 `backend/app/demo_places.json`，地点格式与修复保护测试 `test_demo_place_repair.py`。
2. 刘建国向盛开的花发出一个 pending 熟人认证申请，备注为同在东源老乡群等生活化表达；没有改已有 accepted 关系。
3. 给一个既有待处理乘客申请补齐真实对话消息，新增 request message 1 条，未新建订单或占座。
4. 默认找乘客列表第二条（当时排序）：需求单次 ID 40，2027-01-02，广州番禺 → 河源东源，1 人，carpool 改 charter；同步该单次的 pending 约定车型快照。未改整组/返程/日期/人数/座位。以后日期推进会影响默认排序，不要按“第二条”重新误改别的记录。

证据：`artifacts/driver-demo-repair-result.json`、`driver-familiar-demo.json`、`driver-inbox-backfill.json`、`driver-second-demo-mode.json`。本地脚本在 .runtime，已忽略；安全回滚文件 `.runtime/driver-demo-location-rollback.json` 只含白名单旧公共字段和行 ID。地点批量修复已做完，不要再次无条件执行。永久 CLI `python -m app.repair_demo_places` 只允许本地明确 demo/test PostgreSQL，默认预览，`--apply` 才写；不是云端自动同步任务。

原生 PG 直连云端曾受网络代理阻碍，云端限定 SQL 通过该 Neon 数据库自身 HTTPS /sql 执行，连接串只发往自己的数据库主机。不要把密钥打印或传给第三方。一次完整业务表本地备份请求被自动审批拒绝（含用户私有信息），已改为公共字段最小回滚和聚合核对；不要重试全表导出或声称做过完整私有数据备份。

本地验收库账号和临时行程不需要同步云端。不要运行 seed/default fixtures 覆盖现有云端账号、手机号、登录令牌或业务记录，也不要把手机数据恢复成测试数据。

## 5. 真机与本地测试操作

- SDK：`C:/Users/xfx/AppData/Local/Android/Sdk`；JAVA_HOME：`D:/MyApps/AndroidStudio/jbr`。
- ADB 独立端口 5038；真机 serial `3de622fb`，包名 `cn.hometown.ride.devicecheck`。先 `adb -P 5038 devices`。上次只剩模拟器 `127.0.0.1:5561`，已异步请用户重新插线；是否恢复以实时设备列表为准。
- 用户已要求覆盖安装到已连接真机，保留账号、设置、业务数据，不再更新桌面 htr。严禁直接 pm clear 真机。
- 本地 PG：`.tools/postgresql/pgsql/bin`，127.0.0.1:55432，角色 hometown。清表测试只可用新建专用 test_* 库，不能误用云库或 hometown_demo。
- 新建 `test_handoff_*` 库，设置 DATABASE_URL 为本机该库，在 backend 中先 `../.venv/Scripts/python -m alembic upgrade head`，再 `../.venv/Scripts/python -c "import runpy; runpy.run_path('tests/handoff_seed.py')"`。后者要求空用户表，本机 4 个虚构账号，密码见脚本；不要直接运行 tests/handoff_seed.py 导致 app 导入路径错误。
- 使用上述环境启动 uvicorn app.main:app，绑定 127.0.0.1 和独立端口；Windows Start-Process 必须隐藏窗口并记录 PID。不要在端口已占用时误连旧测试库。

构建（PowerShell）：

```powershell
$env:JAVA_HOME='D:/MyApps/AndroidStudio/jbr'
./gradlew.bat :app:assembleDeviceCheck :app:assembleDeviceCheckAndroidTest -PrideTestBuildType=deviceCheck
```

在项目根目录运行追加版短真机验收（端口以新启动本地后端为准）：

```powershell
./.venv/Scripts/python scripts/Test-HandoffDevice.py --serial 3de622fb --physical --port 18017 --adb C:/Users/xfx/AppData/Local/Android/Sdk/platform-tools/adb.exe --class-name 'cn.hometown.ride.DriverRefinementJourneyTest#familiarDetailActionsAndIndependentMenu' --output-name driver-familiar-phone-final
```

脚本先完整备份原内部数据→覆盖安装→隔离测试→完整恢复→逐文件校验持久数据→启动原应用。Windows 恢复必须 adb push tar 到 /data/local/tmp、chmod 644、run-as tar -xf；不能使用可能挂住的 exec-out tar -xf -。失败必须先确认恢复状态；`.runtime/handoff-phone-*.tar` 未成功恢复前不得删除。

完整主线类为 DriverRefinementJourneyTest，布局类 DriverRefinementLayoutTest。构建 debug 单测时不要带 `-PrideTestBuildType=deviceCheck`，否则 testDebugUnitTest 不可用。

## 6. 待部署及部署后核对

- 目标现有私有仓库 `https://github.com/RRRmazing/HometownSharedRide.git`，main，Render 自动部署；已有服务 `https://hometown-shared-ride-api.onrender.com/`，数据库 Neon。既有接入配置见 CLOUD_DEPLOYMENT.md。
- 本轮还未 git push；部署前实时 fetch/比较远端，禁止强推覆盖其他 agent 的提交。遵循 AGENTS.md 外部发布授权要求，结合用户后续授权判断；若未获明确授权，在完成可审查提交后才问，不要声称已经上线。
- 秘钥只在被忽略的 `.runtime/neon.env`、`.runtime/render.env`、`.runtime/cloud-accounts.txt`，禁止提交或输出值。render.yaml 已移除熟人数阈值配置；现有 Render 上旧环境变量可仍存在但代码不再使用。
- 部署会执行 alembic upgrade head。本轮无新迁移，预期仍 e409_vouch_requests，绝不能清库重建。
- 部署完成只需有限核对：/health 200；/features 的 driver_workspace_v2 为 true；OpenAPI 含 POST /vouches/{vouch_id}/ignore；云端数据库迁移与座位账无异常；真机保持原账号、原 HTTPS 服务地址刷新，确认新接口正常。不要向云端跑清表 pytest，也不要为了测试新增大量演示订单或主动处理用户的 pending 认证申请。
- 若需要登录验证，避免注销原手机会话；仅清理自己新建的临时 token。普通列表不能返回私有精确点/联系方式。
- 最后更新 ACCEPTANCE_DRIVER_REFINEMENT_2026-12-31.md、ACCEPTANCE.md、CLOUD_DEPLOYMENT.md 的实际源码、部署结果与真机 APK 哈希，提交记录。不能以本地 feature flag 代替公网验证。

## 7. 临时资源与清理

下列可能仍在，先核实再清理：本机 test_driver_refine_20261231、test_handoff_refine_emulator_20261231、test_handoff_refine_phone_20261231、test_handoff_familiar_20261231 专用库；后端端口 18015/18016/18017；PID 文件 .runtime/driver-refine-api.pid、driver-refine-phone-api.pid、familiar-api.pid。18017 最近连接 familiar 专用库，其短用例已写入 accepted 关系，下次测试应使用新的干净专用库。PID 可能失效/复用，要核对命令行再停止。

模拟器是 Pixel_9_Pro 的只读临时实例，端口 5560，ADB 5038 通过 127.0.0.1:5561；不要改用户原 AVD 数据。保留用户其他后端（如 18001）和 PG 服务。清理只动自己确认的专用测试资源、USB reverse 和成功恢复后的临时 tar，不要递归删除整个 .runtime/.tools。

本机 artifacts 和 .runtime 均不入仓库；接手若换机器不能假设这些证据/密钥文件存在。历史更早提交仍可从 Git 查看，无需保留三份互相冲突的旧交接文档。
