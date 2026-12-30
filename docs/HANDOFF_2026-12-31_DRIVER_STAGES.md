# 交接文件（2026-12-31）：车主端阶段 A–D、真机验收与遗留事项

> 续接说明：本文件下文保留原交接时点。A.1–A.7 已按 [本轮续接验收](ACCEPTANCE_HANDOFF_2026-12-31.md) 修复或统一策略；其中旧完整语音旅程只更新/编译，未全量重跑。关联往返的覆盖保存已增加前端保护，验收及云部署文档已同步；其他已知限制按续接记录保留。本轮服务端修复未部署云端。

- 交接日期：2026-12-31
- 仓库：`main` / `origin/main` 均为 `346a844`（工作区只有本交接文件未提交）
- 云端：Render 健康 `1.5.0`；Neon Alembic 修订 `e409_vouch_requests`
- 真机：`3de622fb`，`cn.hometown.ride.devicecheck` 已覆盖安装本次最新 APK（`1.5.0-devicecheck`）；测试完成后已从完整数据备份恢复，原账号“盛开的花”登录状态、设置和业务数据保留
- 云端部署前只读备份：`.runtime/cloud-before-driver-stages-20261230-232941.json`（gitignore，排除 tokens）
- 说明：本文件由原 `docs/SCAN_2026-12-30_CODEX_QUOTA_EXHAUSTED_FINAL_TASKS.md` 改写而来，保留尚未处理的审阅发现，并补充本次会话完成的开发与真机验证。

## 一、本次提交

| 提交 | 内容 |
| --- | --- |
| `ff8fc1d` | Complete driver-side order workflow, regions, calendars, and acquaintance requests：阶段 A–D 全部源码、迁移、测试 |
| `9c0c700` | Handle system back inside the region picker：真机发现的区域选择器返回键修复 |
| `346a844` | Avoid stale pooled sockets for one-shot write requests：真机发现的写入请求复用过期连接修复 |

## 二、本次完成的功能

### 0. 前序小修（本次会话开头）
- **约定历史显示**：接替审计的 actor 改为原车主，并在审计文本记录新车主 id（`车主转移订单给新车主#<id>`）；`history_text` 与历史接口解析目标姓名，显示为“【车主a】接单 / 【车主a】转移订单给【盛开的花】”。旧格式记录按前一条接单审计推断原车主；找不到目标时回退“新车主”。原车主（本人是该约定任一审计 actor）可只读查看历史。
- **聊天页底部输入栏**：`NewApp.kt` 对 `chat/{id}` 路由不施加 Scaffold 底部导航栏 padding；`ChatComposer` 内部 `navigationBarsPadding()`，Surface 背景直达屏幕底边；聊天页内的 `MapPicker`、`SharedChatMap`、位置详情浮层补了导航栏适配，非聊天路由通过 `consumeWindowInsets` 避免重复 padding。
- **对话列表左滑删除**：`conversations` 表新增 `driver_hidden_id/passenger_hidden_id`（默认 -1，迁移 `e406`）；`DELETE /conversations/{cid}` 只对当前用户隐藏到最新消息 id，`POST /conversations/{cid}/restore` 撤销；有新消息（`last_id > hidden_id`）会话自动重新出现。安卓对话列表左滑“删除”+ Snackbar 撤销（`undoConversationId`）。

### 1. 阶段 A：车主订单工作台与乘客请求
- 司机“行程”页标签改为：**订单 / 行程 / 接替 / 意向**，默认进入“订单”（`DriverOrders.kt`）。
- “订单”页包含：
  - 待接收的接替（新车主待确认）→ 点按进入 `HandoverPage`；
  - **乘客请求**：pending 且非车主自己 `driver_offer` 且未忽略的约定；按钮“忽略”和“发送意向（含报价）”；
  - 等待乘客同意（车主已报价的 `driver_offer`）；
  - 有效订单（confirmed/completed）→ 点击进入订单详情，已注册乘客可直接“进入对话”。
- 后端 `Agreement.driver_ignored`（迁移 `e407`）；新增 `POST /agreements/{id}/ignore`：仅本车主、pending、非 `driver_offer` 可操作；静默忽略，**不通知乘客**、不改状态，只从车主请求列表/乘客名单/待确认计数隐藏；车主再次报价时清除忽略标记。
- 原链路保持：找乘客 → 报价/意向 → 乘客同意/车主确认 → 有效订单 → 转移/接替 → 车主乘客对话。

