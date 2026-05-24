package com.interview.coach.config;

import com.interview.coach.entity.JobPosition;
import com.interview.coach.entity.User;
import com.interview.coach.mapper.JobPositionMapper;
import com.interview.coach.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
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

    @Override
    public void run(String... args) throws Exception {
        initTables();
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
                  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  `deleted` INT DEFAULT 0 COMMENT '逻辑删除：0-未删除，1-已删除',
                  INDEX idx_session_id (`session_id`),
                  INDEX idx_user_id (`user_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='面试记录表'
                """);
            log.info("已创建数据库表");
        } catch (Exception e) {
            log.error("创建表时发生错误", e);
        }
    }

    private void initAdminUser() {
        try {
            if (userMapper.selectCount(null) == 0) {
                User admin = new User();
                admin.setUsername("admin");
                admin.setPassword(passwordEncoder.encode("123456"));
                admin.setNickname("管理员");
                admin.setEmail("admin@interview.com");
                admin.setRole("ADMIN");
                admin.setStatus(1);
                userMapper.insert(admin);
                log.info("已初始化管理员用户: admin / 123456");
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
