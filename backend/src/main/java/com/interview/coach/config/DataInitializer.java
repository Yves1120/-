package com.interview.coach.config;

import com.interview.coach.entity.JobPosition;
import com.interview.coach.entity.User;
import com.interview.coach.mapper.JobPositionMapper;
import com.interview.coach.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements CommandLineRunner {

    private final UserMapper userMapper;
    private final JobPositionMapper jobPositionMapper;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbcTemplate;
    private final Environment environment;

    @Override
    public void run(String... args) throws Exception {
        initTables();
        runMigrations();
        initAdminUser();
        initJobPositions();
    }

    private void initTables() {
        try {
            jdbcTemplate.execute("""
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
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户表'
                """);
            
            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS `job_position` (
                  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '职位ID',
                  `name` VARCHAR(100) NOT NULL UNIQUE COMMENT '职位名称',
                  `category` VARCHAR(50) COMMENT '职位分类',
                  `description` TEXT COMMENT '职位描述',
                  `skills` TEXT COMMENT '技能要求',
                  `sort_order` INT DEFAULT 0 COMMENT '排序',
                  `status` INT DEFAULT 1 COMMENT '状态：0-禁用，1-启用',
                  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  `deleted` INT DEFAULT 0 COMMENT '逻辑删除：0-未删除，1-已删除',
                  INDEX idx_category (`category`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='职位表'
                """);
            
            jdbcTemplate.execute("""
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
                  INDEX idx_user_id (`user_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='简历表'
                """);
            
            jdbcTemplate.execute("""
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
                  `data_signature` VARCHAR(128) COMMENT '数据防篡改签名',
                  `start_time` DATETIME COMMENT '开始时间',
                  `end_time` DATETIME COMMENT '结束时间',
                  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  `deleted` INT DEFAULT 0 COMMENT '逻辑删除：0-未删除，1-已删除',
                  INDEX idx_user_id (`user_id`),
                  INDEX idx_session_status (`session_status`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='面试会话表'
                """);
            
            jdbcTemplate.execute("""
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
                  `data_signature` VARCHAR(128) COMMENT '数据防篡改签名',
                  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  `deleted` INT DEFAULT 0 COMMENT '逻辑删除：0-未删除，1-已删除',
                  INDEX idx_session_id (`session_id`),
                  INDEX idx_user_id (`user_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='面试记录表'
                """);

            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS `skill` (
                  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT 'Skill ID',
                  `name` VARCHAR(200) NOT NULL COMMENT '名称',
                  `description` TEXT COMMENT '描述',
                  `category` VARCHAR(100) COMMENT '分类',
                  `version` VARCHAR(50) COMMENT '版本号',
                  `status` VARCHAR(50) DEFAULT 'DRAFT' COMMENT '状态: DRAFT/REVIEWING/PUBLISHED/DEPRECATED',
                  `prompt_template` TEXT COMMENT '提示词模板',
                  `tags` VARCHAR(500) COMMENT '标签',
                  `created_by` BIGINT COMMENT '创建人ID',
                  `published_at` DATETIME COMMENT '发布时间',
                  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  `deleted` INT DEFAULT 0 COMMENT '逻辑删除',
                  INDEX idx_created_by (`created_by`),
                  INDEX idx_status (`status`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Skill表'
                """);

            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS `skill_version` (
                  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT 'ID',
                  `skill_id` BIGINT NOT NULL COMMENT 'Skill ID',
                  `version` VARCHAR(50) COMMENT '版本号',
                  `prompt_template` TEXT COMMENT '提示词模板',
                  `change_log` VARCHAR(500) COMMENT '变更日志',
                  `updated_by` BIGINT COMMENT '修改人',
                  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  `deleted` INT DEFAULT 0 COMMENT '逻辑删除',
                  INDEX idx_skill_id (`skill_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Skill版本表'
                """);

            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS `knowledge_article` (
                  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT 'ID',
                  `title` VARCHAR(500) NOT NULL COMMENT '标题',
                  `content` TEXT COMMENT '内容',
                  `tags` VARCHAR(500) COMMENT '标签',
                  `category` VARCHAR(100) COMMENT '分类',
                  `position` VARCHAR(200) COMMENT '岗位',
                  `difficulty` VARCHAR(50) COMMENT '难度',
                  `author_id` BIGINT COMMENT '作者ID',
                  `author_name` VARCHAR(100) COMMENT '作者名',
                  `team_id` BIGINT COMMENT '团队ID',
                  `status` VARCHAR(50) DEFAULT 'PUBLISHED' COMMENT '状态',
                  `version` INT DEFAULT 1 COMMENT '版本号',
                  `view_count` INT DEFAULT 0 COMMENT '浏览量',
                  `like_count` INT DEFAULT 0 COMMENT '点赞数',
                  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  `deleted` INT DEFAULT 0 COMMENT '逻辑删除',
                  INDEX idx_author_id (`author_id`),
                  INDEX idx_category (`category`),
                  FULLTEXT INDEX idx_content (`title`, `content`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='知识条目表'
                """);

            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS `audit_log` (
                  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT 'ID',
                  `user_id` BIGINT COMMENT '用户ID',
                  `username` VARCHAR(100) COMMENT '用户名',
                  `operation` VARCHAR(200) COMMENT '操作名称',
                  `target` VARCHAR(200) COMMENT '操作目标',
                  `detail` TEXT COMMENT '详情',
                  `result` VARCHAR(50) COMMENT '结果',
                  `client_ip` VARCHAR(50) COMMENT '客户端IP',
                  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  INDEX idx_user_id (`user_id`),
                  INDEX idx_operation (`operation`),
                  INDEX idx_create_time (`create_time`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='审计日志表'
                """);

            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS `token_usage` (
                  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT 'ID',
                  `user_id` BIGINT COMMENT '用户ID',
                  `model` VARCHAR(100) COMMENT '模型名称',
                  `purpose` VARCHAR(100) COMMENT '用途',
                  `prompt_tokens` INT COMMENT '输入Token数',
                  `completion_tokens` INT COMMENT '输出Token数',
                  `total_tokens` INT COMMENT '总Token数',
                  `cost_millis` BIGINT COMMENT '耗时(ms)',
                  `cache_hit` TINYINT(1) DEFAULT 0 COMMENT '是否命中缓存',
                  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  INDEX idx_user_id (`user_id`),
                  INDEX idx_create_time (`create_time`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Token消耗表'
                """);
            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS `wiki_page` (
                  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT 'Wiki页ID',
                  `page_type` VARCHAR(20) NOT NULL COMMENT '页类型: CONCEPT/QUESTION/SUMMARY/INDEX',
                  `title` VARCHAR(200) NOT NULL COMMENT '标题',
                  `content` TEXT COMMENT 'LLM生成的结构化正文',
                  `position` VARCHAR(100) COMMENT '职位方向',
                  `difficulty` VARCHAR(20) COMMENT '难度',
                  `tags` VARCHAR(500) COMMENT '标签',
                  `sources` VARCHAR(500) COMMENT '引用的原始article id，逗号分隔',
                  `source_hash` VARCHAR(64) COMMENT '源内容SHA256，增量缓存用',
                  `embedding` LONGTEXT COMMENT '向量，float逗号分隔',
                  `version` INT DEFAULT 1 COMMENT '版本号',
                  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  `deleted` INT DEFAULT 0 COMMENT '逻辑删除',
                  INDEX idx_page_type (`page_type`),
                  INDEX idx_position (`position`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Wiki页表'
                """);

            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS `wiki_link` (
                  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT 'ID',
                  `source_page_id` BIGINT NOT NULL COMMENT '源页ID',
                  `target_page_id` BIGINT NOT NULL COMMENT '目标页ID',
                  `link_type` VARCHAR(30) COMMENT '链类型: DIRECT/SOURCE_OVERLAP/CONCEPT_AFFINITY',
                  `weight` FLOAT DEFAULT 1.0 COMMENT '权重',
                  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  INDEX idx_source (`source_page_id`),
                  INDEX idx_target (`target_page_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Wiki互链表'
                """);

            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS `wiki_log` (
                  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT 'ID',
                  `operation` VARCHAR(20) COMMENT '操作: INGEST/QUERY/LINT',
                  `target_type` VARCHAR(20) COMMENT '目标类型',
                  `target_id` BIGINT COMMENT '目标ID',
                  `detail` TEXT COMMENT '详情',
                  `status` VARCHAR(20) COMMENT '状态: SUCCESS/SKIPPED/FAILED',
                  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  INDEX idx_operation (`operation`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Wiki操作日志表'
                """);

            log.info("已创建数据库表");
        } catch (Exception e) {
            log.error("创建表时发生错误", e);
        }
    }

    private void runMigrations() {
        try {
            addColumnIfNotExists("resume", "file_hash", "VARCHAR(64) COMMENT '文件MD5哈希' AFTER `file_type`");
            addColumnIfNotExists("interview_session", "data_signature", "VARCHAR(128) COMMENT '数据防篡改签名' AFTER `suggestions`");
            addColumnIfNotExists("interview_record", "data_signature", "VARCHAR(128) COMMENT '数据防篡改签名' AFTER `reference_answer`");
            log.info("数据库迁移检查完成");
        } catch (Exception e) {
            log.error("数据库迁移时发生错误", e);
        }
    }

    private void addColumnIfNotExists(String table, String column, String definition) {
        String checkSql = "SELECT COUNT(*) FROM information_schema.COLUMNS" +
                " WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?";
        Integer count = jdbcTemplate.queryForObject(checkSql, Integer.class, table, column);
        if (count == null || count == 0) {
            jdbcTemplate.execute("ALTER TABLE `" + table + "` ADD COLUMN `" + column + "` " + definition);
            log.info("已添加列 {}.{}", table, column);
        }
    }

    private void initAdminUser() {
        try {
            if (userMapper.selectCount(null) == 0) {
                User admin = new User();
                admin.setUsername("admin");
                String adminPassword = System.getenv("ADMIN_INIT_PASSWORD");
                if (adminPassword == null || adminPassword.isBlank()) {
                    boolean isLocal = Arrays.asList(environment.getActiveProfiles()).contains("local");
                    if (isLocal) {
                        // 仅本地开发 profile 允许默认密码
                        adminPassword = "123456";
                        log.warn("[初始化] 使用本地开发默认管理员密码（profile=local）。"
                                + "生产环境必须通过环境变量 ADMIN_INIT_PASSWORD 设置强密码");
                    } else {
                        // 生产环境未设置密码时生成随机密码，仅启动日志打印一次
                        adminPassword = java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 16);
                        log.warn("[初始化] 未设置 ADMIN_INIT_PASSWORD，已为 admin 生成随机密码"
                                + "（仅此一次打印，请立即保存并尽快修改）：{}", adminPassword);
                    }
                }
                admin.setPassword(passwordEncoder.encode(adminPassword));
                admin.setNickname("管理员");
                admin.setEmail("admin@interview.com");
                admin.setRole("ADMIN");
                admin.setStatus(1);
                userMapper.insert(admin);
                log.info("已初始化管理员用户: admin");
            }
        } catch (Exception e) {
            log.error("初始化管理员用户时发生错误", e);
        }
    }

    private void initJobPositions() {
        try {
            if (jobPositionMapper.selectCount(null) == 0) {
                List<JobPosition> positions = Arrays.asList(
                        createPosition("Java后端开发工程师", "后端", "负责Java后端服务的设计、开发与维护，参与系统架构设计", "Java,Spring Boot,MyBatis,MySQL,Redis,微服务", 1),
                        createPosition("前端开发工程师", "前端", "负责Web前端页面开发，与后端协作完成产品功能", "JavaScript,Vue,React,CSS,TypeScript,Webpack", 2),
                        createPosition("算法工程师", "算法", "负责机器学习、深度学习算法研究与落地", "Python,TensorFlow,PyTorch,机器学习,深度学习", 3),
                        createPosition("软件测试工程师", "测试", "负责软件质量保障，自动化测试框架搭建", "测试用例,自动化测试,Selenium,JMeter,性能测试", 4),
                        createPosition("运维工程师", "运维", "负责服务器运维、CI/CD流程搭建与维护", "Linux,Docker,Kubernetes,Jenkins,Nginx,Shell", 5),
                        createPosition("产品经理", "产品", "负责产品需求分析与产品规划", "需求分析,竞品分析,Axure,数据分析,项目管理", 6)
                );
                positions.forEach(jobPositionMapper::insert);
                log.info("已初始化面试岗位数据");
            }
        } catch (Exception e) {
            log.error("初始化岗位数据时发生错误", e);
        }
    }

    private JobPosition createPosition(String name, String category, String description, String skills, int sortOrder) {
        JobPosition position = new JobPosition();
        position.setName(name);
        position.setCategory(category);
        position.setDescription(description);
        position.setSkills(skills);
        position.setSortOrder(sortOrder);
        position.setStatus(1);
        return position;
    }
}
