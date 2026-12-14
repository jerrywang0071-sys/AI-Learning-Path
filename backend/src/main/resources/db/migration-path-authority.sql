-- 已有库仅在关闭 JPA 自动更新且缺少此列时执行。已有路径不回填来源。
ALTER TABLE learning_paths ADD COLUMN source_job_id VARCHAR(36) NULL;
CREATE UNIQUE INDEX uq_learning_paths_source_job ON learning_paths (source_job_id);
