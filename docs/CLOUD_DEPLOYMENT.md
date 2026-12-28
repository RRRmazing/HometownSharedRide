# Render + Neon 测试部署

状态：已准备部署文件，尚未创建云资源、上传源码、迁移演示数据或切换手机地址。本地服务保留。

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

使用 Render 实际生成的 HTTPS 根地址，末尾带 `/`。客户端当前读取超时20秒，切换前需增加明确的服务唤醒流程；只重试健康检查，不自动重放发布、确认、取消等写请求。手机手工验证应分别使用校园网和移动网络，再拔 USB、关闭本地后端验证云端独立运行。

Render 免费实例15分钟无访问会休眠，唤醒约一分钟；Neon 免费计算也会闲置暂停。免费额度不是可用性承诺。新环境上线前以平台显示的最新额度和实际连接结果为准。

参考：[Render FastAPI](https://render.com/docs/deploy-fastapi)、[Blueprint](https://render.com/docs/blueprint-spec)、[Neon SQLAlchemy](https://neon.com/docs/guides/sqlalchemy)。
