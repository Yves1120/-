# 管理员与普通用户登录、布局及后台实施规范

> 文档用途：本文件是给 AI 编码代理执行的实施规范，不是泛泛的产品建议。
>
> 执行原则：先读取现有代码，再按本文件实施；不得因为实现方便而拆分项目、重复开发登录系统或修改无关业务。

## 1. 任务目标

在当前项目基础上完善管理员与普通用户的登录后体验和权限边界。

最终必须满足：

1. 管理员和普通用户继续共用同一个登录页面。
2. 管理员和普通用户继续共用同一套认证接口。
3. 不新建管理员项目。
4. 不新建独立的管理员登录页面。
5. 管理员登录后默认进入管理员管理概览。
6. 管理员仍然可以访问普通用户功能，用于测试完整业务流程。
7. 管理员功能和普通用户功能在菜单中分组显示。
8. 普通用户不能访问管理员页面和管理员接口。
9. 管理员可以在管理后台和用户端之间切换。
10. 原有普通用户业务必须继续可用。

## 2. 术语和执行级别

文档中的关键词含义如下：

- `MUST`：必须完成，不得省略。
- `MUST NOT`：禁止执行。
- `SHOULD`：在不破坏现有业务的前提下应当完成。
- `MAY`：可选功能，当前任务不得因为它阻塞。

如果现有代码与本文件冲突：

1. 优先保持数据库和已有业务数据兼容。
2. 优先保持普通用户的已有功能可用。
3. 对权限和安全要求，必须以本文件为准进行修复。
4. 不得为了实现本任务删除已有功能。

## 3. 当前项目基线

执行前必须先读取以下文件和相关依赖代码：

```text
frontend/src/router/index.js
frontend/src/store/index.js
frontend/src/views/Login.vue
frontend/src/views/Layout.vue
frontend/src/views/Dashboard.vue
frontend/src/views/AdminPanel.vue
frontend/src/api/index.js

backend/src/main/java/com/interview/coach/controller/AuthController.java
backend/src/main/java/com/interview/coach/config/SecurityConfig.java
backend/src/main/java/com/interview/coach/config/JwtAuthenticationFilter.java
backend/src/main/java/com/interview/coach/common/UserRole.java
backend/src/main/java/com/interview/coach/controller/KnowledgeController.java
backend/src/main/java/com/interview/coach/controller/SkillController.java
backend/src/main/java/com/interview/coach/controller/AuditController.java
backend/src/main/java/com/interview/coach/controller/SystemController.java
backend/src/main/java/com/interview/coach/entity/User.java
```

当前已存在的基础能力：

- 登录和注册共用 `/api/auth`。
- JWT 存储在 `sessionStorage`。
- 用户角色为 `USER` 或 `ADMIN`。
- 前端已有管理员路由判断。
- 后端部分接口已有 `@PreAuthorize("hasRole('ADMIN')")`。
- 已有管理员页面 `AdminPanel.vue`。
- 已有知识库、Skill、Wiki、审计日志和系统统计功能。
- 已有普通用户首页、简历、面试和历史记录功能。

当前已知的结构问题：

- 管理员默认仍进入普通用户首页。
- 管理员与普通用户菜单没有清晰分组。
- 管理功能集中在一个大 Tab 页面，后续扩展困难。
- 用户管理功能尚未实现。
- 后端部分内容管理接口需要重新确认管理员和个人数据的权限边界。

## 4. 本次任务范围

### 4.1 第一阶段：必须完成

本阶段是本文件的核心执行范围，AI `MUST` 完成：

1. 保留共用登录页面。
2. 保留共用登录接口。
3. 根据登录返回的角色进行不同首页跳转。
4. 增加管理员管理概览入口。
5. 管理员布局中保留普通用户菜单。
6. 对管理员菜单和用户菜单进行视觉和结构分组。
7. 增加“进入用户端”和“返回管理后台”。
8. 保持普通用户原有路由和功能可用。
9. 检查并补齐管理员路由的前端权限判断。
10. 检查并补齐管理员接口的后端权限判断。
11. 完成管理员和普通用户的基本冒烟测试。

### 4.2 第二阶段：后续功能

以下内容属于后续阶段，除非用户明确要求，否则当前任务 `MUST NOT` 擅自扩大范围实现：

- 用户管理。
- 管理员管理。
- 细粒度角色权限。
- 全站面试统计。
- AI Token 趋势图。
- Skill 版本回滚。
- 登录日志和异常 IP。
- 系统告警。
- 数据导出。

