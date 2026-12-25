# ChatConnect — Private One-to-One Messaging App

ChatConnect is a **strictly private one-to-one** real-time messaging platform built with:

- **Android App (`android-app/`)**: Kotlin, Jetpack Compose, Material 3, Retrofit, OkHttp WebSocket, Kotlin Coroutines, DataStore (with Android Keystore AES-256-GCM token encryption).
- **Backend (`backend/`)**: Java 21, Spring Boot 3.3.5, Spring Security, Spring Data JPA, Spring WebSocket, JWT (`jjwt`), BCrypt, Maven.
- **Database (`database/`)**: MySQL 8.0 with DB-level uniqueness and two-participant invariants.

> **Strict Privacy Scope**: Every conversation has **exactly two participants**. There are no group chats, public rooms, communities, public feeds, or broadcast channels.

> **Security Disclosure (No False E2EE Claims)**: ChatConnect protects messages in transit using **HTTPS/TLS** and **WSS** and enforces server-side membership checks on every REST and WebSocket call. Messages are stored in MySQL on the backend server; **end-to-end encryption (E2EE) is not implemented or claimed**.

---

## Project Structure

```text
ChatConnect/
├── android-app/      # Kotlin + Jetpack Compose Android client (9 screens)
├── backend/          # Java 21 Spring Boot REST + WebSocket backend & tests
├── database/         # MySQL 8.0 schema.sql
└── README.md
```

---

## Key Features Implemented

- **Authentication**: Register (unique username, email, mobile), Login (BCrypt password hashing, HS256 JWT), Server-side Logout (`token_version` revocation invalidates JWT immediately and closes active WebSockets).
- **Private 1-to-1 Messaging**: Search by username/mobile, create-or-get private conversation (duplicate-proof via canonical `pair_key` unique constraint and `slot IN (1, 2)` DB constraint), real-time messaging over authenticated WebSocket, REST fallback, paginated MySQL chat history.
- **Receipts & Presence**: `SENT`, `DELIVERED`, and `READ` checkmarks persisted in MySQL, unread counts, live typing indicator, online/offline indicator, and `last_seen` timestamps.
- **Privacy Controls**: Block/unblock users (blocks new chats/messages and hides presence), delete own messages (with real-time deletion event for both participants), strict `403 Forbidden` enforcement for non-participants on both REST and WebSocket.
- **All 9 Android Screens**: Splash, Register, Login, Home, Search Users, Private Chat, User Profile (self & peer), Settings (theme + runtime server URL + logout), Blocked Users.

---

## REST & WebSocket APIs

### REST Endpoints
| Method | Endpoint | Auth | Purpose |
|---|---|---|---|
| `GET` | `/api/health` | Public | Health check |
| `POST` | `/api/auth/register` | Public | Register user & return JWT |
| `POST` | `/api/auth/login` | Public | Login & return JWT |
| `POST` | `/api/auth/logout` | Bearer JWT | Revoke JWT & disconnect WS |
| `GET` | `/api/users/me` | Bearer JWT | Current user profile |
| `GET` | `/api/users/search?query=...` | Bearer JWT | Search by username/mobile |
| `GET` | `/api/users/{id}` | Bearer JWT | View user profile |
| `POST` | `/api/conversations` | Bearer JWT | Create or get 1-to-1 conversation |
| `GET` | `/api/conversations` | Bearer JWT | List my private conversations |
| `GET` | `/api/conversations/{id}` | Bearer JWT | Get conversation (participant only) |
| `GET` | `/api/conversations/{id}/messages?page=0&size=40` | Bearer JWT | Paginated history (participant only) |
| `POST` | `/api/conversations/{id}/messages` | Bearer JWT | Send message (REST fallback) |
| `POST` | `/api/conversations/{id}/read` | Bearer JWT | Mark conversation read |
| `DELETE` | `/api/messages/{id}` | Bearer JWT | Delete own message |
| `GET` | `/api/users/blocked` | Bearer JWT | List blocked users |
| `POST` | `/api/users/{id}/block` | Bearer JWT | Block user |
| `DELETE` | `/api/users/{id}/block` | Bearer JWT | Unblock user |

### WebSocket Endpoint
- **URL**: `wss://<your-backend-host>/ws/chat` (debug local: `ws://<host>:8080/ws/chat`)
- **Authentication**: `Authorization: Bearer <JWT>` HTTP header during upgrade handshake (unauthenticated/revoked upgrades are rejected with `401 Unauthorized`).
- **Inbound JSON Frame Types**: `SEND_MESSAGE`, `MARK_DELIVERED`, `MARK_READ`, `TYPING`, `PING`.
- **Outbound JSON Event Types**: `CONNECTED`, `NEW_MESSAGE`, `MESSAGE_ACK`, `MESSAGE_DELETED`, `RECEIPT_UPDATE`, `TYPING`, `PRESENCE`, `BLOCK_UPDATE`, `PONG`, `ERROR`.

---

## 1. MySQL Database Setup

```powershell
# Using MySQL 8.0 CLI (replace root with your MySQL user)
mysql -u root -p < database/schema.sql
```

