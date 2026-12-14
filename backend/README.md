# Knowledge Path API

Spring Boot backend for the AI personalized learning path recommendation system.

## Main Capabilities

- JWT auth: `/api/auth/register`, `/api/auth/login`, `/api/auth/refresh`, `/api/users/me`
- AI gateway: `/api/ai/learning-paths`, `/api/ai/quizzes`, `/api/ai/jobs/{id}`
- Learning records: `/api/learning-paths`
- Resources and feedback: `/api/resources/search`, `/api/resources/import`, `/api/resources/{id}/feedback`
- Quiz and MBTI records: `/api/quizzes/*`, `/api/mbti/*`
- Pet state and assets: `/api/pet/*`
- Docs and health: `/swagger-ui`, `/v3/api-docs`, `/actuator/health`
- Security baseline: JWT, BCrypt, CORS allowlist, request rate limiting, upload validation, encrypted BYOK

## Local development

Use JDK 21, Maven and a current Node.js 22 or 24 release. From the repository root, run `npm run init:dev` once to generate two private keys in `backend/data/dev-secrets.properties`. The development profile loads this file relative to the `backend/` working directory. Existing environment values for `APP_JWT_SECRET` and `APP_ENCRYPTION_KEY` take precedence.

For MySQL, set `MYSQL_USERNAME` and `MYSQL_PASSWORD` and run `npm run backend:dev` from the root. The connection defaults to `127.0.0.1:3306/knowledge_path`. Override it with `MYSQL_HOST`, `MYSQL_PORT` and `MYSQL_DATABASE`. For a local H2 database, follow the [H2 startup instructions](../README.md#h2-文件库).

Check [health](http://127.0.0.1:8080/actuator/health) after startup. The [Swagger UI](http://127.0.0.1:8080/swagger-ui) is available in development.

Run `mvn package` from `backend/` to build the application with the MySQL and H2 drivers. See [production configuration](../docs/PUBLIC_DEPLOYMENT.md) before using the production profile.
