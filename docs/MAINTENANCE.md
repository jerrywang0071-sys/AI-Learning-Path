# Maintenance Guide

## Configuration Entry Points

- Frontend model options: `src/data/modelCatalog.js`
- Backend provider model mapping: `backend/src/main/java/com/knowledgepath/api/ai/AiGatewayService.java`
- Shared frontend resource normalization: `src/utils/resource.js`
- Development databases include MySQL and local H2. The production profile uses MySQL.

## Build and startup

Run these commands from the repository root:

```bash
npm run build
cd backend
mvn package
cd ..
```

Check backend health without printing environment values:

```bash
curl http://127.0.0.1:8080/actuator/health
```

## Local Development

- Frontend: `127.0.0.1:5173`
- Backend: `127.0.0.1:8080`

The development server remains bound to `127.0.0.1`. For public deployment, use the `prod` profile, MySQL, and an HTTPS reverse proxy. Keep MySQL private to the application network; do not expose port 3306 publicly.

## Secret Handling

- Keep provider API keys only in encrypted backend BYOK records. Do not add shared provider keys to source code or environment files.
- In production, set strong, unique `APP_JWT_SECRET` and `APP_ENCRYPTION_KEY` values through the host environment or a secrets manager.
- Environment files, uploads, and local database directories are ignored by Git.
- The credential API returns `configured`, never a real key fragment.
- Revoke exposed provider credentials and review recent usage before issuing replacements.
