# Authentication

A full-stack authentication project with a Spring Boot REST API and a React frontend. It covers registration with email verification, JWT login with rotating refresh tokens, password reset by email, and an admin area for managing users.

The repository has two applications:

- **`auth-api`**: the backend. It stores data in PostgreSQL, uses Redis for token revocation and rate limiting, and sends email over SMTP.
- **`auth-ui`**: a single-page React app that consumes the API.

## Features

- Registration with email verification; accounts stay disabled until verified
- Login with a 15-minute JWT access token and a 7-day refresh token
- Refresh token rotation: each refresh token can be used once
- Logout that revokes both the access token and the refresh token
- Password reset by email, using single-use links that expire after 15 minutes
- Password change for logged-in users (API only)
- `USER` and `ADMIN` roles, with admin routes restricted on the server
- Admin pages to list, view, edit and delete users
- Rate limiting on the verification-resend and password-reset endpoints
- "Remember me" option in the UI

Passwords are hashed with BCrypt. Refresh, verification and reset tokens are stored only as SHA-256 hashes.

## Tech Stack

| Part | Technologies |
| --- | --- |
| Backend | Java 21, Spring Boot 4.1, Spring Security, Spring Data JPA, Flyway, JJWT |
| Data | PostgreSQL, Redis |
| Frontend | React 19, React Router 7, Axios, Vite 8 |
| Testing and tooling | JUnit, Mockito, MockMvc, ESLint, GitHub Actions |

## Project Structure

```text
.
├── .github/workflows/ci.yml      # Backend tests
├── auth-api/
│   └── src/
│       ├── main/java/com/auth/authapi/
│       │   ├── config/           # Security and CORS configuration
│       │   ├── controller/       # Auth and admin endpoints
│       │   ├── dto/
│       │   ├── entity/
│       │   ├── enums/
│       │   ├── exception/
│       │   ├── filter/           # JWT and rate limit filters
│       │   ├── repository/
│       │   └── service/
│       ├── main/resources/
│       │   ├── application.properties
│       │   └── db/migration/     # Flyway migrations
│       └── test/
└── auth-ui/
    └── src/
        ├── auth/                 # Auth context and provider
        ├── components/           # Route guards and shared inputs
        ├── pages/
        └── services/             # API client and token storage
```

## Prerequisites

