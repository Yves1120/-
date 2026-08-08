# AI 智能面试官平台

基于 **Spring Boot 3 + Vue 3 + LangChain4j** 的 AI 驱动智能面试平台，集成通义千问（DashScope）/ DeepSeek 大语言模型，支持简历解析、AI Agent 自主面试、动态难度调整、代码验证、面试评分与建议等完整面试流程。

## 功能特性

### 核心功能

| 模块 | 功能描述 |
|------|---------|
| **AI Agent 面试** | 基于 LangChain4j 的自主决策面试官，LLM 自主判断调用工具或直接回复，支持多轮连贯对话 |
| **SSE 流式响应** | 通过 `/message/stream` 实时推送 thinking/tool_call/answer_chunk 等事件，前端逐字渲染 |
| **RAG 检索增强** | 三阶段架构：LLM 查询改写 -> 多路召回（向量 + BM25 关键词 + 标签）-> 加权重排序 |
| **工具调用系统** | 6 个内置工具：知识库搜索、题库获取、难度调整、表现总结、代码验证、代码分析 |
| **动态难度调整** | 根据候选人答题表现实时升降难度（EASY / MEDIUM / HARD），逐级调整不跨级 |
| **简历驱动面试** | 上传 PDF/Word 简历后 AI 基于简历内容深度出题，覆盖技术栈验证、项目深挖、疑点追问 |
| **代码提交验证** | 支持在面试中提交代码，AI 进行语法检查和质量分析 |
| **评分防作弊** | 回答分类（answered/skipped/evading），"太简单/提高难度"等话术不计入有效回答，硬性分数上限 |
| **智能面试总结** | 结束面试后自动生成综合评分、优势分析、改进建议和学习方向推荐 |

### 知识增强

- **Wiki 知识图谱**：LLM 编译知识文章生成结构化 Wiki 页面，多路召回（向量 + BM25 + 图扩展）+ 加权融合检索
- **向量检索**：DashScope text-embedding-v3 向量化，余弦相似度匹配
- **LLM 查询改写**：口语化查询自动改写为专业检索关键词，提升召回准确率

### 辅助功能

- **用户系统**：注册/登录、JWT 认证、角色权限（USER / ADMIN）
- **简历管理**：PDF/Word 解析（Apache PDFBox + POI）、AI 简历分析与评分
- **岗位管理**：多职位分类，自定义技能要求
- **面试历史**：完整记录每轮问答、AI 反馈和评分
- **管理后台**：知识库管理、Skill 管理、审计日志、系统监控（缓存/内存/Token 统计）
- **数据安全**：HmacSHA256 数据签名防篡改、逻辑删除、操作审计

## 技术架构

```
┌─────────────────────────────────────────────────────┐
│                    浏览器 (Vue 3)                    │
│         Element Plus + Pinia + Vue Router           │
│         SSE EventSource 逐字流式渲染                │
└──────────────────────┬──────────────────────────────┘
                       │ HTTP / SSE (text/event-stream)
                       ▼
┌─────────────────────────────────────────────────────┐
│              Spring Boot 3.5.6 (Tomcat)              │
│  ┌──────────┐  ┌───────────┐  ┌──────────────────┐  │
│  │Security  │  │  Controller│  │ GlobalException  │  │
│  │ JWT Auth │  │ Async+SSE │  │ Handler           │  │
│  └────┬─────┘  └─────┬─────┘  └────────┬─────────┘  │
│       │               │                  │            │
│  ┌────▼──────────────▼──────────────────▼─────────┐  │
│  │              Service Layer                      │  │
│  │  ┌─────────┐  ┌──────────────┐  ┌───────────┐  │  │
│  │  │Interview│  │ Interview    │  │ Resume    │  │  │
│  │  │AgentSvc │  │ Service      │  │ Service   │  │  │
│  │  └────┬────┘  └──────┬───────┘  └─────┬─────┘  │  │
│  │       │              │                │          │  │
│  │  ┌────▼──────────────▼────────────────▼─────┐   │  │
│  │  │        Agent 工具层 (LangChain4j)        │   │  │
│  │  │  searchKnowledge │ adjustDifficulty      │   │  │
│  │  │  getQuestionBank │ verifyCode             │   │  │
│  │  │  getPerformanceSummary │ analyzeCode     │   │  │
│  │  └────────────────────┬─────────────────────┘   │  │
│  │                       │                         │  │
│  │  ┌────────────────────▼─────────────────────┐   │  │
│  │  │   多层防护 (缓存→熔断→重试→时间守卫→拒绝)  │   │  │
│  │  │   LlmResponseCache │ LlmCircuitBreaker    │   │  │
│  │  └────────────────────┬─────────────────────┘   │  │
│  │                       │                         │  │
│  │  ┌────────────────────▼─────────────────────┐   │  │
│  │  │       OpenAiChatModel (DashScope)        │   │  │
│  │  └────────────────────┬─────────────────────┘   │  │
│  │                       │                         │  │
│  │  ┌────────────────────▼─────────────────────┐   │  │
│  │  │    RAG / Wiki 知识检索层                 │   │  │
│  │  │  RagSearchService (查询改写+多路+Rerank) │   │  │
│  │  │  VectorSearchService (text-embedding-v3) │   │  │
│  │  │  WikiQueryService (向量+BM25+图扩展)     │   │  │
│  │  └──────────────────────────────────────────┘   │  │
│  └──────────────────────────────────────────────────┘  │
│                                                        │
├────┬─────────────────────────────────────────────────┤
│    │         Redis (List + Sorted Set)               │
│    │    聊天记忆存储 / 会话索引(LRU淘汰)              │
├────┼─────────────────────────────────────────────────┤
│    │              MySQL 8.x                          │
│    │  用户/简历/会话/记录/知识库/Wiki/审计日志 ...     │
└────┴─────────────────────────────────────────────────┘
```

