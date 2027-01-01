# 家乡顺风车 · 软件工程课程作业

原生 Android 应用，包含乘客、车主和管理员三端。项目重点是把现实出行协商中的多角色关系、报价意向、乘车约定及状态变化清晰建模，并保持不同页面的数据和操作一致。

## 下载与使用

**[下载 HometownSharedRide APK（Android 8.0及以上）](https://github.com/RRRmazing/HometownSharedRide/releases/download/v1.5.1/HometownSharedRide.apk)** · [版本发布页](https://github.com/RRRmazing/HometownSharedRide/releases/tag/v1.5.1)

### 安装包架构选择

| 安装包 | 适用设备 |
|---|---|
| [HometownSharedRide-arm64-v8a.apk](https://github.com/RRRmazing/HometownSharedRide/releases/download/v1.5.1/HometownSharedRide-arm64-v8a.apk) | **仅支持64位ARM安卓系统，不支持32位设备**；约56.96 MiB |
| [HometownSharedRide.apk](https://github.com/RRRmazing/HometownSharedRide/releases/download/v1.5.1/HometownSharedRide.apk) | 原双架构版，约80.07 MiB，保留`arm64-v8a`和`armeabi-v7a`兼容性 |

`arm64-v8a`是Android标准的64位ARM ABI名称；不是所有64位处理器都搭配64位安卓系统。两种包功能与演示隔离相同，同包名同签名，不能作为两个独立应用并排安装。

当前版本 **1.5.1-classroom**。发布名称：`HometownSharedRide`，下载文件名为 `HometownSharedRide.apk`。安装时允许所用浏览器或文件管理器安装未知来源应用即可；无需连接电脑或配置数据库。

除了本文，还可以观看作者提交的演示视频，完整了解APP使用方法。视频另随课程作业提供，未包含在本仓库中。

应用需要联网。免费云服务休眠后首次连接或首次建立副本可能稍慢，请稍候重试。定位和录音权限在使用对应功能时按需授权。它是课程演示作品，不是应用商店发行或真实运营服务。

### 演示账号

| 登录标签 | 角色 | 手机号 | 密码 |
|---|---|---|---|
| 乘客/车主 | 乘客小谢 | 13800000001 | hometown123 |
| 乘客/车主 | 车主盛开的花 | 13800000003 | hometown123 |
| 管理员 | 圈管理员 | 13800000009 | hometown123 |

登录页可以点击演示账号的“使用”填入，再登录。不要输入个人敏感资料或使用自己的日常密码。

### 每次安装的数据互不影响

- 每份安装第一次使用时，从固定母版生成自己的副本，起点包括小谢待确认意向、小梅同车生效订单和管理员待处理申请。
- **同一次安装内三端互通**：在一部手机上切换登录乘客、车主和管理员，可以演示双方协商与审核。
- **不同安装互不影响**：即使用同一组演示账号，A的确认、取消、消息或置顶不会影响B。
- 后续修改正常保存，退出登录、重启和升级不自动恢复母版。卸载或清除本应用数据会丢失本地安装身份，再装获得新副本。
- 只需要正常安装；不需要清理照片、文档、其他应用或手机共享文件。

公开云端不允许无安装标识的新登录／注册，避免公开演示账号进入原共享开发数据。请使用本页的作业提交版，普通开发APK不作为公开演示入口。现有开发会话及原数据不清空。

## 建议体验顺序

1. 登录车主，依次查看“找乘客、行程、对话、我的”。
2. 在行程查看出行计划、我的意向、乘客意向和有效订单；查看小谢意向与小梅订单。
3. 退出后登录乘客小谢，同意车主报价，再回车主查看订单、余座和入口文案变化。
4. 在对话按“指定行程”查看同车乘客，体验新消息、分类筛选和置顶。
5. 登录管理员查看待审核车主申请及社区管理。
6. 回到车主，在“我的”昵称右侧用蓝色按钮切换到同账号用户空间，再返回车主空间。

## 核心设计

需求、车主行程、乘车约定是独立对象。询问、长期意向和待确认申请不占座，双方约好后才计入座位；确认、取消与接替在服务端事务中同步需求和座位。

同一需求会在查找列表、意向、订单、对话等模块展示不同形态，并提供相互跳转入口。通过稳定业务ID、统一状态推导和完整快照，避免页面间各存一套互相矛盾的业务状态。这也是项目中关系复杂、耗时较多的部分。

普通账号可拥有独立乘客和车主角色空间；车主须经管理员核查，切换不移动原业务。管理员保持独立。熟人认证不构成现实担保。项目不处理支付、退款、评价或乘车之后的全流程运营。

## 技术与源码结构

- Android：Kotlin、Jetpack Compose、Material 3、Navigation、ViewModel、StateFlow、Repository、Retrofit/OkHttp、DataStore。
- 后端：FastAPI、SQLAlchemy 2、Alembic、PostgreSQL；SQLite仅用于可选本机快速测试。
- `app/`：原生客户端；`backend/`：接口、模型、迁移与测试；`scripts/`：构建和验收；`docs/`：设计及实际验证记录。

[软件设计](docs/DESIGN.md) · [角色空间](docs/ROLE_SPACES.md) · [课堂交付与安装隔离](docs/CLASSROOM_DELIVERY.md) · [实际验收记录](docs/ACCEPTANCE.md)

## 从源码构建

需要 Android Studio、JDK17兼容环境、Android SDK36和网络下载锁定依赖。项目提供Gradle Wrapper。

```powershell
./gradlew.bat :app:assembleClassroom
```

仅ARM64版执行 `./gradlew.bat :app:assembleClassroomArm64`，输出 `app/build/outputs/apk/classroomArm64/app-classroomArm64.apk`；该构建通过`abiFilters`只打包`arm64-v8a`原生库，不是事后删除APK文件。

双架构版输出：`app/build/outputs/apk/classroom/app-classroom.apk`。classroom构建关闭调试，使用安装隔离；普通debug/deviceCheck用于开发，不能当作独立演示交付版。

课堂包名沿用已配置地图授权的 `cn.hometown.ride.devicecheck`，并使用既有课堂签名配置，不代表应用商店生产签名。仓库不包含私钥；其他电脑会生成自己的调试签名，地图Key需重新授权实际包名及签名SHA1。

### 地图配置

公开仓库不提交地图Web服务Key、数据库口令或云端令牌。Android地图Key可通过环境变量 `AMAP_ANDROID_KEY` 或被Git忽略的 `local.properties` 中 `amap.android.key=你的Key` 配置；高德Key须匹配包名和签名。后端地点搜索使用环境变量 `AMAP_WEB_KEY`。Key类型不可混用。

### 本机后端

```powershell
python -m venv .venv
.venv/Scripts/python -m pip install -r backend/requirements.lock.txt
# 配置自己的PostgreSQL DATABASE_URL，再进入backend目录：
../.venv/Scripts/python -m alembic upgrade head
../.venv/Scripts/python -m app.seed
../.venv/Scripts/python -m uvicorn app.main:app --host 127.0.0.1 --port 8000
```

正式隔离演示还需先核对自己的种子数据，再从项目根目录执行 `python scripts/initialize_classroom_template.py --confirm-copy-from-public` 创建固定模板。模板已存在时拒绝覆盖。现有交付APK连接的云端已配置封存母版，老师体验无需自行部署。安装副本上限为500份；达到上限需维护，不自动删除现有副本。

### 测试

```powershell
# backend目录；只使用独立test_* PostgreSQL测试库，测试会清空该测试库的表。
../.venv/Scripts/python -m pytest tests -q
# 项目根目录
./gradlew.bat :app:assembleDebug :app:lintDebug :app:testDebugUnitTest
```

已执行完整PostgreSQL回归、安装隔离与并发场景、安卓检查，以及实际正式APK两次全新模拟器安装A/B验证。未进行生产级容量压测；详细数量、范围和结果见验收记录。

## 作者与AI分工

项目作者提供绝大部分角色行为与流程建模方案，以及大部分UI框架和细节调整方案，负责实际体验与验收。代码全部由AI完成，按作者记录，几乎全部由“gpt-6.1 Sol”完成，极小部分由“deepseek v4.1 flash 1224”完成。

项目选择“单人＋AI”合作的目的，是尝试把现实复杂活动中的关系、状态和权限清晰化、规范化，而不只是增加页面数量。源码公开供课程审阅，不代表对现实出行安全作担保。
