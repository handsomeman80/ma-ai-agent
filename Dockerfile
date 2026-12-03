# ============================================================
# 电力行业 AI 应用（ma-ai-agent）后端镜像
# 多阶段构建：构建阶段用 Maven，运行阶段只保留 JRE + jar
# 构建：docker build -t ma-ai-agent:latest .
# ============================================================

# ---------- 构建阶段 ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# 先只拷贝 pom，利用 Docker 层缓存：pom 不变时不会重复下载依赖
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

# 再拷贝源码并打包（跳过测试，测试在 CI 阶段单独跑）
COPY src ./src
RUN mvn -B -q clean package -DskipTests

# ---------- 运行阶段 ----------
FROM eclipse-temurin:21-jre-alpine

# curl 用于容器健康检查；tzdata 用于正确时区
# 中文 PDF 依赖 itext 自带的 font-asian，无需系统字体
RUN apk add --no-cache curl tzdata \
    && addgroup -S app \
    && adduser -S -G app app

ENV TZ=Asia/Shanghai \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai"

WORKDIR /app

# 非 root 用户运行
COPY --from=build /build/target/ma-ai-agent-0.0.1-SNAPSHOT.jar /app/app.jar
RUN mkdir -p /app/tmp/power/report /app/tmp/power/file /app/tmp/power/download \
    && chown -R app:app /app
USER app

EXPOSE 8123

# 健康检查：/api/health 返回 ok
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
    CMD curl -fsS http://127.0.0.1:8123/api/health || exit 1

# profile 由环境变量 APP_PROFILE 控制（compose 里设为 prod）
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
