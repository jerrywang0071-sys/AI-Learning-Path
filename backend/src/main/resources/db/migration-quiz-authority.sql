-- 仅在已有数据库关闭 ddl-auto=update 时执行。旧成绩没有出题凭证，不能解锁路径。
ALTER TABLE quiz_attempts ADD COLUMN job_id VARCHAR(36) NULL;
ALTER TABLE quiz_attempts ADD COLUMN path_id BIGINT NULL;
ALTER TABLE quiz_attempts ADD COLUMN node_id BIGINT NULL;
ALTER TABLE quiz_attempts ADD COLUMN passed BOOLEAN NULL;
CREATE UNIQUE INDEX uq_quiz_attempts_job_id ON quiz_attempts (job_id);