如果实现第一阶段必须新增接口，应当只新增完成第一阶段所必需的接口。

## 5. 明确禁止事项

执行本任务时：

- `MUST NOT` 新建第二个前端项目。
- `MUST NOT` 新建第二套管理员登录页。
- `MUST NOT` 新建第二套用户认证系统。
- `MUST NOT` 修改 JWT 格式，除非现有实现无法支持角色跳转。
- `MUST NOT` 删除普通用户菜单。
- `MUST NOT` 删除普通用户的简历、面试、历史功能。
- `MUST NOT` 将管理员限制只放在前端。
- `MUST NOT` 用隐藏按钮代替后端鉴权。
- `MUST NOT` 修改与本任务无关的 AI 面试流程。
- `MUST NOT` 修改数据库已有字段或删除已有数据，除非用户明确授权。
- `MUST NOT` 提交密码、Token、API Key 或本地环境配置。
- `MUST NOT` 提交运行日志、临时文件和构建产物。
- `MUST NOT` 使用 `git reset --hard`、`git checkout --` 等方式覆盖用户已有改动。

## 6. 目标登录和跳转行为

### 6.1 登录页面

登录页面必须继续支持：

- 用户名登录。
- 密码登录。
- 普通用户注册。
- 登录失败提示。
- 登录成功提示。
- 登录加载状态。

管理员和普通用户不需要在登录前选择身份。身份必须由后端登录结果决定，不能由用户在前端自行选择。

### 6.2 登录成功后的跳转

登录成功后读取登录响应中的 `role`：

```text
role = USER  -> /dashboard
role = ADMIN -> /admin/dashboard
```

如果存在合法的登录前跳转地址：

- 普通用户只能跳转到普通用户允许访问的地址。
- 管理员可以跳转到管理员地址或普通用户地址。
- 不得接受 `//example.com` 等外部跳转地址。

### 6.3 退出登录

退出登录必须：

- 清除 Token。
- 清除用户信息。
- 跳转到 `/login`。
- 不能继续访问受保护页面。

## 7. 目标路由结构

推荐路由结构如下：

```text
/login

普通用户端：
/dashboard
/resume
/interview/start
/interview/:id
/agent-interview
/history
/history/:id
/profile

管理员端：
/admin/dashboard
/admin/content
/admin/knowledge
/admin/skills
/admin/wiki
/admin/audit
/admin/monitor
```

当前已经存在的管理员功能可以先继续复用：

```text
/admin
```

如果创建 `/admin/dashboard`，必须确保原有 `/admin` 不会产生死链。可以将 `/admin` 重定向到 `/admin/dashboard`，或者在不拆分页面的情况下将现有页面作为管理概览。

管理员路由必须带有管理员元信息，例如：

```js
meta: { requiresAdmin: true }
```

前端路由守卫必须同时检查：

1. 是否存在有效 Token。
2. Token 是否过期。
3. 管理员页面的用户角色是否为 `ADMIN`。

## 8. 目标布局结构

### 8.1 管理员布局

管理员登录后默认进入管理布局，菜单必须分成两个区域：

```text
管理后台
├── 管理概览
├── 内容管理
│   ├── 知识库管理
│   ├── Skill 管理
│   └── Wiki 知识图谱
├── 系统运维
│   ├── 系统监控
│   └── 任务日志
└── 安全审计
    └── 审计日志

用户端
├── 用户首页
├── 简历管理
├── 开始面试
├── 面试历史
└── 个人中心
```

管理员必须保留以下用户端入口：

- 用户首页。
- 简历管理。
- 开始面试。
- 面试历史。
- 个人中心。

这些入口用于管理员验证普通用户业务流程，不得因为增加管理后台而删除。

### 8.2 管理员和用户端切换

管理员布局必须提供以下操作之一：

```text
进入用户端
```

或者直接在同一侧边栏提供用户端菜单。

用户端页面在管理员身份下应提供：

```text
返回管理后台
```

切换时：

- 不得清除管理员登录状态。
- 不得要求管理员重新登录。
- 不得伪造普通用户身份。
- 访问普通用户功能时仍然使用管理员自己的数据范围。

## 9. 管理员概览页面要求

管理员概览页面必须体现“系统管理”而不是“个人面试”。

### 9.1 第一阶段可以使用的统计

如果后端暂时没有全站统计接口，第一阶段可以先展示已有管理员接口能够提供的数据：

