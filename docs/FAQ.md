# FAQ · 常见问题排查

> 按"启动 → 知识库 → Agent → 接口/前端 → 开发环境"分组。
> 每条都是本项目实际踩过的问题，含原因与修复方式。

---

## 一、启动与环境

### Q1 启动日志提示「未配置有效的 DASHSCOPE_API_KEY，跳过启动时知识库构建」

**现象**：应用能启动、`/api/health` 返回 `ok`，但知识库为空、聊天接口报鉴权错误。

**原因**：`spring.ai.dashscope.api-key` 仍是占位值 `your-api-key`，应用判定为"未配置"并跳过建库（设计如此，避免无意义的重试与长等待）。

**解决**：

```bash
export DASHSCOPE_API_KEY="sk-xxx"     # Windows: $env:DASHSCOPE_API_KEY="sk-xxx"
# 重启，或直接触发重建
curl -X POST "http://localhost:8123/api/ai/admin/reindex"
```

### Q2 数据库连不上 / 启动即失败

**检查**：

```bash
psql -U postgres -h localhost -d ma_ai_agent -c "select count(*) from vector_store;"
```

- 库不存在 → 执行 `psql -U postgres -f src/main/resources/db/pgvector-init.sql`
- 扩展缺失 → `CREATE EXTENSION IF NOT EXISTS vector;`
- Docker 部署时端口映射是 **15432**（避开本机 5432）

### Q3 端口被占用

```powershell
netstat -ano | findstr :8123
taskkill /PID <pid> /F
```

Docker 部署时改 `deploy/.env` 的 `WEB_PORT` / `APP_PORT` / `PG_HOST_PORT`。

### Q4 Docker 构建时拉不到镜像（`registry-1.docker.io` 超时）

国内网络问题，配置镜像加速器即可，详见
[deploy/README.md 的 FAQ Q3](../deploy/README.md)。

---

## 二、知识库与检索

### Q5 `The input texts limit 25.`

**原因**：DashScope Embedding 接口单次最多 25 条文本，一次性提交 60 个片段会整批失败。

**解决**：本项目已按 `app.rag.embedding-batch-size`（默认 10）分批写入；自行改造时不要一次性 `vectorStore.add(全部分片)`。

### Q6 改了知识文档，但检索不到新内容

**原因**：向量库还是旧数据，或文档格式导致切片过大。

**解决**：

1. 重建：`curl -X POST "http://localhost:8123/api/ai/admin/reindex?clearFirst=true"`
2. 检查文档：**每条问答之间必须有 `---`**，否则整篇只切出 1 个片段
3. 本地开发 `application-local.yml` 可设 `app.rag.reindex=true`，每次启动自动重建

### Q7 切换 Embedding 模型后报维度错误 / 检索变差

向量维度必须与模型一致：`text-embedding-v1` = 1536，v3/v4 常见 1024。

```bash
# 1. 改配置
app.rag.dimensions=1024
# 2. 清空旧表（或 drop 后重建）
# 3. 重新建库
```

### Q8 回答总是"知识库未收录"

按顺序排查：

1. `/api/ai/admin/reindex/status` 是否为空（没建库）
2. `select count(*) from vector_store;` 是否为 0
3. 是否传了不存在的 `category`（可选值：电价政策 / 市场规则 / 绿电绿证 / 需求响应 / 并网接入）
4. 相似度阈值 `app.rag.similarity-threshold` 是否过高（默认 0.55）

---

## 三、Agent 与工具

### Q9 Agent 每步都"思考完成 - 无需行动"，跑满 12 步也不调用工具

**原因**（本项目历史上出现过两次）：

1. **`.tools()` 与 `.toolCallbacks()` 用错**：`ToolCallAgent` 传入的是 `ToolCallback[]`，
   Spring AI 1.0.0 的 `tools(Object...)` 会把它当成"带 `@Tool` 方法的对象"重新解析，抛
   `No @Tool annotated methods found ... use .toolCallbacks() instead of .tool()`。
2. **异步线程类加载器不对**：Agent 在 `CompletableFuture` 线程执行，TCCL 不是应用类加载器，
   fat jar 内 `data/*.csv` 读不到（日志出现"样例数据文件不存在"）。

