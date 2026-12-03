-- ============================================================
-- 容器首次启动时自动执行（数据库已由 POSTGRES_DB 创建）
-- 对应应用配置：app.rag.initialize-schema=false（prod 已关闭自动建表）
-- 注意：本脚本只会在 pgdata 数据卷为空时执行一次！
-- ============================================================

-- 1. 扩展
CREATE EXTENSION IF NOT EXISTS vector;          -- 向量类型与 HNSW 索引
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";    -- uuid_generate_v4()
CREATE EXTENSION IF NOT EXISTS pg_trgm;        -- 模糊匹配（知识库检索辅助）

-- 2. 向量表（与 Spring AI PgVectorStore 默认结构一致）
--    ⚠️ 维度必须与 Embedding 模型一致：
--       text-embedding-v1 = 1536；text-embedding-v3/v4 常见 1024
--    换模型时：DROP TABLE vector_store; 改这里的维度；同步改 .env 的 PGVECTOR_DIMENSIONS
CREATE TABLE IF NOT EXISTS public.vector_store (
    id        uuid DEFAULT uuid_generate_v4() PRIMARY KEY,
    content   text,
    metadata  json,
    embedding vector(1536)
);

-- 3. HNSW 索引（余弦距离，与 PgVectorVectorStoreConfig 保持一致）
CREATE INDEX IF NOT EXISTS spring_ai_vector_index
    ON public.vector_store USING hnsw (embedding vector_cosine_ops);

-- 4. 自检（部署后可用 psql 执行）
-- SELECT count(*) FROM public.vector_store;
-- SELECT metadata->>'category', count(*) FROM public.vector_store GROUP BY 1 ORDER BY 2 DESC;
