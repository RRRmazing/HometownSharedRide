# Render + Neon 测试部署

2026-12-31 管理员端整理与申请材料升级：提交 `d7c0a7c` 已推送 main，Render 自动部署并执行 Neon 迁移 `e410_application_photos`；公网 OpenAPI 已含 `GET /admin/users/{user_id}/photos/{photo_id}`，管理员 `/admin/users` 返回 `photos` 字段。待审核演示申请“返乡小杨”（13800000010）已通过 `.runtime/add_cloud_pending_application.py` 经公网注册并提交申请追加：云端账号 17 个，状态 passenger/pending，备注与身份证、驾驶证、行驶证、车辆照片 4 类照片齐全，管理员照片接口返回 PNG 200。最新真机 `deviceCheck` APK 已覆盖安装（SHA-256 `ad2b16f3b85504fa777d14b13eb9668f3f6be17d008100bb83ecfa86a905bb8a`）。

2026-12-31 车主历史演示数据：云端演示库车主盛开的花历史行程保留 3 条、每条 3 人拼车，同步修正需求/已占座并删除另外 2 条旧历史，座位差异 0；真机刷新已核对 3 张“已接 3 人”卡片。

2026-12-31 车主历史行程改版：车主历史行程按行程聚合，进入“历史·乘客名单”后再查看乘客订单；历史订单详情顶栏为“历史·乘客行程”，已完成不再显示“正在生效”。最新 deviceCheck APK `e75209f655786a94d28810dd730b4fc3ebdc92bec140af10f8e6c37aa15755e8` 已覆盖安装真机。

2026-12-31 报价页精确地点：后端新增 GET /demands/{occurrence_id} 详情接口（列表仍隐藏精确点，仅可见车主可读），已推送部署并在 OpenAPI 核对；真机已更新 APK 显示乘客精确上下车点（`43fb9f0c6e5e2a47c5dd09d28ed577eb33b26a1dc364c8929975b08f63939197`）。

2026-12-31 顶栏/我的与车主历史：出行计划顶栏艺术字加号与出行日历互换；车主“我的”顶部改为历史行程，社区留言移入下方列表；新增车主历史行程与再发一趟/发布返程预填。最新 deviceCheck APK `13852d4e5e89233e627fc5017c0790c6fe28ec92a88598256fa1c5a7477edd21` 已覆盖安装真机。

2026-12-31 演示日期后移：云端演示库行程日期整体后移 33 天至 2027-01-03 及以后，活跃需求与约定同步后移；历史记录、数量、状态及座位总账未变，真机刷新已确认新日期。

2026-12-31 出行计划加号：车主“行程 → 出行计划”的发布加号已移到顶栏出行日历右侧并改为加粗艺术字样式；最新 deviceCheck APK `e98553e22e5ef5791f11c2ee2ff7636167175914d99bb95734a9c0ce43caea92` 已覆盖安装真机。

2026-12-31 熟人关系演示调整：用户批准后，云端演示库删除刘建国/盛开的花与山间清风/林晓霞/故乡的风之间 6 条 accepted 熟人关系，保留各 3 位熟人，盛开的花可搜索邀请其余车主。最新 deviceCheck APK `9501776f86b132fc60d95e9522844b850b016eb3fc94a990a791f6bcf2bdae15` 已覆盖安装真机。

2026-12-31 熟人邀请与管理员消息：Android 熟人车主列表新增搜索/邀请入口（备注 80 字），后端准入通知改为“恭喜您成为准入车主”，云端演示库为盛开的花新增该管理员消息；系统消息仅显示管理员消息。最新 deviceCheck APK `297532ed3ff043d1961b04fbc59eba3d9b90cd4e731881285b7e5a6944e4832d` 已覆盖安装真机。

2026-12-31 车主端演示数据与文案微调：云端演示库通过 `.runtime/apply_driver_demo_refinement.py --apply` 更新需求 1/54/63 的区域展示、订单 41 的行程/约定区域与精确地点，并为演示车主盛开的花增加小玲的“乘客意向”及对话消息；账号仍为 16 个，行程 78 / 需求 59 / 约定 41，座位总账差异 0。Android 最新 `deviceCheck` APK SHA-256 `543f04334649e83f2e866c3e4c566228ca3e4f09425a2d388a07483e4264dfaa` 已覆盖安装到真机并保留数据。详见 [本轮验收](ACCEPTANCE_DRIVER_REFINEMENT_2026-12-31.md)。

2026-12-31 车主页面调整：已完成本地 PostgreSQL 回归及真机核心交互，演示地点与第二条专车需求已修正。准入由管理员决定，`MIN_DRIVER_VOUCHES` 不再作为门槛。

