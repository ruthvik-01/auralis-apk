/**
 * migrate.js — Print Firebase Realtime Database security rules.
 *
 * Firebase RTDB doesn't need CREATE TABLE migrations.
 * This script outputs the recommended security rules that should be
 * applied in the Firebase Console → Realtime Database → Rules.
 *
 * Run:  npm run migrate   (just prints rules — no destructive actions)
 */

const rules = {
  rules: {
    listening_history: {
      "$uid": {
        ".read": "auth != null && auth.uid == $uid",
        ".write": "auth != null && auth.uid == $uid",
        "$pushId": {
          ".validate": "newData.hasChildren(['song_id', 'artist', 'duration'])"
        }
      }
    },
    song_stats: {
      "$uid": {
        ".read": "auth != null && auth.uid == $uid",
        ".write": "auth != null && auth.uid == $uid",
        "$songId": {
          ".validate": "newData.hasChildren(['song_id', 'artist', 'play_count'])"
        }
      }
    },
    user_playlists: {
      "$uid": {
        ".read": "auth != null && auth.uid == $uid",
        ".write": "auth != null && auth.uid == $uid",
        ".indexOn": ["name", "created_at"]
      }
    },
    user_playlist_tracks: {
      "$uid": {
        "$playlistId": {
          ".read": "auth != null && auth.uid == $uid",
          ".write": "auth != null && auth.uid == $uid",
          ".indexOn": ["sort_order"]
        }
      }
    }
  }
};

console.log("╔══════════════════════════════════════════════════════════╗");
console.log("║  Firebase Realtime Database — Security Rules            ║");
console.log("║                                                        ║");
console.log("║  Copy these rules into:                                ║");
console.log("║  Firebase Console → Realtime Database → Rules          ║");
console.log("╚══════════════════════════════════════════════════════════╝");
console.log();
console.log(JSON.stringify(rules, null, 2));
console.log();
console.log("✔ No migration needed — Firebase RTDB is schemaless.");