- Wiki 页面总数。
- Wiki 链接总数。
- Wiki 编译日志数。
- Wiki 编译成功率。
- 缓存条目数。
- 缓存命中率。
- 活跃会话数。
- Token 调用次数。
- Token 总量。
- 预估费用。

### 9.2 页面状态

页面必须处理以下状态：

- 加载中。
- 加载成功。
- 空数据。
- 接口失败。
- 权限不足。
- 重试。

禁止静默吞掉所有异常而让页面显示空白。至少应当显示错误提示或重试按钮。

### 9.3 高风险操作

以下操作必须二次确认：

- 重建 Wiki。
- 清理 Token 日志。
- 删除知识。
- 删除 Skill。
- 停用重要内容。

二次确认文案必须明确说明影响范围。

## 10. 后端权限要求

### 10.1 必须保留的管理员权限

以下功能必须由后端确认管理员身份：

- Wiki 统计。
- Wiki 日志。
- Wiki 重建。
- 系统缓存统计。
- 系统记忆统计。
- 审计日志。
- 管理员范围的 Token 统计。
- 用户管理。
- 全局内容管理。

推荐使用：

```java
@PreAuthorize("hasRole('ADMIN')")
```

或者等效的 Service 层权限校验。

### 10.2 普通用户权限

普通用户：

- `MUST NOT` 访问管理员页面。
- `MUST NOT` 调用管理员接口。
- `MUST NOT` 查看全站用户数据。
- `MUST NOT` 查看全站 Token 消耗。
- `MUST NOT` 执行 Wiki 重建。
- `MUST NOT` 查看全站审计日志。
- `MUST` 只能访问自己的简历、面试和历史数据。

### 10.3 知识库权限边界

必须明确采用以下规则：

```text
公共知识库：
只有管理员可以新增、修改、删除、发布和下线。

个人知识：
普通用户只能维护自己的内容。
```

如果当前 Service 层已经允许普通用户维护自己的知识，必须保留该能力，但不能让普通用户修改公共知识或他人的内容。

### 10.4 Token 统计范围

Token 统计必须按角色区分：

```text
普通用户：只能查看自己的 Token 使用情况。
管理员：可以查看全站 Token 使用情况。
```

不能仅依赖前端隐藏菜单来区分统计范围。

## 11. 文件修改边界

### 11.1 可能需要修改的前端文件

只有在确有必要时修改：

```text
frontend/src/router/index.js
frontend/src/store/index.js
frontend/src/views/Login.vue
frontend/src/views/Layout.vue
frontend/src/views/Dashboard.vue
frontend/src/views/AdminPanel.vue
frontend/src/api/index.js
```

如果需要拆分页面，可以新增：

```text
frontend/src/views/admin/AdminDashboard.vue
frontend/src/views/admin/AdminLayout.vue
frontend/src/views/admin/AdminContent.vue
frontend/src/views/admin/AdminMonitor.vue
```

新增组件必须遵循现有 Vue 3、Pinia、Element Plus 和项目 API 封装风格。

### 11.2 可能需要修改的后端文件

只有在权限检查或接口确实不足时修改：

```text
backend/src/main/java/com/interview/coach/controller/AuthController.java
backend/src/main/java/com/interview/coach/controller/KnowledgeController.java
backend/src/main/java/com/interview/coach/controller/SkillController.java
backend/src/main/java/com/interview/coach/controller/SystemController.java
backend/src/main/java/com/interview/coach/controller/AuditController.java
backend/src/main/java/com/interview/coach/config/SecurityConfig.java
```

如果实现用户管理，必须新增独立的 Admin Controller 和 Service，不得把大量管理员逻辑直接堆入 `AuthController`。

### 11.3 不应修改的范围

除非测试证明必须修改，否则不得修改：

- 普通面试业务核心流程。
- Agent 面试核心流程。
- AI 提示词逻辑。
- 简历解析逻辑。
- 数据库已有数据。
- 与本任务无关的样式。
- Git 标签和提交历史。

## 12. 用户管理的后续规范

用户管理属于第二阶段，只有用户明确要求实施时才开发。

建议接口：

```text
GET  /api/admin/users
GET  /api/admin/users/{id}
PUT  /api/admin/users/{id}/status
PUT  /api/admin/users/{id}/role
POST /api/admin/users/{id}/reset-password
GET  /api/admin/users/{id}/activity
```

用户列表至少包含：

- 用户名。
- 昵称。
- 邮箱。
- 角色。
- 状态。
- 注册时间。
- 最近活动时间。
- 面试次数。
- 操作按钮。