2026-12-31 发布完成：本地提交 `817b52b`、`6d7bda7`、`c27ef68` 已推送 main，Render 自动部署；无新增迁移，Neon 仍为 `e409_vouch_requests`。部署后只读核对：`/health` 200，`/features` 返回 `driver_workspace_v2: true`，OpenAPI 含 `POST /vouches/{vouch_id}/ignore`；云端行程 78、需求 59、约定 41、账号 16，座位总账差异 0，待处理熟人申请 1 条未改动，地点修复剩余 0、受保护原坐标 6 组。真机保持原账号和原 HTTPS 地址可读取新版有效订单与对话列表（含云端熟人认证申请），覆盖安装 APK 哈希 `7f29e058851286c831c16759d6c7b8f36551b8d25e356b1638f97b7b9589b9a1`，原数据 783 个持久文件恢复零差异。本轮未对云端写入业务数据、未执行清表测试。详见 [本轮验收](ACCEPTANCE_DRIVER_REFINEMENT_2026-12-31.md)。

最新状态（2026-12-29）：1.5.0 已上线，源码 045e55f、Alembic d302_demand_pairs_modes；原账号和业务字段核对保留，主 APK 已覆盖真机。详见 [1.5.0 验收记录](ACCEPTANCE_1.5.md)。以下早期记录按日期保留。

状态（2026-12-28）：源码已推送私有 GitHub；用户已创建 Neon Free（新加坡、PostgreSQL18.7）与 Render Free Docker 服务。Render HTTPS 与迁移/数据导入验证通过，手机尚未切换地址。本地服务与原有密码保留。

服务地址：`https://hometown-shared-ride-api.onrender.com/`。

本次迁移前备份本地 PostgreSQL17演示库到被忽略的 `.runtime/before-cloud-*.dump`。空云库由 Render 自动执行 Alembic 到 `a128_notice_deletion`；随后在单事务中导入16账号、77行程、52次需求、40约定，登录令牌不迁移。自增序列重设、座位总账0差异。云端演示密码单独随机设置，仅保存于 `.runtime/cloud-accounts.txt`；不在仓库记录真实密码。云端与本地数据此后独立，不自动同步。

公网实际验证：乘客/车主/管理员登录与退出、越权访问拒绝、需求计划大小 `[1,4]`、8车主、本人已完成历史、车主列表不返回精确上下车点；高德地点搜索HTTP200、9候选。结果见 `test-results/cloud-api-check.json`、`test-results/cloud-migration.json`。没有对云端演示库运行清表测试。手机校园网/移动网络实际使用和冷启动体验尚待验证。

## 1. 账号与源码

准备 GitHub、Neon、Render 账号，可使用同一个 GitHub 身份登录后两个平台。源码使用私有仓库，只授权 Render 访问这个仓库。上传前核对忽略规则，不能上传 `.env`、`local.properties`、数据库、备份、签名、工具缓存或用户附件。用户指定仓库为 `https://github.com/RRRmazing/HometownSharedRide.git`，已授权推送源码。

## 2. Neon

创建 Free 项目 `hometown-ride-test`。区域尽量接近 Render（优先双方都有的新加坡）。PostgreSQL 版本与本机源库核对后选择。保留默认数据库也可，不开启不需要的额外服务。

在 Connect 中取得连接串，密码不要粘贴到聊天、源码或截图。连接串仅写入 Render 的环境变量及本机被忽略的临时配置。当前 SQLAlchemy 使用 psycopg 3，因此将协议前缀 `postgresql://` 改为 `postgresql+psycopg://`，保留 SSL 参数和密码编码。应用可使用 pooled 地址；迁移和数据导入优先 direct 地址。启动命令会先执行 Alembic，首次部署先用 direct 地址便于核验。

## 3. Render

从私有仓库创建 Blueprint，读取根目录 `render.yaml`，核对方案为 Free。配置 `DATABASE_URL` 为 Neon SQLAlchemy 连接串，`AMAP_WEB_KEY` 为已有高德 Web 服务 Key；不能填 Android Key 或 JS Key。

镜像只复制后端上下文，`.dockerignore` 排除本地数据库、配置和缓存。启动先执行 `alembic upgrade head`，再监听平台提供的 `PORT`；不自动创建演示账号或覆盖演示数据。`AUTO_CREATE_TABLES=false` 强制由迁移管理表。

## 4. 数据与验证

云端初次数据库应为空。导入前备份本机演示库，核对源/目标地址和 PostgreSQL 版本；只向新建空库恢复，不对既有云端数据执行清空操作。迁移演示数据时排除登录令牌，云端演示密码另设，不沿用源码公开的课堂密码。迁移完成后检查 Alembic 版本、账号角色、活动需求两份计划、车主列表与座位总账。

不得对云端演示库运行会清表的 pytest。并发回归使用独立测试数据库。真实公网检查健康、认证、权限、地点搜索和角色闭环，再更新手机服务地址。

