
# 开发规范指南

为保证代码质量、可维护性、安全性与可扩展性，请在开发过程中严格遵循以下规范。

## 一、项目环境与配置

### 1.1 基本信息
- **项目名称**：AI Interview Coach (AI智能面试官平台)
- **开发作者**：22727
- **项目路径**：`D:\ATRAESOLO\AJavaAiWork`
- **操作系统**：Windows 11

### 1.2 技术栈要求
- **主框架**：Spring Boot 3.x
- **Java版本**：Java 17
- **构建工具**：Maven
- **父工程版本**：`spring-boot-starter-parent` (3.5.6)

### 1.3 核心依赖与版本
- **ORM框架**：MyBatis-Plus 3.5.6 (需注意 `mybatis-plus-spring-boot3-starter`)
- **API文档**：Knife4j 4.4.0 (OpenAPI 3, Jakarta)
- **工具库**：Hutool 5.8.27
- **Lombok**：1.18.42 (确保兼容性)
- **数据库驱动**：MySQL Connector (J)
- **安全与认证**：Spring Security + JWT (jjwt 0.12.5)
- **AI集成**：Dashscope (通义千问), DeepSeek
- **文件处理**：Apache PDFBox 3.0.1, Apache POI 5.2.5

### 1.4 目录结构
```text
AJavaAiWork
├── backend
│   ├── .feisuan
│   │   └── rules
│   ├── src
│   │   ├── main
│   │   │   ├── java
│   │   │   │   └── com
│   │   │   │       └── interview
│   │   │   │           └── coach
│   │   │   │               ├── common      # 公共组件
│   │   │   │               ├── config       # 配置类
│   │   │   │               ├── controller   # 控制器层
│   │   │   │               ├── dto          # 数据传输对象
│   │   │   │               ├── entity       # 数据库实体
│   │   │   │               ├── mapper       # MyBatis-Plus Mapper接口
│   │   │   │               ├── service      # 业务服务层
│   │   │   │               │   └── impl     # 服务实现类
│   │   │   │               └── util         # 工具类
│   │   │   └── resources
│   │   │       ├── db          # 数据库脚本
│   │   │       └── mapper      # MyBatis XML映射文件
│   │   └── test
│   │       └── java
│   │           └── com
│   │               └── interview
│   │                   └── coach
│   ├── pom.xml
│   └── application.yml
└── frontend
    └── src
        ├── api
        ├── router
        ├── store
        └── views
```

## 二、分层架构规范

| 层级        | 职责说明                         | 开发约束与注意事项                                               |
|-------------|----------------------------------|----------------------------------------------------------------|
| **Controller** | 处理 HTTP 请求与响应，定义 API 接口 | 不得直接访问数据库或调用 AI 服务；必须通过 Service 层调用 <br>使用 `@Valid` 校验请求参数 |
| **Service**    | 实现业务逻辑、事务管理与数据校验   | 必须通过 Mapper 层访问数据库；返回 DTO 而非 Entity（除非必要） <br>使用 `@Transactional` 管理事务 <br>需处理 AI 调用逻辑（如 Dashscope/DeepSeek） |
| **Mapper**     | 数据库访问与持久化操作             | 继承 `com.baomidou.mybatisplus.core.mapper.BaseMapper` <br>使用 XML 映射文件或注解 |
| **Entity**     | 映射数据库表结构                   | 不得直接返回给前端（需转换为 DTO）；包名统一为 `entity` <br>使用 `@TableName` 指定表名 |

### 接口与实现分离
- 所有业务逻辑通过接口定义（如 `UserService`），具体实现在接口所在包下的 `impl` 子包中（如 `UserServiceImpl`）。

## 三、安全与性能规范

### 输入校验
- 使用 `jakarta.validation.constraints.*` 注解（如 `@NotBlank`, `@Size` 等）。
- 禁止手动拼接 SQL 字符串，防止 SQL 注入攻击。
- **JWT 安全**：密钥需配置在环境变量中，严禁硬编码。

### 事务管理
- `@Transactional` 注解仅用于 **Service 层**方法。
- 避免在循环中频繁提交事务，影响性能。

## 四、代码风格规范

### 命名规范
| 类型       | 命名方式             | 示例                  |
|------------|----------------------|-----------------------|
| 类名       | UpperCamelCase       | `UserServiceImpl`     |
| 方法/变量  | lowerCamelCase       | `saveUser()`          |
| 常量       | UPPER_SNAKE_CASE     | `MAX_LOGIN_ATTEMPTS`  |

### 注释规范
- 所有类、方法、字段需添加 **Javadoc** 注释。
- **注释语言**：使用中文（用户第一语言）。

### 类型命名规范（阿里巴巴风格）
| 后缀 | 用途说明                     | 示例         |
|------|------------------------------|--------------|
| DTO  | 数据传输对象                 | `UserDTO`    |
| DO   | 数据库实体对象               | `UserDO`     |
| BO   | 业务逻辑封装对象             | `UserBO`     |
| VO   | 视图展示对象                 | `UserVO`     |
| Query| 查询参数封装对象             | `UserQuery`  |

### 实体类简化工具
- 使用 Lombok 注解替代手动编写 getter/setter/构造方法：
  - `@Data`
  - `@NoArgsConstructor`
  - `@AllArgsConstructor`

## 五、扩展性与日志规范

### 接口优先原则
- 所有业务逻辑通过接口定义，具体实现放在 `impl` 包中。

### 日志记录
- 使用 `@Slf4j` 注解代替 `System.out.println`
- 记录 AI 调用日志（API Key 不可见）。

## 六、编码原则总结

| 原则       | 说明                                       |
|------------|--------------------------------------------|
| **SOLID**  | 高内聚、低耦合，增强可维护性与可扩展性     |
| **DRY**    | 避免重复代码，提高复用性                   |
| **KISS**   | 保持代码简洁易懂                           |
| **YAGNI**  | 不实现当前不需要的功能                     |
| **OWASP**  | 防范常见安全漏洞，如 SQL 注入、XSS 等      |