管理员不得查看用户明文密码。

## 13. 测试要求

### 13.1 管理员冒烟测试

使用管理员账号执行：

```text
1. 登录。
2. 确认进入 /admin/dashboard。
3. 查看管理员概览。
4. 进入用户首页。
5. 查看用户统计。
6. 上传简历。
7. 查看简历解析结果。
8. 开始普通面试。
9. 提交多轮回答。
10. 结束面试。
11. 查看面试评分。
12. 查看面试历史。
13. 进入 Agent 面试。
14. 测试连续对话。
15. 返回管理后台。
16. 查看审计日志。
17. 查看 Token 统计。
18. 查看 Wiki 和知识库状态。
```

### 13.2 普通用户权限测试

使用普通用户账号执行：

```text
1. 登录。
2. 确认进入 /dashboard。
3. 访问 /admin/dashboard，必须被拒绝或跳转。
4. 调用管理员接口，必须返回 403。
5. 查看自己的简历和面试记录。
6. 尝试访问其他用户数据，必须失败。
7. 尝试重建 Wiki，必须失败。
8. 尝试查看全站 Token 统计，必须失败或只能看到自己的数据。
```

### 13.3 未登录和禁用用户测试

必须验证：

- 未登录访问受保护页面时跳转到登录页。
- 未登录访问受保护接口时返回 `401`。
- 被禁用用户携带旧 Token 时不能继续使用系统。
- Token 过期后前端会清除登录状态。

### 13.4 构建和测试命令

执行前先读取项目实际脚本和构建配置，不得盲目假设命令。

前端至少应执行：

```powershell
Set-Location frontend
npm run build
```

后端至少应执行：

```powershell
Set-Location backend
.\mvnw.cmd test
```

如果项目没有 Maven Wrapper，再根据 `pom.xml` 使用本机 Maven。

### 13.5 验收标准

以下条件全部满足后，任务才算完成：

- [ ] 没有新建独立管理员项目。
- [ ] 没有新建独立管理员登录页。
- [ ] 普通用户和管理员仍然共用登录接口。
- [ ] 普通用户登录后进入普通用户首页。
- [ ] 管理员登录后进入管理员管理概览。
- [ ] 管理员仍然可以进入用户端。
- [ ] 用户端和管理端菜单已经分组。
- [ ] 普通用户不能访问管理员页面。
- [ ] 普通用户不能调用管理员接口。
- [ ] 管理员可以完成一次普通面试流程。
- [ ] 管理员可以返回管理后台。
- [ ] 高风险操作有二次确认。
- [ ] 加载、空数据和错误状态可见。
- [ ] 前端构建成功。
- [ ] 后端测试成功，或明确说明已有失败原因。
- [ ] 没有修改无关功能。

## 14. AI 执行流程

其他 AI 执行本任务时，必须按以下顺序：

### 第一步：检查工作区

执行：

```powershell
git status --short --branch
git diff --stat
```

如果发现用户已有未提交修改：

- 不得覆盖。
- 不得回滚。
- 必须先读取相关文件并与现有修改兼容。

### 第二步：读取代码

读取第 3 节列出的基线文件，并搜索：

```text
ADMIN
USER
requiresAdmin
@PreAuthorize
adminApi
router.beforeEach
userInfo
```

### 第三步：先说明实施范围

执行修改前，必须向用户说明：

- 将修改哪些文件。
- 将新增哪些文件。
- 哪些功能不在本次范围。
- 将执行哪些测试。

### 第四步：小范围修改

- 优先复用现有组件和 API。
- 不进行无关重构。
- 每完成一个逻辑模块就检查差异。
- 不覆盖用户已有修改。

### 第五步：运行验证

至少执行：

- 前端构建。
- 后端测试。
- 路由和权限检查。
- 管理员冒烟测试。
- 普通用户权限测试。

### 第六步：输出执行报告

最终报告必须包含：

```text
1. 修改的文件。
2. 新增的文件。
3. 实现的功能。
4. 权限变化。
5. 执行的测试命令。
6. 测试结果。
7. 未完成事项。
8. 已知风险。
```

## 15. 最终目标

本项目最终采用以下模式：

```text
认证共用
工作台区分
用户功能保留
管理功能独立
后端权限严格
管理员可测试用户端
普通用户不能越权
```

核心原则：

> 管理员和普通用户不需要使用两套项目，也不需要两套登录系统；只需要在登录后的工作台、菜单分组和后端权限上进行清晰区分。
