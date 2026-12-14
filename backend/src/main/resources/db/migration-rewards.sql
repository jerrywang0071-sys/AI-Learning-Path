-- 仅在关闭 JPA 自动更新时执行。旧 user_app_states.coins 作为新账户的期初余额。
CREATE TABLE IF NOT EXISTS reward_accounts (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL UNIQUE,
  coins INT NOT NULL,
  timer_revision BIGINT NOT NULL,
  study_minutes INT NOT NULL,
  break_minutes INT NOT NULL,
  sessions INT NOT NULL,
  on_break BOOLEAN NOT NULL,
  remaining_millis BIGINT NOT NULL,
  started_at_millis BIGINT NULL,
  FOREIGN KEY (user_id) REFERENCES users(id)
);

CREATE TABLE IF NOT EXISTS reward_events (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  event_key VARCHAR(64) NOT NULL,
  coin_delta INT NOT NULL,
  balance_after INT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  CONSTRAINT uk_reward_event UNIQUE (user_id, event_key),
  FOREIGN KEY (user_id) REFERENCES users(id)
);
