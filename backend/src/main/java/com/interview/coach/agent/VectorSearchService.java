package com.interview.coach.agent;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import org.springframework.scheduling.annotation.Scheduled;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
@Slf4j
public class VectorSearchService {

    @Value("${agent.base-url}")
    private String baseUrl;

    @Value("${agent.api-key}")
    private String apiKey;

    @Value("${agent.embedding.model:text-embedding-v3}")
    private String embeddingModel;

    private List<VectorDocument> documents = new ArrayList<>();
    private List<float[]> embeddings = new ArrayList<>();
    private volatile boolean ready = false;
    private volatile int initRetryCount = 0;
    private static final int MAX_INIT_RETRIES = 3;
    private static final int EMBEDDING_API_RETRIES = 2;

    @PostConstruct
    void init() {
        String key = apiKey != null ? apiKey.trim() : "";
        if (key.isEmpty() || key.startsWith("${")) {
            log.warn("向量搜索未启用：缺少 DASHSCOPE_API_KEY，将降级为关键词搜索");
            return;
        }
        try {
            loadDocumentsTo(documents);
            embedDocumentsTo(documents, embeddings);
            documents = Collections.unmodifiableList(new ArrayList<>(documents));
            embeddings = Collections.unmodifiableList(new ArrayList<>(embeddings));
            ready = true;
            log.info("向量搜索初始化完成，共 {} 篇文档", documents.size());
        } catch (Exception e) {
            log.error("向量搜索初始化失败，将降级为关键词搜索", e);
        }
    }

    public Optional<List<VectorDocument>> search(float[] queryEmbedding, int topK, String keywordFilter) {
        return search(queryEmbedding, topK, keywordFilter, Collections.emptySet());
    }

    public Optional<List<VectorDocument>> search(float[] queryEmbedding, int topK, String keywordFilter, Set<String> excludeQuestions) {
        if (!ready || embeddings.isEmpty()) {
            return Optional.empty();
        }

        int candidatePool = Math.max(topK * 3, 20);
        List<ScoredIndex> scored = IntStream.range(0, embeddings.size())
                .mapToObj(i -> new ScoredIndex(i, cosineSimilarity(queryEmbedding, embeddings.get(i))))
                .filter(si -> si.score > 0.3)
                .sorted((a, b) -> Float.compare(b.score, a.score))
                .limit(candidatePool)
                .collect(Collectors.toList());

        if (excludeQuestions != null && !excludeQuestions.isEmpty()) {
            scored = scored.stream()
                    .filter(si -> !excludeQuestions.contains(documents.get(si.index).question))
                    .collect(Collectors.toList());
        }

        if (scored.isEmpty()) {
            return Optional.empty();
        }

        List<ScoredIndex> selected;
        if (scored.size() <= topK) {
            selected = scored;
        } else {
            List<ScoredIndex> topTier = scored.stream()
                    .limit(Math.max(topK / 2, 2))
                    .collect(Collectors.toList());
            List<ScoredIndex> remaining = scored.stream()
                    .skip(Math.max(topK / 2, 2))
                    .collect(Collectors.toList());
            Collections.shuffle(remaining, new Random());
            int need = topK - topTier.size();
            List<ScoredIndex> randomPick = remaining.stream()
                    .limit(need)
                    .collect(Collectors.toList());
            selected = new ArrayList<>(topTier);
            selected.addAll(randomPick);
            Collections.shuffle(selected, new Random());
        }

        List<VectorDocument> results = selected.stream()
                .map(si -> documents.get(si.index))
                .collect(Collectors.toList());

        return Optional.of(results);
    }

    public Optional<float[]> embed(String text) {
        if (!ready) return Optional.empty();
        try {
            return Optional.of(callEmbeddingApi(Collections.singletonList(text)).get(0));
        } catch (Exception e) {
            log.error("向量化查询失败", e);
            return Optional.empty();
        }
    }

    public boolean isReady() {
        return ready;
    }

    /**
     * 获取所有文档列表（供RAG多路召回使用）
     */
    public List<VectorDocument> getDocuments() {
        return documents;
    }

    /**
     * 获取所有embedding向量（供RAG多路召回使用）
     */
    public List<float[]> getEmbeddings() {
        return embeddings;
    }

    /**
     * 计算查询向量与指定文档的余弦相似度（供RAG Rerank使用）
     */
    public float cosineSimilarityWith(float[] queryEmbedding, int docIndex) {
        if (docIndex < 0 || docIndex >= embeddings.size()) return 0f;
        return cosineSimilarity(queryEmbedding, embeddings.get(docIndex));
    }

