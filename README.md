# AI 智能面试官平台

一个基于 Spring Boot + Vue 3 的 AI 驱动面试练习平台，支持简历分析、AI 模拟面试、面试评分与建议等功能。

## 技术栈

### 后端
- Spring Boot 3.x
- Spring Security + JWT
- MyBatis Plus
- MySQL 8.x
- Apache PDFBox (简历解析)
- Knife4j (API文档)

### 前端
- Vue 3 + Vite
- Element Plus
- Axios

### AI 集成
- 通义千问 API
- DeepSeek API (可选)

## 快速开始

### 1. 环境要求
- JDK 17+
- Node.js 18+
- MySQL 8.x

### 2. 数据库初始化
执行 `init.sql` 脚本：

```bash
mysql -u root -p < init.sql
```

### 3. 后端配置
修改 `backend/src/main/resources/application.yml` 中的配置：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/interview_coach
    username: root
    password: 你的密码

ai:
  dashscope:
    api-key: 你的通义千问API密钥
```

### 4. 启动后端
```bash
cd backend
mvn spring-boot:run
```

访问 API 文档：http://localhost:8080/doc.html

### 5. 启动前端
```bash
cd frontend
npm install
npm run dev
```

访问前端：http://localhost:5173

## 功能模块

1. **用户认证**：注册、登录、JWT Token 验证
2. **简历管理**：上传 PDF/Word 简历、AI 分析简历
3. **AI 面试**：
   - 选择面试岗位（Java、前端、算法等）
   - 选择难度（简单/中等/困难）
   - AI 生成面试题
   - 提交答案并获取 AI 评价
4. **面试历史**：查看历史面试记录和评分
5. **面试报告**：综合评分、逐题分析、改进建议

## 默认账号

- 管理员：admin / 123456

## 项目结构

```
interview-coach/
├── backend/                 # 后端项目
│   ├── src/main/java/
│   │   └── com/interview/coach/
│   │       ├── config/      # 配置类
│   │       ├── controller/  # 控制器
│   │       ├── service/     # 服务层
│   │       ├── mapper/      # 数据访问层
│   │       ├── entity/      # 实体类
│   │       ├── dto/         # 数据传输对象
│   │       ├── common/      # 通用类
│   │       └── util/        # 工具类
│   └── src/main/resources/
├── frontend/                # 前端项目
│   ├── src/
│   │   ├── views/           # 页面
│   │   ├── components/      # 组件
│   │   ├── api/             # API 接口
│   │   └── store/           # 状态管理
│   └── package.json
└── init.sql                 # 数据库初始化脚本
```

## API 接口

- POST /api/auth/login - 登录
- POST /api/auth/register - 注册
- GET /api/auth/user/info - 获取用户信息
- GET /api/position/list - 获取岗位列表
- POST /api/resume/upload - 上传简历
- GET /api/resume/list - 获取用户简历
- POST /api/interview/start - 开始面试
- GET /api/interview/session/{id}/question - 获取下一题
- POST /api/interview/session/{id}/answer - 提交答案
- POST /api/interview/session/{id}/finish - 结束面试
- GET /api/interview/sessions - 获取用户面试历史

## 注意事项

1. 需要申请通义千问 API Key：https://dashscope.aliyun.com/
2. 或者使用 DeepSeek API：https://platform.deepseek.com/
3. 简历文件仅支持 PDF 和 Word 格式
