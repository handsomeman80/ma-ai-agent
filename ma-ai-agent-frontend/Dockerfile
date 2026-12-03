# ============================================================
# 电力行业 AI 应用（ma-ai-agent）前端镜像
# 构建阶段：Node 打包；运行阶段：Nginx 托管静态资源 + 反代 /api
# 构建：docker build -t ma-ai-agent-web:latest .
# ============================================================

# ---------- 构建阶段 ----------
FROM node:20-alpine AS build
WORKDIR /app

# 先装依赖，利用层缓存（package-lock 不变时不重复安装）
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund

# 再拷贝源码构建
COPY . .
RUN npm run build

# ---------- 运行阶段 ----------
FROM nginx:1.27-alpine

# 后端地址由环境变量注入（compose 里设为 http://ma-ai-agent:8123）
ENV API_UPSTREAM=http://ma-ai-agent:8123 \
    NGINX_ENVSUBST_FILTER=^API_UPSTREAM$ \
    TZ=Asia/Shanghai

# 使用模板：nginx 官方镜像启动时用 envsubst 渲染到 /etc/nginx/conf.d/default.conf
COPY nginx/docker.conf.template /etc/nginx/templates/default.conf.template

COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 80

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
    CMD wget -q --spider http://127.0.0.1/ || exit 1
