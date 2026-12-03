# 麻先森电力 AI 平台 · 前端

基于 Vue 3 + Vite 的前端，对接后端的两个能力：

- **电力行业知识库**（`/power/kb`）：`GET /api/ai/power/kb/chat/sse`
- **电力交易决策 Agent**（`/power/trade`）：`GET /api/ai/power/trade/agent/chat`

## 本地开发

```bash
npm install
npm run dev      # 默认 http://localhost:5173，接口指向 http://localhost:8123/api
```

## 构建与部署

```bash
npm run build    # 产物在 dist/
docker build -t ma-ai-agent-frontend .
```

`nginx.conf` 中 `/api/` 反向代理默认指向 `http://ma-ai-agent:8123/api/`，请按实际部署环境调整；
SSE 相关配置（`proxy_buffering off`、`proxy_read_timeout 600s`）已保留。

## 页面说明

| 路径 | 页面 | 说明 |
|---|---|---|
| `/` | 首页 | 两个能力入口 |
| `/power/kb` | 电力行业知识库 | 支持分类过滤、流式回答 |
| `/power/trade` | 电力交易决策助手 | 展示 Agent 每一步执行结果与免责声明 |
| `/love-master` | 重定向 | 兼容旧链接 → `/power/kb` |
| `/super-agent` | 重定向 | 兼容旧链接 → `/power/trade` |