## 技术栈

### 后端

| 技术 | 版本 | 用途 |
|------|------|------|
| Java (JDK) | 17 | 运行环境 |
| Spring Boot | 3.5.6 | 应用框架 |
| Spring Security + JWT | - | 认证鉴权 |
| MyBatis Plus | 3.5.6 | ORM / 数据访问 |
| LangChain4j | 1.0.0-beta2 | AI Agent / 工具调用框架 |
| Spring Data Redis | - | 聊天记忆持久化 |
| Guava | 33.0.0 | RateLimiter 限流 |
| Apache PDFBox | 3.0.1 | PDF 简历解析 |
| Apache POI | 5.2.5 | Word 文档解析 |
| Knife4j | 4.4.0 | API 文档 |
| Hutool | 5.8.27 | 工具库 |
| Lombok | 1.18.42 | 简化代码 |

### 前端

| 技术 | 版本 | 用途 |
|------|------|------|
| Vue | 3.4+ | 前端框架 |
| Vite | 5.4+ | 构建工具 |
| Element Plus | 2.5+ | UI 组件库 |
| Vue Router | 4.2+ | 路由管理 |
| Pinia | 2.1+ | 状态管理 |
| Axios | 1.6+ | HTTP 客户端 |

### 基础设施

| 组件 | 说明 |
|------|------|
| MySQL 8.x | 主数据库，存储用户/简历/会话/记录等 |
| Redis | Agent 面试聊天记忆存储（List）+ 会话 LRU 索引（Sorted Set） |
| DashScope API | 通义千问大模型（qwen-plus），支持 Function Calling |
| DeepSeek API（可选） | 备选大模型 |

## 并发与容错设计

### 多层防护机制

```
用户请求 → Tomcat(400线程) → RateLimiter限流 → agentExecutor独立线程池(50线程) → 异常兜底
```

| 层级 | 机制 | 配置 |
|------|------|------|
| **Tomcat 线程池** | 扩容至 400 线程，800 连接数 | `server.tomcat.threads.max=400` |
| **Guava 限流** | 每用户维度令牌桶限流 | 面试启动 2次/s，对话 3次/s |
| **Agent 独立线程池** | 异步执行 LLM 调用，不阻塞 Tomcat | core=10, max=50, queue=100 |
| **拒绝策略** | AbortPolicy 直接拒绝并返回"服务繁忙" | 线程池满时快速失败，不拖垮 Tomcat |
| **LLM 响应缓存** | SHA-256 key，10 分钟 TTL，上限 500 条 | 热点答案缓存，减少重复调用 |
| **熔断器** | 5 次失败 -> OPEN 30s -> HALF_OPEN -> 2 次成功 -> CLOSED | LlmCircuitBreaker，synchronized 原子状态切换 |
| **时间守卫** | 单轮对话超时 60s 自动 fallback | `maxDurationMs=60000` |
| **LLM 重试** | 瞬时错误（Connection reset/timeout）3 次重试 | 指数退避 1s/2s/3s |
| **异常分级兜底** | Redis 错误 / 超时 / 未知异常分别处理 | 友好提示，不影响其他用户 |

