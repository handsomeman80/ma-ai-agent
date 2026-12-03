-- ============================================================
-- 电力行业 AI 平台 —— PgVector 初始化脚本
-- 适用：PostgreSQL 16 + pgvector 0.8.x
-- 执行：psql -U postgres -f db/pgvector-init.sql
-- ============================================================

-- 1. 创建数据库（已存在则跳过）
SELECT 'CREATE DATABASE ma_ai_agent WITH ENCODING ''UTF8'''
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'ma_ai_agent')\gexec

-- 2. 连接到业务库（psql 元命令；若用其他客户端请手动切换连接）
\c ma_ai_agent

-- 3. 安装扩展
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS vector;
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- 4. 向量表
-- 说明：应用开启 app.rag.initialize-schema=true 时会自动创建该表；
-- 生产环境建议由 DBA 预先执行本段，并把 initialize-schema 设为 false。
CREATE TABLE IF NOT EXISTS public.vector_store (
    id        uuid DEFAULT uuid_generate_v4() PRIMARY KEY,
    content   text,
    metadata  json,
    embedding vector(1536)
);

-- 5. HNSW 索引（余弦距离，与 PgVectorStore 配置保持一致）
CREATE INDEX IF NOT EXISTS spring_ai_vector_index
    ON public.vector_store USING hnsw (embedding vector_cosine_ops);

-- 6. 校验
-- SELECT count(*) FROM public.vector_store;
-- SELECT metadata->>'category', count(*) FROM public.vector_store GROUP BY 1 ORDER BY 2 DESC;
