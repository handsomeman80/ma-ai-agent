# 麻先森电力 AI 平台（ma-ai-agent）

> **Ma-AI-Agent** — an LLM application for China's power industry, built with **Spring AI + PgVector**.
> It ships two capabilities: a **policy knowledge-base RAG** (with citations) and a **ReAct trading-decision agent** (12 tools).
> Java 21 · Spring Boot 3.4 · Spring AI 1.0 · PostgreSQL 16 + pgvector · Vue 3 · Docker.

![Java](https://img.shields.io/badge/Java-21-orange?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.4.4-6DB33F?logo=springboot&logoColor=white)
![Spring AI](https://img.shields.io/badge/Spring%20AI-1.0.0-6DB33F)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16%20%2B%20pgvector-4169E1?logo=postgresql&logoColor=white)
![Vue](https://img.shields.io/badge/Vue-3-42B883?logo=vuedotjs&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)

> ⚠️ 本项目是**技术演示与学习项目**，不是生产级交易系统。电价与市场规则有时效性与地域差异，
> 所有输出仅供参考，**不构成任何交易建议**。

---

## 这个项目解决什么问题

电力行业的政策和交易规则散落在大量文件里：查一条"江苏工商业峰谷时段怎么划分"，要翻好几份通知；
算一次月度电费与偏差考核，要靠交易员手算。这个项目把两件事自动化：

| 能力 | 解决什么 | 怎么实现 |
|---|---|---|
| **① 电力行业知识库 RAG** | 政策/规则问答，答案要能溯源 | 文档切分 → 向量化 → 检索 → 查询重写 → 带出处回答 |
| **② 电力交易决策 Agent** | 给定合约与负荷，自动取数、测算、给建议 | ReAct 循环 + 12 个工具（电价/负荷/合约/结算/绿证/知识库） |

<!-- 有截图后取消注释（放到 docs/images/ 下）
<p align="center">
  <img src="docs/images/kb-chat.png" width="48%" alt="知识库问答" />
  <img src="docs/images/trade-agent.png" width="48%" alt="交易决策 Agent" />
</p>
-->

---

## 功能特性

### ① 知识库 RAG

- **5 个业务分类**：电价政策 / 市场规则 / 绿电绿证 / 需求响应 / 并网接入
- **7 篇知识文档、53 条问答**，按 `---` 切分为 **60 个知识片段**入库
- **带出处的回答**：Prompt 强制标注来源文件、文号、生效日期；检索不到时明确说"未收录"，不编造
- **分类过滤检索**：可只查"电价政策"或"绿电绿证"
- **查询重写**：把"电费咋这么贵"改写成可检索的电力术语
- **多轮记忆 + SSE 流式**，支持结构化咨询报告（`PowerKbReport`）
- **知识库热重建**：`POST /ai/admin/reindex`，无需重启

### ② 交易决策 Agent

采用自研 ReAct 循环：**取数 → 校验 → 测算 → 结论**。

| 工具 | 作用 |
|---|---|
| `querySpotPrice` | 现货分时电价（24 点曲线、均价、峰谷价差） |
| `queryLoadForecast` | 负荷与风电/光伏出力预测 |
| `analyzeContractPosition` | 中长期合约覆盖率与缺口 |
| `calculateSettlement` | 电费构成、偏差考核、度电均价（纯计算，可复算） |
| `queryGreenPower` | 绿电均价、绿证价格区间、消纳权重 |
| `searchPowerKb` | 检索知识库，让决策引用政策原文 |
| 其余 6 个 | 搜索 / 网页抓取 / 文件 / 下载 / PDF / 终止（终端工具默认关闭） |

- **步数可控**：`maxSteps` 上限、连续 3 步空转提前结束、失败立即可见
- **结论可解释**：输出"结论 + 测算过程 + 风险与止损 + 免责声明"
- **数据可溯源**：样例数据标注 `dataSource=sample`，配置真实接口后自动切换

---

## 系统架构

```mermaid
flowchart LR
    U["用户 / 浏览器"] --> FE["Vue 3 前端<br/>/power/kb · /power/trade"]
    FE -->|"REST + SSE"| API["Spring Boot · /api"]

    API --> KB["功能① PowerKbApp<br/>RAG 问答"]
    API --> AG["功能② PowerTradeAgent<br/>ReAct 决策"]

    KB --> RW["查询重写"]
    KB --> QA["QuestionAnswerAdvisor"]
    QA --> VS[("PgVector<br/>vector_store")]
    KB --> LLM["通义千问 qwen-plus"]

    AG --> TC["ToolCallAgent<br/>12 个工具"]
    TC --> VS
    TC --> CALC["结算/合约计算"]
    TC --> EXT["行情接口 / 样例 CSV"]
    TC --> MCP["MCP 数据服务<br/>(可选)"]
    AG --> LLM
```

**两条主链路**：

```mermaid
sequenceDiagram
    participant C as 客户端
    participant A as PowerKbApp
    participant R as 检索
    participant M as 模型

    C->>A: 提问（SSE）
    A->>A: 查询重写
    A->>R: similaritySearch(topK=6, 阈值 0.55, 分类过滤)
    R-->>A: 知识片段 + 元数据
    A->>M: 上下文 + 电力顾问 Prompt
    M-->>C: 流式回答（带出处/生效日期）
```

```mermaid
flowchart TD
    S["用户任务"] --> T{"think：调模型<br/>解析 tool_calls"}
    T -->|"有待执行工具"| X["act：ToolCallingManager 执行"]
    X --> T
    T -->|"无工具调用"| D["最终结论"]
    X -->|"doTerminate"| D
    D --> E["补一次总结调用 → 【决策结论】"]
```

---

## 快速开始

### 前置要求

| 依赖 | 版本 | 说明 |
|---|---|---|
| JDK | 21 | Spring Boot 3.4 最低要求 17 |
| Node.js | 18+ | 前端 |
| PostgreSQL | 16 + `pgvector` | 向量库 |
| Docker | 24+（可选） | 一键部署 |
| 大模型 Key | 阿里云百炼 DashScope | 无 Key 也能启动，但 RAG/Agent 不可用 |

### 方式一：Docker（推荐，3 条命令）

```bash
cd deploy
cp .env.example .env          # 填入 DASHSCOPE_API_KEY
docker compose up -d --build
```

启动后访问 <http://localhost>。三个容器：`postgres`（pgvector）、`ma-ai-agent`（后端）、`web`（Nginx）。
端口 `80 / 8123 / 15432` 可在 `.env` 覆盖。详见 [deploy/README.md](deploy/README.md)。

> 国内网络拉取镜像失败？见 [deploy/README.md](deploy/README.md) 的常见问题（FAQ）。

### 方式二：本地开发

```bash
# 1. 初始化数据库
psql -U postgres -f src/main/resources/db/pgvector-init.sql

# 2. 配置 Key（Windows PowerShell 示例）
export DASHSCOPE_API_KEY="sk-xxx"      # PowerShell: $env:DASHSCOPE_API_KEY="sk-xxx"

# 3. 启动后端（默认连 localhost:5432/ma_ai_agent）
./mvnw spring-boot:run

# 4. 启动前端
cd ma-ai-agent-frontend && npm install && npm run dev
```

- 健康检查：<http://localhost:8123/api/health>
- 接口文档：<http://localhost:8123/api/swagger-ui.html>
- 前端：<http://localhost:5173>

> 启动时会异步构建知识库；没有有效 Key 时会跳过并给出告警，**不影响启动**。

### 环境变量

| 变量 | 默认值 | 说明 |
|---|---|---|
| `DASHSCOPE_API_KEY` | 占位值 | 必填，DashScope API Key |
| `SEARCH_API_KEY` | 空 | 可选，联网搜索（SearchAPI） |
| `PG_URL` | `jdbc:postgresql://localhost:5432/ma_ai_agent` | 数据库地址 |
| `PG_USERNAME` / `PG_PASSWORD` | `postgres` / `123456` | **仅本地默认值，生产必须更换** |
| `APP_PROFILE` | `local` | `local` / `memory`（离线）/ `prod` |
| `RAG_VECTOR_STORE` | `pgvector` | `pgvector` / `memory` |
| `RAG_INGEST_ON_STARTUP` | `true` | 启动时构建知识库 |
| `RAG_REINDEX` | `false` | 重建前清空旧向量 |
| `PGVECTOR_DIMENSIONS` | `1536` | 必须与 Embedding 模型一致 |
| `RAG_EMBEDDING_BATCH_SIZE` | `10` | 单批向量化条数（DashScope 上限 25） |
| `CHAT_MODEL` | `qwen-plus` | 对话模型 |
| `TRADE_MAX_STEPS` | `12` | Agent 最大步数 |
| `TERMINAL_ENABLED` | `false` | 是否注册终端命令工具（生产勿开） |

---

## 接口示例

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/ai/power/kb/chat/sync` | 知识库问答（同步，可选 `category`） |
| GET | `/ai/power/kb/chat/sse` | 知识库问答（SSE 流式） |
| GET | `/ai/power/kb/report` | 结构化咨询报告 |
| GET | `/ai/power/trade/agent/chat` | 交易决策 Agent（SSE） |
| POST | `/ai/power/trade/decision` | 交易决策（同步，返回完整步骤） |
| POST | `/ai/admin/reindex` | 重建知识库 |
| GET | `/ai/admin/reindex/status` | 查看上次构建结果 |
| GET | `/health` | 健康检查 |

```bash
# 知识库问答（流式）
curl -N --get "http://localhost:8123/api/ai/power/kb/chat/sse" \
  --data-urlencode "message=江苏工商业峰谷时段怎么划分" \
  --data-urlencode "chatId=demo-1"

# 交易决策
curl -N --get "http://localhost:8123/api/ai/power/trade/agent/chat" \
  --data-urlencode "message=江苏 2025-06-01，合约 10000MWh 均价 420 元/MWh，预测用电 10200MWh，帮我做次日前申报决策" \
  --data-urlencode "province=江苏"
```

---

## 知识库维护

文件放在 `src/main/resources/document/`，命名 `分类-主题.md`，头部声明元信息，**每条问答之间用 `---` 分隔**
（切分粒度靠它，缺了会整篇变成一个片段）：

```markdown
# 电价政策

> 来源：国家发展改革委《关于进一步完善分时电价机制的通知》（发改价格〔2021〕1093号）
> 生效日期：2021-07-26
> 适用范围：全国（各省细则不同）
> 文档类型：qa

#### 工商业用户峰谷时段怎么划分？
答案正文……

---
```

更新后调用 `POST /api/ai/admin/reindex?clearFirst=true` 重建。

---

## 测试

```bash
./mvnw test                                     # 全量（需真实 Key 的用例会自动执行）
./mvnw test -Dtest=SettlementCalculatorToolTest,SpotPriceToolTest,KbSearchToolTest
./mvnw test -Dtest=PgVectorVectorStoreConfigTest  # 需 PostgreSQL，使用测试桩 Embedding
cd ma-power-data-mcp-server && ../mvnw test       # MCP 服务
```

- **38 个后端用例 + 5 个 MCP 用例**；无 API Key 时，依赖真实模型的用例通过环境变量条件自动跳过
- `PgVectorVectorStoreConfigTest` 使用 `FakeEmbeddingModel`，**不消耗大模型额度**

---

## 技术栈

| 组件 | 版本 | 用途 |
|---|---|---|
| Java | 21 | 语言运行时 |
| Spring Boot | 3.4.4 | Web / 配置 / 依赖注入 |
| Spring AI | 1.0.0 | ChatClient、Advisor、VectorStore、Tool Calling、MCP |
| Spring AI Alibaba | 1.0.0.2 | DashScope（通义千问）接入 |
| PostgreSQL + pgvector | 16 / 0.8.6 | 向量存储（HNSW + 余弦距离） |
| Vue 3 + Vite | — | 前端（SSE 流式、Markdown 渲染） |
| Spring AI MCP | 1.0.0 | 独立数据服务（3 个市场数据工具） |
| Maven Wrapper | 3.9.9 | 构建 |

---

## 目录结构

```
ma-ai-agent/
├── src/main/java/com/masen/maaiagent/
│   ├── app/PowerKbApp.java            # 功能①：RAG 应用（记忆 / 检索 / 结构化报告）
│   ├── rag/                           # 文档加载、切分、向量库、查询重写、知识库构建
│   ├── agent/                         # BaseAgent → ReActAgent → ToolCallAgent → PowerTradeAgent
│   ├── tools/                         # 12 个工具（6 通用 + 6 电力业务）
│   ├── controller/                    # REST / SSE 接口 + 统一异常处理
│   └── config/                        # 配置属性、跨域
├── src/main/resources/
│   ├── document/                      # 电力知识库（分类-主题.md）
│   ├── data/                          # 样例行情 CSV
│   └── db/pgvector-init.sql           # 建库 / 建表 / 建索引
├── ma-power-data-mcp-server/          # 电力市场数据 MCP 服务
└──ma-ai-agent-frontend/              # Vue 3 前端
```

---

## FAQ（高频 4 条，完整版见 [docs/FAQ.md](docs/FAQ.md)）

**Q：没有 API Key 能跑吗？**
能启动，但知识库为空、聊天接口会返回鉴权错误。测试套件里大部分用例不依赖 Key，可直接 `./mvnw test`。

**Q：知识库构建报 `The input texts limit 25.`？**
DashScope Embedding 单次最多 25 条，灌库必须分批（本项目默认 10 条/批）。

**Q：Agent 每步都"思考完成 - 无需行动"？**
确认用的是 `.toolCallbacks(...)` 而不是 `.tools(...)`；Spring AI 1.0.0 的 `tools(Object...)` 会把
`ToolCallback[]` 当成普通对象重新解析。

**Q：改了知识文档但检索不到？**
调用 `POST /api/ai/admin/reindex?clearFirst=true`；本地 `application-local.yml` 已设 `reindex=true`。

---

## Roadmap

- [ ] 混合检索（向量 + BM25 + RRF 融合）与 rerank
- [ ] RAG 评估集与自动化回归（TopK 命中率 / 忠实度）
- [ ] 对话记忆外置 Redis，支持多副本
- [ ] `/api/ai/admin/*` 鉴权与限流内置化
- [ ] 更多省份行情数据源与真实接口适配

---

## 贡献

欢迎 Issue / PR：

1. Fork 并新建分支：`git checkout -b feat/your-feature`
2. 提交前本地验证：`./mvnw test` + `cd ma-ai-agent-frontend && npm run build`
3. 不要提交任何密钥（`application-local.yml`、`deploy/.env` 已在 `.gitignore`）
4. PR 描述写清：改了什么、为什么、怎么验证

---

## 致谢

- [Spring AI](https://spring.io/projects/spring-ai) / [Spring AI Alibaba](https://github.com/alibaba/spring-ai-alibaba)
- [pgvector](https://github.com/pgvector/pgvector)
- 知识库内容参考国家发展改革委、国家能源局及各省电力交易中心公开文件

---

## 免责声明

- 电价、市场规则存在时效性与地域差异，回答必须注明出处与生效日期，**最终以当地发改委（能源局）、电力交易中心最新公告为准**。
- 交易决策 Agent 的输出为基于当前数据的情景推演，**不构成交易建议**，不执行任何实际交易指令。
- 内置 `src/main/resources/data/*.csv` 为演示样例数据，结果中标注 `dataSource=sample`，不可作为交易依据。
- 生产环境请通过环境变量注入密钥，关闭终端工具（`TERMINAL_ENABLED=false`）与接口文档。
