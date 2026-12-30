# 交接文件（2026-12-30）

记录 Claude Code 接手 Codex 中断会话（线程 `01a2c4f9-1694-7330-967a-2b73a838a204`）后完成的全部工作、未做事项和注意事项，方便 Codex 或后续会话接手。

## 当前状态快照

- Git：`main` 与 `origin/main` 均为 `e23e827`，工作区干净（本文件提交后前进 1 个提交）。
- 云端：Render 已部署最新后端（含服务端未过期订单移除校验和新约定历史文案），Neon 迁移 `e404_conversations`（本轮无新迁移）。
- 真机：`3de622fb` 安装 `cn.hometown.ride.devicecheck` 1.5.0-devicecheck，APK SHA256 `2D1EFEFA0DAFBAE15CF2870F3A0D7A21AC4C56DFBD31456FE75489157485C3E7`（15:59 覆盖安装，原账号/设置/数据保留）。
- 构建产物：debug APK SHA256 `1B7DE2CE17D31CFF07B22800EED19F543FF85AF39699C801C4E3A97E3D381D23`；deviceCheck 测试 APK 可用 `gradlew.bat -PrideTestBuildType=deviceCheck :app:assembleDeviceCheckAndroidTest` 构建。

## 一、已完成的事情

### 1. 核查并收尾 Codex 原会话
- 读取 `~/.codex/sessions/2026/12/30/rollout-...-01a2c4f9-....jsonl`，确认原任务（交流改版：有效订单、联系方式设置、意向语音、私有对话）实际已完成，只是在 13:11 写完文档后被额度中断、没来得及发最终回复。
- 当时只留下未提交的工作区改动和一处 debug/lint/单测验证缺口。

### 2. 补齐历史未提交改动（本地提交，后续已全部推送）
| 提交 | 内容 |
|---|---|
| `923fa26` | 后端演示时间文案规范化与测试 |
| `27c9bcd` | 12-29 遗留的 8 个安卓交互验收测试 |
| `9ec9526` | 地点收藏 + 交流改版客户端源码/测试/文档 |
| `972df1a` | 记录收尾验证与真机覆盖更新 |
| `ad97650` | 记录真机专项复核结果 |

### 3. 收尾补验
- 在最后一行源码改动之后重跑 `gradlew.bat :app:assembleDebug :app:lintDebug :app:testDebugUnitTest` 通过（`artifacts/claude-final-android-check.log`）：单测 22 项（当时）、lint 0 错误 22 警告；debug APK 重建。

### 4. 真机核验与更新
- 记录手机设置文件哈希（`96c8a4176d4035a2f497eda55a4181862e282d990ea84b69e8c10d4d36dfa190`），`adb -P 5038 -s 3de622fb install -r` 覆盖安装 deviceCheck APK，测后哈希不变、原登录与数据保留。
- 15:00–15:01 重跑真机专项：`PhysicalOrderContactTest`（47.081 秒，`artifacts/claude-physical-order.log`）、`PhysicalConversationReviewTest`（17.434 秒，`artifacts/claude-physical-conversation.log`）均通过；测试期间用 `.runtime/order_connect_proxy.py` + `adb reverse tcp:18092 tcp:18092` 走 USB 通道，测后已移除。

### 5. 有效订单卡片改版与“移除记录”（`22d3518`、`99680f3`）
- 卡片首行改为“日期 + 出发时段 + 状态”：正在生效绿色 `#28754F`、待确认蓝色 `Attention`、已过出发时间灰色；过期卡片整体置灰。
- 始末地点改两行带圆点（起点蓝、终点绿），15sp 常规体、单行省略，右侧显示“x 人”；底部“车主：昵称”暖橙 `#A85A14`（`RideTheme.DriverWarm`），报价在右。
- 左滑按钮“删除”→“移除记录”，宽 96dp；未过出发时间的订单按钮置灰不可点且不发请求，只有过期订单可移除记录。
- 服务端 `DELETE /agreements/{id}/list-entry` 对未过期订单返回 400“仍在有效期内的订单不能移除记录”（`backend/app/contacts.py` 的 `order_expired`，与客户端同规则：优先 `pickup_time`，否则 `time_window` 结束时间，东八区）。
- 客户端/服务端测试：`OrderContactMotionTest`（扩为 2 项）、`PhysicalOrderContactTest`（增加新卡片断言、置灰断言、约定历史断言）、`test_contact_preferences.py`（未过期 400、改过期后 200）。

