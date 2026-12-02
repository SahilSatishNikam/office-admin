# CodeMetric — Production Deployment & Client Handover Guide

## 1. Architecture Overview
- **Backend:** Java 21, Spring Boot 4, Spring Security 6 (CSRF, BCrypt, brute-force lockout, AES-256-GCM OAuth token encryption), Spring Data JPA, Flyway migrations (`V1`, `V2`).
- **Database:** MySQL 8 (production) with strict Hibernate schema validation (`ddl-auto=validate`).
- **Storage:** Plug-and-play `MediaStorageService` supporting S3-compatible object storage (AWS S3 / Cloudflare R2) or local disk persistence (`/uploads/**`).
- **Observability:** Spring Boot Actuator (`/actuator/health` public readiness check; `/actuator/info` and `/actuator/metrics` Admin-only).

---

## 2. Quick Production Deployment (Docker Compose)
1. Copy `.env.example` to `.env` on your server and fill in real values (`MYSQLPASSWORD`, `TOKEN_ENCRYPTION_KEY`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `APP_ADMIN_PASSWORD`, etc.).
2. Launch behind HTTPS (Nginx / Caddy / Cloudflare reverse proxy forwarding to port `8080`):
   ```bash
   docker compose -f docker-compose.prod.yml up -d --build
   ```
3. Verify startup health:
   ```bash
   curl https://your-domain.com/actuator/health
   ```
   Expected response: `{"status":"UP"}`.

---

## 3. Initial Admin Setup & Password Rotation
- On first startup, `DataInitializer` creates accounts **only if missing** (it never overwrites existing passwords on restart).
- If `APP_ADMIN_PASSWORD` is omitted, a random temporary password is generated and logged once at startup.
- After signing in at `/login`, visit **`/settings`** to rotate passwords or add/remove team users.
- If any user forgets their password, click **`Forgot password?`** on `/login` (requires valid `MAIL_USERNAME` and `MAIL_PASSWORD` SMTP configuration).

---

## 4. Team Roles & Email Notification Routing
| Role | Capabilities | Email Notification Rule |
| :--- | :--- | :--- |
| **Master Admin** | Full system control (`/accounts`, `/analytics`, `/reports`, `/settings`, publishing, approvals) | Receives **all** system notifications (`MAIL_DEFAULT_RECIPIENT`) |
| **Graphic Designer** | Graphic Studio (`Carousels`, `Banners`, `Thumbnails`, visual assets) | Receives **graphic-specific** alerts only (`MAIL_GRAPHIC_RECIPIENT`) |
| **Video & Motion Designer** | Video & Motion Studio (`Reels`, `Shorts`, motion cuts, B-Roll) | In-app workflow; all system emails routed to primary admin address |
| **Content Creator** | Creator Studio (scripts, hooks, copy drafts, AI Copilot with 25 req/min rate limit) | In-app workflow; all system emails routed to primary admin address |

---

## 5. Connecting Live Social Networks (OAuth 2.0)
1. Register your client application in each developer portal:
   - **LinkedIn:** `https://www.linkedin.com/developers/apps`
   - **Meta (Instagram / Facebook):** `https://developers.facebook.com/apps/`
   - **X (Twitter):** `https://developer.x.com/en/portal/dashboard`
   - **YouTube (Google):** `https://console.cloud.google.com/apis/credentials`
2. Set each platform's Authorized Redirect URI to `https://<your-domain>/oauth2/callback/<platform>`.
3. Add the `client-id` and `client-secret` values in `.env` and restart.
4. Sign in as **Master Admin**, open **`/accounts`**, and authorize each channel via OAuth 2.0.
   - OAuth `access_token` and `refresh_token` are encrypted at rest via `TokenEncryptorConverter`.
   - `SocialPublishingService` publishes live via platform APIs when OAuth tokens are present and automatically marks `FAILED` with the error reason if an API call fails.
   - `SocialAnalyticsSyncService` syncs live follower counts every 15 minutes (`@Scheduled`) and when clicking **Sync**.

---

## 6. Cloud Object Storage (Optional S3 / R2 Setup)
To store uploaded images and videos in S3 or Cloudflare R2 instead of local container disk:
- Set `APP_STORAGE_TYPE=s3`, `S3_BUCKET`, `S3_REGION`, `S3_ACCESS_KEY`, `S3_SECRET_KEY` (and `S3_ENDPOINT` / `S3_PUBLIC_BASE_URL` for R2/CDN) in `.env`.
- Note: Instagram Graph API publishing requires publicly accessible HTTPS media URLs (`S3_PUBLIC_BASE_URL` or public reverse proxy over `/uploads/**`).
