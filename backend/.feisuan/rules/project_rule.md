
# 开发规范指南
为保证代码质量、可维护性、安全性与可扩展性，请在开发过程中严格遵循以下规范。

## 一、环境与基础配置

- **操作系统**：Windows 11
- **工作目录**：`D:\ATRAESOLO\backend`
- **核心框架**：Spring Boot 3.2.5
- **开发语言**：Java 17
- **构建工具**：Maven

## 二、项目目录结构

项目采用标准的 Maven 多模块（本例为单模块）目录结构，包名统一为 `com.interview.coach`。

```text
backend
└── src
    ├── main
    │   ├── java
    │   │   └── com
    │   │       └── interview
    │   │           └── coach
    │   │               ├── common          # 通用工具类、常量定义
    │   │               ├── config           # Spring 配置类
    │   │               ├── controller       # 控制器层
    │   │               ├── dto              # 数据传输对象
    │   │               ├── entity           # 数据库实体类
    │   │               ├── mapper           # MyBatis-Plus Mapper 接口
    │   │               ├── service          # 业务逻辑接口
    │   │               │   └── impl         # 业务逻辑实现类
    │   │               └── util             # 工具类
    │   └── resources
    │       └── mapper              # MyBatis XML 映射文件
    └── test
        └── java
            └── com
                └── interview
                    └── coach          # 单元测试代码
```

## 三、技术栈详解

### 3.1 依赖管理
- **持久层**：MyBatis-Plus 3.5.6 (使用 Spring Boot 3 Starter)
- **Web/API**：Spring Boot Starter Web
- **安全认证**：Spring Security + JWT (jjwt 0.12.5)
- **工具库**：Hutool 5.8.27
- **文档工具**：Knife4j 4.4.0 (OpenAPI 3)
- **数据校验**：Spring Boot Starter Validation (Jakarta)
- **文件处理**：Apache POI 5.2.5, Apache PDFBox 3.0.1
- **缓存**：Spring Data Redis
- **代码简化**：Lombok

### 3.2 数据库配置
- **数据库**：MySQL
- **驱动**：mysql-connector-j
- **MyBatis-Plus 配置**：
  - 开启驼峰命名转换 (`map-underscore-to-camel-case: true`)
  - 主键策略：自增 (`id-type: auto`)
  - 全局逻辑删除字段：`deleted` (0/1)
  - SQL 日志：开启 (`log-impl: org.apache.ibatis.logging.stdout.StdOutImpl`)

### 3.3 AI 集成配置
- **Provider**：支持 DashScope (阿里通义千问) 和 DeepSeek
- **配置项**：`application.yml` 中已配置 API Key 和模型参数

## 四、分层架构规范

| 层级        | 职责说明                         | 开发约束与注意事项                                               |
|-------------|----------------------------------|----------------------------------------------------------------|
| **Controller** | 处理 HTTP 请求与响应，定义 API 接口 | 不得直接访问数据库，必须通过 Service 层调用；使用 `@Valid` 进行参数校验 |
| **Service**    | 实现业务逻辑、事务管理与数据校验   | 必须通过 Mapper 层访问数据库；返回 DTO 而非 Entity（除非必要） |
| **Mapper**     | 数据库访问与持久化操作             | 继承 `BaseMapper`；在 `resources/mapper` 下编写 XML 映射文件       |
| **Entity**     | 映射数据库表结构                   | 不得直接返回给前端（需转换为 DTO）；包名统一为 `entity`           |

### 接口与实现分离
- 所有业务逻辑接口（如 `UserService`）与实现类（如 `UserServiceImpl`）需分离。
- 实现类需放在接口所在包下的 `impl` 子包中。

## 五、安全与性能规范

### 输入校验
- 使用 `@Valid` 与 Jakarta Validation 注解（如 `@NotBlank`, `@Size` 等）。
- 禁止手动拼接 SQL 字符串，防止 SQL 注入攻击。

### 事务管理
- `@Transactional` 注解仅用于 **Service 层**方法。
- 避免在循环中频繁提交事务，影响性能。

### JWT 认证
- Token 生成与验证需遵循配置文件中的 Secret 和 Expiration 策略。

## 六、代码风格规范

### 1. 命名规范
| 类型       | 命名方式             | 示例                  |
|------------|----------------------|-----------------------|
| 类名       | UpperCamelCase       | `UserServiceImpl`     |
| 方法/变量  | lowerCamelCase       | `saveUser()`          |
| 常量       | UPPER_SNAKE_CASE     | `MAX_LOGIN_ATTEMPTS`  |
| Mapper接口 | 以 Mapper 结尾       | `UserMapper`          |

### 2. 注释规范
- **作者标记**：所有类、方法、字段需添加 Javadoc 注释，并明确标注作者（如 `@author 22727`）。
- **语言**：注释内容请使用中文编写。

### 3. 类型命名规范（阿里巴巴风格）
| 后缀 | 用途说明                     | 示例         |
|------|------------------------------|--------------|
| DTO  | 数据传输对象                 | `UserDTO`    |
| DO   | 数据库实体对象               | `UserDO`     |
| BO   | 业务逻辑封装对象             | `UserBO`     |
| VO   | 视图展示对象                 | `UserVO`     |
| Query| 查询参数封装对象             | `UserQuery`  |

### 4. 实体类简化工具
- 使用 Lombok 注解替代手动编写 getter/setter/构造方法：
  - `@Data`
  - `@NoArgsConstructor`
  - `@AllArgsConstructor`

## 七、扩展性与日志规范

### 接口优先原则
- 所有业务逻辑通过接口定义，具体实现放在 `impl` 包中。

### 日志记录
- 使用 `@Slf4j` 注解代替 `System.out.println`。

### API 文档
- 使用 Knife4j 生成 API 文档。
- 配置文件中已开启中文支持 (`knife4j.setting.language: zh_cn`)。

## 八、编码原则总结

| 原则       | 说明                                       |
|------------|--------------------------------------------|
| **SOLID**  | 高内聚、低耦合，增强可维护性与可扩展性     |
| **DRY**    | 避免重复代码，提高复用性                   |
| **KISS**   | 保持代码简洁易懂                           |
| **YAGNI**  | 不实现当前不需要的功能                     |
| **OWASP**  | 防范常见安全漏洞，如 SQL 注入、XSS 等      |
