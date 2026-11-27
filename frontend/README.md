# 智启未来 · 前端

Vue 3 + Vite + Vue Router。运行 `npm ci`、`npm run dev`，构建 `npm run build`。后端默认 `127.0.0.1:3001`，开发代理见 `vite.config.js`。格式化运行 `npm run format`，检查运行 `npm run format:check`。

后台入口：`http://localhost:5173/#/admin`。内容发布、素材、教学、作品审核、人工订单及 AI 配置说明见 [后台使用指南](../ADMIN_GUIDE.md)。

## 页面源码索引

路由集中在 `src/router/index.js`，实际 URL 使用 hash。

六类角色由 `/api/auth/options` 返回统一权限说明，登录后自动进入对应入口。内部初始/重置密码须先更改，账户页支持姓名、密码、登录会话与权限查看。生产环境可关闭注册，账号登录无需验证码。

| 路径 | 页面源码（src/pages/） |
| --- | --- |
| / | HomePage.vue |
| /news、/courses | NewsPage.vue、CoursesPage.vue |
| /learn/:id | LearningPage.vue |
| /learning | LearningCenterPage.vue（学习进度、收藏及个人快捷入口） |
| /tasks、/assignments | LearningTasksPage.vue |
| /create、/my-works、/works | CreatePage.vue、MyWorksPage.vue、WorksPage.vue |
| /shop、/orders | ShopPage.vue、OrdersPage.vue |
| /assistant | AssistantPage.vue |
| /organization | OrganizationPage.vue |
| /admin | admin/AdminDashboardPage.vue |
| /admin/content/:kind | admin/AdminContentPage.vue |
| /admin/content/:kind/:id | admin/AdminEditorPage.vue（id=new 为新建） |
| /admin/media | admin/AdminMediaPage.vue |
| /admin/teaching | admin/AdminTeachingPage.vue |
| /admin/users、/users | UserManagementPage.vue |
| /admin/works、/admin/orders、/admin/progress、/admin/events、/admin/ai | admin/AdminRecordsPage.vue |
| /government | GovernmentDashboardPage.vue |
| /account、/login | AccountPage.vue、LoginPage.vue |
| 五个中心及其细分专题 | TopicPage.vue |
| /faculty、/course-intro、/join | FacultyPage.vue、CourseIntroPage.vue、JoinPage.vue |
| /about、/contact | AboutPage.vue、ContactPage.vue |
| /privacy、/site-notice | SiteInformationPage.vue |
| 未匹配路径 | NotFoundPage.vue（可显示已发布独立页面） |

公开介绍页面优先展示对应路径的已发布 CMS 页面；首页栏目可在后台调整顺序和显示状态。政府账号仅访问统计与自身账户设置。老师、校长进入教学工作台，完整运营后台仅管理员可用。

## 状态与组件

| 文件 | 用途 |
| --- | --- |
| src/App.vue | 选择门户/后台布局，组装页面和全局通知 |
| src/layouts/PortalLayout.vue、AdminLayout.vue | 门户导航与后台导航 |
| src/components/admin/ | 分页、确认操作、素材选择、预览和机构关联组件 |
| src/components/PublishedPage.vue | 已发布独立页面 |
| src/stores/auth.js、src/services/auth.js | 会话恢复、角色入口和退出；不在浏览器保存令牌 |
| src/stores/platform.js | 服务端公开内容与当前用户数据，切换用户清理个人状态 |
| src/stores/demo.js | 旧调用兼容接口，实际转发服务端状态，不保存演示业务数据 |
| src/data.js | 已发布课程的兼容导出 |
| src/services/api.js、upload.js、status.js | JSON 请求、文件上传及状态展示 |
| src/composables/ | 新闻筛选、课程、创作、作品、AI 和用户管理逻辑 |
| src/config/portal.js、site.js | 导航、分类及网站信息；已发布设置可更新公开资料 |
| src/data/homeSections.js、topicContent.js | 初始栏目和未发布时的专题指引 |
| src/style.css、src/styles/account.css、src/styles/admin.css | 门户、账户与后台样式 |
| img/ | 按品牌、轮播、资讯、课程、产品、赛事、教师和摄影分类的素材，详见 img/README.md |

个人作品、章节进度、收藏、任务和订单保存到后端。旧浏览器演示缓存不作为业务数据来源。公开课程介绍不包含受保护正文/附件，公开作品不包含源码；路由与服务端分别校验权限。

用户列表服务端分页和搜索，上级候选单独加载。公共页会话可缓存 30 秒，进入受保护页面重新验证；网络错误保留身份并阻止新的受保护导航，401 才清空身份。密码至少 8 字符且 UTF-8 不超过 72 字节。

## 浏览器检查

创作功能由 `src/services/blocks.js`、`src/components/creator/PythonRunner.vue`、`CadEditor.vue` 实现。Python 在不含同源权限的 iframe 和模块 Worker 内运行，支持标准库；`scripts/python-runtime.mjs` 在开发时提供、构建时打包本地 Pyodide 运行文件。STL 导出使用 Three.js，编辑器按需加载。

`scripts/admin-smoke.mjs` 临时启动 Spring Boot JAR 与 Vite，使用隔离 H2 和素材目录，覆盖内容发布、素材、分级用户、教学、学习、作品审核、人工订单、政府隔离以及桌面/手机布局。`scripts/browser-smoke.mjs` 为兼容入口。

先在 backend 打包；需 Java、Playwright 和 Edge/Chromium。可用 `PLAYWRIGHT_MODULE`、`BROWSER_EXECUTABLE` 指定已有安装，然后在 frontend 运行：

```powershell
node scripts/admin-smoke.mjs
```

验证实际构建产物时，先 `npm run build`，设置 `SMOKE_STATIC_DIRECTORY=dist` 后运行同一脚本。`node scripts/production-smoke.mjs` 单独验证 prod 配置、关闭注册、安全 Cookie、初始密码和来源校验。`node --test scripts/creator.test.mjs` 检查积木执行边界。

清理依赖后可用 `npm ci` 恢复。根目录运行 `node scripts/preview-production.mjs` 可预览已生成的 production 前端并转发本机 3001 后端，仅监听回环地址；正式部署使用生产包内 Nginx 配置。

截图保存在项目根目录 `artifacts/browser/`，依赖和截图不进入 Git。

## 公开信息与素材

后台“网站设置”维护已核实的运营、联系和备案资料。前端 `.env.local` 的 `VITE_` 字段仅用于公开信息的备用值，所有值都会进入构建，不能填写密钥。AI 令牌只放后端配置。

页面静态图片按用途分类保存在 `img/`。首页使用裁切透明留白并压缩后的 WebP，原图按英文语义名称保存在 `img/originals/`；旧摄影素材归入 `img/photography/` 和 `img/banners/archive/`。首页素材入口为 `src/data/homeAssets.js`，目录和命名说明见 `img/README.md`，对应原始文件见 `img/asset-manifest.json`。在项目根目录执行 `python scripts/prepare-home-assets.py` 可重新生成首页图片，执行 `python scripts/optimize-portal-images.py` 可重新生成旧摄影 WebP。上传文件位于后端素材目录，需与数据库共同备份。

数据库结构及用途见 [SQL 说明](../backend/sql/README.md)。
