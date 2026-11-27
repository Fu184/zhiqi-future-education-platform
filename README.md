# 智启未来科技教育云平台

Vue 3 + Vite 前端，Spring Boot 3.5.6 + Spring Security + Spring JDBC + H2 / MySQL 后端。登录、分级用户、内容发布、素材、课程学习、教学批阅、作品审核、人工订单及运营统计均已接入后端。后台入口为 `http://localhost:5173/#/admin`，完整操作见 [后台使用指南](ADMIN_GUIDE.md)。

本机 MySQL 数据库、表和专用用户已经建立，实际连接配置位于 `backend/.env`。在 IDEA 使用“Spring Boot 后端”配置或在 backend 工作目录运行启动类，会自动连接 MySQL。默认管理员 `13800000000` / `DevAdmin123!`。短信注册支持阿里云和创蓝直连；真实模式需填写已审核签名/模板并确保账号有额度，缺少签名/模板时关闭公开注册。开发可选 console 测试验证码。

## 启动

后端需要 JDK 17 或更高版本。Maven Wrapper 已随项目提供，首次导入需下载依赖。前端使用 Node.js 和 npm。

1. 在 IDEA 打开项目根目录并加载根目录 `pom.xml` 为 Maven 项目，等待依赖导入。
2. 打开 `backend/src/main/java/com/zhiqi/platform/PlatformApplication.java`，点击 main 方法旁边的绿色运行按钮；也可选择共享运行配置“Spring Boot 后端”。建议工作目录设为 `backend`，共享配置已设置。社区版 IDEA 的普通 Java Application 运行方式即可，无需专属 Spring 插件。
3. 或者在终端启动后端：

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

4. 在另一个终端启动前端：

```powershell
cd frontend
npm install
npm run dev
```

访问 `http://localhost:5173/`。默认 dev 环境首次启动创建本地管理员：手机号 `13800000000`，密码 `DevAdmin123!`，登录后进入后台工作台。未配置 MySQL 时可直接使用 H2，无需复制 `.env`。后端健康检查：`http://127.0.0.1:3001/api/health`。

API 默认监听 `127.0.0.1:3001`，Vite 将 `/api` 转发到后端。H2 自动建表，持久化文件为工作目录下 `data/platform.mv.db`；使用共享配置或在 backend 启动时，位于 `backend/data/`。保持工作目录一致，避免读到不同数据库。可选复制 `backend/.env.example` 为 `.env` 或在 IDEA 设置环境变量，覆盖管理员、数据库和短信配置。创建后的账号不会随环境变量变更自动重置密码。

后端已移除 Node 服务与 npm 启动脚本，后端命令统一使用 Java/Maven。若以前自行生成过 SQLite 文件，需要单独迁移；Spring Boot 不会覆盖或读取这些旧文件。

MySQL 配置：先按后端说明创建数据库和专用账号，将 `backend/.env.example` 复制为 `.env` 并填写相同密码，选择 `spring.profiles.active=dev,mysql`。数据库配置和真实手机号短信注册步骤见 [backend/README.md](backend/README.md)。

## 用户体系

| 角色 | 创建方式 | 学习权限 | 管理范围 |
| --- | --- | --- | --- |
| 普通用户 ordinary | 手机短信验证自行注册 | 暂未开通 | 自己的账号 |
| 可学习用户 learner | 确认购买后开通，或老师在名额内创建 | 有 | 自己的账号 |
| 校长 principal | 管理员为购买机构创建 | 有 | 自己创建的老师，以及这些老师名下的学生 |
| 老师 teacher | 校长在名额内创建，或管理员指定所属校长 | 有 | 自己创建的学生 |
| 最大管理员 admin | 首次启动配置，或已有管理员创建 | 有 | 全部用户 |
| 政府账号 government | 管理员创建 | 独立统计入口 | 只读汇总数据，无用户明细与管理权限 |

管理员设置校长的老师名额和学校学生总名额；校长分配学生名额给老师，分配总量不能超过学校总名额。老师创建学生时消耗自己的名额。停用账号不释放名额，避免通过反复停用绕过限制。停用校长或老师会同时阻止其下级账号继续登录与访问。

