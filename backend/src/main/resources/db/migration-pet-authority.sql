-- 已有库关闭 JPA 自动更新时按需执行。保留原始数值，首次服务端访问时开始计时。
ALTER TABLE pet_states ADD COLUMN hp_fraction INT NOT NULL DEFAULT 0;
ALTER TABLE pet_states ADD COLUMN hunger_fraction INT NOT NULL DEFAULT 0;
ALTER TABLE pet_states ADD COLUMN thirst_fraction INT NOT NULL DEFAULT 0;
ALTER TABLE pet_states ADD COLUMN mood_fraction INT NOT NULL DEFAULT 0;
ALTER TABLE pet_states ADD COLUMN last_tick BIGINT NULL;
ALTER TABLE pet_states ADD COLUMN sick_since BIGINT NULL;
ALTER TABLE pet_states ADD COLUMN sickness_seed BIGINT NULL;
ALTER TABLE pet_states ADD COLUMN last_goal_date DATE NULL;
ALTER TABLE pet_states ADD COLUMN revival_days INT NOT NULL DEFAULT 0;
ALTER TABLE pet_states ADD COLUMN action_version BIGINT NOT NULL DEFAULT 0;