### 评分防作弊机制

| 分类 | 判定 | 处理 |
|------|------|------|
| **answered** | 给出实质性技术回答 | 正常评分 |
| **skipped** | 明确表示跳过 | 计入统计，影响有效回答率 |
| **evading** | "太简单/提高难度/换题"但无实质回答 | 不计有效回答，调用工具传 0-20 分 |

`capScoreByStats()` 硬性分数上限：
- 逃避 ≥ 2 次 -> 最高 30 分
- 逃避 ≥ 1 次且有效 ≤ 2 -> 最高 20 分
- 逃避 + 跳过 ≥ 有效 -> 最高 35 分

### Redis 聊天记忆设计

| 数据结构 | Key 模式 | 用途 |
|----------|---------|------|
| **List** | `agent:chat:{sessionId}` | 存储聊天消息（System/User/Ai/ToolResult），Lua 脚本智能裁剪 |
| **Sorted Set** | `agent:sessions` | 全局会话索引，score = 时间戳，LRU 淘汰最久未用会话（上限 500） |

消息序列化为 JSON，支持 4 种 LangChain4j 消息类型，TTL = 30 分钟不活跃自动过期。

## 页面路由

| 路径 | 页面 | 说明 |
|------|------|------|
| `/login` | 登录页 | 用户注册/登录 |
| `/dashboard` | 控制台 | 数据概览、快捷入口 |
| `/resume` | 简历管理 | 上传/查看/分析简历 |
| `/interview/start` | 开始面试 | 选择岗位/难度/简历，启动传统面试 |
| `/interview/:id` | 传统面试室 | 逐题问答模式 |
| `/agent-interview` | Agent 面试室 | AI Agent 自主面试（核心页面） |
| `/history` | 面试历史 | 历史会话列表 |
| `/history/:id` | 面试详情 | 单场面试完整回顾 |
| `/admin` | 管理后台 | 知识库/Skill/审计日志/系统监控（需 ADMIN 角色） |
| `/profile` | 个人中心 | 用户信息管理 |

## 快速开始

### 环境要求

- JDK 17+
- Node.js 18+
- Maven 3.6+
- MySQL 8.0+
- Redis 6.0+

### 1. 数据库初始化

```bash
mysql -u root -p < init.sql
```

### 2. 配置后端

编辑 `backend/src/main/resources/application.yml`：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/interview_coach
    username: root
    password: 你的密码
  data:
    redis:
      host: localhost
      port: 6379

ai:
  dashscope:
    api-key: 你的通义千问API密钥    # 从 https://dashscope.aliyun.com/ 获取
    model: qwen-plus                 # 或 qwen-turbo / qwen-max

jwt:
  secret: 生产环境请更换为强密钥
  expiration: 86400000               # Token 有效期（毫秒）
```

### 3. 启动后端

```bash
cd backend
mvn spring-boot:run
```

后端启动成功后访问：
- 应用地址：http://localhost:8081
- API 文档：http://localhost:8081/doc.html

### 4. 启动前端

```bash
cd frontend
npm install
npm run dev
```

前端启动后访问：http://localhost:5173

### 一键启动脚本

项目提供了 Windows 启动脚本：

- `启动后端服务器.bat` — 一键启动后端
- `start_backend.ps1` / `start_frontend.ps1` — PowerShell 启动脚本

## API 接口一览

### 认证模块 `/api/auth`

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/auth/register` | 用户注册 |
| POST | `/auth/login` | 用户登录 |

### Agent 面试模块 `/api/agent/interview`（核心）

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/interview/start` | 创建 Agent 面试会话，生成第一题 |
| POST | `/interview/message` | 发送消息，Agent 自主回复（异步） |
| POST | `/interview/message/stream` | 发送消息，SSE 流式推送（thinking/tool_call/answer_chunk/done） |
| POST | `/interview/code` | 提交代码，Agent 验证分析（异步） |
| GET | `/interview/history` | 获取会话历史消息 |
| POST | `/interview/finish` | 结束面试，生成总结报告（异步） |

### 传统面试模块 `/api/interview`

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/interview/start` | 开始传统面试 |
| GET | `/interview/session/{id}/question` | 获取下一题 |
| POST | `/interview/session/{id}/answer` | 提交答案 |
| POST | `/interview/session/{id}/finish` | 结束面试 |
| GET | `/interview/sessions` | 面试历史列表 |

### 其他模块

