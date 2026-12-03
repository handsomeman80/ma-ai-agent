# Docker Compose 部署手册（幂等 · 可回滚）

> 本文对应 `deploy/` 目录下的三个文件：
> `docker-compose.yml`、`.env.example`、`init/01-init.sql`。
> 全程约 15 分钟（首次拉镜像/下载 Maven 依赖较慢）。

---

## 一、前置条件

| 项 | 要求 | 检查命令 |
|---|---|---|
| Docker | Docker Desktop 4.x / Docker Engine 24+ | `docker version` |
| Compose | v2（`docker compose`，注意中间是空格） | `docker compose version` |
| Windows | 需启用 WSL2（Docker Desktop 会引导） | `wsl --status` |
| 内存 | ≥ 4 GB 空闲（构建期 Maven + 运行期 JVM + PG） | 任务管理器 |
| 磁盘 | ≥ 5 GB（镜像 + 数据卷） | — |
| 端口 | 80 / 8123 / 15432 未被占用 | 见「六、端口冲突」 |

> 本机若已有 PostgreSQL 占用 5432 **不影响**：容器默认映射到宿主机 15432。

---

## 二、第一次部署（7 步）

### 1. 准备环境变量

```powershell
# Windows PowerShell
cd D:\ma-ai-agent\ma-ai-agent-master\deploy
Copy-Item .env.example .env
notepad .env            # 填入 DASHSCOPE_API_KEY
```

```bash
# Linux / macOS
cd ~/ma-ai-agent-master/deploy
cp .env.example .env && vi .env
```

`.env` 最少只需要填一行：

```ini
DASHSCOPE_API_KEY=sk-你的Key
```

### 2. 构建并启动

```bash
docker compose up -d --build
```

首次会依次：拉取 `pgvector/pgvector:pg16`、`maven`、`eclipse-temurin`、`node`、`nginx` 镜像 → 构建后端（下载 Maven 依赖）→ 构建前端（`npm ci`）→ 启动。

### 3. 观察启动状态

```bash
docker compose ps
```

期望 3 个服务都变成 `healthy`（app 的 `start_period` 是 90 秒，耐心等）：

```
NAME           STATUS
ma-postgres    Up (healthy)
ma-ai-agent    Up (healthy)
ma-web         Up (healthy)
```

### 4. 看后端日志确认知识库构建

```bash
docker compose logs -f ma-ai-agent
```

关键日志：

```
电力知识库使用 PgVector 向量库：schema=public，table=vector_store，dimensions=1536 ...
电力知识库加载汇总：7 个文件，60 个知识片段
知识库构建完成：IngestResult[segments=60, vectorStore=pgvector, elapsedMillis=...]
Tomcat started on port 8123 (http) with context path '/api'
```

### 5. 验证

```bash
curl http://localhost/api/health                 # 走 Nginx → 后端
curl http://localhost:8123/api/health            # 直连后端（若映射了 APP_PORT）
docker compose exec ma-ai-agent curl -s http://127.0.0.1:8123/api/health
```

浏览器打开 <http://localhost> → 应看到「麻先森电力 AI 平台」首页。

### 6. 验证两条链路

1. 打开 **电力行业知识库**，问「江苏工商业峰谷时段怎么划分」→ 应返回带出处的回答；
2. 打开 **电力交易决策助手**，输入：
   > 江苏 2025-06-01，合约 10000MWh 均价 420 元/MWh，预测用电 10200MWh，帮我做次日前申报决策
   应看到 4~5 步工具调用 + 结尾 `【决策结论】`。

### 7. 确认数据落库

```bash
docker compose exec postgres psql -U postgres -d ma_ai_agent \
  -c "select metadata->>'category' as category, count(*) from vector_store group by 1 order by 2 desc;"
```

期望 5 个分类、合计 60 条左右。

---

## 三、日常运维

### 3.1 常用命令

| 目的 | 命令 |
|---|---|
| 查看状态 | `docker compose ps` |
| 跟踪日志 | `docker compose logs -f --tail=200` |
| 只看后端 | `docker compose logs -f ma-ai-agent` |
| 重启后端 | `docker compose restart ma-ai-agent` |
| 停止（保留数据） | `docker compose down` |
| 停止并删数据卷 | `docker compose down -v` ⚠️ 知识库会丢 |
| 进入容器 | `docker compose exec ma-ai-agent sh` |
| 重建知识库 | `curl -X POST "http://localhost:8123/api/ai/admin/reindex?clearFirst=true"` |
| 查看构建状态 | `curl http://localhost:8123/api/ai/admin/reindex/status` |

### 3.2 重建知识库（改了 document/*.md 之后）

```bash
# 方式一：调接口（推荐，无需重启）
curl -X POST "http://localhost:8123/api/ai/admin/reindex?clearFirst=true"

# 方式二：重启 + 强制重建
#   在 .env 里设置 RAG_REINDEX=true，然后：
docker compose up -d ma-ai-agent
```

### 3.3 数据备份 / 恢复