### 2. 阶段 B：手动添加 app 外接客
- `OfflineDialog` 改为“手动添加乘客”：称呼、人数、备注（选填，只给自己记）、手机号（选填）。
- 后端 `Offline` 允许空手机号并新增 `note`（≤200）；有手机号时保持原有账号关联、原申请/原登记防重复占座；无手机号时按同行程 + 空手机号 + 同称呼去重，登记后立即 `confirm()` 占座。`Agreement.note` 保存备注。
- 占座与余座更新沿用 `reserve()` 原子逻辑。

### 3. 阶段 C：车主起终点“圈”、发布改版、双视角与回程
- **区域圈选择**：
  - 新增 `RegionPickerPage.kt`，按省 → 市 → 区三级选择；系统返回键逐级返回（`BackHandler`）；页面顶部展示最近使用与常用区域；按用户存 `SharedPreferences`（`ride_regions_<userId>`）。
  - 内置资源 `app/src/main/assets/china_regions.json`（大陆 31 个省级行政区，省/市/区名称，约 54 KB，由公开行政区划数据裁剪）。
  - 车主发布页的出发地/到达地为区域文本（如 `广东省 · 河源市 · 东源县`），仍保留文本输入与原有字段名；保存到 `Trip.origin/destination`，因此乘客端“可邀请的行程”/邀请弹窗/车主行程相关页面显示区域路线文本。
- **多日期发布**：车主发布页内嵌月历 `MultiDateCalendar`，点击日期显示深色圆形标记、再点取消；可一次发布同时间、同区域、同人数、同备注的多个日期（POST `/trips` 单条或 `/trips/batch` 多条）。
- **编辑保存分支**：编辑行程点“保存修改”弹出“覆盖保存 / 另外发布 / 返回”；覆盖保存走 `PUT /trips/{id}` 修改当前趟；另外发布走 `POST /trips` 新建并保留原行程。
- **回程**：
  - 新增 `Trip.group_id`、`Trip.return_of_id`（迁移 `e408`，旧数据 `group_id=id`）。
  - 发布页新增“包含当天回程（起终点互换）”+ 返程时间范围；先发布去程，再以起终点互换创建回程并通过 `return_of_id` 显式关联；当前只支持**当天往返**。
  - 后端 `POST /trips`、`POST /trips/batch` 校验回程归属同一车主、目标非回程、日期不早于去程、起终点互换、去程只能有一个回程；批量发布为去程分配同一 `group_id`。
  - 已关联回程/去程的行程，`PUT /trips/{id}` 修改日期/时段/起终点/区域返回 409；座位数与备注仍可改。取消任一腿时另一腿保留并自动解除 `return_of_id` 关联，不连带取消。编辑页有文字提示。
- **行程双视角**（`DriverTripViews.kt`）：
  - 行程 tab 顶部切换“时间视角 / 地点视角”；时间视角按日期分组，地点视角按起终点一致（含正反方向，`A ⇄ B`）分组；回程带“回程”标签。
  - 车主“出行日历”支持本人行程（月历圆点、选中日期列出当天去/回程）；乘客日历逻辑不变。
- 乘客端 `MatchPage` 提示已更新为“车主按起终点区域（圈）接人，具体位置请与车主核对”；`PassengerInviteDialog` 显示“车主路线区域”。

### 4. 阶段 D：熟人认证申请与系统消息
- `Vouch` 新增 `status`（`accepted` 默认，迁移 `e409`）：
  - `POST /drivers/{id}/vouch`：目标仍是 pending 申请人时保持原有“认识依据”直接生效（供准入依据）；目标为已通过车主时创建/重置 pending 熟人申请并通知对方；已互为熟人、已有 pending 申请返回 409。
  - 新增 `GET /vouches/pending`、`GET /vouches/acquaintances`、`POST /vouches/{id}/accept`、`POST /vouches/{id}/reject`。
  - `/users/{id}` 的主页 `vouches` 只返回 accepted 关系；已通过车主之间的认识关系对双方主页互相可见（去重）。
- 安卓：
  - `MeScreen` “车辆与准入”增加“熟人认证”区，列出其他已通过车主及状态（已认识 / 已申请，等待同意 / 待你处理 / 申请认识）；`VouchPage` 区分“申请熟人认证”与“认识依据”。
  - 新增 `SystemMessages.kt` 的 `SystemMessagesPage`（路由 `messages`）：顶部展示待处理熟人申请“同意/拒绝”，下方展示通知消息（全部已读、NoticeCard 左滑删除）。
  - “我的”页增加“系统消息”入口与待查看数量；底部导航“我的”有未读/待处理红点；主页头部显示“认识 N 位车主”。
  - `DriverProfile` 显示“认识的车主（N 位）”和列表。
  - 原待审核申请人的准入认识依据路径保留；管理员审批仍沿用 `MIN_DRIVER_VOUCHES` 阈值（默认 2）。