### 6. 约定历史修复、文案与演示数据（`22d3518`、`5a4dc88`、`14c7760`）
- 根因：演示订单写入了一条内部种子标记 `seed_order_contact:cloud_v1`，历史页原样显示。
- 客户端 `agreementHistoryText`（`OrderContactUi.kt`）：内部标记（`^[a-z][a-z0-9_]*:[a-z0-9_]*v[0-9]+$`）一律不显示；旧文案统一映射为新说法（如“确认乘车，计入座位”→“车主接单”、“接替车主，原行程…”→“车主转移订单给新车主”）。
- 后端新写入文案：车主确认→“车主接单”，乘客确认车主报价→“车主接单，乘客确认”，任一取消→“车主取消订单”/“乘客取消订单”，接替成功→“车主转移订单给新车主”；“补充接人时间、位置及换车说明”“完成乘车”维持原文。
- **云端数据修改**（经用户批准，脚本在 `.runtime`，已被 gitignore）：
  - `.runtime/claude_restore_order.py --apply`：演示账号小谢（13800000001）`users.hidden_orders` 由 `[35,40,41]` 恢复为 `[35,40]`，仅移出用户误删的有效订单 id 41（150 元，2026-12-31 15:00—16:00）；备份 `.runtime/claude-restore-order-20261230-154144.json`。
  - `.runtime/claude_demo_history.py --apply`：为订单 41 插入两条 `audits`：id 46“车主接单”（2026-12-30T04:09:28Z，12:09 本地）、id 47“车主转移订单给新车主”（04:24:28Z，12:24 本地），actor_id=3；原种子标记行 id 45 保留在库中但客户端隐藏。
- 手机实测历史页显示：`车主接单 12-30 12:09`、`车主转移订单给新车主 12-30 12:24`（`artifacts/claude-phone/agreement-history-phone-v2.png`）。

### 7. “我的”页重复设置入口（`14c7760`）
- 删除 `NewApp.kt` 中 `AccountHome` 头部右上角的设置图标按钮（原 contentDescription“账号设置”），下方“账号”菜单仍进入账号页；保留刷新按钮。真机用 adb 无障碍节点简单核对过只剩“刷新身份与审核状态”。

### 8. 推送、部署与云端验证（`e23e827`）
- 经用户明确要求推送 `dd0b101..14c7760` 到 `origin/main`，Render 自动部署；无新迁移（Neon 仍 `e404_conversations`）。
- 部署前只读业务快照（排除 tokens）：`.runtime/cloud-before-dialog-20261230-160702.json`，未清空数据。
- 部署后 `.runtime/claude_deploy_verify.py` 验证（结果 `.runtime/claude-deploy-verify.json`）：`/health` 200；演示乘客登录调用 `DELETE /agreements/41/list-entry` 返回 400“仍在有效期内的订单不能移除记录”（新校验已上线）；`hidden_orders` 前后均为 `[35,40]`，订单 41 保持可见；`/agreements/41/history` 含种子标记、车主接单、车主转移订单给新车主；座位账差异 0；仅本次验证新建的登录令牌被删除。
- 文档更新：`docs/ACCEPTANCE.md`、`docs/CLOUD_DEPLOYMENT.md`、`docs/UI_REPLAN.md`。
- 新增规则：`AGENTS.md` 增加“产品范围界限”——只做订单创建与双方沟通机制（含约定确认/取消/接替），不处理支付、退款、评价和乘车后全流程，不主动扩展接人安排、完成乘车等后续环节。

## 二、验证结果汇总（本轮实际做过的）

- 后端：专用 PostgreSQL 全量 **84 项通过**（`artifacts/claude-backend-regression.log` 253.45 秒；`artifacts/claude-history-backend.log` 223.09 秒，均使用本地 `127.0.0.1:55432` 的 `test_claude_order_20261230` 库）。未使用 SQLite 代替。
- 安卓单测：**24 项通过**（新增 `AgreementHistoryTextTest` 2 项，更新 `OrderExpiryTest` 等）。
- 安卓 lint：0 错误，22 警告；debug/deviceCheck/测试 APK 均构建通过。
- 模拟器 `emulator-5580`：`OrderContactMotionTest` **2 项通过**（`artifacts/claude-order-motion.log`，改版后的过期可移除/有效订单置灰两态；截图 `artifacts/claude-order-card/`）。
- 真机：15:00 两项旧专项通过；15:5x 改版后 `PhysicalOrderContactTest` **通过**（34.483 秒，`artifacts/claude-physical-order-card.log`）。真机截图在 `artifacts/claude-phone/`。
- 云端公网验证：见上第 8 条。

## 三、没做的事 / 待决定 / 注意事项

