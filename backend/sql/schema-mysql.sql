-- 智启未来：MySQL 8.0.16+ / 8.4 建表脚本，选择目标数据库后执行。
-- Spring Boot mysql profile 自动建表；数据库和连接用户需先创建。
-- InnoDB 提供事务、外键和行锁；字符集 utf8mb4 支持中文和表情。
CREATE TABLE IF NOT EXISTS users (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    phone VARCHAR(11) NOT NULL UNIQUE,
    name VARCHAR(40) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(20) COLLATE utf8mb4_bin NOT NULL,
    parent_id BIGINT NULL,
    teacher_quota INT NOT NULL DEFAULT 0,
    student_quota INT NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT users_role_check CHECK (role IN ('ordinary','learner','principal','teacher','admin','government')),
    CONSTRAINT users_teacher_quota_check CHECK (teacher_quota >= 0),
    CONSTRAINT users_student_quota_check CHECK (student_quota >= 0),
    CONSTRAINT users_parent_fk FOREIGN KEY (parent_id) REFERENCES users(id),
    INDEX users_parent (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE IF NOT EXISTS sessions (
    token_hash VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
    user_id BIGINT NOT NULL,
    expires_at BIGINT NOT NULL,
    CONSTRAINT sessions_user_fk FOREIGN KEY (user_id) REFERENCES users(id),
    INDEX sessions_user (user_id), INDEX sessions_expiry (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE IF NOT EXISTS sms_codes (
    phone VARCHAR(11) PRIMARY KEY,
    code_hash VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    expires_at BIGINT NOT NULL,
    sent_at BIGINT NOT NULL,
    attempts INT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE IF NOT EXISTS rate_limits (
    rate_key VARCHAR(200) COLLATE utf8mb4_bin PRIMARY KEY,
    request_count INT NOT NULL,
    reset_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE IF NOT EXISTS purchases (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    purchase_reference VARCHAR(100) COLLATE utf8mb4_bin NOT NULL UNIQUE,
    confirmed_by BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT purchases_user_fk FOREIGN KEY (user_id) REFERENCES users(id),
    CONSTRAINT purchases_actor_fk FOREIGN KEY (confirmed_by) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE IF NOT EXISTS audit_logs (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    actor_id BIGINT NULL,
    action VARCHAR(50) NOT NULL,
    target_id BIGINT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT audit_actor_fk FOREIGN KEY (actor_id) REFERENCES users(id),
    CONSTRAINT audit_target_fk FOREIGN KEY (target_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE IF NOT EXISTS operation_locks (
    lock_key VARCHAR(240) COLLATE utf8mb4_bin PRIMARY KEY
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Additive platform modules. Existing users and purchases are preserved.
CREATE TABLE IF NOT EXISTS password_changes_required (
    user_id BIGINT PRIMARY KEY,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS site_content (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 kind VARCHAR(30) NOT NULL, slug VARCHAR(160) NOT NULL, title VARCHAR(200) NOT NULL,
 draft_data LONGTEXT NOT NULL, published_data LONGTEXT,
 version BIGINT NOT NULL DEFAULT 1, published_version BIGINT NOT NULL DEFAULT 0,
 live BOOLEAN NOT NULL DEFAULT FALSE, sort_order INT NOT NULL DEFAULT 0, published_sort_order INT NOT NULL DEFAULT 0,
 created_by BIGINT NOT NULL, updated_by BIGINT NOT NULL,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(kind,slug),
 FOREIGN KEY (created_by) REFERENCES users(id),
 FOREIGN KEY (updated_by) REFERENCES users(id),
 INDEX content_public (kind,live,published_sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE IF NOT EXISTS content_revisions (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 content_id BIGINT NOT NULL, version BIGINT NOT NULL,
 data_json LONGTEXT NOT NULL, actor_id BIGINT NOT NULL,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, UNIQUE(content_id,version),
 FOREIGN KEY (content_id) REFERENCES site_content(id),
 FOREIGN KEY (actor_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE IF NOT EXISTS media_assets (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 storage_key VARCHAR(80) NOT NULL UNIQUE, original_name VARCHAR(200) NOT NULL,
 mime_type VARCHAR(100) NOT NULL, byte_size BIGINT NOT NULL, visibility VARCHAR(20) NOT NULL,
 owner_id BIGINT NOT NULL, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY (owner_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE IF NOT EXISTS platform_events (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 actor_id BIGINT NOT NULL, action VARCHAR(50) NOT NULL,
 target_kind VARCHAR(30) NOT NULL, target_id BIGINT NOT NULL, detail VARCHAR(500) NOT NULL,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY (actor_id) REFERENCES users(id),
 INDEX events_time (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE IF NOT EXISTS teaching_tasks (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 owner_id BIGINT NOT NULL, course_id BIGINT,
 title VARCHAR(200) NOT NULL, description LONGTEXT NOT NULL, due_at VARCHAR(16) NOT NULL,
 active BOOLEAN NOT NULL DEFAULT TRUE, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY (owner_id) REFERENCES users(id),
 FOREIGN KEY (course_id) REFERENCES site_content(id),
 INDEX tasks_owner (owner_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE IF NOT EXISTS task_submissions (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 task_id BIGINT NOT NULL, student_id BIGINT NOT NULL,
 status VARCHAR(20) NOT NULL DEFAULT 'assigned', answer LONGTEXT, attachment_id BIGINT,
 score INT, feedback VARCHAR(2000), reviewed_by BIGINT, version BIGINT NOT NULL DEFAULT 1,
 submitted_at TIMESTAMP, reviewed_at TIMESTAMP, updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(task_id,student_id),
 FOREIGN KEY (task_id) REFERENCES teaching_tasks(id),
 FOREIGN KEY (student_id) REFERENCES users(id),
 FOREIGN KEY (attachment_id) REFERENCES media_assets(id),
 FOREIGN KEY (reviewed_by) REFERENCES users(id),
 INDEX submissions_student (student_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE IF NOT EXISTS learning_records (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 user_id BIGINT NOT NULL, course_id BIGINT NOT NULL,
 completed_json LONGTEXT NOT NULL, favorite BOOLEAN NOT NULL DEFAULT FALSE,
 updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, UNIQUE(user_id,course_id),
 FOREIGN KEY (user_id) REFERENCES users(id),
 FOREIGN KEY (course_id) REFERENCES site_content(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE IF NOT EXISTS student_works (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 owner_id BIGINT NOT NULL, title VARCHAR(200) NOT NULL,
 data_json LONGTEXT NOT NULL, status VARCHAR(20) NOT NULL DEFAULT 'pending',
 review_note VARCHAR(2000) NOT NULL DEFAULT '', recommended BOOLEAN NOT NULL DEFAULT FALSE,
 reviewed_by BIGINT, version BIGINT NOT NULL DEFAULT 1, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY (owner_id) REFERENCES users(id),
 FOREIGN KEY (reviewed_by) REFERENCES users(id),
 INDEX works_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE IF NOT EXISTS platform_orders (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 user_id BIGINT NOT NULL, product_id BIGINT NOT NULL,
 product_title VARCHAR(200) NOT NULL, amount_fen BIGINT NOT NULL,
 status VARCHAR(20) NOT NULL DEFAULT 'pending', reference_no VARCHAR(100),
 note VARCHAR(2000) NOT NULL DEFAULT '', confirmed_by BIGINT,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY (user_id) REFERENCES users(id),
 FOREIGN KEY (product_id) REFERENCES site_content(id),
 FOREIGN KEY (confirmed_by) REFERENCES users(id),
 INDEX orders_user (user_id),
 INDEX orders_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE IF NOT EXISTS ai_usage (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 user_id BIGINT NOT NULL, model_name VARCHAR(100) NOT NULL,
 status VARCHAR(20) NOT NULL, tokens_used BIGINT NOT NULL DEFAULT 0,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY (user_id) REFERENCES users(id),
 INDEX ai_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