- JDK 21
- Node.js 20.19+, 22.13+ or 24+, with npm
- PostgreSQL on `localhost:5432`
- Redis on `localhost:6379`
- SMTP credentials; the default configuration uses [Brevo](https://www.brevo.com/)

## Configuration

### Backend

These variables have no default and must be set before starting the API:

| Variable | Description |
| --- | --- |
| `DB_PASSWORD` | Password of the `auth_user` database user |
| `JWT_SECRET` | Base64-encoded signing key, at least 32 bytes before encoding |
| `BREVO_SMTP_USERNAME` | SMTP login |
| `BREVO_SMTP_KEY` | SMTP key |

These are optional:

| Variable | Default | Description |
| --- | --- | --- |
| `APP_BASE_URL` | `http://localhost:8080` | API URL used in verification links |
| `FRONTEND_BASE_URL` | `http://localhost:5173` | Frontend URL used in password reset links |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Comma-separated list of allowed origins |

For local development, create `auth-api/.env` (ignored by Git):

```dotenv
DB_PASSWORD='your-database-password'
JWT_SECRET='your-base64-encoded-secret'
BREVO_SMTP_USERNAME='your-smtp-username'
BREVO_SMTP_KEY='your-smtp-key'
```

You can generate a JWT secret with:

```bash
openssl rand -base64 32
```

The database, Redis and SMTP hosts are set in `application.properties`. They can be overridden with standard Spring Boot variables such as `SPRING_DATASOURCE_URL`, `SPRING_DATA_REDIS_HOST` and `SPRING_MAIL_HOST`.

### Frontend

The UI calls `http://localhost:8080` by default. To use a different API URL, create `auth-ui/.env.local`:

```dotenv
VITE_API_BASE_URL=http://localhost:8080
```

## Database Setup

Create the user and database, for example from `psql` as a PostgreSQL superuser:

```sql
CREATE USER auth_user WITH PASSWORD 'your-database-password';
CREATE DATABASE auth_db OWNER auth_user;
```

Flyway creates the tables when the API starts, using the migrations in `auth-api/src/main/resources/db/migration`. Hibernate only validates the schema (`ddl-auto=validate`), so schema changes need a new migration.

Start with an empty database. `baseline-on-migrate` is enabled at version 1, so if the schema already contains tables but no Flyway history, `V1` is skipped.

## Running the Backend

With PostgreSQL and Redis running:

```bash
cd auth-api
set -a
source .env
set +a
./mvnw spring-boot:run
```

These commands are for Bash or Zsh. On Windows, set the variables in your shell or IDE and run `mvnw.cmd spring-boot:run`.

The API listens on `http://localhost:8080`.

## Running the Frontend

In another terminal:

```bash
cd auth-ui
npm ci
npm run dev
```

Open `http://localhost:5173`. If Vite picks another port, add that origin to `CORS_ALLOWED_ORIGINS`.

## Authentication Flow

1. **Registration.** The account is created with the `USER` role and disabled. A verification link, valid for 15 minutes, is sent by email.
2. **Email verification.** The link opens a small page served by the API. The account is enabled once the user clicks the confirm button.
3. **Login.** The API returns an access token and a refresh token. The UI keeps them in `localStorage` if "Remember me" is checked, and in `sessionStorage` otherwise.
4. **Authenticated requests.** The access token is sent as `Authorization: Bearer <token>`. The API checks its signature, expiry, token version and whether it has been revoked in Redis.
5. **Refresh.** `/api/auth/refresh` revokes the submitted refresh token and returns a new pair.
6. **Logout.** The refresh token is marked as revoked in PostgreSQL. The access token ID is stored in Redis until the token expires.
7. **Password reset.** The emailed link opens the reset page in the UI. Resetting the password invalidates existing access and refresh tokens, as does changing it through `/api/auth/update`.

The resend-verification and forgot-password endpoints return the same message whether or not the account exists. Together with reset-password, they share a limit of 20 requests per hour per IP address. Verification-resend and reset emails are each limited to one per minute and five per hour for a given address.

## Admin Features

Admins get a link to `/admin` on their profile page. From there they can list users, open a user's details, edit the name, email and password, or delete the account.

All `/api/admin/**` endpoints require the `ADMIN` role, and this rule is covered by the security tests. The UI also redirects non-admin users away from admin pages.

Registration always creates `USER` accounts, and there is no endpoint for changing roles. To create the first admin, register and verify an account, then update it in the database:

```sql
UPDATE users SET role = 'ADMIN' WHERE email = 'you@example.com';
```

## API Endpoints

There is no generated API documentation (OpenAPI/Swagger). The available endpoints are:

| Method | Path | Access |
| --- | --- | --- |
| `POST` | `/api/auth/register` | Public |
| `GET` | `/api/auth/verify` | Public (confirmation page) |
| `POST` | `/api/auth/verify` | Public |
| `POST` | `/api/auth/resend-verification` | Public |
| `POST` | `/api/auth/login` | Public |
| `POST` | `/api/auth/refresh` | Public (requires a refresh token) |
| `POST` | `/api/auth/forgot-password` | Public |
| `POST` | `/api/auth/reset-password` | Public |
| `GET` | `/api/auth/profile` | Authenticated |
| `POST` | `/api/auth/update` | Authenticated (password change) |
| `POST` | `/api/auth/logout` | Authenticated |
| `GET` | `/api/admin/dashboard` | Admin |
| `GET` | `/api/admin/users` | Admin |
| `GET`, `PUT`, `DELETE` | `/api/admin/users/{id}` | Admin |
