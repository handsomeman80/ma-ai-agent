# 电力行业 AI 项目改造约束

## 技术栈（不可更改）
- Java 21 + Spring Boot 3.x
- Spring AI（接入 DeepSeek 或通义千问，OpenAI 兼容模式）
- PGvector 作为向量数据库
- MCP 服务沿用 Spring AI MCP 实现

## 改造边界
- 不引入新的 AI 框架（不换 LangChain4j，不迁 Node.js）
- 不改变现有的 RAG / Tool Calling / Agent 核心流程
- 只替换：业务领域词、Prompt 内容、知识库文档、工具的业务逻辑
- 所有“鱼皮”改成“麻先森”，“yu-ai”改成“ma-ai”

## 构建与验证命令
- 编译：`./mvnw compile`
- 测试：`./mvnw test`
- 启动：`./mvnw spring-boot:run`

## 禁止操作
- 不要修改 `pom.xml` 中 Spring AI 相关依赖版本
- 不要删除现有的单元测试，只能新增或修改断言内容