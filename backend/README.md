# Auralis Backend API Server

Backend API for the Auralis Android music player.  
Provides authentication, play tracking, and Sound Capsule listening analytics.

## Tech Stack

| Layer     | Technology         |
| --------- | ------------------ |
| Runtime   | Node.js            |
| Framework | Express            |
| Database  | PostgreSQL         |
| Auth      | JWT (jsonwebtoken) |
| Passwords | bcrypt             |

## Quick Start

### Prerequisites

- Node.js ≥ 18
- PostgreSQL ≥ 14

### 1. Set Up PostgreSQL

```sql
CREATE DATABASE echo_db;
```

### 2. Configure Environment

```bash
cp .env.example .env
# Edit .env with your PostgreSQL credentials
```

### 3. Install & Run

```bash
cd backend
npm install
npm run migrate   # creates tables
npm start         # http://localhost:3000
```

### 4. Seed a Test User

```bash
npm run seed
# Creates: test@auralis.app / password123
```

## API Endpoints

| Method | Endpoint      | Auth   | Description                       |
| ------ | ------------- | ------ | --------------------------------- |
| POST   | `/login`      | No     | Authenticate, receive JWT         |
| POST   | `/track-play` | Bearer | Report a song play (≥30 s)        |
| GET    | `/user/stats` | Bearer | Sound Capsule listening analytics |

## Environment Variables

| Variable      | Default                     | Description       |
| ------------- | --------------------------- | ----------------- |
| `PORT`        | `3000`                      | Server port       |
| `DB_HOST`     | `localhost`                 | PostgreSQL host   |
| `DB_PORT`     | `5432`                      | PostgreSQL port   |
| `DB_NAME`     | `echo_db`                   | Database name     |
| `DB_USER`     | `postgres`                  | Database user     |
| `DB_PASSWORD` | `postgres`                  | Database password |
| `JWT_SECRET`  | `echo_jwt_secret_change_me` | JWT signing key   |
