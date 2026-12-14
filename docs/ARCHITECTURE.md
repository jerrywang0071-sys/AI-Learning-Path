# Architecture Notes

## Backend Layers

- `common`: unified API response and exception handling.
- `config`: application properties, cache, async executor, and infrastructure config.
- `security`: JWT authentication, BCrypt, encrypted BYOK secrets, CORS, security headers, and rate limiting.
- `ai`: AI job API, job persistence, local asynchronous dispatch/worker, provider gateway, prompt templates, and explicit generation failures.
- `learning`, `resource`, `quiz`, `mbti`, `pet`: business modules with controller/service/repository boundaries.
- `resource.BilibiliVideoSearchClient`: backend-side verified video discovery that imports direct Bilibili video pages instead of exposing browser search pages as videos.

## AI Job Flow

1. Frontend calls `POST /api/ai/learning-paths` or `POST /api/ai/quizzes`.
2. Backend saves an `ai_jobs` row with `PENDING` status.
3. Backend dispatches the job to the local `aiTaskExecutor`.
4. The local `aiTaskExecutor` runs the submitted task and calls `AiGatewayService.processJob`.
5. `AiGatewayService` resolves the current user's encrypted BYOK credential for the selected provider. It never falls back to a shared server key.
6. Job status moves through `PENDING -> RUNNING -> SUCCEEDED` or `FAILED`.
7. Frontend polls `GET /api/ai/jobs/{id}` until the job finishes.

## Local Services

- `RateLimitFilter` uses an in-memory time window.
- Resource search and feedback ranking read directly from the configured database through JPA.
- AI jobs and resource-refresh work are submitted directly to `aiTaskExecutor`; there is no message broker or remote worker.

## Resource Recommendation Flow

1. Frontend calls `GET /api/resources/videos/search` for direct video recommendations and `GET /api/resources/search` for the broader resource library.
2. Backend uses `BilibiliVideoSearchClient` to resolve Bilibili WBI search results into `https://www.bilibili.com/video/BV...` URLs.
3. Verified videos are stored in the configured database with `verified`, `directVideo`, `viewCount`, `durationSeconds`, and `verificationNote`.
4. Search-result pages remain fallback entries in the frontend and are labelled as search entries, not videos.
5. Click, favorite, and complete feedback update the local database.

## Network Boundary

- The dev and prod profiles default to loopback. Development can use a local H2 file or MySQL. The production profile uses MySQL.
- An outbound AI-provider request is made only after the signed-in user explicitly starts AI generation using that user's BYOK credential.
- Bilibili and YouTube discovery can make outbound requests only when a user explicitly searches or refreshes resources; those external sites are not application infrastructure.

## Frontend Boundaries

- `src/services/apiClient.js`: API base URL, auth token storage, unified request wrapper.
- `src/services/authService.js`: backend login/register/logout/BYOK calls.
- `src/services/aiService.js`: AI job creation and polling.
- `src/services/*Service.js`: module-specific backend calls.
- `src/components/BackendAuthBar.jsx`: reusable backend account login/register UI.

## Maintenance Rules

- Keep new backend features inside a module package instead of adding more logic to controllers.
- Put external-provider mapping in `AiGatewayService.mapFrontendModelId` unless it grows large enough for a dedicated catalog.
- Put prompt text in `AiPromptFactory`, not in controllers or frontend code.
- Keep AI failure behavior explicit: missing keys, invalid model output, and rejected resource URLs must fail instead of generating placeholder results.
- Keep `src/App.jsx` stable; new UI should go into `src/components`, and new backend calls should go into `src/services`.
