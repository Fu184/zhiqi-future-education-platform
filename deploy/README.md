# 生产运行包

本目录由项目根目录的 `node scripts/package-production.mjs` 生成。它只包含可运行后端、已构建前端、配置示例、启动脚本和第三方许可，不包含测试账号、真实密钥、数据库、开发依赖或截图。不要用空数据目录覆盖已有数据库和素材。

1. 准备 JDK 17+、MySQL 8.0.16+、Nginx 和 HTTPS 域名。新建数据库及专用账号，权限包括 SELECT、INSERT、UPDATE、DELETE、CREATE、INDEX、REFERENCES。
2. 复制 `backend/.env.example` 为 `backend/.env`，填写数据库连接、密码及实际 HTTPS `PUBLIC_ORIGIN`。数据库远程连接应核实 TLS 证书配置。首次安装填写管理员手机号和强密码；已有管理员时可设置 `ADMIN_ENABLED=false`。配置文件仅允许运行账户读取。
3. Windows 运行 `powershell -File start.ps1`；Linux 运行 `sh start.sh`，或配置系统服务，工作目录保持为 backend。后端默认只监听 `127.0.0.1:3001`，健康检查 `/api/health`。
4. 按实际域名、证书和部署目录修改 `nginx.conf`，使用 `nginx -t` 检查后启用。静态文件指向 frontend，`/api` 代理到后端。不能只部署静态前端。
5. 打开 `https://你的域名/#/admin` 登录。首次在工作台导入初始草稿，核实后发布。生产包不会自动发布示例课程或商品。

验证码和 AI 未要求外部供应商：默认 `SMS_MODE=disabled` 关闭公开注册，管理员/校长/老师可按权限创建下级账号；已有账号用手机号、密码登录。所有内部新建和重置密码的账号，下次登录需先修改密码。AI 配置保持为空时显示未配置。

启用阿里云验证码注册时，在后端 `.env` 设置 `SMS_MODE=aliyun`、`ALIBABA_CLOUD_ACCESS_KEY_ID`、`ALIBABA_CLOUD_ACCESS_KEY_SECRET`、`SMS_ALIYUN_SIGN_NAME`、`SMS_ALIYUN_TEMPLATE_CODE` 和至少 32 字符的稳定 `SMS_SECRET`。签名不含括号，properties 文件内中文使用 Unicode 转义，环境变量可直接填中文。模板唯一变量名默认 `code`，可用 `SMS_ALIYUN_CODE_PARAMETER` 调整。RAM 用户需有 `dysms:SendSms` 权限，签名需完成运营商实名报备。使用官方 SDK，不自动重试发送；最终送达查看阿里云回执。详情见 [阿里云配置](../backend/README.md#阿里云短信)。

启用创蓝验证码注册时，在后端 `.env` 设置 `SMS_MODE=chuanglan`，填写 `SMS_CHUANGLAN_ACCOUNT`、`SMS_CHUANGLAN_PASSWORD`、`SMS_CHUANGLAN_TEMPLATE_ID` 及至少 32 字符的稳定 `SMS_SECRET`。模板第一个且唯一变量为验证码，有效期文案为 5 分钟；未关联签名时另填 `SMS_CHUANGLAN_SIGNATURE=【已审核签名】`。确保验证码账号有额度、服务器出口 IP 在允许名单内。详情见 [后端短信配置](../backend/README.md#手机号注册与真实短信)。

账号分为管理员、校长、老师、可学习用户、普通用户和政府账号。登录后自动进入对应工作台，账户页可查看权限范围。普通用户可下单提交人工购买凭证，管理员核实后开通全站学习；退款操作只记录已在原交易渠道完成的人工退款。

Python 标准库在浏览器隔离环境运行，运行文件随包提供，不依赖外部 CDN。`/python-runtime/` 必须保留 WASM/MJS MIME 类型及 CORS 响应头，其他 API 不开放跨域。积木支持移动、转向、文字、等待、有限重复和边缘反弹；三维编辑支持基础零件、参数修改、保存和 STL 导出。

数据备份：同时备份 MySQL 和 `MEDIA_DIRECTORY`（默认 backend/data/media）。新版本采用追加建表，首次升级前做好一致性备份；不要在运行期间删除数据库、素材或事务锁。公开资料、联系方式和课程资源需要运营方核实录入。