## 5. 手机接入与限制

使用 Render 实际生成的 HTTPS 根地址，末尾带 `/`。1.3.0已增加应用内连接/唤醒状态：健康检查最多等待110秒，成功后缓存5分钟；业务请求读取超时20秒，只重试健康检查，不自动重放发布、报价、确认、取消等写请求。手机手工验证应分别使用校园网和移动网络，再拔 USB、关闭本地后端验证云端独立运行。

Render 免费实例15分钟无访问会休眠，唤醒约一分钟；Neon 免费计算也会闲置暂停。免费额度不是可用性承诺。新环境上线前以平台显示的最新额度和实际连接结果为准。

参考：[Render FastAPI](https://render.com/docs/deploy-fastapi)、[Blueprint](https://render.com/docs/blueprint-spec)、[Neon SQLAlchemy](https://neon.com/docs/guides/sqlalchemy)。

## 1.3.0 实际升级

2026-12-28：Render部署后端提交`05f9b79`、`fae7c59`，健康版本1.3.0，Alembic修订`b201_multi_journey_quotes`。升级前对既有Neon库作只读业务备份，排除登录令牌；未清库或重新灌数据。升级后登录、角色权限、地点搜索与旧演示数据读取通过。57项业务/并发回归在本机独立PostgreSQL测试库执行，未对云库运行清表测试。

## 1.5.0 实际升级

2026-12-29：经用户明确授权，先只读备份云端业务数据（排除 tokens），再推送 045e55f，Render 自动部署并执行 Neon 迁移。HTTPS 健康、功能与三个角色的读取/隐私检查通过；旧业务记录及所有旧字段一致，座位账差异 0；原登录会话保留，仅清理验证新建的临时会话。真机主包覆盖安装前后设置文件完全一致，原账号进入新版页面通过。详细证据与临时记录路径见 ACCEPTANCE_1.5.md。

## 2026-12-30 意向语音与对话升级

提交`dd0b101`已上线，Neon修订`e404_conversations`；公网新接口和原数据/座位账核对通过。发布前采用只读一致性业务备份，未清空既有数据，原会话保留。语音作为参与方私有内容存于PostgreSQL，采用认证下载，不依赖Render临时文件。普通公开需求列表不返回语音或联系方式。演示报价与姓名按用户明确要求调整，最新验收与真机网络边界见ACCEPTANCE末尾。

## 2026-12-30 订单卡片与历史文案修订上线

经用户明确要求，提交 `dd0b101..14c7760` 推送至 main，Render 自动部署；无新增 Alembic 迁移（Neon 仍为 `e404_conversations`）。发布前只读快照业务表（排除 tokens）到 `.runtime/cloud-before-dialog-20261230-160702.json`，未清空既有数据。公网核对：健康 200；演示乘客调用 `DELETE /agreements/41/list-entry` 返回 400“仍在有效期内的订单不能移除记录”，确认服务端未过期移除校验已生效；`hidden_orders` 保持 `[35,40]`，订单 41 仍为可见；约定历史含构造的“车主接单”“车主转移订单给新车主”两条；座位账差异 0；验证用登录令牌已删除。演示订单 id 41 的两条历史由 `.runtime/claude_demo_history.py --apply` 构造（audits id 46、47），内部种子标记行保留但客户端不显示。

### 2026-12-30 历史展示接口统一（0d00d4a）

服务端历史API已过滤内部标记并统一旧记录文案，已部署且直接公网及真机接口/页面一致性核验通过。数据库原审计文本保留，发布前后业务快照一致。此次无模型变更、无迁移；e404_conversations仍为当前数据库修订，不能以迁移号未变化判断未部署。手机原兼容映射继续保留，当前服务器直接返回最终中文文案。

## 2026-12-31 三端交互收尾版发布完成

用户明确要求部署和真机安装后，56bfc4d已推送main并由Render自动部署成功（47.8秒；Live；dep-dcqtiaec6qcc7385abc0）。移除管理员停用/恢复操作及补记复用修复已上线。没有新增迁移，现有Neon修订仍为e410_application_photos。

公网乘客、车主、管理员读取及权限核对通过；12张业务表发布前后聚合指纹一致，17账号、76行程、57需求、39约定保留，座位账差异0。测试仅新建并注销临时会话，没有清表、重新导入演示数据或修改云端业务。

真机3de622fb已install -r覆盖原cn.hometown.ride.devicecheck，账号及服务地址DataStore逐字节一致，原管理员账号进入新版管理首页。APK SHA256：5717478be05ddf47eeca511920de4b22e6a67d91870492aa78980619df1de237。详见[三端收尾验收](ROLE_INTERACTION_AUDIT_2026-12-31.md)。