```bash
# 备份（导出为自定义格式）
docker compose exec -T postgres pg_dump -U postgres -Fc ma_ai_agent > backup_$(date +%F).dump

# 恢复
docker compose exec -T postgres pg_restore -U postgres -d ma_ai_agent --clean < backup_2026-12-01.dump
```

> 知识库可由文档重建，**备份的主要价值是保留历史/审计数据**；如需快速恢复，重建向量库比恢复 dump 更快。

### 3.4 更新版本

```bash
git pull
cd deploy
docker compose build ma-ai-agent web
docker compose up -d
```

指定版本号便于回滚（`.env` 里 `APP_VERSION=1.0.0`）：

```bash
docker compose build --build-arg VERSION=1.0.0
docker tag ma-ai-agent:latest ma-ai-agent:1.0.0
```

### 3.5 回滚

```bash
# 方式一：镜像标签回退（推荐）
docker compose down
docker tag ma-ai-agent:1.0.0 ma-ai-agent:latest
docker compose up -d

# 方式二：代码回退
git checkout <上一个提交>
docker compose up -d --build
```

### 3.6 清理磁盘

```bash
docker system df                    # 看占用
docker image prune -f               # 清理悬空镜像
docker builder prune -f             # 清理构建缓存（构建慢时会重新下载依赖）
```

---

## 四、端口与网络说明

```
宿主机                          容器网络（ma-ai-agent 默认网络）
localhost:80     ───────────►  web:80        （Nginx：静态资源 + /api 反代）
localhost:8123   ───────────►  ma-ai-agent:8123（Spring Boot，可删掉该映射）
localhost:15432  ───────────►  postgres:5432 （数据库，可删掉该映射）
                                     ▲
                     web 通过 http://ma-ai-agent:8123 访问后端
                     app 通过 jdbc:postgresql://postgres:5432/ma_ai_agent 访问数据库
```

- 容器之间用**服务名**互通，不需要知道 IP；
- `web` 的 `API_UPSTREAM=http://ma-ai-agent:8123` 会渲染进 Nginx 模板；
- 只给 `web` 暴露 80 即可对外；`8123`/`15432` 的映射是为了调试，生产可删除。

---

## 五、验证清单（上线前逐条打勾）

- [ ] `docker compose ps` 三个服务均 `healthy`
- [ ] `curl http://localhost/api/health` 返回 `ok`
- [ ] 首页可打开，两个功能页可对话
- [ ] 知识库问答返回**带出处**的答案
- [ ] 交易 Agent 输出含 `【决策结论】` 与免责声明
- [ ] `docker compose logs ma-ai-agent` 无 `ERROR` 栈（首次构建的 embedding 告警除外）
- [ ] `vector_store` 行数 ≈ 60
- [ ] `.env` 未被提交（`git status` 看不到）

---

## 六、常见问题（FAQ）

**Q1：`docker compose up` 报 `port is already allocated`**
宿主机端口被占用。改 `.env` 里的端口即可：
`WEB_PORT=8080`、`APP_PORT=18123`、`PG_HOST_PORT=15433`。
Windows 查占用：`netstat -ano | findstr :80`，再 `taskkill /PID <pid> /F`。

**Q2：`ma-ai-agent` 一直 `unhealthy`**
① 看日志 `docker compose logs ma-ai-agent`；
② 最常见是数据库没起来（`depends_on` 健康检查会等，但首次 init 脚本较慢）；
③ 其次是没有 Key：日志会提示「未配置有效的 DASHSCOPE_API_KEY，跳过启动时知识库构建」——
   此时应用是健康的，只是知识库为空；
④ 若端口被占用导致启动失败，日志里有 `Port 8123 was already in use`。

**Q3：`docker compose up` 报拉取镜像失败（国内网络必看）**

典型报错：

```
failed to resolve reference "docker.io/pgvector/pgvector:pg16":
dialing registry-1.docker.io:443 ... A connection attempt failed because
the connected party did not properly respond after a period of time
```

**根因**：Docker Hub（`registry-1.docker.io`）在部分网络环境不可达，不是配置或代码问题。

**修复：配置镜像加速器**（只需一次，`docker pull` 和 Dockerfile 的 `FROM` 都会走它）。

打开 Docker Desktop → `Settings` → `Docker Engine`，在 JSON 里追加 `registry-mirrors`：

```json
{
  "builder": { "gc": { "defaultKeepStorage": "20GB", "enabled": true } },
  "experimental": false,
  "registry-mirrors": [
    "https://docker.1ms.run",
    "https://docker.1panel.live",
    "https://docker.m.daocloud.io"
  ]
}
```

或直接编辑 `%USERPROFILE%\.docker\daemon.json`（Windows）/ `~/.docker/daemon.json`（Linux），然后
**Apply & restart**（Windows 也可退出 Docker Desktop 后重新打开）。

验证：

```bash
docker info | grep -A3 "Registry Mirrors"
docker pull nginx:1.27-alpine        # 能拉下来说明加速器生效
```

