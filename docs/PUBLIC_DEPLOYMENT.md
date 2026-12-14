# Public Deployment

Deploy the frontend and API behind the same HTTPS domain where possible. This keeps the frontend API base URL as `/api` and avoids permissive CORS rules.

## Production environment

Run the backend with the `prod` profile and set every value below outside Git:

```text
SPRING_PROFILES_ACTIVE=prod
MYSQL_URL=jdbc:mysql://127.0.0.1:3306/knowledge_path?useUnicode=true&characterEncoding=UTF-8&serverTimezone=UTC&useSSL=true
MYSQL_USERNAME=<database user>
MYSQL_PASSWORD=<strong database password>
APP_JWT_SECRET=<at least 32 random bytes, encoded as text>
APP_ENCRYPTION_KEY=<at least 32 random bytes, encoded as text>
APP_CORS_ALLOWED_ORIGINS=https://app.example.com
APP_PET_UPLOAD_DIR=/srv/knowledge-path/uploads/pets
```

`APP_JWT_SECRET` and `APP_ENCRYPTION_KEY` must be different. Back up MySQL and uploaded files together. Protect the corresponding encryption key in a separate backup so stored credentials remain readable.

## Network boundary

- Publish only HTTPS (443) through a reverse proxy such as Nginx or Caddy.
- Proxy `/api/` to `http://127.0.0.1:8080/api/` and optionally `/actuator/health` for private monitoring.
- Keep MySQL port 3306 bound to localhost or a private network only.
- Put the frontend origin, and only that origin, in `APP_CORS_ALLOWED_ORIGINS`.

The production profile binds the backend to `127.0.0.1` and disables Swagger UI. The rate limiter trusts `X-Forwarded-For` only when the direct peer is loopback, so use a same-host reverse proxy.

## Build frontend

For a same-origin deployment:

```bash
npm run build
```

For a separate frontend domain, build with the HTTPS API origin:

```bash
VITE_API_BASE_URL=https://api.example.com/api npm run build
```
