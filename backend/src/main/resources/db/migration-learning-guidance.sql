-- 已有 MySQL 或兼容 MySQL 的 H2 库关闭了 JPA 自动更新时，按需执行缺少的列。
-- 默认 ddl-auto=update 自动建列，新安装无需手动执行。
ALTER TABLE learning_paths ADD COLUMN goal_json LONGTEXT NULL;
ALTER TABLE learning_nodes ADD COLUMN task_json LONGTEXT NULL;
ALTER TABLE learning_nodes ADD COLUMN study_json LONGTEXT NULL;
ALTER TABLE learning_nodes ADD COLUMN resource_warning TEXT NULL;