| 方法 | 路径前缀 | 说明 |
|------|---------|------|
| GET/POST | `/api/resume/*` | 简历上传/列表/AI 分析 |
| GET | `/api/position/list` | 岗位列表 |
| CRUD | `/api/knowledge/*` | 知识库管理 |
| CRUD | `/api/skill/*` | Skill 管理 |
| GET | `/api/audit/logs` | 审计日志查询 |
| GET | `/api/system/cache-stats` | 缓存统计 |
| GET | `/api/system/memory-stats` | 内存统计 |
| GET | `/api/system/token-stats` | Token 用量统计 |

## 项目结构

```
AJavaAiWork/
├── backend/                          # Spring Boot 后端
│   ├── src/main/java/com/interview/coach/
│   │   ├── agent/                    # ★ AI Agent 核心
│   │   │   ├── InterviewAgentService.java    # Agent 服务（工具循环）
│   │   │   ├── AgentInterviewController.java # Agent 面试 Controller（异步+SSE）
│   │   │   ├── AgentStreamEvent.java         # SSE 流式事件对象
│   │   │   ├── RedisChatMemory.java          # Redis 聊天记忆实现
│   │   │   ├── AgentConfig.java              # LLM 模型配置
│   │   │   ├── AgentThreadPoolConfig.java    # 独立线程池配置
│   │   │   ├── RagSearchService.java         # ★ RAG 三阶段检索（改写+多路+Rerank）
│   │   │   ├── VectorSearchService.java      # 向量搜索服务
│   │   │   ├── WikiCompilerService.java      # Wiki 编译（LLM 生成结构化页面）
│   │   │   ├── WikiEmbeddingService.java     # Wiki 向量化
│   │   │   ├── WikiQueryService.java         # Wiki 多路召回+图扩展
│   │   │   ├── LlmCircuitBreaker.java        # 熔断器
│   │   │   ├── LlmResponseCache.java         # LLM 响应缓存
│   │   │   ├── KnowledgeSearchTool.java      # 工具：知识库搜索
│   │   │   ├── DifficultyAdjustTool.java     # 工具：难度调整
│   │   │   └── CodeExecutionTool.java        # 工具：代码验证/分析
│   │   ├── annotation/               # 自定义注解
│   │   │   └── RateLimit.java               # 限流注解
│   │   ├── config/                    # 配置类
│   │   │   ├── SecurityConfig.java           # Spring Security + JWT
│   │   │   ├── JwtAuthenticationFilter.java  # JWT 过滤器
│   │   │   ├── RateLimitAspect.java          # Guava 限流切面
│   │   │   ├── GlobalExceptionHandler.java    # 全局异常处理
│   │   │   └── DataInitializer.java           # 初始化数据
│   │   ├── controller/                # 控制器
│   │   │   ├── AgentInterviewController.java # Agent 面试（异步）
│   │   │   ├── InterviewController.java      # 传统面试
│   │   │   ├── AuthController.java           # 认证
│   │   │   ├── ResumeController.java          # 简历
│   │   │   └── ...
│   │   ├── service/                   # 业务逻辑
│   │   │   ├── impl/
│   │   │   ├── ConversationSummarizer.java    # 对话摘要压缩
│   │   │   └── ...
│   │   ├── entity/                    # 数据实体
│   │   ├── mapper/                     # MyBatis Mapper
│   │   ├── util/                       # 工具类
│   │   │   ├── JwtUtil.java                  # JWT 工具
│   │   │   ├── DataSignatureUtil.java         # HmacSHA256 签名
│   │   │   └── FileParserUtil.java            # 文件解析
│   │   └── common/                     # 枚举/通用类
│   └── src/main/resources/
│       ├── application.yml           # 主配置文件
│       └── init.sql                   # 数据库初始化
├── frontend/                         # Vue 3 前端
│   ├── src/
│   │   ├── views/                    # 页面组件
│   │   │   ├── AgentInterviewRoom.vue       # ★ Agent 面试房间（核心页）
│   │   │   ├── InterviewRoom.vue            # 传统面试房间
│   │   │   ├── Dashboard.vue                # 控制台
│   │   │   ├── StartInterview.vue           # 开始面试
│   │   │   ├── History.vue                  # 面试历史
│   │   │   ├── InterviewDetail.vue          # 面试详情
│   │   │   ├── Resume.vue                   # 简历管理
│   │   │   ├── AdminPanel.vue               # 管理后台
│   │   │   ├── Login.vue                    # 登录
│   │   │   ├── UserProfile.vue              # 个人中心
│   │   │   └── Layout.vue                   # 布局框架
│   │   ├── api/index.js              # Axios 封装 + API 集合
│   │   ├── router/index.js            # 路由配置
│   │   └── store/index.js             # Pinia 状态管理
│   └── vite.config.js               # Vite 配置（代理到后端 8081）
├── init.sql                           # 数据库初始化脚本
├── README.md                          # 本文档
└── mindmap.html                       # 项目思维导图
```

