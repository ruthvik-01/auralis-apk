<h1 align="center">Auralis</h1>

<p align="center">
  <b>A beautiful, extension-powered Android music player — forked, redesigned, and supercharged.</b>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/platform-Android-3DDC84?style=for-the-badge&logo=android" alt="Android"/>
  <img src="https://img.shields.io/badge/built%20with-Kotlin-7F52FF?style=for-the-badge&logo=kotlin" alt="Kotlin"/>
  <img src="https://img.shields.io/badge/license-GPL--3.0-blue?style=for-the-badge" alt="License"/>
  <img src="https://img.shields.io/badge/branch-v2-1DB954?style=for-the-badge" alt="Branch"/>
</p>

---

## 🧬 Origins & What Changed

Auralis is a **fork of [Echo](https://github.com/brahmkshatriya/echo)** — an open-source, extension-based Android music player built by [@brahmkshatriya](https://github.com/brahmkshatriya). Echo laid an incredible foundation: a plugin architecture for loading music from any source, a unified library, and a polished media3 playback engine.

I took that foundation and built on top of it significantly:

| Area | What I added / changed |
|---|---|
| **Auth & Accounts** | Full login / register flow backed by Firebase Auth + a custom Node.js/Express backend |
| **Sound Capsule** | Spotify Wrapped-style analytics — top artist, top song, daily & monthly listening averages, streaks |
| **Play Tracking** | 30-second play-timer that logs every listen to Firebase Realtime Database |
| **Cloud Sync** | Playlists created in Auralis sync to the cloud and restore across devices |
| **Search Fix** | Fixed a critical search routing bug — queries now hit online extensions (Saavn etc.) instead of falling through to local files |
| **UI polish** | Cleaned up the Sound Capsule cards, removed unnecessary navigation arrows, dark-themed stat screens |
| **Security** | Removed all secrets from version control, hardened `.gitignore` |

> Full credit to the original Echo project and its contributors for the core architecture. This fork exists to explore additional features on top of that solid base.

---

## ✨ Features

- 🎵 **Extension System (`.eapk`)** — plug in any music source, lyrics provider, or tracker
- 📴 **Offline-first** — your local library works without any login or internet
- 🔗 **Unified Library** — offline + all enabled extensions in one place
- 🔍 **Smart Search** — searches across all your online extensions simultaneously
- 📊 **Sound Capsule** — personal listening analytics (top artist, top song, streaks, play counts)
- ☁️ **Cloud Playlist Sync** — playlists backed up to Firebase and restored on any device
- 🎨 **Dynamic UI** — album art colours bleed into the now-playing screen
- 🔐 **Account System** — register / login with email; JWT-authenticated backend
- 📝 **Lyrics** — LrcLib lyrics extension built in

---

## 📸 Screenshots

> Playing screen · Sound Capsule · Search · Library

*(Add screenshots here)*

---

## 🛠️ Building

Auralis is built with Kotlin + Gradle. Requires Android Studio Hedgehog or newer.

```bash
# Clone
git clone https://github.com/ruthvik-01/auralis-apk.git
cd auralis-apk

# Build debug APK
./gradlew assembleDebug
```

The output APK will be at `app/build/outputs/apk/debug/app-debug.apk`.

### Backend (optional)

The Node.js backend powers login, play-tracking, and Sound Capsule analytics.

```bash
cd backend
cp .env.example .env   # fill in your Firebase credentials
npm install
npm start              # runs on port 3000
```

> The Android app works perfectly without the backend — it just degrades gracefully (no cloud sync / stats).

---

## 🔑 Environment & Secrets

**No secrets are committed to this repo.** Sensitive files are listed in [`.gitignore`](.gitignore):

| File | What it contains |
|---|---|
| `firebase.env` | Firebase project config, DB URL, JWT secret |
| `backend/.env` | Runtime secrets for the Node server |
| `app/google-services.json` | Firebase Android config |

Copy `firebase.env` → `backend/.env` and fill in your own values before running the backend.

---

## 🏗️ Architecture

```
auralis-apk/
├── app/                  # Android app module (Kotlin)
│   ├── auth/             # LoginActivity, TokenManager (JWT)
│   ├── api/              # Retrofit client + API models
│   ├── soundcapsule/     # Sound Capsule stats screen + play tracker
│   ├── extensions/
│   │   ├── builtin/
│   │   │   ├── offline/  # Local media store
│   │   │   └── unified/  # Aggregates all extensions (home, search, library)
│   │   └── cache/        # Feed caching layer
│   └── ui/               # Fragments, ViewModels, adapters
├── backend/              # Node.js / Express API server
│   └── src/
│       ├── routes.js     # /login /register /track-play /user/stats
│       ├── db.js         # Firebase Realtime Database client
│       └── auth.js       # JWT middleware
└── common/               # Shared Kotlin models / interfaces
```

---

## ⚠️ Disclaimer

> [!NOTE]
> The developer of this application is not responsible for any misuse of the software or legal
> issues arising from its use. This application hosts **zero content** — all media is sourced
> through user-installed extensions.
>
> Auralis is intended for personal, offline use by default. The developer does not condone piracy.

---

## 🙏 Credits

- **[Echo](https://github.com/brahmkshatriya/echo)** by [@brahmkshatriya](https://github.com/brahmkshatriya) — the open-source foundation this fork is built upon
- **[LrcLib](https://lrclib.net/)** — lyrics provider
- **Firebase** — backend auth & database
- All Echo extension authors

---

## 👤 Author

**Ruthvik** · [@ruthvik-01](https://github.com/ruthvik-01)

<a href="https://github.com/ruthvik-01/auralis-apk/stargazers">⭐ Star this repo if you find it useful!</a>
