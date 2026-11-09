# 数据库 SQL

当前本机已配置 MySQL：数据库 `zhiqi_platform`，专用账号 `zhiqi_app`，连接 `127.0.0.1:3306`。连接密码保存在未提交版本控制的 `backend/.env`，运行时选择 `dev,mysql`。

[`schema-mysql.sql`](schema-mysql.sql) 与运行时 [`../src/main/resources/schema-mysql.sql`](../src/main/resources/schema-mysql.sql) 相同。当前共 18 张表，启动自动创建缺失的表，无需重复手工导入。脚本适用 MySQL 8.0.16+，使用 InnoDB 和 utf8mb4。

| 表 | 用途 |
| --- | --- |
| users | 六类用户、上下级关系及名额 |
| sessions | 登录会话摘要和有效期 |
| password_changes_required | 内部初始密码及重置密码的强制改密标记 |
| sms_codes | 验证码摘要、冷却和错误次数 |
| rate_limits | 注册、登录、改密码限流 |
| purchases | 购买确认凭证 |
| audit_logs | 账号操作记录 |
| operation_locks | 按机构、手机号和限流键的事务锁 |
| site_content | 内容草稿、发布快照及版本 |
| content_revisions | 内容历史版本 |
| media_assets | 素材元数据及访问范围，文件在独立目录 |
| platform_events | 内容、教学、审核和订单操作日志 |
| teaching_tasks | 教学任务及指定学生 |
| task_submissions | 作业提交、附件、评分及反馈 |
| learning_records | 章节完成状态与课程收藏 |
| student_works | 个人源码、作品及审核状态 |
| platform_orders | 商品价格快照、凭证及人工处理状态 |
| ai_usage | AI 调用状态与用量 |

管理员由 Spring Boot 初始化，SQL 不保存明文登录密码。更改结构时同步更新运行时和本目录的 MySQL 脚本。运行中的锁行不可手动删除。

H2 的备用建表脚本保留在 `src/main/resources/schema.sql`，供自动化测试及未配置 MySQL 的环境使用。旧 `backend/data/platform.mv.db` 保留为历史数据，不会被当前 MySQL 配置读取，也没有自动迁移。

`platform-tables-h2.sql` 为新增 10 张业务表的 H2 片段，已包含在完整运行时 schema 中。备份须同时包含数据库及 `MEDIA_DIRECTORY`（默认 backend/data/media）；先停止写入或使用一致性备份。建表不会自动导入或发布初始内容，管理员可在工作台导入草稿后检查发布。