## Agent 面试工作流程

```
用户选择岗位 + 难度 (+ 可选简历)
        │
        ▼
  startAgentInterview()
  ├─ 创建面试会话 (MySQL)
  ├─ 注册 Redis 聊天记忆
  ├─ 构建 System Prompt (含简历内容 + 难度规则 + 工具说明)
  └─ callWithTools(memory) ← 第一轮工具循环
        │
        ▼  进入工具调用循环 (最多 8 轮)
  ┌───────────────────────────────────────┐
  │  1. memory.messages() → 读 Redis 上下文 │
  │  2. openAiChatModel.chat() → 调 LLM     │
  │     ├─ 无 toolRequests → 直接回复用户    │
  │     └─ 有 toolRequests → 依次执行工具    │
  │  3. executeTool() → 调具体工具            │
  │  4. 结果写回 Redis → 下一轮迭代           │
  └───────────────────────────────────────┘
        │
        ▼
  用户发送回答 → chatInSession()
  ├─ 写入 UserMessage 到 Redis
  ├─ callWithTools(memory) → Agent 回复
  ├─ 保存问答记录到 MySQL
  └─ 更新对话摘要
        │
        ▼ (用户点击结束)
  finishAgentInterview()
  ├─ 统计答题数据（有效/跳过/提问/代码）
  ├─ generateSummaryDirectly() -> LLM 生成总结
  ├─ extractScore() -> 正则提取综合评分
  ├─ capScoreByStats() -> 根据数据修正评分
  └─ 清理会话资源 (Redis + 内存)
```

## RAG 检索增强流程

`searchKnowledge` / `getQuestionBank` 工具调用时触发，由 `RagSearchService` 执行：

```
原始查询 (如 "我想了解Java并发")
        │
        ▼  阶段一：查询改写
  rewriteQuery() -> LLM 改写为专业关键词
  (短查询≤4字 / 熔断开启时降级用原查询)
        │
        ▼  阶段二：多路召回 (各路独立，单路失败不影响其他)
  ┌──────────────────────────────────────────┐
  │ 路由1 向量召回：余弦相似度>0.25, Top20   │
  │ 路由2 关键词BM25：中文2-gram+英文分词, Top20 │
  │ 路由3 标签召回：职位/主题匹配, Top20      │
  └──────────────────────────────────────────┘
        │  按文档索引合并到 Map
        ▼  阶段三：重排序
  finalScore = 向量*0.4 + 关键词*0.35 + 标签*0.25
  多路命中加成：3路全中+15%, 2路+5%
  难度匹配加成：+10%
        │
        ▼  输出 Top 5
```

## SSE 流式响应

`/api/agent/interview/message/stream` 接口通过 `SseEmitter` 实时推送事件，前端 `EventSource` 逐字渲染：

| 事件 type | 说明 |
|-----------|------|
| `start` | 开始处理 |
| `thinking` | LLM 思考中 |
| `tool_call` | 调用工具（携带工具名） |
| `tool_result` | 工具返回结果 |
| `answer_chunk` | 答案分块（逐字推送） |
| `done` | 处理完成 |
| `error` | 发生错误 |

## 注意事项

1. **API 密钥**：需要申请通义千问 DashScope API Key（[https://dashscope.aliyun.com/](https://dashscope.aliyun.com/)），或使用 DeepSeek API
2. **Redis 必须运行**：Agent 面试的聊天记忆依赖 Redis，未启动 Redis 时 Agent 面试不可用
3. **简历格式**：支持 PDF 和 Word (.docx) 格式，文件大小限制 20MB
4. **生产环境部署**：
   - 务必修改 `jwt.secret` 为强随机密钥
   - 务必修改 `data-signature-secret` 为强随机密钥
   - 通过环境变量设置 `DB_PASSWORD` 和 `DASHSCOPE_API_KEY`
   - 建议配置 Redis 密码和持久化策略
5. **端口说明**：后端默认端口 **8081**（非默认 8080），前端开发服务器端口 **5173**

## License

MIT
