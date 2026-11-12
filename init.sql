-- ============================================
-- AI智能面试官平台 数据库初始化脚本
-- ============================================

CREATE DATABASE IF NOT EXISTS interview_coach DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE interview_coach;

-- 用户表
CREATE TABLE IF NOT EXISTS `user` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '用户ID',
  `username` VARCHAR(50) NOT NULL UNIQUE COMMENT '用户名',
  `password` VARCHAR(255) NOT NULL COMMENT '密码',
  `email` VARCHAR(100) COMMENT '邮箱',
  `phone` VARCHAR(20) COMMENT '手机号',
  `avatar` VARCHAR(255) COMMENT '头像',
  `nickname` VARCHAR(50) COMMENT '昵称',
  `role` VARCHAR(20) DEFAULT 'USER' COMMENT '角色',
  `status` INT DEFAULT 1 COMMENT '状态：0-禁用，1-启用',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` INT DEFAULT 0 COMMENT '逻辑删除：0-未删除，1-已删除',
  INDEX idx_username (`username`),
  INDEX idx_email (`email`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户表';

-- 职位表
CREATE TABLE IF NOT EXISTS `job_position` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '职位ID',
  `name` VARCHAR(100) NOT NULL COMMENT '职位名称',
  `category` VARCHAR(50) COMMENT '职位分类',
  `description` TEXT COMMENT '职位描述',
  `skills` TEXT COMMENT '技能要求',
  `sort_order` INT DEFAULT 0 COMMENT '排序',
  `status` INT DEFAULT 1 COMMENT '状态：0-禁用，1-启用',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` INT DEFAULT 0 COMMENT '逻辑删除：0-未删除，1-已删除',
  INDEX idx_category (`category`),
  INDEX idx_name (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='职位表';

-- 简历表
CREATE TABLE IF NOT EXISTS `resume` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '简历ID',
  `user_id` BIGINT NOT NULL COMMENT '用户ID',
  `file_name` VARCHAR(255) COMMENT '文件名',
  `file_path` VARCHAR(255) COMMENT '文件路径',
  `file_size` BIGINT COMMENT '文件大小',
  `file_type` VARCHAR(20) COMMENT '文件类型',
  `file_hash` VARCHAR(64) COMMENT '文件MD5哈希',
  `parsed_content` TEXT COMMENT '解析后的内容',
  `ai_analysis` TEXT COMMENT 'AI分析结果',
  `score` INT COMMENT '简历评分',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` INT DEFAULT 0 COMMENT '逻辑删除：0-未删除，1-已删除',
  INDEX idx_user_id (`user_id`),
  INDEX idx_file_hash (`user_id`, `file_hash`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='简历表';

-- 面试会话表
CREATE TABLE IF NOT EXISTS `interview_session` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '会话ID',
  `user_id` BIGINT NOT NULL COMMENT '用户ID',
  `resume_id` BIGINT COMMENT '简历ID',
  `position_id` BIGINT COMMENT '职位ID',
  `position_name` VARCHAR(100) COMMENT '岗位名称',
  `difficulty` VARCHAR(20) DEFAULT 'MEDIUM' COMMENT '难度: EASY/MEDIUM/HARD',
  `session_status` VARCHAR(20) DEFAULT 'IN_PROGRESS' COMMENT '状态: IN_PROGRESS/COMPLETED/ABANDONED',
  `total_score` INT COMMENT '综合评分',
  `summary` TEXT COMMENT '面试总结',
  `suggestions` TEXT COMMENT '改进建议',
  `data_signature` VARCHAR(255) COMMENT '数据签名',
  `start_time` DATETIME COMMENT '开始时间',
  `end_time` DATETIME COMMENT '结束时间',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` INT DEFAULT 0 COMMENT '逻辑删除：0-未删除，1-已删除',
  INDEX idx_user_id (`user_id`),
  INDEX idx_session_status (`session_status`),
  INDEX idx_user_status (`user_id`, `session_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='面试会话表';

-- 面试记录表
CREATE TABLE IF NOT EXISTS `interview_record` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '记录ID',
  `session_id` BIGINT NOT NULL COMMENT '会话ID',
  `user_id` BIGINT NOT NULL COMMENT '用户ID',
  `question_number` INT NOT NULL COMMENT '第几题',
  `question` TEXT NOT NULL COMMENT '面试问题',
  `user_answer` TEXT COMMENT '用户回答',
  `ai_feedback` TEXT COMMENT 'AI反馈',
  `score` INT COMMENT '得分',
  `reference_answer` TEXT COMMENT '参考答案',
  `data_signature` VARCHAR(255) COMMENT '数据签名',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` INT DEFAULT 0 COMMENT '逻辑删除：0-未删除，1-已删除',
  INDEX idx_session_id (`session_id`),
  INDEX idx_user_id (`user_id`),
  INDEX idx_session_question (`session_id`, `question_number`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='面试记录表';

-- Skill技能表
CREATE TABLE IF NOT EXISTS `skill` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT 'Skill ID',
  `name` VARCHAR(100) NOT NULL COMMENT '名称',
  `category` VARCHAR(50) COMMENT '分类',
  `tags` VARCHAR(255) COMMENT '标签',
  `description` TEXT COMMENT '描述',
  `prompt_template` TEXT COMMENT '提示词模板',
  `version` VARCHAR(20) DEFAULT 'v1.0.0' COMMENT '版本号',
  `status` VARCHAR(20) DEFAULT 'DRAFT' COMMENT '状态: DRAFT/REVIEWING/PUBLISHED/DEPRECATED',
  `created_by` BIGINT COMMENT '创建者用户ID',
  `published_at` DATETIME COMMENT '发布时间',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_status (`status`),
  INDEX idx_category (`category`),
  INDEX idx_created_by (`created_by`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Skill技能表';

-- Skill版本表
CREATE TABLE IF NOT EXISTS `skill_version` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '版本ID',
  `skill_id` BIGINT NOT NULL COMMENT 'Skill ID',
  `version` VARCHAR(20) NOT NULL COMMENT '版本号',
  `prompt_template` TEXT COMMENT '提示词模板',
  `change_log` VARCHAR(500) COMMENT '变更日志',
  `updated_by` BIGINT COMMENT '更新者用户ID',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_skill_id (`skill_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Skill版本表';

-- 知识库文章表
CREATE TABLE IF NOT EXISTS `knowledge_article` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '文章ID',
  `title` VARCHAR(200) NOT NULL COMMENT '标题',
  `content` TEXT COMMENT '内容',
  `category` VARCHAR(50) COMMENT '分类',
  `position` VARCHAR(100) COMMENT '岗位',
  `difficulty` VARCHAR(20) COMMENT '难度: easy/medium/hard',
  `tags` VARCHAR(255) COMMENT '标签',
  `like_count` INT DEFAULT 0 COMMENT '点赞数',
  `author_name` VARCHAR(50) COMMENT '作者名',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` INT DEFAULT 0 COMMENT '逻辑删除',
  INDEX idx_position_difficulty (`position`, `difficulty`),
  INDEX idx_category (`category`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='知识库文章表';

-- 审计日志表
CREATE TABLE IF NOT EXISTS `audit_log` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '日志ID',
  `user_id` BIGINT COMMENT '用户ID',
  `username` VARCHAR(50) COMMENT '用户名',
  `operation` VARCHAR(200) COMMENT '操作描述',
  `target` VARCHAR(200) COMMENT '操作目标',
  `result` VARCHAR(20) COMMENT '结果: SUCCESS/ERROR',
  `client_ip` VARCHAR(50) COMMENT '客户端IP',
  `http_method` VARCHAR(10) COMMENT 'HTTP方法: GET/POST/PUT/DELETE',
  `request_uri` VARCHAR(255) COMMENT '请求路径',
  `elapsed_ms` INT COMMENT '请求耗时(毫秒)',
  `request_params` VARCHAR(1000) COMMENT '请求参数JSON(敏感字段脱敏、超长截断)',
  `detail` TEXT COMMENT '补充信息',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_user_id (`user_id`),
  INDEX idx_create_time (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='审计日志表';

-- 登录日志表
CREATE TABLE IF NOT EXISTS `login_log` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '日志ID',
  `user_id` BIGINT COMMENT '用户ID(用户名不存在时为空)',
  `username` VARCHAR(50) COMMENT '尝试登录的用户名',
  `ip` VARCHAR(64) COMMENT '客户端IP',
  `user_agent` VARCHAR(255) COMMENT 'User-Agent',
  `result` VARCHAR(10) COMMENT '结果: SUCCESS/FAILURE',
  `message` VARCHAR(255) COMMENT '说明(失败原因等)',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_username (`username`),
  INDEX idx_create_time (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='登录日志表';

-- Token使用统计表
CREATE TABLE IF NOT EXISTS `token_usage` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '记录ID',
  `user_id` BIGINT COMMENT '用户ID',
  `model` VARCHAR(50) COMMENT '模型名称',
  `prompt_tokens` INT DEFAULT 0 COMMENT '输入Token数',
  `completion_tokens` INT DEFAULT 0 COMMENT '输出Token数',
  `total_tokens` INT DEFAULT 0 COMMENT '总Token数',
  `cost` DECIMAL(10,6) COMMENT '费用',
  `purpose` VARCHAR(100) COMMENT '用途',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_user_id (`user_id`),
  INDEX idx_create_time (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Token使用统计表';

-- ============================================
-- 初始化数据：预设面试岗位
-- ============================================
INSERT IGNORE INTO `job_position` (`name`, `category`, `description`, `skills`, `sort_order`) VALUES
('Java后端开发工程师', '后端', '负责Java后端服务的设计、开发与维护，参与系统架构设计', '["Java", "Spring Boot", "MyBatis", "MySQL", "Redis", "微服务"]', 1),
('前端开发工程师', '前端', '负责Web前端页面开发，与后端协作完成产品功能', '["JavaScript", "Vue", "React", "CSS", "TypeScript", "Webpack"]', 2),
('算法工程师', '算法', '负责机器学习、深度学习算法研究与落地', '["Python", "TensorFlow", "PyTorch", "机器学习", "深度学习"]', 3),
('软件测试工程师', '测试', '负责软件质量保障，自动化测试框架搭建', '["测试用例", "自动化测试", "Selenium", "JMeter", "性能测试"]', 4),
('运维工程师', '运维', '负责服务器运维、CI/CD流程搭建与维护', '["Linux", "Docker", "Kubernetes", "Jenkins", "Nginx", "Shell"]', 5),
('产品经理', '产品', '负责产品需求分析与产品规划', '["需求分析", "竞品分析", "Axure", "数据分析", "项目管理"]', 6);

-- 插入一个测试用户 (密码: 123456)
INSERT IGNORE INTO `user` (`username`, `password`, `nickname`, `email`, `role`) VALUES
('admin', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJOh8m8lE9lBOsl7iAt6Z5EHsM8lE9lBOsl7i', '管理员', 'admin@interview.com', 'ADMIN');
