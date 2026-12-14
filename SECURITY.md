# 安全与本地数据

## 应用密钥

首次使用开发配置前，在仓库根目录运行 `npm run init:dev`。脚本用系统随机源生成两份各 32 字节的独立密钥，写入 `backend/data/dev-secrets.properties`。再次执行会保留原文件。后端从 `backend/` 工作目录加载该文件，也可由环境变量提供密钥。

| 配置项 | 用途 | 更换时的影响 |
| --- | --- | --- |
| `APP_JWT_SECRET` | 签发和校验登录令牌 | 旧令牌失效，用户需要重新登录 |
| `APP_ENCRYPTION_KEY` | 加密保存在数据库中的供应商 API Key | 原密钥缺失时，旧数据无法正常解密 |

已有数据库应沿用对应的加密密钥。将密钥单独备份到受限位置。生产环境通过独立的环境变量配置，详见[部署说明](docs/PUBLIC_DEPLOYMENT.md)。

## 用户数据

- 登录密码以 BCrypt 哈希存储。登录用户在应用中设置自己的模型 API Key，后端使用 AES-GCM 加密保存。
- AI 生成和外部资源请求可能会向相应服务发送学习内容。避免在主题、资料和提示词中填写不必要的个人信息。
- 开发环境默认只监听本机回环地址。不要把数据库、上传目录、日志、管理端点和调试服务直接发布到公网。

## 分享前检查

- 保持 `.env*`、`backend/data/`、上传文件、日志和运行报告在版本控制之外。手动打包时也要排除这些目录。
- 提交前检查暂存区，避免把真实 API Key、访问令牌、数据库密码、签名链接和带账号信息的截图放入仓库。
- 如发现凭据已泄露，先在相应平台撤销或轮换凭据，再检查访问记录和历史提交。参见 [GitHub 的敏感数据处理说明](https://docs.github.com/zh/authentication/keeping-your-account-and-data-secure/removing-sensitive-data-from-a-repository)。