1. **未扩展、也不应扩展的内容**：支付、退款、评价、乘车后全流程（已写入 `AGENTS.md` 产品范围界限）。现有的“补充接人安排”“完成乘车”入口与后端接口仍然存在，没有删除也没有扩写；如果用户触发这些操作，约定历史仍会出现对应记录。是否下线这两个入口/接口、历史只保留接单/取消/接替，**待用户决定**。
2. **最后一次修改只做了简单核验**：按用户要求（“不必做真机测试，这是小小修改，简单核验即可”），移除设置图标、历史文案调整、演示历史构造之后只做了构建 + 单测 + lint + 真机 adb 简单查看，**没有重跑真机专项和模拟器仪器测试**。
3. **模拟器仪器测试的时序**：`OrderContactMotionTest` 是在“约定历史”内部标记正则最终调整（`seed_order_contact:cloud_v1`）之前跑的；之后卡片与按钮代码未再变，最终代码只跑了构建/单测/lint/真机 adb 查看。
4. **有效订单卡片改版后未重跑窄屏/大字体仪器测试**：卡片的大字体/窄屏分支已实现（时段另起一行、单行省略）并通过构建，但没有在 320dp/1.5 倍字体下做仪器验证；`ConversationLayoutTest` 只覆盖对话相关，不覆盖订单卡片。
5. **真机网络与推送**：手机直连 Render 冷启动可能需 ~30 秒唤醒；真机专项测试使用的是 `.runtime/order_connect_proxy.py` + `adb reverse tcp:18092 tcp:18092`（测试完已移除并关闭代理）。后台厂商推送未配置；真机未做实际录音发送，真机内未发送聊天消息。本轮没有修改手机上的服务地址。
6. **数据修改的审计信息**：除上文列出的 `hidden_orders` 恢复与两条 `audits` 插入、以及验证用 token 的删除外，没有改动云端其他业务数据；没有清空库、没有执行迁移。`.runtime` 中的脚本与备份均为临时文件（gitignored），可保留供审计或删除。
7. **本地测试库**：`127.0.0.1:55432` 上的 `test_claude_order_20261230` 是本轮新建的专用测试库，可复用；pytest 会清空它。
8. **Codex 原线程**：`01a2c4f9-1694-7330-967a-2b73a838a204` 的任务已由本轮完全收尾；Codex 恢复后可直接开始新任务，无需续跑原会话。注意两边不要同时修改同一工作区，交接以 git 提交为准。

## 四、关键文件与命令速查

- 订单卡片与历史展示：`app/src/main/java/cn/hometown/ride/ui/OrderContactUi.kt`（`OrderCard`、`orderExpired`、`agreementHistoryText`）
- 主题色：`app/src/main/java/cn/hometown/ride/ui/RideTheme.kt`（`DriverWarm`、`Success`）
- 历史页面：`app/src/main/java/cn/hometown/ride/ui/JourneyPages.kt`（`HistoryPage`）
- “我的”页头部：`app/src/main/java/cn/hometown/ride/ui/NewApp.kt`（`AccountHome`）
- 后端移除校验与历史文案：`backend/app/contacts.py`（`order_expired`、`hide_order`）、`backend/app/services.py`（确认/取消文案）、`backend/app/main.py`（接替文案）
- 安卓测试：`OrderContactMotionTest.kt`、`PhysicalOrderContactTest.kt`、`PhysicalConversationReviewTest.kt`、`AgreementHistoryTextTest.kt`
- 后端测试：`backend/tests/test_contact_preferences.py`
- 本地临时脚本（`.runtime`，未入库）：`claude_restore_order.py`、`claude_demo_history.py`、`claude_deploy_verify.py`、`order_connect_proxy.py`
- 后端测试库命令：`cd backend && TEST_DATABASE_URL='postgresql+psycopg://hometown@127.0.0.1:55432/test_claude_order_20261230' ../.venv/Scripts/python -m pytest tests -q`
- 安卓标准检查：`gradlew.bat :app:assembleDebug :app:lintDebug :app:testDebugUnitTest`

## 五、Codex重新接手补验（2026-12-30）

最新实际结果见ACCEPTANCE“接回交接后的专项补验”：新版订单窄屏大字体补验4项通过；最终历史/订单真机专项36.461秒通过；无USB代理的公网完整对话专项第二次26.403秒通过（首轮失败保留）。原设置哈希与本文件记录一致。测试代码增加directNetwork参数，并将过时历史断言同步为当前文案。