### 5. 真机验证中发现并修复的问题
- `RegionPickerPage` 未拦截系统返回键：原实现按返回键会退出整个发布页；已加 `BackHandler` 逐级返回。
- `WriteTransport.mutationClient`：写请求客户端复用 OkHttp 连接池，手机端空闲超过服务端 keep-alive 后再次写入（如发布行程）失败并提示“暂时无法连接服务”，请求未到后端；现为写客户端使用独立 `ConnectionPool(0, 1, TimeUnit.SECONDS)`，不再复用空闲写连接，保留 one-shot 请求体不重放。

## 三、后端接口与模型变更清单

- 模型/迁移：
  - `Conversation.driver_hidden_id/passenger_hidden_id` → `e406_conversation_hidden`
  - `Agreement.driver_ignored` → `e407_driver_ignored`
  - `Trip.group_id/return_of_id` → `e408_trip_series`
  - `Vouch.status` → `e409_vouch_requests`
- 新接口：
  - `DELETE /conversations/{cid}`、`POST /conversations/{cid}/restore`
  - `POST /agreements/{id}/ignore`
  - `GET /vouches/pending`、`GET /vouches/acquaintances`、`POST /vouches/{id}/accept`、`POST /vouches/{id}/reject`
- 扩展接口/行为：
  - `POST /trips`、`POST /trips/batch` 支持 `return_of_id` 与 `group_id`
  - `PUT /trips/{id}` 关联回程/去程时的物料修改保护；`POST /trips/{id}/status/cancelled` 解除关联
  - `POST /trips/{id}/offline` 手机号可选、备注、无手机号去重
  - `POST /drivers/{id}/vouch` 已通过车主之间创建熟人申请
  - `GET /users/{id}` 主页认识关系互见
  - `GET /agreements/{id}/history` 允许历史参与方（审计 actor）只读查看；接替审计 actor 改为原车主并带目标 id
  - `presenters.trip_view` 增加 `group_id/return_of_id`；`agreement_view` 增加 `driver_ignored`

## 四、验证结果

### 后端
- SQLite 全量：`100 passed, 2 skipped`（最终代码）
- PostgreSQL 迁移链：空库 `e405 → e409` upgrade、`alembic check` 无漂移、降级 `e409→e405` 再升级通过
- PostgreSQL 重点回归（`test_flows.py / test_history_text.py / test_acquaintance.py`）：`26 passed`
- 云端发布后：`/health` 200；`e409_vouch_requests`；新接口 `/vouches/pending`、`/vouches/acquaintances` 200；`trips`/`agreements` 含新字段；业务表计数与部署前备份一致；座位账差异 0；验证登录令牌已清理。

### 安卓
- 最终 `:app:assembleDebug :app:lintDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest`：BUILD SUCCESSFUL
- 临时模拟器验收（测后删除，7 项全部通过）：区域/多日期/回程发布与双视角；请求忽略+报价+对话；聊天底部栏；手动补记占座；熟人认证+系统消息+主页；编辑另发/覆盖；转移订单+新车主确认。
- 真机（`3de622fb`，`deviceCheck` 包，本地临时后端经 adb reverse）4 组写入流程全部通过：
  1. 区域/多日期/当天回程发布、行程双视角与日历
  2. 乘客请求忽略（不通知）/报价/等待/确认/有效订单/进入对话/发消息
  3. 手机号留空手动补记占座、熟人认证申请→系统消息同意→主页与准入页显示、乘客邀请列表显示区域路线
  4. 编辑“另外发布/覆盖保存”、转移订单→新车主在订单页确认接替→有效订单
- 真机只读验证（原账号登录、云端）通过：订单/行程/接替/意向标签，时间/地点视角，出行日历，区域选择器资源，返程选项，熟人认证，系统消息，聊天下沿输入栏。
- 真机测试前通过 `run-as` 完整备份 `deviceCheck` 数据，测试后从备份恢复；22 个 `shared_prefs` 哈希 0 差异；启动恢复后的应用仍以原账号“盛开的花”连接云端，`agreements`/`trips?mine=true` 未改变。

## 五、尚未完成 / 待 Codex 继续

