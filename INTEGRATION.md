# Integration Guide — Login & Sound Capsule

This document explains how the new Login-first auth flow and Sound Capsule listening analytics integrate with the Auralis music player.

---

## Architecture Overview

```
App Launch
    │
    ▼
LoginActivity
    │  checks SharedPreferences for JWT
    │
    ├── token exists ──► MainActivity (normal app)
    │
    └── token missing ──► show login form
                              │
                              ▼
                         POST /login
                              │
                              ▼
                         store JWT ──► MainActivity
```

---

## File Inventory

### Android (app module)

| File                                    | Purpose                                                     |
| --------------------------------------- | ----------------------------------------------------------- |
| `auth/TokenManager.kt`                  | JWT + user_id storage via SharedPreferences                 |
| `auth/LoginActivity.kt`                 | Login screen — email/password → POST /login                 |
| `api/models/ApiModels.kt`               | Data classes for all API request/response objects           |
| `api/EchoApiService.kt`                 | Retrofit interface — `/login`, `/track-play`, `/user/stats` |
| `api/RetrofitClient.kt`                 | Singleton Retrofit builder with auth interceptor            |
| `soundcapsule/PlayTracker.kt`           | 30-second play tracking timer + backend reporting           |
| `soundcapsule/SoundCapsuleActivity.kt`  | Sound Capsule stats screen                                  |
| `soundcapsule/CapsuleStatAdapter.kt`    | RecyclerView adapter for top songs/artists                  |
| `res/layout/activity_login.xml`         | Login screen layout                                         |
| `res/layout/activity_sound_capsule.xml` | Sound Capsule screen layout                                 |
| `res/layout/item_capsule_stat.xml`      | List item for stats                                         |

### Backend (backend/)

| File             | Purpose                                            |
| ---------------- | -------------------------------------------------- |
| `src/index.js`   | Express server entry point                         |
| `src/db.js`      | PostgreSQL connection pool                         |
| `src/auth.js`    | JWT verification middleware                        |
| `src/routes.js`  | API route handlers (login, track-play, user/stats) |
| `src/migrate.js` | Creates users + track_plays tables                 |
| `src/seed.js`    | Seeds a test user                                  |

---

## Integration Steps

### 1. PlayTracker — Hook into the existing player

The existing player service is in `playback/PlayerService.kt` and player state is in `playback/PlayerState.kt`.

To integrate the `PlayTracker`, add the following to your player state management:

```kotlin
// In your PlayerState or wherever you handle track changes:

// 1. Create a PlayTracker (once, e.g. in DI or Application)
val tokenManager = TokenManager(context)
val playTracker = PlayTracker(tokenManager)

// 2. When a new track starts playing:
playTracker.startTracking(
    songId = track.id,        // unique ID from the music source
    artist = track.artistName  // artist display name
)

// 3. When playback stops or the app is destroyed:
playTracker.stopTracking()
```

**Where to hook this in:**

Option A — In `PlayerState.kt`, observe the current track LiveData/Flow and call `startTracking()` whenever it changes.

Option B — In `PlayerService.kt`, override the player listener callbacks:

```kotlin
override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
    super.onMediaItemTransition(mediaItem, reason)
    val songId = mediaItem?.mediaId ?: return
    val artist = mediaItem.mediaMetadata.artist?.toString() ?: "Unknown"
    playTracker.startTracking(songId, artist)
}
```

### 2. Sound Capsule — Open from settings or nav

To navigate to the Sound Capsule screen from anywhere:

```kotlin
startActivity(Intent(context, SoundCapsuleActivity::class.java))
```

Suggested placement: Add a menu item or button in the Settings/Profile section of the app.

### 3. Logout — From Sound Capsule or settings

Logout is already implemented in `SoundCapsuleActivity`. To add it elsewhere:

```kotlin
val tokenManager = TokenManager(context)
tokenManager.logout()
RetrofitClient.reset()
startActivity(
    Intent(context, LoginActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
    }
)
```

### 4. Koin DI (optional enhancement)

To register `TokenManager` and `PlayTracker` in the existing Koin DI setup, add to `di/DI.kt`:

```kotlin
private val authModule = module {
    single { TokenManager(androidApplication()) }
    single { PlayTracker(get()) }
    single { RetrofitClient.getInstance(get()).create(EchoApiService::class.java) }
}

val appModule = module {
    includes(baseModule)
    includes(authModule)       // ← add this
    includes(extensionModule)
    includes(playerModule)
    includes(downloadModule)
    includes(uiModules)
}
```

Then inject anywhere with:

```kotlin
private val playTracker by inject<PlayTracker>()
```

---

## Backend Setup

```bash
cd backend
npm install

# 1. Start PostgreSQL and create a database:
#    CREATE DATABASE echo_db;

# 2. Run migrations:
npm run migrate

# 3. Seed a test user:
npm run seed
# → test@echo.com / password123

# 4. Start the server:
npm start
# → http://localhost:3000
```

### Pointing the Android app to your server

In `api/RetrofitClient.kt`, change the `BASE_URL`:

```kotlin
private const val BASE_URL = "https://api.echo-server.com/"
// Change to your server, e.g.:
// private const val BASE_URL = "http://10.0.2.2:3000/"  // Android emulator → host
// private const val BASE_URL = "http://192.168.x.x:3000/" // LAN IP for physical device
```

---

## Database Schema

```sql
-- users
CREATE TABLE users (
    id          SERIAL PRIMARY KEY,
    email       VARCHAR(255) UNIQUE NOT NULL,
    password    VARCHAR(255) NOT NULL,        -- bcrypt hash
    created_at  TIMESTAMP DEFAULT NOW()
);

-- track_plays
CREATE TABLE track_plays (
    id          SERIAL PRIMARY KEY,
    user_id     INTEGER REFERENCES users(id) ON DELETE CASCADE,
    song_id     VARCHAR(255) NOT NULL,
    artist      VARCHAR(255) NOT NULL,
    duration    INTEGER NOT NULL DEFAULT 30,  -- seconds
    played_at   TIMESTAMP DEFAULT NOW()
);
```

---

## API Testing with cURL

```bash
# Login
curl -X POST http://localhost:3000/login \
  -H "Content-Type: application/json" \
  -d '{"email":"test@echo.com","password":"password123"}'

# Track a play (use the token from login response)
curl -X POST http://localhost:3000/track-play \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer YOUR_TOKEN" \
  -d '{"song_id":"song123","artist":"Artist Name","duration":30}'

# Get stats
curl http://localhost:3000/user/stats \
  -H "Authorization: Bearer YOUR_TOKEN"
```