    @Scheduled(fixedRate = 120000)
    public void retryInit() {
        if (ready || initRetryCount >= MAX_INIT_RETRIES) {
            return;
        }
        String key = apiKey != null ? apiKey.trim() : "";
        if (key.isEmpty() || key.startsWith("${")) {
            return;
        }
        initRetryCount++;
        log.info("尝试重新初始化向量搜索，第{}次重试", initRetryCount);
        try {
            List<VectorDocument> newDocs = new ArrayList<>();
            List<float[]> newEmbs = new ArrayList<>();
            loadDocumentsTo(newDocs);
            embedDocumentsTo(newDocs, newEmbs);
            documents = Collections.unmodifiableList(newDocs);
            embeddings = Collections.unmodifiableList(newEmbs);
            ready = true;
            log.info("向量搜索重试初始化成功，共 {} 篇文档", documents.size());
        } catch (Exception e) {
            log.error("向量搜索重试初始化失败（{}/{}）", initRetryCount, MAX_INIT_RETRIES, e);
        }
    }

    private void loadDocumentsTo(List<VectorDocument> target) {
        List<String[]> raw = new ArrayList<>();
        raw.add(new String[]{"Java后端", "JVM", "easy", "什么是JVM内存模型？", "JVM内存模型分为堆、栈、方法区、程序计数器和本地方法栈。堆是对象分配的区域，栈存放局部变量和方法调用帧，方法区存储类信息和常量。JDK8后方法区由元空间(Metaspace)实现，使用本地内存。"});
        raw.add(new String[]{"Java后端", "JVM", "medium", "JVM垃圾回收算法有哪些？", "常见算法包括：标记-清除（产生碎片）、标记-整理（移动对象消除碎片）、复制算法（将存活对象复制到另一半空间）、分代收集（结合不同算法对不同代进行回收）。常见收集器有CMS、G1、ZGC等。"});
        raw.add(new String[]{"Java后端", "Spring", "easy", "Spring IoC和AOP是什么？", "IoC（控制反转）是将对象的创建和依赖管理交给Spring容器，通过DI（依赖注入）实现。AOP（面向切面编程）将横切关注点（如日志、事务）从业务逻辑中分离，通过动态代理实现。"});
        raw.add(new String[]{"Java后端", "Spring", "hard", "Spring Boot自动装配原理是什么？", "通过@SpringBootApplication中的@EnableAutoConfiguration启用，利用SpringFactoriesLoader加载META-INF/spring.factories中配置的自动配置类，配合@Conditional系列注解根据条件决定是否装配Bean，最终实现按需自动配置。"});
        raw.add(new String[]{"Java后端", "并发", "medium", "synchronized和ReentrantLock的区别？", "synchronized是JVM层面的关键字，自动释放锁；ReentrantLock是API层面的可重入锁，需手动释放。ReentrantLock支持公平锁、可中断锁、多条件变量(Condition)、超时获取锁等高级特性。"});
        raw.add(new String[]{"Java后端", "并发", "hard", "什么是Java内存模型(JMM)？happens-before规则？", "JMM定义了线程间共享变量的访问规则，保证可见性、有序性和原子性。happens-before规则包括：程序顺序规则、volatile变量规则、锁规则、线程启动规则、线程终止规则、传递性规则。"});
        raw.add(new String[]{"Java后端", "MySQL", "medium", "MySQL索引的底层数据结构是什么？为什么用B+树？", "InnoDB使用B+树作为索引结构。B+树相比B树：非叶子节点不存数据，单个节点能容纳更多键值，树更矮减少IO；叶子节点形成链表，支持范围查询；查询性能稳定，每次都到叶子节点。"});
        raw.add(new String[]{"Java后端", "Redis", "medium", "Redis有哪些数据结构及使用场景？", "String（缓存、计数器）、Hash（对象存储）、List（消息队列、最新列表）、Set（标签、共同好友）、ZSet（排行榜、延时队列）、Bitmap（签到统计）、HyperLogLog（UV统计）、Stream（消息流）。"});
        raw.add(new String[]{"Java后端", "微服务", "hard", "微服务架构中如何保证数据一致性？", "常用方案：1)Saga模式（编排式/协调式），通过补偿事务实现最终一致性；2)TCC（Try-Confirm-Cancel）三阶段提交；3)基于消息队列的最终一致性，利用本地消息表+MQ可靠投递；4)Seata等分布式事务框架。"});
        raw.add(new String[]{"前端", "Vue", "easy", "Vue的响应式原理是什么？", "Vue2使用Object.defineProperty进行数据劫持，Vue3改用Proxy。当数据被读取时收集依赖（Watcher），数据变化时通知依赖更新视图。Vue3的Proxy可以监听属性新增/删除、数组变化等，解决了Vue2的局限性。"});
        raw.add(new String[]{"前端", "Vue", "medium", "Vue组件通信有哪些方式？", "1)props/$emit父子通信；2)provide/inject跨层级通信；3)EventBus事件总线；4)Vuex/Pinia状态管理；5)$refs直接访问子组件；6)$parent/$children；7)自定义事件v-model。Pinia是Vue3推荐的状态管理方案。"});
        raw.add(new String[]{"前端", "React", "medium", "React Hooks有哪些及使用规则？", "常用Hooks：useState(状态)、useEffect(副作用)、useContext(上下文)、useReducer(复杂状态)、useMemo(缓存计算)、useCallback(缓存函数)、useRef(DOM引用)。规则：只在顶层调用、只在函数组件或自定义Hook中调用、依赖数组需完整。"});
        raw.add(new String[]{"前端", "JavaScript", "easy", "闭包是什么？有什么应用场景？", "闭包是函数与其词法作用域的组合，内部函数可以访问外部函数的变量即使外部函数已执行完毕。应用场景：数据私有化、柯里化、防抖节流、模块模式。注意闭包可能导致内存泄漏。"});
        raw.add(new String[]{"前端", "JavaScript", "hard", "事件循环(Event Loop)机制是什么？", "JavaScript是单线程语言，通过事件循环实现异步。执行栈清空后，先检查微任务队列(Promise.then、MutationObserver)，全部执行完后取一个宏任务(setTimeout、setInterval、I/O)，再清空微任务，循环往复。"});
        raw.add(new String[]{"前端", "CSS", "medium", "Flex布局和Grid布局的区别？", "Flex是一维布局，适合单行或单列的元素排列，主轴方向灵活。Grid是二维布局，适合行列同时控制的复杂布局。Flex关注内容驱动，Grid关注布局驱动。实际开发中常结合使用。"});
        raw.add(new String[]{"前端", "TypeScript", "medium", "TypeScript中type和interface的区别？", "interface可以声明合并，适合定义对象形状和类的契约；type更灵活，支持联合类型、交叉类型、条件类型、映射类型等。interface可以被extends和implements，type不可以。两者大多数场景可互换，复杂类型用type。"});
        raw.add(new String[]{"算法", "排序", "easy", "常见排序算法的时间复杂度？", "冒泡排序O(n²)、选择排序O(n²)、插入排序O(n²)、归并排序O(nlogn)、快速排序平均O(nlogn)最坏O(n²)、堆排序O(nlogn)。稳定排序：冒泡、插入、归并。不稳定排序：选择、快排、堆排。"});
        raw.add(new String[]{"算法", "排序", "medium", "快速排序的原理及优化方式？", "快排通过选取基准元素(pivot)，将数组分为小于和大于pivot的两部分，递归排序。优化：1)三数取中法选pivot避免最坏情况；2)小数组切换插入排序；3)三路快排处理大量重复元素；4)尾递归优化减少栈深度。"});
        raw.add(new String[]{"算法", "动态规划", "hard", "动态规划的解题思路是什么？", "核心步骤：1)定义状态(dp数组的含义)；2)推导状态转移方程；3)确定初始条件和边界；4)确定遍历顺序；5)举例验证。关键在于找到最优子结构和重叠子问题。常见题型：背包、子序列、路径、区间DP。"});
        raw.add(new String[]{"算法", "树", "medium", "二叉树的前中后序遍历（递归与非递归）？", "递归实现简单直接。非递归：前序用栈，先右后左入栈；中序用栈，一路向左入栈，弹出时转向右子树；后序可用双栈法（前序的逆序）或单栈+上次访问标记。层序遍历用队列BFS。"});
        raw.add(new String[]{"算法", "图", "hard", "Dijkstra和Floyd算法的区别？", "Dijkstra求单源最短路径，贪心策略，时间复杂度O((V+E)logV)，不能处理负权边。Floyd求所有顶点对的最短路径，动态规划，时间复杂度O(V³)，可以处理负权边（不能有负权环）。BFS适用于无权图最短路径。"});
        raw.add(new String[]{"测试", "单元测试", "easy", "什么是单元测试？JUnit常用注解？", "单元测试是对最小可测试单元的验证。JUnit注解：@Test标记测试方法、@BeforeEach/@AfterEach每个测试前后执行、@BeforeAll/@AfterAll所有测试前后执行、@Disabled跳过测试、@ParameterizedTest参数化测试、@DisplayName设置显示名称。"});
        raw.add(new String[]{"测试", "单元测试", "medium", "Mockito如何使用？什么是Mock？", "Mock是模拟对象，替代真实依赖进行隔离测试。Mockito用法：Mockito.mock()创建Mock对象、when().thenReturn()设置行为、verify()验证调用、@Mock/@InjectMocks注解方式。Spy可以部分模拟，未定义的方法调用真实逻辑。"});
        raw.add(new String[]{"测试", "Selenium", "medium", "Selenium自动化测试的核心概念？", "Selenium是Web UI自动化测试框架。核心组件：WebDriver（浏览器驱动）、WebElement（页面元素）。常用操作：findElement定位元素（By.id/cssSelector/xpath）、click点击、sendKeys输入、getText获取文本、wait等待（显式等待WebDriverWait、隐式等待）。"});
        raw.add(new String[]{"测试", "JMeter", "medium", "JMeter性能测试的关键要素？", "JMeter核心组件：线程组（模拟并发用户）、HTTP请求采样器（发送请求）、监听器（查看结果）、断言（验证响应）、配置元件（HTTP默认值、CSV数据文件）、定时器（控制请求间隔）。关键指标：TPS、响应时间、错误率。"});
        raw.add(new String[]{"DevOps", "Docker", "easy", "Docker镜像和容器的区别？", "镜像是只读模板，包含运行应用所需的文件系统和依赖，通过Dockerfile构建。容器是镜像的运行实例，可读写，相互隔离。一个镜像可以创建多个容器。镜像分层存储，相同层可复用节省空间。"});
        raw.add(new String[]{"DevOps", "Docker", "medium", "Dockerfile常用指令及最佳实践？", "常用指令：FROM基础镜像、RUN执行命令、COPY/ADD复制文件、WORKDIR工作目录、EXPOSE暴露端口、CMD/ENTRYPOINT启动命令、ENV环境变量。最佳实践：使用多阶段构建减小镜像、合并RUN减少层数、使用.dockerignore、合理利用构建缓存。"});
        raw.add(new String[]{"DevOps", "Kubernetes", "hard", "K8s中Pod的生命周期和调度策略？", "Pod生命周期：Pending→Running→Succeeded/Failed。调度策略：nodeSelector指定节点、nodeAffinity节点亲和性、podAffinity/podAntiAffinity Pod亲和/反亲和、taints和tolerations污点容忍。还支持自定义调度器和优先级抢占。"});
        raw.add(new String[]{"DevOps", "CI/CD", "medium", "CI/CD流水线通常包含哪些阶段？", "典型阶段：1)代码提交触发；2)代码检查(SonarQube)；3)编译构建(Maven/Gradle)；4)单元测试；5)构建镜像(Docker build)；6)推送镜像到仓库；7)部署到测试环境；8)集成测试；9)审批；10)部署到生产环境。常用工具：Jenkins、GitLab CI、GitHub Actions。"});
        raw.add(new String[]{"DevOps", "Linux", "easy", "常用Linux命令有哪些？", "文件操作：ls/cd/cp/mv/rm/find。文本处理：grep/sed/awk/cat/head/tail。系统监控：top/htop/free/df/du。网络：netstat/ss/curl/wget。权限：chmod/chown。进程：ps/kill。查看日志：tail -f/less/journalctl。"});
        raw.add(new String[]{"产品", "需求分析", "easy", "如何进行需求分析？", "步骤：1)收集需求（用户访谈、问卷、竞品分析）；2)需求分类（功能/非功能/约束）；3)需求优先级排序（MoSCoW法、Kano模型）；4)需求评审确认；5)输出PRD文档。关键是区分用户需要和想要，关注核心价值。"});
        raw.add(new String[]{"产品", "需求分析", "medium", "如何判断需求优先级？", "常用方法：1)RICE模型（Reach×Impact×Confidence÷Effort）；2)Kano模型分类基本型/期望型/兴奋型需求；3)MoSCoW法（Must/Should/Could/Won't）；4)价值-复杂度矩阵。需结合业务目标、用户价值、开发成本综合判断。"});
        raw.add(new String[]{"产品", "用户研究", "medium", "用户研究的常用方法？", "定性方法：用户访谈（深度了解动机）、可用性测试（观察操作行为）、焦点小组（群体讨论）。定量方法：问卷调查（大样本统计）、A/B测试（数据驱动决策）、数据分析（埋点行为分析）。研究应先定性后定量，相互验证。"});
        raw.add(new String[]{"产品", "用户研究", "hard", "如何构建用户画像(Persona)？", "步骤：1)收集用户数据（访谈、问卷、行为数据）；2)识别行为模式和需求差异；3)聚类分析划分用户群体；4)为每类用户创建画像，包含人口属性、目标、痛点、场景、行为特征；5)与团队验证并持续迭代。画像应基于真实数据而非假设。"});

        for (String[] r : raw) {
            target.add(new VectorDocument(r[0], r[1], r[2], r[3], r[4]));
        }
    }

