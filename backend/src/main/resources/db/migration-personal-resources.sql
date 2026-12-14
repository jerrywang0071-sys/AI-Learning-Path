-- 已有数据库仅在关闭 JPA 自动更新时执行。个人收藏与公共资源独立存储。
CREATE TABLE IF NOT EXISTS personal_resources (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  url_hash VARCHAR(64) NOT NULL,
  resource_json TEXT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  CONSTRAINT uk_personal_resource_url UNIQUE (user_id, url_hash),
  FOREIGN KEY (user_id) REFERENCES users(id)
);
