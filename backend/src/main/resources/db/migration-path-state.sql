-- 学习路径与用户 app-state 新增列显式迁移脚本（评审 W1-03）
-- 适用：已有存量库（learning_paths / user_app_states 表已存在）升级到带修订号与更新序列的新版本。
-- 新装库无需执行：由 JPA ddl-auto 自动建表。
-- 列名与 JPA 命名策略（camelCase -> snake_case）一致；执行前请备份并确认表名与实际 schema 一致。
ALTER TABLE learning_paths ADD COLUMN revision BIGINT NOT NULL DEFAULT 0;
ALTER TABLE learning_paths ADD COLUMN last_update_sequence BIGINT NOT NULL DEFAULT 0;
ALTER TABLE learning_paths ADD COLUMN scope_profile_json TEXT NULL;
ALTER TABLE user_app_states ADD COLUMN revision BIGINT NOT NULL DEFAULT 0;
ALTER TABLE user_app_states ADD COLUMN last_update_sequence BIGINT NOT NULL DEFAULT 0;
