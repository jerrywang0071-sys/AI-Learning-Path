# AI 个性化学习路径系统

选择「学课程」按知识点学习，或选择「做项目」，从想实现的成果倒推需要掌握的知识。项目面向学生和自学者，提供学习资源、节点测验、学习统计、番茄钟、MBTI 学习偏好和宠物陪伴。

系统由 React + Vite 网页前端和 Spring Boot 后端组成，支持 PWA。后端使用 Spring Security 和 JPA。前后端均可在本机运行，AI 生成和外部资源搜索需要联网。模型调用使用你自己的供应商 API Key。

## 本地启动

以下示例使用 Windows PowerShell。准备 Node.js 22 或 24、JDK 21 和 Maven，确保 `JAVA_HOME` 指向 JDK，`node`、`npm` 和 `mvn` 已加入 PATH。npm 和 Maven 的缓存目录可以按本机环境配置。

在仓库根目录安装依赖，并为本机开发环境生成两份独立密钥。

```powershell
npm.cmd ci
npm.cmd run init:dev
```

`init:dev` 仅在首次运行时创建 `backend/data/dev-secrets.properties`，以后保留已有文件。JWT 登录令牌和数据库中的模型 API Key 分别依赖这两份密钥。也可直接设置 `APP_JWT_SECRET` 和 `APP_ENCRYPTION_KEY` 两个环境变量，环境变量优先。

如果你在接入已有数据库，先确认持有原有加密密钥。新生成的加密密钥无法解密旧记录。详见[安全说明](SECURITY.md)。

### 1. 选择一种数据库启动后端

数据库由后端启动配置决定。浏览器设置里没有数据库切换选项。

| 方式 | 适用场景 | 重启后保留记录 |
| --- | --- | --- |
| H2 文件库 | 单机使用，跳过 MySQL 安装和账号配置 | 保留 |
| MySQL | 已有开发库，或需要和 MySQL 部署环境一致 | 保留 |

#### H2 文件库

在仓库根目录打开 PowerShell，执行下面的命令。后端运行包包含 H2 驱动，启动时使用 `dev` 配置。

```powershell
$aigcH2Dir = (New-Item -ItemType Directory -Path '.\backend\data\h2-local' -Force).FullName
$aigcH2File = (Join-Path $aigcH2Dir 'knowledge_path').Replace('\', '/')
$env:SPRING_DATASOURCE_URL = "jdbc:h2:file:$aigcH2File;MODE=MySQL;DATABASE_TO_LOWER=TRUE;WRITE_DELAY=0"
$env:APP_PET_UPLOAD_DIR = Join-Path $aigcH2Dir 'pets'
$env:APP_LOG_FILE = Join-Path $aigcH2Dir 'backend.log'

$aigcBootArgs = '--spring.profiles.active=dev --server.address=127.0.0.1 --server.port=8080 --spring.datasource.driver-class-name=org.h2.Driver --spring.datasource.username=sa --spring.datasource.password='

Push-Location .\backend
try {
    mvn "-Dspring-boot.run.arguments=$aigcBootArgs" spring-boot:run
} finally {
    Pop-Location
}
```

数据库保存在 `backend/data/h2-local/knowledge_path.mv.db`。重启时使用同一个路径即可继续使用原账号和学习记录。`WRITE_DELAY=0` 让 H2 在提交时同步写入，频繁写入时可能增加延迟。请用 `Ctrl+C` 正常停止服务。备份时一并保留数据库、`pets/` 上传目录和原有应用加密配置。已有 MySQL 数据需要单独迁移。

#### MySQL

`npm run backend:dev` 默认使用 MySQL，连接 `127.0.0.1:3306/knowledge_path`。先启动 MySQL、创建数据库，并准备有权访问该库的账号。完成上方的密钥初始化后，请在一个新的 PowerShell 窗口从仓库根目录启动，避免沿用上面的 H2 环境变量。

```powershell
$env:SERVER_ADDRESS = '127.0.0.1'
$env:SERVER_PORT = '8080'
$env:MYSQL_USERNAME = Read-Host 'MySQL 用户名'
$env:MYSQL_PASSWORD = [System.Net.NetworkCredential]::new(
    '', (Read-Host 'MySQL 密码' -AsSecureString)
).Password

npm.cmd run backend:dev
```

数据库名称或连接地址不同时，在启动前设置 `MYSQL_HOST`、`MYSQL_PORT` 或 `MYSQL_DATABASE`。使用已有数据时，沿用原应用的密钥配置，避免已保存的模型 API Key 无法解密。

