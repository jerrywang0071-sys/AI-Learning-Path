-- 手动管理表结构时使用。expires_at 为 UTC Unix 秒，refresh_id 只保存随机标识。
CREATE TABLE IF NOT EXISTS auth_sessions (
  id VARCHAR(36) PRIMARY KEY,
  user_id BIGINT NOT NULL,
  refresh_id VARCHAR(36) NOT NULL,
  expires_at BIGINT NOT NULL,
  CONSTRAINT fk_session_user FOREIGN KEY (user_id) REFERENCES users(id),
  INDEX idx_session_user_expiry (user_id, expires_at)
);