政府账号登录后进入独立的 `/government` 页面，仅展示用户总量、启用账号数、角色分布和已确认购买记录数。其他门户页面会跳回该页面。

## 短信与购买

开发默认 `SMS_MODE=console`：界面显示测试验证码，**不会发送真实短信**。配置 `SMS_MODE=aliyun`、RAM AccessKey、已审核签名和模板 Code 可使用阿里云短信；签名需完成运营商报备，最终送达以回执为准。也支持 `SMS_MODE=chuanglan` 与 `SMS_MODE=webhook`。缺少签名/模板时保持公开注册关闭。配置细节见 [后端短信说明](backend/README.md#手机号注册与真实短信)。生产包默认 `SMS_MODE=disabled`，生产禁止测试验证码，现有账号及分级创建不受影响。

公开注册开放时必须验证短信。内部账号由有权限的上级创建，使用初始或重置密码登录后必须先修改密码。账户页支持姓名修改、权限说明、查看登录会话和退出其他登录。机构、管理、政府角色无法通过公开注册获取。

商城订单使用服务端价格快照。用户提交购买凭证，管理员线下核实后确认并开通学习权益；凭证全局唯一。退款操作仅记录已完成的人工退款，不转账或自动撤销角色。尚未接入支付供应商。AI 保留服务端 HTTPS 网关配置入口，未配置时明确提示不可用。

## 代码组织

前端的布局、路由页面、业务 composable、认证状态和服务端数据状态分别存放；页面名称与 URL 的完整对照见前端说明。后端按 Controller / Service / Repository 分层，用户 DTO 与数据库记录分开，列表支持服务端分页，配额事务按机构加锁。项目根目录 `.editorconfig` 统一编码和缩进规则。

内容草稿与发布版本分离；首次可在后台导入 43 条初始草稿，核实后逐条发布。个人作品、任务、学习进度和收藏保存到服务端，不读取旧浏览器演示缓存。素材目录须与数据库配套备份。

## 源码索引与验证

- [frontend/README.md](frontend/README.md)：每个页面的 URL、名称和源码文件。
- [backend/README.md](backend/README.md)：接口、配置、权限和部署说明。
- [REVIEW_REPORT.md](REVIEW_REPORT.md)：完成范围、六类角色、验证结果和清理状态。
- [H2 建表 SQL](backend/src/main/resources/schema.sql)、[MySQL 建表 SQL](backend/sql/schema-mysql.sql)及[数据库说明](backend/sql/README.md)。
- 后端检查：在 `backend` 运行 `.\mvnw.cmd verify`（已安装 Maven 时也可 `mvn verify`）。
- 前端构建：在 `frontend` 运行 `npm run build`。
- 可选浏览器检查：`frontend/scripts/browser-smoke.mjs`，使用内存数据库，不改动正式账号。

生产发布使用 HTTPS 同域代理 `/api`，配置 prod,mysql、实际 PUBLIC_ORIGIN 及管理员强密码。可关闭公开注册，不依赖验证码或 AI 服务。prod 拒绝开发密码，包括已有管理员的已知开发密码。构建后运行 `node scripts/package-production.mjs` 生成精简生产包，部署步骤见 [deploy/README.md](deploy/README.md)。GitHub Pages 无法独立提供后端功能。

生成目录清理：`scripts/clean-generated.ps1` 默认只预览，核对运行包校验和后列出固定清理范围；加 `-Apply` 才删除开发依赖、截图和编译产物。实际配置、数据库、上传素材和源码保留。

## Git 文件范围与推送

提交前运行 `node scripts/check-git-files.mjs`，提交后运行 `node scripts/check-git-files.mjs --committed`。新增源码需要 `git add -A`；仅使用 `git commit -am` 会遗漏未跟踪文件。完整提交范围、忽略规则和自动检查说明见 [GIT_GUIDE.md](GIT_GUIDE.md)。真实 `backend/.env`、数据库、运行依赖和构建输出保留在本机，不进入 Git；源码、SQL、依赖锁文件与 Maven Wrapper 必须提交。