**排查**：先看后端日志里的 `思考过程遇到了问题`。

**现状**：两处均已修复（`.toolCallbacks(...)` + 显式传递并还原 TCCL / `PowerDataLoader` 指定类加载器）。

### Q10 工具返回"未找到 XX 的数据"

**原因**：样例数据只覆盖部分省份与日期（如 `江苏 / 2025-06-01`）；或外部行情接口未配置。

**解决**：用样例日期测试；或配置 `app.trade.data.spot-price-url` 接入真实接口。
工具会在结果里标注 `dataSource=sample`，**不会编造数据**。

### Q11 Agent 输出没有结论，只有一堆工具结果

**原因**：模型直接调用了 `doTerminate` 而没有输出结论。

**现状**：已修复——终止时会补一次总结调用，输出 `**【决策结论】**`；
若模型直接给文本结论也会作为结果返回。

### Q12 前端"执行结束"出现在 Step 10-12 之前

旧版前端给消息气泡加了 `setTimeout` 节流，导致后到消息先渲染。
已改为严格按 SSE 到达顺序追加；后端正常结束会发送 `[DONE]`，前端据此判断正常结束。

---

## 四、接口与前端

### Q13 SSE 不是逐字输出，而是一次性出现

**原因**：某一层代理开了缓冲。

- 容器内 Nginx 已配 `proxy_buffering off` / `proxy_read_timeout 600s`
- 若外层还有网关（公司统一入口、CDN），同样需要关闭缓冲
- `curl -N` 测试时也应分段到达

### Q14 访问 `/api/swagger-ui.html` 报 `NoSuchMethodError: ControllerAdviceBean.<init>(Object)`

**原因**：springdoc 2.3.0（knife4j 4.4.0 传递）与 Spring Framework 6.2 不兼容，
`ControllerAdviceBean(Object)` 构造器在 6.2 已移除；容器里存在 `@RestControllerAdvice`
（本项目的 `GlobalExceptionHandler`）时触发。

**现状**：已移除 knife4j，改用 `springdoc-openapi-starter-webmvc-ui:2.8.13`，并显式把
`swagger-annotations` 提升到 2.2.36（Spring AI 传递的 2.2.25 缺少 `@Parameter.validationGroups()`）。

### Q15 页面里出现大量 `\n`、`**` 原文，格式没渲染

**原因**：前端版本旧（未接入 Markdown 渲染），或后端工具结果为未格式化的 JSON。

**现状**：前端已用 `marked + dompurify` 渲染，后端 `ToolResultFormatter` 会把 JSON 转成中文条目
（曲线只给点数/均值/峰谷）。

---

## 五、开发环境

### Q16 IDEA 编译报 `java: No enum constant javax.lang.model.element.Modifier.SEALED`

**原因**：IDE 太旧。`Modifier.SEALED` 是 Java 17 才有的枚举常量，本项目要求 JDK 21；
IntelliJ IDEA 2021.3（自带 JBR 11）的构建进程无法驱动 JDK 21 的 javac + Lombok 1.18.36。

**排查**：命令行 `mvnw -DskipTests compile`，能通过即为 IDE 问题。

**解决**（任选其一）：

1. 升级 IDEA 到 **2023.2+**
2. `Settings → Build Tools → Maven → Runner` 勾选 **Delegate IDE build/run actions to Maven**
3. 命令行 `mvnw spring-boot:run`

### Q17 没有 API Key，怎么跑测试？

```bash
./mvnw test -Dtest=SettlementCalculatorToolTest,SpotPriceToolTest,KbSearchToolTest,PowerKbDocumentLoaderTest
```

这些用例不调用真实模型；`PgVectorVectorStoreConfigTest` 使用测试桩 `FakeEmbeddingModel`，
但需要本地 PostgreSQL。依赖真实模型的用例通过 `@EnabledIfEnvironmentVariable` 自动跳过。

---

## 六、还有问题？

- 提 [Issue](../../issues)，请附上：
  - 复现步骤与期望结果
  - 关键日志（**去掉 Key 等敏感信息**）
  - `java -version`、`docker version`、`mvnw -v`