### A. 此前扫描发现、本次未处理
1. `ConversationLayoutTest.kt` 在 `ModalBottomSheet` 打开时 `captureToImage()` 因多 root（2 个）失败；界面断言此前通过。
2. `IntentConversationJourneyTest.kt` 仍点击旧聊天界面“录一条语音/发送语音”，与新 `ChatComposer`（“按住 说话/切换到语音模式”）不一致。
3. `backend/app/order_messages.py`：无 `occurrence_id` 订单的接替/确认/取消事件按“同两人最新会话”写入，可能落入无关会话或没有会话；需要明确策略并补测试。
4. `intent_orders.confirm_date` 只通知 `source='driver_interest'` 且已报价的车主，与确认页“通知所有有意向的车主”文案不一致；需确认范围并统一。
5. `services.confirm()` 只给乘客发 Notice；乘客点击同意车主报价时，车主只有会话 `order_event`，没有站内 Notice。
6. `conversations.conversation_view` 在无订单时回退 `interest.total_price_cents`，需求修改后旧报价 stale 仍显示在会话头部。
7. `IntentVoiceUi.DriverIntentComposer` 的 `tripId` 若不在当前可用 `trips` 中仍可提交，服务端返回 409；应在刷新/初始化时清空或加入启用条件。

### B. 本次新增功能的已知限制
- 区域数据只含大陆 31 个省级行政区（不含港澳台）；区域以文本存 `Trip.origin/destination`，未做按区域圈的匹配/筛选（现有按路线关键词 contains 仍可用）；最近使用/常用区域仅本机 `SharedPreferences`，不跨设备。
- 回程只支持**当天往返**（同一天去/回、起终点互换、可分别填时段）；不支持跨天回程或返程日期多选。
- 关联去/回程的行程，编辑页仍会展示日期/区域字段，修改后由服务端 409 拒绝并提示；尚未在前端禁用这些字段。
- 车主“订单”页暂无“过期订单左滑移除记录”能力（乘客端 `OrderCard` 有；服务端 `hide_order` 实际已支持双方）。
- 原车主在接替后只能通过历史审计读取约定历史，不再能看到订单详情/新对话（按当前权限设计）。
- 熟人认证：待处理申请被同意/拒绝后，对应通知仍保持未读，需在系统消息点“全部已读”；双向同时申请可能产生两条 pending；旧 `NoticesScreen` 仍在 `HometownApp.kt` 中但未接路由；准入审批仍受 `MIN_DRIVER_VOUCHES` 阈值约束（用户口头说准入交审核员决定，但本次未改阈值规则）。
- 本次改动了发布页和行程页标签，仓库里旧的模拟器/真机用例（依赖旧“每周同一天重复”、旧标签位置、旧编辑直接保存等）未逐条回跑更新，可能已有失效用例；`assembleDebugAndroidTest` 仅证明可编译。

### C. 工程与发布
- `docs/ACCEPTANCE.md`、`docs/CLOUD_DEPLOYMENT.md` 未补充本次阶段 A–D 记录（本交接文件替代记录）。
- 手机因 MIUI `INSTALL_FAILED_USER_RESTRICTED` 拒绝安装新的隔离验收包 `phoneAcceptance`（`.acceptance130`），所以真机写入测试是临时借用 `deviceCheck` 包 + 本地临时后端完成，之后已完整恢复原数据；手机当前无 `phoneAcceptance` 包。后续真机写入型验收需要用户允许安装新包或继续采用备份/恢复方案。
- 云端只做了只读/接口验证，未在云端演示库执行写入型测试；临时测试数据均未写入云端。
- 临时测试源码（`StageAcceptanceTmpTest.kt`、`PhysicalDriverStagesTmpTest.kt`、`DeviceCheckStageFlowTmpTest.kt` 等）已删除；临时数据库、临时后端、USB reverse、真机数据备份 tar 已清理；`.runtime/cloud-before-driver-stages-20261230-232941.json` 是部署前只读备份，可保留供审计，不要提交。

## 六、接手注意事项

- 后端测试命令（SQLite）：`cd backend && ../.venv/Scripts/python -m pytest tests -q`
- PostgreSQL 测试须使用独立 `test_*` / `*_test` 数据库并传 `TEST_DATABASE_URL`；本地便携 PostgreSQL 在 `.tools/postgresql/pgsql/bin`，端口 `55432`，角色 `hometown`。
- 安卓检查：`./gradlew.bat :app:assembleDebug :app:lintDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest`
- 真机 `deviceCheck` 构建：`./gradlew.bat :app:assembleDeviceCheck :app:assembleDeviceCheckAndroidTest -PrideTestBuildType=deviceCheck`；ADB 隔离端口 `5038`，设备 `3de622fb`。**`deviceCheck` 包内有用户原有账号/设置/数据，不要 `pm clear`，除非先完整备份并通过 `run-as` 恢复。**
- 云端配置在 `.runtime/neon.env`、`.runtime/render.env`、`.runtime/cloud-accounts.txt`（均被忽略，勿提交或打印密码）；Render 连接私有仓库 `main`，推送自动部署并执行 `alembic upgrade head`。