### 2. 启动前端

后端启动后，打开[健康检查](http://127.0.0.1:8080/actuator/health)。收到 `{"status":"UP"}` 后，在另一个 PowerShell 窗口从仓库根目录运行以下命令。

```powershell
npm.cmd run dev
```

浏览器访问 [http://127.0.0.1:5173/](http://127.0.0.1:5173/)。Vite 将 `/api` 和 `/actuator` 代理到后端 `8080` 端口。使用期间保持两个窗口运行，退出时分别按 `Ctrl+C`。

## 第一次使用

1. 在页面注册并登录应用账号。在设置中选择模型，保存对应供应商的 API Key。应用按供应商加密保存 Key。可选模型见[模型目录](src/data/modelCatalog.js)。
2. 选「学课程」并输入「高等数学函数」等主题，按顺序学习。通过节点测验或开放任务即可继续。
3. 选「做项目」时，描述希望独立完成的事情，例如「画出 Fly-Buck 拓扑，讲清它和 Buck 的区别」。选定学习深度，比较方案或自填路线。起点诊断不计分，可以答「不知道」或跳过。
4. 项目路线会标出依赖关系。任选已解锁任务，查看资料或「AI 讲解与例题」。遇到困难可点「我看不懂」，补习后返回原任务。资源库支持文档、课程和视频。「精选参考」标注人工收录的链接。
5. 项目中的选择题只用于练习。打开「提交成果」查看标准，提交解题过程、代码或设计说明。逐项满足标准后解锁后续任务，未通过时可按反馈修改。「调整目标」会另建对话，可以参考已完成的能力。

辅导支持粘贴文字、导入 TXT 或 Markdown 片段，以及附一张不超过 2 MB 的 PNG 或 JPEG 图片。提交的材料会发送给所选模型，附图需要支持图像输入的模型。AI 评阅提供学习反馈，不能代替实物检查或代码运行。每次生成、补习和评阅都可能产生模型费用。

### 升级已有数据库

开发环境默认自动更新表结构。关闭自动更新的已有数据库，请在启动新版后端前按[迁移脚本](backend/src/main/resources/db/migration-learning-guidance.sql)补齐缺少的列。已有课程可以继续使用。

宠物支持普通 PNG、JPEG、WebP 和 GIF 图片。PetDex 图集为 `1536 × 1872` 像素、8 列 9 行，可直接导入 PNG 或 WebP，也可导入包含 `pet.json` 和图集的 ZIP。登录后素材保存到后端，未登录时素材保存在当前浏览器的 IndexedDB 中。

## 开发与维护

| 内容 | 位置或命令 |
| --- | --- |
| 前端页面、服务和模型设置 | [`src/`](src/) |
| 后端业务和数据库配置 | [`backend/`](backend/) |
| 前端生产构建 | `npm.cmd run build` |
| 后端打包 | 在 `backend/` 中运行 `mvn package` |
| 预览可清理的构建产物 | 在仓库根目录运行 `.\scripts\clean-temp.ps1` |

清理脚本只适用于 Git 工作区。直接解压源码包也可以运行前后端。需要清理构建产物时可以加 `-Apply`，脚本会列出当次候选文件并等待输入 `DELETE`。数据库和上传目录在清理范围之外。

| 用途 | API |
| --- | --- |
| 注册、登录 | `POST /api/auth/register`、`POST /api/auth/login` |
| 保存模型 API Key | `POST /api/users/me/ai-credentials` |
| 规划方案、诊断、讲解、补习与成果评阅 | `POST /api/ai/guidance` |
| 创建学习路径、测验任务 | `POST /api/ai/learning-paths`、`POST /api/ai/quizzes` |
| 查询任务状态 | `GET /api/ai/jobs/{id}` |
| 搜索资源、视频 | `GET /api/resources/search`、`GET /api/resources/videos/search` |
| 查询已保存的学习路径 | `GET /api/learning-paths` |

遇到 MySQL `1045` 时，先用 MySQL 客户端核对同一主机上的数据库账号及权限。页面能打开但 AI 任务失败时，先检查后端健康状态、所选供应商的 API Key 和该账号的模型调用权限。启动日志默认在 `Log/backend.log`，使用本文的 H2 命令时日志写入 `backend/data/h2-local/backend.log`。

更多资料见[架构说明](docs/ARCHITECTURE.md)、[维护说明](docs/MAINTENANCE.md)、[部署配置](docs/PUBLIC_DEPLOYMENT.md)和[安全说明](SECURITY.md)。