用户改用中文合成语音作为真机语音测试/未来演示素材，未授权实际手机采音；另明确允许创建1个Sound私有普通话声音。已生成音频，但WAV/DAT保存失败且恢复一次仍失败，按Sound规则停止。不可重新生成替代原结果；若后续获得可用音频文件，可继续专用测试账号的真机上传/接收/播放，测后清理测试消息。生成记录在.runtime/handoff-speech-receipt.json，勿提交或公开其中任务/声音标识。

没有新增产品功能，没有改模型/迁移/云端业务，没有下线接人安排/完成乘车，没有配置后台推送。

## 六、历史接口与手机一致性补齐

用户再次要求核对云端，而非只做手机映射。发现旧后端history仍直返raw audits，已补服务端history_text过滤/映射，提交0d00d4a并部署。专项3项及PostgreSQL并发1项通过；云端实测history只返回两条中文，不含种子标记；发布前后业务快照一致。真机PhysicalHistoryApiParityTest直接公网读取API并核对界面通过；无业务/设置写入，无新主APK。详情及证据见ACCEPTANCE末尾。不要用数据库迁移号仍为e404来误判本次无模型的API更新未上线。


## 七、对话连接修复及用户录音补验完成

用户提供录音.m4a替代合成音频，后明确允许发送到本项目Render演示对话。客户端连接策略修复已提交bbda626并覆盖安装真机：复用连接池、恢复建连失败，one-shot请求体避免已发送消息自动重放。构建/lint/单测通过，两项socket回归通过。PhysicalChatSendVoiceTest公网直连44.16秒通过：实际UI文字发送云端确认、真实ViewModel上传提供录音、接收语音鉴权解码播放完成；无USB代理、无麦克风、系统音量未变。详见ACCEPTANCE最新记录及artifacts/chat-send-voice-phone.log。用户录音留作授权演示数据，勿提交个人音频、令牌或私有临时文件。


## 八、对话移除两个系统入口

按最新要求删掉“系统通知”“出行助手”固定行、详情页和路由，对话红点只看真人消息；刷新对话不再拉通知。云端没有这两个合成会话，不需部署服务端或清理真实聊天记录。新版已覆盖安装真机，PhysicalConversationReviewTest公网24.269秒通过；独立模拟器320dp/1.5倍字体列表专项26.616秒通过；Lint/单测最终通过。电脑内存不足曾使Gradle退出，已低内存单worker补跑成功，详见ACCEPTANCE末尾。


## 九、联系框/历史/意向语音统一

最新需求已实现并覆盖真机：订单详情两处说明去掉，联系框固定内置对话按钮，电话微信依设置；意向详情取消重复入口并补齐同一完整录音。服务端历史用Audit.actor_id输出【我】/【昵称】行为，订单对话薄接口复用私聊；a6bdc4d已云端生效，订单41无occurrence关联，复用双方原会话1。PostgreSQL专项、真机31.419秒、窄屏意向14.743秒通过；本轮Lint/单测组合被电脑内存不足中断，不可称全部检查通过，不重复整套功能测试。详见ACCEPTANCE末尾。


## 十、需求成单及聊天工具扩展

用户先要求commit，起点f481bb2已干净推送。8张参考截图已收到；用户补充未定日期先在聊天蓝色意向区点“确定时间”，通知所有意向车主；车主右上角取消意向本轮仅做不单独核验。

已实现：固定日期意向同意即形成订单（绑定车主行程/沿用confirm事务）；未定日期不能成单、确定日期通知全部意向车主并使旧报价待重核；我的需求已约好边框/入口；乘客取消沟通提醒；接替状态消息及新车主所选联系方式和私聊；微信式底部语音/键盘、按住发送/上滑取消、发送/加号；相册/拍摄/位置、私有图片及位置消息；主动加入/退出实时位置、聊天状态条、离开提示、仅前台定位/90秒无更新不显示；演示角色使用自动填入但手动登录。

服务端3cb1f18/e405已上线、公网及备份对比通过，c28cd7b另补旧补记防重复占座保护并推送；云端原账号/订单/座位/消息保留。最终状态同步APK覆盖原手机、构建/Lint/26单测通过。新后端4项关键专项9.19秒、首阶段4项8.86秒、旧补记专项3.59秒通过，均专用PostgreSQL库。真机对话23.179秒通过，真机加号/位置菜单点击通过；模拟器修复后超时未通过，不再反复测试。真实拍照、按住采音及双方移动GPS没有现场端到端验证。资料见ACCEPTANCE最新章节及docs/NEXT_FLOW_WORK.md，不要把源码/编译称为全部真机验证。