    private void embedDocumentsTo(List<VectorDocument> docs, List<float[]> target) {
        List<String> texts = docs.stream()
                .map(d -> "职位方向：" + d.position + "\n主题：" + d.topic + "\n问题：" + d.question + "\n回答：" + d.answer)
                .collect(Collectors.toList());

        int batchSize = 10;
        for (int i = 0; i < texts.size(); i += batchSize) {
            int end = Math.min(i + batchSize, texts.size());
            List<String> batch = texts.subList(i, end);
            target.addAll(callEmbeddingApi(batch));
        }
    }

    private List<float[]> callEmbeddingApi(List<String> texts) {
        String url = baseUrl + "/embeddings";

        Map<String, Object> body = new HashMap<>();
        body.put("model", embeddingModel);
        body.put("input", texts);

        Exception lastException = null;
        for (int attempt = 1; attempt <= EMBEDDING_API_RETRIES; attempt++) {
            try (HttpResponse response = HttpRequest.post(url)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .body(JSONUtil.toJsonStr(body))
                    .timeout(120000)
                    .execute()) {
                if (response.getStatus() != 200) {
                    throw new RuntimeException("Embedding API 返回状态码: " + response.getStatus() + ", body: " + response.body());
                }
                JSONObject json = JSONUtil.parseObj(response.body());
                JSONArray data = json.getJSONArray("data");
                List<float[]> result = new ArrayList<>();
                for (int i = 0; i < data.size(); i++) {
                    JSONObject item = data.getJSONObject(i);
                    JSONArray emb = item.getJSONArray("embedding");
                    float[] vec = new float[emb.size()];
                    for (int j = 0; j < emb.size(); j++) {
                        vec[j] = emb.getFloat(j).floatValue();
                    }
                    result.add(vec);
                }
                return result;
            } catch (RuntimeException e) {
                lastException = e;
                if (attempt < EMBEDDING_API_RETRIES) {
                    log.warn("[向量搜索] Embedding API调用失败, 尝试{}/{}: {}", attempt, EMBEDDING_API_RETRIES, e.getMessage());
                    try { Thread.sleep(1000L * attempt); } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException("Embedding API 调用被中断", ie);
                    }
                    continue;
                }
                throw e;
            } catch (Exception e) {
                lastException = e;
                if (attempt < EMBEDDING_API_RETRIES) {
                    log.warn("[向量搜索] Embedding API调用异常, 尝试{}/{}: {}", attempt, EMBEDDING_API_RETRIES, e.getMessage());
                    try { Thread.sleep(1000L * attempt); } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException("Embedding API 调用被中断", ie);
                    }
                    continue;
                }
                throw new RuntimeException("Embedding API 调用失败", e);
            }
        }
        throw new RuntimeException("Embedding API 调用失败", lastException);
    }

    private float cosineSimilarity(float[] a, float[] b) {
        float dot = 0f, normA = 0f, normB = 0f;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        return (normA == 0 || normB == 0) ? 0f : dot / ((float) Math.sqrt(normA) * (float) Math.sqrt(normB));
    }

    private static class ScoredIndex {
        int index;
        float score;
        ScoredIndex(int index, float score) {
            this.index = index;
            this.score = score;
        }
    }

    public static class VectorDocument {
        public final String position;
        public final String topic;
        public final String difficulty;
        public final String question;
        public final String answer;

        VectorDocument(String position, String topic, String difficulty, String question, String answer) {
            this.position = position;
            this.topic = topic;
            this.difficulty = difficulty;
            this.question = question;
            this.answer = answer;
        }
    }
}