This creates the `chatconnect` database and tables:
- `users`
- `conversations` (with unique `pair_key` preventing duplicates)
- `conversation_participants` (with `slot IN (1, 2)` and unique `(conversation_id, slot)` enforcing max 2 users)
- `messages`
- `blocked_users`

---

## 2. Running the Spring Boot Backend Locally

Set environment variables (or copy `backend/.env.example` to set them in your shell):

```powershell
$env:DB_URL="jdbc:mysql://localhost:3306/chatconnect?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8"
$env:DB_USERNAME="root"
$env:DB_PASSWORD="YOUR_MYSQL_PASSWORD"
$env:JWT_SECRET="YOUR_AT_LEAST_32_BYTE_RANDOM_SECRET_VALUE_HERE"

cd backend
mvn spring-boot:run
```

Run all unit & integration tests (uses in-memory H2 in MySQL compatibility mode):

```powershell
cd backend
mvn test
```

---

## 3. Deploying Backend Over the Internet (HTTPS + WSS)

For **two physical Android phones on different networks (e.g., 4G/5G and Wi-Fi)** to chat, deploy `backend/` to a public cloud host with automatic TLS:

1. **Docker Deploy (Render / Railway / Fly.io / DigitalOcean / AWS)**:
   - Use `backend/Dockerfile`.
   - Set environment variables:
     - `SPRING_PROFILES_ACTIVE=prod`
     - `DB_URL=jdbc:mysql://<prod-mysql-host>:3306/chatconnect?useSSL=true&requireSSL=true&serverTimezone=UTC&characterEncoding=UTF-8`
     - `DB_USERNAME=<prod-user>`
     - `DB_PASSWORD=<prod-password>`
     - `JWT_SECRET=<generate with: openssl rand -base64 48>`
     - `PORT=8080`
   - Run `database/schema.sql` against your production MySQL instance first (`prod` profile uses `ddl-auto: validate`).
   - Verify `https://<your-domain>/api/health` returns `{"success":true,"data":{"status":"UP","service":"ChatConnect"}}`.
2. **Reverse Proxy (Nginx + Certbot if self-hosting)**:
   - Proxy `/` to `http://127.0.0.1:8080` and upgrade `/ws/chat` with:
     ```nginx
     location /ws/chat {
         proxy_pass http://127.0.0.1:8080;
         proxy_http_version 1.1;
         proxy_set_header Upgrade $http_upgrade;
         proxy_set_header Connection "upgrade";
         proxy_set_header Host $host;
         proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
         proxy_set_header X-Forwarded-Proto $scheme;
     }
     ```
   - `wss://<your-domain>/ws/chat` works automatically over TLS on port 443.

---

## 4. Building & Installing the Android APK

Open `android-app/` in **Android Studio** (JDK 17, Android SDK 35), or build via CLI with Gradle:

### Debug APK
```powershell
cd android-app
# Point directly to your deployed HTTPS backend (or local LAN IP for debug testing)
gradle assembleDebug -PCHATCONNECT_BASE_URL=https://your-backend.example.com
```
Output: `android-app/app/build/outputs/apk/debug/app-debug.apk`

> **Tip**: You can also update the Backend Server URL at runtime inside the app via **Settings → Backend Server URL** (release builds strictly enforce `https://`).

### Signed Release APK
1. Generate a keystore once (keep it safe and never commit it to Git):
   ```powershell
   keytool -genkey -v -keystore chatconnect-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias chatconnect
   ```
2. In **Android Studio**: **Build → Generate Signed App Bundle / APK → APK**, select `chatconnect-release.jks`, choose `release` build type.
3. Build with production URL:
   ```powershell
   gradle assembleRelease -PCHATCONNECT_BASE_URL=https://your-backend.example.com
   ```
4. Output: `android-app/app/build/outputs/apk/release/app-release.apk`

### Install on Two Physical Android Phones
1. Copy the generated APK to Phone 1 and Phone 2 (or use `adb install app-release.apk`).
2. Allow **"Install unknown apps"** when prompted on each phone.
3. Open **ChatConnect** on both phones and verify the backend URL in **Settings** matches your deployed `https://` server.

---

## 5. End-to-End Verification Checklist (12 Scenarios)

1. Register **User A** on Phone 1.
2. Register **User B** on Phone 2 (on a different network, e.g., mobile data).
3. Login on both phones.
4. Search for User B from Phone 1 via **New Chat**.
5. Start a private conversation; verify searching back from Phone 2 opens the **same** conversation ID (no duplicate).
6. Send a message from User A.
7. Confirm User B receives it instantly with `DELIVERED` → `READ` checkmarks updating on User A.
8. Reply from User B and confirm instant delivery on User A.
9. Force-close and reopen both apps; confirm full chat history loads from MySQL.
10. Register **User C** and verify `403 Forbidden` when User C requests A–B's conversation ID or attempts WebSocket send.
11. Toggle Airplane Mode briefly on Phone 2 and turn it back on; verify automatic WebSocket reconnection and pending message delivery.
12. Block User A from User B; confirm sending is blocked and online/last-seen status is hidden, then unblock and confirm messaging resumes.

All 12 core backend/security behaviors are also automated in `backend/src/test/java/com/chatconnect/`.