> 说明：镜像加速器是第三方服务，可用性会变化；某个源报错就换下一个（常见候选：
> `docker.1ms.run`、`docker.1panel.live`、`docker.m.daocloud.io`、`docker.xuanyuan.me`、`hub.rat.dev`）。
> 企业内网也可改用 Nexus/Harbor 自建代理。

如果无法修改 Docker 守护进程配置，可退化为**给镜像名加前缀**（把 `deploy/docker-compose.yml` 和两个
Dockerfile 里的 `image:`/`FROM` 都加上镜像站前缀），例如 `docker.1ms.run/pgvector/pgvector:pg16`。

---

**Q4：改了 `init/01-init.sql` 但没生效**
`docker-entrypoint-initdb.d` **只在数据卷为空时执行一次**。要重新初始化：

```bash
docker compose down -v          # ⚠️ 会删除数据库数据
docker compose up -d
```

或手动执行：`docker compose exec -T postgres psql -U postgres -d ma_ai_agent < init/01-init.sql`

**Q5：想连数据库看看（DBeaver/Navicat）**
主机 `localhost`，端口 `15432`，库 `ma_ai_agent`，用户 `postgres`，密码见 `.env`。

**Q6：Swagger 打开是 404**
`prod` profile 关闭了接口文档（安全考虑）。临时查看：
`docker compose exec ma-ai-agent sh -c "java -jar /app/app.jar --spring.profiles.active=local"` 不推荐；
更简单：本地用 `APP_PROFILE=local` 起后端，或用 `curl http://localhost:8123/api/v3/api-docs` 前先把
`application-prod.yml` 的 `springdoc.api-docs.enabled` 改为 `true` 再重启。

**Q7：SSE 不是逐字输出，而是一次性出来**
Nginx 必须关闭缓冲——`nginx/docker.conf.template` 已包含 `proxy_buffering off`；
如果你在外层又套了一层网关（如公司统一入口），同样需要关闭缓冲。

**Q8：容器时区不对 / 日志时间差 8 小时**
compose 已设 `TZ=Asia/Shanghai`，镜像也装了 tzdata；
若仍不对，检查宿主机 Docker Desktop 的时区设置。

**Q9：构建特别慢**
首次构建需下载 Maven 依赖（数百 MB）。后续改代码会命中 `pom.xml` 层缓存；
若被 `docker builder prune` 清了缓存，会重新下载。

**Q10：想换 Embedding 模型（维度变了）**
① 改 `.env` 的 `PGVECTOR_DIMENSIONS`；
② 改 `init/01-init.sql` 的 `vector(1536)`；
③ `docker compose down -v` 重建数据卷（或手动 `DROP TABLE vector_store`）；
④ `docker compose up -d`。

**Q11：如何只重启前端（改了 Vue）**
前端是构建进镜像的静态文件，需要重新构建：
`docker compose build web && docker compose up -d web`。

**Q12：PowerShell 里 `docker compose up` 报一堆红字、退出码 1，是不是失败了？**
Docker Compose 把构建进度输出到 **stderr**，PowerShell 会把它显示成 `NativeCommandError`，
**这不是失败**。判断是否成功只看两件事：

```bash
docker compose ps                 # 三个服务都是 Up (healthy)
curl http://localhost/api/health  # ok
```

> 本次实测：构建最后输出 `exit code 1`，但容器均已 `Started`，服务完全正常。

---

## 七、生产加固清单

- [ ] 只对外暴露 `web:80`（删掉 app/postgres 的 ports 映射）
- [ ] 前面再加一层 HTTPS（Nginx 配证书，或云负载均衡终止 TLS）
- [ ] `.env` 权限收紧（`chmod 600`），或改用 Docker Secret / 云密钥管理
- [ ] `PG_PASSWORD` 换成强密码，数据库不对公网暴露
- [ ] 关闭 `POST /api/ai/admin/*` 的公网访问（网关层限制内网）
- [ ] 保留 `TERMINAL_ENABLED=false`（compose 已写死）
- [ ] 日志驱动限制大小（compose 已配 `max-size=20m, max-file=3`）
- [ ] 定期备份数据卷；或把 PG 换成云数据库（只改 `PG_URL`）
- [ ] 监控：`/api/health` 探针 + 外部拨测；后续可加 actuator/Prometheus

---

## 八、和「单机裸部署」的区别

| 项 | 单机裸部署 | Docker Compose |
|---|---|---|
| Nginx 配置 | `ma-ai-agent-frontend/nginx.conf`（反代 `127.0.0.1:8123`） | `nginx/docker.conf.template`（反代 `ma-ai-agent:8123`） |
| 数据库 | 宿主机 PostgreSQL | 容器 `pgvector/pgvector:pg16`，映射 15432 |
| 配置来源 | 环境变量 / `application-local.yml` | `deploy/.env` |
| 升级方式 | 替换 jar + 重启 | `docker compose build && up -d` |
| 隔离性 | 依赖宿主机环境 | 环境完全一致 |

